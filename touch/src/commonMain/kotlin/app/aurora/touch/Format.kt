package app.aurora.touch

import app.aurora.silo.Item

/**
 * Drops a trailing slash and adds a scheme when none was typed: http:// for a home-network
 * address, https:// for anything on the internet, which the app only reaches encrypted.
 */
fun serverAddress(raw: String): String {
    val s = raw.trim().trimEnd('/')
    if (s.startsWith("http://", true) || s.startsWith("https://", true)) return s
    val host = s.substringBefore('/').let { if (it.startsWith("[")) it.substringBefore(']') + "]" else it.substringBeforeLast(':', it) }
    return if (app.aurora.silo.isPrivateHost(host)) "http://$s" else "https://$s"
}

/** "1 h 52 min", "48 min". Null when the length is unknown. */
fun runtimeText(minutes: Int?): String? {
    val m = minutes?.takeIf { it > 0 } ?: return null
    return if (m < 60) "$m min" else if (m % 60 == 0) "${m / 60} h" else "${m / 60} h ${m % 60} min"
}

/** The line under a title on its page: year, length or seasons, age rating. */
fun factsLine(item: Item): String = buildList {
    item.year?.let { add(it.toString()) }
    if (item.isSeries) item.seasonCount?.takeIf { it > 0 }?.let { add(if (it == 1) "1 season" else "$it seasons") }
    else runtimeText(item.runtime ?: item.totalSeconds.takeIf { it > 0 }?.let { (it / 60).toInt() })?.let { add(it) }
    item.contentRating?.takeIf { it.isNotBlank() }?.let { add(it) }
}.joinToString("  ·  ")

/** "Resume from 42 min" or "Play". Episodes name themselves on a series page. */
fun playLabel(item: Item): String {
    val left = item.resumeSeconds
    return if (left >= 60 && !item.played) "Resume from ${runtimeText((left / 60).toInt())}" else "Play"
}

/** The words for an episode card: "S2:E5  The Long Night". */
fun episodeLine(e: Item): String = listOfNotNull(e.episodeLabel, e.title.takeIf { it.isNotBlank() }).joinToString("  ")

/** Grid columns for a width in dp: posters about 110 dp wide on a phone, 150 dp on a tablet. */
fun posterColumns(widthDp: Int): Int = when {
    widthDp >= 840 -> (widthDp / 150).coerceAtLeast(6)
    widthDp >= 600 -> (widthDp / 135).coerceAtLeast(4)
    else -> (widthDp / 112).coerceIn(3, 4)
}

/**
 * The columns of a grid that is all here: on a tablet a short list gets larger posters and a last row
 * as full as can be, so no poster stands alone under a full row. [base] is what the width asks for.
 */
fun evenColumns(base: Int, count: Int): Int {
    if (base < 4 || count == 0 || count > base * 3) return base
    val least = maxOf(3, base - 2)
    if (count <= least) return least
    return (least..base + 1).minWith(compareBy({ (it - count % it) % it }, { kotlin.math.abs(base - it) }))
}

/** A tablet or an unfolded phone: the side rail replaces the bottom bar. */
fun isWide(widthDp: Int): Boolean = widthDp >= 600
