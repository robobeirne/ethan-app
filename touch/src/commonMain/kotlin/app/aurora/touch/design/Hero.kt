package app.aurora.touch.design

import app.aurora.touch.seenOf
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.toSize
import app.aurora.touch.Art
import app.aurora.touch.Seen
import kotlin.math.roundToInt

/*
 * One picture from a card to its page. A card says what it shows and where (Lift). The page says where
 * its own picture stands (Landing). While a page opens or closes the picture travels between the two,
 * and the page's words come after it. PageStack flies it.
 */

/** What the cards last touched were of, so the page one of them opens has its picture and its name at once, before the server answers. */
object Glance {
    private val kept = LinkedHashMap<String, app.aurora.silo.Item>()
    fun keep(item: app.aurora.silo.Item) { kept.remove(item.detailTarget); kept[item.detailTarget] = item; while (kept.size > 24) kept.remove(kept.keys.first()) }
    fun of(id: String): app.aurora.silo.Item? = kept[id]
}

/** A card's picture, ready to become the head of the page it opens. */
@Stable
class Lift(private val item: app.aurora.silo.Item? = null) {
    internal var at: LayoutCoordinates? = null
    internal var face: (@Composable BoxScope.() -> Unit)? = null
    internal var shape: Shape = RectangleShape
    private var last: Rect? = null
    /** True while a finger is on the card. */
    var down by mutableStateOf(false)
        internal set
    /** True while the picture is away from its card. */
    var away: () -> Boolean by mutableStateOf({ false })
    /** The film's lettering beside this picture, where there is any: it flies as well, to the lettering of the page. */
    internal var pictureOf: Any? = null
    internal var name: LayoutCoordinates? = null
    internal var nameFace: (@Composable () -> Unit)? = null
    private var lastName: Rect? = null
    internal var nameAway: () -> Boolean by mutableStateOf({ false })
    internal fun nameRect(): Rect? {
        name?.takeIf { it.isAttached }?.let { lastName = Rect(it.positionInRoot(), it.size.toSize()) }
        return lastName?.takeIf { nameFace != null && it.width > 0f && it.height > 0f }
    }

    /** What else stands beside the picture and is on the page too: the line of facts, and the main button. */
    internal val twins = Twin.entries.associateWith { TwinSide() }

    /** The picture itself, without what lies on it: which one it is, and where all of it would stand if the card did not cut it, from the card's corner. */
    internal var url: String? = null
    internal var pic: LayoutCoordinates? = null
    private var lastPic: Rect? = null
    /** True where the picture has melted into its page already, as Home's big one: on its way it then never has a hard foot. */
    internal var melts = false
    internal fun picture(): Rect? {
        val a = at?.takeIf { it.isAttached }; val p = pic?.takeIf { it.isAttached }
        if (a != null && p != null) { val from = a.localPositionOf(p, Offset.Zero); val to = a.localPositionOf(p, Offset(p.size.width.toFloat(), p.size.height.toFloat())); lastPic = Subject.place(Size(to.x - from.x, to.y - from.y), HERO, null, Rect.Zero).translate(from) }
        return lastPic?.takeIf { it.width > 0f && it.height > 0f }
    }

    /** Where the picture stands in the window now, or last stood. */
    fun rect(): Rect? {
        at?.takeIf { it.isAttached }?.let { last = Rect(it.positionInRoot(), it.size.toSize()) }
        return last?.takeIf { it.width > 0f && it.height > 0f }
    }

    companion object {
        /** The card the finger last came down on. Every new touch clears it first. */
        private var next: Lift? = null
        fun clear() { next = null }
        internal fun mark(l: Lift) { l.rect(); l.picture(); l.nameRect(); l.twins.values.forEach { it.rect() }; l.item?.let(Glance::keep); next = l }
        /** The card under the finger, for the menu a hold opens beside it. */
        fun held(): Lift? = next
        /** Every card on the page that shows a title, for a menu which no finger opened: a screen reader's or a keyboard's. */
        private val shown = mutableListOf<Lift>()
        internal fun stands(l: Lift) { shown += l }
        internal fun gone(l: Lift) { shown -= l }
        /** The card [id] was held on: the one under the finger, else the smallest on the page which shows it. */
        fun of(id: String): Lift? = next?.takeIf { it.item == null || it.item.id == id }
            ?: shown.filter { it.item?.id == id && it.at?.isAttached == true && it.rect() != null }.minByOrNull { l -> l.rect()!!.let { it.width * it.height } }
        fun take(): Lift? = next.also { next = null }
    }
}

