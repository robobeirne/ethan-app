package app.aurora.touch

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.aurora.silo.Catalog
import app.aurora.silo.SettingKeys
import app.aurora.silo.SiloJson
import app.aurora.touch.design.Look
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

/**
 * This device's own choices for the profile in use, as the TV keeps its own: kept with [Keep]
 * under the profile's id, read again when the profile changes. Silo's roaming settings live on
 * the server; [Roaming] holds the few the screens read.
 */
object Prefs {
    private var profile = "none"
    private var keep: Keep = Keep.Memory

    /** The drawn face each profile wears on this device, by its id. Whoever has none shows the letter of their name. */
    var faces by mutableStateOf(emptyMap<String, String>()); private set
    /** The place a child's pages stand in. */
    var kidsLook by mutableStateOf("night"); private set
    var look by mutableStateOf("aurora"); private set
    /** off, imdb, rt or best. */
    var cardScore by mutableStateOf("off"); private set
    /** The scores a title page shows: [app.aurora.silo.ScoreSource] ids apart by commas, or "all". */
    var scoreSources by mutableStateOf("all"); private set
    /** The viewer's own MDBList key, one for this device. Empty: no question goes to MDBList. */
    var mdbKey by mutableStateOf(""); private set
    /** Titles in other languages stand in International alone. False: among all titles too. */
    var foreignApart by mutableStateOf(true); private set
    /** The streaming services and channels of the library as a row of tiles on Home, and that row as it last stood. */
    var providerRow by mutableStateOf(true); private set
    var providersKept = ""; private set
    /** Keeps an unseen film's plot off its page until a tap. */
    var hidePlots by mutableStateOf(false); private set
    /** Under each name in a title page's cast: the age in the film and the age now. And in the player's list of people, what you saw them in. */
    var castAges by mutableStateOf(true); private set
    /** A few words on a series poster: New episode, Returns 12 Jan, Ended. */
    var posterRibbons by mutableStateOf(true); private set
    /** One word a title has earned, on its page: Acclaimed, Cult classic. */
    var titleVerdict by mutableStateOf(true); private set
    /** Academy Award wins and nominations on a film's page and on the people who won. */
    var titleAwards by mutableStateOf(true); private set
    /** Seconds before the next episode starts by itself. 0: never. */
    var nextCountdown by mutableStateOf(10); private set
    /** Episodes in a row, untouched, before the player asks who is still there. 0 never asks. The counts are [app.aurora.silo.lounge.StillWatching]'s. */
    var stillEpisodes by mutableStateOf(STILL_EPISODES); private set
    /** Seconds a resume goes back, so the line you stopped on plays again. */
    var resumeRewind by mutableStateOf(5); private set
    /** The player's picture: "fit" shows all of it, "fill" covers the screen and trims the edges. The TV's key. */
    var pictureFit by mutableStateOf("fit"); private set

    /** Kids mode for this profile on this device: "auto" (on for a child's profile), "on" or "off". */
    var kidsMode by mutableStateOf("auto"); private set
    /** The age band Kids mode keeps to: a [app.aurora.silo.discover.KidsLevel] key. */
    var kidsLevel by mutableStateOf("kids"); private set
    /** Simple mode: large cards and three places. [simplePin] is the hash of the PIN that leaves it. */
    var simple by mutableStateOf(false); private set
    var simplePin = ""; private set
    /** The hash of the PIN that opens the grown-ups' door on this device; empty, a sum does. */
    var grownPin by mutableStateOf(""); private set

    /** How the player draws subtitles on this device: size in percent, colour, ground, height. */
    var subSize by mutableStateOf(100); private set
    var subColor by mutableStateOf("white"); private set
    var subGround by mutableStateOf("shadow"); private set
    var subHeight by mutableStateOf("low"); private set
    /** Lifts quiet speech and holds down loud effects. */
    var louderVoices by mutableStateOf(false); private set
    /** The skip buttons this device never shows, by the kind of range: recap, credits. The server keeps only on and off for these two. */
    var skipNever by mutableStateOf(emptySet<String>()); private set
    /** Leaving the app while a film plays keeps it going in a small window. */
    var smallWindow by mutableStateOf(true); private set

