package app.aurora.tv

import app.aurora.silo.lounge.VersionPick
import app.aurora.silo.MdbList
import app.aurora.silo.OkHttpTransport
import app.aurora.silo.FileShelf
import app.aurora.tv.ui.player.Trace
import app.aurora.silo.discover.Kids
import app.aurora.silo.discover.KidsCatalog
import app.aurora.silo.SettingKeys

import app.aurora.tv.ui.player.OneStream
import app.aurora.tv.ui.components.Listed
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.screens.notificationText
import app.aurora.tv.ui.screens.PagedCache
import app.aurora.tv.ui.screens.RowsMemo
import app.aurora.tv.ui.screens.DetailsMemo
import app.aurora.tv.ui.screens.TileArt
import app.aurora.tv.ui.screens.SearchMemo
import app.aurora.tv.ui.nav.Lift
import app.aurora.tv.ui.theme.Aura
import app.aurora.tv.ui.theme.Aurora
import app.aurora.tv.ui.theme.Look
import app.aurora.tv.ui.theme.Motion
import app.aurora.tv.ui.theme.TextSize
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import app.aurora.silo.Account
import app.aurora.silo.Catalog
import app.aurora.silo.ClientInfo
import app.aurora.silo.DemoCatalog
import app.aurora.silo.DeviceProfile
import app.aurora.silo.HomeSection
import app.aurora.silo.PlaybackApi
import app.aurora.silo.Profile
import app.aurora.silo.SessionStore
import app.aurora.silo.SiloClient
import app.aurora.silo.SiloJson
import app.aurora.silo.SiloException
import app.aurora.silo.SpeedResult
import app.aurora.tv.device.DeviceCapabilities
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.coroutines.CoroutineScope
import app.aurora.tv.ui.components.loaderDispatcher
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import app.aurora.tv.update.Updater
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import app.aurora.tv.ui.theme.SceneArt
import app.aurora.silo.look.Looks
import app.aurora.stream.FilmFirst

/** Session state kept in SharedPreferences. Survives app restarts and updates. */
class PrefsSessionStore(private val prefs: SharedPreferences) : SessionStore {
    private fun str(k: String) = prefs.getString(k, null)
    private fun put(k: String, v: String?) = prefs.edit().apply { if (v == null) remove(k) else putString(k, v) }.apply()

    override var server: String? get() = str("server"); set(v) = put("server", v)
    override var accessToken: String? get() = str("access"); set(v) = put("access", v)
    override var refreshToken: String? get() = str("refresh"); set(v) = put("refresh", v)
    /** What a right PIN earned. It lives as long as the app does: the next start asks for the PIN again. */
    @Volatile override var profileToken: String? = null
    init { if (prefs.contains("ptoken")) put("ptoken", null) }
    override var account: Account?
        get() = str("account")?.let { runCatching { SiloJson.decodeFromString(Account.serializer(), it) }.getOrNull() }
        set(v) = put("account", v?.let { SiloJson.encodeToString(Account.serializer(), it) })
    override var profile: Profile?
        get() = str("profile")?.let { runCatching { SiloJson.decodeFromString(Profile.serializer(), it) }.getOrNull() }
        set(v) = put("profile", v?.let { SiloJson.encodeToString(Profile.serializer(), it) })
    override val deviceId: String = str("device") ?: (Brand.KEY + "-" + UUID.randomUUID()).also { put("device", it) }

    var demo: Boolean
        get() = prefs.getBoolean("demo", false)
        set(v) = prefs.edit().putBoolean("demo", v).apply()

    /** When the app was last on screen. 0 where nobody has noted it yet. */
    var seenAt: Long
        get() = prefs.getLong("seen_at", 0L)
        set(v) = prefs.edit().putLong("seen_at", v).apply()

