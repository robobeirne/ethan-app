package app.aurora.tv

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import app.aurora.silo.Profile
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.nav.paneName
import app.aurora.tv.ui.screens.PagedCache
import app.aurora.tv.ui.screens.RowsMemo
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 0.36: proof. The app times itself on the device in hand and prints the numbers beside
 * Amazon's bars, and every page tells a screen reader its name.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class ProofTest {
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
        PagedCache.clear(); RowsMemo.clear()
        Pulse.reset()
    }

    @After fun tearDown() { Pulse.reset(); Pulse.clock = android.os.SystemClock::uptimeMillis; RowsMemo.clear() }

    private fun show(route: Route, ms: Long = 5000) { rule.setContent { AuroraRoot(graph, route) }; settle(ms) }

    private fun settle(ms: Long = 4000) {
        repeat((ms / 100).toInt()) { i ->
            Thread.sleep(100); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            if (i % 5 == 4) rule.onRoot().captureToImage()
        }
    }

    private fun snap(name: String) = rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
    private fun panes(): List<String> = rule.onAllNodes(SemanticsMatcher("pane") { it.config.getOrNull(SemanticsProperties.PaneTitle) != null })
        .fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.PaneTitle) }

    // ---- The arithmetic ----

    @Test fun theMedianAndTheSlowTailComeFromTheSortedList() {
        val v = longArrayOf(90, 10, 30, 20, 40, 50, 70, 60, 80, 100)
        assertEquals(60L, Pulse.percentile(v, 0.5))
        assertEquals(100L, Pulse.percentile(v, 0.95))
        assertEquals(10L, Pulse.percentile(v, 0.0))
        assertNull(Pulse.percentile(LongArray(0), 0.5))
    }

    @Test fun aTimeMeetsNearsOrMissesItsBar() {
        assertEquals(Pulse.Verdict.Meets, Pulse.verdict(100, Pulse.KEY_BAR))
        assertEquals(Pulse.Verdict.Near, Pulse.verdict(150, Pulse.KEY_BAR))
        assertEquals(Pulse.Verdict.Misses, Pulse.verdict(151, Pulse.KEY_BAR))
        assertEquals(Pulse.Verdict.Unknown, Pulse.verdict(null, Pulse.KEY_BAR))
        assertEquals(Pulse.Verdict.Meets, Pulse.fluidVerdict(99.0))
        assertEquals(Pulse.Verdict.Near, Pulse.fluidVerdict(97.5))
        assertEquals(Pulse.Verdict.Misses, Pulse.fluidVerdict(90.0))
    }

    @Test fun theFrameAfterAKeyPressAnswersIt() {
        // A frame already under way when the key went down is no answer.
        Pulse.key(1000)
        Pulse.frame(vsync = 990, total = 8.0, deadline = 16.7)
        assertEquals(0L, Pulse.report().keyCount)
        // The next one is: it began 6 ms after the press and took 12 ms.
        Pulse.frame(vsync = 1006, total = 12.0, deadline = 16.7)
        assertEquals(1L, Pulse.report().keyCount)
        assertEquals(18L, Pulse.report().keyMedianMs)
        // One press, one answer.
        Pulse.frame(vsync = 1023, total = 12.0, deadline = 16.7)
        assertEquals(1L, Pulse.report().keyCount)
        // A press that changed nothing is answered by a frame seconds later: not counted.
        Pulse.key(2000)
        Pulse.frame(vsync = 5000, total = 10.0, deadline = 16.7)
        assertEquals(1L, Pulse.report().keyCount)
    }

    @Test fun framesOnTimeNeedEnoughFramesToMeanAnything() {
        repeat(100) { Pulse.frame(it * 17L, 9.0, 16.7) }
        assertNull("100 frames say little", Pulse.report().fluidPercent)
        repeat(98) { Pulse.frame(2000 + it * 17L, 9.0, 16.7) }
        repeat(2) { Pulse.frame(4000 + it * 17L, 30.0, 16.7) }
        assertEquals(99.0, Pulse.report().fluidPercent!!, 0.001)
        assertEquals(200L, Pulse.report().frames)
    }

    @Test fun theStartIsTimedFromTheProcessNotFromTheFirstScreen() {
        var now = 5_000L
        Pulse.clock = { now }
        Pulse.born(4_000)
        now = 5_100; Pulse.firstFrame()
        now = 6_900; Pulse.homeReady()
        now = 60_000; Pulse.homeReady(); Pulse.firstFrame()
        assertEquals(1_100L, Pulse.firstFrameMs)
        assertEquals("a second visit to Home is no cold start", 2_900L, Pulse.homeReadyMs)
        now = 70_000; Pulse.playAsked(); now = 71_300; Pulse.firstPicture()
        assertEquals(1_300L, Pulse.firstPictureMs)
    }

    @Test fun theReportReadsAsPlainLines() {
        val lines = Pulse.lines(Pulse.Report(1100, 2900, 48, 96, 240, 99.4, 5210, 1300, 212, turnPercent = 98.2, turns = 14, turnFrames = 290))
        assertEquals(listOf("Start to first picture", "Start to Home", "Key press to screen", "Frames on time", "Page turns", "Memory", "Play to picture"), lines.map { it.title })
        assertEquals("1.1 s · Meets the bar", lines[0].value)
        assertEquals("48 ms · Meets the bar", lines[2].value)
        assertTrue(lines[2].help, lines[2].help.contains("last 200 presses") && lines[2].help.contains("96 ms"))
        assertEquals("99.4% · Meets the bar", lines[3].value)
        assertEquals("98.2% · Near the bar", lines[4].value)
        assertTrue(lines[4].help, lines[4].help.contains("over 14 page turns") && lines[4].help.contains("Pages open from the card"))
        assertEquals("212 MiB · Meets the bar", lines[5].value)
        assertEquals("1.3 s", lines[6].value)
        val empty = Pulse.lines(Pulse.Report(null, null, null, null, 0, null, 0, null, null))
        assertEquals("Not measured yet", empty[2].value)
        assertEquals("Open a few titles first", empty[4].value)
        assertEquals("Play something first", empty[6].value)
        val slow = Pulse.lines(Pulse.Report(2600, 9000, 180, 400, 50, 93.0, 900, 4000, 460, turnPercent = 90.0, turns = 3, turnFrames = 60))
        assertEquals(listOf(Pulse.Verdict.Misses, Pulse.Verdict.Near, Pulse.Verdict.Misses, Pulse.Verdict.Misses, Pulse.Verdict.Misses, Pulse.Verdict.Near, Pulse.Verdict.Misses), slow.map { it.verdict })
    }

    @Test fun framesDrawnWhileAPageOpensAreCountedOnTheirOwn() {
        var now = 10_000L
        Pulse.clock = { now }
        repeat(50) { Pulse.frame(it * 17L, 9.0, 16.7) }
        assertNull("no page has turned yet", Pulse.report().turnPercent)
        // Three page turns of 400 ms each: twenty frames apiece, two of them late in the last.
        repeat(3) { n ->
            now = 20_000L + n * 5_000L
            Pulse.pageTurn(400)
            repeat(20) { i -> Pulse.frame(now + i * 17L, if (n == 2 && i < 2) 30.0 else 9.0, 16.7) }
            // Frames after the move belong to the page, not to the turn.
            repeat(30) { i -> Pulse.frame(now + 1000 + i * 17L, 9.0, 16.7) }
        }
        val r = Pulse.report()
        assertEquals(3L, r.turns)
        assertEquals(60L, r.turnFrames)
        assertEquals(100.0 * 58 / 60, r.turnPercent!!, 0.001)
    }

    @Test fun theLateFramesNameTheirPageAndTheirStage() {
        Pulse.page = "Home"; repeat(200) { Pulse.frame(it * 17L, 9.0, 16.7, doubleArrayOf(0.0, 4.0, 3.0, 1.0, 1.0)) }
        Pulse.page = "Title pages"
        repeat(150) { Pulse.frame(9_000 + it * 17L, 9.0, 16.7, doubleArrayOf(0.0, 4.0, 3.0, 1.0, 1.0)) }
        repeat(30) { Pulse.frame(20_000 + it * 17L, 30.0, 16.7, doubleArrayOf(0.0, 20.0, 8.0, 1.0, 1.0)) }
        repeat(10) { Pulse.frame(30_000 + it * 17L, 30.0, 16.7, doubleArrayOf(0.0, 6.0, 20.0, 1.0, 1.0)) }
        Pulse.page = "Player"; repeat(5) { Pulse.frame(40_000 + it * 17L, 60.0, 16.7) }
        val r = Pulse.report()
        assertEquals("five frames of the player say nothing", listOf("Title pages", "Home"), r.pages.map { it.first })
        val lines = Pulse.lines(r).associateBy { it.title }
        assertEquals("Title pages · 78%", lines.getValue("Slowest page").value)
        assertEquals("Building the page · 75%", lines.getValue("What makes frames late").value)
        assertTrue(lines.getValue("What makes frames late").help, "drawing 25%" in lines.getValue("What makes frames late").help)
    }

    // ---- Every page has a name ----

    @Test fun everyPageButHomeNamesItself() {
        assertNull("Home's tabs name themselves", paneName(Route.Main()))
        assertEquals("Who’s watching", paneName(Route.Profiles))
        assertEquals("Settings, home screen", paneName(Route.SettingsPage("home-screen")))
        assertEquals("Greta Lind", paneName(Route.Person("p", "Greta Lind")))
        assertEquals("Person", paneName(Route.Person("p")))
    }

    @Test fun aScreenReaderHearsItIsOnHome() {
        show(Route.Main())
        assertTrue("Home says Home: ${panes()}", "Home" in panes())
    }

    @Test fun aScreenReaderHearsItIsOnSeries() {
        show(Route.Main(Tab.Series))
        assertTrue("Series says Series: ${panes()}", "Series" in panes())
    }

    @Test fun aTitlePageSaysSo() {
        show(Route.Details("m7"))
        assertTrue("${panes()}", "Title page" in panes())
    }

    // ---- The page ----

    @Test fun thisFireTvShowsItsNumbersAgainstTheBars() {
        var now = 10_000L
        Pulse.clock = { now }
        Pulse.born(9_000); now = 10_050; Pulse.firstFrame(); now = 11_800; Pulse.homeReady()
        repeat(40) { i -> Pulse.key(20_000L + i * 400); Pulse.frame(20_005L + i * 400, 11.0 + i % 9, 16.7) }
        repeat(400) { Pulse.frame(40_000L + it * 17, 9.0, 16.7) }
        show(Route.SettingsPage("speed"))
        assertTrue(has("Speed on this Fire TV"))
        assertTrue(has("Start to Home"))
        assertTrue(has("Meets the bar"))
        assertTrue(has("Key press to screen"))
        assertTrue(has("Play something first"))
        snap("220-speed-on-this-fire-tv")
    }
}
