package app.aurora.silo.lounge

/**
 * The index of a Matroska film ("Cues"), cut down to what the player uses.
 *
 * The index says where in the file each second stands. Many files list every line of every subtitle in it as well: for
 * one film that made 2.9 MB, which the player reads almost byte by byte before the first picture. To find a place it
 * only asks for the picture's own entries. Here the others go, and what is left is filled up with an empty element of
 * the same length, which the player skips in one step. No byte behind the index moves, so every place in it holds.
 *
 * Anything which does not read as expected leaves the index as it was.
 */
object CueTrim {
    private const val SEGMENT = 0x18538067L
    private const val CLUSTER = 0x1F43B675L
    private const val TRACKS = 0x1654AE6BL
    private const val ENTRY = 0xAEL
    private const val NUMBER = 0xD7L
    private const val TYPE = 0x83L
    private const val CUES = 0x1C53BB6BL
    private const val POINT = 0xBBL
    private const val PLACES = 0xB7L
    private const val TRACK = 0xF7L
    private const val VOID = 0xEC
    /** The first bytes of an index, whole: name and length. */
    const val HEAD = 12

    /** What a kept index is filed under: the server, the file on it, and its size, which changes with the file. */
    fun key(server: String?, v: app.aurora.silo.Version): String? = server?.let { "$it|${v.fileId}|${v.fileSize ?: 0}" }

    /** One element: its name, and where its content begins and ends. [end] is -1 for a length the file leaves open. */
    private class Part(val id: Long, val from: Int, val end: Long)

    private fun part(b: ByteArray, at: Int, limit: Int): Part? {
        if (at >= limit) return null
        val n = width(b[at]) ?: return null
        if (n > 4 || at + n >= limit) return null
        val id = number(b, at, n)
        val at2 = at + n
        val m = width(b[at2]) ?: return null
        if (at2 + m > limit) return null
        val size = number(b, at2, m) and ((1L shl (7 * m)) - 1)
        val open = size == (1L shl (7 * m)) - 1
        val from = at2 + m
        return Part(id, from, if (open) -1 else from + size)
    }

    /** How many bytes the number beginning with [first] takes. */
    private fun width(first: Byte): Int? { val v = first.toInt() and 0xFF; for (i in 0..7) if (v and (0x80 shr i) != 0) return i + 1; return null }
    private fun number(b: ByteArray, at: Int, n: Int): Long { var v = 0L; for (i in 0 until n) v = (v shl 8) or (b[at + i].toLong() and 0xFF); return v }

    /** The numbers of the picture tracks, from the beginning of the file. Empty when it does not say, or is no Matroska file. */
    fun pictures(head: ByteArray): Set<Long> {
        val out = LinkedHashSet<Long>()
        walk(head) { _, p ->
            if (p.id == TRACKS && p.end in 0..head.size.toLong()) {
                var t = p.from
                while (t < p.end) {
                    val e = part(head, t, p.end.toInt()) ?: return out
                    if (e.end < 0 || e.end > p.end) return out
                    if (e.id == ENTRY) {
                        var number: Long? = null; var type: Long? = null
                        var f = e.from
                        while (f < e.end) {
                            val x = part(head, f, e.end.toInt()) ?: break
                            if (x.end < 0 || x.end > e.end) break
                            if (x.end - x.from in 1..8) when (x.id) { NUMBER -> number = number(head, x.from, (x.end - x.from).toInt()); TYPE -> type = number(head, x.from, (x.end - x.from).toInt()) }
                            f = x.end.toInt()
                        }
                        if (type == 1L) number?.let { out += it }
                    }
                    t = e.end.toInt()
                }
            }
            p.id == TRACKS || p.id == CLUSTER
        }
        return out
    }

    /** Where the film itself begins in [head], the beginning of its file. Null when [head] does not reach it, or for another kind of file. */
    fun film(head: ByteArray): Int? { var place: Int? = null; walk(head) { at, p -> if (p.id == CLUSTER) place = at; p.id == CLUSTER }; return place }

    /** [head] with an index that stands before the film cut down in the same way. */
    fun trimWithin(head: ByteArray): ByteArray {
        val pictures = pictures(head)
        if (pictures.isEmpty()) return head
        var out = head
        walk(head) { at, p ->
            if (p.id == CUES && p.end in 0..head.size.toLong()) out = head.copyOf().also { trim(head.copyOfRange(at, p.end.toInt()), pictures).copyInto(it, at) }
            p.id == CUES || p.id == CLUSTER
        }
        return out
    }

    /** Goes through the large elements of the file until [seen] says it has what it wants, or [head] ends. */
    private inline fun walk(head: ByteArray, seen: (Int, Part) -> Boolean) {
        var at = 0
        var inside = false
        while (true) {
            val p = part(head, at, head.size) ?: return
            if (!inside && p.id == SEGMENT) { inside = true; at = p.from; continue }
            if (seen(at, p) || p.end < 0 || p.end > head.size) return
            at = p.end.toInt()
        }
    }

    /** How long the index beginning with [first] is, its name and length included. Null when this is no index. */
    fun length(first: ByteArray, have: Int = first.size): Long? = part(first, 0, minOf(have, first.size))?.takeIf { it.id == CUES && it.end >= 0 }?.end

    /** The index in [cues] with the entries of the [pictures] tracks alone, exactly as long as before. The same array when nothing goes. */
    fun trim(cues: ByteArray, pictures: Set<Long>): ByteArray {
        if (pictures.isEmpty()) return cues
        val whole = part(cues, 0, cues.size)?.takeIf { it.id == CUES && it.end == cues.size.toLong() } ?: return cues
        val out = ByteArray(cues.size)
        cues.copyInto(out, 0, 0, whole.from)
        var to = whole.from
        var at = whole.from
        while (at < cues.size) {
            val p = part(cues, at, cues.size) ?: return cues
            if (p.end < 0 || p.end > cues.size) return cues
            if (p.id == POINT && (names(cues, p, pictures) ?: return cues)) { cues.copyInto(out, to, at, p.end.toInt()); to += p.end.toInt() - at }
            at = p.end.toInt()
        }
        val left = cues.size - to
        // An index without a line for the picture is used as it is. An empty element takes two bytes at least.
        if (to == whole.from || left < 2) return cues
        out[to] = VOID.toByte()
        if (left - 2 < 127) out[to + 1] = (0x80 or (left - 2)).toByte()
        else { val size = (left - 9).toLong(); out[to + 1] = 1; for (i in 0 until 7) out[to + 2 + i] = (size shr (8 * (6 - i))).toByte() }
        return out
    }

    /** Whether this entry places one of the [pictures]. Null when it does not read. */
    private fun names(b: ByteArray, point: Part, pictures: Set<Long>): Boolean? {
        var f = point.from
        val end = point.end.toInt()
        while (f < end) {
            val x = part(b, f, end) ?: return null
            if (x.end < 0 || x.end > end) return null
            if (x.id == PLACES) {
                var g = x.from
                while (g < x.end) {
                    val y = part(b, g, x.end.toInt()) ?: return null
                    if (y.end < 0 || y.end > x.end) return null
                    if (y.id == TRACK && y.end - y.from in 1..8 && number(b, y.from, (y.end - y.from).toInt()) in pictures) return true
                    g = y.end.toInt()
                }
            }
            f = x.end.toInt()
        }
        return false
    }
}
