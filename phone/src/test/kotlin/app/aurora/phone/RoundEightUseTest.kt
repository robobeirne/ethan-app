package app.aurora.phone

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.unit.dp
import app.aurora.touch.PictureQuality
import app.aurora.touch.TouchTheme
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

/** Round eight in the app: shorter ways, Undo clear of what it is about, and words that are whole at any size. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class RoundEightUseBase(protected val device: String) {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Before fun fresh() = clearTheTable()
    @After fun away() = clearTheTable()

    protected fun words(t: String) = hasText(t, substring = true) or hasContentDescription(t, substring = true)
    protected fun shows(m: SemanticsMatcher) = rule.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    protected fun waitFor(t: String) = rule.orPicture(this) { rule.waitUntilAtLeastOneExists(words(t), 10_000) }
    protected fun gone(t: String) = rule.orPicture(this) { rule.waitUntil(8_000) { rule.waitForIdle(); !shows(words(t)) } }
    protected fun tap(m: SemanticsMatcher) { rule.onAllNodes(m and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }
    protected fun tap(t: String) = tap(hasText(t) or hasContentDescription(t))
    protected fun boxes(m: SemanticsMatcher): List<Rect> = rule.onAllNodes(m).fetchSemanticsNodes().map { it.boundsInRoot }
    protected fun snap(name: String) { rule.hung(); rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-eight-$name.png") }
    protected fun into() { waitFor("Try the demo library"); tap("Try the demo library"); waitFor("Alex"); tap("Alex"); waitFor("Continue watching") }
    /** Brings [m] into view in whichever list of the page holds it, once the page has it. */
    protected fun find(m: SemanticsMatcher) {
        val end = System.currentTimeMillis() + 10_000
        while (!shows(m) && System.currentTimeMillis() < end) {
            for (i in rule.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().indices) { if (shows(m)) return; runCatching { rule.onAllNodes(hasScrollToNodeAction())[i].performScrollToNode(m) }; rule.waitForIdle() }
            Thread.sleep(50); rule.mainClock.advanceTimeBy(100)
        }
    }
    protected fun settings(page: String) {
        rule.place("You", "Settings"); tap(words("Settings")); waitFor("Search settings")
        find(hasText(page)); waitFor(page)
        tap(hasText(page)); rule.waitForIdle()
    }

    /** The pill stands right above the bar, and the card whose menu was open is wholly over it. */
    @Test fun undoStandsClearOfTheRowThatChanged() {
        into()
        val dots = SemanticsMatcher("the dots of a card") { it.config.getOrNull(SemanticsProperties.ContentDescription)?.any { d -> d.startsWith("Options for") } == true }
        rule.waitUntilAtLeastOneExists(dots, 10_000); rule.waitForIdle()
        val stood = boxes(words("Resume") and hasClickAction()).first().top
        rule.onAllNodes(dots and hasClickAction()).onFirst().performClick(); rule.waitForIdle()
        waitFor("Remove from Continue watching"); tap("Remove from Continue watching"); waitFor("Undo"); rule.mainClock.advanceTimeBy(800); rule.waitForIdle(); snap("undo")
        val pill = boxes(hasText("Undo")).last()
        val row = boxes(dots).first()
        assertTrue("the line under the card ends over the pill: $row, $pill", row.bottom <= pill.top + 14 * rule.density.density)
        tap("Undo"); gone("Removed from Continue watching"); rule.mainClock.advanceTimeBy(800); rule.waitForIdle()
        // Measured at the button above the row: with one card more or fewer the cards change their size, and the line under them its height.
        assertEquals("and the page goes back", stood, boxes(words("Resume") and hasClickAction()).first().top, 2f)
    }

    /** A series' menu marks a season in one step and says as what; the whole series is there as well. */
    @Test fun aSeasonIsMarkedInOneStep() {
        into(); tap("Series"); waitFor("Genres"); tap("More info"); waitFor("Mark watched")
        find(words("Options for Season")); waitFor("Options for Season")
        tap(words("Options for Season")); waitFor("Mark season as watched"); waitFor("Mark the whole series as watched"); snap("season")
        tap("Mark the whole series as watched"); waitFor("Undo"); tap("Undo"); gone("Marked as watched")
    }

    /** Home's rows are hidden and moved here, with Undo. The row that changed nothing in this app is gone. */
    @Test fun homesRowsAreSetInTheApp() {
        into(); settings("Home screen"); waitFor("One row for"); find(words("Which rows Home shows")); tap(words("Which rows Home shows")); waitFor("Tap a row to hide it"); snap("home-rows")
        val first = rule.onAllNodes(SemanticsMatcher("a row") { it.config.getOrNull(SemanticsProperties.ContentDescription)?.any { d -> d.endsWith(", shown") } == true }).onFirst()
        val name = first.fetchSemanticsNode().config[SemanticsProperties.ContentDescription].first().removeSuffix(", shown")
        first.performSemanticsAction(SemanticsActions.OnClick); waitFor("$name, hidden"); tap("Close"); waitFor("Home rows changed"); find(words("1 hidden")); waitFor("1 hidden"); tap("Undo"); waitFor("All shown")
        gone("Home rows changed"); find(words("Genres, decades and more")); tap(words("Genres, decades and more")); waitFor("Add a row to Home"); snap("add-row")
        assertFalse(shows(words("Menu and card buttons")))
    }

    /** Alerts stopped by a slip come back with Undo. */
    @Test fun aSeriesIsMutedWithUndo() {
        into(); rule.place("You", "Settings"); tap(words("Notifications")); waitFor("Stop new-episode alerts for")
        val stop = hasContentDescription("Stop new-episode alerts for", substring = true)
        val before = boxes(stop).size
        rule.onAllNodes(stop and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); waitFor("No more new-episode alerts for"); waitFor("Turn alerts back on for")
        tap("Undo"); gone("Turn alerts back on for"); assertEquals(before, boxes(stop).size)
    }

    /** Series has the language filter Films has. */
    @Test fun seriesCanBeFilteredByLanguage() {
        into(); tap("Series"); waitFor("Genres"); tap("All series"); waitFor("Sort: ")
        if (device != "tablet") { waitFor("Filters"); snap("chips"); tap("Filters") } else if (shows(hasText("English") and hasClickAction())) tap("English") else tap("Language")
        waitFor("All languages")
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneRoundEightUseTest : RoundEightUseBase("phone") {
    /** The big picture shows both ways on: its page and My List. What is saved has a door at the top. */
    @Test fun thePictureHasItsTwoButtonsAndMyListADoor() {
        into(); waitFor("About "); snap("home")
        val play = boxes(hasText("Resume") and hasClickAction()).first(); val about = boxes(hasContentDescription("About ", substring = true) and hasClickAction()).first()
        assertTrue("beside Play: $play $about", about.left > play.right && kotlin.math.abs(about.center.y - play.center.y) < 4)
        if (shows(hasContentDescription("Add to My List") and hasClickAction())) { tap("Add to My List"); waitFor("Added to My List") }
        rule.waitUntil(8_000) { rule.waitForIdle(); shows(hasContentDescription("My List") and hasClickAction()) }; snap("doors")
        tap(hasContentDescription("My List")); waitFor("Sort: Order added")
    }

    @Test fun theCommonestFiltersStandBesideTheOthers() {
        into(); tap("Films"); waitFor("Genres"); tap("All films"); waitFor("Sort: ")
        waitFor("Filters"); assertTrue(shows(hasText("Genre") and hasClickAction()))
        val line = boxes((hasText("Filters") or hasText("Genre")) and hasClickAction()); assertEquals("one line", line.first().top, line.last().top, 1f)
        val right = rule.onAllNodes(isRoot()).onFirst().fetchSemanticsNode().boundsInRoot.right
        assertTrue("none is cut", line.all { it.right <= right })
    }
}

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletRoundEightUseTest : RoundEightUseBase("tablet")

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34], fontScale = 1.6f)
class LargeRoundEightUseTest : RoundEightUseBase("large") {
    /** What is left of a film is why its card is there: large letters take a second line for it. */
    @Test fun noWordsAreCutAtLargeText() {
        into(); rule.waitForIdle(); snap("home")
        val cut = rule.onAllNodesWithText(" left", substring = true, useUnmergedTree = true).fetchSemanticsNodes().filter { n ->
            val l = mutableListOf<androidx.compose.ui.text.TextLayoutResult>(); n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(l); l.any { it.hasVisualOverflow } }
        assertTrue("cut: ${cut.map { it.config[SemanticsProperties.Text] }}", cut.isEmpty())
    }
}

