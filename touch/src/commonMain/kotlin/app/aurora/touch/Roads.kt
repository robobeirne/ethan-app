package app.aurora.touch

import androidx.compose.foundation.layout.fillMaxHeight
import app.aurora.touch.design.Headed
import app.aurora.touch.design.Lands
import app.aurora.touch.design.HeroArt
import app.aurora.touch.design.Melt
import app.aurora.touch.design.PlayPill
import app.aurora.touch.design.ChipRow
import app.aurora.touch.design.SectionTab
import app.aurora.touch.design.LocalRail
import app.aurora.touch.design.underRail
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import app.aurora.touch.design.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.aurora.touch.design.Icons
import app.aurora.touch.design.Chip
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
import androidx.compose.foundation.lazy.grid.itemsIndexed
import app.aurora.touch.design.rise
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.lerp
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
        when (which) { "directors" -> Shelves.directors(env.catalog, profile); "actors" -> Shelves.actors(env.catalog, profile); else -> Shelves.sagas(env.catalog, profile) }.sure(env.catalog) { it.isEmpty() }
    }
    val name = when (which) { "directors" -> "Directors"; "actors" -> "Actors"; else -> "Sagas" }
    SkyBox(follow = true) { Headed(name) { app.aurora.touch.design.Arrive(load.state, { it::class }) { s ->
        when (s) {
            Load.Waiting -> Waiting()
            is Load.Failed -> Problem(s.message, onRetry = load::retry)
            is Load.Done -> if (s.value.isEmpty()) when (which) {
                "actors" -> EmptyNote("No actors to follow yet", "An actor shows here once your server holds two of their best-known films.")
                "directors" -> EmptyNote("No directors to follow yet", "A director shows here once your server holds two of their films.")
                else -> EmptyNote("No sagas on your server yet", "A saga shows here once your server holds two of its titles.")
            } else {
                val roads = s.value
                val sum: @Composable () -> Unit = {
                    val going = roads.count { it.started && !it.complete }
                    val done = roads.count { it.complete }
                    val what = when (which) { "directors" -> "directors"; "actors" -> "actors"; else -> "roads" }
                    T(listOfNotNull("${roads.size} $what with films on your server".let { if (which == "sagas") "${roads.size} road${if (roads.size == 1) "" else "s"} on your server" else it },
                        going.takeIf { it > 0 }?.let { "$it in progress" }, done.takeIf { it > 0 }?.let { "$it finished" }).joinToString(" · "), Type.body, color = G.inkDim)
                }
                // Three roads or fewer on a tablet stand side by side, each as high as the page.
                if (width >= 840 && windowHigh() >= 600 && roads.size <= 3) Column(Modifier.fillMaxSize().padding(start = G.gutter, end = G.gutter, bottom = foot(24) + app.aurora.touch.design.LocalSpill.current)) {
                    sum()
                    Row(Modifier.padding(top = 16.dp).weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        roads.forEach { r -> RoadPanel(r, Modifier.weight(1f).fillMaxHeight()) { nav.open(Page.Saga(r.saga.id)) } }
                    }
                }
                else LazyVerticalGrid(
                    GridCells.Fixed(if (width >= 1100) 3 else if (width >= 600) 2 else 1), Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = G.gutter, end = G.gutter, bottom = foot(32)),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) { sum() }
                    itemsIndexed(roads, key = { _, r -> r.saga.id }) { i, r -> SagaCard(r, Modifier.fillMaxWidth().rise(i), tall = isWide(width) && windowHigh() >= 480, high = maxOf(roadHigh(), minOf(200.dp, ((windowHigh() - 280) / roads.size - 12).dp))) { nav.open(Page.Saga(r.saga.id)) } }
                }
            }
        }
    } } }
}

private val SWING = 16.dp
private val LABEL_H = 22.dp

/** The road's measures on this page: a stop's width and its poster's. The words under a stop keep their room at any size. */
private class RoadSize(val cell: Dp, val poster: Dp, val words: Dp) {
    val tall = poster * 1.5f
    val high = LABEL_H + tall + 12.dp + SWING * 2 + 14.dp + words
    /** Posters stand on the road, a clear step above it: a low stop's poster ends where the road beside it still runs high. */
    fun top(index: Int) = LABEL_H + if (index % 2 == 0) 0.dp else SWING * 0.6f
}

