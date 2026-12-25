package app.aurora.touch

import app.aurora.touch.design.WordButton
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileDownloadDone
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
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
import app.aurora.touch.design.Gap
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.ProgressLine
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.design.tap
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Downloads as a screen sees them: the library, its book as it changes, and whether the server gives any. */
class Offline(val library: OfflineLibrary, val book: Book, val live: Map<String, Live>, private val tablet: Boolean) {
    val capability: DownloadCapability? get() = book.capability
    /** The server lets this account download. No button shows without it. */
    val usable: Boolean get() = capability?.usable == true
    val mine: List<LocalDownload> get() = library.mine(book).filter { Leaving[it.key] != true }
    /** Downloads have a place in the menus: there is something to get, or something here. */
    val shown: Boolean get() = usable || mine.isNotEmpty()
    fun find(id: String): LocalDownload? = library.find(id, book)?.takeIf { Leaving[it.key] != true }
    /** What the viewer holds, for sentences. */
    val device: String get() = if (tablet) "tablet" else "phone"
}

/** Downloads taken off the screen while Undo is still offered. The files go when it ends. */
private val Leaving = androidx.compose.runtime.mutableStateMapOf<String, Boolean>()

/** Takes downloads off this device, with five seconds to think again. */
private fun away(o: Offline, keys: List<String>, said: String) {
    keys.forEach { Leaving[it] = true }
    Notice.undoable(said, undo = { keys.forEach { Leaving -= it } }) { runCatching { o.library.remove(keys) }; keys.forEach { Leaving -= it } }
}

/**
 * Why a file does not play here, in words anyone knows. The shared core names the codec ("AV1
 * video"), which helps nobody hold a phone. [ways] are what the person can do about it.
 */
internal fun plainReason(text: String, device: String, episode: Boolean, smaller: Boolean, others: Boolean): String {
    val it = if (episode) "this episode's" else "this film's"
    val why = when {
        "sound" in text -> "This $device cannot play $it sound format."
        "cannot open" in text -> "This $device cannot open this kind of file."
        "cannot play" in text -> "This $device cannot play $it picture format."
        else -> return text
    }
    return why + " " + when {
        smaller && others -> "Pick a smaller size or another version."
        smaller -> "Pick a smaller size."
        others -> "Pick another version."
        else -> "Your server has no other copy of it."
    }
}

/** A download's line on the page, with a failure in plain words. */
private fun lineOf(d: LocalDownload, o: Offline): String {
    val line = OfflineRules.line(d, o.live[d.key])
    return if (d.stage == Stage.Failed && "This device cannot" in line) plainReason(line, o.device, d.isEpisode, o.capability?.converts == true, false) else line
}

