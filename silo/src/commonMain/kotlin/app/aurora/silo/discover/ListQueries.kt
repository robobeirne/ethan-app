package app.aurora.silo.discover

import app.aurora.silo.Item
import app.aurora.silo.QueryRule
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/** A list as a Silo catalog query: every rule in [all] holds, and one rule of each list in [any]. */
data class ListQuery(val all: List<QueryRule>, val any: List<List<QueryRule>> = emptyList())

/**
 * The Categories lists Silo can answer itself, so their sorts cover the whole server.
 * Lists built on keywords, runtime or critics' scores have no Silo field and stay on the TV.
 * Genre lists use the genre alone: Silo's grid holds every title of that genre.
 */
object ListQueries {
    private fun r(field: String, op: String, v: Any) = QueryRule(field, op, when (v) {
        is Boolean -> JsonPrimitive(v); is Number -> JsonPrimitive(v); else -> JsonPrimitive(v.toString())
    })
    private fun genres(vararg g: String) = g.map { r("genre", "is", it) }
    private fun countries(vararg c: String) = c.map { r("country", "is", it) }
    private fun langs(vararg l: String) = l.map { r("original_language", "is", it) }
    private fun years(a: Int, b: Int) = QueryRule("year", "between", JsonArray(listOf(JsonPrimitive(a), JsonPrimitive(b))))
    private fun anyOf(rules: List<QueryRule>) = ListQuery(emptyList(), listOf(rules))

    /** Titles in English, or with no language on record ("" or TMDB's "xx"): one of these holds. */
    /**
     * English-speaking countries of origin. A title with no language on record, or TMDB's "xx", counts as
     * English only when it comes from one of these: a foreign series with its language missing stayed in view.
     */
    val englishCountries: List<String> = listOf("US", "GB", "UK", "IE", "CA", "AU", "NZ")
    val englishGroup: List<QueryRule> = listOf(r("original_language", "is", "en"), r("original_language", "is", ""), r("original_language", "is", "xx"))
    /** The second half of the English rule: in English, or from an English-speaking country. */
    val englishOrigin: List<QueryRule> = listOf(r("original_language", "is", "en")) + englishCountries.map { r("country", "is", it) }
    /** Both groups must hold: an English title, or one with no language on record from an English-speaking country. */
    val englishGroups: List<List<QueryRule>> = listOf(englishGroup, englishOrigin)
    /** Titles in any other language: all of these hold. */
    val foreignRules: List<QueryRule> = listOf(r("original_language", "is_not", "en"), r("original_language", "is_not", ""), r("original_language", "is_not", "xx"))

    private val nordicCountries = countries("DK", "SE", "NO", "IS", "FI")
    private val crimeish = genres("Crime", "Mystery", "Thriller")

    private val fixed: Map<String, ListQuery> = mapOf(
        // Your library
        "unwatched" to ListQuery(listOf(r("watched", "is", false), r("in_progress", "is", false))),
        "started" to ListQuery(listOf(r("in_progress", "is", true))),
        "finished" to ListQuery(listOf(r("watched", "is", true))),
        "favourites" to ListQuery(listOf(r("favorited", "is", true))),
        "mylist" to ListQuery(listOf(r("in_watchlist", "is", true))),
        // Genres
        "action" to anyOf(genres("Action", "Action & Adventure")),
        "adventure" to anyOf(genres("Adventure")),
        "animation" to anyOf(genres("Animation")),
        "comedy" to anyOf(genres("Comedy")),
        "crime" to anyOf(genres("Crime")),
        "documentary" to anyOf(genres("Documentary")),
        "drama" to anyOf(genres("Drama")),
        "family" to anyOf(genres("Family")),
        "fantasy" to anyOf(genres("Fantasy", "Sci-Fi & Fantasy")),
        "history" to anyOf(genres("History")),
        "horror" to anyOf(genres("Horror")),
        "music" to anyOf(genres("Music")),
        "mystery" to anyOf(genres("Mystery")),
        "romance" to anyOf(genres("Romance")),
        "scifi" to anyOf(genres("Science Fiction", "Sci-Fi & Fantasy")),
        "thriller" to anyOf(genres("Thriller")),
        "war" to anyOf(genres("War", "War & Politics")),
        "western" to anyOf(genres("Western")),
        "reality" to anyOf(genres("Reality")),
        // Around the world
        "british" to anyOf(countries("GB")),
        "britishcrime" to ListQuery(countries("GB"), listOf(genres("Crime", "Thriller"))),
        "britishcomedy" to ListQuery(countries("GB") + genres("Comedy")),
        "britishdrama" to ListQuery(countries("GB") + genres("Drama")),
        "irish" to anyOf(countries("IE")),
        "nordicnoir" to ListQuery(emptyList(), listOf(nordicCountries, crimeish)),
        "nordic" to anyOf(nordicCountries),
        "korean" to anyOf(countries("KR") + langs("ko")),
        "japanese" to ListQuery(listOf(r("genre", "is_not", "Animation")), listOf(countries("JP") + langs("ja"))),
        "indian" to anyOf(countries("IN") + langs("hi", "ta", "te", "ml")),
        "french" to anyOf(countries("FR") + langs("fr")),
        "spanish" to anyOf(langs("es")),
        "german" to anyOf(countries("DE", "AT") + langs("de")),
        "italian" to anyOf(countries("IT") + langs("it")),
        "latam" to anyOf(countries("MX", "AR", "BR", "CO", "CL", "PE")),
        "chinese" to anyOf(countries("CN", "HK", "TW") + langs("zh", "cn")),
        "australian" to anyOf(countries("AU", "NZ")),
        "canadian" to anyOf(countries("CA")),
        "international" to ListQuery(foreignRules),
        // Critics and fans
        "imdb8" to ListQuery(listOf(r("rating_imdb", "gte", 8.0))),
        // Decades
        "classics" to ListQuery(listOf(r("year", "lt", 1970))),
        // Picture and sound
        "uhd" to ListQuery(listOf(r("resolution", "is", "4K"))),
        "hdr" to ListQuery(listOf(r("hdr", "is", true))),
        "dv" to ListQuery(listOf(r("dolby_vision", "is", true))),
        // Kids and family
        "kids" to anyOf(listOf("G", "U", "TV-Y", "TV-Y7", "TV-G").map { r("content_rating", "is", it) }),
    )

    /**
     * The query for list [id], or null when Silo has no field for it. Services and studios
     * ("brand-hbo") match every name the [library] files under that brand, as a network or a studio.
     */
    fun of(id: String, library: List<Item> = emptyList(), foreignApart: Boolean = true): ListQuery? {
        val q = plain(id, library) ?: return null
        // Outside the Foreign language lists, only English titles, as on the TV's own lists.
        return if (ListEngine.keepsForeign(id, foreignApart = foreignApart)) q else q.copy(any = q.any + englishGroups)
    }

    private fun plain(id: String, library: List<Item>): ListQuery? {
        fixed[id]?.let { return it }
        Regex("d(\\d{4})").matchEntire(id)?.let { val y = it.groupValues[1].toInt(); return ListQuery(listOf(years(y, y + 9))) }
        if (id.startsWith("lang-")) return ListQuery(langs(id.removePrefix("lang-")))
        if (id.startsWith("brand-")) {
            val slug = id.removePrefix("brand-")
            val names = library.asSequence().flatMap { it.networks + it.studios }.distinct()
                .filter { ListEngine.slug(brandOf(it)) == slug }.toList()
            if (names.isEmpty()) return null
            return anyOf(names.flatMap { listOf(r("network", "is", it), r("studio", "is", it)) })
        }
        return null
    }
}
