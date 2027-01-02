package app.aurora.silo.title

import app.aurora.silo.ExternalRating
import app.aurora.silo.Item
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VerdictTest {
    private val today = LocalDate(2027, 1, 1)
    private fun film(critics: Int? = null, audience: Int? = null, imdb: Double? = null, year: Int = 2020) = Item("m", "movie", "A Film", year = year, ratingRtCritic = critics, ratingRtAudience = audience, ratingImdb = imdb)
    private fun series(status: String?, seasons: Int, episodes: Int, critics: Int? = null, audience: Int? = null, imdb: Double? = null) =
        Item("s", "series", "A Series", year = 2020, showStatus = status, seasonCount = seasons, episodeCount = episodes, ratingRtCritic = critics, ratingRtAudience = audience, ratingImdb = imdb)
    private fun of(i: Item, more: List<ExternalRating> = emptyList()) = Verdicts.of(i, more, today)

    @Test fun acclaimedNeedsCriticsAndAudiencesBoth() {
        assertEquals(Verdict.Acclaimed, of(film(90, 85)))
        assertNull(of(film(89, 95)))
        assertNull(of(film(95, 84)))
        assertNull(of(film(95, null)))
        // IMDb 8.0 stands for a missing Popcornmeter, a Metascore of 81 for a missing Tomatometer.
        assertEquals(Verdict.Acclaimed, of(film(93, null, 8.0)))
        assertNull(of(film(93, null, 7.9)))
        assertEquals(Verdict.Acclaimed, of(film(null, 90).copy(ratings = listOf(ExternalRating("metacritic", "Metascore", 81.0, "81"), ExternalRating("rt_audience", "Popcornmeter", 90.0, "90%")))))
        assertNull(of(film(null, 90).copy(ratings = listOf(ExternalRating("metacritic", "Metascore", 80.0, "80"), ExternalRating("rt_audience", "Popcornmeter", 90.0, "90%")))))
    }

    @Test fun aGapOfTwentyPointsNamesWhoLikedItMore() {
        assertEquals(Verdict.CrowdPleaser, of(film(60, 80)))
        assertNull(of(film(61, 80)))
        assertNull(of(film(40, 79)))
        assertEquals(Verdict.CriticsFavourite, of(film(85, 65)))
        assertNull(of(film(85, 66)))
        assertNull(of(film(84, 50)))
        // Scores of two sites are not on one scale: IMDb is no Popcornmeter here.
        assertNull(of(film(50, null, 8.5)))
    }

    @Test fun aCultClassicIsOldModestWithCriticsAndLoved() {
        assertEquals(Verdict.CultClassic, of(film(55, 88, year = 2002)))
        // Twenty-four years old: a crowd-pleaser still.
        assertEquals(Verdict.CrowdPleaser, of(film(55, 88, year = 2003)))
        assertNull(of(film(72, 88, year = 1990)))
        assertEquals(Verdict.CrowdPleaser, of(film(20, 88, year = 1990)))
        assertNull(of(film(55, 79, year = 1990)))
        // The year of the release date serves where the card has no year.
        assertEquals(Verdict.CultClassic, of(Item("m", "movie", "A Film", releaseDate = "1984-06-08", ratingRtCritic = 60, ratingRtAudience = 81)))
    }

    @Test fun cancelledTooSoonIsShortCancelledAndLiked() {
        assertEquals(Verdict.CancelledTooSoon, of(series("cancelled", 1, 14, audience = 80)))
        assertEquals(Verdict.CancelledTooSoon, of(series("Canceled", 3, 30, imdb = 8.0)))
        assertNull(of(series("cancelled", 4, 40, audience = 70, critics = 70)))
        assertNull(of(series("cancelled", 2, 20, audience = 79, imdb = 7.9)))
        assertNull(of(series("ended", 2, 20, audience = 82, critics = 75)))
        // It beats the score verdicts: it says more.
        assertEquals(Verdict.CancelledTooSoon, of(series("cancelled", 2, 20, critics = 96, audience = 95)))
    }

    @Test fun aMiniseriesIsOneShortFinishedSeason() {
        assertEquals(Verdict.Miniseries, of(series("ended", 1, 10)))
        assertEquals(Verdict.Miniseries, of(series("Ended", 1, 4)))
        assertNull(of(series("ended", 1, 11)))
        assertNull(of(series("ended", 2, 8)))
        assertNull(of(series("returning", 1, 6)))
        assertNull(of(series("Returning Series", 1, 6)))
        assertNull(of(series(null, 1, 6)))
        assertNull(of(series("ended", 1, 0)))
        // An acclaimed one says Acclaimed.
        assertEquals(Verdict.Acclaimed, of(series("ended", 1, 6, critics = 97, audience = 93)))
    }

    @Test fun aHiddenGemNeedsVoteCountsWhichOnlyMdbListGives() {
        val few = listOf(ExternalRating("imdb", "IMDb", 78.0, "7.8", votes = 4_200))
        assertEquals(Verdict.HiddenGem, of(film(imdb = 7.8), few))
        assertEquals(Verdict.HiddenGem, of(film(82, 80, imdb = 7.8), few))
        // Without a count there is no such verdict, however good the score.
        assertNull(of(film(imdb = 7.8)))
        assertNull(of(film(imdb = 7.8), listOf(ExternalRating("imdb", "IMDb", 78.0, "7.8"))))
        assertNull(of(film(imdb = 7.8), listOf(ExternalRating("imdb", "IMDb", 78.0, "7.8", votes = 20_000))))
        assertNull(of(film(imdb = 7.4), listOf(ExternalRating("imdb", "IMDb", 74.0, "7.4", votes = 900))))
        assertNull(of(film(55, 70), few.map { it.copy(score = 78.0) }))
        // The scores MDBList gave may already stand on the card.
        assertEquals(Verdict.HiddenGem, of(film().copy(ratings = few)))
    }

    @Test fun anEpisodeAndATitleWithoutScoresGetNone() {
        assertNull(of(Item("e", "episode", "Nine", ratingRtCritic = 99, ratingRtAudience = 99)))
        assertNull(of(film()))
        assertNull(of(Item("m")))
    }

    @Test fun everyWayOfSpellingAStatusIsRead() {
        assertEquals(ShowState.Returning, ShowState.of("returning")); assertEquals(ShowState.Returning, ShowState.of("Returning Series")); assertEquals(ShowState.Returning, ShowState.of(" Continuing "))
        assertEquals(ShowState.Ended, ShowState.of("Ended")); assertEquals(ShowState.Cancelled, ShowState.of("cancelled")); assertEquals(ShowState.Cancelled, ShowState.of("Canceled"))
        assertEquals(ShowState.InProduction, ShowState.of("in_production")); assertEquals(ShowState.Upcoming, ShowState.of("planned"))
        assertNull(ShowState.of("")); assertNull(ShowState.of(null)); assertNull(ShowState.of("on hiatus"))
    }
}
