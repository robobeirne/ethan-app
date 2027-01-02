package app.aurora.silo.lounge

import app.aurora.silo.Item
import app.aurora.silo.discover.SeriesEpisodes
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlin.math.ceil
import kotlin.math.floor

/** What is left of a series for this profile. [seconds] is null where Silo knows no runtime for any episode. */
data class SeriesLeft(val seasons: Int, val episodes: Int, val seconds: Double?, /** False for a series with one season: its count is then not said. */ val manySeasons: Boolean)

/**
 * "3 seasons, 24 episodes, 17 hours left. At your pace, done by 14 February." Counted from the episodes of the
 * numbered seasons which the profile has not watched. Specials stand outside it.
 */
object TimeLeft {
    private val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    /** A date further off than this is not a promise anyone can use. */
    private const val FURTHEST_DAYS = 365

    /** Null when nothing is left, or nothing was read. An episode in progress counts for what remains of it. */
    fun of(series: SeriesEpisodes): SeriesLeft? {
        val all = series.numbered
        val open = all.filter { !it.played }
        if (open.isEmpty()) return null
        val known = all.map { it.totalSeconds }.filter { it > 0 }
        val usual = if (known.isEmpty()) null else known.sum() / known.size
        val seconds = usual?.let { u -> open.sumOf { e -> val t = e.totalSeconds.takeIf { it > 0 } ?: u; (t - e.resumeSeconds.coerceIn(0.0, t)).coerceAtLeast(0.0) } }
        val seasons = series.seasons.count { (s, l) -> !s.isSpecials && s.number > 0 && l.isNotEmpty() }
        return SeriesLeft(open.mapNotNull { it.seasonNumber }.distinct().size, open.size, seconds, seasons > 1)
    }

    /** "17 hours", "1 hour", "40 minutes". Hours are rounded to the nearest one. */
    fun span(seconds: Double): String {
        val m = floor(seconds / 60 + 0.5).toInt().coerceAtLeast(1)
        if (m < 60) return if (m == 1) "1 minute" else "$m minutes"
        val h = floor(m / 60.0 + 0.5).toInt()
        return if (h == 1) "1 hour" else "$h hours"
    }

    /** "3 seasons, 24 episodes, 17 hours left." */
    fun words(left: SeriesLeft): String = listOfNotNull(
        (if (left.seasons == 1) "1 season" else "${left.seasons} seasons").takeIf { left.manySeasons && left.seasons > 0 },
        if (left.episodes == 1) "1 episode" else "${left.episodes} episodes",
        left.seconds?.takeIf { it >= 30 }?.let(::span),
    ).joinToString(", ") + " left."

    /** The day the last episode is watched at [perWeek] episodes a week. Null without a pace, and for a day over a year off. */
    fun doneBy(episodes: Int, perWeek: Double?, today: LocalDate): LocalDate? {
        if (perWeek == null || perWeek <= 0 || episodes <= 0) return null
        val days = ceil(episodes * 7 / perWeek).toInt().coerceAtLeast(1)
        return if (days > FURTHEST_DAYS) null else today.plus(days, DateTimeUnit.DAY)
    }

    /** "At your pace, done by 14 February." */
    fun paceWords(day: LocalDate): String = "At your pace, done by ${day.day} ${MONTHS[day.month.ordinal]}."

    /** Both sentences, the second only with a pace that gives a day within the year. */
    fun line(left: SeriesLeft, perWeek: Double?, today: LocalDate): String =
        words(left) + (doneBy(left.episodes, perWeek, today)?.let { " " + paceWords(it) } ?: "")
}

/**
 * How many episodes a week this profile watches, of any series, over the last four weeks.
 *
 * Silo's history holds one card a series, with its latest watch alone, so it cannot say how many episodes were
 * watched in a month. The device keeps a small book instead: each time a series page opens it notes how many episodes
 * of that series are watched, and when the count has grown, how many were new and on which day. A series whose
 * page was never opened counts one episode, for the card history holds of it. The pace is known once the book is a
 * week old; before that nothing is said of it.
 *
 * Saved as "since|series=count@day,...|series@day=new,...", days counted from 1970.
 */
class PaceBook(val since: Long?, private val seen: Map<String, Pair<Int, Long>>, private val events: List<Triple<String, Long, Int>>) {

