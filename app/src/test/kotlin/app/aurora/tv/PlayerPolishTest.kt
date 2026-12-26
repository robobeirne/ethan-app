package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import app.aurora.silo.PlayRequest
import app.aurora.silo.Profile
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

/**
 * The player changes of 0.29, driven with the remote: picture fit, live stream figures,
 * a subtitle delay tried before it is saved, tracks that say what they are, every subtitle
 * language, a way back after an automatic skip, Silo's own skip intervals on the buttons,
 * the Previous key, and a page for the end of a series.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class PlayerPolishTest {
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

    private fun show(route: Route, ms: Long = 4000) { rule.setContent { AuroraRoot(graph, route) }; settle(ms) }

    private fun settle(ms: Long = 4000) {
        repeat((ms / 100).toInt()) { i ->
            Thread.sleep(100); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            if (i % 5 == 4) rule.onRoot().captureToImage()
        }
    }

    private fun keys(k: List<Key>, after: Long = 1500) {
        k.forEach { key -> rule.onRoot().performKeyInput { pressKey(key) }; settle(300) }
        settle(after)
    }

    private fun <T> read(block: suspend () -> T): T = kotlinx.coroutines.runBlocking { block() }
    private fun snap(name: String) = rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
    private fun said(text: String) = rule.onAllNodes(hasContentDescription(text, substring = true, ignoreCase = true)).fetchSemanticsNodes().isNotEmpty()
    private fun click(text: String, after: Long = 800) {
        rule.onAllNodes(androidx.compose.ui.test.hasText(text, substring = true) and androidx.compose.ui.test.hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); settle(after)
    }
    private fun focusedLabel(): String = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().firstOrNull()?.config?.let { c ->
        c.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription)?.joinToString()
            ?: c.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString()
    }.orEmpty()

    @Test fun thePictureFitsFillsOrStretches() {
        show(Route.Player(PlayRequest("m3", startAt = 600.0)), 5000)
        keys(listOf(Key.Info))
        assertTrue(has("Picture"))
        keys(List(1) { Key.DirectionRight } + List(8) { Key.DirectionDown }, after = 500)
        assertTrue("speeds reach three times: ${focusedLabel()}", focusedLabel().startsWith("3×"))
        keys(listOf(Key.DirectionLeft), after = 500)
        // 0.37: the panel lists its parts on the left. A part's choices show when it is opened.
        click("Picture")
        assertTrue("Fit explains itself", has("The whole picture"))
        snap("177-playback-panel")
        click("Fill")
        assertEquals("fill", graph.settings.pictureFit)
        assertTrue("and says so: ${app.aurora.tv.ui.components.Toast.message}", app.aurora.tv.ui.components.Toast.message == "Picture: Fill")
        assertTrue("the sheet stays, and explains Fill", has("trims the edges"))
        keys(listOf(Key.Info)); assertFalse("Info puts it away", has("trims the edges"))
        keys(listOf(Key.Info))
        assertTrue("the panel comes back on Fill", has("trims the edges"))
    }

    @Test fun anotherVersionIsOnePressAway() {
        show(Route.Player(PlayRequest("m7", startAt = 600.0)), 5000)
        keys(listOf(Key.Info))
        assertTrue("the film's files are a part of the panel", has("Version"))
        click("Version")
        snap("186-version-in-player")
        assertTrue(has("Another cut or file of this title"))
    }

    @Test fun thePictureChoiceLastsForTheNextFilm() {
        graph.settings.pictureFit = "stretch"
        show(Route.Player(PlayRequest("m4", startAt = 600.0)), 5000)
        keys(listOf(Key.Info))
        assertTrue("the part says what it stands at", has("Stretch"))
        click("Picture")
        assertTrue(has("shapes change"))
    }

    @Test fun liveFiguresSitInTheCorner() {
        show(Route.Player(PlayRequest("m3", startAt = 600.0)), 5000)
        assertFalse("off unless asked for", has("s ahead"))
        keys(listOf(Key.Info))
        click("Stream")
        click("Keep live stream figures")
        assertTrue(graph.settings.liveStats)
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        settle(6000) // the panel closes, then the controls hide themselves
        snap("178-live-stats")
        assertTrue("the buffer is read out", has("24 s ahead"))
        assertTrue(has("18.4 Mbps"))
        assertTrue(has("Dropped"))
        snap("178-live-stats")
    }

    @Test fun tracksSayWhatTheyAreMadeOf() {
        show(Route.Player(PlayRequest("m3", startAt = 600.0)), 5000)
        keys(listOf(Key.Captions))
        snap("179-track-details")
        assertTrue("the name on the box, and how many speakers", has("Dolby Digital+ · 5.1"))
        assertTrue(has("Stereo"))
        assertFalse("no word only an engineer knows", has("AAC") || has("SRT"))
        assertTrue("what the third one does is said in its name", has("English, sounds described"))
        snap("179-track-details")
    }

    @Test fun aSubtitleDelayIsTriedBeforeItIsSaved() {
        show(Route.Player(PlayRequest("m3", startAt = 600.0)), 5000)
        keys(listOf(Key.Captions))
        click("French")
        assertTrue("the sheet stays after a pick", has("How subtitles look"))
        click("Too early or too late?")
        assertTrue(has("Subtitle timing"))
        assertTrue(has("Original timing"))
        assertFalse("nothing to save yet", has("Use "))
        click("0.1 s later"); click("0.1 s later"); click("0.1 s later")
        assertTrue("the draft shows", has("0.3 s later"))
        assertTrue("it is on the film at once, and says what Back does", has("On the film now. Back keeps it"))
        assertTrue(has("Use 0.3 s later"))
        snap("180-subtitle-delay")
        click("1 s earlier")
        assertTrue(has("Use 0.7 s earlier"))
        click("Use 0.7 s earlier", after = 900)
        assertEquals("saved once", "Subtitles: 0.7 s earlier", app.aurora.tv.ui.components.Toast.message)
    }

    @Test fun subtitleSearchOffersEveryLanguage() {
        show(Route.Player(PlayRequest("m3", startAt = 600.0)), 5000)
        keys(listOf(Key.Captions))
        click("Find subtitles online")
        assertTrue(has("Choose a language"))
        assertTrue(has("More languages"))
        click("More languages")
        assertTrue("the long list, by name", has("Arabic") && has("Danish"))
        assertFalse("without the three already offered", has("More languages"))
        snap("181-subtitle-languages")
    }

    @Test fun anAutomaticSkipOffersAWayBack() {
        graph.settings.skipIntro = "auto"
        show(Route.Player(PlayRequest("s0e1x1", startAt = 25.0)), 3000)
        keys(listOf(Key.Back), after = 3200) // hide the controls and let the clock reach the intro
        snap("182-intro-skipped-undo")
        assertTrue("the skip says what it did: ${focusedLabel()}", has("Intro skipped"))
        assertTrue(has("Watch the intro"))
        snap("182-intro-skipped-undo")
        click("Watch the intro", after = 1200)
        assertFalse(has("Intro skipped"))
        assertTrue("back in the intro, with the button to leave it", has("Skip intro"))
    }

    @Test fun theButtonsUseSilosOwnIntervals() {
        show(Route.Player(PlayRequest("m3", startAt = 600.0)), 5000)
        // Set after the profile's settings load, as a change made on another screen would arrive.
        rule.runOnUiThread { graph.features = graph.features.copy(skipBackSeconds = 15, skipForwardSeconds = 30) }
        keys(listOf(Key.DirectionDown), after = 800)
        // The bar no longer holds two buttons for this: the remote's own keys take the steps.
        fun at() = Regex("(\\d+) minutes?(?: (\\d+) seconds?)?").find(focusedLabel())?.let { it.groupValues[1].toInt() * 60 + (it.groupValues[2].toIntOrNull() ?: 0) } ?: -1
        keys(listOf(Key.MediaPause, Key.MediaRewind), after = 400)
        val start = at()
        assertTrue("the bar has the place: ${focusedLabel()}", start in 560..600)
        keys(listOf(Key.MediaRewind), after = 400)
        assertEquals(start - 15, at())
        keys(listOf(Key.MediaFastForward), after = 400)
        assertEquals(start + 15, at())
        snap("183-skip-intervals")
    }

    @Test fun theBarHoldsNoButtonsForWhatTheArrowsDo() {
        show(Route.Player(PlayRequest("m3", startAt = 600.0)), 5000)
        keys(listOf(Key.DirectionDown), after = 800)
        assertFalse(said("Back 10 seconds") || said("Forward 10 seconds"))
        assertTrue("sound and subtitles, and how it plays, stay in reach", said("Subtitles") && said("Playback"))
    }

    @Test fun previousGoesToTheEpisodeBeforeFromTheStart() {
        show(Route.Player(PlayRequest("s0e1x2", startAt = 0.0)), 2500)
        val one = read { graph.demoCatalog.watch("s0e1x1") }
        val two = read { graph.demoCatalog.watch("s0e1x2") }
        assertTrue("episode two is up: ${two.title}", has(two.title))
        keys(listOf(Key.MediaPrevious), after = 3000)
        keys(listOf(Key.DirectionDown), after = 600) // the name stands with the controls
        assertTrue("episode one plays: ${one.title}", has(one.title))
        assertFalse(has(two.title))
    }

    @Test fun previousRestartsFromFurtherIn() {
        show(Route.Player(PlayRequest("s0e1x2", startAt = 900.0)), 5000)
        val two = read { graph.demoCatalog.watch("s0e1x2") }
        keys(listOf(Key.MediaPrevious), after = 1500)
        assertTrue("still episode two", has(two.title))
        assertTrue("from the start: the whole 52 minutes are left", has("-51:5"))
    }

    @Test fun theLastEpisodeEndsOnItsOwnPage() {
        // Lowtide runs three seasons of six. Its episodes are 44 minutes long.
        show(Route.Player(PlayRequest("s0e3x6", startAt = 2637.0)), 5000)
        settle(4000)
        snap("184-series-end")
        assertTrue("the page says so", has("ALL CAUGHT UP"))
        assertTrue(has("was the last episode on this server"))
        assertTrue("what else is on the go", has("ON THE GO"))
        assertTrue("focus starts on the first card: ${focusedLabel()}", focusedLabel().startsWith("Play "))
        snap("184-series-end")
    }

    @Test fun anEpisodeWithMoreToComeStillPlaysOn() {
        show(Route.Player(PlayRequest("s0e1x1", startAt = 2877.0)), 5000)
        settle(3000)
        assertFalse(has("ALL CAUGHT UP"))
    }
}
