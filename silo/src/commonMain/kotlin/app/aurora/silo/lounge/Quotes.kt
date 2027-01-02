package app.aurora.silo.lounge

import app.aurora.silo.Cues
import app.aurora.silo.Item
import app.aurora.silo.SubtitleForm
import app.aurora.silo.SubtitleTrack
import app.aurora.silo.Sup

/** One line somebody said, and the second of the film it is said at. */
data class QuoteLine(val at: Double, val text: String)

/** What a search found: the lines said up to now, the latest first, and the ones still to come, which nobody sees unasked. */
class QuoteFound(val before: List<QuoteLine>, val later: List<QuoteLine>) {
    val none: Boolean get() = before.isEmpty() && later.isEmpty()
}

/**
 * "What did they say?" The lines of a text subtitle as a list to search, and the jump to one of them.
 * A search knows no capitals, accents or punctuation: "cafe" finds "Café?", and "dont" finds "Don't!".
 */
object Quotes {
    /** The film starts this long before the line picked, so its first word is heard. */
    const val LEAD_S = 2.0
    /** The most lines one list shows. */
    const val MOST = 60
    const val TITLE = "Find a line"
    const val NEEDS = "This needs text subtitles"
    const val NEEDS_MORE = "Your server sends no subtitle file with words for this one. Picture subtitles, as on a Blu-ray, hold none."
    const val HINT = "Type a few letters"
    const val NOTHING = "No line has these letters."
    const val LOADING = "Reading the subtitles…"
    const val FAILED = "The subtitles did not load. Try again in a moment."

    private val PLAIN: Map<Char, String> = buildMap {
        fun all(to: String, from: String) = from.forEach { put(it, to) }
        all("a", "àáâãäåāăą"); all("c", "çćĉċč"); all("d", "ďđ"); all("e", "èéêëēĕėęě"); all("g", "ĝğġģ"); all("h", "ĥħ")
        all("i", "ìíîïĩīĭįı"); all("j", "ĵ"); all("k", "ķ"); all("l", "ĺļľŀł"); all("n", "ñńņňŉ"); all("o", "òóôõöøōŏő")
        all("r", "ŕŗř"); all("s", "śŝşšș"); all("t", "ţťŧț"); all("u", "ùúûüũūŭůűų"); all("w", "ŵ"); all("y", "ýÿŷ"); all("z", "źżž")
        put('ß', "ss"); put('æ', "ae"); put('œ', "oe"); put('þ', "th"); put('ð', "d")
    }

    /** [s] as the search reads it: small letters without accents, digits, and one space between words. */
    fun fold(s: String): String {
        val out = StringBuilder(s.length)
        var gap = false
        for (raw in s.lowercase()) {
            val plain = PLAIN[raw]
            when {
                plain != null -> { if (gap && out.isNotEmpty()) out.append(' '); gap = false; out.append(plain) }
                raw.isLetterOrDigit() -> { if (gap && out.isNotEmpty()) out.append(' '); gap = false; out.append(raw) }
                // An apostrophe joins: "don't" is "dont", as it is typed on a remote.
                raw == '\'' || raw == '’' || raw == 'ʼ' || raw == '`' -> Unit
                else -> gap = true
            }
        }
        return out.toString()
    }

    /** The lines of a subtitle file, each on one line of text. A line shown twice in a row, as some files do, counts once. */
    fun lines(cues: Cues): List<QuoteLine> {
        val out = ArrayList<QuoteLine>(cues.size)
        for (c in cues.lines) {
            val text = c.text.split('\n').joinToString(" ") { it.trim() }.trim()
            if (text.isEmpty() || out.lastOrNull()?.text == text) continue
            out += QuoteLine(c.start, text)
        }
        return out
    }

    /**
     * The lines with every word of [query] in them, with the film at [now] seconds. Lines after that are spoilers:
     * they come apart, in [QuoteFound.later]. With nothing typed, the list is what was said last, and nothing to come.
     */
    fun search(lines: List<QuoteLine>, query: String, now: Double, most: Int = MOST): QuoteFound {
        val words = fold(query).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return QuoteFound(lines.filter { it.at <= now }.takeLast(most).asReversed(), emptyList())
        val hits = lines.filter { l -> val f = fold(l.text); words.all { it in f } }
        return QuoteFound(hits.filter { it.at <= now }.takeLast(most).asReversed(), hits.filter { it.at > now }.take(most))
    }

    fun jumpTo(line: QuoteLine): Double = (line.at - LEAD_S).coerceAtLeast(0.0)

    /** The row which opens the lines still to come. */
    fun laterLabel(count: Int, episode: Boolean): String = "Also later in the ${if (episode) "episode" else "film"} ($count)"

    /** True for a subtitle this search can read: a file of words with an address. */
    fun reads(t: SubtitleTrack): Boolean {
        val url = t.url?.takeIf { it.isNotBlank() } ?: return false
        return t.delivery == "sidecar" && !Sup.isPicture(t.codec, url) && SubtitleForm.of(t.codec, url) != SubtitleForm.Ttml
    }

    /**
     * The subtitle to search: the one on screen when it has words, else one in its language, else one in a language
     * the viewer [wants], else the first. Whole subtitles come before forced ones, which hold a few lines only. Null: none has words.
     */
    fun pick(tracks: List<SubtitleTrack>, shown: SubtitleTrack?, wants: List<String?> = emptyList()): SubtitleTrack? {
        val able = tracks.filter(::reads).sortedBy { it.forced }
        if (shown != null) able.firstOrNull { it.trackId == shown.trackId }?.let { return it }
        for (lang in listOf(shown?.language) + wants) {
            if (lang.isNullOrBlank()) continue
            able.firstOrNull { SubtitleRules.same(it.language, lang) }?.let { return it }
        }
        return able.firstOrNull()
    }
}

/** Lines for the demo library, which has no subtitle files: invented talk, spread over the length of what plays. */
object DemoLines {
    private val TALK = listOf(
        "We were never meant to find this place.", "Then why is the door open?", "Keep your voice down.", "I counted the steps. Forty-one.",
        "You said that last time.", "Last time I was wrong.", "Café first. Then the harbour.", "Don’t look at the window.",
        "Who gave you this map?", "Nobody gave it to me.", "The tide turns at nine.", "Then we have an hour.", "I have heard that song before.",
        "My mother sang it.", "Is the boat still there?", "It was there this morning.", "You should have told me.", "I am telling you now.",
        "Wait. Listen.", "It is only the wind.", "The wind does not knock.", "Hand me the lamp.", "There is a name on the wall.",
        "It is your name.", "We leave at first light.", "And if they follow?", "Then we run.", "I am too old to run.", "Then we hide.",
        "Promise me one thing.", "Anything.", "Do not open the second door.",
    )

    fun of(item: Item?, duration: Double): List<QuoteLine> {
        if (duration <= 60) return emptyList()
        val shift = (item?.id?.sumOf { it.code } ?: 0) % TALK.size
        val count = (duration / 45).toInt().coerceIn(8, 160)
        val step = (duration - 90) / count
        return List(count) { i -> QuoteLine(30 + i * step, TALK[(i + shift) % TALK.size]) }
    }
}
