package app.aurora.tv

import androidx.compose.ui.input.key.Key
import app.aurora.silo.Catalog
import app.aurora.silo.PlayRequest
import app.aurora.tv.ui.components.Undo
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.screens.SettingsPages
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private val U = Key.DirectionUp
private val D = Key.DirectionDown
private val R = Key.DirectionRight
private val OK = Key.Enter

/** Round nine: a slip on Start over, an Undo that says whose it is, and a search that waits before it says no. */
class RoundNineUseTest : UseBase() {
    @Before @After fun asNew() { Undo.flush(); Undo.clock = { android.os.SystemClock.uptimeMillis() }; graph.standIn = null; graph.settings.kidsMode = "off"; graph.settings.look = "aurora"; graph.settings.recentSearches = ""; graph.kidsChanged() }

    /** A film of the demo somebody stopped in, past the first minute. */
    private fun begun() = runBlocking { graph.catalog.home().flatMap { it.items }.first { !it.isSeries && !it.played && it.resumeSeconds > 120 } }

    @Test fun startOverOffersThePlaceItLeft() {
        val film = begun()
        rule.setContent { AuroraRoot(graph, Route.Player(PlayRequest(film.playTarget, startAt = 0.0))) }; settle(2500); snap("r9-start-over")
        assertTrue("${film.resumeSeconds}: ${all()}", has("Back to ${app.aurora.tv.ui.player.clock(film.resumeSeconds)}"))
        assertFalse("without the focus: ${focusedLabel()}", focusedLabel().startsWith("Back to"))
        keys(listOf(U), 400); assertTrue(focusedLabel(), focusedLabel().startsWith("Back to"))
        keys(listOf(OK), 900)
        assertFalse("and is gone once used", has("Back to ${app.aurora.tv.ui.player.clock(film.resumeSeconds)}"))
    }

    @Test fun aFilmStartedAtItsPlaceOffersNothing() {
        play(begun().playTarget, 300.0)
        assertFalse("${all()}", all().any { it.startsWith("Back to ") })
    }

    @Test fun thePausedPageSaysWhereItStands() {
        play("m0", 3000.0); keys(listOf(OK), 500); settle(16_000); snap("r9-paused")
        assertTrue("${all()}", has("OK plays on"))
        assertTrue("${all()}", all().any { it.startsWith("50:0") && " of " in it && "Ends" in it })
    }

    @Test fun undoNamesItsTitleAndLetsPlayLeadOnceTheWordsAreGone() {
        var now = 0L; Undo.clock = { now }
        Undo.after("Removed from My List", "Meridian") { }
        assertEquals("Undo: removed from My List", Undo.line("Meridian"))
        assertEquals("Undo for Meridian: removed from My List", Undo.line("Ninefold"))
        assertTrue("the words on the screen say Menu undoes", Undo.leads("Ninefold"))
        now = Undo.STAND_MS + 1
        assertFalse("later OK plays", Undo.leads("Ninefold")); assertTrue(Undo.leads("Meridian"))
        Undo.after("Subtitle style reset") { }; now += Undo.STAND_MS + 1
        assertTrue("a change about no title leads as before", Undo.leads("Ninefold"))
    }

    @Test fun anotherTitlesMenuOpensOnPlay() {
        show(Route.Main())
        // A card, past the big picture's own buttons.
        keys(listOf(D, R), 900)
        rule.runOnUiThread { Undo.after("Removed from My List", "Some other film") { } }
        rule.runOnUiThread { Undo.clock = { android.os.SystemClock.uptimeMillis() + Undo.STAND_MS + 1 } }
        keys(listOf(Key.Menu), 1200); snap("r9-undo-last")
        assertTrue("${panes()}", panes().any { it.startsWith("Actions for") })
        assertTrue("on Play: ${focusedLabel()}", focusedLabel().startsWith("Play") || focusedLabel().startsWith("Resume"))
        assertTrue("and the way back is still there: ${all()}", has("Undo for Some other film"))
        keys(listOf(D), 400); assertTrue("one press under it: ${focusedLabel()}", focusedLabel().startsWith("Undo for Some other film"))
    }

    @Test fun theSearchSaysNoOnlyOnceThePeopleHaveAnswered() {
        val answer = CompletableDeferred<List<app.aurora.silo.Person>>()
        val inner = graph.demoCatalog
        graph.standIn = object : Catalog by inner { override suspend fun searchPeople(q: String, limit: Int) = answer.await() }
        graph.pendingSearch = "qzx"
        rule.setContent { AuroraRoot(graph, Route.Main(Tab.Search)) }; settle(2500); snap("r9-search-wait")
        assertFalse("${all()}", has("isn’t on your server"))
        settle(5000); snap("r9-search-none")
        assertTrue("a server which never answers holds it four seconds: ${all()}", has("isn’t on your server"))
    }

    @Test fun theSeasonQuestionFitsItsBox() {
        show(Route.Details("s0")); click("All episodes", 2500)
        keys(listOf(Key.DirectionLeft), 800); assertTrue("on a season: ${focusedLabel()}", focusedLabel().contains("Season"))
        keys(listOf(Key.Menu), 1500); snap("r9-season")
        assertEquals("Cancel has the focus", "Cancel", focusedLabel())
        assertEquals("every word whole", emptySet<String>(), cut().filter { it in setOf("Cancel", "Watched", "Unwatched") }.toSet())
        assertTrue("${all()}", "Watched" in all() && "Unwatched" in all())
        back(900)
    }

    @Test fun settingsThatAnswerByNameStandAlone() {
        assertEquals(listOf("a" to 4, "b" to 3), SettingsPages.closest(listOf("c" to 2, "b" to 3, "a" to 4, "d" to 1)))
        assertEquals("without one, the help texts answer", listOf("c" to 2, "d" to 1), SettingsPages.closest(listOf("d" to 1, "c" to 2)))
    }

    @Test fun myListStandsBeforeTheChildrensAndTheWorlds() {
        show(Route.Main()); settle(1500); keys(listOf(Key.DirectionLeft), 700); snap("r9-rail")
        val seen = mutableListOf(focusedLabel().substringBefore(",")); repeat(3) { keys(listOf(D), 300); seen += focusedLabel().substringBefore(",") }
        assertEquals(listOf("Home", "Films", "Series", "My List"), seen)
    }
}
