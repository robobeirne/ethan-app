package app.aurora.touch

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.aurora.silo.Catalog
import app.aurora.silo.SettingKeys
import app.aurora.touch.design.Look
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

    /** "aurora" or "classic". */
    var look by mutableStateOf("aurora"); private set
    /** off, imdb, rt or best. */
    var cardScore by mutableStateOf("off"); private set
    /** Keeps an unseen film's plot off its page until a tap. */
    var hidePlots by mutableStateOf(false); private set
    /** Seconds before the next episode starts by itself. 0: never. */
    var nextCountdown by mutableStateOf(10); private set
    /** Seconds a resume goes back, so the line you stopped on plays again. */
    var resumeRewind by mutableStateOf(5); private set
    /** The player's picture: "fit" shows all of it, "fill" covers the screen and trims the edges. The TV's key. */
    var pictureFit by mutableStateOf("fit"); private set

    fun load(env: TouchEnv) {
        keep = env.keep
        profile = env.store.profile?.id ?: "none"
        look = read("look") ?: "aurora"
        cardScore = read("cardScore") ?: "off"
        hidePlots = read("hidePlots") == "true"
        nextCountdown = read("nextCountdown")?.toIntOrNull() ?: 10
        resumeRewind = read("resumeRewind")?.toIntOrNull() ?: 5
        pictureFit = read("pictureFit")?.takeIf { it == "fill" } ?: "fit"
        Look.classic = look == "classic"
    }

    private fun read(name: String): String? = keep["prefs.$profile.$name"]
    private fun write(name: String, v: String) { keep["prefs.$profile.$name"] = v }

    fun chooseLook(v: String) { look = v; write("look", v); Look.classic = v == "classic" }
    fun chooseCardScore(v: String) { cardScore = v; write("cardScore", v) }
    fun chooseHidePlots(v: Boolean) { hidePlots = v; write("hidePlots", v.toString()) }
    fun chooseNextCountdown(v: Int) { nextCountdown = v; write("nextCountdown", v.toString()) }
    fun chooseResumeRewind(v: Int) { resumeRewind = v; write("resumeRewind", v.toString()) }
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
        SettingKeys.AUTO_NEXT, SettingKeys.NEXT_PROMPT, SettingKeys.TITLE_ART)

    var values by mutableStateOf<Map<String, JsonElement>>(emptyMap()); private set

    suspend fun load(c: Catalog) { values = readSettings(c, KEYS) }
    fun put(key: String, v: JsonElement) { values = values + (key to v) }

    private fun bool(k: String) = (values[k] ?: SettingKeys.defaults[k] as? JsonPrimitive)?.let { (it as? JsonPrimitive)?.booleanOrNull }
    private fun int(k: String) = (values[k] as? JsonPrimitive)?.intOrNull ?: (SettingKeys.defaults[k] as? JsonPrimitive)?.intOrNull

    val hideEpisodeImages get() = bool(HIDE_IMAGES) == true
    val hideEpisodeText get() = bool(HIDE_TEXT) == true
    /** never, ask or always. */
    val introSkip get() = (values[SKIP_MODE] as? JsonPrimitive)?.content ?: "ask"
    val skipCredits get() = bool(SKIP_CREDITS) == true
    val skipRecap get() = bool(SKIP_RECAP) == true
    val skipBack get() = int(SettingKeys.SKIP_BACK) ?: 10
    val skipForward get() = int(SettingKeys.SKIP_FORWARD) ?: 30
    val autoNext get() = bool(SettingKeys.AUTO_NEXT) != false
    val nextPrompt get() = int(SettingKeys.NEXT_PROMPT) ?: 30
    val titleArt get() = bool(SettingKeys.TITLE_ART) != false
}

/** Reads [keys] in one call; an older server refuses a batch with a key it doesn't know, so then one at a time. */
suspend fun readSettings(c: Catalog, keys: List<String>): Map<String, JsonElement> {
    if (keys.isEmpty()) return emptyMap()
    return runCatching { c.profileSettings(keys) }.getOrElse {
        keys.mapNotNull { k -> runCatching { c.profileSettings(listOf(k))[k] }.getOrNull()?.let { k to it } }.toMap()
    }
}
