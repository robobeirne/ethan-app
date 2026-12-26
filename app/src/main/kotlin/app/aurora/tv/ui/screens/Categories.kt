package app.aurora.tv.ui.screens

import app.aurora.tv.ui.components.CardRow
import kotlinx.coroutines.sync.withPermit
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.CatalogQuery
import app.aurora.silo.Item
import app.aurora.silo.discover.ListGroup
import app.aurora.silo.discover.MOVIES
import app.aurora.silo.discover.SERIES
import app.aurora.silo.discover.TitleList
import app.aurora.silo.discover.newDate
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.fadeEdges
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.EmptyNote
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.nav.BrowseFilter
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.tint
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.launch
import app.aurora.tv.ui.components.OptionPanel

/**
 * Every list in the library, Films or Series, grouped: channels and studios,
 * genres, stories, countries, critics, decades and more. Each opens a grid.
 */
@Composable
fun CategoriesTab(start: String = MOVIES) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    var kind by rememberSaveable { mutableStateOf(if (start == SERIES) SERIES else MOVIES) }
    // Lists are built here, off the main thread, so drawing the page never waits on them.
    val loader = rememberLoader(Triple(graph.store.profile?.id, graph.demo, kind)) { graph.discovery().also { it.lists(kind) } }
    val type = if (kind == MOVIES) "movie" else "series"
    val facets = rememberLoader("facets-$type" to graph.demo) { graph.catalog.facets(type) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var jump by remember { mutableStateOf(false) }
    val d = (loader.load as? Load.Ready)?.value
    // Series: Silo names every channel and service on the server, so that row replaces the one built from the titles in memory.
    // Asked for as the page opens, Films or Series, so the row is in place before anyone switches to Series and presses Down.
    val everyNet = rememberLoader("networks" to (graph.store.profile?.id to graph.demo)) { graph.networks.tiles() }.load.let { (it as? Load.Ready)?.value.orEmpty() }
    // Films: the same for studios, A24 to Warner.
    val everyStudio = rememberLoader("studios" to (graph.store.profile?.id to graph.demo)) { graph.studios.tiles() }.load.let { (it as? Load.Ready)?.value.orEmpty() }
    val nets = if (kind == SERIES) everyNet else everyStudio
    val netRow = if (nets.isNotEmpty()) 1 else 0
    // Prizes: Best Picture for films, the Emmys for series. Each tile opens the road of its winners.
    val awards = remember(kind, graph.demo) { if (graph.kids) emptyList() else graph.catalog.awards().filter { a -> a.titles.any { it.series == (kind == SERIES) } } }
    val awardRow = if (awards.isNotEmpty()) 1 else 0
    // The best of each year, newest first: what the critics' lists agreed on, as a road for each year.
    val years = remember(kind, graph.demo) { if (graph.kids) emptyList() else graph.catalog.bestOfYears().filter { a -> a.titles.any { it.series == (kind == SERIES) } } }
    val yearRow = if (years.isNotEmpty()) 1 else 0
    val above = 1 + netRow + awardRow + yearRow
    val groups = d?.lists(kind)?.groupBy { it.group }?.toList().orEmpty().filter { netRow == 0 || it.first != app.aurora.silo.discover.ListGroup.Services }
    val fx = (facets.load as? Load.Ready)?.value
    // Netflix-style categories, each a Silo query over the whole server. Shown once Silo's genre names are in.
    val word = if (kind == MOVIES) "Films" else "Series"
    val micro = if (facets.load is Load.Loading) emptyList() else app.aurora.silo.discover.MicroGenres.available(kind, fx?.genres.orEmpty()).map { s ->
        s.title to s.items.map { m -> Tile(m.title, word, BrowseFilter(type = type, title = m.title, preset = m.id, sort = m.sort ?: "added_at")) }
    }
    val serverRows = micro + serverRows(kind, fx)
    // Rows above the lists: Libraries, the server rows, and the note on a sampled library.
    val lead = above + serverRows.size + 1
    val jumps = (if (netRow == 1) listOf(1 to if (kind == SERIES) NETWORK_ROW else STUDIO_ROW) else emptyList()) +
        (if (awardRow == 1) listOf((1 + netRow) to AWARD_ROW) else emptyList()) +
        (if (yearRow == 1) listOf((1 + netRow + awardRow) to YEAR_ROW) else emptyList()) +
        serverRows.mapIndexed { i, (t, _) -> (above + i) to t } + groups.mapIndexed { i, (g, _) -> (lead + i) to g.label(kind) }
    val heads = remember(kind) { mutableMapOf<Int, FocusRequester>() }
    // The tile last opened keeps its place: Back from a studio's grid lands on that studio.
    val lastTile = rememberSaveable(kind) { mutableStateOf<String?>(null) }
    val tileFocus = remember(kind) { app.aurora.tv.ui.components.TileFocus(lastTile) }
    val rowAt = androidx.compose.runtime.rememberUpdatedState(buildMap {
        put("libraries", 0)
        if (netRow == 1) put("networks", 1)
        if (awardRow == 1) put("awards", 1 + netRow)
        if (yearRow == 1) put("years", 1 + netRow + awardRow)
        serverRows.forEachIndexed { i, (t, _) -> put("server-$t", above + i) }
        groups.forEachIndexed { i, (g, _) -> put("group-${g.name}", lead + i) }
    })
    // Once, as the page comes back: a switch between Films and Series leaves focus on its chip.
    LaunchedEffect(Unit) {
        tileFocus.restore { row -> rowAt.value[row]?.let { at -> if (at < listState.layoutInfo.totalItemsCount && listState.layoutInfo.visibleItemsInfo.none { it.index == at }) listState.scrollToItem(at) } }
    }
    androidx.compose.runtime.CompositionLocalProvider(app.aurora.tv.ui.components.LocalTileFocus provides tileFocus) {
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().padding(top = G.safeTop + 8.dp)) {
        T("Categories", Type.page, Modifier.padding(start = G.contentX, bottom = 8.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = G.contentX, end = G.safeX, bottom = 8.dp).focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Films", selected = kind == MOVIES) { kind = MOVIES }
            Chip("Series", selected = kind == SERIES) { kind = SERIES }
            // Long pages: jump straight to Genres, Decades or Countries.
            if (jumps.size > 2) Chip("Jump to", icon = Icons.chevronDown) { jump = true }
            Chip("Filter everything", icon = Icons.grid) { nav.go(Route.Browse(BrowseFilter.decode(graph.settings.browseFilter) ?: BrowseFilter())) }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().fadeTop(listState), state = listState, contentPadding = PaddingValues(top = 8.dp, bottom = 80.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            item(key = "libraries") { LibrariesRow(kind) }
            if (netRow == 1) item(key = "networks") { NetworkRow(nets, heads.head(1), studios = kind == MOVIES, onAll = { nav.go(if (kind == MOVIES) Route.Studios else Route.Networks) }) { nav.go(Route.Brand(it.filter())) } }
            if (awardRow == 1) item(key = "awards-$kind") { AwardsRow(AWARD_ROW, awards, heads.head(1 + netRow)) }
            if (yearRow == 1) item(key = "years-$kind") { AwardsRow(YEAR_ROW, years, heads.head(1 + netRow + awardRow)) }
            itemsIndexed(serverRows, key = { _, it -> "server-$kind-${it.first}" }) { i, (title, tiles) -> TileRow(title, tiles, head = heads.head(above + i), rowKey = "server-$title") }
            item(key = "state-$kind") {
                when (val l = loader.load) {
                    Load.Loading -> Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Spinner(28.dp); Gap(h = 12.dp); LibraryProgress()
                    }
                    is Load.Failed -> ErrorPanel(l.error, loader::retry)
                    is Load.Ready -> when {
                        groups.isEmpty() -> EmptyNote("Nothing here yet", "Add a ${if (kind == MOVIES) "film" else "series"} library in Silo to fill this page.", Modifier.padding(start = G.contentX - G.safeX))
                        l.value.capped -> T("Lists marked Whole server sort across everything Silo holds. The others draw on your newest " +
                            "${word.lowercase()} and the best of your favourite genres, ${"%,d".format(l.value.titles(kind).size)} in all.", Type.meta, Modifier.padding(start = G.contentX, end = G.safeX))
                        else -> Gap(h = 0.dp)
                    }
                }
            }
            itemsIndexed(groups, key = { _, it -> "$kind-${it.first}" }) { gi, (group, lists) ->
                val head = heads.head(lead + gi)
                Column {
                    T(group.label(kind), Type.title, Modifier.padding(start = G.contentX, bottom = 8.dp))
                    CardRow(contentPadding = PaddingValues(horizontal = G.contentX), horizontalArrangement = Arrangement.spacedBy(G.cardGap + 4.dp)) {
                        itemsIndexed(lists, key = { _, it -> it.id }) { li, list -> app.aurora.tv.ui.components.TileSpot("group-${group.name}|${list.id}") { ListTile(list, whole = app.aurora.silo.discover.ListQueries.of(list.id, d?.library.orEmpty()) != null, fr = if (li == 0) head else null) { nav.go(Route.Lists(kind, list.id)) } } }
                    }
                }
            }
        }
    }
    OptionPanel(if (jump) "Jump to" else null, jumps.map { (i, label) -> i.toString() to label }, null, onPick = { v ->
        // Jump moves focus too: the next press acts in the row you jumped to.
        scope.launch { listState.scrollToItem(v.toInt()); heads[v.toInt()]?.focusSoon() }
    }) { jump = false }
    }
    }
}

