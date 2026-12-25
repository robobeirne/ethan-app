package app.aurora.tv.ui.player

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.aurora.silo.Chapter
import app.aurora.silo.Item
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.screens.spokenEpisode
import app.aurora.tv.ui.screens.marked
import app.aurora.tv.ui.components.mark
import app.aurora.tv.ui.components.MenuAction
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.WatchedMark
import app.aurora.tv.ui.components.ActionPanel
import app.aurora.silo.WatchState
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.rememberCoroutineScope
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.CardRow
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.LocalOnArt
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.PivotSpec
import app.aurora.tv.ui.components.ProgressLine
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.components.runtimeText
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.delay

/*
 * The two strips along the foot of the playing film: the episodes and the chapters. They share one grid. Everything
 * starts on the screen's own margin, the card in focus stands on it too, and a whole number of cards ends on the
 * margin across from it.
 */

private val STRIP_GAP = G.cardGap
private val EPISODE_W = 204.dp
private val CHAPTER_W = 160.dp

/** The mark on the one playing now: white, as everything the player says over a picture. The film's own colour runs in the time line only. */
@Composable
private fun NowMark(text: String, modifier: Modifier) = Box(modifier.padding(8.dp).background(G.onArt, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp)) { T(text, Type.caption, color = G.artShade, maxLines = 1) }

/** Cards which stop under the margin as the focus moves along them. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OnTheMargin(content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val pivot = remember(density) { PivotSpec(with(density) { G.contentX.toPx() }) }
    CompositionLocalProvider(LocalBringIntoViewSpec provides pivot, LocalOnArt provides true, content = content)
}

@Composable
internal fun EpisodesStrip(w: Item, onPick: (id: String, startAt: Double?) -> Unit) {
    val graph = LocalGraph.current
    val seriesId = w.seriesId ?: return
    // Every season, not only this one: the chips switch without leaving the player.
    val seasons = rememberLoader(seriesId to "player-seasons") { graph.catalog.seasons(seriesId).sortedBy { if (it.isSpecials) 9999 else it.number } }
    var season by remember(w.id) { mutableStateOf(w.seasonNumber) }
    val eps = rememberLoader(seriesId to season) { season?.let { graph.catalog.episodes(seriesId, it) } ?: emptyList() }
    val fr = remember { FocusRequester() }
    var placed by remember { mutableStateOf(false) }
    val chip = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    // What was ticked or unticked here, over what the server said when the row was read.
    var marks by remember(seriesId) { mutableStateOf(mapOf<String, Boolean>()) }
    var menu by remember { mutableStateOf<Item?>(null) }
    val spoilerSafe = graph.settings.spoilerSafe || graph.features.hideEpisodeImages || graph.features.hideEpisodeText
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(430.dp).background(easedShade(G.artShade, 0.96f)))
        Column(Modifier.align(Alignment.BottomStart).padding(bottom = G.safeBottom)) {
            val list = (seasons.load as? Load.Ready)?.value.orEmpty()
            // The season on show has the focus when the row is entered, from either side.
            if (list.size > 1) CompositionLocalProvider(LocalOnArt provides true) {
                CardRow(Modifier.focusRestorer(chip), state = rememberLazyListState((list.indexOfFirst { it.number == season } - 2).coerceAtLeast(0)), contentPadding = PaddingValues(start = G.contentX, end = G.safeX), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(list.size) { i ->
                        val s = list[i]
                        PillButton(s.title.ifBlank { if (s.isSpecials) "Specials" else "Season ${s.number}" }, active = s.number == season, onClick = { season = s.number }, focusRequester = if (s.number == season) chip else null)
                    }
                }
            } else T("Season ${w.seasonNumber ?: ""}", Type.title, Modifier.padding(start = G.contentX), color = G.onArt)
            Gap(h = 8.dp)
            Box(Modifier.height(232.dp)) {
                when (val l = eps.load) {
                    Load.Loading -> Box(Modifier.padding(start = G.contentX, top = 48.dp)) { Spinner(28.dp, color = G.onArt) }
                    is Load.Failed -> Row(Modifier.padding(start = G.contentX, top = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        T("Couldn’t load the episodes.", Type.body, color = G.onArt); Gap(w = 16.dp)
                        CompositionLocalProvider(LocalOnArt provides true) { PillButton("Try again", onClick = eps::retry, focusRequester = fr) }
                        LaunchedEffect(Unit) { fr.focusSoon() }
                    }
                    is Load.Ready -> {
                        val episodes = l.value.map { it.marked(marks[it.id]) }
                        val current = episodes.indexOfFirst { it.id == w.id }.let { if (it < 0) 0 else it }
                        // The card in focus speaks for the row: its story is told once, whole, under all of them.
                        var told by remember(l.value) { mutableIntStateOf(current) }
                        fun hides(ep: Item) = spoilerSafe && spoils(if (ep.seasonNumber == null) ep.copy(seasonNumber = season) else ep, w)
                        Column {
                            OnTheMargin {
                                CardRow(Modifier.focusRestorer(fr), state = rememberLazyListState(current), contentPadding = PaddingValues(start = G.contentX, end = G.safeX, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(STRIP_GAP)) {
                                    itemsIndexed(episodes, key = { _, it -> it.id }) { i, ep ->
                                        Column(Modifier.width(EPISODE_W)) {
                                            Focusable({ onPick(ep.id, null) }, Modifier.width(EPISODE_W).height(EPISODE_W * 9 / 16), RoundedCornerShape(G.cardRadius), scale = 1f, focusRequester = if (i == current) fr else null, onFocus = { if (it) told = i }, onLongClick = { menu = ep },
                                                label = spokenEpisode(ep) + if (ep.id == w.id) ", now playing" else "") {
                                                Art(ep.stillUrl ?: ep.backdropUrl, Modifier.fillMaxSize(), obscure = hides(ep))
                                                if (ep.id == w.id) NowMark("Now playing", Modifier.align(Alignment.TopStart))
                                                ep.progress?.let { ProgressLine(it, Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(8.dp), color = app.aurora.tv.ui.components.filmLine(w)) }
                                                if (ep.played) WatchedMark(Modifier.align(Alignment.TopEnd))
                                            }
                                            Gap(h = 8.dp)
                                            Row {
                                                T("${ep.episodeNumber ?: ""}. ${ep.title}".removePrefix(". "), Type.label, Modifier.weight(1f).alignByBaseline(), color = if (i == told) G.onArt else G.onArtDim, maxLines = 1)
                                                runtimeText(ep.totalSeconds).takeIf { it.isNotBlank() }?.let { Gap(w = 8.dp); T(it, Type.caption, Modifier.alignByBaseline(), color = G.onArtDim, maxLines = 1) }
                                            }
                                        }
                                    }
                                }
                            }
                            Gap(h = 8.dp)
                            episodes.getOrNull(told)?.takeIf { !hides(it) }?.overview?.takeIf { it.isNotBlank() }?.let { T(it, Type.body, Modifier.padding(start = G.contentX).width(EPISODE_W * 3 + STRIP_GAP * 2), color = G.onArt, maxLines = 3) }
                        }
                        // Focus goes to the playing episode once; switching season leaves it on the chips.
                        if (!placed) LaunchedEffect(Unit) { delay(16); fr.focusSoon(); placed = true }
                    }
                }
            }
        }
    }
    // The same list as on the title page, less what leads away from the film.
    val m = menu
    ActionPanel(m, m?.let { ep ->
        val on = !ep.played
        listOfNotNull(
            MenuAction(if (ep.id == w.id) "Back to the film" else if (ep.progress != null) "Resume ${ep.episodeLabel ?: "this episode"}" else "Play ${ep.episodeLabel ?: "this episode"}", Icons.play) { onPick(ep.id, null) },
            if (ep.id != w.id && ep.progress != null) MenuAction("Start from the beginning", Icons.toStart) { onPick(ep.id, 0.0) } else null,
            MenuAction(if (on) "Mark as watched" else "Mark as unwatched", Icons.check, apart = true) {
                mark(scope, graph.catalog, on, if (on) "Marked as watched" else "Marked as unwatched", { WatchState.of(graph.catalog, ep) }, { graph.catalog.setWatched(ep.id, on) }) { undone ->
                    marks = if (undone) marks - ep.id else marks + (ep.id to on)
                }
            },
        )
    }.orEmpty()) { menu = null }
}

/**
 * The places to jump to, along the foot of the picture. The film plays on above it. The strip starts
 * on the part playing now, and "Now" moves on as the film does.
 */
