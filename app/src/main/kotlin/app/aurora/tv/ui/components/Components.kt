package app.aurora.tv.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.nav.liftSource
import app.aurora.tv.ui.theme.Motion
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.Look
import app.aurora.tv.ui.theme.haloOf
import app.aurora.tv.ui.theme.glow as lightRound
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.request.transformations
import coil3.request.allowHardware
import coil3.toBitmap

/**
 * The one focus treatment used everywhere: a scale-up and a white ring.
 * D-pad Enter and the remote's select button both trigger [onClick].
 */
@Composable
fun Focusable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Its outline. Left out, a card with artwork wears the cut of the look in use, and anything else the look's corner. */
    shape: Shape? = null,
    scale: Float = G.focusScale,
    ring: Boolean = true,
    focusRequester: FocusRequester? = null,
    onFocus: (Boolean) -> Unit = {},
    onLongClick: (() -> Unit)? = null,
    onPlay: (() -> Unit)? = null,
    /** What a screen reader says. Text inside is read anyway; artwork-only targets need this. */
    label: String? = null,
    /** Artwork this target shows. In focus its colour lights a halo round the ring. */
    aura: String? = null,
    /** The wide picture this target's page opens on: the card's own picture then travels there. */
    land: String? = null,
    /** The title's own lettering, which travels with that picture. */
    logo: String? = null,
    /** Grows from its left edge, so what stands on the page's margin stays there. */
    fromLeft: Boolean = false,
    /** The size of a card whose neighbours step aside as it grows, as a button's do: it grows from its left edge, which stays over the words under it. */
    aside: androidx.compose.ui.unit.DpSize? = null,
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    val cutTo = cardShape()
    @Suppress("NAME_SHADOWING") val shape = shape ?: if (aura != null) cutTo else RoundedCornerShape(G.cardRadius)
    val cut = ring && shape is app.aurora.tv.ui.theme.CutShape
    // A biscuit holds its picture inside its rim, on every page as on a child's Home.
    val tray = cut && Look.now.spec.cut == app.aurora.silo.look.Cut.Scallop
    val hair = ring && !cut && Look.now.blackPage
    var focused by remember { mutableStateOf(false) }
    val glow = aura != null && ring && focused && app.aurora.tv.ui.theme.Aura.on && !Look.now.spec.light
    if (glow) {
        val graph = LocalGraph.current
        val ctx = LocalContext.current
        LaunchedEffect(aura) {
            kotlinx.coroutines.delay(140) // a fast run along a row reads no colours
            graph.catalog.imageUrl(aura)?.let { artMood(ctx, it) }?.let(app.aurora.tv.ui.theme.Aura::take)
        }
    }
    // Only the card that glows follows the colour. Read by every card, a change of colour recomposed the whole screen on each move of focus.
    val halo by androidx.compose.animation.animateColorAsState(if (glow) G.haloOf(app.aurora.tv.ui.theme.Aura.color) else G.focus, tween(Motion.ms(G.slow)), label = "halo")
    var longFired by remember { mutableStateOf(false) }
    // The light comes up with the size, on one spring: nothing about focus switches on in a single frame.
    // A card left for the page that opens from it lies under that page's picture: it goes back at once, and the page beneath stays one still sheet.
    val pace = if (!focused && app.aurora.tv.ui.nav.Lift.moving) androidx.compose.animation.core.snap() else Motion.brisk<Float>()
    val lit = animateFloatAsState(if (focused) 1f else 0f, pace, label = "focus-light")
    // Reduced motion keeps the ring and drops the zoom.
    val s by animateFloatAsState(if (focused && !Motion.reduced) scale else 1f, pace, label = "focus-scale")
    val src = remember { MutableInteractionSource() }
    val own = focusRequester ?: remember { FocusRequester() }
    Box(
        modifier
            .focusRequester(own)
            .liftSource(aura, land, logo)
            .onFocusChanged {
                if (it.isFocused) { if (FocusTrail.last !== own) { FocusTrail.before = FocusTrail.last; FocusTrail.last = own } } else if (focused) longFired = false
                focused = it.isFocused; onFocus(it.isFocused)
            }
            .then(if (onLongClick == null && onPlay == null) Modifier else Modifier.onPreviewKeyEvent { e ->
                remoteKeys(e, onLongClick, onPlay, longFired) { longFired = it }
            })
            .semantics(mergeDescendants = true) {
                role = Role.Button
                if (label != null) contentDescription = label
                if (onLongClick != null) customActions = listOf(CustomAccessibilityAction("More actions") { onLongClick(); true })
            }
            .then(if (aside == null && ring || scale <= 1f) Modifier.graphicsLayer {
                scaleX = s; scaleY = s; if (fromLeft) transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) }
            // A button grows by the same few points whatever its width, and asks its row for them: the ones beside it step
            // aside on the same spring, so the space between never closes. It grows to the right, off the page's margin.
            else Modifier.layout { m, c ->
                val p = m.measure(c)
                val full = ((scale - 1f) * p.width).let { if (aside != null) it else minOf(GROW.toPx(), it) }
                val more = (full * (lit.value.coerceAtLeast(0f) * if (Motion.reduced) 0f else 1f)).toInt()
                val w = c.constrainWidth(p.width + more)
                val k = if (p.width > 0) w / p.width.toFloat() else 1f
                layout(w, p.height) { p.placeWithLayer(0, 0) { scaleX = k; scaleY = k; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) } }
            }.then(if (aside != null) Modifier.size(aside) else Modifier))
            // On paper a card lies like a print: a soft brown shadow under it, longer when it is lifted.
            .then(if (ring && aura != null && Look.now.spec.light) Modifier.drawBehind {
                val up = lit.value.coerceIn(0f, 1f)
                Glow.draw(this, PAPER_SHADE, 0.36f + 0.20f * up, G.cardRadius, down = (5 + 4 * up).dp)
            } else Modifier)
            // Light falls from the ring onto what lies around it, in the artwork's colour, and fades to nothing.
            .then(if (cut && focused) Modifier.lightRound(shape, G.haloOf(G.focus)) else if (glow) Modifier.drawBehind { Glow.draw(this, halo, lit.value * 0.5f, G.cardRadius) } else Modifier)
            .then(if (ring) Modifier.drawWithContent {
                drawContent()
                val a = lit.value
                // On a black page a dark poster has no foot of its own: a hair of grey closes every card.
                if (hair && a < 0.99f) { val w = 1.dp.toPx(); translate(w / 2, w / 2) { drawOutline(shape.createOutline(androidx.compose.ui.geometry.Size(size.width - w, size.height - w), layoutDirection, this), G.ink.copy(alpha = HAIR * (1f - a).coerceIn(0f, 1f)), style = androidx.compose.ui.graphics.drawscope.Stroke(w)) } }
                // A cut shows at rest too, by a thin line, and its ring is as strong as on a child's Home.
                if (cut && !tray && a < 0.99f) drawOutline(shape.createOutline(size, layoutDirection, this), G.ink.copy(alpha = 0.3f * (1f - a).coerceIn(0f, 1f)), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                if (a > 0.01f && !tray) {
                    val w = (if (cut) 4.dp else G.focusRing).toPx()
                    val o = shape.createOutline(androidx.compose.ui.geometry.Size(size.width - w, size.height - w), layoutDirection, this)
                    translate(w / 2, w / 2) { drawOutline(o, G.focus.copy(alpha = a.coerceIn(0f, 1f)), style = androidx.compose.ui.graphics.drawscope.Stroke(w)) }
                }
            } else Modifier)
            // A biscuit in focus wears one ring, outside its scallops: drawn first, twice as wide, with the biscuit over its inner half.
            .then(if (tray) Modifier.drawBehind {
                val a = lit.value.coerceIn(0f, 1f)
                if (a > 0.01f) drawOutline(shape.createOutline(size, layoutDirection, this), Color.White.copy(alpha = a), style = androidx.compose.ui.graphics.drawscope.Stroke(6.dp.toPx(), join = androidx.compose.ui.graphics.StrokeJoin.Round))
            } else Modifier)
            .clip(shape)
            .clickable(interactionSource = src, indication = null, onClick = onClick),
    ) {
        if (Look.now.spec.mono) androidx.compose.runtime.CompositionLocalProvider(LocalLit provides focused) { content(focused) }
        else if (tray) Box(Modifier.fillMaxSize().background(if (focused) G.focus else ICING[0]).padding(RIM).clip(RoundedCornerShape(G.rSmall))) { content(focused) }
        else content(focused)
    }
}

