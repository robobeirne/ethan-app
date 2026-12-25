package app.aurora.silo.discover

import app.aurora.silo.CatalogQuery
import app.aurora.silo.DemoCatalog
import app.aurora.silo.Item
import app.aurora.silo.SiloException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class KidsTest {
    private fun film(rating: String?, vararg genres: String, advised: Int? = null) =
        Item("x", type = "movie", title = "X", contentRating = rating, genres = genres.toList(), advisoryAge = advised)

    @Test fun certificatesFromManyCountriesReadAsAges() {
        listOf("U", "G", "TV-Y", "TV-G", "u").forEach { assertEquals(it, 0, Kids.ageOf(it)) }
        assertEquals(8, Kids.ageOf("PG")); assertEquals(7, Kids.ageOf("TV-Y7"))
        assertEquals(12, Kids.ageOf("12A")); assertEquals(13, Kids.ageOf("PG-13")); assertEquals(14, Kids.ageOf("TV-14"))
        assertEquals(15, Kids.ageOf("15")); assertEquals(17, Kids.ageOf("R")); assertEquals(17, Kids.ageOf("TV-MA")); assertEquals(18, Kids.ageOf("18"))
        // A country in front, and Germany's FSK.
        assertEquals(12, Kids.ageOf("GB-12A")); assertEquals(13, Kids.ageOf("US:PG-13")); assertEquals(16, Kids.ageOf("FSK 16")); assertEquals(6, Kids.ageOf("de/6"))
        assertEquals(7, Kids.ageOf("7+"))
        listOf(null, "", "NR", "Unrated", "Not Rated", "A").forEach { assertNull("$it", Kids.ageOf(it)) }
    }

    @Test fun eachBandDrawsItsOwnLine() {
        assertTrue(Kids.suits(film("U", "Animation"), KidsLevel.Little))
        assertFalse(Kids.suits(film("PG", "Animation"), KidsLevel.Little))
        assertTrue(Kids.suits(film("PG", "Adventure"), KidsLevel.Kids))
        assertFalse(Kids.suits(film("12A", "Adventure"), KidsLevel.Kids))
        assertTrue(Kids.suits(film("12A", "Adventure"), KidsLevel.Older))
        assertTrue(Kids.suits(film("PG-13", "Action"), KidsLevel.Older))
        assertFalse(Kids.suits(film("15", "Comedy"), KidsLevel.Older))
    }

    @Test fun frighteningKindsAreOutWhateverTheCertificate() {
        KidsLevel.entries.forEach { assertFalse("horror at ${it.key}", Kids.suits(film("PG", "Horror", "Family"), it)) }
        assertFalse(Kids.suits(film("PG", "Thriller"), KidsLevel.Kids))
        assertFalse(Kids.suits(film("PG", "Crime", "Comedy"), KidsLevel.Kids))
        assertTrue("an older child can take a 12 thriller", Kids.suits(film("12", "Thriller"), KidsLevel.Older))
    }

    @Test fun aTitleWithNoCertificateIsOutUnlessItIsPlainlyForChildren() {
        assertFalse(Kids.suits(film(null, "Drama"), KidsLevel.Kids))
        assertFalse(Kids.suits(film("NR", "Animation"), KidsLevel.Kids))
        assertTrue(Kids.suits(film(null, "Family", "Animation"), KidsLevel.Kids))
        // Advice on age counts when the server has it, and overrules a gentle certificate.
        assertTrue(Kids.suits(film(null, "Drama", advised = 8), KidsLevel.Kids))
        assertFalse(Kids.suits(film("PG", "Family", advised = 14), KidsLevel.Kids))
        // An episode with no certificate cannot say; its series decides.
        assertNull(Kids.judge(Item("e", type = "episode", title = "E", seriesId = "s"), KidsLevel.Kids))
    }

    @Test fun theServerIsAskedOnlyForAllowedCertificates() {
        val server = listOf("U", "PG", "12", "12A", "15", "18", "NR")
        assertEquals(listOf("U"), Kids.allowed(KidsLevel.Little, server))
        assertEquals(listOf("U", "PG"), Kids.allowed(KidsLevel.Kids, server))
        assertEquals(listOf("U", "PG", "12", "12A"), Kids.allowed(KidsLevel.Older, server))
        assertNull(Kids.ratingGroup(KidsLevel.Kids, listOf("18", "NR")))
        assertTrue(Kids.rules(KidsLevel.Kids).all { it.field == "genre" && it.op == "is_not" })
        assertTrue(Kids.rules(KidsLevel.Kids).size > Kids.rules(KidsLevel.Older).size)
        assertEquals("kids", Kids.level("nonsense").key)
    }

    @Test fun nothingUnsuitableLeavesTheCatalogue() = runTest {
        val demo = DemoCatalog(latencyMs = 0).also { it.family = true }
        for (level in KidsLevel.entries) {
            val kids = KidsCatalog(demo) { level }
            val seen = buildList {
                addAll(kids.home().flatMap { it.items })
                addAll(kids.query(CatalogQuery(limit = 200)).items)
                addAll(kids.query(CatalogQuery(type = "movie", sort = "rating_imdb", desc = true, limit = 200)).items)
                addAll(kids.search("wolf")); addAll(kids.search("mystery")); addAll(kids.search("the"))
                addAll(kids.history(50)); addAll(kids.watchTonight(10).items)
                addAll(kids.forYouRows(10).flatMap { it.items })
                Kids.homeRows().forEach { addAll(kids.query(it.query).items) }
            }
            assertTrue("something is left at ${level.key}", seen.isNotEmpty())
            assertTrue("no horror at ${level.key}", seen.none { "Horror" in it.genres })
            assertTrue("nothing over the certificate at ${level.key}: " + seen.filter { (Kids.ageOf(it.contentRating) ?: 0) > level.maxCert }.map { it.title },
                seen.all { (Kids.ageOf(it.contentRating) ?: 0) <= level.maxCert })
            assertTrue("Wolfsbane Hill is nowhere", seen.none { it.title == "Wolfsbane Hill" })
        }
    }

    /**
     * A server that signs each cursor over its question, as Silo does. [refuseGroups] turns down any
     * question with an "any of" group, as an older server does; [failFacets] fails that many asks for the certificates.
     */
    private class Signing(var refuseGroups: Boolean = false, var failFacets: Int = 0) : app.aurora.silo.Catalog by DemoCatalog(latencyMs = 0) {
        val asks = mutableListOf<CatalogQuery>()
        var facetAsks = 0
        private fun sign(q: CatalogQuery) = q.copy(cursor = null).hashCode().toString()
        override suspend fun facets(type: String?): app.aurora.silo.Facets {
            facetAsks++
            if (failFacets-- > 0) throw java.io.IOException("timeout")
            return app.aurora.silo.Facets(contentRatings = listOf("U", "PG", "12", "15", "18"))
        }
        override suspend fun query(q: CatalogQuery): app.aurora.silo.ItemPage {
            asks += q
            if (refuseGroups && q.anyOf.isNotEmpty()) throw SiloException(422, "Invalid structured filters.", "https://silo.example/problems/validation_failed")
            if (q.cursor != null && q.cursor!!.substringAfter('.') != sign(q)) throw SiloException(400, "The cursor is malformed, tampered with, or belongs to a different query.", "https://silo.example/problems/invalid_cursor")
            val from = q.cursor?.substringBefore('.')?.toInt() ?: 0
            val items = (from until from + q.limit).map { Item("k$it", type = "movie", title = "K$it", contentRating = if (it % 4 == 0) "15" else "U", genres = listOf("Animation")) }
            return app.aurora.silo.ItemPage(items, app.aurora.silo.PageInfo(hasMore = true, nextCursor = "${from + q.limit}.${sign(q)}"))
        }
    }

    /** Seen on a Fire TV: the second page of a Kids list came back as "Silo refused this request (400)". */
    @Test fun theNextPageAsksWhatThePageBeforeItAsked() = runTest {
        val server = Signing()
        var level = KidsLevel.Kids
        val kids = KidsCatalog(server) { level }
        val q = CatalogQuery(type = "movie", limit = 40)
        val first = kids.query(q)
        assertEquals(30, first.items.size)
        // The level changes between two pages. The list in hand goes on under the question it began with.
        level = KidsLevel.Older
        val second = kids.query(q.copy(cursor = first.page!!.nextCursor))
        assertEquals("k41", second.items.first().id)
        assertEquals(server.asks[0].rules, server.asks[1].rules)
        assertEquals(server.asks[0].anyOf, server.asks[1].anyOf)
        // A list begun now asks by the new level.
        kids.query(q)
        assertTrue(server.asks[2].anyOf != server.asks[0].anyOf)
    }

    @Test fun aRefusedNarrowingIsNotTriedAgainOnTheNextPage() = runTest {
        val server = Signing(refuseGroups = true)
        val kids = KidsCatalog(server) { KidsLevel.Kids }
        val q = CatalogQuery(type = "movie", limit = 40)
        val first = kids.query(q)
        assertEquals("narrowed, refused, then plain", 2, server.asks.size)
        assertTrue("the last check still holds", first.items.none { it.contentRating == "15" })
        kids.query(q.copy(cursor = first.page!!.nextCursor))
        assertEquals("the next page goes straight to the question that answered", 3, server.asks.size)
        assertTrue(server.asks[2].anyOf.isEmpty())
        // With a cursor in hand there is no other question to fall back to: the refusal is passed on as it is.
        server.refuseGroups = false
        try { kids.query(q.copy(cursor = "80.nonsense")); fail("a stale cursor was answered") } catch (e: SiloException) { assertTrue(e.isStaleCursor) }
    }

    @Test fun manyQuestionsAtOnceShareOneAskForTheCertificates() = runTest {
        val server = Signing(failFacets = 1)
        val kids = KidsCatalog(server) { KidsLevel.Kids }
        val q = CatalogQuery(type = "movie", limit = 40)
        // The ask fails once. It is not kept as "this server has no certificates", and it is not hammered either.
        kids.query(q); kids.query(q)
        assertEquals(1, server.facetAsks)
        assertTrue(server.asks.all { it.anyOf.isEmpty() })
    }

    @Test fun aBlockedTitleCannotBeOpenedByItsId() = runTest {
        val demo = DemoCatalog(latencyMs = 0)
        val wolf = demo.search("Wolfsbane").first()
        val kids = KidsCatalog(demo) { KidsLevel.Older }
        try { kids.item(wolf.id); fail("a horror film opened in Kids mode") } catch (e: SiloException) { assertEquals(403, e.status) }
        // A family series opens, and so do its episodes, judged by the series.
        val fern = demo.search("Fernhill").first()
        assertEquals("Fernhill", KidsCatalog(demo) { KidsLevel.Kids }.item(fern.id).title)
    }

    @Test fun thePlayerIsRefusedABlockedTitleToo() = runTest {
        val demo = DemoCatalog(latencyMs = 0)
        val wolf = demo.search("Wolfsbane").first()
        try { KidsCatalog(demo) { KidsLevel.Older }.watch(wolf.id); fail("a horror film played in Kids mode") } catch (e: SiloException) { assertEquals(403, e.status) }
        val fern = demo.search("Fernhill").first()
        assertEquals(fern.id, KidsCatalog(demo) { KidsLevel.Kids }.watch(fern.id).id)
    }

    /** A server that shuffles these titles in this order and knows nothing of Kids mode. */
    private class Shuffling(ratings: List<String>) : app.aurora.silo.Catalog by DemoCatalog(latencyMs = 0) {
        val order = ratings.mapIndexed { i, r -> Item("k$i", type = "movie", title = "K$i", contentRating = r, genres = listOf("Animation")) }.toMutableList()
        var calls = 0
        private fun now() = app.aurora.silo.Shuffle("sh1", app.aurora.silo.ShuffleScope("library", "L1"), order[0], order.getOrElse(1) { order[0] }).also { calls++ }
        override suspend fun startShuffle(kind: String, id: String) = now()
        override suspend fun shuffle(id: String) = now()
        override suspend fun advanceShuffle(id: String, from: String): app.aurora.silo.Shuffle { if (order[0].id == from && order.size > 1) order.add(order.removeAt(0)); return now() }
        override suspend fun skipShuffle(id: String, next: String): app.aurora.silo.Shuffle { if (order.size > 2 && order[1].id == next) order.add(order.removeAt(1)); return now() }
    }

    @Test fun aShufflePlaysOnlyWhatAChildMaySee() = runTest {
        val server = Shuffling(listOf("18", "15", "U", "18", "15", "PG", "18"))
        val kids = KidsCatalog(server) { KidsLevel.Kids }
        var s = kids.startShuffle("library", "L1")
        assertEquals("k2", s.current.id); assertEquals("k5", s.next.id)
        repeat(6) { s = kids.advanceShuffle(s.id, s.current.id); assertTrue("${s.current}, ${s.next}", Kids.suits(s.current, KidsLevel.Kids) && Kids.suits(s.next, KidsLevel.Kids)) }
        s = kids.skipShuffle(s.id, s.next.id); assertTrue(Kids.suits(s.next, KidsLevel.Kids))
        // One suitable title in a library: it plays, and nothing is named after it.
        KidsCatalog(Shuffling(listOf("18", "U", "15", "18"))) { KidsLevel.Kids }.startShuffle("library", "L1").let { assertEquals("k1", it.current.id); assertEquals("k1", it.next.id) }
        // None at all: the same answer as an empty library, after a set number of asks.
        val none = Shuffling(List(8) { "18" })
        try { KidsCatalog(none) { KidsLevel.Kids }.startShuffle("library", "L1"); fail("a grown-up's film was picked") } catch (e: SiloException) { assertEquals(409, e.status) }
        assertTrue("${none.calls}", none.calls < 60)
    }

    @Test fun aCollectionShowsAChildOnlyWhatSuits() = runTest {
        val server = object : app.aurora.silo.Catalog by DemoCatalog(latencyMs = 0) {
            override suspend fun itemCollections(id: String) = app.aurora.silo.ItemCollections(listOf(app.aurora.silo.Collection("c1", "Winter")),
                listOf("18", "U", "15").mapIndexed { i, r -> Item("k$i", type = "movie", title = "K$i", contentRating = r, genres = listOf("Animation")) })
        }
        val seen = KidsCatalog(server) { KidsLevel.Kids }.itemCollections("m0")
        assertEquals(listOf("k1"), seen.previewItems.map { it.id }); assertEquals("the collection keeps its name", 1, seen.items.size)
    }

    @Test fun theCountFollowsWhatIsShown() = runTest {
        val demo = DemoCatalog(latencyMs = 0).also { it.family = true }
        val kids = KidsCatalog(demo) { KidsLevel.Kids }
        val page = kids.query(CatalogQuery(type = "movie", limit = 200))
        assertEquals(page.items.size, page.total)
        assertTrue("the family shelf fills Kids mode", page.items.size >= 10)
        assertTrue(kids.searchRequests("anything").isEmpty())
    }

    @Test fun theFamilyShelfStaysOffTheGrownUpDemo() = runTest {
        val demo = DemoCatalog(latencyMs = 0)
        assertEquals(20, demo.query(CatalogQuery(type = "movie", limit = 200)).items.size)
        assertTrue(demo.search("Moonwhale").isEmpty())
        demo.family = true
        assertEquals("Moonwhale", demo.search("Moonwhale").first().title)
    }

    @Test fun theKidsHomeAsksForRowsAChildWouldName() {
        val rows = Kids.homeRows()
        assertEquals(rows.size, rows.map { it.id }.toSet().size)
        assertTrue(rows.map { it.title }.containsAll(listOf("Cartoons", "Funny films", "Series")))
        assertTrue(rows.all { it.query.limit <= 24 })
    }

    @Test fun anElevenYearOldGetsRowsOfTheirOwn() {
        val rows = Kids.homeRows(KidsLevel.Older)
        assertEquals(rows.size, rows.map { it.id }.toSet().size)
        assertTrue(rows.map { it.title }.containsAll(listOf("Superheroes", "Anime series", "Football and sport", "Music and dance", "New series")))
        assertTrue("no words of a small child", rows.none { it.title in listOf("Cartoons", "Funny films", "Sing along", "Magic and make-believe") })
        assertTrue(rows.all { it.query.limit <= 24 })
        assertEquals(Kids.homeRows(), Kids.homeRows(KidsLevel.Little)); assertEquals(Kids.homeRows(), Kids.homeRows(KidsLevel.Kids))
    }
}
