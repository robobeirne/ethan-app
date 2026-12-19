package app.aurora.silo.lounge

import app.aurora.silo.AudioPassthrough
import app.aurora.silo.AudioTrack
import app.aurora.silo.DeviceProfile
import app.aurora.silo.TestDevice
import app.aurora.silo.Version
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Lossless sound decoded by the app itself (0.44.0). A Fire TV has no decoder for Dolby TrueHD or DTS-HD, and a
 * film with only such sound was remade by the server for every television without a receiver. The rules: what
 * the app's decoder adds, where it is declared, and when a Dolby track beside the lossless one plays first.
 */
class OwnSoundTest {
    private val fireTv = listOf("aac", "ac3", "eac3", "flac", "opus", "vorbis", "mp3", "pcm")
    private val own = listOf("truehd", "dts")
    private val all: (String) -> Boolean = { true }

    private fun device(passes: List<String> = emptyList(), pcm: Int = 2, base: DeviceProfile = TestDevice.profile) = base.copy(
        capabilities = base.capabilities.copy(
            codecsAudio = OwnSound.decodes(base.capabilities.codecsAudio, own, null),
            audioPassthrough = AudioPassthrough(passthroughCodecs = passes, spatializerEnabled = false, maxChannels = 6, entries = emptyList()),
        ),
        context = base.context.copy(deliveries = base.context.deliveries.mapValues { (name, d) -> d.copy(audioDecodeCodecs = OwnSound.decodes(d.audioDecodeCodecs, own, name), audioPassthroughCodecs = passes) }),
        ownSound = own, pcmChannels = pcm,
    )

    @Test fun theAppsDecoderAddsOnlyWhatTheDeviceLacks() {
        assertEquals(listOf("truehd", "dts", "alac"), OwnSound.adds(on = true, loaded = true, device = fireTv, has = all))
        assertEquals("the setting is the switch", emptyList<String>(), OwnSound.adds(false, true, fireTv, all))
        assertEquals("no library on the device, nothing declared", emptyList<String>(), OwnSound.adds(true, false, fireTv, all))
        assertEquals("the decoder itself is asked, kind by kind", listOf("truehd"), OwnSound.adds(true, true, fireTv) { it == "audio/true-hd" })
        assertEquals("both DTS names are one kind", listOf("dts"), OwnSound.adds(true, true, fireTv) { it.startsWith("audio/vnd.dts") })
        assertEquals("a library which fails to answer declares nothing", emptyList<String>(), OwnSound.adds(true, true, fireTv) { throw UnsatisfiedLinkError("no library") })
        assertEquals("the names Silo knows", setOf("truehd", "dts"), setOf(OwnSound.KINDS["audio/true-hd"], OwnSound.KINDS["audio/vnd.dts.hd"]))
    }

    @Test fun itIsDeclaredOnTheFileAndItsCopyNotOnSegments() {
        assertEquals(fireTv + own, OwnSound.decodes(fireTv, own, "original_http"))
        assertEquals(fireTv + own, OwnSound.decodes(fireTv, own, "progressive"))
        assertEquals("a stream cut into segments keeps the device's own list", fireTv, OwnSound.decodes(fireTv, own, "hls"))
        assertEquals("the device as a whole lists everything", fireTv + own, OwnSound.decodes(fireTv, own, null))
        assertEquals("nothing twice", fireTv, OwnSound.decodes(fireTv, listOf("flac"), "original_http"))
    }

    @Test fun aFileWithLosslessSoundOnlyNowCountsAsPlayable() {
        val film = Version("1", resolution = "1080p", audioTracks = listOf(AudioTrack("dts", "eng", "DTS-HD MA 5.1", 6, default = true)))
        assertFalse("before: the server had to convert it", VersionPick.soundPlays(film, TestDevice.profile::playsSound))
        val d = device()
        assertTrue(VersionPick.soundPlays(film, d::playsSound))
        assertTrue(d.playsSound("truehd")); assertFalse("only with the app's help", d.playsSoundPlainly("truehd"))
        assertTrue("Dolby Digital needs no help", d.playsSoundPlainly("ac3"))
        assertTrue("on segments the device's own list stands", "truehd" !in d.context.deliveries.getValue("hls").audioDecodeCodecs)
        assertTrue("truehd" in d.context.deliveries.getValue("original_http").audioDecodeCodecs)
        assertTrue("a receiver which takes TrueHD plays it plainly", device(passes = listOf("truehd")).playsSoundPlainly("truehd"))
    }

