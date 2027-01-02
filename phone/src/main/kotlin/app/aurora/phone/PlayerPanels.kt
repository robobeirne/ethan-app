package app.aurora.phone

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import app.aurora.silo.lounge.SubtitleDelay
import app.aurora.touch.design.G
import app.aurora.touch.design.Icons
import app.aurora.touch.design.LocalStill
import app.aurora.touch.design.Motion
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import kotlinx.coroutines.launch

/*
 * The player's panels: one material, one size rule, one way in and out. A panel is as tall as what it
 * holds, stands beside the button that opened it, comes from that button's edge of the screen, follows
 * a finger and goes when it is pushed out. A choice closes it; a switch, a dial and a step do not.
 */

/** The button last pressed: how far along the screen it stands, and whether at the top. */
internal object PanelFrom {
    var x: Float? = null
        private set
    var high = false
        private set
    /** The words of the buttons that stand behind More. */
    var rest: List<String> = emptyList()
    /** The part of the sound and subtitles sheet that stands open. */
    var sound by mutableStateOf(false)
    fun take(x: Float, high: Boolean) { this.x = x; this.high = high }
    fun clear() { x = null; high = false }
}

/** Where a panel stands and what it may cover. */
class PanelPlace(
    /** A held-upright phone: across the screen, under the picture, which ends here. */
    val under: Dp? = null,
    /** Beside this place along the screen, in pixels. Null is the right edge. */
    val x: Float? = null,
    /** From the top edge instead of the bottom one. */
    val high: Boolean = false,
)

/** A panel that a finger can push back out the way it came. 0 is in place. */
@Stable
internal class PanelSlide(private val scope: kotlinx.coroutines.CoroutineScope, private val still: Boolean, val high: Boolean, start: Float, private val close: () -> Unit) {
    /** How far out, as a share of the way. */
    val out = Animatable(start)
    var travel by mutableIntStateOf(0)
    private val way get() = if (high) -1f else 1f

    suspend fun come() = out.animateTo(0f, if (still) tween(Motion.QUICK) else Motion.page(false))
    suspend fun go() = out.animateTo(1f, if (still) tween(Motion.QUICK) else Motion.page(false))

    /** Follows the finger. Returns how much of [by] it used. */
    fun pull(by: Float): Float {
        if (travel <= 0) return 0f
        val before = out.value
        val now = (before + by * way / travel).coerceIn(0f, 1f)
        if (now == before) return 0f
        scope.launch { out.snapTo(now) }
        return by
    }

    /** The finger lifted at this speed, in pixels a second: out it goes, or back into place. */
    fun let(speed: Float) {
        val fast = speed * way
        if (fast > 900f || (out.value > 0.32f && fast > -300f)) close()
        else scope.launch { out.animateTo(0f, if (still) tween(Motion.QUICK) else Motion.soft(false), initialVelocity = if (travel > 0) fast / travel else 0f) }
    }

    /** A list at its end hands the finger on to the panel; pushed back, the panel settles before the list moves. */
    val scroll = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
            if (source == NestedScrollSource.UserInput && out.value > 0f && available.y * way < 0) Offset(0f, pull(available.y)) else Offset.Zero
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
            if (source == NestedScrollSource.UserInput && available.y * way > 0) Offset(0f, pull(available.y)) else Offset.Zero
        override suspend fun onPreFling(available: Velocity): Velocity = if (out.value > 0f) { let(available.y); available } else Velocity.Zero
    }
}

/** The panel in force, or the last one on its way out. */
@Composable
fun PlayerPanels(
    panel: ChromePanel?, state: ChromeState, actions: ChromeActions, onPanel: (ChromePanel?) -> Unit,
    sound: List<TrackChoice>, subtitles: List<TrackChoice>, desk: PlayerDesk, under: Dp? = null, mood: Color? = null,
) {
    var held by remember { mutableStateOf<Pair<ChromePanel, PanelPlace>?>(null) }
    val h = held
    // A page of the same panel stays where the panel stands.
    val show = panel?.let { p -> if (h != null) p to h.second else p to PanelPlace(under, PanelFrom.x, PanelFrom.high) } ?: h ?: return
    LaunchedEffect(show) { held = show }
    val still = LocalStill.current
    val scope = rememberCoroutineScope()
    val slide = remember { PanelSlide(scope, still, show.second.high && under == null, 1f) { onPanel(null) } }
    LaunchedEffect(panel == null) { if (panel != null) slide.come() else { slide.go(); held = null; PanelFrom.clear() } }
    PanelFrame(show.first, state, actions, onPanel, sound, subtitles, desk, if (under != null) PanelPlace(under) else show.second, slide, mood)
}

