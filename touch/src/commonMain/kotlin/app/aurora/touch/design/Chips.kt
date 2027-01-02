package app.aurora.touch.design

import androidx.compose.ui.layout.layout
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/*
 * The small choices of a page. What is chosen here has an outline and a light fill (a filter,
 * here and in the player alike) or a line under it (a part of the page). White is for the one action.
 */

/** A filter: outlined and a little lighter when chosen, a faint fill otherwise, with a chevron when it opens a list. The mark is small, the target is not. */
@Composable
fun Chip(label: String, selected: Boolean = false, opens: Boolean = false, leaves: Boolean = false, /** A few quieter words after the name, such as a season's average. */ note: String? = null, onClick: () -> Unit) {
    val shape = G.pill
    Box(Modifier.seenWhen(selected).heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick).semantics { this.selected = selected; contentDescription = label + note.orEmpty() }, contentAlignment = Alignment.Center) {
        Row(
            Modifier.heightIn(min = 36.dp).clip(shape).background(G.fill(if (selected) 0.20f else 0.10f)).border(1.5.dp, if (selected) G.ink else Color.Transparent, shape)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            T(label, Type.meta, color = G.ink, weight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
            if (note != null) T(note, Type.meta, color = G.inkDim, maxLines = 1)
            if (opens) { Gap(w = 4.dp); Icon(Icons.chevronDown, null, Modifier.size(16.dp), tint = G.ink) }
            // An arrow to the right: this one opens another page.
            else if (leaves) { Gap(w = 4.dp); Icon(Icons.chevronRight, null, Modifier.size(16.dp), tint = G.ink) }
        }
    }
}

/** A filter in force: a tap on its words changes it, a tap on its cross takes it off. */
@Composable
fun HeldChip(label: String, onRemove: () -> Unit, onClick: () -> Unit) {
    val ink = G.ink; val fill = G.fill(0.20f); val round = if (G.sharp) G.rCard else 18.dp
    Row(Modifier.heightIn(min = 48.dp).drawBehind {
        // The mark is 36 dp high, as on every chip; the room for a finger reaches past it.
        val h = 36.dp.toPx(); val top = (size.height - h) / 2; val r = round.toPx()
        drawRoundRect(fill, Offset(0f, top), androidx.compose.ui.geometry.Size(size.width, h), androidx.compose.ui.geometry.CornerRadius(r))
        drawRoundRect(ink, Offset(0.75.dp.toPx(), top + 0.75.dp.toPx()), androidx.compose.ui.geometry.Size(size.width - 1.5.dp.toPx(), h - 1.5.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(r), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
    }, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick).semantics { selected = true; contentDescription = label }.padding(start = 16.dp, end = 4.dp), contentAlignment = Alignment.Center) {
            T(label, Type.meta, color = G.ink, weight = FontWeight.Bold, maxLines = 1)
        }
        Box(Modifier.size(40.dp, 48.dp).clickable(role = Role.Button, onClick = onRemove).semantics { contentDescription = "Take off $label" }, contentAlignment = Alignment.Center) { Icon(Icons.close, null, Modifier.size(16.dp), tint = G.ink) }
    }
}

/** A way to another page at the end of a row of parts: words like theirs and an arrow, so the row speaks one language. */
@Composable
fun TabLink(label: String, onClick: () -> Unit) = Row(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    T(label, Type.title, color = G.inkDim, maxLines = 1)
    Gap(w = 4.dp); Icon(Icons.chevronRight, null, Modifier.size(16.dp), tint = G.muted)
}

/** A part of the page: words with a line in the accent under the open one. Letters and line start on the page's edge; only the room for a finger reaches past them. */
@Composable
fun SectionTab(label: String, selected: Boolean, opens: Boolean = false, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val line = G.accentLine
    Box(
        Modifier.seenWhen(selected).layout { m, c ->
            val out = 8.dp.roundToPx(); val p = m.measure(c)
            layout((p.width - out).coerceAtLeast(0), p.height) { p.place(-out, 0) }
        }.heightIn(min = 48.dp).clickable(role = Role.Tab) { haptic.notch(); onClick() }.semantics { this.selected = selected; contentDescription = label }.padding(horizontal = 8.dp)
            .drawBehind { if (selected) drawRoundRect(line, Offset(0f, size.height - 6.dp.toPx()), Size(size.width, 3.dp.toPx()), CornerRadius(2.dp.toPx())) },
        contentAlignment = Alignment.Center,
    ) { Row(verticalAlignment = Alignment.CenterVertically) {
        T(label, Type.title, color = if (selected) G.ink else G.inkDim, maxLines = 1)
        // More of them stand behind this one.
        if (opens) { Gap(w = 4.dp); Icon(Icons.chevronDown, null, Modifier.size(18.dp), tint = if (selected) G.ink else G.inkDim) }
    } }
}

/** Chips on one line that slides. The chosen one comes to rest inside the page's margin, and what runs on fades at the edge. */
@Composable
fun ChipRow(modifier: Modifier = Modifier, gap: Int = 8, content: @Composable RowScope.() -> Unit) {
    val at = rememberScrollState()
    Row(modifier.fillMaxWidth().edges(at).horizontalScroll(at).padding(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(gap.dp), verticalAlignment = Alignment.CenterVertically, content = content)
}

/** Comes into view when it is chosen, with the page's margin beside it. */
@Composable
private fun Modifier.seenWhen(on: Boolean): Modifier {
    val seen = remember { BringIntoViewRequester() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val margin = with(LocalDensity.current) { G.gutter.toPx() }
    LaunchedEffect(on, size.width > 0) { if (on && size.width > 0) runCatching { seen.bringIntoView(Rect(-margin, 0f, size.width + margin, size.height.toFloat())) } }
    return bringIntoViewRequester(seen).onSizeChanged { size = it }
}

/** A row that runs past the screen fades at the side where there is more, so nothing looks cut. */
fun Modifier.edges(at: ScrollState): Modifier = edges({ at.canScrollBackward }, { at.canScrollForward })

fun Modifier.edges(before: () -> Boolean, after: () -> Boolean): Modifier = graphicsLayer {
    compositingStrategy = if (before() || after()) CompositingStrategy.Offscreen else CompositingStrategy.Auto
}.drawWithContent {
    drawContent()
    val w = 24.dp.toPx()
    if (before()) drawRect(Brush.horizontalGradient(0f to Color.Transparent, 1f to Color.Black, startX = 0f, endX = w), size = Size(w, size.height), blendMode = BlendMode.DstIn)
    if (after()) drawRect(Brush.horizontalGradient(0f to Color.Black, 1f to Color.Transparent, startX = size.width - w, endX = size.width), topLeft = Offset(size.width - w, 0f), size = Size(w, size.height), blendMode = BlendMode.DstIn)
}
