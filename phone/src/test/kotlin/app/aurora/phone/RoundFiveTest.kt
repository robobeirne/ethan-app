package app.aurora.phone

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import app.aurora.touch.clearTheTable
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The fifth round: pages that fill themselves, rows that end whole, and a finger that is never made to wait. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class RoundFiveBase(protected val device: String) {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    // The demo library's history is written in December 2026: the year's pages are read on a day of that month.
    @Before fun fresh() { app.aurora.silo.Day.set = kotlinx.datetime.LocalDate(2026, 12, 9); clearTheTable() }
    @After fun away() { clearTheTable(); app.aurora.silo.Day.set = null }

    protected fun words(t: String) = hasText(t, substring = true) or hasContentDescription(t, substring = true)
    protected fun shows(m: SemanticsMatcher) = rule.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    protected fun waitFor(m: SemanticsMatcher) = rule.orPicture(this) { rule.waitUntilAtLeastOneExists(m, 10_000) }
    protected fun waitFor(t: String) = waitFor(words(t))
    protected fun tap(m: SemanticsMatcher) { rule.onAllNodes(m and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }
    protected fun tap(t: String) = tap(hasText(t) or hasContentDescription(t))
    protected fun box(m: SemanticsMatcher): Rect = rule.onAllNodes(m).onFirst().fetchSemanticsNode().boundsInRoot
    protected val window: Rect get() = rule.onAllNodes(isRoot()).onFirst().fetchSemanticsNode().boundsInRoot
    protected val dp get() = rule.activity.resources.displayMetrics.density
    protected fun snap(name: String) { rule.hung(); rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-five-$name.png") }
    protected fun into(who: String = "Alex", then: String = "Continue watching") { waitFor("Try the demo library"); tap("Try the demo library"); waitFor(who); tap(who); waitFor(then) }
    protected fun lounge(name: String) {
        if (device != "tablet") { rule.place("You", "Switch profile"); tap(words("The Lounge")) } else rule.place("Lounge", "Tonight")
        waitFor("Movie Night"); tap(hasContentDescription(name, substring = true))
    }
    private val card = SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick) and hasClickAction()

    /** The page goes back over its spring; what is seen coming takes the first tap, and does not lose it to the page that leaves. */
    @Test fun aTapDuringTheWayBackIsTaken() {
        into(); tap("More info"); waitFor("Rate")
        val home = hasContentDescription("Ninefold", substring = true) and card
        rule.mainClock.autoAdvance = false
        rule.onAllNodes(hasContentDescription("Back") and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle(); rule.mainClock.advanceTimeBy(140); rule.waitForIdle()
        val at = box(home).center
        rule.onAllNodes(isRoot()).onFirst().performTouchInput { down(at) }
        rule.waitForIdle(); rule.mainClock.advanceTimeBy(48); rule.waitForIdle()
        rule.onAllNodes(isRoot()).onFirst().performTouchInput { up() }
        rule.mainClock.advanceTimeBy(100); rule.mainClock.autoAdvance = true
        rule.mainClock.advanceTimeBy(2_000); rule.waitForIdle()
        waitFor("Rate"); snap("way-back")
        assertTrue("the film that was tapped is open", shows(words("Nine strangers wake")))
    }

    @Test fun postersKeepTheirSizeBesideTheLetters() {
        into(); tap("Films"); waitFor("Genres"); tap("All films"); waitFor("Sort: Added to server"); waitFor(card)
        val before = box(card).width
        tap("Sort: Added to server"); waitFor("Sort by"); tap(words("A to Z")); waitFor(hasContentDescription("Jump to a letter")); waitFor(card)
        // The letters have a lane of 28 dp: beyond the margin that is 12 dp, which the posters of a line give up together.
        assertEquals("one size with the letters and without", before, box(card).width, with(rule.density) { 4.dp.toPx() } + 1f)
        snap("letters")
    }

    /** Nothing on the lines over the grid is cut at the edge of the window. */
    @Test fun tabsAndFiltersStandWhole() {
        into(); tap("Films"); waitFor("Genres"); tap("All films"); waitFor("Sort: Added to server")
        val foot = box(card).top
        val cut = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().filter { it.boundsInRoot.top < foot && it.boundsInRoot.bottom > 0 }.filter { it.boundsInWindow.width < it.size.width - 1 }
        assertTrue("cut: " + cut.map { it.config.getOrNull(SemanticsProperties.ContentDescription) }, cut.isEmpty())
        rule.part("Best of"); waitFor("IMDb"); snap("tabs")
        rule.part("Sagas"); waitFor("on your server"); snap("sagas")
    }

    @Test fun movieNightIsTwoHalvesOfOnePicture() {
        into(); lounge("Movie Night"); val half = hasContentDescription("Pick as the winner", substring = true); waitFor(half)
        val (a, b) = rule.onAllNodes(half).fetchSemanticsNodes().map { it.boundsInRoot }.sortedBy { it.left }
        assertEquals("they meet", a.right, b.left, 1f); assertEquals(a.top, b.top, 1f); assertEquals(a.width, b.width, 1f)
        snap("movie-night")
        tap(half); waitFor("match 2 of 4")
    }

    @Test fun theYearOpensOnItsFilms() {
        into(); lounge("Your 20"); waitFor("so far"); snap("year")
        val year = app.aurora.silo.today().year.toString()
        assertTrue("the year stands once", rule.onAllNodes(hasText(year)).fetchSemanticsNodes().size <= 1)
        tap("Next"); waitFor("watched"); snap("year-numbers")
    }

    @Test fun youHasTwoPicturesAndQuietLines() {
        into(); rule.place("You", "Switch profile"); waitFor("History"); snap("you")
        val list = box(hasContentDescription("My List.", substring = true) and hasClickAction()); val history = box(hasContentDescription("History and hidden.", substring = true) and hasClickAction()); val lounge = box(hasContentDescription("The Lounge.", substring = true) and hasClickAction())
        assertEquals(list.top, history.top, 1f); assertTrue("the two are the largest", list.height > lounge.height * 1.5f)
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneRoundFiveTest : RoundFiveBase("phone") {
    @Test fun filtersStandInOneSheet() {
        into(); tap("Films"); waitFor("Genres"); tap("All films"); waitFor("Filters"); tap("Filters"); waitFor("Decade"); waitFor("Drama"); snap("filters")
        tap("Drama"); waitFor(hasText("Show ", substring = true) and hasText(" film", substring = true)); snap("filters-on"); tap(hasText("Show ", substring = true))
        waitFor("Filters, 1 on"); waitFor("Take off Drama"); snap("filtered"); tap("Clear filters"); rule.waitUntil(8_000) { rule.waitForIdle(); !shows(words("Take off Drama")) }
    }
}

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletRoundFiveTest : RoundFiveBase("tablet") {
    /** A list opened without a finger, by a key or a screen reader, still stands in the page and not at its foot. */
    @Test fun aListStandsWhereItWasAskedFor() {
        into(); tap("Films"); waitFor("Genres"); tap("All films"); waitFor("Sort: Added to server"); tap("Sort: Added to server"); waitFor("Sort by"); snap("list")
        assertTrue(rule.onAllNodes(hasText("Sort by")).onFirst().fetchSemanticsNode().boundsInWindow.top < window.height * 0.6f)
    }
}

@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "w891dp-h411dp-land-xhdpi", sdk = [34])
class LowRoundFiveTest : RoundFiveBase("low") {
    @Test fun theFirstRowStandsWhole() {
        into(); snap("home")
        val card = box(hasContentDescription("Ninefold", substring = true) and hasClickAction())
        assertTrue("the card ends at ${card.bottom}, the window at ${window.bottom}", card.bottom <= window.bottom && card.height / dp > 120f)
        val play = box(hasText("Resume") and hasClickAction()); assertTrue(play.top >= 0f && play.bottom < card.top)
    }
}
