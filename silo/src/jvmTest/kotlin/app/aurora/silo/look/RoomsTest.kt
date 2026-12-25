package app.aurora.silo.look

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** The layers a television shows a look in. */
class RoomsTest {
    private val sheets = Scene.entries.flatMap { s ->
        listOfNotNull(Rooms.sign(s)?.let { "$s sign" to it }, Rooms.front(s)?.let { "$s front" to it }, Rooms.guest(s)?.let { "$s guest" to it })
    } + listOf("cloth" to Rooms.cloth, "skyline" to Rooms.skyline, "sunset" to Rooms.sunset, "shoal" to Rooms.shoal, "awning" to Rooms.awning)

    private fun paths(marks: List<Mark>) = marks.mapNotNull { when (it) { is Mark.Shape -> it.path; is Mark.Run -> it.path; else -> null } }

    @Test fun everyLayerIsAPictureTheAppCanDraw() {
        for ((name, s) in sheets + Scene.entries.map { "$it ground" to Rooms.Sheet(0f, 0f, Rooms.W, Rooms.H, Rooms.ground(it)) }) {
            assertTrue("$name lies on the page", s.left >= 0 && s.top >= 0 && s.left + s.wide <= Rooms.W + 0.1f && s.top + s.high <= Rooms.H + 0.1f && s.wide > 0 && s.high > 0)
            assertTrue("$name has ${s.marks.size} marks", s.marks.size < 420)
            for (d in paths(s.marks)) {
                assertTrue("$name: $d", d.startsWith("M") && d.all { it in "MLCQAZHVmlcqazhv0123456789.,- " })
                assertTrue("$name has a number that is none", "NaN" !in d && "Inf" !in d)
            }
            for (m in s.marks) if (m is Mark.Run) assertTrue("$name runs in order", m.stops.zipWithNext().all { (a, b) -> a.first <= b.first } && m.stops.all { it.first in 0f..1f })
        }
    }

    @Test fun everyLookKeepsASignOnEveryPage() {
        for (l in Looks.children) { assertNotNull("${l.id} has a friend beside the name", Rooms.sign(l.scene)); assertNotNull("${l.id} has a foot", Rooms.front(l.scene)) }
        assertNotNull(Rooms.front(Scene.Velvet)); assertNotNull(Rooms.melt(Scene.Horizon))
    }

    /** A page with cards has no line of light through it: Neon's horizon and sun are layers of their own, on the right, clear of the words. */
    @Test fun neonsGroundHasNoHorizon() {
        assertTrue(Rooms.ground(Scene.Horizon).all { it is Mark.Glow || it is Mark.Run && it.path == null })
        assertTrue(Rooms.melt(Scene.Horizon)!!.all { it is Mark.Glow || it is Mark.Run && it.path == null })
        assertTrue(Rooms.sunset.left >= 600f)
    }

    /** A child's film keeps one large thing of its place on the right, clear of the column of words. */
    @Test fun theGuestLeavesTheWordsAlone() {
        for (s in listOf(Scene.Night, Scene.Sea, Scene.Space)) assertTrue("$s", Rooms.guest(s)!!.let { g -> g.marks.filterIsInstance<Mark.Dot>().all { it.x > 580f } && g.top == 0f })
    }

    /** What stands before the rows runs the whole width, and stays in the margin no page writes in. */
    @Test fun theFrontKeepsToTheMargin() {
        for (l in Looks.children) {
            val f = Rooms.front(l.scene)!!
            assertEquals(l.id, Rooms.W, f.wide, 0.1f)
            assertEquals("${l.id} stands on the lower edge", Rooms.H, f.top + f.high, 0.1f)
            // Ink above the last 48 dp may stand only right of the last card.
            for (d in paths(f.marks)) {
                val first = Regex("M(-?[0-9.]+),(-?[0-9.]+)").find(d)!!.destructured.let { (x, y) -> x.toFloat() to y.toFloat() }
                if (first.second < Rooms.H - 48f) assertTrue("${l.id} draws at $first", first.first >= 916f)
            }
        }
        assertTrue("the swag keeps to the top", Rooms.front(Scene.Velvet)!!.high <= 28f)
    }

    @Test fun theStarsBurnLowerLateInTheEvening() {
        fun light(late: Boolean) = Rooms.ground(Scene.Night, late).filterIsInstance<Mark.Dot>().sumOf { it.color ushr 24 }
        assertTrue(light(true) < light(false) * 0.6)
        assertEquals("the moon stays", Rooms.sign(Scene.Night)!!.marks.size, Rooms.sign(Scene.Night, late = true)!!.marks.size)
    }

    /** The last turn of a card's dance dies away: no jump at its end, and nothing after it. */
    @Test fun aSwayComesToRest() {
        for (s in Sway.entries) {
            fun size(p: Pose) = abs(p.dx) + abs(p.dy) + abs(p.turn) + abs(p.wide - 1) * 100 + abs(p.tall - 1) * 100
            assertEquals("$s rests", 0f, size(s.fading(4f, 4)), 0f)
            assertTrue("$s is nearly still at the end", size(s.fading(3.97f, 4)) < 0.1f)
            assertEquals("$s starts in full", size(s.at(0.3f)), size(s.fading(1.3f, 4)), 0.01f)
        }
    }
}