/** The outline of a card with a picture, on every page: the cut of a child's place, else the look's own corner. */
@Composable
fun cardShape(): Shape = if (Look.now.spec.cut == app.aurora.silo.look.Cut.Round) RoundedCornerShape(G.rCard) else app.aurora.tv.ui.theme.rememberCut()

/** The two colours of the Sweet Shop's biscuits, strawberry and cream, and how much of them shows round a picture. */
internal val ICING = listOf(Color(0xFFFFC4D9), Color(0xFFFFFBF2))
internal val RIM = 7.dp

/** How much of the ink the hair round a card on black is drawn with. */
internal const val HAIR = 0.26f
/** The shadow of a card on paper. */
private val PAPER_SHADE = Color(0xFF3A2A14)

/**
 * True where the page's own words stand on a picture. A bright look keeps those words, and the buttons
 * among them, light: the picture behind them is always shaded dark.
 */
val LocalOnArt = androidx.compose.runtime.staticCompositionLocalOf { false }

/** The ink and the quiet fill of the place a control stands in. */
/** Words which stand on a picture in every other look stand on the page itself here: see [app.aurora.tv.ui.theme.Palette.print]. */
val LocalPaper = androidx.compose.runtime.staticCompositionLocalOf { false }
@Composable fun billInk(): Color = if (LocalPaper.current) G.ink else G.onArt
@Composable fun billDim(): Color = if (LocalPaper.current) G.inkDim else G.onArtDim
/** Round the words of a big picture. In a look that hangs it as a print they are the page's own words, in ink. */
@Composable fun OnBill(content: @Composable () -> Unit) { val paper = Look.now.print; androidx.compose.runtime.CompositionLocalProvider(LocalPaper provides paper, LocalOnArt provides !paper, content = content) }
@Composable fun inkHere(): Color = if (LocalOnArt.current) G.onArt else G.ink
@Composable fun inkDimHere(): Color = if (LocalOnArt.current) G.onArtDim else G.inkDim
@Composable fun fillHere(alpha: Float): Color = if (LocalOnArt.current) G.artFill(alpha) else G.fill(alpha)

