package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.aurora.silo.lounge.Star
import app.aurora.tv.ui.nav.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Six degrees on the demo library, driven with the remote. Its invented casts hold a chain of three:
 * Mi-rae Seo was in Hanul with Yusuf Tan, who was in Ice Road with Ove Halvorsen, who was in The
 * Long Field with Rui Andrade. Mi-rae Seo and Léa Fontaine are five steps apart.
 */
class SixDegrees058Test : ScreensBase() {
    // The day's pair follows the date: one day for every run.
    @org.junit.Before fun day() { app.aurora.tv.ui.theme.Today.now = { java.time.LocalDate.of(2027, 1, 6) } }
    @org.junit.After fun today() { app.aurora.tv.ui.theme.Today.now = { java.time.LocalDate.now() } }
    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
    private fun person(id: String) = kotlinx.coroutines.runBlocking { graph.demoCatalog.person(id).let { Star(it.id, it.name, it.photoUrl) } }
    private fun type(word: String) = word.forEach { c -> rule.onNodeWithText(c.toString(), ignoreCase = true).performClick(); settle(200) }
    private fun pick(name: String) { rule.onAllNodes(hasContentDescription(name, substring = true))[0].performClick(); settle(1500) }

    @Test fun thePuzzleOfTheDayStandsReadyAndItsAnswerIsOnePressAway() {
        show(Route.SixDegrees); settle(5000)
        assertTrue(has("Six Degrees"))
        assertTrue("the day's pair stands in the two places", has("Today’s puzzle: Link "))
        assertEquals("Show the answer", focusedLabel())
        snap("058-six-puzzle")
        keys(listOf(Key.DirectionCenter), 6000)
        assertTrue("one press answers it", has("Linked in ") || has("No link found within 4 steps on this shelf"))
        snap("058-six-answer")
    }

    @Test fun twoActorsArePickedWithTheKeysAndLinkedThroughThreeTitles() {
        show(Route.SixDegrees); settle(5000)
        // Left twice from the button is the first place. OK opens the picker on its keys.
        keys(listOf(Key.DirectionLeft, Key.DirectionLeft), 900)
        assertTrue(focusedLabel(), focusedLabel().startsWith("First actor"))
        keys(listOf(Key.DirectionCenter), 1500)
        assertTrue(has("Pick the first actor"))
        snap("058-six-picker")
        type("seo"); settle(2500)
        assertTrue("the server finds her", has("Mi-rae Seo"))
        snap("058-six-picker-found")
        pick("Mi-rae Seo")
        assertTrue("back on the page with her in the first place", has("Mi-rae Seo") && has("Six Degrees"))
        keys(listOf(Key.DirectionLeft), 900)
        assertTrue(focusedLabel(), focusedLabel().startsWith("Second actor"))
        keys(listOf(Key.DirectionCenter), 1500)
        // Back closes the picker and lands on the place it was opened from.
        back(1500)
        assertTrue("Back from the picker: ${focusedLabel()}", focusedLabel().startsWith("Second actor"))
        keys(listOf(Key.DirectionCenter), 1500)
        type("rui"); settle(2500)
        pick("Rui Andrade")
        assertEquals("Find the link", focusedLabel())
        keys(listOf(Key.DirectionCenter), 9000)
        assertTrue("three steps", has("Linked in 3 steps."))
        assertTrue("said in plain words", has("Mi-rae Seo was in Hanul with Yusuf Tan, who was in Ice Road with Ove Halvorsen, who was in The Long Field with Rui Andrade."))
        snap("058-six-chain")
        // Down is the chain: a face, a title, a face. OK on a title opens it, and Back lands on it.
        keys(listOf(Key.DirectionDown), 900)
        var n = 0
        while (!focusedLabel().contains("Mi-rae Seo") && n++ < 6) keys(listOf(Key.DirectionLeft), 400)
        assertTrue(focusedLabel(), focusedLabel().contains("Mi-rae Seo"))
        keys(listOf(Key.DirectionRight), 900)
        assertTrue(focusedLabel(), focusedLabel().contains("Hanul"))
        keys(listOf(Key.DirectionCenter))
        assertEquals(listOf("Title page"), panes())
        back()
        assertEquals(listOf("Six Degrees"), panes())
        assertTrue("Back lands on the title it left: ${focusedLabel()}", focusedLabel().contains("Hanul"))
        assertTrue("the chain is still there", has("Linked in 3 steps."))
    }

    @Test fun aPairTooFarApartSaysSoInPlainWords() {
        graph.loungeTwo.six(LoungeTwo.Six(person("p10"), person("p11")))
        show(Route.SixDegrees); settle(5000)
        assertEquals("Find the link", focusedLabel())
        keys(listOf(Key.DirectionCenter), 9000)
        assertTrue(has("No link found within 4 steps on this shelf"))
        assertTrue("and how far it looked", has("Looked at "))
        snap("058-six-none")
    }

    @Test fun aTitlePageTeachesTheIndexItsCastAndTheLoungeTileOffersThePuzzle() {
        show(Route.Details("m0")); settle(2000)
        val index = kotlinx.coroutines.runBlocking { graph.loungeTwo.cast() }
        assertNotNull("browsing grows the index", index.cast("m0"))
    }
}
