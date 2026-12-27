package app.aurora.stream

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import app.aurora.silo.lounge.CueTrim
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.InterruptedIOException
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream

/** Bytes of a film's file and where they stand in it. */
class Stretch(val at: Long, val bytes: ByteArray) { val end: Long get() = at + bytes.size }

/** What a film's file needs before the first picture: its beginning and its index. [total] is the length of the whole file. */
class KeptIndex(val total: Long, val parts: List<Stretch>) {
    fun over(at: Long): Stretch? = parts.firstOrNull { at >= it.at && at < it.end }
}

/** The file on the server is another one than the one whose index is kept. No second try with the same index helps: the player stops at once and starts again. */
class IndexGone : FileNotFoundException("the film's file has changed since its index was kept")

/**
 * The indexes of the films opened last, on this device: at most [ONE] bytes a film and [ALL] in all, the ones not used
 * for longest go first. They stand in the app's cache, which Android empties when it needs the room.
 */
class IndexShelf(private val dir: File) {
    private fun file(key: String) = File(dir, java.security.MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).take(16).joinToString("") { "%02x".format(it) })

    fun read(key: String): KeptIndex? {
        val f = file(key)
        if (!f.isFile) return null
        return runCatching {
            DataInputStream(InflaterInputStream(f.inputStream().buffered())).use { i ->
                require(i.readInt() == FORM && i.readUTF() == key)
                val total = i.readLong()
                KeptIndex(total, List(i.readInt().also { require(it in 1..MOST_PARTS) }) {
                    val at = i.readLong(); val size = i.readInt()
                    require(at >= 0 && size in 1..KeptFilm.RAW && at + size <= total)
                    Stretch(at, ByteArray(size).also { b -> i.readFully(b) })
                })
            }.also { f.setLastModified(System.currentTimeMillis()) }
        }.getOrElse { f.delete(); null }
    }

    /** True when it was kept. An index over the limit is not: half of one would help nobody. */
    fun write(key: String, index: KeptIndex): Boolean = runCatching {
        if (index.parts.isEmpty() || index.parts.size > MOST_PARTS) return false
        val out = ByteArrayOutputStream()
        DataOutputStream(DeflaterOutputStream(out, Deflater(Deflater.BEST_SPEED))).use { o ->
            o.writeInt(FORM); o.writeUTF(key); o.writeLong(index.total); o.writeInt(index.parts.size)
            index.parts.forEach { o.writeLong(it.at); o.writeInt(it.bytes.size); o.write(it.bytes) }
        }
        if (out.size() > ONE) return false
        dir.mkdirs()
        val f = file(key); val half = File(dir, f.name + ".half")
        half.writeBytes(out.toByteArray())
        if (!half.renameTo(f)) { half.delete(); return false }
        tidy(); true
    }.getOrDefault(false)

    fun forget(key: String) { file(key).delete() }

    private fun tidy() {
        val all = dir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: return
        var sum = 0L
        all.forEach { f -> sum += f.length(); if (sum > ALL) f.delete() }
    }

    companion object {
        const val ONE = 3 * 1024 * 1024
        const val ALL = 100L * 1024 * 1024
        private const val FORM = 0x41495831
        private const val MOST_PARTS = 8
        fun packed(parts: List<Stretch>): Int = ByteArrayOutputStream().also { out -> DeflaterOutputStream(out, Deflater(Deflater.BEST_SPEED)).use { o -> parts.forEach { o.write(it.bytes) } } }.size()
        fun of(context: android.content.Context) = IndexShelf(File(context.cacheDir, "film-index"))
    }
}

/**
 * The film being opened: what of its file is kept from last time, and what this opening reads that is worth keeping.
 * One for each player. A player which outlives one film calls [begin] for each.
 *
 * [shelf] is null where nothing is to be kept. The index is cut down to the picture's entries all the same ([CueTrim]).
 */
@OptIn(UnstableApi::class)
class KeptFilm(private val shelf: IndexShelf?, private val say: (String) -> Unit = {}, private val later: (() -> Unit) -> Unit = { work -> Thread(work, "film-index").apply { isDaemon = true }.start() }) {
    /** One stretch as it is read. */
    internal class Rec(val at: Long) { val out = ByteArrayOutputStream(); var open = true; var cut = false }
    private var uri: Uri? = null
    private var key: String? = null
    private var asked = false
    private var kept: KeptIndex? = null
    private var recs = ArrayList<Rec>()
    private var total = C.LENGTH_UNSET.toLong()
    private var over = true
    private var used = false
    /** Whether the film begins at its own beginning. If not, the player goes elsewhere in the file once it knows the tracks. */
    private var fromTop = true

