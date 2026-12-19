package app.aurora.tv.ui.components

import kotlinx.datetime.toKotlinLocalTime

import androidx.compose.ui.unit.sp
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
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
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

/**
 * The backdrop behind Home and Details: art to the top right, fading into the
 * ground on the left and below. The page underneath takes a soft wash of the
 * art's own colour, so each title lights the room a little differently.
 */
@Composable
fun Backdrop(url: String?, modifier: Modifier = Modifier, widthFraction: Float = 0.8f, heightFraction: Float = 0.8f) {
    var mood by remember { mutableStateOf(G.ground) }
    val tint by animateColorAsState(mood, tween(700), label = "mood")
    // The artwork owns this page: its own ground, so the sky behind never shows a seam at the art's edge.
    Box(modifier.fillMaxSize().background(G.ground)) {
        Crossfade(url, Modifier.align(Alignment.TopEnd).fillMaxWidth(widthFraction).fillMaxHeight(heightFraction), tween(G.slow), label = "backdrop") { u ->
            Box(Modifier.fillMaxSize()) {
                Art(u, Modifier.fillMaxSize(), alignment = Alignment.TopCenter, placeholder = Color.Transparent, onColor = { mood = it; app.aurora.tv.ui.theme.Aura.take(it) })
            }
        }
        Box(
            Modifier.align(Alignment.TopEnd).fillMaxWidth(widthFraction).fillMaxHeight(heightFraction)
                .background(Brush.horizontalGradient(0f to G.ground, 0.3f to G.ground.copy(alpha = 0.6f), 0.62f to Color.Transparent))
        )
        Box(
            Modifier.align(Alignment.TopEnd).fillMaxWidth(widthFraction).fillMaxHeight(heightFraction)
                .background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to G.ground.copy(alpha = 0.92f)))
        )
        // The mood tint sits over the scrims, so no scrim edge cuts through it.
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(tint.copy(alpha = 0.42f), Color.Transparent), center = Offset(1500f, 1100f), radius = 1500f)))
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(tint.copy(alpha = 0.26f), Color.Transparent), center = Offset(0f, 900f), radius = 1100f)))
    }
}

/** Year, age rating, length and picture badges: the line under every title. */
@Composable
fun MetaLine(item: Item, modifier: Modifier = Modifier, audio: Boolean = true, ends: Boolean = false, version: app.aurora.silo.Version? = null) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (item.isEpisode) {
            item.episodeLabel?.let { T(it, Type.meta, color = G.ink) }
            T(item.title, Type.meta, color = G.ink, maxLines = 1)
        } else {
            (item.year ?: item.releaseDate?.take(4)?.toIntOrNull() ?: item.firstAirDate?.take(4)?.toIntOrNull())?.let { T("$it", Type.meta) }
            item.contentRating?.let { Badge(it) }
            if (app.aurora.tv.LocalGraph.current.features.showAdvisoryAge) advisoryText(item)?.let { T(it, Type.meta) }
            val len = when {
                item.isSeries && item.seasonCount != null -> if (item.seasonCount == 1) "1 Season" else "${item.seasonCount} Seasons"
                else -> runtimeText(item.totalSeconds)
            }
            if (len.isNotEmpty()) T(len, Type.meta)
        }
        // [version]: the file Play starts, when a title has several. The badges then tell of that file, not of the best one:
        // on the Cube a title page said "4K · DTS-HD" while the Default version setting made the 1080p file play.
        (if (version != null) version.resolution?.let(::resolutionBadge) else qualityBadge(item))?.let { Badge(it) }
        val hdr = item.overlay?.hdr
        if (version == null || version.hdr) (hdr ?: if (version?.hdr == true) "HDR" else null)?.let { Badge(if (it.contains("dolby", true) || it.contains("dv", true)) "Dolby Vision" else "HDR") }
        if (audio) (if (version != null) app.aurora.tv.ui.screens.soundLabel(version) else item.overlay?.audio)?.let { a ->
            when {
                a.contains("atmos", true) -> Badge("Atmos")
                a.contains("7.1") || a.contains("5.1") || a.contains("dts", true) -> Badge(a.replace("Dolby ", ""))
                else -> null
            }
        }
        // When it would end if started this minute: the fact that settles a late evening.
        if (ends) endsText(item)?.let { T(it, Type.meta, color = G.muted, maxLines = 1) }
    }
}

/** "Ends 23:10" for a film or episode not yet begun. A title in progress says it beside its time left. */
fun endsText(item: Item, now: java.time.LocalTime = app.aurora.tv.ui.theme.Today.time): String? =
    if (item.isSeries || item.totalSeconds <= 0 || item.progress != null) null else app.aurora.silo.lounge.ShowTimes.endsAt(now.toKotlinLocalTime(), item.totalSeconds)

/** "23 min left, ends 21:47" for a title in progress. */
fun remainingEnds(item: Item, now: java.time.LocalTime = app.aurora.tv.ui.theme.Today.time): String? =
    remainingText(item)?.let { "$it, " + app.aurora.silo.lounge.ShowTimes.endsAt(now.toKotlinLocalTime(), item.totalSeconds - item.resumeSeconds).replaceFirstChar { c -> c.lowercase() } }

fun qualityBadge(item: Item): String? =
    (item.overlay?.resolution ?: item.versions.firstOrNull()?.resolution)?.let(::resolutionBadge)

