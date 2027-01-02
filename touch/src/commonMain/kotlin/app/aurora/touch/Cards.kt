package app.aurora.touch

import androidx.compose.foundation.layout.Row
import app.aurora.touch.design.remainingText
import androidx.compose.foundation.layout.requiredSize
import app.aurora.touch.design.Subject
import app.aurora.touch.design.rim
import androidx.compose.ui.graphics.graphicsLayer
import app.aurora.touch.design.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.drawText
import app.aurora.silo.Catalog
import app.aurora.silo.Item
import app.aurora.silo.cardScore
import app.aurora.touch.design.CalloutStrip
import app.aurora.touch.design.G
import app.aurora.touch.design.Iced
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

private val cardShape: androidx.compose.ui.graphics.Shape
    @Composable get() = if (G.spec.cut == app.aurora.silo.look.Cut.Round) RoundedCornerShape(G.rCard) else app.aurora.touch.design.rememberCut()

/** A card's own edge: a hairline of light, so a picture whose foot is as dark as the page keeps its corners. */
@Composable
internal fun BoxScope.CardEdge(shape: androidx.compose.ui.graphics.Shape = cardShape) {
    // Classic shows a picture and nothing round it.
    if (!G.light && !G.bare) Box(Modifier.matchParentSize().rim(shape, G.onArt.copy(alpha = if (G.sharp) 0.16f else 0.13f)))
}

/** True where a card carries its three dots even without words under it: the grids whose own actions live in the menu alone. */
val LocalDots = androidx.compose.runtime.compositionLocalOf { false }

/** True in a row whose titles are nearly all new here: its name says so, and the same words on every card say nothing. */
internal val LocalAllNew = androidx.compose.runtime.compositionLocalOf { false }

/**
 * The one mark a card wears at its top left, and only where it changes what one would do: what is new, then the Top 10, then
 * that it was watched, then how much is left. The bar of a title begun and a score asked for in Settings are marks themselves.
 */
@Composable
private fun BoxScope.CardMark(item: Item, rank: Int?, brief: Boolean = false) {
    if (Changed.progress(item) != null || item.cardScore(LocalCardScore.current) != null) return
    val at = Modifier.align(Alignment.TopStart)
    // For a child nothing is news: the picture alone. Beside the dots there is no room for words.
    val news = calloutOf(item).takeUnless { KidsMode.on || LocalDots.current || it == app.aurora.touch.design.Callout.Added && LocalAllNew.current }
    if (news != null) CalloutStrip(news, at, brief)
    else if (rank != null && rank <= 3) TopTenMark(at)
    else if (Changed.played(item)) Tick(at)
    else Changed.left(item)?.let { LeftMark(it, at) }
}

/** The one line under a poster. Its picture says the name already, so the line gives the facts to choose by; a poster without a picture gives its name. */
internal fun posterLine(item: Item): String {
    if (item.posterUrl == null && item.seriesPosterUrl == null) return item.title
    val year = item.year ?: item.releaseDate?.take(4)?.toIntOrNull() ?: item.firstAirDate?.take(4)?.toIntOrNull()
    val long = if (item.isSeries && item.seasonCount != null) (if (item.seasonCount == 1) "1 season" else "${item.seasonCount} seasons") else app.aurora.touch.design.runtimeShort(item.totalSeconds)
    return listOfNotNull(year?.toString(), long.ifBlank { null }).joinToString(" · ").ifBlank { item.title }
}

/** A day and its month at the end of a line. */
private val DAY = Regex("(\\d{1,2}) (\\p{L}{3,})$")

