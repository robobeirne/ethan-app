package app.aurora.silo.lounge

import app.aurora.silo.HistoryWatch
import app.aurora.silo.Item
import app.aurora.silo.discover.Saga
import app.aurora.silo.discover.SagaRoad
import app.aurora.silo.discover.SagaStop
import app.aurora.silo.discover.SagaTitle
import app.aurora.silo.UserState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlinx.datetime.TimeZone

class LoungeTest {
    private val utc = TimeZone.of("UTC")
    private fun film(id: String, title: String = id, genres: List<String> = listOf("Drama"), tmdb: Double? = 7.0, year: Int = 2015, runtime: Int = 100,
                     country: String = "US", lang: String = "en") =
        Item(id, type = "movie", title = title, genres = genres, ratingTmdb = tmdb, year = year, runtime = runtime, countries = listOf(country), originalLanguage = lang, posterUrl = "/$id.jpg")
    private fun Item.at(iso: String, seconds: Double = 0.0) = copy(watch = HistoryWatch(id, iso, seconds, true))
    private fun series(id: String) = Item(id, type = "series", title = id, genres = listOf("Crime"), year = 2020, posterUrl = "/$id.jpg")

    // ---- Advent

    @Test fun theCalendarHangsInDecemberOnly() {
        assertTrue(Advent.inSeason(LocalDate(2026, 12, 1)))
        assertFalse(Advent.inSeason(LocalDate(2026, 11, 30)))
        assertEquals(9, Advent.openUpTo(LocalDate(2026, 12, 9)))
        assertEquals(24, Advent.openUpTo(LocalDate(2026, 12, 28)))
        assertEquals(0, Advent.openUpTo(LocalDate(2027, 1, 2)))
    }

    @Test fun theBestFestiveFilmWaitsBehindDoor24() {
        val festive = listOf(film("elf", "Elf", tmdb = 7.0), film("wonderful", "It's a Wonderful Life", tmdb = 8.3), film("grinch", "The Grinch", tmdb = 6.8))
        val fill = (1..30).map { film("f$it") }
        val doors = Advent.doors(festive, fill, seed = 2026)
        assertEquals(24, doors.size)
        assertEquals((1..24).toList(), doors.map { it.day })
        assertEquals("wonderful", doors.last().item?.id)
        // The other festive films take odd days, late in the month first.
        assertEquals(setOf(23, 21), doors.filter { it.item?.id in setOf("elf", "grinch") }.map { it.day }.toSet())
        assertTrue("every door has a film", doors.all { it.item != null })
        assertEquals("no film hangs twice", 24, doors.mapNotNull { it.item?.id }.toSet().size)
    }

    @Test fun theSameSeedHangsTheSameCalendar() {
        val festive = (1..12).map { film("x$it", "Christmas $it", tmdb = it.toDouble()) }
        val fill = (1..30).map { film("f$it") }
        assertEquals(Advent.doors(festive, fill, 7).map { it.item?.id }, Advent.doors(festive, fill, 7).map { it.item?.id })
        assertFalse(Advent.doors(festive, fill, 7).map { it.item?.id } == Advent.doors(festive, fill, 8).map { it.item?.id })
    }

    @Test fun aSmallLibraryLeavesDoorsEmptyAndAFestiveFillIsNotHungTwice() {
        val elf = film("elf", "Elf")
        val doors = Advent.doors(listOf(elf), listOf(elf, film("a"), film("b")), 1)
        assertEquals(3, doors.count { it.item != null })
        assertEquals(1, doors.count { it.item?.id == "elf" })
        assertEquals(listOf("a", "b"), doors.take(2).map { it.item?.id })
    }

    @Test fun openedDoorsAreKeptPerYear() {
        val saved = Advent.save(setOf(3, 1, 2), 2026)
        assertEquals("2026:1,2,3", saved)
        assertEquals(setOf(1, 2, 3), Advent.opened(saved, 2026))
        assertEquals(emptySet<Int>(), Advent.opened(saved, 2027))
        assertEquals(emptySet<Int>(), Advent.opened("", 2026))
        assertEquals(setOf(4), Advent.opened("2026:4,99,x", 2026))
    }

