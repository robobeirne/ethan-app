package app.aurora.tv.ui.screens

import app.aurora.tv.Brand
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.paddingFromBaseline
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.AccountIdentity
import app.aurora.silo.Catalog
import app.aurora.silo.ConnectInfo
import app.aurora.silo.EmailPrefs
import app.aurora.silo.HistoryImportRun
import app.aurora.silo.LoginSession
import app.aurora.silo.NotificationPrefs
import app.aurora.silo.PlaybackConnectionInfo
import app.aurora.silo.Profile
import app.aurora.silo.ProviderAuthState
import app.aurora.silo.ProviderConnection
import app.aurora.silo.ProviderDeviceAuth
import app.aurora.silo.SettingKeys
import app.aurora.silo.SiloCapability
import app.aurora.silo.SiloDevice
import app.aurora.silo.UserLibrary
import app.aurora.silo.WatchProvider
import app.aurora.silo.WebhookConnection
import app.aurora.tv.LocalGraph
import app.aurora.tv.ServerFeatures
import app.aurora.tv.ui.components.FocusTrail
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.OptionPanel
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.QrCode
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.modal
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.Motion
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One setting with a short list of values. */
internal class Choice(val key: String, val title: String, val help: String, val options: List<Pair<String, String>>, val current: String, val set: (String) -> Unit)

internal const val MORE_SCORES = "More scores"

/** A line on a Settings page. */
internal sealed interface SRow {
    val title: String
    /** Opens a list of values. */
    class Pick(val choice: Choice) : SRow { override val title get() = choice.title }
    /** A setting the server keeps, while the server is not answering: greyed, with what it said last. OK asks again. */
    class Off(override val title: String, val help: String, val value: String, private val id: String = title) : SRow { override val key get() = id }
    /** Does something, or opens another page. */
    class Go(override val title: String, val help: String, val value: String = "", val opens: Boolean = false, private val id: String = title, val locked: Boolean = false, val onClick: () -> Unit) : SRow { override val key get() = id }
    /** Something to know and nothing to change: words on the page, which never light up like a setting. [read] ones can be stood on, and are explained beside the list. */
    class Fact(override val title: String, val help: String, val value: String = "", val read: Boolean = false) : SRow
    /** A small heading inside a page. */
    class Head(override val title: String) : SRow
    /** The way to a page of its own. */
    class Door(val page: SettingsPage, override val title: String = page.title, val onClick: () -> Unit) : SRow
    /** What finds this row again: its setting's key, or its title. */
    val key: String get() = if (this is Pick) choice.key else title
}

/** Silo's five groups of settings, in the web app's order. */
enum class SettingsSection(val title: String) { Playback("Playback"), Appearance("Appearance"), Home("Home and discovery"), Connections("Connections"), Account("Account"), App("${Brand.NAME}") }

/** A page of settings. [web] is its path under /settings on Silo's web app. */
class SettingsPage(val id: String, val section: SettingsSection, val title: String, val blurb: String, val web: String = id)

object SettingsPages {
    val all = listOf(
        SettingsPage("playback", SettingsSection.Playback, "Playback", "Quality, skipping, autoplay and the link to your server."),
        SettingsPage("language", SettingsSection.Playback, "Language and subtitles", "Audio and subtitle languages, subtitle style.", "subtitle-appearance"),
        SettingsPage(LightsAsk.PAGE, SettingsSection.App, LightsAsk.TITLE, LightsAsk.BLURB),
        SettingsPage("devices", SettingsSection.Playback, "Your devices", "Where this profile plays, and settings kept per device."),
        SettingsPage("interface", SettingsSection.Appearance, "Cards and menus", "Posters, scores and what OK does."),
        SettingsPage("mdblist", SettingsSection.Appearance, MORE_SCORES, "Letterboxd, Trakt, AniList and eight more, from MDBList."),
        SettingsPage("warnings", SettingsSection.Appearance, "Content warnings", "What viewers say happens in a film, for the topics you tick."),
        SettingsPage("title-pages", SettingsSection.Appearance, "Title pages", "Title art, theme music, spoilers and age advice."),
        SettingsPage("accessibility", SettingsSection.Appearance, "Accessibility", "Text size, contrast, motion and the screensaver."),
        SettingsPage("home-screen", SettingsSection.Home, "Home screen", "Rows, Next Up and watched titles."),
        SettingsPage("remote", SettingsSection.Appearance, "Remote keys", "What each key does, on the pages and in a film."),
        SettingsPage("libraries", SettingsSection.Home, "Libraries", "Hide libraries, and keep foreign-language titles apart."),
        SettingsPage("personalize", SettingsSection.Home, "Taste and picks", "Taste, matches and requests."),
        SettingsPage("connect-apps", SettingsSection.Connections, "Other apps", "Sign in to Silo from Jellyfin apps."),
        SettingsPage("watch-providers", SettingsSection.Connections, "Watch services", "Keep Trakt and others in step with what you watch."),
        SettingsPage("webhook-sync", SettingsSection.Connections, "Webhook sync", "Plays on Plex, Emby or Jellyfin, sent to Silo."),
        SettingsPage("history-import", SettingsSection.Connections, "History import", "Bring watch history over from another server."),
        SettingsPage("notifications", SettingsSection.Account, "Notifications", "Alerts here, and by email."),
        SettingsPage("your-data", SettingsSection.Account, "Your data", "Download or restore this profile’s data."),
        SettingsPage("profiles", SettingsSection.Account, "Profiles", "Who watches on this account."),
        SettingsPage("account", SettingsSection.Account, "Account", "Server, sign-in and password."),
        SettingsPage("sessions", SettingsSection.Account, "Signed-in sessions", "Every place this account is signed in."),
        SettingsPage("app", SettingsSection.App, "Updates", "This app’s version and updates."),
        SettingsPage("speed", SettingsSection.App, "Speed on this Fire TV", "How fast the app runs here, against Amazon’s bars."),
    )
    val byId = all.associateBy { it.id }

    /**
     * What the Settings tab shows: nine groups, each one page with everything in it. A line is "page/key"
     * for one setting, "page/" for all of a page, "#Words" for a heading, and a page's id for the door to
     * one that is a list of the server's own. Each setting has one home: a line that starts with "@" is the way to a
     * setting kept in another group, and says which.
     */
    val hubs = listOf(
        SettingsHub("watching", "Watching", Icons.play, "What plays next, and what is skipped.",
            listOf("playback/${SettingKeys.AUTO_NEXT}", "playback/next", "playback/${SettingKeys.NEXT_PROMPT}", "playback/credits", "playback/filmend", "playback/stinger",
                "#Skipping", "playback/${ServerFeatures.SKIP_MODE}", "playback/intro", "playback/${ServerFeatures.SKIP_RECAP}", "playback/recap", "playback/${ServerFeatures.SKIP_CREDITS}",
                "playback/${SettingKeys.SKIP_BACK}", "playback/${SettingKeys.SKIP_FORWARD}", "playback/rewind", "playback/crowd",
                "#Fallen asleep?", "playback/still", "playback/still-count", "playback/still-bed",
                "#Film nights", "playback/intermission", "playback/house", LightsAsk.PAGE, "#In the player", "playback/moments", "playback/lines")),
        SettingsHub("quality", "Picture and quality", Icons.tv, "How sharp films play, and what your connection carries.",
            listOf("playback/${SettingKeys.QUALITY}", "playback/${SettingKeys.MAX_BITRATE}", "playback/buffer", "playback/version", "playback/rate",
                "#Connection", "playback/Test connection speed", "playback/Limit learned from buffering")),
        SettingsHub("sound", "Sound and subtitles", Icons.subtitles, "Languages, and how subtitles look.",
            listOf("language/${SettingKeys.SUB_MODE}", "language/${SettingKeys.SUB_LANG}", "language/Subtitle style", "language/${SettingKeys.FORCED}", "playback/foreign-subs", "playback/peek",
                "#Sound", "language/${SettingKeys.AUDIO_LANG}", "playback/own-sound", "#Titles", "language/${SettingKeys.METADATA_LANG}", "language/Languages")),
        SettingsHub("people", "Profiles and kids", Icons.kids, "Who is watching, and what a child may see.",
            listOf("interface/Kids mode", "interface/kidspin", "interface/Simple mode", "#Who’s watching", "profiles/")),
        SettingsHub("looks", "Look", Icons.sparkle, "Colours, cards and title pages.",
            listOf("interface/Look", "interface/colour", "interface/season", "#Cards", "interface/titles", "interface/cardscore", "interface/ribbons", "interface/logos", "interface/ok", "interface/lift",
                "#Title pages", "interface/facts", "interface/scores", "mdblist", "warnings", "title-pages/")),
        SettingsHub("access", "Accessibility", Icons.eye, "Easier to see, hear and use.",
            listOf("accessibility/text", "accessibility/contrast", "accessibility/motion", "accessibility/saver", "remote", "#On this Fire TV", "accessibility/Screen reader", "accessibility/Screen magnifier", "#Kept in other groups", "@language/Subtitle style", "@interface/Simple mode")),
        SettingsHub("homes", "Home", Icons.home, "Which rows you see, and what comes first.",
            listOf("home-screen/", "#For you", "personalize/", "#Libraries", "libraries/")),
        SettingsHub("yours", "Account", Icons.person, "Sign-in, alerts, your data and other services.",
            listOf("account/", "sessions", "devices", "your-data", "#Alerts", "notifications/", "#Other services", "watch-providers", "connect-apps", "webhook-sync", "history-import", "#This TV", "account/$SIGN_OUT")),
        SettingsHub("about", "About and updates", Icons.info, "This app and this Fire TV.", listOf("app/", "speed")),
    )

    /** Pages that stand whole inside a group. Only the others need a door. */
    val inside: Set<String> = setOf("playback", "language", "interface", "title-pages", "accessibility", "home-screen", "libraries", "personalize", "profiles", "account", "notifications", "app")

    /** The group a setting is found in, for the line over a search result. */
    internal fun groupOf(page: String, key: String): String =
        hubs.firstOrNull { "$page/$key" in it.lines || "$page/" in it.lines }?.title ?: byId.getValue(page).title

    /** The pages "Find a setting" looks through, one line at a time: all of them, those with the server's own lists last. */
    val searched = listOf("playback", "language", "interface", "title-pages", "accessibility", "home-screen", "personalize", "libraries", "app", "profiles", "account", "remote", "notifications").let { first -> first + all.map { it.id }.filter { it !in first } }

    /** Other words people use for a setting, by its key. */
    private val alsoCalled = mapOf(
        "warnings" to "trigger triggers doesthedogdie dog dies animal death jump scares needles flashing lights epilepsy sensitive upsetting", "dogkey" to "content warnings trigger doesthedogdie api", "crowd" to "intro credits recap theintrodb introdb crowd sourced", "barcode" to "colours colors strip stripes palette movie",
        "epscores" to "rating ratings imdb tmdb grid heatmap best season average", "timeleft" to "remaining pace finish hours binge done", "previously" to "recap reminder last time catch up", "tvmaze" to "complete missing gaps episodes count aired",
        SettingKeys.AUTO_NEXT to "autoplay auto play continue binge", "next" to "autoplay auto play timer", SettingKeys.QUALITY to "resolution 4k hd picture", SettingKeys.MAX_BITRATE to "data speed bandwidth",
        "look" to "theme colour color dark light background", "motion" to "animation accessibility zoom", "saver" to "screen saver idle", SettingKeys.SUB_MODE to "captions cc closed", "Subtitle style" to "captions font text size colour",
        "text" to "font letters zoom big bigger large larger small", "contrast" to "bold bright dim faint high colours see", "Screen magnifier" to "zoom enlarge bigger",
        SettingKeys.SUB_LANG to "captions", "still" to "sleep asleep", "rate" to "hz judder 24", "cardscore" to "rating imdb tomatoes", "ribbons" to "badge banner label new episode returns ended cancelled series", "ages" to "age old born died birthday actors", "verdict" to "chip acclaimed cult classic crowd critics miniseries hidden gem", "awards" to "oscar oscars academy laurel nominated winner prize", "scores" to "rating imdb tomatoes", "mdblist" to "rating letterboxd trakt anilist myanimelist metacritic roger ebert rotten tomatoes tmdb imdb critics", "own-sound" to "truehd dts atmos audio",
        "Kids mode" to "child children parental age", "kidspin" to "child children parental lock code kids password", "Simple mode" to "easy child grandparent", "Switch profile" to "user account", "askwho" to "who’s watching start open launch pin user", "Add or change profiles" to "new child pin user", "Check for updates" to "version upgrade install", "spoil" to "blur", "account" to "sign out log out logout password server", SIGN_OUT to "log out logout signout leave change server disconnect", "Password" to "login pin", "Server" to "address url silo host", "Screen reader" to "voiceview talkback blind speak voice accessibility",
        LightsAsk.PAGE to "lamps lamp dim hue philips home assistant webhook smart bridge", "moments" to "bookmark bookmarks save place scene", "lines" to "quote quotes subtitle search said dialogue",
        "sessions" to "log out devices", "remote" to "button buttons shortcut gesture hold menu key", "Sleep timer" to "bedtime asleep", "notifications" to "alerts email", "your-data" to "export backup", "watch-providers" to "trakt", "Home rows" to "order sections hide", "version" to "file 4k 1080p",
    )

