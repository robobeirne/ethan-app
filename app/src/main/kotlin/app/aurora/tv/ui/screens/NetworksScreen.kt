package app.aurora.tv.ui.screens

import app.aurora.tv.ui.components.CardRow
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import kotlinx.coroutines.delay
import app.aurora.silo.discover.BrandArt
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.discover.NetworkShelf
import app.aurora.silo.discover.NetworkTile
import app.aurora.silo.discover.Networks
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.EmptyNote
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.fadeEdges
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.nav.BrowseFilter
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.tint
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type

/** The grid a network tile opens: every series of that channel on the whole server, newest first. */
fun NetworkTile.filter() = BrowseFilter(type = if (studio) "movie" else "series", title = name, preset = preset)

private fun seriesCount(n: Int?) = when (n) { null -> "Series"; 1 -> "1 series"; else -> "$n series" }
private fun filmCount(n: Int?) = when (n) { null -> "Films"; 1 -> "1 film"; else -> "$n films" }
private fun NetworkTile.holds() = if (studio) filmCount(count) else seriesCount(count)

/** What a screen reader says for a tile. */
fun NetworkTile.spoken() = if (count == null) name else "$name, ${holds()}"

/**
 * Studios: every film company the server holds films from, on shelves. The majors, the
 * independents, animation houses, franchise makers, British and Irish film, the rest of the
 * world, then any other company with three films or more. Each tile opens that studio's films.
 */
@Composable
fun StudiosScreen() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val loader = rememberLoader("studios" to (graph.store.profile?.id to graph.demo)) { graph.studios.tiles() }
    app.aurora.tv.ui.theme.SkyBox(follow = true) {
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0x336B4A26), Color.Transparent), center = Offset(1500f, 0f), radius = 1400f)))
        when (val l = loader.load) {
            Load.Loading -> Centered { Spinner(36.dp) }
            is Load.Failed -> Centered { ErrorPanel(l.error, { loader.retry() }) }
            is Load.Ready ->
                if (l.value.isEmpty()) app.aurora.tv.ui.components.EmptySpot("No studios yet", "Studios show once your server holds a film with a studio on record.", app.aurora.tv.ui.components.Icons.film)
                else NetworksPage(l.value, "Studios", "Every studio your server holds films from. ${l.value.size} in all.") { nav.go(Route.Brand(it.filter())) }
        }
    }
}

/**
 * Networks: every channel and streaming service the server holds series from, on shelves.
 * Streaming services, British and Irish channels, American channels, channels from the rest
 * of the world, then everything else. Each tile opens that network's series.
 */
@Composable
fun NetworksScreen() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val loader = rememberLoader("networks" to (graph.store.profile?.id to graph.demo)) { graph.networks.tiles() }
    app.aurora.tv.ui.theme.SkyBox(follow = true) {
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0x33264A6B), Color.Transparent), center = Offset(1500f, 0f), radius = 1400f)))
        when (val l = loader.load) {
            Load.Loading -> Centered { Spinner(36.dp) }
            is Load.Failed -> Centered { ErrorPanel(l.error, { loader.retry() }) }
            is Load.Ready ->
                if (l.value.isEmpty()) app.aurora.tv.ui.components.EmptySpot("No networks yet", "Networks show once your server holds a series with a channel on record.", app.aurora.tv.ui.components.Icons.tv)
                else NetworksPage(l.value) { nav.go(Route.Brand(it.filter())) }
        }
    }
}

