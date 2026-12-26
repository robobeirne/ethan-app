package app.aurora.touch.design

import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

/**
 * The demo library's artwork, drawn on the device as the TV app draws it, so the phone and the
 * TV show the same pictures with no server and no bundled images.
 *
 * Form: `demo:<backdrop|poster|still|logo|face>/<seed>/<title>`. The scene is a bitmap, made once
 * off the main thread and kept. A poster's or logo's title is set in type on top, in one of nine
 * demo faces chosen by the title.
 */
@Composable
fun DemoArt(spec: String, modifier: Modifier = Modifier, scale: ContentScale = ContentScale.Crop) {
    val parts = spec.removePrefix("demo:").split('/', limit = 3)
    val kind = parts.getOrElse(0) { "backdrop" }
    val seed = parts.getOrElse(1) { "0" }.toIntOrNull() ?: 0
    val title = parts.getOrElse(2) { "" }
    if (kind == "logo") { DemoLogo(title, modifier, TextAlign.Start); return }
    val key = "$kind/$seed"
    // Each picture has its own state: without that a place that goes from one film to the next kept the first one's picture.
    val bmp by androidx.compose.runtime.key(key) { produceState(DemoScenes.cached(key), key) {
        // A picture that cannot be drawn (no memory for it) leaves the grade's flat colour in its place.
        if (value == null) {
            DemoScenes.drawing++
            try { value = withContext(Dispatchers.Default) { runCatching { DemoScenes.draw(kind, seed) }.getOrNull() }?.also { DemoScenes.keep(key, it) } } finally { DemoScenes.drawing-- }
        }
    } }
    Box(modifier) {
        val b = bmp
        if (b == null) Box(Modifier.fillMaxSize().background(Color(DemoScenes.ground(kind, seed))))
        else Image(b, null, Modifier.fillMaxSize(), contentScale = scale)
        if (kind == "poster") PosterTitle(title)
    }
}

/** The poster's title block: the same box on the art as the TV, (36,470)-(464,650) of 500x750. */
@Composable
private fun PosterTitle(title: String) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth; val h = maxHeight
        Box(Modifier.offset(x = w * 0.072f, y = h * 0.627f).size(w * 0.856f, h * 0.24f)) {
            DemoLogo(title, Modifier.fillMaxSize(), TextAlign.Center)
        }
    }
}

/** A title set as a film logo: typeface, case, spacing, colour and rule all follow the title. */
@Composable
fun DemoLogo(title: String, modifier: Modifier = Modifier, side: TextAlign = TextAlign.Start) {
    val t = DemoScenes.treatment(title)
    val family = demoFamily(t.font)
    val text = if (t.upper) title.uppercase() else title
    val main = text.substringAfter(": ", text)
    val pre = if (main != text) text.substringBefore(": ") else null
    val lines = DemoScenes.wrap(main, t.maxChars)
    val colour = Color(t.color)
    val alignLeft = side == TextAlign.Start
    val shadow = if (LocalPrint.current) null else Shadow(Color(0x99000000), Offset(0f, 2f), 6f)
    BoxWithConstraints(modifier, contentAlignment = when (side) { TextAlign.Start -> Alignment.BottomStart; TextAlign.End -> Alignment.BottomEnd; else -> Alignment.BottomCenter }) {
        val d = LocalDensity.current
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        var air by remember(title) { mutableStateOf(0f) }
        val boxH = with(d) { maxHeight.toPx() }
        val preH = if (pre != null) boxH * 0.2f else 0f
        val top = with(d) { ((boxH - preH) / lines.size * 0.92f).toSp() }
        Column(horizontalAlignment = when (side) { TextAlign.Start -> Alignment.Start; TextAlign.End -> Alignment.End; else -> Alignment.CenterHorizontally }, modifier = Modifier.fillMaxWidth()) {
            if (pre != null) BasicText(
                pre.uppercase(), maxLines = 1,
                style = TextStyle(color = colour, fontFamily = family, letterSpacing = 0.3.em, shadow = shadow, textAlign = side),
                autoSize = TextAutoSize.StepBased(5.sp, with(d) { (preH * 0.7f).toSp() }, 0.5.sp),
            )
            BasicText(
                lines.joinToString("\n"), maxLines = lines.size,
                style = TextStyle(color = colour, fontFamily = family, letterSpacing = t.spacing.em, lineHeight = 0.98.em, shadow = shadow, textAlign = side),
                // What is seen of the letters begins on the margin, not the box a font draws round them.
                modifier = Modifier.graphicsLayer { translationX = -air },
                onTextLayout = { r -> val s = r.layoutInput.style; val z = s.fontSize.value * r.layoutInput.density.run { density * fontScale }; air = if (alignLeft) lines.minOf { Ink.of(it, s, measurer).left } * z else 0f },
                autoSize = TextAutoSize.StepBased(6.sp, if (top.value < 6f) 6.sp else top, 0.5.sp),
            )
            if (t.rule) Box(Modifier.padding(top = 3.dp).fillMaxWidth(if (alignLeft) 0.3f else 0.4f).height(2.dp).background(colour))
        }
    }
}