    /** How well [row] answers [query]: 4 for its title, 3 for another name for it, 2 for its help text, 1 for the [group] it stands in, 0 for no match. Every word typed must start a word. */
    internal fun match(row: SRow, query: String, group: String = ""): Int {
        val typed = query.lowercase().split(' ').filter { it.isNotBlank() }
        if (typed.isEmpty()) return 0
        val help = when (row) { is SRow.Pick -> row.choice.help + " " + row.choice.options.joinToString(" ") { it.second }; is SRow.Go -> row.help; is SRow.Fact -> row.help; is SRow.Off -> row.help; is SRow.Door -> row.page.blurb; is SRow.Head -> return 0 }
        val also = alsoCalled[if (row is SRow.Door) row.page.id else row.key].orEmpty()
        fun hit(text: String): Boolean { val words = text.lowercase().split(Regex("[^\\p{L}\\p{N}]+")); return typed.all { t -> words.any { it.startsWith(t) } } }
        return when { hit(row.title) -> 4; hit(row.title + " " + also) -> 3; hit(row.title + " " + also + " " + help) -> 2; hit("$group ${row.title} $also $help") -> 1; else -> 0 }
    }

    /** The best answers first. Once settings answer by name, those which only mention the word are left out. */
    internal fun <A> closest(found: List<Pair<A, Int>>): List<Pair<A, Int>> =
        found.sortedByDescending { it.second }.let { all -> if (all.any { it.second >= 3 }) all.filter { it.second >= 3 } else all }
}

/** What stands before a part that can be skipped: a button, a jump by itself, or nothing. */
private val SKIPS = listOf("ask" to "Ask", "auto" to "Always", "never" to "Never")

/** One group in the Settings tab. [lines]: see [SettingsPages.hubs]. */
class SettingsHub(val id: String, val title: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val blurb: String, val lines: List<String>) {
    /** The pages this group takes single settings from. */
    val pages: List<String> get() = lines.filter { '/' in it }.map { it.removePrefix("@").substringBefore('/') }.distinct()
}

/** The key of the row that signs this TV out: the last one under Account, in a place of its own. */
internal const val SIGN_OUT = "signout"

/** The id under which [SettingsPageContent] shows search results. */
internal const val FIND_SETTING = "find"

/** "silo.example.com/settings/playback": where a web-only step lives, built from the server address at run time. */
internal fun webAddress(server: String?, path: String): String =
    server.orEmpty().removePrefix("https://").removePrefix("http://").trimEnd('/').let { if (it.isBlank()) "Silo’s web app, Settings" else "$it/settings/$path" }

private val dayFmt = DateTimeFormatter.ofPattern("d MMM", Locale.UK)

/** "today", "yesterday", "on 2 Dec". */
internal fun seenWhen(iso: String?, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): String? {
    val d = runCatching { OffsetDateTime.parse(iso).atZoneSameInstant(zone).toLocalDate() }.getOrNull() ?: return null
    return when (d) { today -> "today"; today.minusDays(1) -> "yesterday"; else -> "on " + d.format(dayFmt) }
}

/** "8 Mbps", "800 kbps". */
internal fun kbpsText(kbps: Int): String = if (kbps >= 1000) "${(kbps + 500) / 1000} Mbps" else "$kbps kbps"

/** Languages offered for audio, subtitles and descriptions, as Silo's language tags. */
internal val LANGUAGES = listOf(
    "en" to "English", "fr" to "French", "de" to "German", "es" to "Spanish", "it" to "Italian", "pt" to "Portuguese", "nl" to "Dutch",
    "sv" to "Swedish", "da" to "Danish", "no" to "Norwegian", "fi" to "Finnish", "pl" to "Polish", "ga" to "Irish", "ja" to "Japanese",
    "ko" to "Korean", "zh" to "Chinese", "hi" to "Hindi", "ar" to "Arabic", "tr" to "Turkish", "ru" to "Russian",
)

/** What one page reads from Silo besides its settings values. */
internal data class PageData(
    val loading: Boolean = true,
    val devices: List<SiloDevice> = emptyList(),
    val sessions: List<LoginSession> = emptyList(),
    val sessionsCap: SiloCapability? = null,
    val providers: List<Pair<WatchProvider, ProviderConnection?>> = emptyList(),
    val alerts: NotificationPrefs? = null,
    val email: EmailPrefs? = null,
    val connect: ConnectInfo? = null,
    val identities: List<AccountIdentity> = emptyList(),
    val exportCap: SiloCapability? = null,
    val passwordCap: SiloCapability? = null,
    val importCap: SiloCapability? = null,
    val imports: List<HistoryImportRun> = emptyList(),
    val webhooks: List<WebhookConnection>? = null,
    val connection: PlaybackConnectionInfo? = null,
    val libraries: List<UserLibrary> = emptyList(),
    val profiles: List<Profile> = emptyList(),
    /** The server gave no answer: what the page says about it is what it said last. */
    val gone: Boolean = false,
)

/** What the server last said on each page, so a page opens drawn and a lost link greys it instead of emptying it. */
internal object SettingsMemo {
    val values = java.util.concurrent.ConcurrentHashMap<String, Map<String, JsonElement>>()
    val pages = java.util.concurrent.ConcurrentHashMap<String, PageData>()
}

/** True when [t] means nobody answered, rather than a server that has no such thing. */
internal fun noAnswer(t: Throwable): Boolean = t !is app.aurora.silo.SiloException || t.isOffline || t.status >= 500 || t.status == 401 || t.status == 429

/** Silo settings each page shows, when the server knows them. */
private fun keysOf(id: String): List<String> = when (id) {
    FIND_SETTING -> SettingsPages.searched.flatMap(::keysOf)
    "playback" -> listOf(SettingKeys.QUALITY, SettingKeys.MAX_BITRATE, SettingKeys.AUTO_NEXT, SettingKeys.NEXT_PROMPT, SettingKeys.SKIP_BACK, SettingKeys.SKIP_FORWARD,
        ServerFeatures.SKIP_MODE, ServerFeatures.SKIP_RECAP, ServerFeatures.SKIP_CREDITS)
    "language" -> listOf(SettingKeys.AUDIO_LANG, SettingKeys.SUB_MODE, SettingKeys.SUB_LANG, SettingKeys.FORCED, SettingKeys.METADATA_LANG)
    "title-pages" -> listOf(SettingKeys.TITLE_ART)
    "home-screen" -> listOf(SettingKeys.NEW_FIRST)
    "libraries" -> listOf(SettingKeys.HIDDEN_LIBRARIES)
    "personalize" -> listOf(SettingKeys.AUTO_REQUEST)
    else -> SettingsPages.hubs.firstOrNull { it.id == id }?.pages.orEmpty().flatMap(::keysOf)
}

