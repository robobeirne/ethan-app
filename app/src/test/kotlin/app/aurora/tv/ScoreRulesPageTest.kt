package app.aurora.tv

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollToNode
import app.aurora.silo.Catalog
import app.aurora.silo.CatalogQuery
import app.aurora.silo.DemoCatalog
import app.aurora.silo.MdbList
import app.aurora.silo.ScoreRules
import app.aurora.silo.SiloRequest
import app.aurora.silo.SiloResponse
import app.aurora.silo.SiloTransport
import app.aurora.tv.ui.nav.BrowseFilter
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.screens.scoreRules
import app.aurora.tv.ui.screens.withRules
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Score rules on the filter page: ranges, "and", "or", the order by an outside score, and what the page says without a key. */
class ScoreRulesPageTest : ScreensBase() {
    /** The demo's titles with a TMDB number each: the place of the title in its list. */
    private class Numbered(private val inner: Catalog) : Catalog by inner {
        private val numbers = LinkedHashMap<String, String>()
        override suspend fun query(q: CatalogQuery) = inner.query(q).let { p -> p.copy(items = p.items.map { i -> i.copy(tmdbId = numbers.getOrPut(i.id) { "${numbers.size + 1}" }) }) }
    }
    private val asked = mutableListOf<String>()
    private var code = 200
    private lateinit var was: MdbList

    @Before fun link() {
        was = graph.mdblist
        graph.standIn = Numbered(DemoCatalog(0))
        // Title n scores 40 + n on Metacritic and a tenth more than the title before it on Letterboxd.
        graph.mdblist = MdbList(object : SiloTransport {
            override suspend fun send(request: SiloRequest): SiloResponse {
                asked += request.url
                val ids = request.body?.decodeToString()?.substringAfter('[')?.substringBefore(']')?.split(',').orEmpty().map { it.toInt() }
                return object : SiloResponse {
                    override val code = this@ScoreRulesPageTest.code
                    override fun header(name: String): String? = null
                    override fun string() = ids.joinToString(",", "[", "]") { """{"ids":{"tmdb":$it},"ratings":[{"source":"metacritic","value":${(40 + it).coerceAtMost(99)}},{"source":"letterboxd","value":${(10 + it % 40) / 10.0}}]}""" }
                    override fun read(buffer: ByteArray) = -1
                    override fun close() {}
                }
            }
        })
    }
    @After fun unlink() { graph.standIn = null; graph.mdblist = was; graph.settings.mdbKey = "" }

    private fun named(t: String) = hasText(t, substring = true) or hasContentDescription(t, substring = true)
    private fun there(t: String) = rule.onAllNodes(named(t)).fetchSemanticsNodes().isNotEmpty()
    private fun press(t: String) {
        // A long list draws only what is in view.
        if (rule.onAllNodes(named(t) and hasClickAction()).fetchSemanticsNodes().isEmpty()) { rule.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(named(t)); settle(300) }
        val n = rule.onAllNodes((hasText(t) or hasContentDescription(t) or named(t)) and hasClickAction()).fetchSemanticsNodes()
        assertTrue("$t is on the page", n.isNotEmpty())
        val exact = n.firstOrNull { it.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull() == t || it.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text == t } ?: n.first()
        rule.runOnUiThread { exact.config[SemanticsActions.OnClick].action!!.invoke() }; settle(900)
    }
    private fun shot(name: String) = rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/scorerules-$name.png")
    private fun lines(prefix: String) = rule.onAllNodes(hasText(prefix, substring = true)).fetchSemanticsNodes().mapNotNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.firstOrNull { it.text.startsWith(prefix) }?.text?.removePrefix(prefix)?.trim() }

    @Test fun aRangeOnTomatoesAndThenAnOrWithoutAKey() {
        show(Route.Browse(BrowseFilter(type = "movie"))); settle(1500)
        press("Combine scores"); shot("empty")
        assertTrue("the first press chooses a score: ${focusedLabel()}", focusedLabel().contains("Choose a score"))
        assertFalse("only the scores the server holds", there("Letterboxd,"))
        press("Choose a score"); shot("source"); press("Rotten Tomatoes critics"); shot("from")
        assertEquals("a new range opens at the usual start", "70%", focusedLabel().substringBefore(",")); press("70%"); press("85%"); settle(600)
        assertTrue(there("RT critics 70% to 85%.")); shot("one")
        press("Or…"); press("IMDb"); press("8.5"); press("The top")
        press("And…"); press("Rotten Tomatoes audience"); press("60%"); press("The top"); shot("three")
        assertTrue(there("RT critics 70% to 85% or IMDb 8.5 and up, and RT audience 60% and up."))
        press("Show titles"); settle(1500); shot("grid")
        assertTrue(there("3 score rules")); assertFalse("some titles miss the range", there("17 titles")); assertTrue(asked.isEmpty())
        press("Clear"); settle(900); assertTrue(there("Combine scores"))
    }

    @Test fun aScoreTheServerDoesNotKeepIsJudgedWithTheKey() {
        graph.settings.mdbKey = "k"
        show(Route.Browse(BrowseFilter(type = "movie", scores = "metacritic:50.0-60.0"))); settle(2000); shot("metacritic")
        val shown = lines("Metacritic").mapNotNull { it.toIntOrNull() }
        assertTrue("$shown", shown.isNotEmpty() && shown.all { it in 50..60 })
        assertEquals(1, asked.size)
    }

    @Test fun anOrderByAnOutsideScore() {
        graph.settings.mdbKey = "k"
        show(Route.Browse(BrowseFilter(type = "movie", sort = "score_letterboxd"))); settle(2000); shot("sorted")
        assertTrue(there("Sort: Letterboxd")); assertTrue(there("Highest first"))
        val shown = lines("Letterboxd").mapNotNull { it.toDoubleOrNull() }
        assertTrue("$shown", shown.size > 3); assertEquals(shown.sortedDescending(), shown)
    }

    @Test fun withoutAKeyThePageSaysWhatIsMissing() {
        show(Route.Browse(BrowseFilter(type = "movie", scores = "letterboxd:70.0-"))); settle(1500); shot("nokey")
        assertTrue(there("These scores need your MDBList key")); assertTrue(there("Set the key")); assertFalse("no count of titles nobody chose", there("17 titles")); assertTrue(asked.isEmpty())
    }

    @Test fun aSpentDayIsSaid() {
        graph.settings.mdbKey = "k"; code = 429
        show(Route.Browse(BrowseFilter(type = "movie", scores = "metacritic:50.0-|imdb:60.0-"))); settle(2000); shot("spent")
        assertTrue(there("takes no more requests for now"))
    }

    @Test fun quickRangesBecomeRulesAndAreSaved() {
        val f = BrowseFilter(type = "movie", minImdb = 7.0, critics = "75-", tmdb = "-6.0")
        assertEquals("IMDb 7.0 and up and TMDB up to 6.0 and RT critics 75% and up", f.scoreRules().words)
        val g = f.withRules(ScoreRules.of("metacritic:75.0-|imdb:80.0-"))
        assertNull(g.minImdb); assertNull(g.critics); assertEquals(1, g.activeCount); assertEquals(g, BrowseFilter.decode(g.encode()))
        assertEquals("Newest films with Metacritic 75 and up or IMDb 8.0 and up", OwnRows.autoName(g.copy(sort = "release_date")))
    }
}
