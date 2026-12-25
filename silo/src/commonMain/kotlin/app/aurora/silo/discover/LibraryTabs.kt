package app.aurora.silo.discover

import app.aurora.silo.Item
import app.aurora.silo.QueryRule
import kotlinx.serialization.json.JsonPrimitive

/**
 * The strip of tabs across the top of Films and Series. Home keeps the rows. Continue,
 * Upcoming, For you, Best of, Unwatched, My List and All open in place under the strip,
 * so one press moves between them. Genres opens a list; the rest open their own pages.
 */
object LibraryTabs {
    /** What a tab does when chosen. */
    enum class Opens { Rows, InPlace, List, Page }

    data class Tab(val id: String, val label: String, val opens: Opens)

    const val HOME = "home"
    const val CONTINUE = "continue"
    const val UPCOMING = "upcoming"
    const val FOR_YOU = "foryou"
    const val BEST = "best"
    const val UNWATCHED = "unwatched"
    const val MY_LIST = "mylist"
    const val ALL = "all"
    const val GENRES = "genres"
    const val NETWORKS = "networks"
    const val STUDIOS = "studios"
    const val DIRECTORS = "directors"
    const val ACTORS = "actors"
    const val BEST_PICTURE = "bestpicture"
    const val CATEGORIES = "categories"

    const val SAGAS = "sagas"

    /**
     * The tabs for [kind] (movies or series), as the household asked for them in 0.47: Home, All,
     * Continue, For you, Best of, then Sagas on Films and Networks on Series. Genres, decades,
     * studios and directors live on the Home tab as strips of tiles. Kids mode has no Sagas tab.
     */
    fun of(kind: String, kids: Boolean): List<Tab> {
        val films = kind == MOVIES
        return buildList {
            add(Tab(HOME, "Featured", Opens.Rows))
            add(Tab(ALL, "All", Opens.InPlace))
            add(Tab(CONTINUE, "Continue", Opens.InPlace))
            add(Tab(FOR_YOU, "For you", Opens.InPlace))
            add(Tab(BEST, "Best of", Opens.InPlace))
            if (films && !kids) add(Tab(SAGAS, "Sagas", Opens.Page))
            if (!films) add(Tab(NETWORKS, "Networks", Opens.Page))
        }
    }

    /**
     * The server question behind an in-place grid: its rules, the sort it opens on, and whether
     * foreign-language titles stay out. Continue and My List keep every title: you chose them.
     */
    data class Ask(val rules: List<QueryRule>, val sort: String, val desc: Boolean = true, val englishOnly: Boolean = true)

    private fun r(field: String, op: String, v: Any) = QueryRule(field, op, when (v) {
        is Boolean -> JsonPrimitive(v); is Number -> JsonPrimitive(v); else -> JsonPrimitive(v.toString())
    })

    /**
     * Silo records progress on episodes, not on the series, so "in progress" never matches a series.
     * A series counts as started once an episode is finished: Silo dates the series by that play.
     */
    const val EVER = "2000-01-01T00:00:00Z"

    /** The server query for in-place tab [id], or null for tabs the TV fills itself (Upcoming, For you, All). */
    fun ask(kind: String, id: String): Ask? {
        val films = kind == MOVIES
        return when (id) {
            CONTINUE -> if (films) Ask(listOf(r("in_progress", "is", true), r("watched", "is", false)), "progress", englishOnly = false)
                else Ask(listOf(r("watched", "is", false), r("last_watched", "gte", EVER)), "date_viewed", englishOnly = false)
            // Silo filters on IMDb only: critics' and TMDB scores sort, they never filter. A critics'
            // rule made the server answer with nothing, and Best of said no scores were held (0.47).
            BEST -> Ask(listOf(r("rating_imdb", "gte", if (films) MicroGenres.FILM_IMDB else MicroGenres.SERIES_IMDB)), "rating_imdb")
            UNWATCHED -> Ask(listOf(r("watched", "is", false)) + if (films) listOf(r("in_progress", "is", false)) else emptyList(), "added_at")
            MY_LIST -> Ask(listOf(r("in_watchlist", "is", true)), "added_at", englishOnly = false)
            else -> null
        }
    }

    /**
     * Best of when the IMDb question comes back empty: the server holds no IMDb scores, or an admin
     * hides them. TMDB scores are asked for instead, from 7.0 for films and 7.5 for series.
     */
    fun bestByTmdb(kind: String): Ask = Ask(listOf(r("rating_tmdb", "gte", if (kind == MOVIES) 7.0 else 7.5)), "rating_tmdb")

    /** What an empty in-place tab says, as a heading and a line. */
    fun empty(kind: String, id: String): Pair<String, String> {
        val word = if (kind == MOVIES) "films" else "series"
        return when (id) {
            CONTINUE -> "Nothing started" to if (kind == MOVIES) "Films you stop part way show here." else "Series you have watched an episode of, and not finished, show here."
            UPCOMING -> "Nothing coming up" to "No new episodes or releases in the next 30 days."
            FOR_YOU -> "No picks yet" to "Watch or rate a few $word and picks for you fill this tab."
            BEST -> "No scores yet" to "Silo holds no IMDb or TMDB scores for these $word yet."
            UNWATCHED -> "You have seen them all" to "Every one of your $word is watched."
            MY_LIST -> "Your list is empty" to "Hold OK on a title, or press My List on its page, to save it."
            else -> "Nothing here" to "Silo returned no $word."
        }
    }

    /** A calendar event belongs to the Series tab when it is an episode, to Films otherwise. */
    fun eventFits(kind: String, seriesId: String?): Boolean = (seriesId != null) == (kind != MOVIES)

    /**
     * The green count on a series poster: episodes not yet watched, for every series not finished,
     * started or not, as Jellyfin shows it. Null on films, finished series and when Silo gives no count.
     */
    fun unwatchedCount(item: Item): Int? {
        if (!item.isSeries || item.played) return null
        val n = item.userState?.unplayedCount ?: item.userData?.unplayedCount ?: return null
        return n.takeIf { it > 0 }
    }
}

