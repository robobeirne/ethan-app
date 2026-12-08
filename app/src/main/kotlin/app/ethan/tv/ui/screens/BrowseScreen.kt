package app.ethan.tv.ui.screens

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
    "added_at" to "Recently added", "release_date" to "Newest releases", "title" to "A to Z",
    "rating_imdb" to "IMDb score", "rating_rt_critic" to "Critics score", "rating_rt_audience" to "Audience score",
    "runtime" to "Shortest first", "random" to "Shuffle",
)

fun languageName(code: String): String = Locale.forLanguageTag(code).getDisplayLanguage(Locale.UK).ifBlank { code }
fun countryName(code: String): String = Locale("", code).getDisplayCountry(Locale.UK).ifBlank { code }

fun BrowseFilter.rules(): List<QueryRule> = buildList {
    preset?.let { app.ethan.silo.discover.MicroGenres.find(it) }?.let { addAll(it.all) }
    genre?.let { add(Rules.genre(it)) }
    decade?.let { add(Rules.years(it, it + 9)) }
    country?.let { add(Rules.country(it)) }
    language?.let { add(Rules.language(it)) }
    minImdb?.let { add(Rules.imdbAtLeast(it)) }
    when (watched) {
        "unwatched" -> add(Rules.watched(false))
        "watched" -> add(Rules.watched(true))
        "inprogress" -> add(Rules.inProgress(true))
    }
}

fun BrowseFilter.toQuery() = CatalogQuery(
    type = type ?: "video", rules = rules(), sort = sort, desc = sort !in setOf("title", "runtime"), limit = GRID_PAGE, libraryId = libraryId,
    anyOf = preset?.let { app.ethan.silo.discover.MicroGenres.find(it) }?.any.orEmpty(),
)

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
    val facets = rememberLoader(f.type to graph.demo) { graph.catalog.facets(f.type?.takeIf { it != "video" }) }
    val results = rememberLoader(f.encode() to graph.demo) { graph.catalog.query(f.toQuery()) }
    val firstChip = remember { FocusRequester() }
    fun update(n: BrowseFilter) { f = n; if (persist) graph.settings.browseFilter = n.encode() }

    val fx = (facets.load as? Load.Ready<Facets>)?.value ?: Facets()
    val heading = f.title ?: when (f.type) { "movie" -> f.genre?.let { "$it Films" } ?: "Films"; "series" -> f.genre?.let { "$it Series" } ?: "Series"; else -> f.genre ?: "Browse" }
    val count = (results.load as? Load.Ready)?.value?.let { it.total ?: it.items.size }

    Box(Modifier.fillMaxSize()) {
        val chips: @Composable () -> Unit = {
            Chip(when (f.type) { "movie" -> "Films"; "series" -> "Series"; else -> "Films & Series" }, f.type != null, Icons.chevronDown, focusRequester = firstChip) { open = "type" }
            Chip(f.genre ?: "All genres", f.genre != null, Icons.chevronDown) { open = "genre" }
            Chip(f.decade?.let { "${it}s" } ?: "Any year", f.decade != null, Icons.chevronDown) { open = "decade" }
            Chip(f.language?.let(::languageName) ?: f.country?.let(::countryName) ?: "Any language", f.language != null || f.country != null, Icons.chevronDown) { open = "language" }
            Chip(f.minImdb?.let { "IMDb $it+" } ?: "Any score", f.minImdb != null, Icons.chevronDown) { open = "score" }
            Chip(when (f.watched) { "unwatched" -> "Not watched"; "watched" -> "Watched"; "inprogress" -> "In progress"; else -> "Watched or not" }, f.watched != "all", Icons.chevronDown) { open = "watched" }
            Chip(SORTS.first { it.first == f.sort }.second, true, Icons.sort) { open = "sort" }
            if (f.activeCount > 0) Chip("Clear", false, Icons.close) { update(BrowseFilter(type = f.type, sort = f.sort, title = f.title, libraryId = f.libraryId, preset = f.preset)) }
        }
        // Heading and chips stay put while results reload, so focus on a chip survives every filter change.
        Column(Modifier.fillMaxSize().padding(top = G.safeTop + 6.dp)) {
            Row(Modifier.padding(start = G.contentX, bottom = 10.dp), verticalAlignment = Alignment.Bottom) {
                T(heading, Type.headline)
                if (count != null) { Gap(w = 12.dp); T("$count titles", Type.meta, Modifier.padding(bottom = 4.dp)) }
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
                    } else {
                        val paged = rememberPaged(l.value) { c -> graph.catalog.query(f.toQuery().copy(cursor = c)) }
                        PosterGrid(null, paged.items, results::retry, topPad = 0.dp, onNearEnd = paged::more)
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
            "score" -> Triple("IMDb score", listOf("" to "Any score", "8.0" to "8.0 and up", "7.5" to "7.5 and up", "7.0" to "7.0 and up", "6.0" to "6.0 and up"), f.minImdb?.toString() ?: "")
            "watched" -> Triple("Watched", listOf("all" to "Watched or not", "unwatched" to "Not watched", "inprogress" to "In progress", "watched" to "Watched"), f.watched)
            "sort" -> Triple("Sort by", SORTS, f.sort)
            else -> Triple(null, emptyList(), null)
        }
        OptionPanel(title, options, current, onPick = { v ->
            update(when (open) {
                "type" -> f.copy(type = v.ifEmpty { null }, genre = null)
                "genre" -> f.copy(genre = v.ifEmpty { null })
                "decade" -> f.copy(decade = v.toIntOrNull())
                "language" -> f.copy(language = v.removePrefix("lang:").takeIf { v.startsWith("lang:") }, country = v.removePrefix("country:").takeIf { v.startsWith("country:") })
                "score" -> f.copy(minImdb = v.toDoubleOrNull())
                "watched" -> f.copy(watched = v)
                "sort" -> f.copy(sort = v)
                else -> f
            })
        }) { open = null }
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
                T(p?.name ?: name, Type.headline)
                val life = listOfNotNull(p?.birthDate?.take(4)?.let { "Born $it" + (p.birthplace?.let { b -> " in $b" } ?: "") }, p?.deathDate?.take(4)?.let { "Died $it" }).joinToString(" · ")
                if (life.isNotEmpty()) { Gap(h = 4.dp); T(life, Type.meta) }
                p?.bio?.let { Gap(h = 6.dp); T(it, Type.body, maxLines = 3) }
            }
        }
        when (val l = credits.load) {
            Load.Loading -> Box(Modifier.padding(start = G.contentX, top = 200.dp)) { Spinner(28.dp) }
            is Load.Failed -> Box(Modifier.padding(top = 160.dp)) { ErrorPanel(l.error, credits::retry) }
            is Load.Ready -> {
                PosterGrid("On your server", l.value, credits::retry, topPad = 150.dp, firstFocus = first, subtitle = titlesLabel(l.value.size))
                LaunchedEffect(Unit) { first.focusSoon() }
            }
        }
    }
}