/** How much wider a button in focus stands. */
private val GROW = 8.dp

/** True inside a control that has focus. The Noir look gives the picture there its colours back. */
val LocalLit = androidx.compose.runtime.compositionLocalOf { false }

/**
 * Long-press OK or the Menu key opens a card's actions; the Play key plays
 * at once. A long press swallows the key-up so it never also clicks.
 */
private fun remoteKeys(e: KeyEvent, onLong: (() -> Unit)?, onPlay: (() -> Unit)?, fired: Boolean, setFired: (Boolean) -> Unit): Boolean {
    val down = e.type == KeyEventType.KeyDown
    return when (e.key) {
        Key.Menu -> { if (down && onLong != null) onLong(); onLong != null }
        Key.MediaPlay, Key.MediaPlayPause -> { if (down && onPlay != null) onPlay(); onPlay != null }
        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> when {
            onLong == null -> false
            down && e.nativeKeyEvent.repeatCount > 0 -> { if (!fired) { setFired(true); onLong() }; true }
            !down && fired -> { setFired(false); true }
            else -> false
        }
        else -> false
    }
}

/** The remote's Play key, for a whole page or row about one title: [play] runs wherever focus is, unless what has focus plays something of its own. */
fun Modifier.playsWith(play: (() -> Unit)?): Modifier = if (play == null) this else onKeyEvent { e ->
    if (e.key != Key.MediaPlay && e.key != Key.MediaPlayPause || FocusTrail.panels > 0) false
    else { if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) play(); true }
}

/** Black and white, for a portrait that has to sit in any tile's colour. */
private val MONO = androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0f) })

