package app.aurora.touch

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import app.aurora.silo.AudioTrack
import app.aurora.silo.DeviceProfile
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.silo.StartedPlayback
import app.aurora.silo.Version
import app.aurora.silo.versionToPlay
import app.aurora.touch.design.Icons
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * What both hand-held players go by, Android's and Apple's: the sound a viewer picked, the quality
 * in words, what the end of an episode does, and the touches the picture answers.
 */

/** What a series is to its episodes: a choice made in one holds in all. A film is alone. */
fun Item.belongs(): String = seriesId ?: id

/** The sound picked by hand in one title. It holds for every episode of the series, and through a fresh stream. */
data class SoundWish(val of: String, val language: String?, val label: String?, val described: Boolean = false, val channels: Int? = null) {
    /** One sound track, as a file or a stream lists it. */
    data class Track(val language: String?, val label: String?, val described: Boolean = false, val channels: Int? = null)

    fun holds(i: Item?): Boolean = i != null && i.belongs() == of

    /**
     * The track that is the one picked, or the nearest to it in the same language. Null when the
     * language is not there: the profile's own choice then stands.
     */
    fun match(tracks: List<Track>): Int? {
        val want = OfflineTracks.plain(language)
        val same = tracks.indices.filter { i -> if (want != null) OfflineTracks.plain(tracks[i].language) == want else label != null && tracks[i].label == label }
        // A track that tells the picture is a thing of its own: never swapped for a plain one, nor the other way, while there is a choice.
        val kind = same.filter { tracks[it].described == described }.ifEmpty { same }
        return kind.firstOrNull { tracks[it].label == label && tracks[it].channels == channels }
            ?: kind.firstOrNull { label != null && tracks[it].label == label }
            ?: kind.firstOrNull { channels != null && tracks[it].channels == channels }
            ?: kind.firstOrNull()
    }

    /**
     * [req] with this sound, when it is in the file which will play: a stream the server makes itself
     * holds one track only, so the right one has to be asked for.
     */
    fun ask(req: PlayRequest, i: Item, device: DeviceProfile, quality: String?): PlayRequest {
        if (req.audioTrackIndex != null || !holds(i)) return req
        val file = i.versionToPlay(req.fileId, device, quality) ?: return req
        return match(of(file.audioTracks))?.let { req.copy(audioTrackIndex = it) } ?: req
    }

    companion object {
        private val WORDS = Regex("(?i)\\baudio[ -]?descri|described video|descriptive|visually impaired|\\bDVS\\b")
        private val SHORT = Regex("\\bAD\\b")
        /** True for the name of a track that also says what happens on screen. */
        fun describes(label: String?): Boolean = label != null && (WORDS.containsMatchIn(label) || SHORT.containsMatchIn(label))

        /** The server's own list of a file's sound, for asking for the right one before the stream starts. */
        fun of(tracks: List<AudioTrack>): List<Track> = tracks.map { Track(it.language, it.title, describes(it.title), it.channels) }
    }
}

/** The sound picked for each series, kept on this device for each profile: next week's episode still speaks French. */
class SoundMemory(private val keep: Keep, private val profile: String?) {
    private val key get() = "player.sound." + (profile ?: "")
    private fun all(): List<List<String>> = keep[key]?.split(LINE)?.map { it.split(PART) }?.filter { it.size == 5 }.orEmpty()

    fun of(i: Item): SoundWish? = all().firstOrNull { it[0] == i.belongs() }?.let { (of, language, label, described, channels) ->
        SoundWish(of, language.ifEmpty { null }, label.ifEmpty { null }, described == "1", channels.toIntOrNull())
    }

    fun put(w: SoundWish) {
        fun plain(s: String?) = s.orEmpty().replace(LINE, " ").replace(PART, " ")
        val mine = listOf(plain(w.of), plain(w.language), plain(w.label), if (w.described) "1" else "", w.channels?.toString().orEmpty())
        keep[key] = (listOf(mine) + all().filter { it[0] != mine[0] }).take(MOST).joinToString(LINE) { it.joinToString(PART) }
    }

    private companion object { const val LINE = "\n"; const val PART = "\t"; const val MOST = 80 }
}

/** The subtitles picked by hand: none, or a language and the name of its file or track. */
data class TextPick(val off: Boolean, val language: String?, val label: String?)

/** Lines of words kept on this device, the newest first, each known by its first word. */
private class Rows(private val keep: Keep, private val key: String, private val wide: Int, private val most: Int) {
    private fun all(): List<List<String>> = keep[key]?.split("\n")?.map { it.split("\t") }?.filter { it.size == wide }.orEmpty()
    private fun plain(s: String?) = s.orEmpty().replace("\n", " ").replace("\t", " ")
    fun of(id: String): List<String>? = all().firstOrNull { it[0] == plain(id) }
    fun put(id: String, vararg words: String?) { val mine = listOf(plain(id)) + words.map(::plain); keep[key] = (listOf(mine) + all().filter { it[0] != mine[0] }).take(most).joinToString("\n") { it.joinToString("\t") } }
    fun drop(id: String) { keep[key] = all().filter { it[0] != plain(id) }.joinToString("\n") { it.joinToString("\t") }.ifEmpty { null } }
}

