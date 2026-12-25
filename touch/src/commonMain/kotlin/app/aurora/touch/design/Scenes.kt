package app.aurora.touch.design

import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.aurora.silo.look.Mark
import app.aurora.silo.look.Scene
import app.aurora.silo.look.Scenery
import kotlinx.coroutines.Dispatchers
import org.jetbrains.compose.resources.decodeToImageBitmap
import kotlinx.coroutines.withContext

/**
 * The painted scene of a look, drawn once into a picture and then only copied: a page over it costs
 * the same as one over a plain colour. The last two are kept, so turning the phone and back paints nothing.
 */
object SceneArt {
    private data class Key(val scene: Scene, val part: Scenery.Part, val w: Int, val h: Int, val more: Int, val covered: Boolean)
    private var kept: List<Pair<Key, ImageBitmap>> = emptyList()

    fun ready(scene: Scene, size: IntSize, part: Scenery.Part = Scenery.Part.Ground, more: Int = 0, covered: Boolean = false): ImageBitmap? = kept.firstOrNull { it.first == Key(scene, part, size.width, size.height, more, covered) }?.second

    /** Paints [part] of the scene of a page [size] big. [cut] keeps only that much of its top right corner. [more] px of the scene run on under the page's foot, behind the bar. [covered]: cards lie over its foot from side to side. */
    suspend fun paint(scene: Scene, size: IntSize, density: Float, part: Scenery.Part = Scenery.Part.Ground, cut: IntSize = size, more: Int = 0, covered: Boolean = false): ImageBitmap = ready(scene, size, part, more, covered)
        ?: withContext(Dispatchers.Default) { picture(scene, size) ?: draw(scene, size, density, part, cut, more, covered) }.also { kept = (listOf(Key(scene, part, size.width, size.height, more, covered) to it) + kept).take(5) }

    /** A scene that is a picture, cut to fill a page of [size]: the tall one for a page that stands. Null where the scene is a drawing, or its file cannot be read. */
    private suspend fun picture(scene: Scene, size: IntSize): ImageBitmap? {
        val name = Scenery.picture(scene) ?: return null
        val whole = try { app.aurora.touch.res.Res.readBytes("files/looks/$name${if (size.height > size.width) "_tall" else ""}.webp").decodeToImageBitmap() }
            catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { return null }
        val (x, y, w, h) = Scenery.crop(whole.width, whole.height, size.width, size.height).toList()
        // Kept no larger than it was made: a page draws it as large as it stands.
        val fit = minOf(1f, w / size.width.toFloat())
        val out = ImageBitmap((size.width * fit).toInt().coerceAtLeast(1), (size.height * fit).toInt().coerceAtLeast(1))
        Canvas(out).drawImageRect(whole, IntOffset(x, y), IntSize(w, h), IntOffset.Zero, IntSize(out.width, out.height), androidx.compose.ui.graphics.Paint().apply { filterQuality = androidx.compose.ui.graphics.FilterQuality.High })
        return out
    }

    /** A whole page of [w] x [h] dp in small, [wide] dp wide: the picture on a card of the chooser. */
    suspend fun small(scene: Scene, wide: Float, density: Float, w: Float = 640f, h: Float = 420f): ImageBitmap = withContext(Dispatchers.Default) {
        val d = density * wide / w
        val size = IntSize((w * d).toInt().coerceAtLeast(1), (h * d).toInt().coerceAtLeast(1))
        picture(scene, size) ?: draw(scene, size, d, Scenery.Part.All, size)
    }

    private fun draw(scene: Scene, size: IntSize, density: Float, part: Scenery.Part, cut: IntSize, more: Int = 0, covered: Boolean = false): ImageBitmap {
        val art = ImageBitmap(cut.width.coerceAtLeast(1), (cut.height + more).coerceAtLeast(1))
        val full = Size(size.width.toFloat(), (size.height + more).toFloat())
        CanvasDrawScope().draw(Density(density), LayoutDirection.Ltr, Canvas(art), full) {
            translate((cut.width - size.width).toFloat(), 0f) {
                val w = full.width / density; val h = size.height / density
                val all = Scenery.of(scene, w, h, part).let { if ((w < 600f || covered && (scene == Scene.Sea || scene == Scene.Sweets)) && part != Scenery.Part.All && part.ground) clear(scene, it, w, h) else it }
                // A hand's screen shows more ground between the cards than the television does, and space is full of light.
                // On a phone the new world's edge is a flatter one of its own, drawn on behind the bar.
                if (scene == Scene.Space && part.ground) { marks(all.take(1)); marks(nebula(w, h)); marks(if (w >= 600f) all.drop(4) else world(w, h + more / density - WORLD)) }
                // On a phone a child's page of leaf cards ends early: the floor of the forest fills what is left.
                else if (scene == Scene.Jungle && part.ground && w < 600f) { marks(all); marks(app.aurora.silo.look.Undergrowth.of(w, h).dropLast(STOOLS)) }
                else if (scene == Scene.Blinds && part.ground) { marks(all.take(1)); marks(slats(w, h)) }
                else marks(all)
            }
        }
        return art
    }
}

