package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import app.aurora.silo.Profile
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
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

/**
 * 0.46: the strip of tabs across Films and Series, the green count of unwatched episodes on
 * series posters, and the button that marks a whole series watched.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class LibraryTabsScreenTest {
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
        graph.settings.nextFilmRow = false
        graph.settings.onThisDay = false
        graph.settings.providerRow = false
        graph.settings.tonightStrip = false
        graph.store.profile = Profile("p1", "Alex", isPrimary = true)
    }

    // The question of the mark test is app-wide: it must not stay open for the next test.
    @After fun tearDown() { graph.settings.kidsMode = "auto"; app.aurora.tv.ui.components.Confirm.close() }

    private fun show(route: Route) { rule.setContent { AuroraRoot(graph, route) }; settle() }

    private fun settle(ms: Long = 4000) {
        repeat((ms / 100).toInt()) { i ->
            Thread.sleep(100); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            if (i % 5 == 4) rule.onRoot().captureToImage()
        }
    }

    private fun back(after: Long = 2500) {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        settle(after)
    }

    private fun keys(k: List<Key>, after: Long = 2500) {
        k.forEach { key -> rule.onRoot().performKeyInput { pressKey(key) }; settle(300) }
        settle(after)
    }

    private fun focused() = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes()
    private fun focusedLabel(): String = focused().firstOrNull()?.config?.let { c ->
        c.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription)?.joinToString()
            ?: c.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString()
    }.orEmpty()

    private fun snap(name: String) = rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
    private fun labelled(text: String) = rule.onAllNodes(hasContentDescription(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    @Test fun theSeriesPageOpensOnHomeWithTheStrip() {
        show(Route.Main(Tab.Series))
        // 0.47: the six tabs the household asked for.
        listOf("Featured", "All", "Continue", "For you", "Best of", "Networks").forEach {
            assertTrue("no $it tab", rule.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty())
        }
        keys(listOf(Key.DirectionUp), after = 600)
        assertEquals("Featured, selected", focusedLabel())
        snap("236-series-tab-strip")
    }

    @Test fun continueOpensInPlaceAndBackReturnsHome() {
        show(Route.Main(Tab.Series))
        keys(listOf(Key.DirectionUp, Key.DirectionRight, Key.DirectionRight), after = 600)
        assertEquals("Continue", focusedLabel())
        keys(listOf(Key.Enter), after = 3000)
        assertEquals("focus stays on the tab", "Continue, selected", focusedLabel())
        // The demo has one series part watched: it shows with its episodes to go.
        assertTrue("a started series is listed: ${texts()}", has("episodes to go") || has("episode to go"))
        snap("237-series-continue")
        keys(listOf(Key.DirectionDown), after = 600)
        assertTrue("Down reaches a poster: ${focusedLabel()}", focusedLabel().contains("unwatched episode"))
        back()
        assertTrue("back on Home: ${focusedLabel()}", has("Genres") || focusedLabel() == "Featured, selected")
    }

    @Test fun unwatchedPostersCarryTheGreenCount() {
        show(Route.Main(Tab.Series))
        rule.onNodeWithText("All").performClick(); settle()
        assertTrue("series posters name their unwatched episodes", labelled("unwatched episodes"))
        snap("238-series-unwatched-counts")
    }

    @Test fun filmsBestOf() {
        show(Route.Main(Tab.Films))
        rule.onNodeWithText("Best of").performClick(); settle()
        snap("239-films-best-of")
        assertTrue("Best of lists films with their scores: ${texts()}", has("IMDb"))
    }

    @Test fun kidsModeKeepsItsShortStrip() {
        graph.settings.kidsMode = "on"
        show(Route.Main(Tab.Films))
        assertFalse("no Categories in Kids mode", rule.onAllNodesWithText("Categories").fetchSemanticsNodes().isNotEmpty())
        assertFalse("no Studios in Kids mode", rule.onAllNodesWithText("Studios").fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun aSeriesPageMarksTheWholeSeries() {
        show(Route.Details("s1")); settle(1500)
        // One row of buttons stands on the page. The mark for the whole series waits under More.
        rule.onAllNodesWithContentDescription("More")[0].performClick(); settle(900)
        snap("241-series-mark-watched")
        rule.onNodeWithText("Mark every episode watched").performClick(); settle(1500)
        assertTrue("it asks first: ${texts()}", has("Mark every episode watched"))
        snap("242-series-mark-ask")
        rule.onNodeWithText("Cancel").performClick(); settle(800)
    }

    private fun texts() = rule.onAllNodes(androidx.compose.ui.test.hasText("", substring = true)).fetchSemanticsNodes()
        .mapNotNull { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString() }.take(40)
}
