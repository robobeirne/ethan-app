package app.aurora.phone

import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.Future

/**
 * Looks again and again until [look] finds something, and never waits on one slow look.
 *
 * A search of the screen that begins while a page closes asks a window that is gone, and Android waits five seconds for
 * each answer that will not come. One such search took twelve seconds, in which a notice of seven came and went. So after
 * [slowMs] without an answer a fresh look starts beside the slow one, up to [most] at once, and the first to find it wins.
 */
class Hedge(private val slowMs: Long = 3_000, private val pauseMs: Long = 250, private val lastMs: Long = 6_000, private val most: Int = 3) {
    private val hands = Executors.newCachedThreadPool { Thread(it, "look").apply { isDaemon = true } }

    /** What [look] found within [ms], or null. A look begun in time is waited for a little longer. */
    fun <T : Any> until(ms: Long, look: () -> T?): T? {
        val end = now() + ms
        val open = mutableListOf<Future<T?>>()
        var begun = 0L
        while (now() < end || open.isNotEmpty() && now() < end + lastMs) {
            if (now() < end && (open.isEmpty() || open.size < most && now() - begun > slowMs)) {
                open += hands.submit(Callable { look() })
                begun = now()
            }
            val done = open.firstOrNull { it.isDone }
            if (done == null) { Thread.sleep(20); continue }
            open -= done
            try { done.get() } catch (e: ExecutionException) { throw e.cause ?: e }?.let { return it }
            if (open.isEmpty()) Thread.sleep(pauseMs)
        }
        return null
    }

    private fun now() = System.nanoTime() / 1_000_000
}
