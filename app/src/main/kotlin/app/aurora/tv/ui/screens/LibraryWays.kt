package app.aurora.tv.ui.screens

import app.aurora.tv.ui.components.CardRow
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.HomeSection
import app.aurora.silo.discover.NetworkTile
import app.aurora.silo.discover.SagaRoad
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.EmptyNote
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.RowHeading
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

/**
 * A row of tiles between or under the rows of titles on Films and Series: sagas, studios,
 * directors, networks. [restore] names the tile Back returns to, by its key; [onTile] tells the
 * page which tile focus is on. The last tile opens the whole page when there is one.
 */
@Composable
fun <T> TileStrip(
    title: String, items: List<T>, key: (T) -> String, restore: String?, onTile: (String) -> Unit,
    allLabel: String? = null, allSize: Pair<Dp, Dp> = 190.dp to 106.dp, onAll: (() -> Unit)? = null,
    tile: @Composable (item: T, fr: FocusRequester?, onFocus: (Boolean) -> Unit) -> Unit,
) {
    val back = remember { FocusRequester() }
    val at = remember(items) { items.indexOfFirst { key(it) == restore }.coerceAtLeast(0) }
    val state = rememberLazyListState(at)
    Column(Modifier.padding(bottom = 16.dp)) {
        RowHeading(title, count = items.size)
        CardRow(state = state, contentPadding = PaddingValues(start = G.contentX, end = 240.dp, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(G.cardGap + 4.dp)) {
            items(items, key = key) { t ->
                val k = key(t)
                tile(t, if (k == restore) back else null) { if (it) onTile(k) }
            }
            if (onAll != null && allLabel != null) item(key = "all:$title") {
                Focusable(onAll, Modifier.size(allSize.first, allSize.second), shape = RoundedCornerShape(G.rCard), scale = 1.05f, label = allLabel) {
                    Box(Modifier.fillMaxSize().background(G.surface))
                    Column(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = 8.dp)) {
                        Icon(Icons.grid, 18.dp, G.ink)
                        Gap(h = 4.dp)
                        app.aurora.tv.ui.components.FitLine(allLabel, Type.marquee, listOf(28.sp, 20.sp, 16.sp), plain = Type.title)
                    }
                }
            }
        }
    }
    LaunchedEffect(restore) { if (restore != null && items.any { key(it) == restore }) back.focusSoon() }
}

/** The tiles a strip leads with: the makers with most titles here. */
fun topTiles(tiles: List<NetworkTile>, n: Int = STRIP_TILES): List<NetworkTile> =
    tiles.sortedWith(compareBy({ -(it.count ?: 0) }, { it.shelf.ordinal }, { it.name })).take(n)

/** Sagas as a strip: the roads in progress first, as the Sagas page orders them. */
@Composable
fun SagaStrip(title: String, roads: List<SagaRoad>, restore: String?, onTile: (String) -> Unit, onAll: () -> Unit, onOpen: (SagaRoad) -> Unit) =
    TileStrip(title, roads.take(STRIP_TILES), { "$title:${it.saga.id}" }, restore, onTile, "All ${title.lowercase()}", 200.dp to 122.dp, onAll) { r, fr, onFocus ->
        SagaCard(r, fr, Modifier.width(400.dp), onFocus) { onOpen(r) }
    }

/** Networks or studios as a strip of logo tiles. */
@Composable
fun MakerStrip(title: String, tiles: List<NetworkTile>, restore: String?, onTile: (String) -> Unit, onAll: () -> Unit, onOpen: (NetworkTile) -> Unit) {
    val names = remember(tiles) { tiles.take(STRIP_TILES).map { it.name } }
    TileStrip(title, remember(tiles) { topTiles(tiles) }, { "maker:${it.name}" }, restore, onTile, "All ${title.lowercase()}", onAll = onAll) { t, fr, onFocus ->
        NetworkCard(t, Modifier.size(190.dp, 106.dp), fr, nameSize = 28, among = names, onFocus = onFocus) { onOpen(t) }
    }
}

internal const val STRIP_TILES = 18

/** The rows a network or studio page shows, as (id, heading, sort). */
fun brandRows(films: Boolean): List<Triple<String, String, String>> =
    if (films) listOf(Triple("added", "Recently added", "added_at"), Triple("newest", "Newest releases", "release_date"), Triple("best", "Best rated", "rating_imdb"))
    else listOf(Triple("added", "Recently added", "added_at"), Triple("episodes", "New episodes", "latest_episode_added"), Triple("best", "Best rated", "rating_imdb"))

/**
 * One network or studio as rows (0.47): what reached the server last, the newest, the best, and
 * a button to every title it has here. Netflix, then what Netflix added last.
 */
