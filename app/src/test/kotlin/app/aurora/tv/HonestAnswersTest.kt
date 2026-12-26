package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import app.aurora.silo.Catalog
import app.aurora.silo.DemoCatalog
import app.aurora.silo.Item
import app.aurora.silo.RequestMedia
import app.aurora.silo.SectionSetting
import app.aurora.silo.SettingKeys
import app.aurora.silo.SiloException
import app.aurora.silo.SubtitleStyle
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.Undo
import app.aurora.tv.ui.nav.BrowseFilter
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.screens.PinTries
import app.aurora.tv.ui.screens.SearchMemo
import app.aurora.tv.ui.screens.SettingsMemo
import app.aurora.tv.ui.screens.SimpleLock
import app.aurora.tv.ui.screens.pinClock
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The demo's library behind a link that breaks: [reads] or [writes] fail as they do when nobody answers. */
private class Patchy(val inner: DemoCatalog) : Catalog by inner {
    var reads = true; var writes = true; var lookups = true
    /** How long the server takes over a profile's settings. */
    var wait = 0L
    private fun gone(ok: Boolean) { if (!ok) throw SiloException(0, "offline") }
    override suspend fun profiles() = gone(reads).let { inner.profiles() }
    override suspend fun profileSettings(keys: List<String>) = kotlinx.coroutines.delay(wait).let { gone(reads) }.let { inner.profileSettings(keys) }
    override suspend fun saveProfileSetting(key: String, value: JsonElement) = gone(writes).let { inner.saveProfileSetting(key, value) }
    override suspend fun saveHomeRows(rows: List<SectionSetting>) = gone(writes).let { inner.saveHomeRows(rows) }
    override suspend fun resetHomeRows() = gone(writes).let { inner.resetHomeRows() }
    override suspend fun saveSubtitleStyle(style: SubtitleStyle) = gone(writes).let { inner.saveSubtitleStyle(style) }
    override suspend fun home() = gone(reads).let { inner.home() }
    override suspend fun query(q: app.aurora.silo.CatalogQuery) = gone(reads).let { inner.query(q) }
    override suspend fun cancelRequest(id: String) = gone(writes).let { inner.cancelRequest(id) }
    override suspend fun searchRequests(text: String): List<RequestMedia> = gone(lookups).let { inner.searchRequests(text) }
}

abstract class HonestBase : ScreensBase() {
    private lateinit var patchy: Patchy
    protected var reads: Boolean get() = patchy.reads; set(v) { patchy.reads = v }
    protected var wait: Long get() = patchy.wait; set(v) { patchy.wait = v }
    protected var writes: Boolean get() = patchy.writes; set(v) { patchy.writes = v }
    protected var lookups: Boolean get() = patchy.lookups; set(v) { patchy.lookups = v }

    @Before fun link() {
        patchy = Patchy(DemoCatalog(0)); graph.standIn = patchy
        SettingsMemo.values.clear(); SettingsMemo.pages.clear(); SearchMemo.clear()
        graph.settings.kidsMode = "off"; graph.settings.kidsPin = ""; graph.settings.pinTries = ""; graph.kidsChanged()
    }
    @After fun unlink() { graph.standIn = null; pinClock = { System.currentTimeMillis() }; SearchMemo.clear(); graph.settings.kidsMode = "off"; graph.settings.kidsPin = ""; graph.kidsChanged() }

