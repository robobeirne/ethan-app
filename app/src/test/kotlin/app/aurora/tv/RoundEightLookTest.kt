package app.aurora.tv

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.aurora.silo.look.Cut
import app.aurora.silo.look.Looks
import app.aurora.tv.ui.components.MARK
import app.aurora.tv.ui.nav.Lift
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.player.HOLDS
import app.aurora.tv.ui.player.darkOf
import app.aurora.tv.ui.player.footAlpha
import app.aurora.tv.ui.screens.hasPicture
import app.aurora.tv.ui.theme.CutShape
import app.aurora.tv.ui.theme.Look
import app.aurora.tv.ui.theme.contrast
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** The eighth round of the beauty audit: what each fault looked like, and that it is gone. */
@OptIn(ExperimentalTestApi::class)
class RoundEightLookTest : UseBase() {
    @After fun calm() { Lift.strained = false; Lift.aloft = false; graph.settings.look = "aurora"; graph.settings.kidsMode = "off"; graph.settings.reduceMotion = false; Look.film = false; Look.stage = false; Look.child(null) }
    private fun wear(id: String) { graph.settings.look = id; graph.dress() }
    private val d get() = rule.activity.resources.displayMetrics.density
    private fun boxes(t: String) = rule.onAllNodes(hasText(t) or hasContentDescription(t), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }.filter { it.width > 0 && it.height > 0 }

    /** A title on its way to its page knows where that page will stand it: the place worked out before the press is the place it gets. */
    private fun landsWhereItAimed() {
        show(Route.Main(Tab.Home))
        keys(listOf(Key.DirectionDown), 900)
        var checked = 0; val said = ArrayList<String>()
        for (step in listOf(emptyList(), listOf(Key.DirectionRight), listOf(Key.DirectionDown), listOf(Key.DirectionRight), listOf(Key.DirectionRight))) {
            keys(step, 900); Lift.aimed = null
            keys(listOf(Key.Enter), 2500)
            val aimed = Lift.aimed; val at = Lift.landing
            if (nav() && aimed != null && at != null) {
                checked++; val off = abs(aimed.top - at.top) / d
                said += "${focusedLabel()}: aimed ${aimed.top / d}, landed ${at.top / d}, $aimed $at"
                if (off > 3f) org.junit.Assert.fail(said.joinToString("\n"))
            }
            back(1500)
        }
        assertTrue("some titles flew: $said", checked >= 2)
    }
    private fun nav() = panes().none { it == "Player" }
    @Test fun aTitleLandsWhereItAimed() = landsWhereItAimed()
    @Test fun aTitleLandsWhereItAimedInAFramedLook() { wear("classic"); landsWhereItAimed() }

    /** The page keeps the room of its last row while that row is on its way: nothing on it moves when it comes. */
    @Test fun aFilmsPageStandsStillAsItsRowArrives() {
        Lift.landing = null
        rule.mainClock.autoAdvance = false
        rule.setContent { AuroraRoot(graph, Route.Details("m3")) }
        val tops = HashSet<Int>()
        repeat(60) { Thread.sleep(30); rule.mainClock.advanceTimeBy(50); rule.waitForIdle(); Lift.landing?.let { tops += (it.top / d).toInt() } }
        rule.mainClock.autoAdvance = true
        assertEquals("one place for the title: $tops", 1, tops.size)
    }

    /** Back from a film is its opening in reverse: the lettering is on the way for a while, and the page has it again at the end. */
    private fun backFromFilm(name: String): List<Boolean> {
        show(Route.Details("m0")); keys(listOf(Key.Enter), 6000)
        assertTrue("in the player: ${panes()}", "Player" in panes())
        settle(6000)
        rule.mainClock.autoAdvance = false
        val seen = ArrayList<Boolean>()
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        repeat(30) { i -> Thread.sleep(20); rule.mainClock.advanceTimeBy(40); rule.waitForIdle(); seen += Lift.aloft; if (i % 3 == 0) snap("r8-$name-${10 + i / 3}") }
        rule.mainClock.autoAdvance = true; settle(1500); snap("r8-$name-end")
        assertFalse("the page: ${panes()}", "Player" in panes())
        assertFalse("nothing is left in the air", Lift.aloft)
        return seen
    }
    @Test fun backFromAFilmTakesItsTitleHome() { val s = backFromFilm("back"); assertTrue("$s", s.count { it } >= 3); assertFalse("$s", s.last()) }
    @Test fun aWeakDeviceOnlyFadesBack() { Lift.strained = true; assertTrue(backFromFilm("weak").none { it }) }

    /** White on its small ground reads over snow as over night. */
    @Test fun aLabelReadsOnAnyPicture() {
        for (art in listOf(Color.White, Color.Black, Color(0xFFFFE08A), Color(0xFF8FD8EE))) assertTrue("$art", contrast(Color.White, MARK.compositeOver(art)) >= 4.5f)
    }

    /** What stands at the foot of a film is measured over the worst film there is, a white one, in every look and for any colour the shade may take. */
    @Test fun wordsOfTheBarReadOverAWhiteFilm() {
        for (l in Looks.every) for (film in listOf(Color.White, Color.Red, Color.Yellow, Color.Cyan, Color(0xFF7A4A20))) {
            val p = Look.of(Looks.onStage(l)); val under = darkOf(film, p.artShade).copy(alpha = HOLDS).compositeOver(Color.White)
            for (ink in listOf(p.onArt, p.onArt.copy(alpha = 0.78f).compositeOver(under))) assertTrue("${l.id} $film ${contrast(ink, under)}", contrast(ink, under) >= 4.5f)
        }
        // The shade of the bar begins 96 dp over the time line and is whole where the times stand.
        val high = 96f + 176f; val rise = 96f * 1.25f / high
        assertEquals("whole under the times", HOLDS, footAlpha((96f + 28f) / high, rise), 0.01f)
        assertEquals("nothing where it begins", 0f, footAlpha(0f, rise), 0f)
    }

