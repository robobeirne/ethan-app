package app.aurora.tv

import app.aurora.silo.openEvents


import app.aurora.silo.NotificationItem
import app.aurora.silo.SiloClient
import app.aurora.silo.SiloJson
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.screens.notificationText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/** What one events frame asks the app to do. */
sealed interface LiveAction {
    /** Progress, watched, My List or a dismissal changed on another screen or device: reload Home. */
    data object Home : LiveAction
    data class Notification(val item: NotificationItem?) : LiveAction
    data object NotificationRead : LiveAction
    data object Settings : LiveAction
    /** Access changed: refetch, then a fresh ticket at once. */
    data object Reconnect : LiveAction
}

/** Reads one text frame from /events/ws. Unknown frames and events mean nothing. */
fun liveAction(text: String): LiveAction? {
    val o = runCatching { SiloJson.parseToJsonElement(text).jsonObject }.getOrNull() ?: return null
    fun JsonObject.s(k: String) = this[k]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
    if (o.s("type") == "access_changed") return LiveAction.Reconnect
    if (o.s("type") != "event") return null
    val data = runCatching { o["data"]?.jsonObject }.getOrNull()
    return when (o.s("event")) {
        "user_state.changed" -> {
            val change = data?.s("change")
            val stopped = data?.get("playback_stopped")?.let { runCatching { it.jsonPrimitive.booleanOrNull }.getOrNull() } == true
            // Plain progress ticks arrive every few seconds while someone watches: only a stop matters.
            if (change == "progress" && !stopped) null else LiveAction.Home
        }
        "notification.created" -> LiveAction.Notification(data?.let { runCatching { SiloJson.decodeFromJsonElement(NotificationItem.serializer(), it) }.getOrNull() })
        "notification.read" -> LiveAction.NotificationRead
        "user_settings.changed" -> LiveAction.Settings
        else -> null
    }
}

/**
 * Silo's events socket while the app is on screen. Each ticket is good for one connection of
 * at most five minutes, so a closed socket mints a new one. Failures back off from one second
 * to thirty. Stops when the app leaves the screen and in the demo library.
 */
class LiveEvents(private val scope: CoroutineScope, private val silo: () -> SiloClient?, private val onAction: (LiveAction) -> Unit) {
    private var job: Job? = null
    @Volatile private var socket: WebSocket? = null

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            var wait = 1_000L
            while (true) {
                val c = silo() ?: return@launch
                val ticket = runCatching { c.eventsTicket() }.getOrNull()
                if (ticket == null) { delay(wait); wait = (wait * 2).coerceAtMost(30_000); continue }
                val closed = kotlinx.coroutines.CompletableDeferred<Int>()
                val opened = System.currentTimeMillis()
                socket = c.openEvents(ticket, CHANNELS, object : WebSocketListener() {
                    override fun onMessage(webSocket: WebSocket, text: String) { liveAction(text)?.let(onAction) }
                    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(1000, null); closed.complete(code) }
                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { closed.complete(code) }
                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { closed.complete(-1) }
                })
                val code = try { closed.await() } finally { socket?.cancel(); socket = null }
                when {
                    code == 4002 -> return@launch // credential gone: sign-in handles it
                    code == 4001 || code == 4003 -> wait = 1_000L // access changed or lifetime ended: reconnect now
                    System.currentTimeMillis() - opened > 60_000 -> wait = 1_000L
                    else -> { delay(wait); wait = (wait * 2).coerceAtMost(30_000) }
                }
                if (code == 4004) delay(5_000)
            }
        }
    }

    fun stop() {
        job?.cancel(); job = null
        socket?.close(1000, null); socket = null
    }

    companion object { val CHANNELS = listOf("user_state", "user_settings", "notifications") }
}
