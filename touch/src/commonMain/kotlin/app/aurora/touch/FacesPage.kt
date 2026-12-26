package app.aurora.touch

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import app.aurora.silo.look.DrawnFaces
import app.aurora.touch.design.Drawn
import app.aurora.touch.design.Face
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.Headed
import app.aurora.touch.design.Icons
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.design.choice
import app.aurora.touch.design.tap

/** The twelve drawn faces, with the one in use large above them. A tap wears one at once, on every page of this device. A child may open this too. */
@Composable
fun FacesScreen() = SkyBox { Headed(if (KidsMode.on) "Who are you today?" else "Your picture") {
    val env = LocalEnv.current
    val haptic = LocalHapticFeedback.current
    val p = env.store.profile
    val worn = Prefs.faces[p?.id]
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val across = if (maxWidth >= 560.dp) 6 else 3
        val gap = if (across == 6) 24.dp else 16.dp
        val size = ((maxWidth - G.gutter * 2 - gap * (across - 1)) / across).coerceAtMost(136.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = G.gutter), horizontalAlignment = Alignment.CenterHorizontally) {
            Gap(h = 8.dp)
            Face(p?.name, 112.dp)
            T(p?.name.orEmpty(), Type.headline, Modifier.padding(top = 12.dp, bottom = 24.dp), maxLines = 1)
            DrawnFaces.all.chunked(across).forEach { line ->
                Row(Modifier.fillMaxWidth().padding(bottom = gap), horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally)) {
                    line.forEach { f ->
                        val on = f.id == worn
                        Box(Modifier.size(size).tap(f.name + if (on) ", in use" else "", null) { haptic.choice(); Prefs.chooseFace(f.id) }.semantics { selected = on }) {
                            Drawn(f.id, Modifier.fillMaxSize().clip(G.pill).border(if (on) 3.dp else 1.dp, if (on) G.main else G.line, G.pill))
                            if (on) Box(Modifier.align(Alignment.BottomEnd).size(28.dp).clip(G.pill).background(G.main), contentAlignment = Alignment.Center) { Icon(Icons.check, null, Modifier.size(16.dp), tint = G.onMain) }
                        }
                    }
                }
            }
            if (worn != null) PillButton("Use my letter instead", onClick = { haptic.choice(); Prefs.chooseFace(null) })
            Gap(h = foot(24))
        }
    }
} }
