package app.aurora.touch

import app.aurora.silo.Item
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

/** Round eight: a pad that remembers, the size kept for one title, and how a device's storage is shared out. */
class RoundEightRulesTest {
    private class Shelf : Keep { val all = HashMap<String, String>(); override fun get(key: String) = all[key]; override fun set(key: String, value: String?) { if (value == null) all.remove(key) else all[key] = value } }

    private val shelf = Shelf()
    private val time = TestTimeSource()
    private var now = 1_000_000_000L
    private fun pad() { PadGuard.keep = shelf; PadGuard.clock = time; PadGuard.wall = { now } }
    private fun go(s: Int) { time += s.seconds; now += s * 1000L }
    @AfterTest fun over() { PadGuard.keep = Keep.Memory; PadGuard.wall = { kotlin.time.Clock.System.now().toEpochMilliseconds() } }

    @Test fun threeWrongTriesRestThePadAndEachRestIsLonger() {
        pad()
        for (rest in PadGuard.RESTS + PadGuard.RESTS.last()) {
            repeat(2) { PadGuard.missed("door"); assertEquals(0, PadGuard.left("door")) }
            PadGuard.missed("door"); assertEquals(rest, PadGuard.left("door")); assertEquals(rest, PadGuard.whole("door"))
            go(rest); assertEquals(0, PadGuard.left("door"))
        }
        PadGuard.opened("door"); repeat(3) { PadGuard.missed("door") }
        assertEquals(PadGuard.RESTS.first(), PadGuard.left("door"), "the right PIN starts it all over")
    }

    @Test fun closingTheAppGivesNoFreshTries() {
        pad(); PadGuard.missed("door"); PadGuard.missed("door")
        PadGuard.restart(); PadGuard.missed("door")
        assertEquals(30, PadGuard.left("door"), "two before and one after make three")
        go(10); PadGuard.restart(); assertEquals(20, PadGuard.left("door"))
        now -= 500_000; assertEquals(30, PadGuard.left("door"), "a clock set back makes it no longer than it was, and does not end it")
        assertEquals(0, PadGuard.left("another"), "each pad has its own")
    }

    @Test fun aWaitIsSaidInWordsThatFit() {
        assertEquals("1 second", PadGuard.words(1)); assertEquals("30 seconds", PadGuard.words(30)); assertEquals("5 minutes", PadGuard.words(299))
        assertEquals("30", PadGuard.short(30)); assertEquals("4:59", PadGuard.short(299))
    }

    @Test fun aPickedSizeHoldsForItsFilmOrSeriesOnly() {
        val film = Item("m1"); val one = Item("e1", type = "episode", seriesId = "s1"); val two = Item("e2", type = "episode", seriesId = "s1")
        val sizes = SizeMemory(shelf, "p1")
        sizes.put(film, "720p"); assertEquals("720p", sizes.of(film)); assertNull(sizes.of(Item("m2")))
        sizes.put(one, "480p"); assertEquals("480p", sizes.of(two), "an episode's pick is its series'")
        assertNull(SizeMemory(shelf, "p2").of(film), "another profile has its own")
        sizes.put(film, null); assertNull(sizes.of(film)); assertEquals("480p", sizes.of(one))
    }

    @Test fun theStorageBarShowsWhatElseIsOnTheDevice() {
        val s = sharesOf(used = 10, free = 20, whole = 100)
        assertEquals(0.1f, s.downloads); assertEquals(0.7f, s.other)
        assertEquals(0f, sharesOf(10, 30, 0).other, "a device that does not say has no such part"); assertEquals(0.25f, sharesOf(10, 30, 0).downloads)
        assertEquals(0f, sharesOf(0, 0, 0).downloads)
    }

    @Test fun aChildStandsOnAChildsPagesOnly() {
        KidsMode.on = true
        try {
            assertFalse(KidsMode.opens(Page.History)); assertFalse(KidsMode.opens(Page.Notifications))
            assertTrue(KidsMode.opens(Page.Title("m1", "Night Signal"))); assertTrue(KidsMode.opens(Page.Place(Tab.Downloads)))
        } finally { KidsMode.on = false }
        assertTrue(KidsMode.opens(Page.History))
    }
}