@Composable
fun rememberLift(item: app.aurora.silo.Item? = null): Lift = remember(item?.id) { Lift(item) }

/** On what a finger presses: remembers whose picture opens the next page. */
fun Modifier.lifts(l: Lift): Modifier = pointerInput(l) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            if (e.changes.any { it.pressed && !it.previousPressed }) { l.down = true; Lift.mark(l) }
            if (e.changes.none { it.pressed }) l.down = false
        }
    }
}

/** The picture of a card that may lift off it. */
@Composable
fun Lifted(l: Lift, modifier: Modifier, shape: Shape, content: @Composable BoxScope.() -> Unit) {
    l.face = content; l.shape = shape
    DisposableEffect(l) { Lift.stands(l); onDispose { Lift.gone(l) } }
    Box(modifier.onGloballyPositioned { l.at = it }.graphicsLayer { alpha = if (l.away()) 0f else 1f }.clip(shape)) { CompositionLocalProvider(LocalLifted provides l) { content() } }
}

/** The card whose picture is drawn in here. */
internal val LocalLifted = staticCompositionLocalOf<Lift?> { null }

/** On a picture: the card it stands in knows which one it is and where it stands. The first one in a card is its picture; lettering is none. */
@Composable
internal fun Modifier.pictured(url: String?): Modifier {
    val l = LocalLifted.current ?: return this
    val me = remember { Any() }
    if (l.pictureOf == null) l.pictureOf = me
    if (l.pictureOf !== me) return this
    l.url = url
    DisposableEffect(l) { onDispose { if (l.pictureOf === me) l.pictureOf = null } }
    return onGloballyPositioned { l.pic = it }
}

/**
 * A picture on its way between a card and a page. It is one picture all the way: its frame goes from the card to the page and
 * its crop goes with it, so what it shows never stands in two places. [k] is how far it is, [melt] how much of its melted foot it
 * has: a card's hard foot is gone within the first eighth, and one that was melted already never gets one. [from] is where the
 * card has the whole picture, from the card's corner, or null where the card shows another picture than the page.
 */
@Stable
class Flight internal constructor(internal val url: String?, private val melted: Boolean, internal val from: () -> Rect?, private val card: () -> Size?, internal val landed: () -> Size?, internal val k: () -> Float) {
    internal val melt: Float get() = if (melted) 1f else (k() * 8f).coerceIn(0f, 1f)
    /** The frame a page gives its picture, [end] of its own box, as it is now. */
    internal fun frame(end: Rect, now: Size): Rect = androidx.compose.ui.geometry.lerp(Rect(Offset.Zero, card() ?: now), end, k().coerceIn(0f, 1f))
}

/** True in what lies on the card's picture while it flies. */
internal val LocalFlightFace = staticCompositionLocalOf { false }

internal val LocalFlight = androidx.compose.runtime.compositionLocalOf<Flight?> { null }

/** Where the whole picture stands [k] of the way from [from] to [end]. Its edges run straight, as those of its frame do, so it covers the frame all the way if it does at both ends. */
internal fun cropAt(from: Rect, end: Rect, k: Float): Rect = androidx.compose.ui.geometry.lerp(from, end, k.coerceIn(0f, 1f))

