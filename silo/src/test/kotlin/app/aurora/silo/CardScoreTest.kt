package app.aurora.silo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The one score a card draws, by the setting's four choices. */
class CardScoreTest {
    private val film = Item(id = "m", type = "movie", title = "Heat", ratingImdb = 8.34, ratingRtCritic = 87, ratingTmdb = 7.9)

    @Test fun eachChoiceTakesItsOwnScore() {
        assertEquals("8.3", film.cardScore("imdb"))
        assertEquals("87%", film.cardScore("rt"))
        assertEquals("IMDb leads the best choice", "8.3", film.cardScore("best"))
        assertNull(film.cardScore("off"))
        assertNull("an unknown choice draws nothing", film.cardScore("stars"))
    }

    @Test fun bestFallsThroughToWhatTheServerHolds() {
        assertEquals("87%", film.copy(ratingImdb = null).cardScore("best"))
        assertEquals("7.9", film.copy(ratingImdb = null, ratingRtCritic = null).cardScore("best"))
        assertNull(film.copy(ratingImdb = null, ratingRtCritic = null, ratingTmdb = null).cardScore("best"))
    }

    @Test fun aMissingScoreDrawsNothingRatherThanAnotherSource() {
        assertNull(film.copy(ratingImdb = null).cardScore("imdb"))
        assertNull(film.copy(ratingRtCritic = null).cardScore("rt"))
        assertNull("a zero is no score", film.copy(ratingImdb = 0.0).cardScore("imdb"))
        assertEquals("a Tomatometer of zero is a real score", "0%", film.copy(ratingRtCritic = 0).cardScore("rt"))
    }

    @Test fun episodesDrawNone() {
        assertNull(film.copy(type = "episode").cardScore("best"))
    }
}
