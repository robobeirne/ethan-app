package app.aurora.tv

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onFirst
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
        assertTrue("the whole shelf is one press away", has("All kids films"))
        assertTrue("makers have a strip of their own", has("Studios and Channels"))
        assertTrue("the demo's cartoon studio has a tile: ${texts()}", has("Paper Kite Animation"))
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown))
        assertTrue("fresh rows follow the strips: ${texts()}", has("Just Added"))
        assertTrue("a family film is on the page", said("Moonwhale") || said("Pip and the Paper Boat") || said("Lighthouse Cats") || said("Bramble Hollow"))
        assertFalse("a thriller is not", said("Meridian"))
    }

    @Test fun seriesIsTheOtherHalf() {
        show(Route.Main(Tab.Kids))
        press("Series")
        snap("197-kids-series")
        assertTrue("the chip for the whole shelf follows: ${texts()}", has("All kids series"))
        assertTrue("series rows: ${texts()}", has("New Series on Your Server") || has("Just Aired on TV") || has("Cartoon Favourites") || has("New Episodes on Your Server"))
        assertTrue("a family series is on the page", said("Tiny Harbour") || said("Detective Dumpling") || said("The Burrow Club"))
        press("Films")
        assertTrue("and back again", has("All kids films"))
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

    private fun focusedLabels(): List<String> = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().map { n ->
        n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }.orEmpty()
    }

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
        // 0.39 put Animated and Live action in the same row of chips.
        assertTrue("Up from Play reaches the chips: ${focusedLabel()}", listOf("Films", "Series", "Animated", "Live action").any { focusedLabel().contains(it) })
    }

    @Test fun genresHaveAStripOfTheirOwn() {
        val page = runBlocking { app.aurora.tv.ui.screens.kidsPage(graph, "movie", true) }
        assertTrue("the demo's family shelf has genres: ${page.genres.map { it.name }}", page.genres.size >= 2)
        assertTrue("children's favourites lead: ${page.genres.map { it.name }}", page.genres.first().name == "Animation")
        assertTrue("no tile for what every title is, nor for horror", page.genres.none { it.name in setOf("Family", "Kids", "Horror") })
        page.genres.forEach { d ->
            val q = d.filter!!.toQuery(true)
            assertTrue("${d.name} is a Kids question", q.kidsShelf)
            val items = runBlocking { graph.catalog.query(q.copy(limit = 50)).items }
            assertTrue("${d.name} holds at least three titles: ${items.size}", items.size >= 3)
            assertTrue("${d.name} holds only what belongs", items.all { KidsShelf.holds(it) && it.type == "movie" && d.name in it.genres })
            assertNotNull("${d.name} wears a picture", d.art)
        }
        assertEquals("no two tiles wear one picture", page.genres.size, page.genres.map { it.art }.distinct().size)
        assertTrue("a shelf all of one decade gets no Decades strip: ${page.decades.map { it.name }}", page.decades.isEmpty())
    }

    @Test fun decadesHaveAStripWhereTheShelfSpansThem() {
        val built = runBlocking { app.aurora.tv.ui.screens.kidsPage(graph, "movie", true) }
        val art = built.rows.flatMap { it.items }.mapNotNull { it.backdropUrl }.distinct()
        val decades = app.aurora.tv.ui.screens.kidsDecadeDoors("movie", built.makers).take(4).mapIndexed { i, d -> app.aurora.tv.ui.screens.KidsDoor(d.key, d.name, d.filter, d.tint, art[i]) }
        RowsMemo.put(app.aurora.tv.ui.screens.kidsMemo(graph, "movie"), app.aurora.tv.ui.screens.KidsPage(built.makers, built.rows, built.genres, decades))
        show(Route.Main(Tab.Kids))
        keys(listOf(Key.DirectionDown, Key.DirectionDown))
        snap("206-kids-genres")
        keys(listOf(Key.DirectionDown))
        snap("207-kids-decades")
        assertTrue("both strips are named: ${texts()}", has("Genres") && has("Decades"))
        assertTrue("the third Down lands on a decade: ${focusedLabels()}", focusedLabels().any { it == "2020s, Films" })
        keys(listOf(Key.DirectionCenter))
        assertTrue("OK opens the decade's kids grid: ${texts()}", has("Kids Films of the 2020s"))
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle(3000)
        assertTrue("Back lands on the decade: ${focusedLabels()}", focusedLabels().any { it == "2020s, Films" })
        keys(listOf(Key.DirectionDown))
        assertTrue("and Down goes on to the first row: ${texts()}", has("Just Added"))
    }

    @Test fun aGenreTileOpensItsGridAndBackReturnsToIt() {
        show(Route.Main(Tab.Kids))
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionRight))
        val tile = focusedLabel()
        assertTrue("two Downs from Play reach the genres, and Right steps along them: $tile", tile.endsWith(", Films") && !tile.contains("Animation,") && !tile.contains("Paper Kite"))
        val genre = tile.removeSuffix(", Films")
        keys(listOf(Key.DirectionCenter))
        assertTrue("OK opens the genre's kids grid: ${texts()}", has("Kids $genre Films"))
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle(3000)
        assertEquals("Back lands on the tile that was opened", tile, focusedLabel())
    }

    @Test fun doorsAreAskedByTheServersOwnNames() {
        val makers = KidsMakers(KidsPreset(), genres = listOf("Kids", "Family", "Horror", "Zebra", "Comedy", "Talk", "Sci-Fi & Fantasy", "Animation", "War & Politics"))
        val genres = app.aurora.tv.ui.screens.kidsGenreDoors("series", makers)
        assertEquals(listOf("Animation", "Comedy", "Sci-Fi & Fantasy", "Zebra"), genres.map { it.name })
        val comedy = genres.first { it.name == "Comedy" }
        assertEquals("Comedy", comedy.filter!!.genre)
        assertEquals("Kids Comedy Series", comedy.filter!!.title)
        assertNotNull(KidsShelf.parse(comedy.filter!!.preset))
        val decades = app.aurora.tv.ui.screens.kidsDecadeDoors("movie", makers)
        assertEquals("2020s", decades.first().name)
        assertEquals(1950, decades.last().filter!!.decade)
        assertEquals("Kids Films of the 1990s", decades.first { it.filter!!.decade == 1990 }.filter!!.title)
    }

    @Test fun agesAreBandsOfTheServersOwnCertificates() {
        val makers = KidsMakers(KidsPreset(), ratings = listOf("G", "U", "TV-Y", "PG", "TV-Y7", "12A", "PG-13", "R", "NR", "Zebra"))
        val doors = app.aurora.tv.ui.screens.kidsAgeDoors("movie", makers)
        assertEquals(listOf("Little Ones", "Ages 7+", "Ages 12+"), doors.map { it.name })
        fun asked(i: Int) = KidsShelf.parse(doors[i].filter!!.preset)!!.ratings
        assertEquals("the youngest band asks for the universal certificates only", listOf("G", "U", "TV-Y"), asked(0))
        assertEquals(listOf("PG", "TV-Y7"), asked(1))
        assertEquals("no band asks for R, nor for a word the table cannot read", listOf("12A", "PG-13"), asked(2))
        assertEquals("Kids Films: Little Ones", doors[0].filter!!.title)
        val few = app.aurora.tv.ui.screens.kidsAgeDoors("series", KidsMakers(KidsPreset(), ratings = listOf("TV-Y", "TV-MA")))
        assertEquals("a band the server names no certificate of gets no tile", listOf("Little Ones"), few.map { it.name })
    }

    @Test fun languagesLeaveEnglishOutAndLeadWithTheFamiliar() {
        val makers = KidsMakers(KidsPreset(), languages = listOf("en", "sv", "fr", "JA", "xh", "", "fr"))
        val doors = app.aurora.tv.ui.screens.kidsLanguageDoors("series", makers)
        assertEquals(listOf("Japanese", "French", "Swedish", "Xhosa"), doors.map { it.name })
        assertEquals("ja", doors.first().filter!!.language)
        assertEquals("Kids Series in Japanese", doors.first().filter!!.title)
        val q = doors.first().filter!!.toQuery(true)
        assertTrue("a language tile is a Kids question", q.kidsShelf)
        assertTrue("and one that names its language holds no English-only rule", q.anyOf.none { g -> g.any { it.field == "original_language" && it.value.toString().contains("en") } })
    }

    @Test fun worldsAreSagasTheShelfMostlyHolds() {
        fun film(id: String, title: String, kid: Boolean, series: Boolean = false) = app.aurora.silo.Item(id, type = if (series) "series" else "movie", title = title,
            genres = if (kid) listOf("Animation", "Family") else listOf("Thriller"), contentRating = if (kid) "PG" else "R", backdropUrl = "b/$id")
        fun road(id: String, director: Boolean, vararg items: app.aurora.silo.Item?): app.aurora.silo.discover.SagaRoad {
            val titles = items.mapIndexed { i, it -> app.aurora.silo.discover.SagaTitle(it?.title ?: "$id $i", 2000 + i) }
            return app.aurora.silo.discover.SagaRoad(app.aurora.silo.discover.Saga(id, id.uppercase(), 0xFF112233, titles, director = director),
                titles.zip(items.toList()).map { (t, it) -> app.aurora.silo.discover.SagaStop(t, it) })
        }
        val roads = listOf(
            road("toys", false, film("t1", "Toys", true), film("t2", "Toys 2", true), null),
            road("spies", false, film("s1", "Spies", false), film("s2", "Spies 2", false), film("s3", "Spy Kids", true)),
            road("lone", false, film("l1", "Lone", true)),
            road("maker", true, film("m1", "One", true), film("m2", "Two", true)),
            road("mixed", false, film("x1", "Mixed", true), film("x2", "Mixed: The Series", true, series = true), film("x3", "Mixed 3", false)),
            road("shows", false, film("h1", "Show", true, series = true), film("h2", "Show Again", true, series = true)),
        )
        val films = app.aurora.tv.ui.screens.kidsWorldDoors(roads, "movie")
        assertEquals("a saga needs two kids' titles, most of what the server holds, and a film among them", listOf("TOYS", "MIXED"), films.map { it.name })
        assertEquals("a world opens its road", Route.Saga("toys"), films.first().target)
        assertEquals("and wears its saga's colour and a picture of its own", 0xFF112233 to "b/t1", films.first().tint to films.first().art)
        assertEquals(listOf("MIXED", "SHOWS"), app.aurora.tv.ui.screens.kidsWorldDoors(roads, "series").map { it.name })
    }

    @Test fun theDemoShelfHasAgesAndLanguages() {
        val page = runBlocking { app.aurora.tv.ui.screens.kidsPage(graph, "movie", true) }
        assertTrue("the demo's family films span age bands: ${page.ages.map { it.name }}", page.ages.isNotEmpty())
        page.ages.forEach { d ->
            val band = KidsShelf.parse(d.filter!!.preset)!!.ratings
            val items = runBlocking { graph.catalog.query(d.filter!!.toQuery(true).copy(limit = 50)).items }
            assertTrue("${d.name} holds at least three titles: ${items.size}", items.size >= 3)
            assertTrue("${d.name} holds only its own certificates: ${items.map { it.contentRating }.distinct()} of $band", items.all { KidsShelf.holds(it) && it.contentRating in band })
            assertNotNull("${d.name} wears a picture", d.art)
        }
        page.languages.forEach { d ->
            val items = runBlocking { graph.catalog.query(d.filter!!.toQuery(true).copy(limit = 50)).items }
            assertTrue("${d.name} holds a title, and only its own: ${items.map { it.originalLanguage }}", items.isNotEmpty() && items.all { KidsShelf.holds(it) && it.originalLanguage == d.filter!!.language })
        }
        assertTrue("no English tile: ${page.languages.map { it.name }}", page.languages.none { it.name == "English" })
        val pictures = (page.genres + page.decades + page.ages + page.languages).mapNotNull { it.art }
        assertEquals("no two tiles of the page wear one picture", pictures.size, pictures.distinct().size)
    }

    @Test fun worldsAgesAndLanguagesSitBetweenTheRows() {
        val built = runBlocking { app.aurora.tv.ui.screens.kidsPage(graph, "movie", true) }
        val art = built.rows.flatMap { it.items }.mapNotNull { it.backdropUrl }.distinct()
        val saga = graph.catalog.sagas().first()
        val worlds = listOf(app.aurora.tv.ui.screens.KidsDoor("world:${saga.id}", saga.name, null, saga.accent, art[0], Route.Saga(saga.id)),
            app.aurora.tv.ui.screens.KidsDoor("world:other", "Paper Kite Tales", null, 0xFF2E9E5B, art[1], Route.Saga(saga.id)))
        val ages = app.aurora.tv.ui.screens.kidsAgeDoors("movie", KidsMakers(built.makers.base, ratings = listOf("G", "PG", "12A"))).mapIndexed { i, d -> d.wearing(art[2 + i]) }
        val languages = app.aurora.tv.ui.screens.kidsLanguageDoors("movie", KidsMakers(built.makers.base, languages = listOf("ja", "fr", "ga"))).mapIndexed { i, d -> d.wearing(art[5 + i]) }
        assertTrue("the demo page has rows to sit between: ${built.rows.size}", built.rows.size >= 3)
        RowsMemo.put(app.aurora.tv.ui.screens.kidsMemo(graph, "movie"), app.aurora.tv.ui.screens.KidsPage(built.makers, built.rows, built.genres, emptyList(), worlds, ages, languages))
        show(Route.Main(Tab.Kids))
        // Play, makers, genres, two rows, then the worlds.
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionDown))
        snap("208-kids-worlds")
        assertTrue("two rows down, the worlds: ${focusedLabels()} ${texts()}", has("Characters and Worlds") && focusedLabels().any { it == "${saga.name}, Films" })
        keys(listOf(Key.DirectionCenter))
        assertTrue("OK opens the saga's road: ${texts()}", has(saga.name) && !has("Characters and Worlds"))
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle(3000)
        assertTrue("Back lands on the world: ${focusedLabels()}", focusedLabels().any { it == "${saga.name}, Films" })
        var steps = 0
        while (focusedLabels().none { it == "Little Ones, Films" } && steps++ < 6) keys(listOf(Key.DirectionDown))
        snap("209-kids-ages")
        assertTrue("further down, the ages: ${focusedLabels()}", has("Ages") && focusedLabels().any { it == "Little Ones, Films" })
        keys(listOf(Key.DirectionRight, Key.DirectionCenter))
        assertTrue("OK opens the band's kids grid: ${texts()}", has("Kids Films: Ages 7+"))
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle(3000)
        assertTrue("Back lands on the band: ${focusedLabels()}", focusedLabels().any { it == "Ages 7+, Films" })
        steps = 0
        while (focusedLabels().none { it.endsWith(", Films") && (it.startsWith("Japanese") || it.startsWith("French") || it.startsWith("Irish")) } && steps++ < 6) keys(listOf(Key.DirectionDown))
        snap("210-kids-languages")
        assertTrue("and the languages: ${focusedLabels()}", has("Languages") && focusedLabels().any { it.endsWith(", Films") })
    }

    @Test fun allKidsFilmsIsOneGrid() {
        show(Route.Main(Tab.Kids))
        press("All kids films")
        snap("200-kids-all-films")
        assertTrue("the grid is named: ${texts()}", has("All kids films"))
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

    @Test fun aChildsFilmsHoldTheStudiosAndThereIsNoKidsPageInside() {
        graph.settings.kidsMode = "on"; graph.kidsChanged()
        show(Route.Main(Tab.Films), 4000)
        assertTrue("one door less", Tab.Kids !in app.aurora.tv.ui.screens.KIDS_TABS)
        rule.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction() and androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange)).onFirst()
            .performScrollToNode(androidx.compose.ui.test.hasText("Studios and Channels")); settle(500)
        snap("201-kids-section-in-kids-mode")
        assertTrue("the studios stand on Films: ${texts()}", has("Studios and Channels"))
    }

    @Test fun animationAndLiveActionAreTwoCutsOfThePage() {
        for (type in listOf("movie", "series")) {
            val whole = runBlocking { app.aurora.tv.ui.screens.kidsPage(graph, type, true) }.rows.flatMap { it.items }.map { it.id }.toSet()
            val drawn = runBlocking { app.aurora.tv.ui.screens.kidsPage(graph, type, true, app.aurora.tv.ui.screens.KidsCut.Animated) }
            val live = runBlocking { app.aurora.tv.ui.screens.kidsPage(graph, type, true, app.aurora.tv.ui.screens.KidsCut.Live) }
            val drawnItems = drawn.rows.flatMap { it.items }
            val liveItems = live.rows.flatMap { it.items }
            assertTrue("$type: the animated page has rows: ${drawn.rows.map { it.title }}", drawnItems.isNotEmpty())
            assertTrue("$type: every title on it is drawn", drawnItems.all { KidsShelf.isDrawn(it) && KidsShelf.holds(it) })
            // The demo holds too few live-action children's series for a row; its films have one.
            if (type == "movie") assertTrue("$type: the live-action page has rows: ${live.rows.map { it.title }}", liveItems.isNotEmpty())
            assertTrue("$type: no title on it is drawn", liveItems.none { KidsShelf.isDrawn(it) } && liveItems.all { KidsShelf.holds(it) })
            assertTrue("$type: a cut shows nothing the whole page could not", (drawnItems + liveItems).all { KidsShelf.holds(it) } && whole.isNotEmpty())
            assertTrue("$type: a cut page is that row already", (drawn.rows + live.rows).none { it.title.startsWith("Live-Action") || it.title == "Animated Favourites" || it.title == "Cartoon Favourites" })
            assertTrue("$type: a maker with nothing of the kind loses its tile", drawn.makers.tiles.all { t -> drawn.makers.samples[t.name].orEmpty().all { KidsShelf.isDrawn(it) } })
            assertTrue("$type: no Animation tile on a cut page", (drawn.genres + live.genres).none { it.name.equals("Animation", true) })
        }
        assertTrue("each cut is kept under its own name", setOf(app.aurora.tv.ui.screens.kidsMemo(graph, "movie"), app.aurora.tv.ui.screens.kidsMemo(graph, "movie", cut = app.aurora.tv.ui.screens.KidsCut.Animated), app.aurora.tv.ui.screens.kidsMemo(graph, "movie", cut = app.aurora.tv.ui.screens.KidsCut.Live)).size == 3)
    }

    @Test fun theChipsSplitFilmsAndSeriesByAnimation() {
        show(Route.Main(Tab.Kids))
        assertTrue("both chips stand beside Films and Series: ${texts()}", has("Animated") && has("Live action"))
        keys(listOf(Key.DirectionUp))
        assertTrue("Up from Play lands on the half in view: ${focusedLabel()}", focusedLabel().contains("Films"))
        press("Animated"); settle(4000)
        snap("211-kids-films-animated")
        assertTrue("the grid chip says what it holds: ${texts()}", has("All Animated Kids Films"))
        assertTrue("the chip pressed keeps focus: ${focusedLabels()}", focusedLabels().any { it.contains("Animated") })
        press("Live action"); settle(4000)
        snap("212-kids-films-live-action")
        assertTrue("one cut at a time: ${texts()}", has("All Live-Action Kids Films") && !has("All Animated Kids Films"))
        press("Series"); settle(4000)
        snap("213-kids-series-live-action")
        // The demo holds no live-action children's series: the page says so and offers the way out.
        assertTrue("the cut holds across the two halves: ${texts()}", has("No live-action kids series yet") && has("Every kids series"))
        assertTrue("the chips stay in reach on an empty page", has("Animated") && has("Live action"))
        press("Every kids series"); settle(4000)
        assertTrue("the button shows both kinds again: ${texts()}", has("All kids series"))
        assertTrue("focus lands on the chip of this half: ${focusedLabels()}", focusedLabels().any { it.contains("Series") })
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