/** The downloads of this app, or null in the demo library and where the app has none. */
@Composable
fun rememberOffline(): Offline? {
    val env = LocalEnv.current
    val library = env.offline ?: return null
    if (env.demo) return null
    val book by library.book.collectAsState()
    val live by library.live.collectAsState()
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
            Stage.Done -> Icon(Icons.Filled.FileDownloadDone, null, Modifier.size(size), tint = G.accent)
            Stage.Failed -> Icon(Icons.Filled.ErrorOutline, null, Modifier.size(size), tint = G.alert)
            // Still, not turning: a server can take an hour to make a file.
            Stage.Preparing, Stage.Queued, Stage.Transferring, Stage.Paused -> {
                CircularProgressIndicator({ if (d.stage == Stage.Preparing) d.made?.toFloat() ?: 0f else part }, Modifier.size(size), color = G.accent, strokeWidth = 2.5.dp, trackColor = Color(0x4DFFFFFF))
                Icon(if (d.stage == Stage.Paused) Icons.Filled.Pause else Icons.Filled.FileDownload, null, Modifier.size(size * 0.55f), tint = G.ink)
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
    if (d == null) return
    val options = buildList {
        if (d.stage == Stage.Done && onPlay != null) add("play" to if (d.progress != null) "Resume" else "Play")
        if (d.active) add("pause" to "Pause")
        if (d.stage == Stage.Paused) add("resume" to "Resume the download")
        if (d.stage == Stage.Failed || d.active && d.why != app.aurora.silo.offline.Why.None) add("resume" to "Try again")
        add("delete" to if (d.stage == Stage.Done) "Delete from this ${o.device}  ·  ${OfflineRules.size(d.bytes)}" else "Cancel the download")
    }
    ChoiceSheet(nameOf(d) + "\n" + lineOf(d, o), options, null, { pick ->
        when (pick) {
            "play" -> onPlay?.invoke(d)
            "pause" -> scope.launch { o.library.pause(listOf(d.key)) }
            "resume" -> scope.launch { o.library.resume(listOf(d.key)) }
            "delete" -> away(o, listOf(d.key), if (d.stage == Stage.Done) "Deleted from this ${o.device}" else "Download cancelled")
        }
    }, onClose)
}

private fun nameOf(d: LocalDownload): String =
    if (d.isEpisode) listOfNotNull(d.episodeLabel, d.title.takeIf { it.isNotBlank() }).joinToString("  ").ifBlank { d.seriesTitle ?: "Episode" } else d.title.ifBlank { "Film" }

/** The qualities to choose from, each with its size where one is known. */
private fun choices(cap: DownloadCapability, original: Version?, seconds: Double, presets: List<String> = OfflineRules.offered(cap)): List<Pair<String, String>> = presets.map { p ->
    val kbps = cap.options.firstOrNull { it.preset == p }?.kbps
    val size = when {
        p == DownloadCapability.ORIGINAL -> original?.fileSize?.takeIf { it > 0 }?.let { OfflineRules.size(it) }
        // Never larger than the file it is made from.
        kbps != null && seconds > 0 -> "about " + OfflineRules.size(OfflineRules.estimate(kbps, seconds).let { s -> original?.fileSize?.takeIf { it > 0 }?.let { minOf(it, s) } ?: s })
        else -> null
    }
    val what = if (p == DownloadCapability.ORIGINAL) original?.resolution?.takeIf { it.isNotBlank() } else null
    p to listOfNotNull(OfflineRules.presetName(p, cap), what, size).joinToString("  ·  ")
}

/** The Download button on a film's page. It asks for the quality first, then shows how far the film is. */
@Composable
fun FilmDownload(item: Item, picked: String?) {
    val o = rememberOffline() ?: return
    val scope = rememberCoroutineScope()
    val env = LocalEnv.current
    LaunchedEffect(item.id) { o.library.capability() }
    val d = o.find(item.id)
    val cap = o.capability
    var asking by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(false) }
    val version = item.versions.firstOrNull { it.fileId == picked } ?: item.versions.firstOrNull()
    if (d != null) {
        val live = o.live[d.key]
        WordButton(when (d.stage) { Stage.Done -> "Downloaded"; Stage.Failed -> "Failed"; Stage.Paused -> "Paused"; else -> "On its way" }, label = spoken(d, live), onClick = { open = true }) { StageMark(d, live, 24.dp) }
        DownloadSheet(d.takeIf { open }, o, onPlay = { env.start(item, PlayRequest(item.id)) }) { open = false }
        return
    }
    if (cap == null || !cap.usable || item.versions.isEmpty()) return
    WordButton("Download", Icons.Outlined.FileDownload) { asking = true }
    // The size comes first: a film is anything from 2 to 60 GB.
    ChoiceSheet(if (asking) "Download ${item.title}" else null, choices(cap, version, item.totalSeconds), OfflineRules.preset(cap, o.book.settings.quality), { preset ->
        val no = o.library.misfit(version, preset, cap)
        if (no != null) Notice.show(plainReason(no, o.device, item.isEpisode, cap.converts, item.versions.size > 1))
        else scope.launch {
            // The version picked by hand, or the one this page lists first; a smaller copy is made from whichever the server likes.
            runCatching { o.library.add(item, version?.fileId.takeIf { picked != null || preset == DownloadCapability.ORIGINAL }, preset) }
                .onSuccess { Notice.show(started(o)) }.onFailure { Notice.show(said(it)) }
        }
    }) { asking = false }
}