    /** What is read here is this profile's, on this device. */
    internal fun isFor(env: TouchEnv): Boolean = keep === env.keep && profile == (env.store.profile?.id ?: "none")

    fun load(env: TouchEnv) {
        keep = env.keep
        profile = env.store.profile?.id ?: "none"
        faces = app.aurora.silo.look.DrawnFaces.read(keep["prefs.faces"])
        look = app.aurora.silo.look.Looks.adult(read("look")).id
        kidsLook = app.aurora.silo.look.Looks.child(read("kidsLook")).id
        cardScore = read("cardScore") ?: "off"
        scoreSources = read("scoreSources") ?: "all"
        mdbKey = keep["prefs.mdbKey"].orEmpty()
        hidePlots = read("hidePlots") == "true"
        castAges = read("castAges") != "false"
        posterRibbons = read("posterRibbons") != "false"
        titleVerdict = read("titleVerdict") != "false"
        titleAwards = read("titleAwards") != "false"
        foreignApart = read("foreignApart") != "false"
        providerRow = read("providerRow") != "false"
        providersKept = read("providersKept").orEmpty()
        nextCountdown = read("nextCountdown")?.toIntOrNull() ?: 10
        stillEpisodes = read("stillEpisodes")?.toIntOrNull() ?: STILL_EPISODES
        resumeRewind = read("resumeRewind")?.toIntOrNull() ?: 5
        pictureFit = read("pictureFit")?.takeIf { it == "fill" } ?: "fit"
        kidsMode = read("kidsMode") ?: "auto"
        kidsLevel = read("kidsLevel") ?: "kids"
        PadGuard.keep = keep
        simplePin = read("simplePin").orEmpty()
        grownPin = keep["prefs.grownPin"].orEmpty()
        simple = read("simple") == "true" && simplePin.isNotEmpty()
        subSize = read("subSize")?.toIntOrNull() ?: 100
        subColor = read("subColor") ?: "white"
        subGround = read("subGround") ?: "shadow"
        subHeight = read("subHeight") ?: "low"
        louderVoices = read("louderVoices") == "true"
        skipNever = read("skipNever").orEmpty().split(',').filter { it.isNotEmpty() }.toSet()
        smallWindow = read("smallWindow") != "false"
        SeriesSet.load(env)
        Look.id = look
    }

    private fun read(name: String): String? = keep["prefs.$profile.$name"]
    private fun write(name: String, v: String) { keep["prefs.$profile.$name"] = v }