/** One panel, in place. */
@Composable
fun PlayerPanel(
    panel: ChromePanel, state: ChromeState, actions: ChromeActions, onPanel: (ChromePanel?) -> Unit,
    sound: List<TrackChoice>, subtitles: List<TrackChoice>, desk: PlayerDesk = PlayerDesk(), place: PanelPlace = PanelPlace(),
) {
    val scope = rememberCoroutineScope()
    val still = LocalStill.current
    PanelFrame(panel, state, actions, onPanel, sound, subtitles, desk, place, remember { PanelSlide(scope, still, place.high, 0f) { onPanel(null) } }, null)
}


private fun widthOf(panel: ChromePanel, room: Dp, high: Boolean, desk: PlayerDesk): Dp = when (panel) {
    ChromePanel.Tracks -> if (room >= 700.dp) 620.dp else 380.dp
    ChromePanel.Speed -> 260.dp
    // Low and wide, two short lists stand side by side; with height to spare they stand under each other.
    ChromePanel.Quality -> if (!high && room >= 700.dp && desk.quality.let { it != null && it.files.size > 1 && it.choices.isNotEmpty() }) 620.dp else 380.dp
    ChromePanel.Sleep, ChromePanel.Look -> if (!high && room >= 700.dp) 620.dp else 380.dp
    ChromePanel.Episodes, ChromePanel.Others -> 460.dp
    else -> 380.dp
}

@Composable
private fun PanelFrame(
    panel: ChromePanel, state: ChromeState, actions: ChromeActions, onPanel: (ChromePanel?) -> Unit,
    sound: List<TrackChoice>, subtitles: List<TrackChoice>, desk: PlayerDesk, place: PanelPlace, slide: PanelSlide, mood: Color?,
) {
    val still = LocalStill.current
    val safe = WindowInsets.safeDrawing.asPaddingValues()
    val side = LocalLayoutDirection.current
    // The subtitle pages show the film as they change it: the picture stays bright behind them.
    val clear = panel == ChromePanel.Look || panel == ChromePanel.Timing || place.under != null
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Behind the panel, not around it: a button around the lists would swallow them for a screen reader.
        Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = (1f - slide.out.value).coerceIn(0f, 1f) }.background(if (clear) Color.Transparent else Color(0x59000000))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = "Close") { onPanel(null) },
        )
        val sheet = place.under != null
        val rim = 12.dp
        val top = safe.calculateTopPadding(); val foot = safe.calculateBottomPadding()
        val left = safe.calculateStartPadding(side); val right = safe.calculateEndPadding(side)
        val big = maxWidth >= 1000.dp && maxHeight >= 600.dp
        // On a tablet it stands clear of the bar whose button it answers. On a phone it needs the height.
        val clearOf = if (big) (if (place.high) 80.dp else 136.dp) else 0.dp
        val wide = if (sheet) minOf(maxWidth, 640.dp) else minOf(widthOf(panel, maxWidth, big, desk), maxWidth - left - right - rim * 2)
        val tall = if (sheet) maxHeight - place.under!! else maxHeight - top - foot - rim * 2 - clearOf
        val screen = maxWidth
        val at = with(LocalDensity.current) {
            if (sheet) (screen - wide) / 2
            else (place.x?.toDp()?.minus(wide / 2) ?: screen).coerceIn(left + rim, maxOf(left + rim, screen - right - rim - wide))
        }
        // On a tablet held upright the sheet is narrower than the page. The page's own buttons beside it would look like part of it: they fade while it stands.
        if (sheet && wide < maxWidth) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(tall).graphicsLayer { alpha = (1f - slide.out.value).coerceIn(0f, 1f) }.background(app.aurora.touch.sheetPaper(mood).copy(alpha = 0.94f)))
        val shape = if (sheet) RoundedCornerShape(topStart = G.rPanel, topEnd = G.rPanel) else RoundedCornerShape(G.rPanel)
        val gap = with(LocalDensity.current) { (rim + clearOf + if (place.high) top else foot).roundToPx() }
        Column(
            Modifier.align(if (slide.high) Alignment.TopStart else Alignment.BottomStart).offset(x = at)
                .padding(top = if (sheet || !slide.high) 0.dp else top + rim + clearOf, bottom = if (sheet || slide.high) 0.dp else foot + rim + clearOf)
                .width(wide)
                .onSizeChanged { slide.travel = it.height + if (sheet) 0 else gap }
                .graphicsLayer { val o = slide.out.value; if (still) alpha = (1f - o).coerceIn(0f, 1f) else translationY = o * slide.travel * if (slide.high) -1f else 1f }
                .filmGlass(shape, app.aurora.touch.sheetPaper(mood).takeIf { sheet }).border(1.dp, Color(0x24FFFFFF), shape)
                // Eats a tap beside a row. Not a button: a screen reader would read the whole panel as one.
                .pointerInput(Unit) { detectTapGestures { } }
                .draggable(rememberDraggableState { slide.pull(it) }, Orientation.Vertical, onDragStopped = { slide.let(it) })
                .nestedScroll(slide.scroll)
                .animateContentSize(Motion.soft(still))
                .heightIn(max = tall)
                .padding(start = 12.dp, end = 12.dp, top = if (sheet || !slide.high) 8.dp else 4.dp, bottom = if (sheet) 8.dp + foot else 12.dp),
        ) {
            // The grip says the panel moves with a finger.
            if (!slide.high) Grip()
            Row(verticalAlignment = Alignment.CenterVertically) {
                // The subtitle pages were opened from the list, so they lead back to it.
                val back = panel == ChromePanel.Look || panel == ChromePanel.Timing || panel == ChromePanel.Find
                if (back) RoundButton(Icons.back, "Back to sound and subtitles", 48.dp) { onPanel(ChromePanel.Tracks) }
                T(panel.title, Type.sheet, color = G.ink, modifier = Modifier.weight(1f).padding(start = if (back) 2.dp else 8.dp).semantics { heading() }, maxLines = 1)
                // Picks are tried by ear and eye, so a panel stays until it is told to go: every one by the same quiet cross.
                RoundButton(Icons.close, "Close", 48.dp) { onPanel(null) }
            }
            Spacer(Modifier.height(4.dp))
            AnimatedContent(panel, Modifier.weight(1f, fill = false), transitionSpec = { (fadeIn(tween(Motion.QUICK, delayMillis = 60)) togetherWith fadeOut(tween(90))) using null }, label = "page") { p ->
                PanelBody(p, state, actions, onPanel, sound, subtitles, desk, wide >= 560.dp)
            }
            if (slide.high) Grip()
        }
    }
}

