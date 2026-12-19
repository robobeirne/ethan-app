package app.aurora.touch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.discover.BrandArt
import app.aurora.silo.discover.NetworkShelf
import app.aurora.silo.discover.NetworkTile
import app.aurora.silo.discover.SagaRoad
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.ProgressLine
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.design.tap
import app.aurora.touch.library.Door
import app.aurora.touch.library.finaleLine
import app.aurora.touch.library.holds
import app.aurora.touch.library.roadLine
import app.aurora.touch.library.roadNext
import app.aurora.touch.library.topTiles
import coil3.compose.AsyncImage

internal val tileShape = RoundedCornerShape(10.dp)

/** A strip of tiles under a heading with its count, as the TV draws its strips. */
@Composable
fun <T> TileStrip(title: String, items: List<T>, key: (T) -> Any, allLabel: String? = null, allSize: Pair<Dp, Dp> = 160.dp to 90.dp, onAll: (() -> Unit)? = null, tile: @Composable (T) -> Unit) {
    Column(Modifier.padding(top = 20.dp)) {
        Row(Modifier.padding(horizontal = G.gutter), verticalAlignment = Alignment.Bottom) {
            T(title, Type.title)
            Gap(w = 8.dp)
            T("${items.size}", Type.meta, Modifier.padding(bottom = 1.dp), color = G.muted)
        }
        Spacer(Modifier.height(8.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
            items(items, key = key) { tile(it) }
            if (onAll != null && allLabel != null) item(key = "all:$title") { AllTile(allLabel, Modifier.size(allSize.first, allSize.second), onAll) }
        }
    }
}

/** The last tile of a strip: the whole page. */
@Composable
fun AllTile(label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.clip(tileShape).background(G.surface).tap(label, null, onClick)) {
        Column(Modifier.align(Alignment.BottomStart).padding(start = 11.dp, end = 10.dp, bottom = 8.dp)) {
            Icon(Icons.Filled.GridView, null, Modifier.size(18.dp), tint = G.ink)
            Gap(h = 4.dp)
            T(label, Type.marquee, size = 20.sp, maxLines = 1)
        }
    }
}

/** Doors as a strip: each wears the picture of its best title under its own colour. */
@Composable
fun DoorStrip(title: String, doors: List<Door>, word: String, onOpen: (Door) -> Unit) =
    TileStrip(title, doors, { it.key }) { d -> DoorTile(d, word, Modifier.size(140.dp, 74.dp)) { onOpen(d) } }

@Composable
fun DoorTile(d: Door, word: String, modifier: Modifier, onClick: () -> Unit) {
    val env = LocalEnv.current
    val colour = Color(d.tint)
    Box(modifier.clip(tileShape).tap("${d.name}, $word", null, onClick)) {
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(colour.copy(alpha = 0.95f).compositeOver(Color.Black), colour.copy(alpha = 0.45f).compositeOver(Color.Black)))))
        if (d.art != null) {
            Art(env.catalog.imageUrl(d.art) ?: d.art, d.name, Modifier.fillMaxSize(), placeholder = Color.Transparent)
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(colour.copy(alpha = 0.55f), Color.Black.copy(alpha = 0.72f)))))
        }
        T(d.name, Type.marquee, Modifier.align(Alignment.BottomStart).padding(start = 10.dp, end = 8.dp, bottom = 6.dp), color = Color.White, size = 21.sp, maxLines = 2, shadow = true)
    }
}

/** Networks or studios as a strip of logo tiles, biggest first. */
@Composable
fun MakerStrip(title: String, tiles: List<NetworkTile>, onAll: () -> Unit, onOpen: (NetworkTile) -> Unit) {
    val top = remember(tiles) { topTiles(tiles) }
    TileStrip(title, top, { it.name }, "All ${title.lowercase()}", onAll = onAll) { t -> NetworkCard(t, Modifier.size(160.dp, 90.dp)) { onOpen(t) } }
}

/** One network or studio: its colour, its logo or its name, and how many titles it has here. */
@Composable
fun NetworkCard(tile: NetworkTile, modifier: Modifier, onClick: () -> Unit) =
    BrandCard(tile.name, tile.tint, tile.holds(), if (tile.studio) Icons.Filled.Movie else if (tile.shelf == NetworkShelf.Streaming) Icons.Filled.PlayArrow else Icons.Filled.Tv,
        modifier, if (tile.count == null) tile.name else "${tile.name}, ${tile.holds()}", tile.count?.toString(), onClick)

/**
 * A maker's tile: its colour, its logo in white with its name in small type under it, or, with no
 * logo or one that fails to load, its name in the marquee face over [caption]. The demo has no logos.
 */
