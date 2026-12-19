package app.aurora.tv.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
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
class Bill(val key: String, val kicker: String, val name: String, val line: String, val tint: Long, val icon: ImageVector, val art: String?, val route: Route)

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
        add(Bill("channel", "On air · Channel ${t.channel.number}", t.now.item.title, "${t.channel.name}. Ends ${wallClock(t.now.end)}, then ${t.next.item.title}.", 0xFFEB5757, Icons.tv, t.now.item.backdropUrl, Route.Channels))
    }
    facts.film?.let { f ->
        val ends = if (f.totalSeconds > 0) ShowTimes.endsAt(now.toKotlinLocalTime(), f.totalSeconds).replaceFirstChar { it.lowercase() } else null
        val length = app.aurora.tv.ui.components.runtimeText(f.totalSeconds)
        add(Bill("film", "Tonight's film", f.title, listOfNotNull(length.takeIf { it.isNotEmpty() }, ends?.let { "Start now, $it" }).joinToString(". ").ifEmpty { "Picked for this evening" } + ".", 0xFF2D9CDB, Icons.film, f.backdropUrl, Route.Details(f.detailTarget)))
    }
    if (Advent.inSeason(day.toKotlinLocalDate())) {
        val door = Advent.openUpTo(day.toKotlinLocalDate())
        if (door !in facts.adventOpened) add(Bill("advent", "Advent · ${day.dayOfMonth} December", "Door $door", "Today's door is ready to open.", 0xFFC62828, Icons.gift, null, Route.Advent))
    }
    facts.roads.firstOrNull { it.started && !it.complete }?.let { r ->
        val next = r.next?.item
        add(Bill("saga", "Your road", r.saga.name, "${r.watched} of ${r.owned} watched." + (next?.let { " Next: ${it.title}." } ?: ""), 0xFF2D9CDB, Icons.road, next?.backdropUrl, Route.Saga(r.saga.id)))
    }
    // The calendar and the Lounge left the side rail: this strip is their door on Home.
    facts.coming?.let { (what, whenSaid) ->
        add(Bill("coming", "Coming up · ${whenSaid.replaceFirstChar { it.uppercase() }}", what, "See the next 30 days.", 0xFF2D9CDB, Icons.calendar, null, Route.Coming))
    }
    add(Bill("ticket", "Blind ticket", "Admit one", "A film picked for you, its name kept back.", 0xFFB3261E, Icons.ticket, null, Route.BlindTicket))
    add(Bill("night", "Film night", "Movie Night", "Eight films. Seven matches. One winner.", 0xFFF2994A, Icons.trophy, null, Route.MovieNight))
    add(Bill("quiz", "Quiz night", "Ten questions", if (facts.quizBest > 0) "About your own films. Your best: ${facts.quizBest}." else "About your own films.", 0xFF8E6BE8, Icons.bolt, null, Route.Quiz))
    // The year in review belongs to the year's last weeks and its first.
    if (day.monthValue == 12 || (day.monthValue == 1 && day.dayOfMonth <= 14)) {
        val year = if (day.monthValue == 1) day.year - 1 else day.year
        val count = facts.watchedThisYear
        add(Bill("year", "Looking back", "Your $year", if (count != null && count > 0) "$count titles watched. See the year in review." else "The year in review.", 0xFF9B51E0, Icons.star, null, Route.YearReview))
    }
    add(Bill("lounge", "More to do", "The Lounge", "Sagas, channels, badges and the rest.", 0xFF9B51E0, Icons.ticket, null, Route.Lounge))
}

/** Reads what the programme needs. Each part is asked apart, so one that fails costs only its own line. */
suspend fun tonightFacts(graph: Graph): TonightFacts = coroutineScope {
    val lounge = graph.lounge
    val onAir = async { runCatching { lounge.channels().firstOrNull()?.let(lounge::tune) }.getOrNull() }
    val film = async { runCatching { graph.catalog.watchTonightCards("discover", emptyList()).items.firstOrNull { !it.isSeries && !it.isEpisode } }.getOrNull() }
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
fun TonightStrip(bill: List<Bill>, day: LocalDate, restore: String?, onTile: (String) -> Unit, onOpen: (Bill) -> Unit) {
    val back = remember { FocusRequester() }
    val at = remember(bill) { bill.indexOfFirst { it.key == restore }.coerceAtLeast(0) }
    val state = rememberLazyListState(at)
    Column(Modifier.padding(bottom = 18.dp)) {
        Row(Modifier.padding(start = G.contentX, end = G.safeX, bottom = 4.dp), verticalAlignment = Alignment.Bottom) {
            MarqueeText("Tonight", 30.sp)
            Gap(w = 12.dp)
            T(programmeDay(day), Type.meta, Modifier.padding(bottom = 5.dp), color = G.accent, weight = FontWeight.SemiBold)
        }
        LazyRow(state = state, contentPadding = PaddingValues(start = G.contentX, end = 240.dp, top = 6.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(G.cardGap + 2.dp)) {
            items(bill, key = { it.key }) { b ->
                val tint = Color(b.tint)
                Focusable({ onOpen(b) }, Modifier.size(226.dp, 112.dp), shape = RoundedCornerShape(10.dp), scale = 1.05f, focusRequester = if (b.key == restore) back else null,
                    onFocus = { if (it) onTile(b.key) }, label = "${b.kicker}. ${b.name}. ${b.line}", aura = b.art) {
                    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(tint.copy(alpha = 0.62f).compositeOver(G.surface), tint.copy(alpha = 0.14f).compositeOver(G.surface)))))
                    if (b.art != null) {
                        Art(b.art, Modifier.fillMaxSize(), placeholder = Color.Transparent)
                        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to tint.copy(alpha = 0.78f).compositeOver(Color.Black), 0.6f to Color(0xA6000000), 1f to Color(0x40000000))))
                    } else {
                        Icon(b.icon, 78.dp, Color.White.copy(alpha = 0.1f), Modifier.align(Alignment.TopEnd).offset(x = 10.dp, y = (-8).dp))
                    }
                    Column(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = 9.dp)) {
                        T(b.kicker.uppercase(), Type.caption, color = Color.White.copy(alpha = 0.86f), weight = FontWeight.Bold, maxLines = 1, shadow = true)
                        MarqueeText(b.name, 24.sp, maxLines = 1, shadow = true)
                        T(b.line, Type.meta, color = G.ink, maxLines = 2, shadow = true, size = 14.sp)
                    }
                }
            }
        }
    }
    LaunchedEffect(restore) { if (restore != null && bill.any { it.key == restore }) back.focusSoon() }
}
