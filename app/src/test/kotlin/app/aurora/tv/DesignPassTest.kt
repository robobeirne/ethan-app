package app.aurora.tv

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import app.aurora.silo.Profile
import app.aurora.tv.ui.theme.Today
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.silo.PlayRequest
import app.aurora.tv.ui.screens.PagedCache
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
/** 0.30: the design pass. Where the D-pad goes, and what stays on screen while you move. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class DesignPassTest {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var graph: Graph

    @OptIn(coil3.annotation.DelicateCoilApi::class)
    @Before fun setUp() {
        coil3.SingletonImageLoader.reset()
        // An offer to undo from the test before would take this one's Menu key.
        app.aurora.tv.ui.components.Undo.flush()
        app.aurora.tv.ui.components.loaderDispatcher = kotlinx.coroutines.Dispatchers.Main
        Today.now = { LocalDate.of(2026, 12, 9) }
        graph = (ApplicationProvider.getApplicationContext<AuroraApp>()).graph
        graph.enterDemo(true)
        graph.settings.nextFilmRow = false
        graph.settings.onThisDay = false
        graph.settings.providerRow = false
        // Tonight's programme has its own tests in AuroraLookTest: these count Home's rows.
        graph.settings.tonightStrip = false
        graph.store.profile = Profile("p1", "Alex", isPrimary = true)
        graph.settings.kidsMode = "off"; graph.settings.kidsLevel = "kids"; graph.grownUp = false
        graph.kidsChanged(); PagedCache.clear()
    }

    @After fun tearDown() { Today.now = { LocalDate.now() } }

    private fun show(route: Route, ms: Long = 4000) { rule.setContent { AuroraRoot(graph, route) }; settle(ms) }

    private fun settle(ms: Long = 4000) {
        repeat((ms / 100).toInt()) { i ->
            Thread.sleep(100); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            if (i % 5 == 4) rule.onRoot().captureToImage()
        }
    }

    private fun snap(name: String) = rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
    private fun keys(k: List<Key>, after: Long = 3000) {
        k.forEach { key -> rule.onRoot().performKeyInput { pressKey(key) }; settle(300) }
        settle(after)
    }
    private fun back(after: Long = 2000) {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        settle(after)
    }
    private fun focusedLabel(): String = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().firstOrNull()?.config?.let { c ->
        c.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
            ?: c.getOrNull(SemanticsProperties.Text)?.joinToString()
    }.orEmpty()
    /** Walks Right along a line of buttons until [label] has focus. */
    private fun rightTo(label: String) {
        repeat(8) { if (focusedLabel() != label) keys(listOf(Key.DirectionRight), after = 300) }
        assertEquals(label, focusedLabel())
    }

    // ---- Films and Series: the bar above Play

    @Test fun upFromPlayReachesThePageChips() {
        show(Route.Main(Tab.Films))
        keys(listOf(Key.DirectionUp), after = 600)
        // 0.46: a strip of tabs, Home lit, in place of the chips.
        assertEquals("Featured, selected", focusedLabel())
        snap("187-films-bar-focused")
        // 0.47: All is the next tab.
        keys(listOf(Key.DirectionRight), after = 600)
        assertEquals("All", focusedLabel())
        keys(listOf(Key.Enter))
        assertTrue("All did not open", has("Filter"))
        assertEquals("focus stays on the tab", "All, selected", focusedLabel())
    }

    /** Right from the last button of a line stays there: no jump to the line above. */
    @Test fun rightPastTheLastButtonStays() {
        show(Route.Main(Tab.Films))
        keys(List(5) { Key.DirectionRight }, after = 600)
        val last = focusedLabel()
        assertTrue("the Play line lost focus to $last", last.isNotEmpty() && !last.startsWith("Featured") && !last.startsWith("All"))
        keys(listOf(Key.DirectionUp), after = 600)
        keys(List(16) { Key.DirectionRight }, after = 600)
        val end = focusedLabel()
        // 0.47: the tab strip ends on Sagas.
        assertEquals("Sagas", end)
        keys(listOf(Key.DirectionRight), after = 600)
        assertEquals(end, focusedLabel())
    }

    @Test fun seriesBarHasNetworks() {
        show(Route.Main(Tab.Series))
        keys(listOf(Key.DirectionUp), after = 600)
        assertEquals("Featured, selected", focusedLabel())
        keys(List(9) { Key.DirectionRight }, after = 600)
        assertEquals("Networks", focusedLabel())
    }

    /** A focused Home row keeps its own heading on screen: the name and "1 of 12" above its cards. */
    @Test fun aFocusedRowKeepsItsHeading() {
        show(Route.Main(Tab.Home))
        // 0.47: Continue Watching Films, Series, Tonight, then a row of titles.
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionDown), after = 1500)
        val card = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().first().boundsInRoot
        val marks = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("row position") { n ->
            n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { Regex("\\d+ of \\d+").matches(it.text) }
        }, useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        assertTrue("no row says where focus is", marks.isNotEmpty())
        val mark = marks.first()
        assertTrue("the heading is off the top at $mark", mark.top >= 0f)
        assertTrue("the heading at $mark is not right above its cards at $card", mark.bottom <= card.top + 8f && mark.bottom > card.top - 80f)
        snap("191-home-row-heading")
    }

    // ---- Title page: More

    @Test fun moreClosesBackOntoItsButton() {
        show(Route.Details("m7")); settle(1200)
        rightTo("More")
        keys(listOf(Key.Enter), after = 900)
        assertTrue(has("Play without saving to history"))
        snap("188-details-more")
        back()
        assertFalse(has("Play without saving to history"))
        assertEquals("More", focusedLabel())
    }

    @Test fun aPanelFromMoreReturnsToMore() {
        graph.loadFeatures()
        show(Route.Details("m7")); settle(1500)
        rightTo("More")
        keys(listOf(Key.Enter), after = 900)
        rule.onNodeWithText("Report a problem").performClick(); settle(1500)
        assertTrue(has("Sound"))
        back()
        assertFalse(has("Out of sync"))
        assertEquals("More", focusedLabel())
    }

    @Test fun markWatchedShowsOnThePage() {
        show(Route.Details("m7")); settle(1200)
        assertFalse(has("Watched"))
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("More"))[0].performClick(); settle(900)
        rule.onNodeWithText("Mark as watched").performClick(); settle(2000)
        assertTrue("the page does not say Watched", rule.onAllNodesWithText("Watched").fetchSemanticsNodes().isNotEmpty())
        snap("189-details-watched")
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("More"))[0].performClick(); settle(900)
        assertTrue(has("Mark as unwatched"))
    }

    /** A film page ends in a shelf of films like it: Down from the buttons, then Down from the tabs. */
    @Test fun aFilmPageEndsInMoreLikeThis() {
        show(Route.Details("m7")); settle(1200)
        assertTrue(has("More Like This"))
        keys(listOf(Key.DirectionDown, Key.DirectionDown), after = 1500)
        val f = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().single()
        assertTrue("focus is not on the shelf: ${focusedLabel()} at ${f.boundsInRoot}", f.boundsInRoot.top > 300f)
        snap("190-details-shelf")
        keys(listOf(Key.DirectionUp, Key.DirectionUp), after = 1200)
        assertTrue("Up did not come back to the buttons: ${focusedLabel()}", focusedLabel().let { it.startsWith("Play") || it.startsWith("Resume") })
    }

    // ---- 0.31: one Sort chip, and a film page that says More Like This once

    @Test fun oneSortChipOpensTheOrders() {
        show(Route.Main(Tab.Films))
        rule.onNodeWithText("All").performClick(); settle()
        assertTrue(has("Sort: Added to server"))
        assertFalse("the orders no longer sit in the row", has("Running time"))
        rule.onNodeWithText("Sort: Added to server").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.RequestFocus); settle(600)
        assertEquals("Sort: Added to server", focusedLabel())
        keys(listOf(Key.Enter), after = 900)
        assertTrue(has("Sort All Films by"))
        assertTrue(has("Running time"))
        snap("193-sort-panel")
        rule.onNodeWithText("Release date").performClick(); settle(2000)
        assertTrue(has("Sort: Release date"))
        assertTrue(has("Newest first"))
        assertEquals("focus comes back to the chip", "Sort: Release date", focusedLabel())
        snap("194-all-films-one-sort")
    }

    @Test fun myListKeepsItsOrderAcrossLists() {
        show(Route.Main(Tab.MyList))
        assertFalse("the usual order goes without a name", has("Sort:"))
        rule.onNodeWithText("Sort").performClick(); settle(1200)
        assertTrue(has("Sort My List by"))
        rule.onNodeWithText("A to Z").performClick(); settle(1500)
        assertTrue(has("Sort: A to Z"))
        snap("195-my-list-chips")
        rule.onNodeWithText("Watched").performClick(); settle(1500)
        assertFalse("Watched has its own order", has("Sort:"))
        rule.onNodeWithText("Saved").performClick(); settle(1500)
        assertTrue("Saved comes back in the order it had", has("Sort: A to Z"))
    }

    @Test fun aFilmPageSaysMoreLikeThisOnce() {
        show(Route.Details("m7")); settle(1200)
        assertEquals(1, rule.onAllNodesWithText("More like this").fetchSemanticsNodes().size)
        assertTrue(has("Cast and crew"))
    }

    @Test fun aSeriesKeepsItsMoreLikeThisTab() {
        show(Route.Details("s0")); settle(1200)
        assertTrue(has("More Like This"))
    }

    // ---- Player: a switch says which way it stands

    @Test fun nightModeSaysOnOrOff() {
        show(Route.Player(PlayRequest("m3", startAt = 600.0)), 5000)
        keys(listOf(Key.Info))
        // 0.37: Sound is a part of the panel. Opening it shows the switch.
        rule.onAllNodes(androidx.compose.ui.test.hasText("Voices", substring = true) and androidx.compose.ui.test.hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick); settle(1200)
        val night = androidx.compose.ui.test.hasContentDescription("Night mode, off") or androidx.compose.ui.test.hasText("Night mode")
        val on = androidx.compose.ui.test.hasContentDescription("Night mode, on") or androidx.compose.ui.test.hasText("Night mode on")
        assertTrue("the button is off", rule.onAllNodes(night).fetchSemanticsNodes().isNotEmpty() && rule.onAllNodes(on).fetchSemanticsNodes().isEmpty())
        rule.onAllNodes((night) and androidx.compose.ui.test.hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick); settle(1500)
        assertTrue("the button says it is on", rule.onAllNodes(on).fetchSemanticsNodes().isNotEmpty())
        snap("192-night-mode-on")
    }
}
