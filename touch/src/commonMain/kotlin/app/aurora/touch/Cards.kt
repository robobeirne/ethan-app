package app.aurora.touch

import app.aurora.touch.design.Icons
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.clearAndSetSemantics
import app.aurora.touch.design.Bones
import app.aurora.touch.design.Lifted
import app.aurora.touch.design.Scenelet
import app.aurora.touch.design.Skeleton
import app.aurora.touch.design.ink
import app.aurora.touch.design.lifts
import app.aurora.touch.design.rememberLift
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.Catalog
import app.aurora.silo.Item
import app.aurora.silo.cardScore
import app.aurora.touch.design.CalloutStrip
import app.aurora.touch.design.G
import app.aurora.touch.design.LocalRail
import app.aurora.touch.design.LeftMark
import app.aurora.touch.design.LocalCardScore
import app.aurora.touch.design.LocalFaces
import app.aurora.touch.design.LocalTopTen
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.ProgressLine
import app.aurora.touch.design.RowHead
import app.aurora.touch.design.ScoreMark
import app.aurora.touch.design.T
import app.aurora.touch.design.Tick
import app.aurora.touch.design.TopTenMark
import app.aurora.touch.design.Type
import app.aurora.touch.design.calloutOf
import app.aurora.touch.design.spokenTitle
import app.aurora.touch.design.tap

private val cardShape: RoundedCornerShape
    @Composable get() = RoundedCornerShape(G.rCard)

/** True where a card carries its three dots: the grids whose own actions live in the menu alone. */
val LocalDots = androidx.compose.runtime.compositionLocalOf { false }

/** The one line under a poster. Its picture says the name already, so the line gives the facts to choose by; a poster without a picture gives its name. */
internal fun posterLine(item: Item): String {
    if (item.posterUrl == null && item.seriesPosterUrl == null) return item.title
    val year = item.year ?: item.releaseDate?.take(4)?.toIntOrNull() ?: item.firstAirDate?.take(4)?.toIntOrNull()
    val long = if (item.isSeries && item.seasonCount != null) (if (item.seasonCount == 1) "1 season" else "${item.seasonCount} seasons") else app.aurora.touch.design.runtimeShort(item.totalSeconds)
    return listOfNotNull(year?.toString(), long.ifBlank { null }).joinToString(" · ").ifBlank { item.title }
}

/**
 * A 2:3 poster as the TV draws it: one mark at the top (what is new, Top 10, a tick or the
 * unwatched count), its score at the foot and progress inside the frame. The picture bears the
 * name, so [line] under it is a fact. The picture lifts off to become the page it opens.
 */
@Composable
fun PosterCard(item: Item, catalog: Catalog, modifier: Modifier = Modifier, onHold: (() -> Unit)? = null, named: Boolean = true, small: Boolean = false, line: String? = null, plays: Boolean = false, onTap: () -> Unit) {
    val rank = LocalTopTen.current[item.detailTarget]
    val resume = LocalResumeRow.current
    val lift = rememberLift(item)
    val menu = onHold ?: { CardMenu.open(item, resume) }
    // A hold opens the card's menu, on every card in the app.
    Column(modifier.lifts(lift).tap(spokenTitle(item, rank), menu, if (plays) "Play" else "Open", onTap)) {
        Box {
            Lifted(lift, Modifier.fillMaxWidth().aspectRatio(2f / 3f), cardShape) {
                Art(catalog.imageUrl(item.posterUrl ?: item.seriesPosterUrl), item.title, Modifier.fillMaxSize().ink(lift), grey = false)
                item.cardScore(LocalCardScore.current)?.let { ScoreMark(it, Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = if (Changed.progress(item) != null) 20.dp else 8.dp)) }
                // For a child nothing is news: the picture alone. Beside the dots there is no room for words.
                val callout = calloutOf(item).takeUnless { KidsMode.on || LocalDots.current }
                // One mark a card: what is new says more than what is left.
                if (callout != null) CalloutStrip(callout, Modifier.align(Alignment.TopStart), brief = small)
                else if (rank != null && rank <= 3 && Changed.progress(item) == null) TopTenMark(Modifier.align(Alignment.TopStart))
                else if (Changed.played(item)) Tick(Modifier.align(Alignment.TopStart))
                else Changed.left(item)?.let { LeftMark(it, Modifier.align(Alignment.TopStart)) }
                Changed.progress(item)?.let { ProgressLine(it, Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(8.dp)) }
                if (plays) app.aurora.touch.design.PlaysMark(Modifier.align(Alignment.Center))
            }
            if (LocalDots.current) MoreDots("Options for ${item.title}", Modifier.align(Alignment.TopEnd), menu)
        }
        // Nor are the year and the minutes a child's to read.
        if (named && (line != null || !KidsMode.on)) T(line ?: posterLine(item), Type.caption, Modifier.padding(top = 8.dp), color = G.inkDim, maxLines = 2)
    }
}

/**
 * Landscape box art, the TV's main card: backdrop, the title's logo over it, a callout strip
 * along the top, a Top 10 mark and progress inside the frame. With [still], an episode's own
 * picture and no logo. [plays]: a tap plays at once, and a screen reader says so.
 */
