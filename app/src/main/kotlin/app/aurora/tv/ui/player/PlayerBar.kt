package app.aurora.tv.ui.player

import androidx.compose.ui.layout.layout
import android.view.KeyEvent as AKey
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.silo.MarkerSegment
import app.aurora.silo.Trickplay
import app.aurora.silo.lounge.Channel
import app.aurora.silo.lounge.ShowTimes
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.Motion
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import kotlinx.coroutines.delay
import kotlinx.datetime.toKotlinLocalTime

/*
 * What stands over the film: its name and the time above, the time line and the buttons below. Both ends of
 * the picture darken along one long curve, so there is no edge to see and words read over a bright shot.
 */

/** How far up the screen the bar reaches with its buttons, and the share of the picture subtitles keep clear of. */
internal val BAR_H = 184.dp
/** The line under the buttons, while it still shows. */
internal val HINT_H = 42.dp
internal const val BAR_SHARE = 0.35f
/** The same for the quiet line a film opens with. */
internal const val QUIET_SHARE = 0.17f

/** A shade which starts at nothing and eases into [most], in [steps] stops: the eye finds no line in it. [up] runs it the other way. */
internal fun easedShade(color: Color, most: Float, up: Boolean = false, steps: Int = 14): Brush =
    Brush.verticalGradient(*Array(steps + 1) { i ->
        val t = i / steps.toFloat()
        val x = if (up) 1f - t else t
        t to color.copy(alpha = most * x * x * (3 - 2 * x))
    })

/** The dark of the player: the film's own colour with its light taken out, so what stands over the film belongs to it. */
@Composable
internal fun filmDark(base: Color = G.artShade): Color = if (app.aurora.tv.ui.theme.Aura.on && app.aurora.tv.ui.theme.Aura.lit) darkOf(app.aurora.tv.ui.theme.Aura.color, base) else base
internal fun darkOf(film: Color, base: Color): Color { val top = maxOf(film.red, film.green, film.blue, 0.01f); val k = DEEP / top; return androidx.compose.ui.graphics.lerp(base, Color(film.red * k, film.green * k, film.blue * k), 0.8f) }
/** The brightest any channel of that dark may be. */
private const val DEEP = 0.17f
/** How much of the film's light the ground under words takes: enough for grey words over a white wall. */
internal const val HOLDS = 0.84f

/** How dark the ground under words is [t] of the way down: up from nothing over the first [rise] of it, then even to the foot. */
internal fun footAlpha(t: Float, rise: Float, most: Float = HOLDS): Float { val x = (t / rise).coerceIn(0f, 1f); return most * x * x * (3 - 2 * x) }

/** The ground of what stands on the foot of a film. It begins [up] above the words, holds them all alike, and is no taller than they need. */
internal fun Modifier.onFilm(dark: Color, up: androidx.compose.ui.unit.Dp, most: Float = HOLDS): Modifier = drawWithCache {
    val u = up.toPx(); val h = size.height + u; val rise = (u * 1.25f / h).coerceIn(0.05f, 1f)
    val brush = Brush.verticalGradient(*Array(17) { i -> val t = rise * i / 16f; t to dark.copy(alpha = footAlpha(t, rise, most)) }, 1f to dark.copy(alpha = most), startY = -u, endY = size.height)
    onDrawBehind { drawRect(brush, androidx.compose.ui.geometry.Offset(0f, -u), androidx.compose.ui.geometry.Size(size.width, h)) }
}

/** Glass for words or a button which stand on the bare film: clear enough to see the film through, dark enough to read over a lit window, with a light edge which draws its shape over night and over snow. */
@Composable
internal fun Modifier.plate(edge: Float = 0.28f): Modifier = background(G.artShade.copy(alpha = 0.62f), CircleShape).border(1.dp, G.onArt.copy(alpha = edge), CircleShape)

