package app.aurora.tv.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.aurora.silo.look.Rooms
import app.aurora.silo.look.Scene

/**
 * What a look keeps on every page, in layers: a sign beside the page's name, what a full picture shows of the
 * room, and what stands before everything. Every layer is one picture drawn once: showing it is one copy a frame.
 */
object Room {
    /** True while the page shows its sign at full size: a child's Home before it scrolls. Anywhere else the sign is smaller. */
    var large by mutableStateOf(false)
    /** The arrow that moved focus last. Colour floods into a black and white picture from the side focus came from. */
    var went: Key? = null

    /** After eight in the evening, and in the small hours: the stars burn lower. */
    fun late(): Boolean = Today.time.hour.let { it >= 20 || it < 6 }

    /** The place the look in use stands for. The Sweet Shop is still the shop after closing time. */
    private val place: Scene get() = if (Look.now.id == "sweets-stage") Scene.Sweets else Look.now.scene

    /** Scenes whose sign is a friend that stays with a child on every page. */
    fun friends(scene: Scene) = scene == Scene.Night || scene == Scene.Sea || scene == Scene.Space || scene == Scene.Jungle || scene == Scene.Sweets

    /** One layer of the room, at its own place on the page unless [placed] is off. */
    @Composable
    fun Layer(key: String, modifier: Modifier = Modifier, placed: Boolean = true, fade: Pair<Float, Float>? = null, /** Drawn this much larger, out from the lower right corner of the page. */ large: Float = 1f, make: () -> Rooms.Sheet) {
        val density = LocalDensity.current.density
        val sheet = remember(key) { if (SceneArt.layer(key) == null) null else make() }
        var art by remember(key) { mutableStateOf(SceneArt.layer(key)) }
        var at by remember(key) { mutableStateOf(sheet) }
        LaunchedEffect(key) { if (art == null || at == null) { val s = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { make() }; art = SceneArt.paint(key, density * large, fade) { s }; at = s } }
        val s = at ?: return
        val a: ImageBitmap = art ?: return
        Canvas((if (placed) Modifier.offset((Rooms.W - (Rooms.W - s.left) * large).dp, (Rooms.H - (Rooms.H - s.top) * large).dp) else Modifier).wrapContentSize(Alignment.TopStart, unbounded = true).then(modifier).size(s.wide.dp * large, s.high.dp * large)) { drawImage(a) }
    }

    /** The moon, the fish, the rocket: beside the page's name, in full on a child's Home and at 60% anywhere else. */
    @Composable
    fun Sign(scene: Scene, late: Boolean = remember { late() }) {
        // The sea's small fish and the planet reach further in than the moon does, so they go smaller, clear of a page's own chips.
        val small = if (scene == Scene.Sea || scene == Scene.Space) 0.5f else 0.6f
        val k = animateFloatAsState(if (large) 1f else small, Motion.soft(), label = "sign")
        Box(Modifier.fillMaxSize().graphicsLayer { scaleX = k.value; scaleY = k.value; transformOrigin = TransformOrigin(1f, 0f) }) {
            Layer("sign:$scene:$late") { Rooms.sign(scene, late)!! }
        }
    }

    /**
     * What a main page keeps of the room between its big picture and the words on it: the picture runs into the page's own
     * ground, and light marks where. No figure stands on a film. [risen] says how far the page is from its top, 1 at the top
     * and 0 among the rows. A title's own page has none, and keeps nothing but the film.
     */
    @Composable
    fun Over(risen: (() -> Float)? = null) {
        val scene = place
        if (risen == null || scene != Scene.Velvet && scene != Scene.Horizon) return
        Layer("melt:$scene", fade = Rooms.MELT to Rooms.MELT + 130f) { Rooms.Sheet(0f, Rooms.MELT, Rooms.W, Rooms.H - Rooms.MELT, Rooms.melt(scene)!!) }
        if (scene == Scene.Velvet) { Hung(); return }
        Layer("skyline", Modifier.offset(y = SKY - 14.dp).graphicsLayer { alpha = risen() }, placed = false) { Rooms.skyline }
    }
    /** Where Neon's line of light runs on a main page: at the foot of the big picture. */
    private val SKY = 384.dp

    /** What stands along the foot of a child's place: a hill, the sand, the edge of a world. It stands on the ground, so every card passes before it. */
    @Composable
    fun Foot(scene: Scene) = Layer("front:$scene", large = 1.35f) { Rooms.front(scene)!! }

    /** Both curtains of the Picture House, behind the page's words and cards. The one on the side of the menu keeps clear of the icons and the name. */
    @Composable
    fun Hung() { Cloth(left = true, narrow = 0.40f) { 0f }; Cloth(left = false) { 0f } }

    /** One shoal swims in from the edge behind the rows, and stays. */
    @Composable
    fun Shoal() {
        val on = remember { androidx.compose.animation.core.Animatable(if (Motion.reduced) 0f else 1f) }
        LaunchedEffect(Unit) { on.animateTo(0f, tween(16_000, easing = androidx.compose.animation.core.LinearOutSlowInEasing)) }
        Layer("shoal", Modifier.graphicsLayer { translationX = 420.dp.toPx() * on.value; translationY = kotlin.math.sin(on.value * 14f) * 5.dp.toPx() * on.value }) { Rooms.shoal }
    }

    /** A side curtain. [open] is how far it has been drawn aside: 0 hangs, 1 is gone. */
    @Composable
    private fun Cloth(left: Boolean, narrow: Float = 1f, open: () -> Float) = Layer("cloth", Modifier.graphicsLayer {
        if (left) { transformOrigin = TransformOrigin(0f, 0f); scaleX = -narrow; translationX = -(Rooms.cloth.left * density) + size.width * narrow }
        translationX += (if (left) -1f else 1f) * size.width * open()
    }) { Rooms.cloth }

    /**
     * What stands before every page: the swag of Picture House and the awning of the Sweet Shop. It keeps to the margin
     * where no page puts words. On the way to a title's own page ([film]) the curtain is drawn aside. In a theatre with
     * the lights down Daylight's paper stays as the white edge of a print. It steps back while a panel is open.
     */
    @Composable
    fun Front(film: Boolean, shown: Boolean) {
        val clear = animateFloatAsState(if (shown) 1f else 0f, tween(Motion.ms(G.normal)), label = "front")
        val open = animateFloatAsState(if (film) 1f else 0f, tween(Motion.ms(600), easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "curtain")
        if (!shown && clear.value == 0f) return
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = clear.value }) {
            when (val scene = place) {
                Scene.Velvet -> { if (open.value > 0f && open.value < 1f) Cloth(left = false) { open.value }; Layer("swag") { Rooms.front(scene)!! } }
                else -> {}
            }
            when (Look.now.id) {
                "daylight-stage" -> PrintEdge()
                "sweets", "sweets-stage" -> Layer("awning") { Rooms.awning }
            }
        }
    }

    /** The white edge of a photograph, all round a page made of one: the light of the day stays in the room. */
    @Composable
    private fun PrintEdge() = Canvas(Modifier.fillMaxSize()) {
        val e = EDGE.toPx(); val r = 14.dp.toPx()
        val inner = RoundRect(Rect(e, e, size.width - e, size.height - e), CornerRadius(r))
        val p = Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(0f, 0f, size.width, size.height)); addRoundRect(inner) }
        drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFCF8EF), Color(0xFFEFE6D6))))
        drawPath(Path().apply { addRoundRect(inner) }, Color(0x40000000), style = Stroke(1.dp.toPx()))
    }
    private val EDGE = 8.dp
}
