package app.aurora.silo.look

import app.aurora.silo.discover.KidsLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    /** Each picture is there for both ways a page stands, small enough to carry, and a page of any shape keeps the side where it shows something. */
    @Test fun everyPictureIsThereLyingAndUpright() {
        val home = java.io.File("../touch/src/commonMain/composeResources/files/looks")
        val names = Scene.entries.mapNotNull { Scenery.picture(it) }
        assertEquals("every look but Classic", Scene.entries.size - 1, names.distinct().size)
        assertEquals("no file without a scene", names.flatMap { listOf("$it.webp", "${it}_tall.webp") }.sorted(), home.list()!!.sorted())
        for (f in home.listFiles()!!) assertTrue("${f.name} is ${f.length() / 1024} KB", f.length() < 200_000)
        for ((w, h) in listOf(1920 to 1080, 1080 to 2400, 2560 to 1600, 1600 to 2560, 2400 to 1080, 1000 to 1000)) {
            val (pw, ph) = if (w >= h) 1920 to 1080 else 1080 to 1920
            val (x, y, cw, ch) = Scenery.crop(pw, ph, w, h).toList()
            assertTrue("$w x $h stays inside", x >= 0 && y >= 0 && x + cw <= pw && y + ch <= ph && (cw >= pw * 0.8 || ch >= ph * 0.8))
            assertEquals("$w x $h is not stretched", w / h.toDouble(), cw / ch.toDouble(), 0.01)
            assertTrue("$w x $h keeps what stands at the right", x + cw >= pw * 0.95)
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
}
