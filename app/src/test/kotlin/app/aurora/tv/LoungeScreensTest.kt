package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import app.aurora.silo.CatalogQuery
import app.aurora.silo.HistoryWatch
import app.aurora.silo.Item
import app.aurora.silo.Profile
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.theme.Aura
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.Today
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * The Lounge and its pages, driven with the remote against the demo library on
 * 9 December 2026: sagas, the advent calendar, Movie Night, the year in review and badges.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class LoungeScreensTest {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var graph: Graph

    @OptIn(coil3.annotation.DelicateCoilApi::class)
    @Before fun setUp() {
        coil3.SingletonImageLoader.reset()
        // An offer to undo from the test before would take this one's Menu key.
        app.aurora.tv.ui.components.Undo.flush()
        app.aurora.tv.ui.components.loaderDispatcher = kotlinx.coroutines.Dispatchers.Main
        Today.now = { LocalDate.of(2026, 12, 9) }
        graph = (ApplicationProvider.getApplicationContext<AuroraApp>()).graph
        graph.enterDemo(true)
        // These tests count Home's rows. "Your next film" loads late and has its own tests in HabitsScreenTest.
        graph.settings.nextFilmRow = false
        graph.settings.onThisDay = false
        graph.settings.providerRow = false
        // Tonight's programme has its own tests in AuroraLookTest: these count Home's rows.
        graph.settings.tonightStrip = false
        graph.store.profile = Profile("p1", "Alex", isPrimary = true)
    }

    @After fun tearDown() { Today.now = { LocalDate.now() } }

    private fun show(route: Route) { rule.setContent { AuroraRoot(graph, route) }; settle() }

    private fun settle(ms: Long = 4000) {
        repeat((ms / 100).toInt()) { i ->
            Thread.sleep(100); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            if (i % 5 == 4) rule.onRoot().captureToImage()
        }
    }

    private fun keys(k: List<Key>, after: Long = 2500) {
        k.forEach { key -> rule.onRoot().performKeyInput { pressKey(key) }; settle(300) }
        settle(after)
    }

    private fun focused() = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes()
    private fun focusedLabel(): String = focused().single().config.let { c ->
        c.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription)?.joinToString()
            ?: c.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString().orEmpty()
    }
    private fun snap(name: String) = rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()

    /** A year of plays from the demo library: every title once, spread over the months, a few late at night. */
    private fun richYear(): List<Item> = kotlinx.coroutines.runBlocking {
        val all = graph.demoCatalog.query(CatalogQuery(type = "movie", limit = 40, sort = "title", desc = false)).items +
            graph.demoCatalog.query(CatalogQuery(type = "series", limit = 10, sort = "title", desc = false)).items
        all.mapIndexed { i, it ->
            val month = 1 + (i * 5) % 12
            val day = if (i % 4 == 0) 14 else 1 + (i * 7) % 27
            val hour = if (i % 6 == 0) 23 else 12
            it.copy(watch = HistoryWatch(it.id, "2026-%02d-%02dT%02d:30:00Z".format(month.coerceAtMost(if (i % 5 == 0) 3 else 12), day, hour), it.durationSeconds ?: 0.0, true))
        }.sortedByDescending { it.watch!!.watchedAt }
    }

    // ---- The hub

    @Test fun loungeShowsWhereYouStand() {
        show(Route.Main(Tab.Lounge)); settle(2000)
        assertTrue(has("THE LOUNGE"))
        // The rest of the doors stand further along the row: CinemaNightTest walks past every one.
        listOf("CHANNELS", "SAGAS", "ADVENT CALENDAR", "DIRECTORS", "MOVIE NIGHT", "QUIZ NIGHT").forEach { assertTrue("no $it tile", has(it)) }
        assertTrue("the saga tile says where the road stands", has("Tideline, 1 of 3"))
        assertTrue("the advent tile names today's door", has("Door 9 is ready"))
        assertTrue("focus starts on the leading door: ${focusedLabel()}", focusedLabel().startsWith("Channels"))
        snap("102-lounge")
        keys(listOf(Key.DirectionRight, Key.Enter))
        assertTrue("OK on the Sagas tile opens the sagas", has("roads on your server"))
    }

    @Test fun theCalendarTileHangsInDecemberOnly() {
        Today.now = { LocalDate.of(2026, 7, 1) }
        show(Route.Main(Tab.Lounge)); settle(1500)
        assertFalse(has("ADVENT CALENDAR"))
        assertTrue(has("MOVIE NIGHT"))
    }

    @Test fun theRailFitsAndTheLoungeHasLeftIt() {
        show(Route.Main()); settle(1500)
        keys(List(6) { Key.DirectionLeft }, after = 1500)
        assertTrue("the rail did not open", focused().single().boundsInRoot.left < 100f)
        // The Lounge moved behind the profile row: the rail holds places, not games.
        assertTrue("My List is missing from the rail", has("My List"))
        assertTrue("the Lounge still sits on the rail", rule.onAllNodesWithText("Lounge").fetchSemanticsNodes().isEmpty())
        // Settings is the last item: it must sit inside the TV's safe area.
        val settings = rule.onNodeWithText("Settings").fetchSemanticsNode().boundsInRoot
        assertTrue("Settings runs off the screen: $settings", settings.bottom <= 1080f - 40f)
        snap("103-rail")
    }

    // ---- Sagas

    @Test fun sagasListsTheRoadsInProgressFirst() {
        show(Route.Sagas); settle(1500)
        listOf("TIDELINE", "MERIDIAN", "THE LUND MYSTERIES").forEach { assertTrue("no $it card", has(it)) }
        assertTrue("in progress comes first: ${focusedLabel()}", focusedLabel().startsWith("Tideline"))
        assertTrue(has("9 days to Meridian: Solstice"))
        snap("104-sagas")
    }

    @Test fun aSagaIsARoad() {
        show(Route.Saga("meridian")); settle(2000)
        assertTrue(has("MERIDIAN"))
        assertTrue(has("0 of 3 watched · 1 missing"))
        assertTrue("the countdown to the finale", has("DAYS TO") && has("MERIDIAN: SOLSTICE"))
        assertTrue("Play starts where the road starts: ${focusedLabel()}", focusedLabel().startsWith("Resume Meridian"))
        snap("105-saga-road")
        // Down lands on the next stop, not on whatever sits under the button.
        keys(listOf(Key.DirectionDown))
        assertTrue("focus did not land on the next stop: ${focusedLabel()}", focusedLabel().startsWith("Meridian, 2016"))
        // Right walks the road to the title the server lacks, then to the film still to come.
        keys(listOf(Key.DirectionRight, Key.DirectionRight))
        assertTrue("the missing stop: ${focusedLabel()}", focusedLabel().contains("First Light") && focusedLabel().contains("Not on your server"))
        snap("106-saga-road-missing")
        keys(listOf(Key.DirectionRight, Key.DirectionRight))
        assertTrue("the finale: ${focusedLabel()}", focusedLabel().startsWith("Meridian: Solstice"))
    }

    @Test fun storyOrderReroutesTheRoad() {
        show(Route.Saga("meridian")); settle(1500)
        keys(listOf(Key.DirectionRight, Key.DirectionRight, Key.Enter))
        assertEquals("meridian", graph.settings.sagaStory)
        assertTrue(has("STORY ORDER"))
        keys(listOf(Key.DirectionDown, Key.DirectionLeft))
        assertTrue("the prequel comes first in story order: ${focusedLabel()}", focusedLabel().contains("First Light"))
        snap("107-saga-story-order")
        // OK on a title the server lacks goes to Search with its name typed.
        keys(listOf(Key.Enter), after = 3000)
        assertTrue("Search did not open with the title", has("Meridian: First Light"))
        assertFalse(has("DAYS TO"))
    }

    // ---- Advent

    @Test fun adventOpensTodaysDoor() {
        show(Route.Advent); settle(1500)
        assertTrue(has("ADVENT 2026"))
        assertEquals("Door 9, ready to open", focusedLabel())
        assertTrue(has("Press OK to open"))
        snap("108-advent")
        keys(listOf(Key.Enter))
        assertEquals("2026:9", graph.settings.adventOpened)
        assertTrue("the open door names its film: ${focusedLabel()}", focusedLabel().startsWith("Door 9, ") && !focusedLabel().contains("ready"))
        assertTrue(has("1 of 24 doors opened"))
        // Tomorrow's door stays shut.
        keys(listOf(Key.DirectionRight, Key.Enter), after = 800)
        assertEquals("Door 10, locked", focusedLabel())
        assertEquals("Door 10 opens on 10 December.", app.aurora.tv.ui.components.Toast.message)
        assertEquals("2026:9", graph.settings.adventOpened)
        // Open a few more for the picture, then OK on an open door goes to its film.
        keys(listOf(Key.DirectionLeft, Key.DirectionUp, Key.Enter, Key.DirectionRight, Key.Enter, Key.DirectionRight, Key.Enter), after = 4000)
        snap("109-advent-opened")
        assertEquals("2026:1,2,3,9", graph.settings.adventOpened)
        keys(listOf(Key.Enter), after = 3000)
        assertFalse("OK on an open door did not open its film", has("ADVENT 2026"))
    }

    // ---- Movie Night

    @Test fun movieNightPlaysDownToAWinner() {
        show(Route.MovieNight); settle(2000)
        assertTrue(has("MOVIE NIGHT"))
        assertTrue(has("ROUND ONE, MATCH 1 OF 4"))
        assertTrue("focus starts on the first film: ${focusedLabel()}", focusedLabel().endsWith("Pick as the winner"))
        val first = focusedLabel()
        snap("110-movie-night")
        keys(listOf(Key.Enter), after = 1500)
        assertTrue(has("ROUND ONE, MATCH 2 OF 4"))
        assertNotEquals("the next match shows two new films", first, focusedLabel())
        keys(listOf(Key.DirectionRight, Key.Enter, Key.Enter, Key.Enter), after = 1500)
        assertTrue(has("SEMI-FINAL 1 OF 2"))
        keys(listOf(Key.Enter, Key.Enter), after = 1500)
        assertTrue(has("THE FINAL"))
        snap("111-movie-night-final")
        keys(listOf(Key.Enter), after = 3000)
        assertTrue(has("TONIGHT’S WINNER"))
        assertEquals("Play", focusedLabel())
        assertEquals(1, graph.settings.movieNights)
        assertTrue(has("It saw off"))
        snap("112-movie-night-winner")
        // More info and back: the winner still stands, and counts once.
        keys(listOf(Key.DirectionRight, Key.Enter), after = 3000)
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle(3000)
        assertTrue(has("TONIGHT’S WINNER"))
        assertEquals(1, graph.settings.movieNights)
    }

    // ---- The year

    @Test fun theYearIsToldInCards() {
        graph.lounge.historySource = ::richYearSuspend
        show(Route.YearReview); settle(2000)
        assertTrue(has("ALEX’S YEAR SO FAR"))
        assertTrue(has("28 titles"))
        snap("113-year")
        keys(listOf(Key.DirectionRight)); assertTrue(has("THE NUMBERS")); snap("114-year-numbers")
        keys(listOf(Key.DirectionRight)); assertTrue(has("YOUR GENRE OF THE YEAR")); snap("115-year-genres")
        keys(listOf(Key.DirectionRight)); assertTrue(has("YOUR BUSIEST MONTH")); snap("116-year-months")
        keys(listOf(Key.DirectionRight)); assertTrue(has("YOUR FAVOURITE ERA")); snap("117-year-era")
        keys(listOf(Key.DirectionRight)); assertTrue(has("THREE TO REMEMBER")); snap("118-year-three")
        keys(listOf(Key.DirectionRight)); assertTrue(has("YOUR HABITS")); snap("119-year-habits")
        keys(listOf(Key.DirectionRight)); assertTrue(has("2026 SO FAR")); snap("120-year-wall")
        // Right on the last card stays; Left goes back; OK on the last card opens the badges.
        keys(listOf(Key.DirectionRight)); assertTrue(has("2026 SO FAR"))
        keys(listOf(Key.DirectionLeft)); assertTrue(has("YOUR HABITS"))
        keys(listOf(Key.DirectionRight, Key.Enter), after = 3000)
        assertTrue(has("BADGES"))
    }

    @Test fun aQuietYearSaysSo() {
        graph.lounge.historySource = { emptyList() }
        show(Route.YearReview); settle(1500)
        assertTrue(has("Nothing watched yet this year"))
    }

    @Test fun theDemoYearBuildsFromSilosHistory() {
        show(Route.YearReview); settle(2000)
        assertTrue("the demo's own history fills the first card", has("ALEX’S YEAR SO FAR") && has("titles"))
    }

    // ---- Badges

    @Test fun badgesShowWhatWasEarned() {
        graph.lounge.historySource = ::richYearSuspend
        graph.settings.movieNights = 5
        graph.settings.adventOpened = "2026:1,2,3,4,5,6"
        show(Route.Badges); settle(2000)
        assertTrue(has("BADGES"))
        assertTrue("the first badge is in focus: ${focusedLabel()}", focusedLabel().startsWith("Opening Night, earned"))
        assertTrue(has("Opening Night: Watch your first title. Earned."))
        assertTrue("28 titles earn Regular", has("Regular"))
        assertTrue("advent doors count: 6 of 12", has("6 of 12"))
        snap("121-badges")
        keys(listOf(Key.DirectionRight, Key.DirectionRight))
        assertTrue("the line follows focus: ${focusedLabel()}", has("Century Club: Watch 100 titles. 28 of 100."))
    }

    // ---- Colour from artwork

    @Test fun thePosterInFocusLendsItsColour() {
        show(Route.Sagas); settle(2500)
        assertNotEquals("the focused card's poster gave no colour", G.accent, Aura.color)
        assertEquals(Aura.color, Aura.accent)
        graph.settings.artColour = false; Aura.on = false
        assertEquals("off, the accent is the app's own", G.accent, Aura.accent)
        Aura.on = true
    }

    private suspend fun richYearSuspend(): List<Item> = year
    private val year by lazy { richYear() }
}
