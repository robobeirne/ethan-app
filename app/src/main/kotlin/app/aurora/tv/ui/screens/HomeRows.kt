package app.aurora.tv.ui.screens

import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusProperties
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.Brand
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aurora.silo.BrowseQuery
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.silo.lounge.NextFilm
import app.aurora.tv.Graph
import app.aurora.tv.LocalGraph
import app.aurora.tv.OwnRow
import app.aurora.silo.siloField
import app.aurora.tv.OwnRows
import app.aurora.tv.Settings
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.EmptyPage
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.OptionPanel
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.nav.BrowseFilter
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** The Home row that offers the next film of each saga someone has started. */
const val NEXT_FILM_ROW = Brand.KEY + "-next-film"

/** Cards a long row shows before its "See all" tile. */
const val SEE_ALL_AFTER = 20

/** What a row's "See all" tile says. [count] is null when the server gave no total. */
class SeeAll(val count: Int?)

/**
 * A "See all" tile for rows that run past [SEE_ALL_AFTER] cards or hold more on the server.
 * Rows that resume playback, Top 10 rows and Your next film are short by nature and get none.
 */
fun seeAllOf(s: HomeSection): SeeAll? {
    if (s.items.isEmpty() || s.isResumeRow || s.isNextUpRow || isTopTen(s) || s.id == NEXT_FILM_ROW) return null
    val more = s.hasMore || s.totalCount > s.items.size
    if (s.items.size <= SEE_ALL_AFTER && !more) return null
    return SeeAll(maxOf(s.totalCount, s.items.size).takeIf { !s.hasMore || s.totalCount > s.items.size })
}

/** Rows opened by a "See all" tile, kept while the app runs so the grid page reads them by id. */
object RowShelf {
    private val rows = HashMap<String, HomeSection>()
    fun put(s: HomeSection) { rows[s.id] = s }
    fun get(id: String): HomeSection? = rows[id]
}

/** Where a row's "See all" tile goes: an own row opens its filter, any other row its grid. */
fun seeAllRoute(s: HomeSection, settings: Settings): Route {
    OwnRows.indexOf(s.id)?.let { OwnRows.parse(settings.ownRows).getOrNull(it) }?.let { return Route.Browse(it.filter.copy(title = s.title)) }
    // A Kids section row opens the whole of what it shows a part of.
    KidsRows.filter(s.id)?.let { return Route.Browse(it) }
    RowShelf.put(s)
    return Route.RowGrid(s.id, s.title)
}

/** Home with [extra] rows under Continue Watching, or leading the page when nothing is in progress. */
fun withRowsAfterResume(sections: List<HomeSection>, extra: List<HomeSection>): List<HomeSection> {
    if (extra.isEmpty()) return sections
    // Under the first run of rows that resume. Next Up further down the page (after Top Picks, say) is not chased.
    var at = sections.indexOfFirst { it.isResumeRow || it.isNextUpRow }.let { if (it < 0) 0 else it + 1 }
    while (at < sections.size && (sections[at].isResumeRow || sections[at].isNextUpRow)) at++
    return sections.take(at) + extra + sections.drop(at)
}

fun nextFilmRow(offers: List<NextFilm>): HomeSection? =
    offers.takeIf { it.isNotEmpty() }?.let { HomeSection(id = NEXT_FILM_ROW, title = "Your next film", sectionType = "next_film", items = it.map(NextFilm::item)) }

/** The profile's own rows, each filled by its query. A row whose query fails is left out. */
suspend fun loadOwnRows(graph: Graph, saved: String): List<HomeSection> = coroutineScope {
    val rows = OwnRows.parse(saved)
    if (rows.isEmpty()) return@coroutineScope emptyList()
    val libs = if (rows.any { it.filter.libraryId != null && it.name.isBlank() }) runCatching { graph.catalog.libraries() }.getOrDefault(emptyList()) else emptyList()
    rows.mapIndexed { i, r ->
        async {
            runCatching {
                val page = graph.titles(r.filter.toQuery(graph.settings.foreignApart).copy(limit = OwnRows.SHOWN))
                HomeSection(
                    id = OwnRows.ID + i, title = r.title(libs.firstOrNull { it.id == r.filter.libraryId }?.name),
                    sectionType = if (r.posters) OwnRows.TYPE_POSTERS else OwnRows.TYPE, items = page.items.take(OwnRows.SHOWN),
                    hasMore = page.items.size > OwnRows.SHOWN || page.page?.hasMore == true, totalCount = page.total ?: 0,
                )
            }.getOrNull()
        }
    }.awaitAll().filterNotNull()
}

/**
 * The end of a long row. No artwork, a dashed outline and an arrow, so a glance tells it
 * from a title: a tile that looks like one more poster gets passed by.
 */
