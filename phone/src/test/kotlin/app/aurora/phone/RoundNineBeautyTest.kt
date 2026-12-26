package app.aurora.phone

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import com.github.takahirom.roborazzi.captureRoboImage
import app.aurora.touch.clearTheTable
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

/** What waits stands where the page will stand, and the head of a page holds still from part to part. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class RoundNineBeautyBase(private val device: String, private val parts: List<String>) {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Before fun fresh() = clearTheTable()
    @After fun away() = clearTheTable()

    private fun words(t: String) = hasText(t, substring = true) or hasContentDescription(t, substring = true)
    private fun waitFor(m: SemanticsMatcher) = rule.orPicture(this) { rule.waitUntilAtLeastOneExists(m, 10_000) }
    private fun tap(m: SemanticsMatcher) { rule.onAllNodes(m and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }
    private fun box(m: SemanticsMatcher, inside: Boolean = false): Rect = rule.onAllNodes(m, useUnmergedTree = inside).onFirst().fetchSemanticsNode().boundsInRoot
    private fun there(m: SemanticsMatcher) = rule.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun into() { waitFor(words("Try the demo library")); tap(hasText("Try the demo library")); waitFor(words("Alex")); tap(words("Alex")); waitFor(words("Continue watching")) }
    private fun settle() { rule.waitForIdle(); repeat(3) { Thread.sleep(120); rule.mainClock.advanceTimeBy(400); rule.waitForIdle() } }

    /** Play, the row of buttons and the story: each shape is on the edges of what takes its place. */
    @Test fun whatWaitsStandsWhereThePageWill() {
        into(); settle()
        rule.mainClock.autoAdvance = false
        rule.onAllNodes((hasContentDescription("More info") or hasText("More info")) and hasClickAction()).onFirst().performTouchInput { down(center); advanceEventTime(40); up() }
        rule.waitForIdle()
        val names = listOf("bone-play", "bone-My List", "bone-Rate", "bone-Mark watched", "bone-More", "bone-story")
        var bones = emptyMap<String, Rect>()
        for (i in 1..12) {
            rule.mainClock.advanceTimeBy(48); rule.waitForIdle()
            if (!names.all { there(hasTestTag(it)) }) { if (bones.isEmpty()) continue else break }
            bones = names.associateWith { box(hasTestTag(it), inside = true) }
            rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-nine-waiting.png")
        }
        rule.mainClock.autoAdvance = true
        waitFor(words("Rate")); settle()
        rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-nine-arrived.png")
        assertTrue("the page waited", bones.isNotEmpty())
        val dp = rule.activity.resources.displayMetrics.density
        val page = mapOf("bone-play" to box(words("Resume") and hasClickAction()), "bone-story" to box(hasText("A navigator on the first ship", substring = true))) +
            listOf("My List" to "My List", "Rate" to "Loved", "Mark watched" to "Mark watched", "More" to "More").associate { (bone, word) -> "bone-$bone" to box((hasText(word) or hasContentDescription(word, substring = true)) and hasClickAction()) }
        // The page is still on its way in when its shapes are measured: what counts is how they stand to the first of them.
        val from = bones.getValue("bone-play"); val to = page.getValue("bone-play")
        for (n in names) {
            val a = bones.getValue(n); val b = page.getValue(n)
            assertEquals("$n, left", b.left - to.left, a.left - from.left, 2 * dp); assertEquals("$n, top", b.top - to.top, a.top - from.top, 2 * dp)
        }
        assertEquals("Play is as wide", to.width, from.width, if (device == "phone") 2 * dp else 140 * dp); assertEquals(to.height, from.height, 1 * dp)
    }

    /** The line of parts under Films stands at one height on every part. */
    @Test fun thePartsOfFilmsHaveOneHead() {
        into(); tap(hasContentDescription("Films") or hasText("Films")); waitFor(words("Featured")); settle()
        val tab = hasText("Featured") and hasClickAction()
        val at = box(tab); val called = hasText("Films") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading); val name = box(called)
        for (p in parts) {
            tap(hasText(p)); settle()
            rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-nine-films-${p.lowercase().replace(' ', '-')}.png")
            assertEquals("$p: the line of parts", at.top, box(tab).top, 1f); assertEquals("$p: the page's name", name.top, box(called).top, 1f)
        }
    }
}

@Config(qualifiers = "w411dp-h914dp-xhdpi", sdk = [34])
class PhoneRoundNineBeautyTest : RoundNineBeautyBase("phone", listOf("All films", "Continue"))

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletRoundNineBeautyTest : RoundNineBeautyBase("tablet", listOf("All films", "Continue", "For you", "Best of"))