const val AWARD_ROW = "Awards"
const val YEAR_ROW = "The best of each year"

/**
 * Roads to pick from, in a row. Prizes: Best Picture for films, the Emmys for series. Years: the
 * best of each, newest first. A tile opens the road.
 */
@Composable
private fun AwardsRow(title: String, roads: List<app.aurora.silo.discover.Saga>, head: FocusRequester?) {
    val nav = LocalNav.current
    Column {
        T(title, Type.title, Modifier.padding(start = G.contentX, bottom = 8.dp))
        CardRow(contentPadding = PaddingValues(horizontal = G.contentX), horizontalArrangement = Arrangement.spacedBy(G.cardGap + 4.dp)) {
            itemsIndexed(roads, key = { _, it -> it.id }) { i, r ->
                app.aurora.tv.ui.components.TileSpot("$title|${r.id}") { AwardTile(r, if (i == 0) head else null) { nav.go(Route.Saga(r.id)) } }
            }
        }
    }
}

/** One prize or one year as a wide tile, under the artwork of a title of it the server holds. */
@Composable
private fun AwardTile(road: app.aurora.silo.discover.Saga, fr: FocusRequester? = null, onClick: () -> Unit) {
    val graph = LocalGraph.current
    val key = "award|${road.id}|${graph.demo}|${graph.store.profile?.id}"
    val art = rememberLoader("award-art" to key, initial = remember(key) { TileArt[key] }) {
        TileArt[key] ?: run {
            kotlinx.coroutines.delay(150)
            TileArt.gate.withPermit {
                // The newest winners sit in a prize's last question: the newest of those the server holds leads the tile.
                // A year's best has one question: the best scored of what the server holds leads.
                val asked = app.aurora.silo.discover.Sagas.queries(road).asReversed().map { if (road.best) it.copy(sort = "rating_imdb") else it }
                TileArt.Found(asked.firstNotNullOfOrNull { q -> runCatching { graph.catalog.query(q.copy(desc = true, limit = 1)).items.firstOrNull() }.getOrNull() })
            }
        }.also { TileArt[key] = it }
    }
    val top = (art.load as? Load.Ready)?.value?.item
    val url = top?.backdropUrl ?: top?.seriesBackdropUrl ?: top?.posterUrl
    val gold = G.tint(Color(road.accent))
    val line = if (road.best) "${road.titles.size} ${if (road.titles.all { it.series }) "series" else "films"}, the critics’ order" else "${road.titles.size} winners, oldest first"
    Focusable(onClick, Modifier.size(TILE_W, TILE_H), scale = 1.04f, focusRequester = fr, label = "${road.name}, $line") {
        Box(Modifier.fillMaxSize().background(G.surface))
        if (url != null) Art(graph.catalog.imageUrl(url) ?: url, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.2f to gold.copy(alpha = 0.18f), 1f to Color(0xE6000000))))
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            TileName(road.name)
            T(line, Type.caption, color = Color(0xCCFFFFFF))
        }
    }
}