/** The marks of the three toadstools, the last ones on the forest's floor. */
private const val STOOLS = 21

/**
 * A place's ground on a phone, where cards run from side to side and the bar lies on the foot: only what reads as water, wood
 * or a wall. A coral, a cupcake or a toadstool would show in halves between two cards, so none is there; whole ones stand in the
 * room kept for them, beside a page's name and on the big picture.
 */
private fun clear(scene: Scene, all: List<Mark>, w: Float, h: Float): List<Mark> = when (scene) {
    // The water, its beams and the two hills far off.
    Scene.Sea -> all.take(9)
    // The wall and the counter, then the awning: two marks for each of its stripes.
    Scene.Sweets -> maxOf(10, (w / (40f * minOf(w, h) / 540f)).toInt()).let { k -> all.take(3) + all.takeLast(2 * k) }
    else -> all
}

/**
 * What Outer Space hangs behind a child's cards: black, with two clouds of teal gas, a dust of stars and the paths of four moons.
 * The paths are the place's own line, long thin arcs that no other look has. They run behind the cards and never behind words.
 */
private fun nebula(w: Float, h: Float): List<Mark> = buildList {
    val m = maxOf(w, h)
    add(Mark.Run(0f, 0f, 0f, h, listOf(0f to 0xFF051418, 0.5f to 0xFF03080A, 1f to 0xFF020507)))
    // Behind a list on a phone only the gutters and the gaps show the sky: there the clouds are lit brighter.
    if (w < 600f) { add(Mark.Glow(w * 0.0f, h * 0.38f, m * 0.28f, 0x80109A94)); add(Mark.Glow(w * 1.0f, h * 0.62f, m * 0.30f, 0x6B0E7F92)) }
    add(Mark.Glow(w * 0.90f, h * 0.10f, m * 0.46f, 0x6614A39C)); add(Mark.Glow(w * 0.08f, h * 0.72f, m * 0.42f, 0x4D0E7C8C)); add(Mark.Glow(w * 0.96f, h * 0.74f, m * 0.30f, 0x40159A86))
    // Four paths round one far sun beyond the top right corner, each with its moon.
    val cx = w * 1.02f; val cy = h * 0.04f; val unit = minOf(w, h)
    for ((i, k) in listOf(0.34f, 0.62f, 0.98f, 1.42f).withIndex()) {
        val r = unit * k
        add(Mark.Shape("M${cx - r},$cy a$r,$r 0 1,0 ${2 * r},0 a$r,$r 0 1,0 ${-2 * r},0 Z", if (i % 2 == 0) 0x4D7BF0E6 else 0x337BF0E6, if (i == 0) 1.6f else 1.1f))
        val t = listOf(2.62f, 2.05f, 2.50f, 1.86f)[i]; val x = cx + r * kotlin.math.cos(t); val y = cy + r * kotlin.math.sin(t); val s = listOf(4f, 6.5f, 5f, 8f)[i]
        add(Mark.Glow(x, y, s * 3f, 0x4D7BF0E6))
        add(Mark.Run(x - s, y - s, x + s, y + s, listOf(0f to 0xFFD9FFFA, 1f to 0xFF1F7F86), "M${x - s},$y a$s,$s 0 1,0 ${2 * s},0 a$s,$s 0 1,0 ${-2 * s},0 Z"))
    }
    val r = kotlin.random.Random(41)
    // No star stands behind words: not where the rows' names are at the left, nor beside the big picture of a wide page.
    fun read(x: Float, y: Float) = y > 0.16f && (x < 0.62f || w >= 600f && y in 0.30f..0.74f)
    repeat(190) { i -> val x = r.nextFloat(); val y = r.nextFloat(); if (!read(x, y)) add(Mark.Dot(w * x, h * y, 0.6f + (i % 5) * 0.28f, if (i % 7 == 0) 0xE6CFF7FF else if (i % 5 == 0) 0xD9FFE9C9 else 0x99FFFFFF)) }
    // A few near stars with four points, in the gutters and between the rows.
    if (w < 600f) listOf(0.022f to 0.30f, 0.978f to 0.245f, 0.976f to 0.47f, 0.024f to 0.55f, 0.50f to 0.655f, 0.975f to 0.71f, 0.025f to 0.80f, 0.60f to 0.90f).forEachIndexed { i, (x, y) ->
        val r1 = if (i % 3 == 0) 7f else 5f; val a = w * x; val b = h * y; val q = r1 * 0.16f
        add(Mark.Glow(a, b, r1 * 2.2f, 0x40CFF7FF))
        add(Mark.Shape("M$a ${b - r1} Q${a + q} ${b - q} ${a + r1} $b Q${a + q} ${b + q} $a ${b + r1} Q${a - q} ${b + q} ${a - r1} $b Q${a - q} ${b - q} $a ${b - r1}Z", if (i % 2 == 0) 0xF2FFF3C4 else 0xF2CFF7FF))
    }
}

