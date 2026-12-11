package app.aurora.tv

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

/** 0.33: the Kids section, with Films and Series halves and a tile for each maker. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class KidsSectionTest {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var graph: Graph

    @OptIn(coil3.annotation.DelicateCoilApi::class)
    @Before fun setUp() {
        coil3.SingletonImageLoader.reset()
        app.aurora.tv.ui.components.loaderDispatcher = kotlinx.coroutines.Dispatchers.Main
        graph = (ApplicationProvider.getApplicationContext<AuroraApp>()).graph
        graph.enterDemo(true)
        graph.settings.nextFilmRow = false
        graph.store.profile = Profile("p1", "Alex", isPrimary = true)
        graph.settings.kidsMode = "off"; graph.settings.kidsLevel = "kids"; graph.grownUp = false
        graph.kidsBook.standIn = null; graph.kidsChanged(); PagedCache.clear(); RowsMemo.clear()
    }

    @After fun tearDown() {
        graph.settings.kidsMode = "off"; graph.grownUp = false; graph.kidsBook.standIn = null; graph.kidsChanged(); RowsMemo.clear()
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

    @Test fun kidsOpensOnFilmsWithRowsAndMakers() {
        show(Route.Main(Tab.Kids))
        snap("196-kids-films")
        assertTrue("the page is named and split in two: ${texts()}", has("Kids") && has("Films") && has("Series"))
        assertTrue("fresh rows lead", has("Just Added"))
        assertTrue("the whole shelf is one press away", has("All Kids Films"))
        assertTrue("makers have a strip of their own", has("Studios and Channels"))
        assertTrue("the demo's cartoon studio has a tile: ${texts()}", has("Paper Kite Animation"))
        assertTrue("a family film is on the page", said("Moonwhale") || said("Pip and the Paper Boat") || said("Lighthouse Cats"))
        assertFalse("a thriller is not", said("Meridian"))
    }

    @Test fun seriesIsTheOtherHalf() {
        show(Route.Main(Tab.Kids))
        press("Series")
        snap("197-kids-series")
        assertTrue("series rows: ${texts()}", has("New Series on Your Server") || has("Just Aired on TV") || has("Cartoon Favourites"))
        assertTrue("the chip for the whole shelf follows", has("All Kids Series"))
        assertTrue("a family series is on the page", said("Tiny Harbour") || said("Detective Dumpling") || said("The Burrow Club"))
        press("Films")
        assertTrue("and back again", has("All Kids Films"))
    }

    @Test fun aWellStockedServerShowsTheBigNames() {
        val films = runBlocking { graph.catalog.query(CatalogQuery(type = "movie", limit = 500, kidsShelf = true)).items }.filter { KidsShelf.holds(it) }
        val tiles = KidsShelf.tiles(
            listOf("Walt Disney Pictures", "Walt Disney Animation Studios", "Pixar", "DreamWorks Animation", "Illumination", "Nickelodeon Movies", "Warner Bros. Animation",
                "Studio Ghibli", "Sony Pictures Animation", "Aardman", "Blue Sky Studios", "Laika", "Cartoon Saloon", "The LEGO Group"),
            emptyList(),
        )
        val genres = runBlocking { graph.demoCatalog.kidsFacets("movie") }
        graph.kidsBook.standIn = mapOf("movie" to KidsMakers(
            KidsPreset(KidsShelf.genres(genres.genres)), genres.genres, genres.contentRatings, tiles,
            mapOf("Disney" to films.take(6), "Pixar" to films.drop(6).take(5), "DreamWorks" to films.drop(3).take(4)),
        ))
        show(Route.Main(Tab.Kids))
        snap("198-kids-big-names")
        assertEquals(listOf("Disney", "Pixar", "DreamWorks", "Illumination", "Nickelodeon"), tiles.take(5).map { it.name })
        assertTrue("the strip is named: ${texts()}", has("Studios and Channels"))
        assertTrue("Disney and Pixar lead the strip", has("Disney") && has("Pixar"))
        assertTrue("a tile says what it opens", said("Disney, Films"))
    }

    @Test fun aMakersTileOpensEverythingItMade() {
        show(Route.Main(Tab.Kids))
        pressSaid("Paper Kite Animation, Films")
        snap("199-kids-maker-grid")
        assertTrue("the grid is named for the maker: ${texts()}", has("Paper Kite Animation Films"))
        assertTrue("and holds its films", said("Moonwhale") || said("Pip and the Paper Boat") || said("The Biscuit Bandits"))
    }

    private fun keys(k: List<Key>) { k.forEach { key -> rule.onRoot().performKeyInput { pressKey(key) }; settle(400) }; settle(1500) }
    private fun focusedLabel(): String = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().firstOrNull()?.config?.let { c ->
        c.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: c.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }
    }.orEmpty()

    @Test fun theRemoteReachesTheStripAndBackReturnsToTheTile() {
        show(Route.Main(Tab.Kids))
        keys(listOf(Key.DirectionDown))
        assertTrue("Down from Play lands on the first maker: ${focusedLabel()}", focusedLabel().contains("Paper Kite Animation"))
        keys(listOf(Key.DirectionRight))
        assertTrue("Right steps along the strip: ${focusedLabel()}", focusedLabel().contains("Harbour Pictures"))
        keys(listOf(Key.DirectionCenter))
        assertTrue("OK opens the maker: ${texts()}", has("Harbour Pictures Films"))
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle(3000)
        assertTrue("Back lands on the tile that was opened: ${focusedLabel()}", focusedLabel().contains("Harbour Pictures"))
        keys(listOf(Key.DirectionDown))
        assertFalse("Down goes on to the first row: ${focusedLabel()}", focusedLabel().contains("Harbour Pictures"))
        keys(listOf(Key.DirectionUp, Key.DirectionUp, Key.DirectionUp))
        assertTrue("Up from Play reaches the chips: ${focusedLabel()}", focusedLabel().contains("Films") || focusedLabel().contains("Series"))
    }

    @Test fun allKidsFilmsIsOneGrid() {
        show(Route.Main(Tab.Kids))
        press("All Kids Films")
        snap("200-kids-all-films")
        assertTrue("the grid is named: ${texts()}", has("All Kids Films"))
        assertFalse("grown-up films stay out", said("Meridian") || said("Saltwater"))
    }

    @Test fun aRowsSeeAllOpensTheGridItIsTheStartOf() {
        show(Route.Main(Tab.Kids))
        val f = KidsRows.filter("kids-movie-added")
        assertNotNull("a row the page built has a grid behind it", f)
        val q = f!!.toQuery(false)
        assertTrue("the grid is a Kids question", q.kidsShelf && q.type == "movie" && q.sort == "added_at")
        assertTrue("for animated, family or children's titles", q.anyOf.any { g -> g.any { it.field == "genre" && it.value.toString().contains("Animation") } })
        assertTrue("never horror", q.rules.any { it.field == "genre" && it.op == "is_not" && it.value.toString().contains("Horror") })
        val route = app.aurora.tv.ui.screens.seeAllRoute(app.aurora.silo.HomeSection("kids-movie-added", "Just Added"), graph.settings)
        assertTrue("See all opens that grid: $route", route is Route.Browse)
    }

    @Test fun thePageIsBuiltFromKidsQuestionsOnly() {
        val films = runBlocking { app.aurora.tv.ui.screens.kidsPage(graph, "movie", true) }
        assertEquals("fresh rows lead: ${films.rows.map { it.title }}", listOf("Just Added", "Newest Releases"), films.rows.take(2).map { it.title })
        assertTrue("every title on the page belongs", films.rows.flatMap { it.items }.all { KidsShelf.holds(it) && it.type == "movie" })
        assertTrue("no row is a stub", films.rows.all { it.items.size >= 3 })
        assertTrue("the demo's cartoon studio has a row of its own: ${films.rows.map { it.title }}", films.rows.any { it.title == "Paper Kite Animation" })
        assertTrue("live action has its row, with no cartoon in it", films.rows.first { it.title == "Live-Action Family Films" }.items.none { "Animation" in it.genres })
        assertTrue("rows carry no duplicates of themselves", films.rows.map { it.id }.distinct().size == films.rows.size)
        assertEquals(listOf("Paper Kite Animation", "Harbour Pictures"), films.makers.tiles.map { it.name })

        val series = runBlocking { app.aurora.tv.ui.screens.kidsPage(graph, "series", true) }
        assertTrue("series rows: ${series.rows.map { it.title }}", series.rows.isNotEmpty() && series.rows.flatMap { it.items }.all { KidsShelf.holds(it) && it.isSeries })
    }

    @Test fun rowsAreAskedByTheServersOwnNames() {
        val makers = KidsMakers(KidsPreset(), genres = listOf("Animation", "Comedy", "Action & Adventure", "Sci-Fi & Fantasy", "Kids"), ratings = listOf("TV-Y", "TV-G", "TV-PG", "TV-14", "TV-MA"))
        val rows = kidsShelfRows("series", makers)
        assertEquals(listOf("Just Aired on TV", "New Episodes on Your Server", "New Series on Your Server", "Cartoon Favourites", "Live-Action Family Series", "For Little Ones",
            "Adventures", "Funny Series", "Magic and Make-Believe", "Classics from Before 2000"), rows.map { it.title })
        assertEquals("Action & Adventure", rows.first { it.title == "Adventures" }.filter.genre)
        val little = KidsShelf.parse(rows.first { it.title == "For Little Ones" }.filter.preset)!!
        assertEquals("only universal certificates", listOf("TV-Y", "TV-G"), little.ratings)
        assertTrue(KidsShelf.parse(rows.first { it.title.startsWith("Live-Action") }.filter.preset)!!.liveAction)
        assertTrue("a server with no certificates gets no Little Ones row", kidsShelfRows("movie", KidsMakers()).none { it.title == "For Little Ones" })
        assertTrue("films get a music row where the server has the genre", kidsShelfRows("movie", KidsMakers(genres = listOf("Music"))).any { it.title == "Sing Along" })
    }

    @Test fun kidsModeKeepsTheSection() {
        graph.settings.kidsMode = "on"; graph.kidsChanged()
        show(Route.Main(Tab.Kids))
        snap("201-kids-section-in-kids-mode")
        assertTrue("the section shows in Kids mode: ${texts()}", has("Just Added") && has("All Kids Films"))
    }

    @Test fun theRailStillFitsTheScreen() {
        show(Route.Main(Tab.Home))
        val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
        val settings = rule.onAllNodesWithText("Settings").fetchSemanticsNodes().first().boundsInRoot
        assertTrue("Settings sits inside the screen: $settings in $root", settings.bottom <= root.bottom && settings.top > 0f)
        val kids = rule.onAllNodesWithText("Kids").fetchSemanticsNodes().first().boundsInRoot
        val series = rule.onAllNodesWithText("Series").fetchSemanticsNodes().first().boundsInRoot
        assertTrue("Kids sits under Series in the rail", kids.top >= series.bottom - 1f && kids.left == series.left)
    }
}
