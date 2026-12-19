package app.aurora.silo.discover

import app.aurora.silo.DemoCatalog
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActorsAwardsTest {
    @Test fun everyActorIsWellFormed() {
        val ids = Actors.all.map { it.id }
        assertEquals("actor ids are unique", ids.size, ids.toSet().size)
        assertEquals("actor names are unique", Actors.all.size, Actors.all.map { it.name }.toSet().size)
        assertTrue("a wide table", Actors.all.size >= 75)
        for (a in Actors.all) {
            assertTrue("${a.id} is marked as an actor", a.actor && !a.director && a.person && Actors.isActor(a.id))
            assertTrue("${a.name} has at least five films", a.titles.size >= 5)
            val names = a.titles.map { it.title to it.year }
            assertEquals("${a.name} lists no film twice", names.size, names.toSet().size)
            assertTrue("${a.name} years are plausible", a.titles.all { it.year in 1920..2027 && !it.series })
            assertEquals("${a.name} runs oldest first", a.titles.map { it.year }, a.titles.map { it.year }.sorted())
            assertTrue("${a.name} has a decade over every film", a.titles.all { it.chapter == "${it.year / 10 * 10}s" })
        }
        // One route serves sagas, directors, actors and prizes: no id sits in two tables.
        val every = Sagas.all + Directors.all + Actors.all + Awards.all
        assertEquals(every.size, every.map { it.id }.toSet().size)
        assertTrue(Directors.all.none { Actors.isActor(it.id) } && Sagas.all.none { Actors.isActor(it.id) || Awards.isAward(it.id) })
    }

    @Test fun theFamousNamesAreThere() {
        for (n in listOf("Robert De Niro", "Al Pacino", "Christian Bale", "Meryl Streep", "Denzel Washington", "Cate Blanchett", "Cillian Murphy", "Saoirse Ronan"))
            assertNotNull(n, Actors.byName(n))
        assertEquals("case does not matter to a name", "act-chalamet", Actors.byName("timothée chalamet")?.id)
        assertNull(Actors.byName("Nobody In Particular"))
        // A man who acts and directs has a road in each table, under its own id.
        assertEquals("dir-eastwood", Directors.byName("Clint Eastwood")?.id)
        assertEquals("act-eastwood", Actors.byName("Clint Eastwood")?.id)
    }

    @Test fun anActorsFilmsAreAskedOfTheCastNotTheCrew() {
        val q = Directors.credited(Actors.byName("Al Pacino")!!)
        assertEquals("movie", q.type)
        assertTrue(q.anyOf.single().all { it.field == "actor" && it.op == "is" })
        assertEquals(listOf("Al Pacino"), q.anyOf.single().map { (it.value as JsonPrimitive).content })
        assertTrue("a director is still asked of the crew", Directors.credited(Directors.byName("Martin Scorsese")!!).anyOf.single().all { it.field == "director" })
    }

    @Test fun theDemoLibraryHasItsOwnActors() = runTest {
        val demo = DemoCatalog(latencyMs = 0)
        val roads = Actors.roads(demo)
        assertTrue(roads.map { it.saga.name }.containsAll(listOf("Mara Ellison", "Tomas Vey", "June Okafor")))
        val ellison = Actors.road(demo, Actors.byName("Mara Ellison", demo.actors())!!)
        assertEquals("the one film the server lacks", "First Signal", ellison.stops.single { !it.owned }.title.title)
        assertTrue("a film the table leaves out joins from the cast list", ellison.stops.any { it.title.title == "Northbound" && it.owned })
        assertEquals(ellison.stops.map { it.title.year }, ellison.stops.map { it.title.year }.sorted())
        assertEquals(demo.actors().first { it.name == "Tomas Vey" }, demo.roadOf("act-vey"))
        assertFalse(roads.any { it.owned == 0 })
    }

    @Test fun bestPictureHoldsEveryWinnerOnce() {
        val bp = Awards.bestPicture
        assertTrue(bp.award && !bp.person && Awards.isAward(bp.id))
        assertEquals("98 ceremonies to March 2026", 98, bp.titles.size)
        assertEquals(bp.titles.size, bp.titles.map { it.title to it.year }.toSet().size)
        assertEquals("oldest first", bp.titles.map { it.year }, bp.titles.map { it.year }.sorted())
        assertEquals("Wings", bp.titles.first().title)
        assertEquals("One Battle After Another", bp.titles.last().title)
        assertEquals(10, bp.titles.map { it.chapter }.distinct().size)
        assertTrue(bp.titles.none { it.series })
        for ((t, y) in listOf("Casablanca" to 1942, "The Godfather" to 1972, "Titanic" to 1997, "Parasite" to 2019, "Oppenheimer" to 2023, "Anora" to 2024))
            assertTrue(t, bp.titles.any { it.title == t && it.year == y })
    }

    @Test fun aLongRoadIsAskedInParts() {
        val asked = Sagas.queries(Awards.bestPicture)
        assertTrue("a hundred names do not ride in one question", asked.size >= 2)
        assertTrue(asked.all { it.type == "movie" && it.anyOf.single().size <= Sagas.MAX_RULES })
        val names = asked.flatMap { it.anyOf.single() }.filter { it.op == "is" }.map { (it.value as JsonPrimitive).content }
        assertTrue(names.containsAll(listOf("Wings", "Casablanca", "Anora", "The Godfather: Part II")))
        // A short road is still one question.
        assertEquals(1, Sagas.queries(Sagas.all.first { it.id == "bond" }).size)
    }

    @Test fun theEmmysNameEachWinningSeriesOnce() {
        for (e in listOf(Awards.emmyDrama, Awards.emmyComedy)) {
            assertTrue(e.award && e.titles.all { it.series })
            assertEquals(e.titles.size, e.titles.map { it.title }.toSet().size)
            assertTrue(e.titles.size >= 30)
            assertEquals(6, e.titles.map { it.chapter }.distinct().size)
        }
        assertEquals("The Pitt", Awards.emmyDrama.titles.last().title)
        assertTrue(Awards.emmyDrama.titles.any { it.title == "The Sopranos" } && Awards.emmyComedy.titles.any { it.title == "Frasier" })
    }

    @Test fun theDemoLibraryHasItsOwnPrizes() = runTest {
        val demo = DemoCatalog(latencyMs = 0)
        val bp = demo.roadOf(Awards.BEST_PICTURE)!!
        assertTrue(bp.award)
        val road = Sagas.road(demo, bp)
        assertEquals("The Glass Sea", road.stops.single { !it.owned }.title.title)
        assertTrue(road.owned >= 6)
        assertTrue(Sagas.road(demo, demo.roadOf(Awards.EMMY_DRAMA)!!).owned >= 2)
    }

    @Test fun theBestOfListsRankByScoreAcrossTheServer() {
        val films = MicroGenres.available(MOVIES, emptyList()).first()
        assertEquals("the best lists lead the films' rows", MicroGenres.BEST, films.title)
        assertEquals(MicroGenres.BEST, MicroGenres.available(SERIES, emptyList()).first().title)
        val top = films.items.first()
        assertEquals("Best Films of All Time", top.title)
        assertEquals("rating_rt_critic", top.sort)
        assertTrue(top.all.any { it.field == "rating_rt_critic" && it.op == "gte" && (it.value as JsonPrimitive).content == "${MicroGenres.TOP_FILM_CRITICS}" })
        assertTrue(top.all.any { it.field == "rating_imdb" && (it.value as JsonPrimitive).content == "${MicroGenres.TOP_FILM_IMDB}" })
        val comedy = films.items.first { it.title == "Best Comedies" }
        assertEquals(listOf("Comedy"), comedy.genres)
        assertTrue(comedy.all.any { it.field == "genre" } && comedy.all.any { it.field == "rating_rt_critic" } && comedy.all.any { it.field == "rating_imdb" })
        assertTrue("action, horror and the rest", films.items.map { it.title }.containsAll(listOf("Best Action Films", "Best Horror Films", "Best Dramas", "Best Sci-Fi Films", "Best Documentaries")))
        val series = MicroGenres.available(SERIES, emptyList()).first()
        assertEquals("Best Series of All Time", series.items.first().title)
        assertTrue(series.items.all { it.sort == "rating_imdb" && it.all.any { r -> r.field == "rating_imdb" } && it.all.none { r -> r.field == "rating_rt_critic" } })
        // A list in another language names it, so it is not narrowed to English titles.
        assertTrue(films.items.first { it.title == "Best Foreign-Language Films" }.all.any { it.field == "original_language" && it.op == "is_not" })
        // A server with no Western genre shows no Best Westerns.
        assertTrue(MicroGenres.available(MOVIES, listOf("Comedy", "Drama")).first().items.none { it.title == "Best Westerns" })
        assertEquals("ids are unique across both kinds", MicroGenres.sections.flatMap { it.items }.size, MicroGenres.sections.flatMap { it.items }.map { it.id }.toSet().size)
    }
}