/** A tile: its name, a small line under it, and the grid it opens. */
private typealias Tile = Triple<String, String, BrowseFilter>

/**
 * Rows Silo answers for the whole library, whatever its size: genres, decades and
 * original languages. Each tile opens a server-paged grid.
 */
private fun serverRows(kind: String, facets: app.aurora.silo.Facets?): List<Pair<String, List<Tile>>> {
    val type = if (kind == MOVIES) "movie" else "series"
    val word = if (kind == MOVIES) "Films" else "Series"
    val rows = mutableListOf<Pair<String, List<Tile>>>()
    facets?.genres?.takeIf { it.isNotEmpty() }?.let { g ->
        rows += "Genres" to g.map { Tile(it, word, BrowseFilter(type = type, genre = it, title = "$it $word")) }
    }
    rows += "Decades" to (2020 downTo 1950 step 10).map { Tile("${it}s", word, BrowseFilter(type = type, decade = it, title = "${it}s $word")) }
    facets?.originalLanguages?.takeIf { it.size > 1 }?.let { langs ->
        rows += "Languages" to langs.take(24).map { Tile(languageName(it), word, BrowseFilter(type = type, language = it, title = "${languageName(it)} $word")) }
    }
    return rows
}

/** A row of [Tile]s under a heading. */
@Composable
private fun TileRow(title: String, tiles: List<Tile>, head: FocusRequester? = null, rowKey: String = "libraries") {
    val nav = LocalNav.current
    val graph = LocalGraph.current
    // A tile found empty on an earlier look is left out: a list the server cannot fill is a dead end, not a choice.
    // On the first look nothing is known yet, so an empty tile dims where it stands and no tile moves under the remote.
    val shown = remember(tiles, graph.demo, graph.store.profile?.id) {
        tiles.filter { t -> TileArt["${t.third.encode()}|${graph.demo}|${graph.store.profile?.id}"]?.let { it.item != null } ?: true }.ifEmpty { tiles }
    }
    Column {
        T(title, Type.title, Modifier.padding(start = G.contentX, bottom = 8.dp))
        CardRow(contentPadding = PaddingValues(horizontal = G.contentX), horizontalArrangement = Arrangement.spacedBy(G.cardGap + 4.dp)) {
            itemsIndexed(shown, key = { _, it -> it.third.encode() }) { i, (name, tag, filter) -> app.aurora.tv.ui.components.TileSpot("$rowKey|${filter.encode()}") { LibraryTile(name, tag, filter, if (i == 0) head else null) { nav.go(Route.Browse(filter)) } } }
        }
    }
}

