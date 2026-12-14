package app.aurora.tv

import androidx.compose.ui.test.ExperimentalTestApi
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
        assertTrue("the stream opens soon after the last press", app.aurora.tv.ui.player.SeekQueue.SETTLE_MS <= 1_000L)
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
        assertTrue(has("The Lighthouse Keeper has stopped"))
        assertTrue("the slow side is named", has("the slow side is your server or the line to it"))
        assertTrue(has("Lower quality")); assertTrue(has("Back"))
        rule.onNodeWithText("Try again").assertIsFocused()
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/230-player-stalled-choice.png")
        assertTrue("nothing is chosen for the viewer", asked.isEmpty())
    }
}
