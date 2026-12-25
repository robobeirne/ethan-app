package app.aurora.tv.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** How far past its [Bleed] height a picture runs, so a word under a button still stands on it. */
private val FOOT = 32.dp

/**
 * A page's big picture on a bright look: a window that runs off the right edge, and off the top unless
 * something hangs there ([top], such as an awning). Its edges are clean lines with one large round corner,
 * and the paper stands plain beside and under it.
 */
@Composable
fun Bleed(height: () -> Dp, top: Dp = 0.dp, modifier: Modifier = Modifier, picture: @Composable BoxScope.() -> Unit) = Box(
    modifier.padding(start = FRAME_X - 12.dp, top = top).fillMaxWidth().layout { m, c ->
        val h = (height() + FOOT - top).roundToPx()
        val p = m.measure(c.copy(minHeight = h, maxHeight = h)); layout(p.width, h) { p.place(0, 0) }
    }.clip(RoundedCornerShape(topStart = if (top > 0.dp) ROUND else 0.dp, bottomStart = ROUND)),
) { Box(Modifier.fillMaxSize(), content = picture) }

private val ROUND = 32.dp
