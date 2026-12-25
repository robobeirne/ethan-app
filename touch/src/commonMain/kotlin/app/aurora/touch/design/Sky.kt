package app.aurora.touch.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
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

    /** The far curtain's colour: the same light, a third of the way round the wheel. */
    fun cousin(c: Color): Color {
        val (h, s, _) = c.hsv()
        return hsvColor((h + 96f) % 360f, s.coerceIn(0.45f, 0.75f), 1f)
    }
}

/**
 * The ground every page stands on: near-black, with the aurora along the top, as on the TV.
 * With [follow] it takes the colour of the artwork in view. [drift] lets it sway, for the
 * first-run screens. The Classic look draws the plain ground.
 */
@Composable
fun Sky(modifier: Modifier = Modifier.fillMaxSize(), follow: Boolean = false, drift: Boolean = false, strength: Float = 1f, stars: Boolean = drift, tint: Color? = null) {
    if (Look.kids) { KidsSky(modifier); return }
    if (Look.classic) { Canvas(modifier) { drawRect(G.ground) }; return }
    val lit = if (follow && Aura.on && Aura.lit) Aura.color else null
    val lead by animateColorAsState(lit ?: G.aurora, tween(900), label = "sky-lead")
    val back by animateColorAsState(tint ?: lit?.let(Aurora::cousin) ?: G.auroraFar, tween(900), label = "sky-back")
    val t = if (!drift) remember { mutableFloatStateOf(0f) }
    else rememberInfiniteTransition(label = "sky").animateFloat(-1f, 1f, infiniteRepeatable(tween(38_000, easing = LinearEasing), RepeatMode.Reverse), label = "sway")
    val dots = remember {
        val r = kotlin.random.Random(7)
        List(54) { floatArrayOf(r.nextFloat(), r.nextFloat() * 0.62f, 0.5f + r.nextFloat() * 1.1f, 0.18f + r.nextFloat() * 0.42f) }
    }
    Canvas(modifier.graphicsLayer()) {
        drawRect(Brush.verticalGradient(0f to Color(0xFF0B1424), 0.7f to G.ground, 1f to G.ground), size = size)
        if (stars) for (d in dots) drawCircle(Color.White.copy(alpha = d[3]), d[2] * density, Offset(d[0] * size.width, d[1] * size.height))
        val p = t.value
        // A phone stands tall: the curtains cover the top of the screen, not all of it.
        val h = min(size.height, size.width * 0.9f)
        curtain(Aurora.far, back, 0.30f * strength, shift = -0.045f * p, stretch = 1.12f, height = h)
        curtain(Aurora.near, lead, 0.42f * strength, shift = 0.035f * p, stretch = 1.10f, height = h)
    }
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

/** A page on the sky: the ground first, then [content]. */
@Composable
fun SkyBox(modifier: Modifier = Modifier, follow: Boolean = false, drift: Boolean = false, tint: Color? = null, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxSize()) { Sky(follow = follow, drift = drift, strength = if (drift) 1.35f else 1f, tint = tint); content() }
}

/** Kids mode's sky: a deep blue night with three soft lights far off. */
@Composable
private fun KidsSky(modifier: Modifier) = Canvas(modifier) {
    drawRect(Brush.verticalGradient(listOf(Color(0xFF2A1B7A), Color(0xFF1B2470), Color(0xFF0C2A55))))
    fun light(c: Color, x: Float, y: Float, r: Float) = drawCircle(Brush.radialGradient(listOf(c, Color.Transparent), Offset(x * size.width, y * size.height), r * size.minDimension), r * size.minDimension, Offset(x * size.width, y * size.height))
    light(Color(0x40FF6BD6), 0.9f, 0.02f, 0.8f)
    light(Color(0x3340E0D0), 0f, 0.6f, 0.75f)
    light(Color(0x26FFD23F), 0.7f, 0.95f, 0.6f)
}
