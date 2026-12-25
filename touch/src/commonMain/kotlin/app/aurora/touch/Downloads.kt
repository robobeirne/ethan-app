package app.aurora.touch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.silo.Season
import app.aurora.silo.SiloException
import app.aurora.silo.Version
import app.aurora.silo.offline.Book
import app.aurora.silo.offline.DownloadCapability
import app.aurora.silo.offline.Live
import app.aurora.silo.offline.LocalDownload
import app.aurora.silo.offline.Net
import app.aurora.silo.offline.OfflineLibrary
import app.aurora.silo.offline.OfflineRules
import app.aurora.silo.offline.Stage
import app.aurora.touch.design.G
import app.aurora.touch.design.LocalRoomy
import app.aurora.touch.design.Gap
import app.aurora.touch.design.Headed
import app.aurora.touch.design.Icons
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.ProgressLine
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.design.WordButton
import app.aurora.touch.design.choice
import app.aurora.touch.design.tap
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Downloads as a screen sees them: the library, its book as it changes, and whether the server gives any. */
class Offline(val library: OfflineLibrary, val book: Book, val live: Map<String, Live>, private val tablet: Boolean) {
    val capability: DownloadCapability? get() = book.capability
    /** The server lets this account download. No button shows without it. */
    val usable: Boolean get() = capability?.usable == true
    /** This profile's, and in Kids mode only those that pass the age check. */
    val mine: List<LocalDownload> get() = library.mine(book).filter { Leaving[it.key] != true && KidsMode.allows(it) }
    /** What plays now, with no server in reach. */
    val ready: List<LocalDownload> get() = mine.filter { it.stage == Stage.Done }
    /** Downloads have a place in the menus: there is something to get, or something here. */
    val shown: Boolean get() = usable || mine.isNotEmpty()
    fun find(id: String): LocalDownload? = library.find(id, book)?.takeIf { Leaving[it.key] != true }
    /** What the viewer holds, for sentences. */
    val device: String get() = if (tablet) "tablet" else "phone"
}

/** Downloads taken off the screen while Undo is still offered. The files go when it ends. */
private val Leaving = androidx.compose.runtime.mutableStateMapOf<String, Boolean>()

/** Takes downloads off this device, with five seconds to think again. */
internal fun away(o: Offline, keys: List<String>, said: String) {
    keys.forEach { Leaving[it] = true }
    Notice.undoable(said, undo = { keys.forEach { Leaving -= it } }) {
        runCatching { o.library.remove(keys) }.onFailure { Notice.show("Couldn't delete that. Try again.") }
        keys.forEach { Leaving -= it }
    }
}

/**
 * Why a file does not play here, in words anyone knows. The shared core names the codec ("AV1
 * video"), which helps nobody hold a phone. [ways] are what the person can do about it.
 */
internal fun plainReason(text: String, device: String, episode: Boolean, smaller: Boolean, others: Boolean, way: Boolean = true): String {
    val it = if (episode) "this episode's" else "this film's"
    val why = when {
        "sound" in text -> "This $device cannot play $it sound format."
        "cannot open" in text -> "This $device cannot open this kind of file."
        "cannot play" in text -> "This $device cannot play $it picture format."
        else -> return text
    }
    return if (!way) why else why + " " + when {
        smaller && others -> "Pick a smaller size or another version."
        smaller -> "Pick a smaller size."
        others -> "Pick another version."
        else -> "Your server has no other copy of it."
    }
}

/** A download's line on the page, with a failure in plain words. [way] says what to do about it, where no button does. */
private fun lineOf(d: LocalDownload, o: Offline, way: Boolean = true): String {
    val line = OfflineRules.line(d, o.live[d.key])
    return if (d.stage == Stage.Failed && "This device cannot" in line) plainReason(line, o.device, d.isEpisode, o.capability?.converts == true, false, way) else line
}

/** The smaller copies a failed download can be asked for instead: none when the server makes none, or this was the smallest. */
private fun smallerThan(d: LocalDownload, cap: DownloadCapability?): List<String> {
    if (cap?.converts != true) return emptyList()
    val made = OfflineRules.offered(cap).filter { it != DownloadCapability.ORIGINAL }
    return if (d.quality == DownloadCapability.ORIGINAL) made else made.drop(made.indexOf(d.quality) + 1)
}

private val SIZES = listOf("Very high", "High", "Good", "Small", "Smallest")

/**
 * What a quality is called: "Best" is the file as it is, and the copies the server makes are "High",
 * "Good" and "Small". Their numbers stand under them in small print.
 */
internal fun qualityWord(preset: String, cap: DownloadCapability): String {
    if (preset == app.aurora.silo.offline.OfflineSettings.AUTO) return "Automatic"
    if (preset == DownloadCapability.ORIGINAL) return "Best"
    val made = OfflineRules.offered(cap).filter { it != DownloadCapability.ORIGINAL }.sortedByDescending { p -> cap.options.firstOrNull { it.preset == p }?.kbps ?: p.removeSuffix("mbps").toIntOrNull()?.times(1000) ?: 0 }
    val names = when (made.size) { 0, 1, 2 -> SIZES.drop(2); 3 -> SIZES.drop(1); else -> SIZES }
    return names.getOrNull(made.indexOf(preset)) ?: OfflineRules.presetName(preset, cap)
}

/** The downloads of this app, or null in the demo library and where the app has none. */
@Composable
fun rememberOffline(): Offline? {
    val env = LocalEnv.current
    val library = env.offline ?: return null
    if (env.demo) return null
    val book by library.book.collectAsState()
    val live by library.live.collectAsState()
    remember(library) { library.childAsks = { KidsMode.on }; 0 }
    return Offline(library, book, live, isTablet())
}

@Composable
private fun isTablet(): Boolean = with(androidx.compose.ui.platform.LocalWindowInfo.current.containerSize) {
    minOf(width, height) / androidx.compose.ui.platform.LocalDensity.current.density >= 600
}

/** The connection as it is now, looked at every few seconds while a screen shows it. */
@Composable
private fun rememberNet(library: OfflineLibrary): Net {
    val net by produceState(library.reach(), library) { while (true) { value = library.reach(); delay(3_000) } }
    return net
}

private fun said(e: Throwable): String = if (e is SiloException && !e.isOffline && e.message.isNotBlank()) e.message else failureText(e)

/** A film's or an episode's place on the way here: a ring that fills, a tick once it is here. */
@Composable
private fun StageMark(d: LocalDownload, live: Live?, size: Dp) {
    val part = if (d.bytes > 0) ((live?.done ?: d.done).toFloat() / d.bytes).coerceIn(0f, 1f) else 0f
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        when (d.stage) {
            Stage.Done -> Icon(Icons.downloaded, null, Modifier.size(size), tint = G.accent)
            Stage.Failed -> Icon(Icons.alert, null, Modifier.size(size), tint = G.alert)
            // Still, not turning: a server can take an hour to make a file.
            Stage.Preparing, Stage.Queued, Stage.Transferring, Stage.Paused -> {
                CircularProgressIndicator({ if (d.stage == Stage.Preparing) d.made?.toFloat() ?: 0f else part }, Modifier.size(size), color = G.accent, strokeWidth = 2.5.dp, trackColor = Color(0x4DFFFFFF))
                Icon(if (d.stage == Stage.Paused) Icons.pause else Icons.download, null, Modifier.size(size * 0.55f), tint = G.ink)
            }
        }
    }
}

