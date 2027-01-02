package app.aurora.touch

import androidx.compose.ui.semantics.contentDescription
import app.aurora.touch.design.PillButton
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.background
import app.aurora.touch.design.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import app.aurora.touch.design.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.Catalog
import app.aurora.silo.LoginSession
import app.aurora.silo.NotificationPrefs
import app.aurora.silo.SettingKeys
import app.aurora.silo.SiloDevice
import app.aurora.silo.UserLibrary
import app.aurora.silo.discover.Kids
import app.aurora.silo.offline.OfflineRules
import app.aurora.silo.offline.OfflineSettings
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.Headed
import app.aurora.touch.design.Icons
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.design.flick
import app.aurora.touch.design.notch
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

/** Silo's groups of settings, in the web app's order, as the TV lists them. */
enum class SettingsSection(val title: String) { Playback("Playback"), People("Profiles and kids"), Appearance("Appearance"), Home("Home and discovery"), Account("Account"), App("This app") }

/** A page of settings. [web] is its path under /settings on Silo's web app. */
class SettingsPage(val id: String, val section: SettingsSection, val title: String, val blurb: String, val web: String = id)

/** One setting as the search field finds it: its name, the page it is on, and other words a person may type for it. */
class SettingFind(val title: String, val page: String, val words: String = "")

private const val SMALL_WINDOW = "Small window when you leave"
private const val LOUDER = "Louder voices"
private const val MDB_KEY = "MDBList key"
private const val STILL = "Ask “Still watching?”"
private const val DATA_HOUR = "Most data per hour"
private const val GROWN_PIN = "Grown-ups’ PIN"
private const val PLACE = "Place"
private const val PLAYS_ON = "Where this profile plays"
private const val SIGNED_IN = "Where this account is signed in"
private const val DELETE_ALL = "Delete all downloads"
private const val MOVEMENT = "Movement"
private const val TO_PICTURE = "Play to picture"
private const val PASSWORD = "Password and sign-in methods"

object SettingsPages {
    val all = listOf(
        SettingsPage("playback", SettingsSection.Playback, "Playback", "Quality, skipping and the next episode."),
        SettingsPage("language", SettingsSection.Playback, "Language and subtitles", "Languages, size, colour and place of subtitles.", "subtitle-appearance"),
        SettingsPage("downloads", SettingsSection.Playback, "Downloads", "Quality, Wi-Fi and storage."),
        SettingsPage(LIGHTS_PAGE, SettingsSection.Playback, "House lights", "Lamps that dim for a film, with Home Assistant or Philips Hue."),
        SettingsPage("look", SettingsSection.Appearance, "Look", "The sky, the letters and the colours of the app."),
        SettingsPage("kids", SettingsSection.People, "Kids mode", "Pages for a child, with an age limit and a lock."),
        SettingsPage("simple", SettingsSection.People, "Simple mode", "Large type and three choices, for whoever finds the full app too much."),
        SettingsPage("title-pages", SettingsSection.Appearance, "Cards and title pages", "Scores, title art, spoilers and plots."),
        SettingsPage("mdblist", SettingsSection.Appearance, "More scores", "Letterboxd, Trakt, AniList and eight more, from MDBList."),
        SettingsPage("warnings", SettingsSection.Appearance, "Content warnings", "What viewers say happens in a film, for the topics you tick."),
        SettingsPage("home-screen", SettingsSection.Home, "Home screen", "Next Up, watched titles and requests."),
        SettingsPage("libraries", SettingsSection.Home, "Libraries", "Hide libraries you never use."),
        SettingsPage("notifications", SettingsSection.Account, "Notifications", "Alerts for this profile."),
        SettingsPage("account", SettingsSection.Account, "Account", "Server, profile and sign-in."),
        SettingsPage("devices", SettingsSection.Account, "Devices", "Where this profile plays, and where this account is signed in."),
        SettingsPage("speed", SettingsSection.App, "Speed", "How fast the app runs on this device."),
        SettingsPage("app", SettingsSection.App, "About", "This app's version."),
    )
    /** Pages that joined a neighbour: a page kept open from before still finds its rows. */
    private val joined = mapOf("interface" to "title-pages", "personalize" to "home-screen", "sessions" to "devices")
    fun idOf(id: String): String = joined[id] ?: id
    val byId = all.associateBy { it.id }

    /** Every setting by name, for the search field. A test opens each page and looks for them. */
    val finds = listOf(
        SettingFind("Preferred quality", "playback", "4k 1080p resolution video"), SettingFind(DATA_HOUR, "playback", "maximum bitrate data mobile slow speed limit mbps"),
        SettingFind("Picture size", "playback", "fit fill zoom crop black bars"), SettingFind("Skip intros", "playback", "opening titles ask always never"),
        SettingFind(SMALL_WINDOW, "playback", "picture in picture pip background"), SettingFind(LOUDER, "playback", "dialogue speech sound quiet volume boost"),
        SettingFind("Skip recaps", "playback", "previously on ask always never"), SettingFind("Skip credits", "playback", "end ask always never"),
        SettingFind("Rewind interval", "playback", "back seconds jump"), SettingFind("Fast-forward interval", "playback", "forward seconds jump"),
        SettingFind("Autoplay", "playback", "play the next episode auto"), SettingFind("Offer the next episode", "playback", "next up opens prompt"),
        SettingFind("Count down for", "playback", "next episode countdown starts after autoplay seconds"), SettingFind(STILL, "playback", "are you still there asleep stop episodes in a row autoplay"), SettingFind("Go back on resume", "playback", "rewind continue"),
        SettingFind("Audio language", "language", "sound dub track voice"), SettingFind("Subtitles", "language", "captions cc on off"),
        SettingFind("Subtitle language", "language", "captions"), SettingFind("Forced subtitles", "language", "foreign signs"),
        SettingFind("Title and description language", "language", "metadata"), SettingFind("Subtitle size", "language", "captions text larger smaller font"),
        SettingFind("Subtitle colour", "language", "captions color yellow white"), SettingFind("Behind the letters", "language", "subtitle background box shadow outline"),
        SettingFind("Subtitle height", "language", "captions position higher lower"),
        SettingFind("Download quality", "downloads", "smaller copy size"), SettingFind("Download on mobile data", "downloads", "wifi cellular 4g 5g roaming"),
        SettingFind("Delete after watching", "downloads", "storage space remove"), SettingFind(DELETE_ALL, "downloads", "storage space remove free"),
        SettingFind(PLAYS_ON, "devices", "your devices phone tv tablet forget"),
        SettingFind("Kids mode", "kids", "child children parental control lock hand over family age limit profile"), SettingFind(PLACE, "kids", "theme look night sea space jungle sweets pages"), SettingFind(GROWN_PIN, "kids", "door lock code sum parental control"), SettingFind("Age limit", "kids", "child children rating certificate pg parental control"),
        SettingFind("Simple mode", "simple", "easy large grandparents pin"),
        SettingFind("Score on cards", "title-pages", "imdb rotten tomatoes rating"), SettingFind(MDB_KEY, "mdblist", "more scores ratings letterboxd trakt anilist myanimelist metacritic roger ebert rotten tomatoes tmdb imdb critics"), SettingFind("Look", "look", "theme colour dark light aurora daylight noir neon classic picture house style"),
        SettingFind("Show title art", "title-pages", "logo"), SettingFind("Hide stills of unwatched episodes", "title-pages", "spoilers blur"),
        SettingFind("Hide descriptions of unwatched episodes", "title-pages", "spoilers"), SettingFind("Hide film plots until watched", "title-pages", "spoilers synopsis"),
        SettingFind("Ribbons on posters", "title-pages", "new episode returns ended cancelled series label badge"), SettingFind("Ages in the cast", "title-pages", "age born died old actors people you saw them in"),
        SettingFind("Verdict on title pages", "title-pages", "acclaimed crowd-pleaser critics cult classic hidden gem miniseries chip"), SettingFind("Awards on title pages", "title-pages", "oscar oscars academy award laurel winner nominated best picture"),
        SettingFind(SeriesSet.SCORES, "title-pages", "rating ratings imdb tmdb grid heatmap best season average"), SettingFind(SeriesSet.TIME_LEFT, "title-pages", "remaining pace finish hours binge done"),
        SettingFind(SeriesSet.PREVIOUSLY, "title-pages", "recap reminder last time catch up"), SettingFind(SeriesSet.TVMAZE, "title-pages", "complete missing gaps episodes count aired"),
        SettingFind("Continue watching and Next Up", "home-screen", "rows home"), SettingFind("New episodes first in Next Up", "home-screen", "order"),
        SettingFind("Hide watched titles in rows", "home-screen", "seen finished"), SettingFind(OTHER_TONGUES, "home-screen", "foreign international french language english only all films series"), SettingFind("Libraries", "libraries", "hide show folders"),
        SettingFind("Request titles saved to My List", "home-screen", "auto request"), SettingFind("Notifications", "notifications", "alerts new episodes"),
        SettingFind("Sign out", "account", "log out leave"), SettingFind("Server", "account", "address host silo url"), SettingFind(PASSWORD, "account", "change login link"), SettingFind("Switch profile", "account", "who is watching change"),
        SettingFind(SIGNED_IN, "devices", "sessions devices sign out"), SettingFind("Version", "app", "about update"),
        SettingFind(MOVEMENT, "speed", "speed slow smooth frames performance lag"), SettingFind(TO_PICTURE, "speed", "speed start slow loading seconds"),
        SettingFind(DUEL_SERIES, "home-screen", "lounge top 50 rank ranking films duel elo"),
        SettingFind(DOG_KEY, "warnings", "content warnings trigger triggers doesthedogdie animal death jump scares needles flashing lights epilepsy sensitive upsetting"), SettingFind(CROWD_MARKS, "playback", "introdb crowd sourced opening"), SettingFind(FILM_BARCODE, "title-pages", "colours colors strip stripes palette movie"),
        SettingFind(app.aurora.silo.lounge.OnThisDay.LABEL, "home-screen", "anniversary released years ago row home"),
    ) + placeFinds

