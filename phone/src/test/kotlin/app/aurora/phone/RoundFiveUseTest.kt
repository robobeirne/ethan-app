package app.aurora.phone

import android.os.Looper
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
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.unit.dp
import app.aurora.silo.Account
import app.aurora.silo.Catalog
import app.aurora.silo.InMemorySessionStore
import app.aurora.silo.Profile
import app.aurora.silo.SessionStore
import app.aurora.silo.SiloException
import app.aurora.touch.Doing
import app.aurora.touch.Keep
import app.aurora.touch.KidsMode
import app.aurora.touch.Listed
import app.aurora.touch.Notice
import app.aurora.touch.Prefs
import app.aurora.touch.TouchApp
import app.aurora.touch.TouchEnv
import app.aurora.touch.clearTheTable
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private class OwnKeep : Keep {
    val all = HashMap<String, String>()
    override fun get(key: String): String? = all[key]
    override fun set(key: String, value: String?) { if (value == null) all.remove(key) else all[key] = value }
}

/** What waits for what: a fast Undo, a plain line beside one that can be taken back, a size and a track's name that last. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RoundFiveUseRulesOnPhoneTest {
    private val graph get() = RuntimeEnvironment.getApplication().graph
    private val sent = ArrayList<String>()
    private var gate = CompletableDeferred<Unit>()
    private var refuse = false
    private val env by lazy {
        val pages = object : Catalog by graph.demoCatalog {
            override suspend fun setWatchlist(id: String, on: Boolean) { sent += "asked $on"; gate.await(); if (refuse) throw SiloException(500, "no"); sent += "done $on" }
        }
        object : TouchEnv by graph { override val catalog: Catalog get() = pages }
    }
    private fun idle() = repeat(10) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5) }

    @Before fun fresh() = clearTheTable()
    @After fun away() { gate.complete(Unit); idle(); clearTheTable() }

    @Test fun aFastUndoWaitsForTheCallBeforeIt() {
        Doing.list(env, "m1", true); idle()
        assertEquals(listOf("asked true"), sent)
        Notice.takeBack(); idle()
        assertEquals("the second call waits its turn", listOf("asked true"), sent); assertEquals("the screen does not", false, Listed.now["m1"])
        gate.complete(Unit); idle()
        assertEquals(listOf("asked true", "done true", "asked false", "done false"), sent); assertEquals(false, Listed.now["m1"])
    }

    @Test fun aRefusalPutsBackWhatTheServerHolds() {
        refuse = true; gate.complete(Unit)
        Doing.list(env, "m2", true); idle()
        assertEquals(false, Listed.now["m2"]); assertEquals("Couldn't change My List. Try again.", Notice.text)
    }

    @Test fun aPlainLineTakesNoUndoAway() {
        var back = 0; var told = 0
        Notice.undoable("Marked as watched", { back++ }) { told++ }
        Notice.show("Downloading. It goes on when you leave the app."); idle()
        assertTrue(Notice.text!!.startsWith("Downloading")); assertEquals("nothing is sent yet", 0, told)
        assertNotNull("Undo stands", Notice.line!!.undo)
        Notice.takeBack(); idle(); assertEquals(1, back); assertEquals(0, told)
    }

    /** Picked in the player, a size holds for the next film too. The setting has the last word once it is changed. */
    @Test fun aPickedQualityLasts() {
        val keep = OwnKeep(); val sam = Profile("p1", "Sam", qualityPreference = "auto")
        assertNull(QualityKept.read(keep, sam))
        QualityKept.write(keep, sam, "720p"); assertEquals("720p", QualityKept.read(keep, sam))
        assertNull("another profile has its own", QualityKept.read(keep, Profile("p2", "Alex", qualityPreference = "auto")))
        assertNull("the setting was changed since", QualityKept.read(keep, sam.copy(qualityPreference = "1080p")))
        QualityKept.write(keep, sam, "auto"); assertNull("Auto lets it go", QualityKept.read(keep, sam))
    }

    @Test fun likeTracksSayWhatDiffers() {
        assertEquals("nothing is added where nothing is unclear", listOf("English · 5.1", "French · Stereo"), TrackWords.apart(listOf("English · 5.1", "French · Stereo"), listOf(listOf("Dolby Digital"), listOf("AAC"))))
        assertEquals(listOf("English · Stereo", "English · Stereo · commentary"), TrackWords.apart(List(2) { "English · Stereo" }, listOf(listOf("AAC"), listOf("commentary", "AAC"))))
        assertEquals(listOf("English · 5.1 · Dolby Digital Plus", "English · 5.1 · AAC"), TrackWords.apart(List(2) { "English · 5.1" }, listOf(listOf("Dolby Digital Plus"), listOf("AAC"))))
        assertEquals("words where nothing is known", listOf("English", "English · second track", "English · third track"), TrackWords.apart(List(3) { "English" }, List(3) { listOf("AAC") }))
    }
}

