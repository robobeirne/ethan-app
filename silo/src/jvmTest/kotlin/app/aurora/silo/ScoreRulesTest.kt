package app.aurora.silo

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoreRulesTest {
    private val rt = ScoreRule(ScoreSource.RtCritics, 70.0, 85.0)
    private val meta = ScoreRule(ScoreSource.Metacritic, 75.0)
    private val imdb = ScoreRule(ScoreSource.Imdb, 70.0)
    private val box = ScoreRule(ScoreSource.Letterboxd, null, 60.0)

    private fun ScoreRules.meets(vararg s: Pair<ScoreSource, Double>) = fits { k -> s.toMap()[k] }

    @Test fun aRangeCountsBothItsEndsAndATitleWithoutTheScoreNeverFits() {
        assertTrue(rt.fits(70.0)); assertTrue(rt.fits(85.0)); assertFalse(rt.fits(86.0)); assertFalse(rt.fits(69.0)); assertFalse(rt.fits(null))
        assertTrue("4.2 of 5 is 84 whatever the sum says", ScoreRule(ScoreSource.Letterboxd, 84.0).fits(4.2 / 5 * 100))
    }

    @Test fun andAndOrJoinAsTheyAreRead() {
        val either = ScoreRules().and(rt).or(0, meta).and(imdb)
        assertEquals("RT critics 70% to 85% or Metacritic 75 and up, and IMDb 7.0 and up", either.words)
        assertTrue(either.meets(ScoreSource.RtCritics to 80.0, ScoreSource.Imdb to 71.0))
        assertTrue(either.meets(ScoreSource.RtCritics to 95.0, ScoreSource.Metacritic to 90.0, ScoreSource.Imdb to 71.0))
        assertFalse("the second block must hold as well", either.meets(ScoreSource.RtCritics to 80.0, ScoreSource.Imdb to 69.0))
        assertFalse(either.meets(ScoreSource.Imdb to 90.0))
        assertEquals("RT critics 70% to 85% and IMDb 7.0 and up", ScoreRules().and(rt).and(imdb).words)
        assertEquals("Letterboxd up to 3.0", box.words)
    }

    @Test fun rulesAreSavedAsText() {
        val r = ScoreRules().and(rt).or(0, meta).and(box)
        assertEquals("rt_critic:70.0-85.0|metacritic:75.0-,letterboxd:-60.0", r.save())
        assertEquals(r, ScoreRules.of(r.save()))
        assertNull(ScoreRules().save()); assertTrue(ScoreRules.of(null).isEmpty)
        assertTrue("nonsense is no rule", ScoreRules.of("x:1-2,imdb:-,imdb:abc,imdb:900-").isEmpty)
        assertEquals(ScoreRules().and(meta).and(box), r.without(0, 0)); assertEquals(ScoreRules().and(box), r.without(0, 0).without(0, 0))
        assertEquals(ScoreSource.Letterboxd, scoreSortOf(ScoreSource.Letterboxd.sortId)); assertNull(scoreSortOf("title"))
    }

    @Test fun everyStepIsWrittenWithoutRounding() {
        for (s in ScoreSource.entries) {
            assertEquals("$s", s.steps.size, s.steps.map(s::written).toSet().size)
            assertEquals(s.steps, s.steps.sorted()); assertEquals(100.0, s.steps.last(), 0.001)
        }
        assertTrue("3.5" in ScoreSource.Letterboxd.steps.map(ScoreSource.Letterboxd::written))
        assertTrue("3.5" in ScoreSource.RogerEbert.steps.map(ScoreSource.RogerEbert::written))
    }

    @Test fun siloIsAskedInItsOwnWordsOrNotAtAll() {
        val g = ScoreRules().and(rt).or(0, imdb).asGroups()!!.single()
        assertEquals("between [70.0,85.0]", g[0].let { "${it.op} ${it.value}" }); assertEquals("rating_imdb gte 7.0", g[1].let { "${it.field} ${it.op} ${it.value}" })
        assertNull(ScoreRules().and(rt).or(0, meta).asGroups())
    }

    /** A library of [n] films. MDBList gives film i a Metacritic score of i % 101, and film 7 no score at all. */
    private class House(val n: Int, var code: Int = 200) : Catalog by DemoCatalog(), SiloTransport {
        val queries = mutableListOf<CatalogQuery>()
        val asked = mutableListOf<String>()
        override suspend fun query(q: CatalogQuery): ItemPage {
            queries += q
            val at = q.cursor?.toInt() ?: 0
            val to = minOf(n, at + q.limit)
            return ItemPage((at until to).map { Item("f$it", "movie", "Film $it", tmdbId = "${it + 1}", ratingImdb = 6.5) }, PageInfo(to < n, "$to"), n)
        }
        override suspend fun send(request: SiloRequest): SiloResponse {
            asked += request.url.substringBefore('?')
            val ids = request.body!!.decodeToString().substringAfter('[').substringBefore(']').split(',').map { it.toInt() }
            val body = ids.filter { it != 8 }.joinToString(",", "[", "]") { """{"ids":{"tmdb":$it},"ratings":[{"source":"metacritic","value":${(it - 1) % 101},"score":${(it - 1) % 101}}]}""" }
            val c = code
            return object : SiloResponse { override val code = c; override fun header(name: String): String? = null; override fun string() = body; override fun read(buffer: ByteArray) = -1; override fun close() {} }
        }
    }

    @Test fun aRangeOnAScoreSiloDoesNotKeepIsJudgedHereAPageAtATime() = runBlocking {
        val h = House(1000); val book = MdbList(h)
        val q = CatalogQuery(type = "movie", scores = ScoreRules().and(ScoreRule(ScoreSource.Metacritic, 95.0)))
        val first = h.scored(q, book, "k")
        assertTrue(first.items.size >= 30); assertTrue(first.items.all { it.scoreOf(ScoreSource.Metacritic)!! >= 95 })
        assertEquals("the count is not known yet", null, first.total); assertTrue(first.page!!.hasMore)
        var all = first.items; var c = first.page?.nextCursor
        while (c != null) { val p = h.scored(q.copy(cursor = c), book, "k"); all = all + p.items; c = p.page?.nextCursor.takeIf { p.page!!.hasMore } }
        assertEquals((0 until 1000).count { it % 101 >= 95 }, all.size); assertEquals(all.size, all.map { it.id }.toSet().size)
        assertEquals("ten pages, ten requests", 10, h.asked.size)
        h.scored(q, book, "k"); assertEquals("and none the second time", 10, h.asked.size)
        assertEquals(setOf("https://api.mdblist.com/tmdb/movie/"), h.asked.toSet())
        assertEquals("Metacritic 95", scoreLine(all.first(), q))
        val either = CatalogQuery(scores = ScoreRules().and(ScoreRule(ScoreSource.Metacritic, 99.0)).or(0, ScoreRule(ScoreSource.Imdb, 60.0)))
        assertEquals("the score that let it in", "IMDb 6.5", scoreLine(all.first(), either, 2))
    }

    @Test fun aSortByAScoreOrdersTheWholeListWithTheUnscoredLast() = runBlocking {
        val h = House(250); val seen = mutableListOf<Int>()
        val q = CatalogQuery(type = "movie", scoreSort = ScoreSource.Metacritic)
        val down = h.scored(q, MdbList(h), "k") { seen += it }
        assertEquals(250, down.items.size); assertEquals(250, down.total); assertEquals(listOf(100, 200, 250), seen)
        assertEquals(100.0, down.items.first().scoreOf(ScoreSource.Metacritic)!!, 0.0)
        // Films 0, 101 and 202 score nothing, and film 7 is unknown.
        assertEquals(setOf("f0", "f101", "f202", "f7"), down.items.takeLast(4).map { it.id }.toSet())
        val up = h.scored(q.copy(desc = false), MdbList(h), "k")
        assertEquals(1.0, up.items.first().scoreOf(ScoreSource.Metacritic)!!, 0.0); assertNull(up.items.last().scoreOf(ScoreSource.Metacritic))
    }

    @Test fun withoutAKeySiloAnswersFromTheScoresItKeeps() = runBlocking {
        val h = House(10)
        h.scored(CatalogQuery(type = "movie", scores = ScoreRules().and(imdb).or(0, rt), scoreSort = ScoreSource.Imdb), MdbList(h), "")
        val asked = h.queries.single()
        assertEquals("rating_imdb", asked.sort); assertEquals(listOf("rating_imdb", "rating_rt_critic"), asked.anyOf.single().map { it.field }); assertTrue(h.asked.isEmpty())
        assertFalse(CatalogQuery(scores = ScoreRules().and(imdb)).needsScoreKey); assertTrue(CatalogQuery(scores = ScoreRules().and(imdb).or(0, meta)).needsScoreKey)
    }

    @Test fun aSpentDayIsSaidAndSilosOwnScoresStillCount() = runBlocking {
        val h = House(120, code = 429); val book = MdbList(h)
        val q = CatalogQuery(type = "movie", scores = ScoreRules().and(meta).or(0, ScoreRule(ScoreSource.Imdb, 60.0)))
        val first = h.scored(q, book, "k"); val rest = h.scored(q.copy(cursor = first.page!!.nextCursor), book, "k")
        assertEquals(120, first.items.size + rest.items.size); assertEquals(KeyAnswer.SpentToday, book.trouble.value)
        assertEquals("after a no the app stops asking", 1, h.asked.size)
    }

    @Test fun anAnswerInAnotherFormTeachesNothing() = runBlocking {
        val net = object : SiloTransport { override suspend fun send(request: SiloRequest): SiloResponse = object : SiloResponse { override val code = 200; override fun header(name: String): String? = null; override fun string() = """[{"ids":{"tmdb":999999},"ratings":[]}]"""; override fun read(buffer: ByteArray) = -1; override fun close() {} } }
        val shelf = ScoreShelf.Memory(); val book = MdbList(net, shelf)
        assertFalse(book.read(listOf(Item("a", "movie", tmdbId = "5")), "k")); assertEquals(KeyAnswer.NoAnswer, book.trouble.value); assertNull(shelf.read())
    }

    @Test fun aFileGrowsByLinesAndIsTidiedWhenOpened() = runBlocking {
        val dir = java.nio.file.Files.createTempDirectory("shelf").toFile()
        try {
            val file = java.io.File(dir, "scores.txt"); val h = House(100); var now = 1_000_000_000_000L
            MdbList(h, FileShelf(file)) { now }.read(h.query(CatalogQuery(limit = 100)).items, "k")
            assertEquals(100, file.readLines().size)
            val again = MdbList(h, FileShelf(file)) { now }
            assertTrue(again.read(h.query(CatalogQuery(limit = 100)).items, "k")); assertEquals(1, h.asked.size)
            now += MdbList.KEEP_MS + 1
            MdbList(h, FileShelf(file)) { now }.judged(h.query(CatalogQuery(limit = 100)).items)
            assertFalse("a week later nothing of it is left", file.exists())
        } finally { dir.deleteRecursively() }
    }
}
