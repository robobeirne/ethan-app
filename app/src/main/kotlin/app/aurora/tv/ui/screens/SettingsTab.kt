package app.aurora.tv.ui.screens

import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.focusable
import app.aurora.tv.ui.components.focusSoon
import androidx.compose.ui.unit.dp
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.FocusTrail
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import androidx.compose.ui.graphics.vector.ImageVector
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Settings in three columns of type on a quiet sky: a search and eight groups on the left, all of the
 * chosen group's settings in the middle, and what the setting in focus is for on the right. The page
 * opens on the group left last. Moving down the left shows each group; Right or OK moves into it, and
 * Back returns to its name. Back from a page a setting opened lands on that setting.
 */
@Composable
fun SettingsTab() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val pending = PendingUpdate.offer != null
    val hubs = SettingsPages.hubs
    var selected by rememberSaveable { mutableStateOf(if (pending) "about" else hubs.first().id) }
    // The page on the right follows the left after a short pause, so running down the list doesn't load every page.
    var shown by rememberSaveable { mutableStateOf(selected) }
    LaunchedEffect(selected) { if (shown != selected) { delay(220); shown = selected } }
    val names = remember { hubs.associate { it.id to FocusRequester() } }
    val find = remember { FocusRequester() }
    val first = remember { FocusRequester() }
    /** The setting the remote stands on, while it is in the page and not on the groups. */
    val spot = rememberSaveable { mutableStateOf<String?>(null) }

    /** Into the page: its first row, once it has drawn. */
    fun enter() = scope.launch {
        shown = selected
        // One frame first: until then the old page's first row still holds the requester.
        delay(100)
        repeat(25) {
            if (runCatching { first.requestFocus() }.getOrDefault(false)) return@launch
            delay(80)
        }
    }

    // Largest text needs more room for the groups' names; every other size keeps to 212.
    val listW = if (app.aurora.tv.ui.theme.TextSize.now == app.aurora.tv.ui.theme.TextSize.Largest) 260.dp else 212.dp
    // The bar of the group in focus hangs left of the margin, so its words and the page's name stand on it.
    val listX = G.contentX - 12.dp
    val paneX = listX + listW + 24.dp
    Box(Modifier.fillMaxSize().calm()) {
        Column(
            Modifier.padding(start = listX, top = G.safeTop + 8.dp).width(listW).fillMaxHeight().onPreviewKeyEvent { e ->
                // Right goes to the page's first setting, wherever on the list you are.
                if (e.key == Key.DirectionRight) { if (e.type == KeyEventType.KeyDown) enter(); true } else false
            },
        ) {
            val whose = graph.store.profile?.name?.let { "For $it" }
            // Whose settings these are stands under the page's name in every look, and the name keeps one line with the group's beside it.
            Box {
                SettingsHeading("Settings", "", Type.page, Modifier.padding(start = 12.dp))
                if (whose != null) T(whose, Type.caption, Modifier.align(Alignment.BottomStart).offset(y = 12.dp).padding(start = 12.dp), maxLines = 1)
            }
            Gap(h = 24.dp)
            Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp)) {
                NavRow("Find a setting", Icons.search, false, null, find, onFocus = { spot.value = null }) { nav.go(Route.SettingsPage(FIND_SETTING)) }
                hubs.forEach { h ->
                    NavRow(h.title, h.icon, h.id == selected, if (h.id == "about" && pending) "Update" else null, names.getValue(h.id), onFocus = { selected = h.id; spot.value = null }) { selected = h.id; enter() }
                }
            }
        }
        fun back() { runCatching { names.getValue(shown).requestFocus() } }
        // Left from a setting returns to the group's name, never to a neighbour that would switch pages.
        Box(Modifier.fillMaxSize().onPreviewKeyEvent { e ->
            if (e.key == Key.DirectionLeft && FocusTrail.panels == 0) { if (e.type == KeyEventType.KeyDown) back(); true } else false
        }) {
            key(shown) { SettingsPageContent(shown, start = paneX, width = 912.dp - paneX, full = false, first = first, onBack = ::back, spot = spot) }
        }
    }
    // The remote starts on the group in sight, one press from its settings, and not on the search above it.
    LaunchedEffect(Unit) { if (spot.value == null) names.getValue(selected).focusSoon() }
}

/** A group's name on the left: type on the sky, filled while focused, with a short mark beside the one on show. */
@Composable
private fun NavRow(title: String, icon: ImageVector, on: Boolean, note: String?, fr: FocusRequester, onFocus: () -> Unit, onClick: () -> Unit) {
    Focusable(onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(G.rCard), scale = 1f, ring = false, focusRequester = fr,
        onFocus = { if (it) onFocus() }, label = title + (note?.let { ", $it" } ?: "") + if (on) ", shown" else "") { f ->
        val c = if (f) G.onFocus else if (on) G.ink else G.inkDim
        Row(Modifier.fillMaxWidth().height(36.dp).background(if (f) G.focus else Color.Transparent).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, 20.dp, if (on && !f) G.accent else c)
            Gap(w = 12.dp)
            T(title, Type.label, color = c, maxLines = 1, modifier = Modifier.weight(1f))
            if (note != null) T(note, Type.caption, color = if (f) G.onFocus else G.accent)
        }
    }
}