/** A button on the bare film: glass with a bright edge at rest, and the look's focus colour in focus. */
@Composable
internal fun FilmButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, focus: FocusRequester, /** It waits for Up and says so, until it is stood on. */ up: Boolean = false, onClick: () -> Unit) {
    Focusable(onClick, Modifier, CircleShape, scale = 1.04f, ring = false, focusRequester = focus, label = text) { f ->
        Row(Modifier.then(if (f) Modifier.background(G.focus) else Modifier.plate(0.6f)).height(44.dp).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            val fg = if (f) G.onFocus else G.onArt
            if (icon != null) { Icon(icon, 18.dp, fg); Gap(w = 8.dp) }
            T(text, Type.label, color = fg, maxLines = 1)
            // The key that reaches it, drawn as a key. Once stood on it is spent, and the button closes softly round its words.
            if (up) {
                val key = androidx.compose.animation.core.animateFloatAsState(if (f) 0f else 1f, if (Motion.reduced) androidx.compose.animation.core.snap() else Motion.soft(), label = "key")
                Box(Modifier.layout { m, c ->
                    val p = m.measure(c); val k = key.value.coerceIn(0f, 1f)
                    layout((p.width * k).toInt(), p.height) { p.placeWithLayer(0, 0) { alpha = (k * 2f - 1f).coerceAtLeast(0f) } }
                }.padding(start = 12.dp).size(24.dp).border(1.dp, G.onArtDim, CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.chevronDown, 14.dp, G.onArt, Modifier.graphicsLayer { rotationZ = 180f }) }
            }
        }
    }
}

/** Runs [then] as what stands here goes. */
@Composable
internal fun LetGo(then: () -> Unit) = androidx.compose.runtime.DisposableEffect(Unit) { onDispose(then) }

/** A quiet line over the film. It takes no focus and no key. */
@Composable
internal fun FilmNote(text: String, modifier: Modifier = Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, key: String? = null) {
    Row(modifier.plate().height(40.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, 16.dp, G.onArtDim); Gap(w = 8.dp) }
        T(text, Type.label, color = G.onArt, maxLines = 1)
        if (key != null) {
            Gap(w = 16.dp)
            Icon(Icons.menuKey, 18.dp, G.onArt); Gap(w = 8.dp)
            T(key, Type.label, color = G.onArt, maxLines = 1)
        }
    }
}

/**
 * The film's name, the time, the time line and the buttons. [open] is false for the few seconds a film opens
 * with: only the name and the line stand there then, and nothing takes focus.
 */