    @Test fun aDeviceWhoseOwnDecoderFailedIsDeclaredWithoutIt() {
        val bare = device().withoutOwnSound()
        assertFalse(bare.playsSound("truehd")); assertFalse(bare.playsSound("dts"))
        assertEquals(TestDevice.profile.capabilities.codecsAudio, bare.capabilities.codecsAudio)
        assertEquals(TestDevice.profile.context.deliveries.getValue("original_http").audioDecodeCodecs, bare.context.deliveries.getValue("original_http").audioDecodeCodecs)
        assertTrue(bare.ownSound.isEmpty())
        assertTrue("nothing to take away, the same device", TestDevice.profile.withoutOwnSound() === TestDevice.profile)
    }

    // A film as most are: lossless first, Dolby Digital for everything else, and a commentary.
    private val tracks = listOf(
        AudioTrack("truehd", "eng", "TrueHD Atmos 7.1", 8, default = true), AudioTrack("ac3", "eng", "Dolby Digital 5.1", 6), AudioTrack("ac3", "eng", "Commentary", 2),
    )
    private fun twin(t: List<AudioTrack>, named: Int, d: DeviceProfile) = OwnSound.twin(t, named, d.pcmChannels, d::playsSoundPlainly, d::passesSound)

    @Test fun onATelevisionTheDolbyTrackBesideTheLosslessOnePlays() {
        assertEquals("stereo either way, and the device's own decoder does it", 1, twin(tracks, 0, device()))
        assertEquals("a sound bar gets its 5.1 as a bitstream", 1, twin(tracks, 0, device(passes = listOf("ac3", "eac3"))))
        assertNull("the plan named the Dolby track already", twin(tracks, 1, device()))
    }

    @Test fun aReceiverWhichTakesSurroundPcmKeepsTheLosslessTrack() {
        assertNull("7.1 PCM out: lossless in full", twin(tracks, 0, device(pcm = 8)))
        assertNull("5.1 PCM out against a 5.1 Dolby track: lossless wins", twin(tracks, 0, device(passes = listOf("ac3"), pcm = 6)))
        assertNull("a receiver which takes TrueHD gets the bitstream", twin(tracks, 0, device(passes = listOf("truehd", "ac3"))))
    }

    @Test fun aFileWithNoTwinPlaysThroughTheAppsDecoder() {
        assertNull("lossless only", twin(listOf(AudioTrack("dts", "eng", "DTS-HD MA 5.1", 6, default = true)), 0, device()))
        assertNull("a commentary is no twin", twin(listOf(tracks[0], tracks[2]), 0, device()))
        assertNull("another language is no twin", twin(listOf(tracks[0], AudioTrack("ac3", "fre", null, 6)), 0, device()))
        assertNull("another lossless track is no twin", twin(listOf(tracks[0], AudioTrack("dts", "eng", "DTS-HD MA", 8)), 0, device()))
        assertNull("no such track", twin(tracks, 7, device()))
    }

    @Test fun theBestTwinIsTheOneWhichReachesTheOutputWithMostChannels() {
        val three = listOf(tracks[0], AudioTrack("ac3", "en", null, 2), AudioTrack("eac3", "eng", null, 6))
        assertEquals("5.1 through the sound bar beats stereo", 2, twin(three, 0, device(passes = listOf("eac3"))))
        assertEquals("equal on a television: the first in the file", 1, twin(listOf(tracks[0], AudioTrack("ac3", "eng", null, 6), AudioTrack("eac3", "eng", null, 6)), 0, device()))
        assertTrue(OwnSound.twinLine(tracks, 0, 1).startsWith("sound: track 2 (ac3 6 ch) in place of track 1 (truehd 8 ch)"))
    }

