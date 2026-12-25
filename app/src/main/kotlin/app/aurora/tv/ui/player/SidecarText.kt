@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package app.aurora.tv.ui.player

import android.os.Handler
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.text.Cue
import androidx.media3.extractor.text.CuesWithTiming
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.SubtitleParser
import androidx.media3.ui.SubtitleView
import androidx.media3.extractor.text.pgs.PgsParser
import app.aurora.silo.SubtitleForm
import app.aurora.silo.Sup
import app.aurora.silo.SubtitleTrack
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException

/**
 * Subtitle files drawn by the app, beside the film and never in its way.
 *
 * Handed to Media3 as part of the film, a subtitle file joins the film's own loading. Media3 reads on only for
 * the source furthest behind (CompositeSequenceableLoader.continueLoading), and a subtitle file that has not arrived
 * is always furthest behind. The film's reader then stops at its first check, one megabyte in, and waits for the
 * subtitle. A server that has to cut the subtitle out of a large file takes minutes over it. On the device that was
 * a film frozen for five minutes with 166 ms buffered and 1 MB held, the same on every reopen, and a film that froze
 * after each jump back, where the missed line is shown.
 *
 * Here the file is fetched on its own connection and its lines are shown against the film's clock. The film
 * never waits: until the file is in, it plays without subtitles and one line says so.
 *
 * Picture subtitles (PGS, served as `.sup`) are drawn here too. Read as text they never drew, and their file, cut
 * from a 4K film, was the slowest of all to arrive: choosing one stopped the film. The app asks for a stretch
 * around the film's place, decodes the picture in force, and asks for the next stretch as the film moves on.
 *
 * [positionMs] is the film's own time, the time the lines of a file are written against.
 */
class SidecarText(private val http: OkHttpClient, private val main: Handler, private val positionMs: () -> Long) {
    /** The lines of one file, or why there are none. */
    class Lines(val cues: List<CuesWithTiming>, val form: SubtitleForm?, val fault: String?)

    companion object {
        const val NOT_LOADED = "These subtitles did not load. Choose them again, or pick another."
        const val NO_LINES = "This subtitle file holds no lines. Pick another."
        /** No word for what plays: the same line stands on a film and on an episode. */
        const val SLOW = "Your server is still preparing these subtitles. They show once they arrive."
        const val ASKING = "Your server has not sent these subtitles yet. The app asks again for a few minutes."
        const val QUIET = "No subtitle in this part. The next one shows when it comes."
        /** A file not in after this long gets a line on screen. */
        const val SLOW_AFTER_MS = 4_000L
        /** No subtitle file is this large. A wrong address that serves a film is dropped here. */
        const val MAX_BYTES = 16L * 1024 * 1024
        /** One stretch of picture subtitles stays far under this. */
        const val MAX_PICTURE_BYTES = 48L * 1024 * 1024

        /** The picture one change of a picture subtitle puts on screen. Empty when it clears the screen, or cannot be read. */
        fun picture(parser: PgsParser, shot: Sup.Shot): List<Cue> {
            var out: List<Cue> = emptyList()
            runCatching { parser.parse(shot.data, 0, shot.data.size, SubtitleParser.OutputOptions.allCues()) { c -> out = c.cues } }
            return out
        }
        private const val BEAT_MS = 50L

        /** While the control bar shows, no line reaches below this share of the picture's height. The bar takes the last quarter. */
        const val CLEAR_BELOW = 0.70f
        private const val TEXT_HEIGHT = 0.12f
        private const val LIFT_LINES = 6f

        /**
         * [cue] moved up clear of the control bar. A line with no place of its own is left as it is: the view keeps
         * room below such lines. A picture subtitle, and a line the file places low, carry their place with them,
         * and that room does not move them. On the device subtitle text was drawn underneath the buttons.
         */
        fun lifted(cue: Cue, clearBelow: Float = CLEAR_BELOW): Cue {
            if (cue.line == Cue.DIMEN_UNSET) return cue
            if (cue.lineType == Cue.LINE_TYPE_NUMBER) {
                // Counted in lines, and from the bottom when negative: the last line is -1.
                return if (cue.line < 0) cue.buildUpon().setLine(cue.line - LIFT_LINES * (1f - clearBelow) / (1f - CLEAR_BELOW), Cue.LINE_TYPE_NUMBER).build() else cue
            }
            val height = if (cue.bitmap != null && cue.bitmapHeight != Cue.DIMEN_UNSET) cue.bitmapHeight else TEXT_HEIGHT
            val top = when (cue.lineAnchor) { Cue.ANCHOR_TYPE_END -> cue.line - height; Cue.ANCHOR_TYPE_MIDDLE -> cue.line - height / 2; else -> cue.line }
            val over = top + height - clearBelow
            return if (over <= 0f) cue else cue.buildUpon().setLine((cue.line - over).coerceAtLeast(0f), Cue.LINE_TYPE_FRACTION).build()
        }

        /**
         * Reads a file in the form its own first bytes show, and in the announced form when they show none. The
         * address and the codec are hints. The bytes decide.
         */
        fun read(bytes: ByteArray, announced: SubtitleForm): Lines {
            val head = String(bytes, 0, minOf(bytes.size, 16_384), Charsets.UTF_8)
            val form = SubtitleForm.sniff(head) ?: announced
            val out = ArrayList<CuesWithTiming>()
            val read = runCatching {
                DefaultSubtitleParserFactory().create(Format.Builder().setSampleMimeType(subtitleMime(form)).build())
                    .parse(bytes, 0, bytes.size, SubtitleParser.OutputOptions.allCues()) { c -> if (c.cues.isNotEmpty()) out += c }
            }
            out.sortBy { it.startTimeUs }
            return Lines(out, form, if (out.isEmpty()) NO_LINES.takeIf { read.isSuccess } ?: NOT_LOADED else null)
        }

        /** The lines on screen at [us] microseconds. A cue with no length of its own lasts until the next one starts. */
        fun at(cues: List<CuesWithTiming>, us: Long): List<Cue> {
            if (cues.isEmpty()) return emptyList()
            val out = ArrayList<Cue>(2)
            for (i in cues.indices) {
                val c = cues[i]
                if (c.startTimeUs > us) break
                val end = if (c.durationUs != C.TIME_UNSET) c.startTimeUs + c.durationUs else cues.getOrNull(i + 1)?.startTimeUs ?: Long.MAX_VALUE
                if (us < end) out += c.cues
            }
            return out
        }
    }