@Composable
internal fun ChaptersStrip(stops: Stops, pos: () -> Double, w: Item, tiles: TilePictures?, onPick: (Chapter) -> Unit) {
    val fr = remember { FocusRequester() }
    val list = stops.list
    val now by remember(stops) { derivedStateOf { list.indexOfLast { it.start <= pos() }.coerceAtLeast(0) } }
    val opened = remember { now }
    var told by remember { mutableIntStateOf(opened) }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(320.dp).background(easedShade(G.artShade, 0.94f)))
        Column(Modifier.align(Alignment.BottomStart).padding(bottom = G.safeBottom)) {
            T(if (stops.even) "Jump to" else "Chapters", Type.title, Modifier.padding(start = G.contentX), color = G.onArt, shadow = true)
            OnTheMargin {
                CardRow(state = rememberLazyListState(opened), contentPadding = PaddingValues(start = G.contentX, end = G.safeX, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(STRIP_GAP)) {
                    itemsIndexed(list, key = { _, c -> c.index }) { i, c ->
                        val name = c.title.ifBlank { if (stops.even) clock(c.start) else "Chapter ${i + 1}" }
                        Column(Modifier.width(CHAPTER_W)) {
                            Focusable({ onPick(c) }, Modifier.width(CHAPTER_W).height(CHAPTER_W * 9 / 16), RoundedCornerShape(G.cardRadius), scale = 1f, focusRequester = if (i == opened) fr else null, onFocus = { if (it) told = i }, label = if (i == now) "$name, playing now" else name) {
                                StopPicture(c, w, tiles)
                                if (i == now) NowMark("Now", Modifier.align(Alignment.TopStart))
                            }
                            Gap(h = 8.dp)
                            if (!stops.even) T(clock(c.start), Type.caption, color = G.onArtDim)
                            // Room for two lines under every card: a long name is read whole, and the row never moves.
                            Box(Modifier.height(if (stops.even) 24.dp else 44.dp)) { T(name, Type.label, color = if (i == told) G.onArt else G.onArtDim, maxLines = if (stops.even) 1 else 2) }
                        }
                    }
                }
            }
            LaunchedEffect(Unit) { delay(16); fr.focusSoon() }
        }
    }
}
