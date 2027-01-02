package app.aurora.tv.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.aurora.silo.Cues
import app.aurora.silo.Item
import app.aurora.silo.lounge.DemoLines
import app.aurora.silo.lounge.Moment
import app.aurora.silo.lounge.Moments
import app.aurora.silo.lounge.QuoteLine
import app.aurora.silo.lounge.Quotes
import app.aurora.tv.LocalGraph
import app.aurora.tv.Settings
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.screens.PhoneTyping
import app.aurora.tv.ui.screens.SearchField
import app.aurora.tv.ui.screens.SearchKeys
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/**
 * The saved moments of the profile in use. They are kept on this television: Silo's settings take only the keys the
 * server knows, so they do not follow the profile to a phone.
 */
internal object MomentBook {
    private var read: String? = null
    private var held: List<Moment> = emptyList()

    /** All of them. Read as state: a page which shows them is drawn anew when one is saved. */
    fun all(s: Settings): List<Moment> {
        val raw = s.momentsSaved
        if (raw != read) { read = raw; held = Moments.decode(raw) }
        return held
    }

    private fun keep(s: Settings, all: List<Moment>) { s.momentsSaved = Moments.encode(all) }

    /** Saves the place [at] of [item]. The moment, and whether that second was saved before. */
    fun save(s: Settings, item: Item, at: Double, now: Long = System.currentTimeMillis()): Pair<Moment, Boolean> {
        val m = Moments.of(item, at, now)
        val was = all(s).firstOrNull { it.id == m.id }
        keep(s, Moments.add(all(s), m))
        return (was ?: m) to (was != null)
    }

    fun remove(s: Settings, id: String) = keep(s, Moments.remove(all(s), id))
    fun rename(s: Settings, id: String, name: String) = keep(s, Moments.rename(all(s), id, name))
}

/** The word on the bar's button for moments and lines, or null where neither is offered: switched off, in Simple mode, or on a channel. */
@Composable
internal fun placesWord(channel: Boolean): String? {
    val s = LocalGraph.current.settings
    return when {
        channel || s.simpleMode -> null
        s.moments -> MOMENTS
        s.findLines -> Quotes.TITLE
        else -> null
    }
}
internal const val MOMENTS = "Moments"

/** A tick on the time line for each saved moment of what plays. */
internal fun DrawScope.momentTicks(s: Settings, itemId: String, dur: Double, y: Float, thick: Float, at: (Float) -> Float) {
    if (!s.moments || dur <= 0) return
    Moments.ticks(MomentBook.all(s), itemId, dur).forEach { f ->
        val x = at(f)
        drawLine(G.onArt, Offset(x, y - thick / 2 - 4.dp.toPx()), Offset(x, y + thick / 2 + 4.dp.toPx()), 2.dp.toPx())
    }
}

/** Goes to [to] by the viewer's own choice: the way back stands for a few seconds after a far jump. */
internal fun PlayerModel.goTo(to: Double) {
    val from = srcPos()
    panel = Panel.None
    jumped(from, to)
    if (seekSource(to)) refocus = scrubFocus
    showControls()
}

/** The sheet of the Moments button, or the search through the lines. */
@Composable
internal fun PlaceSheets(m: PlayerModel, w: Item) {
    val s = m.settings
    if (m.panel == Panel.Quotes || !s.moments) QuotesPanel(m, w, fromSheet = s.moments)
    else MomentsSheet(m, w)
}

