package app.aurora.tv.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import app.aurora.tv.R
import coil3.ImageLoader
import coil3.Uri
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.request.Options
import java.util.Random
import kotlin.math.abs
import kotlin.math.sin

/**
 * Draws the demo library's artwork on the device, so the app looks like a
 * real library with no server and no bundled images.
 *
 * URL form: `demo:<backdrop|poster|still|logo|face>/<seed>/<title>`.
 * The seed picks a scene and a colour grade; the title picks a typeface and
 * a type treatment for the logo. Every scene gets haze, a vignette and grain.
 */
class DemoArtFetcher(private val spec: String, private val options: Options) : Fetcher {

    override suspend fun fetch(): FetchResult {
        val parts = spec.split('/', limit = 3)
        val kind = parts.getOrElse(0) { "backdrop" }
        val seed = parts.getOrElse(1) { "0" }.toIntOrNull() ?: 0
        val title = parts.getOrElse(2) { "" }
        val bmp = when (kind) {
            // A name is cut to its letters and fills the box with those, so it is drawn nearly twice as large as asked.
            "logo" -> sheet(900, 300, 1.8f).also { logo(canvas(it, 900), RectF(0f, 0f, 900f, 300f), title, alignLeft = true) }
            "poster" -> poster(seed, title)
            "still" -> scene(640, 360, seed, still = true)
            "face" -> face(seed)
            else -> scene(1280, 720, seed)
        }
        return ImageFetchResult(bmp.asImage(), isSampled = true, dataSource = DataSource.MEMORY)
    }

    /** A sheet for a drawing of [w] by [h], as large as the screen will show it: shrinking a finished picture leaves steps in its edges. */
    private fun sheet(w: Int, h: Int, more: Float = 1f): Bitmap {
        val tw = (options.size.width as? coil3.size.Dimension.Pixels)?.px; val th = (options.size.height as? coil3.size.Dimension.Pixels)?.px
        val k = if (tw == null || th == null) 1f else (maxOf(tw / w.toFloat(), th / h.toFloat()) * more).coerceIn(0.1f, 1.5f)
        return Bitmap.createBitmap((w * k).toInt().coerceAtLeast(8), (h * k).toInt().coerceAtLeast(8), Bitmap.Config.ARGB_8888)
    }

    private fun canvas(sheet: Bitmap, w: Int) = Canvas(sheet).apply { val k = sheet.width / w.toFloat(); scale(k, k) }

    // ------------------------------------------------------------------ scenes

    private data class Grade(val skyTop: Int, val skyLow: Int, val glow: Int, val near: Int)

