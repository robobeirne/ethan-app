package app.aurora.silo.offline

import app.aurora.silo.DeviceProfile
import app.aurora.silo.Item
import app.aurora.silo.PlaybackPlan
import app.aurora.silo.SessionStore
import app.aurora.silo.SiloException
import app.aurora.silo.SiloJson
import app.aurora.silo.SiloResponse
import app.aurora.silo.StartedPlayback
import app.aurora.silo.Stream
import app.aurora.silo.UserData
import app.aurora.silo.Version
import app.aurora.silo.nowMillis
import app.aurora.silo.randomId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readString
import kotlinx.io.writeString
import kotlin.time.Instant

enum class Net { None, Metered, Free }

/** What downloads need from the phone around them. */
interface OfflineHost {
    /** Runs [OfflineLibrary.work] in a way that goes on with the app out of sight. Called with the app in view. */
    fun start()
    fun net(): Net
    /** Free bytes where the files live. */
    fun freeBytes(): Long
    /** All the bytes there are where the files live, taken and free. 0 where the device does not say. */
    fun wholeBytes(): Long = 0
    fun device(): DeviceProfile
    /** True when the player opens the file at [path]. */
    suspend fun opens(path: String): Boolean
    /** The system that moves the files here, or null where the app moves them itself. */
    val carrier: Carrier? get() = null
}

/** How a run of [OfflineLibrary.work] ended. */
enum class Outcome {
    /** Nothing left to fetch. */
    Finished,
    /** Something waits for a connection: run again once there is one. */
    NeedsNetwork,
}

/** A title kept on this device, ready for the player. */
class LocalPlayback(val download: LocalDownload, val started: StartedPlayback, val file: String, val subtitles: List<LocalSubtitle>)

class LocalSubtitle(val path: String, val about: OfflineSubtitle)

/**
 * The titles kept on this device: asks the server for them, brings the files over, plays them back
 * with no server in reach, and sends what was watched up again. The host decides when [work] runs.
 *
 * Layout under [root], one folder per download as Silo's guide lays it out:
 * book.json, and <key>/{manifest.json, media.mkv, artwork/poster, subtitles/0.srt}.
 */
