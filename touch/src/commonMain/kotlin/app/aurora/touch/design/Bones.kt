package app.aurora.touch.design

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aurora.touch.posterColumns

/** What a page will hold, while it waits for it. */
enum class Bones { Grid, Shelves, Rows, Home, Words }

/** The page's own shapes, breathing slowly, where its pictures and words will stand. */
@Composable
fun Skeleton(kind: Bones, modifier: Modifier = Modifier) {
    val breath by rememberInfiniteTransition(label = "waiting").animateFloat(0.55f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "breath")
    val still = LocalStill.current
    BoxWithConstraints(modifier.fillMaxSize().clipToBounds().semantics { contentDescription = "Loading"; progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }.graphicsLayer { alpha = if (still) 0.8f else breath }) {
        val wide = maxWidth.value.toInt()
        val card = RoundedCornerShape(G.rCard)
        when (kind) {
            Bones.Grid -> {
                val n = posterColumns(wide)
                Column(Modifier.offsetless().padding(horizontal = G.gutter, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    repeat(4) { Row(horizontalArrangement = Arrangement.spacedBy(G.cardGap)) { repeat(n) { Column(Modifier.weight(1f)) { Bone(Modifier.fillMaxWidth().aspectRatio(2f / 3f), card); Gap(h = 8.dp); Bone(Modifier.width(64.dp).height(12.dp)) } } } }
                }
            }
            Bones.Rows -> Column(Modifier.offsetless().padding(horizontal = G.gutter, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                repeat(7) { Row(verticalAlignment = Alignment.CenterVertically) { Bone(Modifier.size(64.dp, 96.dp), card); Gap(w = 16.dp); Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Bone(Modifier.width(180.dp).height(16.dp)); Bone(Modifier.width(120.dp).height(12.dp)) } } }
            }
            Bones.Words -> Column(Modifier.offsetless(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Bone(Modifier.width(180.dp).height(16.dp)); Bone(Modifier.widthIn(max = 440.dp).fillMaxWidth().height(52.dp), G.pill)
                Gap(h = 32.dp); Bone(Modifier.fillMaxWidth().height(14.dp)); Bone(Modifier.fillMaxWidth().height(14.dp)); Bone(Modifier.width(200.dp).height(14.dp))
            }
            else -> Column(Modifier.offsetless()) {
                if (kind == Bones.Home) Column(Modifier.fillMaxWidth().height((LocalWindowInfo.current.containerSize.height / androidx.compose.ui.platform.LocalDensity.current.density * 0.62f).dp).padding(horizontal = G.gutter), verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom), horizontalAlignment = if (wide < 600) Alignment.CenterHorizontally else Alignment.Start) {
                    Bone(Modifier.width(240.dp).height(48.dp)); Bone(Modifier.width(160.dp).height(16.dp)); Bone(if (wide < 600) Modifier.fillMaxWidth().height(52.dp) else Modifier.width(320.dp).height(52.dp), G.pill)
                }
                repeat(4) {
                    Bone(Modifier.padding(start = G.gutter, top = 32.dp).width(150.dp).height(20.dp)); Gap(h = 12.dp)
                    Row(Modifier.padding(start = G.gutter), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) { repeat(wide / 200 + 1) { Bone(Modifier.width(200.dp).aspectRatio(16f / 9f), card) } }
                }
            }
        }
    }
}

/** Measured without a limit below, so shapes that run past the page's foot keep their size. */
private fun Modifier.offsetless(): Modifier = layout { m, c -> val p = m.measure(c.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity)); layout(p.width, minOf(p.height, c.maxHeight)) { p.place(0, 0) } }

@Composable
private fun Bone(modifier: Modifier, shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(G.rSmall)) = Box(modifier.clip(shape).background(G.fill(0.09f)))

/**
 * A page with nothing to show: the look's own scene in a small window, one line, what to do, and the
 * buttons. It stands at one height on every page, whatever head the page has.
 */
@Composable
fun Scenelet(icon: ImageVector, head: String, line: String, modifier: Modifier = Modifier, more: @Composable () -> Unit = {}) {
    val high = LocalWindowInfo.current.containerSize.height
    Box(modifier.fillMaxSize().layout { m, c ->
        val p = m.measure(c.copy(minHeight = 0))
        val h = if (c.hasBoundedHeight) c.maxHeight else p.height
        layout(p.width, h) {
            val top = coordinates?.positionInRoot()?.y ?: 0f
            p.place(0, (high * 0.24f - top).toInt().coerceIn(0, (h - p.height).coerceAtLeast(0)))
        }
    }, contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 460.dp).padding(horizontal = 32.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // An arched window on the look's own scene, with the sign on its sill.
            val low = high < with(androidx.compose.ui.platform.LocalDensity.current) { 480.dp.toPx() }
            val (w, h) = if (low) 104 to 104 else 152 to 176
            val arch = RoundedCornerShape(topStart = (w / 2).dp, topEnd = (w / 2).dp, bottomStart = G.rCard, bottomEnd = G.rCard)
            Box(Modifier.size(w.dp, (h + 24).dp), contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.align(Alignment.TopCenter).size(w.dp, h.dp).clip(arch).border(1.dp, G.fill(0.22f), arch)) { LookPicture(G, w.toFloat(), w.toFloat() / h, Modifier.fillMaxSize()) }
                Box(Modifier.size(56.dp).clip(CircleShape).background(G.surfaceHi).border(3.dp, G.ground, CircleShape), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(24.dp), tint = G.ink) }
            }
            Gap(h = 16.dp)
            if (head.isNotEmpty()) { T(head, Type.headline, align = TextAlign.Center); Gap(h = 8.dp) }
            T(line, Type.body, color = G.inkDim, align = TextAlign.Center)
            more()
        }
    }
}

/** One poster still on its way, for the foot of a grid that reads on. */
@Composable
fun BonePoster() = Bone(Modifier.fillMaxWidth().aspectRatio(2f / 3f), RoundedCornerShape(G.rCard))
