package app.aurora.touch

import app.aurora.silo.lounge.StillWatching
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

/** Round ten: Settings behind the door, the time a question waits, one line for a setting, and the order of the rail. */
class RoundTenRulesTest {
    @AfterTest fun over() { KidsMode.on = false; Proof.drop(); Proof.clock = kotlin.time.TimeSource.Monotonic; Proof.wall = { 0L } }

    /** A notice or a link that was still there when the device changed hands leads nowhere. */
    @Test fun inKidsModeOnlyTheDoorLeadsToSettings() {
        val nav = Nav(Gate.Library); KidsMode.on = true
        nav.open(Page.Settings("downloads")); assertTrue(nav.pages.isEmpty())
        nav.open(Page.Places); assertEquals(1, nav.pages.size)
        KidsMode.on = false; nav.open(Page.Settings()); KidsMode.on = true
        nav.open(Page.Settings("kids")); assertEquals(Page.Settings("kids"), nav.pages.last(), "a grown-up inside goes on")
        nav.lock(); assertEquals(listOf<Page>(Page.Places), nav.pages.toList())
    }

    @Test fun theQuestionForThePasswordWaitsTwoMinutes() {
        val clock = TestTimeSource(); var wall = 1_000_000L; Proof.clock = clock; Proof.wall = { wall }
        fun away(seconds: Int, set: Long = seconds * 1000L): Boolean { Proof.password("It opens the door.") {}; Proof.leave(); clock += seconds.seconds; wall += set; Proof.back(); return Proof.waits }
        assertTrue(away(0)); assertTrue(away(119)); assertFalse(away(120)); assertFalse(away(600))
        assertFalse(away(5, 600_000), "the device slept, and the clock of the app with it")
        assertFalse(away(5, -60_000), "a clock set back buys no time")
        Proof.back(); assertFalse(Proof.waits, "nothing comes back by itself")
    }

    @Test fun aParagraphIsOneLineAndTheRest() {
        assertEquals("Lifts speech and holds down loud effects." to null, briefly("Lifts speech and holds down loud effects."))
        val long = "A Home made for a child. " + "It holds only what is right for them. ".repeat(4).trim()
        val (line, more) = briefly(long)
        assertEquals("A Home made for a child.", line); assertEquals(long, "$line $more")
        assertNull(briefly("One sentence that goes on and on without a stop ".repeat(3)).second)
    }

    @Test fun theRailBeginsAsThePhoneDoes() {
        assertEquals(listOf(Tab.Home, Tab.Search, Tab.Films, Tab.Series), Tab.rail.take(4))
        assertFalse(Tab.More in Tab.rail)
    }

    /** Three episodes nobody touched, as the setting begins, and the counts are the TV's. */
    @Test fun thePlayerAsksAfterThree() {
        assertTrue(Prefs.stillEpisodes in StillWatching.counts)
        fun asks(done: Int) = StillWatching.ask(done, 0, STILL_HOURS, 3)
        assertFalse(asks(0)); assertFalse(asks(1)); assertTrue(asks(2))
        assertFalse(StillWatching.ask(9, 0, STILL_HOURS, 0), "never means never, for as long as somebody was here")
    }
}