@Composable
fun SeeAllTile(count: Int?, rowTitle: String, width: Dp, height: Dp, modifier: Modifier = Modifier, onFocus: (Boolean) -> Unit = {}, onClick: () -> Unit) {
    Focusable(onClick, modifier.size(width, height), onFocus = onFocus, label = "See all" + (count?.let { " ${titlesLabel(it)}" } ?: "") + " in $rowTitle") { f ->
        Box(
            Modifier.fillMaxSize().background(if (f) G.fill(0.20f) else G.fill(0.07f)).drawBehind {
                val w = 1.5.dp.toPx()
                drawRoundRect(
                    if (f) Color.Transparent else G.fill(0.50f), topLeft = androidx.compose.ui.geometry.Offset(w, w),
                    size = androidx.compose.ui.geometry.Size(size.width - 2 * w, size.height - 2 * w), cornerRadius = CornerRadius(G.cardRadius.toPx()),
                    style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))),
                )
            },
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(if (f) G.ink else G.fill(0.20f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.arrowRight, 16.dp, if (f) G.onFocus else G.ink)
                }
                Gap(h = 8.dp)
                T("See all", Type.label)
                if (count != null) T(titlesLabel(count), Type.caption, color = G.inkDim, maxLines = 1)
            }
        }
    }
}

/** Every title of one Home row as a poster grid: where "See all" lands. */
@Composable
fun RowGridScreen(id: String, title: String) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val row = remember(id) { RowShelf.get(id) }
    val loader = rememberLoader(id to graph.demo) {
        val r = row ?: return@rememberLoader emptyList<Item>()
        // A server row holds its first page on Home. Ask for the rest; a row built on the TV has it all already.
        if (r.hasMore || r.totalCount > r.items.size) runCatching { graph.catalog.browse(BrowseQuery(source = "section", sectionId = r.id, sort = null, limit = 200)).items }
            .getOrNull()?.takeIf { it.size >= r.items.size } ?: r.items
        else r.items
    }
    val first = remember { FocusRequester() }
    app.aurora.tv.ui.theme.SkyBox {
        when (val l = loader.load) {
            Load.Loading -> Centered { Spinner(36.dp) }
            is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
            is Load.Ready -> if (l.value.isEmpty()) Box(Modifier.fillMaxSize().padding(start = G.contentX, top = G.safeTop + 8.dp)) {
                Column { T(title, Type.page); EmptyPage("This row has moved on", "Home has a fresh one in its place.", Icons.home, "Go to Home", Modifier.padding(top = 48.dp)) { nav.home(app.aurora.tv.ui.nav.Tab.Home) } }
            } else {
                PosterGrid(title, l.value, loader::retry, firstFocus = first, subtitle = titlesLabel(l.value.size))
                LaunchedEffect(Unit) { first.focusSoon() }
            }
        }
    }
}

/**
 * The score floors a row can ask for, as "source:floor". Only the scores the server holds are
 * offered: IMDb while any title has one, TMDB when IMDb covers fewer than nine titles in ten,
 * the Tomatometer where cards carry it. A floor already saved stays in the list.
 */
fun rowScoreFloors(f: BrowseFilter, coverage: ScoreCoverage?, sorts: Set<String>?): List<Pair<String, String>> = buildList {
    add("" to "Any score")
    val chips = scoreChips(f, coverage, sorts)
    if ("rating_imdb" in chips) listOf("6.0", "7.0", "8.0").forEach { add("imdb:$it" to "IMDb ${it.substringBefore('.')} and up") }
    if ("rating_tmdb" in chips) listOf("6.0", "7.0", "8.0").forEach { add("tmdb:$it" to "TMDB ${it.substringBefore('.')} and up") }
    if ("rating_rt_critic" in chips) listOf("60", "75", "90").forEach { add("rt:$it" to "Tomatometer $it% and up") }
    val now = rowScoreKey(f)
    if (now.isNotEmpty() && now != "rules" && none { it.first == now }) add(now to rowScoreLabel(f))
}

/** The floor [f] holds, as [rowScoreFloors] keys it. Empty for none. */
fun rowScoreKey(f: BrowseFilter): String = when {
    f.scores != null -> "rules"
    f.minImdb != null -> "imdb:${f.minImdb}"
    f.tmdb != null -> "tmdb:${f.tmdb.substringBefore('-')}"
    f.critics != null -> "rt:${f.critics.substringBefore('-')}"
    else -> ""
}

fun rowScoreLabel(f: BrowseFilter): String = when {
    f.scores != null -> f.scoreRules().let { if (it.size == 1) it.words else "${it.size} score rules" }
    f.minImdb != null -> scoreLabel(f.minImdb, null)
    f.tmdb != null -> tmdbLabel(f.tmdb)
    f.critics != null -> pctLabel("Tomatometer", f.critics)
    else -> "Any score"
}

