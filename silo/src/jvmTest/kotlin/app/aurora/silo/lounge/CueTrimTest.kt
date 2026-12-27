package app.aurora.silo.lounge

import app.aurora.silo.Version
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.54: the index of a film, cut down to the picture's entries without moving a byte behind it. */
class CueTrimTest {
    private fun hex(s: String) = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    private fun el(id: String, body: ByteArray, wide: Boolean = false): ByteArray =
        hex(id) + (if (wide || body.size > 126) byteArrayOf(1) + ByteArray(7) { i -> (body.size.toLong() shr (8 * (6 - i))).toByte() } else byteArrayOf((0x80 or body.size).toByte())) + body
    private fun num(id: String, v: Long) = el(id, ByteArray(4) { i -> (v shr (8 * (3 - i))).toByte() })
    private fun track(number: Long, type: Long) = el("AE", num("D7", number) + num("83", type))
    private fun point(ms: Long, vararg on: Long) = el("BB", num("B3", ms) + on.map { t -> el("B7", num("F7", t) + num("F1", ms * 100)) }.fold(ByteArray(0)) { a, b -> a + b })
    private fun List<ByteArray>.sum() = java.io.ByteArrayOutputStream().also { o -> forEach(o::write) }.toByteArray()
    private val tracks = el("1654AE6B", track(1, 1) + track(2, 2) + track(3, 17))
    private fun head(vararg more: ByteArray) = el("1A45DFA3", ByteArray(5)) + hex("18538067") + hex("01FFFFFFFFFFFFFF") + el("1549A966", ByteArray(9)) + tracks + more.toList().sum()

    @Test fun thePictureTracksAreFoundAndTheFilmsBeginning() {
        val h = head(el("1F43B675", ByteArray(300)))
        assertEquals(setOf(1L), CueTrim.pictures(h))
        assertEquals(h.size - 312, CueTrim.film(h))
        assertEquals("half a head says nothing", emptySet<Long>(), CueTrim.pictures(h.copyOf(40)))
        assertEquals("another kind of file", emptySet<Long>(), CueTrim.pictures("....ftypisom and more".toByteArray()))
    }

    @Test fun thePicturesEntriesStayAndTheLengthToo() {
        val mine = listOf(point(0, 1), point(4_000, 1, 2), point(8_000, 1))
        val cues = el("1C53BB6B", listOf(mine[0], point(900, 3), point(1_200, 3), mine[1], point(4_100, 2), mine[2]).sum(), wide = true)
        val out = CueTrim.trim(cues, setOf(1))
        assertEquals(cues.size, out.size)
        val kept = mine.sum()
        assertArrayEquals(cues.copyOf(12), out.copyOf(12))
        assertArrayEquals(kept, out.copyOfRange(12, 12 + kept.size))
        assertEquals("then one empty element to the end", 0xEC, out[12 + kept.size].toInt() and 0xFF)
        assertEquals(cues.size.toLong(), CueTrim.length(out.copyOf(CueTrim.HEAD)))
    }

    @Test fun whatDoesNotReadStaysAsItWas() {
        val cues = el("1C53BB6B", listOf(point(0, 1), point(900, 3)).sum(), wide = true)
        assertSame("no picture known", cues, CueTrim.trim(cues, emptySet()))
        assertSame("no entry of the picture", cues, CueTrim.trim(cues, setOf(9)))
        val cut = cues.copyOf(cues.size - 3); assertSame("half an index", cut, CueTrim.trim(cut, setOf(1)))
        val broken = cues.copyOf().also { it[12] = 0 }; assertSame("rubbish", broken, CueTrim.trim(broken, setOf(1)))
        val clean = el("1C53BB6B", listOf(point(0, 1), point(900, 1)).sum(), wide = true); assertArrayEquals("nothing to take out", clean, CueTrim.trim(clean, setOf(1)))
        assertNull("no index", CueTrim.length(el("1F43B675", ByteArray(20)).copyOf(CueTrim.HEAD)))
    }

    @Test fun anyDamageIsSurvived() {
        val whole = head(el("1C53BB6B", (0 until 40).map { point(it * 500L, if (it % 4 == 0) 1L else 3L) }.sum(), wide = true), el("1F43B675", ByteArray(50)))
        val r = java.util.Random(7)
        repeat(20_000) {
            val b = whole.copyOf(1 + r.nextInt(whole.size)); repeat(r.nextInt(6)) { b[r.nextInt(b.size)] = r.nextInt().toByte() }
            assertEquals(b.size, CueTrim.trimWithin(b).size)
        }
    }

    @Test fun anIndexBeforeTheFilmIsCutInItsPlace() {
        val cues = el("1C53BB6B", listOf(point(0, 1), point(900, 3), point(950, 3)).sum(), wide = true)
        val h = head(cues, el("1F43B675", ByteArray(50)))
        val out = CueTrim.trimWithin(h)
        assertFalse(h.contentEquals(out)); assertEquals(CueTrim.film(h), CueTrim.film(out))
        assertEquals(CueTrim.pictures(h), CueTrim.pictures(out))
    }

    @Test fun aNewFileIsAnotherKey() {
        val v = Version("f1", fileSize = 100)
        assertTrue(CueTrim.key("s", v) != CueTrim.key("s", v.copy(fileSize = 101)) && CueTrim.key("s", v) != CueTrim.key("t", v))
        assertNull(CueTrim.key(null, v))
    }
}
