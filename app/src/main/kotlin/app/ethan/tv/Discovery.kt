package app.ethan.tv

import app.ethan.silo.BrowseQuery
import app.ethan.silo.Catalog
import app.ethan.silo.Item
import app.ethan.silo.discover.ListEngine
import app.ethan.silo.discover.ListGroup
import app.ethan.silo.discover.MOVIES
import app.ethan.silo.discover.Recommender
import app.ethan.silo.discover.SERIES
import app.ethan.silo.discover.Signals
import app.ethan.silo.discover.TitleList
import app.ethan.tv.ui.screens.matchesKind
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.coroutineScope

/**
 * The whole film and series library with the profile's taste: what the
 * Films, Series and Categories pages and every list draw on.
 */
class Discovery(val library: List<Item>, val taste: Recommender, private val collections: List<TitleList>) {
    private val cache = HashMap<String, List<TitleList>>()
    private val byId = library.associateBy { it.id }

    /** The library's own card for [item], or for an episode its series. */
    fun find(item: Item): Item? = byId[item.id] ?: item.seriesId?.let(byId::get)

    /** Every list for [kind], each ordered best first for this profile, Silo's collections included. */
    fun lists(kind: String): List<TitleList> = synchronized(cache) {
        cache.getOrPut(kind) {
            (ListEngine.build(library, kind, taste::rank) + collections.filter { it.kind == kind }).sortedBy { it.group.ordinal }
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
    )

    @kotlinx.serialization.Serializable
    data class SavedList(val id: String, val title: String, val kind: String, val items: List<Item>)

    companion object {
        /** Silo's largest page. */
        private const val PAGE = 200
        /** Guards only against a runaway server. */
        private const val PER_LIBRARY = 100_000

        /** Builds the lists and taste from a snapshot. Lists for each kind are built when first asked for. */
        fun from(s: Snapshot): Discovery = Discovery(
            s.library,
            Recommender(s.library, Signals(s.history, s.ratings)),
            s.collections.map { TitleList(it.id, it.title, ListGroup.Awards, it.kind, it.items) },
        )

        /** Downloads and builds on a background thread. [progress] receives the number of titles read so far. */
        suspend fun load(catalog: Catalog, progress: (Int) -> Unit = {}): Pair<Discovery, Snapshot> =
            kotlinx.coroutines.withContext(app.ethan.tv.ui.components.loaderDispatcher) {
                val snap = fetch(catalog, progress)
                from(snap) to snap
            }

        /**
         * Every film and series, 200 a page, each library in parallel. Pages skip Silo's exact
         * count, which costs the server a full scan on every page of a large library.
         */
        suspend fun fetch(catalog: Catalog, progress: (Int) -> Unit = {}): Snapshot = coroutineScope {
            val libs = catalog.libraries().filter { matchesKind(it.type, MOVIES) || matchesKind(it.type, SERIES) }
            // Silo shares one id across libraries, so a film in Movies, Movies - 4K and Remux 4K counts once.
            val seen = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
            // Four libraries at a time: enough to overlap the server's work, gentle on a TV stick.
            val gate = kotlinx.coroutines.sync.Semaphore(4)
            val items = libs.map { l ->
                async {
                    gate.withPermit {
                        val out = LinkedHashMap<String, Item>()
                        var cursor: String? = null
                        while (out.size < PER_LIBRARY) {
                            val page = catalog.browse(BrowseQuery(libraryId = l.id, sort = "-added_at", cursor = cursor, limit = PAGE, skipTotal = true))
                            var fresh = 0
                            page.items.forEach { if (out.putIfAbsent(it.id, it) == null) { fresh++; seen.add(it.id) } }
                            progress(seen.size)
                            cursor = page.page?.nextCursor
                            // A page with nothing new means the server is repeating itself: stop rather than loop.
                            if (page.page?.hasMore != true || cursor == null || fresh == 0) break
                        }
                        out.values.toList()
                    }
                }
            }
            val history = async { runCatching { catalog.history() }.getOrDefault(emptyList()) }
            val ratings = async { runCatching { catalog.myRatings() }.getOrDefault(emptyMap()) }
            val collections = async { runCatching { collections(catalog, libs.associate { it.id to if (matchesKind(it.type, MOVIES)) MOVIES else SERIES }) }.getOrDefault(emptyList()) }
            Snapshot(items.awaitAll().flatten().distinctBy { it.id }, history.await(), ratings.await(), collections.await())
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