/**
 * Remote artwork with a quiet placeholder. `demo:` URLs are drawn locally.
 * [obscure] loads a tiny copy and stretches it, a blur that works on every
 * Fire OS version (RenderEffect blur needs Android 12). [onColor] reports the
 * picture's mood colour, for tinting the page behind it. [mono] draws it in black and white.
 */
@Composable
fun Art(
    url: String?,
    modifier: Modifier = Modifier,
    scale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    placeholder: Color = G.surface,
    obscure: Boolean = false,
    mono: Boolean = false,
    onColor: ((Color) -> Unit)? = null,
    /** Leave out the clear margin round a logo, so its first letter stands on the line the text below it keeps. */
    ink: Boolean = false,
    /** Lettering drawn for the dark, set in this colour instead. */
    tint: Color? = null,
    /** The picture is there, or none will come: what is pinned to it may show. */
    onShown: (() -> Unit)? = null,
) {
    val graph = LocalGraph.current
    val resolved = remember(url) { graph.catalog.imageUrl(url) }
    val ctx = LocalContext.current
    val grey = Look.now.spec.mono
    // Colour floods into a black and white picture from the side focus came from, and drains out as one.
    val lit = grey && LocalLit.current
    if (resolved == null && onShown != null) LaunchedEffect(Unit) { onShown() }
    val flood = animateFloatAsState(if (lit) 1f else 0f, tween(Motion.ms(if (lit) 350 else 150)), label = "flood")
    val from = remember(lit) { app.aurora.tv.ui.theme.Room.went }
    Box(modifier.background(placeholder)) {
        if (resolved != null) {
            val request = remember(resolved, obscure) {
                val key = if (obscure) resolved + ArtSizes.FIXED else if (ink) "$resolved#ink" else resolved
                ImageRequest.Builder(ctx).data(resolved).crossfade(G.normal)
                    .apply { if (obscure) size(24, 14) else ArtSizes.near(coil3.SingletonImageLoader.get(ctx).memoryCache, key)?.let { placeholderMemoryCacheKey(it) } }
                    .memoryCacheKey(key)
                    .apply { if (ink) transformations(InkOnly.Of(resolved)) }
                    .build()
            }
            if (onColor != null) LaunchedEffect(resolved) { artMood(ctx, resolved)?.let(onColor) }
            val picture: @Composable (Boolean, Modifier) -> Unit = { bare, over -> AsyncImage(
                model = request,
                onSuccess = if (ink || onShown != null) ({ if (ink) Lettering.keep(resolved, it.result.image); onShown?.invoke() }) else null,
                onError = if (ink || onShown != null) ({ if (ink) Lettering.lost[resolved] = true; onShown?.invoke() }) else null,
                contentDescription = null,
                contentScale = scale,
                alignment = alignment,
                filterQuality = if (obscure) androidx.compose.ui.graphics.FilterQuality.Low else androidx.compose.ui.graphics.FilterQuality.Medium,
                colorFilter = if (tint != null) remember(tint) { inkOf(tint) } else if (bare) MONO else null,
                // A picture cut to fit a card is drawn a hair past its edges: rounded to whole points it left a pale line of ground at the foot.
                modifier = over.then(if (scale == ContentScale.Crop && !obscure) Modifier.fillMaxSize().drawWithContent { clipRect { scale(1f + 2f / size.minDimension.coerceAtLeast(200f)) { this@drawWithContent.drawContent() } } }
                else if (!ink || alignment == Alignment.BottomCenter) Modifier.fillMaxSize() else Modifier.fillMaxSize().graphicsLayer {
                    // The letters stand on the line. Their shadow or glow may reach past it.
                    val m = InkOnly.margins[resolved] ?: return@graphicsLayer
                    val fit = minOf(size.width / m.width, size.height / m.height)
                    translationX = -m.left * fit; translationY = m.bottom * fit
                }),
            ) }
            picture(mono || grey, Modifier)
            if (grey && !mono && (lit || flood.value > 0f)) picture(false, if (!lit) Modifier.graphicsLayer { alpha = flood.value } else Modifier.drawWithContent {
                val f = flood.value; val w = size.width; val h = size.height
                when (from) {
                    Key.DirectionLeft -> clipRect(left = w * (1f - f)) { this@drawWithContent.drawContent() }
                    Key.DirectionUp -> clipRect(top = h * (1f - f)) { this@drawWithContent.drawContent() }
                    Key.DirectionDown -> clipRect(bottom = h * f) { this@drawWithContent.drawContent() }
                    else -> clipRect(right = w * f) { this@drawWithContent.drawContent() }
                }
            })
        }
    }
}

