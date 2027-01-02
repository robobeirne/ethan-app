package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.aurora.silo.CatalogQuery
import app.aurora.silo.HistoryWatch
import app.aurora.silo.Item
import app.aurora.silo.lounge.OnThisDay
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.Today
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/**
 * "On this day" on the demo library, on 8 March 2028. Two demo films keep their anniversary on
 * whatever day it is: Ninefold (2018, ten years) and Meridian (2016, twelve years). A demo series
 * first aired on 8 March, and other titles came out in the days around it.
 */
class OnThisDay058Test : ScreensBase() {
    @Before fun day() {
        Today.now = { LocalDate.of(2028, 3, 8) }
        graph.settings.onThisDay = true
        graph.lounge.historySource = { emptyList() }
    }
    @After fun today() { Today.now = { LocalDate.now() } }

    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
    private fun film(title: String): Item = kotlinx.coroutines.runBlocking { graph.demoCatalog.query(CatalogQuery(type = "movie", limit = 40)).items.first { it.title == title } }

    @Test fun homeShowsTheRowUnderContinueWatchingWithTheRoundYearFirst() {
        show(Route.Main()); settle(3000)
        keys(listOf(Key.DirectionDown, Key.DirectionDown))
        assertTrue("the row is on Home", has("On this day"))
        assertTrue("ten years leads twelve: ${focusedLabel()}", focusedLabel().contains("Ninefold"))
        snap("058-onthisday-home")
        keys(listOf(Key.DirectionRight), 900)
        assertTrue(focusedLabel(), focusedLabel().contains("Meridian"))
        // OK opens the title, and Back lands on its card.
        keys(listOf(Key.DirectionCenter))
        assertEquals(listOf("Title page"), panes())
        back()
        assertTrue("Back lands on the card it left: ${focusedLabel()}", focusedLabel().contains("Meridian"))
    }

    @Test fun switchedOffInSettingsTheRowLeavesHome() {
        graph.settings.onThisDay = false
        show(Route.Main()); settle(3000)
        keys(listOf(Key.DirectionDown, Key.DirectionDown))
        assertFalse(has("On this day"))
        // And the Home rows page is as it was: the row is not listed.
        val listed = kotlinx.coroutines.runBlocking { app.aurora.tv.ui.screens.homeRowsWithOwn(graph).map { it.id } }
        assertFalse("off in Settings, it is not among the rows: $listed", OnThisDay.ROW in listed)
    }

    @Test fun hiddenAmongTheRowsItLeavesHomeAndStaysListed() {
        graph.settings.onThisDayHidden = true
        val listed = kotlinx.coroutines.runBlocking { app.aurora.tv.ui.screens.homeRowsWithOwn(graph) }
        assertTrue("hidden, it is still listed to be shown again", listed.any { it.id == OnThisDay.ROW && it.hidden })
        show(Route.Main()); settle(3000)
        keys(listOf(Key.DirectionDown, Key.DirectionDown))
        assertFalse("hidden, it is off Home", has("On this day"))
    }

    @Test fun theRowIsHiddenAndMovedOnTheHomeRowsPageLikeAnyOther() {
        val server = kotlinx.coroutines.runBlocking { graph.demoCatalog.homeRowSettings().map { it.id } }
        show(Route.HomeRows); settle(2000)
        assertTrue("the row stands among the server's", has("On this day"))
        // Under Continue Watching, as on Home.
        keys(listOf(Key.DirectionDown), 900)
        assertTrue(focusedLabel(), focusedLabel().contains("On this day"))
        snap("058-onthisday-rows")
        // OK picks it up, Down carries it one place, OK puts it down.
        keys(listOf(Key.DirectionCenter, Key.DirectionDown, Key.DirectionCenter), 2000)
        val after = graph.settings.onThisDayAfter
        assertTrue("it stands under the row it was carried past: $after", after.split(",").first() == server[1])
        assertEquals("the server keeps its own rows in their order, and never hears of this one", server, kotlinx.coroutines.runBlocking { graph.demoCatalog.homeRowSettings().map { it.id } })
        assertEquals("Home follows", listOf(server[0], server[1], OnThisDay.ROW), app.aurora.silo.lounge.OwnPlace.join(
            kotlinx.coroutines.runBlocking { graph.demoCatalog.homeRowSettings() }, OnThisDay.ROW, OnThisDay.LABEL, after, false).map { it.id }.take(3))
        // Menu hides it, as it hides any row. The setting stays on, so the row stays in this list to be shown again.
        keys(listOf(Key.Menu), 900)
        rule.onNodeWithText("Hide this row").performClick(); settle(2000)
        assertTrue("hidden here", graph.settings.onThisDayHidden)
        assertTrue("its setting is untouched", graph.settings.onThisDay)
        assertTrue("and it is still listed", has("On this day"))
        snap("058-onthisday-rows-hidden")
    }

    @Test fun thePageShowsTheDayTheWeekAndWhatYouWatched() {
        val seen = film("Glass Orchard").let { it.copy(watch = HistoryWatch(it.id, "2027-03-08T12:00:00Z", 0.0, true)) }
        val older = film("Northbound").let { it.copy(watch = HistoryWatch(it.id, "2025-03-08T12:00:00Z", 0.0, true)) }
        graph.lounge.historySource = { listOf(seen, older) }
        show(Route.OnThisDay); settle(2000)
        assertTrue(has("On this day"))
        assertTrue("the day is named", has("Wednesday 8 March"))
        assertTrue("the round year has the heading", has("Released 10 years ago today"))
        assertTrue(has("Also released on this day"))
        assertTrue("focus opens on the round year's film: ${focusedLabel()}", focusedLabel().contains("Ninefold"))
        snap("058-onthisday-page")
        keys(listOf(Key.DirectionDown, Key.DirectionDown), 1500)
        assertTrue("what was watched a year ago: ${focusedLabel()}", focusedLabel().contains("Glass Orchard"))
        assertTrue(has("A year ago") && has("you watched"))
        snap("058-onthisday-watched")
        keys(listOf(Key.DirectionCenter))
        assertEquals(listOf("Title page"), panes())
        back()
        assertTrue("Back lands on the poster it left: ${focusedLabel()}", focusedLabel().contains("Glass Orchard"))
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown), 1500)
        assertTrue("the week's other days close the page", has("Also this week"))
        snap("058-onthisday-week")
    }

    @Test fun aDayWithNothingFallsBackToItsWeekAndAnEmptyWeekSaysSo() {
        // The demo's own two films follow the date, so a day is quiet only for a shelf without them.
        val book = OnThisDay.book(listOf(film("Glass Orchard")), emptyList(), kotlinx.datetime.LocalDate(2028, 6, 1), kotlinx.datetime.TimeZone.UTC)
        assertTrue(book.empty)
        assertEquals(null, OnThisDay.row(book))
    }
}
