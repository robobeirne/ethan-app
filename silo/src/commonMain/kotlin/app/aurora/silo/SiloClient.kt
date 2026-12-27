package app.aurora.silo

import app.aurora.silo.offline.Acting
import app.aurora.silo.offline.DownloadCapability
import app.aurora.silo.offline.DownloadEntry
import app.aurora.silo.offline.DownloadPage
import app.aurora.silo.offline.DownloadRequest
import app.aurora.silo.offline.OfflineManifest
import app.aurora.silo.offline.ProgressEvent
import app.aurora.silo.offline.ProgressResult
import app.aurora.silo.offline.StatusEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.serializer
import kotlinx.coroutines.IO
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.io.IOException

/** Everything the app keeps between launches. Implemented on Android with DataStore. */
interface SessionStore {
    var server: String?
    var accessToken: String?
    var refreshToken: String?
    var account: Account?
    var profile: Profile?
    var profileToken: String?
    val deviceId: String
}

class InMemorySessionStore(override val deviceId: String = "aurora-" + randomId()) : SessionStore {
    override var server: String? = null
    override var accessToken: String? = null
    override var refreshToken: String? = null
    override var account: Account? = null
    override var profile: Profile? = null
    override var profileToken: String? = null
}

/** Identifies this app to Silo in its device and session lists. */
data class ClientInfo(
    val deviceName: String,
    val platform: String = "firetv",
    val clientName: String = "Aurora",
    val version: String,
)

const val INSECURE = "client:insecure-transport"
const val PASSWORD_CHANGE_REQUIRED = "password_change_required"
const val TEMPORARY_PASSWORD =
    "This is a temporary password. On your phone, open your Silo website, sign in and choose your own password. Then sign in here with the new one."

/**
 * True for addresses inside a home network or a private overlay (Tailscale, WireGuard):
 * loopback, RFC 1918, link-local, CGNAT 100.64/10, IPv6 ULA and link-local, single-label
 * names and the .local, .lan, .home, .home.arpa, .internal and .ts.net suffixes.
 */
fun isPrivateHost(host: String): Boolean {
    val h = host.lowercase().trim('[', ']').trimEnd('.')
    if (h == "localhost" || '.' !in h && ':' !in h) return true
    val suffixes = listOf(".local", ".lan", ".home", ".home.arpa", ".internal", ".localdomain", ".ts.net")
    if (suffixes.any { h.endsWith(it) }) return true
    val v4 = h.split('.').takeIf { it.size == 4 }?.map { it.toIntOrNull() ?: return false }
    if (v4 != null) {
        val (a, b) = v4
        return a == 10 || a == 127 || (a == 172 && b in 16..31) || (a == 192 && b == 168) ||
            (a == 169 && b == 254) || (a == 100 && b in 64..127)
    }
    if (':' in h) return h == "::1" || h.startsWith("fc") || h.startsWith("fd") || h.startsWith("fe8") || h.startsWith("fe9") || h.startsWith("fea") || h.startsWith("feb")
    return false
}

class SiloException(
    val status: Int,
    override val message: String,
    val problemType: String? = null,
) : IOException(message) {
    val isAuth get() = status == 401
    val isOffline get() = status == 0
    val isInsecure get() = problemType == INSECURE
    val needsNewPassword get() = code == PASSWORD_CHANGE_REQUIRED
    /**
     * Silo no longer takes the cursor sent. It signs each cursor over the whole question, the page
     * size and what the viewer may see, and refuses one that arrives under anything else.
     */
    val isStaleCursor get() = status == 400 && code == "invalid_cursor"
    /** The server answered well, and the answer is not one this app can read. [message] names the answer and the place in it. */
    val isUnreadable get() = problemType == UNREADABLE
    /** The server began a good answer and the connection ended before all of it came. [message] names the answer. */
    val isCutShort get() = problemType == CUT_SHORT

    companion object {
        const val UNREADABLE = "decode"
        const val CUT_SHORT = "cut-short"

        /** A path as a person can read it back from a photo of the screen: no ids, no query. */
        fun plain(path: String): String = path.substringBefore('?').trim('/').split('/').joinToString("/") { if (it.any(Char::isDigit) || it.length > 24) "…" else it }

        /** Where in the answer the reader stopped, as kotlinx names it ("$.playback_plan.stream"), without any of the answer's own text. */
        fun where(e: Throwable): String? = Regex("""at path:? (\$[A-Za-z0-9_.\[\]]*)""").find(e.message.orEmpty())?.groupValues?.get(1)?.removePrefix("$")?.trim('.')?.takeIf { it.isNotEmpty() }
    }
    val code: String? get() = problemType?.substringBefore('?')?.substringAfterLast('/')?.substringBefore('#')
}

val SiloJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    coerceInputValues = true
    encodeDefaults = true
}

/** The calls the browse UI needs. The live client and the demo catalog both implement it. */
interface Catalog : Extras {
    suspend fun profiles(): List<Profile>
    suspend fun verifyPin(profileId: String, pin: String): PinResult
    suspend fun home(): List<HomeSection>
    suspend fun libraries(): List<Library>
    suspend fun browse(query: BrowseQuery): ItemPage
    suspend fun search(text: String): List<Item>
    suspend fun item(id: String): Item
    suspend fun seasons(seriesId: String): List<Season>
    suspend fun episodes(seriesId: String, season: Int): List<Item>
    suspend fun watch(id: String): Item
    /**
     * Reads what [watch] will be asked for and keeps it for one press of Play. A title page calls this once it stands.
     * Anything this app changes on the server in the meantime drops it, and so does a minute's age.
     */
    suspend fun watchAhead(id: String) {}
    suspend fun moreLikeThis(id: String): List<Item>
    suspend fun setFavorite(id: String, on: Boolean)
    suspend fun setWatchlist(id: String, on: Boolean)
    suspend fun setWatched(id: String, on: Boolean)
    suspend fun setRating(id: String, rating: Int?)
    suspend fun trickplay(id: String, fileId: String): Trickplay?
    /** Every genre, country and language the catalog holds, for filter menus. */
    suspend fun facets(type: String? = null): Facets
    /** A structured catalog query: genre, decade, country, score, watched state, sort. */
    suspend fun query(q: CatalogQuery): ItemPage
    /** Hides a card from Continue Watching or Next Up without touching its progress. */
    suspend fun dismiss(surface: String, item: Item)
    suspend fun setNotInterested(id: String, on: Boolean)
    suspend fun person(id: String): Person
    suspend fun boxSet(id: String): BoxSet?
    fun imageUrl(path: String?): String?
}

/** The calls the player needs. */
interface PlaybackApi {
    suspend fun capabilities(): PlaybackCapabilities
    suspend fun start(request: StartRequest): PlaybackDecision
    suspend fun progress(sessionId: String, report: ProgressReport)
    suspend fun stop(sessionId: String, report: StopReport)
    /** Failure recovery: another plan for the same session, or a terminal. */
    suspend fun replan(sessionId: String, request: ReplanRequest): PlaybackDecision = throw SiloException(501, "This server can't replan.")
    /** Fire and forget. Silo queues it; a 429 means drop it. */
    suspend fun routeEvent(event: RouteEvent) {}
    /** Absolute URL for a plan's stream path, carrying the account token as the web client does. */
    fun streamUrl(path: String): String
}

data class BrowseQuery(
    val libraryId: String? = null,
    val sectionId: String? = null,
    val collectionId: String? = null,
    val collectionSource: String? = null,
    val source: String = "query",
    val sort: String? = "title",
    val type: String? = null,
    val genre: String? = null,
    val text: String? = null,
    /** Titles whose sort name starts this way. Silo ignores it beside [text], so ask for it alone. */
    val namePrefix: String? = null,
    val cursor: String? = null,
    val limit: Int = 60,
    /** Asks Silo for an estimated total instead of an exact count, which is far cheaper on big libraries. */
    val skipTotal: Boolean = false,
)

/**
 * Search results in the order a viewer reads them: titles that start with what was typed, then
 * titles holding a word that starts with it, then the rest. Silo's own order holds within each.
 */
internal fun rankSearch(typed: String, items: List<Item>): List<Item> {
    val q = typed.trim().lowercase()
    if (q.isEmpty()) return items.distinctBy { it.id }
    fun rank(i: Item): Int {
        val t = i.title.lowercase()
        val bare = t.removePrefix("the ").removePrefix("a ").removePrefix("an ")
        return when {
            t.startsWith(q) || bare.startsWith(q) -> 0
            t.split(' ', '-', ':').any { it.startsWith(q) } -> 1
            else -> 2
        }
    }
    return items.distinctBy { it.id }.sortedBy(::rank)
}

/**
 * A catalog query the filter browser builds. [rules] combine with AND;
 * [sort] is a Silo sort field (title, added_at, release_date, rating_imdb,
 * rating_rt_critic, rating_rt_audience, runtime, random) and [desc] its order.
 */
