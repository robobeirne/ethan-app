package app.aurora.tv.ui.screens

import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.Undo
import app.aurora.tv.ui.components.Side
import app.aurora.tv.ui.components.sideIn
import app.aurora.tv.ui.components.sideOut
import app.aurora.tv.ui.components.modal
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.MediaRequest
import app.aurora.silo.RequestDetail
import app.aurora.silo.RequestMedia
import app.aurora.silo.RequestSeason
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import app.aurora.silo.WatchlistTitle
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.ProgressLine
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.friendly
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.launch

/** A poster for a title that is not on the server yet, with its request state along the bottom. */
@Composable
fun RequestCard(title: String, posterUrl: String?, status: String?, progress: Float?, onClick: () -> Unit, width: Dp = G.posterW, modifier: Modifier = Modifier) {
    Focusable(onClick, modifier.width(width).aspectRatio(2f / 3f), label = listOfNotNull(title, status).joinToString(", ")) { f ->
        Art(posterUrl, Modifier.fillMaxSize())
        if (posterUrl == null) T(title, Type.label, Modifier.align(Alignment.Center).padding(8.dp), maxLines = 3, shadow = true)
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            // Dark enough at the words to cover a name the poster itself carries at its foot.
            .background(Brush.verticalGradient(0f to Color.Transparent, 0.45f to Color(0xEB000000), 1f to Color(0xF5000000))).padding(start = 8.dp, end = 8.dp, top = 32.dp, bottom = 8.dp)) {
            Column {
                T(status ?: "Request", Type.caption, color = if (status == null) G.ink else G.inkDim, size = 14.sp, weight = FontWeight.Bold, maxLines = 1)
                if (progress != null) { Gap(h = 4.dp); ProgressLine(progress) }
            }
        }
    }
}

/**
 * The page for a title Silo can fetch: art, year, score, synopsis and one
 * button. Once requested, the button gives way to the request's progress.
 */
