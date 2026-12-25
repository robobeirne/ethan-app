package app.aurora.touch

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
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
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.aurora.touch.design.G
import app.aurora.touch.design.Look
import app.aurora.touch.design.Wear
import app.aurora.touch.design.LocalStill
import app.aurora.touch.design.Motion
import kotlinx.coroutines.launch

/** How far a held Back swipe has pulled the page out: 0 rests, 1 is off the screen. */
@Stable
class BackDrag { var at by mutableFloatStateOf(0f) }

/** Where the card last touched stands, so its page grows out of it. Taken by the page that opens. */
object Origin {
    private var from: Rect? = null
    fun mark(r: Rect) { from = r }
    fun take(): Rect? = from.also { from = null }
}

/** Remembers where this card stands when a finger comes down on it. */
fun Modifier.origin(): Modifier = composed {
    val at = remember { arrayOfNulls<LayoutCoordinates>(1) }
    onGloballyPositioned { at[0] = it }.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                if (e.changes.any { it.pressed && !it.previousPressed }) at[0]?.takeIf { it.isAttached }?.let { Origin.mark(it.boundsInRoot()) }
            }
        }
    }
}

private class Sheet(val depth: Int, val page: Page, start: Float, val from: Rect?) {
    /** 0 in place, 1 gone. */
    val out = Animatable(start)
    var leaving by mutableStateOf(false)
    /** Goes by fading, not by sliding: the way out was not Back. */
    var fades by mutableStateOf(false)
}

/**
 * The open pages over the tabs. A page slides in from the right, or grows out of the card that
 * opened it; Back takes it out the same way, and a swipe pulls it with the finger. The pages under
 * the top one stay as they were, so each Back lands on the same place. With reduced motion a page
 * fades in place.
 */
@Composable
fun PageStack(nav: Nav, base: @Composable () -> Unit, page: @Composable (Page) -> Unit) {
    val still = LocalStill.current
    val sheets = remember { mutableStateListOf<Sheet>().apply { nav.pages.forEachIndexed { i, p -> add(Sheet(i, p, 0f, null)) } } }
    val saved = rememberSaveableStateHolder()
    val scope = rememberCoroutineScope()
    val corner = G.rCard.value
    val asked = nav.pages.toList()
    var root by remember { mutableStateOf(Rect.Zero) }
    LaunchedEffect(asked) {
        val held = sheets.filter { !it.leaving }
        val same = held.zip(asked).takeWhile { (s, p) -> s.page == p }.size
        val away = held.drop(same)
        val fresh = asked.drop(same)
        fun drop(s: Sheet) { sheets.remove(s); if (sheets.none { it.depth == s.depth && it.page == s.page }) saved.removeState("${s.depth}:${s.page}") }
        val pull = nav.drag.at
        nav.drag.at = 0f
        away.dropLast(1).forEach(::drop)
        away.lastOrNull()?.let { s ->
            if (fresh.isNotEmpty()) drop(s) else {
                s.leaving = true
                s.fades = nav.jumped
                scope.launch {
                    if (pull > 0f) s.out.snapTo(pull)
                    s.out.animateTo(1f, if (s.fades) tween(Motion.QUICK) else Motion.page(still))
                    drop(s)
                }
            }
        }
        val from = Origin.take()
        if (fresh.isNotEmpty()) sheets.filter { it.leaving }.forEach(::drop)
        fresh.forEachIndexed { i, p ->
            val top = i == fresh.lastIndex
            val s = Sheet(same + i, p, if (top) 1f else 0f, from.takeIf { top && p is Page.Title && it != null && it.width > 0f })
            sheets += s
            if (top) scope.launch { s.out.animateTo(0f, Motion.page(still)) }
        }
    }
    val top = sheets.lastOrNull { !it.leaving }
    fun outOf(s: Sheet): Float = if (s === top && nav.drag.at > s.out.value) nav.drag.at else s.out.value
    /** How far what lies under sheet number [i] is uncovered: 1 when nothing covers it. */
    fun clear(i: Int): Float = if (i >= sheets.size) 1f else minOf(outOf(sheets[i]), clear(i + 1))
    @Composable
    fun Layer(i: Int, leaving: Boolean, content: @Composable () -> Unit) {
        val covered = leaving || asked.size > i
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val c = clear(i)
                alpha = when { c <= 0f -> 0f; still -> 1f; else -> 0.45f + 0.55f * c }
                // Fully covered, it lies still: moved aside it would reach under the tablet's rail and take the rail's taps.
                if (!still && c > 0f && c < 1f && sheets.getOrNull(i)?.let { it.from == null && !it.fades } == true) translationX = -0.22f * size.width * (1f - c)
            }.then(if (covered) Modifier.clearAndSetSemantics {} else Modifier),
        ) { content() }
    }
    Box(Modifier.fillMaxSize().clipToBounds().onGloballyPositioned { root = Rect(it.positionInRoot(), Size(it.size.width.toFloat(), it.size.height.toFloat())) }) {
        Layer(0, false, base)
        // Four deep is enough to go back through at once; older ones come back from what they saved.
        sheets.toList().forEachIndexed { i, s ->
            if (i >= sheets.size - 4) key(s.depth, s.page, s) {
                // A film and a game have the room dark, whatever the look: each page wears its own colours while it moves.
                Wear(if (s.page.dark) Look.stage else Look.now) { Layer(i + 1, s.leaving) {
                    Box(
                        Modifier.fillMaxSize().graphicsLayer {
                            val o = outOf(s)
                            when {
                                o <= 0f -> {}
                                still || s.fades -> alpha = 1f - o
                                s.from != null -> {
                                    // Out of the card: the page at the card's width, its corner on the card's corner.
                                    val f = s.from
                                    val k = 1f - o
                                    val w = lerp(f.width / size.width, 1f, k)
                                    transformOrigin = TransformOrigin(0f, 0f)
                                    scaleX = w; scaleY = w
                                    translationX = lerp(f.left - root.left, 0f, k)
                                    translationY = lerp(f.top - root.top, 0f, k)
                                    alpha = (k * 3.2f).coerceAtMost(1f)
                                    shape = Window(lerp(f.height / w, size.height, k), lerp(corner * density / w, 0f, k))
                                    clip = true
                                }
                                else -> { translationX = o * size.width; shadowElevation = 24f * density * (1f - o) }
                            }
                        }.background(G.ground).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
                    ) { saved.SaveableStateProvider("${s.depth}:${s.page}") { page(s.page) } }
                } }
            }
        }
    }
}

private fun lerp(a: Float, b: Float, k: Float) = a + (b - a) * k

/** The top [height] of a page, with round corners. */
private class Window(private val height: Float, private val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(0f, 0f, size.width, height.coerceIn(1f, size.height.coerceAtLeast(1f)), CornerRadius(radius.coerceAtLeast(0f))))
}
