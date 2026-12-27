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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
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
import app.aurora.tv.ui.player.ThinLine
import app.aurora.tv.ui.player.ThinLinePage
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
@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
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
            assertFalse("no button on the curtain, step $n", has("Skip intro") || said("Skip intro"))
            settle(50)
        }
        settle(1500)
        assertTrue("then the film, with the button", has("Skip intro") || said("Skip intro"))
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
        assertEquals("Skip intro", focusedLabel())
        keys(listOf(D), 600)
        assertEquals("Down brings the controls all the same", "Pause", focusedLabel())
        keys(listOf(U), 300)
        assertEquals("one press up is Skip, whatever lies between", "Skip intro", focusedLabel())
        keys(listOf(D), 300)
        assertTrue("Down from it to the time bar: ${focusedLabel()}", focusedLabel().startsWith("Time bar"))
        keys(listOf(U), 300)
        assertEquals("and Up to Skip again", "Skip intro", focusedLabel())
        keys(listOf(OK), 1200)
        assertFalse("pressed, it goes", has("Skip intro"))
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
        assertTrue("one press, and the sheet is still open", has("How subtitles look"))
        assertTrue(focusedLabel().startsWith("French"))
        click("English")
        assertEquals("the pick is kept for next time", true, SubtitleMemory.last(rule.activity, "p1")?.startsWith("en"))
    }

    /** One rule for the whole sheet: the arrows only move, OK picks, and Back goes one step out. No key undoes another. */
    @Test fun aSizeIsPickedFromAShortListAndTheArrowsOnlyMove() {
        play("m0", 3000.0)
        keys(listOf(Key.Captions), 800)
        keys(listOf(R, R), 200)
        assertEquals("the size row", "Size, Large", focusedLabel())
        keys(listOf(R), 200); assertEquals("Right changes nothing", "Size, Large", focusedLabel())
        keys(listOf(L), 200); assertFalse("Left leaves the column: ${focusedLabel()}", focusedLabel().startsWith("Size"))
        keys(listOf(R), 300)
        if (focusedLabel() != "Size, Large") keys(listOf(U, U), 200)
        assertEquals("Size, Large", focusedLabel())
        keys(listOf(OK), 500)
        assertTrue("the list opens on the one in use: ${focusedLabel()}", focusedLabel().startsWith("Large, chosen, "))
        keys(listOf(D, OK), 500)
        assertTrue("the pick is said and the list stays: ${focusedLabel()}", focusedLabel().startsWith("Extra large, chosen, "))
        mainClock(600); mainClock(600)
        assertEquals("saved once the presses stop", "xlarge", runBlocking { graph.demoCatalog.subtitleStyle() }.fontSize)
        remoteBack(600)
        assertEquals("Back is the row again", "Size, Extra large", focusedLabel())
        assertTrue("and the sheet still stands", has("How subtitles look"))
        remoteBack(600)
        assertFalse("Back again closes it", has("How subtitles look"))
    }

    @Test fun aListSaysWhichOneIsChosen() {
        play("m0", 3000.0)
        keys(listOf(Key.Captions), 800)
        keys(listOf(OK), 500)
        assertTrue(focusedLabel(), Regex("English.*, chosen, 2 of 4").matches(focusedLabel()))
        keys(listOf(U), 300)
        assertEquals("Off, 1 of 4", focusedLabel())
    }

    /** Speed, picture, sleep and the rest all leave the sheet where it is. Back closes it. */
    @Test fun everyPickLeavesTheSheetOpen() {
        play("m0", 3000.0)
        keys(listOf(Key.Info), 800)
        fun open(what: String) = assertTrue("$what leaves the sheet open", has("Voices"))
        pick("1.25×"); open("a speed")
        click("Picture"); click("Fill"); open("the picture")
        click("Sleep timer"); pick("30 min"); open("the sleep timer")
        remoteBack(800)
        assertFalse("Back closes it", has("Voices"))
        assertFalse("to the bare film it was opened over", said("Time bar"))
    }

    /** The remote's own keys work with a sheet open: they put it away, or change it for theirs. */
    @Test fun theKeysWorkWithASheetOpen() {
        play("m0", 3000.0)
        keys(listOf(Key.Info), 800); assertTrue(has("Voices"))
        keys(listOf(Key.Captions), 800)
        assertTrue("the subtitles key changes the sheet", has("How subtitles look")); assertFalse(has("Voices"))
        keys(listOf(Key.Captions), 800)
        assertFalse("and again puts it away", has("How subtitles look"))
        keys(listOf(Key.Info), 800); assertTrue(has("Voices"))
        keys(listOf(Key.MediaFastForward), 200)
        assertFalse("a jump puts it away", has("Voices"))
        assertTrue("and is seen on the time bar: ${focusedLabel()}", focusedLabel().startsWith("Time bar"))
        keys(listOf(Key.MediaNext), 200)
        assertEquals("Nothing follows this film.", Toast.message)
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
        if (!has("Voices")) keys(listOf(Key.Info), 800)
        click("Autoplay"); pick("After 20 seconds")
        assertEquals("The next episode starts by itself after 20 seconds", Toast.message)
        assertEquals(JsonPrimitive(true), held())
        assertEquals(20, graph.settings.nextCountdown)
    }

    private fun length(id: String) = runBlocking { graph.demoCatalog.watch(id) }.totalSeconds

    /** The switch is on the card itself. Off means off: the last frame stands with the card on it until somebody presses. */
    @Test fun autoplayOffWaitsOnTheLastFrame() {
        play("s0e1x4", length("s0e1x4") - 8, 2500)
        assertTrue("the card counts: ${focusedLabel()}", focusedLabel().startsWith("Next episode in"))
        keys(listOf(D), 300)
        assertEquals("Autoplay, on", focusedLabel())
        keys(listOf(OK), 500)
        assertEquals("Autoplay, off", focusedLabel())
        settle(9000)
        assertTrue("still the player: ${panes()}", "Player" in panes())
        assertEquals("Play next episode", focusedLabel())
        settle(12000)
        assertEquals("and it goes on waiting", "Play next episode", focusedLabel())
        keys(listOf(OK), 3000)
        assertFalse("OK plays it", has("Play next episode"))
        keys(listOf(D), 600)
        assertTrue("the next one is on", has("Ballast")); assertTrue(runs())
    }

    @Test fun afterTheCreditsTheNextOneWaitsForAPress() {
        play("s0e1x4", length("s0e1x4") - 8, 2500)
        click("Watch credits", 9000)
        assertEquals("nothing starts by itself after that", "Play next episode", focusedLabel())
        assertFalse("nothing in the player holds Back any more: one press leaves", rule.activity.onBackPressedDispatcher.hasEnabledCallbacks())
    }

    // ---- the opening

    /** From the title page the player opens on that page's picture and name: there is no black frame, and no frame without the name. */
    @Test fun thePictureAndTheNameStandFromTheFirstFrame() {
        show(Route.Details("m0")); settle(1500)
        fun mid(): Float { val p = rule.onRoot().captureToImage().toPixelMap(); var s = 0f; var n = 0; for (x in p.width / 2 until p.width step 40) for (y in 40 until p.height / 2 step 40) { s += p[x, y].luminance(); n++ }; return s / n }
        val page = mid()
        rule.mainClock.autoAdvance = false
        rule.onRoot().performKeyInput { pressKey(OK) }
        repeat(24) { i ->
            Thread.sleep(60); rule.mainClock.advanceTimeBy(100)
            val now = mid()
            assertTrue("frame $i is lit: $now against the page's $page", now > page * 0.2f)
            assertTrue("frame $i has the name", said("Ninefold") || has("Ninefold"))
        }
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
        assertTrue(has("This Fire TV can’t play this file."))
        assertEquals("the same file would fail the same way: another comes first", "Try another version", focusedLabel())
        keys(listOf(OK), 200); assertEquals("the only other one is taken at once", files[1].fileId, picked?.fileId)
        keys(listOf(R, OK), 200); assertEquals(1, lower)
    }

    @Test fun oneFileOffersNoOther() {
        val w = item("m0")
        page { FailedCurtain(w, StreamFault.DROPPED, w.versions, playing = null, onRetry = {}, onBack = {}) }
        assertFalse(has("Try another version") || has("Lower quality"))
    }

    @Test fun anExpiredSignInOffersToSignIn() {
        var signIn = 0
        page { FailedCurtain(item("m0"), "Your sign-in has expired. Sign in again to continue.", onSignIn = { signIn++ }, onRetry = {}, onBack = {}) }
        assertEquals("Sign in", focusedLabel())
        assertFalse("asking again mends nothing", has("Try again"))
        keys(listOf(OK), 200); assertEquals(1, signIn)
    }

    /** 0.54: the line is too slow for the best file. One question, the lighter file first. */
    @Test fun aThinLineIsAskedAboutOnce() {
        val w = item("m0").let { i -> i.copy(versions = listOf(i.versions[0].copy(resolution = "2160p", hdr = true), i.versions[0].copy(fileId = "light", resolution = "1080p", hdr = false, bitrate = 9_000_000))) }
        val device = graph.device.let { it.copy(capabilities = it.capabilities.copy(maxResolution = "2160p")) }
        fun on(line: Int?) = ThinLine.of(w, device, null, app.aurora.silo.lounge.VersionPick.BEST, line)
        assertEquals("a line nobody measured asks nothing", null, on(null)); assertEquals("a fast one neither", null, on(60_000))
        assertEquals("a file picked by hand is one file", null, ThinLine.of(w.copy(versions = w.versions.take(1)), device, null, app.aurora.silo.lounge.VersionPick.BEST, 30_000))
        val thin = on(30_000)!!
        assertEquals("Play 1080p" to "Play 4K HDR anyway", thin.words); assertTrue(thin.carried)
        var said: String? = null; var back = 0
        page { ThinLinePage(w, thin, onAnswer = { said = it }, onBack = { back++ }) }
        assertTrue(has("The best file needs 42 Mbps. Your connection brings 30 Mbps."))
        assertEquals("Play 1080p", focusedLabel())
        keys(listOf(OK), 200); assertEquals(app.aurora.silo.lounge.VersionPick.LIGHTER, said)
        keys(listOf(R, OK), 200); assertEquals(app.aurora.silo.lounge.VersionPick.ANYWAY, said)
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; assertEquals(1, back)
    }

    @Test fun aNextEpisodeNobodyCouldNameIsLookedForAgain() {
        var again = 0
        page { NextMissing(item("s0e1x4"), looking = false, tries = 0, onRetry = { again++ }, onBack = {}) }
        assertTrue(has("Couldn’t find the next episode"))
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
