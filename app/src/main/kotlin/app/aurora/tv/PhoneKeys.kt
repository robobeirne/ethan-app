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
 *
 * With [signIn] the page asks for a username and a password instead, and sends them once, on a
 * press. They cross the home network encrypted: the key is in the part of the address after "#",
 * which the phone's camera reads off the screen and no browser ever sends. Each message is numbered at
 * random, so sending twice never uses the same stretch of the cipher.
 */
class PhoneKeys(private val name: String = Brand.NAME, private val signIn: Boolean = false, /** With [signIn]: one box for a secret of this name, in place of the username and password. It arrives as the password. */ private val secretName: String? = null) {
    private val key: String = ByteArray(6).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
    private var server: ServerSocket? = null
    private val typed = MutableStateFlow<String?>(null)

    private val secret: ByteArray = ByteArray(32).also { SecureRandom().nextBytes(it) }
    private val sent = MutableStateFlow<Pair<String, String>?>(null)
    /** The username and password the phone sent last. */
    val login: StateFlow<Pair<String, String>?> = sent

    /** What the phone typed last, or null before it typed anything. */
    val text: StateFlow<String?> = typed

    /** Starts the page on a free port. Returns the address the phone opens, or null with no home network. */
    fun start(host: String? = lanAddress()): String? {
        if (host == null) return null
        val s = server ?: ServerSocket(0).also { server = it; Thread({ serve(it) }, "phone-keys").apply { isDaemon = true }.start() }
        return "http://$host:${s.localPort}/?k=$key" + if (signIn) "#" + hex(secret) else ""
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
            "/" -> send("200 OK", "text/html; charset=utf-8", if (signIn) signInPage().let { p -> if (secretName == null) p else oneBox(p, secretName) } else page())
            "/s" -> {
                val got = if (signIn) open(params["q"].orEmpty(), params["n"]?.toIntOrNull() ?: 0) else null
                if (got == null) send("400 Bad Request", "text/plain", "") else { sent.value = got; send("204 No Content", "text/plain", "") }
            }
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

    /** Reads what the sign-in page sent: a length, then "username, new line, password", under the key and message number [n]. */
    private fun open(q: String, n: Int): Pair<String, String>? {
        if (q.length != 2 * FRAME) return null
        val plain = ChaCha.apply(secret, n, unhex(q) ?: return null)
        val size = (plain[0].toInt() and 0xFF)
        if (size > FRAME - 1) return null
        val text = String(plain, 1, size, Charsets.UTF_8)
        return if ('\n' in text) text.substringBefore('\n') to text.substringAfter('\n') else null
    }

    private fun signInPage(): String = """<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>${esc(name)} sign-in</title><style>body{font:18px system-ui,sans-serif;background:#0d0d12;color:#f5f5f2;margin:0;padding:24px}
h1{font-size:20px;font-weight:600;margin:0 0 6px}p{color:#a8a8b0;margin:0 0 18px;font-size:15px}label{display:block;font-size:15px;margin:0 0 6px}
input{width:100%;box-sizing:border-box;font-size:20px;padding:14px;border-radius:10px;border:1px solid #444;background:#1c1c24;color:#fff;margin:0 0 18px}
button{font-size:18px;font-weight:600;padding:14px 24px;border:0;border-radius:999px;background:#fff;color:#000}</style></head>
<body><h1>Sign in to ${esc(name)}</h1><p>Your Silo username and password go to the TV, encrypted.</p>
<form id="f"><label for="u">Username</label><input id="u" autofocus autocomplete="username" autocapitalize="off" spellcheck="false">
<label for="p">Password</label><input id="p" type="password" autocomplete="current-password"><button>Send to the TV</button></form><p id="m" style="margin-top:18px"></p>
<script>${ChaCha.JS}
var n=0,key=new Uint8Array((location.hash.slice(1).match(/../g)||[]).map(function(h){return parseInt(h,16)}));
document.getElementById('f').addEventListener('submit',function(e){e.preventDefault();var m=document.getElementById('m');
var t=new TextEncoder().encode(document.getElementById('u').value.trim()+'\n'+document.getElementById('p').value);
if(key.length!=32){m.textContent='Scan the code on the TV again.';return}
if(t.length>$FRAME-1){m.textContent='That is too long to send.';return}
var b=new Uint8Array($FRAME);b[0]=t.length;b.set(t,1);n=crypto.getRandomValues(new Uint32Array(1))[0]>>>1;b=chacha(key,n,b);
fetch('/s?k=$key&n='+n+'&q='+Array.from(b).map(function(x){return('0'+x.toString(16)).slice(-2)}).join('')).then(function(r){m.textContent=r.ok?'Sent. Look at the TV.':'The TV did not take it. Scan the new code.'}).catch(function(){m.textContent='The TV did not answer. Is your phone on the same Wi-Fi?'});});</script>
</body></html>"""

    /** The sign-in page with its second box alone, under the name of what is asked for. */
    private fun oneBox(page: String, what: String): String = page
        .replace("${esc(name)} sign-in", esc(what)).replace("Sign in to ${esc(name)}", esc(what)).replace("Your Silo username and password go to the TV, encrypted.", "Paste it here. It goes to the TV, encrypted.")
        .replace(Regex("<label for=\"u\">.*?</label><input id=\"u\"[^>]*>"), "<input id=\"u\" type=\"hidden\">")
        .replace("<label for=\"p\">Password</label><input id=\"p\" type=\"password\" autocomplete=\"current-password\">", "<label for=\"p\">${esc(what)}</label><input id=\"p\" autofocus autocomplete=\"off\" autocapitalize=\"off\" spellcheck=\"false\">")

    companion object {
        /** Every sign-in goes out at this many bytes, so its size tells nothing. */
        const val FRAME = 200

        internal fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
        internal fun unhex(s: String): ByteArray? = runCatching { ByteArray(s.length / 2) { s.substring(2 * it, 2 * it + 2).toInt(16).toByte() } }.getOrNull()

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

/** The ChaCha20 stream (RFC 8439), once here and once as script for the phone's page: older Fire TVs and plain web pages have no cipher of their own. */
internal object ChaCha {
    /** [data] under [key] and message number [n]. The same call turns it back. */
    fun apply(key: ByteArray, n: Int, data: ByteArray): ByteArray {
        fun word(b: ByteArray, i: Int) = (b[i].toInt() and 255) or ((b[i + 1].toInt() and 255) shl 8) or ((b[i + 2].toInt() and 255) shl 16) or ((b[i + 3].toInt() and 255) shl 24)
        val out = data.copyOf()
        for (block in 0..(data.size - 1) / 64) {
            val s = IntArray(16)
            s[0] = 0x61707865; s[1] = 0x3320646e; s[2] = 0x79622d32; s[3] = 0x6b206574
            for (i in 0 until 8) s[4 + i] = word(key, 4 * i)
            s[12] = block; s[13] = n
            val w = s.copyOf()
            fun turn(a: Int, b: Int, c: Int, d: Int) {
                w[a] += w[b]; w[d] = (w[d] xor w[a]).rotateLeft(16); w[c] += w[d]; w[b] = (w[b] xor w[c]).rotateLeft(12)
                w[a] += w[b]; w[d] = (w[d] xor w[a]).rotateLeft(8); w[c] += w[d]; w[b] = (w[b] xor w[c]).rotateLeft(7)
            }
            repeat(10) { turn(0, 4, 8, 12); turn(1, 5, 9, 13); turn(2, 6, 10, 14); turn(3, 7, 11, 15); turn(0, 5, 10, 15); turn(1, 6, 11, 12); turn(2, 7, 8, 13); turn(3, 4, 9, 14) }
            for (i in 0 until 64) { val at = block * 64 + i; if (at < out.size) out[at] = (out[at].toInt() xor ((w[i / 4] + s[i / 4]) ushr (8 * (i % 4)))).toByte() }
        }
        return out
    }

    const val JS = "function chacha(k,n,d){var o=new Uint8Array(d),rl=function(v,c){return(v<<c)|(v>>>(32-c))};for(var b=0;b*64<d.length;b++){" +
        "var s=new Int32Array(16);s[0]=0x61707865;s[1]=0x3320646e;s[2]=0x79622d32;s[3]=0x6b206574;for(var i=0;i<8;i++)s[4+i]=k[4*i]|k[4*i+1]<<8|k[4*i+2]<<16|k[4*i+3]<<24;s[12]=b;s[13]=n;var w=new Int32Array(s);" +
        "var q=function(a,b,c,d){w[a]+=w[b];w[d]=rl(w[d]^w[a],16);w[c]+=w[d];w[b]=rl(w[b]^w[c],12);w[a]+=w[b];w[d]=rl(w[d]^w[a],8);w[c]+=w[d];w[b]=rl(w[b]^w[c],7)};" +
        "for(i=0;i<10;i++){q(0,4,8,12);q(1,5,9,13);q(2,6,10,14);q(3,7,11,15);q(0,5,10,15);q(1,6,11,12);q(2,7,8,13);q(3,4,9,14)}" +
        "for(i=0;i<64&&b*64+i<d.length;i++)o[b*64+i]^=((w[i>>2]+s[i>>2])>>>(8*(i%4)))&255}return o}"
}
