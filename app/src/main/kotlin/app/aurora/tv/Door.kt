package app.aurora.tv

/**
 * Who is watching, asked as the app opens and after a long break. The question stands for the television, not for a
 * profile: Settings, Profiles and kids holds it. A profile with a PIN is asked for the PIN whatever the setting says.
 */
object Door {
    const val EVERY = "start"
    const val BREAK = "break"
    const val NEVER = "never"
    /** Away this long, the one who comes back may be somebody else. */
    const val AWAY_MS = 2 * 3_600_000L
    val choices = listOf(EVERY to "Every start", BREAK to "After a break", NEVER to "Never")

    /**
     * What stands before the pages: nothing, the PIN of the one who watched last, or the question who it is.
     * [typed]: the PIN was typed since the app started. [shut] is a television in Simple mode or Kids mode: nobody is asked there, since the answer would be a way out.
     */
    enum class Asks { Nothing, Pin, Who }

    fun asks(choice: String, people: Int, hasPin: Boolean, typed: Boolean, shut: Boolean, cold: Boolean, awayMs: Long): Asks {
        val long = awayMs >= AWAY_MS
        val pin = hasPin && (cold && !typed || long)
        val who = !shut && people > 1 && when (choice) { EVERY -> cold || long; NEVER -> false; else -> long }
        return when { who -> Asks.Who; pin -> Asks.Pin; else -> Asks.Nothing }
    }
}
