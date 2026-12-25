package app.aurora.tv.ui.components

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type

/**
 * A page with nothing on it yet: a small drawing, what belongs here, and one button, all on the page's
 * own left edge. The button takes focus, so the remote always has something to press. [grab] is false
 * where the page has other things to stand on and focus should stay with them.
 */
@Composable
fun EmptyPage(title: String, text: String, icon: ImageVector, button: String, modifier: Modifier = Modifier, focusRequester: FocusRequester? = null, grab: Boolean = true, onClick: () -> Unit) {
    val fr = focusRequester ?: remember { FocusRequester() }
    Column(modifier.widthIn(max = 520.dp)) {
        // Three posters nobody has printed yet, lit by the look's own colour. The front one carries the page's mark.
        val light = G.accent
        Box(Modifier.size(156.dp, 120.dp).clearAndSetSemantics {}.drawBehind {
            val at = androidx.compose.ui.geometry.Offset(size.width / 2, size.height * 0.52f); val r = size.width * 0.95f
            drawCircle(Brush.radialGradient(0f to light.copy(alpha = 0.26f), 0.5f to light.copy(alpha = 0.08f), 1f to androidx.compose.ui.graphics.Color.Transparent, center = at, radius = r), r, at)
        }, contentAlignment = Alignment.BottomCenter) {
            val card = RoundedCornerShape(G.rSmall)
            fun paper(top: Float, foot: Float) = Brush.verticalGradient(listOf(lerp(G.surfaceHi, light, top), lerp(G.surface, light, foot)))
            Box(Modifier.offset(x = (-36).dp, y = (-4).dp).rotate(-10f).size(64.dp, 92.dp).background(paper(0.16f, 0.02f), card))
            Box(Modifier.offset(x = 36.dp, y = (-4).dp).rotate(10f).size(64.dp, 92.dp).background(paper(0.16f, 0.02f), card))
            Box(Modifier.size(76.dp, 112.dp).background(paper(0.55f, 0.14f), card), contentAlignment = Alignment.Center) { Icon(icon, 32.dp, G.ink) }
        }
        Gap(h = 24.dp)
        T(title, Type.headline, maxLines = 2)
        Gap(h = 8.dp)
        T(text, Type.body, maxLines = 4)
        Gap(h = 24.dp)
        PillButton(button, onClick = onClick, focusRequester = fr, lead = true, only = true)
    }
    if (grab) LaunchedEffect(Unit) { fr.focusSoon() }
}

/**
 * [EmptyPage] where a whole page or tab would have been, on the page's own left edge. Its button leads
 * out of the dead end: with nothing named it goes back where the person came from.
 */
@Composable
fun EmptySpot(title: String, text: String, icon: ImageVector, button: String? = null, grab: Boolean = true, onClick: (() -> Unit)? = null) {
    val nav = app.aurora.tv.ui.nav.LocalNav.current
    val home = nav.stack.size < 2
    // In a child's place its friend keeps the empty half of the page company.
    app.aurora.tv.ui.theme.Room.Company()
    // Anywhere else a small painted room does: an evening's picture on a wall, waiting for a film.
    if (!app.aurora.tv.ui.theme.Room.friends(app.aurora.tv.ui.theme.Look.now.scene)) androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().padding(end = G.safeX), contentAlignment = Alignment.CenterEnd) {
        if (maxWidth > 860.dp) app.aurora.tv.ui.screens.EmptyRoom(Modifier.width(272.dp))
    }
    Box(Modifier.fillMaxSize().padding(start = G.contentX, end = G.safeX), contentAlignment = Alignment.CenterStart) {
        EmptyPage(title, text, icon, button ?: if (home) "Browse films" else "Go back", grab = grab,
            onClick = onClick ?: { if (home) nav.home(app.aurora.tv.ui.nav.Tab.Films) else { nav.back(); Unit } })
    }
}
