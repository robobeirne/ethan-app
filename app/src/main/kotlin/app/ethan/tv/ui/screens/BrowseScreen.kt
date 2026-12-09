package app.ethan.tv.ui.screens

import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import app.ethan.silo.CatalogQuery
import app.ethan.silo.Facets
import app.ethan.silo.Letter
import app.ethan.tv.ui.components.FocusTrail
import app.ethan.silo.QueryRule
import app.ethan.silo.Rules
import app.ethan.tv.LocalGraph
import app.ethan.tv.ui.components.Art
import app.ethan.tv.ui.components.Centered
import app.ethan.tv.ui.components.EmptyNote
import app.ethan.tv.ui.components.ErrorPanel
import app.ethan.tv.ui.components.Gap
import app.ethan.tv.ui.components.Icons
import app.ethan.tv.ui.components.Load
import app.ethan.tv.ui.components.OptionPanel
import app.ethan.tv.ui.components.Spinner
import app.ethan.tv.ui.components.focusSoon
import app.ethan.tv.ui.components.rememberLoader
import app.ethan.tv.ui.nav.BrowseFilter
import app.ethan.tv.ui.theme.G
import app.ethan.tv.ui.theme.T
import app.ethan.tv.ui.theme.Type
import java.util.Locale

/** Sorts people ask for, by Silo's sort field. */
val SORTS = listOf(
    "added_at" to "Added to server", "release_date" to "Release date", "title" to "A to Z",
    "rating_imdb" to "IMDb score", "rating_tmdb" to "TMDB score", "rating_rt_critic" to "Critics score", "rating_rt_audience" to "Audience score",
    "runtime" to "Running time", "random" to "Shuffle",
)

fun languageName(code: String): String = Locale.forLanguageTag(code).getDisplayLanguage(Locale.UK).ifBlank { code }
fun countryName(code: String): String = Locale("", code).getDisplayCountry(Locale.UK).ifBlank { code }

fun BrowseFilter.rules(): List<QueryRule> = buildList {
    preset?.let { app.ethan.silo.discover.MicroGenres.find(it) }?.let { addAll(it.all) }
    genre?.let { add(Rules.genre(it)) }
    decade?.let { add(Rules.years(it, it + 9)) }
    country?.let { add(Rules.country(it)) }
    language?.let { add(Rules.language(it)) }
    when {
        minImdb != null && maxImdb != null -> add(Rules.imdbBetween(minImdb, maxImdb))
        minImdb != null -> add(Rules.imdbAtLeast(minImdb))
        maxImdb != null -> add(Rules.imdbBelow(maxImdb))
    }
    critics?.let { pctRange("rating_rt_critic", it) }?.let(::add)
    audience?.let { pctRange("rating_rt_audience", it) }?.let(::add)
    when (watched) {
        "unwatched" -> add(Rules.watched(false))
        "watched" -> add(Rules.watched(true))
        "inprogress" -> add(Rules.inProgress(true))
    }
}

/**
 * The filter as a Silo query. With [foreignApart], a filter that names no language or country
 * (Action, the 1990s, IMDb 8 and up) holds English titles only; one that does ("Korean TV",
 * Language: Danish) holds what it names.
 */
fun BrowseFilter.toQuery(foreignApart: Boolean = false): CatalogQuery {
    val rules = rules()
    // A channel's grid holds every series it made, in any language.
    val network = app.ethan.silo.discover.Networks.anyOf(preset)
    val any = preset?.let { app.ethan.silo.discover.MicroGenres.find(it) }?.any.orEmpty() + listOfNotNull(network)
    val namesPlace = network != null || (rules + any.flatten()).any { it.field == "original_language" || it.field == "country" }
    return CatalogQuery(
        type = type ?: "video", rules = rules, sort = sort, desc = sortDescending(sort, flip), limit = GRID_PAGE, libraryId = libraryId,
        anyOf = any + if (foreignApart && !namesPlace) listOf(app.ethan.silo.discover.ListQueries.englishGroup) else emptyList(),
    )
}

/** IMDb ranges offered first, as "from-to" with either end open. */
val SCORE_RANGES = listOf("-" to "Any score", "8.0-" to "8 and up", "7.0-" to "7 and up", "6.0-" to "6 and up",
    "7.0-8.0" to "7 to 8", "6.0-7.0" to "6 to 7", "-6.0" to "Under 6")
val SCORE_STEPS = listOf(1.0, 2.0, 3.0, 4.0, 5.0, 5.5, 6.0, 6.5, 7.0, 7.5, 8.0, 8.5, 9.0, 9.5, 10.0)

