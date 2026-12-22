package app.aurora.phone

import androidx.media3.common.MimeTypes
import app.aurora.silo.AudioTrack
import app.aurora.silo.iso3Languages

/** Which sound and subtitles a downloaded title starts with. For a stream Silo chooses; with no server the phone does, by the same settings. */
object LocalTracks {
    class Wanted(val audio: String?, val text: String?)

    private val two by lazy { iso3Languages() }
    /** "eng", "en-GB" and "en" are one language. */
    private fun plain(l: String?): String? = l?.lowercase()?.substringBefore('-')?.takeIf { it.isNotBlank() && it != "und" }?.let { two[it] ?: it }

    /**
     * [mode] is the profile's "Subtitles" setting. Automatic shows subtitles when the sound is in
     * another language than the one the profile reads.
     */
    fun wanted(tracks: List<AudioTrack>, audio: String?, mode: String, subtitles: String?): Wanted {
        val heard = tracks.firstOrNull { audio != null && plain(it.language) == plain(audio) } ?: tracks.firstOrNull { it.default } ?: tracks.firstOrNull()
        val spoken = plain(heard?.language)
        val text = when (mode) {
            "always" -> subtitles ?: audio ?: spoken
            "off" -> null
            else -> subtitles?.takeIf { spoken != null && plain(it) != spoken }
        }
        return Wanted(audio, text)
    }

    /** How the player reads a subtitle file, or null for a kind it does not read on its own. */
    fun mime(format: String): String? = when (format.lowercase()) {
        "srt", "subrip" -> MimeTypes.APPLICATION_SUBRIP
        "vtt", "webvtt" -> MimeTypes.TEXT_VTT
        "ass", "ssa" -> MimeTypes.TEXT_SSA
        "ttml", "dfxp" -> MimeTypes.APPLICATION_TTML
        else -> null
    }
}
