package app.aurora.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
 * Settings in two panes: a search and eight groups on the left, the chosen group's most used
 * settings on the right, with doors to the full pages under them. Moving down the left shows each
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

    val listW = 260.dp
    val paneX = G.contentX + listW + 40.dp
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.padding(start = G.contentX, top = G.safeTop + 8.dp).width(listW).fillMaxHeight().onPreviewKeyEvent { e ->
                // Right goes to the page's first setting, wherever on the list you are.
                if (e.key == Key.DirectionRight) { if (e.type == KeyEventType.KeyDown) enter(); true } else false
            },
        ) {
            T("Settings", Type.page)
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
            key(shown) { SettingsPageContent(shown, start = paneX, width = 900.dp - paneX, full = false, first = first, onBack = ::back) }
        }
    }
}

/** A group's name on the left: white when focused, marked when it's the one on show. */
@Composable
private fun NavRow(title: String, icon: ImageVector, on: Boolean, note: String?, fr: FocusRequester, onFocus: () -> Unit, onClick: () -> Unit) {
    Focusable(onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(G.rCard), scale = 1f, ring = false, focusRequester = fr,
        onFocus = { if (it) onFocus() }) { f ->
        val c = if (f) G.onFocus else if (on) G.ink else G.inkDim
        Row(Modifier.fillMaxWidth().height(40.dp).background(if (f) G.focus else if (on) G.fill(0.10f) else Color.Transparent).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, 20.dp, c)
            Gap(w = 12.dp)
            T(title, Type.label, color = c, maxLines = 1, modifier = Modifier.weight(1f))
            if (note != null) T(note, Type.caption, color = if (f) G.onFocus else G.accent)
        }
    }
}

/** One setting: its name, its value on the right, and a line of help. [helpOnFocus] keeps the help out of sight until the row is focused. */
@Composable
fun SettingRow(title: String, help: String, value: String, helpOnFocus: Boolean = false, door: Boolean = false, onClick: () -> Unit) {
    Focusable(onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(G.rCard), scale = 1f, ring = false) { f ->
        Row(Modifier.fillMaxWidth().background(if (f) G.focus else G.fill(0.05f)).heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T(title, Type.label, color = if (f) G.onFocus else G.ink)
                if (help.isNotBlank() && (f || !helpOnFocus)) T(help, Type.caption, color = if (f) G.onFocusDim else G.muted, maxLines = 3)
            }
            Gap(w = 16.dp)
            // What is switched off reads fainter, so a page of settings shows at a glance what is on.
            if (value.isNotBlank()) T(value, Type.label, color = if (f) G.onFocus else if (value == "Off") G.muted else G.ink)
            if (door) Icon(Icons.chevronRight, 16.dp, if (f) G.onFocus else G.muted)
        }
    }
}
