package app.aurora.tv.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector3D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.tv.Graph
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.TitleArt
import app.aurora.tv.ui.nav.Lift
import app.aurora.tv.ui.nav.Navigator
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.screens.DetailsMemo
import app.aurora.tv.ui.theme.Aura
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.Motion
import coil3.SingletonImageLoader
import kotlinx.coroutines.delay

/*
 * How a film opens. The picture of the page Play was pressed on stays from the first frame, and the title's own
 * lettering goes from its place on that page to the middle, and from there to the corner of the player's bar.
 * It is one piece of lettering all the way: nothing fades out in one place to come back in another.
 */

/** The wide picture a title is known by: a series' own for its episodes, as on the title page. */
internal fun pictureOf(w: Item?): String? = w?.let { it.seriesBackdropUrl.takeIf { _ -> w.isEpisode } ?: it.backdropUrl ?: it.stillUrl }

/** The page Play was pressed on, as it stood: its picture, and where it showed the title's lettering. */
internal class OpenedFrom(val picture: String?, val name: Rect?) {
    companion object {
        fun now(nav: Navigator, w: Item?): OpenedFrom {
            val own = pictureOf(w)
            return when (val page = nav.stack.getOrNull(nav.stack.lastIndex - 1)) {
                // The title page scrolls: lettering which is half off the screen starts no journey.
                // A film started from a card on another title's page is not that page's own: its picture is.
                is Route.Details -> if (w != null && page.id != w.id && page.id != w.seriesId) OpenedFrom(own, null)
                else OpenedFrom(Lift.behind ?: own, Lift.landing?.takeIf { it.width > 0f && it.height > 0f && it.top > 0f })
                is Route.Main -> if (own != null && Lift.behind == own) OpenedFrom(own, Lift.billed?.takeIf { it.width > 0f && it.height > 0f }) else OpenedFrom(own, null)
                else -> OpenedFrom(own, null)
            }
        }
    }
}

/**
 * What the app knows of [id] before the server is asked, for the first frame. A title page holds its own title and the
 * episode it offers next. For any other episode started there, the series lends its name and its picture.
 */
internal fun knownNow(graph: Graph, nav: Navigator, id: String): Item? {
    knownTitle(graph, id)?.let { return it }
    val page = (nav.stack.getOrNull(nav.stack.lastIndex - 1) as? Route.Details)?.id ?: return null
    val held = DetailsMemo["$page|${graph.demo}|${graph.store.profile?.id}"] ?: return null
    held.second?.takeIf { it.id == id }?.let { return it }
    val series = held.first.takeIf { it.isSeries } ?: return null
    return Item(id, type = "episode", seriesId = series.id, seriesTitle = series.title, logoUrl = series.logoUrl, seriesBackdropUrl = series.backdropUrl)
}

/** The one colour the player draws with: the film's own, or white where none is known yet. The app's accent stays on the app's pages. */
internal fun filmLight(): Color = if (Aura.on && Aura.lit) Aura.color else G.onArt

internal enum class NameAt { Page, Centre, Bar }

/** The size of the lettering as it is drawn in its box of 480 by 104, in pixels. Known once the logo is here. */
internal class NameStage {
    var letters by mutableStateOf<Size?>(null)
    var logo by mutableStateOf(false)

    /** How much smaller the lettering stands in [w] by [h] than in its own box. */
    fun fit(w: Float, h: Float, d: Density): Float {
        val l = letters ?: return 1f
        if (logo) return minOf(w / l.width, h / l.height)
        // Type follows the sizes the title pages use: a short name on one line, a long one on two.
        val boxH = h / d.density
        val long = l.height > d.density * 80
        return minOf(if (long) (boxH / 2.2f).coerceIn(13f, 44f) / 44f else (boxH / 1.15f).coerceIn(14f, 72f) / 72f, w / l.width)
    }

    /** The top of the lettering while it stands in the middle, for the line above it. */
    fun centreTop(d: Density): Dp = with(d) { CENTRE_FOOT - ((letters?.height ?: CENTRE_H.toPx()) * fit(CENTRE_W.toPx(), CENTRE_H.toPx(), d)).toDp() }

    companion object {
        val CENTRE_FOOT = 306.dp
        val CENTRE_W = 420.dp
        val CENTRE_H = 96.dp
        val BOX_W = 480.dp
        val BOX_H = 104.dp
        val BAR_W = 260.dp
    }
}

private data class Spot(val x: Float, val foot: Float, val scale: Float)
private val SpotMove = TwoWayConverter<Spot, AnimationVector3D>({ AnimationVector3D(it.x, it.foot, it.scale * 1000f) }, { Spot(it.v1, it.v2, it.v3 / 1000f) })

/** The curtain's own times: the name waits for the page to be there, goes to the middle, and from there to the bar. */
internal const val NAME_HOLD_MS = 180
/** A film which is there this soon needs no curtain: the name goes straight from the page to the bar. */
internal const val NAME_STAY_MS = 420
private const val NAME_RISE_MS = 520
private const val NAME_HOME_MS = 600
/** How long a logo is waited for before the name comes in type. */
private const val NAME_WAIT_MS = 80L

