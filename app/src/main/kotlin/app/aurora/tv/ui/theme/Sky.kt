package app.aurora.tv.ui.theme

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The aurora, as two curtains of light. Each is drawn once, small, as a white shape whose
 * transparency carries the light, then stretched over the screen and dyed. One picture drawn
 * per curtain per frame costs a stick next to nothing, where sixty gradients would not.
 */
object Aurora {
    const val W = 384
    const val H = 216

    /** The near curtain: wide, low, bright along its lower hem. */
    val near: ImageBitmap by lazy { curtain(seed = 3, hem = 0.30f, sway = 0.085f, waves = 1.15f, reach = 0.40f) }
    /** The far curtain: higher, fainter, out of step with the near one. */
    val far: ImageBitmap by lazy { curtain(seed = 11, hem = 0.19f, sway = 0.06f, waves = 1.9f, reach = 0.30f) }

    /** Draws both ahead of the first page, off the main thread. */
    fun warm() { runCatching { near; far } }

    /** A smooth wander between 0 and 1 along [x], the same every run. */
    private fun wander(x: Float, seed: Int): Float {
        val a = sin(2 * PI.toFloat() * (x * 1.7f + seed * 0.37f))
        val b = sin(2 * PI.toFloat() * (x * 4.3f + seed * 0.91f))
        val c = sin(2 * PI.toFloat() * (x * 9.1f + seed * 0.13f))
        return (0.5f + 0.27f * a + 0.15f * b + 0.08f * c).coerceIn(0f, 1f)
    }

