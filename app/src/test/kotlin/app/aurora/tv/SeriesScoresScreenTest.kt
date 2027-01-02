package app.aurora.tv

import androidx.compose.ui.input.key.Key
import app.aurora.silo.PlayRequest
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.Today
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

private val D = Key.DirectionDown
private val R = Key.DirectionRight
private val L = Key.DirectionLeft
private val OK = Key.Enter

/**
 * Episode scores, with the remote, on the demo's "The Ninth Precinct": four seasons of eight, season 1 and two of
 * season 2 watched, and episode 6 of season 3 not in the library.
 */
class SeriesScoresScreenTest : UseBase() {
    @Before fun day() { Today.now = { LocalDate.of(2026, 12, 9) } }
    @After fun today() { Today.now = { LocalDate.now() } }

    /** From Play down to the tabs and along them to the last. */
    private fun openScores() {
        show(Route.Details("s4")); settle(1500)
        keys(listOf(D), 600)
        var n = 0
        while (focusedLabel() != "Episode scores" && n++ < 8) keys(listOf(R), 300)
        assertEquals("the tabs end in the grid's door", "Episode scores", focusedLabel())
        keys(listOf(OK), 2500)
    }

    @Test fun theGridOpensFromItsTabOnTheEpisodeThatIsDue() {
        openScores()
        snap("058-scores-grid")
        assertTrue("${all()}", has("Series average"))
        assertTrue(has("Scores from IMDb."))
        assertTrue("where the viewer is up to: ${focusedLabel()}", focusedLabel().startsWith("Season 2, episode 3, "))
        assertTrue("a season's average ends its line", listOf("S1", "S2", "S3", "S4").all { s -> all().any { it == s } })
        assertTrue("the legend says what the shades mean", has("9 and up") && has("Not in your library"))
        assertTrue("no word runs out of its box: ${cut()}", cut().isEmpty())
    }

    @Test fun okShowsAnEpisodesCardAndBackReturnsToItsCell() {
        openScores()
        keys(listOf(L), 400)
        val cell = focusedLabel()
        assertTrue(cell, cell.startsWith("Season 2, episode 2, ") && cell.endsWith(", watched"))
        keys(listOf(OK), 1800)
        snap("058-scores-card")
        assertEquals("Play has the focus", "Play", focusedLabel())
        assertTrue("${all()}", has("Season 2, episode 2") && has("Aired ") && has("IMDb") && has("Season average"))
        back(1500)
        assertEquals("Back closes the card and the cell has focus again", cell, focusedLabel())
        back(2000)
        assertEquals("and once more returns to the tab", "Episode scores", focusedLabel())
    }

    @Test fun playOnTheCardPlaysThatEpisode() {
        openScores()
        keys(listOf(OK), 1800)
        assertEquals("the episode in progress offers to go on", "Resume", focusedLabel())
        keys(listOf(OK), 3000)
        assertEquals(listOf("Player"), panes())
        backOutOfPlayer(); settle(1500)
        assertEquals("back from the film, the card stands as it was left", "Resume", focusedLabel())
    }

    @Test fun anEpisodeTheLibraryLacksIsAnEmptyCellThatSaysSo() {
        openScores()
        keys(listOf(D, R, R, R), 600)
        snap("058-scores-gap")
        assertEquals("Season 3, episode 6, not in your library", focusedLabel())
        keys(listOf(OK), 900)
        assertEquals("Season 3, episode 6 is not in your library.", app.aurora.tv.ui.components.Toast.message)
        assertFalse("no card for what is not there", has("Season average"))
    }

    @Test fun anEpisodeNotYetReachedKeepsItsNameBack() {
        val title = kotlinx.coroutines.runBlocking { graph.catalog.episodes("s4", 4) }.first { it.episodeNumber == 3 }.title
        openScores()
        keys(listOf(D, D), 600)
        assertTrue(focusedLabel(), focusedLabel().startsWith("Season 4, episode 3, "))
        keys(listOf(OK), 1800)
        snap("058-scores-card-hidden")
        assertTrue("${all()}", all().any { it == "Episode 3" })
        assertFalse("its name would give the plot away", has(title))
        // With the shield down the name shows.
        back(1200); graph.settings.spoilerSafe = false
        keys(listOf(OK), 1800)
        assertTrue("${all()}", has(title))
    }

