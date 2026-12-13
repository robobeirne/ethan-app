package app.aurora.tv.ui.player

/**
 * The player's own lines in the device log, under one tag, so a wait or a pause on a real TV can be read back
 * with `adb logcat -s AuroraPlayer`. Lines carry states and numbers only: never an address, a title or a token.
 */
object Trace {
    const val TAG = "AuroraPlayer"
    fun say(line: String) { runCatching { android.util.Log.i(TAG, line) } }
}
