package app.aurora.touch

import androidx.compose.ui.draw.clip
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import app.aurora.touch.design.G
import app.aurora.touch.design.Landing
import app.aurora.touch.design.Lift
import app.aurora.touch.design.LocalLanding
import app.aurora.touch.design.LocalStill
import app.aurora.touch.design.Look
import app.aurora.touch.design.Motion
import app.aurora.touch.design.Sky
import app.aurora.touch.design.Wear
import kotlinx.coroutines.launch
import app.aurora.touch.design.Flight
import app.aurora.touch.design.LocalFlight
import app.aurora.touch.design.LocalFlightFace
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlin.math.roundToInt

/** How far a held Back swipe has pulled the page out: 0 rests, 1 is off the screen. */
@Stable
class BackDrag {
    var at by mutableFloatStateOf(0f)
    /** How fast the finger moves the page, in pages a second. */
    private var speed = 0f
    private var seen: kotlin.time.TimeSource.Monotonic.ValueTimeMark? = null
    private var home: kotlinx.coroutines.Job? = null

    /** The finger has pulled the page to [to]. */
    fun follow(to: Float) {
        home?.cancel()
        val gone = seen?.elapsedNow()?.inWholeMicroseconds?.div(1_000_000f)
        speed = when { gone == null || gone > STALE -> 0f; gone < 0.001f -> speed; else -> speed * 0.4f + (to - at) / gone * 0.6f }
        at = to; seen = kotlin.time.TimeSource.Monotonic.markNow()
    }

    /** Where the finger left the page and how fast it was going. The page's own spring has both from here on. */
    fun take(): Pair<Float, Float> {
        home?.cancel()
        val fast = if ((seen?.elapsedNow()?.inWholeMilliseconds ?: Long.MAX_VALUE) > STALE * 1000f) 0f else speed.coerceIn(-FASTEST, FASTEST)
        return (at to fast).also { at = 0f; speed = 0f; seen = null }
    }

    /** The swipe was given up: the page springs home from where it was let go, with the speed it had. */
    fun letGo(scope: kotlinx.coroutines.CoroutineScope) {
        val (from, fast) = take()
        if (from <= 0f) return
        at = from
        home = scope.launch { Animatable(from).animateTo(0f, Motion.page(false), fast) { at = value.coerceAtLeast(0f) } }
    }

    private companion object { const val STALE = 0.1f; const val FASTEST = 8f }
}

private class Sheet(val depth: Int, val page: Page, start: Float, val lift: Lift?) {
    /** 0 in place, 1 gone. */
    val out = Animatable(start)
    var leaving by mutableStateOf(false)
    /** Goes by fading, not by sliding: the way out was not Back. */
    var fades by mutableStateOf(false)
    val landing = Landing()
}

/** The words of a page come in after its picture: this is how far they are at [k] of its way. */
internal fun wordsAt(k: Float): Float = ((k - 0.45f) / 0.55f).coerceIn(0f, 1f)

/**
 * The open pages over one tab. The picture of the card that opened a page lifts off, grows into the
 * picture at the head of that page, and the page's words come in after it; Back plays the same in
 * reverse, and a swipe pulls it with the finger. A page without such a picture slides in from the
 * right. The pages under the top one stay as they were, so each Back lands on the same place. With
 * reduced motion a page fades in place. [open] are the pages, the lowest first.
 */
