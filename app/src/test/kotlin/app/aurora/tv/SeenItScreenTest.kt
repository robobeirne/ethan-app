package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import app.aurora.silo.CatalogQuery
import app.aurora.silo.Rules
import app.aurora.silo.lounge.SeenDeck
import app.aurora.silo.lounge.Swipe
import app.aurora.tv.ui.components.Undo
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.screens.PassportKept
import app.aurora.tv.ui.screens.SeenItKept
import app.aurora.tv.ui.theme.Today
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** "Seen it?", driven with the remote against the demo library. */
@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
class SeenItScreenTest : ScreensBase() {
    @Before fun fresh() { SeenItKept.forget(); PassportKept.forget(); Today.now = { LocalDate.of(2026, 12, 9) } }
    @After fun today() { Today.now = { LocalDate.now() } }

    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
    private fun item(id: String) = runBlocking { graph.demoCatalog.item(id) }
    private fun top() = SeenItKept.sitting!!.card!!
    /** What has been told to Silo so far: the answer before the last is sent when the next one is given. */
    private fun sendAll() { rule.runOnUiThread { Undo.flush() }; settle(800) }

    @Test fun theFourWaysEachDoWhatTheySay() {
        show(Route.SeenIt); settle(2000)
        assertTrue(has("SEEN IT?"))
        assertTrue(has("Card 1 of "))
        listOf("Seen it", "Not for me", "My List", "Skip").forEach { assertTrue("no legend for $it", has(it)) }
        val first = top()
        assertTrue(focusedLabel(), focusedLabel().startsWith("${first.title}. Right for Seen it, left for Not for me, up for My List, down to skip."))
        snap("058-seen-card")

        keys(listOf(Key.DirectionRight), after = 800)
        val second = top()
        assertNotEquals(first.id, second.id)
        assertTrue(has("Card 2 of "))
        assertFalse("the last answer waits, so it can be taken back", item(first.id).played)
        snap("058-seen-undo-offer")

        keys(listOf(Key.DirectionUp), after = 800)
        val third = top()
        assertTrue("the answer before the last has reached Silo", item(first.id).played)
        assertNull("a mark is no resume point", item(first.id).progress)

        keys(listOf(Key.DirectionLeft), after = 800)
        val fourth = top()
        assertTrue(item(second.id).userState!!.inWatchlist)

        keys(listOf(Key.DirectionDown), after = 800)
        assertTrue(item(third.id).userState!!.notInterested)
        assertFalse("Not for me hides nothing from the library", runBlocking { graph.demoCatalog.item(third.id) }.title.isEmpty())
        sendAll()
        assertFalse(item(fourth.id).let { it.played || it.userState!!.inWatchlist || it.userState!!.notInterested })
        assertEquals("the skipped film waits at the back next time", listOf(fourth.id), graph.settings.seenSkipped.split('\u001f').filter { it.isNotEmpty() })
        assertEquals(listOf(Swipe.Seen, Swipe.MyList, Swipe.NotForMe, Swipe.Skip), SeenItKept.sitting!!.answers.map { it.swipe })
    }

    @Test fun menuTakesTheLastCardBackAndNothingReachesSilo() {
        show(Route.SeenIt); settle(2000)
        val first = top()
        keys(listOf(Key.DirectionRight), after = 800)
        assertNotEquals(first.id, top().id)
        keys(listOf(Key.Menu), after = 800)
        assertTrue("the Menu key offers the card back", has("Undo"))
        snap("058-seen-undo")
        keys(listOf(Key.Enter), after = 1200)
        assertEquals("the card lies on top again", first.id, top().id)
        assertTrue(has("Card 1 of "))
        sendAll()
        assertFalse("Silo never heard of it: nothing in the history to clear up", item(first.id).played)
        assertTrue(focusedLabel(), focusedLabel().startsWith(first.title))
    }

    @Test fun aKeyHeldDownAnswersOneCardOnly() {
        show(Route.SeenIt); settle(2000)
        val first = top()
        rule.onRoot().performKeyInput { keyDown(Key.DirectionRight) }
        rule.runOnUiThread {
            // What a held key sends after the first press: the same key, counted.
            repeat(6) { rule.activity.dispatchKeyEvent(android.view.KeyEvent(0L, 0L, android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DPAD_RIGHT, it + 1)) }
        }
        rule.onRoot().performKeyInput { keyUp(Key.DirectionRight) }
        settle(800)
        assertEquals(1, SeenItKept.sitting!!.answers.size)
        assertEquals(first.id, SeenItKept.sitting!!.answers.single().item.id)
    }

    @Test fun okOpensTheFilmAndBackFindsTheSameCard() {
        show(Route.SeenIt); settle(2000)
        keys(listOf(Key.DirectionDown), after = 800)
        val card = top()
        keys(listOf(Key.Enter))
        assertFalse(has("SEEN IT?"))
        back()
        assertTrue(has("Card 2 of "))
        assertEquals(card.id, top().id)
        assertTrue(focusedLabel(), focusedLabel().startsWith(card.title))
    }

    @Test fun theSittingEndsWithItsCount() {
        show(Route.SeenIt); settle(2000)
        val n = SeenItKept.sitting!!.cards.size
        assertTrue("the demo shelf deals a full hand or all it has: $n", n in 4..SeenDeck.SITTING)
        // Two seen, one for My List, one turned down, the rest passed.
        val ways = listOf(Key.DirectionRight, Key.DirectionRight, Key.DirectionUp, Key.DirectionLeft) + List(n - 4) { Key.DirectionDown }
        ways.forEach { keys(listOf(it), after = 200) }
        settle(1500)
        assertTrue(has("THAT’S THE SITTING"))
        assertTrue(has("2 seen, 1 for My List, 1 not for you"))
        assertEquals("Another ${SeenDeck.SITTING}", focusedLabel())
        snap("058-seen-closing")
        // Another sitting deals what was passed over, and nothing that was answered.
        keys(listOf(Key.Enter), after = 2500)
        assertTrue(has("Card 1 of ${n - 4}"))
        val again = SeenItKept.sitting!!.cards.map { it.id }
        assertEquals(n - 4, again.size)
        val unwatched = runBlocking { graph.demoCatalog.query(CatalogQuery(type = "movie", rules = listOf(Rules.watched(false)), limit = 100)).items.map { it.id } }
        assertTrue(unwatched.containsAll(again))
    }
}
