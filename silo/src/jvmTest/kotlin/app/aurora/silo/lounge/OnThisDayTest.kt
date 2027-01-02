package app.aurora.silo.lounge

import app.aurora.silo.HistoryWatch
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.silo.SectionSetting
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnThisDayTest {
    private val utc = TimeZone.of("UTC")
    private fun film(id: String, released: String?) = Item(id, type = "movie", title = id, year = released?.take(4)?.toIntOrNull(), releaseDate = released)
    private fun series(id: String, aired: String) = Item(id, type = "series", title = id, firstAirDate = aired)
    private fun Item.at(iso: String) = copy(watch = HistoryWatch(id, iso, 0.0, true))

    @After fun realDay() { Almanac.now = { app.aurora.silo.today() } }

    // ---- Released on this day

    @Test fun roundYearsLeadThenTheOldest() {
        val shelf = listOf(film("seven", "2020-03-14"), film("forty", "1987-03-14"), film("five", "2022-03-14"), film("sixty-one", "1966-03-14"), film("ten", "2017-03-14T00:00:00Z"),
            film("other-day", "1987-03-15"), film("no-date", null), film("year-only", "1987"), series("pilot", "1997-03-14"), film("today", "2027-03-14"), film("next-year", "2028-03-14"))
        val today = LocalDate(2027, 3, 14)
        val r = OnThisDay.released(shelf, today)
        assertEquals("tens and twenty-fives, then fives, then the rest: ${r.map { it.item.id to it.years }}", listOf("forty", "pilot", "ten", "five", "sixty-one", "seven"), r.map { it.item.id })
        assertEquals(listOf(40, 30, 10, 5, 61, 7), r.map { it.years })
        assertTrue(r[3].round); assertFalse(r[4].round)
        assertEquals("Released 40 years ago today", OnThisDay.heading(r[0].years))
        assertEquals("Released a year ago today", OnThisDay.heading(1))
        assertTrue("a film out today has no anniversary yet", r.none { it.item.id == "today" || it.item.id == "next-year" })
    }

    @Test fun the29thOfFebruaryIsKeptOnThe28thInAYearWithoutOne() {
        val shelf = listOf(film("leap", "1996-02-29"), film("eve", "1996-02-28"), film("march", "1996-03-01"))
        assertEquals("2027 has no 29 February: both fall on the 28th", setOf("leap", "eve"), OnThisDay.released(shelf, LocalDate(2027, 2, 28)).map { it.item.id }.toSet())
        assertEquals(31, OnThisDay.released(shelf, LocalDate(2027, 2, 28)).first { it.item.id == "leap" }.years)
        assertEquals("in a leap year the 28th is the eve alone", listOf("eve"), OnThisDay.released(shelf, LocalDate(2028, 2, 28)).map { it.item.id })
        assertEquals("and the 29th is its own day", listOf("leap"), OnThisDay.released(shelf, LocalDate(2028, 2, 29)).map { it.item.id })
        assertEquals(listOf("march"), OnThisDay.released(shelf, LocalDate(2027, 3, 1)).map { it.item.id })
        assertTrue(OnThisDay.isLeap(2000)); assertFalse(OnThisDay.isLeap(1900)); assertTrue(OnThisDay.isLeap(2028)); assertFalse(OnThisDay.isLeap(2027))
        assertEquals("a leap-day film shows once in the week around it", 1, OnThisDay.thisWeek(shelf, LocalDate(2028, 3, 2)).count { it.item.id == "leap" })
    }

    @Test fun aQuietDayFallsBackToItsWeekAcrossTheEndOfTheYear() {
        // The week from Monday 28 December 2026 to Sunday 3 January 2027.
        val shelf = listOf(film("boxing", "1996-12-28"), film("eve", "1986-12-31"), film("new-year", "1987-01-01"), film("second", "2017-01-02"), film("monday-after", "1987-01-04"), film("sunday-before", "1996-12-27"))
        val wednesday = LocalDate(2026, 12, 30)
        val book = OnThisDay.book(shelf, emptyList(), wednesday, utc)
        assertTrue(book.released.isEmpty()); assertTrue(book.quietDay); assertFalse(book.empty)
        assertEquals(listOf("boxing", "eve", "new-year", "second"), book.week.map { it.item.id })
        assertEquals("a January film of the same week counts its years from the January it falls in", listOf(30, 40, 40, 10), book.week.map { it.years })
        assertEquals(LocalDate(2027, 1, 1), book.week[2].on)
        assertEquals("Fri 1 Jan", OnThisDay.dayName(book.week[2].on))
        // On New Year's Day the same week is looked at from the other year.
        val friday = OnThisDay.book(shelf, emptyList(), LocalDate(2027, 1, 1), utc)
        assertEquals(listOf("new-year"), friday.released.map { it.item.id }); assertEquals(40, friday.released[0].years)
        assertEquals(listOf("boxing", "eve", "second"), friday.week.map { it.item.id })
        assertEquals("today is not told twice", 0, friday.week.count { it.item.id == "new-year" })
    }

    // ---- Watched on this day

    @Test fun whatWasWatchedOnThisDateInEarlierYearsFollowsTheDevicesClock() {
        val history = listOf(
            film("last-year", "2000-01-01").at("2026-03-14T21:10:00Z"), film("two-years", "2000-01-01").at("2025-03-14T10:00:00Z"),
            film("this-year", "2000-01-01").at("2027-03-14T09:00:00Z"), film("day-after", "2000-01-01").at("2026-03-15T21:00:00Z"),
            // Half past eleven at night on the 14th in Los Angeles is the 15th in UTC.
            film("late", "2000-01-01").at("2026-03-15T06:30:00Z"), film("unreadable", "2000-01-01").at("yesterday"),
        )
        val today = LocalDate(2027, 3, 14)
        val here = OnThisDay.watched(history, today, utc)
        assertEquals(listOf("last-year", "two-years"), here.map { it.item.id })
        assertEquals("A year ago tonight you watched", OnThisDay.memoryHeading(here[0]))
        assertEquals("2 years ago today you watched", OnThisDay.memoryHeading(here[1]))
        val la = OnThisDay.watched(history, today, TimeZone.of("America/Los_Angeles"))
        assertTrue("the late play belongs to the 14th there: ${la.map { it.item.id }}", la.any { it.item.id == "late" })
        assertFalse(la.any { it.item.id == "day-after" })
        // A play on 31 December at 23:30 in New York is 1 January in UTC: it belongs to New Year's Eve on that clock.
        val nye = listOf(film("countdown", "2000-01-01").at("2026-01-01T04:30:00Z"))
        assertEquals(listOf("countdown"), OnThisDay.watched(nye, LocalDate(2026, 12, 31), TimeZone.of("America/New_York")).map { it.item.id })
        assertTrue(OnThisDay.watched(nye, LocalDate(2026, 12, 31), utc).isEmpty())
        assertEquals("on New Year's Day in UTC it was a year ago", listOf(1), OnThisDay.watched(nye, LocalDate(2027, 1, 1), utc).map { it.years })
    }

    // ---- The Home row

    @Test fun theRowStandsOnlyWithSomethingInIt() {
        assertNull(OnThisDay.row(OnThisDay.book(listOf(film("a", "1990-06-01")), emptyList(), LocalDate(2027, 3, 14), utc)))
        val one = OnThisDay.row(OnThisDay.book(listOf(film("forty", "1987-03-14")), emptyList(), LocalDate(2027, 3, 14), utc))!!
        assertEquals(OnThisDay.ROW, one.id); assertEquals("On this day, 40 years ago", one.title); assertEquals(listOf("forty"), one.items.map { it.id })
        val both = OnThisDay.row(OnThisDay.book(listOf(film("forty", "1987-03-14"), film("nine", "2018-03-14")), listOf(film("seen", "2001-05-05").at("2026-03-14T20:00:00Z"), film("forty", "1987-03-14").at("2025-03-14T20:00:00Z")), LocalDate(2027, 3, 14), utc))!!
        assertEquals("On this day", both.title)
        assertEquals("releases first, then what was watched, each title once", listOf("forty", "nine", "seen"), both.items.map { it.id })
        val week = OnThisDay.row(OnThisDay.book(listOf(film("tuesday", "1987-03-16")), emptyList(), LocalDate(2027, 3, 18), utc))!!
        assertEquals("On this day, this week", week.title)
        assertEquals("forty, 40 years ago today", OnThisDay.line(OnThisDay.book(listOf(film("forty", "1987-03-14")), emptyList(), LocalDate(2027, 3, 14), utc)))
        assertEquals("1 anniversary this week", OnThisDay.line(OnThisDay.book(listOf(film("tuesday", "1987-03-16")), emptyList(), LocalDate(2027, 3, 18), utc)))
    }

    @Test fun oneQuestionAsksTheServerForTheWholeWeekInEveryYear() {
        val q = OnThisDay.query(LocalDate(2026, 12, 30), first = 2020)
        val rules = q.anyOf.single()
        assertEquals("one range a year, 2025 back to 2020", 6, rules.size)
        assertTrue(rules.all { it.field == "release_date" && it.op == "between" })
        // The week runs 28 December to 3 January; a day more is asked on each side.
        assertEquals(JsonArray(listOf(JsonPrimitive("2025-12-27"), JsonPrimitive("2026-01-04"))), rules.first().value)
        assertEquals(JsonArray(listOf(JsonPrimitive("2020-12-27"), JsonPrimitive("2021-01-04"))), rules.last().value)
        assertNull(q.type)
        // The week that holds 29 February, asked in a year without one.
        val leap = OnThisDay.query(LocalDate(2028, 3, 1), first = 2026).anyOf.single()
        assertEquals(JsonArray(listOf(JsonPrimitive("2027-02-27"), JsonPrimitive("2027-03-07"))), leap.first().value)
    }

    @Test fun theDemoLibraryHasAFilmForEveryDay() {
        Almanac.now = { LocalDate(2028, 2, 29) }
        assertEquals("2018-02-28", Almanac.demoRelease("m0", 2018))
        assertEquals("2016-02-29", Almanac.demoRelease("m15", 2016))
        assertNull(Almanac.demoRelease("m1", 2023))
        Almanac.now = { LocalDate(2027, 7, 4) }
        val films = listOf("m0" to 2018, "m15" to 2016).map { (id, y) -> film(id, Almanac.demoRelease(id, y)) }
        assertEquals(listOf(11, 9), OnThisDay.released(films, Almanac.today).map { it.years })
    }

    // ---- The row's place among the server's rows

    private fun rows(vararg ids: String) = ids.map { SectionSetting(it, sectionType = if (it == "cw") "continue_watching" else if (it == "nu") "next_up" else "genre", title = it) }
    private fun home(vararg ids: String) = ids.map { HomeSection(it, it, if (it.startsWith("cw")) "continue_watching" else "genre", items = listOf(film("x", null))) }
    private val mine = HomeSection(OnThisDay.ROW, "On this day", OnThisDay.TYPE, items = listOf(film("forty", "1987-03-14")))

    @Test fun theRowStandsUnderContinueWatchingUntilItIsMoved() {
        val joined = OwnPlace.join(rows("cw", "tp", "t10", "ra"), OnThisDay.ROW, "On this day", after = "", hidden = false)
        assertEquals(listOf("cw", OnThisDay.ROW, "tp", "t10", "ra"), joined.map { it.id })
        assertEquals("On this day", joined[1].label); assertFalse(joined[1].hidden)
        assertEquals(listOf("cw-films", "cw-series", OnThisDay.ROW, "tp", "ra"), OwnPlace.place(home("cw-films", "cw-series", "tp", "ra"), mine, "").map { it.id })
        assertEquals("with nothing in progress it leads", listOf(OnThisDay.ROW, "tp"), OwnPlace.place(home("tp"), mine, "").map { it.id })
    }

    @Test fun movedInTheListItFollowsTheRowAboveItOnHome() {
        // Carried down two places and hidden, as the rows page hands the list back.
        val moved = rows("cw", "tp", "t10").toMutableList().apply { add(SectionSetting(OnThisDay.ROW, title = "On this day", hidden = true)); addAll(rows("ra")) }
        val split = OwnPlace.split(moved, OnThisDay.ROW)
        assertEquals("the server hears of its own rows only", listOf("cw", "tp", "t10", "ra"), split.server.map { it.id })
        assertEquals("t10,tp,cw", split.after); assertTrue(split.hidden); assertTrue(split.present)
        assertEquals(listOf("cw", "tp", "t10", OnThisDay.ROW, "ra"), OwnPlace.join(split.server, OnThisDay.ROW, "On this day", split.after, split.hidden).map { it.id })
        assertTrue(OwnPlace.join(split.server, OnThisDay.ROW, "On this day", split.after, split.hidden)[3].hidden)
        assertEquals(listOf("cw-films", "tp", "t10", OnThisDay.ROW, "ra"), OwnPlace.place(home("cw-films", "tp", "t10", "ra"), mine, split.after).map { it.id })
        assertEquals("the row above is hidden today: it stands under the next one up", listOf("cw-films", "tp", OnThisDay.ROW, "ra"), OwnPlace.place(home("cw-films", "tp", "ra"), mine, split.after).map { it.id })
        assertEquals("none of the rows above shows: its own place", listOf("cw-films", OnThisDay.ROW, "ra"), OwnPlace.place(home("cw-films", "ra"), mine, "t10,tp").map { it.id })
        // First of all.
        val top = OwnPlace.split(listOf(SectionSetting(OnThisDay.ROW)) + rows("cw", "tp"), OnThisDay.ROW)
        assertEquals(OwnPlace.TOP, top.after)
        assertEquals(listOf(OnThisDay.ROW, "cw-films", "tp"), OwnPlace.place(home("cw-films", "tp"), mine, top.after).map { it.id })
        assertEquals(OnThisDay.ROW, OwnPlace.join(rows("cw", "tp"), OnThisDay.ROW, "On this day", top.after, false).first().id)
        assertFalse("a list without the row says nothing of it", OwnPlace.split(rows("cw"), OnThisDay.ROW).present)
        assertEquals("placing twice leaves one row", 1, OwnPlace.place(OwnPlace.place(home("tp"), mine, ""), mine, "tp").count { it.id == OnThisDay.ROW })
    }
}