@Composable
fun PageStack(nav: Nav, open: List<Page>, base: @Composable () -> Unit, page: @Composable (Page) -> Unit) {
    val still = LocalStill.current
    val sheets = remember { mutableStateListOf<Sheet>().apply { open.forEachIndexed { i, p -> add(Sheet(i, p, 0f, null)) } } }
    val saved = rememberSaveableStateHolder()
    val scope = rememberCoroutineScope()
    var root by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(open) {
        val held = sheets.filter { !it.leaving }
        val same = held.zip(open).takeWhile { (s, p) -> s.page == p }.size
        val away = held.drop(same)
        val fresh = open.drop(same)
        fun drop(s: Sheet) { s.lift?.away = { false }; s.lift?.nameAway = { false }; s.lift?.twins?.values?.forEach { it.away = { false } }; sheets.remove(s); if (sheets.none { it.depth == s.depth && it.page == s.page }) saved.removeState("${s.depth}:${s.page}") }
        val (pull, speed) = nav.drag.take()
        away.dropLast(1).forEach(::drop)
        val under = mutableListOf<Sheet>()
        away.lastOrNull()?.let { s ->
            // A page that another takes the place of stays where it is until that one has come over it.
            if (fresh.isNotEmpty()) { s.leaving = true; under += s } else {
                s.leaving = true
                s.fades = nav.jumped
                scope.launch {
                    // One turned round on its way in keeps the speed it has.
                    if (pull > 0f) s.out.snapTo(pull)
                    s.out.animateTo(1f, if (s.fades) tween(Motion.QUICK) else Motion.page(still), if (s.fades) 0f else if (pull > 0f || speed != 0f) speed else s.out.velocity)
                    drop(s)
                }
            }
        }
        val lift = Lift.take()
        // One still on its way out goes on under the new page. Only the very page that is opened again gives up its place at once: what it holds is kept once.
        fresh.forEachIndexed { i, p -> sheets.filter { it.leaving && it.depth == same + i && it.page == p }.forEach { under -= it; drop(it) } }
        fresh.forEachIndexed { i, p ->
            val top = i == fresh.lastIndex
            val s = Sheet(same + i, p, if (top) 1f else 0f, lift.takeIf { top && it?.rect() != null })
            sheets += s
            if (top) scope.launch { s.out.animateTo(0f, Motion.page(still)); under.forEach(::drop) }
        }
    }
    val top = sheets.lastOrNull { !it.leaving }
    fun outOf(s: Sheet): Float = if (s === top && nav.drag.at > s.out.value) nav.drag.at else s.out.value
    /** True while the picture of [s] is between its card and its page. A page scrolled past its picture has none to give back. */
    fun flies(s: Sheet): Boolean = !still && !s.fades && s.lift != null && outOf(s) > 0f && s.landing.rect?.let { it.bottom - root.y > it.height * 0.3f } == true
    /**
     * True while the page of [s] goes back into its card as a whole: it was scrolled past its picture, so there is no
     * picture left to give back, but the card it came from is still there.
     */
    fun folds(s: Sheet): Boolean = !still && !s.fades && s.lift != null && outOf(s) > 0f && (s.leaving || (s === top && nav.drag.at > 0f)) && !flies(s) && s.lift.rect() != null
    /** How far what lies under sheet number [i] is uncovered: 1 when nothing covers it. */
    fun clear(i: Int): Float = if (i >= sheets.size) 1f else minOf(outOf(sheets[i]), clear(i + 1))
    @Composable
    fun Layer(i: Int, leaving: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
        val covered = leaving || open.size > i
        Box(
            modifier.fillMaxSize().graphicsLayer {
                val c = clear(i)
                alpha = when { c <= 0f -> 0f; still -> 1f; else -> 0.45f + 0.55f * c }
                // Fully covered, it lies still: moved aside it would reach under the tablet's rail and take the rail's taps.
                if (!still && c > 0f && c < 1f && sheets.getOrNull(i)?.let { !it.fades && !flies(it) && !folds(it) } == true) translationX = -0.22f * size.width * (1f - c)
            }.then(if (covered) Modifier.clearAndSetSemantics {} else Modifier),
        ) { content() }
    }
    Box(Modifier.fillMaxSize().clipToBounds().onGloballyPositioned { root = it.positionInRoot() }) {
        Layer(0, false, content = base)
        // Four deep is enough to go back through at once; older ones come back from what they saved.
        sheets.toList().forEachIndexed { i, s ->
            if (i >= sheets.size - 4) key(s.depth, s.page, s) {
                // A film and a game have the room dark, whatever the look: each page wears its own colours while it moves.
                // A page on its way out is a picture and no more: it is drawn over the page under it, but lies below it for the finger,
                // so the first tap after Back is taken by what is seen coming.
                val shot = rememberGraphicsLayer()
                val parting = if (s.leaving) Modifier.zIndex(-1f).drawWithContent { outOf(s); shot.record { this@drawWithContent.drawContent() } } else Modifier
                Wear(sheets.take(i + 1).map { it.page }.palette) { Layer(i + 1, s.leaving, parting) {
                    val aloft = remember(s) { derivedStateOf { flies(s) } }
                    if (s.lift != null) LaunchedEffect(s) {
                        s.landing.aloft = { aloft.value }; s.lift.away = { aloft.value }
                        // The lettering flies where both ends have it: beside Home's big picture and on the film's page.
                        val both = { aloft.value && s.landing.name != null && s.lift.nameRect() != null }
                        s.landing.nameAloft = both; s.lift.nameAway = both
                        s.lift.twins.forEach { (which, a) -> val b = s.landing.twins.getValue(which); val two = { aloft.value && a.rect() != null && b.rect() != null }; a.away = two; b.away = two }
                    }
                    Box(
                        Modifier.fillMaxSize().graphicsLayer {
                            val o = outOf(s)
                            when {
                                o <= 0f || aloft.value -> {}
                                still || s.fades -> alpha = 1f - o
                                folds(s) -> s.lift?.rect()?.translate(-root)?.let { card ->
                                    val r = androidx.compose.ui.geometry.lerp(Rect(Offset.Zero, size), card, o.coerceIn(0f, 1f)); val z = r.width / size.width
                                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f); scaleX = z; scaleY = z; translationX = r.left; translationY = r.top
                                    // It is the top of the page that goes into the card, and it is gone by the time it lies on it.
                                    clip = true; shape = Pane((r.height / z).coerceAtMost(size.height), 20f * density * o / z.coerceAtLeast(0.1f)); alpha = ((1f - o) * 3f).coerceIn(0f, 1f)
                                }
                                else -> { translationX = o * size.width; shadowElevation = 24f * density * (1f - o) }
                            }
                        }.pointerInput(s.leaving) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(if (s.leaving) PointerEventPass.Initial else PointerEventPass.Main); if (s.leaving) e.changes.forEach { it.consume() } } } },
                    ) {
                        // The ground comes up first, then the picture crosses it, then the words.
                        Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (aloft.value) ((1f - outOf(s)) * 2.4f).coerceIn(0f, 1f) else 1f }.background(G.ground)) { if (s.lift != null && aloft.value) Sky(follow = true) }
                        if (s.lift != null && aloft.value) Flying(s.lift, s.landing, { root }) { 1f - outOf(s) }
                        Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (aloft.value) wordsAt(1f - outOf(s)) else 1f }) {
                            CompositionLocalProvider(LocalLanding provides s.landing) { saved.SaveableStateProvider("${s.depth}:${s.page}") { page(s.page) } }
                        }
                        if (s.lift != null && aloft.value) {
                            FlyingName(s.lift, s.landing, { root }) { 1f - outOf(s) }
                            s.lift.twins.forEach { (which, a) -> FlyingTwin(a, s.landing.twins.getValue(which), { root }) { 1f - outOf(s) } }
                        }
                    }
                } }
                if (s.leaving) Spacer(Modifier.fillMaxSize().drawBehind { outOf(s); drawLayer(shot) })
            }
        }
    }
}

