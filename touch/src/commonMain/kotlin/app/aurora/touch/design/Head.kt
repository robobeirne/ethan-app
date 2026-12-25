package app.aurora.touch.design

import app.aurora.silo.look.Scene
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aurora.silo.look.Scenery
import app.aurora.touch.LocalAsPage
import app.aurora.touch.LocalNav
import kotlin.math.roundToInt

/** What stands at the top of a scene: its hem, and whether the moon or the parrot beside the page's name may show. */
@Stable
class HeadPlace {
    /** 1 while the place beside the page's name is clear, 0 when it is not. Read as it draws. */
    var sign: () -> Float by mutableStateOf({ 0f })
}

val LocalHeadPlace = staticCompositionLocalOf<HeadPlace?> { null }

/** The short side of the window in dp: what the scenes are measured by. */
@Composable
private fun shortSide(): Float = with(LocalWindowInfo.current.containerSize) { minOf(width, height) } / LocalDensity.current.density

/** The room a look's garland or awning takes along the top edge, under the clock: every page's words start below it. */
@Composable
fun hem(): Dp = (Scenery.hem(G.scene) * shortSide()).dp

/** How far down a page's first words stand: the clock's room and the scene's hem. */
@Composable
fun topRoom(): Dp = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() } + hem()

/** The size of what hangs beside a page's name in this look, or nothing. */
@Composable
fun signRoom(): Pair<Dp, Dp>? { val s = shortSide(); return Scenery.sign(G.scene)?.let { (w, h) -> (w * s).dp to (h * s).dp } }

/** Tells the sky behind this page how clear the place beside its name is. */
@Composable
fun SignClear(clear: () -> Float) {
    val place = LocalHeadPlace.current ?: return
    DisposableEffect(place, clear) { place.sign = clear; onDispose { place.sign = { 0f } } }
}

/** How high the one small bar of every page is, under the clock. */
const val LOW = 56

/** A phone on its side: a page's name is small there from the start and shares its line with the page's parts. */
@Composable
fun lowWindow(): Boolean = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } < 480.dp

/** A page's name as its small bar shows it: the letters of the big one, smaller. */
@Composable
fun barStyle(name: String): androidx.compose.ui.text.TextStyle = Type.called(name).copy(fontSize = Type.bar.fontSize, lineHeight = Type.bar.lineHeight, shadow = null)

/** The arrow of a page that another led to. */
@Composable
private fun RowScope.Arrow() {
    val nav = LocalNav.current
    Box(Modifier.size(48.dp).combinedClickable(role = Role.Button, onLongClickLabel = if (nav.pages.size > 1) "Back to the start" else null, onLongClick = if (nav.pages.size > 1) nav::start else null) { nav.back() }.semantics { contentDescription = "Back" }, contentAlignment = Alignment.Center) { Icon(Icons.back, null, Modifier.size(24.dp), tint = G.ink) }
    Gap(w = 4.dp)
}

/** How a page's name is set and on how many lines, how high its head stands, and what hangs beside it, if anything. Every page asks here, whether its head lies on a picture or on the sky, so nothing in it moves from one part of a page to the next. */
private class HeadSize(val style: androidx.compose.ui.text.TextStyle, val lines: Int, val high: Dp, val sign: Pair<Dp, Dp>?)

/**
 * How much of the reader's own text size a page's name takes: up to 1.2 all of it, from there on half of what is added. It is twice as
 * large as the name of a row to begin with, so it stays clearly the louder of the two at every size, and a long one has two lines at most.
 */
internal fun nameGrowth(font: Float): Float = if (font <= 1.2f) font else 1.2f + (font - 1.2f) * 0.5f

