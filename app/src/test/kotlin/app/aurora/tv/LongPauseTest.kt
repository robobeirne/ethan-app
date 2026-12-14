package app.aurora.tv

import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import app.aurora.silo.Item
import app.aurora.silo.lounge.Park
import app.aurora.tv.ui.player.ParkedCurtain
import app.aurora.tv.ui.player.parkedLine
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

/**
 * A paused film counts as a stream on the server while its connection is open, and an account has few streams.
 * After five quiet minutes on pause the player gives the stream back and keeps the place.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class LongPauseTest {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun settle(ms: Long = 1500) {
        repeat((ms / 100).toInt()) { i ->
            Thread.sleep(100); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            if (i % 5 == 4) rule.onRoot().captureToImage()
        }
    }

    @Test fun aShortPauseKeepsItsStream() {
        assertFalse(Park.due(0))
        assertFalse("a trip to the kitchen costs nothing", Park.due(4 * 60_000L))
        assertTrue(Park.due(Park.AFTER_MS))
        assertTrue("the server lets a paused stream go after two quiet minutes, so the app must not sit on it for long", Park.AFTER_MS in 2 * 60_000L..10 * 60_000L)
    }

    @Test fun someThingsAreNeverParked() {
        val long = 30 * 60_000L
        assertFalse("a channel follows its schedule", Park.due(long, channel = true))
        assertFalse("an intermission ends by itself", Park.due(long, onBreak = true))
        assertFalse("a panel is open over the film", Park.due(long, panelOpen = true))
        assertFalse("the film is over", Park.due(long, atEnd = true))
        assertFalse(Park.due(long, demo = true))
    }

    @Test fun theLineSaysWhereTheFilmStandsAndWhy() {
        val line = parkedLine(3_723.0)
        assertTrue(line, line.startsWith("Paused at 1:02:03 for more than 5 minutes."))
        assertTrue(line, "Your place is kept" in line)
    }

    /** One press plays on: focus rests on the button which says from where. */
    @Test fun thePageAfterALongPauseHoldsFocusOnPlayOn() {
        var asked = ""
        rule.setContent {
            val mode = androidx.compose.ui.platform.LocalInputModeManager.current
            androidx.compose.runtime.DisposableEffect(Unit) { mode.requestInputMode(androidx.compose.ui.input.InputMode.Keyboard); onDispose { } }
            ParkedCurtain(Item("f1", type = "movie", title = "The Lighthouse Keeper"), 3_723.0, onPlay = { asked = "play" }, onBack = { asked = "back" })
        }
        settle()
        assertEquals(1, rule.onAllNodesWithText("The Lighthouse Keeper").fetchSemanticsNodes().size)
        rule.onNodeWithText("Play on from 1:02:03").assertIsFocused()
        assertEquals(1, rule.onAllNodesWithText("Back").fetchSemanticsNodes().size)
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/231-player-long-pause.png")
        assertTrue("nothing is chosen for the viewer", asked.isEmpty())
    }
}
