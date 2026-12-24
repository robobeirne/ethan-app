package app.aurora.tv.ui.screens

import app.aurora.tv.Brand
import app.aurora.silo.HomeSection
import app.aurora.silo.discover.Continue
import app.aurora.silo.Item
import app.aurora.silo.discover.brandOf
import app.aurora.silo.discover.isForeign
import app.aurora.silo.discover.newDate
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll

/** The date [days] ago as YYYY-MM-DD, the form Silo dates come in, so strings compare in date order. */
fun cutoffDate(days: Int, now: Calendar = Calendar.getInstance()): String {
    val c = now.clone() as Calendar
    c.add(Calendar.DAY_OF_YEAR, -days)
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.time)
}

/**
 * Rows by network for series and by studio for films:
 * "New on HBO" holds what aired or came out since [cutoff], newest first,
 * and "HBO Series" or "From A24" holds the rest. Only brands with at least
 * three titles get rows, at most [brands] of them, biggest first.
 */
fun brandRows(all: List<Item>, kind: String, cutoff: String, brands: Int = 4): Pair<List<HomeSection>, List<HomeSection>> {
    val series = kind != "movies"
    val names: (Item) -> List<String> = { (if (series) it.networks else it.studios).map(::brandOf).distinct() }
    val byBrand = all.flatMap { t -> names(t).map { it to t } }.groupBy({ it.first }, { it.second })
        .filterValues { it.size >= 3 }.entries.sortedByDescending { it.value.size }.take(brands)
    val fresh = mutableListOf<HomeSection>()
    val full = mutableListOf<HomeSection>()
    for ((brand, titles) in byBrand) {
        val slug = brand.lowercase().filter(Char::isLetterOrDigit)
        val recent = titles.filter { (it.newDate ?: "") >= cutoff }.sortedByDescending { it.newDate }
        if (recent.size >= 2) fresh += HomeSection("new-$slug-$kind", if (series) "New on $brand" else "New from $brand", "brand_new", items = recent.take(30))
        if (titles.size >= 4) full += HomeSection("brand-$slug-$kind", if (series) "$brand Series" else "From $brand", "brand",
            items = titles.sortedByDescending { it.newDate ?: "" }.take(30))
    }
    return fresh to full
}

/** Every title new since [cutoff], newest first: "New Episodes" for series, "New Releases" for films. */
fun newRow(all: List<Item>, kind: String, cutoff: String): HomeSection? {
    val l = all.filter { (it.newDate ?: "") >= cutoff }.sortedByDescending { it.newDate }
    if (l.size < 3) return null
    return HomeSection("fresh-$kind", if (kind == "movies") "Newest Releases" else "Just Aired on TV", "recently_released", items = l.take(30))
}

/** Sorts for the All Films and All Series grids: Silo sort field to label. */
fun gridSorts(kind: String): List<Pair<String, String>> = if (kind == "movies") listOf(
    "added_at" to "Added to server",
    "release_date" to "Release date",
    "title" to "A to Z",
    "rating_imdb" to "IMDb score",
    "rating_tmdb" to "TMDB score",
    "rating_rt_critic" to "Tomatometer",
    "runtime" to "Running time",
) else listOf(
    // Three different clocks: when the newest episode aired on TV, when it reached the server,
    // and when the series itself first reached the server.
    "last_air_date" to "Episode aired",
    "latest_episode_added" to "Episode added to server",
    "added_at" to "Series added to server",
    "release_date" to "Premiere date",
    "title" to "A to Z",
    "rating_imdb" to "IMDb score",
    "rating_tmdb" to "TMDB score",
)

/** A to Z and Shortest first run upwards, every other sort newest or highest first. */
fun sortDescending(field: String) = field !in setOf("title", "runtime")

/**
 * The Films or Series page, built for this profile from the whole library:
 *
 * Continue Watching, Top Picks for You, New on Your Server, New Episodes,
 * Because You Watched, New on each network, More of the lists you like most,
 * Silo's award collections, Hidden Gems, a daily mix of the other lists,
 * Something Different, and A to Z. Every list's titles are ordered for you.
 */
