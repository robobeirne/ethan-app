package app.aurora.tv.ui.screens

import app.aurora.tv.ui.components.asideFromWords
import app.aurora.tv.ui.components.CardRow
import kotlinx.datetime.toKotlinLocalDate
import kotlinx.datetime.toKotlinTimeZone
import kotlinx.datetime.toKotlinLocalTime

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.Item
import app.aurora.silo.discover.SagaRoad
import app.aurora.silo.lounge.Advent
import app.aurora.silo.lounge.ShowTimes
import app.aurora.silo.lounge.Tuned
import app.aurora.tv.Graph
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.tint
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Today
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale

/**
 * One line of tonight's programme on Home: what is on, in a few words, and where it leads.
 * [kicker] is the small line over the name ("ON AIR · CHANNEL 3"), [line] the one under it.
 */
class Bill(val key: String, val kicker: String, val name: String, val line: String, val tint: Long, val icon: ImageVector, val art: String?, val route: Route,
    /** The one film it leads to, where it leads to one. */
    val film: Item? = null)

/** What the programme is drawn from. Each part may be missing: its line then stays off the bill. */
class TonightFacts(
    val onAir: Tuned? = null,
    val film: Item? = null,
    val roads: List<SagaRoad> = emptyList(),
    val adventOpened: Set<Int> = emptySet(),
    val watchedThisYear: Int? = null,
    val quizBest: Int = 0,
    /** The next thing on the calendar: what and when. */
    val coming: Pair<String, String>? = null,
)

/** "Saturday 12 December": the day, as the programme's heading says it. */
fun programmeDay(day: LocalDate): String =
    "${day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${day.dayOfMonth} ${day.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}"

/**
 * Tonight's programme, most pressing first: what is on air this minute, a film that fits the
 * evening with the time it would end, today's advent door, the road half travelled, then the
 * games. Nothing here repeats a row of Home: these are the Lounge's own things, brought out front.
 */
fun tonightBill(facts: TonightFacts, day: LocalDate, now: LocalTime): List<Bill> = buildList {
    facts.onAir?.let { t ->
        add(Bill("channel", "On air · Channel ${t.channel.number}", t.now.item.title, "${t.channel.name}, until ${wallClock(t.now.end)}", 0xFFEB5757, Icons.tv, t.now.item.backdropUrl, Route.Channels, t.now.item))
    }
    facts.film?.let { f ->
        val ends = if (f.totalSeconds > 0) ShowTimes.endsAt(now.toKotlinLocalTime(), f.totalSeconds).replaceFirstChar { it.lowercase() } else null
        val length = app.aurora.tv.ui.components.runtimeText(f.totalSeconds)
        add(Bill("film", "Tonight’s film", f.title, listOfNotNull(length.takeIf { it.isNotEmpty() }, ends).joinToString(", ").ifEmpty { "Picked for this evening" }, 0xFF2D9CDB, Icons.film, f.backdropUrl, Route.Details(f.detailTarget), f))
    }
    if (Advent.inSeason(day.toKotlinLocalDate())) {
        val door = Advent.openUpTo(day.toKotlinLocalDate())
        if (door !in facts.adventOpened) add(Bill("advent", "Advent calendar", "Door $door", "A film for tonight", 0xFFC62828, Icons.gift, null, Route.Advent))
    }
    facts.roads.firstOrNull { it.started && !it.complete }?.let { r ->
        val next = r.next?.item
        add(Bill("saga", "Your road", r.saga.name, next?.let { "Next: ${it.title}" } ?: "${r.watched} of ${r.owned} watched", 0xFF2D9CDB, Icons.road, next?.backdropUrl, Route.Saga(r.saga.id), next))
    }
    // The calendar and the Lounge left the side rail: this strip is their door on Home.
    facts.coming?.let { (what, whenSaid) ->
        add(Bill("coming", "Coming up · ${whenSaid.replaceFirstChar { it.uppercase() }}", what, "See the next 30 days", 0xFF2D9CDB, Icons.calendar, null, Route.Coming))
    }
    add(Bill("ticket", "Blind ticket", "Admit one", "A film picked for you, its name kept back", 0xFFB3261E, Icons.ticket, null, Route.BlindTicket))
    add(Bill("night", "Film night", "Movie Night", "Eight films, one winner", 0xFFF2994A, Icons.trophy, null, Route.MovieNight))
    add(Bill("quiz", "Quiz night", "Ten questions", if (facts.quizBest > 0) "About your own films. Best: ${facts.quizBest}" else "About your own films", 0xFF8E6BE8, Icons.bolt, null, Route.Quiz))
    // The year in review belongs to the year's last weeks and its first.
    if (day.monthValue == 12 || (day.monthValue == 1 && day.dayOfMonth <= 14)) {
        val year = if (day.monthValue == 1) day.year - 1 else day.year
        val count = facts.watchedThisYear
        add(Bill("year", "Looking back", "Your $year", if (count != null && count > 0) "$count titles watched" else "The year in review", 0xFF9B51E0, Icons.star, null, Route.YearReview))
    }
    add(Bill("lounge", "More to do", "The Lounge", "Sagas, channels, badges and more", 0xFF9B51E0, Icons.ticket, null, Route.Lounge))
}

