package app.aurora.tv

import app.aurora.silo.CastMember
import app.aurora.silo.CrewMember
import app.aurora.silo.Item
import app.aurora.silo.Profile
import app.aurora.silo.SubtitleTrack
import app.aurora.tv.ui.components.Undo
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.player.plainNames
import app.aurora.tv.ui.player.subtitlePlainly
import app.aurora.tv.ui.screens.GrownUpSum
import app.aurora.tv.ui.screens.PinTries
import app.aurora.tv.ui.screens.SettingsPages
import app.aurora.tv.ui.screens.wayBack
import app.aurora.tv.ui.screens.whyFound
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rules of round seven that need no screen. */
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class RoundSevenUseRulesTest {
    private val real = Undo.clock
    @After fun clockBack() { Undo.flush(); Undo.clock = real }

    @Test fun theSumIsPastTheTimesTablesAndAlwaysTwoDigits() {
        val all = GrownUpSum.all
        assertTrue("${all.size} sums", all.size >= 35)
        all.forEach { s -> assertTrue("$s", s.answer in 36..98 && s.b in 12..29 && s.b % 10 != 0 && s.answer != 11) }
        val seen = (0L until all.size).map { GrownUpSum.of(it) }
        assertEquals("every sum has its turn before one comes back", all.size, seen.map { it.text }.toSet().size)
        assertTrue("two visits in a row share no answer", seen.zipWithNext().all { (a, b) -> a.answer != b.answer })
        GrownUpSum.of(-5); GrownUpSum.of(Long.MAX_VALUE)
    }

    @Test fun threeWrongSumsCloseThePad() {
        var saved = ""
        repeat(2) { saved = PinTries.wrong(saved, 1_000, PinTries.SUM_FREE) }
        assertEquals(0L, PinTries.left(saved, 1_000))
        saved = PinTries.wrong(saved, 1_000, PinTries.SUM_FREE)
        assertEquals(60_000L, PinTries.left(saved, 1_000))
    }

    @Test fun thePagesBehindAGrownUpsDoor() {
        listOf(Route.KidsSetup, Route.SettingsPage("playback"), Route.SimpleSetup, Route.Main(Tab.Settings)).forEach { assertTrue("$it", behindDoor(it)) }
        listOf(Route.Main(), Route.Main(Tab.Films), Route.Details("m1")).forEach { assertFalse("$it", behindDoor(it)) }
    }

    @Test fun anUndoOutlivesItsPageForTwelveSeconds() {
        var now = 0L; Undo.clock = { now }
        var back = 0
        Undo.after("Rated") { back++ }
        Undo.on("home"); now = 11_000; Undo.on("details")
        assertTrue("another page, still in time", Undo.take()); assertEquals(1, back)
        Undo.after("Rated") { back++ }; Undo.on("home"); now += 13_000; Undo.on("details")
        assertFalse("too late there", Undo.take()); assertEquals(1, back)
        Undo.after("Rated") { back++ }; Undo.on("home"); now += 60_000; Undo.on("home")
        assertTrue("on its own page it waits", Undo.take())
    }

    @Test fun aSwitchSaysTheWayBack() {
        val alex = Profile("p1", "Alex"); val locked = Profile("p2", "Sam", hasPin = true)
        assertTrue("PIN" in wayBack(alex, locked, false))
        assertTrue("menu" in wayBack(alex, locked, true))
        assertEquals("Alex is watching now.", wayBack(alex, null, false))
    }

    @Test fun aResultSaysWhyItCameUp() {
        val film = Item(id = "m", type = "movie", title = "Ninefold", genres = listOf("Mystery"), cast = listOf(CastMember("Mei Tan", "Ada")), crew = listOf(CrewMember("Ola Berg", "Director")))
        assertNull("the title says it", whyFound(film, "nine"))
        assertEquals("With Mei Tan", whyFound(film, "me"))
        assertEquals("Directed by Ola Berg", whyFound(film, "berg"))
        assertEquals("Genre: Mystery", whyFound(film, "myst"))
        assertNull(whyFound(film, "")); assertNull("nothing to claim", whyFound(film, "zz"))
    }

    @Test fun twoEnglishSubtitlesAreToldApartByName() {
        val names = plainNames(listOf(SubtitleTrack("a", 0, language = "en"), SubtitleTrack("b", 1, language = "en", hearingImpaired = true)))
        assertEquals(listOf("English", "English, sounds described"), names)
        assertEquals("", subtitlePlainly(SubtitleTrack("b", 1, language = "en", hearingImpaired = true)))
    }

    @Test fun eachSettingHasOneHome() {
        val lines = SettingsPages.hubs.flatMap { h -> h.lines.filter { !it.startsWith("#") && !it.startsWith("@") } }
        assertEquals("a setting stands twice", emptyList<String>(), lines.groupBy { it }.filter { it.value.size > 1 }.keys.toList())
        val links = SettingsPages.hubs.flatMap { h -> h.lines.filter { it.startsWith("@") } }
        assertTrue(links.isNotEmpty()); links.forEach { assertTrue("$it leads nowhere", it.drop(1) in lines) }
    }
}
