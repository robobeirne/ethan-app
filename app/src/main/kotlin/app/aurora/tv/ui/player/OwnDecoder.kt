@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package app.aurora.tv.ui.player

import android.content.Context
import android.os.Handler
import androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer
import androidx.media3.decoder.ffmpeg.FfmpegLibrary
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import app.aurora.silo.lounge.OwnSound

/**
 * The app's own sound decoder: FFmpeg, sound only, for what a Fire TV has no decoder for (Dolby TrueHD, DTS-HD).
 * The rules are in [OwnSound]. This is the part which touches the library.
 */
object OwnDecoder {
    /** True when the library is in this build and loaded on this device. Never true in a test on a desk. */
    val loaded: Boolean by lazy { runCatching { FfmpegLibrary.isAvailable() }.getOrDefault(false) }

    /** Its version, for the diagnostics page. */
    val version: String? by lazy { if (loaded) runCatching { FfmpegLibrary.getVersion() }.getOrNull() else null }

    /** The kinds of sound it adds to [device], the device's own list. */
    fun adds(on: Boolean, device: List<String>): List<String> =
        OwnSound.adds(on, on && loaded, device) { mime -> FfmpegLibrary.supportsFormat(mime) }

    /**
     * The player's renderers, with the app's decoder last among those for sound. The device's own decoder and
     * the receiver's bitstream come first, so Dolby Digital plays as it did. With [own] false this is the plain factory.
     */
    fun renderers(context: Context, own: Boolean): DefaultRenderersFactory = object : DefaultRenderersFactory(context) {
        override fun buildAudioRenderers(
            context: Context, extensionRendererMode: Int, mediaCodecSelector: MediaCodecSelector, enableDecoderFallback: Boolean,
            audioSink: AudioSink, eventHandler: Handler, eventListener: AudioRendererEventListener, out: ArrayList<Renderer>,
        ) {
            super.buildAudioRenderers(context, extensionRendererMode, mediaCodecSelector, enableDecoderFallback, audioSink, eventHandler, eventListener, out)
            if (own && loaded) runCatching { out.add(FfmpegAudioRenderer(eventHandler, eventListener, audioSink)) }
        }
    }
}