    fun chooseLook(v: String) { look = v; write("look", v); Look.id = v }
    /** [face] beside the name of whoever watches now, or their letter again when null. */
    fun chooseFace(face: String?) { val s = app.aurora.silo.look.DrawnFaces.write(faces, profile, face); keep["prefs.faces"] = s; faces = app.aurora.silo.look.DrawnFaces.read(s) }
    fun chooseKidsLook(v: String) { kidsLook = v; write("kidsLook", v); if (KidsMode.on) Look.child(v) }
    fun chooseCardScore(v: String) { cardScore = v; write("cardScore", v) }
    fun chooseScoreSources(v: String) { scoreSources = v; write("scoreSources", v) }
    fun chooseMdbKey(v: String) { mdbKey = v.trim(); keep["prefs.mdbKey"] = v.trim().ifEmpty { null } }
    /** What was read under the other choice is let go, and what is in view is asked for again. */
    fun chooseForeignApart(v: Boolean) { if (v == foreignApart) return; foreignApart = v; write("foreignApart", v.toString()); Memo.clear(); app.aurora.touch.library.Books.forget(); Fresh.ask() }
    fun chooseProviderRow(v: Boolean) { providerRow = v; write("providerRow", v.toString()) }
    fun keepProviders(v: String) { if (v == providersKept) return; providersKept = v; write("providersKept", v) }
    fun chooseHidePlots(v: Boolean) { hidePlots = v; write("hidePlots", v.toString()) }
    fun chooseCastAges(v: Boolean) { castAges = v; write("castAges", v.toString()) }
    fun choosePosterRibbons(v: Boolean) { posterRibbons = v; write("posterRibbons", v.toString()) }
    fun chooseTitleVerdict(v: Boolean) { titleVerdict = v; write("titleVerdict", v.toString()) }
    fun chooseTitleAwards(v: Boolean) { titleAwards = v; write("titleAwards", v.toString()) }
    fun chooseStillEpisodes(v: Int) { stillEpisodes = v; write("stillEpisodes", v.toString()) }
    fun chooseNextCountdown(v: Int) { nextCountdown = v; write("nextCountdown", v.toString()) }
    fun chooseResumeRewind(v: Int) { resumeRewind = v; write("resumeRewind", v.toString()) }
    fun chooseKidsMode(v: String) { kidsMode = v; write("kidsMode", v) }
    /** A new age brings the places of that age. */
    fun chooseKidsLevel(v: String) { kidsLevel = v; write("kidsLevel", v); if (KidsMode.on) Look.child(kidsPlace.id) }
    /** The place this child sees: the one chosen, or the first of those their age is offered. */
    val kidsPlace get() = app.aurora.silo.look.Looks.child(kidsLook, app.aurora.silo.discover.Kids.level(kidsLevel))
    /** The age band of another profile on this device, for a grown-up who sets it from their own. */
    fun levelOf(id: String): String = keep["prefs.$id.kidsLevel"] ?: "kids"
    fun chooseLevelFor(id: String, v: String) { if (id == profile) chooseKidsLevel(v) else keep["prefs.$id.kidsLevel"] = v }
    fun chooseSimple(on: Boolean, pin: String = simplePin) { simplePin = pin; simple = on; write("simplePin", pin); write("simple", on.toString()) }
    fun chooseGrownPin(hash: String) { grownPin = hash; keep["prefs.grownPin"] = hash }
    fun clearPins() { chooseGrownPin(""); chooseSimple(false, "") }
    fun chooseSubSize(v: Int) { subSize = v; write("subSize", v.toString()) }
    fun chooseSubColor(v: String) { subColor = v; write("subColor", v) }
    fun chooseSubGround(v: String) { subGround = v; write("subGround", v) }
    fun chooseSubHeight(v: String) { subHeight = v; write("subHeight", v) }
    fun chooseSmallWindow(v: Boolean) { smallWindow = v; write("smallWindow", v.toString()) }
    fun chooseLouderVoices(v: Boolean) { louderVoices = v; write("louderVoices", v.toString()) }
    fun chooseSkipNever(kind: String, never: Boolean) { skipNever = if (never) skipNever + kind else skipNever - kind; write("skipNever", skipNever.joinToString(",")) }
    fun choosePictureFit(v: String) { pictureFit = v; write("pictureFit", v) }
}

/** The profile's roaming settings the touch screens and players read, loaded from Silo once a profile. */
object Roaming {
    const val HIDE_IMAGES = "catalog.hide_unwatched_episode_images"
    const val HIDE_TEXT = "catalog.hide_unwatched_episode_overviews"
    const val SKIP_MODE = "playback.intro_skip_mode"
    const val SKIP_CREDITS = "playback.auto_skip_credits"
    const val SKIP_RECAP = "playback.auto_skip_recap"
    val KEYS = listOf(HIDE_IMAGES, HIDE_TEXT, SKIP_MODE, SKIP_CREDITS, SKIP_RECAP, SettingKeys.SKIP_BACK, SettingKeys.SKIP_FORWARD,
        SettingKeys.AUTO_NEXT, SettingKeys.NEXT_PROMPT, SettingKeys.TITLE_ART, SettingKeys.AUDIO_LANG, SettingKeys.SUB_MODE, SettingKeys.SUB_LANG)