@Composable
private fun Grip() = Box(Modifier.fillMaxWidth().height(8.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(36.dp, 4.dp).clip(CircleShape).background(Color(0x4DFFFFFF))) }

@Composable
private fun PanelBody(
    panel: ChromePanel, state: ChromeState, actions: ChromeActions, onPanel: (ChromePanel?) -> Unit,
    sound: List<TrackChoice>, subtitles: List<TrackChoice>, desk: PlayerDesk, wide: Boolean,
) = Column {
    val done = { onPanel(null) }
    when (panel) {
        ChromePanel.Speed -> Column(Modifier.rolls()) {
            SPEEDS.forEach { s -> ChoiceRow(speedText(s), s == state.speed, "Speed") { actions.setSpeed(s); done() } }
        }
        // Opened at the chapter that plays: a long film has thirty.
        ChromePanel.Chapters -> {
            val list = rememberLazyListState(initialFirstVisibleItemIndex = (state.chapterNow - 1).coerceAtLeast(0))
            LazyColumn(Modifier.footFades(list), state = list) {
                itemsIndexed(state.chapters) { i, c ->
                    ChoiceRow(clockText((c.start * 1000).toLong()) + "   " + c.title.ifBlank { "Chapter ${i + 1}" }, i == state.chapterNow, "Chapter") { actions.seekTo((c.start * 1000).toLong()); done() }
                }
            }
        }
        ChromePanel.Tracks -> if (wide) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f).rolls()) { SoundSide(sound, desk) }
            Column(Modifier.weight(1f).rolls()) { SubtitleSwitch(subtitles); SubtitleSide(subtitles, desk, onPanel) }
        } else Column(Modifier.rolls()) {
            // Two parts, one tap apart: on a small phone the one that stood second lay below the edge.
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                app.aurora.touch.design.Chip("Subtitles", selected = !PanelFrom.sound) { PanelFrom.sound = false }
                app.aurora.touch.design.Chip("Sound", selected = PanelFrom.sound) { PanelFrom.sound = true }
            }
            if (PanelFrom.sound) SoundSide(sound, desk) else { SubtitleSwitch(subtitles); SubtitleSide(subtitles, desk, onPanel) }
        }
        ChromePanel.Quality -> QualityPanel(desk.quality, wide, done)
        ChromePanel.Episodes -> EpisodesPanel(desk, done)
        ChromePanel.Others -> OthersPanel(desk, done)
        ChromePanel.Sleep -> SleepPanel(desk, wide, done)
        ChromePanel.Look -> LookPanel(wide)
        ChromePanel.Timing -> TimingPanel(desk)
        ChromePanel.Find -> FindPanel(desk, done)
        ChromePanel.Cast -> CastPanel(state.faces, desk, done)
        ChromePanel.Moments -> MomentsPanel(desk.places, done)
        ChromePanel.Lines -> LinesPanel(desk.places, onPanel, done)
        ChromePanel.More -> Column(Modifier.rolls()) {
            (listOf(soundTool(onPanel)) + barTools(state, actions, onPanel)).filter { it.text in PanelFrom.rest }.forEach { t -> MoreRow(t) { t.run(); if (t.text in STRAIGHT || t.text in PLACE_STRAIGHT) done() } }
        }
    }
}