    /**
     * The book after a look at [seriesId] on [today], with [played] of its episodes watched. [lastWatch] is the day history
     * names for the series, when it names one: new episodes are put down on that day, else on the day of the look.
     */
    fun look(seriesId: String, played: Int, lastWatch: Long?, today: Long): PaceBook {
        if (!usable(seriesId)) return this
        val was = seen[seriesId]
        val grew = if (was != null && played > was.first) played - was.first else 0
        val day = (lastWatch ?: today).coerceIn(was?.second ?: today, today)
        val now = events.filter { today - it.second <= KEPT_DAYS } + if (grew > 0) listOf(Triple(seriesId, day, grew)) else emptyList()
        val looks = (seen - seriesId).entries.sortedBy { it.value.second }.takeLast(MOST - 1).associate { it.key to it.value } + (seriesId to (played to today))
        return PaceBook(since ?: today, looks, now.takeLast(MOST_EVENTS))
    }

    /**
     * Episodes a week on [today]. [history]: the day each series was last watched, as Silo's history gives it, counted from 1970.
     * Null while the book is under a week old, and when nothing was watched in the weeks counted.
     */
    fun perWeek(history: Map<String, Long>, today: Long): Double? {
        val start = maxOf(today - WINDOW_DAYS, since ?: return null)
        val days = today - start
        if (days < FIRST_DAYS) return null
        val noted = events.filter { it.second in start..today }.groupBy({ it.first }, { it.third }).mapValues { it.value.sum() }
        val carded = history.filter { it.value in start..today }.keys
        val total = (noted.keys + carded).sumOf { s -> maxOf(noted[s] ?: 0, if (s in carded) 1 else 0) }
        return if (total <= 0) null else total * 7.0 / days
    }

    fun save(): String = listOf(since?.toString().orEmpty(), seen.entries.joinToString(",") { "${it.key}=${it.value.first}@${it.value.second}" }, events.joinToString(",") { "${it.first}@${it.second}=${it.third}" }).joinToString("|")

    companion object {
        const val WINDOW_DAYS = 28L
        /** The book says nothing of a pace before it has watched for this long. */
        const val FIRST_DAYS = 7L
        private const val KEPT_DAYS = 35L
        private const val MOST = 60
        private const val MOST_EVENTS = 240
        private fun usable(id: String) = id.isNotEmpty() && id.none { it == '|' || it == ',' }

        fun parse(saved: String?): PaceBook {
            val parts = saved.orEmpty().split('|')
            val seen = parts.getOrNull(1).orEmpty().split(',').mapNotNull { e ->
                val id = e.substringBeforeLast('=', "").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                val count = e.substringAfterLast('=').substringBefore('@').toIntOrNull() ?: return@mapNotNull null
                val day = e.substringAfterLast('@').toLongOrNull() ?: return@mapNotNull null
                id to (count to day)
            }.toMap()
            val events = parts.getOrNull(2).orEmpty().split(',').mapNotNull { e ->
                val n = e.substringAfterLast('=', "").toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
                val head = e.substringBeforeLast('=')
                val day = head.substringAfterLast('@', "").toLongOrNull() ?: return@mapNotNull null
                Triple(head.substringBeforeLast('@').takeIf { it.isNotEmpty() } ?: return@mapNotNull null, day, n)
            }
            return PaceBook(parts.getOrNull(0)?.toLongOrNull(), seen, events)
        }

        /** The day each series in [history] was last watched, in [zone]. A card whose time can't be read is left out. */
        fun lastWatched(history: List<Item>, zone: TimeZone): Map<String, LocalDate> = plays(history, zone).mapNotNull { p ->
            val series = if (p.item.isSeries) p.item.id else p.item.seriesId?.takeIf { p.item.isEpisode } ?: return@mapNotNull null
            series to p.date
        }.groupBy({ it.first }, { it.second }).mapValues { it.value.max() }

        /** A book for the demo library: four weeks old, with ten episodes of one series in it. */
        fun demo(seriesId: String, today: Long): PaceBook = PaceBook(today - WINDOW_DAYS, emptyMap(), listOf(Triple(seriesId, today - 20, 4), Triple(seriesId, today - 9, 3), Triple(seriesId, today - 2, 3)))
    }
}

/** Days since 1970, the way [PaceBook] counts them. */
fun LocalDate.dayNumber(): Long = toEpochDays().toLong()