@Composable
fun TitleCard(item: Item, catalog: Catalog, modifier: Modifier = Modifier, onHold: (() -> Unit)? = null, still: Boolean = false, plays: Boolean = false, onTap: () -> Unit) {
    val rank = LocalTopTen.current[item.detailTarget]
    val img = when {
        still -> item.stillUrl ?: item.backdropUrl
        item.isEpisode -> item.seriesBackdropUrl ?: item.backdropUrl
        else -> item.backdropUrl ?: item.posterUrl
    }
    val name = if (item.isEpisode && !still) item.seriesTitle ?: item.title else item.title
    val resume = LocalResumeRow.current
    val menu = { CardMenu.open(item, resume) }
    val lift = rememberLift(item)
    // Paper keeps its light: there a card's foot is a thin shade, on a dark page a deep one.
    val foot = G.artShade.copy(alpha = if (G.light) 0.62f else 0.78f)
    Box(modifier.lifts(lift).aspectRatio(16f / 9f).tap(spokenTitle(item, rank), onHold ?: menu, does = if (plays) "Play" else "Open", onTap = onTap)) { Lifted(lift, Modifier.fillMaxSize(), cardShape) {
        Art(catalog.imageUrl(img), name, Modifier.fillMaxSize().ink(lift), grey = false)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient((if (G.light) 0.56f else 0.42f) to Color.Transparent, 1f to foot)))
        if (plays) app.aurora.touch.design.PlaysMark(Modifier.align(Alignment.Center))
        val bottom = if (Changed.progress(item) != null) 20.dp else 10.dp
        val logo = item.logoUrl?.takeIf { Roaming.titleArt }
        if (logo != null && !still) {
            Art(catalog.imageUrl(logo), name, Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = bottom).fillMaxWidth(0.58f).fillMaxHeight(0.3f),
                scale = ContentScale.Fit, alignment = Alignment.BottomStart, placeholder = Color.Transparent, logo = true)
        } else if (name.isNotBlank()) {
            T(name, Type.title, Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = bottom), color = G.onArt, maxLines = 2, shadow = true)
        }
        if (item.isEpisode && !still) item.episodeLabel?.let {
            T(it, Type.caption, Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = bottom), color = G.onArt, shadow = true)
        }
        item.cardScore(LocalCardScore.current)?.let { ScoreMark(it, Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = bottom)) }
        val callout = calloutOf(item).takeIf { Changed.progress(item) == null && !LocalDots.current }
        // A card in Continue Watching wears its menu, for a hold is found by few.
        if (resume || LocalDots.current) MoreDots("Options for $name", Modifier.align(Alignment.TopEnd), menu)
        if (resume) {}
        else if (callout != null) CalloutStrip(callout, Modifier.align(Alignment.TopStart))
        else if (rank != null && rank <= 3 && Changed.progress(item) == null) TopTenMark(Modifier.align(Alignment.TopStart))
        else if (Changed.played(item) && !item.isSeries) Tick(Modifier.align(Alignment.TopStart))
        else Changed.left(item)?.let { LeftMark(it, Modifier.align(Alignment.TopStart)) }
        Changed.progress(item)?.let { ProgressLine(it, Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) }
    } }
}

/** The old name for a wide card: an episode's still, or the title's backdrop. */
@Composable
fun WideCard(item: Item, catalog: Catalog, modifier: Modifier = Modifier, onHold: (() -> Unit)? = null, onTap: () -> Unit) =
    TitleCard(item, catalog, modifier, onHold, still = item.isEpisode && item.seriesTitle == null, onTap = onTap)

/** A Top 10 entry: a tall solid numeral, read at a glance, with the poster just over its edge. */
@Composable
fun TopTenCard(rank: Int, item: Item, catalog: Catalog, posterWidth: Dp, onHold: (() -> Unit)? = null, onTap: () -> Unit) {
    val height = posterWidth * 1.5f
    val size = (height.value * 0.98f).sp
    // The numeral is measured in its own letters: a tenth and no more of it goes under the poster.
    val style = TextStyle(fontFamily = Type.display.fontFamily, fontWeight = Type.display.fontWeight, fontStyle = Type.display.fontStyle, fontSize = size, lineHeight = size, letterSpacing = (-size.value * 0.05f).sp)
    val measure = androidx.compose.ui.text.rememberTextMeasurer()
    val still = androidx.compose.ui.platform.LocalDensity.current
    // A number is a picture here: it keeps its size when the text grows.
    val plain = androidx.compose.ui.unit.Density(still.density, 1f)
    val wide = androidx.compose.runtime.remember(rank, style) { with(plain) { measure.measure(rank.toString(), style, density = plain).size.width.toDp() } }
    Box(Modifier.width(wide * 0.92f + posterWidth).height(height)) {
        CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides plain) {
            BasicText(rank.toString(), Modifier.align(Alignment.BottomStart).offset(y = height * 0.13f).clearAndSetSemantics {}, style = style.copy(brush = Brush.verticalGradient(listOf(G.ink, G.ink.copy(alpha = 0.62f)))), softWrap = false)
        }
        CompositionLocalProvider(LocalTopTen provides emptyMap()) {
            PosterCard(item, catalog, Modifier.align(Alignment.BottomEnd).width(posterWidth), onHold, named = false, onTap = onTap)
        }
    }
}

