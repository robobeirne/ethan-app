package app.aurora.silo.discover

import app.aurora.silo.DemoCatalog
import app.aurora.silo.Item
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DirectorsTest {
    private fun film(id: String, title: String, year: Int, runtime: Int? = 110) = Item(id, type = "movie", title = title, year = year, runtime = runtime)

    @Test fun everyDirectorIsWellFormed() {
        val ids = Directors.all.map { it.id }
        assertEquals("director ids are unique", ids.size, ids.toSet().size)
        assertEquals("director names are unique", Directors.all.size, Directors.all.map { it.name }.toSet().size)
        assertTrue("a wide table", Directors.all.size >= 50)
        for (d in Directors.all) {
            assertTrue("${d.id} is marked as a director", d.director && Directors.isDirector(d.id))
            assertTrue("${d.name} has at least three films", d.titles.size >= 3)
            val names = d.titles.map { it.title to it.year }
            assertEquals("${d.name} lists no film twice", names.size, names.toSet().size)
            assertTrue("${d.name} years are plausible", d.titles.all { it.year in 1920..2027 })
            assertEquals("${d.name} runs oldest first", d.titles.map { it.year }, d.titles.map { it.year }.sorted())
            assertTrue("${d.name} has chapters", d.titles.all { it.chapter.isNotBlank() })
        }
        // No saga and no director share an id, so one route serves both.
        assertTrue(Sagas.all.none { Directors.isDirector(it.id) })
    }

    @Test fun decadesAreTheChaptersUnlessTheDirectorHasEras() {
        val scorsese = Directors.byName("Martin Scorsese")!!
        assertEquals("New York beginnings", scorsese.titles.first { it.title == "Taxi Driver" }.chapter)
        val plain = Directors.director("x", "Some Body", 0xFF000000) { film("One", 1979); film("Two", 1981); film("Three", 1988); film("Four", 2003) }
        assertEquals(listOf("1970s", "1980s", "1980s", "2000s"), plain.titles.map { it.chapter })
    }

    @Test fun aDirectorIsFoundByAnyNameTheyAreCreditedUnder() {
        assertEquals("Martin Scorsese", Directors.byName("martin scorsese")?.name)
        assertEquals("the Coens", Directors.byName("Joel Coen")?.id, Directors.byName("Ethan Coen")?.id)
        assertNotNull(Directors.byName("Joel Coen"))
        assertEquals(Directors.byName("Lana Wachowski")?.id, Directors.byName("Lilly Wachowski")?.id)
        assertEquals(Directors.byName("Bong Joon-ho")?.id, Directors.byName("Bong Joon Ho")?.id)
        assertNotNull(Directors.byName("Alfonso Cuaron"))
        assertNull(Directors.byName("Nobody In Particular"))
        assertNull(Directors.byName(" "))
    }

    @Test fun theServerIsAskedForEveryNameOnTheCredit() {
        val q = Directors.credited(Directors.byName("Joel Coen")!!)
        assertEquals("movie", q.type)
        val names = q.anyOf.single().map { (it.value as JsonPrimitive).content }
        assertTrue(names.containsAll(listOf("Joel Coen", "Ethan Coen")))
        assertTrue(q.anyOf.single().all { it.field == "director" && it.op == "is" })
    }

    @Test fun filmsTheServerCreditsJoinTheRoadAtTheirYear() {
        val d = Directors.director("x", "Some Body", 0xFF000000) { film("First", 2001); film("Third", 2011) }
        val road = Sagas.road(d, listOf(film("a", "First", 2001)))
        assertEquals(1, road.owned); assertEquals(1, road.missing)
        val more = Directors.withCredited(road, listOf(film("a", "First", 2001), film("b", "Second", 2005), film("c", "A Short", 2006, runtime = 12)))
        assertEquals("a film the table lacks is added; a short is not", listOf("First", "Second", "Third"), more.stops.map { it.title.title })
        assertEquals(2, more.owned)
        assertEquals("the film already on the road is not added twice", 1, more.stops.count { it.item?.id == "a" })
        // Nothing new leaves the road as it was.
        assertEquals(road.stops.size, Directors.withCredited(road, emptyList()).stops.size)
    }

    @Test fun theDemoLibraryHasItsOwnDirectors() = runTest {
        val demo = DemoCatalog(latencyMs = 0)
        val roads = Directors.roads(demo)
        assertTrue(roads.map { it.saga.name }.containsAll(listOf("Petra Lund", "Dario Cortese")))
        val lund = Directors.road(demo, Directors.byName("Petra Lund", demo.directors())!!)
        assertEquals("First Signal", lund.stops.single { !it.owned }.title.title)
        assertEquals(4, lund.owned)
        // Aoife Kearney's table names two films; the server credits her with a third.
        val kearney = Directors.road(demo, Directors.byName("Aoife Kearney", demo.directors())!!)
        assertTrue("the credited film joins the road", kearney.stops.any { it.title.title == "Northbound" && it.owned })
        assertEquals(kearney.stops.map { it.title.year }, kearney.stops.map { it.title.year }.sorted())
        assertFalse(roads.any { it.owned == 0 })
    }
}