    /** Everyone who watches here, as the server last said it: the faces stand at once as the app opens, and with the server gone. */
    var household: List<Profile>
        get() = str(house)?.let { runCatching { SiloJson.decodeFromString(kotlinx.serialization.builtins.ListSerializer(Profile.serializer()), it) }.getOrNull() }.orEmpty()
        set(v) = put(house, SiloJson.encodeToString(kotlinx.serialization.builtins.ListSerializer(Profile.serializer()), v))
    private val house get() = if (demo) "household:demo" else "household:${server.orEmpty()}|${account?.id.orEmpty()}"

    /** When the app last looked for an update on its own. */
    var updateCheckedAt: Long
        get() = prefs.getLong("update_checked", 0L)
        set(v) = prefs.edit().putLong("update_checked", v).apply()

    /** The newest version the update prompt has shown: each new version asks once. */
    var updatePrompted: String
        get() = prefs.getString("update_prompted", "").orEmpty()
        set(v) = prefs.edit().putString("update_prompted", v).apply()
}

/**
 * The app's single object graph: HTTP, the Silo client, the demo catalog and
 * the measured device profile. Screens reach it through [LocalGraph].
 */
class Graph(context: Context) {
    private val app = context.applicationContext
    init { SceneArt.files = context.applicationContext.assets }
    val store = PrefsSessionStore(app.getSharedPreferences(Brand.KEY, Context.MODE_PRIVATE))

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

    /** More scores, from MDBList with the viewer's own key. Slow is as good as silent: the page has long been read. */
    @androidx.annotation.VisibleForTesting var mdblist = MdbList(
        OkHttpTransport(http.newBuilder().callTimeout(12, TimeUnit.SECONDS).build()),
        FileShelf(java.io.File(app.filesDir, "scores.txt")), System::currentTimeMillis)
    /** Film barcodes, content warnings and crowd skip marks, each with its settings. */
    val dataBook by lazy { DataBook(app, http, { store.profile?.id }, { demo }) }

    val info = ClientInfo(
        deviceName = deviceName(),
        platform = "firetv",
        clientName = Brand.NAME,
        version = BuildConfig.VERSION_NAME,
    )

    val silo = SiloClient(store, info, http).also { c ->
        c.onSignedOut = { android.os.Handler(android.os.Looper.getMainLooper()).post { signedOut = true } }
    }

    /** Set when the server ends the session; the root returns to sign-in and clears it. */
    var signedOut by mutableStateOf(false)

    val settings = Settings(app.getSharedPreferences(Brand.KEY + "-settings", Context.MODE_PRIVATE)).also { it.load(store.profile?.id); Motion.refresh(app, it.reduceMotion); Aura.on = it.artColour; Lift.on = it.pageLift }
        .also { st -> Discovery.foreignApart = { st.foreignApart } }

    /** Sagas, history and the advent calendar, shared by the Lounge's pages. */
    val lounge by lazy { Lounge(this) }
    val seriesBook by lazy { SeriesBook(this, java.io.File(app.filesDir, "tvmaze.txt")) }
    val networks by lazy { NetworkBook(this) }
    val studios by lazy { StudioBook(this) }
    val providers by lazy { ProviderBook(this) }
    val kidsBook by lazy { KidsBook(this) }
    val loungeTwo = LoungeTwo(this, app.cacheDir)
    val faces by lazy { Faces(this) }

    /** Call after choosing a profile: settings and caches are per profile. */
    fun profileChanged() { Listed.now.clear(); restartLive(); featuresKey = null; features = ServerFeatures(); settings.load(store.profile?.id); Motion.refresh(app, settings.reduceMotion); Aura.on = settings.artColour; dress(); Lift.on = settings.pageLift; Aura.rest(); lounge.forget(); networks.forget(); kidsBook.forget(); memHome = null; PagedCache.clear(); RowsMemo.clear(); DetailsMemo.clear(); TileArt.clear(); SearchMemo.clear() }

