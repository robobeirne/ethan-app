package app.aurora.touch

import androidx.compose.runtime.DisposableEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import app.aurora.touch.design.Aura
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.LocalStill
import app.aurora.touch.design.Motion
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.design.canFrost
import app.aurora.touch.design.choice
import app.aurora.touch.design.hsv
import app.aurora.touch.design.hsvColor
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** The short bar at the top of a sheet: it follows the finger. */
@Composable
internal fun SheetGrip(modifier: Modifier) = Box(modifier.padding(top = 8.dp).size(36.dp, 4.dp).clip(RoundedCornerShape(G.rSmall)).background(G.ink.copy(alpha = 0.5f)))

/**
 * The paper of every sheet, menu and list, in the app and under the upright player: the look's own, turned to the
 * hue of the art behind it and as light or dark as before, so the words on it read as well. A child's place keeps its
 * own colour: a plate as bright as Bedtime's blue turns to moss under a green film, and its buttons stay blue.
 */
@Composable
fun sheetPaper(mood: Color? = Aura.color.takeIf { Aura.on && Aura.lit }): Color {
    val own = G.surface
    if (mood == null || G.mono || G.round) return own
    val (hue, full, _) = mood.hsv()
    val (_, had, bright) = own.hsv()
    return lerp(own, hsvColor(hue, if (G.light) 0.08f else maxOf(had, full * 0.62f), if (G.light) bright else maxOf(bright, 0.15f)), 0.72f)
}

/** The same paper as it lies over a page that stays sharp. It is solid: words that show through words make both hard to read. */
@Composable
internal fun sheetGround(): Color = sheetPaper().copy(alpha = 1f)

/** Whether the page here goes out of focus under a sheet ([outOfFocus]). Only over such a page is a sheet glass. */
internal val LocalSoftens = androidx.compose.runtime.staticCompositionLocalOf { false }

/** How many sheets of glass stand over the page. */
internal object Glass { var open by mutableStateOf(0) }

/** How solid the glass of a sheet is: as clear as its quietest words allow over the worst that can lie behind, white under a dark look and black under a light one. */
internal fun glassShare(paper: Color, words: List<Color>, light: Boolean): Float {
    val worst = if (light) Color.Black else Color.White
    return (80..98 step 2).map { it / 100f }.firstOrNull { a ->
        val ground = lerp(worst, paper.copy(alpha = 1f), a)
        words.all { app.aurora.touch.design.contrast(it.copy(alpha = 1f), ground) >= 4.6f }
    } ?: 1f
}

/** What a sheet over a page is made of: the player's glass where the page can go out of focus behind it, else the solid paper. */
@Composable
internal fun sheetGlass(): Color {
    val paper = sheetGround()
    if (!canFrost || !LocalSoftens.current) return paper
    DisposableEffect(Unit) { Glass.open++; onDispose { Glass.open-- } }
    val g = G
    return paper.copy(alpha = remember(paper, g) { glassShare(paper, listOf(g.ink, g.inkDim, g.muted), g.light) })
}

/** The edge of a sheet: light falls on it from above, so it stands over the page and is not cut out of it. */
@Composable
internal fun sheetEdge(): Brush = if (G.light) Brush.verticalGradient(listOf(Color.White, G.line), endY = 240f) else Brush.verticalGradient(listOf(G.ink.copy(alpha = 0.34f), G.ink.copy(alpha = 0.08f)), endY = 240f)

/** How a list at the finger leaves: back to where it came from, and then what was picked is done. Null in a sheet, which slides away by itself. */
internal val LocalLeave = androidx.compose.runtime.staticCompositionLocalOf<((() -> Unit) -> Unit)?> { null }

/** Every sheet that rises from the foot of the window: one paper, one corner, one grip at one height. What is in it leaves 24 dp free at the top. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LowSheet(onClose: () -> Unit, state: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), beside: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val middle = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
    // Opened by a key or a screen reader there was no finger: then it stands in the middle, not at the far edge.
    val at = remember { Touched.at ?: Offset(middle.width / 2f, middle.height / 3f) }
    if (beside && isWide(windowWide()) && windowHigh() >= 600) BesideTouch(at, onClose) { app.aurora.touch.design.SheetWords { content() } }
    else ModalBottomSheet(onDismissRequest = onClose, sheetState = state, containerColor = sheetGlass(), scrimColor = Color.Black.copy(alpha = if (G.light) 0.36f else 0.5f), dragHandle = null, shape = lowShape()) {
        Box(Modifier.fillMaxWidth().border(1.dp, sheetEdge(), lowShape())) {
            Column { app.aurora.touch.design.SheetWords { content() } }
            SheetGrip(Modifier.align(Alignment.TopCenter))
        }
    }
}

@Composable
private fun lowShape() = RoundedCornerShape(topStart = G.rPanel, topEnd = G.rPanel)

/** Where a finger last came down in the app's window. */
internal object Touched {
    var at: Offset? = null
    /** The top and the foot of the card whose menu was opened last, until a page is touched again. */
    var card: Pair<Float, Float>? = null
}