/** Rotten Tomatoes ranges in percent, as "from-to" with either end open. 60% is the Fresh line. */
val PCT_RANGES = listOf("" to "Any score", "90-" to "90% and up", "75-" to "75% and up", "60-" to "Fresh: 60% and up", "-60" to "Rotten: under 60%")

private fun pctRange(field: String, key: String): QueryRule? =
    key.split('-').takeIf { it.size == 2 }?.let { (a, b) -> Rules.scoreRange(field, a.toDoubleOrNull(), b.toDoubleOrNull()) }

fun pctLabel(name: String, key: String?): String = when {
    key == null -> "Any $name"
    key.startsWith("-") -> "$name under ${key.drop(1)}%"
    else -> "$name ${key.substringBefore('-')}% and up"
}

fun rangeKey(min: Double?, max: Double?) = "${min ?: ""}-${max ?: ""}"

fun scoreLabel(min: Double?, max: Double?): String = when {
    min != null && max != null -> "IMDb ${trim(min)} to ${trim(max)}"
    min != null -> "IMDb ${trim(min)} and up"
    max != null -> "IMDb under ${trim(max)}"
    else -> "Any IMDb score"
}

private fun trim(d: Double) = if (d % 1.0 == 0.0) d.toInt().toString() else d.toString()

/** A browse screen opened from a genre button, a keyword or a details page. */
@Composable
fun BrowseScreen(filter: BrowseFilter) {
    Box(Modifier.fillMaxSize().background(G.ground)) { BrowsePage(filter, persist = false) }
}

/**
 * The full library as a poster grid with real filters: genre, decade,
 * country, language, IMDb score, watched state and eight sorts. On the
 * Browse tab the filter is saved per profile.
 */
