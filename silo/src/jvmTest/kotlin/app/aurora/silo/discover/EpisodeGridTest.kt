package app.aurora.silo.discover

import app.aurora.silo.Catalog
import app.aurora.silo.DemoCatalog
import app.aurora.silo.Item
import app.aurora.silo.Season
import app.aurora.silo.UserState
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class EpisodeGridTest {
    private fun ep(season: Int, n: Int, imdb: Double? = null, tmdb: Double? = null, end: Int? = null, played: Boolean = false, labels: String? = null) =
        Item("e${season}x$n", "episode", "Episode $n", seriesId = "s", seasonNumber = season, episodeNumber = n, episodeNumberEnd = end, ratingImdb = imdb, ratingTmdb = tmdb,
            runtime = 40, userState = UserState(played = played), episodeLabels = labels)
    private fun series(vararg seasons: Pair<Int, List<Item>>) = SeriesEpisodes("s", seasons.map { (n, l) -> Season(n, isSpecials = n == 0) to l })
    private val today = LocalDate(2027, 1, 1)

    // ---- Scores

    @Test fun imdbComesFirstAndTmdbStandsInWhereItHasNone() {
        assertEquals(EpisodeScore(8.3, ScoreFrom.Imdb), ep(1, 1, 8.3, 7.9).episodeScore())
        assertEquals(EpisodeScore(7.9, ScoreFrom.Tmdb), ep(1, 1, null, 7.9).episodeScore())
        assertEquals("Silo writes 0 for no score", EpisodeScore(7.9, ScoreFrom.Tmdb), ep(1, 1, 0.0, 7.9).episodeScore())
        assertNull(ep(1, 1).episodeScore())
        assertNull("a score past ten is not a score", ep(1, 1, 84.0).episodeScore())
        assertEquals("8.0", EpisodeScore(8.0, ScoreFrom.Imdb).text)
        assertEquals("8.3", EpisodeGrids.write(8.25))
    }

    @Test fun averagesAreOfTheScoredEpisodesAlone() {
        val g = EpisodeGrids.build(series(1 to listOf(ep(1, 1, 8.0), ep(1, 2, 9.0), ep(1, 3)), 2 to listOf(ep(2, 1, 6.0))))
        assertEquals(8.5, g.rows[0].average!!, 1e-9)
        assertEquals(6.0, g.rows[1].average!!, 1e-9)
        assertEquals("every episode counts once, not every season", 23.0 / 3, g.average!!, 1e-9)
        assertEquals(3, g.scored)
        assertEquals(3, g.widest)
        assertEquals("Scores from IMDb.", g.source)
    }

    @Test fun aSeriesWithNoScoresHasNoAverageAndNoSource() {
        val g = EpisodeGrids.build(series(1 to listOf(ep(1, 1), ep(1, 2))))
        assertNull(g.average); assertNull(g.rows[0].average); assertNull(g.source)
        assertTrue(g.best.isEmpty())
        assertNull(g.pauseLine("e1x1"))
        assertTrue("nothing read, nothing drawn", EpisodeGrids.build(series()).rows.isEmpty())
    }

    @Test fun whoseScoresTheyAreIsSaid() {
        assertEquals("Scores from TMDB.", EpisodeGrids.build(series(1 to listOf(ep(1, 1, tmdb = 7.0)))).source)
        val mixed = EpisodeGrids.build(series(1 to listOf(ep(1, 1, 8.0), ep(1, 2, tmdb = 7.0))))
        assertEquals("Scores from IMDb, and from TMDB where IMDb has none.", mixed.source)
        assertEquals("IMDb 8.0, series average 7.5", mixed.pauseLine("e1x1"))
        assertEquals("TMDB 7.0, series average 7.5", mixed.pauseLine("e1x2"))
    }

    @Test fun theBestFiveNeedEightScoredEpisodes() {
        val seven = series(1 to (1..7).map { ep(1, it, 7.0 + it / 10.0) })
        assertTrue(EpisodeGrids.build(seven).best.isEmpty())
        val g = EpisodeGrids.build(series(1 to (1..5).map { ep(1, it, 7.0 + it / 10.0) }, 2 to (1..4).map { ep(2, it, 7.5) }, 0 to listOf(ep(0, 1, 9.9))))
        assertEquals("best first, the earlier of two equals first, and no special", listOf("e1x5", "e2x1", "e2x2", "e2x3", "e2x4"), g.best.map { it.id })
        assertEquals("the specials stand outside the series average", (7.1 + 7.2 + 7.3 + 7.4 + 7.5 + 7.5 * 4) / 9, g.average!!, 1e-9)
    }

    @Test fun shadesGoOneWayFromDarkToLight() {
        assertEquals(listOf(0, 0, 1, 2, 3, 3, 4, 4, 5, 5), listOf(0.5, 4.9, 5.0, 6.9, 7.0, 7.9, 8.0, 8.9, 9.0, 10.0).map(EpisodeGrids::band))
        fun light(argb: Long) = 0.2126 * (argb shr 16 and 0xFF) + 0.7152 * (argb shr 8 and 0xFF) + 0.0722 * (argb and 0xFF)
        val l = EpisodeGrids.TINTS.map(::light)
        assertEquals("one shade for each band", 6, l.size)
        assertEquals("each shade lighter than the one before, so the order reads without telling colours apart", l.sorted(), l)
        assertTrue(l.zipWithNext().all { (a, b) -> b - a > 8 })
        // The figure on each shade reads: dark on the light ones, light on the dark ones.
        EpisodeGrids.TINTS.forEachIndexed { i, t ->
            val ink = light(if (EpisodeGrids.darkInk(i)) EpisodeGrids.INK_DARK else EpisodeGrids.INK_LIGHT)
            assertTrue("band $i", kotlin.math.abs(ink - light(t)) > 110)
        }
    }

    // ---- Gaps in the numbering

    @Test fun aGapInTheNumbersIsAMissingEpisode() {
        val g = EpisodeGrids.build(series(1 to ((1..5) + (7..13)).map { ep(1, it, 8.0) }))
        val row = g.rows.single()
        assertEquals(listOf(6), row.missing)
        assertEquals("Episode 6 is missing", row.note)
        assertEquals(13, row.cells.size)
        assertTrue(row.cells[5].missing); assertEquals(6, row.cells[5].number); assertNull(row.cells[5].score)
        assertNull("without a guide nobody knows how many there are", row.count)
        assertFalse("and nothing is called complete", row.complete)
        assertFalse(EpisodeGrids.build(series(1 to (1..13).map { ep(1, it) })).rows.single().complete)
        assertEquals(12, row.have)
    }

    @Test fun aTabSaysItShortAndACountStandsInForTheSentence() {
        val one = EpisodeGrids.build(series(1 to ((1..5) + (7..8)).map { ep(1, it, 8.0) })).rows.single()
        assertEquals("8.0 · Episode 6 is missing", one.mark(scores = true))
        assertEquals("Episode 6 is missing", one.mark(scores = false))
        val many = EpisodeGrids.build(series(1 to listOf(ep(1, 1), ep(1, 5)))).rows.single()
        assertEquals("Episodes 2 to 4 are missing", many.note)
        assertEquals("3 episodes are missing", many.mark(scores = true))
    }

    @Test fun episodesNotYetReachedAreAhead() {
        val s = series(1 to listOf(ep(1, 1, played = true), ep(1, 2), ep(1, 3), ep(1, 4, played = true)), 0 to listOf(ep(0, 1)))
        assertFalse("watched", s.ahead("e1x1")); assertFalse("the one that is due", s.ahead("e1x2")); assertTrue(s.ahead("e1x3"))
        assertFalse("watched out of order", s.ahead("e1x4")); assertFalse("a special has no place in the order", s.ahead("e0x1")); assertFalse(s.ahead("nobody"))
    }

    @Test fun missingEpisodesAreSaidInPlainWords() {
        assertNull(EpisodeGrids.missingWords(emptyList()))
        assertEquals("Episode 6 is missing", EpisodeGrids.missingWords(listOf(6)))
        assertEquals("Episodes 6 and 7 are missing", EpisodeGrids.missingWords(listOf(7, 6)))
        assertEquals("Episodes 6 to 8 are missing", EpisodeGrids.missingWords(listOf(6, 7, 8)))
        assertEquals("Episodes 2, 6 and 7 are missing", EpisodeGrids.missingWords(listOf(2, 6, 7)))
        assertEquals("Episodes 1 to 3 and 9 are missing", EpisodeGrids.missingWords(listOf(1, 2, 3, 9)))
        assertEquals("Episodes 2, 4 and 6 are missing", EpisodeGrids.missingWords(listOf(2, 4, 6)))
        assertEquals("4 episodes are missing", EpisodeGrids.missingWords(listOf(2, 4, 6, 8)))
    }

    @Test fun aSeasonThatStartsLateLacksItsFirstEpisodes() {
        assertEquals(listOf(1, 2), EpisodeGrids.build(series(1 to listOf(ep(1, 3), ep(1, 4)))).rows.single().missing)
    }

    @Test fun aSeasonWhoseNumbersRunOnHasNoGapAtItsStart() {
        val g = EpisodeGrids.build(series(1 to (1..12).map { ep(1, it) }, 2 to ((13..15) + (17..24)).map { ep(2, it) }))
        assertTrue(g.rows[0].missing.isEmpty())
        assertEquals("only the hole inside it", listOf(16), g.rows[1].missing)
    }

    @Test fun aDoubleEpisodeHoldsBothItsNumbers() {
        val g = EpisodeGrids.build(series(1 to listOf(ep(1, 1, end = 2), ep(1, 3))))
        assertTrue(g.rows.single().missing.isEmpty())
        assertEquals(2, g.rows.single().cells.size)
    }

    @Test fun specialsDailyShowsAndWildNumbersClaimNoGaps() {
        assertTrue("specials have no order to have gaps in", EpisodeGrids.build(series(0 to listOf(ep(0, 2), ep(0, 9)))).rows.single().missing.isEmpty())
        assertTrue("a daily show goes by date", EpisodeGrids.build(series(1 to listOf(ep(1, 3, labels = "air_date"), ep(1, 40, labels = "air_date")))).rows.single().missing.isEmpty())
        assertTrue("numbers that are years or codes", EpisodeGrids.build(series(1 to listOf(ep(1, 1), ep(1, 2024)))).rows.single().missing.isEmpty())
        val unnumbered = Item("x", "episode", "No number", seriesId = "s", seasonNumber = 1)
        assertTrue(EpisodeGrids.build(series(1 to listOf(unnumbered))).rows.single().missing.isEmpty())
    }

    // ---- With an episode guide

    private fun guide(vararg e: Triple<Int, Int, String?>) = EpisodeGuide(e.map { AiredEpisode(it.first, it.second, it.third) })

    @Test fun withAGuideASeasonSaysHowManyOfItsAiredEpisodesAreHere() {
        val lib = series(1 to (1..11).map { ep(1, it) }, 2 to (1..3).map { ep(2, it) })
        val g = guide(*((1..13).map { Triple(1, it, "2020-01-01") } + (1..3).map { Triple(2, it, "2026-12-0$it") } + listOf(Triple(2, 4, "2027-01-08"), Triple(2, 5, null))).toTypedArray())
        val grid = EpisodeGrids.build(lib, g, today)
        assertEquals("11 of 13", grid.rows[0].count)
        assertEquals(listOf(12, 13), grid.rows[0].missing)
        assertEquals("Episodes 12 and 13 are missing", grid.rows[0].note)
        assertEquals(13, grid.rows[0].cells.size)
        assertFalse(grid.rows[0].complete)
        assertEquals("episodes not yet aired, and those with no day yet, are left out", "3 of 3", grid.rows[1].count)
        assertTrue(grid.rows[1].complete)
        assertEquals("8.1 · 11 of 13", grid.rows[0].copy(average = 8.12).mark(scores = true))
        assertEquals("11 of 13", grid.rows[0].copy(average = 8.12).mark(scores = false))
        assertNull(EpisodeGrids.build(lib).rows[0].mark(scores = true))
    }

    @Test fun anEpisodeThatAirsTodayHasAired() {
        val grid = EpisodeGrids.build(series(1 to listOf(ep(1, 1))), guide(Triple(1, 1, "2026-12-25"), Triple(1, 2, "2027-01-01"), Triple(1, 3, "2027-01-02")), today)
        assertEquals("1 of 2", grid.rows.single().count)
    }

    @Test fun aLibraryNumberedAnotherWayIsLeftToItsOwnGaps() {
        // The guide has ten in season 1. The library holds number 14: DVD order, or counted on. No claim from the guide.
        val odd = EpisodeGrids.build(series(1 to listOf(ep(1, 1), ep(1, 2), ep(1, 14))), guide(*(1..10).map { Triple(1, it, "2020-01-01") }.toTypedArray()), today)
        assertNull(odd.rows.single().count)
        assertEquals("the gaps in its own numbers stay", (3..13).toList(), odd.rows.single().missing)
        // A season the guide does not know at all.
        assertNull(EpisodeGrids.build(series(3 to listOf(ep(3, 1))), guide(Triple(1, 1, "2020-01-01")), today).rows.single().count)
        // A guide and no day to count from: nothing is claimed.
        assertNull(EpisodeGrids.build(series(1 to listOf(ep(1, 1))), guide(Triple(1, 1, "2020-01-01")), null).rows.single().count)
    }

    // ---- Reading and keeping

    @Test fun seasonsAreReadFourAtOnceAndSpecialsGoLast() = runBlocking {
        val now = AtomicInteger(); val most = AtomicInteger(); val asked = AtomicInteger()
        val house = object : Catalog by DemoCatalog() {
            override suspend fun seasons(seriesId: String) = listOf(Season(0, isSpecials = true)) + (1..9).map { Season(it) }
            override suspend fun episodes(seriesId: String, season: Int): List<Item> {
                asked.incrementAndGet()
                most.accumulateAndGet(now.incrementAndGet(), ::maxOf); delay(30); now.decrementAndGet()
                return listOf(ep(season, 1, 7.0 + season / 10.0))
            }
        }
        val read = EpisodeGrids.read(house, "s")
        assertEquals((1..9).toList() + 0, read.seasons.map { it.first.number })
        assertEquals("each season with its own episodes", (1..9).toList() + 0, read.seasons.map { it.second.single().seasonNumber })
        assertTrue("never more than four questions at once, was ${most.get()}", most.get() in 2..4)
        assertEquals(9, read.numbered.size)

        var clock = 0L
        val shelf = SeriesShelf(keepMs = 1000) { clock }
        val first = shelf.get(house, "p1|0", "s")
        assertEquals(20, asked.get())
        assertSame("a second page asks nothing", first, shelf.get(house, "p1|0", "s"))
        assertSame(first, shelf.now("p1|0", "s"))
        assertEquals(20, asked.get())
        assertNull("another profile's reading is not this one's", shelf.now("p2|0", "s"))
        clock = 1001
        assertNull("kept for a while, not for good", shelf.now("p1|0", "s"))
        assertSame("what came before what is known however old the reading", first, shelf.last("s"))
        assertSame(first, shelf.seriesOf("e3x1"))
        assertNull(shelf.seriesOf("nobody"))
        shelf.get(house, "p1|0", "s")
        assertEquals(30, asked.get())
    }

    @Test fun theDemoLibraryHasScoresAndOneGap() = runBlocking {
        val demo = DemoCatalog()
        val grid = EpisodeGrids.build(EpisodeGrids.read(demo, "s4"))
        assertEquals(4, grid.rows.size)
        assertEquals("Episode 6 is missing", grid.row(3)?.note)
        assertEquals(listOf<String?>(null, null, null), listOf(1, 2, 4).map { grid.row(it)?.note })
        assertEquals(31, grid.scored)
        assertEquals(5, grid.best.size)
        assertTrue(grid.average!! in 7.5..9.0)
        assertEquals("Scores from IMDb.", grid.source)
        assertEquals("one series has episodes IMDb holds no score for", "Scores from IMDb, and from TMDB where IMDb has none.", EpisodeGrids.build(EpisodeGrids.read(demo, "s1")).source)
        val told = EpisodeGrids.build(EpisodeGrids.read(demo, "s4"), TvMaze.demo(EpisodeGrids.read(demo, "s4"), today), today)
        assertEquals(listOf("8 of 8", "8 of 8", "7 of 8", "8 of 9"), told.rows.map { it.count })
    }
}