data class CatalogQuery(
    val type: String? = null,
    val rules: List<QueryRule> = emptyList(),
    val sort: String = "added_at",
    val desc: Boolean = true,
    val personId: String? = null,
    val libraryId: String? = null,
    val namePrefix: String? = null,
    val cursor: String? = null,
    val limit: Int = 60,
    /** Each list is a group where one rule must hold, such as "any of these studios". */
    val anyOf: List<List<QueryRule>> = emptyList(),
    /** Skips Silo's exact count, which costs a full scan on a big library. */
    val skipTotal: Boolean = false,
    /** Start the result at this zero-based position, for an A to Z jump. */
    val seek: Int? = null,
    /**
     * A Kids section question: titles the section does not hold are dropped from each page after
     * the server answers. Silo cannot say "rated 12 at most, or not rated", so the last check is here.
     */
    val kidsShelf: Boolean = false,
    /** Score ranges joined by "and" and "or". [Catalog.scored] answers them; a plain query does not look at them. */
    val scores: ScoreRules = ScoreRules(),
    /** Order by this source's score in place of [sort]. Answered by [Catalog.scored] too. */
    val scoreSort: ScoreSource? = null,
) {
    /** [page] as this question wants it. */
    fun kept(page: ItemPage): ItemPage {
        if (!kidsShelf) return page
        val items = page.items.filter(app.aurora.silo.discover.KidsShelf::fits)
        return page.copy(items = items, total = page.total?.let { it - (page.items.size - items.size) }?.coerceAtLeast(items.size))
    }
}

/** One letter of an A to Z jump bar: where its first title sits in a title-sorted query. */
@kotlinx.serialization.Serializable
data class Letter(val letter: String, val count: Int = 0, val position: Int = 0)

@kotlinx.serialization.Serializable
internal data class LetterIndex(val total: Int = 0, val letters: List<Letter> = emptyList())

private const val BROWSE_PAGE = 200
private const val QUERY_PAGE = 100
/** A Kids section page is topped up until it holds this many titles, or the page size asked for if smaller. */
private const val KIDS_FILL = 30
/** Pages read at most to fill one Kids section page. */
private const val KIDS_ROUNDS = 8

