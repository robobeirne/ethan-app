package app.aurora.silo

/**
 * Notices when playback keeps running out of data, with the thresholds Silo's
 * buffering-quality contract gives every client (docs/design/2026-10-17-buffering-quality.md).
 *
 * The player calls [update] on its clock tick with what the engine reports, and [exempt]
 * when the viewer seeks or pauses. [update] returns true when the trigger fires: two
 * counted stalls within two minutes, or one stall reaching six seconds.
 *
 * Not stalls: waits after a seek, pause or reload until playback runs again; waits in the
 * first 10 seconds of a plan; waits with media buffered, where the decoder is behind and
 * not the network; waits while no media byte has arrived for 4 s (15 s on HLS), which are
 * outages the reconnect path owns. Waits before the attempt first played belong to its start.
 */
class StallWatch(private val now: () -> Long) {
    companion object {
        const val STARTUP_GRACE_MS = 10_000L
        const val STALL_MIN_MS = 1_000L
        const val LONG_STALL_MS = 6_000L
        const val STALL_WINDOW_MS = 120_000L
        const val RENDERER_WAIT_BUFFER_MS = 1_000L
        const val RENDERER_WAIT_MAX_MS = 3_000L
        /** The most the player waits for before it plays on after a stop, see [app.aurora.silo.lounge.Resume]. */
        const val RESUME_MS = 5_000L
        /** Twice the resume amount: a player holding this much and not playing is behind, not starved. */
        const val AMPLE_MS = 10_000L
        const val OUTAGE_NO_DATA_MS = 4_000L
        const val OUTAGE_NO_DATA_SEGMENTED_MS = 15_000L
        const val NO_LOWER_COOLDOWN_MS = 300_000L
        const val REARM_AFTER_UNADOPTED_MS = 60_000L
    }

    private var hls = false
    private var played = false
    private var graceStart: Long? = null
    private var exempt = true

    private var waitStart: Long? = null
    private var renderer = false
    private var ample = false
    private var outage = false
    private var stallStart: Long? = null
    private var longFired = false
    private val counted = ArrayDeque<Long>()
    private var suppressedUntil = 0L

    /** A plan was adopted: a new grace, fresh history, and its loading isn't a stall. */
    fun newPlan(hls: Boolean) {
        this.hls = hls
        graceStart = null
        exempt = true
        endWait()
        counted.clear()
    }

    /** A new title or a new start: nothing has played yet, so the start's own path owns its waits. */
    fun newAttempt(hls: Boolean) {
        played = false
        suppressedUntil = 0
        newPlan(hls)
    }

    /** A seek or pause: the wait that follows belongs to it until playback runs. */
    fun exempt() {
        exempt = true
        endWait()
    }

    /** Clears history and holds the trigger off for [ms], after a lowering or a refused one. */
    fun suppress(ms: Long) {
        counted.clear()
        suppressedUntil = now() + ms
        stallStart = stallStart?.let { now() }
        longFired = false
    }

    /**
     * [playing]: frames are moving. [waiting]: the player wants to play and has no data.
     * [bufferedAheadMs]: media held past the playhead. [msSinceLastByte]: since any media byte
     * arrived, or null when unknown.
     */
    fun update(playing: Boolean, waiting: Boolean, bufferedAheadMs: Long, msSinceLastByte: Long?): Boolean {
        val t = now()
        if (playing) {
            played = true
            if (graceStart == null) graceStart = t
            exempt = false
            val start = stallStart?.let { effective(it) }
            val fire = if (waitStart != null && start != null && !outage && t - start >= STALL_MIN_MS) {
                counted.addLast(t); evaluate(t, long = false)
            } else false
            endWait()
            return fire
        }
        // Paused, or ended: the wait so far ends uncounted.
        if (!waiting) { endWait(); return false }
        if (!played || exempt) return false
        if (waitStart == null) {
            waitStart = t
            renderer = bufferedAheadMs > RENDERER_WAIT_BUFFER_MS
            if (!renderer) stallStart = t
        }
        val silence = if (hls) OUTAGE_NO_DATA_SEGMENTED_MS else OUTAGE_NO_DATA_MS
        if (msSinceLastByte != null && msSinceLastByte >= silence) outage = true
        if (outage) return false
        if (bufferedAheadMs > AMPLE_MS) { ample = true; renderer = true; stallStart = null }
        if (renderer && !ample && (bufferedAheadMs <= RENDERER_WAIT_BUFFER_MS ||
                (t - waitStart!! >= RENDERER_WAIT_MAX_MS && bufferedAheadMs < RESUME_MS))) {
            renderer = false
            stallStart = t
        }
        val start = stallStart?.let { effective(it) } ?: return false
        if (!longFired && t - start >= LONG_STALL_MS) {
            val fire = evaluate(t, long = true)
            if (fire) longFired = true
            return fire
        }
        return false
    }

    /** A stall that began in the startup grace counts from the end of it. */
    private fun effective(start: Long): Long = graceStart?.let { maxOf(start, it + STARTUP_GRACE_MS) } ?: Long.MAX_VALUE

    private fun evaluate(t: Long, long: Boolean): Boolean {
        if (t < suppressedUntil) return false
        while (counted.isNotEmpty() && t - counted.first() > STALL_WINDOW_MS) counted.removeFirst()
        return long || counted.size >= 2
    }

    private fun endWait() {
        waitStart = null; renderer = false; ample = false; outage = false; stallStart = null; longFired = false
    }
}
