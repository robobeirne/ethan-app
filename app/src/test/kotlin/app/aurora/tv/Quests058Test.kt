package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.onAllNodesWithText
import app.aurora.silo.CatalogQuery
import app.aurora.silo.HistoryWatch
import app.aurora.silo.Item
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.theme.Today
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/**
 * Weekly quests on the demo library, driven with the remote in the week of 4 to 10 January 2027.
 * That week the demo shelf draws: films of three genres, a film in 4K, and a country new to you.
 */
class Quests058Test : ScreensBase() {
    @Before fun week() { Today.now = { LocalDate.of(2027, 1, 6) } }
    @After fun today() { Today.now = { LocalDate.now() } }

    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()

    private fun films(): List<Item> = kotlinx.coroutines.runBlocking { graph.demoCatalog.query(CatalogQuery(type = "movie", limit = 40, sort = "title", desc = false)).items }
    private fun Item.on(iso: String) = copy(watch = HistoryWatch(id, iso, durationSeconds ?: 0.0, true))

    @Test fun theWeekShowsThreeQuestsEachWithTitlesThatWouldDoIt() {
        graph.lounge.historySource = { emptyList() }
        show(Route.Quests); settle(2000)
        assertTrue(has("Quests"))
        listOf("Watch films of three different genres", "Watch a film in 4K", "Watch something from a country new to you").forEach { assertTrue("no quest: $it", has(it)) }
        assertTrue("the week is named", has("4 Jan to 10 Jan. 0 of 3 done."))
        assertTrue("no stamps yet", has("No stamps yet"))
        assertTrue("focus opens on the first quest: ${focusedLabel()}", focusedLabel().startsWith("Watch films of three different genres. 0 of 3"))
        assertTrue(has("Any of these would do it"))
        snap("058-quests-week")
        // Right stands on the next quest, and the row below follows it.
        keys(listOf(Key.DirectionRight), 900)
        assertTrue(focusedLabel(), focusedLabel().startsWith("Watch a film in 4K. 0 of 1"))
        // Down is among the titles that would complete it; OK opens one, and Back lands on it again.
        keys(listOf(Key.DirectionDown), 900)
        val poster = focusedLabel()
        assertFalse("still on the quest: $poster", poster.startsWith("Watch a film"))
        snap("058-quests-titles")
        keys(listOf(Key.DirectionCenter))
        assertEquals(listOf("Title page"), panes())
        back()
        assertEquals(listOf("Quests"), panes())
        assertEquals("Back lands on the poster it left", poster, focusedLabel())
        // Up is the quest it belongs to.
        keys(listOf(Key.DirectionUp), 900)
        assertTrue(focusedLabel(), focusedLabel().startsWith("Watch a film in 4K"))
    }

    @Test fun playsOfThisWeekTickTheQuestsAndThreeOfThreeStampsTheWeek() {
        // Three films with different first genres, one of them in 4K, all watched this week. Nothing was watched before, so any country is new.
        val all = films()
        val fourK = all.first { it.overlay?.resolution == "4K" }
        val others = all.filter { it.genres.isNotEmpty() && it.genres.first() != fourK.genres.first() }.distinctBy { it.genres.first() }.take(2)
        val plays = listOf(fourK.on("2027-01-04T12:00:00Z"), others[0].on("2027-01-05T12:00:00Z"), others[1].on("2027-01-06T12:00:00Z"))
        graph.lounge.historySource = { plays }
        show(Route.Quests); settle(2000)
        assertTrue("all three are done", has("All three done: the week is stamped."))
        assertTrue(focusedLabel(), focusedLabel().endsWith("Done"))
        assertTrue("the first quest names what did it", has("Done with"))
        assertEquals("2027-W01", graph.settings.questStamps)
        assertTrue(has("1 stamp so far"))
        assertTrue(has("Stamped"))
        snap("058-quests-stamped")
    }

    @Test fun lastWeeksPlayCountsForNothingThisWeek() {
        val fourK = films().first { it.overlay?.resolution == "4K" }
        graph.lounge.historySource = { listOf(fourK.on("2027-01-03T12:00:00Z")) }
        show(Route.Quests); settle(2000)
        assertTrue("Sunday's film belongs to the week before", has("0 of 3 done."))
        assertEquals("", graph.settings.questStamps)
    }

    @Test fun theLoungeHasThreeNewDoorsAtTheEndWithOneQuietLineEach() {
        graph.lounge.historySource = { emptyList() }
        show(Route.Main(Tab.Lounge)); settle(2500)
        keys(listOf(Key.DirectionDown, Key.DirectionDown), 900)
        var n = 0
        while (!focusedLabel().startsWith("Quests.") && n++ < 16) keys(listOf(Key.DirectionRight), 300)
        assertTrue("the Quests door: ${focusedLabel()}", focusedLabel().startsWith("Quests. 3 quests this week"))
        settle(2000)
        snap("058-lounge-doors")
        keys(listOf(Key.DirectionRight), 900)
        assertTrue(focusedLabel(), focusedLabel().startsWith("On This Day. "))
        keys(listOf(Key.DirectionRight), 900)
        assertTrue(focusedLabel(), focusedLabel().startsWith("Six Degrees. "))
        snap("058-lounge-doors-end")
        // The door opens its page, and Back lands on the door.
        keys(listOf(Key.DirectionLeft, Key.DirectionLeft, Key.DirectionCenter))
        assertEquals(listOf("Quests"), panes())
        back()
        assertTrue("Back lands on the door: ${focusedLabel()}", focusedLabel().startsWith("Quests."))
    }

    @Test fun aChildGetsQuestsOfItsOwn() {
        graph.settings.kidsMode = "on"
        graph.lounge.historySource = { emptyList() }
        show(Route.Quests); settle(2000)
        val week = graph.loungeTwo.questsNow() ?: error("the week was not drawn")
        assertEquals("a child's week has three quests too", 3, week.quests.size)
        assertTrue("a child's week asks for no score and nothing bound to an age: ${week.quests.map { it.id }}",
            week.quests.none { it.id in setOf("imdb-8", "critics-90", "underdog", "genre-horror", "genre-war", "genre-crime", "over-150", "weekend-double", "new-country") })
        graph.settings.kidsMode = "off"
    }
}
