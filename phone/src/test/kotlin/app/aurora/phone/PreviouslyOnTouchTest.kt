package app.aurora.phone

import androidx.compose.ui.test.ExperimentalTestApi
import app.aurora.silo.PlayRequest
import app.aurora.touch.Previously
import app.aurora.touch.SeriesRoom
import app.aurora.touch.SeriesSet
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/**
 * "Previously on": the card before an episode started by hand after weeks away. The demo's history ends in early
 * December 2026; these start an episode on 15 January 2027. The demo shows no card by itself, so each test asks for it.
 */
@OptIn(ExperimentalTestApi::class)
abstract class PreviouslyOnTouchBase(device: String) : SeriesTouchBase(device, "previously") {
    private fun begin(id: String, day: LocalDate = LocalDate(2027, 1, 15)) {
        start()
        SeriesSet.today = { day }
        SeriesRoom.desk(env).demoCards = true
        val item = kotlinx.coroutines.runBlocking { graph.demoCatalog.item(id) }
        rule.runOnUiThread { env.play(item, PlayRequest(id)) }
        // The desk asks the library what it needs, a moment at most.
        repeat(30) { Thread.sleep(50); rule.mainClock.advanceTimeBy(100); rule.waitForIdle() }
    }

    @Test fun afterWeeksAwayTheLastThreeEpisodesComeFirst() {
        begin("s4e2x3")
        waitFor("Previously on"); snap("card")
        assertTrue("${all()}", shows("The Ninth Precinct") && shows("5 weeks since you last watched. Here is where you left off."))
        assertTrue("the three watched last, oldest first: ${all()}", listOf("S1:E8", "S2:E1", "S2:E2").all { e -> all().any { it.startsWith(e) } })
        assertTrue("nothing plays behind the card", played.isEmpty())
        tap("Resume S2:E3"); gone("Previously on")
        assertEquals(listOf("s4e2x3"), played.map { it.contentId })
    }

    @Test fun theCardComesOnceAndTheNextStartGoesStraightIn() {
        begin("s4e2x3")
        waitFor("Previously on"); tap("Resume S2:E3"); gone("Previously on")
        val next = kotlinx.coroutines.runBlocking { graph.demoCatalog.item("s4e2x4") }
        rule.runOnUiThread { env.play(next, PlayRequest("s4e2x4")) }
        rule.waitForIdle()
        assertEquals("greeted: the next episode starts at once", listOf("s4e2x3", "s4e2x4"), played.map { it.contentId })
        assertFalse(shows("Previously on"))
    }

    @Test fun closingTheCardPlaysNothing() {
        begin("s4e2x3")
        waitFor("Previously on")
        rule.runOnUiThread { Previously.drop() }; gone("Previously on")
        assertTrue(played.isEmpty())
    }

    @Test fun skipThisNextTimeTurnsItOffAndPlays() {
        begin("s4e2x3")
        waitFor("Skip this next time"); tap("Skip this next time")
        waitFor("is off. Settings, Cards and title pages turns it back on.")
        assertFalse("the setting is off", SeriesSet.previouslyOn)
        assertEquals("false", kept["prefs.p1.previouslyOn"])
        assertEquals(listOf("s4e2x3"), played.map { it.contentId })
    }

    @Test fun atTheStartOfASeasonTheSeasonBeforeIsShown() {
        begin("s4e3x1")
        waitFor("Here is how Season 2 ended."); snap("season")
        assertTrue(listOf("S2:E6", "S2:E7", "S2:E8").all { e -> all().any { it.startsWith(e) } })
        assertTrue("${all()}", shows("Play S3:E1"))
    }

    @Test fun aSeriesWatchedLatelyStartsAtOnce() {
        begin("s4e2x3", LocalDate(2026, 12, 20))
        assertFalse("${all()}", shows("Previously on"))
        assertEquals(listOf("s4e2x3"), played.map { it.contentId })
    }

    @Test fun aFilmAndAFirstEpisodeStartAtOnce() {
        begin("m0")
        assertEquals(listOf("m0"), played.map { it.contentId })
        val first = kotlinx.coroutines.runBlocking { graph.demoCatalog.item("s4e1x1") }
        rule.runOnUiThread { env.play(first, PlayRequest("s4e1x1")) }
        repeat(30) { Thread.sleep(50); rule.mainClock.advanceTimeBy(100); rule.waitForIdle() }
        assertFalse(shows("Previously on"))
        assertEquals(listOf("m0", "s4e1x1"), played.map { it.contentId })
    }

    @Test fun turnedOffNoStartIsHeld() {
        kept["prefs.p1.previouslyOn"] = "false"
        begin("s4e2x3")
        assertFalse(shows("Previously on"))
        assertEquals(listOf("s4e2x3"), played.map { it.contentId })
    }

    @Test fun theDemoByItselfShowsNoCard() {
        start()
        SeriesSet.today = { LocalDate(2027, 1, 15) }
        val item = kotlinx.coroutines.runBlocking { graph.demoCatalog.item("s4e2x3") }
        rule.runOnUiThread { env.play(item, PlayRequest("s4e2x3")) }
        rule.waitForIdle()
        assertEquals(listOf("s4e2x3"), played.map { it.contentId })
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhonePreviouslyOnTouchTest : PreviouslyOnTouchBase("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletPreviouslyOnTouchTest : PreviouslyOnTouchBase("tablet")