    /** How much later than their file the lines show, in milliseconds: a delay being tried, seen on the film before it is saved. */
    @Volatile var shiftMs = 0; private set
    /** Moves the lines now. False for picture subtitles, whose stretches come from the server already timed. */
    fun shift(ms: Int): Boolean {
        if (wanted == null || pictureUrl != null) return false
        shiftMs = ms
        return true
    }

    /** Where the lines are drawn. Set when the picture's view exists. */
    var view: SubtitleView? = null
        set(v) { field = v; v?.setCues(placed(shown)) }
    /** The share of the picture's height, from its foot, that the control bar or a sheet covers: every line is drawn clear of it. */
    var covered = 0f
        set(v) { if (field != v) { field = v; view?.setCues(placed(shown)) } }
    private fun placed(cues: List<Cue>): List<Cue> = if (covered > 0f) cues.map { lifted(it, 1f - covered) } else cues
    /** Told what to say about the chosen file: slow, empty, not loaded. Null clears the line. */
    var onNote: (String?) -> Unit = {}

    private val files = HashMap<String, Lines>()
    private var call: Call? = null
    private var wanted: String? = null
    private var cues: List<CuesWithTiming> = emptyList()
    private var shown: List<Cue> = emptyList()
    private var released = false
    // Picture subtitles: the stretch held, the picture in force, and the fetch under way.
    private var pictureUrl: String? = null
    private var shots: List<Sup.Shot> = emptyList()
    private var heldFromUs = 0L
    private var heldToUs = 0L
    private var shotAt = -2
    private var fetching = false
    private var failedAt = 0L
    private var firstStretch = true
    /** Requests for the stretch wanted which brought nothing, in a row. */
    private var failures = 0
    private var slowEmpty = false
    /** A stretch has run out of time: the server reads the film itself, so shorter stretches are asked for. */
    private var slowServer = false
    /** Every try is spent: no more asking until the subtitle is chosen again. */
    private var gaveUp = false
    /** A peek after a jump back says nothing when its file is late: the viewer chose no subtitle. */
    private var quiet = false
    private fun note(n: String?) { if (!quiet || n == null) onNote(n) }
    private val pgs = PgsParser()

    val active: Boolean get() = wanted != null
    /** The lines on screen now. */
    val showing: List<Cue> get() = shown

