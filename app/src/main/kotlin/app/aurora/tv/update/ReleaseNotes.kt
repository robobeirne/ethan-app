package app.aurora.tv.update

/** One line of a release's notes, as the update page shows it. */
data class NoteLine(val text: String, val kind: Kind) {
    enum class Kind { Heading, Bullet, Text }
}

/**
 * A release's notes for a television: each point's first sentence, without the version as a title, the
 * parts about phones, and the line on checksums. Marks of the notes' own writing (**, `) are taken out.
 */
fun tvNotes(body: String?, version: String): List<NoteLine> {
    val out = mutableListOf<NoteLine>()
    var skip = false
    for (raw in body.orEmpty().lines()) {
        val line = raw.trim()
        val text = line.trimStart('#', '-', '*', ' ').replace("**", "").replace("`", "").trim()
        if (text.isEmpty()) continue
        if (line.startsWith("#")) {
            skip = PHONE.containsMatchIn(text) && !text.contains("Fire TV", ignoreCase = true)
            if (!skip && text.trimStart('v', 'V') != version && !text.equals("Fire TV", ignoreCase = true)) out += NoteLine(text, NoteLine.Kind.Heading)
            continue
        }
        if (skip || ".sha256" in text) continue
        val bullet = line.startsWith("- ") || line.startsWith("* ")
        out += if (bullet) NoteLine(text.split(SENTENCE, limit = 2).first(), NoteLine.Kind.Bullet) else NoteLine(text, NoteLine.Kind.Text)
    }
    // A heading with nothing left under it says nothing.
    return out.filterIndexed { i, n -> n.kind != NoteLine.Kind.Heading || (out.getOrNull(i + 1)?.let { it.kind != NoteLine.Kind.Heading } ?: false) }
}

/** Where one sentence ends and the next begins: "0.51.0 is out" is one sentence. */
private val SENTENCE = Regex("(?<=[.!?])\\s+(?=\\p{Lu})")
private val PHONE = Regex("phone|tablet|ipad", RegexOption.IGNORE_CASE)