    /** A new film from [uri]. [key] names its file for good, null keeps nothing of it. */
    @Synchronized fun begin(uri: Uri?, key: String?, startMs: Long) {
        this.uri = uri; this.key = key.takeIf { shelf != null }; asked = false; kept = null; recs = ArrayList(); total = C.LENGTH_UNSET.toLong()
        over = uri == null; used = false; fromTop = startMs <= 0
    }

    /** The first picture is there: what was read before it is put away, and memory is free again. */
    @Synchronized fun shown() {
        if (over) return
        over = true
        val k = key; val s = shelf; val size = total
        // The stretch still open is the film itself, but for one from the top of the file.
        val done = recs.filter { !it.cut && !it.open || it.at == 0L }
        recs = ArrayList()
        val new = !used
        kept = null; used = false
        if (!new || k == null || s == null || size <= 0 || done.none { it.at == 0L }) return
        later {
            val parts = join(done.map { Stretch(it.at, it.out.toByteArray()) }.filter { it.bytes.isNotEmpty() })
            // The index first. Of the beginning, what comes before the film and a little of the film itself.
            var rest = parts.drop(1)
            while (rest.isNotEmpty() && IndexShelf.packed(rest) > IndexShelf.ONE - SPARE) rest = rest - rest.maxBy { it.bytes.size }
            val top = CueTrim.trimWithin(parts.first().bytes)
            var head = top.copyOf(minOf(top.size.toLong(), CueTrim.film(top)?.let { it.toLong() + FILM } ?: top.size.toLong()).toInt())
            val left = IndexShelf.ONE - SPARE - IndexShelf.packed(rest)
            if (IndexShelf.packed(listOf(Stretch(0, head))) > left) head = head.copyOf(minOf(head.size, left))
            val slim = listOf(Stretch(0, head)) + rest
            val ok = s.write(k, KeptIndex(size, slim))
            say("index: " + (if (ok) "kept" else "not kept") + ", ${slim.size} parts, ${slim.sumOf { it.bytes.size } shr 10} KB of ${size shr 20} MB")
        }
    }

    /** What was kept does not fit the file. It goes, and the next opening reads everything from the server. */
    @Synchronized fun forget() { key?.let { k -> shelf?.forget(k) }; kept = null; used = false; asked = true; recs = ArrayList(); over = uri == null }

    /** True while this opening runs on a kept index. */
    val onKept: Boolean @Synchronized get() = used

    @Synchronized internal fun mine(spec: DataSpec) = !over && spec.uri == uri && spec.length == C.LENGTH_UNSET.toLong()
    @Synchronized internal fun index(): KeptIndex? {
        if (!asked) { asked = true; kept = key?.let { shelf?.read(it) }; if (kept != null) { used = true; say("index: from this device, ${kept!!.parts.sumOf { it.bytes.size } shr 10} KB") } }
        return kept
    }
    /** The network answered: how long the file is. */
    @Synchronized internal fun length(whole: Long) {
        val k = kept
        if (k != null && whole > 0 && whole != k.total) { say("index: the file is ${whole shr 20} MB, was ${k.total shr 20} MB. Read again"); throw IndexGone() }
        if (whole > 0) total = whole
    }
    @Synchronized internal fun start(at: Long): Rec? = if (over || kept != null || (key == null && at > 0)) null else Rec(at).also { recs += it }
    @Synchronized internal fun note(rec: Rec?, b: ByteArray, from: Int, n: Int) {
        if (rec == null || over || rec.cut) return
        val room = RAW - rec.out.size()
        rec.out.write(b, from, minOf(n, room))
        if (n > room) rec.cut = true
    }
    @Synchronized internal fun end(rec: Rec?) { rec?.open = false }
    /** The numbers of the picture tracks, once the beginning of the file has been read. */
    @Synchronized internal fun pictures(): Set<Long> = CueTrim.pictures(recs.filter { it.at == 0L }.maxByOrNull { it.out.size() }?.out?.toByteArray() ?: kept?.over(0)?.bytes ?: ByteArray(0))
    /** True where the player is about to leave the place it reads from: it has all it wants here. */
    @Synchronized internal fun leaving() = used && !fromTop && !over