private fun spoken(d: LocalDownload, live: Live?): String = when (d.stage) {
    Stage.Done -> "Downloaded"
    else -> "Download: " + OfflineRules.line(d, live)
}

/** What a viewer does with a download that is here or on its way. */
@Composable
fun DownloadSheet(d: LocalDownload?, o: Offline, onPlay: ((LocalDownload) -> Unit)? = null, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val nav = LocalNav.current
    if (d == null) return
    val options = buildList {
        if (d.stage == Stage.Done && onPlay != null) add("play" to if (d.progress != null) "Resume" else "Play")
        if (d.active) add("pause" to "Pause")
        if (d.stage == Stage.Paused) add("resume" to "Resume the download")
        if (d.stage == Stage.Failed || d.active && d.why != app.aurora.silo.offline.Why.None) add("resume" to "Try again")
        if (d.stage == Stage.Failed) smallerThan(d, o.capability).forEach { p -> add("size:$p" to "Ask for a smaller size: " + qualityWord(p, o.capability!!) + "\n" + sizeLine(p, d, o.capability!!)) }
        // A child deletes nothing, and calls off nothing a grown-up asked for. What it asked for itself it may call off until it is here.
        if (!KidsMode.on || d.theirs) add("delete" to if (d.stage == Stage.Done) "Delete from this ${o.device}\n${OfflineRules.size(d.bytes)}" else "Cancel the download")
    }
    ChoiceSheet(nameOf(d) + "\n" + lineOf(d, o), options, null, { pick ->
        when (pick) {
            "play" -> onPlay?.invoke(d)
            "pause" -> scope.launch { o.library.pause(listOf(d.key)) }
            "resume" -> scope.launch { o.library.resume(listOf(d.key)) }
            "delete" -> away(o, listOf(d.key), if (d.stage == Stage.Done) "Deleted from this ${o.device}" else "Download cancelled")
            else -> askSmaller(o, nav, d, pick.removePrefix("size:"))
        }
    }, icon = { k -> downloadIcon(k) }, onClose = onClose)
}

/** Asked for by a child in Kids mode and not here yet: that child may call it off. */
private val LocalDownload.theirs: Boolean get() = byChild && stage != Stage.Done

/** What a child's tap on a download that is not whole answers: "Not here yet: 42%". */
internal fun notYet(d: LocalDownload, o: Offline): String {
    val word = downloadWord(o, d.itemId)
    return if (d.stage == Stage.Failed) "This one didn't come. " + (if (d.theirs) "Its dots lead to Try again." else "Ask a grown-up.") else "Not here yet: " + when {
        d.stage == Stage.Preparing -> "your server is still making it"
        d.why == app.aurora.silo.offline.Why.Wifi -> "it waits for Wi-Fi"
        d.why == app.aurora.silo.offline.Why.Network -> "it waits for a connection"
        d.stage == Stage.Paused -> "it is paused"
        word.endsWith('%') -> word
        else -> "it waits its turn"
    }
}

/** The mark of each thing that can be done with a download. */
private fun downloadIcon(what: String): androidx.compose.ui.graphics.vector.ImageVector? = when {
    what == "play" -> Icons.play; what == "pause" -> Icons.pause; what == "resume" -> Icons.download; what == "delete" -> Icons.minusCircle
    what == "open" -> Icons.layers; what.startsWith("size:") -> Icons.layers; else -> null
}

private fun sizeLine(preset: String, d: LocalDownload, cap: DownloadCapability): String {
    val kbps = cap.options.firstOrNull { it.preset == preset }?.kbps
    return listOfNotNull(if (kbps != null && d.duration > 0) "about " + OfflineRules.size(OfflineRules.estimate(kbps, d.duration).let { if (d.bytes > 0) minOf(it, d.bytes) else it }) else null, OfflineRules.presetName(preset, cap)).joinToString(" · ")
}

/** Takes the failed file's place with a smaller copy of the same title. */
private fun askSmaller(o: Offline, nav: Nav, d: LocalDownload, preset: String) {
    Notice.scope.launch {
        runCatching { o.library.add(itemOf(d), null, preset) }.onSuccess { began(o, nav) }.onFailure { Notice.show(said(it)) }
    }
}

private fun itemOf(d: LocalDownload) = Item(d.itemId, type = if (d.isEpisode) "episode" else "movie", title = d.title, seriesTitle = d.seriesTitle, seriesId = d.contentId.takeIf { d.isEpisode }, seasonNumber = d.season, episodeNumber = d.episode, year = d.year)

private fun nameOf(d: LocalDownload): String =
    if (d.isEpisode) listOfNotNull(d.episodeLabel, d.title.takeIf { it.isNotBlank() }).joinToString("  ").ifBlank { d.seriesTitle ?: "Episode" } else d.title.ifBlank { "Film" }

/** The bytes of each quality: the file's own, and about what a copy of [seconds] takes. Null where nobody knows. */
internal fun sizesOf(cap: DownloadCapability, whole: Long?, seconds: Double, presets: List<String> = OfflineRules.offered(cap)): List<Pair<String, Long?>> = presets.map { p ->
    val kbps = cap.options.firstOrNull { it.preset == p }?.kbps
    p to when {
        p == DownloadCapability.ORIGINAL -> whole
        // Never larger than the file it is made from.
        kbps != null && seconds > 0 -> OfflineRules.estimate(kbps, seconds).let { s -> whole?.let { minOf(it, s) } ?: s }
        else -> null
    }
}

/** The line of a quality: a plain name, then what it is and its size in small print, or how much room it lacks. */
internal fun sizeWords(cap: DownloadCapability, preset: String, bytes: Long?, room: Long, resolution: String? = null): String {
    val original = preset == DownloadCapability.ORIGINAL
    val size = bytes?.let { (if (original) "" else "about ") + OfflineRules.size(it) }
    val short = OfflineRules.short(bytes, room)?.let { "Needs ${OfflineRules.size(it)} more" }
    return qualityWord(preset, cap) + "\n" + (if (short != null) listOfNotNull(short, size) else listOfNotNull(size, OfflineRules.presetName(preset, cap), resolution?.takeIf { original && it.isNotBlank() })).joinToString(" · ")
}

/**
 * The sheet that asks for a quality. Its head says how much is free; a size that cannot fit is dim and says how
 * much it lacks, and the tick stands on the size chosen in Settings, or on the best one that fits.
 */