@Composable
fun RequestPanel(media: RequestMedia?, onClose: () -> Unit, onChanged: () -> Unit = {}) = Side.Panel {
    Side.Ground(media != null, 460.dp)
    AnimatedVisibility(
        media != null, Modifier.fillMaxSize(),
        enter = sideIn(),
        exit = sideOut(),
    ) {
        val m = media ?: return@AnimatedVisibility
        val graph = LocalGraph.current
        val nav = LocalNav.current
        val scope = rememberCoroutineScope()
        val first = remember { FocusRequester() }
        var request by remember(m.tmdbId) { mutableStateOf(m.active) }
        var busy by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<String?>(null) }
        // My List can hold titles the library lacks, when Silo's request service is on for this profile.
        var saved by remember(m.tmdbId) { mutableStateOf<Boolean?>(null) }
        // A series lists its seasons, so a request can skip the ones already here or not wanted.
        var detail by remember(m.tmdbId) { mutableStateOf<RequestDetail?>(null) }
        var picked by remember(m.tmdbId) { mutableStateOf<Set<Int>>(emptySet()) }
        var following by remember(m.tmdbId) { mutableStateOf<Boolean?>(null) }
        LaunchedEffect(m.tmdbId, request?.id) {
            val d = graph.catalog.requestDetail(m.mediaType, m.tmdbId)
            detail = d
            if (d != null && picked.isEmpty()) picked = d.missing.map { it.number }.toSet()
            following = d?.request?.takeIf { it.requestId != null && !it.requestedByViewer }?.following
            // Opened from a saved title or a row that doesn't carry the request: show the one Silo has.
            val id = d?.request?.requestId
            if (request == null && id != null) request = runCatching { graph.catalog.myRequests().firstOrNull { it.id == id } }.getOrNull()
        }
        LaunchedEffect(m.tmdbId) {
            // A title partly in the library goes on My List from its own page, not as a saved title.
            saved = if (m.onServer || m.availability == "partially_available" || !graph.catalog.watchlistTitlesOn()) null
            else runCatching { graph.catalog.watchlistTitles().any { it.tmdbId == m.tmdbId && it.mediaType == m.mediaType } }.getOrNull()
        }
        BackHandler { onClose() }
        Row(Modifier.fillMaxSize()) {
            Spacer(Modifier.weight(1f))
            Column(
                Modifier.fillMaxHeight().width(460.dp).modal(),
            ) {
                Box(Modifier.fillMaxWidth().height(220.dp)) {
                    Art(m.backdropUrl ?: m.posterUrl, Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to G.panel.copy(alpha = 1f))))
                    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to G.panel.copy(alpha = 1f), 0.3f to Color.Transparent)))
                }
                Column(Modifier.padding(horizontal = 32.dp)) {
                    T(m.title, Type.headline, maxLines = 2)
                    Gap(h = 8.dp)
                    val meta = listOfNotNull(m.year?.toString(), if (m.mediaType == "series") "Series" else "Film", m.voteAverage?.takeIf { it > 0 }?.let { "TMDB %.1f".format(it) })
                    T(meta.joinToString("  ·  "), Type.meta)
                    Gap(h = 12.dp)
                    m.overview?.let { T(it, Type.body, maxLines = 6) }
                    Gap(h = 16.dp)
                    val r = request
                    val missing = detail?.missing.orEmpty().takeIf { m.mediaType == "series" && detail?.request?.requestable != false }.orEmpty()
                    fun ask() {
                        if (busy || (missing.isNotEmpty() && picked.isEmpty())) return
                        busy = true
                        scope.launch {
                            try {
                                request = graph.catalog.createRequest(m, picked.takeIf { missing.isNotEmpty() && it.size < missing.size }?.toList())
                                error = null; onChanged()
                            } catch (e: Exception) { error = friendly(e) }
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
                    when {
                        m.onServer && m.libraryContentId != null -> {
                            PillButton("Open", Icons.play, { onClose(); nav.go(Route.Details(m.libraryContentId!!)) }, focusRequester = first)
                            // A series here in part: ask for the seasons it lacks.
                            if (missing.isNotEmpty() && (r == null || r.outcome != "active")) {
                                Gap(h = 12.dp)
                                SeasonPicks(missing, picked) { picked = it }
                                Gap(h = 8.dp)
                                PillButton(askLabel, Icons.plus, { ask() })
                            }
                        }
                        r != null && r.outcome == "active" -> {
                            T(r.statusText, Type.title)
                            r.download?.percent?.let { Gap(h = 8.dp); ProgressLine(it / 100f, Modifier.width(260.dp)) }
                            detail?.seasons?.filter { it.requested }?.takeIf { it.isNotEmpty() && it.size < (detail?.seasons?.size ?: 0) }?.let { s ->
                                Gap(h = 8.dp)
                                T(s.joinToString(", ", prefix = "Asked for ") { it.label }, Type.meta)
                            }
                            Gap(h = 12.dp)
                            val f = following
                            if (f != null) {
                                // Someone else asked for it: this profile can still be told when it lands.
                                PillButton(if (f) "You’ll be told when it’s here" else "Tell me when it’s here", if (f) Icons.check else Icons.plus, {
                                    following = !f
                                    scope.launch {
                                        runCatching { graph.catalog.followRequest(m.mediaType, m.tmdbId, !f) }
                                            .onSuccess { following = it.following }
                                            .onFailure { following = f; error = friendly(it) }
                                    }
                                }, focusRequester = first, active = f)
                            } else PillButton(if (busy) "Cancelling" else "Cancel request", Icons.close, {
                                if (!busy) {
                                    busy = true; error = null
                                    val seasons = detail?.seasons.orEmpty().filter { it.requested }.map { it.number }.takeIf { it.isNotEmpty() && it.size < detail?.seasons.orEmpty().size }
                                    scope.launch {
                                        // The page says cancelled only once the server has said so.
                                        try {
                                            graph.catalog.cancelRequest(r.id)
                                            request = null; onChanged()
                                            Undo.after("Cancelled your request for ${m.title}") {
                                                Undo.scope.launch {
                                                    runCatching { graph.catalog.createRequest(m, seasons) }
                                                        .onSuccess { request = it; onChanged() }
                                                        .onFailure { Toast.show("Couldn’t reach your server. The request stays cancelled.", 4000L) }
                                                }
                                            }
                                        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { error = "Your request still stands. " + friendly(e) }
                                        busy = false
                                    }
                                }
                            }, focusRequester = first)
                        }
                        else -> {
                            if (missing.isNotEmpty()) { SeasonPicks(missing, picked) { picked = it }; Gap(h = 8.dp) }
                            PillButton(askLabel, Icons.plus, { ask() }, focusRequester = first)
                        }
                    }
                    saved?.let { on ->
                        Gap(h = 8.dp)
                        PillButton(if (on) "On My List" else "Add to My List", if (on) Icons.check else Icons.plus, {
                            saved = !on
                            scope.launch {
                                runCatching { graph.catalog.setWatchlistTitle(m.mediaType, m.tmdbId, !on) }
                                    .onSuccess { onChanged() }
                                    .onFailure { saved = on; error = friendly(it) }
                            }
                        }, active = on)
                    }
                    error?.let { Gap(h = 8.dp); T(it, Type.meta, color = G.poor) }
                    Gap(h = 16.dp)
                    T("Silo fetches it through the server’s request service. You get it in your library when it’s ready.", Type.caption, maxLines = 3)
                }
            }
        }
        // Request and Cancel swap the button: keep focus on whichever is there now.
        LaunchedEffect(m.tmdbId, request?.id, request?.outcome) { first.focusSoon() }
    }
}

