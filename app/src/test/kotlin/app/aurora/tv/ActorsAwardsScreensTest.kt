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

/** 0.39: a road for each actor, prizes as roads, and the best-of lists. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class ActorsAwardsScreensTest {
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

    @Test fun actorsListsTheFacesOnTheServer() {
        show(Route.Actors); settle(1500)
        snap("220-actors")
        assertTrue("the page is named: ${texts()}", has("Actors"))
        assertTrue("an actor with films here has a road", has("Mara Ellison") && has("Tomas Vey") && has("June Okafor"))
        assertTrue("each says how far along you are", has("of"))
        assertTrue("and counts them", has("3 actors with films on your server"))
    }

    @Test fun anActorIsARoadOfTheirFilmsOldestFirst() {
        show(Route.Saga("act-ellison")); settle(2000)
        snap("221-actor-road")
        assertTrue("the road names its actor: ${texts()}", has("Mara Ellison"))
        assertTrue("an actor's road says so", has("ACTOR ·"))
        assertTrue("a decade is a chapter", has("2010s") && has("2020s"))
        assertTrue("a film the table leaves out joins from the cast list", has("Northbound"))
        assertTrue("and what the server lacks is counted", has("1 not here"))
    }

    @Test fun anActorsPageOffersTheirRoad() {
        // Mara Ellison is p0 in the demo cast list.
        show(Route.Person("p0", "Mara Ellison")); settle(2000)
        assertTrue("a known actor links to the road: ${texts()}", has("their films in order"))
        click("their films in order"); settle(1500)
        assertTrue("the pill opens the road: ${texts()}", has("ACTOR ·"))
    }

    @Test fun filmsOffersActorsAndBestPicture() {
        show(Route.Main(Tab.Films)); settle(1500)
        // 0.47: the last strip on Films, More ways in, holds both.
        scroller().performScrollToNode(androidx.compose.ui.test.hasText("More ways in")); settle(1500)
        snap("226-films-chips")
        assertTrue("Films names both ways in: ${texts()}", has("Actors") && has("Best Picture"))
        click("Best Picture"); settle(2000)
        snap("222-best-picture")
        assertTrue("the chip opens the road of winners: ${texts()}", has("Best Picture Winners") && has("AWARD ·"))
        assertTrue("a decade is a chapter", has("The 2010s") && has("The 2020s"))
        assertTrue("a winner the server lacks stands on the road", has("The Glass Sea"))
        assertTrue("and is counted", has("1 missing"))
    }

    @Test fun theLoungeHasAnActorsTile() {
        show(Route.Main(Tab.Lounge)); settle(2000)
        snap("223-lounge-actors")
        assertTrue("the Lounge offers Actors: ${texts()}", has("Actors") && has("The faces you know"))
        assertTrue("beside the doors it had", has("Sagas") && has("Directors") && has("Channels") && has("Movie Night"))
    }

    @Test fun categoriesLeadsWithPrizesAndTheBestOfAllTime() {
        show(Route.Categories("movies")); settle(3000)
        keys(List(6) { Key.DirectionDown }, after = 2500)
        snap("224-categories-best")
        assertTrue("prizes have a row: ${texts()}", has("Awards") && has("Best Picture Winners"))
        assertTrue("and so do the best-of lists", has("The best of all time") && has("Best Films of All Time"))
        click("Best Films of All Time"); settle(2500)
        snap("225-best-films-grid")
        assertTrue("a list opens a grid under its own name: ${texts()}", has("Best Films of All Time"))
        assertTrue("sorted by what the critics made of it", has("Critics score"))
    }

    @Test fun seriesGetTheEmmysAndTheirOwnBestLists() {
        show(Route.Categories("series")); settle(3000)
        keys(List(6) { Key.DirectionDown }, after = 2500)
        assertTrue("the Emmys stand where Best Picture does: ${texts()}", has("Emmy Winners: Best Drama") && has("Emmy Winners: Best Comedy"))
        assertFalse("a film prize is not offered for series", has("Best Picture Winners"))
        assertTrue("and series have their best-of row", has("Best Series of All Time"))
        click("Emmy Winners: Best Drama"); settle(2000)
        assertTrue("the tile opens the road: ${texts()}", has("AWARD ·") && has("Won in the 2020s"))
    }

    @Test fun eachYearHasItsBestAsARoad() {
        val lists = graph.catalog.bestOfYears().filter { l -> l.titles.none { it.series } }
        val newest = lists.first()
        show(Route.Categories("movies")); settle(3000)
        keys(List(5) { Key.DirectionDown }, after = 2500)
        snap("227-categories-years")
        assertTrue("the years have a row of their own: ${texts()}", has("The best of each year") && has(newest.name))
        assertTrue("a tile says what the list is", has("the critics’ order"))
        click(newest.name); settle(2500)
        snap("228-best-of-a-year")
        assertTrue("a year opens as a road: ${texts()}", has(newest.name) && has("THE CRITICS’ CHOICE ·"))
        assertTrue("ten to a chapter, the favourite first", has("The top ten"))
        assertTrue("what the server lacks stands on the road", has("The Film Not Here") && has("1 missing"))
    }

    @Test fun seriesHaveTheirYearsToo() {
        val newest = graph.catalog.bestOfYears().first { l -> l.titles.all { it.series } }
        show(Route.Categories("series")); settle(3000)
        keys(List(5) { Key.DirectionDown }, after = 2500)
        assertTrue("Categories offers the years under Series: ${texts()}", has("The best of each year") && has(newest.name))
        assertFalse("a film list is not offered for series", has("Best Films of"))
        click(newest.name); settle(2500)
        snap("229-best-series-of-a-year")
        assertTrue("the road names its year: ${texts()}", has(newest.name) && has("THE CRITICS’ CHOICE ·") && has("SERIES"))
    }
}
