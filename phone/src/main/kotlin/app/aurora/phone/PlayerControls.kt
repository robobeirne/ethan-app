package app.aurora.phone

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.CastMember
import app.aurora.silo.Chapter
import app.aurora.silo.Trickplay
import app.aurora.touch.Art
import app.aurora.touch.Avatar
import app.aurora.touch.design.G
import app.aurora.touch.design.Icons
import app.aurora.touch.design.LocalStill
import app.aurora.touch.design.Motion
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.design.notch

/*
 * The phone player's own controls, drawn in the app's look in place of Media3's stock bar. The layout
 * follows the phone players people know: close and title at the top, play and the two jumps in the
 * middle where both thumbs reach, the time bar and three buttons with words along the bottom, plain marks in the corners.
 * All that is used less stands behind More, with its word and what it is set to. A tap shows or
 * hides them, a double tap on either side jumps, and a pinch switches the picture between Fit and Fill.
 */

/** What the controls show. The activity reads it from the player. */
data class ChromeState(
    /** The film, or the series an episode belongs to. */
    val title: String,
    /** The line under it: "S1:E1", the episode's name and when it ends. */
    val detail: String? = null,
    val playing: Boolean = false,
    val loading: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val bufferedMs: Long = 0,
    val fill: Boolean = false,
    val speed: Float = 1f,
    val backSeconds: Int = 10,
    val forwardSeconds: Int = 30,
    /** An episode: offers the next one. */
    val episode: Boolean = false,
    /** False once the server has said that this is the last one: a button that leads nowhere is not shown. */
    val hasNext: Boolean = true,
    /** The film's own chapters. A file with one or none gets no button. */
    val chapters: List<Chapter> = emptyList(),
    /** What the sleep timer says, or null while it is off. */
    val sleep: String? = null,
    /** Who plays in it, shown while the film is paused. */
    val faces: List<CastMember> = emptyList(),
    /** Small pictures along the time bar, when the server made them. */
    val trick: Trickplay? = null,
    /** The film's colours, start to end, as the time bar's backdrop. */
    val barcode: app.aurora.silo.titles.Barcode? = null,
    /** What the server cut off the front of this stream: the pictures count from the start of the film. */
    val trickOffsetMs: Long = 0,
    /** The whole address of a picture the server names by its path. */
    val picture: (String?) -> String? = { it },
    /** The phone can carry on in a small window. */
    val smallWindow: Boolean = false,
    /** Other titles can be opened from here: not in a channel or a shuffle. */
    val others: Boolean = true,
    /** The film's own lettering. It stands in place of the name while the film rests. */
    val logo: String? = null,
    /** "1080p": what arrives now. Null for a title kept on this device, which has one quality only. */
    val quality: String? = null,
    /** The screen was laid on its side by a tap, not by the hand: a tap also stands it up again. */
    val laid: Boolean = false,
    /** Moments, Find a line and Listen, and the moments along the time bar. Null: none of them. */
    val places: PlaceTools? = null,
    /** "IMDb 8.3, series average 8.5" for the episode that plays. Shown while it is paused. */
    val score: String? = null,
) {
    /** The chapter playing now, by its place in the list. */
    val chapterNow: Int get() = chapters.indexOfLast { positionMs >= (it.start * 1000).toLong() }
}

/** One line in the sound or subtitle list. [part]: forced subtitles, which show foreign speech and signs alone. */
data class TrackChoice(val label: String, val chosen: Boolean, val described: Boolean = false, val language: String? = null, val part: Boolean = false, val pick: () -> Unit)

enum class ChromePanel(val title: String) {
    Tracks("Sound and subtitles"), Quality("Quality"), Chapters("Chapters"), Speed("Speed"), Episodes("Episodes"), Others("More to watch"), Sleep("Sleep timer"),
    Look("How subtitles look"), Timing("Subtitle timing"), Find("Find subtitles"), Cast("Who is in it"), More("More"), Moments("Moments"), Lines(app.aurora.silo.lounge.Quotes.TITLE),
}

