package app.aurora.touch

import app.aurora.silo.AudioTrack
import app.aurora.silo.iso3Languages
import app.aurora.silo.offline.OfflineSubtitle

/** Which sound and subtitles a downloaded title starts with. For a stream Silo chooses; with no server the device does, by the same settings. */
object OfflineTracks {
    class Wanted(val audio: String?, val text: String?)

    private val two by lazy { iso3Languages() }
    /** "eng", "en-GB" and "en" are one language. */
    fun plain(l: String?): String? = l?.lowercase()?.substringBefore('-')?.takeIf { it.isNotBlank() && it != "und" }?.let { two[it] ?: it }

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

    /**
     * Which of the subtitle files beside a title shows for [text], or -1. Full subtitles come before
     * those for the hard of hearing. With no subtitles wanted, the forced ones in the language heard
     * still show: they carry the lines the film itself leaves untranslated.
     */
    fun file(files: List<OfflineSubtitle>, text: String?, heard: String?): Int {
        fun first(of: (OfflineSubtitle) -> Boolean) = files.indexOfFirst(of)
        if (text == null) return if (plain(heard) == null) -1 else first { it.forced && plain(it.language) == plain(heard) }
        val same = { s: OfflineSubtitle -> plain(s.language) == plain(text) }
        return first { same(it) && !it.forced && !it.hearingImpaired }.takeIf { it >= 0 } ?: first { same(it) && !it.forced }.takeIf { it >= 0 } ?: first(same)
    }
}
