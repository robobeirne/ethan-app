package app.aurora.silo.titles

import app.aurora.silo.ScoreShelf
import app.aurora.silo.Trickplay
import app.aurora.silo.TrickplaySheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

/**
 * A film's colours from its first moment to its last: thin bands side by side, each the average colour of the
 * picture at that moment, as 0xRRGGBB. At most [MOST] bands, so a whole film is a few hundred bytes.
 */
class Barcode(val bands: IntArray) {
    val size: Int get() = bands.size

    /** Four letters a band: the 24 bits of its colour, six at a time. */
    fun text(): String = buildString(bands.size * 4) {
        for (c in bands) { append(ABC[c shr 18 and 63]); append(ABC[c shr 12 and 63]); append(ABC[c shr 6 and 63]); append(ABC[c and 63]) }
    }

    override fun equals(other: Any?): Boolean = other is Barcode && other.bands.contentEquals(bands)
    override fun hashCode(): Int = bands.contentHashCode()

    companion object {
        /** Bands at most. More than a television shows apart at the width the strip has. */
        const val MOST = 160
        /** Fewer moments than this say nothing of a film. */
        const val FEWEST = 8
        private const val ABC = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

        /** Reads what [text] wrote. Null for anything else. */
        fun of(text: String): Barcode? {
            if (text.length % 4 != 0 || text.length / 4 !in FEWEST..MOST) return null
            val out = IntArray(text.length / 4)
            for (i in out.indices) {
                var c = 0
                for (k in 0 until 4) { val v = ABC.indexOf(text[i * 4 + k]); if (v < 0) return null; c = c shl 6 or v }
                out[i] = c
            }
            return Barcode(out)
        }

        /**
         * An invented barcode for a title of the demo library, the same one each time for the same [seed]:
         * a dark opening, scenes of a few bands each in two or three colours that belong together, and dark credits.
         */
        fun demo(seed: String): Barcode {
            var s = 0x2545F491L
            for (ch in seed) s = (s * 31 + ch.code) and 0x7FFFFFFFL
            fun next(n: Int): Int { s = (s * 1103515245L + 12345L) and 0x7FFFFFFFL; return ((s shr 8) % n).toInt() }
            // Two colours a film keeps coming back to, and a third for its odd scenes.
            val warm = next(60)
            val hues = intArrayOf(warm, (warm + 150 + next(60)) % 360, (warm + 300 + next(40)) % 360)
            val out = IntArray(MOST)
            var i = 0
            while (i < MOST) {
                val run = 2 + next(9)
                val pick = next(10)
                val hue = hues[if (pick < 5) 0 else if (pick < 9) 1 else 2] + next(24) - 12
                val sat = 0.25f + next(45) / 100f
                val light = 0.16f + next(42) / 100f
                for (k in 0 until run) {
                    if (i >= MOST) break
                    // The film opens out of the dark and ends in its credits.
                    val edge = if (i < 3) 0.35f + i * 0.2f else if (i >= MOST - 7) 0.18f else 1f
                    out[i++] = hsl(hue, sat * edge, (light + (next(7) - 3) / 100f).coerceIn(0.04f, 0.8f) * edge)
                }
            }
            return Barcode(out)
        }

        private fun hsl(hue: Int, s: Float, l: Float): Int {
            val h = ((hue % 360) + 360) % 360
            val c = (1f - kotlin.math.abs(2f * l - 1f)) * s
            val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
            val m = l - c / 2f
            val (r, g, b) = when (h / 60) { 0 -> Triple(c, x, 0f); 1 -> Triple(x, c, 0f); 2 -> Triple(0f, c, x); 3 -> Triple(0f, x, c); 4 -> Triple(x, 0f, c); else -> Triple(c, 0f, x) }
            fun part(v: Float) = ((v + m) * 255f + 0.5f).toInt().coerceIn(0, 255)
            return part(r) shl 16 or (part(g) shl 8) or part(b)
        }
    }
}

/** One sheet of seek thumbnails, read small: [argb] holds [width] times [height] pixels, row by row. */
class SheetPixels(val width: Int, val height: Int, val argb: IntArray)

/**
 * Makes a [Barcode] from the seek thumbnails Silo serves. The sheets are read one after the other, each at a fraction
 * of its size, and let go before the next: a Fire TV Stick has little memory, and a whole sheet takes over 20 MB of it.
 */
object BarcodeMaker {
    /** A tile this many pixels wide says as much of its colour as the whole of it. */
    private const val ENOUGH = 32
    /** Pixels read along each side of a tile at most. */
    private const val LOOKS = 24

    /** One band's tile: where it stands on its sheet. */
    class Tile(val band: Int, val column: Int, val row: Int)

    /** How many times smaller than the file a sheet is read: 8 for tiles of 320 pixels, which come out 40 wide. */
    fun shrink(t: Trickplay): Int { var s = 1; while (s < 8 && t.width / (s * 2) >= ENOUGH) s *= 2; return s }

    /** How many bands [t] gives: one a thumbnail, up to [Barcode.MOST]. 0 for a file too short, or sheets that make no sense. */
    fun bands(t: Trickplay): Int =
        if (t.count < Barcode.FEWEST || t.columns <= 0 || t.rows <= 0 || t.width <= 0 || t.height <= 0) 0 else minOf(Barcode.MOST, t.count)

