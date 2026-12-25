package app.aurora.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aurora.touch.Art
import app.aurora.touch.EpisodeEnd
import app.aurora.touch.PictureTouches
import app.aurora.touch.design.G
import app.aurora.touch.design.Icons
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.T
import app.aurora.touch.design.Type

/** The row over the picture of a phone held upright. */
internal val UPRIGHT_TOP = 56.dp

/** Where the picture stands on an upright screen, or null when the screen has no room for one with its controls under it. */
internal fun uprightPicture(width: Dp, height: Dp, statusBar: Dp): Pair<Dp, Dp>? {
    val tall = width * 9f / 16f
    return if (height > width && height >= tall + 360.dp) (statusBar + UPRIGHT_TOP) to tall else null
}

/**
 * The player for one hand: the picture at the top, all it answers to under it, where the thumb is.
 * Nothing hides, so nothing has to be called up. Turning the phone lays the film across the screen.
 * [slot] holds what comes and goes: Skip, the way back after a jump, the timer's last call.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UprightPlayer(state: ChromeState, actions: ChromeActions, onPanel: (ChromePanel?) -> Unit, top: Dp, picture: Dp, mood: Color? = null, slot: (@Composable () -> Unit)? = null) {
    val foot = top + picture
    Box(Modifier.fillMaxSize()) {
        // The film's own light falls on the page under it.
        if (mood != null) Box(Modifier.padding(top = foot).fillMaxWidth().height(320.dp).background(Brush.verticalGradient(listOf(mood.copy(alpha = 0.34f), Color.Transparent))))
        Row(Modifier.padding(top = top - UPRIGHT_TOP).fillMaxWidth().height(UPRIGHT_TOP).padding(start = EDGE - 11.dp, end = EDGE - 10.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.close, "Close the player", 48.dp, onClick = actions.close)
            Spacer(Modifier.weight(1f))
            BarButton("Lock", Icons.lock, "Lock the screen", onClick = actions.lock)
            BarButton("Full screen", Icons.grow) { actions.lay(true) }
        }
        BoxWithConstraints(Modifier.padding(top = foot).fillMaxSize().navigationBarsPadding()) {
            val high = maxHeight
            val roomy = high >= 460.dp
            Column(
                Modifier.align(Alignment.TopCenter).widthIn(max = 640.dp).fillMaxWidth().rolls().heightIn(min = high).padding(bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.fillMaxWidth()) {
                    TimeBar(state, actions, Modifier.padding(horizontal = EDGE).fillMaxWidth()) {}
                    val clock = Type.label.copy(fontWeight = FontWeight.Medium)
                    Row(Modifier.fillMaxWidth().padding(horizontal = EDGE), horizontalArrangement = Arrangement.SpaceBetween) {
                        Digits(clockText(state.positionMs), clock, G.ink)
                        Digits("-" + clockText((state.durationMs - state.positionMs).coerceAtLeast(0)), clock, G.inkDim)
                    }
                    Column(Modifier.padding(start = EDGE, end = EDGE, top = if (roomy) 16.dp else 8.dp)) {
                        // With room, the film carries its own lettering, playing or not: nothing moves when it stops.
                        if (roomy && state.logo != null) Art(
                            state.logo, state.title, Modifier.widthIn(max = 260.dp).fillMaxWidth().height(56.dp).semantics { contentDescription = state.title; heading() },
                            scale = ContentScale.Fit, alignment = Alignment.BottomStart, placeholder = Color.Transparent, logo = true,
                        ) else T(state.title, Type.lead, Modifier.semantics { heading() }, color = G.ink, maxLines = 1)
                        state.detail?.let { T(it, Type.meta, Modifier.padding(top = if (roomy && state.logo != null) 8.dp else 2.dp), color = G.inkDim, maxLines = 1) }
                    }
                }
                // One place for all that comes and goes, always as high: the play button never moves under the thumb.
                Box(Modifier.fillMaxWidth().heightIn(min = 64.dp), contentAlignment = Alignment.Center) {
                    if (slot != null) Box(Modifier.padding(horizontal = EDGE)) { slot() }
                    else if (!state.playing && !state.loading && state.faces.isNotEmpty()) FacesLine(state, Modifier.align(Alignment.CenterStart).padding(start = EDGE - 8.dp), onPanel)
                }
                Transport(state, actions, play = 88.dp, jump = 72.dp, arrow = 50.dp, gap = 32.dp, Modifier)
                FlowRow(
                    Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = if (roomy) 16.dp else 4.dp), maxItemsInEachRow = 4,
                    horizontalArrangement = Arrangement.SpaceEvenly, verticalArrangement = Arrangement.spacedBy(if (roomy) 8.dp else 0.dp),
                ) {
                    val each = Modifier.weight(1f)
                    val all = buildList<@Composable () -> Unit> {
                        add { Tile("Subtitles", Icons.subtitles, each, label = "Sound and subtitles") { onPanel(ChromePanel.Tracks) } }
                        if (state.episode) add { Tile("Episodes", Icons.episodes, each) { onPanel(ChromePanel.Episodes) } }
                        else if (state.others) add { Tile("More", Icons.episodes, each, label = "More to watch") { onPanel(ChromePanel.Others) } }
                        state.quality?.let { q -> add { Tile("Quality", Icons.layers, each, label = "Quality, now $q", now = q) { onPanel(ChromePanel.Quality) } } }
                        add { Tile("Speed", Icons.speed, each, label = "Speed: ${speedText(state.speed)}", now = speedText(state.speed).takeIf { state.speed != 1f }) { onPanel(ChromePanel.Speed) } }
                        if (state.chapters.size > 1) add { Tile("Chapters", Icons.chapters, each) { onPanel(ChromePanel.Chapters) } }
                        if (state.episode) add { Tile("Next", Icons.next, each, label = "Next episode", onClick = actions.next) }
                        add { Tile(state.sleep ?: "Sleep timer", Icons.moon, each, label = "Sleep timer" + (state.sleep?.let { ", $it" } ?: ""), active = state.sleep != null) { onPanel(ChromePanel.Sleep) } }
                        if (state.smallWindow) add { Tile("Small window", Icons.pip, each, onClick = actions.smallWindow) }
                    }
                    all.forEach { it() }
                    // The last row keeps the columns of the ones above it.
                    repeat((4 - all.size % 4) % 4) { Spacer(each) }
                }
            }
        }
    }
}

/** One thing to choose: its mark over its word. Where a choice is in force, that stands in the mark's place: "1080p", "1.5×". */
@Composable
private fun Tile(word: String, icon: ImageVector, modifier: Modifier, label: String = word, active: Boolean = false, now: String? = null, onClick: () -> Unit) = Column(
    modifier.clip(RoundedCornerShape(G.rCard)).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }.heightIn(min = 60.dp).padding(vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    Box(Modifier.height(28.dp), contentAlignment = Alignment.Center) {
        if (now != null) T(now, Type.title, color = G.ink, maxLines = 1) else Icon(icon, null, Modifier.size(26.dp), tint = if (active) G.accent else G.ink)
    }
    T(word, Type.caption, color = if (active) G.accent else G.inkDim, maxLines = 1)
}

