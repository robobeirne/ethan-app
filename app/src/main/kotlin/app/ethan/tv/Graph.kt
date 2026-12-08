package app.ethan.tv

import app.ethan.tv.ui.theme.Motion
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import app.ethan.silo.Account
import app.ethan.silo.Catalog
import app.ethan.silo.ClientInfo
import app.ethan.silo.DemoCatalog
import app.ethan.silo.DeviceProfile
import app.ethan.silo.HomeSection
import app.ethan.silo.PlaybackApi
import app.ethan.silo.Profile
import app.ethan.silo.SessionStore
import app.ethan.silo.SiloClient
import app.ethan.silo.SiloJson
import app.ethan.tv.device.DeviceCapabilities
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import app.ethan.tv.update.Updater
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Session state kept in SharedPreferences. Survives app restarts and updates. */
class PrefsSessionStore(private val prefs: SharedPreferences) : SessionStore {
    private fun str(k: String) = prefs.getString(k, null)
    private fun put(k: String, v: String?) = prefs.edit().apply { if (v == null) remove(k) else putString(k, v) }.apply()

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
    override val deviceId: String = str("device") ?: ("ethan-" + UUID.randomUUID()).also { put("device", it) }

    var demo: Boolean
        get() = prefs.getBoolean("demo", false)
        set(v) = prefs.edit().putBoolean("demo", v).apply()
}

/**
 * The app's single object graph: HTTP, the Silo client, the demo catalog and
 * the measured device profile. Screens reach it through [LocalGraph].
 */
class Graph(context: Context) {
    private val app = context.applicationContext
    val store = PrefsSessionStore(app.getSharedPreferences("ethan", Context.MODE_PRIVATE))

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS) // playback start can wait for a transcoder
        .retryOnConnectionFailure(true)
        .addInterceptor { chain ->
            // Artwork, trickplay sheets and media come from the same server: sign them like API calls.
            val req = chain.request()
            val server = store.server?.toHttpUrlOrNull()
            val token = store.accessToken
            if (server != null && token != null && req.header("Authorization") == null && req.url.host == server.host && req.url.port == server.port) {
                chain.proceed(req.newBuilder().header("Authorization", "Bearer $token").build())
            } else chain.proceed(req)
        }
        .build()

    val info = ClientInfo(
        deviceName = deviceName(),
        platform = "firetv",
        version = BuildConfig.VERSION_NAME,
    )

    val silo = SiloClient(store, info, http).also { c ->
        c.onSignedOut = { android.os.Handler(android.os.Looper.getMainLooper()).post { signedOut = true } }
    }

    /** Set when the server ends the session; the root returns to sign-in and clears it. */
    var signedOut by mutableStateOf(false)

    val settings = Settings(app.getSharedPreferences("ethan-settings", Context.MODE_PRIVATE)).also { it.load(store.profile?.id); Motion.refresh(app, it.reduceMotion) }

    /** Call after choosing a profile: settings and caches are per profile. */
    fun profileChanged() { settings.load(store.profile?.id); Motion.refresh(app, settings.reduceMotion); memHome = null }

    /** Outlives any screen: used for reports that must reach the server after a page closes. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val demoCatalog by lazy { DemoCatalog() }

    var demo by mutableStateOf(store.demo)
        private set

    val catalog: Catalog get() = if (demo) demoCatalog else silo
    val playback: PlaybackApi get() = silo

    /** Measured once; codec support does not change while the app runs. */
    val device: DeviceProfile by lazy { DeviceCapabilities.measure(app, BuildConfig.VERSION_NAME) }

    fun enterDemo(on: Boolean) {
        store.demo = on
        demo = on
        if (on) store.profile = null
        profileChanged()
    }

    // ---- Home cache: memory for going back, disk for an instant first screen ----
    private var memHome: Pair<String, List<HomeSection>>? = null
    private val homeKey get() = (if (demo) "demo-" else "") + (store.profile?.id ?: "none")
    private val homeFile get() = File(app.cacheDir, "home-${store.profile?.id ?: "none"}.json")

    fun cachedHome(): List<HomeSection>? {
        memHome?.takeIf { it.first == homeKey }?.let { return it.second }
        if (demo) return null
        return readHomeFile()?.also { memHome = homeKey to it }
    }

    private fun readHomeFile(): List<HomeSection>? =
        runCatching { SiloJson.decodeFromString(ListSerializer(HomeSection.serializer()), homeFile.readText()) }.getOrNull()

    /** Reads the saved Home on a background thread at launch, so the first screen needs no disk read. */
    fun warmHome() {
        if (demo || store.profile == null) return
        val key = homeKey
        scope.launch { readHomeFile()?.let { if (memHome == null && homeKey == key) memHome = key to it } }
    }

    /** A search a link or voice asked for, picked up by the Search page when it opens. */
    var pendingSearch: String? = null

    // ---- Discovery: the whole library, its lists and the profile's taste, shared by every page ----

    /** The last loaded discovery state. Composables read it to show match and reasons once ready. */
    val discoveryState = androidx.compose.runtime.mutableStateOf<Discovery?>(null)
    private var discoveryKey: String? = null
    private var discoveryAt = 0L
    private val discoveryLock = kotlinx.coroutines.sync.Mutex()

    /** Loads the library, history, ratings and collections once per profile, then reuses them for ten minutes. */
    suspend fun discovery(force: Boolean = false): Discovery = discoveryLock.withLock {
        val key = homeKey
        val cur = discoveryState.value
        if (!force && cur != null && discoveryKey == key && System.currentTimeMillis() - discoveryAt < 10 * 60_000) return cur
        val d = Discovery.load(catalog)
        discoveryState.value = d
        discoveryKey = key
        discoveryAt = System.currentTimeMillis()
        d
    }

    /** Forces the next discovery read to reload, after a rating or a Not interested. */
    fun forgetDiscovery() { discoveryKey = null }

    /** Checks GitHub for newer releases of Ethan. */
    val updater by lazy { Updater(app, http, BuildConfig.VERSION_NAME) }

    /** Drops the cached Home so the next visit reloads it, after the rows change. */
    fun forgetHome() { memHome = null; runCatching { homeFile.delete() } }

    fun saveHome(sections: List<HomeSection>) {
        memHome = homeKey to sections
        if (demo) return
        val file = homeFile
        scope.launch { runCatching { file.writeText(SiloJson.encodeToString(ListSerializer(HomeSection.serializer()), sections)) } }
    }

    private fun deviceName(): String {
        val m = Build.MODEL.orEmpty()
        // Fire TV model codes: AFT* — give people a name they recognise in Silo's device list.
        return when {
            m.startsWith("AFTA") || m.startsWith("AFTR") || m.startsWith("AFTGAZL") -> "Fire TV Cube"
            m.startsWith("AFT") -> "Fire TV"
            else -> Build.MANUFACTURER.replaceFirstChar { it.uppercase() } + " " + m
        }
    }
}

val LocalGraph = staticCompositionLocalOf<Graph> { error("Graph not provided") }
