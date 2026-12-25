package app.aurora.touch

import androidx.compose.ui.draw.clipToBounds
import app.aurora.touch.library.filter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.Item
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.HeroArt
import app.aurora.touch.design.Melt
import app.aurora.touch.design.OnArt
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.design.rim
import app.aurora.touch.design.lifts
import app.aurora.touch.design.tap

/** What stands behind a door, for its tile to show: the pictures of one or two titles, or, where there is none, a [sign] set large: a day, a count. */
class Behind(val art: List<String> = emptyList(), val sign: String? = null, /** The picture is out of focus: what is behind this door is not told. */ val hidden: Boolean = false) {
    fun with(sign: String? = null, hidden: Boolean = false) = Behind(art, sign, hidden)

    companion object {
        fun of(vararg items: Item?) = Behind(items.mapNotNull { i -> i?.let { (it.seriesBackdropUrl.takeIf { _ -> it.isEpisode } ?: it.backdropUrl ?: it.posterUrl)?.takeIf { u -> u.isNotBlank() } } })
    }
}

/**
 * A door as a tile: the picture of what is behind it fills it, its mark stands at the top, its name and where the profile
 * stands at the foot, every name of a row on one line. Its group's tint is a light on the picture's edge. A door with no
 * picture has its mark or its number large on the same ground, so a row of them is one family.
 */
@Composable
fun PictureDoor(name: String, line: String, icon: ImageVector, tint: Color, behind: Behind, modifier: Modifier, onClick: () -> Unit) {
    val env = LocalEnv.current
    val shape = RoundedCornerShape(G.rCard)
    val lit = G.lit(tint)
    val pics = behind.art.mapNotNull { env.catalog.imageUrl(it) }
    if (pics.isEmpty()) {
        Box(modifier.clip(shape).background(G.wash(tint, if (G.light) 0.14f else 0.10f)).tap("$name. $line", null, onClick)) {
            Box(Modifier.matchParentSize().drawBehind {
                val at = Offset(size.width * 0.92f, size.height * 0.12f); val r = size.maxDimension * 0.8f
                drawRect(Brush.radialGradient(listOf(tint.copy(alpha = 0.26f), Color.Transparent), at, r))
            })
            if (behind.sign != null) T(behind.sign, Type.display, Modifier.align(Alignment.TopEnd).padding(end = 12.dp, top = 4.dp), color = lit.copy(alpha = 0.9f), size = 40.sp, maxLines = 1)
            else Icon(icon, null, Modifier.align(Alignment.TopEnd).offset(x = 14.dp, y = (-10).dp).size(104.dp), tint = lit.copy(alpha = 0.16f))
            DoorWords(name, line, icon, lit)
        }
        return
    }
    // On paper nothing is darkened: the picture stands whole over the words, and the words lie on the paper in ink.
    if (G.light) {
        Column(modifier.clip(shape).background(G.surface).tap("$name. $line", null, onClick)) {
            Box(Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
                if (pics.size == 1) HeroArt(pics[0], "", Modifier.matchParentSize().then(if (behind.hidden) Modifier.blur(16.dp) else Modifier), androidx.compose.ui.geometry.Rect(0.36f, 0.24f, 0.86f, 0.7f), Melt())
                else Row(Modifier.matchParentSize()) { pics.take(2).forEachIndexed { i, p -> HeroArt(p, "", Modifier.weight(1f).fillMaxHeight().half(i == 0), androidx.compose.ui.geometry.Rect(0.3f, 0.2f, 0.7f, 0.7f), Melt()) } }
                Box(Modifier.align(Alignment.TopStart).padding(8.dp).size(32.dp).background(G.surface, androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(20.dp), tint = G.ink) }
                if (behind.sign != null) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).background(G.surface, G.pill).padding(horizontal = 12.dp, vertical = 4.dp)) { T(behind.sign, Type.tile, color = G.ink, maxLines = 1) }
            }
            Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)) {
                T(name, Type.tile, maxLines = 2)
                T(line, Type.caption, color = G.inkDim, maxLines = 2)
            }
        }
        return
    }
    Box(modifier.clip(shape).background(G.surface).tap("$name. $line", null, onClick)) {
        if (pics.size == 1) HeroArt(pics[0], "", Modifier.matchParentSize().then(if (behind.hidden) Modifier.blur(16.dp) else Modifier), androidx.compose.ui.geometry.Rect(0.36f, 0.16f, 0.86f, 0.5f), Melt(), grey = G.mono)
        // This one against that one: each picture keeps to its own side of a slanted line.
        else Row(Modifier.matchParentSize()) {
            HeroArt(pics[0], "", Modifier.weight(1f).fillMaxHeight().over(end = true).clip(Slant(end = true)), androidx.compose.ui.geometry.Rect(0.3f, 0.16f, 0.62f, 0.5f), Melt(), grey = G.mono)
            HeroArt(pics[1], "", Modifier.weight(1f).fillMaxHeight().over(end = false).clip(Slant(end = false)), androidx.compose.ui.geometry.Rect(0.38f, 0.16f, 0.7f, 0.5f), Melt(), grey = G.mono)
        }
        // The shade is for the words alone, at the foot and behind the mark; the picture is itself between them.
        val shade = G.artShade
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to shade.copy(alpha = 0.42f), 0.34f to shade.copy(alpha = 0.10f), 0.56f to shade.copy(alpha = 0.72f), 1f to shade.copy(alpha = 0.95f))))
        if (behind.sign != null) T(behind.sign, Type.display, Modifier.align(Alignment.TopEnd).padding(end = 12.dp, top = 4.dp), color = androidx.compose.ui.graphics.lerp(tint, Color.White, 0.72f), size = 40.sp, maxLines = 1, shadow = true)
        else if (behind.hidden) Icon(icon, null, Modifier.align(Alignment.TopEnd).offset(x = 14.dp, y = (-10).dp).size(104.dp), tint = Color.White.copy(alpha = 0.22f))
        OnArt { DoorWords(name, line, icon, Color.White) }
        Box(Modifier.matchParentSize().rim(shape, androidx.compose.ui.graphics.lerp(tint, Color.White, 0.25f).copy(alpha = 0.5f), 1.dp))
    }
}

