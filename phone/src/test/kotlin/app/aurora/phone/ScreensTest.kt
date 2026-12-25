package app.aurora.phone

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollToNode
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

    // The Lounge keeps tonight's knockout while the app runs: each test starts a fresh night.
    @org.junit.Before fun freshNight() { app.aurora.touch.clearTheTable(); app.aurora.touch.Lounge.night = null; app.aurora.touch.Lounge.nightCounted = false }

    private fun waitFor(text: String) = try {
        rule.waitUntilAtLeastOneExists(hasText(text, substring = true) or androidx.compose.ui.test.hasContentDescription(text, substring = true), 10_000)
    } catch (e: Throwable) {
        // What the screen showed instead says more than the words that did not come.
        runCatching { rule.onAllNodes(androidx.compose.ui.test.isRoot()).onFirst().captureRoboImage("build/outputs/roborazzi/$device-0-missing.png") }
        throw e
    }
    /** Scrolls the thing into view and, where the floating bar lies over it, a little further, as a thumb does. */
    private fun androidx.compose.ui.test.SemanticsNodeInteraction.reach(): androidx.compose.ui.test.SemanticsNodeInteraction = rule.reach(this)

    private fun snap(name: String) {
        rule.waitForIdle()
        // The demo's pictures are drawn on another thread: let them arrive and fade in.
        repeat(3) { Thread.sleep(150); rule.mainClock.advanceTimeBy(400); rule.waitForIdle() }
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/$device-$name.png")
    }

    @Test fun walk() {
        waitFor("Try the demo library")
        snap("1-sign-in")
        rule.onNodeWithText("Try the demo library").performClick()
        waitFor("Alex")
        snap("2-profiles")
        rule.onNodeWithText("Alex").performClick()
        waitFor("Continue watching")
        rule.mainClock.advanceTimeBy(1_000)
        snap("3-home")
        rule.onAllNodesWithContentDescription("More info").onFirst().performClick()
        rule.waitUntilAtLeastOneExists(androidx.compose.ui.test.hasText("Resume", substring = true) or androidx.compose.ui.test.hasText("Play"), 10_000)
        snap("4-title")
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Back")).performClick()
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
        rule.onNodeWithText("Best of").performScrollTo().performClick()
        waitFor("IMDb")
        rule.mainClock.advanceTimeBy(1_000)
        snap("7-best-of")
        rule.onNodeWithText("Sagas").performScrollTo().performClick()
        waitFor("on your server")
        snap("8-sagas")
        rule.onAllNodes(androidx.compose.ui.test.hasText("watched", substring = true)).onFirst().performClick()
        waitFor("SAGA")
        rule.mainClock.advanceTimeBy(1_000)
        snap("9-road")
        rule.onAllNodesWithText("You").onFirst().performClick()
        waitFor("Switch profile")
        rule.onAllNodesWithText("Kids").onFirst().performClick()
        waitFor("All Kids Films")
        rule.mainClock.advanceTimeBy(1_000)
        snap("10-kids")
        rule.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction()).onFirst().performScrollToNode(androidx.compose.ui.test.hasText("Studios and Channels"))
        rule.mainClock.advanceTimeBy(1_000)
        snap("11-kids-makers")
        // The Kids page has a Films chip of its own: Home first, then the Films tab, twice, back to its Home tab.
        rule.onAllNodesWithText("Home").onFirst().performClick()
        waitFor("Continue watching")
        rule.onAllNodesWithText("Films").onFirst().performClick()
        waitFor("Best of")
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Films") and androidx.compose.ui.test.hasClickAction()).onFirst().performClick()
        waitFor("All films")
        rule.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction()).onFirst().performScrollToNode(androidx.compose.ui.test.hasText("More ways in"))
        rule.onAllNodesWithText("Categories").onFirst().performClick()
        waitFor("Libraries")
        rule.mainClock.advanceTimeBy(1_500)
        snap("12-categories")
        rule.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction()).onFirst().performScrollToNode(androidx.compose.ui.test.hasText("Awards"))
        rule.mainClock.advanceTimeBy(1_500)
        snap("13-categories-awards")
        // The You page and the doors on it.
        rule.onAllNodesWithText("You").onFirst().performClick()
        waitFor("Coming up")
        rule.waitUntilAtLeastOneExists(hasText("unread", substring = true), 10_000)
        rule.mainClock.advanceTimeBy(1_000)
        snap("14-you")
        rule.onAllNodesWithText("Coming up").onFirst().performClick()
        waitFor("Shows you watch")
        rule.onNodeWithText("Everything").performClick()
        waitFor("Today")
        rule.mainClock.advanceTimeBy(1_000)
        snap("15-coming-up")
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Back")).performClick()
        rule.onAllNodesWithText("Notifications").onFirst().performClick()
        waitFor("Mark all as read")
        rule.mainClock.advanceTimeBy(1_000)
        snap("16-notifications")
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Back")).performClick()
        rule.onAllNodesWithText("History").onFirst().performClick()
        waitFor("Dec")
        rule.mainClock.advanceTimeBy(1_000)
        snap("17-history")
        // A title page's sections, then a person.
        rule.onAllNodesWithText("Home").onFirst().performClick()
        waitFor("Continue watching")
        rule.onAllNodesWithContentDescription("More info").onFirst().performClick()
        waitFor("Trailer")
        rule.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction()).onFirst().performScrollToNode(androidx.compose.ui.test.hasText("Details"))
        rule.mainClock.advanceTimeBy(1_000)
        snap("18-title")
        rule.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction()).onFirst().performScrollToNode(androidx.compose.ui.test.hasText("Cast and crew"))
        rule.mainClock.advanceTimeBy(1_000)
        snap("19-title-cast")
        rule.onAllNodes(androidx.compose.ui.test.hasClickAction() and androidx.compose.ui.test.hasContentDescription(" as ", substring = true)).onFirst().performClick()
        waitFor("On your server")
        rule.mainClock.advanceTimeBy(1_000)
        snap("20-person")
        // The Lounge and three of its pages.
        rule.onAllNodesWithText("You").onFirst().performClick()
        rule.onNodeWithText("The Lounge").performScrollTo().performClick()
        rule.waitUntilAtLeastOneExists(androidx.compose.ui.test.hasContentDescription("Badges.", substring = true), 10_000)
        rule.mainClock.advanceTimeBy(1_000)
        snap("21-lounge")
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Movie Night.", substring = true)).reach().performClick()
        rule.waitUntilAtLeastOneExists(androidx.compose.ui.test.hasText("VS"), 10_000)
        rule.mainClock.advanceTimeBy(1_000)
        snap("22-movie-night")
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Back")).performClick()
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Badges.", substring = true)).reach().performClick()
        rule.waitUntilAtLeastOneExists(androidx.compose.ui.test.hasText("earned", substring = true), 10_000)
        rule.mainClock.advanceTimeBy(1_000)
        snap("23-badges")
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Back")).performClick()
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Your " + java.time.LocalDate.now().year + ".", substring = true)).reach().performClick()
        rule.waitUntilAtLeastOneExists(androidx.compose.ui.test.hasText("Next"), 10_000)
        rule.mainClock.advanceTimeBy(1_000)
        snap("24-your-year")
        repeat(2) { rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Back")).onFirst().performClick(); rule.waitForIdle() }
        // Settings: the sections, then Playback.
        rule.onAllNodesWithText("You").onFirst().performClick()
        rule.onNodeWithText("Settings").performScrollTo().performClick()
        waitFor("Search settings")
        rule.mainClock.advanceTimeBy(1_000)
        snap("28-settings")
        rule.onNode(androidx.compose.ui.test.hasText("Playback") and androidx.compose.ui.test.hasClickAction()).reach().performClick()
        waitFor("Preferred quality")
        rule.mainClock.advanceTimeBy(1_000)
        snap("29-settings-playback")
        // My List's requests, then Search and a title the server can fetch.
        rule.onAllNodesWithText("You").onFirst().performClick()
        rule.onAllNodesWithText("My List").onFirst().performClick()
        waitFor("Requests")
        rule.onNodeWithText("Requests").performScrollTo().performClick()
        waitFor("Getting 43%")
        rule.mainClock.advanceTimeBy(1_000)
        snap("25-my-list-requests")
        rule.onAllNodesWithText("Search").onFirst().performClick()
        waitFor("Top picks for you")
        rule.mainClock.advanceTimeBy(1_000)
        snap("26-search")
        rule.onNode(androidx.compose.ui.test.hasText("Titles, people, genres")).performTextInput("salt")
        waitFor("Not on your server")
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Salt Flats, Getting 43%")).performClick()
        waitFor("Downloading 43%")
        rule.mainClock.advanceTimeBy(1_000)
        snap("27-request")
    }
}

/** Scrolls [node] into view and clear of the floating bar at the foot. */
internal fun androidx.compose.ui.test.junit4.ComposeTestRule.reach(node: androidx.compose.ui.test.SemanticsNodeInteraction): androidx.compose.ui.test.SemanticsNodeInteraction {
    node.performScrollTo()
    val root = onRoot().fetchSemanticsNode().boundsInRoot
    val low = node.fetchSemanticsNode().boundsInRoot.bottom
    val line = root.bottom - 110 * density.density
    if (low > line) onRoot().performTouchInput {
        val far = (low - line).coerceAtLeast(60f) + viewConfiguration.touchSlop
        swipe(androidx.compose.ui.geometry.Offset(centerX, centerY), androidx.compose.ui.geometry.Offset(centerX, centerY - far), 600)
    }
    waitForIdle()
    return node
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneScreensTest : ScreensBase("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletScreensTest : ScreensBase("tablet")
