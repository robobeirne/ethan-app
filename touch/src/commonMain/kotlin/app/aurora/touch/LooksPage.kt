package app.aurora.touch

import androidx.compose.ui.draw.clipToBounds
import app.aurora.touch.design.rim
import app.aurora.touch.design.TitleArt
import app.aurora.touch.design.Melt
import app.aurora.touch.design.Iced
import app.aurora.touch.design.HeroArt
import app.aurora.touch.design.CutShape
import app.aurora.silo.look.Cut
import app.aurora.silo.Item
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Rect
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.clearAndSetSemantics
import app.aurora.touch.design.Headed
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.aurora.silo.look.LookSpec
import app.aurora.silo.look.Looks
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.Icons
import app.aurora.touch.design.Look
import app.aurora.touch.design.LookPicture
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.design.Wear
import app.aurora.touch.design.choice
import app.aurora.touch.design.tap

/** A look's own line, where the TV's words speak of standing on a picture. */
internal fun LookSpec.said(): String = if (mono) "Black and white, until you begin a film" else note

/** The children's places, on a page of their own: a child may choose without a grown-up. */
@Composable
fun PlacesScreen() = SkyBox { Headed(if (app.aurora.silo.discover.Kids.level(Prefs.kidsLevel) == app.aurora.silo.discover.KidsLevel.Older) "Pick your look" else "Where shall we go?") { LookChooser(kids = true) } }

/** The film every look is shown with, and three more for the row under it: from this server, the same in each. */
private class Shown(val film: Item?, val row: List<Item>) {
    /** The same films, begun [n] further on. */
    fun turned(n: Int): Shown { val all = listOfNotNull(film) + row; if (all.size < 2) return this; return List(all.size) { all[(it + n) % all.size] }.let { Shown(it.first(), it.drop(1)) } }
}

@Composable
private fun rememberShown(kids: Boolean): Shown {
    val env = LocalEnv.current
    val who = "${env.demo}:${env.store.profile?.id}"
    val all = (rememberLoad(who, kids, memo = "looks-shown:$kids:$who") {
        runCatching { if (kids) kidsRows(env.catalog).flatMap { it.items } else Lounge.films(env) }.getOrDefault(emptyList()).filter { it.backdropUrl != null }.distinctBy { it.id }.take(40)
    }.state as? Load.Done)?.value.orEmpty()
    return remember(all) { val film = all.filter { it.logoUrl != null && ':' !in it.title }.minByOrNull { it.title.length } ?: all.firstOrNull(); Shown(film, all.filter { it.id != film?.id }.take(4)) }
}

/**
 * The looks as cards, each a small Home of its own: its scene, one film's picture, the film's name, Play and a row, with the
 * look's name in its own letters under it. A tap wears one at once, on the page it is chosen from. Three stand side by side
 * on a tablet, two on a phone; one left over at the end takes the whole line.
 */
@Composable
fun LookChooser(kids: Boolean) {
    val haptic = LocalHapticFeedback.current
    val looks = if (kids) Looks.places(app.aurora.silo.discover.Kids.level(Prefs.kidsLevel)) else Looks.adults
    val worn = if (kids) Prefs.kidsPlace.id else Prefs.look
    val shown = rememberShown(kids)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val across = if (maxWidth >= 560.dp) 3 else 2
        val wide = (maxWidth - G.gutter * 2 - 12.dp * (across - 1)) / across
        // Where a page is wide and low the cards are too, so all of them stand on the first screen.
        val lines = (looks.size + across - 1) / across
        val high = if (maxHeight.value.isInfinite()) wide else ((maxHeight - foot(24).coerceAtLeast(24.dp) - 100.dp) / lines - 76.dp).coerceIn(minOf(150.dp, wide), maxOf(150.dp, minOf(wide * 1.04f, 320.dp)))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = G.gutter)) {
            T(looks.first { it.id == worn }.said() + ".", Type.body, Modifier.padding(top = 4.dp, bottom = 16.dp), maxLines = 2)
            looks.chunked(across).forEach { line ->
                // A child's places are all of one size, the last line in the middle, and each shows another film.
                Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = if (kids) Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally) else Arrangement.spacedBy(12.dp)) {
                    line.forEach { l ->
                        // The last of an odd number takes the width that is left.
                        val w = if (line.size == across || kids) wide else (wide * across + 12.dp * (across - 1) - 12.dp * (line.size - 1)) / line.size
                        LookCard(l, l.id == worn, if (kids) shown.turned(looks.indexOf(l)) else shown, w, high, if (kids) Modifier.width(w) else Modifier.weight(1f)) {
                            haptic.choice()
                            if (kids) Prefs.chooseKidsLook(l.id) else Prefs.chooseLook(l.id)
                        }
                    }
                }
            }
            Gap(h = foot(24))
        }
    }
}

