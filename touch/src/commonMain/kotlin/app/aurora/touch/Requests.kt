package app.aurora.touch

import androidx.compose.ui.draw.blur
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import app.aurora.silo.FeatureState
import app.aurora.silo.MediaRequest
import app.aurora.silo.RequestDetail
import app.aurora.silo.RequestMedia
import app.aurora.silo.RequestSeason
import app.aurora.silo.WatchlistTitle
import app.aurora.touch.design.left
import app.aurora.touch.design.melts
import app.aurora.touch.design.Chip
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.Icons
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.ProgressLine
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.design.tap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** A poster for a title that is not on the server yet, with its request state along the foot, as on the TV. */
@Composable
fun RequestCard(title: String, posterUrl: String?, status: String?, progress: Float?, modifier: Modifier = Modifier, onTap: () -> Unit) {
    val picture: @Composable (Modifier) -> Unit = { m ->
        Box(m.aspectRatio(2f / 3f).clip(RoundedCornerShape(G.rCard))) {
            Art(posterUrl, title, Modifier.fillMaxSize())
            if (progress != null) {
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(40.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000)))))
                ProgressLine(progress, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(8.dp))
            }
        }
    }
    val tapped = modifier.tap(listOfNotNull(title, status ?: "Request").joinToString(", "), null, onTap)
    // With large letters it is a row, as what was found on the server is: under a small poster its words would stand one to a line.
    if (asRows()) Row(tapped, horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        picture(Modifier.width(96.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            T(title, Type.title, maxLines = 3)
            T(status ?: "Request", Type.meta, color = if (status == null) G.ink else G.inkDim, maxLines = 4)
        }
    }
    // The words stand under the poster, as on every other card: the art's own lettering stays clean.
    else Column(tapped) {
        picture(Modifier)
        Gap(h = 8.dp)
        T(title, Type.caption, color = G.ink, maxLines = 2)
        T(status ?: "Request", Type.caption, color = if (status == null) G.ink else G.muted, maxLines = 3)
    }
}

/** Whether the letters in use are so large that a card of this page is a row. */
@Composable
private fun asRows(): Boolean = androidx.compose.ui.platform.LocalDensity.current.fontScale >= PLAIN

/** What the server is fetching. "Downloading" is kept for what comes to this device. */
private fun onItsWay(r: app.aurora.silo.MediaRequest): String? =
    if (r.status == "downloading" && r.libraryContentId == null && r.outcome == "active") "On its way to your server" + (r.download?.percent?.let { ", $it%" } ?: "") else null

/** A request's state for the foot of its card. */
internal fun cardWord(r: app.aurora.silo.MediaRequest): String = onItsWay(r) ?: r.cardText

/** The card for a title the request service offers: its state when someone asked for it, else Request. */
@Composable
fun RequestCard(m: RequestMedia, modifier: Modifier = Modifier, onTap: () -> Unit) {
    val r = m.active?.takeIf { it.outcome == "active" }
    RequestCard(m.title, m.posterUrl, r?.let(::cardWord), r?.download?.percent?.let { it / 100f }, modifier, onTap)
}

/** Why Search offers no request for a missing title, said so a viewer knows where the switch is. Null while requests work. */
fun requestsOffLine(status: FeatureState?): String? = when {
    status == null || status.usable -> null
    status.state == "available" && !status.allowed -> "This profile may not request titles. Whoever runs your server can change that in Silo."
    status.state == "unsupported" -> "This server has no request service, so a missing title cannot be asked for here."
    else -> "Requests are switched off on this server, so a missing title cannot be asked for here. Whoever runs it can turn them on in Silo."
}

/** A request shown in the sheet: rebuild the title it came from. */
fun MediaRequest.asMedia() = RequestMedia(tmdbId, mediaType, title.orEmpty(), year, null, posterPath ?: posterUrlRaw, null, libraryContentId = libraryContentId, request = this)

private fun oneDecimal(v: Double): String = ((v * 10).toLong() / 10.0).let { if (it % 1.0 == 0.0) "${it.toLong()}.0" else it.toString() }