@Composable
internal fun AnimatedVisibilityScope.Controls(
    w: Item, e: Engine, pos: () -> Double, dur: Double, scrubSec: Double?, trick: Trickplay?, next: Item?, hasTracks: Boolean, open: Boolean,
    chapters: List<app.aurora.silo.Chapter>,
    marks: List<MarkerSegment> = emptyList(), sleep: String? = null,
    channel: Channel? = null, onSurf: (Boolean) -> Unit = {},
    playFocus: FocusRequester, scrubFocus: FocusRequester, back: Double, forward: Double,
    onPlayPause: () -> Unit, onScrub: (Double?) -> Unit, onCommitScrub: () -> Unit,
    onPanel: (Panel) -> Unit, onNext: () -> Unit, onBack: () -> Unit, onSleep: () -> Unit = {}, onUp: (() -> Unit)? = null, onStrip: (() -> Unit)? = null, onMore: (() -> Unit)? = null,
    /** Up from the buttons, where a button stands on the film above them. */
    onSkip: (() -> Unit)? = null,
    /** What Down brings, in words, while saying so is still worth its room. */
    hint: String? = null,
) {
    val density = LocalDensity.current
    val rise = with(density) { 16.dp.roundToPx() }
    val drop = with(density) { 8.dp.roundToPx() }
    // The bar rises into its place and the name drops into its own, on the spring every panel moves on.
    val fromBelow = Modifier.animateEnterExit(if (Motion.reduced) EnterTransition.None else slideInVertically(Motion.soft()) { rise }, if (Motion.reduced) ExitTransition.None else slideOutVertically(Motion.soft()) { rise })
    val fromAbove = Modifier.animateEnterExit(if (Motion.reduced) EnterTransition.None else slideInVertically(Motion.soft()) { -drop }, if (Motion.reduced) ExitTransition.None else slideOutVertically(Motion.soft()) { -drop })
    val dark = filmDark()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(180.dp).background(easedShade(dark, 0.74f, up = true)))

        FilmName(w, channel, Modifier.then(fromAbove).padding(start = G.contentX, top = G.safeTop))

        // The clock, and when this ends at the speed it plays, on one line. What the stream is made of is in the Playback sheet.
        Column(Modifier.align(Alignment.TopEnd).then(fromAbove).padding(top = G.safeTop, end = G.safeX), horizontalAlignment = Alignment.End) {
            val now = app.aurora.tv.ui.theme.Today.time
            // On one line with the title across from it.
            Box(Modifier.height(NAME_H), contentAlignment = Alignment.BottomEnd) { Row {
                if (dur > 0) { T(ShowTimes.endsAt(now.toKotlinLocalTime(), dur - (scrubSec ?: pos()), e.speed), Type.label, Modifier.alignByBaseline(), color = G.onArtDim, maxLines = 1); Gap(w = 16.dp) }
                T(ShowTimes.clock(now.toKotlinLocalTime()), Type.title, Modifier.alignByBaseline(), color = G.onArt, maxLines = 1)
            } }
            if (sleep != null) { Gap(h = 8.dp); Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.moon, 14.dp, G.onArtDim); Gap(w = 8.dp); T(sleep, Type.label, color = G.onArtDim, maxLines = 1) } }
        }

        // Whole from the line down: the times, the buttons and the sleep timer read over a lit window as over the night.
        Column(Modifier.align(Alignment.BottomStart).then(fromBelow).fillMaxWidth().onFilm(dark, up = 96.dp).padding(start = G.contentX, end = G.safeX, bottom = G.safeBottom)) {
            Scrubber(pos(), dur, scrubSec, trick, w, scrubFocus, onScrub, onCommitScrub, chapters, onToggle = onPlayPause, marks = marks, onUp = onUp, back = back, forward = forward, live = open)
            // The buttons push the line up as they come, so the line of the opening becomes the line of the bar.
            AnimatedVisibility(open, enter = fadeIn(Motion.soft()) + expandVertically(Motion.soft(), clip = false), exit = fadeOut(Motion.soft()) + shrinkVertically(Motion.soft(), clip = false)) {
                Column {
                    Gap(h = 12.dp)
                    // Each button says its name at rest, most wanted first. The film's own time line does the jumping.
                    Row(
                        Modifier.onPreviewKeyEvent { ev ->
                            val go = when (ev.key.nativeKeyCode) { AKey.KEYCODE_DPAD_DOWN -> onMore; AKey.KEYCODE_DPAD_UP -> onSkip; else -> null }
                            if (go == null) false
                            else { if (ev.type == KeyEventType.KeyDown && ev.nativeKeyEvent.repeatCount == 0) go(); true }
                        }.fillMaxWidth().focusGroup(),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val runs = e.playing || (e.wantsPlay && e.buffering)
                        val sleepFocus = remember { FocusRequester() }
                        Focusable(onPlayPause, Modifier.focusProperties { left = sleepFocus }.size(48.dp), CircleShape, scale = 1.08f, ring = false, focusRequester = playFocus, label = if (runs) "Pause" else "Play") { f ->
                            Box(Modifier.fillMaxSize().background(if (f) G.focus else G.artFill(0.2f)), contentAlignment = Alignment.Center) { Icon(if (runs) Icons.pause else Icons.play, 24.dp, if (f) G.onFocus else G.onArt) }
                        }
                        Gap(w = 12.dp)
                        val words = buildList {
                            if (hasTracks) add(BarWord("Sound and subtitles", Icons.subtitles) { onPanel(Panel.Audio) })
                            if (next != null) add(BarWord(if (next.isEpisode) "Next episode" else "Next film", Icons.next, onClick = onNext))
                            if (channel != null) add(BarWord("Next channel", Icons.next) { onSurf(true) })
                            if (w.isEpisode) add(BarWord("Episodes", Icons.episodes) { onPanel(Panel.Episodes) })
                            if (channel != null) add(BarWord("Guide", Icons.tv, onClick = onBack))
                            if (chapters.size > 1 || onStrip != null) add(BarWord(if (chapters.size > 1) "Chapters" else "Jump to", Icons.grid) { onPanel(Panel.Chapters) })
                            placesWord(channel != null)?.let { add(BarWord(it, Icons.bookmark) { onPanel(Panel.Moments) }) }
                            add(BarWord("Playback", Icons.speed, value = if (e.speed != 1f) "${fmtSpeed(e.speed)}×" else null) { onPanel(Panel.Speed) })
                        }
                        // The sleep timer stands alone at the far end, one press Left of Play.
                        val timer = BarWord(SLEEP_BUTTON, Icons.moon, said = sleep, onClick = onSleep)
                        val fit = barFit(words + timer, room = BAR_W - 64.dp)
                        words.forEach { BarButton(it, bare = it.label in fit.bare) }
                        Spacer(Modifier.weight(1f))
                        // Its words end where the line and the time left end: the room round them hangs outside.
                        BarButton(timer, Modifier.offset(x = 12.dp), bare = timer.label in fit.bare, focus = sleepFocus, right = playFocus)
                    }
                    // What Down brings: said under the buttons for a moment, the first few times, and never again once Down was pressed.
                    if (hint != null) {
                        val context = LocalContext.current
                        var said by remember { mutableStateOf(true) }
                        LaunchedEffect(Unit) { if (onMore != null) MoreHint.shown(context); delay(MoreHint.STAY_MS); said = false }
                        val lit by animateFloatAsState(if (said) 1f else 0f, Motion.soft(), label = "hint")
                        Row(Modifier.height(HINT_H).padding(top = 16.dp).graphicsLayer { alpha = lit }, verticalAlignment = Alignment.CenterVertically) {
                        if (onMore != null) { val c = G.onArt.copy(alpha = 0.7f); Icon(Icons.chevronDown, 14.dp, c); Gap(w = 8.dp); T(hint, Type.caption, color = c, maxLines = 1) }
                        }
                    }
                }
            }
        }
    }
}

