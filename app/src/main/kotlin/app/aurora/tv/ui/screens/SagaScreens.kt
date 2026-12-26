package app.aurora.tv.ui.screens

import androidx.compose.foundation.layout.widthIn
import app.aurora.tv.ui.components.CardRow
import kotlinx.datetime.toKotlinLocalDate

import app.aurora.tv.Brand
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.discover.Directors
import app.aurora.silo.discover.Saga
import app.aurora.silo.Item
import app.aurora.silo.discover.SagaRoad
import app.aurora.silo.discover.SagaStop
import app.aurora.silo.discover.Sagas
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Backdrop
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.EmptyNote
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.PivotSpec
import app.aurora.tv.ui.components.PosterCard
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Today
import app.aurora.tv.ui.theme.Type
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

/** A saga's own colour. */
/** A road's own colour. In a look without colour it is a pale grey, as everything else there. */
private val Saga.tint: Color get() = if (app.aurora.tv.ui.theme.Look.now.spec.mono) Color(0xFFC9C9C9) else Color(accent)

/** "12 of 30 watched · 4 missing": where a profile stands on a road. */
fun roadLine(r: SagaRoad): String = listOfNotNull(
    if (r.complete) "All ${r.owned} watched" else "${r.watched} of ${r.owned} watched",
    // A director's table is their whole career: what the server lacks is "not here", short enough for a tile.
    r.missing.takeIf { it > 0 }?.let { if (r.saga.person) "$it not here" else "$it missing" },
).joinToString(" · ")

/** What a road asks for next, in a few words. */
fun roadNext(r: SagaRoad): String {
    val n = r.next ?: return if (r.saga.person || r.saga.pick) "You have seen every one here" else "Road complete"
    // A prize is no story: any winner is a fine next film, so the road names the oldest one not seen.
    return (if (r.saga.pick) "Not seen yet: " else if (r.started) "Next: " else "Starts with ") + n.title.title
}

/** "9 days to Avengers: Doomsday", while a finale is a year or less away, and for six weeks after it opens. */
fun finaleLine(saga: Saga, today: LocalDate): String? {
    val f = saga.finale ?: return null
    val days = Sagas.daysUntil(f.date, today.toKotlinLocalDate()) ?: return null
    return when {
        days > 365 || days < -42 -> null
        days > 1 -> "$days days to ${f.title}"
        days == 1L -> "${f.title} opens tomorrow"
        days == 0L -> "${f.title} opens today"
        else -> "${f.title} is in cinemas now"
    }
}

/**
 * Every saga the server holds two titles of, as cards: in progress first, then roads not
 * started, then the finished ones. Each card says how far along the profile is and what comes next.
 */
@Composable
fun SagasScreen(directors: Boolean = false, actors: Boolean = false) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val loader = rememberLoader((if (actors) "actors" else if (directors) "directors" else "sagas") to Triple(graph.store.profile?.id, graph.demo, graph.homeTick)) {
        if (actors) graph.lounge.actorRoads() else if (directors) graph.lounge.directorRoads() else graph.lounge.roads()
    }
    val spot = app.aurora.tv.ui.components.rememberSpot()
    app.aurora.tv.ui.theme.SkyBox(follow = true) {
        when (val l = loader.load) {
            Load.Loading -> Centered {
                Column(horizontalAlignment = Alignment.CenterHorizontally) { Spinner(36.dp); Gap(h = 12.dp); T(if (actors) "Finding your actors" else if (directors) "Finding your directors" else "Finding the roads on your server", Type.body) }
            }
            is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
            is Load.Ready -> if (l.value.isEmpty()) {
                if (actors) app.aurora.tv.ui.components.EmptySpot("No actors to follow yet", "An actor shows here once your server holds two of their best-known films: De Niro, Streep, Pacino, Blanchett and seventy more.", app.aurora.tv.ui.components.Icons.person)
                else if (directors) app.aurora.tv.ui.components.EmptySpot("No directors to follow yet", "A director shows here once your server holds two of their films: Scorsese, Tarantino, Nolan, Spielberg and fifty more.", app.aurora.tv.ui.components.Icons.film)
                else app.aurora.tv.ui.components.EmptySpot("No sagas on your server yet", "A saga shows here once your server holds two of its titles: Marvel, Star Wars, Bond, Harry Potter and thirty more.", app.aurora.tv.ui.components.Icons.film)
            } else {
                val roads = l.value
                spot.open(roads.map { it.saga.id })
                LazyVerticalGrid(
                    GridCells.Fixed(2), Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = G.contentX, end = G.safeX, top = G.safeTop + 8.dp, bottom = G.safeBottom + 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(span = { GridItemSpan(2) }) {
                        Column(Modifier.padding(bottom = 8.dp)) {
                            MarqueeText(if (actors) "Actors" else if (directors) "Directors" else "Sagas", 40.sp)
                            val going = roads.count { it.started && !it.complete }
                            val done = roads.count { it.complete }
                            T(listOfNotNull(if (actors) (if (roads.size == 1) "1 actor with films on your server" else "${roads.size} actors with films on your server")
                                else if (directors) (if (roads.size == 1) "1 director with films on your server" else "${roads.size} directors with films on your server")
                                else if (roads.size == 1) "1 road on your server" else "${roads.size} roads on your server",
                                going.takeIf { it > 0 }?.let { "$it in progress" }, done.takeIf { it > 0 }?.let { "$it finished" }).joinToString(" · "), Type.body)
                        }
                    }
                    itemsIndexed(roads, key = { _, r -> r.saga.id }) { i, r -> SagaCard(r, null, spot.here(r.saga.id).fillMaxWidth()) { nav.go(Route.Saga(r.saga.id)) } }
                }
                LaunchedEffect(Unit) { spot.focus.focusSoon() }
            }
        }
    }
}