/** Where a page's own picture stands. */
@Stable
class Landing {
    var rect by mutableStateOf<Rect?>(null)
        internal set
    var shape: Shape by mutableStateOf(RectangleShape)
        internal set
    internal var draw by mutableStateOf<(@Composable (settled: () -> Float) -> Unit)?>(null)
    /** Which picture lands here, where it is a big one that knows how to fly. */
    internal var url by mutableStateOf<String?>(null)
    /** True while the picture is on its way: the page then shows neither it nor its own sky. */
    var aloft: () -> Boolean by mutableStateOf({ false })
        internal set
    /** Where the page's own lettering of the film stands, who drew it, and whether it is on its way here. */
    internal var name by mutableStateOf<Rect?>(null)
    internal var nameOf: Any? = null
    internal var nameAloft: () -> Boolean by mutableStateOf({ false })
    internal val twins = Twin.entries.associateWith { TwinSide() }
}

/** What Home's big picture and the film's own page both say: it goes from the one place to the other, so nothing that was read already is taken away and brought back. */
internal enum class Twin { Facts, Play }

/** One end of that way: where it stands, how it is drawn there, and the colour of its ground, if it has one. */
@Stable
internal class TwinSide {
    var face: (@Composable () -> Unit)? by mutableStateOf(null)
    var fill: Color = Color.Transparent
    var of: Any? = null
    var at: LayoutCoordinates? = null
    var away: () -> Boolean by mutableStateOf({ false })
    private var last: Rect? = null
    fun rect(): Rect? {
        at?.takeIf { it.isAttached }?.let { last = Rect(it.positionInRoot(), it.size.toSize()) }
        return last?.takeIf { face != null && it.width > 0f && it.height > 0f }
    }
}

/** On a line of facts or a main button: beside a big picture it leaves with it, on the film's own page it is where it lands. [face] draws what it says once more for the way, in the look of the place it is from. */
@Composable
internal fun Modifier.twin(which: Twin, fill: Color = Color.Transparent, face: @Composable () -> Unit): Modifier {
    val side = LocalLetters.current?.twins?.get(which) ?: LocalLanding.current?.twins?.get(which) ?: return this
    val me = remember { Any() }
    val worn = G; val letters = Type
    val now by rememberUpdatedState(face)
    DisposableEffect(side, worn, letters) {
        side.of = me; side.fill = fill
        side.face = { CompositionLocalProvider(LocalPalette provides worn, LocalType provides letters) { now() } }
        onDispose { if (side.of === me) { side.of = null; side.face = null } }
    }
    return onGloballyPositioned { if (side.of === me || side.of == null) side.at = it }.graphicsLayer { alpha = if (side.away()) 0f else 1f }
}

/** The picture whose lettering stands in here, so both leave for the page together. */
val LocalLetters = androidx.compose.runtime.compositionLocalOf<Lift?> { null }

/** On a film's lettering: beside a big picture it leaves with it, on the film's own page it is where it lands. [face] draws it once more for the way. */
@Composable
internal fun Modifier.letters(face: @Composable () -> Unit): Modifier {
    val lift = LocalLetters.current
    if (lift != null) {
        lift.nameFace = face
        return onGloballyPositioned { lift.name = it }.graphicsLayer { alpha = if (lift.nameAway()) 0f else 1f }
    }
    val land = LocalLanding.current ?: return this
    val me = remember { Any() }
    DisposableEffect(land) { onDispose { if (land.nameOf === me) { land.nameOf = null; land.name = null } } }
    return onGloballyPositioned { land.nameOf = me; land.name = Rect(it.positionInRoot(), it.size.toSize()) }.graphicsLayer { alpha = if (land.nameAloft()) 0f else 1f }
}


val LocalLanding = staticCompositionLocalOf<Landing?> { null }

/** The one picture of a page that a card's picture turns into. [content] hears how far it has settled: 1 in place. */
@Composable
fun Lands(modifier: Modifier, shape: Shape = RectangleShape, content: @Composable (settled: () -> Float) -> Unit) {
    val land = LocalLanding.current
    val now by rememberUpdatedState(content)
    if (land != null) DisposableEffect(land, shape) {
        val mine: @Composable (() -> Float) -> Unit = { now(it) }
        land.draw = mine; land.shape = shape
        onDispose { if (land.draw === mine) { land.draw = null; land.rect = null } }
    }
    Box(modifier.onGloballyPositioned { land?.rect = Rect(it.positionInRoot(), it.size.toSize()) }.graphicsLayer { alpha = if (land?.aloft?.invoke() == true) 0f else 1f }.clip(shape)) { CompositionLocalProvider(LocalLandsIn provides land) { content(Settled) } }
}

