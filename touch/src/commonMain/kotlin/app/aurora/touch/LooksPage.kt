package app.aurora.touch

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
fun PlacesScreen() = SkyBox { Headed("Where shall we go?") { LookChooser(kids = true) } }

/**
 * The looks as cards, each painted with its own scene and set in its own letters. A tap wears one at
 * once, on the page it is chosen from. Three stand side by side on a tablet, two on a phone.
 */
@Composable
fun LookChooser(kids: Boolean) {
    val haptic = LocalHapticFeedback.current
    val looks = if (kids) Looks.children else Looks.adults
    val worn = if (kids) Prefs.kidsLook else Prefs.look
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val across = if (maxWidth >= 560.dp) 3 else 2
        val wide = (maxWidth - G.gutter * 2 - 12.dp * (across - 1)) / across
        // Where a page is wide and low the cards are too, so all of them stand on the first screen.
        val lines = (looks.size + across - 1) / across
        // The page's head stands at its full height at first, as high as the sign beside it.
        val head = maxOf(40.dp, (app.aurora.touch.design.signRoom()?.second ?: 0.dp) - 56.dp)
        val ratio = if (maxHeight.value.isInfinite()) 1.04f else (wide / ((maxHeight - head - foot(24).coerceAtLeast(24.dp) - 64.dp) / lines - 12.dp).coerceAtLeast(168.dp)).coerceIn(1.04f, 2f)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = G.gutter)) {
            T(looks.first { it.id == worn }.said() + ".", Type.body, Modifier.padding(top = 4.dp, bottom = 16.dp), maxLines = 2)
            looks.chunked(across).forEach { line ->
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    line.forEach { l ->
                        LookCard(l, l.id == worn, wide.value, ratio, Modifier.weight(1f)) {
                            haptic.choice()
                            if (kids) Prefs.chooseKidsLook(l.id) else Prefs.chooseLook(l.id)
                        }
                    }
                    repeat(across - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Gap(h = foot(24))
        }
    }
}

/** One look in small: its scene, its name in its own letters, its button and a line of progress. */
@Composable
private fun LookCard(l: LookSpec, worn: Boolean, wide: Float, ratio: Float, modifier: Modifier, onTap: () -> Unit) {
    val shape = RoundedCornerShape(G.rCard)
    val edge = if (worn) G.main else G.line
    Box(modifier.aspectRatio(ratio).tap(l.name + if (worn) ", in use" else "", null, onTap).semantics { selected = worn }.clip(shape).border(if (worn) 2.dp else 1.dp, edge, shape)) {
        Wear(Look.of(l)) {
            LookPicture(G, wide, ratio, Modifier.fillMaxSize())
            Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                T(l.name, Type.tile, maxLines = 2)
                Gap(h = 12.dp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp, 16.dp).background(G.main, G.pill))
                    Gap(w = 8.dp)
                    Box(Modifier.size(56.dp, 4.dp).clip(G.pill).background(G.ink.copy(alpha = 0.22f))) { Box(Modifier.size(36.dp, 4.dp).background(G.accentLine, G.pill)) }
                }
            }
            if (worn) Box(Modifier.align(Alignment.TopEnd).padding(12.dp).size(24.dp).background(G.main, G.pill), contentAlignment = Alignment.Center) { Icon(Icons.check, null, Modifier.size(14.dp), tint = G.onMain) }
        }
    }
}
