package app.aurora.tv

import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

/**
 * A film-maker's portrait, from the people the server knows. One search by name the first
 * time a face is wanted, then the answer is kept, a miss included, so a page of directors
 * asks the server once.
 */
class Faces(private val graph: Graph) {
    private val found = ConcurrentHashMap<String, String>()
    private val gate = Semaphore(4)
    @Volatile private var key: Any? = null

    private fun fresh() {
        val now = graph.demo to graph.store.server
        if (key != now) { found.clear(); key = now }
    }

    /** The portrait already found for [name], with no call to the server. */
    fun known(name: String): String? { fresh(); return found[fold(name)]?.takeIf { it.isNotEmpty() } }

    /** The portrait of [name], who the server may credit under any of [also]. Null when it has none. */
    suspend fun of(name: String, also: List<String> = emptyList()): String? {
        fresh()
        val k = fold(name)
        found[k]?.let { return it.takeIf(String::isNotEmpty) }
        val names = (listOf(name) + also).distinct()
        val wanted = names.map(::fold).toSet()
        val url = gate.withPermit {
            found[k]?.let { return it.takeIf(String::isNotEmpty) }
            var hit: String? = null
            var answered = false
            for (n in names) {
                val people = withTimeoutOrNull(TIMEOUT) { runCatching { graph.catalog.searchPeople(n, 6) }.getOrNull() } ?: continue
                answered = true
                hit = people.firstOrNull { fold(it.name) in wanted && !it.photoUrl.isNullOrBlank() }?.photoUrl
                if (hit != null) break
            }
            // A server that did not answer gets asked again next time. One that knows no such face does not.
            if (hit != null || answered) found[k] = hit.orEmpty()
            hit
        }
        return url
    }

    fun forget() { found.clear() }

    /** Case, accents and spare spaces folded away, so "Léa Fontaine" and "lea fontaine" meet. */
    private fun fold(name: String) =
        Normalizer.normalize(name.trim().lowercase(), Normalizer.Form.NFD).filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }.replace(Regex("\\s+"), " ")

    private companion object { const val TIMEOUT = 6_000L }
}
