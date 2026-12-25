package app.aurora.tv.ui.screens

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
 * hang still.
 */
@Composable
fun Snow(modifier: Modifier = Modifier.fillMaxSize(), flakes: Int = 46) {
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
            drawCircle(Color.White.copy(alpha = 0.22f + 0.4f * s[4]), radius = s[3].dp.toPx(), center = Offset(x, y))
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
        roads == null -> "Finding the roads on your server"
        roads.isEmpty() -> "A saga shows once your server holds two of its titles"
        else -> roads.firstOrNull { it.started && !it.complete }?.let { "${it.saga.name}: ${it.watched} of ${it.owned} watched" }
            ?: if (roads.size == 1) "1 road to follow" else "${roads.size} roads to follow"
    }
    val directorLine = when {
        directors == null -> "Finding your directors"
        directors.isEmpty() -> "A director shows once your server holds two of their films"
        else -> directors.firstOrNull { it.started && !it.complete }?.let { "${it.saga.name}: ${it.watched} of ${it.owned} watched" }
            ?: if (directors.size == 1) "1 director to follow" else "${directors.size} directors to follow"
    }
    val actors = graph.lounge.actorsNow()
    val actorLine = actors?.firstOrNull { it.started && !it.complete }?.let { "${it.saga.name}: ${it.watched} of ${it.owned} watched" }
        ?: actors?.takeIf { it.isNotEmpty() }?.let { if (it.size == 1) "1 actor to follow" else "${it.size} actors to follow" }
        ?: "The films of the faces you know, in order"
    val year = today.year
    val yearCount = history?.let { h -> plays(h, ZoneId.systemDefault().toKotlinTimeZone()).count { it.at.year == year } }
    val yearLine = when (yearCount) { null -> "$year so far"; 0 -> "Nothing watched in $year yet"; 1 -> "1 title so far in $year"; else -> "$yearCount titles so far in $year" }
    val badgeLine = badges?.let { b -> "${b.count { it.earned }} of ${b.size} earned" } ?: "What have you earned?"
    val day = Advent.openUpTo(today.toKotlinLocalDate())
    val opened = Advent.opened(graph.settings.adventOpened, year)
    val adventLine = when {
        day >= Advent.DOORS && opened.size >= Advent.DOORS -> "Every door is open"
        day !in opened -> "Door $day is ready to open"
        else -> "Door $day is open. ${opened.size} of ${Advent.DOORS} opened."
    }

    class Tile(val name: String, val line: String, val icon: ImageVector, val tint: Color, val art: String?, val go: () -> Unit)
    val channels = rememberLoader("lounge-channels" to (graph.store.profile?.id to graph.demo)) { graph.lounge.channels() }.load.value
    val onAir = channels?.firstOrNull()?.let { graph.lounge.tune(it) }
    val channelLine = when {
        channels == null -> "Your films, on air"
        channels.isEmpty() -> "Channels fill once you hold six films of a kind"
        onAir != null -> "On ${onAir.channel.name} now: ${onAir.now.item.title}"
        else -> "${channels.size} channels on air"
    }
    val best = graph.settings.quizBest
    val tiles = buildList {
        add(Tile("Sagas", sagaLine, Icons.road, Color(0xFF2D9CDB), roads?.firstOrNull()?.let { (it.next ?: it.stops.firstOrNull { s -> s.owned })?.item?.backdropUrl }) { nav.go(Route.Sagas) })
        add(Tile("Directors", directorLine, Icons.reel, Color(0xFFC8A951), directors?.firstOrNull()?.let { (it.next ?: it.stops.firstOrNull { s -> s.owned })?.item?.backdropUrl }) { nav.go(Route.Directors) })
        add(Tile("Actors", actorLine, Icons.star, Color(0xFFEF6C00), actors?.firstOrNull()?.let { (it.next ?: it.stops.firstOrNull { s -> s.owned })?.item?.backdropUrl }) { nav.go(Route.Actors) })
        add(Tile("Channels", channelLine, Icons.tv, Color(0xFFEB5757), onAir?.now?.item?.backdropUrl) { nav.go(Route.Channels) })
        add(Tile("Movie Night", "Eight films. Seven matches. One winner.", Icons.trophy, Color(0xFFF2994A), null) { nav.go(Route.MovieNight) })
        add(Tile("Quiz Night", if (best > 0) "Ten questions. Your best: $best" else "Ten questions about your own films", Icons.bolt, Color(0xFF2D9CDB), null) { nav.go(Route.Quiz) })
        add(Tile("Blind Ticket", "A film picked for you, its name kept back", Icons.ticket, Color(0xFFB3261E), null) { nav.go(Route.BlindTicket) })
        add(Tile("Time Machine", "Your library as it stood in any year", Icons.clock, Color(0xFFF2B36B), null) { nav.go(Route.TimeMachine) })
        if (Advent.inSeason(today.toKotlinLocalDate())) add(Tile("Advent Calendar", adventLine, Icons.gift, Color(0xFFC62828), null) { nav.go(Route.Advent) })
        add(Tile("Your $year", yearLine, Icons.star, Color(0xFF9B51E0), history?.firstOrNull()?.let { it.backdropUrl ?: it.seriesBackdropUrl }) { nav.go(Route.YearReview) })
        add(Tile("Badges", badgeLine, Icons.crown, Color(0xFFF2C94C), null) { nav.go(Route.Badges) })
        add(Tile("Can't Decide?", "One pick at a time, in your taste", Icons.sparkle, Color(0xFF27AE60), null) { nav.go(Route.WatchTonight) })
    }

    app.aurora.tv.ui.theme.SkyBox {
        if (festive(graph)) Snow()
        Column(Modifier.fillMaxSize().padding(start = G.contentX, end = G.safeX, top = G.safeTop + 2.dp)) {
            MarqueeText("The Lounge", 40.sp)
            T("Channels to tune in, film nights to settle, a quiz, and a year to look back on.", Type.body)
            Gap(h = 12.dp)
            tiles.chunked(4).forEachIndexed { r, row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEachIndexed { i, t ->
                        val door = remember(t.name) { doors.getOrPut(t.name) { FocusRequester() } }
                        LoungeTile(t.name, t.line, t.icon, t.tint, t.art, Modifier.weight(1f), door, onFocus = { lastDoor.value = t.name }, onClick = t.go)
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
                Gap(h = 8.dp)
            }
        }
    }
    LaunchedEffect(Unit) { if (lastDoor.value?.let { doors[it] }?.focusSoon() != true) doors["Sagas"]?.focusSoon() }
}