/** What a tap on Download says: that it began, or what it waits for. */
private fun started(o: Offline): String = when {
    o.library.reach() == Net.Metered && o.library.book.value.settings.wifiOnly -> "Waits for Wi-Fi. Settings, Downloads changes this."
    // iOS ends an app's transfers when its owner swipes the app away. Opening it again goes on.
    o.library.systemMoves -> "Downloading. It goes on when you leave the app, but stops when you swipe the app away."
    else -> "Downloading. It goes on when you leave the app."
}

/** The Download line of a card's menu: the title is read first, for its files, then the size is asked. */
object DownloadAsk {
    var item by mutableStateOf<Item?>(null)

    @Composable
    fun Sheet(of: Item) {
        val env = LocalEnv.current
        val o = rememberOffline() ?: return
        var full by remember(of.id) { mutableStateOf<Item?>(null) }
        LaunchedEffect(of.id) {
            o.library.capability()
            runCatching { env.catalog.item(of.id) }.onSuccess { full = it }.onFailure { item = null; Notice.show(said(it)) }
        }
        val it = full ?: return
        val cap = o.capability ?: return
        val version = it.versions.firstOrNull()
        ChoiceSheet("Download ${it.title}", choices(cap, version, it.totalSeconds), OfflineRules.preset(cap, o.book.settings.quality), { preset ->
            val no = o.library.misfit(version, preset, cap)
            if (no != null) Notice.show(plainReason(no, o.device, it.isEpisode, cap.converts, it.versions.size > 1))
            else Notice.scope.launch {
                runCatching { o.library.add(it, version?.fileId.takeIf { preset == DownloadCapability.ORIGINAL }, preset) }
                    .onSuccess { Notice.show(started(o)) }.onFailure { e -> Notice.show(said(e)) }
            }
        }) { item = null }
    }
}

/** The button at the end of an episode's line. It uses the quality chosen in Settings, so a tap is enough. */
@Composable
fun EpisodeDownload(series: Item, e: Item) {
    val o = rememberOffline() ?: return
    val scope = rememberCoroutineScope()
    val env = LocalEnv.current
    val d = o.find(e.id)
    var open by remember { mutableStateOf(false) }
    if (d == null && !o.usable) return
    val live = d?.let { o.live[it.key] }
    IconButton(onClick = {
        if (d != null) open = true
        else o.capability?.let { cap ->
            val preset = OfflineRules.preset(cap, o.book.settings.quality)
            val no = o.library.misfit(e.versions.firstOrNull(), preset, cap)
            if (no != null) Notice.show(plainReason(no, o.device, true, cap.converts, e.versions.size > 1))
            else scope.launch { runCatching { o.library.add(e, null, preset, series) }.onSuccess { Notice.show(started(o)) }.onFailure { Notice.show(said(it)) } }
        }
    }, Modifier.semantics { contentDescription = if (d == null) "Download ${e.episodeLabel ?: e.title}" else "${e.episodeLabel ?: e.title}: ${spoken(d, live)}" }) {
        if (d == null) Icon(Icons.Filled.FileDownload, null, Modifier.size(22.dp), tint = G.inkDim) else StageMark(d, live, 22.dp)
    }
    DownloadSheet(d.takeIf { open }, o, onPlay = { env.start(e, PlayRequest(e.id)) }) { open = false }
}

