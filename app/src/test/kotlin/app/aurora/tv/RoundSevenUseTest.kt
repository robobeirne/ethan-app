package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import app.aurora.silo.PlayRequest
import app.aurora.silo.Profile
import app.aurora.tv.ui.components.Undo
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.screens.SearchMemo
import app.aurora.tv.ui.screens.YouMemo
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private val R = Key.DirectionRight
private val L = Key.DirectionLeft
private val U = Key.DirectionUp
private val D = Key.DirectionDown
private val OK = Key.Enter

/** Round seven, ease of use on the television: what a press does, on the pages and in a film. */
class RoundSevenUseTest : UseBase() {
    private val alex = Profile("p1", "Alex", isPrimary = true)

    @Before @After fun asNew() {
        Undo.flush(); YouMemo.last = null; YouMemo.profile = null; SearchMemo.clear()
        graph.store.profile = alex; graph.settings.kidsMode = "auto"; graph.settings.kidsPin = ""; graph.settings.leftBySum = false
        graph.settings.recentSearches = ""; graph.grownUp = false; graph.kidsChanged()
    }

    @Test fun aGrownUpsVisitEndsWhenTheAppLeavesTheScreen() {
        graph.settings.kidsMode = "on"; graph.kidsChanged(); graph.grownUp = true
        show(Route.SettingsPage("playback")); settle(1200)
        assertTrue("${panes()}", "Main" !in panes().take(1))
        rule.runOnUiThread { graph.onScreen(false) }; settle(1500)
        assertFalse(graph.grownUp)
        assertFalse("the settings are gone: ${all()}", has("Autoplay"))
    }

    @Test fun thePinIsAlsoSetFromAGrownUpsSettings() {
        show(Route.SettingsPage("people")); settle(1500); snap("r7-people")
        click("Grown-ups’ PIN", 1200)
        assertTrue("${all()}", has("Choose a 4-digit PIN"))
        repeat(2) { for (d in "2580") click("$d", 200); settle(800) }
        assertTrue(graph.settings.kidsPin.isNotEmpty())
    }

    @Test fun youOpensOnTheNewsAndNotOnSomebodyElse() {
        show(Route.Main(Tab.You)); settle(2500); snap("r7-you")
        assertTrue("focus waits on the first door: ${focusedLabel()}", listOf("Notifications", "Coming Up").any { focusedLabel().startsWith(it) })
        assertEquals("p1", graph.store.profile?.id)
    }

    @Test fun theOpenMenuNamesWhatStandsBehindTheFace() {
        show(Route.Main()); settle(1500); keys(listOf(L), 1200); snap("r7-menu")
        assertTrue("${all()}", has("Coming Up"))
        assertTrue("and all of it for the ear", has("Notifications, Coming Up and the Lounge"))
    }

    @Test fun homeNamesItsButtonsAndTheWayToCategories() {
        show(Route.Main()); settle(2000); snap("r7-home")
        assertTrue("${all()}", all().any { it == "More info" } && all().any { it == "My List" } && all().any { it == "Categories" })
        click("Categories", 2000)
        assertEquals(listOf("Categories"), panes())
    }

    @Test fun theRowIsWholeAndHasTheTitleOfTheBigPictureFirst() {
        show(Route.Main()); settle(2000); snap("r8-home")
        assertFalse("no note on it: ${all()}", has("stands above"))
        keys(listOf(D), 1200); snap("r8-home-row")
        // Meridian is the title of the big picture, as the picture r8-home shows.
        assertTrue("the first card: ${focusedLabel()}", focusedLabel().startsWith("Meridian"))
    }

    @Test fun aRatingIsTakenBackWithMenu() {
        val id = "m2"
        val before = runBlocking { graph.catalog.item(id).userRating }
        show(Route.Details(id)); settle(2000)
        click("Rate", 900); keys(listOf(OK), 900)
        assertTrue("${Undo.text}", Undo.text != null)
        rule.runOnUiThread { Undo.take() }; settle(900)
        assertEquals(before, runBlocking { graph.catalog.item(id).userRating })
    }

    @Test fun aRecentSearchGoesWithMenuAndComesBackWithUndo() {
        graph.settings.recentSearches = "moon\nharbour"
        show(Route.Main(Tab.Search)); settle(2000)
        rule.onNode(androidx.compose.ui.test.hasText("moon") and androidx.compose.ui.test.hasClickAction()).performSemanticsAction(SemanticsActions.RequestFocus); settle(500)
        assertTrue("the line says how: ${all()}", has("Menu takes it off the list")); snap("r7-recent")
        keys(listOf(Key.Menu), 900); snap("r8-recent-menu")
        assertTrue("its menu: ${focusedLabel()}", focusedLabel().contains("Take it off the list")); keys(listOf(OK), 900)
        assertEquals("harbour", graph.settings.recentSearches)
        rule.runOnUiThread { Undo.take() }; settle(400)
        assertEquals("moon\nharbour", graph.settings.recentSearches)
    }
    private fun length(id: String) = runBlocking { graph.demoCatalog.watch(id) }.totalSeconds

