package app.aurora.tv

import app.aurora.silo.CatalogQuery
import app.aurora.silo.Facets
import app.aurora.silo.Item
import app.aurora.silo.discover.KidsPreset
import app.aurora.silo.discover.KidsShelf
import app.aurora.silo.discover.KidsTile
import app.aurora.silo.discover.MOVIES
import app.aurora.silo.discover.SERIES
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

/**
 * What the Kids section knows about the films or the series on one server. [base] is the
 * question every Kids grid starts from. [genres], [ratings] and [languages] are the server's own spellings.
 * [tiles] are the makers with at least one title, and [samples] their best titles by maker name.
 */
class KidsMakers(
    val base: KidsPreset = KidsPreset(),
    val genres: List<String> = emptyList(),
    val ratings: List<String> = emptyList(),
    val tiles: List<KidsTile> = emptyList(),
    val samples: Map<String, List<Item>> = emptyMap(),
    /** The languages the server names for this half, as codes: "ja", "fr". */
    val languages: List<String> = emptyList(),
)

/**
 * The makers behind the server's children's titles: Disney, Pixar, Nickelodeon and the rest.
 * Silo names every studio and channel it holds, so a maker is found without reading the
 * library. Each is then asked for its best titles: a maker with none gets no tile.
 */
class KidsBook(private val graph: Graph) {
    private val kept = HashMap<String, Triple<String, Long, KidsMakers>>()

    /** Tests set this to stand in for a server with many makers, by "movie" and "series". */
    var standIn: Map<String, KidsMakers>? = null

    suspend fun makers(type: String): KidsMakers {
        standIn?.get(type)?.let { return it }
        val key = "${graph.demo}|${graph.store.profile?.id}|${graph.kids}|${graph.settings.kidsLevel}"
        synchronized(kept) { kept[type] }?.takeIf { it.first == key && System.currentTimeMillis() - it.second < KEEP_MS }?.let { return it.third }
        val catalog = graph.catalog
        val films = type == "movie"
        val made = coroutineScope {
            val demo = graph.demo
            val otherType = if (films) "series" else "movie"
            val own = async { runCatching { if (demo) graph.demoCatalog.kidsFacets(type) else catalog.facets(type) }.getOrDefault(Facets()) }
            val other = async { runCatching { if (demo) graph.demoCatalog.kidsFacets(otherType) else catalog.facets(otherType) }.getOrDefault(Facets()) }
            // The library in memory names makers the table does not. A first launch does not wait long for it.
            // The demo keeps its family shelf out of that library, so the shelf is asked for by name.
            val held = async {
                if (demo) runCatching { catalog.query(CatalogQuery(type = type, limit = 500, skipTotal = true, kidsShelf = true)).items }.getOrDefault(emptyList())
                else withTimeoutOrNull(HELD_WAIT_MS) { runCatching { graph.discovery().titles(if (films) MOVIES else SERIES) }.getOrNull() }.orEmpty()
            }
            val f = own.await()
            val o = other.await()
            val base = KidsPreset(KidsShelf.genres(f.genres + o.genres), KidsShelf.banned((if (films) o else f).networks))
            val gate = Semaphore(PROBES)
            val known = KidsShelf.tiles(f.studios, if (films) emptyList() else f.networks).map { t ->
                async { gate.withPermit { t to runCatching { catalog.query(sample(type, base.of(t))).items.take(SAMPLE) }.getOrDefault(emptyList()) } }
            }.awaitAll().filter { it.second.isNotEmpty() }
            val library = held.await()
            val extra = KidsShelf.others(library).filter { e -> known.none { it.first.name == e.name } }
            val extraSamples = extra.associate { t ->
                t.name to library.filter { i -> KidsShelf.holds(i) && (i.studios.any { it.trim() in t.studios } || (!films && i.networks.any { it.trim() in t.networks })) }
                    .sortedByDescending { it.ratingImdb ?: 0.0 }.take(SAMPLE)
            }
            KidsMakers(base, f.genres, f.contentRatings, known.map { it.first } + extra, known.associate { it.first.name to it.second } + extraSamples, f.originalLanguages)
        }
        // A server that did not answer is asked again next time.
        if (made.genres.isNotEmpty() || made.tiles.isNotEmpty()) synchronized(kept) { kept[type] = Triple(key, System.currentTimeMillis(), made) }
        return made
    }

    fun forget() = synchronized(kept) { kept.clear() }

    companion object {
        private const val KEEP_MS = 10 * 60_000L
        private const val HELD_WAIT_MS = 3_000L
        private const val PROBES = 5
        /** Titles asked of each maker: enough for its row on the page. */
        const val SAMPLE = 14

        /** A maker's best titles: the first of its grid, highest score first. */
        fun sample(type: String, preset: KidsPreset) = CatalogQuery(
            type = type, rules = preset.rules(type), anyOf = preset.anyOf(), sort = "rating_imdb", desc = true,
            limit = SAMPLE, skipTotal = true, kidsShelf = true,
        )
    }
}
