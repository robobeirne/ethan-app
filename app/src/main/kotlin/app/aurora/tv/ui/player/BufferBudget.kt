package app.aurora.tv.ui.player

import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

/**
 * How many bytes of film the player may hold ahead.
 *
 * Media3 holds up to 144 MB for a film with sound, in the app's own memory. A Fire TV Stick gives
 * an app that does not ask for more about 192 MB in all, and the app uses a good part of that for
 * its pages and artwork. A high-bitrate film played as it is on the server filled the buffer to the
 * edge of that limit: the system then spends its time clearing memory, playback stutters and waits,
 * and at worst the app is closed.
 *
 * So the app asks for the large heap, and fits the buffer to the memory it is really given: a third
 * of it, never under [LEAST] and never over Media3's own [FULL].
 */
object BufferBudget {
    /** Media3's own target for video and sound together. */
    const val FULL = 144_179_200
    const val LEAST = 32 * 1024 * 1024

    fun bytes(maxMemory: Long): Int = (maxMemory / 3).coerceIn(LEAST.toLong(), FULL.toLong()).toInt()

    const val SHORTEST_MS = 12_000
    const val LONGEST_MS = 50_000
    const val UNKNOWN_MS = 30_000

    /**
     * How many seconds of film to hold ahead: what the budget buys at this stream's bitrate, less a fifth for
     * sound and overhead, between twelve and fifty seconds. The player reads until it holds this much of every track.
     */
    fun windowMs(budgetBytes: Int, needKbps: Int?): Int {
        if (needKbps == null || needKbps <= 0) return UNKNOWN_MS
        return (budgetBytes.toLong() * 8 / needKbps * 4 / 5).coerceIn(SHORTEST_MS.toLong(), LONGEST_MS.toLong()).toInt()
    }

    /** The most the buffer may ever hold, whatever the clock says: just over half of the app's memory. */
    fun cap(maxMemory: Long): Long = maxMemory * 55 / 100
}

/** When a film that should run counts as standing still, and what the player does about a stream that starves. */
object Stuck {
    /** No movement for this long, while the film should run, is a wait. */
    const val AFTER_MS = 2_000L
    /** A full buffer and no movement for this long: the stream is starved, and the player opens it again from here. */
    const val REOPEN_MS = 8_000L
    /** How often one title is opened again before the player stops trying. */
    const val RESTARTS = 3
    /**
     * A film that had begun and then stood still is opened again from the same second. A stream stalled on one
     * connection often runs on a fresh one: on the device a jump forward got three frozen titles going again.
     * The wait grows before each further try, so a slow server gets room and is not asked over and over.
     */
    val WAITS_MS = longArrayOf(15_000L, 25_000L, 45_000L)
    /** This long of clean play after a stall and the count starts over. */
    const val CALM_MS = 60_000L
    /** True when a film stuck for [stuckMs], with [tries] behind it, is due to be opened again. */
    fun reopen(stuckMs: Long, tries: Int): Boolean = tries in WAITS_MS.indices && stuckMs >= WAITS_MS[tries]
    /** Bytes within this long mean the stream is delivering again. */
    const val FLOWING_MS = 3_000L
    /** A stream which delivers again gets this much longer to show a picture before it is opened anew. */
    const val FLOWING_GRACE_MS = 15_000L
    /**
     * The same, knowing when the last byte came and whether the viewer is in the middle of choosing a place.
     * On the device the third try came 1.4 s after the server had started to send again, and threw away a
     * connection which was working. And a try made while the viewer picks a place on the time bar opens the
     * stream where the film will not be a moment later.
     */
    fun reopen(stuckMs: Long, tries: Int, msSinceLastByte: Long?, choosingAPlace: Boolean): Boolean {
        if (choosingAPlace || !reopen(stuckMs, tries)) return false
        val flowing = msSinceLastByte != null && msSinceLastByte < FLOWING_MS
        return !flowing || stuckMs >= WAITS_MS[tries] + FLOWING_GRACE_MS
    }
    /** After the last try, a film standing this long is handed to the viewer: a choice on screen, with focus. */
    const val ASK_MS = 20_000L
    /** A stream which never showed a frame gets this long before the viewer is asked. */
    const val NEVER_BEGAN_MS = 60_000L
    /**
     * True when the player has nothing left to try and the viewer decides: every reopen spent and the film
     * still standing, or a stream which never began. On the device a film stood five minutes with a spinner
     * after the third try, and nothing on screen said the player had stopped trying.
     */
    fun spent(stuckMs: Long, tries: Int, begun: Boolean): Boolean =
        (tries >= WAITS_MS.size && stuckMs >= ASK_MS) || (!begun && stuckMs >= NEVER_BEGAN_MS)
    /** A jump lands this far before the end at most: a read at the last bytes of a file fails on some servers. */
    const val END_GUARD_S = 10.0
}

/**
 * Jump presses while a stream made by the server opens again. Each such jump is a new stream, a few seconds
 * of loading in which presses went nowhere: on the device twenty presses of ten seconds moved a film five
 * minutes, not ten. A press during the opening now moves where the jump lands, and the stream opens once, there.
 */
object SeekQueue {
    /** No press for this long and the stream opens at the place the presses added up to. */
    const val SETTLE_MS = 1_200L
    /** Where the jump lands after one more press of [step] seconds, kept inside a film of [duration] seconds. */
    fun add(heading: Double, step: Double, duration: Double): Double {
        val to = (heading + step).coerceAtLeast(0.0)
        return if (duration > 0) to.coerceAtMost((duration - Stuck.END_GUARD_S).coerceAtLeast(0.0)) else to
    }
}

/**
 * One stream from this app at a time. Silo counts every open stream against the account, and a paused or
 * half-opened one counts too. A jump through the server closes one stream and opens another: with the close
 * sent in the background and the next opening sent at once, quick jumps stacked streams up until Silo refused
 * the next ("already playing as many videos at once as it's allowed to").
 *
 * An opening now waits for the opening before it to end and for every stream being closed to be closed.
 */
class OneStream(private val scope: kotlinx.coroutines.CoroutineScope) {
    private val gate = kotlinx.coroutines.sync.Mutex()
    private val closing = java.util.concurrent.CopyOnWriteArrayList<kotlinx.coroutines.Job>()

    /** Closes a stream in the background. The next opening waits for it. */
    fun close(block: suspend () -> Unit) {
        val j = scope.launch { block() }
        closing += j
        j.invokeOnCompletion { closing -= j }
    }

    /**
     * Runs [open] once the opening before it has ended and the streams being closed are closed. A close which
     * hangs holds the next opening [MAX_WAIT_MS] at most. A caller cancelled while it waits opens nothing.
     */
    suspend fun <T> open(open: suspend () -> T): T = gate.withLock {
        kotlinx.coroutines.withTimeoutOrNull(MAX_WAIT_MS) { closing.toList().forEach { it.join() } }
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        open()
    }

    companion object { const val MAX_WAIT_MS = 4_000L }
}
