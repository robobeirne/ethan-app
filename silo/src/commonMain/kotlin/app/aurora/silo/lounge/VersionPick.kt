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
        prefer: String = BEST,
        /** What the line brings, in kbps. With it the choice stays among the files the line carries ([carries]). */
        lineKbps: Int? = null,
        plays: (String) -> Boolean = { true },
    ): Version? {
        if (versions.isEmpty()) return null
        val last = versions.firstOrNull { it.fileId == lastFileId }
        if (resuming && last != null && last.part > 1) return last
        val cut = cutOf(versions, lastFileId, lastEdition)
        val ofCut = versions.filter { cutId(it) == cut && it.part <= 1 }.ifEmpty { versions.filter { cutId(it) == cut } }.ifEmpty { versions }
        // The Fire TV's own default narrows the choice of file and never asks the server to convert one.
        val own = if (prefer == HD) 1080 else null
        val cap = listOfNotNull(height(quality), height(deviceMax), own).minOrNull()
        fun lines(v: Version) = height(v.resolution) ?: 0
        val under = if (cap == null) ofCut else ofCut.filter { lines(it) <= cap }
        // Nothing under the limit: the smallest there is. The server makes it fit.
        val allowed = under.ifEmpty { ofCut.minOf(::lines).let { least -> ofCut.filter { lines(it) == least } } }
        if (prefer == SMALLEST) lightest(allowed, plays)?.let { return it }
        fun sharpest(files: List<Version>): Version { val best = files.maxOf(::lines); val same = files.filter { lines(it) == best }; return same.firstOrNull { soundPlays(it, plays) } ?: same.first() }
        val best = sharpest(allowed)
        if (carries(lineKbps, best) != false) return best
        // Files the line carries. None of them: the lightest, where it is a good deal lighter, and the best one where nothing helps.
        allowed.filter { carries(lineKbps, it) == true }.takeIf { it.isNotEmpty() }?.let { return sharpest(it) }
        val light = lightest(allowed, plays) ?: return best
        return if (weight(light)!! <= weight(best)!! * 0.8) light else best
    }

    /**
     * Whether a line of [lineKbps] carries this file: a fifth more than the file's average, for the scenes which need
     * more. Null when either figure is missing, and then nothing is held back.
     */
    fun carries(lineKbps: Int?, v: Version): Boolean? {
        val need = weight(v) ?: return null
        return if (lineKbps == null || lineKbps <= 0) null else need * 1.2 <= lineKbps
    }

    /** What this file needs of the line, in kbps. */
    fun needs(v: Version): Int? = weight(v)?.toInt()

    /** The file with the least data. Files alike within a twentieth count as one size, and the one whose sound plays wins. */
    private fun lightest(files: List<Version>, plays: (String) -> Boolean): Version? {
        val weights = files.map { it to weight(it) }
        // One file without a size or a rate: no fair comparison, so the usual rule decides.
        if (weights.any { it.second == null }) return null
        val least = weights.minOf { it.second!! }
        val light = weights.filter { it.second!! <= least * 1.05 }.map { it.first }
        return light.firstOrNull { soundPlays(it, plays) } ?: light.first()
    }

    /** Kilobits a second, the same scale for every file of a title: from the rate, else from the size and the length. */
    private fun weight(v: Version): Double? =
        v.bitrate?.takeIf { it > 0 }?.let { kbps(it).toDouble() }
            ?: v.fileSize?.takeIf { it > 0 }?.let { b -> v.durationSeconds?.takeIf { it > 0 }?.let { b * 8 / 1000.0 / it } }

    /**
     * Silo gives a file's bitrate in kilobits a second on a title's page and in bits a second on the
     * player's page. No file runs above 200 Mbps and no film below 200 kbps, so the size of the figure
     * tells which one stands here.
     */
    fun kbps(raw: Long): Long = if (raw > 200_000) raw / 1_000 else raw

    /** The answers to "What plays when the line is too slow for the best file", as the setting keeps them. */
    const val ASK = "ask"
    const val LIGHTER = "lighter"
    const val ANYWAY = "best"
    val lines = listOf(ASK to "Ask me once", LIGHTER to "The best file it carries", ANYWAY to "The best file anyway")

    /** The choices of "Default version", as the setting keeps them. */
    const val BEST = "best"
    const val HD = "1080p"
    const val SMALLEST = "smallest"
    val choices = listOf(BEST to "Best this television plays", HD to "1080p at most", SMALLEST to "Smallest file")
    fun label(prefer: String): String = choices.firstOrNull { it.first == prefer }?.second ?: choices.first().second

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