/** The player's buttons, as callbacks. */
class ChromeActions(
    val close: () -> Unit = {},
    val playPause: () -> Unit = {},
    val back: () -> Unit = {},
    val forward: () -> Unit = {},
    val seekTo: (Long) -> Unit = {},
    val setFill: (Boolean) -> Unit = {},
    val setSpeed: (Float) -> Unit = {},
    val next: () -> Unit = {},
    val lock: () -> Unit = {},
    val smallWindow: () -> Unit = {},
    /** From an upright screen to one that lies on its side, and back. */
    val lay: (Boolean) -> Unit = {},
    /** A finger drawn up or down the picture: the left half is light, the right half sound. [by] is a share of the height, up is more. */
    val level: (left: Boolean, by: Float) -> Unit = { _, _ -> },
    val levelDone: () -> Unit = {},
    /** Held down on the picture: twice the speed until the finger lifts. */
    val hold: (Boolean) -> Unit = {},
    /** Any touch on the controls: the hide timer starts again. */
    val poke: () -> Unit = {},
    /** The subtitles button held down: the last ones on again, or off. */
    val subtitles: () -> Unit = {},
)

/** What the list of subtitles calls none. */
internal const val OFF = "Off"

/** Which subtitles were on before they went off, so that one step brings the same ones back. */
internal object LastSubtitles {
    private var label: String? = null
    fun forget() { label = null }
    /** Off when some are on; else the last ones, else full ones in the viewer's own language, [mine], else the first full ones there are. False when there is nothing to turn on. */
    fun turn(all: List<TrackChoice>, mine: String? = null): Boolean {
        val on = all.firstOrNull { it.chosen && it.label != OFF }
        if (on != null) { label = on.label; all.firstOrNull { it.label == OFF }?.pick?.invoke(); return true }
        val some = all.filter { it.label != OFF }
        val full = some.filter { !it.part }
        (some.firstOrNull { it.label == label } ?: full.firstOrNull { app.aurora.silo.lounge.SubtitleRules.same(it.language, mine) } ?: full.firstOrNull() ?: some.firstOrNull() ?: return false).pick()
        return true
    }
}

/** Speeds offered, as on the TV. */
val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

fun speedText(s: Float): String = if (s == 1f) "Normal" else (if (s % 1f == 0f) s.toInt().toString() else s.toString().trimEnd('0')) + "×"

/** "1:02:05" or "4:09". */
fun clockText(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "$h:${m.toString().padStart(2, '0')}:${sec.toString().padStart(2, '0')}" else "$m:${sec.toString().padStart(2, '0')}"
}

/** How long after a jump the next single tap at the same side still jumps. */
private const val RUN_MS = 700L

/**
 * The picture's touch layer: under the controls, over the video. A tap runs [toggle]. A double tap at
 * a side jumps, and each quick tap after it jumps again. A pinch out fills the screen, a pinch in
 * fits the whole picture. A finger drawn up or down sets the light on the left half and the sound on
 * the right; one held down plays at twice the speed.
 */
fun Modifier.pictureGestures(filled: () -> Boolean, toggle: () -> Unit, actions: ChromeActions): Modifier = this
    .pointerInput(Unit) {
        var left = false
        var counts = false
        detectVerticalDragGestures(
            // The edges belong to the device: its own bars come in from there.
            onDragStart = { at -> left = at.x < size.width / 2f; counts = at.y > size.height * 0.1f && at.y < size.height * 0.92f },
            onDragEnd = { if (counts) actions.levelDone() }, onDragCancel = { if (counts) actions.levelDone() },
        ) { change, by -> if (counts && !change.isConsumed) { change.consume(); actions.level(left, -by / (size.height * 0.75f)) } }
    }
    .pointerInput(Unit) {
        var run = 0 // -1 while taps go back, 1 while they go on
        var last = 0L
        fun jump(side: Int, at: Long) { run = side; last = at; if (side < 0) actions.back() else actions.forward() }
        awaitEachGesture {
            val down = awaitFirstDown()
            val side = when { down.position.x < size.width / 3f -> -1; down.position.x > size.width * 2f / 3f -> 1; else -> 0 }
            val goesOn = run != 0 && side == run && down.uptimeMillis - last <= RUN_MS
            run = 0
            var held = false
            val up = try { withTimeout(viewConfiguration.longPressTimeoutMillis) { waitForUpOrCancellation() } } catch (_: PointerEventTimeoutCancellationException) { held = true; null }
            if (held) {
                actions.hold(true)
                try { do { val e = awaitPointerEvent() } while (e.changes.any { it.pressed }) } finally { actions.hold(false) }
                return@awaitEachGesture
            }
            if (up == null) return@awaitEachGesture
            up.consume()
            when {
                goesOn -> jump(side, up.uptimeMillis)
                // Nothing to wait for in the middle: the answer comes at once.
                side == 0 -> toggle()
                else -> {
                    val second = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) { awaitFirstDown() }
                    if (second == null) toggle()
                    else waitForUpOrCancellation()?.let { it.consume(); jump(side, it.uptimeMillis) }
                }
            }
        }
    }
    .pointerInput(Unit) {
        // Inner to the tap detector, so it sees the fingers first and claims a pinch before it reads as a tap.
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var zoom = 1f
            var pinched = false
            do {
                val e = awaitPointerEvent()
                if (e.changes.count { it.pressed } >= 2) {
                    pinched = true
                    zoom *= e.calculateZoom()
                    e.changes.forEach { it.consume() }
                }
            } while (e.changes.any { it.pressed })
            if (pinched) {
                val fill = filled()
                if (zoom > 1.12f && !fill) actions.setFill(true)
                if (zoom < 0.89f && fill) actions.setFill(false)
            }
        }
    }