/**
 * The TV's request panel as a sheet: art, year, score, synopsis and one button. A series lists
 * the seasons it lacks, all picked. Once asked, the button gives way to the request's progress.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RequestSheet(media: RequestMedia?, onClose: () -> Unit, onChanged: () -> Unit = {}) {
    val m = media ?: return
    val env = LocalEnv.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var request by remember(m.tmdbId) { mutableStateOf(m.active) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saved by remember(m.tmdbId) { mutableStateOf<Boolean?>(null) }
    var detail by remember(m.tmdbId) { mutableStateOf<RequestDetail?>(null) }
    var picked by remember(m.tmdbId) { mutableStateOf<Set<Int>>(emptySet()) }
    var following by remember(m.tmdbId) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(m.tmdbId, request?.id) {
        val d = runCatching { env.catalog.requestDetail(m.mediaType, m.tmdbId) }.getOrNull()
        detail = d
        if (d != null && picked.isEmpty()) picked = d.missing.map { it.number }.toSet()
        following = d?.request?.takeIf { it.requestId != null && !it.requestedByViewer }?.following
        val id = d?.request?.requestId
        if (request == null && id != null) request = runCatching { env.catalog.myRequests().firstOrNull { it.id == id } }.getOrNull()
    }
    LaunchedEffect(m.tmdbId) {
        // A title partly in the library goes on My List from its own page, not as a saved title.
        saved = if (m.onServer || m.availability == "partially_available" || !runCatching { env.catalog.watchlistTitlesOn() }.getOrDefault(false)) null
        else runCatching { env.catalog.watchlistTitles().any { it.tmdbId == m.tmdbId && it.mediaType == m.mediaType } }.getOrNull()
    }
    // Open in full, so the button is never under the edge. Where the window is wide the picture stands at the left, the words and buttons beside it.
    val wide = windowWide() >= 600
    val low = windowHigh() < 480
    ModalBottomSheet(onDismissRequest = onClose, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true), sheetMaxWidth = if (wide) 840.dp else 640.dp, containerColor = sheetGlass(), scrimColor = Color.Black.copy(alpha = if (G.light) 0.36f else 0.5f), dragHandle = null, shape = RoundedCornerShape(topStart = G.rPanel, topEnd = G.rPanel)) {
        Box(Modifier.fillMaxWidth().border(1.dp, sheetEdge(), RoundedCornerShape(topStart = G.rPanel, topEnd = G.rPanel))) {
        Row(Modifier.fillMaxWidth()) {
            if (wide) Art(m.posterUrl ?: m.backdropUrl, m.title, Modifier.padding(start = 24.dp, top = 24.dp, bottom = 24.dp).width(if (low) 144.dp else 240.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(G.rCard)))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.navigationBars)) {
            if (wide) Gap(h = 24.dp)
            else Box(Modifier.fillMaxWidth().height(180.dp)) {
                // The picture itself melts away, so the sheet's paper shows under it whatever its colour.
                Art(m.backdropUrl ?: m.posterUrl, m.title, Modifier.fillMaxSize().graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                    .drawWithContent { drawContent(); drawRect(Brush.verticalGradient(0.35f to Color.Black, 1f to Color.Transparent), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn) })
            }
            Column(Modifier.padding(horizontal = 24.dp)) {
                T(m.title, Type.page, Modifier.semantics { heading() }, maxLines = 3)
                Gap(h = 4.dp)
                val meta = listOfNotNull(m.year?.toString(), if (m.mediaType == "series") "Series" else "Film", m.voteAverage?.takeIf { it > 0 }?.let { oneDecimal(it) + " TMDB" })
                T(meta.joinToString("  ·  "), Type.meta)
                Gap(h = 8.dp)
                m.overview?.takeIf { it.isNotBlank() }?.let { T(it, Type.body, maxLines = 8) }
                Gap(h = 16.dp)
                val r = request
                val missing = detail?.missing.orEmpty().takeIf { m.mediaType == "series" && detail?.request?.requestable != false }.orEmpty()
                fun ask() {
                    if (busy || (missing.isNotEmpty() && picked.isEmpty())) return
                    busy = true
                    scope.launch {
                        try {
                            request = env.catalog.createRequest(m, picked.takeIf { missing.isNotEmpty() && it.size < missing.size }?.toList())
                            error = null; onChanged()
                        } catch (e: CancellationException) { throw e } catch (e: Throwable) { error = failureText(e) }
                        busy = false
                    }
                }
                val askLabel = when {
                    busy -> "Requesting"
                    missing.isEmpty() || picked.size == missing.size && !m.onServer -> "Request"
                    picked.isEmpty() -> "Pick a season"
                    picked.size == 1 -> "Request season ${picked.single()}"
                    else -> "Request ${picked.size} seasons"
                }
                // The one thing to do here, and My List beside it: as wide as each other, on one line where both fit.
                val act: (@Composable () -> Unit)?
                when {
                    m.onServer && m.libraryContentId != null -> {
                        act = null
                        PillButton("Open", Icons.play, onClick = { onClose(); nav.open(Page.Title(m.libraryContentId!!, m.title)) }, primary = true)
                        if (missing.isNotEmpty() && (r == null || r.outcome != "active")) {
                            Gap(h = 16.dp)
                            SeasonPicks(missing, picked) { picked = it }
                            Gap(h = 8.dp)
                            PillButton(askLabel, Icons.plus, onClick = { ask() })
                        }
                    }
                    r != null && r.outcome == "active" -> {
                        T(onItsWay(r) ?: r.statusText, Type.title)
                        r.download?.percent?.let { Gap(h = 8.dp); ProgressLine(it / 100f, Modifier.width(240.dp), onArt = false) }
                        detail?.seasons?.filter { it.requested }?.takeIf { it.isNotEmpty() && it.size < (detail?.seasons?.size ?: 0) }?.let { s ->
                            Gap(h = 8.dp)
                            T(s.joinToString(", ", prefix = "Asked for ") { it.label }, Type.meta)
                        }
                        Gap(h = 16.dp)
                        val f = following
                        act = { if (f != null) {
                            // Someone else asked for it: this profile can still be told when it lands.
                            PillButton(if (f) "You'll be told when it's here" else "Tell me when it's here", if (f) Icons.check else Icons.plus, onClick = {
                                following = !f
                                scope.launch {
                                    runCatching { env.catalog.followRequest(m.mediaType, m.tmdbId, !f) }
                                        .onSuccess { following = it.following }
                                        .onFailure { following = f; error = failureText(it) }
                                }
                            }, active = f)
                        } else PillButton("Cancel request", Icons.close, onClick = {
                            // The sheet goes, so the line with Undo can be seen. The server hears of it when Undo is over.
                            onClose()
                            Notice.undoable("Request for ${m.title} cancelled", undo = {}) {
                                runCatching { env.catalog.cancelRequest(r.id) }.onSuccess { onChanged() }.onFailure { Notice.show("Couldn't cancel that request. Try again.") }
                            }
                        }) }
                    }
                    else -> {
                        if (missing.isNotEmpty()) { SeasonPicks(missing, picked) { picked = it }; Gap(h = 8.dp) }
                        act = { PillButton(askLabel, Icons.plus, onClick = { ask() }, primary = true) }
                    }
                }
                if (act == null && saved != null) Gap(h = 8.dp)
                EvenButtons { act?.invoke(); saved?.let { on -> PillButton(if (on) "On My List" else "Add to My List", if (on) Icons.check else Icons.plus, onClick = {
                        saved = !on
                        scope.launch {
                            runCatching { env.catalog.setWatchlistTitle(m.mediaType, m.tmdbId, !on) }
                                .onSuccess { onChanged() }
                                .onFailure { saved = on; error = failureText(it) }
                        }
                    }, active = on) } }
                error?.let { Gap(h = 8.dp); T(it, Type.meta, color = G.poor) }
                Gap(h = 16.dp)
                T("Silo fetches it through the server's request service. You get it in your library when it's ready.", Type.caption, maxLines = 8)
                Gap(h = 24.dp)
            }
        }
        }
        SheetGrip(Modifier.align(Alignment.TopCenter))
        }
    }
}

/** Buttons as wide as each other: on one line where the widest of them fits its share, else one under the other. */
@Composable
fun EvenButtons(gap: androidx.compose.ui.unit.Dp = 8.dp, content: @Composable () -> Unit) = androidx.compose.ui.layout.Layout(content, Modifier.fillMaxWidth()) { all, c ->
    val space = gap.roundToPx(); val n = all.size
    if (n == 0) return@Layout layout(c.minWidth, 0) {}
    val need = all.maxOf { it.maxIntrinsicWidth(androidx.compose.ui.unit.Constraints.Infinity) }
    val each = (c.maxWidth - space * (n - 1)) / n
    val row = n == 1 || need <= each
    val wide = if (row) minOf(each, maxOf(need, 280.dp.roundToPx())) else c.maxWidth
    val p = all.map { it.measure(androidx.compose.ui.unit.Constraints(minWidth = wide, maxWidth = wide)) }
    layout(c.maxWidth, if (row) p.maxOf { it.height } else p.sumOf { it.height } + space * (n - 1)) {
        var at = 0
        p.forEach { if (row) { it.place(at, 0); at += wide + space } else { it.place(0, at); at += it.height + space } }
    }
}

