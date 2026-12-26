package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import app.aurora.silo.SiloException
import app.aurora.tv.ui.components.Mend
import app.aurora.tv.ui.components.mendOf
import app.aurora.tv.ui.nav.Navigator
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.screens.RailNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Back lands where you were, on every page that opens another; and the smaller promises made with it. */
@OptIn(ExperimentalTestApi::class)
class WhereYouWereTest : ScreensBase() {
    private val R = Key.DirectionRight; private val D = Key.DirectionDown; private val OK = Key.DirectionCenter

    private fun has(t: String) = rule.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty()

    /** Opens what has focus, comes back, and expects the same thing under the hand. */
    private fun thereAndBack() {
        val was = focusedLabel()
        keys(listOf(OK)); back()
        assertEquals("Back lands on it again", was, focusedLabel())
    }

    @Test fun sagasKeepYourPlace() { show(Route.Sagas); keys(listOf(R)); thereAndBack() }

    @Test fun aStopOnTheRoadKeepsYourPlaceAndHasAMenu() {
        show(Route.Sagas); keys(listOf(OK)); keys(listOf(D)); val was = focusedLabel()
        keys(listOf(Key.Menu)); assertTrue("a stop has a card's menu", has("My List")); back(1500)
        assertEquals(was, focusedLabel()); thereAndBack()
    }

    @Test fun comingUpKeepsYourPlace() { show(Route.Coming); keys(listOf(D, D, R)); thereAndBack() }

    @Test fun theInboxSaysWhatOkDoesAndKeepsYourPlace() {
        show(Route.Inbox); keys(listOf(D, D))
        assertTrue(focusedLabel(), focusedLabel().contains("OK ")); thereAndBack()
    }

    @Test fun aPickTooManyIsOnePressBack() {
        show(Route.WatchTonight); val first = names()
        assertFalse(has("Previous pick"))
        rule.onNodeWithText("Next pick").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(1500)
        assertTrue("another film", names() != first)
        rule.onNodeWithText("Previous pick").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(1500)
        assertEquals("the first one again", first, names())
    }
    private fun names() = rule.onAllNodes(hasText("", substring = true)).fetchSemanticsNodes().mapNotNull { n -> n.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.Text) { null }?.joinToString() }.filter { it.length > 60 }

    /** The Play key means play, on the billboard's second button as on its first. */
    @Test fun thePlayKeyPlaysFromAnyBillboardButton() {
        show(Route.Main()); keys(listOf(R)); assertEquals("More info", focusedLabel())
        keys(listOf(Key.MediaPlay)); assertEquals(listOf("Player"), panes())
    }

    /** The letters stand beside a list by name and nowhere else, and a jump leaves the order as it was. */
    @Test fun theLettersStandByNameAloneAndAJumpKeepsTheOrder() {
        val before = graph.settings.filmsSort
        graph.settings.filmsSort = "added_at"
        show(Route.Main(Tab.Films)); rule.onNodeWithText("All").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle()
        fun letters() = rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Jump to", substring = true)).fetchSemanticsNodes().size
        assertEquals("by date there is no letter to jump to", 0, letters())
        rule.onNodeWithText("Sort: Added to server").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(1000)
        rule.onNodeWithText("Title").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(1500)
        assertTrue("by name they stand", letters() > 3)
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Jump to", substring = true))[3].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(1500)
        assertTrue(has(", from ")); assertEquals("title", graph.settings.filmsSort)
        back(); assertFalse("Back is the start of the list", has(", from ")); assertTrue("in the same order", has("A to Z"))
        graph.settings.filmsSort = before
    }

    @Test fun myListShowsWhatIsStillToWatchInAnyOrder() {
        show(Route.Main(Tab.MyList))
        rule.onNodeWithText("Not watched").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(1500)
        assertTrue("the order has its own chip still", has("Sort"))
    }

    @Test fun theRailNamesItselfTheFirstTimes() {
        graph.settings.railShown = 0; RailNames.shown = false
        rule.setContent { AuroraRoot(graph, Route.Main()) }
        repeat(120) { Thread.sleep(15); rule.mainClock.advanceTimeBy(50); rule.waitForIdle(); if (graph.settings.railShown == 1) return@repeat }
        assertEquals(1, graph.settings.railShown)
        snap("rail-names"); settle(4000)
        assertTrue("focus never left the page", focusedLabel().contains("Play") || focusedLabel().contains("Resume"))
        graph.settings.railShown = 3
    }

    /** A film, its actor, the film again: Back walks all three. Settings asked for twice is still one page. */
    @Test fun backRetracesEveryStep() {
        val nav = Navigator(Route.Main())
        nav.go(Route.Details("a")); nav.go(Route.Person("1", "P")); nav.go(Route.Details("b")); nav.go(Route.Person("1", "P")); nav.go(Route.Details("a"))
        assertEquals(6, nav.stack.size); assertEquals("each has a name of its own", 6, nav.ids.toSet().size)
        nav.back(); assertEquals(Route.Person("1", "P"), nav.current); nav.back(); assertEquals(Route.Details("b"), nav.current)
        nav.go(Route.Networks); val n = nav.stack.size; nav.go(Route.Details("c")); nav.go(Route.Networks); assertEquals(n, nav.stack.size)
        repeat(60) { nav.go(Route.Details("d")); nav.go(Route.Details("e")) }
        assertTrue("and there is an end to it", nav.stack.size <= 26)
    }

    @Test fun aFaultSaysWhatHelps() {
        fun e(s: Int) = SiloException(s, "x", "x")
        assertEquals(Mend.Back, mendOf(e(404))); assertEquals(Mend.Update, mendOf(e(422))); assertEquals(Mend.Again, mendOf(e(500)))
        assertEquals(Mend.Server, mendOf(java.io.IOException("x")))
    }
}