/** Round eight in the player: one switch for subtitles, their languages first, and a size kept for this title. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp-port-xhdpi", sdk = [34])
class RoundEightPlayerTest {
    @get:Rule val rule = createComposeRule()
    private var on by mutableStateOf("English")
    private fun subs() = listOf("Off", "English", "French").map { w -> TrackChoice(w, on == w) { on = w } }
    private fun snap(name: String) { rule.hung(); rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/small-eight-$name.png") }
    private fun panel(p: ChromePanel, desk: PlayerDesk) = rule.setContent { TouchTheme(stage = true) { Box(Modifier.fillMaxSize()) {
        PlayerPanels(p, ChromeState(title = "Night Signal"), ChromeActions(), {}, listOf("English · 5.1", "French", "German").map { TrackChoice(it, it == "French") {} }, subs(), desk, 203.dp)
    } } }

    @Test fun oneSwitchAndTheLanguagesUnderIt() {
        LastSubtitles.forget(); PanelFrom.sound = false; panel(ChromePanel.Tracks, PlayerDesk()); snap("tracks")
        rule.onNodeWithContentDescription("Subtitles: Off").assertDoesNotExist()
        val language = rule.onNodeWithContentDescription("Subtitles: French").getUnclippedBoundsInRoot()
        assertTrue("the languages stand in view", language.bottom <= 640.dp)
        val switch = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState)).onFirst()
        switch.performClick(); assertEquals("Off", on); switch.performClick(); assertEquals("English", on)
        // The sound is the other part of the sheet, one tap away and in view without a scroll.
        rule.onNodeWithContentDescription("Sound").performClick(); snap("tracks-sound")
        assertTrue("so does the sound", rule.onNodeWithContentDescription("Sound: German").getUnclippedBoundsInRoot().bottom <= 640.dp)
        PanelFrom.sound = false
    }

    @Test fun aSizeIsForThisTitleUnlessKeptForAll() {
        var all: Boolean? = null
        val sizes = listOf(PictureQuality.Choice("auto", "Auto", null, false), PictureQuality.Choice("720p", "720p", "4 Mbps", true))
        var picked by mutableStateOf(false)
        rule.setContent { TouchTheme(stage = true) { Box(Modifier.fillMaxSize()) {
            QualityPanel(QualityDesk("720p", "4 Mbps", sizes, forAll = false.takeIf { picked }, setForAll = { all = it }, what = "series"), wide = false) {}
        } } }
        rule.onNodeWithText("What you pick is kept for this series.").assertExists()
        picked = true; rule.waitForIdle(); snap("quality")
        rule.onNodeWithText("Keep for all").performScrollTo().performClick(); assertEquals(true, all)
    }
}
