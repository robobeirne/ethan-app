package app.ethan.tv

import app.ethan.silo.CatalogQuery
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
    /** A server with [films] films and [shows] series; [repeatForever] sends the first page again and again. */
    private class Fake(val films: Int, val shows: Int = 0, val repeatForever: Boolean = false) : Catalog by DemoCatalog() {
        val asks = mutableListOf<CatalogQuery>()
        override suspend fun libraries() = listOf(Library("1", "Films", "movie"), Library("2", "Shows", "tv"), Library("3", "Music", "music"))
        override suspend fun query(q: CatalogQuery): ItemPage {
            synchronized(asks) { asks += q }
            val total = if (q.type == "series") shows else films
            val start = if (repeatForever) 0 else q.cursor?.toInt() ?: 0
            val end = minOf(total, start + q.limit)
            val items = (start until end).map { if (q.type == "series") Item(id = "s$it", type = "series", title = "Show $it") else Item(id = "m$it", type = "movie", title = "Film $it") }
            return ItemPage(items, PageInfo(hasMore = repeatForever || end < total, nextCursor = end.toString()))
        }
        override suspend fun history(limit: Int) = emptyList<Item>()
        override suspend fun myRatings() = emptyMap<String, Int>()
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