/** Every line starts and ends here: the cross, the clock and the first button share one edge. */
internal val EDGE = 20.dp

/** What a thumb needs: a phone in two hands, or a tablet that is held further away. */
internal class Reach(val big: Boolean) {
    val play = if (big) 116.dp else 80.dp
    val jump = if (big) 96.dp else 64.dp
    val arrow = if (big) 66.dp else 42.dp
    val gap = if (big) 72.dp else 56.dp
    val button = if (big) 56.dp else 48.dp
    val icon = if (big) 26.dp else 22.dp
    val edge = if (big) 32.dp else EDGE
}

/** Drawn over the picture while the bars stand: one even shade, deeper at the edges and in the middle, so that white marks read on snow without a plate behind each. */
private fun DrawScope.shades(rests: Boolean) {
    drawRect(Color(0x57000000))
    // Resting, the lettering and the faces stand lower than one line of words: the shade follows them down.
    val down = size.height * if (rests) 0.44f else 0.34f
    drawRect(Brush.verticalGradient(0f to Color(0xB8000000), 0.45f to Color(if (rests) 0x99000000 else 0x73000000), 0.75f to Color(0x2E000000), 1f to Color.Transparent, endY = down), size = Size(size.width, down))
    val from = size.height * 0.52f
    drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.45f to Color(0x73000000), 1f to Color(0xD9000000), startY = from, endY = size.height), topLeft = Offset(0f, from), size = Size(size.width, size.height - from))
    val r = size.width * 0.34f
    scale(1f, 0.62f, center) { drawCircle(Brush.radialGradient(0f to Color(0x66000000), 0.52f to Color(0x61000000), 0.75f to Color(0x2E000000), 0.9f to Color(0x0D000000), 1f to Color.Transparent, center = center, radius = r), r) }
}

/** The bars over the picture. The panel is apart, so cards such as Next Up sit between the two. */
@Composable
fun PlayerControls(state: ChromeState, visible: Boolean, actions: ChromeActions, onPanel: (ChromePanel?) -> Unit) {
    var scrubbing by remember { mutableStateOf(false) }
    val still = LocalStill.current
    val come = animateFloatAsState(if (visible) 1f else 0f, if (still) tween(Motion.QUICK) else spring(0.86f, 900f), label = "bars")
    val now by rememberUpdatedState(visible)
    val there by remember { derivedStateOf { now || come.value > 0.01f } }
    if (!there) return
    // While the thumb moves the time, the small picture has the middle to itself.
    val calm by animateFloatAsState(if (scrubbing) 0f else 1f, label = "calm")
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = come.value.coerceIn(0f, 1f) }.drawBehind { shades(!state.playing && !state.loading) })
        val reach = Reach(maxWidth >= 1000.dp && maxHeight >= 600.dp)
        // The bars come from the edges they live at. [way] is -1 for the top, 1 for the bottom.
        fun Modifier.slides(way: Int) = graphicsLayer { val a = come.value; alpha = a.coerceIn(0f, 1f) * if (way < 0) calm else 1f; if (!still) translationY = (1f - a) * way * 56.dp.toPx() }
        TopBar(state, actions, onPanel, reach, Modifier.align(Alignment.TopStart).slides(-1))
        Middle(state, actions, reach, maxWidth < 560.dp, Modifier.align(Alignment.Center).graphicsLayer { val a = come.value; alpha = a.coerceIn(0f, 1f) * calm; if (!still) { val s = 0.92f + 0.08f * a; scaleX = s; scaleY = s } })
        BottomBar(state, actions, onPanel, reach, Modifier.align(Alignment.BottomCenter).slides(1)) { scrubbing = it }
    }
}

