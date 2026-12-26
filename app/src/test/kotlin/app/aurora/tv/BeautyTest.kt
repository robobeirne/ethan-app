package app.aurora.tv

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import app.aurora.silo.look.Looks
import app.aurora.tv.ui.components.FocusTrail
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.screens.hasPicture
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.Look
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private val R = Key.DirectionRight
private val D = Key.DirectionDown
private val OK = Key.Enter

/** The player as one hand would draw it: one margin, one white button, one shade, and a name that is always there. */
class PlayerBeautyTest : UseBase() {
    private fun length(id: String) = kotlinx.coroutines.runBlocking { graph.demoCatalog.watch(id) }.totalSeconds
    private fun left(text: String): Float = rule.onAllNodes(hasText(text) or hasContentDescription(text), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }.filter { it.width > 0 && it.left > 0 }.minOf { it.left } / rule.activity.resources.displayMetrics.density

    @Test fun theNameStandsOnTheAppsMarginFromTheStart() {
        play("m0", 600.0, 1600)
        snap("b-start")
        assertTrue("the film's name, drawn or typed: ${all()}", has("Ninefold"))
        keys(listOf(OK), 900)
        snap("b-bar")
        assertTrue("and in the bar: ${all()}", has("Ninefold"))
        assertEquals("the name and the page begin on one line", G.contentX.value, left("Ninefold"), 1.5f)
    }

    @Test fun theButtonIsWhiteInEveryLook() {
        rule.runOnUiThread { Look.film = true }
        try {
            for (spec in Looks.adults + Looks.children) {
                rule.runOnUiThread { Look.child(spec.id.takeIf { spec in Looks.children }); if (spec !in Looks.children) Look.id = spec.id }
                assertTrue("worn: ${Look.now.id}", Look.now.id.startsWith(spec.id))
                assertEquals(spec.id, Color.White, G.focus)
            }
        } finally { rule.runOnUiThread { Look.film = false; Look.child(null); graph.dress() } }
    }

    @Test fun thePlaybackSheetReadsLikeTheOthers() {
        play("m3", 600.0)
        keys(listOf(Key.Info), 1200)
        snap("b-sheet-speed")
        assertTrue("${all()}", has("How fast"))
        assertEquals("the parts hang on the margin", G.contentX.value, left("Speed"), 18f)
        keys(listOf(D, D, D, D), 700)
        snap("b-sheet-stream")
        assertTrue(focusedLabel(), focusedLabel().startsWith("Stream"))
    }

    @Test fun theNextCardCountsInItsButtonAlone() {
        play("s0e1x4", length("s0e1x4") - 9.0, 2500)
        snap("b-next")
        assertTrue(focusedLabel(), focusedLabel().startsWith("Next episode in"))
        assertEquals("the words on it stand still", 1, all().count { it == "Next episode in" })
        settle(3000); snap("b-next-later")
    }