    private fun scene(w: Int, h: Int, seed: Int, still: Boolean = false): Bitmap {
        val bmp = sheet(w, h)
        val c = canvas(bmp, w)
        val rnd = Random(seed * 7919L + 17)
        val g = GRADES[(seed * 5 + 3).mod(GRADES.size)]
        val motif = if (still) (seed * 3).mod(MOTIFS) else seed.mod(MOTIFS)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val W = w.toFloat(); val H = h.toFloat()

        // Sky
        p.shader = LinearGradient(0f, 0f, 0f, H * 0.75f, g.skyTop, g.skyLow, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W, H, p)
        // Light source
        val sx = W * (0.45f + rnd.nextFloat() * 0.35f); val sy = H * (0.28f + rnd.nextFloat() * 0.18f)
        p.shader = RadialGradient(sx, sy, W * 0.55f, intArrayOf(withA(g.glow, 0xCC), withA(g.glow, 0x40), 0), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W, H, p)
        p.shader = null

        when (motif) {
            0 -> { // Ranges at dusk
                disc(c, p, sx, sy, H * 0.09f, lighten(g.glow, 0.6f))
                for (k in 0 until 4) ridge(c, p, rnd, W, H, 0.5f + k * 0.1f, 0.16f - k * 0.025f, mix(g.skyLow, g.near, 0.35f + k * 0.22f))
            }
            1 -> { // Sea, moon and a lighthouse beam
                disc(c, p, sx, sy * 0.8f, H * 0.06f, lighten(g.glow, 0.75f))
                val horizon = H * 0.62f
                p.shader = LinearGradient(0f, horizon, 0f, H, mix(g.skyLow, g.near, 0.5f), g.near, Shader.TileMode.CLAMP)
                c.drawRect(0f, horizon, W, H, p); p.shader = null
                p.color = withA(lighten(g.glow, 0.5f), 0x55)
                for (k in 0 until 40) { val y = horizon + rnd.nextFloat() * (H - horizon); val len = W * (0.02f + rnd.nextFloat() * 0.08f); c.drawRect(sx - len, y, sx + len, y + 1.5f, p) }
                val lx = W * 0.16f
                p.color = g.near
                c.drawRect(lx - W * 0.012f, horizon - H * 0.26f, lx + W * 0.012f, horizon + 2, p)
                c.drawRect(lx - W * 0.02f, horizon - H * 0.29f, lx + W * 0.02f, horizon - H * 0.255f, p)
                val beam = Path().apply { moveTo(lx, horizon - H * 0.275f); lineTo(W * 0.95f, horizon - H * 0.45f); lineTo(W * 0.95f, horizon - H * 0.2f); close() }
                p.shader = LinearGradient(lx, 0f, W, 0f, withA(Color.WHITE, 0x70), 0, Shader.TileMode.CLAMP)
                c.drawPath(beam, p); p.shader = null
            }
            2 -> { // City at night
                stars(c, p, rnd, W, H * 0.5f, 60)
                for (layer in 0 until 3) {
                    var x = -10f
                    val base = H * (0.62f + layer * 0.1f)
                    val col = mix(g.skyLow, g.near, 0.45f + layer * 0.27f)
                    while (x < W) {
                        val bw = W * (0.04f + rnd.nextFloat() * 0.07f); val bh = H * (0.12f + rnd.nextFloat() * (0.4f - layer * 0.1f))
                        p.color = col; c.drawRect(x, base - bh, x + bw, H, p)
                        if (layer == 2) {
                            p.color = withA(lighten(g.glow, 0.5f), 0xB0)
                            var wy = base - bh + 8
                            while (wy < H - 6) { var wx = x + 5; while (wx < x + bw - 6) { if (rnd.nextFloat() < 0.3f) c.drawRect(wx, wy, wx + 4, wy + 5, p); wx += 9 }; wy += 11 }
                        }
                        x += bw + W * 0.004f
                    }
                }
            }
            3 -> { // Pine forest in fog
                for (k in 0 until 4) {
                    val base = H * (0.6f + k * 0.12f)
                    p.color = mix(g.skyLow, g.near, 0.3f + k * 0.23f)
                    var x = -20f
                    while (x < W + 20) {
                        val th = H * (0.18f + rnd.nextFloat() * 0.22f) * (1 + k * 0.25f); val tw = th * 0.32f
                        c.drawPath(Path().apply { moveTo(x, base - th); lineTo(x + tw / 2, base); lineTo(x - tw / 2, base); close() }, p)
                        x += tw * (0.45f + rnd.nextFloat() * 0.4f)
                    }
                    c.drawRect(0f, base - 1, W, H, p)
                    p.shader = LinearGradient(0f, base - H * 0.12f, 0f, base, 0, withA(g.skyLow, 0x66), Shader.TileMode.CLAMP)
                    c.drawRect(0f, base - H * 0.12f, W, base, p); p.shader = null
                }
            }
            4 -> { // Dunes and a road to the horizon
                disc(c, p, sx, sy, H * 0.11f, lighten(g.glow, 0.55f))
                for (k in 0 until 3) ridge(c, p, rnd, W, H, 0.58f + k * 0.12f, 0.07f, mix(g.skyLow, g.near, 0.3f + k * 0.3f), smooth = true)
                val vx = W * 0.5f; val vy = H * 0.6f
                p.color = withA(Color.BLACK, 0x99)
                c.drawPath(Path().apply { moveTo(vx - 3, vy); lineTo(vx + 3, vy); lineTo(W * 0.78f, H); lineTo(W * 0.22f, H); close() }, p)
                p.color = withA(lighten(g.glow, 0.7f), 0xAA)
                var t = 0.05f
                while (t < 1f) { val y = vy + (H - vy) * t; val dh = (H - vy) * t * 0.06f; c.drawRect(vx - 1 - t * 4, y, vx + 1 + t * 4, y + dh, p); t += 0.14f + t * 0.1f }
            }
            5 -> { // A ringed planet
                stars(c, p, rnd, W, H, 220)
                val px = W * 0.66f; val py = H * 0.42f; val r = H * 0.3f
                p.shader = RadialGradient(px - r * 0.4f, py - r * 0.4f, r * 1.6f, lighten(g.glow, 0.3f), g.near, Shader.TileMode.CLAMP)
                c.drawCircle(px, py, r, p); p.shader = null
                p.style = Paint.Style.STROKE; p.strokeWidth = H * 0.012f; p.color = withA(lighten(g.glow, 0.6f), 0xAA)
                c.save(); c.rotate(-16f, px, py); c.drawOval(RectF(px - r * 1.8f, py - r * 0.35f, px + r * 1.8f, py + r * 0.35f), p); c.restore()
                p.style = Paint.Style.FILL
                ridge(c, p, rnd, W, H, 0.86f, 0.05f, g.near)
            }
            6 -> { // A backlit figure
                disc(c, p, sx, sy, H * 0.35f, withA(lighten(g.glow, 0.3f), 0x90))
                figure(c, p, W * 0.62f, H, H * 0.82f, g.near, lighten(g.glow, 0.5f))
                ridge(c, p, rnd, W, H, 0.9f, 0.03f, g.near)
            }
            else -> { // Ice field, one figure walking
                for (k in 0 until 3) ridge(c, p, rnd, W, H, 0.55f + k * 0.08f, 0.1f, mix(lighten(g.skyLow, 0.3f), g.skyTop, 0.2f + k * 0.2f))
                p.shader = LinearGradient(0f, H * 0.7f, 0f, H, lighten(g.skyLow, 0.45f), mix(g.skyLow, g.near, 0.5f), Shader.TileMode.CLAMP)
                c.drawRect(0f, H * 0.7f, W, H, p); p.shader = null
                figure(c, p, W * 0.42f, H * 0.82f, H * 0.16f, g.near, null)
            }
        }
        haze(c, p, W, H, g)
        finish(c, p, rnd, w, h)
        return bmp
    }

