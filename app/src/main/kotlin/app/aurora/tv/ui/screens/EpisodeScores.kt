package app.aurora.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.silo.Season
import app.aurora.silo.discover.EpisodeGrid
import app.aurora.silo.discover.EpisodeGrids
import app.aurora.silo.discover.EpisodeScore
import app.aurora.silo.discover.GridCell
import app.aurora.silo.discover.GridRow
import app.aurora.silo.discover.TvMaze
import app.aurora.silo.discover.episodeScore
import app.aurora.tv.LocalGraph
import app.aurora.tv.SeriesFacts
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.CardRow
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.Side
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.WatchedMark
import app.aurora.tv.ui.components.cardShape
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.loaderDispatcher
import app.aurora.tv.ui.components.modal
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.components.sideIn
import app.aurora.tv.ui.components.sideOut
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What a series page shows beyond its episodes, read behind the page: the seasons' averages and gaps, the best
 * episodes, and how much is left. Null until it is read, and where it can't be. A page passed through asks nothing.
 */
@Composable
internal fun rememberSeriesFacts(series: Item): SeriesFacts? {
    val graph = LocalGraph.current
    val book = graph.seriesBook
    val s = graph.settings
    var facts by remember(series.id) { mutableStateOf(book.factsNow(series.id) ?: book.factsBefore(series.id)) }
    LaunchedEffect(series.id, graph.homeTick, s.tvmazeCheck, s.seriesTimeLeft, graph.kids, graph.demo) {
        if (book.factsNow(series.id) == null) delay(REST_MS)
        try { facts = withContext(loaderDispatcher) { book.facts(series) } } catch (c: kotlinx.coroutines.CancellationException) { throw c } catch (_: Exception) { }
    }
    return facts
}

private const val REST_MS = 350L

/** True where this profile's series pages show scores: the setting is on, and the pages are not a child's. */
@Composable
private fun scoresOn(): Boolean = LocalGraph.current.let { it.settings.episodeScores && it.seriesBook.marks }

/** What a season's chip adds to its name: " · 8.4", " · 8.4 · 11 of 13", " · Episode 6 is missing". Empty until the series is read. */
@Composable
internal fun seasonTail(facts: SeriesFacts?, s: Season): String {
    if (!LocalGraph.current.seriesBook.marks) return ""
    return facts?.grid?.row(s.number)?.mark(scoresOn())?.let { " · $it" }.orEmpty()
}

/** The end of a season's line in the list of all episodes: "11 of 13" with an episode guide, else the season's average. Null leaves the count as it was. */
@Composable
internal fun seasonEnd(facts: SeriesFacts?, s: Season): String? {
    if (!LocalGraph.current.seriesBook.marks) return null
    val row = facts?.grid?.row(s.number) ?: return null
    return row.count ?: row.average?.takeIf { scoresOn() }?.let(EpisodeGrids::write)
}

/** Under the list of seasons: what the chosen one lacks, in a full sentence. */
@Composable
internal fun SeasonNote(facts: SeriesFacts?, season: Int?) {
    if (!LocalGraph.current.seriesBook.marks) return
    val row = facts?.grid?.row(season) ?: return
    val words = listOfNotNull(row.note?.let { "$it." }, row.count?.let { if (row.complete) "All $it aired episodes are here." else "$it aired episodes are here." }).joinToString(" ")
    if (words.isNotEmpty()) T(words, Type.body, Modifier.padding(start = 12.dp, top = 8.dp), color = G.inkDim, maxLines = 5)
}

/**
 * At the far end of the episodes' heading, while the row rests: how much of the series is left, and under it what
 * the season that shows lacks. It stands over the empty band above the row and takes no room, so nothing moves
 * when it arrives. With the seasons' chips up it steps aside: each chip then says the same of its own season.
 */
@Composable
internal fun BoxScope.SeasonRest(facts: SeriesFacts?, season: Int?, inside: Boolean) {
    if (facts == null || inside) return
    val marks = LocalGraph.current.seriesBook.marks
    val note = facts.grid.row(season)?.let { r -> r.count?.let { "$it aired episodes" } ?: r.note }?.takeIf { marks }
    if (facts.left == null && note == null) return
    Column(Modifier.align(Alignment.BottomEnd).wrapContentHeight(Alignment.Bottom, unbounded = true).padding(end = G.safeX), horizontalAlignment = Alignment.End) {
        facts.left?.let { T(it, Type.caption, color = G.inkDim, maxLines = 1) }
        note?.let { T(it, Type.caption, color = G.muted, maxLines = 1) }
    }
}

