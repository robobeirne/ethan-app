package app.aurora.tv.ui.screens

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
import app.aurora.silo.CatalogQuery
import app.aurora.silo.needsScoreKey
import app.aurora.silo.scoredHere
import app.aurora.silo.siloField
import app.aurora.silo.Facets
import app.aurora.silo.Item
import app.aurora.silo.Letter
import app.aurora.tv.ui.components.fadesOn
import app.aurora.tv.ui.components.FocusTrail
import app.aurora.silo.QueryRule
import app.aurora.silo.Rules
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.EmptyNote
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.OptionPanel
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.nav.BrowseFilter
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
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
    preset?.let { app.aurora.silo.discover.MicroGenres.find(it) }?.let { addAll(it.all) }
    // The International section's grids: every title not in English.
    if (preset == INTERNATIONAL) addAll(app.aurora.silo.discover.ListQueries.foreignRules)
    genre?.let { add(Rules.genre(it)) }
    decade?.let { add(Rules.years(it, it + 9)) }
    country?.let { add(Rules.country(it)) }
    language?.let { add(Rules.language(it)) }
    when {
        minImdb != null && maxImdb != null -> add(Rules.imdbBetween(minImdb, maxImdb))
        minImdb != null -> add(Rules.imdbAtLeast(minImdb))
        maxImdb != null -> add(Rules.imdbBelow(maxImdb))
    }
    tmdb?.let { rangeRule("rating_tmdb", it) }?.let(::add)
    critics?.let { rangeRule("rating_rt_critic", it) }?.let(::add)
    audience?.let { rangeRule("rating_rt_audience", it) }?.let(::add)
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
    // A Kids section grid: animated, family and children's titles, of one maker where the preset names one.
    val kids = app.aurora.silo.discover.KidsShelf.parse(preset)
    val rules = rules() + kids?.rules(type).orEmpty()
    // A channel's grid holds every series it made, in any language.
    val network = app.aurora.silo.discover.Networks.anyOf(preset) ?: app.aurora.silo.discover.Studios.anyOf(preset)
    val any = preset?.let { app.aurora.silo.discover.MicroGenres.find(it) }?.any.orEmpty() + listOfNotNull(network) + kids?.anyOf().orEmpty()
    val namesPlace = network != null || kids?.branded == true || (rules + any.flatten()).any { it.field == "original_language" || it.field == "country" }
    return CatalogQuery(
        type = type ?: "video", rules = rules, sort = sort, desc = sortDescending(sort, flip), limit = GRID_PAGE, libraryId = libraryId,
        anyOf = any + if (foreignApart && !namesPlace) app.aurora.silo.discover.ListQueries.englishGroups else emptyList(),
        kidsShelf = kids != null, scores = app.aurora.silo.ScoreRules.of(scores), scoreSort = app.aurora.silo.scoreSortOf(sort),
    )
}

/** IMDb ranges offered first, as "from-to" with either end open. */
val SCORE_RANGES = listOf("-" to "Any score", "8.0-" to "8 and up", "7.0-" to "7 and up", "6.0-" to "6 and up",
    "7.0-8.0" to "7 to 8", "6.0-7.0" to "6 to 7", "-6.0" to "Under 6")
val SCORE_STEPS = listOf(1.0, 2.0, 3.0, 4.0, 5.0, 5.5, 6.0, 6.5, 7.0, 7.5, 8.0, 8.5, 9.0, 9.5, 10.0)

/** Rotten Tomatoes ranges in percent, as "from-to" with either end open. 60% is the Fresh line. */
val PCT_RANGES = listOf("" to "Any score", "90-" to "90% and up", "75-" to "75% and up", "60-" to "Fresh: 60% and up", "-60" to "Rotten: under 60%")

/** TMDB ranges on its 0 to 10 scale, as "from-to" with either end open. */
val TMDB_RANGES = listOf("" to "Any score", "8.0-" to "8 and up", "7.0-" to "7 and up", "6.0-" to "6 and up", "7.0-8.0" to "7 to 8", "6.0-7.0" to "6 to 7", "-6.0" to "Under 6")

