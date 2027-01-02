package app.aurora.silo

/** One line of a subtitle, in seconds from the start of the film. */
data class Cue(val start: Double, val end: Double, val text: String)

/**
 * A text subtitle file read into lines, for a player with no reader of its own: Apple's shows only
 * the subtitles inside the film. SRT, WebVTT and ASS, plain text; colours, places and typefaces go.
 */
class Cues(lines: List<Cue>) {
    private val all = lines.filter { it.text.isNotBlank() && it.end > it.start }.sortedBy { it.start }
    /** The latest end among the lines up to each one, so a look back stops as early as it may. */
    private val reach = DoubleArray(all.size).also { r -> var m = 0.0; all.forEachIndexed { i, c -> m = maxOf(m, c.end); r[i] = m } }
    val size: Int get() = all.size
    /** Every line, in the order they come: for a search through what was said. */
    val lines: List<Cue> get() = all

    /** The words on screen at [seconds], or null. Lines that overlap stand under each other in their order. */
    fun at(seconds: Double): String? {
        var lo = 0; var hi = all.size
        while (lo < hi) { val m = (lo + hi) / 2; if (all[m].start <= seconds) lo = m + 1 else hi = m }
        var i = lo - 1
        val now = ArrayDeque<String>()
        while (i >= 0 && reach[i] > seconds) { if (all[i].end > seconds) now.addFirst(all[i].text); i-- }
        return now.distinct().joinToString("\n").ifEmpty { null }
    }

    companion object {
        private val ARROW = Regex("""((?:\d+:)?\d{1,2}:\d{2}[.,]\d{1,3})\s*-->\s*((?:\d+:)?\d{1,2}:\d{2}[.,]\d{1,3})""")
        private val TAG = Regex("""<[^>\n]*>|\{\\[^}]*\}""")

        /** Whether [read] knows a file of this [format], as Silo names it. */
        fun knows(format: String): Boolean = format.lowercase() in setOf("srt", "subrip", "vtt", "webvtt", "ass", "ssa")

        fun read(text: String): Cues {
            val t = text.replace("\r\n", "\n").replace('\r', '\n').trimStart('\uFEFF')
            return Cues(if (SubtitleForm.sniff(t.take(4096)) == SubtitleForm.Ssa) ssa(t) else timed(t))
        }

        /** SRT and WebVTT: a line with an arrow, then words up to an empty line. */
        private fun timed(t: String): List<Cue> {
            val out = mutableListOf<Cue>()
            val lines = t.split('\n')
            var i = 0
            while (i < lines.size) {
                val m = ARROW.find(lines[i++]) ?: continue
                val words = mutableListOf<String>()
                while (i < lines.size && lines[i].isNotBlank() && !ARROW.containsMatchIn(lines[i])) words += lines[i++]
                // A file with no empty line between its cues: the next one's number is not a word.
                if (i < lines.size && lines[i].isNotBlank() && words.lastOrNull()?.trim()?.toIntOrNull() != null) words.removeAt(words.lastIndex)
                out += Cue(seconds(m.groupValues[1]), seconds(m.groupValues[2]), plain(words.joinToString("\n")))
            }
            return out
        }

        /** ASS: the Format line of [Events] names the columns, and the words come last, commas and all. */
        private fun ssa(t: String): List<Cue> {
            var columns = listOf("layer", "start", "end", "style", "name", "marginl", "marginr", "marginv", "effect", "text")
            var events = false
            return t.split('\n').mapNotNull { raw ->
                val line = raw.trim()
                when {
                    line.startsWith("[") -> { events = line.equals("[Events]", ignoreCase = true); null }
                    !events -> null
                    line.startsWith("Format:", ignoreCase = true) -> { columns = line.substringAfter(':').split(',').map { it.trim().lowercase() }; null }
                    line.startsWith("Dialogue:", ignoreCase = true) -> {
                        val f = line.substringAfter(':').trim().split(",", limit = columns.size)
                        val from = f.getOrNull(columns.indexOf("start")); val to = f.getOrNull(columns.indexOf("end")); val words = f.getOrNull(columns.indexOf("text"))
                        // \p1 begins a drawing: numbers, and no words.
                        if (from == null || to == null || words == null || Regex("""\\p[1-9]""").containsMatchIn(words)) null
                        else Cue(seconds(from.trim()), seconds(to.trim()), plain(words.replace("\\N", "\n").replace("\\n", "\n").replace("\\h", " ")))
                    }
                    else -> null
                }
            }
        }

        private fun seconds(s: String): Double = s.replace(',', '.').split(':').fold(0.0) { sum, p -> sum * 60 + (p.toDoubleOrNull() ?: 0.0) }

        private fun plain(s: String): String = s.replace(TAG, "")
            .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ").replace("&lrm;", "").replace("&rlm;", "").replace("&amp;", "&")
            .split('\n').map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
    }
}
