package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import app.aurora.silo.Profile
import app.aurora.silo.PlayRequest
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.player.DemoEngine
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

/** Up while a film plays: its chapters along the foot of the picture, with the film still running above them. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class ChapterStripTest {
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
        DemoEngine.lockSpeed = false
    }

    @After fun tearDown() { graph.profileChanged() }

    private fun settle(ms: Long) {
        repeat((ms / 100).toInt()) { i ->
            Thread.sleep(100); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            if (i % 5 == 4) rule.onRoot().captureToImage()
        }
    }

    private fun key(k: Key, after: Long = 500) { rule.onRoot().performKeyInput { pressKey(k) }; settle(after) }
    private fun remoteBack() {
        rule.runOnUiThread {
            val a = rule.activity
            a.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_BACK))
            a.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_BACK))
        }
        settle(600)
    }
    private fun has(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    private fun focused() = rule.onAllNodes(isFocused()).fetchSemanticsNodes().firstOrNull()?.config?.getOrNull(SemanticsProperties.ContentDescription)?.joinToString().orEmpty()

    /** A film a quarter of an hour in, with the controls gone by themselves. */
    private fun playing() {
        rule.setContent { AuroraRoot(graph, Route.Player(PlayRequest("m0", startAt = 900.0))) }
        settle(9000)
        assertFalse("the picture is bare", has("Chapters"))
        assertEquals("nothing on screen holds focus", "", focused())
    }

    @Test fun upOpensTheChaptersAndTheFilmPlaysOn() {
        playing()
        key(Key.DirectionUp, 800)
        assertTrue(has("Chapters"))
        val from = focused()
        assertTrue("focus starts on the part playing now: $from", from.endsWith("playing now"))
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/230-chapters-over-film.png")
        key(Key.DirectionRight); key(Key.DirectionRight)
        val to = focused()
        assertTrue("two along: $to", to.isNotEmpty() && to != from && !to.endsWith("playing now"))
        key(Key.DirectionUp)
        assertEquals("Up in the strip stays where you are", to, focused())
        key(Key.Enter, 900)
        assertFalse("the strip is gone and the picture is bare", has("Chapters"))
        assertFalse(has("Now"))
        // The jump landed there: the strip opens on the chapter picked.
        key(Key.DirectionUp, 800)
        assertEquals("$to, playing now", focused())
    }

    @Test fun downAndBackGiveTheBarePictureBack() {
        playing()
        key(Key.DirectionUp, 800); assertTrue(has("Now"))
        key(Key.DirectionDown, 600)
        assertFalse(has("Now")); assertEquals("", focused())
        key(Key.DirectionUp, 800); assertTrue("Up opens it again", has("Now"))
        remoteBack()
        assertFalse(has("Now")); assertEquals("", focused())
        assertTrue("the player is still open", rule.activity.window.decorView.isShown)
    }

    @Test fun leftAloneTheStripGoes() {
        playing()
        key(Key.DirectionUp, 800); assertTrue(has("Now"))
        // The strip's wait runs on the test clock.
        settle(16_000)
        assertFalse(has("Now"))
    }

    @Test fun fromTheTimeBarUpGoesOnToTheChapters() {
        playing()
        key(Key.DirectionDown, 700) // the controls, on Play
        key(Key.DirectionUp, 500)   // the time bar
        key(Key.DirectionUp, 800)   // the chapters
        assertTrue(has("Now"))
        key(Key.DirectionDown, 700)
        assertFalse(has("Now"))
        assertTrue("the controls it came from are back", focused().isNotEmpty())
    }
}
