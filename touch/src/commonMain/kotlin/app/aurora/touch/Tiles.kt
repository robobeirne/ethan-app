package app.aurora.touch

import app.aurora.touch.design.clickable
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
import androidx.compose.foundation.border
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
fun <T> TileStrip(title: String, items: List<T>, key: (T) -> Any, allLabel: String? = null, allSize: Pair<Dp, Dp> = 160.dp * grown() to 90.dp * grown(), onAll: (() -> Unit)? = null, /** Words at the end of the name's line, and where they lead. */ end: Pair<String, () -> Unit>? = null, tile: @Composable (T) -> Unit) {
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
        val roomy = app.aurora.touch.design.LocalRoomy.current
        LazyRow(contentPadding = PaddingValues(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
            // One tile alone on a phone takes the whole line: half a line with nothing in it looks like a fault.
            if (items.size == 1 && onAll == null && !roomy) item(key = key(items[0])) { Box(Modifier.fillParentMaxWidth(), propagateMinConstraints = true) { tile(items[0]) } }
            else items(items, key = key) { tile(it) }
            if (onAll != null && allLabel != null) item(key = "all:$title") { AllTile(allLabel, Modifier.size(allSize.first, allSize.second), onAll) }
        }
    }
}

/** How much a tile grows with the letters in use: a name of two lines stands in it whole. */
@Composable
internal fun grown(): Float = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 1.5f)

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
    TileStrip(title, doors, { it.key }) { d -> DoorTile(d, word, Modifier.size(doorWide(172.dp * grown(), doors.size), 84.dp * grown())) { onOpen(d) } }

/** A door's width: where the row goes on, its last door in sight shows four tenths of itself, enough to read as a door and to put a finger on. */
@Composable
private fun doorWide(door: Dp, count: Int): Dp {
    val room = (windowWide() - app.aurora.touch.design.LocalRail.current).dp - G.gutter * 2
    return if ((door + G.cardGap) * count - G.cardGap <= room) door else cutCard(door, room, G.cardGap, G.gutter)
}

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

/** How large a maker's tile is: a card as wide as a film's picture is, larger where the letters are, so a name of two words keeps to one line inside its frame. */
@Composable
internal fun makerSize(): Pair<Dp, Dp> = (if (app.aurora.touch.design.LocalRoomy.current) 192.dp to 108.dp else 160.dp to 90.dp).let { (w, h) -> w * grown() to h * grown() }

