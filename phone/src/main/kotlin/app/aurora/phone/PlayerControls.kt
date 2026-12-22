package app.aurora.phone

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import app.aurora.touch.design.G
import app.aurora.touch.design.T
import app.aurora.touch.design.Type

/*
 * The phone player's own controls, drawn in the app's look in place of Media3's stock bar. The layout
 * follows the phone players people know: close and title at the top, play and the two jumps in the
 * middle where both thumbs reach, the time bar and labelled buttons along the bottom. A tap shows or
 * hides them, a double tap on either side jumps, and a pinch switches the picture between Fit and Fill.
 */

/** What the controls show. The activity reads it from the player. */
data class ChromeState(
    val title: String,
    val ends: String? = null,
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
    val hasTracks: Boolean = true,
)

/** One line in the sound or subtitle list. */
data class TrackChoice(val label: String, val chosen: Boolean, val pick: () -> Unit)

enum class ChromePanel { Tracks, Speed }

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
 */
fun Modifier.pictureGestures(state: () -> ChromeState, toggle: () -> Unit, actions: ChromeActions): Modifier = this
    .pointerInput(Unit) {
        detectTapGestures(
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
                val fill = state().fill
                if (zoom > 1.12f && !fill) actions.setFill(true)
                if (zoom < 0.89f && fill) actions.setFill(false)
            }
        }
    }

/** The bars over the picture. The sheet is apart, so cards such as Next Up sit between the two. */
@Composable
fun PlayerControls(state: ChromeState, visible: Boolean, actions: ChromeActions, onPanel: (ChromePanel?) -> Unit) {
    AnimatedVisibility(visible, Modifier.fillMaxSize(), enter = fadeIn(), exit = fadeOut()) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0f to Color(0xB3000000), 0.3f to Color.Transparent, 0.6f to Color.Transparent, 1f to Color(0xCC000000)),
            ),
        ) {
            TopBar(state, actions, Modifier.align(Alignment.TopStart))
            if (!state.loading) Middle(state, actions, Modifier.align(Alignment.Center))
            BottomBar(state, actions, onPanel, Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
private fun TopBar(state: ChromeState, actions: ChromeActions, modifier: Modifier) {
    Row(
        modifier.fillMaxWidth().safeDrawingPadding().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RoundButton(Icons.Rounded.Close, "Close the player", 48.dp, onClick = actions.close)
        Column(Modifier.weight(1f)) {
            T(state.title, Type.title, color = G.ink, maxLines = 1)
            state.ends?.let { T(it, Type.caption, color = G.inkDim, maxLines = 1) }
        }
    }
}

@Composable
private fun Middle(state: ChromeState, actions: ChromeActions, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(40.dp)) {
        JumpButton(state.backSeconds, forward = false, onClick = actions.back)
        Box(
            Modifier.size(76.dp).clip(CircleShape).background(Color(0x40000000))
                .clickable(role = Role.Button, onClickLabel = if (state.playing) "Pause" else "Play") { actions.playPause() }
                .semantics { contentDescription = if (state.playing) "Pause" else "Play" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, Modifier.size(52.dp), tint = G.ink)
        }
        JumpButton(state.forwardSeconds, forward = true, onClick = actions.forward)
    }
}

/** A round arrow with the seconds in it, mirrored for forward. */
@Composable
private fun JumpButton(seconds: Int, forward: Boolean, onClick: () -> Unit) {
    val name = if (forward) "Forward $seconds seconds" else "Back $seconds seconds"
    Box(
        Modifier.size(60.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = name, onClick = onClick)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Replay, null, Modifier.size(44.dp).graphicsLayer { scaleX = if (forward) -1f else 1f }, tint = G.ink)
        T(seconds.toString(), Type.caption, color = G.ink, size = 11.sp, weight = FontWeight.Bold, modifier = Modifier.offset(y = 2.dp))
    }
}

@Composable
private fun BottomBar(state: ChromeState, actions: ChromeActions, onPanel: (ChromePanel?) -> Unit, modifier: Modifier) {
    Column(modifier.fillMaxWidth().safeDrawingPadding().padding(start = 16.dp, end = 16.dp, bottom = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            T(clockText(state.positionMs), Type.label, color = G.ink, maxLines = 1)
            TimeBar(state, actions, Modifier.weight(1f))
            T("-" + clockText((state.durationMs - state.positionMs).coerceAtLeast(0)), Type.label, color = G.inkDim, maxLines = 1)
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BarButton(
                if (state.fill) "Fill" else "Fit", if (state.fill) Icons.Rounded.Fullscreen else Icons.Rounded.FitScreen,
                label = if (state.fill) "Picture: Fill. Tap to fit the whole picture" else "Picture: Fit. Tap to fill the screen",
            ) { actions.setFill(!state.fill) }
            BarButton(if (state.speed == 1f) "Speed" else speedText(state.speed), Icons.Rounded.Speed, label = "Speed: ${speedText(state.speed)}") { onPanel(ChromePanel.Speed) }
            if (state.hasTracks) BarButton("Sound and subtitles", Icons.Rounded.Subtitles) { onPanel(ChromePanel.Tracks) }
            if (state.episode) BarButton("Next episode", Icons.Rounded.SkipNext, onClick = actions.next)
        }
    }
}

