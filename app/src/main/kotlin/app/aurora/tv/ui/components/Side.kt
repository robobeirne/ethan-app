package app.aurora.tv.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.Motion

/** How far before a panel its light begins to go. */
private val FALL = 112.dp
/** Where the words of a panel stand its ground is whole, in every look: one honest material, and no letter of the page under a line of text. */
internal const val PAPER = 1f
internal const val NIGHT = 1f
/** The ground is whole this far before the panel, which keeps its own words 24 dp in: 40 dp before the first letter. */
private val WHOLE = 16.dp
/** The page behind steps back this far on a dark look, and on a bright one. */
internal const val BACK_DARK = 0.52f
internal const val BACK_LIGHT = 0.30f
/** How far under the last line of a panel its ground is whole, and over how much more it lets go. */
private val UNDER = 24.dp
private val MELT = 120.dp
/** How much of the ground is gone under the list: the page there is as clear as beside it. */
private const val LET_GO = 1f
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
     * The page steps back and one fall of the light goes over it from the side, as the player's sheets have it
     * from below. It is whole before the first word and there before the words are, so no letter of the page ever
     * shows through a panel's own. On a bright look the panel is a sheet of its paper with a soft shadow on the page. With [tall] it ends under its last line, and the page is there again.
     */
    @Composable
    fun Ground(shown: Boolean, width: Dp, /** How far down the panel's list reaches: its ground ends there. Null for a panel which fills the height. */ tall: (() -> Dp)? = null) {
        AnimatedVisibility(shown, enter = fadeIn(tween(Motion.ms(G.fast))), exit = fadeOut(tween(Motion.ms(G.normal)))) {
            val ground = G.panel.copy(alpha = 1f)
            val bright = ground.luminance() > 0.4f
            Box(Modifier.fillMaxSize().background(if (bright) G.ink.copy(alpha = BACK_LIGHT) else ground.copy(alpha = BACK_DARK)), contentAlignment = Alignment.CenterEnd) {
                val list = tall?.invoke()?.takeIf { it > 0.dp }
                if (bright) {
                    // A sheet of the look's paper hung from the top corner, as long as its list. It lies on the page: a soft shadow, and no edge of its own.
                    val shade = G.ink; val low = list?.let { it + UNDER }
                    Box(Modifier.fillMaxHeight().width(width + WHOLE).drawBehind {
                        val foot = low?.toPx()?.coerceAtMost(size.height) ?: size.height; val end = foot >= size.height - UNDER.toPx(); val r = if (end) 0f else G.rPanel.toPx() * 2
                        val over = r + 40.dp.toPx(); val h = if (end) size.height + over else foot
                        for (i in 1..8) { val s = i * i * 0.5f * density; drawRoundRect(shade.copy(alpha = 0.036f), Offset(-s, -over), Size(size.width + s + over, h + over + s), CornerRadius(r + s)) }
                        drawRoundRect(ground, Offset(0f, -over), Size(size.width + over, h + over), CornerRadius(r))
                    })
                } else Box(Modifier.fillMaxHeight().width(width + FALL).graphicsLayer { compositingStrategy = if (list == null) CompositingStrategy.Auto else CompositingStrategy.Offscreen }.drawWithCache {
                    val side = fall(ground, (FALL - WHOLE) / (width + FALL), NIGHT)
                    val from = list?.let { (it + UNDER).toPx() }?.takeIf { it < size.height }
                    val foot = from?.let { y -> Brush.verticalGradient(*Array(13) { i -> val x = i / 12f; x to Color.Black.copy(alpha = 1f - LET_GO * x * x * (3 - 2 * x)) }, startY = y, endY = y + MELT.toPx()) }
                    onDrawBehind { drawRect(side); if (foot != null) drawRect(foot, blendMode = BlendMode.DstIn) }
                })
            }
        }
    }
}
