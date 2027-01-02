package app.aurora.touch

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.silo.MONTHS
import app.aurora.silo.PlayRequest
import app.aurora.silo.Season
import app.aurora.silo.discover.EpisodeGrid
import app.aurora.silo.discover.EpisodeGrids
import app.aurora.silo.discover.EpisodeScore
import app.aurora.silo.discover.GridCell
import app.aurora.silo.discover.Kids
import app.aurora.silo.discover.KidsLevel
import app.aurora.silo.discover.ScoreFrom
import app.aurora.silo.discover.SeriesDesk
import app.aurora.silo.discover.SeriesEpisodes
import app.aurora.silo.discover.SeriesFacts
import app.aurora.silo.discover.SeriesHost
import app.aurora.silo.discover.TvMaze
import app.aurora.silo.discover.episodeScore
import app.aurora.touch.design.Bones
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.Icons
import app.aurora.touch.design.Skeleton
import app.aurora.touch.design.T
import app.aurora.touch.design.Tick
import app.aurora.touch.design.Type
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.LocalDate

/**
 * What a series page adds on this device, for the profile in use: the grid of episode scores, how much is left,
 * the card before an episode after weeks away, and the check of seasons against TVmaze. Kept with [Keep] under
 * the profile's id, as [Prefs] keeps its own.
 */
object SeriesSet {
    private var keep: Keep = Keep.Memory
    private var profile = "none"

    var episodeScores by mutableStateOf(true); private set
    var timeLeft by mutableStateOf(true); private set
    var previouslyOn by mutableStateOf(true); private set
    /** Off until the viewer turns it on: it sends a series' IMDb number to TVmaze. */
    var tvmazeCheck by mutableStateOf(false); private set
    /** Tests set their own day. */
    var today: () -> LocalDate = { app.aurora.silo.today() }

    fun load(env: TouchEnv) {
        keep = env.keep
        profile = env.store.profile?.id ?: "none"
        episodeScores = read("episodeScores") != "false"
        timeLeft = read("seriesTimeLeft") != "false"
        previouslyOn = read("previouslyOn") != "false"
        tvmazeCheck = read("tvmazeCheck") == "true"
    }

    private fun read(name: String): String? = keep["prefs.$profile.$name"]
    private fun write(name: String, v: String) { keep["prefs.$profile.$name"] = v }

    fun chooseEpisodeScores(v: Boolean) { episodeScores = v; write("episodeScores", v.toString()) }
    fun chooseTimeLeft(v: Boolean) { timeLeft = v; write("seriesTimeLeft", v.toString()) }
    fun choosePreviouslyOn(v: Boolean) { previouslyOn = v; write("previouslyOn", v.toString()) }
    fun chooseTvmazeCheck(v: Boolean) { tvmazeCheck = v; write("tvmazeCheck", v.toString()) }

    /** The pace book of whoever watches: how many episodes of each series were watched at each look. It stays on this device. */
    internal var paceBook: String
        get() = read("paceBook").orEmpty()
        set(v) = write("paceBook", v)

    const val SCORES = "Episode scores"
    const val TIME_LEFT = "Time left"
    const val PREVIOUSLY = "Previously on"
    const val TVMAZE = "Check seasons against TVmaze"
    /** Where the settings page says what leaves the house. */
    const val TVMAZE_HELP = "Sends the series’ IMDb number to TVmaze to learn how many episodes each season has. Nothing else leaves this device. A season then says how many of its aired episodes you have, such as 11 of 13. Episode lists from TVmaze."

    private val onOff = listOf("on" to "On", "off" to "Off")
    private fun b(v: Boolean) = if (v) "on" else "off"

    /** The four rows on the page of title settings. */
    fun rows(): List<SRow> = listOf(
        SRow.Pick(SCORES, "On a series page: every episode’s score in a grid, the five best episodes, and each season’s average. From IMDb, and from TMDB where IMDb has none.", onOff, b(episodeScores)) { chooseEpisodeScores(it == "on") },
        SRow.Pick(TIME_LEFT, "A series page says how much is left to watch and, at your pace, the day you would finish.", onOff, b(timeLeft)) { chooseTimeLeft(it == "on") },
        SRow.Pick(PREVIOUSLY, "Back to a series after three weeks away, the last three episodes you watched are shown before the next one starts.", onOff, b(previouslyOn)) { choosePreviouslyOn(it == "on") },
        SRow.Pick(TVMAZE, TVMAZE_HELP, onOff, b(tvmazeCheck)) { chooseTvmazeCheck(it == "on") },
    )
}

