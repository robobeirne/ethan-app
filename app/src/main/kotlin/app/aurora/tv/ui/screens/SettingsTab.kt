package app.aurora.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.unit.sp
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.FocusTrail
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Settings in two panes, as Silo's web app lays them out: the sections and their pages on
 * the left, the chosen page's settings on the right. Moving down the left shows each page;
 * Right or OK moves into it, and Back returns to its name.
 */
@Composable
fun SettingsTab() {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val pending = PendingUpdate.offer != null
    var selected by rememberSaveable { mutableStateOf(if (pending) "app" else SettingsPages.all.first().id) }
    // The page on the right follows the left after a short pause, so running down the list doesn't load every page.
    var shown by rememberSaveable { mutableStateOf(selected) }
    LaunchedEffect(selected) { if (shown != selected) { delay(220); shown = selected } }
    val names = remember { SettingsPages.all.associate { it.id to FocusRequester() } }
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

    val listW = 250.dp
    val paneX = G.contentX + listW + 36.dp
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = G.contentX, top = G.safeTop + 6.dp).width(listW).fillMaxHeight()) {
            T("Settings", Type.page)
            Gap(h = 2.dp)
            T(graph.store.profile?.name?.let { "For $it" } ?: "For this profile", Type.meta)
            Gap(h = 12.dp)
            // The list wraps: Up on the first name lands on the last, where the update check lives, and Down
            // on the last returns to the first. On a Fire TV Cube the check was 27 presses from Home.
            val order = remember { SettingsSection.entries.flatMap { sec -> SettingsPages.all.filter { it.section == sec }.map { it.id } } }
            val listState = androidx.compose.foundation.lazy.rememberLazyListState()
            fun wrapTo(id: String, top: Boolean) = scope.launch {
                selected = id
                listState.scrollToItem(if (top) 0 else (listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0))
                repeat(10) { if (runCatching { names.getValue(id).requestFocus() }.getOrDefault(false)) return@launch; delay(40) }
            }
            LazyColumn(
                Modifier.fillMaxWidth().onPreviewKeyEvent { e ->
                    when {
                        // Right goes to the page's first setting, wherever on the list you are.
                        e.key == Key.DirectionRight && e.type == KeyEventType.KeyDown -> { enter(); true }
                        e.key == Key.DirectionUp && selected == order.first() && order.size > 1 -> { if (e.type == KeyEventType.KeyDown) wrapTo(order.last(), top = false); true }
                        e.key == Key.DirectionDown && selected == order.last() && order.size > 1 -> { if (e.type == KeyEventType.KeyDown) wrapTo(order.first(), top = true); true }
                        else -> false
                    }
                },
                state = listState,
                contentPadding = PaddingValues(bottom = 80.dp),
            ) {
                SettingsSection.entries.forEach { sec ->
                    item(key = "head:${sec.name}") {
                        Column { Gap(h = 12.dp); T(sec.title.uppercase(), Type.caption.copy(letterSpacing = 1.2.sp), color = G.muted); Gap(h = 4.dp) }
                    }
                    SettingsPages.all.filter { it.section == sec }.forEach { p ->
                        item(key = p.id) {
                            val note = if (p.id == "app" && pending) "Update" else null
                            NavRow(p.title, p.id == selected, note, names.getValue(p.id), onFocus = { selected = p.id }) { selected = p.id; enter() }
                        }
                    }
                }
            }
        }
        // A faint line between the two panes.
        Box(Modifier.padding(start = paneX - 18.dp, top = G.safeTop + 70.dp, bottom = 40.dp).width(1.dp).fillMaxHeight().background(Color(0x1FFFFFFF)))
        fun back() { runCatching { names.getValue(shown).requestFocus() } }
        // Left from a setting returns to the page's name, never to a neighbour that would switch pages.
        Box(Modifier.fillMaxSize().onPreviewKeyEvent { e ->
            if (e.key == Key.DirectionLeft && FocusTrail.panels == 0) { if (e.type == KeyEventType.KeyDown) back(); true } else false
        }) {
            key(shown) { SettingsPageContent(shown, start = paneX, width = 900.dp - paneX, full = false, first = first, onBack = ::back) }
        }
    }
}

/** A page's name on the left: white when focused, marked when it's the page on show. */
@Composable
private fun NavRow(title: String, on: Boolean, note: String?, fr: FocusRequester, onFocus: () -> Unit, onClick: () -> Unit) {
    Focusable(onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp), scale = 1f, ring = false, focusRequester = fr,
        onFocus = { if (it) onFocus() }) { f ->
        Row(Modifier.fillMaxWidth().height(34.dp).background(if (f) G.focus else if (on) Color(0x1AF5F5F2) else Color.Transparent).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            T(title, Type.label, color = if (f) Color.Black else if (on) G.ink else G.inkDim, maxLines = 1, modifier = Modifier.weight(1f))
            if (note != null) T(note, Type.caption, color = if (f) Color.Black else G.accent)
        }
    }
}

/** One setting: its name, its value on the right, and a line of help. [helpOnFocus] keeps the help out of sight until the row is focused. */
@Composable
fun SettingRow(title: String, help: String, value: String, helpOnFocus: Boolean = false, onClick: () -> Unit) {
    Focusable(onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp), scale = 1f, ring = false) { f ->
        Row(Modifier.fillMaxWidth().background(if (f) G.focus else Color(0x0DF5F5F2)).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T(title, Type.label, color = if (f) Color.Black else G.ink)
                if (help.isNotBlank() && (f || !helpOnFocus)) T(help, Type.caption, color = if (f) Color(0xFF4A4A4A) else G.muted, maxLines = 3)
            }
            Gap(w = 16.dp)
            // What is switched off reads fainter, so a page of settings shows at a glance what is on.
            T(value, Type.label, color = if (f) Color.Black else if (value == "Off") G.muted else G.ink)
        }
    }
}
