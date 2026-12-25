package app.aurora.tv.player

import android.os.Handler
import android.os.Looper
import app.aurora.silo.SubtitleForm
import app.aurora.silo.SubtitleTrack
import app.aurora.tv.ui.player.SidecarText
import okhttp3.OkHttpClient
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.Duration
import java.util.concurrent.TimeUnit

/**
 * Subtitle files fetched and drawn by the app.
 *
 * The device report on 0.39.0 held two faults with one root. Text subtitles were never drawn, and a film froze for
 * minutes with 1 MB held while its subtitle file was still on its way. Both came from handing the file to the
 * player as part of the film.
 */
@RunWith(RobolectricTestRunner::class)
class SidecarTextTest {
    private val served = "WEBVTT\n\n11:45.872 --> 11:49.292\nThe tide is in.\n\n11:50.000 --> 11:52.100\nBring the boat.\n\n11:53.500 --> 11:55.000\n<i>Music plays</i>\n"
    private val srt = "1\n00:11:45,872 --> 00:11:49,292\nThe tide is in.\n\n2\n00:11:50,000 --> 00:11:52,100\nBring the boat.\n"

    private val server = MockWebServer()
    private val main = Handler(Looper.getMainLooper())
    private var position = 0L
    private var note: String? = null
    private val notes = mutableListOf<String?>()
    private lateinit var text: SidecarText
    private val track = SubtitleTrack("t3", 3, codec = "subrip", language = "en")