@Composable
fun BrowsePage(initial: BrowseFilter, persist: Boolean) {
    val graph = LocalGraph.current
    var f by rememberSaveable(initial.encode(), saver = androidx.compose.runtime.saveable.Saver({ it.value.encode() }, { mutableStateOf(BrowseFilter.decode(it) ?: BrowseFilter()) })) { mutableStateOf(initial) }
    var open by remember { mutableStateOf<String?>(null) }
    // Set when a pick opens the next panel (a custom range's top), so the panel's close leaves it open.
    var chained by remember { mutableStateOf(false) }
    val facets = rememberLoader(f.type to graph.demo) { graph.catalog.facets(f.type?.takeIf { it != "video" }) }
    // A to Z jump on a title sort: the letter's position seeks the server's list.
    var jump by rememberSaveable(f.encode()) { mutableStateOf<Letter?>(null) }
    val gridFirst = remember { FocusRequester() }
    androidx.activity.compose.BackHandler(enabled = jump != null && FocusTrail.panels == 0) { jump = null }
    val letters = if (f.sort == "title") rememberLoader(f.encode() to graph.demo) { graph.catalog.letters(f.toQuery(graph.settings.foreignApart)) }.load.let { (it as? Load.Ready)?.value } else null
    val results = rememberLoader(Triple(f.encode(), graph.demo, jump?.position)) { graph.catalog.query(f.toQuery(graph.settings.foreignApart).copy(seek = jump?.position)) }
    val firstChip = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    fun update(n: BrowseFilter) { f = n; if (persist) graph.settings.browseFilter = n.encode() }

    val fx = (facets.load as? Load.Ready<Facets>)?.value ?: Facets()
    // Score sorts the server can't fill are left out: a Tomatometer sort with no scores is just A to Z.
    val scores = rememberScoreSorts(f.type?.takeIf { it != "video" })
    val sorts = withScores(SORTS, scores)
    // A saved or linked sort the server can't fill (Tomatometer with no scores) would quietly sort A to Z.
    LaunchedEffect(scores, f.sort) { if (scores != null && sorts.none { it.first == f.sort }) update(f.copy(sort = "added_at", flip = false)) }
    val heading = f.title ?: when (f.type) { "movie" -> f.genre?.let { "$it Films" } ?: "Films"; "series" -> f.genre?.let { "$it Series" } ?: "Series"; else -> f.genre ?: "Browse" }
    val count = (results.load as? Load.Ready)?.value?.let { it.total ?: it.items.size }

    Box(Modifier.fillMaxSize()) {
        val chips: @Composable () -> Unit = {
            Chip(when (f.type) { "movie" -> "Films"; "series" -> "Series"; else -> "Films & Series" }, f.type != null, Icons.chevronDown, focusRequester = firstChip) { open = "type" }
            Chip(f.genre ?: "All genres", f.genre != null, Icons.chevronDown) { open = "genre" }
            Chip(f.decade?.let { "${it}s" } ?: "Any year", f.decade != null, Icons.chevronDown) { open = "decade" }
            Chip(f.language?.let(::languageName) ?: f.country?.let(::countryName) ?: "Any language", f.language != null || f.country != null, Icons.chevronDown) { open = "language" }
            Chip(scoreLabel(f.minImdb, f.maxImdb), f.minImdb != null || f.maxImdb != null, Icons.chevronDown) { open = "score" }
            // Rotten Tomatoes ranges show only where most titles carry the score, or a filter is already set.
            if (scores?.contains("rating_rt_critic") == true || f.critics != null) Chip(pctLabel("Tomatometer", f.critics), f.critics != null, Icons.chevronDown) { open = "critics" }
            if (scores?.contains("rating_rt_audience") == true || f.audience != null) Chip(pctLabel("Audience", f.audience), f.audience != null, Icons.chevronDown) { open = "audience" }
            Chip(when (f.watched) { "unwatched" -> "Not watched"; "watched" -> "Watched"; "inprogress" -> "In progress"; else -> "Watched or not" }, f.watched != "all", Icons.chevronDown) { open = "watched" }
            Chip(sortChipLabel(f.sort, sorts.firstOrNull { it.first == f.sort }?.second ?: "Sort", f.flip), true, Icons.sort) { open = "sort" }
            // One press turns the sort round: newest to oldest, highest to lowest.
            if (f.sort != "random") Chip(if (f.flip) "Turn round: ${directionLabels(f.sort).first.lowercase()}" else "Turn round: ${directionLabels(f.sort).second.lowercase()}", false) { update(f.copy(flip = !f.flip)) }
            if (f.activeCount > 0) Chip("Clear", false, Icons.close) {
                update(BrowseFilter(type = f.type, sort = f.sort, title = f.title, libraryId = f.libraryId, preset = f.preset))
                // Clear goes away with the filters it cleared: hand focus to the first chip.
                scope.launch { firstChip.focusSoon() }
            }
        }
        // Heading and chips stay put while results reload, so focus on a chip survives every filter change.
        Column(Modifier.fillMaxSize().padding(top = G.safeTop + 6.dp)) {
            Row(Modifier.padding(start = G.contentX, bottom = 10.dp), verticalAlignment = Alignment.Bottom) {
                T(heading, Type.page)
                if (count != null) { Gap(w = 12.dp); T(titlesLabel(count) + (jump?.let { ", from ${it.letter}" } ?: ""), Type.meta, Modifier.padding(bottom = 4.dp)) }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = G.contentX, end = G.safeX, bottom = 6.dp).focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) { chips() }
            Box(Modifier.weight(1f)) {
                when (val l = results.load) {
                    Load.Loading -> Box(Modifier.padding(start = G.contentX, top = 40.dp)) { Spinner(28.dp) }
                    is Load.Failed -> Centered { ErrorPanel(l.error, results::retry) }
                    is Load.Ready -> if (l.value.items.isEmpty()) {
                        EmptyNote("Nothing matches", "Loosen a filter or press Clear.", Modifier.padding(start = G.contentX - G.safeX, top = 40.dp))
                    } else Row(Modifier.fillMaxSize()) {
                        val paged = rememberPaged("browse|${f.encode()}|${jump?.position ?: 0}", l.value) { c -> graph.catalog.query(f.toQuery(graph.settings.foreignApart).copy(cursor = c)) }
                        PosterGrid(null, paged.items, results::retry, Modifier.weight(1f), topPad = 0.dp, firstFocus = gridFirst, onNearEnd = paged::more)
                        if (!letters.isNullOrEmpty()) LetterRail(letters, jump?.letter) { picked -> jump = picked.takeIf { it.position > 0 } }
                        if (jump != null) LaunchedEffect(jump) { gridFirst.focusSoon() }
                    }
                }
            }
        }
        val (title, options, current) = when (open) {
            "type" -> Triple("Show", listOf("" to "Films & Series", "movie" to "Films", "series" to "Series"), f.type ?: "")
            "genre" -> Triple("Genre", listOf("" to "All genres") + fx.genres.map { it to it }, f.genre ?: "")
            "decade" -> Triple("Released", listOf("" to "Any year") + (2020 downTo 1930 step 10).map { "$it" to "${it}s" }, f.decade?.toString() ?: "")
            "language" -> Triple("Language", listOf("" to "Any language") + fx.originalLanguages.map { "lang:$it" to languageName(it) } + fx.countries.map { "country:$it" to "Made in ${countryName(it)}" },
                f.language?.let { "lang:$it" } ?: f.country?.let { "country:$it" } ?: "")
            "score" -> Triple("IMDb score", SCORE_RANGES + ("custom" to "Choose a range…"), rangeKey(f.minImdb, f.maxImdb))
            "from" -> Triple("IMDb score from", SCORE_STEPS.dropLast(1).map { "$it" to "$it" }, f.minImdb?.toString())
            "to" -> Triple("IMDb score up to", SCORE_STEPS.filter { it > (f.minImdb ?: 0.0) }.map { "$it" to "$it" }, f.maxImdb?.toString())
            "critics" -> Triple("Tomatometer", PCT_RANGES, f.critics.orEmpty())
            "audience" -> Triple("Audience score", PCT_RANGES, f.audience.orEmpty())
            "watched" -> Triple("Watched", listOf("all" to "Watched or not", "unwatched" to "Not watched", "inprogress" to "In progress", "watched" to "Watched"), f.watched)
            "sort" -> Triple("Sort by", sorts, f.sort)
            else -> Triple(null, emptyList(), null)
        }
        OptionPanel(title, options, current, onPick = { v ->
            // A custom range asks for its bottom, then its top.
            if (open == "score" && v == "custom") { open = "from"; chained = true; return@OptionPanel }
            if (open == "from") { update(f.copy(minImdb = v.toDouble(), maxImdb = null)); open = "to"; chained = true; return@OptionPanel }
            update(when (open) {
                "type" -> f.copy(type = v.ifEmpty { null }, genre = null, title = f.title.takeIf { v == f.type.orEmpty() })
                "genre" -> f.copy(genre = v.ifEmpty { null })
                "decade" -> f.copy(decade = v.toIntOrNull())
                "language" -> f.copy(language = v.removePrefix("lang:").takeIf { v.startsWith("lang:") }, country = v.removePrefix("country:").takeIf { v.startsWith("country:") })
                "score" -> v.split('-').let { (a, b) -> f.copy(minImdb = a.toDoubleOrNull(), maxImdb = b.toDoubleOrNull()) }
                "to" -> f.copy(maxImdb = v.toDoubleOrNull())
                "critics" -> f.copy(critics = v.ifEmpty { null })
                "audience" -> f.copy(audience = v.ifEmpty { null })
                "watched" -> f.copy(watched = v)
                "sort" -> f.copy(sort = v, flip = false)
                else -> f
            })
        }) { if (chained) chained = false else open = null }
    }
    LaunchedEffect(Unit) { firstChip.focusSoon() }
}