@Composable
internal fun SagaCard(r: SagaRoad, fr: FocusRequester?, modifier: Modifier = Modifier.fillMaxWidth(), onFocus: (Boolean) -> Unit = {}, onClick: () -> Unit) {
    val tint = r.saga.tint
    val owned = r.stops.filter { it.owned }
    // The next stop leads the fan of posters, so the card shows where the road goes.
    val face = directorFace(r.saga)
    val fan = (listOfNotNull(r.next) + owned).distinctBy { it.item!!.id }.take(if (face != null) 2 else 3)
    // A face stands clear of the posters: a portrait half under a poster reads as one more film.
    val lead = if (face != null) 70.dp else 0.dp
    val countdown = finaleLine(r.saga, Today.date)
    Focusable(onClick, modifier.height(122.dp), shape = RoundedCornerShape(G.rCard), scale = 1.03f, focusRequester = fr, onFocus = onFocus,
        label = "${r.saga.name}. ${roadLine(r)}. ${roadNext(r)}", aura = fan.firstOrNull()?.item?.posterUrl,
        land = (r.next?.item ?: owned.firstOrNull()?.item)?.let { it.backdropUrl ?: it.seriesBackdropUrl }) {
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(tint.copy(alpha = 0.3f).compositeOver(G.surface), G.surface))))
        Row(Modifier.fillMaxSize().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(lead + 62.dp + 26.dp * (fan.size - 1).coerceAtLeast(0)).height(96.dp)) {
                fan.reversed().forEachIndexed { i, s ->
                    val at = fan.size - 1 - i
                    Art(s.item?.posterUrl ?: s.item?.seriesPosterUrl, Modifier.offset(x = lead + 26.dp * at).size(62.dp, 93.dp).clip(RoundedCornerShape(G.rSmall)))
                }
                if (face != null) Portrait(face, tint, Modifier.size(62.dp, 93.dp))
            }
            Gap(w = 16.dp)
            Column(Modifier.weight(1f)) {
                MarqueeText(r.saga.name, 28.sp, color = tint.copy(alpha = 0.55f).compositeOver(Color.White))
                T(roadLine(r), Type.meta, maxLines = 1)
                Gap(h = 8.dp)
                TintBar(r.progress, tint, Modifier.fillMaxWidth(0.9f))
                Gap(h = 8.dp)
                T(roadNext(r), Type.caption, color = G.inkDim, maxLines = 1)
                if (countdown != null) T(countdown, Type.caption, color = tint.copy(alpha = 0.6f).compositeOver(Color.White), maxLines = 1)
            }
        }
        if (r.complete) Box(Modifier.align(Alignment.TopEnd).padding(12.dp).size(22.dp).background(tint, RoundedCornerShape(G.rCard)), contentAlignment = Alignment.Center) {
            Icon(Icons.check, 13.dp, Color.Black)
        }
    }
}

