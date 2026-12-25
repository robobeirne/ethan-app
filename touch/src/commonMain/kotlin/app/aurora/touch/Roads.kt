package app.aurora.touch

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.PlayRequest
import app.aurora.silo.discover.Directors
import app.aurora.silo.discover.SagaStop
import app.aurora.silo.discover.Sagas
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.ProgressLine
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.design.tap
import app.aurora.touch.library.Shelves
import app.aurora.touch.library.roadLine
import kotlin.math.PI
import kotlin.math.sin

/**
 * Every saga, director or actor the server holds two titles of, as road cards: in progress
 * first, then not started, then finished.
 */
@Composable
fun RoadsScreen(which: String, width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val profile = env.store.profile?.id
    val plays by env.playbacks.collectAsState()
    val load = rememberLoad(which, env.demo, profile, plays) {
        when (which) { "directors" -> Shelves.directors(env.catalog, profile); "actors" -> Shelves.actors(env.catalog, profile); else -> Shelves.sagas(env.catalog, profile) }
    }
    val name = when (which) { "directors" -> "Directors"; "actors" -> "Actors"; else -> "Sagas" }
    SkyBox(follow = true) { Column(Modifier.fillMaxSize()) {
        BackBar(name)
        when (val s = load.state) {
            Load.Waiting -> Waiting()
            is Load.Failed -> Problem(s.message, onRetry = load::retry)
            is Load.Done -> if (s.value.isEmpty()) when (which) {
                "actors" -> EmptyNote("No actors to follow yet", "An actor shows here once your server holds two of their best-known films.")
                "directors" -> EmptyNote("No directors to follow yet", "A director shows here once your server holds two of their films.")
                else -> EmptyNote("No sagas on your server yet", "A saga shows here once your server holds two of its titles.")
            } else {
                val roads = s.value
                LazyVerticalGrid(
                    GridCells.Fixed(if (width >= 600) 2 else 1), Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = G.gutter, end = G.gutter, bottom = foot(32)),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        val going = roads.count { it.started && !it.complete }
                        val done = roads.count { it.complete }
                        val what = when (which) { "directors" -> "directors"; "actors" -> "actors"; else -> "roads" }
                        T(listOfNotNull("${roads.size} $what with films on your server".let { if (which == "sagas") "${roads.size} roads on your server" else it },
                            going.takeIf { it > 0 }?.let { "$it in progress" }, done.takeIf { it > 0 }?.let { "$it finished" }).joinToString(" · "), Type.body, color = G.inkDim)
                    }
                    items(roads, key = { it.saga.id }) { r -> SagaCard(r) { nav.open(Page.Saga(r.saga.id)) } }
                }
            }
        }
    } }
}

private val ROAD_H = 284.dp
private val CELL_W = 118.dp
private val POSTER_W = 96.dp
private val POSTER_H = 144.dp
private val SWING = 16.dp
private val LABEL_H = 22.dp

private fun nodeY(index: Int) = LABEL_H + POSTER_H + 12.dp + if (index % 2 == 0) 0.dp else SWING * 2

/**
 * One road: every title a stop, in release order or the order the story happens. Stops you
 * watched are lit in the road's colour, the next is ringed, titles the server lacks stand as
 * locked signs, and the road ends at the film still to come.
 */
