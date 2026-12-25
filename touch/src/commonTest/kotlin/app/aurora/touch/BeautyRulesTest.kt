package app.aurora.touch

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import app.aurora.silo.Item
import app.aurora.silo.look.Looks
import app.aurora.touch.design.Look
import app.aurora.touch.design.Worn
import app.aurora.touch.design.contrast
import app.aurora.touch.design.cropAt
import app.aurora.touch.design.houseKind
import app.aurora.touch.design.hsv
import app.aurora.silo.discover.MOVIES
import app.aurora.touch.library.moreDoors
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the pages' finish rests on, where it can be counted. */
class BeautyRulesTest {
    /** A picture that covers its frame at both ends of a flight covers it all the way: no bare strip, no second picture. */
    @Test fun aFlyingPictureCoversItsFrame() {
        val card = Rect(16f, 700f, 296f, 858f); val page = Rect(0f, 0f, 411f, 457f)
        val from = Rect(0f, 0f, 281f, 158f); val end = Rect(-220f, 0f, 592f, 457f)
        assertEquals(from, cropAt(from, end, 0f)); assertEquals(end, cropAt(from, end, 1f))
        for (i in 0..20) {
            val k = i / 20f; val frame = androidx.compose.ui.geometry.lerp(card, page, k); val pic = cropAt(from, end, k)
            assertTrue(pic.left <= 0.5f && pic.top <= 0.5f && pic.right >= frame.width - 1f && pic.bottom >= frame.height - 1f, "at $k: $pic in $frame")
        }
    }

    @Test fun anotherPictureGivesWayOnce() {
        assertEquals(1f, staysAt(0f)); assertEquals(1f, staysAt(0.3f)); assertEquals(0f, staysAt(0.95f))
        (0..20).map { staysAt(it / 20f) }.zipWithNext().forEach { (a, b) -> assertTrue(b <= a) }
    }

    @Test fun figuresOnAScoreAreRead() {
        for (l in Looks.adults + Looks.children) for (worn in Worn.entries) {
            val p = Look.of(l, worn)
            for (c in listOf(p.good, p.fair, p.poor)) assertTrue(contrast(c, p.figure(c)) >= 4.5f, "${l.id} $worn: ${contrast(c, p.figure(c))}")
        }
    }

    @Test fun smallPrintIsReadInEveryLook() {
        for (l in Looks.adults + Looks.children) { val p = Look.of(l); assertTrue(contrast(p.ground, p.inkDim) >= 4.5f && contrast(p.surface, p.inkDim) >= 4.5f, "${l.id}: ${contrast(p.ground, p.inkDim)}, ${contrast(p.surface, p.inkDim)}") }
    }

    /** Oxblood, brass, bottle green and plum: nothing between brass and green, where a colour turns to olive. */
    @Test fun pictureHouseHasFourCleanColours() {
        val worn = (0 until 360).map { houseKind(it.toFloat()) }.distinct()
        assertEquals(6, worn.size, "the four, and a deeper oxblood and a deeper green")
        for (c in worn) { val most = maxOf(c.red, c.green, c.blue); val olive = c.blue == minOf(c.red, c.green, c.blue) && abs(c.red - c.green) < most * 0.2f; assertTrue(!olive, "$c is an olive") }
    }

    /** Outer Space is teal and Bedtime violet: on no ground does the one have the other's red. */
    @Test fun spaceIsNotTheSecondViolet() {
        val space = Look.of(Looks.space)
        for (c in listOf(space.ground, space.surface, space.surfaceHi)) assertTrue(c.green >= c.blue * 0.8f && c.green > c.red, "$c")
    }

    @Test fun aWallShowsEachPictureOnce() {
        for (n in 1..40) for ((w, h) in listOf(411f to 430f, 360f to 260f, 1164f to 470f, 700f to 150f)) {
            val rows = wallRows(n, w, h, if (w >= 600f) 240f else 150f)
            assertTrue(rows.isNotEmpty() && rows.sum() <= n && rows.min() > 0, "$n in $w by $h: $rows")
            assertTrue(rows.max() == 1 || w / rows.max() >= 150f, "$n in $w by $h: $rows")
        }
        assertEquals(emptyList(), wallRows(0, 400f, 400f, 150f))
    }