    private fun poster(seed: Int, title: String): Bitmap {
        val art = scene(500, 750, seed + 2)
        val c = canvas(art, 500)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 750f * 0.45f, 0f, 750f, 0, 0xE6000000.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, 500f, 750f, p)
        logo(c, RectF(36f, 470f, 464f, 650f), title, alignLeft = false)
        return art
    }

    private fun face(seed: Int): Bitmap {
        val s = 300; val bmp = sheet(s, s)
        val c = canvas(bmp, s); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val g = GRADES[(seed * 3 + 1).mod(GRADES.size)]
        p.shader = LinearGradient(0f, 0f, s.toFloat(), s.toFloat(), lighten(g.skyLow, 0.15f), g.skyTop, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, s.toFloat(), s.toFloat(), p); p.shader = null
        val skin = SKIN[seed.mod(SKIN.size)]
        p.color = mix(skin, Color.BLACK, 0.35f)
        c.drawPath(Path().apply { moveTo(30f, 300f); cubicTo(40f, 215f, 100f, 200f, 150f, 200f); cubicTo(200f, 200f, 260f, 215f, 270f, 300f); close() }, p)
        p.color = skin
        c.drawOval(RectF(102f, 70f, 198f, 196f), p)
        p.color = mix(HAIR[seed.mod(HAIR.size)], Color.BLACK, 0.1f)
        c.drawArc(RectF(96f, 58f, 204f, 168f), 180f, 180f, true, p)
        if (seed % 3 == 0) c.drawRect(96f, 110f, 112f, 175f, p)
        if (seed % 3 == 0) c.drawRect(188f, 110f, 204f, 175f, p)
        p.shader = RadialGradient(230f, 60f, 260f, withA(g.glow, 0x70), 0, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, s.toFloat(), s.toFloat(), p); p.shader = null
        finish(c, p, Random(seed.toLong()), s, s)
        return bmp
    }

    // ------------------------------------------------------------------ title treatments

    private data class Face(val font: Int, val upper: Boolean, val spacing: Float, val maxChars: Int, val color: Int, val rule: Boolean = false)

    private fun treatment(title: String): Face {
        val h = abs(title.hashCode())
        val faces = listOf(
            Face(R.font.demo_bebas_neue, true, 0.06f, 14, 0xFFF4EFE6.toInt()),
            Face(R.font.demo_cinzel, true, 0.12f, 12, 0xFFE9C987.toInt(), rule = true),
            Face(R.font.demo_abril_fatface, false, 0f, 12, 0xFFF8F1E4.toInt()),
            Face(R.font.demo_archivo_black, true, -0.01f, 11, 0xFFFFFFFF.toInt()),
            Face(R.font.demo_dm_serif_display, false, 0f, 13, 0xFFF2E6D0.toInt()),
            Face(R.font.demo_oswald, true, 0.18f, 14, 0xFFE4EEF3.toInt(), rule = true),
            Face(R.font.demo_space_grotesk, true, 0.02f, 12, 0xFFF6F6F2.toInt()),
            Face(R.font.demo_fraunces, false, -0.01f, 12, 0xFFF7E3C3.toInt()),
            Face(R.font.demo_syne, true, 0.03f, 11, 0xFFEFF2F7.toInt()),
        )
        return faces[h % faces.size]
    }

    /** Fits [title] into [box] with this title's typeface, colour and spacing. */
    private fun logo(c: Canvas, box: RectF, title: String, alignLeft: Boolean) {
        val f = treatment(title)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = f.color
            typeface = runCatching { ResourcesCompat.getFont(options.context, f.font) }.getOrNull() ?: Typeface.DEFAULT_BOLD
            letterSpacing = f.spacing
            setShadowLayer(box.height() * 0.04f, 0f, box.height() * 0.012f, 0x99000000.toInt())
        }
        val text = if (f.upper) title.uppercase() else title
        // A subtitle after a colon sits small above the rule, the way franchise logos do.
        val main = text.substringAfter(": ", text)
        val pre = if (main != text) text.substringBefore(": ") else null
        val lines = wrap(main, f.maxChars)
        val preH = if (pre != null) box.height() * 0.2f else 0f
        var size = (box.height() - preH) / lines.size * (if (f.upper) 0.92f else 0.86f)
        p.textSize = size
        val widest = lines.maxOf { p.measureText(it) }
        if (widest > box.width()) { size *= box.width() / widest; p.textSize = size }
        val lineH = size * 0.98f
        val blockH = lines.size * lineH + preH
        // Small letters reach under their line: they stand a little higher, so a y keeps its foot.
        var y = box.bottom - blockH + preH + size * (if (f.upper) 0.8f else 0.69f)
        fun x(w: Float) = if (alignLeft) box.left + 4f else box.centerX() - w / 2
        if (pre != null) {
            val sp = Paint(p).apply { textSize = preH * 0.7f; letterSpacing = 0.3f }
            c.drawText(pre.uppercase(), x(sp.measureText(pre.uppercase())), y - size * 0.8f - preH * 0.25f, sp)
        }
        for (l in lines) { c.drawText(l, x(p.measureText(l)), y, p); y += lineH }
        if (f.rule) {
            val w = lines.maxOf { p.measureText(it) }
            val rp = Paint(p).apply { strokeWidth = maxOf(2f, size * 0.035f); clearShadowLayer() }
            val ry = y - lineH + size * 0.22f
            c.drawLine(x(w), ry, x(w) + w * 0.45f, ry, rp)
        }
    }

    private fun wrap(text: String, max: Int): List<String> {
        val lines = mutableListOf<String>(); var cur = ""
        for (wd in text.split(' ')) { if ((cur + " " + wd).trim().length > max && cur.isNotEmpty()) { lines += cur; cur = wd } else cur = "$cur $wd".trim() }
        lines += cur
        return lines
    }

    // ------------------------------------------------------------------ drawing helpers

    private fun disc(c: Canvas, p: Paint, x: Float, y: Float, r: Float, color: Int) {
        p.color = color; c.drawCircle(x, y, r, p)
    }

    private fun ridge(c: Canvas, p: Paint, rnd: Random, W: Float, H: Float, base: Float, amp: Float, color: Int, smooth: Boolean = false) {
        val path = Path(); path.moveTo(0f, H)
        val steps = if (smooth) 6 else 18
        var y = H * base
        val phase = rnd.nextFloat() * 6f
        for (i in 0..steps) {
            val x = W * i / steps
            y = if (smooth) H * (base - amp * sin(i * 0.9f + phase)) else H * base - H * amp * (0.5f + 0.5f * sin(i * 0.7f + phase)) * (0.6f + rnd.nextFloat() * 0.8f)
            if (i == 0) path.lineTo(x, y) else if (smooth) path.quadTo(x - W / steps / 2, y - H * amp * 0.6f, x, y) else path.lineTo(x, y)
        }
        path.lineTo(W, H); path.close()
        p.color = color; c.drawPath(path, p)
    }

    private fun stars(c: Canvas, p: Paint, rnd: Random, W: Float, H: Float, n: Int) {
        repeat(n) {
            p.color = withA(Color.WHITE, 60 + rnd.nextInt(180))
            c.drawCircle(rnd.nextFloat() * W, rnd.nextFloat() * H, 0.6f + rnd.nextFloat() * 1.4f, p)
        }
    }

    private fun figure(c: Canvas, p: Paint, x: Float, groundY: Float, height: Float, color: Int, rim: Int?) {
        val head = height * 0.075f
        val top = groundY - height
        val body = Path().apply {
            moveTo(x - height * 0.17f, groundY)
            cubicTo(x - height * 0.18f, top + height * 0.35f, x - height * 0.12f, top + height * 0.2f, x, top + height * 0.19f)
            cubicTo(x + height * 0.12f, top + height * 0.2f, x + height * 0.18f, top + height * 0.35f, x + height * 0.17f, groundY)
            close()
        }
        if (rim != null) {
            p.color = withA(rim, 0x90)
            c.save(); c.translate(-height * 0.006f, -height * 0.006f); c.drawPath(body, p); c.drawCircle(x, top + head * 1.3f, head * 1.04f, p); c.restore()
        }
        p.color = color
        c.drawPath(body, p)
        c.drawCircle(x, top + head * 1.3f, head, p)
    }

    private fun haze(c: Canvas, p: Paint, W: Float, H: Float, g: Grade) {
        // It thickens towards the ground and thins again, so it ends nowhere.
        p.shader = LinearGradient(0f, H * 0.42f, 0f, H * 0.98f, intArrayOf(0, withA(g.skyLow, 0x30), 0), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, H * 0.42f, W, H * 0.98f, p); p.shader = null
    }

    /** Vignette and film grain: the two things that make flat shapes read as a frame. */
    private fun finish(c: Canvas, p: Paint, rnd: Random, w: Int, h: Int) {
        val W = w.toFloat(); val H = h.toFloat()
        p.shader = RadialGradient(W / 2, H * 0.45f, maxOf(W, H) * 0.75f, intArrayOf(0, 0, 0xA0000000.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W, H, p); p.shader = null
        val n = w * h / 40
        repeat(n) {
            // As fine as film: seen as a texture, never as specks.
            p.color = if (rnd.nextBoolean()) 0x0CFFFFFF else 0x0C000000
            val x = rnd.nextFloat() * W; val y = rnd.nextFloat() * H
            c.drawRect(x, y, x + 0.8f, y + 0.8f, p)
        }
    }

    class Factory : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            val s = data.toString()
            return if (s.startsWith("demo:")) DemoArtFetcher(s.removePrefix("demo:"), options) else null
        }
    }

    private companion object {
        const val MOTIFS = 8

        /** Film-style colour grades: sky top, sky at the horizon, light, nearest silhouettes. */
        val GRADES = listOf(
            Grade(0xFF0E1B2C.toInt(), 0xFFE0794A.toInt(), 0xFFFFB46B.toInt(), 0xFF0B0F17.toInt()), // teal and orange dusk
            Grade(0xFF05070F.toInt(), 0xFF1D3557.toInt(), 0xFFA8DADC.toInt(), 0xFF03050A.toInt()), // cold night
            Grade(0xFF1A0B2E.toInt(), 0xFFB33F62.toInt(), 0xFFF9C80E.toInt(), 0xFF120818.toInt()), // magenta neon
            Grade(0xFF0F1F1A.toInt(), 0xFF6B8F71.toInt(), 0xFFD9E4C4.toInt(), 0xFF09120E.toInt()), // green fog
            Grade(0xFF3A1F0B.toInt(), 0xFFE9A15B.toInt(), 0xFFFFE0A3.toInt(), 0xFF1E1008.toInt()), // desert ochre
            Grade(0xFF120A24.toInt(), 0xFF4B2C7A.toInt(), 0xFFE0B1FF.toInt(), 0xFF0A0614.toInt()), // deep violet
            Grade(0xFF27394A.toInt(), 0xFFC9D6DF.toInt(), 0xFFFFFFFF.toInt(), 0xFF141E28.toInt()), // ice
            Grade(0xFF2A0A0A.toInt(), 0xFF9E2A2B.toInt(), 0xFFFF8C42.toInt(), 0xFF140505.toInt()), // ember red
            Grade(0xFF061A23.toInt(), 0xFF0F6E78.toInt(), 0xFF7FE3D6.toInt(), 0xFF041015.toInt()), // deep sea
        )
        val SKIN = listOf(0xFFE8C4A2, 0xFFC68E63, 0xFF8D5A3B, 0xFFF1D3BC, 0xFFA8714D, 0xFF5E3A24).map { it.toInt() }
        val HAIR = listOf(0xFF1B1410, 0xFF5A3A22, 0xFFB98A4E, 0xFF2B2B2B, 0xFF8A3B1E).map { it.toInt() }

        fun withA(color: Int, a: Int) = (color and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)
        fun mix(a: Int, b: Int, t: Float): Int {
            fun ch(s: Int) = ((a shr s and 0xFF) * (1 - t) + (b shr s and 0xFF) * t).toInt() shl s
            return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
        }
        fun lighten(c: Int, t: Float) = mix(c, Color.WHITE, t)
    }
}
