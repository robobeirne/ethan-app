package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.screens.joinLonely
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

    @Test fun oneResumeRowStaysAsItIs() = assertEquals("films", joinLonely(listOf(row("films", "a"), other))[0].id)

    @Test fun theSeasonsComeUpAmongTheEpisodes() {
        show(Route.Details("s0")); settle(1500)
        rule.onAllNodesWithText("Season 2").assertCountEquals(0)
        keys(listOf(Key.DirectionDown, Key.DirectionDown), 900)
        val at = focusedLabel()
        assertFalse("Down lands on an episode, not on a season: $at", at.startsWith("Season"))
        assertTrue(rule.onAllNodesWithText("Season 2").fetchSemanticsNodes().isNotEmpty())
        keys(listOf(Key.DirectionUp), 900)
        assertTrue("Up from the episodes reaches the seasons: ${focusedLabel()}", focusedLabel().startsWith("Season"))
    }

    @Test fun aSagaOpensOnTheFilmToPlay() {
        val road = kotlinx.coroutines.runBlocking { app.aurora.silo.discover.Sagas.roads(graph.catalog).first { it.owned > 1 } }
        show(Route.Saga(road.saga.id)); settle(1500)
        assertTrue(focusedLabel(), listOf("Next: ", "Start: ", "Resume ").any { focusedLabel().startsWith(it) })
    }
}
