package app.aurora.tv.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import app.aurora.silo.look.DrawnFaces
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Drawn
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.Sky
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type

/** The twelve drawn faces in two rows. OK on one puts it beside the name on every page of this TV and goes back. A child may open this too. */
@Composable
fun FacesScreen() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val p = graph.store.profile ?: return
    val worn = graph.settings.drawn[p.id]
    val first = remember { FocusRequester() }
    var on by remember { mutableStateOf(worn) }
    fun wear(id: String?) { graph.settings.draw(p.id, id); Toast.show(if (id == null) "Your letter is back" else "Hello, ${p.name}"); nav.back() }
    Box(Modifier.fillMaxSize()) {
        Sky(follow = false)
        Column(Modifier.padding(start = G.titleX, top = G.safeTop + 8.dp)) {
            T(if (graph.kids) "Who are you today?" else "Your picture", Type.page)
            Gap(h = 4.dp)
            T("It stands beside your name on this Fire TV.", Type.body, maxLines = 1)
            Gap(h = 24.dp)
            DrawnFaces.all.chunked(6).forEachIndexed { r, line ->
                if (r > 0) Gap(h = 24.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    line.forEach { f ->
                        Box(Modifier.size(112.dp)) {
                            Focusable({ wear(f.id) }, Modifier.size(112.dp), shape = CircleShape, scale = 1.12f, focusRequester = if (f.id == (worn ?: DrawnFaces.all.first().id)) first else null,
                                onFocus = { if (it) on = f.id }, label = f.name + if (f.id == worn) ", in use" else "") {
                                Drawn(f.id, Modifier.fillMaxSize())
                                Box(Modifier.fillMaxSize().border(1.dp, G.ink.copy(alpha = 0.14f), CircleShape))
                            }
                            if (f.id == worn) Box(Modifier.align(Alignment.BottomEnd).offset(x = (-2).dp, y = (-2).dp).size(28.dp).background(G.focus, CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.check, 16.dp, G.onFocus) }
                        }
                    }
                }
            }
            if (worn != null) { Gap(h = 24.dp); PillButton("Use my letter instead", onClick = { wear(null) }) }
        }
    }
    LaunchedEffect(Unit) { first.focusSoon() }
}
