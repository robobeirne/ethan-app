package app.aurora.tv

import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.input.key.Key
import androidx.test.core.app.ApplicationProvider
import app.aurora.silo.CatalogQuery
import app.aurora.silo.Profile
import app.aurora.silo.discover.KidsPreset
import app.aurora.silo.discover.KidsShelf
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.screens.KidsRows
import app.aurora.tv.ui.screens.PagedCache
import app.aurora.tv.ui.screens.RowsMemo
import app.aurora.tv.ui.screens.kidsShelfRows
import app.aurora.tv.ui.screens.toQuery
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 0.34: Genres and Decades as strips of tiles at the top of Films and Series. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class LibraryStripsTest {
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
        graph.settings.nextFilmRow = false
        graph.settings.onThisDay = false
        graph.settings.providerRow = false
        // Tonight's programme has its own tests in AuroraLookTest: these count Home's rows.
        graph.settings.tonightStrip = false
        graph.store.profile = Profile("p1", "Alex", isPrimary = true)
        graph.settings.kidsMode = "off"; graph.settings.kidsLevel = "kids"; graph.grownUp = false
        graph.kidsBook.standIn = null; graph.kidsChanged(); PagedCache.clear(); RowsMemo.clear()
    }

    @After fun tearDown() {
        graph.settings.kidsMode = "off"; graph.grownUp = false; graph.kidsBook.standIn = null; graph.kidsChanged(); RowsMemo.clear()
        RowsMemo.clock = System::currentTimeMillis
    }

    private fun show(route: Route, ms: Long = 5000) { rule.setContent { AuroraRoot(graph, route) }; settle(ms) }

    private fun settle(ms: Long = 4000) {
        repeat((ms / 100).toInt()) { i ->
            Thread.sleep(100); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            if (i % 5 == 4) rule.onRoot().captureToImage()
        }
    }

    private fun snap(name: String) = rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
    private fun said(text: String) = rule.onAllNodes(androidx.compose.ui.test.hasContentDescription(text, substring = true, ignoreCase = true)).fetchSemanticsNodes().isNotEmpty()
    private fun texts(): List<String> = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("any text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true)
        .fetchSemanticsNodes().flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }
    /** Presses the first thing that says exactly [text]: the page's chips come before the rail's own "Series". */
    private fun press(text: String) { rule.onAllNodesWithText(text)[0].performSemanticsAction(SemanticsActions.OnClick); settle(3000) }
    private fun pressSaid(text: String) {
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription(text, substring = true, ignoreCase = true))[0].performSemanticsAction(SemanticsActions.OnClick); settle(3000)
    }

    private fun keys(k: List<Key>) { k.forEach { key -> rule.onRoot().performKeyInput { pressKey(key) }; settle(400) }; settle(1500) }
    private fun focusedLabel(): String = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().firstOrNull()?.config?.let { c ->
        c.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: c.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }
    }.orEmpty()

    private fun focusedLabels(): List<String> = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().map { n ->
        n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }.orEmpty()
    }


    @Test fun filmsOpenWithGenresAndDecades() {
        val doors = runBlocking { app.aurora.tv.ui.screens.libraryDoors(graph, "movie", true) }
        assertTrue("the demo's films have genres: ${doors.genres.map { it.name }}", doors.genres.size >= 4)
        doors.genres.forEach { d ->
            val items = runBlocking { graph.catalog.query(d.filter!!.toQuery(true).copy(limit = 50)).items }
            assertTrue("${d.name} holds at least three films: ${items.size}", items.size >= 3 && items.all { it.type == "movie" && d.name in it.genres })
            assertNotNull("${d.name} wears a picture", d.art)
        }
        val pictures = (doors.genres + doors.decades).mapNotNull { it.art }
        assertEquals("no two tiles wear one picture", pictures.size, pictures.distinct().size)
        show(Route.Main(Tab.Films))
        keys(listOf(Key.DirectionDown))
        snap("211-films-genres")
        val first = doors.genres.first().name
        assertTrue("Down from Play lands on the first genre: ${focusedLabels()} ${texts()}", has("Genres") && focusedLabels().any { it == "$first, Films" })
        val left = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().first().boundsInRoot.left
        assertTrue("a strip longer than the screen keeps its first tile clear of the rail: $left", left >= 150f)
        keys(listOf(Key.DirectionRight, Key.DirectionCenter))
        val second = doors.genres[1].name
        assertTrue("OK opens the genre's grid: ${texts()}", has("$second Films"))
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle(3000)
        assertTrue("Back lands on the tile that was opened: ${focusedLabels()}", focusedLabels().any { it == "$second, Films" })
        // 0.47: the rows of films follow the genres; the decades come after the rows.
        keys(listOf(Key.DirectionDown))
        assertTrue("the rows of films follow: ${focusedLabels()}", focusedLabels().none { it.endsWith(", Films") })
        if (doors.decades.isNotEmpty()) {
            rule.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction() and
                androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange))[0]
                .performScrollToNode(androidx.compose.ui.test.hasText("Decades")); settle(1500)
            snap("212-films-decades")
            assertTrue("the decades sit under the rows: ${texts()}", has("Decades") && has(doors.decades.first().name))
        }
    }

    @Test fun seriesGetTheirOwnStrips() {
        val doors = runBlocking { app.aurora.tv.ui.screens.libraryDoors(graph, "series", true) }
        assertTrue("the demo's series have genres: ${doors.genres.map { it.name }}", doors.genres.size >= 2)
        show(Route.Main(Tab.Series))
        keys(listOf(Key.DirectionDown))
        snap("213-series-genres")
        assertTrue("Down from Play lands on a genre of series: ${focusedLabels()}", has("Genres") && focusedLabels().any { it == "${doors.genres.first().name}, Series" })
        keys(listOf(Key.DirectionCenter))
        assertTrue("OK opens a grid of series: ${texts()}", has("${doors.genres.first().name} Series"))
    }

    @Test fun backFromATitleInTheFirstRowLandsOnItsPoster() {
        show(Route.Main(Tab.Series))
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionRight))
        val before = focusedLabels()
        assertTrue("two Downs and a Right reach the second card of the first row: $before", before.none { it.endsWith(", Series") || it == "Series" } && before.isNotEmpty())
        keys(listOf(Key.DirectionCenter))
        assertTrue("OK opens the title: ${texts()}", has("Episodes"))
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle(3000)
        assertEquals("Back lands on the poster that was opened: ${texts().take(30)}", before, focusedLabels())
    }

    /**
     * A page keeps for five minutes from when it was last on screen, not from when it was built.
     * Six minutes on Series, then a title, then Back: the page is there at once with its poster
     * in focus. Before, the page was thrown away as the title opened, Back showed a page being
     * built again, and focus sat in the side rail until the rows came.
     */
    @Test fun backAfterALongSitOnThePageStillLandsOnThePoster() {
        show(Route.Main(Tab.Series))
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionRight))
        val before = focusedLabels()
        val start = System.currentTimeMillis()
        RowsMemo.clock = { System.currentTimeMillis() + 6 * 60_000L }
        keys(listOf(Key.DirectionCenter))
        assertTrue("OK opens the title: ${texts()}", has("Episodes"))
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle(600)
        assertEquals("Back lands on the poster at once: ${texts().take(30)}", before, focusedLabels())
        assertTrue(System.currentTimeMillis() - start < 60_000L)
    }

    /**
     * A change of taste reads the library again 4, 19 and 64 seconds later, to catch the server's
     * new rows. One of those falling while a title is open used to throw the page away: Back
     * showed a page being built, with focus in the side rail. The page now opens on its last
     * copy and the fresh one replaces it behind the poster in focus.
     */
    @Test fun aRefreshWhileATitleIsOpenStillLandsOnThePoster() {
        show(Route.Main(Tab.Series))
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionRight))
        val before = focusedLabels()
        keys(listOf(Key.DirectionCenter))
        assertTrue("OK opens the title: ${texts()}", has("Episodes"))
        RowsMemo.expire()
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle(600)
        assertEquals("Back lands on the poster at once: ${texts().take(30)}", before, focusedLabels())
        settle(6000)
        assertEquals("and the fresh page leaves focus where it was", before, focusedLabels())
    }

    @Test fun aPageKeepsFiveMinutesFromWhenItWasLastSeen() {
        var now = 1_000_000L
        RowsMemo.clock = { now }
        RowsMemo.put("page", "rows")
        now += 4 * 60_000L
        assertEquals("rows", RowsMemo.get<String>("page"))
        RowsMemo.seen("page")
        now += 4 * 60_000L
        assertEquals("seen four minutes ago", "rows", RowsMemo.get<String>("page"))
        now += 2 * 60_000L
        assertEquals("six minutes unseen", null, RowsMemo.get<String>("page"))
        RowsMemo.seen("nothing here")
        assertEquals(null, RowsMemo.get<String>("nothing here"))
        assertEquals("the last copy outlives its five minutes", "rows", RowsMemo.last<String>("page"))
        RowsMemo.put("page", "new rows"); RowsMemo.expire()
        assertEquals("out of date is not fresh", null, RowsMemo.get<String>("page"))
        assertEquals("new rows", RowsMemo.last<String>("page"))
        RowsMemo.seen("page")
        assertEquals("a look does not make an out-of-date page fresh", null, RowsMemo.get<String>("page"))
        RowsMemo.clear()
        assertEquals("another profile starts with nothing", null, RowsMemo.last<String>("page"))
    }

    @Test fun tilesAreAskedByTheServersOwnNames() {
        val genres = app.aurora.tv.ui.screens.libraryGenreDoors("movie", listOf("Zebra", "TV Movie", "Horror", "comedy", "Comedy", "", "Action", "News"))
        assertEquals("the familiar lead, a server's own follow, and what nobody browses stays out", listOf("Action", "comedy", "Horror", "Zebra"), genres.map { it.name })
        assertEquals("comedy", genres[1].filter!!.genre)
        assertEquals("comedy Films", genres[1].filter!!.title)
        val decades = app.aurora.tv.ui.screens.libraryDecadeDoors("series")
        assertEquals("2020s" to "1930s", decades.first().name to decades.last().name)
        assertEquals("Series of the 1990s", decades.first { it.filter!!.decade == 1990 }.filter!!.title)
    }

    @Test fun kidsModeKeepsTheStripsInsideTheBand() {
        graph.settings.kidsMode = "on"; graph.settings.kidsLevel = "little"; graph.kidsChanged()
        val doors = runBlocking { app.aurora.tv.ui.screens.libraryDoors(graph, "movie", true) }
        assertTrue("no tile for what the band holds none of: ${doors.genres.map { it.name }}", doors.genres.none { it.name in setOf("Horror", "Thriller", "Crime") })
        (doors.genres + doors.decades).forEach { d ->
            val items = runBlocking { graph.catalog.query(d.filter!!.toQuery(true).copy(limit = 50)).items }
            assertTrue("${d.name} holds only what the band lets through", items.all { app.aurora.silo.discover.Kids.judge(it, app.aurora.silo.discover.KidsLevel.Little) != false })
        }
    }
}
