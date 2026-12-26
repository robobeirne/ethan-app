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