/** The line under a card that has a menu to show: a fact, and the dots beside it, on the page and never on the picture. */
@Composable
private fun UnderLine(line: String, name: String, plays: Boolean, lines: Int = 1, menu: () -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
    // A line that breaks does so between two facts and never inside one: "1 season" and "6 Dec" stay together. Air parts the facts there: a dot would hang at the end of a line.
    // Large letters keep to what matters first, what is left of the film: the card's picture and its menu say which episode it is.
    val large = androidx.compose.ui.platform.LocalDensity.current.fontScale >= PLAIN
    val line = if (large && line.endsWith(" left")) line.substringAfterLast(", ") else line.split(" · ").let { l -> if (lines == 1) line else if (l.size > 1) l.joinToString("  ") { it.replace(' ', '\u00A0') } else DAY.replace(line, "$1\u00A0$2") }
    // A card that plays at once says so here: the picture above stays free.
    if (plays) { Icon(Icons.play, null, Modifier.size(16.dp), tint = G.ink); Spacer(Modifier.width(4.dp)) }
    T(line, Type.caption, Modifier.weight(1f), color = G.inkDim, maxLines = if (large) 2 else lines)
    // The mark ends where the picture ends. What a finger may touch reaches further, into the card and never out of it: a list cuts what stands out.
    Box(Modifier.size(24.dp, 36.dp), contentAlignment = Alignment.BottomEnd) { MoreDots("Options for $name", Modifier.requiredSize(48.dp).offset(x = (-12).dp, y = (-6).dp), bare = true, mark = Modifier.offset(x = 16.dp, y = 6.dp), onTap = menu) }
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
                Art(catalog.imageUrl(item.posterUrl ?: item.seriesPosterUrl), item.title, app.aurora.touch.title.ribboned(Modifier.fillMaxSize().ink(lift), item, wide = false), grey = false)
                item.cardScore(LocalCardScore.current)?.let { ScoreMark(it, Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = if (Changed.progress(item) != null) 20.dp else 8.dp)) }
                CardMark(item, rank, brief = small)
                Changed.progress(item)?.let { ProgressLine(it, Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(8.dp)) }
                Iced(12.dp)
                CardEdge()
            }
        }
        // Where words stand under a card its menu stands beside them, for a hold is found by few. A narrow card gives the words a second line.
        if (LocalDots.current || named && !KidsMode.on) UnderLine(line ?: posterLine(item), item.title, plays, 2, menu)
        // Nor are the year and the minutes a child's to read.
        else if (named && line != null) T(line, Type.caption, Modifier.padding(top = 8.dp), color = G.inkDim, maxLines = 2)
    }
}

