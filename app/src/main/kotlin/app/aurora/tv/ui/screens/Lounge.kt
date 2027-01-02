package app.aurora.tv.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import kotlinx.datetime.toKotlinLocalDate
import kotlinx.datetime.toKotlinTimeZone

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import app.aurora.tv.ui.components.CardRow
import app.aurora.tv.ui.components.fadeEdges
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.lounge.Advent
import app.aurora.silo.lounge.Badges
import app.aurora.silo.lounge.plays
import app.aurora.tv.Graph
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.asideFromWords
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.components.value
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.tint as asShown
import app.aurora.tv.ui.theme.Motion
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Today
import app.aurora.tv.ui.theme.Type
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.sin

/** A name in the marquee face: capitals, with the line height following the size. */
@Composable
fun MarqueeText(
    text: String, size: TextUnit, modifier: Modifier = Modifier, color: Color = G.ink, maxLines: Int = 1, shadow: Boolean = false, align: TextAlign? = null,
) = T(text, Type.marquee.copy(lineHeight = size * 1.02f), modifier, color = color, size = size, maxLines = maxLines, shadow = shadow, align = align)

/** True while the profile wants seasonal touches and it is December. */
fun festive(graph: Graph): Boolean = graph.settings.seasonal && Advent.inSeason(Today.date.toKotlinLocalDate())

/**
 * Snow over a page: a few dozen flakes that fall and drift. Each falls a whole number of
 * screens in one turn of the clock, so the loop has no seam. With reduced motion the flakes
 * hang still. In [clear], a part of the page given in fractions of it, words stand: no flake
 * is drawn there, and those beside it fade as they near it.
 */
@Composable
fun Snow(modifier: Modifier = Modifier.fillMaxSize(), flakes: Int = 46, clear: androidx.compose.ui.geometry.Rect? = null) {
    val t = if (Motion.reduced) remember { mutableFloatStateOf(0.37f) }
    else rememberInfiniteTransition(label = "snow").animateFloat(0f, 1f, infiniteRepeatable(tween(26_000, easing = LinearEasing)), label = "fall")
    val seeds = remember(flakes) {
        val r = kotlin.random.Random(12)
        List(flakes) { floatArrayOf(r.nextFloat(), r.nextFloat(), (1 + r.nextInt(3)).toFloat(), 0.7f + r.nextFloat() * 1.6f, r.nextFloat()) }
    }
    Canvas(modifier) {
        val p = t.value
        for (s in seeds) {
            val y = ((s[1] + p * s[2]) % 1f) * (size.height + 24f) - 12f
            val x = (s[0] + 0.012f * sin(p * 2 * PI.toFloat() * s[2] + s[4] * 6.28f)) * size.width
            // How far outside the quiet part the flake is, up to a twelfth of the page.
            val out = if (clear == null) 1f else (maxOf(clear.left - x / size.width, x / size.width - clear.right, clear.top - y / size.height, y / size.height - clear.bottom) * 12f).coerceIn(0f, 1f)
            // A flake is a soft light with no edge. A hard dot reads as dust on the glass.
            val c = Offset(x, y); val r = s[3].dp.toPx() * 2.6f; var a = (0.3f + 0.45f * s[4]) * out
            // The last of its fall it melts away: no flake is cut by an edge.
            a *= ((size.height - y) / size.height * 6f).coerceIn(0f, 1f)
            if (out > 0f) drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(0f to Color.White.copy(alpha = a), 0.35f to Color.White.copy(alpha = a * 0.7f), 1f to Color.Transparent, center = c, radius = r), r, c)
        }
    }
}

/** A bar that fills in [tint]: the Lounge's progress line, in a saga's or a badge's own colour. */
@Composable
fun TintBar(fraction: Float, tint: Color, modifier: Modifier = Modifier) {
    Box(modifier.height(4.dp).background(G.fill(0.2f), CircleShape)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(4.dp).background(tint, CircleShape))
    }
}

/**
 * The Lounge: the app's playful side, one tile each. Sagas to follow, channels to tune in,
 * a knockout to settle film night, a quiz, a blind ticket, a time machine, an advent
 * calendar in December, the year in review and badges. Each tile says
 * where the profile stands, so the page is worth a look before any tile is opened.
 */
