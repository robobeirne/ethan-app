package app.aurora.silo.lounge

import app.aurora.silo.StartRefusal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A Fire TV Cube's report on 0.42.0, 15 December 2026. Four faults, each held here by the rule which answers it:
 * films with 5.1 sound were remade by the server, a Dolby Vision 4K file was swapped for a 1080p one whatever
 * was ticked, a panel took no focus, and films sent as files stopped starting after an hour until the app was
 * restarted.
 */
class CubeReport42Test {
    /** The app sent "2" as the most channels it plays whenever no receiver showed, and every 5.1 file was converted. */
    @Test fun aFileSentAsItIsHasNoChannelCeiling() {
        assertNull("the player decodes and mixes down itself", DirectPlay.channelCeiling("original_http", receiverChannels = 2))
        assertNull(DirectPlay.channelCeiling("original_http", 6))
        // A stream the server makes is converted to fit what hangs off the device.
        assertEquals(2, DirectPlay.channelCeiling("progressive", 2))
        assertEquals(6, DirectPlay.channelCeiling("hls", 6))
    }

    /** With no Dolby Vision on the television the app declared no way to play a profile 8 file at all. */
    @Test fun dolbyVision8IsDeclaredByItsBaseLayerWhenTheDeviceDecodesTenBitHevc() {
        assertEquals(listOf(SoundPick.CLAIM, DirectPlay.DV8_CLAIM), DirectPlay.claims(hevc10 = true))
        assertEquals("no 10-bit HEVC decoder, no such claim", listOf(SoundPick.CLAIM), DirectPlay.claims(hevc10 = false))
        assertEquals("the name Silo knows", "client_dv8_base_layer_fallback_v1", DirectPlay.DV8_CLAIM)
    }

    /** What is declared is done: the file goes through the HEVC decoder, and the stream panel says so. */
    @Test fun aProfile8FileOnATelevisionWithoutDolbyVisionPlaysItsBaseLayer() {
        val note = DirectPlay.baseLayerNote(profile = 8, hdr10Plus = true, tvShowsDolbyVision = false, defectModel = false)
        assertTrue(note!!, "plays as HDR10" in note)
        assertNull("a television with Dolby Vision gets Dolby Vision", DirectPlay.baseLayerNote(8, false, tvShowsDolbyVision = true, defectModel = false))
        assertNull("profile 5 has no base layer an HEVC decoder shows rightly", DirectPlay.baseLayerNote(5, false, false, false))
        assertTrue("profile 7 as before", DirectPlay.baseLayerNote(7, false, true, false) != null)
        assertTrue("the sticks with the hybrid defect as before", DirectPlay.baseLayerNote(8, hdr10Plus = true, tvShowsDolbyVision = true, defectModel = true) != null)
        assertNull("not Dolby Vision at all", DirectPlay.baseLayerNote(null, true, false, true))
    }

    @Test fun aRefusedPickIsExplainedInWordsAViewerReads() {
        assertTrue("converting is turned off" in PickedFile.why("transcoding_disabled", "Transcoding is disabled."))
        assertTrue("HDR format" in PickedFile.why("hdr_transcode_unsupported", null))
        assertEquals("Silo's own words when the reason is new to the app", "No route.", PickedFile.why("something_new", " No route. "))
        assertEquals("Your server would not play the picked file on this device.", PickedFile.why(null, " "))
        assertFalse("the account's limit refuses every file alike", PickedFile.mayTryOthers(StartRefusal.LIMIT))
        assertTrue(PickedFile.mayTryOthers("transcoding_disabled")); assertTrue(PickedFile.mayTryOthers(null))
    }

    @Test fun theStreamPanelSaysWhichFilePlaysInPlaceOfTheOneAsked() {
        val refused = PickedFile.note("4K HDR · Dolby Digital+ 5.1", "1080p · TrueHD 7.1", "Converting is turned off.")
        assertEquals("Converting is turned off. Playing 1080p · TrueHD 7.1 in its place.", refused)
        val chosen = PickedFile.note("4K HDR · Dolby Digital+ 5.1", "1080p · TrueHD 7.1", null)
        assertTrue(chosen, chosen.startsWith("Your server chose 1080p · TrueHD 7.1 in place of 4K HDR · Dolby Digital+ 5.1."))
        assertTrue("and how to learn why", "Pick a version by hand" in chosen)
    }

    /**
     * The panel listed the sound tracks of the file asked for, one row, and marked the row the plan named in the
     * file which played, the second. No row was marked, no row took the focus and no key did anything.
     */
    @Test fun someRowOfTheTrackPanelAlwaysTakesTheFocus() {
        assertEquals("the plan's track", 1, TrackFocus.active(wanted = 1, default = 0, count = 4))
        assertEquals("a number the list does not have falls back to the default", 0, TrackFocus.active(1, 0, 1))
        assertEquals("no default marked: the first", 0, TrackFocus.active(7, -1, 3))
        assertEquals(2, TrackFocus.active(null, 2, 3))
        assertEquals(0, TrackFocus.active(null, -1, 0))
        assertEquals(TrackFocus.Row.Audio, TrackFocus.first(audioCount = 1, shownSubtitle = -1))
        assertEquals("no sound rows: the subtitle shown", TrackFocus.Row.Subtitle, TrackFocus.first(0, 2))
        assertEquals("nothing else: Off", TrackFocus.Row.Off, TrackFocus.first(0, -1))
    }

    /**
     * "Your server has sent nothing for 58 s" was said of a stream which had come in for two seconds and then
     * stopped, on a player whose every close ran out of time. That is a full buffer nothing plays from.
     */
    @Test fun aStreamWhichArrivedAndShowsNoPictureIsThePlayerNotTheServer() {
        // The player's own thread gives no sign of life.
        assertTrue(PlayerThread.stuck(threadSilentMs = PlayerThread.DEAD_MS, begun = true, aheadMs = 0, stuckMs = 0))
        assertFalse("a slow moment is not a dead player", PlayerThread.stuck(PlayerThread.SLOW_MS, true, 0, 0))
        // Film is held, the wait is long, and no picture has shown.
        assertTrue(PlayerThread.stuck(0, begun = false, aheadMs = 30_000, stuckMs = PlayerThread.WAIT_MS))
        assertFalse("a start still inside its wait", PlayerThread.stuck(0, false, 30_000, 5_000))
        assertFalse("nothing held: that is the server or the line", PlayerThread.stuck(0, false, 0, 60_000))
        assertFalse("a film which had begun and stalls is the stream's affair", PlayerThread.stuck(0, true, 30_000, 60_000))

        val said = LiveStats.stallCause(msSinceLastByte = 58_000, flowingKbps = null, needKbps = 3_000, linkKbps = null, playerStuck = true)
        assertEquals(PlayerThread.STUCK, said)
        assertFalse("the server is not blamed", "server has sent nothing" in said)
        assertTrue("Restart the app" in said); assertTrue("Your place is kept" in said)
        // Without that finding the old line stands.
        assertTrue("sent nothing for 58 s" in LiveStats.stallCause(58_000, null, 3_000, null))
    }

    @Test fun aThreadsPlaceFitsALogLine() {
        val frames = (1..40).map { "MediaCodec.native_stop:$it" }
        val line = PlayerThread.place("ExoPlayer:Playback (RUNNABLE)", frames)
        assertTrue(line.startsWith("ExoPlayer:Playback (RUNNABLE): MediaCodec.native_stop:1 < MediaCodec.native_stop:2"))
        assertEquals("the top of the stack, where the thread stands", 14, line.split(" < ").size)
        assertEquals("T: no frames", PlayerThread.place("T", emptyList()))
    }
}
