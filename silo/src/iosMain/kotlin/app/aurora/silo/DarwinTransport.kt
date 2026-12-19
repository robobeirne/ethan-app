@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package app.aurora.silo

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.io.IOException
import platform.Foundation.NSData
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionConfiguration
import platform.Foundation.create
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.setHTTPBody
import platform.Foundation.setHTTPMethod
import platform.Foundation.setValue
import platform.posix.memcpy
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Silo over URLSession, for iPhone and iPad. The whole answer arrives in memory before [send]
 * returns: Silo's API answers are small, and video goes to the player by its own address.
 */
class DarwinTransport(private val session: NSURLSession = defaultSession()) : SiloTransport {

    override suspend fun send(request: SiloRequest): SiloResponse = suspendCancellableCoroutine { cont ->
        val url = NSURL.URLWithString(request.url)
        if (url == null) {
            cont.resumeWithException(IOException("Not a web address: ${request.url}"))
            return@suspendCancellableCoroutine
        }
        val r = NSMutableURLRequest.requestWithURL(url)
        r.setHTTPMethod(request.method)
        request.headers.forEach { (k, v) -> r.setValue(v, forHTTPHeaderField = k) }
        request.contentType?.let { r.setValue(it, forHTTPHeaderField = "Content-Type") }
        request.body?.let { r.setHTTPBody(it.toNSData()) }
        val task = session.dataTaskWithRequest(r) { data, response, error ->
            when {
                error != null -> cont.resumeWithException(IOException(error.localizedDescription))
                response !is NSHTTPURLResponse -> cont.resumeWithException(IOException("The server sent no web answer."))
                else -> cont.resume(DarwinAnswer(response, data?.toByteArray() ?: ByteArray(0)))
            }
        }
        cont.invokeOnCancellation { task.cancel() }
        task.resume()
    }

    companion object {
        fun defaultSession(): NSURLSession {
            val c = NSURLSessionConfiguration.defaultSessionConfiguration
            c.timeoutIntervalForRequest = 45.0 // playback start can wait for a transcoder
            c.timeoutIntervalForResource = 120.0
            c.HTTPShouldSetCookies = false
            return NSURLSession.sessionWithConfiguration(c)
        }
    }
}

private class DarwinAnswer(private val res: NSHTTPURLResponse, private val body: ByteArray) : SiloResponse {
    private var at = 0
    override val code: Int = res.statusCode.toInt()
    override fun header(name: String): String? = res.valueForHTTPHeaderField(name)
    override fun string(): String = body.decodeToString()
    override fun read(buffer: ByteArray): Int {
        if (at >= body.size) return -1
        val n = minOf(buffer.size, body.size - at)
        body.copyInto(buffer, 0, at, at + n)
        at += n
        return n
    }
    override fun close() {}
}

/** A client over URLSession: the way the iOS app makes one. */
fun SiloClient(store: SessionStore, info: ClientInfo): SiloClient = SiloClient(store, info, DarwinTransport())

internal fun ByteArray.toNSData(): NSData = if (isEmpty()) NSData() else usePinned {
    NSData.create(bytes = it.addressOf(0), length = size.toULong())
}

internal fun NSData.toByteArray(): ByteArray {
    val n = length.toInt()
    val out = ByteArray(n)
    if (n > 0) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}
