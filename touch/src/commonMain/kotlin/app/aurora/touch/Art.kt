package app.aurora.touch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage

/**
 * A picture from the server, or the title on a coloured card while it loads, when it fails,
 * and in the demo library, whose pictures are drawn by the TV app only.
 */
@Composable
fun Art(url: String?, title: String, modifier: Modifier = Modifier, scale: ContentScale = ContentScale.Crop) {
    val real = url?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
    if (real == null) { Stand(title, modifier); return }
    SubcomposeAsyncImage(
        model = real,
        contentDescription = null,
        contentScale = scale,
        modifier = modifier,
        loading = { Stand(title, Modifier.fillMaxSize()) },
        error = { Stand(title, Modifier.fillMaxSize()) },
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
        Text(
            title, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, textAlign = TextAlign.Center,
            maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(8.dp),
        )
    }
}
