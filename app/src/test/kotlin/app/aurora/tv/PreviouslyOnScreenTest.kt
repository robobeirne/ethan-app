package app.aurora.tv

import androidx.compose.ui.input.key.Key
import app.aurora.silo.PlayRequest
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.Today
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

private val OK = Key.Enter

/**
 * "Previously on". The demo's history says "The Ninth Precinct" was last watched in the first days of December 2026;
 * these tests start its next episode on 15 January 2027, five weeks on.
 */
class PreviouslyOnScreenTest : UseBase() {
    @Before fun later() { Today.now = { LocalDate.of(2027, 1, 15) }; graph.seriesBook.demoCards = true }
    @After fun today() { Today.now = { LocalDate.now() }; graph.settings.kidsMode = "off"; graph.settings.kidsLevel = "kids" }

    private fun start(request: PlayRequest, ms: Long = 3500) { rule.setContent { AuroraRoot(graph, Route.Player(request)) }; settle(ms) }

    @Test fun afterWeeksAwayTheLastThreeEpisodesComeFirst() {
        start(PlayRequest("s4e2x3"))
        settle(1500)
        snap("058-previously-card")
        assertTrue("${all()}", has("Previously on") && has("The Ninth Precinct"))
        assertTrue("${all()}", has("weeks since you last watched. Here is where you left off."))
        assertTrue("the three watched last, oldest first: ${all()}", listOf("S1:E8", "S2:E1", "S2:E2").all { e -> all().any { it.startsWith(e) } })
        assertEquals("Play has the focus", "Resume S2:E3", focusedLabel())
        assertTrue("no word runs out of its box: ${cut()}", cut().none { "since you last" in it || it.startsWith("S") })
        assertFalse("the film has not begun behind the card", has("OK plays on") || has("Pause"))
    }

    @Test fun playStartsTheEpisode() {
        start(PlayRequest("s4e2x3"))
        keys(listOf(OK), 3000)
        assertFalse("${all()}", has("Previously on"))
        assertEquals(listOf("Player"), panes())
    }

    @Test fun theCardComesOnceAndTheNextStartGoesStraightIn() {
        start(PlayRequest("s4e2x3"))
        assertTrue(has("Previously on"))
        keys(listOf(OK), 2500)
        assertTrue("greeted: nothing more is asked for this series", graph.seriesBook.plain(PlayRequest("s4e2x4")))
        assertTrue(graph.seriesBook.plain(PlayRequest("s4e2x3")))
    }

    @Test fun backLeavesWithoutPlaying() {
        show(Route.Details("s4")); settle(2000)
        keys(listOf(OK), 3500)
        assertTrue("from the page's own Play: ${all()}", has("Previously on"))
        back(2500)
        assertFalse(has("Previously on"))
        assertEquals("and the page has its button back", "Resume S2:E3", focusedLabel().substringBefore(","))
    }

    @Test fun skipThisNextTimeTurnsItOffAndPlays() {
        start(PlayRequest("s4e2x3"))
        keys(listOf(Key.DirectionRight), 500)
        assertEquals("Skip this next time", focusedLabel())
        snap("058-previously-skip")
        keys(listOf(OK), 300)
        assertFalse("the setting is off", graph.settings.previouslyOn)
        assertTrue("${app.aurora.tv.ui.components.Toast.message}", app.aurora.tv.ui.components.Toast.message.orEmpty().contains("is off. Settings, Title pages turns it back on."))
        settle(2500)
        assertFalse("the card has gone: ${all()}", has("Here is where you left off"))
        assertEquals(listOf("Player"), panes())
    }

    @Test fun atTheStartOfASeasonTheSeasonBeforeIsShownAndWhatWasSkippedStaysUntold() {
        start(PlayRequest("s4e3x1"))
        settle(1500)
        snap("058-previously-season")
        assertTrue("${all()}", has("Here is how Season 2 ended."))
        assertTrue(listOf("S2:E6", "S2:E7", "S2:E8").all { e -> all().any { it.startsWith(e) } })
        assertEquals("unwatched, so untold", 3, all().count { it == "You have not watched this one." })
        assertEquals("Play S3:E1", focusedLabel())
    }

    @Test fun aSeriesWatchedLatelyStartsAtOnce() {
        Today.now = { LocalDate.of(2026, 12, 20) }
        start(PlayRequest("s4e2x3"))
        assertFalse("${all()}", has("Previously on"))
        assertEquals(listOf("Player"), panes())
    }

    @Test fun theFirstEpisodeOfASeriesNeverHasOne() {
        start(PlayRequest("s4e1x1"))
        assertFalse("${all()}", has("Previously on"))
    }

    @Test fun aFilmStartsAtOnce() {
        start(PlayRequest("m0"))
        assertFalse(has("Previously on"))
        assertEquals(listOf("Player"), panes())
    }

    @Test fun aShuffleAndAChannelAreNeverHeld() {
        assertTrue(graph.seriesBook.plain(PlayRequest("s4e2x3", shuffleId = "x")))
        assertTrue(graph.seriesBook.plain(PlayRequest("s4e2x3", channelId = "c")))
        assertFalse("a start by hand is asked about", graph.seriesBook.plain(PlayRequest("s4e2x3")))
    }

    @Test fun turnedOffNoStartIsHeld() {
        graph.settings.previouslyOn = false
        start(PlayRequest("s4e2x3"))
        assertFalse(has("Previously on"))
    }

    @Test fun smallChildrenNeverSeeOneAndOlderOnesDo() {
        graph.settings.kidsMode = "on"; graph.settings.kidsLevel = "little"; graph.kidsChanged()
        assertTrue("little ones", graph.seriesBook.plain(PlayRequest("s4e2x3")))
        graph.settings.kidsLevel = "older"; graph.kidsChanged()
        assertFalse("older kids are asked about as anyone", graph.seriesBook.plain(PlayRequest("s4e2x3")))
        graph.settings.kidsMode = "off"; graph.kidsChanged()
    }

    @Test fun simpleModeNeverShowsOne() {
        graph.settings.simpleMode = true
        try { assertTrue(graph.seriesBook.plain(PlayRequest("s4e2x3"))) } finally { graph.settings.simpleMode = false }
    }

    @Test fun theDemoByItselfShowsNone() {
        graph.seriesBook.demoCards = false
        start(PlayRequest("s4e2x3"))
        assertFalse("its history stands still: ${all()}", has("Previously on"))
    }
}
