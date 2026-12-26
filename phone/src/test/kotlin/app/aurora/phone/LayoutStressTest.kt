package app.aurora.phone

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The main screens where layouts break first: text at twice the size, a phone on its side, the
 * smallest phone in use, and a tablet split in half beside another app. Each walk must reach every
 * screen, and each screen is saved for review as build/outputs/roborazzi/stress-<case>-NN-name.png.
 * Buttons are pressed through their click action, so a button below the fold still counts as there.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class StressBase(private val case: String) {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private var n = 0

    @org.junit.Before fun freshNight() { app.aurora.touch.clearTheTable(); app.aurora.touch.Lounge.night = null; app.aurora.touch.Lounge.nightCounted = false }

    private fun waitFor(text: String) = rule.orPicture(this) { rule.waitUntilAtLeastOneExists(hasText(text, substring = true) or androidx.compose.ui.test.hasContentDescription(text, substring = true), 10_000) }
    private fun press(m: SemanticsMatcher) = rule.onAllNodes(m and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick)
    private fun press(text: String) = press(hasText(text) or hasContentDescription(text))
    private fun snap(name: String) {
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        rule.hung()
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/stress-$case-%02d-$name.png".format(++n))
    }

    @Test fun mainScreens() {
        waitFor("Try the demo library")
        snap("sign-in")
        press("Try the demo library")
        waitFor("Alex")
        snap("profiles")
        press("Alex")
        // A short screen shows the billboard first: the rows under it are not drawn yet.
        waitFor("More info")
        snap("home")
        rule.onAllNodesWithContentDescription("More info").onFirst().performSemanticsAction(SemanticsActions.OnClick)
        waitFor("Rate")
        snap("title")
        press(hasContentDescription("Back"))
        press("Films")
        waitFor("Genres")
        snap("films")
        press("Series")
        // The series billboard: on a small phone its pills sit below the fold and are not drawn.
        waitFor("Fernhill")
        snap("series")
        rule.place("You", "Leave the demo")
        snap("you")
        press("Settings")
        waitFor("Autoplay")
        snap("settings")
        // On a low screen the sections begin below the window, where a list has not made them yet.
        val playback = hasText("Playback") and hasClickAction()
        if (rule.onAllNodes(playback).fetchSemanticsNodes().isEmpty()) rule.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction()).onLast().performScrollToNode(playback)
        press("Playback")
        waitFor("Preferred quality")
        snap("settings-playback")
        press("Search")
        rule.seek("Top picks for you")
        rule.onNode(hasText("Titles, people, genres")).performTextInput("salt")
        rule.seek("Not on your server")
        snap("search")
        press(hasContentDescription("Salt Flats, On its way to your server, 43%"))
        waitFor("On its way to your server, 43%")
        snap("request")
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34], fontScale = 2.0f)
class LargeTextPhoneStressTest : StressBase("phone-large-text")

@Config(qualifiers = "w891dp-h411dp-land-xxhdpi", sdk = [34])
class LandscapePhoneStressTest : StressBase("phone-landscape")

@Config(qualifiers = "w320dp-h568dp-port-xhdpi", sdk = [34])
class SmallPhoneStressTest : StressBase("phone-small")

@Config(qualifiers = "w640dp-h800dp-port-xhdpi", sdk = [34])
class HalfTabletStressTest : StressBase("tablet-half")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34], fontScale = 1.5f)
class LargeTextTabletStressTest : StressBase("tablet-large-text")