@Composable
private fun SizeSheet(title: String?, o: Offline, cap: DownloadCapability, sizes: List<Pair<String, Long?>>, resolution: String? = null, onPick: (String) -> Unit, room: String, onRoom: (() -> Unit)? = null, onClose: () -> Unit) {
    if (title == null) return
    val nav = LocalNav.current
    val key = room
    val room = remember(title) { o.library.room() }
    val free = remember(title) { o.library.free() }
    // Some room is kept clear for the device itself. Where that decides about a size, the line says so.
    val tight = sizes.any { (_, b) -> b != null && b > room && b <= free }
    val head = title.substringBefore('\n') + "\n" + listOfNotNull(title.substringAfter('\n', "").ifBlank { null }, OfflineRules.size(free) + " free" + if (tight) ", room for " + OfflineRules.size(room.coerceAtLeast(0)) else "").joinToString(" · ").let { l -> if (KidsMode.on && sizes.any { OfflineRules.short(it.second, room) != null }) "$l\nThis ${o.device} is nearly full. A grown-up can clear room." else l }
    val off = sizes.filter { OfflineRules.short(it.second, room) != null }.mapTo(HashSet()) { it.first }
    // Where something does not fit there is a way to make it fit: the downloads that can go, or with none the phone's own storage page.
    val settings = MakeRoom.settings
    val way: Pair<String, () -> Unit>? = when {
        // To clear room is to delete, which a child does not do: there the sheet says who can.
        off.isEmpty() || KidsMode.on -> null
        o.mine.isNotEmpty() -> "Choose downloads to delete." to { MakeRoom.start(key, onRoom); nav.open(Page.Place(Tab.Downloads)) }
        settings != null -> "Opens the ${o.device}’s storage settings." to settings
        else -> null
    }
    val kept = OfflineRules.size(OfflineRules.KEEP_FREE).replace(".0 GB", " GB") + " is kept free for this ${o.device}."
    ChoiceSheet(head, sizes.map { (p, b) -> p to sizeWords(cap, p, b, room, resolution) } + listOfNotNull(way?.let { MAKE_ROOM to "Make room\n$kept ${it.first}" }),
        OfflineRules.fitting(sizes, room, OfflineRules.preset(cap, o.book.settings.quality)), { if (it == MAKE_ROOM) way?.second?.invoke() else onPick(it) },
        off = off, icon = if (way == null) null else ({ k -> if (k == MAKE_ROOM) Icons.sparkle else null }), onClose = onClose)
}

private const val MAKE_ROOM = "make-room"

/**
 * From a size that does not fit to the downloads that can go, and back to the sizes. The page then
 * opens in Edit, with what has been watched ticked.
 */
object MakeRoom {
    /** Opens the device's storage page. The host sets it; null where the system has none to open. */
    var settings: (() -> Unit)? = null
    /** The sheet that asked, while the downloads are chosen. */
    internal var wanted by mutableStateOf<String?>(null)
        private set
    private var again: (() -> Unit)? = null
    private var back by mutableStateOf<String?>(null)

    internal fun start(key: String, onBack: (() -> Unit)?) { back = null; again = onBack; wanted = key }
    internal fun drop() { wanted = null; again = null }
    /** There is room now: the sheet that asked opens again. */
    internal fun made() { back = wanted; val then = again; drop(); then?.invoke() }

    /** Runs [open] when room was made for [key]. */
    @Composable
    internal fun Back(key: String, open: () -> Unit) = LaunchedEffect(back, key) { if (back == key) { back = null; open() } }
}

/** The word under that button. On its way it is how far it is, "42%"; a screen reader hears "Downloading" with it. */
internal fun downloadWord(o: Offline, id: String): String {
    val d = o.find(id) ?: return "Download"
    return when (d.stage) {
        Stage.Done -> "Downloaded"; Stage.Failed -> "Failed"; Stage.Paused -> "Paused"
        else -> if (d.bytes > 0) "${((o.live[d.key]?.done ?: d.done) * 100 / d.bytes).coerceIn(0, 99)}%" else "Waiting"
    }
}

/** The Download button on a film's page. It asks for the quality first, then shows how far the film is. */
@Composable
fun FilmDownload(item: Item, picked: String?, modifier: Modifier = Modifier) {
    val o = rememberOffline() ?: return
    val scope = rememberCoroutineScope()
    val env = LocalEnv.current
    val nav = LocalNav.current
    LaunchedEffect(item.id) { o.library.capability() }
    val d = o.find(item.id)
    val cap = o.capability
    var asking by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(false) }
    MakeRoom.Back(item.id) { asking = true }
    val version = item.versions.firstOrNull { it.fileId == picked } ?: item.versions.firstOrNull()
    if (d != null) {
        val live = o.live[d.key]
        // One box for the button and its list: a list counts as a child of the row it opens in, and would push the next button to a line of its own.
        Box(modifier) {
            WordButton(downloadWord(o, item.id), Modifier.fillMaxWidth(), label = spoken(d, live), onClick = { open = true }) { StageMark(d, live, 24.dp) }
            DownloadSheet(d.takeIf { open }, o, onPlay = { env.start(item, PlayRequest(item.id)) }) { open = false }
        }
        return
    }
    if (cap == null || !cap.usable || item.versions.isEmpty()) return
    Box(modifier) {
    WordButton("Download", Icons.download, Modifier.fillMaxWidth()) { asking = true }
    // The size comes first: a film is anything from 2 to 60 GB.
    SizeSheet(if (asking) "Download ${item.title}" else null, o, cap, sizesOf(cap, version?.fileSize?.takeIf { it > 0 }, item.totalSeconds), version?.resolution, onPick = { preset ->
        val no = o.library.misfit(version, preset, cap)
        if (no != null) Notice.show(plainReason(no, o.device, item.isEpisode, cap.converts, item.versions.size > 1))
        else scope.launch {
            // The version picked by hand, or the one this page lists first; a smaller copy is made from whichever the server likes.
            runCatching { o.library.add(item, version?.fileId.takeIf { picked != null || preset == DownloadCapability.ORIGINAL }, preset) }
                .onSuccess { began(o, nav) }.onFailure { Notice.show(said(it)) }
        }
    }, room = item.id) { asking = false }
    }
}

/** What a tap on Download says: that it began, or what it waits for. */
private fun started(o: Offline): String = when {
    // iOS ends an app's transfers when its owner swipes the app away. Opening it again goes on.
    o.library.systemMoves -> "Downloading. It goes on when you leave the app, but stops when you swipe the app away."
    else -> "Downloading. It goes on when you leave the app."
}

/** Says so. [words] are the server's own about what it left out. A download that waits for Wi-Fi has a button to the setting which holds it, but not for a child. */
private fun began(o: Offline, nav: Nav, words: String? = null) = when {
    words != null -> Notice.show(words)
    o.library.reach() != Net.Metered || !o.library.book.value.settings.wifiOnly -> Notice.show(started(o))
    KidsMode.on -> Notice.show("Waits for Wi-Fi")
    else -> Notice.offer("Waits for Wi-Fi", "Settings") { nav.open(Page.Settings("downloads", "Download on mobile data")) }
}

/**
 * The Download button of a series, and the Download line of a card's menu. The sheet opens at once and says that it asks; then come the
 * seasons of a series, or the sizes. With no answer it says so and offers to ask again.
 */
object DownloadAsk {
    var item by mutableStateOf<Item?>(null)
    /** All seasons were asked for already, or the season whose episodes are in view and so comes first. */
    private var all by mutableStateOf(false)
    private var first by mutableStateOf<Int?>(null)