    /**
     * One curtain's light, as transparency. Light gathers along a waving hem at [hem] of the
     * height, falls away fast below it and slowly above, and breaks into rays of uneven strength.
     */
    internal fun light(seed: Int, hem: Float, sway: Float, waves: Float, reach: Float): FloatArray {
        val out = FloatArray(W * H)
        for (x in 0 until W) {
            val fx = x / (W - 1f)
            val edge = (hem + sway * sin(2 * PI.toFloat() * (fx * waves + seed * 0.21f)) + 0.03f * sin(2 * PI.toFloat() * (fx * 3.1f + seed))) * H
            val tall = reach * H * (0.55f + 0.75f * wander(fx, seed))
            // Rays: fine stripes of uneven strength, the thing that makes a glow read as an aurora.
            val ray = wander(fx * 13f + 0.2f, seed + 5).let { it * it * (3f - 2f * it) }
            val strength = (0.3f + 0.7f * wander(fx * 0.8f + 0.4f, seed + 9)) * (0.22f + 0.78f * ray)
            // The curtain thins out towards both sides of the screen.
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
        return Bitmap.createBitmap(px, W, H, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    /** A second colour for the far curtain: the same light, a short step round the wheel, so the two always belong together. */
    fun cousin(c: Color): Color {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(android.graphics.Color.argb(255, (c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt()), hsv)
        hsv[0] = (hsv[0] + 38f) % 360f; hsv[1] = hsv[1].coerceIn(0.45f, 0.75f); hsv[2] = 1f
        return Color(android.graphics.Color.HSVToColor(hsv))
    }
}

/**
 * The ground every page stands on: near-black, with the aurora along the top. At rest it wears
 * the app's own green and violet. With [follow] it takes the colour of the artwork in focus,
 * the way the halo round a poster does. [drift] lets it sway, for pages where nothing else
 * moves: the first-run screens. [tint] colours the far curtain alone and leaves the near one in
 * the app's green: the profile in focus on the picker. Another look paints its own scene here, or none.
 */
@Composable
fun Sky(modifier: Modifier = Modifier.fillMaxSize(), follow: Boolean = false, drift: Boolean = false, strength: Float = 1f, stars: Boolean = drift, tint: Color? = null, look: Palette = Look.now) {
    // Where the sky is the picture it stands whole, and there it also stands outside the app: the page a phone gets has no navigator to ask.
    val clear = if (drift) 1f else Room.clear()
    when (look.scene) {
        app.aurora.silo.look.Scene.Aurora -> {}
        app.aurora.silo.look.Scene.Plain -> { Plain(modifier, follow, look); return }
        else -> { SceneGround(look, modifier, clear); return }
    }
    // Pages with no film on them stand before the picture: snow, still water, and the same light moving over them.
    val photo = look === Look.now && clear > 0.5f
    if (photo) SceneGround(look, modifier, clear)
    // A sky that does not follow never reads the colour, so a change of colour leaves it alone.
    val lit = if (follow && Aura.on && Aura.lit) Aura.color else null
    val lead by animateColorAsState(lit ?: G.aurora, tween(Motion.ms(900)), label = "sky-lead")
    val back by animateColorAsState(tint ?: lit?.let(Aurora::cousin) ?: G.auroraFar, tween(Motion.ms(900)), label = "sky-back")
    val t = if (!drift || Motion.reduced) remember { mutableFloatStateOf(0f) }
    else rememberInfiniteTransition(label = "sky").animateFloat(-1f, 1f, infiniteRepeatable(tween(38_000, easing = LinearEasing), RepeatMode.Reverse), label = "sway")
    val dots = remember {
        val r = kotlin.random.Random(7)
        List(54) { floatArrayOf(r.nextFloat(), r.nextFloat() * 0.62f, 0.5f + r.nextFloat() * 1.1f, 0.18f + r.nextFloat() * 0.42f) }
    }
    // Each main page has its own stretch of the sky, and a page opened from it looks the other way.
    // Where the sky is the picture it leans nowhere, and there it also stands outside the app: the page a phone gets has no navigator.
    val nav = if (drift) null else app.aurora.tv.ui.nav.LocalNav.current
    // Which way is settled as the page is built. The page beneath one that opens stands still, and is not drawn again for a sway nobody sees.
    val deep = remember { (nav?.stack?.size ?: 0) % 2 == 0 }
    val lean by androidx.compose.animation.core.animateFloatAsState(if (look !== Look.now || nav == null) 0f else LEAN[nav.tab.ordinal % LEAN.size] * (if (deep) -1f else 1f), tween(Motion.ms(1400)), label = "sky-lean")
    // At rest the light still wanders, less than a point at a time and four times a second: too slow to see it move, and cheap.
    var beat by remember { mutableFloatStateOf(0f) }
    if (!drift && !Motion.reduced) androidx.compose.runtime.LaunchedEffect(Unit) { while (beat < WANDER_S * 4) { kotlinx.coroutines.delay(250); if (!app.aurora.tv.ui.nav.Lift.moving) beat += 0.25f } }
    // A layer of its own: while the sky changes colour, the page over it is not drawn again.
    Canvas(modifier.graphicsLayer()) {
        // The ground, with a deep blue lift at the top that keeps the black from reading as a switched-off
        // screen, and at the foot a breath of the light that falls on it. One fill of the screen for all three.
        val lift = Color(0xFF0B1424); val fallen = androidx.compose.ui.graphics.lerp(look.ground, lead, 0.055f * strength.coerceAtMost(1f))
        if (!photo) drawRect(Brush.verticalGradient(0f to lift, 0.55f to androidx.compose.ui.graphics.lerp(look.ground, fallen, 0.2f), 1f to fallen), size = size)
        if (stars && !photo) for (d in dots) drawCircle(Color.White.copy(alpha = d[3]), d[2] * density, Offset(d[0] * size.width, d[1] * size.height))
        val glow = if (photo) 0.55f * strength else strength
        val p = if (drift) t.value else sin(2 * PI.toFloat() * beat / WANDER_S)
        curtain(Aurora.far, back, 0.30f * glow, shift = -0.045f * p - lean * 0.6f, stretch = 1.12f + 0.28f * abs(lean) / 0.2f)
        curtain(Aurora.near, lead, 0.42f * glow, shift = 0.035f * p + lean, stretch = 1.10f + 0.34f * abs(lean) / 0.2f)
    }
}

/** How far the curtain stands to the side on each main page, as a share of its width. */
private val LEAN = floatArrayOf(-0.17f, 0.12f, -0.12f, 0.17f, 0f, -0.18f, 0.06f, 0.18f, -0.09f)
/** One slow wander there and back, in seconds. After four of them the sky rests. */
private const val WANDER_S = 120f

/** The ground of a look without a scene: its own flat colour, and with [follow] a wash of the film's along the top. */
@Composable
private fun Plain(modifier: Modifier, follow: Boolean, look: Palette) {
    val wash by animateColorAsState(if (follow && Aura.on && Aura.lit) Aura.color else look.ground, tween(Motion.ms(900)), label = "wash")
    Canvas(modifier.graphicsLayer()) {
        val top = androidx.compose.ui.graphics.lerp(look.ground, wash, 0.16f)
        drawRect(Brush.verticalGradient(0f to top, 0.5f to look.ground, 1f to look.ground))
        // A dark room with the screen off: a little light from high on the right, and nothing else.
        if (look.spec.scope) drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.085f), Color.White.copy(alpha = 0.03f), Color.Transparent), Offset(size.width * 0.82f, -size.height * 0.12f), size.width * 0.72f))
    }
}