@Composable
private fun TopBar(state: ChromeState, actions: ChromeActions, onPanel: (ChromePanel?) -> Unit, reach: Reach, modifier: Modifier) {
    val rests = !state.playing && !state.loading
    Column(modifier.fillMaxWidth().safeDrawingPadding().padding(top = if (reach.big) 16.dp else 8.dp)) {
        Row(
            // The marks sit 11 dp inside their touch targets.
            Modifier.fillMaxWidth().padding(horizontal = reach.edge - 11.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RoundButton(Icons.close, "Close the player", reach.button, onClick = actions.close)
            // The film carries its own lettering, at one size and in one place whether it plays or rests.
            Column(Modifier.weight(1f).heightIn(min = reach.button), verticalArrangement = Arrangement.Center) {
                if (state.logo != null) Art(
                    state.logo, state.title, Modifier.widthIn(max = if (reach.big) 340.dp else 220.dp).fillMaxWidth().height(if (reach.big) 56.dp else 40.dp).semantics { contentDescription = state.title },
                    scale = ContentScale.Fit, alignment = Alignment.BottomStart, placeholder = Color.Transparent, logo = true,
                ) else T(state.title, if (reach.big) Type.lead else Type.title, color = G.ink, maxLines = 1)
                state.detail?.let { T(it, if (reach.big) Type.meta else Type.caption, Modifier.padding(top = if (state.logo != null) 4.dp else 0.dp), color = G.inkDim, maxLines = 1) }
                state.score?.takeIf { !state.playing && !state.loading }?.let { T(it, Type.caption, color = G.inkDim, maxLines = 1) }
            }
            Corner(state, actions, reach.button, stands = state.laid)
        }
        // Resting, the page answers the question people pause for.
        AnimatedVisibility(rests && state.faces.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
            FacesLine(state, Modifier.padding(start = reach.edge - 8.dp, top = 8.dp), onPanel)
        }
    }
}

/** The first faces in a row, and their names. Opens the whole cast. */
@Composable
internal fun FacesLine(state: ChromeState, modifier: Modifier, onPanel: (ChromePanel?) -> Unit) {
    val spot = remember { Spot(high = true) }
    fun open() { spot.mark(); onPanel(ChromePanel.Cast) }
    Row(
        modifier.then(spot.here).clip(RoundedCornerShape(G.rPanel)).clickable(role = Role.Button) { open() }
            .clearAndSetSemantics { contentDescription = "Who is in it"; role = Role.Button; onClick { open(); true } }.padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        state.faces.take(4).forEachIndexed { i, f ->
            Box(Modifier.offset(x = (-10 * i).dp).size(40.dp).clip(CircleShape).background(Color(0xFF101012)).padding(2.dp)) { Avatar(f.name, state.picture(f.photoUrl), 36) }
        }
        val shift = -10 * (minOf(state.faces.size, 4) - 1)
        Column(Modifier.offset(x = shift.dp).padding(start = 8.dp)) {
            T("Who is in it", Type.label, color = G.ink, maxLines = 1)
            T(state.faces.take(3).joinToString(", ") { it.name }, Type.caption, color = G.inkDim, maxLines = 1)
        }
    }
}

/** The marks that change how the phone holds the film: upright again, the small window, the lock. Everybody knows them, so they go without words. */
@Composable
internal fun Corner(state: ChromeState, actions: ChromeActions, size: Dp, stands: Boolean = false) = Row {
    if (stands) RoundButton(Icons.phone, "Hold upright", size) { actions.lay(false) }
    if (state.smallWindow) RoundButton(Icons.pip, "Small window", size, onClick = actions.smallWindow)
    RoundButton(Icons.lock, "Lock the screen", size, onClick = actions.lock)
}

@Composable
private fun Middle(state: ChromeState, actions: ChromeActions, reach: Reach, tight: Boolean, modifier: Modifier) =
    Transport(state, actions, reach.play, reach.jump, reach.arrow, if (tight) 24.dp else reach.gap, modifier)

/** Behind a mark that lies on a still picture: white on it reads at 4.5 to 1 on snow, and on a dark scene nobody sees it. */
internal val MARK_BACK = Color(0x99000000)

/** Play between the two jumps. [solid] makes play the page's one filled button, as Play is on every other page. */
@Composable
internal fun Transport(state: ChromeState, actions: ChromeActions, play: Dp, jump: Dp, arrow: Dp, gap: Dp, modifier: Modifier, solid: Boolean = false) {
    val ink = if (solid) G.onMain else G.ink
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap)) {
        JumpButton(state.backSeconds, forward = false, jump, arrow, onClick = actions.back)
        // While the stream loads, a ring takes the icon's place. The buttons stay: a second tap on a jump must count.
        val name = if (state.playing || state.loading) "Pause" else "Play"
        Box(
            Modifier.size(play).clip(CircleShape).then(if (solid) Modifier.background(G.main) else Modifier).clickable(role = Role.Button, onClickLabel = name) { actions.playPause() }
                .semantics { contentDescription = name; if (state.loading) stateDescription = "Loading" },
            contentAlignment = Alignment.Center,
        ) {
            if (state.loading) CircularProgressIndicator(Modifier.size(play * 0.6f), color = ink, strokeWidth = 3.dp)
            else Icon(if (state.playing) Icons.pause else Icons.play, null, Modifier.size(play * if (solid) 0.5f else 0.76f), tint = ink)
        }
        JumpButton(state.forwardSeconds, forward = true, jump, arrow, onClick = actions.forward)
    }
}