class SiloClient(
    private val store: SessionStore,
    private val info: ClientInfo,
    internal val transport: SiloTransport,
) : Catalog, PlaybackApi, app.aurora.silo.offline.DownloadApi {

    // OkHttp added the charset to a text body; kept, so requests stay byte for byte what they were.
    private val jsonType = "application/json; charset=utf-8"

    /** Called once when the server ends the session, so the app can return to sign-in. */
    @kotlin.concurrent.Volatile var onSignedOut: (() -> Unit)? = null
    private val refreshLock = Mutex()

    /** Image widths sized for a 1080p TV: cards, the full-screen billboard and title logos. */
    private val imageParams = "image_size=large&poster_width=500&backdrop_width=1920&logo_width=900&still_width=720&photo_width=300"

    // ---------- sign-in (no session needed) ----------

    suspend fun identity(server: String): ServerIdentity =
        call("GET", "/system/identity", null, serializer(), server = server, auth = false)

    suspend fun login(server: String, username: String, password: String): TokenPair {
        val body = SiloJson.encodeToString(LoginBody.serializer(), LoginBody(username, password))
        val pair: TokenPair = call("POST", "/auth/login", body, serializer(), server = server, auth = false)
        adopt(server, pair)
        refuseTemporaryPassword(pair)
        return pair
    }

    /** The name this account signs in with, when the server told it. A sign-in with a code may not. */
    val username: String? get() = store.account?.username?.takeIf { it.isNotBlank() }

    /**
     * True when [password] is the one of the account that is signed in here. It asks the server the way sign-in
     * does, under a device name of its own, so the session of this device stays as it is; the one that the answer
     * brings is ended at once. [name] is the account's name where [username] does not know it. With no server in reach it throws.
     */
    suspend fun checkPassword(password: String, name: String = username.orEmpty()): Boolean {
        val asker = mapOf("X-Silo-Device-Id" to store.deviceId + "-check")
        val body = SiloJson.encodeToString(LoginBody.serializer(), LoginBody(name.trim(), password))
        val pair: TokenPair = try { call("POST", "/auth/login", body, serializer(), auth = false, headers = asker) }
        catch (e: SiloException) { if (e.status == 401 || e.status == 400) return false else throw e }
        val signed = asker + ("Authorization" to "Bearer ${pair.accessToken}")
        return try {
            val mine = store.account?.id?.takeIf { it.isNotBlank() }
            val theirs = pair.user?.id?.takeIf { it.isNotBlank() }
            // The right password of somebody else's account opens nothing here.
            if (mine != null && theirs != null) mine == theirs
            else call<ProfileList>("GET", "/profiles", null, serializer(), auth = false, headers = signed).items.any { it.id == store.profile?.id }
        } finally {
            withContext(NonCancellable) { runCatching { callRaw("POST", "/auth/logout", null, auth = false, retry = false, headers = signed).close() } }
        }
    }

    /**
     * Silo blocks every call from an account holding a temporary password until it picks
     * a new one, and Aurora has no keyboard-friendly way to do that on a TV. Sign the
     * fresh session out and tell the person to change it in Silo's web app first.
     */
    private suspend fun refuseTemporaryPassword(pair: TokenPair) {
        if (pair.user?.passwordChangeRequired != true) return
        logout()
        throw SiloException(403, TEMPORARY_PASSWORD, "https://silo/problems/$PASSWORD_CHANGE_REQUIRED")
    }

    suspend fun startDeviceLogin(server: String): DeviceLoginStart {
        val body = SiloJson.encodeToString(DeviceStartBody.serializer(), DeviceStartBody(info.deviceName, info.platform))
        return call("POST", "/auth/device/start", body, serializer(), server = server, auth = false)
    }

    /** Polls once. On approval the session is stored and `tokens` is set. */
    suspend fun pollDeviceLogin(server: String, deviceCode: String): DeviceLoginPoll {
        val body = SiloJson.encodeToString(DevicePollBody.serializer(), DevicePollBody(deviceCode))
        val poll: DeviceLoginPoll = call("POST", "/auth/device/poll", body, serializer(), server = server, auth = false)
        poll.tokens?.let { adopt(server, it); refuseTemporaryPassword(it) }
        return poll
    }

    suspend fun cancelDeviceLogin(server: String, deviceCode: String) {
        val body = SiloJson.encodeToString(DevicePollBody.serializer(), DevicePollBody(deviceCode))
        runCatching { callRaw("POST", "/auth/device/cancel", body, server = server, auth = false).close() }
    }

    suspend fun logout() {
        runCatching { callRaw("POST", "/auth/logout", null, retry = false).close() }
        store.accessToken = null; store.refreshToken = null; store.account = null
        store.profile = null; store.profileToken = null
    }

    private fun adopt(server: String, pair: TokenPair) {
        store.server = server
        store.accessToken = pair.accessToken
        store.refreshToken = pair.refreshToken
        pair.user?.let { store.account = it }
        store.profile = null
        store.profileToken = null
    }

    // ---------- catalog ----------

    override suspend fun profiles(): List<Profile> = get<ProfileList>("/profiles").items

    override suspend fun verifyPin(profileId: String, pin: String): PinResult =
        post("/profiles/${enc(profileId)}/verify-pin", SiloJson.encodeToString(PinBody.serializer(), PinBody(pin)))

    override suspend fun home(): List<HomeSection> = get<HomeSections>("/home/sections?$imageParams").sections

    override suspend fun libraries(): List<Library> {
        val all = get<LibraryList>("/user/libraries").items.sortedBy { it.sortOrder }
        // Silo leaves the profile's own hidden libraries in the list: navigation filters by the setting.
        val hidden = runCatching { SettingKeys.libraryIds(profileSettings(listOf(SettingKeys.HIDDEN_LIBRARIES))[SettingKeys.HIDDEN_LIBRARIES]) }.getOrDefault(emptySet())
        return all.filter { it.id !in hidden }
    }

    /**
     * Silo serves at most 200 titles a page here. Larger asks are fetched page
     * by page and joined, so a big library still fills its rows. Every page asks for the same
     * number: Silo signs a cursor over the page size and refuses it (400) under another.
     * The answer is cut to the size asked for.
     */
    override suspend fun browse(query: BrowseQuery): ItemPage {
        if (query.limit <= BROWSE_PAGE) return browsePage(query)
        val out = mutableListOf<Item>()
        var cursor: String? = null
        var last: ItemPage
        do {
            last = browsePage(query.copy(cursor = cursor, limit = BROWSE_PAGE))
            out += last.items
            cursor = last.page?.nextCursor
        } while (last.page?.hasMore == true && cursor != null && out.size < query.limit && last.items.isNotEmpty())
        return last.copy(items = out.take(query.limit))
    }

    private suspend fun browsePage(query: BrowseQuery): ItemPage {
        val p = linkedMapOf(
            "source" to query.source, "library_id" to query.libraryId, "section_id" to query.sectionId,
            "collection_id" to query.collectionId, "sort" to query.sort, "type" to query.type,
            "genre" to query.genre, "q" to query.text, "name_prefix" to query.namePrefix, "cursor" to query.cursor, "limit" to query.limit.toString(),
            "scope" to if (query.source == "section") "home" else null,
            "skip_total" to if (query.skipTotal) "true" else null,
        ).filterValues { !it.isNullOrBlank() }
        val qs = p.entries.joinToString("&") { "${it.key}=${enc(it.value!!)}" }
        return get("/catalog?$qs&$imageParams")
    }

    /**
     * Silo's text search, with the titles that start with what was typed asked for beside it.
     * Three letters of a name ("shr") can find people and no title in the text search alone.
     */
    override suspend fun search(text: String): List<Item> = kotlinx.coroutines.coroutineScope {
        val q = text.trim()
        val starts = async {
            if (q.length !in 2..24) emptyList()
            else runCatching { browse(BrowseQuery(namePrefix = q, sort = "title", limit = 12, skipTotal = true)).items }.getOrDefault(emptyList())
        }
        val found = browse(BrowseQuery(text = text, sort = null, limit = 48)).items
        rankSearch(q, starts.await() + found)
    }

    override suspend fun item(id: String): Item = get("/catalog/items/${enc(id)}?$imageParams")

    override suspend fun seasons(seriesId: String): List<Season> =
        get<SeasonList>("/catalog/series/${enc(seriesId)}/seasons?image_size=medium").items

    override suspend fun episodes(seriesId: String, season: Int): List<Item> =
        get<ItemPage>("/catalog/series/${enc(seriesId)}/seasons/$season/episodes?$imageParams").items

    override suspend fun watch(id: String): Item {
        ahead.take(id, store.profile?.id)?.let { return it }
        return get("/watch/${enc(id)}?$imageParams")
    }

    private val ahead = WatchAhead()
    /** Something was watched on another screen: what was read ahead may name the wrong place. */
    fun forgetAhead() = ahead.drop()
    override suspend fun watchAhead(id: String) {
        val who = store.profile?.id
        if (ahead.holds(id, who)) return
        val asked = ahead.changes
        ahead.keep(id, who, get("/watch/${enc(id)}?$imageParams"), asked)
    }

    override suspend fun moreLikeThis(id: String): List<Item> =
        runCatching { get<ItemPage>("/recommendations/similar/${enc(id)}?limit=24&$imageParams").items }
            .getOrNull()?.takeIf { it.isNotEmpty() }
            ?: runCatching { get<ItemPage>("/recommendations/because-watched/${enc(id)}?limit=24&$imageParams").items }
                .getOrDefault(emptyList())

    override suspend fun setFavorite(id: String, on: Boolean) = toggle("/favorites/${enc(id)}", on, "PUT")
    override suspend fun setWatchlist(id: String, on: Boolean) = toggle("/watchlist/${enc(id)}", on, "PUT")
    override suspend fun setWatched(id: String, on: Boolean) = toggle("/watched/${enc(id)}", on, "POST")

    override suspend fun setRating(id: String, rating: Int?) {
        if (rating == null) callRaw("DELETE", "/ratings/${enc(id)}", null).close()
        else callRaw("PUT", "/ratings/${enc(id)}", """{"rating":$rating}""").close()
    }

    override suspend fun trickplay(id: String, fileId: String): Trickplay? =
        runCatching { get<Trickplay>("/watch/${enc(id)}/trickplay?file_id=${enc(fileId)}") }.getOrNull()

    override suspend fun facets(type: String?): Facets =
        get("/catalog/filters?skip_technical=true" + (type?.let { "&type=${enc(it)}" } ?: ""))

    /** Older servers have no counts, or no such route: the caller falls back to the names in [facets]. */
    override suspend fun facetValues(facet: String, type: String?, limit: Int): List<FacetValue> = runCatching {
        get<FacetMatches>("/catalog/filters/search?facet=${enc(facet)}&limit=${limit.coerceIn(1, 100)}" + (type?.let { "&type=${enc(it)}" } ?: "")).values
    }.getOrDefault(emptyList())

    /**
     * Filtered queries page at 100 titles: larger asks are joined from several pages.
     *
     * Silo signs each cursor over the question and its page size, and refuses it (400) under any
     * other. So every page of a joined answer asks for 100, however many are still wanted, and
     * the answer can hold up to one page more than [CatalogQuery.limit]: the cursor handed back
     * continues after the last title in it. A caller that pages on keeps its own limit the same
     * from page to page for the same reason.
     */
    override suspend fun query(q: CatalogQuery): ItemPage {
        if (q.limit <= QUERY_PAGE) return queryPage(q)
        val out = mutableListOf<Item>()
        var cursor: String? = q.cursor
        var last: ItemPage
        do {
            last = queryPage(q.copy(cursor = cursor, limit = QUERY_PAGE))
            out += last.items
            cursor = last.page?.nextCursor
        } while (last.page?.hasMore == true && cursor != null && out.size < q.limit && last.items.isNotEmpty())
        return last.copy(items = out)
    }

    /**
     * One page of [q]. A Kids section page loses the titles that do not fit once the server has
     * answered, so it is topped up from the pages after it: a run of unfit titles must not read
     * as the end of the list. The cursor handed back is the last one read.
     */
    private suspend fun queryPage(q: CatalogQuery): ItemPage {
        if (!q.kidsShelf) return rawPage(q)
        val out = mutableListOf<Item>()
        val want = minOf(q.limit, KIDS_FILL)
        var cursor = q.cursor
        var dropped = 0
        var rounds = 0
        var last: ItemPage
        do {
            last = rawPage(q.copy(cursor = cursor))
            val fit = q.kept(last).items
            dropped += last.items.size - fit.size
            out += fit
            cursor = last.page?.nextCursor
            rounds++
        } while (last.page?.hasMore == true && cursor != null && last.items.isNotEmpty() && out.size < want && rounds < KIDS_ROUNDS)
        return last.copy(items = out, total = last.total?.let { (it - dropped).coerceAtLeast(out.size) })
    }

    private suspend fun rawPage(q: CatalogQuery): ItemPage {
        val body = kotlinx.serialization.json.buildJsonObject {
            put("source", kotlinx.serialization.json.JsonPrimitive(if (q.personId != null) "person" else "query"))
            q.personId?.let { put("person_id", kotlinx.serialization.json.JsonPrimitive(it)) }
            q.libraryId?.let { put("library_id", kotlinx.serialization.json.JsonPrimitive(it)) }
            q.type?.let { put("type", kotlinx.serialization.json.JsonPrimitive(it)) }
            q.namePrefix?.let { put("name_prefix", kotlinx.serialization.json.JsonPrimitive(it)) }
            q.cursor?.let { put("cursor", kotlinx.serialization.json.JsonPrimitive(it)) }
            if (q.cursor == null) q.seek?.takeIf { it > 0 }?.let { put("seek", kotlinx.serialization.json.JsonPrimitive(it)) }
            put("sort", kotlinx.serialization.json.JsonPrimitive(q.sort))
            put("order", kotlinx.serialization.json.JsonPrimitive(if (q.desc) "desc" else "asc"))
            put("limit", kotlinx.serialization.json.JsonPrimitive(q.limit))
            put("match", kotlinx.serialization.json.JsonPrimitive("all"))
            if (q.skipTotal) put("skip_total", kotlinx.serialization.json.JsonPrimitive(true))
            groupsOf(q)?.let { put("groups", it) }
        }
        return post("/catalog/query?$imageParams", body.toString())
    }

    private fun groupsOf(q: CatalogQuery): kotlinx.serialization.json.JsonElement? {
        val groups = (if (q.rules.isNotEmpty()) listOf(QueryGroup("all", q.rules)) else emptyList()) +
            q.anyOf.filter { it.isNotEmpty() }.map { QueryGroup("any", it) }
        return if (groups.isEmpty()) null
        else SiloJson.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(QueryGroup.serializer()), groups)
    }

    /** Silo's letter index for a title-sorted query. Older servers answer 404 or 501: no jump bar then. */
    override suspend fun letters(q: CatalogQuery): List<Letter> = runCatching {
        val body = kotlinx.serialization.json.buildJsonObject {
            q.libraryId?.let { put("library_id", kotlinx.serialization.json.JsonPrimitive(it)) }
            q.type?.let { put("type", kotlinx.serialization.json.JsonPrimitive(it)) }
            put("match", kotlinx.serialization.json.JsonPrimitive("all"))
            put("order", kotlinx.serialization.json.JsonPrimitive(if (q.desc) "desc" else "asc"))
            groupsOf(q)?.let { put("groups", it) }
        }
        post<LetterIndex>("/catalog/letters", body.toString()).letters
    }.getOrDefault(emptyList())

    override suspend fun activeStreams(): List<ActiveStream> =
        runCatching { get<ActiveStreams>("/profiles/household/sessions").items }.getOrDefault(emptyList())

    override suspend fun myRatings(): Map<String, Int> {
        val out = HashMap<String, Int>()
        var cursor: String? = null
        repeat(10) {
            val page: RatingPage = get("/ratings?limit=200" + (cursor?.let { "&cursor=${enc(it)}" } ?: ""))
            page.items.forEach { out[it.itemId] = it.rating }
            cursor = page.page?.nextCursor
            if (page.page?.hasMore != true || cursor == null) return out
        }
        return out
    }

    override suspend fun history(limit: Int): List<Item> =
        browse(BrowseQuery(source = "history", sort = null, limit = limit)).items

    override suspend fun serverCollections(): ServerCollections = get("/collections/server")

    override suspend fun collectionItems(id: String, limit: Int): List<Item> =
        browse(BrowseQuery(source = "library_collection", collectionId = id, sort = null, limit = limit)).items

    override suspend fun personalCollections(): List<PersonalCollection> = get<PersonalCollectionPage>("/collections").items

    override suspend fun collectionCapabilities(): CollectionCapabilities = get("/collections/capabilities")

    override suspend fun myMdbListLists(): List<MdbListAccountList> =
        get<MdbListAccountListPage>("/collections/import/mdblist/mine").let { if (it.configured) it.items else emptyList() }

    override suspend fun importMdbList(list: MdbListAccountList): PersonalCollection =
        post<CollectionImportResult>("/collections/import/mdblist", SiloJson.encodeToString(MdbListImport.serializer(), MdbListImport(list.name, list.url))).collection

    override suspend fun personalCollectionItems(id: String, cursor: String?, limit: Int): ItemPage =
        browsePage(BrowseQuery(source = "user_collection", collectionId = id, sort = null, cursor = cursor, limit = limit))

    override suspend fun watchTonight(limit: Int): WatchTonight = get("/recommendations/watch-tonight?limit=$limit&$imageParams")

    override suspend fun watchTonightCards(mode: String, exclude: List<String>, limit: Int): WatchTonightCards {
        val ex = exclude.takeLast(200).joinToString("") { "&exclude_ids=${enc(it)}" }
        return get("/recommendations/watch-tonight/cards?mode=${enc(mode)}&limit=$limit$ex&$imageParams")
    }

    override suspend fun shuffleKinds(): Set<String> = runCatching {
        get<ShuffleCapability>("/shuffles/capabilities").takeIf { it.allowed && it.state == "available" }?.scopeKinds?.toSet()
    }.getOrNull().orEmpty()

    override suspend fun startShuffle(kind: String, id: String): Shuffle {
        val body = kotlinx.serialization.json.buildJsonObject {
            put("scope", kotlinx.serialization.json.buildJsonObject {
                put("kind", kotlinx.serialization.json.JsonPrimitive(kind)); put("id", kotlinx.serialization.json.JsonPrimitive(id))
            })
        }
        return post("/shuffles", body.toString())
    }

    override suspend fun shuffle(id: String): Shuffle = get("/shuffles/${enc(id)}")

    override suspend fun advanceShuffle(id: String, from: String): Shuffle =
        post("/shuffles/${enc(id)}/advance", kotlinx.serialization.json.buildJsonObject { put("from_content_id", kotlinx.serialization.json.JsonPrimitive(from)) }.toString())

    override suspend fun skipShuffle(id: String, next: String): Shuffle =
        post("/shuffles/${enc(id)}/skip", kotlinx.serialization.json.buildJsonObject { put("next_content_id", kotlinx.serialization.json.JsonPrimitive(next)) }.toString())

    override suspend fun endShuffle(id: String) { runCatching { callRaw("DELETE", "/shuffles/${enc(id)}", null).close() } }

    override suspend fun forYouRows(limit: Int): List<RecommendationRow> =
        get<RecommendationRows>("/recommendations/for-you/rows?limit=$limit&$imageParams").items.filter { it.items.isNotEmpty() }

    override suspend fun recommendationSection(kind: String, key: String?, limit: Int): RecommendationRow? =
        get<RecommendationRow>("/recommendations/section/${enc(kind)}?limit=$limit" + (key?.let { "&key=${enc(it)}" } ?: "") + "&$imageParams")

    override suspend fun canClearProgress(): Boolean = runCatching {
        get<ProgressCapability>("/progress/capabilities").let { it.allowed && it.state == "available" && it.clearResumePosition }
    }.getOrDefault(false)

    // Not retry-safe on the server: a second send could clear a position saved in between. The app never repeats it.
    override suspend fun clearProgress(id: String) { callRaw("DELETE", "/progress/${enc(id)}/position", null).close() }

    // Without a time of its own a write counts as made now, so an older one on its way cannot win over it.
    override suspend fun putProgress(places: List<ResumePlace>): List<String> = places.chunked(100).flatMap { some ->
        val body = PlaceBatch(some.map { PlaceWrite(it.id, (it.seconds * 1000).toLong(), (it.duration * 1000).toLong()) })
        val taken = call<ProgressAnswer>("POST", "/sync/progress", SiloJson.encodeToString(PlaceBatch.serializer(), body), serializer()).items
            .filter { it.status == "success" }.map { it.index }.toSet()
        some.filterIndexed { i, _ -> i !in taken }.map { it.id }
    }

    override suspend fun serverCollectionItems(id: String, cursor: String?, limit: Int): ItemPage =
        browsePage(BrowseQuery(source = "library_collection", collectionId = id, sort = null, cursor = cursor, limit = limit))

    override suspend fun watchHistory(cursor: String?, limit: Int): ItemPage =
        get("/history?limit=$limit" + (cursor?.let { "&cursor=${enc(it)}" } ?: "") + "&$imageParams")

    // Not retry-safe on the server. Sent once.
    override suspend fun removeFromHistory(contentId: String, scope: String) {
        val body = kotlinx.serialization.json.buildJsonObject {
            put("targets", kotlinx.serialization.json.buildJsonArray {
                add(kotlinx.serialization.json.buildJsonObject {
                    put("content_id", kotlinx.serialization.json.JsonPrimitive(contentId)); put("scope", kotlinx.serialization.json.JsonPrimitive(scope))
                })
            })
        }
        callRaw("POST", "/history/remove", body.toString()).close()
    }

    override suspend fun notificationsOn(): Boolean = runCatching {
        get<NotificationCapability>("/notifications/capabilities").let { it.allowed && it.state == "available" && it.inApp.enabled }
    }.getOrDefault(false)

    override suspend fun notifications(unreadOnly: Boolean, cursor: String?): NotificationPage =
        get("/notifications?limit=50&status=" + (if (unreadOnly) "unread" else "all") + (cursor?.let { "&cursor=${enc(it)}" } ?: ""))

    override suspend fun unreadNotifications(): Int = get<UnreadCount>("/notifications/unread-count").count

    override suspend fun markNotificationRead(id: String) { callRaw("POST", "/notifications/${enc(id)}/read", null).close() }

    override suspend fun markAllNotificationsRead(through: String) {
        callRaw("POST", "/notifications/read-all", kotlinx.serialization.json.buildJsonObject { put("through", kotlinx.serialization.json.JsonPrimitive(through)) }.toString()).close()
    }

    override suspend fun saveProfileSetting(key: String, value: kotlinx.serialization.json.JsonElement) {
        callRaw("PUT", "/settings/values/${enc(key)}?scope=profile", kotlinx.serialization.json.buildJsonObject { put("value", value) }.toString()).close()
    }

    /** A one-use pass for the live events socket, bound to the current profile. */
    suspend fun eventsTicket(): EventsTicket = post("/events/ws-ticket", "")

    /** Where the live events socket lives and the headers it opens with. The ticket rides in the subprotocol list, never in the URL. */
    internal fun eventsRequest(ticket: EventsTicket, channels: List<String>): Pair<String, List<Pair<String, String>>> {
        val base = store.server ?: throw SiloException(0, "No server is set.")
        val url = "$base/api/v2/events/ws?channels=" + channels.joinToString(",") { enc(it) }
        return url to listOf(
            "Sec-WebSocket-Protocol" to "${ticket.protocol}, silo.ticket.${ticket.ticket}",
            "X-Silo-Device-Id" to store.deviceId,
            "X-Silo-Client" to info.clientName,
            "X-Silo-Client-Version" to info.version,
            "X-Silo-Client-Family" to "tv",
        )
    }

    override suspend fun profileSettings(keys: List<String>): Map<String, kotlinx.serialization.json.JsonElement> {
        if (keys.isEmpty()) return emptyMap()
        val q = keys.joinToString("&") { "keys=${enc(it)}" }
        return get<EffectiveSettings>("/settings/values/effective?$q").items.associate { it.key to it.value }
    }

    override suspend fun dismiss(surface: String, item: Item) {
        val body = kotlinx.serialization.json.buildJsonObject {
            item.progressUpdatedAt?.let { put("progress_updated_at", kotlinx.serialization.json.JsonPrimitive(it)) }
            item.seriesId?.let { put("series_id", kotlinx.serialization.json.JsonPrimitive(it)) }
        }
        callRaw("PUT", "/home/dismissals/${enc(surface)}/${enc(item.id)}", body.toString()).close()
    }

    override suspend fun setNotInterested(id: String, on: Boolean) = toggle("/not-interested/${enc(id)}", on, "PUT")

    override suspend fun refreshTrailers(id: String): String =
        post<TrailerRefresh>("/catalog/items/${enc(id)}/trailers/refresh", "{}").status

    override suspend fun person(id: String): Person = get("/catalog/people/${enc(id)}")

    override suspend fun boxSet(id: String): BoxSet? =
        runCatching { get<BoxSetEnvelope>("/catalog/items/${enc(id)}/box-set?$imageParams").boxSet }.getOrNull()

    // ---------- 0.13: calendar, box sets, people, "Also in", series alerts ----------

    // Silo answers 422 to a query parameter an endpoint does not name. The calendar and the
    // box set search take no artwork sizes, so none are sent.
    override suspend fun calendar(start: String, end: String, filter: String, zone: String): List<CalendarDay> =
        get<CalendarPage>("/calendar?start=$start&end=$end&filter=${enc(filter)}&timezone=${enc(zone)}").events

    override suspend fun searchCapabilities(): SearchCapabilities =
        runCatching { get<SearchCapabilities>("/catalog/search/capabilities") }.getOrDefault(SearchCapabilities())

    override suspend fun searchBoxSets(q: String, limit: Int): List<BoxSet> =
        get<BoxSetPage>("/catalog/box-sets?q=${enc(q)}&limit=$limit").items

    override suspend fun boxSetById(id: String, libraryId: String?): BoxSet? =
        runCatching { get<BoxSet>("/catalog/box-sets/${enc(id)}?" + (libraryId?.let { "library_id=${enc(it)}&" } ?: "") + imageParams) }
            .getOrElse { if (it is SiloException && it.status == 404) null else throw it }

    override suspend fun searchPeople(q: String, limit: Int): List<Person> =
        get<PeoplePage>("/catalog/people?q=${enc(q)}&limit=$limit").items

    override suspend fun itemCollections(id: String): ItemCollections =
        get("/catalog/items/${enc(id)}/collections?$imageParams")

    override suspend fun ownCollectionsFor(itemId: String): List<PersonalCollection> {
        if (!collectionCapabilities().containsItem) return emptyList()
        return get<PersonalCollectionPage>("/collections?contains_item=${enc(itemId)}").items.filter { it.contains != null }
    }

    override suspend fun setInCollection(collection: PersonalCollection, itemId: String, on: Boolean) {
        val path = "/collections/${enc(collection.id)}/items/${enc(itemId)}"
        if (on) callRaw("PUT", path, """{"position":${collection.itemCount}}""").close() else callRaw("DELETE", path, null).close()
    }

    override suspend fun createCollection(name: String): PersonalCollection =
        post("/collections", SiloJson.encodeToString(CollectionBody.serializer(), CollectionBody(name)))

    override suspend fun subtitleSyncOn(): Boolean = runCatching {
        get<FeatureState>("/subtitles/sync/status").let { it.allowed && it.state == "available" }
    }.getOrDefault(false)

    override suspend fun subtitleSync(fileId: String, key: String): SubtitleSyncState {
        val res = callRaw("GET", "/subtitles/${enc(fileId)}/sync/${enc(key)}", null)
        val etag = res.header("ETag")
        val text = withContext(Dispatchers.IO) { res.use { it.string() } }
        return SiloJson.decodeFromString(SubtitleSyncState.serializer(), text).copy(etag = etag)
    }

    override suspend fun startSubtitleSync(fileId: String, key: String): SubtitleSyncState =
        post<SubtitleSyncEnvelope>("/subtitles/${enc(fileId)}/sync/${enc(key)}", "").subtitle

    override suspend fun setSubtitleTiming(fileId: String, key: String, offsetMs: Int, scale: Double, etag: String?): SubtitleSyncState {
        val body = """{"offset_ms":$offsetMs,"scale":$scale}"""
        val res = callRaw("PUT", "/subtitles/${enc(fileId)}/sync/${enc(key)}/timing", body, headers = mapOf("If-Match" to (etag ?: "*")))
        val text = withContext(Dispatchers.IO) { res.use { it.string() } }
        return SiloJson.decodeFromString(SubtitleSyncEnvelope.serializer(), text).subtitle
    }

    override suspend fun isColdProfile(): Boolean = runCatching { watchTonight(1).isCold }.getOrDefault(false)

    override suspend fun tasteSeedItems(limit: Int): List<Item> = get<ItemPage>("/recommendations/taste-seed/items?limit=$limit&$imageParams").items

    override suspend fun tasteSeedPage(cursor: String?, limit: Int): ItemPage =
        get<ItemPage>("/recommendations/taste-seed/items?limit=${limit.coerceIn(1, 60)}${cursor?.let { "&cursor=${enc(it)}" }.orEmpty()}&$imageParams")

    override suspend fun tasteProfile(): TasteProfile? = runCatching { get<TasteProfile>("/recommendations/taste-profile") }.getOrNull()

    // One inaccessible id refuses the whole batch with 404.
    override suspend fun seedTaste(ids: List<String>): Int {
        val body = kotlinx.serialization.json.buildJsonObject {
            put("item_ids", kotlinx.serialization.json.JsonArray(ids.take(200).map { kotlinx.serialization.json.JsonPrimitive(it) }))
        }
        return post<SeedResult>("/recommendations/taste-seed", body.toString()).added
    }

    override suspend fun canMuteSeries(): Boolean = runCatching {
        get<NotificationCapability>("/notifications/capabilities").let { it.allowed && it.series.mute }
    }.getOrDefault(false)

    override suspend fun muteSeries(seriesId: String, mute: Boolean) {
        callRaw(if (mute) "PUT" else "DELETE", "/notifications/series/${enc(seriesId)}/mute", null).close()
    }

    // ---------- per-series track picks ----------

    override suspend fun saveAudioPref(seriesId: String, index: Int, track: AudioTrack?) {
        val body = buildJsonObject {
            put("audio_track_index", JsonPrimitive(index))
            track?.language?.takeIf { it.isNotBlank() && it != "und" }?.let { put("audio_language", JsonPrimitive(it)) }
            if (track != null) put("track_signature", buildJsonObject {
                track.language?.takeIf { it.isNotBlank() }?.let { put("language", JsonPrimitive(it)) }
                track.title?.takeIf { it.isNotBlank() }?.let { put("title", JsonPrimitive(it)) }
                track.codec?.let { put("codec", JsonPrimitive(it)) }
                track.layout?.let { put("layout", JsonPrimitive(it)) }
                track.channels?.let { put("channels", JsonPrimitive(it)) }
            })
        }
        callRaw("PUT", "/audio-prefs/${enc(seriesId)}", body.toString()).close()
    }

    override suspend fun notInterestedOn(): Boolean = runCatching { get<SimpleCapability>("/capabilities/not-interested").on }.getOrDefault(false)

    override suspend fun notInterestedTitles(cursor: String?, limit: Int): ItemPage =
        get("/not-interested?limit=$limit" + (cursor?.let { "&cursor=${enc(it)}" } ?: "") + "&$imageParams")

    override suspend fun allowancesOn(): Boolean = runCatching { get<SimpleCapability>("/capabilities/title-allowances").on }.getOrDefault(false)

    override suspend fun titleAllowances(id: String): List<TitleAllowance> =
        get<TitleAllowancePage>("/catalog/items/${enc(id)}/title-allowances").items

    override suspend fun setTitleAllowed(profileId: String, id: String, allowed: Boolean) {
        callRaw(if (allowed) "PUT" else "DELETE", "/profiles/${enc(profileId)}/allowed-titles/${enc(id)}", null).close()
    }

    override suspend fun notificationPrefs(): NotificationPrefs? = runCatching { get<NotificationPrefs>("/notifications/preferences") }.getOrNull()

    override suspend fun setNotificationPrefs(enabled: Boolean?, nextUp: Boolean?): NotificationPrefs? {
        val body = buildJsonObject {
            enabled?.let { put("enabled", JsonPrimitive(it)) }
            nextUp?.let { put("notify_next_up", JsonPrimitive(it)) }
        }
        return call("PUT", "/notifications/preferences", body.toString(), NotificationPrefs.serializer())
    }

    // ---- 0.21: Silo's Settings pages ----
    override suspend fun clearDeviceSetting(key: String) {
        try {
            callRaw("DELETE", "/settings/values/${enc(key)}?scope=profile_device&device_id=${enc(store.deviceId)}", null).close()
        } catch (e: SiloException) { if (e.status != 404) throw e }
    }

    override suspend fun devices(): List<SiloDevice> = get<SiloDeviceList>("/devices?scope=profile&limit=200").items
        .sortedWith(compareByDescending<SiloDevice> { it.current }.thenByDescending { it.lastSeenAt })

    override suspend fun renameDevice(id: String, name: String?): SiloDevice? =
        call("PATCH", "/devices/${enc(id)}", buildJsonObject { put("custom_name", name?.trim()?.takeIf { it.isNotEmpty() }?.let { JsonPrimitive(it) } ?: kotlinx.serialization.json.JsonNull) }.toString(), SiloDevice.serializer())

    override suspend fun resetDeviceSettings(id: String) { callRaw("DELETE", "/devices/${enc(id)}/settings", null).close() }
    override suspend fun removeDevice(id: String) { callRaw("DELETE", "/devices/${enc(id)}", null).close() }

    override suspend fun sessionsCapability(): SiloCapability = runCatching { get<SiloCapability>("/auth/sessions/capabilities") }.getOrDefault(SiloCapability())
    override suspend fun loginSessions(): List<LoginSession> = get<LoginSessionList>("/auth/sessions?limit=50").items
        .sortedWith(compareByDescending<LoginSession> { it.current }.thenByDescending { it.lastSeenAt ?: it.createdAt })
    override suspend fun endLoginSession(id: String) { callRaw("DELETE", "/auth/sessions/${enc(id)}", null).close() }

    override suspend fun watchProviders(): List<WatchProvider> = get<WatchProviderList>("/watch-providers").items
    override suspend fun providerConnection(key: String): ProviderConnection? = try {
        get<ProviderConnection>("/watch-providers/${enc(key)}/connection")
    } catch (e: SiloException) { if (e.status == 404) null else throw e }
    override suspend fun startProviderAuth(key: String): ProviderDeviceAuth = post("/watch-providers/${enc(key)}/auth/device-code", "")
    override suspend fun pollProviderAuth(key: String, authId: String): ProviderAuthState = try {
        ProviderAuthState.Connected(post("/watch-providers/${enc(key)}/auth/poll", buildJsonObject { put("auth_session_id", JsonPrimitive(authId)) }.toString()))
    } catch (e: SiloException) {
        when (e.status) { 409 -> ProviderAuthState.Waiting; 410 -> ProviderAuthState.Expired; 403 -> ProviderAuthState.Declined; else -> throw e }
    }
    override suspend fun syncProvider(key: String): Int = try {
        callRaw("POST", "/watch-providers/${enc(key)}/sync", null).close(); 0
    } catch (e: SiloException) { if (e.status == 429) 60 else throw e }
    override suspend fun disconnectProvider(key: String) { callRaw("DELETE", "/watch-providers/${enc(key)}/connection", null).close() }

    override suspend fun emailPrefs(): EmailPrefs? = runCatching { get<EmailPrefs>("/notifications/email-preferences") }.getOrNull()
    override suspend fun setEmailMode(mode: String): EmailPrefs? =
        call("PUT", "/notifications/email-preferences", buildJsonObject { put("mode", JsonPrimitive(mode)) }.toString(), EmailPrefs.serializer())

    override suspend fun connectInfo(): ConnectInfo? = runCatching { get<ConnectInfo>("/compat/connect-info") }.getOrNull()
    override suspend fun identities(): List<AccountIdentity> = runCatching { get<AccountIdentityList>("/account/identities").items }.getOrDefault(emptyList())
    override suspend fun profileExportCapability(): SiloCapability = runCatching { get<SiloCapability>("/capabilities/profile-export") }.getOrDefault(SiloCapability())
    override suspend fun passwordCapability(): SiloCapability = runCatching { get<SiloCapability>("/account/password/capability") }.getOrDefault(SiloCapability())
    override suspend fun historyImportCapability(): SiloCapability = runCatching { get<SiloCapability>("/history-imports/capability") }.getOrDefault(SiloCapability())
    override suspend fun historyImports(): List<HistoryImportRun> = runCatching { get<HistoryImportRunList>("/history-imports/runs?limit=20").items }.getOrDefault(emptyList())
    override suspend fun webhookConnections(): List<WebhookConnection>? = try {
        get<WebhookConnectionList>("/webhook-sync/connections").items
    } catch (e: SiloException) { if (e.status == 403 || e.status == 404 || e.status == 501) null else throw e }
    override suspend fun playbackConnection(): PlaybackConnectionInfo? = runCatching { get<PlaybackConnectionInfo>("/playback/connection") }.getOrNull()
    override suspend fun resetLearnedLimit() {
        try { callRaw("DELETE", "/playback/connection/learned-limit", null).close() } catch (e: SiloException) { if (e.status != 404) throw e }
    }
    override suspend fun allLibraries(): List<UserLibrary> = get<UserLibraryList>("/user/libraries?include_hidden=true").items.sortedBy { it.sortOrder }

    override suspend fun issueStatus(): IssueStatus? = runCatching { get<IssueStatus>("/issues/status") }.getOrNull()?.takeIf { it.on }

    override suspend fun reportIssue(issue: NewIssue): IssueReport =
        post("/issues", SiloJson.encodeToString(NewIssue.serializer(), issue))

    override suspend fun issueReports(): List<IssueReport> = get<IssueReportPage>("/issues?limit=100").items

    override suspend fun issueReport(id: String): IssueReport = get("/issues/${enc(id)}")

    override suspend fun issueAction(id: String, action: String): IssueReport? = when (action) {
        "withdraw" -> { callRaw("DELETE", "/issues/${enc(id)}", null).close(); null }
        "resolve", "reopen" -> post("/issues/${enc(id)}/$action", "{}")
        else -> throw IllegalArgumentException(action)
    }

    override suspend fun saveSubtitlePref(seriesId: String, track: SubtitleTrack?) {
        val body = buildJsonObject {
            put("subtitle_track_index", JsonPrimitive(track?.combinedIndex ?: -1))
            put("subtitle_mode", JsonPrimitive(if (track == null) "off" else "always"))
            track?.language?.takeIf { it.isNotBlank() && it != "und" }?.let { put("subtitle_language", JsonPrimitive(it)) }
            if (track != null) put("track_signature", buildJsonObject {
                put("source", JsonPrimitive(if (track.delivery == "embedded") "embedded" else "external"))
                track.language?.takeIf { it.isNotBlank() }?.let { put("language", JsonPrimitive(it)) }
                track.codec?.let { put("codec", JsonPrimitive(it)) }
                track.label?.takeIf { it.isNotBlank() }?.let { put("label", JsonPrimitive(it)) }
                put("forced", JsonPrimitive(track.forced))
                put("hearing_impaired", JsonPrimitive(track.hearingImpaired))
            })
        }
        callRaw("PUT", "/subtitle-prefs/${enc(seriesId)}", body.toString()).close()
    }

    // ---------- connection speed, Home row gallery, watchlist titles ----------

    override suspend fun speedTestOn(): Boolean = runCatching { "bandwidth_probe_v1" in capabilities().features }.getOrDefault(false)

    /**
     * Times a download of random bytes on the path Silo's media takes, from the first byte,
     * and stops after [maxMs]. Random bytes keep a compressing proxy from flattering the result.
     */
    override suspend fun measureSpeed(size: Int, maxMs: Long): SpeedResult = withContext(Dispatchers.IO) {
        val res = callRaw("GET", "/playback/bandwidth-probe?size=$size&media_path=true", null)
        if (res.code == 429) { res.close(); throw SiloException(429, "Silo is busy testing other screens. Try again in a minute.") }
        if (!res.isSuccessful) { val c = res.code; res.close(); throw SiloException(c, "Silo couldn't run the speed test.") }
        val receipt = res.header("Silo-Connection-Receipt")
        res.use { r ->
            timed(r, maxMs, receipt) ?: throw SiloException(0, "Silo sent nothing to measure.")
        }
    }

    /** Reads [r] for [maxMs] from its first byte on. Null when nothing came. */
    private fun timed(r: SiloResponse, maxMs: Long, receipt: String? = null): SpeedResult? {
        val buf = ByteArray(64 * 1024)
        val first = r.read(buf)
        if (first < 0) return null
        val t0 = nanoTime()
        var total = 0L
        var finished = false
        while (true) {
            val n = r.read(buf)
            if (n < 0) { finished = true; break }
            total += n
            if ((nanoTime() - t0) / 1_000_000 >= maxMs) break
        }
        val ms = ((nanoTime() - t0) / 1_000_000).coerceIn(1, 60_000)
        // A payload that finished in under a second only proves the link is at least this fast.
        return speedResult(total, ms, receipt, lowerBound = finished && ms < 1000)
    }

    /**
     * The same test over [lines] connections at once, on [over], which must keep them apart. Null when the server refuses
     * one of them: Silo runs two at a time for an account. Beside [measureSpeed] it tells a slow line from a slow connection.
     */
    suspend fun measureTogether(over: SiloTransport, lines: Int = 2, size: Int = 200_000_000, maxMs: Long = 4_000): Int? = withContext(Dispatchers.IO) {
        val rates = kotlinx.coroutines.coroutineScope {
            (1..lines).map {
                async {
                    val res = over.send(signed("GET", "/playback/bandwidth-probe?size=$size&media_path=true", null, null, true, emptyMap(), null))
                    if (!res.isSuccessful) { res.close(); return@async null }
                    res.use { r -> timed(r, maxMs)?.kbps }
                }
            }.awaitAll()
        }
        if (rates.any { it == null }) null else rates.sumOf { it ?: 0 }
    }

    override suspend fun reportSpeed(result: SpeedResult, transport: String, manual: Boolean) {
        val body = buildJsonObject {
            put("kbps", JsonPrimitive(result.kbps))
            put("bytes", JsonPrimitive(result.bytes))
            put("duration_ms", JsonPrimitive(result.ms))
            put("transport", JsonPrimitive(transport))
            if (result.lowerBound) put("lower_bound", JsonPrimitive(true))
            if (manual) put("manual", JsonPrimitive(true))
            result.receipt?.let { put("connection_receipt", JsonPrimitive(it)) }
        }
        callRaw("POST", "/playback/bandwidth-probe/results", body.toString()).close()
    }

    override suspend fun rowRecipes(): List<RowRecipe> = get<RecipeGallery>("/sections/recipes").categories.flatMap { c ->
        c.recipes.filter { !it.adminOnly }.flatMap { r ->
            r.presets.map { p -> RowRecipe(r.type, c.category, p.key, p.displayName.ifBlank { r.type.replace('_', ' ').replaceFirstChar(Char::uppercase) }, p.descriptionShort, p.defaultParams) }
        }
    }

    override suspend fun addHomeRow(recipe: RowRecipe, position: Int): String {
        val id = randomId()
        val o = SectionOverride(id = id, position = position, isUserAdded = true, userSectionType = recipe.type, userConfig = recipe.params ?: JsonObject(emptyMap()), userTitle = recipe.name)
        // Naming only the new row keeps every other saved row as it is.
        callRaw("PUT", "/profile/sections?scope=home",
            SiloJson.encodeToString(SectionOverrideBody.serializer(), SectionOverrideBody(listOf(o), listOf(id)))).close()
        return id
    }

    override suspend fun removeHomeRow(id: String) {
        // Listing a profile-built row and sending no override for it deletes it. Every other row stays.
        callRaw("PUT", "/profile/sections?scope=home",
            SiloJson.encodeToString(SectionOverrideBody.serializer(), SectionOverrideBody(emptyList(), listOf(id)))).close()
    }

    override suspend fun watchlistTitlesOn(): Boolean = runCatching { get<RequestCapability>("/requests/status").watchlistTitles }.getOrDefault(false)

    override suspend fun watchlistTitles(): List<WatchlistTitle> = get<WatchlistTitlePage>("/watchlist/titles?limit=100").items

    override suspend fun setWatchlistTitle(mediaType: String, tmdbId: Long, on: Boolean) {
        callRaw(if (on) "PUT" else "DELETE", "/watchlist/titles/${enc(mediaType)}/$tmdbId", null).close()
    }

    // ---------- requests, home rows, theme songs, subtitles ----------

    override suspend fun requestStatus(): FeatureState = runCatching { get<FeatureState>("/requests/status") }.getOrDefault(FeatureState())

    override suspend fun searchRequests(text: String): List<RequestMedia> =
        get<RequestSearch>("/requests/search?q=${enc(text)}&media_type=all").results

    override suspend fun createRequest(media: RequestMedia, seasons: List<Int>?): MediaRequest = post("/requests", SiloJson.encodeToString(NewRequest.serializer(),
        NewRequest(media.tmdbId, media.mediaType, media.title.ifBlank { "Untitled" }, media.year, media.overview, media.posterPath, media.backdropPath,
            seasons?.takeIf { media.mediaType == "series" && it.isNotEmpty() }?.sorted())))

    override suspend fun requestDiscover(): List<DiscoverRow> =
        runCatching { get<DiscoverRowPage>("/requests/discover").items }.getOrDefault(emptyList())

    override suspend fun requestDetail(mediaType: String, tmdbId: Long): RequestDetail? =
        runCatching { get<RequestDetail>("/requests/detail/${enc(mediaType)}/$tmdbId") }.getOrNull()

    override suspend fun followRequest(mediaType: String, tmdbId: Long, on: Boolean): RequestState =
        call(if (on) "PUT" else "DELETE", "/requests/follows/${enc(mediaType)}/$tmdbId", if (on) "{}" else null, RequestState.serializer())

    override suspend fun myRequests(): List<MediaRequest> = get<MediaRequestPage>("/requests/mine?limit=50").items

    override suspend fun cancelRequest(id: String) { callRaw("POST", "/requests/${enc(id)}/cancel", "{}").close() }

    override suspend fun homeRowSettings(): List<SectionSetting> =
        get<SectionSettingList>("/profile/sections/settings?scope=home").items.sortedBy { it.position ?: Int.MAX_VALUE }

    override suspend fun saveHomeRows(rows: List<SectionSetting>) {
        // Reuse the ids of saved overrides so Silo replaces them rather than stacking new ones.
        val saved = runCatching { get<SectionOverrideList>("/profile/sections?scope=home").items }.getOrDefault(emptyList())
            .filter { it.sectionId != null }.associateBy { it.sectionId!! }
        val overrides = rows.mapIndexed { i, r ->
            if (r.isCustom) SectionOverride(id = r.id, position = i, hidden = r.hidden, featured = r.featured, itemLimit = r.itemLimit,
                isUserAdded = true, userSectionType = r.sectionType, userConfig = r.config, userTitle = r.title)
            else SectionOverride(id = saved[r.id]?.id ?: randomId(), sectionId = r.id, position = i, hidden = r.hidden)
        }
        callRaw("PUT", "/profile/sections?scope=home",
            SiloJson.encodeToString(SectionOverrideBody.serializer(), SectionOverrideBody(overrides, rows.map { it.id }))).close()
    }

    override suspend fun resetHomeRows() { callRaw("DELETE", "/profile/sections?scope=home", null).close() }

    override suspend fun themeSongsOn(): Boolean = runCatching { get<FeatureState>("/catalog/themes/capabilities").usable }.getOrDefault(false)

    override suspend fun themeSong(item: Item): String? {
        val song = item.themes?.items?.firstOrNull() ?: return null
        val owner = item.themes.ownerId ?: item.id
        val body = """{"accepted_formats":[{"container":"mp3","audio_codec":"mp3"},{"container":"m4a","audio_codec":"aac"},{"container":"ogg","audio_codec":"vorbis"},{"container":"flac","audio_codec":"flac"}]}"""
        val grant = runCatching { post<ThemeGrant>("/catalog/items/${enc(owner)}/themes/${enc(song.id)}/playback", body) }.getOrNull() ?: return null
        return absolute(grant.url)
    }

    override suspend fun subtitleProvidersOn(): Boolean = runCatching { get<FeatureState>("/subtitles/providers/status").usable }.getOrDefault(false)

    override suspend fun searchSubtitles(fileId: String, languages: List<String>): SubtitleSearch =
        post("/subtitles/search", SiloJson.encodeToString(SubtitleSearchBody.serializer(), SubtitleSearchBody(fileId, languages)))

    override suspend fun downloadSubtitle(fileId: String, result: SubtitleResult) {
        callRaw("POST", "/subtitles/download", SiloJson.encodeToString(SubtitleDownloadBody.serializer(),
            SubtitleDownloadBody(fileId, result.provider, result.id, result.language, result.releaseName, result.score, result.hearingImpaired))).close()
    }

    override suspend fun subtitleStyle(): SubtitleStyle = runCatching {
        SiloJson.decodeFromString(SubtitleStyle.serializer(), get<SubtitleAppearanceSetting>("/settings/subtitle-appearance/effective").effectiveValue)
    }.getOrDefault(SubtitleStyle())

    override suspend fun saveSubtitleStyle(style: SubtitleStyle) {
        val value = SiloJson.encodeToString(SubtitleStyle.serializer(), style)
        callRaw("PUT", "/settings/device/subtitle-appearance", SiloJson.encodeToString(SubtitleAppearanceBody.serializer(), SubtitleAppearanceBody(value))).close()
    }

    /** A server path such as /api/v2/... made absolute, with the account token for players that send no headers. */
    private fun absolute(path: String): String {
        if (path.startsWith("http")) return path
        val base = store.server.orEmpty()
        return base + (if (path.startsWith("/")) path else "/$path")
    }

    private suspend fun toggle(path: String, on: Boolean, onMethod: String) {
        callRaw(if (on) onMethod else "DELETE", path, null).close()
    }

    override fun imageUrl(path: String?): String? {
        if (path.isNullOrBlank()) return null
        if (path.startsWith("http://") || path.startsWith("https://") || path.startsWith("demo:")) return path
        val base = store.server ?: return null
        return base + (if (path.startsWith("/")) path else "/$path")
    }

    // ---------- playback ----------

    override suspend fun capabilities(): PlaybackCapabilities = get("/playback/capabilities")

    override suspend fun start(request: StartRequest): PlaybackDecision =
        post("/playback/start", SiloJson.encodeToString(StartRequest.serializer(), request))

    override suspend fun progress(sessionId: String, report: ProgressReport) {
        callRaw("POST", "/playback/${enc(sessionId)}/progress", SiloJson.encodeToString(ProgressReport.serializer(), report)).close()
    }

    override suspend fun stop(sessionId: String, report: StopReport) {
        callRaw("DELETE", "/playback/${enc(sessionId)}", SiloJson.encodeToString(StopReport.serializer(), report)).close()
    }

    override suspend fun replan(sessionId: String, request: ReplanRequest): PlaybackDecision =
        post("/playback/${enc(sessionId)}/replan", SiloJson.encodeToString(ReplanRequest.serializer(), request))

    override suspend fun routeEvent(event: RouteEvent) {
        runCatching { callRaw("POST", "/playback/route-events", SiloJson.encodeToString(RouteEvent.serializer(), event), retry = false).close() }
    }

    override fun streamUrl(path: String): String {
        if (path.startsWith("http://") || path.startsWith("https://")) return path
        val p = path.replace(Regex("^(?:/api/v1)?/(stream/|playback/transcode/)"), "/api/v2/$1")
        val base = store.server.orEmpty()
        // No token in the URL: the app's HTTP client signs requests to this server with an
        // Authorization header, which never lands in server logs or proxies.
        return base + if (p.startsWith("/api/v")) p else "/api/v2$p"
    }

    // ---------- downloads ----------

    override suspend fun downloadCapability(): DownloadCapability = get("/capabilities/downloads")

    override suspend fun createDownload(acting: Acting, request: DownloadRequest, cursor: String?): DownloadPage =
        call("POST", "/downloads" + (cursor?.let { "?cursor=${enc(it)}" } ?: ""), SiloJson.encodeToString(DownloadRequest.serializer(), request), serializer(), acting = acting)

    override suspend fun downloads(acting: Acting): List<DownloadEntry> {
        val out = mutableListOf<DownloadEntry>()
        var cursor: String? = null
        do {
            val p: DownloadPage = call("GET", "/downloads?limit=100" + (cursor?.let { "&cursor=${enc(it)}" } ?: ""), null, serializer(), acting = acting)
            out += p.items
            cursor = p.page?.nextCursor?.takeIf { p.page.hasMore }
        } while (cursor != null)
        return out
    }

    override suspend fun downloadManifest(acting: Acting, id: String): OfflineManifest =
        call("GET", "/downloads/${enc(id)}/manifest", null, serializer(), acting = acting)

    override suspend fun removeDownload(acting: Acting, id: String) {
        try { callRaw("DELETE", "/downloads/${enc(id)}", null, acting = acting).close() } catch (e: SiloException) { if (e.status != 404) throw e }
    }

    override suspend fun prepareDownload(acting: Acting, id: String): DownloadEntry =
        call("POST", "/downloads/${enc(id)}/prepare", null, serializer(), acting = acting)

    override suspend fun reportDownload(acting: Acting, id: String, event: StatusEvent) {
        callRaw("PATCH", "/downloads/${enc(id)}", SiloJson.encodeToString(StatusEvent.serializer(), event), acting = acting).close()
    }

    override suspend fun openDownload(acting: Acting, id: String, from: Long, tag: String?): SiloResponse =
        callRaw("GET", "/downloads/${enc(id)}/file", null, acting = acting, headers = range(from, null, tag))

    // The range goes along from byte 0 too: OkHttp then leaves the bytes as they are and the answer names the whole size.
    private fun range(from: Long, until: Long?, tag: String?) = buildMap {
        put("Accept", "*/*")
        put("Range", "bytes=$from-" + (until?.let { (it - 1).toString() } ?: ""))
        if (from > 0 && tag != null) put("If-Range", tag)
    }

    override fun downloadRequest(acting: Acting, id: String, from: Long, until: Long?, tag: String?): SiloRequest =
        signed("GET", "/downloads/${enc(id)}/file", null, acting = acting, headers = range(from, until, tag))

    override fun refusal(code: Int, body: String): SiloException {
        val problem = runCatching { SiloJson.decodeFromString(Problem.serializer(), body) }.getOrNull()
        return SiloException(code, problem?.detail ?: problem?.title ?: "The server answered $code.", problem?.type)
    }

    override suspend fun openAsset(acting: Acting, path: String): SiloResponse =
        callRaw("GET", path.substringAfter("/api/v2"), null, acting = acting, headers = mapOf("Accept" to "*/*"))

    override suspend fun syncProgress(acting: Acting, events: List<ProgressEvent>): List<ProgressResult> =
        call<ProgressAnswer>("POST", "/sync/progress", SiloJson.encodeToString(ProgressBatch.serializer(), ProgressBatch(events)), serializer(), acting = acting).items

    // ---------- transport ----------

    private suspend inline fun <reified T> get(path: String): T = call("GET", path, null, serializer())
    private suspend inline fun <reified T> post(path: String, body: String): T = call("POST", path, body, serializer())

    private suspend fun <T> call(
        method: String, path: String, body: String?, de: KSerializer<T>,
        server: String? = null, auth: Boolean = true, acting: Acting? = null, headers: Map<String, String> = emptyMap(),
    ): T = withContext(Dispatchers.IO) {
        // Reading the body touches the socket and decoding can take a while for big
        // libraries: both stay off the UI thread whoever calls.
        val res = callRaw(method, path, body, server = server, auth = auth, headers = headers, acting = acting)
        val text = try { res.use { it.string() } } catch (e: IOException) {
            throw SiloException(res.code, SiloException.plain(path), SiloException.CUT_SHORT)
        }
        try {
            SiloJson.decodeFromString(de, text)
        } catch (e: Exception) {
            // Named, so a photo of the screen says which answer and where in it. None of the answer's own text is kept.
            throw SiloException(res.code, SiloException.plain(path) + (SiloException.where(e)?.let { ", at $it" } ?: ""), SiloException.UNREADABLE)
        }
    }

    /** One request to Silo, with who asks and for whom. */
    private fun signed(
        method: String, path: String, body: String?, server: String? = null, auth: Boolean = true,
        headers: Map<String, String> = emptyMap(), acting: Acting? = null,
    ): SiloRequest {
        val base = server ?: store.server ?: throw SiloException(0, "No server is set.")
        val url = "$base/api/v2$path"
        val (scheme, host) = schemeAndHost(url) ?: throw SiloException(0, "The server address is not valid.")
        requireSafeTransport(scheme, host)
        val h = mutableListOf(
            "Accept" to "application/json",
            "X-Silo-Device-Id" to store.deviceId,
            "X-Silo-Device-Name" to info.deviceName,
            "X-Silo-Device-Platform" to info.platform,
            "X-Silo-Client" to info.clientName,
            "X-Silo-Client-Version" to info.version,
            "X-Silo-Client-Family" to "tv",
        )
        headers.forEach { (k, v) -> h.removeAll { it.first.equals(k, ignoreCase = true) }; h += k to v }
        if (auth) {
            store.accessToken?.let { h += "Authorization" to "Bearer $it" }
            // A download acts for the profile it belongs to, whoever holds the phone now.
            val mine = acting == null || acting.profileId == store.profile?.id
            (if (mine) store.profile?.id else acting?.profileId)?.let { h += "X-Profile-Id" to it }
            (if (mine) store.profileToken else acting?.token)?.let { h += "X-Profile-Token" to it }
        }
        val rb = body?.encodeToByteArray() ?: if (method == "POST" || method == "PUT") ByteArray(0) else null
        return SiloRequest(method, url, h, rb, if (body != null) jsonType else null)
    }

    /** Sends one request; on 401 refreshes the tokens once and repeats it. Returns a successful response. */
    private suspend fun callRaw(
        method: String, path: String, body: String?,
        server: String? = null, auth: Boolean = true, retry: Boolean = true,
        headers: Map<String, String> = emptyMap(), acting: Acting? = null,
    ): SiloResponse {
        val sentToken = store.accessToken
        // Whatever this app changes may change where a title goes on: what was read before it no longer counts.
        if (method != "GET") ahead.drop()
        val req = signed(method, path, body, server, auth, headers, acting)
        val res = try { send(req) } catch (e: IOException) {
            throw SiloException(0, "Cannot reach your Silo server. Check it is running and on the same network.")
        } finally { if (method != "GET") ahead.drop() } // again: a read made while the change was on its way may tell the old state
        if (res.code == 401 && auth && retry && store.refreshToken != null) {
            res.close()
            when (refresh(sentToken)) {
                Refresh.Done -> return callRaw(method, path, body, server, auth, retry = false, headers = headers, acting = acting)
                // Only the server saying no to the refresh token ends the session. A network
                // drop or a 5xx while refreshing keeps it: the next call tries again.
                Refresh.Unreachable -> throw SiloException(0, "Can't reach your Silo server right now. Check it is running, then try again.")
                Refresh.Rejected -> {
                    store.accessToken = null; store.refreshToken = null
                    onSignedOut?.invoke()
                    throw SiloException(401, "Your sign-in has ended. Sign in again.")
                }
            }
        }
        if (!res.isSuccessful) {
            val text = withContext(Dispatchers.IO) { res.use { it.string() } }
            val no = refusal(res.code, text)
            if (res.code == 403 && no.problemType?.contains("profile") == true && (acting == null || acting.profileId == store.profile?.id)) store.profileToken = null
            throw no
        }
        return res
    }

    /**
     * A question lost on its way out is asked once more: phones drop single connections all the time.
     * Not a call that changes something, which may have arrived, nor after a long wait for a server that is off.
     */
    private suspend fun send(req: SiloRequest): SiloResponse {
        val start = TimeSource.Monotonic.markNow()
        return try { transport.send(req) } catch (e: IOException) {
            if (req.method != "GET" || start.elapsedNow() > 2.seconds) throw e
            delay(400)
            transport.send(req)
        }
    }

    private enum class Refresh { Done, Rejected, Unreachable }

    /** One refresh at a time; a caller whose token already changed skips the network. */
    private suspend fun refresh(staleToken: String?): Refresh = refreshLock.withLock {
        if (store.accessToken != null && store.accessToken != staleToken) return@withLock Refresh.Done
        val rt = store.refreshToken ?: return@withLock Refresh.Rejected
        val base = store.server ?: return@withLock Refresh.Rejected
        val req = SiloRequest("POST", "$base/api/v2/auth/refresh", listOf("Accept" to "application/json"),
            SiloJson.encodeToString(RefreshBody.serializer(), RefreshBody(rt)).encodeToByteArray(), jsonType)
        val res = try { transport.send(req) } catch (e: IOException) { return@withLock Refresh.Unreachable }
        withContext(Dispatchers.IO) {
            res.use {
                // Silo answers 401 when the refresh token is revoked, expired or reused.
                if (it.code == 401 || it.code == 403) return@withContext Refresh.Rejected
                if (!it.isSuccessful) return@withContext Refresh.Unreachable
                val pair = runCatching { SiloJson.decodeFromString(TokenPair.serializer(), it.string()) }.getOrNull()
                    ?: return@withContext Refresh.Unreachable
                store.accessToken = pair.accessToken
                store.refreshToken = pair.refreshToken
                Refresh.Done
            }
        }
    }

    /**
     * Refuses plain HTTP to an address outside the home network: passwords and sign-in
     * tokens would cross the internet readable by anyone on the path.
     */
    private fun requireSafeTransport(scheme: String, host: String) {
        if (scheme != "https" && !isPrivateHost(host)) throw SiloException(
            0, "This server address uses plain http outside your home network. Use its https address so your sign-in stays private.", INSECURE,
        )
    }

    private fun enc(s: String) = urlEncode(s)
}