/**
 * The lettering drawn last, kept so the next page has it in its first frame: from the title page into the film it is
 * one piece of lettering, and never a name in type for the moment a logo takes to load.
 */
object Lettering {
    private val kept = androidx.compose.runtime.mutableStateMapOf<String, androidx.compose.ui.graphics.ImageBitmap>()
    private val order = ArrayDeque<String>()
    /** Logos the server would not give: their titles are written in type. */
    val lost = androidx.compose.runtime.mutableStateMapOf<String, Boolean>()

    /** The lettering at [url], where it has been drawn. */
    fun of(url: String): androidx.compose.ui.graphics.ImageBitmap? = kept[url]
    /** Keeps the largest copy of each, and of the last few titles only. */
    fun keep(url: String, image: coil3.Image) {
        lost.remove(url)
        if ((kept[url]?.width ?: 0) >= image.width) { order.remove(url); order.add(url); return }
        val bmp = runCatching { image.toBitmap().asImageBitmap() }.getOrNull() ?: return
        kept[url] = bmp
        order.remove(url); order.add(url)
        while (order.size > 4) kept.remove(order.removeFirst())
    }
    fun forget() { kept.clear(); order.clear(); lost.clear() }

    /** [url]'s lettering, low on the left of its box, the letters themselves on the edge. */
    @Composable
    fun Drawn(url: String, name: String, modifier: Modifier) {
        val bmp = kept[url] ?: return
        val filter = if (Look.now.spec.mono) MONO else null
        androidx.compose.foundation.Canvas(modifier.semantics { contentDescription = name }) {
            val fit = minOf(size.width / bmp.width, size.height / bmp.height)
            val w = bmp.width * fit; val h = bmp.height * fit
            val m = InkOnly.margins[url]
            val x = if (m == null) 0f else -m.left * w / m.width
            val y = size.height - h + if (m == null) 0f else m.bottom * h / m.height
            drawImage(bmp, dstOffset = androidx.compose.ui.unit.IntOffset(x.toInt(), y.toInt()), dstSize = androidx.compose.ui.unit.IntSize(w.toInt(), h.toInt()), colorFilter = filter, filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium)
        }
    }
}

/**
 * Cuts a logo to what it draws, its shadow or glow with it, and notes how far the letters themselves stand in from that.
 * Logos come with a clear margin of any size, and one hung on it never lines up.
 */
private object InkOnly {
    class Margin(val left: Float, val bottom: Float, val width: Float, val height: Float)
    /** By the picture's address. A few numbers for each logo seen. */
    val margins = java.util.concurrent.ConcurrentHashMap<String, Margin>()


    /** One logo's cut: [url] is where its margins are noted. */
    class Of(private val url: String) : coil3.transform.Transformation() {
        override val cacheKey = "ink"
        override suspend fun transform(input: android.graphics.Bitmap, size: coil3.size.Size): android.graphics.Bitmap = cut(input, url)
    }

