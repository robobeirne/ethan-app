package app.aurora.phone

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.Constraints
import app.aurora.silo.CastMember
import app.aurora.silo.Trickplay
import app.aurora.silo.lounge.SubtitleDelay
import app.aurora.touch.Avatar
import app.aurora.touch.design.notch
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.Chapter
import app.aurora.touch.design.G
import app.aurora.touch.design.T
import app.aurora.touch.design.Type

/*
 * The phone player's own controls, drawn in the app's look in place of Media3's stock bar. The layout
 * follows the phone players people know: close and title at the top, play and the two jumps in the
 * middle where both thumbs reach, the time bar and labelled buttons along the bottom, the picture's size in the corner. A tap shows or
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
    /** The film's own chapters. A file with one or none gets no button. */
    val chapters: List<Chapter> = emptyList(),
    /** What the sleep timer says, or null while it is off. */
    val sleep: String? = null,
    /** Who plays in it, shown while the film is paused. */
    val faces: List<CastMember> = emptyList(),
    /** Small pictures along the time bar, when the server made them. */
    val trick: Trickplay? = null,
    /** What the server cut off the front of this stream: the pictures count from the start of the film. */
    val trickOffsetMs: Long = 0,
    /** The whole address of a picture the server names by its path. */
    val picture: (String?) -> String? = { it },
    /** The phone can carry on in a small window. */
    val smallWindow: Boolean = false,
    /** Other titles can be opened from here: not in a channel or a shuffle. */
    val others: Boolean = true,
) {
    /** The chapter playing now, by its place in the list. */
    val chapterNow: Int get() = chapters.indexOfLast { positionMs >= (it.start * 1000).toLong() }
}

/** One line in the sound or subtitle list. */
data class TrackChoice(val label: String, val chosen: Boolean, val described: Boolean = false, val pick: () -> Unit)

enum class ChromePanel(val title: String) {
    Tracks("Sound and subtitles"), Chapters("Chapters"), Speed("Speed"), Episodes("Episodes"), Others("More to watch"), Sleep("Sleep timer"),
    Look("How subtitles look"), Timing("Subtitle timing"), Find("Find subtitles"), Cast("Who is in it"),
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
    /** A finger drawn up or down the picture: the left half is light, the right half sound. [by] is a share of the height, up is more. */
    val level: (left: Boolean, by: Float) -> Unit = { _, _ -> },
    val levelDone: () -> Unit = {},
    /** Held down on the picture: twice the speed until the finger lifts. */
    val hold: (Boolean) -> Unit = {},
    /** Any touch on the controls: the hide timer starts again. */
    val poke: () -> Unit = {},
)

/** Speeds offered, as on the TV. */
val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

fun speedText(s: Float): String = if (s == 1f) "Normal" else (if (s % 1f == 0f) s.toInt().toString() else s.toString().trimEnd('0')) + "×"

/** "1:02:05" or "4:09". */
fun clockText(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "$h:${m.toString().padStart(2, '0')}:${sec.toString().padStart(2, '0')}" else "$m:${sec.toString().padStart(2, '0')}"
}

/**
 * The picture's touch layer: under the controls, over the video. Taps toggle the controls, double
 * taps on the outer thirds jump, a pinch out fills the screen and a pinch in fits the whole picture.
 * A finger drawn up or down sets the light on the left half and the sound on the right.
 */
