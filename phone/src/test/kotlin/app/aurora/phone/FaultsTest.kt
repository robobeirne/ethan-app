package app.aurora.phone

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import app.aurora.silo.Account
import app.aurora.silo.Profile
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A server that does not answer. Every page says so in the same words and offers Try again, and none
 * of them claims what it cannot know: no "No devices yet", no "Nothing here yet".
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class FaultsBase(private val device: String) {
    /** Signed in before the app opens, to a server where nothing listens. */
    @get:Rule(order = 0) val nobodyHome = object : ExternalResource() {
        override fun before() {
            RuntimeEnvironment.getApplication().graph.store.apply { server = "https://127.0.0.1:9"; accessToken = "t"; account = Account(id = "a1", username = "sam"); profile = Profile("p1", "Sam") }
        }
    }
    // The newer rule: an answer from the network thread comes back on the main thread, as on a phone.
    @get:Rule(order = 1) val rule = createAndroidComposeRule<MainActivity>()

    @After fun away() { RuntimeEnvironment.getApplication().graph.store.apply { profile = null; accessToken = null; server = null }; app.aurora.touch.clearTheTable() }

    private fun words(t: String) = hasText(t, substring = true) or hasContentDescription(t, substring = true)
    private fun waitFor(t: String) = rule.orPicture(this) { rule.waitUntilAtLeastOneExists(words(t), 15_000) }
    private fun shows(t: String) = rule.onAllNodes(words(t)).fetchSemanticsNodes().isNotEmpty()
    private fun tap(m: SemanticsMatcher) { rule.onAllNodes(m and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }
    private fun tap(t: String) = tap(hasText(t) or hasContentDescription(t))
    private fun snap(name: String) {
        rule.waitForIdle()
        repeat(2) { Thread.sleep(120); rule.mainClock.advanceTimeBy(400); rule.waitForIdle() }
        rule.hung()
        rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-fault-$name.png")
    }

    @Test fun everyPageSaysTheServerIsAway() {
        waitFor("Your server isn’t answering"); assertTrue(shows("Try again")); snap("home")
        tap("Films"); waitFor("Your server isn’t answering"); snap("films")
        tap("Series"); waitFor("Your server isn’t answering"); assertFalse("a silent server is not an empty one", shows("No series yet"))
        tap("Search")
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("meridian")
        waitFor("Your server isn’t answering"); assertTrue(shows("Try again")); snap("search")
        rule.place("You", "Switch profile"); snap("you")
        rule.reach(rule.onAllNodes(hasText("Settings")).onFirst()); tap("Settings")  // The page's own; on a tablet the rail has it too.
        waitFor("Couldn’t reach your server"); snap("settings")
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Devices")); tap(hasText("Devices"))
        waitFor("What it keeps for this profile"); snap("devices")
        assertFalse("nobody knows that there are none", shows("No devices yet"))
    }
}

@Config(qualifiers = "w411dp-h914dp-xhdpi", sdk = [34])
class PhoneFaultsTest : FaultsBase("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletFaultsTest : FaultsBase("tablet")

/** What the player says when a film stops. */
class PlayerWordsTest {
    @Test fun plainWordsForEveryFault() {
        for (code in listOf(1000, 2001, 2004, 2005, 3001, 4001, 4003, 5001, 6000)) {
            val said = PlayerWords.stopped(code)
            assertFalse("$code: $said", said.contains("codec", true) || said.contains("_") || said.contains("error", true))
            assertTrue(said.endsWith("."))
        }
        assertTrue("a dropped line needs no other route", PlayerWords.kind(2001) == null)
        assertTrue(PlayerWords.kind(4003) == "decoder_error")
    }
}
