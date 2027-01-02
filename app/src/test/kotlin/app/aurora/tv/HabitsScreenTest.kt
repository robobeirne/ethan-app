package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import app.aurora.silo.CatalogQuery
import app.aurora.silo.HomeSection
import app.aurora.silo.PlayRequest
import app.aurora.silo.Profile
import app.aurora.silo.lounge.SpeedBook
import app.aurora.tv.ui.nav.BrowseFilter
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.player.DemoEngine
import app.aurora.tv.ui.screens.RowShelf
import app.aurora.tv.ui.screens.SimpleLock
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The ten changes of 0.26, driven with the remote: Your next film, See all, own rows,
 * Simple mode, hold OK for 2×, speed per series, confirm before a big mark, subtitles
 * for foreign sound, incognito, the full synopsis and hidden film plots.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class HabitsScreenTest {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var graph: Graph

    @OptIn(coil3.annotation.DelicateCoilApi::class)
    @Before fun setUp() {
        coil3.SingletonImageLoader.reset()
        // An offer to undo from the test before would take this one's Menu key.
        app.aurora.tv.ui.components.Undo.flush()
        app.aurora.tv.ui.components.loaderDispatcher = kotlinx.coroutines.Dispatchers.Main
        graph = (ApplicationProvider.getApplicationContext<AuroraApp>()).graph
        graph.enterDemo(true)
        graph.store.profile = Profile("p1", "Alex", isPrimary = true)
        DemoEngine.lockSpeed = false
    }

    @After fun tearDown() { DemoEngine.lockSpeed = false }

    private fun show(route: Route, ms: Long = 4000) { rule.setContent { AuroraRoot(graph, route) }; settle(ms) }

    private fun settle(ms: Long = 4000) {
        repeat((ms / 100).toInt()) { i ->
            Thread.sleep(100); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            if (i % 5 == 4) rule.onRoot().captureToImage()
        }
    }

    private fun back(after: Long = 2500) {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        settle(after)
    }

    private fun keys(k: List<Key>, after: Long = 2500) {
        k.forEach { key -> rule.onRoot().performKeyInput { pressKey(key) }; settle(300) }
        settle(after)
    }

    private fun <T> read(block: suspend () -> T): T = kotlinx.coroutines.runBlocking { block() }

    private fun focusedLabel(): String = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().firstOrNull()?.config?.let { c ->
        c.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription)?.joinToString()
            ?: c.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString()
    }.orEmpty()

    private fun snap(name: String) = rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
    private fun labelled(text: String) = rule.onAllNodes(hasContentDescription(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    // ---- Your next film

    @Test fun homeOffersTheNextFilmOfASagaYouStarted() {
        // A Quiet Harbour is watched. Tideline's next film on the server is Undercurrent.
        // Tonight's programme sits between Continue Watching and this row, and has its own tests
        // in AuroraLookTest. Off here, so the row is on the first screen.
        graph.settings.tonightStrip = false
        show(Route.Main(), 6000)
        // Two films and several series are under way: they share one Continue watching row.
        keys(listOf(Key.DirectionDown, Key.DirectionDown))
        assertTrue("the row is on Home", has("Your next film"))
        assertTrue("under Continue Watching comes the next film: ${focusedLabel()}", focusedLabel().contains("Undercurrent"))
        assertTrue("beside it stands the road it is on", has("Tideline") && has("You have watched 1 of"))
        snap("140-your-next-film")
        keys(listOf(Key.Menu))
        assertTrue(has("See the Tideline road"))
        rule.onNodeWithText("Drop from Your next film").performClick(); settle(2000)
        assertFalse("the row leaves with its only film: ${rule.onAllNodes(androidx.compose.ui.test.hasText("Your next film", substring = true)).fetchSemanticsNodes().map { it.config }}", has("Your next film"))
        assertEquals(mapOf("tideline" to 1), app.aurora.silo.lounge.NextFilms.dropped(graph.settings.nextFilmDropped))
    }

    @Test fun theNextFilmRowCanBeTurnedOff() {
        graph.settings.nextFilmRow = false
        graph.settings.onThisDay = false
        graph.settings.providerRow = false
        // Tonight's programme has its own tests in AuroraLookTest: these count Home's rows.
        graph.settings.tonightStrip = false
        show(Route.Main(), 6000)
        keys(listOf(Key.DirectionDown, Key.DirectionDown))
        assertFalse(has("Your next film"))
    }

    // ---- Own rows and See all

    @Test fun anOwnRowSitsUnderContinueWatchingAndEndsInSeeAll() {
        graph.settings.nextFilmRow = false
        graph.settings.onThisDay = false
        graph.settings.providerRow = false
        // Tonight's programme has its own tests in AuroraLookTest: these count Home's rows.
        graph.settings.tonightStrip = false
        graph.settings.ownRows = OwnRows.save(listOf(OwnRow("", BrowseFilter(sort = "title"))))
        val total = read { graph.demoCatalog.query(BrowseFilter(sort = "title").let { CatalogQuery(type = "video", sort = "title", desc = false, limit = 100) }) }.items.size
        show(Route.Main(), 6000)
        // Two films and several series are under way: they share one Continue watching row.
        keys(listOf(Key.DirectionDown, Key.DirectionDown))
        assertTrue("the row is named after its rules", has("Films and series, A to Z"))
        assertTrue("first card of the own row: ${focusedLabel()}", focusedLabel().isNotEmpty() && !focusedLabel().contains("See all"))
        keys(List(20) { Key.DirectionRight }, after = 1500)
        assertTrue("twenty cards, then the tile: ${focusedLabel()}", focusedLabel().startsWith("See all"))
        assertTrue("the tile says where it leads", focusedLabel().endsWith("in Films and series, A to Z"))
        snap("141-see-all-tile")
        keys(listOf(Key.Enter), after = 3500)
        assertTrue("the whole row opens as a grid with its filters", has("Films and series, A to Z") && has("titles"))
        assertTrue("more than the row showed", total > 20)
        back()
        assertTrue("Back lands on the tile: ${focusedLabel()}", focusedLabel().startsWith("See all"))
    }

    @Test fun aRowsGridShowsEveryTitle() {
        val all = read { graph.demoCatalog.query(CatalogQuery(type = "video", sort = "title", desc = false, limit = 25)) }.items
        RowShelf.put(HomeSection(id = "shelf", title = "Everything, A to Z", sectionType = "genre", items = all))
        show(Route.RowGrid("shelf", "Everything, A to Z"))
        assertTrue(has("Everything, A to Z"))
        assertTrue(has("${all.size} titles"))
        assertTrue("focus starts on the first poster: ${focusedLabel()}", focusedLabel().contains(all.first().title))
    }

    @Test fun theRowMakerBuildsARowFromRules() {
        show(Route.RowMaker(0))
        assertTrue(has("Make your own row"))
        assertTrue("the preview is named after the rules", has("Recently added unwatched films"))
        assertTrue("and counted", has("titles"))
        keys(listOf(Key.Enter))
        rule.onNodeWithText("Series").performClick(); settle(2500)
        assertTrue("the name follows the rule", has("Recently added unwatched series"))
        rule.onNodeWithText("Order").performClick(); settle(1500)
        rule.onNodeWithText("Top rated on IMDb").performClick(); settle(2500)
        rule.onNodeWithText("Cards").performClick(); settle(1500)
        rule.onNodeWithText("Posters").performClick(); settle(2500)
        assertTrue(has("Top rated unwatched series"))
        snap("142-row-maker")
        rule.onNodeWithText("Add this row to Home").performClick(); settle(1500)
        val saved = OwnRows.parse(graph.settings.ownRows).single()
        assertEquals("series", saved.filter.type)
        assertEquals("rating_imdb", saved.filter.sort)
        assertEquals("unwatched", saved.filter.watched)
        assertTrue(saved.posters)
    }

    @Test fun ownRowsShowAsTheCardsTheyAsk() {
        graph.settings.nextFilmRow = false
        graph.settings.onThisDay = false
        graph.settings.providerRow = false
        // Tonight's programme has its own tests in AuroraLookTest: these count Home's rows.
        graph.settings.tonightStrip = false
        graph.settings.ownRows = OwnRows.save(listOf(OwnRow("", BrowseFilter(type = "series", sort = "rating_imdb"), posters = true), OwnRow("Friday night", BrowseFilter(type = "movie", genre = "Drama", sort = "random"))))
        show(Route.Main(), 6000)
        keys(listOf(Key.DirectionDown, Key.DirectionDown))
        assertTrue(has("Top rated series"))
        snap("143-own-rows-on-home")
        keys(listOf(Key.DirectionDown))
        assertTrue("a second own row follows the first", has("Friday night"))
    }

    // ---- Simple mode

    @Test fun simpleModeIsOnePageThatPlays() {
        graph.settings.simplePin = SimpleLock.hash("2580")
        graph.settings.simpleMode = true
        show(Route.Main(), 6000)
        assertTrue(has("Hello, Alex"))
        assertTrue(has("Carry on"))
        assertFalse("no side bar", labelled("Settings") || has("Settings"))
        assertTrue("focus starts on a card that plays: ${focusedLabel()}", focusedLabel().startsWith("Play "))
        snap("144-simple-mode")
        val card = focusedLabel()
        keys(listOf(Key.Enter), after = 3000)
        assertFalse("OK plays at once", has("Hello, Alex"))
        back(); back()
        assertTrue("Back from the player is Home again", has("Hello, Alex"))
        assertEquals("on the card that was played", card, focusedLabel())
        back()
        assertTrue("Back never leaves the app", has("Hello, Alex"))
    }

    @Test fun onlyThePinLeavesSimpleMode() {
        graph.settings.simplePin = SimpleLock.hash("2580")
        graph.settings.simpleMode = true
        show(Route.Main(), 6000)
        keys(List(8) { Key.DirectionDown }, after = 1500)
        assertEquals("Grown-ups", focusedLabel())
        keys(listOf(Key.Enter))
        assertTrue(has("Enter the PIN to leave Simple mode"))
        keys(List(4) { Key.Enter }, after = 800) // 1111
        assertTrue("a wrong PIN stays locked", has("Wrong PIN. Try again."))
        assertTrue(graph.settings.simpleMode)
        snap("145-simple-mode-pin")
        // 2, 5, 8, 0 run down the middle of the pad.
        keys(listOf(Key.DirectionRight, Key.Enter, Key.DirectionDown, Key.Enter, Key.DirectionDown, Key.Enter, Key.DirectionDown, Key.Enter), after = 3500)
        assertFalse("the right PIN brings the full app back", graph.settings.simpleMode)
        assertFalse(has("Hello, Alex"))
    }

    @Test fun simpleModeIsSetUpWithAPinEnteredTwice() {
        show(Route.SimpleSetup)
        assertTrue(has("Simple mode"))
        snap("146-simple-mode-setup")
        assertTrue(focusedLabel(), focusedLabel().startsWith("Simple mode, choose a PIN and turn it on") && "OK plays at once" in focusedLabel())
        keys(listOf(Key.Enter))
        assertTrue(has("Choose a 4-digit PIN"))
        keys(List(4) { Key.Enter }, after = 1200)
        assertTrue("asked a second time", has("Enter the PIN once more"))
        assertFalse(graph.settings.simpleMode)
        keys(List(4) { Key.Enter }, after = 4000)
        assertTrue(graph.settings.simpleMode)
        assertTrue(SimpleLock.opens(graph.settings.simplePin, "1111"))
        assertTrue("the app is in Simple mode at once", has("Hello, Alex"))
    }

    // ---- The player

    @Test fun holdingOkPlaysAtDoubleSpeedUntilLetGo() {
        show(Route.Player(PlayRequest("m3", startAt = 600.0)), 5000)
        rule.onRoot().performKeyInput { keyDown(Key.DirectionCenter); advanceEventTime(1200) }
        settle(600)
        assertTrue("the pill names the speed", has("2× while you hold OK"))
        snap("147-hold-ok-2x")
        rule.onRoot().performKeyInput { keyUp(Key.DirectionCenter) }
        settle(800)
        assertFalse("letting go hands the speed back", has("2× while you hold OK"))
        assertFalse("a hold is not a pause", has("Ends "))
    }

    @Test fun aShortPressStillPauses() {
        show(Route.Player(PlayRequest("m3", startAt = 600.0)), 5000)
        keys(listOf(Key.DirectionCenter), after = 1000)
        assertTrue("the controls come back", has("Ends "))
        assertFalse(has("2× while you hold OK"))
    }

    @Test fun aSeriesKeepsTheSpeedYouChoose() {
        show(Route.Player(PlayRequest("s0e1x4", startAt = 900.0)), 5000)
        keys(listOf(Key.Info), after = 1500)
        assertTrue("the sheet opens on speed", has("Speed") && has("Voices"))
        assertTrue(has("Kept for every episode of this series"))
        rule.onNodeWithText("1.25×").performClick(); settle(800)
        assertEquals(1.25f, SpeedBook.get(graph.settings.seriesSpeeds, "s0"))
        assertTrue("and says so", app.aurora.tv.ui.components.Toast.message?.contains("for every episode of Lowtide") == true)
        snap("148-speed-per-series")
    }

    @Test fun passthroughSoundSaysWhySpeedIsFixed() {
        DemoEngine.lockSpeed = true
        show(Route.Player(PlayRequest("m3", startAt = 600.0)), 5000)
        rule.onRoot().performKeyInput { keyDown(Key.DirectionCenter); advanceEventTime(1200) }
        settle(400)
        assertFalse(has("2× while you hold OK"))
        assertTrue("a plain reason, not a dead button: ${app.aurora.tv.ui.components.Toast.message}", app.aurora.tv.ui.components.Toast.message?.startsWith("Speed stays at 1×") == true)
        rule.onRoot().performKeyInput { keyUp(Key.DirectionCenter) }
        settle(3500)
        keys(listOf(Key.Info), after = 1500)
        assertTrue("the panel says it in full", has("can’t be sped up"))
        snap("149-speed-locked")
    }

    @Test fun foreignSoundTurnsSubtitlesOn() {
        // Ice Road is Norwegian. The profile reads English.
        // Step by step: left to itself the test clock runs past the few seconds the line stands.
        rule.mainClock.autoAdvance = false
        show(Route.Player(PlayRequest("s5e1x1")), 1500)
        assertTrue("says why subtitles came on: ${app.aurora.tv.ui.components.Toast.message}", app.aurora.tv.ui.components.Toast.message?.startsWith("Subtitles on: this is in Norwegian") == true)
    }

    @Test fun anEnglishFilmStartsWithoutSubtitles() {
        show(Route.Player(PlayRequest("m3")), 1500)
        assertFalse(app.aurora.tv.ui.components.Toast.message?.startsWith("Subtitles on") == true)
    }

    @Test fun theForeignSubtitleRuleCanBeTurnedOff() {
        graph.settings.subsForForeignAudio = false
        show(Route.Player(PlayRequest("s5e1x1")), 1500)
        assertFalse(app.aurora.tv.ui.components.Toast.message?.startsWith("Subtitles on") == true)
    }

    @Test fun incognitoLeavesNoResumePoint() {
        rule.mainClock.autoAdvance = false
        show(Route.Player(PlayRequest("m3", startAt = 600.0, incognito = true)), 1200)
        assertTrue(app.aurora.tv.ui.components.Toast.message?.startsWith("Incognito") == true)
        rule.mainClock.autoAdvance = true
        settle(4000)
        keys(listOf(Key.DirectionCenter), after = 1000)
        assertTrue("the badge shows with the controls", has("Incognito: not saved to your history"))
        snap("150-incognito")
        back(); back()
        assertNull("nothing to resume", read { graph.demoCatalog.item("m3") }.progress)
    }

    @Test fun aNormalPlayStillKeepsItsPlace() {
        show(Route.Player(PlayRequest("m3", startAt = 600.0)), 5000)
        back(); back()
        assertTrue("the resume point is saved", (read { graph.demoCatalog.item("m3") }.progress ?: 0f) > 0f)
    }

    // ---- Title pages

    @Test fun markingAWholeSeriesAsksFirst() {
        show(Route.Details("s3"))
        // Under More, with the rest of what is done once in a while.
        fun ask() { rule.onNodeWithText("More").performClick(); settle(1500); rule.onNodeWithText("Mark every episode watched").performClick(); settle(1500) }
        ask()
        assertTrue(has("Mark all of Signal Fires as watched?"))
        assertEquals("Cancel has focus, so a second press of OK is safe", "Cancel", focusedLabel())
        snap("151-confirm-series-mark")
        keys(listOf(Key.Enter), after = 1500)
        assertFalse("Cancel changes nothing", read { graph.demoCatalog.item("s3") }.played)
        ask()
        rule.onNodeWithText("Mark every episode watched").performClick(); settle(2500)
        assertTrue(read { graph.demoCatalog.item("s3") }.played)
    }

    @Test fun aSeasonIsMarkedInOneGo() {
        show(Route.Details("s0"))
        rule.onNodeWithText("All episodes").performClick(); settle(2500)
        assertTrue(has("Hold OK on a season"))
        // Seasons sit left of the episodes. Menu is the remote's other way to a long press.
        keys(listOf(Key.DirectionLeft), after = 800)
        assertTrue("focus is on the season: ${focusedLabel()}", focusedLabel().contains("Season"))
        keys(listOf(Key.Menu), after = 1500)
        assertTrue("asks before it marks: ${focusedLabel()}", has("Mark all of Season"))
        snap("152-confirm-season-mark")
        // Both answers stand beside Cancel, every word whole.
        rule.onNodeWithText("Unwatched").assertIsDisplayed()
        rule.onNodeWithText("Watched").performClick(); settle(2500)
        val season = read { graph.demoCatalog.seasons("s0") }.first()
        assertTrue("every episode of the season is watched", read { graph.demoCatalog.episodes("s0", season.number) }.all { it.played })
    }

    @Test fun aLongSynopsisOpensInFull() {
        val film = read { graph.demoCatalog.item("m15") }
        show(Route.Details("m15"))
        assertTrue("a long plot is cut on the page", has("More…"))
        rule.onNodeWithContentDescription("Press OK to read all of it", substring = true).performClick(); settle(1500)
        assertTrue("the panel holds the last words of the plot", has(film.overview!!.takeLast(40)))
        snap("153-synopsis")
        back(1500)
        assertTrue("Back closes the panel and stays on the title", has("More…"))
    }

    @Test fun aShortSynopsisIsPlainText() {
        show(Route.Details("m16"))
        assertFalse(has("More…"))
        assertFalse(labelled("Press OK to read all of it"))
    }

    @Test fun anUnwatchedFilmsPlotCanStayHidden() {
        graph.settings.hideFilmPlots = true
        val film = read { graph.demoCatalog.item("m3") }
        show(Route.Details("m3"))
        assertFalse("the plot is not on the page", has(film.overview!!.take(40)))
        assertTrue(labelled("Plot hidden until you have watched this"))
        snap("154-plot-hidden")
        rule.onNodeWithContentDescription("Plot hidden until you have watched this", substring = true).performClick(); settle(1500)
        assertTrue("OK shows it", has(film.overview!!.take(40)))
    }

    @Test fun aWatchedFilmShowsItsPlot() {
        graph.settings.hideFilmPlots = true
        val film = read { graph.demoCatalog.item("m2") }
        show(Route.Details("m2"))
        assertTrue(has(film.overview!!.take(40)))
    }

    // ---- Settings

    @Test fun theNewSwitchesAreInSettings() {
        show(Route.SettingsPage("playback"))
        listOf("Subtitles for foreign sound", "Ask after episodes in a row", "Ask once at bedtime").forEach { name ->
            var seen = has(name)
            repeat(30) { if (!seen) { keys(listOf(Key.DirectionDown), after = 0); seen = has(name) } }
            assertTrue("$name is missing from Playback", seen)
        }
    }
}
