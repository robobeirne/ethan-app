package app.aurora.phone

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import app.aurora.silo.Catalog
import app.aurora.silo.MdbList
import app.aurora.silo.Profile
import app.aurora.silo.SiloRequest
import app.aurora.silo.SiloResponse
import app.aurora.silo.SiloTransport
import app.aurora.touch.Keep
import app.aurora.touch.Prefs
import app.aurora.touch.TouchApp
import app.aurora.touch.TouchEnv
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** MDBList's scores on a title page, and the sheet in Settings where the key goes in. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class MoreScoresBase(private val device: String) {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private var code = 200
    private val asked = mutableListOf<String>()
    private val all = """{"ids":{"tmdb":603},"ratings":[{"source":"imdb","value":8.7,"score":87},{"source":"metacritic","value":73,"score":73},{"source":"metacriticuser","value":8.9,"score":89},
        {"source":"trakt","value":87,"score":87},{"source":"tomatoes","value":83,"score":83},{"source":"popcorn","value":85,"score":85},{"source":"tmdb","value":82,"score":82},
        {"source":"letterboxd","value":4.2,"score":84},{"source":"rogerebert","value":3.5,"score":88},{"source":"myanimelist","value":8.65,"score":87},{"source":"anilist","value":86,"score":86}]}"""
    private val net = object : SiloTransport {
        override suspend fun send(request: SiloRequest): SiloResponse {
            asked += request.url
            return object : SiloResponse {
                override val code = this@MoreScoresBase.code
                override fun header(name: String): String? = null
                override fun string() = if ("/user" in request.url) """{"username":"someone","api_requests":1000,"api_requests_count":1}""" else if (request.method == "POST") request.body!!.decodeToString().substringAfter('[').substringBefore(']').split(',').joinToString(",", "[", "]") { """{"ids":{"tmdb":$it},"ratings":[{"source":"metacritic","value":${(40 + it.toInt()).coerceAtMost(99)}}]}""" } else all
                override fun read(buffer: ByteArray) = -1
                override fun close() {}
            }
        }
    }
    private val shelf = object : Keep { val m = mutableMapOf<String, String?>(); override fun get(key: String) = m[key]; override fun set(key: String, value: String?) { m[key] = value } }

    private fun start() {
        val graph = RuntimeEnvironment.getApplication().let { (it as PhoneApp).graph }
        graph.demo = true; graph.store.profile = Profile("p1", "Alex", isPrimary = true)
        val env = object : TouchEnv by graph {
            override val catalog: Catalog = object : Catalog by graph.demoCatalog { override suspend fun item(id: String) = graph.demoCatalog.item(id).copy(tmdbId = "603")
                private val numbers = LinkedHashMap<String, String>()
                override suspend fun query(q: app.aurora.silo.CatalogQuery) = graph.demoCatalog.query(q).let { p -> p.copy(items = p.items.map { i -> i.copy(tmdbId = numbers.getOrPut(i.id) { "${numbers.size + 1}" }) }) } }
            override val keep: Keep get() = shelf
            override val mdblist = MdbList(net)
        }
        rule.setContent { TouchApp(env) }
    }
    @Before fun fresh() = app.aurora.touch.clearTheTable()
    @After fun away() { Prefs.chooseMdbKey(""); RuntimeEnvironment.getApplication().let { (it as PhoneApp).graph.store.profile = null } }

    private fun words(t: String) = hasText(t, substring = true) or hasContentDescription(t, substring = true)
    private fun waitFor(t: String) = rule.orPicture(this) { rule.waitUntilAtLeastOneExists(words(t), 10_000) }
    private fun tap(t: String) { rule.onAllNodes((hasText(t) or hasContentDescription(t) or hasText(t, substring = true)) and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }
    private fun snap(name: String) {
        repeat(3) { Thread.sleep(120); rule.mainClock.advanceTimeBy(400); rule.waitForIdle() }
        rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-scores-$name.png")
    }

    @Test fun aFilmShowsAllEleven() {
        // IMDb stands in the line of facts already, as the server gave it.
        shelf["prefs.mdbKey"] = "k"
        start(); waitFor("Continue watching")
        val dots = SemanticsMatcher("the dots of a card") { it.config.getOrNull(SemanticsProperties.ContentDescription)?.any { d -> d.startsWith("Options for") } == true }
        rule.waitUntilAtLeastOneExists(dots, 10_000)
        rule.onAllNodes(dots and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); waitFor("Details"); tap("Details"); waitFor("Letterboxd"); snap("film")
        for (w in listOf(" IMDb", "83%", "85%", "73", "8.9", "4.2", "3.5", "87%", "8.2", "8.65", "86%")) assertTrue(w, rule.onAllNodes(words(w)).fetchSemanticsNodes().isNotEmpty())
        assertEquals(1, asked.count { "/603/" in it })
    }

    @Test fun scoresAreCombinedOnTheFilmsPage() {
        shelf["prefs.mdbKey"] = "k"
        start(); waitFor("Continue watching"); tap("Films"); waitFor("All"); tap("All"); waitFor("Filters".takeIf { device == "phone" } ?: "Sort:")
        if (device == "phone") { tap("Filters"); waitFor("Combine scores"); snap("filters"); tap("Combine scores") } else { tap("Score"); waitFor("Combine scores"); tap("Combine scores") }
        waitFor("Show titles"); snap("rules")
        assertTrue("a range to start from", rule.onAllNodes(words("RT critics 70% and up.")).fetchSemanticsNodes().isNotEmpty())
        rule.onAllNodes(hasContentDescription("RT critics") and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); waitFor("Whose score?"); snap("source"); rule.onAllNodes(hasText("Metacritic") and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle()
        tap("Or…"); rule.waitForIdle(); tap("And…"); rule.waitForIdle(); snap("three")
        tap("Show titles"); waitFor("3 score rules"); snap("grid")
        assertTrue(asked.any { it.contains("/tmdb/movie/?") })
    }

    @Test fun theKeyIsTriedBeforeItIsKept() {
        start(); waitFor("Continue watching")
        rule.place("You", "Switch profile")
        fun find(t: String) { if (rule.onAllNodes(hasText(t) and hasClickAction()).fetchSemanticsNodes().isEmpty()) rule.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(words(t)); rule.waitForIdle() }
        find("Settings"); tap("Settings"); waitFor("Search settings")
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("More scores") and hasClickAction()); rule.waitForIdle(); tap("More scores"); waitFor("MDBList key"); snap("settings")
        tap("MDBList key"); waitFor("open Preferences"); snap("key")
        code = 401
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("abc"); tap("Save"); waitFor("does not know this key")
        assertEquals("", Prefs.mdbKey)
        code = 200; tap("Save"); rule.waitUntil(5_000) { rule.waitForIdle(); Prefs.mdbKey == "abc" }
        assertEquals("abc", shelf["prefs.mdbKey"])
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneMoreScoresTest : MoreScoresBase("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletMoreScoresTest : MoreScoresBase("tablet")
