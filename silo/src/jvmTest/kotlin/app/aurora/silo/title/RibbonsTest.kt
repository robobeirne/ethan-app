package app.aurora.silo.title

import app.aurora.silo.CalendarDay
import app.aurora.silo.CalendarEvent
import app.aurora.silo.DemoCatalog
import app.aurora.silo.Item
import app.aurora.silo.UpcomingEvent
import app.aurora.silo.UserData
import app.aurora.silo.UserState
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class RibbonsTest {
    private val today = LocalDate(2027, 1, 5)
    private fun series(status: String? = "returning", aired: String? = null, left: Int? = null, next: UpcomingEvent? = null) =
        Item("s", "series", "A Series", showStatus = status, lastAirDate = aired, userState = UserState(unplayedCount = left), upcomingEvent = next)
    private fun text(i: Item, next: UpcomingEvent? = i.upcomingEvent) = Ribbons.of(i, today, next)?.text

    @Test fun aNewEpisodeIsOneOfTheLastSevenDaysStillToWatch() {
        assertEquals("New episode", text(series(aired = "2027-01-05", left = 1)))
        assertEquals("New episode", text(series(aired = "2026-12-29", left = 4)))
        assertNull(text(series(aired = "2026-12-28", left = 4)))
        // Watched already, or Silo sent no count: nothing is claimed.
        assertNull(text(series(aired = "2027-01-04", left = 0)))
        assertNull(text(series(aired = "2027-01-04", left = null)))
        // A date in the days to come is no episode that aired.
        assertNull(text(series(aired = "2027-01-06", left = 2)))
        assertNull(text(series(aired = "soon", left = 2)))
        // The count may come in the other place Silo writes it.
        assertEquals("New episode", text(Item("s", "series", "A Series", lastAirDate = "2027-01-03", userData = UserData(unplayedCount = 2))))
        // The last episode of a series that has ended is still a new episode this week.
        assertEquals(RibbonKind.NewEpisode, Ribbons.of(series("ended", "2027-01-03", 1), today)?.kind)
    }

    @Test fun theNextAiringSaysReturnsOrStarts() {
        assertEquals("Returns 12 Jan", text(series(next = UpcomingEvent("2027-01-12", 3, 1))))
        assertEquals("Returns 12 Jan", text(series(next = UpcomingEvent("2027-01-12", 3, 4, badges = listOf("season_premiere")))))
        assertEquals("Starts 12 Jan", text(series(next = UpcomingEvent("2027-01-12", 1, 1))))
        assertEquals("Starts 2 Mar", text(series("upcoming", next = UpcomingEvent("2027-03-02T20:00:00Z", badges = listOf("series_premiere")))))
        // An episode in the middle of a season is no return.
        assertNull(text(series(next = UpcomingEvent("2027-01-12", 3, 5))))
        assertEquals("Returns today", text(series(next = UpcomingEvent("2027-01-05", 2, 1))))
        assertEquals("Returns tomorrow", text(series(next = UpcomingEvent("2027-01-06", 2, 7, badges = listOf("season_premiere")))))
        assertEquals("Returns Dec 2027", text(series(next = UpcomingEvent("2027-12-20", 2, 1))))
        // Yesterday's airing, a date nobody can read and one more than a year away say nothing.
        assertNull(text(series(next = UpcomingEvent("2027-01-04", 2, 1))))
        assertNull(text(series(next = UpcomingEvent("spring", 2, 1))))
        assertNull(text(series(next = UpcomingEvent("2029-01-04", 2, 1))))
        // A new episode to watch now comes before the one to come.
        assertEquals("New episode", text(series(aired = "2027-01-04", left = 1, next = UpcomingEvent("2027-01-11", 2, 1))))
    }

    @Test fun aSeriesThatIsOverSaysSo() {
        assertEquals("Ended", text(series("ended"))); assertEquals("Ended", text(series("Ended")))
        assertEquals("Cancelled", text(series("cancelled"))); assertEquals("Cancelled", text(series("Canceled")))
        assertEquals(RibbonKind.Cancelled, Ribbons.of(series("cancelled"), today)?.kind)
        // Over stays over, whatever the calendar holds.
        assertEquals("Ended", text(series("ended", next = UpcomingEvent("2027-01-12", 3, 1))))
        assertNull(text(series("returning"))); assertNull(text(series("in_production"))); assertNull(text(series(null)))
    }

    @Test fun filmsAndEpisodesWearNone() {
        assertNull(Ribbons.of(Item("m", "movie", "A Film", showStatus = "ended"), today))
        assertNull(Ribbons.of(Item("e", "episode", "Nine", showStatus = "ended", lastAirDate = "2027-01-04", userState = UserState(unplayedCount = 1)), today))
    }

    @Test fun theCalendarGivesEachSeriesItsNextAiring() {
        fun ev(series: String?, day: String, s: Int, e: Int, badges: List<String> = emptyList()) = CalendarEvent("$series-$e", "episode", "T", seriesId = series, seasonNumber = s, episodeNumber = e, airDate = day, localAirDate = day, badges = badges)
        val days = listOf(
            CalendarDay("2027-01-09", listOf(ev("a", "2027-01-09", 2, 4), ev("b", "2027-01-09", 3, 1, listOf("season_premiere")))),
            CalendarDay("2027-01-02", listOf(ev("a", "2027-01-02", 2, 3), ev(null, "2027-01-02", 0, 0))),
            CalendarDay("2027-01-16", listOf(ev("a", "2027-01-16", 2, 5))),
        )
        val coming = Ribbons.coming(days, today)
        assertEquals(setOf("a", "b"), coming.keys)
        assertEquals(UpcomingEvent("2027-01-09", 2, 4, "T".takeIf { false }), coming["a"]!!.copy(episodeTitle = null))
        assertEquals("Returns 9 Jan", text(series(), coming["b"]))
        assertNull(text(series(), coming["a"]))
        assertEquals(emptyMap<String, UpcomingEvent>(), Ribbons.coming(emptyList(), today))
        // The last episode of a season next week, the next season the week after: the opening is the one kept.
        val both = Ribbons.coming(listOf(CalendarDay("2027-01-09", listOf(ev("c", "2027-01-09", 2, 8))), CalendarDay("2027-01-20", listOf(ev("c", "2027-01-20", 3, 1))), CalendarDay("2027-01-27", listOf(ev("c", "2027-01-27", 3, 2)))), today)
        assertEquals("Returns 20 Jan", text(series(), both["c"]))
    }

    @Test fun theBookWorksARibbonOutOnce() {
        val book = RibbonBook(limit = 2)
        val a = series("ended").copy(id = "a")
        val first = book.of(a, today)
        assertEquals("Ended", first?.text)
        assertSame(first, book.of(a.copy(title = "Another name"), today))
        // New facts, a new day and a new calendar each make a new answer.
        assertEquals("Cancelled", book.of(a.copy(showStatus = "cancelled"), today)?.text)
        val b = series().copy(id = "b")
        assertNull(book.of(b, today))
        book.calendar(mapOf("b" to UpcomingEvent("2027-01-12", 2, 1)))
        assertEquals("Returns 12 Jan", book.of(b, today)?.text)
        assertNull(book.of(b, LocalDate(2027, 1, 13)))
        // The card's own next airing comes before the calendar's.
        assertEquals("Starts 8 Jan", book.of(b.copy(upcomingEvent = UpcomingEvent("2027-01-08", 1, 1)), today)?.text)
        // A book that is full forgets its oldest card and still answers.
        assertEquals("Ended", book.of(a.copy(id = "c", showStatus = "ended"), today)?.text); assertEquals("Ended", book.of(a.copy(showStatus = "ended"), today)?.text)
        assertNull(book.of(Item("m", "movie", "A Film"), today))
    }

    @Test fun theDemoLibraryShowsEveryKind() = runBlocking {
        val demo = DemoCatalog(0)
        val day = app.aurora.silo.today()
        val book = RibbonBook()
        book.calendar(Ribbons.coming(demo.calendar(day.toString(), day.toString(), "all"), day))
        val shown = demo.query(app.aurora.silo.CatalogQuery(type = "series", limit = 100)).items.associate { it.title to book.of(it, day)?.text }
        assertEquals("New episode", shown["Kitchen Brigade"])
        assertEquals("Ended", shown["Hollow Pines"])
        assertEquals("Returns today", shown["Lowtide"])
        assertNull("the middle of a season", shown["The Cartographers"])
        assertEquals(true, shown["The Ninth Precinct"]?.startsWith("Returns "))
    }
}
