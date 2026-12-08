package app.ethan.tv

import app.ethan.silo.BrowseQuery
import app.ethan.silo.Catalog
import app.ethan.silo.DemoCatalog
import app.ethan.silo.Item
import app.ethan.silo.ItemPage
import app.ethan.silo.Library
import app.ethan.silo.PageInfo
import app.ethan.silo.SiloJson
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoveryLoadTest {
    private class Fake(val total: Int, val repeatForever: Boolean = false) : Catalog by DemoCatalog() {
        val asks = mutableListOf<BrowseQuery>()
        override suspend fun libraries() = listOf(Library("1", "Films", "movie"), Library("2", "Music", "music"))
        override suspend fun browse(query: BrowseQuery): ItemPage {
            synchronized(asks) { asks += query }
            val start = if (repeatForever) 0 else query.cursor?.toInt() ?: 0
            val end = minOf(total, start + query.limit)
            val items = (start until end).map { Item(id = "m$it", type = "movie", title = "Film $it") }
            return ItemPage(items, PageInfo(hasMore = repeatForever || end < total, nextCursor = end.toString()))
        }
        override suspend fun history(limit: Int) = emptyList<Item>()
        override suspend fun myRatings() = emptyMap<String, Int>()
    }

    @Test fun pagesThroughAWholeLibraryAndReportsProgress() = runBlocking {
        val cat = Fake(1050)
        var last = 0
        val snap = Discovery.fetch(cat) { last = it }
        assertEquals(1050, snap.library.size)
        assertEquals(1050, last)
        val pages = cat.asks.filter { it.libraryId == "1" }
        assertEquals(6, pages.size)
        assertTrue(pages.all { it.skipTotal && it.limit == 200 })
        assertTrue(cat.asks.none { it.libraryId == "2" })
    }

    @Test fun stopsWhenTheServerRepeatsAPage() = runBlocking {
        val cat = Fake(500, repeatForever = true)
        val snap = Discovery.fetch(cat)
        assertEquals(200, snap.library.size)
        assertEquals(2, cat.asks.count { it.libraryId == "1" })
    }

    /** Two film libraries that share titles, like Movies and Movies - 4K, each [total] long. */
    private class Overlap(val total: Int) : Catalog by DemoCatalog() {
        override suspend fun libraries() = listOf(Library("a", "Movies", "movie"), Library("b", "Movies - 4K", "movie"), Library("c", "Anime", "tv"))
        override suspend fun browse(query: BrowseQuery): ItemPage {
            val start = query.cursor?.toInt() ?: 0
            val end = minOf(total, start + query.limit)
            val ids = (start until end).map { if (query.libraryId == "c") "s$it" else "m$it" } // a and b hold the same films
            return ItemPage(ids.map { Item(id = it, type = if (it.startsWith("s")) "series" else "movie") }, PageInfo(hasMore = end < total, nextCursor = end.toString()))
        }
        override suspend fun history(limit: Int) = emptyList<Item>()
        override suspend fun myRatings() = emptyMap<String, Int>()
    }

    @Test fun aBigServerIsSampledEvenlyAndMarkedCapped() = runBlocking {
        val snap = Discovery.fetch(Overlap(5000), cap = 1000)
        assertEquals(1000, snap.library.size)
        assertTrue(snap.capped)
        // Round robin: the series library is not crowded out by the two film libraries.
        assertTrue(snap.library.count { it.type == "series" } >= 400)
        assertTrue(Discovery.from(snap).capped)
    }

    @Test fun sharedTitlesCountOnceAndASmallServerIsComplete() = runBlocking {
        val snap = Discovery.fetch(Overlap(300), cap = 1000)
        assertEquals(600, snap.library.size)
        assertTrue(!snap.capped)
    }

    @Test fun snapshotSurvivesTheDiskFormat() = runBlocking {
        val snap = Discovery.fetch(Fake(30))
        val back = SiloJson.decodeFromString(Discovery.Snapshot.serializer(), SiloJson.encodeToString(Discovery.Snapshot.serializer(), snap))
        assertEquals(snap, back)
        assertEquals(30, Discovery.from(back).titles("movies").size)
    }
}
