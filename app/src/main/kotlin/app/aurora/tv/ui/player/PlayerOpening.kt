package app.aurora.tv.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector3D
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.tv.Graph
import app.aurora.tv.LocalGraph
import androidx.compose.ui.semantics.clearAndSetSemantics
import app.aurora.tv.ui.components.Lettering
import app.aurora.tv.ui.components.TitleArt
import app.aurora.tv.ui.nav.Lift
import app.aurora.tv.ui.nav.Navigator
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.screens.DetailsMemo
import app.aurora.tv.ui.theme.Aura
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.Motion
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlin.math.abs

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
internal fun knownNow(graph: Graph, nav: Navigator, id: String, /** Off for a title chosen inside the player: the page behind it tells of another. */ opened: Boolean = true): Item? {
    knownTitle(graph, id)?.let { return it }
    if (!opened) return null
    val page = (nav.stack.getOrNull(nav.stack.lastIndex - 1) as? Route.Details)?.id ?: return null
    val held = DetailsMemo["$page|${graph.demo}|${graph.store.profile?.id}"] ?: return null
    held.second?.takeIf { it.id == id }?.let { return it }
    val series = held.first.takeIf { it.isSeries } ?: return null
    return Item(id, type = "episode", seriesId = series.id, seriesTitle = series.title, logoUrl = series.logoUrl, seriesBackdropUrl = series.backdropUrl)
}

/**
 * The title the player names while it opens [id]: what the server said of it, what was read for it, or what a page already knew.
 * [early] counts only when it was read for this very film ([earlyFor]). With nothing known the curtain names nothing: a wrong name is worse.
 */
internal fun titledFor(id: String, watch: Item?, early: Item?, earlyFor: String, next: Item?, known: (String) -> Item?): Item? =
    watch?.takeIf { it.id == id } ?: early?.takeIf { earlyFor == id } ?: next?.takeIf { it.id == id } ?: if (earlyFor == id) null else known(id)

/** The one colour the player draws with: the film's own, or white where none is known yet. The app's accent stays on the app's pages. */
internal fun filmLight(): Color = if (Aura.on && Aura.lit) Aura.color else G.onArt

internal enum class NameAt { Page, Centre, Bar }

/** The size of the lettering as it is drawn in its box of 480 by 104, in pixels. Known once the logo is here. */
internal class NameStage {
    var letters by mutableStateOf<Size?>(null)
    var logo by mutableStateOf(false)
    /** The name stands in the middle: what is written round it there may come. */
    var centred by mutableStateOf(false)
    /** Where the name has come to rest. Null while it travels. */
    var rests by mutableStateOf<NameAt?>(null)

    /** How much smaller lettering of the size [l] stands in [w] by [h] than in its own box. */
    fun fit(w: Float, h: Float, d: Density, l: Size? = letters, drawn: Boolean = logo): Float {
        if (l == null) return 1f
        if (drawn) return minOf(w / l.width, h / l.height)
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

/**
 * The opening of a film in reverse: the lettering leaves the bar for its place on the page Play was pressed on, while the film dims to
 * the picture of that page. The page has to say where that place is, and to show this very title. If it does not, there is only the fade.
 */
@Composable
internal fun Homeward(h: Lift.Home, main: Boolean) {
    val stage = remember { NameStage() }
    var spot by remember { mutableStateOf<Rect?>(null) }
    var done by remember { mutableStateOf(false) }
    val ink = remember { Animatable(if (h.inBar) 1f else 0f) }
    val own = remember { pictureOf(h.title) }
    fun place(): Rect? = (if (main) Lift.billed?.takeIf { own != null && Lift.behind == own } else Lift.landing)?.takeIf { it.width > 0f && it.height > 0f && it.top > 0f }
    // From the first frame: the page's words never show before the title they belong to.
    androidx.compose.runtime.DisposableEffect(Unit) { Lift.homing = true; onDispose { Lift.homing = false } }
    LaunchedEffect(Unit) {
        // The page lays itself out under the film first: a place from before may not be its place now.
        repeat(2) { androidx.compose.runtime.withFrameNanos { } }
        val at = place()
        if (at == null) { Lift.homing = false; done = true; return@LaunchedEffect }
        Lift.aloft = true; spot = at
        ink.animateTo(1f, tween(Lift.SEAM_MS))
        kotlinx.coroutines.withTimeoutOrNull(1_200L) { androidx.compose.runtime.snapshotFlow { stage.rests }.first { it == NameAt.Page } }
        // The page's own lettering takes over in the same place.
        Lift.aloft = false; Lift.homing = false; done = true
    }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { Lift.aloft = false } }
    if (done) return
    // Laid out in the bar first, and sent from there: it needs one frame where it starts.
    var off by remember { mutableStateOf(false) }
    LaunchedEffect(spot != null, stage.letters != null) { if (spot != null && stage.letters != null) { androidx.compose.runtime.withFrameNanos { }; off = true; delay(LANDS_MS); Lift.homing = false } }
    if (spot != null) androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().graphicsLayer { alpha = ink.value }.clearAndSetSemantics { }) {
        StageName(h.title, stage, if (off) NameAt.Page else NameAt.Bar, seen = true, from = place() ?: spot, home = true)
    }
}

