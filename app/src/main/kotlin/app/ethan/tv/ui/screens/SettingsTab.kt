package app.ethan.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.ethan.tv.LocalGraph
import app.ethan.tv.ui.components.Focusable
import app.ethan.tv.ui.components.Gap
import app.ethan.tv.ui.components.OptionPanel
import app.ethan.tv.ui.nav.LocalNav
import app.ethan.tv.ui.nav.Route
import app.ethan.tv.ui.theme.G
import app.ethan.tv.ui.theme.T
import app.ethan.tv.ui.theme.Type

private class Choice(val key: String, val title: String, val help: String, val options: List<Pair<String, String>>, val current: String, val set: (String) -> Unit)

/**
 * Viewing settings for this profile. Each line fixes a habit of big streaming
 * apps that people can't switch off there.
 */
@Composable
fun SettingsTab() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val s = graph.settings
    var open by remember { mutableStateOf<Choice?>(null) }
    val onOff = listOf("on" to "On", "off" to "Off")
    fun b(v: Boolean) = if (v) "on" else "off"
    val choices = listOf(
        Choice("spoil", "Hide spoilers in episode lists", "Blurs stills and hides descriptions of episodes after the one you're on.", onOff, b(s.spoilerSafe)) { s.spoilerSafe = it == "on" },
        Choice("hide", "Hide watched titles in rows", "Finished films and series drop out of Home and genre rows. Continue Watching stays.", onOff, b(s.hideWatched)) { s.hideWatched = it == "on" },
        Choice("scores", "Show critic and audience scores", "IMDb, Rotten Tomatoes and Metacritic on the billboard and title pages, when Silo has them.", onOff, b(s.showScores)) { s.showScores = it == "on" },
        Choice("ok", "OK on a title", "Open its page to check scores and languages first, or start it at once. The Play key always plays.",
            listOf("details" to "Open the title page", "play" to "Play at once"), s.okAction) { s.okAction = it },
        Choice("next", "Next episode countdown", "How long before the next episode starts. Off never starts one by itself.",
            listOf("5" to "5 seconds", "10" to "10 seconds", "20" to "20 seconds", "0" to "Off"), s.nextCountdown.toString()) { s.nextCountdown = it.toInt() },
        Choice("credits", "Keep credits full screen", "Credits keep playing at full size, with Next Episode in the corner. For post-credit scenes and the music.", onOff, b(s.keepCredits)) { s.keepCredits = it == "on" },
        Choice("still", "Ask \"Still watching?\"", "After this long with no button pressed. Saves the server work if you fall asleep.",
            listOf("2" to "After 2 hours", "4" to "After 4 hours", "8" to "After 8 hours", "0" to "Never"), s.stillWatchingHours.toString()) { s.stillWatchingHours = it.toInt() },
        Choice("intro", "Skip intros", "Ask shows a Skip Intro button. Always skips by itself.", listOf("ask" to "Ask", "auto" to "Always"), s.skipIntro) { s.skipIntro = it },
        Choice("recap", "Skip recaps", "Ask shows a Skip Recap button. Always skips by itself.", listOf("ask" to "Ask", "auto" to "Always"), s.skipRecap) { s.skipRecap = it },
    )
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = G.contentX, top = G.safeTop + 6.dp)) {
            T("Settings", Type.headline)
            Gap(h = 4.dp)
            T("For ${graph.store.profile?.name ?: "this profile"}. Changes apply at once.", Type.meta)
            Gap(h = 14.dp)
            LazyColumn(Modifier.width(640.dp), verticalArrangement = Arrangement.spacedBy(4.dp), contentPadding = PaddingValues(bottom = 80.dp)) {
                items(choices.size) { i ->
                    val c = choices[i]
                    val shown = c.options.firstOrNull { it.first == c.current }?.second ?: c.current
                    SettingRow(c.title, c.help, shown) { open = c }
                }
                item {
                    Gap(h = 12.dp)
                    SettingRow("Switch profile", "Choose who's watching.", "") { nav.go(Route.Profiles) }
                    SettingRow(if (graph.demo) "Leave the demo library" else "Server", if (graph.demo) "Connect to your own Silo server." else graph.store.server.orEmpty(), "") {
                        if (graph.demo) { graph.enterDemo(false); nav.reset(Route.Connect) }
                    }
                }
            }
        }
        val o = open
        OptionPanel(o?.title, o?.options.orEmpty(), o?.current, onPick = { v -> o?.set?.invoke(v) }) { open = null }
    }
}

@Composable
private fun SettingRow(title: String, help: String, value: String, onClick: () -> Unit) {
    Focusable(onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp), scale = 1f, ring = false) { f ->
        Row(Modifier.fillMaxWidth().background(if (f) G.focus else Color(0x0DF5F5F2)).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T(title, Type.label, color = if (f) Color.Black else G.ink)
                T(help, Type.caption, color = if (f) Color(0xFF4A4A4A) else G.muted, maxLines = 2)
            }
            Gap(w = 16.dp)
            T(value, Type.label, color = if (f) Color.Black else G.inkDim)
        }
    }
}