// ---------------------------------------------------------------- The best five

/** True where this episode's name is kept back: spoilers are hidden, and the viewer has not reached it. */
@Composable
private fun shielded(series: app.aurora.silo.discover.SeriesEpisodes?, id: String): Boolean {
    val graph = LocalGraph.current
    val on = graph.settings.spoilerSafe || graph.features.hideEpisodeImages || graph.features.hideEpisodeText
    return on && series?.ahead(id) == true
}

/**
 * "Best episodes" under a series' own row: its five highest scores, best first. OK plays. Only for a series
 * with eight scored episodes or more; an episode not yet reached shows its number and no name.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BestEpisodes(series: Item, from: String?, onLeave: (String?) -> Unit) {
    if (!scoresOn()) return
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val facts = rememberSeriesFacts(series)
    val best = facts?.grid?.best.orEmpty()
    if (best.isEmpty()) return
    val read = graph.seriesBook.shelf.last(series.id)
    val whole = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(whole).onFocusChanged { if (it.hasFocus) scope.launch { delay(40); whole.bringIntoView() } }.padding(bottom = 32.dp)) {
        T("Best episodes", Type.heading, Modifier.padding(start = G.titleX, bottom = 12.dp), color = G.ink)
        CardRow(contentPadding = PaddingValues(horizontal = G.titleX), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            items(best.size, key = { best[it].id }) { i ->
                val e = best[i]
                val hide = shielded(read, e.id)
                val back = remember { FocusRequester() }
                val score = e.episodeScore()
                Column(Modifier.width(BEST_W)) {
                    Focusable({ onLeave(e.id); nav.go(Route.Player(PlayRequest(e.id))) }, focusRequester = if (e.id == from) back else null, shape = cardShape(), scale = 1.04f, aside = DpSize(BEST_W, BEST_H),
                        label = listOfNotNull("Number ${i + 1}", e.episodeLabel, e.title.takeIf { !hide }, score?.let { "${it.from.label} ${it.text}" }, "Watched".takeIf { e.played }).joinToString(", ")) {
                        Art(e.stillUrl ?: e.backdropUrl, Modifier.fillMaxSize(), obscure = hide)
                        score?.let { ScoreBox(it, Modifier.align(Alignment.BottomStart).padding(8.dp)) }
                        if (e.played) WatchedMark(Modifier.align(Alignment.TopEnd))
                    }
                    Gap(h = 12.dp)
                    T(listOfNotNull(e.episodeLabel, e.title.takeIf { !hide }).joinToString("  "), Type.label, maxLines = 1)
                    T(listOfNotNull(score?.from?.label, e.airDate?.take(10)?.let { "Aired " + shortDate(it) }).joinToString("  ·  "), Type.caption, maxLines = 1)
                }
                if (e.id == from) LaunchedEffect(Unit) {
                    // For some frames after Back the page above still holds focus: ask until the card has it.
                    kotlinx.coroutines.withTimeoutOrNull(1_000L) { while (!back.focusSoon()) delay(60) }?.let { onLeave(null) }
                }
            }
        }
    }
}

private val BEST_W = 256.dp
private val BEST_H = 144.dp

// ---------------------------------------------------------------- The grid

private fun tint(score: EpisodeScore): Color = Color(EpisodeGrids.TINTS[EpisodeGrids.band(score.value)])
private fun inkOn(score: EpisodeScore): Color = Color(if (EpisodeGrids.darkInk(EpisodeGrids.band(score.value))) EpisodeGrids.INK_DARK else EpisodeGrids.INK_LIGHT)

/** A score on its shade: the figure says it, the shade only helps the eye along a row. */
@Composable
internal fun ScoreBox(score: EpisodeScore, modifier: Modifier = Modifier, width: Dp = 40.dp) {
    Box(modifier.size(width, CELL_H).clip(RoundedCornerShape(G.rSmall)).background(tint(score)), contentAlignment = Alignment.Center) {
        T(score.text, Type.caption, color = inkOn(score), maxLines = 1, weight = androidx.compose.ui.text.font.FontWeight.Bold)
    }
}

private val CELL_H = 30.dp
private val SEASON_W = 44.dp
private val AVERAGE_W = 48.dp
/** A cell is never narrower than its figure needs, and never wider than a thumb of the remote would want. */
private val CELL_MIN = 28.dp
private val CELL_MAX = 44.dp
/** Cells on one line at most: a season longer than this runs on to a second line. */
private const val LINE = 24

