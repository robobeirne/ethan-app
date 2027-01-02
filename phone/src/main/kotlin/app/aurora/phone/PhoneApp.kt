package app.aurora.phone

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import app.aurora.silo.Account
import app.aurora.silo.Catalog
import app.aurora.silo.MdbList
import app.aurora.silo.titles.TitleData
import app.aurora.silo.OkHttpTransport
import app.aurora.silo.FileShelf
import app.aurora.silo.ClientInfo
import app.aurora.silo.DemoCatalog
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.silo.Profile
import app.aurora.silo.SessionStore
import app.aurora.silo.SiloClient
import app.aurora.silo.SiloJson
import app.aurora.silo.discover.TvMaze
import app.aurora.stream.FilmFirst
import app.aurora.touch.Previously
import app.aurora.touch.TouchEnv
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Session state kept in SharedPreferences. Survives restarts and updates. */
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
    override val deviceId: String = str("device") ?: (BuildConfig.BRAND_KEY + "-phone-" + UUID.randomUUID()).also { put("device", it) }

    var demo: Boolean
        get() = prefs.getBoolean("demo", false)
        set(v) = prefs.edit().putBoolean("demo", v).apply()
}

/** The app's one object graph: HTTP, the Silo client and the demo library. */
class PhoneGraph(context: Context) : TouchEnv {
    private val app = context.applicationContext
    override val store = PrefsSessionStore(app.getSharedPreferences(BuildConfig.BRAND_KEY, Context.MODE_PRIVATE))

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS) // playback start can wait for a transcoder
        .retryOnConnectionFailure(true)
        .addInterceptor { chain ->
            // Pictures and video come from the same server: sign them like API calls, with a header that never lands in a log.
            val req = chain.request()
            val server = store.server?.toHttpUrlOrNull()
            val token = store.accessToken
            if (server != null && token != null && req.header("Authorization") == null && req.url.host == server.host && req.url.port == server.port) {
                chain.proceed(req.newBuilder().header("Authorization", "Bearer $token").build())
            } else chain.proceed(req)
        }
        .build()

    /** The same for pictures. They wait while a film which plays has run dry. */
    val pictures: OkHttpClient by lazy { FilmFirst.pictures(http) }

    private val info = ClientInfo(deviceName = deviceName(), platform = "android", clientName = BuildConfig.BRAND_NAME, version = BuildConfig.VERSION_NAME)
    override val silo: SiloClient = SiloClient(store, info, http)
    override val demoCatalog: Catalog by lazy { DemoCatalog() }
    override var demo: Boolean
        get() = store.demo
        set(v) { store.demo = v }
    override val brandName: String = BuildConfig.BRAND_NAME
    override val builtInServer: String = if (BuildConfig.USE_BRAND_SERVER) BuildConfig.BRAND_SERVER else ""
    override val version: String = BuildConfig.VERSION_NAME
    private val kept = app.getSharedPreferences(BuildConfig.BRAND_KEY + ".keep", Context.MODE_PRIVATE)
    override val keep: app.aurora.touch.Keep = object : app.aurora.touch.Keep {
        override fun get(key: String): String? = kept.getString(key, null)
        override fun set(key: String, value: String?) = kept.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()
    }

    override val listens: Boolean get() = true
    override val findsLines: Boolean get() = true
    override val lights by lazy { PhoneLights.make(this) }
    override val mdblist by lazy { MdbList(OkHttpTransport(http.newBuilder().callTimeout(12, TimeUnit.SECONDS).build()), FileShelf(java.io.File(app.filesDir, "scores.txt"))) }
    override val titleData by lazy { TitleData(OkHttpTransport(http.newBuilder().callTimeout(12, TimeUnit.SECONDS).build()), { FileShelf(java.io.File(app.filesDir, it)) }, "$brandName/$version (Android)") }
    // A client of its own: nothing of the Silo sign-in rides along to TVmaze.
    override val tvmaze by lazy { TvMaze(OkHttpTransport(okhttp3.OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).callTimeout(12, TimeUnit.SECONDS).build()), FileShelf(java.io.File(app.filesDir, "tvmaze.txt"))) }

    private val ended = MutableStateFlow(0)
    override val playbacks: StateFlow<Int> = ended
    fun playbackEnded() { ended.value++ }

    /** Outlives any screen: the last report of a stream must reach the server after the player closes. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** The titles kept on this phone. */
    val downloads = PhoneDownloads(this, app)
    override val offline get() = downloads.library
    override val measures = true
    override fun speed() = PhonePulse.lines(PhonePulse.memoryMb())
    override val asksStill get() = true
    override val smallWindow: Boolean by lazy { app.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE) }
    override val pictureTouches = true
    override val louderVoices: Boolean get() = true
    override val asked = MutableStateFlow<app.aurora.touch.Tab?>(null)

    /** Set by the activity in front: it opens the system's own page for the screen lock and hears how that ended. */
    var askLock: ((() -> Unit) -> Unit)? = null
    override fun deviceLock(): ((() -> Unit) -> Unit)? = askLock?.takeIf { app.getSystemService(android.app.KeyguardManager::class.java)?.isDeviceSecure == true }

    override fun play(item: Item, request: PlayRequest) {
        if (Previously.holds(this, item, request)) return
        val art = catalog.imageUrl(item.seriesBackdropUrl ?: item.backdropUrl)
        val a = front?.get()
        // From a page the film grows out of the page's own picture. From anywhere else, or with motion switched off, it fades in.
        if (a == null || a.isFinishing) { app.startActivity(PlayerActivity.intent(app, item.title, request, art).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); return }
        val calm = android.provider.Settings.Global.getFloat(app.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        if (calm) { a.startActivity(PlayerActivity.intent(a, item.title, request, art), android.app.ActivityOptions.makeCustomAnimation(a, android.R.anim.fade_in, 0).toBundle()); return }
        if (leaving) return
        leaving = true
        FilmStage.set(a, item) { url -> a.startActivity(PlayerActivity.intent(a, item.title, request, url ?: art), android.app.ActivityOptions.makeCustomAnimation(a, 0, 0).toBundle()) }
        // The page hears of the next tap until the player lies over it: a second one opens no second film.
        a.window.decorView.postDelayed({ leaving = false }, ONE_TAP_MS)
    }

    /** The page's screen while it is in front, and whether a film is on its way out of it: a second tap opens no second film. */
    internal var front: java.lang.ref.WeakReference<Activity>? = null
    private var leaving = false
    private companion object { const val ONE_TAP_MS = 600L }

    private fun deviceName(): String {
        val m = Build.MODEL.orEmpty()
        val maker = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }
        return if (m.startsWith(maker, ignoreCase = true)) m else "$maker $m".trim()
    }
}

open class PhoneApp : Application(), SingletonImageLoader.Factory {
    val graph by lazy { PhoneGraph(this) }

    override fun onCreate() {
        super.onCreate()
        PhonePulse.born(android.os.Process.getStartUptimeMillis())
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            private var started = 0
            override fun onActivityStarted(activity: Activity) { if (started++ == 0) graph.downloads.inSight(true) }
            override fun onActivityStopped(activity: Activity) { if (--started == 0) graph.downloads.inSight(false) }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = PhonePulse.watch(activity)
            override fun onActivityResumed(activity: Activity) { if (activity is MainActivity) graph.front = java.lang.ref.WeakReference(activity) }
            override fun onActivityPaused(activity: Activity) { if (activity is MainActivity) graph.front = null }
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    override fun newImageLoader(context: coil3.PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { graph.pictures })) }
        .build()
}

val Context.graph: PhoneGraph get() = (applicationContext as PhoneApp).graph
