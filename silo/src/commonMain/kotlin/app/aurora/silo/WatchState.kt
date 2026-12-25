package app.aurora.silo

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** A place reached in a film or an episode. */
data class ResumePlace(val id: String, val seconds: Double, val duration: Double)

/**
 * What a profile had watched before a mark changed it, so Undo puts exactly that back: the mark of
 * every episode, and the place reached in each.
 *
 * A mark clears places on the server, and the opposite mark clears them too. So Undo cannot send
 * the opposite: read this first with [of], send the mark, and [restore] on Undo.
 *
 * One thing stays: Silo writes a play into the watch history when something is marked as watched,
 * and keeps it when the mark goes. Only a mark that was never sent leaves no line there.
 */
class WatchState internal constructor(private val whole: String?, private val parts: List<Part>) {
    /** Titles which carry one mark on the server together: a season, or loose episodes with no [id]. */
    internal class Part(val id: String?, val titles: List<Stood>)
    internal class Stood(val id: String, val played: Boolean, val seconds: Double, val duration: Double)

    /** How many films and episodes this remembers. */
    val size: Int get() = parts.sumOf { it.titles.size }
    /** How many of them had their mark. */
    val watched: Int get() = parts.sumOf { p -> p.titles.count { it.played } }

    /** What [restore] could not put back. Both empty: everything stands as before. */
    data class Outcome(val marks: List<String> = emptyList(), val places: List<String> = emptyList()) {
        val complete: Boolean get() = marks.isEmpty() && places.isEmpty()
        /** For the screen. Null when all is back. */
        val words: String? get() = when {
            complete -> null
            marks.isEmpty() -> if (places.size == 1) "Couldn\u2019t bring back where you stopped" else "Couldn\u2019t bring back where you stopped in ${places.size} titles"
            marks.size == 1 -> "Couldn\u2019t reach Silo. The mark has not changed back."
            else -> "Couldn\u2019t reach Silo. ${marks.size} marks have not changed back."
        }
    }

    /**
     * Puts everything back after the titles were marked, [on] for watched. It sends one mark for a
     * whole series or season where that is right, and one for each episode where it is not. A call
     * the server refuses stops nothing else: the answer names what is left.
     */
    suspend fun restore(catalog: Catalog, on: Boolean): Outcome = coroutineScope {
        val gate = Semaphore(CALLS)
        fun wrong(p: Part) = p.titles.filter { it.played != on }
        // Each send with the titles it stands for.
        val sends: List<Pair<String, List<String>>> = when {
            whole != null && parts.all { wrong(it).size == it.titles.size } -> listOf(whole to parts.flatMap { p -> p.titles.map { it.id } })
            else -> parts.flatMap { p ->
                val w = wrong(p)
                if (p.id != null && w.size > 1 && w.size == p.titles.size) listOf(p.id to w.map { it.id }) else w.map { it.id to listOf(it.id) }
            }
        }
        val marks = sends.map { (id, stands) ->
            async { gate.withPermit { if (tried { catalog.setWatched(id, !on) }) emptyList() else stands } }
        }.awaitAll().flatten()
        // The places come last: a mark clears them. A title still wrongly marked keeps no place.
        val places = parts.flatMap { it.titles }.filter { it.seconds > 0 && it.id !in marks }.map { ResumePlace(it.id, it.seconds, it.duration) }
        var missed: List<String> = places.map { it.id }
        if (places.isNotEmpty()) tried { missed = catalog.putProgress(places) }
        Outcome(marks, missed)
    }

    private suspend fun tried(call: suspend () -> Unit): Boolean = try { call(); true } catch (e: CancellationException) { throw e } catch (e: Exception) { false }

    companion object {
        private const val CALLS = 4

        /**
         * Reads what stands on the server for a film, an episode, or a series with all its episodes.
         * Throws when it cannot be read: then do not send the mark, for Undo would have nothing to go by.
         */
        suspend fun of(catalog: Catalog, item: Item): WatchState =
            if (!item.isSeries) of(listOf(catalog.item(item.id)))
            else coroutineScope {
                val gate = Semaphore(CALLS)
                WatchState(item.id, catalog.seasons(item.id).map { s -> async { gate.withPermit { part(s, catalog.episodes(item.id, s.number)) } } }.awaitAll())
            }

        /** The same for one season. [episodes] saves the call when the page holds them all, fresh. */
        suspend fun of(catalog: Catalog, seriesId: String, season: Season, episodes: List<Item>? = null): WatchState =
            WatchState(null, listOf(part(season, episodes ?: catalog.episodes(seriesId, season.number))))

        /** For films and episodes which are marked one by one, as they stand in [titles]. */
        fun of(titles: List<Item>): WatchState = WatchState(null, listOf(Part(null, titles.map(::stood))))

        private fun part(s: Season, episodes: List<Item>) = Part(s.contentId, episodes.map(::stood))
        private fun stood(i: Item) = Stood(i.id, i.played, i.resumeSeconds, i.totalSeconds)
    }
}