/** "Download Season 1", under the season's name. Gone once every episode is here or on its way. */
@Composable
fun SeasonDownload(series: Item, season: Season, name: String, episodes: List<Item>) {
    val o = rememberOffline() ?: return
    val scope = rememberCoroutineScope()
    LaunchedEffect(series.id) { o.library.capability() }
    val cap = o.capability ?: return
    val left = episodes.filter { o.find(it.id) == null }
    if (!o.usable || !cap.season || left.isEmpty()) return
    var asking by remember { mutableStateOf(false) }
    Box(Modifier.height(44.dp).clickable(role = Role.Button) { asking = true }.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        T("Download $name", Type.caption, color = G.inkDim)
    }
    val presets = OfflineRules.offered(cap).filter { cap.bulkQuality || it == DownloadCapability.ORIGINAL }
    val seconds = left.sumOf { it.totalSeconds }
    val whole = left.map { it.versions.firstOrNull()?.fileSize ?: 0 }.let { l -> if (l.all { it > 0 }) l.sum() else 0L }
    val many = "${left.size} episode${if (left.size == 1) "" else "s"}"
    ChoiceSheet(if (asking) "Download $name\n$many" else null, choices(cap, Version("", fileSize = whole), seconds, presets), OfflineRules.preset(cap, o.book.settings.quality), { preset ->
        scope.launch {
            runCatching { o.library.addSeason(series, season.number, episodes, preset) }
                .onSuccess { Notice.show(it ?: started(o)) }.onFailure { Notice.show(said(it)) }
        }
    }) { asking = false }
}

// ---------- the page ----------

/** One line of the page: a film, or a series with its episodes. */
private class Shelf(val id: String, val title: String, val items: List<LocalDownload>, val series: Boolean)

/**
 * Everything of this profile's on the device: films, and series with their episodes behind them,
 * with sizes, what is on its way at the top, and Edit to delete several at once. A tap plays.
 */
