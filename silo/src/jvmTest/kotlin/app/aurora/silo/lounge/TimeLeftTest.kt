package app.aurora.silo.lounge

import app.aurora.silo.DemoCatalog
import app.aurora.silo.HistoryWatch
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.silo.Season
import app.aurora.silo.UserState
import app.aurora.silo.discover.EpisodeGrids
import app.aurora.silo.discover.SeriesEpisodes
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeLeftTest {
    private fun ep(season: Int, n: Int, played: Boolean = false, minutes: Int? = 45, at: Double? = null) =
        Item("e${season}x$n", "episode", "Episode $n", seriesId = "s", seasonNumber = season, episodeNumber = n, runtime = minutes, positionSeconds = at, userState = UserState(played = played),
            overview = "What happens in $season.$n")
    private fun series(vararg seasons: Pair<Int, List<Item>>) = SeriesEpisodes("s", seasons.map { (n, l) -> Season(n, isSpecials = n == 0) to l })
    private val today = LocalDate(2026, 12, 9)

    // ---- What is left

    @Test fun seasonsEpisodesAndHoursLeft() {
        // Season 1 watched, three seasons of eight to go at 45 minutes: 18 hours.
        val s = series(1 to (1..8).map { ep(1, it, played = true) }, 2 to (1..8).map { ep(2, it) }, 3 to (1..8).map { ep(3, it) }, 4 to (1..8).map { ep(4, it) })
        val left = TimeLeft.of(s)!!
        assertEquals(SeriesLeft(3, 24, 24 * 45 * 60.0, true), left)
        assertEquals("3 seasons, 24 episodes, 18 hours left.", TimeLeft.words(left))
    }

    @Test fun anEpisodeInProgressCountsForWhatRemainsOfIt() {
        val left = TimeLeft.of(series(1 to listOf(ep(1, 1, played = true), ep(1, 2, at = 30 * 60.0), ep(1, 3))))!!
        assertEquals(2, left.episodes)
        assertEquals((15 + 45) * 60.0, left.seconds!!, 1e-6)
        assertEquals("one season: its count is not said", "2 episodes, 1 hour left.", TimeLeft.words(left))
    }

    @Test fun specialsStandOutsideAndAFinishedSeriesSaysNothing() {
        assertNull(TimeLeft.of(series(1 to listOf(ep(1, 1, played = true)), 0 to listOf(ep(0, 1)))))
        assertNull(TimeLeft.of(series()))
    }

    @Test fun anEpisodeWithoutARuntimeTakesTheSeriesUsualOne() {
        val left = TimeLeft.of(series(1 to listOf(ep(1, 1, played = true, minutes = 50), ep(1, 2, minutes = null), ep(1, 3, minutes = 40))))!!
        assertEquals((45 + 40) * 60.0, left.seconds!!, 1e-6)
    }

    @Test fun noRuntimeAnywhereAndNoHoursAreSaid() {
        val left = TimeLeft.of(series(1 to listOf(ep(1, 1, minutes = null), ep(1, 2, minutes = null)), 2 to listOf(ep(2, 1, minutes = null))))!!
        assertNull(left.seconds)
        assertEquals("2 seasons, 3 episodes left.", TimeLeft.words(left))
    }

    @Test fun smallNumbersAreWrittenInTheSingular() {
        assertEquals("1 season, 1 episode, 45 minutes left.", TimeLeft.words(SeriesLeft(1, 1, 45 * 60.0, true)))
        assertEquals("1 episode, 1 minute left.", TimeLeft.words(SeriesLeft(1, 1, 40.0, false)))
        assertEquals("1 hour", TimeLeft.span(89 * 60.0)); assertEquals("2 hours", TimeLeft.span(90 * 60.0)); assertEquals("59 minutes", TimeLeft.span(59 * 60.0))
        assertEquals("17 hours", TimeLeft.span(17 * 3600.0 + 1200))
    }

    // ---- Done by

    @Test fun doneByTheDayThePaceGives() {
        assertEquals("24 episodes at 2.5 a week: 68 days", LocalDate(2027, 2, 15), TimeLeft.doneBy(24, 2.5, today))
        assertEquals("At your pace, done by 15 February.", TimeLeft.paceWords(LocalDate(2027, 2, 15)))
        assertEquals("3 seasons, 24 episodes, 18 hours left. At your pace, done by 15 February.", TimeLeft.line(SeriesLeft(3, 24, 18 * 3600.0, true), 2.5, today))
        assertEquals("a week for one episode a week, never today", LocalDate(2026, 12, 16), TimeLeft.doneBy(1, 1.0, today))
        assertEquals(LocalDate(2026, 12, 10), TimeLeft.doneBy(1, 40.0, today))
    }

    @Test fun noPaceOrADayOverAYearOffAndTheSecondSentenceIsLeftOut() {
        val left = SeriesLeft(3, 24, 18 * 3600.0, true)
        assertEquals("3 seasons, 24 episodes, 18 hours left.", TimeLeft.line(left, null, today))
        assertEquals("3 seasons, 24 episodes, 18 hours left.", TimeLeft.line(left, 0.0, today))
        assertNull("24 episodes at one every three weeks is 504 days", TimeLeft.doneBy(24, 1 / 3.0, today))
        assertEquals("exactly a year is still said", LocalDate(2027, 12, 9), TimeLeft.doneBy(365, 7.0, today))
        assertNull(TimeLeft.doneBy(366, 7.0, today))
        assertEquals("the year turns and a leap day is counted", LocalDate(2028, 3, 1), TimeLeft.doneBy(1, 7.0, LocalDate(2028, 2, 29)))
    }

    // ---- The pace

    private val day = today.dayNumber()

    @Test fun anEmptyBookKnowsNoPace() {
        assertNull(PaceBook.parse("").perWeek(mapOf("s" to day), day))
        assertNull(PaceBook.parse(null).perWeek(emptyMap(), day))
        assertNull(PaceBook.parse("rubbish|x|y").perWeek(emptyMap(), day))
    }

    @Test fun theBookCountsWhatWasNewBetweenTwoLooks() {
        var b = PaceBook.parse("").look("s", 10, null, day - 28)
        assertEquals(day - 28, b.since)
        assertNull("one look counts nothing yet", b.perWeek(emptyMap(), day - 28))
        b = b.look("s", 14, day - 15, day - 14)          // four more, watched the evening before
        b = b.look("s", 14, day - 15, day - 10)          // nothing new
        b = b.look("t", 3, null, day - 7)                // another series, first look
        b = b.look("t", 9, null, day - 1)                // six more, no card in history: put down on the day of the look
        assertEquals("ten episodes in four weeks", 2.5, b.perWeek(emptyMap(), day)!!, 1e-9)
        assertEquals("it survives being saved", 2.5, PaceBook.parse(b.save()).perWeek(emptyMap(), day)!!, 1e-9)
        assertEquals(b.save(), PaceBook.parse(b.save()).save())
    }

    @Test fun aSeriesNeverOpenedCountsOneEpisodeForItsCardInHistory() {
        val b = PaceBook.parse("").look("s", 10, null, day - 28).look("s", 13, null, day - 3)
        // "u" was watched somewhere and its page never opened: history holds its one card. "s" has its card too, and is not counted twice.
        assertEquals((3 + 1) * 7.0 / 28, b.perWeek(mapOf("u" to day - 5, "s" to day - 3, "old" to day - 40), day)!!, 1e-9)
    }

    @Test fun theBookSaysNothingInItsFirstWeek() {
        val b = PaceBook.parse("").look("s", 1, null, day - 6).look("s", 5, null, day - 1)
        assertNull(b.perWeek(emptyMap(), day))
        assertEquals("from the seventh day on, over the days it has watched for", 4.0, b.perWeek(emptyMap(), day + 1)!!, 1e-9)
    }

    @Test fun onlyTheLastFourWeeksCount() {
        val b = PaceBook.parse("").look("s", 0, null, day - 60).look("s", 20, null, day - 40).look("s", 22, null, day - 10)
        assertEquals(2 * 7.0 / 28, b.perWeek(emptyMap(), day)!!, 1e-9)
        assertNull("nothing watched in the weeks counted", b.perWeek(emptyMap(), day + 30))
    }

    @Test fun episodesMarkedUnwatchedTakeNothingBack() {
        val b = PaceBook.parse("").look("s", 10, null, day - 20).look("s", 12, null, day - 10).look("s", 4, null, day - 9).look("s", 5, null, day - 8)
        assertEquals(3 * 7.0 / 20, b.perWeek(emptyMap(), day)!!, 1e-9)
    }

    @Test fun newEpisodesAreNeverPutDownBeforeTheLookBefore() {
        // History names a day before the last look: those episodes were seen then already. The new ones go on the day of the earlier look at the earliest.
        val b = PaceBook.parse("").look("s", 1, null, day - 20).look("s", 2, day - 90, day - 2)
        assertEquals(1 * 7.0 / 20, b.perWeek(emptyMap(), day)!!, 1e-9)
        assertNull("put down on the day of the look before, which the four weeks have left behind", b.perWeek(emptyMap(), day + 9))
        val late = PaceBook.parse("").look("s", 1, null, day - 10).look("s", 2, day + 5, day - 2)
        assertEquals("nor after today", 1 * 7.0 / 10, late.perWeek(emptyMap(), day)!!, 1e-9)
    }

    @Test fun seriesIdsOfAnyShapeAreKept() {
        val b = PaceBook.parse("").look("series:heat=1@2", 1, null, day - 10).look("series:heat=1@2", 3, null, day - 2).look("bad|id", 1, null, day).look("bad,id", 1, null, day)
        assertEquals(2 * 7.0 / 10, PaceBook.parse(b.save()).perWeek(emptyMap(), day)!!, 1e-9)
    }

    @Test fun historySaysWhenEachSeriesWasLastWatchedInTheViewersOwnDay() {
        fun card(id: String, type: String, at: String, series: String? = null) = Item(id, type, id, seriesId = series, watch = HistoryWatch("x", at))
        val history = listOf(card("s", "series", "2026-12-08T23:30:00Z"), card("f", "movie", "2026-12-08T20:00:00Z"), card("e", "episode", "2026-12-01T10:00:00Z", series = "t"),
            card("e2", "episode", "2026-12-03T10:00:00Z", series = "t"), card("broken", "series", "yesterday"))
        assertEquals(mapOf("s" to LocalDate(2026, 12, 8), "t" to LocalDate(2026, 12, 3)), PaceBook.lastWatched(history, TimeZone.UTC))
        assertEquals("half past eleven at night in London is the next day in Berlin", LocalDate(2026, 12, 9), PaceBook.lastWatched(history, TimeZone.of("Europe/Berlin"))["s"])
        assertEquals(LocalDate(2026, 12, 8), PaceBook.lastWatched(history, TimeZone.of("America/New_York"))["s"])
    }

    @Test fun theDemoLibraryHasALineToShow() = runBlocking {
        val s4 = EpisodeGrids.read(DemoCatalog(), "s4")
        val left = TimeLeft.of(s4)!!
        assertEquals(3, left.seasons); assertEquals(21, left.episodes)
        val pace = PaceBook.demo("s4", day).perWeek(emptyMap(), day)
        assertEquals(2.5, pace!!, 1e-9)
        assertEquals("3 seasons, 21 episodes, 17 hours left. At your pace, done by 6 February.", TimeLeft.line(left, pace, today))
    }

    // ---- Previously on

    private val watched = series(1 to (1..6).map { ep(1, it, played = true) }, 2 to listOf(ep(2, 1, played = true), ep(2, 2, played = true), ep(2, 3), ep(2, 4)), 0 to listOf(ep(0, 1)))
    private val longAgo = LocalDate(2026, 11, 1)

    @Test fun afterThreeWeeksAwayTheLastThreeWatchedEpisodesAreShown() {
        val r = PreviouslyOn.recap(ep(2, 3), watched, longAgo, today)!!
        assertEquals(listOf("e1x6", "e2x1", "e2x2"), r.episodes.map { it.id })
        assertEquals(38, r.away)
        assertEquals("5 weeks since you last watched", r.awayWords)
        assertEquals("Here is where you left off", r.heading)
        assertFalse(r.seasonBefore)
    }

    @Test fun exactlyThreeWeeksIsEnoughAndADayLessIsNot() {
        assertEquals(3, PreviouslyOn.recap(ep(2, 3), watched, LocalDate(2026, 11, 18), today)!!.away / 7)
        assertNull(PreviouslyOn.recap(ep(2, 3), watched, LocalDate(2026, 11, 19), today))
        assertNull("a day nobody knows is never enough", PreviouslyOn.recap(ep(2, 3), watched, null, today))
        assertNull("a watch dated after today", PreviouslyOn.recap(ep(2, 3), watched, LocalDate(2026, 12, 25), today))
    }

    @Test fun atTheStartOfASeasonTheEndOfTheSeasonBeforeIsShown() {
        val r = PreviouslyOn.recap(ep(2, 1), watched, longAgo, today)!!
        assertEquals(listOf("e1x4", "e1x5", "e1x6"), r.episodes.map { it.id })
        assertTrue(r.seasonBefore)
        assertEquals("Here is how Season 1 ended", r.heading)
    }

    @Test fun theFirstEpisodeASpecialAndAStrangerGetNoCard() {
        assertNull(PreviouslyOn.recap(ep(1, 1), watched, longAgo, today))
        assertNull(PreviouslyOn.recap(ep(0, 1), watched, longAgo, today))
        assertNull(PreviouslyOn.recap(ep(9, 9), watched, longAgo, today))
    }

    @Test fun nothingWatchedBeforeItAndNoCard() {
        val fresh = series(1 to (1..6).map { ep(1, it) }, 2 to (1..2).map { ep(2, it) })
        assertNull(PreviouslyOn.recap(ep(1, 4), fresh, longAgo, today))
        assertNull("not even at the start of a season: the card tells only what was seen", PreviouslyOn.recap(ep(2, 1), fresh, longAgo, today))
    }

    @Test fun onlyWatchedEpisodesAreTold() {
        // Episodes 1 and 3 watched, 2 skipped: starting 5 shows 1 and 3, never the plot of 2 or 4.
        val holes = series(1 to listOf(ep(1, 1, played = true), ep(1, 2), ep(1, 3, played = true), ep(1, 4), ep(1, 5)))
        assertEquals(listOf("e1x1", "e1x3"), PreviouslyOn.recap(ep(1, 5), holes, longAgo, today)!!.episodes.map { it.id })
    }

    @Test fun longAbsencesAreSaidInMonthsAndYears() {
        fun words(days: Int) = Recap(ep(1, 2), listOf(ep(1, 1)), days, false).awayWords
        assertEquals("3 weeks since you last watched", words(21)); assertEquals("8 weeks since you last watched", words(59)); assertEquals("2 months since you last watched", words(60))
        assertEquals("12 months since you last watched", words(364)); assertEquals("Over a year since you last watched", words(400)); assertEquals("2 years since you last watched", words(800))
    }

    @Test fun onlyAStartByHandIsHeldForTheCard() {
        assertTrue(PreviouslyOn.asks(true, PlayRequest("e"), smallChild = false))
        assertTrue("from the start, or without a trace, is still a person pressing Play", PreviouslyOn.asks(true, PlayRequest("e", startAt = 0.0, incognito = true), false))
        assertFalse("the setting is off", PreviouslyOn.asks(false, PlayRequest("e"), false))
        assertFalse("a small child reads no plots", PreviouslyOn.asks(true, PlayRequest("e"), smallChild = true))
        assertFalse("a shuffle runs by itself", PreviouslyOn.asks(true, PlayRequest("e", shuffleId = "x"), false))
        assertFalse("so does a channel", PreviouslyOn.asks(true, PlayRequest("e", channelId = "c"), false))
    }
}
