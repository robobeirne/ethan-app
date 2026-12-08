package app.ethan.tv

import app.ethan.silo.CatalogQuery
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
        val capped: Boolean = false,
    )

    @kotlinx.serialization.Serializable
    data class SavedList(val id: String, val title: String, val kind: String, val items: List<Item>)

    companion object {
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
            kotlinx.coroutines.withContext(app.ethan.tv.ui.components.loaderDispatcher) {
                val snap = fetch(catalog, progress = progress)
                from(snap) to snap
            }

        /**
         * The newest [perKind] films and the newest [perKind] series across the whole server, 200 a page,
         * plus watch history, ratings and Silo's collections. Silo shares one id across libraries,
         * so a film in Movies and Movies - 4K counts once. Pages skip Silo's exact count.
         */
        suspend fun fetch(catalog: Catalog, perKind: Int = PER_KIND, progress: (Int) -> Unit = {}): Snapshot = coroutineScope {
            val libs = catalog.libraries().filter { matchesKind(it.type, MOVIES) || matchesKind(it.type, SERIES) }
            val history = async { runCatching { catalog.history() }.getOrDefault(emptyList()) }
            val ratings = async { runCatching { catalog.myRatings() }.getOrDefault(emptyMap()) }
            val collections = async { runCatching { collections(catalog, libs.associate { it.id to if (matchesKind(it.type, MOVIES)) MOVIES else SERIES }) }.getOrDefault(emptyList()) }
            val read = java.util.concurrent.atomic.AtomicInteger()
            val kinds = listOf("movie", "series").map { type ->
                async {
                    val kept = LinkedHashMap<String, Item>()
                    var cursor: String? = null
                    var more = true
                    while (more && kept.size < perKind) {
                        val page = catalog.query(CatalogQuery(type = type, sort = "added_at", cursor = cursor, limit = minOf(PAGE, perKind - kept.size), skipTotal = true))
                        val fresh = page.items.count { kept.putIfAbsent(it.id, it) == null }
                        progress(read.addAndGet(fresh))
                        cursor = page.page?.nextCursor
                        // A page with nothing new means the server is repeating itself: stop.
                        more = page.page?.hasMore == true && cursor != null && fresh > 0
                    }
                    kept.values.toList() to more
                }
            }.awaitAll()
            Snapshot(kinds.flatMap { it.first }.distinctBy { it.id }, history.await(), ratings.await(), collections.await(), kinds.any { it.second })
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
