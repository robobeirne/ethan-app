package app.aurora.tv.ui.screens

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
import androidx.compose.ui.draw.drawBehind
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
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.Look
import app.aurora.tv.ui.theme.Palette
import app.aurora.tv.ui.theme.SceneArt
import app.aurora.tv.ui.theme.Sky
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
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
    val looks = if (kids) Looks.children else Looks.adults
    val worn = if (kids) graph.settings.kidsLook else graph.settings.look
    var on by remember { mutableStateOf<LookSpec?>(null) }
    val first = remember { FocusRequester() }
    fun wear(id: String) { if (kids) Look.child(id) else { Look.child(null); Look.id = id } }
    // The page changes only once focus rests: a quick run along the doors paints nothing.
    LaunchedEffect(on) { on?.let { delay(140); wear(it.id) } }
    // Whatever was tried on comes off with the page. What was chosen is in the settings by then.
    DisposableEffect(Unit) { onDispose { graph.dress() } }
    // One row, edge to edge, whatever their number: no hole at the end and none left over.
    val gap = 16.dp
    val wide = (864.dp - gap * (looks.size - 1)) / looks.size
    Box(Modifier.fillMaxSize()) {
        Sky(follow = false)
        // Each place's floor shows in its own door. Under the names the page is quiet, so none stands on a drawing.
        if (kids) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(148.dp).background(Brush.verticalGradient(0f to Color.Transparent, 0.35f to G.ground, 1f to G.ground)))
        Column(Modifier.padding(start = G.safeX, top = G.safeTop + 8.dp)) {
            T(if (kids) "Where shall we go?" else "Look", Type.page)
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
                            Toast.show(if (kids) "Welcome to ${l.name}" else "${l.name} it is")
                            nav.back()
                        }, Modifier.size(wide, 304.dp), RoundedCornerShape(G.rCard), scale = 1.04f, focusRequester = if (l.id == worn) first else null, onFocus = { if (it) on = l }, label = l.name + if (l.id == worn) ", in use" else "") {
                            LookDoor(p, Modifier.fillMaxSize())
                        }
                        // The name in the look's own letters, under its door: no mark ever covers the picture.
                        T(l.name, Type.title.copy(fontFamily = p.styles.display.fontFamily, fontWeight = p.styles.display.fontWeight), Modifier.fillMaxWidth().paddingFromBaseline(top = 38.dp), color = if (here) G.ink else G.inkDim, maxLines = 1, align = androidx.compose.ui.text.style.TextAlign.Center)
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

/** A look seen through a doorway: its scene from top to foot, with a grown-up look's own button and line of progress low on the left. */
@Composable
fun LookDoor(p: Palette, modifier: Modifier) {
    val density = LocalDensity.current.density
    var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    val art by produceState<ImageBitmap?>(null, p.id, size) {
        if (size.width > 0 && p.scene != Scene.Plain && p.scene != Scene.Aurora) value = SceneArt.door(p.scene, size.width / density, size.height / density, density)
    }
    Box(modifier.clip(RoundedCornerShape(G.rCard)).onSizeChanged { size = it }.drawBehind {
        drawRect(p.ground)
        art?.let { drawImage(it) }
    }) {
        if (p.scene == Scene.Aurora) Sky(look = p, strength = 1.5f)
        if (p.spec in Looks.adults) Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            T("Aa", p.styles.headline.copy(fontFamily = p.styles.display.fontFamily, fontWeight = p.styles.display.fontWeight), color = p.ink)
            Gap(h = 12.dp)
            Box(Modifier.size(48.dp, 16.dp).background(p.focus, CircleShape))
            Gap(h = 12.dp)
            Box(Modifier.size(80.dp, 4.dp).clip(CircleShape).background(p.ink.copy(alpha = 0.2f))) { Box(Modifier.size(48.dp, 4.dp).background(Brush.horizontalGradient(listOf(p.accent, p.accentTo)), CircleShape)) }
        }
        Box(Modifier.fillMaxSize().border(1.dp, G.ink.copy(alpha = 0.14f), RoundedCornerShape(G.rCard)))
    }
}