    /** What the typed words find: every word must begin a word of the name, its page or its other words. */
    fun search(q: String): List<SettingFind> {
        val words = q.lowercase().split(' ', '-').filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        return finds.filter { f ->
            val hay = (f.title + " " + byId[f.page]?.title.orEmpty() + " " + f.words).lowercase().split(' ', '-', '&').filter { it.isNotBlank() }
            words.all { w -> hay.any { it.startsWith(w) } }
        }.sortedBy { f -> if (f.title.lowercase().split(' ').any { it.startsWith(words.first()) }) 0 else 1 }
    }
}

/** A line on a Settings page. */
sealed interface SRow {
    val title: String
    /** Opens a list of values; [current] is the key of the one in force. */
    class Pick(override val title: String, val help: String, val options: List<Pair<String, String>>, val current: String, val set: (String) -> Unit) : SRow {
        /** The key that means on, when the choice is only on or off: then it is a switch, one tap and no list. */
        val onKey: String? get() = options.takeIf { it.size == 2 && it.map { o -> o.second }.toSet() == setOf("On", "Off") }?.first { it.second == "On" }?.first
    }
    /** Does something, or only tells. */
    class Go(override val title: String, val help: String, val value: String = "", val web: Boolean = false, /** It leads to a page of its own. */ val opens: Boolean = false, val onClick: (() -> Unit)? = null) : SRow
    /** A small heading inside a page. */
    class Head(override val title: String) : SRow
}

/** Every language offered for audio, subtitles and descriptions, as Silo's language tags. */
private val LANGUAGES = listOf(
    "en" to "English", "fr" to "French", "de" to "German", "es" to "Spanish", "it" to "Italian", "pt" to "Portuguese", "nl" to "Dutch",
    "sv" to "Swedish", "da" to "Danish", "no" to "Norwegian", "fi" to "Finnish", "pl" to "Polish", "ga" to "Irish", "ja" to "Japanese",
    "ko" to "Korean", "zh" to "Chinese", "hi" to "Hindi", "ar" to "Arabic", "tr" to "Turkish", "ru" to "Russian",
    "af" to "Afrikaans", "sq" to "Albanian", "am" to "Amharic", "hy" to "Armenian", "az" to "Azerbaijani", "eu" to "Basque", "be" to "Belarusian", "bn" to "Bengali",
    "bs" to "Bosnian", "bg" to "Bulgarian", "my" to "Burmese", "ca" to "Catalan", "hr" to "Croatian", "cs" to "Czech", "et" to "Estonian", "tl" to "Filipino",
    "gl" to "Galician", "ka" to "Georgian", "el" to "Greek", "gu" to "Gujarati", "he" to "Hebrew", "hu" to "Hungarian", "is" to "Icelandic", "id" to "Indonesian",
    "kn" to "Kannada", "kk" to "Kazakh", "km" to "Khmer", "ku" to "Kurdish", "lo" to "Lao", "la" to "Latin", "lv" to "Latvian", "lt" to "Lithuanian",
    "lb" to "Luxembourgish", "mk" to "Macedonian", "ms" to "Malay", "ml" to "Malayalam", "mt" to "Maltese", "mi" to "Maori", "mr" to "Marathi", "mn" to "Mongolian",
    "ne" to "Nepali", "ps" to "Pashto", "fa" to "Persian", "pa" to "Punjabi", "ro" to "Romanian", "sr" to "Serbian", "si" to "Sinhala", "sk" to "Slovak",
    "sl" to "Slovenian", "so" to "Somali", "sw" to "Swahili", "ta" to "Tamil", "te" to "Telugu", "th" to "Thai", "bo" to "Tibetan", "uk" to "Ukrainian",
    "ur" to "Urdu", "uz" to "Uzbek", "vi" to "Vietnamese", "cy" to "Welsh", "wo" to "Wolof", "xh" to "Xhosa", "yi" to "Yiddish", "yo" to "Yoruba", "zu" to "Zulu",
)

/** Those [preferred] first, as they are used already, then every other one by its name. A tag from elsewhere that is in use is kept under its own name. */
internal fun languagesFor(preferred: List<String>): List<Pair<String, String>> {
    val names = LANGUAGES.toMap()
    val first = preferred.filter { it.isNotBlank() }.distinct().map { it to (names[it] ?: app.aurora.silo.languageName(it).ifBlank { it }) }
    return first + LANGUAGES.filter { l -> first.none { it.first == l.first || it.second == l.second } }.sortedBy { it.second }
}

/** What a stream of [kbps] takes in an hour: "9 GB". */
internal fun hourText(kbps: Int): String = (kbps * 45L / 10_000).let { tenths -> if (tenths >= 100 || tenths % 10 == 0L) "${tenths / 10} GB" else "${tenths / 10}.${tenths % 10} GB" }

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
    "home-screen" -> listOf(SettingKeys.NEW_FIRST, SettingKeys.HIDE_WATCHED, SettingKeys.NEXT_UP_MODE, SettingKeys.AUTO_REQUEST)
    "libraries" -> listOf(SettingKeys.HIDDEN_LIBRARIES)
    else -> emptyList()
}

/** What one page reads from Silo besides its settings values. */
private class PageData(
    val devices: List<SiloDevice> = emptyList(),
    val sessions: List<LoginSession> = emptyList(),
    val alerts: NotificationPrefs? = null,
    val libraries: List<UserLibrary> = emptyList(),
    val children: List<app.aurora.silo.Profile> = emptyList(),
    val rows: List<app.aurora.silo.SectionSetting> = emptyList(),
    /** One sentence for the taste the server worked out. */
    val taste: String? = null,
) {
    /** The server gave no answer: the page says so, and claims nothing. */
    var lost = false
    fun with(alerts: NotificationPrefs?) = PageData(devices, sessions, alerts, libraries, children, rows, taste).also { it.lost = lost }
    fun with(rows: List<app.aurora.silo.SectionSetting>) = PageData(devices, sessions, alerts, libraries, children, rows, taste).also { it.lost = lost }
}

