package app.aurora.tv

import app.aurora.silo.CatalogQuery
import app.aurora.silo.DemoCatalog
import app.aurora.silo.Item
import app.aurora.tv.ui.nav.BrowseFilter
import app.aurora.tv.ui.screens.ScoreCoverage
import app.aurora.tv.ui.screens.rowScoreFloors
import app.aurora.tv.ui.screens.rowScoreKey
import app.aurora.tv.ui.screens.rowScoreLabel
import app.aurora.tv.ui.screens.rules
import app.aurora.tv.ui.screens.scoreCaption
import app.aurora.tv.ui.screens.scoreChips
import app.aurora.tv.ui.screens.scoreCoverage
import app.aurora.tv.ui.screens.tmdbLabel
import app.aurora.tv.ui.screens.toQuery
import app.aurora.tv.ui.screens.withRowScore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Score filters without a screen: what is offered, what is sent to Silo and what comes back. */
class ScoresTest {
    private val full = ScoreCoverage(4000, mapOf("rating_imdb" to 3900, "rating_tmdb" to 4000, "rating_rt_critic" to 3800, "rating_rt_audience" to 3700))
    private val thin = ScoreCoverage(4100, mapOf("rating_imdb" to 312, "rating_tmdb" to 4080, "rating_rt_critic" to 0, "rating_rt_audience" to 0))
    private val rt = setOf("rating_imdb", "rating_tmdb", "rating_rt_critic", "rating_rt_audience")

    @Test fun coverageSaysWhenAFilterSpeaksForTheWholeLibrary() {
        assertTrue(full.full("rating_imdb"))
        assertNull("nothing to say when nearly every title has the score", full.note("rating_imdb", "movie"))
        assertFalse(thin.full("rating_imdb"))
        assertTrue(thin.full("rating_tmdb"))
        assertTrue(thin.none("rating_rt_critic"))
        assertEquals("IMDb scores: 312 of 4,100 films. The rest have no IMDb score and are left out. TMDB scores cover them all.", thin.note("rating_imdb", "movie"))
        assertEquals("Your server holds no Tomatometer scores for these series, so this filter finds nothing. TMDB scores cover them all.", thin.note("rating_rt_critic", "series"))
        val poor = ScoreCoverage(100, mapOf("rating_imdb" to 40, "rating_tmdb" to 50))
        assertEquals("no pointer to a score which is thin too", "IMDb scores: 40 of 100 films. The rest have no IMDb score and are left out.", poor.note("rating_imdb", "movie"))
        assertTrue(thin.note("rating_imdb", null)!!.contains("4,100 titles"))
    }

    @Test fun chipsFollowWhatTheServerHolds() {
        val none = BrowseFilter(type = "movie")
        assertEquals("a full server offers IMDb and Rotten Tomatoes", listOf("rating_imdb", "rating_rt_critic", "rating_rt_audience"), scoreChips(none, full, rt))
        assertEquals("thin IMDb brings TMDB in beside it", listOf("rating_imdb", "rating_tmdb"), scoreChips(none, thin, setOf("rating_imdb", "rating_tmdb")))
        val bare = ScoreCoverage(900, mapOf("rating_imdb" to 0, "rating_tmdb" to 900))
        assertEquals("no IMDb at all leaves TMDB alone", listOf("rating_tmdb"), scoreChips(none, bare, setOf("rating_tmdb")))
        assertEquals("a filter already set keeps its chip, so it can be taken off", listOf("rating_imdb", "rating_tmdb"), scoreChips(none.copy(minImdb = 7.0), bare, emptySet()))
        assertEquals("before the count is in, IMDb shows as it always did", listOf("rating_imdb"), scoreChips(none, null, null))
    }

    @Test fun aTmdbRangeTravelsAndBecomesARule() {
        val f = BrowseFilter(type = "movie", tmdb = "7.0-8.0", critics = "75-", minImdb = 6.5)
        assertEquals(f, BrowseFilter.decode(f.encode()))
        assertEquals("a filter saved before 0.27 still reads", BrowseFilter(type = "movie", minImdb = 7.0), BrowseFilter.decode(BrowseFilter(type = "movie", minImdb = 7.0).encode().removeSuffix("\u001f")))
        val rules = f.rules().associateBy { it.field }
        assertEquals("between", rules.getValue("rating_tmdb").op)
        assertEquals("gte", rules.getValue("rating_rt_critic").op)
        assertEquals("gte", rules.getValue("rating_imdb").op)
        assertEquals(3, f.activeCount)
        assertEquals("rating_imdb", f.scoreField)
        assertEquals("rating_tmdb", f.copy(minImdb = null).scoreField)
        assertNull(f.withoutScores().scoreField)
        assertEquals("TMDB 7 to 8", tmdbLabel("7.0-8.0"))
        assertEquals("TMDB 7 and up", tmdbLabel("7.0-"))
        assertEquals("TMDB under 6", tmdbLabel("-6.0"))
        assertEquals("Any TMDB score", tmdbLabel(null))
    }