/** One line of the grid: a season, or the part of a long season that fits. */
private class GridLine(val row: GridRow, val cells: List<GridCell>, val first: Boolean, val last: Boolean)

private fun keyOf(c: GridCell) = "${c.season}|${c.number}|${c.episode?.id.orEmpty()}"

/**
 * "Episode scores": a series' seasons down the page and their episodes across it, each with its score on a shade
 * that lightens as the score rises. Each season's average ends its line and the series' own stands on top. OK on an
 * episode opens its card, with Play. An episode the library lacks is an empty outlined cell.
 */
@Composable
internal fun EpisodeScoresPanel(series: Item) {
    val graph = LocalGraph.current
    val s = graph.settings
    val loader = rememberLoader(listOf(series.id, graph.homeTick, s.tvmazeCheck, graph.demo)) { graph.seriesBook.facts(series) }
    // Kept here, over the reading: back from an episode the series is read afresh, and the card and the place stand as they were left.
    val open = rememberSaveable(series.id) { mutableStateOf<String?>(null) }
    val at = rememberSaveable(series.id) { mutableStateOf<String?>(null) }
    val l = loader.load
    // While a fresh reading is on its way the last one stays up.
    val facts = (l as? Load.Ready)?.value ?: graph.seriesBook.factsBefore(series.id)
    when {
        facts != null -> if (facts.grid.rows.isEmpty()) T("No episodes on your server yet.", Type.body, Modifier.padding(start = G.titleX)) else ScoreGrid(series, facts.grid, open, at)
        l is Load.Failed -> ErrorPanel(l.error, loader::retry, Modifier.padding(start = G.titleX))
        else -> Box(Modifier.padding(start = G.titleX)) { Spinner(28.dp) }
    }
}

