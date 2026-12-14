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
        const val SLOW = "Your server is still preparing these subtitles. The film plays on."
        /** A file not in after this long gets a line on screen. */
        const val SLOW_AFTER_MS = 4_000L
        /** No subtitle file is this large. A wrong address that serves a film is dropped here. */
        const val MAX_BYTES = 16L * 1024 * 1024
        /** One stretch of picture subtitles stays far under this. */
        const val MAX_PICTURE_BYTES = 48L * 1024 * 1024
        /** A stretch which failed is asked for again after this long. */
        const val RETRY_MS = 10_000L

        /** The picture one change of a picture subtitle puts on screen. Empty when it clears the screen, or cannot be read. */
        fun picture(parser: PgsParser, shot: Sup.Shot): List<Cue> {
            var out: List<Cue> = emptyList()
            runCatching { parser.parse(shot.data, 0, shot.data.size, SubtitleParser.OutputOptions.allCues()) { c -> out = c.cues } }
            return out
        }
        private const val BEAT_MS = 50L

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

    /** Where the lines are drawn. Set when the picture's view exists. */
    var view: SubtitleView? = null
        set(v) { field = v; v?.setCues(shown) }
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
    private val pgs = PgsParser()

    val active: Boolean get() = wanted != null
    /** The lines on screen now. */
    val showing: List<Cue> get() = shown

    private val beat = object : Runnable {
        override fun run() {
            if (released || wanted == null) return
            val us = positionMs() * 1000
            val pictures = pictureUrl
            if (pictures != null) {
                if (!fetching && Sup.needsWindow(us, heldFromUs, heldToUs) && android.os.SystemClock.elapsedRealtime() - failedAt >= RETRY_MS) fetchStretch(pictures, us)
                val i = Sup.at(shots, us)
                if (i != shotAt) { shotAt = i; draw(if (i < 0) emptyList() else picture(pgs, shots[i])) }
            } else draw(at(cues, us))
            main.postDelayed(this, BEAT_MS)
        }
    }
    private val slow = Runnable { if (wanted != null && cues.isEmpty() && (pictureUrl == null || firstStretch)) { Trace.say("subtitle: not in after $SLOW_AFTER_MS ms"); onNote(SLOW) } }

    private fun draw(next: List<Cue>) {
        if (next == shown) return
        shown = next
        view?.setCues(next)
    }

    /** Shows [track] from [url]. Returns at once: the file is fetched in the background if it is not held yet. */
    fun show(track: SubtitleTrack, url: String) {
        if (wanted == url) return
        hide()
        wanted = url
        if (Sup.isPicture(track.codec, url)) {
            Trace.say("subtitle ${track.trackId}: pictures, drawn by the app a stretch at a time")
            pictureUrl = url; firstStretch = true
            main.postDelayed(slow, SLOW_AFTER_MS)
            beat.run()
            return
        }
        val announced = SubtitleForm.of(track.codec, url)
        files[url]?.let { use(it); return }
        val began = android.os.SystemClock.elapsedRealtime()
        main.postDelayed(slow, SLOW_AFTER_MS)
        val c = http.newCall(Request.Builder().url(url).build())
        call = c
        c.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (call.isCanceled()) return
                main.post { if (wanted == url && !released) { Trace.say("subtitle ${track.trackId}: not loaded (${e.javaClass.simpleName})"); main.removeCallbacks(slow); onNote(NOT_LOADED) } }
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
        val began = android.os.SystemClock.elapsedRealtime()
        val c = http.newCall(Request.Builder().url(Sup.windowUrl(url, fromS)).build())
        call = c
        fun done(code: Int, found: List<Sup.Shot>?, bytes: Int) = main.post {
            if (released || wanted != url) return@post
            fetching = false
            Trace.say("subtitle pictures from ${fromS.toInt()} s: http $code, $bytes bytes in ${android.os.SystemClock.elapsedRealtime() - began} ms, ${found?.size ?: 0} pictures")
            if (found == null) {
                failedAt = android.os.SystemClock.elapsedRealtime()
                if (firstStretch) { main.removeCallbacks(slow); onNote(NOT_LOADED) }
                return@post
            }
            main.removeCallbacks(slow)
            if (firstStretch) { firstStretch = false; onNote(null) }
            shots = found
            heldFromUs = (fromS * 1_000_000).toLong(); heldToUs = heldFromUs + Sup.WINDOW_S * 1_000_000L
            shotAt = -2
        }
        c.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { if (!call.isCanceled()) done(0, null, 0) }
            override fun onResponse(call: Call, response: Response) {
                val bytes = response.use { r ->
                    if (!r.isSuccessful) null
                    else runCatching { r.body?.source()?.let { s -> if (s.request(MAX_PICTURE_BYTES + 1)) null else s.readByteArray() } }.getOrNull()
                }
                if (call.isCanceled()) return
                done(response.code, bytes?.let { Sup.split(it) }, bytes?.size ?: 0)
            }
        })
    }

    private fun use(lines: Lines) {
        main.removeCallbacks(slow)
        cues = lines.cues
        onNote(lines.fault)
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
        draw(emptyList())
    }

    fun release() { hide(); released = true; view = null }
}