fun libraryRows(
    d: app.aurora.tv.Discovery, kind: String, cutoff: String, seed: Int, fresh: List<HomeSection> = emptyList(),
    /** True keeps foreign-language titles out of every row but Continue Watching and their own row. */
    foreignApart: Boolean = true,
): List<HomeSection> {
    val every = d.titles(kind).sortedByDescending { it.addedAt ?: "" }
    if (every.isEmpty()) return emptyList()
    val all = if (foreignApart) every.filter { !it.isForeign } else every
    val t = d.taste
    val word = if (kind == "movies") "Films" else "Series"
    val rows = mutableListOf<HomeSection>()
    fun add(id: String, title: String, items0: List<Item>, type: String = "genre", min: Int = 3, featured: Boolean = false) {
        val items = if (foreignApart && id != "cw" && id != "foreign") items0.filter { !it.isForeign } else items0
        if (items.size >= min && rows.none { it.id == "$id-$kind" }) rows += HomeSection("$id-$kind", title, type, featured = featured, items = items.take(30))
    }
    val lists = d.lists(kind)
    val because = t.becauseYouWatched(kind, rows = 3)
    val favourites = t.favouriteLists(lists, 4)

    add("cw", "Continue Watching", every.filter { it.progress != null && !it.played }.sortedByDescending { it.progressUpdatedAt ?: "" }, "continue_watching", 1)
    if (t.personal) add("picks", "Top Picks for You", t.topPicks(kind, 20), "recommended_for_you", 4, featured = true)
    if (fresh.isEmpty()) {
        add("new", "New on Your Server", all.take(20), "recently_added", 1, featured = !t.personal)
        newRow(all, kind, cutoff)?.let { add(it.id.removeSuffix("-$kind"), it.title, it.items, it.sectionType) }
    } else fresh.forEachIndexed { i, r -> add(r.id.removeSuffix("-$kind"), r.title, r.items, r.sectionType, 1, featured = i == 0 && !t.personal) }
    because.getOrNull(0)?.let { (a, l) -> add("byw-${a.id}", "Because You Watched ${a.title}", l, "because_you_watched") }
    val (fresh, _) = brandRows(all, kind, cutoff)
    fresh.forEach { add(it.id.removeSuffix("-$kind"), it.title, it.items, it.sectionType, 2) }
    favourites.getOrNull(0)?.let { add("more-${it.id}", "More ${it.title}", it.items) }
    lists.filter { it.group == app.aurora.silo.discover.ListGroup.Awards }.forEach { add(it.id, it.title, it.items, "collection") }
    because.getOrNull(1)?.let { (a, l) -> add("byw-${a.id}", "Because You Watched ${a.title}", l, "because_you_watched") }
    favourites.getOrNull(1)?.let { add("more-${it.id}", "More ${it.title}", it.items) }
    lists.firstOrNull { it.id == "gems" }?.let { g -> add("gems", if (t.personal) "Hidden Gems for You" else "Hidden Gems", g.items.filter { !it.played }, min = 4) }

    // A daily mix of the other lists, one group at a time so no kind of list crowds the page.
    val skip = setOf(app.aurora.silo.discover.ListGroup.Yours, app.aurora.silo.discover.ListGroup.Picture, app.aurora.silo.discover.ListGroup.Awards)
    val taken = favourites.map { it.id }.toSet() + "gems"
    val pool = lists.filter { it.group !in skip && it.id !in taken && it.items.size >= 4 && it.items.size < all.size }
        .shuffled(kotlin.random.Random(seed)).groupBy { it.group }.values.map { it.toMutableList() }
    val mix = mutableListOf<app.aurora.silo.discover.TitleList>()
    while (mix.size < 16 && pool.any { it.isNotEmpty() }) for (g in pool) if (g.isNotEmpty() && mix.size < 16) mix += g.removeAt(0)
    mix.forEachIndexed { i, l ->
        add("list-${l.id}", l.title, l.items)
        if (i == 5) because.getOrNull(2)?.let { (a, items) -> add("byw-${a.id}", "Because You Watched ${a.title}", items, "because_you_watched") }
        if (i == 9) favourites.drop(2).forEach { f -> add("more-${f.id}", "More ${f.title}", f.items) }
    }
    if (kind == "movies") add("quick", if (t.personal) "Quick Watches for You" else "Under 90 Minutes", t.rank(all.filter { (it.runtime ?: 999) < 95 && !it.played }), min = 4)
    add("different", "Something Different", t.somethingDifferent(kind), min = 4)
    // Foreign-language titles in a row of their own, best for this profile first. The Foreign language
    // section of Categories holds the rest, by language.
    if (foreignApart) add("foreign", if (kind == "movies") "Foreign-Language Films" else "Foreign-Language Series", t.rank(every.filter { it.isForeign }), "genre", 3)
    add("az", "All $word A to Z", all.sortedBy { it.title.removePrefix("The ").lowercase() }, "library", 1)
    return rows
}