/** [f] with the floor [key] names, and every other score range taken off. */
fun withRowScore(f: BrowseFilter, key: String): BrowseFilter {
    val bare = f.withoutScores()
    val floor = key.substringAfter(':', "")
    return when (key.substringBefore(':')) {
        "imdb" -> bare.copy(minImdb = floor.toDoubleOrNull())
        "tmdb" -> bare.copy(tmdb = "$floor-")
        "rt" -> bare.copy(critics = "$floor-")
        else -> bare
    }
}

/**
 * Make a Home row from a few rules: what to show, from which library, which genre, watched
 * or not, when it was released, how good, in what order and as which cards. The preview
 * runs the rules as they change. Rows live on this Fire TV, with the profile's settings.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun RowMakerScreen(index: Int) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val settings = graph.settings
    val existing = remember(index) { OwnRows.parse(settings.ownRows).getOrNull(index) }
    var f by remember { mutableStateOf(existing?.filter ?: BrowseFilter(type = "movie", watched = "unwatched", sort = "added_at")) }
    var posters by remember { mutableStateOf(existing?.posters ?: false) }
    var open by remember { mutableStateOf<String?>(null) }
    val first = remember { FocusRequester() }
    val done = remember { FocusRequester() }
    val facets = rememberLoader(f.type to graph.demo) { runCatching { graph.catalog.facets(f.type) }.getOrNull() }
    val libraries = rememberLoader("libs" to graph.demo) { runCatching { graph.catalog.libraries() }.getOrDefault(emptyList()) }
    val libs = (libraries.load as? Load.Ready)?.value.orEmpty()
    val genres = (facets.load as? Load.Ready)?.value?.genres.orEmpty()
    val library = libs.firstOrNull { it.id == f.libraryId }?.name
    val name = OwnRow(existing?.name.orEmpty(), f, posters).title(library)
    val preview = rememberLoader(Triple(f.encode(), graph.demo, settings.mdbKey)) { graph.titles(f.toQuery(settings.foreignApart).copy(limit = 6)) }
    val coverage = rememberScoreCoverage(f.type)
    val held = rememberScoreSorts(f.type)
    val floors = rowScoreFloors(f, coverage, held) + ("rules" to "Combine scores…")
    var rulesOpen by remember { mutableStateOf(false) }
    val coverageNote = f.scoreField?.let { coverage?.note(it, f.type) }
    // "Top rated" by TMDB joins the orders where IMDb scores are thin, or the row already uses it.
    val orders = OwnRows.sorts + (if (f.sort == "rating_tmdb" || (coverage != null && !coverage.full("rating_imdb") && !coverage.none("rating_tmdb"))) listOf("rating_tmdb" to "Top rated on TMDB") else emptyList()) + moreScoreSorts(held).map { (k, n) -> k to "Top rated on $n" }
    if (rulesOpen) {
        app.aurora.tv.ui.theme.SkyBox { ScoreRulesPage(f.scoreRules(), app.aurora.silo.ScoreSource.entries.filter { it.siloField in scoreChips(f, coverage, held) }, onDone = { rulesOpen = false; f = f.withRules(it) }) { rulesOpen = false } }
        return
    }

    app.aurora.tv.ui.theme.SkyBox {
        Row(Modifier.padding(start = G.contentX - 16.dp, top = G.safeTop + 8.dp, end = G.safeX)) {
            // Right from any rule goes to the button that keeps the row.
            Column(Modifier.width(436.dp).focusProperties { exit = { if (it == androidx.compose.ui.focus.FocusDirection.Right) done else FocusRequester.Default } }.focusGroup().verticalScroll(rememberScrollState()).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                T(if (existing == null) "Make your own row" else "Change your row", Type.page, Modifier.padding(start = 16.dp))
                T("Pick the rules. The row fills itself and stays up to date.", Type.meta, Modifier.padding(start = 16.dp))
                Gap(h = 8.dp)
                Box(Modifier.focusRequester(first)) {
                    SettingRow("Show", "", when (f.type) { "movie" -> "Films"; "series" -> "Series"; else -> "Films & Series" }) { open = "type" }
                }
                if (libs.size > 1) SettingRow("Library", "", library ?: "Every library") { open = "library" }
                SettingRow("Genre", "", f.genre ?: "All genres") { open = "genre" }
                SettingRow("Watched", "", when (f.watched) { "unwatched" -> "Not watched"; "watched" -> "Watched"; "inprogress" -> "In progress"; else -> "Watched or not" }) { open = "watched" }
                SettingRow("Released", "", f.decade?.let { "${it}s" } ?: "Any year") { open = "decade" }
                SettingRow("Score", "", rowScoreLabel(f)) { open = "score" }
                SettingRow("Order", "", orders.firstOrNull { it.first == f.sort }?.second ?: "Recently added") { open = "sort" }
                SettingRow("Cards", "", if (posters) "Posters" else "Wide cards") { open = "cards" }
                if (existing != null) SettingRow("Delete this row", "", "") {
                    val before = settings.ownRows
                    settings.ownRows = OwnRows.remove(before, index)
                    app.aurora.tv.ui.components.Undo.after("Deleted ${existing.title(library)}") { settings.ownRows = before }
                    nav.back()
                }
            }
            Gap(w = 48.dp)
            Column(Modifier.padding(top = 58.dp)) {
                T("On Home", Type.caption)
                Gap(h = 8.dp)
                T(name, Type.title, maxLines = 2)
                Gap(h = 12.dp)
                // What the page is for stands with the row it makes, in one place whatever the rules bring: no thirteenth rule at the foot of the list.
                PillButton(if (existing == null) "Add this row to Home" else "Save", Icons.check, focusRequester = done, onClick = {
                    settings.ownRows = OwnRows.put(settings.ownRows, index, OwnRow(existing?.name.orEmpty(), f, posters))
                    Toast.show(if (existing == null) "Added to Home: $name" else "Saved")
                    nav.back()
                })
                Gap(h = 12.dp)
                when (val l = preview.load) {
                    Load.Loading -> Spinner(22.dp, G.muted)
                    is Load.Failed -> T("Couldn’t reach your server to try these rules.", Type.meta)
                    is Load.Ready -> {
                        val total = l.value.total ?: l.value.items.size
                        val open = l.value.total == null && l.value.page?.hasMore == true
                        if (coverageNote != null) { T(coverageNote, Type.meta, Modifier.width(380.dp), color = G.fair, maxLines = 3); Gap(h = 4.dp) }
                        if (l.value.items.isEmpty()) T("Nothing matches. Loosen a rule.", Type.meta, color = G.fair)
                        else {
                            T((if (open) "$total titles and more" else titlesLabel(total)) + if (open || total > OwnRows.SHOWN) ". The row shows $SEE_ALL_AFTER, then a See all tile." else "", Type.meta)
                            Gap(h = 12.dp)
                            l.value.items.take(if (posters) 6 else 4).chunked(if (posters) 3 else 2).forEach { line ->
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    line.forEach { item ->
                                        val shape = RoundedCornerShape(G.cardRadius)
                                        if (posters) Art(item.posterUrl ?: item.seriesPosterUrl, Modifier.size(PREVIEW, PREVIEW * 3 / 2).clip(shape))
                                        else Box(Modifier.size(G.cardW, G.cardH).clip(shape)) {
                                            Art(item.backdropUrl ?: item.posterUrl, Modifier.fillMaxSize())
                                            T(item.title, Type.caption, Modifier.align(Alignment.BottomStart).padding(8.dp), color = G.ink, maxLines = 1, shadow = true)
                                        }
                                    }
                                }
                                Gap(h = 8.dp)
                            }
                        }
                    }
                }
            }
        }
        val (title, options, current) = when (open) {
            "type" -> Triple("Show", listOf("movie" to "Films", "series" to "Series", "" to "Films & Series"), f.type ?: "")
            "library" -> Triple("Library", listOf("" to "Every library") + libs.map { it.id to it.name }, f.libraryId ?: "")
            "genre" -> Triple("Genre", listOf("" to "All genres") + genres.map { it to it }, f.genre ?: "")
            "watched" -> Triple("Watched", listOf("all" to "Watched or not", "unwatched" to "Not watched", "inprogress" to "In progress", "watched" to "Watched"), f.watched)
            "decade" -> Triple("Released", listOf("" to "Any year") + (2020 downTo 1930 step 10).map { "$it" to "${it}s" }, f.decade?.toString() ?: "")
            "score" -> Triple("Score", floors, rowScoreKey(f))
            "sort" -> Triple("Order", orders, f.sort)
            "cards" -> Triple("Cards", listOf("wide" to "Wide cards", "posters" to "Posters"), if (posters) "posters" else "wide")
            else -> Triple(null, emptyList(), null)
        }
        OptionPanel(title, options, current, onPick = { v ->
            when (open) {
                "type" -> f = f.copy(type = v.ifEmpty { null }, genre = null)
                "library" -> f = f.copy(libraryId = v.ifEmpty { null })
                "genre" -> f = f.copy(genre = v.ifEmpty { null })
                "watched" -> f = f.copy(watched = v)
                "decade" -> f = f.copy(decade = v.toIntOrNull())
                "score" -> if (v == "rules") rulesOpen = true else f = withRowScore(f, v)
                "sort" -> f = f.copy(sort = v, flip = false)
                "cards" -> posters = v == "posters"
            }
        }) { open = null }
    }
    LaunchedEffect(Unit) { first.focusSoon() }
}

/** How wide a poster stands in the row maker's preview: two lines of them end inside the safe edge. */
private val PREVIEW = 84.dp
