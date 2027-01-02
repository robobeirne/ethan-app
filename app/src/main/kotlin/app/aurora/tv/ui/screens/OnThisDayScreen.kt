package app.aurora.tv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.silo.MONTHS
import app.aurora.silo.SectionSetting
import app.aurora.silo.lounge.DayBook
import app.aurora.silo.lounge.OnThisDay
import app.aurora.silo.lounge.OwnPlace
import app.aurora.tv.Graph
import app.aurora.tv.LocalGraph
import app.aurora.tv.OwnRows
import app.aurora.tv.ui.components.CardRow
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.EmptySpot
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.PosterCard
import app.aurora.tv.ui.components.RowHeading
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.components.value
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Today
import app.aurora.tv.ui.theme.Type

private val DAY_NAMES = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
private val MONTH_NAMES = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

/** "Friday 1 January". */
internal fun longDay(d: kotlinx.datetime.LocalDate) = "${DAY_NAMES[d.dayOfWeek.ordinal]} ${d.day} ${MONTH_NAMES[d.month.ordinal]}"

/** The rows that keep their place above "On this day" until it is moved: the ones that carry on, and the rows this television makes itself. */
private fun leads(s: HomeSection) = s.isResumeRow || s.isNextUpRow || s.id == NEXT_FILM_ROW || s.id.startsWith(OwnRows.ID)

/**
 * Home's rows with "On this day" among them, on a day that has something and while the profile
 * keeps the row. The day's book is made once a day, behind Home, and the row stands where the
 * Home rows page last put it.
 */
@Composable
fun withOnThisDay(sections: List<HomeSection>): List<HomeSection> {
    val graph = LocalGraph.current
    val on = graph.settings.onThisDay && !graph.settings.onThisDayHidden
    val day = Today.date
    val book by produceState(if (on) graph.loungeTwo.dayNow() else null, graph.store.profile?.id, graph.demo, graph.kids, on, day) {
        if (!on) { value = null; return@produceState }
        runCatching { graph.loungeTwo.day() }.onSuccess { value = it }
    }
    val after = graph.settings.onThisDayAfter
    return remember(sections, book, after) { book?.let(OnThisDay::row)?.let { OwnPlace.place(sections, it, after, ::leads) } ?: sections }
}

/**
 * The server's rows for the Home rows page, with "On this day" among them so it is hidden and moved
 * as they are. With the setting off the page is as it was before: the row is not listed at all.
 */
suspend fun homeRowsWithOwn(graph: Graph): List<SectionSetting> {
    val rows = graph.catalog.homeRowSettings()
    return if (!graph.settings.onThisDay) rows else OwnPlace.join(rows, OnThisDay.ROW, OnThisDay.LABEL, graph.settings.onThisDayAfter, hidden = graph.settings.onThisDayHidden)
}

/** Saves the Home rows page's list: the server hears of its own rows, and this television keeps where "On this day" stands and whether it shows. */
suspend fun saveHomeRowsWithOwn(graph: Graph, rows: List<SectionSetting>) {
    val split = OwnPlace.split(rows, OnThisDay.ROW)
    graph.catalog.saveHomeRows(split.server)
    if (split.present) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
        graph.settings.onThisDayAfter = split.after
        graph.settings.onThisDayHidden = split.hidden
    }
}

/** The one line the Lounge's tile says: today's lead anniversary, from the book Home has already made. */
@Composable
fun onThisDayTileLine(): String {
    val graph = LocalGraph.current
    val book = rememberLoader("on-this-day-line" to Triple(graph.store.profile?.id, graph.demo to graph.kids, Today.date)) { graph.loungeTwo.day() }.load.value
    return OnThisDay.line(book)
}

/**
 * On this day: the shelf's films and series that came out on today's date in earlier years, the
 * round years first; what the profile watched on this date; and the rest of this week's
 * anniversaries. Home's row shows the first of these; this page shows all of it.
 */