    @Test fun theStreamPanelSaysWhoDecodes() {
        assertEquals("decoded by the app", OwnSound.label("ffmpeg7.1-truehd"))
        assertEquals("c2.dolby.eac3.decoder", OwnSound.label("c2.dolby.eac3.decoder"))
        assertNull(OwnSound.label(null))
        assertEquals("sent to the receiver", OwnSound.label(OwnSound.RECEIVER))
        assertTrue(OwnSound.failed("FfmpegAudioRenderer")); assertFalse(OwnSound.failed("MediaCodecAudioRenderer")); assertFalse(OwnSound.failed(null))
        assertEquals("Plays truehd, dts (FFmpeg 7.1)", OwnSound.line(true, own, "7.1"))
        assertEquals("Not loaded on this device", OwnSound.line(false, emptyList(), null))
        assertEquals("Off in Settings, or nothing to add", OwnSound.line(true, emptyList(), "7.1"))
    }

    // The Cube report on 0.44.0: with the app's decoder beside the device's, the player listed a file's tracks
    // as Dolby Digital, commentary, commentary, TrueHD. "Track 2" then played a commentary.
    @Test fun thePlayersListIsPutBackInTheFilesOrder() {
        val listed = listOf("ac3" to 1, "commentary a" to 2, "commentary b" to 3, "truehd" to 0)
        assertEquals(listOf("truehd", "ac3", "commentary a", "commentary b"), SoundPick.inFileOrder(listed) { it.second }.map { it.first })
        // Two tracks, the lossless one first in the file and last in the player's list.
        assertEquals(listOf("dts", "commentary"), SoundPick.inFileOrder(listOf("commentary" to 1, "dts" to 0)) { it.second }.map { it.first })
    }

    @Test fun aListWithAnUnknownPlaceIsLeftAsItCame() {
        val listed = listOf("a" to 1, "b" to -1, "c" to 0)
        assertEquals(listed, SoundPick.inFileOrder(listed) { it.second })
        val twice = listOf("a" to 1, "b" to 1)
        assertEquals(twice, SoundPick.inFileOrder(twice) { it.second })
    }

    @Test fun aFixedQualityIsExplainedNotLowered() {
        assertEquals("This file needs 38 Mbps and about 25 Mbps arrives. Quality is fixed, so nothing is lowered. Set Preferred quality to Auto to let the app lower it.", StallWords.fixedQuality(38_153, 25_000))
        assertEquals("This file needs 38 Mbps. Quality is fixed, so nothing is lowered. Set Preferred quality to Auto to let the app lower it.", StallWords.fixedQuality(38_153, 45_000))
        assertEquals("Quality is fixed, so nothing is lowered. Set Preferred quality to Auto to let the app lower it.", StallWords.fixedQuality(null, null))
    }

    @Test fun aConvertedStreamGivesWayToADolbySurroundTrackTheReceiverTakes() {
        val passes: (String) -> Boolean = { it in listOf("ac3", "eac3") }
        fun t(codec: String, ch: Int, lang: String = "eng", title: String? = null) = AudioTrack(codec = codec, language = lang, channels = ch, title = title)
        val film = listOf(t("truehd", 8), t("ac3", 6), t("ac3", 2, title = "Commentary"), t("ac3", 2, title = "Commentary"))
        assertEquals(1, OwnSound.passedTwin(film, 0, passes))
        assertNull("a television takes no bitstream", OwnSound.passedTwin(film, 0) { false })
        assertNull("stereo is no twin for surround", OwnSound.passedTwin(listOf(t("truehd", 8), t("ac3", 2)), 0, passes))
        assertNull("another language is another film", OwnSound.passedTwin(listOf(t("truehd", 8), t("ac3", 6, "fra")), 0, passes))
        assertNull("a commentary is never a twin", OwnSound.passedTwin(listOf(t("dts", 8), t("ac3", 6, title = "Commentary by the director")), 0, passes))
        assertEquals("the widest wins", 2, OwnSound.passedTwin(listOf(t("truehd", 8), t("ac3", 6), t("eac3", 8)), 0, passes))
    }

