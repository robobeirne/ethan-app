package app.aurora.silo.discover

import app.aurora.silo.Catalog
import app.aurora.silo.Item
import app.aurora.silo.Season
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.datetime.LocalDate
import kotlin.math.floor

/** Whose score a cell shows. IMDb where Silo holds one, TMDB where it does not. */
enum class ScoreFrom(val label: String) { Imdb("IMDb"), Tmdb("TMDB") }

/** One episode's score out of ten, and who gave it. */
data class EpisodeScore(val value: Double, val from: ScoreFrom) {
    /** "8.3": always with its tenth, so a column of them lines up. */
    val text: String get() = EpisodeGrids.write(value)
}

/** The score Silo holds for an episode: IMDb's, else TMDB's. Silo writes 0 for none. */
fun Item.episodeScore(): EpisodeScore? =
    ratingImdb?.takeIf { it > 0 && it <= 10 }?.let { EpisodeScore(it, ScoreFrom.Imdb) } ?: ratingTmdb?.takeIf { it > 0 && it <= 10 }?.let { EpisodeScore(it, ScoreFrom.Tmdb) }

/** One place in the grid. [episode] is null for an episode the library lacks: its cell is drawn empty. */
data class GridCell(val season: Int, val number: Int, val episode: Item?, val score: EpisodeScore?) {
    val missing: Boolean get() = episode == null
}

/**
 * One season of the grid. [missing] holds the numbers the library lacks. Without an episode guide those
 * are the gaps in the numbering and [aired] is null: nothing then says how many episodes the season has.
 */
data class GridRow(val season: Season, val cells: List<GridCell>, val average: Double?, val have: Int, val aired: Int?, val missing: List<Int>) {
    /** "Episode 6 is missing", "Episodes 6 to 8 are missing", or null for a season with no gap. */
    val note: String? get() = EpisodeGrids.missingWords(missing)
    /** "11 of 13", once an episode guide has said how many aired. */
    val count: String? get() = aired?.let { "$have of $it" }
    /** Every aired episode is here. Said only with a guide. */
    val complete: Boolean get() = aired != null && aired > 0 && missing.isEmpty()
    /** The same for a tab, where room is short: "Episode 6 is missing", or "3 episodes are missing". */
    val shortNote: String? get() = when (missing.size) { 0 -> null; 1 -> note; else -> "${missing.size} episodes are missing" }
    /** What a season's tab adds to its name: "8.4", "8.4 · 11 of 13", "8.4 · Episode 6 is missing". The count stands in for the sentence once a guide gave one. */
    fun mark(scores: Boolean): String? = listOfNotNull(average?.takeIf { scores }?.let(EpisodeGrids::write), count ?: shortNote).joinToString(" · ").ifEmpty { null }
}

/** A series' seasons with their episodes, as read from Silo. Specials stand last. */
class SeriesEpisodes(val seriesId: String, val seasons: List<Pair<Season, List<Item>>>) {
    /** Every episode of the numbered seasons, in the order they are watched. */
    val numbered: List<Item> by lazy { seasons.filter { !it.first.isSpecials && it.first.number > 0 }.flatMap { it.second } }
    fun episode(id: String): Item? = seasons.firstNotNullOfOrNull { (_, l) -> l.firstOrNull { it.id == id } }

    /** True for an episode the viewer has not reached: unwatched, not begun, and after the first unwatched one. Where spoilers are hidden, its name is too. */
    fun ahead(id: String): Boolean {
        val at = numbered.indexOfFirst { it.id == id }.takeIf { it >= 0 } ?: return false
        val e = numbered[at]
        return !e.played && e.progress == null && numbered.indexOfFirst { !it.played } in 0 until at
    }
}

/** Seasons by episodes, each with its score. */
class EpisodeGrid(val rows: List<GridRow>, /** The mean of every scored episode of the numbered seasons. */ val average: Double?, val from: Set<ScoreFrom>, /** The five best, best first. Empty under eight scored episodes. */ val best: List<Item>) {
    val scored: Int get() = rows.sumOf { r -> r.cells.count { it.score != null } }
    val widest: Int get() = rows.maxOfOrNull { it.cells.size } ?: 0
    fun row(season: Int?): GridRow? = rows.firstOrNull { it.season.number == season }
    fun cell(episodeId: String): GridCell? = rows.firstNotNullOfOrNull { r -> r.cells.firstOrNull { it.episode?.id == episodeId } }

    /** Whose scores these are, in one line under the grid. */
    val source: String? get() = when {
        from.isEmpty() -> null
        from.size == 1 -> "Scores from ${from.first().label}."
        else -> "Scores from IMDb, and from TMDB where IMDb has none."
    }

