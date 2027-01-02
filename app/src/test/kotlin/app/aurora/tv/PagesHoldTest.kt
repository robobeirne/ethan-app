package app.aurora.tv

import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.performSemanticsAction
import app.aurora.tv.ui.components.FocusTrail
import app.aurora.tv.ui.components.Undo
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.screens.SearchMemo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import kotlinx.coroutines.launch
import org.junit.Test

private val L = Key.DirectionLeft; private val R = Key.DirectionRight; private val D = Key.DirectionDown; private val U = Key.DirectionUp

/** Settings: a late answer never moves the hand, and nothing says less aloud than it shows. */
class SettingsHoldTest : HonestBase() {
    @Test fun focusStaysOnItsRowWhenTheServerAnswersLate() {
        wait = 6_000
        rule.setContent { AuroraRoot(graph, Route.SettingsPage("playback")) }; settle(1200)
        keys(listOf(D, D, D), 300)
        val row = focusedLabel().substringBefore(",")
        settle(6000)
        assertEquals("the row under the hand", row, focusedLabel().substringBefore(","))
        assertFalse("and its value has come", focusedLabel().contains("not available"))
    }

    @Test fun anOptionSaysThatItIsTheChosenOne() {
        show(Route.SettingsPage("playback")); settle(800)
        click("Rewind interval")
        val said = rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)).fetchSemanticsNodes().map { it.config.getOrNull(SemanticsProperties.StateDescription).orEmpty() }
        assertTrue("$said", said.any { it.startsWith("Chosen, ") && it.contains(" of ") })
    }

    @Test fun aKidsModeSwitchStaysOnItsPageAndAsksForADoor() {
        show(Route.KidsSetup); settle(1200)
        assertTrue("${texts()}", has("Off for"))
        keys(listOf(Key.DirectionCenter), 1500)
        assertTrue(graph.kids)
        assertEquals("the grown-up who switched it on is asked how to get out again", 1, FocusTrail.panels)
        assertTrue("${texts()}", has("A PIN") && has("A sum"))
        click("A sum", 1200)
        assertTrue("the page stands", panes().any { it.contains("Kids", true) })
        assertTrue("${texts()}", has("On for"))
    }
}

/** Every page whose shelf is bare says so in one drawing, a line and one button, and the button has focus. */
class EmptyPagesTest : HonestBase() {
    @Test fun nothingHiddenLeadsToFilms() {
        kotlinx.coroutines.runBlocking { graph.catalog.notInterestedTitles(null, 50).items.forEach { graph.catalog.setNotInterested(it.id, false) } }
        show(Route.SettingsPage("hidden-titles")); settle(1500)
        assertTrue("${texts()}", has("Nothing hidden"))
        assertEquals("Browse films", focusedLabel())
    }

    @Test fun aRowThatIsGoneLeadsHome() {
        show(Route.RowGrid("gone", "Fresh this week")); settle(1200)
        assertTrue("${texts()}", has("This row has moved on") && has("Fresh this week"))
        keys(listOf(Key.DirectionCenter), 1500)
        assertTrue("${panes()}", "Home" in panes())
    }
}

/** An Undo offer stands until it is used or the page is left, and the menu of any card holds it first. */
class UndoStandsTest : HonestBase() {
    private fun hideOne() {
        show(Route.Main(Tab.Home)); settle(1500)
        keys(listOf(D), 900); keys(listOf(Key.Menu, D, Key.DirectionCenter), 1500)
        assertTrue("an offer stands", Undo.text != null)
    }

    @Test fun itOutlastsTheMinuteOnThePage() {
        hideOne(); settle(20_000)
        assertTrue("still to be had", Undo.text != null)
        keys(listOf(Key.Menu), 900)
        assertTrue("first in the menu: ${focusedLabel()}", focusedLabel().startsWith("Undo"))
    }

    @Test fun leavingThePageKeepsWhatWasDone() {
        hideOne()
        keys(listOf(Key.DirectionCenter), 1500); keys(listOf(D), 500)
        assertEquals("no offer follows to another page", null, Undo.text)
    }

    @Test fun aMarkTakenBackGivesThePlaceBackToo() {
        show(Route.Main(Tab.Home)); settle(1500)
        fun <T> ask(block: suspend () -> T): T { var out: T? = null; Undo.scope.launch { out = block() }; settle(600); return out!! }
        val half = ask { graph.catalog.home().first { it.isResumeRow }.items.first { !it.isEpisode && it.resumeSeconds > 0 } }
        keys(listOf(D), 900)
        repeat(8) { if (!focusedLabel().contains(half.title)) keys(listOf(R), 400) }
        assertTrue("on ${half.title}: ${focusedLabel()}", focusedLabel().contains(half.title))
        keys(listOf(Key.Menu), 900)
        repeat(12) { if (!focusedLabel().startsWith("Mark as watched")) keys(listOf(D), 200) }
        keys(listOf(Key.DirectionCenter), 2500)
        assertEquals("Marked as watched", Undo.text)
        assertTrue("the server has it, and the place is gone", ask { graph.catalog.item(half.id) }.let { it.played && it.resumeSeconds == 0.0 })
        rule.runOnUiThread { Undo.take() }; settle(2500)
        val now = ask { graph.catalog.item(half.id) }
        assertFalse("unwatched again", now.played)
        assertEquals("and where it was", half.resumeSeconds, now.resumeSeconds, 1.0)
    }
}