    private val beat = object : Runnable {
        override fun run() {
            if (released || wanted == null) return
            val us = (positionMs() - shiftMs) * 1000
            val pictures = pictureUrl
            if (pictures != null) {
                val wait = if (failures == 0) 0L else Sup.waitAfter(failures) ?: Long.MAX_VALUE
                if (!fetching && !gaveUp && Sup.needsWindow(us, heldFromUs, heldToUs) && android.os.SystemClock.elapsedRealtime() - failedAt >= wait) fetchStretch(pictures, us)
                val i = Sup.at(shots, us)
                if (i != shotAt) { shotAt = i; draw(if (i < 0) emptyList() else picture(pgs, shots[i])) }
            } else draw(at(cues, us))
            main.postDelayed(this, BEAT_MS)
        }
    }
    private val slow = Runnable { if (wanted != null && cues.isEmpty() && (pictureUrl == null || firstStretch)) { Trace.say("subtitle: not in after $SLOW_AFTER_MS ms"); note(SLOW) } }

    private fun draw(next: List<Cue>) {
        if (next == shown) return
        shown = next
        view?.setCues(placed(next))
    }

    /**
     * Shows [track] from [url]. Returns at once: the file is fetched in the background if it is not held yet.
     * [peek] is the showing nobody chose, after a jump back with subtitles off: it puts no line about a late file on screen.
     */
    fun show(track: SubtitleTrack, url: String, peek: Boolean = false) {
        if (wanted == url) { if (!peek) quiet = false; return }
        hide()
        wanted = url; quiet = peek
        if (Sup.isPicture(track.codec, url)) {
            Trace.say("subtitle ${track.trackId}: pictures, drawn by the app a stretch at a time")
            pictureUrl = url; firstStretch = true
            main.postDelayed(slow, SLOW_AFTER_MS)
            beat.run()
            return
        }
        files[url]?.let { use(it); return }
        main.postDelayed(slow, SLOW_AFTER_MS)
        fetchText(track, url, 1)
    }