    /** [first] is the season that stands first in the list; [all] asks for every season and no question which. */
    fun open(item: Item, first: Int? = null, all: Boolean = false) { this.first = first; this.all = all; this.item = item }

    /** A season or a series fills a device: in Kids mode a grown-up opens [act]. One film or one episode a child may fetch alone. */
    internal fun many(env: TouchEnv, act: () -> Unit) { if (KidsMode.on) GrownUps.ask(env, "It lets more than one episode download at once.", act) else act() }

    private class Found(val item: Item, val cap: DownloadCapability, val seasons: List<Season>)

    @Composable
    fun Sheet(of: Item) {
        val env = LocalEnv.current
        val o = rememberOffline() ?: return
        var found by remember(of.id) { mutableStateOf<Found?>(null) }
        var problem by remember(of.id) { mutableStateOf<String?>(null) }
        var round by remember(of.id) { mutableStateOf(0) }
        var season by remember(of.id) { mutableStateOf<Season?>(null) }
        var whole by remember(of.id) { mutableStateOf(all) }
        val nav = LocalNav.current
        var stay by remember { mutableStateOf(false) }
        LaunchedEffect(of.id, round) {
            problem = null
            try {
                val cap = o.library.capability() ?: throw SiloException(0, "Your server did not answer.")
                val id = of.detailTarget.takeIf { of.isSeries } ?: of.id
                val full = env.catalog.item(id)
                found = Found(full, cap, if (full.isSeries) env.catalog.seasons(id).sortedBy { if (it.isSpecials) 9999 else it.number } else emptyList())
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { problem = said(e) }
        }
        val f = found
        val name = f?.item?.title ?: of.seriesTitle?.takeIf { of.isEpisode } ?: of.title
        val main = f?.seasons.orEmpty().filter { !it.isSpecials && it.number > 0 }
        val s = if (whole) null else season ?: f?.seasons?.singleOrNull()
        // Of every season at once the episodes are read before the sizes too.
        val every = rememberLoad(f?.item?.id, whole) { if (f == null || !whole) null else main.associate { it.number to env.catalog.episodes(f.item.id, it.number) } }
        val series = (every.state as? Load.Done)?.value
        if (whole && f != null && series != null) {
            val left = series.values.flatten().filter { o.find(it.id) == null }
            LaunchedEffect(left.isEmpty()) { if (left.isEmpty()) { item = null; Notice.show("The whole series is here, or on its way") } }
            if (left.isNotEmpty()) SizeSheet("Download $name\n${countOf(left.size)} in ${main.size} seasons", o, f.cap, seasonSizes(f.cap, left), onPick = { bringAll(o, nav, f.item, series, it) },
                room = "ask:${of.id}", onRoom = { open(of, all = true) }) { item = null }
            return
        }
        val version = f?.item?.versions?.firstOrNull()
        // A season's size is that of its episodes, so they are read before the sizes are shown.
        val eps = rememberLoad(f?.item?.id, s?.number) { if (f == null || s == null) null else runCatching { env.catalog.episodes(f.item.id, s.number) }.getOrDefault(emptyList()) }
        val episodes = (eps.state as? Load.Done)?.value
        if (f != null && (!f.item.isSeries || s != null && episodes != null)) {
            val left = episodes.orEmpty().filter { o.find(it.id) == null }
            SizeSheet("Download $name" + (if (s != null) "\n" + seasonName(s) + (if (left.isEmpty()) "" else ", " + countOf(left.size)) else ""), o, f.cap,
                if (s == null) sizesOf(f.cap, version?.fileSize?.takeIf { it > 0 }, f.item.totalSeconds) else seasonSizes(f.cap, left), version?.resolution, onPick = { pick ->
                    if (s != null) Notice.scope.launch {
                        runCatching { o.library.addSeason(f.item, s.number, episodes.orEmpty().ifEmpty { env.catalog.episodes(f.item.id, s.number) }, pick) }
                            .onSuccess { began(o, nav, it) }.onFailure { e -> Notice.show(said(e)) }
                    } else {
                        val no = o.library.misfit(version, pick, f.cap)
                        if (no != null) Notice.show(plainReason(no, o.device, f.item.isEpisode, f.cap.converts, f.item.versions.size > 1))
                        else Notice.scope.launch {
                            runCatching { o.library.add(f.item, version?.fileId.takeIf { pick == DownloadCapability.ORIGINAL }, pick) }
                                .onSuccess { began(o, nav) }.onFailure { e -> Notice.show(said(e)) }
                        }
                    }
                }, room = "ask:${of.id}", onRoom = { open(of, first) }) { item = null }
            return
        }
        // One sheet from first to last: what is in it changes, the sheet stays.
        ChoiceSheet(
            "Download $name\n" + when {
                f == null -> problem ?: "Asking your server…"
                whole -> (every.state as? Load.Failed)?.message ?: "All seasons. Asking your server…"
                s == null -> "Which season?"
                else -> seasonName(s) + ". Asking your server…"
            },
            when {
                f == null -> if (problem == null) emptyList() else listOf("again" to "Try again")
                whole -> if (every.state is Load.Failed) listOf("again" to "Try again") else emptyList()
                s == null -> {
                    fun line(it: Season) = "s:${it.number}" to seasonName(it) + (if (it.episodeCount > 0) "\n" + countOf(it.episodeCount) else "")
                    val here = f.seasons.firstOrNull { it.number == first }
                    val sum = main.sumOf { it.episodeCount }
                    listOfNotNull(here?.let(::line), if (main.size > 1) ALL to (if (main.size == 2) "Both seasons" else "All ${main.size} seasons") + (if (sum > 0) "\n" + countOf(sum) else "") else null) + (f.seasons - setOfNotNull(here)).map(::line)
                }
                else -> emptyList()
            }, null,
            { pick -> stay = true; when { f == null -> round++; pick == ALL -> whole = true; pick == "again" -> every.retry(); else -> season = f.seasons.firstOrNull { "s:${it.number}" == pick } } },
        ) { if (stay) stay = false else item = null }
    }
}

private const val ALL = "all"

/** Every season of [series] that is not here, one after the other. It goes on when the page is left: half a series would be no answer to the question. */
private fun bringAll(o: Offline, nav: Nav, series: Item, all: Map<Int, List<Item>>, preset: String) {
    Notice.scope.launch {
        var words: String? = null
        for ((n, eps) in all) {
            if (eps.all { o.find(it.id) != null }) continue
            try { o.library.addSeason(series, n, eps, preset)?.let { words = it } }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            // What went before is on its way. The rest is not asked for in vain.
            catch (e: Exception) { Notice.show("Stopped at season $n. " + said(e)); return@launch }
        }
        began(o, nav, words)
    }
}

private fun countOf(n: Int) = "$n episode${if (n == 1) "" else "s"}"

/** What the [episodes] of a season take together, in each quality a whole season is offered in. */
private fun seasonSizes(cap: DownloadCapability, episodes: List<Item>): List<Pair<String, Long?>> {
    val whole = episodes.map { it.versions.firstOrNull()?.fileSize ?: 0 }.let { l -> if (l.isNotEmpty() && l.all { it > 0 }) l.sum() else null }
    return sizesOf(cap, whole, episodes.sumOf { it.totalSeconds }, OfflineRules.offered(cap).filter { cap.bulkQuality || it == DownloadCapability.ORIGINAL })
}

/** The button at the end of an episode's line. It uses the quality chosen in Settings, so a tap is enough. */
@Composable
fun EpisodeDownload(series: Item, e: Item) {
    val o = rememberOffline() ?: return
    val scope = rememberCoroutineScope()
    val env = LocalEnv.current
    val nav = LocalNav.current
    val d = o.find(e.id)
    var open by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    MakeRoom.Back(e.id) { asking = true }
    if (d == null && !o.usable) return
    val live = d?.let { o.live[it.key] }
    fun fetch(cap: DownloadCapability, preset: String) {
        val no = o.library.misfit(e.versions.firstOrNull(), preset, cap)
        if (no != null) Notice.show(plainReason(no, o.device, true, cap.converts, e.versions.size > 1))
        else scope.launch { runCatching { o.library.add(e, null, preset, series) }.onSuccess { began(o, nav) }.onFailure { Notice.show(said(it)) } }
    }
    IconButton(onClick = {
        if (d != null) open = true
        else o.capability?.let { cap ->
            val preset = OfflineRules.preset(cap, o.book.settings.quality)
            val size = seasonSizes(cap, listOf(e)).firstOrNull { it.first == preset }?.second
            // The usual size starts at once. One that does not fit asks first, with the sizes that do.
            if (OfflineRules.short(size, o.library.room()) != null) asking = true else fetch(cap, preset)
        }
    }, Modifier.semantics { contentDescription = if (d == null) "Download ${e.episodeLabel ?: e.title}" else "${e.episodeLabel ?: e.title}: ${spoken(d, live)}" }) {
        if (d == null) Icon(Icons.download, null, Modifier.size(22.dp), tint = G.inkDim) else StageMark(d, live, 22.dp)
    }
    DownloadSheet(d.takeIf { open }, o, onPlay = { env.start(e, PlayRequest(e.id)) }) { open = false }
    val cap = o.capability
    if (asking && cap != null) SizeSheet("Download ${e.episodeLabel ?: e.title}", o, cap, seasonSizes(cap, listOf(e)), onPick = { fetch(cap, it) }, room = e.id) { asking = false }
}

/** "Download Season 1", under the season's name. Gone once every episode is here or on its way. */
@Composable
internal fun rememberSeasonDownload(series: Item, season: Season, name: String, episodes: List<Item>): (() -> Unit)? {
    val o = rememberOffline() ?: return null
    val scope = rememberCoroutineScope()
    val nav = LocalNav.current
    LaunchedEffect(series.id) { o.library.capability() }
    val cap = o.capability ?: return null
    val left = episodes.filter { o.find(it.id) == null }
    if (!o.usable || !cap.season || left.isEmpty()) return null
    var asking by remember { mutableStateOf(false) }
    val room = "season:${series.id}:${season.number}"
    MakeRoom.Back(room) { asking = true }
    SizeSheet(if (asking) "Download $name\n${countOf(left.size)}" else null, o, cap, seasonSizes(cap, left), onPick = { preset ->
        scope.launch {
            runCatching { o.library.addSeason(series, season.number, episodes, preset) }
                .onSuccess { began(o, nav, it) }.onFailure { Notice.show(said(it)) }
        }
    }, room = room) { asking = false }
    val env = LocalEnv.current
    return { DownloadAsk.many(env) { asking = true } }
}

/** The same for every season of [series] at once. The sheet opens at once, and its episodes are asked for there. */
@Composable
internal fun rememberSeriesDownload(series: Item, seasons: List<Season>): (() -> Unit)? {
    val o = rememberOffline() ?: return null
    val cap = o.capability ?: return null
    if (!o.usable || !cap.season || seasons.count { it.number > 0 } < 2) return null
    val env = LocalEnv.current
    return { DownloadAsk.many(env) { DownloadAsk.open(series, all = true) } }
}

/** The Download button of a series: it asks for the season in view, [first], or all of them. */
@Composable
internal fun rememberSeriesButton(series: Item, first: Int?): (() -> Unit)? {
    val o = rememberOffline() ?: return null
    LaunchedEffect(series.id) { o.library.capability() }
    if (!series.isSeries || !o.usable || o.capability?.season != true) return null
    val env = LocalEnv.current
    return { DownloadAsk.many(env) { DownloadAsk.open(series, first) } }
}

// ---------- ready to watch ----------

/** What a child's pages and Simple mode's call the downloads. */
internal const val READY = "Ready to watch"

/** One card of that row: a film, or a series with the episodes of it that are here. [next] is what a tap plays. */
internal class Ready(val title: String, val items: List<LocalDownload>) {
    val next: LocalDownload = items.firstOrNull { it.progress != null } ?: items.firstOrNull { !it.watched } ?: items.first()
    val line: String get() = when {
        !next.isEpisode -> if (next.progress != null) "Resume" else "Film"
        items.size == 1 -> next.episodeLabel ?: "1 episode"
        else -> countOf(items.size)
    }
}

/** The downloads that are whole, the newest first, a series as one. */
internal fun readyOf(done: List<LocalDownload>): List<Ready> = done.groupBy { if (it.isEpisode) "s:" + it.contentId else it.key }.values
    .sortedByDescending { l -> l.maxOf { it.addedAt } }
    .map { l -> Ready(if (l.first().isEpisode) l.first().seriesTitle ?: "Series" else nameOf(l.first()), l.sortedWith(OfflineLibrary.ORDER)) }

/**
 * "Ready to watch": what is on this device and right for whoever watches. It needs no server, so it stands on the
 * page when nothing else does. A tap plays; a series with several episodes leads to them where [onSeries] can.
 */
@Composable
internal fun ReadyRow(modifier: Modifier = Modifier, card: Dp = 232.dp, edge: Dp = G.gutter, onSeries: ((LocalDownload, String) -> Unit)? = null, head: @Composable () -> Unit) {
    val env = LocalEnv.current
    val o = rememberOffline() ?: return
    val all = readyOf(o.ready)
    if (all.isEmpty()) return
    val shape = app.aurora.touch.design.rememberCut()
    Column(modifier) {
        head()
        Gap(h = 12.dp)
        androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = edge), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            items(all.size, key = { all[it].items.first().key }) { i ->
                val r = all[i]
                val d = r.next
                val art = remember(d.key, d.assets) { o.library.picture(d, "backdrop", "series_poster", "poster") }
                val several = if (r.items.size > 1) onSeries else null
                Column(Modifier.width(card).tap(r.title + ", " + r.line, null, if (several != null) "Open" else "Play") { if (several != null) several(d, r.title) else env.start(itemOf(d), PlayRequest(d.itemId)) }) {
                    Box(Modifier.fillMaxWidth().height(card * 0.5625f).clip(shape).background(G.surface)) {
                        Art(art?.let { "file://$it" }, r.title, Modifier.fillMaxSize())
                        Box(Modifier.align(Alignment.Center).size(48.dp).clip(CircleShape).background(G.main), contentAlignment = Alignment.Center) { Icon(if (several != null) Icons.layers else Icons.play, null, Modifier.size(28.dp), tint = G.onMain) }
                        if (several == null) d.progress?.let { ProgressLine(it, Modifier.align(Alignment.BottomCenter).padding(horizontal = 32.dp, vertical = 12.dp).fillMaxWidth(), height = 6.dp) }
                    }
                    Gap(h = 8.dp)
                    T(r.title, Type.title, maxLines = 2)
                    T(r.line, Type.fact, maxLines = 1)
                }
            }
        }
    }
}

