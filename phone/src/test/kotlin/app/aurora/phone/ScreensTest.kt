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
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onLast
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
    // The demo library's history is written in December 2026: the year's pages are pictured on a day of that month.
    @org.junit.Before fun day() { app.aurora.silo.Day.set = kotlinx.datetime.LocalDate(2026, 12, 9) }
    @org.junit.After fun realDay() { app.aurora.silo.Day.set = null }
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

    /** Two thirds of a window down the page, so that a picture shows what stands below. */
    private fun further() {
        val page = rule.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction() and androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange)).onFirst()
        val high = page.fetchSemanticsNode().size.height
        page.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) { it(0f, high * 0.66f) }
        rule.mainClock.advanceTimeBy(1_000)
    }
    private fun snap(name: String) {
        rule.waitForIdle()
        // The demo's pictures are drawn on another thread: let them arrive and fade in.
        repeat(if (name.endsWith("home")) 12 else 4) { Thread.sleep(150); rule.mainClock.advanceTimeBy(400); rule.waitForIdle() }
        rule.hung()
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/$device-$name.png")
    }

    /** A place on the bar or the rail, which shows icons alone in a low window. */
    private fun tab(name: String) = rule.onAllNodes(androidx.compose.ui.test.hasContentDescription(name) and androidx.compose.ui.test.hasClickAction()).onFirst().performClick()

    @Test fun walk() {
        waitFor("Try the demo library")
        snap("1-sign-in")
        rule.onNodeWithText("Try the demo library").performScrollTo().performClick()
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
        tab("Films")
        waitFor("Genres")
        rule.mainClock.advanceTimeBy(1_000)
        snap("5-films")
        tab("Series")
        waitFor("Genres")
        rule.mainClock.advanceTimeBy(1_000)
        snap("6-series")
        tab("Films")
        waitFor("Genres")
        rule.part("Best of")
        waitFor("IMDb")
        rule.mainClock.advanceTimeBy(1_000)
        snap("7-best-of")
        rule.part("Sagas")
        waitFor("on your server")
        snap("8-sagas")
        rule.onAllNodes(androidx.compose.ui.test.hasText("watched", substring = true)).onFirst().performClick()
        waitFor("Saga ·")
        rule.mainClock.advanceTimeBy(1_000)
        snap("9-road")
        rule.place("You", "Switch profile")
        waitFor("Switch profile")
        rule.onAllNodesWithText("Kids").onFirst().reach().performClick()
        waitFor("Animated")
        rule.mainClock.advanceTimeBy(1_000)
        snap("10-kids")
        rule.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction() and androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange)).onFirst().performScrollToNode(androidx.compose.ui.test.hasText("Studios and channels"))
        rule.mainClock.advanceTimeBy(1_000)
        further()
        snap("11-kids-makers")
        // Films stands as it was left, on the road; a tap closes it, one more brings back its first part.
        rule.place("Home", "Continue watching")
        waitFor("Continue watching")
        tab("Films")
        waitFor("Saga ·")
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Films") and androidx.compose.ui.test.hasClickAction()).onFirst().performClick()
        waitFor("All films")
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Films") and androidx.compose.ui.test.hasClickAction()).onFirst().performClick()
        waitFor("Genres")
        rule.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction()).onFirst().performScrollToNode(androidx.compose.ui.test.hasText("More ways in"))
        rule.onAllNodesWithText("Categories").onFirst().performClick()
        waitFor("Libraries")
        rule.mainClock.advanceTimeBy(1_500)
        snap("12-categories")
        rule.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction()).onFirst().performScrollToNode(androidx.compose.ui.test.hasText("Awards", substring = true))
        rule.mainClock.advanceTimeBy(1_500)
        further()
        snap("13-categories-awards")
        // The You page and the doors on it.
        rule.place("You", "Switch profile")
        waitFor("Coming up")
        rule.waitUntilAtLeastOneExists(hasText("unread", substring = true), 10_000)
        rule.mainClock.advanceTimeBy(1_000)
        snap("14-you")
        rule.onAllNodesWithText("Coming up").onFirst().reach().performClick()
        waitFor("Shows you watch")
        rule.onNodeWithText("Everything").performClick()
        waitFor("Today")
        rule.mainClock.advanceTimeBy(1_000)
        snap("15-coming-up")
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Back")).performClick()
        rule.onAllNodesWithText("Notifications").onFirst().reach().performClick()
        waitFor("Mark all as read")
        rule.mainClock.advanceTimeBy(1_000)
        snap("16-notifications")
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Back")).performClick()
        rule.onAllNodesWithText("History and hidden").onFirst().reach().performClick()
        waitFor("Dec")
        rule.mainClock.advanceTimeBy(1_000)
        snap("17-history")
        // A title page's sections, then a person.
        rule.place("Home", "Continue watching")
        waitFor("Continue watching")
        rule.onAllNodesWithContentDescription("More info").onFirst().performClick()
        waitFor("Rate")
        fun scrollTo(t: String) { rule.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction()).onFirst().performScrollToNode(androidx.compose.ui.test.hasText(t)); rule.mainClock.advanceTimeBy(1_000) }
        scrollTo("Cast and crew")
        snap("18-title-cast")
        scrollTo("Details")
        further()
        snap("19-title-details")
        scrollTo("Cast and crew")
        // A cast face on the page. The list also prepares the top of the page above the screen, which holds the same people: that strip is not laid out.
        val onThePage = androidx.compose.ui.test.SemanticsMatcher("is laid out") { it.boundsInRoot.width > 0f && it.boundsInRoot.height > 0f }
        rule.onAllNodes(androidx.compose.ui.test.hasClickAction() and androidx.compose.ui.test.hasContentDescription(" as Jonah", substring = true) and onThePage).onFirst().performClick()
        waitFor("On your server")
        rule.mainClock.advanceTimeBy(1_000)
        snap("20-person")
        // The Lounge and three of its pages.
        rule.place("You", "Switch profile")
        rule.onNodeWithText("The Lounge").performScrollTo().performClick()
        rule.waitUntilAtLeastOneExists(androidx.compose.ui.test.hasContentDescription("Badges.", substring = true), 10_000)
        rule.mainClock.advanceTimeBy(1_000)
        snap("21-lounge")
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Movie Night.", substring = true)).reach().performClick()
        rule.waitUntilAtLeastOneExists(androidx.compose.ui.test.hasContentDescription("Pick as the winner", substring = true), 10_000)
        rule.mainClock.advanceTimeBy(1_000)
        snap("22-movie-night")
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Back")).performClick()
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Badges.", substring = true)).reach().performClick()
        rule.waitUntilAtLeastOneExists(androidx.compose.ui.test.hasText("earned", substring = true), 10_000)
        rule.mainClock.advanceTimeBy(1_000)
        snap("23-badges")
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Back")).performClick()
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Your " + app.aurora.silo.today().year + ".", substring = true)).reach().performClick()
        rule.waitUntilAtLeastOneExists(androidx.compose.ui.test.hasText("Next"), 10_000)
        rule.mainClock.advanceTimeBy(1_000)
        snap("24-your-year")
        repeat(2) { rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Back")).onFirst().performClick(); rule.waitForIdle() }
        // Settings: the sections, then Playback.
        rule.place("You", "Switch profile")
        rule.onAllNodesWithText("Settings").onFirst().performScrollTo().performClick()  // The page's own; on a tablet the rail has it too.
        waitFor("Search settings")
        rule.mainClock.advanceTimeBy(1_000)
        snap("28-settings")
        val playback = androidx.compose.ui.test.hasText("Playback") and androidx.compose.ui.test.hasClickAction()
        // On a phone on its side the sections begin below the window, where a list has not made them yet.
        if (rule.onAllNodes(playback).fetchSemanticsNodes().isEmpty()) rule.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction()).onLast().performScrollToNode(playback)
        rule.onNode(playback).reach().performClick()
        waitFor("Preferred quality")
        rule.mainClock.advanceTimeBy(1_000)
        snap("29-settings-playback")
        // My List's requests, then Search and a title the server can fetch.
        rule.place("You", "Switch profile")
        rule.onAllNodesWithText("My List").onFirst().reach().performClick()
        waitFor("Requests")
        rule.onNodeWithText("Requests").performScrollTo().performClick()
        waitFor("On its way to your server, 43%")
        rule.mainClock.advanceTimeBy(1_000)
        snap("25-my-list-requests")
        // The rail of a phone on its side scrolls; the bar of an upright one does not.
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Search") and androidx.compose.ui.test.hasClickAction()).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        rule.seek("Top picks for you")
        rule.mainClock.advanceTimeBy(1_000)
        snap("26-search")
        rule.onNode(androidx.compose.ui.test.hasText("Titles, people, genres")).performTextInput("salt")
        rule.seek("Not on your server")
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Salt Flats, On its way to your server, 43%")).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        waitFor("On its way to your server, 43%")
        rule.mainClock.advanceTimeBy(1_000)
        snap("27-request")
    }
}

/** Waits for [text]; on a low screen it stands below the fold, so the page is pushed up until it is drawn. */
internal fun androidx.compose.ui.test.junit4.ComposeTestRule.seek(text: String) {
    fun here() = onAllNodes(androidx.compose.ui.test.hasText(text, substring = true) or androidx.compose.ui.test.hasContentDescription(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    repeat(20) {
        if (here()) return
        Thread.sleep(150); mainClock.advanceTimeBy(400); waitForIdle()
        if (it > 4 && !here()) onRoot().performTouchInput { swipe(androidx.compose.ui.geometry.Offset(centerX, height * 0.75f), androidx.compose.ui.geometry.Offset(centerX, height * 0.45f), 400) }
    }
    if (!here()) onRoot().captureRoboImage("build/outputs/roborazzi/zz-seek.png")
    check(here()) { "no \"$text\" on the page" }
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

/** A phone on its side: the bar is a rail there, and the pictures lie low. */
@Config(qualifiers = "w891dp-h411dp-land-xhdpi", sdk = [34])
class PhoneOnItsSideScreensTest : ScreensBase("phone-land")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletScreensTest : ScreensBase("tablet")
