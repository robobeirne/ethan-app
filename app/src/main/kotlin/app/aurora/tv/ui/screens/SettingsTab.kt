package app.aurora.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
 * Settings in three columns of type on the sky: a search and eight groups on the left, the chosen
 * group's most used settings in the middle, with doors to the full pages under them, and what the
 * setting in focus is for on the right. Moving down the left shows each
 * group; Right or OK moves into it, and Back returns to its name.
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

    val listW = 224.dp
    val paneX = G.contentX + listW + 24.dp
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.padding(start = G.contentX, top = G.safeTop + 8.dp).width(listW).fillMaxHeight().onPreviewKeyEvent { e ->
                // Right goes to the page's first setting, wherever on the list you are.
                if (e.key == Key.DirectionRight) { if (e.type == KeyEventType.KeyDown) enter(); true } else false
            },
        ) {
            app.aurora.tv.ui.components.FitLine("Settings", Type.page, listOf(40.sp, 28.sp))
            Gap(h = 2.dp)
            T(graph.store.profile?.name?.let { "For $it" } ?: "For this profile", Type.meta)
            Gap(h = 16.dp)
            NavRow("Find a setting", Icons.search, false, null, find, onFocus = {}) { nav.go(Route.SettingsPage(FIND_SETTING)) }
            Gap(h = 8.dp)
            hubs.forEach { h ->
                NavRow(h.title, h.icon, h.id == selected, if (h.id == "about" && pending) "Update" else null, names.getValue(h.id), onFocus = { selected = h.id }) { selected = h.id; enter() }
            }
        }
        fun back() { runCatching { names.getValue(shown).requestFocus() } }
        // Left from a setting returns to the group's name, never to a neighbour that would switch pages.
        Box(Modifier.fillMaxSize().onPreviewKeyEvent { e ->
            if (e.key == Key.DirectionLeft && FocusTrail.panels == 0) { if (e.type == KeyEventType.KeyDown) back(); true } else false
        }) {
            key(shown) { SettingsPageContent(shown, start = paneX, width = 912.dp - paneX, full = false, first = first, onBack = ::back) }
        }
    }
}

/** A group's name on the left: type on the sky, filled while focused, with a short mark beside the one on show. */
@Composable
private fun NavRow(title: String, icon: ImageVector, on: Boolean, note: String?, fr: FocusRequester, onFocus: () -> Unit, onClick: () -> Unit) {
    Focusable(onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(G.rCard), scale = 1f, ring = false, focusRequester = fr,
        onFocus = { if (it) onFocus() }, label = title + (note?.let { ", $it" } ?: "") + if (on) ", shown" else "") { f ->
        val c = if (f) G.onFocus else if (on) G.ink else G.inkDim
        Row(Modifier.fillMaxWidth().height(40.dp).background(if (f) G.focus else Color.Transparent).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, 20.dp, if (on && !f) G.accent else c)
            Gap(w = 12.dp)
            T(title, Type.label, color = c, maxLines = 1, modifier = Modifier.weight(1f))
            if (note != null) T(note, Type.caption, color = if (f) G.onFocus else G.accent)
        }
    }
}

/** What the setting in focus is for, shown in its own place beside the list. */
class RowHelp(val title: String, val text: String, val hint: String? = null, val from: String? = null)

/** Where a page of settings keeps the help of the row in focus. With none, a row carries its help itself. */
val LocalRowHelp = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.runtime.MutableState<RowHelp?>?> { null }

/** The fixed place for help, right of the list: the setting's name, what it does, and what OK does to it. */
@Composable
fun HelpPane(modifier: Modifier = Modifier) {
    val h = LocalRowHelp.current?.value ?: return
    Column(modifier) {
        if (h.from != null) { T(h.from, Type.caption, color = G.accent); Gap(h = 4.dp) }
        // The row in focus has said its name already: a screen reader hears it once.
        T(h.title, Type.title, Modifier.clearAndSetSemantics {}, maxLines = 3)
        if (h.text.isNotBlank()) { Gap(h = 8.dp); T(h.text, Type.body, maxLines = 14) }
        if (h.hint != null) { Gap(h = 12.dp); T(h.hint, Type.caption) }
    }
}

/** A row of settings is this tall, always: nothing on the page moves as focus does. */
private val ROW_H = 48.dp

/**
 * One setting: its name, and its value on the right. The lines are type on the page's own ground, and
 * the one in focus is filled. What it is for shows in [HelpPane], or under the name on a page with no
 * such place. A value that OK [flips] draws a switch beside it. An [off] row is greyed: its server is not answering.
 */
@Composable
fun SettingRow(title: String, help: String, value: String, door: Boolean = false, off: Boolean = false, hint: String? = null, from: String? = null, flips: Boolean = false, onClick: () -> Unit) {
    val pane = LocalRowHelp.current
    val inside = pane == null && help.isNotBlank()
    Focusable(onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(G.rCard), scale = 1f, ring = false, label = listOf(title, value, if (inside) help else "", if (off) "not available now" else "").filter { it.isNotBlank() }.joinToString(", ")) { f ->
        if (f && pane != null) androidx.compose.runtime.LaunchedEffect(title, help, hint, from) { pane.value = RowHelp(title, help, hint, from) }
        Row(Modifier.fillMaxWidth().height(if (inside) 56.dp else ROW_H).background(if (f) G.focus else Color.Transparent).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T(title, Type.label, color = if (f) G.onFocus else if (off) G.muted else G.ink, maxLines = 1)
                if (inside) T(help, Type.caption, color = if (f) G.onFocusDim else G.muted, maxLines = 1)
            }
            Gap(w = 16.dp)
            val on = value == "On"
            // What is switched off reads fainter, so a page of settings shows at a glance what is on.
            if (value.isNotBlank()) T(value, Type.label, Modifier.widthIn(max = 180.dp), color = if (f) G.onFocus else if (off || value == "Off") G.muted else G.inkDim, maxLines = 1)
            if (flips && (on || value == "Off")) { Gap(w = 12.dp); Switch(on, f) }
            if (door) { Gap(w = 8.dp); Icon(Icons.chevronRight, 16.dp, if (f) G.onFocus else G.muted) }
        }
    }
}

/** A switch as small as a letter: the knob slides, the track lights. */
@Composable
private fun Switch(on: Boolean, focused: Boolean) {
    val at by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, app.aurora.tv.ui.theme.Motion.brisk(), label = "switch")
    val track = if (focused) G.onFocus.copy(alpha = if (on) 0.9f else 0.28f) else if (on) G.accent else G.fill(0.24f)
    val knob = if (focused) (if (on) G.focus else G.onFocus) else if (on) G.onAccent else G.muted
    androidx.compose.foundation.Canvas(Modifier.size(32.dp, 18.dp)) {
        drawRoundRect(track, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2))
        val r = size.height / 2 - 3.dp.toPx()
        drawCircle(knob, r, androidx.compose.ui.geometry.Offset(size.height / 2 + (size.width - size.height) * at, size.height / 2))
    }
}