/** A thin round arrow with the seconds inside, mirrored for back. */
@Composable
internal fun JumpButton(seconds: Int, forward: Boolean, size: Dp, arrow: Dp, onClick: () -> Unit) {
    val name = if (forward) "Forward $seconds seconds" else "Back $seconds seconds"
    val ink = G.ink
    Box(
        Modifier.size(size).clip(CircleShape).clickable(role = Role.Button, onClickLabel = name, onClick = onClick)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(arrow)) {
            val k = this.size.minDimension / 42.dp.toPx()
            val w = 2.25.dp.toPx() * k
            val head = 5.dp.toPx() * k
            val r = this.size.minDimension / 2 - head
            scale(if (forward) 1f else -1f, 1f) {
                drawArc(
                    ink, startAngle = -38f, sweepAngle = 308f, useCenter = false,
                    topLeft = Offset(center.x - r, center.y - r), size = Size(r * 2, r * 2), style = Stroke(w, cap = StrokeCap.Round),
                )
                val top = center.y - r
                val tip = Path().apply {
                    moveTo(center.x - head * 0.35f, top - head)
                    lineTo(center.x + head * 0.65f, top)
                    lineTo(center.x - head * 0.35f, top + head)
                }
                drawPath(tip, ink, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        T(seconds.toString(), Type.label, color = G.ink, size = if (arrow > 60.dp) 20.sp else if (arrow > 48.dp) 16.sp else 14.sp, weight = FontWeight.SemiBold)
    }
}

/**
 * A clock that keeps still while it runs. The seconds stand in cells as wide as the widest digit, so
 * the digits are the same as everywhere else on the page: the letters' own even digits carry a slashed nought.
 */
@Composable
internal fun Digits(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val cell = remember(style, density) { with(density) { (0..9).maxOf { measurer.measure("$it", style).size.width }.toDp() } }
    Row(modifier.clearAndSetSemantics { contentDescription = text }) {
        val seconds = text.lastIndexOf(':')
        T(text.take(seconds + 1), style, color = color, maxLines = 1)
        text.drop(seconds + 1).forEach { c -> if (c.isDigit()) Box(Modifier.width(cell), contentAlignment = Alignment.Center) { T("$c", style, color = color, maxLines = 1) } else T("$c", style, color = color, maxLines = 1) }
    }
}

@Composable
private fun BottomBar(state: ChromeState, actions: ChromeActions, onPanel: (ChromePanel?) -> Unit, reach: Reach, modifier: Modifier, onScrub: (Boolean) -> Unit) {
    val clock = (if (reach.big) Type.title else Type.label).copy(fontWeight = FontWeight.Medium)
    Column(modifier.fillMaxWidth().safeDrawingPadding().padding(bottom = if (reach.big) 16.dp else 8.dp)) {
        Row(
            Modifier.padding(horizontal = reach.edge), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Digits(clockText(state.positionMs), clock, G.ink)
            TimeBar(state, actions, Modifier.weight(1f), onScrub)
            Digits("-" + clockText((state.durationMs - state.positionMs).coerceAtLeast(0)), clock, G.inkDim)
        }
        BoxWithConstraints(Modifier.fillMaxWidth().padding(start = reach.edge - BUTTON_PAD, end = reach.edge - 11.dp)) { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val gap = if (reach.big) 16.dp else 8.dp
            val tools = barTools(state, actions, onPanel)
            // What does not fit whole stands behind More. A narrow window takes the short words first.
            val measurer = rememberTextMeasurer(); val density = LocalDensity.current
            val style = (if (reach.big) Type.title else Type.label).copy(fontWeight = FontWeight.Medium)
            fun wide(t: String): Dp = with(density) { measurer.measure(t, style, maxLines = 1).size.width.toDp() } + reach.icon + 8.dp + BUTTON_PAD * 2 + gap
            val left = this@BoxWithConstraints.maxWidth - reach.button * 2
            val brief = tools.filter { it.first }.fold(0.dp) { x, t -> x + wide(t.text) } > left
            var sum = 0.dp
            val shown = tools.filter { it.first || it.lit }.takeWhile { sum += wide(it.said(brief)); sum <= left }
            val rest = tools - shown.toSet()
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(gap)) {
                shown.forEach { t -> BarButton(t.said(brief), t.icon, t.label, reach, lit = t.lit, hold = t.hold, onClick = t.run) }
            }
            MoreButton(rest, reach.button, onPanel)
            // The picture's size keeps the corner where phone players put it. A tap says in the middle of the screen what it did.
            RoundButton(if (state.fill) Icons.shrink else Icons.grow, if (state.fill) "Fit screen" else "Fill screen", reach.button) { actions.setFill(!state.fill) }
        } }
    }
}

