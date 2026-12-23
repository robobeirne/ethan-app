package app.aurora.touch

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.aurora.silo.Catalog
import app.aurora.silo.LoginSession
import app.aurora.silo.NotificationPrefs
import app.aurora.silo.SettingKeys
import app.aurora.silo.SiloDevice
import app.aurora.silo.UserLibrary
import app.aurora.silo.offline.OfflineRules
import app.aurora.silo.offline.OfflineSettings
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

/** Silo's groups of settings, in the web app's order, as the TV lists them. */
enum class SettingsSection(val title: String) { Playback("Playback"), Appearance("Appearance"), Home("Home & Discovery"), Account("Account"), App("This app") }

/** A page of settings. [web] is its path under /settings on Silo's web app. */
class SettingsPage(val id: String, val section: SettingsSection, val title: String, val blurb: String, val web: String = id)

object SettingsPages {
    val all = listOf(
        SettingsPage("playback", SettingsSection.Playback, "Playback", "Quality, skipping and the next episode."),
        SettingsPage("language", SettingsSection.Playback, "Language & Subtitles", "Audio and subtitle languages.", "subtitle-appearance"),
        SettingsPage("downloads", SettingsSection.Playback, "Downloads", "Quality, Wi-Fi and storage."),
        SettingsPage("devices", SettingsSection.Playback, "Your Devices", "Where this profile plays."),
        SettingsPage("interface", SettingsSection.Appearance, "Navigation & Cards", "The look and the scores on cards."),
        SettingsPage("title-pages", SettingsSection.Appearance, "Title Pages", "Title art, spoilers and plots."),
        SettingsPage("home-screen", SettingsSection.Home, "Home Screen", "Next Up and watched titles."),
        SettingsPage("libraries", SettingsSection.Home, "Libraries", "Hide libraries you never use."),
        SettingsPage("personalize", SettingsSection.Home, "Personalize", "Requests from My List."),
        SettingsPage("notifications", SettingsSection.Account, "Notifications", "Alerts for this profile."),
        SettingsPage("account", SettingsSection.Account, "Account", "Server, profile and sign-in."),
        SettingsPage("sessions", SettingsSection.Account, "Signed-in sessions", "Every place this account is signed in."),
        SettingsPage("app", SettingsSection.App, "About", "This app's version."),
    )
    val byId = all.associateBy { it.id }
}

/** A line on a Settings page. */
sealed interface SRow {
    val title: String
    /** Opens a list of values; [current] is the key of the one in force. */
    class Pick(override val title: String, val help: String, val options: List<Pair<String, String>>, val current: String, val set: (String) -> Unit) : SRow
    /** Does something, or only tells. */
    class Go(override val title: String, val help: String, val value: String = "", val onClick: (() -> Unit)? = null) : SRow
    /** A small heading inside a page. */
    class Head(override val title: String) : SRow
}

/** Languages offered for audio, subtitles and descriptions, as Silo's language tags. */
private val LANGUAGES = listOf(
    "en" to "English", "fr" to "French", "de" to "German", "es" to "Spanish", "it" to "Italian", "pt" to "Portuguese", "nl" to "Dutch",
    "sv" to "Swedish", "da" to "Danish", "no" to "Norwegian", "fi" to "Finnish", "pl" to "Polish", "ga" to "Irish", "ja" to "Japanese",
    "ko" to "Korean", "zh" to "Chinese", "hi" to "Hindi", "ar" to "Arabic", "tr" to "Turkish", "ru" to "Russian",
)

private fun kbpsText(kbps: Int): String = if (kbps >= 1000) "${(kbps + 500) / 1000} Mbps" else "$kbps kbps"

/** "silo.example.com/settings/playback": where a web-only step lives, built from the server address at run time. */
internal fun webAddress(server: String?, path: String): String =
    (server ?: "your server").removePrefix("https://").removePrefix("http://").trimEnd('/') + "/settings/" + path

