package app.aurora.tv

import androidx.compose.ui.input.key.Key
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Focus is handed on, never lost: what leaves a page gives its place to its neighbour, and Undo gives it back. */
class HandOnTest : ScreensBase() {
    private fun says(word: String) = focusedLabel().contains(word, ignoreCase = true)

    @Test fun theOnlyCardOfARowHandsOnToTheNextRowAndUndoBringsItBack() {
        show(Route.Main(Tab.Home)); settle(1500)
        keys(listOf(Key.DirectionDown), 900)
        val first = focusedLabel()
        keys(listOf(Key.Menu, Key.DirectionDown, Key.DirectionCenter), 1500)
        val next = focusedLabel()
        assertFalse("still on $first", next == first)
        assertFalse("fell to a button: $next", next.contains("Resume") && !next.contains(","))
        // Menu opens the card's own menu, as always, and Undo is its first line.
        assertTrue("the line says how", rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Press Menu for Undo", substring = true)).fetchSemanticsNodes().isNotEmpty())
        keys(listOf(Key.Menu), 900)
        assertTrue("the menu, on Undo: ${focusedLabel()}", focusedLabel().startsWith("Undo"))
        assertTrue("with the card's own lines under it", rule.onAllNodes(androidx.compose.ui.test.hasText("Remove from", substring = true) and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNodes().isNotEmpty())
        keys(listOf(Key.DirectionCenter), 1500)
        assertTrue("Undo landed on ${focusedLabel()}, not $first", focusedLabel() == first)
    }

    @Test fun theBillboardHasItsCardsMenu() {
        show(Route.Main(Tab.Home)); settle(1500)
        keys(listOf(Key.Menu), 900)
        assertTrue(says("Resume") || says("Play"))
        keys(listOf(Key.DirectionDown), 300)
        assertTrue("second line: ${focusedLabel()}", says("Remove from Continue Watching"))
    }

    @Test fun aPosterTakenOffMyListHandsOnToTheNext() {
        show(Route.Main(Tab.MyList)); settle(1500)
        keys(listOf(Key.DirectionDown), 900)
        val first = focusedLabel()
        keys(listOf(Key.Menu), 700)
        repeat(6) { if (!says("My List")) keys(listOf(Key.DirectionDown), 200) }
        assertTrue(focusedLabel(), says("Remove from My List"))
        keys(listOf(Key.DirectionCenter), 2500)
        assertFalse("focus stayed or fell: ${focusedLabel()}", focusedLabel() == first || focusedLabel().startsWith("Saved") || focusedLabel() == "Sort")
    }

    /** Down goes to the episode due. The seasons stand right over it, and the one that shows takes focus. */
    @Test fun upFromAnEpisodeLandsOnTheSeasonThatShows() {
        show(Route.Details("s0")); settle(1500)
        repeat(6) { if (!focusedLabel().startsWith("Episode")) keys(listOf(Key.DirectionDown), 500) }
        assertTrue("landed on ${focusedLabel()}", focusedLabel().startsWith("Episode"))
        keys(listOf(Key.DirectionUp), 500)
        assertTrue("landed on ${focusedLabel()}", says("Season") && says("selected"))
    }

    /** What a grown-up looked for is gone once a child has the remote, words and results alike. */
    @Test fun aSearchDoesNotPassToTheChild() {
        app.aurora.tv.ui.screens.SearchMemo.query = "night"
        app.aurora.tv.ui.screens.SearchMemo.results = listOf(app.aurora.silo.Item(id = "x", title = "Night"))
        graph.settings.kidsMode = "on"; graph.kidsChanged()
        assertTrue(app.aurora.tv.ui.screens.SearchMemo.query.isEmpty() && app.aurora.tv.ui.screens.SearchMemo.results == null)
    }
}
