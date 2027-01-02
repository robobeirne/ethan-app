package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import app.aurora.silo.Item
import app.aurora.silo.lounge.Moments
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.player.MomentBook
import app.aurora.tv.ui.player.QuoteLines
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private val R = Key.DirectionRight
private val L = Key.DirectionLeft
private val U = Key.DirectionUp
private val D = Key.DirectionDown
private val OK = Key.Enter

/** Moments and the way back after a jump (0.58): saved from the bar, shown on the line, listed on pages of their own. */
@OptIn(ExperimentalTestApi::class)
class MomentsScreensTest : UseBase() {
    @Before fun clean() { graph.settings.momentsSaved = ""; graph.settings.moments = true; graph.settings.findLines = true }
    @After fun tidy() { graph.settings.momentsSaved = ""; graph.settings.moments = true; graph.settings.findLines = true }

    private val film = Item("m0", type = "movie", title = "Ninefold")
    private fun seed(vararg at: Pair<Double, String?>) {
        at.forEachIndexed { i, (sec, name) ->
            val (m, _) = MomentBook.save(graph.settings, film, sec, now = 1_000L + i)
            if (name != null) MomentBook.rename(graph.settings, m.id, name)
        }
    }

    @Test fun aMomentIsSavedFromTheBarAndStandsOnTheLine() {
        play("m0", 3005.0)
        keys(listOf(D), 600)
        assertTrue("the bar has the button: ${all()}", has("Moments"))
        click("Moments", 1500)
        assertTrue("on the one thing to do: ${focusedLabel()}", focusedLabel().startsWith("Save this moment"))
        assertTrue("with the name it would get: ${focusedLabel()}", "Moment at 50:" in focusedLabel())
        assertTrue(has("In this film") && has("Nothing saved here yet"))
        keys(listOf(OK), 900)
        val saved = MomentBook.all(graph.settings)
        assertEquals(1, saved.size)
        assertEquals("m0", saved[0].itemId)
        assertTrue("near where the film stood: ${saved[0].at}", saved[0].at in 3000.0..3030.0)
        assertTrue("said, and listed: ${all()}", has("Saved: Moment at 50:") && !has("Nothing saved here yet"))
        snap("058-moments-sheet")
        back(1200)
        assertEquals("Back closes the sheet and the bar has the focus", "Pause", focusedLabel())
        snap("058-moments-tick")
        keys(listOf(OK), 600)
    }

    @Test fun aMomentPlaysFromFiveSecondsBeforeAndTheWayBackStands() {
        seed(600.0 to "The storm breaks", 4200.0 to null)
        play("m0", 3005.0)
        keys(listOf(D), 600)
        click("Moments", 1500)
        keys(listOf(R), 500)
        assertTrue("Right reaches the list, in the film's order: ${focusedLabel()}", focusedLabel().startsWith("The storm breaks"))
        keys(listOf(OK), 1800)
        assertTrue("five seconds before: ${all().filter { ":" in it }}", all().any { it.startsWith("9:5") })
        assertTrue("the way back: ${all()}", has("Back to 50:"))
        assertFalse("which does not take the focus: ${focusedLabel()}", focusedLabel().startsWith("Back to"))
        snap("058-moments-undo")
        keys(listOf(U), 500)
        assertTrue("one press Up reaches it: ${focusedLabel()}", focusedLabel().startsWith("Back to 50:"))
        keys(listOf(OK), 1500)
        assertTrue("and one press returns: ${all().filter { ":" in it }}", all().any { it.startsWith("50:") })
        assertFalse(has("Back to 50:"))
    }

    @Test fun theWayBackGoesAfterEightSeconds() {
        seed(600.0 to null)
        play("m0", 3005.0)
        keys(listOf(D), 600)
        click("Moments", 1500)
        click("Moment at 10:00", 1500)
        assertTrue("${all()}", has("Back to 50:"))
        settle(app.aurora.silo.lounge.JumpUndo.STAYS_MS + 700)
        assertFalse("${all()}", has("Back to 50:"))
    }

    @Test fun aSkippedIntroCanBeTakenBack() {
        play("s0e1x2", 40.0)
        assertEquals("Skip intro", focusedLabel())
        keys(listOf(OK), 1500)
        assertTrue("where the skip left from: ${all()}", has("Back to 0:4"))
        snap("058-undo-after-skip")
    }

