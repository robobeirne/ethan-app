package app.aurora.ios

import app.aurora.silo.Account
import app.aurora.silo.Catalog
import app.aurora.silo.ClientInfo
import app.aurora.silo.DemoCatalog
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.silo.Profile
import app.aurora.silo.SessionStore
import app.aurora.silo.SiloClient
import app.aurora.silo.SiloJson
import app.aurora.touch.TouchEnv
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.plugins.HttpSend
import io.ktor.client.plugins.plugin
import io.ktor.http.HttpHeaders
import io.ktor.http.Url
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import platform.Foundation.NSUUID
import platform.AVKit.AVPictureInPictureController
import platform.Foundation.NSUserDefaults
import platform.UIKit.UIDevice
import platform.UIKit.UIViewController

/** Session state kept in the app's own defaults. Survives restarts and updates. */
class DefaultsSessionStore(private val defaults: NSUserDefaults, private val prefix: String) : SessionStore {
    private fun str(k: String) = defaults.stringForKey(prefix + k)
    private fun put(k: String, v: String?) = if (v == null) defaults.removeObjectForKey(prefix + k) else defaults.setObject(v, prefix + k)

    override var server: String? get() = str("server"); set(v) = put("server", v)
    override var accessToken: String? get() = str("access"); set(v) = put("access", v)
    override var refreshToken: String? get() = str("refresh"); set(v) = put("refresh", v)
    override var profileToken: String? get() = str("ptoken"); set(v) = put("ptoken", v)
    override var account: Account?
        get() = str("account")?.let { runCatching { SiloJson.decodeFromString(Account.serializer(), it) }.getOrNull() }
        set(v) = put("account", v?.let { SiloJson.encodeToString(Account.serializer(), it) })
    override var profile: Profile?
        get() = str("profile")?.let { runCatching { SiloJson.decodeFromString(Profile.serializer(), it) }.getOrNull() }
        set(v) = put("profile", v?.let { SiloJson.encodeToString(Profile.serializer(), it) })
    override val deviceId: String = str("device") ?: ("$prefix-ios-" + NSUUID().UUIDString.lowercase()).also { put("device", it) }

    var demo: Boolean
        get() = defaults.boolForKey(prefix + "demo")
        set(v) = defaults.setBool(v, prefix + "demo")
}

/** The app's one object graph: the Silo client, the demo library, pictures and the player. */
class IosEnv(
    override val brandName: String,
    override val version: String,
    override val builtInServer: String,
    brandKey: String,
    /** True for a start with nothing kept, as the simulator tests ask for. */
    fresh: Boolean = false,
) : TouchEnv {
    override val store = DefaultsSessionStore(NSUserDefaults.standardUserDefaults, "$brandKey.")
    private val info = ClientInfo(deviceName = UIDevice.currentDevice.name, platform = "ios", clientName = brandName, version = version)
    override val silo: SiloClient = SiloClient(store, info)
    override val demoCatalog: Catalog by lazy { DemoCatalog() }
    override var demo: Boolean
        get() = store.demo
        set(v) { store.demo = v }

    private val keepPrefix = "$brandKey.keep."
    override val keep: app.aurora.touch.Keep = object : app.aurora.touch.Keep {
        override fun get(key: String): String? = NSUserDefaults.standardUserDefaults.stringForKey(keepPrefix + key)
        override fun set(key: String, value: String?) {
            if (value == null) NSUserDefaults.standardUserDefaults.removeObjectForKey(keepPrefix + key)
            else NSUserDefaults.standardUserDefaults.setObject(value, keepPrefix + key)
        }
    }

    /** The lamps of the room, asked over a transport of their own: nothing of Silo's sign-in goes to them. */
    override val lights by lazy { app.aurora.silo.lights.HouseLights(app.aurora.silo.DarwinTransport(), scope, { app.aurora.touch.LightsKeep.setup(this) }, { app.aurora.touch.LightsKeep.minutesNow() }) }
    override val mdblist by lazy { app.aurora.silo.MdbList(app.aurora.silo.DarwinTransport(), app.aurora.silo.FileShelf("scores.txt")) }
    override val titleData by lazy { app.aurora.silo.titles.TitleData(app.aurora.silo.DarwinTransport(), { app.aurora.silo.FileShelf(it) }, "$brandName/$version (iOS)", makesBarcodes = false) }
    override val tvmaze by lazy { app.aurora.silo.discover.TvMaze(app.aurora.silo.DarwinTransport(), app.aurora.silo.FileShelf("tvmaze.txt")) }

    private val ended = MutableStateFlow(0)
    override val playbacks: StateFlow<Int> = ended
    fun playbackEnded() { ended.value++ }

    /** Outlives any screen: the last report of a stream must reach the server after the player closes. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** The screen the player opens over. Set once the Compose screen exists. */
    var host: UIViewController? = null

    /** Pictures come from the same server as the API: sign them with a header, which never lands in a log. */
    val images: HttpClient = HttpClient(Darwin).also { client ->
        client.plugin(HttpSend).intercept { req ->
            val server = store.server?.let { runCatching { Url(it) }.getOrNull() }
            val token = store.accessToken
            val url = req.url.build()
            if (server != null && token != null && req.headers[HttpHeaders.Authorization] == null &&
                url.host == server.host && url.port == server.port
            ) req.headers.append(HttpHeaders.Authorization, "Bearer $token")
            execute(req)
        }
    }

    val downloads = IosDownloads(this, fresh)
    override val offline: app.aurora.silo.offline.OfflineLibrary get() = downloads.library

    /** Face ID, Touch ID or the code, as this device asks for it. Null where no code is set. */
    @OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
    override fun deviceLock(): ((() -> Unit) -> Unit)? {
        val policy = platform.LocalAuthentication.LAPolicyDeviceOwnerAuthentication
        if (!platform.LocalAuthentication.LAContext().canEvaluatePolicy(policy, null)) return null
        return { then ->
            platform.LocalAuthentication.LAContext().evaluatePolicy(policy, "Opens the grown-ups’ door.") { opened, _ ->
                if (opened) platform.darwin.dispatch_async(platform.darwin.dispatch_get_main_queue()) { then() }
            }
        }
    }

    override val smallWindow: Boolean by lazy { AVPictureInPictureController.isPictureInPictureSupported() }

    private val player = IosPlayer(this)

    override fun play(item: Item, request: PlayRequest) { if (!app.aurora.touch.Previously.holds(this, item, request)) player.open(item.title, request) }
}
