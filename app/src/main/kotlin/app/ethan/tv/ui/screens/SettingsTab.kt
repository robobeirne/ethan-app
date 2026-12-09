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
    val context = androidx.compose.ui.platform.LocalContext.current
    var open by remember { mutableStateOf<Choice?>(null) }
    var update by remember { mutableStateOf(false) }
    var about by remember { mutableStateOf(false) }
    var server by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // Alert switches live on Silo, per profile: read them when the server keeps an inbox.
    var alerts by remember { mutableStateOf<app.ethan.silo.NotificationPrefs?>(null) }
    androidx.compose.runtime.LaunchedEffect(graph.features.notifications) {
        if (graph.features.notifications) alerts = runCatching { graph.catalog.notificationPrefs() }.getOrNull()
    }
    val onOff = listOf("on" to "On", "off" to "Off")
    fun b(v: Boolean) = if (v) "on" else "off"
    val choices = listOf(
        Choice("spoil", "Hide spoilers in episode lists", "Blurs stills and hides descriptions of episodes after the one you're on.", onOff, b(s.spoilerSafe)) { s.spoilerSafe = it == "on" },
        Choice("hide", "Hide watched titles in rows", "Finished films and series drop out of Home and genre rows. Continue Watching stays.", onOff, b(s.hideWatched)) { s.hideWatched = it == "on" },
        Choice("foreign", "Foreign-language titles", "In their own category keeps them out of Films, Series, genres and Home's rows. They wait under Foreign language in Categories, and in their own row. Search always finds them.",
            listOf("apart" to "In their own category", "mixed" to "Mixed in everywhere"), if (s.foreignApart) "apart" else "mixed") { s.foreignApart = it == "apart" },
        Choice("titles", "Titles under posters", "Shows each title's name under its poster in All Films, All Series, filters and lists.", onOff, b(s.posterTitles)) { s.posterTitles = it == "on" },
        Choice("scores", "Show critic and audience scores", "IMDb, Rotten Tomatoes and Metacritic on the billboard and title pages, when Silo has them.", onOff, b(s.showScores)) { s.showScores = it == "on" },
        Choice("advice", "Show age advice", "Common Sense Media's age, or MDBList's, next to the rating. Advice from parents and critics, not a certificate. Saved on Silo for this profile.",
            onOff, b(graph.features.showAdvisoryAge)) { graph.setAdvisory(it == "on") },
        Choice("ok", "OK on a title", "Open its page to check scores and languages first, or start it at once. The Play key always plays.",
            listOf("details" to "Open the title page", "play" to "Play at once"), s.okAction) { s.okAction = it },
        Choice("next", "Next episode countdown", "How long before the next episode starts. Off never starts one by itself.",
            listOf("5" to "5 seconds", "10" to "10 seconds", "20" to "20 seconds", "0" to "Off"), s.nextCountdown.toString()) { s.nextCountdown = it.toInt() },
        Choice("credits", "Keep credits full screen", "Credits keep playing at full size, with Next Episode in the corner. For post-credit scenes and the music.", onOff, b(s.keepCredits)) { s.keepCredits = it == "on" },
        Choice("still", "Ask \"Still watching?\"", "After this long with no button pressed. Saves the server work if you fall asleep.",
            listOf("2" to "After 2 hours", "4" to "After 4 hours", "8" to "After 8 hours", "0" to "Never"), s.stillWatchingHours.toString()) { s.stillWatchingHours = it.toInt() },
        Choice("intro", "Skip intros", "Ask shows a Skip Intro button. Always skips by itself.", listOf("ask" to "Ask", "auto" to "Always"), s.skipIntro) { s.skipIntro = it },
        Choice("recap", "Skip recaps", "Ask shows a Skip Recap button. Always skips by itself.", listOf("ask" to "Ask", "auto" to "Always"), s.skipRecap) { s.skipRecap = it },
        Choice("rewind", "Go back on resume", "Resume a few seconds early, so you catch the line you stopped on.",
            listOf("0" to "Off", "5" to "5 seconds", "10" to "10 seconds", "30" to "30 seconds"), s.resumeRewind.toString()) { s.resumeRewind = it.toInt() },
        Choice("rate", "Match frame rate", "Switches the TV to the film's own frame rate, so pans stay smooth. The screen blanks for a second when it switches.",
            listOf("off" to "Off", "rate" to "Frame rate", "rate_res" to "Frame rate and resolution"), s.matchFrameRate) { s.matchFrameRate = it },
        Choice("match", "Show match and why", "\"94% match\" and the reason for each pick, on the billboard and title pages. Worked out on this Fire TV from what you watch and rate.", onOff, b(s.showMatch)) { s.showMatch = it == "on" },
        Choice("recs", "Recommendations on Home", "Adds Because You Watched rows to Home.", onOff, b(s.recsOnHome)) { s.recsOnHome = it == "on" },
        Choice("window", "What counts as new", "How far back New Episodes, New Releases and rows such as New on HBO look.",
            listOf("30" to "Last 30 days", "90" to "Last 90 days", "180" to "Last 6 months", "365" to "Last year"), s.newWindowDays.toString()) { s.newWindowDays = it.toInt() },
        Choice("merge", "One row for Continue Watching and Next Up", "Titles you're part way through, then the next episodes, in one row.", onOff, b(s.mergeRows)) { s.mergeRows = it == "on" },
        Choice("theme", "Theme music on title pages", "Plays the title's theme song softly while you read about it, when Silo has one.", onOff, b(s.themeMusic)) { s.themeMusic = it == "on" },
        Choice("motion", "Reduce motion", "Focus moves without zooming, artwork stays still and previews don't play by themselves. Also on when Fire TV's own animations are off.", onOff, b(s.reduceMotion)) {
            s.reduceMotion = it == "on"; Motion.refresh(context, s.reduceMotion)
        },
        Choice("saver", "Screensaver", "Artwork from your library after a while with no button pressed.",
            listOf("2" to "After 2 minutes", "3" to "After 3 minutes", "5" to "After 5 minutes", "10" to "After 10 minutes", "0" to "Off"), s.screensaverMinutes.toString()) { s.screensaverMinutes = it.toInt() },
    ) + listOfNotNull(graph.features.takeIf { it.bufferingSetting }?.let {
        Choice("buffer", "Lower quality when buffering", "On Auto, when playback keeps stopping to load. A quality you pick in the player stays. Saved on Silo.",
            listOf("always" to "Automatically", "ask" to "Ask first", "never" to "Never"), graph.features.bufferingMode) { graph.setBufferingMode(it) }
    }) + listOfNotNull(alerts?.let { a ->
        Choice("alerts", "Alerts", "New episodes of series you watch, and requests that arrive, in Notifications. Saved on Silo for this profile.",
            listOf("all" to "New episodes and requests", "requests" to "Requests only", "off" to "Off"),
            when { !a.enabled -> "off"; a.notifyNextUp -> "all"; else -> "requests" }) { v ->
            val before = alerts
            alerts = app.ethan.silo.NotificationPrefs(v != "off", v == "all")
            scope.launch {
                runCatching { graph.catalog.setNotificationPrefs(v != "off", v == "all") }
                    .onSuccess { p -> p?.let { alerts = it } }
                    .onFailure { alerts = before; app.ethan.tv.ui.components.Toast.show("Couldn't reach Silo. Try again.") }
            }
        }
    })
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = G.contentX, top = G.safeTop + 6.dp)) {
            T("Settings", Type.headline)
            Gap(h = 4.dp)
            T("For ${graph.store.profile?.name ?: "this profile"}. Changes apply at once.", Type.meta)
            Gap(h = 14.dp)
            LazyColumn(Modifier.width(640.dp), verticalArrangement = Arrangement.spacedBy(4.dp), contentPadding = PaddingValues(bottom = 80.dp)) {
                PendingUpdate.offer?.let { o ->
                    item { SettingRow("Update ready: Ethan Aura ${o.release.version.removePrefix("v")}", "Press OK to see what's new and install it.", "Install") { update = true } }
                }
                items(choices.size) { i ->
                    val c = choices[i]
                    val shown = c.options.firstOrNull { it.first == c.current }?.second ?: c.current
                    SettingRow(c.title, c.help, shown) { open = c }
                }
                item {
                    Gap(h = 12.dp)
                    SettingRow("Home rows", "Hide rows you never use and put your favourites first.", "") { nav.go(Route.HomeRows) }
                    SettingRow("Subtitle style", "Size, font, colour, background and position.", "") { nav.go(Route.SubtitleStyle) }
                    if (graph.features.issues != null)
                        SettingRow("Your reports", "Problems you reported, and what your server owner said. Say when one is fixed.", "") { nav.go(Route.Reports) }
                    Gap(h = 12.dp)
                    SettingRow("Switch profile", "Choose who's watching.", "") { nav.go(Route.Profiles) }
                    SettingRow(if (graph.demo) "Leave the demo library" else "Change server",
                        if (graph.demo) "Connect to your own Silo server." else "Signs out and lets you type a new address. Now: " +
                            graph.store.server.orEmpty().removePrefix("https://").removePrefix("http://"), "") {
                        if (graph.demo) { graph.enterDemo(false); nav.reset(Route.Connect) } else server = true
                    }
                    val sp = graph.speed
                    SettingRow("Test connection speed",
                        graph.speedError ?: sp?.let { app.ethan.silo.speedVerdict(it.kbps) } ?: "Measures the link to your Silo server. Auto quality uses it to pick between 4K and a smaller stream.",
                        when { graph.speedTesting -> "Testing"; sp != null -> (if (sp.lowerBound) "Over " else "") + app.ethan.silo.speedText(sp.kbps); else -> "" }) { graph.testSpeed(true) }
                    SettingRow("About this Fire TV", "Decoders, HDR, sound, display modes and server reply time. Why a file transcodes.", "") { about = true }
                    SettingRow("Check for updates", "Installs the newest Ethan Aura from GitHub. Sign-in and settings stay.", "Version ${app.ethan.tv.BuildConfig.VERSION_NAME}") { update = true }
                }
            }
        }
        val o = open
        OptionPanel(o?.title, o?.options.orEmpty(), o?.current, onPick = { v -> o?.set?.invoke(v) }) { open = null }
        if (update) UpdatePanel(PendingUpdate.offer) { update = false }
        OptionPanel(if (server) "Change server?" else null,
            listOf("change" to "Sign out and enter a new address", "keep" to "Keep this server"), null, onPick = { v ->
                if (v == "change") scope.launch {
                    runCatching { graph.silo.logout() }
                    graph.forgetHome(); graph.profileChanged()
                    nav.reset(Route.Connect)
                }
            }) { server = false }
        if (about) DiagnosticsPanel { about = false }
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
