package app.aurora.silo.lounge

import app.aurora.silo.HistoryWatch
import app.aurora.silo.Item
import app.aurora.silo.UserState
import app.aurora.silo.discover.Saga
import app.aurora.silo.discover.SagaRoad
import app.aurora.silo.discover.SagaStop
import app.aurora.silo.discover.SagaTitle
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestsTest {
    private val utc = TimeZone.of("UTC")
    private fun film(id: String, year: Int = 2015, runtime: Int = 100, genres: List<String> = listOf("Drama"), lang: String = "en", imdb: Double = 7.0, played: Boolean = false) =
        Item(id, type = "movie", title = id, year = year, runtime = runtime, genres = genres, originalLanguage = lang, ratingImdb = imdb, userState = UserState(played = played))
    private fun series(id: String, played: Boolean = false, watched: Int? = null, status: String? = null) =
        Item(id, type = "series", title = id, year = 2020, genres = listOf("Crime"), showStatus = status, userState = UserState(played = played, watchedCount = watched, unplayedCount = watched?.let { 10 - it }))
    private fun Item.at(iso: String, completed: Boolean = true) = copy(watch = HistoryWatch(id, iso, 0.0, completed))

    /** A shelf with plenty of everything: every decade, short and long films, genres, languages, scores. */
    private fun shelf(): List<Item> = buildList {
        (0 until 8).forEach { add(film("old$it", year = 1950 + it * 3, genres = listOf("Western"))) }
        (0 until 8).forEach { add(film("e$it", year = 1981 + it, runtime = 85, genres = listOf("Comedy"))) }
        (0 until 8).forEach { add(film("n$it", year = 1991 + it, runtime = 170, genres = listOf("Crime"), imdb = 8.4)) }
        (0 until 8).forEach { add(film("z$it", year = 2001 + it, genres = listOf("Horror"), imdb = 5.1)) }
        (0 until 8).forEach { add(film("t$it", year = 2011 + it, genres = listOf("Documentary"), lang = listOf("fr", "ko", "da", "it")[it % 4])) }
        (0 until 8).forEach { add(film("a$it", year = 2026, genres = listOf("Animation", "Family"))) }
        (0 until 6).forEach { add(series("s$it", status = if (it < 5) "Ended" else "Returning Series")) }
    }

    private fun road(name: String, vararg films: Item) = SagaRoad(Saga(name, name, 0xFF000000, films.map { SagaTitle(it.title, it.year ?: 2000) }), films.map { SagaStop(SagaTitle(it.title, it.year ?: 2000), it) })

    // ---- ISO weeks

    @Test fun aWeekRunsFromMondayToSundayAndYearsEndInsideOne() {
        assertEquals(IsoWeek(2026, 53), IsoWeek.of(LocalDate(2027, 1, 1)))      // a Friday: still the last week of 2026
        assertEquals(IsoWeek(2026, 53), IsoWeek.of(LocalDate(2026, 12, 28)))
        assertEquals(IsoWeek(2027, 1), IsoWeek.of(LocalDate(2027, 1, 4)))
        assertEquals(IsoWeek(2025, 1), IsoWeek.of(LocalDate(2024, 12, 30)))      // a Monday in December that opens the next year's first week
        assertEquals(IsoWeek(2021, 52), IsoWeek.of(LocalDate(2022, 1, 2)))
        val w = IsoWeek.of(LocalDate(2027, 1, 6))
        assertEquals(LocalDate(2027, 1, 4), w.monday); assertEquals(LocalDate(2027, 1, 10), w.sunday)
        assertTrue(LocalDate(2027, 1, 10) in w); assertFalse(LocalDate(2027, 1, 11) in w)
        assertEquals("2027-W01", w.key)
        assertEquals(IsoWeek(2027, 1), IsoWeek(2026, 53).next())
        assertEquals(IsoWeek(2026, 1), IsoWeek(2025, 52).next())
        assertEquals(w, IsoWeek.parse("2027-W01"))
        assertNull("2025 has no week 53", IsoWeek.parse("2025-W53"))
        assertNull(IsoWeek.parse("last week"))
    }

    // ---- The draw

    @Test fun thePoolHoldsAtLeastTwentyFourQuestsAndChildrenHaveTheirOwn() {
        assertTrue("${Quests.poolSize(false)}", Quests.poolSize(false) >= 24)
        assertTrue("${Quests.poolSize(true)}", Quests.poolSize(true) >= 10)
    }

    @Test fun everyProfileDrawsTheSameThreeInAWeekAndAnotherWeekDrawsOthers() {
        val week = IsoWeek(2027, 2)
        val alex = QuestFacts(shelf(), history = listOf(film("old1").at("2026-03-01T20:00:00Z")))
        val sam = QuestFacts(shelf().map { if (it.id.startsWith("n")) it.copy(userState = UserState(played = true)) else it }, history = emptyList())
        val a = Quests.draw(alex, week)
        assertEquals(3, a.size)
        assertEquals("what one has watched changes nothing about the draw", a, Quests.draw(sam, week))
        val others = (3..12).map { Quests.draw(alex, IsoWeek(2027, it)) }
        assertTrue("weeks differ", others.toSet().size >= 6)
        assertTrue("three different quests each week", others.all { it.toSet().size == 3 })
    }

    @Test fun aQuestIsDrawnOnlyWhenTheShelfHoldsFiveTitlesForIt() {
        // Four westerns from before 1970 and nothing else old: neither the western nor the old film may be asked for.
        val small = (0 until 4).map { film("w$it", year = 1960, genres = listOf("Western")) } + (0 until 30).map { film("m$it", year = 2015, genres = listOf("Drama")) }
        (1..52).forEach { w ->
            val ids = Quests.draw(QuestFacts(small, emptyList()), IsoWeek(2027, w))
            assertFalse("week $w: $ids", "genre-western" in ids || "before-1970" in ids || "before-1980" in ids || "finish-series" in ids)
        }
        assertEquals("an empty shelf asks for nothing", emptyList<String>(), Quests.draw(QuestFacts(emptyList(), emptyList()), IsoWeek(2027, 1)))
    }

    @Test fun oneQuestOfAKindWhileTheShelfAllowsIt() {
        (1..30).forEach { w ->
            val week = Quests.week(QuestFacts(shelf(), emptyList()), IsoWeek(2027, w).monday, utc)
            assertEquals(3, week.quests.size)
            assertEquals("week $w: ${week.quests.map { it.id }}", 3, week.quests.map { it.id.substringBefore('-') }.toSet().size.coerceAtLeast(week.quests.map { it.id }.toSet().size))
        }
    }

    @Test fun childrenGetNoScoresAndNothingBoundToAnAge() {
        val kids = QuestFacts(shelf(), emptyList(), kids = true)
        val seen = (1..52).flatMap { Quests.draw(kids, IsoWeek(2027, it)) }.toSet()
        assertTrue("$seen", seen.none { it in setOf("imdb-8", "critics-90", "underdog", "genre-horror", "genre-war", "genre-crime", "over-150", "weekend-double") })
        assertTrue("children are asked for something: $seen", seen.size >= 5)
    }

    // ---- Progress

    private fun weekOf(ids: String, f: QuestFacts, day: LocalDate, zone: TimeZone = utc) = Quests.week(f, day, zone, saved = IsoWeek.of(day).key + ":" + ids)

    @Test fun aPlayOfThisWeekTicksAQuestAndLastWeeksDoesNot() {
        val day = LocalDate(2027, 1, 6) // Wednesday of the week from 4 to 10 January
        val none = weekOf("before-1970,under-90,genre-horror", QuestFacts(shelf(), emptyList()), day)
        assertEquals(listOf(0, 0, 0), none.quests.map { it.have })
        assertTrue("each offers titles that would complete it", none.quests.all { it.picks.size >= 5 })
        assertTrue(none.quests[0].picks.all { (it.year ?: 9999) < 1970 })
        assertTrue(none.quests[1].picks.all { (it.runtime ?: 999) < 90 })

        val plays = listOf(film("old2", year = 1956).at("2027-01-05T20:00:00Z"), film("e1", runtime = 85).at("2027-01-03T21:00:00Z"), film("z1", genres = listOf("Horror")).at("2027-01-06T22:00:00Z", completed = false))
        val week = weekOf("before-1970,under-90,genre-horror", QuestFacts(shelf(), plays), day)
        assertEquals("Monday's old film counts; Sunday's short film was last week; the horror film was not finished", listOf(true, false, false), week.quests.map { it.done })
        assertEquals("old2", week.quests[0].by.single().id)
        assertEquals("Done", week.quests[0].count); assertEquals("0 of 1", week.quests[1].count)
        assertEquals(1, week.done); assertFalse(week.stamped)
        assertEquals("1 of 3 done this week", Quests.line(week, ""))
    }

    @Test fun theWeekFollowsTheDevicesClock() {
        // 23:30 on Sunday 3 January in New York is already Monday in UTC.
        val play = film("old2", year = 1956).at("2027-01-04T04:30:00Z")
        val f = QuestFacts(shelf(), listOf(play))
        assertTrue(weekOf("before-1970,under-90,genre-horror", f, LocalDate(2027, 1, 4), utc).quests[0].done)
        assertFalse("in New York the play belongs to the week before", weekOf("before-1970,under-90,genre-horror", f, LocalDate(2027, 1, 4), TimeZone.of("America/New_York")).quests[0].done)
        assertTrue(weekOf("before-1970,under-90,genre-horror", f, LocalDate(2027, 1, 3), TimeZone.of("America/New_York")).quests[0].done)
    }

    @Test fun twoFilmsFromOneSagaNeedTheSameSaga() {
        val a = (1..3).map { film("a$it") }; val b = (1..3).map { film("b$it") }
        val sagas = listOf(road("Alpha", *a.toTypedArray()), road("Beta", *b.toTypedArray()))
        val day = LocalDate(2027, 1, 6)
        fun week(vararg plays: Item) = weekOf("saga-two,under-90,genre-horror", QuestFacts(shelf() + a + b, plays.toList(), sagas = sagas), day).quests[0]
        assertEquals(0, week().have)
        assertEquals("one from each saga is one", 1, week(a[0].at("2027-01-04T20:00:00Z"), b[0].at("2027-01-05T20:00:00Z")).have)
        val begun = week(a[0].at("2027-01-04T20:00:00Z"))
        assertEquals("the saga already begun is offered first", listOf("a2", "a3"), begun.picks.take(2).map { it.id })
        assertTrue(week(b[0].at("2027-01-04T20:00:00Z"), b[2].at("2027-01-05T20:00:00Z")).done)
    }

    @Test fun aDirectorIsNewUntilSomethingOfTheirsWasWatchedBeforeThisWeek() {
        val known = (1..3).map { film("k$it", played = it == 1) }; val fresh = (1..3).map { film("f$it") }
        val directors = listOf(road("Known", *known.toTypedArray()), road("Fresh", *fresh.toTypedArray()))
        val day = LocalDate(2027, 1, 6)
        fun week(vararg plays: Item) = weekOf("new-director,under-90,genre-horror", QuestFacts(shelf() + known + fresh, plays.toList(), directors = directors), day).quests[0]
        assertEquals("only the films of the director never watched are offered", setOf("f1", "f2", "f3"), week(known[0].at("2026-11-01T20:00:00Z")).picks.map { it.id }.toSet())
        assertFalse(week(known[0].at("2026-11-01T20:00:00Z"), known[1].at("2027-01-05T20:00:00Z")).done)
        assertTrue(week(known[0].at("2026-11-01T20:00:00Z"), fresh[1].copy(userState = UserState(played = true)).at("2027-01-05T20:00:00Z")).done)
    }

    @Test fun aLanguageIsNewUntilItWasHeardBeforeThisWeek() {
        val day = LocalDate(2027, 1, 6)
        fun week(vararg plays: Item) = weekOf("new-language,under-90,genre-horror", QuestFacts(shelf(), plays.toList()), day).quests[0]
        val french = film("t0", lang = "fr"); val korean = film("t1", lang = "ko")
        assertTrue("never seen a French film: this week's counts", week(french.at("2027-01-05T20:00:00Z")).done)
        assertFalse("French was heard last year", week(film("t4", lang = "fr").at("2026-05-01T20:00:00Z"), french.at("2027-01-05T20:00:00Z")).done)
        val open = week(film("t4", lang = "fr").at("2026-05-01T20:00:00Z"), film("e0").at("2026-05-02T20:00:00Z"))
        assertTrue("French and English are known, so neither is offered: ${open.picks.map { it.originalLanguage }}", open.picks.isNotEmpty() && open.picks.none { it.originalLanguage in setOf("fr", "en") })
        assertTrue(week(film("t4", lang = "fr").at("2026-05-01T20:00:00Z"), korean.at("2027-01-07T20:00:00Z")).done)
    }

    @Test fun habitsCountDaysAndKinds() {
        val day = LocalDate(2027, 1, 8)
        val f = { plays: List<Item> -> weekOf("three-days,film-and-series,finish-series", QuestFacts(shelf(), plays), day) }
        val w = f(listOf(film("e1").at("2027-01-04T20:00:00Z"), film("e2").at("2027-01-04T22:00:00Z"), film("e3").at("2027-01-06T20:00:00Z"), series("s1", played = true).at("2027-01-07T20:00:00Z")))
        assertEquals("two plays on Monday are one day", listOf(3, 2, 1), w.quests.map { it.have })
        assertTrue(w.stamped)
        assertEquals("This week is stamped", Quests.line(w, ""))
        assertEquals("This week is stamped. 3 weeks running", Quests.line(w, "2026-W52,2026-W53"))
        val open = f(listOf(film("e1").at("2027-01-04T20:00:00Z")))
        assertEquals(listOf(1, 1, 0), open.quests.map { it.have })
        assertTrue("with a film watched, a series is what is missing", open.quests[1].picks.all { it.isSeries })
    }

    @Test fun aSeriesInProgressIsOfferedForFinishing() {
        val mine = shelf() + series("half", watched = 8) + series("begun", watched = 1)
        val q = weekOf("finish-series,under-90,genre-horror", QuestFacts(mine, emptyList()), LocalDate(2027, 1, 6)).quests[0]
        assertEquals("the one nearest its end comes first", listOf("half", "begun"), q.picks.map { it.id })
    }

    // ---- The week's three stay the week's three

    @Test fun theThreeOfAWeekStandWhenTheShelfGrows() {
        val day = LocalDate(2027, 2, 3)
        val first = Quests.week(QuestFacts(shelf(), emptyList()), day, utc)
        val more = shelf() + (0 until 9).map { film("war$it", genres = listOf("War")) } + (0 until 9).map { film("rom$it", genres = listOf("Romance")) }
        assertEquals(first.quests.map { it.id }, Quests.week(QuestFacts(more, emptyList()), day, utc, first.saved).quests.map { it.id })
        assertEquals("another week's line is not followed", Quests.draw(QuestFacts(more, emptyList()), IsoWeek.of(LocalDate(2027, 2, 10))),
            Quests.week(QuestFacts(more, emptyList()), LocalDate(2027, 2, 10), utc, first.saved).quests.map { it.id })
        assertEquals("a line that names a quest the shelf cannot answer draws afresh", 3, Quests.week(QuestFacts(shelf(), emptyList()), day, utc, IsoWeek.of(day).key + ":genre-war,nothing,under-90").quests.size)
    }

    // ---- Stamps

    @Test fun stampsAreCountedAndTheirRunsCrossTheYear() {
        var book = ""
        listOf(IsoWeek(2026, 50), IsoWeek(2026, 52), IsoWeek(2026, 53), IsoWeek(2027, 1), IsoWeek(2027, 1), IsoWeek(2027, 4)).forEach { book = QuestBook.add(book, it) }
        assertEquals("2026-W50,2026-W52,2026-W53,2027-W01,2027-W04", book)
        assertEquals(5, QuestBook.count(book))
        assertEquals("weeks 52, 53 and 1 run on", 3, QuestBook.longestRun(book))
        assertEquals(1, QuestBook.currentRun(book, IsoWeek(2027, 4)))
        assertEquals("last week's stamp keeps the run alive while this week is open", 1, QuestBook.currentRun(book, IsoWeek(2027, 5)))
        assertEquals(0, QuestBook.currentRun(book, IsoWeek(2027, 6)))
        assertEquals(3, QuestBook.currentRun("2026-W52,2026-W53,2027-W01", IsoWeek(2027, 2)))
        assertEquals(0, QuestBook.count("")); assertEquals(0, QuestBook.longestRun("rubbish,2025-W53"))
        assertEquals("5 stamps. Longest run: 3 weeks.", Quests.stampLine(book))
        assertEquals("No stamps yet. Three of three stamps the week.", Quests.stampLine(""))
        assertNotEquals(Quests.line(null, ""), "")
    }
}
