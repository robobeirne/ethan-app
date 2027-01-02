package app.aurora.silo.title

import app.aurora.silo.CalendarDay
import app.aurora.silo.Item
import app.aurora.silo.MONTHS
import app.aurora.silo.UpcomingEvent
import kotlinx.datetime.LocalDate

/** What a ribbon on a series poster says. */
enum class RibbonKind { NewEpisode, Returns, Ended, Cancelled }

/** One ribbon: its kind, for the colour, and its few words. */
data class Ribbon(val kind: RibbonKind, val text: String)

/**
 * The ribbon of a series poster, from what Silo says of the series. The first that fits:
 *  - "New episode": the newest episode aired in the last [FRESH_DAYS] days and the profile has episodes left to watch.
 *  - "Returns 12 Jan": the series is not over, Silo names the next airing, and it opens a season. "Starts 12 Jan" for the first episode of all.
 *    An episode in the middle of a season gets none: a series on the air every week would wear one all year.
 *    The next airing comes with the card ([Item.upcomingEvent]) or from Silo's calendar ([coming]).
 *  - "Ended" and "Cancelled": the status Silo holds. They come before the calendar: a series that is over stays over.
 * "Final season" is left out: Silo has no field that says a season is the last. Films and episodes get no ribbon.
 */
object Ribbons {
    const val FRESH_DAYS = 7

    fun of(item: Item, today: LocalDate, next: UpcomingEvent? = item.upcomingEvent): Ribbon? {
        if (!item.isSeries) return null
        val left = item.userState?.unplayedCount ?: item.userData?.unplayedCount ?: 0
        val aired = CastAges.day(item.lastAirDate)
        if (aired != null && left > 0 && (today.toEpochDays() - aired.toEpochDays()) in 0..FRESH_DAYS.toLong()) return Ribbon(RibbonKind.NewEpisode, "New episode")
        // A series that is over stays over: an airing still on the calendar is then a repeat or a special.
        when (ShowState.of(item.showStatus)) {
            ShowState.Ended -> return Ribbon(RibbonKind.Ended, "Ended")
            ShowState.Cancelled -> return Ribbon(RibbonKind.Cancelled, "Cancelled")
            else -> {}
        }
        val on = CastAges.day(next?.airDate) ?: return null
        if (next == null || on < today || on.toEpochDays() - today.toEpochDays() > 366) return null
        val opens = opens(next)
        val first = "series_premiere" in next.badges || (next.episodeNumber == 1 && next.seasonNumber == 1)
        if (!opens) return null
        return Ribbon(RibbonKind.Returns, (if (first) "Starts " else "Returns ") + dayWord(on, today))
    }

    /** True for the airing that opens a season, or the series. */
    private fun opens(e: UpcomingEvent) = "season_premiere" in e.badges || "series_premiere" in e.badges || e.episodeNumber == 1

    /** "today", "tomorrow", "12 Jan", and "Jan 2028" for a day most of a year away. */
    fun dayWord(day: LocalDate, today: LocalDate): String = when (val away = day.toEpochDays() - today.toEpochDays()) {
        0L -> "today"
        1L -> "tomorrow"
        else -> if (away > 300) "${MONTHS[day.month.ordinal]} ${day.year}" else "${day.day} ${MONTHS[day.month.ordinal]}"
    }

    /**
     * The next airing of each series on Silo's calendar, from [today] on, by the series' id. Where a season opens within the
     * days the calendar covers, that opening is the one kept: a series in the last weeks of a season returns all the same.
     */
    fun coming(days: List<CalendarDay>, today: LocalDate): Map<String, UpcomingEvent> {
        val out = HashMap<String, UpcomingEvent>()
        for (d in days.sortedBy { it.date }) for (e in d.items) {
            val series = e.seriesId ?: continue
            val on = CastAges.day(e.localAirDate.ifBlank { e.airDate }.ifBlank { d.date }) ?: continue
            if (on < today) continue
            val next = UpcomingEvent(on.toString(), e.seasonNumber, e.episodeNumber, e.episodeTitle, e.badges)
            val held = out[series]
            if (held == null || (!opens(held) && opens(next))) out[series] = next
        }
        return out
    }
}

/**
 * Each card's ribbon, worked out once and kept: a card that is drawn again, or comes back into a row, only looks it up.
 * A card whose facts change, a new day and a new calendar all make a new ribbon. Used from the thread that draws.
 */
class RibbonBook(private val limit: Int = 3000) {
    private class Kept(val stamp: Int, val ribbon: Ribbon?)
    private val kept = LinkedHashMap<String, Kept>()
    private var coming: Map<String, UpcomingEvent> = emptyMap()
    private var turn = 0

    /** Silo's calendar, as [Ribbons.coming] reads it. Cards already answered are answered anew. */
    fun calendar(next: Map<String, UpcomingEvent>) { if (next != coming) { coming = next; turn++ } }

    fun of(item: Item, today: LocalDate): Ribbon? {
        if (!item.isSeries) return null
        var stamp = 31 * turn + today.toEpochDays().toInt()
        stamp = 31 * stamp + item.showStatus.hashCode()
        stamp = 31 * stamp + item.lastAirDate.hashCode()
        stamp = 31 * stamp + (item.userState?.unplayedCount ?: item.userData?.unplayedCount ?: -1)
        stamp = 31 * stamp + item.upcomingEvent.hashCode()
        kept[item.id]?.let { if (it.stamp == stamp) return it.ribbon }
        val r = Ribbons.of(item, today, item.upcomingEvent ?: coming[item.id])
        if (kept.size >= limit) kept.remove(kept.keys.first())
        kept[item.id] = Kept(stamp, r)
        return r
    }
}