/** One look: a small Home in it, and under that its name, with a tick when it is worn. */
@Composable
private fun LookCard(l: LookSpec, worn: Boolean, shown: Shown, wide: Dp, high: Dp, modifier: Modifier, onTap: () -> Unit) {
    val shape = RoundedCornerShape(G.rCard)
    val ink = if (worn) G.ink else G.inkDim
    // Classic keeps its red for Play and progress: what is chosen is marked in white.
    val mark = if (G.bare) G.ink else G.main; val on = if (G.bare) Color.Black else G.onMain
    Column(modifier.tap(l.name + if (worn) ", in use" else "", null, onTap).semantics { selected = worn }) {
        Box(Modifier.fillMaxWidth().height(high).clip(shape).border(if (worn) 2.dp else 1.dp, if (worn) mark else G.line, shape)) {
            Wear(Look.of(l)) {
                // A picture of the app, not a page to read: its letters keep their size at any text size.
                val d = androidx.compose.ui.platform.LocalDensity.current
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, 1f)) { SmallHome(l, shown, wide, high) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
            Wear(Look.of(l)) { T(l.name, Type.tile, Modifier.weight(1f), color = ink, maxLines = 1) }
            if (worn) Box(Modifier.size(24.dp).background(mark, G.pill), contentAlignment = Alignment.Center) { Icon(Icons.check, null, Modifier.size(14.dp), tint = on) }
        }
    }
}

/** Home in small, [wide] by [high] dp: a grown-up's opens on the film's picture, a child's hangs it in the place, clear of who lives there. */
@Composable
private fun BoxScope.SmallHome(l: LookSpec, shown: Shown, wide: Dp, high: Dp) {
    val env = LocalEnv.current
    val kids = l in Looks.children
    LookPicture(G, wide.value, wide / high, Modifier.fillMaxSize())
    val art = shown.film?.let { env.catalog.imageUrl(it.backdropUrl) }
    val edge = wide.value * 0.07f
    val cardHigh = high * 0.20f
    val cut: Shape = if (kids && l.cut != Cut.Scallop) CutShape(l.cut, l.corner * 0.45f) else RoundedCornerShape((G.spec.corner * 0.4f).dp)
    val free = Rect(0.3f, 0.2f, 0.7f, 0.62f)
    val words = Modifier.clearAndSetSemantics { }
    when {
        art == null -> {}
        kids -> Box(Modifier.padding(start = edge.dp, top = high * 0.17f).size(minOf(wide * 0.54f, high * 0.94f), high * 0.46f)) {
            Box(Modifier.fillMaxSize().clip(cut)) {
                HeroArt(art, "", Modifier.fillMaxSize().rim(cut, G.halo.copy(alpha = 0.6f)), free, Melt(), grey = G.mono)
                Iced(10.dp)
            }
        }
        // Classic: a wide frame from side to side. The others hang the picture in their room, so the room is seen round it.
        G.bare -> HeroArt(art, "", Modifier.padding(top = high * 0.33f).fillMaxWidth().height(high * 0.37f).clipToBounds(), free, Melt())
        else -> HeroArt(art, "", Modifier.padding(start = edge.dp, top = high * 0.34f).fillMaxWidth(0.56f).height(high * 0.36f).clip(RoundedCornerShape((G.spec.corner * 0.5f).dp)), free, Melt(), grey = G.mono)
    }
    // Who lives in the place is seen in it. Outer Space's own sky has none, so the rocket that sits on its big picture flies here, whole.
    if (G.scene == app.aurora.silo.look.Scene.Space) Box(Modifier.align(Alignment.TopEnd).padding(end = edge.dp, top = high * 0.36f)) { app.aurora.touch.design.SceneSitter(scale = wide.value / 620f) }
    if (!kids) {
        // The page's name in the look's own letters says more of it than any film's. Classic's picture runs from side to side, so its button stands on the name's line and not on the film.
        T("Films", Type.page, Modifier.padding(start = edge.dp, top = high * 0.08f).then(words), maxLines = 1)
        SmallPlay(Modifier.align(Alignment.TopEnd).padding(end = edge.dp, top = high * (if (G.bare) 0.12f else 0.57f)), wide * 0.24f, high * 0.10f)
    } else Box(Modifier.padding(start = edge.dp + minOf(wide * 0.54f, high * 0.94f) - high * 0.17f, top = high * 0.17f + high * 0.29f).size(high * 0.13f).background(G.main, CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.play, null, Modifier.size(high * 0.08f), tint = G.onMain) }
    // Whole pictures from margin to margin: a strip of one more would be a trim and no row.
    val gap = wide * 0.03f
    val line = wide - edge.dp * 2
    val whole = ((line + gap) / (cardHigh * 1.45f + gap)).toInt().coerceIn(2, 6)
    val small = if (kids) cardHigh * 1.15f else (line - gap * (whole - 1)) / whole
    Row(Modifier.align(Alignment.BottomStart).padding(start = edge.dp, bottom = high * 0.05f).width(wide).wrapContentWidth(Alignment.Start, unbounded = true), horizontalArrangement = Arrangement.spacedBy(gap)) {
        val many = if (kids) (wide * 0.62f / (small + gap)).toInt().coerceIn(2, 6).coerceAtMost(shown.row.size.coerceAtLeast(2)) else whole
        repeat(many) { i ->
            val item = shown.row.getOrNull(i % shown.row.size.coerceAtLeast(1))
            Box(Modifier.size(small, cardHigh)) {
                Box(Modifier.fillMaxSize().clip(cut).background(G.surfaceHi)) {
                    if (item != null) Art(env.catalog.imageUrl(item.backdropUrl), "", Modifier.fillMaxSize(), placeholder = Color.Transparent, grey = G.mono)
                    if (kids) Iced(5.dp)
                }
            }
        }
    }
}

@Composable
private fun SmallPlay(modifier: Modifier, wide: Dp, high: Dp) = Box(modifier.size(wide, high).background(G.main, G.pill), contentAlignment = Alignment.Center) { Icon(Icons.play, null, Modifier.size(high * 0.62f), tint = G.onMain) }
