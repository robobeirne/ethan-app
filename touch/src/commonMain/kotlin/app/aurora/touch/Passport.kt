package app.aurora.touch

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.aurora.silo.lounge.Country
import app.aurora.silo.lounge.FarPick
import app.aurora.silo.lounge.MapFit
import app.aurora.silo.lounge.Passport
import app.aurora.silo.lounge.PassportBook
import app.aurora.silo.lounge.Stamp
import app.aurora.silo.lounge.World
import app.aurora.silo.today
import app.aurora.touch.design.Chip
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.Headed
import app.aurora.touch.design.LocalStill
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.design.tap
import app.aurora.touch.library.Books
import app.aurora.touch.library.BrowseFilter

internal val PassportTint = Color(0xFF5FD3B3)

/** A page of the Lounge that came with the passport: the sky in the page's colour, Back, its name and a line. */
@Composable
internal fun LoungeFrame(title: String, line: String?, tint: Color, content: @Composable ColumnScope.() -> Unit) {
    val list = rememberScrollState()
    SkyBox(tint = tint) { Headed(title) {
        Column(Modifier.fillMaxSize().verticalScroll(list).padding(horizontal = G.gutter)) {
            line?.let { T(it, Type.body); Gap(h = 16.dp) }
            content()
            Gap(h = foot(28))
        }
    } }
}

/** The outlines of the world as paths, made once for as long as the app runs. */
internal object WorldPaths {
    private val each = HashMap<String, Path>()

    fun of(c: Country): Path = each.getOrPut(c.code) {
        Path().also { p ->
            for (r in c.rings) {
                if (r.size < 6) continue
                p.moveTo(r[0].toFloat(), r[1].toFloat())
                for (i in 2 until r.size step 2) p.lineTo(r[i].toFloat(), r[i + 1].toFloat())
                p.close()
            }
        }
    }

    /** Several countries as one path, so a map is a few strokes of the brush however many are lit. */
    fun of(countries: Iterable<Country>): Path = Path().also { p -> countries.forEach { if (!it.dot) p.addPath(of(it)) } }

    val land: Path by lazy { of(World.countries) }
}

/** A passport as the page shows it: the book, and today's films from further away. */
internal class PassportPage(val book: PassportBook, val far: List<FarPick>)

/**
 * Cinema passport: a map of the world on which every country lights up once the profile has finished a film from it,
 * or three episodes of a series. A tap on the map names a country; the stamps stand in a list beside or under it,
 * and each opens what the shelf holds from there. Films from countries with no stamp change every day.
 */
@Composable
internal fun PassportScreen(width: Int) {
    val env = LocalEnv.current
    val k = Lounge.key(env)
    val day = today().toEpochDays().toLong()
    val load = rememberLoad(k, day, memo = "lounge-passport:$k:$day") {
        Books.get("lounge-passport", "$k|$day") {
            val book = Passport.read(env.catalog)
            PassportPage(book, runCatching { Passport.notVisited(env.catalog, book, day, env.store.profile?.id.hashCode(), 8) }.getOrDefault(emptyList()))
        }
    }
    LoungeFrame("Cinema Passport", "Finish a film and its country lights up. Three episodes of a series do it too.", PassportTint) {
        when (val s = load.state) {
            Load.Waiting -> Waiting(Modifier.heightIn(min = 120.dp))
            is Load.Failed -> Problem(s.message, onRetry = load::retry)
            is Load.Done -> PassportBody(s.value, width)
        }
    }
}

@Composable
private fun PassportBody(page: PassportPage, width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val book = page.book
    val wide = width >= 840
    // The continent the map looks at, or none for the whole world, and the country a finger chose.
    var continent by rememberSaveable { mutableStateOf(-1) }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val country = chosen?.let(World::byCode)
    val lit = remember(book) { WorldPaths.of(book.stamps.map { it.country }) }
    val dots = remember(book) { book.stamps.map { it.country }.filter { it.dot } }
    fun shelf(c: Country, written: String, series: Boolean) =
        nav.open(Page.Browse(BrowseFilter(type = if (series) "series" else "movie", country = written, title = "From ${c.name}")))

    val map: @Composable () -> Unit = {
        T(book.headline, Type.lead, Modifier.semantics { heading() }, color = G.lit(PassportTint))
        Gap(h = 8.dp)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("The world", selected = continent < 0) { continent = -1; chosen = null }
            World.CONTINENTS.forEachIndexed { i, name -> Chip(name, selected = continent == i) { continent = i; chosen = null } }
        }
        Gap(h = 8.dp)
        val view = if (continent >= 0) World.view(continent) else World.view(null)
        Box(Modifier.fillMaxWidth().aspectRatio(if (isWide(width)) World.WIDTH / World.HEIGHT.toFloat() else 1.5f).clip(RoundedCornerShape(G.rCard)).background(G.fill(0.06f))) {
            WorldMap(lit, dots, country, view, Modifier.fillMaxSize()) { chosen = it?.code }
        }
        Gap(h = 12.dp)
        // What the finger chose, said aloud too: the map alone tells a screen reader nothing.
        Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
            val stamp = country?.let { book.stamp(it.code) }
            val ahead = country?.let { c -> book.ahead.firstOrNull { it.first.code == c.code } }
            when {
                country == null -> T("Tap a country on the map, or choose one from your stamps.", Type.meta)
                stamp != null -> {
                    T("${country.name}: ${stamp.line}", Type.title)
                    Gap(h = 8.dp)
                    PillButton("From ${country.name}", onClick = { shelf(country, stamp.written, stamp.films.isEmpty()) }, label = "What the shelf holds from ${country.name}")
                }
                ahead != null -> {
                    T("${country.name}: no stamp yet", Type.title)
                    Gap(h = 8.dp)
                    PillButton("From ${country.name}", onClick = { shelf(country, ahead.second, false) }, label = "What the shelf holds from ${country.name}")
                }
                else -> T("${country.name}: no stamp yet, and nothing from there in this library.", Type.title)
            }
        }
    }
    val stamps: @Composable () -> Unit = {
        if (book.stamps.isEmpty()) {
            T("No stamps yet", Type.lead, Modifier.semantics { heading() })
            Gap(h = 4.dp)
            T(if (book.ahead.isEmpty()) "Silo names no countries for the titles in this library yet." else "One finished film stamps its country, and so do three episodes of a series.", Type.body)
        }
        book.continents.forEach { c ->
            Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                T(c.name, Type.lead, Modifier.weight(1f).semantics { heading() })
                T("${c.stamps.count { it.country.counted }} of ${c.countries}", Type.meta)
            }
            c.stamps.forEach { s -> StampRow(s) { shelf(s.country, s.written, s.films.isEmpty()) } }
        }
    }
    val far: @Composable () -> Unit = {
        if (page.far.isNotEmpty()) {
            Gap(h = 24.dp)
            T("Not visited yet", Type.lead, Modifier.semantics { heading() })
            Gap(h = 12.dp)
            val card = cardWidthDp(width).dp
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                page.far.forEach { p -> PosterCard(p.item, env.catalog, Modifier.width(card), line = p.country.name) { nav.open(Page.Title(p.item.detailTarget, p.item.title)) } }
            }
        }
    }
    if (wide) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
        Column(Modifier.weight(1.7f)) { map(); far() }
        Column(Modifier.weight(1f)) { stamps() }
    } else { map(); Gap(h = 8.dp); stamps(); far() }
}