    /** The same for pictures. They wait while a film which plays has run dry. */
    val pictures: OkHttpClient by lazy { FilmFirst.pictures(http) }
    /** Outlives any screen: used for reports that must reach the server after a page closes. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** One stream from this app at a time: an opening waits for the streams being closed. */
    val streams = OneStream(scope)

    // The sky's two curtains are drawn once, ahead of the first page and off the main thread.
    init { scope.launch(Dispatchers.Default) { Aurora.warm() } }
    val demoCatalog by lazy { DemoCatalog() }

    var demo by mutableStateOf(store.demo)
        private set

    /** True while this profile browses in Kids mode: on by choice, or by default for a kids profile. */
    val kids: Boolean get() = when (settings.kidsMode) { "on" -> true; "off" -> false; else -> store.profile?.isChild == true }
    /** The place this child sees: the one chosen, or the first of those their age is offered. */
    val kidsPlace get() = Looks.child(settings.kidsLook, Kids.level(settings.kidsLevel))
    /** Puts on the look the profile chose, with its size of letters and its contrast, or the child's own in Kids mode. */
    fun dress() { Look.strong = settings.strongContrast; TextSize.now = TextSize.of(settings.textSize); Look.id = settings.look; Look.child(kidsPlace.id.takeIf { kids }) }
    init { dress() }

    /** A grown-up opened the door: the full settings are open until Home shows again, the app leaves the screen or nobody has pressed a key for [GROWN_UP_MS]. */
    var grownUp by mutableStateOf(false)
    companion object {
        /** How long a grown-up's visit lasts with no key pressed. */
        const val GROWN_UP_MS = 600_000L
    }
    /** Goes up when a grown-up's visit has ended by itself: the pages behind the door close, and the child's Home stands there again. */
    var doorShut by mutableStateOf(0)
        private set
    /** Ends a grown-up's visit in Kids mode. */
    fun shutDoor() { if (kids || settings.simpleMode) { grownUp = false; doorShut++ } }
    private val kidsLevel get() = Kids.level(settings.kidsLevel)
    private val kidsDemo by lazy { KidsCatalog(demoCatalog) { kidsLevel } }
    private val kidsSilo by lazy { KidsCatalog(silo) { kidsLevel } }

    /** A library that tests put in the server's place, such as one that stops answering. */
    @androidx.annotation.VisibleForTesting var standIn: Catalog? = null

    /** Every screen reads titles through here, so in Kids mode nothing reaches any of them unchecked. */
    val catalog: Catalog get() {
        standIn?.let { return it }
        // The demo library keeps a shelf of family titles for Kids mode.
        if (demo && demoCatalog.family != kids) demoCatalog.family = kids
        return if (kids) (if (demo) kidsDemo else kidsSilo) else if (demo) demoCatalog else silo
    }

    /** Kids mode went on or off, or its age band moved: everything kept for the other view is dropped. */
    fun kidsChanged() {
        dress()
        PagedCache.clear(); RowsMemo.clear(); DetailsMemo.clear(); TileArt.clear(); SearchMemo.clear()
        memHome = null; lounge.forget(); networks.forget(); studios.forget(); providers.forget(); kidsBook.forget()
        homeTick++
    }
    val playback: PlaybackApi get() = silo

    /** Measured once; codec support does not change while the app runs. */
    /**
     * What this Fire TV and what hangs off it can play, read again when the last reading is over a few seconds old.
     * Read once per run of the app, a television woken after the app, or a receiver switched on later, stayed
     * unknown, and every film of that run was planned for a stereo screen with no HDR.
     */
    val device: DeviceProfile
        get() {
            val now = android.os.SystemClock.elapsedRealtime()
            val own = settings.ownSound
            deviceRead?.let { (at, d) -> if (now - at < DEVICE_FRESH_MS && own == deviceReadOwn) return d }
            return DeviceCapabilities.measure(app, BuildConfig.VERSION_NAME, own).also { deviceRead = now to it; deviceReadOwn = own }
        }
    @Volatile private var deviceRead: Pair<Long, DeviceProfile>? = null
    @Volatile private var deviceReadOwn = false

