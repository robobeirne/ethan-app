package app.aurora.silo.discover

import app.aurora.silo.DemoCatalog
import app.aurora.silo.Item
import app.aurora.silo.UserState
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SagasTest {
    private fun film(id: String, title: String, year: Int, played: Boolean = false) =
        Item(id, type = "movie", title = title, year = year, userState = UserState(played = played))
    private fun show(id: String, title: String, year: Int) = Item(id, type = "series", title = title, year = year)

    @Test fun everySagaIsWellFormed() {
        val ids = Sagas.all.map { it.id }
        assertEquals("saga ids are unique", ids.size, ids.toSet().size)
        for (s in Sagas.all) {
            assertTrue("${s.name} has at least two titles", s.titles.size >= 2)
            val names = s.titles.map { it.title }
            assertEquals("${s.name} lists no title twice", names.size, names.toSet().size)
            // A story order names only titles the saga holds, each once, and leaves none out.
            if (s.hasStoryOrder) assertEquals("${s.name} story order", names.toSet(), s.story.toSet())
            if (s.hasStoryOrder) assertEquals("${s.name} story order repeats", s.story.size, s.story.toSet().size)
            assertTrue("${s.name} years are sane", s.titles.all { it.year in 1930..2030 })
            assertTrue("${s.name} release order", s.titles.zipWithNext().all { (a, b) -> a.year <= b.year })
            s.finale?.let { assertNotNull("${s.name} finale date", runCatching { LocalDate.parse(it.date) }.getOrNull()) }
            assertEquals("${s.name} accent is opaque", 0xFF, (s.accent shr 24).toInt())
        }
    }

    @Test fun namesMatchWhateverThePunctuation() {
        val t = SagaTitle("Mission: Impossible - Fallout", 2018)
        assertEquals("a", Sagas.match(t, listOf(film("a", "Mission: Impossible – Fallout", 2018)))?.id)
        assertEquals("b", Sagas.match(SagaTitle("Fast & Furious", 2009), listOf(film("b", "Fast and Furious", 2009)))?.id)
        assertEquals("c", Sagas.match(SagaTitle("Alien³", 1992, alt = listOf("Alien 3")), listOf(film("c", "Alien 3", 1992)))?.id)
    }

    @Test fun aRemakeOrAShowOfTheSameNameIsNotTheStop() {
        val t = SagaTitle("Dune", 2021)
        assertNull("the 1984 film", Sagas.match(t, listOf(film("old", "Dune", 1984))))
        assertNull("a series", Sagas.match(t, listOf(show("tv", "Dune", 2021))))
        // Of two films of one name, the one nearest the saga's year is the stop.
        assertEquals("new", Sagas.match(t, listOf(film("old", "Dune", 1984), film("new", "Dune", 2021)))?.id)
        // A release dated a year off, as festivals and regions do, still counts.
        assertEquals("near", Sagas.match(t, listOf(film("near", "Dune", 2022)))?.id)
    }

    @Test fun aRoadKnowsWhereItStands() {
        val saga = Sagas.byId("wizarding-world")!!
        val lib = listOf(
            film("1", "Harry Potter and the Sorcerer's Stone", 2001, played = true),
            film("2", "Harry Potter and the Chamber of Secrets", 2002, played = true),
            film("3", "Harry Potter and the Prisoner of Azkaban", 2004),
            film("fb", "Fantastic Beasts and Where to Find Them", 2016),
        )
        val road = Sagas.road(saga, lib)
        assertEquals(11, road.stops.size)
        assertEquals(4, road.owned); assertEquals(2, road.watched); assertEquals(7, road.missing)
        assertEquals("3", road.next?.item?.id)
        assertTrue(road.started); assertFalse(road.complete)
        assertEquals(0.5f, road.progress, 0.001f)
        // In story order the first Fantastic Beasts film comes first, so it is next.
        val story = Sagas.road(saga, lib, byStory = true)
        assertEquals("Fantastic Beasts and Where to Find Them", story.stops.first().title.title)
        assertEquals("fb", story.next?.item?.id)
        assertTrue(story.byStory)
    }

    @Test fun aSagaWithoutAStoryOrderKeepsReleaseOrder() {
        val bond = Sagas.byId("bond")!!
        assertFalse(bond.hasStoryOrder)
        assertFalse(Sagas.road(bond, emptyList(), byStory = true).byStory)
        assertEquals("Dr. No", bond.route(true).first().title)
    }

    @Test fun roadsOrderInProgressFirst() {
        fun road(id: String, owned: Int, watched: Int): SagaRoad {
            val titles = (1..owned).map { SagaTitle("$id $it", 2000 + it) }
            return SagaRoad(Saga(id, id, 0xFF000000, titles), titles.mapIndexed { i, t -> SagaStop(t, film("$id$i", t.title, t.year, played = i < watched)) })
        }
        val ordered = Sagas.ordered(listOf(road("done", 3, 3), road("fresh-long", 8, 0), road("half", 4, 2), road("nearly", 4, 3), road("fresh-short", 2, 0)))
        assertEquals(listOf("nearly", "half", "fresh-long", "fresh-short", "done"), ordered.map { it.saga.id })
    }

    @Test fun oneQuestionFindsASaga() {
        val q = Sagas.queries(Sagas.byId("star-wars")!!)
        assertEquals(listOf("movie", "series"), q.map { it.type })
        val films = q.first().anyOf.single()
        // "Star Wars" as a term covers every title holding it; the three that don't are asked for by name.
        assertTrue(films.any { it.op == "contains" && it.value == JsonPrimitive("Star Wars") })
        assertTrue(films.any { it.op == "is" && it.value == JsonPrimitive("The Empire Strikes Back") })
        assertTrue(films.none { it.op == "is" && (it.value as JsonPrimitive).content.contains("Star Wars") })
        // A saga of films asks nothing about series.
        assertEquals(listOf("movie"), Sagas.queries(Sagas.byId("bond")!!).map { it.type })
        val bond = Sagas.queries(Sagas.byId("bond")!!).single().anyOf.single()
        assertEquals(25, bond.count { it.op == "is" })
    }

    /**
     * Fire TV Cube, 0.37.4: a director's road showed "Not on your server" for a film the server
     * held. Its name there ends "Time… in Hollywood", with one ellipsis character, and the road
     * asked for three dots by exact name. A run of plain words from the name now finds it.
     */
    @Test fun aNameSpelledWithOtherMarksIsStillFound() {
        assertEquals("Once Upon a Time", Sagas.plainRun("Once Upon a Time... in Hollywood"))
        assertEquals("s That Knocking at My Door", Sagas.plainRun("Who's That Knocking at My Door"))
        assertNull("a plain name needs no second question", Sagas.plainRun("Pulp Fiction"))
        assertNull("a short run would ask too wide a question", Sagas.plainRun("New York, New York"))
        val tarantino = Directors.all.first { it.id == "dir-tarantino" }
        val rules = Sagas.queries(tarantino).single().anyOf.single()
        assertTrue(rules.any { it.op == "contains" && it.value == JsonPrimitive("Once Upon a Time") })
        // What comes back is still matched by name and year, so a namesake does not stand in.
        val served = listOf(film("a", "Once Upon a Time… in Hollywood", 2019), film("b", "Once Upon a Time in America", 1984))
        val road = Sagas.road(tarantino, served)
        assertEquals("a", road.stops.first { it.title.year == 2019 }.item?.id)
        assertEquals(1, road.stops.count { it.item != null })
    }

    @Test fun countsDaysToAFinale() {
        assertEquals(9L, Sagas.daysUntil("2026-12-18", LocalDate.of(2026, 12, 9)))
        assertEquals(-1L, Sagas.daysUntil("2026-12-18", LocalDate.of(2026, 12, 19)))
        assertNull(Sagas.daysUntil("soon", LocalDate.of(2026, 12, 9)))
    }

    @Test fun theDemoLibraryHasItsOwnRoads() = runTest {
        val demo = DemoCatalog(latencyMs = 0)
        val roads = Sagas.roads(demo)
        assertEquals(setOf("meridian", "lund", "tideline"), roads.map { it.saga.id }.toSet())
        val meridian = roads.single { it.saga.id == "meridian" }
        assertEquals(3, meridian.owned); assertEquals(1, meridian.missing)
        assertEquals("Meridian: First Light", meridian.stops.single { !it.owned }.title.title)
        val tide = roads.single { it.saga.id == "tideline" }
        assertTrue("a film and a series on one road", tide.stops.any { it.item?.isSeries == true } && tide.stops.any { it.item?.type == "movie" })
        assertEquals(1, tide.watched)
        // In progress comes before roads not started.
        assertEquals("tideline", roads.first().saga.id)
    }
}