/** The pages of round five on a phone: a series, a search, a child's first time, the way to a forgotten PIN and a line sent away. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class RoundFiveUseBase(private val device: String) {
    @get:Rule val rule = createComposeRule()
    private val session = InMemorySessionStore("five").apply { server = "https://media.example"; accessToken = "t"; account = Account(id = "a1", username = "sam") }
    private val keep5 = OwnKeep()
    private val opened = ArrayList<String>()

    @Before fun fresh() = clearTheTable()
    @After fun away() { clearTheTable(); Prefs.chooseKidsMode(""); Prefs.chooseGrownPin("") }

    private fun start(who: Profile? = Profile("p1", "Alex")) {
        session.profile = who
        val graph = RuntimeEnvironment.getApplication().graph
        val env = object : TouchEnv by graph {
            override val store: SessionStore get() = session
            override var demo = false
            override val catalog: Catalog get() = KidsMode.over(graph.demoCatalog)
            override val keep: Keep get() = keep5
            override val offline get() = null
        }
        rule.setContent { CompositionLocalProvider(LocalUriHandler provides object : UriHandler { override fun openUri(uri: String) { opened += uri } }) { TouchApp(env) } }
    }
    private fun words(t: String) = hasText(t, substring = true) or hasContentDescription(t, substring = true)
    private fun shows(t: String) = rule.onAllNodes(words(t)).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(t: String) = rule.orPicture(this) { rule.waitUntilAtLeastOneExists(words(t), 10_000) }
    private fun tap(m: SemanticsMatcher) { rule.onAllNodes(m and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }
    private fun tap(t: String) = tap(hasText(t) or hasContentDescription(t))
    private fun snap(name: String) { rule.hung(); rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-five-$name.png") }
    private fun foot() = rule.onAllNodes(isRoot()).onFirst().getUnclippedBoundsInRoot().bottom

    @Test fun aSeriesShowsItsNextEpisodeOnTheFirstScreen() {
        start(); waitFor("More info"); tap("Series"); waitFor("Genres"); tap("More info"); waitFor("Options for Season 1")
        rule.waitForIdle(); snap("series")
        val row = rule.onAllNodes(hasContentDescription("Up next", substring = true) or hasContentDescription("Resume. Episode", substring = true)).onFirst().getUnclippedBoundsInRoot()
        assertTrue("the next episode at ${row.top} of ${foot()}", row.top + 48.dp <= foot())
        tap(hasContentDescription("Options for Season 1")); waitFor("Mark season as watched"); snap("season-dots")
        // One step, and Undo takes it back: no question in between.
        tap("Mark season as watched"); waitFor("Season 1 marked as watched"); waitFor("Undo"); tap("Undo")
        rule.waitUntil(5_000) { rule.waitForIdle(); !shows("Season 1 marked as watched") }
        // Nothing on the page asks for a season by its own button any more.
        assertEquals(1, rule.onAllNodes(hasContentDescription("Options for Season 1")).fetchSemanticsNodes().size)
    }

    @Test fun aFindHasItsNameInTypeAndSaysWhy() {
        start(); waitFor("More info"); tap("Search"); waitFor("Browse by genre")
        rule.onAllNodes(hasSetTextAction()).onLast().performTextInput("noor"); waitFor("With Noor Haddad"); rule.waitForIdle(); snap("search-why")
        assertTrue(rule.onAllNodesWithText("With Noor Haddad").fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun aChildsFirstTimeAsksTheGrownUpOnce() {
        start(null); waitFor("Kids"); tap("Kids")
        waitFor("Set a PIN before you hand it over"); snap("hand-over")
        assertTrue("the way out is the lesser choice", shows("Go on without a PIN"))
        // Cancel is no answer: the page stands as it was, and the next tap asks again.
        tap("Cancel"); rule.waitForIdle(); assertFalse("Cancel hands nothing over", shows("Hi, Kids!")); assertEquals(null, keep5["kids.pin.asked"])
        waitFor("Kids"); tap("Kids"); waitFor("Set a PIN before you hand it over")
        tap("Go on without a PIN"); waitFor("Hi, Kids!")
        assertFalse("no sum stands before a child's own profile", shows("What is "))
        tap("Grown-ups"); waitFor("What is ")
        assertEquals("1", keep5["kids.pin.asked"])
    }

    @Test fun aForgottenPinLeadsToTheWebPage() {
        start(null); waitFor("Sam"); tap(hasContentDescription("Sam, has a PIN")); waitFor("Forgot"); tap(hasText("Forgot", substring = true))
        waitFor("Open the web page"); snap("forgot-pin"); tap("Open the web page")
        rule.waitUntil(5_000) { rule.waitForIdle(); opened.isNotEmpty() }
        assertEquals(listOf("https://media.example/settings/profiles"), opened)
    }

    @Test fun aSweepSendsALineAway() {
        start(); waitFor("More info")
        var told = 0
        rule.runOnUiThread { Notice.undoable("Removed from My List", {}) { told++ } }
        rule.runOnUiThread { Notice.show("Rating saved") }
        waitFor("Undo"); waitFor("Rating saved"); snap("two-lines")
        rule.onAllNodesWithText("Rating saved").onLast().performTouchInput { swipeRight(startX = left, endX = left + 900f, durationMillis = 200) }
        // Both stand in one pill, so one sweep sends both.
        rule.waitUntil(5_000) { rule.waitForIdle(); Notice.beside == null && Notice.line == null && told == 1 }
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneRoundFiveUseTest : RoundFiveUseBase("phone")

@Config(qualifiers = "w800dp-h1280dp-port-xhdpi", sdk = [34])
class TabletRoundFiveUseTest : RoundFiveUseBase("tablet")