/** The desk that reads a series for the touch screens: one for the app in hand, so a page, the grid and the card before an episode share one reading. */
object SeriesRoom {
    private var held: Pair<TouchEnv, SeriesDesk>? = null

    fun desk(env: TouchEnv): SeriesDesk = held?.takeIf { it.first === env }?.second ?: SeriesDesk(Host(env)).also { held = env to it }
    fun forget() { held = null }

    /** True where a page may show scores and gaps: not in Kids mode, whose pages stay plain. */
    val marks: Boolean get() = !KidsMode.on

    private class Host(private val env: TouchEnv) : SeriesHost {
        override val catalog get() = env.catalog
        override val who get() = "${env.demo}|${env.store.profile?.id}|${KidsMode.on}"
        // A film that has ended, and a page pulled down, make the next reading fresh.
        override val tick get() = env.playbacks.value * 1_000 + Fresh.round
        override val today get() = SeriesSet.today()
        override val demo get() = env.demo
        override val guide: TvMaze? get() = env.tvmaze.takeIf { SeriesSet.tvmazeCheck && !KidsMode.on }
        override val timeLeft get() = SeriesSet.timeLeft
        override fun mayHold(request: PlayRequest) = SeriesSet.previouslyOn && !Prefs.simple && !(KidsMode.on && Kids.level(Prefs.kidsLevel) == KidsLevel.Little)
        override val paceBook get() = SeriesSet.paceBook
        override suspend fun savePace(saved: String) { SeriesSet.paceBook = saved }
    }
}

/**
 * What a series page shows beyond its episodes, read behind the page: the seasons' averages and gaps, the best
 * episodes, and how much is left. Null until it is read, and where it can't be.
 */
@Composable
internal fun rememberSeriesFacts(series: Item): SeriesFacts? {
    val env = LocalEnv.current
    val desk = SeriesRoom.desk(env)
    val ended by env.playbacks.collectAsState()
    var facts by remember(series.id, env) { mutableStateOf(desk.factsNow(series.id) ?: desk.factsBefore(series.id)) }
    LaunchedEffect(series.id, env, ended, Fresh.round, SeriesSet.tvmazeCheck, SeriesSet.timeLeft, KidsMode.on, env.demo) {
        try { facts = desk.facts(series) } catch (c: CancellationException) { throw c } catch (_: Exception) { }
    }
    return facts
}

/** True where this profile's series pages show scores: the setting is on, and the pages are not a child's. */
internal fun seriesScoresOn(): Boolean = SeriesSet.episodeScores && SeriesRoom.marks

/** Under a series' scores on its page: "3 seasons, 24 episodes, 17 hours left. At your pace, done by 14 February." */
@Composable
internal fun SeriesLeftLine(series: Item, foot: Boolean = false) {
    if (!SeriesSet.timeLeft) return
    val left = rememberSeriesFacts(series)?.left
    Box(Modifier.fillMaxWidth().animateContentSize()) {
        if (left != null) T(left, Type.meta, if (foot) Modifier.padding(start = G.gutter, end = G.gutter, top = 16.dp) else Modifier.padding(top = 8.dp), color = G.muted, maxLines = 3)
    }
}

/** What a season's chip adds to its name: " · 8.4", " · 8.4 · 11 of 13", " · Episode 6 is missing". Null until the series is read, and where there is nothing to add. */
@Composable
internal fun seasonTail(series: Item, s: Season): String? {
    if (!SeriesRoom.marks) return null
    return rememberSeriesFacts(series)?.grid?.row(s.number)?.mark(seriesScoresOn())?.let { " · $it" }
}

/** Under the seasons: what the chosen one lacks, in a full sentence. A series of one season has no chip to say its average, so it stands here. Nothing for a season with nothing to say. */
@Composable
internal fun SeasonNote(series: Item, s: Season, alone: Boolean) {
    if (!SeriesRoom.marks) return
    val row = rememberSeriesFacts(series)?.grid?.row(s.number) ?: return
    val words = listOfNotNull(row.average?.takeIf { alone && seriesScoresOn() }?.let { "Average score ${EpisodeGrids.write(it)}." }, row.note?.let { "$it." },
        row.count?.let { if (row.complete) "All $it aired episodes are here." else "$it aired episodes are here." }).joinToString(" ")
    if (words.isNotEmpty()) T(words, Type.meta, Modifier.padding(start = G.gutter, end = G.gutter, bottom = 8.dp), color = G.muted, maxLines = 4)
}

/**
 * "IMDb 8.3, series average 8.5" for the episode that plays, for the player to show while it is paused. Read at the
 * first pause and not before; null for a film, with the scores' setting off, and where the episode has no score.
 */
