package app.aurora.phone

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import app.aurora.touch.clearTheTable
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

/** The seventh round, on the pages beside Home and the title page: one picture, one title, one action. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class RoundSevenPagesBase(protected val device: String) {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    // The demo library's history is written in December 2026: the year's pages are read on a day of that month.
    @Before fun fresh() { app.aurora.silo.Day.set = kotlinx.datetime.LocalDate(2026, 12, 9); clearTheTable() }
    @After fun away() { clearTheTable(); app.aurora.silo.Day.set = null }

    protected fun words(t: String) = hasText(t, substring = true) or hasContentDescription(t, substring = true)
    protected fun shows(m: SemanticsMatcher) = rule.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    protected fun waitFor(m: SemanticsMatcher) = rule.orPicture(this) { rule.waitUntilAtLeastOneExists(m, 10_000) }
    protected fun waitFor(t: String) = waitFor(words(t))
    protected fun gone(t: String) = rule.orPicture(this) { rule.waitUntil(8_000) { rule.waitForIdle(); !shows(words(t)) } }
    protected fun tap(m: SemanticsMatcher) { rule.onAllNodes(m and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }
    protected fun tap(t: String) = tap(hasText(t) or hasContentDescription(t))
    protected fun boxes(m: SemanticsMatcher): List<Rect> = rule.onAllNodes(m).fetchSemanticsNodes().map { it.boundsInRoot }
    protected fun box(m: SemanticsMatcher): Rect = boxes(m).first()
    protected val window: Rect get() = box(isRoot())
    protected val dp get() = rule.activity.resources.displayMetrics.density
    protected fun find(m: SemanticsMatcher) { runCatching { rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(m) }; rule.waitForIdle() }
    protected fun shot(name: String) = rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-seven-$name.png")
    protected fun snap(name: String) { rule.hung(); shot(name) }
    protected fun into(who: String = "Alex", then: String = "Continue watching") { waitFor("Try the demo library"); tap("Try the demo library"); waitFor(who); tap(who); waitFor(then) }
    protected fun toYou() = rule.place("You", "Switch profile")
    protected fun lounge(name: String) {
        if (device != "tablet") { toYou(); tap(words("The Lounge")) } else rule.place("Lounge", "Tonight")
        waitFor("Movie Night"); tap(hasContentDescription(name, substring = true))
    }
    protected val half = hasContentDescription("Pick as the winner", substring = true)
    private val next = hasContentDescription("Next: ", substring = true) and hasClickAction()

    /** The next arrival is the page's one large thing; the rest follow by day, and it is not said twice. */
    @Test fun comingUpOpensOnItsNextTitle() {
        into(); toYou(); tap(words("Coming up")); waitFor("Shows you watch"); tap("Everything"); waitFor(next); snap("coming-up")
        val lead = box(next)
        assertTrue("the next one is large: $lead in $window", lead.height > window.height * (if (device == "low") 0.4f else 0.27f) && lead.width > window.width * 0.4f)
        assertTrue(shows(hasText("Details")))
        // The agenda starts at its own top, with the day after the lead.
        if (device == "tablet" || device == "low") assertTrue("the first day stands", shows(words("The Understudy")))
        tap(next); waitFor("Rate"); gone("Shows you watch")
    }

    /** Badges: the nearest one leads, and every tile after it is of one size. */
    @Test fun badgesAreOneEvenSet() {
        into(); lounge("Badges"); waitFor("earned"); waitFor("Nearly yours"); snap("badges")
        val cell = SemanticsMatcher("a badge's tile") { n -> n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription)?.any { Regex(".+, (earned|not yet earned|\\d+ of \\d+)\\. .*").matches(it) } == true }
        val sizes = rule.onAllNodes(cell and hasClickAction()).fetchSemanticsNodes().map { it.size }
        assertTrue("the set shows: ${sizes.size}", sizes.size >= 14)
        assertTrue("one height: $sizes", sizes.maxOf { it.height } - sizes.minOf { it.height } <= 1)
        assertTrue("one width: $sizes", sizes.maxOf { it.width } - sizes.minOf { it.width } <= 1)
    }

    /** Every page of the year says one thing, and its figure runs across the page. */
    @Test fun theYearSaysOneThingToAPage() {
        into(); lounge("Your 20"); waitFor("so far")
        val seen = LinkedHashSet<String>()
        for (i in 0 until 14) {
            val said = SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.LiveRegion)
            val figure = rule.onAllNodes(said).fetchSemanticsNodes().mapNotNull { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription)?.joinToString() }
            seen += figure.joinToString("|"); snap("year-$i")
            if (!shows(hasText("Next") and hasClickAction()) && !shows(hasContentDescription("Next") and hasClickAction())) break
            tap("Next"); rule.waitForIdle()
        }
        assertTrue("pages: ${seen.size}", seen.size >= 6)
        assertFalse("no page of small figures is left", shows(words("The numbers")))
    }

    /** The page's name says both halves of it, on its door and at its head. */
    @Test fun historyAndHiddenIsOnePlace() {
        into(); toYou(); find(words("History and hidden")); snap("you"); tap(words("History and hidden")); waitFor("Not interested"); waitFor("History and hidden"); waitFor("Watched"); snap("history")
        tap("Not interested"); waitFor("Nothing marked Not interested")
    }

    /** Kids mode: under its own name, first on its page, and found by the words a parent types. */
    @Test fun kidsModeIsFoundByTheWordsOfAParent() {
        into(); toYou(); find(hasText("Settings")); tap(hasText("Settings")); waitFor("Search settings")
        val field = { rule.onAllNodes(hasSetTextAction()).onFirst() }
        for (w in listOf("child", "children", "lock")) {
            field().performTextClearance(); field().performTextInput(w); rule.waitForIdle()
            waitFor(hasText("Kids mode") and hasClickAction())
        }
        field().performTextClearance(); rule.waitForIdle()
        find(hasText("Profiles and kids")); waitFor("Profiles and kids"); snap("settings")
        find(hasText("Kids mode") and hasClickAction()); tap(hasText("Kids mode")); waitFor("Grown-ups"); snap("settings-kids")
        // The switch says who it is for; it stands over the lock and the limits.
        assertTrue("the switch comes first", box(hasText("A Home made for a child", substring = true)).top < box(hasText("Four digits open", substring = true)).top)
    }

    /** The saga cards: a picture that reads, the name in the page's ink. A look at each. */
    @Test fun sagasAndCategoriesStandInOneHand() {
        into(); tap("Films"); waitFor("Genres"); rule.part("Sagas"); waitFor("on your server"); snap("sagas")
        rule.place("Films", "Genres"); find(hasText("More ways in")); snap("strips")
        tap("Categories"); waitFor("Libraries"); snap("categories"); find(hasText("Awards", substring = true)); snap("categories-foot")
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneRoundSevenPagesTest : RoundSevenPagesBase("phone") {
    /** The winner pushes the line across the other one; the next two are not there before that is done. */
    @Test fun theWinnerPushesTheSlantAcross() {
        into(); lounge("Movie Night"); waitFor(half); snap("movie-night")
        rule.mainClock.autoAdvance = false
        rule.onAllNodes(half).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        rule.mainClock.advanceTimeBy(32); rule.waitForIdle()
        for (ms in listOf(100, 300)) { rule.mainClock.advanceTimeBy(100L.coerceAtLeast(ms - 100L)); rule.waitForIdle(); shot("movie-night-push-$ms") }
        assertFalse("the pick waits for the push", shows(words("match 2 of 4")))
        rule.mainClock.advanceTimeBy(380); rule.waitForIdle(); shot("movie-night-close")
        rule.mainClock.autoAdvance = true; rule.waitForIdle()
        waitFor("match 2 of 4"); snap("movie-night-next")
        val (a, b) = boxes(half).sortedBy { it.left }
        assertEquals("they meet again", a.right, b.left, 1f); assertEquals(a.width, b.width, 1f)
        repeat(6) { waitFor(half); tap(half) }
        waitFor("Tonight’s winner"); snap("movie-night-winner")
    }

    /** A tap while the winner still pushes is not lost: its pick stands and the next two are there within a few frames. It picks none of them. */
    @Test fun aSecondTapBringsTheNextTwoAtOnce() {
        into(); lounge("Movie Night"); waitFor(half); rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.onAllNodes(half).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        rule.mainClock.advanceTimeBy(96); rule.waitForIdle(); assertFalse(shows(words("match 2 of 4")))
        rule.onAllNodes(half).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        repeat(3) { rule.mainClock.advanceTimeBy(16); rule.waitForIdle() }
        assertTrue("the next two are there", shows(words("match 2 of 4")))
        val (a, b) = boxes(half).sortedBy { it.left }; assertEquals("and they have met", a.right, b.left, 1f)
        rule.mainClock.autoAdvance = true; rule.waitForIdle(); assertTrue("neither is picked yet", shows(words("match 2 of 4")))
    }

    /** With less movement asked for, the pick is done at once. */
    @Test fun withoutMovementThePickIsDoneAtOnce() {
        android.provider.Settings.Global.putFloat(rule.activity.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        rule.activityRule.scenario.recreate()
        into(); lounge("Movie Night"); waitFor(half)
        rule.mainClock.autoAdvance = false
        rule.onAllNodes(half).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        // The word reaches the page, which then has a few frames: a push takes twenty times as long.
        rule.waitForIdle(); rule.mainClock.advanceTimeBy(48); rule.waitForIdle(); rule.mainClock.advanceTimeBy(32); rule.waitForIdle()
        assertTrue(shows(words("match 2 of 4")))
    }

    /** The two actions of the request sheet are of one width, side by side on one line where both fit. */
    @Test fun theRequestSheetLinesUp() {
        into(); tap("Search"); waitFor("Top picks for you"); rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("salt"); waitFor("Not on your server")
        tap(hasContentDescription("Salt Flats, On its way", substring = true)); waitFor("Cancel request"); snap("request-sheet")
        val a = box(hasText("Cancel request") and hasClickAction()); val b = box((hasText("Add to My List") or hasText("On My List")) and hasClickAction())
        assertEquals(a.width, b.width, 2f)
        assertTrue("on one line, or one under the other at one edge: $a $b", kotlin.math.abs(a.top - b.top) < 2f || kotlin.math.abs(a.left - b.left) < 2f)
    }
}

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletRoundSevenPagesTest : RoundSevenPagesBase("tablet") {
    /** A small cast fills its line: the faces are larger than a phone's. */
    @Test fun aSmallCastFillsItsLine() {
        into(); tap("More info"); waitFor("Rate"); find(hasText("Cast and crew")); if (shows(hasText("Cast and crew") and hasClickAction())) tap("Cast and crew"); snap("cast")
        assertTrue(box(hasClickAction() and hasContentDescription(" as ", substring = true)).width / dp > 100f)
    }
    @Test fun movieNightOnATablet() { into(); lounge("Movie Night"); waitFor(half); snap("movie-night"); repeat(7) { waitFor(half); tap(half) }; waitFor("Tonight’s winner"); snap("movie-night-winner") }
}

@Config(qualifiers = "w891dp-h411dp-land-xhdpi", sdk = [34])
class LowRoundSevenPagesTest : RoundSevenPagesBase("low")

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34], fontScale = 1.6f)
class LargeRoundSevenPagesTest : RoundSevenPagesBase("large") {
    /** Large letters: the doors of You are plain lines, and Settings is among the first of them. */
    @Test fun youIsAPlainList() {
        into(); toYou(); waitFor("History and hidden"); rule.waitForIdle()
        val doors = boxes(hasClickAction() and (hasContentDescription("My List.", substring = true) or hasContentDescription("History and hidden.", substring = true)))
        assertTrue("both are lines across the page: $doors", doors.size == 2 && doors.all { it.width > window.width * 0.8f } && doors[1].top >= doors[0].bottom - 1)
        val places = boxes(hasClickAction() and (hasContentDescription("Settings.", substring = true) or hasContentDescription("The Lounge.", substring = true)))
        assertTrue("Settings comes before the places to go", places.isNotEmpty() && box(hasContentDescription("Settings.", substring = true)).top < (boxes(hasContentDescription("The Lounge.", substring = true)).firstOrNull()?.top ?: Float.MAX_VALUE))
    }

    /** Large letters: every part of Films stands on the scrolling line, none behind More. */
    @Test fun partsOfFilmsScroll() {
        into(); tap("Films"); waitFor("All films"); rule.waitForIdle()
        assertFalse("nothing hides behind More", shows(hasContentDescription("More") and SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab)))
        snap("films")
    }

    /** Large letters: a result is a row, its poster at the left and its words beside it at full length. */
    @Test fun resultsAreRows() {
        into(); tap("Search"); waitFor("Top picks for you")
        rule.onNode(hasText("Titles, people, genres")).performTextInput("salt"); waitFor("Titles"); rule.waitForIdle()
        find(hasText("Salt & Static"))
        val name = box(hasText("Salt & Static")); snap("results")
        assertTrue("the name stands beside the poster: $name in $window", name.left > window.width * 0.25f)
    }
}
