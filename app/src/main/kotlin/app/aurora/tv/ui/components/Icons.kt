package app.aurora.tv.ui.components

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
    /** The three lines on the remote's Menu key. */
    val menuKey = icon("menuKey", stroke = "M4 7h16M4 12h16M4 17h16", width = 2.2f)
    val check = icon("check", stroke = "M5 12.5l4.5 4.5L19 7.5", width = 2.6f)
    val info = icon("info", stroke = "M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM12 11v6M12 7.5v.5", width = 2f)
    val sparkle = icon("sparkle", stroke = "M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8zM19 16l.8 2.2L22 19l-2.2.8L19 22l-.8-2.2L16 19l2.2-.8z", width = 1.7f)
    val restart = icon("restart", stroke = "M4 12a8 8 0 1 0 2.4-5.7M4 4v4.5h4.5")
    val forward = icon("forward", stroke = "M20 12a8 8 0 1 1-2.4-5.7M20 4v4.5h-4.5")
    val previous = icon("previous", fill = "M19 5.2v13.6a1 1 0 0 1-1.5.86L7 13.2V19H5V5h2v5.8l10.5-6.46a1 1 0 0 1 1.5.86z")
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
    val toStart = icon("toStart", stroke = "M6 5.5v13M19 5.5v13L9.500 12z")
    val backspace = icon("backspace", stroke = "M8 5h12v14H8l-6-7zM12 9.5l5 5M17 9.5l-5 5")
    val space = icon("space", stroke = "M4 10v4h16v-4")
    val home = icon("home", stroke = "M4 11l8-7 8 7v9h-5v-6H9v6H4z", width = 2f)
    val film = icon("film", stroke = "M4 4h16v16H4zM8 4v16M16 4v16M4 8h4M4 12h4M4 16h4M16 8h4M16 12h4M16 16h4", width = 1.8f)
    val tv = icon("tv", stroke = "M3 7h18v12H3zM8 3l4 4 4-4", width = 2f)
    val funnel = icon("funnel", stroke = "M4 6h16M7 12h10M10 18h4", width = 2f)
    val refresh = icon("refresh", stroke = "M20 11a8 8 0 1 0-2.3 6.6M20 5v6h-6", width = 2f)
    val grid = icon("grid", stroke = "M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h6v6h-6z", width = 2f)
    val phone = icon("phone", stroke = "M7 2h10v20H7zM11 18h2", width = 2f)
    val bookmark = icon("bookmark", stroke = "M6 3h12v18l-6-4-6 4z", width = 2f)
    val gear = icon("gear", stroke = "M12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z", width = 1.6f)
    val more = icon("more", fill = "M5 10.5a1.5 1.5 0 1 0 0 3 1.5 1.5 0 0 0 0-3zM12 10.5a1.5 1.5 0 1 0 0 3 1.5 1.5 0 0 0 0-3zM19 10.5a1.5 1.5 0 1 0 0 3 1.5 1.5 0 0 0 0-3z")
    val eyeOff = icon("eyeOff", stroke = "M3 3l18 18M10.6 6.1A9.8 9.8 0 0 1 12 6c5 0 9 6 9 6a16 16 0 0 1-2.6 3.2M6.6 6.6C4.3 8.2 3 12 3 12s4 6 9 6a9 9 0 0 0 4.4-1.1M9.9 9.9a3 3 0 0 0 4.2 4.2")
    val eye = icon("eye", stroke = "M3 12s4-6 9-6 9 6 9 6-4 6-9 6-9-6-9-6zM12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6z")
    /** A hat over a pair of glasses: playback that leaves no trace. */
    val incognito = icon("incognito", stroke = "M2 11h20M6 11l2-7h8l2 7M8.5 14a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5zM15.5 14a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5zM11 16.5h2", width = 1.8f)
    val arrowRight = icon("arrowRight", stroke = "M5 12h14M13 6l6 6-6 6", width = 2.4f)
    val shuffle = icon("shuffle", stroke = "M16 3h5v5M4 20L21 3M21 16v5h-5M15 15l6 6M4 4l5 5")
    val chevronDown = icon("chevronDown", stroke = "M6 9l6 6 6-6", width = 2.4f)
    val chevronRight = icon("chevronRight", stroke = "M9 6l6 6-6 6", width = 2.4f)
    val close = icon("close", stroke = "M6 6l12 12M18 6L6 18", width = 2.4f)
    val bell = icon("bell", stroke = "M6 16V11a6 6 0 1 1 12 0v5l1.5 2h-15zM10 20.5a2 2 0 0 0 4 0")
    val flag = icon("flag", stroke = "M5 21V4M5 4h12l-2.5 4 2.5 4H5", width = 2f)
    val calendar = icon("calendar", stroke = "M4 6h16v14H4zM4 10h16M8 3v5M16 3v5")
    /** A head and shoulders: whose page this is. */
    val person = icon("person", stroke = "M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM4.5 20.5a7.5 7.5 0 0 1 15 0")
    /** A smiling face, for the Kids section. */
    val kids = icon("kids", stroke = "M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM9 9.8v.7M15 9.8v.7M8 14c1 1.7 2.4 2.5 4 2.5s3-.8 4-2.5", width = 1.9f)
    val star = icon("star", stroke = "M12 3.5l2.6 5.4 5.9.8-4.3 4.1 1 5.9L12 16.9l-5.2 2.8 1-5.9L3.5 9.7l5.9-.8z", width = 1.9f)
    val clock = icon("clock", stroke = "M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM12 7v5l3.5 2")
    val globe = icon("globe", stroke = "M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM3 12h18M12 3c3.2 3 3.2 15 0 18M12 3c-3.2 3-3.2 15 0 18", width = 1.8f)
    val bolt = icon("bolt", stroke = "M13 3L5 13.5h6L10 21l8-10.5h-6z", width = 1.9f)
    val moon = icon("moon", stroke = "M20 14.5A8 8 0 1 1 9.5 4a6.5 6.5 0 0 0 10.5 10.5z", width = 1.9f)
    val trophy = icon("trophy", stroke = "M8 4h8v5a4 4 0 0 1-8 0zM8 6H4.5a3 3 0 0 0 3.5 4M16 6h3.5a3 3 0 0 1-3.5 4M12 13v4M8.5 20h7M10 17h4", width = 1.8f)
    val crown = icon("crown", stroke = "M4 19h16M4.5 16L3 7l5 4 4-7 4 7 5-4-1.5 9z", width = 1.9f)
    val gift = icon("gift", stroke = "M4.5 11h15v9h-15zM3 7.5h18V11H3zM12 7.5V20M12 7.5c-1.5-4-6-3.5-4.5-.8.7 1 2.5.8 4.5.8zM12 7.5c1.5-4 6-3.5 4.5-.8-.7 1-2.5.8-4.5.8z", width = 1.7f)
    val reel = icon("reel", stroke = "M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM12 13a1 1 0 1 0 0-2 1 1 0 0 0 0 2zM12 6v2M12 16v2M6 12h2M16 12h2M12 21h9", width = 1.8f)
    val road = icon("road", stroke = "M8.5 3L4 21M15.5 3L20 21M12 4v3M12 10.5v3M12 17v3")
    val snowflake = icon("snowflake", stroke = "M12 3v18M4.2 7.5l15.6 9M19.8 7.5l-15.6 9M12 6l-2-2M12 6l2-2M12 18l-2 2M12 18l2 2", width = 1.7f)
    val ticket = icon("ticket", stroke = "M3 9V6h18v3a3 3 0 0 0 0 6v3H3v-3a3 3 0 0 0 0-6zM14.5 6v2.5M14.5 11v2M14.5 15.5V18", width = 1.9f)
    val sort = icon("sort", stroke = "M7 4v16M3 16l4 4 4-4M17 20V4M13 8l4-4 4 4")
}

@Composable
fun Icon(v: ImageVector, size: Dp = 20.dp, tint: Color = Color.White, modifier: Modifier = Modifier) {
    Image(v, contentDescription = null, modifier = modifier.size(size), colorFilter = ColorFilter.tint(tint))
}