@Composable
private fun demoFamily(i: Int): FontFamily {
    val f = LocalFaces.current ?: return FontFamily.Default
    return f.demo.getOrElse(i) { f.letters }
}

/** The scenes, ported line by line from the TV's DemoArtFetcher. Same seed, same picture. */
object DemoScenes {
    /** How many pictures are being drawn now. Counted on the main thread; a test waits for none before it takes a picture. */
    var drawing = 0

    private const val MOTIFS = 8
    private const val KEEP = 36

    /**
     * The last [KEEP] scenes drawn. Read on the UI thread and written from wherever the drawing
     * resumes, which is a worker thread under the Compose test runner: a plain map there lost an
     * entry between the size check and the removal of the oldest.
     */
    private val cache = app.aurora.silo.SharedMap<String, ImageBitmap>(KEEP)

    /** A kept scene, moved to the newest place so it stays longest. */
    fun cached(key: String): ImageBitmap? = cache[key]?.also { cache[key] = it }

    fun keep(key: String, bmp: ImageBitmap) { cache[key] = bmp }

    fun draw(kind: String, seed: Int): ImageBitmap = when (kind) {
        "poster" -> poster(seed)
        "still" -> scene(640, 360, seed, still = true)
        "face" -> face(seed)
        else -> scene(1280, 720, seed)
    }

    private val seen = app.aurora.silo.SharedMap<String, app.aurora.touch.Seen>(64)
    private fun keyOf(spec: String) = spec.removePrefix("demo:").split('/', limit = 3).take(2).joinToString("/")
    fun known(spec: String): app.aurora.touch.Seen? = seen[keyOf(spec)]

    /** What a real picture's samples would say of this scene: read from the drawing itself. Off the main thread. */
    fun see(spec: String): app.aurora.touch.Seen? {
        val key = keyOf(spec); val kind = key.substringBefore('/'); val seed = key.substringAfter('/', "").toIntOrNull() ?: return null
        if (kind == "logo") return null
        val bmp = cached(key) ?: draw(kind, seed).also { keep(key, it) }
        val row = IntArray(bmp.width); val w = Subject.W; val h = Subject.H
        // Each place is the mean of a few points in it, as a picture made small would be.
        val r = IntArray(w * h); val g = IntArray(w * h); val b = IntArray(w * h); val n = IntArray(w * h)
        for (y in 0 until h * 4) {
            bmp.readPixels(row, 0, (y * 2 + 1) * bmp.height / (h * 8), bmp.width, 1)
            for (x in 0 until w * 4) { val c = row[(x * 2 + 1) * bmp.width / (w * 8)]; val i = y / 4 * w + x / 4; r[i] += c shr 16 and 0xFF; g[i] += c shr 8 and 0xFF; b[i] += c and 0xFF; n[i]++ }
        }
        val px = IntArray(w * h) { i -> (0xFF shl 24) or (r[i] / n[i] shl 16) or (g[i] / n[i] shl 8) or (b[i] / n[i]) }
        return app.aurora.touch.Seen(mood(spec)?.let { Color(it) }, subject(spec), Subject.map(px)).also { seen[key] = it }
    }

