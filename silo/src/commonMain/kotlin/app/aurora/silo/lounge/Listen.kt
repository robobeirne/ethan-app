package app.aurora.silo.lounge

/**
 * Listen mode on a phone or tablet: the picture goes dark and the sound plays on, with the screen locked or the app
 * out of sight. These are its rules, the same on Android and on an iPhone. The players do the rest.
 */
object Listen {
    const val LABEL = "Listen"
    const val HELP = "The picture goes dark and the sound plays on, also with the screen locked."
    const val ON = "Listening. The sound plays on when you lock the screen."
    const val LEAVE = "Back to the picture"
    /** The two jump buttons of listen mode, on its page and on the lock screen. */
    const val JUMP_S = 15
    /** A pause this long out of sight gives the stream back to the server: it must not hold one of the account's few streams overnight. */
    const val PAUSE_KEEPS_MS = 10 * 60_000L
    /** After a call this long nobody is still listening: the sound stays off. */
    const val CALL_RESUMES_MS = 15 * 60_000L

    /** What leaving the app, or locking the screen, does to the film. */
    enum class Away { PlaysOn, Parks }

    /** Out of sight the sound plays on only in listen mode, and only a film that was asked to play and is not over. */
    fun away(listening: Boolean, wantsPlay: Boolean, over: Boolean): Away = if (listening && wantsPlay && !over) Away.PlaysOn else Away.Parks

    /** Paused out of sight for [pausedMs]: whether the stream is still held. */
    fun holds(listening: Boolean, pausedMs: Long): Boolean = listening && pausedMs < PAUSE_KEEPS_MS

    /**
     * A call or another app's sound has ended after [goneMs]. True when the film plays on by itself: it played before,
     * the system says it may, and the break was short.
     */
    fun resumes(listening: Boolean, playedBefore: Boolean, mayResume: Boolean, goneMs: Long): Boolean =
        listening && playedBefore && mayResume && goneMs < CALL_RESUMES_MS

    /** What the end of an episode brings. */
    enum class End { Next, Wait, Stop }

    /**
     * The end of what plays. Out of sight there is nobody to press a button or answer "Still watching?": there the next
     * episode starts only where it would have started by itself, and everything else stops, with the place kept.
     */
    fun atEnd(listening: Boolean, outOfSight: Boolean, hasNext: Boolean, autoplay: Boolean, sleepAtEnd: Boolean, asksStill: Boolean): End = when {
        sleepAtEnd || !hasNext -> End.Stop
        autoplay && !asksStill -> End.Next
        listening && outOfSight -> End.Stop
        else -> End.Wait
    }

    /** The notification was swiped away: the sound stops and listen mode ends. */
    fun dismissed(): Away = Away.Parks

    /** What the sleep timer offers here, in minutes. -1 is the end of this episode or film. */
    val SLEEP = listOf(-1, 30, 60)
    fun sleepLabel(minutes: Int, episode: Boolean): String = if (minutes < 0) "Stop after this ${if (episode) "episode" else "film"}" else "Stop after $minutes minutes"

    /** The clock on the dark page: "41:07 of 1:52:00". */
    fun place(positionS: Double, durationS: Double): String = if (durationS > 0) "${Moments.clock(positionS)} of ${Moments.clock(durationS)}" else Moments.clock(positionS)
}