/** The foot of the aurora's curtain along the top edge of a page that is all film: it lights the edge, and the film goes on under it. */
@Composable
internal fun Crown() {
    // It is the film's own light up there, never a green of ours laid over a red desert. Until the film has given its colour there is none.
    if (!Aura.on || !Aura.lit) return
    val light = animateColorAsState(Aura.color, tween(Motion.ms(900)), label = "crown")
    Canvas(Modifier.fillMaxWidth().height(CROWN).graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }) {
        val near = androidx.compose.ui.graphics.lerp(light.value, Color.White, 0.30f); val far = androidx.compose.ui.graphics.lerp(light.value, Color.White, 0.12f)
        val whole = 540.dp.toPx()
        for ((mask, c, a) in listOf(Triple(Aurora.far, far, 0.34f), Triple(Aurora.near, near, 0.46f))) drawImage(mask, IntOffset.Zero, IntSize(mask.width, mask.height),
            IntOffset((size.width * 0.10f).toInt(), 0), IntSize((size.width * 1.1f).toInt(), whole.toInt()), alpha = a, colorFilter = ColorFilter.tint(c), filterQuality = FilterQuality.Low)
        drawRect(Brush.verticalGradient(0f to Color.Black, 0.35f to Color.Black.copy(alpha = 0.55f), 1f to Color.Transparent), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
        drawRect(Brush.horizontalGradient(0.30f to Color.Transparent, 0.62f to Color.Black), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
    }
}
private val CROWN = 128.dp

private fun DrawScope.curtain(mask: ImageBitmap, color: Color, alpha: Float, shift: Float, stretch: Float) {
    val w = size.width * stretch
    val x = (size.width - w) / 2f + shift * size.width
    drawImage(
        mask, IntOffset.Zero, IntSize(mask.width, mask.height),
        IntOffset(x.toInt(), 0), IntSize(w.toInt(), size.height.toInt()),
        alpha = alpha, colorFilter = ColorFilter.tint(color), filterQuality = FilterQuality.Low,
    )
}

/** A page on the sky: the ground first, then [content]. */
@Composable
fun SkyBox(modifier: Modifier = Modifier, follow: Boolean = false, drift: Boolean = false, tint: Color? = null, content: @Composable BoxScope.() -> Unit) {
    // Pages where the sky is the picture (first run, the profile picker) get more of it.
    Box(modifier.fillMaxSize()) { Sky(follow = follow, drift = drift, strength = if (drift) 1.35f else 1f, tint = tint); content() }
}
