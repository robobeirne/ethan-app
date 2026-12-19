package app.aurora.silo.discover

import app.aurora.silo.QueryRule
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/**
 * A narrow category in the style of Netflix's hidden genres ("Action comedies",
 * "Korean TV", "Classic westerns"), defined as a Silo catalog query so it covers
 * the whole server, however big. [all] must all hold; each list in [any] needs
 * one of its rules to hold. [genres] are the genre names the query relies on:
 * a category whose genre the server never uses is left out.
 */
data class MicroGenre(
    val id: String,
    val title: String,
    val kind: String,
    val all: List<QueryRule>,
    val any: List<List<QueryRule>> = emptyList(),
    val genres: List<String> = emptyList(),
    /** The sort its grid opens on, as Silo's field, best first. Null leaves the grid's own. */
    val sort: String? = null,
)

data class MicroSection(val title: String, val items: List<MicroGenre>)

/** The catalogue, grouped as Netflix groups its codes. Genre names are TMDB's, which Silo uses. */
object MicroGenres {
    private fun genre(n: String) = QueryRule("genre", "is", JsonPrimitive(n))
    private fun notGenre(n: String) = QueryRule("genre", "is_not", JsonPrimitive(n))
    private fun lang(c: String) = QueryRule("original_language", "is", JsonPrimitive(c))
    private val foreign = QueryRule("original_language", "is_not", JsonPrimitive("en"))
    private fun country(c: String) = QueryRule("country", "is", JsonPrimitive(c))
    private fun before(y: Int) = QueryRule("year", "lt", JsonPrimitive(y))
    private fun years(a: Int, b: Int) = QueryRule("year", "between", JsonArray(listOf(JsonPrimitive(a), JsonPrimitive(b))))
    private fun title(word: String) = QueryRule("show_title", "contains", JsonPrimitive(word))
    private fun studio(s: String) = QueryRule("studio", "is", JsonPrimitive(s))
    private fun rating(r: String) = QueryRule("content_rating", "is", JsonPrimitive(r))
    private val acclaimed = QueryRule("rating_imdb", "gte", JsonPrimitive(7.5))

    private class Builder(val kind: String, val prefix: String, val sort: String? = null, val always: List<QueryRule> = emptyList()) {
        val out = mutableListOf<MicroGenre>()
        /** A category from genre names plus any further rules. */
        fun g(title: String, vararg genres: String, extra: List<QueryRule> = emptyList(), any: List<List<QueryRule>> = emptyList()) {
            val id = prefix + "-" + title.lowercase().filter(Char::isLetterOrDigit)
            out += MicroGenre(id, title, kind, genres.map { QueryRule("genre", "is", JsonPrimitive(it)) } + always + extra, any, genres.toList(), sort)
        }
    }

    private fun section(title: String, kind: String, sort: String? = null, always: List<QueryRule> = emptyList(), block: Builder.() -> Unit) =
        MicroSection(title, Builder(kind, (if (kind == MOVIES) "m-" else "s-") + title.lowercase().filter(Char::isLetterOrDigit), sort, always).apply(block).out)

    private fun critics(min: Int) = QueryRule("rating_rt_critic", "gte", JsonPrimitive(min))
    private fun imdb(min: Double) = QueryRule("rating_imdb", "gte", JsonPrimitive(min))
    private fun since(y: Int) = QueryRule("year", "gte", JsonPrimitive(y))

    /** The name of the row that holds the best-of lists, the same for films and series. */
    const val BEST = "The best of all time"
    /**
     * The floors of a best-of list, from the scores Silo holds for every title. Films: critics and viewers
     * must both rate it, so a film ten critics liked and nobody watched stays out. The grid opens with the
     * critics' favourite first. Series: IMDb alone, since few series carry a Tomatometer. No one else's
     * ranking is copied: the order is your server's own scores.
     */
    const val FILM_CRITICS = 85
    const val FILM_IMDB = 7.2
    const val TOP_FILM_CRITICS = 90
    const val TOP_FILM_IMDB = 7.6
    const val SERIES_IMDB = 8.0
    const val TOP_SERIES_IMDB = 8.5

