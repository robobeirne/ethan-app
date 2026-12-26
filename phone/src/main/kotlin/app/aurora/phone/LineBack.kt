package app.aurora.phone

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * When to ask a server again that went out of reach. A connection that comes back is told by the device and
 * tried at once. A server that was away while the device kept its connection tells nothing, so it is asked a few
 * times, further and further apart, and then left in peace: Try again and the next connection still work.
 */
internal object LineBack {
    val PAUSES = listOf(5, 10, 20, 40, 60, 60, 120, 120, 300)
    /** A connection just found needs a moment before it carries anything. It also keeps one that comes and goes from asking all the time. */
    const val SETTLE_MS = 1_500L

    /** The rest before the next try, after [tries] without luck. Null: no more by the clock. */
    fun pause(tries: Int): Long? = PAUSES.getOrNull(tries)?.let { it * 1000L }

    /** Returns when it is time to try: true when a connection came, false when the pause is over. With no [pause] only a connection ends it. */
    suspend fun wait(context: Context, pause: Long?): Boolean {
        val net = context.getSystemService(ConnectivityManager::class.java) ?: run { delay(pause ?: Long.MAX_VALUE); return false }
        val came = Channel<Unit>(Channel.CONFLATED)
        // The device names the connection there is as soon as it is asked: only another one, or the same one after it was lost, counts.
        var had: Network? = net.activeNetwork
        val watch = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { if (network != had) { had = network; came.trySend(Unit) } }
            override fun onLost(network: Network) { had = null }
        }
        val told = runCatching { net.registerDefaultNetworkCallback(watch) }.isSuccess
        try {
            val back = if (pause == null) { came.receive(); true } else withTimeoutOrNull(pause) { came.receive(); true } ?: false
            if (back) delay(SETTLE_MS)
            return back
        } finally { if (told) runCatching { net.unregisterNetworkCallback(watch) } }
    }
}
