package app.aurora.phone

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckResult.AccessibilityCheckResultType
import com.google.android.apps.common.testing.accessibility.framework.integrations.espresso.AccessibilityValidator
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.Locale

/**
 * Google's accessibility checks (the Accessibility Test Framework, which Android's Accessibility
 * Scanner uses) on every main screen of the demo library, on CI's emulator: each button needs a name
 * a screen reader can say, a touch target of 48 dp, text with enough contrast, and no two items with
 * the same name side by side. Every finding on every screen is listed before the test fails, so one
 * run shows the whole picture. The checks skip Compose under Robolectric, so this runs on a device.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class AccessibilityOnDeviceTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val findings = linkedSetOf<String>()
    private var screen = ""
    /**
     * What the checks said of a button put there to be faulted ([proof]), so a run where they silently did nothing fails.
     * A screen without a fault gives nothing but "not run": each check names the items it has no business with. Until
     * 0.58 this counted whatever else came back, and that was four remarks on pale text half under the bar of one
     * screen. The run where those four lines stood a little lower read as a run without checks.
     */
    private var proved = 0
    private var proving = false
    /** Per screen: how many results of each kind came back, for the message when a screen gave no answer. */
    private val seen = mutableListOf<String>()

    @org.junit.Before fun setUp() {
        val validator = AccessibilityValidator()
            .setRunChecksFromRootView(true)
            // Collect, then fail once with the whole list.
            .setThrowExceptionForErrors(false)
            .addCheckListener(AccessibilityValidator.AccessibilityCheckListener { _, results ->
                if (proving) { proved += results.count { it.type == AccessibilityCheckResultType.ERROR }; return@AccessibilityCheckListener }
                seen += "$screen: ${results.groupingBy { it.type }.eachCount()}, ${results.mapNotNull { it.element?.className }.toSet()}"
                results.filter { it.type == AccessibilityCheckResultType.ERROR }.forEach { r ->
                    // A composable is a virtual node of the Compose view: name it by its own words and place.
                    val e = r.element
                    val what = listOfNotNull(e?.contentDescription?.toString(), e?.text?.toString(), e?.boundsInScreen?.toString()).joinToString(" ")
                    findings += "$screen: ${r.sourceCheckClass.simpleName}: ${r.getMessage(Locale.ENGLISH)} [$what]"
                }
            })
        rule.enableAccessibilityChecks(validator)
    }

    private fun waitFor(text: String) = rule.waitUntilAtLeastOneExists(hasText(text, substring = true) or androidx.compose.ui.test.hasContentDescription(text, substring = true), 20_000)
    private fun press(m: SemanticsMatcher) = rule.onAllNodes(m and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick)
    private fun press(text: String) = press(hasText(text) or hasContentDescription(text))

    private fun check(name: String) {
        rule.waitForIdle()
        Thread.sleep(1_000) // pictures and fades settle
        screen = name
        rule.onRoot().tryPerformAccessibilityChecks()
    }

    /**
     * A button with no name and a tenth of the size a finger needs, on the page for one look. The checks must fault it:
     * that they look at this window, on this device, in this run, is then known, and a clean screen after it is a clean screen.
     */
    private fun proof() {
        var bad: android.view.View? = null
        rule.runOnUiThread {
            bad = android.widget.ImageButton(rule.activity).also { rule.activity.addContentView(it, android.widget.FrameLayout.LayoutParams(16, 16, android.view.Gravity.CENTER)) }
        }
        proving = true
        check("proof")
        proving = false
        rule.runOnUiThread { bad?.let { (it.parent as? android.view.ViewGroup)?.removeView(it) } }
        rule.waitForIdle()
        if (proved == 0) fail("The accessibility checks never ran: a button without a name, 16 pixels wide, drew no complaint.")
    }

    @Test fun mainScreens() {
        waitFor("Try the demo library")
        proof()
        check("sign-in")
        press("Try the demo library")
        waitFor("Alex")
        check("profiles")
        press("Alex")
        waitFor("More info")
        check("home")
        rule.onAllNodesWithContentDescription("More info").onFirst().performSemanticsAction(SemanticsActions.OnClick)
        waitFor("Rate")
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
        waitFor("Autoplay")
        check("settings")
        press("Search")
        waitFor("Top picks for you")
        check("search")
        if (seen.size < 9) fail("The checks answered for ${seen.size} of 9 screens:\n" + seen.joinToString("\n"))
        if (findings.isNotEmpty()) fail("${findings.size} accessibility findings:\n" + findings.joinToString("\n"))
    }
}