    /** Fetches a text subtitle file. An empty answer is asked for once more: the server cuts the file out of the film, and a slow first cut came back with nothing (0.46.1 retest). */
    private fun fetchText(track: SubtitleTrack, url: String, attempt: Int) {
        val announced = SubtitleForm.of(track.codec, url)
        val began = android.os.SystemClock.elapsedRealtime()
        val c = http.newCall(Request.Builder().url(url).build())
        call = c
        c.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (call.isCanceled()) return
                main.post { if (wanted == url && !released) { Trace.say("subtitle ${track.trackId}: not loaded (${e.javaClass.simpleName})"); main.removeCallbacks(slow); note(NOT_LOADED) } }
            }
            override fun onResponse(call: Call, response: Response) {
                val bytes = response.use { r ->
                    if (!r.isSuccessful) null
                    else runCatching { r.body?.source()?.let { s -> if (s.request(MAX_BYTES + 1)) null else s.readByteArray() } }.getOrNull()
                }
                val lines = bytes?.let { read(it, announced) }
                main.post {
                    if (released) return@post
                    val took = android.os.SystemClock.elapsedRealtime() - began
                    Trace.say("subtitle ${track.trackId}: http ${response.code}, ${bytes?.size ?: 0} bytes in $took ms, sent as ${announced.word}, read as ${lines?.form?.word ?: "nothing"}, ${lines?.cues?.size ?: 0} lines")
                    if (wanted == url && Sup.askAgain(response.isSuccessful, bytes?.size, attempt)) {
                        Trace.say("subtitle ${track.trackId}: empty answer, asking once more in ${Sup.TEXT_AGAIN_MS} ms")
                        main.postDelayed({ if (wanted == url && !released) fetchText(track, url, attempt + 1) }, Sup.TEXT_AGAIN_MS)
                        return@post
                    }
                    if (lines != null && lines.fault == null) files[url] = lines
                    if (wanted == url) use(lines ?: Lines(emptyList(), null, NOT_LOADED))
                }
            }
        })
    }

    /** Asks for the stretch of picture subtitles around [us]. What is held stays on screen until the new stretch is in. */
    private fun fetchStretch(url: String, us: Long) {
        fetching = true
        val fromS = Sup.windowStart(us / 1_000_000.0)
        val lengthS = Sup.windowS(slowServer)
        val began = android.os.SystemClock.elapsedRealtime()
        val c = http.newCall(Request.Builder().url(Sup.windowUrl(url, fromS, lengthS)).build())
        call = c
        fun done(code: Int, found: List<Sup.Shot>?, bytes: Int, whole: Boolean = true) = main.post {
            // An answer to a request since dropped, by Off or by a newer choice, counts for nothing.
            if (released || wanted != url || call !== c) return@post
            fetching = false
            val took = android.os.SystemClock.elapsedRealtime() - began
            val answer = Sup.answer(found?.size, took, slowEmpty)
            if (!whole) slowServer = true
            Trace.say("subtitle pictures from ${fromS.toInt()} s for $lengthS s: http $code, $bytes bytes in $took ms${if (whole) "" else " (cut off by the clock)"}, ${found?.size ?: 0} pictures${if (answer == Sup.Answer.NotYet) ", try ${failures + 1}" else ""}")
            if (answer == Sup.Answer.NotYet) {
                failedAt = android.os.SystemClock.elapsedRealtime()
                failures++
                if (found != null) slowEmpty = true
                main.removeCallbacks(slow)
                if (Sup.final(code) || Sup.waitAfter(failures) == null) {
                    // No try is left, or none would help. Say so, and stop asking: each request is a read of the film on the server.
                    gaveUp = true
                    Trace.say("subtitle pictures: gave up after $failures ${if (failures == 1) "try" else "tries"}")
                    note(NOT_LOADED)
                } else if (firstStretch) note(ASKING)
                return@post
            }
            main.removeCallbacks(slow)
            failures = 0; slowEmpty = false
            if (firstStretch) { firstStretch = false; note(if (answer == Sup.Answer.Quiet) QUIET else null) }
            shots = found.orEmpty()
            heldFromUs = (fromS * 1_000_000).toLong(); heldToUs = Sup.heldTo(heldFromUs, lengthS, whole, shots)
            shotAt = -2
        }
        // Pictures in while the stretch still streams: shown at once. On a slow first read the server sends them as it
        // reads the film, and the screen stayed empty until the whole stretch was in or the clock ran out (0.46.1 retest).
        fun part(found: List<Sup.Shot>) = main.post {
            if (released || wanted != url || call !== c || found.size <= shots.size && heldFromUs == (fromS * 1_000_000).toLong()) return@post
            if (shots.isEmpty()) Trace.say("subtitle pictures: first ${found.size} in after ${android.os.SystemClock.elapsedRealtime() - began} ms, the stretch still coming")
            main.removeCallbacks(slow)
            if (firstStretch) note(null)
            shots = found
            heldFromUs = (fromS * 1_000_000).toLong(); heldToUs = Sup.heldTo(heldFromUs, lengthS, whole = false, shots = found)
            shotAt = -2
        }
        c.timeout().timeout(Sup.TIMEOUT_MS, java.util.concurrent.TimeUnit.MILLISECONDS)
        c.enqueue(object : Callback {
            // A request which ran out of time is cancelled by its own clock, and still counts as one which brought nothing.
            override fun onFailure(call: Call, e: IOException) { done(0, null, 0, whole = false) }
            override fun onResponse(call: Call, response: Response) {
                // Read as it comes. A stretch cut off by the clock keeps the pictures which arrived whole: the server
                // sends them as it reads the film, and on a slow read they were all thrown away before.
                var whole = true
                val bytes = response.use { r ->
                    if (!r.isSuccessful) null
                    else {
                        val got = okio.Buffer()
                        var shownAt = android.os.SystemClock.elapsedRealtime()
                        var shownSize = 0L
                        try {
                            val src = r.body?.source()
                            while (src != null && got.size <= MAX_PICTURE_BYTES && src.read(got, 64 * 1024L) != -1L) {
                                val now = android.os.SystemClock.elapsedRealtime()
                                if (Sup.partDue(shownAt, now, shownSize, got.size)) {
                                    shownAt = now; shownSize = got.size
                                    Sup.split(got.snapshot().toByteArray()).takeIf { it.isNotEmpty() }?.let { part(it) }
                                }
                            }
                        } catch (e: IOException) { whole = false }
                        if (got.size > MAX_PICTURE_BYTES) null else got.readByteArray()
                    }
                }
                val found = bytes?.let { Sup.split(it) }
                // Cut off with nothing whole in it: as good as no answer.
                if (!whole && found.isNullOrEmpty()) done(0, null, bytes?.size ?: 0, whole = false)
                else done(response.code, found, bytes?.size ?: 0, whole)
            }
        })
    }

    private fun use(lines: Lines) {
        main.removeCallbacks(slow)
        cues = lines.cues
        note(lines.fault)
        main.removeCallbacks(beat)
        if (cues.isNotEmpty()) beat.run()
    }

    /** Clears the screen and drops a fetch still under way. Files already read are kept for the next time. */
    fun hide() {
        call?.cancel(); call = null
        main.removeCallbacks(beat); main.removeCallbacks(slow)
        if (wanted != null) onNote(null)
        wanted = null
        cues = emptyList()
        pictureUrl = null; shots = emptyList(); heldFromUs = 0L; heldToUs = 0L; shotAt = -2; fetching = false; failedAt = 0L
        failures = 0; slowEmpty = false; slowServer = false; gaveUp = false; quiet = false
        draw(emptyList())
    }

    fun release() { hide(); released = true; view = null }
}