/**
 * A director's portrait from the server, or null: a saga has none, the server may know no
 * face, and Settings turns faces off with the logos.
 */
@Composable
private fun directorFace(saga: Saga): String? {
    val graph = LocalGraph.current
    if (!saga.person || !graph.settings.brandLogos) return null
    var face by remember(saga.id, graph.demo) { mutableStateOf(graph.faces.known(saga.name)) }
    LaunchedEffect(saga.id, graph.demo) { if (face == null) face = graph.faces.of(saga.name, saga.credits) }
    return face
}

/** A face in black and white under a wash of the road's colour, so any photograph sits in the page. */
@Composable
private fun Portrait(url: String, tint: Color, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(G.rSmall))) {
        Art(url, Modifier.fillMaxSize(), alignment = Alignment.TopCenter, mono = true)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.10f), tint.copy(alpha = 0.34f)))))
    }
}

/**
 * One saga as a road: every title a stop, in release order or the order the story happens.
 * Stops you watched are lit in the saga's colour, the next one is marked, titles the server
 * lacks stand as locked signs, and the road ends at the film still to come, with the days
 * until it opens.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SagaScreen(id: String) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val saga = remember(id, graph.demo) { graph.catalog.roadOf(id) }
    if (saga == null) { app.aurora.tv.ui.theme.SkyBox { app.aurora.tv.ui.components.EmptySpot("Nothing here", "This is not a saga, a director, an actor or a prize ${Brand.NAME} knows.", app.aurora.tv.ui.components.Icons.film) }; return }
    val tint = saga.tint
    val lit = tint.copy(alpha = 0.6f).compositeOver(Color.White)
    val loader = rememberLoader(Triple("saga", id, Triple(graph.store.profile?.id, graph.demo, graph.homeTick))) { if (saga.person) Directors.road(graph.catalog, saga) else Sagas.road(graph.catalog, saga) }
    val byStory = saga.hasStoryOrder && id in graph.settings.sagaStory.split(",")
    val playFocus = remember { FocusRequester() }
    val nextFocus = remember { FocusRequester() }
    var focusedStop by remember { mutableStateOf<SagaStop?>(null) }
    val spot = app.aurora.tv.ui.components.rememberSpot(id)
    var menu by remember { mutableStateOf<Item?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    Box(Modifier.fillMaxSize().background(G.ground)) {
        when (val l = loader.load) {
            Load.Loading -> {
                // The picture that came here with its card stays while the road loads.
                app.aurora.tv.ui.nav.Lift.pictureOf(id, "saga:")?.let { Backdrop(it) }
                var late by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { kotlinx.coroutines.delay(700); late = true }
                if (late) Centered { Spinner(36.dp) }
            }
            is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
            is Load.Ready -> {
                // A director's road already holds the films the server credits beyond the table.
                val road = remember(l.value, byStory) { if (saga.person) l.value else Sagas.road(saga, l.value.stops.mapNotNull { it.item }, byStory) }
                if (road.owned == 0) {
                    if (saga.person) app.aurora.tv.ui.components.EmptySpot("No ${saga.name} films on your server", "None of the ${saga.titles.size} films in the list are here yet.", app.aurora.tv.ui.components.Icons.film)
                    else if (saga.best) app.aurora.tv.ui.components.EmptySpot("None of the ${saga.name.lowercase()} on your server", "The critics’ ${saga.titles.size} favourites of the year. None are here yet.", app.aurora.tv.ui.components.Icons.film)
                    else if (saga.award) app.aurora.tv.ui.components.EmptySpot("No ${saga.name.lowercase()} on your server", "None of the ${saga.titles.size} winners are here yet.", app.aurora.tv.ui.components.Icons.film)
                    else app.aurora.tv.ui.components.EmptySpot("${saga.name} is not on your server", "None of its ${saga.titles.size} titles are here yet.", app.aurora.tv.ui.components.Icons.film)
                }
                else {
                    val next = road.next
                    val lead = focusedStop?.item ?: next?.item ?: road.stops.first { it.owned }.item
                    Backdrop(lead?.backdropUrl ?: lead?.seriesBackdropUrl)
                    Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(tint.copy(alpha = 0.16f), Color.Transparent), center = Offset(0f, 0f), radius = 1300f)))
                    // Ground under the road, so its signs read over any artwork.
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(400.dp).background(Brush.verticalGradient(0f to Color.Transparent, 0.22f to G.ground.copy(alpha = 0.86f), 0.4f to G.ground.copy(alpha = 0.95f), 1f to G.ground)))

                    // A small line stands over the name here, so the block starts a step higher than a page's title does.
                    Column(Modifier.padding(start = G.contentX, top = G.safeTop).width(560.dp)) {
                        val face = directorFace(saga)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (face != null) { Portrait(face, tint, Modifier.size(66.dp, 99.dp)); Gap(w = 16.dp) }
                            Column {
                                T(when {
                                    saga.actor -> "Actor · ${road.stops.size} films"
                                    saga.director -> "Director · ${road.stops.size} films"
                                    saga.award -> "Award · ${saga.titles.size} winners"
                                    saga.best -> "The critics’ choice · ${saga.titles.size} ${if (saga.titles.all { it.series }) "series" else "films"}"
                                    else -> "Saga · ${saga.titles.size} titles" + if (road.byStory) ", in story order" else ""
                                }, Type.caption, color = lit)
                                MarqueeText(saga.name, 40.sp, shadow = true)
                                T(roadLine(road), Type.meta, shadow = true)
                                Gap(h = 8.dp)
                                TintBar(road.progress, tint, Modifier.width(260.dp))
                            }
                        }
                        Gap(h = 16.dp)
                        Row(Modifier.focusProperties { down = nextFocus }, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            val target = next ?: road.stops.first { it.owned }
                            val item = target.item!!
                            val label = when {
                                next == null -> "Watch again: ${item.title}"
                                item.progress != null -> "Resume ${item.title}"
                                road.started -> "Next: ${item.title}"
                                else -> "Start: ${item.title}"
                            }
                            PillButton(label, Icons.play, modifier = spot.here(PLAY), focusRequester = playFocus, onClick = { openItem(nav, item, true) })
                            if (saga.hasStoryOrder) {
                                fun order(story: Boolean) {
                                    val ids = graph.settings.sagaStory.split(",").filter { it.isNotBlank() && it != id }
                                    graph.settings.sagaStory = (if (story) ids + id else ids).joinToString(",")
                                }
                                Chip("Release order", !byStory) { order(false) }
                                Chip("Story order", byStory) { order(true) }
                            }
                        }
                    }

                    // The film still to come, counted down in the corner.
                    saga.finale?.let { f ->
                        val days = Sagas.daysUntil(f.date, Today.date.toKotlinLocalDate())
                        if (days != null && days in -42..365) Column(Modifier.align(Alignment.TopEnd).padding(top = G.safeTop, end = G.safeX), horizontalAlignment = Alignment.End) {
                            if (days > 0) {
                                MarqueeText("$days", 84.sp, color = lit, shadow = true)
                                T(if (days == 1L) "DAY TO" else "DAYS TO", Type.caption, color = G.ink, shadow = true)
                            } else T(if (days == 0L) "IN CINEMAS TODAY" else "IN CINEMAS NOW", Type.caption, color = lit, shadow = true)
                            MarqueeText(f.title, 28.sp, shadow = true)
                        }
                    }

                    val stops = road.stops
                    val nextAt = stops.indexOf(next).takeIf { it >= 0 } ?: stops.indexOfFirst { it.owned }
                    // Back from a stop lands on that stop. A first visit starts on the button.
                    val at = spot.open(listOf(PLAY) + stops.map { it.title.title }) - 1
                    val state = rememberLazyListState(initialFirstVisibleItemIndex = ((if (at >= 0) at else nextAt) - 1).coerceAtLeast(0))
                    val density = LocalDensity.current
                    val pivot = remember(density) { PivotSpec(with(density) { 130.dp.toPx() }) }
                    // Few stops: the road still crosses the screen.
                    val count = stops.size + if (saga.finale != null) 1 else 0
                    val cell = maxOf(CELL_W, minOf(200.dp, (960.dp - G.contentX - G.safeX + 12.dp) / count.coerceAtLeast(1)))
                    CompositionLocalProvider(LocalBringIntoViewSpec provides pivot, LocalCell provides cell) {
                        CardRow(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(bottom = G.safeBottom - 8.dp).height(ROAD_H), state = state,
                            // The first poster stands on the page's own margin.
                            contentPadding = PaddingValues(start = (G.contentX - (cell - POSTER_W) / 2).coerceAtLeast(0.dp), end = G.safeX)) {
                            itemsIndexed(stops, key = { _, s -> s.title.title }) { i, s ->
                                // In release order each chapter is named where it begins.
                                val chapter = s.title.chapter.takeIf { !road.byStory && it.isNotEmpty() && stops.getOrNull(i - 1)?.title?.chapter != it }
                                RoadStop(s, i, tint, s == next, chapter, i == stops.lastIndex && saga.finale == null, if (i == nextAt) nextFocus else null, spot.here(s.title.title), onMenu = { menu = it }, onFocus = { if (it) focusedStop = s },
                                    onMissing = { graph.pendingSearch = s.title.title; nav.home(Tab.Search); nav.newSearch = false })
                            }
                            saga.finale?.let { f -> item("finale") { RoadEnd(f.title, f.date, stops.size, tint) } }
                        }
                    }
                    LaunchedEffect(Unit) { spot.focus.focusSoon() }
                }
            }
        }
        app.aurora.tv.ui.components.ActionPanel(menu, menu?.let { app.aurora.tv.ui.components.cardActions(it, null, graph.catalog, nav, scope, hide = {}, refresh = loader::retry, canClearProgress = graph.features.clearProgress) }.orEmpty()) { menu = null }
    }
}

/** The road's own button, among the keys of its stops. */
private const val PLAY = "\u0000play"
private val ROAD_H = 305.dp
/** A stop is at least this wide. A short road spreads its stops over the whole screen. */
private val CELL_W = 160.dp
private val LocalCell = androidx.compose.runtime.compositionLocalOf { CELL_W }
/** Clear air between a poster and the road under it. */
private val ROAD_GAP = 18.dp
private val POSTER_W = 122.dp
private val POSTER_H = 183.dp
/** How far the road swings above and below its middle. */
private val SWING = 9.dp
private val LABEL_H = 30.dp