/** Few stops share the page's width and stand large; many keep a size a thumb can hit and run on. */
@Composable
private fun roadSize(width: Int, count: Int): RoadSize {
    val room = width - 32
    val even = room.toFloat() / count.coerceAtLeast(1)
    val high = windowHigh()
    val most = (if (width >= 600) high * 0.37f / 1.5f else high * 0.27f / 1.5f).coerceIn(96f, 230f)
    val poster = (even - 24f).coerceIn(minOf(most, if (width >= 600) 132f else 128f), most)
    val cell = maxOf(poster + 24f, minOf(even, poster * 1.7f))
    return RoadSize(cell.dp, poster.dp, (64 * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 2f)).dp)
}

/**
 * One road: every title a stop, in release order or the order the story happens. Stops you
 * watched are lit in the road's colour, the next is ringed, titles the server lacks stand as
 * locked signs, and the road ends at the film still to come.
 */
@Composable
fun SagaScreen(id: String, width: Int) {
    if (app.aurora.touch.title.isLaurels(id)) { app.aurora.touch.title.LaurelsScreen(id, width); return }
    val env = LocalEnv.current
    val nav = LocalNav.current
    val saga = remember(id, env.demo) { env.catalog.roadOf(id) }
    if (saga == null) { SkyBox { Headed("") { EmptyNote("Nothing here", "This is not a saga, a director, an actor or a prize this app knows.") } }; return }
    val tint = Color(saga.accent)
    val lit = G.lit(tint)
    val plays by env.playbacks.collectAsState()
    val load = rememberLoad(id, env.demo, env.store.profile?.id, plays) { (if (saga.person) Directors.road(env.catalog, saga) else Sagas.road(env.catalog, saga)).sure(env.catalog) { it.owned == 0 } }
    var byStory by rememberSaveable(id) { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(G.ground)) { app.aurora.touch.design.Arrive(load.state, { it::class }) { s -> Box(Modifier.fillMaxSize()) {
        when (s) {
            Load.Waiting -> Headed(saga.name) { Waiting() }
            is Load.Failed -> Headed(saga.name) { Problem(s.message, onRetry = load::retry) }
            is Load.Done -> {
                val road = remember(s.value, byStory) { if (saga.person) s.value else Sagas.road(saga, s.value.stops.mapNotNull { it.item }, byStory && saga.hasStoryOrder) }
                if (road.owned == 0) {
                    Headed(saga.name) {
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
                val wide = isWide(width)
                val list = rememberScrollState()
                ToTop { list.animateScrollTo(0) }
                val seen = windowHigh()
                val top = if (wide) (seen * 0.42f).coerceIn(260f, 460f) else (seen * 0.36f).coerceIn(220f, 380f)
                val stops = road.stops
                val size = roadSize(width, stops.size + if (saga.finale != null) 1 else 0)
                Column(Modifier.fillMaxSize().verticalScroll(list)) {
                    Box(Modifier.fillMaxWidth()) {
                        Lands(Modifier.then(if (wide) Modifier.underRail(LocalRail.current) else Modifier).fillMaxWidth().height(top.dp)) { settled ->
                            HeroArt(env.catalog.imageUrl(lead?.backdropUrl ?: lead?.seriesBackdropUrl), lead?.title.orEmpty(), Modifier.fillMaxSize(), /* Whole above the melt, which begins at half the height: a sun is cut by no shade. */ if (wide) Rect(0.52f, 0.14f, 0.92f, 0.26f) else Rect(0.24f, 0.2f, 0.78f, 0.34f),
                                if (wide) Melt(left = 0.42f, foot = 0.5f) else Melt(foot = 0.5f), grey = G.mono, settled = settled)
                        }
                        // The road's own light runs out before the words do: it has no edge against the ground.
                        Box(Modifier.matchParentSize().fade(Brush.verticalGradient(0.3f to Color.Black, 1f to Color.Transparent)).background(Brush.radialGradient(listOf(tint.copy(alpha = 0.16f), Color.Transparent), center = Offset(0f, 0f), radius = 1300f)))
                        Column(Modifier.padding(horizontal = G.gutter).padding(top = (top * if (wide) 0.34f else 0.62f).dp).widthIn(max = if (wide) 560.dp else 640.dp)) {
                            T(when {
                                saga.actor -> "Actor · ${stops.size} films"
                                saga.director -> "Director · ${stops.size} films"
                                saga.award -> "Award · ${saga.titles.size} winners"
                                saga.best -> "The critics’ choice · ${saga.titles.size} ${if (saga.titles.all { it.series }) "series" else "films"}"
                                else -> "Saga · ${saga.titles.size} titles" + if (road.byStory) " · story order" else ""
                            }, Type.label, color = lit, shadow = true)
                            T(saga.name, Type.display, Modifier.semantics { heading() }, maxLines = 2, shadow = true)
                            T(roadLine(road), Type.fact, shadow = true)
                            Gap(h = 12.dp)
                            ProgressLine(road.progress, Modifier.width(220.dp))
                            Gap(h = 16.dp)
                            val target = next ?: stops.first { it.owned }
                            val item = target.item!!
                            PlayPill(when {
                                next == null -> "Watch again: ${item.title}"
                                item.progress != null -> "Resume ${item.title}"
                                road.started -> "Next: ${item.title}"
                                else -> "Start: ${item.title}"
                            }, if (wide) Modifier.widthIn(max = 440.dp) else Modifier.fillMaxWidth()) {
                                if (env.demo) nav.open(Page.Title(item.detailTarget, item.title)) else env.play(item, PlayRequest(item.playTarget))
                            }
                            saga.finale?.let { f ->
                                val days = Sagas.daysUntil(f.date, app.aurora.silo.today())
                                if (days != null && days in -42..365) {
                                    Gap(h = 12.dp)
                                    T(if (days > 1) "$days days to ${f.title}" else if (days == 1L) "${f.title} opens tomorrow" else if (days == 0L) "${f.title} opens today" else "${f.title} is in cinemas now",
                                        Type.title, color = lit)
                                }
                            }
                        }
                    }
                    if (saga.hasStoryOrder) ChipRow(Modifier.padding(top = 12.dp), gap = 4) {
                        SectionTab("Release order", !byStory) { byStory = false }
                        SectionTab("Story order", byStory) { byStory = true }
                    }
                    Gap(h = 16.dp)
                    val nextAt = stops.indexOf(next).takeIf { it >= 0 } ?: stops.indexOfFirst { it.owned }
                    LazyRow(Modifier.fillMaxWidth().height(size.high), state = rememberLazyListState((nextAt - 1).coerceAtLeast(0)), contentPadding = PaddingValues(horizontal = 16.dp)) {
                        itemsIndexed(stops, key = { _, s -> s.title.title + s.title.year }) { i, s ->
                            val chapter = s.title.chapter.takeIf { !road.byStory && it.isNotEmpty() && stops.getOrNull(i - 1)?.title?.chapter != it }
                            RoadStop(s, i, size, tint, s == next, chapter)
                        }
                        saga.finale?.let { f -> item("finale") { RoadEnd(f.title, f.date, stops.size, size, tint) } }
                    }
                    Spacer(Modifier.height(foot(24)))
                }
                Box(Modifier.windowInsetsPadding(WindowInsets.statusBars).size(56.dp, 56.dp).clickable(role = Role.Button) { nav.back() }.semantics { contentDescription = "Back" }, contentAlignment = Alignment.Center) {
                    Box(Modifier.size(40.dp).clip(G.pill).background(G.veil)); Icon(Icons.back, null, Modifier.size(22.dp), tint = G.ink)
                }
            }
        }
    } } }
}

/** The road through one cell: half a wave, so neighbouring cells draw one winding road. */
@Composable
private fun RoadPiece(index: Int, at: RoadSize, tint: Color, lit: Boolean, node: String, ends: Boolean = false) {
    val ground = G.ground
    val bed = G.surfaceHi
    val pen = G.ink
    val muted = G.muted
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val mid = (LABEL_H + at.tall + 12.dp + SWING).toPx()
        val a = SWING.toPx() * if (index % 2 == 0) -1 else 1
        val path = Path()
        val to = if (ends) w / 2 else w
        var x = 0f
        while (x <= to + 0.5f) {
            val y = mid + a * sin(PI * x / w).toFloat()
            if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
            x += w / 24
        }
        drawPath(path, if (lit) lerp(bed, tint, 0.55f) else bed, style = Stroke(11.dp.toPx(), cap = if (ends) StrokeCap.Round else StrokeCap.Butt))
        drawPath(path, pen.copy(alpha = if (lit) 0.55f else 0.28f), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 7.dp.toPx()))))
        val c = Offset(w / 2, mid + a)
        val r = 7.5.dp.toPx()
        when (node) {
            "watched" -> {
                drawCircle(tint, r, c); drawCircle(pen, r, c, style = Stroke(1.5.dp.toPx()))
                val k = r * 0.5f
                drawPath(Path().apply { moveTo(c.x - k, c.y); lineTo(c.x - k * 0.2f, c.y + k * 0.7f); lineTo(c.x + k, c.y - k * 0.6f) }, Color.White, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            }
            "next" -> { drawCircle(pen, r + 1.dp.toPx(), c); drawCircle(tint, r + 3.5.dp.toPx(), c, style = Stroke(2.5.dp.toPx())) }
            "owned" -> { drawCircle(ground, r, c); drawCircle(pen.copy(alpha = 0.8f), r, c, style = Stroke(2.dp.toPx())) }
            "missing" -> { drawCircle(ground, r, c); drawCircle(muted, r, c, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f)))) }
            else -> { drawCircle(tint, r + 2.dp.toPx(), c); drawCircle(pen, r + 2.dp.toPx(), c, style = Stroke(2.dp.toPx())) }
        }
    }
}