/** The way to everything that is used less. It wears the accent while something behind it is in force. */
@Composable
private fun MoreButton(rest: List<Tool>, size: Dp, onPanel: (ChromePanel?) -> Unit) {
    if (rest.isEmpty()) return
    val spot = remember { Spot(high = false) }
    RoundButton(Icons.more, "More buttons", size, spot.here, if (rest.any { it.lit }) G.accent else G.ink) { spot.mark(); PanelFrom.rest = rest.map { it.text }; onPanel(ChromePanel.More) }
}

/**
 * One button of the lower bar, or one line behind More. [first]: it stands in the bar. [now] is what it is set to, said beside
 * it behind More. [lit]: it is in force, so it comes out from behind More and says so itself.
 */
internal class Tool(
    val text: String, val icon: ImageVector, val label: String? = null, val now: String? = null, val lit: Boolean = false, val first: Boolean = false,
    /** For a place too narrow for [text]. */
    val short: String = text, val hold: Pair<String, () -> Unit>? = null, val run: () -> Unit,
) {
    fun said(brief: Boolean): String = if (lit && now != null) now else if (brief) short else text
}

/** The player's tools, the most used first. The sound has a line of its own behind More where the bar has room for the word "Subtitles" alone. */
internal fun barTools(state: ChromeState, actions: ChromeActions, onPanel: (ChromePanel?) -> Unit): List<Tool> = buildList {
    add(Tool("Sound and subtitles", Icons.subtitles, first = true, short = "Subtitles", hold = "Subtitles on or off" to actions.subtitles) { PanelFrom.sound = false; onPanel(ChromePanel.Tracks) })
    if (state.episode) add(Tool("Episodes", Icons.episodes, first = true) { onPanel(ChromePanel.Episodes) })
    else if (state.others) add(Tool("More to watch", Icons.episodes, first = true, short = "Similar") { onPanel(ChromePanel.Others) })
    if (state.episode && state.hasNext) add(Tool("Next", Icons.next, "Next episode", first = true, run = actions.next))
    // A film has no next episode: its chapters stand there.
    if (state.chapters.size > 1) add(Tool("Chapters", Icons.chapters, now = state.chapters.getOrNull(state.chapterNow)?.title?.takeIf { it.isNotBlank() }, first = !state.episode) { onPanel(ChromePanel.Chapters) })
    state.quality?.let { q -> add(Tool("Quality", Icons.layers, "Quality, now $q", q) { onPanel(ChromePanel.Quality) }) }
    add(Tool("Speed", Icons.speed, "Speed: ${speedText(state.speed)}", speedText(state.speed), lit = state.speed != 1f) { onPanel(ChromePanel.Speed) })
    add(Tool("Sleep timer", Icons.moon, "Sleep timer" + (state.sleep?.let { ", $it" } ?: ""), state.sleep ?: OFF, lit = state.sleep != null) { onPanel(ChromePanel.Sleep) })
    addAll(placeTools(state, onPanel))
}