    /** For the player's pause card: "IMDb 8.3, series average 8.5". Null for an episode without a score. */
    fun pauseLine(episodeId: String): String? {
        val s = cell(episodeId)?.score ?: return null
        return "${s.from.label} ${s.text}" + (average?.let { ", series average ${EpisodeGrids.write(it)}" } ?: "")
    }
}

object EpisodeGrids {
    /** Top episodes shown, and how many scored episodes a series needs before it has a top. */
    const val BEST = 5
    const val BEST_NEEDS = 8
    /** Seasons read from Silo at once. */
    private const val AT_ONCE = 4

    fun write(v: Double): String = (floor(v * 10 + 0.5 + 1e-9) / 10).toString()

    /**
     * The shade of a score, 0 to 5, lowest first: under 5, 5 to 5.9, 6 to 6.9, 7 to 7.9, 8 to 8.9, 9 and up.
     * The shades go from dark to light in one direction, so they read without telling red from green.
     */
    fun band(score: Double): Int = when { score < 5 -> 0; score < 6 -> 1; score < 7 -> 2; score < 8 -> 3; score < 9 -> 4; else -> 5 }

    /** The shades as ARGB: night slate, indigo, steel blue, teal, sage, pale gold. The same on a TV and on a phone. */
    val TINTS: List<Long> = listOf(0xFF2B2F3A, 0xFF34405A, 0xFF2F5D7C, 0xFF2F8F8B, 0xFF8FC48A, 0xFFF1E3A0)
    /** True where the figure on a shade is written dark. */
    fun darkInk(band: Int): Boolean = band >= 4
    const val INK_DARK: Long = 0xFF10141A
    const val INK_LIGHT: Long = 0xFFF4F6F8

    private fun mean(l: List<Double>): Double? = if (l.isEmpty()) null else l.sum() / l.size

    /** The numbers an episode stands for: a double episode holds two. */
    private fun numbersOf(e: Item): IntRange? = e.episodeNumber?.let { n -> n..(e.episodeNumberEnd?.takeIf { it in n..n + 9 } ?: n) }

    /**
     * Builds the grid. Without a [guide] a season's missing episodes are the gaps in its numbering. With one they
     * are the aired episodes the library lacks; those that air after [today] are left out.
     */
    fun build(series: SeriesEpisodes, guide: EpisodeGuide? = null, today: LocalDate? = null): EpisodeGrid {
        var before: Int? = null
        val rows = series.seasons.filter { it.second.isNotEmpty() }.map { (season, list) ->
            val byDate = list.any { it.episodeLabels == "air_date" }
            val eps = list.sortedBy { it.episodeNumber ?: Int.MAX_VALUE }
            val held = eps.mapNotNull(::numbersOf).flatMap { it.toList() }.sorted().toSet()
            val numbered = !season.isSpecials && season.number > 0 && !byDate && held.isNotEmpty()
            val told = guide?.takeIf { numbered && today != null && it.fits(season.number, held) }?.aired(season.number, today!!)
            val missing: List<Int> = when {
                !numbered -> emptyList()
                told != null -> told.filter { it !in held }
                else -> {
                    // A season numbered on from the one before (13 to 24 after 1 to 12) starts where that one ended.
                    val first = if (before != null && held.first() == before!! + 1) held.first() else 1
                    (first..held.last()).filter { it !in held }.takeIf { it.size <= MOST_GAPS }.orEmpty()
                }
            }
            if (numbered) before = held.last()
            val cells = (eps.map { e -> GridCell(season.number, e.episodeNumber ?: 0, e, e.episodeScore()) } + missing.map { GridCell(season.number, it, null, null) })
                .sortedBy { if (it.number <= 0) Int.MAX_VALUE else it.number }
            GridRow(season, cells, mean(cells.mapNotNull { it.score?.value }), if (told != null) told.count { it in held } else eps.size, told?.size, missing)
        }.filter { it.cells.isNotEmpty() }
        val counted = rows.filter { !it.season.isSpecials && it.season.number > 0 }.flatMap { it.cells }.filter { it.score != null }
        val best = if (counted.size < BEST_NEEDS) emptyList() else counted.sortedWith(compareByDescending<GridCell> { it.score!!.value }.thenBy { it.season }.thenBy { it.number }).take(BEST).mapNotNull { it.episode }
        return EpisodeGrid(rows, mean(counted.map { it.score!!.value }), rows.flatMap { r -> r.cells.mapNotNull { it.score?.from } }.toSet(), best)
    }

    /** More gaps than this in one season, and its numbers are not a count of episodes: years, dates, or production codes. */
    private const val MOST_GAPS = 30