/**
 * The subtitles picked for each series, Off among them, and the timing set for one file, kept on this
 * device for each profile. Tomorrow's episode starts as this one was left.
 */
class TextMemory(private val keep: Keep, profile: String?) {
    private val picks = Rows(keep, "player.text." + (profile ?: ""), 4, 80)
    private val times = Rows(keep, "player.text.times." + (profile ?: ""), 2, 80)
    private val told = "player.text.told"

    fun of(i: Item): TextPick? = picks.of(i.belongs())?.let { (_, off, language, label) -> TextPick(off == "1", language.ifEmpty { null }, label.ifEmpty { null }) }
    fun put(i: Item, p: TextPick) = picks.put(i.belongs(), if (p.off) "1" else "", p.language, p.label)

    /** [file] is a title and one file of it: another copy of the film has its own timing. */
    fun time(file: String): Int? = times.of(file)?.get(1)?.toIntOrNull()
    fun time(file: String, ms: Int) = if (ms == 0) times.drop(file) else times.put(file, ms.toString())

    /** True the first time a pick is kept for a series: it is said once, and then only done. */
    fun says(i: Item): Boolean = i.isEpisode && keep[told] == null && true.also { keep[told] = "yes" }
}

/** The picture size picked for a film or a series, kept on this device for each profile. */
class SizeMemory(keep: Keep, profile: String?) {
    private val sizes = Rows(keep, "player.size." + (profile ?: ""), 2, 80)
    fun of(i: Item): String? = sizes.of(i.belongs())?.get(1)?.ifEmpty { null }
    /** Null forgets it. */
    fun put(i: Item, label: String?) = if (label == null) sizes.drop(i.belongs()) else sizes.put(i.belongs(), label)
}

/** The version picked for a title, by its file, kept on this device for each profile. */
class VersionMemory(keep: Keep, profile: String?) {
    private val files = Rows(keep, "player.version." + (profile ?: ""), 2, 80)
    /** Null where none was picked, or the one that was is no longer on the server. */
    fun of(i: Item): String? = files.of(i.id)?.get(1)?.takeIf { f -> i.versions.any { it.fileId == f } }
    /** Null forgets it. */
    fun put(i: Item, file: String?) = if (file == null) files.drop(i.id) else files.put(i.id, file)
}

/** The film a box set goes on with after [id], by the day each came out. Null at its end, or when it is not in it. */
fun app.aurora.silo.BoxSet.after(id: String): Item? {
    val order = items.sortedBy { it.releaseDate ?: it.year?.toString() ?: "9999" }
    val at = order.indexOfFirst { it.id == id }
    return if (at < 0) null else order.getOrNull(at + 1)
}

/** The picture's quality in words, with what it costs beside it. */
object PictureQuality {
    class Choice(val label: String, val name: String, val under: String?, val chosen: Boolean)

    fun rate(kbps: Int): String = when {
        kbps < 1000 -> "$kbps kbps"
        kbps < 9950 -> "${tenth(kbps / 1000.0)} Mbps"
        else -> "${(kbps / 1000.0).roundToInt()} Mbps"
    }

    /** What an hour of it takes from a data plan. */
    fun hour(kbps: Int): String = (kbps * 0.00045).let { gb -> if (gb < 0.95) "${(gb * 100).roundToInt() * 10} MB an hour" else "${tenth(gb)} GB an hour" }

    private fun tenth(v: Double): String { val t = (v * 10).roundToInt(); return if (t % 10 == 0) "${t / 10}" else "${t / 10}.${t % 10}" }

    fun height(h: Int): String = when { h >= 1600 -> "4K"; h >= 1000 -> "1080p"; h >= 700 -> "720p"; else -> "${h}p" }

    private fun height(v: Version): String? = v.resolution?.let { r -> if (r.contains("4k", true)) "4K" else r.filter(Char::isDigit).toIntOrNull()?.let(::height) ?: r }

    /** "1080p": how big the picture is that arrives now. */
    fun now(st: StartedPlayback): String? = st.plan.effectiveRecipe?.height?.let(::height) ?: height(st.playing)

    /** "8 Mbps, 3.6 GB an hour", or nothing when the server does not say. */
    fun cost(kbps: Int?): String? = kbps?.takeIf { it > 0 }?.let { "${rate(it)}, ${hour(it)}" }