    private fun cut(input: android.graphics.Bitmap, url: String): android.graphics.Bitmap {
        val w = input.width; val h = input.height
        if (!input.hasAlpha() || w < 8 || h < 8) return input
        val row = IntArray(w)
        // Twice the four edges: of everything drawn, and of the letters alone.
        val all = intArrayOf(w, -1, -1, -1); val ink = intArrayOf(w, -1, -1, -1)
        fun note(e: IntArray, y: Int, over: Int) {
            val a = row.indexOfFirst { it ushr 24 > over }
            if (a < 0) return
            val z = row.indexOfLast { it ushr 24 > over }
            if (a < e[0]) e[0] = a; if (z > e[1]) e[1] = z; if (e[2] < 0) e[2] = y; e[3] = y
        }
        for (y in 0 until h) { input.getPixels(row, 0, w, 0, y, w, 1); note(all, y, DUST); note(ink, y, INK) }
        if (ink[1] < ink[0] || ink[3] < ink[2]) return input
        // The faint end of a shadow lies under [DUST]: a little clear room is kept round it, or it stops at a straight edge.
        val room = (h / 24).coerceIn(4, 24)
        all[0] = (all[0] - room).coerceAtLeast(0); all[1] = (all[1] + room).coerceAtMost(w - 1)
        all[2] = (all[2] - room).coerceAtLeast(0); all[3] = (all[3] + room).coerceAtMost(h - 1)
        val cw = all[1] - all[0] + 1; val ch = all[3] - all[2] + 1
        margins[url] = Margin((ink[0] - all[0]).toFloat(), (all[3] - ink[3]).toFloat(), cw.toFloat(), ch.toFloat())
        val cut = if (cw == w && ch == h) input else android.graphics.Bitmap.createBitmap(input, all[0], all[2], cw, ch)
        // A card may take a copy up to half again its size. With smaller copies inside it, no edge has steps.
        return cut.apply { setHasMipMap(true) }
    }
}
/** Below this a pixel shows nothing at all. */
private const val DUST = 1
/** Below this a pixel is glow or dust, not a letter. */
private const val INK = 40

/**
 * The mood colour of the picture at [resolved], from its own 24 px copy read off the main thread.
 * The full-size picture stays a hardware bitmap: a software copy would double its memory on a 1 GB stick.
 */
suspend fun artMood(ctx: android.content.Context, resolved: String): Color? {
    val small = ImageRequest.Builder(ctx).data(resolved).size(24, 14).allowHardware(false).memoryCacheKey("$resolved#mood").build()
    val img = (coil3.SingletonImageLoader.get(ctx).execute(small) as? coil3.request.SuccessResult)?.image ?: return null
    return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { moodColor(img) }
}

/** The brightest thing of a picture where a page sets its lettering: its middle and how far it reaches, as shares of the picture's width and height, and how much shade it takes to calm it. */
class ArtLight(val x: Float, val y: Float, val wide: Float, val veil: Float)

/** Finds it in the same small copy [artMood] reads, off the main thread. */
suspend fun artLight(ctx: android.content.Context, resolved: String): ArtLight? {
    val small = ImageRequest.Builder(ctx).data(resolved).size(24, 14).allowHardware(false).memoryCacheKey("$resolved#mood").build()
    val img = (coil3.SingletonImageLoader.get(ctx).execute(small) as? coil3.request.SuccessResult)?.image ?: return null
    return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { runCatching {
        val b = android.graphics.Bitmap.createScaledBitmap(img.toBitmap(), 24, 14, true)
        lightUnder(FloatArray(24 * 14) { i -> val c = b.getPixel(i % 24, i / 24); ((c shr 16 and 0xFF) * 0.299f + (c shr 8 and 0xFF) * 0.587f + (c and 0xFF) * 0.114f) / 255f }, 24, 14)
    }.getOrNull() }
}

/** [light] is a picture of [w] by [h] points, 0 black to 1 white. Only what stands under the lettering counts: the left half, from under the top to the middle. */
internal fun lightUnder(light: FloatArray, w: Int, h: Int): ArtLight {
    val xs = w / 16..w * 14 / 24; val ys = h / 7..h * 9 / 14
    var most = 0f; var sum = 0f; var n = 0
    for (y in ys) for (x in xs) { val l = light[y * w + x]; sum += l; n++; if (l > most) most = l }
    // A disc against a dark sky, or a sky bright all over: either way the white of the letters is what must stay the brightest.
    if (most < 0.34f) return ArtLight(0f, 0f, 0f, 0f)
    val floor = maxOf(most * 0.78f, sum / n); var sx = 0f; var sy = 0f; var k = 0
    for (y in ys) for (x in xs) if (light[y * w + x] >= floor) { sx += x + 0.5f; sy += y + 0.5f; k++ }
    val cx = sx / k; val cy = sy / k; var far = 0f
    for (y in ys) for (x in xs) if (light[y * w + x] >= floor) far = maxOf(far, kotlin.math.hypot(x + 0.5f - cx, y + 0.5f - cy))
    return ArtLight(cx / w, cy / h, ((far + 1.2f) / w).coerceAtMost(0.3f), ((most - 0.24f) * 1.5f).coerceIn(0f, 0.6f))
}

