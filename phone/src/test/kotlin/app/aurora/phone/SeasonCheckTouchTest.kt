package app.aurora.phone

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import app.aurora.touch.SeriesSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/**
 * Complete or not. Season 3 of the demo's "The Ninth Precinct" holds episodes 1 to 5, 7 and 8. Silo's own data shows
 * the gap; with the TVmaze setting on, each season says how many of its aired episodes are here.
 */
@OptIn(ExperimentalTestApi::class)
abstract class SeasonCheckTouchBase(device: String) : SeriesTouchBase(device, "complete") {
    private fun season(n: Int) { val chip = hasContentDescription("Season $n", substring = true) and hasClickAction(); find(chip); tap(chip); rule.waitForIdle() }

    @Test fun aGapInTheNumbersStandsOnTheSeasonsChipAndUnderIt() {
        start(); openSeries()
        waitFor("Season 3 · 8.4 · Episode 6 is missing")
        season(3); waitFor("Episode 6 is missing.")
        see("Episode 6 is missing."); snap("gap")
        assertTrue("a season with nothing missing says nothing of it: ${all()}", all().any { it.matches(Regex("Season 1 · \\d\\.\\d")) })
        assertFalse("and nothing is called complete without a guide", shows(" of 8") || shows("aired episodes"))
        assertTrue("nothing was asked of TVmaze: $asked", asked.isEmpty())
    }

    @Test fun withTheGuideEachSeasonSaysHowManyOfItsAiredEpisodesAreHere() {
        kept["prefs.p1.tvmazeCheck"] = "true"
        start(); openSeries()
        waitFor("Season 1 · 8.3 · 8 of 8")
        season(4); waitFor("8 of 9 aired episodes are here.")
        see("8 of 9 aired episodes are here."); snap("guide-chips")
        assertTrue("${all()}", all().any { it.matches(Regex("Season 3 · \\d\\.\\d · 7 of 8")) })
        assertTrue("an aired episode the library lacks, and one that airs next year left out: ${all()}", all().any { it.matches(Regex("Season 4 · \\d\\.\\d · 8 of 9")) })
        season(1); waitFor("All 8 of 8 aired episodes are here.")
        assertTrue("the demo makes its guide up and asks nobody: $asked", asked.isEmpty())
    }

    @Test fun theGridDrawsAnAiredEpisodeTheLibraryLacksAsAnEmptyCell() {
        kept["prefs.p1.tvmazeCheck"] = "true"
        start(); openSeries()
        find(hasText("Episode scores") and hasClickAction()); tap("Episode scores"); waitFor("Series average")
        find("Every episode"); see(hasContentDescription("The lighter the shade", substring = true)); snap("guide-grid")
        assertTrue("the data is named where it is used: ${all()}", shows("Episode lists from TVmaze."))
        assertTrue(shows(hasContentDescription("Season 4, episode 9, not in your library")))
        assertFalse("what has not aired yet is no gap", shows(hasContentDescription("Season 4, episode 10", substring = true)))
    }

    @Test fun theCheckIsOffUntilTheViewerTurnsItOnAndSaysWhatLeavesTheHouse() {
        start()
        assertFalse("off until the viewer turns it on", SeriesSet.tvmazeCheck)
        openTitleSettings()
        for (name in listOf(SeriesSet.SCORES, SeriesSet.TIME_LEFT, SeriesSet.PREVIOUSLY, SeriesSet.TVMAZE)) { find(hasText(name)); assertTrue(name, shows(hasText(name))) }
        val how = hasContentDescription("How it works: ${SeriesSet.TVMAZE}")
        find(how); snapNow("settings")
        find(how)
        assertTrue("what leaves the house stands under the setting, unfolded: ${all()}", shows(hasText("Sends the series’ IMDb number to TVmaze to learn how many episodes each season has.")))
        // No looking about from here: a list that is searched for words it does not hold yet scrolls, and the fold shuts.
        tap(how); waitFor("Episode lists from TVmaze."); snapNow("setting")
        assertTrue("the licence asks for the name: ${all()}", shows("Nothing else leaves this device."))
        assertFalse("reading about it turns nothing on", SeriesSet.tvmazeCheck)
        find(hasText(SeriesSet.TVMAZE)); tap(hasText(SeriesSet.TVMAZE)); rule.waitForIdle()
        rule.waitUntil(5_000) { rule.waitForIdle(); SeriesSet.tvmazeCheck }
        assertEquals("true", kept["prefs.p1.tvmazeCheck"])
    }

    @Test fun settingsSearchFindsAllFour() {
        val finds = app.aurora.touch.SettingsPages.finds.filter { it.title in setOf(SeriesSet.SCORES, SeriesSet.TIME_LEFT, SeriesSet.PREVIOUSLY, SeriesSet.TVMAZE) }
        assertEquals("each is in the list that Search settings reads", 4, finds.size)
        assertTrue(finds.all { it.page == "title-pages" })
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneSeasonCheckTouchTest : SeasonCheckTouchBase("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletSeasonCheckTouchTest : SeasonCheckTouchBase("tablet")