class OfflineLibrary(
    private val api: DownloadApi,
    private val store: SessionStore,
    private val root: Path,
    private val host: OfflineHost,
    private val now: () -> Long = ::nowMillis,
    /** Waits between tries, in milliseconds. Tests make them short. */
    private val pace: Pace = Pace(),
    /** How large the pieces of a file are that a [Carrier] takes. */
    private val pieceOf: (Long) -> Long = Carrier::pieceOf,
) {
    class Pace(val poll: Long = 15_000, val slowPoll: Long = 60_000, val retry: List<Long> = listOf(1_000, 3_000, 8_000, 15_000, 30_000))

    private val fs = SystemFileSystem
    private val bookFile = Path(root, "book.json")
    private val writing = Mutex()
    private val running = Mutex()
    private val syncing = Mutex()
    /** A tap on Pause or Resume, or a new download: the loop looks again now. */
    private val nudge = Channel<Unit>(Channel.CONFLATED)

    private val _book = MutableStateFlow(read())
    val book: StateFlow<Book> = _book.asStateFlow()
    private val _live = MutableStateFlow<Map<String, Live>>(emptyMap())
    /** The running count of the file coming over now, by [LocalDownload.key]. */
    val live: StateFlow<Map<String, Live>> = _live.asStateFlow()

    /** The answer the bytes are coming from, closed to stop them. */
    @kotlin.concurrent.Volatile private var current: Pair<String, SiloResponse>? = null
    @kotlin.concurrent.Volatile private var again = false
    private val carrier: Carrier? get() = host.carrier
    private val _resting = MutableStateFlow(true)
    /** True while [work] has dealt with everything that landed and waits for more. */
    val resting: StateFlow<Boolean> = _resting.asStateFlow()

    /** The profile in use, as an owner of downloads. Null before one is chosen. */
    val me: Owner? get() {
        val p = store.profile ?: return null
        return Owner(store.server ?: return null, store.account?.id.orEmpty(), p.id, p.name)
    }

    /** The profile's downloads, newest first. */
    fun mine(b: Book = _book.value): List<LocalDownload> = b.of(me)

    fun find(itemId: String, b: Book = _book.value): LocalDownload? = mine(b).firstOrNull { it.itemId == itemId }

    // ---------- the book ----------

    private fun read(): Book = runCatching {
        fs.source(bookFile).buffered().use { SiloJson.decodeFromString(Book.serializer(), it.readString()) }
    }.getOrDefault(Book()).let { b ->
        // Deleted on a full device, where the book had no room to say so: the file is gone, and so is the title.
        val gone = b.items.filter { it.stage == Stage.Done && sizeOf(Path(folder(it), it.media ?: "")) == 0L }.toSet()
        // The app ended in the middle of a transfer: it waits its turn again.
        b.copy(items = (b.items - gone).map { if (it.stage == Stage.Transferring) it.copy(stage = Stage.Queued) else it }
            // From before the certificate stood in the book: the manifest beside the file may name it.
            .map { d -> if (d.rated != null) d else manifest(d)?.let { d.copy(rated = Rated(it.contentRating, null, it.genres)) } ?: d },
            farewells = b.farewells + gone.map { Farewell(it.entryId, it.owner, it.profileToken) })
    }

    /** The last write failed: the book in memory is ahead of the one on disk. */
    private var unsaved = false

    /**
     * Changes the book and writes it down, whole, before the next change. A device with no room left
     * refuses the write, and a viewer who frees some must be able to delete: the change counts, and the
     * next one writes both.
     */
    private suspend fun edit(change: (Book) -> Book) = writing.withLock {
        val next = change(_book.value)
        if (next == _book.value && !unsaved) return@withLock
        _book.value = next
        withContext(Dispatchers.IO) {
            unsaved = try { put(bookFile, SiloJson.encodeToString(Book.serializer(), next)); false } catch (_: IOException) { true }
        }
    }

    private suspend fun change(key: String, f: (LocalDownload) -> LocalDownload) =
        edit { b -> b.copy(items = b.items.map { if (it.key == key) f(it) else it }) }

    /** Writes beside the old file and swaps it in, so a phone that dies half way keeps the old one. */
    private fun put(file: Path, text: String) {
        fs.createDirectories(file.parent!!)
        val half = Path(file.parent!!, file.name + ".new")
        fs.sink(half).buffered().use { it.writeString(text) }
        fs.atomicMove(half, file)
    }

    private fun get(key: String): LocalDownload? = _book.value.items.firstOrNull { it.key == key }
    fun folder(d: LocalDownload): Path = Path(root, d.key)
    private fun sizeOf(p: Path): Long = fs.metadataOrNull(p)?.takeIf { it.isRegularFile }?.size ?: 0

    private fun erase(p: Path) {
        val m = fs.metadataOrNull(p) ?: return
        if (m.isDirectory) fs.list(p).forEach(::erase)
        fs.delete(p, mustExist = false)
    }

    /** The bytes every file here takes, for this profile. */
    fun used(items: List<LocalDownload> = mine()): Long = items.sumOf { if (it.stage == Stage.Done) it.bytes else _live.value[it.key]?.done ?: it.done }
    fun free(): Long = host.freeBytes()
    fun whole(): Long = host.wholeBytes()
    /** What a new download may take: the free space, less what the others on their way still need and the part that always stays free. */
    fun room(): Long = (host.freeBytes() - OfflineRules.KEEP_FREE - book.value.items.filter { it.active || it.stage == Stage.Paused }.sumOf { (it.bytes - (_live.value[it.key]?.done ?: it.done)).coerceAtLeast(0) }).coerceAtLeast(0)
    /** The connection as it is now. */
    fun reach(): Net = host.net()
    /** True where the phone's own system moves the files, as on an iPhone. */
    val systemMoves: Boolean get() = carrier != null

    suspend fun choose(change: (OfflineSettings) -> OfflineSettings) {
        edit { it.copy(settings = change(it.settings)) }
        // Wi-Fi only, chosen on mobile data, stops the file on its way. Switched off, what waits for Wi-Fi starts at once.
        if (explain() != null) current?.second?.let { runCatching { it.close() } }
        nudge.trySend(Unit)
        if (_book.value.items.any { it.active }) host.start()
    }

    // ---------- asking for downloads ----------

    /** The server's word on downloads, or the last one it gave. */
    suspend fun capability(): DownloadCapability? = try {
        api.downloadCapability().also { c -> edit { it.copy(capability = c) } }
    } catch (e: SiloException) {
        // A server from before downloads answers 404: it has none.
        if (e.status == 404) DownloadCapability().also { c -> edit { it.copy(capability = c) } } else _book.value.capability
    }

    /**
     * Why this file will not play here once downloaded, or null. Asked before the download starts;
     * with conversion on, the server makes a copy which does play. Sound and container are no reason:
     * Silo repackages a file whose picture plays here, and converts its sound, with conversion off too.
     */
    fun misfit(v: Version?, preset: String, cap: DownloadCapability): String? {
        if (v == null || preset != DownloadCapability.ORIGINAL || cap.converts) return null
        return OfflineRules.misfit(v.codecVideo, null, v.resolution, v.hdr, host.device())
    }

    /** Asks for one film or episode. Throws [SiloException] with the server's words when it refuses. */
    suspend fun add(item: Item, fileId: String?, preset: String, series: Item? = null) {
        val owner = me ?: return
        find(item.id)?.let { if (it.stage != Stage.Failed) return else remove(listOf(it.key)) }
        tell()
        val contentId = if (item.isEpisode) item.seriesId ?: series?.id ?: item.id else item.id
        val req = DownloadRequest(contentId, episodeId = item.id.takeIf { item.isEpisode }, fileId = fileId, quality = preset,
            caps = DownloadCaps.of(host.device().capabilities), expectedRevision = 0)
        val acting = Acting(owner.profileId, store.profileToken)
        val entry = try {
            api.createDownload(acting, req).items.firstOrNull()
        } catch (e: SiloException) {
            // A lost answer, or an entry left from before: the list tells which. Never the same ask blindly again.
            val there = if (e.status == 409 || e.status == 0 || e.isCutShort) runCatching { api.downloads(acting) }.getOrNull()?.firstOrNull { it.itemId == item.id && it.status !in GONE } else null
            when {
                there == null -> throw e
                there.quality == preset && (fileId == null || there.fileId == fileId) -> there
                e.status == 409 -> api.createDownload(acting, req.copy(expectedRevision = there.revision, expectedDownloadId = there.id)).items.firstOrNull()
                else -> there
            }
        } ?: throw SiloException(404, "Your server has no file to download for this title.")
        adopt(owner, listOf(entry), mapOf(item.id to item), series?.title ?: item.seriesTitle, series)
        host.start()
    }

    /**
     * Asks for the episodes of a season. [episodes] are the ones on the page, for their names.
     * Returns a line on what was left out, or null when all of it comes.
     */
    suspend fun addSeason(series: Item, season: Int, episodes: List<Item>, preset: String): String? {
        val owner = me ?: return null
        val acting = Acting(owner.profileId, store.profileToken)
        tell()
        val names = episodes.associateBy { it.id }
        val quality = if (_book.value.capability?.bulkQuality == true) preset else DownloadCapability.ORIGINAL
        val req = DownloadRequest(series.id, quality = quality, series = true, season = season, caps = DownloadCaps.of(host.device().capabilities), batchId = randomId())
        val skipped = mutableListOf<SkippedEpisode>()
        var cursor: String? = null
        try {
            do {
                val page = api.createDownload(acting, req, cursor)
                adopt(owner, page.items, names, series.title, series)
                skipped += page.skipped
                cursor = page.page?.nextCursor?.takeIf { page.page.hasMore }
            } while (cursor != null)
        } catch (e: SiloException) {
            // What the server took before the connection went is on its list.
            if (e.status == 0 || e.isCutShort) runCatching { api.downloads(acting) }.getOrNull()?.filter { it.batchId == req.batchId }?.let { adopt(owner, it, names, series.title, series) }
            if (_book.value.items.any { it.active }) host.start()
            throw e
        }
        host.start()
        return OfflineRules.skipped(skipped)
    }

    /** Whether it is a child who asks for a download now. The app sets it. */
    var childAsks: () -> Boolean = { false }

    /** Takes the server's entries into the book. One already here keeps its bytes. */
    private suspend fun adopt(owner: Owner, entries: List<DownloadEntry>, names: Map<String, Item>, seriesTitle: String?, series: Item?) {
        edit { b ->
            val known = b.items.filter { it.owner.same(owner) }.associateBy { it.itemId }
            val fresh = entries.filter { it.itemId !in known && it.status !in GONE }.map { e ->
                val i = names[e.itemId]
                LocalDownload(
                    key = randomId(), entryId = e.id, owner = owner, profileToken = store.profileToken, contentId = e.contentId, episodeId = e.episodeId?.takeIf { it.isNotBlank() },
                    fileId = e.fileId, quality = e.quality, deliveryFormat = e.deliveryFormat, revision = e.revision,
                    title = i?.title.orEmpty(), seriesTitle = seriesTitle.takeIf { e.itemId != e.contentId }, season = i?.seasonNumber, episode = i?.episodeNumber, year = i?.year,
                    stage = if (e.status == "preparing") Stage.Preparing else Stage.Queued, bytes = e.fileSize, addedAt = now(),
                    duration = i?.totalSeconds ?: 0.0, byChild = childAsks(),
                    rated = i?.let(Rated::of), seriesRated = series?.takeIf { e.itemId != e.contentId }?.let(Rated::of),
                )
            }
            b.copy(items = b.items + fresh)
        }
        nudge.trySend(Unit)
    }

    /** The titles the age check has to ask the server about: an episode's series, or a film, that nothing was written down of. */
    fun unrated(b: Book = _book.value): Set<String> = mine(b).mapNotNullTo(LinkedHashSet()) { d -> if (d.isEpisode) d.contentId.takeIf { d.seriesRated == null } else d.itemId.takeIf { d.rated?.blank != false } }

    private val rateAsked = HashSet<String>()

    /** Fetches what [unrated] names, each once while the app runs, so downloads from before pass or fail by what they are. */
    suspend fun rate(ask: suspend (String) -> Item) {
        if (host.net() == Net.None) return
        for (id in unrated()) {
            if (!rateAsked.add(id)) continue
            val i = try { ask(id) } catch (e: CancellationException) { rateAsked -= id; throw e } catch (e: Exception) { if (e is SiloException && e.isOffline) rateAsked -= id; continue }
            edit { b -> b.copy(items = b.items.map { d -> if (d.contentId != id) d else if (d.isEpisode) d.copy(seriesRated = Rated.of(i)) else d.copy(rated = Rated.of(i)) }) }
        }
    }

    // ---------- the viewer's buttons ----------

    suspend fun pause(keys: Collection<String>) {
        edit { b -> b.copy(items = b.items.map { if (it.key in keys && it.active) it.copy(stage = Stage.Paused, why = Why.None, done = sizeNow(it)) else it }) }
        current?.takeIf { it.first in keys }?.second?.let { runCatching { it.close() } }
        carrier?.let { c -> keys.forEach { c.stop(it) } }
        nudge.trySend(Unit)
    }

    suspend fun pauseAll() = pause(_book.value.items.filter { it.active }.map { it.key })

    /** Goes on with what was paused, failed or waits. A failed one is asked for afresh. */
    suspend fun resume(keys: Collection<String>) {
        _book.value.items.filter { it.key in keys && it.stage == Stage.Failed }.forEach { restart(it) }
        edit { b -> b.copy(items = b.items.map { if (it.key in keys && (it.stage == Stage.Paused || it.active && it.stage != Stage.Transferring)) it.copy(stage = Stage.Queued, why = Why.None, problem = null) else it }) }
        explain()
        again = true
        nudge.trySend(Unit)
        host.start()
    }

    /** The server gave up on this one, or the file was no good: a new entry, and the bytes from the start. */
    private suspend fun restart(d: LocalDownload) {
        try {
            api.removeDownload(d.acting, d.entryId)
            val e = api.createDownload(d.acting, DownloadRequest(d.contentId, episodeId = d.episodeId, fileId = d.fileId.takeIf { d.quality == DownloadCapability.ORIGINAL }, quality = d.quality,
                caps = DownloadCaps.of(host.device().capabilities), expectedRevision = 0)).items.firstOrNull() ?: throw SiloException(404, "Your server has no file to download for this title.")
            withContext(Dispatchers.IO) { runCatching { erase(folder(d)) } }
            change(d.key) { it.copy(entryId = e.id, revision = e.revision, fileId = e.fileId ?: it.fileId, deliveryFormat = e.deliveryFormat, bytes = e.fileSize, done = 0, tag = null, media = null, assets = false, told = false,
                stage = if (e.status == "preparing") Stage.Preparing else Stage.Queued, why = Why.None, problem = null) }
        } catch (e: SiloException) { fail(d.key, if (e.isOffline) "Can't reach your server. Try again once you are connected." else e.message) }
    }

    /** Takes the files off this device and tells the server, now or once it is in reach. */
    suspend fun remove(keys: Collection<String>) {
        val going = _book.value.items.filter { it.key in keys }
        edit { b -> b.copy(items = b.items.filter { it.key !in keys }, farewells = b.farewells + going.map { Farewell(it.entryId, it.owner, it.profileToken) }) }
        current?.takeIf { it.first in keys }?.second?.let { runCatching { it.close() } }
        carrier?.let { c -> keys.forEach { c.stop(it) } }
        withContext(Dispatchers.IO) { going.forEach { runCatching { erase(folder(it)) } } }
        again = true
        nudge.trySend(Unit)
        // Space came free: what waited for it tries again.
        edit { b -> b.copy(items = b.items.map { if (it.why == Why.Space) it.copy(why = Why.None) else it }) }
        tell()
        if (_book.value.items.any { it.active }) host.start()
    }

    /** Signing out takes this account's files along. Call it before the session goes. */
    suspend fun removeAccount() {
        val o = me ?: Owner(store.server.orEmpty(), store.account?.id.orEmpty(), "")
        remove(_book.value.items.filter { it.owner.server == o.server && it.owner.account == o.account }.map { it.key })
        edit { b -> b.copy(farewells = emptyList(), events = b.events.filterNot { it.owner.server == o.server && it.owner.account == o.account }) }
    }

    /**
     * The same server at a new address. What is kept here goes along with it: no file is read again, and
     * a place that waits to go up goes to where the server is now.
     */
    suspend fun movedTo(server: String) = syncing.withLock {
        val from = store.server
        fun Owner.along() = if (this.server == from) copy(server = server) else this
        edit { b ->
            store.server = server
            b.copy(items = b.items.map { it.copy(owner = it.owner.along()) }, farewells = b.farewells.map { it.copy(owner = it.owner.along()) }, events = b.events.map { it.copy(owner = it.owner.along()) })
        }
    }

    // ---------- talking to the server ----------

    private fun here(o: Owner) = o.server == store.server && o.account == store.account?.id.orEmpty()

    /** What was watched goes up, then what was deleted, then what arrived. Each is kept until the server took it. */
    private suspend fun tell() {
        if (store.accessToken == null || host.net() == Net.None) return
        sendProgress()
        for (f in _book.value.farewells.filter { here(it.owner) }) {
            try { api.removeDownload(Acting(f.owner.profileId, f.token), f.entryId) } catch (e: SiloException) { if (e.status == 0 || e.status >= 500 || e.status == 401) return; }
            edit { b -> b.copy(farewells = b.farewells - f) }
        }
        for (d in _book.value.items.filter { it.stage == Stage.Done && !it.told && here(it.owner) }) {
            val at = Instant.fromEpochMilliseconds(d.doneAt ?: now()).toString()
            try { api.reportDownload(d.acting, d.entryId, StatusEvent("completed", at, d.revision)) } catch (e: SiloException) { if (e.status == 0 || e.status >= 500 || e.status == 401) return }
            change(d.key) { it.copy(told = true) }
        }
    }

    /** One batch per profile, in the order they happened. An event goes once the server took it, or refused it for good. */
    private suspend fun sendProgress() = syncing.withLock {
        for ((owner, kept) in _book.value.events.filter { here(it.owner) }.groupBy { it.owner }) {
            for (batch in kept.chunked(100)) {
                val refs = batch.map { it.event.ref }.toSet()
                try { api.syncProgress(Acting(owner.profileId, batch.last().token), batch.map { it.event }) }
                catch (e: SiloException) { if (e.status != 422 && e.status != 400) return@withLock }
                edit { b -> b.copy(events = b.events.filter { it.event.ref !in refs }) }
            }
        }
    }

    /**
     * On opening the app and when a connection returns: sends what waits, then reads the server's list.
     * A title the administrator took back leaves this device; one another account left here goes too.
     */
    suspend fun sync() {
        val account = store.account?.id
        if (store.accessToken != null && account != null) {
            // Never between the two halves of a move to a new address.
            val foreign = writing.withLock { _book.value.items.filter { it.owner.server != store.server || it.owner.account != account } }
            if (foreign.isNotEmpty()) {
                edit { b -> b.copy(items = b.items - foreign.toSet(), farewells = b.farewells.filter { here(it.owner) }, events = b.events.filter { here(it.owner) }) }
                withContext(Dispatchers.IO) { foreign.forEach { runCatching { erase(folder(it)) } } }
            }
        }
        withContext(Dispatchers.IO) { runCatching { sweep() } }
        // A PIN typed since then opens the profile's downloads again.
        store.profile?.let { p -> store.profileToken?.let { t ->
            edit { b -> b.copy(items = b.items.map { if (it.owner.profileId == p.id && it.profileToken != t) it.copy(profileToken = t, why = if (it.why == Why.Profile) Why.None else it.why) else it }) }
        } }
        explain()
        if (_book.value == Book() || host.net() == Net.None) return
        runCatching { tell() }
        runCatching { reconcile() }
        if (_book.value.items.any { it.active }) { host.start(); if (carrier != null) nudge.trySend(Unit) }
    }

    /** Folders no download owns, left by an app ended in the middle of a delete. */
    private fun sweep() {
        if (!fs.exists(root)) return
        val known = _book.value.items.map { it.key }.toSet()
        fs.list(root).filter { it.name !in known && fs.metadataOrNull(it)?.isDirectory == true }.forEach(::erase)
    }

    /** Reads the server's entries for every profile with downloads here. */
    private suspend fun reconcile() {
        val cap = _book.value.capability ?: capability()
        for ((acting, list) in _book.value.items.filter { here(it.owner) }.groupBy { it.acting }) {
            val entries = try { api.downloads(acting) } catch (e: SiloException) {
                if (e.status == 403) { list.filter { it.active }.forEach { d -> change(d.key) { it.copy(why = Why.Profile) } }; continue }
                throw e
            }
            val byId = entries.associateBy { it.id }
            for (d in list) {
                val e = byId[d.entryId]
                when {
                    e?.status == "revoked" -> if (cap?.revokedRemovesLocal == true) remove(listOf(d.key)) else if (d.stage != Stage.Done) fail(d.key, "Your server took this download back.")
                    d.stage == Stage.Done || d.stage == Stage.Failed -> {}
                    e == null -> fail(d.key, "This download is no longer on your server.")
                    e.status == "failed" || e.status == "cancelled" -> fail(d.key, "Your server could not make this file.")
                    e.status == "preparing" -> change(d.key) { it.copy(stage = if (it.stage == Stage.Paused) it.stage else Stage.Preparing, why = if (it.why == Why.Limit) it.why else Why.None, made = e.preparation?.progress, place = e.preparation?.queuePosition, revision = e.revision) }
                    else -> change(d.key) { it.copy(stage = if (it.stage == Stage.Preparing) Stage.Queued else it.stage, made = null, place = null, revision = e.revision, deliveryFormat = e.deliveryFormat.ifBlank { it.deliveryFormat }, bytes = if (it.bytes == 0L) e.fileSize else it.bytes) }
                }
            }
        }
    }

    /** The connection every download waits for, or null when they may go on. */
    private fun blocked(): Why? = when {
        host.net() == Net.None -> Why.Network
        host.net() == Net.Metered && _book.value.settings.wifiOnly -> Why.Wifi
        else -> null
    }

    /** Each waiting title says which connection it waits for, and stops saying so once it is there. */
    private suspend fun explain(): Why? {
        val b = blocked()
        edit { book -> book.copy(items = book.items.map { when {
            !it.active || !here(it.owner) -> it
            b != null -> it.copy(why = b, stage = if (it.stage == Stage.Transferring) Stage.Queued else it.stage, done = sizeNow(it))
            it.why == Why.Network || it.why == Why.Wifi -> it.copy(why = Why.None)
            else -> it
        } }) }
        return b
    }

    private suspend fun fail(key: String, words: String) = change(key) { it.copy(stage = Stage.Failed, why = Why.None, problem = words, made = null, place = null) }

    // ---------- the transfer ----------

    val isRunning: Boolean get() = running.isLocked

    /**
     * Brings over everything that waits, one file at a time, and returns when nothing is left to do
     * now. Cancel it to stop: the bytes stay and the next run goes on from there.
     */
    suspend fun work(): Outcome {
        while (true) {
            val end = running.withLock {
                try { carrier?.let { carried(it) } ?: loop() } finally {
                    current = null
                    _resting.value = true
                    _live.value = emptyMap()
                }
            }
            // Something added while the last look was ending found a run under way and started none. This one takes it.
            if (!nudge.tryReceive().isSuccess || _book.value.items.none { it.active }) return end
        }
    }

    private suspend fun loop(): Outcome {
        runCatching { tell() }.onFailure { if (it is CancellationException) throw it }
        /** Titles this run gives up on until something changes, such as space. */
        val aside = mutableSetOf<String>()
        var polls = 0
        var laters = 0
        while (true) {
            if (again) { again = false; aside.clear() }
            val active = _book.value.items.filter { it.active && here(it.owner) && it.key !in aside }
            if (active.isEmpty()) return Outcome.Finished
            if (explain() != null) return Outcome.NeedsNetwork
            val next = active.firstOrNull { it.stage != Stage.Preparing }
            if (next != null) {
                when (bring(next.key)) {
                    Step.Done, Step.Stopped, Step.Preparing -> laters = 0
                    Step.Aside -> aside += next.key
                    Step.NoNetwork -> return Outcome.NeedsNetwork
                    // A server away for a long while: the system runs this again later, and the phone rests.
                    Step.Later -> if (++laters > 10) return Outcome.NeedsNetwork else wait(pace.slowPoll)
                }
                continue
            }
            // Only files the server is still making: look every few seconds, then every minute.
            try { reconcile() } catch (e: SiloException) {
                if (e.status == 401) { active.forEach { d -> change(d.key) { it.copy(why = Why.SignIn) } }; return Outcome.Finished }
                if (host.net() == Net.None) continue
            }
            if (_book.value.items.any { it.active && it.stage != Stage.Preparing && it.key !in aside }) { polls = 0; continue }
            wait(if (polls++ < 20) pace.poll else pace.slowPoll)
        }
    }

    /** Waits, or less when the viewer does something. */
    private suspend fun wait(ms: Long) { withTimeoutOrNull(ms) { nudge.receive() } }

    private enum class Step { Done, Stopped, Preparing, Aside, NoNetwork, Later }

    /** Brings one title over, with its details first, so a half-done download already has a name and a picture. */
    private suspend fun bring(key: String): Step {
        var tries = 0
        while (true) {
            val before = get(key)?.let { sizeNow(it) } ?: return Step.Stopped
            try {
                return attempt(key)
            } catch (e: CancellationException) {
                rest(key)
                throw e
            } catch (e: NoSpace) {
                change(key) { it.copy(stage = Stage.Queued, why = Why.Space, done = sizeNow(it)) }
                return Step.Aside
            } catch (e: IOException) {
                if (!currentCoroutineContext().isActive) { rest(key); currentCoroutineContext().ensureActive() }
                val d = get(key) ?: return Step.Stopped
                if (d.stage == Stage.Paused) return Step.Stopped
                if (explain() != null) return Step.NoNetwork
                refused(d, e)?.let { return it }
                // The link dropped, or the server stumbled. Bytes gained start the count of tries again.
                if (sizeNow(d) > before) tries = 0
                if (tries >= pace.retry.size) { change(key) { it.copy(stage = Stage.Queued, why = Why.Server, done = sizeNow(it)) }; return Step.Later }
                change(key) { it.copy(stage = Stage.Queued, why = Why.Network, done = sizeNow(it)) }
                delay(pace.retry[tries++])
            }
        }
    }

    /** Stopped by the system: the bytes stay and it waits its turn. */
    private suspend fun rest(key: String) = withContext(NonCancellable) {
        change(key) { it.copy(stage = if (it.stage == Stage.Transferring) Stage.Queued else it.stage, done = sizeNow(it)) }
        explain()
    }

    /** What a refusal by the server means for this download. Null for one worth another try. */
    private suspend fun refused(d: LocalDownload, e: IOException): Step? {
        if (e !is SiloException) return null
        when {
            e.status == 401 -> { change(d.key) { it.copy(stage = Stage.Queued, why = Why.SignIn) }; return Step.Aside }
            e.status == 403 && e.code?.contains("profile") == true -> { change(d.key) { it.copy(stage = Stage.Queued, why = Why.Profile) }; return Step.Aside }
            e.status == 403 -> { fail(d.key, e.message.ifBlank { "Your server does not let this account download." }); return Step.Aside }
            e.status == 404 -> { fail(d.key, "This download is no longer on your server."); return Step.Aside }
            e.status == 409 && e.code == "prepared_file_expired" -> return prepare(d)
            e.status == 409 -> {
                runCatching { reconcile() }.onFailure { if (it is CancellationException) throw it }
                val now = get(d.key) ?: return Step.Stopped
                if (now.stage == Stage.Preparing) return Step.Preparing
                if (now.stage != Stage.Failed) fail(d.key, "Your server will not send this file. Try again.")
                return Step.Aside
            }
            e.status == 429 -> { change(d.key) { it.copy(stage = Stage.Queued, why = Why.Limit) }; return Step.Later }
            e.status in 400..499 -> { fail(d.key, e.message); return Step.Aside }
            e.status == 501 -> { fail(d.key, e.message); return Step.Aside }
        }
        return null
    }

    /** The server cleaned its copy up while the phone was away: it makes the same file again. */
    private suspend fun prepare(d: LocalDownload): Step {
        val e = try { api.prepareDownload(d.acting, d.entryId) } catch (e: SiloException) {
            if (e.status == 429) { change(d.key) { it.copy(stage = Stage.Queued, why = Why.Limit) }; return Step.Later }
            if (e.status == 0 || e.status >= 500 && e.status != 501) return Step.Later
            if (e.status == 401 || e.status == 403) return refused(d, e) ?: Step.Aside
            fail(d.key, "Your server no longer has this file. Delete the download and start it again."); return Step.Aside
        }
        change(d.key) { it.copy(stage = if (e.status == "preparing") Stage.Preparing else Stage.Queued, why = Why.None) }
        // Still there after all: ask again in a while, never in a tight circle.
        return if (e.status == "preparing") Step.Preparing else Step.Later
    }

    private class NoSpace : Exception()

    private fun sizeNow(d: LocalDownload): Long =
        (d.media?.let { sizeOf(Path(folder(d), it)) } ?: 0) + if (carrier == null) 0 else parts(d).sumOf { it.second }

    private class Ready(val d: LocalDownload, val file: Path, val whole: Long)

    /** What comes before a title's bytes: its details, a look whether this device plays it, pictures and subtitles. */
    private suspend inline fun ready(key: String, out: (Step) -> Nothing): Ready {
        var d = get(key) ?: out(Step.Stopped)
        val m = details(d)
        if (d.deliveryFormat.ifBlank { m.deliveryFormat } == DownloadCapability.ORIGINAL) {
            (OfflineRules.misfit(m.codecVideo, m.codecAudio, m.resolution, m.hdr, host.device()) ?: OfflineRules.misfit(m.container, host.device()))?.let {
                fail(key, if (_book.value.capability?.converts == true) "$it. Choose a smaller quality." else "$it, and your server makes no smaller copy of it.")
                out(Step.Aside)
            }
        }
        val name = "media." + OfflineRules.extension(m.container)
        val file = Path(folder(d), name)
        val whole = m.integrity.expectedBytes.takeIf { it > 0 } ?: m.fileSize
        change(key) {
            if (it.stage == Stage.Paused) it else it.copy(
                stage = Stage.Transferring, why = Why.None, problem = null, media = name, bytes = if (whole > 0) whole else it.bytes,
                title = m.title.ifBlank { it.title }, seriesTitle = m.seriesTitle ?: it.seriesTitle, season = m.seasonNumber ?: it.season, episode = m.episodeNumber ?: it.episode,
                year = m.year ?: it.year, duration = m.durationSeconds?.takeIf { s -> s > 0 } ?: it.duration, revision = m.revision.takeIf { r -> r > 0 } ?: it.revision,
            )
        }
        d = get(key) ?: out(Step.Stopped)
        if (d.stage != Stage.Transferring) out(Step.Stopped)
        if (!d.assets) extras(d, m)
        return Ready(d, file, whole)
    }

    private suspend fun began(d: LocalDownload) {
        runCatching { api.reportDownload(d.acting, d.entryId, StatusEvent("downloading", Instant.fromEpochMilliseconds(now()).toString(), d.revision)) }
    }

    private suspend fun attempt(key: String): Step = withContext(Dispatchers.IO) {
        val r = ready(key) { return@withContext it }
        val (d, file, whole) = Triple(r.d, r.file, r.whole)
        val have = sizeOf(file)
        if (whole > 0 && host.freeBytes() < whole - have + OfflineRules.KEEP_FREE) throw NoSpace()
        if (have == 0L) began(d)
        if (whole == 0L || have != whole) fetch(d, file, if (have > whole && whole > 0) 0 else have)?.let { return@withContext it }
        val size = sizeOf(file)
        val expected = get(key)?.bytes ?: return@withContext Step.Stopped
        // The connection closed early without an error: go on from there.
        if (expected > 0 && size < expected) throw IOException("The file stopped at $size of $expected bytes")
        arrived(key, file, size)
    }

    /** The whole file is here: it counts as downloaded once the player opens it. */
    private suspend fun arrived(key: String, file: Path, size: Long): Step {
        if (!host.opens(file.toString())) {
            fs.delete(file, mustExist = false)
            fail(key, "The file did not open on this device. Try again to fetch it afresh.")
            return Step.Aside
        }
        change(key) { it.copy(stage = Stage.Done, why = Why.None, bytes = size, done = size, doneAt = now()) }
        _live.value = _live.value - key
        runCatching { tell() }
        return Step.Done
    }

    /** Copies the bytes from [from] on. Null once the server has sent all it means to; a step when something else is next. */
    private suspend fun fetch(d: LocalDownload, file: Path, from: Long): Step? {
        val res = try { api.openDownload(d.acting, d.entryId, from, d.tag) } catch (e: SiloException) {
            // Asked for bytes past the end: the file here does not match the one there.
            if (e.status != 416) throw e
            fs.delete(file, mustExist = false)
            throw IOException("The file changed on the server")
        }
        try {
            current = d.key to res
            if (get(d.key)?.stage != Stage.Transferring) return Step.Stopped
            // The setting or the network changed while the server was asked.
            if (blocked() != null) throw IOException("Waits for its connection")
            // 200 to a question about the rest: the file is another one now, and comes from its start.
            val start = if (res.code == 206) from else 0
            val total = res.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull()
                ?: if (res.code == 200) res.header("Content-Length")?.toLongOrNull() else null
            val tag = res.header("ETag")?.takeIf { !it.startsWith("W/") } ?: res.header("Last-Modified")
            change(d.key) { it.copy(tag = tag, bytes = total ?: it.bytes) }
            var done = start
            var checked = start
            val clock = Speed(start, now())
            coroutineScope {
                // A read waits inside the network code where a cancel does not reach it. Closing the answer does.
                val stop = launch { try { awaitCancellation() } finally { runCatching { res.close() } } }
                fs.createDirectories(folder(d))
                val sink = fs.sink(file, append = start > 0)
                val out = sink.buffered()
                try {
                    val buf = ByteArray(128 * 1024)
                    while (true) {
                        val n = res.read(buf)
                        if (n < 0) break
                        try { out.write(buf, 0, n) } catch (e: IOException) { if (host.freeBytes() < OfflineRules.KEEP_FREE / 10) throw NoSpace() else throw e }
                        done += n
                        if (done - checked > 64_000_000) { checked = done; if (host.freeBytes() < OfflineRules.KEEP_FREE / 2) throw NoSpace() }
                        clock.at(done, now())?.let { _live.value = mapOf(d.key to Live(done, it)) }
                        ensureActive()
                    }
                } finally {
                    runCatching { out.close() }
                    stop.cancel()
                }
            }
            return if (get(d.key)?.stage == Stage.Transferring) null else Step.Stopped
        } finally {
            current = null
            runCatching { res.close() }
        }
    }

    // ---------- the transfer, where the system does it ----------

    private suspend fun <T> io(f: suspend () -> T): T = withContext(Dispatchers.IO) { f() }

    /** The pieces of a title that landed and are not in its file yet, each with its first byte and its size. */
    private fun parts(d: LocalDownload): List<Pair<Path, Long>> = runCatching {
        fs.list(folder(d)).filter { from(it) != null }.map { it to sizeOf(it) }.sortedBy { from(it.first) }
    }.getOrDefault(emptyList())

    /** The first byte of a landed piece, by its name. Null for any other file, such as a piece still being written. */
    private fun from(part: Path): Long? = part.name.takeIf { it.startsWith(PART) }?.removePrefix(PART)?.toLongOrNull()

    /** Adds each piece that fits to the file and returns the file's size. Stopped half way, it goes on from there the next time. */
    private fun join(d: LocalDownload): Long {
        val file = Path(folder(d), d.media ?: return 0)
        while (true) {
            val at = sizeOf(file)
            val (part, size) = parts(d).firstOrNull { from(it.first)!! <= at } ?: return at
            val skip = at - from(part)!!
            when {
                size <= skip -> {}
                at == 0L -> { fs.atomicMove(part, file); continue }
                else -> fs.source(part).buffered().use { from -> from.skip(skip); fs.sink(file, append = true).buffered().use { from.transferTo(it) } }
            }
            fs.delete(part, mustExist = false)
        }
    }

    /** What of [whole] is neither here nor on its way, cut into pieces. */
    private fun missing(d: LocalDownload, have: Long, whole: Long, moving: List<Piece>, wifi: Boolean): List<Piece> {
        if (whole <= 0) return if (moving.isEmpty()) listOf(Piece(d.key, have, null, wifi)) else emptyList()
        val taken = (parts(d).map { (p, n) -> from(p)!!.let { it to it + n } } + moving.map { it.from to (it.until ?: whole) }).sortedBy { it.first }
        val out = mutableListOf<Piece>()
        val size = pieceOf(whole)
        var at = have
        fun fill(end: Long) { while (at < end) { val to = minOf(at + size, end); out += Piece(d.key, at, to, wifi); at = to } }
        for ((a, b) in taken) { fill(minOf(a, whole)); at = maxOf(at, b) }
        fill(whole)
        return out
    }

    /** What landed and waits for its turn in [carried]. */
    private val inbox = mutableListOf<Landing>()

    private fun collect(c: Carrier) { while (true) inbox += c.landings.tryReceive().getOrNull() ?: break }

    /**
     * Takes a title's pieces back, with the bad news of theirs that is in already: read after the next
     * ones are on their way, it would count against those. Bytes that landed still count, unless [all].
     */
    private suspend fun halt(c: Carrier, key: String, all: Boolean = false) {
        c.stop(key)
        collect(c)
        inbox.removeAll { it.piece.key == key && (all || it.code !in 200..299) }
    }

    /** Throws away what is here of a file that is another one now. */
    private suspend fun afresh(c: Carrier, d: LocalDownload) {
        halt(c, d.key, all = true)
        io { d.media?.let { fs.delete(Path(folder(d), it), mustExist = false) }; parts(d).forEach { fs.delete(it.first, mustExist = false) } }
        change(d.key) { it.copy(tag = null, done = 0) }
    }

    /**
     * [loop] for a phone that moves files by itself: hands every waiting title over at once, puts the
     * pieces together as they land, and goes on until nothing is left. The app may be closed at any
     * point. What landed lies in the title's folder, and the next run finds it there.
     */
    private suspend fun carried(c: Carrier): Outcome = coroutineScope {
        _resting.value = false
        runCatching { tell() }.onFailure { if (it is CancellationException) throw it }
        val aside = mutableSetOf<String>()
        val tries = mutableMapOf<String, Int>()
        /** When a title gets its next look, by [now]. */
        val later = mutableMapOf<String, Long>()
        var polls = 0
        var looked = 0L
        val counter = launch { count(c) }

        fun hold(key: String, step: Step) {
            when (step) { Step.Aside -> aside += key; Step.Later -> later[key] = now() + pace.slowPoll; else -> {} }
        }
        suspend fun stumble(d: LocalDownload) {
            val n = tries[d.key] ?: 0
            tries[d.key] = n + 1
            val out = n >= pace.retry.size
            later[d.key] = now() + if (out) pace.slowPoll else pace.retry[n]
            change(d.key) { if (it.active) it.copy(stage = Stage.Queued, why = if (out) Why.Server else Why.Network, done = sizeNow(it)) else it }
        }
        suspend fun guarded(d: LocalDownload, f: suspend () -> Step) {
            try { hold(d.key, f()) }
            catch (e: NoSpace) { change(d.key) { it.copy(stage = Stage.Queued, why = Why.Space, done = sizeNow(it)) }; aside += d.key }
            catch (e: IOException) { refused(d, e)?.let { hold(d.key, it) } ?: get(d.key)?.let { stumble(it) } }
        }

        try {
            while (true) {
                if (again) { again = false; aside.clear(); tries.clear(); later.clear() }
                collect(c)
                for ((key, all) in inbox.groupBy { it.piece.key }) {
                    inbox.removeAll(all)
                    val d = get(key)?.takeIf { it.active && it.stage != Stage.Preparing && here(it.owner) } ?: continue
                    guarded(d) { land(c, d, all, { tries.remove(key) }) { stumble(d) } }
                }

                val moving = c.moving().groupBy { it.key }
                // A piece that ended just now is not moving any more: what it says comes before what to hand over.
                collect(c)
                if (inbox.isNotEmpty()) continue
                val active = _book.value.items.filter { it.active && here(it.owner) && it.key !in aside }
                val wifi = _book.value.settings.wifiOnly
                // Paused, deleted or given up while the app was away, or handed over under the other setting.
                for ((key, pieces) in moving) if (active.none { it.key == key && it.stage != Stage.Preparing } || pieces.any { it.wifiOnly != wifi }) c.stop(key)
                if (active.isEmpty()) return@coroutineScope Outcome.Finished
                val why = explain()
                if (why != Why.Network) for (d in active.filter { it.stage != Stage.Preparing }) {
                    if ((later[d.key] ?: 0) > now()) continue
                    guarded(d) { hand(c, d.key, moving[d.key].orEmpty().filter { it.wifiOnly == wifi }, why == null) }
                }
                if (why != null) explain()
                if (why != Why.Network && _book.value.items.any { it.stage == Stage.Preparing && here(it.owner) } && now() - looked >= if (polls < 20) pace.poll else pace.slowPoll) {
                    looked = now(); polls++
                    try { reconcile() } catch (e: SiloException) {
                        if (e.status == 401) _book.value.items.filter { it.stage == Stage.Preparing }.forEach { d -> change(d.key) { it.copy(why = Why.SignIn) }; aside += d.key }
                    }
                    if (_book.value.items.any { it.stage == Stage.Queued && it.key !in aside && (later[it.key] ?: 0) <= now() }) { polls = 0; continue }
                }
                if (again) continue
                _resting.value = c.landings.isEmpty
                val wait = minOf(pace.poll, (later.values.filter { it > now() }.minOrNull() ?: Long.MAX_VALUE).let { if (it == Long.MAX_VALUE) it else it - now() }).coerceAtLeast(1)
                select { c.landings.onReceive { inbox += it }; nudge.onReceive { }; onTimeout(wait) { } }
                _resting.value = false
            }
            @Suppress("UNREACHABLE_CODE") Outcome.Finished
        } finally { counter.cancel() }
    }

    /** Tells the screens how far each title is, twice a second while bytes come in. */
    private suspend fun count(c: Carrier) {
        val clocks = mutableMapOf<String, Speed>()
        c.counts.collect { all ->
            for ((key, pieces) in all.entries.groupBy { it.key.key }) {
                val d = get(key)?.takeIf { it.stage == Stage.Transferring } ?: continue
                val done = io { sizeNow(d) } + pieces.sumOf { it.value }
                clocks.getOrPut(key) { Speed(done, now()) }.at(done, now())?.let { _live.value = _live.value + (key to Live(done, it)) }
            }
            clocks.keys.retainAll(all.keys.map { it.key }.toSet())
            _live.value = _live.value.filterKeys { it in clocks }
            delay(500)
        }
    }

    /** Sees that every missing part of a title is on its way. [open] is false while the system holds them back for Wi-Fi. */
    private suspend fun hand(c: Carrier, key: String, moving: List<Piece>, open: Boolean): Step = io {
        val before = get(key) ?: return@io Step.Stopped
        if (moving.isNotEmpty() && before.media != null) {
            // All of it was handed over at once. What is on its way lands or is reported; only then is there something to do.
            if (open) change(key) { if (it.stage == Stage.Queued) it.copy(stage = Stage.Transferring, why = Why.None) else it }
            if (before.bytes > 0 && missing(before, join(before), before.bytes, moving, false).isEmpty()) return@io Step.Done
        }
        val r = ready(key) { return@io it }
        val have = join(r.d)
        if (r.whole > 0 && have >= r.whole) return@io whole(c, r.d, have)
        val wanted = missing(r.d, have, r.whole, moving, _book.value.settings.wifiOnly)
        if (wanted.isEmpty()) return@io Step.Done
        // What other titles on their way still bring counts as taken.
        val others = _book.value.items.filter { it.key != key && it.active && it.stage != Stage.Preparing && it.media != null }.sumOf { (it.bytes - sizeNow(it)).coerceAtLeast(0) }
        if (r.whole > 0 && host.freeBytes() < wanted.sumOf { (it.until ?: r.whole) - it.from } + others + OfflineRules.KEEP_FREE) throw NoSpace()
        if (have == 0L && moving.isEmpty()) began(r.d)
        // A tap on Pause while the server was asked.
        if (get(key)?.stage != Stage.Transferring) return@io Step.Stopped
        fs.createDirectories(folder(r.d))
        for (p in wanted) c.carry(p, api.downloadRequest(r.d.acting, r.d.entryId, p.from, p.until, r.d.tag), Path(folder(r.d), PART + p.from))
        if (get(key)?.stage != Stage.Transferring) c.stop(key)
        Step.Done
    }

    private suspend fun whole(c: Carrier, d: LocalDownload, size: Long): Step {
        halt(c, d.key, all = true)
        if (d.bytes in 1 until size) { afresh(c, d); return Step.Later }
        return arrived(d.key, Path(folder(d), d.media!!), size)
    }

    /** Takes in the pieces of one title that ended their trip since the last look. [gained] says that bytes came, [again] that the title gets another try in a moment. */
    private suspend fun land(c: Carrier, d: LocalDownload, all: List<Landing>, gained: () -> Unit, again: suspend () -> Unit): Step = io {
        val (good, bad) = all.partition { it.code in 200..299 }
        if (good.isNotEmpty()) {
            val tag = good.firstNotNullOfOrNull { l -> l.tag?.takeIf { !it.startsWith("W/") } }
            // 200 to a question about the rest, or another mark: the file is another one now, and comes from its start.
            if (good.any { it.code == 200 && it.piece.from > 0 || it.tag != null && tag != null && it.tag != (d.tag ?: tag) }) { afresh(c, d); return@io Step.Done }
            gained()
            change(d.key) { it.copy(tag = tag ?: it.tag, bytes = good.firstNotNullOfOrNull { l -> l.total } ?: it.bytes) }
            val now = get(d.key) ?: return@io Step.Stopped
            val size = join(now)
            change(d.key) { it.copy(done = sizeNow(it)) }
            if (now.bytes in 1..size || now.bytes == 0L && good.any { it.piece.until == null }) return@io whole(c, now, size)
        }
        val no = bad.firstOrNull { it.code != 0 } ?: if (bad.isEmpty()) return@io Step.Done else throw IOException("The transfer stopped")
        halt(c, d.key)
        when (no.code) {
            416 -> { afresh(c, d); throw IOException("The file changed on the server") }
            // The sign-in ran out on the way. Any question to the server renews it, or learns that it has ended.
            401 -> { api.downloadManifest(d.acting, d.entryId); again(); Step.Done }
            else -> throw api.refusal(no.code, no.body)
        }
    }

    /** Bytes per second over the last few seconds, told twice a second. */
    private class Speed(start: Long, at: Long) {
        private val marks = ArrayDeque(listOf(at to start))
        private var told = 0L
        fun at(done: Long, t: Long): Long? {
            if (t - told < 500) return null
            told = t
            marks += t to done
            while (marks.size > 2 && t - marks.first().first > 10_000) marks.removeFirst()
            val (t0, d0) = marks.first()
            return if (t > t0) (done - d0) * 1000 / (t - t0) else 0
        }
    }

    /** The manifest, kept beside the file. Fetched once per version of the file. */
    private suspend fun details(d: LocalDownload): OfflineManifest {
        manifest(d)?.takeIf { it.revision >= d.revision }?.let { return it }
        val m = api.downloadManifest(d.acting, d.entryId)
        put(Path(folder(d), "manifest.json"), SiloJson.encodeToString(OfflineManifest.serializer(), m))
        change(d.key) { it.copy(rated = (it.rated ?: Rated()).or(Rated(m.contentRating, null, m.genres))) }
        return m
    }

    fun manifest(d: LocalDownload): OfflineManifest? = runCatching {
        fs.source(Path(folder(d), "manifest.json")).buffered().use { SiloJson.decodeFromString(OfflineManifest.serializer(), it.readString()) }
    }.getOrNull()

    /** Pictures and subtitles. One the server lacks is left out; a server too busy to send one is asked again on the next run. */
    private suspend fun extras(d: LocalDownload, m: OfflineManifest) {
        var all = true
        suspend fun keep(url: String, to: Path) {
            if (sizeOf(to) > 0) return
            try {
                val bytes = api.openAsset(d.acting, url)
                fs.createDirectories(to.parent!!)
                val half = Path(to.parent!!, to.name + ".new")
                bytes.use { res ->
                    fs.sink(half).buffered().use { out ->
                        val buf = ByteArray(32 * 1024)
                        while (true) { val n = res.read(buf); if (n < 0) break; out.write(buf, 0, n) }
                    }
                }
                fs.atomicMove(half, to)
            } catch (e: SiloException) {
                if (e.status == 0 || e.status == 401) throw e
                if (e.status == 429 || e.status >= 500) all = false
            }
        }
        m.artwork.all.forEach { (kind, url) -> keep(url, Path(folder(d), "artwork", kind)) }
        m.subtitles.forEachIndexed { i, s -> if (s.fetchUrl.isNotBlank()) keep(s.fetchUrl, Path(folder(d), "subtitles", subtitleName(i, s))) }
        change(d.key) { it.copy(assets = all) }
    }

    private fun subtitleName(i: Int, s: OfflineSubtitle) = "$i." + s.format.lowercase().filter { it.isLetterOrDigit() }.ifBlank { "srt" }

    // ---------- watching ----------

    /** A picture kept with a download, or null: poster, backdrop, logo or series_poster. */
    fun picture(d: LocalDownload, vararg kinds: String): String? =
        kinds.map { Path(folder(d), "artwork", it) }.firstOrNull { sizeOf(it) > 0 }?.toString()

    /** The finished download of [itemId] for the player, or null when it is not here. */
    fun open(itemId: String): LocalPlayback? {
        val d = find(itemId)?.takeIf { it.stage == Stage.Done } ?: return null
        val file = Path(folder(d), d.media ?: return null)
        if (sizeOf(file) == 0L) return null
        val m = manifest(d) ?: return null
        val v = Version(
            fileId = m.fileId.ifBlank { "offline" }, resolution = m.resolution, hdr = m.hdr, codecVideo = m.codecVideo, codecAudio = m.codecAudio, container = m.container,
            durationSeconds = m.durationSeconds, audioTracks = m.audioTracks, intro = m.intro, credits = m.credits, recap = m.recap, preview = m.preview,
            chapters = m.chapters, markerSegments = m.markerSegments,
        )
        val item = Item(
            id = d.itemId, type = if (d.isEpisode) "episode" else "movie", title = m.title.ifBlank { d.title }, year = m.year, overview = m.overview,
            seriesId = m.seriesId ?: d.contentId.takeIf { d.isEpisode }, seriesTitle = m.seriesTitle ?: d.seriesTitle, seasonNumber = m.seasonNumber ?: d.season, episodeNumber = m.episodeNumber ?: d.episode,
            durationSeconds = d.duration.takeIf { it > 0 } ?: m.durationSeconds, positionSeconds = d.position, userData = UserData(d.position, d.duration, played = d.watched), versions = listOf(v),
        )
        // A film watched to its end starts over; one left part way goes on from there.
        val at = if (d.watched) 0.0 else d.position
        val started = StartedPlayback(item, v, PlaybackPlan(delivery = "offline", stream = Stream(file.toString())), "", "", file.toString(), at)
        val subs = m.subtitles.mapIndexedNotNull { i, s -> Path(folder(d), "subtitles", subtitleName(i, s)).takeIf { sizeOf(it) > 0 }?.let { LocalSubtitle(it.toString(), s) } }
        return LocalPlayback(d, started, file.toString(), subs)
    }

    /** The place the server knows, when it is in reach and nothing newer waits here: another device went further. */
    suspend fun place(d: LocalDownload, seconds: Double, played: Boolean) {
        if (_book.value.events.any { it.event.itemId == d.itemId && it.owner.same(d.owner) }) return
        change(d.key) { it.copy(position = seconds, watched = if (seconds > 0) false else played) }
    }

    /** Notes the place reached, and sends it when the server is in reach. Every ten seconds while a download plays, and once at the end. */
    suspend fun watched(key: String, seconds: Double, duration: Double, send: Boolean = true) {
        val d = get(key) ?: return
        val length = duration.takeIf { it > 0 } ?: d.duration
        val end = length > 0 && seconds / length >= OfflineRules.WATCHED
        val e = Kept(ProgressEvent(d.itemId, (seconds * 1000).toLong().coerceAtLeast(0), (length * 1000).toLong(), Instant.fromEpochMilliseconds(now()).toString(), randomId()), d.owner, d.profileToken)
        edit { b ->
            // Only the last place counts, except one near the end: a film finished and started again was still watched.
            val rest = b.events.filterNot { it.event.itemId == d.itemId && it.owner.same(d.owner) && !(it.event.durationMs > 0 && it.event.positionMs.toDouble() / it.event.durationMs >= OfflineRules.WATCHED && !end) }
            b.copy(events = rest + e, items = b.items.map { if (it.key == key) it.copy(position = if (end) 0.0 else seconds, duration = length, watched = end || it.watched && seconds < 60) else it })
        }
        if (send && store.accessToken != null && host.net() != Net.None) runCatching { sendProgress() }.onFailure { if (it is CancellationException) throw it }
    }

    /** The next episode of the same series which is here too. */
    fun after(d: LocalDownload): LocalDownload? = if (!d.isEpisode) null else mine()
        .filter { it.contentId == d.contentId && it.stage == Stage.Done && ORDER.compare(it, d) > 0 }.minWithOrNull(ORDER)

    /** After the player closes: a watched title goes when this device deletes what was watched. */
    suspend fun closed(key: String) {
        val d = get(key) ?: return
        if (d.watched && _book.value.settings.deleteWatched) remove(listOf(key))
    }

    companion object {
        private const val PART = "part-"
        private val GONE = setOf("revoked", "failed", "cancelled")
        /** Episodes in watching order. */
        val ORDER: Comparator<LocalDownload> = compareBy({ it.season ?: 0 }, { it.episode ?: 0 })
    }
}