/**
 * Quick ways in, as the Silo web app has them: every Silo library (Movies - 4K,
 * Anime, Kids and so on), then all films, all series and family picks. Each
 * opens a server-paged grid, so none of them waits for the whole library.
 */
@Composable
private fun LibrariesRow(kind: String) {
    val graph = LocalGraph.current
    val libs = rememberLoader("libraries" to graph.demo) {
        graph.catalog.libraries().filter { matchesKind(it.type, MOVIES) || matchesKind(it.type, SERIES) }.sortedBy { it.sortOrder }
    }
    val type = if (kind == MOVIES) "movie" else "series"
    val word = if (kind == MOVIES) "Films" else "Series"
    val tiles = buildList {
        val own = (libs.load as? Load.Ready)?.value.orEmpty()
        own.forEach { l -> add(Tile(l.name, "", BrowseFilter(title = l.name, libraryId = l.id))) }
        // No second door to a room: a server's one library of films is all its films, and a name on the row stands there once.
        if (own.count { matchesKind(it.type, MOVIES) } != 1) add(Tile("All films", "", BrowseFilter(type = "movie", title = "All films")))
        if (own.count { matchesKind(it.type, SERIES) } != 1) add(Tile("All series", "", BrowseFilter(type = "series", title = "All series")))
        fun shelf(name: String, genre: String) { if (own.none { it.name.trim().equals(name, ignoreCase = true) }) add(Tile(name, word, BrowseFilter(type = type, genre = genre, title = name))) }
        shelf("Kids and family", "Family")
        shelf("Animation", "Animation")
    }
    // Drawn once the library list is in: tiles added in front later would leave the row scrolled past them.
    if (libs.load is Load.Loading) Column {
        T("Libraries", Type.title, Modifier.padding(start = G.contentX, bottom = 8.dp))
        Box(Modifier.fillMaxWidth().height(TILE_H))
    } else TileRow("Libraries", tiles)
}

