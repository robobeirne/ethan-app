package app.aurora.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.silo.SettingKeys
import app.aurora.silo.Version
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Navigator
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.player.FailedCurtain
import app.aurora.tv.ui.player.LoadingCurtain
import app.aurora.tv.ui.player.NextMissing
import app.aurora.tv.ui.player.OpeningWait
import app.aurora.tv.ui.player.StreamFault
import app.aurora.tv.ui.player.SubtitleMemory
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private val R = Key.DirectionRight
private val L = Key.DirectionLeft
private val U = Key.DirectionUp
private val D = Key.DirectionDown
private val OK = Key.Enter

/** The player with the remote in hand: how a film opens, what each key does, and what is said when the server is slow or silent. */
class PlayerTenTest : ScreensBase() {
    private fun play(id: String, at: Double? = null, ms: Long = 3000) { rule.setContent { AuroraRoot(graph, Route.Player(PlayRequest(id, startAt = at))) }; settle(ms) }
    private fun has(text: String) = rule.onAllNodes(hasText(text, substring = true, ignoreCase = true)).fetchSemanticsNodes().isNotEmpty()
    private fun said(text: String) = rule.onAllNodes(hasContentDescription(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    private fun click(text: String, after: Long = 800) {
        rule.onAllNodes((hasText(text, substring = true) or hasContentDescription(text, substring = true)) and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); settle(after)
    }
    /** Presses the choice which says this and nothing more: "Off" under Autoplay, not the sleep timer's tab. */
    private fun pick(text: String, after: Long = 800) {
        val only = androidx.compose.ui.test.SemanticsMatcher("only $text") { n ->
            (n.config.getOrNull(SemanticsProperties.Text)?.map { it.text } ?: n.config.getOrNull(SemanticsProperties.ContentDescription)) == listOf(text)
        }
        rule.onAllNodes(only and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); settle(after)
    }
    /** The player saves on the main thread's own clock, which stands still in a test until it is moved. */
    private fun mainClock(ms: Long) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms)); settle(300) }
    private fun item(id: String): Item = runBlocking { graph.demoCatalog.item(id) }
    /** Whether the film runs, read from the one button which says so. */
    private fun runs() = said("Pause").also { if (!it) assertTrue("the controls are up", said("Play")) }
    /** Where the time bar stands, in seconds. */
    private fun at(): Int = Regex("Time bar\\. (?:(\\d+) hours?)?,? ?(?:(\\d+) minutes?)?,? ?(?:(\\d+) seconds?)?").find(focusedLabel())!!.groupValues.drop(1).map { it.toIntOrNull() ?: 0 }.let { (h, m, s) -> h * 3600 + m * 60 + s }

    // ---- how it opens

    /** Frame by frame, so nothing runs ahead: the button to skip the intro waits for the picture. */
    @Test fun nothingStandsOnTheCurtain() {
        rule.mainClock.autoAdvance = false
        rule.setContent { AuroraRoot(graph, Route.Player(PlayRequest("s0e1x2", startAt = 40.0))) }
        var n = 0
        while (!has("The Flood Line") && n++ < 60) settle(100)
        assertTrue("the curtain names the episode", has("The Flood Line"))
        // Through the whole wait and the whole fade: while the curtain's name is up, no button stands on it.
        n = 0
        while (!said("Time bar") && n++ < 60) {
            assertFalse("no button on the curtain, step $n", has("Skip Intro") || said("Skip Intro"))
            settle(50)
        }
        settle(1500)
        assertTrue("then the film, with the button", has("Skip Intro") || said("Skip Intro"))
        assertTrue("and the line", said("Time bar"))
    }

    @Test fun aFilmOpensWithItsNameAndLineAndNoButtons() {
        play("m0", 3000.0, 2500)
        assertTrue("the line is up", said("Time bar"))
        assertTrue("and the name", said("Ninefold") || has("Ninefold"))
        assertFalse("no button to press", said("Pause") || said("Playback"))
        settle(5000)
        assertFalse("then the picture is clean", said("Time bar"))
    }

    @Test fun skipTakesTheFocusAtTheStart() {
        play("s0e1x2", 40.0)
        assertEquals("Skip Intro", focusedLabel())
        keys(listOf(D), 600)
        assertEquals("Down brings the controls all the same", "Pause", focusedLabel())
        keys(listOf(U), 300)
        assertTrue("Up to the time bar: ${focusedLabel()}", focusedLabel().startsWith("Time bar"))
        keys(listOf(U), 300)
        assertEquals("and Up again to Skip", "Skip Intro", focusedLabel())
        keys(listOf(OK), 1200)
        assertFalse("pressed, it goes", has("Skip Intro"))
    }

    @Test fun downBringsTheControlsFromACleanPicture() {
        play("m0", 3000.0, 7500)
        assertFalse(said("Time bar"))
        keys(listOf(D), 600)
        assertEquals("Pause", focusedLabel())
    }

    // ---- keys

    @Test fun playPlaysAndPausePauses() {
        play("m0", 3000.0)
        keys(listOf(Key.MediaPlay), 500)
        assertTrue("Play on a running film leaves it running", runs())
        keys(listOf(Key.MediaPause), 500)
        assertFalse("Pause stops it", runs())
        keys(listOf(Key.MediaPause), 500)
        assertFalse("and never starts it", runs())
        keys(listOf(Key.MediaPlay), 500)
        assertTrue("Play starts it", runs())
        keys(listOf(Key.MediaPlayPause), 500)
        assertFalse("the key which is both does the other", runs())
    }

    @Test fun theArrowsFollowTheChosenInterval() {
        play("m0", 3000.0)
        rule.runOnUiThread { graph.features = graph.features.copy(skipBackSeconds = 5, skipForwardSeconds = 45) }
        keys(listOf(Key.MediaPause), 300)
        keys(listOf(U), 200)
        val from = at()
        keys(listOf(R), 0); assertEquals(from + 45, at())
        // Past the time in which presses add up to a hold.
        Thread.sleep(400)
        keys(listOf(L), 0); assertEquals(from + 40, at())
    }

    // ---- sound and subtitles

    @Test fun theLastLanguageIsTheFirstRowAndTheSheetStays() {
        SubtitleMemory.keep(rule.activity, "p1", "fr")
        play("m0", 3000.0)
        keys(listOf(Key.Captions), 800)
        assertTrue("focus is on it: ${focusedLabel()}", focusedLabel().startsWith("French"))
        keys(listOf(OK), 800)
        assertTrue("one press, and the sheet is still open", has("How they look"))
        assertTrue(focusedLabel().startsWith("French"))
        click("English")
        assertEquals("the pick is kept for next time", true, SubtitleMemory.last(rule.activity, "p1")?.startsWith("en"))
    }

    @Test fun leftMakesSubtitlesSmallerAndRightBigger() {
        play("m0", 3000.0)
        keys(listOf(Key.Captions), 800)
        keys(listOf(R, R), 200)
        assertTrue("the size row: ${focusedLabel()}", focusedLabel().startsWith("Size, Large"))
        keys(listOf(R), 200); assertTrue(focusedLabel(), focusedLabel().startsWith("Size, Extra large"))
        keys(listOf(L, L), 200); assertTrue(focusedLabel(), focusedLabel().startsWith("Size, Medium"))
        mainClock(600); mainClock(600)
        assertEquals("saved once the presses stop", "medium", runBlocking { graph.demoCatalog.subtitleStyle() }.fontSize)
    }

    // ---- episodes

    @Test fun theSeasonOnShowHasTheFocusAndThePlayingEpisodeClosesTheStrip() {
        play("s0e1x4", 900.0)
        keys(listOf(D), 300)
        click("Episodes", 2000)
        assertTrue("on the episode playing: ${focusedLabel()}", focusedLabel().endsWith("now playing"))
        keys(listOf(U), 400)
        assertEquals("Season 1", focusedLabel())
        keys(listOf(R, OK), 1500)
        assertEquals("the chip keeps the focus", "Season 2", focusedLabel())
        keys(listOf(D, U), 400)
        assertEquals("and has it again on the way back", "Season 2", focusedLabel())
        keys(listOf(L, OK), 1500); keys(listOf(D), 500)
        assertTrue(focusedLabel(), focusedLabel().endsWith("now playing"))
        keys(listOf(OK), 1200)
        assertFalse("the strip closes", said("now playing"))
        assertTrue("and the same episode runs on", runs())
    }

    // ---- autoplay

    @Test fun autoplaySaysOnlyWhatIsTrue() {
        play("s0e1x4", 900.0)
        fun held() = runBlocking { graph.demoCatalog.profileSettings(listOf(SettingKeys.AUTO_NEXT)) }[SettingKeys.AUTO_NEXT]
        keys(listOf(Key.Info), 800)
        click("Autoplay")
        pick("Off")
        assertEquals("The next episode waits for you", Toast.message)
        assertEquals("the switch Settings shows went with it", JsonPrimitive(false), held())
        if (!has("Sleep timer")) keys(listOf(Key.Info), 800)
        click("Autoplay"); pick("After 20 seconds")
        assertEquals("The next episode starts by itself after 20 seconds", Toast.message)
        assertEquals(JsonPrimitive(true), held())
        assertEquals(20, graph.settings.nextCountdown)
    }

    // ---- slow, silent and broken servers

    private fun page(content: @Composable () -> Unit) {
        rule.setContent { CompositionLocalProvider(LocalGraph provides graph, LocalNav provides Navigator(Route.Main())) {
            val mode = androidx.compose.ui.platform.LocalInputModeManager.current
            androidx.compose.runtime.DisposableEffect(Unit) { mode.requestInputMode(androidx.compose.ui.input.InputMode.Keyboard); onDispose { } }
            content()
        } }; settle(1500)
    }

    @Test fun aSlowOpeningIsSaidAndThenGivesAWayOut() {
        var waited by mutableLongStateOf(0L); var again = 0; var left = 0
        val w = item("m0")
        page { LoadingCurtain(w, waitedMs = waited, onRetry = { again++ }, onBack = { left++ }) }
        assertFalse(has("server"))
        rule.runOnUiThread { waited = OpeningWait.SAY_MS }; settle(500)
        assertTrue(has("Your server is preparing this")); assertFalse(has("Try again"))
        rule.runOnUiThread { waited = OpeningWait.OFFER_MS }; settle(500)
        assertEquals("Try again", focusedLabel())
        keys(listOf(OK), 200); keys(listOf(R, OK), 200)
        assertEquals(1, again); assertEquals(1, left)
    }

    @Test fun aFileWhichWontPlayOffersTheOthers() {
        val w = item("m7"); var picked: Version? = null; var lower = 0
        val files = w.versions
        assertEquals("the demo film has two", 2, files.size)
        page { FailedCurtain(w, StreamFault.FILE, files, playing = files[0].fileId, onVersion = { picked = it }, onLower = { lower++ }, onRetry = {}, onBack = {}) }
        assertTrue(has("This Fire TV can't play this file."))
        assertEquals("Try again", focusedLabel())
        keys(listOf(R), 200); assertEquals("Try another version", focusedLabel())
        keys(listOf(OK), 200); assertEquals("the only other one is taken at once", files[1].fileId, picked?.fileId)
        keys(listOf(R, OK), 200); assertEquals(1, lower)
    }

    @Test fun oneFileOffersNoOther() {
        val w = item("m0")
        page { FailedCurtain(w, StreamFault.DROPPED, w.versions, playing = null, onRetry = {}, onBack = {}) }
        assertFalse(has("Try another version") || has("Lower quality"))
    }

    @Test fun aNextEpisodeNobodyCouldNameIsLookedForAgain() {
        var again = 0
        page { NextMissing(item("s0e1x4"), looking = false, tries = 0, onRetry = { again++ }, onBack = {}) }
        assertTrue(has("Couldn't find the next episode"))
        assertEquals("Try again", focusedLabel())
        keys(listOf(OK), 200)
        assertEquals(1, again)
    }

    /** The last button of the row ends short of the margin. One that reaches it has been cut to fit. */
    private fun wholeRow(last: String) {
        val b = rule.onAllNodes(hasContentDescription(last, substring = true) and hasClickAction()).onFirst().fetchSemanticsNode().boundsInRoot
        val edge = rule.activity.resources.displayMetrics.let { it.widthPixels - 48 * it.density }
        assertTrue("$last ends at ${b.right}, the margin is $edge", b.right < edge - 1f)
    }

    @Test fun noButtonOnTheRowIsCut() {
        play("s0e1x2", 300.0, 9000)
        keys(listOf(D), 900); wholeRow("Playback")
        click("Playback"); pick("1.25×"); back(900)
        if (!said("Playback, 1.25×")) keys(listOf(D), 900)
        wholeRow("Playback, 1.25×")
        snap("p-episode-bar-speed")
    }
}