private fun rangeRule(field: String, key: String): QueryRule? =
    key.split('-').takeIf { it.size == 2 }?.let { (a, b) -> Rules.scoreRange(field, a.toDoubleOrNull(), b.toDoubleOrNull()) }

fun tmdbLabel(key: String?): String {
    val (a, b) = key?.split('-')?.takeIf { it.size == 2 }?.let { it[0].toDoubleOrNull() to it[1].toDoubleOrNull() } ?: (null to null)
    return when {
        a != null && b != null -> "TMDB ${trim(a)} to ${trim(b)}"
        a != null -> "TMDB ${trim(a)} and up"
        b != null -> "TMDB under ${trim(b)}"
        else -> "Any TMDB score"
    }
}

/**
 * The line under a poster on a filtered grid: the score the filter or the sort is about, so a
 * person who asked for "IMDb 8 and up" sees each title's score and can tell the filter held.
 */
fun scoreCaption(item: Item, field: String?): String? = when (field) {
    "rating_imdb" -> item.ratingImdb?.let { "IMDb $it" }
    "rating_tmdb" -> item.ratingTmdb?.let { "TMDB ${Math.round(it * 10) / 10.0}" }
    "rating_rt_critic" -> item.ratingRtCritic?.let { "Tomatometer $it%" }
    "rating_rt_audience" -> item.ratingRtAudience?.let { "Audience $it%" }
    else -> null
}

/**
 * Which score chips the filter page offers. IMDb leads while the server holds any. TMDB joins when
 * IMDb covers fewer than nine titles in ten, since TMDB's score comes with every title Silo
 * matches. A chip with a filter set always shows, so the filter can be taken off.
 */