/** Reads [keys] in one call; an older server refuses a batch with a key it doesn't know, so then one at a time. Throws when nobody answers. */
internal suspend fun readSettings(c: Catalog, keys: List<String>): Map<String, JsonElement> {
    if (keys.isEmpty()) return emptyMap()
    return try { c.profileSettings(keys) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
        if (noAnswer(e)) throw e
        keys.mapNotNull { k -> try { c.profileSettings(listOf(k))[k]?.let { k to it } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { if (noAnswer(e)) throw e; null } }.toMap()
    }
}

/** Pages made of the server's own lists. They ask it one plain question first, because most of those lists come back empty when nobody answers. */
private val SERVED = setOf("devices", "connect-apps", "watch-providers", "webhook-sync", "history-import", "notifications", "your-data", "profiles", "account", "sessions", "libraries")

private suspend fun loadPage(id: String, c: Catalog, household: suspend () -> List<Profile>): PageData {
    // A group holds what its pages hold.
    val pages = SettingsPages.hubs.firstOrNull { it.id == id }?.pages ?: listOf(id)
    if (pages.any { it in SERVED }) c.profiles()
    return pages.fold(PageData(loading = false)) { d, p -> fillPage(d, p, c, household) }
}

private suspend fun fillPage(d: PageData, id: String, c: Catalog, household: suspend () -> List<Profile>): PageData {
    suspend fun <T> safe(v: T, f: suspend () -> T): T = try { f() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { if (id in SERVED && noAnswer(e)) throw e; v }
    return when (id) {
        "playback" -> d.copy(connection = safe(null) { c.playbackConnection() })
        "devices" -> d.copy(devices = safe(emptyList()) { c.devices() })
        "libraries", FIND_SETTING -> d.copy(libraries = safe(emptyList()) { c.allLibraries() })
        "connect-apps" -> d.copy(connect = safe(null) { c.connectInfo() }, identities = safe(emptyList()) { c.identities() })
        "watch-providers" -> d.copy(providers = safe(emptyList()) { c.watchProviders().map { p -> p to runCatching { c.providerConnection(p.key) }.getOrNull() } })
        "webhook-sync" -> d.copy(webhooks = safe(null) { c.webhookConnections() })
        "history-import" -> d.copy(importCap = safe(null) { c.historyImportCapability() }, imports = safe(emptyList()) { c.historyImports() })
        "notifications" -> d.copy(alerts = safe(null) { c.notificationPrefs() }, email = safe(null) { c.emailPrefs() })
        "your-data" -> d.copy(exportCap = safe(null) { c.profileExportCapability() })
        "profiles" -> d.copy(profiles = safe(emptyList()) { household() })
        "account" -> d.copy(passwordCap = safe(null) { c.passwordCapability() }, identities = safe(emptyList()) { c.identities() })
        "sessions" -> d.copy(sessionsCap = safe(null) { c.sessionsCapability() }, sessions = safe(emptyList()) { c.loginSessions() })
        else -> d
    }
}

/** A short list of things to do with one device, sign-in or service. */
private class Actions(val title: String, val options: List<Pair<String, String>>, val run: (String) -> Unit)

/**
 * One of Silo's Settings pages on the TV. What the TV can change, it changes, saved on
 * Silo so the web app and other devices agree. What needs typing or a browser, such as
 * a password or an import's server address, names the web page that does it.
 */
@Composable
fun SettingsPageScreen(id: String) {
    if (id == FIND_SETTING) return FindSetting()
    if (id == HIDDEN_TITLES) return HiddenTitles()
    app.aurora.tv.ui.theme.SkyBox {
        Box(Modifier.fillMaxSize().calm())
        SettingsPageContent(id, start = G.contentX - 16.dp, width = 928.dp - G.contentX, full = true, first = remember { FocusRequester() })
    }
}

/** The id of the page of titles marked Not interested, each a press away from coming back. */
internal const val HIDDEN_TITLES = "hidden-titles"

@Composable
private fun HiddenTitles() {
    app.aurora.tv.ui.theme.SkyBox {
        Column(Modifier.fillMaxSize().padding(top = G.safeTop + 8.dp)) {
            T("Not interested", Type.page, Modifier.padding(start = G.contentX))
            Gap(h = 4.dp)
            T("Hold OK on a title to bring it back to your recommendations.", Type.meta, Modifier.padding(start = G.contentX, bottom = 8.dp))
            Box(Modifier.weight(1f).fillMaxWidth()) { HiddenGrid() }
        }
    }
}

/** Type a word, press the setting. The keys stand left as on Search, and each result changes right here. */
@Composable
private fun FindSetting() {
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    val keys = remember { FocusRequester() }
    app.aurora.tv.ui.theme.SkyBox {
        Box(Modifier.fillMaxSize().calm())
        Column(Modifier.padding(start = G.contentX, top = G.safeTop + 8.dp).width(260.dp)) {
            SearchField(query, "Find a setting")
            Gap(h = 12.dp)
            SearchKeys(onKey = { if (query.length < 30) query += it }, onDelete = { query = query.dropLast(1) }, onClear = { query = "" }, first = keys)
        }
        SettingsPageContent(FIND_SETTING, start = G.contentX + 276.dp, width = 912.dp - G.contentX - 276.dp, full = false, first = remember { FocusRequester() }, query = query)
    }
    LaunchedEffect(Unit) { keys.focusSoon() }
}

/**
 * The rows of one Settings page, with the panels they open. [start] and [width] place the
 * list; the panels cover the whole area. [full] is the page on its own: its section shows
 * above the title and focus starts on the first row. In the Settings tab, [onBack] returns
 * focus to the page's name on the left.
 */
@Composable
internal fun SettingsPageContent(
    id: String, start: androidx.compose.ui.unit.Dp, width: androidx.compose.ui.unit.Dp, full: Boolean,
    first: FocusRequester, onBack: (() -> Unit)? = null, query: String = "",
    /** The row the remote stands on, or stood on when it opened another page: Back lands there again. */
    spot: androidx.compose.runtime.MutableState<String?> = androidx.compose.runtime.saveable.rememberSaveable(id) { mutableStateOf(null) },
) {
    val hub = SettingsPages.hubs.firstOrNull { it.id == id }
    if (hub == null && id != FIND_SETTING && id !in SettingsPages.byId) return
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val s = graph.settings
    val c = graph.catalog
    // The page opens on what the server said last time, for this profile, then asks again.
    val memo = "$id|${graph.store.profile?.id}|${graph.demo}"
    var remote by remember(memo) { mutableStateOf(SettingsMemo.values[memo].orEmpty()) }
    var data by remember(memo) { mutableStateOf(SettingsMemo.pages[memo]?.copy(loading = true) ?: PageData()) }
    var reload by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<Choice?>(null) }
    var actions by remember { mutableStateOf<Actions?>(null) }
    var auth by remember { mutableStateOf<Pair<WatchProvider, ProviderDeviceAuth>?>(null) }
    var server by remember { mutableStateOf(false) }
    var about by remember { mutableStateOf(false) }
    var phone by remember { mutableStateOf<SRow.Go?>(null) }
    var phoneAt by remember { mutableStateOf("") }
    var pinFor by remember { mutableStateOf<Profile?>(null) }
    var offer by remember { mutableStateOf<Profile?>(null) }
    var update by remember { mutableStateOf(false) }
    var kidsPin by remember { mutableStateOf(false) }
    var scoreKey by remember { mutableStateOf(false) }
    var listFocused by remember { mutableStateOf(false) }
    // Bumped on each change so the page shows local settings as they now stand.
    var tick by remember { mutableIntStateOf(0) }
    // Whether Android has compiled this copy of the app. Null until it says so, and where it never does.
    val compiled by androidx.compose.runtime.produceState<Boolean?>(null, id) { if (id == "speed") value = app.aurora.tv.update.CompilePlan.compiled() }
    val life = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    if (onBack != null) BackHandler(enabled = listFocused && FocusTrail.panels == 0) { onBack() }

    LaunchedEffect(id, reload, graph.store.profile?.id) {
        graph.loadFeatures()
        data = data.copy(loading = true)
        try {
            val read = readSettings(c, keysOf(id)); val page = loadPage(id, c) { graph.household() }
            remote = read; data = page
            // The search looks at every page: what only the server knows joins one page at a time, while you type.
            if (id == FIND_SETTING) (SettingsPages.searched - "libraries").filter { it in SERVED }.forEach { p -> data = try { fillPage(data, p, c) { graph.household() } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { data } }
            SettingsMemo.values[memo] = read; SettingsMemo.pages[memo] = data
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { data = data.copy(loading = false, gone = true) }
    }

    fun failed() = Toast.show("Couldn’t reach your server. Nothing was changed.")

    /**
     * Changes a setting this Fire TV keeps and the server keeps too. It applies at once. When the
     * server can't be told, [undo] puts the old value back and a line says so.
     */
    fun both(title: String, undo: () -> Unit, after: () -> Unit = {}, tell: suspend () -> Unit) {
        scope.launch {
            try { tell(); after() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
                undo(); tick++
                Toast.show("Couldn’t reach your server. \u201c$title\u201d is as it was.")
            }
        }
    }

    /** Saves a Silo setting for the profile and clears this Fire TV's own copy, so the new value applies here. */
    fun save(key: String, v: JsonElement, undo: () -> Unit = {}, after: () -> Unit = {}) {
        val before = remote
        remote = remote + (key to v)
        scope.launch {
            runCatching {
                c.saveProfileSetting(key, v)
                if (key in SettingKeys.deviceScoped) runCatching { c.clearDeviceSetting(key) }
            }.onSuccess { after(); graph.settingSaved(key) }.onFailure { remote = before; undo(); tick++; failed() }
        }
    }

    /** A row for a Silo setting, shown only when the server knows the key. A value the list lacks shows as it is. */
    fun remotePick(key: String, title: String, help: String, options: List<Pair<JsonElement, String>>, also: (JsonElement) -> Unit = {}): SRow? {
        fun named(v: JsonElement) = options.firstOrNull { it.first.toString() == v.toString() }?.second ?: if (v is JsonPrimitive) v.content else v.toString()
        if (data.gone) return SRow.Off(title, help, remote[key]?.let(::named) ?: "", key)
        // Not read yet: the row holds its place, so nothing jumps when the answer comes.
        val v = remote[key] ?: return if (data.loading) SRow.Off(title, help, "\u2026", key) else null
        val cur = v.toString()
        val opts = options.map { it.first.toString() to it.second }
        val shown = if (opts.any { it.first == cur }) opts else listOf(cur to (if (v is JsonPrimitive) v.content else cur)) + opts
        return SRow.Pick(Choice(key, title, help, shown, cur) { pick ->
            val el = options.firstOrNull { it.first.toString() == pick }?.first ?: return@Choice
            save(key, el) { also(el) }
        })
    }

    /** A server's on or off, said in the three words the intros have. "Never" is this Fire TV's own. */
    fun skipPick(key: String, title: String, help: String, mine: String, set: (String) -> Unit): SRow? {
        val word = { v: String -> SKIPS.first { it.first == v }.second }
        val server = remote[key]
        val now = when { mine == "never" -> "never"; server?.toString() == "true" -> "auto"; else -> "ask" }
        if (data.gone) return SRow.Off(title, help, server?.let { word(now) } ?: "", key)
        if (server == null) return if (data.loading) SRow.Off(title, help, "\u2026", key) else null
        return SRow.Pick(Choice(key, title, help, SKIPS, now) { pick -> save(key, JsonPrimitive(pick == "auto")) { set(pick); tick++ } })
    }

    val onOff = listOf("on" to "On", "off" to "Off")
    fun b(v: Boolean) = if (v) "on" else "off"
    fun local(key: String, title: String, help: String, options: List<Pair<String, String>>, current: String, set: (String) -> Unit) =
        SRow.Pick(Choice(key, title, help, options, current) { set(it); tick++ })
    val yes = JsonPrimitive(true)
    val no = JsonPrimitive(false)
    fun langs(none: String) = listOf<Pair<JsonElement, String>>(JsonNull to none) + LANGUAGES.map { JsonPrimitive(it.first) to it.second }
    val f = graph.features

    fun playsOn(): Boolean = s.nextCountdown > 0 && (remote[SettingKeys.AUTO_NEXT] as? JsonPrimitive)?.content != "false"

    /**
     * One switch for autoplay, for the profile on every device. A server that knows no such setting has it
     * kept here instead. An app of an earlier release said Off with a countdown of 0: On clears that too.
     */
    fun autoNext(): SRow {
        val title = "Play the next episode"
        val help = "On starts the next episode by itself after a short countdown. Off waits for you to press OK."
        if (data.gone) return SRow.Off(title, help, if (playsOn()) "On" else "Off", SettingKeys.AUTO_NEXT)
        return SRow.Pick(Choice(SettingKeys.AUTO_NEXT, title, help, onOff, b(playsOn())) { v ->
            val on = v == "on"
            val was = s.nextCountdown
            if (SettingKeys.AUTO_NEXT !in remote) { s.nextCountdown = if (on) 10 else 0; tick++; return@Choice }
            if (on && was == 0) s.nextCountdown = 10
            save(SettingKeys.AUTO_NEXT, JsonPrimitive(on), undo = { s.nextCountdown = was })
        })
    }

    // Reading tick here rebuilds the rows after a local setting changes.
    if (tick < 0) return
    fun rowsOf(id: String): List<SRow> = buildList {
        val page = SettingsPages.byId.getValue(id)
        // What needs a browser opens there: OK shows a code for the phone, and the address for a computer.
        fun web(title: String, help: String, path: String = page.web): SRow.Go { var row: SRow.Go? = null; return SRow.Go(title, help, "On your phone") { phoneAt = path; phone = row }.also { row = it } }
        when (id) {
            "playback" -> {
                remotePick(SettingKeys.QUALITY, "Preferred quality", "Where each title starts. Auto picks the best your Fire TV and connection carry. The player’s quality menu changes one title.",
                    listOf(JsonPrimitive("auto") to "Auto", JsonPrimitive("original") to "Original file", JsonPrimitive("2160p") to "4K", JsonPrimitive("1080p") to "1080p",
                        JsonPrimitive("720p") to "720p", JsonPrimitive("480p") to "480p"))?.let(::add)
                remotePick(SettingKeys.MAX_BITRATE, "Maximum bitrate", "Auto never asks for more than this. For a slow or shared link.",
                    listOf(JsonNull to "No limit") + listOf(80_000, 40_000, 20_000, 12_000, 8_000, 4_000, 2_000).map { JsonPrimitive(it) to kbpsText(it) })?.let(::add)
                if (f.bufferingSetting) add(SRow.Pick(Choice("buffer", "Lower quality when buffering", "On Auto, when playback keeps stopping to load. A quality you pick in the player stays.",
                    listOf("always" to "Always", "ask" to "Ask first", "never" to "Never"), f.bufferingMode) { graph.setBufferingMode(it) }))
                add(SRow.Head("Skipping"))
                add(remotePick(ServerFeatures.SKIP_MODE, "Skip intros", "Ask shows a Skip intro button. Always skips by itself.",
                    listOf(JsonPrimitive("ask") to "Ask", JsonPrimitive("always") to "Always", JsonPrimitive("never") to "Never")) { v ->
                    s.skipIntro = if ((v as? JsonPrimitive)?.content == "always") "auto" else "ask"
                } ?: local("intro", "Skip intros", "Ask shows a Skip intro button. Always skips by itself.", listOf("ask" to "Ask", "auto" to "Always"), s.skipIntro) { s.skipIntro = it })
                skipPick(ServerFeatures.SKIP_RECAP, "Skip recaps", "Ask shows a Skip recap button. Always skips by itself. Never shows nothing.", s.skipRecap) { s.skipRecap = it }?.let(::add)
                    ?: add(local("recap", "Skip recaps", "Ask shows a Skip recap button. Always skips by itself. Never shows nothing.", SKIPS, s.skipRecap) { s.skipRecap = it })
                skipPick(ServerFeatures.SKIP_CREDITS, "Skip credits", "Always jumps past the credits of films and episodes with no scene after them. Never shows no button.", s.skipCredits) { s.skipCredits = it }?.let(::add)
                remotePick(SettingKeys.SKIP_BACK, "Rewind interval", "How far one press of Rewind, or of Left on the remote, goes back.", listOf(5, 10, 15, 30, 45, 60, 90).map { JsonPrimitive(it) to "$it seconds" })?.let(::add)
                remotePick(SettingKeys.SKIP_FORWARD, "Fast-forward interval", "How far one press of Fast-forward, or of Right on the remote, goes ahead.", listOf(5, 10, 15, 30, 45, 60, 90).map { JsonPrimitive(it) to "$it seconds" })?.let(::add)
                add(SRow.Head("Next episode"))
                add(autoNext())
                remotePick(SettingKeys.NEXT_PROMPT, "Offer next episode", "How long before the end the next episode is offered. An episode with marked credits offers it as they start.",
                    listOf(0 to "At the end", 10 to "10 seconds before", 20 to "20 seconds before", 30 to "30 seconds before", 45 to "45 seconds before", 60 to "1 minute before", 90 to "90 seconds before", 120 to "2 minutes before")
                        .map { JsonPrimitive(it.first) to it.second })?.let(::add)
                if (playsOn()) add(local("next", "Count down for", "How long the countdown runs before the next episode starts on this Fire TV.",
                    listOf("5" to "5 seconds", "10" to "10 seconds", "20" to "20 seconds"), s.nextCountdown.coerceAtLeast(5).toString()) { s.nextCountdown = it.toInt() })
                add(local("credits", "Keep credits full screen", "Credits keep playing at full size, with Next Episode in the corner. For post-credit scenes and the music.", onOff, b(s.keepCredits)) { s.keepCredits = it == "on" })
                add(local("stinger", "Credit scene notes", "At the credits, a note says when the film holds a scene during or after them.", onOff, b(s.stingerNotes)) { s.stingerNotes = it == "on" })
                add(local("intermission", "Intermission", "Films of two and a half hours or more offer a ten-minute break at the halfway point.", onOff, b(s.intermission)) { s.intermission = it == "on" })
                add(local("moments", "Moments", "A Moments button in the player saves the place you are at, to find again from the time line, the title’s page and the Lounge. Moments are kept on this Fire TV.", onOff, b(s.moments)) { s.moments = it == "on" })
                add(local("lines", "Find a line", "Search what was said and jump to it, from the Moments button in the player. It needs subtitles with words, which the app reads from your server.", onOff, b(s.findLines)) { s.findLines = it == "on" })
                add(local("filmend", "Rating page after a film", "When a film ends: rate it, and see a second feature picked to follow it. When a series runs out: what else you have on the go.", onOff, b(s.filmEndPage)) { s.filmEndPage = it == "on" })
                add(local("peek", "Subtitles after a jump back", "With subtitles off, a jump back shows them until you reach the point you left. For the line you missed.", onOff, b(s.subsOnSkipBack)) { s.subsOnSkipBack = it == "on" })
                add(local("foreign-subs", "Subtitles for foreign sound", "Turns subtitles on when a title’s sound is not in your language. Off chosen in the player stays off for that film or series.", onOff, b(s.subsForForeignAudio)) { s.subsForForeignAudio = it == "on" })
                add(local("house", "Cinema name", "The name on the curtain before a film starts.",
                    app.aurora.silo.lounge.House.choices.map { c -> c to (app.aurora.silo.lounge.House.name(c, graph.store.profile?.name) ?: "Off") }, s.cinemaName) { s.cinemaName = it })
                add(local("still", "Ask “Still watching?”", "After this long with no button pressed. Saves the server work if you fall asleep.",
                    listOf("2" to "After 2 hours", "4" to "After 4 hours", "8" to "After 8 hours", "0" to "Never"), s.stillWatchingHours.toString()) { s.stillWatchingHours = it.toInt() })
                add(local("still-count", "Ask after episodes in a row", "Counts episodes that start by themselves with no button pressed. Any press starts the count again.",
                    app.aurora.silo.lounge.StillWatching.counts.map { it.toString() to if (it == 0) "Off" else "After $it episodes" }, s.stillWatchingEpisodes.toString()) { s.stillWatchingEpisodes = it.toInt() })
                add(local("still-bed", "Ask once at bedtime", "One question a night: at the first episode change after this time, when the remote has been quiet for 20 minutes.",
                    app.aurora.silo.lounge.StillWatching.bedtimes.map { it.toString() to app.aurora.silo.lounge.StillWatching.bedtimeLabel(it) }, s.stillWatchingBedtime.toString()) { s.stillWatchingBedtime = it.toInt() })
                add(local("rewind", "Go back on resume", "Resume a few seconds early, so you catch the line you stopped on.",
                    listOf("0" to "Off", "5" to "5 seconds", "10" to "10 seconds", "30" to "30 seconds"), s.resumeRewind.toString()) { s.resumeRewind = it.toInt() })
                add(local("version", "Default version", "Which file plays when a title has several. Best is the sharpest this television shows. 1080p at most plays 4K only when there is nothing else. Smallest uses the least data. To pick one by hand, open a title, then More, then Version.",
                    app.aurora.silo.lounge.VersionPick.choices.map { (k, said) -> k to if (k == app.aurora.silo.lounge.VersionPick.BEST) "Best for this TV" else said }, s.versionDefault) { s.versionDefault = it })
                add(local("thin-line", "When the line is too slow", "A 4K file sometimes needs more than your connection brings, and the film then stops to load. With a lighter file of the same film on your server, this decides which one plays. A version picked by hand always wins.",
                    app.aurora.silo.lounge.VersionPick.lines, s.thinLine) { s.thinLine = it })
                add(local("own-sound", "Decode lossless sound", "A Fire TV has no decoder for Dolby TrueHD and DTS-HD. On, the app decodes them, so such a film starts faster and jumps at once. A receiver that takes these formats still gets them untouched. Off, your server converts the sound to stereo.",
                    onOff, b(s.ownSound)) { s.ownSound = it == "on" })
                add(local("rate", "Match frame rate", "Switches the TV to the film’s own frame rate, so pans stay smooth. The screen blanks for a second when it switches.",
                    listOf("off" to "Off", "rate" to "Frame rate", "rate_res" to "Frame rate and resolution"), s.matchFrameRate) { s.matchFrameRate = it })
                add(SRow.Head("Connection"))
                val sp = graph.speed
                add(SRow.Go("Test connection speed",
                    graph.speedError ?: sp?.let { app.aurora.silo.speedVerdict(it.kbps) + (graph.speedTogether?.let { two -> " " + app.aurora.silo.togetherText(it.kbps, two) } ?: "") } ?: "Measures the link to your Silo server. Auto quality uses it to pick between 4K and a smaller stream.",
                    when { graph.speedTesting -> "Testing"; sp != null -> (if (sp.lowerBound) "Over " else "") + app.aurora.silo.speedText(sp.kbps); else -> "Start" }) { graph.testSpeed(true) })
                data.connection?.learnedLimit?.takeIf { it.kbps > 0 }?.let { l ->
                    add(SRow.Go("Limit learned from buffering", "Auto stays under ${kbpsText(l.kbps)} on this link" +
                        (seenWhen(l.expiresAt)?.let { w -> " until ${w.removePrefix("on ")}" } ?: "") + ". Press OK to forget it and aim high again.", "Forget") {
                        scope.launch {
                            runCatching { c.resetLearnedLimit() }.onSuccess { Toast.show("Forgotten. Auto aims for full quality again."); reload++ }.onFailure { failed() }
                        }
                    })
                }
                add(SRow.Go("About this Fire TV", "Decoders, HDR, sound, display modes and server reply time. Why a file transcodes.", "") { about = true })
            }
            "language" -> {
                remotePick(SettingKeys.AUDIO_LANG, "Audio language", "Silo picks this audio track when a title has it.", langs("Original language"))?.let(::add)
                remotePick(SettingKeys.SUB_MODE, "Subtitles", "Automatic turns them on when the audio isn’t in your subtitle language.",
                    listOf(JsonPrimitive("auto") to "Automatic", JsonPrimitive("always") to "Always on", JsonPrimitive("off") to "Off"))?.let(::add)
                remotePick(SettingKeys.SUB_LANG, "Subtitle language", "The language Silo looks for first.", langs("Same as audio"))?.let(::add)
                remotePick(SettingKeys.FORCED, "Forced subtitles", "Lines for foreign speech and signs in a film that is otherwise in your language.", listOf(yes to "Show", no to "Hide"))?.let(::add)
                remotePick(SettingKeys.METADATA_LANG, "Language of titles", "The language of titles, descriptions and artwork, when Silo has it.", langs("Server default"))?.let(::add)
                if (remote.isEmpty() && !data.loading && !data.gone) add(SRow.Fact("Languages", "This server keeps no language settings for profiles. The player’s audio and subtitle menus still work.", ""))
                add(SRow.Head("Look"))
                add(SRow.Go("Subtitle style", "Size, font, colour, background and position.", "", opens = true) { nav.go(Route.SubtitleStyle) })
            }
            "devices" -> {
                if (data.devices.isEmpty() && !data.loading && !data.gone) add(SRow.Fact("No devices yet", "Devices show here once they play something on this profile.", ""))
                data.devices.forEach { d ->
                    val bits = listOfNotNull(d.platform.takeIf { it.isNotBlank() }, seenWhen(d.lastSeenAt)?.let { "Last used $it" },
                        if (d.changedCount > 0) "${d.changedCount} setting${if (d.changedCount == 1) "" else "s"} of its own" else "Uses the profile’s settings")
                    // The dot stays with the words before it: a line never begins with one.
                    add(SRow.Go(d.shownName, bits.joinToString("\u00A0· "), if (d.current) "This Fire TV" else "") {
                        actions = Actions(d.shownName, buildList {
                            if (d.changedCount > 0) add("reset" to "Use the profile’s settings here")
                            if (!d.current) add("remove" to "Forget this device")
                            add("rename" to "Rename on the web")
                        }) { v ->
                            when (v) {
                                "rename" -> Toast.show("Rename devices at ${webAddress(graph.store.server, page.web)}")
                                else -> scope.launch {
                                    runCatching { if (v == "reset") c.resetDeviceSettings(d.id) else c.removeDevice(d.id) }
                                        .onSuccess {
                                            Toast.show(if (v == "reset") "${d.shownName} now uses the profile’s settings" else "${d.shownName} forgotten")
                                            if (d.current) graph.settingSaved("")
                                            reload++
                                        }.onFailure { Toast.show(it.message ?: "Couldn’t change that. Try again.") }
                                }
                            }
                        }
                    })
                }
            }
            "interface" -> {
                add(local("titles", "Titles under posters", "Shows each title’s name under its poster in All Films, All Series, filters and lists.", onOff, b(s.posterTitles)) { s.posterTitles = it == "on" })
                add(local("facts", "Facts on Home and title pages", "One line: year, length, rating and one score. Everything adds all scores, your match, moods and the cast. Details on a title page always has it all.",
                    listOf("line" to "One line", "all" to "Everything"), if (s.fullFacts) "all" else "line") { s.fullFacts = it == "all" })
                add(local("scores", "Critic and audience scores", "IMDb, Rotten Tomatoes and Metacritic on the billboard and title pages, when Silo has them.", onOff, b(s.showScores)) { s.showScores = it == "on" })
                add(local("cardscore", "Score on cards", "Draws one score on every poster and card. Best available takes IMDb, then the Tomatometer, then TMDB. A title your server has no score for shows none. Children’s profiles never show scores.",
                    listOf("off" to "Off", "imdb" to "IMDb", "rt" to "Rotten Tomatoes", "best" to "Best available"), s.scoreOnCards) { s.scoreOnCards = it })
                add(local("ribbons", "Ribbons on posters", "A few words on a series: New episode, Returns 12 Jan, Ended or Cancelled. From what Silo knows of the series and its calendar.", onOff, b(s.posterRibbons)) { s.posterRibbons = it == "on" })
                add(SRow.Go("Look", "The colours, letters and scenery of the whole app: " + app.aurora.silo.look.Looks.adults.dropLast(1).joinToString(", ") { it.name } + " and " + app.aurora.silo.look.Looks.adults.last().name + ". Stand on one to try it on.",
                    app.aurora.silo.look.Looks.adult(s.look).name, opens = true) { nav.go(Route.Looks(kids = false)) })
                add(SRow.Go("Your picture", "The face beside your name on this Fire TV: a singer, a fox, a dragon and nine more, or your letter.",
                    app.aurora.silo.look.DrawnFaces.of(s.drawn[graph.store.profile?.id])?.name ?: "Letter", opens = true) { nav.go(Route.Faces) })
                add(local("lift", "Pages open from the card", "A title’s page grows out of the card you pressed, and folds back into it on Back. Off, pages fade. Reduce motion switches this off too.", onOff, b(s.pageLift)) {
                    s.pageLift = it == "on"; app.aurora.tv.ui.nav.Lift.on = s.pageLift
                })
                add(local("colour", "Colour from artwork", "The glow round a poster in focus, the side menu’s marker and the northern light take the colour of that poster. Only in Aurora and Classic: the other looks keep a light of their own.", onOff, b(s.artColour)) {
                    s.artColour = it == "on"; app.aurora.tv.ui.theme.Aura.on = s.artColour
                })
                add(local("logos", "Logos and faces", "Networks, studios and kids’ makers show their official logo, in white to match their tile, and each director shows a portrait. Logos load from TMDB, portraits from your server. Off keeps every name in type.", onOff, b(s.brandLogos)) { s.brandLogos = it == "on" })
                add(local("season", "Seasonal touches", "Snow in the Lounge in December. The advent calendar hangs either way.", onOff, b(s.seasonal)) { s.seasonal = it == "on" })
                add(local("duel-series", "Series in Poster Duels", "Poster Duels in the Lounge asks about series you have finished as well as films.", onOff, b(s.duelSeries)) { s.duelSeries = it == "on" })
                add(local("ok", "OK on a title", "Open its page to check scores and languages first, or start it at once. The Play key always plays.",
                    listOf("details" to "Open the title page", "play" to "Play at once"), s.okAction) { s.okAction = it })
                add(SRow.Go("Kids mode", "A Home made for a child. Nothing above the age you choose, and no horror.",
                    if (graph.kids) "On" else "Off", opens = true) { nav.go(Route.KidsSetup) })
                add(SRow.Go("Grown-ups’ PIN", if (s.kidsPin.isEmpty()) "Four digits that stand before every way out of Kids mode on this TV. Without one a sum asks, and an older child solves that." + (if (graph.kids) " $PIN_OUTSIDE" else "") else "Stands before every way out of Kids mode, for every child on this TV. Your Silo password clears it.",
                    if (s.kidsPin.isEmpty()) "Not set" else "Set", id = "kidspin") { if (graph.kids) Toast.show(PIN_OUTSIDE) else kidsPin = true })
                add(SRow.Go("Simple mode", "Big cards, no menus, and OK plays at once. For small children, or anyone who wants less. A PIN leaves it.", if (s.simpleMode) "On" else "Off", opens = true) { nav.go(Route.SimpleSetup) })
                add(web("Menu and card buttons", "The web app’s menu order and card buttons. The Fire TV keeps its own side menu."))
            }
            LightsAsk.PAGE -> addAll(lightsRows(graph) { tick++ })
            "mdblist" -> {
                val key = s.mdbKey
                add(SRow.Go("MDBList key", "MDBList gathers scores from eleven sites. It asks for a key of your own: free, at mdblist.com, good for 1,000 requests a day. With it you also sort and filter by any of them. This TV asks for each title page you open, and for a hundred titles at once in a list, and keeps the answers for a week. " +
                    "For Japanese series it also asks AniList. Neither learns who you are on Silo. One key serves everyone on this TV.", if (key.isEmpty()) "Not set" else "Set", id = "mdbkey") { scoreKey = true })
                add(SRow.Head("Scores shown"))
                val chosen = app.aurora.silo.ScoreSource.chosen(s.scoreSources.takeIf { it != "all" })
                app.aurora.silo.ScoreSource.entries.forEach { src ->
                    add(local("score-${src.id}", src.long, if (key.isEmpty()) "Shows once a key is set, or when your server has this score." else "Shows on title pages, for every title that has one.", onOff, b(src in chosen)) { v ->
                        val now = if (v == "on") chosen + src else chosen - src
                        s.scoreSources = if (now.size == app.aurora.silo.ScoreSource.entries.size) "all" else app.aurora.silo.ScoreSource.save(now)
                    })
                }
            }
            "title-pages" -> {
                remotePick(SettingKeys.TITLE_ART, "Show title art", "The title’s logo over its artwork. Off sets the name in type.", listOf(yes to "On", no to "Off"))?.let(::add)
                add(local("theme", "Theme music", "Plays the title’s theme song softly while you read about it, when Silo has one.", onOff, b(s.themeMusic)) {
                    val was = s.themeMusic; s.themeMusic = it == "on"
                    both("Theme music", undo = { s.themeMusic = was }) { c.saveProfileSetting(SettingKeys.THEME_MUSIC, JsonPrimitive(it == "on")); c.clearDeviceSetting(SettingKeys.THEME_MUSIC) }
                })
                add(local("spoil", "Hide spoilers in episode lists", "Blurs stills and hides descriptions of episodes after the one you’re on. Saved on Silo too.", onOff, b(s.spoilerSafe)) {
                    val was = s.spoilerSafe; s.spoilerSafe = it == "on"
                    both("Hide spoilers in episode lists", undo = { s.spoilerSafe = was }, after = { graph.settingSaved(ServerFeatures.HIDE_IMAGES) }) {
                        c.saveProfileSetting(ServerFeatures.HIDE_IMAGES, JsonPrimitive(it == "on")); c.saveProfileSetting(ServerFeatures.HIDE_TEXT, JsonPrimitive(it == "on"))
                    }
                })
                add(local("ages", "Ages in the cast", "Under each name in Cast & Crew: how old they were here, and now. Paused, the cast also says what else of theirs you have watched.", onOff, b(s.castAges)) { s.castAges = it == "on" })
                add(local("verdict", "Verdict on title pages", "One word a title has earned from its scores, such as Acclaimed or Cult classic. Most titles have none.", onOff, b(s.titleVerdict)) { s.titleVerdict = it == "on" })
                add(local("awards", "Awards on title pages", "Oscar wins and nominations of a film, and a laurel on the people who won for it. From a list kept in the app, up to the ceremony of ${app.aurora.silo.discover.Laurels.newestYear}.", onOff, b(s.titleAwards)) { s.titleAwards = it == "on" })
                add(local("plots", "Hide film plots until watched", "Keeps the plot of a film you have not seen off its page and the billboard. Press OK on the hidden plot to read it.", onOff, b(s.hideFilmPlots)) { s.hideFilmPlots = it == "on" })
                add(local("epscores", "Episode scores", "On a series page: every episode’s score in a grid, the five best episodes, and each season’s average. From IMDb, and from TMDB where IMDb has none.", onOff, b(s.episodeScores)) { s.episodeScores = it == "on" })
                add(local("timeleft", "Time left", "A series page says how much is left to watch and, at your pace, the day you would finish. Cards you are part-way through say how long they still run.", onOff, b(s.seriesTimeLeft)) { s.seriesTimeLeft = it == "on" })
                add(local("previously", "Previously on", "Back to a series after three weeks away, the last three episodes you watched are shown before the next one starts.", onOff, b(s.previouslyOn)) { s.previouslyOn = it == "on" })
                add(local("tvmaze", "Check seasons against TVmaze", "Sends the series’ IMDb number to TVmaze to learn how many episodes each season has. Nothing else leaves this device. A season then says how many of its aired episodes you have, such as 11 of 13. Episode lists from TVmaze.", onOff, b(s.tvmazeCheck)) { s.tvmazeCheck = it == "on" })
                add(SRow.Pick(Choice("advice", "Show age advice", "Common Sense Media’s age, or MDBList’s, next to the rating. Advice from parents and critics, not a certificate.",
                    onOff, b(f.showAdvisoryAge)) { graph.setAdvisory(it == "on") }))
            }
            "accessibility" -> {
                val size = app.aurora.tv.ui.theme.TextSize.of(s.textSize)
                add(local("text", "Text size", "How large the letters are, everywhere in ${Brand.NAME}. Subtitles have a size of their own, under Subtitle style.",
                    app.aurora.tv.ui.theme.TextSize.entries.map { it.key to it.label }, size.key) { s.textSize = it; graph.dress() })
                add(local("contrast", "Stronger contrast", "Quiet words come up to full strength, lines stand out, and the ring round what you stand on is twice as thick.", onOff, b(s.strongContrast)) { s.strongContrast = it == "on"; graph.dress() })
                add(local("motion", "Reduce motion", "Nothing zooms, artwork stays still and previews wait for you. Also on when Fire TV’s own animations are off.", onOff, b(s.reduceMotion)) {
                    s.reduceMotion = it == "on"; Motion.refresh(context, s.reduceMotion)
                })
                add(local("saver", "Screensaver", "Artwork from your library after a while with no button pressed.",
                    listOf("2" to "After 2 minutes", "3" to "After 3 minutes", "5" to "After 5 minutes", "10" to "After 10 minutes", "0" to "Off"), s.screensaverMinutes.toString()) { s.screensaverMinutes = it.toInt() })
                add(SRow.Fact("Screen reader", "Hold Back and Menu together for two seconds. VoiceView then reads what you stand on. The same keys turn it off."))
                add(SRow.Fact("Screen magnifier", "Enlarges any part of the screen, in every app. Fire TV’s own Settings, Accessibility, Screen Magnifier."))
            }
            "home-screen" -> {
                add(SRow.Go("Home rows", "Hide rows you never use, add rows from your server’s gallery, make rows of your own and put your favourites first.", "", opens = true) { nav.go(Route.HomeRows) })
                add(local("opens", "Home opens on", "What you are watching puts the title in progress at the top with Resume in focus, so one press carries on. A pick for you shows your server’s featured title there.",
                    listOf("resume" to "What you are watching", "pick" to "A pick for you"), s.homeOpens) { s.homeOpens = it })
                add(local("tonight", "Tonight on Home", "A strip under Continue Watching with what is on air, a film for this evening and when it would end, today’s advent door, your saga and the Lounge’s games.", onOff, b(s.tonightStrip)) { s.tonightStrip = it == "on" })
                add(local("providers", "Providers on Home", "A row with the streaming services and channels your server holds titles from. Each opens as a page in its own colours, films and series together.", onOff, b(s.providerRow)) { s.providerRow = it == "on" })
                add(local("shelf", "New arrivals as posters", "Home shows what is new on your server as a shelf of posters. Every other row keeps its wide cards. Off: wide cards all the way down.", onOff, b(s.posterShelf)) { s.posterShelf = it == "on" })
                add(local("next-film", "Your next film", "A Home row with the next film of each saga you are part of the way through. Hold OK on a film to drop its saga from the row.", onOff, b(s.nextFilmRow)) { s.nextFilmRow = it == "on"; graph.forgetHome() })
                add(local("merge", "One Continue Watching row", "Titles you are part of the way through and the next episodes of your series, together. Off keeps Next Up as a row of its own.", onOff, b(s.mergeRows)) {
                    val was = s.mergeRows; s.mergeRows = it == "on"
                    both("One Continue Watching row", undo = { s.mergeRows = was }) { c.saveProfileSetting(SettingKeys.NEXT_UP_MODE, JsonPrimitive(if (it == "on") "combined" else "separate")) }
                })
                remotePick(SettingKeys.NEW_FIRST, "New episodes first in Next Up", "Episodes that just came out go ahead of ones you left waiting.", listOf(no to "Off", yes to "On"))?.let(::add)
                add(local("hide", "Hide watched titles in rows", "Finished films and series drop out of Home and genre rows. Continue Watching stays.", onOff, b(s.hideWatched)) {
                    val was = s.hideWatched; s.hideWatched = it == "on"
                    both("Hide watched titles in rows", undo = { s.hideWatched = was }, after = { graph.settingSaved(SettingKeys.HIDE_WATCHED) }) { c.saveProfileSetting(SettingKeys.HIDE_WATCHED, JsonPrimitive(it == "on")) }
                })
                add(local("recs", "Recommendations on Home", "Adds Because You Watched rows to Home.", onOff, b(s.recsOnHome)) { s.recsOnHome = it == "on" })
                add(local("window", "What counts as new", "How far back New Episodes, New Releases and rows such as New on HBO look.",
                    listOf("30" to "Last 30 days", "90" to "Last 90 days", "180" to "Last 6 months", "365" to "Last year"), s.newWindowDays.toString()) { s.newWindowDays = it.toInt() })
                add(local("on-this-day", "On this day", "A Home row with the films and series that came out on today’s date in earlier years, and what you watched on it. It stands only on days with something to show.", onOff, b(s.onThisDay)) { s.onThisDay = it == "on" })
            }
            "libraries" -> {
                val hidden = SettingKeys.libraryIds(remote[SettingKeys.HIDDEN_LIBRARIES])
                if (SettingKeys.HIDDEN_LIBRARIES in remote) data.libraries.forEach { l ->
                    val off = l.id in hidden
                    add(SRow.Pick(Choice("lib:${l.id}", l.name, "Hidden libraries leave Films, Series, Categories and Home. Search still finds their titles.",
                        listOf("shown" to "Shown", "hidden" to "Hidden"), if (off) "hidden" else "shown") { v ->
                        val now = if (v == "hidden") hidden + l.id else hidden - l.id
                        if (now.size >= data.libraries.size) { Toast.show("Keep at least one library shown."); return@Choice }
                        save(SettingKeys.HIDDEN_LIBRARIES, SettingKeys.libraryIdsJson(now))
                    }))
                }
                add(local("foreign", "Foreign-language titles", "In their own category keeps them out of Films, Series, genres and Home’s rows. They wait under Foreign language in Categories, and in their own row. Search always finds them.",
                    listOf("apart" to "In their own category", "mixed" to "Mixed in everywhere"), if (s.foreignApart) "apart" else "mixed") { s.foreignApart = it == "apart" })
            }
            "personalize" -> {
                add(SRow.Go("Your taste", "What Silo has learned from your favourites, ratings and what you finish.", "", opens = true) { nav.go(Route.Taste) })
                add(SRow.Go("Pick favourites", "Tick well-known titles you love. Three or more start rows of your own on Home.", "", opens = true) { nav.go(Route.TasteSeed) })
                add(local("match", "Show match and why", "\"94% match\" and the reason for each pick, on the billboard and title pages. Worked out on this Fire TV from what you watch and rate.", onOff, b(s.showMatch)) { s.showMatch = it == "on" })
                if (f.hiddenList) add(SRow.Go("Not interested", "The titles you hid from your recommendations. Open the list to bring one back.", "", opens = true) { nav.go(Route.SettingsPage(HIDDEN_TITLES)) })
                remotePick(SettingKeys.AUTO_REQUEST, "Request titles I add to My List", "A title your server doesn’t have yet goes to Requests when you save it.", listOf(yes to "On", no to "Off"))?.let(::add)
            }
            "connect-apps" -> {
                val ci = data.connect
                if (ci == null && !data.loading && !data.gone) add(SRow.Fact("Other apps", "Your server offers no sign-in for other apps.", ""))
                ci?.let { info ->
                    val j = info.jellyfin
                    add(SRow.Fact("Jellyfin apps", if (j.enabled) "Add a server in any Jellyfin app with this address, then sign in as you do here." +
                        (if (j.serverName.isNotBlank()) " It shows as ${j.serverName}." else "") else "Your server owner hasn’t turned on sign-in for Jellyfin apps.",
                        if (j.enabled) j.publicUrl.removePrefix("https://").removePrefix("http://") else "Off"))
                    add(SRow.Fact("How to sign in", when {
                        info.account.password -> "Use your Silo username and password."
                        info.account.directory -> "Use your directory username" + (info.account.directoryUsername?.let { " ($it)" } ?: "") + " and password."
                        else -> "Set a password for other apps on the web first."
                    }, ""))
                }
                data.identities.forEach { add(SRow.Fact(it.providerName.ifBlank { "Linked sign-in" }, listOf(it.displayName, it.username, it.email).firstOrNull { s -> s.isNotBlank() }.orEmpty(), "Linked")) }
                add(web("App passwords and keys", "Make them on a computer, where you can copy them."))
            }
            "watch-providers" -> {
                if (data.providers.isEmpty() && !data.loading && !data.gone) add(SRow.Fact("No services", "Your server owner hasn’t added Trakt or other services yet.", ""))
                data.providers.forEach { (p, conn) ->
                    val on = conn?.connected == true
                    val help = if (on) listOfNotNull(conn?.username?.let { "Signed in as $it" }, seenWhen(conn?.lastInbound ?: conn?.lastOutbound)?.let { "synced $it" },
                        conn?.lastError?.takeIf { it.isNotBlank() }?.let { "Last error: $it" }).joinToString(" · ").ifBlank { "Connected" }
                    else "Keeps watched titles, ratings and your watchlist in step with ${p.name}."
                    add(SRow.Go(p.name, help, if (on) "Connected" else "Connect") {
                        if (!on) scope.launch {
                            runCatching { c.startProviderAuth(p.key) }.onSuccess { auth = p to it }.onFailure { Toast.show(it.message ?: "Couldn’t start. Try again.") }
                        } else actions = Actions(p.name, listOf("sync" to "Sync now", "disconnect" to "Disconnect")) { v ->
                            scope.launch {
                                runCatching { if (v == "sync") c.syncProvider(p.key) else { c.disconnectProvider(p.key); 0 } }
                                    .onSuccess { wait ->
                                        Toast.show(when { v != "sync" -> "${p.name} disconnected"; wait > 0 -> "Synced a moment ago. Try again in a minute."; else -> "Syncing with ${p.name}" })
                                        reload++
                                    }.onFailure { Toast.show(it.message ?: "Couldn’t reach your server. Try again.") }
                            }
                        }
                    })
                }
                add(web("What syncs", "Choose which way watched titles, ratings and lists go for each service."))
            }
            "webhook-sync" -> {
                val hooks = data.webhooks
                if (hooks == null && !data.loading && !data.gone) add(SRow.Fact("Main profile only", "The household’s main profile sets up webhook sync.", ""))
                hooks?.forEach { h ->
                    add(SRow.Fact(h.serverName.ifBlank { h.provider.replaceFirstChar { it.uppercase() } },
                        (h.lastError?.takeIf { it.isNotBlank() }?.let { "Last error: $it" } ?: seenWhen(h.lastReceived)?.let { "Last play received $it" } ?: "No plays received yet") +
                            " · " + h.provider.replaceFirstChar { it.uppercase() }))
                }
                if (hooks?.isEmpty() == true) add(SRow.Fact("No servers yet", "Send plays from Plex, Emby or Jellyfin to Silo, so watched titles agree.", ""))
                add(web("Add a server", "Needs the other server’s address and a token, so it’s done on a computer."))
            }
            "history-import" -> {
                val cap = data.importCap
                if (cap != null && !cap.on) add(SRow.Fact("Not available", "Your server owner hasn’t turned on history import.", ""))
                data.imports.forEach { r ->
                    add(SRow.Fact("${r.source.replaceFirstChar { it.uppercase() }} import", listOfNotNull(seenWhen(r.createdAt)?.let { "Started $it" },
                        "${r.matched} titles matched", r.unmatched.takeIf { it > 0 }?.let { "$it not found" }, r.error?.takeIf { it.isNotBlank() }).joinToString(" · "),
                        when (r.status) { "completed", "succeeded" -> "Done"; "failed" -> "Failed"; "canceled", "cancelled" -> "Stopped"; else -> if (r.terminal) "Done" else "Running" }))
                }
                if (cap?.on == true) add(web("Start an import", "Needs the other server’s address and your password there, so it’s done on a computer."))
            }
            "notifications" -> {
                data.alerts?.let { a ->
                    add(SRow.Pick(Choice("alerts", "Alerts on this TV", "New episodes of series you watch, and requests that arrive, in Notifications.",
                        listOf("all" to "All alerts", "requests" to "Requests only", "off" to "Off"),
                        when { !a.enabled -> "off"; a.notifyNextUp -> "all"; else -> "requests" }) { v ->
                        val before = data
                        data = data.copy(alerts = NotificationPrefs(v != "off", v == "all"))
                        scope.launch {
                            runCatching { c.setNotificationPrefs(v != "off", v == "all") }
                                .onSuccess { p -> p?.let { data = data.copy(alerts = it) } }
                                .onFailure { data = before; failed() }
                        }
                    }))
                }
                data.email?.let { e ->
                    add(SRow.Pick(Choice("email", "Email", "New episodes by email" + (e.customEmail.takeIf { it.isNotBlank() }?.let { " to $it" } ?: "") + ".",
                        listOf("off" to "Off", "per_episode" to "Each new episode", "daily_digest" to "Daily digest", "per_episode_and_digest" to "Both"), e.mode) { v ->
                        val before = data
                        data = data.copy(email = e.copy(mode = v))
                        scope.launch { runCatching { c.setEmailMode(v) }.onSuccess { p -> p?.let { data = data.copy(email = it) } }.onFailure { data = before; failed() } }
                    }))
                }
                if (data.alerts == null && data.email == null && !data.loading && !data.gone) add(SRow.Fact("No alerts", "This server doesn’t send alerts.", ""))
                add(web("Discord and webhooks", "Links that need pasting, so they’re set on a computer."))
            }
            "your-data" -> {
                val cap = data.exportCap
                if (data.gone) add(SRow.Off("Download or restore", "Your watch history, ratings, lists and settings as one file.", "")) else add(if (cap?.on == true) web("Download or restore", "Your watch history, ratings, lists and settings as one file. A file needs a computer to keep or send.")
                else SRow.Fact("Download or restore", if (data.loading) "" else "Your server owner hasn’t turned this on."))
            }
            "profiles" -> {
                // Until the household is known there is one way to the others.
                if (data.profiles.isEmpty()) add(SRow.Go("Switch profile", "Choose who’s watching.", graph.store.profile?.name.orEmpty(), opens = true) { nav.go(Route.Profiles) })
                data.profiles.forEach { p ->
                    val here = p.id == graph.store.profile?.id
                    val what = listOfNotNull("Main profile".takeIf { p.isPrimary }, "A child’s profile".takeIf { p.isChild }, "Asks for a PIN".takeIf { p.hasPin }).joinToString(". ").let { if (it.isBlank()) "" else "$it." }
                    add(SRow.Go(p.name, (what + if (here) " Watching now." else " OK switches to ${p.name}.").trim(), if (here) "Watching now" else "", locked = p.hasPin) {
                        when { here -> nav.go(Route.Profiles); offersPin(graph, p) -> offer = p; p.hasPin -> pinFor = p; else -> become(graph, nav, p) }
                    })
                }
                if (data.profiles.size > 1) add(local("askwho", "Ask who’s watching", "For this TV: with every start, or when someone comes back after two hours or more. A profile with a PIN always asks for it then. Kids mode and Simple mode open as they are.",
                    app.aurora.tv.Door.choices, s.askWho) { s.askWho = it })
                add(web("Add or change profiles", "A new profile, a name, a picture, a PIN or a child’s limits. The main profile does this in Silo on a phone or computer."))
            }
            "account" -> {
                if (!graph.demo) add(SRow.Fact("Server", "Where your films come from. To use another one, sign out at the foot of this page.", graph.store.server.orEmpty().removePrefix("https://").removePrefix("http://")))
                // A server which says it lets nobody change a password sends people to its owner. One that has not answered yet says nothing of the kind.
                if (data.passwordCap?.on == false) add(SRow.Fact("Password", "Whoever runs your server changes it for you."))
                else add(web("Password", "Change it on a computer or phone, where typing is easier."))
                data.identities.forEach { add(SRow.Fact(it.providerName.ifBlank { "Linked sign-in" }, listOf(it.displayName, it.username, it.email).firstOrNull { s -> s.isNotBlank() }.orEmpty(), "Linked")) }
                if (f.issues != null) add(SRow.Go("Your reports", "Problems you reported, and what your server owner said. Say when one is fixed.", "", opens = true) { nav.go(Route.Reports) })
                add(if (graph.demo) SRow.Go("Leave the demo library", "Connect to your own Silo server.", id = SIGN_OUT) { graph.enterDemo(false); nav.reset(Route.Connect) }
                    else SRow.Go("Sign out of this TV", "Your films, your list and your place in them stay on the server. It asks first.", id = SIGN_OUT) { server = true })
            }
            "app" -> {
                // A store build has no updater: the store brings new versions.
                if (Brand.UPDATES) PendingUpdate.offer?.let { o ->
                    add(SRow.Go("Update ready: ${Brand.NAME} ${o.release.version.removePrefix("v")}", "Press OK to see what’s new and install it.", "Install") { update = true })
                }
                if (Brand.UPDATES) add(SRow.Go("Check for updates", "Installs the newest ${Brand.NAME} from GitHub. Sign-in and settings stay.", "Version ${app.aurora.tv.BuildConfig.VERSION_NAME}") { update = true })
                add(SRow.Go("About this Fire TV", "Decoders, HDR, sound, display modes and server reply time.", "") { about = true })
            }
            "remote" -> {
                fun key(name: String, does: String) = add(SRow.Fact(name, does, read = true))
                add(SRow.Head("On every page"))
                key("Menu", "The menu of the card in focus: play it, My List, watched, or out of its row. After a change, Undo is its first line. Holding OK opens the same menu.")
                key("Menu on a title page", "More: mark it as watched, the trailer, and the rest.")
                key("Menu in the side menu", "Switch profile.")
                key("Play", "On a film or series: plays it at once, from where you were.")
                key("Fast forward and Rewind", "On a long page of posters: a screenful at a time.")
                key("Back", "One page back. From inside a page, first to its top.")
                add(SRow.Head("While a film plays"))
                key("OK", "Pauses, and shows the buttons.")
                key("Hold OK", "Plays at twice the speed until you let go.")
                key("Left and Right", "Back ${f.skipBackSeconds} seconds and on ${f.skipForwardSeconds}. Held, the steps grow.")
                key("Menu in a film", "Always sound and subtitles. Again: back to the film.")
                key("Up", "A button that waits on the picture, such as the way back after a long jump. Else the chapters, or places to jump to, while the film goes on.")
                key("Down", "The buttons. Down again: what else you are watching, and who is in it.")
                key("Sleep timer", "Down for the buttons, then Left.")
                key("Any key, as the picture dims", "The sleep timer waits 15 minutes more.")
            }
            "speed" -> {
                // Measured by the app as it is used. Nothing is sent anywhere.
                val report = app.aurora.tv.Pulse.report(app.aurora.tv.Pulse.memoryMb())
                app.aurora.tv.Pulse.lines(report).forEach { l -> add(SRow.Fact(l.title, l.help, l.value, read = true)) }
                if (compiled == true) add(SRow.Fact("Compiled", "Android has compiled this version for this Fire TV: its pages run at full speed from the start.", "Yes", read = true))
                else if (compiled == false && app.aurora.tv.update.CompilePlan.takes(android.os.Build.VERSION.SDK_INT)) add(SRow.Go("Compile now",
                    "Android compiles an app bit by bit over its first days, and pages move worst until then. This does it at once: Fire TV installs ${Brand.NAME} over itself and closes it. Your sign-in and settings stay.", "Not yet") {
                    val up = app.aurora.tv.update.Updater(context.applicationContext, okhttp3.OkHttpClient(), app.aurora.tv.BuildConfig.VERSION_NAME)
                    if (!up.mayInstall()) { Toast.show("Allow ${Brand.NAME} to install apps, then press Back and choose Compile now again."); up.askToInstall() }
                    else scope.launch {
                        val flow = app.aurora.tv.update.InstallFlow(app.aurora.tv.update.SystemSessions(context.applicationContext), PanelHost(context, life)) { android.content.Intent("none") }
                        Toast.show(flow.run(app.aurora.tv.update.CompilePlan.own(context)))
                    }
                })
                else if (compiled == false) add(SRow.Fact("Compiled", "Android does this by itself while the Fire TV rests, in the first days after an update. Pages move better then.", "Not yet", read = true))
                add(SRow.Go("Measure again", "The numbers come from this session. Use the app for a minute, start a film, then come back here.", "") { tick++ })
                add(SRow.Fact("This Fire TV", "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}, Android ${android.os.Build.VERSION.RELEASE}. ${Brand.NAME} ${app.aurora.tv.BuildConfig.VERSION_NAME}.", read = true))
            }
            "sessions" -> {
                val cap = data.sessionsCap
                if (cap != null && !cap.on && !data.loading && !data.gone) add(SRow.Fact("Not available", "This server doesn’t list sign-ins.", ""))
                data.sessions.forEach { x ->
                    add(SRow.Go(x.deviceName.ifBlank { x.platform ?: "Unknown device" },
                        listOfNotNull(x.platform?.takeIf { it.isNotBlank() && it != x.deviceName }, seenWhen(x.lastSeenAt ?: x.createdAt)?.let { "Last active $it" },
                            x.ip.takeIf { it.isNotBlank() }).joinToString(" · "), if (x.current) "This Fire TV" else "Sign out") {
                        if (x.current) server = true
                        else actions = Actions(x.deviceName.ifBlank { "This sign-in" }, listOf("end" to "Sign it out", "keep" to "Keep it")) { v ->
                            if (v == "end") scope.launch {
                                runCatching { c.endLoginSession(x.id) }.onSuccess { Toast.show("Signed out"); reload++ }.onFailure { Toast.show(it.message ?: "Couldn’t sign it out.") }
                            }
                        }
                    })
                }
            }
        }
        addAll(titleDataRows(id, graph))
    }

    fun door(id: String) = SettingsPages.byId.getValue(id).let { p -> SRow.Door(p) { nav.go(Route.SettingsPage(p.id)) } }
    // Where each result comes from, said under its name.
    val from = HashMap<SRow, String>()
    val rows: List<SRow> = when {
        hub != null -> {
            val pages = hub.pages.associateWith(::rowsOf)
            val all = hub.lines.flatMap { line ->
                val at = line.substringBefore('/')
                when {
                    line.startsWith("#") -> listOf(SRow.Head(line.drop(1)))
                    line.startsWith("@") -> pages.getValue(at.drop(1)).filter { it.key == line.substringAfter('/') }.filterIsInstance<SRow.Go>().map { SRow.Go(it.title, it.help, "In " + SettingsPages.groupOf(at.drop(1), it.key), opens = true, id = line, onClick = it.onClick) }
                    '/' !in line -> listOf(door(line))
                    // A row with a place of its own further down is not said twice.
                    line.endsWith("/") -> pages.getValue(at).filter { it !is SRow.Head && "$at/${it.key}" !in hub.lines }
                    else -> pages.getValue(at).filter { it.key == line.substringAfter('/') }
                }
            }
            // A heading with nothing under it says nothing.
            all.filterIndexed { i, r -> r !is SRow.Head || all.getOrNull(i + 1).let { it != null && it !is SRow.Head } }
        }
        id == FIND_SETTING -> {
            // Every row of every page. One that only tells something is stood on here, and is read beside the list.
            val lines = SettingsPages.searched.flatMap { p ->
                rowsOf(p).filter { it !is SRow.Head }.map { if (it is SRow.Fact) SRow.Fact(it.title, it.help, it.value, read = true) else it }.onEach { from[it] = SettingsPages.groupOf(p, it.key) }
            }
            val doors = SettingsPages.all.filter { it.id !in SettingsPages.inside }.map { door(it.id).also { d -> from[d] = SettingsPages.hubs.firstOrNull { h -> d.page.id in h.lines }?.title ?: "Page" } }
            (lines + doors).map { it to SettingsPages.match(it, query, from[it].orEmpty()) }.filter { it.second > 0 }.let(SettingsPages::closest).map { it.first }.distinctBy { it.key }.take(12)
        }
        else -> rowsOf(id)
    }
    val page = SettingsPages.byId[id]
    val pane = remember(id) { mutableStateOf<RowHelp?>(null) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()

    // Each row's own place for focus, by its key: when an answer changes the rows, the one stood on is found again.
    val places = remember(id) { HashMap<String, FocusRequester>() }
    val keyed = rows.mapIndexed { i, r -> "${r.key}#${rows.take(i).count { it.key == r.key }}" }
    var lostFocused by remember { mutableStateOf(false) }

    // The list keeps to its own column. Help stands right of it, level with the first row, and never moves.
    val helpW = if (full) 288.dp else if (id == FIND_SETTING) 176.dp else 200.dp
    Box(Modifier.fillMaxSize()) {
        androidx.compose.runtime.CompositionLocalProvider(LocalRowHelp provides pane) {
            Column(Modifier.padding(start = start, top = G.safeTop + 8.dp).width(width)) {
                val title = page?.title ?: hub?.title ?: if (query.isBlank()) "Find a setting" else if (rows.isEmpty()) "No setting for \u201c${query.trim()}\u201d" else "Settings for \u201c${query.trim()}\u201d"
                // A group says what it holds in the help's own place, until a setting takes that over.
                val said = if (hub != null) "" else (page?.blurb ?: if (query.isBlank()) "Type a word: autoplay, captions, theme." else if (rows.isEmpty()) "Try one shorter word." else "Press one to change it here.") +
                    if (full && id != LightsAsk.PAGE) " For ${graph.store.profile?.name ?: "this profile"}." else ""
                SettingsHeading(title, said, if (full) Type.page else Type.title, Modifier.padding(start = 16.dp)) { if (data.loading) { Gap(w = 16.dp); Spinner(16.dp, G.muted) } }
                // Few and weighty, these stand as large choices, each with a picture of what it does.
                val large = full && id == "accessibility"
                if (large) Column(Modifier.padding(start = 16.dp)) {
                    Gap(h = 16.dp)
                    Row(Modifier.width(828.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        rows.forEachIndexed { i, r ->
                            val ch = (r as? SRow.Pick)?.choice ?: return@forEachIndexed
                            val other = ch.options.takeIf { it.size == 2 }?.firstOrNull { it.first != ch.current }
                            val says = ch.options.firstOrNull { it.first == ch.current }?.second ?: ch.current
                            Box((if (i == 0) Modifier.focusRequester(first) else Modifier).weight(1f).onFocusChanged { if (it.hasFocus) spot.value = keyed[i] }) {
                                ChoiceTile(ch.title, says, ch.help, focusRequester = remember(places, keyed[i]) { places.getOrPut(keyed[i]) { FocusRequester() } }, onClick = { if (other != null) ch.set(other.first) else open = ch }) {
                                    SettingPicture(Pictured(ch.key, ch.current, says))
                                }
                            }
                        }
                    }
                    Gap(h = 16.dp)
                    ChoiceHelp()
                    Gap(h = 16.dp)
                    Row(Modifier.width(828.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                        rows.filterIsInstance<SRow.Fact>().forEach { r -> Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) { T(r.title, Type.label, color = G.inkDim); Gap(h = 4.dp); T(r.help, Type.caption, maxLines = 5) } }
                    }
                }
                Gap(h = 8.dp)
                if (!large) Row {
                    Column(Modifier.weight(1f)) {
                    // Above the list, so it stays in sight however far down the page you are.
                    if (data.gone) Box(Modifier.focusRequester(first).padding(bottom = 2.dp).onFocusChanged { lostFocused = it.hasFocus }) {
                        SettingRow("Couldn’t reach your server", "What your server keeps is greyed out until it answers. What this Fire TV keeps still works.", if (data.loading) "Trying\u2026" else "Try again") { reload++ }
                    }
                    KeepInSight(above = 72.dp, below = 96.dp) { LazyColumn(Modifier.fillMaxWidth().softEnds { listState.canScrollBackward }.onFocusChanged { listFocused = it.hasFocus }, verticalArrangement = Arrangement.spacedBy(2.dp), state = listState, contentPadding = PaddingValues(bottom = 80.dp)) {
                        val firstFocusable = rows.indexOfFirst { it !is SRow.Head && !(it is SRow.Fact && !it.read) }
                        itemsIndexed(rows, key = { i, _ -> keyed[i] }) { i, r ->
                            // One row is drawn in one place whatever its state, so the row in focus lives through the server's answer.
                            val k = keyed[i]
                            Box((if (i == firstFocusable && !data.gone) Modifier.focusRequester(first) else Modifier).onFocusChanged { if (it.hasFocus) spot.value = k }) {
                                when (r) {
                                    is SRow.Head -> T(r.title, Type.meta, Modifier.padding(start = 16.dp, top = if (i == 0) 0.dp else 16.dp, bottom = 4.dp).semantics { heading() }, color = G.ink.copy(alpha = 0.7f))
                                    is SRow.Fact -> if (r.read) FactRow(r.title, r.help, r.value) else FactLine(r.title, r.help, r.value)
                                    else -> {
                                        val ch = (r as? SRow.Pick)?.choice
                                        // Two values need no list: OK flips from one to the other, right here.
                                        val other = ch?.options?.takeIf { it.size == 2 }?.firstOrNull { it.first != ch.current }
                                        SettingRow(
                                            title = r.title,
                                            help = when (r) { is SRow.Go -> r.help; is SRow.Off -> r.help; is SRow.Door -> r.page.blurb; else -> ch?.help.orEmpty() },
                                            value = when (r) { is SRow.Go -> r.value; is SRow.Off -> r.value; is SRow.Door -> ""; else -> ch?.let { c0 -> c0.options.firstOrNull { it.first == c0.current }?.second ?: c0.current }.orEmpty() },
                                            door = r is SRow.Door || r is SRow.Go && r.opens,
                                            off = r is SRow.Off,
                                            locked = r is SRow.Go && r.locked,
                                            hint = when {
                                                r is SRow.Off -> if (data.gone) "Your server isn’t answering. OK tries again." else null
                                                ch == null -> null
                                                other != null -> "OK changes it to ${other.second}."
                                                else -> "OK shows ${ch.options.size} choices."
                                            },
                                            from = from[r], flips = other != null, picture = pictureOr(id, r.key, (r as? SRow.Go)?.value) ?: Pictured(r.key, ch?.current.orEmpty(), ch?.let { c0 -> c0.options.firstOrNull { it.first == c0.current }?.second } ?: (r as? SRow.Go)?.value.orEmpty()), focusRequester = remember(k) { places.getOrPut(k) { FocusRequester() } },
                                        ) {
                                            when (r) {
                                                is SRow.Go -> r.onClick()
                                                is SRow.Door -> r.onClick()
                                                is SRow.Off -> if (data.gone) reload++
                                                else -> if (ch != null) { if (other != null) ch.set(other.first) else open = ch }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } }
                    }
                    Gap(w = if (full) 32.dp else 24.dp)
                    HelpPane(Modifier.width(helpW).padding(top = 8.dp), rest = hub?.takeIf { !listFocused && !lostFocused }?.let { RowHelp(it.blurb, "", "Press Right to change one.") })
                }
                // The line about a lost server comes and goes above the rows, and focus with it.
                var wasGone by remember(id) { mutableStateOf(data.gone) }
                LaunchedEffect(data.gone) { if (data.gone != wasGone) { wasGone = data.gone; if (full || listFocused || lostFocused) { first.focusSoon() } } }
                // A new word is a new answer: its best match stands first, whatever stood there before.
                LaunchedEffect(query) { if (id == FIND_SETTING) listState.scrollToItem(0) }
                // A page on its own always holds the remote, and a row that went with the answer hands it to the next best one.
                var opened by remember(id) { mutableStateOf(spot.value) }
                LaunchedEffect(keyed, data.loading) {
                    repeat(30) {
                        val stood = spot.value
                        val ours = opened != null || full || stood != null && FocusTrail.last != null && FocusTrail.last === places[stood]
                        if (listFocused || lostFocused) { opened = null; return@LaunchedEffect }
                        if (!ours || FocusTrail.panels > 0 || rows.isEmpty() && !data.gone) return@LaunchedEffect
                        val there = stood?.takeIf { it in keyed }?.let { places[it] }
                        if (there == null || !runCatching { there.requestFocus() }.getOrDefault(false)) runCatching { first.requestFocus() }
                        delay(60)
                    }
                }
            }
        }
        val o = open
        OptionPanel(o?.title, o?.options.orEmpty(), o?.current, onPick = { v -> o?.set?.invoke(v) }) { open = null }
        val a = actions
        OptionPanel(a?.title, a?.options.orEmpty(), null, ticks = false, onPick = { v -> a?.run?.invoke(v) }) { actions = null }
        OptionPanel(if (server) "Sign out of this TV?" else null,
            listOf("keep" to "Stay signed in", "change" to "Sign out"), null, ticks = false, onPick = { v ->
                if (v == "change") scope.launch {
                    runCatching { graph.silo.logout() }
                    graph.forgetHome(); graph.profileChanged()
                    nav.reset(Route.Connect)
                }
            }) { server = false }
        auth?.let { (p, code) ->
            ProviderCodePanel(p, code, c, onDone = { conn ->
                auth = null
                if (conn != null) { Toast.show("${p.name} connected" + (conn.username?.let { " as $it" } ?: "")); reload++ }
            })
        }
        phone?.let { p -> HandoffPanel(p.title, p.help, graph.store.server, phoneAt) { phone = null } }
        PinOffer(offer, onStay = { offer = null }) { p -> offer = null; if (p.hasPin) pinFor = p else become(graph, nav, p) }
        pinFor?.let { who -> ProfilePin(who, onCancel = { pinFor = null }) { token -> pinFor = null; become(graph, nav, who, token) } }
        if (about) DiagnosticsPanel { about = false }
        if (update) UpdatePanel(PendingUpdate.offer) { update = false }
        GrownUpsPin(kidsPin) { kidsPin = false; tick++ }
        if (scoreKey) ScoreKeyDialog { scoreKey = false; tick++ }
        LightsDialogs { tick++ }
        WarningsKeyHost()
    }
}

/** A page's name and its one line, on the same two lines of type wherever they stand: the group's name at the left and its page at the right read as one row. */
@Composable
internal fun SettingsHeading(title: String, line: String, style: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier, beside: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {}) {
    // With no line under it, the name gives that room to the list: ten groups then stand clear of the screen's foot.
    Column(modifier.height(if (line.isBlank()) 60.dp else 88.dp)) {
        Row(verticalAlignment = Alignment.Bottom) { app.aurora.tv.ui.components.FitLine(title, if (style == Type.title) Type.heading else style, listOf(style.fontSize, 28.sp, 20.sp).filter { it <= style.fontSize }, Modifier.paddingFromBaseline(top = 40.dp).semantics { heading() }); beside() }
        if (line.isNotBlank()) T(line, Type.meta, Modifier.paddingFromBaseline(top = 24.dp), maxLines = 1)
    }
}

/** A list of small type runs out softly at both ends: nothing of a row that has gone up shows close under the heading. */
internal fun Modifier.softEnds(moved: () -> Boolean): Modifier = graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val clear = androidx.compose.ui.graphics.Color.Transparent; val black = androidx.compose.ui.graphics.Color.Black; val keep = androidx.compose.ui.graphics.BlendMode.DstIn
    val top = 48.dp.toPx(); val foot = 44.dp.toPx()
    if (moved()) drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(0f to clear, 0.4f to clear, 1f to black, endY = top), size = size.copy(height = top), blendMode = keep)
    drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(0f to black, 0.8f to clear, 1f to clear, startY = size.height - foot, endY = size.height), topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - foot), size = size.copy(height = foot), blendMode = keep)
}

/** Keeps the row in focus clear of the list's edges, where the list fades: [above] and [below] are never crossed while there is more to show. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun KeepInSight(above: androidx.compose.ui.unit.Dp, below: androidx.compose.ui.unit.Dp, content: @Composable () -> Unit) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val spec = remember(density, above, below) {
        val top = with(density) { above.toPx() }; val foot = with(density) { below.toPx() }
        object : androidx.compose.foundation.gestures.BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = when {
                offset < top -> offset - top
                offset + size > containerSize - foot -> offset + size - (containerSize - foot)
                else -> 0f
            }
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides spec, content = content)
}

/** What a phone or a computer does better: a code to scan, and the address in letters. */
@Composable
internal fun HandoffPanel(title: String, help: String, server: String?, path: String, onClose: () -> Unit) {
    val done = remember { FocusRequester() }
    BackHandler { onClose() }
    val address = webAddress(server, path)
    val known = !server.isNullOrBlank()
    Box(Modifier.fillMaxSize().background(G.ground.copy(alpha = 0.97f)).padding(start = G.contentX, end = G.safeX).semantics { paneTitle = title }, contentAlignment = Alignment.CenterStart) {
        Row(Modifier.modal(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(if (known) 480.dp else 560.dp)) {
                T(title, Type.page, maxLines = 2)
                Gap(h = 8.dp)
                T(help, Type.body)
                Gap(h = 24.dp)
                T(if (known) "Scan the code with your phone, or open" else "On your phone or computer, open", Type.meta)
                Gap(h = 4.dp)
                T(address, Type.title, maxLines = 3)
                Gap(h = 32.dp)
                PillButton("Done", onClick = onClose, focusRequester = done)
            }
            if (known) { Gap(w = 64.dp); QrCode(server!!.trimEnd('/') + "/settings/" + path, Modifier.size(224.dp)) }
        }
    }
    LaunchedEffect(Unit) { done.focusSoon() }
}

/**
 * Connecting Trakt or another service: the code to type at its site, checked every few
 * seconds until the person approves it there. Back stops waiting.
 */
@Composable
private fun ProviderCodePanel(p: WatchProvider, code: ProviderDeviceAuth, c: Catalog, onDone: (ProviderConnection?) -> Unit) {
    var note by remember { mutableStateOf<String?>(null) }
    BackHandler { onDone(null) }
    LaunchedEffect(code.id) {
        val step = code.intervalSeconds.coerceIn(2, 30) * 1000L
        while (true) {
            delay(step)
            when (val st = runCatching { c.pollProviderAuth(p.key, code.id) }.getOrElse { ProviderAuthState.Waiting }) {
                ProviderAuthState.Waiting -> Unit
                ProviderAuthState.Expired -> { note = "The code expired. Press Back and try again."; return@LaunchedEffect }
                ProviderAuthState.Declined -> { note = "${p.name} said no. Press Back and try again."; return@LaunchedEffect }
                is ProviderAuthState.Connected -> { onDone(st.connection); return@LaunchedEffect }
            }
        }
    }
    val focus = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().background(G.ground.copy(alpha = 0.96f)).focusRequester(focus).focusable(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            T("Connect ${p.name}", Type.headline)
            Gap(h = 16.dp)
            T("On your phone or computer, go to", Type.body, align = TextAlign.Center)
            Gap(h = 4.dp)
            T(code.url.removePrefix("https://").removePrefix("http://"), Type.title, align = TextAlign.Center)
            Gap(h = 16.dp)
            T("and enter", Type.body, align = TextAlign.Center)
            Gap(h = 8.dp)
            T(code.userCode, Type.display.copy(letterSpacing = 6.sp), align = TextAlign.Center)
            Gap(h = 24.dp)
            val n = note
            if (n == null) Row(verticalAlignment = Alignment.CenterVertically) { Spinner(18.dp, G.muted); Gap(w = 12.dp); T("Waiting for ${p.name}…", Type.meta) }
            else T(n, Type.meta, align = TextAlign.Center)
            Gap(h = 8.dp)
            T("Back cancels.", Type.caption)
        }
    }
    LaunchedEffect(Unit) { focus.focusSoon() }
}
