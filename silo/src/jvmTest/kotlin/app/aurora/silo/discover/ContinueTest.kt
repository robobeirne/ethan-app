package app.aurora.silo.discover

import app.aurora.silo.BrowseQuery
import app.aurora.silo.Catalog
import app.aurora.silo.CatalogQuery
import app.aurora.silo.DemoCatalog
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.silo.ItemPage
import app.aurora.silo.PageInfo
import app.aurora.silo.SiloException
import app.aurora.silo.SiloJson
import app.aurora.silo.SortMetrics
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContinueTest {
    private fun film(id: String, share: Double = 0.5, at: String? = null) = Item(id = id, type = "movie", title = id, durationSeconds = 6000.0, positionSeconds = 6000 * share, progressUpdatedAt = at)
    private fun ep(id: String, series: String, at: String? = null) = Item(id = id, type = "episode", title = id, seriesId = series, progressUpdatedAt = at)
    private fun series(id: String, viewed: String? = null) = Item(id = id, type = "series", title = id, sortMetrics = viewed?.let { SortMetrics(it) })

    /** Answers as Silo does: the catalog question carries no date, the Home row does and pages on past Home. */
    private class Server(val films: List<Item> = emptyList(), val shows: List<Item> = emptyList(), val home: List<HomeSection> = emptyList(), val whole: Map<String, List<Item>> = emptyMap(), val homeFails: Boolean = false) : Catalog by DemoCatalog(latencyMs = 0) {
        val asked = mutableListOf<CatalogQuery>()
        override suspend fun home() = if (homeFails) throw SiloException(500, "no") else home
        override suspend fun browse(query: BrowseQuery): ItemPage {
            assertEquals("section", query.source)
            return ItemPage(whole[query.sectionId] ?: throw SiloException(404, "no such row"), PageInfo(false))
        }
        override suspend fun query(q: CatalogQuery): ItemPage { asked += q; return ItemPage(if (q.type == "movie") films else shows, PageInfo(false)) }
        override suspend fun item(id: String): Item = Item(id = id, type = "series", title = id)
    }

    @Test fun filmsGoByWhenYouWatchedThemNotByHowFar() = runTest {
        // Silo's "progress" order: the film left at 95% weeks ago stands first.
        val s = Server(
            films = listOf(film("old95", 0.95), film("mid60", 0.6), film("last5", 0.05)),
            home = listOf(HomeSection("cw", "Continue Watching", "continue_watching", items = listOf(film("last5", at = "2026-12-23T21:00:00Z")))),
            whole = mapOf("cw" to listOf(film("last5", at = "2026-12-23T21:00:00Z"), film("mid60", at = "2026-12-10T21:00:00Z"), film("old95", at = "2026-11-01T21:00:00Z"))),
        )
        assertEquals(listOf("last5", "mid60", "old95"), Continue.titles(s, MOVIES).map { it.id })
    }

    @Test fun aServerThatDoesNotPageTheRowStillDatesWhatHomeShows() = runTest {
        val s = Server(
            films = listOf(film("a", 0.9), film("b", 0.5), film("c", 0.1)),
            home = listOf(HomeSection("cw", "Continue Watching", "continue_watching", items = listOf(film("c", at = "2026-12-23T21:00:00Z"), film("b", at = "2026-12-20T21:00:00Z")))),
        )
        // No date for the last one: it keeps its place after the dated ones.
        assertEquals(listOf("c", "b", "a"), Continue.titles(s, MOVIES).map { it.id })
    }

    @Test fun noHomeAnswerLeavesTheServersOrder() = runTest {
        assertEquals(listOf("a", "b"), Continue.titles(Server(films = listOf(film("a"), film("b")), homeFails = true), MOVIES).map { it.id })
    }

    @Test fun aSeriesCountsByItsLatestEpisodeFinishedOrNot() = runTest {
        val row = listOf(ep("e9", "half", "2026-12-23T21:00:00Z"), ep("e2", "pilot", "2026-12-22T21:00:00Z"), film("f", at = "2026-12-21T21:00:00Z"))
        val s = Server(
            // By finished episodes alone, "done" stood before "half".
            shows = listOf(series("done", "2026-12-20T20:00:00Z"), series("half", "2026-10-01T20:00:00.123Z"), series("long", "2025-01-01T00:00:00Z")),
            home = listOf(HomeSection("cw", "Continue Watching", "continue_watching", items = row)), whole = mapOf("cw" to row),
        )
        // "pilot" has no finished episode yet, so the catalog leaves it out. It was watched, so it shows.
        assertEquals(listOf("half", "pilot", "done", "long"), Continue.titles(s, "series").map { it.id })
    }

    /** The tab's cards carry on where the Home row does: a series stands as the episode to go on with. */
    @Test fun aSeriesStandsAsItsEpisode() = runTest {
        val row = listOf(ep("e9", "half", "2026-12-23T21:00:00Z"), ep("e2", "pilot", "2026-12-22T21:00:00Z"))
        val s = Server(shows = listOf(series("half", "2026-10-01T20:00:00Z"), series("long", "2025-01-01T00:00:00Z")),
            home = listOf(HomeSection("cw", "Continue Watching", "continue_watching", items = row)), whole = mapOf("cw" to row))
        assertEquals(listOf("e9", "e2", "long"), Continue.cards(s, "series").map { it.id })
    }

    @Test fun nextEpisodesKeepTheirPlaceInTheServersRow() {
        // Combined mode: a next episode carries no date. Sorting by date alone sent it to the end.
        val row = listOf(ep("next", "s1"), ep("e1", "s2", "2026-12-20T21:00:00Z"), ep("next2", "s3"), ep("e4", "s4", "2026-12-01T21:00:00Z"))
        assertEquals(listOf("next", "e1", "next2", "e4"), Continue.recentFirst(row).map { it.id })
    }

    @Test fun datesInTheFormsAServerWrites() {
        assertEquals(Continue.seconds("2026-12-01T00:00:00Z"), Continue.seconds("2026-12-01"))
        assertEquals(Continue.seconds("2026-12-01T20:00:00Z"), Continue.seconds("2026-12-01 21:00:00+01:00"))
        assertNull(Continue.seconds("")); assertNull(Continue.seconds("yesterday")); assertNull(Continue.seconds(null))
    }

    @Test fun theSortDateIsReadFromTheAnswer() {
        val i = SiloJson.decodeFromString(Item.serializer(), """{"content_id":"s1","type":"series","title":"S","sort_metrics":{"viewed_at":"2026-12-20T20:00:00Z"}}""")
        assertEquals("2026-12-20T20:00:00Z", i.sortMetrics?.viewedAt)
    }
}