/** Season chips: a tap toggles one. All the missing seasons start picked. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SeasonPicks(seasons: List<RequestSeason>, picked: Set<Int>, onChange: (Set<Int>) -> Unit) {
    T("Which seasons", Type.label)
    Gap(h = 8.dp)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        seasons.forEach { s ->
            val on = s.number in picked
            Chip(s.label + if (s.availability == "partial") " · part here" else "", selected = on) { onChange(if (on) picked - s.number else picked + s.number) }
        }
    }
}

/** A sideways row of request cards under a heading. */
@Composable
fun RequestRow(title: String, line: String?, titles: List<RequestMedia>, cardWidth: Dp, onOpen: (RequestMedia) -> Unit) {
    Column(Modifier.padding(top = 16.dp)) {
        T(title, Type.lead, Modifier.padding(horizontal = G.gutter))
        if (line != null) T(line, Type.meta, Modifier.padding(horizontal = G.gutter))
        Gap(h = 8.dp)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
            // One row fills the line, and a sliver of the next says that there is more.
            val each = if (asRows()) (windowWide() - app.aurora.touch.design.LocalRail.current - G.gutter.value * 2 - (if (titles.size > 1) 24 else 0)).coerceAtMost(420f).dp else cardWidth
            titles.forEach { m -> RequestCard(m, Modifier.width(each)) { onOpen(m) } }
        }
    }
}