/** The page's place for its picture, for the picture that stands in it. */
private val LocalLandsIn = staticCompositionLocalOf<Landing?> { null }

private val Settled: () -> Float = { 1f }

/**
 * How a big picture gives way to the page: its left side from [left] and its foot from [foot], in shares of the box. 0 and 1
 * leave them whole. [roof] is how far down it may begin, so that what it is of stands clear below a page's name and tabs.
 */
class Melt(val left: Float = 0f, val foot: Float = 1f, val roof: Float = 0f)

/** The frame of a cinema: how much wider than high Classic shows a film. */
const val CINEMA = 1.85f

/**
 * Where the picture of a film's own page stands in a box of [box] in a look that melts nothing: on paper a plate with the
 * page's own margins, in Classic a cinema's frame from edge to edge. It ends above the name on a phone and stands beside the
 * words, from [words] on, on a wide page. [top] is the room of the clock and the arrow, which paper keeps clear and Classic lies under.
 */
internal fun plate(box: Size, words: Float?, bare: Boolean, top: Float, gutter: Float, name: Float = NAME_AT): Rect {
    if (words == null) {
        val foot = box.height * name - gutter * 1.25f
        val head = top + gutter * 3.5f
        if (!bare) return Rect(gutter, minOf(head, foot - gutter * 6), box.width - gutter, foot)
        // Classic's frame begins at the top edge of the window, under the clock: a black band over it would only be a gap.
        return Rect(0f, 0f, box.width, foot)
    }
    val left = box.width * words
    val right = if (bare) box.width else box.width - gutter
    val head = if (bare) 0f else top + gutter
    val high = minOf((right - left) / (if (bare) CINEMA else 1.5f), box.height * 0.92f - head)
    return Rect(left, head, right, head + high)
}

/** The name on a film's page begins at seven tenths of its picture's box. */
private const val NAME_AT = 0.7f

/** The column of words at the left of a wide picture: how far it reaches, and from which height down, in shares of the box. */
class Words(val to: Float, val top: Float = 0.2f)

/**
 * The big picture of a page. It is moved so that its subject stands in [free], the part of the box no
 * words cover, and melts into the page where [melt] says. The subject is found once on the device. Beside a
 * column of [words] it slides on until nothing with an edge lies under them. [blind] lays the shadow of a
 * window's slats over its far top corner, clear of the subject. As the [plate] of a film's own page it is whole and has edges in a
 * look that melts nothing.
 */
