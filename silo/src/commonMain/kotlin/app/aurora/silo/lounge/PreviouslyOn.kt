package app.aurora.silo.lounge

import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.silo.discover.SeriesEpisodes
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/** What the card shows before an episode starts: up to three episodes, the oldest first. */
data class Recap(val starting: Item, val episodes: List<Item>, /** Days since the series was last watched. */ val away: Int, /** The episodes are the end of the season before. */ val seasonBefore: Boolean) {
    /** "3 weeks since you last watched": how long it has been, in the card's first line. */
    val awayWords: String get() = when {
        away < 60 -> "${away / 7} weeks since you last watched"
        away < 365 -> "${away / 30} months since you last watched"
        away < 730 -> "Over a year since you last watched"
        else -> "${away / 365} years since you last watched"
    }
    val heading: String get() = if (!seasonBefore) "Here is where you left off" else episodes.lastOrNull()?.seasonNumber?.let { "Here is how Season $it ended" } ?: "Here is how the last season ended"
}

/**
 * "Previously on": a viewer who comes back to a series after three weeks sees the last episodes they watched before
 * the next one starts. Built from watched episodes alone, so it tells nothing new.
 */
object PreviouslyOn {
    /** Days away before the card shows. */
    const val AWAY_DAYS = 21
    const val SHOWN = 3

    /**
     * Whether a start may be held for the card at all: the setting is on, a person pressed Play (a shuffle and a channel
     * run by themselves), and the viewer is not a small child.
     */
    fun asks(on: Boolean, request: PlayRequest, smallChild: Boolean): Boolean = on && !smallChild && request.shuffleId == null && request.channelId == null

    /** True when the series was last watched [AWAY_DAYS] or more before [today]. An unknown day is never enough. */
    fun away(lastWatch: LocalDate?, today: LocalDate): Boolean = lastWatch != null && lastWatch.daysUntil(today) >= AWAY_DAYS

    /**
     * The card for [starting], or null for none: the first episode of a series, a special, a series watched within
     * three weeks or never, and a series with nothing watched before this episode.
     */
    fun recap(starting: Item, series: SeriesEpisodes, lastWatch: LocalDate?, today: LocalDate): Recap? {
        if (!away(lastWatch, today)) return null
        val all = series.numbered
        val at = all.indexOfFirst { it.id == starting.id }
        if (at <= 0) return null
        val here = all[at]
        val before = all.take(at)
        val opensSeason = before.last().seasonNumber != here.seasonNumber
        val shown = if (opensSeason) before.filter { it.seasonNumber == before.last().seasonNumber }.takeLast(SHOWN) else before.filter { it.played }.takeLast(SHOWN)
        if (shown.isEmpty() || before.none { it.played }) return null
        return Recap(here, shown, lastWatch!!.daysUntil(today), opensSeason)
    }
}
