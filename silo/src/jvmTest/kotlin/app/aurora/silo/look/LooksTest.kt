package app.aurora.silo.look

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
        // Aurora, four that contrast with it, and Classic. Bedtime and four more places.
        assertEquals(listOf("aurora", "daylight", "house", "noir", "neon", "classic"), Looks.adults.map { it.id })
        assertEquals(listOf("night", "sea", "space", "jungle", "sweets"), Looks.children.map { it.id })
    }

    @Test fun anUnknownLookFallsBackToTheFirst() {
        assertEquals("aurora", Looks.adult(null).id); assertEquals("aurora", Looks.adult("gone").id)
        assertEquals("night", Looks.child("aurora").id)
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
            if (scene != Scene.Plain && scene != Scene.Aurora) assertTrue("$scene draws something", marks.size > 3)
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
}