// ---------- the page ----------

/** One line of the page: a film, or a series with its episodes. */
private class Shelf(val id: String, val title: String, val items: List<LocalDownload>, val series: Boolean) {
    val keys = items.map { it.key }
}

/**
 * Everything of this profile's on the device: films, and series with their episodes behind them,
 * with sizes, what is on its way at the top, and Edit to delete several at once. A tap plays, a
 * hold starts choosing. A tablet keeps the storage and the buttons in a pane of their own.
 */
@Composable
fun DownloadsScreen(width: Int, series: String? = null) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val o = rememberOffline()
    val scope = rememberCoroutineScope()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val chosen = remember { mutableStateListOf<String>() }
    var editing by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<String?>(null) }
    var pile by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(o?.library) { o?.library?.capability() }
    val all = o?.mine.orEmpty()
    val here = if (series == null) all else all.filter { it.isEpisode && it.contentId == series }
    // Someone came for room: Edit is open and what has been watched is ticked.
    LaunchedEffect(MakeRoom.wanted, here.isEmpty()) {
        if (MakeRoom.wanted != null && here.isNotEmpty() && !editing && !KidsMode.on) { editing = true; chosen.clear(); chosen += here.filter { it.watched && it.stage == Stage.Done }.map { it.key } }
    }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { if (nav.pages.none { it is Page.Downloaded || it == Page.Place(Tab.Downloads) }) MakeRoom.drop() } }
    LaunchedEffect(here.isEmpty()) { if (here.isEmpty()) editing = false; if (series != null && here.isEmpty()) nav.back() }

    fun play(d: LocalDownload) = env.start(itemOf(d), PlayRequest(d.itemId))
    fun toggle(keys: List<String>) { if (chosen.containsAll(keys)) chosen.removeAll(keys) else keys.filter { it !in chosen }.forEach { chosen += it } }
    fun choose(keys: List<String>) { if (KidsMode.on) return; haptic.choice(); if (!editing) { editing = true; chosen.clear() }; toggle(keys) }

    val name = if (series != null) here.firstOrNull()?.seriesTitle ?: "Series" else if (KidsMode.on) "Ready" else "Downloads"
    val edit: (@Composable RowScope.() -> Unit)? = if (here.isEmpty() || KidsMode.on) null else ({
        Box(Modifier.heightIn(min = 48.dp).tap(if (editing) "Cancel" else "Edit", null, "Open") { editing = !editing; chosen.clear(); MakeRoom.drop() }.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) { T(if (editing) "Cancel" else "Edit", Type.label, color = G.lit(G.accent)) }
    })
    // A child's page lists and plays. Nothing on it deletes, and nobody comes to it for room.
    val kids = KidsMode.on
    val every = here.map { it.key }
    val going = here.filter { it.key in chosen }
    /** One rule wherever it is asked for: one download goes at once, with Undo, and several are a decision, with the space they free. Undo follows both. */
    fun delete(l: List<LocalDownload>, of: String? = null) {
        if (o == null) return
        val n = l.size
        val size = OfflineRules.size(o.library.used(l))
        // For room: gone at once, for the sizes are read again when the sheet opens. So it always asks first, and names what goes.
        if (MakeRoom.wanted != null) return Ask.put(Ask.Question(if (n == 1) "Delete this download?" else "Delete $n downloads?",
            l.sortedWith(OfflineLibrary.ORDER).take(6).joinToString(", ") { if (it.isEpisode) listOfNotNull(it.seriesTitle, nameOf(it)).joinToString(" ") else nameOf(it) } + (if (n > 6) " and ${n - 6} more" else "") + ". This frees $size. The titles stay on your server.",
            listOf(Ask.Choice(if (n == 1) "Delete it, $size" else "Delete $n downloads, $size", danger = true) {
                Notice.scope.launch {
                    runCatching { o.library.remove(l.map { it.key }) }
                        .onSuccess { editing = false; chosen.clear(); nav.back(); MakeRoom.made(); Notice.show("$size free again") }
                        .onFailure { Notice.show("Couldn’t delete that. Try again.") }
                }
            })))
        fun gone() { editing = false; chosen.clear(); away(o, l.map { it.key }, (if (n == 1) "Deleted from this ${o.device}" else "$n downloads deleted") + ", $size free again") }
        if (n == 1) gone() else Ask.put(Ask.Question("Delete $n downloads" + (of?.let { " of $it" } ?: "") + "?", "This frees $size on this ${o.device}. The titles stay on your server.",
            listOf(Ask.Choice("Delete $n downloads, $size", danger = true) { gone() })))
    }
    // The buttons stand a clear step over the phone's bar.
    val sole: (@Composable () -> Unit)? = if (!editing || o == null || here.isEmpty() || KidsMode.on) null else ({
        Row(Modifier.fillMaxWidth().background(G.surface).padding(start = G.gutter, end = G.gutter, top = 12.dp, bottom = 12.dp + LocalFoot.current.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PillButton(if (chosen.containsAll(every)) "Select none" else "Select all", onClick = { toggle(every) })
            Spacer(Modifier.weight(1f))
            if (going.isNotEmpty()) PillButton("Delete ${going.size} · ${OfflineRules.size(o.library.used(going))}", primary = true, onClick = { delete(going) })
        }
    })
    SkyBox { Headed(name, back = series != null, end = edit, foot = sole) {
        if (o == null || here.isEmpty()) {
            EmptyNote(if (kids) "Nothing here yet" else "No downloads yet", when {
                kids -> "Films and series kept on this ${o?.device ?: "device"} show here, when they are right for you."
                o == null -> "The demo library has nothing to download."
                o.usable -> "Tap the download button on a film or an episode. It then plays on this ${o.device} with no connection."
                o.capability == null -> "Your server did not answer. Its films and episodes can be kept here once it does."
                else -> "Your server does not offer downloads to this account. Ask whoever runs it."
            }, icon = Icons.download)
            return@Headed
        }
        val shelves = if (series != null) here.sortedWith(OfflineLibrary.ORDER).map { Shelf(it.key, nameOf(it), listOf(it), false) } else here.groupBy { if (it.isEpisode) "s:" + it.contentId else it.key }
            .map { (id, l) -> Shelf(id, if (l.first().isEpisode) l.first().seriesTitle ?: "Series" else nameOf(l.first()), l.sortedWith(OfflineLibrary.ORDER), l.first().isEpisode) }
            // What is on its way or needs a hand first, then the newest.
            .sortedWith(compareBy<Shelf> { s -> if (s.items.any { it.stage != Stage.Done }) 0 else 1 }.thenByDescending { s -> s.items.maxOf { it.addedAt } })
        val offline = rememberNet(o.library) == Net.None
        val moving = here.filter { it.active }
        val stopped = here.filter { it.stage == Stage.Paused }
        val sum = "${OfflineRules.size(o.library.used(here))} on this ${o.device} · ${OfflineRules.size(o.library.free())} free"
        val paned = width >= 840 && !kids
        // The words and buttons over the list on a phone, beside it on a tablet.
        val top: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (offline) Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(G.rCard)).background(G.surfaceHi).padding(horizontal = 16.dp, vertical = 12.dp)) {
                    T("You are offline. These play without a connection.", Type.label, color = G.ink)
                }
                if (!paned && !kids) T(sum, Type.meta)
                if (editing && MakeRoom.wanted != null) T(if (here.any { it.watched && it.stage == Stage.Done }) "What you have watched is ticked." else "None of these is watched yet. Tick what can go.", Type.meta, color = G.ink)
                if (!editing && !kids && (moving.size > 1 || stopped.size > 1)) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (moving.size > 1) PillButton("Pause all", Icons.pause, onClick = { scope.launch { o.library.pause(moving.map { it.key }) } })
                    if (stopped.size > 1) PillButton("Resume all", Icons.download, onClick = { scope.launch { o.library.resume(stopped.map { it.key }) } })
                }
            }
        }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.weight(1f)) {
                if (paned) Column(Modifier.width(320.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = G.gutter, top = 8.dp, bottom = foot(24)), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    StorageBar(o)
                    top()
                }
                val room = if (paned) width - 320 else width
                // A few downloads fill a tablet's page with their pictures: one or two as wide ones, more as posters that share its height.
                val cols = if (room >= 720 && !(paned && shelves.size <= 2)) 2 else 1
                val tall = if (!paned || windowHigh() < 600 || series != null && cols > 1) null else ((windowHigh() - 150f) / ((shelves.size + cols - 1) / cols) - 20f).coerceAtMost(300f).takeIf { it > 160f }?.dp
                LazyVerticalGrid(GridCells.Fixed(cols), Modifier.weight(1f).fillMaxHeight(), contentPadding = PaddingValues(start = G.gutter - 8.dp, end = G.gutter - 8.dp, top = 4.dp, bottom = if (editing) 24.dp else foot(24)), verticalArrangement = Arrangement.spacedBy(4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!paned) item(key = "top", span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp)) { top() } }
                    items(shelves, key = { it.id }) { s ->
                        DownloadRow(s.title, s.items, s.series, o, inSeries = series != null, chosen = if (editing) chosen.containsAll(s.keys) else null, part = if (editing) s.keys.count { it in chosen } else 0, tall = tall, broad = cols == 1,
                            onMore = if (kids && (s.series || !s.items.single().theirs)) null else ({ if (s.series) pile = s.id else sheet = s.keys.single() }), onHold = if (kids) null else ({ choose(s.keys) })) {
                            val d = s.items.first()
                            when {
                                editing -> toggle(s.keys)
                                s.series -> nav.open(Page.Downloaded(d.contentId, s.title))
                                d.stage == Stage.Done -> play(d)
                                // A child is told why it does not play yet.
                                kids -> Notice.show(notYet(d, o))
                                else -> sheet = d.key
                            }
                        }
                    }
                    if (!paned && !editing && !kids) item(key = "storage", span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.padding(start = 8.dp, end = 8.dp, top = 16.dp)) { StorageBar(o) } }
                }
            }
        }
        val open = pile?.let { id -> shelves.firstOrNull { it.id == id } }
        if (open != null) {
            val run = open.items.filter { it.active }
            val rest = open.items.filter { it.stage == Stage.Paused || it.stage == Stage.Failed }
            val n = "${open.items.size} episode${if (open.items.size == 1) "" else "s"}"
            ChoiceSheet(open.title + "\n" + n, buildList<Pair<String, String>> {
                add("open" to "See the episodes")
                if (run.isNotEmpty()) add("pause" to "Pause " + if (run.size == 1) "the download" else "${run.size} downloads")
                if (rest.isNotEmpty()) add("resume" to "Go on with " + if (rest.size == 1) "the download" else "${rest.size} downloads")
                add("delete" to "Delete $n\n${OfflineRules.size(o.library.used(open.items))}")
            }, null, { pick ->
                when (pick) {
                    "open" -> nav.open(Page.Downloaded(open.items.first().contentId, open.title))
                    "pause" -> scope.launch { o.library.pause(run.map { it.key }) }
                    "resume" -> scope.launch { o.library.resume(rest.map { it.key }) }
                    "delete" -> delete(open.items, open.title)
                }
            }, icon = { k -> downloadIcon(k) }) { pile = null }
        }
    } }
    if (o != null) DownloadSheet(sheet?.let { k -> all.firstOrNull { it.key == k } }, o, onPlay = ::play) { sheet = null }
}

