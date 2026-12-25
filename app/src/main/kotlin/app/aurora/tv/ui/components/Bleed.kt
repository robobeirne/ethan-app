package app.aurora.tv.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** How far past its [Bleed] height a picture takes to melt into the page. */
private val MELT = 40.dp

/**
 * A page's big picture on a bright look that has the paper show round it: it runs off the top and the right edge,
 * and melts into the page at the side bar and at its foot. It is whole down to [height], so words and buttons
 * that end there stand on the picture, and the heading below stands on the page.
 */
@Composable
fun Bleed(height: () -> Dp, modifier: Modifier = Modifier, picture: @Composable BoxScope.() -> Unit) = Box(
    modifier.padding(start = FRAME_X - 16.dp).fillMaxWidth().layout { m, c ->
        val h = (height() + MELT).roundToPx()
        val p = m.measure(c.copy(minHeight = h, maxHeight = h)); layout(p.width, h) { p.place(0, 0) }
    }.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        // Eased, so no edge can be seen where the melting starts.
        fun soft(from: Float, to: Float) = Array(9) { i -> val t = i / 8f; (from + (to - from) * t) to Color.Black.copy(alpha = t * t * (3 - 2 * t)) }
        drawRect(Brush.horizontalGradient(*soft(0f, 1f), endX = 28.dp.toPx()), blendMode = BlendMode.DstIn)
        val whole = 1f - MELT.toPx() * 1.4f / size.height
        drawRect(Brush.verticalGradient(*soft(1f, whole).reversedArray()), blendMode = BlendMode.DstIn)
    },
) { Box(Modifier.fillMaxSize(), content = picture) }
