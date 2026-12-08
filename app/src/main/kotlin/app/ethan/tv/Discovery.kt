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

    companion object {
        /** Every title of each library, paged 200 at a time. The cap only guards against a runaway server. */
        private const val PER_LIBRARY = 100_000

        /** Loads and ranks on a background thread, then builds both kinds' lists so pages open instantly. */
        suspend fun load(catalog: Catalog): Discovery = kotlinx.coroutines.withContext(app.ethan.tv.ui.components.loaderDispatcher) { loadHere(catalog) }
            .also { d -> kotlinx.coroutines.withContext(app.ethan.tv.ui.components.loaderDispatcher) { d.lists(MOVIES); d.lists(SERIES) } }

        private suspend fun loadHere(catalog: Catalog): Discovery = coroutineScope {
            val libs = catalog.libraries().filter { matchesKind(it.type, MOVIES) || matchesKind(it.type, SERIES) }
            val items = libs.map { l -> async { catalog.browse(BrowseQuery(libraryId = l.id, sort = "-added_at", limit = PER_LIBRARY)).items } }
            val history = async { runCatching { catalog.history() }.getOrDefault(emptyList()) }
            val ratings = async { runCatching { catalog.myRatings() }.getOrDefault(emptyMap()) }
            val collections = async { runCatching { collections(catalog, libs.associate { it.id to if (matchesKind(it.type, MOVIES)) MOVIES else SERIES }) }.getOrDefault(emptyList()) }
            val library = items.awaitAll().flatten().distinctBy { it.id }
            Discovery(library, Recommender(library, Signals(history.await(), ratings.await())), collections.await())
        }

        private suspend fun collections(catalog: Catalog, kindOf: Map<String, String>): List<TitleList> = coroutineScope {
            val cards = catalog.serverCollections().libraries.filter { it.libraryId in kindOf }
                .flatMap { l -> l.collections.map { it to kindOf.getValue(l.libraryId) } }.distinctBy { it.first.id }.take(20)
            cards.map { (c, kind) ->
                async {
                    runCatching { TitleList("col-${c.id}", c.title, ListGroup.Awards, kind, catalog.collectionItems(c.id, 60)) }.getOrNull()
                }
            }.awaitAll().filterNotNull().filter { it.items.size >= 3 }
        }
    }
}