@Composable
fun pauseScore(env: TouchEnv, playing: Item?, paused: Boolean): String? {
    if (playing == null || !playing.isEpisode || !seriesScoresOn()) return null
    var line by remember(playing.id) { mutableStateOf<String?>(null) }
    var asked by remember(playing.id) { mutableStateOf(false) }
    LaunchedEffect(playing.id, paused) {
        if (!paused || asked) return@LaunchedEffect
        asked = true
        line = SeriesRoom.desk(env).pauseLine(playing)
    }
    return line
}

// ---------------------------------------------------------------- The grid

private fun tint(score: EpisodeScore): Color = Color(EpisodeGrids.TINTS[EpisodeGrids.band(score.value)])
private fun inkOn(score: EpisodeScore): Color = Color(if (EpisodeGrids.darkInk(EpisodeGrids.band(score.value))) EpisodeGrids.INK_DARK else EpisodeGrids.INK_LIGHT)

/** A score on its shade: the figure says it, the shade only helps the eye along a row. */
@Composable
internal fun ScoreBox(score: EpisodeScore, modifier: Modifier = Modifier, width: Dp = 44.dp) {
    Box(modifier.size(width, BOX_H).clip(RoundedCornerShape(G.rSmall)).background(tint(score)), contentAlignment = Alignment.Center) {
        T(score.text, Type.caption, color = inkOn(score), maxLines = 1)
    }
}

private val BOX_H = 32.dp
/** A cell is as large as a finger needs. Its shade stands a little inside it, so neighbours do not run together. */
private val CELL = 48.dp
private val SEASON_W = 40.dp
private val AVERAGE_W = 48.dp

private fun keyOf(c: GridCell) = "${c.season}|${c.number}|${c.episode?.id.orEmpty()}"

/** "12 Mar 2021" from a date as Silo writes it. */
private fun dayWords(iso: String): String {
    val p = iso.take(10).split('-')
    val month = p.getOrNull(1)?.toIntOrNull()?.let { MONTHS.getOrNull(it - 1) } ?: return iso
    return "${p.getOrNull(2)?.toIntOrNull() ?: return iso} $month ${p[0]}"
}

/** True where this episode's name and picture are kept back: spoilers are hidden, and the viewer has not reached it. */
private fun aheadOf(read: SeriesEpisodes?, id: String): Boolean = read?.ahead(id) == true

/**
 * A series' episodes as a grid of their scores, under its own tab of the series page: a line for each season, a
 * cell for each episode with its score as a figure on a shade that lightens as the score rises. Each season's
 * average ends its line and the series' own stands on top, over the five best episodes. A tap on an episode
 * opens its card, with Play. An episode the library lacks is an empty outlined cell.
 */