/** How far above the window's foot the new world's edge stands on a phone: over the bar, and under the last thing a page shows there. */
internal const val WORLD = 94f

/**
 * The edge of a new world along a phone's foot, highest at [top] and flat enough to leave the page at its left side beside the bar.
 * No card stands before it: what a page holds has gone by then.
 */
private fun world(w: Float, top: Float): List<Mark> = buildList {
    val r = w * 4.2f; val x = w * 0.80f; val y = top + r
    fun n(f: Float) = ((f * 10).toInt() / 10f).toString()
    add(Mark.Glow(x, top + 10f, w * 0.40f, 0x2E38D6C8))
    add(Mark.Run(x, top, x, top + 64f, listOf(0f to 0xFF14414F, 1f to 0xFF071019), "M${n(x - r)},${n(y)} a${n(r)},${n(r)} 0 1,0 ${n(2 * r)},0 a${n(r)},${n(r)} 0 1,0 ${n(-2 * r)},0 Z"))
    val a = 0.24f; val dx = r * kotlin.math.sin(a); val dy = r * kotlin.math.cos(a)
    for ((wide, c) in listOf(7f to 0x1F6CF0E4L, 3f to 0x476CF0E4L, 1.1f to 0xD9C9FFF8)) add(Mark.Shape("M${n(x - dx)},${n(y - dy)} A${n(r)},${n(r)} 0 0,1 ${n(x + dx)},${n(y - dy)}", c, wide))
}

/** The light of a window on a wall in Noir: seven clean slats leaning from the top right corner, each with sharp edges, thinner the further they fall. */
private fun slats(w: Float, h: Float): List<Mark> = buildList {
    val m = minOf(w, h); val step = m * 0.075f
    repeat(7) { i ->
        val y = m * 0.05f + i * step; val deep = step * 0.46f; val fall = m * 0.20f; val x0 = w - m * (0.72f - i * 0.03f)
        val a = 0x26 - i * 4
        add(Mark.Run(x0, 0f, w, 0f, listOf(0f to 0x00FFFFFFL, 0.55f to ((a.toLong() shl 24) or 0xFFFFFF), 1f to ((a.toLong() shl 24) or 0xFFFFFF)), "M$x0 ${y + fall}L$w ${y}L$w ${y + deep}L$x0 ${y + deep + fall}Z"))
    }
}

/** Draws [marks], whose numbers are in dp. */
fun DrawScope.marks(marks: List<Mark>) = scale(density, density, Offset.Zero) {
    val page = Size(size.width / density, size.height / density)
    for (m in marks) when (m) {
        is Mark.Run -> {
            val brush = Brush.linearGradient(*m.stops.map { it.first to Color(it.second) }.toTypedArray(), start = Offset(m.x0, m.y0), end = Offset(m.x1, m.y1))
            val p = m.path
            if (p == null) drawRect(brush, size = page) else drawPath(PathParser().parsePathString(p).toPath(), brush)
        }
        is Mark.Glow -> drawCircle(Brush.radialGradient(listOf(Color(m.color), Color(m.color).copy(alpha = 0f)), Offset(m.x, m.y), m.r), m.r, Offset(m.x, m.y))
        is Mark.Dot -> drawCircle(Color(m.color), m.r, Offset(m.x, m.y))
        is Mark.Shape -> PathParser().parsePathString(m.path).toPath().let { p ->
            if (m.stroke > 0f) drawPath(p, Color(m.color), style = Stroke(m.stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)) else drawPath(p, Color(m.color))
        }
    }
}