/** On a wide window a list to pick from opens at what was tapped, as the menu of a held card does, and not at the foot of the page. */
@Composable
private fun BesideTouch(at: Offset, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val still = LocalStill.current
    val come = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { come.animateTo(1f, Motion.soft(still)) }
    val scope = rememberCoroutineScope()
    val going = remember { booleanArrayOf(false) }
    val leave: (() -> Unit) -> Unit = remember(still) { { then ->
        if (!going[0]) {
            going[0] = true
            scope.launch { come.animateTo(0f, if (still) tween(0) else androidx.compose.animation.core.spring(stiffness = 1600f, visibilityThreshold = 0.02f)) }.invokeOnCompletion {
                then()
                // The same list may stand here for a next question: then it comes back.
                going[0] = false; scope.launch { come.animateTo(1f, Motion.soft(still)) }
            }
        }
    } }
    var below by remember { mutableStateOf(true) }
    val d = androidx.compose.ui.platform.LocalDensity.current
    val place = remember(at, d) { object : androidx.compose.ui.window.PopupPositionProvider {
        override fun calculatePosition(anchorBounds: androidx.compose.ui.unit.IntRect, windowSize: androidx.compose.ui.unit.IntSize, layoutDirection: androidx.compose.ui.unit.LayoutDirection, popupContentSize: androidx.compose.ui.unit.IntSize): IntOffset {
            val edge = with(d) { 16.dp.roundToPx() }; val gap = with(d) { 32.dp.roundToPx() }
            val x = (at.x.roundToInt() - gap).coerceIn(edge, (windowSize.width - popupContentSize.width - edge).coerceAtLeast(edge))
            val under = at.y.roundToInt() + gap; val over = at.y.roundToInt() - gap - popupContentSize.height
            val last = (windowSize.height - popupContentSize.height - edge).coerceAtLeast(edge)
            below = under <= last || over < edge
            return IntOffset(x, if (below) minOf(under, last) else over)
        }
    } }
    androidx.compose.ui.window.Popup(place, { leave(onClose) }, androidx.compose.ui.window.PopupProperties(focusable = true)) {
        val shape = RoundedCornerShape(G.rPanel)
        Column(
            Modifier.width(400.dp).heightIn(max = (windowHigh() * 0.8f).dp).graphicsLayer { val k = come.value; alpha = k.coerceIn(0f, 1f); scaleX = 0.92f + 0.08f * k; scaleY = scaleX; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.1f, if (below) 0f else 1f) }
                .dropShadow(shape, Shadow(radius = 28.dp, color = Color.Black.copy(alpha = if (G.light) 0.24f else 0.55f))).clip(shape).background(sheetGlass()).border(1.dp, sheetEdge(), shape),
        ) { androidx.compose.runtime.CompositionLocalProvider(LocalLeave provides leave) { content() } }
    }
}

/** So many letters stand on one line of the narrowest menu. */
private const val SIDE_BY_SIDE = 26

/** One line of a menu: an icon and words, and at its end what it stands at. */
@Composable
internal fun ActRow(a: Act, tight: Boolean = false, onTap: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(G.rCard)).clickable(role = Role.Button, onClick = onTap)
        .semantics { contentDescription = listOfNotNull(a.label, a.sub).joinToString(", ") }.heightIn(min = if (tight) 48.dp else 52.dp).padding(horizontal = if (tight) 12.dp else 16.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Icon(a.icon, null, Modifier.size(24.dp), tint = if (a.danger) G.alert else G.ink)
    Gap(w = if (tight) 12.dp else 16.dp)
    // What it stands at has its place at the end while both are short. A longer note goes under the words: they are read whole first.
    val under = a.sub != null && a.label.length + a.sub.length > SIDE_BY_SIDE
    Column(Modifier.weight(1f).padding(vertical = if (under) 8.dp else 4.dp)) {
        T(a.label, Type.title, color = if (a.danger) G.alert else G.ink, weight = FontWeight.Medium, maxLines = 2)
        if (under) T(a.sub.orEmpty(), Type.meta, color = G.muted, maxLines = 2)
    }
    if (!under) a.sub?.let { T(it, Type.meta, Modifier.padding(start = 12.dp), color = G.muted, maxLines = 1) }
}

/** Where the point of a menu is, and on which side of the card the menu stands. */
private class Aim { var y = 0f; var right = true }

private const val MENU = 320

/** Whether the menu of a held card has room beside that card: on a tablet, with the card in view. Else it rises as a sheet. */
@Composable
internal fun besideCard(o: CardMenu.Open): Boolean {
    val r = o.lift?.rect() ?: return false
    val d = androidx.compose.ui.platform.LocalDensity.current.density
    val wide = windowWide(); val high = windowHigh()
    // As much room as the menu needs, at the one side or the other. A picture across the whole page leaves none.
    return isWide(wide) && high >= 480 && maxOf(r.left / d, wide - r.right / d) >= MENU + 32
}

