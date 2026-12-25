package app.aurora.touch

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.aurora.touch.design.DemoArt
import app.aurora.touch.design.DemoLogo
import app.aurora.touch.design.DemoScenes
import app.aurora.touch.design.LocalStill
import app.aurora.touch.design.Subject
import app.aurora.touch.design.T
import app.aurora.touch.design.grey
import app.aurora.touch.design.pictured
import app.aurora.touch.design.Type
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** [w] by [h] samples of a loaded picture, ARGB, row by row. Null when it cannot be read. */
expect fun samplesOf(image: coil3.Image, w: Int, h: Int): IntArray?

/** The mean of a picture's samples, for the aurora to follow. */
internal fun meanOf(px: IntArray): Color {
    var r = 0L; var g = 0L; var b = 0L
    for (c in px) { r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF }
    val n = px.size.coerceAtLeast(1)
    return Color((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
}

/** What a big picture tells the page it stands on, once it is in: its colour, where its subject is, in shares of the picture, and where all its things stand ([Subject.map]). */
class Seen(val mood: Color?, val subject: Offset?, val map: FloatArray? = null)

/** What is known of a picture already, before it is on the screen. */
internal fun seenOf(url: String?): Seen? = url?.let { Subject.known(it) ?: if (it.startsWith("demo:")) DemoScenes.known(it) else null }

/** How long a picture takes to come up through the colours that held its place. */
private const val FADE = 200

/**
 * A picture from the server, or the demo library's own drawing. While a picture loads, when it
 * fails and when there is none, the title stands on two colours of its own; [placeholder] puts a
 * plain colour there instead. Where a mark lies on the picture and the name stands beside it, [named] is false: colours alone. The picture then comes up through it, at once when it was at hand
 * already. [onSeen] hears its colour and its subject just before it shows. In a black and white look
 * it is grey; a card that colours its own picture under a finger says [grey] itself.
 */
@Composable
fun Art(
    url: String?,
    title: String,
    modifier: Modifier = Modifier,
    scale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    placeholder: Color? = null,
    logo: Boolean = false,
    grey: Boolean = app.aurora.touch.design.G.mono,
    named: Boolean = true,
    onSeen: ((Seen) -> Unit)? = null,
) {
    val flight = app.aurora.touch.design.LocalFlight.current
    // On its way between a card and a page the page's own picture is the one that flies: the card's stays away, so nothing is seen twice.
    if (flight?.url != null && flight.url == url && app.aurora.touch.design.LocalFlightFace.current) { Box(modifier); return }
    @Suppress("NAME_SHADOWING") val modifier = modifier.then(if (logo) Modifier else Modifier.pictured(url)).then(if (grey) Modifier.grey() else Modifier)
    if (url != null && url.startsWith("demo:")) {
        if (logo || url.startsWith("demo:logo/")) DemoLogo(url.substringAfter('/').substringAfter('/'), modifier, side = when (alignment) { Alignment.BottomCenter, Alignment.Center -> TextAlign.Center; Alignment.BottomEnd -> TextAlign.End; else -> TextAlign.Start })
        else {
            if (onSeen != null) LaunchedEffect(url) { DemoScenes.known(url)?.let(onSeen) ?: withContext(Dispatchers.Default) { runCatching { DemoScenes.see(url) }.getOrNull() }?.let(onSeen) }
            DemoArt(url, modifier, scale)
        }
        return
    }
    val real = url?.takeIf { it.startsWith("http://") || it.startsWith("https://") || it.startsWith("file://") }
    val stand: @Composable () -> Unit = { if (placeholder != null) { if (placeholder != Color.Transparent) Box(Modifier.fillMaxSize().background(placeholder)) } else Stand(title.takeIf { named }, Modifier.fillMaxSize()) }
    if (real == null) { Box(modifier) { stand() }; return }
    val still = LocalStill.current
    var done by remember(real) { mutableStateOf<AsyncImagePainter.State.Success?>(null) }
    val up = remember(real) { Animatable(0f) }
    val held = done?.result?.dataSource?.let { it == coil3.decode.DataSource.MEMORY_CACHE } == true
    val tell by rememberUpdatedState(onSeen)
    // Lettering often comes with empty air before its first letter: what is seen of it stands on the margin.
    val edged = logo && alignment == Alignment.BottomStart
    var air by remember(real) { mutableStateOf(if (edged) app.aurora.touch.design.Bearings.known(real) ?: 0f else 0f) }
    LaunchedEffect(done) {
        val image = done?.result?.image ?: return@LaunchedEffect
        if (tell != null) {
            val known = Subject.known(real)
            if (known != null) tell?.invoke(known)
            else withContext(Dispatchers.Default) { runCatching { samplesOf(image, Subject.W, Subject.H) }.getOrNull()?.let { px -> Seen(meanOf(px), Subject.find(px), Subject.map(px)) } }
                ?.let { Subject.keep(real, it); tell?.invoke(it) }
        }
        if (edged) air = app.aurora.touch.design.Bearings.known(real) ?: withContext(Dispatchers.Default) { runCatching { samplesOf(image, 200, 40)?.let { app.aurora.touch.design.Bearings.keep(real, it, 200) } }.getOrNull() } ?: 0f
        if (held || still) up.snapTo(1f) else up.animateTo(1f, tween(FADE))
    }
    Box(modifier) {
        if (!held && up.value < 1f) stand()
        AsyncImage(real, null, Modifier.fillMaxSize().graphicsLayer {
            alpha = if (held && onSeen == null) 1f else up.value
            val image = done?.result?.image
            if (air > 0f && image != null && image.height > 0) translationX = -air * minOf(size.width, size.height * image.width / image.height)
        }, contentScale = scale, alignment = alignment, onSuccess = { done = it })
    }
}

/** The same two colours for the same title every time, so a card keeps its look between visits. */
internal fun standColours(title: String): Pair<Color, Color> {
    val h = title.hashCode()
    val hues = listOf(Color(0xFF1F3B4D), Color(0xFF3B2A4F), Color(0xFF203F33), Color(0xFF4A2F2A), Color(0xFF2B3450), Color(0xFF3E3A24))
    val a = hues[(h and 0x7fffffff) % hues.size]
    val b = hues[((h ushr 8) and 0x7fffffff) % hues.size]
    return a to b
}

@Composable
private fun Stand(title: String?, modifier: Modifier) {
    val (a, b) = standColours(title.orEmpty())
    Box(modifier.background(Brush.linearGradient(listOf(a, b))), contentAlignment = Alignment.Center) {
        if (title != null) T(title, Type.label, Modifier.padding(8.dp), color = Color.White.copy(alpha = 0.85f), maxLines = 3, align = TextAlign.Center)
    }
}