@Composable
private fun RoadStop(stop: SagaStop, index: Int, at: RoadSize, tint: Color, isNext: Boolean, chapter: String?) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val item = stop.item
    Box(Modifier.width(at.cell).height(at.high)) {
        RoadPiece(index, at, tint, stop.watched, when { stop.watched -> "watched"; isNext -> "next"; stop.owned -> "owned"; else -> "missing" })
        if (chapter != null) T(chapter, Type.caption, Modifier.padding(start = (at.cell - at.poster) / 2), color = G.lit(tint), maxLines = 1)
        val card = Modifier.offset(x = (at.cell - at.poster) / 2, y = at.top(index)).width(at.poster)
        if (item != null) {
            Box(card) { PosterCard(item, env.catalog, Modifier.width(at.poster), named = false, small = true) { nav.open(Page.Title(item.detailTarget, item.title)) } }
        } else {
            val radius = G.rCard
            Box(card.height(at.tall).clip(RoundedCornerShape(radius)).background(G.surface).drawBehind {
                drawRoundRect(Color.White.copy(alpha = 0.25f), cornerRadius = CornerRadius(radius.toPx()),
                    style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))))
            }.tap("${stop.title.title}, ${stop.title.year}. Not on your server. Search for it", null) { nav.searchFor(stop.title.title) }) {
                Column(Modifier.fillMaxSize().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Gap(h = 8.dp)
                    Icon(Icons.lock, null, Modifier.size(18.dp), tint = G.muted)
                    Gap(h = 8.dp)
                    T(stop.title.title, Type.caption, color = G.inkDim, align = TextAlign.Center, maxLines = 4)
                }
                T("Not on your server", Type.caption, Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp, vertical = 12.dp), color = G.muted, maxLines = 2, align = TextAlign.Center)
            }
        }
        Column(Modifier.offset(y = LABEL_H + at.tall + 12.dp + SWING * 2 + 14.dp).padding(horizontal = 8.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            T(stop.title.title, Type.label, color = if (stop.owned) G.ink else G.muted, align = TextAlign.Center, maxLines = 2)
            T("${stop.title.year}" + if (stop.title.series) " · Series" else "", Type.caption, color = G.muted, maxLines = 1)
        }
    }
}

