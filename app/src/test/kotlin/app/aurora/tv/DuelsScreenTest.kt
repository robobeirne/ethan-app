package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.onAllNodesWithText
import app.aurora.silo.CatalogQuery
import app.aurora.silo.lounge.Ladder
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.screens.DuelsKept
import app.aurora.tv.ui.screens.PassportKept
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction

/** Poster Duels and "Your top 50", driven with the remote against the demo library. */
class DuelsScreenTest : ScreensBase() {
    @Before fun fresh() { DuelsKept.forget(); PassportKept.forget(); DuelsKept.random = kotlin.random.Random(7) }

    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
    private fun ladder() = Ladder.decode(graph.settings.duelLadder)

    /** Finishes the first [n] films of the demo library, A to Z, so there is something to duel over. */
    private fun watch(n: Int) = runBlocking {
        graph.demoCatalog.query(CatalogQuery(type = "movie", sort = "title", desc = false, limit = n)).items.forEach { graph.demoCatalog.setWatched(it.id, true) }
    }

    @Test fun leftAndRightPickAndTheLadderMoves() {
        watch(10)
        show(Route.Duels); settle(2000)
        assertTrue(has("POSTER DUELS"))
        assertTrue(has("Which was better?"))
        val (a, b) = DuelsKept.pair!!
        assertEquals("Which was better? Left for ${a.title}, right for ${b.title}.", focusedLabel())
        assertTrue(has("0 duels so far. Your top 50 shows after 20."))
        snap("058-duels-pair")

        keys(listOf(Key.DirectionLeft), after = 1200)
        assertEquals(1, ladder().duels)
        assertTrue("left picked the one on the left", ladder().of(a.id).rating > Ladder.START && ladder().of(b.id).rating < Ladder.START)
        val next = DuelsKept.pair!!
        assertNotEquals("never the same two twice in a row", setOf(a.id, b.id), setOf(next.first.id, next.second.id))
        assertTrue(has("1 duel so far"))

        keys(listOf(Key.DirectionRight), after = 1200)
        assertEquals(2, ladder().duels)
        assertTrue(ladder().of(next.second.id).rating > Ladder.START)

        // Can't say: down to the chips, OK. Nothing moves, and another pair comes.
        val third = DuelsKept.pair!!
        keys(listOf(Key.DirectionDown), after = 800)
        assertEquals("Can’t say", focusedLabel())
        keys(listOf(Key.Enter), after = 1200)
        assertEquals(2, ladder().duels)
        assertNotEquals(setOf(third.first.id, third.second.id), DuelsKept.pair!!.let { setOf(it.first.id, it.second.id) })
        assertTrue("the remote is back on the duel: ${focusedLabel()}", focusedLabel().startsWith("Which was better?"))
    }

    @Test fun menuTakesAPickBack() {
        watch(6)
        show(Route.Duels); settle(2000)
        val asked = DuelsKept.pair!!
        keys(listOf(Key.DirectionRight), after = 1200)
        assertEquals(1, ladder().duels)
        keys(listOf(Key.Menu), after = 800)
        keys(listOf(Key.Enter), after = 1200)
        assertEquals(0, ladder().duels)
        assertEquals(asked.first.id to asked.second.id, DuelsKept.pair!!.let { it.first.id to it.second.id })
    }

    @Test fun afterTwentyDuelsTheTopFiftyShows() {
        watch(12)
        show(Route.Duels); settle(2000)
        repeat(19) { i -> keys(listOf(if (i % 3 == 0) Key.DirectionRight else Key.DirectionLeft), after = 300) }
        settle(800)
        assertEquals(19, ladder().duels)
        assertFalse("not before twenty", has("Your top 50") && !has("shows after"))
        keys(listOf(Key.DirectionLeft), after = 1200)
        assertEquals(20, ladder().duels)
        keys(listOf(Key.DirectionDown, Key.DirectionRight), after = 800)
        assertEquals("Your top 50", focusedLabel())
        snap("058-duels-twenty")
        keys(listOf(Key.Enter), after = 2000)
        assertTrue(has("YOUR TOP 50"))
        val top = ladder().top(runBlocking { Ladder.pool(graph.demoCatalog, false) })
        assertTrue(top.size in 2..12)
        assertTrue(focusedLabel(), focusedLabel().startsWith("Number 1. ${top.first().item.title}."))
        assertTrue("a place with few duels says so", top.any { it.sure.isNotEmpty() } && (has("A first guess") || has("Still settling")))
        snap("058-duels-top")
        // OK opens the film; Back returns to the list, and Back again to the duels.
        keys(listOf(Key.DirectionDown, Key.Enter))
        assertFalse(has("YOUR TOP 50"))
        back()
        assertTrue(has("YOUR TOP 50"))
        back()
        assertTrue(has("Which was better?"))
    }

    @Test fun seriesJoinOnlyWhenAsked() {
        watch(4)
        val show = runBlocking { graph.demoCatalog.query(CatalogQuery(type = "series", sort = "title", desc = false, limit = 3)).items.onEach { graph.demoCatalog.setWatched(it.id, true) } }
        show(Route.Duels); settle(2000)
        assertFalse(graph.settings.duelSeries)
        assertTrue(runBlocking { Ladder.pool(graph.demoCatalog, false) }.none { it.isSeries })
        // The switch stands on the page: down, then along to it.
        keys(listOf(Key.DirectionDown, Key.DirectionRight), after = 800)
        assertEquals("Series too", focusedLabel())
        keys(listOf(Key.Enter), after = 2500)
        assertTrue(graph.settings.duelSeries)
        assertTrue(runBlocking { Ladder.pool(graph.demoCatalog, true) }.any { s -> show.any { it.id == s.id } })
        snap("058-duels-series")
    }

    @Test fun tooFewWatchedFilmsSaysSo() {
        runBlocking { graph.demoCatalog.query(CatalogQuery(type = "movie", rules = listOf(app.aurora.silo.Rules.watched(true)))).items.drop(1).forEach { graph.demoCatalog.setWatched(it.id, false) } }
        show(Route.Duels); settle(2000)
        assertTrue(has("Not enough watched films"))
        snap("058-duels-empty")
    }

    @Test fun theSwitchStandsInSettingsToo() {
        show(Route.SettingsPage("interface")); settle(2000)
        // The page is long: down the list until the row comes into sight.
        var n = 0
        while (!has("Series in Poster Duels") && n++ < 30) keys(listOf(Key.DirectionDown), after = 200)
        assertTrue(has("Series in Poster Duels"))
        while (!focusedLabel().contains("Series in Poster Duels") && n++ < 40) keys(listOf(Key.DirectionDown), after = 200)
        assertTrue(focusedLabel(), focusedLabel().contains("Series in Poster Duels"))
        assertFalse(graph.settings.duelSeries)
        snap("058-duels-setting")
    }

    /** "Find a setting" finds the switch by the words a person types for it. */
    @Test fun findASettingFindsTheSwitch() {
        show(Route.SettingsPage(app.aurora.tv.ui.screens.FIND_SETTING)); settle(1500)
        "duels".forEach { c ->
            val k = androidx.compose.ui.test.SemanticsMatcher("the key $c") { n ->
                (n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription) ?: n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.map { it.text })?.any { it.equals(c.toString(), true) } == true
            }
            rule.onAllNodes(k and androidx.compose.ui.test.hasClickAction()).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); rule.waitForIdle()
        }
        settle(900)
        assertTrue(has("Series in Poster Duels"))
        snap("058-duels-setting-found")
    }
}