    @Test fun everyResultOfAScoreFilterMeetsIt() = runBlocking {
        val demo = DemoCatalog(0)
        suspend fun run(f: BrowseFilter): List<Item> = demo.query(f.toQuery().copy(limit = 500)).items
        val eight = run(BrowseFilter(type = "movie", minImdb = 8.0))
        assertTrue(eight.isNotEmpty())
        assertTrue(eight.all { (it.ratingImdb ?: 0.0) >= 8.0 })
        val band = run(BrowseFilter(type = "movie", minImdb = 7.0, maxImdb = 8.0))
        assertTrue(band.isNotEmpty() && band.all { it.ratingImdb!! in 7.0..8.0 })
        val low = run(BrowseFilter(type = "movie", maxImdb = 6.0))
        assertTrue(low.all { it.ratingImdb!! < 6.0 })
        val tmdb = run(BrowseFilter(type = "series", tmdb = "7.0-"))
        assertTrue(tmdb.isNotEmpty() && tmdb.all { it.ratingTmdb!! >= 7.0 })
        val fresh = run(BrowseFilter(type = "movie", critics = "90-"))
        assertTrue(fresh.isNotEmpty() && fresh.all { it.ratingRtCritic!! >= 90 })
        val both = run(BrowseFilter(type = "movie", minImdb = 7.5, critics = "75-"))
        assertTrue("two score filters both hold", both.all { it.ratingImdb!! >= 7.5 && it.ratingRtCritic!! >= 75 })
        val all = demo.query(CatalogQuery(type = "movie", limit = 500)).items
        assertEquals("the three IMDb bands split the scored films with none lost or doubled",
            all.count { it.ratingImdb != null }, run(BrowseFilter(type = "movie", minImdb = 8.0)).size + run(BrowseFilter(type = "movie", minImdb = 6.0, maxImdb = 7.99)).size + run(BrowseFilter(type = "movie", maxImdb = 6.0)).size)
    }

    @Test fun coverageIsCountedFromTheServer() = runBlocking {
        val demo = DemoCatalog(0)
        val whole = scoreCoverage(demo, "movie")!!
        assertTrue(whole.total > 0)
        assertTrue("the demo's films all carry an IMDb score", whole.full("rating_imdb"))
        demo.demoSparseScores = true
        val sparse = scoreCoverage(demo, "movie")!!
        assertEquals(whole.total, sparse.total)
        assertFalse(sparse.full("rating_imdb"))
        assertFalse(sparse.none("rating_imdb"))
        assertTrue(sparse.none("rating_rt_critic"))
        assertTrue(sparse.full("rating_tmdb"))
        assertEquals("a filter on a thin score returns only titles which have it", sparse.of("rating_imdb"), demo.query(BrowseFilter(type = "movie", minImdb = 0.0).toQuery().copy(limit = 500)).items.size)
        assertNotNull(sparse.note("rating_imdb", "movie"))
    }

    @Test fun aRowTakesOneScoreFloor() {
        val f = BrowseFilter(type = "movie", sort = "added_at")
        assertEquals(listOf("", "imdb:6.0", "imdb:7.0", "imdb:8.0", "rt:60", "rt:75", "rt:90"), rowScoreFloors(f, full, rt).map { it.first })
        assertEquals(listOf("", "imdb:6.0", "imdb:7.0", "imdb:8.0", "tmdb:6.0", "tmdb:7.0", "tmdb:8.0"), rowScoreFloors(f, thin, setOf("rating_imdb", "rating_tmdb")).map { it.first })
        val tomato = withRowScore(f.copy(minImdb = 7.0), "rt:75")
        assertEquals("75-", tomato.critics)
        assertNull("one floor at a time", tomato.minImdb)
        assertEquals("rt:75", rowScoreKey(tomato))
        assertEquals("Tomatometer 75% and up", rowScoreLabel(tomato))
        val tmdb = withRowScore(tomato, "tmdb:7.0")
        assertEquals("7.0-", tmdb.tmdb)
        assertNull(tmdb.critics)
        assertEquals("tmdb:7.0", rowScoreKey(tmdb))
        assertEquals(f, withRowScore(tmdb, ""))
        assertEquals("imdb:7.0", rowScoreKey(withRowScore(f, "imdb:7.0")))
        assertEquals("Recently added films with a Tomatometer of 75% and up", OwnRows.autoName(tomato))
        assertEquals("Recently added films with TMDB 7 and up", OwnRows.autoName(tmdb))
        assertEquals("Top rated films", OwnRows.autoName(f.copy(sort = "rating_tmdb")))
        assertTrue("a floor saved while the server held the score stays on offer", rowScoreFloors(tomato, thin, emptySet()).any { it.first == "rt:75" })
    }

    @Test fun theCaptionNamesTheScoreAsked() {
        val film = Item(id = "m", type = "movie", title = "Heat", ratingImdb = 8.3, ratingTmdb = 7.912, ratingRtCritic = 87, ratingRtAudience = 94)
        assertEquals("IMDb 8.3", scoreCaption(film, "rating_imdb"))
        assertEquals("TMDB 7.9", scoreCaption(film, "rating_tmdb"))
        assertEquals("Tomatometer 87%", scoreCaption(film, "rating_rt_critic"))
        assertEquals("Audience 94%", scoreCaption(film, "rating_rt_audience"))
        assertNull(scoreCaption(film, null))
        assertNull(scoreCaption(film.copy(ratingImdb = null), "rating_imdb"))
    }
}
