@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package app.aurora.phone

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.text.Cue
import androidx.media3.extractor.text.CuesWithTiming
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.SubtitleParser
import app.aurora.silo.Sup
import app.aurora.silo.SubtitleForm
import app.aurora.silo.SubtitleTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * A subtitle file that lies beside the film on the server. The app fetches it on its own connection
 * and draws its lines against the film's clock, as the TV app does. Handed to Media3 as part of the
 * film, the film would wait for it, and a server that cuts it from a large file takes minutes.
 */
class SideText(private val http: OkHttpClient) {
    /** Lines sorted by time, or the words for why there are none. */
    class Lines(val cues: List<CuesWithTiming>, val fault: String?)

    companion object {
        const val NOT_LOADED = "These subtitles did not load. Choose them again, or pick another."
        const val NO_LINES = "This subtitle file holds no lines. Pick another."
        const val SLOW = "Your server is still preparing these subtitles. They show once they arrive."
        /** No subtitle file is this large. A wrong address that serves a film is dropped here. */
        private const val MAX_BYTES = 16L * 1024 * 1024

        private fun mime(f: SubtitleForm) = when (f) {
            SubtitleForm.SubRip -> MimeTypes.APPLICATION_SUBRIP
            SubtitleForm.Ssa -> MimeTypes.TEXT_SSA
            SubtitleForm.Ttml -> MimeTypes.APPLICATION_TTML
            SubtitleForm.WebVtt -> MimeTypes.TEXT_VTT
        }

        /** Reads a file in the form its own first bytes show; [announced] counts only when they show none. */
        fun read(bytes: ByteArray, announced: SubtitleForm): Lines {
            val form = SubtitleForm.sniff(String(bytes, 0, minOf(bytes.size, 16_384), Charsets.UTF_8)) ?: announced
            val out = ArrayList<CuesWithTiming>()
            val read = runCatching {
                DefaultSubtitleParserFactory().create(Format.Builder().setSampleMimeType(mime(form)).build())
                    .parse(bytes, 0, bytes.size, SubtitleParser.OutputOptions.allCues()) { c -> if (c.cues.isNotEmpty()) out += c }
            }
            out.sortBy { it.startTimeUs }
            return Lines(out, if (out.isNotEmpty()) null else if (read.isSuccess) NO_LINES else NOT_LOADED)
        }

        /** The lines on screen at [ms]. A line with no length of its own lasts until the next one starts. */
        fun at(cues: List<CuesWithTiming>, ms: Long): List<Cue> {
            val us = ms * 1000
            val out = ArrayList<Cue>(2)
            for (i in cues.indices) {
                val c = cues[i]
                if (c.startTimeUs > us) break
                val end = if (c.durationUs != C.TIME_UNSET) c.startTimeUs + c.durationUs else cues.getOrNull(i + 1)?.startTimeUs ?: Long.MAX_VALUE
                if (us < end) out += c.cues
            }
            return out
        }

        /** The files this player can draw: text ones that have an address. */
        fun usable(all: List<SubtitleTrack>): List<SubtitleTrack> = all.filter { it.delivery == "sidecar" && !it.url.isNullOrBlank() && !Sup.isPicture(it.codec, it.url!!) }
    }

    private val held = HashMap<String, Lines>()

    /** The lines of [track]. A file read before comes from memory; an empty answer is asked for once more, as a first cut from a large film may come back with nothing. */
    suspend fun load(track: SubtitleTrack, url: String): Lines {
        held[url]?.let { return it }
        val announced = SubtitleForm.of(track.codec, url)
        repeat(2) { attempt ->
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                        if (!r.isSuccessful) null else r.body?.source()?.let { s -> if (s.request(MAX_BYTES + 1)) null else s.readByteArray() }
                    }
                }.getOrNull()
            } ?: return Lines(emptyList(), NOT_LOADED)
            if (!Sup.askAgain(true, bytes.size, attempt + 1)) return withContext(Dispatchers.Default) { read(bytes, announced) }.also { if (it.fault == null) held[url] = it }
            delay(Sup.TEXT_AGAIN_MS)
        }
        return Lines(emptyList(), NO_LINES)
    }
}

