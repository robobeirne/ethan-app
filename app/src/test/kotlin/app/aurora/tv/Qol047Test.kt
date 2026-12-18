package app.aurora.tv

import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.tv.ui.components.MERGED_ROW
import app.aurora.tv.ui.screens.CW_FILMS
import app.aurora.tv.ui.screens.brandRows
import app.aurora.tv.ui.screens.resumeLead
import app.aurora.tv.ui.screens.shouldPrompt
import app.aurora.tv.ui.screens.tidyHome
import app.aurora.tv.ui.screens.toQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL

/** Quality of life from the household's own use (0.47): Home, the library pages, updates, phone typing. */
class Qol047Test {
    private fun film(id: String, at: String? = null, added: String? = null) = Item(id = id, type = "movie", progressUpdatedAt = at, addedAt = added)
    private fun ep(id: String, series: String, at: String? = null) = Item(id = id, type = "episode", seriesId = series, progressUpdatedAt = at)

    private val home = listOf(
        HomeSection("cw", "Continue Watching", "continue_watching", items = listOf(film("f1", "2026-12-01"), ep("e1", "s1", "2026-12-03"), film("f2", "2026-12-04"))),
        HomeSection("nu", "Next Up", "next_up", items = listOf(ep("e2", "s1"), ep("e3", "s2"))),
        HomeSection("tr1", "Trending This Week", "trending_on_server", items = listOf(film("t1"))),
        HomeSection("tr2", "Trending Movies This Week", "trending_on_server", items = listOf(film("t2"))),
        HomeSection("ra", "Recently Added", "recently_added", items = listOf(film("a1", added = "2026-12-02"))),
        HomeSection("ratv", "Recently Added TV", "recently_added", items = listOf(film("a2", added = "2026-12-05")), libraryId = "tv"),
        HomeSection("ram", "Recently Added Movies", "recently_added", items = listOf(film("a3", added = "2026-12-01")), libraryId = "m"),
        HomeSection("rr", "Recently Released", "recently_released", items = listOf(film("r1"))),
    )

    @Test fun continueWatchingSplitsIntoFilmsAndSeries() {
        val out = tidyHome(home)
        assertEquals(listOf(CW_FILMS, MERGED_ROW), out.take(2).map { it.id })
        assertEquals("Continue Watching Films", out[0].title)
        assertEquals(listOf("f2", "f1"), out[0].items.map { it.id })
        assertEquals("Continue Watching Series", out[1].title)
        // One card per series: the episode in progress wins over the next one of the same series.
        assertEquals(listOf("e1", "e3"), out[1].items.map { it.id })
    }

    @Test fun oneTrendingRowAndOneRecentlyAddedRow() {
        val out = tidyHome(home)
        assertEquals(listOf("Trending This Week"), out.filter { it.title.contains("Trending") }.map { it.title })
        val added = out.filter { it.title.startsWith("Recently Added") }
        assertEquals(1, added.size)
        // The whole server's row stands for the libraries' copies.
        assertEquals("ra", added.single().id)
        assertTrue(out.any { it.id == "rr" })
    }

    @Test fun libraryCopiesMergeWhenTheServerHasNoRowOfItsOwn() {
        val out = tidyHome(home.filter { it.id != "ra" })
        val added = out.single { it.title == "Recently Added" }
        assertEquals(listOf("a2", "a3"), added.items.map { it.id })
        assertNull(added.libraryId)
    }

    @Test fun billboardFollowsWhatWasWatchedLast() {
        assertEquals("f2", resumeLead(tidyHome(home))?.id)
    }

    @Test fun eachVersionAsksOnce() {
        assertTrue(shouldPrompt("0.47.0", ""))
        assertTrue(shouldPrompt("0.47.1", "0.47.0"))
        assertFalse(shouldPrompt("0.47.0", "0.47.0"))
        assertFalse(shouldPrompt("v0.47.0", "0.47.0"))
        assertFalse(shouldPrompt("", ""))
    }

    @Test fun everyBrandCarriesItsDownloaderCode() {
        assertTrue("the Downloader code is a number: ${Brand.DOWNLOADER}", Brand.DOWNLOADER.matches(Regex("\\d{5,8}")))
        val line = app.aurora.tv.ui.screens.downloaderLine()
        assertNotNull(line)
        assertTrue(line!!.contains(Brand.DOWNLOADER))
    }

    @Test fun brandPagesLeadWithWhatArrivedLast() {
        assertEquals(listOf("added_at", "release_date", "rating_imdb"), brandRows(true).map { it.third })
        assertEquals(listOf("added_at", "latest_episode_added", "rating_imdb"), brandRows(false).map { it.third })
        assertEquals("Recently added", brandRows(false).first().second)
    }

    private fun get(url: String): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 3_000; c.readTimeout = 3_000
        return try { c.responseCode to (runCatching { c.inputStream.bufferedReader().readText() }.getOrDefault("")) } finally { c.disconnect() }
    }

    @Test fun phoneTypingFillsTheSearchBox() {
        val keys = PhoneKeys("Test")
        val url = keys.start("127.0.0.1")!!
        try {
            val (code, page) = get(url)
            assertEquals(200, code)
            assertTrue(page.contains("<input"))
            val key = url.substringAfter("k=")
            val base = url.substringBefore("/?")
            assertEquals(204, get("$base/t?k=$key&q=slow%20burn").first)
            assertEquals("slow burn", keys.text.value)
            // Another key is refused and changes nothing.
            assertEquals(403, get("$base/t?k=nope&q=other").first)
            assertEquals("slow burn", keys.text.value)
            // Never more than the TV's own keyboard takes.
            get("$base/t?k=$key&q=" + "a".repeat(200))
            assertEquals(PhoneKeys.MAX, keys.text.value!!.length)
        } finally { keys.stop() }
    }

    @Test fun internationalHoldsEveryTitleNotInEnglishNewestFirst() {
        for (films in listOf(true, false)) {
            val f = app.aurora.tv.ui.screens.internationalFilter(films)
            assertEquals("added_at", f.sort)
            val q = f.toQuery(true)
            assertTrue(q.rules.any { it.field == "original_language" && it.op == "is_not" })
            // The English-only groups never join a grid of foreign titles.
            assertTrue(q.anyOf.isEmpty())
            assertEquals(if (films) "movie" else "series", q.type)
            assertTrue(q.desc)
        }
    }

    @Test fun subtitleNoteSaysWhoCanSwitchSearchOn() {
        assertTrue(app.aurora.tv.ui.player.MORE_SUBS_OFF.contains("OpenSubtitles"))
    }
}