    fun enterDemo(on: Boolean) {
        PagedCache.clear(); RowsMemo.clear(); DetailsMemo.clear(); TileArt.clear()
        store.demo = on
        demo = on
        if (on) store.profile = null
        profileChanged()
    }

    // ---- What this server and profile can do, read once per profile ----
    var features by mutableStateOf(ServerFeatures())
        internal set
    private var featuresKey: String? = null

    /** Reads shuffle, progress and the profile's roaming settings. Cheap to call often: it runs once per profile. */
    fun loadFeatures() {
        val key = homeKey
        if (featuresKey == key) return
        featuresKey = key
        val c = catalog
        scope.launch {
            val shuffle = runCatching { c.shuffleKinds() }.getOrDefault(emptySet())
            val clear = runCatching { c.canClearProgress() }.getOrDefault(false)
            // Two reads: an older server answers 422 for a key it doesn't know, and that must not take the others down.
            val spoil = runCatching { c.profileSettings(listOf(ServerFeatures.HIDE_IMAGES, ServerFeatures.HIDE_TEXT)) }.getOrDefault(emptyMap())
            val skip = runCatching { c.profileSettings(listOf(ServerFeatures.SKIP_MODE, ServerFeatures.SKIP_CREDITS, ServerFeatures.SKIP_RECAP)) }.getOrDefault(emptyMap())
            val advice = runCatching { c.profileSettings(listOf(ServerFeatures.SHOW_ADVISORY)) }.getOrDefault(emptyMap())
            val buffering = runCatching { c.profileSettings(listOf(ServerFeatures.BUFFERING_MODE)) }.getOrDefault(emptyMap())
            val play = runCatching { c.profileSettings(ServerFeatures.PLAYBACK_KEYS) }.getOrDefault(emptyMap())
            val inbox = runCatching { c.notificationsOn() }.getOrDefault(false)
            val issues = runCatching { c.issueStatus() }.getOrNull()
            val hidden = runCatching { c.notInterestedOn() }.getOrDefault(false)
            val allow = runCatching { c.allowancesOn() }.getOrDefault(false)
            if (featuresKey == key) features = ServerFeatures.from(shuffle, clear, spoil + skip + advice + buffering + play, inbox, issues).copy(hiddenList = hidden, allowances = allow)
            if (inbox) refreshUnread()
        }
    }

    // ---- Live updates from Silo's events socket ----
    /** Goes up when another device or screen changed progress, watched or My List: Home reloads quietly. */
    var homeTick by mutableStateOf(0)
        private set
    private var homeBump: kotlinx.coroutines.Job? = null
    private var foreground = false

    val live = LiveEvents(scope, { if (demo || store.accessToken == null || store.profile.let { it == null || it.hasPin && store.profileToken == null }) null else silo }) { a ->
        when (a) {
            LiveAction.Home -> bumpHome()
            is LiveAction.Notification -> {
                refreshUnread()
                // News is for grown-ups, as the page it leads to is.
                if (!kids) a.item?.let { n -> val (t, sub) = notificationText(n); Toast.show(listOfNotNull(t, sub).joinToString(". ")) }
            }
            LiveAction.NotificationRead -> refreshUnread()
            LiveAction.Settings -> { featuresKey = null; loadFeatures() }
            LiveAction.Reconnect -> { featuresKey = null; loadFeatures(); bumpHome() }
        }
    }

    /** Several changes in a row, as when an episode ends and the next starts, make one reload. */
    private fun bumpHome() {
        silo.forgetAhead()
        homeBump?.cancel()
        homeBump = scope.launch { kotlinx.coroutines.delay(1_500); memHome = null; homeBehind = false; homeTick++ }
    }

