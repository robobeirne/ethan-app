package app.aurora.tv.ui.components

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/**
 * The light round a focused card. One soft edge is blurred once, in memory, and then drawn as nine
 * pieces: four corners, four sides that stretch, and nothing in the middle. No blur runs while the
 * remote moves, so it costs a Fire TV Stick eight small pictures a frame and no buffer.
 */
internal object Glow {
    /** How far the light reaches past the card. */
    val REACH = 24.dp
    private var made: ImageBitmap? = null
    private var key = 0L

    private fun sheet(reach: Int, corner: Int): ImageBitmap {
        val k = reach.toLong() shl 32 or corner.toLong()
        made?.takeIf { key == k }?.let { return it }
        val cell = reach + corner; val side = cell * 2 + 2
        val b = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val r = RectF(reach.toFloat(), reach.toFloat(), (side - reach).toFloat(), (side - reach).toFloat())
        // A wide faint light and a close bright one: together they fall off as a lamp's does.
        for ((blur, a) in listOf(0.52f to 150, 0.22f to 190)) c.drawRoundRect(r, corner.toFloat(), corner.toFloat(),
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; alpha = a; maskFilter = BlurMaskFilter(reach * blur, BlurMaskFilter.Blur.NORMAL) })
        return b.asImageBitmap().also { made = it; key = k }
    }

    /**
     * [down] moves the light, not the card. Nothing is drawn within the card's own outline, or the inner ends of the
     * pieces would show as a frame through a card one sees through. The edge cut out lies under the focus ring.
     */
    fun draw(on: DrawScope, color: Color, alpha: Float, radius: Dp, down: Dp = 0.dp) = with(on) {
        if (alpha <= 0.01f) return@with
        val reach = REACH.roundToPx(); val corner = radius.roundToPx().coerceAtLeast(1)
        val s = sheet(reach, corner); val cell = reach + corner; val mid = 2
        val w = size.width.toInt() + 2 * reach; val h = size.height.toInt() + 2 * reach
        val tint = ColorFilter.tint(color, BlendMode.SrcIn)
        val xs = listOf(Triple(0, cell, 0 to cell), Triple(cell, mid, cell to w - 2 * cell), Triple(cell + mid, cell, w - cell to cell))
        val ys = listOf(Triple(0, cell, 0 to cell), Triple(cell, mid, cell to h - 2 * cell), Triple(cell + mid, cell, h - cell to cell))
        // The largest upright box inside the round corners.
        val hole = corner * 0.293f
        val fall = down.toPx()
        withTransform({ clipRect(hole, hole, size.width - hole, size.height - hole, ClipOp.Difference); translate(0f, fall) }) {
            for ((i, x) in xs.withIndex()) for ((j, y) in ys.withIndex()) {
                if (i == 1 && j == 1 || x.third.second <= 0 || y.third.second <= 0) continue
                drawImage(s, IntOffset(x.first, y.first), IntSize(x.second, y.second), IntOffset(x.third.first - reach, y.third.first - reach), IntSize(x.third.second, y.third.second), alpha.coerceIn(0f, 1f), colorFilter = tint)
            }
        }
    }
}