/** One title in a grid of asked and saved ones. */
private class Asked(val key: String, val title: String, val poster: String?, val status: String?, val progress: Float?, val open: () -> Unit)

/**
 * A grid of titles the library does not have. Its columns follow how many there are, so a tablet is
 * filled and no poster stands alone; from two panes on, the first stands large at the left.
 */
@Composable
private fun AskedGrid(head: String, many: String, all: List<Asked>, width: Int) {
    val paned = width >= 840
    val pane = (width * 0.3f).toInt().coerceIn(280, 400)
    val rest = if (paned) all.drop(1) else all
    val state = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    ToTop { state.animateScrollToItem(0) }
    val seen = windowHigh()
    // Two or three stand side by side at one size, as large as the window lets them, with one line over all of them.
    // On a phone on its side they are low panels, each poster whole beside its words.
    val low = seen < 480 && width >= 600
    if ((paned && seen >= 600 || low) && all.size <= 3) {
        val high = if (low) (seen - 128).coerceIn(200, 300) else (seen - 250).coerceIn(300, 620)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = G.gutter, end = G.gutter, top = 8.dp, bottom = foot(24))) {
            if (!low) { T(if (all.size == 1) head else many, Type.lead, Modifier.semantics { heading() }); Gap(h = 12.dp) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                val w = (width - 48 - 16 * (all.size - 1)) / all.size
                all.forEach { a -> AskedPanel(a, w, high, Modifier.weight(1f)) }
            }
        }
        return
    }
    if (paned) Column(Modifier.fillMaxSize()) {
        // The heading stands over both parts, so every picture starts on one line.
        T(head, Type.lead, Modifier.padding(start = G.gutter, top = 8.dp).semantics { heading() })
        AskedPanes(all, rest, width, pane, state, true)
    } else AskedPanes(all, rest, width, pane, state, false)
}