    private val asian = listOf("ja", "ko", "zh", "cn", "th", "hi", "ta", "te", "id", "vi").map(::lang)
    private val nordic = listOf("sv", "da", "no", "nb", "fi", "is").map(::lang)
    private val latin = listOf("MX", "AR", "BR", "CO", "CL", "PE").map(::country)
    private val middleEast = listOf("ar", "fa", "he", "tr").map(::lang)
    private val african = listOf("NG", "ZA", "EG", "KE", "SN", "GH", "MA").map(::country)
    private val disney = listOf("Walt Disney Pictures", "Walt Disney Animation Studios", "Pixar", "Disney").map(::studio)
    private val superhero = listOf("Marvel Studios", "Marvel Entertainment", "DC Studios", "DC Entertainment", "DC Comics", "DC Films").map(::studio)
    private val littleOnes = listOf("G", "U", "TV-Y", "TV-G", "0").map(::rating)
    private val olderKids = listOf("PG", "TV-Y7", "TV-PG", "6", "7").map(::rating)
    private val grownUp = listOf("R", "NC-17", "TV-MA", "18", "15", "16").map(::rating)

    val sections: List<MicroSection> = listOf(
        section(BEST, MOVIES, sort = "rating_rt_critic", always = listOf(critics(FILM_CRITICS), imdb(FILM_IMDB))) {
            g("Best Films of All Time", extra = listOf(critics(TOP_FILM_CRITICS), imdb(TOP_FILM_IMDB)))
            g("Best Comedies", "Comedy")
            g("Best Action Films", "Action")
            g("Best Dramas", "Drama")
            g("Best Thrillers", "Thriller")
            g("Best Crime Films", "Crime")
            g("Best Sci-Fi Films", "Science Fiction")
            g("Best Horror Films", "Horror")
            g("Best Romances", "Romance")
            g("Best Animated Films", "Animation")
            g("Best Family Films", "Family")
            g("Best Adventures", "Adventure")
            g("Best Fantasy Films", "Fantasy")
            g("Best Mysteries", "Mystery")
            g("Best War Films", "War")
            g("Best Westerns", "Western")
            g("Best Musicals and Music Films", "Music")
            g("Best Documentaries", "Documentary")
            g("Best Foreign-Language Films", extra = listOf(foreign))
            g("Best Classics", extra = listOf(before(1970)))
            g("Best of This Century", extra = listOf(since(2000)))
        },
        section(BEST, SERIES, sort = "rating_imdb", always = listOf(imdb(SERIES_IMDB))) {
            g("Best Series of All Time", extra = listOf(imdb(TOP_SERIES_IMDB)))
            g("Best Comedies", "Comedy")
            g("Best Dramas", "Drama")
            g("Best Crime Series", "Crime")
            g("Best Sci-Fi and Fantasy", "Sci-Fi & Fantasy")
            g("Best Action and Adventure", "Action & Adventure")
            g("Best Mysteries", "Mystery")
            g("Best Animated Series", "Animation")
            g("Best Documentaries", "Documentary")
            g("Best Family Series", "Family")
            g("Best Reality", "Reality")
            g("Best Foreign-Language Series", extra = listOf(foreign))
            g("Best Classic TV", extra = listOf(before(2000)))
            g("Best of This Century", extra = listOf(since(2000)))
        },
        section("Action and adventure", MOVIES) {
            g("Action comedies", "Action", "Comedy")
            g("Action thrillers", "Action", "Thriller")
            g("Action sci-fi and fantasy", "Action", any = listOf(listOf(genre("Science Fiction"), genre("Fantasy"))))
            g("Crime action", "Action", "Crime")
            g("Military action", "Action", "War")
            g("Adventures", "Adventure")
            g("Asian action", "Action", any = listOf(asian))
            g("Foreign action", "Action", extra = listOf(foreign))
            g("Comic book and superhero films", any = listOf(superhero))
            g("Classic action and adventure", "Action", extra = listOf(before(1980)))
            g("Westerns", "Western")
        },
        section("Anime", MOVIES) {
            g("Anime features", "Animation", extra = listOf(lang("ja")))
            g("Anime action", "Animation", "Action", extra = listOf(lang("ja")))
            g("Anime comedies", "Animation", "Comedy", extra = listOf(lang("ja")))
            g("Anime dramas", "Animation", "Drama", extra = listOf(lang("ja")))
            g("Anime fantasy", "Animation", "Fantasy", extra = listOf(lang("ja")))
            g("Anime sci-fi", "Animation", "Science Fiction", extra = listOf(lang("ja")))
            g("Anime horror", "Animation", "Horror", extra = listOf(lang("ja")))
            g("Adult animation", "Animation", extra = listOf(notGenre("Family")), any = listOf(grownUp))
        },
        section("Children and family", MOVIES) {
            g("Family features", "Family")
            g("Disney", any = listOf(disney))
            g("Animated family films", "Animation", "Family")
            g("For the little ones", "Family", any = listOf(littleOnes))
            g("For ages 5 to 10", "Family", any = listOf(olderKids))
            g("Family adventures", "Family", "Adventure")
            g("Family comedies", "Family", "Comedy")
        },
        section("Christmas", MOVIES) {
            g("Christmas films", extra = listOf(title("Christmas")))
            g("Family Christmas films", "Family", extra = listOf(title("Christmas")))
            g("Christmas comedies", "Comedy", extra = listOf(title("Christmas")))
            g("Romantic Christmas films", "Romance", extra = listOf(title("Christmas")))
            g("Animated Christmas films", "Animation", extra = listOf(title("Christmas")))
        },
        section("Classic films", MOVIES) {
            g("Classic comedies", "Comedy", extra = listOf(before(1980)))
            g("Classic dramas", "Drama", extra = listOf(before(1980)))
            g("Classic romance", "Romance", extra = listOf(before(1980)))
            g("Classic thrillers", "Thriller", extra = listOf(before(1980)))
            g("Classic war films", "War", extra = listOf(before(1980)))
            g("Classic westerns", "Western", extra = listOf(before(1980)))
            g("Classic sci-fi and fantasy", extra = listOf(before(1980)), any = listOf(listOf(genre("Science Fiction"), genre("Fantasy"))))
            g("Classic horror", "Horror", extra = listOf(before(1980)))
            g("Classic musicals", "Music", extra = listOf(before(1980)))
            g("Film noir", "Crime", extra = listOf(years(1940, 1959)))
            g("Silent films", extra = listOf(before(1930)))
        },
        section("Comedies", MOVIES) {
            g("Romantic comedies", "Comedy", "Romance")
            g("Dark comedies", "Comedy", "Crime")
            g("Horror comedies", "Comedy", "Horror")
            g("Musical comedies", "Comedy", "Music")
            g("Sci-fi comedies", "Comedy", "Science Fiction")
            g("Foreign comedies", "Comedy", extra = listOf(foreign))
            g("Acclaimed comedies", "Comedy", extra = listOf(acclaimed))
        },
        section("Documentaries", MOVIES) {
            g("Crime documentaries", "Documentary", "Crime")
            g("Historical documentaries", "Documentary", "History")
            g("Music and concert documentaries", "Documentary", "Music")
            g("Military documentaries", "Documentary", "War")
            g("Foreign documentaries", "Documentary", extra = listOf(foreign))
            g("Acclaimed documentaries", "Documentary", extra = listOf(acclaimed))
        },
        section("Dramas", MOVIES) {
            g("Crime dramas", "Drama", "Crime")
            g("Romantic dramas", "Drama", "Romance")
            g("War dramas", "Drama", "War")
            g("Dramas based on real life", "Drama", "History")
            g("Family dramas", "Drama", "Family")
            g("Foreign dramas", "Drama", extra = listOf(foreign))
            g("Acclaimed dramas", "Drama", extra = listOf(acclaimed))
        },
        section("Films from around the world", MOVIES) {
            g("British films", extra = listOf(country("GB")))
            g("Irish films", extra = listOf(country("IE")))
            g("French films", extra = listOf(lang("fr")))
            g("German films", extra = listOf(lang("de")))
            g("Italian films", extra = listOf(lang("it")))
            g("Spanish films", extra = listOf(lang("es"), country("ES")))
            g("Scandinavian films", any = listOf(nordic))
            g("Dutch films", extra = listOf(lang("nl")))
            g("Russian films", extra = listOf(lang("ru")))
            g("Turkish films", extra = listOf(lang("tr")))
            g("Indian films", extra = listOf(country("IN")))
            g("Japanese films", extra = listOf(lang("ja")))
            g("Korean films", extra = listOf(lang("ko")))
            g("Chinese films", any = listOf(listOf(lang("zh"), lang("cn"))))
            g("Thai films", extra = listOf(lang("th")))
            g("Latin American films", any = listOf(latin))
            g("Middle Eastern films", any = listOf(middleEast))
            g("African films", any = listOf(african))
            g("Australian films", extra = listOf(country("AU")))
            g("New Zealand films", extra = listOf(country("NZ")))
        },
        section("Horror", MOVIES) {
            g("Supernatural horror", "Horror", "Fantasy")
            g("Sci-fi horror", "Horror", "Science Fiction")
            g("Horror mysteries", "Horror", "Mystery")
            g("Horror thrillers", "Horror", "Thriller")
            g("Foreign horror", "Horror", extra = listOf(foreign))
            g("Asian horror", "Horror", any = listOf(asian))
        },
        section("Romance", MOVIES) {
            g("Romantic comedies", "Romance", "Comedy")
            g("Romantic dramas", "Romance", "Drama")
            g("Foreign romance", "Romance", extra = listOf(foreign))
            g("Romantic fantasy", "Romance", "Fantasy")
            g("Acclaimed romance", "Romance", extra = listOf(acclaimed))
        },
        section("Sci-fi and fantasy", MOVIES) {
            g("Fantasy films", "Fantasy")
            g("Sci-fi adventures", "Science Fiction", "Adventure")
            g("Sci-fi dramas", "Science Fiction", "Drama")
            g("Sci-fi thrillers", "Science Fiction", "Thriller")
            g("Foreign sci-fi and fantasy", extra = listOf(foreign), any = listOf(listOf(genre("Science Fiction"), genre("Fantasy"))))
            g("Acclaimed sci-fi", "Science Fiction", extra = listOf(acclaimed))
        },
        section("Thrillers", MOVIES) {
            g("Crime thrillers", "Thriller", "Crime")
            g("Mysteries", "Mystery")
            g("Mystery thrillers", "Thriller", "Mystery")
            g("War thrillers", "Thriller", "War")
            g("Foreign thrillers", "Thriller", extra = listOf(foreign))
            g("Asian thrillers", "Thriller", any = listOf(asian))
            g("Acclaimed thrillers", "Thriller", extra = listOf(acclaimed))
        },
        section("Music", MOVIES) {
            g("Music films", "Music")
            g("Musical dramas", "Music", "Drama")
            g("Animated musicals", "Music", "Animation")
        },
        section("TV by type", SERIES) {
            g("TV dramas", "Drama")
            g("TV comedies", "Comedy")
            g("Crime TV", "Crime")
            g("TV mysteries", "Mystery")
            g("TV action and adventure", "Action & Adventure")
            g("TV sci-fi and fantasy", "Sci-Fi & Fantasy")
            g("Military and political TV", "War & Politics")
            g("TV documentaries", "Documentary")
            g("Reality TV", "Reality")
            g("Westerns", "Western")
            g("Classic TV", extra = listOf(before(1990)))
            g("Acclaimed TV", extra = listOf(acclaimed))
        },
        section("Kids and animation", SERIES) {
            g("Kids' TV", "Kids")
            g("TV cartoons", "Animation", "Kids")
            g("Family TV", "Family")
            g("Anime series", "Animation", extra = listOf(lang("ja")))
            g("Anime action", "Animation", "Action & Adventure", extra = listOf(lang("ja")))
            g("Anime comedies", "Animation", "Comedy", extra = listOf(lang("ja")))
            g("Adult animation", "Animation", extra = listOf(notGenre("Kids"), notGenre("Family")))
        },
        section("TV from around the world", SERIES) {
            g("British TV", extra = listOf(country("GB")))
            g("Korean TV", extra = listOf(lang("ko")))
            g("Japanese TV", extra = listOf(lang("ja")))
            g("Spanish TV", extra = listOf(lang("es")))
            g("French TV", extra = listOf(lang("fr")))
            g("German TV", extra = listOf(lang("de")))
            g("Scandinavian TV", any = listOf(nordic))
            g("Indian TV", extra = listOf(country("IN")))
            g("Turkish TV", extra = listOf(lang("tr")))
            g("Foreign crime TV", "Crime", extra = listOf(foreign))
        },
    )

    private val byId: Map<String, MicroGenre> = sections.flatMap { it.items }.associateBy { it.id }

    fun find(id: String): MicroGenre? = byId[id]

    /**
     * The sections for [kind] with only the categories this server can fill: each named genre
     * must be one Silo knows. [knownGenres] empty means unknown, and keeps everything.
     */
    fun available(kind: String, knownGenres: List<String>): List<MicroSection> {
        val known = knownGenres.map { it.lowercase() }.toSet()
        return sections.filter { it.items.firstOrNull()?.kind == kind }
            .map { s -> s.copy(items = s.items.filter { m -> known.isEmpty() || m.genres.all { it.lowercase() in known } }) }
            .filter { it.items.isNotEmpty() }
    }
}
