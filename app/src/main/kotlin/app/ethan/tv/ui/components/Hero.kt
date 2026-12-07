package app.ethan.tv.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.ethan.silo.Item
import app.ethan.tv.ui.theme.G
import app.ethan.tv.ui.theme.T
import app.ethan.tv.ui.theme.Type
import kotlin.math.roundToInt

/**
 * Keeps the focused child at a fixed point of the viewport, so the eye stays
 * still while the content moves: rows pin to the top of their area, cards to
 * the left edge.
 */
@OptIn(ExperimentalFoundationApi::class)
class PivotSpec(private val pivotPx: Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = offset - pivotPx
}

/** The backdrop behind Home and Details: art to the top right, fading into the ground on the left and below. */
@Composable
fun Backdrop(url: String?, modifier: Modifier = Modifier, widthFraction: Float = 0.78f, heightFraction: Float = 0.82f) {
    Box(modifier.fillMaxSize()) {
        Crossfade(url, Modifier.align(Alignment.TopEnd).fillMaxWidth(widthFraction).fillMaxHeight(heightFraction), tween(G.slow), label = "backdrop") { u ->
            Box(Modifier.fillMaxSize()) {
                Art(u, Modifier.fillMaxSize(), alignment = Alignment.TopCenter, placeholder = G.ground)
            }
        }
        Box(
            Modifier.align(Alignment.TopEnd).fillMaxWidth(widthFraction).fillMaxHeight(heightFraction)
                .background(Brush.horizontalGradient(0f to G.ground, 0.32f to G.ground.copy(alpha = 0.55f), 0.6f to Color.Transparent))
        )
        Box(
            Modifier.align(Alignment.TopEnd).fillMaxWidth(widthFraction).fillMaxHeight(heightFraction)
                .background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to G.ground))
        )
    }
}

/** Year, age rating, length and picture badges: the line under every title. */
@Composable
fun MetaLine(item: Item, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (item.isEpisode) {
            item.episodeLabel?.let { T(it, Type.meta, color = G.ink) }
            T(item.title, Type.meta, color = G.ink, maxLines = 1)
        } else {
            (item.year ?: item.releaseDate?.take(4)?.toIntOrNull() ?: item.firstAirDate?.take(4)?.toIntOrNull())?.let { T("$it", Type.meta) }
            item.contentRating?.let { Badge(it) }
            val len = when {
                item.isSeries && item.seasonCount != null -> if (item.seasonCount == 1) "1 Season" else "${item.seasonCount} Seasons"
                else -> runtimeText(item.totalSeconds)
            }
            if (len.isNotEmpty()) T(len, Type.meta)
        }
        qualityBadge(item)?.let { Badge(it) }
        item.overlay?.hdr?.let { Badge(if (it.contains("dolby", true) || it.contains("dv", true)) "Dolby Vision" else "HDR") }
    }
}

fun qualityBadge(item: Item): String? {
    val r = item.overlay?.resolution ?: item.versions.firstOrNull()?.resolution ?: return null
    return when {
        r.contains("2160") || r.contains("4k", true) || r.contains("uhd", true) -> "4K"
        r.contains("1080") || r.contains("720") || r.contains("hd", true) -> "HD"
        else -> null
    }
}

fun runtimeText(seconds: Double): String {
    if (seconds <= 0) return ""
    val m = (seconds / 60).roundToInt()
    return if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m"
}

fun remainingText(item: Item): String? {
    val left = item.totalSeconds - item.resumeSeconds
    if (item.progress == null || left <= 0) return null
    val m = (left / 60).roundToInt().coerceAtLeast(1)
    return if (m >= 60) "${m / 60}h ${m % 60}m left" else "$m min left"
}

/** Title logo when the server has one, else the title set large. */
@Composable
fun TitleArt(item: Item, maxWidth: Dp = 320.dp, height: Dp = 96.dp, modifier: Modifier = Modifier) {
    val logo = item.logoUrl
    val name = if (item.isEpisode) item.seriesTitle ?: item.title else item.title
    if (logo != null) {
        Art(logo, modifier.width(maxWidth).height(height), scale = ContentScale.Fit, alignment = Alignment.BottomStart, placeholder = Color.Transparent)
    } else {
        Box(modifier.widthIn(max = maxWidth + 120.dp).height(height), contentAlignment = Alignment.BottomStart) {
            T(name, Type.display, maxLines = 2, shadow = true)
        }
    }
}

/** The left-hand info block of the billboard. Changes with focus, cross-fading. */
@Composable
fun HeroInfo(item: Item?, modifier: Modifier = Modifier, extra: @Composable (Item) -> Unit = {}) {
    AnimatedContent(item, modifier, transitionSpec = { fadeIn(tween(G.normal)) togetherWith fadeOut(tween(G.fast)) }, contentKey = { it?.id }, label = "hero") { it ->
        if (it == null) return@AnimatedContent
        Column(Modifier.width(430.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TitleArt(it, height = 80.dp)
            MetaLine(it)
            val text = it.overview ?: it.tagline
            if (!text.isNullOrBlank()) T(text, Type.body, maxLines = if (remainingText(it) != null) 2 else 3)
            extra(it)
        }
    }
}

@Composable
fun BoxScope.BottomFade(height: Dp = 60.dp) {
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(height).background(Brush.verticalGradient(listOf(Color.Transparent, G.ground))))
}

@Composable
fun EmptyNote(title: String, text: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = G.safeX), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        T(title, Type.title)
        T(text, Type.body)
    }
}