    companion object {
        /** What one stretch holds at most, before it is packed. */
        const val RAW = 6 * 1024 * 1024
        /** How much of the film itself is kept behind its beginning: the player looks at the first pictures and sounds to name the tracks. */
        const val FILM = 1024 * 1024
        private const val SPARE = 32 * 1024
        /** The longest index which is read whole and cut down. */
        const val INDEX = 12L * 1024 * 1024

        internal fun join(parts: List<Stretch>): List<Stretch> {
            val out = ArrayList<Stretch>()
            parts.sortedBy { it.at }.forEach { p ->
                val last = out.lastOrNull()
                when {
                    last == null || p.at > last.end -> out += p
                    p.end > last.end -> out[out.size - 1] = Stretch(last.at, last.bytes + p.bytes.copyOfRange((last.end - p.at).toInt(), p.bytes.size))
                }
            }
            return out
        }
    }
}

/**
 * Reads a film's file, and answers from [film] what is kept of it. Without a kept index the player's three questions
 * before the first picture each go to the server: the beginning, the index at the far end, and the place to start.
 */
@OptIn(UnstableApi::class)
class KeptSource(private val inner: DataSource, private val film: KeptFilm) : DataSource {
    private var spec: DataSpec? = null
    private var at = 0L
    private var held: ByteArray? = null
    private var from = 0
    private var online = false
    private var rec: KeptFilm.Rec? = null

    override fun addTransferListener(transferListener: TransferListener) = inner.addTransferListener(transferListener)

    override fun open(dataSpec: DataSpec): Long {
        spec = dataSpec; at = dataSpec.position; held = null; from = 0; rec = null
        if (!film.mine(dataSpec)) { online = true; return inner.open(dataSpec) }
        val index = film.index()
        val part = index?.over(at)
        if (index != null && part != null) { held = part.bytes; from = (at - part.at).toInt(); online = false; return index.total - at }
        val left = net(dataSpec)
        rec = film.start(at)
        if (at > 0) slim()
        return left
    }

    private fun net(s: DataSpec): Long {
        online = true
        val left = inner.open(s)
        if (left != C.LENGTH_UNSET.toLong()) film.length(s.position + left)
        return left
    }

    /** An index at the far end of the file is read whole and cut down before the player sees it. */
    private fun slim() {
        val pictures = film.pictures()
        if (pictures.isEmpty()) return
        val first = ByteArray(CueTrim.HEAD)
        val n = fill(first, 0)
        val size = CueTrim.length(first, n)
        if (n < first.size || size == null || size > KeptFilm.INDEX || size < first.size) { held = first.copyOf(n); return }
        val whole = first.copyOf(size.toInt())
        val got = fill(whole, n)
        held = if (got == whole.size) CueTrim.trim(whole, pictures) else whole.copyOf(got)
    }
    private fun fill(into: ByteArray, start: Int): Int {
        var n = start
        while (n < into.size) { val r = inner.read(into, n, into.size - n); if (r == C.RESULT_END_OF_INPUT) break; n += r }
        return n
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        held?.let { h ->
            if (from < h.size) {
                val n = minOf(length, h.size - from)
                System.arraycopy(h, from, buffer, offset, n)
                from += n; at += n; film.note(rec, buffer, offset, n)
                return n
            }
            held = null
        }
        if (!online) {
            // Read from memory, the player gets here before it has had time to say that it goes on elsewhere. A request
            // made now would be dropped a moment later, and its connection with it.
            if (film.leaving()) try { Thread.sleep(LEAVE_MS) } catch (e: InterruptedException) { Thread.currentThread().interrupt(); throw InterruptedIOException() }
            net(spec!!.buildUpon().setPosition(at).build())
        }
        val n = inner.read(buffer, offset, length)
        if (n > 0) { at += n; film.note(rec, buffer, offset, n) }
        return n
    }

    override fun getUri(): Uri? = if (online) inner.uri else spec?.uri
    override fun getResponseHeaders(): Map<String, List<String>> = if (online) inner.responseHeaders else emptyMap()
    override fun close() {
        film.end(rec); rec = null; held = null; spec = null
        if (online) { online = false; inner.close() }
    }

    class Factory(private val inner: DataSource.Factory, private val film: KeptFilm) : DataSource.Factory {
        override fun createDataSource(): DataSource = KeptSource(inner.createDataSource(), film)
    }

    companion object { const val LEAVE_MS = 150L }
}
