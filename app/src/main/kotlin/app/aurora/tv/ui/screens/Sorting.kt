package app.aurora.tv.ui.screens

import androidx.compose.runtime.Composable
import app.aurora.silo.CatalogQuery
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.rememberLoader

/** Sorts by a score. Each is offered only when the server holds that score for its titles. */
val SCORE_SORTS = setOf("rating_imdb", "rating_tmdb", "rating_rt_critic", "rating_rt_audience")

/** What a sort's two directions are called, its usual one first: "Highest first" and "Lowest first". */
fun directionLabels(sort: String): Pair<String, String> = when (sort) {
    "title" -> "A to Z" to "Z to A"
    "runtime" -> "Shortest first" to "Longest first"
    in SCORE_SORTS -> "Highest first" to "Lowest first"
    "random" -> "Shuffled" to "Shuffled"
    else -> if (app.aurora.silo.scoreSortOf(sort) != null) "Highest first" to "Lowest first" else "Newest first" to "Oldest first"
}

/** True when [sort] runs downwards, after [flip] turns it round. */
fun sortDescending(sort: String, flip: Boolean) = sortDescending(sort) != flip

/**
 * The score sorts Silo can fill for [type] ("movie", "series" or null for both): one
 * single-title query each, sorted by that score. A server without Tomatometer data sorts every
 * title the same, falling back to A to Z, so the sort would only mislead. Null while checking.
 */
@Composable
fun rememberScoreSorts(type: String?): Set<String>? {
    val graph = LocalGraph.current
    val key = "$type|${graph.demo}|${graph.store.server}"
    val probe = rememberLoader("scores" to key) {
        ScoreProbe.known[key] ?: SCORE_SORTS.filter { field ->
            // Most of the top 40 must carry the score: three rated titles out of 3,000 would
            // still leave the rest in A to Z order under a "Tomatometer" chip.
            val top = runCatching { graph.catalog.query(CatalogQuery(type = type, sort = field, desc = true, limit = 40, skipTotal = true)).items }.getOrDefault(emptyList())
            val scored = top.count {
                when (field) {
                    "rating_imdb" -> it.ratingImdb != null
                    "rating_tmdb" -> it.ratingTmdb != null
                    "rating_rt_critic" -> it.ratingRtCritic != null
                    else -> it.ratingRtAudience != null
                }
            }
            top.isNotEmpty() && scored * 4 >= top.size * 3
        }.toSet().also { ScoreProbe.known[key] = it }
    }
    return (probe.load as? Load.Ready)?.value
}

/** Score checks, once per server and type for the session. */
object ScoreProbe {
    val known = java.util.concurrent.ConcurrentHashMap<String, Set<String>>()
    val coverage = java.util.concurrent.ConcurrentHashMap<String, ScoreCoverage>()
    fun clear() { known.clear(); coverage.clear() }
}

/**
 * How many titles of one kind carry each score. A score filter leaves out every title without
 * the score, so a server where 300 films in 4,000 have an IMDb score answers "IMDb 7 and up"
 * from those 300 alone. The filter page says so, and offers the scores the server does hold.
 */
data class ScoreCoverage(val total: Int, val with: Map<String, Int>) {
    fun of(field: String): Int = with[field] ?: 0
    fun none(field: String): Boolean = of(field) == 0
    /** At least nine titles in ten carry [field]: a filter on it speaks for the whole library. */
    fun full(field: String): Boolean = total > 0 && of(field) * 10 >= total * 9
    /** "IMDb scores: 312 of 4,100 films." Null when nearly every title has one. */
    fun note(field: String, type: String?): String? {
        if (full(field)) return null
        val kind = when (type) { "movie" -> "films"; "series" -> "series"; else -> "titles" }
        val name = scoreName(field)
        // Where another score covers the library, point at it: a thin IMDb score beside a full TMDB one.
        val other = "rating_tmdb".takeIf { it != field && full(it) }?.let { " ${scoreName(it)} scores cover them all." }.orEmpty()
        return if (none(field)) "Your server holds no $name scores for these $kind, so this filter finds nothing.$other"
        else "$name scores: ${"%,d".format(of(field))} of ${"%,d".format(total)} $kind. The rest have no $name score and are left out.$other"
    }
}

/** A score as people name it: "IMDb", "Tomatometer". */
fun scoreName(field: String): String = when (field) {
    "rating_imdb" -> "IMDb"
    "rating_tmdb" -> "TMDB"
    "rating_rt_critic" -> "Tomatometer"
    else -> "Audience"
}

/**
 * Counts the titles of [type] with each score: one count for the kind, one per score. Null when
 * the server gives no totals. Rules on a score match only titles which have it, so "at least 0"
 * counts them.
 */
suspend fun scoreCoverage(catalog: app.aurora.silo.Catalog, type: String?): ScoreCoverage? {
    val kind = type ?: "video"
    val total = runCatching { catalog.query(CatalogQuery(type = kind, limit = 1)).total }.getOrNull() ?: return null
    val with = SCORE_SORTS.associateWith { field ->
        runCatching { catalog.query(CatalogQuery(type = kind, limit = 1, rules = listOf(app.aurora.silo.Rules.scoreRange(field, 0.0, null)!!))).total }.getOrNull() ?: return null
    }
    return ScoreCoverage(total, with)
}

/** [scoreCoverage] for [type], counted once per server for the session. Null while counting, or with no totals. */
@Composable
fun rememberScoreCoverage(type: String?): ScoreCoverage? {
    val graph = LocalGraph.current
    val key = "$type|${graph.demo}|${graph.store.server}"
    val probe = rememberLoader("coverage" to key) { ScoreProbe.coverage[key] ?: scoreCoverage(graph.catalog, type)?.also { ScoreProbe.coverage[key] = it } }
    return (probe.load as? Load.Ready)?.value
}

/** [sorts] without the score sorts [available] lacks. While the check runs, IMDb and TMDB stay and the rarer scores wait. */
fun <T> withScores(sorts: List<Pair<String, T>>, available: Set<String>?): List<Pair<String, T>> =
    sorts.filter { it.first !in SCORE_SORTS || (available?.contains(it.first) ?: (it.first in COMMON_SCORES)) }

/** Scores most servers hold: TMDB's comes with every title Silo matches, IMDb's with a ratings source. */
private val COMMON_SCORES = setOf("rating_imdb", "rating_tmdb")

/** A chosen sort chip says which way it runs: "IMDb score, highest first", "Z to A". */
/** The name of a sort on its chip: "Title" for the A to Z sort, whose two directions are A to Z and Z to A. */
fun sortName(sort: String, sorts: List<Pair<String, String>>): String = if (sort == "title") "Title" else sorts.firstOrNull { it.first == sort }?.second.orEmpty()

fun sortChipLabel(sort: String, label: String, flip: Boolean): String {
    val (usual, other) = directionLabels(sort)
    return when (sort) {
        "random" -> label
        "title", "runtime" -> if (flip) other else usual
        else -> "$label, ${(if (flip) other else usual).lowercase()}"
    }
}