/** The look's scene stays a hint behind a page of small type: the ground comes up over it, from the foot to just under the top. */
internal fun Modifier.calm(): Modifier = if (app.aurora.tv.ui.theme.Look.now.scene == app.aurora.silo.look.Scene.Horizon && !app.aurora.tv.ui.theme.Look.now.strong)
    // Neon keeps its sun in the corner no words reach: there the ground lets it through.
    background(androidx.compose.ui.graphics.Brush.horizontalGradient(0f to G.ground.copy(alpha = 0.66f), 0.60f to G.ground.copy(alpha = 0.60f), 0.80f to Color.Transparent))
else background(androidx.compose.ui.graphics.Brush.verticalGradient(0f to G.ground.copy(alpha = if (app.aurora.tv.ui.theme.Look.now.strong) 0.92f else 0.08f), 0.34f to G.ground.copy(alpha = if (app.aurora.tv.ui.theme.Look.now.strong) 0.96f else 0.66f), 1f to G.ground.copy(alpha = if (app.aurora.tv.ui.theme.Look.now.strong) 0.96f else 0.92f)))

/** What the setting in focus is for, shown in its own place beside the list. */
class RowHelp(val title: String, val text: String, val hint: String? = null, val from: String? = null, val picture: Pictured? = null)

/** Where a page of settings keeps the help of the row in focus. With none, a row carries its help itself. */
val LocalRowHelp = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.runtime.MutableState<RowHelp?>?> { null }

/** The fixed place for help, right of the list: the setting's name, what it does, and what OK does to it. */
@Composable
fun HelpPane(modifier: Modifier = Modifier, rest: RowHelp? = null) {
    val h = rest ?: LocalRowHelp.current?.value
    // The place is kept while it is empty: the list beside it never changes its width.
    if (h == null) { androidx.compose.foundation.layout.Spacer(modifier); return }
    Column(modifier) {
        val drawn = h.picture?.takeIf { hasPicture(it.key) } ?: rest?.let { r -> hubPicture(SettingsPages.hubs.firstOrNull { it.blurb == r.title }?.id) }
        if (drawn != null) { SettingPicture(drawn); Gap(h = 16.dp) }
        if (h.from != null) { T(h.from, Type.caption, color = G.accent); Gap(h = 4.dp) }
        // The row in focus has said its name already: a screen reader hears it once.
        T(h.title, Type.title, Modifier.clearAndSetSemantics {}, maxLines = 3)
        if (h.text.isNotBlank()) { Gap(h = 8.dp); T(h.text, Type.body, maxLines = 14) }
        if (h.hint != null) { Gap(h = 12.dp); T(h.hint, Type.caption) }
    }
}

/** A row of settings is this tall, always: nothing on the page moves as focus does. */
private val ROW_H = 40.dp

/**
 * One setting: its name, and its value on the right. The lines are type on the page's own ground, and
 * the one in focus is filled. What it is for shows in [HelpPane], or under the name on a page with no
 * such place. A value that OK [flips] draws a switch beside it. An [off] row is greyed: its server is not answering.
 */