private suspend fun loadPage(id: String, c: Catalog): PageData {
    var lost = false
    suspend fun <T> safe(v: T, f: suspend () -> T): T = runCatching { f() }.getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it; if (unreached(it)) lost = true; v }
    val page = when (id) {
        "kids" -> PageData(children = safe(emptyList()) { c.profiles().filter { it.isChild } })
        "devices" -> PageData(devices = safe(emptyList()) { c.devices() }, sessions = safe(emptyList()) { c.loginSessions() })
        "libraries" -> PageData(libraries = safe(emptyList()) { c.allLibraries() })
        "notifications" -> PageData(alerts = safe(null) { c.notificationPrefs() })
        "home-screen" -> PageData(rows = safe(emptyList()) { c.homeRowSettings() }, taste = app.aurora.silo.discover.Taste.line(safe(null) { c.tasteProfile() }))
        else -> PageData()
    }
    return page.also { it.lost = lost }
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
    var chosenAt by remember { mutableStateOf<String?>(null) }
    var q by rememberSaveable { mutableStateOf("") }
    // Kept by the page and not by the block of quick choices: the list lets that block go when it scrolls away.
    val quick = remember(env.store.profile?.id, env.demo) { mutableStateOf<Map<String, JsonElement>>(emptyMap()) }
    val o = rememberOffline()
    val finds = remember(q, o?.mine?.isEmpty()) { SettingsPages.search(q).filter { shows(it.page, env) && (it.title != DELETE_ALL || o?.mine?.isNotEmpty() == true) && (it.title != SMALL_WINDOW || env.smallWindow) && (it.title != LOUDER || env.louderVoices) && (it.title != STILL || env.asksStill) && placeShown(it, env) } }
    fun go(id: String, at: String? = null) { if (wide) { chosen = id; chosenAt = at } else nav.open(Page.Settings(id, at)) }
    // On a tablet the page at the right follows the first find.
    LaunchedEffect(finds.firstOrNull(), wide, q.isBlank()) { if (wide && q.isNotBlank()) finds.firstOrNull()?.let { kotlinx.coroutines.delay(300); chosen = it.page; chosenAt = it.title } }
    // The list takes a third of a tablet, the page the rest, up to a width its lines can be read across.
    val side = (width * 0.36f).toInt().coerceIn(340, 440)
    SkyBox { Headed("Settings", column = if (wide) androidx.compose.ui.unit.Dp.Unspecified else COLUMN.dp) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center) {
            LazyColumn(if (wide) Modifier.width(side.dp).fillMaxHeight() else Modifier.widthIn(max = COLUMN.dp).fillMaxSize(), contentPadding = PaddingValues(start = G.gutter, end = if (wide) 12.dp else G.gutter, bottom = foot(32))) {
                item(key = "find") { SearchField(q, "Search settings", Modifier.padding(top = 4.dp, bottom = 16.dp)) { q = it } }
                if (q.isNotBlank()) {
                    if (finds.isEmpty()) item(key = "none") { T("No setting by that name. Try one word, like subtitles or autoplay.", Type.body, Modifier.padding(vertical = 12.dp)) }
                    // The setting itself, with its value or its switch, under the page it lives on. A word that
                    // fits half the settings would ask the server for all of them: past a few pages it is a list of ways.
                    val byPage = finds.groupBy { it.page }.entries.toList()
                    itemsIndexed(byPage, key = { _, e -> "found:" + e.key }) { n, (id, found) -> Column {
                        Row(Modifier.fillMaxWidth().padding(top = if (n == 0) 0.dp else 12.dp).clickable(role = Role.Button) { go(id, found.first().title) }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                            T(SettingsPages.byId[id]?.title.orEmpty(), Type.label, Modifier.weight(1f), color = G.inkDim)
                            Icon(Icons.chevronRight, null, Modifier.size(20.dp), tint = G.muted)
                        }
                        val names = found.map { it.title }
                        if (n < LIVE_PAGES) SettingsPageBody(id, inPane = false, only = names) { go(id, it) } else Found(names, emptyList(), null) { go(id, it) }
                    } }
                } else {
                    item(key = "quick") { QuickSettings(quick) { go("look") } }
                    SettingsSection.entries.forEach { sec ->
                        val pages = SettingsPages.all.filter { it.section == sec && shows(it.id, env) }
                        item(key = "sec:" + sec.name) { T(sec.title, Type.title, Modifier.padding(top = 24.dp, bottom = 8.dp).semantics { heading() }) }
                        itemsIndexed(pages, key = { _, p -> p.id }) { i, p ->
                            Line(p.title, p.blurb, "", first = i == 0, last = i == pages.lastIndex, opens = !wide, on = wide && p.id == chosen) { go(p.id) }
                        }
                    }
                }
            }
            if (wide) Box(Modifier.weight(1f)) { androidx.compose.runtime.key(chosen, chosenAt) { SettingsPageBody(chosen, inPane = true, at = chosenAt) } }
        }
    } }
}

/** A page this app has something for. */
private fun shows(page: String, env: TouchEnv) = when (page) { "downloads" -> env.offline != null; "speed" -> env.measures; LIGHTS_PAGE -> env.lights != null; else -> true }

/** The widest a page of settings stands: past it a value is too far from its name. */
private const val COLUMN = 720

/**
 * The four choices people come here for, on the first page: the next episode, subtitles, mobile
 * data and the look. A switch turns in one tap. [kept] holds what Silo last said, and belongs to the
 * page: scrolled away and back, the block stands whole at once and the lines below it do not jump.
 */
@Composable
private fun QuickSettings(kept: androidx.compose.runtime.MutableState<Map<String, JsonElement>>, onLook: () -> Unit) {
    val nav = LocalNav.current
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    var remote by kept
    var open by remember { mutableStateOf<SRow.Pick?>(null) }
    var lost by remember { mutableStateOf(false) }
    var round by remember { mutableStateOf(0) }
    LaunchedEffect(env.store.profile?.id, env.demo, round) {
        val told = askSettings(env.catalog, listOf(SettingKeys.AUTO_NEXT, SettingKeys.SUB_MODE))
        lost = told == null
        if (told != null) remote = told
    }
    fun save(key: String, v: JsonElement) {
        val before = remote
        remote = remote + (key to v)
        scope.launch {
            runCatching { env.catalog.saveProfileSetting(key, v); if (key in SettingKeys.deviceScoped) runCatching { env.catalog.clearDeviceSetting(key) } }
                .onSuccess { if (key in Roaming.KEYS) Roaming.put(key, v) }
                .onFailure { remote = before; Notice.show("Couldn't save that to Silo. Try again.") }
        }
    }
    val o = rememberOffline()
    val rows = buildList {
        if (lost) add(SRow.Go("Couldn't reach your server", "Autoplay and subtitles show once it answers.", "Try again") { round++ })
        remote[SettingKeys.AUTO_NEXT]?.let { v -> add(SRow.Pick("Autoplay", "The next episode starts by itself.", listOf("true" to "On", "false" to "Off"), v.toString()) { save(SettingKeys.AUTO_NEXT, JsonPrimitive(it == "true")) }) }
        remote[SettingKeys.SUB_MODE]?.let { v ->
            add(SRow.Pick("Subtitles", "", listOf("auto" to "Automatic", "always" to "Always on", "off" to "Off"), (v as? JsonPrimitive)?.content ?: "auto") { save(SettingKeys.SUB_MODE, JsonPrimitive(it)) })
        }
        if (o?.capability?.usable == true) add(SRow.Pick("Download on mobile data", "Off waits for Wi-Fi.", listOf("on" to "On", "off" to "Off"), if (o.book.settings.wifiOnly) "off" else "on") { v -> scope.launch { o.library.choose { it.copy(wifiOnly = v != "on") } } })
        add(SRow.Go("Look", "", app.aurora.silo.look.Looks.adult(Prefs.look).name, opens = true) { onLook() })
        add(SRow.Go("Your picture", "", app.aurora.silo.look.DrawnFaces.of(Prefs.faces[env.store.profile?.id])?.name ?: "Letter", opens = true) { nav.open(Page.Faces) })
    }
    Column { rows.forEachIndexed { i, r -> SettingLine(r, i == 0, i == rows.lastIndex) { open = it } } }
    open?.let { r -> ChoiceSheet(r.title, r.options, r.current, { r.set(it) }, find = "Find a language".takeIf { r.options.size > LONG }) { open = null } }
}

/** So many pages of a search show their settings live. */
private const val LIVE_PAGES = 4

/** What a search found on one page: the settings themselves, or the way to one that has no row of its own. */
@Composable
private fun Found(names: List<String>, rows: List<SRow>, onPick: ((SRow.Pick) -> Unit)?, onWay: (String) -> Unit) = Column {
    names.forEachIndexed { i, name ->
        val row = rows.firstOrNull { it.title == name && it !is SRow.Head }
        if (row != null && onPick != null) SettingLine(row, i == 0, i == names.lastIndex, onPick = onPick)
        else Line(name, "", "", i == 0, i == names.lastIndex, opens = true) { onWay(name) }
    }
}

/** One Settings page on its own, as a phone opens it. */
@Composable
fun SettingsPageScreen(id: String, at: String? = null) {
    SkyBox { Headed(SettingsPages.byId[SettingsPages.idOf(id)]?.title.orEmpty(), column = COLUMN.dp) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { SettingsPageBody(id, inPane = false, at = at) }
    } }
}

/**
 * The rows of one page. What the app can change, it changes, saved on Silo so the web app and
 * other devices agree. What needs a browser names the web page that does it.
 */