/** The page itself, given its tiles: shelves of five across. */
@Composable
fun NetworksPage(
    tiles: List<NetworkTile>, title: String = "Networks",
    blurb: String = "Every channel and streaming service your server holds series from. ${tiles.size} in all.", onOpen: (NetworkTile) -> Unit,
) {
    val shelves = remember(tiles) { Networks.shelves(tiles) }
    // Back from a network lands on its tile.
    var last by rememberSaveable { mutableStateOf<String?>(null) }
    val start = remember { FocusRequester() }
    val target = last?.takeIf { n -> tiles.any { it.name == n } } ?: tiles.first().name
    val state = rememberLazyListState()
    // Room for a name on two lines and the count under it, at any size of letters.
    val tall = 28.dp + 64.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
    Column(Modifier.fillMaxSize().padding(top = G.safeTop + 8.dp)) {
        MarqueeText(title, 40.sp, Modifier.padding(start = G.contentX))
        T(blurb, Type.body, Modifier.padding(start = G.contentX, end = G.safeX))
        Gap(h = 8.dp)
        LazyColumn(Modifier.fillMaxSize().fadeEdges(bottom = 0.dp, list = state) { state.canScrollBackward }, state = state, contentPadding = PaddingValues(start = G.contentX, end = G.safeX, top = 8.dp, bottom = 60.dp)) {
            shelves.forEach { (shelf, list) ->
                item(key = "head-${shelf.name}") { ShelfHeading(shelf, list.size) }
                itemsIndexed(list.chunked(COLUMNS), key = { i, _ -> "${shelf.name}-$i" }) { _, row ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { t -> NetworkCard(t, Modifier.weight(1f).height(tall), if (t.name == target) start else null) { last = t.name; onOpen(t) } }
                        repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
    LaunchedEffect(tiles) { start.focusSoon() }
}

private const val COLUMNS = 5

@Composable
private fun ShelfHeading(shelf: NetworkShelf, size: Int) {
    Row(Modifier.padding(top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
        T(shelf.title, Type.title)
        Gap(w = 12.dp)
        T("$size", Type.meta, Modifier.padding(bottom = 2.dp))
    }
}

/** One network: its colour, its name in the marquee face, and how many series it has here. */
@Composable
fun NetworkCard(tile: NetworkTile, modifier: Modifier, fr: FocusRequester? = null, nameSize: Int = 20, among: List<String> = emptyList(), onFocus: (Boolean) -> Unit = {}, onClick: () -> Unit) {
    // A picture from one of its own titles stands behind the name.
    val top = (rememberTileArt(tile.filter()) as? Load.Ready)?.value?.item
    BrandCard(tile.name, tile.tint, tile.holds(), if (tile.studio) Icons.film else if (tile.shelf == NetworkShelf.Streaming) Icons.play else Icons.tv,
        modifier, fr, nameSize, tile.spoken(), tally = tile.count?.toString(),
        art = top?.backdropUrl ?: top?.seriesBackdropUrl, among = among, onFocus = onFocus, onClick = onClick)
}

/** Where a brand's logo loads from, or null when its tile keeps the name in type: no logo known, logos off, or the demo. */
@Composable
fun brandLogo(name: String): String? {
    val graph = LocalGraph.current
    val on = graph.settings.brandLogos && (!graph.demo || BrandArt.standIn != null)
    return remember(name, on) { if (on) BrandArt.logo(name) else null }
}

/**
 * A maker's tile: its colour, its official logo in white, and its name in small type under the
 * logo, with [tally], a bare count, beside the name where the page counts titles: the name
 * gets the width, and a screen reader still hears "41 series" from the tile's label. A brand with no logo keeps
 * its name in the marquee face over [caption], and so does a tile whose logo does not load:
 * the name stands in once the wait gets long, and stays if the load fails. Names that stand in one row, [among], share one size.
 */
@Composable
fun BrandCard(
    name: String, tint: Long, caption: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, fr: FocusRequester? = null,
    nameSize: Int = 20, spoken: String = name, tally: String? = null, art: String? = null, among: List<String> = emptyList(), onFocus: (Boolean) -> Unit = {}, onClick: () -> Unit,
) {
    val colour = G.tint(Color(tint))
    val logo = brandLogo(name)
    var shown by remember(logo) { mutableStateOf(false) }
    var failed by remember(logo) { mutableStateOf(false) }
    var slow by remember(logo) { mutableStateOf(false) }
    if (logo != null) LaunchedEffect(logo) { delay(LOGO_WAIT); slow = true }
    val typed = logo == null || failed || (!shown && slow)
    Focusable(onClick, modifier, shape = RoundedCornerShape(G.rCard), scale = 1.05f, focusRequester = fr, onFocus = onFocus, label = spoken) {
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(colour.copy(alpha = 0.95f).compositeOver(Color.White.copy(alpha = 0.08f).compositeOver(Color.Black)), colour.copy(alpha = 0.45f).compositeOver(Color.Black)))))
        if (art != null) {
            // The maker's colour lies over the picture, thin at the top and deep under the words.
            Art(LocalGraph.current.catalog.imageUrl(art) ?: art, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                0f to colour.copy(alpha = if (typed) 0.12f else 0.6f), 0.35f to colour.copy(alpha = if (typed) 0.3f else 0.72f),
                1f to colour.copy(alpha = 0.55f).compositeOver(Color.Black).copy(alpha = 0.94f))))
        }
        if (typed && art == null) Icon(icon, 60.dp, Color.White.copy(alpha = 0.09f), Modifier.align(Alignment.TopEnd).offset(x = 10.dp, y = (-8).dp))
        if (logo != null && !failed) {
            val ctx = LocalContext.current
            val request = remember(logo) { ImageRequest.Builder(ctx).data(logo).crossfade(G.normal).build() }
            val box = Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 32.dp)
            // The same mark in black, a touch lower: a white logo then holds on the palest tile.
            if (shown) AsyncImage(request, null, box.offset(y = 1.5.dp), contentScale = ContentScale.Fit, colorFilter = ColorFilter.tint(Color.Black.copy(alpha = 0.35f)))
            AsyncImage(request, null, box.testTag("logo:$name"), contentScale = ContentScale.Fit, onSuccess = { shown = true }, onError = { failed = true })
        }
        if (typed) Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            // The line under it is laid out first: a long name gets smaller and never pushes that line off the tile.
            app.aurora.tv.ui.components.FitWords(name, listOf(nameSize.sp, 20.sp, 16.sp, 14.sp).distinct(), Modifier.weight(1f, fill = false), with = among)
            if (caption.isNotBlank()) T(caption, Type.caption, color = Color(0xD9FFFFFF), maxLines = 1)
        } else Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
            // A logo names the brand to those who know it. The name in type names it to everyone else.
            T(name, Type.caption, Modifier.weight(1f), color = Color.White, maxLines = 1)
            if (tally != null) { Gap(w = 8.dp); T(tally, Type.caption, color = Color(0xB3FFFFFF), maxLines = 1) }
        }
    }
}

