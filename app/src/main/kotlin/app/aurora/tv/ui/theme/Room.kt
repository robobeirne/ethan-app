package app.aurora.tv.ui.theme

import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.wrapContentHeight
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
import androidx.compose.ui.draw.drawWithContent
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
    /** True while a child stands on the last row of Home, with half a page free under it: the friend of the place comes down there. */
    var low by mutableStateOf(false)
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
    fun Layer(key: String, modifier: Modifier = Modifier, placed: Boolean = true, fade: Pair<Float, Float>? = null, side: Pair<Float, Float>? = null, /** Drawn this much larger, out from the lower right corner of the page. */ large: Float = 1f, /** Painted this much finer than it is laid out, for a layer that is drawn larger. */ crisp: Float = 1f, make: () -> Rooms.Sheet) {
        val density = LocalDensity.current.density
        val sheet = remember(key) { if (SceneArt.layer(key) == null) null else make() }
        var art by remember(key) { mutableStateOf(SceneArt.layer(key)) }
        var at by remember(key) { mutableStateOf(sheet) }
        LaunchedEffect(key) { if (art == null || at == null) { val s = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { make() }; art = SceneArt.paint(key, density * large * crisp, fade, side) { s }; at = s } }
        val s = at ?: return
        val a: ImageBitmap = art ?: return
        Canvas((if (placed) Modifier.offset((Rooms.W - (Rooms.W - s.left) * large).dp, (Rooms.H - (Rooms.H - s.top) * large).dp) else Modifier).wrapContentSize(Alignment.TopStart, unbounded = true).then(modifier).size(s.wide.dp * large, s.high.dp * large)) { if (crisp == 1f) drawImage(a) else drawImage(a, dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()), filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium) }
    }

    /** The moon, the fish, the rocket: beside the page's name, the picture of a child's Home and at 60% anywhere else. */
    @Composable
    fun Sign(scene: Scene, late: Boolean = remember { late() }) {
        // The sea's small fish and the planet reach further in than the moon does, so they go smaller, clear of a page's own chips.
        val small = if (scene == Scene.Sea || scene == Scene.Space) 0.5f else 0.6f
        val k = animateFloatAsState(if (large) HOME else small, Motion.soft(), label = "sign")
        // On My List the page's own buttons stand up there: the friend leaves them the corner.
        if (buttonsAbove()) return
        // The doughnut hangs from the awning by its strings, and stays there.
        val down = animateFloatAsState(if (low && scene != Scene.Sweets) 1f else 0f, Motion.soft(), label = "sign-low")
        Box(Modifier.fillMaxSize().graphicsLayer { val z = k.value + (1.1f - k.value) * down.value; scaleX = z
            // The sign hangs with the same bit of awning on either side: its two ribbons end level.
            if (scene == Scene.Sweets) translationX = (4.8f - 13.6f * (z - 0.6f) / 0.8f).dp.toPx()
            scaleY = z; translationY = (if (scene == Scene.Jungle) 248.dp else LOWER).toPx() * down.value; transformOrigin = TransformOrigin(1f, 0f)
            compositingStrategy = if (down.value > 0f) androidx.compose.ui.graphics.CompositingStrategy.Offscreen else androidx.compose.ui.graphics.CompositingStrategy.Auto }.drawWithContent { drawContent(); if (down.value > 0f && scene != Scene.Jungle) loose() }) {
            if (scene != Scene.Jungle) Layer("sign:$scene:$late", crisp = HOME) { Rooms.sign(scene, late)!! }
            else {
                // The branch grows from the edge it hangs on: up there from under the ceiling, down here whole.
                Layer("sign:$scene:$late", Modifier.graphicsLayer { alpha = 1f - down.value }, crisp = HOME) { Rooms.sign(scene, late)!! }
                if (low) Layer("perch", Modifier.graphicsLayer { alpha = down.value }) { Rooms.perch }
            }
        }
    }

    @Composable
    private fun buttonsAbove(): Boolean = app.aurora.tv.ui.nav.LocalNav.current.let { it.tab == app.aurora.tv.ui.nav.Tab.MyList && it.stack.size < 2 }
    private val LOWER = 288.dp
    /** Away from the page's top edge the friend's light has no edge of its own: it comes up out of nothing. */
    private fun androidx.compose.ui.graphics.drawscope.DrawScope.loose() = drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, endY = 26.dp.toPx()), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
    /** At the top of a child's Home the friend is the picture of the page, and stands there larger than its own measure. */
    private const val HOME = 1.4f

    /** Beside the words of an empty page in a child's place: its friend, in full, where no button stands. */
    @Composable
    fun Company() {
        val scene = place; val late = remember { late() }
        if (!friends(scene) || scene == Scene.Sweets || !buttonsAbove()) return
        Box(Modifier.fillMaxSize().graphicsLayer { scaleX = 1.2f; scaleY = 1.2f; translationY = 84.dp.toPx(); transformOrigin = TransformOrigin(1f, 0f); compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent { drawContent(); if (scene != Scene.Jungle) loose() }) { if (scene == Scene.Jungle) Layer("perch") { Rooms.perch } else Layer("sign:$scene:$late", crisp = HOME) { Rooms.sign(scene, late)!! } }
    }

    /**
     * What a main page keeps of the room between its big picture and the words on it: the picture runs into the page's own
     * ground, and light marks where. No figure stands on a film. [risen] says how far the page is from its top, 1 at the top
     * and 0 among the rows. A title's own page has none, and keeps nothing but the film. The aurora shows only where the page is
     * [bare] of a picture: over a photograph its bands read as a fault. A child's page keeps the foot of its world, under the cards.
     */
    @Composable
    fun Over(risen: (() -> Float)? = null, bare: Boolean = false) {
        val scene = place
        if (risen != null && scene == Scene.Aurora) { if (bare) Crown(); return }
        if (risen != null && friends(scene) && !Look.now.framed) { Foot(scene); return }
        if (risen == null || scene != Scene.Velvet && scene != Scene.Horizon) return
        Layer("melt:$scene", fade = Rooms.MELT to Rooms.MELT + 130f) { Rooms.Sheet(0f, Rooms.MELT, Rooms.W, Rooms.H - Rooms.MELT, Rooms.melt(scene)!!) }
        if (scene == Scene.Velvet) { Hung(); return }
        // The road begins where the picture ends, in the empty space over the first row. It is gone as the page goes down among the rows.
        Layer("skyline", Modifier.graphicsLayer { translationY = 40.dp.toPx() * (1f - risen()); alpha = (risen() * 2f - 1f).coerceIn(0f, 1f) }, fade = Rooms.SKYLINE - 130f to Rooms.SKYLINE - 40f, side = Rooms.W * 0.30f to Rooms.W * 0.72f) { Rooms.skyline }
    }

    /**
     * The one quiet piece of its place a film's own page keeps, at an edge: the curtains drawn aside to a hem, the road of Neon,
     * a child's hill or sand low on the right. It fades before the words and stands
     * behind every card. [folded] is 0 with the page at its top and 1 among its rows.
     */
    @Composable
    fun Edge(folded: () -> Float) {
        val scene = place
        if (scene == Scene.Velvet) { Cloth(left = true, narrow = 0.24f) { 0f }; return }
        // No figure of a child's place stands on the film: the picture is the film's alone, and the place is in the ground under it.
        // Neon's road runs under the tabs, in the empty band over the first row, and only on the right of them. It goes as the page folds.
        if (scene == Scene.Horizon) { Layer("skyline", Modifier.graphicsLayer { translationY = (UNDER_TABS - Rooms.SKYLINE).dp.toPx(); alpha = (1f - 2f * folded()).coerceIn(0f, 1f) }, fade = Rooms.SKYLINE - 130f to Rooms.SKYLINE - 40f, side = Rooms.W * 0.30f to Rooms.W * 0.72f) { Rooms.skyline }; return }
        if (Rooms.edge(scene) == null) return
        // Its ground lies on the foot of the screen, where ground is, and every card passes before it.
        Layer("edge:$scene", if (scene == Scene.Space || scene == Scene.Sea) Modifier.graphicsLayer { translationY = 14.dp.toPx() } else Modifier, side = 0.40f * Rooms.W to 0.76f * Rooms.W) { Rooms.edge(scene)!! }
    }
    private const val UNDER_TABS = 440f

    /** What stands along the foot of a child's place: a hill, the sand, the edge of a world. It stands on the ground, so every card passes before it. */
    @Composable
    fun Foot(scene: Scene) = Layer("front:$scene", /* The world's bright edge passes well under the lock of the menu. */ large = if (scene == Scene.Space) 1f else 1.35f) { Rooms.front(scene)!! }

    /** The curtain of the Picture House on the side of the menu, behind the page's words: it keeps clear of the icons and the name. The other one hangs before the cards, in [Front]. */
    @Composable
    fun Hung() = Cloth(left = true, narrow = 0.31f) { 0f }

    /** Neon's sun stands on its road where a page holds words and no cards. */
    @Composable
    fun Sunset() {
        val nav = app.aurora.tv.ui.nav.LocalNav.current
        // A page of long help keeps its words higher than the sun: there the sun stands lower.
        val low = nav.current !is app.aurora.tv.ui.nav.Route.Main
        if (sunny(nav.current, nav.tab)) Layer("sunset", if (low) Modifier.graphicsLayer { translationY = LOW_SUN.toPx() } else Modifier, side = Rooms.SUNSIDE to Rooms.SUNRISE) { Rooms.sunset }
    }
    private val LOW_SUN = 56.dp
    internal fun sunny(route: app.aurora.tv.ui.nav.Route, tab: app.aurora.tv.ui.nav.Tab): Boolean = when (route) {
        is app.aurora.tv.ui.nav.Route.Main -> tab == app.aurora.tv.ui.nav.Tab.Settings
        is app.aurora.tv.ui.nav.Route.SettingsPage, app.aurora.tv.ui.nav.Route.HomeRows, app.aurora.tv.ui.nav.Route.Reports, app.aurora.tv.ui.nav.Route.Quiz, app.aurora.tv.ui.nav.Route.Inbox, app.aurora.tv.ui.nav.Route.Connect -> true
        else -> false
    }

    /** One shoal swims in from the edge behind the rows, and stays. */
    @Composable
    fun Shoal() {
        val on = remember { androidx.compose.animation.core.Animatable(if (Motion.reduced) 0f else 1f) }
        LaunchedEffect(Unit) { on.animateTo(0f, tween(16_000, easing = androidx.compose.animation.core.LinearOutSlowInEasing)) }
        Layer("shoal", Modifier.graphicsLayer { translationX = 420.dp.toPx() * on.value; translationY = kotlin.math.sin(on.value * 14f) * 5.dp.toPx() * on.value }) { Rooms.shoal }
    }

    /** A side curtain. [open] is how far it has been drawn aside: 0 hangs, 1 is gone. */
    @Composable
    private fun Cloth(left: Boolean, narrow: Float, open: () -> Float) = Cloth(left, { narrow }, open)
    @Composable
    private fun Cloth(left: Boolean, narrow: () -> Float, open: () -> Float) = Layer("cloth", Modifier.graphicsLayer {
        val n = narrow()
        if (left) { transformOrigin = TransformOrigin(0f, 0f); scaleX = -n; translationX = -(Rooms.cloth.left * density) + size.width * n }
        else if (n < 1f) { transformOrigin = TransformOrigin(1f, 0f); scaleX = n }
        translationX += (if (left) -1f else 1f) * size.width * open()
    }) { Rooms.cloth }

    /**
     * What stands before every page: the swag of Picture House and the awning of the Sweet Shop. It keeps to the margin
     * where no page puts words. On the way to a title's own page ([film]) the curtain is gathered to its side. In a theatre with
     * the lights down Daylight's paper stays as the white edge of a print. It steps back while a panel is open.
     */
    @Composable
    fun Front(film: Boolean, shown: Boolean) {
        val clear = animateFloatAsState(if (shown) 1f else 0f, tween(Motion.ms(G.normal)), label = "front")
        val open = animateFloatAsState(if (film) 1f else 0f, tween(Motion.ms(600), easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "curtain")
        if (!shown && clear.value == 0f) return
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = clear.value }) {
            when (val scene = place) {
                // The nearest thing in the house: cards run on behind it. For a film it is gathered to the side.
                Scene.Velvet -> { Shade(right = CURTAIN.dp) { 1f - 0.38f * open.value }; Cloth(left = false, narrow = { 1f - 0.38f * open.value }) { 0f }; Layer("swag") { Rooms.front(scene)!! } }
                else -> {}
            }
            when (Look.now.id) {
                "daylight-stage" -> PrintEdge()
                // Its shadow falls on what hangs from it: the ribbons of the sign run up into it and end nowhere.
                "sweets", "sweets-stage" -> { Hem(); Layer("awning") { Rooms.awning } }
            }
        }
    }

    /** What runs on behind the curtain goes into its shadow first: no card and no word is cut by the cloth. [wide] is how far it hangs in. */
    @Composable
    private fun Shade(right: Dp, wide: () -> Float) {
        val dark = G.artShade
        Box(Modifier.fillMaxSize().drawWithCache {
            val cloth = right.toPx(); val soft = 64.dp.toPx()
            val brush = Brush.horizontalGradient(0f to dark.copy(alpha = 0f), 0.5f to dark.copy(alpha = 0.42f), 1f to dark.copy(alpha = 0.94f), startX = size.width - cloth - soft, endX = size.width - cloth)
            onDrawBehind { val x = size.width - cloth - soft; translate(left = cloth * (1f - wide())) { drawRect(brush, Offset(x, 0f), androidx.compose.ui.geometry.Size(cloth + soft, size.height)) } }
        })
    }
    /** The curtain's own width where the rows pass behind it, under its tie. */
    private const val CURTAIN = 24f

    @Composable
    private fun Hem() = Box(Modifier.fillMaxSize().drawWithCache {
        val h = 40.dp.toPx(); val brush = Brush.verticalGradient(0f to Color(0x66A0355F), 0.4f to Color(0x4DA0355F), 1f to Color(0x00A0355F), endY = h)
        onDrawBehind { drawRect(brush, size = androidx.compose.ui.geometry.Size(size.width, h)) }
    })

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
