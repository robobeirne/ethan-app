package app.aurora.silo.discover

import app.aurora.silo.Catalog
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.silo.lounge.PaceBook
import app.aurora.silo.lounge.PreviouslyOn
import app.aurora.silo.lounge.Recap
import app.aurora.silo.lounge.TimeLeft
import app.aurora.silo.lounge.dayNumber
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

/** What a series page shows beyond its episodes: the grid of scores with its gaps, and how much is left to watch. */
class SeriesFacts(val grid: EpisodeGrid, /** "3 seasons, 24 episodes, 17 hours left. At your pace, done by 14 February." */ val left: String?)

/** What the app around a [SeriesDesk] tells it. The TV and the touch screens each answer in their own way. */
interface SeriesHost {
    /** The library in use: Silo, the demo, or either behind the age check of Kids mode. */
    val catalog: Catalog
    /** Whose reading this is: the profile, the demo, Kids mode. Nothing read for one is shown to another. */
    val who: String
    /** Moves when something was watched, so what was read before is read afresh. */
    val tick: Int
    val today: LocalDate
    val demo: Boolean
    /** The episode guide to ask. Null where its setting is off, and on a child's pages. */
    val guide: TvMaze?
    /** "Time left" is on. */
    val timeLeft: Boolean
    /** "Previously on" may hold this start: its setting is on, and whatever else the app knows does not speak against it. */
    fun mayHold(request: PlayRequest): Boolean
    /** The pace book as it was last saved, and a place to save it. */
    val paceBook: String
    suspend fun savePace(saved: String)
}

/**
 * A series read whole, once, for its page, its grid of scores, the card before an episode and the player's pause
 * card. Seasons are read four at a time and kept for ten minutes, or until something is watched.
 */
class SeriesDesk(private val host: SeriesHost, private val nowMs: () -> Long = { kotlin.time.Clock.System.now().toEpochMilliseconds() }, private val zone: () -> TimeZone = { kotlinx.datetime.TimeZoneContext.System.currentTimeZone() }) {
    private class Kept<T>(val key: String, val at: Long, val value: T)

    val shelf = SeriesShelf(nowMs = nowMs)

    /**
     * The demo library's history carries fixed dates, so each of its series would seem long unwatched and every
     * start there would meet a card. None is shown in the demo; a test that wants to see one says so.
     */
    @kotlin.concurrent.Volatile var demoCards = false
    /** The demo library comes with a pace of its own, so its pages have a day to name. A test can take it away. */
    @kotlin.concurrent.Volatile var demoPace = true

    private val reading = Mutex()
    @kotlin.concurrent.Volatile private var recent: Kept<Recent>? = null
    @kotlin.concurrent.Volatile private var facts: Map<String, Kept<SeriesFacts>> = emptyMap()

    // A change Silo reports, such as an episode finished, makes the next read fresh.
    private val key get() = "${host.who}|${host.tick}"
    private val factsKey get() = "$key|${host.guide != null}|${host.timeLeft}|${host.today}"
    private fun mine(seriesId: String) = "${host.who}|$seriesId"

    suspend fun episodes(seriesId: String): SeriesEpisodes = shelf.get(host.catalog, key, seriesId)

    private class Recent(val items: List<Item>, /** Where the page after these starts, when there is one. */ val next: String?)

    /** The hundred titles watched last, newest first: enough to say when a series was last on, and what a month holds. */
    private suspend fun recent(): Recent {
        recent?.takeIf { it.key == key && nowMs() - it.at in 0 until KEEP_MS }?.let { return it.value }
        val k = key
        val page = host.catalog.watchHistory(null, PAGE)
        return Recent(page.items, page.page?.takeIf { it.hasMore && page.items.isNotEmpty() }?.nextCursor).also { recent = Kept(k, nowMs(), it) }
    }

    fun factsNow(seriesId: String): SeriesFacts? = facts[seriesId]?.takeIf { it.key == factsKey }?.value

    /** The last reading of [seriesId] for this viewer, however old, so a page returned to has its line while the fresh one is read. */
    fun factsBefore(seriesId: String): SeriesFacts? = facts[seriesId]?.takeIf { it.key.startsWith(host.who + "|") }?.value

    /** Reads the series and says what its page shows. The pace book notes the look. */
    suspend fun facts(series: Item): SeriesFacts {
        factsNow(series.id)?.let { return it }
        // A page asks from several places at once: the first reads, the others wait for its answer.
        return reading.withLock { factsNow(series.id) ?: read(series) }
    }

    private suspend fun read(series: Item): SeriesFacts {
        val k = factsKey
        val eps = episodes(series.id)
        val day = host.today
        val guide = host.guide?.let { asked ->
            // The demo library asks nobody: its guide is made up on the spot.
            if (host.demo) TvMaze.demo(eps, day) else asked.guide(series.imdbId)
        }
        val made = SeriesFacts(EpisodeGrids.build(eps, guide, day), if (host.timeLeft) leftLine(series.id, eps, day) else null)
        facts = (facts - series.id + (series.id to Kept(k, nowMs(), made))).entries.toList().takeLast(8).associate { it.key to it.value }
        return made
    }