/**
 * Landscape box art, the TV's main card: backdrop, the title's logo over it, a callout strip
 * along the top, a Top 10 mark and progress inside the frame. With [still], an episode's own
 * picture and no logo. [plays]: a tap plays at once, and a screen reader says so. The lettering never lies on
 * what the picture is of: it goes to the side that is free, and where neither is, the picture moves over.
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
    val dots = resume || LocalDots.current
    Column(modifier.lifts(lift).tap(spokenTitle(item, rank), onHold ?: menu, does = if (plays) "Play" else "Open", onTap = onTap)) { Lifted(lift, Modifier.fillMaxWidth().aspectRatio(16f / 9f), cardShape) {
        val bottom = if (Changed.progress(item) != null) 20.dp else 10.dp
        val logo = item.logoUrl?.takeIf { Roaming.titleArt && !still }
        val url = catalog.imageUrl(img)
        var seen by remember(url) { mutableStateOf(seenOf(url)) }
        // What stands where is known a moment before the picture shows. The lettering waits for that, but not for ever.
        var late by remember(url) { mutableStateOf(false) }
        if (logo != null && seen == null) LaunchedEffect(url) { kotlinx.coroutines.delay(900); late = true }
        val at = remember(seen, logo != null, Changed.progress(item) != null) { if (logo == null) Subject.Letters() else Subject.letters(seen?.map, foot = if (Changed.progress(item) != null) 0.88f else 0.93f) }
        Art(url, name, Modifier.fillMaxSize().then(if (at.zoom == 1f) Modifier else Modifier.graphicsLayer { scaleX = at.zoom; scaleY = at.zoom; translationX = at.shift * size.width }).ink(lift), grey = false, onSeen = if (logo == null) null else ({ seen = it }))
        Box(app.aurora.touch.title.ribboned(Modifier.fillMaxSize().background(Brush.verticalGradient((if (G.light) 0.56f else 0.42f) to Color.Transparent, 1f to foot)), item, wide = true))
        val side = if (at.end) Alignment.BottomEnd else Alignment.BottomStart
        val other = if (at.end) Alignment.BottomStart else Alignment.BottomEnd
        if (logo != null) {
            if (seen != null || late) Art(catalog.imageUrl(logo), name, Modifier.align(side).padding(start = 12.dp, end = 12.dp, bottom = bottom).fillMaxWidth(at.wide).fillMaxHeight(0.3f),
                scale = ContentScale.Fit, alignment = side, placeholder = Color.Transparent, logo = true)
        } else if (name.isNotBlank()) {
            T(name, Type.title, Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = bottom), color = G.onArt, maxLines = 2, shadow = true)
        }
        if (item.isEpisode && !still && !dots) item.episodeLabel?.let {
            T(it, Type.caption, Modifier.align(other).padding(horizontal = 12.dp).padding(bottom = bottom), color = G.onArt, shadow = true)
        }
        item.cardScore(LocalCardScore.current)?.let { ScoreMark(it, Modifier.align(other).padding(horizontal = 8.dp).padding(bottom = bottom)) }
        if (!resume) CardMark(item, rank)
        Changed.progress(item)?.let { ProgressLine(it, Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) }
        CardEdge()
    }
        // A card in Continue Watching wears its menu, for a hold is found by few.
        if (dots) UnderLine(listOfNotNull(item.episodeLabel?.takeIf { item.isEpisode }, remainingText(item) ?: posterLine(item)).joinToString(", "), name, plays, menu = menu)
    }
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
    // The figure is set by its own ink, slant and all: its measured box cut the lean of Neon's "1" off.
    val style = TextStyle(fontFamily = Type.display.fontFamily, fontWeight = Type.display.fontWeight, fontStyle = Type.display.fontStyle, fontFeatureSettings = Type.display.fontFeatureSettings, fontSize = size, lineHeight = 1.em, letterSpacing = (-0.05f).em)
    val measure = androidx.compose.ui.text.rememberTextMeasurer()
    // A number is a picture here: it keeps its size when the text grows.
    val plain = androidx.compose.ui.unit.Density(androidx.compose.ui.platform.LocalDensity.current.density, 1f)
    val word = rank.toString()
    val figure = remember(word, style, plain) { measure.measure(word, style, overflow = androidx.compose.ui.text.style.TextOverflow.Visible, softWrap = false, density = plain) }
    val ink = remember(word, style) { app.aurora.touch.design.Ink.of(word, style, measure) }
    // Every number has the same room in every look, so the posters keep one step.
    val room = posterWidth * (if (rank < 10) 0.57f else 0.85f)
    val top = G.ink
    Box(Modifier.width(room + posterWidth).height(height).drawBehind {
        val (narrow, at) = app.aurora.touch.design.besidePoster(ink, with(plain) { size.toPx() }, room.toPx(), this.size.height)
        withTransform({ translate(at.x, at.y); scale(narrow, 1f, androidx.compose.ui.geometry.Offset.Zero) }) { drawText(figure, Brush.verticalGradient(listOf(top, top.copy(alpha = 0.62f)), startY = ink.top * figure.layoutInput.style.fontSize.value * plain.density, endY = ink.bottom * figure.layoutInput.style.fontSize.value * plain.density)) }
    }) {
        CompositionLocalProvider(LocalTopTen provides emptyMap()) {
            PosterCard(item, catalog, Modifier.align(Alignment.BottomEnd).width(posterWidth), onHold, named = false, onTap = onTap)
        }
    }
}

/** How a row draws its titles. */
enum class RowKind { Wide, Posters, TopTen, Episodes }

/**
 * How wide the cards of a row are on a wide page, for [room] between the margins. All of them stand exactly between the
 * margins where they fit, a few growing up to four tenths to take more of the row. Where there are more, the row ends in
 * four tenths of a card, never in a sliver or a hair's breadth from the edge: that says that it goes on. The edge is [end]
 * beyond the margin.
 */
internal fun roomyCard(card: Dp, count: Int, room: Dp, gap: Dp, end: Dp = 16.dp): Dp {
    if (room < 560.dp || count == 0) return card
    val exact = (room - gap * (count - 1)) / count
    if (exact >= card * 0.92f) return minOf(exact, card * 1.4f)
    return cutCard(card, room, gap, end)
}

/** The width nearest to [card] with which a row that goes on ends in four tenths of a card. */
internal fun cutCard(card: Dp, room: Dp, gap: Dp, end: Dp): Dp {
    fun cut(n: Int) = (room + end - gap * n) / (n + CUT)
    val n = ((room + end) / (card + gap)).toInt().coerceAtLeast(1)
    return listOf(n - 1, n, n + 1).filter { it > 0 }.map(::cut).minBy { kotlin.math.abs(kotlin.math.ln(it / card)) }
}

