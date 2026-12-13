package app.aurora.tv.ui.player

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
}