/** How long a tile waits for its logo before the name stands in, in milliseconds. A logo from the cache beats it. */
private const val LOGO_WAIT = 450L

/**
 * The biggest networks in one row, for Categories. The last tile opens the full Networks page
 * when the row cannot hold them all.
 */
@Composable
fun NetworkRow(tiles: List<NetworkTile>, head: FocusRequester? = null, studios: Boolean = false, onAll: () -> Unit, onOpen: (NetworkTile) -> Unit) {
    val top = remember(tiles) { tiles.sortedWith(compareBy({ -(it.count ?: 0) }, { it.shelf.ordinal }, { it.name })).take(ROW_TILES) }
    Column {
        T(if (studios) STUDIO_ROW else NETWORK_ROW, Type.title, Modifier.padding(start = G.contentX, bottom = 8.dp))
        CardRow(contentPadding = PaddingValues(horizontal = G.contentX), horizontalArrangement = Arrangement.spacedBy(G.cardGap + 4.dp)) {
            itemsIndexed(top, key = { _, it -> it.name }) { i, t -> app.aurora.tv.ui.components.TileSpot("networks|${t.name}") { NetworkCard(t, Modifier.size(TILE_W, TILE_H), if (i == 0) head else null, nameSize = 20, among = top.map { it.name }) { onOpen(t) } } }
            item(key = "all-networks") {
                app.aurora.tv.ui.components.TileSpot("networks|all") { Focusable(onAll, Modifier.size(TILE_W, TILE_H), shape = RoundedCornerShape(G.rCard), scale = 1.05f, label = "All ${tiles.size} ${if (studios) "studios" else "networks"}") {
                    Box(Modifier.fillMaxSize().background(G.surface))
                    Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
                        Icon(Icons.grid, 18.dp, G.ink)
                        Gap(h = 4.dp)
                        app.aurora.tv.ui.components.FitLine(if (studios) "All studios" else "All networks", Type.marquee, listOf(20.sp, 16.sp), plain = Type.title)
                        T("${tiles.size} on shelves", Type.caption, maxLines = 1)
                    }
                } }
            }
        }
    }
}

private const val ROW_TILES = 18
const val NETWORK_ROW = "Channels and streaming services"
const val STUDIO_ROW = "Studios"