fun Modifier.pictureGestures(filled: () -> Boolean, toggle: () -> Unit, actions: ChromeActions): Modifier = this
    .pointerInput(Unit) {
        var left = false
        var counts = false
        detectVerticalDragGestures(
            // The edges belong to the phone: its own bars come in from there.
            onDragStart = { at -> left = at.x < size.width / 2f; counts = at.y > size.height * 0.1f && at.y < size.height * 0.92f },
            onDragEnd = { if (counts) actions.levelDone() }, onDragCancel = { if (counts) actions.levelDone() },
        ) { change, by -> if (counts && !change.isConsumed) { change.consume(); actions.level(left, -by / (size.height * 0.75f)) } }
    }
    .pointerInput(Unit) {
        var held = false
        detectTapGestures(
            onLongPress = { held = true; actions.hold(true) },
            onPress = { tryAwaitRelease(); if (held) { held = false; actions.hold(false) } },
            onTap = { toggle() },
            onDoubleTap = { at ->
                when {
                    at.x < size.width / 3f -> actions.back()
                    at.x > size.width * 2f / 3f -> actions.forward()
                    else -> toggle()
                }
            },
        )
    }
    .pointerInput(Unit) {
        // Inner to the tap detector, so it sees the fingers first and can claim a pinch before it reads as a tap.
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

/** The bars over the picture. The sheet is apart, so cards such as Next Up sit between the two. */
@Composable
fun PlayerControls(state: ChromeState, visible: Boolean, actions: ChromeActions, onPanel: (ChromePanel?) -> Unit) {
    var scrubbing by remember { mutableStateOf(false) }
    AnimatedVisibility(visible, Modifier.fillMaxSize(), enter = fadeIn(), exit = fadeOut()) {
        // While the thumb moves the time, the small picture has the middle to itself.
        val calm by animateFloatAsState(if (scrubbing) 0f else 1f, label = "calm")
        Box(
            // Dim all of it, not only the edges: the middle buttons are white, and so is a snow scene.
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0f to Color(0xCC000000), 0.32f to Color(0x73000000), 0.6f to Color(0x73000000), 1f to Color(0xE0000000)),
            ),
        ) {
            TopBar(state, actions, onPanel, Modifier.align(Alignment.TopStart).graphicsLayer { alpha = calm })
            Middle(state, actions, Modifier.align(Alignment.Center).graphicsLayer { alpha = calm })
            BottomBar(state, actions, onPanel, Modifier.align(Alignment.BottomCenter)) { scrubbing = it }
        }
    }
}

/** Every line starts and ends here: the cross, the clock and the first button share one edge. */
internal val EDGE = 20.dp