/** Where the road passes a cell's sign: high for even stops, low for odd ones, so the road winds. */
private fun nodeY(index: Int) = LABEL_H + POSTER_H + ROAD_GAP + if (index % 2 == 0) 0.dp else SWING * 2

/**
 * The road through one cell: half a wave, rising to the sign in an even cell and dipping to it
 * in an odd one. Neighbouring halves meet at the same height and slope, so the cells draw one road.
 */
@Composable
private fun RoadPiece(index: Int, tint: Color, lit: Boolean, node: String, ends: Boolean = false, begins: Boolean = index == 0) {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val mid = (LABEL_H + POSTER_H + ROAD_GAP + SWING).toPx()
        val a = SWING.toPx() * if (index % 2 == 0) -1 else 1
        val path = Path()
        val to = if (ends) w / 2 else w
        val from = if (begins) w / 2 else 0f
        var x = from
        while (x <= to + 0.5f) {
            val y = mid + a * sin(PI * x / w).toFloat()
            if (x == from) path.moveTo(x, y) else path.lineTo(x, y)
            x += w / 24
        }
        drawPath(path, if (lit) tint.copy(alpha = 0.55f).compositeOver(Color(0xFF26262A)) else Color(0xFF2C2C31), style = Stroke(11.dp.toPx(), cap = StrokeCap.Round))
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
            "owned" -> { drawCircle(G.ground, r, c); drawCircle(Color.White.copy(alpha = 0.8f), r, c, style = Stroke(2.dp.toPx())) }
            "missing" -> { drawCircle(G.ground, r, c); drawCircle(G.muted, r, c, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f)))) }
            else -> { drawCircle(tint, r + 2.dp.toPx(), c); drawCircle(Color.White, r + 2.dp.toPx(), c, style = Stroke(2.dp.toPx())) }
        }
    }
}

