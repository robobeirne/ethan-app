package app.aurora.tv

import app.aurora.tv.ui.screens.SCORE_SORTS
import app.aurora.tv.ui.screens.TRAILER_ORIGIN
import app.aurora.tv.ui.screens.gridSorts
import app.aurora.tv.ui.screens.safeVideoId
import app.aurora.tv.ui.screens.trailerPage
import app.aurora.tv.ui.screens.withScores
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrailerAndScoresTest {
    @Test fun onlyRealVideoIdsReachThePage() {
        assertEquals("dQw4w9WgXcQ", safeVideoId(" dQw4w9WgXcQ "))
        assertNull(safeVideoId("abc');alert(1);//"))
        assertNull(safeVideoId(""))
    }

    @Test fun thePageNamesItsOriginForYouTube() {
        val page = trailerPage("dQw4w9WgXcQ")
        assertTrue(page.contains("videoId:'dQw4w9WgXcQ'"))
        assertTrue(page.contains("origin:'$TRAILER_ORIGIN'"))
        assertTrue(page.contains("https://www.youtube.com/iframe_api"))
    }

    @Test fun tmdbIsASortEverywhere() {
        assertTrue("rating_tmdb" in SCORE_SORTS)
        assertTrue(gridSorts("movies").any { it.first == "rating_tmdb" })
        assertTrue(gridSorts("series").any { it.first == "rating_tmdb" })
    }

    @Test fun whileCheckingIMDbAndTMDBStay() {
        val sorts = listOf("title" to "A to Z", "rating_imdb" to "IMDb", "rating_tmdb" to "TMDB", "rating_rt_critic" to "Tomatometer")
        assertEquals(listOf("title", "rating_imdb", "rating_tmdb"), withScores(sorts, null).map { it.first })
        // A server without IMDb data keeps TMDB.
        assertEquals(listOf("title", "rating_tmdb"), withScores(sorts, setOf("rating_tmdb")).map { it.first })
    }
}