/** Silo settings each page shows, when the server knows them. */
private fun keysOf(id: String): List<String> = when (id) {
    "playback" -> listOf(SettingKeys.QUALITY, SettingKeys.MAX_BITRATE, SettingKeys.AUTO_NEXT, SettingKeys.NEXT_PROMPT, SettingKeys.SKIP_BACK, SettingKeys.SKIP_FORWARD,
        Roaming.SKIP_MODE, Roaming.SKIP_RECAP, Roaming.SKIP_CREDITS)
    "language" -> listOf(SettingKeys.AUDIO_LANG, SettingKeys.SUB_MODE, SettingKeys.SUB_LANG, SettingKeys.FORCED, SettingKeys.METADATA_LANG)
    "title-pages" -> listOf(SettingKeys.TITLE_ART, Roaming.HIDE_IMAGES, Roaming.HIDE_TEXT)
    "home-screen" -> listOf(SettingKeys.NEW_FIRST, SettingKeys.HIDE_WATCHED, SettingKeys.NEXT_UP_MODE)
    "libraries" -> listOf(SettingKeys.HIDDEN_LIBRARIES)
    "personalize" -> listOf(SettingKeys.AUTO_REQUEST)
    else -> emptyList()
}

/** What one page reads from Silo besides its settings values. */
private class PageData(
    val devices: List<SiloDevice> = emptyList(),
    val sessions: List<LoginSession> = emptyList(),
    val alerts: NotificationPrefs? = null,
    val libraries: List<UserLibrary> = emptyList(),
)

private suspend fun loadPage(id: String, c: Catalog): PageData {
    suspend fun <T> safe(v: T, f: suspend () -> T): T = runCatching { f() }.getOrDefault(v)
    return when (id) {
        "devices" -> PageData(devices = safe(emptyList()) { c.devices() })
        "libraries" -> PageData(libraries = safe(emptyList()) { c.allLibraries() })
        "notifications" -> PageData(alerts = safe(null) { c.notificationPrefs() })
        "sessions" -> PageData(sessions = safe(emptyList()) { c.loginSessions() })
        else -> PageData()
    }
}

/**
 * Settings, as the TV lays them out: the sections and their pages, then a page's settings. A
 * tablet shows both side by side; a phone opens each page over the list.
 */
@Composable
fun SettingsScreen(width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    // Two panes need room for both: below 840dp (a tablet split in half) the list opens pages.
    val wide = width >= 840
    var chosen by rememberSaveable { mutableStateOf(SettingsPages.all.first().id) }
    SkyBox { Column(Modifier.fillMaxSize()) {
        BackBar("")
        Row(Modifier.fillMaxSize()) {
            LazyColumn(if (wide) Modifier.width(280.dp).fillMaxHeight() else Modifier.fillMaxSize(), contentPadding = PaddingValues(start = G.gutter, end = if (wide) 8.dp else G.gutter, bottom = 32.dp)) {
                item(key = "head") {
                    Column {
                        T("Settings", Type.page)
                        T(env.store.profile?.name?.let { "For $it" } ?: "For this profile", Type.meta)
                    }
                }
                SettingsSection.entries.forEach { sec ->
                    item(key = "sec:" + sec.name) { T(sec.title.uppercase(), Type.caption, Modifier.padding(top = 18.dp, bottom = 4.dp), color = G.muted) }
                    items(SettingsPages.all.filter { it.section == sec && (it.id != "downloads" || env.offline != null) }, key = { it.id }) { p ->
                        val on = wide && p.id == chosen
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (on) Color(0x1AF5F5F2) else Color.Transparent)
                                .clickable(role = Role.Button) { if (wide) chosen = p.id else nav.open(Page.Settings(p.id)) }
                                .semantics { selected = on }.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            T(p.title, Type.label, color = if (on) G.ink else G.inkDim, maxLines = 1)
                            if (!wide) T(p.blurb, Type.caption, maxLines = 2)
                        }
                    }
                }
            }
            if (wide) {
                Box(Modifier.width(1.dp).fillMaxHeight().padding(vertical = 24.dp).background(G.line))
                Box(Modifier.weight(1f)) { androidx.compose.runtime.key(chosen) { SettingsPageBody(chosen, inPane = true) } }
            }
        }
    } }
}