@Composable
fun DownloadsScreen(width: Int, series: String? = null) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val o = rememberOffline()
    val scope = rememberCoroutineScope()
    val chosen = remember { mutableStateListOf<String>() }
    var editing by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(o?.library) { o?.library?.capability() }
    val all = o?.mine.orEmpty()
    val here = if (series == null) all else all.filter { it.isEpisode && it.contentId == series }
    LaunchedEffect(here.isEmpty()) { if (here.isEmpty()) editing = false; if (series != null && here.isEmpty()) nav.back() }

    fun play(d: LocalDownload) {
        env.start(Item(d.itemId, type = if (d.isEpisode) "episode" else "movie", title = d.title, seriesTitle = d.seriesTitle, seasonNumber = d.season, episodeNumber = d.episode), PlayRequest(d.itemId))
    }
    fun toggle(keys: List<String>) { if (chosen.containsAll(keys)) chosen.removeAll(keys) else keys.filter { it !in chosen }.forEach { chosen += it } }

    SkyBox { Column(Modifier.fillMaxSize()) {
        if (series != null || LocalAsPage.current) BackBar("") else Spacer(Modifier.windowInsetsPadding(WindowInsets.statusBars).height(12.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = G.gutter), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T(if (series != null) here.firstOrNull()?.seriesTitle ?: "Series" else "Downloads", Type.page, maxLines = 2)
                if (o != null && here.isNotEmpty()) T("${OfflineRules.size(o.library.used(here))} on this ${o.device}  ·  ${OfflineRules.size(o.library.free())} free", Type.meta)
            }
            if (here.isNotEmpty()) TextButton(onClick = { editing = !editing; chosen.clear() }) { T(if (editing) "Cancel" else "Edit", Type.label, color = G.accent) }
        }
        Gap(h = 12.dp)
        if (o != null && here.isNotEmpty() && rememberNet(o.library) == Net.None) {
            Box(Modifier.padding(horizontal = G.gutter).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(G.surfaceHi).padding(horizontal = 14.dp, vertical = 10.dp)) {
                T("You are offline. These play without a connection.", Type.label, color = G.ink)
            }
            Gap(h = 10.dp)
        }
        if (o == null || here.isEmpty()) {
            EmptyNote("No downloads yet", when {
                o == null -> "The demo library has nothing to download."
                o.usable -> "Tap the download button on a film or an episode. It then plays on this ${o.device} with no connection."
                o.capability == null -> "Your server did not answer. Its films and episodes can be kept here once it does."
                else -> "Your server does not offer downloads to this account. Ask whoever runs it."
            })
            return@Column
        }
        val shelves = if (series != null) here.sortedWith(OfflineLibrary.ORDER).map { Shelf(it.key, nameOf(it), listOf(it), false) } else here.groupBy { if (it.isEpisode) "s:" + it.contentId else it.key }
            .map { (id, l) -> Shelf(id, if (l.first().isEpisode) l.first().seriesTitle ?: "Series" else nameOf(l.first()), l.sortedWith(OfflineLibrary.ORDER), l.first().isEpisode) }
            // What is on its way or needs a hand first, then the newest.
            .sortedWith(compareBy<Shelf> { s -> if (s.items.any { it.stage != Stage.Done }) 0 else 1 }.thenByDescending { s -> s.items.maxOf { it.addedAt } })
        LazyColumn(Modifier.weight(1f).widthIn(max = 840.dp), contentPadding = PaddingValues(bottom = if (editing) 24.dp else foot())) {
            items(shelves, key = { it.id }) { s ->
                val keys = s.items.map { it.key }
                DownloadRow(s.title, s.items, s.series, o, inSeries = series != null, chosen = if (editing) chosen.containsAll(keys) else null,
                    onMore = { sheet = keys.single() }) {
                    val d = s.items.first()
                    when {
                        editing -> toggle(keys)
                        s.series -> nav.open(Page.Downloaded(d.contentId, s.title))
                        d.stage == Stage.Done -> play(d)
                        else -> sheet = d.key
                    }
                }
            }
        }
        if (editing) Row(Modifier.fillMaxWidth().background(G.surface).padding(horizontal = G.gutter, vertical = 10.dp).padding(bottom = LocalFoot.current.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            val every = here.map { it.key }
            PillButton(if (chosen.containsAll(every)) "Select none" else "Select all", onClick = { toggle(every) })
            Spacer(Modifier.weight(1f))
            val going = here.filter { it.key in chosen }
            if (going.isNotEmpty()) PillButton("Delete ${going.size}  ·  ${OfflineRules.size(o.library.used(going))}", primary = true, onClick = {
                val keys = going.map { it.key }
                val size = OfflineRules.size(o.library.used(going))
                fun gone() { editing = false; chosen.clear(); away(o, keys, if (keys.size == 1) "Deleted from this ${o.device}" else "${keys.size} downloads deleted") }
                // One is quickly undone. Many are a decision.
                if (keys.size == 1) gone() else Ask.put(Ask.Question("Delete ${keys.size} downloads?", "This frees $size on this ${o.device}. The titles stay on your server.",
                    listOf(Ask.Choice("Delete ${keys.size} downloads", danger = true) { gone() })))
            })
        }
    } }
    if (o != null) DownloadSheet(sheet?.let { k -> all.firstOrNull { it.key == k } }, o, onPlay = ::play) { sheet = null }
}

