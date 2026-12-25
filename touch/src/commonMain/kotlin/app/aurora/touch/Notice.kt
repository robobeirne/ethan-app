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
 * A short line after an action: "Added to My List". It stands low on the screen, or high when the
 * finger was low, so it never covers what the person just touched.
 *
 * An action that takes something away shows its line with Undo for five seconds. What it does on
 * the server waits those seconds, so Undo is certain and needs no second call.
 */
object Notice {
    const val UNDO_MS = 5_000L
    private const val SHOW_MS = 2_800L

    class Line(val text: String, val undo: (() -> Unit)?, val commit: (suspend () -> Unit)?)

    var line by mutableStateOf<Line?>(null)
        private set
    val text: String? get() = line?.text

    /** Where the last finger came down, as a share of the screen's height. The app's root writes it. */
    var touched = 0f
    private var high by mutableStateOf(false)
    /** Outlives the page the tap was on. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun show(line: String) = put(Line(line, null, null))

    /**
     * Says [text] with Undo. The change is on screen already; [undo] takes it back there. After five
     * seconds, or when the next line comes or the app leaves the screen, [commit] tells the server.
     * With no [commit] the server knows already, and [undo] tells it again.
     */
    fun undoable(text: String, undo: () -> Unit, commit: (suspend () -> Unit)?) = put(Line(text, undo, commit))

    private fun put(l: Line) {
        settle()
        high = touched > 0.6f
        line = l
    }

    /** Carries out what waits. */
    fun settle() {
        val l = line ?: return
        line = null
        // Undo is over: from here the change is made.
        l.commit?.let { c -> scope.launch { c() } }
    }

    fun takeBack() { val l = line ?: return; line = null; l.undo?.invoke() }

    /** Draws the line. The app's root holds one. [foot] is the room the phone's bar takes. */
    @Composable
    fun Host(scope: BoxScope, foot: Int) = with(scope) {
        val now = line
        // Kept while the line fades, so it does not empty as it goes.
        var last by remember { mutableStateOf<Line?>(null) }
        if (now != null) last = now
        LaunchedEffect(now) { if (now != null) { kotlinx.coroutines.delay(if (now.undo != null) UNDO_MS else SHOW_MS); if (line === now) settle() } }
        OnLeave { settle() }
        val place = if (high) Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.statusBars).padding(top = 12.dp)
        else Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = (foot + 12).dp)
        val side = if (high) -1 else 1
        AnimatedVisibility(now != null, place.padding(horizontal = 24.dp), enter = fadeIn(tween(160)) + slideInVertically(tween(220)) { it / 2 * side }, exit = fadeOut(tween(140))) {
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
