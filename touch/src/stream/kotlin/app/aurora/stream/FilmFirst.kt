package app.aurora.stream

import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.OkHttpClient

/**
 * Pictures wait while the film waits.
 *
 * A film that has run dry needs the whole line. Posters, faces and preview pictures asked for in that moment took a
 * share of it. Now their requests stand still until the film runs again, [MOST_MS] at most, so none is lost.
 *
 * They also have places of their own. A client sends five requests to one server at a time, and films and pictures
 * shared those five: a page of posters on its way could hold up the film's own request.
 */
object FilmFirst {
    /** No picture waits longer than this, whatever the film does. */
    const val MOST_MS = 6_000L
    private const val STEP_MS = 250L

    private val lock = ReentrantLock()
    private val runs = lock.newCondition()

    /** True while a film which had begun has run out of data. The player says so, and says when it is over. */
    @Volatile var waiting = false
        set(value) {
            if (field == value) return
            field = value
            if (!value) lock.withLock { runs.signalAll() }
        }

    /** Holds the thread while the film waits, until [given up][gone]. */
    internal fun stand(gone: () -> Boolean) {
        if (!waiting) return
        val until = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(MOST_MS)
        lock.withLock {
            while (waiting && !gone() && System.nanoTime() < until) runs.await(STEP_MS, TimeUnit.MILLISECONDS)
        }
    }

    /** [http] for pictures: the same connections and sign-in, its own places in the queue. */
    fun pictures(http: OkHttpClient): OkHttpClient = http.newBuilder()
        .dispatcher(Dispatcher())
        .addInterceptor(Interceptor { chain -> stand { chain.call().isCanceled() }; chain.proceed(chain.request()) })
        .build()
}