/** The sound, for a bar that says "Subtitles" alone. It opens the same sheet at its other part. */
internal fun soundTool(onPanel: (ChromePanel?) -> Unit) = Tool("Sound", Icons.sound) { PanelFrom.sound = true; onPanel(ChromePanel.Tracks) }

private val BUTTON_PAD = 10.dp

/** Remembers where a button stands, so the panel it opens rises beside it. */
internal class Spot(private val high: Boolean) {
    private var at: LayoutCoordinates? = null
    val here: Modifier = Modifier.onGloballyPositioned { at = it }
    fun mark() { at?.takeIf { it.isAttached }?.boundsInRoot()?.let { PanelFrom.take(it.center.x, high) } }
}

/** A labelled button on a bar, tall enough for a thumb. */
@Composable
internal fun BarButton(text: String, icon: ImageVector, label: String? = null, reach: Reach = Reach(false), lit: Boolean = false, hold: Pair<String, () -> Unit>? = null, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val spot = remember { Spot(high = false) }
    Row(
        Modifier.then(spot.here).height(reach.button).clip(RoundedCornerShape(G.rPanel)).combinedClickable(role = Role.Button, onLongClickLabel = hold?.first, onLongClick = hold?.let { h -> { haptic.notch(); h.second() } }) { spot.mark(); onClick() }
            .semantics { contentDescription = label ?: text }
            .padding(horizontal = BUTTON_PAD),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, Modifier.size(reach.icon), tint = if (lit) G.accent else G.ink)
        T(text, if (reach.big) Type.title else Type.label, color = if (lit) G.accent else G.ink, maxLines = 1, weight = FontWeight.Medium)
    }
}

@Composable
internal fun RoundButton(icon: ImageVector, name: String, size: Dp, modifier: Modifier = Modifier, tint: Color = G.ink, onClick: () -> Unit) {
    Box(
        modifier.size(size).clip(CircleShape).clickable(role = Role.Button, onClickLabel = name, onClick = onClick).semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(size * 0.54f), tint = tint) }
}