fun scoreChips(f: BrowseFilter, coverage: ScoreCoverage?, sorts: Set<String>?): List<String> = buildList {
    if (coverage == null || !coverage.none("rating_imdb") || f.minImdb != null || f.maxImdb != null) add("rating_imdb")
    if (f.tmdb != null || (coverage != null && !coverage.none("rating_tmdb") && !coverage.full("rating_imdb"))) add("rating_tmdb")
    if (sorts?.contains("rating_rt_critic") == true || f.critics != null) add("rating_rt_critic")
    if (sorts?.contains("rating_rt_audience") == true || f.audience != null) add("rating_rt_audience")
}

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
    app.aurora.tv.ui.theme.SkyBox(follow = true) { BrowsePage(filter, persist = false) }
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
    // The lower end of a range being chosen. Nothing is filtered until both ends are picked.
    var low by remember { mutableStateOf<Double?>(null) }
    val facets = rememberLoader(f.type to graph.demo) { graph.catalog.facets(f.type?.takeIf { it != "video" }) }
    // A to Z jump on a title sort: the letter's position seeks the server's list.
    var jump by rememberSaveable(f.encode()) { mutableStateOf<Letter?>(null) }
    val gridFirst = remember { FocusRequester() }
    androidx.activity.compose.BackHandler(enabled = jump != null && FocusTrail.panels == 0) { jump = null }
    val letters = if (f.sort == "title" && f.scores == null) rememberLoader(f.encode() to graph.demo) { graph.catalog.letters(f.toQuery(graph.settings.foreignApart)) }.load.let { (it as? Load.Ready)?.value } else null
    val asked = f.toQuery(graph.settings.foreignApart)
    val hasKey = graph.settings.mdbKey.isNotBlank()
    // The app picks or orders the titles itself: there is no letter to jump to, and no count before the last page.
    val here = asked.scoredHere(graph.settings.mdbKey)
    var readSoFar by remember { mutableStateOf(0) }
    var rulesOpen by rememberSaveable { mutableStateOf(false) }
    var keyPage by remember { mutableStateOf(false) }
    val results = rememberLoader(Triple(f.encode() to hasKey, graph.demo, jump?.position)) { readSoFar = 0; graph.titles(f.toQuery(graph.settings.foreignApart).copy(seek = jump?.position)) { readSoFar = it } }
    val firstChip = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    fun update(n: BrowseFilter) { f = n; if (persist) graph.settings.browseFilter = n.encode() }
    val nav = app.aurora.tv.ui.nav.LocalNav.current
    /** Clear goes away with the filters it cleared: focus lands on the first chip. */
    fun clear() {
        update(BrowseFilter(type = f.type, sort = f.sort, title = f.title, libraryId = f.libraryId, preset = f.preset))
        scope.launch { firstChip.focusSoon() }
    }

    val fx = (facets.load as? Load.Ready<Facets>)?.value ?: Facets()
    // Score sorts the server can't fill are left out: a Tomatometer sort with no scores is just A to Z.
    val scores = rememberScoreSorts(f.type?.takeIf { it != "video" })
    val sorts = withScores(SORTS, scores) + moreScoreSorts(scores)
    val rules = f.scoreRules()
    // How many titles carry each score: decides which score chips show and what the page says about them.
    val coverage = rememberScoreCoverage(f.type?.takeIf { it != "video" })
    val scoreChips = scoreChips(f, coverage, scores)
    // The score shown under each poster: the one the sort is by, or else the one a filter is on.
    val shownScore = f.sort.takeIf { it in SCORE_SORTS } ?: f.scoreField
    val coverageNote = f.scoreField?.let { coverage?.note(it, f.type) }
    // A saved or linked sort the server can't fill (Tomatometer with no scores) would quietly sort A to Z.
    LaunchedEffect(scores, f.sort, hasKey) { if (scores != null && sorts.none { it.first == f.sort }) update(f.copy(sort = "added_at", flip = false)) }
    val heading = f.title ?: when (f.type) { "movie" -> f.genre?.let { "$it Films" } ?: "Films"; "series" -> f.genre?.let { "$it Series" } ?: "Series"; else -> f.genre ?: "Browse" }
    val count = (results.load as? Load.Ready)?.value?.let { it.total ?: it.items.size.takeIf { _ -> it.page?.hasMore != true } }
    val trouble = scoreTrouble(asked)
    val keyless = asked.needsScoreKey && !hasKey
    if (rulesOpen) {
        ScoreRulesPage(rules, app.aurora.silo.ScoreSource.entries.filter { it.siloField in scoreChips(f, coverage, scores) }, onDone = { rulesOpen = false; update(f.withRules(it)) }) { rulesOpen = false }
        return
    }

    Box(Modifier.fillMaxSize()) {
        val along = rememberScrollState()
        // Back on the first chip the row stands at its start, with the page's margin in sight again.
        var atFirst by remember { mutableStateOf(false) }
        LaunchedEffect(atFirst) { if (atFirst) { kotlinx.coroutines.delay(250); along.animateScrollTo(0) } }
        val chips: @Composable () -> Unit = {
            // The order first, in the words the library's own grid uses: what it is by, then which way it runs. One press turns it round.
            Chip("Sort: " + sortName(f.sort, sorts), icon = Icons.chevronDown, focusRequester = firstChip, onFocus = { atFirst = it }) { open = "sort" }
            if (f.sort != "random") directionLabels(f.sort).let { (usual, other) -> Chip(if (f.flip) other else usual, icon = Icons.sort) { update(f.copy(flip = !f.flip)) } }
            ChipRule()
            Chip(when (f.type) { "movie" -> "Films"; "series" -> "Series"; else -> "Films & Series" }, f.type != null, Icons.chevronDown) { open = "type" }
            Chip(f.genre ?: "All genres", f.genre != null, Icons.chevronDown) { open = "genre" }
            Chip(f.decade?.let { "${it}s" } ?: "Any year", f.decade != null, Icons.chevronDown) { open = "decade" }
            Chip(f.language?.let(::languageName) ?: f.country?.let(::countryName) ?: "Any language", f.language != null || f.country != null, Icons.chevronDown) { open = "language" }
            // A score chip shows only where the server holds that score, or a filter on it is already set.
            if (f.scores != null) Chip(if (rules.size == 1) rules.words else "${rules.size} score rules", true, Icons.chevronDown) { rulesOpen = true } else {
            if ("rating_imdb" in scoreChips) Chip(scoreLabel(f.minImdb, f.maxImdb), f.minImdb != null || f.maxImdb != null, Icons.chevronDown) { open = "score" }
            if ("rating_tmdb" in scoreChips) Chip(tmdbLabel(f.tmdb), f.tmdb != null, Icons.chevronDown) { open = "tmdb" }
            if ("rating_rt_critic" in scoreChips) Chip(pctLabel("Tomatometer", f.critics), f.critics != null, Icons.chevronDown) { open = "critics" }
            if ("rating_rt_audience" in scoreChips) Chip(pctLabel("Audience", f.audience), f.audience != null, Icons.chevronDown) { open = "audience" }
            Chip("Combine scores", icon = Icons.chevronDown) { rulesOpen = true }
            }
            Chip(when (f.watched) { "unwatched" -> "Not watched"; "watched" -> "Watched"; "inprogress" -> "In progress"; else -> "Watched or not" }, f.watched != "all", Icons.chevronDown) { open = "watched" }
            if (f.activeCount > 0) Chip("Clear", false, Icons.close) { clear() }
        }
        // Heading and chips stay put while results reload, so focus on a chip survives every filter change.
        Column(Modifier.fillMaxSize().padding(top = G.safeTop + 8.dp)) {
            Row(Modifier.padding(start = G.contentX, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
                T(heading, Type.page)
                if (count != null && !keyless) { Gap(w = 12.dp); T(titlesLabel(count) + (jump?.let { ", from ${it.letter}" } ?: ""), Type.meta, Modifier.padding(bottom = 4.dp)) }
            }
            Row(
                Modifier.fillMaxWidth().fadesOn(along).horizontalScroll(along).padding(start = G.contentX, end = G.safeX, bottom = 8.dp).focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) { chips() }
            // A score filter on a server where few titles have that score: say so, in figures.
            if (f.scores != null) T(rules.words + ".", Type.meta, Modifier.padding(start = G.contentX, end = G.safeX, bottom = 4.dp), color = G.ink, maxLines = 2)
            if (trouble != null) T(trouble, Type.meta, Modifier.padding(start = G.contentX, end = G.safeX, bottom = 4.dp), color = G.fair, maxLines = 2)
            if (coverageNote != null && !here) T(coverageNote, Type.meta, Modifier.padding(start = G.contentX, end = G.safeX, bottom = 4.dp), color = G.fair, maxLines = 2)
            Box(Modifier.weight(1f)) {
                when (val l = results.load) {
                    Load.Loading -> Row(Modifier.padding(start = G.contentX, top = 32.dp), verticalAlignment = Alignment.CenterVertically) {
                        Spinner(28.dp)
                        // A sort by a score needs every title's score first. The first time this takes a while, and the page says how far it is.
                        if (asked.scoreSort != null && here) { Gap(w = 16.dp); T(if (readSoFar > 0) "Reading scores: ${titlesLabel(readSoFar)} so far" else "Reading scores", Type.meta) }
                    }
                    is Load.Failed -> Centered { ErrorPanel(l.error, results::retry) }
                    is Load.Ready -> if (keyless) {
                        app.aurora.tv.ui.components.EmptyPage("These scores need your MDBList key", "Your server does not keep them. The key is your own, and free.", Icons.funnel, "Set the key", Modifier.padding(start = G.contentX, top = 16.dp), grab = false) { keyPage = true }
                    } else if (l.value.items.isEmpty()) {
                        app.aurora.tv.ui.components.EmptyPage("Nothing matches", if (coverageNote != null) "Try another score, or start afresh." else "Loosen a filter, or start afresh.", Icons.funnel,
                            if (f.activeCount > 0) "Clear filters" else "Go back", Modifier.padding(start = G.contentX, top = 16.dp), grab = false) { if (f.activeCount > 0) clear() else nav.back() }
                    } else Row(Modifier.fillMaxSize()) {
                        val paged = rememberPaged("browse|${f.encode()}|$hasKey|${jump?.position ?: 0}", l.value) { c -> graph.titles(asked.copy(cursor = c)) }
                        PosterGrid(null, paged.items, results::retry, Modifier.weight(1f), topPad = 0.dp, firstFocus = gridFirst, caption = if (asked.scoreSort != null || f.scores != null) { item: Item -> app.aurora.silo.scoreLine(item, asked) } else shownScore?.let { field -> { item: Item -> scoreCaption(item, field) } }, onNearEnd = paged::more)
                        if (!letters.isNullOrEmpty()) LetterRail(letters, jump?.letter) { picked -> jump = picked.takeIf { it.position > 0 } }
                        if (jump != null) LaunchedEffect(jump) { gridFirst.focusSoon() }
                    }
                }
            }
        }
        // A score panel's title says how many titles carry the score, when many don't.
        fun held(field: String) = coverage?.takeIf { !it.full(field) }?.let { ": ${"%,d".format(it.of(field))} of ${"%,d".format(it.total)} have one" }.orEmpty()
        val (title, options, current) = when (open) {
            "type" -> Triple("Show", listOf("" to "Films & Series", "movie" to "Films", "series" to "Series"), f.type ?: "")
            "genre" -> Triple("Genre", listOf("" to "All genres") + fx.genres.map { it to it }, f.genre ?: "")
            "decade" -> Triple("Released", listOf("" to "Any year") + (2020 downTo 1930 step 10).map { "$it" to "${it}s" }, f.decade?.toString() ?: "")
            "language" -> Triple("Language", listOf("" to "Any language") + fx.originalLanguages.map { "lang:$it" to languageName(it) } + fx.countries.map { "country:$it" to "Made in ${countryName(it)}" },
                f.language?.let { "lang:$it" } ?: f.country?.let { "country:$it" } ?: "")
            "score" -> Triple("IMDb score" + held("rating_imdb"), SCORE_RANGES + ("custom" to "Choose a range…"), rangeKey(f.minImdb, f.maxImdb))
            "tmdb" -> Triple("TMDB score" + held("rating_tmdb"), TMDB_RANGES, f.tmdb.orEmpty())
            "from" -> Triple("IMDb score from", SCORE_STEPS.dropLast(1).map { "$it" to "$it" }, f.minImdb?.toString())
            "to" -> Triple("IMDb score up to", SCORE_STEPS.filter { it > (low ?: f.minImdb ?: 0.0) }.map { "$it" to "$it" }, f.maxImdb?.toString())
            "critics" -> Triple("Tomatometer", PCT_RANGES, f.critics.orEmpty())
            "audience" -> Triple("Audience score", PCT_RANGES, f.audience.orEmpty())
            "watched" -> Triple("Watched", listOf("all" to "Watched or not", "unwatched" to "Not watched", "inprogress" to "In progress", "watched" to "Watched"), f.watched)
            "sort" -> Triple("Sort by", sorts, f.sort)
            else -> Triple(null, emptyList(), null)
        }
        OptionPanel(title, options, current, onPick = { v ->
            // A custom range asks for its bottom, then its top.
            if (open == "score" && v == "custom") { low = null; open = "from"; chained = true; return@OptionPanel }
            if (open == "from") { low = v.toDouble(); open = "to"; chained = true; return@OptionPanel }
            update(when (open) {
                "type" -> f.copy(type = v.ifEmpty { null }, genre = null, title = f.title.takeIf { v == f.type.orEmpty() })
                "genre" -> f.copy(genre = v.ifEmpty { null })
                "decade" -> f.copy(decade = v.toIntOrNull())
                "language" -> f.copy(language = v.removePrefix("lang:").takeIf { v.startsWith("lang:") }, country = v.removePrefix("country:").takeIf { v.startsWith("country:") })
                "score" -> v.split('-').let { (a, b) -> f.copy(minImdb = a.toDoubleOrNull(), maxImdb = b.toDoubleOrNull()) }
                "to" -> f.copy(minImdb = low, maxImdb = v.toDoubleOrNull())
                "tmdb" -> f.copy(tmdb = v.ifEmpty { null })
                "critics" -> f.copy(critics = v.ifEmpty { null })
                "audience" -> f.copy(audience = v.ifEmpty { null })
                "watched" -> f.copy(watched = v)
                "sort" -> f.copy(sort = v, flip = false)
                else -> f
            })
        }) { if (chained) chained = false else open = null }
    }
    if (keyPage) ScoreKeyDialog { keyPage = false }
    LaunchedEffect(Unit) { firstChip.focusSoon() }
}