/** Your own page and Search: focus holds, and Back returns to what was opened. */
class ReturnTest : HonestBase() {
    @Test fun aLateFaceNeverTakesFocusFromTheHand() {
        show(Route.Main(Tab.You)); settle(1200)
        keys(listOf(D), 400)
        val at = focusedLabel()
        settle(3000)
        assertEquals(at, focusedLabel())
    }

    @Test fun backFromAGenreInSearchLandsOnIt() {
        show(Route.Main(Tab.Search)); settle(1200)
        keys(List(8) { R }, 300)
        repeat(8) { keys(listOf(D), 400) }
        val at = focusedLabel()
        keys(listOf(Key.DirectionCenter), 1500)
        back(1500)
        assertEquals(at, focusedLabel())
    }

    @Test fun aTitleHiddenFromSearchHandsItsPlaceToTheNext() {
        graph.pendingSearch = "me"
        show(Route.Main(Tab.Search)); settle(1500)
        keys(listOf(Key.MediaPlayPause), 1500)
        val first = focusedLabel()
        keys(listOf(Key.Menu), 900)
        repeat(8) { if (!focusedLabel().startsWith("Not interested")) keys(listOf(D), 200) }
        assertTrue(focusedLabel(), focusedLabel().startsWith("Not interested"))
        keys(listOf(Key.DirectionCenter), 2000)
        assertFalse("still on $first", focusedLabel() == first)
        assertTrue("fell to the keys: ${focusedLabel()}", focusedLabel().length > 2)
        rule.runOnUiThread { Undo.take() }; settle(800)
    }
}

/** A child's page and Simple mode never leave anyone without a way on when the server is silent. */
class SilentServerTest : HonestBase() {
    @Test fun kidsHomeSaysSoAndHoldsADoorForGrownUps() {
        reads = false
        graph.settings.kidsMode = "on"; graph.kidsChanged()
        show(Route.Main(Tab.Home)); settle(1500)
        assertTrue("${texts()}", has("We can’t reach your films right now") && has("Try again") && has("Grown-ups"))
        reads = true
        click("Try again", 2500)
        assertFalse("${texts()}", has("We can’t reach your films right now"))
    }

    @Test fun simpleModeKeepsItsWayOut() {
        reads = false
        graph.settings.simpleMode = true
        try {
            show(Route.Main(Tab.Home)); settle(1500)
            assertTrue("${texts()}", has("Grown-ups"))
        } finally { graph.settings.simpleMode = false }
    }
}

/** A profile's PIN is guarded where it is asked: it counts down, then closes for a while. */
class ProfilePinTest : HonestBase() {
    @Test fun wrongTriesAreCountedAndThenThePadCloses() {
        show(Route.Profiles); settle(1200)
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Sam", substring = true))[0].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(1200)
        fun digit(d: String) { rule.onNode(androidx.compose.ui.test.hasContentDescription(d) and androidx.compose.ui.test.hasClickAction()).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(100) }
        repeat(4) { digit("9") }; digit("Unlock"); settle(1200)
        assertTrue("${texts()}", has("tries left"))
        snap("t-pin-wrong")
        repeat(4) { repeat(4) { digit("9") }; digit("Unlock"); settle(1000) }
        assertTrue("${texts()}", has("Too many tries"))
        snap("t-pin-closed")
    }
}

/** Signing in: a server that gives no code still leaves every other way in on the page. */
class SignInWaysTest : ScreensBase() {
    @Test fun aServerThatGivesNoCodeStillOffersThePasswordAndAnotherServer() {
        graph.enterDemo(false)
        show(Route.SignIn("http://127.0.0.1:9", "Silo")); settle(2500)
        fun on(t: String) = rule.onAllNodes(androidx.compose.ui.test.hasText(t)).fetchSemanticsNodes().isNotEmpty()
        assertTrue(on("Can’t get a code") && on("Try again"))
        assertTrue(on("Use a password instead") && on("Use another server"))
        snap("t-signin-lost")
    }
}

/** A panel over a bright look: a solid sheet of its paper, and a page that steps back into shade and never washes out. */
class PanelGroundTest : ScreensBase() {
    private fun light(x: Int, y: Int) = rule.onRoot().captureToImage().toPixelMap()[x, y].luminance()

    @Test fun aBrightPanelIsSolidAndThePageStepsBack() {
        graph.settings.look = "daylight"; graph.dress()
        show(Route.Main(Tab.Home)); settle(1500)
        keys(listOf(Key.DirectionDown), 900)
        // The page's own paper, between the hero's line and the first row's name: no card and no chip lies there.
        val page = light(700, 560)
        assertTrue("that spot is the bright page: $page", page > 0.6f)
        keys(listOf(Key.Menu), 1200)
        assertTrue("the page dims towards ink: $page to ${light(700, 560)}", light(700, 560) < page * 0.6f)
        // Across the foot of the panel, where the cards of the page lie under it.
        val sheet = (1200..1900 step 20).map { light(it, 1060) }
        assertTrue("nothing shows through: $sheet", sheet.max() - sheet.min() < 0.01f && sheet.min() > 0.8f)
    }
}
