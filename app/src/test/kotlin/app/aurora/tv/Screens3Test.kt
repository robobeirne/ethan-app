package app.aurora.tv

import androidx.compose.ui.test.onAllNodesWithText
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import org.junit.Test
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollTo

/** More of [ScreensTest], part 3 of 4. */
@OptIn(ExperimentalTestApi::class)
class Screens3Test : ScreensBase() {
    /** Back from a title opened in a grid lands on the same poster, not the top of the grid. */
    @Test fun gridBackReturnsToPoster() {
        show(Route.Main(Tab.Films))
        rule.onNodeWithText("All").performClick(); settle()
        // Focus stays on the All tab: Down reaches the sorts, then the posters.
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionRight, Key.DirectionRight))
        val before = focusedLabel()
        keys(listOf(Key.Enter))
        back()
        snap("46-grid-back-to-poster")
        org.junit.Assert.assertEquals(before, focusedLabel())
    }

    /** Back from a series opened on the Series rows lands on that poster, not the rail. */
    @Test fun seriesRowsBackReturnsToPoster() {
        show(Route.Main(Tab.Series))
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionRight))
        val before = focusedLabel()
        keys(listOf(Key.Enter))
        rule.onNodeWithText("Episodes", substring = true).assertExists()
        remoteBack()
        org.junit.Assert.assertEquals(before, focusedLabel())
    }

    /** Deep in the page and far along a row: Back still lands on that poster. */
    @Test fun seriesDeepBackReturnsToPoster() {
        show(Route.Main(Tab.Series))
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionDown) + List(7) { Key.DirectionRight })
        val before = focusedLabel()
        keys(listOf(Key.Enter))
        remoteBack()
        org.junit.Assert.assertEquals(before, focusedLabel())
    }

    /** From the All Series grid, Back lands on the poster. */
    @Test fun seriesGridBackReturnsToPoster() {
        show(Route.Main(Tab.Series))
        rule.onNodeWithText("All").performClick(); settle()
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionRight))
        val before = focusedLabel()
        keys(listOf(Key.Enter))
        remoteBack()
        org.junit.Assert.assertEquals(before, focusedLabel())
    }

    /** Back to a series that has left its row (watched, with watched titles hidden): focus stays on the page, not the rail. */
    @Test fun seriesGoneBackStaysOnPage() {
        graph.settings.hideWatched = true
        show(Route.Main(Tab.Series))
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionRight))
        val before = focusedLabel()
        keys(listOf(Key.Enter))
        // A series page marks the whole series from its More panel, after a question.
        rule.onNodeWithText("More").performClick(); settle(900)
        rule.onNodeWithText("Mark every episode watched").performClick(); settle(900)
        rule.onNodeWithText("Mark every episode watched").performClick(); settle(1000)
        app.aurora.tv.ui.screens.RowsMemo.clear(); graph.forgetDiscovery()
        remoteBack(5000)
        val now = focusedLabel()
        org.junit.Assert.assertNotEquals(before, now)
        org.junit.Assert.assertFalse("focus went to the side rail: $now", Tab.entries.any { now.startsWith(it.label) })
        snap("80-back-after-watched")
    }

    /** The same from the Films rows. */
    @Test fun filmRowsBackReturnsToPoster() {
        show(Route.Main(Tab.Films))
        // Past the genres and Continue Watching, where OK plays, to Recently Added.
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionRight))
        val before = focusedLabel()
        keys(listOf(Key.Enter))
        back()
        org.junit.Assert.assertEquals(before, focusedLabel())
    }

    /** Home's Continue Watching Films: Back from the film started there lands on its card. */
    @Test fun homeContinueBackReturnsToCard() {
        show(Route.Main())
        keys(listOf(Key.DirectionDown, Key.DirectionRight))
        val before = focusedLabel()
        org.junit.Assert.assertTrue("a Continue Watching card: $before", before.contains("watched"))
        keys(listOf(Key.Enter))
        backOutOfPlayer()
        org.junit.Assert.assertEquals(before, focusedLabel())
    }

    /** 0.47: Films opens on its own Continue Watching. Back from the film started there lands on its card. */
    @Test fun filmContinueBackReturnsToCard() {
        show(Route.Main(Tab.Films))
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionRight))
        val before = focusedLabel()
        org.junit.Assert.assertTrue("a Continue Watching card: $before", before.contains("watched"))
        keys(listOf(Key.Enter))
        backOutOfPlayer()
        org.junit.Assert.assertEquals(before, focusedLabel())
    }

    /** From the Series rows, down into the episodes and Back twice: the poster again. */
    @Test fun seriesEpisodesBackReturnsToPoster() {
        show(Route.Main(Tab.Series))
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionRight))
        val before = focusedLabel()
        keys(listOf(Key.Enter))
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown))
        back(); back()
        org.junit.Assert.assertEquals(before, focusedLabel())
    }

    /** Closing a card's menu hands focus back to the card that opened it. */
    @Test fun menuCloseReturnsFocus() {
        show(Route.Main())
        // 0.47: past Continue Watching Films and Series, onto a row of titles.
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionRight))
        val before = focusedLabel()
        keys(listOf(Key.Menu))
        org.junit.Assert.assertNotEquals("the menu never opened", before, focusedLabel())
        keys(listOf(Key.DirectionLeft, Key.DirectionLeft)) // can't wander onto the page behind
        rule.onNodeWithText("More info").assertExists()
        back()
        org.junit.Assert.assertEquals(before, focusedLabel())
        org.junit.Assert.assertNull("the debt is paid", app.aurora.tv.ui.components.FocusTrail.returning)
    }

    /** Back from a search result lands on that result, with the results still there. */
    @Test fun searchBackReturnsToResult() {
        show(Route.Main(Tab.Search))
        keys(listOf(Key.Enter)) // types "a"
        keys(List(7) { Key.DirectionRight })
        val before = focusedLabel()
        keys(listOf(Key.Enter))
        back()
        org.junit.Assert.assertEquals(before, focusedLabel())
    }

    @Test fun listScreen() { show(Route.Lists("movies", "thriller")); snap("37-list-thrillers") }

    @Test fun filmsForYou() { show(Route.Main(Tab.Films)); keys(listOf(Key.DirectionDown)); snap("38-films-for-you") }

    @Test fun detailsMatch() { show(Route.Details("m16")); snap("39-details-match") }

    @Test fun seriesForYou() {
        show(Route.Main(Tab.Series))
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown))
        snap("40-series-for-you")
    }

    // ---- Added in 0.20 ----

    /** Categories gathers foreign-language films under a section of their own. */
    @Test fun foreignCategory() {
        show(Route.Main(Tab.Browse)); settle(1500)
        scroller().performScrollToNode(androidx.compose.ui.test.hasText("Foreign language")); settle(800)
        rule.onNodeWithText("Foreign language").assertExists()
        snap("81-foreign-category")
    }

    /** Films keeps foreign-language titles to a row of their own. */
    /** 0.47: foreign-language titles have their own section on the rail, films and series, newest first. */
    @Test fun foreignRow() {
        show(Route.Main(Tab.World)); settle(1500)
        org.junit.Assert.assertTrue(rule.onAllNodesWithText("International").fetchSemanticsNodes().isNotEmpty())
        snap("82-international")
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("International Films", substring = true))[0].performClick(); settle(2500)
        rule.onAllNodesWithText("International films", substring = true).fetchSemanticsNodes().let { org.junit.Assert.assertTrue("the grid opens", it.isNotEmpty()) }
    }

    /** The setting that mixes them back in. */
    @Test fun foreignSetting() {
        show(Route.SettingsPage("libraries")); settle(800)
        scroller().performScrollToNode(androidx.compose.ui.test.hasText("Foreign-language titles")); settle(400)
        snap("83-foreign-setting")
        // Two values: OK goes from one to the other, with no list between.
        rule.onNodeWithText("Foreign-language titles").performClick(); settle(800)
        rule.onNodeWithText("Mixed in everywhere").assertExists()
        org.junit.Assert.assertFalse(graph.settings.foreignApart)
    }

    /** Settings measures the link to Silo and says what it is enough for. */
    @Test fun speedTest() {
        show(Route.SettingsPage("playback")); settle(800)
        scroller().performScrollToNode(androidx.compose.ui.test.hasText("Test connection speed")); settle(600)
        rule.onNodeWithText("Test connection speed").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.RequestFocus); settle(400)
        keys(listOf(Key.Enter), 2500)
        rule.onNodeWithText("96 Mbps").assertExists()
        rule.onNodeWithText("Enough for 4K remuxes as they are.", substring = true).assertExists()
        snap("67-speed-test")
    }

    /** Home rows: Add a row opens the server's gallery, and the new row joins the list. */
    @Test fun addHomeRow() {
        show(Route.HomeRows); settle(800)
        scroller().performScrollToNode(androidx.compose.ui.test.hasText("Add a row")); settle(600)
        rule.onNodeWithText("Add a row").performClick(); settle(1200)
        snap("68-add-row")
        rule.onNodeWithText("Hidden Gems").performClick(); settle(2000)
        scroller().performScrollToNode(androidx.compose.ui.test.hasText("Hidden Gems", substring = true)); settle(600)
        rule.onNodeWithText("Hidden Gems", substring = true).assertExists()
    }

    /** My List keeps titles the server doesn't have yet, and the request panel shows they're saved. */
    @Test fun savedTitles() {
        show(Route.Main(Tab.MyList)); settle(800)
        rule.onNodeWithText("Not on server").performScrollTo().performClick(); settle(1500)
        val quiet = androidx.compose.ui.test.hasContentDescription("The Quiet Year", substring = true)
        rule.onNode(quiet).assertExists()
        snap("69-saved-titles")
        rule.onNode(quiet).performClick(); settle(1500)
        rule.onNodeWithText("On My List").assertExists()
        snap("70-saved-title-panel")
    }

    // ---- Added in 0.15 ----

    /** Report a problem: two presses on the remote, no typing, and Silo gets the category and words. */
    @Test fun reportProblem() {
        graph.loadFeatures()
        show(Route.Details("m7")); settle(1500)
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("More"))[0].performClick(); settle(900)
        rule.onNodeWithText("Report a problem").performClick(); settle(1000)
        rule.onNodeWithText("Sound").performClick(); settle(800)
        snap("71-report-problem")
        rule.onNodeWithText("Out of sync with the picture").performClick(); settle(1500)
        val r = graph.demoCatalog.reports.single()
        assertEquals("audio", r.category)
        assertEquals("m7", r.target.contentId)
        assertEquals("movie", r.target.kind)
    }

    /** Alerts: Silo's per-profile switches, from Settings. */
    @Test fun alertsSetting() {
        show(Route.SettingsPage("notifications")); settle(1200)
        rule.onNodeWithText("New episodes and requests").assertExists()
        rule.onNodeWithText("Alerts on this Fire TV").performClick(); settle(800)
        rule.onNodeWithText("Requests only").performClick(); settle(1500)
        assertFalse(kotlinx.coroutines.runBlocking { graph.demoCatalog.notificationPrefs() }.notifyNextUp)
    }

    // ---- Added in 0.16 ----

    /** Silo's buffering setting, from Settings: shown when the server knows it, saved to Silo. */
    @Test fun bufferingSetting() {
        show(Route.SettingsPage("playback")); settle(1200)
        scroller().performScrollToNode(androidx.compose.ui.test.hasText("Lower quality when buffering")); settle(600)
        rule.onNodeWithText("Always").assertExists()
        rule.onNodeWithText("Lower quality when buffering").performClick(); settle(800)
        snap("72-buffering-setting")
        rule.onNodeWithText("Ask first").performClick(); settle(1500)
        assertEquals(kotlinx.serialization.json.JsonPrimitive("ask"), graph.demoCatalog.demoSettings[ServerFeatures.BUFFERING_MODE])
    }
}
