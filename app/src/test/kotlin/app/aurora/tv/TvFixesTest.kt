package app.aurora.tv

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import app.aurora.silo.Item
import app.aurora.silo.ItemPage
import app.aurora.silo.PageInfo
import app.aurora.silo.Profile
import app.aurora.silo.SiloException
import app.aurora.tv.ui.components.friendly
import app.aurora.tv.ui.nav.Lift
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.screens.Paged
import app.aurora.tv.ui.screens.PagedCache
import app.aurora.tv.ui.screens.RowsMemo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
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

/**
 * 0.37.1: three things a Fire TV showed that no test here had. Play failed with words about the
 * network when the server had answered. A Kids list failed on a cursor. And a third of the
 * frames of a move between pages came late.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class TvFixesTest {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var graph: Graph

    @OptIn(coil3.annotation.DelicateCoilApi::class)
    @Before fun setUp() {
        coil3.SingletonImageLoader.reset()
        // An offer to undo from the test before would take this one's Menu key.
        app.aurora.tv.ui.components.Undo.flush()
        app.aurora.tv.ui.components.loaderDispatcher = kotlinx.coroutines.Dispatchers.Main
        graph = (ApplicationProvider.getApplicationContext<AuroraApp>()).graph
        graph.enterDemo(true)
        graph.settings.nextFilmRow = false
        graph.settings.onThisDay = false
        graph.settings.providerRow = false
        graph.settings.tonightStrip = false
        graph.store.profile = Profile("p1", "Alex", isPrimary = true)
        PagedCache.clear(); RowsMemo.clear(); Pulse.reset()
        Lift.keep(emptySet()); Lift.on = true; Lift.strained = false; graph.settings.pageLift = true
    }

    @After fun tearDown() { RowsMemo.clear(); Pulse.reset(); Lift.strained = false; Lift.keep(emptySet()) }

    private fun settle(ms: Long = 4000) {
        repeat((ms / 100).toInt()) { i ->
            Thread.sleep(100); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            if (i % 5 == 4) rule.onRoot().captureToImage()
        }
    }

    private fun panes(): List<String> = rule.onAllNodes(SemanticsMatcher("pane") { it.config.getOrNull(SemanticsProperties.PaneTitle) != null })
        .fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.PaneTitle) }

    // ---- An answer is never called a network fault ----

    @Test fun anAnswerTheAppCannotReadIsNotCalledANetworkFault() {
        val unread = friendly(SiloException(200, "watch/…, at versions[0].intro", SiloException.UNREADABLE))
        assertTrue(unread, "could not read the answer" in unread && "watch/…, at versions[0].intro" in unread)
        assertFalse(unread, "can’t reach" in unread || "network" in unread)
        val cut = friendly(SiloException(200, "playback/start", SiloException.CUT_SHORT))
        assertTrue(cut, "dropped while your Silo server was answering" in cut && "playback/start" in cut)
        // Any other answer from Silo is shown with its number, whatever the number.
        val odd = friendly(SiloException(304, "Not modified."))
        assertTrue(odd, "304" in odd && "can’t reach" !in odd)
        // The old words stay for what they are true of: no answer at all.
        assertTrue("can’t reach" in friendly(SiloException(0, "x")))
        assertTrue("can’t reach" in friendly(java.io.IOException("reset")))
        assertTrue("Silo refused this request (400)" in friendly(SiloException(400, "The cursor is malformed.", "https://silo.example/problems/invalid_cursor")))
    }

    // ---- A list stops asking with a cursor the server no longer takes ----

    @Test fun aGridStopsAskingWithACursorTheServerNoLongerTakes() {
        val first = ItemPage(listOf(Item(id = "a", type = "movie")), PageInfo(hasMore = true, nextCursor = "c1"))
        var asks = 0
        val stale = Paged(first, CoroutineScope(Dispatchers.Unconfined)) { asks++; throw SiloException(400, "The cursor is malformed.", "https://silo.example/problems/invalid_cursor") }
        assertEquals("the second page is asked for at once", 1, asks)
        stale.more(); stale.more()
        assertEquals("and never again with that cursor", 1, asks)
        assertEquals(listOf("a"), stale.items.map { it.id })

        // A dropped connection is another matter: the next look near the end asks again.
        var tries = 0
        val dropped = Paged(first, CoroutineScope(Dispatchers.Unconfined)) { if (tries++ == 0) throw java.io.IOException("reset") else ItemPage(listOf(Item(id = "b", type = "movie")), PageInfo(hasMore = false)) }
        dropped.more()
        assertEquals(2, tries)
        assertEquals(listOf("a", "b"), dropped.items.map { it.id })
    }

    // ---- One page blends at a time ----

    @Test fun thePageArrivingDrawsAboveOnTheWayInAndBeneathOnTheWayBack() {
        val card = TransformOrigin(0.3f, 0.8f)
        // Forward from depth 1 to depth 2: the new page is above the one it opens from.
        assertEquals(2f, Lift.spec(Lift.Turn.Open(card), depth = 2).targetContentZIndex, 0f)
        // Back from depth 2 to depth 1: the page uncovered is beneath the one that folds away, which kept its 2.
        assertEquals(1f, Lift.spec(Lift.Turn.Fold(card), depth = 1).targetContentZIndex, 0f)
        assertEquals(1f, Lift.spec(Lift.Turn.Fade, depth = 1).targetContentZIndex, 0f)
        assertTrue("the blend is a small part of the move", Lift.SEAM_MS * 3 <= Lift.OPEN_MS && Lift.SEAM_MS * 3 <= Lift.FOLD_MS)
    }

    @Test fun aDeviceThatCannotKeepTheMoveOnTheBeatGetsAShortFade() {
        val card = TransformOrigin(0.5f, 0.5f)
        Lift.put("details:m1", card)
        val live = setOf("main", "details:m1")
        Lift.judge(turns = Lift.STRAIN_TURNS - 1, percent = 60.0)
        assertFalse("too few moves to judge by", Lift.strained)
        Lift.judge(turns = 40, percent = 93.0)
        assertFalse("short of the bar is not strained", Lift.strained)
        Lift.judge(turns = 40, percent = null)
        assertFalse(Lift.strained)
        assertEquals(Lift.Turn.Open(card), Lift.turn("main", "details:m1", live))
        // What the Fire TV showed: 65.4% over a session's moves. The move gets lighter first, and goes only if that is too much as well.
        Lift.strained = false
        Lift.judge(turns = Lift.STRAIN_TURNS, percent = 65.4)
        assertEquals(1, Lift.step); assertFalse(Lift.strained)
        Lift.judge(turns = Lift.STRAIN_TURNS * 2, percent = 65.4)
        assertTrue(Lift.strained)
        assertEquals("pages fade from here on", Lift.Turn.Fade, Lift.turn("main", "details:m1", live))
        // Nothing more is counted, nothing changes.
        Lift.judge(turns = Lift.STRAIN_TURNS * 2, percent = 65.4)
        assertTrue(Lift.strained)
        val line = Pulse.lines(Pulse.Report(700, 2900, 20, 60, 100, 89.2, 4000, null, 83, turnPercent = 65.4, turns = 14, turnFrames = 300)).first { it.title == "Page turns" }
        assertTrue(line.help, "pages change with a short fade" in line.help)
    }

    @Test fun aPageOpensOverTheLastAndTheLastIsGoneOnceItIsCovered() {
        val id = runBlocking { graph.catalog.search("Fernhill").first().id }
        var link by mutableStateOf<Route?>(null)
        rule.setContent { AuroraRoot(graph, Route.Main(), link = link, onLinkUsed = { link = null }) }
        settle(5000)
        val home = panes()
        assertEquals("one page to begin with", listOf("Home"), home)
        Lift.put("details:$id", TransformOrigin(0.3f, 0.7f))
        rule.runOnUiThread { link = Route.Details(id) }
        settle(4000)
        // Home beneath is gone once the move ends: its name is no longer on the screen.
        assertEquals("the title's page shows, alone", listOf("Title page"), panes())
        assertEquals("the move was counted", 1L, Pulse.report().turns)
        // Back: the title's page folds away over Home, which is there whole beneath it.
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        settle(4000)
        assertEquals("the title's page is gone", home, panes())
        assertEquals("the way back is a move too", 2L, Pulse.report().turns)
    }

    // ---- 0.37.2: a film that loads plays, and Back lands on the page ----

    private fun focusedNode() = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().singleOrNull()
    private fun focusedLabel(): String = focusedNode()?.let { n ->
        n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: n.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: n.boundsInRoot.toString()
    } ?: "nothing"
    private fun inRail(): Boolean = focusedNode()?.let { it.boundsInRoot.left < 100f } == true
    private fun key(k: androidx.compose.ui.input.key.Key, after: Long = 1500) {
        rule.onRoot().performKeyInput { pressKey(k) }; settle(after)
    }
    private fun back(after: Long = 2500) { rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle(after) }

    /** The HDMI output dropping while the TV changes mode is no reason to pause. Headphones going is. A TV still gone after the wait is. */
    @Test fun theTvChangingModeDoesNotPauseTheFilm() {
        val hdmi = android.media.AudioDeviceInfo.TYPE_HDMI
        val arc = android.media.AudioDeviceInfo.TYPE_HDMI_ARC
        val bluetooth = android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
        val speaker = android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        assertEquals("the TV going waits", app.aurora.tv.ui.player.Outputs.Act.CheckLater, app.aurora.tv.ui.player.Outputs.removed(listOf(hdmi)))
        assertEquals("eARC is the TV too", app.aurora.tv.ui.player.Outputs.Act.CheckLater, app.aurora.tv.ui.player.Outputs.removed(listOf(29)))
        assertEquals("headphones going pauses at once", app.aurora.tv.ui.player.Outputs.Act.PauseNow, app.aurora.tv.ui.player.Outputs.removed(listOf(bluetooth)))
        assertEquals("headphones win over the TV", app.aurora.tv.ui.player.Outputs.Act.PauseNow, app.aurora.tv.ui.player.Outputs.removed(listOf(hdmi, bluetooth)))
        assertEquals("anything else is nothing", app.aurora.tv.ui.player.Outputs.Act.Nothing, app.aurora.tv.ui.player.Outputs.removed(listOf(speaker)))
        assertEquals(app.aurora.tv.ui.player.Outputs.Act.Nothing, app.aurora.tv.ui.player.Outputs.removed(emptyList()))
        // After the wait: back on HDMI or ARC, the film plays on. Still gone, it pauses.
        assertFalse(app.aurora.tv.ui.player.Outputs.tvStillGone(listOf(speaker, hdmi)))
        assertFalse(app.aurora.tv.ui.player.Outputs.tvStillGone(listOf(arc)))
        assertTrue(app.aurora.tv.ui.player.Outputs.tvStillGone(listOf(speaker)))
        assertTrue(app.aurora.tv.ui.player.Outputs.tvStillGone(listOf(bluetooth)))
        assertTrue("the wait outlasts a mode change", app.aurora.tv.ui.player.Outputs.HDMI_GRACE_MS >= 4_000)
    }

    /** The film buffer fits the memory the device gives the app: a third of it, inside Media3's own bounds. */
    @Test fun theFilmBufferFitsTheMemoryTheDeviceGives() {
        val mb = 1024L * 1024
        val budget = app.aurora.tv.ui.player.BufferBudget
        assertEquals("a stick that gives 192 MB holds 64 MB of film", (64 * mb).toInt(), budget.bytes(192 * mb))
        assertEquals("with the large heap, as much as leaves the app its pages", budget.MOST, budget.bytes(512 * mb))
        assertEquals("never under the least", budget.LEAST, budget.bytes(48 * mb))
        assertTrue("a third leaves the app its pages", budget.bytes(256 * mb) <= 256 * mb / 3)
        // The manifest asks for the large heap.
        val info = rule.activity.applicationInfo
        assertTrue("the app does not ask for the large heap", info.flags and android.content.pm.ApplicationInfo.FLAG_LARGE_HEAP != 0)
    }

    /** Away for a glance while it played: it plays on. Away longer, or paused when it left: it waits. */
    @Test fun aGlanceAwayDoesNotLeaveTheFilmPaused() {
        val away = app.aurora.tv.ui.player.Away
        assertTrue(away.playsOn(wasPlaying = true, awayMs = 1_200))
        assertFalse("paused when it left stays paused", away.playsOn(wasPlaying = false, awayMs = 1_200))
        assertFalse("gone for a minute waits", away.playsOn(wasPlaying = true, awayMs = 60_000))
        assertFalse(away.playsOn(wasPlaying = true, awayMs = away.GLANCE_MS))
        assertFalse("a clock that ran backwards waits", away.playsOn(wasPlaying = true, awayMs = -5))
    }

    /** The side rail turns focus away unless Left or Back asked for it. */
    @Test fun theRailTakesFocusOnlyWhenAskedFor() {
        rule.setContent { AuroraRoot(graph, Route.Main()) }
        settle(5000)
        assertFalse("Home opens on the page", inRail())
        val before = focusedLabel()
        // Something asks the rail's Settings row for focus without going through Left or Back, as a TV does when a page has lost focus.
        val rows = rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Settings")).fetchSemanticsNodes().filter { it.boundsInRoot.left < 100f }
        assertEquals("the rail's Settings row", 1, rows.size)
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Settings")).filterToOne(SemanticsMatcher("in the rail") { it.boundsInRoot.left < 100f })
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.RequestFocus)
        settle(1000)
        assertFalse("the rail took focus nobody offered it", inRail())
        assertEquals(before, focusedLabel())
        // Left with nothing further left still opens it, and Right goes back to the page.
        key(androidx.compose.ui.input.key.Key.DirectionLeft)
        assertTrue("Left did not open the rail: ${focusedLabel()}", inRail())
        key(androidx.compose.ui.input.key.Key.DirectionRight)
        assertFalse(inRail())
        // Back on the open rail closes it.
        key(androidx.compose.ui.input.key.Key.DirectionLeft)
        assertTrue(inRail())
        back()
        assertFalse("Back did not close the rail: ${focusedLabel()}", inRail())
    }

    /** Back never opens the side menu. On another page it goes Home. At the top of Home it asks once before leaving. */
    @Test fun backGoesHomeThenAsksBeforeLeavingAndNeverOpensTheRail() {
        rule.setContent { AuroraRoot(graph, Route.Main(app.aurora.tv.ui.nav.Tab.Films)) }
        settle(5000)
        assertEquals(listOf("Films"), panes())
        back()
        assertEquals("Back on Films goes Home", listOf("Home"), panes())
        assertFalse("Back opened the side menu: ${focusedLabel()}", inRail())
        assertTrue("Home has no focus after Back: ${focusedLabel()}", focusedNode() != null)
        assertFalse(rule.activity.isFinishing)
        // At the top of Home: one Back asks, and the app stays.
        back(1000)
        assertFalse(inRail())
        assertEquals("Press Back again to leave ${Brand.NAME}", app.aurora.tv.ui.components.Toast.message)
        assertFalse("one Back left the app", rule.activity.isFinishing)
        // The ask lapses: a Back much later asks again and does not leave.
        settle(app.aurora.tv.ui.screens.LEAVE_ASK_MS + 1500)
        back(1000)
        assertFalse("a late Back left the app", rule.activity.isFinishing)
        // Twice within the ask leaves.
        back(500)
        assertTrue("Back twice did not leave the app", rule.activity.isFinishing)
    }

    /** Back out of a film lands on the card it was started from. A second Back pressed in the same moment opens nothing. */
    @Test fun backFromAFilmLandsOnItsCardAndNotInTheRail() {
        rule.setContent { AuroraRoot(graph, Route.Main()) }
        settle(5000)
        key(androidx.compose.ui.input.key.Key.DirectionDown)
        val card = focusedLabel()
        assertFalse(inRail())
        fun leave(): Int { var n = 0; while ("Player" in panes() && n < 4) { back(1200); n++ }; return n }
        key(androidx.compose.ui.input.key.Key.Enter, 3000)
        assertEquals("the card plays at once", listOf("Player"), panes())
        leave(); settle(2000)
        assertEquals("Back from the film lands on its card", card, focusedLabel())
        assertFalse(inRail())

        // Again, and this time Back is pressed twice in a quarter of a second as the film is left.
        key(androidx.compose.ui.input.key.Key.Enter, 3000)
        assertEquals(listOf("Player"), panes())
        // The controls hide first, so the next Back leaves the film.
        while ("Player" in panes()) {
            rule.mainClock.autoAdvance = false
            rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
            rule.mainClock.advanceTimeBy(64)
            if ("Player" !in panes() || rule.onAllNodes(SemanticsMatcher("pane") { it.config.getOrNull(SemanticsProperties.PaneTitle) == "Home" }).fetchSemanticsNodes().isNotEmpty()) {
                // Home is there: the same wish, pressed again.
                rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
                rule.mainClock.autoAdvance = true
                break
            }
            rule.mainClock.autoAdvance = true
            settle(1200)
        }
        settle(3000)
        assertEquals("the film is left", listOf("Home"), panes())
        assertFalse("the second Back opened the side menu: ${focusedLabel()}", inRail())
        assertEquals(card, focusedLabel())
        // Once the page has settled, Back goes to the top of the page. The side menu stays shut.
        back()
        assertFalse("Back from a card down the page opened the side menu", inRail())
        assertFalse(rule.activity.isFinishing)
    }

    @Test fun theBufferIsCountedInSecondsOfThisStream() {
        val budget = app.aurora.tv.ui.player.BufferBudget.FULL
        val window = { kbps: Int? -> app.aurora.tv.ui.player.BufferBudget.windowMs(budget, kbps) }
        // A 29 Mbps film: the budget buys about 39 s, and a tenth is kept back.
        assertTrue("29 Mbps holds over half a minute: ${window(29_090)}", window(29_090) in 34_000..37_000)
        assertEquals("a light stream holds the longest window", app.aurora.tv.ui.player.BufferBudget.LONGEST_MS, window(5_707))
        assertEquals("a very heavy stream still holds twelve seconds", app.aurora.tv.ui.player.BufferBudget.SHORTEST_MS, window(120_000))
        assertEquals(app.aurora.tv.ui.player.BufferBudget.UNKNOWN_MS, window(null))
        // The window always fits the budget, and the cap sits above the budget and under the heap.
        listOf(9_000, 29_090, 60_000, 90_000).forEach { k -> assertTrue("$k kbps fits", window(k).toLong() * k / 8 <= budget || window(k) == app.aurora.tv.ui.player.BufferBudget.SHORTEST_MS) }
        val heap = 512L * 1024 * 1024
        val cap = app.aurora.tv.ui.player.BufferBudget.cap(heap)
        assertTrue("the cap leaves room for the app: $cap", cap > budget && cap < heap * 6 / 10)
        assertTrue("a wait is counted before a restart", app.aurora.tv.ui.player.Stuck.AFTER_MS < app.aurora.tv.ui.player.Stuck.REOPEN_MS)
    }
}
