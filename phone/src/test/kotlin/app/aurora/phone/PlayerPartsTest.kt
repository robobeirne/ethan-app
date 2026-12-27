@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package app.aurora.phone

import androidx.media3.common.C
import androidx.media3.common.Format
import app.aurora.silo.SubtitleForm
import app.aurora.silo.SubtitleTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The player's helpers without the player: subtitle files, and tracks that describe the picture. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlayerPartsTest {
    private val srt = "1\n00:00:01,000 --> 00:00:03,000\nHello there.\n\n2\n00:00:05,500 --> 00:00:07,000\nGood night.\n"

    @Test fun aSubtitleFileShowsItsLinesAtTheirTimes() {
        // Announced as WebVTT, as servers do; the bytes decide.
        val lines = SideText.read(srt.toByteArray(), SubtitleForm.WebVtt)
        assertNull(lines.fault)
        fun at(ms: Long) = SideText.at(lines.cues, ms).joinToString { it.text.toString() }
        assertEquals("", at(500))
        assertEquals("Hello there.", at(1_500))
        assertEquals("", at(4_000))
        assertEquals("Good night.", at(6_000))
    }

    /** A web subtitle gives every line "the last line" as its place, which no room below moves: it lay under the buttons, and the chosen height did nothing. */
    @Test fun webSubtitlesStayClearOfTheButtons() {
        val unset = androidx.media3.common.text.Cue.DIMEN_UNSET
        val vtt = "WEBVTT\n\n00:01.000 --> 00:02.000\nLow tide\n\n00:03.000 --> 00:05.000\nWho goes?\n\n00:03.000 --> 00:05.000\nA friend\n\n00:06.000 --> 00:07.000 line:10%\nA sign\n"
        val lines = SideText.read(vtt.toByteArray(), SubtitleForm.WebVtt).cues
        assertTrue("the file's own lines carry a place", SideText.at(lines, 1_500).single().line != unset)
        val one = SubtitleLook.placed(SideText.at(lines, 1_500), 0.3f, true).single()
        assertEquals(unset, one.line); assertEquals("Low tide", one.text.toString())
        // Two at once stay two lines, stacked as web subtitles are: the first at the foot, the next above it.
        val two = SubtitleLook.placed(SideText.at(lines, 3_500), 0.07f, false).single()
        assertEquals(unset, two.line); assertEquals("A friend\nWho goes?", two.text.toString())
        // A line the film put at the top stays there.
        assertEquals(0.1f, SubtitleLook.placed(SideText.at(lines, 6_500), 0.3f, true).single().line, 0.001f)
        // A picture at the foot of the frame rises while the buttons stand, and only then.
        val picture = androidx.media3.common.text.Cue.Builder().setBitmap(android.graphics.Bitmap.createBitmap(8, 8, android.graphics.Bitmap.Config.ARGB_8888)).setLine(0.85f, androidx.media3.common.text.Cue.LINE_TYPE_FRACTION).setLineAnchor(androidx.media3.common.text.Cue.ANCHOR_TYPE_START).setBitmapHeight(0.1f).build()
        assertEquals(0.6f, SubtitleLook.placed(listOf(picture), 0.3f, true).single().line, 0.001f)
        assertEquals(0.85f, SubtitleLook.placed(listOf(picture), 0.07f, false).single().line, 0.001f)
    }

    @Test fun anEmptyFileSaysSo() = assertNotNull(SideText.read("WEBVTT\n\n".toByteArray(), SubtitleForm.WebVtt).fault)

    @Test fun onlyTextFilesWithAnAddressAreOffered() {
        val all = listOf(
            SubtitleTrack("a", 0, codec = "srt", url = "/stream/a.vtt"), SubtitleTrack("b", 1, codec = "srt"),
            SubtitleTrack("c", 2, codec = "hdmv_pgs_subtitle", url = "/stream/c.sup"), SubtitleTrack("d", 3, codec = "srt", delivery = "embedded", url = "/x"),
        )
        assertEquals(listOf("a"), SideText.usable(all).map { it.trackId })
    }

    @Test fun tracksThatDescribeThePictureAreMarked() {
        for (yes in listOf("Audio Description", "English AD", "English (audio-described)", "Descriptive audio", "DVS")) assertTrue(yes, Described.says(yes))
        for (no in listOf(null, "English", "Director's commentary", "Mad Dog mix", "Radio play", "ad-libbed")) assertFalse(no.orEmpty(), Described.says(no))
        assertTrue(Described.says(Format.Builder().setRoleFlags(C.ROLE_FLAG_DESCRIBES_VIDEO).build()))
    }
}
