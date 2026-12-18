package app.aurora.silo

import java.util.Locale

/**
 * Picture subtitles as a file: the Blu-ray subtitle stream (PGS) which Silo cuts out of a film and serves as `.sup`.
 *
 * The file is a run of segments. Each starts with "PG", the time it shows at on a 90 kHz clock, a decode time,
 * a type and a length. The segments from one composition to its end mark make one change of the picture on
 * screen: a subtitle going up, or the screen being cleared.
 *
 * A whole track of a 4K film is 15 to 80 MB, and the server reads the whole film to cut it out. The server's own
 * notes say that read competes with the film being played. So the player asks for a stretch around the place the
 * film is at (`windowed=1`), which the server reads through the file's index, and asks again as the film moves on.
 *
 * When the index does not serve (Silo gives it ten seconds), Silo reads the film itself from the start of the
 * stretch to its end, every byte of picture and sound included. A quarter of an hour of a 4K film is several
 * gigabytes: on the device one such stretch took 118 s and came back empty, and the next two outlasted the
 * player's patience. So a stretch is four minutes, a request ends after [TIMEOUT_MS], and a stretch which does
 * not come is asked for again at growing waits, a set number of times ([WAITS_MS]). Silo also starts cutting
 * the whole track out in the background at the first miss, and serves stretches fast once that is done.
 */
object Sup {
    /** One change of the subtitle picture: when it happens, and its segments without their file headers, as a Matroska file stores them. */
    class Shot(val startUs: Long, val data: ByteArray)

    private const val HEADER = 13
    private const val TYPE_END = 0x80
    private const val TYPE_COMPOSITION = 0x16

    /** The stretch asked for in one request. */
    const val WINDOW_S = 240
    /**
     * The stretch asked for once a request has run out of time. A server with no copy of the track yet reads
     * the film itself for each stretch: on a 4K file 240 s of it took longer than [TIMEOUT_MS], so nothing came.
     * Half the stretch is half the read.
     */
    const val SHORT_WINDOW_S = 120

    /** The stretch to ask for: the short one once the server has been slow. */
    fun windowS(slowServer: Boolean): Int = if (slowServer) SHORT_WINDOW_S else WINDOW_S
    /** A stretch starts this far before the film's place, so a subtitle already up is caught. */
    const val LEAD_S = 30
    /** This close to the end of the stretch held, the next one is asked for. */
    const val RENEW_S = 60

    /** One request for a stretch ends after this long. Leaving ends the server's read of the film for it. */
    const val TIMEOUT_MS = 40_000L
    /**
     * The waits before a stretch which did not come is asked for again. After the last, the viewer is told and the asking stops.
     * About 16 minutes in all: after the first slow stretch the server copies the whole track in the background, and
     * on a 4K film that took longer than the 8 minutes the app waited before (two films on the Cube never showed a subtitle).
     * Once the copy is made, a stretch comes at once.
     */
    val WAITS_MS = longArrayOf(20_000L, 40_000L, 60_000L, 90_000L, 120_000L, 120_000L, 120_000L, 120_000L, 120_000L, 120_000L, 120_000L)
    /** An empty answer which took this long came from a read of the film itself, not from the index. */
    const val SLOW_EMPTY_MS = 10_000L

    /** What one answer to a request for a stretch means. */
    enum class Answer {
        /** Pictures to draw. */
        Pictures,
        /** The stretch holds no subtitle: a quiet part of the film. */
        Quiet,
        /** Nothing usable came: ask again later. */
        NotYet,
    }

    /**
     * Reads one answer: [pictures] found (null when the answer could not be read or did not come), after [tookMs].
     * An empty answer in good time is a quiet stretch. An empty answer after a long read is taken as one only
     * the second time ([emptyBefore]): on the device such an answer came for a stretch full of talk.
     */
    fun answer(pictures: Int?, tookMs: Long, emptyBefore: Boolean): Answer = when {
        pictures == null -> Answer.NotYet
        pictures > 0 -> Answer.Pictures
        tookMs < SLOW_EMPTY_MS || emptyBefore -> Answer.Quiet
        else -> Answer.NotYet
    }

    /** True for an answer which asking again will not change: the server says the file is not there, or not for this viewer. */
    fun final(code: Int): Boolean = code in 400..499 && code != 408 && code != 429

    /** How long to wait before asking again after [failures] in a row. Null when the asking stops. */
    fun waitAfter(failures: Int): Long? = WAITS_MS.getOrNull(failures - 1)

