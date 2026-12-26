package app.aurora.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.style.TextAlign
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
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // A small phone: everything a size smaller and the name up beside Close, so that no tool falls below the edge.
        val tight = maxHeight - foot < 440.dp
        val broad = maxWidth >= 600.dp
        // The film's own light falls on the whole page, over the picture and down to the foot: no black field is left.
        val light = mood ?: G.ink
        fun glow(a: Float) = light.copy(alpha = if (mood != null) a else a / 3f)
        Box(Modifier.fillMaxWidth().height(top).background(G.ground).background(Brush.verticalGradient(listOf(glow(0.16f), glow(0.34f)))))
        Box(Modifier.padding(top = foot).fillMaxSize().background(G.ground).background(Brush.verticalGradient(0f to glow(0.46f), 0.45f to glow(0.26f), 1f to glow(0.14f))))
        Row(Modifier.padding(top = top - UPRIGHT_TOP).fillMaxWidth().height(UPRIGHT_TOP).padding(start = EDGE - 11.dp, end = EDGE - 10.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.close, "Close the player", 48.dp, onClick = actions.close)
            if (tight) Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                T(state.title, Type.label, Modifier.semantics { heading() }, color = G.ink, maxLines = 1)
                state.detail?.let { T(it, Type.caption, color = G.inkDim, maxLines = 1) }
            } else Spacer(Modifier.weight(1f))
            BarButton("Lock", Icons.lock, "Lock the screen", onClick = actions.lock)
        }
        BoxWithConstraints(Modifier.padding(top = foot).fillMaxSize().navigationBarsPadding()) {
            val high = maxHeight
            val roomy = high >= 460.dp
            val edge = if (broad) 32.dp else EDGE
            Column(
                Modifier.align(Alignment.TopCenter).then(if (broad) Modifier else Modifier.widthIn(max = 640.dp)).fillMaxWidth().rolls().heightIn(min = high).padding(bottom = if (broad) 32.dp else 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = EvenBeat,
            ) {
                Column(Modifier.fillMaxWidth()) {
                    // Full screen stands at the end of the time bar, where the thumb is.
                    Row(Modifier.fillMaxWidth().padding(start = edge, end = edge - 11.dp), verticalAlignment = Alignment.CenterVertically) {
                        TimeBar(state, actions, Modifier.weight(1f)) {}
                        RoundButton(Icons.grow, "Full screen", 48.dp) { actions.lay(true) }
                    }
                    val clock = (if (broad) Type.title else Type.label).copy(fontWeight = FontWeight.Medium)
                    Row(Modifier.fillMaxWidth().padding(start = edge, end = edge + 37.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Digits(clockText(state.positionMs), clock, G.ink)
                        Digits("-" + clockText((state.durationMs - state.positionMs).coerceAtLeast(0)), clock, G.inkDim)
                    }
                    if (!tight) Column(Modifier.padding(start = edge, end = edge, top = if (broad) 24.dp else if (roomy) 16.dp else 8.dp)) {
                        // With room, the film carries its own lettering, playing or not: nothing moves when it stops.
                        if (roomy && state.logo != null) Art(
                            state.logo, state.title, Modifier.widthIn(max = if (broad) 440.dp else 260.dp).fillMaxWidth().height(if (broad) 96.dp else 56.dp).semantics { contentDescription = state.title; heading() },
                            scale = ContentScale.Fit, alignment = Alignment.BottomStart, placeholder = Color.Transparent, logo = true,
                        ) else T(state.title, if (broad) Type.headline else Type.lead, Modifier.semantics { heading() }, color = G.ink, maxLines = 1)
                        state.detail?.let { T(it, if (broad) Type.title else Type.meta, Modifier.padding(top = if (roomy && state.logo != null) 8.dp else 2.dp), color = G.inkDim, maxLines = 1) }
                    }
                }
                // One place for all that comes and goes, always as high: the play button never moves under the thumb.
                Box(Modifier.fillMaxWidth().heightIn(min = if (tight) 56.dp else 64.dp), contentAlignment = Alignment.Center) {
                    if (slot != null) Box(Modifier.padding(horizontal = edge)) { slot() }
                    else if (!state.playing && !state.loading && state.faces.isNotEmpty()) FacesLine(state, Modifier.align(Alignment.CenterStart).padding(start = edge - 8.dp), onPanel)
                }
                Transport(state, actions, play = if (broad) 128.dp else if (tight) 68.dp else 88.dp, jump = if (broad) 112.dp else if (tight) 60.dp else 72.dp, arrow = if (broad) 76.dp else if (tight) 42.dp else 50.dp, gap = if (broad) 72.dp else 32.dp, Modifier)
                // The most used stand in one row under the thumb, without plates. A second row holds the others where the page has the height for it, else they are one tap behind More. A tablet has room for all of them side by side.
                val tools = barTools(state, actions, onPanel, extras = true).filter { it.text != "Lock" && it.text != "Upright" }
                val two = !broad && high >= TWO_ROWS * LocalDensity.current.fontScale.coerceAtLeast(1f)
                val (first, rest) = uprightTools(tools, broad, two)
                val each = Modifier.heightIn(min = if (broad) 96.dp else if (tight) 60.dp else 72.dp)
                val tiles = ArrayList<@Composable (Modifier) -> Unit>()
                first.forEach { t -> tiles += { m -> Tile(SHORT[t.text] ?: t.text, t.icon, m, t.label ?: t.text, t.lit, t.now, t.hold, t.run) } }
                if (rest.isNotEmpty()) tiles += { m -> Tile("More", Icons.more, m, "More buttons", active = rest.any { it.lit }) { PanelFrom.rest = rest.map { it.text }; onPanel(ChromePanel.More) } }
                // In one row the tile that names two things is the wider: cut to "Sound" it would hide the subtitles.
                // Two rows are as long as each other, so the columns stand under one another; a gap at the end keeps them so.
                val across = if (two && tiles.size > 4) (tiles.size + 1) / 2 else tiles.size.coerceAtLeast(1)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    tiles.chunked(across).forEach { line ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = if (broad) edge else 16.dp), horizontalArrangement = Arrangement.spacedBy(if (broad) 12.dp else 8.dp)) {
                            line.forEachIndexed { i, it -> it(each.weight(if (across == tiles.size && i == 0 && first.firstOrNull()?.text == BOTH) 1.4f else 1f)) }
                            repeat(across - line.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

/** The words of a tool that are too long for a quarter of the page. */
private val SHORT = mapOf("Small window" to "Window")
private const val BOTH = "Sound and subtitles"

/** The height under the picture from which a phone has room for two rows of tools and still an even beat over them. */
private val TWO_ROWS = 496.dp

/** What stands under the play button and what waits behind More: the first three and More on a phone, eight where it has room for [two] rows, all of them on a tablet. One alone is never put away. */
internal fun uprightTools(all: List<Tool>, broad: Boolean, two: Boolean = false): Pair<List<Tool>, List<Tool>> {
    val room = if (two) 8 else 4
    return if (broad || all.size <= room) all to emptyList() else all.take(room - 1) to all.drop(room - 1)
}

/**
 * The page's four parts, one under the other: what plays, what comes and goes, the play button, the tools.
 * The space above the play button is as deep as the one under it. What comes and goes lies in the first of
 * them where it fits, so an empty place for it is no hole. The play button stands still either way.
 */
private object EvenBeat : Arrangement.Vertical {
    override fun androidx.compose.ui.unit.Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
        if (sizes.size != 4) { var y = 0; sizes.forEachIndexed { i, s -> outPositions[i] = y; y += s }; return }
        val (head, slot, play, tools) = sizes
        val free = (totalSize - head - play - tools).coerceAtLeast(0)
        // An offer stands clear of the lines over it and of the play button.
        val over = maxOf(free / 2, minOf(slot + 2 * 16.dp.roundToPx(), free))
        outPositions[0] = 0; outPositions[1] = head + (over - slot) / 2
        outPositions[2] = head + over; outPositions[3] = totalSize - tools
    }
}

/** One thing to choose: its mark over its word. Where a choice is in force the word is that choice: "1080p", "1.5×". */
@Composable
private fun Tile(word: String, icon: ImageVector, modifier: Modifier, label: String = word, active: Boolean = false, now: String? = null, hold: Pair<String, () -> Unit>? = null, onClick: () -> Unit) = Column(
    modifier.clip(RoundedCornerShape(G.rCard)).combinedClickable(role = Role.Button, onLongClickLabel = hold?.first, onLongClick = hold?.second, onClick = onClick).semantics { contentDescription = label }.padding(vertical = 4.dp),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
) {
    Box(Modifier.height(28.dp), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(26.dp), tint = if (active) G.accent else G.ink)
    }
    T(now ?: word, Type.caption, color = if (active) G.accent else G.inkDim, maxLines = 3, align = TextAlign.Center)
}

/** One of the picture's touches, told at the first tap on a film. It lies over the picture, stops nothing and goes by itself. */
@Composable
internal fun TouchHint(touch: PictureTouches.Touch, modifier: Modifier) =
    Box(modifier.widthIn(max = 440.dp).clip(RoundedCornerShape(G.rPanel)).background(Color(0xE6101012)).padding(horizontal = 16.dp, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }) { TouchRow(touch.icon, touch.how, touch.does) }

@Composable
private fun TouchRow(icon: ImageVector, how: String, does: String) = Row(
    Modifier.padding(vertical = 4.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
) {
    Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0x1FFFFFFF)), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(22.dp), tint = G.ink) }
    Column(Modifier.weight(1f, fill = false)) { T(how, Type.label, color = G.ink); T(does, Type.caption, color = G.inkDim) }
}

