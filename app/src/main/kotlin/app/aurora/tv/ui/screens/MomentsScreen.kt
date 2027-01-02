package app.aurora.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.silo.lounge.Moment
import app.aurora.silo.lounge.Moments
import app.aurora.tv.LocalGraph
import app.aurora.tv.Settings
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.OptionPanel
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.TypeLineDialog
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.player.MomentBook
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type

/** The line under the Lounge's Moments tile. */
internal fun momentsLine(s: Settings): String = MomentBook.all(s).size.let { n -> if (n == 1) "1 saved" else "$n saved" }

/** The door in the Lounge stands once something is saved: a door to an empty page helps nobody. */
internal fun momentsDoor(s: Settings): Boolean = s.moments && MomentBook.all(s).isNotEmpty()

/** True when a tab for moments belongs on [item]'s page: the switch is on and something of it was saved. */
internal fun hasMoments(s: Settings, item: Item): Boolean = s.moments && Moments.ofTitle(MomentBook.all(s), item.id).isNotEmpty()

/** Every moment of this profile, the newest first. OK plays from five seconds before. Each can be renamed and removed. */
@Composable
fun MomentsScreen() {
    val s = LocalGraph.current.settings
    val all = Moments.newest(MomentBook.all(s))
    Column(Modifier.fillMaxSize().padding(top = G.safeTop + 8.dp)) {
        Column(Modifier.padding(start = G.contentX, end = G.safeX)) {
            T("Moments", Type.display, maxLines = 1)
            Gap(h = 4.dp)
            T(if (all.isEmpty()) Moments.EMPTY else "OK plays from five seconds before. Moments are kept on this Fire TV, for this profile.", Type.body, maxLines = 2)
        }
        Gap(h = 12.dp)
        MomentList(all, whole = true, start = G.contentX)
    }
}

/** The moments of one title, on its own page: a film's, or those of every episode of a series in their order. */
@Composable
internal fun TitleMoments(item: Item) {
    val s = LocalGraph.current.settings
    MomentList(Moments.ofTitle(MomentBook.all(s), item.id), whole = false, start = G.titleX)
}

@Composable
private fun MomentList(list: List<Moment>, whole: Boolean, start: androidx.compose.ui.unit.Dp) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val s = graph.settings
    // Back from the film lands on the moment it was started from.
    var last by rememberSaveable { mutableStateOf<String?>(null) }
    val at = remember(list.isEmpty()) { list.indexOfFirst { it.id == last }.coerceAtLeast(0) }
    val here = remember { FocusRequester() }
    var wanted by remember { mutableStateOf(at) }
    var renaming by remember { mutableStateOf<Moment?>(null) }
    var removing by remember { mutableStateOf<Moment?>(null) }
    val state = rememberLazyListState((at - 2).coerceAtLeast(0))
    LazyColumn(state = state, verticalArrangement = Arrangement.spacedBy(4.dp), contentPadding = PaddingValues(start = start - 12.dp, end = G.safeX, top = 4.dp, bottom = 48.dp)) {
        itemsIndexed(list, key = { _, m -> m.id }) { i, m ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val under = if (whole) listOfNotNull(m.title, m.episode, Moments.clock(m.at)).joinToString("  ·  ") else m.line
                Focusable({ nav.go(Route.Player(PlayRequest(m.itemId, startAt = Moments.startAt(m)))) },
                    Modifier.weight(1f).then(if (i == wanted.coerceIn(0, list.lastIndex)) Modifier.focusRequester(here) else Modifier).onFocusChanged { if (it.hasFocus) { last = m.id; wanted = i } },
                    RoundedCornerShape(G.rCard), scale = 1f, ring = false, label = "${m.name}, $under. OK plays from here.") { f ->
                    Row(Modifier.fillMaxWidth().background(if (f) G.focus else G.fill(0.07f)).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(96.dp, 54.dp).clip(RoundedCornerShape(G.rCard)).background(G.fill(0.12f))) { if (m.picture != null) Art(m.picture, Modifier.fillMaxSize()) else Icon(Icons.bookmark, 20.dp, if (f) G.onFocusDim else G.inkDim, Modifier.align(Alignment.Center)) }
                        Gap(w = 16.dp)
                        Column(Modifier.weight(1f)) {
                            T(m.name, Type.label, color = if (f) G.onFocus else G.ink, maxLines = 1)
                            Gap(h = 4.dp)
                            T(under, Type.caption, color = if (f) G.onFocusDim else G.inkDim, maxLines = 1)
                        }
                    }
                }
                PillButton("Rename", onClick = { wanted = i; renaming = m })
                PillButton("Remove", Icons.close, onClick = { wanted = i; removing = m })
            }
        }
    }
    renaming?.let { m ->
        TypeLineDialog("Name this moment", listOf(listOfNotNull(m.title, m.episode, Moments.clock(m.at)).joinToString("  ·  ")), start = if (m.name == Moments.propose(m.at)) "" else m.name, hint = m.name, most = Moments.NAME_MOST) { name ->
            renaming = null
            if (name != null) { MomentBook.rename(s, m.id, name); Toast.show("Renamed") }
        }
    }
    OptionPanel(removing?.let { "Remove “${it.name}”?" }, listOf("keep" to "Keep it", "remove" to "Remove"), null, ticks = false, onPick = { pick ->
        val m = removing
        if (pick == "remove" && m != null) { MomentBook.remove(s, m.id); Toast.show("Removed") }
    }) { removing = null }
    // The row a moment was removed from is gone: the one which took its place has the focus.
    LaunchedEffect(list.size) { if (list.isNotEmpty() && removing == null && renaming == null) here.focusSoon() }
}
