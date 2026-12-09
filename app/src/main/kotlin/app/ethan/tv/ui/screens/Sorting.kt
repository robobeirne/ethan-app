package app.ethan.tv.ui.screens

import androidx.compose.runtime.Composable
import app.ethan.silo.CatalogQuery
import app.ethan.tv.LocalGraph
import app.ethan.tv.ui.components.Load
import app.ethan.tv.ui.components.rememberLoader

/** Sorts by a score. Each is offered only when the server holds that score for its titles. */
val SCORE_SORTS = setOf("rating_imdb", "rating_tmdb", "rating_rt_critic", "rating_rt_audience")

/** What a sort's two directions are called, its usual one first: "Highest first" and "Lowest first". */
fun directionLabels(sort: String): Pair<String, String> = when (sort) {
    "title" -> "A to Z" to "Z to A"
    "runtime" -> "Shortest first" to "Longest first"
    in SCORE_SORTS -> "Highest first" to "Lowest first"
    "random" -> "Shuffled" to "Shuffled"
    else -> "Newest first" to "Oldest first"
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
object ScoreProbe { val known = java.util.concurrent.ConcurrentHashMap<String, Set<String>>() }

/** [sorts] without the score sorts [available] lacks. While the check runs, IMDb and TMDB stay and the rarer scores wait. */
fun <T> withScores(sorts: List<Pair<String, T>>, available: Set<String>?): List<Pair<String, T>> =
    sorts.filter { it.first !in SCORE_SORTS || (available?.contains(it.first) ?: (it.first in COMMON_SCORES)) }

/** Scores most servers hold: TMDB's comes with every title Silo matches, IMDb's with a ratings source. */
private val COMMON_SCORES = setOf("rating_imdb", "rating_tmdb")

/** A chosen sort chip says which way it runs: "IMDb score, highest first", "Z to A". */
fun sortChipLabel(sort: String, label: String, flip: Boolean): String {
    val (usual, other) = directionLabels(sort)
    return when (sort) {
        "random" -> label
        "title", "runtime" -> if (flip) other else usual
        else -> "$label, ${(if (flip) other else usual).lowercase()}"
    }
}