/** How far the line between two pictures leans from the middle, at the top one way and at the foot the other. */
private val LEAN = 14.dp

/** The halves of a picture of two, for a page that sets one against the other. */
internal fun Modifier.half(end: Boolean, lean: androidx.compose.ui.unit.Dp = LEAN): Modifier = over(end, lean).clip(Slant(end, lean))

/** Lets a half reach over the middle by as much as the line between the two leans. */
private fun Modifier.over(end: Boolean, lean: androidx.compose.ui.unit.Dp = LEAN): Modifier = layout { m, c ->
    val more = lean.roundToPx()
    val p = m.measure(c.copy(minWidth = c.maxWidth + more, maxWidth = c.maxWidth + more))
    layout(c.maxWidth, p.height) { p.place(if (end) 0 else -more, 0) }
}

/** A half cut on the slant at its inner side, a hair short of the line. */
private class Slant(private val end: Boolean, private val by: androidx.compose.ui.unit.Dp = LEAN) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(size: androidx.compose.ui.geometry.Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density): androidx.compose.ui.graphics.Outline {
        val lean = with(density) { by.toPx() } * 2; val hair = with(density) { 1.dp.toPx() }
        val p = androidx.compose.ui.graphics.Path()
        if (end) { p.moveTo(0f, 0f); p.lineTo(size.width - hair, 0f); p.lineTo(size.width - lean - hair, size.height); p.lineTo(0f, size.height) }
        else { p.moveTo(lean + hair, 0f); p.lineTo(size.width, 0f); p.lineTo(size.width, size.height); p.lineTo(hair, size.height) }
        p.close()
        return androidx.compose.ui.graphics.Outline.Generic(p)
    }
}

@Composable
private fun BoxScope.DoorWords(name: String, line: String, icon: ImageVector, mark: Color) {
    Icon(icon, null, Modifier.align(Alignment.TopStart).padding(12.dp).size(24.dp), tint = mark)
    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 48.dp, bottom = 12.dp)) {
        // A place's name is never cut: a wide face takes a second line for it, and the note under it then keeps to one.
        T(name, Type.tile, maxLines = 2)
        T(line, Type.caption, color = G.inkDim, maxLines = 2)
    }
}

/** A door's mark in a list: on the picture of what is behind it when there is one, else on its tint. */
@Composable
fun DoorMark(icon: ImageVector, tint: Color, art: String?) {
    val env = LocalEnv.current
    val shape = RoundedCornerShape(G.rCard)
    Box(Modifier.size(56.dp).clip(shape).background(G.wash(tint, 0.18f)), contentAlignment = Alignment.Center) {
        if (art != null) {
            Art(env.catalog.imageUrl(art), "", Modifier.fillMaxSize(), placeholder = Color.Transparent)
            Box(Modifier.fillMaxSize().background(G.artShade.copy(alpha = 0.5f)).rim(shape, androidx.compose.ui.graphics.lerp(tint, Color.White, 0.25f).copy(alpha = 0.5f), 1.dp))
        }
        Icon(icon, null, Modifier.size(24.dp), tint = if (art != null) Color.White else G.lit(tint))
    }
}