/** Asks for the logo of [w] without showing it, and says when it is at hand. */
@Composable
private fun LogoFor(w: Item, onReady: () -> Unit) {
    val graph = LocalGraph.current
    val ctx = LocalContext.current
    TitleArt(w, NameStage.BOX_W, NameStage.BOX_H, Modifier.graphicsLayer { alpha = 0f })
    LaunchedEffect(w.logoUrl) {
        val address = graph.catalog.imageUrl(w.logoUrl) ?: return@LaunchedEffect
        val cache = SingletonImageLoader.get(ctx).memoryCache ?: return@LaunchedEffect
        while (cache.keys.none { it.key == "$address#ink" }) delay(200)
        onReady()
    }
}

/**
 * The film's name over the curtain and over the film. It is laid out once and only moved, so its light never changes
 * on the way. Out of sight it is put where it is wanted next. In sight it always travels.
 */
@Composable
internal fun StageName(w: Item, stage: NameStage, at: NameAt, seen: Boolean, from: Rect? = null, barDrop: Dp = 0.dp) {
    val hasLogo = !w.logoUrl.isNullOrBlank() && LocalGraph.current.features.titleArt
    // A film's name is never missing: a logo which is not at hand at once leaves the place to the name in type, and
    // comes the next time the name does. In sight one never turns into the other.
    var typed by remember(w.id, w.logoUrl) { mutableStateOf(false) }
    var ready by remember(w.id, w.logoUrl) { mutableStateOf(false) }
    if (hasLogo) LaunchedEffect(w.id, w.logoUrl, seen, ready) {
        if (!seen) { delay(G.normal.toLong()); if (ready) typed = false; return@LaunchedEffect }
        if (!ready) { delay(NAME_WAIT_MS); if (!ready) typed = true }
    }
    // While the type stands, the logo is fetched out of sight, at the size it will be drawn in.
    if (typed && !ready) LogoFor(w) { ready = true }
    val named = if (typed) w.copy(logoUrl = null) else w
    androidx.compose.runtime.key(typed) { NameOnStage(named, stage, at, seen, from, barDrop) { ready = true } }
}

@Composable
private fun NameOnStage(w: Item, stage: NameStage, at: NameAt, seen: Boolean, from: Rect?, barDrop: Dp, onLogo: () -> Unit) {
    val graph = LocalGraph.current
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val logo = w.logoUrl?.takeIf { it.isNotBlank() && graph.features.titleArt }
    val name = if (w.isEpisode) w.seriesTitle ?: w.title else w.title
    if (name.isBlank() && logo == null) return
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = constraints.maxWidth.toFloat()
        key(logo ?: name) {
            val resolved = remember { graph.catalog.imageUrl(logo) }
            LaunchedEffect(resolved) {
                stage.logo = resolved != null
                if (resolved == null) return@LaunchedEffect
                stage.letters = null
                val box = with(density) { Size(NameStage.BOX_W.toPx(), NameStage.BOX_H.toPx()) }
                val cache = SingletonImageLoader.get(ctx).memoryCache
                var tries = 0
                while (stage.letters == null) {
                    // The logo is kept under its address and the size it was cut for: the address alone finds it.
                    val img = cache?.keys?.firstOrNull { it.key == "$resolved#ink" }?.let { cache[it]?.image }
                    if (img != null && img.width > 0 && img.height > 0) { val f = minOf(box.width / img.width, box.height / img.height); stage.letters = Size(img.width * f, img.height * f); onLogo() }
                    else delay(if (tries++ < 100) 40 else 500)
                }
            }
            val shown = remember { Animatable(if (seen && from != null) 1f else 0f) }
            val move = remember { Animatable(Spot(0f, 0f, 1f), SpotMove) }
            var placed by remember { mutableStateOf(false) }
            val there by remember { derivedStateOf { shown.value > 0.01f } }
            val letters = stage.letters
            LaunchedEffect(at, letters, wide, barDrop, from) {
                val l = letters ?: return@LaunchedEffect
                fun px(d: Dp) = with(density) { d.toPx() }
                val to = when {
                    at == NameAt.Page && from != null -> Spot(from.left, from.bottom, stage.fit(maxOf(from.width, if (stage.logo) 0f else l.width), from.height, density))
                    at == NameAt.Bar -> Spot(px(G.contentX), px(G.safeTop + NAME_H + barDrop), stage.fit(px(NameStage.BAR_W), px(NAME_H), density).let { if (stage.logo) it else if (l.height > px(80.dp)) 20f / 44f else 28f / 72f })
                    else -> stage.fit(px(NameStage.CENTRE_W), px(NameStage.CENTRE_H), density).let { s -> Spot((wide - l.width * s) / 2f, px(NameStage.CENTRE_FOOT), s) }
                }
                if (!placed || !there || Motion.reduced) { move.snapTo(to); placed = true }
                else if (move.value != to) move.animateTo(to, tween(if (at == NameAt.Bar) NAME_HOME_MS else NAME_RISE_MS, easing = FastOutSlowInEasing))
            }
            LaunchedEffect(seen, placed) { if (placed) shown.animateTo(if (seen) 1f else 0f, tween(Motion.ms(if (seen) G.normal else G.fast))) }
            val lift = with(density) { 8.dp.toPx() }
            if (seen || there) TitleArt(w, NameStage.BOX_W, NameStage.BOX_H, Modifier
                .onSizeChanged { if (logo == null) stage.letters = Size(it.width.toFloat(), with(density) { (if (name.length > 18) 92.dp else 76.dp).toPx() }) }
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 1f)
                    val s = move.value
                    scaleX = s.scale; scaleY = s.scale
                    translationX = s.x; translationY = s.foot - size.height - if (at == NameAt.Bar) (1f - shown.value) * lift else 0f
                    alpha = if (placed) shown.value else 0f
                })
        }
    }
}
