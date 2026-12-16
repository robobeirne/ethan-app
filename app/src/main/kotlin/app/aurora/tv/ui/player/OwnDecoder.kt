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
     * What this Fire TV reports of the set, as the player reads it, for the log. See [app.aurora.silo.lounge.Jam.set].
     * The same sources Media3 asks: the HDMI socket's standing notice, the surround setting, and its own verdict.
     */
    fun setReport(context: Context, attributes: androidx.media3.common.AudioAttributes): String {
        val notice = context.registerReceiver(null, android.content.IntentFilter(android.media.AudioManager.ACTION_HDMI_AUDIO_PLUG))
        val plugged = notice?.let { it.getIntExtra(android.media.AudioManager.EXTRA_AUDIO_PLUG_STATE, 0) == 1 }
        val most = notice?.getIntExtra(android.media.AudioManager.EXTRA_MAX_CHANNEL_COUNT, -1)?.takeIf { it > 0 }
        val formats = (notice?.getIntArrayExtra(android.media.AudioManager.EXTRA_ENCODINGS) ?: IntArray(0)).map { e ->
            when (e) {
                android.media.AudioFormat.ENCODING_PCM_16BIT -> "pcm"
                android.media.AudioFormat.ENCODING_AC3 -> "ac3"
                android.media.AudioFormat.ENCODING_E_AC3 -> "eac3"
                android.media.AudioFormat.ENCODING_E_AC3_JOC -> "eac3-joc"
                android.media.AudioFormat.ENCODING_DTS -> "dts"
                android.media.AudioFormat.ENCODING_DTS_HD -> "dts-hd"
                android.media.AudioFormat.ENCODING_DOLBY_TRUEHD -> "truehd"
                else -> "#$e"
            }
        }
        val setting = runCatching { android.provider.Settings.Global.getInt(context.contentResolver, "external_surround_sound_enabled", 0) == 1 }.getOrDefault(false)
        val caps = androidx.media3.exoplayer.audio.AudioCapabilities.getCapabilities(context, attributes, null)
        fun takes(mime: String) = caps.isPassthroughPlaybackSupported(
            androidx.media3.common.Format.Builder().setSampleMimeType(mime).setChannelCount(6).setSampleRate(48_000).build(), attributes,
        )
        return app.aurora.silo.lounge.Jam.set(
            android.os.Build.VERSION.RELEASE.substringBefore('.').toIntOrNull() ?: android.os.Build.VERSION.SDK_INT,
            plugged, most, formats, setting, takes(androidx.media3.common.MimeTypes.AUDIO_AC3), takes(androidx.media3.common.MimeTypes.AUDIO_E_AC3),
        )
    }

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
        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink? =
            super.buildAudioSink(context, enableFloatOutput, enableAudioTrackPlaybackParams)?.let { SettledSink(it) }
    }
}

/**
 * Hands every call of a sink's listener on to [inner], and tells [opened] and [closed] of an output's life.
 *
 * Written out call by call. Kotlin's `by` hands on only the calls an interface leaves open, and most of this
 * one's have a body of their own. 0.45.2 used `by`: the player never learned that the set takes Dolby as a
 * bitstream, and decoded Dolby Digital 5.1 to two channels.
 */
internal fun relayingListener(inner: AudioSink.Listener, opened: () -> Unit, closed: () -> Unit): AudioSink.Listener = object : AudioSink.Listener {
    override fun onPositionDiscontinuity() = inner.onPositionDiscontinuity()
    override fun onPositionAdvancing(playoutStartSystemTimeMs: Long) = inner.onPositionAdvancing(playoutStartSystemTimeMs)
    override fun onUnderrun(bufferSize: Int, bufferSizeMs: Long, elapsedSinceLastFeedMs: Long) = inner.onUnderrun(bufferSize, bufferSizeMs, elapsedSinceLastFeedMs)
    override fun onSkipSilenceEnabledChanged(skipSilenceEnabled: Boolean) = inner.onSkipSilenceEnabledChanged(skipSilenceEnabled)
    override fun onOffloadBufferEmptying() = inner.onOffloadBufferEmptying()
    override fun onOffloadBufferFull() = inner.onOffloadBufferFull()
    override fun onAudioSinkError(audioSinkError: Exception) = inner.onAudioSinkError(audioSinkError)
    override fun onAudioCapabilitiesChanged() = inner.onAudioCapabilitiesChanged()
    override fun onAudioTrackInitialized(audioTrackConfig: AudioSink.AudioTrackConfig) { opened(); inner.onAudioTrackInitialized(audioTrackConfig) }
    override fun onAudioTrackReleased(audioTrackConfig: AudioSink.AudioTrackConfig) { closed(); inner.onAudioTrackReleased(audioTrackConfig) }
    override fun onSilenceSkipped() = inner.onSilenceSkipped()
    override fun onAudioSessionIdChanged(audioSessionId: Int) = inner.onAudioSessionIdChanged(audioSessionId)
}

/**
 * Keeps sound from a new output until the old one has closed. See [app.aurora.silo.lounge.Settle].
 * All of it runs on the player's own thread, which is where Media3 calls a sink and its listener.
 */
private class SettledSink(sink: AudioSink) : androidx.media3.exoplayer.audio.ForwardingAudioSink(sink) {
    private var open = 0
    private var closing = false
    private var flushedAt = 0L
    private var closedAt: Long? = null
    private var said = true
    private fun now() = android.os.SystemClock.elapsedRealtime()

    override fun setListener(listener: AudioSink.Listener) = super.setListener(relayingListener(
        listener,
        opened = { open++ },
        closed = { if (open > 0) open--; if (closing && open == 0) { closing = false; closedAt = now() } },
    ))
    private fun closed() { if (open > 0) { closing = true; closedAt = null; flushedAt = now(); said = false } }
    override fun flush() { closed(); super.flush() }
    override fun reset() { closed(); super.reset() }
    override fun handleBuffer(buffer: java.nio.ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        val t = now()
        val shut = closedAt
        if (app.aurora.silo.lounge.Settle.hold(closing, t - flushedAt, shut?.let { t - it })) return false
        // The gap between the two outputs. A jump which fetches data first makes it long by itself.
        if (!said) { said = true; Trace.say(if (shut != null) "sound: the old output closed ${t - shut} ms before the new one opens" else "sound: the old output has not reported its end after ${t - flushedAt} ms, the new one opens") }
        // An old output which never reported its end is counted out, so the next jump waits for the right one.
        if (closing) { closing = false; open = 0 }
        return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    }
}