@Composable
internal fun LoungeTile(name: String, line: String, icon: ImageVector, tint: Color, art: String?, modifier: Modifier, fr: FocusRequester?, tall: Boolean = false, onFocus: (() -> Unit)? = null, onClick: () -> Unit) {
    val light = app.aurora.tv.ui.theme.Look.now.spec.light
    val base = if (light) G.artShade else G.surface
    Focusable(onClick, modifier.height(if (tall) 168.dp else 124.dp), onFocus = { if (it) onFocus?.invoke() }, shape = RoundedCornerShape(G.rCard), scale = 1.04f, focusRequester = fr, label = "$name. $line", aura = art) {
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(tint.copy(alpha = if (light) 0.72f else 0.34f).compositeOver(base), tint.copy(alpha = if (light) 0.44f else 0.10f).compositeOver(base)))))
        if (art != null) {
            Art(art, Modifier.fillMaxSize(), placeholder = Color.Transparent)
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to tint.copy(alpha = 0.75f).compositeOver(Color.Black), 0.55f to Color(0x99000000), 1f to Color(0x33000000))))
        } else {
            Icon(icon, 84.dp, Color.White.copy(alpha = 0.1f), Modifier.align(Alignment.TopEnd).offset(x = 12.dp, y = (-10).dp))
        }
        Column(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = 8.dp)) {
            Icon(icon, 18.dp, Color.White)
            Gap(h = 4.dp)
            MarqueeText(name, 28.sp, color = G.onArt, shadow = true)
            T(line, Type.meta, color = G.onArt, maxLines = 2, shadow = true, size = 14.sp)
        }
    }
}