@Composable
fun HeroArt(url: String?, name: String, modifier: Modifier, free: Rect, melt: Melt, grey: Boolean = false, settled: () -> Float = Settled, words: Words? = null, blind: Boolean = false, plate: Boolean = false, onSeen: ((Seen) -> Unit)? = null) {
    var at by remember(url) { mutableStateOf(url?.let { seenOf(it)?.subject ?: if (it.startsWith("demo:")) DemoScenes.subject(it) else null }) }
    var map by remember(url) { mutableStateOf(seenOf(url)?.map) }
    val land = LocalLandsIn.current
    if (land != null) androidx.compose.runtime.SideEffect { land.url = url }
    val lifted = LocalLifted.current
    if (lifted != null) androidx.compose.runtime.SideEffect { lifted.melts = melt.foot < 1f }
    val flight = LocalFlight.current
    // The picture that flies is drawn once, by the page it goes to; the card keeps neither it nor its shade.
    if (flight?.url != null && flight.url == url && LocalFlightFace.current) { Box(modifier); return }
    if (plate && G.framed) return Plate(url, name, modifier, at, grey, words) { s -> if (s.subject != null) at = s.subject; onSeen?.invoke(s) }
    val spareLeft = if (melt.left > 0f) 0.24f else 0f
    // A picture that melts late has nothing to spare at its foot: it would end before its own melt.
    val spareFoot = if (melt.foot < 0.7f) 0.16f else 0f
    // The picture is itself again right after the words, however far it had to move for them.
    fun clear(x: Float, wide: Float): Float = if (words == null) x + wide * melt.left else (wide * (words.to + 0.05f)).coerceIn(x + wide * minOf(0.18f, melt.left), x + wide * melt.left)
    // Where it rests is worked out once for a box, not once for every frame.
    val rests = remember(at, map, words?.to, free, melt.left, melt.foot) { HashMap<Size, Rect>() }
    fun rest(box: Size): Rect = rests.getOrPut(box) { if (words == null) Subject.place(box, HERO, at, free, spareLeft, spareFoot, melt.roof) else Subject.aside(box, HERO, at, map, free, words.to, words.top, spareLeft, spareFoot, roof = melt.roof) }
    fun lie(box: Size): Rect {
        if (flight == null) return rest(box)
        return cropAt(flight.from() ?: Subject.place(box, HERO, null, free), rest(flight.landed() ?: box), flight.k())
    }
    val soft = Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val k = flight?.melt ?: 1f; val pic = lie(size)
        fun dim(a: Float) = Color.Black.copy(alpha = 1f - (1f - a) * k)
        // Where something still stands under the words, as in a photograph full of things, the shade does the work: the picture comes up later and slower.
        val crowd = map?.let { m -> words?.let { w -> (Subject.covered(size, pic, m, w.to, w.top) * 5f).coerceIn(0f, 1f) } } ?: if (words != null) 1f else 0f
        if (melt.left > 0f) { val x = pic.left.coerceAtLeast(0f); drawRect(Brush.horizontalGradient(0f to dim(0f), 0.5f to dim(0.55f - 0.33f * crowd), 0.8f to dim(0.86f - 0.20f * crowd), 1f to Color.Black, startX = x, endX = clear(x, size.width)), blendMode = BlendMode.DstIn) }
        if (pic.top > 0f) drawRect(Brush.verticalGradient(0f to dim(0f), 1f to Color.Black, startY = pic.top, endY = pic.top + pic.height * 0.22f), blendMode = BlendMode.DstIn)
        if (melt.foot < 1f) { val y = minOf(pic.bottom, size.height); val from = size.height * melt.foot - (size.height - y); drawRect(Brush.verticalGradient(0f to Color.Black, 0.6f to dim(0.34f), 1f to dim(0f), startY = from, endY = y), blendMode = BlendMode.DstIn) }
    }
    // Where a picture melts at its left it melts into one dark tone with a breath of the film's own light, never into the
    // aurora: two skies in one picture read as a stain.
    val plain = melt.left > 0f && G.scene == app.aurora.silo.look.Scene.Aurora
    val tone = if (plain) androidx.compose.ui.graphics.lerp(G.ground, Aura.color, if (Aura.on && Aura.lit) 0.07f else 0f) else Color.Transparent
    val cover = if (!plain) Modifier else Modifier.drawBehind {
        val k = settled().coerceIn(0f, 1f)
        drawRect(Brush.verticalGradient(0f to tone.copy(alpha = 0.94f * k), 0.6f to tone.copy(alpha = 0.94f * k), 1f to tone.copy(alpha = 0f)))
    }
    Box(modifier.then(cover).then(if (melt.left > 0f || melt.foot < 1f) soft else Modifier).grey(grey)) {
        Art(url, name, Modifier.layout { m, c ->
            // Asked how large it would be, a picture that fills its place has no size of its own.
            if (!c.hasBoundedWidth || !c.hasBoundedHeight) { val p = m.measure(Constraints.fixed(c.minWidth, c.minHeight)); return@layout layout(p.width, p.height) { p.place(0, 0) } }
            val r = lie(Size(c.maxWidth.toFloat(), c.maxHeight.toFloat()))
            val p = m.measure(Constraints.fixed(r.width.roundToInt(), r.height.roundToInt()))
            layout(c.maxWidth, c.maxHeight) { p.place(r.left.roundToInt(), r.top.roundToInt()) }
        }, placeholder = Color.Transparent, grey = false, onSeen = { s -> if (s.subject != null) at = s.subject; if (s.map != null) map = s.map; onSeen?.invoke(s) })
        if (blind) BlindShadow { box -> lie(box).let { r -> at?.let { Offset(r.left + it.x * r.width, r.top + it.y * r.height) } } }
    }
}

