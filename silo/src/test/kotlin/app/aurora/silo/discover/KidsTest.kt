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

    @Test fun aBlockedTitleCannotBeOpenedByItsId() = runTest {
        val demo = DemoCatalog(latencyMs = 0)
        val wolf = demo.search("Wolfsbane").first()
        val kids = KidsCatalog(demo) { KidsLevel.Older }
        try { kids.item(wolf.id); fail("a horror film opened in Kids mode") } catch (e: SiloException) { assertEquals(403, e.status) }
        // A family series opens, and so do its episodes, judged by the series.
        val fern = demo.search("Fernhill").first()
        assertEquals("Fernhill", KidsCatalog(demo) { KidsLevel.Kids }.item(fern.id).title)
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
}