@Composable
private fun ScoreGrid(series: Item, grid: EpisodeGrid, opened: androidx.compose.runtime.MutableState<String?>, place: androidx.compose.runtime.MutableState<String?>) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val read = graph.seriesBook.shelf.last(series.id)
    var open by opened
    // Where focus stands, and where it goes back to when the card closes.
    var at by place
    val here = remember { FocusRequester() }
    // The cell that has focus now. While a card is up or closing, focus that strays to another cell does not move the place kept.
    var on by remember { mutableStateOf<String?>(null) }
    var settling by remember { mutableStateOf(false) }
    // The episode that is due, else the first: where a look at the grid starts.
    val due = remember(grid) {
        val cells = grid.rows.filter { !it.season.isSpecials }.flatMap { it.cells }.filter { !it.missing }
        (cells.firstOrNull { it.episode?.played == false } ?: cells.firstOrNull() ?: grid.rows.first().cells.first()).let(::keyOf)
    }
    val guided = grid.rows.any { it.aired != null }
    val gaps = grid.rows.any { it.missing.isNotEmpty() }
    BoxWithConstraints(Modifier.fillMaxSize().padding(start = G.titleX, end = G.safeX)) {
        val perLine = grid.widest.coerceIn(1, LINE)
        val room = maxWidth - SEASON_W - AVERAGE_W - 16.dp
        val gap = if ((room - 4.dp * (perLine - 1)) / perLine >= 34.dp) 4.dp else 2.dp
        val cell = ((room - gap * (perLine - 1)) / perLine).coerceIn(CELL_MIN, CELL_MAX)
        val lines = remember(grid, perLine) { grid.rows.flatMap { r -> r.cells.chunked(perLine).let { parts -> parts.mapIndexed { i, c -> GridLine(r, c, i == 0, i == parts.lastIndex) } } } }
        // Numbers over the columns, where every season counts from one and fits a line.
        val numbered = remember(lines) { lines.all { l -> l.first && l.last && l.cells.withIndex().all { (i, c) -> c.number == i + 1 } } }
        val state = rememberLazyListState((lines.indexOfFirst { l -> l.cells.any { keyOf(it) == (at ?: due) } } - 3).coerceAtLeast(0))
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                grid.average?.let { a ->
                    ScoreBox(EpisodeScore(a, grid.from.firstOrNull() ?: app.aurora.silo.discover.ScoreFrom.Imdb), width = 48.dp)
                    Gap(w = 12.dp)
                    T("Series average", Type.label, color = G.ink)
                    Gap(w = 16.dp)
                }
                T(listOfNotNull(grid.source ?: "No scores for these episodes on your server.", TvMaze.CREDIT.takeIf { guided }?.let { "$it." }).joinToString("  "), Type.caption, color = G.muted, maxLines = 1)
            }
            Gap(h = 16.dp)
            if (numbered) Row(Modifier.padding(start = SEASON_W + 8.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
                repeat(perLine) { i -> T("${i + 1}", Type.caption, Modifier.width(cell), color = G.muted, align = TextAlign.Center, maxLines = 1) }
            }
            LazyColumn(Modifier.weight(1f), state = state, contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
                items(lines.size) { i ->
                    val line = lines[i]
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(SEASON_W)) { if (line.first) T(if (line.row.season.isSpecials) "SP" else "S${line.row.season.number}", Type.label, color = G.inkDim, maxLines = 1) }
                        Gap(w = 8.dp)
                        Row(Modifier.width(cell * perLine + gap * (perLine - 1)), horizontalArrangement = Arrangement.spacedBy(gap)) {
                            line.cells.forEach { c ->
                                val k = keyOf(c)
                                ScoreCell(c, cell, if (k == (at ?: due)) here else null, onFocus = { f -> if (f) { on = k; if (open == null && !settling) at = k } else if (on == k) on = null }) {
                                    if (c.missing) Toast.show("Season ${c.season}, episode ${c.number} is not in your library.") else open = k
                                }
                            }
                        }
                        Gap(w = 8.dp)
                        Box(Modifier.width(AVERAGE_W), contentAlignment = Alignment.CenterEnd) { if (line.last) line.row.average?.let { T(EpisodeGrids.write(it), Type.label, color = G.ink, maxLines = 1) } }
                    }
                }
            }
            Legend(gaps)
            Gap(h = G.safeBottom)
        }
    }
    val cell = open?.let { k -> grid.rows.firstNotNullOfOrNull { r -> r.cells.firstOrNull { keyOf(it) == k } } }
    EpisodeCardPanel(cell, grid, hide = cell?.episode?.let { shielded(read, it.id) } == true, onClose = { settling = true; open = null }) { e -> nav.go(Route.Player(PlayRequest(e.id))) }
    // The card takes focus while it is up. Without one, the cell left last has it, or the episode that is due.
    LaunchedEffect(open == null) {
        if (open != null) return@LaunchedEffect
        val want = at ?: due
        // The card lets go of focus only once it has gone: ask until the cell has it.
        kotlinx.coroutines.withTimeoutOrNull(1_500L) { while (on != want) { here.focusSoon(); delay(60) } }
        settling = false
    }
}

@Composable
private fun ScoreCell(c: GridCell, width: Dp, fr: FocusRequester?, onFocus: (Boolean) -> Unit, onClick: () -> Unit) {
    val score = c.score
    val shape = RoundedCornerShape(G.rSmall)
    val said = "Season ${c.season}, episode ${c.number}, " + when { c.missing -> "not in your library"; score == null -> "no score"; else -> score.text } + if (c.episode?.played == true) ", watched" else ""
    Focusable(onClick, Modifier.size(width, CELL_H), shape = shape, scale = 1.14f, focusRequester = fr, onFocus = onFocus, label = said) {
        when {
            c.missing -> Box(Modifier.fillMaxSize().border(1.dp, G.fill(0.4f), shape))
            score == null -> Box(Modifier.fillMaxSize().background(G.fill(0.1f)), contentAlignment = Alignment.Center) { T("–", Type.caption, color = G.muted, maxLines = 1) }
            else -> Box(Modifier.fillMaxSize().background(tint(score)), contentAlignment = Alignment.Center) { T(score.text, Type.caption, color = inkOn(score), maxLines = 1, weight = androidx.compose.ui.text.font.FontWeight.Bold) }
        }
    }
}

/** The six shades with the scores they stand for, and what an empty cell means. */
@Composable
private fun Legend(gaps: Boolean) {
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf("Under 5", "5", "6", "7", "8", "9 and up").forEachIndexed { i, word ->
            Box(Modifier.size(16.dp).clip(RoundedCornerShape(G.rSmall)).background(Color(EpisodeGrids.TINTS[i])))
            Gap(w = 4.dp)
            T(word, Type.caption, color = G.muted, maxLines = 1)
            Gap(w = 12.dp)
        }
        if (gaps) {
            Box(Modifier.size(16.dp).border(1.dp, G.fill(0.4f), RoundedCornerShape(G.rSmall)))
            Gap(w = 4.dp)
            T("Not in your library", Type.caption, color = G.muted, maxLines = 1)
        }
        Spacer(Modifier.weight(1f))
        T("OK shows an episode", Type.caption, color = G.muted, maxLines = 1)
    }
}

