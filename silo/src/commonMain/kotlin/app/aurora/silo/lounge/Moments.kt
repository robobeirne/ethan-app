package app.aurora.silo.lounge

import app.aurora.silo.Item
import app.aurora.silo.SiloJson
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlin.math.abs

/**
 * A place in a film or an episode somebody wanted to find again. [at] is in seconds of the film itself.
 * [series], [season] and [number] are set for an episode, so a series page lists the moments of all its episodes in order.
 */
@Serializable
data class Moment(
    val id: String,
    @SerialName("item") val itemId: String,
    val title: String,
    val episode: String? = null,
    val series: String? = null,
    val season: Int? = null,
    val number: Int? = null,
    val at: Double,
    val name: String,
    val saved: Long,
    val picture: String? = null,
) {
    /** Under the name in a list: which episode, and where in it. */
    val line: String get() = listOfNotNull(episode, Moments.clock(at)).joinToString("  ·  ")
}

/**
 * Saved moments of one profile. They are kept as one string on the device: Silo's settings take only the keys the
 * server knows, so a list of the app's own has no place there.
 */
object Moments {
    /** The most one profile keeps. A new one past that takes the place of the oldest. */
    const val MOST = 200
    /** A moment plays from this long before its place. */
    const val LEAD_S = 5.0
    const val NAME_MOST = 60
    const val SAVE = "Save this moment"
    const val EMPTY = "No moments yet. While a film plays, choose Moments, then Save this moment."

    /** "41:07", and "1:02:10" from an hour on. */
    fun clock(seconds: Double): String {
        val s = seconds.coerceAtLeast(0.0).toLong()
        val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
        fun two(v: Long) = v.toString().padStart(2, '0')
        return if (h > 0) "$h:${two(m)}:${two(sec)}" else "$m:${two(sec)}"
    }

    /** The name the app gives a moment until somebody gives it another. */
    fun propose(at: Double): String = "Moment at ${clock(at)}"

    /** The moment [item] has at [at], as it is saved at [now] milliseconds. */
    fun of(item: Item, at: Double, now: Long): Moment {
        val second = at.coerceAtLeast(0.0).toLong()
        return Moment(
            id = "${item.id}@$second", itemId = item.id,
            title = (if (item.isEpisode) item.seriesTitle else null)?.takeIf { it.isNotBlank() } ?: item.title,
            episode = if (item.isEpisode) listOfNotNull(item.episodeLabel, item.title.takeIf { it.isNotBlank() && item.seriesTitle != null }).joinToString(" · ").ifBlank { null } else null,
            series = item.seriesId.takeIf { item.isEpisode }, season = item.seasonNumber.takeIf { item.isEpisode }, number = item.episodeNumber.takeIf { item.isEpisode },
            at = second.toDouble(), name = propose(second.toDouble()), saved = now,
            picture = item.stillUrl ?: item.backdropUrl ?: item.seriesBackdropUrl,
        )
    }

    /** [all] with [m] in it. The same second of the same title is kept once, under the name it had. Past [most], the oldest goes. */
    fun add(all: List<Moment>, m: Moment, most: Int = MOST): List<Moment> {
        val was = all.firstOrNull { it.id == m.id }
        val next = all.filter { it.id != m.id } + (if (was != null) m.copy(name = was.name) else m)
        return if (next.size <= most) next else next.sortedBy { it.saved }.takeLast(most)
    }

    fun remove(all: List<Moment>, id: String): List<Moment> = all.filter { it.id != id }

    /** An empty name gives the moment its first name back. */
    fun rename(all: List<Moment>, id: String, name: String): List<Moment> = all.map { m ->
        if (m.id != id) m else m.copy(name = name.trim().replace(Regex("\\s+"), " ").take(NAME_MOST).trim().ifEmpty { propose(m.at) })
    }

    /** All of them, the newest first. */
    fun newest(all: List<Moment>): List<Moment> = all.sortedByDescending { it.saved }

    /** The moments of what plays, in the order they come. */
    fun ofItem(all: List<Moment>, itemId: String): List<Moment> = all.filter { it.itemId == itemId }.sortedBy { it.at }

    /** The moments of a film, or of every episode of a series, in the order they come. [id] is the title page's own. */
    fun ofTitle(all: List<Moment>, id: String): List<Moment> = all.filter { it.itemId == id || it.series == id }
        .sortedWith(compareBy<Moment>({ it.season ?: 0 }, { it.number ?: 0 }, { it.at }))

    /** Where OK on a moment starts the film. */
    fun startAt(m: Moment): Double = (m.at - LEAD_S).coerceAtLeast(0.0)

    /** Where the ticks of what plays stand on a time bar, from 0 to 1. None without a length. */
    fun ticks(all: List<Moment>, itemId: String, duration: Double): List<Float> =
        if (duration <= 0) emptyList() else ofItem(all, itemId).map { (it.at / duration).toFloat().coerceIn(0f, 1f) }

    /** What was said after a save. */
    fun saved(m: Moment, replaced: Boolean): String = if (replaced) "This moment is saved already" else "Saved: ${m.name}"

    fun encode(all: List<Moment>): String = SiloJson.encodeToString(LIST, all)

    /** What [text] holds. Anything that does not read, a hand-edited file or one of a later version, is an empty list and never a crash. */
    fun decode(text: String?): List<Moment> = if (text.isNullOrBlank()) emptyList() else runCatching { SiloJson.decodeFromString(LIST, text) }.getOrDefault(emptyList())
        .filter { it.itemId.isNotBlank() && it.at >= 0 }.distinctBy { it.id }

    private val LIST = ListSerializer(Moment.serializer())
}

/**
 * The way back after a jump: a chapter, the time bar, a skipped intro or credits, a moment, a line. A jump of more
 * than [FAR_S] seconds leaves "Back to 41:07" standing for [STAYS_MS]. One press returns.
 */
object JumpUndo {
    const val FAR_S = 30.0
    const val STAYS_MS = 8_000L

    /** Where the way back leads after a jump from [from] to [to]. A row of jumps keeps the first place, [standing]. Null: none is offered. */
    fun home(standing: Double?, from: Double, to: Double): Double? = (standing ?: from).takeIf { abs(to - it) > FAR_S }

    fun label(seconds: Double): String = "Back to ${Moments.clock(seconds)}"
}
