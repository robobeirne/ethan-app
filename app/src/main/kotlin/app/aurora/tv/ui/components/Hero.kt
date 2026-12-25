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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import app.aurora.tv.ui.theme.Look
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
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
 * The picture behind Home and a title page: the whole screen, dark on the left where the words stand and
 * at the foot where the rows begin. [foot] is how far down the picture stays clear.
 */
@Composable
fun Backdrop(url: String?, modifier: Modifier = Modifier, foot: Float = 0.45f, frame: (() -> Dp)? = null) {
    // A bright look lets the picture run off the top and the right, and melt into the paper.
    // The page behind a card shows the same picture: opening the title moves only its lettering.
    app.aurora.tv.ui.nav.Lift.behind = if (frame != null && Look.now.spec.framed) null else url
    if (frame != null && Look.now.spec.bleed) return Bleed(frame, Look.now.spec.bleedTop.dp) { BackdropArt(url, Modifier, 1f) }
    // Some looks hang the picture on the page in a frame, as high as [frame] says. The page's own ground stays round it.
    if (frame != null && Look.now.spec.framed) {
        Box(modifier.fillMaxSize()) {
            val look = Look.now
            val shape = RoundedCornerShape(G.rPanel)
            val line = look.spec.frameLine.map { Color(it) }
            Box(Modifier.padding(start = FRAME_X, top = look.spec.frameTop.dp, end = look.spec.frameEnd.dp).fillMaxWidth().layout { m, c ->
                // Every frame ends on the same line, however far its look keeps it from the top.
                val h = (frame() + 22.dp - look.spec.frameTop.dp).roundToPx()
                val p = m.measure(c.copy(minHeight = h, maxHeight = h)); layout(p.width, h) { p.place(0, 0) }
            }.clip(shape).then(if (line.size > 1) Modifier.border(2.dp, Brush.linearGradient(line), shape) else Modifier)) { BackdropArt(url, Modifier, 1f) }
        }
        return
    }
    BackdropArt(url, modifier, foot)
}

/** Where words along the top of a page may start: clear of the picture's frame, in a look that hangs one. */
fun topWords(): Dp = Look.now.spec.let { s ->
    val edge = if (s.bleed) s.bleedTop else if (s.framed) s.frameTop else 0
    maxOf(G.safeTop + 2.dp, if (edge == 0) 0.dp else (edge + 14).dp)
}

/** Where a framed picture starts: a little left of the page's words. */
val FRAME_X = 68.dp

@Composable
private fun BackdropArt(url: String?, modifier: Modifier, foot: Float) {
    var mood by remember { mutableStateOf(G.artShade) }
    val tint by animateColorAsState(mood, tween(700), label = "mood")
    // The artwork owns this page: its own ground, so the sky behind never shows a seam at the art's edge.
    Box(modifier.fillMaxSize().background(G.artShade)) {
        Crossfade(url, Modifier.fillMaxSize(), tween(G.slow), label = "backdrop") { u ->
            Art(u, Modifier.fillMaxSize(), alignment = Alignment.TopCenter, placeholder = Color.Transparent, onColor = { mood = it; app.aurora.tv.ui.theme.Aura.take(it) })
        }
        // One pass for each side. The shade carries a little of the picture's own colour, so the dark belongs to it.
        val shade = androidx.compose.ui.graphics.lerp(G.artShade, tint, 0.16f)
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to shade.copy(alpha = 0.93f), 0.28f to shade.copy(alpha = 0.72f), 0.52f to shade.copy(alpha = 0.28f), 0.74f to Color.Transparent)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to shade.copy(alpha = 0.22f), 0.16f to Color.Transparent, (if (foot < 1f) foot else 0.6f) to shade.copy(alpha = 0.06f), (if (foot < 1f) 0.80f else 1f) to shade.copy(alpha = if (foot < 1f) 0.86f else 0.5f), 1f to shade.copy(alpha = if (foot < 1f) 0.97f else 0.5f))))
        if (Look.now.scene == app.aurora.silo.look.Scene.Blinds) BlindShadow()
    }
}

