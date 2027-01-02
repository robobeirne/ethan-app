package app.aurora.silo.lounge

import app.aurora.silo.CatalogQuery
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.silo.QueryRule
import app.aurora.silo.SectionSetting
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/** The day it is, for the pages that look back. Tests set it, and the demo library follows it. */
object Almanac {
    @kotlin.concurrent.Volatile var now: () -> LocalDate = { app.aurora.silo.today() }
    val today: LocalDate get() = now()

    /**
     * The demo library's own anniversaries: two of its films came out on today's day of the year,
     * whatever day the demo is opened on. Null for every other title.
     */
    fun demoRelease(id: String, year: Int?): String? {
        if (year == null || id != "m0" && id != "m15") return null
        return OnThisDay.onOrBefore(year, today.month.number, today.day).toString()
    }
}

/** A title that came out on this day of the year, [years] ago. [on] is the day the anniversary falls on. */
@Serializable
data class Anniversary(val item: Item, val years: Int, val on: LocalDate) {
    /** Five, ten, twenty-five: the years people count. */
    val round: Boolean get() = years % 5 == 0
}

/** A title the profile watched on this day of an earlier year. */
@Serializable
data class Memory(val item: Item, val years: Int, val at: LocalDateTime)

/** Everything one day looks back on. [week] holds the other days of the same week, Monday to Sunday. */
@Serializable
data class DayBook(val today: LocalDate, val released: List<Anniversary>, val week: List<Anniversary>, val watched: List<Memory>) {
    val empty: Boolean get() = released.isEmpty() && week.isEmpty() && watched.isEmpty()
    /** Nothing falls on today itself: the page and the row fall back to the week. */
    val quietDay: Boolean get() = released.isEmpty() && watched.isEmpty()
}

/**
 * On this day: the shelf's films and series that came out on today's day and month, the years
 * people count first, and what the profile watched on this date in earlier years. A day with
 * neither falls back to the other days of its week.
 */
object OnThisDay {
    /** The Home row's id, and the name it goes by among the rows. */
    const val ROW = "on-this-day"
    const val LABEL = "On this day"
    const val TYPE = "on_this_day"
    /** Cards the Home row shows at most. */
    const val SHOWN = 20
    /** The earliest year the server is asked about. */
    const val FIRST = 1900

    fun isLeap(year: Int): Boolean = year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)

    /** [month] and [day] in [year]. 29 February in a year without one is 28 February. */
    fun onOrBefore(year: Int, month: Int, day: Int): LocalDate = if (month == 2 && day == 29 && !isLeap(year)) LocalDate(year, 2, 28) else LocalDate(year, month, day)

    /** The day a title came out: a film's release, a series' first episode. Null when Silo holds no full date. */
    fun releaseDate(item: Item): LocalDate? = (item.releaseDate ?: item.firstAirDate)?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    /**
     * True when the anniversary of [then] falls on [on]: the same day and month. A 29 February is
     * kept on 28 February in a year that has none, and on its own day in a leap year.
     */
    fun falls(then: LocalDate, on: LocalDate): Boolean = when {
        then.month != on.month -> false
        then.day == on.day -> true
        else -> then.month.number == 2 && then.day == 29 && on.day == 28 && !isLeap(on.year)
    }

    private val order = compareBy<Anniversary>({ if (it.years % 10 == 0 || it.years % 25 == 0) 0 else if (it.round) 1 else 2 }, { -it.years }, { it.item.title })

    /** What came out on [today]'s day of an earlier year: round years first, then the oldest. */
    fun released(shelf: List<Item>, today: LocalDate): List<Anniversary> = shelf.distinctBy { it.id }.mapNotNull { i ->
        val then = releaseDate(i) ?: return@mapNotNull null
        if (then.year >= today.year || !falls(then, today)) null else Anniversary(i, today.year - then.year, today)
    }.sortedWith(order)

    /** The Monday of [today]'s week. */
    fun monday(today: LocalDate): LocalDate = IsoWeek.of(today).monday

    /** What came out on the other days of [today]'s week, Monday to Sunday: by day, then as [released] orders a day. */
    fun thisWeek(shelf: List<Item>, today: LocalDate): List<Anniversary> {
        val start = monday(today)
        return (0..6).map { start.plus(it, DateTimeUnit.DAY) }.filter { it != today }.flatMap { day -> released(shelf, day) }
            // A 29 February film falls on the 28th and, in a leap year, on its own day: once is enough.
            .distinctBy { it.item.id }
    }

    /** What the profile watched on this date in earlier years, last year's first. History holds each title's latest play. */
    fun watched(history: List<Item>, today: LocalDate, zone: TimeZone): List<Memory> = plays(history, zone).mapNotNull { p ->
        if (p.date.year >= today.year || !falls(p.date, today)) null else Memory(p.item, today.year - p.date.year, p.at)
    }.sortedWith(compareBy({ it.years }, { it.item.title })).distinctBy { it.item.id }

    fun book(shelf: List<Item>, history: List<Item>, today: LocalDate, zone: TimeZone): DayBook =
        DayBook(today, released(shelf, today), thisWeek(shelf, today), watched(history, today, zone))

    /**
     * One question for the whole week: every title that came out between the Sunday before and the
     * Monday after this week's days, in any year from [first]. The server answers by dates alone,
     * so a day more on each side is asked for and the device sorts out the days itself.
     */
    fun query(today: LocalDate, first: Int = FIRST): CatalogQuery {
        val from = monday(today).minus(1, DateTimeUnit.DAY)
        val rules = (1..(today.year - first).coerceAtLeast(1)).map { back ->
            // Counted in days from the same day of that year, so a week across New Year stays one range.
            val a = onOrBefore(from.year - back, from.month.number, from.day)
            QueryRule("release_date", "between", JsonArray(listOf(JsonPrimitive(a.toString()), JsonPrimitive(a.plus(8, DateTimeUnit.DAY).toString()))))
        }
        return CatalogQuery(anyOf = listOf(rules), sort = "release_date", desc = false, limit = 200, skipTotal = true)
    }

    /** "Released 40 years ago today", "Released a year ago today". */
    fun heading(years: Int): String = if (years == 1) "Released a year ago today" else "Released $years years ago today"

    /** "40 years ago", "A year ago": what stands under a card. */
    fun ago(years: Int): String = if (years == 1) "A year ago" else "$years years ago"

    /** "A year ago tonight you watched": tonight for a play after five in the afternoon. */
    fun memoryHeading(m: Memory): String = "${ago(m.years)} ${if (m.at.hour >= 17) "tonight" else "today"} you watched"

    /** "Mon 4 Jan": the day an anniversary of this week falls on. */
    fun dayName(day: LocalDate): String = "${DAYS[day.dayOfWeek.ordinal]} ${day.day} ${app.aurora.silo.MONTHS[day.month.ordinal]}"
    private val DAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    /**
     * The Home row: today's releases, then what was watched on this day. A day with neither shows
     * the week's releases. Null when the week has nothing either: the row stands only with something in it.
     */
    fun row(book: DayBook): HomeSection? {
        val today = (book.released.map { it.item } + book.watched.map { it.item }).distinctBy { it.id }
        val items = today.ifEmpty { book.week.map { it.item } }.take(SHOWN)
        if (items.isEmpty()) return null
        val title = when {
            today.isEmpty() -> "On this day, this week"
            book.released.size == 1 && book.watched.isEmpty() -> "On this day, ${ago(book.released[0].years).replaceFirstChar { it.lowercase() }}"
            else -> LABEL
        }
        return HomeSection(id = ROW, title = title, sectionType = TYPE, items = items)
    }

    /** The one line the Lounge's tile says. */
    fun line(book: DayBook?): String = when {
        book == null -> "What this day holds"
        book.released.isNotEmpty() -> book.released[0].let { "${it.item.title}, ${ago(it.years).replaceFirstChar { c -> c.lowercase() }} today" }
        book.watched.isNotEmpty() -> book.watched[0].let { "You watched ${it.item.title} ${ago(it.years).replaceFirstChar { c -> c.lowercase() }}" }
        book.week.isNotEmpty() -> book.week.size.let { if (it == 1) "1 anniversary this week" else "$it anniversaries this week" }
        else -> "Nothing fell on this day"
    }
}

