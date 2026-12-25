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
import androidx.compose.runtime.remember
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

/** How far before a panel its light begins, and how much of the page it covers where the words stand. */
private val FALL = 144.dp
/** Where the words of a panel stand its ground is whole, in every look: one honest material, and no poster under a line of text. */
internal const val PAPER = 1f
internal const val NIGHT = 1f
/** The ground is whole this far before the panel, which keeps its own words 24 dp in: 40 dp before the first letter. */
private val WHOLE = 16.dp
/** From nothing to [full] at [edge] of the way across, slow at both ends, and even from there on. */
private fun fall(c: Color, edge: Float, full: Float, steps: Int = 16): Brush = Brush.horizontalGradient(*Array(steps + 1) { i -> val x = i / steps.toFloat(); x * edge to c.copy(alpha = full * x * x * (3 - 2 * x)) }, 1f to c.copy(alpha = full))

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
     * The page steps back a little and one fall of the light goes over it from the side, as the player's
     * sheets have it from below: no wall and no edge. It is whole before the first word, so nothing of the
     * page stands under one. A bright look's fall is its paper, over a page dimmed with its ink.
     */
    @Composable
    fun Ground(shown: Boolean, width: Dp) {
        AnimatedVisibility(shown, enter = fadeIn(Motion.soft()), exit = fadeOut(Motion.soft())) {
            val ground = G.panel.copy(alpha = 1f)
            val bright = ground.luminance() > 0.4f
            Box(Modifier.fillMaxSize().background(if (bright) G.ink.copy(alpha = 0.34f) else ground.copy(alpha = 0.42f)), contentAlignment = Alignment.CenterEnd) {
                Box(Modifier.fillMaxHeight().width(width + FALL).background(remember(ground, width) { fall(ground, (FALL - WHOLE) / (width + FALL), if (bright) PAPER else NIGHT) }))
            }
        }
    }
}