    /** True from the moment the player closes until Home is dropped for a fresh read: its cards are a step behind. */
    @Volatile var homeBehind = false
        private set

    /** The player is closing and its last position is on the way to Silo. Always followed by [playbackEnded]. */
    fun playbackLeaving() { homeBehind = true }

    /**
     * A stream has just closed and Silo has its last position: Continue Watching and the hero have moved.
     * Silo says so over the live socket too, but a missed event must not leave Home on the old episode.
     */
    fun playbackEnded() = bumpHome()

    /** The app came on screen or left it. The socket runs only while it is on screen. */
    fun onScreen(on: Boolean) {
        foreground = on
        if (on) { if (left) { left = false; atDoor = asks(cold = false) }; live.start() } else { shutDoor(); live.stop(); left = true; store.seenAt = System.currentTimeMillis() }
    }
    private var left = false

    // ---- Who is watching ----
    /** What the app asks before it shows a page again. The root answers it and puts it back to nothing. */
    var atDoor by mutableStateOf(Door.Asks.Nothing)

    /** What stands before the pages now. [cold]: the app has just started, and no PIN typed before counts. */
    fun asks(cold: Boolean): Door.Asks {
        val p = store.profile ?: return Door.Asks.Nothing
        val seen = store.seenAt
        val a = Door.asks(settings.askWho, store.household.size, p.hasPin, store.profileToken != null, settings.simpleMode || kids, cold, if (seen == 0L) 0L else System.currentTimeMillis() - seen)
        if (a != Door.Asks.Nothing) store.profileToken = null
        return a
    }

    /** The profiles of this account, kept for the next start. */
    suspend fun household(): List<Profile> = catalog.profiles().also { if (it.isNotEmpty()) store.household = it }

    private fun restartLive() { live.stop(); if (foreground) live.start() }

    // ---- Connection speed ----
    /** The latest speed test on this Fire TV, kept for an hour and sent with each start on Auto. */
    var speed by mutableStateOf<SpeedResult?>(null)
        private set
    var speedTesting by mutableStateOf(false)
        private set
    var speedError by mutableStateOf<String?>(null)
        private set
    private var speedAt = 0L
    /** What two connections at once brought, after a test started by hand. Null when the server refused or was not asked. */
    var speedTogether by mutableStateOf<Int?>(null)
        private set

    /**
     * What the line brings, for the choice between two files of a film. It changes less in a day than a stream's quality
     * needs to know, so an older reading counts too. The test is short and a film is long: where a film has shown that
     * the line brings more, this counts. "Over 189 Mbps" carries everything and says nothing here.
     */
    fun lineKbps(): Int? {
        val now = System.currentTimeMillis()
        val test = speed?.takeIf { now - speedAt < LINE_HOLDS_MS } ?: return null
        return if (test.lowerBound) null else maxOf(test.kbps, seenKbps.takeIf { now - seenAt < LINE_HOLDS_MS } ?: 0)
    }
    /** The same, unless the viewer wants the best file on any line. */
    fun lineForFiles(): Int? = lineKbps().takeIf { settings.thinLine == VersionPick.LIGHTER }

    private var seenKbps = 0
    private var seenAt = 0L
    /** What a film has just had from the line. */
    fun sawLine(kbps: Int) { val now = System.currentTimeMillis(); if (kbps >= seenKbps || now - seenAt >= LINE_HOLDS_MS) { seenKbps = kbps; seenAt = now } }

    fun recentKbps(): Int? = speed?.takeIf { System.currentTimeMillis() - speedAt < 3_600_000 }?.kbps

