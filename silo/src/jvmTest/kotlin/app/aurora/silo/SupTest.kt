package app.aurora.silo

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Picture subtitle files: cut into the changes of picture they hold, and asked for a stretch at a time. */
class SupTest {
    private fun segment(pts90k: Long, type: Int, payload: ByteArray = ByteArray(0)): ByteArray {
        val h = ByteArray(13)
        h[0] = 'P'.code.toByte(); h[1] = 'G'.code.toByte()
        for (i in 0..3) h[2 + i] = (pts90k shr (24 - 8 * i)).toByte()
        h[10] = type.toByte(); h[11] = (payload.size shr 8).toByte(); h[12] = payload.size.toByte()
        return h + payload
    }

    /** A subtitle at 10 s and the clearing of the screen at 12.5 s. */
    private val file = segment(900_000, 0x16, byteArrayOf(1, 2, 3)) + segment(900_000, 0x17, byteArrayOf(4)) +
        segment(900_000, 0x14, byteArrayOf(5, 6)) + segment(900_000, 0x15, byteArrayOf(7)) + segment(900_000, 0x80) +
        segment(1_125_000, 0x16, byteArrayOf(9)) + segment(1_125_000, 0x80)

    @Test fun aFileIsCutIntoItsChangesOfPicture() {
        val shots = Sup.split(file)
        assertEquals(2, shots.size)
        assertEquals(10_000_000L, shots[0].startUs)
        assertEquals(12_500_000L, shots[1].startUs)
        // The file headers go. Type, length and payload stay, as the reader of a film's own track expects them.
        assertArrayEquals(byteArrayOf(0x16, 0, 3, 1, 2, 3, 0x17, 0, 1, 4, 0x14, 0, 2, 5, 6, 0x15, 0, 1, 7, 0x80.toByte(), 0, 0), shots[0].data)
    }

    @Test fun aFileCutOffMidwayKeepsWhatIsWhole() {
        assertEquals(1, Sup.split(file.copyOf(file.size - 5)).size)
        assertEquals(0, Sup.split(ByteArray(0)).size)
        assertEquals("text is no picture file", 0, Sup.split("WEBVTT\n\n00:01.000 --> 00:02.000\nHello".toByteArray()).size)
    }

    @Test fun aDamagedStretchDoesNotLoseTheRest() {
        val shots = Sup.split(byteArrayOf(0, 7, 7) + file)
        assertEquals(2, shots.size)
    }

    @Test fun thePictureInForceIsTheLastOneStarted() {
        val shots = Sup.split(file)
        assertEquals(-1, Sup.at(shots, 9_999_999))
        assertEquals(0, Sup.at(shots, 10_000_000))
        assertEquals(0, Sup.at(shots, 12_499_999))
        assertEquals(1, Sup.at(shots, 3_600_000_000))
        assertEquals(-1, Sup.at(emptyList(), 5))
    }

    /** The whole track of a 4K film makes the server read the whole film. A stretch is read through the file's index. */
    @Test fun aStretchIsAskedForAroundTheFilmsPlace() {
        assertEquals(0.0, Sup.windowStart(12.0), 0.0)
        assertEquals(570.0, Sup.windowStart(600.0), 0.0)
        assertEquals("https://silo.example/stream/s1/subtitles/4.sup?file_id=9&windowed=1&position=570.000&duration=240",
            Sup.windowUrl("https://silo.example/stream/s1/subtitles/4.sup?file_id=9", 570.0))
        assertEquals("https://silo.example/a/4.sup?windowed=1&position=0.000&duration=240", Sup.windowUrl("https://silo.example/a/4.sup", 0.0))
    }

    @Test fun theNextStretchIsAskedForBeforeThisOneEnds() {
        val from = 570_000_000L
        val to = from + Sup.WINDOW_S * 1_000_000L
        assertFalse(Sup.needsWindow(600_000_000, from, to))
        assertTrue("a jump back past the start", Sup.needsWindow(500_000_000, from, to))
        assertFalse(Sup.needsWindow(to - 61_000_000, from, to))
        assertTrue("a minute before the end", Sup.needsWindow(to - 60_000_000, from, to))
        assertTrue("nothing held yet", Sup.needsWindow(0, 0, 0))
    }

    /**
     * On the device a stretch of a 4K film came back empty after 118 s, and the next two did not come in 45 s.
     * The app asked again every ten seconds without end, each time a new read of the film on the server.
     */
    @Test fun aStretchWhichDoesNotComeIsAskedForAgainAtGrowingWaitsAndThenNoMore() {
        assertEquals(Sup.Answer.Pictures, Sup.answer(87, 256, emptyBefore = false))
        assertEquals("an empty answer in good time is a quiet part of the film", Sup.Answer.Quiet, Sup.answer(0, 300, emptyBefore = false))
        assertEquals("an empty answer after a long read is not believed the first time", Sup.Answer.NotYet, Sup.answer(0, 118_153, emptyBefore = false))
        assertEquals("the second time it is", Sup.Answer.Quiet, Sup.answer(0, 30_000, emptyBefore = true))
        assertEquals(Sup.Answer.NotYet, Sup.answer(null, 40_000, emptyBefore = false))
        assertTrue("not found stays not found", Sup.final(404))
        assertFalse("a busy server is asked again", Sup.final(503)); assertFalse(Sup.final(429)); assertFalse("no answer at all", Sup.final(0))
        assertEquals(20_000L, Sup.waitAfter(1))
        assertTrue("each wait is at least as long as the one before", Sup.WAITS_MS.toList().zipWithNext().all { (a, b) -> b >= a })
        assertEquals("after the last wait the asking stops", null, Sup.waitAfter(Sup.WAITS_MS.size + 1))
        assertTrue("a stretch is short enough for the server to read from the film itself", Sup.WINDOW_S <= 300)
        assertTrue("the next stretch is asked for before a slow answer would be late", Sup.RENEW_S * 1000L > Sup.TIMEOUT_MS)
    }

    @Test fun aPictureFileIsKnownByItsAddress() {
        assertTrue(Sup.isPicture("hdmv_pgs_subtitle", "https://silo.example/s/3.sup?file_id=1"))
        assertTrue(Sup.isPicture("pgs", "https://silo.example/s/3"))
        assertFalse("the server serves this one as text", Sup.isPicture("pgs", "https://silo.example/s/3.vtt"))
        assertFalse(Sup.isPicture("subrip", "https://silo.example/s/3.vtt?file_id=1"))
    }
}
