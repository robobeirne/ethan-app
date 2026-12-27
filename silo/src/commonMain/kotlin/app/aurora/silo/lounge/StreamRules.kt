package app.aurora.silo.lounge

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
 * of it, never under [LEAST] and never over Media3's own [FULL]. A device which gives the app [ROOMY] or more holds
 * [MOST], the film behind the picture included: a Cube at its fullest read 310 MB, and Amazon asks for under 400.
 */
object BufferBudget {
    /** Media3's own target for video and sound together. */
    const val FULL = 144_179_200
    const val LEAST = 32 * 1024 * 1024
    const val ROOMY = 480L * 1024 * 1024
    const val MOST = 200 * 1024 * 1024

    /** How much film to hold ahead, in bytes, next to [behindMs] of film behind the picture. */
    fun bytes(maxMemory: Long, needKbps: Int? = null, behindMs: Int = 0): Int =
        if (maxMemory < ROOMY) (maxMemory / 3).coerceIn(LEAST.toLong(), FULL.toLong()).toInt()
        else (MOST - (needKbps ?: 0).coerceAtLeast(0).toLong() * behindMs / 8).coerceIn(LEAST.toLong(), MOST.toLong()).toInt()

    const val SHORTEST_MS = 12_000
    /** Two minutes: a light film rides out a longer break of the line at little cost. */
    const val LONGEST_MS = 120_000
    const val UNKNOWN_MS = 30_000

    /**
     * How many seconds of film to hold ahead: what the budget buys at this stream's bitrate, less a tenth for
     * overhead, between twelve seconds and two minutes. The player reads until it holds this much of every track.
     */
    fun windowMs(budgetBytes: Int, needKbps: Int?): Int {
        if (needKbps == null || needKbps <= 0) return UNKNOWN_MS
        return (budgetBytes.toLong() * 8 / needKbps * 9 / 10).coerceIn(SHORTEST_MS.toLong(), LONGEST_MS.toLong()).toInt()
    }

    /** Film kept behind the picture, so a short jump back needs no new request. */
    const val BEHIND_MS = 15_000
    /** The most memory the film behind the picture may take. */
    const val BEHIND_BYTES = 56 * 1024 * 1024
    /** Under this it would not cover a jump of ten seconds, and keeps nothing worth its memory. */
    const val BEHIND_LEAST_MS = 11_000

    /**
     * How much film to keep behind the picture, in milliseconds: [BEHIND_MS] where that is cheap, else what a jump of
     * ten seconds needs, and nothing for a film too heavy even for this. Nothing either when the bitrate is not known:
     * the film ahead comes first.
     */
    fun behindMs(maxMemory: Long, needKbps: Int?): Int {
        if (needKbps == null || needKbps <= 0) return 0
        fun cost(ms: Int) = ms.toLong() * needKbps / 8
        if (maxMemory >= ROOMY) return when { cost(BEHIND_MS) <= MOST / 4 -> BEHIND_MS; cost(BEHIND_LEAST_MS) <= BEHIND_BYTES -> BEHIND_LEAST_MS; else -> 0 }
        val ahead = cost(windowMs(bytes(maxMemory), needKbps))
        val room = minOf(BEHIND_BYTES.toLong(), cap(maxMemory) * 4 / 5 - ahead)
        val ms = (room * 8 / needKbps).coerceIn(0, BEHIND_MS.toLong()).toInt()
        return if (ms < BEHIND_LEAST_MS) 0 else ms
    }

    /**
     * The same for a player that lives longer than one film and must choose before it knows the bitrate: enough for a jump
     * of ten seconds, and only with memory to spare. What lies behind is let go as the film moves on, so it must never
     * fill the cap by itself: nothing more would be read, and the film would stand still for good. See [HEAVIEST_KBPS].
     */
    fun behindMs(maxMemory: Long): Int = if (maxMemory >= ROOMY) BEHIND_LEAST_MS else 0

    /** The most a 4K disc delivers. */
    const val HEAVIEST_KBPS = 128_000

    /** The most the buffer may ever hold, whatever the clock says: just over half of the app's memory. */
    fun cap(maxMemory: Long): Long = maxMemory * 55 / 100
}

/**
 * How much film must be in hand before a stopped film plays on.
 *
 * Two seconds suffice on a line with room to spare. On a line which brings little more than the film needs, two
 * seconds are gone at the next dip and the film stops again. There, and after a second stop within two minutes, the
 * film waits for five: one longer wait in place of several short ones.
 */
object Resume {
    const val SHORT_MS = 2_000L
    const val LONG_MS = 5_000L
    const val AGAIN_MS = 120_000L

    /** True when the line brings less than 1.3 times what the film needs. Unknown figures are no reason to wait. */
    fun thin(needKbps: Int?, linkKbps: Int?): Boolean =
        needKbps != null && needKbps > 0 && linkKbps != null && linkKbps.toLong() * 10 < needKbps.toLong() * 13

    /** [sinceLastStopMs] is the time between this stop and the one before, null for the first. */
    fun needMs(needKbps: Int?, linkKbps: Int?, sinceLastStopMs: Long?): Long =
        if (thin(needKbps, linkKbps) || (sinceLastStopMs != null && sinceLastStopMs in 0..AGAIN_MS)) LONG_MS else SHORT_MS
}

/**
 * A dead connection under the film's own file: no byte for [AFTER_MS] and the picture standing still. The stream is
 * read again at once on a fresh connection, before the longer waits begin. A stream the server makes may be quiet
 * this long while it works, so it is left to those.
 */
object DeadLine {
    const val AFTER_MS = 6_000L
    /** After a jump the server may still be looking for the place: that wait is not cut short. */
    const val JUMP_GRACE_MS = 15_000L

    /** [tries] is how often this stop has been tried already. [sinceJumpMs] is null when nobody has jumped yet. */
    fun due(stuckMs: Long, tries: Int, msSinceLastByte: Long?, ownFile: Boolean, sinceJumpMs: Long?, choosingAPlace: Boolean = false): Boolean =
        ownFile && !choosingAPlace && tries == 0 && stuckMs >= AFTER_MS && msSinceLastByte != null && msSinceLastByte >= AFTER_MS &&
            (sinceJumpMs == null || sinceJumpMs >= JUMP_GRACE_MS)
}
