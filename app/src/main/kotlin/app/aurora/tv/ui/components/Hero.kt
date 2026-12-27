package app.aurora.tv.ui.components

import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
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
import app.aurora.tv.ui.theme.Look
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.positionInRoot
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
fun Backdrop(url: String?, modifier: Modifier = Modifier, foot: Float = 0.45f, /** A title page, which says itself where its frame ends: see [TitleFoot]. */ title: Boolean = false, frame: (() -> Dp)? = null, /** The lettering which stands on it, so its light can be calmed just there. Empty while nothing is known. */ logo: String? = null, /** Words stand along the top of the page at its right: a print hangs under them. */ under: Boolean = false) {
    val bleed = Look.now.framed && (title || frame != null)
    // The page behind a card shows the same picture: opening the title moves only its lettering.
    app.aurora.tv.ui.nav.Lift.behind = if (bleed) null else url
    // A framed look ends the picture at one clean edge, under the page's words and buttons. Any other fills the screen with it.
    // Only a page which says where its lettering stands can have the light behind it calmed.
    @Suppress("NAME_SHADOWING") val logo = if (title || frame != null) logo else ""
    if (bleed && Look.now.print) Print(url, frame, under)
    else if (bleed) Bleed(frame ?: { TitleFoot.at }, whole = frame == null) { BackdropArt(url, Modifier, 1f, page = title, logo) } else BackdropArt(url, modifier, foot, page = title, logo, rows = frame != null)
    // The room round it, in light and in what hangs before it: never a line.
    app.aurora.tv.ui.theme.Room.Over(rows = frame != null, bare = url == null)
}

/** How wide a story runs over a picture: its last word stands where the shade beside it is still deep. */
val STORY = 440.dp

/** How low the big picture of a main page ends among the rows, and how much lower at the top of the page, in dp. */
private val ROWS_FOOT = 234.dp
private const val BILL_RISE = 113f

/** Where words along the top of a page may start: clear too of the swag or the awning, in a look that hangs one. */
fun topWords(): Dp = G.safeTop + 8.dp

/** Where a picture on paper starts: a little left of the page's words, and clear of the side rail with its badge. */
val FRAME_X = 62.dp

@Composable
private fun BackdropArt(url: String?, modifier: Modifier, foot: Float, page: Boolean, logo: String?, /** Rows of cards stand on its foot: the picture is gone before the first of them. */ rows: Boolean = false) {
    var mood by remember { mutableStateOf(G.artShade) }
    // While a page opens nothing but its picture changes: the shade has its colour from the first frame it is seen in.
    val tint = animateColorAsState(mood, if (app.aurora.tv.ui.nav.Lift.moving) androidx.compose.animation.core.snap() else tween(700), label = "mood")
    // The artwork owns this page: its own ground, so the sky behind never shows a seam at the art's edge.
    Box(modifier.fillMaxSize().background(G.artShade)) {
        Crossfade(url, Modifier.fillMaxSize(), tween(G.slow), label = "backdrop") { u ->
            Art(u, Modifier.fillMaxSize(), alignment = Alignment.TopCenter, placeholder = Color.Transparent, onColor = { mood = it; app.aurora.tv.ui.theme.Aura.take(it) })
            Calm(u, page, logo)
        }
        // One pass for each side. The shade carries a little of the picture's own colour, so the dark belongs to it.
        // The colour is read as the shade is drawn: read while the page was built, it built the page again on every frame of its change.
        val child = Look.now.spec in app.aurora.silo.look.Looks.children
        Box(Modifier.fillMaxSize().drawBehind {
            val shade = androidx.compose.ui.graphics.lerp(G.artShade, tint.value, 0.16f)
            // A child's film keeps its colours: the dark stands under the words and lets go sooner.
            drawRect(if (child) Brush.horizontalGradient(0f to shade.copy(alpha = 0.86f), 0.28f to shade.copy(alpha = 0.72f), 0.44f to shade.copy(alpha = 0.54f), 0.55f to shade.copy(alpha = 0.26f), 0.66f to Color.Transparent)
                else Brush.horizontalGradient(0f to shade.copy(alpha = 0.93f), 0.28f to shade.copy(alpha = 0.80f), 0.46f to shade.copy(alpha = 0.66f), 0.57f to shade.copy(alpha = 0.52f), 0.68f to shade.copy(alpha = 0.22f), 0.84f to Color.Transparent))
            drawRect(if (rows) Brush.verticalGradient(0f to shade.copy(alpha = if (child) 0.08f else 0.22f), 0.16f to Color.Transparent, 0.45f to shade.copy(alpha = if (child) 0f else 0.06f), 0.62f to shade.copy(alpha = if (child) 0.36f else 0.52f), 0.74f to shade.copy(alpha = 0.92f), 0.80f to shade, 1f to shade)
                else Brush.verticalGradient(0f to shade.copy(alpha = if (child) 0.08f else 0.22f), 0.16f to Color.Transparent, (if (foot < 1f) foot else 0.6f) to shade.copy(alpha = if (child) 0f else 0.06f), (if (foot < 1f) 0.80f else 1f) to shade.copy(alpha = if (foot < 1f) (if (child) 0.68f else 0.86f) else 0.5f), 1f to shade.copy(alpha = if (foot < 1f) 0.97f else 0.5f)))
        })
    }
}