@Composable
private fun DownloadRow(title: String, items: List<LocalDownload>, series: Boolean, o: Offline, inSeries: Boolean, chosen: Boolean?, onMore: () -> Unit, onTap: () -> Unit) {
    val d = items.first()
    val live = o.live[d.key]
    val busy = items.count { it.stage != Stage.Done }
    val line = if (!series) lineOf(d, o) else listOfNotNull(
        "${items.size} episode${if (items.size == 1) "" else "s"}", OfflineRules.size(o.library.used(items)), if (busy > 0) "$busy on the way" else null,
    ).joinToString(" · ")
    val label = (if (series) "Open $title" else if (d.stage == Stage.Done) "Play $title" else title) + ". " + line
    Row(
        Modifier.fillMaxWidth().tap(label, null, onTap).then(if (chosen != null) Modifier.semantics { selected = chosen } else Modifier).padding(horizontal = G.gutter, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (chosen != null) { Icon(if (chosen) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked, null, Modifier.size(24.dp), tint = if (chosen) G.accent else G.muted); Gap(w = 12.dp) }
        // An episode shows its still, a film and a series their poster.
        val art = remember(d.key, d.assets) { if (inSeries) o.library.picture(d, "backdrop", "poster") else if (d.isEpisode) o.library.picture(d, "series_poster", "poster") else o.library.picture(d, "poster", "backdrop") }
        Box((if (inSeries) Modifier.width(112.dp).height(63.dp) else Modifier.width(60.dp).height(90.dp)).clip(RoundedCornerShape(6.dp))) {
            Art(art?.let { "file://$it" }, title, Modifier.fillMaxSize())
            if (chosen == null && !series && d.stage == Stage.Done) Box(Modifier.align(Alignment.Center).size(28.dp).background(Color(0x99000000), CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.PlayArrow, null, Modifier.size(16.dp), tint = Color.White)
            }
            if (!series && d.stage == Stage.Done) d.progress?.let { ProgressLine(it, Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(4.dp)) }
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            T(title, Type.label, color = G.ink, maxLines = 2)
            T(line, Type.caption, color = if (!series && d.stage == Stage.Failed) G.alert else G.inkDim, maxLines = 3)
            if (!series && d.watched) Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Filled.Check, null, Modifier.size(12.dp), tint = G.good); Gap(w = 4.dp); T("Watched", Type.caption, color = G.inkDim) }
            if (d.stage != Stage.Done && d.stage != Stage.Failed && !series && d.bytes > 0) ProgressLine((live?.done ?: d.done).toFloat() / d.bytes, Modifier.padding(top = 6.dp).fillMaxWidth())
        }
        if (chosen == null && !series) IconButton(onClick = onMore, Modifier.semantics { contentDescription = "Options for $title" }) { Icon(Icons.Filled.MoreVert, null, tint = G.inkDim) }
    }
}

/** How full the device is: this profile's downloads against what is free. */
@Composable
fun StorageBar(o: Offline) {
    val used = o.library.used(o.book.items)
    val free = remember(o.book.items.size) { o.library.free() }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0x0DF5F5F2)).padding(horizontal = 14.dp, vertical = 12.dp)) {
        T("Storage", Type.label, color = G.ink)
        Gap(h = 8.dp)
        ProgressLine(if (used + free > 0) (used.toFloat() / (used + free)) else 0f, Modifier.fillMaxWidth(), height = 6.dp)
        Gap(h = 6.dp)
        T("Downloads take ${OfflineRules.size(used)}. ${OfflineRules.size(free)} is free on this ${o.device}. 1 GB always stays free.", Type.caption, color = G.muted)
    }
}

/** Signing out takes the downloads along, so it asks first when there are any. Returns what the button does. */
@Composable
fun rememberSignOut(): () -> Unit {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val o = rememberOffline()
    fun leave() {
        scope.launch {
            if (env.demo) env.demo = false else { runCatching { env.offline?.removeAccount() }; runCatching { env.silo.logout() } }
            env.store.profile = null; nav.reset(Gate.SignIn)
        }
    }
    return {
        if (!env.demo && o != null && o.book.items.isNotEmpty()) {
            val n = o.book.items.size
            Ask.put(Ask.Question("Sign out and delete the downloads?",
                "$n download${if (n == 1) "" else "s"} on this ${o.device}, ${OfflineRules.size(o.library.used(o.book.items))} in all, ${if (n == 1) "belongs" else "belong"} to this account and ${if (n == 1) "goes" else "go"} with it.",
                listOf(Ask.Choice("Sign out", danger = true) { leave() })))
        } else leave()
    }
}
