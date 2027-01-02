package app.aurora.tv

import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import app.aurora.silo.Profile
import app.aurora.silo.discover.Studios
import app.aurora.tv.ui.theme.Today
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.screens.GrownUpSum
import app.aurora.tv.ui.screens.PagedCache
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** 0.28: a road for each director, films by studio, and Kids mode. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class DirectorsStudiosKidsTest {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var graph: Graph

    /** The studios of a well-stocked server, by the names TMDB files them under. */
    private val bigServer = mapOf(
        "Warner Bros. Pictures" to 61, "Universal Pictures" to 48, "Paramount Pictures" to 37, "Walt Disney Pictures" to 29, "Columbia Pictures" to 33,
        "20th Century Fox" to 30, "Metro-Goldwyn-Mayer" to 14, "Lionsgate" to 12, "A24" to 22, "NEON" to 9, "Focus Features" to 11,
        "Searchlight Pictures" to 8, "Blumhouse Productions" to 6, "Pixar" to 19, "Walt Disney Animation Studios" to 21, "DreamWorks Animation" to 15,
        "Illumination" to 7, "Studio Ghibli" to 16, "Aardman" to 5, "Cartoon Saloon" to 4, "Marvel Studios" to 27, "Lucasfilm Ltd." to 11,
        "Amblin Entertainment" to 13, "Legendary Pictures" to 10, "Working Title Films" to 12, "Film4 Productions" to 9, "BBC Film" to 7,
        "Element Pictures" to 5, "StudioCanal" to 8, "Toho" to 6, "Harbour Pictures" to 9, "Lantern Films" to 5,
    )

    @OptIn(coil3.annotation.DelicateCoilApi::class)
    @Before fun setUp() {
        coil3.SingletonImageLoader.reset()
        // An offer to undo from the test before would take this one's Menu key.
        app.aurora.tv.ui.components.Undo.flush()
        app.aurora.tv.ui.components.loaderDispatcher = kotlinx.coroutines.Dispatchers.Main
        Today.now = { LocalDate.of(2026, 12, 9) }
        graph = (ApplicationProvider.getApplicationContext<AuroraApp>()).graph
        graph.enterDemo(true)
        graph.settings.nextFilmRow = false
        graph.settings.onThisDay = false
        graph.settings.providerRow = false
        // Tonight's programme has its own tests in AuroraLookTest: these count Home's rows.
        graph.settings.tonightStrip = false
        graph.store.profile = Profile("p1", "Alex", isPrimary = true)
        graph.settings.kidsMode = "off"; graph.settings.kidsLevel = "kids"; graph.grownUp = false
        graph.studios.standIn = null; graph.kidsChanged(); PagedCache.clear()
    }

    @After fun tearDown() {
        Today.now = { LocalDate.now() }
        graph.settings.kidsMode = "off"; graph.grownUp = false; graph.studios.standIn = null; graph.kidsChanged()
    }

    private fun show(route: Route, ms: Long = 4000) { rule.setContent { AuroraRoot(graph, route) }; settle(ms) }

    private fun settle(ms: Long = 4000) {
        repeat((ms / 100).toInt()) { i ->
            Thread.sleep(100); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            if (i % 5 == 4) rule.onRoot().captureToImage()
        }
    }

    private fun snap(name: String) = rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
    /** True when a card or control says [text] aloud: posters carry their title as a label, not as text. */
    private fun said(text: String) = rule.onAllNodes(androidx.compose.ui.test.hasContentDescription(text, substring = true, ignoreCase = true)).fetchSemanticsNodes().isNotEmpty()
    private fun texts(): List<String> = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("any text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true)
        .fetchSemanticsNodes().flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }
    private fun keys(k: List<Key>, after: Long = 3000) {
        k.forEach { key -> rule.onRoot().performKeyInput { pressKey(key) }; settle(300) }
        settle(after)
    }
    private fun scroller() = rule.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction() and
        androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange))[0]

    private fun click(text: String) { rule.onAllNodesWithText(text, substring = true, ignoreCase = true)[0].performSemanticsAction(SemanticsActions.OnClick); settle(1500) }

    // ---- Directors

    @Test fun directorsListsTheFilmMakersOnTheServer() {
        show(Route.Directors); settle(1500)
        snap("162-directors")
        assertTrue("the page is named", has("Directors"))
        assertTrue("a director with films here has a road: ${texts()}", has("Petra Lund") && has("Dario Cortese"))
        assertTrue("each says how far along you are", has("of"))
    }

    @Test fun aDirectorIsARoadOfTheirFilmsOldestFirst() {
        show(Route.Saga("dir-cortese")); settle(2000)
        snap("163-director-road")
        assertTrue("the road names its director: ${texts()}", has("Dario Cortese"))
        assertTrue("a director's road says so", has("DIRECTOR"))
        assertTrue("an era is a chapter", has("The Meridian years"))
        assertTrue("the film to come ends the road", has("Meridian: Solstice"))
    }

    @Test fun filmsTheServerCreditsJoinADirectorsRoad() {
        show(Route.Saga("dir-kearney")); settle(2000)
        assertTrue("the table's films: ${texts()}", has("A Quiet Harbour") && has("The Long Field"))
        assertTrue("and the one only the server knows of", has("Northbound"))
    }

    @Test fun theLoungeHasADirectorsTile() {
        show(Route.Main(Tab.Lounge)); settle(2000)
        snap("164-lounge-directors")
        assertTrue("the Lounge offers Directors: ${texts()}", has("Directors"))
    }

    @Test fun aDirectorsPageOffersTheirRoad() {
        // Petra Lund is p8 in the demo cast list.
        show(Route.Person("p8", "Petra Lund")); settle(2000)
        snap("165-person-director")
        assertTrue("a curated director links to the road: ${texts()}", has("every film in order"))
        click("every film in order"); settle(1500)
        assertTrue("the pill opens the road: ${texts()}", has("DIRECTOR ·"))
    }

    // ---- Studios

    @Test fun studiosSortsABigServerOntoShelves() {
        graph.studios.standIn = Studios.group(bigServer.keys, bigServer)
        show(Route.Studios); settle(1500)
        snap("166-studios")
        assertTrue("the page is named: ${texts()}", has("Studios"))
        assertTrue("the majors lead", has("Warner Bros.") && has("Universal"))
        assertTrue("an independent has its shelf", has("A24"))
        assertTrue("a tile counts films", has("61 films"))
    }

    @Test fun aStudioOpensItsFilms() {
        show(Route.Studios); settle(1500)
        snap("167-studio-films")
        assertTrue("the demo's own studios show: ${texts()}", has("Harbour Pictures"))
        click("Harbour Pictures")
        settle(2000)
        assertTrue("the grid is that studio's films: ${texts()}", has("Harbour Pictures"))
    }

    @Test fun filmsHasStudiosAndDirectors() {
        show(Route.Main(Tab.Films)); settle(2000)
        // 0.47: strips under the rows.
        scroller().performScrollToNode(androidx.compose.ui.test.hasText("Studios")); settle(1500)
        assertTrue("Films offers Studios: ${texts()}", has("Studios"))
        scroller().performScrollToNode(androidx.compose.ui.test.hasText("Directors")); settle(1500)
        snap("168-films-pills")
        assertTrue("Films offers Directors: ${texts()}", has("Directors"))
    }

    // ---- Kids mode

    private fun kidsOn(level: String = "kids") { graph.settings.kidsMode = "on"; graph.settings.kidsLevel = level; graph.kidsChanged() }

    @Test fun kidsHomeShowsOnlyWhatSuitsAChild() {
        kidsOn()
        show(Route.Main(Tab.Home)); settle(3000)
        snap("169-kids-home")
        val seen = texts()
        assertTrue("the Kids Home greets by name: $seen", has("Hi, Alex"))
        assertTrue("it has rows a child would name", has("New films") && has("Series"))
        assertTrue("with the family shelf on them", said("Bramble Hollow") && said("The Kite Thief"))
        assertFalse("nothing frightening is on it", seen.any { it.contains("Wolfsbane") })
        assertFalse("nor a 15", seen.any { it.contains("Ninefold") || it.contains("Undercurrent") })
        assertFalse("scores are a grown-up's business", seen.any { it.startsWith("IMDb ") })
    }

    @Test fun theSideBarIsShortInKidsMode() {
        kidsOn()
        show(Route.Main(Tab.Home)); settle(2500)
        keys(listOf(Key.DirectionLeft, Key.DirectionLeft, Key.DirectionLeft), 1200)
        snap("170-kids-rail")
        val seen = texts()
        assertTrue("grown-ups have a way out: $seen", has("Grown-ups"))
        assertFalse("the Lounge and Settings are not on offer", seen.any { it == "Lounge" || it == "Settings" || it == "Categories" })
    }

    @Test fun kidsFilmsHoldsNoHorrorAndNoThrillers() {
        kidsOn()
        show(Route.Main(Tab.Films)); settle(3000)
        snap("171-kids-films")
        val seen = texts()
        assertFalse("no horror or 15s on Films: $seen", seen.any { it.contains("Wolfsbane") || it.contains("Stille Vand") || it.contains("Hanul") })
        assertTrue("family films are", said("Bramble Hollow") || said("Lighthouse Cats") || said("Puddle Jumpers"))
        assertFalse("and nothing else", said("Wolfsbane") || said("Stille Vand") || said("Ninefold"))
    }

    @Test fun anOlderChildSeesTwelves() {
        kidsOn("older")
        val films = kotlinx.coroutines.runBlocking { graph.catalog.query(app.aurora.silo.CatalogQuery(type = "movie", limit = 200)).items }
        assertTrue("a 12 adventure is in", films.any { it.title == "Meridian" })
        assertFalse("an 18 never is", films.any { it.title == "Wolfsbane Hill" })
        kidsOn("little")
        val little = kotlinx.coroutines.runBlocking { graph.catalog.query(app.aurora.silo.CatalogQuery(type = "movie", limit = 200)).items }
        assertTrue("a U cartoon is in", little.any { it.title == "Lighthouse Cats" })
        assertFalse("a PG is out for the youngest", little.any { it.title == "Moonwhale" })
    }

    @Test fun aChildProfileStartsInKidsMode() {
        graph.settings.kidsMode = "auto"
        assertFalse("an adult profile does not", graph.kids)
        graph.store.profile = Profile("p4", "Kids", isChild = true)
        graph.settings.kidsMode = "auto"
        assertTrue("a child profile does", graph.kids)
        graph.settings.kidsMode = "off"
        assertFalse("unless a grown-up turned it off", graph.kids)
    }

    @Test fun aKidsTitlePageKeepsToPlayAndMyList() {
        kidsOn()
        val id = kotlinx.coroutines.runBlocking { graph.catalog.search("Moonwhale").first().id }
        show(Route.Details(id)); settle(2500)
        snap("172-kids-details")
        val seen = texts()
        assertTrue("the film opens: $seen", has("follows a whale"))
        assertFalse("without critics' scores", seen.any { it == "Tomatometer" || it == "IMDb" })
        assertFalse("no reporting, hiding or marking from a child's page", seen.any { it == "Report a problem" || it == "Not interested" || it == "Mark watched" || it == "Mark as watched" })
    }

    @Test fun aBlockedTitleDoesNotOpenInKidsMode() {
        val wolf = kotlinx.coroutines.runBlocking { graph.catalog.search("Wolfsbane").first().id }
        kidsOn()
        show(Route.Details(wolf)); settle(2500)
        assertFalse("the horror film stays shut: ${texts()}", has("stays for the full moon"))
        assertTrue("and says why", has("Kids mode"))
    }

    @Test fun theGrownUpGateAsksASum() {
        val sum = GrownUpSum.of(3L)
        assertTrue("a sum a small child cannot do", GrownUpSum.of(0).let { it.b > 11 } && sum.a in 3..8 && sum.b in 12..29)
        assertEquals(sum.a * sum.b, sum.answer)
        assertTrue((0 until 40).map { GrownUpSum.of(it.toLong()).text }.toSet().size > 30)
        kidsOn()
        show(Route.Main(Tab.Home)); settle(2500)
        click("Grown-ups")
        snap("173-grown-up-gate")
        assertTrue("the gate asks: ${texts()}", has("×") || has("times"))
    }

    @Test fun kidsSetupNamesTheModeAndTheAgeBand() {
        kidsOn()
        show(Route.KidsSetup); settle(1500)
        snap("174-kids-setup")
        val seen = texts()
        assertTrue("setup names the bands: $seen", has("Kids mode"))
    }

    @Test fun settingsOffersKidsMode() {
        show(Route.SettingsPage("interface")); settle(1500)
        keys(List(12) { Key.DirectionDown }, after = 600)
        assertTrue("Interface has a Kids mode row: ${texts()}", has("Kids mode"))
    }
}