/**
 * The ground of a look that paints a scene: its colour at once, the scene as soon as it is drawn. It hangs
 * under the clock and stands on the bar, so neither hides what it shows. What hangs beside a page's name is
 * [SceneSign]'s, for only the page knows whether that place is clear.
 */
@Composable
internal fun SceneGround(look: Palette, modifier: Modifier) {
    if (Scenery.picture(look.scene) != null) return PictureGround(look, modifier)
    var size by remember { mutableStateOf(IntSize.Zero) }
    var art by remember(look.scene) { mutableStateOf<ImageBitmap?>(null) }
    val d = LocalDensity.current
    val drop = WindowInsets.statusBars.getTop(d)
    val foot = with(d) { app.aurora.touch.LocalFoot.current.dp.roundToPx() }
    // The new world's rim runs across the page's last line: drawn long, that one line would be a bright bar down the edge. Its scene goes on behind the bar instead.
    val more = if (look.scene == Scene.Space) foot else 0
    val covered = LocalCovered.current
    LaunchedEffect(look.scene, size, more, covered) { if (size.width > 0 && size.height > 0) art = SceneArt.paint(look.scene, size, d.density, Scenery.Part.Wall, more = more, covered = covered) }
    Box(modifier.onSizeChanged { full -> val it = IntSize(full.width, (full.height - drop - foot).coerceAtLeast(1)); size = it; SceneArt.ready(look.scene, it, Scenery.Part.Wall, more, covered)?.let { a -> art = a } }.graphicsLayer().drawBehind {
        val a = art
        if (a == null || a.width < this.size.width || a.height + drop + foot < this.size.height) drawRect(look.ground)
        if (a != null) {
            // The strips above and below are the scene's own first and last line, drawn long.
            if (drop > 0) drawImage(a, IntOffset.Zero, IntSize(a.width, 1), IntOffset.Zero, IntSize(a.width, drop))
            if (foot > more) drawImage(a, IntOffset(0, a.height - 1), IntSize(a.width, 1), IntOffset(0, drop + a.height), IntSize(a.width, foot + 1))
            drawImage(a, topLeft = Offset(0f, drop.toFloat()))
        }
    })
}

/**
 * A look's ground that is a picture. It fills the window, under the clock and under the bar. At the top of a child's Home it is what the
 * page shows ([LocalStage]). Under rows of cards, a list or a form it steps back into the page's own colour, so words and posters come first.
 */
@Composable
private fun PictureGround(look: Palette, modifier: Modifier) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    var art by remember(look.scene) { mutableStateOf<ImageBitmap?>(null) }
    val d = LocalDensity.current
    LaunchedEffect(look.scene, size) { if (size.width > 0 && size.height > 0) art = SceneArt.paint(look.scene, size, d.density, Scenery.Part.Wall) }
    val stage = LocalStage.current
    Box(modifier.onSizeChanged { size = it; SceneArt.ready(look.scene, it, Scenery.Part.Wall)?.let { a -> art = a } }.graphicsLayer().drawBehind {
        drawRect(look.ground)
        val a = art ?: return@drawBehind
        val clear = stage?.clear?.invoke()?.coerceIn(0f, 1f) ?: 0f
        drawImage(a, dstSize = IntSize(this.size.width.toInt() + 1, this.size.height.toInt() + 1), filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium)
        if (look.spec.light) return@drawBehind
        drawRect(Brush.verticalGradient(0f to look.ground.copy(alpha = 0.42f), 0.12f to Color.Transparent, 0.40f to Color.Transparent, 0.80f to look.ground.copy(alpha = 0.66f), 1f to look.ground.copy(alpha = 0.90f)))
        drawRect(look.ground, alpha = 0.66f * (1f - clear))
    })
}

