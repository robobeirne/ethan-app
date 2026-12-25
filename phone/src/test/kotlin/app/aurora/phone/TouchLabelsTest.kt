package app.aurora.phone

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What a screen reader needs on every main screen of the demo library, checked on every build:
 * each thing you can tap has a name to read out, and is at least 48 dp on each side, Android's
 * smallest comfortable touch target. Google's own checks run on CI's emulator too
 * (AccessibilityOnDeviceTest); this one is quick and names the culprit by its words.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class TouchLabelsTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val findings = linkedSetOf<String>()
    /** Tappable items looked at, so a walk that checked nothing fails. */
    private var looked = 0

    @org.junit.Before fun freshNight() { app.aurora.touch.clearTheTable(); app.aurora.touch.Lounge.night = null; app.aurora.touch.Lounge.nightCounted = false }

    private fun waitFor(text: String) = rule.waitUntilAtLeastOneExists(hasText(text, substring = true) or androidx.compose.ui.test.hasContentDescription(text, substring = true), 10_000)
    private fun press(m: SemanticsMatcher) = rule.onAllNodes(m and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick)
    private fun press(text: String) = press(hasText(text) or hasContentDescription(text))

    private fun words(n: SemanticsNode): String? {
        val c = n.config
        val parts = listOfNotNull(
            c.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" "),
            c.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text },
            c.getOrNull(SemanticsProperties.EditableText)?.text,
            c.getOrNull(SemanticsProperties.StateDescription),
        ).filter { it.isNotBlank() }
        return parts.joinToString(" ").ifBlank { null }
    }

    private fun check(screen: String) {
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        val density = rule.activity.resources.displayMetrics.density
        val window = rule.onRoot().fetchSemanticsNode().boundsInWindow
        rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().forEach { n ->
            // Only what is on screen: a row scrolled out of sight is checked where it shows.
            val box = n.boundsInWindow
            if (box.width <= 0f || box.height <= 0f || !box.overlaps(window)) return@forEach
            looked++
            val name = words(n)
            if (name == null) findings += "$screen: a tappable item with nothing to read out, at ${box.left.toInt()},${box.top.toInt()} ${(box.width / density).toInt()}x${(box.height / density).toInt()} dp"
            val touch = n.touchBoundsInRoot
            val w = touch.width / density
            val h = touch.height / density
            // The edges of the screen clip a row that is half in sight: only whole items count.
            val whole = box.left >= 0 && box.top >= 0 && box.right <= window.right && box.bottom <= window.bottom
            if (whole && (w < 47.5f || h < 47.5f)) findings += "$screen: \"${name ?: "?"}\" is ${w.toInt()}x${h.toInt()} dp, under 48"
        }
    }

    @Test fun mainScreens() {
        waitFor("Try the demo library")
        check("sign-in")
        press("Try the demo library")
        waitFor("Alex")
        check("profiles")
        press("Alex")
        waitFor("More info")
        check("home")
        rule.onAllNodesWithContentDescription("More info").onFirst().performSemanticsAction(SemanticsActions.OnClick)
        waitFor("Trailer")
        check("title")
        press(hasContentDescription("Back"))
        press("Films")
        waitFor("All films")
        check("films")
        press("Series")
        waitFor("Fernhill")
        check("series")
        press("You")
        waitFor("Leave the demo")
        check("you")
        press("Settings")
        waitFor("Navigation & Cards")
        check("settings")
        press("Search")
        waitFor("Top picks for you")
        check("search")
        println("Touch labels: $looked tappable items checked")
        if (looked < 40) fail("Only $looked tappable items were checked across nine screens")
        if (findings.isNotEmpty()) fail("${findings.size} findings:\n" + findings.joinToString("\n"))
    }
}