    /**
     * A quick automatic test (20 MB, at most 3 seconds) when there is no recent reading, or the
     * accurate one from Settings (up to 8 seconds). Never while something plays: the player has the link.
     */
    fun testSpeed(manual: Boolean) {
        if (speedTesting || (!manual && recentKbps() != null)) return
        val c = catalog
        speedTesting = true
        speedError = null
        if (manual) speedTogether = null
        scope.launch {
            runCatching {
                if (!c.speedTestOn()) throw SiloException(501, "This server can’t test your connection.")
                c.measureSpeed(if (manual) 400_000_000 else 20_000_000, if (manual) 8_000 else 3_000)
            }.onSuccess { r ->
                speed = r; speedAt = System.currentTimeMillis()
                runCatching { c.reportSpeed(r, transport(), manual) }
                // By hand only, as it takes four seconds more. HTTP/1.1 keeps the two on connections of their own.
                if (manual && !demo) {
                    val apart = http.newBuilder().protocols(listOf(okhttp3.Protocol.HTTP_1_1)).connectionPool(okhttp3.ConnectionPool()).build()
                    speedTogether = runCatching { silo.measureTogether(OkHttpTransport(apart)) }.getOrNull()
                    Trace.say("speed test: one connection ${r.kbps} kbps, two at once ${speedTogether ?: "not measured"} kbps")
                    apart.connectionPool.evictAll()
                }
            }.onFailure { if (manual) speedError = it.message ?: "The speed test didn’t finish." }
            speedTesting = false
        }
    }

    private fun transport(): String {
        val cm = app.getSystemService(android.net.ConnectivityManager::class.java) ?: return "other"
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return "other"
        return when {
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
            else -> "other"
        }
    }

    /** Unread notifications for the badge on the rail. */
    var unread by mutableStateOf(0)

    fun refreshUnread() {
        val c = catalog
        scope.launch { runCatching { c.unreadNotifications() }.onSuccess { unread = it } }
    }

    /** Saves a profile setting in Silo and applies it here at once; on failure the old value returns. */
    fun setAdvisory(on: Boolean) {
        val before = features
        features = features.copy(showAdvisoryAge = on)
        val c = catalog
        scope.launch {
            runCatching { c.saveProfileSetting(ServerFeatures.SHOW_ADVISORY, kotlinx.serialization.json.JsonPrimitive(on)) }
                .onFailure { features = before; Toast.show("Couldn’t save that to Silo. Try again.") }
        }
    }

    fun setBufferingMode(mode: String) {
        val before = features
        features = features.copy(bufferingMode = mode)
        val c = catalog
        scope.launch {
            runCatching { c.saveProfileSetting(ServerFeatures.BUFFERING_MODE, kotlinx.serialization.json.JsonPrimitive(mode)) }
                .onFailure { features = before; Toast.show("Couldn’t save that to Silo. Try again.") }
        }
    }

    /** A Settings page saved a Silo setting: read the profile's roaming settings again, and Home if it changed what Home shows. */
    fun settingSaved(key: String) {
        featuresKey = null; loadFeatures()
        if (key == SettingKeys.HIDE_WATCHED || key == SettingKeys.NEXT_UP_MODE || key == SettingKeys.NEW_FIRST ||
            key == SettingKeys.METADATA_LANG || key == SettingKeys.HIDDEN_LIBRARIES) {
            memHome = null; RowsMemo.expire(); homeTick++
        }
        // A hidden library leaves at once: no kept page may show its titles again, not even for a moment.
        if (key == SettingKeys.HIDDEN_LIBRARIES) { PagedCache.clear(); TileArt.clear(); RowsMemo.clear() }
    }

    // ---- Home cache: memory for going back, disk for an instant first screen ----
    private var memHome: Pair<String, List<HomeSection>>? = null
    private val homeKey get() = (if (demo) "demo-" else "") + (if (kids) "kids-${settings.kidsLevel}-" else "") + (store.profile?.id ?: "none")
    private val homeFile get() = File(app.cacheDir, "home-${if (kids) "kids-${settings.kidsLevel}-" else ""}${store.profile?.id ?: "none"}.json")

    /** The Home already in memory, for use during composition: never touches the disk. */
    fun memoryHome(): List<HomeSection>? = memHome?.takeIf { it.first == homeKey }?.second

