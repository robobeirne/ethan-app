package app.aurora.touch.design

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** Milliseconds since the page in here took the place of its waiting shapes; null when it was there from the start. */
private val LocalArrival = compositionLocalOf<Animatable<Float, AnimationVector1D>?> { null }

private const val EACH = 30
private const val ROWS = 8
private const val WHOLE = Motion.QUICK + EACH * ROWS

/** How far row [index] still has to rise, 1 to 0, [now] milliseconds into the arrival. */
fun riseOf(index: Int, now: Float): Float = 1f - Motion.arrive.transform(((now - EACH * index.coerceIn(0, ROWS)) / Motion.QUICK).coerceIn(0f, 1f))

/**
 * A page takes the place of its waiting shapes in a cross-fade of 180 ms, never in one frame. [key] names
 * the kind of [state]: only another kind fades, a fresh answer of the same kind changes in place. What was
 * at hand from the start stands at once. Rows marked with [rise] come up one after another.
 */
@Composable
fun <T> Arrive(state: T, key: (T) -> Any, content: @Composable (T) -> Unit) {
    val still = LocalStill.current
    val first = remember { key(state) }
    AnimatedContent(state, transitionSpec = { fadeIn(tween(Motion.QUICK)) togetherWith fadeOut(tween(Motion.QUICK)) using null }, contentKey = key, label = "arrive") { s ->
        val clock = remember { if (still || key(s) == first) null else Animatable(0f) }
        if (clock != null) LaunchedEffect(clock) { clock.animateTo(WHOLE.toFloat(), tween(WHOLE, easing = LinearEasing)) }
        CompositionLocalProvider(LocalArrival provides clock) { content(s) }
    }
}

/** This is row [index] of a page inside [Arrive]: it rises 8 dp into place, 30 ms after the row above it. Elsewhere, and with less movement asked for, it just stands. */
fun Modifier.rise(index: Int): Modifier = composed {
    val clock = LocalArrival.current ?: return@composed this
    graphicsLayer { translationY = 8.dp.toPx() * riseOf(index, clock.value) }
}