/** What a page under an open menu does: it goes out of focus. */
internal fun Modifier.outOfFocus(k: () -> Float): Modifier = if (!canFrost) this else graphicsLayer {
    val r = 18.dp.toPx() * k()
    renderEffect = if (r < 0.5f) null else BlurEffect(r, r, TileMode.Clamp)
}

/**
 * The menu of a held card on a wide window: the page goes dim and soft, the card stays bright where it is, a
 * little larger, and its menu opens beside it with a point towards it.
 */
@Composable
internal fun MenuBeside(o: CardMenu.Open, acts: List<Act>) {
    val lift = o.lift ?: return
    val still = LocalStill.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val come = remember(o) { Animatable(0f) }
    var root by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(o) { come.animateTo(1f, if (still) tween(0) else Motion.soft(false)) }
    fun leave(then: () -> Unit = {}) { scope.launch { come.animateTo(0f, if (still) tween(0) else androidx.compose.animation.core.spring(stiffness = 1600f, visibilityThreshold = 0.02f)) }.invokeOnCompletion { CardMenu.close(); then() } }
    val aim = remember(o) { Aim() }
    DisposableEffect(o) { CardMenu.aside = true; onDispose { CardMenu.aside = false } }
    // A held Back swipe draws the menu back into its card; where it was let go it goes on from there, or comes out again.
    val drag = remember(o) { BackDrag() }
    fun shown() = come.value * (1f - drag.at.coerceIn(0f, 1f))
    SystemBack(true, drag) { val left = shown(); drag.take(); scope.launch { come.snapTo(left); leave() } }
    val at = lift.rect() ?: return
    Box(Modifier.fillMaxSize().onGloballyPositioned { root = it.positionInRoot() }) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = shown().coerceIn(0f, 1f) }.background(Color.Black.copy(alpha = if (G.light) 0.36f else 0.5f)).clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Close", role = Role.Button) { leave() }.semantics { contentDescription = "Close the menu" })
        lift.face?.let { face ->
            Box(Modifier.layout { m, c ->
                val p = m.measure(Constraints.fixed(at.width.roundToInt(), at.height.roundToInt()))
                layout(c.maxWidth, c.maxHeight) { p.place((at.left - root.x).roundToInt(), (at.top - root.y).roundToInt()) }
            }.clearAndSetSemantics {}.graphicsLayer { val s = 1f + 0.04f * shown(); scaleX = s; scaleY = s }
                .dropShadow(lift.shape, Shadow(radius = 28.dp, color = Color.Black.copy(alpha = 0.5f))).clip(lift.shape)) { face() }
        }
        val ground = sheetGround()
        Column(
            Modifier.layout { m, c ->
                val gap = 20.dp.roundToPx(); val edge = 16.dp.roundToPx()
                val card = Rect(at.left - root.x, at.top - root.y, at.right - root.x, at.bottom - root.y)
                val w = MENU.dp.roundToPx()
                val p = m.measure(Constraints(minWidth = w, maxWidth = w, maxHeight = c.maxHeight - 2 * edge))
                val right = c.maxWidth - card.right >= w + gap + edge
                val x = if (right) (card.right + gap).roundToInt() else (card.left - gap - w).roundToInt()
                val y = (card.center.y - p.height / 2f).roundToInt().coerceIn(edge, maxOf(edge, c.maxHeight - edge - p.height))
                aim.right = right; aim.y = (card.center.y - y).coerceIn(28.dp.toPx(), p.height - 28.dp.toPx())
                layout(c.maxWidth, c.maxHeight) {
                    p.placeWithLayer(x, y) {
                        alpha = (shown() * 1.6f).coerceIn(0f, 1f); val s = 0.86f + 0.14f * shown(); scaleX = s; scaleY = s
                        transformOrigin = TransformOrigin(if (right) 0f else 1f, aim.y / p.height)
                    }
                }
            }.drawBehind {
                // Its point stands level with the card's middle.
                val t = 9.dp.toPx(); val x = if (aim.right) 1f else size.width - 1f; val out = if (aim.right) -t else t
                drawPath(Path().apply { moveTo(x, aim.y - t); lineTo(x + out, aim.y); lineTo(x, aim.y + t); close() }, ground)
            }.dropShadow(RoundedCornerShape(G.rPanel), Shadow(radius = 32.dp, color = Color.Black.copy(alpha = 0.42f))).clip(RoundedCornerShape(G.rPanel)).background(ground)
                .semantics { paneTitle = "Options for ${o.item.title}" }.verticalScroll(rememberScrollState()).padding(8.dp),
        ) {
            val item = o.item
            if (o.head != null) o.head.invoke(true) else Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 8.dp)) {
                T(item.seriesTitle?.takeIf { item.isEpisode } ?: item.title, Type.sheet, Modifier.semantics { heading() }, maxLines = 2)
                val line = if (item.isEpisode) listOfNotNull(item.episodeLabel, item.title).joinToString("  ") else factsLine(item)
                if (line.isNotBlank()) T(line, Type.meta, Modifier.padding(top = 4.dp), maxLines = 1)
            }
            acts.forEach { a -> ActRow(a, tight = true) { haptic.choice(); leave { a.run() } } }
        }
    }
}