/** The shadow of a venetian blind across the bright side of a picture: the Noir look's own light. */
@Composable
private fun BlindShadow() = androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
    val slat = 17.dp.toPx(); val thick = slat * 0.42f; val from = size.width * 0.46f; val rise = size.width * 0.07f
    val ink = Brush.horizontalGradient(0f to Color.Transparent, 0.45f to Color(0x33000000), 1f to Color(0x47000000), startX = from, endX = size.width)
    val p = androidx.compose.ui.graphics.Path()
    var y = -rise
    while (y < size.height * 0.62f) { p.moveTo(from, y + rise); p.lineTo(size.width, y); p.lineTo(size.width, y + thick); p.lineTo(from, y + rise + thick); p.close(); y += slat }
    clipRect { drawPath(p, ink) }
}

/** One line of facts, in one voice: year, length, rating, 4K, and one score. The rest waits under Details. */
@Composable
fun FactLine(item: Item, modifier: Modifier = Modifier, score: Boolean = true, watched: Boolean = false) {
    val graph = app.aurora.tv.LocalGraph.current
    val year = (item.year ?: item.releaseDate?.take(4)?.toIntOrNull() ?: item.firstAirDate?.take(4)?.toIntOrNull())?.toString()
    val length = if (item.isSeries && item.seasonCount != null) (if (item.seasonCount == 1) "1 season" else "${item.seasonCount} seasons") else runtimeText(item.totalSeconds).takeIf { it.isNotEmpty() }
    val facts = if (item.isEpisode) listOfNotNull(item.episodeLabel, item.title) else listOfNotNull(year, length, item.contentRating,
        advisoryText(item)?.takeIf { graph.features.showAdvisoryAge }, qualityBadge(item)?.takeIf { it == "4K" })
    val best = item.allRatings.firstOrNull { it.source == "imdb" } ?: item.allRatings.firstOrNull { it.source == "rt_critic" } ?: item.allRatings.firstOrNull()
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        facts.forEach { T(it, Type.meta, color = G.onArtDim, maxLines = 1) }
        if (score && !item.isEpisode && best != null && !graph.kids && graph.settings.showScores) Row {
            T(best.display.ifBlank { best.score.toInt().toString() }, Type.label, color = G.onArt)
            T(" " + when (best.source) { "imdb" -> "IMDb"; "rt_critic" -> "Tomatometer"; "tmdb" -> "TMDB"; else -> best.name.ifBlank { best.source } }, Type.meta, color = G.onArtDim)
        }
        if (watched) Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.check, 16.dp, G.accent); Gap(w = 4.dp); T("Watched", Type.meta, color = G.onArt) }
    }
}

/** "1h 25m left, ends 21:39" for a title in progress: the time left stands out, the clock follows. */
@Composable
fun LeftLine(item: Item, modifier: Modifier = Modifier) {
    val left = remainingText(item) ?: return
    val ends = remainingEnds(item)?.removePrefix(left).orEmpty()
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (item.isEpisode) { T(listOfNotNull(item.episodeLabel, item.title).joinToString("  "), Type.meta, Modifier.weight(1f, fill = false), color = G.onArtDim, maxLines = 1); Gap(w = 12.dp) }
        T(left, Type.label, color = G.onArt); T(ends, Type.meta, color = G.onArtDim)
    }
}

