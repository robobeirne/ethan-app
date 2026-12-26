package app.aurora.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type

/**
 * One large choice: a picture of what it does as it stands now, with its [title] and its [value] under it.
 * The page's help says the rest while the remote stands on it. A choice that is [on] wears a tick.
 */
@Composable
internal fun ChoiceTile(title: String, value: String, help: String, modifier: Modifier = Modifier, focusRequester: FocusRequester? = null, on: Boolean = false, says: String? = null, onClick: () -> Unit, picture: @Composable BoxScope.() -> Unit) {
    val pane = LocalRowHelp.current
    var focused by remember { mutableStateOf(false) }
    if (focused && pane != null) LaunchedEffect(title, help) { pane.value = RowHelp(title, help) }
    Column(modifier) {
        Focusable(onClick, Modifier.fillMaxWidth().aspectRatio(16f / 9f), shape = RoundedCornerShape(G.rCard), scale = 1.04f, focusRequester = focusRequester, onFocus = { focused = it },
            label = says ?: listOf(title, value).filter { it.isNotBlank() }.joinToString(", ")) {
            Box(Modifier.fillMaxSize().background(G.surface).clearAndSetSemantics {}) { picture() }
            if (on) Box(Modifier.align(Alignment.TopEnd).padding(12.dp).size(24.dp).background(G.accent, CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.check, 16.dp, G.onAccent) }
        }
        Gap(h = 12.dp)
        Column(Modifier.clearAndSetSemantics {}) {
            T(title, Type.label, color = if (focused) G.ink else G.inkDim, weight = FontWeight.SemiBold, maxLines = 2)
            if (value.isNotBlank()) T(value, Type.caption, color = if (focused) G.inkDim else G.muted, maxLines = 2)
        }
    }
}

/** The whole app in small: its side, a film across the top, and a row of cards under it. [films] are the household's own where there are any. */
@Composable
internal fun BoxScope.AppPicture(films: List<Item>) {
    val lead = films.firstOrNull()
    Box(Modifier.fillMaxSize().background(G.ground))
    Box(Modifier.fillMaxWidth().fillMaxHeight(0.72f)) { Art(lead?.let { it.backdropUrl ?: it.stillUrl ?: it.posterUrl } ?: "demo:still/23/Preview", Modifier.fillMaxSize()) }
    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(0.24f to G.ground.copy(alpha = 0f), 0.72f to G.ground)))
    Column(Modifier.align(Alignment.CenterStart).padding(start = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { repeat(5) { Box(Modifier.size(4.dp).background(if (it == 1) G.accent else G.muted, CircleShape)) } }
    Row(Modifier.align(Alignment.BottomStart).padding(start = 24.dp, bottom = 12.dp, end = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(5) { i ->
            Box(Modifier.weight(1f).aspectRatio(16f / 9f).clip(RoundedCornerShape(G.rSmall * 0.5f)).background(G.surfaceHi)) {
                Art(films.getOrNull(i + 1)?.let { it.backdropUrl ?: it.stillUrl ?: it.posterUrl } ?: "demo:still/${24 + i}/Preview", Modifier.fillMaxSize())
            }
        }
    }
}

/** What follows a page's choices: the help of the one in focus, in a place of its own so nothing under it moves. */
@Composable
internal fun ChoiceHelp(lines: Int = 2) {
    val h = LocalRowHelp.current?.value
    val tall = with(androidx.compose.ui.platform.LocalDensity.current) { Type.body.fontSize.toDp() } * 1.5f * lines
    Box(Modifier.width(680.dp).height(tall)) { if (h != null) T(h.text, Type.body, maxLines = lines) }
}
