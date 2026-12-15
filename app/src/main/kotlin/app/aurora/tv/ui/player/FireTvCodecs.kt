@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package app.aurora.tv.ui.player

import android.os.Build
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import app.aurora.silo.SourceDescriptor

/**
 * Dolby Vision cases Fire TV gets wrong, and the decoder that plays them
 * safely instead: the HEVC base layer, shown as HDR10.
 */
object FireTvCodecs {
    /** MT8695/MT8696 sticks that freeze or turn purple on Dolby Vision 8.1 files that also carry HDR10+ (androidx/media #1895). */
    val HYBRID_DEFECT_MODELS = setOf("AFTKRT", "AFTKA", "AFTKM", "AFTMM", "AFTMA08C15")

    /** Why this file should skip the Dolby Vision decoder, or null to use it. */
    fun avoidDolbyVision(source: SourceDescriptor?, tvShowsDolbyVision: Boolean = true, model: String = Build.MODEL): String? =
        app.aurora.silo.lounge.DirectPlay.baseLayerNote(source?.dolbyVisionProfile, source?.hdr10Plus == true, tvShowsDolbyVision, model.uppercase() in HYBRID_DEFECT_MODELS)

    /** Hands Dolby Vision streams to the HEVC decoders when [avoidDolbyVision] is set. */
    fun selector(avoidDolbyVision: Boolean): MediaCodecSelector = MediaCodecSelector { mime, secure, tunneling ->
        if (avoidDolbyVision && mime == MimeTypes.VIDEO_DOLBY_VISION) {
            MediaCodecUtil.getDecoderInfos(MimeTypes.VIDEO_H265, secure, tunneling)
        } else {
            MediaCodecUtil.getDecoderInfos(mime, secure, tunneling)
        }
    }

}
