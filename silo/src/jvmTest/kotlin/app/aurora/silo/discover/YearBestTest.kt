package app.aurora.silo.discover

import app.aurora.silo.DemoCatalog
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YearBestTest {
    private val years = (YearBest.LAST downTo YearBest.FIRST).toList()

    @Test fun everyYearFrom2020HasItsFilmsAndItsSeries() {
        assertEquals("2026 back to 2020", listOf(2026, 2025, 2024, 2023, 2022, 2021, 2020), years)
        assertEquals("films, newest year first", years.map { YearBest.filmsId(it) }, YearBest.films.map { it.id })
        assertEquals("series, newest year first", years.map { YearBest.seriesId(it) }, YearBest.series.map { it.id })
        assertEquals(years.map { "Best Films of $it" }, YearBest.films.map { it.name })
        assertEquals(years.map { "Best Series of $it" }, YearBest.series.map { it.name })
        assertEquals(14, YearBest.all.map { it.id }.toSet().size)
    }

    @Test fun everyListIsWellFormed() {
        for (l in YearBest.all) {
            assertTrue("${l.id} is a year's best and nothing else", l.best && l.pick && !l.award && !l.person && YearBest.isYearBest(l.id))
            assertEquals("${l.name} holds 25", 25, l.titles.size)
            val names = l.titles.map { Sagas.norm(it.title) to it.year }
            assertEquals("${l.name} names no title twice", names.size, names.toSet().size)
            assertEquals("${l.name} runs ten to a chapter", listOf(YearBest.TOP_TEN, YearBest.NEXT_TEN, YearBest.THE_REST), l.titles.map { it.chapter }.distinct())
            assertEquals(10, l.titles.count { it.chapter == YearBest.TOP_TEN })
            assertTrue("${l.name} has no story order", !l.hasStoryOrder && l.terms.isEmpty())
            assertEquals("the road keeps the tally's order", l.titles, l.route(false))
        }
        for ((i, y) in years.withIndex()) {
            val films = YearBest.films[i]
            assertTrue("$y: films only", films.titles.none { it.series })
            // A film stands under TMDB's release year: a festival showing a year earlier, or, as with Nomadland, a wide release a year later.
            assertTrue("$y: films are of that year or one beside it: ${films.titles.filter { it.year !in y - 1..y + 1 }}", films.titles.all { it.year in y - 1..y + 1 })
            val series = YearBest.series[i]
            assertTrue("$y: series only", series.titles.all { it.series })
            assertTrue("$y: a series first aired in or before its year", series.titles.all { it.year <= y })
        }
        // One route serves every road: no id sits in two tables.
        val every = Sagas.all + Directors.all + Actors.all + Awards.all + YearBest.all
        assertEquals(every.size, every.map { it.id }.toSet().size)
        assertTrue((Sagas.all + Directors.all + Actors.all + Awards.all).none { YearBest.isYearBest(it.id) })
    }

    @Test fun theTitlesAViewerWouldExpectAreThere() {
        fun films(y: Int) = YearBest.byId(YearBest.filmsId(y))!!.titles.map { it.title }
        fun series(y: Int) = YearBest.byId(YearBest.seriesId(y))!!.titles.map { it.title }
        assertTrue(films(2025).toString(), "One Battle After Another" in films(2025) && "Sinners" in films(2025))
        assertTrue(films(2024).toString(), "Anora" in films(2024))
        assertTrue(films(2023).toString(), "Oppenheimer" in films(2023))
        assertTrue(films(2020).toString(), "Nomadland" in films(2020))
        assertTrue(series(2023).toString(), "Succession" in series(2023) && "The Bear" in series(2023))
        assertTrue(series(2022).toString(), "Severance" in series(2022))
        assertTrue(series(2025).toString(), "The Pitt" in series(2025))
        // A returning series stands in each year a season made the lists, under the year it first aired.
        assertEquals(2018, YearBest.byId(YearBest.seriesId(2021))!!.titles.first { it.title == "Succession" }.year)
        assertEquals(2018, YearBest.byId(YearBest.seriesId(2023))!!.titles.first { it.title == "Succession" }.year)
    }

    @Test fun aListIsOneQuestionOfExactNames() {
        for (l in YearBest.all) {
            val asked = Sagas.queries(l)
            assertEquals("${l.name}: 25 names fit one question", 1, asked.size)
            val q = asked.single()
            assertEquals(if (l.titles.first().series) "series" else "movie", q.type)
            assertTrue(q.anyOf.single().all { it.field == "title" && it.op in setOf("is", "contains") })
            assertTrue("every title is asked by name", l.titles.all { t -> q.anyOf.single().any { it.op == "is" && it.value.toString().trim('"') == t.title } })
        }
    }

    @Test fun theDemoLibraryHasItsOwnYears() = runTest {
        val demo = DemoCatalog(latencyMs = 0)
        val lists = demo.bestOfYears()
        assertTrue("the demo has years of both kinds: ${lists.map { it.id }}", lists.any { it.titles.all { t -> t.series } } && lists.any { it.titles.none { t -> t.series } })
        assertTrue(lists.all { it.best && YearBest.isYearBest(it.id) })
        assertEquals("newest year first", lists.map { it.id.takeLast(4).toInt() }, lists.map { it.id.takeLast(4).toInt() }.sortedDescending())
        val first = lists.first { it.titles.none { t -> t.series } }
        val road = Sagas.road(demo, first)
        assertEquals("one title of each year is not on the server", 1, road.stops.count { !it.owned })
        assertTrue("the rest are", road.owned == first.titles.size - 1 && road.owned >= 2)
        assertEquals("the road keeps the list's order", first.titles.map { it.title }, road.stops.map { it.title.title })
        assertEquals(first, demo.roadOf(first.id))
        assertNotNull(DemoCatalog(latencyMs = 0).roadOf(Awards.BEST_PICTURE))
        assertFalse(lists.any { it.award })
    }
}
