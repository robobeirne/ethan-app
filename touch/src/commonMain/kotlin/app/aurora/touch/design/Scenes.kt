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
import kotlinx.coroutines.withContext

/**
 * The painted scene of a look, drawn once into a picture and then only copied: a page over it costs
 * the same as one over a plain colour. The last two are kept, so turning the phone and back paints nothing.
 */
object SceneArt {
    private data class Key(val scene: Scene, val part: Scenery.Part, val w: Int, val h: Int)
    private var kept: List<Pair<Key, ImageBitmap>> = emptyList()

    fun ready(scene: Scene, size: IntSize, part: Scenery.Part = Scenery.Part.Ground): ImageBitmap? = kept.firstOrNull { it.first == Key(scene, part, size.width, size.height) }?.second

    /** Paints [part] of the scene of a page [size] big. [cut] keeps only that much of its top right corner. */
    suspend fun paint(scene: Scene, size: IntSize, density: Float, part: Scenery.Part = Scenery.Part.Ground, cut: IntSize = size): ImageBitmap = ready(scene, size, part)
        ?: withContext(Dispatchers.Default) { draw(scene, size, density, part, cut) }.also { kept = (listOf(Key(scene, part, size.width, size.height) to it) + kept).take(5) }

    /** A whole page of [w] x [h] dp in small, [wide] dp wide: the picture on a card of the chooser. */
    suspend fun small(scene: Scene, wide: Float, density: Float, w: Float = 640f, h: Float = 420f): ImageBitmap = withContext(Dispatchers.Default) {
        val d = density * wide / w
        val size = IntSize((w * d).toInt().coerceAtLeast(1), (h * d).toInt().coerceAtLeast(1))
        draw(scene, size, d, Scenery.Part.All, size)
    }

    private fun draw(scene: Scene, size: IntSize, density: Float, part: Scenery.Part, cut: IntSize): ImageBitmap {
        val art = ImageBitmap(cut.width.coerceAtLeast(1), cut.height.coerceAtLeast(1))
        val full = Size(size.width.toFloat(), size.height.toFloat())
        CanvasDrawScope().draw(Density(density), LayoutDirection.Ltr, Canvas(art), full) {
            translate((cut.width - size.width).toFloat(), 0f) {
                val w = full.width / density; val h = full.height / density
                val all = Scenery.of(scene, w, h, part)
                // A hand's screen shows more ground between the cards than the television does, and space is full of light.
                // On a phone the new world's edge rises a little higher, clear of the bar.
                if (scene == Scene.Space && part.ground) { marks(all.take(1)); marks(nebula(w, h)); if (w >= 600f) marks(all.drop(4)) else translate(0f, -34f * density) { marks(all.drop(4)) } }
                // On a phone a child's page of leaf cards ends early: the floor of the forest fills what is left.
                else if (scene == Scene.Jungle && part.ground && w < 600f) { marks(all); marks(app.aurora.silo.look.Undergrowth.of(w, h)) }
                else if (scene == Scene.Blinds && part.ground) { marks(all.take(1)); marks(slats(w, h)) }
                else marks(all)
            }
        }
        return art
    }
}

/** The clouds of light Outer Space hangs behind a child's cards: violet from the left, rose at the right, teal below, with a great pale planet low in them and a dust of stars. */
private fun nebula(w: Float, h: Float): List<Mark> = buildList {
    val m = maxOf(w, h)
    // Behind a list on a phone only the gutters and the gaps show the sky: there the clouds are lit brighter.
    if (w < 600f) { add(Mark.Glow(w * 0.02f, h * 0.36f, m * 0.30f, 0x8C7A3BFF)); add(Mark.Glow(w * 1.0f, h * 0.56f, m * 0.30f, 0x80E0408F)); add(Mark.Glow(w * 0.50f, h * 0.68f, m * 0.26f, 0x702F6BFF)); add(Mark.Glow(w * 0.10f, h * 0.92f, m * 0.30f, 0x8018B5B0)) }
    add(Mark.Glow(w * 0.10f, h * 0.10f, m * 0.52f, 0x8C5B2FD6)); add(Mark.Glow(w * 0.92f, h * 0.30f, m * 0.46f, 0x73B5308F))
    add(Mark.Glow(w * 0.42f, h * 0.40f, m * 0.34f, 0x4D2F6BFF)); add(Mark.Glow(w * 0.06f, h * 0.74f, m * 0.42f, 0x6B148F9A)); add(Mark.Glow(w * 0.86f, h * 0.80f, m * 0.34f, 0x594A2BC4))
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
    var size by remember { mutableStateOf(IntSize.Zero) }
    var art by remember(look.scene) { mutableStateOf<ImageBitmap?>(null) }
    val d = LocalDensity.current
    val drop = WindowInsets.statusBars.getTop(d)
    val foot = with(d) { app.aurora.touch.LocalFoot.current.dp.roundToPx() }
    LaunchedEffect(look.scene, size) { if (size.width > 0 && size.height > 0) art = SceneArt.paint(look.scene, size, d.density, Scenery.Part.Wall) }
    Box(modifier.onSizeChanged { full -> val it = IntSize(full.width, (full.height - drop - foot).coerceAtLeast(1)); size = it; SceneArt.ready(look.scene, it, Scenery.Part.Wall)?.let { a -> art = a } }.graphicsLayer().drawBehind {
        val a = art
        if (a == null || a.width < this.size.width || a.height + drop + foot < this.size.height) drawRect(look.ground)
        if (a != null) {
            // The strips above and below are the scene's own first and last line, drawn long.
            if (drop > 0) drawImage(a, IntOffset.Zero, IntSize(a.width, 1), IntOffset.Zero, IntSize(a.width, drop))
            if (foot > 0) drawImage(a, IntOffset(0, a.height - 1), IntSize(a.width, 1), IntOffset(0, drop + a.height), IntSize(a.width, foot + 1))
            drawImage(a, topLeft = Offset(0f, drop.toFloat()))
        }
    })
}

/** What a scene hangs beside the page's name, whole or not at all: as clear as [clear] says. */
@Composable
internal fun BoxScope.SceneSign(clear: () -> Float) {
    val (w, h) = signRoom() ?: return
    ScenePiece(Scenery.Part.Sign, w, h, Modifier.align(Alignment.TopEnd).graphicsLayer { alpha = clear().coerceIn(0f, 1f) })
}

/**
 * Who sits on the edge of a child's big picture and leaves with it: a drawing of its own, whole on every side, with two thirds
 * of it above the edge. It is painted once and then only copied. [scale] makes it larger on a tablet.
 */
@Composable
internal fun SceneSitter(modifier: Modifier = Modifier, scale: Float = 1f) {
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
    // Two thirds of it stand above the edge it sits on; it takes no room of its own.
    Box(modifier.layout { m, c -> val p = m.measure(androidx.compose.ui.unit.Constraints()); layout(p.width, 0) { p.place(0, -(p.height * 0.72f).toInt()) } }.size((piece.w * scale).dp, (piece.h * scale).dp).drawBehind { art?.let { drawImage(it) } })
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
