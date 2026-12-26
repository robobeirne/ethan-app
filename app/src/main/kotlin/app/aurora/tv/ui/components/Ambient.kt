package app.aurora.tv.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import app.aurora.silo.Item
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.theme.Motion
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

/**
 * Plays the title's theme song quietly while its page is open, then fades it
 * out. Off unless the profile turns it on; nothing plays without a theme.
 */
@Composable
fun ThemeMusic(item: Item) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    if (!graph.settings.themeMusic) return
    var url by remember(item.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(item.id) {
        delay(900) // let the page settle; skip it entirely when someone is only passing through
        if (graph.catalog.themeSongsOn()) url = runCatching { graph.catalog.themeSong(item) }.getOrNull()
    }
    val u = url ?: return
    val player = remember(u) {
        ExoPlayer.Builder(context).build().apply { volume = 0f; setMediaItem(MediaItem.fromUri(u)); prepare(); playWhenReady = true }
    }
    LaunchedEffect(player) {
        repeat(20) { player.volume = 0.3f * (it + 1) / 20f; delay(100) }
    }
    DisposableEffect(player) { onDispose { fadeAway(player.volume, { player.volume = it }) { player.release() } } }
}

/** How long the music takes to go once its page is left. */
internal const val MUSIC_OUT_MS = 600L

/** Takes a sound from [from] down to nothing over [MUSIC_OUT_MS], then calls [done]. The page is gone by then, so it runs on the main thread by itself. */
internal fun fadeAway(from: Float, set: (Float) -> Unit, done: () -> Unit) {
    val main = android.os.Handler(android.os.Looper.getMainLooper())
    val steps = 12
    for (i in 1..steps) main.postDelayed({
        // The ear hears loudness in ratios: a square falls evenly.
        val left = 1f - i / steps.toFloat()
        set(from * left * left)
        if (i == steps) done()
    }, MUSIC_OUT_MS * i / steps)
}

/**
 * Library artwork that drifts across the screen after a few idle minutes, with
 * the title and the time. Any button returns to where you were.
 */
@Composable
fun Screensaver() {
    val graph = LocalGraph.current
    val view = LocalView.current
    val items = remember {
        graph.memoryHome().orEmpty().flatMap { it.items }.filter { it.backdropUrl != null && !it.isEpisode }.distinctBy { it.id }.shuffled().take(30)
    }
    var i by remember { mutableIntStateOf(0) }
    var now by remember { mutableStateOf(Date()) }
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    LaunchedEffect(items) {
        var shown = 0L
        while (true) {
            delay(1000); now = Date(); shown++
            if (shown % 14 == 0L && items.isNotEmpty()) i = (i + 1) % items.size
            // After two hours hand the screen back to Fire OS so the TV can sleep.
            if (shown > 7200) { view.keepScreenOn = false }
        }
    }
    val drift = rememberInfiniteTransition(label = "drift")
    val zoom by drift.animateFloat(1f, 1.08f, infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Reverse), label = "zoom")
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Crossfade(items.getOrNull(i), animationSpec = tween(2000), label = "saver") { it ->
            Box(Modifier.fillMaxSize()) {
                if (it != null) {
                    Art(it.backdropUrl, Modifier.fillMaxSize().graphicsLayer { val z = if (Motion.reduced) 1f else zoom; scaleX = z; scaleY = z }, placeholder = Color.Black)
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color(0xCC000000))))
                    Column(Modifier.align(Alignment.BottomStart).padding(start = G.safeX, bottom = G.safeBottom + 12.dp)) {
                        TitleArt(it, maxWidth = 360.dp, height = 80.dp)
                        it.year?.let { y -> T("$y", Type.meta) }
                    }
                }
            }
        }
        T(DateFormat.getTimeInstance(DateFormat.SHORT).format(now), Type.headline, Modifier.align(Alignment.TopEnd).padding(top = G.safeTop, end = G.safeX), size = 40.sp, shadow = true)
    }
}
