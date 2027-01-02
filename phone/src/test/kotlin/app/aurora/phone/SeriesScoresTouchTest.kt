package app.aurora.phone

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import app.aurora.touch.SeriesSet
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** Episode scores on a series page: the tab, the grid, the best five, an episode's card, and the season's average on its chip. */
@OptIn(ExperimentalTestApi::class)
abstract class SeriesScoresTouchBase(device: String) : SeriesTouchBase(device, "scores") {
    private fun openScores() { start(); openSeries(); find(hasText("Episode scores") and hasClickAction()); tap("Episode scores"); waitFor("Series average") }

    @Test fun theGridStaysShutUntilItsTabIsTapped() {
        start(); openSeries()
        assertFalse("nothing of the grid before the tap", shows("Series average") || shows("Best episodes"))
        find(hasText("Episode scores") and hasClickAction()); tap("Episode scores"); waitFor("Series average")
        find("Every episode"); see(hasContentDescription("The lighter the shade", substring = true)); snap("grid")
        assertTrue("where the scores are from: ${all()}", shows("Scores from IMDb."))
        assertTrue("a cell says its season, its episode and its score", shows(hasContentDescription("Season 1, episode 7, 9.1, watched")))
        assertTrue("an episode the library lacks is there as an empty cell", shows(hasContentDescription("Season 3, episode 6, not in your library")))
        assertTrue("each season's average ends its line", listOf("Average 8.3", "Average 8.4").all { shows(hasContentDescription(it)) })
        assertTrue("the shades are explained, in words too", shows(hasContentDescription("The lighter the shade, the higher the score. An empty cell is an episode not in your library.")))
        assertTrue("nothing was asked of TVmaze: $asked", asked.isEmpty())
    }

    @Test fun theBestFiveStandOverTheGrid() {
        openScores()
        find("Best episodes"); see(hasContentDescription("Number 1, ", substring = true)); snap("best")
        val best = all().filter { it.startsWith("Number ") }
        assertTrue("the best first: $best", best.first().startsWith("Number 1, S") && "9.1" in best.first())
        assertTrue("$best", best.size in 1..5)
    }

    @Test fun aTapOnACellShowsTheEpisodeAndItsPlayButton() {
        openScores()
        val cell = hasContentDescription("Season 2, episode 2, 8.5, watched")
        find(cell); tap(cell); waitFor("Season average")
        snap("card")
        assertTrue("${all()}", shows("Season 2, episode 2") && shows("Margins") && shows("Aired 12 Mar 2021") && shows("IMDb"))
        tap("Play"); waitFor("Demo titles have no video")
        assertFalse("the card has closed", shows("Season average"))
    }

    @Test fun anEpisodeNotYetReachedKeepsItsNameBack() {
        openScores()
        rule.runOnUiThread { app.aurora.touch.Roaming.put(app.aurora.touch.Roaming.HIDE_TEXT, kotlinx.serialization.json.JsonPrimitive(true)) }
        val title = kotlinx.coroutines.runBlocking { graph.demoCatalog.episodes("s4", 4) }.first { it.episodeNumber == 3 }.title
        val cell = hasContentDescription("Season 4, episode 3, ", substring = true)
        find(cell); tap(cell); waitFor("Season average")
        snap("card-hidden")
        assertTrue("${all()}", all().any { it == "Episode 3" })
        assertFalse("its name would give the plot away", all().any { it == title })
        rule.runOnUiThread { app.aurora.touch.Roaming.put(app.aurora.touch.Roaming.HIDE_TEXT, kotlinx.serialization.json.JsonPrimitive(false)) }
    }

    @Test fun anEmptyCellSaysWhatIsMissing() {
        openScores()
        val cell = hasContentDescription("Season 3, episode 6, not in your library")
        find(cell); tap(cell); waitFor("Season 3, episode 6 is not in your library.")
        assertFalse("no card for what is not there", shows("Season average"))
    }

    @Test fun eachSeasonSaysItsAverageOnItsChip() {
        start(); openSeries()
        waitFor("Season 1 · 8.3"); find(hasContentDescription("Season 3", substring = true) and hasClickAction())
        see(hasContentDescription("Season 3", substring = true) and hasClickAction()); snap("seasons")
        assertTrue("${all()}", (1..4).all { n -> all().any { it.matches(Regex("Season $n · \\d\\.\\d.*")) } })
        assertTrue("the chip keeps its plain name for whoever looks for it", shows(hasText("Season 2") and hasClickAction()))
    }

    @Test fun turnedOffThePageIsAsItWas() {
        kept["prefs.p1.episodeScores"] = "false"
        start(); openSeries()
        assertFalse(SeriesSet.episodeScores)
        assertFalse("no tab: ${all()}", shows(hasText("Episode scores")))
        assertFalse("no average on a chip", all().any { it.matches(Regex("Season \\d · \\d\\.\\d.*")) })
        assertTrue("the gap is still told, for it is no score", all().any { "Episode 6 is missing" in it })
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneSeriesScoresTouchTest : SeriesScoresTouchBase("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletSeriesScoresTouchTest : SeriesScoresTouchBase("tablet")
