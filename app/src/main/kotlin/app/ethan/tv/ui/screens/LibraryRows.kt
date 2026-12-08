package app.ethan.tv.ui.screens

import app.ethan.silo.HomeSection
import app.ethan.silo.Item
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** The date [days] ago as YYYY-MM-DD, the form Silo dates come in, so strings compare in date order. */
fun cutoffDate(days: Int, now: Calendar = Calendar.getInstance()): String {
    val c = now.clone() as Calendar
    c.add(Calendar.DAY_OF_YEAR, -days)
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.time)
}

/**
 * One name per service. TMDB lists the same broadcaster under several names
 * over the years: HBO, HBO Max and Max are one row.
 */
fun brandOf(name: String): String = when (name.trim().lowercase()) {
    "hbo", "hbo max", "max" -> "HBO"
    "amazon", "amazon prime video", "prime video", "amazon studios", "amazon mgm studios" -> "Prime Video"
    "apple tv+", "apple tv", "apple tv plus" -> "Apple TV+"
    "disney+", "disney plus" -> "Disney+"
    "bbc one", "bbc two", "bbc three", "bbc four", "bbc iplayer" -> "BBC"
    "channel 4", "e4", "all 4" -> "Channel 4"
    "itv", "itv1", "itv2", "itvx" -> "ITV"
    "paramount+", "paramount plus" -> "Paramount+"
    else -> name.trim()
}

/** When a title was last new: a series' latest episode, else its premiere; a film's release. */
val Item.newDate: String? get() = if (isSeries) lastAirDate ?: firstAirDate else releaseDate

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
    return HomeSection("fresh-$kind", if (kind == "movies") "New Releases" else "New Episodes", "recently_released", items = l.take(30))
}

/** Sorts for the All Films and All Series grids: Silo sort field to label. */
fun gridSorts(kind: String): List<Pair<String, String>> = if (kind == "movies") listOf(
    "added_at" to "Recently added",
    "release_date" to "Release date",
    "title" to "A to Z",
    "rating_imdb" to "IMDb score",
    "rating_rt_critic" to "Tomatometer",
    "runtime" to "Shortest first",
) else listOf(
    "last_air_date" to "Latest episode",
    "latest_episode_added" to "New episodes on server",
    "added_at" to "Recently added",
    "release_date" to "First aired",
    "title" to "A to Z",
    "rating_imdb" to "IMDb score",
)

/** A to Z and Shortest first run upwards, every other sort newest or highest first. */
fun sortDescending(field: String) = field !in setOf("title", "runtime")