/** The top [high] of a page, with corners of [round]. */
private data class Pane(val high: Float, val round: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = Outline.Rounded(RoundRect(0f, 0f, size.width, high, CornerRadius(round)))
}

/**
 * A card's own shape on its way to the straight edges of a page, [k] of the way there. Round corners open out. A child's cut
 * grows past the edges of the picture until none of it is left.
 */
private data class Morph(val from: Shape, val to: Shape, val k: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        if (k >= 0.995f) return to.createOutline(size, layoutDirection, density)
        val o = from.createOutline(size, layoutDirection, density)
        if (k <= 0f) return o
        fun CornerRadius.less() = CornerRadius(x * (1f - k), y * (1f - k))
        return when (o) {
            is Outline.Rectangle -> o
            is Outline.Rounded -> o.roundRect.let { r -> Outline.Rounded(RoundRect(r.left, r.top, r.right, r.bottom, r.topLeftCornerRadius.less(), r.topRightCornerRadius.less(), r.bottomRightCornerRadius.less(), r.bottomLeftCornerRadius.less())) }
            is Outline.Generic -> {
                val z = 1f + 0.9f * k * k
                val m = androidx.compose.ui.graphics.Matrix().apply { translate(size.width / 2f, size.height / 2f); scale(z, z); translate(-size.width / 2f, -size.height / 2f) }
                Outline.Generic(Path().apply { addPath(o.path); transform(m) })
            }
        }
    }
}

