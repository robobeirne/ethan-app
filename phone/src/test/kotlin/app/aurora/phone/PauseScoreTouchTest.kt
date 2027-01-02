package app.aurora.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.aurora.touch.TouchTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The player's line for the episode that plays, "IMDb 8.3, series average 8.5": there while it is paused, gone while it plays. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class PauseScoreTouchBase(private val device: String, private val upright: Boolean) {
    @get:Rule val rule = createComposeRule()

    private val line = "IMDb 8.3, series average 8.5"
    private val state = ChromeState(
        title = "The Ninth Precinct", detail = "S2:E3  ·  Lost Bearings  ·  Ends 22:41", playing = false,
        positionMs = 1_234_000, durationMs = 3_100_000, bufferedMs = 1_500_000, episode = true, quality = "1080p", score = line,
    )
    private fun lines() = rule.onAllNodes(hasText(line), useUnmergedTree = true).fetchSemanticsNodes().size

    @Test fun pausedTheEpisodeSaysItsScoreAndPlayingItDoesNot() {
        var now by mutableStateOf(state)
        rule.setContent {
            TouchTheme(stage = upright) {
                if (upright) BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
                    val (top, tall) = uprightPicture(maxWidth, maxHeight, 24.dp)!!
                    app.aurora.touch.Art("demo:backdrop/4/The Ninth Precinct", "", Modifier.padding(top = top).fillMaxWidth().height(tall))
                    UprightPlayer(now, ChromeActions(), {}, top, tall, Color(0xFF5B7FD6), null)
                } else Box(Modifier.fillMaxSize().background(Color(0xFF14161C))) {
                    app.aurora.touch.Art("demo:backdrop/4/The Ninth Precinct", "", Modifier.fillMaxSize())
                    PlayerControls(now, true, ChromeActions()) {}
                }
            }
        }
        rule.waitForIdle(); repeat(4) { Thread.sleep(120); rule.mainClock.advanceTimeBy(300); rule.waitForIdle() }
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/$device-058-scores-pause.png")
        assertEquals("paused, the line is there once", 1, lines())
        now = state.copy(playing = true); rule.waitForIdle()
        assertEquals("playing, the film has the screen", 0, lines())
        now = state.copy(score = null); rule.waitForIdle()
        assertEquals("a film, or an episode without a score, says nothing", 0, lines())
    }
}

@Config(qualifiers = "w891dp-h411dp-land-xxhdpi", sdk = [34])
class PhonePauseScoreTouchTest : PauseScoreTouchBase("phone", upright = false)

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class UprightPauseScoreTouchTest : PauseScoreTouchBase("phone-upright", upright = true)

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletPauseScoreTouchTest : PauseScoreTouchBase("tablet", upright = false)