/** Shown once, over the first film: what the picture answers to. The film waits behind it. */
@Composable
internal fun TouchesCard(modifier: Modifier, onDone: () -> Unit) {
    Column(
        modifier.widthIn(max = 560.dp).clip(RoundedCornerShape(G.rPanel)).background(G.panel.copy(alpha = 1f)).border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(G.rPanel)).padding(start = 24.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            T("Your fingers on the picture", Type.lead, Modifier.weight(1f).semantics { heading() }, color = G.ink, maxLines = 2)
            PillButton("Got it", primary = true, onClick = onDone)
        }
        Column(Modifier.weight(1f, fill = false).rolls().padding(top = 8.dp)) { PictureTouches.all.forEach { TouchRow(it.icon, it.how, it.does) } }
    }
}

@Composable
private fun TouchRow(icon: ImageVector, how: String, does: String) = Row(
    Modifier.fillMaxWidth().padding(vertical = 4.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
) {
    Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0x1FFFFFFF)), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(22.dp), tint = G.ink) }
    Column(Modifier.weight(1f)) { T(how, Type.label, color = G.ink); T(does, Type.caption, color = G.inkDim) }
}

/** The next episode, offered while the credits run and again at the very end. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NextUpCard(name: String, countLeft: Int?, over: Boolean, onPlay: () -> Unit, onStay: () -> Unit, modifier: Modifier, upright: Boolean = false) =
    // Upright it lies over buttons, not over the film: no glass there.
    Column(modifier.then(if (upright) Modifier.clip(RoundedCornerShape(G.rPanel)).background(G.panel.copy(alpha = 1f)) else Modifier.filmGlass(RoundedCornerShape(G.rPanel))).border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(G.rPanel)).padding(if (upright) 16.dp else 24.dp)) {
        T(countLeft?.let { "Next episode in $it" } ?: "Up next", Type.meta, color = G.inkDim)
        T(name, Type.lead, color = G.ink, maxLines = 2)
        Spacer(Modifier.height(16.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton("Play next episode", primary = true, onClick = onPlay)
            PillButton(if (over) "Close" else EpisodeEnd.CREDITS, onClick = onStay)
        }
    }