@Composable
fun SagaScreen(id: String) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val saga = remember(id, env.demo) { env.catalog.roadOf(id) }
    if (saga == null) { SkyBox { Column { BackBar(""); EmptyNote("Nothing here", "This is not a saga, a director, an actor or a prize this app knows.") } }; return }
    val tint = Color(saga.accent)
    val lit = tint.copy(alpha = 0.6f).compositeOver(Color.White)
    val plays by env.playbacks.collectAsState()
    val load = rememberLoad(id, env.demo, env.store.profile?.id, plays) { if (saga.person) Directors.road(env.catalog, saga) else Sagas.road(env.catalog, saga) }
    var byStory by rememberSaveable(id) { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(G.ground)) {
        when (val s = load.state) {
            Load.Waiting -> Column { BackBar(saga.name); Waiting() }
            is Load.Failed -> Column { BackBar(saga.name); Problem(s.message, onRetry = load::retry) }
            is Load.Done -> {
                val road = remember(s.value, byStory) { if (saga.person) s.value else Sagas.road(saga, s.value.stops.mapNotNull { it.item }, byStory && saga.hasStoryOrder) }
                if (road.owned == 0) {
                    Column {
                        BackBar(saga.name)
                        when {
                            saga.person -> EmptyNote("No ${saga.name} films on your server", "None of the ${saga.titles.size} films in the list are here yet.")
                            saga.award -> EmptyNote("No ${saga.name.lowercase()} on your server", "None of the ${saga.titles.size} winners are here yet.")
                            else -> EmptyNote("${saga.name} is not on your server", "None of its ${saga.titles.size} titles are here yet.")
                        }
                    }
                    return@Box
                }
                val next = road.next
                val lead = next?.item ?: road.stops.first { it.owned }.item
                Box(Modifier.fillMaxWidth().aspectRatio(1.6f).fade(Brush.verticalGradient(0.4f to Color.Black, 1f to Color.Transparent))) {
                    Art(env.catalog.imageUrl(lead?.backdropUrl ?: lead?.seriesBackdropUrl), lead?.title.orEmpty(), Modifier.fillMaxSize(), placeholder = Color.Transparent)
                }
                Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(tint.copy(alpha = 0.16f), Color.Transparent), center = Offset(0f, 0f), radius = 1300f)))
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    BackBar("")
                    Column(Modifier.padding(horizontal = G.gutter)) {
                        Spacer(Modifier.height(40.dp))
                        T(when {
                            saga.actor -> "ACTOR · ${road.stops.size} FILMS"
                            saga.director -> "DIRECTOR · ${road.stops.size} FILMS"
                            saga.award -> "AWARD · ${saga.titles.size} WINNERS"
                            saga.best -> "THE CRITICS' CHOICE · ${saga.titles.size} ${if (saga.titles.all { it.series }) "SERIES" else "FILMS"}"
                            else -> "SAGA · ${saga.titles.size} TITLES" + if (road.byStory) " · STORY ORDER" else ""
                        }, Type.caption, color = lit, shadow = true)
                        T(saga.name, Type.marquee, size = 40.sp, shadow = true)
                        T(roadLine(road), Type.meta, shadow = true)
                        Gap(h = 8.dp)
                        ProgressLine(road.progress, Modifier.width(220.dp), height = 4.dp)
                        Gap(h = 14.dp)
                        val target = next ?: road.stops.first { it.owned }
                        val item = target.item!!
                        PillButton(when {
                            next == null -> "Watch again: ${item.title}"
                            item.progress != null -> "Resume ${item.title}"
                            road.started -> "Next: ${item.title}"
                            else -> "Start: ${item.title}"
                        }, Icons.Filled.PlayArrow, primary = true, onClick = {
                            if (env.demo) nav.open(Page.Title(item.detailTarget, item.title)) else env.play(item, PlayRequest(item.playTarget))
                        })
                        if (saga.hasStoryOrder) {
                            Gap(h = 10.dp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Chip("Release order", selected = !byStory) { byStory = false }
                                Chip("Story order", selected = byStory) { byStory = true }
                            }
                        }
                        saga.finale?.let { f ->
                            val days = Sagas.daysUntil(f.date, app.aurora.silo.today())
                            if (days != null && days in -42..365) {
                                Gap(h = 10.dp)
                                T(if (days > 1) "$days days to ${f.title}" else if (days == 1L) "${f.title} opens tomorrow" else if (days == 0L) "${f.title} opens today" else "${f.title} is in cinemas now",
                                    Type.label, color = lit)
                            }
                        }
                    }
                    Gap(h = 12.dp)
                    val stops = road.stops
                    val nextAt = stops.indexOf(next).takeIf { it >= 0 } ?: stops.indexOfFirst { it.owned }
                    LazyRow(Modifier.fillMaxWidth().height(ROAD_H), state = rememberLazyListState((nextAt - 1).coerceAtLeast(0)),
                        contentPadding = PaddingValues(start = G.gutter - 11.dp, end = G.gutter)) {
                        itemsIndexed(stops, key = { _, s -> s.title.title + s.title.year }) { i, s ->
                            val chapter = s.title.chapter.takeIf { !road.byStory && it.isNotEmpty() && stops.getOrNull(i - 1)?.title?.chapter != it }
                            RoadStop(s, i, tint, s == next, chapter)
                        }
                        saga.finale?.let { f -> item("finale") { RoadEnd(f.title, f.date, stops.size, tint) } }
                    }
                    Spacer(Modifier.height(foot(24)))
                }
            }
        }
    }
}

/** The road through one cell: half a wave, so neighbouring cells draw one winding road. */
@Composable
private fun RoadPiece(index: Int, tint: Color, lit: Boolean, node: String, ends: Boolean = false) {
    val ground = G.ground
    val muted = G.muted
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val mid = (LABEL_H + POSTER_H + 12.dp + SWING).toPx()
        val a = SWING.toPx() * if (index % 2 == 0) -1 else 1
        val path = Path()
        val to = if (ends) w / 2 else w
        var x = 0f
        while (x <= to + 0.5f) {
            val y = mid + a * sin(PI * x / w).toFloat()
            if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
            x += w / 24
        }
        drawPath(path, if (lit) tint.copy(alpha = 0.55f).compositeOver(Color(0xFF26262A)) else Color(0xFF2C2C31), style = Stroke(11.dp.toPx(), cap = if (ends) StrokeCap.Round else StrokeCap.Butt))
        drawPath(path, Color.White.copy(alpha = if (lit) 0.55f else 0.28f), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 7.dp.toPx()))))
        val c = Offset(w / 2, mid + a)
        val r = 7.5.dp.toPx()
        when (node) {
            "watched" -> {
                drawCircle(tint, r, c); drawCircle(Color.White, r, c, style = Stroke(1.5.dp.toPx()))
                val k = r * 0.5f
                drawPath(Path().apply { moveTo(c.x - k, c.y); lineTo(c.x - k * 0.2f, c.y + k * 0.7f); lineTo(c.x + k, c.y - k * 0.6f) }, Color.White, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            }
            "next" -> { drawCircle(Color.White, r + 1.dp.toPx(), c); drawCircle(tint, r + 3.5.dp.toPx(), c, style = Stroke(2.5.dp.toPx())) }
            "owned" -> { drawCircle(ground, r, c); drawCircle(Color.White.copy(alpha = 0.8f), r, c, style = Stroke(2.dp.toPx())) }
            "missing" -> { drawCircle(ground, r, c); drawCircle(muted, r, c, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f)))) }
            else -> { drawCircle(tint, r + 2.dp.toPx(), c); drawCircle(Color.White, r + 2.dp.toPx(), c, style = Stroke(2.dp.toPx())) }
        }
    }
}