    @Test fun theCountdownWaitsWhileYouChoose() {
        play("s0e1x4", length("s0e1x4") - 25, 2500)
        val lead = focusedLabel()
        if (!lead.startsWith("Next episode in")) settle(8000)
        assertTrue("the card counts: ${focusedLabel()}", focusedLabel().startsWith("Next episode in"))
        keys(listOf(R), 700); snap("r7-next-waits")
        assertTrue("said on the button: ${all()}", has("Play next episode") && !has("Next episode in"))
        settle(20_000)
        assertTrue("nothing started: ${all()}", has("Play next episode"))
    }

    @Test fun menuInAFilmIsSoundAndSubtitlesAndTheColumnSaysWhoseLook() {
        play("m0", 3000.0); keys(listOf(Key.Menu), 1000)
        assertTrue("${all()}", has("How subtitles look"))
    }

    @Test fun aTimingIsKeptWhenYouLeaveThePanel() {
        show(Route.Player(PlayRequest("m3", startAt = 600.0))); settle(5000)
        keys(listOf(Key.Captions), 900); click("French"); click("Too early or too late?", 1200)
        assertTrue("focus opens on the steps: ${focusedLabel()}", focusedLabel().endsWith("later") || focusedLabel().endsWith("earlier"))
        val stood = focusedLabel()
        keys(listOf(OK, OK), 500); snap("r7-timing")
        back(1500)
        assertTrue("$stood: ${all()}", has("and kept so"))
        keys(listOf(Key.Captions), 900); click("Too early or too late?", 1500)
        assertTrue("it stands there still, with the way to zero: ${all()}", has("0.2 s later") && has("Original timing"))
    }

    @Test fun thePausedPageNamesItsKeysAndDownReachesTheFaces() {
        play("m0", 3000.0); keys(listOf(OK), 500); settle(12_000); snap("r7-paused")
        assertTrue("${all()}", has("OK plays on") && has("Down shows who is in it"))
        keys(listOf(D), 1200); snap("r7-paused-faces")
        assertTrue("the faces take the focus: ${focusedLabel()}", runBlocking { graph.demoCatalog.watch("m0") }.cast.any { it.name in focusedLabel() })
    }

    @Test fun aStreamTheServerEndsIsAPageWithTwoWaysOn() {
        var again = 0; var left = 0
        val w = runBlocking { graph.demoCatalog.watch("m0") }
        rule.setContent { androidx.compose.runtime.CompositionLocalProvider(LocalGraph provides graph, app.aurora.tv.ui.nav.LocalNav provides app.aurora.tv.ui.nav.Navigator(Route.Main())) {
            val mode = androidx.compose.ui.platform.LocalInputModeManager.current
            androidx.compose.runtime.DisposableEffect(Unit) { mode.requestInputMode(androidx.compose.ui.input.InputMode.Keyboard); onDispose { } }
            app.aurora.tv.ui.player.FailedCurtain(w, app.aurora.tv.ui.player.STREAM_ENDED, onRetry = { again++ }, onBack = { left++ }) } }
        settle(1500); snap("r7-stream-ended")
        assertTrue("${all()}", has("Your server ended this stream"))
        assertEquals("Try again", focusedLabel()); keys(listOf(OK), 400); assertEquals(1, again)
        keys(listOf(R), 400); assertEquals("Back", focusedLabel()); keys(listOf(OK), 400); assertEquals(1, left)
    }

    @Test fun aSearchForAPersonHasThePersonFirst() {
        graph.pendingSearch = "okaf"; show(Route.Main(Tab.Search)); settle(1500); snap("r7-person-first")
        val top = { t: String -> rule.onAllNodes(androidx.compose.ui.test.hasText(t)).fetchSemanticsNodes().first().positionInRoot.y }
        assertTrue("${all()}", top("People") < top("Titles"))
    }

    @Test fun aButtonHasOneNameOnFilmsAndEpisodes() {
        play("s0e1x4", 900.0); keys(listOf(D), 900); snap("r7-episode-bar")
        assertFalse("${all()}", all().any { it == "Sleep" || it == "Next" || it == "Sound, subtitles" })
        listOf("Sleep timer", "Next episode", "Sound and subtitles", "Chapters").forEach { n -> assertTrue("$n in ${all()}", has(n)) }
    }

    @Test fun menuIsExplainedOnce() {
        show(Route.SettingsPage("remote")); settle(1000); snap("r7-remote")
        assertTrue("on the pages: ${all()}", has("The menu of the card in focus"))
        repeat(12) { if (!has("Always sound and subtitles")) keys(listOf(D), 300) }
        assertTrue("in a film: ${all()}", has("Always sound and subtitles"))
    }

    @Test fun accessibilityLinksToSettingsKeptElsewhere() {
        show(Route.SettingsPage("access")); settle(1500); snap("r7-access")
        repeat(14) { if (!has("In Sound and subtitles")) keys(listOf(D), 300) }
        assertTrue("${all()}", has("In Sound and subtitles"))
    }
}
