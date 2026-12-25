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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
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

/**
 * A short line after an action: "Added to My List". It stands low on the screen, over the bar and
 * near the thumb.
 *
 * An action that takes something away shows its line with Undo for five seconds, longer for who
 * asked their device for more time to act. What it does on
 * the server waits those seconds, so Undo is certain and needs no second call.
 *
 * A second act while the first can still be taken back joins it: "2 removed", and Undo takes back both.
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
    val text: String? get() = line?.text

    /** Outlives the page the tap was on. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun show(line: String) { settle(); this.line = Line(line, emptyList()) }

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
        line = null
        // Undo is over: from here the changes are made, in the order they were asked for.
        val waiting = l.deeds.mapNotNull { it.commit }
        if (waiting.isNotEmpty()) scope.launch { waiting.forEach { it() } }
    }

    fun takeBack() { val l = line ?: return; line = null; l.undo?.invoke() }

    /** Draws the line. The app's root holds one. [foot] is the room the phone's bar takes. */
    @Composable
    fun Host(scope: BoxScope, foot: Int) = with(scope) {
        val now = line
        // Kept while the line fades, so it does not empty as it goes.
        var last by remember { mutableStateOf<Line?>(null) }
        if (now != null) last = now
        val patience = androidx.compose.ui.platform.LocalAccessibilityManager.current
        LaunchedEffect(now) { if (now != null) {
            val time = if (now.undo != null) UNDO_MS else SHOW_MS
            kotlinx.coroutines.delay(patience?.calculateRecommendedTimeoutMillis(time, containsText = true, containsControls = now.undo != null) ?: time)
            if (line === now) settle()
        } }
        OnLeave { settle() }
        val still = app.aurora.touch.design.LocalStill.current
        val place = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = (foot + 12).dp)
        AnimatedVisibility(now != null, place.padding(horizontal = 24.dp), enter = fadeIn(tween(160)) + (if (still) androidx.compose.animation.EnterTransition.None else slideInVertically(app.aurora.touch.design.Motion.soft(false)) { it }), exit = fadeOut(tween(160)) + (if (still) androidx.compose.animation.ExitTransition.None else androidx.compose.animation.slideOutVertically(app.aurora.touch.design.Motion.soft(false)) { it })) {
            val l = last ?: return@AnimatedVisibility
            val shape = RoundedCornerShape(G.rPanel)
            Row(
                Modifier.widthIn(max = 520.dp).shadow(18.dp, shape).clip(shape).background(G.surfaceHi)
                    .padding(start = 16.dp, end = if (l.undo != null) 8.dp else 16.dp).heightIn(min = 48.dp).semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                T(l.text, Type.label, Modifier.weight(1f, fill = false).padding(vertical = 8.dp), color = G.ink, weight = FontWeight.Medium, maxLines = 3)
                if (l.undo != null) Box(Modifier.padding(start = 8.dp).heightIn(min = 48.dp).clickable(role = Role.Button) { takeBack() }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    T("Undo", Type.label, color = if (G.light) G.accent else G.lit(G.accent), weight = FontWeight.Bold)
                }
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
