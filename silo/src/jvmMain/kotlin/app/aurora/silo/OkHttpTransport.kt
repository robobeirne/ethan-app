package app.aurora.silo

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.IOException
import java.io.InputStream
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resumeWithException

/** Silo over OkHttp, for Android and the Fire TV. [http] is shared with images and playback. */
class OkHttpTransport(val http: OkHttpClient = OkHttpClient()) : SiloTransport {
    override suspend fun send(request: SiloRequest): SiloResponse {
        val b = Request.Builder().url(request.url)
        request.headers.forEach { (k, v) -> b.header(k, v) }
        val body = request.body?.toRequestBody(request.contentType?.toMediaTypeOrNull())
        b.method(request.method, body)
        return OkHttpAnswer(http.newCall(b.build()).await())
    }
}

private class OkHttpAnswer(private val res: Response) : SiloResponse {
    private var stream: InputStream? = null
    override val code: Int get() = res.code
    override fun header(name: String): String? = res.header(name)
    override fun string(): String = res.body.string()
    /** An answer closed by another thread in the middle of a read makes OkHttp throw an IllegalStateException. Here it is a connection that ended. */
    override fun read(buffer: ByteArray): Int = try {
        (stream ?: res.body.byteStream().also { stream = it }).read(buffer)
    } catch (e: IllegalStateException) {
        throw IOException("The connection was closed", e)
    }
    override fun close() = res.close()
}

/** A client over OkHttp: the way the Android apps make one. */
fun SiloClient(store: SessionStore, info: ClientInfo, http: OkHttpClient = OkHttpClient()): SiloClient =
    SiloClient(store, info, OkHttpTransport(http))

/**
 * Opens Silo's live events socket. The ticket rides in the subprotocol list, never in the URL.
 * The socket lives at most [EventsTicket.maxConnectionSeconds]; open a new one with a fresh ticket after.
 */
fun SiloClient.openEvents(ticket: EventsTicket, channels: List<String>, listener: WebSocketListener): WebSocket {
    val (url, headers) = eventsRequest(ticket, channels)
    val b = Request.Builder().url(url)
    headers.forEach { (k, v) -> b.header(k, v) }
    return ((transport as? OkHttpTransport)?.http ?: OkHttpClient()).newWebSocket(b.build(), listener)
}

/** Suspends until OkHttp answers; cancelling the coroutine cancels the call. */
suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    enqueue(object : Callback {
        // Cancelled when the answer was already on its way: nobody reads it. Closing it reads what is left of it, and this
        // runs where the one who asked ran, on Android the main thread, where a read of the network ends the app.
        override fun onResponse(call: Call, response: Response) { cont.resume(response) { _, r, _ -> Dispatchers.IO.dispatch(EmptyCoroutineContext) { runCatching { r.close() } } } }
        override fun onFailure(call: Call, e: IOException) { cont.resumeWithException(e) }
    })
    cont.invokeOnCancellation { runCatching { cancel() } }
}