/** Every page's name has one size. Where it is longer than its line it takes a second one, and only a single word longer than the line is set smaller. */
@Composable
private fun headSize(name: String, arrow: Boolean, end: Boolean, column: Dp = Dp.Unspecified): HeadSize {
    val roomy = LocalRoomy.current
    val d = LocalDensity.current
    if (lowWindow()) return HeadSize(barStyle(name), if (d.fontScale > 1.3f) 2 else 1, LOW.dp, null)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val called = Type.called(name)
    val page = with(d) { LocalWindowInfo.current.containerSize.width.toDp() } - LocalRail.current.dp
    val wide = (if (column == Dp.Unspecified) page else minOf(page, column)) - (if (arrow) 56.dp else G.gutter) - (if (end) (112 * d.fontScale).dp else G.gutter)
    val sign = signRoom()?.takeIf { !end && !(roomy && G.scene == Scene.Sweets) }
    val gutter = G.gutter
    return androidx.compose.runtime.remember(name, called, d, wide, sign, roomy) {
        val k = nameGrowth(d.fontScale) / d.fontScale
        val style = called.copy(fontSize = called.fontSize * k, lineHeight = called.lineHeight * k)
        fun long(t: String) = with(d) { measurer.measure(t, style, maxLines = 1, softWrap = false).size.width.toDp() }
        val word = name.split(' ').maxOfOrNull { long(it) } ?: 0.dp
        val fit = if (word > wide) wide / word * 0.98f else 1f
        val set = if (fit < 1f) style.copy(fontSize = style.fontSize * fit, lineHeight = style.lineHeight * fit) else style
        val whole = long(name) * fit
        val lines = if (whole > wide) 2 else 1
        // What hangs beside a name never takes the name's own room: one that would run into it has the line to itself.
        val hung = sign?.takeIf { lines == 1 && whole <= wide + gutter - it.first }
        val line = with(d) { set.lineHeight.toDp() }
        HeadSize(set, lines, maxOf(if (roomy) 96.dp else 72.dp, hung?.second ?: 0.dp, line * lines + 16.dp), hung)
    }
}

/**
 * The one head of every page: its name set large, which shrinks in its own letters onto a low frosted bar as
 * the page scrolls. On its way there what lies under it melts; once the bar stands, the page shines through it.
 * [back] puts the arrow before the name. [tabs] are the parts of the page: under the head, or beside the name
 * where the window is low. [end] holds the page's own buttons, and [column] caps the head to the column the page stands in.
 */
