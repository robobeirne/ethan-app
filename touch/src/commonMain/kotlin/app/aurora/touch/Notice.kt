package app.aurora.touch

import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aurora.touch.design.G
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * A short line after an action: "Added to My List". It stands low on the screen, over the bar and
 * near the thumb.
 *
 * An action that takes something away shows its line with Undo for five seconds, longer for who
 * asked their device for more time to act. What it does on
 * the server waits those seconds, so Undo is certain and needs no second call.
 *
 * A second act of the same kind while the first can still be taken back joins it: "2 removed", and Undo
 * takes back both. An act of another kind settles what came before, and Undo is for the new one alone.
 * A plain line that comes meanwhile stands under it in the same pill and takes nothing away: Undo keeps
 * its five seconds. A finger swept to a side or down sends the pill away.
 */
object Notice {
    const val UNDO_MS = 5_000L
    private const val SHOW_MS = 2_800L
    private const val OFFER_MS = 6_000L

    /** One line. [deeds] are the acts it can still take back, the oldest first. */
    class Line internal constructor(val text: String, internal val deeds: List<Deed>, val word: String? = null, val act: (() -> Unit)? = null) {
        val undo: (() -> Unit)? get() = if (deeds.isEmpty()) null else ({ deeds.asReversed().forEach { it.undo() } })
    }

    /** Something done, how to take it back and what the server is told once that is over. [many] says what several of its kind are together. */
    internal class Deed(val undo: () -> Unit, val commit: (suspend () -> Unit)?, val many: String?)

    var line by mutableStateOf<Line?>(null)
        private set
    /** A plain line said while [line] can still be taken back. */
    var beside by mutableStateOf<Line?>(null)
        private set
    val text: String? get() = beside?.text ?: line?.text
    /** How far the page moves up while the pill stands, in dp, so that the card that was changed is not under it. */
    var room by mutableStateOf(0)
        private set

    /** Outlives the page the tap was on. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun show(line: String) = put(Line(line, emptyList()))

    /** Says [text] with a button, [word], that leads on: "Waits for Wi-Fi", Settings. It stands longer, for there is something to press. */
    fun offer(text: String, word: String, act: () -> Unit) = put(Line(text, emptyList(), word, act))

    private fun put(l: Line) {
        if (this.line?.undo != null) beside = l else { beside = null; line = l }
    }

    /**
     * Says [text] with Undo. The change is on screen already; [undo] takes it back there. After five
     * seconds, or when the next line comes or the app leaves the screen, [commit] tells the server.
     * With no [commit] the server knows already, and [undo] tells it again. [many] is the word for
     * several of these at once: "removed" makes "2 removed".
     */
    fun undoable(text: String, undo: () -> Unit, many: String? = null, commit: (suspend () -> Unit)?) {
        val before = line?.deeds.orEmpty()
        // Only like joins like: one Undo for two different acts would take back more than was meant.
        val joins = many != null && before.isNotEmpty() && before.all { it.many == many }
        if (!joins) carryOut(before)
        val all = (if (joins) before else emptyList()) + Deed(undo, commit, many)
        line = Line(if (all.size == 1) text else "${all.size} $many", all)
    }

    /** Carries out what waits. */
    fun settle() {
        val l = line ?: return
        // The line beside it stays for its own time, in its place.
        line = beside; beside = null
        carryOut(l.deeds)
    }

    /** Undo is over: from here the changes are made, in the order they were asked for. */
    private fun carryOut(deeds: List<Deed>) {
        val waiting = deeds.mapNotNull { it.commit }
        if (waiting.isNotEmpty()) scope.launch { waiting.forEach { it() } }
    }

    fun takeBack() { val l = line ?: return; line = beside; beside = null; l.undo?.invoke() }

    /** Its time is over: what it could take back is done now. */
    internal fun away(l: Line) { if (l === beside) beside = null else if (l === line) settle() }

    /** The pill sent away by hand, with all that stands in it. */
    internal fun sweep() { beside = null; settle() }

