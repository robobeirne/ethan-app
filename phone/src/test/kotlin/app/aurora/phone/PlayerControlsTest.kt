package app.aurora.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import app.aurora.touch.TouchTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The player's own controls and sheets on a phone and a tablet: the pictures, and the buttons do what they say. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class PlayerControlsBase(private val device: String) {
    @get:Rule val rule = createComposeRule()

    private val state = ChromeState(
        title = "Night Signal  ·  S1:E1  ·  First Light", ends = "Ends 22:41", playing = true,
        positionMs = 1_234_000, durationMs = 3_100_000, bufferedMs = 1_500_000, episode = true,
    )
    private val sound = listOf(TrackChoice("English · 5.1", true) {}, TrackChoice("French · Stereo", false) {})
    private val subs = listOf(TrackChoice("Off", false) {}, TrackChoice("English · SDH", true) {}, TrackChoice("French", false) {})

    /** A stand-in for the film: a dusk gradient, so the scrims show. */
    private val picture = Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF2B3A55), Color(0xFF7A4E3A), Color(0xFF14161C))))

    private fun snap(name: String) { rule.waitForIdle(); rule.onRoot().captureRoboImage("build/outputs/roborazzi/$device-player-$name.png") }

    @Test fun controls() {
        var fill = false
        var panel: ChromePanel? = null
        rule.setContent {
            TouchTheme { Box(picture) { PlayerControls(state, true, ChromeActions(setFill = { fill = it })) { panel = it } } }
        }
        snap("controls")
        rule.onNodeWithContentDescription("Picture: Fit", substring = true).performClick()
        assertTrue("the Fit button asks for Fill", fill)
        rule.onNodeWithContentDescription("Sound and subtitles").performClick()
        assertEquals(ChromePanel.Tracks, panel)
        rule.onNodeWithContentDescription("Close the player").assertExists()
        rule.onNodeWithContentDescription("Back 10 seconds").assertExists()
        rule.onNodeWithContentDescription("Forward 30 seconds").assertExists()
        rule.onNodeWithContentDescription("Pause").assertExists()
    }

    @Test fun tracksSheet() {
        rule.setContent {
            TouchTheme { Box(picture) { PlayerPanel(ChromePanel.Tracks, state, ChromeActions(), {}, sound, subs) } }
        }
        rule.onNodeWithContentDescription("Subtitles: English · SDH").assertExists()
        rule.onNodeWithContentDescription("Sound: French · Stereo").assertExists()
        snap("tracks")
    }

    @Test fun speedSheet() {
        var speed = 1f
        rule.setContent {
            TouchTheme { Box(picture) { PlayerPanel(ChromePanel.Speed, state, ChromeActions(setSpeed = { speed = it }), {}, sound, subs) } }
        }
        snap("speed")
        rule.onNodeWithContentDescription("Speed: 1.5×").performClick()
        assertEquals(1.5f, speed)
    }
}

@Config(qualifiers = "w891dp-h411dp-land-xxhdpi", sdk = [34])
class PhonePlayerControlsTest : PlayerControlsBase("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletPlayerControlsTest : PlayerControlsBase("tablet")
