package app.aurora.silo.discover

import app.aurora.silo.Catalog
import app.aurora.silo.CatalogQuery
import app.aurora.silo.DemoCatalog
import app.aurora.silo.look.Looks
import app.aurora.silo.look.contrast
import app.aurora.silo.look.provider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ProvidersTest {
    private fun tiles(vararg n: Pair<String, Int>) = n.toMap().let { Networks.group(it.keys, it) }
    private val all = Provider("Netflix", 0xFFB20710, listOf("Halcyon", "Northlight"), listOf("Harbour Pictures", "Lantern Films"), 9)

    @Test fun servicesComeBeforeChannels() {
        val l = Providers.of(tiles("BBC One" to 90, "HBO" to 25, "Netflix" to 41, "Disney+" to 12), listOf("Netflix Studios", "Walt Disney Pictures", "Pixar", "Warner Bros. Pictures", "A24"))
        assertEquals(listOf("Netflix", "HBO", "Disney+"), l.take(3).map { it.name })
        assertTrue("a channel follows", l.drop(3).single().series == 90)
        assertEquals(listOf("Netflix Studios"), l[0].studios)
        assertEquals("a Disney film is at home on Disney+", listOf("Pixar", "Walt Disney Pictures"), l[2].studios)
        assertEquals(listOf("Warner Bros. Pictures"), l[1].studios)
    }

    @Test fun aHouseWithoutItsServiceMakesNoProvider() {
        assertTrue("Disney's films alone are no Disney+", Providers.of(emptyList(), listOf("Walt Disney Pictures")).isEmpty())
        val films = Providers.of(emptyList(), listOf("Netflix")).single()
        assertTrue(films.hasFilms); assertFalse(films.hasSeries)
    }

    @Test fun anUnknownServerStillHasARow() {
        assertEquals(setOf("Halcyon", "Northlight"), Providers.of(tiles("Halcyon" to 5, "Northlight" to 4), emptyList()).map { it.name }.toSet())
    }

    @Test fun theRowIsKeptAndReadBack() {
        val l = listOf(all, Provider("HBO", 0xFF3A1B6B, listOf("HBO"), emptyList()))
        assertEquals(l, Providers.kept(Providers.save(l)))
        assertTrue(Providers.kept("").isEmpty()); assertNull(Provider.of("Netflix\u001fzz\u001f\u001f\u001f"))
    }

    @Test fun thePageHoldsFilmsAndSeriesTogether() = runBlocking {
        val c = DemoCatalog()
        val begun = c.home().filter { it.isResumeRow }.flatMap { it.items }
        val rows = c.providerRows(all, begun)
        assertEquals("Continue watching", rows.first().title)
        val new = rows.first { it.id == "provider-new" }.items
        assertTrue(new.any { it.type == "movie" } && new.any { it.isSeries })
        assertEquals(10, rows.first { it.id == "provider-top" }.items.size)
        val genres = rows.filter { it.sectionType == "genre" }
        assertTrue("genres: ${genres.map { it.title }}", genres.size >= 2 && genres.all { g -> g.items.size >= 5 && g.items.all { g.title in it.genres } })
        assertEquals(rows.size, rows.map { it.id }.distinct().size)
        assertTrue(providerLead(rows)?.backdropUrl != null)
        assertTrue("only what this provider made", rows.filter { !it.isResumeRow }.flatMap { it.items }.filter { it.isSeries }.all { s -> c.item(s.id).networks.any { it in all.networks } })
    }

    @Test fun onlySeriesMakeAPageToo() = runBlocking {
        val rows = DemoCatalog().providerRows(all.copy(studios = emptyList()))
        assertTrue(rows.isNotEmpty() && rows.flatMap { it.items }.none { it.type == "movie" })
        assertTrue("no second row of the same series", rows.none { it.id == "provider-series" || it.id == "provider-films" })
    }

    @Test fun aServerThatIsAwayFailsThePage() {
        val away = object : Catalog by DemoCatalog() { override suspend fun query(q: CatalogQuery) = throw java.io.IOException("away") }
        assertThrows(java.io.IOException::class.java) { runBlocking { away.providerRows(all) } }
    }

    @Test fun everyRoomIsReadable() = Networks.brands.forEach { b ->
        val s = Looks.provider(Provider(b.name, b.tint, listOf(b.name), emptyList()))
        for (g in listOf(s.ground, s.surface, s.panel or 0xFF000000)) {
            assertTrue("${b.name} ink", contrast(s.ink, g) >= 7); assertTrue("${b.name} dim", contrast(s.inkDim, g) >= 7); assertTrue("${b.name} muted", contrast(s.muted, g) >= 4.5)
        }
        assertTrue("${b.name} accent", contrast(s.accent, s.ground) >= 3); assertTrue("${b.name} on accent", contrast(s.onAccent, s.accent) >= 4.5)
        assertFalse(s.light)
    }
}
