package app.ethan.tv.ui.screens

import app.ethan.tv.ui.components.modal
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
import app.ethan.silo.MediaRequest
import app.ethan.silo.RequestMedia
import app.ethan.silo.WatchlistTitle
import app.ethan.tv.LocalGraph
import app.ethan.tv.ui.components.Art
import app.ethan.tv.ui.components.Focusable
import app.ethan.tv.ui.components.Gap
import app.ethan.tv.ui.components.Icons
import app.ethan.tv.ui.components.PillButton
import app.ethan.tv.ui.components.ProgressLine
import app.ethan.tv.ui.components.focusSoon
import app.ethan.tv.ui.components.friendly
import app.ethan.tv.ui.nav.LocalNav
import app.ethan.tv.ui.nav.Route
import app.ethan.tv.ui.theme.G
import app.ethan.tv.ui.theme.T
import app.ethan.tv.ui.theme.Type
import kotlinx.coroutines.launch

/** A poster for a title that is not on the server yet, with its request state along the bottom. */
@Composable
fun RequestCard(title: String, posterUrl: String?, status: String?, progress: Float?, onClick: () -> Unit, width: Dp = G.posterW, modifier: Modifier = Modifier) {
    Focusable(onClick, modifier.width(width).aspectRatio(2f / 3f), label = listOfNotNull(title, status).joinToString(", ")) { f ->
        Art(posterUrl, Modifier.fillMaxSize())
        if (posterUrl == null) T(title, Type.label, Modifier.align(Alignment.Center).padding(8.dp), maxLines = 3, shadow = true)
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6000000)))).padding(8.dp)) {
            Column {
                T(status ?: "Request", Type.caption, color = if (status == null) G.ink else G.inkDim, size = 13.sp, weight = FontWeight.Bold, maxLines = 1)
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
fun RequestPanel(media: RequestMedia?, onClose: () -> Unit, onChanged: () -> Unit = {}) {
    AnimatedVisibility(media != null, enter = fadeIn(tween(G.fast)), exit = fadeOut(tween(G.fast))) {
        Box(Modifier.fillMaxSize().background(Color(0xB3000000)))
    }
    AnimatedVisibility(
        media != null, Modifier.fillMaxSize(),
        enter = slideInHorizontally(tween(G.normal)) { it / 3 } + fadeIn(tween(G.normal)),
        exit = slideOutHorizontally(tween(G.fast)) { it / 3 } + fadeOut(tween(G.fast)),
    ) {
        val m = media ?: return@AnimatedVisibility
        val graph = LocalGraph.current
        val nav = LocalNav.current
        val scope = rememberCoroutineScope()
        val first = remember { FocusRequester() }
        var request by remember(m.tmdbId) { mutableStateOf(m.request) }
        var busy by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<String?>(null) }
        // My List can hold titles the library lacks, when Silo's request service is on for this profile.
        var saved by remember(m.tmdbId) { mutableStateOf<Boolean?>(null) }
        LaunchedEffect(m.tmdbId) {
            saved = if (m.onServer || !graph.catalog.watchlistTitlesOn()) null
            else runCatching { graph.catalog.watchlistTitles().any { it.tmdbId == m.tmdbId && it.mediaType == m.mediaType } }.getOrNull()
        }
        BackHandler { onClose() }
        Row(Modifier.fillMaxSize()) {
            Spacer(Modifier.weight(1f))
            Column(
                Modifier.fillMaxHeight().width(460.dp).background(Color(0xFA161618)).modal(),
            ) {
                Box(Modifier.fillMaxWidth().height(220.dp)) {
                    Art(m.backdropUrl ?: m.posterUrl, Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color(0xFA161618))))
                }
                Column(Modifier.padding(horizontal = 32.dp)) {
                    T(m.title, Type.headline, maxLines = 2)
                    Gap(h = 6.dp)
                    val meta = listOfNotNull(m.year?.toString(), if (m.mediaType == "series") "Series" else "Film", m.voteAverage?.takeIf { it > 0 }?.let { "TMDB %.1f".format(it) })
                    T(meta.joinToString("  ·  "), Type.meta)
                    Gap(h = 12.dp)
                    m.overview?.let { T(it, Type.body, maxLines = 6) }
                    Gap(h = 20.dp)
                    val r = request
                    when {
                        m.onServer && m.libraryContentId != null -> PillButton("Open", Icons.play, { onClose(); nav.go(Route.Details(m.libraryContentId!!)) }, focusRequester = first)
                        r != null && r.outcome == "active" -> {
                            T(r.statusText, Type.title)
                            r.download?.percent?.let { Gap(h = 8.dp); ProgressLine(it / 100f, Modifier.width(260.dp)) }
                            Gap(h = 14.dp)
                            PillButton("Cancel request", Icons.close, {
                                scope.launch { runCatching { graph.catalog.cancelRequest(r.id) }; request = null; onChanged() }
                            }, focusRequester = first)
                        }
                        else -> PillButton(if (busy) "Requesting" else "Request", Icons.plus, {
                            if (busy) return@PillButton
                            busy = true
                            scope.launch {
                                try { request = graph.catalog.createRequest(m); error = null; onChanged() } catch (e: Exception) { error = friendly(e) }
                                busy = false
                            }
                        }, focusRequester = first)
                    }
                    saved?.let { on ->
                        Gap(h = 10.dp)
                        PillButton(if (on) "On My List" else "Add to My List", if (on) Icons.check else Icons.plus, {
                            saved = !on
                            scope.launch {
                                runCatching { graph.catalog.setWatchlistTitle(m.mediaType, m.tmdbId, !on) }
                                    .onSuccess { onChanged() }
                                    .onFailure { saved = on; error = friendly(it) }
                            }
                        }, active = on)
                    }
                    error?.let { Gap(h = 10.dp); T(it, Type.meta, color = G.poor) }
                    Gap(h = 16.dp)
                    T("Silo fetches it through the server's request service. You get it in your library when it's ready.", Type.caption, maxLines = 3)
                }
            }
        }
        // Request and Cancel swap the button: keep focus on whichever is there now.
        LaunchedEffect(m.tmdbId, request?.id, request?.outcome) { first.focusSoon() }
    }
}

/** My List's "Not on server" view: saved titles the library doesn't have yet. They move into My List when they arrive. */
@Composable
fun SavedTitlesGrid(titles: List<WatchlistTitle>, onOpen: (WatchlistTitle) -> Unit) {
    if (titles.isEmpty()) {
        T("Nothing saved yet. Search for a title that isn't on your server, then press Add to My List.", Type.body, Modifier.padding(start = G.contentX, top = 30.dp))
        return
    }
    LazyVerticalGrid(
        GridCells.Adaptive(G.posterW + 14.dp),
        contentPadding = PaddingValues(start = G.contentX, end = G.safeX, top = 10.dp, bottom = 60.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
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
            T("My List", Type.headline, Modifier.padding(start = G.contentX, bottom = 10.dp))
            Row(Modifier.padding(start = G.contentX, bottom = 6.dp).focusGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
        }
        if (requests.isEmpty()) {
            T("No requests yet. Search for a title that isn't on your server, then press Request.", Type.body, Modifier.padding(start = G.contentX, top = 30.dp))
            return
        }
        LazyVerticalGrid(
            GridCells.Adaptive(G.posterW + 14.dp),
            contentPadding = PaddingValues(start = G.contentX, end = G.safeX, top = 10.dp, bottom = 60.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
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
