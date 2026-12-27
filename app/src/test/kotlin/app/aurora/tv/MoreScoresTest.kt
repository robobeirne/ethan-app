package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import app.aurora.silo.Catalog
import app.aurora.silo.DemoCatalog
import app.aurora.silo.MdbList
import app.aurora.silo.SiloRequest
import app.aurora.silo.SiloResponse
import app.aurora.silo.SiloTransport
import app.aurora.tv.ui.nav.Route
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.runtime.CompositionLocalProvider
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Navigator
import app.aurora.tv.ui.screens.ScoreKeyPage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** MDBList's scores on a title page, and the page in Settings where the key goes in. */
@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
class MoreScoresTest : ScreensBase() {
    private class Numbered(private val inner: Catalog) : Catalog by inner {
        override suspend fun item(id: String) = inner.item(id).copy(tmdbId = "603")
    }
    private val asked = mutableListOf<String>()
    private var code = 200
    private val all = """{"ids":{"tmdb":603},"ratings":[{"source":"imdb","value":8.7,"score":87},{"source":"metacritic","value":73,"score":73},{"source":"metacriticuser","value":8.9,"score":89},
        {"source":"trakt","value":87,"score":87},{"source":"tomatoes","value":83,"score":83},{"source":"popcorn","value":85,"score":85},{"source":"tmdb","value":82,"score":82},
        {"source":"letterboxd","value":4.2,"score":84},{"source":"rogerebert","value":3.5,"score":88},{"source":"myanimelist","value":8.65,"score":87},{"source":"anilist","value":86,"score":86}]}"""
    private lateinit var was: MdbList

    @Before fun link() {
        was = graph.mdblist
        graph.standIn = Numbered(DemoCatalog(0))
        graph.mdblist = MdbList(object : SiloTransport {
            override suspend fun send(request: SiloRequest): SiloResponse {
                asked += request.url
                return object : SiloResponse {
                    override val code = this@MoreScoresTest.code
                    override fun header(name: String): String? = null
                    override fun string() = if ("/user" in request.url) """{"username":"someone","api_requests":1000,"api_requests_count":1}""" else all
                    override fun read(buffer: ByteArray) = -1
                    override fun close() {}
                }
            }
        })
    }
    @After fun unlink() { graph.standIn = null; graph.mdblist = was; graph.settings.mdbKey = ""; graph.settings.scoreSources = "all"; graph.settings.fullFacts = false }

    private fun there(t: String) = rule.onAllNodes(hasText(t, substring = true) or hasContentDescription(t, substring = true)).fetchSemanticsNodes().isNotEmpty()
    private fun shot(name: String) = rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/scores-$name.png")

    @Test fun aFilmShowsAllElevenAndPlayStaysOnThePage() {
        graph.settings.mdbKey = "k"
        show(Route.Details("m1")); settle(1500); shot("film")
        for (w in listOf("8.7", "83%", "85%", "73", "8.9", "4.2", "3.5", "87%", "8.2", "8.65", "86%")) assertTrue(w, there(w))
        assertEquals(1, asked.count { "/tmdb/movie/603/" in it })
        assertTrue("OK still plays: ${focusedLabel()}", focusedLabel().contains("Play") || focusedLabel().contains("Resume"))
        rule.onAllNodes(androidx.compose.ui.test.isFocused()).onFirst().assertIsDisplayed()
    }

    @Test fun aSeriesKeepsItsEpisodesInView() {
        graph.settings.mdbKey = "k"; graph.settings.fullFacts = true
        show(Route.Details("s0")); settle(1500); shot("series")
        assertTrue(there("8.7")); assertEquals(1, asked.count { "/tmdb/show/603/" in it })
        rule.onAllNodes(androidx.compose.ui.test.isFocused()).onFirst().assertIsDisplayed()
    }

    @Test fun withoutAKeyNothingIsAsked() { show(Route.Details("m1")); settle(800); assertTrue(asked.isEmpty()); assertFalse(there("Letterboxd 4.2")) }

    @Test fun onlyTheChosenOnesShow() {
        graph.settings.mdbKey = "k"; graph.settings.scoreSources = "letterboxd,trakt"
        show(Route.Details("m1")); settle(1500)
        assertTrue(there("4.2")); assertTrue(there("87%")); assertFalse(there("8.65")); assertFalse(there("8.7"))
    }

    @Test fun theKeyIsTypedTriedAndKept() {
        var closed = 0
        rule.setContent { CompositionLocalProvider(LocalGraph provides graph, LocalNav provides Navigator(Route.Main())) {
            // As the app itself begins: a remote, no finger.
            val mode = androidx.compose.ui.platform.LocalInputModeManager.current
            androidx.compose.runtime.LaunchedEffect(Unit) { mode.requestInputMode(androidx.compose.ui.input.InputMode.Keyboard) }
            ScoreKeyPage { closed++ }
        } }; settle(1000); shot("key")
        assertEquals("Type it here", focusedLabel())
        ok(800)
        assertTrue("the keyboard has the focus: ${focusedLabel()}", focusedLabel().equals("a", true)); shot("typing")
        code = 401
        ok(300); save()
        assertTrue("a refused key says so", there("does not know this key")); assertEquals("", graph.settings.mdbKey)
        code = 200; save()
        assertEquals("a", graph.settings.mdbKey); assertEquals(1, closed)
    }

    @Test fun theSettingsPageOpensTheKeyAndSwitchesASourceOff() {
        show(Route.SettingsPage("mdblist")); settle(1000); shot("settings")
        assertTrue(there("Not set"))
        keys(listOf(Key.DirectionDown, Key.DirectionCenter), after = 800)
        assertEquals("rt_critic", graph.settings.scoreSources.substringBefore(','))
        keys(listOf(Key.DirectionUp, Key.DirectionCenter), after = 1200)
        assertTrue(there("Type it here"))
    }
    private fun ok(after: Long) { rule.onAllNodes(isRoot()).onLast().performKeyInput { pressKey(Key.DirectionCenter) }; settle(after) }
    private fun save() {
        rule.onAllNodes(hasContentDescription("Save") or hasText("Save")).onFirst().fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!.invoke(); settle(800)
    }
}