/**
 * Upright the next episode stands in the place for all that comes and goes: it covers no button and not the
 * film. Each button says what it does; on a phone they have a line of their own under the words.
 */
@Composable
internal fun NextLine(name: String, countLeft: Int?, over: Boolean, onPlay: () -> Unit, onStay: () -> Unit) = BoxWithConstraints(Modifier.widthIn(max = 640.dp)) {
    val broad = maxWidth >= 560.dp
    val words: @Composable (Modifier) -> Unit = { m ->
        val said = m.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite; contentDescription = "Next episode: $name" }
        val count = countLeft?.let { "Next in $it" } ?: "Up next"
        if (broad) Column(said) { T(count, Type.label, color = G.ink, maxLines = 1); T(name, Type.caption, color = G.inkDim, maxLines = 1) }
        else Row(said, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { T(count, Type.label, color = G.ink, maxLines = 1); T(name, Type.caption, Modifier.weight(1f), color = G.inkDim, maxLines = 1) }
    }
    val play: @Composable () -> Unit = { PillButton("Next episode", primary = true, onClick = onPlay, label = "Play next episode") }
    val stay: @Composable () -> Unit = { PillButton(if (over) "Close" else "Watch credits", onClick = onStay, label = if (over) "Close" else EpisodeEnd.CREDITS) }
    val plate = Modifier.fillMaxWidth().clip(RoundedCornerShape(G.rPanel)).background(Color(0x1FFFFFFF))
    if (broad) Row(plate.padding(start = 16.dp, end = 8.dp).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { words(Modifier.weight(1f)); play(); stay() }
    else Column(plate.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { words(Modifier.padding(horizontal = 8.dp)); app.aurora.touch.EvenButtons { play(); stay() } }
}

/** A tap on the upright picture brings this, as on its side it brings the bars. The buttons under the film stay the way for a screen reader. */
@Composable
internal fun PictureButton(playing: Boolean, modifier: Modifier, onClick: () -> Unit) = Box(
    modifier.size(64.dp).clip(CircleShape).background(Color(0x99000000)).clickable(onClick = onClick).clearAndSetSemantics {}, contentAlignment = Alignment.Center,
) { Icon(if (playing) Icons.pause else Icons.play, null, Modifier.size(36.dp), tint = Color.White) }

/** The next episode, offered over the film while the credits run and again at the very end. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NextUpCard(name: String, countLeft: Int?, over: Boolean, onPlay: () -> Unit, onStay: () -> Unit, modifier: Modifier) =
    Column(modifier.filmGlass(RoundedCornerShape(G.rPanel)).border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(G.rPanel)).padding(24.dp)) {
        T(countLeft?.let { "Next episode in $it" } ?: "Up next", Type.meta, color = G.inkDim)
        T(name, Type.lead, color = G.ink, maxLines = 2)
        Spacer(Modifier.height(16.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton("Play next episode", primary = true, onClick = onPlay)
            PillButton(if (over) "Close" else EpisodeEnd.CREDITS, onClick = onStay)
        }
    }

/** Asked over the paused film when episode after episode began by itself. [name] is the one that would come. */
@Composable
internal fun StillThere(name: String?, onGo: () -> Unit, onClose: () -> Unit) = Box(Modifier.fillMaxSize().background(Color(0xF7000000)).pointerInput(Unit) { detectTapGestures { } }, contentAlignment = Alignment.Center) {
    Column(Modifier.rolls().padding(24.dp).widthIn(max = 480.dp).semantics { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) {
        T("Are you still watching?", Type.lead, Modifier.semantics { heading() }, color = G.ink, align = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        T("Paused, so episodes don’t play to an empty room." + (name?.let { "\nNext: $it" } ?: ""), Type.body, color = G.inkDim, align = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        app.aurora.touch.EvenButtons {
            PillButton("Keep watching", primary = true, onClick = onGo)
            PillButton("Close", onClick = onClose)
        }
    }
}
