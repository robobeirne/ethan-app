package app.aurora.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.Profile
import app.aurora.tv.LocalGraph
import app.aurora.tv.Settings
import app.aurora.tv.ui.theme.Aurora
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.tint
import app.aurora.tv.ui.theme.Type

/** The colours of the household's faces. Each profile keeps the one it was given first, on every page and in the side bar. */
object Faces {
    val colours = listOf(0xFFE4572E, 0xFF129C99, 0xFFD98E04, 0xFF8A63B8, 0xFF2F9170, 0xFF3A8FC4).map { Color(it) }

    /** Reads "id=2;other=0". */
    internal fun read(saved: String): Map<String, Int> = saved.split(';').mapNotNull { val at = it.lastIndexOf('='); it.drop(at + 1).toIntOrNull()?.let { n -> it.take(at) to n } }.toMap()

    /** Gives every profile in [ids] a colour: the one it has, or the first that is worn least. */
    internal fun deal(saved: Map<String, Int>, ids: List<String>): Map<String, Int> {
        val out = LinkedHashMap(saved)
        for (id in ids) if (id !in out) out[id] = colours.indices.minBy { c -> out.values.count { it == c } }
        return out
    }

    /** The colour of the profile [id]. A profile seen for the first time gets one and keeps it. */
    fun of(settings: Settings, id: String?): Color {
        if (id == null) return colours[0]
        val have = read(settings.faces)
        return colours[have[id] ?: deal(have, listOf(id)).also { settings.faces = it.entries.joinToString(";") { (k, v) -> "$k=$v" } }.getValue(id)]
    }
}

/**
 * One person's face: the drawn one they chose on this TV, or their picture on the server, or a circle
 * in their own colour with the first letter of their name. The same on every page. [locked] hangs a small lock on its rim, clear of the name.
 */
@Composable
fun Avatar(p: Profile?, size: Dp, modifier: Modifier = Modifier, locked: Boolean = false) {
    // A look in black and white keeps one colour nowhere, faces included.
    val settings = LocalGraph.current.settings
    val color = Faces.of(settings, p?.id).let { G.tint(it) }
    val drawn = settings.drawn[p?.id]
    Box(modifier.size(size)) {
        Box(Modifier.fillMaxSize().clip(CircleShape).background(color).facelight(color), contentAlignment = Alignment.Center) {
            if (drawn != null) Drawn(drawn, Modifier.fillMaxSize())
            else if (p?.avatarUrl != null) Art(p.avatarUrl, Modifier.fillMaxSize(), placeholder = color)
            else T(p?.name?.take(1)?.uppercase() ?: "?", Type.marquee, color = Color.White, size = when { size < 32.dp -> 16.sp; size < 60.dp -> 20.sp; size < 100.dp -> 40.sp; else -> 84.sp })
        }
        if (locked) LockBadge(size, Modifier.align(Alignment.BottomEnd))
    }
}

/** One of the drawn faces, by its id. Grey in a look in black and white. */
@Composable
fun Drawn(id: String, modifier: Modifier) {
    val face by androidx.compose.runtime.produceState(app.aurora.tv.ui.theme.SceneArt.face(id), id) { value = app.aurora.tv.ui.theme.SceneArt.readFace(id) }
    val grey = androidx.compose.runtime.remember { androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0f) }) }
    face?.let { androidx.compose.foundation.Image(it, null, modifier, contentScale = androidx.compose.ui.layout.ContentScale.Crop, colorFilter = if (app.aurora.tv.ui.theme.Look.now.spec.mono) grey else null) }
}

/** The painted light of the app's pages, in one person's colour: a low sun, haze round it, and two hills with their feet in the dark. */
private fun Modifier.facelight(color: Color): Modifier = drawWithCache {
    val w = size.width; val h = size.height
    val dark = Color.Black.copy(alpha = 0.42f).compositeOver(color)
    val sky = Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.24f).compositeOver(color), color, Color.White.copy(alpha = 0.16f).compositeOver(Aurora.cousin(color).copy(alpha = 0.4f).compositeOver(color))), endY = h * 0.72f)
    val sun = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0f)), Offset(w * 0.72f, h * 0.36f), w * 0.52f)
    fun hill(from: Float, crest: Float, to: Float) = Path().apply { moveTo(0f, h); lineTo(0f, h * from); cubicTo(w * 0.28f, h * crest, w * 0.62f, h * 0.98f, w, h * to); lineTo(w, h); close() }
    val far = hill(0.74f, 0.46f, 0.62f); val near = hill(0.92f, 0.70f, 0.80f)
    val shade = Brush.verticalGradient(listOf(dark, Color.Black.copy(alpha = 0.6f).compositeOver(color)), startY = h * 0.6f, endY = h)
    onDrawBehind { drawRect(sky); drawRect(sun); if (size.minDimension > 40.dp.toPx()) { drawPath(far, Color.Black.copy(alpha = 0.22f).compositeOver(color)); drawPath(near, shade) } }
}

/** The small lock on a face's rim. */
@Composable
fun LockBadge(face: Dp, modifier: Modifier = Modifier) {
    val d = if (face < 100.dp) 24.dp else 32.dp
    Box(modifier.offset(2.dp, 2.dp).size(d).background(G.ground, CircleShape), contentAlignment = Alignment.Center) {
        Box(Modifier.size(d - 4.dp).background(G.surfaceHi, CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.lock, d * 0.45f, G.ink) }
    }
}