    /**
     * Draws the pill. The app's root holds one. [foot] is the room the phone's bar takes. It lies on a shade
     * that softens what is under it, and where the card it speaks of would lie there too, the page moves up by [room].
     */
    @Composable
    fun Host(scope: BoxScope, foot: Int) = with(scope) {
        val still = app.aurora.touch.design.LocalStill.current
        OnLeave { beside = null; settle() }
        val patience = androidx.compose.ui.platform.LocalAccessibilityManager.current
        listOf(line, beside).forEach { now -> LaunchedEffect(now) { if (now != null) {
            val time = if (now.undo != null) UNDO_MS else if (now.act != null) OFFER_MS else SHOW_MS
            kotlinx.coroutines.delay(patience?.calculateRecommendedTimeoutMillis(time, containsText = true, containsControls = now.undo != null || now.act != null) ?: time)
            away(now)
        } } }
        // Kept while the pill fades, so it does not empty as it goes.
        var last by remember { mutableStateOf<Pair<Line, Line?>?>(null) }
        line?.let { last = it to beside }
        val high = windowHigh()
        val density = androidx.compose.ui.platform.LocalDensity.current.density
        val letters = androidx.compose.ui.platform.LocalDensity.current.fontScale
        // Two lines at large text: the page gives way to the pill as it stands.
        var tall by remember { mutableStateOf(PILL) }
        val sill = foot + with(androidx.compose.ui.platform.LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp().value.toInt() }
        val give = remember(last?.first, sill, high, tall, letters) { giveWay(Touched.at?.let { it.y / density }, Touched.card?.let { it.first / density to it.second / density }, high, sill, tall, letters) }
        androidx.compose.runtime.SideEffect { room = if (line?.undo != null) give else 0 }
        val shade = Brush.verticalGradient(0f to Color.Transparent, 0.4f to G.ground.copy(alpha = 0.72f), 0.78f to G.ground.copy(alpha = 0.72f), 1f to Color.Transparent)
        AnimatedVisibility(
            line != null, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = foot.dp),
            enter = fadeIn(tween(160)) + (if (still) androidx.compose.animation.EnterTransition.None else slideInVertically(app.aurora.touch.design.Motion.soft(false)) { it / 2 }),
            exit = fadeOut(tween(160)) + (if (still) androidx.compose.animation.ExitTransition.None else slideOutVertically(app.aurora.touch.design.Motion.soft(false)) { it / 2 }),
        ) {
            last?.let { (l, second) -> Box(Modifier.fillMaxWidth().background(shade).padding(start = 24.dp, end = 24.dp, top = 48.dp, bottom = 12.dp), contentAlignment = Alignment.Center) { Box(Modifier.onSizeChanged { tall = (it.height / density).toInt() }) { Said(l, second) } } }
        }
    }

    /** The button of [l] was pressed: its line has done its work. */
    private fun lead(l: Line) { away(l); l.act?.invoke() }

    @Composable
    private fun Press(word: String, act: () -> Unit) = Box(Modifier.padding(start = 8.dp).heightIn(min = 48.dp).clickable(role = Role.Button, onClick = act).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
        T(word, Type.label, color = if (G.light) G.accent else G.lit(G.accent), weight = FontWeight.Bold, maxLines = 1)
    }

    @Composable
    private fun Said(l: Line, second: Line?) {
        val shape = RoundedCornerShape(G.rPanel)
        // How far a finger has moved it. Past a quarter of its width, or half its height, it goes.
        var drawn by remember(l) { mutableStateOf(Offset.Zero) }
        Column(
            Modifier
                .graphicsLayer { translationX = drawn.x; translationY = drawn.y; alpha = 1f - (abs(drawn.x) / size.width.coerceAtLeast(1f)).coerceIn(0f, 0.8f) }
                .pointerInput(l) {
                    detectDragGestures(
                        onDragEnd = { if (abs(drawn.x) > size.width / 4f || drawn.y > size.height / 2f) sweep() else drawn = Offset.Zero },
                        onDragCancel = { drawn = Offset.Zero },
                    ) { change, by -> change.consume(); drawn = Offset(drawn.x + by.x, (drawn.y + by.y).coerceAtLeast(0f)) }
                }
                .widthIn(max = 520.dp).shadow(18.dp, shape).clip(shape).background(G.surfaceHi)
                .padding(start = 16.dp, end = if (l.undo != null || l.act != null) 8.dp else 16.dp)
                .semantics { liveRegion = LiveRegionMode.Polite; dismiss("Send this away") { sweep(); true } },
        ) {
            Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                T(l.text, Type.label, Modifier.weight(1f, fill = false).padding(vertical = 8.dp), color = G.ink, weight = FontWeight.Medium, maxLines = 3)
                if (l.undo != null) Press("Undo") { takeBack() } else if (l.act != null) Press(l.word.orEmpty()) { lead(l) }
            }
            if (second != null) Row(verticalAlignment = Alignment.CenterVertically) {
                T(second.text, Type.meta, Modifier.weight(1f, fill = false).padding(end = 8.dp, bottom = 12.dp), color = G.inkDim, maxLines = 3)
                if (second.act != null) Press(second.word.orEmpty()) { lead(second) }
            }
        }
    }
}

/**
 * How far a page [high] dp tall moves up for the pill of [tall] dp that stands right above the bar, which with the
 * system's own takes [sill] at its foot. [card] is the top and the foot of the card whose menu was open, [touch] where
 * the finger last came down on a page: what was changed is the one or the other. Nothing under the pill, nothing moves.
 */
internal fun giveWay(touch: Float?, card: Pair<Float, Float>?, high: Int, sill: Int, tall: Int = PILL, letters: Float = 1f): Int {
    // A card has a line under it, two with large letters, and a row reaches a little beyond the finger.
    val under = if (letters >= PLAIN) (UNDER_CARD * letters).toInt() else UNDER_CARD
    val (top, foot) = card?.let { (a, b) -> a to b + under } ?: touch?.let { it - 28f to it + 28f } ?: return 0
    val bar = high - sill
    val pill = bar - tall - PILL_AIR
    return if (top >= bar || foot <= pill) 0 else (foot - pill).toInt().coerceAtMost(tall + PILL_AIR + under)
}

/** The pill with one line of words, the air around it, and the line under a card. */
private const val PILL = 48
private const val PILL_AIR = 20
private const val UNDER_CARD = 40

/** Runs [act] when the app leaves the screen, and [back] when it comes back. */
@Composable
internal fun OnLeave(back: () -> Unit = {}, act: () -> Unit) {
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) act() else if (e == androidx.lifecycle.Lifecycle.Event.ON_START) back() }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o) }
    }
}

/** The words when a call to the server fails after a tap. */
const val NO_REACH = "Couldn't reach Silo. Try again."

const val DEMO_PLAY = "Demo titles have no video. Sign in to your server to play."

/** Opens the player, or says why the demo can't. */
fun TouchEnv.start(item: app.aurora.silo.Item, request: app.aurora.silo.PlayRequest) {
    if (demo) Notice.show(DEMO_PLAY) else play(item, request)
}
