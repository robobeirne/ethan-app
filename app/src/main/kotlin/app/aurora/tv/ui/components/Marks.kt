package app.aurora.tv.ui.components

import app.aurora.silo.Catalog
import app.aurora.silo.WatchState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Marks something watched or unwatched, and offers to take it back.
 *
 * Silo clears the places reached with every mark, and the opposite mark clears them too. So what stood
 * there is read first, and Undo puts exactly that back: each episode's own mark, and each place.
 * Nothing is marked when it can't be read.
 *
 * [then] runs once the server has the mark, and again once Undo is through.
 */
fun mark(scope: CoroutineScope, catalog: Catalog, on: Boolean, words: String, read: suspend () -> WatchState, send: suspend () -> Unit, failed: () -> Unit = {}, about: String? = null, then: (undone: Boolean) -> Unit) {
    scope.launch {
        val was = try { read().also { send() } } catch (e: CancellationException) { throw e } catch (e: Exception) { Toast.show("Couldn’t reach Silo. Try again."); failed(); return@launch }
        then(false)
        Undo.after(words, about) {
            // On a scope which outlives the page: half an undo is worse than none.
            Undo.scope.launch {
                val left = was.restore(catalog, on)
                then(true)
                Toast.show(left.words ?: "Undone")
            }
        }
    }
}
