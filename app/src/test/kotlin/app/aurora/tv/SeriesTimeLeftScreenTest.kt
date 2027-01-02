package app.aurora.tv

import androidx.compose.ui.input.key.Key
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.theme.Today
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** How much of a series is left, and how long a card part-way through still runs. The demo on 9 December 2026. */
class SeriesTimeLeftScreenTest : UseBase() {
    @Before fun day() { Today.now = { LocalDate.of(2026, 12, 9) } }
    @After fun today() { Today.now = { LocalDate.now() } }

    private val line = "3 seasons, 21 episodes, 17 hours left. At your pace, done by 24 January."

    @Test fun aSeriesPageSaysWhatIsLeftAndWhenItWouldBeDone() {
        show(Route.Details("s4")); settle(2500)
        snap("058-left-series")
        assertTrue("${all()}", all().any { it == line })
        assertTrue("no word runs out of its box: ${cut()}", cut().none { "left" in it })
        assertEquals("the page opens on Play as before", "Resume S2:E3", focusedLabel().substringBefore(","))
    }

    @Test fun theLineStepsAsideForTheSeasons() {
        show(Route.Details("s4")); settle(2500)
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionUp), 1200)
        assertFalse("the chips have the line to themselves: ${all()}", all().any { it == line })
    }

    @Test fun withoutAPaceTheDayIsLeftOut() {
        // A profile the pace book has not known for a week: the first sentence alone.
        graph.seriesBook.demoPace = false; graph.settings.paceBook = ""
        show(Route.Details("s4")); settle(2500)
        snap("058-left-series-no-pace")
        assertTrue("${all()}", all().any { it == "3 seasons, 21 episodes, 17 hours left." })
        assertFalse(has("At your pace"))
        assertTrue("the book has noted the look: ${graph.settings.paceBook}", graph.settings.paceBook.contains("s4=10@"))
    }

    @Test fun aWeekOnThePaceIsKnownFromWhatWasWatchedSince() {
        // The book saw ten episodes watched eight days ago. The page now finds thirteen... the demo holds ten, so start from seven.
        val then = LocalDate.of(2026, 12, 1).toEpochDay()
        graph.seriesBook.demoPace = false; graph.settings.paceBook = "$then|s4=7@$then|"
        show(Route.Details("s4")); settle(2500)
        // Three new episodes in eight days, and the card history holds of another series or two: a pace, and so a day.
        assertTrue("${all()}", all().any { it.startsWith("3 seasons, 21 episodes, 17 hours left. At your pace, done by ") })
    }

    @Test fun aSeriesNeverStartedCountsAllOfIt() {
        val fresh = kotlinx.coroutines.runBlocking { graph.catalog.query(app.aurora.silo.CatalogQuery(type = "series")).items }.first { it.userState?.watchedCount == null && it.progress == null && !it.played && it.id != "s4" }
        show(Route.Details(fresh.id)); settle(2500)
        assertTrue("${fresh.id}: ${all()}", all().any { it.matches(Regex("(\\d+ seasons?, )?\\d+ episodes?, \\d+ (hours?|minutes) left\\..*")) })
    }

    @Test fun cardsPartWayThroughSayHowLongTheyStillRun() {
        show(Route.Main(Tab.Home)); settle(2500)
        keys(listOf(Key.DirectionDown), 1500)
        snap("058-left-home")
        val marks = all().filter { it.matches(Regex("(\\d+h \\d+m|\\d+ min) left")) }
        assertTrue("every card of Continue Watching that is part-way through: ${all()}", marks.size >= 2)
    }

    @Test fun theFilmsTabsCardsSayItToo() {
        show(Route.Main(Tab.Films)); settle(2500)
        keys(listOf(Key.DirectionDown), 1500)
        snap("058-left-films-tab")
        assertTrue("${all()}", all().any { it.matches(Regex("(\\d+h \\d+m|\\d+ min) left")) })
    }

    @Test fun turnedOffNothingIsSaid() {
        graph.settings.seriesTimeLeft = false
        show(Route.Details("s4")); settle(2500)
        assertFalse("${all()}", has("hours left"))
    }

    @Test fun turnedOffTheCardsAreAsTheyWere() {
        graph.settings.seriesTimeLeft = false
        show(Route.Main(Tab.Series)); settle(2500)
        keys(listOf(Key.DirectionDown), 1500)
        // The billboard over the rows still says it of the card in focus, as it always has: the cards themselves say nothing.
        assertTrue("${all()}", all().count { it.matches(Regex("(\\d+h \\d+m|\\d+ min) left")) } <= 1)
    }
}
