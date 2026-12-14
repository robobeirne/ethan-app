package app.aurora.silo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The form a subtitle file is read in. A device report on 0.39.0 found text subtitles ticked and never drawn: Silo
 * lists an SRT track as "subrip" and serves it as WebVTT, and the app read the file by its codec.
 */
class SubtitleFormTest {
    private val base = "https://silo.example/api/v2/stream/s1/subtitles"

    @Test fun anSrtTrackServedAsWebVttIsReadAsWebVtt() {
        // The address Silo publishes for an SRT track when the client did not ask for the original file.
        assertEquals(SubtitleForm.WebVtt, SubtitleForm.of("subrip", "$base/3.vtt?file_id=42"))
        assertEquals(SubtitleForm.WebVtt, SubtitleForm.of("srt", "$base/3.vtt?file_id=42"))
        assertEquals(SubtitleForm.WebVtt, SubtitleForm.of("mov_text", "$base/1.vtt?file_id=42"))
    }

    @Test fun aBareSrtAddressIsWebVttAndOnlyTheMarkedOneIsSrt() {
        // Silo answers a bare .srt with WebVTT. original=1 marks the untouched file.
        assertEquals(SubtitleForm.WebVtt, SubtitleForm.of("subrip", "$base/3.srt?file_id=42"))
        assertEquals(SubtitleForm.SubRip, SubtitleForm.of("subrip", "$base/3.srt?file_id=42&original=1"))
        assertEquals(SubtitleForm.WebVtt, SubtitleForm.of("subrip", "$base/3.srt?file_id=42&original=10"))
    }

    @Test fun styledSubtitlesKeepTheirForm() {
        assertEquals(SubtitleForm.Ssa, SubtitleForm.of("ass", "$base/2.ass?file_id=42"))
        assertEquals(SubtitleForm.Ssa, SubtitleForm.of("subrip", "$base/2.ssa?file_id=42"))
        assertEquals(SubtitleForm.Ttml, SubtitleForm.of(null, "$base/2.ttml"))
    }

    @Test fun anAddressWithNoFormAsksTheCodec() {
        assertEquals(SubtitleForm.SubRip, SubtitleForm.of("subrip", "$base/3?file_id=42"))
        assertEquals(SubtitleForm.Ssa, SubtitleForm.of("ASS", "$base/3"))
        assertEquals(SubtitleForm.WebVtt, SubtitleForm.of(null, "$base/3"))
        // A dot in the host is not a file ending.
        assertEquals(SubtitleForm.SubRip, SubtitleForm.of("srt", "https://silo.example/subs/3"))
    }

    // The head of the file the Cube logged: WebVTT timings with no hour and no cue number.
    private val served = "WEBVTT\n\n11:45.872 --> 11:49.292\nThe tide is in.\n\n11:50.000 --> 11:52.100\nBring the boat.\n"
    private val srt = "1\n00:11:45,872 --> 00:11:49,292\nThe tide is in.\n\n2\n00:11:50,000 --> 00:11:52,100\nBring the boat.\n"

    @Test fun theHeadOfAFileSaysWhatItIs() {
        assertEquals(SubtitleForm.WebVtt, SubtitleForm.sniff(served))
        assertEquals(SubtitleForm.WebVtt, SubtitleForm.sniff("﻿WEBVTT - made by a server\n\n"))
        assertEquals(SubtitleForm.SubRip, SubtitleForm.sniff(srt))
        assertEquals(SubtitleForm.SubRip, SubtitleForm.sniff("\r\n" + srt.replace("\n", "\r\n")))
        assertEquals(SubtitleForm.Ssa, SubtitleForm.sniff("[Script Info]\nTitle: x\n"))
        assertEquals(SubtitleForm.Ttml, SubtitleForm.sniff("<?xml version=\"1.0\"?><tt xmlns=\"http://www.w3.org/ns/ttml\">"))
        assertNull(SubtitleForm.sniff(""))
        assertNull(SubtitleForm.sniff("<html><body>Not found</body></html>"))
    }

    @Test fun aFileInTheAnnouncedFormHasNoFault() {
        assertNull(SubtitleForm.fault(SubtitleForm.WebVtt, served))
        assertNull(SubtitleForm.fault(SubtitleForm.SubRip, srt))
        // A head no rule knows, with timing lines in it, is left to the player.
        assertNull(SubtitleForm.fault(SubtitleForm.WebVtt, "NOTE odd\n\n00:01.000 --> 00:02.000\nHi\n"))
    }

    @Test fun theFaultOfVersion039IsSaidOnScreen() {
        // The 0.39.0 case: the file is WebVTT and the player was told SRT.
        val fault = SubtitleForm.fault(SubtitleForm.SubRip, served)
        assertNotNull(fault)
        assertEquals("These subtitles arrived as WebVTT, not SRT, and cannot be drawn. Pick another.", fault)
        // With the form taken from the address the same file passes.
        assertNull(SubtitleForm.fault(SubtitleForm.of("subrip", "$base/3.vtt?file_id=42"), served))
    }

    @Test fun anEmptyOrMissingFileIsSaidToo() {
        assertEquals("This subtitle file holds no lines. Pick another.", SubtitleForm.fault(SubtitleForm.WebVtt, "WEBVTT\n\n"))
        assertEquals("This subtitle file holds no lines. Pick another.", SubtitleForm.fault(SubtitleForm.WebVtt, ""))
        assertEquals("These subtitles did not load. Choose them again, or pick another.", SubtitleForm.fault(SubtitleForm.WebVtt, null))
    }
}
