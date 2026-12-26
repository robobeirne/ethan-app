package app.aurora.touch.design

import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.graphics.lerp
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.layout
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.aurora.silo.look.Scene
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** An ARGB bitmap from packed pixels: the one drawing step each platform does its own way. */
expect fun bitmapOf(pixels: IntArray, width: Int, height: Int): ImageBitmap

/**
 * The aurora of the TV app, as two curtains of light. Each is drawn once, small, as a white
 * shape whose transparency carries the light, then stretched over the screen and dyed.
 */
object Aurora {
    const val W = 384
    const val H = 216

    val near: ImageBitmap by lazy { curtain(seed = 3, hem = 0.30f, sway = 0.085f, waves = 1.15f, reach = 0.40f) }
    val far: ImageBitmap by lazy { curtain(seed = 11, hem = 0.19f, sway = 0.06f, waves = 1.9f, reach = 0.30f) }

    private fun wander(x: Float, seed: Int): Float {
        val a = sin(2 * PI.toFloat() * (x * 1.7f + seed * 0.37f))
        val b = sin(2 * PI.toFloat() * (x * 4.3f + seed * 0.91f))
        val c = sin(2 * PI.toFloat() * (x * 9.1f + seed * 0.13f))
        return (0.5f + 0.27f * a + 0.15f * b + 0.08f * c).coerceIn(0f, 1f)
    }

    internal fun light(seed: Int, hem: Float, sway: Float, waves: Float, reach: Float): FloatArray {
        val out = FloatArray(W * H)
        for (x in 0 until W) {
            val fx = x / (W - 1f)
            val edge = (hem + sway * sin(2 * PI.toFloat() * (fx * waves + seed * 0.21f)) + 0.03f * sin(2 * PI.toFloat() * (fx * 3.1f + seed))) * H
            val tall = reach * H * (0.55f + 0.75f * wander(fx, seed))
            val ray = wander(fx * 13f + 0.2f, seed + 5).let { it * it * (3f - 2f * it) }
            val strength = (0.3f + 0.7f * wander(fx * 0.8f + 0.4f, seed + 9)) * (0.22f + 0.78f * ray)
            val side = min(1f, min(fx, 1f - fx) / 0.12f)
            for (y in 0 until H) {
                val above = edge - y
                val v = when {
                    above >= 0f -> { val t = (above / tall).coerceIn(0f, 1f); (1f - t) * (1f - t) }
                    else -> { val t = (-above / (0.045f * H)).coerceIn(0f, 1f); (1f - t) * (1f - t) * (1f - t) }
                }
                out[y * W + x] = v * strength * side
            }
        }
        return blur(blur(out, 1), 1)
    }

    private fun blur(src: FloatArray, r: Int): FloatArray {
        val tmp = FloatArray(src.size); val out = FloatArray(src.size)
        for (y in 0 until H) for (x in 0 until W) {
            var s = 0f; var n = 0
            for (k in max(0, x - r)..min(W - 1, x + r)) { s += src[y * W + k]; n++ }
            tmp[y * W + x] = s / n
        }
        for (y in 0 until H) for (x in 0 until W) {
            var s = 0f; var n = 0
            for (k in max(0, y - r)..min(H - 1, y + r)) { s += tmp[k * W + x]; n++ }
            out[y * W + x] = s / n
        }
        return out
    }

    private fun curtain(seed: Int, hem: Float, sway: Float, waves: Float, reach: Float): ImageBitmap {
        val light = light(seed, hem, sway, waves, reach)
        val px = IntArray(W * H) { i -> ((light[i].coerceIn(0f, 1f) * 255f).toInt() shl 24) or 0xFFFFFF }
        return bitmapOf(px, W, H)
    }

    /**
     * The two curtains below a film's own picture: its own hue, and the same a step to the side and deeper. Nothing beside it on
     * the wheel stands there: violet under a red film would be another film's light.
     */
    fun own(c: Color): Pair<Color, Color> {
        val (h, s, _) = c.hsv()
        return hsvColor(h, s.coerceIn(0.20f, 0.62f), 0.96f) to hsvColor((h + (if (h in 30f..200f) 14f else 346f)) % 360f, (s * 1.1f).coerceIn(0.24f, 0.70f), 0.80f)
    }
}

/**
 * The ground every page stands on: near-black, with the aurora along the top, as on the TV.
 * With [follow] it takes the colour of the artwork in view: the green goes down as the film's own light
 * comes up. [drift] lets it sway, for the first-run screens; with [breathes] it does so slowly behind a page
 * that rests. Another look paints its own scene here, or none.
 */