@Composable
fun LoungeTab() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val key = Triple(graph.store.profile?.id, graph.demo, graph.homeTick)
    val today = Today.date
    val roads = rememberLoader("lounge-roads" to key) { graph.lounge.roads() }.load.value
    val directors = rememberLoader("lounge-directors" to key) { graph.lounge.directorRoads() }.load.value
    val history = rememberLoader("lounge-history" to key) { graph.lounge.history() }.load.value
    val badges = rememberLoader("lounge-badges" to key) { Badges.all(graph.lounge.badgeFacts(), ZoneId.systemDefault().toKotlinTimeZone()) }.load.value
    // The door last opened keeps its place: Back from Channels lands on Channels, not on the first tile.
    val lastDoor = androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    val doors = remember { HashMap<String, FocusRequester>() }

    val sagaLine = when {
        roads == null -> "Finding your sagas"
        roads.isEmpty() -> "Needs two films of one saga"
        else -> roads.firstOrNull { it.started && !it.complete }?.let { "${it.saga.name}, ${it.watched} of ${it.owned}" }
            ?: if (roads.size == 1) "1 road to follow" else "${roads.size} roads to follow"
    }
    val directorLine = when {
        directors == null -> "Finding your directors"
        directors.isEmpty() -> "Needs two films by one director"
        else -> directors.firstOrNull { it.started && !it.complete }?.let { "${it.saga.name}, ${it.watched} of ${it.owned}" }
            ?: if (directors.size == 1) "1 director to follow" else "${directors.size} directors to follow"
    }
    val actors = graph.lounge.actorsNow()
    val actorLine = actors?.firstOrNull { it.started && !it.complete }?.let { "${it.saga.name}, ${it.watched} of ${it.owned}" }
        ?: actors?.takeIf { it.isNotEmpty() }?.let { if (it.size == 1) "1 actor to follow" else "${it.size} actors to follow" }
        ?: "The faces you know"
    val year = today.year
    val yearCount = history?.let { h -> plays(h, ZoneId.systemDefault().toKotlinTimeZone()).count { it.at.year == year } }
    val yearLine = when (yearCount) { null -> "$year so far"; 0 -> "Nothing watched in $year yet"; 1 -> "1 title so far in $year"; else -> "$yearCount titles so far in $year" }
    val badgeLine = badges?.let { b -> "${b.count { it.earned }} of ${b.size} earned" } ?: "What have you earned?"
    val day = Advent.openUpTo(today.toKotlinLocalDate())
    val opened = Advent.opened(graph.settings.adventOpened, year)
    val adventLine = when {
        day >= Advent.DOORS && opened.size >= Advent.DOORS -> "Every door is open"
        day !in opened -> "Door $day is ready"
        else -> "${opened.size} of ${Advent.DOORS} doors open"
    }

    class Tile(val name: String, val line: String, val art: String?, val go: () -> Unit)
    val channels = rememberLoader("lounge-channels" to (graph.store.profile?.id to graph.demo)) { graph.lounge.channels() }.load.value
    val onAir = channels?.firstOrNull()?.let { graph.lounge.tune(it) }
    val channelLine = when {
        channels == null -> "Your films, on air"
        channels.isEmpty() -> "Needs six films of a kind"
        onAir != null -> "Now: ${onAir.now.item.title}"
        else -> "${channels.size} channels on air"
    }
    val best = graph.settings.quizBest
    val tiles = buildList {
        add(Tile("Sagas", sagaLine, roads?.firstOrNull()?.let { (it.next ?: it.stops.firstOrNull { s -> s.owned })?.item?.backdropUrl }) { nav.go(Route.Sagas) })
        add(Tile("Directors", directorLine, directors?.firstOrNull()?.let { (it.next ?: it.stops.firstOrNull { s -> s.owned })?.item?.backdropUrl }) { nav.go(Route.Directors) })
        add(Tile("Actors", actorLine, actors?.firstOrNull()?.let { (it.next ?: it.stops.firstOrNull { s -> s.owned })?.item?.backdropUrl }) { nav.go(Route.Actors) })
        add(Tile("Channels", channelLine, onAir?.now?.item?.backdropUrl) { nav.go(Route.Channels) })
        add(Tile("Movie Night", "Eight in, one wins", null) { nav.go(Route.MovieNight) })
        add(Tile("Quiz Night", if (best > 0) "Your best: $best" else "Ten questions", null) { nav.go(Route.Quiz) })
        add(Tile("Blind Ticket", "A film, unnamed", null) { nav.go(Route.BlindTicket) })
        add(Tile("Time Machine", "Films of any year", null) { nav.go(Route.TimeMachine) })
        if (momentsDoor(graph.settings)) add(Tile("Moments", momentsLine(graph.settings), null) { nav.go(Route.Moments) })
        if (Advent.inSeason(today.toKotlinLocalDate())) add(Tile("Advent Calendar", adventLine, null) { nav.go(Route.Advent) })
        add(Tile("Your $year", yearLine, history?.firstOrNull()?.let { it.backdropUrl ?: it.seriesBackdropUrl }) { nav.go(Route.YearReview) })
        add(Tile("Badges", badgeLine, null) { nav.go(Route.Badges) })
        add(Tile("Can’t Decide?", "One pick at a time", null) { nav.go(Route.WatchTonight) })
        add(Tile("Cinema Passport", "The world in your films", null) { nav.go(Route.Passport) })
        add(Tile("Seen It?", "Mark the films you know", null) { nav.go(Route.SeenIt) })
        add(Tile("Poster Duels", "Which was better?", null) { nav.go(Route.Duels) })
        add(Tile("Quests", questsTileLine(), null) { nav.go(Route.Quests) })
        add(Tile("On This Day", onThisDayTileLine(), null) { nav.go(Route.OnThisDay) })
        add(Tile("Six Degrees", sixDegreesTileLine(), null) { nav.go(Route.SixDegrees) })
    }

    // Every tile hangs a picture from this library. The ones with none of their own share out what was watched
    // lately and what stands on Home, and no picture hangs twice while there are enough.
    val home = androidx.compose.runtime.produceState(emptyList<String>(), key) {
        value = runCatching { (kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { graph.cachedHome() } ?: graph.catalog.home()).flatMap { it.items }.mapNotNull { it.seriesBackdropUrl ?: it.backdropUrl } }.getOrDefault(emptyList())
    }.value
    val pictures = remember(tiles.map { it.art }, history, home) { shareArt(tiles.map { it.art }, history.orEmpty().mapNotNull { it.seriesBackdropUrl ?: it.backdropUrl } + home) }

    // One thing leads: what is on right now. Beside it the two you are in the middle of. Every other door stands in one row under its own sign.
    val lead = if (channels?.isEmpty() == true) 0 else tiles.indexOfFirst { it.name == "Channels" }
    val advent = tiles.indexOfFirst { it.name == "Advent Calendar" }.takeIf { it >= 0 && day !in opened }
    val beside = (listOfNotNull(tiles.indexOfFirst { it.name == "Sagas" }, advent) + tiles.indices).filter { it >= 0 && it != lead }.distinct().take(2)
    val others = tiles.indices.filter { it != lead && it !in beside }
    fun door(i: Int) = doors.getOrPut(tiles[i].name) { FocusRequester() }
    app.aurora.tv.ui.theme.SkyBox {
        // In the sky above the doors, and in front of nothing.
        if (festive(graph)) Snow(Modifier.fillMaxWidth().height(112.dp), flakes = 22, clear = androidx.compose.ui.geometry.Rect(0.06f, 0.2f, 0.66f, 1f))
        Column(Modifier.fillMaxSize().padding(top = G.safeTop + 8.dp)) {
            MarqueeText("The Lounge", 40.sp, Modifier.padding(start = G.contentX))
            T("Channels to tune in, film nights to settle, a quiz, and a year to look back on.", Type.body, Modifier.padding(start = G.contentX))
            Gap(h = 12.dp)
            Row(Modifier.padding(start = G.contentX, end = G.safeX).fillMaxWidth().height(208.dp), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                val t = tiles[lead]
                LoungeTile(t.name, if (onAir != null && t.name == "Channels") "On now: ${onAir.now.item.title}, ${leftText(onAir.leftSeconds)}" else t.line, pictures[lead], Modifier.weight(1f).fillMaxHeight(), door(lead), onFocus = { lastDoor.value = t.name }, big = true, onClick = t.go)
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(G.cardGap)) {
                    beside.forEach { i ->
                        val b = tiles[i]
                        // A door with no picture of its own stands under its sign, never under a borrowed one.
                        LoungeTile(b.name, b.line, b.art, Modifier.weight(1f).fillMaxWidth(), door(i), beside.map { tiles[it].name }, onFocus = { lastDoor.value = b.name }, number = "$day", onClick = b.go)
                    }
                }
            }
            Gap(h = 8.dp)
            // The row is long now: a door stepped to stands whole, clear of the rail on the left and of the screen's edge on the right,
            // and the doors gone by fade out before the rail, as Home's rows do.
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides doorsInView()) {
                CardRow(Modifier.fadeEdges(top = 0.dp, bottom = 0.dp, start = 18.dp, startAt = 60.dp), contentPadding = PaddingValues(start = G.contentX, end = G.safeX, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                    items(others.size, key = { tiles[others[it]].name }) { at ->
                        val i = others[at]; val o = tiles[i]
                        SignTile(o.name, o.line, "$day", Modifier.size(140.dp, 144.dp), door(i), { lastDoor.value = o.name }, others.map { tiles[it].name }, o.go)
                    }
                }
            }
        }
    }
    val first = tiles[lead].name
    LaunchedEffect(first) { if (lastDoor.value?.let { doors[it] }?.focusSoon() != true) doors[first]?.focusSoon() }
}

