package app.aurora.silo.discover

import app.aurora.silo.Catalog
import app.aurora.silo.CatalogQuery
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.silo.QueryRule
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

/**
 * A streaming service or a channel as a place of its own: everything it made that this server holds,
 * films and series together. [networks] and [studios] are the server's own spellings, which a query
 * must match to the letter. [series] is how many series it has here, where Silo said.
 */
@Serializable
data class Provider(val name: String, val tint: Long, val networks: List<String>, val studios: List<String>, val series: Int? = null) {
    val hasSeries: Boolean get() = networks.isNotEmpty()
    val hasFilms: Boolean get() = studios.isNotEmpty()
    /** The filter presets behind "All series" and "All films". */
    val seriesPreset: String get() = Networks.preset(networks)
    val filmsPreset: String get() = Studios.preset(studios)

    /** One line of text: a row on Home is drawn from it at once, before the server has answered. */
    fun save(): String = listOf(name, tint.toString(16), networks.joinToString(IN), studios.joinToString(IN), series?.toString().orEmpty()).joinToString(BETWEEN)

    companion object {
        private const val BETWEEN = "\u001f"
        private const val IN = "\u001e"
        fun of(saved: String): Provider? {
            val p = saved.split(BETWEEN).takeIf { it.size == 5 } ?: return null
            fun list(s: String) = s.split(IN).filter { it.isNotEmpty() }
            return Provider(p[0], p[1].toLongOrNull(16) ?: return null, list(p[2]), list(p[3]), p[4].toIntOrNull()).takeIf { it.name.isNotEmpty() && (it.hasSeries || it.hasFilms) }
        }
    }
}

object Providers {
    /** Tiles in the row on Home. */
    const val ROW = 14
    private const val LINE = "\u001d"

    /** The studios that belong to the house a service comes from: a Disney film is at home on Disney+. By their names in [Studios]. */
    private val house = mapOf(
        "Disney+" to setOf("Disney", "Pixar", "Marvel Studios", "Marvel", "Lucasfilm", "20th Century"),
        "HBO" to setOf("Warner Bros.", "DC Studios", "DC"),
        "Paramount+" to setOf("Paramount"),
        "Peacock" to setOf("Universal", "DreamWorks Animation", "Illumination"),
        "Apple TV" to setOf("Apple"),
    )

    /** Services come first in the row. HBO is a channel in the table of networks and a service to everyone who watches it. */
    private fun service(b: NetworkBrand) = b.shelf == NetworkShelf.Streaming || b.name == "HBO"

    /**
     * The services and channels this server holds something of. [networks] are its series' networks, [studios] the
     * names of every company its films carry. Names the app knows come alone: a page needs a colour and a name people recognise.
     */
    fun of(networks: List<NetworkTile>, studios: Collection<String>): List<Provider> {
        val held = networks.associateBy { it.name }
        val own = HashMap<String, MutableList<String>>()
        val kin = HashMap<String, MutableList<String>>()
        for (s in studios.map { it.trim() }.filter { it.isNotEmpty() }.distinct()) {
            Networks.brand(s)?.let { own.getOrPut(it.name) { mutableListOf() } += s }
            val maker = Studios.brand(s)?.name ?: continue
            house.forEach { (service, makers) -> if (maker in makers) kin.getOrPut(service) { mutableListOf() } += s }
        }
        val known = Networks.brands.mapNotNull { b ->
            val tile = held[b.name]
            if (tile == null && own[b.name] == null) return@mapNotNull null
            Provider(b.name, b.tint, tile?.names.orEmpty(), (own[b.name].orEmpty() + kin[b.name].orEmpty()).distinct().sorted(), tile?.count) to service(b)
        }.sortedWith(compareBy({ !it.second }, { -(it.first.series ?: 0) })).map { it.first }
        // A server of nothing but channels the app has never heard of still has a row, in colours of the app's choosing.
        return known.ifEmpty { networks.map { Provider(it.name, it.tint, it.names, emptyList(), it.count) } }
    }

    /** What the row on Home shows: services first, then the channels with most here. */
    suspend fun read(catalog: Catalog): List<Provider> = coroutineScope {
        val films = async { catalog.facets("movie").studios }
        val counts = async { runCatching { catalog.facetValues("network", "series", 100) }.getOrDefault(emptyList()).associate { it.value to it.count } }
        val names = catalog.facets("series").networks
        of(Networks.group(names, counts.await()), films.await()).take(ROW)
    }

    fun save(all: List<Provider>): String = all.joinToString(LINE) { it.save() }
    fun kept(saved: String): List<Provider> = saved.split(LINE).mapNotNull(Provider::of)
}

private const val WHOLE = 100
private const val LONG = 30
/** A row shorter than this looks like a leftover. */
private const val LEAST = 5
private const val GENRES = 8

