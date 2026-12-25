package app.aurora.tv.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.Motion

/**
 * Side panels, drawn at the root of the app. A panel drawn inside its page left the side bar's icons
 * bright beside a dimmed page; from here the whole screen dims as one. Where no host stands (a piece
 * of the app drawn on its own) a panel is drawn where it is called.
 */
object Side {
    private class Layer(val content: @Composable () -> Unit)
    private val layers = mutableStateListOf<Layer>()
    private var hosts by mutableIntStateOf(0)

    @Composable
    fun Panel(content: @Composable () -> Unit) {
        val now by rememberUpdatedState(content)
        if (hosts == 0) { content(); return }
        DisposableEffect(Unit) {
            val l = Layer { now() }
            layers += l
            onDispose { layers -= l }
        }
    }

    @Composable
    fun Host() {
        DisposableEffect(Unit) { hosts++; onDispose { hosts-- } }
        layers.forEach { l -> key(l) { l.content() } }
    }

    /**
     * The whole screen steps back by one measure, and the panel's own ground is solid: nothing under it
     * shows through its words. A dark look dims to its own dark and the panel comes out of it. A bright
     * look dims with its ink, never to white, and the panel is a sheet of its paper with a soft shadow.
     */
    @Composable
    fun Ground(shown: Boolean, width: Dp) {
        AnimatedVisibility(shown, enter = fadeIn(Motion.soft()), exit = fadeOut(Motion.soft())) {
            val ground = G.panel.copy(alpha = 1f)
            val bright = ground.luminance() > 0.4f
            Box(Modifier.fillMaxSize().background(if (bright) G.ink.copy(alpha = 0.5f) else ground.copy(alpha = 0.62f)), contentAlignment = Alignment.CenterEnd) {
                val edge = 24f / (width.value + 24f)
                Box(Modifier.fillMaxHeight().width(width + 24.dp).background(
                    if (bright) Brush.horizontalGradient(0f to Color.Transparent, edge to G.ink.copy(alpha = 0.3f), edge to ground, 1f to ground)
                    else Brush.horizontalGradient(0f to ground.copy(alpha = 0f), edge / 3 to ground.copy(alpha = 0.8f), edge to ground),
                ))
            }
        }
    }
}