    @Test fun festiveGoesByName() {
        assertTrue(Advent.isFestive(film("a", "The Muppet Christmas Carol")))
        assertTrue(Advent.isFestive(film("b", "Die Hard")))
        assertFalse(Advent.isFestive(film("c", "Die Hard with a Vengeance")))
        assertFalse(Advent.isFestive(film("d", "Heat")))
        assertEquals("movie", Advent.query().type)
        assertTrue(Advent.query().anyOf.single().size > 20)
    }

    // ---- Bracket

    @Test fun eightFilmsPlayDownToOne() {
        val seeds = (1..8).map { film("f$it") }
        var b = Bracket(seeds)
        assertEquals(7, b.matches)
        assertEquals("Round one, match 1 of 4", b.round)
        assertEquals("f1" to "f2", b.pair!!.let { it.first.id to it.second.id })
        b = b.pick(true).pick(false).pick(true).pick(false) // f1, f4, f5, f8 go through
        assertEquals("Semi-final 1 of 2", b.round)
        assertEquals("f1" to "f4", b.pair!!.let { it.first.id to it.second.id })
        assertEquals(setOf("f2", "f3", "f6", "f7"), b.out)
        b = b.pick(false) // f4
        assertEquals("Semi-final 2 of 2", b.round)
        assertEquals("f5" to "f8", b.pair!!.let { it.first.id to it.second.id })
        b = b.pick(true) // f5
        assertEquals("The Final", b.round)
        assertEquals("f4" to "f5", b.pair!!.let { it.first.id to it.second.id })
        assertNull(b.champion)
        b = b.pick(false)
        assertEquals("f5", b.champion?.id)
        assertNull(b.pair)
        assertEquals("Winner", b.round)
        assertEquals(7, b.out.size)
        assertFalse("f5" in b.out)
        // A pick after the final changes nothing; undo plays the final again.
        assertEquals(b, b.pick(true))
        assertEquals("The Final", b.undo().round)
    }

    @Test fun fourFilmsStartAtTheSemiFinals() {
        val b = Bracket((1..4).map { film("f$it") })
        assertEquals("Semi-final 1 of 2", b.round)
        assertEquals("f3", b.pick(true).pick(true).pick(false).champion?.id)
    }

    @Test fun theDrawSpreadsGenres() {
        val ranked = (1..10).map { film("d$it", genres = listOf("Drama")) } + listOf("Comedy", "Horror", "Action", "Family", "Western", "Romance", "Crime").map { film(it, genres = listOf(it)) }
        val b = Bracket.draw(ranked, seed = 3)!!
        assertEquals(8, b.seeds.size)
        assertEquals(8, b.seeds.map { it.id }.toSet().size)
        // Eight genres are on offer: each appears once before a second drama gets in.
        assertEquals(8, b.seeds.map { it.genres.first() }.toSet().size)
        assertEquals(b.seeds.map { it.id }, Bracket.draw(ranked, seed = 3)!!.seeds.map { it.id })
    }

    @Test fun aSmallLibraryDrawsFourOrNothing() {
        assertEquals(4, Bracket.draw((1..6).map { film("f$it") }, 1)!!.seeds.size)
        assertNull(Bracket.draw((1..3).map { film("f$it") }, 1))
    }

    // ---- Year review

    private val year = listOf(
        film("jan", genres = listOf("Drama", "Crime"), year = 1994, runtime = 142, tmdb = 8.7).at("2026-01-03T20:00:00Z"),
        film("mar1", genres = listOf("Comedy"), year = 1999, runtime = 90, country = "GB").at("2026-03-14T19:00:00Z", 5400.0),
        film("mar2", genres = listOf("Drama"), year = 2019, runtime = 200, country = "KR", lang = "ko").at("2026-03-14T23:30:00Z"),
        series("show").at("2026-03-15T21:00:00Z", 3000.0),
        film("dec", genres = listOf("Drama"), year = 1995).at("2026-12-05T18:00:00Z"),
        film("last-year").at("2025-12-31T22:00:00Z"),
        film("no-time"),
    )

