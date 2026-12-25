package app.aurora.tv.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.Motion
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A slip can be undone. What a press took away stays named at the foot of the screen for a few
 * seconds, and the Menu key brings it back. Focus never moves for it: the row stays under the hand.
 *
 * [later] waits with the server until the time is up, for changes the server can't take back.
 * [after] has already happened, and Undo sends its opposite.
 */
object Undo {
    const val STAND_MS = 6_000L

    private class Offer(val text: String, val back: () -> Unit, val due: (suspend () -> Unit)?, val failed: () -> Unit, val done: () -> Unit, var timer: Job? = null)

    private var offer by mutableStateOf<Offer?>(null)
    /** Tests put a scope of their own here. */
    var scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val text: String? get() = offer?.text

    /** The screen has already let go of it. [commit] tells the server once nobody has taken it back. */
    fun later(text: String, back: () -> Unit, done: () -> Unit = {}, commit: suspend () -> Unit) =
        put(Offer(text, back, commit, { back(); Toast.show("Couldn't reach Silo. Nothing was removed.") }, done))

    /** The server has it already. [reverse] sends the opposite. */
    fun after(text: String, reverse: () -> Unit) = put(Offer(text, reverse, null, {}, {}))

    private fun put(o: Offer) {
        flush()
        offer = o
        o.timer = scope.launch { delay(STAND_MS); if (offer === o) flush() }
    }

    /** The Menu key while an offer stands. False when there is nothing to take back. */
    fun take(): Boolean {
        val o = offer ?: return false
        offer = null
        o.timer?.cancel()
        o.back()
        // What waited was never sent, so it is undone here and now. A change sent back to the server speaks for itself once the server agrees.
        if (o.due != null) Toast.show("Undone")
        return true
    }

    /** Sends what still waits, now: another removal, another profile, or the app leaving the screen. */
    fun flush() {
        val o = offer ?: return
        offer = null
        o.timer?.takeIf { it.isActive }?.let { t -> if (o.due == null) t.cancel() }
        val due = o.due ?: return
        scope.launch { try { due(); o.done() } catch (e: CancellationException) { throw e } catch (e: Exception) { o.failed() } }
    }

    @Composable
    fun Host() {
        val now = offer
        // The words stay while the bar fades, when there is no offer any more.
        var last by remember { mutableStateOf("") }
        if (now != null) last = now.text
        AnimatedVisibility(now != null, enter = fadeIn(tween(Motion.ms(G.fast))) + slideInVertically(Motion.soft()) { it / 24 }, exit = fadeOut(tween(Motion.ms(G.normal)))) {
            Box(Modifier.fillMaxSize().padding(bottom = G.safeBottom, end = G.safeX), contentAlignment = Alignment.BottomEnd) {
                Row(
                    Modifier.background(G.surface.copy(alpha = 0.94f), RoundedCornerShape(50)).padding(horizontal = 16.dp).height(40.dp)
                        .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite; contentDescription = "$last. Press Menu to undo." },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    T(last, Type.meta, color = G.ink, maxLines = 1)
                    Gap(w = 16.dp)
                    T("Press", Type.meta, color = G.inkDim)
                    Gap(w = 8.dp)
                    // The key itself, drawn as it is on the remote. An outline, never the white of a thing in focus: OK does not work it.
                    Box(Modifier.size(26.dp).border(1.dp, G.inkDim, RoundedCornerShape(G.rSmall)), contentAlignment = Alignment.Center) { Icon(Icons.menuKey, 16.dp, G.ink) }
                    Gap(w = 8.dp)
                    T("to undo", Type.meta, color = G.inkDim)
                }
            }
        }
    }
}