    /** Auto first, then each size the server offers for this title. Empty when it offers none. */
    fun choices(st: StartedPlayback, quality: String, lowered: Boolean): List<Choice> {
        val rungs = st.plan.qualities.filter { it.label.isNotBlank() && it.label != "auto" }
        if (rungs.isEmpty()) return emptyList()
        val auto = Choice("auto", "Auto", if (lowered) "Lowered to keep playing. Tap to restore." else "The best your connection carries", quality == "auto")
        return listOf(auto) + rungs.map { q -> Choice(q.label, if (q.preservesSource) "Original" else q.name, cost(q.bitrateKbps) ?: "The file as it is".takeIf { q.preservesSource }, q.label == quality) }
    }
}

/** What the end of an episode does. */
object EpisodeEnd {
    /** On the card that offers the next episode while the credits run. The card comes back at the end and waits. */
    const val CREDITS = "Watch the credits"

    /** True when the next episode starts by itself. Someone who asked for the credits is asked again, not carried off. */
    fun playsOn(askedForCredits: Boolean, countdown: Int?): Boolean = countdown != null && !askedForCredits
}

/** The way back after a jump along the time bar. */
object WayBack {
    const val SECONDS = 6
    /** A jump this short needs none. */
    private const val LEAST_MS = 8_000L

    /** Where "Back to" leads after a jump from [from] to [to]: the first place left, while an offer still stands. */
    fun after(standing: Long?, from: Long, to: Long): Long? = (standing ?: from).takeIf { abs(to - it) >= LEAST_MS }
}

/** Where the next episode begins, and the way back to the one it was left for. */
object NextEpisode {
    /** A pill leads back this long after Next. */
    const val SECONDS = 5
    /** Back after the last picture leads this far before the end, or it would end again at once. */
    const val BEFORE_END_MS = 30_000L
    /** Closer than this to its start or its end, an episode was not left half seen. */
    private const val EDGE = 0.95

    /** The second to begin [n] at: where it was left when half seen, else its start. */
    fun start(n: Item): Double = n.resumeSeconds.takeIf { it > 0 && (n.totalSeconds <= 0 || it / n.totalSeconds < EDGE) } ?: 0.0

    /** "Back to S1:E1, 20:34". */
    fun back(from: Item?, clock: String): String = "Back to " + listOf(from?.episodeLabel ?: from?.title?.takeIf { it.length in 1..28 } ?: "the last one", clock).joinToString(", ")
}

/** Coming back to a film the app was left in. A look at a message stops nothing; after a longer absence the film waits. */
object ComingBack {
    const val AWAY_MS = 60_000L
    fun playsOn(played: Boolean, awayMs: Long): Boolean = played && awayMs in 0 until AWAY_MS
}

/** The touches the film's picture answers. A film shows one of them at its first tap, until all were seen; Settings lists them for good. */
object PictureTouches {
    class Touch(val icon: ImageVector, val how: String, val does: String)

    val all: List<Touch> get() = listOf(
        Touch(Icons.forward, "Tap twice at a side", "Jumps back or on. Keep tapping to go further."),
        Touch(Icons.speed, "Hold a finger down", "Plays at twice the speed until you let go."),
        Touch(Icons.sun, "Slide up or down at the left", "Makes the picture lighter or darker."),
        Touch(Icons.sound, "Slide up or down at the right", "Makes the sound louder or softer."),
        Touch(Icons.grow, "Pull two fingers apart", "Fills the screen. Pinch to see the whole picture."),
    )

    private const val SEEN = "player.touches.seen"
    /** The next one to show, or null once each was shown. "yes" stands from the days when all came at once. */
    fun hint(keep: Keep): Touch? {
        val at = keep[SEEN]?.let { it.toIntOrNull() ?: return null } ?: 0
        return all.getOrNull(at)?.also { keep[SEEN] = "${at + 1}" }
    }
}

/**
 * Where a film's picture stands on the page now, so the player can grow out of it and shrink back
 * into it. A page puts [filmPicture] on its big picture; cards need nothing, they are known by the
 * finger ([app.aurora.touch.design.Lift]).
 */
object FilmPicture {
    class Place(val at: Rect, val url: String?, val faded: Boolean)
    internal class Spot(val id: String, val url: String?, val faded: Boolean) { var at: LayoutCoordinates? = null }

    private val spots = ArrayList<Spot>()
    internal fun put(s: Spot) { spots += s }
    internal fun drop(s: Spot) { spots -= s }

    /** The picture of [item] on the open page, or null when none is in sight. */
    fun of(item: Item): Place? = spots.lastOrNull { it.id == item.id || it.id == item.detailTarget }?.let { s ->
        s.at?.takeIf { it.isAttached }?.boundsInRoot()?.takeIf { it.width > 1f && it.height > 1f }?.let { Place(it, s.url, s.faded) }
    }
}

/** Marks the big picture of the title [id]. [faded]: its foot melts into the page. */
fun Modifier.filmPicture(id: String, url: String?, faded: Boolean = true): Modifier = composed {
    val s = remember(id, url) { FilmPicture.Spot(id, url, faded) }
    DisposableEffect(s) { FilmPicture.put(s); onDispose { FilmPicture.drop(s) } }
    onGloballyPositioned { s.at = it }
}