/** The look of subtitles the viewer chose, put on the player's subtitle layer. */
object SubtitleLook {
    /** Shown while the look is being set and nobody speaks. */
    val sample: List<Cue> = listOf(Cue.Builder().setText("This is how subtitles look.").build())

    fun bottom(height: String): Float = when (height) { "high" -> 0.26f; "middle" -> 0.16f; else -> 0.07f }

    /** From here down a line's own place is the foot of the picture and no more than that: web subtitles give it to every line that has none. */
    private const val FOOT = 0.85f

    /**
     * [cues] as they are drawn with the last [free] of the picture kept clear. The view keeps that room only below lines with no
     * place of their own. A web subtitle carries "the last line" with it, so it lay under the buttons and the height the viewer
     * chose did not move it: such lines are set free, the lowest last. A picture subtitle and a line the file placed low move up
     * as far as the buttons need, [lift]ed; else they stay where the film put them.
     */
    fun placed(cues: List<Cue>, free: Float, lift: Boolean): List<Cue> {
        fun loose(c: Cue) = c.text != null && c.verticalType == Cue.TYPE_UNSET && c.line != Cue.DIMEN_UNSET && if (c.lineType == Cue.LINE_TYPE_NUMBER) c.line < 0 else c.line >= FOOT
        val (low, own) = cues.partition(::loose)
        // Two people at once: line -1 is the lowest. Set free they would lie on each other, so they become one block.
        val words = low.sortedBy { if (it.lineType == Cue.LINE_TYPE_NUMBER) it.line else 0f }.mapNotNull { it.text }
        val foot = low.firstOrNull()?.buildUpon()?.setLine(Cue.DIMEN_UNSET, Cue.TYPE_UNSET)?.setLineAnchor(Cue.TYPE_UNSET)
            ?.setText(if (words.size == 1) words[0] else android.text.TextUtils.concat(*words.flatMapIndexed { i, w -> if (i == 0) listOf(w) else listOf("\n", w) }.toTypedArray()))?.build()
        return (if (lift) own.map { raised(it, 1f - free) } else own) + listOfNotNull(foot)
    }

    private fun raised(c: Cue, clear: Float): Cue {
        if (c.line == Cue.DIMEN_UNSET || c.lineType != Cue.LINE_TYPE_FRACTION) return c
        val high = if (c.bitmap != null && c.bitmapHeight != Cue.DIMEN_UNSET) c.bitmapHeight else 0.12f
        val top = when (c.lineAnchor) { Cue.ANCHOR_TYPE_END -> c.line - high; Cue.ANCHOR_TYPE_MIDDLE -> c.line - high / 2; else -> c.line }
        val over = top + high - clear
        return if (over <= 0f) c else c.buildUpon().setLine((c.line - over).coerceAtLeast(0f), Cue.LINE_TYPE_FRACTION).build()
    }

    fun dress(v: androidx.media3.ui.SubtitleView, small: Boolean, upright: Boolean = false) {
        val ink = app.aurora.touch.subColour(app.aurora.touch.Prefs.subColor).let { android.graphics.Color.rgb((it.red * 255).toInt(), (it.green * 255).toInt(), (it.blue * 255).toInt()) }
        val box = app.aurora.touch.Prefs.subGround == "box"
        val edge = when (app.aurora.touch.Prefs.subGround) {
            "outline" -> androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_OUTLINE
            "box" -> androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_NONE
            else -> androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
        }
        v.setStyle(androidx.media3.ui.CaptionStyleCompat(ink, if (box) 0xCC000000.toInt() else 0, 0, edge, 0xFF000000.toInt(), android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)))
        // The size the viewer set wins over sizes a file carries; its italics and colours of speakers stay with the plain look only.
        v.setApplyEmbeddedFontSizes(false)
        v.setApplyEmbeddedStyles(app.aurora.touch.Prefs.subColor == "white" && !box)
        // An upright phone's picture is half as high as one across the screen: the letters keep their size, not their share.
        v.setFractionalTextSize((if (small) 0.075f else if (upright) 0.084f else androidx.media3.ui.SubtitleView.DEFAULT_TEXT_SIZE_FRACTION) * app.aurora.touch.Prefs.subSize / 100f)
    }
}
