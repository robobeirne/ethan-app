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
    fun avoidDolbyVision(source: SourceDescriptor?, model: String = Build.MODEL): String? {
        val profile = source?.dolbyVisionProfile ?: return null
        return when {
            // No Fire TV lists profile 7; its base layer is plain HEVC HDR10.
            profile == 7 -> "Dolby Vision profile 7 plays as HDR10 on Fire TV"
            source.hdr10Plus && model.uppercase() in HYBRID_DEFECT_MODELS -> "Dolby Vision with HDR10+ plays as HDR10 on this Fire TV"
            else -> null
        }
    }

    /** Hands Dolby Vision streams to the HEVC decoders when [avoidDolbyVision] is set. */
    fun selector(avoidDolbyVision: Boolean): MediaCodecSelector = MediaCodecSelector { mime, secure, tunneling ->
        if (avoidDolbyVision && mime == MimeTypes.VIDEO_DOLBY_VISION) {
            MediaCodecUtil.getDecoderInfos(MimeTypes.VIDEO_H265, secure, tunneling)
        } else {
            MediaCodecUtil.getDecoderInfos(mime, secure, tunneling)
        }
    }

}