/** One stamp in the list: the country's two letters in a ring, its name, and what earned it. A tap opens its shelf. */
@Composable
private fun StampRow(s: Stamp, open: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(G.rSmall)).tap("${s.country.name}. ${s.line}", null, "See what the shelf holds from there", open).heightIn(min = 56.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        val tint = G.lit(PassportTint)
        Box(Modifier.size(40.dp).graphicsLayer { rotationZ = -9f }.border(2.dp, tint, CircleShape), contentAlignment = Alignment.Center) { T(s.country.code, Type.label, color = tint, maxLines = 1) }
        Gap(w = 12.dp)
        Column(Modifier.weight(1f)) {
            T(s.country.name, Type.title, maxLines = 1)
            T(s.line, Type.caption, maxLines = 1)
        }
    }
}

/**
 * The map. [lit] is every stamped country as one outline, [dots] the stamped places too small to have one; [focus]
 * stands out. The map glides to [view], a part of the grid, and the glide is read while drawing. A tap tells [onPick]
 * the country under the finger, or the nearest one within a finger's width, or none for open sea.
 */
@Composable
internal fun WorldMap(lit: Path, dots: List<Country>, focus: Country?, view: FloatArray, modifier: Modifier = Modifier, onPick: (Country?) -> Unit) {
    val spec = tween<Float>(if (LocalStill.current) 0 else 400)
    val left = animateFloatAsState(view[0], spec, label = "map-left")
    val top = animateFloatAsState(view[1], spec, label = "map-top")
    val right = animateFloatAsState(view[2], spec, label = "map-right")
    val foot = animateFloatAsState(view[3], spec, label = "map-foot")
    val land = G.fill(0.18f)
    val edge = G.ground.copy(alpha = 0.55f)
    val tint = G.lit(PassportTint)
    val bright = G.ink
    val focusPath = remember(focus?.code) { focus?.takeIf { !it.dot }?.let(WorldPaths::of) }
    val visited = lit.isEmpty.not() || dots.isNotEmpty()
    Canvas(modifier.semantics { contentDescription = if (visited) "Map of the world with your countries lit. The list of stamps names each one." else "Map of the world. No country is lit yet." }
        .pointerInput(view[0], view[1], view[2], view[3]) {
            detectTapGestures { at ->
                val fit = MapFit(view[0], view[1], view[2], view[3], size.width.toFloat(), size.height.toFloat())
                onPick(World.at(fit.gridX(at.x), fit.gridY(at.y), reach = 22.dp.toPx() / fit.scale))
            }
        }) {
        val fit = MapFit(left.value, top.value, right.value, foot.value, size.width, size.height)
        val hair = 0.75.dp.toPx() / fit.scale
        withTransform({ translate(fit.dx, fit.dy); scale(fit.scale, fit.scale, Offset.Zero) }) {
            drawPath(WorldPaths.land, land)
            drawPath(lit, tint)
            drawPath(WorldPaths.land, edge, style = Stroke(hair))
            for (d in dots) drawCircle(tint, 3.dp.toPx() / fit.scale, Offset(d.centreX, d.centreY))
            if (focus != null) {
                if (focusPath != null) { drawPath(focusPath, bright); drawPath(focusPath, edge, style = Stroke(hair * 2)) }
                else { drawCircle(bright, 5.dp.toPx() / fit.scale, Offset(focus.centreX, focus.centreY)); drawCircle(edge, 5.dp.toPx() / fit.scale, Offset(focus.centreX, focus.centreY), style = Stroke(hair * 2)) }
            }
        }
    }
}