/** A person's page: photo, life, and everything of theirs on your server. */
@Composable
fun PersonScreen(id: String, name: String) {
    val graph = LocalGraph.current
    val person = rememberLoader(id to graph.demo) { runCatching { graph.catalog.person(id) }.getOrNull() }
    val credits = rememberLoader("credits" to id to graph.demo) { graph.catalog.query(CatalogQuery(personId = id, sort = "release_date", limit = 200)).items }
    val first = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().background(G.ground)) {
        val p = (person.load as? Load.Ready)?.value
        Row(Modifier.padding(start = G.contentX, top = G.safeTop + 6.dp, end = G.safeX), verticalAlignment = Alignment.CenterVertically) {
            Art(p?.photoUrl, Modifier.size(96.dp).clip(CircleShape))
            Gap(w = 22.dp)
            Column(Modifier.width(620.dp)) {
                T(p?.name ?: name, Type.page)
                val life = listOfNotNull(p?.birthDate?.take(4)?.let { "Born $it" + (p.birthplace?.let { b -> " in $b" } ?: "") }, p?.deathDate?.take(4)?.let { "Died $it" }).joinToString(" · ")
                if (life.isNotEmpty()) { Gap(h = 4.dp); T(life, Type.meta) }
                p?.bio?.let { Gap(h = 6.dp); T(it, Type.body, maxLines = 3) }
            }
        }
        when (val l = credits.load) {
            Load.Loading -> Box(Modifier.padding(start = G.contentX, top = 200.dp)) { Spinner(28.dp) }
            is Load.Failed -> Box(Modifier.padding(top = 160.dp)) { ErrorPanel(l.error, credits::retry) }
            is Load.Ready -> if (l.value.isEmpty()) Box(Modifier.padding(start = G.contentX, top = 170.dp)) {
                EmptyNote("None of their work is on your server", "Search finds titles your server could fetch.")
            } else {
                PosterGrid("On your server", l.value, credits::retry, topPad = 150.dp, firstFocus = first, subtitle = titlesLabel(l.value.size))
                LaunchedEffect(Unit) { first.focusSoon() }
            }
        }
    }
}