/** The film's lettering between the big picture it stood on and the page, [k] of the way there: one drawing, which moves and grows with the picture. */
@Composable
private fun FlyingName(lift: Lift, land: Landing, root: () -> Offset, k: () -> Float) {
    val face = lift.nameFace ?: return
    if (land.name == null) return
    Box(Modifier.clearAndSetSemantics {}.layout { m, c ->
        val a = lift.nameRect(); val b = land.name
        if (a == null || b == null) return@layout layout(c.maxWidth, c.maxHeight) {}
        val p = m.measure(Constraints(maxWidth = a.width.roundToInt().coerceAtLeast(1), maxHeight = a.height.roundToInt().coerceAtLeast(1)))
        layout(c.maxWidth, c.maxHeight) {
            val r = letteringAt(a, b, k()).translate(-root())
            p.placeWithLayer(r.left.roundToInt(), r.top.roundToInt()) { val z = r.height / a.height; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f); scaleX = z; scaleY = z }
        }
    }) { face() }
}

/** The facts or the main button between Home's big picture and the page, [k] of the way there: one place that moves, and in it what the first end says gives way to what the other says. */
@Composable
private fun FlyingTwin(a: app.aurora.touch.design.TwinSide, b: app.aurora.touch.design.TwinSide, root: () -> Offset, k: () -> Float) {
    val from = a.face ?: return; val to = b.face ?: return
    val solid = a.fill.alpha > 0f
    Box(Modifier.clearAndSetSemantics {}.layout { m, c ->
        val x = a.rect(); val y = b.rect()
        if (x == null || y == null) return@layout layout(c.maxWidth, c.maxHeight) {}
        val r = androidx.compose.ui.geometry.lerp(x, y, k().coerceIn(0f, 1f)).translate(-root())
        // A button's ground grows from the one size to the other. Lines of words keep the room each of them has.
        val p = m.measure(if (solid) Constraints.fixed(r.width.roundToInt().coerceAtLeast(1), r.height.roundToInt().coerceAtLeast(1)) else Constraints(maxWidth = maxOf(x.width, y.width).roundToInt(), maxHeight = maxOf(x.height, y.height).roundToInt()))
        layout(c.maxWidth, c.maxHeight) { p.place(r.left.roundToInt(), r.top.roundToInt()) }
    }.then(if (solid) Modifier.clip(G.pill).drawBehind { drawRect(androidx.compose.ui.graphics.lerp(a.fill, b.fill, k().coerceIn(0f, 1f))) } else Modifier), contentAlignment = if (solid) androidx.compose.ui.Alignment.Center else androidx.compose.ui.Alignment.TopStart) {
        Box(Modifier.graphicsLayer { alpha = (1f - k() * 2f).coerceIn(0f, 1f) }) { from() }
        Box(Modifier.graphicsLayer { alpha = (k() * 2f - 1f).coerceIn(0f, 1f) }) { to() }
    }
}