/**
 * Each tile's artwork, kept for the session. Categories holds a few hundred tiles;
 * without this, every scroll back up asked Silo again, and a fast scroll fired dozens at once.
 */
object TileArt {
    /** Pictures some tile shows already. */
    val shown: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet())
    class Found(val item: Item?)
    private val map = java.util.concurrent.ConcurrentHashMap<String, Found>()
    /** At most four artwork queries in flight, so tiles never crowd out the page's own requests. */
    val gate = kotlinx.coroutines.sync.Semaphore(4)
    operator fun get(k: String): Found? = map[k]
    operator fun set(k: String, v: Found) { map[k] = v }
    fun clear() = map.clear()
}

/** The size of every wide tile: three and a half of them fill a row, so the row shows it goes on. */
val TILE_W = 240.dp
val TILE_H = 135.dp

/** The name on a wide tile, in the display face. One face for every tile of the app. */
@Composable
fun TileName(name: String, large: Boolean = false, with: List<String> = emptyList()) = app.aurora.tv.ui.components.FitWords(name, if (large) listOf(28.sp, 20.sp, 16.sp) else listOf(20.sp, 16.sp), with = with)

/** The title whose picture stands for the grid behind [filter]: a different one for each tile of a page where the server has enough. */
@Composable
fun rememberTileArt(filter: BrowseFilter): Load<TileArt.Found> {
    val graph = LocalGraph.current
    val key = "${filter.encode()}|${graph.demo}|${graph.store.profile?.id}"
    val art = rememberLoader("lib-art" to key, initial = remember(key) { TileArt[key] }) {
        TileArt[key] ?: run {
            // Tiles skimmed past at speed never ask: the wait is cancelled when the tile leaves the screen.
            kotlinx.coroutines.delay(150)
            TileArt.gate.withPermit {
                // The first title no other tile of the page shows yet: three libraries of the same films stand under three pictures.
                val few = runCatching { graph.catalog.query(filter.toQuery(graph.settings.foreignApart).copy(limit = 6, skipTotal = true)).items }.getOrNull().orEmpty()
                val used = TileArt.shown
                TileArt.Found((few.firstOrNull { (it.backdropUrl ?: it.posterUrl) !in used } ?: few.firstOrNull())?.also { (it.backdropUrl ?: it.posterUrl)?.let(used::add) })
            }
        }.also { TileArt[key] = it }
    }
    return art.load
}

/** A library as a wide tile, with the artwork of its newest title. */
@Composable
private fun LibraryTile(name: String, tag: String, filter: BrowseFilter, fr: FocusRequester? = null, onClick: () -> Unit) {
    val graph = LocalGraph.current
    val art = rememberTileArt(filter)
    val top = (art as? Load.Ready)?.value?.item
    val empty = art is Load.Ready && top == null
    val url = top?.backdropUrl ?: top?.posterUrl
    // An empty tile says so instead of opening an empty grid.
    Focusable({ if (empty) app.aurora.tv.ui.components.Toast.show("Nothing on your server matches $name yet.") else onClick() }, Modifier.size(TILE_W, TILE_H).alpha(if (empty) 0.45f else 1f), scale = 1.04f, focusRequester = fr, label = if (empty) "$name. None on your server yet" else name) {
        Box(Modifier.fillMaxSize().background(G.surface))
        if (url != null) Art(graph.catalog.imageUrl(url) ?: url, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.25f to Color(0x22000000), 1f to Color(0xE6000000))))
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            TileName(name)
            val line = if (empty) "None on your server yet" else tag
            if (line.isNotEmpty()) T(line, Type.caption, color = Color(0xCCFFFFFF))
        }
    }
}

