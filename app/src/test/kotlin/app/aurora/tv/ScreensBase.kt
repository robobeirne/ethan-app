package app.aurora.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import app.aurora.silo.Profile
import app.aurora.tv.ui.nav.Route
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.ui.semantics.getOrNull
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What the four classes of screen tests share: the demo library, the remote and the camera. Four classes, so two run side by side. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
abstract class ScreensBase {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()

    protected lateinit var graph: Graph

    @OptIn(coil3.annotation.DelicateCoilApi::class)
    @Before fun setUp() {
        // Each test gets a fresh Application: the image loader must not outlive the previous one.
        coil3.SingletonImageLoader.reset()
        // An offer to undo from the test before would take this one's Menu key.
        app.aurora.tv.ui.components.Undo.flush()
        app.aurora.tv.ui.components.loaderDispatcher = kotlinx.coroutines.Dispatchers.Main
        graph = (ApplicationProvider.getApplicationContext<AuroraApp>()).graph
        graph.enterDemo(true)
        // These tests count Home's rows. "Your next film" loads late and has its own tests in HabitsScreenTest.
        graph.settings.nextFilmRow = false
        graph.settings.onThisDay = false
        graph.settings.providerRow = false
        // Tonight's programme has its own tests in AuroraLookTest: these count Home's rows.
        graph.settings.tonightStrip = false
        // The side menu names itself on the first openings of the app: WhereYouWereTest looks at that.
        graph.settings.railShown = 3
        graph.store.profile = Profile("p1", "Alex", isPrimary = true)
        // What the test before left standing: an offer to undo would take this test's first Menu key.
        app.aurora.tv.ui.components.Undo.flush()
        app.aurora.tv.ui.components.Listed.now.clear()
        // The demo library's history is written in December 2026. Pages that follow the calendar are read on a day of that month.
        app.aurora.tv.ui.theme.Today.now = { java.time.LocalDate.of(2026, 12, 9) }
    }

    @org.junit.After fun realDay() { app.aurora.tv.ui.theme.Today.now = { java.time.LocalDate.now() } }

    protected fun show(route: Route) {
        rule.setContent { AuroraRoot(graph, route) }
        settle()
    }

    /**
     * Lets demo loads, artwork and animations finish. Robolectric draws only
     * when asked, and images start loading on draw, so draw a frame now and then.
     */
    protected fun settle(ms: Long = 4000) {
        repeat((ms / 100).toInt()) { i ->
            Thread.sleep(100); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            if (i % 5 == 4) rule.onRoot().captureToImage()
        }
    }

    protected fun keys(k: List<Key>, after: Long = 3000) {
        k.forEach { key -> rule.onRoot().performKeyInput { pressKey(key) }; settle(300) }
        settle(after)
    }

    protected fun focused() = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().map { it.boundsInRoot }

    /** What a screen reader would say for the focused element: its label, else its text. */
    protected fun focusedLabel(): String {
        val n = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().single()
        val c = n.config
        return c.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription)?.joinToString()
            ?: c.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString()
            ?: n.boundsInRoot.toString()
    }

    /** The remote's Back, through the activity, as Fire OS delivers it. */
    protected fun back(after: Long = 3000) {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        settle(after)
    }

    /** Back as a real remote sends it: key down then key up through the activity's window. */
    protected fun remoteBack(after: Long = 3000) {
        rule.runOnUiThread {
            val a = rule.activity
            a.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_BACK))
            a.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_BACK))
        }
        settle(after)
    }

    protected fun snap(name: String) = rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")

    protected fun panes(): List<String> = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("pane") { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.PaneTitle) != null }).fetchSemanticsNodes().map { it.config[androidx.compose.ui.semantics.SemanticsProperties.PaneTitle] }

    /** The first Back in the player hides its controls, the next one leaves. */
    protected fun backOutOfPlayer() {
        org.junit.Assert.assertEquals(listOf("Player"), panes())
        var n = 0
        while ("Player" in panes() && n++ < 3) back()
        org.junit.Assert.assertFalse("Back leaves the player", "Player" in panes())
    }

    protected fun scroller() = rule.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction() and
        androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange))[0]
}