/**
 * The rows of [p]'s page, in the order such services use: what you are in the middle of, what is new, the ten best,
 * then genres. [begun] is what this profile is watching, from Home. With [apart] titles in other languages keep to a
 * row of their own at the foot, as in the rest of the app. Fails only when the server answered nothing at all.
 */
suspend fun Catalog.providerRows(p: Provider, begun: List<Item> = emptyList(), apart: Boolean = false): List<HomeSection> = coroutineScope {
    var trouble: Exception? = null
    val english = if (apart) ListQueries.englishGroups else emptyList()
    fun ask(films: Boolean, sort: String, limit: Int, rules: List<QueryRule> = emptyList(), groups: List<List<QueryRule>> = english): Deferred<List<Item>?> = async {
        val made = if (films) p.studios.map { QueryRule("studio", "is", JsonPrimitive(it)) } else p.networks.map { QueryRule("network", "is", JsonPrimitive(it)) }
        if (made.isEmpty()) return@async emptyList()
        try { query(CatalogQuery(type = if (films) "movie" else "series", rules = rules, anyOf = listOf(made) + groups, sort = sort, limit = limit, skipTotal = true)).items }
        catch (e: CancellationException) { throw e } catch (e: Exception) { trouble = e; null }
    }
    val bestSeries = ask(false, "rating_imdb", WHOLE); val bestFilms = ask(true, "rating_imdb", WHOLE)
    val newSeries = ask(false, "added_at", LONG); val newFilms = ask(true, "added_at", LONG)
    val episodes = ask(false, "latest_episode_added", LONG)
    val other = ListQueries.foreignRules
    val abroad = if (apart) listOf(ask(false, "rating_imdb", LONG, other, emptyList()), ask(true, "rating_imdb", LONG, other, emptyList())) else emptyList()

    val answers = listOf(bestSeries, bestFilms, newSeries, newFilms, episodes).map { it.await() }
    if (answers.all { it.isNullOrEmpty() }) trouble?.let { throw it }
    val (series, films, freshSeries, freshFilms, aired) = answers.map { it.orEmpty() }
    val foreign = abroad.flatMap { it.await().orEmpty() }.sortedByDescending { it.ratingImdb ?: 0.0 }
    val best = (series + films).sortedByDescending { it.ratingImdb ?: 0.0 }
    val fresh = if ((freshSeries + freshFilms).all { it.addedAt == null }) inTurn(freshSeries, freshFilms) else (freshSeries + freshFilms).sortedByDescending { it.addedAt.orEmpty() }
    val all = (best + fresh + foreign).distinctBy { it.id }
    val mine = all.mapTo(HashSet()) { it.id }

    fun row(id: String, title: String, type: String, items: List<Item>, least: Int = LEAST) = if (items.size < least) null else HomeSection("provider-$id", title, type, items = items.take(LONG))
    val genres = all.flatMap { i -> i.genres.map { it to i } }.groupBy({ it.first }, { it.second }).entries.filter { it.value.size >= LEAST }.sortedByDescending { it.value.size }.take(GENRES)
    listOfNotNull(
        row("begun", "Continue watching", "continue_watching", begun.filter { it.detailTarget in mine || it.id in mine }.distinctBy { it.detailTarget }, 1),
        row("new", "New on your server", "recently_added", fresh, 1),
        // A library of nine has no ten best: every title would wear a number.
        row("top", "Top 10 by IMDb score", "top_10", best.filter { it.ratingImdb != null }.take(10), 10),
        row("episodes", "New episodes", "latest_episode_added", aired),
        row("series", "Series", "rating_imdb", series).takeIf { films.size >= LEAST },
        row("films", "Films", "rating_imdb", films).takeIf { series.size >= LEAST },
    ) + genres.mapNotNull { (g, items) -> row("genre-$g", g, "genre", items.sortedByDescending { it.ratingImdb ?: 0.0 }) } +
        listOfNotNull(row("abroad", "In other languages", "rating_imdb", foreign, 1))
}

/** The title a provider's page opens on: the best of what is new, and one with a wide picture. */
fun providerLead(rows: List<HomeSection>): Item? {
    val new = rows.firstOrNull { it.id == "provider-new" }?.items.orEmpty().take(12)
    return new.filter { it.backdropUrl != null }.maxByOrNull { it.ratingImdb ?: 0.0 } ?: rows.flatMap { it.items }.firstOrNull { it.backdropUrl != null } ?: new.firstOrNull()
}

/** One of each in turn. */
private fun <T> inTurn(a: List<T>, b: List<T>): List<T> = (0 until maxOf(a.size, b.size)).flatMap { listOfNotNull(a.getOrNull(it), b.getOrNull(it)) }
