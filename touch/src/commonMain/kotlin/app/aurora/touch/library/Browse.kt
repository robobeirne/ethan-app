package app.aurora.touch.library

import app.aurora.silo.CatalogQuery
import app.aurora.silo.Item
import app.aurora.silo.QueryRule
import app.aurora.silo.Rules
import app.aurora.silo.ScoreRule
import app.aurora.silo.ScoreRules
import app.aurora.silo.ScoreSource
import app.aurora.silo.scoreSortOf
import app.aurora.silo.discover.KidsShelf
import app.aurora.silo.discover.ListQueries
import app.aurora.silo.discover.MOVIES
import app.aurora.silo.discover.MicroGenres
import app.aurora.silo.discover.Networks
import app.aurora.silo.discover.Studios
import kotlinx.serialization.Serializable

/** Rows asked for at a time on a grid. */
const val GRID_PAGE = 100

/** The International section's grids: every title not in English. */
const val INTERNATIONAL = "international:all"

/**
 * Everything a grid of titles can filter and sort by, as the TV keeps it. [preset] names a
 * Netflix-style category, a network, a studio or a Kids shelf.
 */
@Serializable
data class BrowseFilter(
    val type: String? = null,
    val genre: String? = null,
    val decade: Int? = null,
    val country: String? = null,
    val language: String? = null,
    val minImdb: Double? = null,
    /** all, unwatched, inprogress, watched */
    val watched: String = "all",
    val sort: String = "added_at",
    val title: String? = null,
    val libraryId: String? = null,
    val preset: String? = null,
    val maxImdb: Double? = null,
    /** True runs the sort the other way: lowest, oldest or Z first. */
    val flip: Boolean = false,
    /** Score rules joined by "and" and "or", as [ScoreRules] saves them. They stand in place of the IMDb range. */
    val scores: String? = null,
) {
    /** How many filters are on, for the Filters button. */
    val activeCount: Int get() = listOfNotNull(genre, decade, country, language, minImdb ?: maxImdb, scores).size + if (watched != "all") 1 else 0

    /** The score rules, or the IMDb range as one of them. */
    fun scoreRules(): ScoreRules = when {
        scores != null -> ScoreRules.of(scores)
        minImdb == null && maxImdb == null -> ScoreRules()
        else -> ScoreRules().and(ScoreRule(ScoreSource.Imdb, minImdb?.times(10), maxImdb?.times(10)))
    }
    fun withRules(r: ScoreRules) = copy(minImdb = null, maxImdb = null, scores = r.save())

    fun rules(): List<QueryRule> = buildList {
        preset?.let { MicroGenres.find(it) }?.let { addAll(it.all) }
        if (preset == INTERNATIONAL) addAll(ListQueries.foreignRules)
        genre?.let { add(Rules.genre(it)) }
        decade?.let { add(Rules.years(it, it + 9)) }
        country?.let { add(Rules.country(it)) }
        language?.takeIf { it != EVERY_LANGUAGE }?.let { add(Rules.language(it)) }
        when {
            minImdb != null && maxImdb != null -> add(Rules.imdbBetween(minImdb, maxImdb))
            minImdb != null -> add(Rules.imdbAtLeast(minImdb))
            maxImdb != null -> add(Rules.imdbBelow(maxImdb))
        }
        when (watched) {
            "unwatched" -> add(Rules.watched(false))
            "watched" -> add(Rules.watched(true))
            "inprogress" -> add(Rules.inProgress(true))
        }
    }

    /**
     * The filter as a Silo query. With [foreignApart], a filter that names no language or country
     * holds English titles only; one that does holds what it names. A network's or studio's grid
     * holds every title it made, in any language.
     */
    fun toQuery(foreignApart: Boolean = false): CatalogQuery = ask(foreignApart)

    /** Whether a grid that keeps foreign titles apart holds English ones alone under this filter. The page then says so. */
    val englishAlone: Boolean get() = ask(true).anyOf.containsAll(ListQueries.englishGroups)

    private fun ask(foreignApart: Boolean): CatalogQuery {
        val kids = KidsShelf.parse(preset)
        val rules = rules() + kids?.rules(type).orEmpty()
        val network = Networks.anyOf(preset) ?: Studios.anyOf(preset)
        val any = preset?.let { MicroGenres.find(it) }?.any.orEmpty() + listOfNotNull(network) + kids?.anyOf().orEmpty()
        val namesPlace = language == EVERY_LANGUAGE || network != null || kids?.branded == true || (rules + any.flatten()).any { it.field == "original_language" || it.field == "country" }
        return CatalogQuery(
            type = type ?: "video", rules = rules, sort = sort, desc = sortDescending(sort) != flip, limit = GRID_PAGE, libraryId = libraryId,
            anyOf = any + if (foreignApart && !namesPlace) ListQueries.englishGroups else emptyList(),
            kidsShelf = kids != null, scores = ScoreRules.of(scores), scoreSort = scoreSortOf(sort),
        )
    }
}

