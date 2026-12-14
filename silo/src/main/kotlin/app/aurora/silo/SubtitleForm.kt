package app.aurora.silo

/**
 * The form the bytes of a subtitle file arrive in. Not the codec of the track in the film's own file.
 *
 * The two differ. Silo lists an SRT track with codec "subrip" and serves it as WebVTT from a `.vtt` address, since
 * WebVTT is what every one of its players reads. A player that went by the codec read that file with an SRT reader,
 * dropped every line ("Skipping invalid index") and drew nothing, with no error.
 */
enum class SubtitleForm(val word: String) {
    WebVtt("WebVTT"), SubRip("SRT"), Ssa("ASS"), Ttml("TTML");

    companion object {
        /**
         * The address says what the server sends, so it comes first. The codec is only asked when the address ends in
         * no known form.
         *
         * `.srt` is SRT only with `original=1`: Silo answers a bare `.srt` with WebVTT, and marks the address of the
         * untouched file that way (playback/subtitle_inventory_v3.go).
         */
        fun of(codec: String?, url: String): SubtitleForm {
            val query = url.substringAfter('?', "")
            val name = url.substringBefore('?').substringBefore('#').substringAfterLast('/')
            val ext = name.substringAfterLast('.', "").lowercase()
            return when (ext) {
                "vtt", "webvtt" -> WebVtt
                "srt" -> if (query.split('&').any { it == "original=1" }) SubRip else WebVtt
                "ass", "ssa" -> Ssa
                "ttml", "dfxp", "xml" -> Ttml
                else -> byCodec(codec)
            }
        }

        private fun byCodec(codec: String?): SubtitleForm {
            val c = codec.orEmpty().lowercase().trim()
            return when {
                c == "srt" || c == "subrip" -> SubRip
                c == "ass" || c == "ssa" -> Ssa
                c == "ttml" || c == "dfxp" -> Ttml
                else -> WebVtt
            }
        }

        /**
         * What the first bytes of a file are, or null when they are none of the four. Used to check a file against
         * the form it was announced in, so a mismatch is said on screen and never again passes as "subtitles on".
         */
        fun sniff(head: String): SubtitleForm? {
            val text = head.trimStart('﻿', ' ', '\t', '\r', '\n')
            if (text.isEmpty()) return null
            if (text.startsWith("WEBVTT")) return WebVtt
            if (text.startsWith("[Script Info]", ignoreCase = true) || text.contains("\n[V4+ Styles]") || text.contains("\n[V4 Styles]")) return Ssa
            if (text.startsWith("<?xml") || text.startsWith("<tt")) return Ttml
            val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.take(2).toList()
            val srtTime = Regex("""\d{1,2}:\d{2}:\d{2}[,.]\d{1,3}\s*-->\s*\d{1,2}:\d{2}:\d{2}[,.]\d{1,3}.*""")
            if (lines.size == 2 && lines[0].toIntOrNull() != null && srtTime.matches(lines[1])) return SubRip
            if (lines.isNotEmpty() && srtTime.matches(lines[0])) return SubRip
            return null
        }

        /** True when the head of a file holds at least one timing line: a file with none draws nothing. */
        fun hasCue(head: String): Boolean = head.contains("-->") || head.contains("Dialogue:") || head.contains("<p ")

        /**
         * What to tell the viewer about a subtitle file, or null when all is well. [announced] is the form the
         * player was told to read it in.
         */
        fun fault(announced: SubtitleForm, head: String?): String? = when {
            head == null -> "These subtitles did not load. Choose them again, or pick another."
            head.isBlank() || !hasCue(head) -> "This subtitle file holds no lines. Pick another."
            else -> sniff(head).let { real ->
                if (real != null && real != announced) "These subtitles arrived as ${real.word}, not ${announced.word}, and cannot be drawn. Pick another."
                else null
            }
        }
    }
}