/** Where a picture has its brightest thing under a page's lettering, that spot is held back: a moon behind the words is still a moon, and the words keep their edge. */
@Composable
private fun Calm(url: String?, page: Boolean, logo: String?) {
    if (logo?.isEmpty() == true) return
    val graph = app.aurora.tv.LocalGraph.current; val ctx = androidx.compose.ui.platform.LocalContext.current
    val resolved = remember(url) { graph.catalog.imageUrl(url) } ?: return
    val spot by androidx.compose.runtime.produceState(LIGHTS[resolved], resolved) { if (value == null) value = artLight(ctx, resolved)?.also { LIGHTS[resolved] = it } }
    val s = spot?.takeIf { it.veil > 0f } ?: return
    val dark = G.artShade
    val drawn = remember(logo) { graph.catalog.imageUrl(logo) }
    // A framed picture starts further in: the words are measured on the screen, the light on the picture.
    val from = remember { floatArrayOf(0f, 0f) }
    Box(Modifier.fillMaxSize().onGloballyPositioned { it.positionInRoot().let { o -> from[0] = o.x; from[1] = o.y } }.drawWithCache {
        // The picture is as wide as its frame and hangs from the top: its own shape says how high a spot in it stands.
        val c = androidx.compose.ui.geometry.Offset(s.x * size.width, s.y * size.width * 9f / 16f)
        // Wide and soft: the light round it goes down with it, so no dark ring is seen.
        val brush = Brush.radialGradient(0f to dark.copy(alpha = s.veil), 0.3f to dark.copy(alpha = s.veil * 0.82f), 0.6f to dark.copy(alpha = s.veil * 0.36f), 0.82f to dark.copy(alpha = s.veil * 0.1f), 1f to dark.copy(alpha = 0f), center = c, radius = (s.wide + 0.18f) * size.width)
        val disc = s.wide * size.width * 0.5f
        onDrawBehind {
            // Beside the lettering it is the picture's, and shines.
            val words = (if (page) app.aurora.tv.ui.nav.Lift.landing else app.aurora.tv.ui.nav.Lift.billed) ?: return@onDrawBehind
            val x = c.x + from[0]; val y = c.y + from[1]
            // A logo rarely fills the box it is given.
            val right = drawn?.let { Lettering.of(it) }?.let { words.left + minOf(words.width, it.width * minOf(words.width / it.width, words.height / it.height)) } ?: words.right
            if (x - disc < right && y + disc > words.top && y - disc < words.bottom) drawRect(brush)
        }
    })
}
private val LIGHTS = java.util.concurrent.ConcurrentHashMap<String, ArtLight>()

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
        facts.forEach { T(it, Type.meta, color = billDim(), maxLines = 1) }
        if (score && !item.isEpisode && best != null && !graph.kids && graph.settings.showScores) Row {
            T(best.display.ifBlank { best.score.toInt().toString() }, Type.label, color = billInk())
            T(" " + when (best.source) { "imdb" -> "IMDb"; "rt_critic" -> "Tomatometer"; "tmdb" -> "TMDB"; else -> best.name.ifBlank { best.source } }, Type.meta, color = billDim())
        }
        if (watched) Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.check, 16.dp, G.accent); Gap(w = 4.dp); T("Watched", Type.meta, color = billInk()) }
    }
}

/** "1h 25m left, ends 21:39" for a title in progress: the time left stands out, the clock follows. */
@Composable
fun LeftLine(item: Item, modifier: Modifier = Modifier) {
    val left = remainingText(item) ?: return
    val ends = remainingEnds(item)?.removePrefix(left).orEmpty()
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (item.isEpisode) { T(listOfNotNull(item.episodeLabel, item.title).joinToString("  "), Type.meta, Modifier.weight(1f, fill = false), color = billDim(), maxLines = 1); Gap(w = 12.dp) }
        T(left, Type.label, color = billInk()); T(ends, Type.meta, color = billDim())
    }
}