/** What acts at once from behind More; the others open a page of their own in the same place. */
private val STRAIGHT = setOf("Next")

@Composable
private fun MoreRow(t: Tool, onTap: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(G.rCard)).clickable(role = Role.Button, onClick = onTap).semantics(mergeDescendants = true) { contentDescription = t.label ?: t.text }.padding(horizontal = 8.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
) {
    Icon(t.icon, null, Modifier.size(24.dp), tint = if (t.lit) G.accent else G.ink)
    T(t.text, Type.title, Modifier.weight(1f), color = G.ink, maxLines = 1)
    t.now?.let { T(it, Type.meta, color = if (t.lit) G.accent else G.inkDim, maxLines = 1) }
}

private fun canSwitch(l: List<TrackChoice>) = l.any { it.label != OFF }

/** Subtitles on or off in one step, at the head of the panel. On brings back the ones that were on last. */
@Composable
private fun SubtitleSwitch(subtitles: List<TrackChoice>) {
    if (!canSwitch(subtitles)) return
    SwitchRow("Subtitles", "Holding the subtitles button does the same.", subtitles.any { it.chosen && it.label != OFF }) { LastSubtitles.turn(subtitles, app.aurora.touch.Roaming.subtitleLanguage) }
}

@Composable
private fun SoundSide(sound: List<TrackChoice>, desk: PlayerDesk) {
    TrackList("Sound", sound)
    desk.louder?.let { on -> SwitchRow("Louder voices", "Lifts speech over music and noise.", on, desk.setLouder) }
}

@Composable
private fun SubtitleSide(subtitles: List<TrackChoice>, desk: PlayerDesk, onPanel: (ChromePanel?) -> Unit) {
    // The switch above turns them off, so the list holds languages only. With none to choose there is no switch, and the list says so.
    TrackList("Subtitles", subtitles.filter { it.label != OFF }, headed = !canSwitch(subtitles))
    Spacer(Modifier.height(6.dp))
    if (desk.canFind) LeadRow("Find subtitles", "Search for a language this file lacks.") { onPanel(ChromePanel.Find) }
    LeadRow("How subtitles look", "Size, colour and height.") { onPanel(ChromePanel.Look) }
    if (subtitles.any { it.chosen && it.label != OFF }) LeadRow("Timing", SubtitleDelay.text(desk.delayMs)) { onPanel(ChromePanel.Timing) }
}

@Composable
private fun TrackList(heading: String, choices: List<TrackChoice>, headed: Boolean = true) {
    if (headed) Head(heading, first = true)
    if (choices.isEmpty()) T("None in this file", Type.body, color = G.inkDim, modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp))
    choices.forEach { c -> ChoiceRow(c.label, c.chosen, heading, c.described) { if (!c.chosen) c.pick() } }
}

