package app.aurora.touch.design

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.lerp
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
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aurora.touch.posterColumns

/** What a page will hold, while it waits for it. */
enum class Bones { Grid, Shelves, Rows, Home }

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
            else -> Column(Modifier.offsetless()) {
                if (kind == Bones.Home) Column(Modifier.fillMaxWidth().height((LocalWindowInfo.current.containerSize.height / androidx.compose.ui.platform.LocalDensity.current.density * 0.62f).dp).padding(horizontal = G.gutter), verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom), horizontalAlignment = Alignment.Start) {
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

/** Breathes slowly, as everything does that stands where something is on its way, and says so once to a screen reader. */
@Composable
fun Modifier.breathes(): Modifier {
    val breath by rememberInfiniteTransition(label = "waiting").animateFloat(0.55f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "breath")
    val still = LocalStill.current
    return semantics { contentDescription = "Loading"; progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }.graphicsLayer { alpha = if (still) 0.8f else breath }
}

/**
 * The shape of a word or a button in its own place: it is measured as itself and drawn as a bar, and nothing in it can be pressed or
 * read out. A line of words is drawn as high as its letters, not as its line.
 */
@Composable
fun Modifier.bone(shape: androidx.compose.ui.graphics.Shape? = null): Modifier {
    val fill = G.fill(0.09f); val round = RoundedCornerShape(G.rSmall)
    return clearAndSetSemantics {}.drawWithContent {
        val high = if (shape != null) size.height else size.height * 0.62f
        val outline = (shape ?: round).createOutline(androidx.compose.ui.geometry.Size(size.width, high), layoutDirection, this)
        translate(0f, (size.height - high) / 2f) { drawOutline(outline, fill) }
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
            // An arched window with the sign on its sill: a picture house before the film in a grown-up's look, the place itself in a child's.
            val low = high < with(androidx.compose.ui.platform.LocalDensity.current) { 480.dp.toPx() }
            val (w, h) = if (low) 104 to 104 else 152 to 176
            val arch = RoundedCornerShape(topStart = (w / 2).dp, topEnd = (w / 2).dp, bottomStart = G.rCard, bottomEnd = G.rCard)
            Box(Modifier.size(w.dp, (h + 24).dp), contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.align(Alignment.TopCenter).size(w.dp, h.dp).clip(arch).border(1.dp, G.fill(0.22f), arch)) { if (G.spec in app.aurora.silo.look.Looks.children) LookPicture(G, w.toFloat(), w.toFloat() / h, Modifier.fillMaxSize()) else DarkHouse(Modifier.fillMaxSize()) }
                Box(Modifier.size(56.dp).clip(CircleShape).background(G.surfaceHi).border(3.dp, G.ground, CircleShape), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(24.dp), tint = G.ink) }
            }
            Gap(h = 16.dp)
            if (head.isNotEmpty()) { T(head, Type.headline, align = TextAlign.Center); Gap(h = 8.dp) }
            T(line, Type.body, color = G.inkDim, align = TextAlign.Center)
            more()
        }
    }
}

/** An empty picture house: the screen lit and blank, its light on the backs of three rows of seats. The page's sky is behind it already, so it is not that again. */
@Composable
private fun DarkHouse(modifier: Modifier) {
    val wall = lerp(G.surfaceHi, G.ground, if (G.light) 0.15f else 0.45f)
    val screen = if (G.light) Color.White else lerp(G.surfaceHi, G.ink, 0.62f)
    val glow = lerp(G.main, G.ink, if (G.light) 0f else 0.35f)
    val seat = lerp(G.surfaceHi, if (G.light) G.ink else G.accent, if (G.light) 0.30f else 0.16f)
    val dark = if (G.light) lerp(G.surfaceHi, G.ink, 0.62f) else lerp(G.ground, Color.Black, 0.35f)
    androidx.compose.foundation.Canvas(modifier.background(wall)) {
        val w = size.width; val h = size.height
        val left = w * 0.17f; val top = h * 0.27f; val wide = w * 0.66f; val high = wide * 0.52f
        val mid = Offset(w / 2f, top + high / 2f)
        drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(listOf(glow.copy(alpha = 0.42f), Color.Transparent), mid, w * 0.72f), w * 0.72f, mid)
        drawRoundRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(screen, lerp(screen, glow, 0.25f)), top, top + high), Offset(left, top), androidx.compose.ui.geometry.Size(wide, high), androidx.compose.ui.geometry.CornerRadius(w * 0.02f))
        // Each row nearer to us is larger and darker; the screen's light lies along the top of every back.
        for (row in 0..2) {
            val across = 7 - row * 2; val step = w * (0.17f + 0.07f * row); val back = step * 0.80f; val y = h * (0.62f + 0.105f * row)
            val tone = lerp(seat, dark, row / 2f)
            for (i in 0 until across + 2) {
                val x = w / 2f + (i - (across + 1) / 2f) * step - back / 2f
                val r = androidx.compose.ui.geometry.CornerRadius(back * 0.30f)
                drawRoundRect(lerp(tone, glow, 0.45f - 0.12f * row), Offset(x, y), androidx.compose.ui.geometry.Size(back, h), r)
                drawRoundRect(tone, Offset(x, y + w * 0.012f), androidx.compose.ui.geometry.Size(back, h), r)
            }
        }
    }
}

/** One poster still on its way, for the foot of a grid that reads on. */
@Composable
fun BonePoster() = Bone(Modifier.fillMaxWidth().aspectRatio(2f / 3f), RoundedCornerShape(G.rCard))
