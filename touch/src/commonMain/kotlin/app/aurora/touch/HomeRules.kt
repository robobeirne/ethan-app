package app.aurora.touch

import app.aurora.silo.discover.Continue
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.silo.RecommendationRow
import app.aurora.silo.discover.isForeign

/*
 * Home's rules, as the TV app applies them (0.47). Pure functions over the server's rows, so the
 * phone, the tablet and the TV show the same page from the same answer.
 */

const val CW_FILMS = "cw-films"
const val CW_SERIES = "cw-series"
const val CW_ALL = "cw-all"

/**
 * Continue Watching split into films and series, then one Trending row and one Recently Added row,
 * each where its first copy stood. A server lists the same kind of row once for the whole server
 * and once per library; the copies said the same thing three times.
 */
fun tidyHome(sections: List<HomeSection>): List<HomeSection> {
    val resume = sections.filter { it.isResumeRow || it.isNextUpRow }
    val out = mutableListOf<HomeSection>()
    if (resume.isNotEmpty()) {
        val all = resume.flatMap { it.items }
        val films = Continue.recentFirst(all.filter { !it.isEpisode && !it.isSeries }.distinctBy { it.id })
        val inProgress = Continue.recentFirst(resume.filter { !it.isNextUpRow }.flatMap { it.items }.filter { it.isEpisode || it.isSeries })
        val next = resume.filter { it.isNextUpRow }.flatMap { it.items }
        val series = (inProgress + next).distinctBy { it.seriesId ?: it.id }
        if (films.isNotEmpty()) out += HomeSection(CW_FILMS, "Continue Watching Films", "continue_watching", items = films)
        if (series.isNotEmpty()) out += HomeSection(CW_SERIES, "Continue Watching Series", "continue_watching", items = series)
    }
    val rest = sections.filter { !it.isResumeRow && !it.isNextUpRow }
    val trending = rest.filter(::isTrending)
    val added = rest.filter(::isRecentlyAdded)
    val addedOne = added.firstOrNull { it.libraryId == null && added.size > 1 }?.let { listOf(it) }
        ?: added.takeIf { it.size > 1 }?.let { rows ->
            listOf(rows.first().copy(title = "Recently Added", items = rows.flatMap { it.items }.distinctBy { it.id }.sortedByDescending { it.addedAt.orEmpty() }.take(30), libraryId = null))
        } ?: added
    var trendingDone = false
    var addedDone = false
    for (s in rest) when {
        isTrending(s) -> if (!trendingDone) { trendingDone = true; out += trending.first() }
        isRecentlyAdded(s) -> if (!addedDone) { addedDone = true; out += addedOne }
        else -> out += s
    }
    return out
}

private fun isTrending(s: HomeSection) = s.sectionType.startsWith("trending") || s.title.contains("trending", ignoreCase = true)

private fun isRecentlyAdded(s: HomeSection) = s.sectionType == "recently_added" || s.sectionType == "new_to_library" ||
    Regex("^(recently added|just added|new on (your )?server)", RegexOption.IGNORE_CASE).containsMatchIn(s.title.trim())

/** The rows of what was begun as one: the last watched first, then what comes next in a series. */
fun oneRow(begun: List<HomeSection>): HomeSection {
    val (started, next) = begun.flatMap { it.items }.distinctBy { it.id }.partition { it.progress != null || !it.progressUpdatedAt.isNullOrBlank() }
    return HomeSection(CW_ALL, "Continue Watching", "continue_watching", items = Continue.recentFirst(started) + next)
}

/**
 * How Home shows what was begun. A phone has one row, the title watched last first, whatever it is: a series is as near as a
 * film. A [wide] page has room for two, and joins them when one is short.
 */
fun begunRows(begun: List<HomeSection>, wide: Boolean): List<HomeSection> = when {
    begun.size < 2 || wide && begun.none { it.items.size <= 2 } -> begun
    else -> listOf(oneRow(begun))
}

