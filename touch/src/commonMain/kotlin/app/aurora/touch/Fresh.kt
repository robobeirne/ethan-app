package app.aurora.touch

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import app.aurora.touch.design.G
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Asks the server again for what stands on screen, without emptying it: when a page is pulled down,
 * and by itself when the app comes back after a minute away. What was watched on the TV is then
 * right on the phone.
 */
object Fresh {
    /** Grows by one each time everything in view should be asked for again. */
    var round by mutableIntStateOf(0)
        private set
    /** The answers still on their way. */
    internal var busy by mutableIntStateOf(0)
    /** Tests set their own clock. */
    var clock: TimeSource = TimeSource.Monotonic
    private var left: TimeMark? = null
    const val AWAY = 60

    fun ask() { round++ }
    fun away() { left = clock.markNow() }
    fun back() { val l = left ?: return; left = null; if (l.elapsedNow().inWholeSeconds >= AWAY) ask() }

    /** Watches the app leave and come back. The library holds one. */
    @Composable
    fun Watch() {
        val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
        DisposableEffect(owner) {
            val o = androidx.lifecycle.LifecycleEventObserver { _, e ->
                if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) away() else if (e == androidx.lifecycle.Lifecycle.Event.ON_START) back()
            }
            owner.lifecycle.addObserver(o)
            onDispose { owner.lifecycle.removeObserver(o) }
        }
    }

    /** A page that asks again when it is pulled down. A screen reader finds the same under its actions. */
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun Pull(content: @Composable () -> Unit) {
        var pulled by remember { mutableStateOf(false) }
        val state = rememberPullToRefreshState()
        LaunchedEffect(pulled) {
            if (!pulled) return@LaunchedEffect
            ask()
            // Long enough to be seen, and no longer than the answers take.
            delay(500)
            kotlinx.coroutines.withTimeoutOrNull(15_000) { androidx.compose.runtime.snapshotFlow { busy }.first { it == 0 } }
            pulled = false
        }
        PullToRefreshBox(
            pulled, { pulled = true }, Modifier.fillMaxSize().semantics { customActions = listOf(CustomAccessibilityAction("Refresh") { pulled = true; true }) }, state,
            indicator = {
                PullToRefreshDefaults.Indicator(state, pulled, Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.statusBars), containerColor = G.surfaceHi, color = G.accent)
            },
        ) { Box(Modifier.fillMaxSize()) { content() } }
    }
}
