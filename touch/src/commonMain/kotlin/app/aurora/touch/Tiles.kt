package app.aurora.touch

import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.heightIn
import app.aurora.touch.design.Lifted
import app.aurora.touch.design.lifts
import app.aurora.touch.design.rememberLift
import app.aurora.touch.design.Icons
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

internal val tileShape: RoundedCornerShape
    @Composable get() = RoundedCornerShape(G.rCard)

/** A strip of tiles under a heading with its count, as the TV draws its strips. */
@Composable
fun <T> TileStrip(title: String, items: List<T>, key: (T) -> Any, allLabel: String? = null, allSize: Pair<Dp, Dp> = 160.dp to 90.dp, onAll: (() -> Unit)? = null, /** Words at the end of the name's line, and where they lead. */ end: Pair<String, () -> Unit>? = null, tile: @Composable (T) -> Unit) {
    Column(Modifier.padding(top = 24.dp)) {
        Row(Modifier.padding(horizontal = G.gutter), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f)) {
                T(title, Type.lead, Modifier.weight(1f, fill = false).alignByBaseline().semantics { heading() })
                Gap(w = 8.dp)
                T("${items.size}", Type.meta, Modifier.alignByBaseline(), color = G.muted)
            }
            if (end != null) Row(Modifier.heightIn(min = 48.dp).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = end.second).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                T(end.first, Type.label, color = G.ink, weight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1)
                Icon(Icons.chevronRight, null, Modifier.size(18.dp), tint = G.ink)
            }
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
        Column(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 8.dp, bottom = 8.dp)) {
            Icon(Icons.grid, null, Modifier.size(18.dp), tint = G.ink)
            Gap(h = 4.dp)
            T(label, Type.tile, maxLines = 1)
        }
    }
}

/** Doors as a strip: each wears the picture of its best title under its own colour. */
@Composable
fun DoorStrip(title: String, doors: List<Door>, word: String, onOpen: (Door) -> Unit) =
    TileStrip(title, doors, { it.key }) { d -> DoorTile(d, word, Modifier.size(172.dp, 84.dp)) { onOpen(d) } }

/** A door: its word on a clear plate of colour at the left, its picture whole at the right, one running into the other. */
@Composable
fun DoorTile(d: Door, word: String, modifier: Modifier, onClick: () -> Unit) {
    val env = LocalEnv.current
    // In a look with colours of its own each kind takes one of them, so neighbours differ. On paper the plate is a pale wash and the word is ink.
    val url = env.catalog.imageUrl(d.art) ?: d.art
    val light = G.light
    val tint = G.kind(Color(d.tint))
    val plate = if (light) lerp(G.surface, tint, 0.24f) else lerp(Color.Black, tint, if (G.ranged) 0.66f else 0.42f)
    // Plate, picture and shade are one layer before the corners are cut: cut one by one, the picture's dark edge shows under a pale plate.
    Box(modifier.clip(tileShape).graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.background(plate).tap("${d.name}, $word", null, onClick)) {
        if (d.art != null) Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.66f)) {
            Art(url, d.name, Modifier.fillMaxSize(), placeholder = Color.Transparent)
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to plate, 0.5f to plate.copy(alpha = 0.35f), 1f to plate.copy(alpha = 0f))))
        }
        // The word never lies on the bright part of the picture.
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient((if (light) 0.42f else 0.35f) to plate.copy(alpha = 0f), (if (light) 0.72f else 1f) to plate.copy(alpha = if (light) 0.92f else 0.8f), 1f to plate.copy(alpha = if (light) 1f else 0.8f))))
        T(d.name, Type.tile, Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp), color = if (light) G.ink else Color.White, maxLines = 2, shadow = !light)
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
    BrandCard(tile.name, tile.tint, tile.holds(), modifier, if (tile.count == null) tile.name else "${tile.name}, ${tile.holds()}", tile.count?.toString(), rememberStill(tile), onClick)

/**
 * A maker's tile: its colour, its logo in white with its name in small type under it, or, with no
 * logo or one that fails to load, its name in the marquee face over [caption]. The demo has no logos.
 * [still] is a picture from one of its titles: it stands dark behind all of that, with the maker's colour as a light on it.
 */