@Composable
internal fun EpisodeScoresSection(series: Item, onPlay: (Item, PlayRequest) -> Unit) {
    val env = LocalEnv.current
    val desk = SeriesRoom.desk(env)
    val loader = rememberLoad(series.id, env, SeriesSet.tvmazeCheck, env.demo) { desk.facts(series) }
    when (val l = loader.state) {
        Load.Waiting -> Skeleton(Bones.Rows, Modifier.height(320.dp))
        is Load.Failed -> Problem(l.message, Modifier.height(320.dp), onRetry = loader::retry)
        is Load.Done -> if (l.value.grid.rows.isEmpty()) T("No episodes on your server yet.", Type.body, Modifier.padding(horizontal = G.gutter, vertical = 16.dp))
        else ScoreGrid(series, l.value.grid, desk.shelf.last(series.id), onPlay)
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ScoreGrid(series: Item, grid: EpisodeGrid, read: SeriesEpisodes?, onPlay: (Item, PlayRequest) -> Unit) {
    var open by rememberSaveable(series.id) { mutableStateOf<String?>(null) }
    val guided = grid.rows.any { it.aired != null }
    val gaps = grid.rows.any { it.missing.isNotEmpty() }
    // Numbers over the columns, where every season counts from one.
    val numbered = remember(grid) { grid.rows.all { r -> r.cells.withIndex().all { (i, c) -> c.number == i + 1 } } }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp)) {
        Row(Modifier.padding(horizontal = G.gutter), verticalAlignment = Alignment.CenterVertically) {
            grid.average?.let { a ->
                ScoreBox(EpisodeScore(a, grid.from.firstOrNull() ?: ScoreFrom.Imdb), width = 56.dp)
                Gap(w = 12.dp)
            }
            Column {
                if (grid.average != null) T("Series average", Type.label, color = G.ink, maxLines = 1)
                T(listOfNotNull(grid.source ?: "No scores for these episodes on your server.", TvMaze.CREDIT.takeIf { guided }?.let { "$it." }).joinToString(" "), Type.caption, color = G.muted, maxLines = 2)
            }
        }
        if (grid.best.isNotEmpty()) {
            Gap(h = 16.dp)
            T("Best episodes", Type.title, Modifier.padding(horizontal = G.gutter).semantics { heading() }, color = G.ink, maxLines = 1)
            Gap(h = 8.dp)
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                grid.best.forEachIndexed { i, e -> BestCard(i + 1, e, aheadOf(read, e.id)) { open = grid.cell(e.id)?.let(::keyOf) } }
            }
        }
        Gap(h = 16.dp)
        T("Every episode", Type.title, Modifier.padding(horizontal = G.gutter).semantics { heading() }, color = G.ink, maxLines = 1)
        Gap(h = 4.dp)
        Row(Modifier.padding(start = G.gutter)) {
            // The seasons' names stay put while a long season is drawn along under the finger.
            Column {
                if (numbered) Gap(h = NUMBERS_H)
                grid.rows.forEach { r -> Box(Modifier.size(SEASON_W, CELL), contentAlignment = Alignment.CenterStart) { T(if (r.season.isSpecials) "SP" else "S${r.season.number}", Type.label, Modifier.semantics { contentDescription = if (r.season.isSpecials) "Specials" else "Season ${r.season.number}" }, color = G.inkDim, maxLines = 1) } }
            }
            Column(Modifier.weight(1f, fill = false).horizontalScroll(rememberScrollState())) {
                if (numbered) Row { repeat(grid.widest) { i -> Box(Modifier.size(CELL, NUMBERS_H), contentAlignment = Alignment.Center) { T("${i + 1}", Type.caption, Modifier.clearAndSetSemantics { }, color = G.muted, maxLines = 1) } } }
                grid.rows.forEach { r ->
                    Row { r.cells.forEach { c -> ScoreCell(c) { if (c.missing) Notice.show("Season ${c.season}, episode ${c.number} is not in your library.") else open = keyOf(c) } } }
                }
            }
            Column(Modifier.padding(end = G.gutter)) {
                if (numbered) Gap(h = NUMBERS_H)
                grid.rows.forEach { r -> Box(Modifier.size(AVERAGE_W, CELL), contentAlignment = Alignment.CenterEnd) { r.average?.let { T(EpisodeGrids.write(it), Type.label, Modifier.semantics { contentDescription = "Average ${EpisodeGrids.write(it)}" }, color = G.ink, maxLines = 1) } } }
            }
        }
        Gap(h = 12.dp)
        Legend(gaps)
    }
    val cell = open?.let { k -> grid.rows.firstNotNullOfOrNull { r -> r.cells.firstOrNull { keyOf(it) == k } } }
    val e = cell?.episode
    if (cell != null && e != null) LowSheet(onClose = { open = null }, beside = true) {
        EpisodeCard(cell, e, grid, aheadOf(read, e.id)) { open = null; onPlay(e, PlayRequest(e.id)) }
    }
}

private val NUMBERS_H = 24.dp

@Composable
private fun ScoreCell(c: GridCell, onClick: () -> Unit) {
    val score = c.score
    val shape = RoundedCornerShape(G.rSmall)
    val seen = c.episode?.let { Changed.played(it) } == true
    val said = "Season ${c.season}, episode ${c.number}, " + when { c.missing -> "not in your library"; score == null -> "no score"; else -> score.text } + if (seen) ", watched" else ""
    Box(Modifier.size(CELL).clickable(role = Role.Button, onClickLabel = if (c.missing) "Say what is missing" else "Show this episode", onClick = onClick).clearAndSetSemantics { contentDescription = said }.padding(2.dp), contentAlignment = Alignment.Center) {
        when {
            c.missing -> Box(Modifier.fillMaxSize().border(1.dp, G.ink.copy(alpha = 0.4f), shape))
            score == null -> Box(Modifier.fillMaxSize().clip(shape).background(G.fill(0.10f)), contentAlignment = Alignment.Center) { T("–", Type.caption, color = G.muted, maxLines = 1) }
            else -> Box(Modifier.fillMaxSize().clip(shape).background(tint(score)), contentAlignment = Alignment.Center) { T(score.text, Type.caption, color = inkOn(score), maxLines = 1) }
        }
    }
}

