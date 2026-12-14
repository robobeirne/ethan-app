package app.aurora.silo.lounge

import app.aurora.silo.AudioTrack
import app.aurora.silo.Version

/**
 * Which file of a title plays when the viewer chose none by hand.
 *
 * A server often holds a film several times over: two cuts, and each cut at 4K and at 1080p, with different sound.
 * Silo's own apps take the cut last watched, else the standard one, and of this cut the best picture under the
 * viewer's quality limit: higher resolution, then HDR, then size. This does the same and adds one step, because
 * the best picture is sometimes a file a television cannot play as it is: among files of the same resolution
 * it takes the first whose main sound this device plays. A file with lossless sound only is remade by the server
 * on every start and every jump. The file beside it with Dolby sound plays untouched.
 *
 * Before, the app played the file last watched, else the first of the whole list. One evening on the smaller
 * file kept a film on the smaller file for good.
 */
object VersionPick {
    /**
     * [quality] is the viewer's limit ("1080p", or auto for none), [deviceMax] the most this device shows.
     * [resuming] with a last file in a later part of a film in several files goes on in this part.
     */
    fun auto(
        versions: List<Version>,
        lastFileId: String? = null,
        lastEdition: String? = null,
        quality: String? = null,
        deviceMax: String? = null,
        resuming: Boolean = false,
        plays: (String) -> Boolean = { true },
    ): Version? {
        if (versions.isEmpty()) return null
        val last = versions.firstOrNull { it.fileId == lastFileId }
        if (resuming && last != null && last.part > 1) return last
        val cut = cutOf(versions, lastFileId, lastEdition)
        val ofCut = versions.filter { cutId(it) == cut && it.part <= 1 }.ifEmpty { versions.filter { cutId(it) == cut } }.ifEmpty { versions }
        val cap = listOfNotNull(height(quality), height(deviceMax)).minOrNull()
        fun lines(v: Version) = height(v.resolution) ?: 0
        val under = if (cap == null) ofCut else ofCut.filter { lines(it) <= cap }
        // Nothing under the limit: the smallest there is. The server makes it fit.
        val allowed = under.ifEmpty { ofCut.minOf(::lines).let { least -> ofCut.filter { lines(it) == least } } }
        val best = allowed.maxOf(::lines)
        val same = allowed.filter { lines(it) == best }
        return same.firstOrNull { soundPlays(it, plays) } ?: same.first()
    }

    /** The cut to play: the one last watched, else the standard one, else the theatrical one, else the first listed. */
    fun cutOf(versions: List<Version>, lastFileId: String? = null, lastEdition: String? = null): String {
        val cuts = versions.map(::cutId).distinct()
        if (lastEdition != null) versions.firstOrNull { it.editionKey.orEmpty().trim().lowercase() == lastEdition.trim().lowercase() }?.let { return cutId(it) }
        versions.firstOrNull { it.fileId == lastFileId }?.let { return cutId(it) }
        val rank = versions.associate { cutId(it) to rank(it) }
        return cuts.minBy { rank.getValue(it) }
    }

    /** One name per cut, as the server groups files: the edition, and the set of files a film in parts belongs to. */
    fun cutId(v: Version): String =
        listOf(v.editionKey, v.presentationKind, v.presentationGroup).joinToString("|") { it.orEmpty().trim().lowercase() }

    private fun rank(v: Version): Int {
        val names = listOfNotNull(v.editionKey, v.editionRaw).map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        return when {
            names.isEmpty() -> 0
            names.any { it == "standard" || it == "default" || it.startsWith("standard ") || it.endsWith(" standard") } -> 0
            names.any { "theatrical" in it } -> 1
            else -> 2
        }
    }

    /** Lines of picture: "2160p", "4K", "1080p", "720", "SD". Null when it names no size. */
    fun height(resolution: String?): Int? {
        val r = resolution?.trim()?.lowercase().orEmpty()
        return when {
            r.isEmpty() || r == "auto" || r == "original" || r == "source" || r == "max" -> null
            "8k" in r -> 4320
            "4k" in r || "uhd" in r -> 2160
            r == "sd" -> 480
            else -> Regex("(\\d{3,4})").find(r)?.groupValues?.get(1)?.toIntOrNull()
        }
    }

    /** True when the file has a main sound track this device plays. A file which lists no sound is not held back. */
    fun soundPlays(v: Version, plays: (String) -> Boolean): Boolean {
        val main = v.audioTracks.filterNot(::aside)
        if (main.isEmpty()) return v.codecAudio?.let { plays(codec(it)) } ?: true
        return main.any { t -> t.codec?.let { plays(codec(it)) } ?: true }
    }

    /** A commentary or a description for the blind: sound beside the film, not the film's sound. */
    fun aside(t: AudioTrack): Boolean = t.title.orEmpty().lowercase().let { "commentary" in it || "description" in it || "descriptive" in it }

    /** One name per kind of sound, as the device lists what it plays. */
    fun codec(raw: String): String = raw.trim().lowercase().let {
        when {
            it.startsWith("truehd") || it.startsWith("mlp") -> "truehd"
            it.startsWith("dts") || it == "dca" -> "dts"
            it == "e-ac-3" || it == "ec-3" || it.startsWith("eac3") -> "eac3"
            it == "ac-3" || it.startsWith("ac3") -> "ac3"
            it.startsWith("aac") -> "aac"
            it.startsWith("pcm") -> "pcm"
            else -> it
        }
    }
}
