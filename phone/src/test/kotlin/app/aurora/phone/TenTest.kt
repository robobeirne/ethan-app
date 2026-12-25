package app.aurora.phone

import androidx.compose.ui.semantics.SemanticsActions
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
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import app.aurora.touch.KidsMode
import app.aurora.touch.Prefs
import app.aurora.touch.SimpleLock
import app.aurora.touch.clearTheTable
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What a child cannot get past, what one profile leaves for the next, and the ways on from a page that would end. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class TenBase(private val device: String) {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Before fun fresh() = clearTheTable()
    @After fun away() { clearTheTable(); Prefs.chooseKidsMode(""); Prefs.chooseGrownPin("") }

    private fun words(t: String) = hasText(t, substring = true) or hasContentDescription(t, substring = true)
    private fun shows(m: SemanticsMatcher) = rule.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(m: SemanticsMatcher) = rule.orPicture(this) { rule.waitUntilAtLeastOneExists(m, 10_000) }
    private fun waitFor(t: String) = waitFor(words(t))
    private fun gone(m: SemanticsMatcher) = rule.orPicture(this) { rule.waitUntil(8_000) { rule.waitForIdle(); !shows(m) } }
    private fun tap(m: SemanticsMatcher) { rule.onAllNodes(m and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }
    private fun tap(t: String) = tap(hasText(t) or hasContentDescription(t))
    private fun find(t: String) { runCatching { rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(words(t)) }; rule.waitForIdle(); waitFor(t) }
    private fun snap(name: String) { rule.hung(); rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-ten-$name.png") }
    private fun into(who: String = "Alex", then: String = "Continue watching") { waitFor("Try the demo library"); tap("Try the demo library"); waitFor(who); tap(who); waitFor(then) }

    @Test fun aForgottenPinIsNoWayRoundTheDoor() {
        rule.runOnUiThread { Prefs.chooseGrownPin(SimpleLock.hash("2468")) }
        into("Kids", "Hi, Kids!")
        tap("Grown-ups"); waitFor("Forgot the PIN?"); tap("Forgot the PIN?")
        waitFor("sign in with your Silo password"); snap("forgot")
        assertTrue("asking changes nothing", Prefs.grownPin.isNotEmpty())
        tap("Cancel"); gone(words("sign in with your Silo password"))
        assertTrue("and Cancel leaves the PIN", Prefs.grownPin.isNotEmpty()); assertTrue(KidsMode.on)
        assertFalse(shows(hasText("Switch profile")))
        tap("Grown-ups"); waitFor("Forgot the PIN?"); tap("Forgot the PIN?"); waitFor("sign in with your Silo password"); tap("Sign out")
        waitFor("Try the demo library")
        rule.waitUntil(5_000) { rule.waitForIdle(); Prefs.grownPin.isEmpty() }
    }

    @Test fun aNewCollectionIsMadeWhereATitleGoesIn() {
        into(); tap("Films"); waitFor("All films"); tap("All films"); waitFor("Sort: Added to server")
        rule.onAllNodes(hasClickAction() and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        waitFor(hasContentDescription("More") or hasText("More")); snap("title"); tap("More"); waitFor("Add to a collection"); tap("Add to a collection")
        waitFor("New collection"); snap("collections"); tap("New collection")
        waitFor("Create"); tap("Create"); waitFor("Give it a name first.")
        rule.onAllNodes(hasSetTextAction()).onLast().performTextInput("Rainy Sundays"); tap("Create")
        waitFor("Added to Rainy Sundays"); snap("collection-made")
    }

    @Test fun theLooksOfWhatChanged() {
        snap("signin")
        into(); snap("home"); tap("Search"); waitFor("Browse by genre"); snap("search")
        tap("Series"); waitFor("All series"); tap("All series"); waitFor("Sort: ")
        if (shows(hasText("Filters") and hasClickAction())) { tap("Filters"); waitFor("Drama"); snap("genre"); tap(hasText("Drama")); tap(hasText("Show ", substring = true)); gone(hasText("Every genre")) }
        else { waitFor(hasText("Genre") and hasClickAction()); tap("Genre"); waitFor("Every genre"); snap("genre"); tap(hasText("Drama")); gone(hasText("Every genre")) }
        waitFor(hasText(" series", substring = true) and !hasClickAction()); snap("held")
        rule.onAllNodes(hasClickAction() and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        waitFor("Play S1"); snap("series")
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneTenTest : TenBase("phone") { @Test fun here() = Unit }

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletTenTest : TenBase("tablet") { @Test fun here() = Unit }

@Config(qualifiers = "w800dp-h360dp-land-xhdpi", sdk = [34])
class LowTenTest : TenBase("low") { @Test fun here() = Unit }
