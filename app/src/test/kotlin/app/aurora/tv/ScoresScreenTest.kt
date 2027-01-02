package app.aurora.tv

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import app.aurora.silo.Profile
import app.aurora.tv.ui.nav.BrowseFilter
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.screens.PagedCache
import app.aurora.tv.ui.screens.ScoreProbe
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
 * Scores in 0.27: filters which follow what the server holds and show their working, score
 * floors in own rows, and one score on every card.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class ScoresScreenTest {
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
        graph.settings.nextFilmRow = false
        graph.settings.onThisDay = false
        graph.settings.providerRow = false
        // Tonight's programme has its own tests in AuroraLookTest: these count Home's rows.
        graph.settings.tonightStrip = false
        graph.demoCatalog.demoSparseScores = false
        ScoreProbe.clear(); PagedCache.clear()
    }

    @After fun tearDown() { graph.demoCatalog.demoSparseScores = false; ScoreProbe.clear(); PagedCache.clear() }

    private fun show(route: Route, ms: Long = 4000) { rule.setContent { AuroraRoot(graph, route) }; settle(ms) }

    private fun settle(ms: Long = 4000) {
        repeat((ms / 100).toInt()) { i ->
            Thread.sleep(100); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            if (i % 5 == 4) rule.onRoot().captureToImage()
        }
    }

    private fun snap(name: String) = rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
    /** Every piece of text on screen. */
    private fun texts(): List<String> = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("any text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true)
        .fetchSemanticsNodes().flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }
    private val bare = Regex("""^\d\.\d$""")
    private fun captions(prefix: String) = texts().filter { it.startsWith("$prefix ") && it.removePrefix("$prefix ").removeSuffix("%").toDoubleOrNull() != null }

    @Test fun aScoreFilterShowsEachTitlesScore() {
        show(Route.Browse(BrowseFilter(type = "movie", minImdb = 7.5, title = "All Films")), 6000)
        val shown = captions("IMDb")
        assertTrue("each poster carries its IMDb score: $shown", shown.size >= 3)
        assertTrue("and every one meets the filter: $shown", shown.all { it.removePrefix("IMDb ").toDouble() >= 7.5 })
        assertFalse("a server with scores for nearly every film says nothing about coverage", has("are left out"))
        assertTrue("Rotten Tomatoes filters stay where the server holds the scores", has("Any Tomatometer"))
        assertFalse("TMDB stays away while IMDb covers the library", has("TMDB"))
        snap("155-filter-shows-scores")
    }

    @Test fun thinScoresAreSaidInFigures() {
        graph.demoCatalog.demoSparseScores = true
        show(Route.Browse(BrowseFilter(type = "movie", minImdb = 7.0, title = "All Films")), 6000)
        assertTrue("the page counts the films with an IMDb score", texts().any { Regex("""IMDb scores: \d+ of \d+ films\. The rest have no IMDb score and are left out\. TMDB scores cover them all\.""").matches(it) })
        assertTrue("the filter still returns the films which have the score", captions("IMDb").isNotEmpty())
        assertTrue("TMDB is offered beside thin IMDb scores", has("Any TMDB score"))
        assertFalse("no Rotten Tomatoes chip on a server without those scores", has("Tomatometer"))
        assertTrue(captions("IMDb").all { it.removePrefix("IMDb ").toDouble() >= 7.0 })
        snap("156-thin-scores-note")
        rule.onNodeWithText("IMDb 7 and up").performScrollTo().performClick(); settle(1500)
        assertTrue("the panel says how many films have the score", texts().any { Regex("""IMDb score: \d+ of \d+ have one""").matches(it) })
    }

    @Test fun theTmdbFilterCoversTheWholeLibrary() {
        graph.demoCatalog.demoSparseScores = true
        show(Route.Browse(BrowseFilter(type = "movie", title = "All Films")), 6000)
        rule.onNodeWithText("Any TMDB score").performScrollTo().performClick(); settle(1500)
        assertTrue(has("TMDB score"))
        rule.onNodeWithText("7 and up").performClick(); settle(4000)
        assertTrue("the chip names the range", has("TMDB 7 and up"))
        val shown = captions("TMDB")
        assertTrue("posters carry the TMDB score: $shown", shown.size >= 3 && shown.all { it.removePrefix("TMDB ").toDouble() >= 7.0 })
        assertFalse("TMDB covers every film, so no note", has("are left out"))
        snap("157-tmdb-filter")
        // Clear sits past the right edge of the chip row.
        rule.onNodeWithText("Clear").performSemanticsAction(SemanticsActions.OnClick); settle(3000)
        assertTrue("Clear takes the TMDB range off", has("Any TMDB score"))
        assertTrue(captions("TMDB").isEmpty())
    }

    @Test fun aSortByScoreShowsThatScore() {
        show(Route.Browse(BrowseFilter(type = "movie", sort = "rating_rt_critic", title = "All Films")), 6000)
        val shown = captions("Tomatometer").map { it.removePrefix("Tomatometer ").removeSuffix("%").toDouble() }
        assertTrue(shown.size >= 3)
        assertEquals("highest first", shown.sortedDescending(), shown)
    }

    @Test fun oneScoreOnEveryCard() {
        show(Route.Browse(BrowseFilter(type = "movie", title = "All Films")), 5000)
        assertTrue("off by default", texts().none { bare.matches(it) })
        rule.runOnUiThread { graph.settings.scoreOnCards = "imdb" }; settle(2500)
        assertTrue("each poster now carries its IMDb score", texts().count { bare.matches(it) } >= 6)
        snap("159-score-on-posters")
        rule.runOnUiThread { graph.settings.scoreOnCards = "rt" }; settle(2500)
        assertTrue(texts().count { Regex("""^\d{1,3}%$""").matches(it) } >= 6)
        assertTrue(texts().none { bare.matches(it) })
    }

    @Test fun withTitlesOnTheScoreFollowsTheName() {
        graph.settings.scoreOnCards = "best"
        graph.settings.posterTitles = true
        show(Route.Browse(BrowseFilter(type = "movie", title = "All Films")), 5000)
        assertTrue("the name is followed by the score", texts().count { Regex("""^ · \d\.\d$""").matches(it) } >= 6)
        assertTrue("and the poster drops its own mark, so no score shows twice", texts().none { bare.matches(it) })
        snap("160-score-after-title")
    }

    @Test fun homeCardsCarryTheScore() {
        graph.settings.scoreOnCards = "best"
        show(Route.Main(), 7000)
        // The first row shows what is in progress, one or two cards. The rows under it are full ones.
        repeat(3) {
            rule.onRoot().performKeyInput { pressKey(androidx.compose.ui.input.key.Key.DirectionDown) }
            rule.mainClock.advanceTimeBy(900); rule.waitForIdle()
        }
        assertTrue("scores on view: ${texts().filter { bare.matches(it) }}", texts().count { bare.matches(it) } >= 4)
        snap("158-score-on-home-cards")
    }

    @Test fun aChildsProfileNeverShowsScores() {
        graph.settings.scoreOnCards = "imdb"
        graph.store.profile = Profile("p2", "Robin", isChild = true)
        graph.settings.scoreOnCards = "imdb"
        show(Route.Browse(BrowseFilter(type = "movie", title = "All Films")), 5000)
        assertTrue(texts().none { bare.matches(it) })
    }

    @Test fun theSettingSitsWithTheOtherScoreSetting() {
        show(Route.SettingsPage("interface")); settle(1500)
        assertTrue(has("Score on cards"))
        rule.onNodeWithText("Score on cards").performClick(); settle(1500)
        assertTrue(has("Best available"))
        rule.onNodeWithText("Best available").performClick(); settle(1500)
        assertEquals("best", graph.settings.scoreOnCards)
    }

    @Test fun aRowAsksForAScoreTheServerHolds() {
        show(Route.RowMaker(0), 5000)
        rule.onNodeWithText("Score").performClick(); settle(1500)
        assertTrue(has("IMDb 7 and up"))
        assertTrue(has("Tomatometer 75% and up"))
        assertFalse("TMDB floors stay away while IMDb covers the library", has("TMDB 7 and up"))
        rule.onNodeWithText("Tomatometer 75% and up").performClick(); settle(3000)
        assertTrue("the row is named after the floor", has("with a Tomatometer of 75% and up"))
        snap("161-row-score-floor")
        rule.onNodeWithText("Add this row to Home").performClick(); settle(1500)
        val saved = OwnRows.parse(graph.settings.ownRows).single()
        assertEquals("75-", saved.filter.critics)
        assertNull(saved.filter.minImdb)
    }

    @Test fun aRowOnAThinServerOffersTmdb() {
        graph.demoCatalog.demoSparseScores = true
        show(Route.RowMaker(0), 5000)
        rule.onNodeWithText("Score").performClick(); settle(1500)
        assertTrue(has("TMDB 7 and up"))
        assertFalse(has("Tomatometer"))
        rule.onNodeWithText("IMDb 8 and up").performClick(); settle(3000)
        assertTrue("the preview says how few films have the score", texts().any { it.startsWith("IMDb scores: ") })
    }
}