@Composable
private fun RoadStop(stop: SagaStop, index: Int, tint: Color, isNext: Boolean, chapter: String?) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val item = stop.item
    Box(Modifier.width(CELL_W).height(ROAD_H)) {
        RoadPiece(index, tint, stop.watched, when { stop.watched -> "watched"; isNext -> "next"; stop.owned -> "owned"; else -> "missing" })
        if (chapter != null) T(chapter.uppercase(), Type.caption, Modifier.padding(start = 11.dp).width(CELL_W * 3), color = tint.copy(alpha = 0.6f).compositeOver(Color.White), size = 13.sp, maxLines = 1)
        val top = nodeY(index) - 12.dp - POSTER_H
        val card = Modifier.offset(x = (CELL_W - POSTER_W) / 2, y = top).width(POSTER_W)
        if (item != null) {
            Box(card) { PosterCard(item, env.catalog, Modifier.width(POSTER_W), named = false) { nav.open(Page.Title(item.detailTarget, item.title)) } }
        } else {
            val radius = G.cardRadius
            Box(card.height(POSTER_H).clip(RoundedCornerShape(radius)).background(Color(0xFF151518)).drawBehind {
                drawRoundRect(Color.White.copy(alpha = 0.25f), cornerRadius = CornerRadius(radius.toPx()),
                    style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))))
            }.tap("${stop.title.title}, ${stop.title.year}. Not on your server. Search for it", null) { nav.searchFor(stop.title.title) }) {
                Column(Modifier.fillMaxSize().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Gap(h = 10.dp)
                    Icon(Icons.Filled.Lock, null, Modifier.size(18.dp), tint = G.muted)
                    Gap(h = 8.dp)
                    T(stop.title.title, Type.caption, color = G.inkDim, align = TextAlign.Center, maxLines = 4)
                }
                T("Not on server", Type.caption, Modifier.align(Alignment.BottomCenter).padding(bottom = 7.dp), color = G.muted, maxLines = 1)
            }
        }
        Column(Modifier.offset(y = LABEL_H + POSTER_H + 12.dp + SWING * 2 + 14.dp).padding(horizontal = 6.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            T(stop.title.title, Type.label, color = if (stop.owned) G.ink else G.muted, align = TextAlign.Center, maxLines = 2, size = 13.sp)
            T("${stop.title.year}" + if (stop.title.series) " · Series" else "", Type.caption, color = G.muted, maxLines = 1)
        }
    }
}

/** Where the road stops for now: the film still to come, with its date. */
@Composable
private fun RoadEnd(title: String, date: String, index: Int, tint: Color) {
    val days = Sagas.daysUntil(date, app.aurora.silo.today())
    val lit = tint.copy(alpha = 0.6f).compositeOver(Color.White)
    Box(Modifier.width(CELL_W + 20.dp).height(ROAD_H)) {
        Box(Modifier.width(CELL_W).height(ROAD_H)) { RoadPiece(index, tint, false, "finale", ends = true) }
        val top = nodeY(index) - 12.dp - POSTER_H
        Box(Modifier.offset(x = (CELL_W - POSTER_W) / 2, y = top).size(POSTER_W, POSTER_H).clip(RoundedCornerShape(G.cardRadius))
            .background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.5f).compositeOver(Color(0xFF151518)), Color(0xFF151518))))) {
            Column(Modifier.fillMaxSize().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.Flag, null, Modifier.size(18.dp), tint = lit)
                Gap(h = 4.dp)
                T(if ((days ?: 1) > 0) "TO COME" else "OUT NOW", Type.caption, color = lit, maxLines = 1)
                Gap(h = 4.dp)
                T(title, Type.label, align = TextAlign.Center, maxLines = 3, size = 14.sp)
            }
            if (days != null && days > 0) T(if (days == 1L) "1 day" else "$days days", Type.marquee, Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp), color = lit, size = 20.sp)
        }
        Column(Modifier.offset(y = LABEL_H + POSTER_H + 12.dp + SWING * 2 + 14.dp).width(CELL_W).padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            T("In cinemas", Type.label, align = TextAlign.Center, maxLines = 1, size = 13.sp)
            T(app.aurora.touch.library.shortDate(date), Type.caption, color = G.muted, maxLines = 1)
        }
    }
}
