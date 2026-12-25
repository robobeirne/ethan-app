package app.aurora.phone

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.unit.dp
import app.aurora.silo.Account
import app.aurora.silo.Catalog
import app.aurora.silo.InMemorySessionStore
import app.aurora.silo.Profile
import app.aurora.silo.SessionStore
import app.aurora.silo.SiloException
import app.aurora.touch.Keep
import app.aurora.touch.KidsMode
import app.aurora.touch.Notice
import app.aurora.touch.Prefs
import app.aurora.touch.TouchApp
import app.aurora.touch.TouchEnv
import app.aurora.touch.clearTheTable
import app.aurora.touch.TouchTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Round seven in the app: what a grid leaves out, whose door the screen lock opens, whose words an answer is for. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class RoundSevenUseBase(private val device: String) {
    @get:Rule val rule = createComposeRule()
    private val session = InMemorySessionStore("seven").apply { server = "https://media.example"; accessToken = "t"; account = Account(id = "a1", username = "sam") }
    private val keep7 = object : Keep { val all = HashMap<String, String>(); override fun get(key: String) = all[key]; override fun set(key: String, value: String?) { if (value == null) all.remove(key) else all[key] = value } }
    private var behind: (() -> Unit)? = null
    private var asks = 0
    private var gate: CompletableDeferred<Unit>? = null

    @Before fun fresh() = clearTheTable()
    @After fun away() { gate?.complete(Unit); clearTheTable(); Prefs.chooseKidsMode(""); Prefs.chooseGrownPin("") }

    private fun start(locks: Boolean = false) {
        session.profile = Profile("p1", "Alex")
        val graph = RuntimeEnvironment.getApplication().graph
        val pages = object : Catalog by graph.demoCatalog {
            override suspend fun search(text: String): List<app.aurora.silo.Item> { gate?.await(); return graph.demoCatalog.search(text) }
        }
        val env = object : TouchEnv by graph {
            override val store: SessionStore get() = session
            override var demo = false
            override val catalog: Catalog get() = KidsMode.over(pages)
            override val keep: Keep get() = keep7
            override val offline get() = null
            override fun deviceLock(): ((() -> Unit) -> Unit)? = if (locks) ({ then -> asks++; behind = then }) else null
        }
        rule.setContent { TouchApp(env) }
        waitFor("More info")
    }
    private fun words(t: String) = hasText(t, substring = true) or hasContentDescription(t, substring = true)
    private fun shows(t: String) = rule.onAllNodes(words(t)).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(t: String) = rule.orPicture(this) { rule.waitUntilAtLeastOneExists(words(t), 10_000) }
    private fun gone(t: String) = rule.orPicture(this) { rule.waitUntil(10_000) { rule.waitForIdle(); !shows(t) } }
    private fun tap(m: SemanticsMatcher) { rule.onAllNodes(m and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }
    private fun tap(t: String) = tap(hasText(t) or hasContentDescription(t))
    private fun snap(name: String) { rule.hung(); rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-seven-$name.png") }
    /** From the rail where it has the place, else from You. */
    private fun toPlace(name: String) {
        val rail = SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Selected) and (hasText(name) or hasContentDescription(name)) and hasClickAction()
        if (rule.onAllNodes(rail).fetchSemanticsNodes().isEmpty()) rule.place("You", "Switch profile")
        tap(if (rule.onAllNodes(rail).fetchSemanticsNodes().isEmpty()) (hasText(name, substring = true) or hasContentDescription(name, substring = true)) else rail)
    }
    private fun box(t: String) = rule.onAllNodes((hasText(t) or hasContentDescription(t)) and hasClickAction()).onLast().getUnclippedBoundsInRoot()

    /** The page says that it holds English titles alone, leads to the rest, and one filter puts all of them in one list. */
    @Test fun aGridSaysWhatItLeavesOut() {
        start(); tap("Films"); waitFor("Genres"); tap("All films")
        waitFor("films in English."); waitFor("International holds the rest"); snap("english")
        if (device == "phone") { tap("Filters"); waitFor("All languages"); waitFor("Show "); snap("filters"); tap("All languages"); waitFor("Filters, 1 on"); snap("filters-held"); tap(hasText("Show ", substring = true)) }
        else { tap("English"); waitFor("All languages"); tap("All languages") }
        gone("International holds the rest"); waitFor("Clear filters"); snap("all-languages")
        tap("Clear filters"); waitFor("International holds the rest"); tap("International holds the rest")
        waitFor("International films")
        assertFalse("there it holds the rest", shows("International holds the rest"))
    }

    /** The letters have a lane beside the posters. */
    @Test fun theLettersStandClearOfThePosters() {
        start(); tap("Films"); waitFor("Genres"); tap("All films"); waitFor("Sort: Added to server")
        tap("Sort: Added to server"); waitFor("A to Z"); tap("A to Z"); waitFor("Jump to a letter"); snap("letters")
        val wide = rule.onAllNodes(isRoot()).onFirst().getUnclippedBoundsInRoot().right
        val posters = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)).fetchSemanticsNodes()
        val right = with(rule.density) { posters.maxOf { it.boundsInRoot.right }.toDp() }
        assertTrue("$right leaves the lane of $wide", right <= wide - 28.dp + 1.dp)
    }

    /** What was not found is said of the words that were asked, never of the ones just typed. */
    @Test fun aNoBelongsToTheWordsAsked() {
        start(); tap("Search"); waitFor("Browse by genre")
        val field = rule.onAllNodes(hasSetTextAction()).onFirst()
        field.performTextInput("zzqx"); waitFor("“zzqx” isn’t on your server")
        gate = CompletableDeferred()
        field.performTextClearance(); field.performTextInput("harbour")
        rule.mainClock.advanceTimeBy(1_500); rule.waitForIdle()
        assertFalse("no answer, no verdict", shows("“harbour” isn’t")); assertFalse(shows("“zzqx” isn’t"))
        snap("search-waits")
        gate!!.complete(Unit); waitFor("Titles")
        assertFalse(shows("isn’t on your server"))
    }

    /** From the Kids page the phone goes to a child in one tap, and a PIN is asked for. */
    @Test fun theKidsPageHandsThePhoneOver() {
        start(); toPlace("Kids")
        waitFor("Hand over to a child"); snap("hand-over")
        tap("Hand over to a child"); waitFor("Set a PIN before you hand it over")
        assertFalse("the PIN comes before the child's pages, never in them", KidsMode.on)
        tap("Cancel"); rule.waitForIdle(); assertFalse("Cancel hands nothing over", KidsMode.on)
        tap("Hand over to a child"); waitFor("Set a PIN before you hand it over"); tap("Go on without a PIN")
        waitFor("Hi, Alex!"); assertTrue(KidsMode.on); snap("handed-over")
    }

    /** Where the device has a screen lock it stands before Settings, Sign out and the way out of Kids mode, and Switch profile too. */
    @Test fun theScreenLockKeepsTheGrownUpsDoors() {
        Prefs.chooseKidsMode("on"); start0()
        waitFor("Grown-ups"); tap("Grown-ups"); waitFor("Turn off Kids mode"); snap("doors")
        assertFalse("no sum before the list", shows("What is"))
        tap("Settings"); rule.waitUntil(5_000) { rule.waitForIdle(); asks == 1 }
        assertFalse("nothing opens before the lock does", shows("Age limit"))
        rule.runOnUiThread { behind!!() }; waitFor("Playback")
        rule.runOnUiThread { clearTheTable() }
    }
    private fun start0() {
        keep7["kids.pin.asked"] = "1"; session.profile = Profile("p1", "Noa", isChild = true); Prefs.chooseKidsMode("")
        val graph = RuntimeEnvironment.getApplication().graph
        val env = object : TouchEnv by graph {
            override val store: SessionStore get() = session
            override var demo = false
            override val catalog: Catalog get() = KidsMode.over(graph.demoCatalog)
            override val keep: Keep get() = keep7
            override val offline get() = null
            override fun deviceLock(): ((() -> Unit) -> Unit) = { then -> asks++; behind = then }
        }
        rule.setContent { TouchApp(env) }
    }
    @Test fun theScreenLockKeepsSwitchProfileToo() {
        start0(); waitFor("Grown-ups"); tap("Grown-ups"); waitFor("Switch profile"); tap("Switch profile"); rule.waitUntil(5_000) { rule.waitForIdle(); asks == 1 }
        assertFalse("a child who knows the times table is no grown-up", shows("What is"))
        assertFalse("nothing opens before the lock does", shows("Who's watching"))
        rule.runOnUiThread { behind!!() }; gone("Turn off Kids mode"); gone("Hi, Noa!")
    }

    /** The empty ring asks, the filled tick says; and a list at the finger springs back before it goes. */
    @Test fun markWatchedThenWatched() {
        start(); tap("More info"); waitFor("Mark watched"); snap("mark-watched")
        assertFalse(rule.onAllNodesWithText("Watched").fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun aListGoesBackToTheFinger() {
        start(); toPlace("My List")
        waitFor("Sort: Order added"); tap("Sort: Order added"); waitFor("Sort My List by"); snap("list")
        rule.mainClock.autoAdvance = false
        rule.onAllNodes(hasText("A to Z") and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick)
        rule.mainClock.advanceTimeByFrame(); rule.mainClock.advanceTimeByFrame()
        if (device == "tablet") assertTrue("it is on its way out, not gone", shows("Sort My List by"))
        rule.mainClock.autoAdvance = true
        gone("Sort My List by"); waitFor("Sort: A to Z")
    }

    /** What to do and My List beside it are as wide as each other. */
    @Test fun aRequestHasEvenButtons() {
        start(); tap("Search"); waitFor("Browse by genre"); rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("northern")
        val card = hasContentDescription("Northern Line", substring = true); rule.orPicture(this) { rule.waitUntilAtLeastOneExists(card and hasClickAction(), 10_000) }
        tap(card)
        waitFor("Add to My List"); snap("request")
        val list = box("Add to My List"); val ask = box("Request")
        assertEquals((list.right - list.left).value, (ask.right - ask.left).value, 1f)
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneRoundSevenUseTest : RoundSevenUseBase("phone")

@Config(qualifiers = "w800dp-h1280dp-port-xhdpi", sdk = [34])
class TabletRoundSevenUseTest : RoundSevenUseBase("tablet")

@Config(qualifiers = "w891dp-h411dp-land-xxhdpi", sdk = [34])
class PhoneOnItsSideRoundSevenUseTest : RoundSevenUseBase("phone-side")

/** Round seven in the player: subtitles in one step, the episode that plays, and buttons that say what they do. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class RoundSevenUsePlayerTest {
    @get:Rule val rule = createComposeRule()
    private var on by mutableStateOf("English · SDH")
    private fun subs() = listOf("Off", "English · SDH", "French").map { w -> TrackChoice(w, on == w) { on = w } }
    private fun snap(name: String) { rule.hung(); rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/phone-seven-$name.png") }

    @Test fun oneStepBringsTheSameSubtitlesBack() {
        LastSubtitles.forget(); on = "French"
        assertTrue(LastSubtitles.turn(subs())); assertEquals("Off", on)
        assertTrue(LastSubtitles.turn(subs())); assertEquals("French", on)
        LastSubtitles.forget(); on = "Off"; LastSubtitles.turn(subs()); assertEquals("the first there are", "English · SDH", on)
        assertFalse(LastSubtitles.turn(listOf(TrackChoice("Off", true) {})))
    }

    /** With nothing to go by it is the viewer's own language, and whole subtitles before forced ones. */
    @Test fun theFirstTimeItSpeaksTheViewersLanguage() {
        var got = ""
        fun t(w: String, l: String?, part: Boolean = false) = TrackChoice(w, false, language = l, part = part) { got = w }
        val all = listOf(TrackChoice("Off", true) {}, t("Danish", "dan"), t("English · Forced", "eng", true), t("English", "eng"), t("French", "fre"))
        LastSubtitles.forget(); assertTrue(LastSubtitles.turn(all, "en")); assertEquals("English", got)
        assertTrue(LastSubtitles.turn(all, "fr")); assertEquals("French", got)
        LastSubtitles.turn(all, null); assertEquals("Danish", got); LastSubtitles.turn(all, "is"); assertEquals("Danish", got)
        LastSubtitles.turn(listOf(all[0], all[2]), "en"); assertEquals("forced ones where there is nothing else", "English · Forced", got)
    }

    @Test fun theSwitchHeadsThePanelAndTheButtonIsHeld() {
        var held = 0; var panel by mutableStateOf<ChromePanel?>(null)
        LastSubtitles.forget(); on = "English · SDH"
        rule.setContent { TouchTheme(stage = true) { Box(Modifier.fillMaxSize()) {
            UprightPlayer(ChromeState(title = "Night Signal", playing = true, positionMs = 60_000, durationMs = 3_000_000, episode = true, quality = "1080p"), ChromeActions(subtitles = { held++ }), { panel = it }, 72.dp, 231.dp)
            PlayerPanels(panel, ChromeState(title = "Night Signal"), ChromeActions(), { panel = it }, emptyList(), subs(), PlayerDesk(), 303.dp)
        } } }
        rule.onNodeWithContentDescription("Sound and subtitles").performTouchInput { longClick() }; assertEquals(1, held); assertNull("a hold opens nothing", panel)
        rule.onNodeWithContentDescription("Sound and subtitles").performClick(); rule.waitForIdle(); assertEquals(ChromePanel.Tracks, panel)
        rule.onAllNodes(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.ToggleableState)).onFirst().performClick(); assertEquals("Off", on); snap("subtitle-switch")
    }

    @Test fun theButtonsOfTheNextEpisodeSayWhatTheyDo() {
        rule.setContent { TouchTheme(stage = true) { NextLine("S1:E2  ·  Low Tide", 9, false, {}, {}) } }
        rule.onNodeWithText("Next episode").assertExists(); rule.onNodeWithText("Watch credits").assertExists()
    }
}
