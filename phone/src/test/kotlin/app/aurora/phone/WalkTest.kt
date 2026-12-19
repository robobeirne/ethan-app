package app.aurora.phone

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Walks the demo library as a person would, on a phone and on a tablet. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
abstract class WalkBase {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String) = rule.waitUntilAtLeastOneExists(hasText(text, substring = true), 10_000)

    protected fun intoDemo() {
        waitFor("Try the demo library")
        rule.onNodeWithText("Try the demo library").performClick()
        waitFor("Who's watching?")
        rule.onNodeWithText("Alex").performClick()
        waitFor("Top Picks for You")
    }

    @Test fun signInAsksForTheServerWhenNoneIsBuiltIn() {
        waitFor("Server address")
        rule.onNodeWithText("Sign in").performClick()
        waitFor("Type your server's address.")
    }

    @Test fun demoOpensHomeAndATitlePage() {
        intoDemo()
        rule.onAllNodesWithText("More info").onFirst().performClick()
        waitFor("My List")
        rule.onNodeWithText("Play").assertExists()
        rule.onNode(hasContentDescription("Back")).performClick()
        waitFor("Top Picks for You")
    }

    @Test fun filmsAndSeriesTabsListTitles() {
        intoDemo()
        rule.onAllNodesWithText("Films").onFirst().performClick()
        waitFor("Recently added")
        rule.onNodeWithText("A to Z").performClick()
        rule.onAllNodesWithText("Series").onFirst().performClick()
        waitFor("Recently added")
    }

    @Test fun searchFindsADemoTitle() {
        intoDemo()
        rule.onAllNodesWithText("Search").onFirst().performClick()
        waitFor("Type two letters or more.")
        rule.onNode(hasText("Films, series, people")).performTextInput("the")
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Type two letters or more.").fetchSemanticsNodes().isEmpty() }
    }

    @Test fun moreSwitchesProfileAndLeavesTheDemo() {
        intoDemo()
        rule.onAllNodesWithText("More").onFirst().performClick()
        waitFor("Leave the demo")
        rule.onNodeWithText("Switch profile").performClick()
        waitFor("Who's watching?")
        rule.onNodeWithText("Leave the demo").performClick()
        waitFor("Server address")
    }
}

// Robolectric starts every test with an empty app: no sign-in, no saved profile.
@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneWalkTest : WalkBase()

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletWalkTest : WalkBase()
