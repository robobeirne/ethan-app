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