    @Test fun theMomentsPageListsTheNewestFirstAndRenamesAndRemoves() {
        seed(600.0 to "The storm breaks", 4200.0 to null, 95.0 to "First look at the harbour")
        show(Route.Moments)
        assertTrue("the newest first: ${focusedLabel()}", focusedLabel().startsWith("First look at the harbour"))
        assertTrue("it says what OK does: ${focusedLabel()}", focusedLabel().endsWith("OK plays from here."))
        assertTrue(has("Ninefold") && has("1:35"))
        snap("058-moments-page")
        keys(listOf(R), 400)
        assertEquals("Rename", focusedLabel())
        keys(listOf(R), 400)
        assertEquals("Remove", focusedLabel())
        keys(listOf(OK), 1200)
        assertTrue("it asks first: ${all()}", has("Remove “First look at the harbour”?"))
        assertEquals("and stands on the answer that loses nothing", "Keep it", focusedLabel())
        snap("058-moments-remove")
        keys(listOf(D, OK), 1500)
        assertEquals(2, MomentBook.all(graph.settings).size)
        assertFalse(has("First look at the harbour"))
        assertTrue("the focus is on a moment again: ${focusedLabel()}", focusedLabel().endsWith("OK plays from here."))
        // A new name, typed with the remote.
        keys(listOf(R, OK), 1500)
        assertTrue("${all()}", has("Name this moment"))
        listOf("e", "n", "d").forEach { k -> rule.onAllNodes(hasContentDescription(k) and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); settle(200) }
        snap("058-moments-rename")
        click("Save", 1500)
        assertTrue("${MomentBook.all(graph.settings).map { it.name }}", MomentBook.all(graph.settings).any { it.name == "end" })
        assertTrue(has("end"))
    }

    @Test fun okOnAMomentPlaysFromFiveSecondsBefore() {
        seed(600.0 to "The storm breaks")
        show(Route.Moments)
        keys(listOf(OK), 3500)
        assertEquals(listOf("Player"), panes())
        keys(listOf(D), 600)
        assertTrue("five seconds before ten minutes, and a few played since: ${all().filter { ":" in it }}", all().any { it.startsWith("9:5") || it.startsWith("10:0") })
        backOutOfPlayer()
        assertTrue("Back lands on the moment it was started from: ${focusedLabel()}", focusedLabel().startsWith("The storm breaks"))
    }
    @Test fun aTitlePageListsItsMoments() {
        seed(600.0 to "The storm breaks", 4200.0 to null)
        show(Route.Details("m0"))
        assertTrue("a tab of its own: ${all()}", has("Moments"))
        click("Moments", 1800)
        assertTrue("in the film's order: ${focusedLabel()}", focusedLabel().startsWith("The storm breaks"))
        assertTrue(has("Moment at 1:10:00"))
        snap("058-moments-title")
    }

    @Test fun aTitleWithNoneHasNoTab() {
        show(Route.Details("m0"))
        assertFalse("${all()}", has("Moments"))
    }

    @Test fun theLoungeHasATile() {
        seed(600.0 to null)
        show(Route.Lounge); settle(2000)
        var at = focusedLabel()
        for (k in List(4) { D } + List(6) { Key.DirectionRight } + List(6) { Key.DirectionLeft } + listOf(D) + List(6) { Key.DirectionRight }) { if (at.startsWith("Moments")) break; keys(listOf(k)); at = focusedLabel() }
        assertTrue("a door once something is saved: $at, ${all()}", at.startsWith("Moments") && has("1 saved"))
        settle(800); snap("058-moments-lounge")
        keys(listOf(OK), 1500)
        assertTrue("${all()}", all().any { "five seconds before" in it })
    }

    @Test fun withNothingSavedTheLoungeIsAsItWas() {
        show(Route.Lounge); settle(2000)
        assertFalse("${all()}", has("Moments"))
    }

    @Test fun switchedOffThePlayerHasNoButton() {
        seed(600.0 to null)
        graph.settings.moments = false; graph.settings.findLines = false
        play("m0", 3005.0)
        keys(listOf(D), 600)
        assertFalse("${all()}", has("Moments") || has("Find a line"))
    }

    @Test fun switchedOffTheTitlePageHasNoTab() {
        seed(600.0 to null)
        graph.settings.moments = false
        show(Route.Details("m0"))
        assertFalse(has("Moments"))
    }

