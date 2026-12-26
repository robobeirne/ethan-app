package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import app.aurora.silo.PlayRequest
import app.aurora.silo.Version
import app.aurora.tv.ui.components.Lettering
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Navigator
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.player.FailedCurtain
import app.aurora.tv.ui.player.JumpBack
import app.aurora.tv.ui.player.StreamFault
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val R = Key.DirectionRight
private val L = Key.DirectionLeft
private val U = Key.DirectionUp
private val D = Key.DirectionDown
private val OK = Key.Enter

/** The ways about in a film: back from a jump, the words on its buttons, the Menu key, a child's sheet and the next episode. */
@OptIn(ExperimentalTestApi::class)
class PlayerWaysTest : UseBase() {
    private fun kids(on: Boolean) { graph.settings.kidsMode = if (on) "on" else "off"; graph.kidsChanged() }

    @Test fun aLongJumpIsTakenBackWithOnePress() {
        play("m0", 3005.0)
        keys(listOf(D, U), 600)
        // The line steps further the longer it is held.
        rule.onRoot().performKeyInput { keyDown(R); advanceEventTime(6000); keyUp(R) }
        settle(300); keys(listOf(OK), 1500)
        snap("ways-jump")
        assertTrue("${all()}", has("Back to 50:"))
        assertFalse("it stands without the focus: ${focusedLabel()}", focusedLabel().startsWith("Back to 50:"))
        keys(listOf(U), 500)
        assertTrue("Up reaches it: ${focusedLabel()}", focusedLabel().startsWith("Back to 50:"))
        keys(listOf(OK), 1200)
        assertFalse("and is gone once used: ${all()}", all().any { it.startsWith("Back to 50:") })
        assertTrue("where it left from: ${all().filter { ":" in it }}", all().any { it.startsWith("50:") })
    }

    @Test fun theWayBackGoesByItself() {
        play("m0", 3005.0)
        keys(listOf(D, U), 600)
        rule.onRoot().performKeyInput { keyDown(R); advanceEventTime(6000); keyUp(R) }
        settle(300); keys(listOf(OK), 1200)
        assertTrue("${all()}", has("Back to 50:"))
        settle(JumpBack.STAYS_MS + 500)
        assertFalse("${all()}", has("Back to 50:"))
    }

    @Test fun okAfterALongJumpGoesOnMeaningPause() {
        play("m0", 3005.0)
        keys(listOf(D, U), 600)
        rule.onRoot().performKeyInput { keyDown(R); advanceEventTime(6000); keyUp(R) }
        settle(300); keys(listOf(OK), 1500)
        val at = all().filter { Regex("^\\d+:\\d\\d(:\\d\\d)?$").matches(it) }
        keys(listOf(OK), 900)
        assertTrue("the offer is not taken by a press meant for the film: ${all()}", has("Back to 50:"))
        assertTrue("and the film stays where the jump went: $at, ${all()}", all().none { it.startsWith("50:0") })
    }

    @Test fun aShortJumpOffersNothing() {
        play("m0", 3005.0); keys(listOf(D, U, R, OK), 1200)
        assertFalse("${all()}", has("Back to 50:"))
    }

