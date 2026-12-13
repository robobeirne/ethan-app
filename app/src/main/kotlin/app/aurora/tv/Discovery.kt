package app.aurora.tv

import app.aurora.silo.CatalogQuery
import app.aurora.silo.Catalog
import app.aurora.silo.Item
import app.aurora.silo.discover.ListEngine
import app.aurora.silo.discover.ListGroup
import app.aurora.silo.discover.MOVIES
import app.aurora.silo.discover.Recommender
import app.aurora.silo.discover.SERIES
import app.aurora.silo.discover.Signals
import app.aurora.silo.discover.TitleList
import app.aurora.silo.discover.isForeign
import app.aurora.tv.ui.screens.matchesKind
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * The newest films and series with the profile's taste: what recommendations
 * and the Films, Series and Categories lists draw on.
 */
class Discovery(
    val library: List<Item>,
    val taste: Recommender,
    private val collections: List<TitleList>,
    /** True when the server holds more than [PER_KIND] films or series and this copy holds only the newest. */
    val capped: Boolean = false,
) {
    private val cache = HashMap<String, List<TitleList>>()
    private val byId = library.associateBy { it.id }

    /** The library's own card for [item], or for an episode its series. */
    fun find(item: Item): Item? = byId[item.id] ?: item.seriesId?.let(byId::get)

    /** Every list for [kind], each ordered best first for this profile, Silo's collections included. */
    fun lists(kind: String): List<TitleList> = synchronized(cache) {
        val apart = foreignApart()
        cache.getOrPut("$kind|$apart") {
            val own = collections.filter { it.kind == kind }.map { c -> if (apart) c.copy(items = c.items.filter { !it.isForeign }) else c }.filter { it.items.size >= 3 }
            (ListEngine.build(library, kind, taste::rank, apart) + own).sortedBy { it.group.ordinal }
        }
    }

    fun list(kind: String, id: String): TitleList? = lists(kind).firstOrNull { it.id == id }

    fun titles(kind: String) = library.filter { if (kind == MOVIES) it.type == "movie" else it.isSeries }

    /** Everything [Discovery] is built from, as saved on the device between launches. */
    @kotlinx.serialization.Serializable
    data class Snapshot(
        val library: List<Item> = emptyList(),
        val history: List<Item> = emptyList(),
        val ratings: Map<String, Int> = emptyMap(),
        val collections: List<SavedList> = emptyList(),
        val capped: Boolean = false,
    )

    @kotlinx.serialization.Serializable
    data class SavedList(val id: String, val title: String, val kind: String, val items: List<Item>)

    companion object {
        /** True keeps foreign-language titles in their own category. Graph points this at the profile's setting. */
        @Volatile var foreignApart: () -> Boolean = { true }

        /**
         * Titles kept on the TV for each of films and series: Silo's newest, in two pages of 200.
         * Taste and lists draw on these. Every row, grid and category asks Silo instead, 200 at a time,
         * so the server's size never reaches the TV.
         */
        const val PER_KIND = 400
        private const val PAGE = 200

        /** Builds the lists and taste from a snapshot. Lists for each kind are built when first asked for. */
        fun from(s: Snapshot): Discovery = Discovery(
            s.library,
            Recommender(s.library, Signals(s.history, s.ratings)),
            s.collections.map { TitleList(it.id, it.title, ListGroup.Awards, it.kind, it.items) },
            s.capped,
        )

        /** Downloads and builds on a background thread. [progress] receives the number of titles read so far. */
        suspend fun load(catalog: Catalog, progress: (Int) -> Unit = {}): Pair<Discovery, Snapshot> =
            kotlinx.coroutines.withContext(app.aurora.tv.ui.components.loaderDispatcher) {
                val snap = fetch(catalog, progress = progress)
                from(snap) to snap
            }

        /**
         * What taste and lists draw on, without downloading the library:
         * the newest [perKind] films and series across the whole server, plus the 200 best-rated
         * titles in each of the profile's three favourite genres for each kind, so recommendations
         * reach back years. Then watch history, ratings and Silo's collections. Pages are 200,
         * skip Silo's exact count, and Silo's shared ids across libraries count once.
         */
        suspend fun fetch(catalog: Catalog, perKind: Int = PER_KIND, progress: (Int) -> Unit = {}): Snapshot = coroutineScope {
            val libs = catalog.libraries().filter { matchesKind(it.type, MOVIES) || matchesKind(it.type, SERIES) }
            val history = async { runCatching { catalog.history() }.getOrDefault(emptyList()) }
            val ratings = async { runCatching { catalog.myRatings() }.getOrDefault(emptyMap()) }
            val collections = async { runCatching { collections(catalog, libs.associate { it.id to if (matchesKind(it.type, MOVIES)) MOVIES else SERIES }) }.getOrDefault(emptyList()) }
            val kept = java.util.concurrent.ConcurrentHashMap<String, Item>()
            val order = java.util.concurrent.ConcurrentLinkedQueue<String>()
            fun keep(items: List<Item>) = items.forEach { if (kept.putIfAbsent(it.id, it) == null) order.add(it.id) }
            val newest = listOf("movie", "series").map { type ->
                async { pages(catalog, CatalogQuery(type = type, sort = "added_at", skipTotal = true), perKind) { keep(it); progress(kept.size) } }
            }.awaitAll()
            val seen = history.await()
            val rated = ratings.await()
            val best = listOf("movie", "series").flatMap { type ->
                favouriteGenres(seen, rated, kept, type).map { g ->
                    async { runCatching { pages(catalog, CatalogQuery(type = type, rules = listOf(app.aurora.silo.Rules.genre(g)), sort = "rating_imdb", skipTotal = true), PAGE) { keep(it); progress(kept.size) } } }
                }
            }
            best.awaitAll()
            Snapshot(order.mapNotNull(kept::get), seen, rated, collections.await(), newest.any { it })
        }

        /**
         * Reads [q] in pages of 200 until [max] titles, the end, or a page with nothing this query
         * has not already sent, which means the server is repeating itself. [take] keeps each page.
         * True when more titles remain.
         */
        private suspend fun pages(catalog: Catalog, q: CatalogQuery, max: Int, take: (List<Item>) -> Unit): Boolean {
            val own = HashSet<String>()
            var cursor: String? = null
            while (own.size < max) {
                // Every page asks for the same number. Silo signs a cursor over the page size, and Kids
                // mode drops titles from a page, so "what is still wanted" is no size to ask by.
                val page = try { catalog.query(q.copy(cursor = cursor, limit = PAGE)) } catch (e: app.aurora.silo.SiloException) {
                    // The server stopped taking the cursor part-way (what the viewer may see changed): keep what was read.
                    if (cursor != null && e.isStaleCursor) return true
                    throw e
                }
                val fresh = page.items.count { own.add(it.id) }
                take(page.items)
                cursor = page.page?.nextCursor
                if (page.page?.hasMore != true || cursor == null || fresh == 0) return false
            }
            return true
        }

        /**
         * The profile's three favourite genres for films ("movie") or series, from what they
         * watched and rated well. Episodes count for their series. Silo rates 1 to 10: 7 and up counts double, 3 and under against.
         */
        fun favouriteGenres(history: List<Item>, ratings: Map<String, Int>, known: Map<String, Item>, type: String, n: Int = 3): List<String> {
            val score = HashMap<String, Double>()
            fun genresOf(id: String?, fallback: Item?): List<String> = (id?.let(known::get) ?: fallback)?.genres.orEmpty()
            for (h in history) {
                val series = h.seriesId != null || h.isSeries
                if (series != (type == "series")) continue
                genresOf(h.seriesId ?: h.id, h.takeIf { h.seriesId == null }).forEach { score.merge(it, 1.0, Double::plus) }
            }
            for ((id, stars) in ratings) {
                val item = known[id] ?: continue
                if (item.isSeries != (type == "series")) continue
                val w = when { stars >= 7 -> 2.0; stars <= 3 -> -2.0; else -> 0.5 }
                item.genres.forEach { score.merge(it, w, Double::plus) }
            }
            return score.entries.filter { it.value > 0 }.sortedByDescending { it.value }.take(n).map { it.key }
        }

        private suspend fun collections(catalog: Catalog, kindOf: Map<String, String>): List<SavedList> = coroutineScope {
            val cards = catalog.serverCollections().libraries.filter { it.libraryId in kindOf }
                .flatMap { l -> l.collections.map { it to kindOf.getValue(l.libraryId) } }.distinctBy { it.first.id }.take(20)
            cards.map { (c, kind) ->
                async {
                    runCatching { SavedList("col-${c.id}", c.title, kind, catalog.collectionItems(c.id, 60)) }.getOrNull()
                }
            }.awaitAll().filterNotNull().filter { it.items.size >= 3 }
        }
    }
}
