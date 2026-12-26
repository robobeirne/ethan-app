package app.aurora.tv

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import app.aurora.silo.Profile
import app.aurora.tv.ui.components.Undo
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.screens.YouMemo
import app.aurora.tv.ui.theme.TextSize
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows

private val R = Key.DirectionRight
private val L = Key.DirectionLeft
private val U = Key.DirectionUp
private val D = Key.DirectionDown
private val OK = Key.Enter

/** Round eight, in a film: which button takes OK, where the way back waits, and what a closed sheet leaves. */
class RoundEightPlayerTest : UseBase() {
    @Before @After fun asNew() { graph.settings.skipRecap = "ask"; graph.settings.skipIntro = "ask"; graph.settings.look = "aurora"; graph.settings.kidsMode = "off"; graph.kidsChanged() }
    /** Words drawn on the screen, where a bare icon has a description alone. */
    private fun words() = rule.onAllNodes(SemanticsMatcher("text") { true }, useUnmergedTree = true).fetchSemanticsNodes().flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }

    @Test fun onlySkipIntroTakesOkUnasked() {
        play("s0e1x4", 40.0); settle(500)
        assertEquals("Skip intro", focusedLabel())
        keys(listOf(OK), 900)
        assertFalse("${all()}", has("Skip intro"))
    }

    @Test fun skipRecapWaitsOneUpAway() {
        play("s0e1x4", 3.0); settle(300); snap("r8-recap")
        assertTrue("${all()}", has("Skip recap"))
        assertFalse("without the focus: ${focusedLabel()}", focusedLabel() == "Skip recap")
        keys(listOf(U), 400)
        assertEquals("Skip recap", focusedLabel())
        back(400)
        assertFalse("Back lets go of it, and the film stays", focusedLabel() == "Skip recap"); assertTrue("${panes()}", "Player" in panes())
        keys(listOf(U, OK), 900)
        assertFalse("${all()}", has("Skip recap"))
    }

    @Test fun okPausesWhileTheWayBackIsOffered() {
        graph.settings.skipIntro = "auto"
        play("s0e1x4", 40.0, 1500)
        var n = 0; while (!has("Watch the intro") && n++ < 30) settle(100)
        assertTrue("${all()}", has("Watch the intro")); snap("r8-skipped")
        assertFalse("without the focus: ${focusedLabel()}", focusedLabel() == "Watch the intro")
        keys(listOf(OK), 700)
        assertTrue("the intro did not start again: ${words().filter { ":" in it }}", words().none { it.startsWith("0:") })
        assertTrue("and the film stands: ${all()}", has("Play"))
    }

    @Test fun aSheetOpenedFromTheBareFilmGivesItBack() {
        play("m0", 3000.0)
        for (key in listOf(Key.Menu, Key.Info)) {
            keys(listOf(key), 1000); assertTrue("$key: ${all()}", has("Sound") || has("Speed"))
            back(900)
            assertFalse("$key leaves the bare film: ${all()}", has("Sleep timer")); assertTrue("${panes()}", "Player" in panes())
        }
        keys(listOf(D), 600); assertTrue(has("Sleep timer"))
        keys(listOf(Key.Menu), 900); back(900)
        assertTrue("from the bar it gives the bar back: ${all()}", has("Sleep timer"))
    }

    @Test fun nextEpisodeKeepsItsWordInEveryLookAndSize() {
        play("s0e1x4", 900.0)
        val looks = app.aurora.silo.look.Looks.every
        for (size in listOf("normal", TextSize.entries.last().name.lowercase())) for (l in looks) {
            rule.runOnUiThread { graph.settings.textSize = size; graph.settings.look = l.id; graph.dress() }
            keys(listOf(D), 300)
            assertTrue("$size ${l.id}: ${words()}", "Next episode" in words())
            val bar = setOf("Next episode", "Sound and subtitles", "Episodes", "Chapters", "Playback", "Sleep timer")
            assertEquals("cut in ${l.id}, $size", emptySet<String>(), cut().filter { it in bar }.toSet())
            // In focus a bare button says its word, and that has its room too.
            keys(listOf(R, R, R, R), 200)
            assertEquals("cut in focus in ${l.id}, $size", emptySet<String>(), cut().filter { it in bar }.toSet())
            if (l.id == "aurora") snap("r8-bar-$size")
            back(300)
        }
    }
}

/** Round eight, on the pages: one meaning for Menu, a shorter way to another profile, and one door to each room. */
class RoundEightPagesTest : UseBase() {
    private val alex = Profile("p1", "Alex", isPrimary = true)
    @Before @After fun asNew() {
        Undo.flush(); YouMemo.last = null; YouMemo.profile = null; graph.standIn = null
        graph.store.profile = alex; graph.settings.kidsMode = "auto"; graph.settings.kidsPin = ""; graph.settings.pinOffered = false; graph.settings.leftBySum = false; graph.settings.recentSearches = ""; graph.kidsChanged()
    }

    @Test fun menuIsAMenuWhereNothingHasOne() {
        show(Route.Main(Tab.Search)); settle(1500)
        val at = focusedLabel(); var back = 0
        rule.runOnUiThread { Undo.after("Removed from My List") { back++ } }; settle(600); snap("r8-undo-line")
        assertTrue("${all()}", has("Press Menu for Undo"))
        keys(listOf(Key.Menu), 900); snap("r8-undo-menu")
        assertEquals("one press takes nothing back", 0, back); assertEquals("Undo", focusedLabel())
        keys(listOf(OK), 900)
        assertEquals(1, back); assertEquals("and focus is where it was", at, focusedLabel())
    }