/** One Settings page on its own, as a phone opens it. */
@Composable
fun SettingsPageScreen(id: String) {
    SkyBox { Column(Modifier.fillMaxSize()) {
        BackBar("")
        SettingsPageBody(id, inPane = false)
    } }
}

/**
 * The rows of one page. What the app can change, it changes, saved on Silo so the web app and
 * other devices agree. What needs a browser names the web page that does it.
 */
@Composable
private fun SettingsPageBody(id: String, inPane: Boolean) {
    val page = SettingsPages.byId[id] ?: return
    val env = LocalEnv.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val c = env.catalog
    var remote by remember(id) { mutableStateOf<Map<String, JsonElement>>(emptyMap()) }
    var data by remember(id) { mutableStateOf(PageData()) }
    var loading by remember(id) { mutableStateOf(true) }
    var reload by remember { mutableStateOf(0) }
    var open by remember { mutableStateOf<SRow.Pick?>(null) }
    var actions by remember { mutableStateOf<Triple<String, List<Pair<String, String>>, (String) -> Unit>?>(null) }
    LaunchedEffect(id, reload, env.store.profile?.id, env.demo) {
        remote = readSettings(c, keysOf(id))
        data = loadPage(id, c)
        if (id == "downloads" && !env.demo) runCatching { env.offline?.capability() }
        loading = false
    }

    /** Saves a Silo setting for the profile and clears this device's own copy, so the new value applies here. */
    fun save(key: String, v: JsonElement) {
        val before = remote
        remote = remote + (key to v)
        scope.launch {
            runCatching {
                c.saveProfileSetting(key, v)
                if (key in SettingKeys.deviceScoped) runCatching { c.clearDeviceSetting(key) }
            }.onSuccess { if (key in Roaming.KEYS) Roaming.put(key, v); app.aurora.touch.library.Books.forget() }
                .onFailure { remote = before; Notice.show("Couldn't save that to Silo. Try again.") }
        }
    }

    /** A row for a Silo setting, shown only when the server knows the key. A value the list lacks shows as it is. */
    fun remotePick(key: String, title: String, help: String, options: List<Pair<JsonElement, String>>): SRow? {
        val v = remote[key] ?: return null
        val cur = v.toString()
        val opts = options.map { it.first.toString() to it.second }
        val shown = if (opts.any { it.first == cur }) opts else listOf(cur to (if (v is JsonPrimitive) v.content else cur)) + opts
        return SRow.Pick(title, help, shown, cur) { pick -> options.firstOrNull { it.first.toString() == pick }?.first?.let { save(key, it) } }
    }

    fun web(title: String, help: String, path: String = page.web) = SRow.Go(title, "$help On the web: ${webAddress(env.store.server, path)}")

    val onOff = listOf("on" to "On", "off" to "Off")
    fun b(v: Boolean) = if (v) "on" else "off"
    val yes = JsonPrimitive(true)
    val no = JsonPrimitive(false)
    fun langs(none: String) = listOf<Pair<JsonElement, String>>(JsonNull to none) + LANGUAGES.map { JsonPrimitive(it.first) to it.second }
    val seconds = listOf(5, 10, 15, 30, 45, 60, 90).map { JsonPrimitive(it) to "$it seconds" }

    val offline = rememberOffline()
    val signOut = rememberSignOut()
    val rows: List<SRow> = buildList {
        when (id) {
            "playback" -> {
                remotePick(SettingKeys.QUALITY, "Preferred quality", "Where each title starts. Auto picks the best your device and connection carry.",
                    listOf("auto" to "Auto", "original" to "Original file", "2160p" to "4K", "1080p" to "1080p", "720p" to "720p", "480p" to "480p").map { JsonPrimitive(it.first) to it.second })?.let(::add)
                remotePick(SettingKeys.MAX_BITRATE, "Maximum bitrate", "Auto never asks for more than this. For a slow or metered link.",
                    listOf<Pair<JsonElement, String>>(JsonNull to "No limit") + listOf(80_000, 40_000, 20_000, 12_000, 8_000, 4_000, 2_000).map { JsonPrimitive(it) to kbpsText(it) })?.let(::add)
                add(SRow.Pick("Picture size", "Fit shows the whole picture, with bars where the shapes differ. Fill covers the screen and trims the edges. A pinch on the picture switches while you watch.",
                    listOf("fit" to "Fit", "fill" to "Fill"), Prefs.pictureFit) { Prefs.choosePictureFit(it) })
                add(SRow.Head("Skipping"))
                remotePick(Roaming.SKIP_MODE, "Skip intros", "Ask shows a Skip Intro button. Automatically skips by itself.",
                    listOf("ask" to "Ask", "always" to "Automatically", "never" to "Never").map { JsonPrimitive(it.first) to it.second })?.let(::add)
                remotePick(Roaming.SKIP_RECAP, "Skip recaps", "Off shows a Skip Recap button. On skips by itself.", listOf(no to "Off", yes to "On"))?.let(::add)
                remotePick(Roaming.SKIP_CREDITS, "Skip credits", "On jumps past the credits of films and episodes with no scene after them.", listOf(no to "Off", yes to "On"))?.let(::add)
                remotePick(SettingKeys.SKIP_BACK, "Rewind interval", "How far the player's back button goes.", seconds)?.let(::add)
                remotePick(SettingKeys.SKIP_FORWARD, "Fast-forward interval", "How far the player's forward button goes.", seconds)?.let(::add)
                add(SRow.Head("Next episode"))
                remotePick(SettingKeys.AUTO_NEXT, "Play the next episode", "Off waits for a tap at the end of each episode, on every device.", listOf(yes to "On", no to "Off"))?.let(::add)
                remotePick(SettingKeys.NEXT_PROMPT, "Next Up opens", "How long before the end the next episode is offered. An episode with marked credits offers it as they start.",
                    listOf(0 to "At the end", 10 to "10 seconds before", 20 to "20 seconds before", 30 to "30 seconds before", 45 to "45 seconds before", 60 to "1 minute before", 90 to "90 seconds before", 120 to "2 minutes before")
                        .map { JsonPrimitive(it.first) to it.second })?.let(::add)
                add(SRow.Pick("Next episode countdown", "How long before the next episode starts on this device. Off never starts one by itself.",
                    listOf("5" to "5 seconds", "10" to "10 seconds", "20" to "20 seconds", "0" to "Off"), Prefs.nextCountdown.toString()) { Prefs.chooseNextCountdown(it.toInt()) })
                add(SRow.Pick("Go back on resume", "Resume a few seconds early, so you catch the line you stopped on.",
                    listOf("0" to "Off", "5" to "5 seconds", "10" to "10 seconds", "30" to "30 seconds"), Prefs.resumeRewind.toString()) { Prefs.chooseResumeRewind(it.toInt()) })
            }
            "downloads" -> {
                val o = offline
                val cap = o?.capability
                if (o != null && cap?.usable == true) {
                    add(SRow.Pick("Download quality", if (cap.converts) "Smaller copies are made by your server first, which takes a while. Automatic takes ${OfflineRules.presetName(OfflineRules.preset(cap, OfflineSettings.AUTO), cap)}."
                        else "Your server sends each file as it is. It makes no smaller copies for this account.",
                        (listOf(OfflineSettings.AUTO) + OfflineRules.offered(cap)).map { it to OfflineRules.presetName(it, cap) }, o.book.settings.quality.takeIf { it in cap.presets } ?: OfflineSettings.AUTO) { v ->
                        scope.launch { o.library.choose { it.copy(quality = v) } }
                    })
                    add(SRow.Pick("Download on Wi-Fi only", "Off uses mobile data too. A film takes 2 to 60 GB as it is.", onOff, b(o.book.settings.wifiOnly)) { v -> scope.launch { o.library.choose { it.copy(wifiOnly = v == "on") } } })
                    add(SRow.Pick("Delete after watching", "Takes a title off this ${o.device} once you watched it to the end.", onOff, b(o.book.settings.deleteWatched)) { v -> scope.launch { o.library.choose { it.copy(deleteWatched = v == "on") } } })
                } else add(SRow.Go("Downloads", when {
                    env.demo -> "The demo library has nothing to download."
                    o == null -> "This app keeps no titles for watching without a connection yet."
                    cap == null -> "Your server did not answer. Try again once you are connected."
                    else -> "Your server does not offer downloads to this account. Ask whoever runs it."
                }))
                if (o != null && o.mine.isNotEmpty()) add(SRow.Go("Delete all downloads", "${o.mine.size} on this ${o.device} for this profile.", OfflineRules.size(o.library.used(o.mine))) {
                    actions = Triple("Delete all downloads?", listOf("all" to "Delete ${o.mine.size}  ·  ${OfflineRules.size(o.library.used(o.mine))}")) { _ -> scope.launch { o.library.remove(o.mine.map { it.key }); Notice.show("Deleted from this ${o.device}") } }
                })
            }
            "language" -> {
                remotePick(SettingKeys.AUDIO_LANG, "Audio language", "Silo picks this audio track when a title has it.", langs("Original language"))?.let(::add)
                remotePick(SettingKeys.SUB_MODE, "Subtitles", "Automatic turns them on when the audio isn't in your subtitle language.",
                    listOf("auto" to "Automatic", "always" to "Always on", "off" to "Off").map { JsonPrimitive(it.first) to it.second })?.let(::add)
                remotePick(SettingKeys.SUB_LANG, "Subtitle language", "The language Silo looks for first.", langs("Same as audio"))?.let(::add)
                remotePick(SettingKeys.FORCED, "Forced subtitles", "Lines for foreign speech and signs in a film that is otherwise in your language.", listOf(yes to "Show", no to "Hide"))?.let(::add)
                remotePick(SettingKeys.METADATA_LANG, "Title and description language", "The language of titles, descriptions and artwork, when Silo has it.", langs("Server default"))?.let(::add)
                if (remote.isEmpty() && !loading) add(SRow.Go("Languages", "This server keeps no language settings for profiles. The player's audio and subtitle menus still work."))
            }
            "devices" -> {
                if (data.devices.isEmpty() && !loading) add(SRow.Go("No devices yet", "Devices show here once they play something on this profile."))
                data.devices.forEach { d ->
                    val bits = listOfNotNull(d.platform.takeIf { it.isNotBlank() }, d.lastSeenAt.takeIf { it.length >= 10 }?.let { "Last used ${it.take(10)}" },
                        if (d.changedCount > 0) "${d.changedCount} setting${if (d.changedCount == 1) "" else "s"} of its own" else "Uses the profile's settings")
                    add(SRow.Go(d.shownName, bits.joinToString(" · "), if (d.current) "This device" else "") {
                        val opts = buildList {
                            if (d.changedCount > 0) add("reset" to "Use the profile's settings here")
                            if (!d.current) add("remove" to "Forget this device")
                        }
                        if (opts.isNotEmpty()) actions = Triple(d.shownName, opts) { v ->
                            scope.launch {
                                runCatching { if (v == "reset") c.resetDeviceSettings(d.id) else c.removeDevice(d.id) }
                                    .onSuccess { Notice.show(if (v == "reset") "${d.shownName} now uses the profile's settings" else "${d.shownName} forgotten"); reload++ }
                                    .onFailure { Notice.show(failureText(it)) }
                            }
                        }
                    })
                }
            }
            "interface" -> {
                add(SRow.Pick("Score on cards", "Draws one score on every poster and card. Best available takes IMDb, then the Tomatometer, then TMDB. A title your server has no score for shows none.",
                    listOf("off" to "Off", "imdb" to "IMDb", "rt" to "Rotten Tomatoes", "best" to "Best available"), Prefs.cardScore) { Prefs.chooseCardScore(it) })
                add(SRow.Pick("Look", "Aurora draws northern light across every page and marks progress in green. Classic is the plain dark ground and red accent of the TV app's earlier versions.",
                    listOf("aurora" to "Aurora", "classic" to "Classic"), Prefs.look) { Prefs.chooseLook(it) })
                add(web("Menu and card buttons", "The web app's menu order and card buttons. This app keeps its own tabs."))
            }
            "title-pages" -> {
                remotePick(SettingKeys.TITLE_ART, "Show title art", "The title's logo over its artwork. Off sets the name in type.", listOf(yes to "On", no to "Off"))?.let(::add)
                remotePick(Roaming.HIDE_IMAGES, "Hide stills of unwatched episodes", "Blurs the pictures of episodes after the one you're on.", listOf(no to "Off", yes to "On"))?.let(::add)
                remotePick(Roaming.HIDE_TEXT, "Hide descriptions of unwatched episodes", "Keeps what happens in later episodes out of sight.", listOf(no to "Off", yes to "On"))?.let(::add)
                add(SRow.Pick("Hide film plots until watched", "Keeps the plot of a film you have not seen off its page. Tap the hidden plot to read it.", onOff, b(Prefs.hidePlots)) { Prefs.chooseHidePlots(it == "on") })
            }
            "home-screen" -> {
                remotePick(SettingKeys.NEXT_UP_MODE, "Continue Watching and Next Up", "One row for titles you're part way through and the next episodes, or a row each.",
                    listOf("combined" to "One row", "separate" to "Two rows").map { JsonPrimitive(it.first) to it.second })?.let(::add)
                remotePick(SettingKeys.NEW_FIRST, "New episodes first in Next Up", "Episodes that just came out go ahead of ones you left waiting.", listOf(no to "Off", yes to "On"))?.let(::add)
                remotePick(SettingKeys.HIDE_WATCHED, "Hide watched titles in rows", "Finished films and series drop out of Home and genre rows. Continue Watching stays.", listOf(no to "Off", yes to "On"))?.let(::add)
                add(web("Home rows", "Hide, add and order Home's rows."))
            }
            "libraries" -> {
                val hidden = SettingKeys.libraryIds(remote[SettingKeys.HIDDEN_LIBRARIES])
                if (SettingKeys.HIDDEN_LIBRARIES in remote) data.libraries.forEach { l ->
                    val off = l.id in hidden
                    add(SRow.Pick(l.name, "Hidden libraries leave Films, Series, Categories and Home. Search still finds their titles.",
                        listOf("shown" to "Shown", "hidden" to "Hidden"), if (off) "hidden" else "shown") { v ->
                        val now = if (v == "hidden") hidden + l.id else hidden - l.id
                        if (now.size >= data.libraries.size) Notice.show("Keep at least one library shown.")
                        else save(SettingKeys.HIDDEN_LIBRARIES, SettingKeys.libraryIdsJson(now))
                    })
                }
                if ((data.libraries.isEmpty() || SettingKeys.HIDDEN_LIBRARIES !in remote) && !loading) add(SRow.Go("Libraries", "This server keeps no library choices for profiles."))
            }
            "personalize" -> {
                remotePick(SettingKeys.AUTO_REQUEST, "Request titles saved to My List", "A title you save that your server lacks is requested for you.", listOf(yes to "On", no to "Off"))?.let(::add)
                add(web("Taste and matches", "Your taste profile and how matches are worked out."))
            }
            "notifications" -> {
                val a = data.alerts
                if (a == null) { if (!loading) add(SRow.Go("Notifications", "This server keeps no alerts for profiles.")) }
                else {
                    add(SRow.Pick("Alerts", "New episodes of series you watch, and requests that arrive, in Notifications.", onOff, b(a.enabled)) { v ->
                        scope.launch { runCatching { c.setNotificationPrefs(enabled = v == "on") }.onSuccess { reload++ }.onFailure { Notice.show(failureText(it)) } }
                    })
                    add(SRow.Pick("New episodes", "An alert when a series you watch gets a new episode.", onOff, b(a.notifyNextUp)) { v ->
                        scope.launch { runCatching { c.setNotificationPrefs(nextUp = v == "on") }.onSuccess { reload++ }.onFailure { Notice.show(failureText(it)) } }
                    })
                }
            }
            "account" -> {
                add(SRow.Go("Server", if (env.demo) "The demo library, on this device." else env.store.server.orEmpty()))
                add(SRow.Go("Profile", env.store.profile?.name ?: "None", "Switch") { env.store.profile = null; env.store.profileToken = null; nav.reset(Gate.Profiles) })
                add(SRow.Go(if (env.demo) "Leave the demo" else "Sign out", if (env.demo) "Back to sign-in." else "Signs this device out of your Silo server.") {
                    signOut()
                })
                add(web("Password and sign-in methods", "Change your password or link a sign-in method.", "account"))
            }
            "sessions" -> {
                if (data.sessions.isEmpty() && !loading) add(SRow.Go("No sessions", "This server lists no sign-ins for this account."))
                data.sessions.forEach { s ->
                    val bits = listOfNotNull(s.platform?.takeIf { it.isNotBlank() }, s.lastSeenAt?.takeIf { it.length >= 10 }?.let { "Last used ${it.take(10)}" })
                    add(SRow.Go(s.deviceName.ifBlank { "Unnamed device" }, bits.joinToString(" · "), if (s.current) "This device" else "") {
                        if (!s.current) actions = Triple(s.deviceName.ifBlank { "This sign-in" }, listOf("end" to "Sign it out")) { _ ->
                            scope.launch { runCatching { c.endLoginSession(s.id) }.onSuccess { Notice.show("Signed out"); reload++ }.onFailure { Notice.show(failureText(it)) } }
                        }
                    })
                }
            }
            "app" -> {
                add(SRow.Go("Version", "${env.brandName} ${env.version}"))
                add(SRow.Go("About", "${env.brandName} is an independent app for Silo servers. It is not made by the Silo project."))
            }
        }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = G.gutter, end = G.gutter, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item(key = "title") {
            Column(Modifier.padding(bottom = 8.dp)) {
                T(page.section.title.uppercase(), Type.caption, color = G.muted)
                T(page.title, Type.headline)
            }
        }
        if (loading && rows.isEmpty()) item(key = "wait") { Box(Modifier.fillMaxWidth().heightIn(min = 120.dp)) { Waiting() } }
        if (id == "downloads" && offline?.shown == true) item(key = "storage") { StorageBar(offline) }
        items(rows.size) { i -> SettingLine(rows[i]) { r -> open = r } }
    }
    open?.let { r -> ChoiceSheet(r.title, r.options, r.current, { r.set(it) }) { open = null } }
    actions?.let { (title, opts, run) -> ChoiceSheet(title, opts, null, { run(it) }) { actions = null } }
}

/** One setting: its name and a line of help, its value on the right. */
@Composable
private fun SettingLine(row: SRow, onPick: (SRow.Pick) -> Unit) {
    when (row) {
        is SRow.Head -> T(row.title, Type.title, Modifier.padding(top = 14.dp, bottom = 2.dp))
        is SRow.Pick -> Line(row.title, row.help, row.options.firstOrNull { it.first == row.current }?.second ?: "") { onPick(row) }
        is SRow.Go -> Line(row.title, row.help, row.value, row.onClick)
    }
}

@Composable
private fun Line(title: String, help: String, value: String, onClick: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0x0DF5F5F2))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            T(title, Type.label, color = G.ink)
            if (help.isNotBlank()) T(help, Type.caption, color = G.muted, maxLines = 4)
        }
        if (value.isNotEmpty()) {
            Gap(w = 12.dp)
            // What is switched off reads fainter, so a page of settings shows at a glance what is on.
            T(value, Type.label, color = if (value == "Off") G.muted else G.ink, maxLines = 1)
        }
    }
}
