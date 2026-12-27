package app.aurora.tv.player

import android.app.Application
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.TrackGroup
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.SinglePeriodTimeline
import androidx.media3.exoplayer.source.TrackGroupArray
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.test.core.app.ApplicationProvider
import app.aurora.stream.FirstSound
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 0.54: the wanted sound track is taken the moment the tracks are known, and no other decoder opens first. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class FirstSoundTest {
    private class Plays(private val kind: Int, private vararg val mimes: String) : RendererCapabilities {
        override fun getName() = "r$kind"
        override fun getTrackType() = kind
        override fun supportsMixedMimeTypeAdaptation() = RendererCapabilities.ADAPTIVE_NOT_SUPPORTED
        override fun supportsFormat(f: Format) = RendererCapabilities.create(if (f.sampleMimeType in mimes) C.FORMAT_HANDLED else C.FORMAT_UNSUPPORTED_TYPE)
    }
    private fun group(place: Int, mime: String, lang: String = "en") = TrackGroup("0:$place", Format.Builder().setId("$place").setSampleMimeType(mime).setLanguage(lang).setChannelCount(6).setSampleRate(48_000).build())
    private val item = MediaItem.fromUri("https://films.test/one")
    private val timeline = SinglePeriodTimeline(3_600_000_000L, true, false, false, null, item)

    /** Two sound renderers, as on the Fire TV: the device's own and the app's. */
    private fun chosen(vararg groups: TrackGroup, choose: ((List<Format>) -> Int?)?): String? {
        val s = FirstSound(ApplicationProvider.getApplicationContext()); s.choose = choose
        s.init({ }, DefaultBandwidthMeter.Builder(ApplicationProvider.getApplicationContext()).build())
        val r = s.selectTracks(arrayOf(Plays(C.TRACK_TYPE_VIDEO, "video/avc"), Plays(C.TRACK_TYPE_AUDIO, "audio/ac3", "audio/eac3"), Plays(C.TRACK_TYPE_AUDIO, "audio/true-hd")),
            TrackGroupArray(*groups), MediaSource.MediaPeriodId(timeline.getUidOfPeriod(0)), timeline)
        val sound = r.selections.filterNotNull().filter { it.trackGroup.type == C.TRACK_TYPE_AUDIO }
        assertEquals("one sound track, never two", true, sound.size <= 1)
        return sound.singleOrNull()?.trackGroup?.id
    }
    private val picture = group(0, "video/avc"); private val lossless = group(1, "audio/true-hd"); private val dolby = group(2, "audio/ac3"); private val french = group(3, "audio/eac3", "fr")

    @Test fun theNamedTrackIsTakenAtOnce() {
        assertEquals("0:3", chosen(picture, lossless, dolby, french) { 2 })
        assertEquals("0:2", chosen(picture, lossless, dolby, french) { 1 })
        assertEquals("by the app's own decoder", "0:1", chosen(picture, lossless, dolby, french) { 0 })
    }

    @Test fun theTracksComeInTheFilesOrder() {
        var seen = emptyList<String?>()
        chosen(french, dolby, picture, lossless) { t -> seen = t.map { it.id }; null }
        assertEquals(listOf("1", "2", "3"), seen)
    }

    @Test fun withoutAWishThePlayerChoosesAsBefore() {
        val own = chosen(picture, dolby, french, choose = null)
        assertEquals(own, chosen(picture, dolby, french) { null })
        assertEquals("a place the file does not have", own, chosen(picture, dolby, french) { 7 })
        assertEquals("a track nothing here decodes", own, chosen(picture, group(1, "audio/vnd.dts"), dolby, french) { 0 })
    }
}
