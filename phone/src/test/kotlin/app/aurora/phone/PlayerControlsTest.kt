package app.aurora.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import app.aurora.silo.Chapter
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
        title = "Night Signal", detail = "S1:E1  ·  First Light  ·  Ends 22:41", playing = true,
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
        rule.onNodeWithContentDescription("Fill screen").performClick()
        assertTrue("the Fit button asks for Fill", fill)
        rule.onNodeWithContentDescription("Sound and subtitles").performClick()
        assertEquals(ChromePanel.Tracks, panel)
        rule.onNodeWithContentDescription("Close the player").assertExists()
        rule.onNodeWithContentDescription("Back 10 seconds").assertExists()
        rule.onNodeWithContentDescription("Forward 30 seconds").assertExists()
        rule.onNodeWithContentDescription("Pause").assertExists()
    }

    /** White icons on a white scene: the controls must still read. */
    @Test fun controlsOnABrightScene() {
        rule.setContent { TouchTheme { Box(Modifier.fillMaxSize().background(Color.White)) { PlayerControls(state.copy(fill = true, playing = false), true, ChromeActions()) {} } } }
        snap("bright")
    }

    /** A stream loading after a jump keeps the jump buttons: the next tap adds another. */
    @Test fun jumpsStayWhileLoading() {
        var jumps = 0
        rule.mainClock.autoAdvance = false
        rule.setContent { TouchTheme { Box(picture) { PlayerControls(state.copy(loading = true), true, ChromeActions(forward = { jumps++ })) {} } } }
        rule.mainClock.advanceTimeBy(1_000)
        repeat(2) { rule.onNodeWithContentDescription("Forward 30 seconds").performClick(); rule.mainClock.advanceTimeBy(100) }
        assertEquals(2, jumps)
    }

    /** Out fills, in fits again: the second pinch must see what the first one chose. */
    @Test fun pinchFillsAndFits() {
        var fill by mutableStateOf(false)
        var taps = 0
        rule.setContent { Box(Modifier.fillMaxSize().testTag("film").pictureGestures({ fill }, { taps++ }, ChromeActions(setFill = { fill = it }))) }
        fun pinch(from: Float, to: Float) = rule.onNodeWithTag("film").performTouchInput {
            pinch(center - Offset(from, 0f), center - Offset(to, 0f), center + Offset(from, 0f), center + Offset(to, 0f))
        }
        pinch(100f, 300f); rule.waitForIdle()
        assertTrue("a pinch out fills", fill)
        pinch(300f, 100f); rule.waitForIdle()
        assertTrue("a pinch in fits", !fill)
        assertEquals("a pinch is no tap", 0, taps)
    }

    @Test fun tracksSheet() {
        rule.setContent {
            TouchTheme { Box(picture) { PlayerPanel(ChromePanel.Tracks, state, ChromeActions(), {}, sound, subs) } }
        }
        rule.onNodeWithContentDescription("Subtitles: English · SDH").assertExists()
        rule.onNodeWithContentDescription("Sound: French · Stereo").assertExists()
        snap("tracks")
    }

    /** The list opens at the chapter playing now, and a tap goes to the start of another. */
    @Test fun chaptersSheet() {
        val chapters = listOf("Cold open", "The harbour", "", "Low tide").mapIndexed { i, t -> Chapter(i, t, i * 600.0, (i + 1) * 600.0) }
        var panel: ChromePanel? = null
        var to = -1L
        var open by mutableStateOf(false)
        rule.setContent {
            TouchTheme { Box(picture) {
                if (open) PlayerPanel(ChromePanel.Chapters, state.copy(chapters = chapters), ChromeActions(seekTo = { to = it }), { panel = it }, sound, subs)
                else PlayerControls(state.copy(chapters = chapters), true, ChromeActions()) { panel = it }
            } }
        }
        rule.onNodeWithContentDescription("Chapters").performClick()
        assertEquals(ChromePanel.Chapters, panel)
        open = true
        // 20:34 in: the third chapter, which has no name of its own.
        rule.onNodeWithContentDescription("Chapter: 20:00   Chapter 3").assertIsSelected()
        snap("chapters")
        rule.onNodeWithContentDescription("Chapter: 30:00   Low tide").performClick()
        assertEquals(1_800_000L, to)
        assertEquals("the list closes", null, panel)
    }

    /** One chapter is the whole film: no button for it. */
    @Test fun oneChapterGetsNoButton() {
        rule.setContent { TouchTheme { Box(picture) { PlayerControls(state.copy(chapters = listOf(Chapter(0, "Film", 0.0, 3100.0))), true, ChromeActions()) {} } } }
        rule.onNodeWithContentDescription("Chapters").assertDoesNotExist()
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