@Composable
private fun TopBar(state: ChromeState, actions: ChromeActions, onPanel: (ChromePanel?) -> Unit, modifier: Modifier) {
    Column(modifier.fillMaxWidth().safeDrawingPadding().padding(top = 8.dp)) {
        Row(
            // The cross sits 11 dp inside its touch target.
            Modifier.fillMaxWidth().padding(start = EDGE - 11.dp, end = EDGE - 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            RoundButton(Icons.Rounded.Close, "Close the player", 48.dp, onClick = actions.close)
            Column(Modifier.weight(1f)) {
                T(state.title, Type.title, color = G.ink, maxLines = 1)
                state.detail?.let { T(it, Type.caption, color = G.inkDim, maxLines = 1) }
            }
            // The timer says how long it has left beside its moon.
            Row(
                Modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button) { onPanel(ChromePanel.Sleep) }
                    .semantics { contentDescription = "Sleep timer" + (state.sleep?.let { ", $it" } ?: "") }.padding(horizontal = 11.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Rounded.Bedtime, null, Modifier.size(24.dp), tint = if (state.sleep != null) G.accent else G.ink)
                state.sleep?.let { T(it, Type.label, color = G.accent, maxLines = 1) }
            }
            if (state.smallWindow) RoundButton(Icons.Rounded.PictureInPictureAlt, "Small window", 48.dp, onClick = actions.smallWindow)
            RoundButton(Icons.Rounded.LockOpen, "Lock the screen", 48.dp, onClick = actions.lock)
        }
        // Paused, the page answers the question people pause for.
        AnimatedVisibility(!state.playing && !state.loading && state.faces.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
            Row(
                Modifier.padding(start = EDGE - 6.dp, top = 6.dp).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button) { onPanel(ChromePanel.Cast) }
                    .clearAndSetSemantics { contentDescription = "Who is in it"; role = Role.Button; onClick { onPanel(ChromePanel.Cast); true } }.padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                state.faces.take(4).forEachIndexed { i, f ->
                    Box(Modifier.offset(x = (-10 * i).dp).size(40.dp).clip(CircleShape).background(Color(0xFF101012)).padding(2.dp)) { Avatar(f.name, state.picture(f.photoUrl), 36) }
                }
                val shift = -10 * (minOf(state.faces.size, 4) - 1)
                Column(Modifier.offset(x = shift.dp).padding(start = 10.dp)) {
                    T("Who is in it", Type.label, color = G.ink, maxLines = 1)
                    T(state.faces.take(3).joinToString(", ") { it.name }, Type.caption, color = G.inkDim, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun Middle(state: ChromeState, actions: ChromeActions, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        // A tablet's thumbs are further apart, and its screen further away.
        val big = maxWidth >= 1000.dp
        val play = if (big) 96.dp else 80.dp
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(when { big -> 88.dp; maxWidth >= 560.dp -> 64.dp; else -> 24.dp }),
        ) {
            JumpButton(state.backSeconds, forward = false, big = big, onClick = actions.back)
            // While the stream loads, a ring takes the icon's place. The buttons stay: a second tap on a jump must count.
            val name = if (state.playing || state.loading) "Pause" else "Play"
            Box(
                Modifier.size(play).clip(CircleShape).clickable(role = Role.Button, onClickLabel = name) { actions.playPause() }
                    .semantics { contentDescription = name; if (state.loading) stateDescription = "Loading" },
                contentAlignment = Alignment.Center,
            ) {
                if (state.loading) CircularProgressIndicator(Modifier.size(play * 0.6f), color = G.accent, strokeWidth = 3.dp)
                else Icon(if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, Modifier.size(play * 0.85f), tint = G.ink)
            }
            JumpButton(state.forwardSeconds, forward = true, big = big, onClick = actions.forward)
        }
    }
}

/** A thin round arrow with the seconds inside, mirrored for back. */
@Composable
private fun JumpButton(seconds: Int, forward: Boolean, big: Boolean, onClick: () -> Unit) {
    val name = if (forward) "Forward $seconds seconds" else "Back $seconds seconds"
    Box(
        Modifier.size(if (big) 76.dp else 64.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = name, onClick = onClick)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(if (big) 52.dp else 42.dp)) {
            val w = 2.25.dp.toPx()
            val head = 5.dp.toPx()
            val r = size.minDimension / 2 - head
            scale(if (forward) 1f else -1f, 1f) {
                drawArc(
                    G.ink, startAngle = -38f, sweepAngle = 308f, useCenter = false,
                    topLeft = Offset(center.x - r, center.y - r), size = Size(r * 2, r * 2), style = Stroke(w, cap = StrokeCap.Round),
                )
                val top = center.y - r
                val arrow = Path().apply {
                    moveTo(center.x - head * 0.35f, top - head)
                    lineTo(center.x + head * 0.65f, top)
                    lineTo(center.x - head * 0.35f, top + head)
                }
                drawPath(arrow, G.ink, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        T(seconds.toString(), Type.label, color = G.ink, size = if (big) 15.sp else 13.sp, weight = FontWeight.SemiBold)
    }
}

@Composable
private fun BottomBar(state: ChromeState, actions: ChromeActions, onPanel: (ChromePanel?) -> Unit, modifier: Modifier, onScrub: (Boolean) -> Unit) {
    // Digits of one width: the bar keeps still while the clock runs.
    val clock = Type.label.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Medium)
    Column(modifier.fillMaxWidth().safeDrawingPadding().padding(bottom = 6.dp)) {
        Row(
            Modifier.padding(horizontal = EDGE), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            T(clockText(state.positionMs), clock, color = G.ink, maxLines = 1)
            TimeBar(state, actions, Modifier.weight(1f), onScrub)
            T("-" + clockText((state.durationMs - state.positionMs).coerceAtLeast(0)), clock, color = G.inkDim, maxLines = 1)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = EDGE - BUTTON_PAD), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BarButton("Sound and subtitles", Icons.Rounded.Subtitles) { onPanel(ChromePanel.Tracks) }
                if (state.episode) BarButton("Episodes", Icons.Rounded.VideoLibrary) { onPanel(ChromePanel.Episodes) }
                else if (state.others) BarButton("More to watch", Icons.Rounded.VideoLibrary) { onPanel(ChromePanel.Others) }
                BarButton(if (state.speed == 1f) "Speed" else speedText(state.speed), Icons.Rounded.Speed, label = "Speed: ${speedText(state.speed)}") { onPanel(ChromePanel.Speed) }
                if (state.chapters.size > 1) BarButton("Chapters", Icons.AutoMirrored.Rounded.FormatListBulleted) { onPanel(ChromePanel.Chapters) }
                if (state.episode) BarButton("Next episode", Icons.Rounded.SkipNext, onClick = actions.next)
            }
            // The picture's size keeps the corner where phone players put it, and says what a tap does.
            BarButton(if (state.fill) "Fit screen" else "Fill screen", if (state.fill) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen) { actions.setFill(!state.fill) }
        }
    }
}

private val BUTTON_PAD = 12.dp

/** A labelled button on the bottom bar, 48 dp tall for a thumb. */
@Composable
private fun BarButton(text: String, icon: ImageVector, label: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label ?: text }
            .padding(horizontal = BUTTON_PAD),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = G.ink)
        T(text, Type.label, color = G.ink, maxLines = 1, weight = FontWeight.Medium)
    }
}