/** Year, age rating, length and picture badges: the line under every title. */
@Composable
fun MetaLine(item: Item, modifier: Modifier = Modifier, audio: Boolean = true, ends: Boolean = false, version: app.aurora.silo.Version? = null) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (item.isEpisode) {
            item.episodeLabel?.let { T(it, Type.meta, color = inkHere()) }
            T(item.title, Type.meta, color = inkHere(), maxLines = 1)
        } else {
            (item.year ?: item.releaseDate?.take(4)?.toIntOrNull() ?: item.firstAirDate?.take(4)?.toIntOrNull())?.let { T("$it", Type.meta, color = inkDimHere()) }
            item.contentRating?.let { Badge(it) }
            if (app.aurora.tv.LocalGraph.current.features.showAdvisoryAge) advisoryText(item)?.let { T(it, Type.meta, color = inkDimHere()) }
            val len = when {
                item.isSeries && item.seasonCount != null -> if (item.seasonCount == 1) "1 Season" else "${item.seasonCount} Seasons"
                else -> runtimeText(item.totalSeconds)
            }
            if (len.isNotEmpty()) T(len, Type.meta, color = inkDimHere())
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
        if (ends) endsText(item)?.let { T(it, Type.meta, color = if (LocalOnArt.current) G.onArtDim else G.muted, maxLines = 1) }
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
fun TitleArt(item: Item, maxWidth: Dp = 320.dp, height: Dp = 96.dp, modifier: Modifier = Modifier, centered: Boolean = false,
             /** On the page itself, with no picture behind: on bright paper the name is then set in ink, since a logo is drawn for the dark. */ plain: Boolean = false) {
    // Silo's Show title art: off sets every title in type instead of its logo.
    val logo = item.logoUrl?.takeIf { app.aurora.tv.LocalGraph.current.features.titleArt }
    // On bright paper the same lettering stands in ink: a name keeps its own letters on every page.
    val inked = (plain || LocalPaper.current) && Look.now.spec.light
    val name = if (item.isEpisode) item.seriesTitle ?: item.title else item.title
    if (logo != null) {
        Art(logo, modifier.width(maxWidth).height(height).semantics { contentDescription = name }, ink = true, scale = ContentScale.Fit, alignment = if (centered) Alignment.BottomCenter else Alignment.BottomStart, placeholder = Color.Transparent, tint = if (inked) G.ink else null)
    } else {
        Box(modifier.widthIn(max = maxWidth + 120.dp).height(height), contentAlignment = if (centered) Alignment.BottomCenter else Alignment.BottomStart) {
            // Sized to the box: a short name fills one line, a long one gets two lines that both fit.
            val oneLine = (height.value / 1.15f).coerceIn(14f, 72f)
            val twoLines = (height.value / 2.2f).coerceIn(13f, 44f)
            val long = name.length > 18
            val size = if (long) twoLines else oneLine
            T(name, Type.display.copy(fontSize = size.sp, lineHeight = (size * 1.05f).sp), color = if (plain) G.ink else billInk(), maxLines = if (long) 2 else 1, shadow = !inked, align = if (centered) androidx.compose.ui.text.style.TextAlign.Center else null)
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
        Column(Modifier.width(if (LocalPaper.current) STORY else 500.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TitleArt(it, maxWidth = 440.dp, height = 88.dp, modifier = Modifier.onGloballyPositioned { at -> app.aurora.tv.ui.nav.Lift.billed = at.boundsInRoot() }
                .graphicsLayer { alpha = if (app.aurora.tv.ui.nav.Lift.aloft) 0f else 1f })
            // The lettering is on its way to another place and crosses these words: they are gone before it sets off, and come back once it has landed.
            val clear = androidx.compose.animation.core.animateFloatAsState(if (app.aurora.tv.ui.nav.Lift.aloft) 0f else 1f, tween(if (app.aurora.tv.ui.nav.Lift.aloft) app.aurora.tv.ui.nav.Lift.CLEAR_MS else G.fast), label = "clear")
            Column(Modifier.graphicsLayer { alpha = clear.value }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val rank = topTen[it.detailTarget]
            val full = app.aurora.tv.LocalGraph.current.settings.fullFacts
            if (!full) {
                if (it.progress != null && remainingText(it) != null) { LeftLine(it); extra(it); return@Column }
                FactLine(it, score = showScores)
            } else {
                val callout = calloutOf(it)
                // The title in progress says so before any rank or award: that is why it leads the page.
                if (carryOn != null && it.id == carryOn) T("Carry on", Type.label, color = G.accent)
                else if (rank != null) T("#$rank on your server today", Type.label, color = billInk())
                else if (callout != null) T(callout.short, Type.label, color = G.accent)
                MetaLine(it, ends = true)
                // One line of judgement: how well it fits you, two scores, what kind of story. The reasons wait on the title page.
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    MatchLine(it, compact = true)
                    if (showScores) RatingsStrip(it, max = 2)
                    val kind = moodLine(it, max = 2)
                    if (kind.isNotEmpty()) T(kind, Type.caption, color = billDim(), maxLines = 1, modifier = Modifier.weight(1f))
                }
                if (it.progress != null) LeftLine(it)
            }
            // A film not yet seen keeps its plot back when the profile asks: the tagline stands in.
            val text = if (plotHidden(app.aurora.tv.LocalGraph.current.settings.hideFilmPlots, it)) it.tagline else it.overview ?: it.tagline
            if (!text.isNullOrBlank()) T(text, Type.body, Modifier.widthIn(max = STORY), color = billInk().copy(alpha = 0.9f), maxLines = 2)
            extra(it)
            }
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
