package app.aurora.tv

import app.aurora.silo.CatalogQuery
import app.aurora.silo.Catalog
import app.aurora.silo.DemoCatalog
import app.aurora.silo.Item
import app.aurora.silo.ItemPage
import app.aurora.silo.Library
import app.aurora.silo.PageInfo
import app.aurora.silo.SiloJson
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoveryLoadTest {
    /** A server with [films] films and [shows] series; [repeatForever] sends the first page again and again. */
    private class Fake(val films: Int, val shows: Int = 0, val repeatForever: Boolean = false, val watched: List<Item> = emptyList(), val dropEvery: Int = 0, var staleAfter: Int = -1) : Catalog by DemoCatalog() {
        val asks = mutableListOf<CatalogQuery>()
        override suspend fun libraries() = listOf(Library("1", "Films", "movie"), Library("2", "Shows", "tv"), Library("3", "Music", "music"))
        override suspend fun query(q: CatalogQuery): ItemPage {
            synchronized(asks) { asks += q }
            val total = if (q.type == "series") shows else films
            // As on Silo, a cursor belongs to the page size it was made under: under another it is refused.
            if (q.cursor != null && (q.cursor!!.substringAfter('/') != "${q.limit}" || staleAfter == 0))
                throw app.aurora.silo.SiloException(400, "The cursor is malformed, tampered with, or belongs to a different query.", "https://silo.example/problems/invalid_cursor")
            if (staleAfter > 0) staleAfter--
            val start = if (repeatForever) 0 else q.cursor?.substringBefore('/')?.toInt() ?: 0
            val end = minOf(total, start + q.limit)
            val genre = q.rules.firstOrNull { it.field == "genre" }?.value?.toString()?.trim('"')
            val items = (start until end).map {
                when {
                    genre != null -> Item(id = "g-$genre-$it", type = q.type ?: "movie", genres = listOf(genre))
                    q.type == "series" -> Item(id = "s$it", type = "series", title = "Show $it")
                    else -> Item(id = "m$it", type = "movie", title = "Film $it")
                }
            }
            // Kids mode drops titles from a page after the server answers: [dropEvery] stands in for it.
            val shown = if (dropEvery > 0) items.filterIndexed { i, _ -> (start + i) % dropEvery != 0 } else items
            return ItemPage(shown, PageInfo(hasMore = repeatForever || end < total, nextCursor = "$end/${q.limit}"))
        }
        override suspend fun history(limit: Int) = watched
        override suspend fun myRatings() = emptyMap<String, Int>()
    }

    @Test fun addsTheBestOfTheFavouriteGenresFromAcrossTheServer() = runBlocking {
        val seen = List(5) { Item(id = "w$it", type = "movie", genres = listOf("Horror")) } + Item(id = "w9", type = "movie", genres = listOf("Comedy"))
        val cat = Fake(films = 59_000, watched = seen)
        val snap = Discovery.fetch(cat)
        val asked = cat.asks.filter { q -> q.rules.any { it.field == "genre" } }
        assertEquals(setOf("Horror", "Comedy"), asked.map { it.rules.single().value.toString().trim('"') }.toSet())
        assertTrue(asked.all { it.sort == "rating_imdb" && it.desc && it.skipTotal && it.type == "movie" })
        assertEquals(200, snap.library.count { "Horror" in it.genres })
        assertEquals(Discovery.PER_KIND + 400, snap.library.size)
    }

    @Test fun favouriteGenresWeighRatingsAndCountEpisodesForTheirSeries() {
        val show = Item(id = "s1", type = "series", genres = listOf("Drama"))
        val film = Item(id = "f1", type = "movie", genres = listOf("Comedy"))
        val bad = Item(id = "f2", type = "movie", genres = listOf("Horror"))
        val known = mapOf("s1" to show, "f1" to film, "f2" to bad)
        val history = listOf(Item(id = "e1", type = "episode", seriesId = "s1"), film, bad)
        assertEquals(listOf("Drama"), Discovery.favouriteGenres(history, emptyMap(), known, "series"))
        assertEquals(listOf("Comedy"), Discovery.favouriteGenres(history, mapOf("f2" to 2), known, "movie"))
    }

    @Test fun keepsTheNewestOfEachKindInPagesOf200() = runBlocking {
        val cat = Fake(films = 59_000, shows = 5_000)
        var last = 0
        val snap = Discovery.fetch(cat) { last = it }
        assertEquals(Discovery.PER_KIND, snap.library.count { it.type == "movie" })
        assertEquals(Discovery.PER_KIND, snap.library.count { it.isSeries })
        assertEquals(snap.library.size, last)
        assertTrue(snap.capped)
        // Two pages per kind, newest first, no exact count: the server's size never matters.
        assertEquals(4, cat.asks.size)
        assertTrue(cat.asks.all { it.skipTotal && it.limit == 200 && it.sort == "added_at" && it.desc })
    }

    /**
     * Seen on a Fire TV in Kids mode, on the Series tab: "Silo refused this request (400). The cursor
     * is malformed, tampered with, or belongs to a different query." Kids mode drops titles from each
     * page, the last page then asked for fewer, and Silo refuses a cursor under another page size.
     */
    @Test fun aLibraryThatLosesTitlesFromEachPageStillLoads() = runBlocking {
        val cat = Fake(films = 59_000, shows = 5_000, dropEvery = 3)
        val snap = Discovery.fetch(cat)
        assertTrue("every page asked for 200: " + cat.asks.map { it.limit }.distinct(), cat.asks.all { it.limit == 200 })
        assertTrue(snap.library.count { it.type == "movie" } >= Discovery.PER_KIND)
        assertTrue(snap.library.count { it.isSeries } >= Discovery.PER_KIND)
        assertTrue(snap.capped)
    }

    @Test fun aCursorTheServerStopsTakingKeepsWhatWasRead() = runBlocking {
        // Two pages answer, then the server takes no cursor: what the viewer may see changed part-way.
        val cat = Fake(films = 59_000, dropEvery = 3, staleAfter = 2)
        val snap = Discovery.fetch(cat)
        assertTrue("the pages read are kept", snap.library.count { it.type == "movie" } >= 200)
        assertTrue("more remain", snap.capped)
    }

    @Test fun aSmallServerIsComplete() = runBlocking {
        val snap = Discovery.fetch(Fake(films = 150, shows = 30))
        assertEquals(180, snap.library.size)
        assertTrue(!snap.capped)
    }

    @Test fun stopsWhenTheServerRepeatsAPage() = runBlocking {
        val cat = Fake(films = 500, repeatForever = true)
        val snap = Discovery.fetch(cat)
        assertEquals(200, snap.library.count { it.type == "movie" })
        assertEquals(2, cat.asks.count { it.type == "movie" })
    }

    @Test fun snapshotSurvivesTheDiskFormat() = runBlocking {
        val snap = Discovery.fetch(Fake(30))
        val back = SiloJson.decodeFromString(Discovery.Snapshot.serializer(), SiloJson.encodeToString(Discovery.Snapshot.serializer(), snap))
        assertEquals(snap, back)
        assertEquals(30, Discovery.from(back).titles("movies").size)
    }
}
