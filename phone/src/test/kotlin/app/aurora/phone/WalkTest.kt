package app.aurora.phone

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Walks the demo library as a person would, on a phone and on a tablet. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
// Real drawing: the aurora and the demo art are bitmaps, which the legacy shadows cannot make.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class WalkBase {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    // The Lounge keeps tonight's knockout while the app runs: each test starts a fresh night.
    @org.junit.Before fun freshNight() { app.aurora.touch.clearTheTable(); app.aurora.touch.Lounge.night = null; app.aurora.touch.Lounge.nightCounted = false }

    private fun waitFor(text: String) = rule.orPicture(this) { rule.waitUntilAtLeastOneExists(hasText(text, substring = true) or androidx.compose.ui.test.hasContentDescription(text, substring = true), 10_000) }

    protected fun intoDemo() {
        waitFor("Try the demo library")
        rule.onNodeWithText("Try the demo library").performClick()
        waitFor("Alex")
        rule.onNodeWithText("Alex").performClick()
        waitFor("Continue watching")
    }

    @Test fun signInAsksForTheServerWhenNoneIsBuiltIn() {
        waitFor("Server address")
        rule.onNodeWithText("Sign in").performClick()
        waitFor("Type your server’s address.")
    }

    @Test fun demoOpensHomeAndATitlePage() {
        intoDemo()
        rule.onAllNodesWithContentDescription("More info").onFirst().performClick()
        // The billboard opens on the title in progress, so its page offers to carry on.
        rule.waitUntilAtLeastOneExists(hasText("Resume", substring = true) or hasText("Play"), 10_000)
        rule.onNode(hasContentDescription("Back")).performClick()
        waitFor("Continue watching")
    }

    @Test fun filmsAndSeriesOpenOnTheirRowsAndTabs() {
        intoDemo()
        rule.onAllNodesWithText("Films").onFirst().performClick()
        waitFor("Genres")
        // The tab strip: All lists every film with a sort to change.
        rule.onNodeWithText("All films").performClick()
        waitFor("Sort: Added to server")
        rule.part("Best of")
        waitFor("IMDb")
        rule.onAllNodesWithText("Series").onFirst().performClick()
        waitFor("Genres")
    }

    @Test fun sagasOpenAsRoads() {
        intoDemo()
        rule.onAllNodesWithText("Films").onFirst().performClick()
        waitFor("Genres")
        rule.part("Sagas")
        waitFor("on your server")
        rule.onAllNodes(hasText("watched", substring = true)).onFirst().performClick()
        waitFor("Saga ·")
    }

    @Test fun kidsOpensFromYou() {
        intoDemo()
        // The phone reaches Kids from You; the tablet's rail holds it as well.
        rule.place("You", "Switch profile")
        waitFor("Switch profile")
        rule.onAllNodesWithText("Kids").onFirst().performClick()
        waitFor("All kids films")
        rule.onAllNodesWithText("Animated").onFirst().performClick()
        waitFor("All animated kids films")
    }

    @Test fun youLeadsToComingUpNotificationsAndHistory() {
        intoDemo()
        rule.place("You", "Switch profile")
        waitFor("Coming up")
        rule.onAllNodesWithText("Coming up").onFirst().performClick()
        waitFor("Shows you watch")
        rule.onNodeWithText("Everything").performClick()
        waitFor("Today")
        rule.onNode(hasContentDescription("Back")).performClick()
        // Marking all as read clears the unread count on the door.
        rule.onAllNodesWithText("Notifications").onFirst().performClick()
        waitFor("Mark all as read")
        rule.onNodeWithText("Mark all as read").performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Mark all as read").fetchSemanticsNodes().isEmpty() }
        rule.onNode(hasContentDescription("Back")).performClick()
        waitFor("Nothing new.")
        rule.onAllNodesWithText("History and hidden").onFirst().performClick()
        waitFor("Dec")
        rule.onNodeWithText("Not interested").performClick()
        waitFor("Nothing marked Not interested")
    }

    @Test fun titlePageRatesAndOpensItsSections() {
        intoDemo()
        rule.onAllNodesWithContentDescription("More info").onFirst().performClick()
        // Home's billboard has a Play of its own: wait for a button only the title page has.
        waitFor("Rate")
        // Rate opens the thumbs; a pick closes it.
        rule.onAllNodes(hasContentDescription("Rate", substring = true)).onFirst().performClick()
        waitFor("I like this")
        rule.onNodeWithText("I like this").performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithText("I like this").fetchSemanticsNodes().isEmpty() }
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Details"))
        waitFor("Genres")
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Cast and crew"))
        // A cast face on the page. The list also prepares the top of the page above the screen, which holds the same people
        // and "Mark as watched": neither is laid out, and a finger cannot reach them.
        val face = hasClickAction() and hasContentDescription(" as ", substring = true) and
            androidx.compose.ui.test.SemanticsMatcher("is laid out") { it.boundsInRoot.width > 0f && it.boundsInRoot.height > 0f }
        rule.waitUntilAtLeastOneExists(face, 10_000)
        rule.onAllNodes(face).onFirst().performClick()
        waitFor("On your server")
        waitFor("Born")
    }

    @Test fun loungeSettlesMovieNightAndDealsATicket() {
        intoDemo()
        rule.place("You", "Switch profile")
        rule.onNodeWithText("The Lounge").performScrollTo().performClick()
        rule.waitUntilAtLeastOneExists(androidx.compose.ui.test.hasContentDescription("Movie Night.", substring = true), 10_000)
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Movie Night.", substring = true)).performScrollTo().performClick()
        waitFor("Pick as the winner")
        // Seven matches settle eight films: always pick the first.
        repeat(7) {
            rule.waitUntilAtLeastOneExists(hasContentDescription("Pick as the winner", substring = true), 10_000)
            rule.onAllNodes(hasContentDescription("Pick as the winner", substring = true)).onFirst().performClick()
        }
        waitFor("Tonight’s winner")
        rule.onNode(hasContentDescription("Back")).performClick()
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Blind Ticket.", substring = true)).performScrollTo().performClick()
        waitFor("? ? ?")
        rule.onNodeWithText("Reveal").performClick()
        waitFor("Tonight’s film is")
    }

    @Test fun categoriesOpenFromMoreWaysIn() {
        intoDemo()
        rule.onAllNodesWithText("Films").onFirst().performClick()
        waitFor("Genres")
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("More ways in"))
        rule.onAllNodesWithText("Categories").onFirst().performClick()
        waitFor("Libraries")
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Awards", substring = true))
        waitFor("Awards")
    }

    @Test fun searchFindsADemoTitle() {
        intoDemo()
        rule.onAllNodesWithText("Search").onFirst().performClick()
        waitFor("Top picks for you")
        rule.onNode(hasText("Titles, people, genres")).performTextInput("the")
        rule.waitUntilAtLeastOneExists(hasText("Titles"), 10_000)
    }

    @Test fun searchRequestsATitleTheServerLacks() {
        intoDemo()
        rule.onAllNodesWithText("Search").onFirst().performClick()
        waitFor("Top picks for you")
        rule.onNode(hasText("Titles, people, genres")).performTextInput("salt")
        waitFor("Not on your server")
        rule.onNode(hasContentDescription("Salt Flats, On its way to your server, 43%")).performClick()
        waitFor("On its way to your server, 43%")
        rule.onNodeWithText("Cancel request").performClick()
        // The sheet goes and Undo stands for five seconds: the server hears nothing until then.
        rule.waitUntilAtLeastOneExists(hasText("Undo"), 10_000)
        rule.onNodeWithText("Undo").performClick()
        rule.onNode(hasContentDescription("Salt Flats, On its way to your server, 43%")).performClick()
        waitFor("Cancel request")
        rule.onNodeWithText("Cancel request").performClick()
        app.aurora.touch.Notice.settle()
        val ask = hasContentDescription("Salt Flats, Request") and hasClickAction()
        rule.waitUntilAtLeastOneExists(ask, 10_000)
    }

    @Test fun settingsChangeTheLookOnThisDevice() {
        intoDemo()
        rule.place("You", "Switch profile")
        rule.onAllNodesWithText("Settings").onFirst().performScrollTo().performClick()  // The page's own; on a tablet the rail has it too.
        waitFor("Search settings")
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Cards and title pages"))
        rule.reach(rule.onNode(hasText("Cards and title pages") and hasClickAction())).performClick()
        waitFor("Score on cards")
        // A phone goes back to the list; a tablet has it beside the page.
        if (rule.onAllNodes(hasText("Children and easy use") or hasText("Appearance") or hasText("Playback")).fetchSemanticsNodes().isEmpty()) rule.onNode(hasContentDescription("Back")).performClick()
        rule.waitUntilAtLeastOneExists(hasScrollToNodeAction(), 10_000)
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Look") and hasClickAction())
        rule.onAllNodes(hasText("Look") and hasClickAction()).onFirst().performClick()
        waitFor("Picture House")
        rule.reach(rule.onNode(hasContentDescription("Classic", substring = true) and hasClickAction())).performClick()
        rule.waitUntil(10_000) { app.aurora.touch.Prefs.look == "classic" }
    }

    @Test fun youSwitchesProfileAndLeavesTheDemo() {
        intoDemo()
        rule.place("You", "Switch profile")
        waitFor("Leave the demo")
        rule.onNodeWithText("Switch profile").performClick()
        waitFor("Alex")
        rule.onNodeWithText("Leave the demo").performClick()
        waitFor("Server address")
    }
}

// Robolectric starts every test with an empty app: no sign-in, no saved profile.
@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneWalkTest : WalkBase()

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletWalkTest : WalkBase()