@Composable
private fun DownloadRow(title: String, items: List<LocalDownload>, series: Boolean, o: Offline, inSeries: Boolean, chosen: Boolean?, part: Int, tall: androidx.compose.ui.unit.Dp? = null, broad: Boolean = false, onMore: (() -> Unit)?, onHold: (() -> Unit)?, onTap: () -> Unit) {
    val d = items.first()
    val live = o.live[d.key]
    val busy = items.count { it.stage != Stage.Done }
    val smaller = if (!series && d.stage == Stage.Failed) smallerThan(d, o.capability) else emptyList()
    // Some of a series are ticked, not all: the row says how many, for Delete counts them.
    val some = chosen == false && part > 0
    val line = if (!series) lineOf(d, o, way = smaller.isEmpty()) else if (some) "$part of ${items.size} episodes ticked · ${OfflineRules.size(o.library.used(items))}" else listOfNotNull(
        "${items.size} episode${if (items.size == 1) "" else "s"}", OfflineRules.size(o.library.used(items)), if (busy > 0) "$busy on the way" else null,
    ).joinToString(" · ")
    val label = (if (series) "Open $title" else if (d.stage == Stage.Done) "Play $title" else title) + ". " + line
    var sizes by remember { mutableStateOf(false) }
    val nav = LocalNav.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(G.rCard)).then(if (chosen == true) Modifier.background(G.fill(0.12f)) else Modifier)
            .tap(label, onHold, onTap).then(if (chosen != null) Modifier.semantics { selected = chosen } else Modifier).padding(start = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (chosen != null) { Icon(if (chosen) Icons.checkCircle else if (some) Icons.minusCircle else Icons.circle, null, Modifier.size(24.dp), tint = if (chosen || some) G.accent else G.muted); Gap(w = 12.dp) }
        // An episode shows its still, a film and a series their poster.
        val art = remember(d.key, d.assets, tall != null && broad) { if (inSeries || tall != null && broad) o.library.picture(d, "backdrop", "poster") else if (d.isEpisode) o.library.picture(d, "series_poster", "poster") else o.library.picture(d, "poster", "backdrop") }
        Box((if (tall != null) Modifier.height(tall).aspectRatio(if (broad || inSeries) 16f / 9f else 2f / 3f) else if (inSeries) Modifier.width(128.dp).height(72.dp) else if (LocalRoomy.current) Modifier.width(96.dp).height(144.dp) else Modifier.width(72.dp).height(108.dp)).clip(RoundedCornerShape(G.rSmall))) {
            Art(art?.let { "file://$it" }, title, Modifier.fillMaxSize())
            if (chosen == null && !series && d.stage == Stage.Done) Box(Modifier.align(Alignment.Center).size(28.dp).background(Color(0x99000000), CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.play, null, Modifier.size(16.dp), tint = Color.White)
            }
            if (!series && d.stage == Stage.Done) d.progress?.let { ProgressLine(it, Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(8.dp)) }
        }
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            T(title, if (tall != null) Type.sheet else Type.label, color = G.ink, maxLines = 2)
            T(line, Type.caption, color = if (!series && d.stage == Stage.Failed) G.alert else G.inkDim, maxLines = 3)
            if (!series && d.watched) Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.check, null, Modifier.size(12.dp), tint = G.good); Gap(w = 4.dp); T("Watched", Type.caption, color = G.inkDim) }
            if (d.stage != Stage.Done && d.stage != Stage.Failed && !series && d.bytes > 0) ProgressLine((live?.done ?: d.done).toFloat() / d.bytes, Modifier.padding(top = 8.dp).fillMaxWidth(), onArt = false)
            if (chosen == null && onMore != null && smaller.isNotEmpty()) PillButton("Pick a smaller size", onClick = { sizes = true }, modifier = Modifier.padding(top = 8.dp), label = "Pick a smaller size for $title")
        }
        if (chosen == null && onMore != null) Box(Modifier.size(48.dp).tap("Options for $title", null, onMore), contentAlignment = Alignment.Center) { Icon(Icons.moreUp, null, Modifier.size(24.dp), tint = G.inkDim) }
    }
    if (sizes) ChoiceSheet("A smaller size\n$title", smaller.map { it to qualityWord(it, o.capability!!) + "\n" + sizeLine(it, d, o.capability!!) }, null, { askSmaller(o, nav, d, it) }) { sizes = false }
}