    /** True for a track which arrives as a picture subtitle file. */
    fun isPicture(codec: String?, url: String): Boolean {
        val ext = url.substringBefore('?').substringBefore('#').substringAfterLast('/').substringAfterLast('.', "").lowercase()
        if (ext.isNotEmpty()) return ext == "sup"
        return codec.orEmpty().lowercase().trim() in setOf("pgs", "hdmv_pgs_subtitle", "pgssub")
    }

    /** Where a stretch for a film at [positionS] seconds starts. */
    fun windowStart(positionS: Double): Double = (positionS - LEAD_S).coerceAtLeast(0.0)

    /** The address of the stretch of [url] which starts at [fromS] seconds. */
    fun windowUrl(url: String, fromS: Double, lengthS: Int = WINDOW_S): String {
        val base = url.substringBefore('#')
        val join = if ('?' in base) "&" else "?"
        return base + join + "windowed=1&position=" + String.format(Locale.ROOT, "%.3f", fromS) + "&duration=$lengthS"
    }

    /**
     * How far a stretch is held, in microseconds from its start [fromUs]. A whole answer holds the stretch asked for.
     * One cut off by the clock holds only up to its last picture: what came after it was never read.
     */
    fun heldTo(fromUs: Long, lengthS: Int, whole: Boolean, shots: List<Shot>): Long =
        if (whole || shots.isEmpty()) fromUs + lengthS * 1_000_000L
        else maxOf(fromUs, minOf(fromUs + lengthS * 1_000_000L, shots.last().startUs + 1_000_000L))

    /** The wait before a text subtitle which came back empty is asked for again. */
    const val TEXT_AGAIN_MS = 3_000L

    /** True when a text subtitle answer is worth one more ask: a success with no bytes, on the first try only. */
    fun askAgain(ok: Boolean, bytes: Int?, attempt: Int): Boolean = ok && (bytes ?: 0) == 0 && attempt == 1

    /** How often pictures still streaming in are put to use: the first ones show while the rest of the stretch comes. */
    const val PART_EVERY_MS = 1_000L

    /** True when the pictures read so far are worth splitting again: a second since the last time, and more bytes in. */
    fun partDue(lastMs: Long, nowMs: Long, lastBytes: Long, bytes: Long): Boolean = bytes > lastBytes && nowMs - lastMs >= PART_EVERY_MS

    /** True when a film at [us] needs a new stretch: outside the one held, or close to its end. */
    fun needsWindow(us: Long, fromUs: Long, toUs: Long): Boolean = us < fromUs || us >= toUs - RENEW_S * 1_000_000L

    /** The changes of picture in [bytes], in time order. A segment cut off at the end of the bytes is left out. */
    fun split(bytes: ByteArray): List<Shot> {
        val out = ArrayList<Shot>()
        val set = java.io.ByteArrayOutputStream()
        var pts = -1L
        var at = 0
        while (at + HEADER <= bytes.size) {
            // Not at a segment: step on until the next mark, so one damaged stretch does not lose the rest.
            if (bytes[at] != 'P'.code.toByte() || bytes[at + 1] != 'G'.code.toByte()) { at++; continue }
            val time = u32(bytes, at + 2)
            val type = bytes[at + 10].toInt() and 0xFF
            val size = ((bytes[at + 11].toInt() and 0xFF) shl 8) or (bytes[at + 12].toInt() and 0xFF)
            val end = at + HEADER + size
            if (end > bytes.size) break
            if (pts < 0 || type == TYPE_COMPOSITION) pts = time
            set.write(bytes, at + 10, 3 + size)
            if (type == TYPE_END) {
                out += Shot(pts * 100 / 9, set.toByteArray())
                set.reset(); pts = -1L
            }
            at = end
        }
        out.sortBy { it.startUs }
        return out
    }

    /** The index of the change of picture in force at [us], or -1 before the first. */
    fun at(shots: List<Shot>, us: Long): Int {
        var lo = 0
        var hi = shots.size - 1
        var found = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (shots[mid].startUs <= us) { found = mid; lo = mid + 1 } else hi = mid - 1
        }
        return found
    }

    private fun u32(b: ByteArray, at: Int): Long =
        ((b[at].toLong() and 0xFF) shl 24) or ((b[at + 1].toLong() and 0xFF) shl 16) or ((b[at + 2].toLong() and 0xFF) shl 8) or (b[at + 3].toLong() and 0xFF)
}