/** The average of a 3 x 3 shrink, pushed darker and more saturated: a backlight colour, not a swatch. */
private fun moodColor(image: coil3.Image): Color? = runCatching {
    val bmp = image.toBitmap()
    val small = android.graphics.Bitmap.createScaledBitmap(bmp, 3, 3, true)
    var r = 0; var g = 0; var b = 0
    for (y in 0 until 3) for (x in 0 until 3) { val c = small.getPixel(x, y); r += c shr 16 and 0xFF; g += c shr 8 and 0xFF; b += c and 0xFF }
    val hsv = FloatArray(3)
    android.graphics.Color.RGBToHSV(r / 9, g / 9, b / 9, hsv)
    hsv[1] = (hsv[1] * 1.3f).coerceIn(0.25f, 0.85f)
    hsv[2] = hsv[2].coerceIn(0.28f, 0.5f)
    Color(android.graphics.Color.HSVToColor(hsv))
}.getOrNull()

/** A logo in one ink. The soft shadow many logos carry is for a dark picture: on paper it would blur the letters, so only what is solid is kept. */
private fun inkOf(c: Color) = androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(floatArrayOf(
    0f, 0f, 0f, 0f, c.red * 255f, 0f, 0f, 0f, 0f, c.green * 255f, 0f, 0f, 0f, 0f, c.blue * 255f, 0f, 0f, 0f, 2.5f, -382f)))

/**
 * The one button: a pill with a word, or a circle with an icon alone. White in focus, a quiet fill
 * at rest. A circle in focus says its name underneath, so no icon has to be guessed.
 */
@Composable
fun PillButton(
    text: String?,
    icon: ImageVector? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    active: Boolean = false,
    progress: Float? = null,
    onFocus: (Boolean) -> Unit = {},
    /** Spoken name for an icon-only button, and the word shown under it in focus. */
    label: String? = null,
    /** The page's main button: a step larger and a stronger fill at rest. */
    lead: Boolean = false,
    /** What the remote's Play key does here. On a page about one title the page itself answers it. */
    onPlay: (() -> Unit)? = null,
    /** The one thing to do on a page with nothing else on it: it wears the look's own colour before anyone stands on it. */
    only: Boolean = false,
) {
    val h = if (lead) 44.dp else 40.dp
    var on by remember { mutableStateOf(false) }
    Box(modifier.then(if (on && text == null) Modifier.zIndex(1f) else Modifier), contentAlignment = Alignment.TopCenter) {
        Focusable(onClick, Modifier, shape = G.pill, scale = 1.06f, fromLeft = lead, ring = false, focusRequester = focusRequester, onPlay = onPlay, onFocus = { on = it; onFocus(it) }, label = label ?: text) { f ->
            // The chosen one of a set shows a tick and a brighter fill, focused or not, so a row of speeds or sorts shows its pick.
            val one = Look.now.spec in app.aurora.silo.look.Looks.children
            val rest = if (G.accent == G.focus) androidx.compose.ui.graphics.lerp(G.accent, G.ground, 0.22f) else G.accent
            // In Classic the button that starts the film is red the moment you stand on it. Everything else you stand on is white there.
            val red = lead && Look.now.spec.scope && !Look.film
            val bg = turning(if (f) (if (red) G.accent else G.focus) else if (only && one) Color.Transparent else if (only) rest else if (LocalPaper.current && !active && !lead) G.surface else fillHere(if (active || lead) 0.42f else 0.16f))
            val fg = turning(if (f) (if (red) G.onAccent else G.onFocus) else if (only && !one) G.onAccent else inkHere())
            // In a child's place it waits as a quiet outline: a dulled fill looks switched off.
            Column(Modifier.drawBehind { drawRect(bg.value) }.then(if (only && one && !f) Modifier.border(2.dp, inkHere().copy(alpha = 0.6f), G.pill) else if (LocalPaper.current && !f && !lead && !active) Modifier.border(1.dp, G.ink.copy(alpha = 0.10f), G.pill) else Modifier)) {
                Row(
                    (if (text == null) Modifier.size(h) else Modifier.height(h).padding(horizontal = if (lead) 24.dp else 16.dp)),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    if (icon != null) Icon(icon, 20.dp, fg)
                    else if (active) Icon(Icons.check, 16.dp, fg)
                    if (text != null) T(text, Type.label, maxLines = 1, ink = fg)
                }
                if (progress != null) ProgressLine(progress, Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 8.dp), track = if (f) G.onFocus.copy(alpha = 0.2f) else fillHere(0.2f), color = if (f) G.onFocus else inkHere())
            }
        }
        if (on && text == null && label != null) UnderWord(label, h)
    }
}