@Composable
fun Sky(modifier: Modifier = Modifier.fillMaxSize(), follow: Boolean = false, drift: Boolean = false, strength: Float = 1f, stars: Boolean = drift, tint: Color? = null, look: Palette = G, breathes: (() -> Boolean)? = null) {
    if (look.scene == Scene.Plain) { if (look.worn == Worn.Stage && look.spec.id != Look.now.spec.id) EveningLight(look, modifier) else Canvas(modifier) { drawRect(look.ground) }; return }
    // Aurora's rows keep the moving light alone, in the colour of the film in view. Its pages without a film stand before the picture, with the same light over it.
    val photo = look.scene != Scene.Aurora || !follow
    // Behind a film the picture is a trace and no more: a curtain or a car that shines through a film's lake is neither of the two.
    if (photo) PictureGround(look, modifier, if (drift) 0f else if (follow) 0.92f else when (look.scene) { Scene.Sweets -> 0.80f; Scene.Blinds -> 0.56f; Scene.Aurora -> 0.50f; Scene.Night, Scene.Sea, Scene.Space, Scene.Jungle -> 0.72f; else -> 0.40f })
    if (look.scene != Scene.Aurora) return
    val lit = if (follow && Aura.on && Aura.lit) Aura.color else null
    val room = remember(lit) { lit?.let(Aurora::own) }
    val front by animateColorAsState(room?.first ?: Lights.green, tween(1_100), label = "sky-front")
    val back by animateColorAsState(tint ?: room?.second ?: Lights.far, tween(1_100), label = "sky-back")
    val still = LocalStill.current
    val t = if (drift && !still) rememberInfiniteTransition(label = "sky").animateFloat(-1f, 1f, infiniteRepeatable(tween(38_000, easing = LinearEasing), RepeatMode.Reverse), label = "sway")
    else if (breathes != null && !still) rememberBreath(breathes)
    else remember { mutableFloatStateOf(0f) }
    val dots = remember {
        val r = kotlin.random.Random(7)
        List(54) { floatArrayOf(r.nextFloat(), r.nextFloat() * 0.62f, 0.5f + r.nextFloat() * 1.1f, 0.18f + r.nextFloat() * 0.42f) }
    }
    @Suppress("NAME_SHADOWING") val strength = if (photo) strength * 0.5f else strength
    Canvas(modifier.graphicsLayer()) {
        if (!photo) drawRect(Brush.verticalGradient(0f to lerp(Color(0xFF0B1424), front, 0.05f), 0.7f to look.ground, 1f to look.ground), size = size)
        if (stars && !photo) for (d in dots) drawCircle(Color.White.copy(alpha = d[3]), d[2] * density, Offset(d[0] * size.width, d[1] * size.height))
        val p = t.value
        // A phone stands tall: the curtains cover the top of the screen, not all of it.
        val h = min(size.height, size.width * 0.9f)
        curtain(Aurora.far, back, (0.32f - 0.04f * p) * strength, shift = -0.045f * p, stretch = 1.12f, height = h)
        curtain(Aurora.near, front, (0.42f + 0.05f * p) * strength, shift = 0.035f * p, stretch = 1.10f, height = h)
    }
}

/**
 * The end of a curtain below a big picture, where the picture has gone and the page is dark: the film's own light, falling on out of
 * it. The look's green and violet wait for the pages without a picture, and until the film's colour is known nothing is lit. Nothing in
 * any other look. It hangs below the picture and never on it, and it is quieter at the left, where the words stand.
 */
@Composable
internal fun AuroraFall(modifier: Modifier) {
    if (G.scene != Scene.Aurora || G.worn == Worn.Art) return
    val lit = if (Aura.on && Aura.lit) Aura.color else null
    val own = remember(lit) { lit?.let(Aurora::own) }
    val near by animateColorAsState(own?.first ?: Color.Transparent, tween(1_100), label = "fall-near")
    val far by animateColorAsState(own?.second ?: Color.Transparent, tween(1_100), label = "fall-far")
    Canvas(modifier.graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }) {
        curtain(Aurora.far, far.copy(alpha = 1f), 0.24f * far.alpha, shift = 0.05f, stretch = 1.2f, height = size.height)
        curtain(Aurora.near, near.copy(alpha = 1f), 0.22f * near.alpha, shift = -0.04f, stretch = 1.3f, height = size.height)
        // It comes up out of the picture's end without a line.
        drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.22f to Color.Black), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
        drawRect(Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.55f), 0.6f to Color.Black), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
    }
}

