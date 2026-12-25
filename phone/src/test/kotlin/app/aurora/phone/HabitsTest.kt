package app.aurora.phone

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import app.aurora.silo.Account
import app.aurora.silo.Catalog
import app.aurora.silo.InMemorySessionStore
import app.aurora.silo.PinResult
import app.aurora.silo.Profile
import app.aurora.silo.SessionStore
import app.aurora.silo.SiloException
import app.aurora.touch.TouchApp
import app.aurora.touch.TouchEnv
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import androidx.compose.ui.test.onAllNodesWithText
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private fun words(t: String) = hasText(t, substring = true) or hasContentDescription(t, substring = true)
private fun ComposeTestRule.shows(m: SemanticsMatcher) = onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
private fun ComposeTestRule.tap(m: SemanticsMatcher) { onAllNodes(m and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); waitForIdle() }
private fun ComposeTestRule.tap(t: String) = tap(hasText(t) or hasContentDescription(t))
private fun ComposeTestRule.snap(name: String) {
    waitForIdle()
    repeat(3) { Thread.sleep(120); mainClock.advanceTimeBy(400); waitForIdle() }
    onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/phone-habits-$name.png")
}

/** The small habits of the app: the hint about holding a title, one search removed, a quiz with no clock. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class HabitsTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Before fun fresh() = app.aurora.touch.clearTheTable()
    @After fun away() = app.aurora.touch.clearTheTable()

    private fun waitFor(t: String) = rule.orPicture(this) { rule.waitUntilAtLeastOneExists(words(t), 10_000) }
    private fun into() { waitFor("Try the demo library"); rule.tap("Try the demo library"); waitFor("Alex"); rule.tap("Alex"); waitFor("Continue watching") }
    private fun thereAndBack() {
        rule.tap("More info")
        rule.waitUntilAtLeastOneExists(hasContentDescription("Back"), 10_000); rule.waitForIdle()
        rule.tap("Back"); rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
    }

    @Test fun afterTheFirstTitleTheAppSaysOnceThatTitlesCanBeHeld() {
        val hint = "Hold any title"
        into(); assertFalse(rule.shows(words(hint)))
        thereAndBack(); waitFor(hint); rule.snap("hold-hint")
        rule.waitUntil(20_000) { rule.mainClock.advanceTimeBy(1_000); !rule.shows(words(hint)) }
        thereAndBack()
        assertFalse("it is said once", rule.shows(words(hint)))
    }

    @Test fun oneSearchGoesAndTheOthersStay() {
        into(); rule.tap("Search"); waitFor("Browse by genre")
        val field = { rule.onAllNodes(hasSetTextAction()).onFirst() }
        for (w in listOf("ninefold", "lowtide")) {
            field().performTextInput(w); waitFor("Titles")
            field().performSemanticsAction(SemanticsActions.OnImeAction); field().performTextClearance()
        }
        waitFor("Recent searches")
        rule.tap("Remove ninefold")
        rule.waitUntil(5_000) { !rule.shows(hasContentDescription("Remove ninefold")) }
        assertTrue(rule.shows(hasContentDescription("Remove lowtide")))
        waitFor("Undo"); rule.tap("Undo")
        rule.waitUntilAtLeastOneExists(hasContentDescription("Remove ninefold"), 5_000)
    }

    @Test fun aQuizWithoutAClockWaitsForAnAnswer() {
        into(); rule.place("You", "Switch profile")
        rule.onAllNodes(hasScrollToNodeAction() or hasClickAction()).fetchSemanticsNodes()
        rule.tap(hasText("The Lounge")); waitFor("Quiz Night")
        rule.tap(words("Quiz Night")); waitFor("Question 1")
        if (rule.shows(hasText("Play without a clock"))) rule.tap("Play without a clock")
        waitFor("Play against the clock"); rule.snap("quiz-no-clock")
        rule.mainClock.advanceTimeBy(60_000); rule.waitForIdle()
        assertTrue("the first question still waits", rule.shows(words("Question 1")))
    }
}

/** The faces of a real account, with PINs its server keeps. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class FacesTest {
    @get:Rule val rule = createComposeRule()

    private val session = InMemorySessionStore("test").apply { server = "https://media.example"; accessToken = "t"; account = Account(id = "a1", username = "sam") }
    private val tried = ArrayList<String>()
    private var locked = false

    @Before fun fresh() = app.aurora.touch.clearTheTable()
    @After fun away() = app.aurora.touch.clearTheTable()

    private fun waitFor(t: String) = rule.orPicture(this) { rule.waitUntilAtLeastOneExists(words(t), 10_000) }
    private fun digits(s: String) = s.forEach { rule.tap(hasContentDescription(it.toString())) }

    private fun start(vararg faces: Profile) {
        val graph = RuntimeEnvironment.getApplication().graph
        val demo = graph.demoCatalog
        val pages = object : Catalog by demo {
            override suspend fun profiles() = faces.toList()
            override suspend fun verifyPin(profileId: String, pin: String): PinResult {
                if (locked) throw SiloException(429, "locked")
                tried += pin; return PinResult(pin == "24680", "token")
            }
        }
        rule.setContent { TouchApp(object : TouchEnv by graph {
            override val store: SessionStore get() = session
            override var demo = false
            override val catalog: Catalog get() = pages
            override val offline get() = null
        }) }
    }

    /** The server never says how long a PIN is: the pad waits for Open the first time, and knows the length the next. */
    @Test fun thePadOpensAPinOfAnyLengthAndRemembersIt() {
        start(Profile("p1", "Sam", hasPin = true), Profile("p2", "Noa"))
        waitFor("Who’s watching?"); rule.tap(hasContentDescription("Sam", substring = true)); waitFor("Enter the PIN"); rule.snap("profile-pin")
        for (w in listOf("Cancel", "Open")) assertTrue("$w has a place of its own", rule.onAllNodesWithText(w).fetchSemanticsNodes().isNotEmpty())
        digits("2468"); rule.tap("Open"); waitFor("Wrong PIN")
        assertEquals("nothing is sent before Open", listOf("2468"), tried)
        digits("24680"); rule.tap("Open")
        rule.waitUntil(10_000) { rule.waitForIdle(); session.profile?.id == "p1" }
        assertEquals("token", session.profileToken)
    }

    @Test fun aLockedProfileSaysHowLong() {
        locked = true
        start(Profile("p1", "Sam", hasPin = true), Profile("p2", "Noa"))
        waitFor("Who’s watching?"); rule.tap(hasContentDescription("Sam", substring = true)); waitFor("Enter the PIN")
        digits("1111"); rule.tap("Open"); waitFor("locked for five minutes")
        assertNull(session.profile)
    }

    @Test fun signingOutAsksFirst() {
        start(Profile("p1", "Sam"), Profile("p2", "Noa"))
        waitFor("Who’s watching?"); rule.tap("Sign out"); waitFor("Sign out?"); rule.snap("sign-out")
        rule.tap("Cancel"); rule.waitForIdle()
        assertEquals("t", session.accessToken); assertTrue(rule.shows(words("Who’s watching?")))
    }

    /** Where a child has a face here, the way out is a grown-up's: the PIN, the screen lock or the password, and no sum. */
    @Test fun aChildCannotSignTheHouseOut() {
        start(Profile("p1", "Sam"), Profile("p2", "Noa", isChild = true))
        waitFor("Who’s watching?"); rule.tap("Sign out"); waitFor("Your Silo password")
        assertTrue("a sum opens nothing here", !rule.shows(words("What is")) && !rule.shows(words("Sign out?")))
        rule.tap("Cancel"); rule.waitForIdle(); assertEquals("t", session.accessToken); assertTrue(rule.shows(words("Who’s watching?")))
    }
}

