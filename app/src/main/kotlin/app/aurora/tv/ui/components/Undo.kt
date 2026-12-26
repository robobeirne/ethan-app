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
import androidx.compose.runtime.LaunchedEffect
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
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A slip can be undone. What a press took away is named at the top of the screen, clear of the cards.
 * The Menu key opens a menu as it always does, and its first line brings it back: on a card its own menu, anywhere
 * else a menu for that alone. Focus never moves for it: the row stays under the hand.
 *
 * The offer stands until the next change, a film, or the app leaving the screen, so nobody has to be
 * quick. Another page leaves it its full [STAND_MS] and no more: by then nobody knows what it speaks of.
 *
 * [later] waits with the server until then, for changes the server can't take back.
 * [after] has already happened, and Undo sends its opposite.
 */
object Undo {
    /** How long the words stand on the screen. The offer itself stands longer. */
    const val STAND_MS = 12_000L

    private class Offer(val text: String, val about: String?, val back: () -> Unit, val due: (suspend () -> Unit)?, val failed: () -> Unit, val done: () -> Unit) { var page: Any? = null; val at = clock() }

    private var offer by mutableStateOf<Offer?>(null)
    /** The time an offer runs on. Tests set it. */
    internal var clock: () -> Long = { android.os.SystemClock.uptimeMillis() }
    /** Tests put a scope of their own here. */
    var scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val text: String? get() = offer?.text

    /** The line of every menu while something can be taken back. In a menu of [title], a change made to another one names that one. */
    fun line(title: String? = null): String? = offer?.let { o ->
        val what = o.text.replaceFirstChar(Char::lowercase)
        if (o.about == null || o.about == title) "Undo: $what" else "Undo for ${o.about}: $what"
    }

    /** Whether that line stands first in a menu of [title]: about this very title, or while the words on the screen still say so. Later OK plays, as in every menu. */
    fun leads(title: String?): Boolean = offer?.let { it.about == null || it.about == title || clock() - it.at <= STAND_MS } == true

    private var asking by mutableStateOf(false)
    /** The Menu key where nothing has a menu of its own. False when there is nothing to take back. */
    fun ask(): Boolean { if (offer == null) return false; asking = true; return true }

    /** The screen has already let go of it. [commit] tells the server once nobody has taken it back. */
    fun later(text: String, about: String? = null, back: () -> Unit, done: () -> Unit = {}, commit: suspend () -> Unit) =
        put(Offer(text, about, back, commit, { back(); Toast.show("Couldn’t reach Silo. Nothing was removed.") }, done))

    /** The server has it already. [reverse] sends the opposite. */
    fun after(text: String, about: String? = null, reverse: () -> Unit) = put(Offer(text, about, reverse, null, {}, {}))

    private fun put(o: Offer) {
        flush()
        offer = o
    }

    /** A key was pressed on [page]. The offer belongs to the page it was made on. On another it lasts as long as its words. */
    fun on(page: Any) {
        val o = offer ?: return
        if (o.page == null) o.page = page else if (o.page != page && clock() - o.at > STAND_MS) flush()
    }

    /** Takes it back. False when there is nothing to take back. */
    fun take(): Boolean {
        val o = offer ?: return false
        offer = null
        o.back()
        // What waited was never sent, so it is undone here and now. A change sent back to the server speaks for itself once the server agrees.
        if (o.due != null) Toast.show("Undone")
        return true
    }

    /** Sends what still waits, now: another removal, another profile, or the app leaving the screen. */
    fun flush() {
        val o = offer ?: return
        offer = null
        val due = o.due ?: return
        scope.launch { try { due(); o.done() } catch (e: CancellationException) { throw e } catch (e: Exception) { o.failed() } }
    }

    @Composable
    fun Host() {
        val now = offer
        // The words stay while the bar fades, when there is no offer any more.
        var last by remember { mutableStateOf("") }
        if (now != null) last = now.text
        val ctx = androidx.compose.ui.platform.LocalContext.current
        var gone by remember(now) { mutableStateOf(false) }
        LaunchedEffect(now) {
            val spoken = readsAloud(ctx)
            if (now != null && !spoken) { delay(STAND_MS); gone = true }
        }
        OptionPanel(last.takeIf { asking }, listOf("undo" to "Undo", "keep" to "Leave it"), null, ticks = false, onPick = { if (it == "undo") take() }) { asking = false }
        val up = now != null && !gone && FocusTrail.panels == 0
        AnimatedVisibility(up, enter = fadeIn(tween(Motion.ms(G.fast))) + slideInVertically(Motion.soft()) { -it / 24 }, exit = fadeOut(tween(Motion.ms(G.normal)))) {
            Box(Modifier.fillMaxSize().stepsBack(foot = false).padding(top = G.safeTop, end = G.safeX), contentAlignment = Alignment.TopEnd) {
                Row(
                    Modifier.background(G.surface, RoundedCornerShape(G.rCard)).padding(horizontal = 16.dp).height(40.dp)
                        .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite; contentDescription = "$last. Press Menu for Undo." },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    T(last, Type.meta, color = G.ink, maxLines = 1)
                    Gap(w = 16.dp)
                    T("Press", Type.meta, color = G.inkDim)
                    Gap(w = 8.dp)
                    // The key itself, drawn as it is on the remote. An outline, never the white of a thing in focus: OK does not work it.
                    Box(Modifier.size(26.dp).border(1.dp, G.inkDim, RoundedCornerShape(G.rSmall)), contentAlignment = Alignment.Center) { Icon(Icons.menuKey, 16.dp, G.ink) }
                    Gap(w = 8.dp)
                    T("for Undo", Type.meta, color = G.inkDim)
                }
            }
        }
    }
}
