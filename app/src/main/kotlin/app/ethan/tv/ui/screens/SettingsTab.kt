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
import kotlinx.coroutines.launch
import app.ethan.tv.ui.nav.LocalNav
import app.ethan.tv.ui.nav.Route
import app.ethan.tv.ui.theme.G
import app.ethan.tv.ui.theme.Motion
import app.ethan.tv.ui.theme.T
import app.ethan.tv.ui.theme.Type

/**
 * Settings, grouped as Silo's web app groups them: Playback, Appearance, Home &
 * Discovery, Connections and Account. Each line opens a page. Updates and the
 * app's own details sit at the end.
 */
@Composable
fun SettingsTab() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    var update by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = G.contentX, top = G.safeTop + 6.dp)) {
            T("Settings", Type.headline)
            Gap(h = 4.dp)
            T("For ${graph.store.profile?.name ?: "this profile"}. Changes apply at once, and Silo keeps the ones it shares with the web app.", Type.meta)
            Gap(h = 14.dp)
            LazyColumn(Modifier.width(640.dp), verticalArrangement = Arrangement.spacedBy(4.dp), contentPadding = PaddingValues(bottom = 80.dp)) {
                PendingUpdate.offer?.let { o ->
                    item { SettingRow("Update ready: Ethan Aura ${o.release.version.removePrefix("v")}", "Press OK to see what's new and install it.", "Install") { update = true } }
                }
                SettingsSection.entries.forEach { sec ->
                    item(key = "head:${sec.name}") { Column { Gap(h = 10.dp); T(sec.title, Type.title); Gap(h = 2.dp) } }
                    SettingsPages.all.filter { it.section == sec }.forEach { p ->
                        item(key = p.id) { SettingRow(p.title, p.blurb, "") { nav.go(Route.SettingsPage(p.id)) } }
                    }
                }
                item(key = "app") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Gap(h = 10.dp); T("Ethan Aura", Type.title); Gap(h = 2.dp)
                        SettingRow("Check for updates", "Installs the newest Ethan Aura from GitHub. Sign-in and settings stay.", "Version ${app.ethan.tv.BuildConfig.VERSION_NAME}") { update = true }
                        SettingRow("Switch profile", "Choose who's watching.", "") { nav.go(Route.Profiles) }
                    }
                }
            }
        }
        if (update) UpdatePanel(PendingUpdate.offer) { update = false }
    }
}

@Composable
fun SettingRow(title: String, help: String, value: String, onClick: () -> Unit) {
    Focusable(onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp), scale = 1f, ring = false) { f ->
        Row(Modifier.fillMaxWidth().background(if (f) G.focus else Color(0x0DF5F5F2)).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T(title, Type.label, color = if (f) Color.Black else G.ink)
                if (help.isNotBlank()) T(help, Type.caption, color = if (f) Color(0xFF4A4A4A) else G.muted, maxLines = 3)
            }
            Gap(w = 16.dp)
            T(value, Type.label, color = if (f) Color.Black else G.inkDim)
        }
    }
}