/** Season chips: OK toggles one. All the missing seasons start picked. */
@Composable
private fun SeasonPicks(seasons: List<RequestSeason>, picked: Set<Int>, onChange: (Set<Int>) -> Unit) {
    T("Which seasons", Type.label)
    Gap(h = 8.dp)
    Row(Modifier.horizontalScroll(rememberScrollState()).focusGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        seasons.forEach { s ->
            val on = s.number in picked
            Chip(s.label + if (s.availability == "partial") " · part here" else "", selected = on) {
                onChange(if (on) picked - s.number else picked + s.number)
            }
        }
    }
}

/** My List's "Not on server" view: saved titles the library doesn't have yet. They move into My List when they arrive. */
@Composable
fun SavedTitlesGrid(titles: List<WatchlistTitle>, onOpen: (WatchlistTitle) -> Unit) {
    if (titles.isEmpty()) {
        val nav = app.aurora.tv.ui.nav.LocalNav.current
        app.aurora.tv.ui.components.EmptySpot("Nothing saved yet", "Search for a title that isn’t on your server, then press Add to My List. It waits here until it arrives.", app.aurora.tv.ui.components.Icons.bookmark, "Search", grab = false) { nav.home(app.aurora.tv.ui.nav.Tab.Search) }
        return
    }
    LazyVerticalGrid(
        GridCells.Adaptive(G.posterW + 14.dp),
        contentPadding = PaddingValues(start = G.contentX, end = G.safeX, top = 8.dp, bottom = 60.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(titles, key = { it.mediaType + it.tmdbId }) { t ->
            RequestCard(t.title, t.posterUrl, listOfNotNull(t.year?.toString(), if (t.mediaType == "series") "Series" else "Film").joinToString(" · "), null, { onOpen(t) })
        }
    }
}

/** My List's Requests view: everything this account asked for, newest first. */
@Composable
fun RequestsGrid(requests: List<MediaRequest>, topPad: Dp, onOpen: (MediaRequest) -> Unit, chips: (@Composable () -> Unit)? = null) {
    Column(Modifier.fillMaxSize().padding(top = topPad)) {
        if (chips != null) {
            T("My List", Type.page, Modifier.padding(start = G.contentX, bottom = 8.dp))
            Row(Modifier.padding(start = G.contentX, bottom = 8.dp).focusGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
        }
        if (requests.isEmpty()) {
            val nav = app.aurora.tv.ui.nav.LocalNav.current
            app.aurora.tv.ui.components.EmptySpot("No requests yet", "Search for a title that isn’t on your server, then press Request. You see here how far it is.", app.aurora.tv.ui.components.Icons.film, "Search", grab = false) { nav.home(app.aurora.tv.ui.nav.Tab.Search) }
            return
        }
        LazyVerticalGrid(
            GridCells.Adaptive(G.posterW + 14.dp),
            contentPadding = PaddingValues(start = G.contentX, end = G.safeX, top = 8.dp, bottom = 60.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(requests, key = { it.id }) { r ->
                RequestCard(r.title ?: "", r.posterUrl, r.cardText, r.download?.percent?.let { it / 100f }, { onOpen(r) })
            }
        }
    }
}

/** A request shown in the panel: rebuild the title card it came from. */
fun MediaRequest.asMedia() = RequestMedia(tmdbId, mediaType, title.orEmpty(), year, null, posterPath ?: posterUrlRaw, null, libraryContentId = libraryContentId, request = this)