    // Silo compares profile names letter for letter. "main10" matched no file.
    @Test fun the10BitHevcProfileIsNamedAsSiloStoresIt() {
        assertEquals("main 10", DirectPlay.HEVC_MAIN10)
        assertTrue("Main 10".trim().equals(DirectPlay.HEVC_MAIN10, ignoreCase = true))
    }

    @Test fun theFirstRequestsOfAStreamAndTheSlowOnesAreLogged() {
        assertTrue(StallWords.worthALine(1, 40)); assertTrue(StallWords.worthALine(12, 40))
        assertFalse("segment 300 of a stream, answered at once", StallWords.worthALine(300, 40))
        assertTrue(StallWords.worthALine(300, 2_000))
        assertEquals("request 3 at 20480 MB: answered in 5120 ms", StallWords.open(3, 20480L shl 20, 5120))
    }

    // A jump inside a film with DTS sound froze the picture with 9 to 22 seconds of film in hand. Media3 waited ten seconds.
    @Test fun aPlayerWhichStandsStillWithFilmInHandIsStartedAgainInPlace() {
        assertTrue(Jam.due(ready = true, stuckMs = 3_000, aheadMs = 9_187, tries = 0, choosingAPlace = false))
        assertFalse("a short wait after a jump is no jam", Jam.due(true, 2_195, 9_187, 0, false))
        assertFalse("a player waiting for data is a stall, not a jam", Jam.due(false, 7_207, 22_200, 0, false))
        assertFalse("an empty buffer is the stream's doing", Jam.due(true, 7_207, 0, 0, false))
        assertFalse("the viewer is choosing a place", Jam.due(true, 7_207, 22_200, 0, true))
        assertFalse("two tries, then Media3's own time-out", Jam.due(true, 7_207, 22_200, Jam.TRIES, false))
        assertTrue(Jam.fromJump(2_461)); assertFalse(Jam.fromJump(null)); assertFalse(Jam.fromJump(Jam.AFTER_JUMP_MS + 1))
        assertEquals("sound: output opened, decoded sound, 8 ch, 48000 Hz, buffer 96000 bytes", Jam.output(true, 8, 48_000, 96_000))
        assertEquals("sound: output opened, bitstream for the receiver, 6 ch, 48000 Hz, buffer 16384 bytes", Jam.output(false, 6, 48_000, 16_384))
    }

    // Dolby Digital 5.1 came out decoded to two channels on both Cubes, and the log did not say what the set had reported.
    @Test fun theLogSaysWhatTheSetReports() {
        assertEquals(
            "sound: the set (Android 9): HDMI plugged, 2 ch at most, formats pcm ac3 eac3, surround setting off. As a bitstream: Dolby Digital 5.1 no, Dolby Digital+ 5.1 no",
            Jam.set(9, true, 2, listOf("pcm", "ac3", "eac3"), false, ac3 = false, eac3 = false),
        )
        assertEquals(
            "sound: the set (Android 9): no report from the HDMI socket, surround setting on. As a bitstream: Dolby Digital 5.1 yes, Dolby Digital+ 5.1 yes",
            Jam.set(9, null, null, emptyList(), true, ac3 = true, eac3 = true),
        )
        assertTrue(Jam.set(11, false, null, emptyList(), false, false, false).contains("HDMI not plugged"))
        assertTrue(Jam.set(9, true, null, emptyList(), false, false, false).contains("channels not said, formats none named"))
    }

    // A new sound output opened 5 ms before the old one closed, and stayed dead. Closed first, ten jumps of ten ran.
    @Test fun aNewSoundOutputWaitsForTheOldOneToClose() {
        assertTrue("the old output is still closing", Settle.hold(closing = true, sinceFlushMs = 5, sinceClosedMs = null))
        assertTrue("closed a moment ago", Settle.hold(false, 40, 20))
        assertFalse("closed and settled", Settle.hold(false, 160, Settle.SETTLE_MS))
        assertFalse("nothing was open before", Settle.hold(false, 0, null))
        assertFalse("an output which never reports its end is not waited for without end", Settle.hold(true, Settle.CAP_MS, null))
    }
}
