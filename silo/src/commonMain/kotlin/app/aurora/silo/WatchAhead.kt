package app.aurora.silo

import kotlin.concurrent.Volatile
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * The details of one title, read while its page stands open and handed to the player once.
 *
 * Every start asked the server for them again, 0.3 to 1.0 second on the device, though the viewer had been looking at
 * that very title. One title, one use, one minute: "Try again" and a second start always ask the server.
 */
class WatchAhead(private val clock: TimeSource = TimeSource.Monotonic) {
    private class Held(val id: String, val who: String?, val item: Item, val at: kotlin.time.TimeMark)
    @Volatile private var held: Held? = null
    /** Goes up with everything this app changes on the server. An answer asked for before a change is not kept after it. */
    @Volatile var changes = 0; private set

    fun holds(id: String, who: String?): Boolean = held?.let { it.id == id && it.who == who && it.at.elapsedNow() < FRESH } == true

    fun keep(id: String, who: String?, item: Item, asked: Int) { if (asked == changes) held = Held(id, who, item, clock.markNow()) }

    fun take(id: String, who: String?): Item? {
        val h = held ?: return null
        if (!holds(id, who)) return null
        held = null
        return h.item
    }

    fun drop() { changes++; held = null }

    companion object { val FRESH = 60.seconds }
}

/** While a title page waits for Play: read ahead once it has settled, and again as each reading grows old, for five minutes. */
suspend fun Catalog.keepWatchAhead(id: String) {
    delay(900)
    repeat(5) {
        try { watchAhead(id) } catch (c: CancellationException) { throw c } catch (e: Exception) { return } // Play asks again and says what is wrong
        delay(WatchAhead.FRESH)
    }
}