/**
 * The newest rows straight from Silo, so they cover the whole server however big. Films:
 * Just Added to Your Server and Newest Releases. Series: Just Aired on TV (newest episode by
 * broadcast date), New Episodes on Your Server (newest episode by the day it reached Silo) and
 * New Series on Your Server (shows Silo gained). 30 titles each. A row Silo fails to send is left out.
 */
suspend fun serverRows(catalog: app.aurora.silo.Catalog, kind: String, foreignApart: Boolean = true): List<HomeSection> = kotlinx.coroutines.coroutineScope {
    val type = if (kind == "movies") "movie" else "series"
    val rows = if (kind == "movies") listOf("added_at" to "Just Added to Your Server", "release_date" to "Newest Releases")
        else listOf("last_air_date" to "Just Aired on TV", "latest_episode_added" to "New Episodes on Your Server", "added_at" to "New Series on Your Server")
    rows.map { (sort, title) ->
        async {
            runCatching { catalog.query(app.aurora.silo.CatalogQuery(type = type, sort = sort, limit = 30, skipTotal = true).englishOnly(foreignApart)).items }.getOrNull()
                ?.takeIf { it.isNotEmpty() }?.let { HomeSection("srv-$sort-$kind", title, if (sort == "added_at") "recently_added" else "recently_released", items = it) }
        }
    }.awaitAll().filterNotNull()
}

/**
 * Aurora's picks added to Silo's Home: up to two Because You Watched rows,
 * after the first two rows, across films and series.
 */
fun withRecommendations(sections: List<HomeSection>, d: app.aurora.tv.Discovery, foreignApart: Boolean = true): List<HomeSection> {
    if (!d.taste.personal) return sections
    val extra = d.taste.becauseYouWatched(null, rows = 2).map { (a, l) -> HomeSection("${Brand.KEY}-byw-${a.id}", "Because You Watched ${a.title}", "because_you_watched", items = if (foreignApart) l.filter { !it.isForeign } else l) }
        .filter { it.items.size >= 3 }
        .filter { r -> sections.none { it.title.equals(r.title, true) } }
    if (extra.isEmpty()) return sections
    val at = minOf(2, sections.size)
    return sections.take(at) + extra + sections.drop(at)
}

/** Adds "English, or no language on record" to [this] when foreign-language titles live apart. */
fun app.aurora.silo.CatalogQuery.englishOnly(on: Boolean = true): app.aurora.silo.CatalogQuery =
    if (on) copy(anyOf = anyOf + app.aurora.silo.discover.ListQueries.englishGroups) else this

/**
 * Home's rows with foreign-language titles taken out, where Silo says what language a title is in.
 * What the viewer started, finished or saved stays as it is: Continue Watching, Next Up, My List.
 */
fun withoutForeign(sections: List<HomeSection>, on: Boolean = true): List<HomeSection> {
    if (!on) return sections
    return sections.map { s ->
        if (s.isResumeRow || s.isNextUpRow || s.sectionType in setOf("watchlist", "my_list", "favorites", "continue_watching", "next_up")) s
        else s.copy(items = s.items.filter { !it.isForeign })
    }.filter { it.items.isNotEmpty() || it.collections.isNotEmpty() }
}

/** Changes once a day and per profile, so the mix of rows stays put through a day and differs between people. */
fun dailySeed(profile: String?): Int = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR) * 31 + (profile?.hashCode() ?: 0)

/** "1 title", "12 titles". */
fun titlesLabel(n: Int) = if (n == 1) "1 title" else "$n titles"

