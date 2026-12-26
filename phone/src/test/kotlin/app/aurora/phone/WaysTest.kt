package app.aurora.phone

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import app.aurora.touch.KidsMode
import app.aurora.touch.SettingsPages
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

/** The ways through the app that a phone lacked: the menu on every card, Undo, Back, Kids mode, Simple mode, the settings search. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class WaysBase(private val device: String) {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Before fun fresh() = app.aurora.touch.clearTheTable()
    @After fun away() = app.aurora.touch.clearTheTable()

    private fun words(t: String) = hasText(t, substring = true) or hasContentDescription(t, substring = true)
    private fun waitFor(t: String) = rule.orPicture(this) { rule.waitUntilAtLeastOneExists(words(t), 10_000) }
    private fun waitGone(t: String) = rule.waitUntil(10_000) { rule.onAllNodes(words(t)).fetchSemanticsNodes().isEmpty() }
    private fun shows(m: SemanticsMatcher) = rule.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    private fun tap(m: SemanticsMatcher) { rule.onAllNodes(m and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }
    private fun tap(t: String) = tap(hasText(t) or hasContentDescription(t))
    /** Brings [t] into the page's list. */
    private fun find(t: String) { if (!shows(hasText(t))) rule.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(words(t)); rule.waitForIdle() }
    private fun snap(name: String) {
        rule.waitForIdle()
        repeat(3) { Thread.sleep(120); rule.mainClock.advanceTimeBy(400); rule.waitForIdle() }
        rule.hung()
        rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-ways-$name.png")
    }
    private fun into(who: String = "Alex", then: String = "Continue watching") {
        waitFor("Try the demo library"); tap("Try the demo library")
        waitFor(who); tap(who); waitFor(then)
    }
    /** Presses [m] on the page itself: a tablet's rail holds some of the same places at the left. */
    private fun onThePage(m: SemanticsMatcher) {
        val all = rule.onAllNodes(m and hasClickAction()); val at = all.fetchSemanticsNodes().map { it.boundsInRoot.left }
        all[at.indexOf(at.max())].performSemanticsAction(SemanticsActions.OnClick)
    }
    private fun toYou() = rule.place("You", "Switch profile")
    private fun settings(page: String) {
        toYou(); find("Settings"); tap(hasText("Settings")); waitFor("Search settings")
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText(page) and hasClickAction()); rule.waitForIdle(); tap(hasText(page))
    }
    private fun digits(s: String) = s.forEach { tap(hasContentDescription(it.toString())) }
    private fun textOf(part: String): String = rule.onAllNodes(hasText(part, substring = true)).onFirst().fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }

    @Test fun aHeldCardOpensItsMenu() {
        into()
        // The film of the big picture stands there alone; the first card of the row is the one before it.
        val dots = SemanticsMatcher("the dots of a card") { it.config.getOrElseNullable(SemanticsProperties.ContentDescription) { null }?.any { d -> d.startsWith("Options for") } == true }
        rule.waitUntilAtLeastOneExists(dots, 10_000)
        val name = rule.onAllNodes(dots).onFirst().fetchSemanticsNode().config[SemanticsProperties.ContentDescription].first().removePrefix("Options for ")
        rule.onAllNodes(hasContentDescription(name, substring = true) and hasClickAction() and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)).onFirst().performSemanticsAction(SemanticsActions.OnLongClick)
        waitFor("Details")
        snap("menu")
        for (w in listOf("Resume", "Start again", "Mark as watched", "Not interested", "Details")) assertTrue(w, shows(hasContentDescription(w, substring = true)))
        assertTrue("My List", shows(words("My List")))
        tap(hasText("Details"))
        waitFor("Rate")
    }

    @Test fun theDotsTakeATitleOutOfContinueWatchingAndUndoBringsItBack() {
        into()
        val dots = SemanticsMatcher("the dots of a card") { it.config.getOrElseNullable(SemanticsProperties.ContentDescription) { null }?.any { d -> d.startsWith("Options for") } == true }
        rule.waitUntilAtLeastOneExists(dots, 10_000)
        val name = rule.onAllNodes(dots).onFirst().fetchSemanticsNode().config[SemanticsProperties.ContentDescription].first()
        fun left() = shows(hasContentDescription(name))
        rule.onAllNodes(hasContentDescription(name) and hasClickAction()).onFirst().performClick(); rule.waitForIdle()
        waitFor("Remove from Continue watching")
        tap(hasText("Remove from Continue watching"))
        waitFor("Undo")
        rule.waitUntil(5_000) { rule.waitForIdle(); !left() }
        snap("undo")
        val notice = rule.onAllNodes(hasText("Undo")).onFirst().fetchSemanticsNode().boundsInRoot
        // It stands low, near the thumb, over the bar and clear of it, and never on what is at the top of the page.
        val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue("the notice $notice stands in the lower quarter", notice.top > root.height * 0.75f)
        rule.onAllNodes((hasText("Films") or hasContentDescription("Films")) and hasClickAction()).onFirst().fetchSemanticsNode().boundsInRoot.let { bar ->
            assertFalse("the notice $notice covers the bar $bar", device == "phone" && notice.bottom > bar.top)
        }
        waitFor("Undo"); tap("Undo")
        rule.waitUntil(5_000) { rule.waitForIdle(); left() }
    }

    @Test fun backFromMyListLandsWhereItWasOpened() {
        into(); toYou()
        for (place in listOf("My List", "International", "Kids", "The Lounge", "Settings")) {
            if (!shows(hasText(place) and hasClickAction())) find(place)
            onThePage(hasText(place) or hasContentDescription(place))
            rule.waitForIdle(); rule.mainClock.advanceTimeBy(800); rule.waitForIdle()
            waitGone("Switch profile")
            rule.waitUntilAtLeastOneExists(hasContentDescription("Back"), 10_000)
            tap("Back")
            waitFor("Switch profile")
            assertFalse("$place: Back went Home", shows(hasContentDescription("Play Meridian")))
        }
    }

    @Test fun searchOpensOnGenresAndClearsWhatWasSearched() {
        into(); tap("Search")
        waitFor("Browse by genre")
        rule.mainClock.advanceTimeBy(800)
        rule.onAllNodes(hasText("Browse by genre")).onFirst().fetchSemanticsNode().let { assertTrue("the genres stand on the first screen", it.boundsInRoot.top > 0 && it.boundsInRoot.height > 0) }
        snap("search")
        val field = rule.onAllNodes(hasSetTextAction()).onFirst()
        field.performTextInput("ninefold"); waitFor("Titles")
        field.performSemanticsAction(SemanticsActions.OnImeAction)
        field.performTextClearance()
        waitFor("Recent searches")
        snap("search-recent")
        tap("Clear recent searches"); waitGone("Clear recent searches")
        waitFor("Undo"); tap("Undo"); waitFor("Recent searches")
        tap("Clear recent searches"); waitGone("Clear recent searches")
    }

    /** A page with nothing on it says why, and what to do. */
    @Test fun emptyPagesSayWhatToDo() {
        into(); tap("Search"); waitFor("Browse by genre")
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("qqzx"); waitFor("on your server"); snap("empty-search")
        toYou(); find("My List"); onThePage(hasText("My List", substring = true)); waitFor("Collections")
        tap("Collections"); rule.mainClock.advanceTimeBy(800); snap("collections")
        // What was watched and what was hidden stand together, on one page with both in its name.
        toYou(); find("History and hidden"); tap(hasText("History and hidden", substring = true)); waitFor("Not interested")
        rule.mainClock.advanceTimeBy(800); snap("watched")
        tap("Not interested"); waitFor("Nothing marked Not interested"); rule.mainClock.advanceTimeBy(800); snap("empty-hidden")
    }

    @Test fun everySettingIsFoundByItsNameAndStandsOnItsPage() {
        into(); toYou(); find("Settings"); tap(hasText("Settings")); waitFor("Search settings")
        val field = { rule.onAllNodes(hasSetTextAction()).onFirst() }
        field().performTextInput("subtitles")
        waitFor("Subtitle size")
        snap("settings-search")
        // Pages the demo has nothing for, and words that differ there.
        val missing = ArrayList<String>()
        for (f in SettingsPages.finds) {
            if (f.page == "downloads" || f.title in listOf("Sign out", "Small window when you leave")) continue
            field().performTextClearance(); field().performTextInput(f.title); rule.waitForIdle()
            val line = hasText(f.title) and !hasSetTextAction()
            if (!shows(line)) { missing += "${f.title}: not found"; continue }
            // What is found is the setting itself; the page it lives on opens from its name above it.
            val page = hasText(SettingsPages.byId[f.page]!!.title) and hasClickAction() and !hasSetTextAction()
            if (!shows(page)) { missing += "${f.title}: no way to ${f.page}"; continue }
            // Kids mode and Simple mode carry the name of their page: the way to it is the first of the two, the setting stands under it.
            rule.onAllNodes(page).onFirst().performSemanticsAction(SemanticsActions.OnClick)
            rule.waitForIdle(); rule.mainClock.advanceTimeBy(700)
            val there = runCatching { rule.waitUntil(4_000) { rule.waitForIdle(); rule.onAllNodes(hasText(f.title, substring = true) and !hasSetTextAction()).fetchSemanticsNodes().size >= (if (device == "tablet") 2 else 1) } }.isSuccess
            if (!there) missing += "${f.title}: not on ${f.page}"
            if (device != "tablet") { tap("Back"); try { rule.waitUntilAtLeastOneExists(hasSetTextAction(), 10_000) } catch (e: Throwable) { throw AssertionError("no way back from ${f.page}, opened for ${f.title}", e) } }
        }
        assertEquals("settings the search promises and the pages lack", emptyList<String>(), missing)
    }

    @Test fun aChildGetsPagesOfTheirOwnAndASumKeepsTheDoor() {
        into("Kids", "Hi, Kids!")
        assertTrue(KidsMode.on)
        waitFor("Grown-ups")
        snap("kids-home")
        for (t in listOf("Home", "Films", "Series", "Search", "My List")) assertTrue(t, shows((hasText(t) or hasContentDescription(t)) and hasClickAction()))
        assertFalse("a child sees no You page", shows(hasContentDescription("You") and hasClickAction()))
        tap("Films"); waitFor("Cartoons"); rule.mainClock.advanceTimeBy(800)
        snap("kids-films")
        tap("Home"); waitFor("Hi, Kids!")
        tap("Grown-ups"); waitFor("What is")
        snap("kids-sum")
        digits("11"); waitFor("Not quite")
        assertFalse("a wrong answer opens nothing", shows(hasText("Switch profile")))
        val (a, b) = Regex("(\\d) × (\\d)").find(textOf(" × "))!!.destructured
        digits("${a.toInt() * b.toInt()}")
        // The demo is nobody's child: there the sum opens all of it. No PIN is offered from inside Kids mode, where a child might set it.
        waitFor("Switch profile"); waitFor("Settings"); waitFor("Leave the demo")
        assertFalse(shows(hasText("A PIN for grown-ups")))
        snap("kids-grown-ups")
        tap(hasText("Switch profile"))
        waitFor("Alex")
        tap("Alex"); waitFor("Continue watching")
        assertFalse("a grown-up's profile leaves Kids mode", KidsMode.on)
    }

    /** A PIN in place of the sum, and a rest for the pad after three wrong ones. */
    @Test fun aPinKeepsTheDoorAndThreeWrongOnesRestThePad() {
        val time = kotlin.time.TestTimeSource()
        rule.runOnUiThread { app.aurora.touch.Prefs.chooseGrownPin(app.aurora.touch.SimpleLock.hash("2468")) }
        try {
            into("Kids", "Hi, Kids!")
            app.aurora.touch.PadGuard.clock = time
            tap("Grown-ups"); waitFor("Enter the PIN"); waitFor("Forgot the PIN?")
            digits("1111"); waitFor("Wrong PIN"); digits("1111"); digits("1111")
            waitFor("Three wrong tries"); snap("kids-pin-rest")
            digits("2468")
            assertFalse("the right PIN waits its turn too", shows(hasText("Switch profile")))
            time += with(kotlin.time.Duration) { 31.seconds }
            rule.mainClock.advanceTimeBy(1_200); waitGone("Three wrong tries")
            digits("2468"); waitFor("Switch profile")
        } finally { rule.runOnUiThread { app.aurora.touch.Prefs.chooseGrownPin("") } }
    }

    @Test fun aGrownUpSetsTheLimitOfAChild() {
        into(); settings("Kids mode")
        waitFor("Age limit")
        snap("kids-settings")
        find("Kids"); assertTrue(shows(words("Age limit")))
    }

    @Test fun simpleModeAsksForAPinAndOpensOnThreeChoices() {
        into(); settings("Simple mode")
        rule.waitUntilAtLeastOneExists(hasText("Simple mode") and hasClickAction(), 10_000)
        rule.onAllNodes(hasText("Simple mode") and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick)
        waitFor("Choose a PIN"); digits("2468")
        waitFor("once more"); digits("2468")
        waitFor("Tap a picture to watch it.")
        rule.mainClock.advanceTimeBy(800)
        snap("simple")
        for (t in listOf("Continue", "Films", "Series")) assertTrue(t, shows(hasContentDescription(t) and hasClickAction()))
        find("Grown-ups"); tap("Grown-ups")
        waitFor("Enter the PIN"); digits("1111"); waitFor("Wrong PIN")
        digits("2468"); waitFor("Simple mode is off")
    }

    @Test fun aSeasonsQuestionHasACancelAndAnEpisodeAMenu() {
        into(); tap("Series"); waitFor("Genres")
        tap("All series"); rule.waitUntilAtLeastOneExists(hasContentDescription("Lowtide", substring = true) and hasClickAction(), 10_000)
        tap(hasContentDescription("Lowtide", substring = true))
        waitFor("Episodes")
        rule.mainClock.advanceTimeBy(800)
        snap("series")
        val more = SemanticsMatcher("the dots of an episode") { it.config.getOrElseNullable(SemanticsProperties.ContentDescription) { null }?.any { d -> d.startsWith("Options for") } == true }
        rule.onAllNodes(hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).onLast().performScrollToNode(more)
        rule.waitForIdle()
        snap("episodes")
        rule.onAllNodes(more).onLast().performSemanticsAction(SemanticsActions.OnClick)
        waitFor("Mark as")
        snap("episode-menu")
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneWaysTest : WaysBase("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletWaysTest : WaysBase("tablet")