    @Test fun aShortListFillsTheWindow() {
        for (n in 5..9) {
            val (cols, pane) = assertNotNull(besideLead(n, 1164, 628, 638), "$n posters")
            val w = (1164 - pane - 48f - 16f * (cols - 1)) / cols; val rows = (n + cols - 1) / cols
            assertTrue(rows * (w * 1.5f + 64f) - 32f <= 632f, "$n in $cols columns end in the window")
            assertTrue(rows >= 2 && pane >= 300, "$n: $cols columns beside $pane")
        }
        assertNull(besideLead(60, 1164, 628, 638), "a long list scrolls")
    }

    @Test fun everyDoorHasAPictureOfItsOwn() {
        val shown = List(5) { Item("m$it", "movie", "m$it", backdropUrl = "b$it", ratingImdb = 6.0 + it) }
        val doors = pictured(moreDoors(MOVIES), shown, setOf("b3"))
        assertEquals(doors.size, doors.mapNotNull { it.art }.distinct().size)
        assertEquals("b4", doors.first { it.key == "more:bestpicture" }.art)
        assertTrue(doors.none { it.art == "b3" }, "none that stands in the strip above")
        assertTrue(pictured(moreDoors(MOVIES), emptyList()).all { it.art == null })
    }

    /** The buttons under Play begin on the page's edge and stand in equal steps; what does not fit goes to a second row. */
    @Test fun theWordsUnderPlayStandInEqualSteps() {
        val needs = listOf(48f, 40f, 92f, 34f)
        val places = assertNotNull(wordPlaces(needs, 379f)); assertEquals(0f, places.first())
        val steps = places.zipWithNext { a, b -> b - a }; steps.forEach { assertEquals(steps.first(), it, 0.01f) }
        assertTrue(places.last() + needs.last() <= 379f && steps.first() <= 116f)
        needs.indices.drop(1).forEach { i -> assertTrue(places[i - 1] + needs[i - 1] + 8f <= places[i] + 0.01f, "word $i runs into the one before") }
        // One long word: the air between them is even, and the last ends on the far edge.
        val long = listOf(48f, 40f, 150f, 34f); val air = assertNotNull(wordPlaces(long, 340f)); assertEquals(340f, air.last() + long.last(), 0.01f)
        assertNull(wordPlaces(needs.map { it * 2 }, 379f))
    }

    /** The light under a film's picture is that film's: never another colour of the wheel. */
    @Test fun aFilmsLightIsItsOwnColour() {
        for (h in 0 until 360 step 10) {
            val (a, b) = app.aurora.touch.design.Aurora.own(app.aurora.touch.design.hsvColor(h.toFloat(), 0.7f, 0.6f))
            for (c in listOf(a, b)) { val off = abs((c.hsvHue() - h + 540f).mod(360f) - 180f); assertTrue(off <= 16f, "hue $h became ${c.hsvHue()}") }
        }
    }

    /** Whatever lies behind a sheet of glass, white or black, its quietest words are read. */
    @Test fun aSheetOfGlassIsReadOverAnything() {
        for (l in Looks.adults + Looks.children) {
            val p = Look.of(l); val a = glassShare(p.surface, listOf(p.ink, p.inkDim, p.muted), p.light)
            for (behind in listOf(Color.White, Color.Black)) { val ground = androidx.compose.ui.graphics.lerp(behind, p.surface.copy(alpha = 1f), a); if (p.light == (behind == Color.Black)) for (c in listOf(p.ink, p.inkDim, p.muted)) assertTrue(contrast(c.copy(alpha = 1f), ground) >= 4.5f || a == 1f, "${l.id}: ${contrast(c, ground)} at $a") }
        }
    }

    /** The page has the finger's speed when it is let go, and none when the finger had stopped. */
    @Test fun thePageKeepsTheFingersSpeed() {
        val d = BackDrag(); val wait = { ms: Int -> val t = kotlin.time.TimeSource.Monotonic.markNow(); while (t.elapsedNow().inWholeMilliseconds < ms) Unit }
        for (i in 1..6) { d.follow(i * 0.05f); wait(12) }
        val (at, fast) = d.take(); assertEquals(0.3f, at, 0.001f); assertTrue(fast > 1f, "speed $fast"); assertEquals(0f, d.at)
        d.follow(0.1f); wait(10); d.follow(0.2f); wait(140)
        assertEquals(0f, d.take().second)
    }

    private fun Color.hsvHue() = hsv().first
}
