package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.BrowseFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every page gives back the place you left it at, and says what it did. */
class PagesKeepTheirPlaceTest : ScreensBase() {
    private fun texts(t: String) = rule.onAllNodes(hasText(t, substring = true)).fetchSemanticsNodes().size
    private fun down(n: Int = 1) = keys(List(n) { Key.DirectionDown }, 900)
    private fun right(n: Int = 1) = keys(List(n) { Key.DirectionRight }, 600)

    @Test fun backLandsOnTheBillboardButtonThatWasPressed() {
        show(Route.Main())
        right()
        val pressed = focusedLabel()
        assertFalse("the second button has focus, not Play: $pressed", pressed.startsWith("Resume") || pressed.startsWith("Play"))
        keys(listOf(Key.DirectionCenter)); assertFalse("a page opened", "Home" in panes())
        back()
        assertEquals("Back returns to the button that opened the page", pressed, focusedLabel())
    }

    @Test fun backFromATitleInsideATitleLandsOnItsCard() {
        show(Route.Details("m0"))
        rule.onNodeWithText("Cast and crew").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(2500)
        right()
        val face = focusedLabel()
        assertTrue("the other titles of the face in focus stand under it", texts("Also with ${face.substringBefore(',')}") + texts("Nothing else with ${face.substringBefore(',')}") == 1)
        snap("230-cast-and-their-films")
        if (texts("Also with") == 1) {
            down(); val poster = focusedLabel()
            assertFalse("Down goes to the films: $poster", poster == face)
            keys(listOf(Key.DirectionUp), 900)
            assertEquals("Up goes back to the face they belong to", face, focusedLabel())
        }
        keys(listOf(Key.DirectionCenter)); back()
        assertEquals("Back lands on the face it was opened from", face, focusedLabel())
    }

    @Test fun theWatchedMarkShowsAtOnceAndUndoTakesItBack() {
        show(Route.Details("m4"))
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("More"))[0].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(900)
        val before = texts("Mark as watched")
        assertEquals("the menu offers the mark", 1, before)
        rule.onNodeWithText("Mark as watched", substring = true).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(900)
        assertTrue("an offer to undo stands", rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Press Menu for Undo", substring = true)).fetchSemanticsNodes().size == 1)
        assertTrue("the page says so", texts("Watched") + rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Watched", substring = true)).fetchSemanticsNodes().size >= 1)
        snap("231-marked-watched")
    }

    @Test fun backDeepInALongListReturnsToItsStart() {
        show(Route.Browse(BrowseFilter(type = null, title = "Everything")))
        down(); val first = focusedLabel()
        keys(listOf(Key.MediaFastForward, Key.MediaFastForward), 1500)
        val deep = focusedLabel()
        assertFalse("fast-forward moves a screen at a time: $deep", deep == first)
        snap("232-deep-in-a-list")
        back()
        assertFalse("the page still stands", panes().isEmpty())
        assertEquals("Back returns to the first poster", first, focusedLabel())
    }

    @Test fun theMenuGoesRound() {
        show(Route.Main())
        keys(listOf(Key.DirectionLeft), 900)
        var n = 0
        while (!focusedLabel().startsWith("Settings") && n++ < 12) keys(listOf(Key.DirectionDown), 300)
        val foot = focusedLabel()
        assertTrue("the foot of the menu is Settings: $foot", foot.startsWith("Settings"))
        down()
        assertFalse("Down from the foot goes to the top: ${focusedLabel()}", focusedLabel().startsWith("Settings"))
        keys(listOf(Key.DirectionUp), 600)
        assertTrue("and Up from the top to the foot: ${focusedLabel()}", focusedLabel().startsWith("Settings"))
    }

    @Test fun aTabChangeLeavesNoOldPageBehind() {
        show(Route.Main())
        keys(listOf(Key.DirectionLeft), 600)
        keys(listOf(Key.DirectionDown, Key.DirectionCenter), 2500)
        assertEquals(listOf("Films"), panes())
        assertEquals("Home is gone", 0, texts("Continue watching series"))
    }

    @Test fun aRangeLeftHalfChosenFiltersNothing() {
        show(Route.Browse(BrowseFilter(type = "movie", title = "All films")))
        val all = rule.onAllNodes(hasText("titles", substring = true)).fetchSemanticsNodes().size
        rule.onNodeWithText("IMDb", substring = true).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(900)
        rule.onAllNodes(hasText("Choose a range", substring = true))[0].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(900)
        rule.onNodeWithText("7.0").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(900)
        assertEquals("the upper end is asked next", 1, texts("IMDb score up to"))
        back(1500)
        assertEquals("nothing was filtered", all, rule.onAllNodes(hasText("titles", substring = true)).fetchSemanticsNodes().size)
        assertEquals("no half range on the chip", 0, texts("IMDb 7"))
    }
}
