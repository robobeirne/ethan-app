package app.aurora.touch.library

import app.aurora.silo.Catalog
import app.aurora.silo.CatalogQuery
import app.aurora.silo.Item
import app.aurora.silo.SiloException
import app.aurora.silo.discover.ListEngine
import app.aurora.silo.discover.ListGroup
import app.aurora.silo.discover.MOVIES
import app.aurora.silo.discover.Recommender
import app.aurora.silo.discover.SERIES
import app.aurora.silo.discover.Signals
import app.aurora.silo.discover.TitleList
import app.aurora.silo.discover.isForeign
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The newest films and series with the profile's taste, as the TV builds it: what For you,
 * Categories and the Films and Series rows draw on. Built from [PER_KIND] titles of each kind,
 * so a big server never reaches the phone whole.
 */
class Discovery(
    val library: List<Item>,
    val taste: Recommender,
    private val collections: List<TitleList>,
    private val foreignApart: Boolean = true,
) {
    private val cache = HashMap<String, List<TitleList>>()

    /** Every list for [kind], each ordered best first for this profile, Silo's collections included. */
    fun lists(kind: String): List<TitleList> = cache.getOrPut(kind) {
        val own = collections.filter { it.kind == kind }
            .map { c -> if (foreignApart) c.copy(items = c.items.filter { !it.isForeign }) else c }.filter { it.items.size >= 3 }
        (ListEngine.build(library, kind, taste::rank, foreignApart) + own).sortedBy { it.group.ordinal }
    }

    fun list(kind: String, id: String): TitleList? = lists(kind).firstOrNull { it.id == id }

    fun titles(kind: String) = library.filter { if (kind == MOVIES) it.type == "movie" else it.isSeries }

    companion object {
        const val PER_KIND = 400
        private const val PAGE = 200

        /**
         * Reads the newest [perKind] films and series, the best of the profile's three favourite
         * genres, the watch history, ratings and Silo's collections, then builds lists and taste.
         */
        suspend fun load(catalog: Catalog, foreignApart: Boolean = true, perKind: Int = PER_KIND): Discovery = withContext(Dispatchers.Default) {
            coroutineScope {
                val libs = runCatching { catalog.libraries() }.getOrDefault(emptyList()).filter { matchesKind(it.type, MOVIES) || matchesKind(it.type, SERIES) }
                val history = async { runCatching { catalog.history() }.getOrDefault(emptyList()) }
                val ratings = async { runCatching { catalog.myRatings() }.getOrDefault(emptyMap()) }
                val collections = async { runCatching { collections(catalog, libs.associate { it.id to if (matchesKind(it.type, MOVIES)) MOVIES else SERIES }) }.getOrDefault(emptyList()) }
                val newest = listOf("movie", "series").map { type ->
                    async { pages(catalog, CatalogQuery(type = type, sort = "added_at", skipTotal = true), perKind) }
                }.awaitAll()
                val kept = LinkedHashMap<String, Item>()
                newest.flatten().forEach { kept.getOrPut(it.id) { it } }
                val seen = history.await()
                val rated = ratings.await()
                val best = listOf("movie", "series").flatMap { type ->
                    favouriteGenres(seen, rated, kept, type).map { g ->
                        async { runCatching { pages(catalog, CatalogQuery(type = type, rules = listOf(app.aurora.silo.Rules.genre(g)), sort = "rating_imdb", skipTotal = true), PAGE) }.getOrDefault(emptyList()) }
                    }
                }.awaitAll()
                best.flatten().forEach { kept.getOrPut(it.id) { it } }
                val library = kept.values.toList()
                Discovery(library, Recommender(library, Signals(seen, rated)), collections.await(), foreignApart)
            }
        }

        /** Reads [q] in pages of 200 until [max] titles, the end, or a page that repeats what came before. */
        private suspend fun pages(catalog: Catalog, q: CatalogQuery, max: Int): List<Item> {
            val out = ArrayList<Item>()
            val own = HashSet<String>()
            var cursor: String? = null
            while (own.size < max) {
                val page = try { catalog.query(q.copy(cursor = cursor, limit = PAGE)) } catch (e: SiloException) {
                    if (cursor != null && e.isStaleCursor) return out
                    throw e
                }
                val fresh = page.items.count { own.add(it.id) }
                out += page.items
                cursor = page.page?.nextCursor
                if (page.page?.hasMore != true || cursor == null || fresh == 0) break
            }
            return out
        }

        /** The profile's three favourite genres for films ("movie") or series, from what they watched and rated. */
        fun favouriteGenres(history: List<Item>, ratings: Map<String, Int>, known: Map<String, Item>, type: String, n: Int = 3): List<String> {
            val score = HashMap<String, Double>()
            fun genresOf(id: String?, fallback: Item?): List<String> = (id?.let(known::get) ?: fallback)?.genres.orEmpty()
            for (h in history) {
                val series = h.seriesId != null || h.isSeries
                if (series != (type == "series")) continue
                genresOf(h.seriesId ?: h.id, h.takeIf { h.seriesId == null }).forEach { score[it] = (score[it] ?: 0.0) + 1.0 }
            }
            for ((id, stars) in ratings) {
                val item = known[id] ?: continue
                if (item.isSeries != (type == "series")) continue
                val w = when { stars >= 7 -> 2.0; stars <= 3 -> -2.0; else -> 0.5 }
                item.genres.forEach { score[it] = (score[it] ?: 0.0) + w }
            }
            return score.entries.filter { it.value > 0 }.sortedByDescending { it.value }.take(n).map { it.key }
        }

        private suspend fun collections(catalog: Catalog, kindOf: Map<String, String>): List<TitleList> = coroutineScope {
            val cards = catalog.serverCollections().libraries.filter { it.libraryId in kindOf }
                .flatMap { l -> l.collections.map { it to kindOf.getValue(l.libraryId) } }.distinctBy { it.first.id }.take(20)
            cards.map { (c, kind) ->
                async { runCatching { TitleList("col-${c.id}", c.title, ListGroup.Awards, kind, catalog.collectionItems(c.id, 60)) }.getOrNull() }
            }.awaitAll().filterNotNull().filter { it.items.size >= 3 }
        }
    }
}

/**
 * What the library pages read once and share for ten minutes: Discovery, the networks and
 * studios, and the saga, director and actor roads. A new profile or the demo starts afresh.
 */
object Books {
    private class Kept(val key: String, val at: Long, val value: Any)
    private val kept = HashMap<String, Kept>()
    // One lock for each name: a read may need another name (the ways read the networks), never its own.
    private val locks = HashMap<String, Mutex>()
    private const val KEEP_MS = 10 * 60_000L

    /** The clock the books count by. */
    var clock: () -> Long = { kotlin.time.Clock.System.now().toEpochMilliseconds() }

    @Suppress("UNCHECKED_CAST")
    fun <T> now(name: String, key: String): T? = kept[name]?.takeIf { it.key == key && clock() - it.at < KEEP_MS }?.value as T?

    /** The value under [name] for [key], read with [read] when missing or old. One read at a time. */
    suspend fun <T : Any> get(name: String, key: String, read: suspend () -> T): T {
        now<T>(name, key)?.let { return it }
        return locks.getOrPut(name) { Mutex() }.withLock {
            now<T>(name, key) ?: read().also { kept[name] = Kept(key, clock(), it) }
        }
    }

    fun forget() = kept.clear()
}
