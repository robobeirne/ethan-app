package app.aurora.silo.lounge

import app.aurora.silo.Item
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** A history card with the moment of its play in the TV's time zone. */
data class Play(val item: Item, val at: ZonedDateTime) {
    val date: LocalDate get() = at.toLocalDate()
    /** A play that started between 23:00 and 04:59. */
    val late: Boolean get() = at.hour >= 23 || at.hour < 5
}

/** History cards as plays, newest first. Cards whose time can't be read are left out. */
fun plays(history: List<Item>, zone: ZoneId): List<Play> = history.mapNotNull { i ->
    val at = i.watch?.watchedAt?.let { runCatching { OffsetDateTime.parse(it).atZoneSameInstant(zone) }.getOrNull() } ?: return@mapNotNull null
    Play(i, at)
}.sortedByDescending { it.at }

/** The most days in a row with a play. */
fun longestStreak(days: Collection<LocalDate>): Int {
    var best = 0; var run = 0; var last: LocalDate? = null
    for (d in days.toSortedSet()) {
        run = if (last != null && d == last!!.plusDays(1)) run + 1 else 1
        best = maxOf(best, run); last = d
    }
    return best
}

/**
 * One profile's year in numbers. Silo's history holds one card for each film and each
 * series, so counts are titles, and hours are film hours: a series card names only its
 * latest episode.
 */
data class YearReview(
    val year: Int,
    val titles: Int,
    val films: Int,
    val series: Int,
    val filmHours: Int,
    /** Genres by titles watched, most first, at most five. */
    val genres: List<Pair<String, Int>>,
    /** Titles per month, January first. */
    val months: List<Int>,
    /** Titles per weekday, Monday first. */
    val weekdays: List<Int>,
    /** Decades by titles watched, most first: 1990 stands for the nineties. */
    val decades: List<Pair<Int, Int>>,
    val first: Item?,
    val latest: Item?,
    val longest: Item?,
    val best: Item?,
    val oldest: Item?,
    val countries: Int,
    val lateNights: Int,
    val activeDays: Int,
    val streak: Int,
    /** The day with the most titles, when it had more than one. */
    val bigDay: Pair<LocalDate, Int>?,
    /** Posters for the closing card, newest first. */
    val wall: List<Item>,
) {
    val empty: Boolean get() = titles == 0
    /** 1 to 12, or null in an empty year. */
    val busiestMonth: Int? get() = months.withIndex().maxByOrNull { it.value }?.takeIf { it.value > 0 }?.index?.plus(1)
    /** 1 Monday to 7 Sunday. */
    val busiestWeekday: Int? get() = weekdays.withIndex().maxByOrNull { it.value }?.takeIf { it.value > 0 }?.index?.plus(1)

    companion object {
        private fun score(i: Item): Double? = i.ratingImdb ?: i.ratingTmdb

        fun build(history: List<Item>, year: Int, zone: ZoneId): YearReview {
            val p = plays(history, zone).filter { it.at.year == year }
            val films = p.filter { !it.item.isSeries && !it.item.isEpisode }
            val items = p.map { it.item }
            val seconds = films.sumOf { f -> f.item.watch?.durationSeconds?.takeIf { it > 0 } ?: f.item.totalSeconds }
            val byDay = p.groupingBy { it.date }.eachCount()
            return YearReview(
                year = year,
                titles = p.size,
                films = films.size,
                series = p.size - films.size,
                filmHours = Math.round(seconds / 3600.0).toInt(),
                genres = items.flatMap { it.genres }.groupingBy { it }.eachCount().entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).take(5).map { it.key to it.value },
                months = (1..12).map { m -> p.count { it.at.monthValue == m } },
                weekdays = (1..7).map { d -> p.count { it.at.dayOfWeek.value == d } },
                decades = items.mapNotNull { it.year }.groupingBy { it / 10 * 10 }.eachCount().entries.sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenByDescending { it.key }).map { it.key to it.value },
                first = p.lastOrNull()?.item,
                latest = p.firstOrNull()?.item,
                longest = films.map { it.item }.filter { it.totalSeconds > 0 }.maxByOrNull { it.totalSeconds },
                best = items.filter { score(it) != null }.maxByOrNull { score(it)!! },
                oldest = items.filter { it.year != null }.minByOrNull { it.year!! },
                countries = items.flatMap { it.countries }.distinct().size,
                lateNights = p.count { it.late },
                activeDays = byDay.size,
                streak = longestStreak(byDay.keys),
                bigDay = byDay.entries.maxByOrNull { it.value }?.takeIf { it.value > 1 }?.let { it.key to it.value },
                wall = items.filter { (it.posterUrl ?: it.seriesPosterUrl) != null }.distinctBy { it.id }.take(14),
            )
        }
    }
}