@Composable
fun Headed(name: String, modifier: Modifier = Modifier, back: Boolean = true, column: Dp = Dp.Unspecified, end: (@Composable RowScope.() -> Unit)? = null, foot: (@Composable () -> Unit)? = null, tabs: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    val nav = LocalNav.current
    val arrow = back || LocalAsPage.current
    val d = LocalDensity.current
    val short = lowWindow()
    val sized = headSize(name, arrow, end != null, column)
    val style = sized.style; val sign = sized.sign; val showsSign = sign != null
    val low = with(d) { LOW.dp.toPx() }
    val high = with(d) { sized.high.toPx() }
    val range = high - low
    var gone by remember(range) { mutableFloatStateOf(0f) }
    // A low page has its small head from the start: what lies under it melts only once it has moved.
    val edge = with(d) { 20.dp.toPx() }
    var moved by remember(range) { mutableFloatStateOf(0f) }
    val shrunk = { if (range <= 0f) 1f else (gone / range).coerceIn(0f, 1f) }
    if (showsSign) SignClear(remember(range) { { 1f - shrunk() * 1.6f } })
    // A page brought to its top by a tap on its tab stands with its whole head.
    LaunchedEffect(nav.again) { gone = 0f; moved = 0f }
    val scroll = remember(range) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y >= 0f || range <= 0f) return Offset.Zero
                val was = gone; gone = (gone - available.y).coerceAtMost(range)
                return Offset(0f, was - gone)
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                moved = if (available.y > 0f) 0f else (moved - consumed.y).coerceIn(0f, edge * 40)
                if (available.y <= 0f || range <= 0f) return Offset.Zero
                val was = gone; gone = (gone - available.y).coerceAtLeast(0f)
                return Offset(0f, was - gone)
            }
        }
    }
    val roof = topRoom()
    val frost = rememberFrost()
    // The bar comes up as the last of the head goes: under half a head there is no pane to look through.
    val pane = { if (range <= 0f) (moved / edge).coerceAtMost(1f) else ((shrunk() - 0.7f) / 0.3f).coerceIn(0f, 1f) }
    val paned by remember(range) { derivedStateOf { pane() > 0f } }
    val above = with(d) { (roof + LOW.dp).toPx() }
    Layout(
        contents = listOf(
            {
                // Classic's one red rule stands under every page's name. Where the page has tabs, the line under the chosen one is that rule.
                val red = G.red; val ruled = G.bare && (tabs == null || short); val at = if (arrow) 56.dp else G.gutter
                Row(Modifier.fillMaxSize().drawWithContent { drawContent(); if (ruled) drawRect(red, Offset(at.toPx(), size.height - 7.dp.toPx()), androidx.compose.ui.geometry.Size(40.dp.toPx(), RULE.dp.toPx())) }.padding(start = if (arrow) 4.dp else G.gutter, end = if (end != null) 8.dp else sign?.first ?: G.gutter), verticalAlignment = Alignment.CenterVertically) {
                    if (arrow) Arrow()
                    val small = Type.bar.fontSize.value / style.fontSize.value
                    // The letters keep their own height while the head closes over them, or their feet are cut off.
                    T(name, style, (if (short && tabs != null) Modifier else Modifier.weight(1f)).wrapContentHeight(unbounded = true).semantics { heading() }.graphicsLayer { val z = 1f - (1f - small) * if (range <= 0f) 1f else shrunk(); scaleX = z; scaleY = z; transformOrigin = TransformOrigin(0f, 0.5f) }, maxLines = sized.lines)
                    if (short && tabs != null) Box(Modifier.weight(1f)) { tabs() }
                    if (end != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp), content = end)
                }
            },
            { Box(Modifier.fillMaxSize().behindFrost(frost.takeIf { paned }).melts(0.dp) { (if (range <= 0f) 0f else shrunk()) * (1f - pane()) }) { androidx.compose.runtime.CompositionLocalProvider(LocalSpill provides with(d) { range.coerceAtLeast(0f).toDp() }) { if (tabs != null && !short) Column(Modifier.fillMaxSize()) { tabs(); Box(Modifier.weight(1f).fillMaxWidth()) { content() } } else content() } } },
            // Buttons that stay at the foot of the page however far its head has shrunk.
            { foot?.invoke() },
            // What the page looks like just under the bar is what shines through it.
            { if (paned) Box(Modifier.fillMaxSize().graphicsLayer { alpha = pane() }) { Frosted(frost, RectangleShape, shift = { Offset(0f, -above) }) } },
        ),
        modifier = modifier.fillMaxSize().nestedScroll(scroll),
    ) { (head, body, sole, glass), room ->
        val top = roof.roundToPx()
        val c = room.copy(minHeight = 0, maxHeight = (room.maxHeight - top).coerceAtLeast(0))
        val now = (high - gone).roundToInt()
        val wide = if (column == Dp.Unspecified) c.maxWidth else minOf(c.maxWidth, column.roundToPx())
        // The list keeps one size, so shrinking the head only moves it.
        val soles = sole.map { it.measure(Constraints(minWidth = c.maxWidth, maxWidth = c.maxWidth, maxHeight = c.maxHeight)) }
        val under = soles.maxOfOrNull { it.height } ?: 0
        val lists = body.map { it.measure(Constraints.fixed(c.maxWidth, (c.maxHeight - under - (if (range <= 0f) high else low).roundToInt()).coerceAtLeast(0))) }
        val heads = head.map { it.measure(Constraints.fixed(wide, now)) }
        val panes = glass.map { it.measure(Constraints.fixed(c.maxWidth, top + low.roundToInt() + MELTS.roundToPx())) }
        layout(room.maxWidth, room.maxHeight) {
            lists.forEach { it.place(0, top + now) }; panes.forEach { it.place(0, 0) }; soles.forEach { it.place(0, top + c.maxHeight - under) }
            heads.forEach { it.place((c.maxWidth - wide) / 2 * (if (column == Dp.Unspecified) 0 else 1), top) }
        }
    }
}

/** How far the body of a page runs on under the window's foot while its head is large. A page which never scrolls ends so much higher. */
val LocalSpill = androidx.compose.runtime.compositionLocalOf { 0.dp }

