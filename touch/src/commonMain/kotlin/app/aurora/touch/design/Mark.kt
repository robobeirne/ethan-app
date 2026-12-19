package app.aurora.touch.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The app's mark: three bars of light, as on the launcher icon. Drawn, so it needs no picture file. */
@Composable
fun BrandMark(size: Dp = 56.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size).clearAndSetSemantics {}) {
        // The mark's own bounds in the icon's 108-unit box: x 33 to 81, y 27 to 83.
        val k = this.size.minDimension / 56f
        val ox = (this.size.width - 48f * k) / 2f
        val oy = (this.size.height - 56f * k) / 2f
        for ((x, top, bottom, colour) in BARS) {
            drawRoundRect(colour, Offset(ox + (x - 33) * k, oy + (top - 27) * k), Size(14f * k, (bottom - top) * k), CornerRadius(7f * k))
        }
    }
}

private data class Bar(val x: Float, val top: Float, val bottom: Float, val colour: Color)

private val BARS = listOf(
    Bar(33f, 39f, 83f, Color(0xFF52E8B4)),
    Bar(50f, 27f, 83f, Color(0xFFF3EFE9)),
    Bar(67f, 45f, 83f, Color(0xFF9B7BFF)),
)