/** A control's colour on its way: focus arrives over a few frames, with the size, and never in one. */
@Composable
fun turning(to: Color): androidx.compose.runtime.State<Color> = androidx.compose.animation.animateColorAsState(to, tween(Motion.ms(TURN_MS)), label = "turn")
private const val TURN_MS = 90

/**
 * The ground of a control, on its way to [to]. The colour is read as the control is drawn: read while the page was built, it
 * built the control again, words and all, on every frame between two colours.
 */
@Composable
fun Modifier.turned(to: Color): Modifier { val c = turning(to); return drawBehind { drawRect(c.value) } }

/** A word under a round button, laid over whatever is below: it takes no room, so nothing moves when it comes. */
@Composable
private fun UnderWord(text: String, under: Dp) {
    val a = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(Motion.ms(G.fast))) }
    Box(Modifier.layout { m, _ ->
        val p = m.measure(androidx.compose.ui.unit.Constraints())
        // No width and no height of its own: the row keeps its spacing.
        layout(0, 0) { p.place(-p.width / 2, (under + 6.dp).roundToPx()) }
    }.clearAndSetSemantics { }.graphicsLayer { alpha = a.value; translationY = (1f - a.value) * -4.dp.toPx() }) {
        T(text, Type.caption, color = inkHere(), maxLines = 1, shadow = LocalOnArt.current || !Look.now.spec.light)
    }
}

@Composable
fun ProgressLine(fraction: Float, modifier: Modifier = Modifier, height: Dp = 4.dp, track: Color = Color(0x59FFFFFF), color: Color = G.progress) {
    Box(modifier.height(height).clip(RoundedCornerShape(height)).background(track)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).clip(CircleShape).background(color))
    }
}

/** A small outlined label for quality and rating facts: 4K, HDR10, Atmos, 15. */
@Composable
fun Badge(text: String, modifier: Modifier = Modifier) {
    Box(modifier.background(fillHere(0.16f), G.pill).padding(horizontal = 8.dp, vertical = 2.dp)) {
        T(text, Type.caption, color = inkDimHere(), maxLines = 1)
    }
}

/** A grey block that breathes while content loads. No spinners on TV. */
@Composable
fun Skeleton(modifier: Modifier, shape: Shape = RoundedCornerShape(G.cardRadius)) {
    val t = rememberInfiniteTransition(label = "skeleton")
    val a by t.animateFloat(0.35f, 0.7f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "skeleton-alpha")
    Box(modifier.clip(shape).background(G.surfaceHi.copy(alpha = a)))
}

/** A row heading, aligned with the first card. */
@Composable
fun RowHeading(text: String, modifier: Modifier = Modifier, position: Int? = null, count: Int = 0) {
    Row(modifier.padding(start = G.contentX, end = G.safeX, bottom = 4.dp), verticalAlignment = Alignment.Bottom) {
        T(app.aurora.silo.look.RowNames.plain(text), Type.heading, Modifier.weight(1f, fill = false), maxLines = 1)
        // Where focus is in a long row, like the page marks other TV apps draw.
        if (position != null && count > 6) { Gap(w = 12.dp); T("${position + 1} of $count", Type.caption) }
    }
}

@Composable
fun Gap(h: Dp = 0.dp, w: Dp = 0.dp) = Spacer(Modifier.height(h).width(w))