/** The six shades with the scores they stand for, and what an empty cell means. */
@Composable
private fun Legend(gaps: Boolean) {
    val words = listOf("Under 5", "5", "6", "7", "8", "9 and up")
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = G.gutter).clearAndSetSemantics { contentDescription = "The lighter the shade, the higher the score." + if (gaps) " An empty cell is an episode not in your library." else "" }, verticalAlignment = Alignment.CenterVertically) {
        words.forEachIndexed { i, w ->
            Box(Modifier.size(16.dp).clip(RoundedCornerShape(G.rSmall)).background(Color(EpisodeGrids.TINTS[i])))
            Gap(w = 4.dp)
            T(w, Type.caption, color = G.muted, maxLines = 1)
            Gap(w = 12.dp)
        }
        if (gaps) {
            Box(Modifier.size(16.dp).border(1.dp, G.ink.copy(alpha = 0.4f), RoundedCornerShape(G.rSmall)))
            Gap(w = 4.dp)
            T("Not in your library", Type.caption, color = G.muted, maxLines = 1)
        }
    }
}

/** One of the five best: its still with the score on it, its number and, once reached, its name. A tap opens its card. */
@Composable
private fun BestCard(place: Int, e: Item, hide: Boolean, onOpen: () -> Unit) {
    val env = LocalEnv.current
    val score = e.episodeScore()
    val seen = Changed.played(e)
    val name = e.title.takeIf { !(hide && (Roaming.hideEpisodeText || Roaming.hideEpisodeImages)) }
    val said = listOfNotNull("Number $place", e.episodeLabel, name, score?.let { "${it.from.label} ${it.text}" }, "Watched".takeIf { seen }).joinToString(", ")
    Column(Modifier.width(BEST_W).clickable(role = Role.Button, onClickLabel = "Show this episode", onClick = onOpen).clearAndSetSemantics { contentDescription = said }) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(G.rCard))) {
            Art(env.catalog.imageUrl(e.stillUrl ?: e.backdropUrl), e.title, if (hide && Roaming.hideEpisodeImages) Modifier.fillMaxSize().blur(18.dp) else Modifier.fillMaxSize(), named = false)
            score?.let { ScoreBox(it, Modifier.align(Alignment.BottomStart).padding(8.dp)) }
            if (seen) Tick(Modifier.align(Alignment.TopEnd).padding(8.dp))
        }
        Gap(h = 8.dp)
        T(listOfNotNull(e.episodeLabel, name).joinToString("  "), Type.label, color = G.ink, maxLines = 1)
        T(listOfNotNull(score?.from?.label, e.airDate?.let { "Aired " + dayWords(it) }).joinToString("  ·  "), Type.caption, color = G.muted, maxLines = 1)
    }
}

private val BEST_W = 208.dp

/** One episode of the grid on a sheet: its name, when it aired, its score, and Play. */
@Composable
private fun EpisodeCard(c: GridCell, e: Item, grid: EpisodeGrid, ahead: Boolean, onPlay: () -> Unit) {
    val env = LocalEnv.current
    val begun = Changed.progress(e) != null
    // An episode not yet reached keeps its name to itself, as its picture does.
    val hideName = ahead && (Roaming.hideEpisodeText || Roaming.hideEpisodeImages)
    Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 16.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(G.rCard))) {
            Art(env.catalog.imageUrl(e.stillUrl ?: e.backdropUrl), e.title, if (ahead && Roaming.hideEpisodeImages) Modifier.fillMaxSize().blur(18.dp) else Modifier.fillMaxSize(), named = false)
            if (Changed.played(e)) Tick(Modifier.align(Alignment.TopEnd).padding(8.dp))
        }
        Gap(h = 16.dp)
        T("Season ${c.season}, episode ${c.number}", Type.caption, color = G.muted, maxLines = 1)
        T(if (hideName) "Episode ${c.number}" else e.title, Type.lead, Modifier.semantics { heading() }, color = G.ink, maxLines = 2)
        e.airDate?.let { T("Aired " + dayWords(it), Type.meta, maxLines = 1) }
        Gap(h = 12.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            val score = c.score
            if (score != null) { ScoreBox(score); Gap(w = 12.dp); T(score.from.label, Type.label, color = G.ink, maxLines = 1) }
            else T("No score on your server", Type.meta, maxLines = 1)
        }
        grid.row(c.season)?.average?.let { T("Season average ${EpisodeGrids.write(it)}" + (grid.average?.let { a -> ", series ${EpisodeGrids.write(a)}" } ?: ""), Type.caption, Modifier.padding(top = 8.dp), color = G.muted, maxLines = 1) }
        Gap(h = 16.dp)
        WideButton(if (begun) "Resume" else "Play", Icons.play, primary = true, onClick = onPlay)
    }
}
