@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package app.aurora.tv

import androidx.test.core.app.ApplicationProvider
import app.aurora.silo.AudioPassthrough
import app.aurora.silo.AudioTrack
import app.aurora.silo.DeviceProfile
import app.aurora.silo.Item
import app.aurora.silo.PlaybackPlan
import app.aurora.silo.SelectedTracks
import app.aurora.silo.StartedPlayback
import app.aurora.silo.Stream
import app.aurora.silo.TrackIdentity
import app.aurora.silo.Version
import app.aurora.silo.lounge.OwnSound
import app.aurora.silo.lounge.SoundPick
import app.aurora.tv.device.DeviceCapabilities
import app.aurora.tv.ui.player.OwnDecoder
import app.aurora.tv.ui.player.soundAtStart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Lossless sound decoded by the app (0.44.0): what the device declares, and which track of a file plays.
 * The decoder itself is native code and runs on a Fire TV only: on a desk it is absent, and nothing is declared.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class LosslessSoundTest {
    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun withNoLibraryNothingIsDeclaredAndNothingBreaks() {
        assertFalse("no native library on a desk", OwnDecoder.loaded)
        assertNull(OwnDecoder.version)
        assertEquals(emptyList<String>(), OwnDecoder.adds(on = true, device = listOf("aac")))
        val on = DeviceCapabilities.measure(context, "0.44.0", ownSound = true)
        val off = DeviceCapabilities.measure(context, "0.44.0", ownSound = false)
        assertTrue(on.ownSound.isEmpty())
        assertEquals("the same device either way", off.capabilities.codecsAudio, on.capabilities.codecsAudio)
        assertEquals(off.context.deliveries, on.context.deliveries)
        assertEquals("no HDMI output on a desk: stereo", 2, on.pcmChannels)
        // The renderers are built with or without it.
        assertTrue(OwnDecoder.renderers(context, own = true).createRenderers(android.os.Handler(android.os.Looper.getMainLooper()), object : androidx.media3.exoplayer.video.VideoRendererEventListener {}, object : androidx.media3.exoplayer.audio.AudioRendererEventListener {}, {}, {}).isNotEmpty())
    }

    @Test fun theSettingIsOnAndTheDeviceIsReadAgainWhenItChanges() {
        val graph = ApplicationProvider.getApplicationContext<AuroraApp>().graph
        assertTrue("on unless switched off", graph.settings.ownSound)
        val a = graph.device
        assertTrue(a === graph.device)
        graph.settings.ownSound = false
        assertFalse("a new reading at once, not after the few seconds a reading is kept", a === graph.device)
        graph.settings.ownSound = true
    }

    // A film as most are: lossless first, Dolby Digital for everything else, and a commentary.
    private val file = Version("72", resolution = "1080p", audioTracks = listOf(
        AudioTrack("truehd", "eng", "TrueHD Atmos 7.1", 8, default = true), AudioTrack("ac3", "eng", "Dolby Digital 5.1", 6), AudioTrack("ac3", "eng", "Commentary", 2),
    ))
    private val film = Item("f1", type = "movie", title = "The Lighthouse Keeper", versions = listOf(file))
    private fun started(sound: Int, delivery: String = SoundPick.ORIGINAL) = StartedPlayback(
        film, file, PlaybackPlan(delivery = delivery, stream = Stream("/s"), selectedTracks = SelectedTracks(audio = TrackIdentity("a", sound)), effectiveFileId = file.fileId),
        "S1", "inst", "http://s/s", 0.0,
    )
    private val own = listOf("truehd", "dts")
    private fun device(passes: List<String> = emptyList(), pcm: Int = 2): DeviceProfile = DeviceCapabilities.measure(context, "0.44.0").let { d ->
        d.copy(
            capabilities = d.capabilities.copy(codecsAudio = OwnSound.decodes(listOf("aac", "ac3", "eac3"), own, null),
                audioPassthrough = AudioPassthrough(passthroughCodecs = passes, spatializerEnabled = false, maxChannels = 6, entries = emptyList())),
            context = d.context.copy(deliveries = d.context.deliveries.mapValues { (name, x) -> x.copy(audioDecodeCodecs = OwnSound.decodes(listOf("aac", "ac3", "eac3"), own, name), audioPassthroughCodecs = passes) }),
            ownSound = own, pcmChannels = pcm,
        )
    }

    /** The server now names the lossless track. On a television the Dolby track beside it plays: nothing changes for such a film. */
    @Test fun aFilmWithADolbyTwinPlaysAsItDidOnATelevision() {
        val st = started(sound = 0)
        assertEquals("with no device given, the plan's track", 0, soundAtStart(st))
        assertEquals("the Dolby Digital track, by the device's own decoder", 1, soundAtStart(st, device()))
        assertEquals("the same through a sound bar, as a bitstream", 1, soundAtStart(st, device(passes = listOf("ac3", "eac3"))))
        assertEquals("a track picked by hand is never replaced", 0, soundAtStart(st, device(), byHand = true))
        assertEquals("a receiver which takes 7.1 PCM hears the lossless track", 0, soundAtStart(st, device(pcm = 8)))
        assertEquals("a receiver which takes TrueHD gets the bitstream", 0, soundAtStart(st, device(passes = listOf("truehd"))))
        assertNull("a stream the server makes has one track", soundAtStart(started(0, "server_remux_progressive"), device()))
    }
}
