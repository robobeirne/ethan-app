package app.aurora.silo.look

import app.aurora.silo.discover.KidsLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LooksTest {
    /** Every pair of colours the app sets words in stays readable, in every look, for tired eyes ten feet away. */
    @Test fun wordsReadInEveryLook() {
        val weak = ArrayList<String>()
        for (l in Looks.every) {
            fun pair(name: String, a: Long, b: Long, least: Double) { val c = contrast(a, b); if (c < least) weak += "${l.id} $name ${"%.2f".format(c)} under $least" }
            for ((n, back) in listOf("ground" to l.ground, "surface" to l.surface, "panel" to l.panel)) {
                pair("ink on $n", l.ink, back, 7.0); pair("dim on $n", l.inkDim, back, 4.5); pair("muted on $n", l.muted, back, 4.5)
            }
            pair("ink on raised", l.ink, l.surfaceHi, 7.0); pair("dim on raised", l.inkDim, l.surfaceHi, 4.5)
            pair("accent on ground", l.accent, l.ground, 4.5)
            pair("words on accent", l.onAccent, l.accent, 4.5)
            pair("words on the focused button", l.onFocus, l.focus, 4.5)
            // The ring round what you stand on is no text: 3 is the rule for shapes.
            pair("focus on ground", l.focus, l.ground, 3.0)
            pair("words on art", l.onArt, l.artShade, 7.0)
            for (m in l.marks) if (!l.light) pair("mark ${m.toString(16)}", m, l.ground, 3.0)
        }
        assertTrue(weak.joinToString("\n"), weak.isEmpty())
    }

    @Test fun everyLookHasItsOwnNameAndScene() {
        for (kind in listOf(Looks.adults, Looks.children)) {
            assertEquals(kind.size, kind.map { it.id }.distinct().size)
            assertEquals(kind.size, kind.map { it.name }.distinct().size)
            assertEquals(kind.size, kind.map { it.scene }.distinct().size)
            assertTrue(kind.all { it.note.isNotBlank() })
        }
        // Aurora, four that contrast with it, and Classic. Bedtime and four more places, and four of its own for a child of eight to twelve.
        assertEquals(listOf("aurora", "daylight", "house", "noir", "neon", "classic"), Looks.adults.map { it.id })
        assertEquals(listOf("night", "sea", "space", "jungle", "sweets"), Looks.little.map { it.id })
        assertEquals(listOf("concert", "pitch", "blocks", "city", "space"), Looks.older.map { it.id })
    }

    @Test fun anUnknownLookFallsBackToTheFirst() {
        assertEquals("aurora", Looks.adult(null).id); assertEquals("aurora", Looks.adult("gone").id)
        assertEquals("night", Looks.child("aurora").id)
    }

    /** The age decides which places are offered. A choice made at another age steps back, and is there again if the age returns. */
    @Test fun eachAgeIsOfferedItsOwnPlaces() {
        assertEquals(Looks.little, Looks.places(KidsLevel.Little)); assertEquals(Looks.little, Looks.places(KidsLevel.Kids)); assertEquals(Looks.older, Looks.places(KidsLevel.Older))
        assertEquals("concert", Looks.child("night", KidsLevel.Older).id); assertEquals("night", Looks.child("city", KidsLevel.Kids).id)
        assertEquals("city", Looks.child("city", KidsLevel.Older).id); assertEquals("space", Looks.child("space", KidsLevel.Older).id); assertEquals("space", Looks.child("space", KidsLevel.Little).id)
        assertTrue("no round letters of a nursery", (Looks.older - Looks.space).none { it.reading == Face.Round || it.names == Face.Round })
    }

    /** A bright page hurts beside a film, so every light look names a dark one for the player. */
    @Test fun noBrightLookFollowsYouIntoAFilm() {
        for (l in Looks.adults + Looks.children) {
            val stage = Looks.onStage(l)
            assertFalse(l.id, stage.light)
            assertTrue("${l.id} is dark on stage", contrast(stage.ground, 0xFFFFFFFF) > 12)
            assertEquals("${l.id} keeps its letters", l.reading to l.corner, stage.reading to stage.corner)
        }
    }

    /** Every scene paints on a television, a tablet and a phone held either way, inside sane bounds, with paths a parser reads. */
    @Test fun everySceneDrawsAtEverySize() {
        val command = Regex("[MmLlHhVvCcSsQqTtAaZz]|-?\\d+(\\.\\d+)?|[\\s,]+")
        for (scene in Scene.entries) for ((w, h) in listOf(960f to 540f, 1280f to 800f, 390f to 844f, 844f to 390f, 173f to 97f)) {
            val marks = Scenery.of(scene, w, h)
            if (scene != Scene.Plain && scene != Scene.Aurora) assertTrue("$scene draws something", marks.size > 3 || Scenery.picture(scene) != null && marks.isNotEmpty())
            assertTrue("$scene stays light to draw: ${marks.size}", marks.size < 400)
            for (m in marks) {
                val path = when (m) { is Mark.Shape -> m.path; is Mark.Run -> m.path; else -> null } ?: continue
                assertTrue("$scene starts with a move: ${path.take(40)}", path.trimStart().startsWith("M"))
                assertEquals("$scene $w x $h has only path letters and numbers: ${path.take(60)}", "", path.replace(command, ""))
            }
            for (m in marks) if (m is Mark.Run) assertTrue("$scene stops in order", m.stops.map { it.first }.let { s -> s == s.sorted() && s.first() >= 0f && s.last() <= 1f })
        }
        assertNotNull(Scenery)
    }

    /** Each picture is there for both ways a page stands, small enough to carry, and a page of any shape keeps the side where it shows something. */
    @Test fun everyPictureIsThereLyingAndUpright() {
        val home = java.io.File("../touch/src/commonMain/composeResources/files/looks")
        val names = Scene.entries.mapNotNull { Scenery.picture(it) }
        assertEquals("no file without a scene", names.flatMap { listOf("$it.webp", "${it}_tall.webp") }.sorted(), home.list()!!.sorted())
        for (f in home.listFiles()!!) assertTrue("${f.name} is ${f.length() / 1024} KB", f.length() < 180_000)
        for ((w, h) in listOf(1920 to 1080, 1080 to 2400, 2560 to 1600, 1600 to 2560, 2400 to 1080, 1000 to 1000)) {
            val (pw, ph) = if (w >= h) 1920 to 1080 else 1080 to 1920
            val (x, y, cw, ch) = Scenery.crop(pw, ph, w, h).toList()
            assertTrue("$w x $h stays inside", x >= 0 && y >= 0 && x + cw <= pw && y + ch <= ph && (cw >= pw * 0.8 || ch >= ph * 0.8))
            assertEquals("$w x $h is not stretched", w / h.toDouble(), cw / ch.toDouble(), 0.01)
            assertTrue("$w x $h keeps what stands at the right", x + cw >= pw * 0.95)
        }
    }

    /** A phone paints a scene in two layers, so that its moon or its parrot can step aside for a list. Together they are the whole scene. */
    @Test fun aSceneInTwoLayersIsTheSameScene() {
        for (s in Scene.entries) for ((w, h) in listOf(411f to 914f, 1280f to 800f)) {
            val all = Scenery.of(s, w, h).size
            val ground = Scenery.of(s, w, h, Scenery.Part.Ground).size; val sign = Scenery.of(s, w, h, Scenery.Part.Sign).size
            assertEquals("$s at $w", all, ground + sign)
            assertEquals("$s has a sign and says how wide", sign > 0, Scenery.sign(s) != null)
            val hem = Scenery.of(s, w, h, Scenery.Part.Hem)
            assertEquals("$s has a hem and says how deep", hem.isNotEmpty(), Scenery.hem(s) > 0f)
        }
    }

    /** The light round the focus is the look's own, in every look with a scene. The bright ones let the big picture melt into the page. */
    @Test fun everyLookWithASceneLightsItsOwnFocus() {
        for (l in Looks.adults + Looks.children) if (l.scene != Scene.Plain && l.scene != Scene.Aurora) assertTrue(l.id, l.haloOwn)
        for (l in Looks.every) if (l.bleed) assertTrue("${l.id} is paper", l.light)
    }

    @Test fun eachChildsPlaceCutsAndMovesItsCardsInItsOwnWay() {
        assertEquals(Looks.children.size, Looks.children.map { it.cut }.distinct().size)
        assertEquals(Looks.children.size, Looks.children.map { it.sway }.distinct().size)
        assertTrue("grown-ups' cards keep still", Looks.adults.all { it.cut == Cut.Round && it.sway == Sway.Still })
    }

    /** A cut is one closed line that keeps inside its card, for a poster, a wide card and a thumbnail. */
    @Test fun aCutKeepsInsideItsCard() {
        for (c in Cut.entries) for ((w, h) in listOf(128f to 192f, 240f to 135f, 40f to 40f)) {
            val path = c.path(w, h, 20f)
            assertTrue("$c", path.startsWith("M") && path.trimEnd().endsWith("Z"))
            // The last two numbers of each word are where the pen lands.
            for (word in path.split(' ').filter { ',' in it }) {
                val (x, y) = word.trimStart { it.isLetter() }.split(',').map { it.toFloat() }
                assertTrue("$c lands at $x,$y on $w x $h", x >= -0.01f && y >= -0.01f && x <= w + 0.01f && y <= h + 0.01f)
            }
        }
    }

    /** A card that sways is at rest where its loop begins and ends, and never leans or shifts enough to blur a title. */
    @Test fun everySwayIsSmallAndComesHome() {
        for (s in Sway.entries) {
            for (t in listOf(0f, 1f)) { val p = s.at(t); assertTrue("$s at $t", kotlin.math.abs(p.dx) + kotlin.math.abs(p.dy) + kotlin.math.abs(p.turn) + kotlin.math.abs(p.wide - 1) + kotlin.math.abs(p.tall - 1) < 0.01f) }
            for (i in 0..40) { val p = s.at(i / 40f); assertTrue("$s", kotlin.math.abs(p.dx) <= 4 && kotlin.math.abs(p.dy) <= 4 && kotlin.math.abs(p.turn) <= 2 && kotlin.math.abs(p.wide - 1) < 0.03f) }
        }
    }

    /** No drawing stands where words do on a television: over the side bar with its lock, and the page's name with its line. */
    @Test fun theDrawingsKeepClearOfTheWords() {
        val number = Regex("-?\\d+(\\.\\d+)?")
        // Where the line runs: ends of straight lines and arcs, and points along each curve. A small letter counts from where the pen is.
        fun points(d: String): List<List<Float>> {
            val out = ArrayList<List<Float>>(); var pen = listOf(0f, 0f); var start = pen; var pull: List<Float>? = null
            fun line(to: List<Float>) { pen = to; out += to }
            fun curve(vararg q: List<Float>) {
                val p = listOf(pen) + q
                for (i in 1..8) { var l = p; val t = i / 8f; while (l.size > 1) l = l.zipWithNext { m, n -> listOf(m[0] + (n[0] - m[0]) * t, m[1] + (n[1] - m[1]) * t) }; out += l[0] }
                pull = q[q.size - 2]; pen = q.last()
            }
            for (c in Regex("([A-Za-z])([^A-Za-z]*)").findAll(d)) {
                val v = number.findAll(c.groupValues[2]).map { it.value.toFloat() }.toList(); val near = c.groupValues[1][0].isLowerCase()
                fun at(x: Float, y: Float) = if (near) listOf(pen[0] + x, pen[1] + y) else listOf(x, y)
                fun mirror() = pull?.let { listOf(2 * pen[0] - it[0], 2 * pen[1] - it[1]) } ?: pen
                when (c.groupValues[1].uppercase()) {
                    "Z" -> pen = start
                    "M" -> v.chunked(2).forEachIndexed { i, q -> line(at(q[0], q[1])); if (i == 0) start = pen }
                    "L" -> v.chunked(2).forEach { line(at(it[0], it[1])) }
                    "H" -> v.forEach { line(listOf(if (near) pen[0] + it else it, pen[1])) }
                    "V" -> v.forEach { line(listOf(pen[0], if (near) pen[1] + it else it)) }
                    "A" -> v.chunked(7).forEach { line(at(it[5], it[6])) }
                    "Q" -> v.chunked(4).forEach { curve(at(it[0], it[1]), at(it[2], it[3])) }
                    "T" -> v.chunked(2).forEach { curve(mirror(), at(it[0], it[1])) }
                    "C" -> v.chunked(6).forEach { curve(at(it[0], it[1]), at(it[2], it[3]), at(it[4], it[5])) }
                    "S" -> v.chunked(4).forEach { curve(mirror(), at(it[0], it[1]), at(it[2], it[3])) }
                }
                if (c.groupValues[1].uppercase() !in "QTCS") pull = null
            }
            return out
        }
        class R(val l: Float, val t: Float, val r: Float, val b: Float) { fun hits(o: R) = l < o.r && o.l < r && t < o.b && o.t < b }
        val calm = mapOf("the side bar" to R(14f, 40f, 62f, 520f), "the page's name" to R(84f, 32f, 480f, 112f))
        for (scene in Scene.entries) for (m in Scenery.of(scene, 960f, 540f)) {
            val box = when (m) {
                is Mark.Dot -> R(m.x - m.r, m.y - m.r, m.x + m.r, m.y + m.r)
                is Mark.Shape -> if ((m.color ushr 24) and 0xFF < 0x60) continue else points(m.path).let { p -> R(p.minOf { it[0] }, p.minOf { it[1] }, p.maxOf { it[0] }, p.maxOf { it[1] }) }
                else -> continue
            }
            // Ground, hills and curtains are no drawings: they are what the page is made of.
            if (box.r - box.l > 480f || box.b - box.t > 400f) continue
            for ((name, zone) in calm) assertFalse("$scene draws at ${box.l},${box.t} to ${box.r},${box.b}, over $name", box.hits(zone))
        }
    }
}