@Composable
internal fun RoundButton(icon: ImageVector, name: String, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).clickable(role = Role.Button, onClickLabel = name, onClick = onClick).semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(26.dp), tint = G.ink) }
}

/** The time bar: the aurora line for what has played, a lighter one for what is loaded, and a thumb to drag. */
@Composable
private fun TimeBar(state: ChromeState, actions: ChromeActions, modifier: Modifier, onScrub: (Boolean) -> Unit) {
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
        Box(Modifier.fillMaxWidth().height(h).clip(RoundedCornerShape(h)).background(Color(0x40FFFFFF)))
        Box(Modifier.fillMaxWidth(loaded).height(h).clip(RoundedCornerShape(h)).background(Color(0x66FFFFFF)))
        Box(Modifier.fillMaxWidth(played).height(h).clip(RoundedCornerShape(h)).background(G.accentLine))
        // The chapters part the bar.
        if (state.chapters.size in 2..60) Canvas(Modifier.fillMaxWidth().height(h)) {
            state.chapters.drop(1).forEach { c -> val x = (c.start * 1000 / dur).toFloat() * size.width; drawRect(Color(0xFF101012), Offset(x - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height)) }
        }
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
                Column(Modifier.width(if (tile != null) TRICK_W else 120.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (tile != null) TrickThumb(state.trick, tile, Modifier.clip(RoundedCornerShape(8.dp)).border(2.dp, G.ink, RoundedCornerShape(8.dp)), state.picture)
                    chapter?.let { T(it, Type.caption, color = G.ink, maxLines = 1, shadow = true) }
                    T(clockText(ms), Type.label, color = Color.Black, maxLines = 1, modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(G.ink).padding(horizontal = 10.dp, vertical = 3.dp))
                }
            }, Modifier.fillMaxWidth()) { m, c ->
                val p = m.first().measure(Constraints())
                layout(c.maxWidth, 0) { p.place(((c.maxWidth * f).toInt() - p.width / 2).coerceIn(0, (c.maxWidth - p.width).coerceAtLeast(0)), -p.height - 18.dp.roundToPx()) }
            }
        }
    }
}

/** A sheet on the right where the thumb is: the lists, the speeds, and all else the player offers. */
@Composable
fun PlayerPanel(
    panel: ChromePanel,
    state: ChromeState,
    actions: ChromeActions,
    onPanel: (ChromePanel?) -> Unit,
    sound: List<TrackChoice>,
    subtitles: List<TrackChoice>,
    desk: PlayerDesk = PlayerDesk(),
) {
    // The subtitle pages show the film as they change it: the picture stays bright behind them.
    val clear = panel == ChromePanel.Look || panel == ChromePanel.Timing
    Box(
        Modifier.fillMaxSize().background(if (clear) Color.Transparent else Color(0x99000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = "Close") { onPanel(null) },
    ) {
        BoxWithConstraints(Modifier.fillMaxHeight().align(Alignment.CenterEnd)) {
            val wide = panel == ChromePanel.Tracks && maxWidth >= 560.dp
            Column(
                Modifier.fillMaxHeight().widthIn(max = when { wide -> 620.dp; panel == ChromePanel.Speed -> 260.dp; panel == ChromePanel.Episodes || panel == ChromePanel.Others -> 440.dp; else -> 360.dp })
                    .clip(RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)).background(if (clear) Color(0xD9141417) else Color(0xF2141417))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                    .safeDrawingPadding().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // The subtitle pages were opened from the list, so they lead back to it.
                    val back = panel == ChromePanel.Look || panel == ChromePanel.Timing || panel == ChromePanel.Find
                    if (back) RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back to sound and subtitles", 48.dp) { onPanel(ChromePanel.Tracks) }
                    T(panel.title, Type.lead, color = G.ink, modifier = Modifier.weight(1f).padding(start = if (back) 2.dp else 10.dp), maxLines = 1)
                    RoundButton(Icons.Rounded.Close, "Close", 48.dp) { onPanel(null) }
                }
                Spacer(Modifier.height(4.dp))
                when (panel) {
                    ChromePanel.Speed -> Column(Modifier.verticalScroll(rememberScrollState())) {
                        SPEEDS.forEach { s -> ChoiceRow(speedText(s), s == state.speed, "Speed") { actions.setSpeed(s); onPanel(null) } }
                    }
                    // Opened at the chapter that plays: a long film has thirty.
                    ChromePanel.Chapters -> LazyColumn(state = rememberLazyListState(initialFirstVisibleItemIndex = (state.chapterNow - 1).coerceAtLeast(0))) {
                        itemsIndexed(state.chapters) { i, c ->
                            ChoiceRow(clockText((c.start * 1000).toLong()) + "   " + c.title.ifBlank { "Chapter ${i + 1}" }, i == state.chapterNow, "Chapter") { actions.seekTo((c.start * 1000).toLong()); onPanel(null) }
                        }
                    }
                    ChromePanel.Tracks -> if (wide) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { SoundSide(sound, desk) }
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { SubtitleSide(subtitles, desk, onPanel) }
                    } else Column(Modifier.verticalScroll(rememberScrollState())) {
                        SoundSide(sound, desk)
                        Spacer(Modifier.height(12.dp))
                        SubtitleSide(subtitles, desk, onPanel)
                    }
                    ChromePanel.Episodes -> EpisodesPanel(desk) { onPanel(null) }
                    ChromePanel.Others -> OthersPanel(desk) { onPanel(null) }
                    ChromePanel.Sleep -> SleepPanel(desk) { onPanel(null) }
                    ChromePanel.Look -> LookPanel()
                    ChromePanel.Timing -> TimingPanel(desk)
                    ChromePanel.Find -> FindPanel(desk) { onPanel(null) }
                    ChromePanel.Cast -> CastPanel(state.faces, desk)
                }
            }
        }
    }
}