@Composable
private fun SettingsPageBody(asked: String, inPane: Boolean, at: String? = null, only: List<String>? = null, onWay: (String) -> Unit = {}) {
    val id = SettingsPages.idOf(asked)
    val page = SettingsPages.byId[id] ?: return
    if (id == "look") {
        if (only != null) { Found(only, emptyList(), null, onWay); return }
        Column(Modifier.widthIn(max = COLUMN.dp).fillMaxSize()) {
            if (inPane) T(page.title, Type.page, Modifier.padding(horizontal = G.gutter).semantics { heading() })
            LookChooser(kids = false)
        }
        return
    }
    val env = LocalEnv.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val c = env.catalog
    var remote by remember(id) { mutableStateOf<Map<String, JsonElement>>(emptyMap()) }
    var data by remember(id) { mutableStateOf(PageData()) }
    var loading by remember(id) { mutableStateOf(true) }
    var measured by remember(id) { mutableStateOf(0) }
    var lost by remember(id) { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }
    var open by remember { mutableStateOf<SRow.Pick?>(null) }
    var settingPin by remember { mutableStateOf(false) }
    var doorPin by remember { mutableStateOf(false) }
    var scoreKey by remember { mutableStateOf(false) }
    var rowsOpen by remember { mutableStateOf(false) }
    /** Devices and sign-ins taken away whose Undo is still open, by id. */
    val gone = remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    var actions by remember { mutableStateOf<Triple<String, List<Pair<String, String>>, (String) -> Unit>?>(null) }
    LaunchedEffect(id, reload, env.store.profile?.id, env.demo) {
        val told = askSettings(c, keysOf(id))
        // What was read before stays on the page when a second reading fails.
        if (told != null) remote = told
        val fresh = loadPage(id, c)
        lost = told == null || fresh.lost
        if (!fresh.lost) data = fresh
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

    /** The server's on or off, said in the three words the intros have. It knows no Never: this device keeps that. */
    fun skipPick(key: String, kind: String, title: String, help: String): SRow? {
        val v = remote[key] ?: return null
        return SRow.Pick(title, help, listOf("ask" to "Ask", "always" to "Always", "never" to "Never"), Roaming.skipWord(kind, v.toString() == "true")) { pick ->
            Prefs.chooseSkipNever(kind, pick == "never")
            save(key, JsonPrimitive(pick == "always"))
        }
    }

    // What only the web app can do opens there, in the browser. The demo has no server to open.
    val browser = androidx.compose.ui.platform.LocalUriHandler.current
    fun web(title: String, help: String, path: String = page.web): SRow.Go {
        val server = env.store.server?.takeIf { !env.demo }
        return if (server == null) SRow.Go(title, "$help This is on your server's web page.")
        else SRow.Go(title, "$help Opens your server's web page, ${webAddress(server, path)}.", web = true) {
            runCatching { browser.openUri((if (server.startsWith("http://")) "http://" else "https://") + webAddress(server, path)) }.onFailure { Notice.show("No browser opened. Go to ${webAddress(server, path)}") }
        }
    }

    val onOff = listOf("on" to "On", "off" to "Off")
    fun b(v: Boolean) = if (v) "on" else "off"
    val yes = JsonPrimitive(true)
    val no = JsonPrimitive(false)
    fun langs(none: String) = listOf<Pair<JsonElement, String>>(JsonNull to none) + languagesFor(listOf(SettingKeys.AUDIO_LANG, SettingKeys.SUB_LANG, SettingKeys.METADATA_LANG).mapNotNull { (remote[it] as? JsonPrimitive)?.takeIf { v -> v.isString }?.content } + "en").map { JsonPrimitive(it.first) to it.second }
    val seconds = listOf(5, 10, 15, 30, 45, 60, 90).map { JsonPrimitive(it) to "$it seconds" }

    val offline = rememberOffline()
    val signOut = rememberSignOut()
    val rows: List<SRow> = buildList {
        if (lost) add(SRow.Go("Couldn't reach your server", "What it keeps for this profile shows here once it answers.", "Try again") { reload++ })
        when (id) {
            "playback" -> {
                remotePick(SettingKeys.QUALITY, "Preferred quality", "Where each title starts. Auto picks the best your device and connection carry.",
                    listOf("auto" to "Auto", "original" to "Original file", "2160p" to "4K", "1080p" to "1080p", "720p" to "720p", "480p" to "480p").map { JsonPrimitive(it.first) to it.second })?.let(::add)
                remotePick(SettingKeys.MAX_BITRATE, DATA_HOUR, "Auto never asks for more than this. For a slow or metered line.",
                    listOf<Pair<JsonElement, String>>(JsonNull to "No limit") + listOf(80_000, 40_000, 20_000, 12_000, 8_000, 4_000, 2_000).map { JsonPrimitive(it) to hourText(it) + "\n" + kbpsText(it) })?.let(::add)
                add(SRow.Pick("Picture size", "Fit shows the whole picture. Fill covers the screen and trims the edges.",
                    listOf("fit" to "Fit", "fill" to "Fill"), Prefs.pictureFit) { Prefs.choosePictureFit(it) })
                if (env.smallWindow) add(SRow.Pick(SMALL_WINDOW, "The film goes on in a corner while you use another app. Off pauses it.", onOff, b(Prefs.smallWindow)) { Prefs.chooseSmallWindow(it == "on") })
                if (env.louderVoices) add(SRow.Pick(LOUDER, "Lifts speech and holds down loud effects.", onOff, b(Prefs.louderVoices)) { Prefs.chooseLouderVoices(it == "on") })
                add(SRow.Head("Skipping"))
                remotePick(Roaming.SKIP_MODE, "Skip intros", "Ask shows a Skip Intro button. Always skips by itself.",
                    listOf("ask" to "Ask", "always" to "Always", "never" to "Never").map { JsonPrimitive(it.first) to it.second })?.let(::add)
                skipPick(Roaming.SKIP_RECAP, "recap", "Skip recaps", "Ask shows a Skip Recap button. Always skips by itself. Never shows no button on this device.")?.let(::add)
                skipPick(Roaming.SKIP_CREDITS, "credits", "Skip credits", "Always jumps past the credits of films and episodes with no scene after them. Never shows no button on this device.")?.let(::add)
                remotePick(SettingKeys.SKIP_BACK, "Rewind interval", "How far the player's back button goes.", seconds)?.let(::add)
                remotePick(SettingKeys.SKIP_FORWARD, "Fast-forward interval", "How far the player's forward button goes.", seconds)?.let(::add)
                add(SRow.Head("Next episode"))
                remotePick(SettingKeys.AUTO_NEXT, "Autoplay", "The next episode starts by itself. Off waits for a tap at the end of each episode, on every device.", listOf(yes to "On", no to "Off"))?.let(::add)
                remotePick(SettingKeys.NEXT_PROMPT, "Offer the next episode", "How long before the end the next episode is offered. An episode with marked credits offers it as they start.",
                    listOf(0 to "At the end", 10 to "10 seconds before", 20 to "20 seconds before", 30 to "30 seconds before", 45 to "45 seconds before", 60 to "1 minute before", 90 to "90 seconds before", 120 to "2 minutes before")
                        .map { JsonPrimitive(it.first) to it.second })?.let(::add)
                add(SRow.Pick("Count down for", "How long the countdown runs before the next episode starts, on this device.",
                    listOf("5" to "5 seconds", "10" to "10 seconds", "20" to "20 seconds") + (if (Prefs.nextCountdown == 0) listOf("0" to "It waits for you") else emptyList()), Prefs.nextCountdown.toString()) { Prefs.chooseNextCountdown(it.toInt()) })
                if (env.asksStill) add(SRow.Pick(STILL, "The next episode waits when nobody touched the player for that many.",
                    app.aurora.silo.lounge.StillWatching.counts.map { "$it" to if (it == 0) "Never" else "After $it episodes" }, Prefs.stillEpisodes.toString()) { Prefs.chooseStillEpisodes(it.toInt()) })
                add(SRow.Pick("Go back on resume", "Resume a few seconds early, so you catch the line you stopped on.",
                    listOf("0" to "Off", "5" to "5 seconds", "10" to "10 seconds", "30" to "30 seconds"), Prefs.resumeRewind.toString()) { Prefs.chooseResumeRewind(it.toInt()) })
                addAll(placeRows(env))
                // The first films show one each. Here they stand for good.
                if (env.pictureTouches) { add(SRow.Head("Touches on the picture")); PictureTouches.all.forEach { add(SRow.Go(it.how, it.does)) } }
            }
            "downloads" -> {
                val o = offline
                val cap = o?.capability
                if (o != null && cap?.usable == true) {
                    add(SRow.Pick("Download quality", if (cap.converts) "Smaller copies are made by your server first, which takes a while. Automatic takes ${qualityWord(OfflineRules.preset(cap, OfflineSettings.AUTO), cap)}."
                        else "Your server sends each file as it is. It makes no smaller copies for this account.",
                        (listOf(OfflineSettings.AUTO) + OfflineRules.offered(cap)).map { it to qualityWord(it, cap) + (if (it == OfflineSettings.AUTO) "" else "\n" + OfflineRules.presetName(it, cap)) }, o.book.settings.quality.takeIf { it in cap.presets } ?: OfflineSettings.AUTO) { v ->
                        scope.launch { o.library.choose { it.copy(quality = v) } }
                    })
                    add(SRow.Pick("Download on mobile data", "Off waits for Wi-Fi. A film takes 2 to 60 GB as it is.", onOff, b(!o.book.settings.wifiOnly)) { v -> scope.launch { o.library.choose { it.copy(wifiOnly = v != "on") } } })
                    add(SRow.Pick("Delete after watching", "Takes a title off this ${o.device} once you watched it to the end.", onOff, b(o.book.settings.deleteWatched)) { v -> scope.launch { o.library.choose { it.copy(deleteWatched = v == "on") } } })
                } else add(SRow.Go("Downloads", when {
                    env.demo -> "The demo library has nothing to download."
                    o == null -> "This app keeps no titles for watching without a connection yet."
                    cap == null -> "Your server did not answer. Try again once you are connected."
                    else -> "Your server does not offer downloads to this account. Ask whoever runs it."
                }))
                if (o != null && o.mine.isNotEmpty()) add(SRow.Go(DELETE_ALL, "${o.mine.size} on this ${o.device} for this profile.", OfflineRules.size(o.library.used(o.mine))) {
                    val size = OfflineRules.size(o.library.used(o.mine))
                    Ask.put(Ask.Question("Delete all downloads?", "This frees $size on this ${o.device}. What you watched stays marked.", listOf(
                        Ask.Choice("Delete ${o.mine.size}, $size", danger = true) { away(o, o.mine.map { it.key }, "${o.mine.size} download${if (o.mine.size == 1) "" else "s"} deleted, $size free again") },
                    )))
                })
            }
            "language" -> {
                remotePick(SettingKeys.AUDIO_LANG, "Audio language", "Silo picks this audio track when a title has it.", langs("Original language"))?.let(::add)
                remotePick(SettingKeys.SUB_MODE, "Subtitles", "Automatic turns them on when the audio isn't in your subtitle language.",
                    listOf("auto" to "Automatic", "always" to "Always on", "off" to "Off").map { JsonPrimitive(it.first) to it.second })?.let(::add)
                remotePick(SettingKeys.SUB_LANG, "Subtitle language", "The language Silo looks for first.", langs("Same as audio"))?.let(::add)
                remotePick(SettingKeys.FORCED, "Forced subtitles", "Lines for foreign speech and signs in a film that is otherwise in your language.", listOf(yes to "Show", no to "Hide"))?.let(::add)
                remotePick(SettingKeys.METADATA_LANG, "Title and description language", "The language of titles, descriptions and artwork, when Silo has it.", langs("Server default"))?.let(::add)
                add(SRow.Head("How subtitles look here"))
                addAll(subtitleRows())
                if (remote.isEmpty() && !loading && !lost) add(SRow.Go("Languages", "This server keeps no language settings for profiles. The player's audio and subtitle menus still work."))
            }
            "kids" -> {
                val name = env.store.profile?.name ?: "this profile"
                val auto = if (env.store.profile?.isChild == true) "On for a child's profile, and $name is one." else "On for a child's profile. $name is not one."
                add(SRow.Pick("Kids mode", "A Home made for a child, and an age check on every list in the app. $auto A PIN guards Settings, Switch profile and Sign out, or ${if (env.deviceLock() != null) "this device's screen lock" else "your Silo password"}.", KIDS_MODES, Prefs.kidsMode) { v ->
                    val was = KidsMode.on
                    fun put() {
                        Prefs.chooseKidsMode(v)
                        KidsMode.apply(env, true)
                        if (KidsMode.on != was) { nav.anew(); Notice.show(if (KidsMode.on) "Kids mode is on. Grown-ups, on Home, leads back here." else "Kids mode is off for $name") }
                    }
                    // The PIN comes before the mode: once a child's pages are open nobody sets one.
                    if (!was && (v == "on" || v == "auto" && env.store.profile?.isChild == true)) GrownUps.before(env, hand = true) { put() } else put()
                })
                // The switch itself stands first; whoever wants a profile for the child finds that right under it.
                if (!loading && !lost && data.children.isEmpty() && env.store.profile?.isChild != true)
                    add(web("Add a child", "Make a profile for them there and mark it as a child's. Here it opens in Kids mode by itself, with an age limit of its own.", "profiles"))
                fun level(who: String, now: String, set: (String) -> Unit) = SRow.Pick("Age limit" + (if (who.isEmpty()) "" else " for $who"), Kids.level(now).note,
                    app.aurora.silo.discover.KidsLevel.entries.map { it.key to "${it.label}. ${it.note.substringBefore(". ").trimEnd('.')}" }, now, set)
                // This profile's own limit counts only while its pages are a child's. Until then it is no setting of theirs.
                if (KidsMode.on) add(level("", Prefs.kidsLevel) { v -> Prefs.chooseKidsLevel(v); KidsMode.fresh() })
                if (KidsMode.on) add(SRow.Go(GROWN_PIN, "It is set outside Kids mode, so that no child can set it: open your own profile, or turn Kids mode off.", if (Prefs.grownPin.isEmpty()) "Not set" else "Set"))
                else add(SRow.Go(GROWN_PIN, "Four digits open Settings, Switch profile and Sign out in Kids mode. Without a PIN ${if (env.deviceLock() != null) "this device's screen lock does" else "your Silo password does"}. After three wrong tries the pad rests, longer each time.", if (Prefs.grownPin.isEmpty()) "Not set" else "Set") {
                    if (Prefs.grownPin.isEmpty()) doorPin = true
                    else actions = Triple(GROWN_PIN, listOf("pin" to "Choose another PIN", "sum" to "Remove it")) { v ->
                        if (v == "pin") doorPin = true else { Prefs.chooseGrownPin(""); Notice.show(if (env.deviceLock() != null) "The screen lock opens the door now" else "The PIN is gone. Your Silo password opens the door now") }
                    }
                })
                add(SRow.Go(PLACE, app.aurora.silo.look.Looks.places(Kids.level(Prefs.kidsLevel)).let { all -> all.dropLast(1).joinToString { it.name } + " or " + all.last().name } + ". A child can change it from Home.", Prefs.kidsPlace.name) { nav.open(Page.Places) })
                val others = if (KidsMode.on) emptyList() else data.children.filter { it.id != env.store.profile?.id }
                if (others.isNotEmpty()) add(SRow.Head("Children on this device"))
                others.forEach { p -> add(level(p.name, Prefs.levelOf(p.id)) { v -> Prefs.chooseLevelFor(p.id, v); reload++ }) }
                add(SRow.Go("What passes", "A title passes when its certificate and its advised age are under the limit. Horror never passes. A title with no certificate passes only when it is filed as Family or Kids. Requests are off."))
                add(SRow.Go("Where the limit counts", "On this device only. Your server's own limit for the profile counts everywhere, and whoever runs the server sets it."))
            }
            "simple" -> {
                add(SRow.Go("Simple mode", "Large type, large pictures and three choices: Continue, Films and Series. A tap plays. No menus and no settings. A PIN of four digits leads back.", if (Prefs.simple) "On" else "Set up") { settingPin = true })
            }
            "devices" -> {
                add(SRow.Head(PLAYS_ON))
                if (data.devices.isEmpty() && !loading && !lost) add(SRow.Go("No devices yet", "Devices show here once they play something on this profile."))
                data.devices.filter { it.id !in gone }.forEach { d ->
                    val bits = listOfNotNull(d.platform.takeIf { it.isNotBlank() }, d.lastSeenAt.takeIf { it.length >= 10 }?.let { "Last used " + app.aurora.touch.library.dayWord(it) },
                        if (d.changedCount > 0) "${d.changedCount} setting${if (d.changedCount == 1) "" else "s"} of its own" else "Uses the profile's settings")
                    val opts = buildList {
                        if (d.changedCount > 0) add("reset" to "Use the profile's settings here")
                        if (!d.current) add("remove" to "Forget this device")
                    }
                    add(SRow.Go(d.shownName, bits.joinToString(" · "), if (d.current) "This device" else "", onClick = if (opts.isEmpty()) null else {{
                        actions = Triple(d.shownName, opts) { v ->
                            // The server hears after the five seconds of Undo.
                            if (v != "reset") gone[d.id] = true
                            Notice.undoable(if (v == "reset") "${d.shownName} now uses the profile's settings" else "${d.shownName} forgotten", { gone -= d.id }) {
                                runCatching { if (v == "reset") c.resetDeviceSettings(d.id) else c.removeDevice(d.id) }
                                    .onSuccess { reload++ }
                                    .onFailure { gone -= d.id; Notice.show("Nothing changed. " + failureText(it)) }
                            }
                        }
                    }}))
                }
                add(SRow.Head(SIGNED_IN))
                if (data.sessions.isEmpty() && !loading && !lost) add(SRow.Go("No sign-ins", "This server lists none for this account."))
                data.sessions.filter { it.id !in gone }.forEach { s ->
                    val bits = listOfNotNull(s.platform?.takeIf { it.isNotBlank() }, s.lastSeenAt?.takeIf { it.length >= 10 }?.let { "Last used " + app.aurora.touch.library.dayWord(it) })
                    val who = s.deviceName.ifBlank { "Unnamed device" }
                    add(SRow.Go(who, bits.joinToString(" · "), if (s.current) "This device" else "", onClick = if (s.current) null else {{
                        actions = Triple(who, listOf("end" to "Sign it out")) { _ ->
                            // As with a device forgotten, the server hears after the five seconds of Undo.
                            gone[s.id] = true
                            Notice.undoable("$who signed out", { gone -= s.id }) {
                                runCatching { c.endLoginSession(s.id) }.onSuccess { reload++ }.onFailure { gone -= s.id; Notice.show("Nothing changed. " + failureText(it)) }
                            }
                        }
                    }}))
                }
            }
            "title-pages" -> {
                add(SRow.Head("Cards"))
                add(SRow.Pick("Score on cards", "Draws one score on every poster and card. Best available takes IMDb, then the Tomatometer, then TMDB. A title your server has no score for shows none.",
                    listOf("off" to "Off", "imdb" to "IMDb", "rt" to "Rotten Tomatoes", "best" to "Best available"), Prefs.cardScore) { Prefs.chooseCardScore(it) })
                add(SRow.Pick("Ribbons on posters", "A few words on a series: New episode, Returns 12 Jan, Ended or Cancelled. From what Silo knows of the series and its calendar.", onOff, b(Prefs.posterRibbons)) { Prefs.choosePosterRibbons(it == "on") })
                add(SRow.Head("Title pages"))
                remotePick(SettingKeys.TITLE_ART, "Show title art", "The title's logo over its artwork. Off sets the name in type.", listOf(yes to "On", no to "Off"))?.let(::add)
                remotePick(Roaming.HIDE_IMAGES, "Hide stills of unwatched episodes", "Blurs the pictures of episodes after the one you're on.", listOf(no to "Off", yes to "On"))?.let(::add)
                remotePick(Roaming.HIDE_TEXT, "Hide descriptions of unwatched episodes", "Keeps what happens in later episodes out of sight.", listOf(no to "Off", yes to "On"))?.let(::add)
                add(SRow.Pick("Hide film plots until watched", "Keeps the plot of a film you have not seen off its page. Tap the hidden plot to read it.", onOff, b(Prefs.hidePlots)) { Prefs.chooseHidePlots(it == "on") })
                add(SRow.Pick("Ages in the cast", "Under each name: the age in the film and the age now. In the player's list of people, what you saw them in. The dates come from Silo and are kept on this device.", onOff, b(Prefs.castAges)) { Prefs.chooseCastAges(it == "on") })
                add(SRow.Pick("Verdict on title pages", "One word a title has earned by its scores, such as Acclaimed, Crowd-pleaser or Cult classic. Most titles earn none.", onOff, b(Prefs.titleVerdict)) { Prefs.chooseTitleVerdict(it == "on") })
                add(SRow.Pick("Awards on title pages", "Oscar wins and nominations of a film, and a laurel on the people who won for it. From a list kept in the app, up to the ceremony of ${app.aurora.silo.discover.Laurels.newestYear}.", onOff, b(Prefs.titleAwards)) { Prefs.chooseTitleAwards(it == "on") })
                addAll(SeriesSet.rows())
            }
            LIGHTS_PAGE -> env.lights?.let { addAll(lightRows(env, it, scope)) }
            "mdblist" -> {
                val set = Prefs.mdbKey.isNotEmpty()
                add(SRow.Go(MDB_KEY, "Eleven sites' scores on title pages, with a free key of your own. With it you also sort and filter by any of them. MDBList allows a free key 1,000 requests a day. This device asks for each title page you open, and for a hundred titles at once in a list, and keeps the answers for a week. For Japanese series it also asks AniList. Neither learns who you are on Silo.",
                    if (set) "Set" else "Not set") { scoreKey = true })
                add(SRow.Head("Scores shown"))
                val chosen = app.aurora.silo.ScoreSource.chosen(Prefs.scoreSources.takeIf { it != "all" })
                app.aurora.silo.ScoreSource.entries.forEach { s ->
                    add(SRow.Pick(s.long, "", onOff, b(s in chosen)) { v ->
                        val now = if (v == "on") chosen + s else chosen - s
                        Prefs.chooseScoreSources(if (now.size == app.aurora.silo.ScoreSource.entries.size) "all" else app.aurora.silo.ScoreSource.save(now))
                    })
                }
            }
            "home-screen" -> {
                add(SRow.Pick(OTHER_TONGUES, "Films and series that are not in English. In International they have a page of their own, and Home, All films and All series stay in English.",
                    listOf("apart" to "In International", "mixed" to "Among all titles"), if (Prefs.foreignApart) "apart" else "mixed") { Prefs.chooseForeignApart(it == "apart") })
                add(SRow.Pick("Providers on Home", "A row with the streaming services and channels your server holds titles from. Each opens as a page in its own colours, films and series together.", onOff, b(Prefs.providerRow)) { Prefs.chooseProviderRow(it == "on") })
                add(SRow.Pick(DUEL_SERIES, "Poster Duels in the Lounge asks about series you have finished as well as films.", onOff, b(DuelTable.series(env))) { DuelTable.setSeries(env, it == "on") })
                remotePick(SettingKeys.NEXT_UP_MODE, "Continue watching and Next Up", "One row for titles you're part way through and the next episodes, or a row each.",
                    listOf("combined" to "One row", "separate" to "Two rows").map { JsonPrimitive(it.first) to it.second })?.let(::add)
                remotePick(SettingKeys.NEW_FIRST, "New episodes first in Next Up", "Episodes that just came out go ahead of ones you left waiting.", listOf(no to "Off", yes to "On"))?.let(::add)
                remotePick(SettingKeys.HIDE_WATCHED, "Hide watched titles in rows", "Finished films and series drop out of Home and genre rows. Continue watching stays.", listOf(no to "Off", yes to "On"))?.let(::add)
                remotePick(SettingKeys.AUTO_REQUEST, "Request titles saved to My List", "A title you save that your server lacks is requested for you.", listOf(yes to "On", no to "Off"))?.let(::add)
                if (data.rows.isNotEmpty()) {
                    val off = data.rows.count { it.hidden }
                    add(SRow.Go(HOME_ROWS, "Which rows Home shows, and in what order. It holds on every device this profile uses.", if (off == 0) "All shown" else "$off hidden") { rowsOpen = true })
                    add(SRow.Go("Add a row", "Genres, decades and more, from what your server can make a row of.") {
                        // The sheet opens at the tap and says that it asks. Closed meanwhile, it stays closed.
                        val wait: Triple<String, List<Pair<String, String>>, (String) -> Unit> = Triple("Add a row to Home\nAsking your server…", emptyList()) {}
                        actions = wait
                        scope.launch {
                            val all = runCatching { c.rowRecipes() }.getOrElse { if (actions === wait) actions = null; Notice.show(NO_REACH); return@launch }
                            if (actions !== wait) return@launch
                            if (all.isEmpty()) { actions = null; Notice.show("Your server has no more rows to offer") }
                            else actions = Triple("Add a row to Home", all.mapIndexed { i, r -> "$i" to r.name }) { i -> val r = all[i.toInt()]; Notice.show("Adding ${r.name}…"); scope.launch {
                                runCatching {
                                    val id = c.addHomeRow(r, data.rows.size)
                                    // The server puts it last, where nobody looks for what was just added: it goes first, below what was begun.
                                    val rows = c.homeRowSettings()
                                    val order = newRowFirst(rows, id)
                                    // It is there already: an order that is not taken leaves it last, and no more.
                                    if (order.map { it.id } == rows.map { it.id }) rows else try { c.saveHomeRows(order); c.homeRowSettings() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { rows }
                                }.onSuccess { data = data.with(it); Fresh.ask(); Notice.show("${r.name} is now " + if (it.firstOrNull()?.name(r) == true) "the first row of Home" else if (it.lastOrNull()?.name(r) == true) "the last row of Home" else "the first row below Continue watching") }.onFailure { Notice.show(NO_REACH) }
                            } }
                        }
                    })
                } else if (!loading && !lost) add(web(HOME_ROWS, "Hide, add and order Home's rows."))
                data.taste?.let { add(SRow.Go("Your taste", it)) }
                add(web("Taste and matches", "How your matches are worked out, and what they rest on.", "personalize"))
                add(SRow.Pick(app.aurora.silo.lounge.OnThisDay.LABEL, "A Home row with the films and series that came out on today's date in earlier years, and what you watched on it. It stands only on days with something to show.", onOff, b(LoungeTwo.dayRow(env))) { LoungeTwo.setDayRow(env, it == "on") })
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
                if ((data.libraries.isEmpty() || SettingKeys.HIDDEN_LIBRARIES !in remote) && !loading && !lost) add(SRow.Go("Libraries", "This server keeps no library choices for profiles."))
            }
            "notifications" -> {
                val a = data.alerts
                if (a == null) { if (!loading && !lost) add(SRow.Go("Notifications", "This server keeps no alerts for profiles.")) }
                else {
                    // The switch turns under the finger. A server that does not take it turns it back, with a word.
                    fun put(want: NotificationPrefs, send: suspend () -> Unit) {
                        data = data.with(want)
                        scope.launch { runCatching { send() }.onFailure { data = data.with(a); Notice.show("Couldn't save that to Silo. Try again.") } }
                    }
                    add(SRow.Pick("Alerts", "New episodes of series you watch, and requests that arrive, in Notifications.", onOff, b(a.enabled)) { v ->
                        put(a.copy(enabled = v == "on")) { c.setNotificationPrefs(enabled = v == "on") }
                    })
                    add(SRow.Pick("New episodes", "An alert when a series you watch gets a new episode.", onOff, b(a.notifyNextUp)) { v ->
                        put(a.copy(notifyNextUp = v == "on")) { c.setNotificationPrefs(nextUp = v == "on") }
                    })
                }
            }
            "account" -> {
                add(SRow.Go("Server", if (env.demo) "The demo library, on this device." else env.store.server.orEmpty()))
                add(SRow.Go("Switch profile", env.store.profile?.name?.let { "$it is watching now." } ?: "Change who is watching.") { env.store.profile = null; env.store.profileToken = null; nav.reset(Gate.Profiles) })
                add(SRow.Go(if (env.demo) "Leave the demo" else "Sign out", if (env.demo) "Back to sign-in." else "Signs this device out of your Silo server.") {
                    signOut()
                })
                add(web(PASSWORD, "Change your password or link a sign-in method.", "account"))
            }
            "speed" -> {
                // Measured by the app as it is used. Nothing is sent anywhere.
                val now = remember(measured) { env.speed() }
                now.forEach { add(SRow.Go(it.title, it.help, it.value)) }
                add(SRow.Go("Measure again", "Use the app for a minute first. The numbers stay on this device.") { measured++ })
            }
            "app" -> {
                add(SRow.Go("Version", "${env.brandName} ${env.version}"))
                add(SRow.Go("About", "${env.brandName} is an independent app for Silo servers. It is not made by the Silo project."))
            }
        }
        addAll(titleDataRows(id, env, scope))
    // A heading over nothing says nothing: with the server away its rows are gone, so it goes too.
    }.let { all -> all.filterIndexed { i, r -> r !is SRow.Head || (i < all.lastIndex && all[i + 1] !is SRow.Head) } }

    val list = rememberLazyListState()
    val lead = 1 + (if (loading && rows.isEmpty()) 1 else 0) + (if (id == "downloads" && offline?.shown == true) 1 else 0)
    // Search led here for one setting: the page opens on it and lights it for a moment.
    var lit by remember(id, at) { mutableStateOf(at) }
    LaunchedEffect(at, loading) {
        val i = rows.indexOfFirst { it.title == at }
        if (at == null || loading || i < 0) return@LaunchedEffect
        list.scrollToItem((lead + i - 1).coerceAtLeast(0))
        kotlinx.coroutines.delay(1_600)
        lit = null
    }
    if (only != null) Found(only, rows, { open = it }, onWay)
    else LazyColumn(Modifier.widthIn(max = COLUMN.dp).fillMaxSize(), list, contentPadding = PaddingValues(start = G.gutter, end = G.gutter, bottom = foot(32))) {
        item(key = "title") {
            Column(Modifier.padding(bottom = 12.dp)) {
                if (inPane) T(page.title, Type.page, Modifier.semantics { heading() })
                T(page.blurb, Type.body)
            }
        }
        if (loading && rows.isEmpty()) item(key = "wait") { Box(Modifier.fillMaxWidth().heightIn(min = 120.dp)) { Waiting() } }
        if (id == "downloads" && offline?.shown == true) item(key = "storage") { Box(Modifier.padding(bottom = 8.dp)) { StorageBar(offline) } }
        items(rows.size) { i ->
            if (rows[i].title == "Subtitle size") SubtitleSample(Modifier.padding(bottom = 8.dp))
            SettingLine(rows[i], first = i == 0 || rows[i - 1] is SRow.Head, last = i == rows.lastIndex || rows[i + 1] is SRow.Head, lit = lit == rows[i].title) { r -> open = r }
        }
    }
    if (scoreKey) ScoreKeySheet { scoreKey = false }
    LightSheets()
    WarningsKeyHost()
    if (settingPin) PinSetUp("Simple mode", "Choose a PIN of four digits. It leads back to the full app.", { settingPin = false }) { Prefs.chooseSimple(true, it); nav.anew() }
    if (doorPin) PinSetUp("A PIN for grown-ups", "Choose four digits a child won't guess. They open Settings, Switch profile and Sign out.", { doorPin = false }) { Prefs.chooseGrownPin(it); Notice.show("The PIN opens the grown-ups' door now") }
    if (rowsOpen) HomeRowsSheet(ownRowIn(env, data.rows), { rowsOpen = false }) { with -> val next = ownRowOut(env, with)
        val was = data.rows
        fun put(rows: List<app.aurora.silo.SectionSetting>) { data = data.with(rows) }
        put(next)
        Notice.undoable("Home rows changed", undo = { put(was) }) {
            runCatching { c.saveHomeRows(next) }.onSuccess { Fresh.ask() }.onFailure { put(was); Notice.show("Couldn't save that to Silo. Your rows are as they were.") }
        }
    }
    open?.let { r -> ChoiceSheet(r.title, r.options, r.current, { r.set(it) }, find = "Find a language".takeIf { r.options.size > LONG }) { open = null } }
    actions?.let { (title, opts, run) -> ChoiceSheet(title, opts, null, { run(it) }) { actions = null } }
}

/** A list longer than this has a field to find a word in. Only the languages are. */
private const val LONG = 30
internal const val HOME_ROWS = "Home rows"
internal const val OTHER_TONGUES = "Titles in other languages"

private fun app.aurora.silo.SectionSetting.name(r: app.aurora.silo.RowRecipe): Boolean = isCustom && title == r.name

/** The row at [i] one place up or down. At either end nothing changes. */
internal fun <E> List<E>.shifted(i: Int, by: Int): List<E> = if (i !in indices || i + by !in indices) this else toMutableList().apply { add(i + by, removeAt(i)) }

/** Home's rows: a tap hides one or shows it, the arrows move it. The server hears of it once, when the sheet is closed. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun HomeRowsSheet(rows: List<app.aurora.silo.SectionSetting>, onClose: () -> Unit, onSave: (List<app.aurora.silo.SectionSetting>) -> Unit) {
    var now by remember { mutableStateOf(rows) }
    val end = { if (now != rows) onSave(now); onClose() }
    LowSheet(end) {
        val leave = LocalLeave.current ?: { then -> then() }
        Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars)) {
            Row(Modifier.padding(start = 24.dp, end = 12.dp, top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                T(HOME_ROWS, Type.sheet, Modifier.weight(1f).semantics { heading() })
                Box(Modifier.size(48.dp).clickable(role = Role.Button) { leave(end) }.semantics { contentDescription = "Close" }, contentAlignment = Alignment.Center) { Icon(Icons.close, null, Modifier.size(22.dp), tint = G.ink) }
            }
            T("Tap a row to hide it or show it. The arrows move it, the first one to the top.", Type.meta, Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                itemsIndexed(now, key = { _, r -> r.id }) { i, r ->
                    Row(Modifier.animateItem().fillMaxWidth().padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).heightIn(min = 56.dp).clickable(role = Role.Switch) { now = now.map { if (it.id == r.id) it.copy(hidden = !it.hidden) else it } }
                            .semantics(mergeDescendants = true) { contentDescription = r.label + if (r.hidden) ", hidden" else ", shown" }, verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (r.hidden) Icons.eyeOff else Icons.eye, null, Modifier.size(24.dp), tint = if (r.hidden) G.muted else G.ink)
                            Gap(w = 16.dp)
                            T(r.label, Type.title, Modifier.weight(1f), color = if (r.hidden) G.muted else G.ink, maxLines = 2)
                        }
                        listOf(Triple(-i, Icons.toTop, "to the top"), Triple(-1, Icons.chevronUp, "up"), Triple(1, Icons.chevronDown, "down")).forEach { (by, icon, way) ->
                            val can = by != 0 && i + by in now.indices
                            Box(Modifier.size(48.dp).clickable(can, role = Role.Button) { now = now.shifted(i, by) }.semantics { contentDescription = "Move ${r.label} $way" }, contentAlignment = Alignment.Center) {
                                Icon(icon, null, Modifier.size(24.dp), tint = if (can) G.ink else G.muted.copy(alpha = 0.3f))
                            }
                        }
                    }
                }
            }
            Gap(h = 12.dp)
        }
    }
}

/** How subtitles look on this device. The player's own panel changes the same choices. */
internal fun subtitleRows(): List<SRow.Pick> = listOf(
    SRow.Pick("Subtitle size", "", SUB_SIZES.map { it.toString() to subSizeWord(it) }, Prefs.subSize.toString()) { Prefs.chooseSubSize(it.toInt()) },
    SRow.Pick("Subtitle colour", "", SUB_COLOURS, Prefs.subColor) { Prefs.chooseSubColor(it) },
    SRow.Pick("Behind the letters", "", SUB_GROUNDS, Prefs.subGround) { Prefs.chooseSubGround(it) },
    SRow.Pick("Subtitle height", "", SUB_HEIGHTS, Prefs.subHeight) { Prefs.chooseSubHeight(it) },
)

val SUB_SIZES = listOf(75, 100, 125, 150, 200)
fun subSizeWord(v: Int): String = when (v) { 75 -> "Small"; 100 -> "Normal"; 125 -> "Large"; 150 -> "Larger"; 200 -> "Largest"; else -> "$v%" }
val SUB_COLOURS = listOf("white" to "White", "yellow" to "Yellow", "cyan" to "Light blue", "green" to "Green")
val SUB_GROUNDS = listOf("shadow" to "Shadow", "outline" to "Outline", "box" to "Dark box")
val SUB_HEIGHTS = listOf("low" to "Low", "middle" to "Middle", "high" to "High")
fun subColour(key: String): Color = when (key) { "yellow" -> Color(0xFFFFE45C); "cyan" -> Color(0xFF8BE9FF); "green" -> Color(0xFF9CF29C); else -> Color.White }

/** Two lines of subtitle over a night picture, drawn as the player will draw them. */
@Composable
internal fun SubtitleSample(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(132.dp).clip(RoundedCornerShape(G.rCard)).background(Brush.verticalGradient(listOf(Color(0xFF31506E), Color(0xFF8C6A4E), Color(0xFF1B1D22)))), contentAlignment = Alignment.BottomCenter) {
        val up = when (Prefs.subHeight) { "high" -> 44.dp; "middle" -> 26.dp; else -> 10.dp }
        val box = Prefs.subGround == "box"
        T("This is how subtitles look.", Type.title.copy(
            fontSize = (16 * Prefs.subSize / 100f).sp, lineHeight = (21 * Prefs.subSize / 100f).sp, fontWeight = FontWeight.Medium,
            shadow = if (box) null else androidx.compose.ui.graphics.Shadow(Color.Black, androidx.compose.ui.geometry.Offset(0f, 2f), if (Prefs.subGround == "outline") 3f else 10f),
        ), Modifier.padding(start = 16.dp, end = 16.dp, bottom = up).then(if (box) Modifier.background(Color(0xB3000000), RoundedCornerShape(G.rSmall)).padding(horizontal = 8.dp, vertical = 2.dp) else Modifier), color = subColour(Prefs.subColor), align = TextAlign.Center, maxLines = 2)
    }
}

/** A new PIN, typed twice. [onPin] gets its hash. [later] says in words how to go on with none, and [without] does so: Cancel never does. */
@Composable
internal fun PinSetUp(title: String, line: String, onClose: () -> Unit, later: String? = null, without: () -> Unit = {}, onPin: (String) -> Unit) {
    var first by remember { mutableStateOf<String?>(null) }
    val f = first
    androidx.compose.runtime.key(f) {
        if (f == null) PadSheet(title, line, SimpleLock.DIGITS, hide = true, other = later?.let { it to without }, onClose = onClose) { pin -> first = pin; null }
        else PadSheet("$title, once more", "Type the same PIN again.", SimpleLock.DIGITS, hide = true, onClose = onClose) { pin ->
            if (pin != f) { first = null; Notice.show("Those two PINs differ. Start again."); null }
            else { onClose(); onPin(SimpleLock.hash(pin)); null }
        }
    }
}

/** One setting: its name and a line of help, its value on the right. On or off is a switch. */
@Composable
private fun SettingLine(row: SRow, first: Boolean, last: Boolean, lit: Boolean = false, onPick: (SRow.Pick) -> Unit) {
    when (row) {
        is SRow.Head -> T(row.title, Type.title, Modifier.padding(top = 24.dp, bottom = 8.dp).semantics { heading() })
        is SRow.Pick -> {
            val key = row.onKey
            if (key == null) Line(row.title, row.help, row.options.firstOrNull { it.first == row.current }?.second?.substringBefore("\n")?.substringBefore(". ") ?: "", first, last, opens = true, lit = lit) { onPick(row) }
            else Line(row.title, row.help, "", first, last, lit = lit, switch = row.current == key) { row.set(if (row.current == key) row.options.first { it.first != key }.first else key) }
        }
        is SRow.Go -> Line(row.title, row.help, row.value, first, last, opens = row.opens, web = row.web, lit = lit, onClick = row.onClick)
    }
}

/** A text longer than this is a paragraph: its first sentence stands under the setting, the rest behind [HOW]. */
private const val BRIEF = 96
internal const val HOW = "How it works"

/** The one line that explains a setting, and what else there is to say. A single long sentence stays whole. */
internal fun briefly(help: String): Pair<String, String?> {
    val end = help.indexOf(". ")
    return if (help.length <= BRIEF || end < 0) help to null else help.substring(0, end + 1) to help.substring(end + 2)
}

/** A line of a card: the first and last carry the round corners, a hairline parts the others. */
@Composable
private fun Line(title: String, help: String, value: String, first: Boolean, last: Boolean, opens: Boolean = false, web: Boolean = false, on: Boolean = false, lit: Boolean = false, switch: Boolean? = null, onClick: (() -> Unit)?) {
    val haptic = LocalHapticFeedback.current
    val round = G.rCard
    val (help, more) = remember(help) { briefly(help) }
    var told by rememberSaveable(title) { mutableStateOf(false) }
    // A long value beside a long line squeezes both: it goes below.
    val under = value.length > 8 && help.length > 72
    val shape = RoundedCornerShape(topStart = if (first) round else 0.dp, topEnd = if (first) round else 0.dp, bottomStart = if (last) round else 0.dp, bottomEnd = if (last) round else 0.dp)
    val ground by androidx.compose.animation.animateColorAsState(if (lit) G.accent.copy(alpha = 0.28f) else if (on) G.chosen else G.fill(0.07f), label = "line")
    Column(Modifier.fillMaxWidth().clip(shape).background(ground)) {
        Row(
            Modifier.fillMaxWidth()
                .then(when {
                    onClick == null -> Modifier
                    switch != null -> Modifier.toggleable(switch, role = Role.Switch) { haptic.flick(it); onClick() }
                    else -> Modifier.clickable(role = Role.Button) { if (!opens) haptic.notch(); onClick() }
                })
                // Its own name: on iPhone a line without one is named after the words in sight, and under the bar none are.
                .semantics { if (on) selected = true; if (onClick != null) contentDescription = listOf(title, help, value).filter { it.isNotBlank() }.joinToString(", ") }
                .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                T(title, Type.fact, color = G.ink, weight = FontWeight.SemiBold)
                if (help.isNotBlank()) T(help, Type.caption.copy(fontSize = 14.sp, lineHeight = 16.sp), Modifier.padding(top = G.leading), color = G.muted)
                if (under) T(value, Type.label, Modifier.padding(top = 8.dp), color = G.inkDim, maxLines = 2)
            }
            // What is switched off reads fainter, so a page of settings shows at a glance what is on.
            if (value.isNotEmpty() && !under) { Gap(w = 12.dp); T(value, Type.label, Modifier.widthIn(max = 160.dp), color = if (value == "Off") G.muted else G.inkDim, maxLines = 2, align = TextAlign.End) }
            if (switch != null) { Gap(w = 12.dp); SwitchMark(switch) }
            if (opens || web) { Gap(w = 8.dp); Icon(if (web) Icons.globe else Icons.chevronRight, null, Modifier.size(22.dp), tint = G.muted) }
        }
        if (more != null) {
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { told = !told }.semantics { contentDescription = "$HOW: $title"; stateDescription = if (told) "Open" else "Closed" }.heightIn(min = 48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                T(HOW, Type.label, color = G.inkDim)
                Gap(w = 4.dp)
                Icon(if (told) Icons.chevronUp else Icons.chevronDown, null, Modifier.size(16.dp), tint = G.muted)
            }
            if (told) T(more, Type.caption.copy(fontSize = 14.sp, lineHeight = 16.sp), Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), color = G.inkDim)
        }
        if (!last) Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(1.dp).background(G.line))
    }
}

/** The switch itself. The whole line takes the tap. */
@Composable
fun SwitchMark(on: Boolean) {
    val x by androidx.compose.animation.core.animateDpAsState(if (on) 22.dp else 2.dp, androidx.compose.animation.core.spring(0.7f, 600f), label = "switch")
    val ground by androidx.compose.animation.animateColorAsState(if (on) (if (G.bare) G.ink else G.accent) else G.fill(0.20f), label = "switch-ground")
    Box(Modifier.size(50.dp, 30.dp).clip(CircleShape).background(ground)) {
        Box(Modifier.offset(x = x, y = 2.dp).size(26.dp).shadow(2.dp, CircleShape).clip(CircleShape).background(if (on && (G.mono || G.bare)) Color.Black else Color.White))
    }
}