/** How the device's storage is shared out: the downloads and all else on it, as parts of the whole. What is left is free. */
internal class Shares(val downloads: Float, val other: Float)

internal fun sharesOf(used: Long, free: Long, whole: Long): Shares {
    val all = maxOf(whole, used + free)
    return if (all <= 0) Shares(0f, 0f) else Shares(used.toFloat() / all, (all - used - free).toFloat() / all)
}

/** How full the device is: the downloads, everything else on it, and what is free. */
@Composable
fun StorageBar(o: Offline) {
    val used = o.library.used(o.book.items)
    // The page counts this profile's alone: what the others keep here is said, or the two sums would not agree.
    val others = used - o.library.used(o.library.mine(o.book))
    val free = remember(o.book.items.size) { o.library.free() }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(G.rCard)).background(G.fill(0.05f)).padding(horizontal = 16.dp, vertical = 12.dp)) {
        T("Storage", Type.label, color = G.ink)
        Gap(h = 8.dp)
        val whole = remember(o.book.items.size) { o.library.whole() }
        val part = sharesOf(used, free, whole)
        Row(Modifier.fillMaxWidth().height(8.dp).clip(G.pill).background(G.fill(0.16f))) {
            // A little is still seen.
            if (part.downloads > 0f) Box(Modifier.weight(part.downloads.coerceAtLeast(0.01f)).fillMaxHeight().background(G.accent))
            if (part.other > 0f) Box(Modifier.weight(part.other).fillMaxHeight().background(G.muted))
            (1f - part.downloads - part.other).let { if (it > 0.001f) Spacer(Modifier.weight(it)) }
        }
        Gap(h = 8.dp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Share(G.accent, "Downloads", used, if (others > 0) ", of which other profiles ${OfflineRules.size(others)}" else "")
            if (part.other > 0f) Share(G.muted, "Other", (whole - used - free).coerceAtLeast(0))
            Share(G.fill(0.16f), "Free", free)
        }
        Gap(h = 4.dp)
        T("1 GB always stays free on this ${o.device}.", Type.caption, color = G.muted)
    }
}