/** Where a film's lettering stands [k] of the way from [a] to [b]. It keeps its own proportions, and grows by its height. */
internal fun letteringAt(a: Rect, b: Rect, k: Float): Rect {
    val t = k.coerceIn(0f, 1f); val high = a.height + (b.height - a.height) * t
    return Rect(Offset(a.left + (b.left - a.left) * t, a.top + (b.top - a.top) * t), Size(a.width * high / a.height, high))
}

/**
 * The picture between its card and its page, [k] of the way there. Where both show the same one it is one drawing, whose crop
 * goes from the card's to the page's, and only what lies on the card fades. Where the page has another one, the card's goes on
 * until the page's has come over it from above, behind one soft edge: nowhere are the two seen through each other.
 */
@Composable
private fun Flying(lift: Lift, land: Landing, root: () -> Offset, k: () -> Float) {
    val draw = land.draw ?: return
    fun now(): Rect? { val a = lift.rect() ?: return null; val b = land.rect ?: return null; return androidx.compose.ui.geometry.lerp(a, b, k().coerceIn(0f, 1f)).translate(-root()) }
    val big = land.url != null
    val one = big && lift.url == land.url && lift.picture() != null
    val flight = remember(lift, land, one) { if (big) Flight(land.url.takeIf { one }, one && lift.melts, { if (one) lift.picture() else null }, { lift.rect()?.size }, { land.rect?.size }, k) else null }
    Box(
        Modifier.layout { m, c ->
            val r = now() ?: Rect.Zero
            val p = m.measure(Constraints.fixed(r.width.roundToInt().coerceAtLeast(1), r.height.roundToInt().coerceAtLeast(1)))
            layout(c.maxWidth, c.maxHeight) { p.place(r.left.roundToInt(), r.top.roundToInt()) }
        }.graphicsLayer { shape = Morph(lift.shape, land.shape, k().coerceIn(0f, 1f)); clip = true },
    ) {
        CompositionLocalProvider(LocalFlight provides flight) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (big) 1f else (k() * 2.6f).coerceIn(0f, 1f) }) { draw { wordsAt(k()) } }
            lift.face?.let { face ->
                val leaves = if (big && !one) Modifier.givesWay(k) else Modifier.graphicsLayer { alpha = (1f - k() * (if (one) 3f else 2.2f)).coerceIn(0f, 1f) }
                CompositionLocalProvider(LocalFlightFace provides true) { Box(Modifier.fillMaxSize().then(leaves)) { face() } }
            }
        }
    }
}

/** How much of a card's picture is still there [k] of the way, from its foot up: all of it until a third, nothing by nine tenths. */
internal fun staysAt(k: Float): Float = (1f - (k - 0.3f) / 0.6f).coerceIn(0f, 1f)

/** A card's picture that the page's own one takes the place of: it goes from above, behind one soft edge, and its foot melts as the page's does. */
private fun Modifier.givesWay(k: () -> Float): Modifier = graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent {
    val left = staysAt(k()); if (left <= 0f) return@drawWithContent
    drawContent()
    val soft = size.height * 0.35f; val edge = size.height + soft - (size.height + soft) * left
    if (left < 1f) drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, startY = edge - soft, endY = edge), blendMode = BlendMode.DstIn)
    val melt = (k() * 8f).coerceIn(0f, 1f)
    drawRect(Brush.verticalGradient(0f to Color.Black, 0.6f to Color.Black.copy(alpha = 1f - 0.66f * melt), 1f to Color.Black.copy(alpha = 1f - melt), startY = size.height * 0.56f, endY = size.height), blendMode = BlendMode.DstIn)
}