/** Where things stand on a tablet: rows that share a line, and pages that need no scroll. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletLinesTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Before fun fresh() = app.aurora.touch.clearTheTable()
    @After fun away() = app.aurora.touch.clearTheTable()

    private fun waitFor(t: String) = rule.orPicture(this) { rule.waitUntilAtLeastOneExists(words(t), 10_000) }
    private fun into(who: String, then: String) { waitFor("Try the demo library"); rule.tap("Try the demo library"); waitFor(who); rule.tap(who); waitFor(then); rule.waitForIdle() }
    private fun box(m: SemanticsMatcher) = rule.onAllNodes(m).onFirst().fetchSemanticsNode().boundsInRoot
    private val high get() = rule.onAllNodes(isRoot()).onFirst().fetchSemanticsNode().boundsInRoot.height

    @Test fun aShortRowJoinsTheOther() {
        into("Alex", "Continue watching")
        assertTrue(rule.onAllNodes(hasText("Continue watching")).fetchSemanticsNodes().size == 1)
        for (t in listOf("Continue watching films", "Continue watching series")) assertTrue(t, rule.onAllNodes(hasText(t)).fetchSemanticsNodes().isEmpty())
        val film = box(hasContentDescription("Ninefold", substring = true) and hasClickAction()); val series = box(hasContentDescription("Lowtide", substring = true) and hasClickAction())
        assertEquals("a film and a series on one line", film.top, series.top, 1f)
    }

    @Test fun allFivePlacesStandOnOneScreen() {
        into("Kids", "Hi, Kids!")
        rule.tap("Change the place"); waitFor("Where shall we go?")
        for (p in app.aurora.silo.look.Looks.children) {
            val card = box(hasContentDescription(p.name, substring = true) and hasClickAction())
            assertTrue("${p.name} ends at ${card.bottom}, the window at $high", card.bottom < high && card.height > high * 0.2f)
        }
    }

    /** The big picture has its words beside it or on it, and the first row stands whole in the window in every place. The way to the other pages is a rail at the side, so nothing lies over the row. */
    @Test fun aChildsFirstRowStandsWhole() {
        into("Kids", "New films")
        for (p in app.aurora.silo.look.Looks.children) {
            rule.runOnUiThread { app.aurora.touch.Prefs.chooseKidsLook(p.id) }; rule.waitForIdle()
            val card = box(hasContentDescription("The Kite Thief", substring = true) and hasClickAction())
            assertTrue("${p.name}: the card ends at ${card.bottom}, the window at $high", card.bottom < high)
        }
    }
}
