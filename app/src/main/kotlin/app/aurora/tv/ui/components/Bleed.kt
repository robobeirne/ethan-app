package app.aurora.tv.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aurora.silo.look.Cut
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.Look

/** How far past its [Bleed] height a picture runs. Tall, it goes past the buttons; low, among the rows, it stops soon after its words and leaves the next heading room. */
private fun foot(height: Dp): Dp = (if (Look.now.spec.cut == Cut.Scallop) 19.dp else 14.dp) + 12.dp * ((height - 234.dp) / 113.dp).coerceIn(0f, 1f)
/** How much of that foot melts into the paper. */
private fun melt(height: Dp): Dp = 22.dp + 18.dp * ((height - 234.dp) / 113.dp).coerceIn(0f, 1f)

/**
 * A page's big picture on a bright look: it runs off the top and the right edge, and its foot goes into the paper.
 * On plain paper it melts away. In the Sweet Shop it ends in icing: a row of round drops.
 */
@Composable
fun Bleed(height: () -> Dp, modifier: Modifier = Modifier, picture: @Composable BoxScope.() -> Unit) = Box(
    modifier.padding(start = FRAME_X).fillMaxWidth().layout { m, c ->
        val h = height().let { it + foot(it) }.roundToPx()
        val p = m.measure(c.copy(minHeight = h, maxHeight = h)); layout(p.width, h) { p.place(0, 0) }
    },
) {
    Box(Modifier.fillMaxSize(), content = picture)
    val paper = G.ground
    val drops = Look.now.spec.cut == Cut.Scallop
    Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(if (drops) DROP else 40.dp)) {
        if (!drops) { val m = melt(height()).toPx(); drawRect(Brush.verticalGradient(0f to paper.copy(alpha = 0f), 0.30f to paper.copy(alpha = 0.05f), 0.55f to paper.copy(alpha = 0.28f), 0.78f to paper.copy(alpha = 0.70f), 1f to paper, startY = size.height - m, endY = size.height), Offset(0f, size.height - m)); return@Canvas }
        // What is left between the drops is the shop's own wall.
        val n = (size.width / 34.dp.toPx()).toInt().coerceAtLeast(1); val b = size.width / n; val q = size.height
        val p = Path().apply { moveTo(0f, q); lineTo(0f, 0f); for (i in 0 until n) cubicTo(i * b + b * 0.02f, q * 1.32f, (i + 1) * b - b * 0.02f, q * 1.32f, (i + 1) * b, 0f); lineTo(size.width, q); close() }
        drawPath(p, paper)
    }
}
private val DROP = 10.dp
