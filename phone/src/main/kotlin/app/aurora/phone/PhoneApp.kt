package app.aurora.phone

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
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

    private val ended = MutableStateFlow(0)
    override val playbacks: StateFlow<Int> = ended
    fun playbackEnded() { ended.value++ }

    /** Outlives any screen: the last report of a stream must reach the server after the player closes. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** The titles kept on this phone. */
    val downloads = PhoneDownloads(this, app)
    override val offline get() = downloads.library
    override val smallWindow: Boolean by lazy { app.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE) }
    override val louderVoices: Boolean get() = true
    override val asked = MutableStateFlow<app.aurora.touch.Tab?>(null)

    override fun play(item: Item, request: PlayRequest) {
        val i = PlayerActivity.intent(app, item.title, request, catalog.imageUrl(item.seriesBackdropUrl ?: item.backdropUrl)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        app.startActivity(i)
    }

    private fun deviceName(): String {
        val m = Build.MODEL.orEmpty()
        val maker = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }
        return if (m.startsWith(maker, ignoreCase = true)) m else "$maker $m".trim()
    }
}

class PhoneApp : Application(), SingletonImageLoader.Factory {
    val graph by lazy { PhoneGraph(this) }

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            private var started = 0
            override fun onActivityStarted(activity: Activity) { if (started++ == 0) graph.downloads.inSight(true) }
            override fun onActivityStopped(activity: Activity) { if (--started == 0) graph.downloads.inSight(false) }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    override fun newImageLoader(context: coil3.PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { graph.http })) }
        .build()
}

val Context.graph: PhoneGraph get() = (applicationContext as PhoneApp).graph