    protected fun has(text: String) = rule.onAllNodesWithText(text, substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
    protected fun texts(): List<String> = rule.onAllNodes(SemanticsMatcher("any text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true)
        .fetchSemanticsNodes().flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }
    protected fun click(text: String, ms: Long = 1200) { rule.onAllNodesWithText(text, substring = true)[0].performSemanticsAction(SemanticsActions.OnClick); settle(ms) }
    protected fun kept(key: String) = runBlocking { (graph.catalog.profileSettings(listOf(key))[key] as? JsonPrimitive)?.content }
}

/** Settings say when the server is gone, put back what it could not be told, and hold one switch for autoplay. */
class HonestSettingsTest : HonestBase() {
    @Test fun aLostServerIsSaidAndItsRowsAreGreyedNotGone() {
        reads = false
        show(Route.SettingsPage("playback")); settle(800)
        snap("s-server-gone")
        assertTrue("${texts()}", has("Couldn’t reach your server") && has("Try again"))
        assertTrue("what the server keeps holds its place", has("Preferred quality"))
        assertTrue("what this Fire TV keeps still works", has("Skip intros"))
        reads = true
        click("Couldn’t reach your server", 2000)
        assertFalse("an answer takes the line away", has("Couldn’t reach your server"))
        assertTrue(has("Preferred quality"))
    }

    @Test fun noPageClaimsToBeEmptyWhenNobodyAnswered() {
        reads = false
        show(Route.SettingsPage("devices")); settle(800)
        assertTrue(has("Couldn’t reach your server"))
        assertFalse("${texts()}", has("No devices yet"))
    }

    private fun find(text: String) { scroller().performScrollToNode(androidx.compose.ui.test.hasText(text, substring = true)); settle(400) }

    @Test fun oneSwitchForTheNextEpisodeAndOkFlipsItInPlace() {
        graph.settings.nextCountdown = 10
        show(Route.SettingsPage("playback")); settle(800); find("Play the next episode")
        assertEquals("one switch", 1, texts().count { it == "Play the next episode" })
        assertTrue("its countdown stands under it", has("Count down for"))
        click("Play the next episode")
        assertEquals("no list opens for two values", 0, app.aurora.tv.ui.components.FocusTrail.panels)
        assertEquals("false", kept(SettingKeys.AUTO_NEXT))
        assertFalse("off, there is no countdown to set", has("Count down for"))
        click("Play the next episode")
        assertEquals("true", kept(SettingKeys.AUTO_NEXT))
        assertTrue(graph.settings.nextCountdown > 0)
    }

    @Test fun anOldCountdownOfZeroCountsAsOffUntilSwitchedOn() {
        graph.settings.nextCountdown = 0
        show(Route.SettingsPage("playback")); settle(800)
        find("Play the next episode")
        assertFalse(has("Count down for"))
        click("Play the next episode")
        assertEquals(10, graph.settings.nextCountdown)
    }

    @Test fun aSettingTheServerWasNotToldGoesBackAndSaysSo() {
        graph.settings.themeMusic = true
        show(Route.SettingsPage("title-pages")); settle(800)
        writes = false
        click("Theme music", 800)
        assertTrue("the old value is back", graph.settings.themeMusic)
        assertEquals("Couldn’t reach your server. “Theme music” is as it was.", Toast.message)
    }

    @Test fun aSubtitleStyleThatWasNotKeptGoesBack() {
        val was = runBlocking { graph.catalog.subtitleStyle() }.fontSize
        show(Route.SubtitleStyle); settle(800)
        writes = false
        click("Size"); click(if (was == "small") "Largest" else "Small", 800)
        assertTrue("${Toast.message}", Toast.message.orEmpty().startsWith("Couldn’t reach your server"))
        assertEquals(was, runBlocking { graph.catalog.subtitleStyle() }.fontSize)
    }
}

/** Home rows, requests and Search: nothing changes on the page that did not change on the server, and Undo stands by. */
class HonestChangesTest : HonestBase() {
    /** The eye at the end of the row: one press, no panel. */
    private fun hideTopPicks() {
        rule.onNode(androidx.compose.ui.test.hasContentDescription("OK hides Top Picks for You", substring = true)).performSemanticsAction(SemanticsActions.OnClick); settle(1200)
    }

    @Test fun aRowThatCouldNotBeHiddenComesBack() {
        show(Route.HomeRows); settle(800)
        writes = false
        hideTopPicks()
        assertFalse("${texts()}", texts().any { it == "Hidden" })
        assertEquals("Couldn’t reach your server. Your rows are as they were.", Toast.message)
    }

    @Test fun resettingTheRowsCanBeUndone() {
        show(Route.HomeRows); settle(800)
        hideTopPicks()
        assertTrue(runBlocking { graph.catalog.homeRowSettings() }.any { it.hidden })
        scroller().performScrollToEnd()
        click("Reset to the server’s layout", 1500)
        assertFalse(runBlocking { graph.catalog.homeRowSettings() }.any { it.hidden })
        assertEquals("Your rows follow the server’s layout again", Undo.text)
        rule.runOnUiThread { Undo.take() }; settle(1500)
        assertTrue("the profile's own layout is back", runBlocking { graph.catalog.homeRowSettings() }.any { it.hidden })
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.performScrollToEnd() {
        repeat(4) { performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 2000f) }; settle(300) }
    }

    @Test fun deletingARowYouMadeCanBeUndone() {
        graph.settings.ownRows = OwnRows.save(listOf(OwnRow("Friday night", BrowseFilter(type = "movie"), posters = false)))
        show(Route.HomeRows); settle(800)
        scroller().performScrollToEnd()
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Change Friday night")).performSemanticsAction(SemanticsActions.OnClick); settle(1200); click("Delete this row")
        assertTrue(OwnRows.parse(graph.settings.ownRows).isEmpty())
        rule.runOnUiThread { Undo.take() }; settle(600)
        assertEquals("Friday night", OwnRows.parse(graph.settings.ownRows).single().name)
        graph.settings.ownRows = ""
    }

    @Test fun searchPromisesOnlyWhatItShowsAndSaysWhenAskingFailed() {
        lookups = false
        graph.pendingSearch = "qzx"
        show(Route.Main(Tab.Search)); settle(2000)
        snap("s-search-empty-failed")
        assertTrue("${texts()}", has("“qzx” isn’t on your server"))
        assertFalse(has("Your server can fetch these"))
        assertTrue(has("Couldn’t ask what your server can fetch"))
        lookups = true
        click("Try again", 1800)
        assertFalse(has("Couldn’t ask what your server can fetch"))
        assertTrue("there is somewhere to go from here", has("Browse by genre"))
    }

    @Test fun backLeavesTheResultsThenThePageAndTheNextVisitIsFresh() {
        graph.pendingSearch = "meridian"
        show(Route.Main(Tab.Search)); settle(1500)
        keys(listOf(Key.MediaPlayPause), 1500)
        assertTrue("focus is on a result: ${focusedLabel()}", focusedLabel().contains("Meridian"))
        back(1000)
        assertEquals("first Back: the keys", "a", focusedLabel())
        assertTrue(has("meridian"))
        back(1000)
        assertFalse("second Back: the page goes", "Search" in panes())
        keys(listOf(Key.DirectionLeft), 900)
        repeat(3) { if (!focusedLabel().startsWith("Search")) keys(listOf(Key.DirectionUp), 400) }
        keys(listOf(Key.DirectionCenter), 1800)
        assertTrue("on Search again: ${panes()}", "Search" in panes())
        assertFalse("with an empty box: ${texts()}", texts().any { it == "meridian" })
    }

    @Test fun aResultKeepsTheSearchAndItsPlace() {
        graph.pendingSearch = "meridian"
        show(Route.Main(Tab.Search)); settle(1500)
        keys(listOf(Key.MediaPlayPause), 1500)
        val at = focusedLabel()
        keys(listOf(Key.DirectionCenter), 2000); assertFalse("a result opened", "Search" in panes())
        // Box sets and people come in above the titles a moment later: the focus stays on the title all the same.
        back(2000)
        assertTrue("the word is there: ${texts()}", texts().any { it == "meridian" })
        assertEquals("and the result has the focus", at, focusedLabel())
    }

    @Test fun deleteIsNextToTheLettersAndTheTopRowComesRound() {
        show(Route.Main(Tab.Search)); settle(1200)
        assertEquals("a", focusedLabel())
        keys(listOf(Key.DirectionUp), 400)
        assertEquals("up from the first row comes round to the last", "5", focusedLabel())
        keys(List(6) { Key.DirectionRight }, 400)
        assertTrue("right of the letters: ${focusedLabel()}", focusedLabel() in listOf("Space", "Delete"))
    }
}

/** The door out of Kids mode: a sum, or a PIN, and either closes for a while against guessing. */
class KidsGateTest : HonestBase() {
    private fun gate() {
        graph.settings.kidsMode = "on"; graph.kidsChanged()
        show(Route.Main(Tab.Home)); settle(1500)
        click("Grown-ups")
    }