    private suspend fun leftLine(seriesId: String, eps: SeriesEpisodes, day: LocalDate): String? {
        val left = TimeLeft.of(eps) ?: return null
        val watched = try { PaceBook.lastWatched(recent().items, zone()) } catch (c: kotlinx.coroutines.CancellationException) { throw c } catch (_: Exception) { emptyMap() }
        watched[seriesId]?.let { shelf.noteWatched(mine(seriesId), it) }
        val now = day.dayNumber()
        val book = if (host.demo && demoPace) PaceBook.demo(seriesId, now) else {
            val before = host.paceBook
            PaceBook.parse(before).look(seriesId, eps.numbered.count { it.played }, watched[seriesId]?.dayNumber(), now).also { val saved = it.save(); if (saved != before) host.savePace(saved) }
        }
        return TimeLeft.line(left, book.perWeek(watched.mapValues { it.value.dayNumber() }, now), day)
    }

    /** "IMDb 8.3, series average 8.5" for the episode that plays. Null for a film, and for an episode without a score. */
    suspend fun pauseLine(episode: Item): String? {
        val series = episode.seriesId?.takeIf { episode.isEpisode } ?: return null
        return try { EpisodeGrids.build(episodes(series)).pauseLine(episode.id) } catch (c: kotlinx.coroutines.CancellationException) { throw c } catch (_: Exception) { null }
    }

    /** The day [seriesId] was last watched, from the watch history. Null when history does not hold it. */
    private suspend fun lastWatched(seriesId: String): LocalDate? {
        shelf.lastWatched(mine(seriesId))?.let { return it }
        val first = recent()
        var day = PaceBook.lastWatched(first.items, zone())[seriesId]
        // Not among the hundred watched last: the pages after them know, if any does.
        var cursor = first.next
        var pages = 1
        while (day == null && cursor != null && pages++ < MOST_PAGES) {
            val page = host.catalog.watchHistory(cursor, PAGE)
            day = PaceBook.lastWatched(page.items, zone())[seriesId]
            cursor = page.page?.takeIf { it.hasMore && page.items.isNotEmpty() }?.nextCursor
        }
        if (day != null) shelf.noteWatched(mine(seriesId), day)
        return day
    }

    /** True when nothing needs to be asked to know that [request] starts without a card. [item] is what the page that starts it holds, if anything. */
    fun plain(request: PlayRequest, item: Item? = null): Boolean {
        if (!host.mayHold(request) || (host.demo && !demoCards)) return true
        if (!PreviouslyOn.asks(true, request, smallChild = false)) return true
        if (item != null && !item.isEpisode && !item.isSeries) return true
        val series = shelf.seriesOf(request.contentId)?.seriesId ?: item?.seriesId?.takeIf { item.isEpisode } ?: return false
        if (shelf.greetedAlready(mine(series))) return true
        return shelf.lastWatched(mine(series))?.let { !PreviouslyOn.away(it, host.today) } == true
    }

    /**
     * The card to show before [request] plays, or null for none. It asks Silo what it does not know and gives up after
     * [WAIT_MS]: Play is never held for long, and never for a card that can't be made. A series is greeted once
     * while the app runs, so the episodes that follow start at once.
     */
    suspend fun recap(request: PlayRequest, item: Item? = null): Recap? {
        if (plain(request, item)) return null
        return withTimeoutOrNull(WAIT_MS) {
            try {
                val id = request.contentId
                var playing = shelf.seriesOf(id)?.episode(id) ?: item?.takeIf { it.id == id && it.isEpisode } ?: host.catalog.item(id)
                // A series plays its next episode.
                if (playing.isSeries) playing = playing.playContentId?.let { host.catalog.item(it) } ?: return@withTimeoutOrNull null
                val series = playing.seriesId?.takeIf { playing.isEpisode } ?: return@withTimeoutOrNull null
                if (shelf.greetedAlready(mine(series))) return@withTimeoutOrNull null
                val last = lastWatched(series)
                val today = host.today
                if (!PreviouslyOn.away(last, today)) { shelf.greet(mine(series)); return@withTimeoutOrNull null }
                PreviouslyOn.recap(playing, episodes(series), last, today).also { shelf.greet(mine(series)) }
            } catch (c: kotlinx.coroutines.CancellationException) { throw c } catch (_: Exception) { null }
        }
    }

    fun forget() { shelf.forget(); recent = null; facts = emptyMap() }

    companion object {
        private const val KEEP_MS = 10 * 60_000L
        private const val PAGE = 100
        /** History pages read at most to find when a series was last on. */
        private const val MOST_PAGES = 6
        /** The longest a start waits to learn whether a card is due. */
        const val WAIT_MS = 1_500L
    }
}