/** The picture of a film's page in a look that melts nothing: whole and clear in its [plate], with clean ground round it. On its way there it fills its box, as the card's picture does. */
@Composable
private fun Plate(url: String?, name: String, modifier: Modifier, at: Offset?, grey: Boolean, words: Words?, onSeen: (Seen) -> Unit) {
    val bare = G.bare
    val top = topRoom()
    val gutter = G.gutter
    val round = if (bare) 0f else with(androidx.compose.ui.platform.LocalDensity.current) { G.rCard.toPx() }
    val red = G.red
    val flight = LocalFlight.current
    fun androidx.compose.ui.unit.Density.rest(box: Size): Rect = plate(flight?.landed() ?: box, words?.to, bare, top.toPx(), gutter.toPx())
    fun androidx.compose.ui.unit.Density.stand(box: Size): Rect = rest(box).let { flight?.frame(it, box) ?: it }
    /** Where the whole picture stands in the box: its crop goes with its frame. */
    fun androidx.compose.ui.unit.Density.whole(box: Size): Rect {
        fun within(r: Rect, spot: Offset?) = Subject.place(r.size, HERO, spot, Rect(0.3f, 0.25f, 0.7f, 0.7f)).translate(r.topLeft)
        val end = within(rest(box), at)
        return if (flight == null) end else cropAt(flight.from() ?: within(Rect(Offset.Zero, box), null), end, flight.k())
    }
    Box(modifier.grey(grey).then(if (!bare) Modifier else Modifier.drawBehind { val r = stand(size); drawRect(red, Offset(r.left, r.bottom), Size(r.width, RULE * density), alpha = flight?.k?.invoke()?.coerceIn(0f, 1f) ?: 1f) })) {
        Art(url, name, Modifier.layout { m, c ->
            val box = Size(c.maxWidth.toFloat(), c.maxHeight.toFloat()); val r = stand(box); val inside = whole(box).translate(-r.topLeft)
            val p = m.measure(Constraints.fixed(inside.width.roundToInt(), inside.height.roundToInt()))
            layout(c.maxWidth, c.maxHeight) { p.placeWithLayer((r.left + inside.left).roundToInt(), (r.top + inside.top).roundToInt()) { clip = true; shape = Window(Rect(Offset(-inside.left, -inside.top), r.size), round) } }
        }, placeholder = Color.Transparent, grey = false, onSeen = onSeen)
    }
}

/** How thick Classic's red rule is, in dp. */
internal const val RULE = 3f

/** A round-cornered opening at [at] in what it is cut out of. */
private data class Window(val at: Rect, val round: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density) =
        androidx.compose.ui.graphics.Outline.Rounded(androidx.compose.ui.geometry.RoundRect(at, androidx.compose.ui.geometry.CornerRadius(round)))
}

/** The shape of a film's own picture. */
private const val HERO = 16f / 9f

/** Black and white, all of it or none. */
fun Modifier.grey(on: Boolean = true): Modifier = if (!on) this else grey { 1f }

/** Black and white by [much], 0 to 1, read as it draws. */
fun Modifier.grey(much: () -> Float): Modifier = drawWithContent {
    val g = much()
    if (g <= 0.01f) drawContent() else {
        val p = Paint().apply { colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1f - g) }) }
        drawContext.canvas.saveLayer(Rect(Offset.Zero, size), p)
        drawContent()
        drawContext.canvas.restore()
    }
}

/** In a black and white look every picture is grey, and the one under a finger comes into colour. */
@Composable
fun Modifier.ink(l: Lift? = null): Modifier {
    if (!G.mono) return this
    if (l == null) return grey()
    val g by animateFloatAsState(if (l.down) 0f else 1f, tween(Motion.QUICK), label = "ink")
    return grey { g }
}