    /** The light of a scene's grade, for the aurora to follow. Null for a logo or a bad spec. */
    fun mood(spec: String): Int? {
        val p = spec.removePrefix("demo:").split('/', limit = 3)
        val seed = p.getOrNull(1)?.toIntOrNull() ?: return null
        return when (p[0]) {
            "logo" -> null
            "face" -> GRADES[(seed * 3 + 1).mod(GRADES.size)].glow
            "poster" -> GRADES[((seed + 2) * 5 + 3).mod(GRADES.size)].glow
            else -> GRADES[(seed * 5 + 3).mod(GRADES.size)].glow
        }
    }

    /** Where the thing a backdrop is of stands, in shares of it: the figure, the planet, the sun. Null for a scene without one. */
    fun subject(spec: String): Offset? {
        val p = spec.removePrefix("demo:").split('/', limit = 3)
        val seed = p.getOrNull(1)?.toIntOrNull() ?: return null
        if (p[0] != "backdrop") return null
        val rnd = JavaRandom(seed * 7919L + 17)
        val sx = 0.45f + rnd.nextFloat() * 0.35f; val sy = 0.28f + rnd.nextFloat() * 0.18f
        return when (seed.mod(MOTIFS)) { 0, 4 -> Offset(sx, sy); 1 -> Offset(sx, sy * 0.8f); 5 -> Offset(0.66f, 0.42f); 6 -> Offset(0.62f, 0.36f); 7 -> Offset(0.42f, 0.70f); else -> null }
    }

    /** A colour to stand in while the scene draws: the grade's sky. */
    fun ground(kind: String, seed: Int): Int = when (kind) {
        "face" -> GRADES[(seed * 3 + 1).mod(GRADES.size)].skyTop
        "poster" -> GRADES[((seed + 2) * 5 + 3).mod(GRADES.size)].skyTop
        else -> GRADES[(seed * 5 + 3).mod(GRADES.size)].skyTop
    }

    private class Grade(val skyTop: Int, val skyLow: Int, val glow: Int, val near: Int)