    /** In Daylight the film hangs as a print beside the words. No name, story or button reaches it, on Home, on Films or on a title's own page. */
    @Test fun noWordOfFilmsStandsOnThePrint() = clearOfThePrint(Route.Main(Tab.Films), listOf("Featured", "Sagas", "Play", "More info", "My List"))
    @Test fun noWordOfATitleStandsOnThePrint() = clearOfThePrint(Route.Details("m3"), listOf("My List", "More", "Details"))
    private fun clearOfThePrint(route: Route, words: List<String>) {
        wear("daylight"); show(route); settle(1500)
        val print = app.aurora.tv.ui.components.TitleFoot.frame(960f * d, 540f * d, rule.density)
        assertTrue("it is a picture, not a stamp: ${print.width / d}", print.width / d >= 360f)
        for (w in words) { assertTrue(w, boxes(w).isNotEmpty()); for (b in boxes(w)) if (b.top < print.bottom - 1f && b.bottom > print.top + 56f * d) assertTrue("$w at ${b.right / d} meets the print at ${print.left / d}", b.right <= print.left || b.left >= print.right) }
    }

    /** Every name of a row stands on one line, whether its film is under way or not. */
    @Test fun aRowKeepsOneBaseline() {
        for (look in listOf("daylight")) {
            wear(look); show(Route.Main(Tab.Home))
            val tags = rule.onAllNodes(hasText("S", substring = true), useUnmergedTree = true).fetchSemanticsNodes().filter { n -> n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.any { Regex("S\\d+:E\\d+").matches(it.text) } == true }.map { it.boundsInRoot }.filter { it.width > 0 }
            val row = tags.groupBy { (it.bottom / d / 40).toInt() }.maxBy { it.value.size }.value
            assertTrue("$row", row.size >= 3); row.forEach { assertEquals("$row", row[0].bottom, it.bottom, 1f) }
        }
    }

    /** Bedtime's pillow is as wide where a poster keeps its lettering as it is in the middle. */
    @Test fun aPillowDoesNotPinchAName() {
        val size = Size(248f, 372f); val o = CutShape(Cut.Pillow, 28f).createOutline(size, LayoutDirection.Ltr, Density(2f)) as Outline.Generic
        fun cut(r: Rect) = Path().apply { op(o.path, Path().apply { addRect(r) }, PathOperation.Intersect) }.getBounds()
        fun wide(y: Float): Float = cut(Rect(-50f, y, 500f, y + 2f)).width
        assertTrue("${wide(size.height * 0.85f)} of ${wide(size.height / 2)}", wide(size.height * 0.85f) >= wide(size.height / 2) * 0.965f)
        // Its fullest points, half way along each side, lie on the card's own edge.
        val a = cut(Rect(-50f, size.height / 2, 500f, size.height / 2 + 1f)); val b = cut(Rect(size.width / 2, -50f, size.width / 2 + 1f, 500f))
        assertTrue("$a $b", a.left >= -0.5f && b.top >= -0.5f && a.right <= size.width + 0.5f && b.bottom <= size.height + 0.5f)
    }

    /** The quiet words of a page read over the look's picture, as clear as it stands behind a page of words, in every look. */
    @Test fun wordsReadOverEveryPicture() {
        for (l in Looks.adults + Looks.children) {
            val p = Look.of(l); val veil = 0.84f * (1f - app.aurora.tv.ui.theme.Room.behindWords(l.scene)); val name = app.aurora.silo.look.Scenery.picture(l.scene) ?: continue
            val art = android.graphics.BitmapFactory.decodeStream(androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>().assets.open("$name.webp"))
            // Where words stand: right of the menu and left of what the picture shows.
            val seen = ArrayList<Float>()
            for (x in 90..470 step 6) for (y in 32..500 step 6) {
                val c = Color(art.getPixel(x * art.width / 960, y * art.height / 540))
                val a = c.copy(alpha = 1f).let { if (l.light) it else p.ground.copy(alpha = veil).compositeOver(p.ground.copy(alpha = 0.72f * (1f - x / 326f).coerceAtLeast(0f)).compositeOver(it)) }
                seen += contrast(p.inkDim, a)
            }
            seen.sort()
            assertTrue("${l.id}: ${seen[seen.size / 50]}", seen[seen.size / 50] >= 4.5f)
        }
    }

    /** Whose settings they are has one place in every look, and the page's name keeps one line with the group's beside it. */
    @Test fun whoseSettingsHaveOnePlace() {
        val at = HashSet<Int>()
        wear("noir"); show(Route.Main(Tab.Settings))
        for (l in listOf("noir", "house", "aurora", "classic", "daylight", "neon")) { rule.runOnUiThread { wear(l) }; settle(800); val b = boxes("For Alex").first(); at += (b.left / d).toInt(); assertTrue("$l under the name", b.top > boxes("Settings").minBy { it.top }.center.y) }
        assertEquals("$at", 1, at.size)
    }

    @Test fun everyHelpPictureIsPainted() { for (k in listOf("text", "contrast", "Kids mode")) assertTrue(k, hasPicture(k)) }
}