/** The road this title stands on and its place there. Null when it stands on none, or alone. */
@Composable
internal fun rememberRoad(item: Item): Pair<SagaRoad, Int>? {
    val graph = LocalGraph.current
    val road by androidx.compose.runtime.produceState<SagaRoad?>(null, item.id) {
        value = runCatching {
            graph.lounge.roadsNow()?.firstOrNull { r -> r.stops.any { it.item?.id == item.id } }
                ?: graph.catalog.sagas().firstOrNull { s -> s.titles.any { Sagas.match(it, listOf(item)) != null } }?.let { Sagas.road(graph.catalog, it) }
        }.getOrNull()?.takeIf { it.owned > 1 }
    }
    return road?.let { r -> r.stops.indexOfFirst { it.item?.id == item.id }.takeIf { it >= 0 }?.let { r to it } }
}

/**
 * A title page's own piece of the road: a small winding line with a sign for each film of the saga, the ones you
 * have seen filled, this one ringed. OK opens the whole road. Nothing shows for a film outside every saga, or
 * while the server is asked.
 */
@Composable
internal fun SagaMark(item: Item, modifier: Modifier = Modifier) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val (r, here) = rememberRoad(item) ?: return
    val shown = remember { androidx.compose.animation.core.Animatable(if (app.aurora.tv.ui.theme.Motion.reduced) 1f else 0f) }
    LaunchedEffect(r.saga.id) { shown.animateTo(1f, app.aurora.tv.ui.theme.Motion.soft()) }
    // One colour for one film: the road is drawn in the light its progress line has. It stands on the page's own ground, in every look.
    // On paper it takes some of the ink, or it would be too pale to see.
    val tint = app.aurora.tv.ui.components.filmLine(item).let { if (app.aurora.tv.ui.theme.Look.now.spec.light) androidx.compose.ui.graphics.lerp(it, G.ink, 0.45f) else it }
    val place = "Number ${here + 1} of ${r.stops.size}"
    val framed = app.aurora.tv.ui.theme.Look.now.framed
    Focusable({ nav.go(Route.Saga(r.saga.id)) }, modifier.graphicsLayer { alpha = shown.value.coerceIn(0f, 1f) }, G.pill, scale = 1f, ring = false, label = "${r.saga.name}. $place. Open the road") { f ->
        val ink = if (f) G.onFocus else if (framed) G.ink else G.onArt
        Row(Modifier.background(if (f) G.focus else Color.Transparent).height(48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.widthIn(max = 208.dp)) {
                T(r.saga.name, Type.label, color = ink, maxLines = 1)
                T(place, Type.caption, color = if (f) G.onFocusDim else if (framed) G.inkDim else G.onArtDim, maxLines = 1)
            }
            Gap(w = 16.dp)
            Canvas(Modifier.size(112.dp, 32.dp)) {
                // Long sagas show the stretch around this film.
                val n = r.stops.size.coerceAtMost(6)
                val from = (here - n / 2).coerceIn(0, r.stops.size - n)
                val pad = 9.dp.toPx(); val step = (size.width - pad * 2) / (n - 1).coerceAtLeast(1)
                val mid = size.height / 2; val a = 6.dp.toPx()
                fun y(i: Int) = mid + if ((from + i) % 2 == 0) -a else a
                val end = 1f + (n - 1) * shown.value
                val path = Path()
                for (i in 0 until n) { val x = pad + i * step; if (i == 0) path.moveTo(x, y(0)) else path.cubicTo(x - step / 2, y(i - 1), x - step / 2, y(i), x, y(i)) }
                drawPath(path, (if (f) ink else tint).copy(alpha = 0.6f), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                for (i in 0 until n) {
                    if (i + 1 > end + 0.01f) break
                    val stop = r.stops[from + i]; val c = Offset(pad + i * step, y(i)); val at = from + i == here
                    drawCircle(if (stop.watched) (if (f) ink else tint) else if (f) G.focus else G.ground, 5.dp.toPx(), c)
                    drawCircle(ink.copy(alpha = if (stop.owned) 0.95f else 0.4f), 5.dp.toPx(), c, style = Stroke(1.5.dp.toPx()))
                    if (at) { drawCircle(ink, 5.dp.toPx(), c); drawCircle(ink, 8.dp.toPx(), c, style = Stroke(1.5.dp.toPx())) }
                }
            }
        }
    }
}