/** A list as a wide tile: the artwork of its top title, its name and size. */
@Composable
private fun ListTile(list: TitleList, whole: Boolean = false, fr: FocusRequester? = null, onClick: () -> Unit) {
    val graph = LocalGraph.current
    val art = list.items.firstNotNullOfOrNull { it.backdropUrl ?: it.posterUrl }
    Focusable(onClick, Modifier.size(TILE_W, TILE_H), scale = 1.04f, focusRequester = fr, label = list.title) {
        Art(graph.catalog.imageUrl(art) ?: art, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.25f to Color(0x22000000), 1f to Color(0xE6000000))))
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            TileName(list.title)
            // A list Silo answers holds more on the server than the TV knows of: no count to mislead.
            T(if (whole) "Whole server" else titlesLabel(list.items.size), Type.caption, color = Color(0xCCFFFFFF))
        }
    }
}

/** The order a list's sort asks the server for. */
private val SORT_FIELDS = mapOf("new" to "release_date", "added" to "added_at", "title" to "title", "imdb" to "rating_imdb", "tmdb" to "rating_tmdb", "critics" to "rating_rt_critic")

/** One list as a grid. "For you" keeps the recommender's order. */
@Composable
fun ListScreen(kind: String, id: String) {
    val graph = LocalGraph.current
    val loader = rememberLoader(Triple(kind, id, graph.demo)) { graph.discovery().also { it.lists(kind) } }
    var sort by rememberSaveable(id) { mutableStateOf("foryou") }
    var flip by rememberSaveable(id) { mutableStateOf(false) }
    var sortOpen by remember { mutableStateOf(false) }
    val scores = rememberScoreSorts(if (kind == MOVIES) "movie" else "series")
    val fr = remember { FocusRequester() }
    app.aurora.tv.ui.theme.SkyBox(follow = true) {
    when (val l = loader.load) {
        Load.Loading -> Centered { Spinner(36.dp) }
        is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
        is Load.Ready -> {
            val d = l.value
            val list = d.list(kind, id)
            if (list == null) { app.aurora.tv.ui.components.EmptySpot("This list is empty now", "Its titles may have left the server.", app.aurora.tv.ui.components.Icons.film); return@SkyBox }
            val sorts = listOfNotNull(
                "foryou" to "Best for you",
                "new" to if (kind == MOVIES) "Newest" else "Latest episode",
                "added" to "Recently added",
                "title" to "A to Z",
                ("imdb" to "IMDb score").takeIf { scores?.contains("rating_imdb") != false },
                ("tmdb" to "TMDB score").takeIf { scores?.contains("rating_tmdb") != false },
                ("critics" to "Tomatometer").takeIf { scores?.contains("rating_rt_critic") == true },
            )
            // Lists Silo can answer sort across the whole server; the rest sort the titles on the TV.
            val server = remember(id, d) { app.aurora.silo.discover.ListQueries.of(id, d.library, graph.settings.foreignApart) }
            val field = when (sort) {
                "new" -> if (kind == MOVIES) "release_date" else "last_air_date"
                "added" -> "added_at"; "title" -> "title"; "imdb" -> "rating_imdb"; "tmdb" -> "rating_tmdb"; "critics" -> "rating_rt_critic"
                else -> null
            }
            val remote = if (server != null && field != null) CatalogQuery(type = if (kind == MOVIES) "movie" else "series", rules = server.all,
                anyOf = server.any, sort = field, desc = sortDescending(field, flip), limit = GRID_PAGE) else null
            val results = rememberLoader(Triple(id, sort to flip, graph.demo to graph.settings.foreignApart)) { remote?.let { graph.catalog.query(it) } }
            val items: List<Item> = when (sort) {
                "new" -> list.items.sortedByDescending { it.newDate ?: "" }
                "added" -> list.items.sortedByDescending { it.addedAt ?: "" }
                "title" -> list.items.sortedBy { it.title.removePrefix("The ").lowercase() }
                "imdb" -> list.items.sortedByDescending { it.ratingImdb ?: 0.0 }
                "tmdb" -> list.items.sortedByDescending { it.ratingTmdb ?: 0.0 }
                "critics" -> list.items.sortedByDescending { it.ratingRtCritic ?: -1 }
                else -> list.items
            }.let { if (flip && sort != "foryou") it.reversed() else it }
            val count = if (remote != null) (results.load as? Load.Ready)?.value?.let { it.total ?: it.items.size } else items.size
            Column(Modifier.fillMaxSize().padding(top = G.safeTop + 8.dp)) {
                Row(Modifier.padding(start = G.contentX, bottom = 8.dp, end = G.safeX), verticalAlignment = Alignment.Bottom) {
                    T(app.aurora.silo.look.RowNames.plain(list.title), Type.page, maxLines = 1)
                    Gap(w = 12.dp)
                    T(listOfNotNull(count?.let(::titlesLabel), list.blurb).joinToString("  ·  "), Type.meta, Modifier.padding(bottom = 4.dp), maxLines = 1)
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = G.contentX, end = G.safeX, bottom = 8.dp).focusGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // As on All films: one chip names the order and opens the choices, the one beside it turns the order round.
                    Chip("Sort: " + (sorts.firstOrNull { it.first == sort }?.second ?: "Best for you"), icon = Icons.chevronDown, focusRequester = fr) { sortOpen = true }
                    val f = SORT_FIELDS[sort]
                    if (f != null) directionLabels(f).let { (usual, other) -> Chip(if (flip) other else usual, icon = Icons.sort) { flip = !flip } }
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (remote == null) PosterGrid(null, items, { graph.forgetDiscovery(); loader.retry() }, topPad = 0.dp, caption = { listCaption(it, sort, d.taste) })
                    else when (val r = results.load) {
                        Load.Loading -> Box(Modifier.padding(start = G.contentX, top = 32.dp)) { Spinner(28.dp) }
                        is Load.Failed -> Centered { ErrorPanel(r.error, results::retry) }
                        is Load.Ready -> r.value?.let { first ->
                            val paged = rememberPaged("list|$kind|$id|$sort|$flip|${graph.settings.foreignApart}", first) { c -> graph.catalog.query(remote.copy(cursor = c)) }
                            PosterGrid(null, paged.items, results::retry, topPad = 0.dp, caption = { listCaption(it, sort, d.taste) }, onNearEnd = paged::more)
                        }
                    }
                }
            }
            OptionPanel(if (sortOpen) "Sort this list by" else null, sorts, sort, { k -> if (k != sort) { sort = k; flip = false } }) { sortOpen = false }
            LaunchedEffect(Unit) { fr.focusSoon() }
        }
    }
    }
}

private fun listCaption(item: Item, sort: String, taste: app.aurora.silo.discover.Recommender): String? = when (sort) {
    "foryou" -> taste.match(item)?.let { "$it% match" } ?: if (item.played) "Watched" else null
    "new" -> item.newDate?.let(::shortDate)
    "added" -> item.addedAt?.let { "Added " + shortDate(it) }
    "imdb" -> item.ratingImdb?.let { "IMDb $it" }
    "tmdb" -> item.ratingTmdb?.let { "TMDB $it" }
    "critics" -> item.ratingRtCritic?.let { "$it%" }
    else -> null
}

/** Rows scrolled up under the chips fade into the page. A drawn scrim, not an offscreen layer: cheap on a Stick Lite. */
private fun Modifier.fadeTop(list: androidx.compose.foundation.lazy.LazyListState): Modifier = fadeEdges(top = 28.dp, bottom = 0.dp, start = 18.dp, startAt = 60.dp, list = list)

/** One requester per row, kept in a remembered map so a row keeps its own across recompositions. */
private fun MutableMap<Int, FocusRequester>.head(i: Int): FocusRequester = getOrPut(i) { FocusRequester() }