/** How far the curtains have swung, -1 to 1 and back in a minute and a half, for as long as [rests] says the page does. It draws only when there is a step to see. */
@Composable
private fun rememberBreath(rests: () -> Boolean): androidx.compose.runtime.State<Float> {
    val at = remember { mutableFloatStateOf(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        var turn = 0f; var last = 0L
        while (true) withInfiniteAnimationFrameNanos { now ->
            if (last != 0L && rests()) turn += ((now - last) / 1_000_000f).coerceAtMost(100f) / 90_000f
            last = now
            val v = sin(2 * PI.toFloat() * turn)
            if (kotlin.math.abs(v - at.floatValue) > 0.004f) at.floatValue = v
        }
    }
    return at
}

private fun DrawScope.curtain(mask: ImageBitmap, color: Color, alpha: Float, shift: Float, stretch: Float, height: Float) {
    val w = size.width * stretch
    val x = (size.width - w) / 2f + shift * size.width
    drawImage(
        mask, IntOffset.Zero, IntSize(mask.width, mask.height),
        IntOffset(x.toInt(), 0), IntSize(w.toInt(), height.toInt()),
        alpha = alpha, colorFilter = ColorFilter.tint(color), filterQuality = FilterQuality.Low,
    )
}

/** How far the rail lies over the page: the sky runs on under it. */
val LocalRail = staticCompositionLocalOf { 0 }

/** As wide as the window: what a page lies on reaches under the rail beside it. */
internal fun Modifier.underRail(rail: Int): Modifier = if (rail == 0) this else layout { m, c ->
    val more = rail.dp.roundToPx()
    // In a list there is no end to the height: the picture says its own.
    val p = m.measure(c.copy(minWidth = c.maxWidth + more, maxWidth = c.maxWidth + more))
    layout(c.maxWidth, p.height) { p.place(-more, 0) }
}

/** A page on the sky: the ground first, then [content]. */
/** How far a child's bedroom has darkened at [hour] of the day: not at all until six, then a little more each hour until ten, and so until morning. */
internal fun evening(hour: Int): Float = when (hour) { in 6..17 -> 0f; in 18..21 -> 0.12f * (hour - 17); else -> 0.52f }

/**
 * Over a painted scene the phone's floating bar has no shade of its own, for that would cover the scene. What a page holds is
 * gone where the bar begins instead, so nothing is cut by its edge or shows round its ends.
 */
@Composable
private fun Modifier.overBar(): Modifier {
    if (!G.busy) return this
    val under = with(androidx.compose.ui.platform.LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
    if (app.aurora.touch.LocalFoot.current.dp - under < BAR_LEAST) return this
    return graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val foot = size.height - under.toPx()
        val gone = 72.dp
        drawRect(Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = foot - (gone + 14.dp).toPx(), endY = foot - gone.toPx()), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
    }
}

/** A page whose foot is less than this has no bar over it. */
private val BAR_LEAST = 60.dp

@Composable
fun SkyBox(modifier: Modifier = Modifier, follow: Boolean = false, drift: Boolean = false, tint: Color? = null, breathes: (() -> Boolean)? = null, /** A big picture lies over the curtains: they are out, or they would shine through where it melts. */ covered: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    val land = LocalLanding.current
    val rail = LocalRail.current
    Box(modifier.fillMaxSize()) {
        // While a picture flies here it crosses the ground below this page, which wears the same sky.
        Box(Modifier.fillMaxSize().underRail(rail).graphicsLayer { alpha = if (land?.aloft?.invoke() == true) 0f else 1f }) {
            Sky(follow = follow, drift = drift, strength = if (covered) 0f else if (drift) 1.35f else 1f, tint = tint, breathes = breathes)
            // The bedroom's lamp goes down as the evening goes on. The moon stays lit: the dark gathers under it.
            if (G.scene == Scene.Night) evening(app.aurora.touch.library.hourNow()).let { if (it > 0f) { val dark = Color(0xFF05030F); Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to dark.copy(alpha = it * 0.16f), 0.26f to dark.copy(alpha = it * 0.24f), 0.55f to dark.copy(alpha = it)))) } }
        }
        Box(Modifier.fillMaxSize().overBar(), content = content)
    }
}