@Composable
private fun RoadStop(stop: SagaStop, index: Int, tint: Color, isNext: Boolean, chapter: String?, last: Boolean, fr: FocusRequester?, spot: Modifier, onMenu: (Item) -> Unit, onFocus: (Boolean) -> Unit, onMissing: () -> Unit) {
    val nav = LocalNav.current
    val graph = LocalGraph.current
    val item = stop.item
    val cell = LocalCell.current
    Box(Modifier.width(cell).height(ROAD_H)) {
        RoadPiece(index, tint, stop.watched, when { stop.watched -> "watched"; isNext -> "next"; stop.owned -> "owned"; else -> "missing" }, ends = last)
        if (chapter != null) T(chapter, Type.caption, Modifier.padding(start = (cell - POSTER_W) / 2).wrapContentWidth(Alignment.Start, unbounded = true),
            color = tint.copy(alpha = 0.6f).compositeOver(Color.White), size = 14.sp, maxLines = 1)
        val top = nodeY(index) - ROAD_GAP - POSTER_H
        val card = Modifier.offset(x = (cell - POSTER_W) / 2, y = top).width(POSTER_W)
        if (item != null) {
            Box(card) {
                PosterCard(item, { openItem(nav, item, graph.settings.okAction == "play") }, spot.width(POSTER_W), onMenu = { onMenu(item) }, onFocus = onFocus, focusRequester = fr, news = false)
            }
        } else {
            Focusable(onMissing, card.then(spot).height(POSTER_H), focusRequester = fr, onFocus = onFocus, label = "${stop.title.title}, ${stop.title.year}. Not on your server. Search for it") { f ->
                // The film you do not have, as a poster still to be printed: its name in type on dark paper, a line of the road's colour under it.
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(tint.copy(alpha = if (f) 0.3f else 0.16f).compositeOver(Color(0xFF17171A)), Color(0xFF111113)))))
                Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                    MarqueeText(stop.title.title, 20.sp, color = Color.White.copy(alpha = if (f) 1f else 0.82f), maxLines = 4)
                    Gap(h = 8.dp)
                    Box(Modifier.size(28.dp, 2.dp).background(tint))
                    Gap(h = 8.dp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.search, 12.dp, Color.White.copy(alpha = if (f) 1f else 0.62f)); Gap(w = 4.dp)
                        T("Look for it", Type.caption, color = Color.White.copy(alpha = if (f) 1f else 0.62f), maxLines = 1)
                    }
                }
            }
        }
        Column(Modifier.offset(y = LABEL_H + POSTER_H + ROAD_GAP + SWING * 2 + 14.dp).padding(horizontal = 8.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            T(stop.title.title, Type.label, color = if (stop.owned) G.ink else G.muted, align = TextAlign.Center, maxLines = 1, size = 14.sp)
            T(if (stop.owned) "${stop.title.year}" + (if (stop.title.series) " · Series" else "") else "Not here yet", Type.caption, size = 14.sp, maxLines = 1)
        }
    }
}

