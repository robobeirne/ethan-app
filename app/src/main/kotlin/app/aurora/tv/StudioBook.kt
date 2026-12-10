package app.aurora.tv

import app.aurora.silo.CatalogQuery
import app.aurora.silo.discover.MOVIES
import app.aurora.silo.discover.NetworkShelf
import app.aurora.silo.discover.NetworkTile
import app.aurora.silo.discover.Studios
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Every studio the server holds films from, as tiles. Silo names the companies for the whole
 * server and counts the biggest. A studio that goes by several company names, or one Silo did
 * not count, is counted with one small question of its own, so a film made by two Warner
 * companies is one film on the Warner tile.
 */
class StudioBook(private val graph: Graph) {
    private var kept: Triple<String, Long, List<NetworkTile>>? = null

    /** Tests set this to stand in for a server with many studios. */
    var standIn: List<NetworkTile>? = null

    suspend fun tiles(): List<NetworkTile> {
        standIn?.let { return it }
        val key = "${graph.demo}|${graph.store.profile?.id}"
        kept?.takeIf { it.first == key && System.currentTimeMillis() - it.second < KEEP_MS }?.let { return it.third }
        val names = runCatching { graph.catalog.facets("movie").studios }.getOrDefault(emptyList())
        val counts = runCatching { graph.catalog.facetValues("studio", "movie", 100) }.getOrDefault(emptyList()).associate { it.value to it.count }
        val rough = if (names.isEmpty() && counts.isEmpty()) {
            // A server that names no studios: the films already in memory still do.
            val held = runCatching { graph.discovery().titles(MOVIES) }.getOrDefault(emptyList())
            Studios.group(emptyList(), held.flatMap { it.studios.distinct() }.groupingBy { it }.eachCount())
        } else Studios.group(names, counts)
        val tiles = exact(rough)
        if (tiles.isNotEmpty()) kept = Triple(key, System.currentTimeMillis(), tiles)
        return tiles
    }

    /** Counts each known studio that needs it, four questions at a time, then puts every shelf back in order of size. */
    private suspend fun exact(tiles: List<NetworkTile>): List<NetworkTile> = coroutineScope {
        val gate = Semaphore(4)
        val need = tiles.filter { it.shelf != NetworkShelf.MoreStudios && (it.names.size > 1 || it.count == null) }.take(MAX_COUNTED).map { it.name }.toSet()
        tiles.map { t ->
            async {
                if (t.name !in need) t else gate.withPermit {
                    val n = runCatching { graph.catalog.query(CatalogQuery(type = "movie", anyOf = listOf(Studios.anyOf(t.preset)!!), limit = 1)).total }.getOrNull()
                    if (n != null) t.copy(count = n) else t
                }
            }
        }.awaitAll().filter { it.count != 0 }.sortedWith(compareBy<NetworkTile>({ it.shelf.ordinal }, { -(it.count ?: 0) }, { it.name.lowercase() }))
    }

    fun forget() { kept = null }

    private companion object { const val KEEP_MS = 10 * 60_000L; const val MAX_COUNTED = 48 }
}