/** The height of the name's line at the top. */
internal val NAME_H = 44.dp
/** How much lower the name stands under a channel's line. */
internal val CHANNEL_LINE = 24.dp

/** What stands round the name: a channel's line above it and an episode's under it. The name itself is [StageName], drawn over the curtain and the film as one. */
@Composable
private fun FilmName(w: Item, channel: Channel?, modifier: Modifier) {
    Column(modifier.widthIn(max = 480.dp)) {
        if (channel != null) Box(Modifier.height(CHANNEL_LINE)) { T("Channel ${channel.number} · ${channel.name}", Type.label, color = G.onArtDim, maxLines = 1) }
        Gap(h = NAME_H)
        if (w.isEpisode) { Gap(h = 8.dp); T(listOfNotNull(w.episodeLabel, w.title).joinToString(" · "), Type.label, color = G.onArtDim, maxLines = 1) }
    }
}

/** One button of the bar: its word, its picture and what it stands at. [said] is for a screen reader alone. */
internal class BarWord(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val value: String? = null, val said: String? = null, val onClick: () -> Unit)

/** The name of the button which opens the sleep timer. */
internal const val SLEEP_BUTTON = "Sleep timer"
/** From margin to margin. */
private val BAR_W = 960.dp - G.contentX - G.safeX
/** A button has one name on every film and episode. A row too full leaves a word off, in this order, and what plays next last of all; the picture stays, and the word stands beside it in focus. */
private val GIVES_UP = listOf(MOMENTS, app.aurora.silo.lounge.Quotes.TITLE, "Chapters", "Jump to", "Playback", "Guide", SLEEP_BUTTON, "Episodes", "Sound and subtitles", "Next channel", "Next film", "Next episode")

/** How a row of buttons fits: which buttons show their picture alone at rest. */
internal class BarFit(val bare: Set<String>)

/** Fits the row into [room]. In focus a bare button says its word, and the room for the longest is kept. */
@Composable
internal fun barFit(words: List<BarWord>, room: androidx.compose.ui.unit.Dp): BarFit {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = LocalDensity.current
    val style = Type.label
    return remember(words.map { it.label to it.value }, density, style, room) {
        fun wide(t: String) = with(density) { measurer.measure(t, style, maxLines = 1, softWrap = false).size.width.toDp() } + 8.dp
        fun fits(bare: Set<String>): Boolean {
            // A gap of 4 after each, 12 at each side and 20 for the picture.
            val fixed = words.sumOf { (48.dp + (it.value?.let(::wide) ?: 0.dp)).value.toDouble() }
            fun word(l: String) = wide(l).value.toDouble()
            return fixed + words.sumOf { if (it.label in bare) 0.0 else word(it.label) } + (bare.maxOfOrNull(::word) ?: 0.0) <= room.value
        }
        val bare = LinkedHashSet<String>()
        for (one in GIVES_UP) { if (fits(bare)) break; if (words.any { it.label == one }) bare += one }
        BarFit(bare)
    }
}