    var values by mutableStateOf<Map<String, JsonElement>>(emptyMap()); private set

    private var keep: Keep = Keep.Memory
    private var name = ""

    /** What the profile last chose is kept on this device, so a download plays by it with no server in reach. */
    fun recall(env: TouchEnv) {
        keep = env.keep
        name = "roaming." + (env.store.profile?.id ?: "none")
        values = keep[name]?.let { runCatching { SiloJson.decodeFromString(STORED, it) }.getOrNull() } ?: emptyMap()
    }

    suspend fun load(c: Catalog) {
        val now = readSettings(c, KEYS)
        if (now.isEmpty()) return
        values = now
        keep[name] = SiloJson.encodeToString(STORED, now)
    }
    fun put(key: String, v: JsonElement) { values = values + (key to v); keep[name] = SiloJson.encodeToString(STORED, values) }

    private val STORED = MapSerializer(String.serializer(), JsonElement.serializer())
    private fun text(k: String) = (values[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }

    private fun bool(k: String) = (values[k] ?: SettingKeys.defaults[k] as? JsonPrimitive)?.let { (it as? JsonPrimitive)?.booleanOrNull }
    private fun int(k: String) = (values[k] as? JsonPrimitive)?.intOrNull ?: (SettingKeys.defaults[k] as? JsonPrimitive)?.intOrNull

    val hideEpisodeImages get() = bool(HIDE_IMAGES) == true
    val hideEpisodeText get() = bool(HIDE_TEXT) == true
    /** never, ask or always. */
    val introSkip get() = (values[SKIP_MODE] as? JsonPrimitive)?.content ?: "ask"
    val skipCredits get() = creditsSkip == "always"
    val skipRecap get() = recapSkip == "always"
    /** never, ask or always, as [introSkip]. Never is this device's own. */
    val recapSkip get() = skipWord("recap", bool(SKIP_RECAP) == true)
    val creditsSkip get() = skipWord("credits", bool(SKIP_CREDITS) == true)
    fun skipWord(kind: String, on: Boolean): String = when { kind in Prefs.skipNever -> "never"; on -> "always"; else -> "ask" }
    val skipBack get() = int(SettingKeys.SKIP_BACK) ?: 10
    val skipForward get() = int(SettingKeys.SKIP_FORWARD) ?: 30
    val autoNext get() = bool(SettingKeys.AUTO_NEXT) != false
    val nextPrompt get() = int(SettingKeys.NEXT_PROMPT) ?: 30
    val audioLanguage get() = text(SettingKeys.AUDIO_LANG)
    val subtitleLanguage get() = text(SettingKeys.SUB_LANG)
    /** auto, always or off. */
    val subtitleMode get() = text(SettingKeys.SUB_MODE) ?: "auto"
    val titleArt get() = bool(SettingKeys.TITLE_ART) != false
}

/** Reads [keys] in one call; an older server refuses a batch with a key it doesn't know, so then one at a time. */
suspend fun readSettings(c: Catalog, keys: List<String>): Map<String, JsonElement> = askSettings(c, keys).orEmpty()

/** True when the server gave no answer at all, which is not the same as an answer that it keeps no such thing. */
fun unreached(e: Throwable): Boolean = e !is app.aurora.silo.SiloException || e.isOffline || e.status >= 500

/** As [readSettings], but null when the server could not be reached. */
suspend fun askSettings(c: Catalog, keys: List<String>): Map<String, JsonElement>? {
    if (keys.isEmpty()) return emptyMap()
    return runCatching { c.profileSettings(keys) }.getOrElse { e ->
        if (e is kotlinx.coroutines.CancellationException) throw e
        if (unreached(e)) return null
        keys.mapNotNull { k -> runCatching { c.profileSettings(listOf(k))[k] }.getOrNull()?.let { k to it } }.toMap()
    }
}

/** The hours without a touch after which the TV asks too, and the episodes this app begins with. */
const val STILL_HOURS = 4
private const val STILL_EPISODES = 3
