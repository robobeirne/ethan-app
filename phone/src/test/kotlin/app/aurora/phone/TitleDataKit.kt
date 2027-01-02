package app.aurora.phone

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import app.aurora.silo.Catalog
import app.aurora.silo.Item
import app.aurora.silo.Profile
import app.aurora.silo.ScoreShelf
import app.aurora.silo.SiloRequest
import app.aurora.silo.SiloResponse
import app.aurora.silo.SiloTransport
import app.aurora.silo.titles.TitleData
import app.aurora.touch.DataPrefs
import app.aurora.touch.Keep
import app.aurora.touch.TouchEnv
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.async
import org.robolectric.RuntimeEnvironment

/**
 * What the tests of 0.58's title data share: the demo library with a stand-in for the outside service behind it,
 * settings kept in memory, and the ways a finger takes through the app.
 */
@OptIn(ExperimentalTestApi::class)
internal class TitleDataKit(private val rule: ComposeTestRule, private val test: Any, private val device: String, private val feature: String) {
    /** Every question that left for the outside service, as it was sent. */
    val asked = mutableListOf<SiloRequest>()
    var code = 200
    /** What the service says to a question, by its address. */
    var answer: (String) -> String = { "{}" }
    var headers: Map<String, String> = emptyMap()
    /** What the page opened last asked the catalogue for. */
    var opened: String? = null
    /** The numbers the catalogue gives every title. */
    var numbers: (Item) -> Item = { it }

    val kept = object : Keep { val m = mutableMapOf<String, String?>(); override fun get(key: String) = m[key]; override fun set(key: String, value: String?) { m[key] = value } }
    private val net = object : SiloTransport {
        override suspend fun send(request: SiloRequest): SiloResponse {
            asked += request
            return object : SiloResponse {
                override val code = this@TitleDataKit.code
                override fun header(name: String): String? = headers[name]
                override fun string() = if (this@TitleDataKit.code != 200) """{"error":"no"}""" else answer(request.url)
                override fun read(buffer: ByteArray) = -1
                override fun close() {}
            }
        }
    }
    val graph get() = (RuntimeEnvironment.getApplication() as PhoneApp).graph
    val data = TitleData(net, { ScoreShelf.Memory() }, "${graph.brandName}/test (Android)")

    /** The app's own graph, with the demo library, this kit's stand-in service and its settings. */
    val env: TouchEnv by lazy {
        val g = graph
        g.demo = true; g.store.profile = Profile("p1", "Alex", isPrimary = true)
        object : TouchEnv by g {
            override val catalog: Catalog = object : Catalog by g.demoCatalog { override suspend fun item(id: String) = numbers(g.demoCatalog.item(id)).also { opened = id } }
            override val keep: Keep get() = kept
            override val titleData = data
        }
    }
    fun before() { app.aurora.touch.clearTheTable(); DataPrefs.asksInDemo = true; DataPrefs.keySheet = false; DataPrefs.keySaid = "" }
    fun after() { DataPrefs.asksInDemo = false; DataPrefs.keySheet = false; DataPrefs.keySaid = ""; graph.store.profile = null }

    /** Runs [block] off the main thread and keeps the main thread's own work going meanwhile, as on a device. A picture loader that waits for the main thread would wait for ever otherwise. */
    fun <T> offMain(block: suspend () -> T): T {
        val job = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).async { block() }
        val until = System.currentTimeMillis() + 120_000
        while (!job.isCompleted) {
            check(System.currentTimeMillis() < until) { job.cancel(); "not done in two minutes" }
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(5)
        }
        return kotlinx.coroutines.runBlocking { job.await() }
    }

    fun words(t: String) = hasText(t, substring = true) or hasContentDescription(t, substring = true)
    fun shows(t: String) = rule.onAllNodes(words(t)).fetchSemanticsNodes().isNotEmpty()
    fun waitFor(t: String) = rule.orPicture(test) { rule.waitUntilAtLeastOneExists(words(t), 10_000) }
    fun tap(t: String) { rule.onAllNodes((hasText(t) or hasContentDescription(t) or hasText(t, substring = true)) and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }
    fun type(t: String) { rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput(t); rule.waitForIdle() }
    /** Brings [t] into the window, where the page can scroll to it. */
    fun reach(t: String) { try { rule.onAllNodes(words(t)).onFirst().performScrollTo() } catch (_: Throwable) {}; rule.waitForIdle() }
    fun snap(name: String) {
        repeat(3) { Thread.sleep(120); rule.mainClock.advanceTimeBy(400); rule.waitForIdle() }
        rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-058-$feature-$name.png")
    }

    /** From Home to the page of a film: Films, and the first poster there. */
    fun openFilm() {
        waitFor("Continue watching"); tap("Films"); waitFor("Genres")
        val films = listOf("Ninefold", "The Lantern Keeper", "A Quiet Harbour", "Glass Orchard", "Undercurrent", "Northbound")
        val poster = SemanticsMatcher("a film's poster") { n -> n.config.getOrNull(SemanticsProperties.ContentDescription)?.any { d -> films.any { d.startsWith(it) } } == true } and hasClickAction()
        rule.orPicture(test) { rule.waitUntilAtLeastOneExists(poster, 10_000) }
        opened = null
        rule.onAllNodes(poster).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        rule.orPicture(test) { rule.waitUntil(10_000) { rule.waitForIdle(); opened != null && (shows("Resume") || shows("Play")) } }
        rule.hung()
    }

    /** From Home to Settings, where the search field stands. */
    fun openSettings() {
        waitFor("Continue watching"); rule.place("You", "Switch profile")
        if (rule.onAllNodes(hasText("Settings") and hasClickAction()).fetchSemanticsNodes().isEmpty()) rule.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(words("Settings"))
        rule.waitForIdle(); tap("Settings"); waitFor("Search settings")
    }
    /** The page of settings called [page], by its door in the list. */
    fun openPage(page: String, first: String) {
        openSettings()
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText(page) and hasClickAction()); rule.waitForIdle(); tap(page); waitFor(first)
    }
    /** The setting called [name], as the search field finds it: the setting itself, with its switch. */
    fun findSetting(typed: String, name: String) { openSettings(); type(typed); waitFor(name) }
}