/** One episode of the grid in a side panel: its name, when it aired, its score, and Play. Back closes it. */
@Composable
private fun EpisodeCardPanel(cell: GridCell?, grid: EpisodeGrid, hide: Boolean, onClose: () -> Unit, onPlay: (Item) -> Unit) = Side.Panel {
    Side.Ground(cell != null, CARD_W)
    androidx.compose.animation.AnimatedVisibility(cell != null, Modifier.fillMaxSize(), enter = sideIn(), exit = sideOut()) {
        val c = cell ?: return@AnimatedVisibility
        val e = c.episode ?: return@AnimatedVisibility
        val play = remember { FocusRequester() }
        var held by remember { mutableStateOf(false) }
        BackHandler { onClose() }
        Row(Modifier.fillMaxSize()) {
            Spacer(Modifier.weight(1f))
            Column(Modifier.fillMaxHeight().width(CARD_W).padding(top = G.safeTop + 8.dp, start = 32.dp, end = G.safeX, bottom = G.safeBottom).modal()) {
                Box(Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(G.rCard))) {
                    Art(e.stillUrl ?: e.backdropUrl, Modifier.fillMaxSize(), obscure = hide)
                    if (e.played) WatchedMark(Modifier.align(Alignment.TopEnd))
                }
                Gap(h = 16.dp)
                T("Season ${c.season}, episode ${c.number}", Type.caption, color = G.muted, maxLines = 1)
                // An episode not yet reached keeps its name to itself, as its picture does.
                T(if (hide) "Episode ${c.number}" else e.title, Type.title, maxLines = 2)
                e.airDate?.take(10)?.let { T("Aired " + shortDate(it), Type.meta, maxLines = 1) }
                Gap(h = 12.dp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val score = c.score
                    if (score != null) { ScoreBox(score); Gap(w = 12.dp); T(score.from.label, Type.label, color = G.ink, maxLines = 1) }
                    else T("No score on your server", Type.meta, maxLines = 1)
                }
                grid.row(c.season)?.average?.let { T("Season average ${EpisodeGrids.write(it)}" + (grid.average?.let { a -> ", series ${EpisodeGrids.write(a)}" } ?: ""), Type.caption, Modifier.padding(top = 8.dp), color = G.muted, maxLines = 1) }
                Gap(h = 24.dp)
                Row(Modifier.onFocusChanged { held = it.hasFocus }, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PillButton(if (e.progress != null) "Resume" else "Play", Icons.play, onClick = { onPlay(e) }, focusRequester = play, lead = true)
                    PillButton("Close", onClick = onClose)
                }
            }
        }
        // Back from the film the card stands as it was left, with its button in focus.
        LaunchedEffect(e.id) { kotlinx.coroutines.withTimeoutOrNull(1_500L) { while (!held) { play.focusSoon(); delay(60) } } }
    }
}

private val CARD_W = 420.dp

// ---------------------------------------------------------------- Time left, on a card

/** "44 min left" in the corner of a card that is part-way through, so a row of them says which fits the evening. */
@Composable
fun LeftMark(item: Item, modifier: Modifier = Modifier) {
    if (!LocalGraph.current.settings.seriesTimeLeft) return
    val left = app.aurora.tv.ui.components.remainingText(item) ?: return
    app.aurora.tv.ui.components.ArtTag(modifier.padding(8.dp)) { T(left, Type.caption, color = Color.White, maxLines = 1) }
}

// ---------------------------------------------------------------- The player's pause card

/**
 * One line for the episode that plays: "IMDb 8.3, series average 8.5". Its room is kept from the start, so the
 * lines under it stand still when it arrives.
 */
@Composable
fun PauseScore(playing: Item) {
    val graph = LocalGraph.current
    if (!playing.isEpisode || !graph.settings.episodeScores || !graph.seriesBook.marks) return
    var line by remember(playing.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(playing.id) { line = withContext(loaderDispatcher) { graph.seriesBook.pauseLine(playing) } }
    Box(Modifier.height(20.dp), contentAlignment = Alignment.CenterStart) { line?.let { T(it, Type.label, color = G.onArtDim, maxLines = 1) } }
}
