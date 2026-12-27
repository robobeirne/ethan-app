package app.aurora.tv

import app.aurora.silo.discover.Provider
import app.aurora.silo.discover.Providers

/** The streaming services and channels in the library, for the row on Home. Kept on this Fire TV, so Home opens with the row in place. */
class ProviderBook(private val graph: Graph) {
    private var kept: Triple<String, Long, List<Provider>>? = null
    private val key get() = "${graph.demo}|${graph.store.server}|${graph.store.profile?.id}"

    /** Tests set this to stand in for a server with many providers. */
    var standIn: List<Provider>? = null

    /** The row as it last stood, without asking anyone. */
    fun last(): List<Provider> = standIn ?: kept?.takeIf { it.first == key }?.third ?: if (graph.demo) emptyList() else Providers.kept(graph.settings.providersKept)

    suspend fun all(): List<Provider> {
        standIn?.let { return it }
        kept?.takeIf { it.first == key && System.currentTimeMillis() - it.second < KEEP_MS }?.let { return it.third }
        val at = key
        val now = Providers.read(graph.catalog)
        if (at == key) { kept = Triple(at, System.currentTimeMillis(), now); if (!graph.demo) Providers.save(now).let { if (it != graph.settings.providersKept) graph.settings.providersKept = it } }
        return now
    }

    fun forget() { kept = null }

    private companion object { const val KEEP_MS = 10 * 60_000L }
}
