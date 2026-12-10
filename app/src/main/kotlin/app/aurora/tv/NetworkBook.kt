package app.aurora.tv

import app.aurora.silo.discover.NetworkTile
import app.aurora.silo.discover.Networks
import app.aurora.silo.discover.SERIES

/**
 * Every channel and streaming service the server holds series from, as tiles. Silo names
 * them for the whole server, so a library too big to load in full still shows them all.
 */
class NetworkBook(private val graph: Graph) {
    private var kept: Triple<String, Long, List<NetworkTile>>? = null

    /** Tests set this to stand in for a server with many networks. */
    var standIn: List<NetworkTile>? = null

    suspend fun tiles(): List<NetworkTile> {
        standIn?.let { return it }
        val key = "${graph.demo}|${graph.store.profile?.id}"
        kept?.takeIf { it.first == key && System.currentTimeMillis() - it.second < KEEP_MS }?.let { return it.third }
        val names = runCatching { graph.catalog.facets("series").networks }.getOrDefault(emptyList())
        val counts = runCatching { graph.catalog.facetValues("network", "series", 100) }.getOrDefault(emptyList()).associate { it.value to it.count }
        val tiles = if (names.isEmpty() && counts.isEmpty()) {
            // A server that names no networks: the series already in memory still do.
            val held = runCatching { graph.discovery().titles(SERIES) }.getOrDefault(emptyList())
            Networks.group(emptyList(), held.flatMap { it.networks.distinct() }.groupingBy { it }.eachCount())
        } else Networks.group(names, counts)
        if (tiles.isNotEmpty()) kept = Triple(key, System.currentTimeMillis(), tiles)
        return tiles
    }

    fun forget() { kept = null }

    private companion object { const val KEEP_MS = 10 * 60_000L }
}
