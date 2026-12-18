package app.aurora.tv

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.SecureRandom
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Typing on a phone for the search box (0.47). A small web page served by the Fire TV on the home
 * network: the phone scans the QR code, types, and each letter reaches the search box at once.
 * It runs only while asked for, answers only requests carrying its random key, and takes nothing
 * but up to [MAX] characters of search text.
 */
class PhoneKeys(private val name: String = Brand.NAME) {
    private val key: String = ByteArray(6).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
    private var server: ServerSocket? = null
    private val typed = MutableStateFlow<String?>(null)

    /** What the phone typed last, or null before it typed anything. */
    val text: StateFlow<String?> = typed

    /** Starts the page on a free port. Returns the address the phone opens, or null with no home network. */
    fun start(host: String? = lanAddress()): String? {
        if (host == null) return null
        val s = server ?: ServerSocket(0).also { server = it; Thread({ serve(it) }, "phone-keys").apply { isDaemon = true }.start() }
        return "http://$host:${s.localPort}/?k=$key"
    }

    fun stop() { runCatching { server?.close() }; server = null }

    private fun serve(s: ServerSocket) {
        while (!s.isClosed) {
            val c = runCatching { s.accept() }.getOrNull() ?: break
            Thread({ runCatching { answer(c) }; runCatching { c.close() } }, "phone-keys-call").apply { isDaemon = true }.start()
        }
    }

    private fun answer(c: Socket) {
        c.soTimeout = 5_000
        val reader = BufferedReader(InputStreamReader(c.getInputStream(), Charsets.UTF_8))
        val line = reader.readLine()?.take(2_048) ?: return
        // Headers are read and dropped: only the request line matters.
        var headers = 0
        while (headers++ < 60) { val h = reader.readLine() ?: break; if (h.isEmpty()) break }
        val target = line.split(' ').getOrNull(1).orEmpty()
        val path = target.substringBefore('?')
        val params = target.substringAfter('?', "").split('&').filter { '=' in it }
            .associate { it.substringBefore('=') to runCatching { URLDecoder.decode(it.substringAfter('='), "UTF-8") }.getOrDefault("") }
        val out = c.getOutputStream()
        fun send(code: String, type: String, body: String) {
            val bytes = body.toByteArray(Charsets.UTF_8)
            out.write("HTTP/1.1 $code\r\nContent-Type: $type\r\nContent-Length: ${bytes.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
            out.write(bytes); out.flush()
        }
        if (params["k"] != key) return send("403 Forbidden", "text/plain", "This code has expired. Scan the new one on the TV.")
        when (path) {
            "/" -> send("200 OK", "text/html; charset=utf-8", page())
            "/t" -> { typed.value = params["q"].orEmpty().take(MAX); send("204 No Content", "text/plain", "") }
            else -> send("404 Not Found", "text/plain", "")
        }
    }

    private fun page(): String = """<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>${esc(name)} search</title><style>body{font:18px system-ui,sans-serif;background:#0d0d12;color:#f5f5f2;margin:0;padding:24px}
h1{font-size:20px;font-weight:600;margin:0 0 6px}p{color:#a8a8b0;margin:0 0 18px;font-size:15px}
input{width:100%;box-sizing:border-box;font-size:22px;padding:14px;border-radius:10px;border:1px solid #444;background:#1c1c24;color:#fff}</style></head>
<body><h1>Search on ${esc(name)}</h1><p>Type here. The TV follows each letter.</p>
<input id="q" maxlength="$MAX" autofocus autocomplete="off" autocapitalize="off" spellcheck="false" placeholder="Titles, people, genres">
<script>var q=document.getElementById('q');q.addEventListener('input',function(){fetch('/t?k=$key&q='+encodeURIComponent(q.value)).catch(function(){});});q.focus();</script>
</body></html>"""

    companion object {
        /** The longest search the TV takes, as on its own keyboard. */
        const val MAX = 60

        private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

        /** The Fire TV's address on the home network: Wi-Fi or Ethernet, IPv4, never the loopback. */
        fun lanAddress(): String? = runCatching {
            NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback && !it.isVirtual }
                .flatMap { it.inetAddresses.toList() }.filterIsInstance<Inet4Address>()
                .sortedByDescending { it.isSiteLocalAddress }.firstOrNull()?.hostAddress
        }.getOrNull()
    }
}