    @Before fun open() {
        server.start()
        text = SidecarText(OkHttpClient(), main) { position }
        text.onNote = { note = it; notes += it }
    }
    @After fun close() { text.release(); server.close() }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    private fun until(what: String, ms: Long = 8_000, done: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        // The lines are drawn on a 50 ms beat of the main clock, which a test moves by hand.
        while (!done()) { assertTrue("waited $ms ms for: $what", System.currentTimeMillis() < end); Thread.sleep(20); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(60)) }
    }
    private fun lines() = text.showing.map { it.text.toString() }

    // ---- reading

    @Test fun aWebVttFileAnnouncedAsSrtIsReadAll() {
        // 0.39.0 read this file as SRT and kept no line.
        val got = SidecarText.read(served.toByteArray(), SubtitleForm.SubRip)
        assertEquals(SubtitleForm.WebVtt, got.form)
        assertEquals(3, got.cues.size)
        assertNull(got.fault)
    }

    @Test fun anSrtFileAnnouncedAsWebVttIsReadAllToo() {
        val got = SidecarText.read(srt.toByteArray(), SubtitleForm.WebVtt)
        assertEquals(SubtitleForm.SubRip, got.form)
        assertEquals(2, got.cues.size)
        assertNull(got.fault)
    }

    @Test fun aFileWithNoLineSaysSo() {
        assertEquals(SidecarText.NO_LINES, SidecarText.read("WEBVTT\n\n".toByteArray(), SubtitleForm.WebVtt).fault)
        assertEquals(SidecarText.NO_LINES, SidecarText.read(ByteArray(0), SubtitleForm.SubRip).fault)
        assertTrue(SidecarText.read("<html><body>Not found</body></html>".toByteArray(), SubtitleForm.WebVtt).fault != null)
    }

    @Test fun aLineShowsFromItsStartToItsEnd() {
        val cues = SidecarText.read(served.toByteArray(), SubtitleForm.WebVtt).cues
        fun at(ms: Long) = SidecarText.at(cues, ms * 1000).map { it.text.toString() }
        assertEquals(emptyList<String>(), at(705_000))
        assertEquals(listOf("The tide is in."), at(705_872))
        assertEquals(listOf("The tide is in."), at(709_291))
        assertEquals(emptyList<String>(), at(709_292))
        assertEquals(listOf("Bring the boat."), at(711_000))
        assertEquals(listOf("Music plays"), at(714_000))
        assertEquals(emptyList<String>(), at(900_000))
    }

    // ---- fetching

    @Test fun theLinesFollowTheFilmsClock() {
        server.enqueue(MockResponse.Builder().body(served).build())
        text.show(track, server.url("/stream/s1/subtitles/3.vtt?file_id=42").toString())
        position = 706_000
        until("the first line") { lines() == listOf("The tide is in.") }
        assertNull(note)
        position = 710_500; until("the second line") { lines() == listOf("Bring the boat.") }
        // A jump back shows the earlier line again: the lines hang on the position, not on a queue.
        position = 706_000; until("the first line again") { lines() == listOf("The tide is in.") }
        position = 720_000; until("a clear screen") { lines().isEmpty() }
        text.hide()
        assertTrue(lines().isEmpty())
    }

    @Test fun aDelayMovesTheLinesOnTheFilmAtOnce() {
        assertFalse("no subtitle on, nothing to move", text.shift(500))
        server.enqueue(MockResponse.Builder().body(served).build())
        text.show(track, server.url("/stream/s1/subtitles/3.vtt?file_id=42").toString())
        position = 710_500
        until("the second line") { lines() == listOf("Bring the boat.") }
        assertTrue(text.shift(2_000))
        until("two seconds later the first line is still up") { lines() == listOf("The tide is in.") }
        assertTrue(text.shift(0))
        until("and back") { lines() == listOf("Bring the boat.") }
        assertEquals("the file was fetched once", 1, server.requestCount)
    }

    @Test fun aSlowServerNeverHoldsTheCallAndGetsALine() {
        // The server takes its time to cut the subtitle out of the film. On the device this froze the film.
        server.enqueue(MockResponse.Builder().body(served).headersDelay(1500, TimeUnit.MILLISECONDS).build())
        val began = System.currentTimeMillis()
        text.show(track, server.url("/stream/s1/subtitles/3.vtt?file_id=42").toString())
        assertTrue("show() waited for the server", System.currentTimeMillis() - began < 500)
        idle(); assertNull(note)
        // Four seconds on the film's clock with no file: one line says why no subtitle shows.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(SidecarText.SLOW_AFTER_MS + 100))
        assertEquals(SidecarText.SLOW, note)
        position = 706_000
        until("the file to arrive") { lines() == listOf("The tide is in.") }
        assertNull("the line clears once the subtitles are in", note)
    }

    @Test fun aMissingFileSaysSoAndASecondChoiceWorks() {
        server.enqueue(MockResponse.Builder().code(404).build())
        text.show(track, server.url("/stream/s1/subtitles/3.vtt?file_id=42").toString())
        until("the fault") { note == SidecarText.NOT_LOADED }
        assertTrue(lines().isEmpty())
        server.enqueue(MockResponse.Builder().body(srt).build())
        text.show(track.copy(trackId = "t4"), server.url("/stream/s1/subtitles/4.srt?file_id=42&original=1").toString())
        position = 706_000
        until("the other file") { lines() == listOf("The tide is in.") }
        assertNull(note)
    }

    @Test fun aFileReadOnceIsNotFetchedAgain() {
        server.enqueue(MockResponse.Builder().body(served).build())
        val url = server.url("/stream/s1/subtitles/3.vtt?file_id=42").toString()
        position = 706_000
        text.show(track, url); until("the first show") { lines().isNotEmpty() }
        text.hide()
        // A jump back with subtitles off shows the missed line: the file is already here.
        text.show(track, url); idle()
        assertEquals(listOf("The tide is in."), lines())
        assertEquals(1, server.requestCount)
    }

    // ---- picture subtitles

    private fun segment(pts90k: Long, type: Int, vararg payload: Int): ByteArray {
        val h = ByteArray(13)
        h[0] = 'P'.code.toByte(); h[1] = 'G'.code.toByte()
        for (i in 0..3) h[2 + i] = (pts90k shr (24 - 8 * i)).toByte()
        h[10] = type.toByte(); h[11] = (payload.size shr 8).toByte(); h[12] = payload.size.toByte()
        return h + ByteArray(payload.size) { payload[it].toByte() }
    }

    /** A two-pixel picture at [seconds], placed at the middle of a 1920 by 1080 frame, low down. */
    private fun pictureAt(seconds: Long): ByteArray {
        val t = seconds * 90_000
        return segment(t, 0x16, 0x07, 0x80, 0x04, 0x38, 0x10, 0, 1, 0x80, 0, 0, 1, 0, 0, 0, 0, 0x03, 0xC0, 0x03, 0x84) +
            segment(t, 0x14, 0, 0, 1, 235, 128, 128, 255) +
            segment(t, 0x15, 0, 0, 0, 0xC0, 0, 0, 6, 0, 2, 0, 1, 1, 1) +
            segment(t, 0x80)
    }
    /** The screen cleared at [seconds]: a composition which holds no picture. */
    private fun clearAt(seconds: Long): ByteArray = segment(seconds * 90_000, 0x16, 0x07, 0x80, 0x04, 0x38, 0x10, 0, 2, 0, 0, 0, 0) + segment(seconds * 90_000, 0x80)

    /**
     * Picture subtitles on a 4K film stopped the film: their file, the slowest to arrive, was loaded as part of it,
     * and then read as text. The app now asks for a stretch around the film's place and draws the picture itself.
     */
    @Test fun pictureSubtitlesAreDrawnAStretchAtATime() {
        server.enqueue(MockResponse.Builder().body(okio.Buffer().write(pictureAt(10) + clearAt(12))).build())
        val pgs = SubtitleTrack("t4", 4, codec = "hdmv_pgs_subtitle", language = "en")
        position = 11_000
        text.show(pgs, server.url("/stream/s1/subtitles/4.sup?file_id=42").toString())
        until("the picture") { text.showing.size == 1 }
        val cue = text.showing.single()
        assertEquals(2, cue.bitmap!!.width)
        assertEquals("placed where the film's own track places it", 0.5f, cue.position, 0.001f)
        val first = server.takeRequest().url.toString()
        assertTrue("a stretch, not the whole track: $first", first.endsWith("4.sup?file_id=42&windowed=1&position=0.000&duration=240"))
        assertNull(note)
        // The screen is cleared when the file says so.
        position = 12_500
        until("the clearing") { text.showing.isEmpty() }
        // A jump far ahead: the next stretch is asked for, from half a minute before the new place.
        server.enqueue(MockResponse.Builder().body(okio.Buffer().write(pictureAt(2_000))).build())
        position = 2_001_000
        until("the picture after the jump") { text.showing.size == 1 }
        assertTrue(server.takeRequest().url.toString().contains("position=1971.000"))
        assertEquals(2, server.requestCount)
    }

    @Test fun pictureSubtitlesWhichDoNotLoadSaySoAndTheFilmPlaysOn() {
        server.enqueue(MockResponse.Builder().code(404).build())
        text.show(SubtitleTrack("t4", 4, codec = "pgs", language = "en"), server.url("/stream/s1/subtitles/4.sup?file_id=42").toString())
        until("the fault") { note == SidecarText.NOT_LOADED }
        assertTrue(text.showing.isEmpty())
        // Not found stays not found: the server is not asked again.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(app.aurora.silo.Sup.WAITS_MS.sum() + 5_000))
        assertEquals(1, server.requestCount)
    }

    /**
     * On the device a 4K film's first stretch came back empty after 118 s, the next two did not come, the screen
     * said nothing more, and the app asked every ten seconds without end. A stretch which does not come is now
     * asked for again at growing waits, the screen says so, and the pictures show when it does come.
     */
    @Test fun aStretchTheServerIsSlowOverIsAskedForAgainAndThenDrawn() {
        server.enqueue(MockResponse.Builder().code(503).build())
        server.enqueue(MockResponse.Builder().body(okio.Buffer().write(pictureAt(10) + clearAt(12))).build())
        position = 11_000
        text.show(SubtitleTrack("t4", 4, codec = "pgs", language = "en"), server.url("/stream/s1/subtitles/4.sup?file_id=42").toString())
        until("the line about asking again") { note == SidecarText.ASKING }
        assertEquals("not at once: the server is busy", 1, server.requestCount)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(app.aurora.silo.Sup.WAITS_MS[0] - 2_000))
        assertEquals(1, server.requestCount)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(3_000))
        until("the picture") { text.showing.size == 1 }
        assertNull("the line goes when the pictures are in", note)
        assertEquals(2, server.requestCount)
    }

    /** A stretch with no subtitle in it, answered in good time, is a quiet part of the film, and the screen says the subtitles are on. */
    @Test fun aQuietStretchSaysSo() {
        server.enqueue(MockResponse.Builder().body("").build())
        position = 11_000
        text.show(SubtitleTrack("t4", 4, codec = "pgs", language = "en"), server.url("/stream/s1/subtitles/4.sup?file_id=42").toString())
        until("the line") { note == SidecarText.QUIET }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(60_000))
        assertEquals("the stretch is held: nothing is asked for again", 1, server.requestCount)
    }

    /**
     * With the control bar up, subtitle text was drawn underneath the buttons. A picture subtitle carries its own
     * place, low in the frame, and the room the view keeps below plain lines does not move it.
     */
    @Test fun aSubtitleIsDrawnClearOfTheControlBar() {
        server.enqueue(MockResponse.Builder().body(okio.Buffer().write(pictureAt(10))).build())
        position = 11_000
        text.show(SubtitleTrack("t4", 4, codec = "pgs", language = "en"), server.url("/stream/s1/subtitles/4.sup?file_id=42").toString())
        until("the picture") { text.showing.size == 1 }
        val low = text.showing.single()
        assertTrue("the film places it low: ${low.line}", low.line + low.bitmapHeight > SidecarText.CLEAR_BELOW)
        val up = SidecarText.lifted(low)
        assertTrue("its lower edge clears the bar: ${up.line}", up.line + up.bitmapHeight <= SidecarText.CLEAR_BELOW + 0.001f)
        assertEquals("and it keeps its place across", low.position, up.position, 0f)
        // A plain line has no place of its own: the view keeps room below it, and the line is left alone.
        val plain = androidx.media3.common.text.Cue.Builder().setText("Hello").build()
        assertTrue(SidecarText.lifted(plain) === plain)
        // A line placed by number from the bottom moves up by whole lines.
        val last = androidx.media3.common.text.Cue.Builder().setText("Hello").setLine(-1f, androidx.media3.common.text.Cue.LINE_TYPE_NUMBER).build()
        assertTrue(SidecarText.lifted(last).line < -5f)
        // A line placed at the top stays there.
        val top = androidx.media3.common.text.Cue.Builder().setText("Sign").setLine(0.05f, androidx.media3.common.text.Cue.LINE_TYPE_FRACTION).build()
        assertTrue(SidecarText.lifted(top) === top)
    }

    /**
     * A jump back with subtitles off shows the missed line for a moment. Nobody chose that: on the device its
     * late file put "still preparing" on screen, read as a subtitle fetched before any was chosen.
     */
    @Test fun aPeekAfterAJumpBackSaysNothingWhenItsFileIsLate() {
        server.enqueue(MockResponse.Builder().body(served).headersDelay(1, TimeUnit.SECONDS).build())
        text.show(track, server.url("/stream/s1/subtitles/3.vtt?file_id=42").toString(), peek = true)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(SidecarText.SLOW_AFTER_MS + 100))
        assertNull(note)
    }

    @Test fun turningSubtitlesOffDropsAFetchUnderWay() {
        server.enqueue(MockResponse.Builder().body(served).headersDelay(800, TimeUnit.MILLISECONDS).build())
        text.show(track, server.url("/stream/s1/subtitles/3.vtt?file_id=42").toString())
        text.hide()
        position = 706_000
        Thread.sleep(1200); idle()
        assertTrue(lines().isEmpty())
        assertNull(note)
    }
}
