package app.ethan.tv.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A small hand-drawn icon set on a 24 x 24 grid, so the app ships no icon font. */
object Icons {
    private fun icon(name: String, fill: String? = null, stroke: String? = null, width: Float = 2f): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            fill?.let { addPath(addPathNodes(it), fill = SolidColor(Color.White)) }
            stroke?.let {
                addPath(addPathNodes(it), stroke = SolidColor(Color.White), strokeLineWidth = width,
                    strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            }
        }.build()

    val play = icon("play", fill = "M7 4.8v14.4a1 1 0 0 0 1.5.86l12-7.2a1 1 0 0 0 0-1.72l-12-7.2A1 1 0 0 0 7 4.8z")
    val pause = icon("pause", fill = "M6 4h4v16H6zM14 4h4v16h-4z")
    val plus = icon("plus", stroke = "M12 5v14M5 12h14", width = 2.4f)
    val check = icon("check", stroke = "M5 12.5l4.5 4.5L19 7.5", width = 2.6f)
    val info = icon("info", stroke = "M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM12 11v6M12 7.5v.5", width = 2f)
    val restart = icon("restart", stroke = "M4 12a8 8 0 1 0 2.4-5.7M4 4v4.5h4.5")
    val back10 = icon("back10", stroke = "M4 12a8 8 0 1 0 2.4-5.7M4 4v4.5h4.5M10 10v5M13 10h2.5v5H13z", width = 1.8f)
    val fwd10 = icon("fwd10", stroke = "M20 12a8 8 0 1 1-2.4-5.7M20 4v4.5h-4.5M10 10v5M13 10h2.5v5H13z", width = 1.8f)
    val next = icon("next", fill = "M5 5.2v13.6a1 1 0 0 0 1.5.86L17 13.2V19h2V5h-2v5.8L6.5 4.34A1 1 0 0 0 5 5.2z")
    val subtitles = icon("subtitles", stroke = "M3 6.5A1.5 1.5 0 0 1 4.5 5h15A1.5 1.5 0 0 1 21 6.5v11a1.5 1.5 0 0 1-1.5 1.5h-15A1.5 1.5 0 0 1 3 17.5zM7 13h4M13 13h4M7 16h7")
    val episodes = icon("episodes", stroke = "M4 6h12M4 11h12M4 16h8M19 14v6l3-3z", width = 2f)
    val speed = icon("speed", stroke = "M12 20a8 8 0 1 1 8-8M12 12l4-3")
    val search = icon("search", stroke = "M11 18a7 7 0 1 0 0-14 7 7 0 0 0 0 14zM16.5 16.5L21 21", width = 2.2f)
    val thumbUp = icon("thumbUp", stroke = "M7 11v9H4v-9zM7 11l4-7a2 2 0 0 1 2.6 2.4L12.5 10H18a2 2 0 0 1 2 2.3l-1.2 6A2 2 0 0 1 16.8 20H7")
    val thumbDown = icon("thumbDown", stroke = "M17 13V4h3v9zM17 13l-4 7a2 2 0 0 1-2.6-2.4l1.1-3.6H6a2 2 0 0 1-2-2.3l1.2-6A2 2 0 0 1 7.2 4H17")
    val thumbsTwo = icon("thumbsTwo", stroke = "M5 12v8H2.5v-8zM5 12l3.4-6a1.7 1.7 0 0 1 2.2 2L9.7 11.5h4.6a1.7 1.7 0 0 1 1.7 2l-1 5A1.7 1.7 0 0 1 13.3 20H5M13 8.5l2.4-4.2a1.7 1.7 0 0 1 2.2 2l-.9 3.2h3.6a1.7 1.7 0 0 1 1.7 2l-1 5A1.7 1.7 0 0 1 19.3 18H18", width = 1.7f)
    val lock = icon("lock", stroke = "M6 11h12v9H6zM8.5 11V8a3.5 3.5 0 0 1 7 0v3", width = 2.2f)
    val back = icon("back", stroke = "M15 5l-7 7 7 7", width = 2.4f)
    val backspace = icon("backspace", stroke = "M8 5h12v14H8l-6-7zM12 9.5l5 5M17 9.5l-5 5")
    val space = icon("space", stroke = "M4 10v4h16v-4")
}

@Composable
fun Icon(v: ImageVector, size: Dp = 20.dp, tint: Color = Color.White, modifier: Modifier = Modifier) {
    Image(v, contentDescription = null, modifier = modifier.size(size), colorFilter = ColorFilter.tint(tint))
}