    /** The tiles the bands are read from, evenly through the film, sheet by sheet in the film's order. */
    fun plan(t: Trickplay): List<Pair<TrickplaySheet, List<Tile>>> {
        val n = bands(t)
        if (n == 0) return emptyList()
        val perSheet = t.columns * t.rows
        val bySheet = LinkedHashMap<Int, MutableList<Tile>>()
        for (b in 0 until n) {
            val i = ((b + 0.5) * t.count / n).toInt().coerceIn(0, t.count - 1)
            bySheet.getOrPut(i / perSheet) { mutableListOf() } += Tile(b, i % t.columns, (i % perSheet) / t.columns)
        }
        return bySheet.mapNotNull { (index, tiles) -> t.sheets.firstOrNull { it.index == index }?.let { it to tiles } }
    }

    /**
     * The barcode of [t]. [read] gives one sheet, made smaller by about the factor it is told; the sheet before is
     * no longer held when it is asked for the next. Null when a sheet cannot be read: the next playing tries again.
     */
    suspend fun make(t: Trickplay, read: suspend (TrickplaySheet, Int) -> SheetPixels?): Barcode? {
        val n = bands(t)
        val plan = plan(t)
        if (n == 0 || plan.sumOf { it.second.size } != n) return null
        val by = shrink(t)
        val out = IntArray(n) { -1 }
        for ((sheet, tiles) in plan) {
            val px = read(sheet, by) ?: return null
            for (tile in tiles) out[tile.band] = average(px, t, tile)
            yield()
        }
        // A tile cut off the foot of a short last sheet takes the colour of the moment before it.
        if (out.count { it < 0 } > n / 4) return null
        for (i in out.indices) if (out[i] < 0) out[i] = (i - 1 downTo 0).firstOrNull { out[it] >= 0 }?.let { out[it] } ?: out.first { it >= 0 }
        return Barcode(out)
    }

    /** The mean colour of one tile of [px], or -1 where the sheet does not reach it. */
    internal fun average(px: SheetPixels, t: Trickplay, tile: Tile): Int {
        // One scale for both sides, taken from the width: the last sheet of a film may be cut short at its foot.
        val scale = px.width.toDouble() / (t.columns * t.width)
        var x0 = (tile.column * t.width * scale).toInt()
        var x1 = minOf(px.width, ((tile.column + 1) * t.width * scale).toInt())
        var y0 = (tile.row * t.height * scale).toInt()
        var y1 = minOf(px.height, ((tile.row + 1) * t.height * scale).toInt())
        // A pixel in from each side: where a sheet was made smaller, the neighbours run into the edge.
        if (x1 - x0 > 8) { x0++; x1-- }
        if (y1 - y0 > 8) { y0++; y1-- }
        if (x1 <= x0 || y1 <= y0 || px.argb.size < px.width * px.height) return -1
        val stepX = maxOf(1, (x1 - x0) / LOOKS)
        val stepY = maxOf(1, (y1 - y0) / LOOKS)
        var r = 0L; var g = 0L; var b = 0L; var count = 0
        var y = y0
        while (y < y1) {
            var x = x0
            val row = y * px.width
            while (x < x1) {
                val c = px.argb[row + x]
                r += c shr 16 and 255; g += c shr 8 and 255; b += c and 255; count++
                x += stepX
            }
            y += stepY
        }
        return ((r / count).toInt() shl 16) or ((g / count).toInt() shl 8) or (b / count).toInt()
    }
}

/**
 * The barcodes this device has made, one a title, in a small file: a film's is worked out once.
 * [kept] counts up with each new one, so a page that shows one can look again.
 */
class Barcodes(private val shelf: ScoreShelf) {
    private val lock = Mutex()
    private var book: LinkedHashMap<String, Barcode>? = null
    private val count = MutableStateFlow(0)
    val kept: StateFlow<Int> = count
    private val making = HashSet<String>()

    /** The barcode kept for the title [id], or null. */
    suspend fun of(id: String): Barcode? = lock.withLock { open()[id] }

    suspend fun keep(id: String, code: Barcode) {
        if (id.isEmpty() || id.any { it == '|' || it == '\n' || it == '\r' }) return
        lock.withLock {
            val m = open()
            m.remove(id); m[id] = code
            withContext(Dispatchers.IO) { if (m.size > MOST) { while (m.size > MOST - MOST / 5) m.remove(m.keys.first()); shelf.write(m.lines()) } else shelf.append("$id|${code.text()}\n") }
        }
        count.value++
    }

    /**
     * Makes and keeps the barcode of [id] unless it is kept already, or is being made this moment. [make] runs off the main thread.
     * Returns the barcode, or null when there is none to be had now.
     */
    suspend fun ensure(id: String, make: suspend () -> Barcode?): Barcode? {
        of(id)?.let { return it }
        lock.withLock { if (!making.add(id)) return null }
        return try { withContext(Dispatchers.Default) { make() }?.also { keep(id, it) } } finally { withContext(kotlinx.coroutines.NonCancellable) { lock.withLock { making.remove(id) } } }
    }

    private suspend fun open(): LinkedHashMap<String, Barcode> = book ?: withContext(Dispatchers.IO) {
        LinkedHashMap<String, Barcode>().also { m ->
            shelf.read()?.lineSequence()?.forEach { line ->
                val at = line.indexOf('|')
                if (at <= 0) return@forEach
                val code = Barcode.of(line.substring(at + 1).trim()) ?: return@forEach
                val id = line.substring(0, at)
                m.remove(id); m[id] = code
            }
        }
    }.also { book = it }

    private fun Map<String, Barcode>.lines() = entries.joinToString("") { (id, c) -> "$id|${c.text()}\n" }

    companion object {
        /** Titles kept at most: about 650 bytes each. */
        const val MOST = 500
    }
}
