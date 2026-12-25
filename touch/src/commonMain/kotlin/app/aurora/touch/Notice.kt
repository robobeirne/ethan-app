package app.aurora.touch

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
 * A second act while the first can still be taken back joins it: "2 removed", and Undo takes back both.
 * A plain line that comes meanwhile stands over it and takes nothing away: Undo keeps its five seconds.
 * A finger swept to a side or down sends a line away.
 */
object Notice {
    const val UNDO_MS = 5_000L
    private const val SHOW_MS = 2_800L

    /** One line. [deeds] are the acts it can still take back, the oldest first. */
    class Line internal constructor(val text: String, internal val deeds: List<Deed>) {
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

    /** Outlives the page the tap was on. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun show(line: String) {
        val l = Line(line, emptyList())
        if (this.line?.undo != null) beside = l else { beside = null; this.line = l }
    }

    /**
     * Says [text] with Undo. The change is on screen already; [undo] takes it back there. After five
     * seconds, or when the next line comes or the app leaves the screen, [commit] tells the server.
     * With no [commit] the server knows already, and [undo] tells it again. [many] is the word for
     * several of these at once: "removed" makes "2 removed".
     */
    fun undoable(text: String, undo: () -> Unit, many: String? = null, commit: (suspend () -> Unit)?) {
        val deed = Deed(undo, commit, many)
        val all = line?.deeds.orEmpty() + deed
        line = Line(if (all.size == 1) text else if (all.all { it.many != null && it.many == many }) "${all.size} $many" else "${all.size} changes made", all)
    }

    /** Carries out what waits. */
    fun settle() {
        val l = line ?: return
        // The line beside it stays for its own time, in its place.
        line = beside; beside = null
        // Undo is over: from here the changes are made, in the order they were asked for.
        val waiting = l.deeds.mapNotNull { it.commit }
        if (waiting.isNotEmpty()) scope.launch { waiting.forEach { it() } }
    }

    fun takeBack() { val l = line ?: return; line = beside; beside = null; l.undo?.invoke() }

    /** Sent away by hand: what it could take back is done now. */
    internal fun away(l: Line) { if (l === beside) beside = null else if (l === line) settle() }

    /** Draws the line. The app's root holds one. [foot] is the room the phone's bar takes. */
    @Composable
    fun Host(scope: BoxScope, foot: Int) = with(scope) {
        val still = app.aurora.touch.design.LocalStill.current
        OnLeave { beside = null; settle() }
        Column(
            Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = (foot + 12).dp).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            listOf(beside, line).forEachIndexed { i, now ->
                // Kept while the line fades, so it does not empty as it goes.
                var last by remember { mutableStateOf<Line?>(null) }
                if (now != null) last = now
                val patience = androidx.compose.ui.platform.LocalAccessibilityManager.current
                LaunchedEffect(now) { if (now != null) {
                    val time = if (now.undo != null) UNDO_MS else SHOW_MS
                    kotlinx.coroutines.delay(patience?.calculateRecommendedTimeoutMillis(time, containsText = true, containsControls = now.undo != null) ?: time)
                    away(now)
                } }
                AnimatedVisibility(now != null, enter = fadeIn(tween(160)) + (if (still) androidx.compose.animation.EnterTransition.None else slideInVertically(app.aurora.touch.design.Motion.soft(false)) { it }), exit = fadeOut(tween(160)) + (if (still) androidx.compose.animation.ExitTransition.None else androidx.compose.animation.slideOutVertically(app.aurora.touch.design.Motion.soft(false)) { it })) {
                    last?.let { l -> Said(l, Modifier.padding(bottom = if (i == 0) 8.dp else 0.dp)) }
                }
            }
        }
    }

    @Composable
    private fun Said(l: Line, modifier: Modifier) {
        val shape = RoundedCornerShape(G.rPanel)
        // How far a finger has moved it. Past a quarter of its width, or half its height, it goes.
        var drawn by remember(l) { mutableStateOf(Offset.Zero) }
        Row(
            modifier
                .graphicsLayer { translationX = drawn.x; translationY = drawn.y; alpha = 1f - (abs(drawn.x) / size.width.coerceAtLeast(1f)).coerceIn(0f, 0.8f) }
                .pointerInput(l) {
                    detectDragGestures(
                        onDragEnd = { if (abs(drawn.x) > size.width / 4f || drawn.y > size.height / 2f) away(l) else drawn = Offset.Zero },
                        onDragCancel = { drawn = Offset.Zero },
                    ) { change, by -> change.consume(); drawn = Offset(drawn.x + by.x, (drawn.y + by.y).coerceAtLeast(0f)) }
                }
                .widthIn(max = 520.dp).shadow(18.dp, shape).clip(shape).background(G.surfaceHi)
                .padding(start = 16.dp, end = if (l.undo != null) 8.dp else 16.dp).heightIn(min = 48.dp)
                .semantics { liveRegion = LiveRegionMode.Polite; dismiss("Send this away") { away(l); true } },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            T(l.text, Type.label, Modifier.weight(1f, fill = false).padding(vertical = 8.dp), color = G.ink, weight = FontWeight.Medium, maxLines = 3)
            if (l.undo != null) Box(Modifier.padding(start = 8.dp).heightIn(min = 48.dp).clickable(role = Role.Button) { takeBack() }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                T("Undo", Type.label, color = if (G.light) G.accent else G.lit(G.accent), weight = FontWeight.Bold)
            }
        }
    }
}

/** Runs [act] when the app leaves the screen. */
@Composable
internal fun OnLeave(act: () -> Unit) {
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) act() }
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
