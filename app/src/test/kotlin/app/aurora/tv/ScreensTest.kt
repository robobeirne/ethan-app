package app.aurora.tv

import androidx.compose.ui.test.onAllNodesWithText
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import app.aurora.silo.PlayRequest
import app.aurora.silo.Profile
import app.aurora.tv.ui.nav.BrowseFilter
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.ui.semantics.getOrNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onNodeWithContentDescription
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every main screen, rendered at the Fire TV's 1920x1080 against the demo
 * library. The images land in app/build/outputs/roborazzi.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class ScreensTest {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var graph: Graph

    @OptIn(coil3.annotation.DelicateCoilApi::class)
    @Before fun setUp() {
        // Each test gets a fresh Application: the image loader must not outlive the previous one.
        coil3.SingletonImageLoader.reset()
        app.aurora.tv.ui.components.loaderDispatcher = kotlinx.coroutines.Dispatchers.Main
        graph = (ApplicationProvider.getApplicationContext<AuroraApp>()).graph
        graph.enterDemo(true)
        // These tests count Home's rows. "Your next film" loads late and has its own tests in HabitsScreenTest.
        graph.settings.nextFilmRow = false
        // Tonight's programme has its own tests in AuroraLookTest: these count Home's rows.
        graph.settings.tonightStrip = false
        graph.store.profile = Profile("p1", "Alex", isPrimary = true)
    }

    private fun show(route: Route) {
        rule.setContent { AuroraRoot(graph, route) }
        settle()
    }

    /**
     * Lets demo loads, artwork and animations finish. Robolectric draws only
     * when asked, and images start loading on draw, so draw a frame now and then.
     */
    private fun settle(ms: Long = 4000) {
        repeat((ms / 100).toInt()) { i ->
            Thread.sleep(100); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            if (i % 5 == 4) rule.onRoot().captureToImage()
        }
    }

    private fun keys(k: List<Key>, after: Long = 3000) {
        k.forEach { key -> rule.onRoot().performKeyInput { pressKey(key) }; settle(300) }
        settle(after)
    }

    private fun focused() = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().map { it.boundsInRoot }

    /** What a screen reader would say for the focused element: its label, else its text. */
    private fun focusedLabel(): String {
        val n = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().single()
        val c = n.config
        return c.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription)?.joinToString()
            ?: c.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString()
            ?: n.boundsInRoot.toString()
    }

    /** The remote's Back, through the activity, as Fire OS delivers it. */
    private fun back(after: Long = 3000) {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        settle(after)
    }

    /** Back as a real remote sends it: key down then key up through the activity's window. */
    private fun remoteBack(after: Long = 3000) {
        rule.runOnUiThread {
            val a = rule.activity
            a.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_BACK))
            a.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_BACK))
        }
        settle(after)
    }

    private fun snap(name: String) = rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")

    @Test fun connect() { graph.enterDemo(false); graph.store.server = null; show(Route.Connect); snap("01-connect") }

    @Test fun profiles() { show(Route.Profiles); snap("02-profiles") }

    @Test fun home() { show(Route.Main()); snap("03-home") }

    @Test fun homeRows() {
        show(Route.Main())
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionRight, Key.DirectionRight))
        snap("04-home-rows")
    }

    @Test fun details() { show(Route.Details("m7")); snap("05-details") }

    @Test fun episodes() {
        show(Route.Details("s0"))
        keys(listOf(Key.DirectionDown, Key.Enter)) // the All episodes tab
        snap("06-episodes")
    }

    @Test fun search() {
        show(Route.Main(Tab.Search))
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.Enter)) // types "m"
        snap("07-search")
    }

    @Test fun myList() { show(Route.Main(Tab.MyList)); snap("08-my-list") }

    @Test fun player() {
        // Past the intro, so OK pauses the episode and does not press Skip Intro.
        show(Route.Player(PlayRequest("s0e1x4", startAt = 600.0)))
        keys(listOf(Key.Enter), after = 1000) // pause: controls come back
        snap("09-player")
    }

    @Test fun playerEpisodes() {
        show(Route.Player(PlayRequest("s0e1x4", startAt = 900.0)))
        keys(listOf(Key.Enter), after = 1000) // pause: controls come back
        rule.onNodeWithContentDescription("Episodes").performClick(); settle(3000)
        snap("48-player-episodes")
    }

    @Test fun playerScrub() {
        show(Route.Player(PlayRequest("m0")))
        keys(listOf(Key.Back)) // hide the controls
        keys(listOf(Key.DirectionRight, Key.DirectionRight, Key.DirectionRight), after = 0)
        snap("10-player-scrub")
    }

    @Test fun skipIntro() {
        show(Route.Player(PlayRequest("s0e1x2", startAt = 40.0)))
        keys(listOf(Key.Back))
        snap("11-skip-intro")
    }

    @Test fun postPlay() {
        show(Route.Player(PlayRequest("s0e1x4", startAt = 2570.0)))
        snap("12-next-episode")
    }

    @Test fun rail() {
        show(Route.Main())
        keys(listOf(Key.DirectionLeft))
        snap("13-rail")
    }

    @Test fun topTen() {
        show(Route.Main())
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown))
        snap("14-top-ten")
    }

    @Test fun cardMenu() {
        show(Route.Main())
        keys(listOf(Key.DirectionDown, Key.Menu))
        snap("15-card-menu")
    }

    @Test fun films() { show(Route.Main(Tab.Films)); snap("16-films") }

    @Test fun browse() { show(Route.Main(Tab.Browse)); snap("17-browse") }

    @Test fun browseFiltered() {
        show(Route.Browse(BrowseFilter(type = "movie", language = "ko", sort = "rating_imdb")))
        snap("18-browse-filtered")
    }

    @Test fun person() { show(Route.Person("p0")); snap("19-person") }

    @Test fun settings() { show(Route.Main(Tab.Settings)); snap("20-settings") }

    @Test fun collection() {
        show(Route.Details("m15"))
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.Enter))
        snap("21-collection")
    }

    // ---- Added in 0.3.0 ----

    @Test fun searchRequests() {
        graph.pendingSearch = "harbour"
        show(Route.Main(Tab.Search))
        snap("22-search-requests")
    }

    @Test fun requestPanel() {
        graph.pendingSearch = "salt"
        show(Route.Main(Tab.Search))
        keys(listOf(Key.DirectionRight, Key.DirectionRight, Key.DirectionRight, Key.DirectionRight, Key.DirectionRight, Key.DirectionRight, Key.DirectionRight, Key.DirectionDown, Key.Enter))
        snap("23-request-panel")
    }

    @Test fun myRequests() {
        show(Route.Main(Tab.MyList))
        keys(listOf(Key.DirectionUp, Key.DirectionRight, Key.DirectionRight, Key.DirectionRight, Key.DirectionRight, Key.Enter))
        snap("24-my-requests")
    }

    @Test fun homeRowsEditor() { show(Route.HomeRows); snap("25-home-rows-editor") }

    @Test fun subtitleStyle() { show(Route.SubtitleStyle); snap("26-subtitle-style") }

    @Test fun chapters() {
        show(Route.Player(PlayRequest("m0", startAt = 1500.0)))
        keys(listOf(Key.Enter, Key.DirectionRight, Key.DirectionRight, Key.DirectionRight, Key.Enter), after = 2000)
        snap("27-player-chapters")
    }

    @Test fun findSubtitles() {
        show(Route.Player(PlayRequest("m0", startAt = 600.0)))
        keys(listOf(Key.Enter, Key.DirectionRight, Key.DirectionRight, Key.DirectionRight, Key.DirectionRight, Key.Enter), after = 1500)
        keys(listOf(Key.DirectionRight, Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.Enter), after = 1500)
        keys(listOf(Key.Enter), after = 2500)
        snap("28-find-subtitles")
    }

    @Test fun mergedRow() {
        graph.settings.mergeRows = true
        show(Route.Main())
        keys(listOf(Key.DirectionDown))
        snap("29-merged-row")
        graph.settings.mergeRows = false
    }

    @Test fun screensaver() {
        graph.saveHome(kotlinx.coroutines.runBlocking { graph.catalog.home() })
        rule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(LocalGraph provides graph) { app.aurora.tv.ui.components.Screensaver() }
        }
        settle()
        snap("30-screensaver")
    }

    @Test fun update() {
        val apk = app.aurora.tv.update.ReleaseAsset("aurora-0.8.0.apk", "https://example.invalid/aurora.apk", 21_400_000)
        val rel = app.aurora.tv.update.Release("v0.8.0", body = "- Faster Home on the Fire TV Stick Lite\n- Profile pictures\n- Fixes for subtitle timing")
        rule.setContent {
            val input = androidx.compose.ui.platform.LocalInputModeManager.current
            androidx.compose.runtime.LaunchedEffect(Unit) { input.requestInputMode(androidx.compose.ui.input.InputMode.Keyboard) }
            androidx.compose.runtime.CompositionLocalProvider(LocalGraph provides graph, app.aurora.tv.ui.nav.LocalNav provides app.aurora.tv.ui.nav.Navigator(Route.Main())) {
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(app.aurora.tv.ui.theme.G.ground)) {
                    app.aurora.tv.ui.screens.SettingsTab()
                    app.aurora.tv.ui.screens.UpdatePanel(app.aurora.tv.update.UpdateCheck.Available(rel, apk)) {}
                }
            }
        }
        settle(1500)
        snap("31-update")
    }

    // ---- Added in 0.4.0 ----

    @Test fun seriesRows() {
        show(Route.Main(Tab.Series))
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown))
        snap("32-series-new-on")
    }

    @Test fun allSeries() {
        show(Route.Main(Tab.Series))
        // Up from Play reaches the tab strip on Home. 0.47: All is the next tab.
        keys(listOf(Key.DirectionUp), after = 600)
        keys(listOf(Key.DirectionRight, Key.Enter))
        snap("33-all-series")
        org.junit.Assert.assertTrue("All Series did not open", rule.onAllNodesWithText("Filter", substring = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun filmsCollections() {
        show(Route.Main(Tab.Films))
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionDown))
        snap("34-films-collections")
    }

    // ---- Added in 0.5.0 ----

    @Test fun categoriesFilms() { show(Route.Main(Tab.Browse)); keys(listOf(Key.DirectionDown, Key.DirectionDown)); snap("35-categories-films") }

    @Test fun categoriesSeries() {
        show(Route.Main(Tab.Browse))
        keys(listOf(Key.DirectionRight, Key.Enter, Key.DirectionDown, Key.DirectionDown, Key.DirectionDown))
        snap("36-categories-series")
    }

    /** From the side menu on a scrolled Categories page, Right goes back into the page. */
    @Test fun categoriesRightLeavesTheRail() {
        show(Route.Main(Tab.Browse))
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionDown))
        val tile = focused().single()
        keys(listOf(Key.DirectionLeft, Key.DirectionLeft, Key.DirectionLeft, Key.DirectionLeft))
        val onRail = focused().single()
        snap("36b-categories-rail")
        org.junit.Assert.assertTrue("never reached the rail: $tile then $onRail", onRail.left < 100f)
        keys(listOf(Key.DirectionRight))
        snap("36c-categories-rail-right")
        val after = focused().single()
        org.junit.Assert.assertTrue("focus stayed on the rail at $onRail, now $after", after.left > 100f)
    }

    /** Settings takes focus when it opens, and Right from the side menu returns to it. */
    @Test fun settingsOpensAndRightReturns() {
        show(Route.Main(Tab.Settings))
        val first = focused().single()
        org.junit.Assert.assertTrue("Settings has no focus at $first", first.left > 100f)
        keys(listOf(Key.DirectionLeft, Key.DirectionLeft, Key.DirectionLeft))
        val onRail = focused().single()
        org.junit.Assert.assertTrue("never reached the rail: $onRail", onRail.left < 100f)
        keys(listOf(Key.DirectionRight))
        snap("40-settings-back-from-rail")
        org.junit.Assert.assertTrue("focus stayed on the rail", focused().single().left > 100f)
    }

    /** All Films A to Z: the letter rail jumps the grid, and Back returns to the start of the list. */
    @Test fun gridLetterRail() {
        graph.settings.posterTitles = true
        try {
            show(Route.Main(Tab.Films))
            rule.onNodeWithText("All").performClick(); settle()
            rule.onNodeWithText("Sort: Added to server").performClick(); settle(1200)
            rule.onNodeWithText("Title").performClick(); settle()
            rule.onNodeWithText("Sort: Title").assertExists()
            val rail = rule.onAllNodesWithContentDescription("Jump to", substring = true)
            org.junit.Assert.assertTrue("no letter rail", rail.fetchSemanticsNodes().size >= 4)
            rail[3].performClick(); settle()
            rule.onNodeWithText(", from ", substring = true).assertExists()
            org.junit.Assert.assertFalse("focus left the grid", focusedLabel().startsWith("Jump to"))
            snap("47-all-films-jump")
            back()
            rule.onNodeWithText(", from ", substring = true).assertDoesNotExist()
        } finally { graph.settings.posterTitles = false }
    }

    /** All Films: the chip beside Sort turns the order round. */
    @Test fun gridSortTurnsRound() {
        show(Route.Main(Tab.Films))
        rule.onNodeWithText("All").performClick(); settle()
        snap("41-all-films")
        rule.onNodeWithText("Sort: Added to server").assertExists()
        rule.onNodeWithText("Newest first").performClick(); settle()
        rule.onNodeWithText("Oldest first").assertExists()
        snap("42-all-films-oldest-first")
    }

    /** My List, Collections: an MDBList list synced by Silo, a hand-made one, and lists on the account to add. */
    @Test fun mdbListCollections() {
        show(Route.Main(Tab.MyList))
        rule.onNodeWithText("Collections").performClick(); settle()
        rule.onNodeWithText("Weekend picks").assertExists()
        rule.onNodeWithText("2 more on your account").assertExists()
        snap("50-collections")
        rule.onNodeWithText("Add from MDBList").performClick(); settle(1500)
        snap("51-add-from-mdblist")
        rule.onNodeWithText("Slow Sunday series · 4 series").performClick(); settle()
        rule.onNodeWithText("Slow Sunday series").assertExists()
        rule.onNodeWithText("1 more on your account").assertExists()
        rule.onNodeWithText("Weekend picks").performClick(); settle()
        rule.onNodeWithText("6 titles").assertExists()
        snap("52-collection")
    }

    /** Can't decide?: Silo's picks one at a time, with why each is here. Next pick moves on. */
    @Test fun watchTonight() {
        show(Route.Main())
        rule.onNodeWithText("Can't decide?").performClick(); settle()
        rule.onNodeWithText("PICKED FOR YOUR TASTE").assertExists()
        rule.onNodeWithText("1 of", substring = true).assertExists()
        snap("53-watch-tonight")
        rule.onNodeWithText("Next pick").performClick(); settle(1500)
        rule.onNodeWithText("2 of", substring = true).assertExists()
        rule.onNodeWithText("Pick up again").performClick(); settle()
        rule.onNodeWithText("YOU STARTED THIS").assertExists()
    }

    /** Home: Silo's For You rows after the first row, and an admin's row of collections that opens a collection with Shuffle. */
    @Test fun homeCollectionRowAndForYou() {
        show(Route.Main())
        fun page() = rule.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction() and
            androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange))[0]
        page().performScrollToNode(androidx.compose.ui.test.hasText("Because You Enjoy Slow-Burn Mysteries")); settle(1500)
        rule.onNodeWithText("Because You Enjoy Slow-Burn Mysteries").assertExists()
        page().performScrollToNode(androidx.compose.ui.test.hasText("Award Collections")); settle(1500)
        rule.onNodeWithText("Oscar Winners").assertExists()
        snap("54-home-collections")
        rule.onNodeWithText("Oscar Winners").performClick(); settle()
        rule.onNodeWithText("7 titles").assertExists()
        rule.onNodeWithText("Shuffle").assertExists()
        snap("55-server-collection")
    }

    /** A series page offers Shuffle when Silo shuffles series. */
    @Test fun seriesShuffle() {
        graph.loadFeatures()
        show(Route.Details("s0"))
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("More"))[0].performClick(); settle(900)
        rule.onNodeWithText("Shuffle episodes").assertExists()
        snap("57-details-shuffle")
    }

    /** The card menu on a resumable title offers Clear progress, and the card leaves Continue Watching. */
    @Test fun clearProgress() {
        show(Route.Main())
        keys(listOf(Key.DirectionDown, Key.Menu))
        rule.onNodeWithText("Clear progress").assertExists()
        snap("56-clear-progress")
        rule.onNodeWithText("Clear progress").performClick()
        // The note stays 2.5 seconds on the app's clock. The test clock runs ahead while Home reloads
        // (1.4 to 2 seconds in one step), so look in short steps from the press, not once at the end.
        var said = false
        repeat(8) { if (!said) { settle(100); said = rule.onAllNodesWithText("Progress cleared").fetchSemanticsNodes().isNotEmpty() } }
        assertTrue("the app says the progress is cleared", said)
    }

    /** My List > Watched: newest plays first with the day under each poster, and the menu takes one out of history. */
    @Test fun watchedHistory() {
        show(Route.Main(Tab.MyList))
        rule.onNodeWithText("Watched").performClick(); settle(1500)
        snap("58-watched")
        keys(listOf(Key.DirectionDown, Key.Menu))
        rule.onNodeWithText("from history", substring = true).assertExists()
    }

    /** The bell on the rail, the inbox with plain-words notifications, and Mark all as read. */
    @Test fun inbox() {
        graph.loadFeatures()
        show(Route.Main(Tab.Inbox)); settle(1500)
        rule.onAllNodesWithText("New episode of", substring = true)[0].assertExists()
        // The count stands twice: on the page and on the profile row of the rail.
        assertTrue(rule.onAllNodesWithText("2 unread").fetchSemanticsNodes().size == 2)
        snap("59-inbox")
        rule.onNodeWithText("Mark all as read").performClick(); settle(1200)
        assertTrue("a count outlived Mark all as read", rule.onAllNodesWithText("2 unread").fetchSemanticsNodes().isEmpty())
    }

    /**
     * A film with two cuts: More names the cut which plays and the panel lists both. With nothing watched yet the
     * theatrical cut goes before an extended one, as on Silo's own apps, though the extended file has the better picture.
     */
    @Test fun versionPicker() {
        show(Route.Details("m7"))
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("More"))[0].performClick(); settle(900)
        rule.onNodeWithText("Version: Theatrical Cut").performClick(); settle(1200)
        rule.onNodeWithText("Extended Edition", substring = true).assertExists()
        snap("60-version-picker")
    }

    /** Age advice from Silo's roaming setting: shown next to the rating, with its source named. */
    @Test fun ageAdvice() {
        graph.demoCatalog.demoSettings[ServerFeatures.SHOW_ADVISORY] = kotlinx.serialization.json.JsonPrimitive(true)
        graph.loadFeatures()
        show(Route.Details("m1")); settle(1200)
        val advice = androidx.compose.ui.test.hasText("Common Sense", substring = true) or androidx.compose.ui.test.hasText("(MDBList)", substring = true)
        assertTrue(rule.onAllNodes(advice, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }

    // ---- Added in 0.13 ----

    /** Coming Up: a row per day of new episodes for shows in progress; Everything adds home releases. */
    @Test fun comingUp() {
        show(Route.Main(Tab.Coming)); settle(1200)
        rule.onAllNodesWithText("Premiere".uppercase(), substring = true).fetchSemanticsNodes()
        snap("61-coming-up")
        rule.onNodeWithText("Everything").performClick(); settle(1200)
        assertTrue(rule.onAllNodesWithText("Digital release").fetchSemanticsNodes().isNotEmpty() || rule.onAllNodesWithText("On disc").fetchSemanticsNodes().isNotEmpty())
    }

    /** Search finds the box set ahead of its films, and Silo's people search adds people. */
    @Test fun searchBoxSetAndPeople() {
        graph.pendingSearch = "meridian"
        show(Route.Main(Tab.Search)); settle(1500)
        rule.onNodeWithText("Box sets").assertExists()
        snap("62-search-box-set")
        rule.onAllNodesWithText("Meridian Box Set")[0].performClick(); settle(1200)
        rule.onAllNodesWithText("Meridian", substring = true)[0].assertExists()
        rule.onNodeWithText("Resume Meridian", substring = true).assertExists()
        snap("63-box-set")
    }

    @Test fun peopleFromSilo() {
        graph.pendingSearch = "okaf"
        show(Route.Main(Tab.Search)); settle(1500)
        rule.onAllNodesWithText("June Okafor")[0].assertExists()
    }

    /** A title page lists the collections that hold it, and adds it to one of the profile's own. */
    @Test fun alsoInCollections() {
        show(Route.Details("m1"))
        rule.onNodeWithText("Collections").performClick(); settle(1200)
        rule.onNodeWithText("In 2 collections").assertExists()
        snap("64-also-in")
        rule.onAllNodesWithText("Add to a collection")[0].performClick(); settle(1200)
        rule.onNodeWithText("Rainy days").assertExists()
        snap("65-add-to-collection")
        rule.onNodeWithText("Rainy days").performClick(); settle(700)
        rule.onNodeWithText("Added to Rainy days").assertExists()
    }

    /** A new profile is shown the picker once. OK ticks a title, three ticks make a taste, and Done says what was learned. */
    @Test fun tasteSeed() {
        graph.demoCatalog.demoCold = true
        graph.settings.tasteAsked = false
        show(Route.Main()); settle(1500)
        rule.onNodeWithText("What do you love?").assertExists()
        org.junit.Assert.assertTrue("it is offered once", graph.settings.tasteAsked)
        // The demo's two favourites arrive ticked.
        rule.onNodeWithText("Pick 1 more").assertExists()
        keys(listOf(Key.Enter), 800)
        rule.onNodeWithText("Done: 3 picked").assertExists()
        snap("66-taste-seed")
        rule.onNodeWithText("Done: 3 picked").performClick(); settle(2500)
        rule.onNodeWithText("ALEX'S TASTE").assertExists()
        rule.onNodeWithText("See your Home").assertExists()
        snap("175-taste-result")
        rule.onNodeWithText("See your Home").performClick(); settle(2000)
        rule.onNodeWithText("What do you love?").assertDoesNotExist()
        org.junit.Assert.assertFalse("the profile is no longer cold", graph.demoCatalog.demoCold)
    }

    /** Fewer than three ticks does not save: the button says how many are missing. Not now leaves, and is remembered. */
    @Test fun tasteSeedAsksForThree() {
        graph.demoCatalog.demoCold = true
        graph.settings.tasteAsked = true
        show(Route.Main()); settle(1200)
        rule.onNodeWithText("Tell us what you like").performClick(); settle(1500)
        rule.onNodeWithText("Pick 1 more").performClick(); settle(600)
        rule.onNodeWithText("What do you love?").assertExists()
        rule.onNodeWithText("Not now").performClick(); settle(1200)
        rule.onNodeWithText("What do you love?").assertDoesNotExist()
        rule.onNodeWithText("Tell us what you like").assertExists()
    }

    /** Settings shows the taste Silo has learned, and the way into the picker. */
    @Test fun tastePage() {
        show(Route.Taste); settle(2000)
        rule.onNodeWithText("ALEX'S TASTE").assertExists()
        rule.onNodeWithText("Change picks").assertExists()
        snap("176-taste-page")
        rule.onNodeWithText("Change picks").performClick(); settle(1500)
        rule.onNodeWithText("What do you love?").assertExists()
    }

    /** New-episode alerts can be stopped per series from the inbox. */
    @Test fun inboxMute() {
        graph.loadFeatures()
        show(Route.Main(Tab.Inbox)); settle(1500)
        rule.onAllNodesWithText("Stop alerts")[0].performClick(); settle(700)
        rule.onAllNodesWithText("Alerts off")[0].assertExists()
    }

    /** Tomatometer range: the panel offers Fresh, and 90% and up leaves the eight demo films that score it. */
    @Test fun browseTomatometer() {
        graph.settings.foreignApart = false // all eight, the French and Korean films too
        show(Route.Browse(BrowseFilter(type = "movie", sort = "rating_rt_critic")))
        rule.onNodeWithText("Any Tomatometer").performClick(); settle(1500)
        rule.onNodeWithText("Fresh: 60% and up").assertExists()
        rule.onNodeWithText("90% and up").performClick(); settle()
        rule.onNodeWithText("Tomatometer 90% and up").assertExists()
        rule.onNodeWithText("8 titles").assertExists()
        snap("49-browse-tomatometer")
    }

    /** The filter page with an IMDb range and a turned-round sort. */
    @Test fun browseScoreRange() {
        show(Route.Browse(BrowseFilter(type = "movie", minImdb = 7.0, maxImdb = 8.0, sort = "rating_imdb", flip = true)))
        rule.onNodeWithText("IMDb 7 to 8").assertExists()
        snap("43-browse-imdb-range")
    }

    /** Down from a series' last row opens its episodes. */
    /** Down from a series' buttons passes the tabs and season chips and lands on its episodes, on the page itself. */
    @Test fun detailsDownOpensEpisodes() {
        show(Route.Details("s0"))
        snap("44-details-series")
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown))
        snap("45-details-down-episodes")
        val label = focusedLabel()
        org.junit.Assert.assertTrue("Down landed on $label, not an episode", label.startsWith("Episode"))
        back()
        org.junit.Assert.assertTrue("Back from the episodes didn't return to Play: ${focusedLabel()}", focusedLabel().startsWith("Resume") || focusedLabel().startsWith("Play"))
    }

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
        // 0.46: a series page marks the whole series from its own button, after a question.
        rule.onNodeWithText("Mark watched").performClick(); settle(900)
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

    private fun panes(): List<String> = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("pane") { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.PaneTitle) != null }).fetchSemanticsNodes().map { it.config[androidx.compose.ui.semantics.SemanticsProperties.PaneTitle] }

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

    /** The first Back in the player hides its controls, the next one leaves. */
    private fun backOutOfPlayer() {
        org.junit.Assert.assertEquals(listOf("Player"), panes())
        var n = 0
        while ("Player" in panes() && n++ < 3) back()
        org.junit.Assert.assertFalse("Back leaves the player", "Player" in panes())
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

    // ---- Added in 0.14 ----

    private fun scroller() = rule.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction() and
        androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange))[0]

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
        rule.onNodeWithText("International").assertExists()
        snap("82-international")
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("International Films", substring = true))[0].performClick(); settle(2500)
        rule.onAllNodesWithText("International films", substring = true).fetchSemanticsNodes().let { org.junit.Assert.assertTrue("the grid opens", it.isNotEmpty()) }
    }

    /** The setting that mixes them back in. */
    @Test fun foreignSetting() {
        show(Route.SettingsPage("libraries")); settle(800)
        scroller().performScrollToNode(androidx.compose.ui.test.hasText("Foreign-language titles")); settle(400)
        rule.onNodeWithText("Foreign-language titles").performClick(); settle(800)
        snap("83-foreign-setting")
        rule.onNodeWithText("Mixed in everywhere").performClick(); settle(600)
        org.junit.Assert.assertFalse(graph.settings.foreignApart)
    }

    /** Settings measures the link to Silo and says what it is enough for. */
    @Test fun speedTest() {
        show(Route.SettingsPage("playback")); settle(800)
        scroller().performScrollToNode(androidx.compose.ui.test.hasText("Test connection speed")); settle(600)
        rule.onNodeWithText("Test connection speed").performClick(); settle(2500)
        rule.onNodeWithText("96 Mbps").assertExists()
        rule.onNodeWithText("Enough for 4K remuxes as they are.").assertExists()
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
        rule.onNodeWithText("Automatically").assertExists()
        rule.onNodeWithText("Lower quality when buffering").performClick(); settle(800)
        snap("72-buffering-setting")
        rule.onNodeWithText("Ask first").performClick(); settle(1500)
        assertEquals(kotlinx.serialization.json.JsonPrimitive("ask"), graph.demoCatalog.demoSettings[ServerFeatures.BUFFERING_MODE])
    }

    // ---- Added in 0.17 ----

    /** My List, Hidden: titles marked Not interested, with the way back. */
    @Test fun hiddenTitles() {
        kotlinx.coroutines.runBlocking { graph.demoCatalog.setNotInterested("m7", true) }
        graph.loadFeatures()
        show(Route.Main(Tab.MyList)); settle(1200)
        rule.onNodeWithText("Hidden").performClick(); settle(1500)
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
        rule.onNodeWithText("It's fixed now").assertExists()
        snap("76-report-reply")
        rule.onNodeWithText("It's fixed now").performClick(); settle(1500)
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
        lists[i].performScrollToNode(androidx.compose.ui.test.hasText("Popular Series")); settle(800)
        rule.onNodeWithText("Not on your server yet").assertExists()
        rule.onNodeWithText("Trending Movies").assertExists()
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
        rule.onNodeWithText("HOME & DISCOVERY").assertExists()
        // The first page shows beside the list straight away.
        rule.onNodeWithText("Preferred quality").assertExists()
        snap("84-settings-sections")
        scroller().performScrollToNode(androidx.compose.ui.test.hasText("Signed-in sessions")); settle(600)
        rule.onAllNodesWithText("Signed-in sessions")[0].performClick(); settle(2000)
        rule.onNodeWithText("Firefox on macOS").assertExists()
        assertTrue("focus never moved into the page", focused().single().left > 700f)
        snap("97-settings-sessions-pane")
        back(); settle(800)
        val onName = focused().single()
        assertTrue("Back didn't return to the page's name: $onName", onName.left < 700f && onName.left > 100f)
        rule.onNodeWithText("Firefox on macOS").assertExists()
    }

    /** Moving down the list shows each page; Left from a setting returns to its page's name. */
    @Test fun settingsPaneFollowsFocus() {
        show(Route.Main(Tab.Settings)); settle(1500)
        keys(listOf(Key.DirectionDown), after = 1500)
        rule.onNodeWithText("Audio language").assertExists()
        keys(listOf(Key.DirectionRight), after = 1500)
        assertTrue("Right didn't enter the page", focused().single().left > 700f)
        keys(listOf(Key.DirectionLeft), after = 1000)
        assertTrue("Left didn't return to the list", focused().single().left < 700f)
        rule.onNodeWithText("Audio language").assertExists()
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
        rule.onNodeWithText("Use the profile's settings here").performClick(); settle(1500)
        assertEquals(0, graph.demoCatalog.demoDevices.first { it.id == "web-1" }.changedCount)
    }

    /** Libraries: hiding one saves Silo's list of hidden libraries and drops it from browsing. */
    @Test fun settingsLibraries() {
        show(Route.SettingsPage("libraries")); settle(1500)
        snap("88-settings-libraries")
        rule.onNodeWithText("Series").performClick(); settle(800)
        rule.onNodeWithText("Hidden").performClick(); settle(1500)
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