    @Test fun aYearInNumbers() {
        val r = YearReview.build(year, 2026, utc)
        assertEquals(5, r.titles); assertEquals(4, r.films); assertEquals(1, r.series)
        // 142 + 90 (the play's own length) + 200 + 100 minutes of film.
        assertEquals(Math.round((142 * 60 + 5400 + 200 * 60 + 100 * 60) / 3600.0).toInt(), r.filmHours)
        assertEquals("Drama" to 3, r.genres.first())
        assertEquals(3, r.busiestMonth)
        assertEquals(3, r.months[2]); assertEquals(1, r.months[11]); assertEquals(12, r.months.size)
        assertEquals(6, r.busiestWeekday) // 3 January, 14 March and 5 December 2026 are Saturdays
        assertEquals(1990 to 3, r.decades.first())
        assertEquals("jan", r.first?.id); assertEquals("dec", r.latest?.id)
        assertEquals("mar2", r.longest?.id); assertEquals("jan", r.best?.id); assertEquals("jan", r.oldest?.id)
        assertEquals(3, r.countries)
        assertEquals(1, r.lateNights)
        assertEquals(4, r.activeDays); assertEquals(2, r.streak)
        assertEquals(LocalDate(2026, 3, 14) to 2, r.bigDay)
        assertEquals(5, r.wall.size)
        assertFalse(r.empty)
    }

    @Test fun anEmptyYearSaysSo() {
        val r = YearReview.build(year, 2024, utc)
        assertTrue(r.empty)
        assertNull(r.busiestMonth); assertNull(r.busiestWeekday); assertNull(r.first); assertNull(r.bigDay)
        assertEquals(0, r.streak)
    }

    @Test fun aPlayCountsInTheTvsOwnDay() {
        // 23:30 UTC on New Year's Eve is already 2027 in Dublin's summer-less winter? No: Dublin is UTC in winter. Use Paris.
        val late = listOf(film("nye").at("2026-12-31T23:30:00Z"))
        assertEquals(1, YearReview.build(late, 2026, utc).titles)
        assertEquals(0, YearReview.build(late, 2026, TimeZone.of("Europe/Paris")).titles)
        assertEquals(1, YearReview.build(late, 2027, TimeZone.of("Europe/Paris")).titles)
    }

    @Test fun streaksCountDaysInARow() {
        val d = LocalDate(2026, 5, 1)
        assertEquals(0, longestStreak(emptyList()))
        assertEquals(3, longestStreak(listOf(d, d.plus(1, kotlinx.datetime.DateTimeUnit.DAY), d.plus(2, kotlinx.datetime.DateTimeUnit.DAY), d.plus(5, kotlinx.datetime.DateTimeUnit.DAY), d.plus(6, kotlinx.datetime.DateTimeUnit.DAY))))
    }

    // ---- Badges

    @Test fun badgesCountWhatWasWatched() {
        val road = { watched: Int, owned: Int ->
            val t = (1..owned).map { SagaTitle("t$it", 2000 + it) }
            SagaRoad(Saga("s$watched$owned", "S", 0xFF000000, t), t.mapIndexed { i, x -> SagaStop(x, Item("i$i", title = x.title, userState = UserState(played = i < watched))) })
        }
        val b = Badges.all(BadgeFacts(year, ratings = 10, roads = listOf(road(2, 2), road(1, 3), road(0, 4)), doors = 6, nights = 5), utc).associateBy { it.id }
        assertEquals(17, b.size)
        assertTrue(b.getValue("first").earned)
        assertEquals(7, b.getValue("regular").have); assertEquals("7 of 25", b.getValue("regular").count)
        assertFalse(b.getValue("century").earned)
        assertEquals(1, b.getValue("series").have)
        assertEquals(3, b.getValue("genres").have)
        assertEquals(3, b.getValue("decades").have)
        assertEquals(3, b.getValue("world").have)
        assertEquals(1, b.getValue("subtitles").have)
        assertEquals(2, b.getValue("marathon").have)
        assertEquals(2, b.getValue("streak").have)
        assertEquals(1, b.getValue("owl").have)
        assertTrue(b.getValue("critic").earned); assertNull(b.getValue("critic").count)
        assertEquals(2, b.getValue("pathfinder").have)
        assertTrue(b.getValue("saga").earned)
        assertTrue(b.getValue("host").earned)
        assertEquals(0.5f, b.getValue("advent").progress, 0.001f)
        assertNotNull(b.getValue("advent").count)
        assertTrue("progress never passes full", b.values.all { it.progress in 0f..1f })
    }
}