/** The film each evening was given, by its date and who watches. */
private val TONIGHT = java.util.Collections.synchronizedMap(java.util.WeakHashMap<Graph, Pair<String, String>>())

/** Reads what the programme needs. Each part is asked apart, so one that fails costs only its own line. */
suspend fun tonightFacts(graph: Graph): TonightFacts = coroutineScope {
    val lounge = graph.lounge
    val onAir = async { runCatching { lounge.channels().firstOrNull()?.let(lounge::tune) }.getOrNull() }
    val film = async { runCatching { graph.catalog.watchTonightCards("discover", emptyList()).items.filter { !it.isSeries && !it.isEpisode }.let { films ->
            // Not the film Home already leads with or carries on with: one film once on a screen.
            val home = graph.memoryHome().orEmpty().filter { it.isResumeRow || it.isNextUpRow || it.featured }.flatMap { it.items }.map { it.detailTarget }.toSet()
            // One evening, one film: opening it and coming back must not find another in its place.
            val evening = "${Today.date}|${graph.store.profile?.id}|${graph.demo}"
            val kept = TONIGHT[graph]?.takeIf { it.first == evening }?.second
            (films.firstOrNull { it.detailTarget == kept } ?: films.firstOrNull { it.detailTarget !in home } ?: films.firstOrNull())?.also { TONIGHT[graph] = evening to it.detailTarget }
        } }.getOrNull() }
    val roads = async { runCatching { lounge.roads() }.getOrDefault(emptyList()) }
    val year = Today.date.year
    val watched = async {
        runCatching { app.aurora.silo.lounge.plays(lounge.history(), java.time.ZoneId.systemDefault().toKotlinTimeZone()).count { it.at.year == year } }.getOrNull()
    }
    val coming = async {
        runCatching { nextUp(graph.catalog.calendar(Today.date.toString(), Today.date.plusDays(30).toString(), "following", java.time.ZoneId.systemDefault().id), Today.date) }.getOrNull()
    }
    TonightFacts(onAir.await(), film.await(), roads.await(), Advent.opened(graph.settings.adventOpened, year), watched.await(), graph.settings.quizBest, coming.await())
}

/**
 * Tonight's programme as a strip on Home. Each tile is a small poster for one thing to do this
 * evening. [restore] names the tile Back returns to; [onTile] tells the page where focus is.
 */