/** Where the road stops for now: the film still to come, with its date. */
@Composable
private fun RoadEnd(title: String, date: String, index: Int, at: RoadSize, tint: Color) {
    val days = Sagas.daysUntil(date, app.aurora.silo.today())
    val lit = G.lit(tint)
    Box(Modifier.width(at.cell).height(at.high)) {
        RoadPiece(index, at, tint, false, "finale", ends = true)
        Box(Modifier.offset(x = (at.cell - at.poster) / 2, y = at.top(index)).size(at.poster, at.tall).clip(RoundedCornerShape(G.rCard))
            .background(Brush.verticalGradient(listOf(G.wash(tint, 0.5f), G.surface)))) {
            Column(Modifier.fillMaxSize().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.flag, null, Modifier.size(18.dp), tint = lit)
                Gap(h = 4.dp)
                T(if ((days ?: 1) > 0) "To come" else "Out now", Type.caption, color = lit, maxLines = 1)
                Gap(h = 4.dp)
                T(title, Type.label, align = TextAlign.Center, maxLines = 3)
            }
            if (days != null && days > 0) T(if (days == 1L) "1 day" else "$days days", Type.tile, Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp), color = lit)
        }
        Column(Modifier.offset(y = LABEL_H + at.tall + 12.dp + SWING * 2 + 14.dp).width(at.cell).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            T("In cinemas", Type.label, align = TextAlign.Center, maxLines = 1)
            T(app.aurora.touch.library.shortDate(date), Type.caption, color = G.muted, maxLines = 1)
        }
    }
}
