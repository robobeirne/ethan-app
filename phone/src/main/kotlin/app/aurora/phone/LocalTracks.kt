package app.aurora.phone

import androidx.media3.common.MimeTypes

/** Subtitle files kept beside a downloaded title. */
object LocalTracks {
    /** How the player reads a subtitle file, or null for a kind it does not read on its own. */
    fun mime(format: String): String? = when (format.lowercase()) {
        "srt", "subrip" -> MimeTypes.APPLICATION_SUBRIP
        "vtt", "webvtt" -> MimeTypes.TEXT_VTT
        "ass", "ssa" -> MimeTypes.TEXT_SSA
        "ttml", "dfxp" -> MimeTypes.APPLICATION_TTML
        else -> null
    }
}