/** Silo's For You rows after the rows that resume and the first row after them, skipping names Home already shows. */
fun withServerRows(sections: List<HomeSection>, rows: List<RecommendationRow>): List<HomeSection> {
    if (rows.isEmpty()) return sections
    val names = sections.map { it.title.lowercase() }.toSet()
    val extra = rows.filter { it.items.isNotEmpty() && it.title.lowercase() !in names }
        .mapIndexed { i, r -> HomeSection("silo-fy-$i", r.title, "recommendation_${r.type}", items = r.items) }
    val firstOther = sections.indexOfFirst { !it.isResumeRow && !it.isNextUpRow }
    val at = if (firstOther < 0) sections.size else firstOther + 1
    return sections.take(at) + extra + sections.drop(at)
}

/**
 * Home's rows with foreign-language titles taken out, where Silo says what language a title is in.
 * What the viewer started, finished or saved stays: Continue Watching, Next Up, My List.
 */
fun withoutForeign(sections: List<HomeSection>, on: Boolean = true): List<HomeSection> {
    if (!on) return sections
    return sections.map { s ->
        if (s.isResumeRow || s.isNextUpRow || s.sectionType in setOf("watchlist", "my_list", "favorites", "continue_watching", "next_up")) s
        else s.copy(items = s.items.filter { !it.isForeign })
    }.filter { it.items.isNotEmpty() || it.collections.isNotEmpty() }
}

/** The new row [id] set right below Continue watching, or first where there is none: what was just added is what one looks for. */
internal fun newRowFirst(rows: List<app.aurora.silo.SectionSetting>, id: String): List<app.aurora.silo.SectionSetting> {
    val new = rows.firstOrNull { it.id == id } ?: return rows
    val rest = rows - new
    val begun = rest.indexOfFirst { it.sectionType == "continue_watching" || it.label.equals("Continue watching", ignoreCase = true) }
    return rest.take(begun + 1) + new + rest.drop(begun + 1)
}

/** The title watched last, film or series: Home opens on it, as most evenings start by carrying on. */
fun resumeLead(sections: List<HomeSection>): Item? {
    val rows = sections.filter { (it.isResumeRow || it.isNextUpRow) && it.items.isNotEmpty() }
    return rows.flatMap { it.items }.filter { !it.progressUpdatedAt.isNullOrBlank() }.maxByOrNull { it.progressUpdatedAt.orEmpty() }
        ?: rows.firstOrNull()?.items?.first()
}

/** The rows without the title [lead] that the big picture already carries on with. A row that held only that goes. */
fun onceEach(sections: List<HomeSection>, lead: Item?): List<HomeSection> = if (lead == null) sections else sections.mapNotNull { s ->
    if (!s.isResumeRow && !s.isNextUpRow) s else s.copy(items = s.items.filter { it.id != lead.id }).takeIf { it.items.isNotEmpty() }
}

/** The server's pick, else the first title of the first row that does not resume. */
fun featuredOf(sections: List<HomeSection>): Item? =
    sections.firstOrNull { it.featured && it.items.isNotEmpty() }?.items?.first()
        ?: sections.firstOrNull { !it.isResumeRow && it.items.isNotEmpty() }?.items?.first()
        ?: sections.firstOrNull { it.items.isNotEmpty() }?.items?.first()

fun isTopTen(s: HomeSection) = s.sectionType in setOf("trending_on_server", "most_watched", "top_10") || s.title.startsWith("Top 10", ignoreCase = true)

/** The one row of Home that stands as posters: what is new on the server, as on a shelf. Episodes stay wide. */
fun shelfRow(sections: List<HomeSection>): String? = sections.firstOrNull { s ->
    s.sectionType in setOf("recently_added", "recently_released") && !s.isResumeRow && !isTopTen(s) && s.items.size >= 5 && s.items.none { it.isEpisode }
}?.id

/** Rank by detail target for the first Top 10 row. */
fun topTenOf(sections: List<HomeSection>): Map<String, Int> =
    sections.firstOrNull(::isTopTen)?.items?.take(10)?.mapIndexed { i, it -> it.detailTarget to i + 1 }?.toMap().orEmpty()

/** Card width for a screen width: three and a bit posters on a phone, more on a tablet. */
fun cardWidthDp(widthDp: Int): Int = when {
    widthDp >= 840 -> 150
    widthDp >= 600 -> 136
    else -> ((widthDp - 40) / 3.1f).toInt().coerceIn(96, 130)
}