/** How clear the picture behind a child's Home stands: 1 with the page at its top, 0 among its rows. */
class Stage(val clear: () -> Float)
internal val LocalStage = androidx.compose.runtime.staticCompositionLocalOf<Stage?> { null }

/** Whether the look's ground is a picture, which a child's Home leaves open at its top. */
val pictured: Boolean @Composable get() = Scenery.picture(G.scene) != null

/** True on a wide page whose rows of cards run over the scene's foot: what grows there would show in stumps between them. */
internal val LocalCovered = androidx.compose.runtime.staticCompositionLocalOf { false }

/** What a scene hangs beside the page's name, whole or not at all: as clear as [clear] says. */
@Composable
internal fun BoxScope.SceneSign(clear: () -> Float) {
    val (w, h) = signRoom() ?: return
    ScenePiece(Scenery.Part.Sign, w, h, Modifier.align(Alignment.TopEnd).graphicsLayer { alpha = clear().coerceIn(0f, 1f) })
}

/** How far down its piece whoever sits there touches what it sits on: the parrot with its claws, a cupcake with its foot. The others only lean over the edge. */
private fun seat(scene: Scene): Float = when (scene) { Scene.Jungle -> 0.655f; Scene.Sweets -> 0.775f; else -> 0.72f }

/**
 * Who sits on the edge of a child's big picture and leaves with it: a drawing of its own, whole on every side, which stands on that
 * edge where its [seat] is. It is painted once and then only copied. [scale] makes it larger on a tablet, and [up] is how far the
 * edge it sits on stands above the picture's own, as the icing does.
 */
@Composable
internal fun SceneSitter(modifier: Modifier = Modifier, scale: Float = 1f, up: Dp = 0.dp) {
    val scene = G.scene
    val piece = remember(scene) { Scenery.sitter(scene) } ?: return
    val d = LocalDensity.current.density
    val art by produceState<ImageBitmap?>(null, piece, d, scale) {
        value = withContext(Dispatchers.Default) {
            val size = IntSize((piece.w * scale * d).toInt().coerceAtLeast(1), (piece.h * scale * d).toInt().coerceAtLeast(1)); val out = ImageBitmap(size.width, size.height)
            CanvasDrawScope().draw(Density(d * scale), LayoutDirection.Ltr, Canvas(out), Size(size.width.toFloat(), size.height.toFloat())) { marks(piece.marks) }
            out
        }
    }
    // It takes no room of its own.
    val sits = seat(scene)
    Box(modifier.layout { m, c -> val p = m.measure(androidx.compose.ui.unit.Constraints()); layout(p.width, 0) { p.place(0, -(p.height * sits + up.toPx()).toInt()) } }.size((piece.w * scale).dp, (piece.h * scale).dp).drawBehind { art?.let { drawImage(it) } })
}

/** A scene's garland or awning, hung in front of the page along its top edge: what scrolls goes away behind it, so no word is ever struck through. */
@Composable
internal fun SceneHem(modifier: Modifier = Modifier) {
    val high = hem()
    if (high == 0.dp) return
    val scene = G.scene
    val page = LocalWindowInfo.current.containerSize
    val d = LocalDensity.current
    val cut = with(d) { IntSize(page.width, high.roundToPx()) }
    val drop = WindowInsets.statusBars.getTop(d)
    var art by remember(scene, page) { mutableStateOf(SceneArt.ready(scene, page, Scenery.Part.Hem)) }
    LaunchedEffect(scene, page) { if (page.width > 0 && page.height > 0) art = SceneArt.paint(scene, page, d.density, Scenery.Part.Hem, cut) }
    Box(modifier.fillMaxWidth().height(with(d) { drop.toDp() } + high).drawBehind {
        val a = art ?: return@drawBehind
        // The cloth runs on up behind the clock.
        if (drop > 0) drawImage(a, IntOffset.Zero, IntSize(a.width, 1), IntOffset((size.width - a.width).toInt(), 0), IntSize(a.width, drop))
        drawImage(a, topLeft = Offset(size.width - a.width, drop.toFloat()))
    })
}

