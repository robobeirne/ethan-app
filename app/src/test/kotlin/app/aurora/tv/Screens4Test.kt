package app.aurora.tv

import androidx.compose.ui.test.onAllNodesWithText
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import app.aurora.tv.ui.nav.BrowseFilter
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import org.junit.Test
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollTo

/** More of [ScreensTest], part 4 of 4. */
@OptIn(ExperimentalTestApi::class)
class Screens4Test : ScreensBase() {
    // ---- Added in 0.17 ----

    /** My List, Hidden: titles marked Not interested, with the way back. */
    @Test fun hiddenTitles() {
        kotlinx.coroutines.runBlocking { graph.demoCatalog.setNotInterested("m7", true) }
        graph.loadFeatures()
        show(Route.Main(Tab.MyList)); settle(1200)
        rule.onNodeWithText("Not interested").performClick(); settle(1500)
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Paper Moons", substring = true)).assertExists()
        snap("73-hidden-titles")
    }

    /** Who can watch: the primary profile allows a title above a child's limit. */
    @Test fun whoCanWatch() {
        graph.loadFeatures()
        show(Route.Details("m7")); settle(1500)
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("More"))[0].performClick(); settle(900)
        rule.onNodeWithText("Who can watch").performClick(); settle(1500)
        rule.onNodeWithText("Robin · Above PG, age 9").assertExists()
        snap("74-who-can-watch")
        rule.onNodeWithText("Robin · Above PG, age 9").performClick(); settle(1500)
        assertTrue("kid|m7" in graph.demoCatalog.allowed)
    }

    // ---- Added in 0.18 ----

    /** Your reports: the owner's reply shows, and one press says a problem is fixed. */
    @Test fun yourReports() {
        graph.loadFeatures()
        show(Route.SettingsPage("account")); settle(800)
        scroller().performScrollToNode(androidx.compose.ui.test.hasText("Your reports")); settle(600)
        rule.onNodeWithText("Your reports").performClick(); settle(1500)
        rule.onNodeWithText("A title no longer on the server").assertExists()
        snap("75-your-reports")
        rule.onAllNodesWithText("Open")[0].performClick(); settle(1500)
        rule.onNodeWithText("It’s fixed now").assertExists()
        snap("76-report-reply")
        rule.onNodeWithText("It’s fixed now").performClick(); settle(1500)
        assertEquals("resolved", kotlinx.coroutines.runBlocking { graph.catalog.issueReports() }.first().status)
    }

    /** A series request lists its seasons. Leaving one out asks only for the rest. */
    @Test fun requestSeasons() {
        kotlinx.coroutines.runBlocking { graph.demoCatalog.cancelRequest("r2") } // the demo's own request for The Quiet Year
        show(Route.Main(Tab.MyList)); settle(800)
        rule.onNodeWithText("Not on server").performScrollTo().performClick(); settle(1500)
        rule.onNode(androidx.compose.ui.test.hasContentDescription("The Quiet Year", substring = true)).performClick(); settle(1500)
        // A picked chip speaks "Season 3, selected", so find it by its spoken label.
        val third = androidx.compose.ui.test.hasContentDescription("Season 3, selected")
        rule.onNode(third).assertExists()
        rule.onNode(third).performClick(); settle(600)
        rule.onNodeWithText("Request 2 seasons").assertExists()
        snap("77-request-seasons")
        rule.onNodeWithText("Request 2 seasons").performClick(); settle(1500)
        assertEquals(listOf(1, 2), graph.demoCatalog.requestedSeasons[9002L])
    }

    // ---- Added in 0.19 ----

    /** Search with nothing typed shows what's trending that the server lacks, ready to request. */
    @Test fun discoverRows() {
        show(Route.Main(Tab.Search)); settle(4000) // the rows land after Silo says requests are on
        // The results column is the scroller right of the keyboard.
        val lists = rule.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction() and
            androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange))
        val i = lists.fetchSemanticsNodes().indexOfFirst { it.boundsInRoot.left > 600f }
        listOf("Not on your server yet", "Trending Movies", "Popular Series").forEach { t ->
            lists[i].performScrollToNode(androidx.compose.ui.test.hasText(t)); settle(500)
            rule.onNodeWithText(t).assertExists()
        }
        snap("78-discover-rows")
    }

    /** A series the server has in part offers its missing seasons from its own page. */
    @Test fun missingSeasons() {
        show(Route.Details("s1")); settle(2500)
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("More"))[0].performClick(); settle(900)
        rule.onNodeWithText("Get missing seasons").performClick(); settle(1500)
        rule.onNodeWithText("Which seasons").assertExists()
        snap("79-missing-seasons")
        rule.onNodeWithText("Request").performClick(); settle(1500)
        assertTrue(kotlinx.coroutines.runBlocking { graph.catalog.myRequests() }.any { it.tmdbId == 9101L })
    }

    // ---- Added in 0.21: Silo's Settings sections ----

    /** Settings in two panes: Silo's sections and pages on the left, the chosen page on the right. Back returns to its name. */
    @Test fun settingsSections() {
        show(Route.Main(Tab.Settings)); settle(1500)
        listOf("Find a setting", "Watching", "Sound and subtitles", "Profiles and kids", "Look", "Accessibility", "Home", "Account", "About and updates").forEach { assertTrue(it, rule.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty()) }
        // The first group shows beside the list straight away.
        rule.onNodeWithText("Play the next episode").assertExists()
        snap("84-settings-sections")
        rule.onNodeWithText("Account").performClick(); settle(2000)
        assertTrue("focus never moved into the page", focused().single().left > 600f)
        snap("97-settings-sessions-pane")
        back(); settle(800)
        val onName = focused().single()
        assertTrue("Back didn't return to the page's name: $onName", onName.left < 600f && onName.left > 100f)
        rule.onNodeWithText("Signed-in sessions").performClick(); settle(2000)
        rule.onNodeWithText("Firefox on macOS").assertExists()
    }

    /** Moving down the list shows each page; Left from a setting returns to its page's name. */
    @Test fun settingsPaneFollowsFocus() {
        show(Route.Main(Tab.Settings)); settle(1500)
        // Focus opens on Watching, then Picture and quality, then Sound and subtitles.
        keys(listOf(Key.DirectionDown, Key.DirectionDown), after = 1500)
        rule.onNodeWithText("Subtitle language").assertExists()
        keys(listOf(Key.DirectionRight), after = 1500)
        assertTrue("Right didn't enter the page", focused().single().left > 600f)
        keys(listOf(Key.DirectionLeft), after = 1000)
        assertTrue("Left didn't return to the list", focused().single().left < 600f)
        rule.onNodeWithText("Subtitle language").assertExists()
    }

    /** "Default version": which file of a title plays on this Fire TV when none is ticked. Best is the default. */
    @Test fun settingsDefaultVersion() {
        assertEquals("best", graph.settings.versionDefault)
        show(Route.SettingsPage("playback")); settle(1500)
        scroller().performScrollToNode(androidx.compose.ui.test.hasText("Default version")); settle(600)
        rule.onNodeWithText("Best this television plays").assertExists()
        rule.onNodeWithText("Default version").performClick(); settle(800)
        snap("234-settings-default-version")
        rule.onNodeWithText("1080p at most").assertExists()
        rule.onNodeWithText("Smallest file").performClick(); settle(1200)
        assertEquals("smallest", graph.settings.versionDefault)
        graph.settings.versionDefault = "best"
    }

    /** Playback: lossless sound is decoded by the app unless switched off here. */
    @Test fun settingsLosslessSound() {
        assertTrue(graph.settings.ownSound)
        show(Route.SettingsPage("playback")); settle(1500)
        scroller().performScrollToNode(androidx.compose.ui.test.hasText("Decode lossless sound")); settle(600)
        rule.onNodeWithText("Decode lossless sound").performClick(); settle(800)
        snap("235-settings-lossless-sound")
        // The panel's Off is the last one on screen; rows behind it show Off too.
        rule.onAllNodesWithText("Off").fetchSemanticsNodes().size.let { n -> rule.onAllNodesWithText("Off")[n - 1].performClick() }; settle(1200)
        assertFalse(graph.settings.ownSound)
        graph.settings.ownSound = true
    }

    /** Playback: Silo's quality and skip settings, saved for the profile, and this Fire TV's copy cleared. */
    @Test fun settingsPlayback() {
        show(Route.SettingsPage("playback")); settle(1500)
        snap("85-settings-playback")
        rule.onNodeWithText("Preferred quality").performClick(); settle(800)
        rule.onNodeWithText("1080p").performClick(); settle(1500)
        assertEquals(kotlinx.serialization.json.JsonPrimitive("1080p"), graph.demoCatalog.demoSettings[app.aurora.silo.SettingKeys.QUALITY])
        assertTrue(app.aurora.silo.SettingKeys.QUALITY in graph.demoCatalog.clearedOnDevice)
        settle(1500)
        assertEquals("1080p", graph.features.preferredQuality)
        scroller().performScrollToNode(androidx.compose.ui.test.hasText("Limit learned from buffering")); settle(600)
        rule.onNodeWithText("Limit learned from buffering").performClick(); settle(1500)
        assertEquals(null, graph.demoCatalog.learned)
    }

    @Test fun settingsLanguage() {
        show(Route.SettingsPage("language")); settle(1500)
        snap("86-settings-language")
        rule.onNodeWithText("Audio language").performClick(); settle(800)
        rule.onNodeWithText("French").performClick(); settle(1500)
        assertEquals(kotlinx.serialization.json.JsonPrimitive("fr"), graph.demoCatalog.demoSettings[app.aurora.silo.SettingKeys.AUDIO_LANG])
    }

    /** Your Devices: a device with its own settings goes back to the profile's. */
    @Test fun settingsDevices() {
        show(Route.SettingsPage("devices")); settle(1500)
        rule.onNodeWithText("Living room Fire TV").assertExists()
        snap("87-settings-devices")
        rule.onNodeWithText("Firefox on macOS").performClick(); settle(800)
        rule.onNodeWithText("Use the profile’s settings here").performClick(); settle(1500)
        assertEquals(0, graph.demoCatalog.demoDevices.first { it.id == "web-1" }.changedCount)
    }

    /** Libraries: hiding one saves Silo's list of hidden libraries and drops it from browsing. */
    @Test fun settingsLibraries() {
        show(Route.SettingsPage("libraries")); settle(1500)
        snap("88-settings-libraries")
        // Shown or hidden: OK goes from one to the other, with no list between.
        rule.onNodeWithText("Series").performClick(); settle(1500)
        rule.onNodeWithText("Hidden").assertExists()
        assertEquals(setOf("L2"), app.aurora.silo.SettingKeys.libraryIds(graph.demoCatalog.demoSettings[app.aurora.silo.SettingKeys.HIDDEN_LIBRARIES]))
        assertEquals(listOf("L1"), kotlinx.coroutines.runBlocking { graph.catalog.libraries() }.map { it.id })
    }

    /** Watch Providers: Connect shows a code to type at the service's site, then the service shows connected. */
    @Test fun settingsWatchProviders() {
        show(Route.SettingsPage("watch-providers")); settle(1500)
        rule.onNodeWithText("Trakt").performClick(); settle(1200)
        rule.onNodeWithText("K7Q-4XM").assertExists()
        snap("89-settings-trakt-code")
        settle(12_000)
        assertTrue(graph.demoCatalog.traktConnected)
        rule.onNodeWithText("Signed in as demo-viewer", substring = true).assertExists()
        snap("90-settings-watch-providers")
    }

    @Test fun settingsNotifications() {
        show(Route.SettingsPage("notifications")); settle(1500)
        rule.onNodeWithText("Daily digest").assertExists()
        snap("91-settings-notifications")
        rule.onNodeWithText("Email").performClick(); settle(800)
        rule.onNodeWithText("Each new episode").performClick(); settle(1500)
        assertEquals("per_episode", kotlinx.coroutines.runBlocking { graph.demoCatalog.emailPrefs() }.mode)
    }

    /** Signed-in sessions: another device can be signed out from the sofa. */
    @Test fun settingsSessions() {
        show(Route.SettingsPage("sessions")); settle(1500)
        snap("92-settings-sessions")
        rule.onNodeWithText("iPhone 16").performClick(); settle(800)
        rule.onNodeWithText("Sign it out").performClick(); settle(1500)
        assertFalse(graph.demoCatalog.demoSessions.any { it.id == "s3" })
    }

    /** Pages whose work needs a computer say where on the web it lives. */
    @Test fun settingsWebOnly() {
        show(Route.SettingsPage("history-import")); settle(1500)
        rule.onNodeWithText("812 titles matched", substring = true).assertExists()
        rule.onNodeWithText("Start an import").assertExists()
        snap("93-settings-history-import")
    }

    @Test fun settingsTitlePages() {
        show(Route.SettingsPage("title-pages")); settle(1500)
        snap("94-settings-title-pages")
        rule.onNodeWithText("Show title art").performClick(); settle(800)
        // The panel's Off is the last one on screen; rows behind it show Off too.
        rule.onAllNodesWithText("Off").fetchSemanticsNodes().size.let { n -> rule.onAllNodesWithText("Off")[n - 1].performClick() }; settle(2500)
        assertFalse(graph.features.titleArt)
    }

    @Test fun settingsConnectApps() {
        show(Route.SettingsPage("connect-apps")); settle(1500)
        rule.onNodeWithText("demo.silo.example").assertExists()
        snap("95-settings-connect-apps")
    }

    @Test fun settingsAccountAndProfiles() {
        show(Route.SettingsPage("profiles")); settle(1500)
        snap("96-settings-profiles")
    }

    // ---- Added in 0.22 ----

    /** A YouTube trailer plays inside Aurora, with the title and the keys on screen. */
    @Test fun trailerInApp() {
        show(Route.Trailer("abcDEF12345", "The Long Harbour")); settle(1500)
        rule.onNodeWithText("The Long Harbour").assertExists()
        rule.onNodeWithText("Back  Return to The Long Harbour").assertExists()
        snap("98-trailer")
        keys(listOf(Key.Enter, Key.DirectionRight, Key.DirectionLeft), after = 500)
    }

    /** TMDB's score sorts the grid when IMDb's is missing. */
    @Test fun tmdbSort() {
        show(Route.Browse(BrowseFilter(type = "movie", sort = "rating_tmdb"))); settle(1500)
        rule.onAllNodesWithText("TMDB score", substring = true).fetchSemanticsNodes().isNotEmpty().let { assertTrue("no TMDB sort chip", it) }
        snap("99-browse-tmdb-sort")
    }

    // ---- Added in 0.23 ----

    /** On a list page, Left with nothing further left opens the side rail. Back closes it; OK on a tab goes there. */
    @Test fun leftOpensRailOnAList() {
        show(Route.Browse(BrowseFilter(type = "movie"))); settle(1500)
        keys(List(8) { Key.DirectionLeft }, after = 1500)
        val onRail = focused().single()
        assertTrue("Left never opened the rail: $onRail", onRail.left < 100f)
        snap("100-rail-over-list")
        back(1500)
        assertTrue("Back didn't return to the page", focused().single().left > 100f)
        keys(List(8) { Key.DirectionLeft }, after = 1500)
        assertTrue("Left didn't open the rail a second time", focused().single().left < 100f)
        keys(listOf(Key.DirectionRight), after = 1500)
        assertTrue("Right didn't return to the page", focused().single().left > 100f)
        keys(List(8) { Key.DirectionLeft } + Key.DirectionDown + Key.Enter, after = 3000)
        // The Films page: its tab strip names Best of.
        rule.onNodeWithText("Best of").assertExists()
    }

    /** A title page has the rail one Left away too. */
    @Test fun leftOpensRailOnATitle() {
        show(Route.Details("m1")); settle(1500)
        keys(List(4) { Key.DirectionLeft }, after = 1500)
        val onRail = focused().single()
        assertTrue("Left never opened the rail: $onRail", onRail.left < 100f)
        snap("101-rail-over-title")
    }
}