@Composable
private fun SoundSide(sound: List<TrackChoice>, desk: PlayerDesk) {
    TrackList("Sound", sound)
    desk.louder?.let { on -> SwitchRow("Louder voices", "Lifts speech over music and noise.", on, desk.setLouder) }
}

@Composable
private fun SubtitleSide(subtitles: List<TrackChoice>, desk: PlayerDesk, onPanel: (ChromePanel?) -> Unit) {
    TrackList("Subtitles", subtitles)
    Spacer(Modifier.height(6.dp))
    if (desk.canFind) LeadRow("Find subtitles", "Search for a language this file lacks.") { onPanel(ChromePanel.Find) }
    LeadRow("How subtitles look", "Size, colour and height.") { onPanel(ChromePanel.Look) }
    if (subtitles.any { it.chosen && it.label != "Off" }) LeadRow("Timing", SubtitleDelay.text(desk.delayMs)) { onPanel(ChromePanel.Timing) }
}

@Composable
private fun TrackList(heading: String, choices: List<TrackChoice>) {
    T(heading, Type.meta, color = G.muted, modifier = Modifier.padding(start = 10.dp, top = 8.dp, bottom = 6.dp).semantics { heading() })
    if (choices.isEmpty()) T("None in this file", Type.body, color = G.inkDim, modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp))
    choices.forEach { c -> ChoiceRow(c.label, c.chosen, heading, c.described, c.pick) }
}

/** A line with a tick when chosen. Read out as "Subtitles: French, chosen". */
@Composable
internal fun ChoiceRow(text: String, chosen: Boolean, group: String, described: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .clearAndSetSemantics { contentDescription = "$group: $text" + if (described) ", audio description" else ""; selected = chosen; role = Role.RadioButton; onClick { onClick(); true } }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
            if (chosen) Icon(Icons.Rounded.Check, null, Modifier.size(22.dp), tint = G.accent)
        }
        T(text, Type.title.copy(fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal), modifier = Modifier.weight(1f, fill = false), color = if (chosen) G.ink else G.inkDim, maxLines = 1)
        // The mark the cinemas use for a track that says what happens on screen.
        if (described) T("AD", Type.caption, color = Color.Black, weight = FontWeight.Black, maxLines = 1, modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(if (chosen) G.accent else G.inkDim).padding(horizontal = 6.dp, vertical = 1.dp))
    }
}

/** A short line in the middle of the screen after a pinch or a double tap: "Fill", "+30 s". */
@Composable
fun Flash(text: String?, modifier: Modifier) {
    AnimatedVisibility(text != null, modifier, enter = fadeIn(), exit = fadeOut()) {
        T(
            text.orEmpty(), Type.label, color = G.ink, maxLines = 1,
            modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xB3101012)).padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}