/** "4K" or "HD" for a file's resolution as Silo writes it. */
fun resolutionBadge(r: String): String? {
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
    // Silo's Show title art: off sets every title in type instead of its logo.
    val logo = item.logoUrl?.takeIf { app.aurora.tv.LocalGraph.current.features.titleArt }
    val name = if (item.isEpisode) item.seriesTitle ?: item.title else item.title
    if (logo != null) {
        Art(logo, modifier.width(maxWidth).height(height), scale = ContentScale.Fit, alignment = Alignment.BottomStart, placeholder = Color.Transparent)
    } else {
        Box(modifier.widthIn(max = maxWidth + 120.dp).height(height), contentAlignment = Alignment.BottomStart) {
            // Sized to the box: a short name fills one line, a long one gets two lines that both fit.
            val oneLine = (height.value / 1.15f).coerceIn(14f, 40f)
            val twoLines = (height.value / 2.2f).coerceIn(13f, 40f)
            val long = name.length > 16
            val size = if (long) twoLines else oneLine
            T(name, Type.display.copy(fontSize = size.sp, lineHeight = (size * 1.05f).sp), maxLines = if (long) 2 else 1, shadow = true)
        }
    }
}

/**
 * The billboard's info block: logo, why it's here (Top 10, new season),
 * the facts line, outside scores, the synopsis and the moods. Follows focus,
 * cross-fading, so details never need a separate page to judge a title.
 */
@Composable
fun HeroInfo(item: Item?, modifier: Modifier = Modifier, showScores: Boolean = true, carryOn: String? = null, extra: @Composable (Item) -> Unit = {}) {
    val topTen = LocalTopTen.current
    AnimatedContent(item, modifier, transitionSpec = { fadeIn(tween(G.normal)) togetherWith fadeOut(tween(G.fast)) }, contentKey = { it?.id }, label = "hero") { it ->
        if (it == null) return@AnimatedContent
        // Compact, so the first row sits well up the screen: logo, one line per fact, two lines of story at most.
        Column(Modifier.width(460.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            TitleArt(it, height = 72.dp)
            val rank = topTen[it.detailTarget]
            val callout = calloutOf(it)
            // The title in progress says so before any rank or award: that is why it leads the page.
            if (carryOn != null && it.id == carryOn) T("CARRY ON", Type.label, color = G.accent, weight = androidx.compose.ui.text.font.FontWeight.Bold)
            else if (rank != null || callout != null) Row(verticalAlignment = Alignment.CenterVertically) {
                if (rank != null) { TopTenMark(Modifier.offset(x = (-5).dp)); T("#$rank on your server today", Type.label, color = G.ink) }
                else if (callout != null) T(callout.short, Type.label, color = G.accent, weight = androidx.compose.ui.text.font.FontWeight.Bold)
            }
            MetaLine(it, ends = true)
            // One line of judgement: how well it fits you, two scores, what kind of story. The reasons wait on the title page.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                MatchLine(it, compact = true)
                if (showScores) RatingsStrip(it, max = 2)
                val kind = moodLine(it, max = 2)
                if (kind.isNotEmpty()) T(kind, Type.caption, color = G.inkDim, maxLines = 1, modifier = Modifier.weight(1f))
            }
            // A film not yet seen keeps its plot back when the profile asks: the tagline stands in.
            val text = if (plotHidden(app.aurora.tv.LocalGraph.current.settings.hideFilmPlots, it)) it.tagline else it.overview ?: it.tagline
            if (!text.isNullOrBlank()) T(text, Type.body, maxLines = if (remainingText(it) != null) 1 else 2)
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

/**
 * "94% match" and why: the title you watched that this one is most like,
 * and the traits you share. Shown once Aurora knows the profile's taste.
 */
@Composable
fun MatchLine(item: Item, full: Boolean = false, compact: Boolean = false) {
    val graph = app.aurora.tv.LocalGraph.current
    if (!graph.settings.showMatch || graph.store.profile?.isChild == true || graph.kids) return
    androidx.compose.runtime.LaunchedEffect(Unit) { if (graph.discoveryState.value == null) runCatching { graph.discovery() } }
    val d = graph.discoveryState.value ?: return
    val own = d.find(item) ?: return
    val match = d.taste.match(own) ?: return
    if (compact) { T("$match% match", Type.label, color = MATCH_GREEN, weight = androidx.compose.ui.text.font.FontWeight.Bold); return }
    val why = d.taste.reason(own)?.text()
    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        T("$match% match", Type.label, color = MATCH_GREEN, weight = androidx.compose.ui.text.font.FontWeight.Bold)
        if (why != null) { Gap(w = 10.dp); T(why, Type.caption, color = G.inkDim, maxLines = if (full) 2 else 1) }
    }
}

val MATCH_GREEN = Color(0xFF4CC66A)

/** Age advice from Common Sense Media or MDBList. Advice, never a certificate: the source is always named. */
fun advisoryText(item: Item): String? {
    val age = item.advisoryAge ?: return null
    return when (item.advisorySource?.lowercase()) {
        "commonsense", "common_sense", "csm" -> "Common Sense $age+"
        "mdblist" -> "Age $age+ (MDBList)"
        null, "" -> "Advised $age+"
        else -> "Advised $age+ (${item.advisorySource})"
    }
}


/** True when [item] is a film this profile has not started and the profile keeps such plots back. */
fun plotHidden(setting: Boolean, item: Item): Boolean = setting && !item.isSeries && !item.isEpisode && !item.played && item.progress == null