/** A road as a panel of its own on a wide page with room to spare: the next stop's picture fills it, its posters and where the profile stands lie at the foot. */
@Composable
internal fun RoadPanel(r: app.aurora.silo.discover.SagaRoad, modifier: Modifier, onClick: () -> Unit) {
    val env = LocalEnv.current
    val tint = Color(r.saga.accent)
    val lift = app.aurora.touch.design.rememberLift()
    val shape = RoundedCornerShape(G.rPanel)
    val next = (r.next ?: r.stops.first { it.owned }).item!!
    val owned = (listOfNotNull(r.next) + r.stops.filter { it.owned }).distinctBy { it.item!!.id }
    val news = androidx.compose.runtime.remember(r.saga.id) { app.aurora.touch.library.finaleLine(r.saga, app.aurora.silo.today()) }
    Box(modifier.lifts(lift).tap("${r.saga.name}. ${app.aurora.touch.library.roadLine(r)}. ${app.aurora.touch.library.roadNext(r)}", null, onClick)) {
        app.aurora.touch.design.Lifted(lift, Modifier.fillMaxSize(), shape) {
            Box(Modifier.fillMaxSize().background(G.wash(tint, 0.24f)))
            // The film's picture, not its poster: a poster's own lettering would stand behind the road's.
            HeroArt(env.catalog.imageUrl((next.seriesBackdropUrl.takeIf { next.isEpisode } ?: next.backdropUrl)?.takeIf { it.isNotBlank() } ?: next.posterUrl), next.title, Modifier.fillMaxWidth().fillMaxHeight(0.72f), androidx.compose.ui.geometry.Rect(0.34f, 0.16f, 0.66f, 0.62f), Melt(foot = 0.35f), grey = G.mono)
            val shade = G.artShade
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.34f to Color.Transparent, 0.60f to shade.copy(alpha = 0.80f), 0.78f to shade)))
            OnArt { Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(24.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Large enough to tell one film from another.
                    owned.take(3).forEach { s -> Art(env.catalog.imageUrl(s.item!!.posterUrl ?: s.item!!.seriesPosterUrl), s.item!!.title, Modifier.size(80.dp, 120.dp).clip(RoundedCornerShape(G.rSmall))) }
                }
                Gap(h = 16.dp)
                T(r.saga.name, Type.page, maxLines = 2)
                T(app.aurora.touch.library.roadLine(r), Type.meta, color = G.inkDim, maxLines = 1)
                Gap(h = 12.dp)
                app.aurora.touch.design.ProgressLine(r.progress, Modifier.fillMaxWidth())
                Gap(h = 12.dp)
                T(news ?: app.aurora.touch.library.roadNext(r), Type.label, maxLines = 2, minLines = 2)
            } }
            Box(Modifier.matchParentSize().rim(shape, androidx.compose.ui.graphics.lerp(tint, Color.White, 0.25f).copy(alpha = 0.4f), 1.dp))
        }
    }
}

/** How many columns let [n] posters fill a wide window: the fewest, so the posters are the largest, that all still stand in [high] dp. [most] is what a long list has. */
internal fun fillingColumns(n: Int, width: Int, high: Int, most: Int, words: Int = 64): Int {
    if (n <= 0) return most
    for (c in 2..most) {
        val w = (width - 48f - 16f * (c - 1)) / c
        if (w > 300f) continue
        val rows = (n + c - 1) / c
        // The last row needs no room under its words.
        if (rows * (w * 1.5f + words) - 32f <= high) return c
    }
    return most
}

/** The picture of a maker's best-known title here, darkened under its name. Asked for once, when its tile comes into view. */
@Composable
internal fun rememberStill(tile: app.aurora.silo.discover.NetworkTile): String? {
    val env = LocalEnv.current
    val key = "still:${tile.name}:${env.demo}"
    val now by produceState(app.aurora.touch.library.Books.now<String>(key, key), key) {
        if (value == null) value = runCatching { app.aurora.touch.library.Books.get(key, key) {
            env.catalog.query(tile.filter().copy(sort = "rating_imdb").toQuery().copy(limit = 6, skipTotal = true)).items.firstNotNullOfOrNull { it.backdropUrl?.takeIf { u -> u.isNotBlank() } }.orEmpty()
        } }.getOrNull()
    }
    return now?.takeIf { it.isNotBlank() }
}