@Composable
private fun MomentsSheet(m: PlayerModel, w: Item) {
    val s = m.settings
    val first = remember { FocusRequester() }
    val mine = Moments.ofItem(MomentBook.all(s), w.id)
    val state = rememberLazyListState()
    PlayerSheet(SHEET_H, bleed = ROW_BLEED) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight().focusRestorer(first).focusGroup(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Head(MOMENTS)
                SheetRow(Moments.SAVE, Moments.propose(m.srcPos()), icon = Icons.bookmark, fr = first) {
                    val (saved, again) = MomentBook.save(s, w, m.srcPos())
                    Toast.show(Moments.saved(saved, again)); m.touch()
                }
                if (s.findLines) SheetRow(Quotes.TITLE, "Search what was said", opens = true, icon = Icons.search) { m.panel = Panel.Quotes; m.touch() }
            }
            Column(Modifier.weight(2f).fillMaxHeight().focusGroup()) {
                Head(if (w.isEpisode) "In this episode" else "In this film")
                if (mine.isEmpty()) T("Nothing saved here yet. A saved moment shows as a tick on the time line, and on the Moments page in the Lounge.", Type.meta, Modifier.padding(start = ROW_BLEED, end = G.safeX), color = G.inkDim, maxLines = 3)
                LazyColumn(Modifier.meltsAtFoot(state), state = state, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    items(mine.size, key = { mine[it].id }) { i ->
                        val one = mine[i]
                        SheetRow(one.name, value = Moments.clock(one.at), spoken = "${one.name}, at ${Moments.clock(one.at)}") { m.goTo(Moments.startAt(one)) }
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) { first.focusSoon() }
}

@Composable
private fun Head(text: String) { T(text, Type.title, Modifier.padding(start = ROW_BLEED), maxLines = 1); Gap(h = 8.dp) }

/** What the search has to read. */
private sealed interface LinesState {
    data object Loading : LinesState
    data object NoText : LinesState
    data object Failed : LinesState
    class Ready(val lines: List<QuoteLine>) : LinesState
}

/** For tests: a film whose subtitles hold no words. */
internal object QuoteLines { @androidx.annotation.VisibleForTesting var none = false }

/** The lines of the subtitle to search, fetched on their own connection. The film never waits for them. */
private suspend fun PlayerModel.readLines(w: Item): LinesState {
    if (QuoteLines.none) return LinesState.NoText
    if (graph.demo) return LinesState.Ready(DemoLines.of(w, srcDuration()))
    val inv = started?.plan?.subtitle?.inventory.orEmpty()
    val track = Quotes.pick(inv, subtitle, listOf(profile?.subtitleLanguage)) ?: return LinesState.NoText
    val url = graph.playback.streamUrl(track.url ?: return LinesState.NoText)
    val text = withContext(Dispatchers.IO) {
        runCatching {
            graph.http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                if (!r.isSuccessful) null else r.body.source().let { src -> src.request(SidecarText.MAX_BYTES + 1); if (src.buffer.size > SidecarText.MAX_BYTES) null else src.readUtf8() }
            }
        }.getOrNull()
    } ?: return LinesState.Failed
    val lines = withContext(Dispatchers.Default) { Quotes.lines(Cues.read(text)) }
    return if (lines.isEmpty()) LinesState.Failed else LinesState.Ready(lines)
}

/**
 * Find a line: the letters on the left, what was said on the right. The film waits while somebody types. Lines still
 * to come are spoilers, and stand behind one row which says how many there are.
 */
@Composable
private fun QuotesPanel(m: PlayerModel, w: Item, fromSheet: Boolean) {
    val firstKey = remember { FocusRequester() }
    val firstLine = remember { FocusRequester() }
    val picker = remember { FocusRequester() }
    var query by remember { mutableStateOf("") }
    var later by remember { mutableStateOf(false) }
    var state by remember { mutableStateOf<LinesState>(LinesState.Loading) }
    val now = remember { m.srcPos() }
    // The film waits, and plays on from wherever this page leaves it.
    DisposableEffect(Unit) {
        val played = m.engine?.let { it.playing || it.waiting } == true
        if (played) m.engine?.pause()
        onDispose { if (played) m.engine?.play() }
    }
    LaunchedEffect(Unit) { state = m.readLines(w) }
    LaunchedEffect(query) { later = false }
    val laterFirst = remember { FocusRequester() }
    LaunchedEffect(later) { if (later) laterFirst.focusSoon() }
    val ready = state as? LinesState.Ready
    val found = remember(ready, query) { ready?.let { Quotes.search(it.lines, query, now) } }

    Box(Modifier.fillMaxSize().background(G.ground.copy(alpha = 0.94f))) {
        Row(Modifier.fillMaxSize().padding(top = G.safeTop + 8.dp, end = G.safeX, bottom = G.safeBottom)) {
            Column(Modifier.padding(start = G.contentX).width(260.dp).focusGroup()) {
                T(Quotes.TITLE, Type.title, maxLines = 1)
                Gap(h = 12.dp)
                if (state !is LinesState.NoText) {
                    SearchField(query, Quotes.HINT)
                    Gap(h = 12.dp)
                    SearchKeys(onKey = { if (query.length < 40) query += it }, onDelete = { query = query.dropLast(1) }, onClear = { query = "" }, first = firstKey)
                    Gap(h = 12.dp)
                    PhoneTyping { query = it.take(40) }
                }
            }
            Gap(w = 32.dp)
            Column(Modifier.weight(1f).fillMaxHeight().semantics { liveRegion = LiveRegionMode.Polite }) {
                when (val st = state) {
                    LinesState.Loading -> Row(verticalAlignment = Alignment.CenterVertically) { Spinner(20.dp); Gap(w = 12.dp); T(Quotes.LOADING, Type.body, color = G.inkDim) }
                    LinesState.Failed -> T(Quotes.FAILED, Type.body, color = G.inkDim, maxLines = 3)
                    LinesState.NoText -> {
                        T(Quotes.NEEDS, Type.title, maxLines = 2)
                        Gap(h = 8.dp)
                        T(Quotes.NEEDS_MORE, Type.body, color = G.inkDim, maxLines = 4)
                        Gap(h = 16.dp)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (m.hasTracks) PillButton("Sound and subtitles", Icons.subtitles, onClick = { m.panel = Panel.Audio; m.touch() }, focusRequester = picker)
                            PillButton("Close", onClick = { m.closePanel() }, focusRequester = if (m.hasTracks) null else picker)
                        }
                        LaunchedEffect(Unit) { picker.focusSoon() }
                    }
                    is LinesState.Ready -> {
                        val f = found
                        val list = rememberLazyListState()
                        if (f == null || f.none) T(if (query.isBlank()) "Nothing has been said yet. Type a few letters to search the whole ${if (w.isEpisode) "episode" else "film"}." else Quotes.NOTHING, Type.body, color = G.inkDim, maxLines = 3)
                        else {
                            T(if (query.isBlank()) "Said last" else "Said so far", Type.label, Modifier.padding(start = ROW_BLEED), color = G.inkDim, maxLines = 1)
                            Gap(h = 8.dp)
                            LazyColumn(Modifier.meltsAtFoot(list), state = list, verticalArrangement = Arrangement.spacedBy(2.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                                if (f.before.isEmpty()) item("none") { T("Not said yet.", Type.meta, Modifier.padding(horizontal = ROW_BLEED, vertical = 8.dp), color = G.inkDim) }
                                items(f.before.size, key = { "b${f.before[it].at}" }) { i -> LineRow(f.before[i], if (i == 0) firstLine else null) { m.goTo(Quotes.jumpTo(it)) } }
                                if (f.later.isNotEmpty() && !later) item("more") {
                                    SheetRow(Quotes.laterLabel(f.later.size, w.isEpisode), icon = Icons.chevronDown, fr = if (f.before.isEmpty()) firstLine else null) { later = true }
                                }
                                if (later) {
                                    // What comes later stands under its own heading, and the first of it takes the focus the opened line gave up.
                                    item("later") { T(Quotes.laterLabel(f.later.size, w.isEpisode), Type.label, Modifier.padding(start = ROW_BLEED, top = 12.dp, bottom = 4.dp), color = G.inkDim, maxLines = 1) }
                                    items(f.later.size, key = { "l${f.later[it].at}" }) { i -> LineRow(f.later[i], if (i == 0) laterFirst else null) { m.goTo(Quotes.jumpTo(it)) } }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(state is LinesState.NoText) { if (state !is LinesState.NoText) firstKey.focusSoon() }
}

@Composable
private fun LineRow(line: QuoteLine, fr: FocusRequester?, onPick: (QuoteLine) -> Unit) {
    Focusable({ onPick(line) }, Modifier.fillMaxWidth(), RoundedCornerShape(G.rCard), scale = 1f, ring = false, focusRequester = fr, label = "${line.text}, at ${Moments.clock(line.at)}") { f ->
        Row(Modifier.fillMaxWidth().background(if (f) G.focus else androidx.compose.ui.graphics.Color.Transparent).heightIn(min = 40.dp).padding(horizontal = ROW_BLEED, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            T(Moments.clock(line.at), Type.label, Modifier.width(72.dp), color = if (f) G.onFocusDim else G.inkDim, maxLines = 1)
            T(line.text, Type.label, Modifier.weight(1f), color = if (f) G.onFocus else G.ink, maxLines = 2)
        }
    }
}