/** One of a few titles asked for, as a panel [wide] by [high] dp: its poster stands whole on its own picture gone soft, the words beside it, or under it where there is no room. */
@Composable
private fun AskedPanel(a: Asked, wide: Int, high: Int, modifier: Modifier) {
    val beside = wide >= high * 0.95f
    Box(modifier.height(high.dp).clip(RoundedCornerShape(G.rPanel)).background(G.surface).tap(listOfNotNull(a.title, a.status).joinToString(", "), null, a.open)) {
        Art(a.poster, "", Modifier.fillMaxSize().blur(if (app.aurora.touch.design.canFrost) 32.dp else 0.dp, androidx.compose.ui.draw.BlurredEdgeTreatment.Rectangle))
        Box(Modifier.fillMaxSize().background(G.artShade.copy(alpha = if (app.aurora.touch.design.canFrost) 0.55f else 0.8f)))
        val words: @Composable () -> Unit = { app.aurora.touch.design.OnArt { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            T(a.title, Type.page, maxLines = 3)
            a.status?.let { T(it, Type.body, color = G.inkDim, maxLines = 3) }
            a.progress?.let { ProgressLine(it, Modifier.fillMaxWidth()) }
        } } }
        val poster = Modifier.aspectRatio(2f / 3f, matchHeightConstraintsFirst = true).clip(RoundedCornerShape(G.rCard))
        if (beside) Row(Modifier.fillMaxSize().padding(24.dp), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.Bottom) {
            Art(a.poster, a.title, Modifier.fillMaxHeight().then(poster))
            Box(Modifier.weight(1f)) { words() }
        } else Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Art(a.poster, a.title, poster) }
            words()
        }
    }
}

@Composable
private fun AskedPanes(all: List<Asked>, rest: List<Asked>, width: Int, pane: Int, state: androidx.compose.foundation.lazy.grid.LazyGridState, paned: Boolean) {
    Row(Modifier.fillMaxSize()) {
        if (paned) all.first().let { a ->
            Column(Modifier.width(pane.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = G.gutter, top = 8.dp, bottom = foot(24))) {
                Column(Modifier.fillMaxWidth().tap(listOfNotNull(a.title, a.status).joinToString(", "), null, a.open)) {
                    Art(a.poster, a.title, Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(G.rCard)))
                    Gap(h = 12.dp)
                    T(a.title, Type.page, maxLines = 3)
                    a.status?.let { T(it, Type.meta, maxLines = 2) }
                    a.progress?.let { Gap(h = 12.dp); ProgressLine(it, Modifier.fillMaxWidth(), onArt = false) }
                }
            }
        }
        if (rest.isNotEmpty() || !paned) LazyVerticalGrid(
            GridCells.Fixed(if (asRows()) (if (paned || width >= 600) 2 else 1) else posterColumns(if (paned) width - pane else width).coerceAtLeast(if (paned) 3 else 1).let { base -> if (paned) fillingColumns(rest.size, width - pane, windowHigh() - 200, base).let { c -> if (c == base) evenColumns(base, rest.size) else c } else if (rest.size in 1..2 && !isWide(width)) 2 else evenColumns(base, rest.size) }), Modifier.weight(1f).fillMaxHeight().melts { state.left() }, state,
            contentPadding = PaddingValues(start = G.gutter, end = G.gutter, top = 8.dp, bottom = foot(24)),
            horizontalArrangement = Arrangement.spacedBy(G.cardGap), verticalArrangement = Arrangement.spacedBy(16.dp),
        ) { items(rest, key = { it.key }) { a -> RequestCard(a.title, a.poster, a.status, a.progress, onTap = a.open) } }
    }
}

/** My List's "Not on server" view: saved titles the library doesn't have yet. They move into My List when they arrive. */
@Composable
fun SavedTitlesGrid(titles: List<WatchlistTitle>, width: Int, onOpen: (WatchlistTitle) -> Unit) {
    if (titles.isEmpty()) { EmptyNote("Nothing saved yet", "Search for a title that isn't on your server, then tap Add to My List."); return }
    AskedGrid("Saved for later", "Saved for later", titles.map { t -> Asked(t.mediaType + t.tmdbId, t.title, t.posterUrl, listOfNotNull(t.year?.toString(), if (t.mediaType == "series") "Series" else "Film").joinToString(" · "), null) { onOpen(t) } }, width)
}

/** My List's Requests view: everything this account asked for, newest first. */
@Composable
fun RequestsGrid(requests: List<MediaRequest>, width: Int, onOpen: (MediaRequest) -> Unit) {
    if (requests.isEmpty()) { EmptyNote("No requests yet", "Search for a title that isn't on your server, then tap Request."); return }
    AskedGrid("Your newest request", "Your requests", requests.map { q -> Asked(q.id, q.title.orEmpty(), q.posterUrl, cardWord(q), q.download?.percent?.let { it / 100f }) { onOpen(q) } }, width)
}
