package app.aurora.phone

import android.os.Looper
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.click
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
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import app.aurora.silo.Catalog
import app.aurora.silo.Item
import app.aurora.silo.LoginSession
import app.aurora.silo.NotificationPrefs
import app.aurora.silo.Season
import app.aurora.silo.SiloException
import app.aurora.touch.Changed
import app.aurora.touch.Doing
import app.aurora.touch.Gate
import app.aurora.touch.KidsMode
import app.aurora.touch.Nav
import app.aurora.touch.Notice
import app.aurora.touch.Page
import app.aurora.touch.Prefs
import app.aurora.touch.RecentSearches
import app.aurora.touch.Tab
import app.aurora.touch.TouchApp
import app.aurora.touch.TouchEnv
import app.aurora.touch.clearTheTable
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

/** What Undo leaves on the server and on the device: the marks and the places as they were. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UndoTest {
    private val sent = ArrayList<String>()
    private var refuse = false
    private val graph get() = RuntimeEnvironment.getApplication().graph
    private val env by lazy {
        val demo = graph.demoCatalog
        val pages = object : Catalog by demo {
            override suspend fun setWatched(id: String, on: Boolean) { if (refuse) throw SiloException(500, "no"); sent += "$id=$on" }
            override suspend fun episodes(seriesId: String, season: Int): List<Item> = listOf(part(1, 0.0, true), part(2, 600.0), part(3, 0.0))
        }
        object : TouchEnv by graph { override val catalog: Catalog get() = pages }
    }
    private fun part(n: Int, at: Double, played: Boolean = false) = Item("s1-$n", "episode", "Part $n", seriesId = "s1", seasonNumber = 1, episodeNumber = n, positionSeconds = at, durationSeconds = 2_400.0, userState = app.aurora.silo.UserState(played = played))
    private val film = Item("m1", "movie", "Harbour Lights", positionSeconds = 1_800.0, durationSeconds = 7_200.0)
    private fun settle() { Notice.settle(); repeat(20) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10) } }

    @Before fun fresh() { clearTheTable(); sent.clear() }
    @After fun away() = clearTheTable()

    @Test fun undoOfAFilmTellsTheServerNothingAndKeepsThePlace() {
        Doing.watched(env, film, true)
        assertTrue(Changed.played(film)); assertNull(Changed.progress(film))
        Notice.takeBack(); settle()
        assertEquals("the server never heard", emptyList<String>(), sent)
        assertFalse(Changed.played(film)); assertEquals("the place is still there", 0.25f, Changed.progress(film))
    }

    @Test fun aMarkIsSentOnceWhenUndoIsOver() {
        Doing.watched(env, film, true); assertEquals(emptyList<String>(), sent)
        settle(); assertEquals(listOf("m1=true"), sent); assertTrue(Changed.played(film))
    }

    @Test fun aRefusalTakesTheMarkBackAndSaysSo() {
        refuse = true
        Doing.watched(env, film, true); settle()
        assertFalse(Changed.played(film)); assertEquals(0.25f, Changed.progress(film)); assertTrue("${Notice.text}", Notice.text!!.startsWith("Couldn't reach"))
    }

    @Test fun aSeasonComesBackEpisodeByEpisode() {
        val series = Item("s1", "series", "Lowtide"); val parts = runBlocking { env.catalog.episodes("s1", 1) }
        Doing.season(env, series, Season(number = 1), true)
        assertTrue(parts.all { Changed.played(it) })
        Notice.takeBack(); settle()
        assertEquals("its marks are as they were", listOf(true, false, false), parts.map { Changed.played(it) })
        assertEquals("and so is the place in the second", 0.25f, Changed.progress(parts[1])); assertEquals(emptyList<String>(), sent)
        Doing.season(env, series, Season(number = 1), true); settle()
        assertEquals("only what was not watched is sent", listOf("s1-2=true", "s1-3=true"), sent)
    }

    @Test fun twoMarksInARowAreBothTakenBack() {
        val other = Item("m2", "movie", "Night Signal")
        Doing.watched(env, film, true); Doing.watched(env, other, true)
        assertEquals("2 marked as watched", Notice.text)
        Notice.takeBack(); settle()
        assertFalse(Changed.played(film) || Changed.played(other)); assertEquals(emptyList<String>(), sent)
    }
}

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class RoundThreeBase(private val device: String) {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val graph get() = RuntimeEnvironment.getApplication().graph

    @Before fun fresh() = clearTheTable()
    @After fun away() { clearTheTable(); Prefs.chooseKidsMode("") }

    private fun words(t: String) = hasText(t, substring = true) or hasContentDescription(t, substring = true)
    private fun shows(m: SemanticsMatcher) = rule.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(t: String) = rule.orPicture(this) { rule.waitUntilAtLeastOneExists(words(t), 10_000) }
    private fun waitFor(m: SemanticsMatcher) = rule.orPicture(this) { rule.waitUntilAtLeastOneExists(m, 10_000) }
    private fun gone(m: SemanticsMatcher) = rule.orPicture(this) { rule.waitUntil(8_000) { rule.waitForIdle(); !shows(m) } }
    private fun tap(m: SemanticsMatcher) { rule.onAllNodes(m and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }
    private fun tap(t: String) = tap(hasText(t) or hasContentDescription(t))
    private fun snap(name: String) { rule.waitForIdle(); rule.mainClock.advanceTimeBy(800); rule.waitForIdle(); rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-round3-$name.png") }
    private fun into(who: String = "Alex", then: String = "Continue watching") { waitFor("Try the demo library"); tap("Try the demo library"); waitFor(who); tap(who); waitFor(then) }
    /** Some pages stand on one screen and some scroll. */
    private fun find(t: String) { runCatching { rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText(t, substring = true)) }; rule.waitForIdle(); waitFor(t) }
    private fun field() = rule.onAllNodes(hasSetTextAction()).onFirst()
    private val strip = hasContentDescription("Jump to a letter")

    @Test fun allFilmsHasFiltersAndLetters() {
        into(); tap("Films"); waitFor("Genres"); tap("All films"); waitFor("Sort: Added to server")
        assertFalse("no letters while the order is another", shows(strip)); assertFalse(shows(words("Clear filters")))
        // A finger, not a word to the button: on a tablet the list opens where the finger came down. On a phone the chip lies further along its strip, and the list opens at the foot of the page.
        if (device == "phone") { tap("Filters"); waitFor("Drama"); snap("filter-sheet"); tap(hasText("Drama")); tap(hasText("Show ", substring = true)) } else {
        waitFor(hasText("Genre") and hasClickAction())
        val chip = rule.onAllNodes(hasText("Genre") and hasClickAction()).onFirst().apply { if (device == "tablet") performTouchInput { click() } else performSemanticsAction(SemanticsActions.OnClick) }.fetchSemanticsNode().let { it.positionOnScreen to it.size }
        waitFor("Every genre"); snap("filter-sheet")
        val first = rule.onAllNodes(hasText("Every genre")).onFirst().fetchSemanticsNode().positionOnScreen
        val near = kotlin.math.abs(first.y - (chip.first.y + chip.second.height)) < 160 * rule.activity.resources.displayMetrics.density
        assertEquals("$device: chip at ${chip.first}, list at $first", device == "tablet", near)
        tap(hasText("Drama")); gone(hasText("Every genre"))
        }
        waitFor("Clear filters"); snap("filtered")
        assertTrue("what is in force can be taken off by itself", shows(words("Take off Drama")))
        waitFor(hasText(" film", substring = true) and !hasClickAction())
        tap("Clear filters"); gone(words("Clear filters")); assertTrue(shows(hasText(if (device == "phone") "Filters" else "Genre")))
        tap("Sort: Added to server"); waitFor("Sort by"); tap(words("A to Z")); waitFor(strip); snap("letters")
        fun top() = rule.onAllNodes(hasContentDescription(value = "", substring = true) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)).fetchSemanticsNodes().minByOrNull { it.boundsInRoot.top * 10_000 + it.boundsInRoot.left }?.config?.getOrNull(SemanticsProperties.ContentDescription)?.first()
        val before = top()
        rule.onAllNodes(strip).onFirst().performSemanticsAction(SemanticsActions.SetProgress) { it(8f) }
        rule.waitUntil(8_000) { rule.waitForIdle(); top().let { it != null && it != before } }
        snap("letter-picked")
    }

    @Test fun searchStartsAtItsTopAndSiftsWhatItFound() {
        into(); tap("Search"); waitFor("Browse by genre")
        field().performTextInput("ma"); waitFor("Titles"); waitFor(hasText("People") and hasClickAction())
        for (w in listOf("Films", "Series", "People")) assertTrue(w, shows(hasText(w) and hasClickAction()))
        snap("search-chips")
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 1_500f) }; rule.waitForIdle()
        field().performTextClearance(); waitFor("Browse by genre"); rule.mainClock.advanceTimeBy(800); rule.waitForIdle()
        assertTrue("the empty page is at its top", shows(words("Browse by genre")))
    }

    /** The first tap shows the page, whoever searched before; the second is for typing. */
    @Test fun aSecondTapOnSearchReadiesTheField() {
        into()
        val env = object : TouchEnv by graph { override var demo = true }
        RecentSearches.set(env, listOf("lowtide"))
        tap("Search"); waitFor("Recent searches"); rule.waitForIdle()
        field().assertIsNotFocused()
        tap("Search"); rule.waitForIdle(); field().assertIsFocused()
        RecentSearches.set(env, emptyList())
    }

    @Test fun myListIsSiftedByItsChips() {
        into(); rule.place("You", "Switch profile")
        find("My List")
        rule.onAllNodes(words("My List") and hasClickAction()).let { it.onLast().performSemanticsAction(SemanticsActions.OnClick) }
        waitFor("Titles"); waitFor(hasText("Not watched") and hasClickAction()); snap("my-list")
        tap(hasText("Series")); gone(hasContentDescription("A Quiet Harbour", substring = true)); snap("my-list-series")
        if (device == "tablet") {
            // However large the first of a short list stands, its Play button stays in the window.
            val play = rule.onAllNodes(hasText("Play") and hasClickAction()).onFirst().fetchSemanticsNode()
            val end = play.positionInRoot.y + play.size.height
            assertTrue("Play ends at $end", end < rule.onAllNodes(isRoot()).onFirst().fetchSemanticsNode().size.height)
        }
    }

    @Test fun aSwitchForAlertsTurnsAtOnceAndGoesBackWhenRefused() {
        val asked = ArrayList<Boolean?>()
        settingsOver(object : Catalog by graph.demoCatalog {
            override suspend fun notificationPrefs() = NotificationPrefs()
            override suspend fun setNotificationPrefs(enabled: Boolean?, nextUp: Boolean?): NotificationPrefs? { asked += enabled; throw SiloException(500, "no") }
        }, "Notifications")
        waitFor("New episodes of series you watch")
        val on = { rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState)).onFirst().fetchSemanticsNode().config[SemanticsProperties.ToggleableState].toString() }
        assertEquals("On", on()); tap(hasText("Alerts"))
        waitFor("save that to Silo"); rule.waitForIdle()
        assertEquals(listOf<Boolean?>(false), asked); assertEquals("the switch goes back", "On", on())
    }

    @Test fun aSignInEndedByMistakeComesBack() {
        val ended = ArrayList<String>()
        settingsOver(object : Catalog by graph.demoCatalog {
            override suspend fun loginSessions() = listOf(LoginSession("l1", "Kitchen tablet", current = false))
            override suspend fun endLoginSession(id: String) { ended += id }
        }, "Devices")
        rule.waitUntil(8_000) { rule.waitForIdle(); runCatching { rule.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(hasText("Kitchen tablet")) }.isSuccess }
        tap(hasText("Kitchen tablet")); waitFor("Sign it out"); tap(hasText("Sign it out"))
        waitFor("Kitchen tablet signed out"); gone(hasText("Kitchen tablet"))
        tap("Undo"); waitFor(hasText("Kitchen tablet")); assertEquals(emptyList<String>(), ended)
        tap(hasText("Kitchen tablet")); waitFor("Sign it out"); tap(hasText("Sign it out")); waitFor("Undo")
        rule.runOnUiThread { Notice.settle() }; rule.waitUntil(5_000) { rule.waitForIdle(); ended == listOf("l1") }
    }

    /** The app over [pages], its Settings open on [page]. */
    private fun settingsOver(pages: Catalog, page: String) {
        val env = object : TouchEnv by graph { override val catalog: Catalog get() = pages; override val demoCatalog: Catalog get() = pages }
        rule.runOnUiThread { rule.activity.setContentView(androidx.compose.ui.platform.ComposeView(rule.activity).apply { setContent { TouchApp(env) } }) }
        into()
        rule.place("You", "Switch profile")
        find("Settings"); tap(hasText("Settings")); waitFor("Search settings")
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText(page) and hasClickAction()); rule.waitForIdle(); tap(hasText(page))
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneRoundThreeTest : RoundThreeBase("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletRoundThreeTest : RoundThreeBase("tablet")

/** Kids mode, the searches of each profile, and what is kept when the app goes away. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LockTest {
    private val graph get() = RuntimeEnvironment.getApplication().graph
    @Before fun fresh() = clearTheTable()
    @After fun away() { Prefs.chooseKidsMode(""); KidsMode.apply(graph, false); clearTheTable() }

    private fun kids() { Prefs.chooseKidsMode("on"); KidsMode.apply(graph, true); assertTrue(KidsMode.on) }
    private fun open() = Nav(Gate.Library).apply { tab = Tab.Films; open(Page.Title("t1", "Test Pattern")); open(Page.Settings()); open(Page.Settings("kids")) }

    @Test fun aChildNeverFindsSettingsOpen() {
        kids()
        val left = open(); left.choose(Tab.Home); left.choose(Tab.Films)
        assertEquals("another tab and back", listOf<Page>(Page.Title("t1", "Test Pattern")), left.pages.toList())
        val away = open(); away.lock()
        assertEquals("out of sight and back", listOf<Page>(Page.Title("t1", "Test Pattern")), away.pages.toList())
        val saver = Nav.saver { Gate.Library }; val text = with(saver) { SaverScope { true }.save(open()) }!!
        assertEquals("ended by Android and back", listOf<Page>(Page.Title("t1", "Test Pattern")), saver.restore(text)!!.pages.toList())
    }

    @Test fun aGrownUpFindsSettingsAsTheyWereLeft() {
        val n = open(); n.choose(Tab.Home); n.choose(Tab.Films); n.lock()
        assertEquals(3, n.pages.size)
    }

    @Test fun eachProfileHasItsOwnSearchesAndSigningOutTakesAll() {
        val store = app.aurora.silo.InMemorySessionStore("test")
        val env = object : TouchEnv by graph { override val store: app.aurora.silo.SessionStore get() = store; override var demo = false }
        fun to(id: String) { store.profile = app.aurora.silo.Profile(id, id) }
        to("p1"); RecentSearches.note(env, "ninefold"); RecentSearches.note(env, "lowtide"); RecentSearches.note(env, "Ninefold")
        assertEquals("newest first, each once", listOf("Ninefold", "lowtide"), RecentSearches.all(env))
        to("p2"); assertEquals(emptyList<String>(), RecentSearches.all(env)); RecentSearches.note(env, "salt")
        to("p1"); assertEquals(2, RecentSearches.all(env).size)
        RecentSearches.forget(env)
        assertEquals(emptyList<String>(), RecentSearches.all(env)); to("p2"); assertEquals(emptyList<String>(), RecentSearches.all(env))
    }
}
