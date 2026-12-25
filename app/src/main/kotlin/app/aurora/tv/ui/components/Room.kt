package app.aurora.tv.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type

/**
 * A page of rows that moves a whole row at a time: the card in focus rests [head] below the top, so its
 * heading shows above it and its name below. A [head] larger than what stands above a row brings the page
 * back to its top. [page] gets a wrapper for each row's own content, inside
 * which cards scroll sideways as they do anywhere.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RowPages(head: () -> Dp, page: @Composable (inRow: @Composable (@Composable () -> Unit) -> Unit) -> Unit) {
    val sideways = LocalBringIntoViewSpec.current
    val density = LocalDensity.current
    val at by rememberUpdatedState(head)
    val down = remember(density) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = offset - with(density) { at().toPx() }
        }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides down) {
        page { row -> CompositionLocalProvider(LocalBringIntoViewSpec provides sideways) { row() } }
    }
}

/** One line in the largest of [sizes] that fits: some looks have wide letters, and no name is cut short or broken over two lines for that. Lines that stand together name each other in [with], and share one size. Where even the smallest is too wide, they are set in [plain]. */
@Composable
fun FitLine(text: String, style: TextStyle, sizes: List<TextUnit>, modifier: Modifier = Modifier, color: Color = G.ink, with: List<String> = emptyList(), plain: TextStyle? = null) = BoxWithConstraints(modifier) {
    val measurer = rememberTextMeasurer()
    val room = constraints.maxWidth
    val size = remember(text, with, style, room) {
        sizes.firstOrNull { s -> room == Constraints.Infinity || (with + text).all { measurer.measure(it, style.copy(fontSize = s, lineHeight = 1.1.em), maxLines = 1, softWrap = false).size.width <= room } }
    }
    if (size == null && plain != null) T(text, plain, color = color, maxLines = 1)
    else T(text, style.copy(lineHeight = if (size == sizes.first()) style.lineHeight else 1.1.em), color = color, size = size ?: sizes.last(), maxLines = 1)
}

/**
 * A tile's name on one or two lines, in the largest of [sizes] which breaks no word: the looks with wide
 * letters would cut "Adventure" in half. Where even the smallest is too wide, the reading face takes over.
 * The height counts too: a name takes no more than the tile has left for it.
 * Tiles that stand together name each other in [with], and share one size.
 */
@Composable
fun FitWords(text: String, sizes: List<TextUnit>, modifier: Modifier = Modifier, with: List<String> = emptyList()) = BoxWithConstraints(modifier) {
    val measurer = rememberTextMeasurer()
    val room = constraints.maxWidth
    val high = constraints.maxHeight
    val style = Type.marquee.copy(lineHeight = 1.02.em)
    val size = remember(text, with, style, room, high) {
        sizes.firstOrNull { s ->
            val at = style.copy(fontSize = s)
            room == Constraints.Infinity || (with + text).distinct().all { t ->
                t.split(' ', '-').all { measurer.measure(it, at, maxLines = 1, softWrap = false).size.width <= room } &&
                    !measurer.measure(t, at, maxLines = 2, constraints = Constraints(maxWidth = room)).let { it.hasVisualOverflow || it.size.height > high }
            }
        }
    }
    if (size == null) T(text, Type.title, color = Color.White, maxLines = 2, shadow = true)
    else T(text, style, color = Color.White, size = size, maxLines = 2, shadow = true)
}