    /** "Episode 6 is missing", "Episodes 2, 6 and 7 are missing", "Episodes 6 to 8 are missing", "12 episodes are missing". */
    fun missingWords(numbers: List<Int>): String? {
        val n = numbers.distinct().sorted()
        if (n.isEmpty()) return null
        if (n.size == 1) return "Episode ${n[0]} is missing"
        val runs = ArrayList<IntRange>()
        for (x in n) if (runs.isNotEmpty() && runs.last().last == x - 1) runs[runs.lastIndex] = runs.last().first..x else runs += x..x
        if (runs.size > 3) return "${n.size} episodes are missing"
        val parts = runs.map { if (it.first == it.last) "${it.first}" else if (it.last == it.first + 1) "${it.first} and ${it.last}" else "${it.first} to ${it.last}" }
        // "2 and 3 and 7" reads badly: two numbers side by side go in the list as two.
        val flat = if (parts.size > 1) runs.flatMap { if (it.last == it.first + 1) listOf("${it.first}", "${it.last}") else listOf(if (it.first == it.last) "${it.first}" else "${it.first} to ${it.last}") } else parts
        return "Episodes " + (if (flat.size == 1) flat[0] else flat.dropLast(1).joinToString(", ") + " and " + flat.last()) + " are missing"
    }

    /** Reads every season of [seriesId], [AT_ONCE] at a time. Specials go last. A season that can't be read fails the whole read. */
    suspend fun read(catalog: Catalog, seriesId: String): SeriesEpisodes = coroutineScope {
        val seasons = catalog.seasons(seriesId).sortedBy { if (it.isSpecials || it.number <= 0) Int.MAX_VALUE else it.number }
        val gate = Semaphore(AT_ONCE)
        val lists = seasons.map { s -> async { gate.withPermit { catalog.episodes(seriesId, s.number) } } }.awaitAll()
        SeriesEpisodes(seriesId, seasons.zip(lists))
    }
}

/**
 * Series already read, kept for a few minutes: the title page's line, its season tabs, the grid and the player's
 * pause card ask Silo once between them. [key] names whose reading it is: the profile, and a count that moves when
 * something was watched.
 */
class SeriesShelf(private val keepMs: Long = 10 * 60_000L, private val most: Int = 8, private val nowMs: () -> Long = { kotlin.time.Clock.System.now().toEpochMilliseconds() }) {
    private class Kept(val key: String, val at: Long, val value: SeriesEpisodes)
    private val lock = Mutex()
    // Read from the page and written from a worker: each change puts a new map in place of the old.
    @kotlin.concurrent.Volatile private var kept: Map<String, Kept> = emptyMap()
    /** When each series was last watched, as the watch history said, and the series a card was shown for since the app started. */
    @kotlin.concurrent.Volatile private var watched: Map<String, LocalDate> = emptyMap()
    @kotlin.concurrent.Volatile private var greeted: Set<String> = emptySet()

    /** What is kept for [seriesId] under [key], without a question to Silo. */
    fun now(key: String, seriesId: String): SeriesEpisodes? = kept[seriesId]?.takeIf { it.key == key && nowMs() - it.at in 0 until keepMs }?.value

    /** The last reading of [seriesId], however old: enough to say which episode came before which. */
    fun last(seriesId: String): SeriesEpisodes? = kept[seriesId]?.value

    /** The series of episode [episodeId], among those read since the app started. */
    fun seriesOf(episodeId: String): SeriesEpisodes? = kept.values.firstOrNull { it.value.episode(episodeId) != null }?.value

    suspend fun get(catalog: Catalog, key: String, seriesId: String): SeriesEpisodes {
        now(key, seriesId)?.let { return it }
        return lock.withLock {
            now(key, seriesId) ?: EpisodeGrids.read(catalog, seriesId).also { read ->
                val next = LinkedHashMap(kept)
                next.remove(seriesId); next[seriesId] = Kept(key, nowMs(), read)
                while (next.size > most) next.remove(next.keys.first())
                kept = next
            }
        }
    }

    fun noteWatched(seriesId: String, day: LocalDate?) { watched = if (day != null) watched + (seriesId to day) else watched - seriesId }
    fun lastWatched(seriesId: String): LocalDate? = watched[seriesId]
    /** Marks [seriesId] as greeted: "Previously on" shows for a series once while the app runs. */
    fun greet(seriesId: String) { greeted = greeted + seriesId }
    fun greetedAlready(seriesId: String): Boolean = seriesId in greeted
    fun forget() { kept = emptyMap(); watched = emptyMap(); greeted = emptySet() }
}
