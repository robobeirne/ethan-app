package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.onAllNodesWithText
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.screens.joinLonely
import app.aurora.tv.ui.screens.lonely
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What leads a page: one row where two would hold a card each, the seasons only once they are of use, the Lounge's own first door. */
class LeadingThingTest : ScreensBase() {
    private fun row(id: String, vararg ids: String) = HomeSection(id, id, "continue_watching", items = ids.map { Item(id = it, title = it, type = "movie") })
    private val other = HomeSection("new", "New", "recently_added", items = listOf(Item(id = "z", title = "z", type = "movie")))

    @Test fun aRowOfOneJoinsTheRowBesideIt() {
        val rows = joinLonely(listOf(row("films", "a"), row("series", "b", "c"), other))
        assertEquals(2, rows.size)
        assertEquals(setOf("a", "b", "c"), rows[0].items.map { it.id }.toSet())
        assertEquals("new", rows[1].id)
    }

    @Test fun twoFullRowsStayTwo() = assertEquals(3, joinLonely(listOf(row("films", "a", "b"), row("series", "c", "d"), other)).size)

    @Test fun theNameHoldsWhileThePageIsOpen() {
        assertEquals("two rows stay two when one is left with a single title", 3, joinLonely(listOf(row("films", "a"), row("series", "b", "c"), other), one = false).size)
        assertEquals("one row keeps its name when the other has gone", "Continue watching", joinLonely(listOf(row("series", "b", "c"), other), one = true)[0].title)
        assertEquals(null, lonely(listOf(other)))
    }

    @Test fun oneResumeRowStaysAsItIs() = assertEquals("films", joinLonely(listOf(row("films", "a"), other))[0].id)

    @Test fun theWayDownLeadsOverTheSeasons() {
        show(Route.Details("s0")); settle(1500)
        assertTrue("at rest it says which season, and of how many", rule.onAllNodesWithText(" of ", substring = true).fetchSemanticsNodes().isNotEmpty())
        keys(listOf(Key.DirectionDown), 900)
        val before = focusedLabel()
        val steps = if (before.startsWith("Season")) before else { keys(listOf(Key.DirectionDown), 900); focusedLabel() }
        assertTrue("Down lands on the season that shows: $before, $steps", steps.startsWith("Season"))
        keys(listOf(Key.DirectionDown), 900)
        assertFalse("and one more on an episode: ${focusedLabel()}", focusedLabel().startsWith("Season"))
        keys(listOf(Key.DirectionUp), 900)
        assertTrue("Up from the episodes is the season again: ${focusedLabel()}", focusedLabel().startsWith("Season"))
    }

    @Test fun aSagaOpensOnTheFilmToPlay() {
        val road = kotlinx.coroutines.runBlocking { app.aurora.silo.discover.Sagas.roads(graph.catalog).first { it.owned > 1 } }
        show(Route.Saga(road.saga.id)); settle(1500)
        assertTrue(focusedLabel(), listOf("Next: ", "Start: ", "Resume ").any { focusedLabel().startsWith(it) })
    }
}