/** A person's page: photo, life, and everything of theirs on your server. */
@Composable
fun PersonScreen(id: String, name: String) {
    val graph = LocalGraph.current
    val person = rememberLoader(id to graph.demo) { runCatching { graph.catalog.person(id) }.getOrNull() }
    val credits = rememberLoader("credits" to id to graph.demo) { graph.catalog.query(CatalogQuery(personId = id, sort = "release_date", limit = 200)).items }
    val first = remember { FocusRequester() }
    app.aurora.tv.ui.theme.SkyBox(follow = true) {
        val p = (person.load as? Load.Ready)?.value
        val nav = app.aurora.tv.ui.nav.LocalNav.current
        val curated = remember(p?.name, name, graph.demo) {
            app.aurora.silo.discover.Directors.byName(p?.name ?: name, graph.catalog.directors()) ?: app.aurora.silo.discover.Actors.byName(p?.name ?: name, graph.catalog.actors())
        }
        Column(Modifier.fillMaxSize().padding(top = G.safeTop + 8.dp)) {
            Row(Modifier.padding(start = G.contentX, end = G.safeX), verticalAlignment = Alignment.CenterVertically) {
                Art(p?.photoUrl, Modifier.size(132.dp).clip(CircleShape))
                Gap(w = 24.dp)
                Column(Modifier.width(620.dp)) {
                    T(p?.name ?: name, Type.page)
                    val life = listOfNotNull(p?.birthDate?.take(4)?.let { "Born $it" + (p.birthplace?.let { b -> " in $b" } ?: "") }, p?.deathDate?.take(4)?.let { "Died $it" }).joinToString(" · ")
                    if (life.isNotEmpty()) { Gap(h = 4.dp); T(life, Type.meta) }
                    p?.bio?.let { Gap(h = 8.dp); T(it, Type.body, maxLines = 2) }
                    // A film-maker the app keeps a list for: their films in order, with the ones the server lacks.
                    curated?.let { d ->
                        Gap(h = 12.dp)
                        app.aurora.tv.ui.components.PillButton(if (d.actor) "Their films in order" else "Every film in order", Icons.reel, onClick = { nav.go(app.aurora.tv.ui.nav.Route.Saga(d.id)) }, label = "${d.name}: " + if (d.actor) "their films in order" else "every film in order")
                    }
                }
            }
            Gap(h = 16.dp)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (val l = credits.load) {
                    Load.Loading -> Box(Modifier.padding(start = G.contentX, top = 24.dp)) { Spinner(28.dp) }
                    is Load.Failed -> ErrorPanel(l.error, credits::retry)
                    is Load.Ready -> if (l.value.isEmpty()) Box(Modifier.padding(start = G.contentX, top = 24.dp)) {
                        app.aurora.tv.ui.components.EmptyPage("None of their work is on your server", "Search finds titles your server could fetch.", app.aurora.tv.ui.components.Icons.search, "Open Search", grab = false) { nav.home(app.aurora.tv.ui.nav.Tab.Search) }
                    } else {
                        Column {
                            Row(Modifier.padding(start = G.contentX, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                T("On your server", Type.heading); Gap(w = 8.dp); T("${l.value.size}", Type.meta)
                            }
                            PosterGrid(null, l.value, credits::retry, topPad = 0.dp, firstFocus = first)
                        }
                        LaunchedEffect(Unit) { first.focusSoon() }
                    }
                }
            }
        }
    }
}