    /** Memory, else the saved copy on disk. Reads a file: call it off the main thread. */
    fun cachedHome(): List<HomeSection>? {
        memHome?.takeIf { it.first == homeKey }?.let { return it.second }
        if (demo) return null
        return readHomeFile()?.also { memHome = homeKey to it }
    }

    private fun readHomeFile(): List<HomeSection>? =
        runCatching { SiloJson.decodeFromString(ListSerializer(HomeSection.serializer()), homeFile.readText()) }.getOrNull()

    /** Reads the saved Home on a background thread at launch, so the first screen needs no disk read. */
    fun warmHome() {
        // Behind a PIN nothing is read before the PIN is.
        if (demo || store.profile == null || store.profile?.hasPin == true) return
        val key = homeKey
        scope.launch { readHomeFile()?.let { if (memHome == null && homeKey == key) memHome = key to it } }
    }

    /** A search a link or voice asked for, picked up by the Search page when it opens. */
    var pendingSearch: String? by mutableStateOf(null)

    // ---- Discovery: the whole library, its lists and the profile's taste, shared by every page ----

    /** The last loaded discovery state. Composables read it to show match and reasons once ready. */
    val discoveryState = androidx.compose.runtime.mutableStateOf<Discovery?>(null)
    /** Titles read so far by a load in progress, for the "Loading your library" line. */
    val discoveryProgress = androidx.compose.runtime.mutableIntStateOf(0)
    private var discoveryKey: String? = null
    private var discoveryAt = 0L
    private var discoveryJob: kotlinx.coroutines.Deferred<Discovery>? = null
    private var discoveryJobKey: String? = null
    private val discoveryLock = kotlinx.coroutines.sync.Mutex()
    // "lib3": older copies hold up to the whole library, too big for a Fire TV Stick to reopen.
    // Kids mode keeps a library file of its own: the full one must never be read back into it.
    private val discoveryFile get() = File(app.cacheDir, "lib3-${if (kids) "kids-${settings.kidsLevel}-" else ""}${store.profile?.id ?: "none"}.json")

    /**
     * The library, history, ratings and collections for this profile.
     *
     * Returns at once when a copy is in memory or saved on the device, and refreshes it in the
     * background once it is ten minutes old. Only the very first load on a device waits for the
     * download. The load runs in the app's own scope, so leaving a page never cancels it and
     * every page shares one download.
     */
    suspend fun discovery(force: Boolean = false): Discovery {
        val key = homeKey
        current(key, force)?.let { return it }
        discoveryLock.withLock {
            current(key, force)?.let { return it }
            if (!demo) readDiscovery(key)?.let { saved ->
                if (homeKey == key) { discoveryState.value = saved; discoveryKey = key; discoveryAt = 0L }
                startDiscovery(key) // a saved copy is refreshed once per launch
                return saved
            }
        }
        return startDiscovery(key).await()
    }

    /** The copy in memory for [key], starting a background refresh when it is old or [force] asks. */
    private fun current(key: String, force: Boolean): Discovery? =
        discoveryState.value?.takeIf { discoveryKey == key }?.also {
            if (force || System.currentTimeMillis() - discoveryAt >= 10 * 60_000) startDiscovery(key)
        }

