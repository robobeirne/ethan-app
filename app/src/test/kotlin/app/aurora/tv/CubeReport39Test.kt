package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import app.aurora.tv.ui.nav.Route
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import app.aurora.silo.Item
import app.aurora.silo.lounge.LiveStats
import app.aurora.tv.ui.player.StalledCurtain
import app.aurora.tv.ui.player.Stuck
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Faults a Fire TV Cube reported on 0.39.0, each held here by the rule or the screen which answers it. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class CubeReport39Test {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun settle(ms: Long = 1500) {
        repeat((ms / 100).toInt()) { i ->
            Thread.sleep(100); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            if (i % 5 == 4) rule.onRoot().captureToImage()
        }
    }
    private val graph: Graph get() = (androidx.test.core.app.ApplicationProvider.getApplicationContext<AuroraApp>()).graph

    @OptIn(coil3.annotation.DelicateCoilApi::class)
    @org.junit.Before fun setUp() {
        coil3.SingletonImageLoader.reset()
        // An offer to undo from the test before would take this one's Menu key.
        app.aurora.tv.ui.components.Undo.flush()
        app.aurora.tv.ui.components.loaderDispatcher = kotlinx.coroutines.Dispatchers.Main
        graph.enterDemo(true)
        graph.store.profile = app.aurora.silo.Profile("p1", "Alex", isPrimary = true)
    }
    @org.junit.After fun tearDown() { graph.profileChanged() }

    private fun focusedNode() = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().singleOrNull()
    private fun focusedLabel(): String = focusedNode()?.let { n ->
        n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: n.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: n.boundsInRoot.toString()
    } ?: "nothing"
    private fun panes(): List<String> = rule.onAllNodes(SemanticsMatcher("pane") { it.config.getOrNull(SemanticsProperties.PaneTitle) != null }).fetchSemanticsNodes().map { it.config[SemanticsProperties.PaneTitle] }
    private fun key(k: Key, after: Long = 1500) { rule.onRoot().performKeyInput { pressKey(k) }; settle(after) }
    private fun back(after: Long = 2500) { rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle(after) }

    /**
     * A title page opened from a Continue Watching card's menu came back to the hero, 0 of 11 on the card.
     * Back on the open side menu did the same.
     */
    @Test fun backFromATitlePageOpenedFromACardsMenuLandsOnTheCard() {
        rule.setContent { AuroraRoot(graph, Route.Main()) }
        settle(5000)
        key(Key.DirectionDown); key(Key.DirectionRight)
        val card = focusedLabel()
        key(Key.Menu)
        val info = rule.onAllNodes(androidx.compose.ui.test.hasText("info", substring = true, ignoreCase = true)).fetchSemanticsNodes()
        assertTrue("the menu offers the title page: ${focusedLabel()}, over it ${panes()}, undo ${app.aurora.tv.ui.components.Undo.text}", info.isNotEmpty())
        var n = 0
        while (!focusedLabel().contains("info", ignoreCase = true) && n++ < 8) key(Key.DirectionDown, 400)
        key(Key.Enter, 4000)
        assertEquals(listOf("Title page"), panes())
        back(4000)
        assertEquals(listOf("Home"), panes())
        assertEquals("Back from the title page lands on the card it was opened from", card, focusedLabel())
    }

    @Test fun backOnTheSideMenuLandsOnTheCardLeft() {
        rule.setContent { AuroraRoot(graph, Route.Main()) }
        settle(5000)
        key(Key.DirectionDown)
        val card = focusedLabel()
        key(Key.DirectionLeft)
        assertTrue("Left of the first card opens the side menu: ${focusedLabel()}", (focusedNode()?.boundsInRoot?.left ?: 999f) < 100f)
        back()
        assertEquals("Back on the side menu lands on the card left", card, focusedLabel())
    }

    /**
     * The player's time bar carried no text for a screen reader: 28 of 29 items did. It now says
     * where the film is, how long it runs, and which keys move it.
     */
    @Test fun theTimeBarSaysWhereTheFilmIs() {
        assertEquals("Time bar. 12 minutes 5 seconds of 1 hour 40 minutes. Left and Right move through it.", app.aurora.tv.ui.player.timeBarLabel(725.0, 6000.0))
        assertEquals("1 minute 1 second", app.aurora.tv.ui.player.spokenTime(61.0))
        assertEquals("0 seconds", app.aurora.tv.ui.player.spokenTime(0.0))
        assertEquals("2 hours 0 minutes", app.aurora.tv.ui.player.spokenTime(7215.0))
        assertEquals("a live stream has no length", "Time bar. 30 seconds played.", app.aurora.tv.ui.player.timeBarLabel(30.0, 0.0))
    }

    /**
     * The side menu row of the open page did not say it was the open one, and the hero's list
     * button kept its plus after an add.
     */
    @Test fun theOpenPageIsNamedAndTheHerosListButtonAnswers() {
        rule.setContent { AuroraRoot(graph, Route.Main()) }
        settle(5000)
        assertTrue("the open page's row says selected", rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Home, selected")).fetchSemanticsNodes().isNotEmpty())
        assertTrue("no other row does", rule.onAllNodes(androidx.compose.ui.test.hasContentDescription(", selected", substring = true)).fetchSemanticsNodes().size == 1)
        key(Key.DirectionRight); key(Key.DirectionRight)
        assertEquals("Add to My List", focusedLabel())
        key(Key.DirectionCenter, after = 3000)
        assertEquals("Remove from My List", focusedLabel())
        key(Key.DirectionCenter, after = 3000)
        assertEquals("Add to My List", focusedLabel())
    }

    /** A change made on one page is known on the next, whatever that page loaded earlier. */
    @Test fun aListChangeIsKnownOnEveryPage() {
        val listed = app.aurora.tv.ui.components.Listed
        assertFalse(listed.of("m1", null)); assertTrue(listed.of("m1", true))
        listed.now["m1"] = false
        assertFalse("the change wins over what the page loaded", listed.of("m1", true))
        graph.profileChanged()
        assertTrue("another profile starts clean", listed.of("m1", true))
    }

    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()

    /**
     * A film stood five minutes with a spinner after the third reopen, and nothing said the player had
     * stopped trying. Twenty seconds after the last try the viewer is asked. A stream which never showed
     * a frame is handed over after a minute.
     */
    @Test fun afterTheLastTryTheViewerIsAsked() {
        assertFalse("tries are left", Stuck.spent(600_000, 2, begun = true))
        assertFalse("the last try gets its time", Stuck.spent(19_000, 3, begun = true))
        assertTrue(Stuck.spent(20_000, 3, begun = true))
        assertFalse("a slow start is given a minute", Stuck.spent(59_000, 0, begun = false))
        assertTrue(Stuck.spent(60_000, 0, begun = false))
        assertFalse("a film which began and waits has its three tries first", Stuck.spent(60_000, 0, begun = true))
    }

    /**
     * Twenty presses of ten seconds on a stream the server makes moved a film five minutes, not ten: each jump
     * opened a new stream, and presses during the opening went nowhere. They now move where the jump lands.
     */
    @Test fun pressesDuringAJumpAddUp() {
        var heading = 152.0
        repeat(19) { heading = app.aurora.tv.ui.player.SeekQueue.add(heading, 10.0, 5_400.0) }
        assertEquals(342.0, heading, 0.0)
        repeat(3) { heading = app.aurora.tv.ui.player.SeekQueue.add(heading, -10.0, 5_400.0) }
        assertEquals(312.0, heading, 0.0)
        assertEquals("never before the start", 0.0, app.aurora.tv.ui.player.SeekQueue.add(4.0, -10.0, 5_400.0), 0.0)
        assertEquals("never into the last seconds", 5_400.0 - Stuck.END_GUARD_S, app.aurora.tv.ui.player.SeekQueue.add(5_385.0, 30.0, 5_400.0), 0.0)
        assertEquals("a length not yet known holds nothing back", 40.0, app.aurora.tv.ui.player.SeekQueue.add(10.0, 30.0, 0.0), 0.0)
        assertTrue("the stream opens soon after the last press", app.aurora.tv.ui.player.SeekQueue.SETTLE_MS <= 1_500L)
    }

    /** The choice names the fault, says which side is slow, and holds focus on a fresh start. */
    @Test fun theStalledChoiceHoldsFocusOnTryAgain() {
        val cause = LiveStats.stallCause(msSinceLastByte = 200, flowingKbps = 4_000, needKbps = 38_200, linkKbps = 702_000)
        var asked = ""
        rule.setContent {
            // A remote is a keyboard to the system: focus is only granted in that mode, as the app's root asks for.
            val mode = androidx.compose.ui.platform.LocalInputModeManager.current
            androidx.compose.runtime.DisposableEffect(Unit) { mode.requestInputMode(androidx.compose.ui.input.InputMode.Keyboard); onDispose { } }
            StalledCurtain(Item("f1", type = "movie", title = "The Lighthouse Keeper"), "The picture stopped, and opening the stream again did not get it going. $cause",
                canLower = true, onRetry = { asked = "retry" }, onLower = { asked = "lower" }, onBack = { asked = "back" })
        }
        settle()
        assertTrue(has("The Lighthouse Keeper")); assertTrue(has("This film has stopped"))
        assertTrue("the slow side is named", has("the slow side is your server or the line to it"))
        assertTrue(has("Lower quality")); assertTrue(has("Back"))
        rule.onNodeWithText("Try again").assertIsFocused()
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/230-player-stalled-choice.png")
        assertTrue("nothing is chosen for the viewer", asked.isEmpty())
    }
}