/**
 * Home as the household asked for it (0.47): Continue Watching split into films and series, then one
 * Trending row and one Recently Added row, each where its first copy stood. A server lists the same
 * kind of row once for the whole server and once per library ("Recently Added", "Recently Added TV",
 * "Recently Added Movies"): the copies said the same thing three times.
 */
fun tidyHome(sections: List<HomeSection>): List<HomeSection> {
    val resume = sections.filter { it.isResumeRow || it.isNextUpRow }
    val out = mutableListOf<HomeSection>()
    if (resume.isNotEmpty()) {
        val all = resume.flatMap { it.items }
        val films = Continue.recentFirst(all.filter { !it.isEpisode && !it.isSeries }.distinctBy { it.id })
        // The row Silo made, watched last first, then a Next Up row of its own: one card per series.
        val inProgress = Continue.recentFirst(resume.filter { !it.isNextUpRow }.flatMap { it.items }.filter { it.isEpisode || it.isSeries })
        val next = resume.filter { it.isNextUpRow }.flatMap { it.items }
        val series = (inProgress + next).distinctBy { it.seriesId ?: it.id }
        if (films.isNotEmpty()) out += HomeSection(CW_FILMS, "Continue Watching Films", "continue_watching", items = films)
        if (series.isNotEmpty()) out += HomeSection(app.aurora.tv.ui.components.MERGED_ROW, "Continue Watching Series", "continue_watching", items = series)
    }
    val rest = sections.filter { !it.isResumeRow && !it.isNextUpRow }
    val trending = rest.filter(::isTrending)
    val added = rest.filter(::isRecentlyAdded)
    // The whole server's own row if there is one. Otherwise the libraries' rows as one, newest first.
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

const val CW_FILMS = "cw-films"

private fun isTrending(s: HomeSection) = s.sectionType.startsWith("trending") || s.title.contains("trending", ignoreCase = true)

private fun isRecentlyAdded(s: HomeSection) = s.sectionType == "recently_added" || s.sectionType == "new_to_library" ||
    Regex("^(recently added|just added|new on (your )?server)", RegexOption.IGNORE_CASE).containsMatchIn(s.title.trim())

/**
 * The Films or Series page as the household asked for it (0.47): Continue Watching, then what reached
 * the server last, then the newest releases. Sagas, networks, studios, directors and decades follow as
 * tiles. The brand rows ("New from ..."), Because You Watched and the daily mix of lists are gone.
 */
fun libraryHomeRows(d: app.aurora.tv.Discovery, kind: String, fresh: List<HomeSection>, foreignApart: Boolean = true, book: Continue.Book? = null): List<HomeSection> {
    val every = d.titles(kind).sortedByDescending { it.addedAt ?: "" }
    val rows = mutableListOf<HomeSection>()
    // The library read knows how far you are, and [book] knows when that was.
    val cw = every.filter { it.progress != null && !it.played }.let { book?.sort(it) ?: Continue.recentFirst(it) }
    if (cw.isNotEmpty()) rows += HomeSection("cw-$kind", "Continue Watching", "continue_watching", items = cw.take(30))
    val films = kind == "movies"
    // Films: Recently Added, then Newest Releases. Series: Recently Added, New Episodes on the server, then Just Aired on TV.
    val order = if (films) listOf("srv-added_at-$kind", "srv-release_date-$kind") else listOf("srv-added_at-$kind", "srv-latest_episode_added-$kind", "srv-last_air_date-$kind")
    val names = if (films) listOf("Recently Added", "Newest Releases") else listOf("Recently Added", "New Episodes", "Just Aired")
    order.forEachIndexed { i, id -> fresh.firstOrNull { it.id == id }?.let { r -> rows += r.copy(title = names[i], featured = i == 0 && cw.isEmpty()) } }
    if (fresh.isEmpty()) {
        // No answer from the server: the library read stands in for it.
        val all = if (foreignApart) every.filter { !it.isForeign } else every
        if (all.isNotEmpty()) rows += HomeSection("new-$kind", "Recently Added", "recently_added", featured = cw.isEmpty(), items = all.take(30))
    }
    return rows
}
