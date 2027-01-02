package app.aurora.phone

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.silo.Profile
import app.aurora.silo.SiloRequest
import app.aurora.silo.SiloResponse
import app.aurora.silo.SiloTransport
import app.aurora.silo.discover.TvMaze
import app.aurora.touch.Keep
import app.aurora.touch.Previously
import app.aurora.touch.SeriesRoom
import app.aurora.touch.SeriesSet
import app.aurora.touch.TouchApp
import app.aurora.touch.TouchEnv
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

/**
 * What the four series-page tests share: the demo library on 9 December 2026, its "The Ninth Precinct" (four seasons
 * of eight, ten episodes watched, episode 6 of season 3 not in the library), and a TVmaze that must never be asked.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class SeriesTouchBase(protected val device: String, private val feature: String) {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    protected val kept = object : Keep { val m = mutableMapOf<String, String?>(); override fun get(key: String) = m[key]; override fun set(key: String, value: String?) { m[key] = value } }
    /** What went to TVmaze. */
    protected val asked = mutableListOf<String>()
    /** What reached the player. */
    protected val played = mutableListOf<PlayRequest>()
    protected lateinit var env: TouchEnv
    protected val graph get() = (RuntimeEnvironment.getApplication() as PhoneApp).graph
    private val net = object : SiloTransport { override suspend fun send(request: SiloRequest): SiloResponse { asked += request.url; error("the demo asks nobody") } }

    protected fun start() {
        graph.demo = true; graph.store.profile = Profile("p1", "Alex", isPrimary = true)
        env = object : TouchEnv by graph {
            override val keep: Keep get() = kept
            override val tvmaze = TvMaze(net)
            override fun play(item: Item, request: PlayRequest) { if (!Previously.holds(this, item, request)) played += request }
        }
        rule.setContent { TouchApp(env) }
        waitFor("Continue watching")
    }

    @Before fun fresh() { app.aurora.touch.clearTheTable(); app.aurora.touch.Memo.clear(); Previously.drop(); SeriesRoom.forget(); SeriesSet.today = { LocalDate(2026, 12, 9) } }
    @After fun away() { Previously.drop(); SeriesRoom.forget(); SeriesSet.today = { app.aurora.silo.today() }; graph.store.profile = null }

    protected fun words(t: String) = hasText(t, substring = true) or hasContentDescription(t, substring = true)
    protected fun shows(m: SemanticsMatcher) = rule.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    protected fun shows(t: String) = shows(words(t))
    protected fun waitFor(m: SemanticsMatcher) = rule.orPicture(this) { rule.waitUntilAtLeastOneExists(m, 10_000) }
    protected fun waitFor(t: String) = waitFor(words(t))
    protected fun gone(t: String) = rule.orPicture(this) { rule.waitUntilDoesNotExist(words(t), 10_000) }
    protected fun tap(m: SemanticsMatcher) { rule.onAllNodes(m and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }
    protected fun tap(t: String) { rule.onAllNodes((hasText(t) or hasContentDescription(t) or hasText(t, substring = true)) and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }
    /** Every word on the screen: text and what a screen reader says. */
    protected fun all(): List<String> = rule.onAllNodes(isRoot()).fetchSemanticsNodes().flatMap { root ->
        val out = ArrayList<String>()
        fun walk(n: androidx.compose.ui.semantics.SemanticsNode) {
            n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.forEach { out += it.text }
            n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription)?.forEach { out += it }
            n.children.forEach(::walk)
        }
        walk(root); out
    }

    /** Brings [m] into view in whichever list of the page holds it, once the page has it. */
    protected fun find(m: SemanticsMatcher) {
        val end = System.currentTimeMillis() + 10_000
        while (!shows(m) && System.currentTimeMillis() < end) {
            for (i in rule.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().indices) { if (shows(m)) return; runCatching { rule.onAllNodes(hasScrollToNodeAction())[i].performScrollToNode(m) }; rule.waitForIdle() }
            Thread.sleep(50); rule.mainClock.advanceTimeBy(100)
        }
    }
    protected fun find(t: String) = find(words(t))
    /** Every list of the page, down to its last line: what stands under the episodes is there then, if it is there at all. */
    protected fun toTheEnd() {
        val never = hasText("\u0000 nothing says this")
        for (i in rule.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().indices) runCatching { rule.onAllNodes(hasScrollToNodeAction())[i].performScrollToNode(never) }
        rule.waitForIdle()
    }
    /** Brings [m] into sight for a picture, where it stands further down a part of the page that is already there. */
    protected fun see(m: SemanticsMatcher) { runCatching { rule.onAllNodes(m).onFirst().performScrollTo() }; rule.waitForIdle() }
    protected fun see(t: String) = see(words(t))

    protected fun snap(name: String) {
        repeat(3) { Thread.sleep(120); rule.mainClock.advanceTimeBy(400); rule.waitForIdle() }
        rule.hung()
        rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-058-$feature-$name.png")
    }

    /** A picture of the page as it stands this moment, for a list that a wait would move. */
    protected fun snapNow(name: String) { rule.waitForIdle(); rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-058-$feature-$name.png") }

    /** From Home to the page of a series, by its card on the Series tab. */
    protected fun openSeries(name: String = "The Ninth Precinct") {
        tap("Series"); waitFor("Genres")
        val card = hasContentDescription(name, substring = true) and !hasContentDescription("Options", substring = true) and hasClickAction()
        find(card); tap(card); waitFor("Rate"); rule.waitForIdle()
    }

    /** To the page of title settings, as a person goes: You, Settings, Cards and title pages. */
    protected fun openTitleSettings() {
        rule.place("You", "Switch profile")
        find("Settings"); tap("Settings"); waitFor("Search settings")
        find(hasText("Cards and title pages") and hasClickAction()); tap("Cards and title pages"); waitFor("Score on cards")
    }
}