/** What plays now, in plain words and small numbers, and what it could be instead. */
class QualityDesk(
    /** "1080p" and "8 Mbps, 3.6 GB an hour". */
    val now: String, val cost: String?,
    val choices: List<app.aurora.touch.PictureQuality.Choice> = emptyList(),
    val pick: (String) -> Unit = {},
    /** The film's files, when it has more than one: a longer cut, a smaller copy. */
    val files: List<File> = emptyList(),
    /** Whether the size picked holds for every title. Null while none is picked by hand. */
    val forAll: Boolean? = null, val setForAll: (Boolean) -> Unit = {},
    /** What a pick is for: "film" or "series". */
    val what: String = "film",
) {
    class File(val name: String, val chosen: Boolean, val play: () -> Unit)
}

@Composable
internal fun QualityPanel(q: QualityDesk?, wide: Boolean, done: () -> Unit) {
    if (q == null) return
    val now: @Composable () -> Unit = {
        Column(Modifier.padding(horizontal = 8.dp).semantics(mergeDescendants = true) {}) {
            T("Playing now: ${q.now}", Type.title, color = G.ink, maxLines = 1)
            q.cost?.let { T(it, Type.caption, color = G.muted, maxLines = 1) }
        }
        Spacer(Modifier.height(8.dp))
    }
    val sizes: @Composable () -> Unit = {
        q.choices.forEach { c -> ChoiceRow(c.name, c.chosen, "Quality", small = c.under) { if (!c.chosen || c.label == "auto") q.pick(c.label); done() } }
        if (q.choices.isEmpty()) T("Your server sends this title in one size only.", Type.body, Modifier.padding(8.dp), color = G.inkDim)
    }
    val files: @Composable () -> Unit = { q.files.forEach { f -> ChoiceRow(f.name, f.chosen, "Version") { if (!f.chosen) f.play(); done() } } }
    val holds: @Composable () -> Unit = {
        if (q.choices.isNotEmpty()) {
            if (q.forAll != null) SwitchRow("Keep for all", "For every film and episode, not only this ${q.what}.", q.forAll, q.setForAll)
            else T("What you pick is kept for this ${q.what}.", Type.caption, Modifier.padding(horizontal = 8.dp, vertical = 8.dp), color = G.muted)
        }
    }
    if (wide) Column {
        now()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f).rolls()) { sizes() }
            Column(Modifier.weight(1f).rolls()) { Head("Versions on your server", first = true); files(); holds() }
        }
    } else Column(Modifier.rolls()) {
        now(); sizes()
        if (q.files.size > 1) { Head("Versions on your server"); files() }
        holds()
    }
}

/** The foot melts away while there is more below it, so a list that goes on never looks cut off. */
internal fun Modifier.footFades(of: ScrollableState): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val h = 32.dp.toPx()
    if (of.canScrollForward) drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = size.height - h, endY = size.height), topLeft = Offset(0f, size.height - h), size = Size(size.width, h), blendMode = BlendMode.DstIn)
}

/** A column that scrolls where it must, and shows when it does. */
@Composable
internal fun Modifier.rolls(): Modifier { val s = rememberScrollState(); return footFades(s).verticalScroll(s) }

@Composable
internal fun Head(text: String, first: Boolean = false) =
    T(text, Type.meta, color = G.muted, modifier = Modifier.padding(start = 8.dp, top = if (first) 8.dp else 16.dp, bottom = 8.dp).semantics { heading() })

/** A line with a tick when chosen. Read out as "Subtitles: French, chosen". [small] is a quiet number under it. */
@Composable
internal fun ChoiceRow(text: String, chosen: Boolean, group: String, described: Boolean = false, small: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(G.rCard))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .clearAndSetSemantics { contentDescription = "$group: $text" + (if (described) ", audio description" else "") + (small?.let { ", $it" } ?: ""); selected = chosen; role = Role.RadioButton; onClick { onClick(); true } }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
            if (chosen) Icon(Icons.check, null, Modifier.size(22.dp), tint = G.accent)
        }
        Column(Modifier.weight(1f, fill = false)) {
            T(text, Type.title.copy(fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal), color = if (chosen) G.ink else G.inkDim, maxLines = 1)
            small?.let { T(it, Type.caption, color = G.muted, maxLines = 1) }
        }
        // The mark the cinemas use for a track that says what happens on screen.
        if (described) T("AD", Type.caption, color = Color.Black, weight = FontWeight.Black, maxLines = 1, modifier = Modifier.clip(RoundedCornerShape(G.rSmall)).background(if (chosen) G.accent else G.inkDim).padding(horizontal = 8.dp, vertical = 1.dp))
    }
}
