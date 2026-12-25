package app.aurora.touch.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** True when the person asked their device for less movement. Pages then change in place. */
@Composable
expect fun reducedMotion(): Boolean

/** [reducedMotion], read once at the root. */
val LocalStill = staticCompositionLocalOf { false }

/** The app's times and curves, in one place. */
object Motion {
    /** Fast at first, then settling: how a page arrives. */
    val arrive = CubicBezierEasing(0.2f, 0.0f, 0f, 1f)
    val leave = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    const val PAGE = 360
    const val QUICK = 180
    /**
     * Springs, for anything a person moves: they start at once, carry the speed the finger gave them and settle.
     * [page] for pages, [soft] for sheets and what fades, [brisk] for small things.
     */
    fun <T> page(still: Boolean): FiniteAnimationSpec<T> = if (still) tween(QUICK) else spring(0.92f, 300f)
    fun <T> soft(still: Boolean): FiniteAnimationSpec<T> = if (still) snap() else spring(0.9f, 380f)
    fun <T> brisk(still: Boolean): FiniteAnimationSpec<T> = if (still) snap() else spring(0.7f, 600f)
}

/** The three small knocks the app gives: a choice made, a switch turned, a menu raised by a hold. */
fun HapticFeedback.choice() = performHapticFeedback(HapticFeedbackType.Confirm)
fun HapticFeedback.flick(on: Boolean) = performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
fun HapticFeedback.notch() = performHapticFeedback(HapticFeedbackType.SegmentTick)

/**
 * How the whole app answers a finger: what is pressed sinks to 0.97 and springs back. No grey
 * square. A wide row sinks less, so its edges move no more than a card's. A keyboard's or
 * trackpad's focus draws a ring instead.
 */
object Press : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = PressNode(interactionSource)
    override fun equals(other: Any?) = other === this
    override fun hashCode() = 97

    private class PressNode(private val source: InteractionSource) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
        private val sink = Animatable(0f)
        private var focused by mutableStateOf(false)

        override fun onAttach() {
            coroutineScope.launch {
                source.interactions.collect { i ->
                    when (i) {
                        is PressInteraction.Press -> launch { sink.animateTo(1f, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium)) }
                        is PressInteraction.Release, is PressInteraction.Cancel -> launch { sink.animateTo(0f, spring(0.55f, Spring.StiffnessMediumLow)) }
                        is FocusInteraction.Focus -> { focused = true; invalidateDraw() }
                        is FocusInteraction.Unfocus -> { focused = false; invalidateDraw() }
                    }
                }
            }
        }

        /** The corner of what is in focus: a button, a chip and a round mark end in half circles, a card and a row have the look's own corner. */
        private fun ContentDrawScope.round(p: Palette): Float {
            val low = size.minDimension
            return if (p.sharp) p.rCard.toPx() else if (low <= 60.dp.toPx() && (size.maxDimension <= 280.dp.toPx() || size.width == size.height)) low / 2 else minOf(p.rCard.toPx(), low / 2)
        }

        override fun ContentDrawScope.draw() {
            val most = 7.dp.toPx() / size.maxDimension.coerceAtLeast(1f)
            val s = 1f - minOf(0.03f, most) * sink.value
            if (s == 1f) drawContent() else scale(s) { this@draw.drawContent() }
            if (focused) drawRoundRect(currentValueOf(LocalPalette).main, Offset.Zero, Size(size.width, size.height), CornerRadius(round(currentValueOf(LocalPalette))), style = Stroke(2.dp.toPx()))
        }
    }
}
