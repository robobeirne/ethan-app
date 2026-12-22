package app.aurora.touch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.aurora.touch.design.DemoArt
import app.aurora.touch.design.DemoLogo
import app.aurora.touch.design.DemoScenes
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import coil3.compose.AsyncImage
import coil3.compose.SubcomposeAsyncImage

/** The average colour of a loaded picture, for the aurora to follow. Null when it cannot be read. */
expect fun moodOf(image: coil3.Image): Color?

/**
 * A picture from the server, or the demo library's own drawing. While a picture loads, when it
 * fails and when there is none, the title stands on two colours of its own; [placeholder] puts a
 * plain colour there instead. [onMood] hears the picture's colour once it is in.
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
    onMood: ((Color) -> Unit)? = null,
) {
    if (url != null && url.startsWith("demo:")) {
        if (logo || url.startsWith("demo:logo/")) DemoLogo(url.substringAfter('/').substringAfter('/'), modifier, alignLeft = alignment != Alignment.BottomCenter && alignment != Alignment.Center)
        else {
            if (onMood != null) androidx.compose.runtime.LaunchedEffect(url) { DemoScenes.mood(url)?.let { onMood(Color(it)) } }
            DemoArt(url, modifier, scale)
        }
        return
    }
    val real = url?.takeIf { it.startsWith("http://") || it.startsWith("https://") || it.startsWith("file://") }
    val stand: @Composable () -> Unit = { if (placeholder != null) Box(Modifier.fillMaxSize().background(placeholder)) else Stand(title, Modifier.fillMaxSize()) }
    if (real == null) { Box(modifier) { stand() }; return }
    if (placeholder == Color.Transparent) {
        AsyncImage(real, null, modifier, contentScale = scale, alignment = alignment,
            onSuccess = { s -> onMood?.let { f -> moodOf(s.result.image)?.let(f) } })
        return
    }
    SubcomposeAsyncImage(
        model = real,
        contentDescription = null,
        contentScale = scale,
        alignment = alignment,
        modifier = modifier,
        loading = { stand() },
        error = { stand() },
        onSuccess = { s -> onMood?.let { f -> moodOf(s.result.image)?.let(f) } },
    )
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
private fun Stand(title: String, modifier: Modifier) {
    val (a, b) = standColours(title)
    Box(modifier.background(Brush.linearGradient(listOf(a, b))), contentAlignment = Alignment.Center) {
        T(title, Type.label, Modifier.padding(8.dp), color = Color.White.copy(alpha = 0.85f), maxLines = 3, align = TextAlign.Center)
    }
}
