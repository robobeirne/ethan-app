package app.aurora.phone

import android.graphics.Bitmap
import android.view.SurfaceView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.aurora.touch.design.G
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** What the film shows at this moment, so few dots of it that it is only light and colour, and [at] which place in the window. */
class FilmLight(val dots: ImageBitmap, val at: Rect)

/** The film's light for the glass over it. Nothing where no film is under it. */
val LocalFilmLight = staticCompositionLocalOf<State<FilmLight?>> { mutableStateOf(null) }

/** How much of the glass is its own colour. The rest is the film, out of focus. */
private const val GLASS = 0.68f

/** Reads the film's light from [surface] about once a second while glass lies over it: a copy of a few hundred dots, which costs nothing to speak of. */
@Composable
fun rememberFilmLight(on: Boolean, surface: () -> SurfaceView?): State<FilmLight?> = produceState<FilmLight?>(null, on) {
    if (!on) return@produceState
    while (true) {
        val s = surface()
        if (s != null && s.isAttachedToWindow && s.width > 0) {
            val b = suspendCancellableCoroutine<Bitmap?> { c -> FilmStage.light(s) { if (c.isActive) c.resume(it) } }
            if (b != null) { val p = IntArray(2).also { s.getLocationInWindow(it) }; value = FilmLight(b.asImageBitmap(), Rect(Offset(p[0].toFloat(), p[1].toFloat()), Size(s.width.toFloat(), s.height.toFloat()))) }
        }
        delay(900)
    }
}

/**
 * The glass every panel over the film is made of. No blur reaches a film, which the screen draws apart from the page, so the
 * film's own frame is read small, softened and laid under the glass: its light and colour come through, its shapes do not. It
 * is dimmed first, so that words keep their contrast over snow. Until the first frame is read, and on a device that gives none, the glass is solid.
 */
fun Modifier.filmGlass(shape: Shape, /** What it is made of without the film's light. */ solid: Color? = null): Modifier = composed {
    val light by LocalFilmLight.current
    var from by remember { mutableStateOf<FilmLight?>(null) }
    var to by remember { mutableStateOf(light) }
    val mix = remember { Animatable(1f) }
    LaunchedEffect(light) { if (light !== to) { from = to; to = light; mix.snapTo(0f); mix.animateTo(1f, tween(800)) } }
    var here by remember { mutableStateOf(Offset.Zero) }
    val tint = G.panel
    clip(shape).onGloballyPositioned { here = it.positionInWindow() }.drawBehind {
        val now = to
        drawRect((if (now == null) solid ?: tint else tint).copy(alpha = 1f))
        if (now == null) return@drawBehind
        from?.let { soft(it, here, 1f) }
        soft(now, here, mix.value)
        drawRect(Color.Black.copy(alpha = 0.22f))
        drawRect(tint.copy(alpha = GLASS))
    }
}

private fun DrawScope.soft(l: FilmLight, here: Offset, alpha: Float) {
    // A sheet that stands under the film has none of it behind: there the film shines down on it, upside down as on a wet street.
    val under = here.y >= l.at.top + l.at.height * 0.6f
    if (under) scale(1f, -1f) { drawImage(l.dots, dstOffset = IntOffset.Zero, dstSize = IntSize(size.width.toInt(), size.height.toInt()), alpha = alpha, filterQuality = FilterQuality.High) }
    else drawImage(l.dots, dstOffset = IntOffset((l.at.left - here.x).toInt(), (l.at.top - here.y).toInt()), dstSize = IntSize(l.at.width.toInt(), l.at.height.toInt()), alpha = alpha, filterQuality = FilterQuality.High)
}