    @Test fun theEndAsksWithThreeSmallMarks() {
        play("m3", length("m3") - 3.0, 9000)
        snap("b-end")
        assertTrue("${all()}", has("How was it?"))
        val marks = listOf("Not for me", "I like this", "Love this!").map { n -> rule.onAllNodes(hasContentDescription(n)).fetchSemanticsNodes().first().boundsInRoot }
        marks.forEach { assertEquals("round", it.width, it.height, 1f) }
        assertEquals("on one line", marks[0].top, marks[2].top, 1f)
        // Seen before they are read: the words come with focus.
        assertFalse(rule.onAllNodes(hasText("Not for me"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }
}

/** Settings, profiles and the three setup pages: choices with a picture of what they do. */
class PictureBeautyTest : UseBase() {
    @Test fun settingsShowWhatTheyDo() {
        show(Route.Main(Tab.Settings)); settle(1200)
        keys(listOf(R), 1200)
        snap("b-settings")
        val seen = linkedSetOf<String>()
        repeat(12) { keys(listOf(D), 300); seen += focusedLabel() }
        snap("b-settings-later")
        assertTrue("$seen", seen.size > 5)
        // Each of these changes what is seen, so each has its picture. A sleep of the server's own has none.
        listOf("intro", "recap", "next", "credits", "peek", "still", "titles", "cardscore", "text", "contrast", "motion", "saver", "tonight", "hide", "spoil").forEach { assertTrue(it, hasPicture(it)) }
        assertFalse(hasPicture("own-sound"))
    }

    private fun walk(page: String) {
        show(Route.SettingsPage(page)); settle(1000)
        repeat(30) { n -> keys(listOf(D), 200); if (n % 10 == 0) snap("b-page-$page-$n") }
        assertTrue(focusedLabel().isNotBlank())
    }
    @Test fun playbackPicturesDraw() = walk("playback")
    @Test fun languagePicturesDraw() = walk("language")
    @Test fun interfacePicturesDraw() = walk("interface")
    @Test fun titlePagesPicturesDraw() = walk("title-pages")
    @Test fun homePicturesDraw() = walk("home-screen")

    @Test fun theFacesArePainted() {
        graph.store.profile = null
        show(Route.Profiles); settle(1200)
        snap("b-profiles")
        assertTrue(has("Who’s watching?"))
    }

    @Test fun accessibilityIsFourLargeChoices() {
        show(Route.SettingsPage("accessibility")); settle(1000)
        snap("b-access")
        assertEquals("Text size, Normal", focusedLabel())
        keys(listOf(R), 600); assertEquals("Stronger contrast, Off", focusedLabel())
        assertTrue("its help follows: ${all()}", has("Quiet words come up to full strength"))
        keys(listOf(OK), 1000); assertTrue(graph.settings.strongContrast); assertEquals("Stronger contrast, On", focusedLabel())
        keys(listOf(R), 600); assertEquals("Reduce motion, Off", focusedLabel())
        keys(listOf(R), 600); assertTrue(focusedLabel(), focusedLabel().startsWith("Screensaver"))
        keys(listOf(OK), 900); assertEquals(1, FocusTrail.panels); back(700)
        assertTrue("Back from the list lands on its choice: ${focusedLabel()}", focusedLabel().startsWith("Screensaver"))
    }

    @Test fun kidsSetUpIsFourPictures() {
        show(Route.KidsSetup); settle(1500)
        snap("b-kids-off")
        assertEquals("Kids mode, Off", focusedLabel())
        keys(listOf(OK), 1500); keys(listOf(D, OK), 1500)
        snap("b-kids-on")
        assertEquals("Kids mode, On", focusedLabel())
        keys(listOf(R), 600); assertTrue(focusedLabel(), focusedLabel().startsWith("Ages, "))
        keys(listOf(R), 600); assertTrue(focusedLabel(), focusedLabel().startsWith("Place, "))
        keys(listOf(R), 600); assertEquals("Grown-ups’ door, A sum, no PIN yet", focusedLabel())
        keys(listOf(D), 600); assertTrue("Down reaches the way out: ${focusedLabel()}", focusedLabel().startsWith("Go to") || focusedLabel().startsWith("Open the full"))
        graph.settings.kidsMode = "auto"; rule.runOnUiThread { graph.kidsChanged() }
    }

    @Test fun theSubtitleSampleIsInTheAppsLetters() {
        show(Route.SubtitleStyle); settle(1200)
        snap("b-style")
        assertEquals("drawn in the app's letters, unless somebody chose another", "sans-serif", app.aurora.silo.SubtitleStyle().fontFamily)
    }

    @Test fun simpleSetUpIsTwoPictures() {
        show(Route.SimpleSetup); settle(1200)
        snap("b-simple")
        assertTrue(focusedLabel(), focusedLabel().startsWith("Simple mode, choose a PIN"))
        keys(listOf(Key.DirectionLeft), 600)
        assertEquals("The full app, on now", focusedLabel())
    }
}
