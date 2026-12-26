package app.aurora.touch

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.aurora.silo.SiloException
import kotlinx.coroutines.CancellationException

/** One load: waiting, the answer, or the words for what went wrong. */
sealed interface Load<out T> {
    data object Waiting : Load<Nothing>
    data class Done<T>(val value: T) : Load<T>
    data class Failed(val message: String) : Load<Nothing>
}

/** The words for a server that does not answer. The pages that show them say more. */
const val NO_SERVER = "Can't reach your server. Check your connection and try again."

/** What a viewer reads when a call fails. Silo's own message where it gave one. */
fun failureText(e: Throwable): String = when {
    e is SiloException && e.isOffline -> NO_SERVER
    e is SiloException && e.isAuth -> "Your sign-in has ended. Sign in again."
    e is SiloException -> e.message?.takeIf { it.isNotBlank() } ?: "The server refused this (${e.status})."
    // The words of the machine help nobody.
    else -> "Something went wrong. Try again."
}

/**
 * An empty answer is only "nothing here yet" when the server says so. Many lists swallow a failed
 * call on the way, so one that comes back empty asks the server a plain question; a server that is
 * away fails here, and the page says that instead of blaming the library.
 */
internal suspend fun <L> L.sure(catalog: app.aurora.silo.Catalog, empty: (L) -> Boolean): L {
    if (empty(this)) catalog.libraries()
    return this
}

/** Runs [block] when a key changes; [retry] runs it again. */
class Loader<T> internal constructor() {
    var state: Load<T> by mutableStateOf(Load.Waiting)
        internal set
    internal var round by mutableStateOf(0)
    fun retry() { round++ }
}

/**
 * Answers kept while the app runs, so a tab opened again shows its last answer at once and
 * keeps its scroll place while a fresh one loads. Emptied when the profile changes.
 */
object Memo {
    internal val values = mutableMapOf<String, Any?>()
    /** The grids in use, each with every title it has read so far: a grid come back to stands where it was left. */
    internal val pagers = LinkedHashMap<String, Pager>()
    fun clear() { values.clear(); pagers.clear() }
}

/**
 * Runs [block] when a key changes; the loader's retry runs it again. With [memo], the last
 * answer under that name shows first, and a failed refresh leaves it in place.
 */
@Composable
@Suppress("UNCHECKED_CAST")
fun <T> rememberLoad(vararg keys: Any?, memo: String? = null, block: suspend () -> T): Loader<T> {
    val loader = remember(*keys, memo) {
        Loader<T>().also { l -> if (memo != null && memo in Memo.values) l.state = Load.Done(Memo.values[memo] as T) }
    }
    LaunchedEffect(loader, loader.round, Fresh.round) {
        val had = loader.state is Load.Done
        if (!had) loader.state = Load.Waiting
        Fresh.busy++
        loader.state = try {
            block().also { v -> if (memo != null) Memo.values[memo] = v }.let { Load.Done(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            if (had) loader.state else Load.Failed(failureText(e))
        } finally { Fresh.busy-- }
    }
    return loader
}

/** A grid's titles under [name], kept while the app runs with all that was read, so no scroll place is lost. */
@Composable
fun rememberPager(name: String, vararg keys: Any?, fetch: suspend (cursor: String?) -> Pair<List<app.aurora.silo.Item>, String?>): Pager = remember(name, *keys) {
    val id = name + keys.joinToString("|", "|")
    (Memo.pagers.remove(id) ?: Pager(fetch)).also { p ->
        Memo.pagers[id] = p
        while (Memo.pagers.size > 16) Memo.pagers.remove(Memo.pagers.keys.first())
    }
}
