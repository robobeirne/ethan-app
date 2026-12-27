package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import app.aurora.tv.ui.nav.Lift
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** As a page opens only its picture moves. What stands under its words is built once the picture is there, and nobody who is quick waits for it. */
@OptIn(ExperimentalTestApi::class)
class PageTurnTest : UseBase() {
    @After fun calm() { rule.mainClock.autoAdvance = true; Lift.strained = false; Lift.flying = false; Lift.keep(emptySet()) }

    private fun there(t: String) = rule.onAllNodes(hasText(t) or hasContentDescription(t), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun row() = there("More like this") || rule.onAllNodes(hasText("Season", substring = true), useUnmergedTree = true).fetchSemanticsNodes().any { it.boundsInRoot.top > 700 }
    /** Past Resume and the two rows where OK plays, to one where OK opens the title. */
    private fun toACard() = keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionRight), 1200)
    private fun press(k: Key) { rule.onRoot().performKeyInput { pressKey(k) } }

    /** Frame by frame from the press: whether the picture travels, and whether the row is there. */
    private fun open(frames: Int, name: String? = null, each: (Int) -> Unit = {}): List<Pair<Boolean, Boolean>> {
        rule.mainClock.autoAdvance = false
        press(Key.Enter)
        return List(frames) { i ->
            Thread.sleep(8); rule.mainClock.advanceTimeBy(16); rule.waitForIdle(); each(i)
            if (name != null && i % 6 == 5) snap("turn-$name-${100 + i}")
            Lift.flying to row()
        }.also { rule.mainClock.autoAdvance = true }
    }

    @Test fun onlyThePictureMovesAndTheRowComesAfter() {
        show(Route.Main(Tab.Home)); toACard()
        val seen = open(150, "open")
        assertTrue("a picture travelled: $seen", seen.count { it.first } >= 20)
        assertTrue("no row while it did: $seen", seen.none { it.first && it.second })
        assertTrue("and the row is there after: $seen", seen.last().second)
        assertFalse(Lift.flying)
        // The page beneath, its own row and all, is as it was.
        settle(1500); snap("turn-open-end")
        back(2500); assertFalse(Lift.flying)
        assertTrue("focus is back on a card: ${focusedLabel()}", focused().size == 1)
    }

    /** Down, Down in the first half second still lands on the row. */
    @Test fun aQuickHandIsNotKeptWaiting() {
        show(Route.Main(Tab.Home)); toACard()
        // Once, so the page is at hand and its buttons are there from the first frame.
        keys(listOf(Key.Enter), 2500); back(2500)
        var early = false
        open(40) { i -> if (i == 12) press(Key.DirectionDown); if (Lift.flying && row()) early = true }
        assertTrue("a key brings the row at once", early)
        keys(listOf(Key.DirectionDown, Key.DirectionDown), 1500)
        assertTrue("the remote is among the cards: ${focusedLabel()} ${focused()}", focused().single().top > 400)
    }

    /** A page come back to has its row in its first frame: the card it was left from is there to take focus. */
    @Test fun aPageComeBackToIsWhole() {
        show(Route.Main(Tab.Home)); toACard(); keys(listOf(Key.Enter), 3000)
        keys(listOf(Key.DirectionDown, Key.DirectionDown), 1500)
        val card = focusedLabel()
        keys(listOf(Key.Enter), 3000)
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        repeat(3) { rule.mainClock.advanceTimeBy(16); rule.waitForIdle() }
        assertTrue("the row at once", row())
        rule.mainClock.autoAdvance = true; settle(2000)
        assertEquals(card, focusedLabel())
    }

    /** Back to Home is back to the same row, also where another row holds the same film: the next card to the right is the one it was. */
    @Test fun backToHomeIsBackToTheSameRow() {
        show(Route.Main(Tab.Home)); toACard()
        keys(listOf(Key.DirectionRight, Key.DirectionRight), 1200); val card = focusedLabel()
        keys(listOf(Key.DirectionRight), 1200); val next = focusedLabel(); keys(listOf(Key.DirectionLeft), 1200)
        assertEquals(card, focusedLabel())
        keys(listOf(Key.Enter), 3000); back(2500)
        assertEquals(card, focusedLabel())
        keys(listOf(Key.DirectionRight), 1200)
        assertEquals("the row it was left in", next, focusedLabel())
    }

    /** The same for a series and its episodes: back from the film, the remote is on the episode it was started from. */
    @Test fun backFromAnEpisodeIsOnThatEpisode() {
        show(Route.Details("s0")); keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionRight), 1500)
        val card = focusedLabel(); assertTrue(card, card.startsWith("Episode"))
        keys(listOf(Key.Enter), 3000); backOutOfPlayer(); settle(3000)
        assertEquals(card, focusedLabel())
    }

    @Test fun whereNothingTravelsNothingWaits() {
        Lift.strained = true
        show(Route.Main(Tab.Home)); toACard()
        val seen = open(30)
        assertTrue("$seen", seen.none { it.first })
        rule.mainClock.autoAdvance = true; settle(1500); assertTrue(row())
    }

    /** A clock which has begun anew leaves an old move far ahead. It held every answer back for 380 ms, and a slow machine then missed what a test looked for. */
    @Test fun aMoveFromAnotherClockHoldsNothingBack() {
        Lift.strained = false
        Lift.moves(Lift.FLY_MS); assertTrue("a move of now counts", Lift.moving)
        Lift.moves(9_000); assertFalse("no move takes this long", Lift.moving)
        Lift.moves(0); assertFalse(Lift.moving)
    }
}