    @Test fun threePressesSwitchTheProfile() {
        show(Route.Main()); settle(1800)
        keys(listOf(L, Key.Menu), 900); snap("r8-switch")
        assertTrue("${all()}", has("Switch profile")); assertEquals("the others alone, the first in focus", "Sam", focusedLabel().substringBefore(","))
        keys(listOf(D, OK), 2500)
        assertEquals("p3", graph.store.profile?.id)
        assertTrue("a slip can be taken back: ${Undo.text}", Undo.text != null)
        assertTrue("focus is on the new Home, not in the menu: ${focusedLabel()}", focused().size == 1 && !focusedLabel().startsWith("Jamie"))
        rule.runOnUiThread { Undo.take() }; settle(1500); assertEquals("p1", graph.store.profile?.id)
    }

    private fun switchAndBack(page: Route) {
        show(page); settle(2000)
        // What had the focus last before the menu: Left on a title page can pass its tabs first.
        var at = focusedLabel()
        repeat(4) { if (!focusedLabel().contains(", selected")) { at = focusedLabel(); keys(listOf(L), 900) } }
        val row = focusedLabel(); assertTrue("in the menu: $row", row.contains(", selected"))
        keys(listOf(Key.Menu), 900); assertTrue("${all()}", has("Switch profile") && has("Jamie")); back(1500)
        assertEquals("Back finds the row of the menu", row, focusedLabel())
        // Down to the child, whose profile asks for a PIN first: Back from that is no loss either.
        keys(listOf(Key.Menu), 900); keys(listOf(D, D), 400); assertTrue(focusedLabel(), focusedLabel().startsWith("Kids")); keys(listOf(OK), 1200)
        assertTrue("the question has the focus: ${focusedLabel()}", has("Set a PIN for grown-ups?") && focusedLabel().startsWith("Choose a PIN")); back(1500)
        assertEquals("nor does the question lose it", row, focusedLabel())
        assertEquals("p1", graph.store.profile?.id)
        keys(listOf(R), 900)
        assertEquals("and Right is the page again", at, focusedLabel())
    }

    @Test fun backFromTheSwitchFindsTheMenuAndThenThePage() = switchAndBack(Route.Main())
    @Test fun soItDoesOnATitlePage() = switchAndBack(Route.Details("m0"))

    @Test fun yourPageSaysSwitchProfileAndUpIsTheNextFace() {
        show(Route.Main(Tab.You)); settle(2500); snap("r8-you")
        assertTrue("${all()}", all().any { it == "Switch profile" })
        keys(listOf(U), 600)
        assertTrue("one Up from the first door: ${focusedLabel()}", focusedLabel().startsWith("Sam"))
    }

    @Test fun menuOnATitlePageMarksItInTwo() {
        show(Route.Details("m0")); settle(2000)
        keys(listOf(Key.Menu), 900); snap("r8-title-menu")
        assertTrue("${focusedLabel()}", focusedLabel().startsWith("Mark as"))
        // A search for a trailer may find none, so it stands under what always works.
        val at = all(); assertTrue("$at", at.indexOf("Play without saving to history") in 0 until at.indexOf("Look for a trailer"))
        back(900); assertTrue("Back closes it: ${focusedLabel()}", focusedLabel().startsWith("Resume") || focusedLabel().startsWith("Play"))
        val was = runBlocking { graph.catalog.item("m0") }.played
        keys(listOf(Key.Menu, OK), 1500)
        assertEquals(!was, runBlocking { graph.catalog.item("m0") }.played)
        keys(listOf(Key.Menu), 900); assertTrue("now Undo is first: ${focusedLabel()}", focusedLabel().startsWith("Undo"))
        keys(listOf(OK), 1500); assertEquals(was, runBlocking { graph.catalog.item("m0") }.played)
    }

    @Test fun aSeriesPageNeverOpensOnTheMarkForEveryEpisode() {
        show(Route.Details("s0")); settle(2000); keys(listOf(Key.Menu), 900); snap("r8-series-menu")
        assertFalse(focusedLabel(), focusedLabel().startsWith("Mark every"))
        keys(listOf(D), 400); assertTrue("one line down: ${focusedLabel()}", focusedLabel().startsWith("Mark every"))
    }

    @Test fun categoriesHasOneDoorToARoom() {
        show(Route.Categories()); settle(2500); snap("r8-categories")
        assertTrue("${all()}", all().any { it == "Films" } && all().any { it == "Series" })
        assertFalse("${all()}", all().any { it == "All films" || it == "All series" })
    }

    @Test fun searchSpeaksOfVoiceOnlyWhereThereIsOne() {
        show(Route.Main(Tab.Search)); settle(1200)
        assertFalse("${all()}", has("Say it"))
    }

    @Test fun searchTakesASpokenSearchWhereItCan() {
        val pm = Shadows.shadowOf(rule.activity.packageManager)
        val c = ComponentName("com.example.speech", "com.example.speech.Ask")
        pm.addActivityIfNotPresent(c); pm.addIntentFilterForActivity(c, IntentFilter(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply { addCategory(Intent.CATEGORY_DEFAULT) })
        show(Route.Main(Tab.Search)); settle(1200); snap("r8-search-voice")
        assertTrue("${all()}", has("Say it"))
        rule.runOnUiThread { graph.settings.textSize = "largest"; graph.dress() }; settle(900); snap("r8-search-voice-largest")
        assertFalse("whole at the largest text: ${cut()}", "Say it" in cut() || "Type on your phone" in cut())
        repeat(8) { if (!focusedLabel().startsWith("Say it")) keys(listOf(D), 300) }
        assertEquals("the remote reaches it", "Say it", focusedLabel())
    }
}
