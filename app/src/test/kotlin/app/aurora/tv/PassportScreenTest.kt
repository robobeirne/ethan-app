package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.onAllNodesWithText
import app.aurora.silo.CatalogQuery
import app.aurora.silo.Rules
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.screens.PassportKept
import app.aurora.tv.ui.theme.Today
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** The Cinema Passport, driven with the remote against the demo library. */
class PassportScreenTest : ScreensBase() {
    @Before fun fresh() { PassportKept.forget(); Today.now = { LocalDate.of(2026, 12, 9) } }
    @After fun today() { Today.now = { LocalDate.now() } }

    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()

    /** Finishes one film from each of [countries], and three episodes of the Norwegian series. */
    private fun travel(vararg countries: String) = runBlocking {
        val demo = graph.demoCatalog
        for (c in countries) {
            if (c == "NO") {
                val show = demo.query(CatalogQuery(type = "series", rules = listOf(Rules.country(c)))).items.first()
                demo.episodes(show.id, 1).take(3).forEach { demo.setWatched(it.id, true) }
            } else demo.setWatched(demo.query(CatalogQuery(type = "movie", rules = listOf(Rules.country(c)), sort = "title", desc = false)).items.first().id, true)
        }
    }

    @Test fun theMapLightsUpAndTheListWalksIt() {
        travel("FR", "DK", "US", "IE", "NO")
        show(Route.Passport); settle(2000)
        assertTrue(has("CINEMA PASSPORT"))
        assertTrue("the count stands on the map", has("7 of 195 countries"))
        assertTrue(focusedLabel(), focusedLabel().startsWith("The world. 7 of 195"))
        snap("058-passport-world")
        // Down: the continent with most stamps, and the map draws closer.
        keys(listOf(Key.DirectionDown))
        assertEquals("Europe. 5 of 44", focusedLabel())
        assertTrue(has("Europe: 5 of 44 countries"))
        snap("058-passport-europe")
        // Down again: its first country, A to Z.
        keys(listOf(Key.DirectionDown))
        assertTrue(focusedLabel(), focusedLabel().startsWith("Denmark. 1 film. OK shows"))
        assertTrue(has("Denmark: 1 film"))
        assertTrue("what earned the stamp stands under the map", has("Watched from Denmark"))
        snap("058-passport-country")
        // Right: the film itself. Left: the country again.
        keys(listOf(Key.DirectionRight), after = 800)
        assertFalse(focusedLabel(), focusedLabel().startsWith("Denmark"))
        assertTrue(has("Watched from Denmark"))
        keys(listOf(Key.DirectionLeft), after = 800)
        assertTrue(focusedLabel(), focusedLabel().startsWith("Denmark. 1 film."))
        // Norway earned its stamp with three episodes.
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown))
        assertTrue(focusedLabel(), focusedLabel().startsWith("Norway. 1 series."))
    }

    @Test fun okOnACountryOpensItsShelfAndBackReturnsToIt() {
        travel("FR")
        show(Route.Passport); settle(2000)
        keys(listOf(Key.DirectionDown, Key.DirectionDown))
        assertTrue(focusedLabel(), focusedLabel().startsWith("France. 1 film."))
        keys(listOf(Key.Enter))
        assertTrue("the shelf of French films opened", has("From France"))
        assertFalse(has("CINEMA PASSPORT"))
        back()
        assertTrue(has("CINEMA PASSPORT"))
        assertTrue("Back rests on the country it left: ${focusedLabel()}", focusedLabel().startsWith("France. 1 film."))
    }

    @Test fun notVisitedYetOffersFilmsFromFurtherAway() {
        show(Route.Passport); settle(2000)
        assertTrue(has("2 of 195 countries"))
        assertTrue(has("Not visited yet"))
        // Right from the list: the first film from a country with no stamp.
        keys(listOf(Key.DirectionRight))
        val film = focusedLabel()
        assertFalse(film, film.startsWith("The world"))
        assertTrue("the map names where the film would take you", has("no stamp yet"))
        snap("058-passport-not-visited")
        keys(listOf(Key.Enter))
        assertFalse(has("CINEMA PASSPORT"))
        back()
        assertEquals("Back rests on the film it left", film, focusedLabel())
        // Left from the first film: the list again, on the row it was left from.
        keys(listOf(Key.DirectionLeft))
        assertTrue(focusedLabel(), focusedLabel().startsWith("The world"))
    }

    @Test fun anEmptyPassportSaysHowAStampIsEarned() {
        runBlocking {
            val demo = graph.demoCatalog
            demo.query(CatalogQuery(type = "movie", rules = listOf(Rules.watched(true)))).items.forEach { demo.setWatched(it.id, false) }
            // A series counts from its third episode: every episode goes back to unwatched.
            demo.query(CatalogQuery(type = "series", limit = 50)).items.forEach { demo.setWatched(it.id, false) }
        }
        show(Route.Passport); settle(2000)
        assertTrue(has("0 of 195 countries"))
        assertTrue(has("No stamps yet"))
        assertTrue(focusedLabel(), focusedLabel().startsWith("The world. 0 of 195"))
        snap("058-passport-empty")
    }

    @Test fun theLoungeHasADoorToIt() {
        show(Route.Lounge); settle(2000)
        // The door stands at the far end of the row of signs.
        keys(listOf(Key.DirectionDown) + List(14) { Key.DirectionRight }, after = 1500)
        var n = 0
        while (!focusedLabel().startsWith("Cinema Passport") && n++ < 6) keys(listOf(Key.DirectionLeft), after = 600)
        assertTrue(focusedLabel(), focusedLabel().startsWith("Cinema Passport. The world in your films"))
        snap("058-passport-door")
        keys(listOf(Key.Enter))
        // The hub is still reading its own tiles, so the passport's questions wait their turn here.
        var waits = 0
        while (!has("of 195 countries") && waits++ < 10) settle(1000)
        assertTrue(has("of 195 countries"))
        back()
        assertTrue("Back rests on the door: ${focusedLabel()}", focusedLabel().startsWith("Cinema Passport"))
    }
}