@Composable
fun SettingRow(title: String, help: String, value: String, door: Boolean = false, off: Boolean = false, hint: String? = null, from: String? = null, flips: Boolean = false, focusRequester: FocusRequester? = null,
    /** A place in a list, in a column of its own, so every name starts on one line. */
    place: Int? = null,
    /** Drawn as a tick, or nothing, where a word would say the same on every row. [value] is still spoken. */
    ticked: Boolean? = null,
    /** What it does, as a small picture over its help. */
    picture: Pictured? = null,
    /** A lock beside the name: this one asks for a PIN. */
    locked: Boolean = false,
    onClick: () -> Unit) {
    val pane = LocalRowHelp.current
    val inside = pane == null && help.isNotBlank()
    Focusable(onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(G.rCard), scale = 1f, ring = false, focusRequester = focusRequester, label = listOf(title, value, if (inside) help else "", if (locked) "asks for a PIN" else "", if (off) "not available now" else "").filter { it.isNotBlank() }.joinToString(", ")) { f ->
        if (f && pane != null) androidx.compose.runtime.LaunchedEffect(title, help, hint, from, value) { pane.value = RowHelp(title, help, hint, from, picture) }
        // Larger letters take a second line where a name and its value don't fit on one.
        val grown = app.aurora.tv.ui.theme.TextSize.now != app.aurora.tv.ui.theme.TextSize.Normal
        val tall = if (inside) 56.dp else ROW_H
        Row(Modifier.fillMaxWidth().then(if (grown) Modifier.heightIn(min = tall) else Modifier.height(tall)).background(if (f) G.focus else Color.Transparent).padding(horizontal = 16.dp, vertical = if (grown) 4.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
            if (place != null) { T("$place", Type.label.copy(textAlign = androidx.compose.ui.text.style.TextAlign.End), Modifier.width(24.dp), color = if (f) G.onFocusDim else G.muted, maxLines = 1); Gap(w = 16.dp) }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T(title, Type.label, Modifier.weight(1f, fill = false), color = if (f) G.onFocus else if (off || ticked == false) G.muted else G.ink, maxLines = app.aurora.tv.ui.theme.TextSize.shortLines)
                    if (locked) { Gap(w = 8.dp); Icon(Icons.lock, 14.dp, if (f) G.onFocusDim else G.muted) }
                }
                if (inside) T(help, Type.caption, color = if (f) G.onFocusDim else G.muted, maxLines = 1)
            }
            Gap(w = 16.dp)
            val on = value == "On"
            // What is switched off reads fainter, so a page of settings shows at a glance what is on.
            if (ticked == true) Icon(Icons.check, 18.dp, if (f) G.onFocus else G.accent)
            else if (value.isNotBlank()) T(value, Type.label, Modifier.widthIn(max = 180.dp), color = if (f) G.onFocus else if (off || value == "Off") G.muted else G.inkDim, maxLines = 1)
            if (flips && (on || value == "Off")) { Gap(w = 12.dp); Switch(on, f) }
            if (door) { Gap(w = 8.dp); Icon(Icons.chevronRight, 16.dp, if (f) G.onFocus else G.muted) }
        }
    }
}

/** Words that are no setting: a name, what it says, and a value at the right. Nothing lights up and the remote passes by. */
@Composable
internal fun FactLine(title: String, help: String, value: String) = Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).semantics(mergeDescendants = true) {}) {
    Column(Modifier.weight(1f)) {
        T(title, Type.label, color = G.inkDim, maxLines = 1)
        if (help.isNotBlank()) T(help, Type.caption, maxLines = 4)
    }
    if (value.isNotBlank()) { Gap(w = 16.dp); T(value, Type.label, Modifier.widthIn(max = 200.dp), color = G.inkDim, maxLines = 1) }
}

/** A figure to stand on and read about: a quiet fill in focus, never the white of a button, because OK has nothing to do. */
@Composable
internal fun FactRow(title: String, help: String, value: String) {
    val pane = LocalRowHelp.current
    var on by remember { mutableStateOf(false) }
    if (on && pane != null) LaunchedEffect(title, help) { pane.value = RowHelp(title, help, picture = keyPicture(title)) }
    Row(Modifier.fillMaxWidth().height(ROW_H).onFocusChanged { on = it.isFocused }.focusable().semantics(mergeDescendants = true) {}
        .background(if (on) G.fill(0.14f) else Color.Transparent, RoundedCornerShape(G.rCard)).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        T(title, Type.label, Modifier.weight(1f), color = if (on) G.ink else G.inkDim, maxLines = 1)
        if (value.isNotBlank()) { Gap(w = 16.dp); T(value, Type.label, color = if (on) G.ink else G.inkDim, maxLines = 1) }
    }
}

/** A switch as small as a letter: the knob slides, the track lights. */
@Composable
private fun Switch(on: Boolean, focused: Boolean) {
    val at by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, app.aurora.tv.ui.theme.Motion.brisk(), label = "switch")
    val track = if (focused) G.onFocus.copy(alpha = if (on) 0.9f else 0.28f) else if (on) G.accent else G.fill(0.24f)
    val knob = if (focused) (if (on) G.focus else G.onFocus) else if (on) G.onAccent else G.muted
    androidx.compose.foundation.Canvas(Modifier.size(32.dp, 18.dp)) {
        // A look with square buttons has square switches.
        val square = app.aurora.tv.ui.theme.Look.now.control?.dp?.toPx()
        drawRoundRect(track, cornerRadius = androidx.compose.ui.geometry.CornerRadius(square ?: (size.height / 2)))
        val r = size.height / 2 - 3.dp.toPx()
        val mid = androidx.compose.ui.geometry.Offset(size.height / 2 + (size.width - size.height) * at, size.height / 2)
        if (square == null) drawCircle(knob, r, mid)
        else drawRoundRect(knob, mid - androidx.compose.ui.geometry.Offset(r, r), androidx.compose.ui.geometry.Size(2 * r, 2 * r), androidx.compose.ui.geometry.CornerRadius(square / 2))
    }
}