/** How a row draws its titles. */
enum class RowKind { Wide, Posters, TopTen, Episodes }

/** On a wide page two or three cards alone leave most of the row black: they then grow, up to four tenths, to take more of it. */
internal fun roomyCard(card: Dp, count: Int, room: Dp, gap: Dp): Dp =
    if (room < 560.dp || count == 0) card else ((room - gap * (count - 1)) / count).coerceIn(card, card * 1.4f)

/** A titled row which scrolls sideways. */
@Composable
fun ShelfRow(
    title: String, items: List<Item>, catalog: Catalog, wide: Boolean, cardWidth: Dp,
    onSeeAll: (() -> Unit)? = null, onHold: ((Item) -> Unit)? = null, kind: RowKind = if (wide) RowKind.Wide else RowKind.Posters,
    /** The width of the part of the page this row has, where two rows share a line: two cards then fill it. */
    half: Dp? = null, onTap: (Item) -> Unit,
) {
    val resume = LocalResumeRow.current
    val items = Changed.left(items, resume)
    if (items.isEmpty()) return
    val room = (windowWide() - LocalRail.current).dp - G.gutter * 2
    val cardWidth = cardWidth * G.grown
    val wideCard = if (half != null) (half - G.gutter * 2 - G.cardGap) / 2 else roomyCard(cardWidth * 1.86f, items.size, room, G.cardGap)
    Column(Modifier.padding(top = 24.dp)) {
        RowHead(title, onSeeAll = onSeeAll)
        Spacer(Modifier.height(10.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(if (kind == RowKind.TopTen) 16.dp else G.cardGap)) {
            itemsIndexed(items, key = { _, it -> it.id }) { i, item ->
                val hold = onHold?.let { h -> { h(item) } }
                when (kind) {
                    RowKind.Wide -> TitleCard(item, catalog, Modifier.animateItem().width(wideCard), hold, plays = resume) { onTap(item) }
                    RowKind.Episodes -> TitleCard(item, catalog, Modifier.width(wideCard), hold, still = true) { onTap(item) }
                    RowKind.TopTen -> TopTenCard(i + 1, item, catalog, cardWidth, hold) { onTap(item) }
                    RowKind.Posters -> PosterCard(item, catalog, Modifier.width(cardWidth), hold) { onTap(item) }
                }
            }
        }
    }
}

/** The shapes of what is on its way. */
@Composable
fun Waiting(modifier: Modifier = Modifier, bones: Bones = Bones.Shelves) = Skeleton(bones, modifier)

/**
 * What went wrong, in one line, and what to do about it in the next. A server that does not answer is
 * named, with whether this device has a connection at all; the page tries again by itself once it has.
 */
@Composable
fun Problem(message: String, modifier: Modifier = Modifier, onRetry: (() -> Unit)? = null, more: Pair<String, () -> Unit>? = null) {
    val env = LocalEnv.current
    val away = message == NO_SERVER
    val o = rememberOffline()
    var net by remember { mutableStateOf(o?.library?.reach()) }
    val again by rememberUpdatedState(onRetry)
    if (away && o != null) LaunchedEffect(o.library) {
        while (true) {
            kotlinx.coroutines.delay(2_000)
            val now = o.library.reach()
            if (now != net) { val was = net; net = now; if (was == app.aurora.silo.offline.Net.None) again?.invoke() }
        }
    }
    val none = net == app.aurora.silo.offline.Net.None
    val where = env.store.server?.substringAfter("://")?.takeIf { away && it.isNotBlank() && !env.demo }
    val device = o?.device ?: "device"
    Scenelet(
        if (away) Icons.cloudOff else Icons.alert,
        if (away) (if (none) "No internet connection" else "Your server isn't answering") else message.substringBefore(". ", ""),
        if (!away) message.substringAfter(". ")
        else if (none) "This $device is offline. The page loads by itself when the connection is back."
        else (if (net != null) "This $device is online, so the fault is at the server or on the way to it." else "Check your connection, then try again.") + (where?.let { "\nServer: $it" } ?: ""),
        modifier,
    ) {
        if (onRetry != null) { Spacer(Modifier.height(24.dp)); PillButton("Try again", Icons.restart, onClick = onRetry) }
        if (more != null) { Spacer(Modifier.height(8.dp)); PillButton(more.first, onClick = more.second) }
        if (where != null && env.builtInServer.isBlank() && !none) { val leave = rememberSignOut(); Spacer(Modifier.height(8.dp)); PillButton("Change server", Icons.swap, onClick = {
            Ask.put(Ask.Question("Change server?", "You sign out of $where, then type the new address.", listOf(Ask.Choice("Change server") { leave() })))
        }) }
    }
}