/** What scrolls out at the top goes softly: nothing of it stands in the first [clear] dp under a row of tabs, then 20 dp run from nothing to all, as far as [much] says. */
fun Modifier.melts(clear: Dp = 16.dp, much: () -> Float): Modifier = graphicsLayer { compositingStrategy = if (much() > 0f) CompositingStrategy.Offscreen else CompositingStrategy.Auto }.drawWithContent {
    drawContent()
    val k = much()
    if (k > 0f) drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 1f - k), clear / (clear + 20.dp) to Color.Black.copy(alpha = 1f - k), 1f to Color.Black, startY = 0f, endY = (clear + 20.dp).toPx()), blendMode = BlendMode.DstIn)
}

/** What scrolls up under a look's garland or awning is gone 12 dp before the fringe, so it cuts through no word. At rest, when [left] is nothing, a big picture reaches up behind the cloth. */
@Composable
fun Modifier.underHem(left: () -> Float): Modifier {
    if (hem() == 0.dp) return this
    val top = topRoom()
    return graphicsLayer { compositingStrategy = if (left() > 0f) CompositingStrategy.Offscreen else CompositingStrategy.Auto }.drawWithContent {
        drawContent()
        val k = left()
        if (k > 0f) drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 1f - k), 1f to Color.Black, startY = (top + 2.dp).toPx(), endY = (top + 16.dp).toPx()), blendMode = BlendMode.DstIn)
    }
}

/** How far a list has left its top, up to one: what goes under a row of tabs that stays melts away there too. */
fun androidx.compose.foundation.lazy.LazyListState.left(): Float = if (firstVisibleItemIndex > 0) 1f else (firstVisibleItemScrollOffset / 60f).coerceIn(0f, 1f)
fun androidx.compose.foundation.lazy.grid.LazyGridState.left(): Float = if (firstVisibleItemIndex > 0) 1f else (firstVisibleItemScrollOffset / 60f).coerceIn(0f, 1f)

/** The head of a page that opens on a picture: its name set large and its parts under it, lying on the picture and leaving with it. In a low window both stand on one line. */
@Composable
fun OverHead(name: String, tabs: @Composable () -> Unit) {
    val arrow = LocalAsPage.current
    val start = if (arrow) 4.dp else G.gutter
    if (lowWindow()) {
        Row(Modifier.padding(top = topRoom()).fillMaxWidth().height(LOW.dp).padding(start = start), verticalAlignment = Alignment.CenterVertically) {
            if (arrow) Arrow()
            T(name, barStyle(name), Modifier.semantics { heading() }, maxLines = 1)
            Box(Modifier.weight(1f)) { tabs() }
        }
        return
    }
    val size = headSize(name, arrow, false)
    Column(Modifier.padding(top = topRoom())) {
        Row(Modifier.fillMaxWidth().height(size.high).padding(start = start, end = size.sign?.first ?: G.gutter), verticalAlignment = Alignment.CenterVertically) {
            if (arrow) Arrow()
            T(name, size.style, Modifier.weight(1f).wrapContentHeight(unbounded = true).onEdge(name, size.style).semantics { heading() }, maxLines = size.lines)
        }
        tabs()
    }
}

/** A page that opens on a picture. When the picture has gone, the low frosted bar every page has takes the place of the big head, with the page's [name] in the same letters. */
@Composable
fun PicturePage(name: String, list: LazyListState, content: @Composable (Modifier) -> Unit) {
    val arrow = LocalAsPage.current
    val low = with(LocalDensity.current) { 220.dp.toPx() }
    val past by remember(list, low) { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > low } }
    val shown by animateFloatAsState(if (past) 1f else 0f, tween(if (LocalStill.current) 0 else Motion.QUICK), label = "bar")
    val frost = rememberFrost()
    Box(Modifier.fillMaxSize()) {
        content(Modifier.fillMaxSize().behindFrost(frost.takeIf { shown > 0f }).underHem { list.left() })
        if (shown > 0f) Box(Modifier.fillMaxWidth().graphicsLayer { alpha = shown }) {
            Frosted(frost, RectangleShape)
            Row(Modifier.padding(top = topRoom(), bottom = MELTS).fillMaxWidth().height(LOW.dp).padding(start = if (arrow) 4.dp else G.gutter), verticalAlignment = Alignment.CenterVertically) {
                if (arrow) Arrow()
                T(name, barStyle(name), Modifier.clearAndSetSemantics {}, maxLines = 1)
            }
        }
    }
}