private data class Spot(val x: Float, val foot: Float, val scale: Float)
private val SpotMove = TwoWayConverter<Spot, AnimationVector3D>({ AnimationVector3D(it.x, it.foot, it.scale * 1000f) }, { Spot(it.v1, it.v2, it.v3 / 1000f) })

/** The curtain's own times: the name waits for the page to be there, goes to the middle, and from there to the bar. */
internal const val NAME_HOLD_MS = 180
/** By then the name on its way home is a hair from its place: the page's words may rise round it. Its spring takes as long again to come to rest. */
private const val LANDS_MS = 300L
/** A film which is there this soon needs no curtain: the name goes straight from the page to the bar. */
internal const val NAME_STAY_MS = 420
/** How long a logo which is not at hand is waited for before the name comes in type after all. */
private const val NAME_WAIT_MS = 4000L

/**
 * The film's name over the curtain and over the film. It is laid out once and only moved, so its light never changes
 * on the way. Out of sight it is put where it is wanted next. In sight it always travels.
 *
 * A film which has its own lettering is known by nothing else. The page Play was pressed on has drawn it already and
 * hands it over ([Lettering]), so it is there in the first frame. Type is for a film without a logo, or one whose logo
 * does not come: then it stays while it is in sight, and gives way the next time the name does.
 */
@Composable
internal fun StageName(w: Item, stage: NameStage, at: NameAt, seen: Boolean, from: Rect? = null, barDrop: Dp = 0.dp, home: Boolean = false) {
    val graph = LocalGraph.current
    val address = w.logoUrl?.takeIf { it.isNotBlank() && graph.features.titleArt }?.let { graph.catalog.imageUrl(it) }
    val held = address != null && Lettering.of(address) != null
    val lost = address != null && address in Lettering.lost
    var typed by remember(w.id) { mutableStateOf(false) }
    LaunchedEffect(w.id, address, seen, held, lost) {
        when {
            address == null -> if (seen) typed = true
            held -> if (typed && !seen) { delay(G.normal.toLong()); typed = false }
            lost -> typed = true
            seen && !typed -> { delay(NAME_WAIT_MS); typed = true }
        }
    }
    val type = typed || address == null
    // What is held may be the small copy from a card: the full one is fetched out of sight and takes its place, the same letters only finer.
    if (address != null) TitleArt(w, NameStage.BOX_W, NameStage.BOX_H, Modifier.graphicsLayer { alpha = 0f }.clearAndSetSemantics { })
    key(type) { NameOnStage(if (type) w.copy(logoUrl = null) else w, address.takeIf { !type }, stage, at, seen, from, barDrop, home) }
}