@Composable
fun BrandCard(name: String, tint: Long, caption: String, modifier: Modifier, spoken: String = name, tally: String? = null, still: String? = null, onClick: () -> Unit) {
    val env = LocalEnv.current
    val colour = G.tone(Color(tint))
    val logo = remember(name, env.demo) { if (env.demo) null else BrandArt.logo(name) }
    var failed by remember(logo) { mutableStateOf(false) }
    val typed = logo == null || failed
    Box(modifier.clip(tileShape).tap(spoken, null, onClick)) {
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(colour.copy(alpha = 0.95f).compositeOver(Color.White.copy(alpha = 0.08f).compositeOver(Color.Black)), colour.copy(alpha = 0.45f).compositeOver(Color.Black)))))
        if (still != null) {
            app.aurora.touch.design.HeroArt(env.catalog.imageUrl(still), "", Modifier.fillMaxSize(), androidx.compose.ui.geometry.Rect(0.4f, 0.2f, 0.9f, 0.6f), app.aurora.touch.design.Melt(), grey = G.mono)
            val deep = lerp(Color.Black, colour, 0.30f)
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(deep.copy(alpha = if (logo != null && !failed) 0.62f else 0.28f), deep.copy(alpha = 0.55f)))))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.2f to Color.Transparent, 1f to deep.copy(alpha = 0.94f))))
        }
        if (logo != null && !failed) {
            AsyncImage(logo, null, Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 24.dp), contentScale = ContentScale.Fit,
                onError = { failed = true })
        }
        if (typed) Column(Modifier.align(Alignment.BottomStart).padding(start = 8.dp, end = 8.dp, bottom = 8.dp)) {
            T(name, Type.tile, color = Color.White, maxLines = 2, shadow = true)
            if (caption.isNotBlank()) T(caption, Type.caption, color = Color(0xD9FFFFFF), maxLines = 1)
        } else Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
            T(name, Type.caption, Modifier.weight(1f), color = Color.White, maxLines = 1)
            if (tally != null) { Gap(w = 8.dp); T(tally, Type.caption, color = Color(0xB3FFFFFF), maxLines = 1) }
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
fun SagaCard(r: SagaRoad, modifier: Modifier = Modifier.fillMaxWidth(), tall: Boolean = false, onClick: () -> Unit) {
    val env = LocalEnv.current
    val tint = Color(r.saga.accent)
    val owned = r.stops.filter { it.owned }
    val fan = (listOfNotNull(r.next) + owned).distinctBy { it.item!!.id }.take(3)
    val countdown = remember(r.saga.id) { finaleLine(r.saga, app.aurora.silo.today()) }
    val lift = rememberLift()
    if (tall) { TallSaga(r, tint, countdown, lift, modifier, onClick); return }
    Box(modifier.heightIn(min = 112.dp).height(androidx.compose.foundation.layout.IntrinsicSize.Min).lifts(lift).clip(tileShape).tap("${r.saga.name}. ${roadLine(r)}. ${roadNext(r)}", null, onClick)) {
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(G.wash(tint, 0.3f), G.surface))))
        Row(Modifier.fillMaxSize().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Lifted(lift, Modifier.width(56.dp + 22.dp * (fan.size - 1).coerceAtLeast(0)).height(96.dp), RoundedCornerShape(G.rSmall)) {
                fan.reversed().forEachIndexed { i, s ->
                    val at = fan.size - 1 - i
                    val item = s.item!!
                    // What shows behind the front poster is a strip of a picture without lettering: a poster there would show half a name.
                    Art(env.catalog.imageUrl(if (at == 0) item.posterUrl ?: item.seriesPosterUrl else item.backdropUrl ?: item.seriesBackdropUrl ?: item.posterUrl), item.title,
                        Modifier.align(Alignment.CenterStart).offset(x = 22.dp * at).size(56.dp, 84.dp).clip(RoundedCornerShape(G.rSmall)))
                }
            }
            Gap(w = 12.dp)
            Column(Modifier.weight(1f)) {
                T(r.saga.name, Type.tile, color = G.lit(tint), maxLines = 1)
                T(roadLine(r), Type.caption, color = G.inkDim, maxLines = 2)
                Gap(h = 8.dp)
                ProgressLine(r.progress, Modifier.fillMaxWidth(0.9f), onArt = false)
                Gap(h = 8.dp)
                // One line of news: the film still to come, else where to go on.
                T(countdown ?: roadNext(r), Type.caption, color = if (countdown != null) G.lit(tint) else G.muted, maxLines = 2)
            }
        }
        if (r.complete) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(20.dp).background(tint, androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.check, null, Modifier.size(12.dp), tint = Color.Black)
        }
    }
}

/** The same road on a wide page: its posters stand side by side over the words, each one whole until the row is full. */
@Composable
private fun TallSaga(r: SagaRoad, tint: Color, countdown: String?, lift: app.aurora.touch.design.Lift, modifier: Modifier, onClick: () -> Unit) {
    val env = LocalEnv.current
    val owned = (listOfNotNull(r.next) + r.stops.filter { it.owned }).distinctBy { it.item!!.id }.take(3)
    Column(modifier.lifts(lift).clip(tileShape).background(Brush.verticalGradient(listOf(G.wash(tint, 0.34f), G.surface))).tap("${r.saga.name}. ${roadLine(r)}. ${roadNext(r)}", null, onClick).padding(12.dp)) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            val gap = 8.dp
            // Three posters fill the width, each one whole: a poster half behind another shows half a name.
            val w = (maxWidth - gap * 2) / 3
            val step = w + gap
            Lifted(lift, Modifier.fillMaxWidth().height(w * 1.5f), RoundedCornerShape(G.rSmall)) {
                owned.withIndex().reversed().forEach { (i, s) ->
                    val item = s.item!!
                    Art(env.catalog.imageUrl(item.posterUrl ?: item.seriesPosterUrl), item.title, Modifier.offset(x = step * i).size(w, w * 1.5f).clip(RoundedCornerShape(G.rSmall)))
                }
            }
        }
        Gap(h = 12.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            T(r.saga.name, Type.tile, Modifier.weight(1f), color = G.lit(tint), maxLines = 1)
            if (r.complete) Icon(Icons.check, null, Modifier.size(20.dp), tint = G.lit(tint))
        }
        T(roadLine(r), Type.caption, color = G.inkDim, maxLines = 1)
        Gap(h = 12.dp)
        ProgressLine(r.progress, Modifier.fillMaxWidth(), onArt = false)
        Gap(h = 8.dp)
        T(countdown ?: roadNext(r), Type.caption, color = if (countdown != null) G.lit(tint) else G.muted, maxLines = 2, minLines = 2)
    }
}

/** A shelf heading with its count. */
@Composable
fun ShelfHeading(title: String, size: Int, modifier: Modifier = Modifier) {
    Row(modifier.padding(top = 16.dp, bottom = 8.dp)) {
        T(title, Type.lead, Modifier.alignByBaseline().semantics { heading() })
        Gap(w = 8.dp)
        T("$size", Type.meta, Modifier.alignByBaseline(), color = G.muted)
    }
}
