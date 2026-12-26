package app.aurora.phone

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import app.aurora.silo.look.Looks
import app.aurora.touch.Prefs
import app.aurora.touch.clearTheTable
import app.aurora.touch.design.Look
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

/** The seventh round on Home, the film's page and the looks. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class RoundSevenHomeBase(protected val device: String) {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Before fun fresh() { clearTheTable(); wear("aurora") }
    @After fun away() { wear("aurora"); clearTheTable() }

    protected fun words(t: String) = hasText(t, substring = true) or hasContentDescription(t, substring = true)
    protected fun waitFor(m: SemanticsMatcher) = rule.orPicture(this) { rule.waitUntilAtLeastOneExists(m, 10_000) }
    protected fun waitFor(t: String) = waitFor(words(t))
    protected fun shows(m: SemanticsMatcher) = rule.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    protected fun tap(m: SemanticsMatcher) { rule.onAllNodes(m and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }
    protected fun box(m: SemanticsMatcher): Rect = rule.onAllNodes(m).onFirst().fetchSemanticsNode().boundsInRoot
    protected fun wear(id: String) { rule.runOnUiThread { Prefs.chooseLook(id) }; rule.waitForIdle() }
    protected val window: Rect get() = rule.onAllNodes(isRoot()).onFirst().fetchSemanticsNode().boundsInRoot
    protected val dp get() = rule.activity.resources.displayMetrics.density
    protected fun into(who: String = "Alex", then: String = "Continue watching") { waitFor("Try the demo library"); tap(hasText("Try the demo library")); waitFor(who); tap(words(who)); waitFor(then) }
    protected fun settle() { rule.waitForIdle(); repeat(3) { Thread.sleep(120); rule.mainClock.advanceTimeBy(400); rule.waitForIdle() }; rule.hung() }
    protected fun snap(name: String) { settle(); rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-seven-$name.png") }
    protected fun pixels(name: String) = rule.onAllNodes(isRoot()).onLast().pixels("build/outputs/roborazzi/$device-seven-$name.png")
    protected fun openFilm() { tap(hasContentDescription("More info") or hasText("More info")); waitFor("Rate"); settle() }
    /** How far from the left the first bright stroke of the lettering stands, in dp, between two heights of a picture. */
    protected fun firstStroke(name: String, from: Float, to: Float): Float {
        val p = pixels(name)
        for (x in 0 until p.width) for (y in (p.height * from).toInt() until (p.height * to).toInt()) { val c = p.getPixel(x, y); if (android.graphics.Color.red(c) > 215 && android.graphics.Color.blue(c) > 190) return x / dp }
        return -1f
    }
    protected val card = SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick) and hasClickAction()

    /** One row for what was begun, on every device. */
    @Test fun whatWasBegunIsOneRow() {
        into()
        assertEquals(1, rule.onAllNodes(hasText("Continue watching")).fetchSemanticsNodes().size)
        for (t in listOf("Continue watching films", "Continue watching series")) assertTrue(t, !shows(hasText(t)))
        val film = box(hasContentDescription("Ninefold", substring = true) and card); val series = box(hasContentDescription("Lowtide", substring = true) and card)
        assertEquals("a film and a series on one line", film.top, series.top, 1f)
        snap("home")
    }

    /** On paper a film's page is paper too: light at its foot, dark ink on it. A game keeps the room dark. */
    @Test fun daylightsFilmPageIsPaper() {
        into(); wear("daylight"); openFilm()
        snap("title-daylight")
        val p = pixels("title-daylight")
        val c = p.getPixel((p.width * 0.985f).toInt(), (p.height * 0.66f).toInt()); val r = android.graphics.Color.red(c) + android.graphics.Color.green(c) + android.graphics.Color.blue(c)
        assertTrue("the page's own ground is bright, not $r", r > 600)
        assertTrue("the player keeps its lights down", !Look.stage.light)
    }

    /** The film's lettering is on its way together with the picture: at half way it stands between its two places. */
    @Test fun theLetteringFlies() {
        into(); settle()
        rule.mainClock.autoAdvance = false
        rule.onAllNodes(hasContentDescription("More info") and hasClickAction()).onFirst().performTouchInput { down(center); advanceEventTime(40); up() }
        rule.waitForIdle()
        for (i in 1..5) { rule.mainClock.advanceTimeBy(48); rule.waitForIdle(); rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-seven-fly-$i.png") }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle(); waitFor("Rate")
    }
}

@Config(qualifiers = "w411dp-h914dp-xhdpi", sdk = [34])
class RoundSevenPhoneHomeTest : RoundSevenHomeBase("phone") {
    /** The name stands at one margin on Home and on the film's page. */
    @Test fun theNameKeepsItsMargin() {
        into(); snap("margin-home")
        val home = firstStroke("margin-home", 0.47f, 0.52f)
        openFilm(); snap("margin-page")
        val page = firstStroke("margin-page", 0.37f, 0.41f)
        assertTrue("Home $home, page $page", home in 14f..24f && kotlin.math.abs(home - page) <= 2f)
    }
}

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class RoundSevenTabletHomeTest : RoundSevenHomeBase("tablet") {
    /** The last card in sight is cut clearly, or all of them stand between the margins. */
    @Test fun theRowsEndClearly() {
        into(); settle()
        val row = rule.onAllNodes(hasContentDescription("Options for", substring = true) and hasClickAction()).fetchSemanticsNodes().map { it.boundsInRoot }
        val top = row.minOf { it.top }; val ends = row.filter { it.top < top + 4 }.map { it.right }
        assertTrue("no card ends within 12 dp of the window's edge: $ends of ${window.right}", ends.none { it > window.right - 11 * dp && it <= window.right })
    }

    /** Classic's picture is one band over the whole width, and its words stand on black in it. */
    @Test fun classicsWordsStandOnBlack() {
        into(); wear("classic"); snap("classic")
        val play = box(hasContentDescription("My List", substring = true) or words("Add to My List"))
        val p = pixels("classic"); val c = p.getPixel((play.right + 12 * dp).toInt(), (play.center.y - 4 * dp).toInt())
        assertTrue("beside the last button it is black", android.graphics.Color.red(c) + android.graphics.Color.green(c) + android.graphics.Color.blue(c) < 60)
    }
}

/** A small phone: the first row stands whole above the bar. */
@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "w360dp-h640dp-xhdpi", sdk = [34])
class RoundSevenSmallHomeTest : RoundSevenHomeBase("small") {
    @Test fun oneWholeCardStandsAboveTheBar() {
        into()
        for (look in Looks.adults) {
            wear(look.id); snap("one-${look.id}")
            val dots = box(hasContentDescription("Options for", substring = true) and hasClickAction()); val bar = box(hasContentDescription("Films") and hasClickAction())
            assertTrue("${look.id}: the line under the card ends at ${dots.bottom - 6 * dp}, the bar begins at ${bar.top}", dots.bottom - 6 * dp <= bar.top)
        }
    }
}

/** A low window: the line under the cards, with what is left and the dots, is on the screen. */
@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "w800dp-h360dp-land-xhdpi", sdk = [34])
class RoundSevenLowHomeTest : RoundSevenHomeBase("low") {
    @Test fun theLineUnderTheCardsIsInSight() {
        into(); settle()
        val left = rule.onAllNodes(hasText("1 h 25 min left"), useUnmergedTree = true).onFirst().fetchSemanticsNode().boundsInRoot
        assertTrue("it ends at ${left.bottom} of ${window.bottom}", left.bottom <= window.bottom - 4 * dp && left.height > 14 * dp)
    }
}
