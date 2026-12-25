package app.aurora.silo

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Undo after a watched mark gives back what stood there, and says so when it could not. */
class WatchStateTest {
    /** Counts what is sent, and refuses what a test tells it to. */
    private class Server(val demo: DemoCatalog = DemoCatalog(0)) : Catalog by demo {
        val sent = mutableListOf<Pair<String, Boolean>>()
        var refuse: Set<String> = emptySet()
        var placesFail = false
        override suspend fun setWatched(id: String, on: Boolean) {
            synchronized(sent) { sent += id to on }
            if (id in refuse) throw SiloException(503, "Busy")
            demo.setWatched(id, on)
        }
        override suspend fun putProgress(places: List<ResumePlace>): List<String> = if (placesFail) throw SiloException(500, "No") else demo.putProgress(places)
    }

    private suspend fun Catalog.stands(series: String) = seasons(series).flatMap { episodes(series, it.number) }.map { Triple(it.id, it.played, it.resumeSeconds) }

    @Test
    fun aHalfSeenSeriesComesBackAsItWas() = runTest {
        for (on in listOf(true, false)) {
            val s = Server()
            val series = s.item("s0")
            val before = s.stands("s0")
            assertTrue(before.any { it.second } && before.any { !it.second } && before.any { it.third > 0 })
            val stood = WatchState.of(s, series)
            assertEquals(before.size, stood.size); assertEquals(before.count { it.second }, stood.watched)
            s.setWatched("s0", on)
            assertTrue(s.stands("s0").all { it.second == on && it.third == 0.0 })
            val back = stood.restore(s, on)
            assertTrue(back.complete); assertNull(back.words)
            assertEquals("after marking $on", before, s.stands("s0"))
        }
    }

    @Test
    fun aSeriesNobodyBeganGoesBackWithOneCall() = runTest {
        val s = Server()
        val series = s.item("s0")
        s.demo.setWatched("s0", false)
        val stood = WatchState.of(s, series)
        s.demo.setWatched("s0", true)
        assertTrue(stood.restore(s, true).complete)
        assertEquals(listOf("s0" to false), s.sent.toList())
        assertTrue(s.stands("s0").none { it.second })
    }

    @Test
    fun wholeSeasonsGoBackWithOneCallEach() = runTest {
        val s = Server()
        val seasons = s.seasons("s0")
        // The first season not seen, the rest as the demo has it.
        s.demo.setWatched("season:s0-1", false)
        val before = s.stands("s0")
        val stood = WatchState.of(s, s.item("s0"))
        s.demo.setWatched("s0", true)
        stood.restore(s, true)
        val unseen = seasons.filter { n -> s.episodes("s0", n.number).none { it.played } && s.episodes("s0", n.number).size > 1 }.map { it.contentId }
        assertTrue(unseen.isNotEmpty() && s.sent.map { it.first }.containsAll(unseen.filterNotNull()))
        assertEquals(before, s.stands("s0"))
        assertTrue(s.sent.size < before.count { !it.second })
    }

    @Test
    fun aFilmGetsItsPlaceBack() = runTest {
        for (on in listOf(true, false)) {
            val s = Server()
            val at = s.item("m0").resumeSeconds
            assertTrue(at > 0)
            val stood = WatchState.of(s, s.item("m0"))
            s.setWatched("m0", on)
            assertTrue(stood.restore(s, on).complete)
            assertEquals(at, s.item("m0").resumeSeconds, 0.0); assertFalse(s.item("m0").played)
        }
    }

    /** Watched before and begun again: both stand, and both come back. */
    @Test
    fun aRewatchKeepsItsMarkAndItsPlace() = runTest {
        val s = Server()
        s.demo.setWatched("m1", true); s.demo.putProgress(listOf(ResumePlace("m1", 900.0, 6000.0)))
        val stood = WatchState.of(s, s.item("m1"))
        s.demo.setWatched("m1", false)
        assertTrue(stood.restore(s, false).complete)
        assertTrue(s.item("m1").played); assertEquals(900.0, s.item("m1").resumeSeconds, 0.0)
    }

    @Test
    fun oneSeasonAndLooseEpisodesComeBack() = runTest {
        val s = Server()
        val season = s.seasons("s0").first { it.number == 3 }
        val before = s.stands("s0")
        val stood = WatchState.of(s, "s0", season)
        s.demo.setWatched(season.contentId!!, true)
        assertTrue(stood.restore(s, true).complete)
        assertEquals(before, s.stands("s0"))
        val some = s.episodes("s0", 3).take(6)
        val loose = WatchState.of(some)
        some.forEach { s.demo.setWatched(it.id, true) }
        assertTrue(loose.restore(s, true).complete)
        assertEquals(before, s.stands("s0"))
    }

    @Test
    fun aRefusalIsNamedAndStopsNothingElse() = runTest {
        val s = Server()
        val before = s.stands("s0")
        val stood = WatchState.of(s, "s0", s.seasons("s0").first { it.number == 3 })
        s.demo.setWatched("season:s0-3", true)
        s.refuse = setOf("s0e3x4")
        val o = stood.restore(s, true)
        assertEquals(listOf("s0e3x4"), o.marks); assertFalse(o.complete)
        assertEquals("Couldn\u2019t reach Silo. The mark has not changed back.", o.words)
        // The rest is back, and the refused one keeps no place beside a mark that is still there.
        assertEquals(before.filter { it.first != "s0e3x4" }, s.stands("s0").filter { it.first != "s0e3x4" })
        assertEquals(0.0, s.demo.episodes("s0", 3).first { it.id == "s0e3x4" }.resumeSeconds, 0.0)
    }

    @Test
    fun aLostPlaceIsSaid() = runTest {
        val s = Server()
        val stood = WatchState.of(s, s.item("m0"))
        s.demo.setWatched("m0", true)
        s.placesFail = true
        val o = stood.restore(s, true)
        assertEquals(WatchState.Outcome(places = listOf("m0")), o)
        assertEquals("Couldn\u2019t bring back where you stopped", o.words)
        assertFalse(s.item("m0").played)
    }

    /** With nothing read there is nothing to go back to: the caller hears of it before it marks. */
    @Test
    fun aSeriesThatCannotBeReadIsNotRemembered() = runTest {
        val demo = DemoCatalog(0)
        val s = object : Catalog by demo { override suspend fun episodes(seriesId: String, season: Int): List<Item> = throw SiloException(503, "Busy") }
        assertTrue(runCatching { WatchState.of(s, demo.item("s0")) }.exceptionOrNull() is SiloException)
    }
}