/** One part of the storage bar by name: its colour, what it is and how much. */
@Composable
private fun Share(color: Color, name: String, bytes: Long, more: String = "") = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(8.dp).clip(CircleShape).background(color)); Gap(w = 4.dp); T("$name ${OfflineRules.size(bytes)}$more", Type.caption, color = G.inkDim, maxLines = 2)
}

/** Signing out needs the Silo password to come back from, and takes the downloads along: it always asks first. Returns what the button does. */
@Composable
fun rememberSignOut(): () -> Unit = rememberLeave(forgot = false).let { l -> { l(null) } }

/**
 * A way back for whoever forgot a PIN of this app's own: the screen lock or the Silo password proves who they are,
 * then a new PIN is chosen on the spot and [then] runs. Nothing is signed out. The demo has neither account nor downloads: it is left and begun again.
 */
@Composable
internal fun rememberForgotPin(simple: Boolean, then: () -> Unit = {}): () -> Unit {
    val env = LocalEnv.current
    val leave = rememberLeave(forgot = true)
    return { if (env.demo) leave(null) else Proof.forgot(env, simple, then) }
}

/** Asks, then signs out. With an address the question is about going over to that server, and sign-in opens on it. */
@Composable
internal fun rememberLeave(forgot: Boolean): (to: String?) -> Unit {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val o = rememberOffline()
    fun leave(to: String?) {
        Notice.scope.launch {
            RecentSearches.forget(env)
            if (env.demo) env.demo = false else { runCatching { env.offline?.removeAccount() }; runCatching { env.silo.logout() } }
            env.store.profile = null
            if (to != null) env.store.server = to
            nav.reset(Gate.SignIn)
            // Last of all, behind the closed door: nothing before this opens it.
            if (forgot) Prefs.clearPins()
        }
    }
    val clears = if (forgot) "Sign out, then sign in with your Silo password. That clears the PIN on this device." else null
    return { to ->
        val other = to?.let { "Go to ${it.substringAfter("://")}?" }
        if (!env.demo && o != null && o.book.items.isNotEmpty()) {
            val n = o.book.items.size
            Ask.put(Ask.Question(if (forgot) "Forgot the PIN?" else other ?: "Sign out and delete the downloads?",
                (clears ?: to?.let { "That is another server, so this signs you out." })?.let { "$it " }.orEmpty() + "$n download${if (n == 1) "" else "s"} on this ${o.device}, ${OfflineRules.size(o.library.used(o.book.items))} in all, ${if (n == 1) "belongs" else "belong"} to this account and ${if (n == 1) "goes" else "go"} with it.",
                listOf(Ask.Choice("Sign out", danger = true) { leave(to) })))
        } else if (!env.demo || forgot) Ask.put(Ask.Question(if (forgot) "Forgot the PIN?" else other ?: "Sign out?", clears ?: to?.let { "That is another server, so this signs you out here. Sign in there with your name and password." } ?: "You need your Silo name and password to come back.", listOf(Ask.Choice("Sign out", danger = true) { leave(to) })))
        else leave(to)
    }
}
