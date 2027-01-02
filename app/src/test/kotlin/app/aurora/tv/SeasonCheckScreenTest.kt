package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.screens.FIND_SETTING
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
private val U = Key.DirectionUp
private val OK = Key.Enter

/**
 * Complete or not. Season 3 of the demo's "The Ninth Precinct" holds episodes 1 to 5, 7 and 8. Silo's own data
 * shows the gap; with the TVmaze setting on, each season says how many of its aired episodes are here.
 */
@OptIn(ExperimentalTestApi::class)
class SeasonCheckScreenTest : UseBase() {
    @Before fun day() { Today.now = { LocalDate.of(2026, 12, 9) } }
    @After fun today() { Today.now = { LocalDate.now() } }

    private fun seasons() { show(Route.Details("s4")); settle(2500); keys(listOf(D, D, U), 1200) }

    @Test fun aGapInTheNumbersStandsOnTheSeasonsChip() {
        seasons()
        snap("058-complete-gap-chip")
        assertTrue("${all()}", all().any { it.matches(Regex("Season 3 · \\d\\.\\d · Episode 6 is missing")) })
        assertTrue("a season with nothing missing says nothing of it", all().any { it.matches(Regex("Season 1 · \\d\\.\\d")) })
        assertFalse("and nothing is called complete without a guide", has(" of 8") || has("complete"))
    }

    @Test fun atRestTheSeasonThatShowsSaysWhatItLacks() {
        show(Route.Details("s4")); settle(2500)
        keys(listOf(D, D, U, R), 1500)
        keys(listOf(D), 1200)
        keys(listOf(U, U, U), 1500)
        snap("058-complete-gap-rest")
        assertTrue("${all()}", all().any { it == "Season 3 of 4" })
        assertTrue("${all()}", all().any { it == "Episode 6 is missing" })
    }

    @Test fun theListOfAllEpisodesSaysItInFull() {
        show(Route.Details("s4")); settle(2500)
        keys(listOf(D, OK), 2500)
        // From the episode in focus to the list of seasons, and on to the third.
        keys(listOf(Key.DirectionLeft), 600)
        var n = 0
        while (!focusedLabel().startsWith("Season 3") && n++ < 4) keys(listOf(if (focusedLabel().startsWith("Season 4")) U else D), 400)
        keys(listOf(OK), 1500)
        snap("058-complete-gap-list")
        assertTrue("${all()}", all().any { it == "Episode 6 is missing." })
    }

    @Test fun withTheGuideEachSeasonSaysHowManyOfItsAiredEpisodesAreHere() {
        graph.settings.tvmazeCheck = true
        seasons()
        snap("058-complete-guide-chips")
        val chips = all().filter { it.startsWith("Season ") && " of " in it }
        assertTrue("$chips", chips.any { it.matches(Regex("Season 1 · \\d\\.\\d · 8 of 8")) })
        assertTrue("the count stands in for the sentence: $chips", chips.any { it.matches(Regex("Season 3 · \\d\\.\\d · 7 of 8")) })
        assertTrue("an aired episode the library lacks, and one that airs next year left out: $chips", chips.any { it.matches(Regex("Season 4 · \\d\\.\\d · 8 of 9")) })
    }

    @Test fun theGridDrawsAnAiredEpisodeTheLibraryLacksAsAnEmptyCell() {
        graph.settings.tvmazeCheck = true
        show(Route.Details("s4")); settle(1500)
        keys(listOf(D), 600)
        var n = 0
        while (focusedLabel() != "Episode scores" && n++ < 8) keys(listOf(R), 300)
        keys(listOf(OK), 2500)
        snap("058-complete-guide-grid")
        assertTrue("the data is named where it is used: ${all()}", has("Episode lists from TVmaze."))
        assertTrue("${all()}", has("Season 4, episode 9, not in your library"))
        assertFalse("what has not aired yet is no gap", has("Season 4, episode 10"))
    }

    @Test fun turnedOffNothingIsAskedAndNoCountIsClaimed() {
        assertFalse("off until the viewer turns it on", graph.settings.tvmazeCheck)
        seasons()
        assertFalse("${all()}", has(" of 8") || has("TVmaze"))
    }

    @Test fun theSettingsStandOnTheirPageAndSayWhatLeavesTheHouse() {
        show(Route.SettingsPage("title-pages")); settle(1000)
        listOf("Episode scores", "Time left", "Previously on", "Check seasons against TVmaze").forEach { name ->
            scroller().performScrollToNode(androidx.compose.ui.test.hasText(name)); settle(400)
            assertTrue("$name: ${all()}", all().any { it == name })
        }
        assertFalse("off until the viewer turns it on", graph.settings.tvmazeCheck)
        var n = 0
        while (!focusedLabel().startsWith("Check seasons against TVmaze") && n++ < 12) keys(listOf(D), 300)
        snap("058-complete-setting")
        assertTrue("in focus it says what leaves the house: ${all()}", has("Sends the series’ IMDb number to TVmaze to learn how many episodes each season has. Nothing else leaves this device.") && has("Episode lists from TVmaze."))
        keys(listOf(OK), 600)
        assertTrue("OK turns it on", graph.settings.tvmazeCheck)
    }

    private fun key(says: String) {
        val k = SemanticsMatcher("the key $says") { n -> (n.config.getOrNull(SemanticsProperties.ContentDescription) ?: n.config.getOrNull(SemanticsProperties.Text)?.map { it.text })?.any { it.equals(says, true) } == true }
        rule.onAllNodes(k and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle()
    }

    @Test fun findASettingFindsAllFour() {
        show(Route.SettingsPage(FIND_SETTING))
        val none = mapOf("tvmaze" to "Check seasons against TVmaze", "missing" to "Check seasons against TVmaze", "previously" to "Previously on", "recap" to "Previously on",
            "episode scores" to "Episode scores", "time left" to "Time left", "pace" to "Time left").filter { (word, row) ->
            repeat(16) { key("Delete") }; word.forEach { key(if (it == ' ') "Space" else it.toString()) }; settle(900)
            if (word == "tvmaze") snap("058-complete-find")
            !has(row)
        }
        assertEquals("nothing found for", emptyMap<String, String>(), none)
    }
}