/** A labelled button on the bottom bar: the TV's soft pill, sized for a thumb. */
@Composable
private fun BarButton(text: String, icon: ImageVector, label: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label ?: text }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = G.ink)
        T(text, Type.label, color = G.ink, maxLines = 1)
    }
}

@Composable
private fun RoundButton(icon: ImageVector, name: String, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).clickable(role = Role.Button, onClickLabel = name, onClick = onClick).semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(26.dp), tint = G.ink) }
}

/** The time bar: the aurora line for what has played, a lighter one for what is loaded, and a thumb to drag. */
@Composable
private fun TimeBar(state: ChromeState, actions: ChromeActions, modifier: Modifier) {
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
                    onDragStart = { o -> drag = at(o.x); actions.poke() },
                    onDragEnd = { drag?.let { actions.seekTo((it * dur).toLong()) }; drag = null },
                    onDragCancel = { drag = null },
                ) { change, _ -> change.consume(); drag = at(change.position.x); actions.poke() }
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
        val thumb = if (drag != null) 20.dp else 14.dp
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            Box(Modifier.offset(x = maxWidth * played - thumb / 2).size(thumb).clip(CircleShape).background(G.ink))
        }
        drag?.let { f ->
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                T(
                    clockText((f * dur).toLong()), Type.label, color = Color.Black, maxLines = 1,
                    modifier = Modifier.offset(x = (maxWidth * f - 32.dp).coerceIn(0.dp, maxWidth - 64.dp), y = (-34).dp)
                        .width(64.dp).clip(RoundedCornerShape(6.dp)).background(G.ink).padding(vertical = 3.dp),
                    align = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

/** The sound and subtitle lists, or the speeds, in a sheet on the right where the thumb is. */
@Composable
fun PlayerPanel(
    panel: ChromePanel,
    state: ChromeState,
    actions: ChromeActions,
    onPanel: (ChromePanel?) -> Unit,
    sound: List<TrackChoice>,
    subtitles: List<TrackChoice>,
) {
    Box(
        Modifier.fillMaxSize().background(Color(0x99000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = "Close") { onPanel(null) },
    ) {
        BoxWithConstraints(Modifier.fillMaxHeight().align(Alignment.CenterEnd)) {
            val wide = panel == ChromePanel.Tracks && maxWidth >= 560.dp
            Column(
                Modifier.fillMaxHeight().widthIn(max = if (wide) 560.dp else 360.dp)
                    .clip(RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp)).background(G.surface.copy(alpha = 0.97f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                    .safeDrawingPadding().padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T(if (panel == ChromePanel.Tracks) "Sound and subtitles" else "Speed", Type.lead, color = G.ink, modifier = Modifier.weight(1f), maxLines = 1)
                    RoundButton(Icons.Rounded.Close, "Close", 48.dp) { onPanel(null) }
                }
                Spacer(Modifier.height(4.dp))
                when (panel) {
                    ChromePanel.Speed -> Column(Modifier.verticalScroll(rememberScrollState())) {
                        SPEEDS.forEach { s -> ChoiceRow(speedText(s), s == state.speed, "Speed") { actions.setSpeed(s); onPanel(null) } }
                    }
                    ChromePanel.Tracks -> if (wide) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        TrackList("Sound", sound, Modifier.weight(1f))
                        TrackList("Subtitles", subtitles, Modifier.weight(1f))
                    } else Column(Modifier.verticalScroll(rememberScrollState())) {
                        TrackList("Sound", sound, Modifier, scroll = false)
                        Spacer(Modifier.height(12.dp))
                        TrackList("Subtitles", subtitles, Modifier, scroll = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackList(heading: String, choices: List<TrackChoice>, modifier: Modifier, scroll: Boolean = true) {
    Column(modifier.then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)) {
        T(heading.uppercase(), Type.caption, color = G.muted, weight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
        if (choices.isEmpty()) T("None in this file", Type.body, color = G.inkDim, modifier = Modifier.padding(vertical = 12.dp))
        choices.forEach { c -> ChoiceRow(c.label, c.chosen, heading, c.pick) }
    }
}

/** A line with a tick when chosen. Read out as "Subtitles: French, chosen". */
@Composable
private fun ChoiceRow(text: String, chosen: Boolean, group: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(8.dp))
            .background(if (chosen) Color(0x1FF3EFE9) else Color.Transparent)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .clearAndSetSemantics { contentDescription = "$group: $text"; selected = chosen; role = Role.RadioButton }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
            if (chosen) Icon(Icons.Rounded.Check, null, Modifier.size(22.dp), tint = G.accent)
        }
        T(text, Type.title.copy(fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal), color = if (chosen) G.ink else G.inkDim, maxLines = 1)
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