/** Year, age rating, length and picture badges: the line under every title. */
@Composable
fun MetaLine(item: Item, modifier: Modifier = Modifier, audio: Boolean = true, ends: Boolean = false, version: app.aurora.silo.Version? = null) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
fun TitleArt(item: Item, maxWidth: Dp = 320.dp, height: Dp = 96.dp, modifier: Modifier = Modifier, centered: Boolean = false) {
    // Silo's Show title art: off sets every title in type instead of its logo.
    val logo = item.logoUrl?.takeIf { app.aurora.tv.LocalGraph.current.features.titleArt }
    val name = if (item.isEpisode) item.seriesTitle ?: item.title else item.title
    if (logo != null) {
        Art(logo, modifier.width(maxWidth).height(height).semantics { contentDescription = name }, ink = true, scale = ContentScale.Fit, alignment = if (centered) Alignment.BottomCenter else Alignment.BottomStart, placeholder = Color.Transparent)
    } else {
        Box(modifier.widthIn(max = maxWidth + 120.dp).height(height), contentAlignment = if (centered) Alignment.BottomCenter else Alignment.BottomStart) {
            // Sized to the box: a short name fills one line, a long one gets two lines that both fit.
            val oneLine = (height.value / 1.15f).coerceIn(14f, 72f)
            val twoLines = (height.value / 2.2f).coerceIn(13f, 44f)
            val long = name.length > 18
            val size = if (long) twoLines else oneLine
            T(name, Type.display.copy(fontSize = size.sp, lineHeight = (size * 1.05f).sp), color = G.onArt, maxLines = if (long) 2 else 1, shadow = true, align = if (centered) androidx.compose.ui.text.style.TextAlign.Center else null)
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
    AnimatedContent(item, modifier, transitionSpec = { (fadeIn(tween(G.normal)) + androidx.compose.animation.slideInVertically(app.aurora.tv.ui.theme.Motion.soft()) { h -> h / 24 }) togetherWith fadeOut(tween(G.fast)) }, contentKey = { it?.id }, label = "hero") { it ->
        if (it == null) return@AnimatedContent
        // Compact, so the first row sits well up the screen: logo, one line per fact, two lines of story at most.
        Column(Modifier.width(500.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TitleArt(it, maxWidth = 440.dp, height = 88.dp, modifier = Modifier.onGloballyPositioned { at -> app.aurora.tv.ui.nav.Lift.billed = at.boundsInRoot() }
                .graphicsLayer { alpha = if (app.aurora.tv.ui.nav.Lift.aloft) 0f else 1f })
            val rank = topTen[it.detailTarget]
            val full = app.aurora.tv.LocalGraph.current.settings.fullFacts
            if (!full) {
                if (it.progress != null && remainingText(it) != null) { LeftLine(it); extra(it); return@Column }
                FactLine(it, score = showScores)
            } else {
                val callout = calloutOf(it)
                // The title in progress says so before any rank or award: that is why it leads the page.
                if (carryOn != null && it.id == carryOn) T("Carry on", Type.label, color = G.accent)
                else if (rank != null) T("#$rank on your server today", Type.label, color = G.onArt)
                else if (callout != null) T(callout.short, Type.label, color = G.accent)
                MetaLine(it, ends = true)
                // One line of judgement: how well it fits you, two scores, what kind of story. The reasons wait on the title page.
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    MatchLine(it, compact = true)
                    if (showScores) RatingsStrip(it, max = 2)
                    val kind = moodLine(it, max = 2)
                    if (kind.isNotEmpty()) T(kind, Type.caption, color = G.onArtDim, maxLines = 1, modifier = Modifier.weight(1f))
                }
                if (it.progress != null) LeftLine(it)
            }
            // A film not yet seen keeps its plot back when the profile asks: the tagline stands in.
            val text = if (plotHidden(app.aurora.tv.LocalGraph.current.settings.hideFilmPlots, it)) it.tagline else it.overview ?: it.tagline
            if (!text.isNullOrBlank()) T(text, Type.body, color = G.onArt.copy(alpha = 0.9f), maxLines = 2)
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
        if (why != null) { Gap(w = 12.dp); T(why, Type.caption, color = G.inkDim, maxLines = if (full) 2 else 1) }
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
