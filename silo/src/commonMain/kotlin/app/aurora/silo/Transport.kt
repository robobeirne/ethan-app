package app.aurora.silo

/**
 * How the shared core speaks HTTP. Each platform sends requests its own way: OkHttp on Android
 * and the Fire TV, URLSession on iPhone and iPad. Everything else about Silo's API stays common.
 */
interface SiloTransport {
    /** Sends [request]. Throws [kotlinx.io.IOException] when the server can't be reached. Cancelling the coroutine cancels the call. */
    suspend fun send(request: SiloRequest): SiloResponse
}

class SiloRequest(
    val method: String,
    val url: String,
    val headers: List<Pair<String, String>>,
    /** Null for a request with no body. */
    val body: ByteArray? = null,
    val contentType: String? = null,
)

/** An answer whose body has not been read yet. Close it once done. Reading the body touches the network. */
interface SiloResponse : AutoCloseable {
    val code: Int
    val isSuccessful: Boolean get() = code in 200..299
    fun header(name: String): String?
    /** The whole body as UTF-8 text. Blocks on the network: call it off the main thread. */
    fun string(): String
    /** Reads up to [buffer]'s size into it. -1 at the end. Blocks on the network. */
    fun read(buffer: ByteArray): Int
}

/** The scheme and host of [url], or null when it is not an http or https address. */
internal fun schemeAndHost(url: String): Pair<String, String>? {
    val i = url.indexOf("://").takeIf { it > 0 } ?: return null
    val scheme = url.substring(0, i).lowercase()
    if (scheme != "http" && scheme != "https") return null
    val rest = url.substring(i + 3)
    val authority = rest.substringBefore('/').substringBefore('?').substringBefore('#').substringAfterLast('@')
    val host = if (authority.startsWith("[")) authority.substringAfter('[').substringBefore(']')
        else authority.substringBeforeLast(':').takeIf { authority.count { it == ':' } == 1 } ?: authority
    if (host.isBlank() || host.any { it.isWhitespace() }) return null
    return scheme to host.lowercase()
}

/** Percent-encodes [s] for a URL part, as Java's URLEncoder does but with %20 for a space. */
fun urlEncode(s: String): String = buildString {
    for (b in s.encodeToByteArray()) {
        val c = (b.toInt() and 0xFF)
        val ch = c.toChar()
        if (ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' || ch == '.' || ch == '-' || ch == '*' || ch == '_') append(ch)
        else { append('%'); append(HEX[c shr 4]); append(HEX[c and 0xF]) }
    }
}

private const val HEX = "0123456789ABCDEF"
