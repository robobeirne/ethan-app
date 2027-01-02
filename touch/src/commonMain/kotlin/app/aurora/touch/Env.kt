package app.aurora.touch

import app.aurora.silo.Catalog
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.silo.SessionStore
import app.aurora.silo.SiloClient
import app.aurora.silo.offline.OfflineLibrary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * What the touch screens need from the app around them. Android and iOS each build one:
 * the client over their own network stack, a store that survives restarts, and a player.
 */
interface TouchEnv {
    /** The app's name, as the brand sets it. */
    val brandName: String
    /** A server address built into this app, or empty. With one, sign-in asks only for the login. */
    val builtInServer: String
    val store: SessionStore
    val silo: SiloClient
    /** The made-up library for trying the app without a server. */
    val demoCatalog: Catalog
    /** True while the demo library is in use. Kept across restarts by the host. */
    var demo: Boolean
    /** Counts finished playbacks, so pages that show progress can load again. */
    val playbacks: StateFlow<Int>
    /** Opens the player for [item]. The host owns the player screen. */
    fun play(item: Item, request: PlayRequest)
    /** The app's version, for the More page. */
    val version: String

    /** What every screen reads. In Kids mode each list has been through the age check first. */
    val catalog: Catalog get() = KidsMode.over(if (demo) demoCatalog else silo)

    /** Small things this device keeps between launches: the Lounge's scores and doors, the look. */
    val keep: Keep get() = Keep.Memory

    /** The player can go on in a small window over other apps. */
    val smallWindow: Boolean get() = false
    /** Whether this player stops to ask "Still watching?" after some episodes nobody touched. */
    val asksStill: Boolean get() = false
    /** The player has the Louder voices effect. */
    val louderVoices: Boolean get() = false
    /** The player answers touches on its picture: two taps, a hold, a slide, a pinch. */
    val pictureTouches: Boolean get() = false
    /** The player has listen mode: the sound plays on with the screen locked. */
    val listens: Boolean get() = false
    /** The player can search the subtitles of what plays for a line. */
    val findsLines: Boolean get() = false
    /** The lamps of the room, by Home Assistant or Philips Hue. Null where the app cannot reach them. */
    val lights: app.aurora.silo.lights.HouseLights? get() = null

    /**
     * Asks for the device's own screen lock, by finger, face or code, and runs what it is given once that opens.
     * Null where the device has none set or the app cannot ask for it: then a sum stands in its place.
     */
    fun deviceLock(): ((() -> Unit) -> Unit)? = null

    /** More scores, from MDBList with the viewer's own key. Null where the app cannot ask for them. */
    val mdblist: app.aurora.silo.MdbList? get() = null
    /** Film barcodes, content warnings and crowd skip marks. Null where the app keeps and asks for none of them. */
    val titleData: app.aurora.silo.titles.TitleData? get() = null
    /** Episode lists from TVmaze, asked only with "Check seasons against TVmaze" on. Null where the app has none. */
    val tvmaze: app.aurora.silo.discover.TvMaze? get() = null

    /** The app measures how fast it runs on this device. [speed] then says what it found. */
    val measures: Boolean get() = false
    fun speed(): List<SpeedLine> = emptyList()

    /** The titles kept on this device. Null where the app has no downloads. */
    val offline: OfflineLibrary? get() = null
    /** A tab asked for from outside the screens, as a tapped notification does. The library takes it and clears it. */
    val asked: MutableStateFlow<Tab?> get() = Nobody
}

/** One line of Settings, Speed: what was timed, what it means, and the number with its verdict. */
class SpeedLine(val title: String, val help: String, val value: String)

private val Nobody = MutableStateFlow<Tab?>(null)

/** A place for short strings that survive a restart. The hosts keep them with the session. */
interface Keep {
    operator fun get(key: String): String?
    operator fun set(key: String, value: String?)

    /** Kept only while the app runs: for tests and previews. */
    object Memory : Keep {
        private val values = HashMap<String, String>()
        override fun get(key: String): String? = values[key]
        override fun set(key: String, value: String?) { if (value == null) values.remove(key) else values[key] = value }
    }
}