/** The top right [w] by [h] of one part of a scene, below the clock. */
@Composable
private fun ScenePiece(part: Scenery.Part, w: Dp, h: Dp, modifier: Modifier) {
    val scene = G.scene
    val page = LocalWindowInfo.current.containerSize
    val d = LocalDensity.current
    val cut = with(d) { IntSize(w.roundToPx(), h.roundToPx()) }
    var art by remember(scene, page, part) { mutableStateOf(SceneArt.ready(scene, page, part)) }
    LaunchedEffect(scene, page, part) { if (page.width > 0 && page.height > 0) art = SceneArt.paint(scene, page, d.density, part, cut) }
    // A glow that is cut off shows a corner: the piece melts away at its left side and its foot.
    Box(modifier.windowInsetsPadding(WindowInsets.statusBars).width(w).height(h).graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawBehind {
        val a = art ?: return@drawBehind
        drawImage(a, topLeft = Offset(size.width - a.width, 0f))
        drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.14f to Color.Black), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
        drawRect(Brush.verticalGradient(0.84f to Color.Black, 1f to Color.Transparent), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
    })
}

/** The last of the day through a window: what a look for bright rooms leaves on a film's own page once its lights are down. */
@Composable
internal fun EveningLight(look: Palette, modifier: Modifier) = androidx.compose.foundation.Canvas(modifier) {
    drawRect(look.ground)
    val w = size.width; val h = size.height
    // One lamp, low at the right: wide, soft and without an edge, so it never runs behind the words as a stripe.
    val r = maxOf(w, h) * 0.72f; val at = Offset(w * 1.04f, h * 0.46f)
    drawCircle(Brush.radialGradient(0f to look.halo.copy(alpha = 0.26f), 0.35f to look.halo.copy(alpha = 0.13f), 0.7f to look.halo.copy(alpha = 0.035f), 1f to look.halo.copy(alpha = 0f), center = at, radius = r), r, at)
}

/** A look's scene in small, filling a card [wide] dp wide and [ratio] times as wide as high. */
@Composable
fun LookPicture(p: Palette, wide: Float, ratio: Float, modifier: Modifier) {
    val density = LocalDensity.current.density
    val art by produceState<ImageBitmap?>(null, p.id) { if (p.scene != Scene.Plain && p.scene != Scene.Aurora) value = SceneArt.small(p.scene, wide, density, 400f, 400f / ratio) }
    Box(modifier.drawBehind {
        drawRect(p.ground)
        art?.let { drawImage(it, dstSize = IntSize(size.width.toInt(), size.height.toInt())) }
    }) { if (p.scene == Scene.Aurora) Sky(Modifier.fillMaxSize(), look = p, strength = 1.3f) }
}

/**
 * The shadow of a venetian blind in the far top corner of a picture: the Noir look's own light. Five wide slats, soft on both
 * sides, no darker than a sixth, which thin out towards the middle and leave [subject] alone.
 */
@Composable
internal fun BoxScope.BlindShadow(subject: (Size) -> Offset?) = androidx.compose.foundation.Canvas(Modifier.matchParentSize().graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }) {
    val reach = minOf(size.width, size.height) * 0.86f; val slat = reach * 0.15f
    // One gradient square across the slats, over and over: each comes and goes without an edge.
    val lean = 0.14f; val along = kotlin.math.sqrt(1f + lean * lean); val from = Offset(size.width, 0f)
    val to = from + Offset(lean / along * slat, slat / along)
    val shade = Color.Black
    drawRect(Brush.linearGradient(0f to shade.copy(alpha = 0f), 0.22f to shade.copy(alpha = 0.10f), 0.40f to shade.copy(alpha = 0.17f), 0.52f to shade.copy(alpha = 0.17f), 0.70f to shade.copy(alpha = 0.10f), 0.92f to shade.copy(alpha = 0f), 1f to shade.copy(alpha = 0f), start = from, end = to, tileMode = androidx.compose.ui.graphics.TileMode.Repeated))
    val keep = androidx.compose.ui.graphics.BlendMode.DstIn
    drawRect(Brush.radialGradient(0f to shade, 0.45f to shade.copy(alpha = 0.85f), 1f to Color.Transparent, center = Offset(size.width * 1.02f, -size.height * 0.02f), radius = reach), blendMode = keep)
    subject(size)?.let { s -> val r = reach * 0.42f; drawCircle(Brush.radialGradient(0f to shade, 0.55f to shade.copy(alpha = 0.9f), 1f to Color.Transparent, center = s, radius = r), r, s, blendMode = androidx.compose.ui.graphics.BlendMode.DstOut) }
}
