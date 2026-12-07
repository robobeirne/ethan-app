package app.ethan.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import app.ethan.silo.PlayRequest
import app.ethan.silo.Profile
import app.ethan.tv.ui.nav.BrowseFilter
import app.ethan.tv.ui.nav.Route
import app.ethan.tv.ui.nav.Tab
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every main screen, rendered at the Fire TV's 1920x1080 against the demo
 * library. The images land in app/build/outputs/roborazzi.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class ScreensTest {
    @get:Rule val rule = createComposeRule()
    private lateinit var graph: Graph

    @OptIn(coil3.annotation.DelicateCoilApi::class)
    @Before fun setUp() {
        // Each test gets a fresh Application: the image loader must not outlive the previous one.
        coil3.SingletonImageLoader.reset()
        graph = (ApplicationProvider.getApplicationContext<EthanApp>()).graph
        graph.enterDemo(true)
        graph.store.profile = Profile("p1", "Alex", isPrimary = true)
    }

    private fun show(route: Route) {
        rule.setContent { EthanRoot(graph, route) }
        settle()
    }

    /**
     * Lets demo loads, artwork and animations finish. Robolectric draws only
     * when asked, and images start loading on draw, so draw a frame now and then.
     */
    private fun settle(ms: Long = 4000) {
        repeat((ms / 100).toInt()) { i ->
            Thread.sleep(100); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            if (i % 5 == 4) rule.onRoot().captureToImage()
        }
    }

    private fun keys(k: List<Key>, after: Long = 3000) {
        k.forEach { key -> rule.onRoot().performKeyInput { pressKey(key) }; settle(300) }
        settle(after)
    }

    private fun focused() = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().map { it.boundsInRoot }

    private fun snap(name: String) = rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")

    @Test fun connect() { graph.enterDemo(false); graph.store.server = null; show(Route.Connect); snap("01-connect") }

    @Test fun profiles() { show(Route.Profiles); snap("02-profiles") }

    @Test fun home() { show(Route.Main()); snap("03-home") }

    @Test fun homeRows() {
        show(Route.Main())
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionRight, Key.DirectionRight))
        snap("04-home-rows")
    }

    @Test fun details() { show(Route.Details("m7")); snap("05-details") }

    @Test fun episodes() {
        show(Route.Details("s0"))
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.Enter))
        snap("06-episodes")
    }

    @Test fun search() {
        show(Route.Main(Tab.Search))
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.Enter)) // types "n"
        snap("07-search")
    }

    @Test fun myList() { show(Route.Main(Tab.MyList)); snap("08-my-list") }

    @Test fun player() {
        show(Route.Player(PlayRequest("s0e1x4")))
        keys(listOf(Key.Enter), after = 1000) // pause: controls come back
        snap("09-player")
    }

    @Test fun playerScrub() {
        show(Route.Player(PlayRequest("m0")))
        keys(listOf(Key.Back)) // hide the controls
        keys(listOf(Key.DirectionRight, Key.DirectionRight, Key.DirectionRight), after = 0)
        snap("10-player-scrub")
    }

    @Test fun skipIntro() {
        show(Route.Player(PlayRequest("s0e1x2", startAt = 40.0)))
        keys(listOf(Key.Back))
        snap("11-skip-intro")
    }

    @Test fun postPlay() {
        show(Route.Player(PlayRequest("s0e1x4", startAt = 2570.0)))
        snap("12-next-episode")
    }

    @Test fun rail() {
        show(Route.Main())
        keys(listOf(Key.DirectionLeft))
        snap("13-rail")
    }

    @Test fun topTen() {
        show(Route.Main())
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown))
        snap("14-top-ten")
    }

    @Test fun cardMenu() {
        show(Route.Main())
        keys(listOf(Key.DirectionDown, Key.Menu))
        snap("15-card-menu")
    }

    @Test fun films() { show(Route.Main(Tab.Films)); snap("16-films") }

    @Test fun browse() { show(Route.Main(Tab.Browse)); snap("17-browse") }

    @Test fun browseFiltered() {
        show(Route.Browse(BrowseFilter(type = "movie", language = "ko", sort = "rating_imdb")))
        snap("18-browse-filtered")
    }

    @Test fun person() { show(Route.Person("p0")); snap("19-person") }

    @Test fun settings() { show(Route.Main(Tab.Settings)); snap("20-settings") }

    @Test fun collection() {
        show(Route.Details("m15"))
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.Enter))
        snap("21-collection")
    }
}