/** Where the road stops for now: the film still to come, with its date. */
@Composable
private fun RoadEnd(title: String, date: String, index: Int, tint: Color) {
    val day = remember(date) { runCatching { LocalDate.parse(date) }.getOrNull() }
    val days = Sagas.daysUntil(date, Today.date.toKotlinLocalDate())
    val whenText = day?.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK)) ?: date
    val lit = tint.copy(alpha = 0.6f).compositeOver(Color.White)
    val cell = LocalCell.current
    Box(Modifier.width(cell + 20.dp).height(ROAD_H)) {
        Box(Modifier.width(cell).height(ROAD_H)) { RoadPiece(index, tint, false, "finale", ends = true) }
        val top = nodeY(index) - ROAD_GAP - POSTER_H
        Focusable({ Toast.show(if ((days ?: 1) > 0) "$title opens in cinemas on $whenText." else "$title opened in cinemas on $whenText.") },
            Modifier.offset(x = (cell - POSTER_W) / 2, y = top).size(POSTER_W, POSTER_H), label = "$title. In cinemas $whenText") {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.5f).compositeOver(Color(0xFF151518)), Color(0xFF151518)))))
            Column(Modifier.fillMaxSize().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.flag, 18.dp, lit)
                Gap(h = 4.dp)
                T(if ((days ?: 1) > 0) "To come" else "Out now", Type.caption, color = lit, size = 14.sp, maxLines = 1)
                Gap(h = 4.dp)
                // The reading face: three lines of a long title fit above the count of days.
                T(title, Type.label, align = TextAlign.Center, maxLines = 3, size = 16.sp)
            }
            if (days != null && days > 0) MarqueeText(if (days == 1L) "1 day" else "$days days", 28.sp, Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp), color = lit)
        }
        Column(Modifier.offset(y = LABEL_H + POSTER_H + ROAD_GAP + SWING * 2 + 12.dp).width(cell).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            T("In cinemas", Type.label, align = TextAlign.Center, maxLines = 1, size = 14.sp)
            T(day?.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK)) ?: date, Type.caption, size = 14.sp, maxLines = 1)
        }
    }
}
