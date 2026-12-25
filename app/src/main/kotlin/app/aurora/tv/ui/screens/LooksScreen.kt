package app.aurora.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
 * The looks as places to walk into: stand on one and the whole page wears it. OK keeps it, Back leaves
 * things as they were. With [kids] the page holds the children's places, and a child may open it.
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
    // The page changes only once focus rests: a quick run along the cards paints nothing.
    LaunchedEffect(on) { on?.let { delay(140); wear(it.id) } }
    // Whatever was tried on comes off with the page. What was chosen is in the settings by then.
    DisposableEffect(Unit) { onDispose { graph.dress() } }
    Box(Modifier.fillMaxSize()) {
        Sky(follow = false)
        Column(Modifier.padding(start = G.contentX, top = G.safeTop + 8.dp)) {
            T(if (kids) "Where shall we go?" else "Look", Type.page)
            Gap(h = 4.dp)
            T(on?.note ?: looks.first().note, Type.body, maxLines = 1)
            Gap(h = 24.dp)
            looks.chunked(3).forEach { line ->
                Row(Modifier.padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    line.forEach { l ->
                        LookCard(l, l.id == worn, if (l.id == worn) first else null, onFocus = { if (it) on = l }) {
                            if (kids) { graph.settings.kidsLook = l.id } else graph.settings.look = l.id
                            graph.dress()
                            Toast.show(if (kids) "Welcome to ${l.name}" else "${l.name} it is")
                            nav.back()
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) { first.focusSoon() }
}

/** One look in small: its own scene, its own letters, a card, a line of progress and its button. */
@Composable
private fun LookCard(l: LookSpec, worn: Boolean, fr: FocusRequester?, onFocus: (Boolean) -> Unit, onClick: () -> Unit) {
    val p = Look.of(l)
    Focusable(onClick, Modifier.size(248.dp, 146.dp), RoundedCornerShape(G.rCard), focusRequester = fr, onFocus = onFocus, label = l.name + if (worn) ", in use" else "") {
        LookPicture(p, Modifier.fillMaxSize())
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            T(l.name, p.styles.headline.copy(fontFamily = p.styles.display.fontFamily, fontWeight = p.styles.display.fontWeight), color = p.ink, maxLines = 1)
            Gap(h = 8.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp, 16.dp).background(p.focus, CircleShape))
                Gap(w = 8.dp)
                Box(Modifier.size(72.dp, 4.dp).clip(CircleShape).background(p.ink.copy(alpha = 0.2f))) { Box(Modifier.size(46.dp, 4.dp).background(Brush.horizontalGradient(listOf(p.accent, p.accentTo)), CircleShape)) }
            }
        }
        if (worn) Box(Modifier.align(Alignment.TopEnd).padding(12.dp).size(24.dp).background(p.focus, CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.check, 14.dp, p.onFocus) }
        Box(Modifier.fillMaxSize().border(1.dp, G.ink.copy(alpha = 0.14f), RoundedCornerShape(G.rCard)))
    }
}

/** A look's scene, painted small from the same strokes as the page's own. */
@Composable
fun LookPicture(p: Palette, modifier: Modifier) {
    val density = LocalDensity.current.density
    val art by produceState<ImageBitmap?>(null, p.id) { if (p.scene != Scene.Plain && p.scene != Scene.Aurora) value = SceneArt.small(p.scene, 248f, density) }
    Box(modifier.drawBehind {
        drawRect(p.ground)
        art?.let { drawImage(it, dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt())) }
    }) { if (p.scene == Scene.Aurora) Sky(look = p) }
}