@Composable
private fun NameOnStage(w: Item, logo: String?, stage: NameStage, at: NameAt, seen: Boolean, from: Rect?, barDrop: Dp, home: Boolean) {
    val density = LocalDensity.current
    val name = if (w.isEpisode) w.seriesTitle ?: w.title else w.title
    if (name.isBlank() && logo == null) return
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = constraints.maxWidth.toFloat()
        key(logo ?: name) {
            var typeSize by remember { mutableStateOf<Size?>(null) }
            val drawn = logo?.let { Lettering.of(it) }
            val letters = if (logo == null) typeSize else drawn?.let { d ->
                with(density) { val f = minOf(NameStage.BOX_W.toPx() / d.width, NameStage.BOX_H.toPx() / d.height); Size(d.width * f, d.height * f) }
            }
            SideEffect { stage.logo = logo != null; stage.letters = letters }
            fun goal(l: Size): Spot {
                fun px(d: Dp) = with(density) { d.toPx() }
                fun fit(w: Float, h: Float) = stage.fit(w, h, density, l, logo != null)
                return when {
                    at == NameAt.Page && from != null -> Spot(from.left, from.bottom, fit(maxOf(from.width, if (logo != null) 0f else l.width), from.height))
                    at == NameAt.Bar -> Spot(px(G.contentX), px(G.safeTop + NAME_H + barDrop), fit(px(NameStage.BAR_W), px(NAME_H)).let { if (logo != null) it else if (l.height > px(80.dp)) 20f / 44f else 28f / 72f })
                    else -> fit(px(NameStage.CENTRE_W), px(NameStage.CENTRE_H)).let { s -> Spot((wide - l.width * s) / 2f, px(NameStage.CENTRE_FOOT), s) }
                }
            }
            // Lettering which came along from the page stands in its place from the first frame.
            val shown = remember { Animatable(if (seen && from != null) 1f else 0f) }
            val move = remember { Animatable(letters?.let(::goal) ?: Spot(0f, 0f, 1f), SpotMove) }
            var placed by remember { mutableStateOf(letters != null) }
            val there by remember { derivedStateOf { shown.value > 0.01f } }
            // The speed it had where it was turned back: the way bends there and never stops.
            val pace = remember { arrayOf(STILL) }
            LaunchedEffect(at, letters, wide, barDrop, from) {
                val l = letters ?: return@LaunchedEffect
                val to = goal(l)
                if (at != NameAt.Centre) stage.centred = false
                stage.rests = null
                val near = with(density) { 4.dp.toPx() }
                if (!placed || !there || Motion.reduced) { move.snapTo(to); placed = true }
                else if (move.value != to) move.animateTo(to, Motion.soft(), pace[0]) {
                    pace[0] = velocity
                    if (at == NameAt.Centre && abs(value.x - to.x) < near && abs(value.foot - to.foot) < near) stage.centred = true
                }
                pace[0] = STILL
                stage.centred = at == NameAt.Centre; stage.rests = at
            }
            LaunchedEffect(seen, placed) { if (placed) shown.animateTo(if (seen) 1f else 0f, tween(Motion.ms(if (seen) G.normal else G.fast))) }
            val lift = with(density) { 8.dp.toPx() }
            if (seen || there) {
                val moved = Modifier.graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 1f)
                    val s = move.value
                    scaleX = s.scale; scaleY = s.scale
                    translationX = s.x; translationY = s.foot - size.height - if (at == NameAt.Bar) (1f - shown.value) * lift else 0f
                    // On its way home it is drawn above both pages, and here no longer.
                    alpha = if (placed && (home || !Lift.aloft)) shown.value else 0f
                }
                if (logo != null) Lettering.Drawn(logo, name, Modifier.size(NameStage.BOX_W, NameStage.BOX_H).then(moved))
                else TitleArt(w, NameStage.BOX_W, NameStage.BOX_H, Modifier.onSizeChanged { typeSize = Size(it.width.toFloat(), with(density) { (if (name.length > 18) 92.dp else 76.dp).toPx() }) }.then(moved))
            }
        }
    }
}
private val STILL = Spot(0f, 0f, 0f)