/** Networks or studios as a strip of logo tiles, biggest first. */
@Composable
fun MakerStrip(title: String, tiles: List<NetworkTile>, onAll: () -> Unit, onOpen: (NetworkTile) -> Unit) {
    val top = remember(tiles) { topTiles(tiles) }
    val (across, high) = makerSize()
    TileStrip(title, top, { it.name }, "All ${title.lowercase()}", across to high, onAll = onAll) { t -> NetworkCard(t, Modifier.size(across, high)) { onOpen(t) } }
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
    val logo = remember(name, env.demo) { if (env.demo && BrandArt.standIn == null) null else BrandArt.logo(name) }
    var failed by remember(logo) { mutableStateOf(false) }
    val typed = logo == null || failed
    Box(modifier.clip(tileShape).tap(spoken, null, onClick)) {
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(colour.copy(alpha = 0.95f).compositeOver(Color.White.copy(alpha = 0.08f).compositeOver(Color.Black)), colour.copy(alpha = 0.45f).compositeOver(Color.Black)))))
        if (still != null) {
            app.aurora.touch.design.HeroArt(env.catalog.imageUrl(still), "", Modifier.fillMaxSize(), androidx.compose.ui.geometry.Rect(0.4f, 0.2f, 0.9f, 0.6f), app.aurora.touch.design.Melt(), grey = G.mono)
            // Only a breath of it: a maker's tile is its card, as it stands before a film, and no scene from one.
            val deep = lerp(Color.Black, colour, 0.42f)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to deep.copy(alpha = 0.72f), 1f to deep.copy(alpha = 0.94f))))
        }
        if (logo != null && !failed) {
            AsyncImage(logo, null, Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 24.dp), contentScale = ContentScale.Fit,
                onError = { failed = true })
        }
        // The card's own line, a step inside its edge.
        Box(Modifier.fillMaxSize().padding(4.dp).border(1.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(G.rSmall)))
        if (typed) Column(Modifier.align(Alignment.Center).padding(horizontal = 8.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            T(name, Type.tile, color = Color.White, maxLines = 2, shadow = true, align = androidx.compose.ui.text.style.TextAlign.Center)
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
    TileStrip(title, roads.take(18), { it.saga.id }, "All ${title.lowercase()}", 150.dp to roadHigh(), onAll) { r -> SagaCard(r, Modifier.width(300.dp)) { onOpen(r) } }

/** How high a road's card stands: its three lines of words and its progress, at the size of letters in use. */
@Composable
internal fun roadHigh(): Dp = 144.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 1.8f)

/**
 * A road as a card: one wide picture of its next stop at the right, which runs into the road's own
 * ground at the left, where its name, how far along the profile is and what comes next stand in ink.
 * The colour is in the ground alone, so every name on the page is of one ink.
 */
@Composable
fun SagaCard(r: SagaRoad, modifier: Modifier = Modifier.fillMaxWidth(), tall: Boolean = false, high: Dp = roadHigh(), onClick: () -> Unit) {
    val env = LocalEnv.current
    val tint = Color(r.saga.accent)
    val countdown = remember(r.saga.id) { finaleLine(r.saga, app.aurora.silo.today()) }
    val lift = rememberLift()
    if (tall) { TallSaga(r, tint, countdown, lift, modifier, onClick); return }
    val item = (r.next ?: r.stops.firstOrNull { it.owned })?.item
    val plate = G.wash(tint, 0.26f)
    Box(modifier.height(high).lifts(lift).clip(tileShape).background(plate).tap("${r.saga.name}. ${roadLine(r)}. ${roadNext(r)}", null, onClick)) {
        if (item != null) Lifted(lift, Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.68f), androidx.compose.ui.graphics.RectangleShape) {
            app.aurora.touch.design.HeroArt(env.catalog.imageUrl((item.seriesBackdropUrl.takeIf { item.isEpisode } ?: item.backdropUrl)?.takeIf { it.isNotBlank() } ?: item.posterUrl), item.title, Modifier.fillMaxSize(),
                androidx.compose.ui.geometry.Rect(0.52f, 0.16f, 0.94f, 0.8f), app.aurora.touch.design.Melt(), grey = G.mono)
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to plate, 0.26f to plate.copy(alpha = 0.86f), 0.62f to plate.copy(alpha = 0.12f), 1f to plate.copy(alpha = 0f))))
        }
        // The foot is the road's ground again: the progress lies on it from edge to edge.
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.62f to plate.copy(alpha = 0f), 1f to plate.copy(alpha = 0.92f))))
        Column(Modifier.fillMaxHeight().fillMaxWidth(0.62f).padding(start = 16.dp, top = 12.dp, bottom = 32.dp), verticalArrangement = Arrangement.Center) {
            T(r.saga.name, Type.tile, maxLines = 2)
            Gap(h = 4.dp)
            T(roadLine(r), Type.caption, color = G.inkDim, maxLines = 2)
            // One line of news: the film still to come, else where to go on.
            T(countdown ?: roadNext(r), Type.caption, color = G.ink, maxLines = 2)
        }
        ProgressLine(r.progress, Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = 16.dp).fillMaxWidth(), onArt = false)
        if (r.complete) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(24.dp).background(G.ink, androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.check, null, Modifier.size(16.dp), tint = G.ground)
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
            T(r.saga.name, Type.tile, Modifier.weight(1f), maxLines = 1)
            if (r.complete) Icon(Icons.check, null, Modifier.size(20.dp), tint = G.ink)
        }
        T(roadLine(r), Type.caption, color = G.inkDim, maxLines = 1)
        Gap(h = 12.dp)
        ProgressLine(r.progress, Modifier.fillMaxWidth(), onArt = false)
        Gap(h = 8.dp)
        T(countdown ?: roadNext(r), Type.caption, color = if (countdown != null) G.ink else G.inkDim, maxLines = 2, minLines = 2)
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
