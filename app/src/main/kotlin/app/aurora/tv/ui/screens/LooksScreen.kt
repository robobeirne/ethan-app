package app.aurora.tv.ui.screens

import app.aurora.silo.look.Rooms
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.paddingFromBaseline
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.aurora.silo.look.LookSpec
import app.aurora.silo.look.Looks
import app.aurora.silo.look.Scene
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.LocalLit
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.theme.CutShape
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.Look
import app.aurora.tv.ui.theme.Palette
import app.aurora.tv.ui.theme.SceneArt
import app.aurora.tv.ui.theme.Sky
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import app.aurora.tv.ui.components.rememberLoader
import kotlinx.coroutines.delay

/**
 * The looks as places to walk into: a row of doors, each open on its own scene from ceiling to floor.
 * Stand on one and the whole page wears it. OK keeps it, Back leaves things as they were. With [kids]
 * the page holds the children's places, and a child may open it.
 */
@Composable
fun LooksScreen(kids: Boolean) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val looks = if (kids) Looks.places(app.aurora.silo.discover.Kids.level(graph.settings.kidsLevel)) else Looks.adults
    val worn = if (kids) graph.kidsPlace.id else graph.settings.look
    // A twelve-year-old picks a look. A small child goes to a place.
    val older = kids && looks == Looks.older
    var on by remember { mutableStateOf<LookSpec?>(null) }
    val first = remember { FocusRequester() }
    fun wear(id: String) { if (kids) Look.child(id) else { Look.child(null); Look.id = id } }
    // The page changes only once focus rests: a quick run along the doors paints nothing.
    LaunchedEffect(on) { on?.let { delay(140); wear(it.id) } }
    // Whatever was tried on comes off with the page. What was chosen is in the settings by then.
    DisposableEffect(Unit) { onDispose { graph.dress() } }
    // The same film of yours, with the same posters under it, stands in every door, so what differs is the place.
    val film = rememberLoader("look-film" to kids) {
        if (kids) kidsFaces(graph).mapNotNull { it.posterUrl }.take(1)
        else (kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { graph.cachedHome() } ?: graph.catalog.home()).flatMap { it.items }.let { all ->
            listOfNotNull(all.firstNotNullOfOrNull { it.seriesBackdropUrl ?: it.backdropUrl }) + all.mapNotNull { it.seriesPosterUrl ?: it.posterUrl }.distinct().take(3)
        }
    }.load.let { (it as? app.aurora.tv.ui.components.Load.Ready)?.value }.orEmpty()
    // One row, edge to edge, whatever their number: no hole at the end and none left over.
    val gap = 16.dp
    val wide = (ROOM - gap * (looks.size - 1)) / looks.size
    Box(Modifier.fillMaxSize()) {
        Sky(follow = false)
        // Each place's floor shows in its own door. Under the names the page is quiet, so none stands on a drawing.
        if (kids) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(148.dp).background(Brush.verticalGradient(0f to Color.Transparent, 0.35f to G.ground, 1f to G.ground)))
        Column(Modifier.padding(start = G.titleX, top = G.safeTop + 8.dp)) {
            T(if (older) "Pick your look" else if (kids) "Where shall we go?" else "Look", Type.page)
            Gap(h = 4.dp)
            T(on?.note ?: looks.first { it.id == worn || worn !in looks.map { l -> l.id } }.note, Type.body, maxLines = 1)
            Gap(h = 24.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                looks.forEach { l ->
                    val p = Look.of(l)
                    val here = l == on
                    Column(Modifier.width(wide), horizontalAlignment = Alignment.CenterHorizontally) {
                        Focusable({
                            if (kids) { graph.settings.kidsLook = l.id } else graph.settings.look = l.id
                            graph.dress()
                            Toast.show(if (kids && !older) "Welcome to ${l.name}" else "${l.name} it is")
                            nav.back()
                        }, Modifier.size(wide, 304.dp), RoundedCornerShape(G.rCard), scale = 1.04f, focusRequester = if (l.id == worn) first else null, onFocus = { if (it) on = l }, label = l.name + if (l.id == worn) ", in use" else "") {
                            LookDoor(p, Modifier.fillMaxSize(), film)
                        }
                        // The name in the look's own letters, under its door: no mark ever covers the picture.
                        T(l.name, Type.title.copy(fontFamily = p.styles.display.fontFamily, fontWeight = p.styles.display.fontWeight, fontStyle = p.styles.display.fontStyle), Modifier.fillMaxWidth().paddingFromBaseline(top = 38.dp), color = if (here) G.ink else G.inkDim, maxLines = 1, align = androidx.compose.ui.text.style.TextAlign.Center)
                        Gap(h = 4.dp)
                        Row(Modifier.height(20.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (l.id == worn) { Icon(Icons.check, 14.dp, G.accent); Gap(w = 8.dp); T("In use", Type.caption, color = G.inkDim) }
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) { first.focusSoon() }
}

/**
 * A look seen through a doorway: its scene from top to foot. In a child's place one poster hangs in the place's own cut.
 * A grown-up look shows a small Home: the first of [art] as the big picture, a name and a button on it, and the others as posters in a row.
 */
@Composable
fun LookDoor(p: Palette, modifier: Modifier, art: List<String> = emptyList()) {
    val density = LocalDensity.current.density
    var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    val scene by produceState<ImageBitmap?>(null, p.id, size) {
        if (size.width > 0 && p.scene != Scene.Plain && p.scene != Scene.Aurora) value = SceneArt.door(p.scene, size.width / density, size.height / density, density)
    }
    val hung by produceState<Pair<ImageBitmap, ImageBitmap>?>(null, p.id, size) {
        val k = size.height / Rooms.H
        if (size.width > 0 && p.scene == Scene.Velvet) value = SceneArt.paint("door:cloth", k) { Rooms.cloth } to SceneArt.paint("door:swag", k) { Rooms.front(Scene.Velvet)!! }
    }
    Box(modifier.clip(RoundedCornerShape(G.rCard)).onSizeChanged { size = it }.drawBehind {
        drawRect(p.ground)
        scene?.let { drawImage(it) }
    }) {
        if (p.scene == Scene.Aurora) Sky(look = p, strength = 1.5f)
        if (p.spec in Looks.children) art.firstOrNull()?.let { Hung(p, it, Modifier.align(Alignment.Center).size(84.dp, 126.dp), remember(p.id) { CutShape(p.spec.cut, p.spec.corner * 0.6f) }) }
        else SmallHome(p, art)
        // The theatre's curtain hangs before everything in its door, as it does in the room.
        if (hung != null) Canvas(Modifier.fillMaxSize()) { hung?.let { (cloth, swag) -> drawImage(cloth, androidx.compose.ui.geometry.Offset(this.size.width - cloth.width, 0f)); drawImage(swag, androidx.compose.ui.geometry.Offset(this.size.width - swag.width, 0f)) } }
        Box(Modifier.fillMaxSize().border(1.dp, G.ink.copy(alpha = 0.14f), RoundedCornerShape(G.rCard)))
    }
}

/** Home in small: everything stands at the same height in every look, so two doors side by side show only what the look changes. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.SmallHome(p: Palette, art: List<String>) {
    val s = p.spec
    val round = RoundedCornerShape((s.corner * 0.5f).dp)
    // The picture fills the top and goes into the page at its foot. On paper it is a print on the wall.
    val whole = s.bleed
    val print = p.print
    art.firstOrNull()?.let { film ->
        // On the wall of Daylight it hangs as a print, and the words stand beside and under it in ink.
        if (print) Box(Modifier.padding(start = 40.dp, end = 12.dp, top = 12.dp).fillMaxWidth().height(72.dp).shadow(6.dp, RoundedCornerShape(8.dp)).clip(RoundedCornerShape(8.dp))) {
            androidx.compose.runtime.CompositionLocalProvider(LocalLit provides false) { Art(film, Modifier.fillMaxSize(), placeholder = p.surface) }
        }
        else if (whole) Box(Modifier.padding(start = if (s.bleed) 4.dp else 0.dp, top = 0.dp).fillMaxWidth().height(PICTURE)
            .then(if (s.bleed) Modifier.background(Color(0xFFFFFDF8), RoundedCornerShape(bottomStart = 12.dp)).padding(start = 4.dp, bottom = 4.dp).clip(RoundedCornerShape(bottomStart = 8.dp)) else Modifier)) {
            androidx.compose.runtime.CompositionLocalProvider(LocalLit provides false) { Art(film, Modifier.fillMaxSize(), placeholder = p.surface, mono = s.mono) }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to p.artShade.copy(alpha = 0f), 0.35f to p.artShade.copy(alpha = 0.3f), 1f to p.artShade.copy(alpha = 0.78f))))
        }
        else Box(Modifier.fillMaxWidth().height(PICTURE).graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            drawRect(Brush.verticalGradient(0f to p.artShade.copy(alpha = 0f), 0.45f to p.artShade.copy(alpha = 0.35f), 0.75f to p.artShade.copy(alpha = 0.75f), 1f to p.artShade.copy(alpha = 0.85f)))
            drawRect(Brush.verticalGradient(0.72f to Color.Black, 0.86f to Color.Black.copy(alpha = 0.72f), 1f to Color.Transparent), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
        }) {
            androidx.compose.runtime.CompositionLocalProvider(LocalLit provides false) { Art(film, Modifier.fillMaxSize(), placeholder = p.surface, mono = s.mono) }
        }
    }
    Column(Modifier.padding(start = 12.dp, top = if (print) 84.dp else 72.dp)) {
        // Wide letters are set smaller, so the word is whole in every door.
        val wide = s.names == app.aurora.silo.look.Face.Wide
        T("Tonight", (if (wide) Type.caption else Type.title).copy(fontFamily = p.styles.display.fontFamily, fontWeight = p.styles.display.fontWeight, fontStyle = p.styles.display.fontStyle), modifier = Modifier.paddingFromBaseline(top = 24.dp), color = if (print) p.ink else p.onArt, maxLines = 1)
        Gap(h = 8.dp)
        Box(Modifier.size(44.dp, 16.dp).background(if (s.scope) p.accent else p.focus, p.control?.let { RoundedCornerShape((it * 0.5f).dp) } ?: CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.play, 8.dp, if (s.scope) p.onAccent else p.onFocus) }
    }
    Column(Modifier.padding(start = 12.dp, top = PICTURE + 12.dp)) {
        Box(Modifier.size(48.dp, 4.dp).background(p.ink.copy(alpha = 0.8f), RoundedCornerShape((s.corner * 0.2f).dp)))
        Gap(h = 8.dp)
        // The row runs past the door, as a row runs past the screen.
        Row(Modifier.wrapContentWidth(Alignment.Start, unbounded = true), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            art.drop(1).forEachIndexed { i, poster ->
                Column {
                    Box(Modifier.size(56.dp, 84.dp).clip(round).background(p.surface)) { Art(poster, Modifier.fillMaxSize(), placeholder = p.surface, mono = s.mono && i > 0) }
                    if (i == 0) {
                        Gap(h = 8.dp)
                        Box(Modifier.size(56.dp, 4.dp).clip(CircleShape).background(p.ink.copy(alpha = 0.2f))) {
                            Box(Modifier.size(32.dp, 4.dp).background(s.line?.let { androidx.compose.ui.graphics.SolidColor(Color(it)) } ?: Brush.horizontalGradient(listOf(p.accent, p.accentTo)), CircleShape))
                        }
                    }
                }
            }
        }
    }
}
private val PICTURE = 148.dp

/** One film as it hangs in the look [p], whatever look the page itself wears: its cut, its line, its colours or none. */
@Composable
private fun Hung(p: Palette, film: String, modifier: Modifier, shape: androidx.compose.ui.graphics.Shape) {
    val rim = if (p.spec.cut == app.aurora.silo.look.Cut.Scallop) 6.dp else 0.dp
    Box(modifier.clip(shape).background(if (rim > 0.dp) p.focus else p.surface)) {
        androidx.compose.runtime.CompositionLocalProvider(LocalLit provides true) {
            Art(film, Modifier.fillMaxSize().padding(rim).clip(RoundedCornerShape(if (rim > 0.dp) 4.dp else 0.dp)), placeholder = p.surface, mono = p.spec.mono)
        }
        val line = p.spec.frameLine.map { Color(it) }.let { if (it.size > 1) Brush.horizontalGradient(it) else null }
        if (line != null) Box(Modifier.fillMaxSize().border(1.5.dp, line, shape))
        else if (rim == 0.dp) Box(Modifier.fillMaxSize().border(1.dp, p.ink.copy(alpha = 0.25f), shape))
    }
}

/** From the margin every page starts at to the screen's safe edge. */
private val ROOM = 960.dp - G.titleX - G.safeX
