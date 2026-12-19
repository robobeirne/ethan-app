package app.aurora.silo.lounge

import app.aurora.silo.Item
import app.aurora.silo.SubtitleTrack
import app.aurora.silo.UserState
import app.aurora.silo.discover.Saga
import app.aurora.silo.discover.SagaRoad
import app.aurora.silo.discover.SagaStop
import app.aurora.silo.discover.SagaTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HabitsTest {
    // ---- Speed kept per series

    @Test fun aSeriesKeepsItsSpeed() {
        var saved = SpeedBook.put("", "talk-show", 1.25f)
        saved = SpeedBook.put(saved, "drama", 1.5f)
        assertEquals(1.25f, SpeedBook.get(saved, "talk-show"))
        assertEquals(1.5f, SpeedBook.get(saved, "drama"))
        assertNull("a series never changed plays at normal speed", SpeedBook.get(saved, "other"))
        assertNull("a film has no series", SpeedBook.get(saved, null))
    }

    @Test fun normalSpeedForgetsTheSeries() {
        val saved = SpeedBook.put(SpeedBook.put("", "a", 1.5f), "a", 1f)
        assertNull(SpeedBook.get(saved, "a"))
        assertEquals("", saved)
    }

    @Test fun onlyTheNewestFortySeriesAreKept() {
        var saved = ""
        repeat(45) { saved = SpeedBook.put(saved, "s$it", 1.25f) }
        assertEquals(40, SpeedBook.parse(saved).size)
        assertNull("the oldest fell out", SpeedBook.get(saved, "s0"))
        assertEquals(1.25f, SpeedBook.get(saved, "s44"))
    }

    @Test fun aBrokenSaveIsReadAsFarAsItGoes() {
        assertEquals(mapOf("a" to 1.5f), SpeedBook.parse("a=1.5;;b=;=2;c=fast;d=99"))
        // An id with "=" in it keeps its whole id.
        assertEquals(1.25f, SpeedBook.get(SpeedBook.put("", "x=y", 1.25f), "x=y"))
    }

    @Test fun speedsReadPlainly() {
        assertEquals("2×", SpeedBook.label(2f))
        assertEquals("1.25×", SpeedBook.label(1.25f))
        assertTrue("the hold speed is on the list", SpeedBook.HOLD in SpeedBook.speeds)
        assertTrue(1.15f in SpeedBook.speeds)
    }

    // ---- Your next film

    private fun film(id: String, played: Boolean = false, position: Double? = null) =
        Item(id, type = "movie", title = id, year = 2000, durationSeconds = 6000.0, positionSeconds = position, userState = UserState(played = played))

    private fun road(id: String, vararg stops: Item?, series: Set<Int> = emptySet()): SagaRoad {
        val titles = stops.mapIndexed { i, _ -> SagaTitle("$id $i", 2000 + i, series = i in series) }
        return SagaRoad(Saga(id, id.uppercase(), 0xFF000000, titles), titles.zip(stops.toList()).map { (t, item) -> SagaStop(t, item) })
    }

    @Test fun theNextFilmFollowsTheLastOneWatched() {
        // Only the second film watched: the third is next, not the first.
        val r = road("wars", film("a"), film("b", played = true), film("c"), film("d"))
        assertEquals("c", NextFilms.next(r)?.id)
    }

    @Test fun withTheLaterFilmsDoneTheEarliestUnseenIsOffered() {
        val r = road("wars", film("a"), film("b", played = true), film("c", played = true))
        assertEquals("a", NextFilms.next(r)?.id)
    }

    @Test fun aFilmTheServerLacksIsSteppedOver() {
        val r = road("wars", film("a", played = true), null, film("c"))
        assertEquals("c", NextFilms.next(r)?.id)
    }

    @Test fun aSagaNotStartedOrFinishedOffersNothing() {
        assertNull(NextFilms.next(road("new", film("a"), film("b"))))
        assertNull(NextFilms.next(road("done", film("a", played = true), film("b", played = true))))
    }

    @Test fun seriesOnARoadAreNeverTheNextFilm() {
        val r = road("mix", film("a", played = true), Item("show", type = "series", title = "show"), film("c"), series = setOf(1))
        assertEquals("c", NextFilms.next(r)?.id)
    }

    @Test fun offersPutTheSagaNearestItsEndFirst() {
        val far = road("far", film("f1", played = true), film("f2"), film("f3"), film("f4"))
        val near = road("near", film("n1", played = true), film("n2", played = true), film("n3"))
        assertEquals(listOf("n3", "f2"), NextFilms.offers(listOf(far, near)).map { it.item.id })
    }

    @Test fun aFilmPartWatchedIsLeftToContinueWatching() {
        val r = road("wars", film("a", played = true), film("b", position = 600.0))
        assertTrue(NextFilms.offers(listOf(r)).isEmpty())
    }

    @Test fun aDroppedSagaStaysAwayUntilAnotherFilmIsWatched() {
        val before = road("wars", film("a", played = true), film("b"), film("c"))
        val offer = NextFilms.offers(listOf(before)).single()
        val dropped = NextFilms.drop("", offer.saga.id, offer.watched)
        assertTrue("dropped", NextFilms.offers(listOf(before), dropped).isEmpty())
        // Watching the second film moves the count: the third comes back.
        val after = road("wars", film("a", played = true), film("b", played = true), film("c"))
        assertEquals("c", NextFilms.offers(listOf(after), dropped).single().item.id)
        assertEquals("wars", NextFilms.sagaOf(NextFilms.offers(listOf(after)), "c")?.saga?.id)
    }

    @Test fun oneFilmOnTwoRoadsIsOfferedOnce() {
        val shared = film("x")
        val a = road("a", film("a1", played = true), shared)
        val b = road("b", film("b1", played = true), shared)
        assertEquals(1, NextFilms.offers(listOf(a, b)).size)
    }

    // ---- Still watching?

    private val hour = 3_600_000L

    @Test fun theEpisodeCountAsks() {
        // Three in a row: asked as the third would start by itself.
        assertFalse(StillWatching.ask(autoplays = 0, idleMs = 0, hours = 0, episodes = 3))
        assertFalse(StillWatching.ask(autoplays = 1, idleMs = hour, hours = 0, episodes = 3))
        assertTrue(StillWatching.ask(autoplays = 2, idleMs = 2 * hour, hours = 0, episodes = 3))
    }

    @Test fun theHoursRuleStillAsks() {
        assertFalse("one episode is never interrupted", StillWatching.ask(autoplays = 0, idleMs = 5 * hour, hours = 4, episodes = 0))
        assertFalse(StillWatching.ask(autoplays = 3, idleMs = 3 * hour, hours = 4, episodes = 0))
        assertTrue(StillWatching.ask(autoplays = 3, idleMs = 4 * hour + 1, hours = 4, episodes = 0))
    }

    @Test fun everyRuleOffNeverAsks() {
        assertFalse(StillWatching.ask(autoplays = 50, idleMs = 40 * hour, hours = 0, episodes = 0, bedtime = -1, hour = 2))
    }

    @Test fun bedtimeAsksOnceANight() {
        val quiet = 25 * 60_000L
        assertFalse("before bedtime", StillWatching.ask(0, quiet, 0, 0, bedtime = 23, hour = 22))
        assertTrue("after bedtime", StillWatching.ask(0, quiet, 0, 0, bedtime = 23, hour = 23))
        assertTrue("past midnight is the same night", StillWatching.ask(0, quiet, 0, 0, bedtime = 23, hour = 2))
        assertFalse("morning", StillWatching.ask(0, quiet, 0, 0, bedtime = 23, hour = 7))
        assertFalse("someone pressed a button a minute ago", StillWatching.ask(0, 60_000, 0, 0, bedtime = 23, hour = 23))
        assertFalse("asked already tonight", StillWatching.ask(0, quiet, 0, 0, bedtime = 23, hour = 23, askedTonight = true))
    }

    @Test fun aBedtimeAfterMidnightRunsToSix() {
        assertFalse(StillWatching.inNight(1, 23))
        assertFalse(StillWatching.inNight(1, 0))
        assertTrue(StillWatching.inNight(1, 1))
        assertTrue(StillWatching.inNight(1, 5))
        assertFalse(StillWatching.inNight(1, 6))
        assertTrue("midnight", StillWatching.inNight(0, 0))
        assertFalse(StillWatching.inNight(-1, 2))
    }

    @Test fun aNightThatRunsPastMidnightIsOneNight() {
        assertEquals(100L, StillWatching.nightOf(100, 23))
        assertEquals(100L, StillWatching.nightOf(101, 2))
        assertEquals(101L, StillWatching.nightOf(101, 21))
    }

    @Test fun settingsOfferOffFirst() {
        assertEquals(0, StillWatching.counts.first())
        assertEquals(-1, StillWatching.bedtimes.first())
        assertEquals("Off", StillWatching.bedtimeLabel(-1))
        assertEquals("After 11 pm", StillWatching.bedtimeLabel(23))
        assertEquals("After midnight", StillWatching.bedtimeLabel(0))
        assertEquals("After 1 am", StillWatching.bedtimeLabel(1))
    }

    // ---- Subtitles

    private fun sub(id: String, language: String?, forced: Boolean = false, sdh: Boolean = false, delivery: String = "sidecar") =
        SubtitleTrack(id, 0, language = language, forced = forced, hearingImpaired = sdh, delivery = delivery)

    @Test fun languageCodesOfEverySpellingMatch() {
        assertEquals("en", SubtitleRules.code("eng"))
        assertEquals("en", SubtitleRules.code("en-GB"))
        assertEquals("en", SubtitleRules.code("EN"))
        assertEquals("fr", SubtitleRules.code("fre"))
        assertEquals("fr", SubtitleRules.code("fra"))
        assertEquals("de", SubtitleRules.code("ger"))
        assertEquals("no", SubtitleRules.code("nor"))
        assertNull(SubtitleRules.code("und"))
        assertNull(SubtitleRules.code(""))
        assertNull(SubtitleRules.code(null))
        assertTrue(SubtitleRules.same("eng", "en"))
        assertFalse("two unknowns are not the same language", SubtitleRules.same(null, null))
    }

    @Test fun fullSubtitlesLeaveForcedAndCaptionsAside() {
        val inv = listOf(sub("forced", "eng", forced = true), sub("sdh", "eng", sdh = true), sub("full", "eng"), sub("fr", "fre"))
        assertEquals("full", SubtitleRules.full(inv, "en")?.trackId)
        assertEquals("captions when they are all there is", "sdh", SubtitleRules.full(listOf(sub("sdh", "eng", sdh = true)), "en")?.trackId)
        assertNull("burned-in subtitles are not switched on from here", SubtitleRules.full(listOf(sub("b", "eng", delivery = "burn_in")), "en"))
        assertNull(SubtitleRules.full(inv, "de"))
    }

    @Test fun foreignSoundTurnsSubtitlesOn() {
        val inv = listOf(sub("en", "eng"), sub("no", "nor"))
        assertEquals("en", SubtitleRules.forForeignAudio("nor", "en", inv)?.trackId)
        assertNull("sound in my language", SubtitleRules.forForeignAudio("eng", "en", inv))
        assertNull("a file that names no language is left alone", SubtitleRules.forForeignAudio("und", "en", inv))
        assertNull("no subtitles in my language", SubtitleRules.forForeignAudio("nor", "en", listOf(sub("no", "nor"))))
    }

    @Test fun aJumpBackShowsEveryLine() {
        val forced = sub("forced", "eng", forced = true)
        val full = sub("full", "eng")
        val inv = listOf(forced, full, sub("fr", "fre"))
        assertEquals("subtitles off: full in my language", "full", SubtitleRules.peek(null, "en", inv)?.trackId)
        assertEquals("forced on: full in the same language", "full", SubtitleRules.peek(forced, "en", inv)?.trackId)
        assertNull("full subtitles already on", SubtitleRules.peek(full, "en", inv))
        assertNull("nothing to show", SubtitleRules.peek(null, "de", inv))
        // Forced French signs with no full French track: fall back to my language.
        assertEquals("full", SubtitleRules.peek(sub("ff", "fre", forced = true), "en", listOf(full))?.trackId)
    }
}