/**
 * Where a row the device builds itself stands among the rows the server keeps. The device holds
 * [after]: the ids of the rows above it, the nearest first, or [TOP] when it leads. Empty is the
 * row's own place, under the rows that carry on. Home's rows page shows the row among the others,
 * so it is hidden and moved as they are; only the others are told to the server.
 */
object OwnPlace {
    const val TOP = "^"

    /** [rows] with the device's row [id] among them, where [after] puts it. */
    fun join(rows: List<SectionSetting>, id: String, label: String, after: String, hidden: Boolean): List<SectionSetting> {
        val mine = SectionSetting(id, sectionType = "device", title = label, hidden = hidden)
        val others = rows.filter { it.id != id }
        // Its own place, as on Home: under the first run of rows that carry on.
        var own = others.indexOfFirst { resumes(it) }.let { if (it < 0) 0 else it + 1 }
        while (own < others.size && resumes(others[own])) own++
        val at = when {
            after == TOP -> 0
            after.isEmpty() -> own
            else -> after.split(",").firstNotNullOfOrNull { a -> others.indexOfFirst { it.id == a }.takeIf { it >= 0 } }?.plus(1) ?: own
        }
        return others.take(at) + mine + others.drop(at)
    }

    private fun resumes(r: SectionSetting) = Regex("continue|resume|in_progress|next_up").containsMatchIn(r.sectionType) ||
        r.label.contains("continue", ignoreCase = true) || r.label.equals("Next Up", ignoreCase = true)

    /** What the rows page hands back: the server's rows as it must hear them, then [after] and whether the device's row is hidden. */
    class Split(val server: List<SectionSetting>, val after: String, val hidden: Boolean, val present: Boolean)

    fun split(rows: List<SectionSetting>, id: String): Split {
        val at = rows.indexOfFirst { it.id == id }
        if (at < 0) return Split(rows, "", hidden = false, present = false)
        val above = rows.take(at).asReversed().map { it.id }
        return Split(rows.filter { it.id != id }, if (above.isEmpty()) TOP else above.joinToString(","), rows[at].hidden, present = true)
    }

    /** Home's rows with [row] where [after] puts it: under the nearest of the rows above it that Home shows today. */
    fun place(sections: List<HomeSection>, row: HomeSection, after: String, leads: (HomeSection) -> Boolean = { it.isResumeRow || it.isNextUpRow }): List<HomeSection> {
        val others = sections.filter { it.id != row.id }
        // Its own place: under the first run of rows that lead the page, which are the ones that carry on and any [leads] adds.
        var own = others.indexOfFirst(leads).let { if (it < 0) 0 else it + 1 }
        while (own < others.size && leads(others[own])) own++
        val at = when {
            after == TOP -> 0
            after.isEmpty() -> own
            else -> after.split(",").firstNotNullOfOrNull { a -> others.indexOfFirst { it.id == a }.takeIf { it >= 0 } }?.plus(1) ?: own
        }
        return others.take(at) + row + others.drop(at)
    }
}
