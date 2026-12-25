package app.aurora.touch.library

import app.aurora.silo.CalendarDay
import app.aurora.silo.CalendarEvent
import app.aurora.silo.NotificationItem
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

private val DAYS = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
private val MONTHS_LONG = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

private fun LocalDate.dayName() = DAYS[dayOfWeek.ordinal]
private fun LocalDate.monthName() = MONTHS_LONG[month.ordinal]
private fun two(n: Int) = n.toString().padStart(2, '0')

/** "Today", "Tomorrow", "Thursday 10 December": how a day reads at the head of its row, as on the TV. */
fun dayHeading(date: String, today: LocalDate = app.aurora.silo.today()): String {
    val d = runCatching { LocalDate.parse(date) }.getOrNull() ?: return date
    return when (d) {
        today -> "Today"
        today.plus(DatePeriod(days = 1)) -> "Tomorrow"
        else -> "${d.dayName()} ${d.day} ${d.monthName()}" + if (d.year == today.year) "" else " ${d.year}"
    }
}

/** A day as people say it, from "2026-12-08" or a full time: "today", "tomorrow", "yesterday", "8 Dec", and with its year when that is another. */
fun dayWord(iso: String, today: LocalDate = app.aurora.silo.today()): String {
    val d = runCatching { LocalDate.parse(iso.take(10)) }.getOrNull() ?: return iso
    return when (d) {
        today -> "today"
        today.plus(DatePeriod(days = 1)) -> "tomorrow"
        today.minus(DatePeriod(days = 1)) -> "yesterday"
        else -> "${d.day} ${app.aurora.silo.MONTHS[d.month.ordinal]}" + if (d.year == today.year) "" else " ${d.year}"
    }
}

/** The line under a calendar poster: the episode and its time, or which home release a film gets. */
fun eventLine(e: CalendarEvent, zone: TimeZone = kotlinx.datetime.TimeZoneContext.System.currentTimeZone()): String {
    val ep = if (e.seasonNumber != null && e.episodeNumber != null) "S${e.seasonNumber}:E${e.episodeNumber}" else null
    val time = e.airAt?.let { at -> runCatching { Instant.parse(at).toLocalDateTime(zone).let { "${two(it.hour)}:${two(it.minute)}" } }.getOrNull() }
    return when {
        e.type == "movie" && "physical" in e.badges -> "On disc"
        e.type == "movie" -> "Digital release"
        else -> listOfNotNull(ep, time).joinToString(" · ").ifEmpty { "New episode" }
    }
}

/** A premiere or finale, said plainly; nothing for an ordinary episode. */
fun eventFlag(e: CalendarEvent): String? = when {
    "series_premiere" in e.badges -> "New series"
    "season_premiere" in e.badges || e.type == "season_premiere" -> "Premiere"
    "finale" in e.badges -> "Finale"
    else -> null
}

/** The next thing on the calendar as one line: "Lowtide S4:E1, tomorrow". Null when the month holds nothing. */
fun nextUpLine(days: List<CalendarDay>, today: LocalDate = app.aurora.silo.today()): String? {
    val day = days.filter { it.items.isNotEmpty() }.minByOrNull { it.date } ?: return null
    val e = day.items.first()
    val ep = if (e.seasonNumber != null && e.episodeNumber != null) " S${e.seasonNumber}:E${e.episodeNumber}" else ""
    val d = runCatching { LocalDate.parse(day.date) }.getOrNull()
    val whenSaid = when {
        d == null -> day.date
        d == today -> "today"
        d == today.plus(DatePeriod(days = 1)) -> "tomorrow"
        d < today.plus(DatePeriod(days = 7)) -> d.dayName()
        else -> "${d.day} ${d.monthName()}"
    }
    return "${e.title}$ep, $whenSaid"
}

/** "Today 21:15", "Yesterday", "Sat 6 Dec": when something happened, in this device's time zone. */
fun watchedWhen(iso: String, today: LocalDate = app.aurora.silo.today(), zone: TimeZone = kotlinx.datetime.TimeZoneContext.System.currentTimeZone()): String {
    val t = runCatching { Instant.parse(iso).toLocalDateTime(zone) }.getOrNull() ?: return ""
    val d = t.date
    val short = "${d.day} ${app.aurora.silo.MONTHS[d.month.ordinal]}"
    return when {
        d == today -> "Today ${two(t.hour)}:${two(t.minute)}"
        d == today.minus(DatePeriod(days = 1)) -> "Yesterday"
        d > today.minus(DatePeriod(days = 7)) -> "${d.dayName().take(3)} $short"
        d.year == today.year -> short
        else -> "$short ${d.year}"
    }
}

/** The headline and the second line for one notification, in plain words, as on the TV. */
fun notificationText(n: NotificationItem): Pair<String, String?> {
    val title = n.seriesTitle ?: "A title"
    val ep = listOfNotNull(
        if (n.seasonNumber != null && n.episodeNumber != null) "S${n.seasonNumber}:E${n.episodeNumber}" else null,
        n.episodeTitle,
    ).joinToString("  ").ifEmpty { null }
    return when (n.type) {
        "episode.available" -> "New episode of $title" to ep
        "request.fulfilled", "watchlist.available" -> "$title is ready to watch" to null
        "request.approved" -> "Your request for $title was approved" to "Silo is fetching it."
        "request.declined" -> "Your request for $title was declined" to null
        "request.submitted" -> "$title was requested" to null
        "issue.reply" -> "Reply to your report about $title" to null
        "issue.resolved" -> "Your report about $title was fixed" to null
        "issue.dismissed" -> "Your report about $title was closed" to null
        else -> title to ep
    }
}

/** "Good morning", "Good afternoon", "Good evening", and "Up late" in the small hours, by this device's clock. */
fun greeting(hour: Int = hourNow()): String = when (hour) {
    in 5..11 -> "Good morning"
    in 12..17 -> "Good afternoon"
    in 18..23 -> "Good evening"
    else -> "Up late"
}

/** The hour of the day here, 0 to 23. */
fun hourNow(): Int = kotlin.time.Clock.System.now().toLocalDateTime(kotlinx.datetime.TimeZoneContext.System.currentTimeZone()).hour