@Composable
fun OnThisDayScreen() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val day = Today.date
    val loader = rememberLoader("on-this-day" to Triple(graph.store.profile?.id, graph.demo to graph.kids, day)) { graph.loungeTwo.day() }
    // What held focus last: Back from a title's page lands on its poster.
    var last by rememberSaveable { mutableStateOf<String?>(null) }
    val posters = remember { HashMap<String, FocusRequester>() }
    app.aurora.tv.ui.theme.SkyBox(follow = true) {
        when (val l = loader.load) {
            Load.Loading -> Centered { Spinner(36.dp) }
            is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
            is Load.Ready -> {
                val book = l.value
                if (book.empty) EmptySpot("A quiet day", "Nothing on your shelf came out on ${book.today.day} ${MONTH_NAMES[book.today.month.ordinal]} or in the days around it, and nothing was watched on it in earlier years.", Icons.calendar)
                else {
                    val shelves = remember(book) { dayShelves(book) }
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = G.safeTop + 8.dp, bottom = 32.dp)) {
                        MarqueeText("On this day", 40.sp, Modifier.padding(start = G.contentX))
                        T(longDay(book.today) + if (book.quietDay) ". Nothing fell on today itself, so here is the week." else ".", Type.body, Modifier.padding(start = G.contentX, end = G.safeX), maxLines = 1)
                        Gap(h = 16.dp)
                        shelves.forEachIndexed { s, shelf -> Column(Modifier.wholeInFocus()) {
                            RowHeading(shelf.title)
                            CardRow(contentPadding = PaddingValues(start = G.contentX, end = G.safeX, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                                items(shelf.cards, key = { "$s:${it.item.id}" }) { c ->
                                    val key = "$s:${c.item.id}"
                                    Column(Modifier.width(G.posterW), horizontalAlignment = Alignment.CenterHorizontally) {
                                        PosterCard(c.item, { openItem(nav, c.item, graph.settings.okAction == "play") }, focusRequester = posters.at(key), onFocus = { if (it) last = key })
                                        Gap(h = 8.dp)
                                        T(c.under, Type.caption, maxLines = 1, align = TextAlign.Center)
                                    }
                                }
                            }
                            Gap(h = 8.dp)
                        } }
                    }
                    LaunchedEffect(book) {
                        val first = shelves.firstOrNull()?.let { s -> s.cards.firstOrNull()?.let { "0:${it.item.id}" } }
                        if (last?.let { posters[it] }?.focusSoon() != true) first?.let { posters[it] }?.focusSoon()
                    }
                }
            }
        }
    }
}

/** With focus inside it the page scrolls until this stands whole: a shelf's heading, its posters and the line under them. */
@Composable
private fun Modifier.wholeInFocus(): Modifier {
    val ask = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    return bringIntoViewRequester(ask).onSizeChanged { size = it }.onFocusChanged {
        if (it.hasFocus) scope.launch { delay(40); ask.bringIntoView(androidx.compose.ui.geometry.Rect(0f, 0f, size.width.toFloat(), size.height.toFloat())) }
    }
}

private class DayCard(val item: Item, val under: String)
private class DayShelf(val title: String, val cards: List<DayCard>)

/** The page's rows: the lead anniversary's year under its own heading, the day's other years, what was watched, then the week. */
private fun dayShelves(book: DayBook): List<DayShelf> = buildList {
    val lead = book.released.firstOrNull()
    if (lead != null) {
        val (same, rest) = book.released.partition { it.years == lead.years }
        add(DayShelf(OnThisDay.heading(lead.years), same.map { DayCard(it.item, "${it.on.day} ${MONTHS[it.on.month.ordinal]} ${it.on.year - it.years}") }))
        if (rest.isNotEmpty()) add(DayShelf("Also released on this day", rest.map { DayCard(it.item, OnThisDay.ago(it.years)) }))
    }
    val first = book.watched.firstOrNull()
    if (first != null) {
        val (same, rest) = book.watched.partition { it.years == first.years }
        add(DayShelf(OnThisDay.memoryHeading(first), same.map { DayCard(it.item, "${it.at.day} ${MONTHS[it.at.month.ordinal]} ${it.at.year}") }))
        if (rest.isNotEmpty()) add(DayShelf("On this day in other years you watched", rest.map { DayCard(it.item, OnThisDay.ago(it.years)) }))
    }
    if (book.week.isNotEmpty()) add(DayShelf(if (book.quietDay) "Anniversaries this week" else "Also this week", book.week.map { DayCard(it.item, "${OnThisDay.dayName(it.on)}, ${OnThisDay.ago(it.years).replaceFirstChar { c -> c.lowercase() }}") }))
}

/** The place of a card, made the first time it is asked for. */
private fun MutableMap<String, FocusRequester>.at(key: String): FocusRequester = getOrPut(key) { FocusRequester() }