    @Synchronized
    private fun startDiscovery(key: String): kotlinx.coroutines.Deferred<Discovery> {
        discoveryJob?.takeIf { it.isActive && discoveryJobKey == key }?.let { return it }
        discoveryProgress.intValue = 0
        val source = catalog
        val file = discoveryFile
        val save = !demo
        return scope.async {
            val (d, snap) = Discovery.load(source) { n -> discoveryProgress.intValue = n }
            if (homeKey == key) {
                discoveryState.value = d; discoveryKey = key; discoveryAt = System.currentTimeMillis()
            }
            // Saved after the pages have their lists: nobody waits on the disk.
            if (save) scope.launch { runCatching { writeDiscovery(file, snap) } }
            d
        }.also { discoveryJob = it; discoveryJobKey = key }
    }

    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    private suspend fun readDiscovery(key: String): Discovery? = kotlinx.coroutines.withContext(loaderDispatcher) {
        val file = discoveryFile
        app.cacheDir.listFiles { f -> f.name.startsWith("library-") || f.name.startsWith("lib2-") }?.forEach { it.delete() }
        if (!file.exists() || homeKey != key) return@withContext null
        runCatching { file.inputStream().buffered().use { Discovery.from(SiloJson.decodeFromStream(Discovery.Snapshot.serializer(), it)) } }
            .onFailure { file.delete() }.getOrNull()
    }

    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    private fun writeDiscovery(file: File, snap: Discovery.Snapshot) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.outputStream().buffered().use { SiloJson.encodeToStream(Discovery.Snapshot.serializer(), snap, it) }
        if (!tmp.renameTo(file)) tmp.delete()
    }

    /** Marks the library as out of date after a rating or a Not interested: the next read refreshes it in the background. */
    fun forgetDiscovery() { discoveryAt = 0L }

    private var tasteBumps: kotlinx.coroutines.Job? = null
    /**
     * The profile's favourites changed in the taste picker. Home is read again now, and three
     * more times as the server finishes working the new taste into its rows.
     */
    fun tasteChanged() {
        forgetHome(); forgetDiscovery(); RowsMemo.expire(); homeTick++
        tasteBumps?.cancel()
        tasteBumps = scope.launch {
            for (wait in listOf(4_000L, 15_000L, 45_000L)) { kotlinx.coroutines.delay(wait); forgetHome(); RowsMemo.expire(); homeTick++ }
        }
    }

    /** Checks GitHub for newer releases of Aurora. */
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
        // The name the owner gave this television in its own settings, where the system lets an app read it.
        val given = runCatching { android.provider.Settings.Global.getString(app.contentResolver, "device_name") }.getOrNull()
        return deviceLabel(Build.MODEL.orEmpty(), Build.MANUFACTURER.orEmpty(), given, Brand.NAME)
    }
}

/**
 * The name Silo lists this television under, in "Your devices" and "Signed-in sessions".
 *
 * Silo shows this name and nothing about the app. Two televisions of one kind then read alike, and nobody can
 * tell which sign-in is which or which app made it. So the name is the owner's own name for the television when
 * there is one, else its kind, and the app in brackets. A header takes plain ASCII only: anything else is folded
 * or dropped, since one odd letter in a name would otherwise fail every call.
 */
internal fun deviceLabel(model: String, manufacturer: String, given: String?, appName: String): String {
    fun plain(x: String) = java.text.Normalizer.normalize(x, java.text.Normalizer.Form.NFD)
        .replace('\u2019', '\'').filter { it.code in 0x20..0x7E }.trim().replace(Regex("\\s+"), " ")
    // Fire TV model codes: AFT*. Give people a name they recognise.
    val kind = when {
        model.startsWith("AFTA") || model.startsWith("AFTR") || model.startsWith("AFTGAZL") -> "Fire TV Cube"
        model.startsWith("AFT") -> "Fire TV"
        else -> plain(manufacturer.replaceFirstChar { it.uppercase() } + " " + model)
    }
    val name = given?.let(::plain)?.takeIf { it.length in 2..60 } ?: kind.ifBlank { "Television" }
    val by = plain(appName)
    return (if (by.isEmpty() || name.contains(by, ignoreCase = true)) name else "$name ($by)").take(120)
}

val LocalGraph = staticCompositionLocalOf<Graph> { error("Graph not provided") }

private const val DEVICE_FRESH_MS = 5_000L

/** How long a reading of the line counts for the choice between two files. */
private const val LINE_HOLDS_MS = 12 * 3_600_000L