@Composable
fun TonightStrip(plain: List<Bill>, day: LocalDate, restore: String?, onTile: (String) -> Unit, pool: List<String> = emptyList(), onOpen: (Bill) -> Unit) {
    // Every tile hangs a picture of the library: its own film, or one the page does not show yet. The Advent door is drawn.
    val bill = remember(plain, pool) {
        val hung = shareArt(plain.map { it.art }, pool)
        plain.mapIndexed { i, b -> if (b.key == "advent" || b.art != null) b else Bill(b.key, b.kicker, b.name, b.line, b.tint, b.icon, hung[i], b.route, b.film) }
    }
    val back = remember { FocusRequester() }
    val at = remember(bill) { bill.indexOfFirst { it.key == restore }.coerceAtLeast(0) }
    val state = rememberLazyListState(at)
    Column(Modifier.padding(bottom = 16.dp)) {
        // The same distance over its tiles as every row's name keeps.
        Row(Modifier.padding(start = G.contentX, end = G.safeX, bottom = 4.dp)) {
            T("Tonight", Type.heading, Modifier.alignByBaseline())
            Gap(w = 8.dp)
            T(programmeDay(day), Type.meta, Modifier.alignByBaseline(), color = G.onArtDim, shadow = true)
        }
        CardRow(state = state, contentPadding = PaddingValues(start = G.contentX, end = 240.dp, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
            items(bill, key = { it.key }) { b ->
                val tint = G.tint(Color(b.tint))
                Focusable({ onOpen(b) }, Modifier.size(248.dp, 124.dp), shape = RoundedCornerShape(G.rCard), scale = 1.05f, focusRequester = if (b.key == restore) back else null,
                    onFocus = { if (it) onTile(b.key) }, label = "${b.kicker}. ${b.name}. ${b.line}", aura = b.art,
                    land = b.art.takeIf { b.route is Route.Details || b.route is Route.Saga || b.route is Route.Channels }) {
                    if (b.key == "advent") DoorAjar(b.name.filter { it.isDigit() })
                    else {
                        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(tint.copy(alpha = 0.5f).compositeOver(G.artShade), G.artShade))))
                        if (b.art != null) Art(b.art, Modifier.fillMaxSize().asideFromWords(), placeholder = Color.Transparent)
                        // The film itself, whole. Its own dark side carries the words: no colour of ours laid over it.
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x26000000), 0.36f to Color(0x59000000), 1f to Color(0xE6000000))))
                    }
                    Column(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = 8.dp)) {
                        T(b.kicker, Type.caption, color = Color.White.copy(alpha = 0.86f), weight = FontWeight.Bold, maxLines = 1, shadow = true)
                        MarqueeText(b.name, 28.sp, maxLines = 1, shadow = true)
                        T(b.line, Type.caption, color = Color.White.copy(alpha = 0.86f), maxLines = 1, shadow = true)
                    }
                }
            }
        }
    }
    LaunchedEffect(restore) { if (restore != null && bill.any { it.key == restore }) back.focusSoon() }
}

/** Today's door of the Advent calendar: a painted door standing a hand's width open, with the light of the room behind it. */
@Composable
private fun DoorAjar(number: String) {
    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0xFF14100E), 0.5f to Color(0xFF2A1410), 1f to Color(0xFF3A1B12)))) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val top = size.height * 0.1f; val foot = size.height * 1.02f
            val left = size.width * 0.62f; val right = size.width * 0.9f
            val gap = size.width * 0.075f; val lean = size.height * 0.055f
            val warm = Color(0xFFFFD98A)
            // The light on the wall and on the floor.
            drawRect(Brush.radialGradient(listOf(warm.copy(alpha = 0.5f), Color.Transparent), center = androidx.compose.ui.geometry.Offset(right - gap / 2, size.height * 0.55f), radius = size.height * 0.95f))
            // The room behind.
            drawRect(Brush.verticalGradient(listOf(Color(0xFFFFF3CF), Color(0xFFFFC65C))), androidx.compose.ui.geometry.Offset(left, top), androidx.compose.ui.geometry.Size(right - left, foot - top))
            // The leaf, hung on the left, turned a little into the room.
            val leaf = androidx.compose.ui.graphics.Path().apply { moveTo(left, top); lineTo(right - gap, top + lean); lineTo(right - gap, foot); lineTo(left, foot); close() }
            drawPath(leaf, Brush.horizontalGradient(listOf(Color(0xFF7A161B), Color(0xFFB3262C)), left, right - gap))
            fun panel(y0: Float, y1: Float) {
                val x0 = left + (right - left) * 0.12f; val x1 = right - gap - (right - left) * 0.1f
                val p = androidx.compose.ui.graphics.Path().apply { moveTo(x0, y0); lineTo(x1, y0 + lean * 0.7f); lineTo(x1, y1); lineTo(x0, y1); close() }
                drawPath(p, Color(0xFF8F1B21)); drawPath(p, Color(0x66FFD98A), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f))
            }
            panel(size.height * 0.2f, size.height * 0.52f); panel(size.height * 0.6f, size.height * 0.94f)
            drawCircle(warm, size.height * 0.022f, androidx.compose.ui.geometry.Offset(right - gap - (right - left) * 0.05f, size.height * 0.57f))
            // The frame.
            val post = 3.dp.toPx()
            drawLine(Color(0xFFE9D3A2), androidx.compose.ui.geometry.Offset(left, foot), androidx.compose.ui.geometry.Offset(left, top), post)
            drawLine(Color(0xFFE9D3A2), androidx.compose.ui.geometry.Offset(left - post / 2, top), androidx.compose.ui.geometry.Offset(right + post / 2, top), post)
            drawLine(Color(0xFFE9D3A2), androidx.compose.ui.geometry.Offset(right, top), androidx.compose.ui.geometry.Offset(right, foot), post)
        }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0xB3000000), 0.6f to Color.Transparent)))
    }
}