    @Test fun theSwitchesAreFoundInSettings() {
        val rows = app.aurora.tv.ui.screens.SettingsPages.hubs.first { it.id == "watching" }.lines
        assertTrue(rows.containsAll(listOf("playback/moments", "playback/lines", "lights")))
        show(Route.SettingsPage(app.aurora.tv.ui.screens.FIND_SETTING))
        fun key(says: String) { rule.onAllNodes(hasContentDescription(says, ignoreCase = true) and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }
        fun ask(word: String) { repeat(14) { key("Delete") }; word.forEach { key(it.toString()) }; settle(900) }
        ask("bookmark"); assertTrue("bookmark finds Moments: ${all()}", has("Moments"))
        ask("quote"); assertTrue("quote finds Find a line: ${all()}", has("Find a line"))
        ask("lamps"); assertTrue("lamps finds House lights: ${all()}", has("House lights"))
        snap("058-settings-find-lamps")
        ask("hue"); assertTrue("hue finds the bridge: ${all()}", has("Philips Hue"))
    }

    @Test fun twoHundredAndNoMore() {
        repeat(Moments.MOST + 5) { i -> MomentBook.save(graph.settings, film, i * 7.0, now = i.toLong()) }
        assertEquals(Moments.MOST, MomentBook.all(graph.settings).size)
    }
}

/** Find a line (0.58): the lines of the subtitle as a list to search, with what is still to come kept out of sight. */
@OptIn(ExperimentalTestApi::class)
class QuotesScreensTest : UseBase() {
    @Before fun clean() { graph.settings.momentsSaved = ""; graph.settings.moments = true; graph.settings.findLines = true; QuoteLines.none = false }
    @After fun tidy() { QuoteLines.none = false; graph.settings.moments = true }

    private fun type(word: String) = word.forEach { k -> rule.onAllNodes(hasContentDescription("$k") and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); settle(250) }

    private fun open() {
        play("m0", 3005.0)
        keys(listOf(D), 600)
        click("Moments", 1500)
        click("Find a line", 2000)
    }

    @Test fun whatWasSaidLastStandsThereBeforeALetterIsTyped() {
        open()
        assertTrue("${all()}", has("Find a line") && has("Type a few letters") && has("Said last"))
        assertEquals("on the letters", "a", focusedLabel())
        val times = all().filter { Regex("\\d+:\\d\\d").matches(it) }
        assertTrue("nothing from after this minute: $times", times.isNotEmpty() && times.none { it.startsWith("5") && it > "50:05" || it.startsWith("1:") })
        assertFalse("and no door to later lines with nothing typed", has("Also later"))
        snap("058-lines-open")
    }

    @Test fun lettersFindLinesAndLaterOnesStayBehindOneRow() {
        open()
        type("door")
        assertTrue("${all()}", has("Said so far") && has("door"))
        val later = all().firstOrNull { it.startsWith("Also later in the film (") }
        assertTrue("later lines are counted and not shown: ${all()}", later != null)
        val shown = all().filter { Regex("\\d+:\\d\\d(:\\d\\d)?").matches(it) }
        assertTrue("only what was said by now: $shown", shown.isNotEmpty() && shown.none { it.count { c -> c == ':' } == 2 })
        snap("058-lines-found")
        click("Also later in the film", 900)
        assertTrue("now they show: ${all()}", all().any { Regex("1:\\d\\d:\\d\\d").matches(it) })
        snap("058-lines-later")
    }

    @Test fun aLineIsTwoSecondsAwayAndTheWayBackStands() {
        open()
        type("door")
        // Play goes from the letters to the list; here the first line is pressed.
        val first = all().first { it.contains(", at ") }
        click(first.substringBefore(", at "), 1800)
        assertFalse("the page has gone", has("Type a few letters"))
        assertTrue("the way back: ${all()}", has("Back to 50:"))
        snap("058-lines-jumped")
    }

    @Test fun capitalsAccentsAndPunctuationDoNotMatter() {
        open()
        type("cafe")
        assertTrue("${all()}", has("Café first"))
    }

    @Test fun nothingFoundSaysSo() {
        open()
        type("zzz")
        assertTrue("${all()}", has("No line has these letters."))
    }

    @Test fun pictureSubtitlesAreToldAndThePickerIsOffered() {
        QuoteLines.none = true
        open()
        assertTrue("${all()}", has("This needs text subtitles"))
        assertEquals("Sound and subtitles", focusedLabel())
        snap("058-lines-needs-text")
        keys(listOf(OK), 1500)
        assertTrue("the picker: ${all()}", has("Subtitles") && has("Sound"))
    }

    @Test fun withMomentsOffTheButtonOpensTheSearchItself() {
        graph.settings.moments = false
        play("m0", 3005.0)
        keys(listOf(D), 600)
        assertFalse(has("Moments"))
        click("Find a line", 2000)
        assertTrue("${all()}", has("Type a few letters"))
        back(1200)
        assertEquals("Back closes it", "Pause", focusedLabel())
    }
}
