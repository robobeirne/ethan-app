@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package app.aurora.phone

import android.content.Context
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ForwardingRenderer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.text.TextOutput

/**
 * The player's renderers. The subtitles inside a film are read [textDelayMs] later than their own
 * times say, so a file whose words come too early or too late is put right while it plays.
 */
class ShiftedText(context: Context) : DefaultRenderersFactory(context) {
    @Volatile var textDelayMs: Int = 0

    override fun buildTextRenderers(context: Context, output: TextOutput, outputLooper: Looper, extensionRendererMode: Int, out: ArrayList<Renderer>) {
        val own = ArrayList<Renderer>()
        super.buildTextRenderers(context, output, outputLooper, extensionRendererMode, own)
        own.mapTo(out) { r ->
            object : ForwardingRenderer(r) {
                private fun at(us: Long) = us - textDelayMs * 1000L
                override fun render(positionUs: Long, elapsedRealtimeUs: Long) = super.render(at(positionUs), elapsedRealtimeUs)
            }
        }
    }
}

/**
 * Louder voices: speech is lifted, deep effects and sudden bangs are held down. Android's own
 * effect does the work on the sound that leaves the app. A phone without it gets no switch.
 */
class Voices {
    private var session = 0
    private var deep: DynamicsProcessing? = null
    private var plain: LoudnessEnhancer? = null
    val on: Boolean get() = deep != null || plain != null

    /** Puts the effect on the sound of [audioSession], or takes it off. False when the phone refuses. */
    fun set(audioSession: Int, wanted: Boolean): Boolean {
        if (wanted && on && session == audioSession) return true
        release()
        if (!wanted || audioSession == 0 || audioSession == C.AUDIO_SESSION_ID_UNSET) return !wanted
        session = audioSession
        if (Build.VERSION.SDK_INT >= 28) deep = runCatching { shape(audioSession) }.getOrNull()
        if (deep == null) plain = runCatching { LoudnessEnhancer(audioSession).apply { setTargetGain(700); enabled = true } }.getOrNull()
        return on
    }

    fun release() {
        runCatching { deep?.release() }; deep = null
        runCatching { plain?.release() }; plain = null
    }

    @androidx.annotation.RequiresApi(28)
    private fun shape(audioSession: Int): DynamicsProcessing {
        val cfg = DynamicsProcessing.Config.Builder(DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2, true, BANDS.size, false, 0, false, 0, true).build()
        return DynamicsProcessing(0, audioSession, cfg).apply {
            BANDS.forEachIndexed { i, (upTo, gain) -> setPreEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, upTo, gain)) }
            // Everything over -20 dB is held to a quarter, then the whole is raised: quiet talk comes up, bangs stay where they were.
            setLimiterAllChannelsTo(DynamicsProcessing.Limiter(true, true, 0, 2f, 80f, 4f, -20f, 7f))
            enabled = true
        }
    }

    companion object {
        /** Up to this pitch in hertz, this many decibels. Speech lives between 300 and 4000. */
        val BANDS = listOf(120f to -5f, 300f to -1f, 1_000f to 2f, 4_000f to 5f, 20_000f to 0f)
    }
}

/** What a sound track's name says about being described, however the file writes it. */
object Described {
    private val WORDS = Regex("(?i)\\baudio[ -]?descri|described video|descriptive|visually impaired|\\bDVS\\b")
    private val SHORT = Regex("\\bAD\\b")

    fun says(f: Format): Boolean = f.roleFlags and C.ROLE_FLAG_DESCRIBES_VIDEO != 0 || says(f.label)
    fun says(label: String?): Boolean = label != null && (WORDS.containsMatchIn(label) || SHORT.containsMatchIn(label))
}
