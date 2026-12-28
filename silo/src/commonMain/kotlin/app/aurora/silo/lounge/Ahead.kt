package app.aurora.silo.lounge

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

/**
 * The next episode's stream, opened while the credits of this one run.
 *
 * The seconds between two episodes go to work nobody has to wait for: the server plans the stream, and the player
 * finds its way around the file. Done while the card counts down, the next episode starts almost at once.
 *
 * It takes a second one of the account's streams for as long as the card counts, so it is opened only when the next
 * episode is about to start by itself, and given back the moment that changes. An opening is never cut off halfway:
 * the server would keep a stream nobody closes. It runs to its end and is closed then, so [scope] outlives the page.
 *
 * [K] says what was opened and how: the episode, and every choice the stream was asked for with. Another choice
 * since then, and the stream is the wrong one. All calls come from one thread, the one [scope] runs on.
 */
class Ahead<K : Any, T : Any>(private val scope: CoroutineScope, private val close: suspend (T) -> Unit) {
    private class Held<K, T>(val key: K, val coming: Deferred<T?>)
    private var held: Held<K, T>? = null

    /** What is being opened, or stands ready. */
    val key: K? get() = held?.key

    /** Opens [key] with [make], once. A start that fails is no fault: the episode then opens the usual way. */
    fun open(key: K, make: suspend () -> T?) {
        if (held?.key == key) return
        drop()
        held = Held(key, scope.async(start = CoroutineStart.UNDISPATCHED) {
            try { make() } catch (c: CancellationException) { null } catch (e: Exception) { null }
        })
    }

    /** Takes what was opened for [key], ready or on its way. What was opened for anything else is given back, and null comes. */
    fun claim(key: K): Deferred<T?>? {
        val h = held ?: return null
        if (h.key != key) { drop(); return null }
        held = null
        return h.coming
    }

    /** Waits for what was claimed. Who stops waiting leaves nothing open: it is given back when it comes. */
    suspend fun await(claimed: Deferred<T?>): T? = try { claimed.await() } catch (c: CancellationException) { giveBack(claimed); throw c }

    /** Nobody needs it any more. */
    fun drop() { val h = held ?: return; held = null; giveBack(h.coming) }

    /** Closes what was claimed and is not wanted after all, once it is open. */
    fun giveBack(coming: Deferred<T?>) { scope.launch { coming.await()?.let { close(it) } } }

    companion object {
        /** Kept no longer than this: a card which waits for a press does not hold a stream for the evening. */
        const val KEEP_MS = 60_000L
        /** This much of the film running now must be in hand before a second one is opened beside it. */
        const val IN_HAND_MS = 10_000L

        /** True when the film which plays has enough in hand, or holds all that is left of it. */
        fun calm(aheadMs: Long, leftMs: Long): Boolean = aheadMs >= minOf(IN_HAND_MS, (leftMs - 1_500).coerceAtLeast(0))

        /** True for a next episode which starts at its beginning. Closed unwatched, one begun before would lose its place. */
        fun fresh(resumeSeconds: Double): Boolean = resumeSeconds <= 0
    }
}