@Composable
fun BrandCard(name: String, tint: Long, caption: String, icon: ImageVector, modifier: Modifier, spoken: String = name, tally: String? = null, onClick: () -> Unit) {
    val env = LocalEnv.current
    val colour = Color(tint)
    val logo = remember(name, env.demo) { if (env.demo) null else BrandArt.logo(name) }
    var failed by remember(logo) { mutableStateOf(false) }
    val typed = logo == null || failed
    Box(modifier.clip(tileShape).tap(spoken, null, onClick)) {
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(colour.copy(alpha = 0.95f).compositeOver(Color.White.copy(alpha = 0.08f).compositeOver(Color.Black)), colour.copy(alpha = 0.45f).compositeOver(Color.Black)))))
        if (typed) Icon(icon, null, Modifier.align(Alignment.TopEnd).offset(x = 10.dp, y = (-8).dp).size(54.dp), tint = Color.White.copy(alpha = 0.09f))
        if (logo != null && !failed) {
            AsyncImage(logo, null, Modifier.fillMaxSize().padding(start = 22.dp, end = 22.dp, top = 11.dp, bottom = 28.dp), contentScale = ContentScale.Fit,
                onError = { failed = true })
        }
        if (typed) Column(Modifier.align(Alignment.BottomStart).padding(start = 10.dp, end = 8.dp, bottom = 7.dp)) {
            T(name, Type.marquee, color = Color.White, size = 20.sp, maxLines = 2, shadow = true)
            if (caption.isNotBlank()) T(caption, Type.caption, color = Color(0xD9FFFFFF), maxLines = 1)
        } else Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 10.dp, end = 8.dp, bottom = 7.dp), verticalAlignment = Alignment.Bottom) {
            T(name, Type.caption, Modifier.weight(1f), color = Color.White, maxLines = 1)
            if (tally != null) { Gap(w = 6.dp); T(tally, Type.caption, color = Color(0xB3FFFFFF), maxLines = 1) }
        }
    }
}

/** Sagas or directors as a strip of road cards. */
@Composable
fun SagaStrip(title: String, roads: List<SagaRoad>, onAll: () -> Unit, onOpen: (SagaRoad) -> Unit) =
    TileStrip(title, roads.take(18), { it.saga.id }, "All ${title.lowercase()}", 150.dp to 112.dp, onAll) { r -> SagaCard(r, Modifier.width(300.dp)) { onOpen(r) } }

/**
 * A road as a card: a fan of its posters with the next stop in front, its name in its own
 * colour, how far along the profile is, and what comes next.
 */
@Composable
fun SagaCard(r: SagaRoad, modifier: Modifier = Modifier.fillMaxWidth(), onClick: () -> Unit) {
    val env = LocalEnv.current
    val tint = Color(r.saga.accent)
    val owned = r.stops.filter { it.owned }
    val fan = (listOfNotNull(r.next) + owned).distinctBy { it.item!!.id }.take(3)
    val countdown = remember(r.saga.id) { finaleLine(r.saga, app.aurora.silo.today()) }
    Box(modifier.height(112.dp).clip(tileShape).tap("${r.saga.name}. ${roadLine(r)}. ${roadNext(r)}", null, onClick)) {
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(tint.copy(alpha = 0.3f).compositeOver(G.surface), G.surface))))
        Row(Modifier.fillMaxSize().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(56.dp + 22.dp * (fan.size - 1).coerceAtLeast(0)).fillMaxHeight()) {
                fan.reversed().forEachIndexed { i, s ->
                    val at = fan.size - 1 - i
                    val item = s.item!!
                    Art(env.catalog.imageUrl(item.posterUrl ?: item.seriesPosterUrl), item.title,
                        Modifier.align(Alignment.CenterStart).offset(x = 22.dp * at).size(56.dp, 84.dp).clip(RoundedCornerShape(4.dp)))
                }
            }
            Gap(w = 12.dp)
            Column(Modifier.weight(1f)) {
                T(r.saga.name, Type.marquee, color = tint.copy(alpha = 0.55f).compositeOver(Color.White), size = 21.sp, maxLines = 1)
                T(roadLine(r), Type.caption, color = G.inkDim, maxLines = 1)
                Gap(h = 6.dp)
                ProgressLine(r.progress, Modifier.fillMaxWidth(0.9f), height = 4.dp)
                Gap(h = 6.dp)
                T(roadNext(r), Type.caption, color = G.muted, maxLines = 1)
                if (countdown != null) T(countdown, Type.caption, color = tint.copy(alpha = 0.6f).compositeOver(Color.White), maxLines = 1)
            }
        }
        if (r.complete) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(20.dp).background(tint, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Check, null, Modifier.size(12.dp), tint = Color.Black)
        }
    }
}

/** A shelf heading with its count. */
@Composable
fun ShelfHeading(title: String, size: Int, modifier: Modifier = Modifier) {
    Row(modifier.padding(top = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
        T(title, Type.title)
        Gap(w = 8.dp)
        T("$size", Type.meta, Modifier.padding(bottom = 1.dp), color = G.muted)
    }
}