/** Gives each place in [own] a picture: its own, else the next of [pool] that hangs nowhere yet, else one that does. */
internal fun shareArt(own: List<String?>, pool: List<String>): List<String?> {
    val hung = HashSet<String>()
    val first = own.map { a -> a?.takeIf { hung.add(it) } }
    val spare = ArrayDeque(pool.distinct().filter { it !in hung })
    var again = 0
    return first.map { it ?: spare.removeFirstOrNull() ?: pool.distinct().takeIf { p -> p.isNotEmpty() }?.let { p -> p[again++ % p.size] } }
}

/**
 * One door of the Lounge and of the profile's page: a picture from the library, the name on one line
 * in the marquee face and where the profile stands on one line under it. Every tile is cut from the
 * same cloth, so the names of a row share one line.
 */
@Composable
internal fun LoungeTile(name: String, line: String, art: String?, modifier: Modifier, fr: FocusRequester?, among: List<String> = emptyList(), onFocus: (() -> Unit)? = null, big: Boolean = false, number: String? = null, onClick: () -> Unit) {
    var tint by remember(art) { mutableStateOf(G.artShade) }
    Focusable(onClick, modifier.heightIn(min = 90.dp), onFocus = { if (it) onFocus?.invoke() }, shape = RoundedCornerShape(G.rCard), scale = if (big) 1.03f else 1.04f, focusRequester = fr, label = "$name. $line", aura = art) { f ->
        Box(Modifier.fillMaxSize().background(G.artShade))
        if (art != null)
            // A low, wide door shows the upper part of its picture whole: what lights it hangs there, and was cut in two.
            Art(art, Modifier.fillMaxSize().then(if (big) Modifier.asideFromWords() else Modifier), alignment = if (big) Alignment.Center else androidx.compose.ui.BiasAlignment(0f, -0.5f), placeholder = Color.Transparent, onColor = { tint = it })
        // The shade under the words carries a little of the picture's own colour.
        val shade = androidx.compose.ui.graphics.lerp(G.artShade, if (f) tint else G.asShown(tint), 0.22f)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to shade.copy(alpha = 0.10f), 0.42f to shade.copy(alpha = 0.38f), 0.72f to shade.copy(alpha = 0.86f), 1f to shade.copy(alpha = 0.95f))))
        if (art == null) LOUNGE_SIGNS[name]?.let { sign ->
            val own = if (f) sign.tint else G.asShown(sign.tint)
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(0f to own.copy(alpha = 0.10f), 1f to own.copy(alpha = 0.42f))))
            Box(Modifier.align(Alignment.CenterEnd).padding(end = 24.dp)) { SignArt(name, 72.dp, number) }
        }
        Column(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 12.dp, bottom = 12.dp)) {
            app.aurora.tv.ui.components.FitLine(name, Type.marquee, if (big) listOf(40.sp, 28.sp) else listOf(28.sp, 20.sp), color = G.onArt, with = among, plain = Type.title)
            Gap(h = 2.dp)
            T(line, Type.meta, color = G.onArtDim, maxLines = app.aurora.tv.ui.theme.TextSize.shortLines)
        }
    }
}

/** Scrolls the row of doors no further than it must, and keeps the door in focus inside the page's margins. */
@Composable
private fun doorsInView(): androidx.compose.foundation.gestures.BringIntoViewSpec {
    val density = androidx.compose.ui.platform.LocalDensity.current
    return remember(density) {
        val start = with(density) { G.contentX.toPx() }; val end = with(density) { G.safeX.toPx() }
        object : androidx.compose.foundation.gestures.BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = when {
                offset < start -> offset - start
                offset + size > containerSize - end -> offset + size - (containerSize - end)
                else -> 0f
            }
        }
    }
}
