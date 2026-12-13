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
}