    private fun paint(w: Int, h: Int, draw: DrawScope.() -> Unit): ImageBitmap {
        val bmp = ImageBitmap(w, h)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bmp), Size(w.toFloat(), h.toFloat()), draw)
        return bmp
    }

    private fun scene(w: Int, h: Int, seed: Int, still: Boolean = false, after: (DrawScope.() -> Unit)? = null): ImageBitmap = paint(w, h) {
        val rnd = JavaRandom(seed * 7919L + 17)
        val g = GRADES[(seed * 5 + 3).mod(GRADES.size)]
        val motif = if (still) (seed * 3).mod(MOTIFS) else seed.mod(MOTIFS)
        val W = w.toFloat(); val H = h.toFloat()

        drawRect(Brush.verticalGradient(listOf(c(g.skyTop), c(g.skyLow)), 0f, H * 0.75f), size = Size(W, H))
        val sx = W * (0.45f + rnd.nextFloat() * 0.35f); val sy = H * (0.28f + rnd.nextFloat() * 0.18f)
        drawRect(Brush.radialGradient(0f to c(withA(g.glow, 0xCC)), 0.35f to c(withA(g.glow, 0x40)), 1f to Color.Transparent, center = Offset(sx, sy), radius = W * 0.55f), size = Size(W, H))

        when (motif) {
            0 -> {
                disc(sx, sy, H * 0.09f, lighten(g.glow, 0.6f))
                for (k in 0 until 4) ridge(rnd, W, H, 0.5f + k * 0.1f, 0.16f - k * 0.025f, mix(g.skyLow, g.near, 0.35f + k * 0.22f))
            }
            1 -> {
                disc(sx, sy * 0.8f, H * 0.06f, lighten(g.glow, 0.75f))
                val horizon = H * 0.62f
                drawRect(Brush.verticalGradient(listOf(c(mix(g.skyLow, g.near, 0.5f)), c(g.near)), horizon, H), Offset(0f, horizon), Size(W, H - horizon))
                val glint = c(withA(lighten(g.glow, 0.5f), 0x55))
                for (k in 0 until 40) { val y = horizon + rnd.nextFloat() * (H - horizon); val len = W * (0.02f + rnd.nextFloat() * 0.08f); rect(glint, sx - len, y, sx + len, y + 1.5f) }
                val lx = W * 0.16f
                rect(c(g.near), lx - W * 0.012f, horizon - H * 0.26f, lx + W * 0.012f, horizon + 2)
                rect(c(g.near), lx - W * 0.02f, horizon - H * 0.29f, lx + W * 0.02f, horizon - H * 0.255f)
                val beam = Path().apply { moveTo(lx, horizon - H * 0.275f); lineTo(W * 0.95f, horizon - H * 0.45f); lineTo(W * 0.95f, horizon - H * 0.2f); close() }
                drawPath(beam, Brush.horizontalGradient(listOf(Color(0x70FFFFFF), Color.Transparent), lx, W))
            }
            2 -> {
                stars(rnd, W, H * 0.5f, 60)
                for (layer in 0 until 3) {
                    var x = -10f
                    val base = H * (0.62f + layer * 0.1f)
                    val col = c(mix(g.skyLow, g.near, 0.45f + layer * 0.27f))
                    val win = c(withA(lighten(g.glow, 0.5f), 0xB0))
                    while (x < W) {
                        val bw = W * (0.04f + rnd.nextFloat() * 0.07f); val bh = H * (0.12f + rnd.nextFloat() * (0.4f - layer * 0.1f))
                        rect(col, x, base - bh, x + bw, H)
                        if (layer == 2) {
                            var wy = base - bh + 8
                            while (wy < H - 6) { var wx = x + 5; while (wx < x + bw - 6) { if (rnd.nextFloat() < 0.3f) rect(win, wx, wy, wx + 4, wy + 5); wx += 9 }; wy += 11 }
                        }
                        x += bw + W * 0.004f
                    }
                }
            }
            3 -> {
                for (k in 0 until 4) {
                    val base = H * (0.6f + k * 0.12f)
                    val col = c(mix(g.skyLow, g.near, 0.3f + k * 0.23f))
                    var x = -20f
                    while (x < W + 20) {
                        val th = H * (0.18f + rnd.nextFloat() * 0.22f) * (1 + k * 0.25f); val tw = th * 0.32f
                        drawPath(Path().apply { moveTo(x, base - th); lineTo(x + tw / 2, base); lineTo(x - tw / 2, base); close() }, col)
                        x += tw * (0.45f + rnd.nextFloat() * 0.4f)
                    }
                    rect(col, 0f, base - 1, W, H)
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, c(withA(g.skyLow, 0x66))), base - H * 0.12f, base), Offset(0f, base - H * 0.12f), Size(W, H * 0.12f))
                }
            }
            4 -> {
                disc(sx, sy, H * 0.11f, lighten(g.glow, 0.55f))
                for (k in 0 until 3) ridge(rnd, W, H, 0.58f + k * 0.12f, 0.07f, mix(g.skyLow, g.near, 0.3f + k * 0.3f), smooth = true)
                val vx = W * 0.5f; val vy = H * 0.6f
                drawPath(Path().apply { moveTo(vx - 3, vy); lineTo(vx + 3, vy); lineTo(W * 0.78f, H); lineTo(W * 0.22f, H); close() }, Color(0x99000000))
                val dash = c(withA(lighten(g.glow, 0.7f), 0xAA))
                var t = 0.05f
                while (t < 1f) { val y = vy + (H - vy) * t; val dh = (H - vy) * t * 0.06f; rect(dash, vx - 1 - t * 4, y, vx + 1 + t * 4, y + dh); t += 0.14f + t * 0.1f }
            }
            5 -> {
                stars(rnd, W, H, 220)
                val px = W * 0.66f; val py = H * 0.42f; val r = H * 0.3f
                drawCircle(Brush.radialGradient(listOf(c(lighten(g.glow, 0.3f)), c(g.near)), Offset(px - r * 0.4f, py - r * 0.4f), r * 1.6f), r, Offset(px, py))
                rotate(-16f, Offset(px, py)) {
                    drawOval(c(withA(lighten(g.glow, 0.6f), 0xAA)), Offset(px - r * 1.8f, py - r * 0.35f), Size(r * 3.6f, r * 0.7f), style = Stroke(H * 0.012f))
                }
                ridge(rnd, W, H, 0.86f, 0.05f, g.near)
            }
            6 -> {
                disc(sx, sy, H * 0.35f, withA(lighten(g.glow, 0.3f), 0x90))
                figure(W * 0.62f, H, H * 0.82f, g.near, lighten(g.glow, 0.5f))
                ridge(rnd, W, H, 0.9f, 0.03f, g.near)
            }
            else -> {
                for (k in 0 until 3) ridge(rnd, W, H, 0.55f + k * 0.08f, 0.1f, mix(lighten(g.skyLow, 0.3f), g.skyTop, 0.2f + k * 0.2f))
                drawRect(Brush.verticalGradient(listOf(c(lighten(g.skyLow, 0.45f)), c(mix(g.skyLow, g.near, 0.5f))), H * 0.7f, H), Offset(0f, H * 0.7f), Size(W, H * 0.3f))
                figure(W * 0.42f, H * 0.82f, H * 0.16f, g.near, null)
            }
        }
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, c(withA(g.skyLow, 0x30))), H * 0.45f, H * 0.75f, TileMode.Mirror), Offset(0f, H * 0.45f), Size(W, H * 0.3f))
        finish(rnd, w, h)
        after?.invoke(this)
    }

    private fun poster(seed: Int): ImageBitmap = scene(500, 750, seed + 2) {
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6000000)), 750f * 0.45f, 750f), size = Size(500f, 750f))
    }

    private fun face(seed: Int): ImageBitmap = paint(300, 300) {
        val s = 300f
        val g = GRADES[(seed * 3 + 1).mod(GRADES.size)]
        drawRect(Brush.linearGradient(listOf(c(lighten(g.skyLow, 0.15f)), c(g.skyTop)), Offset.Zero, Offset(s, s)), size = Size(s, s))
        val skin = SKIN[seed.mod(SKIN.size)]
        drawPath(Path().apply { moveTo(30f, 300f); cubicTo(40f, 215f, 100f, 200f, 150f, 200f); cubicTo(200f, 200f, 260f, 215f, 270f, 300f); close() }, c(mix(skin, BLACK, 0.35f)))
        drawOval(c(skin), Offset(102f, 70f), Size(96f, 126f))
        val hair = c(mix(HAIR[seed.mod(HAIR.size)], BLACK, 0.1f))
        drawArc(hair, 180f, 180f, true, Offset(96f, 58f), Size(108f, 110f))
        if (seed % 3 == 0) { rect(hair, 96f, 110f, 112f, 175f); rect(hair, 188f, 110f, 204f, 175f) }
        drawRect(Brush.radialGradient(listOf(c(withA(g.glow, 0x70)), Color.Transparent), Offset(230f, 60f), 260f), size = Size(s, s))
        finish(JavaRandom(seed.toLong()), 300, 300)
    }

    // ------------------------------------------------------------------ title treatments

    class Treatment(val font: Int, val upper: Boolean, val spacing: Float, val maxChars: Int, val color: Int, val rule: Boolean = false)

    /** The nine looks, in the TV's order; the font index is into [Faces.demo]. */
    private val TREATMENTS = listOf(
        Treatment(0, true, 0.06f, 14, 0xFFF4EFE6.toInt()),
        Treatment(1, true, 0.12f, 12, 0xFFE9C987.toInt(), rule = true),
        Treatment(2, false, 0f, 12, 0xFFF8F1E4.toInt()),
        Treatment(3, true, -0.01f, 11, 0xFFFFFFFF.toInt()),
        Treatment(4, false, 0f, 13, 0xFFF2E6D0.toInt()),
        Treatment(5, true, 0.18f, 14, 0xFFE4EEF3.toInt(), rule = true),
        Treatment(6, true, 0.02f, 12, 0xFFF6F6F2.toInt()),
        Treatment(7, false, -0.01f, 12, 0xFFF7E3C3.toInt()),
        Treatment(8, true, 0.03f, 11, 0xFFEFF2F7.toInt()),
    )

    fun treatment(title: String): Treatment = TREATMENTS[abs(javaHash(title)) % TREATMENTS.size]

    /** String.hashCode as the JVM computes it, so iOS picks the same face for a title. */
    internal fun javaHash(s: String): Int { var h = 0; for (ch in s) h = 31 * h + ch.code; return h }

    fun wrap(text: String, max: Int): List<String> {
        val lines = mutableListOf<String>(); var cur = ""
        for (wd in text.split(' ')) { if ((cur + " " + wd).trim().length > max && cur.isNotEmpty()) { lines += cur; cur = wd } else cur = "$cur $wd".trim() }
        lines += cur
        return lines
    }

    // ------------------------------------------------------------------ drawing helpers

    private fun c(argb: Int) = Color(argb)

    private fun DrawScope.rect(col: Color, l: Float, t: Float, r: Float, b: Float) = drawRect(col, Offset(l, t), Size(r - l, b - t))

    private fun DrawScope.disc(x: Float, y: Float, r: Float, color: Int) = drawCircle(c(color), r, Offset(x, y))

    private fun DrawScope.ridge(rnd: JavaRandom, W: Float, H: Float, base: Float, amp: Float, color: Int, smooth: Boolean = false) {
        val path = Path(); path.moveTo(0f, H)
        val steps = if (smooth) 6 else 18
        var y: Float
        val phase = rnd.nextFloat() * 6f
        for (i in 0..steps) {
            val x = W * i / steps
            y = if (smooth) H * (base - amp * sin(i * 0.9f + phase)) else H * base - H * amp * (0.5f + 0.5f * sin(i * 0.7f + phase)) * (0.6f + rnd.nextFloat() * 0.8f)
            if (i == 0) path.lineTo(x, y) else if (smooth) path.quadraticTo(x - W / steps / 2, y - H * amp * 0.6f, x, y) else path.lineTo(x, y)
        }
        path.lineTo(W, H); path.close()
        drawPath(path, c(color))
    }

    private fun DrawScope.stars(rnd: JavaRandom, W: Float, H: Float, n: Int) {
        repeat(n) {
            val col = c(withA(WHITE, 60 + rnd.nextInt(180)))
            drawCircle(col, 0.6f + rnd.nextFloat() * 1.4f, Offset(rnd.nextFloat() * W, rnd.nextFloat() * H)).let { }
        }
    }

    private fun DrawScope.figure(x: Float, groundY: Float, height: Float, color: Int, rim: Int?) {
        val head = height * 0.075f
        val top = groundY - height
        val body = Path().apply {
            moveTo(x - height * 0.17f, groundY)
            cubicTo(x - height * 0.18f, top + height * 0.35f, x - height * 0.12f, top + height * 0.2f, x, top + height * 0.19f)
            cubicTo(x + height * 0.12f, top + height * 0.2f, x + height * 0.18f, top + height * 0.35f, x + height * 0.17f, groundY)
            close()
        }
        if (rim != null) translate(-height * 0.006f, -height * 0.006f) {
            drawPath(body, c(withA(rim, 0x90))); drawCircle(c(withA(rim, 0x90)), head * 1.04f, Offset(x, top + head * 1.3f))
        }
        drawPath(body, c(color))
        drawCircle(c(color), head, Offset(x, top + head * 1.3f))
    }

    /** Vignette and film grain: the two things that make flat shapes read as a frame. */
    private fun DrawScope.finish(rnd: JavaRandom, w: Int, h: Int) {
        val W = w.toFloat(); val H = h.toFloat()
        drawRect(Brush.radialGradient(0f to Color.Transparent, 0.55f to Color.Transparent, 1f to Color(0xA0000000), center = Offset(W / 2, H * 0.45f), radius = max(W, H) * 0.75f), size = Size(W, H))
        val light = Color(0x12FFFFFF); val dark = Color(0x16000000)
        repeat(w * h / 40) {
            val col = if (rnd.nextBoolean()) light else dark
            val x = rnd.nextFloat() * W; val y = rnd.nextFloat() * H
            drawRect(col, Offset(x, y), Size(1.2f, 1.2f))
        }
    }

    private const val WHITE = -0x1
    private const val BLACK = -0x1000000

    private val GRADES = listOf(
        Grade(0xFF0E1B2C.toInt(), 0xFFE0794A.toInt(), 0xFFFFB46B.toInt(), 0xFF0B0F17.toInt()),
        Grade(0xFF05070F.toInt(), 0xFF1D3557.toInt(), 0xFFA8DADC.toInt(), 0xFF03050A.toInt()),
        Grade(0xFF1A0B2E.toInt(), 0xFFB33F62.toInt(), 0xFFF9C80E.toInt(), 0xFF120818.toInt()),
        Grade(0xFF0F1F1A.toInt(), 0xFF6B8F71.toInt(), 0xFFD9E4C4.toInt(), 0xFF09120E.toInt()),
        Grade(0xFF3A1F0B.toInt(), 0xFFE9A15B.toInt(), 0xFFFFE0A3.toInt(), 0xFF1E1008.toInt()),
        Grade(0xFF120A24.toInt(), 0xFF4B2C7A.toInt(), 0xFFE0B1FF.toInt(), 0xFF0A0614.toInt()),
        Grade(0xFF27394A.toInt(), 0xFFC9D6DF.toInt(), 0xFFFFFFFF.toInt(), 0xFF141E28.toInt()),
        Grade(0xFF2A0A0A.toInt(), 0xFF9E2A2B.toInt(), 0xFFFF8C42.toInt(), 0xFF140505.toInt()),
        Grade(0xFF061A23.toInt(), 0xFF0F6E78.toInt(), 0xFF7FE3D6.toInt(), 0xFF041015.toInt()),
    )
    private val SKIN = listOf(0xFFE8C4A2, 0xFFC68E63, 0xFF8D5A3B, 0xFFF1D3BC, 0xFFA8714D, 0xFF5E3A24).map { it.toInt() }
    private val HAIR = listOf(0xFF1B1410, 0xFF5A3A22, 0xFFB98A4E, 0xFF2B2B2B, 0xFF8A3B1E).map { it.toInt() }

    private fun withA(color: Int, a: Int) = (color and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)
    private fun mix(a: Int, b: Int, t: Float): Int {
        fun ch(s: Int) = ((a shr s and 0xFF) * (1 - t) + (b shr s and 0xFF) * t).toInt() shl s
        return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
    }
    private fun lighten(c: Int, t: Float) = mix(c, WHITE, t)
}

/** java.util.Random's generator, so a seed gives the TV's picture on every platform. */
class JavaRandom(seed: Long) {
    private var s = (seed xor 0x5DEECE66DL) and MASK

    private fun next(bits: Int): Int {
        s = (s * 0x5DEECE66DL + 0xBL) and MASK
        return (s ushr (48 - bits)).toInt()
    }

    fun nextFloat(): Float = next(24) / (1 shl 24).toFloat()
    fun nextBoolean(): Boolean = next(1) != 0
    fun nextInt(bound: Int): Int {
        require(bound > 0)
        if (bound and -bound == bound) return ((bound * next(31).toLong()) shr 31).toInt()
        var bits: Int; var v: Int
        do { bits = next(31); v = bits % bound } while (bits - v + (bound - 1) < 0)
        return v
    }

    private companion object { const val MASK = (1L shl 48) - 1 }
}