@kotlinx.serialization.Serializable
private data class ProgressBatch(val items: List<ProgressEvent>)

@kotlinx.serialization.Serializable
private data class PlaceBatch(val items: List<PlaceWrite>)

@kotlinx.serialization.Serializable
private data class PlaceWrite(
    @kotlinx.serialization.SerialName("media_item_id") val id: String,
    @kotlinx.serialization.SerialName("position_ms") val positionMs: Long,
    @kotlinx.serialization.SerialName("duration_ms") val durationMs: Long,
    @kotlinx.serialization.SerialName("force_overwrite") val force: Boolean = true,
)

@kotlinx.serialization.Serializable
private data class ProgressAnswer(val items: List<ProgressResult> = emptyList())

@kotlinx.serialization.Serializable
private data class LoginBody(val username: String, val password: String)

@kotlinx.serialization.Serializable
private data class RefreshBody(@kotlinx.serialization.SerialName("refresh_token") val refreshToken: String)

@kotlinx.serialization.Serializable
private data class CollectionBody(val name: String)

@kotlinx.serialization.Serializable
private data class PinBody(val pin: String)

@kotlinx.serialization.Serializable
private data class DeviceStartBody(
    @kotlinx.serialization.SerialName("device_name") val deviceName: String,
    @kotlinx.serialization.SerialName("device_platform") val devicePlatform: String,
)

@kotlinx.serialization.Serializable
private data class DevicePollBody(@kotlinx.serialization.SerialName("device_code") val deviceCode: String)