/** A player button: its icon and its word, bare at rest and white in focus. A [bare] one keeps its word until it is stood on. */
@Composable
private fun BarButton(b: BarWord, modifier: Modifier = Modifier, bare: Boolean = false, focus: FocusRequester? = null, right: FocusRequester? = null) {
    Focusable(b.onClick, if (right != null) modifier.focusProperties { this.right = right } else modifier, RoundedCornerShape(50), scale = 1.04f, ring = false, focusRequester = focus, label = listOfNotNull(b.label, b.value, b.said).joinToString(", ")) { f ->
        val fg = if (f) G.onFocus else G.onArt
        Row(Modifier.background(if (f) G.focus else Color.Transparent).height(48.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(b.icon, 20.dp, fg)
            if (!bare || f) { Gap(w = 8.dp); T(b.label, Type.label, color = fg, maxLines = 1) }
            if (b.value != null) { Gap(w = 8.dp); T(b.value, Type.label, color = if (f) G.onFocusDim else G.onArtDim, maxLines = 1) }
        }
    }
}

/** How far one press on the time line goes. The first presses follow the interval chosen in Settings; held, the steps grow. */
internal fun scrubStep(streak: Int, right: Boolean, back: Double, forward: Double): Double {
    val one = if (right) forward else back
    val step = when { streak > 20 -> maxOf(one * 4, 60.0); streak > 8 -> maxOf(one * 2, 30.0); else -> one }
    return if (right) step else -step
}

/**
 * The time line, from edge to edge, with its two times under it. Focused, left and right move a preview point
 * by the chosen interval, further when held; OK or a short pause goes there. One colour runs along it: the
 * film's own. Marked parts, such as an intro, are a lighter stretch of the same line.
 */
@Composable
internal fun Scrubber(
    pos: Double, dur: Double, scrubSec: Double?, trick: Trickplay?, w: Item, focus: FocusRequester, onScrub: (Double?) -> Unit, onCommit: () -> Unit,
    chapters: List<app.aurora.silo.Chapter> = emptyList(), onToggle: () -> Unit = {}, marks: List<MarkerSegment> = emptyList(), onUp: (() -> Unit)? = null,
    back: Double = 10.0, forward: Double = 10.0, live: Boolean = true,
) {
    var focused by remember { mutableStateOf(false) }
    var lastPress by remember { mutableLongStateOf(0L) }
    var streak by remember { mutableIntStateOf(0) }
    LaunchedEffect(scrubSec, lastPress) { if (scrubSec != null) { delay(1200); onCommit() } }
    val shown = scrubSec ?: pos
    val frac = if (dur > 0) (shown / dur).toFloat().coerceIn(0f, 1f) else 0f
    val playedFrac = if (dur > 0) (pos / dur).toFloat().coerceIn(0f, 1f) else 0f
    // 8 pixels at rest and 14 in focus.
    val thick by animateFloatAsState(if (focused) 7f else 4f, Motion.brisk(), label = "line")
    val knob by animateFloatAsState(if (focused) 1f else 0f, Motion.brisk(), label = "knob")
    val film = app.aurora.tv.ui.components.filmLine(w)
    val settings = app.aurora.tv.LocalGraph.current.settings

    Column {
        if (scrubSec != null) BoxWithConstraints(Modifier.fillMaxWidth()) {
            val thumbW = 208.dp
            val x = (maxWidth * frac - thumbW / 2).coerceIn(0.dp, maxWidth - thumbW)
            Column(Modifier.offset(x = x).width(thumbW).padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                TrickThumb(trick, (scrubSec * 1000).toLong(), w, Modifier.size(thumbW, 117.dp))
                Gap(h = 4.dp)
                val part = chapters.lastOrNull { it.start <= scrubSec }?.title?.takeIf { it.isNotBlank() }
                T(listOfNotNull(clock(scrubSec), part).joinToString(" · "), Type.label, color = G.onArt, maxLines = 1, shadow = true, align = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
        Box(
            Modifier.fillMaxWidth().height(24.dp).focusRequester(focus)
                .onFocusChanged { focused = it.isFocused; if (!it.isFocused && scrubSec != null) onCommit() }
                .onPreviewKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (ev.key.nativeKeyCode) {
                        AKey.KEYCODE_DPAD_LEFT, AKey.KEYCODE_DPAD_RIGHT -> {
                            val now = System.currentTimeMillis()
                            streak = if (now - lastPress < 350) streak + 1 else 0
                            lastPress = now
                            onScrub((scrubSec ?: pos) + scrubStep(streak, ev.key.nativeKeyCode == AKey.KEYCODE_DPAD_RIGHT, back, forward)); true
                        }
                        // Up goes to the Skip button when one shows, else on to the chapters.
                        AKey.KEYCODE_DPAD_UP -> if (scrubSec == null && onUp != null) { onUp(); true } else false
                        AKey.KEYCODE_DPAD_CENTER, AKey.KEYCODE_ENTER -> { if (scrubSec != null) onCommit() else onToggle(); true }
                        else -> false
                    }
                }
                .focusProperties { canFocus = live }
                .focusable()
                .semantics { contentDescription = timeBarLabel(shown, dur) },
            contentAlignment = Alignment.CenterStart,
        ) {
            Canvas(Modifier.fillMaxWidth().height(20.dp)) {
                val y = size.height / 2
                val t = thick * density
                val cap = t / 2
                val long = size.width - t
                fun at(f: Float) = cap + long * f.coerceIn(0f, 1f)
                fun line(color: Color, from: Float, to: Float, round: StrokeCap = StrokeCap.Round) = drawLine(color, Offset(at(from), y), Offset(at(to), y), t, round)
                line(G.artFill(0.26f), 0f, 1f)
                if (dur > 0) marks.forEach { m -> line(G.artFill(0.30f), (m.start / dur).toFloat(), (m.end / dur).toFloat(), StrokeCap.Butt) }
                line(film, 0f, playedFrac)
                if (scrubSec != null) line(G.artFill(0.7f), minOf(frac, playedFrac), maxOf(frac, playedFrac))
                // Each part of the film starts after a hair of shade.
                if (dur > 0) chapters.drop(1).forEach { c ->
                    val cx = at((c.start / dur).toFloat())
                    drawLine(G.artShade.copy(alpha = 0.75f), Offset(cx, y - t / 2), Offset(cx, y + t / 2), 3f)
                }
                momentTicks(settings, w.id, dur, y, t, ::at)
                if (knob > 0.01f) drawCircle(G.focus, 10f * density * knob, Offset(at(frac), y))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            // Time gone on the left, time left on the right: no sum to do in your head.
            T(clock(shown), Type.label, color = G.onArt, maxLines = 1)
            T("-" + clock((dur - shown).coerceAtLeast(0.0)), Type.label, color = G.onArtDim, maxLines = 1)
        }
    }
}

/** One trickplay tile, cut out of its sheet. Falls back to the episode still. */
@Composable
private fun TrickThumb(trick: Trickplay?, positionMs: Long, w: Item, modifier: Modifier) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    // Sprite sheets are large (10 x 10 tiles each): keep only the few around the scrub point.
    val sheets = remember(trick) { mutableStateMapOf<Int, ImageBitmap>() }
    val loc = trick?.locate(positionMs)
    LaunchedEffect(loc?.first?.index) {
        val sheet = loc?.first ?: return@LaunchedEffect
        if (sheets.containsKey(sheet.index)) return@LaunchedEffect
        val url = graph.catalog.imageUrl(sheet.url) ?: return@LaunchedEffect
        // Bypass Coil's memory cache: the sheet lives here, and only while it's near the scrub point.
        val req = ImageRequest.Builder(context).data(url).memoryCachePolicy(coil3.request.CachePolicy.DISABLED).build()
        val r = SingletonImageLoader.get(context).execute(req)
        (r as? SuccessResult)?.image?.toBitmap()?.asImageBitmap()?.let { bmp ->
            sheets.keys.filter { kotlin.math.abs(it - sheet.index) > 1 }.forEach { sheets.remove(it) }
            sheets[sheet.index] = bmp
        }
    }
    val shape = RoundedCornerShape(G.rCard)
    Box(modifier.background(G.artShade, shape).padding(1.dp).clip(shape)) {
        val bmp = loc?.let { sheets[it.first.index] }
        if (trick != null && loc != null && bmp != null) {
            Canvas(Modifier.fillMaxSize()) {
                drawImage(
                    bmp,
                    srcOffset = IntOffset(loc.second * trick.width, loc.third * trick.height),
                    srcSize = IntSize(trick.width, trick.height),
                    dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                )
            }
        } else Art(w.stillUrl ?: w.backdropUrl ?: w.seriesBackdropUrl, Modifier.fillMaxSize())
    }
}