/** How much of the last card in sight shows. */
private const val CUT = 0.4f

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
    val cardWidth = (cardWidth * G.grown).let { if (kind == RowKind.Posters) roomyCard(it, items.size, room, G.cardGap).coerceAtMost(it * 1.15f) else it }
    val wideCard = if (kind == RowKind.Wide && windowHigh() < 480 && isWide(windowWide())) lowCard() else if (half != null) (half - G.gutter * 2 - G.cardGap) / 2 else roomyCard(cardWidth * 1.86f, items.size, room, G.cardGap)
    val allNew = remember(items) { items.count { calloutOf(it) == app.aurora.touch.design.Callout.Added } * 2 > items.size }
    CompositionLocalProvider(LocalAllNew provides allNew) { Column(Modifier.padding(top = 24.dp)) {
        RowHead(title, onSeeAll = onSeeAll)
        Spacer(Modifier.height(10.dp))
        // A row at its start stays there: a card that comes to the front, after Undo or once watched, would stand unseen left of the edge.
        val list = androidx.compose.foundation.lazy.rememberLazyListState()
        val lead = items.first().id; val led = remember { arrayOf(lead) }
        androidx.compose.runtime.SideEffect {
            if (led[0] == lead) return@SideEffect
            led[0] = lead
            if (androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset == 0 }) list.requestScrollToItem(0)
        }
        LazyRow(state = list, contentPadding = PaddingValues(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(if (kind == RowKind.TopTen) 16.dp else G.cardGap)) {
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
    } }
}

/** What may be done but need not: words alone, with the room of a button round them. */
@Composable
internal fun PlainButton(word: String, onClick: () -> Unit) = Box(
    Modifier.heightIn(min = 48.dp).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick).padding(horizontal = 16.dp), contentAlignment = Alignment.Center,
) { T(word, Type.title, color = G.inkDim, maxLines = 1) }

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
    val nav = LocalNav.current
    val away = message == NO_SERVER
    val o = rememberOffline()
    // What is on this device needs no server: the way to it stands on every page that needs one.
    val more = more ?: if (away && o?.mine?.isNotEmpty() == true && nav.gate == Gate.Library && !Prefs.simple && !(KidsMode.on && nav.tab == Tab.Home && nav.pages.isEmpty())) "Watch your downloads" to { nav.open(Page.Place(Tab.Downloads)) } else null
    var moving by remember { mutableStateOf(false) }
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
    val held = Locked.on(env, nav.gate)
    val moves = where != null && env.builtInServer.isBlank() && !none
    Scenelet(
        if (away) Icons.cloudOff else Icons.alert,
        if (away) (if (none) "No internet connection" else "Your server isn't answering") else message.substringBefore(". ", ""),
        if (!away) message.substringAfter(". ")
        else if (none) "This $device is offline. The page loads by itself when the connection is back."
        else (if (net != null) "This $device is online, so the fault is at the server or on the way to it." else "Check your connection, then try again.") + (where?.takeIf { !held }?.let { "\nServer: $it" } ?: ""),
        modifier,
    ) {
        // One thing to do first, filled. What else there is stands under it as plain words.
        if (onRetry != null) { Spacer(Modifier.height(24.dp)); PillButton("Try again", Icons.restart, primary = true, onClick = onRetry, modifier = Modifier.widthIn(min = 200.dp)) }
        if (more != null) { Spacer(Modifier.height(8.dp)); if (onRetry == null) PillButton(more.first, primary = true, onClick = more.second) else PlainButton(more.first, more.second) }
        // A child is led to a grown-up and never to another server. Simple mode has its own line for that on every page.
        val last: Pair<String, () -> Unit>? = when {
            !held -> if (moves) "Change server" to { moving = true } else null
            nav.gate == Gate.Library -> if (KidsMode.on && !Prefs.simple) "Ask a grown-up" to { GrownUps.asking = true } else null
            else -> if (moves) "Ask a grown-up" to { GrownUps.ask(env, "It opens Change server.") { moving = true } } else null
        }
        if (last != null) { Spacer(Modifier.height(if (more == null) 8.dp else 0.dp)); PlainButton(last.first, last.second) }
    }
    if (moving) ServerSheet({ moving = false }) { onRetry?.invoke() }
}