/** The language filter's "All languages": English and foreign titles in one list. */
const val EVERY_LANGUAGE = "all"

/** A to Z and Shortest first run upwards, every other sort newest or highest first. */
fun sortDescending(field: String) = field !in setOf("title", "runtime")

/** Adds "English, or no language on record" when foreign-language titles live apart. */
fun CatalogQuery.englishOnly(on: Boolean = true): CatalogQuery = if (on) copy(anyOf = anyOf + ListQueries.englishGroups) else this

/** Sorts for the All Films and All Series grids, as the TV names them. */
fun gridSorts(kind: String): List<Pair<String, String>> = if (kind == MOVIES) listOf(
    "added_at" to "Added to server",
    "release_date" to "Release date",
    "title" to "A to Z",
    "rating_imdb" to "IMDb score",
    "rating_tmdb" to "TMDB score",
    "rating_rt_critic" to "Tomatometer",
    "runtime" to "Running time",
) else listOf(
    "last_air_date" to "Episode aired",
    "latest_episode_added" to "Episode added to server",
    "added_at" to "Series added to server",
    "release_date" to "Premiere date",
    "title" to "A to Z",
    "rating_imdb" to "IMDb score",
    "rating_tmdb" to "TMDB score",
)

/** Sorts any grid offers. */
val SORTS = listOf(
    "added_at" to "Added to server", "release_date" to "Release date", "title" to "A to Z",
    "rating_imdb" to "IMDb score", "rating_tmdb" to "TMDB score", "rating_rt_critic" to "Critics score",
    "runtime" to "Running time",
)

/** IMDb ranges a grid's filter offers, as (min, max, label). */
val SCORE_RANGES: List<Triple<Double?, Double?, String>> = listOf(
    Triple(null, null, "Any score"), Triple(8.0, null, "8 and up"), Triple(7.0, null, "7 and up"), Triple(6.0, null, "6 and up"),
    Triple(7.0, 8.0, "7 to 8"), Triple(6.0, 7.0, "6 to 7"), Triple(null, 6.0, "Under 6"),
)

/** "movie" for Films, "series" for Series: the type Silo files titles under. */
fun typeOf(kind: String) = if (kind == MOVIES) "movie" else "series"

fun matchesKind(type: String, kind: String): Boolean = when (kind) {
    MOVIES -> type.contains("movie", true) || type.contains("film", true)
    else -> type.contains("series", true) || type.contains("show", true) || type.contains("tv", true)
}

/** The line under a poster on a grid: the score or date the sort is about. */
fun gridCaption(item: Item, sort: String): String? = when (sort) {
    "rating_imdb" -> item.ratingImdb?.let { "$it IMDb" }
    "rating_tmdb" -> item.ratingTmdb?.let { "${kotlin.math.round(it * 10) / 10.0} TMDB" }
    "rating_rt_critic" -> item.ratingRtCritic?.let { "$it%" }
    "release_date" -> (item.releaseDate ?: item.firstAirDate)?.let(::shortDate)
    "added_at" -> item.addedAt?.let { "Added " + shortDate(it) }
    "runtime" -> item.runtime?.let { "$it min" }
    else -> null
}

/** "4 Mar", or "4 Mar 2019" outside this year. */
fun shortDate(iso: String, thisYear: Int = app.aurora.silo.today().year): String {
    val d = iso.take(10).split('-')
    if (d.size != 3) return iso
    val month = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec").getOrNull((d[1].toIntOrNull() ?: 0) - 1) ?: return iso
    return "${d[2].toIntOrNull() ?: d[2]} $month" + if (d[0] != thisYear.toString()) " ${d[0]}" else ""
}