    @Test fun theBestFiveStandOverTheGrid() {
        openScores()
        assertTrue("${all()}", has("Best episodes"))
        // Up from the season that is due, past the one above it, to the line of the best.
        var n = 0
        while (!focusedLabel().startsWith("Number ") && n++ < 4) keys(listOf(Key.DirectionUp), 400)
        assertTrue("Up from the grid reaches them: ${focusedLabel()}", focusedLabel().startsWith("Number "))
        n = 0
        while (!focusedLabel().startsWith("Number 1, S") && n++ < 5) keys(listOf(Key.DirectionLeft), 400)
        assertTrue("the best of them first: ${focusedLabel()}", focusedLabel().startsWith("Number 1, S"))
        keys(listOf(R), 600)
        assertTrue(focusedLabel(), focusedLabel().startsWith("Number 2, S"))
        val left = focusedLabel()
        snap("058-scores-best")
        keys(listOf(OK), 1800)
        assertEquals("OK opens that episode's card, with Play in focus", "Play", focusedLabel())
        assertTrue("${all()}", has("Season average"))
        back(1500)
        assertEquals("Back closes the card and the one left has focus again", left, focusedLabel())
        keys(listOf(D), 600)
        assertTrue("Down is the grid again: ${focusedLabel()}", focusedLabel().startsWith("Season 1, episode "))
        assertTrue("no word runs out of its box: ${cut()}", cut().isEmpty())
    }

    @Test fun theEpisodesStayThePagesLastRow() {
        show(Route.Details("s4")); settle(2500)
        keys(listOf(D, D, D, D), 1200)
        assertTrue("Down past the episodes stays on them: ${focusedLabel()}", focusedLabel().startsWith("Episode"))
        assertFalse("${all()}", has("Best episodes"))
    }

    @Test fun seasonsSayTheirAverageOnTheirChips() {
        show(Route.Details("s4")); settle(2500)
        keys(listOf(D, D, Key.DirectionUp), 1200)
        snap("058-scores-seasons")
        val chips = all().filter { it.startsWith("Season ") && " · " in it }
        assertTrue("$chips", (1..4).all { n -> chips.any { it.matches(Regex("Season $n · \\d\\.\\d.*")) } })
    }

    @Test fun theAllEpisodesListEndsEachSeasonInItsAverage() {
        show(Route.Details("s4")); settle(2500)
        keys(listOf(D, OK), 2500)
        snap("058-scores-all-episodes")
        assertTrue("${all()}", all().count { it.matches(Regex("\\d\\.\\d")) } >= 4)
    }

    @Test fun thePauseCardSaysTheEpisodesScoreAndTheSeriesAverage() {
        play("s4e2x3", 600.0); keys(listOf(OK), 500); settle(16_000)
        snap("058-scores-pause")
        assertTrue("${all()}", has("OK plays on"))
        assertTrue("${all()}", all().any { it.matches(Regex("IMDb \\d\\.\\d, series average \\d\\.\\d")) })
    }

    @Test fun aFilmsPauseCardHasNoSuchLine() {
        play("m0", 3000.0); keys(listOf(OK), 500); settle(16_000)
        assertTrue(has("OK plays on"))
        assertFalse("${all()}", has("series average"))
    }

    @Test fun turnedOffThePageIsAsItWas() {
        graph.settings.episodeScores = false
        show(Route.Details("s4")); settle(2500)
        assertFalse("${all()}", has("Episode scores"))
        keys(listOf(D, D, D), 1200)
        assertFalse(has("Best episodes"))
        keys(listOf(Key.DirectionUp), 900)
        assertTrue("the seasons keep their plain names: ${all()}", all().any { it == "Season 1" })
    }

    @Test fun aChildsPagesHaveNoScores() {
        graph.settings.kidsMode = "on"; graph.kidsChanged()
        try {
            val series = kotlinx.coroutines.runBlocking { graph.catalog.home().flatMap { it.items }.firstOrNull { it.isSeries || it.isEpisode } }
            org.junit.Assume.assumeNotNull(series)
            show(Route.Details(series!!.detailTarget)); settle(2500)
            assertFalse("${all()}", has("Episode scores") || has("Best episodes"))
        } finally { graph.settings.kidsMode = "off"; graph.kidsChanged() }
    }

    @Test fun aFilmHasNoSuchTab() {
        show(Route.Details("m0")); settle(2000)
        assertFalse(has("Episode scores"))
    }
}