    @Test fun anEpisodesButtonsKeepTheirWords() {
        play("s0e1x4", 900.0); keys(listOf(D), 900); snap("ways-episode-bar")
        val words = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("text") { true }, useUnmergedTree = true).fetchSemanticsNodes().flatMap { n -> n.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Text) { emptyList() }.map { it.text } }
        assertTrue("what plays next has its word: $words", "Next episode" in words)
        assertTrue("the picture alone says nothing", words.any { it == "Sound and subtitles" })
    }

    @Test fun menuOpensSoundAndSubtitles() {
        play("m0", 3000.0)
        keys(listOf(Key.Menu), 1000); snap("ways-menu")
        assertTrue("${all()}", has("Find subtitles online") && has("Sound"))
        keys(listOf(Key.Menu), 900)
        assertFalse("and closes it: ${all()}", has("Find subtitles online"))
        assertFalse("to the bare film it was opened over: ${all()}", has("Sleep timer"))
        keys(listOf(D), 600); keys(listOf(Key.Menu), 900)
        assertTrue("from the bar too", has("Find subtitles online"))
        back(900)
        assertTrue("and there it gives the bar back: ${all()}", has("Sleep timer") && !has("Find subtitles online"))
    }

    @Test fun aChildFetchesNoSubtitles() {
        kids(true)
        play("kf0", 3000.0); keys(listOf(Key.Menu), 1000); snap("ways-kids-sheet")
        assertTrue("${all()}", has("Subtitles"))
        assertFalse("${all()}", has("Find subtitles online"))
        kids(false)
    }

    @Test fun theCountIsOnTheButtonInTheLargestTextToo() {
        graph.settings.textSize = "largest"; app.aurora.tv.ui.theme.TextSize.now = app.aurora.tv.ui.theme.TextSize.entries.last()
        theCountIsOnTheButton()
    }

    @Test fun theCountIsOnTheButton() {
        play("s0e1x4", runBlocking { graph.demoCatalog.watch("s0e1x4") }.totalSeconds - 9.0, 2500)
        snap("ways-next-" + graph.settings.textSize)
        assertTrue("${all()}", all().any { it.startsWith("Next") && it.endsWith(" in") } && all().any { it.toIntOrNull() in 1..15 })
        // Whole on the pill: the words left the number its room.
        val number = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("number") { n -> n.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Text) { emptyList() }.any { it.text.toIntOrNull() in 1..15 } }, useUnmergedTree = true).fetchSemanticsNodes().first()
        assertTrue("${number.boundsInRoot}", number.boundsInRoot.width >= 36f)
        assertTrue(focusedLabel(), Regex("Next episode in \\d+").matches(focusedLabel()))
    }

    @Test fun aFailureSaysWhyAndLeadsOut() {
        assertEquals("Its picture is in 4K Dolby Vision, which is more than this Fire TV plays.", StreamFault.why(StreamFault.FILE, null, "video/dolby-vision", 3840))
        assertEquals("Its picture is in AV1, which is more than this Fire TV plays.", StreamFault.why(StreamFault.FILE, Version(fileId = "1", codecVideo = "av1", resolution = "1080p")))
        assertEquals("Its sound is in DTS, which this Fire TV has nothing to play with.", StreamFault.why(StreamFault.SOUND, Version(fileId = "1", codecAudio = "dts")))
        assertEquals("a line of cause, even where the form has no name", "Its picture is in a form this Fire TV can’t read.", StreamFault.why(StreamFault.FILE, null))
        assertEquals("Another version of it may play.", StreamFault.help(StreamFault.FILE, another = true, lower = true))
        assertNull(StreamFault.help(StreamFault.DROPPED, another = true, lower = true))
        val way = { w: String -> app.aurora.tv.ui.player.WayOn(w) {} }
        assertEquals("the same file is not offered again", listOf("other", "back"), app.aurora.tv.ui.player.mendFirst(StreamFault.FILE, way("other"), null, way("again"), null, way("back")).map { it.word })
        assertNull("the server is no fault of the file", StreamFault.why("Your sign-in has expired. Sign in again to continue.", Version(fileId = "1", codecVideo = "hevc")))
        val w = runBlocking { graph.demoCatalog.item("m7") }
        rule.setContent { androidx.compose.runtime.CompositionLocalProvider(LocalGraph provides graph, LocalNav provides Navigator(Route.Main())) {
            val mode = androidx.compose.ui.platform.LocalInputModeManager.current
            androidx.compose.runtime.LaunchedEffect(Unit) { mode.requestInputMode(androidx.compose.ui.input.InputMode.Keyboard) }
            FailedCurtain(w, StreamFault.FILE, w.versions, onLower = {}, why = "Its picture is in 4K HEVC, which is more than this Fire TV plays.", onRetry = {}, onBack = {})
        } }
        settle(2000); snap("ways-failed")
        assertTrue("${all()}", has("HEVC") && has("Back"))
        keys(listOf(R, R, R, R), 600)
        assertEquals("Back is always there, and last", "Back", focusedLabel())
    }
}

/** A film's own lettering, from its page into the film and up into the bar. */
@OptIn(ExperimentalTestApi::class)
class LetteringTest : UseBase() {
    /** The film's name as type: words on the screen, where its lettering has a description alone. */
    private fun typed(title: String) = rule.onAllNodes(androidx.compose.ui.test.hasText(title, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test fun theLetteringIsNeverTypedOnTheWayIn() {
        val film = runBlocking { graph.demoCatalog.item("m0") }
        show(Route.Details("m0"))
        assertNotNull("the page keeps what it drew", Lettering.of(graph.demoCatalog.imageUrl(film.logoUrl)!!))
        rule.mainClock.autoAdvance = false
        rule.onRoot().performKeyInput { pressKey(OK) }
        repeat(40) { i ->
            Thread.sleep(40); rule.mainClock.advanceTimeBy(100)
            if (i > 8) assertFalse("in type after ${i * 100} ms", typed(film.title))
        }
        rule.mainClock.autoAdvance = true
        settle(2000); keys(listOf(D), 900); snap("ways-lettering-bar")
        assertFalse("nor in the bar", typed(film.title))
        assertTrue("which names it", rule.onAllNodes(hasContentDescription(film.title, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun aFilmWithoutALogoIsNamedInType() {
        graph.features = graph.features.copy(titleArt = false)
        play("m0", 3000.0); keys(listOf(D), 900); snap("ways-typed-bar")
        assertTrue("${all()}", typed(runBlocking { graph.demoCatalog.item("m0") }.title))
    }
}