@Composable
fun BrandScreen(filter: BrowseFilter) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val films = filter.type == "movie"
    val word = if (films) "films" else "series"
    val apart = graph.settings.foreignApart
    val loader = rememberLoader("brand" to (filter.encode() to (graph.demo to apart))) {
        coroutineScope {
            brandRows(films).map { (id, heading, sort) ->
                async {
                    val items = runCatching { graph.catalog.query(filter.copy(sort = sort).toQuery(apart).copy(limit = BRAND_ROW, skipTotal = true)).items }.getOrDefault(emptyList())
                    HomeSection("brand-$id", heading, id, items = items)
                }
            }.awaitAll().filter { it.items.isNotEmpty() }
        }
    }
    when (val l = loader.load) {
        Load.Loading -> RowsSkeleton()
        is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
        is Load.Ready -> if (l.value.isEmpty()) {
            app.aurora.tv.ui.components.EmptySpot("Nothing here yet", "Your server holds no $word from ${filter.title ?: "here"}.", app.aurora.tv.ui.components.Icons.film)
        } else RowsPage(l.value, featuredOf(l.value), "brand:${filter.encode()}", loader::retry, pageTitle = filter.title, extraButton = {
            PillButton("All ${filter.title.orEmpty()} $word".replace("  ", " "), Icons.grid, onClick = { nav.go(Route.Browse(filter)) })
        })
    }
}

private const val BRAND_ROW = 30

/** What the strips under the rows of Films or Series hold. Kids mode keeps to decades and networks. */
class LibraryWays(val sagas: List<SagaRoad> = emptyList(), val directors: List<SagaRoad> = emptyList(), val makers: List<NetworkTile> = emptyList())

suspend fun libraryWays(graph: app.aurora.tv.Graph, kind: String): LibraryWays = coroutineScope {
    if (kind != "movies") return@coroutineScope LibraryWays(makers = runCatching { graph.networks.tiles() }.getOrDefault(emptyList()))
    if (graph.kids) return@coroutineScope LibraryWays()
    val sagas = async { runCatching { graph.lounge.roads() }.getOrDefault(emptyList()) }
    val directors = async { runCatching { graph.lounge.directorRoads() }.getOrDefault(emptyList()) }
    val studios = async { runCatching { graph.studios.tiles() }.getOrDefault(emptyList()) }
    LibraryWays(sagas.await(), directors.await(), studios.await())
}

/**
 * The strips under the rows, in the order the household asked for (0.47): decades, then studios
 * and directors on Films, networks on Series, then the sagas.
 */
fun libraryMidStrips(kind: String, rows: Int, decades: List<Door>, ways: LibraryWays, word: String, kids: Boolean = false): List<MidStrip> = buildList {
    val films = kind == "movies"
    if (!films && ways.makers.isNotEmpty()) add(MidStrip(rows, "networks") { restore, onTile ->
        val nav = LocalNav.current
        MakerStrip("Networks", ways.makers, restore, onTile, onAll = { nav.go(Route.Networks) }) { nav.go(Route.Brand(it.filter())) }
    })
    if (decades.isNotEmpty()) add(MidStrip(rows, "decades") { restore, onTile ->
        val nav = LocalNav.current
        DoorStrip("Decades", decades, word, restore, onTile) { nav.go(it.target) }
    })
    if (films && ways.makers.isNotEmpty()) add(MidStrip(rows, "studios") { restore, onTile ->
        val nav = LocalNav.current
        MakerStrip("Studios", ways.makers, restore, onTile, onAll = { nav.go(Route.Studios) }) { nav.go(Route.Brand(it.filter())) }
    })
    if (films && ways.directors.isNotEmpty()) add(MidStrip(rows, "directors") { restore, onTile ->
        val nav = LocalNav.current
        SagaStrip("Directors", ways.directors, restore, onTile, onAll = { nav.go(Route.Directors) }) { nav.go(Route.Saga(it.saga.id)) }
    })
    if (films && ways.sagas.isNotEmpty()) add(MidStrip(rows, "sagas") { restore, onTile ->
        val nav = LocalNav.current
        SagaStrip("Sagas", ways.sagas, restore, onTile, onAll = { nav.go(Route.Sagas) }) { nav.go(Route.Saga(it.saga.id)) }
    })
    // What the tab strip held before 0.47 and no strip above shows: Categories, and on Films the actors and Best Picture.
    if (!kids) add(MidStrip(rows, "more") { restore, onTile ->
        val nav = LocalNav.current
        DoorStrip("More ways in", moreDoors(kind), word, restore, onTile) { nav.go(it.target) }
    })
}

/** The last strip on Films or Series: every list in the library, and on Films the actors and the Best Picture road. */
fun moreDoors(kind: String): List<Door> = buildList {
    add(Door("more:categories", "Categories", null, DOOR_PALETTE[3], route = Route.Categories(kind)))
    if (kind == "movies") {
        add(Door("more:actors", "Actors", null, DOOR_PALETTE[0], route = Route.Actors))
        add(Door("more:bestpicture", "Best Picture", null, DOOR_PALETTE[2], route = Route.Saga(app.aurora.silo.discover.Awards.BEST_PICTURE)))
        add(Door("more:laurels", "Oscar winners", null, DOOR_PALETTE[7], route = Route.Laurels(app.aurora.silo.discover.Laurels.WINNERS)))
        add(Door("more:nominees", "Best Picture nominees", null, DOOR_PALETTE[4], route = Route.Laurels(app.aurora.silo.discover.Laurels.NOMINEES)))
    }
}
