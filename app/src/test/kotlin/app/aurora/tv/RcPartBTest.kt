package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import app.aurora.silo.Profile
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Faults from the release-candidate check, Part B, on a Fire TV Cube: Back and focus. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class RcPartBTest {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var graph: Graph

    @OptIn(coil3.annotation.DelicateCoilApi::class)
    @Before fun setUp() {
        coil3.SingletonImageLoader.reset()
        // An offer to undo from the test before would take this one's Menu key.
        app.aurora.tv.ui.components.Undo.flush()
        app.aurora.tv.ui.components.loaderDispatcher = kotlinx.coroutines.Dispatchers.Main
        graph = (ApplicationProvider.getApplicationContext<AuroraApp>()).graph
        graph.enterDemo(true)
        graph.store.profile = Profile("p1", "Alex", isPrimary = true)
        app.aurora.tv.ui.nav.Lift.keep(emptySet()); app.aurora.tv.ui.nav.Lift.on = true; graph.settings.pageLift = true
    }

    @After fun tearDown() { graph.profileChanged() }

    private fun show(route: Route, ms: Long = 5000) { rule.setContent { AuroraRoot(graph, route) }; settle(ms) }
    private fun settle(ms: Long = 3000) {
        repeat((ms / 100).toInt()) { i ->
            Thread.sleep(100); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            if (i % 5 == 4) rule.onRoot().captureToImage()
        }
    }
    private fun key(k: Key, after: Long = 800) { rule.onRoot().performKeyInput { pressKey(k) }; settle(after) }
    private fun back(after: Long = 3000) { rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle(after) }
    private fun panes(): List<String> = rule.onAllNodes(SemanticsMatcher("pane") { it.config.getOrNull(SemanticsProperties.PaneTitle) != null })
        .fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.PaneTitle) }
    private fun focusedLabel(): String = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().singleOrNull()?.let { n ->
        n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: n.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: n.boundsInRoot.toString()
    } ?: "nothing"

    /** "Who’s watching?" opened from the profile's page with nothing in focus, so the first Back did nothing. */
    @Test fun whosWatchingOpensWithAProfileInFocusAndBackLeavesAtOnce() {
        show(Route.Main(Tab.You))
        // Focus waits on the first door. Up is the next face, and your own, left of it, opens the page of them all.
        key(Key.DirectionUp); key(Key.DirectionLeft)
        assertTrue("your own face: ${focusedLabel()}", focusedLabel().startsWith("Alex, watching now"))
        key(Key.Enter, 3000)
        assertTrue("${panes()}", "Who’s watching" in panes())
        assertTrue("a profile holds focus: ${focusedLabel()}", focusedLabel() != "nothing")
        back()
        assertTrue("one Back returns to the profile's page: ${panes()}", "Who’s watching" !in panes())
    }

    /** Back at the top of Home asks once, and the second Back leaves the app. */
    @Test fun backOnHomeLeavesTheApp() {
        show(Route.Main())
        back(600); back(600); back(600)
        assertTrue("the app is leaving", rule.activity.isFinishing)
    }

    /** Back from the profile's page went Home, not to the title page it was opened from. */
    @Test fun backFromTheProfilesPageReturnsToThePageItWasOpenedFrom() {
        val nav = app.aurora.tv.ui.nav.Navigator(Route.Main())
        nav.tab = Tab.Films
        nav.go(Route.Details("t1"))
        nav.home(Tab.You)
        assertEquals(listOf<Route>(Route.Main()), nav.stack.toList())
        assertTrue(nav.returnFromYou())
        assertEquals(Route.Details("t1"), nav.current)
        assertEquals("the tab under the title page comes back too", Tab.Films, nav.wantTab)
        assertTrue("only once", !nav.returnFromYou())
    }

    @Test fun anotherTabOrAFreshStartForgetsThePagesPutAside() {
        val nav = app.aurora.tv.ui.nav.Navigator(Route.Main())
        nav.go(Route.Details("t1")); nav.home(Tab.Films)
        assertTrue("a tab other than the profile's page starts afresh", !nav.returnFromYou())
        nav.go(Route.Details("t1")); nav.home(Tab.You); nav.forgetAside()
        assertTrue(!nav.returnFromYou())
        nav.go(Route.Details("t1")); nav.home(Tab.You); nav.reset(Route.Main())
        assertTrue("a new profile starts clean", !nav.returnFromYou())
        nav.home(Tab.You)
        assertTrue("opened from Home itself: nothing to return to", !nav.returnFromYou())
    }

    /** The same, on screen: the profile's page opened from the side menu of a title page. */
    @Test fun backFromTheProfilesPageLandsOnTheTitlePage() {
        show(Route.Main())
        // A card's menu opens its title page, as a viewer reaches it.
        key(Key.DirectionDown, 1500); key(Key.DirectionRight, 1500); key(Key.Menu, 1500)
        var m = 0
        while (!focusedLabel().contains("info", ignoreCase = true) && m++ < 8) key(Key.DirectionDown, 400)
        key(Key.Enter, 4000)
        assertTrue("a title page: ${panes()}", "Title page" in panes())
        key(Key.DirectionLeft, 600); key(Key.DirectionLeft, 1500)
        var n = 0
        while (!focusedLabel().startsWith("Alex") && n++ < 10) key(Key.DirectionUp, 400)
        key(Key.Enter, 3000)
        assertTrue("the profile's page: ${panes()}", "You" in panes())
        back()
        assertTrue("back on the title page: ${panes()}", "Title page" in panes())
    }

    /** The Stream panel's "Why" showed the server's code word for word. */
    @Test fun theStreamPanelSaysWhyInWords() {
        assertEquals("Your Fire TV plays this file as it is. Its Dolby Vision shows as plain HDR, the layer underneath.", app.aurora.tv.ui.player.reasonText("client_dv8_base_layer"))
        assertEquals("Your Fire TV plays this file as it is.", app.aurora.tv.ui.player.reasonText("validated_original"))
        assertTrue(app.aurora.tv.ui.player.reasonText("surround_bitstream_conversion").startsWith("The sound is converted to Dolby Digital 5.1"))
    }
}
