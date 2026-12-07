package app.ethan.tv.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import app.ethan.tv.R
import coil3.ImageLoader
import coil3.Uri
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.request.Options

/**
 * Draws the demo library's artwork on the device: a layered landscape in
 * the title's palette, and a title logo in heavy type. URL form:
 * `demo:<poster|backdrop|still|logo>/<palette>/<title>`.
 */
class DemoArtFetcher(private val spec: String, private val options: Options) : Fetcher {

    override suspend fun fetch(): FetchResult {
        val parts = spec.split('/', limit = 3)
        val kind = parts.getOrElse(0) { "backdrop" }
        val i = parts.getOrElse(1) { "0" }.toIntOrNull() ?: 0
        val title = parts.getOrElse(2) { "" }
        val bmp = when (kind) {
            "logo" -> logo(title)
            "poster" -> scene(500, 750, i)
            "still" -> scene(640, 360, i)
            else -> scene(1280, 720, i)
        }
        return ImageFetchResult(bmp.asImage(), isSampled = false, dataSource = DataSource.MEMORY)
    }

    private fun scene(w: Int, h: Int, i: Int): Bitmap {
        val (a, b) = PALETTES[i.mod(PALETTES.size)]
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), a, b, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null
        p.color = 0xD9FFFFFF.toInt()
        val r = minOf(w, h) * (0.16f + (i % 4) * 0.03f)
        c.drawCircle(w * (0.55f + (i % 5) * 0.07f), h * 0.36f, r, p)
        fun hill(y0: Float, amp: Float, color: Int, phase: Float) {
            val path = Path().apply {
                moveTo(0f, h * y0)
                cubicTo(w * (0.25f + phase), h * (y0 - amp), w * (0.55f - phase), h * (y0 + amp), w.toFloat(), h * (y0 - amp / 2))
                lineTo(w.toFloat(), h.toFloat()); lineTo(0f, h.toFloat()); close()
            }
            p.color = color
            c.drawPath(path, p)
        }
        hill(0.66f, 0.12f, (b and 0x00FFFFFF) or 0xE6000000.toInt(), (i % 3) * 0.08f)
        hill(0.8f, 0.08f, 0x73000000, (i % 2) * 0.1f)
        return bmp
    }

    private fun logo(title: String): Bitmap {
        val w = 900; val h = 300
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF8F4EE.toInt()
            typeface = runCatching { ResourcesCompat.getFont(options.context, R.font.inter_extrabold) }.getOrNull() ?: Typeface.DEFAULT_BOLD
            setShadowLayer(10f, 0f, 3f, 0x80000000.toInt())
        }
        val words = title.uppercase().split(' ')
        val lines = mutableListOf<String>()
        var cur = ""
        for (wd in words) { if ((cur + " " + wd).trim().length > 12 && cur.isNotEmpty()) { lines += cur; cur = wd } else cur = "$cur $wd".trim() }
        lines += cur
        val size = minOf(150f, h / lines.size * 0.86f)
        p.textSize = size
        val widest = lines.maxOf { p.measureText(it) }
        if (widest > w - 20) p.textSize = size * (w - 20) / widest
        var y = h - (lines.size - 1) * p.textSize * 0.95f - 20f
        for (l in lines) { c.drawText(l, 8f, y, p); y += p.textSize * 0.95f }
        return bmp
    }

    class Factory : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            val s = data.toString()
            return if (s.startsWith("demo:")) DemoArtFetcher(s.removePrefix("demo:"), options) else null
        }
    }

    private companion object {
        val PALETTES = listOf(
            0xFFE4572E to 0xFF29335C, 0xFFF3A712 to 0xFFA8201A, 0xFF17BEBB to 0xFF2E282A, 0xFFE3B505 to 0xFF4F6D7A,
            0xFFFF6F59 to 0xFF254441, 0xFF9BC53D to 0xFF5B2A86, 0xFFC3423F to 0xFF211A1D, 0xFF5BC0EB to 0xFF3C1642,
            0xFFFDE74C to 0xFFC3423F, 0xFF7D5BA6 to 0xFF1B998B, 0xFFEE6C4D to 0xFF293241, 0xFF43AA8B to 0xFF253237,
        ).map { (a, b) -> a.toInt() to b.toInt() }
    }
}
