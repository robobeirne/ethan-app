package app.ethan.tv.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.ethan.silo.Item
import app.ethan.tv.LocalGraph
import app.ethan.tv.ui.theme.G
import app.ethan.tv.ui.theme.T
import app.ethan.tv.ui.theme.Type
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade

/**
 * The one focus treatment used everywhere: a scale-up and a white ring.
 * D-pad Enter and the remote's select button both trigger [onClick].
 */
@Composable
fun Focusable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(G.cardRadius),
    scale: Float = G.focusScale,
    ring: Boolean = true,
    focusRequester: FocusRequester? = null,
    onFocus: (Boolean) -> Unit = {},
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val s by animateFloatAsState(if (focused) scale else 1f, tween(G.normal), label = "focus-scale")
    val src = remember { MutableInteractionSource() }
    Box(
        modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused; onFocus(it.isFocused) }
            .graphicsLayer { scaleX = s; scaleY = s }
            .then(if (focused && ring) Modifier.border(G.focusRing, G.focus, shape) else Modifier)
            .clip(shape)
            .clickable(interactionSource = src, indication = null, onClick = onClick),
    ) { content(focused) }
}

/** Remote artwork with a quiet placeholder. `demo:` URLs are drawn locally. */
@Composable
fun Art(url: String?, modifier: Modifier = Modifier, scale: ContentScale = ContentScale.Crop, alignment: Alignment = Alignment.Center, placeholder: Color = G.surface) {
    val graph = LocalGraph.current
    val resolved = remember(url) { graph.catalog.imageUrl(url) }
    Box(modifier.background(placeholder)) {
        if (resolved != null) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(resolved).crossfade(G.normal).build(),
                contentDescription = null,
                contentScale = scale,
                alignment = alignment,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** White when focused, translucent when not: the pattern every big streaming app uses on TV. */
@Composable
fun PillButton(
    text: String?,
    icon: ImageVector? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    active: Boolean = false,
    progress: Float? = null,
    onFocus: (Boolean) -> Unit = {},
) {
    val shape = RoundedCornerShape(8.dp)
    Focusable(onClick, modifier, shape = shape, scale = 1.06f, ring = false, focusRequester = focusRequester, onFocus = onFocus) { f ->
        val bg = if (f) G.focus else Color(0x4DF3EFE9)
        val fg = if (f) Color.Black else G.ink
        Column(Modifier.background(bg)) {
            Row(
                Modifier.height(40.dp).padding(horizontal = if (text == null) 10.dp else 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (icon != null) Icon(icon, 20.dp, if (active && !f) G.accent else fg)
                if (text != null) T(text, Type.label, color = fg, maxLines = 1)
            }
            if (progress != null) ProgressLine(progress, Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(bottom = 6.dp), track = if (f) Color(0x33000000) else Color(0x33FFFFFF))
        }
    }
}

@Composable
fun ProgressLine(fraction: Float, modifier: Modifier = Modifier, height: Dp = 3.dp, track: Color = Color(0x4DFFFFFF)) {
    Box(modifier.height(height).clip(RoundedCornerShape(height)).background(track)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).background(G.accent))
    }
}

/** A small outlined label for quality and rating facts: 4K, HDR10, Atmos, 15. */
@Composable
fun Badge(text: String, modifier: Modifier = Modifier) {
    Box(modifier.border(1.dp, Color(0x80F3EFE9), RoundedCornerShape(3.dp)).padding(horizontal = 5.dp, vertical = 1.dp)) {
        T(text, Type.caption, color = G.inkDim, maxLines = 1)
    }
}

/** A grey block that breathes while content loads. No spinners on TV. */
@Composable
fun Skeleton(modifier: Modifier, shape: Shape = RoundedCornerShape(G.cardRadius)) {
    val t = rememberInfiniteTransition(label = "skeleton")
    val a by t.animateFloat(0.35f, 0.7f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "skeleton-alpha")
    Box(modifier.clip(shape).background(G.surfaceHi.copy(alpha = a)))
}

/** Netflix-style landscape box art: backdrop, the title's logo or name over it, progress under it. */
@Composable
fun TitleCard(
    item: Item,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showProgress: Boolean = true,
    episodeStill: Boolean = false,
    onFocus: (Boolean) -> Unit = {},
) {
    Column(modifier.width(G.cardW)) {
        Focusable(onClick, Modifier.size(G.cardW, G.cardH), onFocus = onFocus) {
            val img = if (episodeStill) item.stillUrl ?: item.backdropUrl else item.seriesBackdropUrl.takeIf { item.isEpisode } ?: item.backdropUrl ?: item.posterUrl
            Art(img, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color(0xB3000000))))
            val logo = item.logoUrl
            if (logo != null && !episodeStill) {
                Art(logo, Modifier.align(Alignment.BottomStart).padding(8.dp).fillMaxWidth(0.62f).height(30.dp),
                    scale = ContentScale.Fit, alignment = Alignment.BottomStart, placeholder = Color.Transparent)
            } else {
                T(if (item.isEpisode && !episodeStill) item.seriesTitle ?: item.title else item.title, Type.label, Modifier.align(Alignment.BottomStart).padding(8.dp), maxLines = 2, shadow = true)
            }
            if (item.played && !item.isSeries) CornerMark(Modifier.align(Alignment.TopEnd)) { Icon(Icons.check, 11.dp, Color.White) }
        }
        val p = item.progress
        if (showProgress && p != null) {
            ProgressLine(p, Modifier.fillMaxWidth().padding(top = 6.dp))
        }
    }
}

@Composable
private fun CornerMark(modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.padding(6.dp).size(20.dp).clip(CircleShape).background(G.accent), contentAlignment = Alignment.Center, content = content)
}

/** A row heading plus horizontally scrolling content, aligned to the safe area. */
@Composable
fun RowHeading(text: String, modifier: Modifier = Modifier) {
    T(text, Type.title, modifier.padding(start = G.safeX, bottom = 8.dp), maxLines = 1)
}

val SafeRowPadding = PaddingValues(horizontal = G.safeX)

@Composable
fun Gap(h: Dp = 0.dp, w: Dp = 0.dp) = Spacer(Modifier.height(h).width(w))
