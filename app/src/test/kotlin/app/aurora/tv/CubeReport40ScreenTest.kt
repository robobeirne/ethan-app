package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import app.aurora.tv.ui.nav.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Faults a Fire TV Cube reported on 0.40.0 which only a screen can show. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class CubeReport40ScreenTest {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun settle(ms: Long = 1500) {
        repeat((ms / 100).toInt()) { i ->
            Thread.sleep(100); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            if (i % 5 == 4) rule.onRoot().captureToImage()
        }
    }
    private val graph: Graph get() = (androidx.test.core.app.ApplicationProvider.getApplicationContext<AuroraApp>()).graph

    @OptIn(coil3.annotation.DelicateCoilApi::class)
    @org.junit.Before fun setUp() {
        coil3.SingletonImageLoader.reset()
        // An offer to undo from the test before would take this one's Menu key.
        app.aurora.tv.ui.components.Undo.flush()
        app.aurora.tv.ui.components.loaderDispatcher = kotlinx.coroutines.Dispatchers.Main
        graph.enterDemo(true)
        graph.store.profile = app.aurora.silo.Profile("p1", "Alex", isPrimary = true)
    }
    @org.junit.After fun tearDown() { graph.profileChanged() }

    private fun label(n: androidx.compose.ui.semantics.SemanticsNode): String =
        n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: n.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: n.boundsInRoot.toString()
    private fun focusedLabel(): String = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().singleOrNull()?.let(::label) ?: "nothing"

    /**
     * One title page in eleven opened with focus on the synopsis and not on Resume. Something else on screen took
     * focus as the page opened, with no key pressed. The page now puts focus back on its first button for a moment
     * after it opens, and leaves it alone once a key is pressed.
     */
    @Test fun aTitlePageOpensOnItsFirstButtonEvenWhenFocusIsTakenAway() {
        rule.setContent {
            val mode = androidx.compose.ui.platform.LocalInputModeManager.current
            androidx.compose.runtime.DisposableEffect(Unit) { mode.requestInputMode(androidx.compose.ui.input.InputMode.Keyboard); onDispose { } }
            AuroraRoot(graph, Route.Details("m1"))
        }
        var waited = 0
        while (focusedLabel() == "nothing" && waited++ < 60) settle(100)
        val first = focusedLabel()
        assertTrue("the page opens on Play or Resume: $first", first.startsWith("Play") || first.startsWith("Resume"))
        // Something takes focus, as the closing menu did on the device. No key is pressed.
        val others = rule.onAllNodes(SemanticsMatcher("takes focus and does not hold it") {
            it.config.contains(SemanticsActions.RequestFocus) && it.config.getOrNull(SemanticsProperties.Focused) == false
        })
        val count = others.fetchSemanticsNodes().size
        assertTrue("the page has more than one thing to focus", count > 0)
        // The clock stands for a moment, so the theft is seen before the page answers it.
        rule.mainClock.autoAdvance = false
        others[0].performSemanticsAction(SemanticsActions.RequestFocus)
        assertNotEquals("focus was taken away", first, focusedLabel())
        rule.mainClock.autoAdvance = true
        settle(600)
        assertEquals("and the page took it back", first, focusedLabel())
        // A press is the viewer's own choice: the page does not pull focus back after it.
        rule.onRoot().performKeyInput { pressKey(Key.DirectionRight) }
        settle(app.aurora.tv.ui.screens.OPEN_ON_PLAY_MS + 500)
        assertNotEquals("after a key press focus stays where the viewer put it", first, focusedLabel())
    }
}