/** The time bar: white for what has played, a lighter one for what is loaded, and a thumb to drag. */
@Composable
internal fun TimeBar(state: ChromeState, actions: ChromeActions, modifier: Modifier, onScrub: (Boolean) -> Unit) {
    val haptic = LocalHapticFeedback.current
    var width by remember { mutableStateOf(IntSize.Zero) }
    var drag by remember { mutableStateOf<Float?>(null) }
    val dur = state.durationMs.coerceAtLeast(1)
    val played = drag ?: (state.positionMs.toFloat() / dur).coerceIn(0f, 1f)
    val loaded = (state.bufferedMs.toFloat() / dur).coerceIn(0f, 1f)
    fun at(x: Float) = (x / width.width.coerceAtLeast(1)).coerceIn(0f, 1f)
    Box(
        modifier.height(48.dp).onSizeChanged { width = it }
            .pointerInput(dur) {
                detectTapGestures { o -> actions.poke(); actions.seekTo((at(o.x) * dur).toLong()) }
            }
            .pointerInput(dur) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> drag = at(o.x); onScrub(true); haptic.notch(); actions.poke() },
                    onDragEnd = { drag?.let { actions.seekTo((it * dur).toLong()) }; drag = null; onScrub(false) },
                    onDragCancel = { drag = null; onScrub(false) },
                ) { change, _ ->
                    change.consume()
                    val before = drag ?: 0f
                    val now = at(change.position.x)
                    // A small knock at each chapter: the thumb feels where scenes begin.
                    if (state.chapters.size > 1 && state.chapters.any { c -> (c.start * 1000 / dur).toFloat().let { it > minOf(before, now) && it <= maxOf(before, now) } }) haptic.notch()
                    drag = now
                    actions.poke()
                }
            }
            .semantics {
                contentDescription = "Time bar"
                stateDescription = "${clockText(state.positionMs)} of ${clockText(state.durationMs)}"
                progressBarRangeInfo = ProgressBarRangeInfo(played, 0f..1f)
                setProgress { v -> actions.seekTo((v.coerceIn(0f, 1f) * dur).toLong()); true }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val h = if (drag != null) 6.dp else 4.dp
        state.barcode?.let { app.aurora.touch.BarcodeStrip(it, Modifier.fillMaxWidth().height(16.dp), dim = 0.85f) }
        Box(Modifier.fillMaxWidth().height(h).clip(RoundedCornerShape(h)).background(Color(0x40FFFFFF)))
        Box(Modifier.fillMaxWidth(loaded).height(h).clip(RoundedCornerShape(h)).background(Color(0x66FFFFFF)))
        Box(Modifier.fillMaxWidth(played).height(h).clip(RoundedCornerShape(h)).background(Color.White))
        // The chapters part the bar.
        if (state.chapters.size in 2..60) Canvas(Modifier.fillMaxWidth().height(h)) {
            state.chapters.drop(1).forEach { c -> val x = (c.start * 1000 / dur).toFloat() * size.width; drawRect(Color(0xFF101012), Offset(x - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height)) }
        }
        state.places?.let { MomentTicks(it.ticks) }
        val thumb = if (drag != null) 20.dp else 14.dp
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            Box(Modifier.offset(x = maxWidth * played - thumb / 2).size(thumb).clip(CircleShape).background(G.ink))
        }
        drag?.let { f ->
            val ms = (f * dur).toLong()
            val tile = state.trick?.locate(ms + state.trickOffsetMs)
            val chapter = state.chapters.takeIf { it.size > 1 }?.lastOrNull { ms >= (it.start * 1000).toLong() }?.title?.takeIf { it.isNotBlank() }
            // Drawn above the bar and out of its 48 dp, wherever the thumb is.
            Layout({
                Column(Modifier.width(if (tile != null) TRICK_W else 120.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (tile != null) TrickThumb(state.trick, tile, Modifier.clip(RoundedCornerShape(G.rCard)).border(2.dp, G.ink, RoundedCornerShape(G.rCard)), state.picture)
                    chapter?.let { T(it, Type.caption, color = G.ink, maxLines = 1, shadow = true) }
                    T(clockText(ms), Type.label, color = Color.Black, maxLines = 1, modifier = Modifier.clip(RoundedCornerShape(G.rSmall)).background(G.ink).padding(horizontal = 8.dp, vertical = 4.dp))
                }
            }, Modifier.fillMaxWidth()) { m, c ->
                val p = m.first().measure(Constraints())
                layout(c.maxWidth, 0) { p.place(((c.maxWidth * f).toInt() - p.width / 2).coerceIn(0, (c.maxWidth - p.width).coerceAtLeast(0)), -p.height - 18.dp.roundToPx()) }
            }
        }
    }
}

/** A short line in the middle of the screen after a pinch or a double tap: "Fill", "+30 s". */
@Composable
fun Flash(text: String?, modifier: Modifier) {
    AnimatedVisibility(text != null, modifier, enter = fadeIn(), exit = fadeOut()) {
        T(
            text.orEmpty(), Type.label, color = G.ink, maxLines = 1,
            modifier = Modifier.clip(RoundedCornerShape(G.rPanel)).background(Color(0xB3101012)).padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}
