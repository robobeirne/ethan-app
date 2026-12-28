package app.aurora.phone

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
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
import app.aurora.silo.Profile
import app.aurora.touch.TouchApp
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 0.57: Settings, Speed. The app says how fast it runs on this phone, in numbers and a word for each. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class SpeedPageBase(private val device: String) {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val graph get() = (RuntimeEnvironment.getApplication() as PhoneApp).graph
    private var now = 0L

    @Before fun fresh() { app.aurora.touch.clearTheTable(); PhonePulse.reset(); PhonePulse.clock = { now } }
    @After fun away() { PhonePulse.reset(); PhonePulse.clock = android.os.SystemClock::uptimeMillis; graph.store.profile = null }

    private fun words(t: String) = hasText(t, substring = true) or hasContentDescription(t, substring = true)
    private fun waitFor(t: String) = rule.orPicture(this) { rule.waitUntilAtLeastOneExists(words(t), 10_000) }
    private fun find(t: String) { if (rule.onAllNodes(words(t) and hasClickAction()).fetchSemanticsNodes().isEmpty()) rule.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(words(t)); rule.waitForIdle() }
    private fun tap(t: String) { rule.onAllNodes(words(t) and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }

    @Test fun theNumbersStandOnTheirPage() {
        graph.demo = true; graph.store.profile = Profile("p1", "Alex", isPrimary = true)
        rule.setContent { TouchApp(graph) }; waitFor("Continue watching")
        rule.place("You", "Switch profile"); find("Settings"); tap("Settings"); waitFor("Search settings")
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Speed") and hasClickAction()); rule.waitForIdle()
        PhonePulse.reset(); now = 1_000; PhonePulse.born(1_000); now = 2_400
        repeat(1_000) { PhonePulse.frame(if (it < 6) 30.0 else 8.0, 16.6, first = false) }
        PhonePulse.asked(next = false); now += 2_600; PhonePulse.picture(); PhonePulse.asked(next = true); now += 900; PhonePulse.picture(); PhonePulse.lineKbps = 84_000
        rule.onAllNodes(hasText("Speed") and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        waitFor("Play to picture")
        for (w in listOf("1.4 s, Good", "2.6 s, Fair", "0.9 s, Good", "84 Mbps")) waitFor(w)
        repeat(3) { Thread.sleep(120); rule.mainClock.advanceTimeBy(400); rule.waitForIdle() }
        rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-speed.png")
        now += 100; PhonePulse.asked(next = false); now += 6_000; PhonePulse.picture()
        find("Measure again"); tap("Measure again"); waitFor("6.0 s, Slow")
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneSpeedPageTest : SpeedPageBase("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletSpeedPageTest : SpeedPageBase("tablet")

/** What counts and what does not. */
class PhonePulseTest {
    private var now = 0L
    @Before fun fresh() { PhonePulse.reset(); PhonePulse.clock = { now } }
    @After fun away() { PhonePulse.reset(); PhonePulse.clock = android.os.SystemClock::uptimeMillis }
    private fun line(title: String) = PhonePulse.lines(null).single { it.title == title }.value

    @Test fun nothingIsClaimedBeforeItIsMeasured() {
        assertEquals(listOf("Not measured", "Scroll a little first", "Play something first", "Not measured", "Play something first", "Not measured"), PhonePulse.lines(null).map { it.value })
        repeat(PhonePulse.ENOUGH - 1) { PhonePulse.frame(5.0, 16.0, first = false) }; assertEquals("Scroll a little first", line("Movement"))
        PhonePulse.frame(5.0, 16.0, first = false); assertEquals("100.0%, Good", line("Movement"))
    }

    @Test fun aWindowsFirstFrameIsPartOfTheStart() {
        PhonePulse.born(100); now = 2_000; PhonePulse.frame(400.0, 16.0, first = true); now = 9_000; PhonePulse.frame(400.0, 16.0, first = true)
        assertEquals(1_900L, PhonePulse.startMs); repeat(200) { PhonePulse.frame(5.0, 16.0, first = false) }; assertEquals("100.0%, Good", line("Movement"))
    }

    @Test fun theShareIsNeverRoundedUpToGood() {
        repeat(10_000) { PhonePulse.frame(if (it < 101) 20.0 else 5.0, 16.0, first = false) }; assertEquals("98.9%, Fair", line("Movement"))
    }

    @Test fun aStartGivenUpIsNoMeasure() {
        PhonePulse.asked(next = false); PhonePulse.nothing(); now = 60_000; PhonePulse.picture(); assertEquals(null, PhonePulse.pictureMs)
        PhonePulse.asked(next = true); now += 1_100; PhonePulse.picture(); PhonePulse.picture(); assertEquals(1_100L, PhonePulse.nextMs); assertTrue(PhonePulse.pictureMs == null)
    }
}
