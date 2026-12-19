package app.aurora.phone

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Pictures of the main screens on a phone and a tablet, for the docs and for review. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class ScreensBase(private val device: String) {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String) = rule.waitUntilAtLeastOneExists(hasText(text, substring = true), 10_000)
    private fun snap(name: String) {
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/$device-$name.png")
    }

    @Test fun walk() {
        waitFor("Try the demo library")
        snap("1-sign-in")
        rule.onNodeWithText("Try the demo library").performClick()
        waitFor("Alex")
        snap("2-profiles")
        rule.onNodeWithText("Alex").performClick()
        waitFor("Continue Watching")
        rule.mainClock.advanceTimeBy(1_000)
        snap("3-home")
        rule.onAllNodesWithText("More info").onFirst().performClick()
        rule.waitUntilAtLeastOneExists(androidx.compose.ui.test.hasText("Resume", substring = true) or androidx.compose.ui.test.hasText("Play"), 10_000)
        snap("4-title")
        rule.onAllNodesWithText("Films").onFirst().performClick()
        waitFor("All films")
        rule.mainClock.advanceTimeBy(1_000)
        snap("5-films")
        rule.onAllNodesWithText("Series").onFirst().performClick()
        waitFor("All series")
        rule.mainClock.advanceTimeBy(1_000)
        snap("6-series")
        rule.onAllNodesWithText("Films").onFirst().performClick()
        waitFor("All films")
        rule.onNodeWithText("Best of").performClick()
        waitFor("IMDb")
        rule.mainClock.advanceTimeBy(1_000)
        snap("7-best-of")
        rule.onNodeWithText("Sagas").performClick()
        waitFor("on your server")
        snap("8-sagas")
        rule.onAllNodes(androidx.compose.ui.test.hasText("watched", substring = true)).onFirst().performClick()
        waitFor("SAGA")
        rule.mainClock.advanceTimeBy(1_000)
        snap("9-road")
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneScreensTest : ScreensBase("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletScreensTest : ScreensBase("tablet")
