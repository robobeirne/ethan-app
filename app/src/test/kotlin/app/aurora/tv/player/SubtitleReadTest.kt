package app.aurora.tv.player

import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.extractor.text.CuesWithTiming
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.SubtitleParser
import app.aurora.silo.SubtitleForm
import app.aurora.tv.ui.player.subtitleMime
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The player's own readers, fed the file a Silo server sends for an SRT track.
 *
 * A device report on 0.39.0: subtitles ticked, nothing on the TV, and one "Skipping invalid index" in the log for
 * every line of the file. The file was WebVTT and the app had named it SRT.
 */
@RunWith(RobolectricTestRunner::class)
class SubtitleReadTest {
    // The form the Cube logged: WebVTT, timings with no hour, no cue numbers.
    private val served = """
        WEBVTT

        11:45.872 --> 11:49.292
        The tide is in.

        11:50.000 --> 11:52.100
        Bring the boat.

        11:53.500 --> 11:55.000
        <i>Music plays</i>
    """.trimIndent() + "\n"

    // What Silo's own converter writes for an SRT file: the cue numbers stay, commas turn to dots.
    private val converted = "WEBVTT\n\n1\n00:11:45.872 --> 00:11:49.292\nThe tide is in.\n\n2\n00:11:50.000 --> 00:11:52.100\nBring the boat.\n"

    private fun cues(mime: String, file: String): List<CuesWithTiming> {
        val parser = DefaultSubtitleParserFactory().create(Format.Builder().setSampleMimeType(mime).build())
        val out = mutableListOf<CuesWithTiming>()
        val bytes = file.toByteArray()
        parser.parse(bytes, 0, bytes.size, SubtitleParser.OutputOptions.allCues()) { out += it }
        return out
    }

    private val address = "https://silo.example/api/v2/stream/s1/subtitles/3.vtt?file_id=42"

    @Test fun readAsSrtTheServedFileGivesNoLine() {
        // 0.39.0 chose the reader by the codec, "subrip".
        assertEquals(0, cues(MimeTypes.APPLICATION_SUBRIP, served).size)
    }

    @Test fun readByItsAddressTheServedFileGivesEveryLine() {
        val mime = subtitleMime(SubtitleForm.of("subrip", address))
        assertEquals(MimeTypes.TEXT_VTT, mime)
        val got = cues(mime, served)
        assertEquals(3, got.size)
        assertEquals("The tide is in.", got[0].cues.single().text.toString())
        assertEquals(705_872_000L, got[0].startTimeUs)
        assertEquals("Music plays", got[2].cues.single().text.toString())
    }

    @Test fun theConvertersOwnOutputReadsToo() {
        val got = cues(subtitleMime(SubtitleForm.of("subrip", address)), converted)
        assertEquals(2, got.size)
        assertEquals("Bring the boat.", got[1].cues.single().text.toString())
    }

    @Test fun anUntouchedSrtFileStillReadsAsSrt() {
        val srt = "1\n00:11:45,872 --> 00:11:49,292\nThe tide is in.\n\n2\n00:11:50,000 --> 00:11:52,100\nBring the boat.\n"
        val mime = subtitleMime(SubtitleForm.of("subrip", "https://silo.example/api/v2/stream/s1/subtitles/3.srt?file_id=42&original=1"))
        assertEquals(MimeTypes.APPLICATION_SUBRIP, mime)
        assertEquals(2, cues(mime, srt).size)
    }
}