    /** The gate stands in a window of its own, so its keys are pressed by name. */
    private fun digit(d: String) { rule.onNode(androidx.compose.ui.test.hasContentDescription(d) and androidx.compose.ui.test.hasClickAction()).performSemanticsAction(SemanticsActions.OnClick); settle(100) }

    @Test fun aPinStandsBeforeTheSettingsAndFiveWrongOnesCloseIt() {
        var now = 1_000_000L; pinClock = { now }
        graph.settings.kidsPin = SimpleLock.hash("2580")
        gate()
        assertTrue("${texts()}", has("Enter the grown-ups’ PIN"))
        snap("s-kids-pin")
        repeat(PinTries.FREE) { repeat(4) { digit("1") } }
        assertTrue("${texts()}", has("Too many tries"))
        snap("s-kids-pin-closed")
        assertFalse(graph.grownUp)
        now += PinTries.FIRST_MS + 1; settle(2500)
        assertTrue("the pad opens again by itself: ${texts()}", has("Enter the grown-ups’ PIN") || has("Wrong PIN"))
    }

    @Test fun theSumClosesAfterThreeWrongAnswers() {
        gate()
        repeat(PinTries.SUM_FREE) { repeat(2) { digit("1") } } // 11 is never the answer
        assertTrue("${texts()}", has("Too many tries"))
        assertFalse(graph.grownUp)
    }

    @Test fun kidsHomeWearsTheChildsPlaceFromTheStart() {
        graph.settings.kidsLook = "sea"
        graph.settings.kidsMode = "on"
        show(Route.Main(Tab.Home)); settle(800)
        assertEquals("sea", app.aurora.tv.ui.theme.Look.now.id)
    }

    @Test fun theSetUpPageSaysWhatItIsAndIsNot() {
        show(Route.KidsSetup); settle(1200)
        snap("s-kids-setup")
        val seen = texts()
        // A tile speaks as one thing, so its words are read as they are drawn.
        listOf("It is a filter, not a lock", "Grown-ups’ door", "Place").forEach { word -> assertTrue("$word is not in $seen", seen.any { it.contains(word) }) }
    }
}
