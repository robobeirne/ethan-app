package app.aurora.tv.ui.screens

import app.aurora.tv.ui.components.focusSoon
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.launch
import app.aurora.tv.ui.components.CardRow
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.aurora.silo.CalendarDay
import app.aurora.silo.CalendarEvent
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.EmptyPage
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** "Today", "Tomorrow", "Thursday 10 December": how a day reads at the head of its row. */
fun dayHeading(date: String, today: LocalDate = LocalDate.now()): String {
    val d = runCatching { LocalDate.parse(date) }.getOrNull() ?: return date
    return when (d) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        else -> d.format(DateTimeFormatter.ofPattern(if (d.year == today.year) "EEEE d MMMM" else "EEEE d MMMM yyyy", Locale.UK))
    }
}

/** The same over a single card, short enough to stand whole: "Mon 28 Dec". */
internal fun dayShort(day: String, today: LocalDate = LocalDate.now()): String {
    val d = runCatching { LocalDate.parse(day) }.getOrNull() ?: return day
    return if (d == today || d == today.plusDays(1)) dayHeading(day, today) else d.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK))
}

/** When it goes out, on this Fire TV's clock: "20:00". */
internal fun airTime(e: CalendarEvent): String? = e.airAt?.let { at -> runCatching { java.time.OffsetDateTime.parse(at).atZoneSameInstant(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm")) }.getOrNull() }

/** The line under a calendar poster: the episode and its time, or which home release a film gets. */
fun eventLine(e: CalendarEvent): String {
    val ep = if (e.seasonNumber != null && e.episodeNumber != null) "S${e.seasonNumber}:E${e.episodeNumber}" else null
    val time = airTime(e)
    return when {
        e.type == "movie" && "physical" in e.badges -> "On disc"
        e.type == "movie" -> "Digital release"
        else -> listOfNotNull(ep, time).joinToString(" · ").ifEmpty { "New episode" }
    }
}

/**
 * The next thing on the calendar: what ("Lowtide S4:E1") and when ("tomorrow"). Null when the
 * next 30 days hold nothing. The profile's page and tonight's programme both say it.
 */
fun nextUp(days: List<CalendarDay>, today: LocalDate = LocalDate.now()): Pair<String, String>? {
    val day = days.filter { it.items.isNotEmpty() }.minByOrNull { it.date } ?: return null
    val e = day.items.first()
    val ep = if (e.seasonNumber != null && e.episodeNumber != null) " S${e.seasonNumber}:E${e.episodeNumber}" else ""
    val d = runCatching { LocalDate.parse(day.date) }.getOrNull()
    val whenSaid = when (d) {
        null -> day.date
        today -> "today"
        today.plusDays(1) -> "tomorrow"
        else -> if (d.isBefore(today.plusDays(7))) d.format(DateTimeFormatter.ofPattern("EEEE", Locale.UK)) else d.format(DateTimeFormatter.ofPattern("d MMMM", Locale.UK))
    }
    return "${e.title}$ep" to whenSaid
}

/** [nextUp] as one line: "Lowtide S4:E1, tomorrow". */
fun nextUpLine(days: List<CalendarDay>, today: LocalDate = LocalDate.now()): String? = nextUp(days, today)?.let { "${it.first}, ${it.second}" }

/** A premiere or finale, said plainly; nothing for an ordinary episode. */
fun eventFlag(e: CalendarEvent): String? = when {
    "series_premiere" in e.badges -> "New series"
    "season_premiere" in e.badges || e.type == "season_premiere" -> "Premiere"
    "finale" in e.badges -> "Finale"
    else -> null
}

/**
 * Coming Up: the next month of new episodes for shows this profile follows, and films that
 * reach digital or disc release, a row per day. Silo reads the days in this Fire TV's zone.
 * Under the Films or Series tab strip ([kind] set, no [heading]) it keeps to that kind.
 */
@Composable
fun ComingUpTab(kind: String? = null, heading: Boolean = true) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val films = kind == app.aurora.silo.discover.MOVIES
    var filter by androidx.compose.runtime.saveable.rememberSaveable(kind) { mutableStateOf(if (films) "all" else "following") }
    val spot = app.aurora.tv.ui.components.rememberSpot(kind, filter)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var menu by remember { mutableStateOf<app.aurora.silo.Item?>(null) }
    val zone = remember { ZoneId.systemDefault().id }
    val today = remember { LocalDate.now() }
    val loader = rememberLoader(listOf(graph.store.profile?.id, graph.demo, filter)) {
        graph.catalog.calendar(today.toString(), today.plusDays(30).toString(), filter, zone)
            .map { d -> if (kind == null) d else d.copy(items = d.items.filter { app.aurora.silo.discover.LibraryTabs.eventFits(kind, it.seriesId) }) }
    }
    var onChips by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf(false) }
    // The first premiere ahead lights the whole page, edge to edge, with its own picture.
    val star = (loader.load as? Load.Ready)?.value?.firstOrNull { it.items.isNotEmpty() }?.items?.singleOrNull()
    val starItem by androidx.compose.runtime.produceState<app.aurora.silo.Item?>(null, star?.target) { value = star?.let { runCatching { graph.catalog.item(it.target) }.getOrNull() } }
    if (heading && star != null) app.aurora.tv.ui.components.Backdrop(starItem?.backdropUrl)
    CompositionLocalProvider(app.aurora.tv.ui.components.LocalOnArt provides (heading && star != null)) { Column(Modifier.fillMaxSize().padding(top = if (heading) G.safeTop + 8.dp else 0.dp)) {
        if (heading) {
            T("Coming Up", Type.page, Modifier.padding(start = G.contentX), color = app.aurora.tv.ui.components.inkHere())
            // Under a premiere the page explains itself, and the dates that follow need the room.
            if (star == null) Gap(h = 4.dp)
            if (star == null) T("New episodes and home releases over the next 30 days.", Type.meta, Modifier.padding(start = G.contentX), color = app.aurora.tv.ui.components.inkDimHere())
            Gap(h = 12.dp)
        }
        Row(Modifier.padding(start = G.contentX).onFocusChanged { onChips = it.hasFocus }.focusGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val choices = if (films) listOf("watchlist" to "My List", "all" to "Everything")
                else listOf("following" to "Shows you watch", "watchlist" to "My List", "all" to "Everything")
            choices.forEach { (k, label) -> Chip(label, selected = filter == k) { filter = k; picked = true } }
        }
        Gap(h = 16.dp)
        when (val l = loader.load) {
            Load.Loading -> Centered { Spinner(36.dp) }
            is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
            is Load.Ready -> if (l.value.all { it.items.isEmpty() }) {
                run {
                    EmptyPage("Nothing coming up", when (filter) {
                        "following" -> "New episodes of shows you’re part way through show here. Try Everything for the whole library."
                        "watchlist" -> "Add a series or an upcoming film to My List to see its dates here."
                        else -> "Silo has no air dates or release dates in the next 30 days."
                    }, Icons.calendar, if (filter != "all") "Show everything" else if (films) "Browse films" else "Browse series", Modifier.padding(start = G.contentX, top = 24.dp), grab = false) {
                        if (filter != "all") filter = "all" else nav.home(if (films) app.aurora.tv.ui.nav.Tab.Films else app.aurora.tv.ui.nav.Tab.Series)
                    }
                }
            } else {
                DayRows(l.value, today, spot, starItem, heading, onMenu = { e ->
                    // A date holds a title's name and picture. Its menu needs the title itself.
                    scope.launch { runCatching { graph.catalog.item(e.target) }.onSuccess { menu = it }.onFailure { app.aurora.tv.ui.components.Toast.show("Couldn’t reach Silo. Try again.") } }
                }) { e -> nav.go(Route.Details(e.target)) }
                // The premiere's own button leads the page. A chip somebody pressed keeps focus, and so does the menu.
                if (spot.returning || (heading && star != null && onChips && !picked)) LaunchedEffect(Unit) { spot.focus.focusSoon() }
            }
        }
    } }
    app.aurora.tv.ui.components.ActionPanel(menu, menu?.let { app.aurora.tv.ui.components.cardActions(it, null, graph.catalog, nav, scope, hide = {}, refresh = loader::retry, canClearProgress = graph.features.clearProgress) }.orEmpty()) { menu = null }
}

/** The hero's own words: "Tonight at 20:00", "Tomorrow", "Saturday 2 January". */
internal fun heroWhen(day: String, e: CalendarEvent, today: LocalDate): String {
    val time = airTime(e)
    val evening = (time?.take(2)?.toIntOrNull() ?: 0) >= 17
    val name = dayHeading(day, today).let { if (it == "Today" && evening) "Tonight" else it }
    return if (time != null) "$name at $time" else name
}

/** The episode's name, unless it only says the series' name again ("Low Tide" of "Lowtide"). */
internal fun episodeName(e: CalendarEvent): String? {
    fun bare(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
    return e.episodeTitle?.takeIf { it.isNotBlank() && bare(it) != bare(e.title) }
}

/**
 * The days ahead. A day with one thing on it, first in line, takes the screen: its picture, its date and
 * what it is. Days with one or two things share a row, each card under its own date; a full day gets its own.
 */
@Composable
private fun DayRows(days: List<CalendarDay>, today: LocalDate, spot: app.aurora.tv.ui.components.Spot, star: app.aurora.silo.Item?, open: Boolean, onMenu: (CalendarEvent) -> Unit, onOpen: (CalendarEvent) -> Unit) {
    val full = days.filter { it.items.isNotEmpty() }
    val hero = full.first().takeIf { it.items.size == 1 }
    val rest = if (hero != null) full.drop(1) else full
    spot.open(full.flatMap { d -> d.items.map { d.date + it.contentId } })
    // Neighbouring thin days run together.
    val rows = remember(rest) {
        val out = ArrayList<MutableList<CalendarDay>>()
        for (d in rest) { val last = out.lastOrNull(); if (last != null && d.items.size <= 2 && last.last().items.size <= 2) last.add(d) else out.add(mutableListOf(d)) }
        out
    }
    // With the premiere in focus the page stands at its top, so its lettering is never pushed out by its own button.
    var onStar by remember { mutableStateOf(open && !spot.returning) }
    app.aurora.tv.ui.components.RowPages(head = { if (onStar) 1000.dp else 80.dp }) { inRow -> LazyColumn(contentPadding = PaddingValues(bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (hero != null) item(key = "hero") { Box(Modifier.onFocusChanged { onStar = open && it.hasFocus }) { EventHero(hero.date, hero.items.first(), star, open, today, spot.here(hero.date + hero.items.first().contentId), { onMenu(hero.items.first()) }) { onOpen(hero.items.first()) } } }
        rows.forEachIndexed { at, run ->
            item(key = run.first().date) {
                Column {
                    // Every card stands as far below its row's top, so each row lands alike.
                    if (run.size == 1 && at > 0) Gap(h = 32.dp)
                    // Under a premiere the dates that follow stand whole at the foot of the page, small enough to be read at one look.
                    val slips = hero != null && open && at == 0
                    T(if (slips) "After that" else if (run.size > 1) "Coming days" else dayHeading(run.first().date, today), Type.title, Modifier.padding(start = G.contentX), color = if (slips) app.aurora.tv.ui.components.inkHere() else G.ink)
                    Gap(h = 8.dp)
                    inRow { CardRow(contentPadding = PaddingValues(horizontal = G.contentX), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                        run.forEach { day -> items(day.items, key = { day.date + it.contentId }) { e -> (if (slips) ::EventSlip else ::EventCard)(e, dayShort(day.date, today).takeIf { run.size > 1 || slips }, spot.here(day.date + e.contentId), { onMenu(e) }) { onOpen(e) } } }
                    } }
                }
            }
        }
    } }
}

/** One premiere: its lettering, its day in large letters, what it is. On the page itself its picture fills the screen; inside another page it hangs in a card. */
@Composable
private fun EventHero(day: String, e: CalendarEvent, item: app.aurora.silo.Item?, open: Boolean, today: LocalDate, spot: Modifier, onMenu: () -> Unit, onClick: () -> Unit) {
    val flag = eventFlag(e)
    val said = heroWhen(day, e, today)
    val line = listOfNotNull(flag, eventLine(e).substringBefore(" · ").takeIf { airTime(e) != null || e.type == "movie" } ?: eventLine(e), episodeName(e)).joinToString("   ")
    val words: @Composable (Modifier) -> Unit = { m ->
        Column(m) {
            if (item != null) app.aurora.tv.ui.components.TitleArt(item, maxWidth = 380.dp, height = 64.dp) else MarqueeText(e.title, 40.sp, color = G.onArt, maxLines = 2)
            Gap(h = 8.dp)
            T(said, Type.headline, color = G.onArt, shadow = true)
            Gap(h = 2.dp)
            T(line, Type.meta, color = G.onArtDim, maxLines = 1)
            if (!open) item?.overview?.takeIf { it.isNotBlank() }?.let { Gap(h = 8.dp); T(it, Type.body, color = G.onArtDim, maxLines = 2) }
        }
    }
    val spoken = listOfNotNull(e.title, said, line).joinToString(", ")
    if (open) Column(Modifier.padding(start = G.contentX).height(212.dp), verticalArrangement = Arrangement.Bottom) {
        words(Modifier.width(520.dp))
        Gap(h = 16.dp)
        app.aurora.tv.ui.components.PillButton("Open", Icons.info, onClick = onClick, modifier = spot.onPreviewKeyEvent { k ->
            if (k.key != androidx.compose.ui.input.key.Key.Menu) false else { if (k.type == androidx.compose.ui.input.key.KeyEventType.KeyDown) onMenu(); true }
        }, label = spoken, lead = true)
        Gap(h = 16.dp)
    }
    else Focusable(onClick, spot.padding(start = G.contentX, end = G.safeX).fillMaxWidth().height(256.dp), onLongClick = onMenu, shape = RoundedCornerShape(G.rPanel), scale = 1.01f, aura = item?.backdropUrl, label = spoken) { _ ->
        Box(Modifier.fillMaxSize().background(G.artShade))
        Art(item?.backdropUrl ?: e.posterUrl, Modifier.fillMaxSize(), placeholder = Color.Transparent)
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.horizontalGradient(0f to G.artShade.copy(alpha = 0.92f), 0.42f to G.artShade.copy(alpha = 0.62f), 0.78f to Color.Transparent)))
        words(Modifier.align(Alignment.BottomStart).padding(24.dp).width(480.dp))
        if (e.watched) Icon(Icons.check, 20.dp, G.onArt, Modifier.align(Alignment.TopEnd).padding(16.dp))
    }
}

/** A date to come in one small whole piece: its poster, the day, the title and the time. */
@Composable
private fun EventSlip(e: CalendarEvent, day: String?, spot: Modifier, onMenu: () -> Unit, onClick: () -> Unit) {
    val line = eventLine(e)
    Focusable(onClick, spot.size(if (app.aurora.tv.ui.theme.TextSize.now == app.aurora.tv.ui.theme.TextSize.Normal) 256.dp else 304.dp, 92.dp), onLongClick = onMenu, aura = e.posterUrl, label = listOfNotNull(e.title, day, episodeName(e), line, eventFlag(e), if (e.watched) "Watched" else null).joinToString(", ")) { _ ->
        Row(Modifier.fillMaxSize().background(G.artShade.copy(alpha = 0.72f)), verticalAlignment = Alignment.CenterVertically) {
            Art(e.posterUrl, Modifier.size(62.dp, 92.dp))
            Column(Modifier.padding(horizontal = 12.dp)) {
                if (day != null) T(day, Type.caption, color = G.onArtDim, maxLines = 1)
                T(e.title, Type.label, color = G.onArt, maxLines = 1)
                T(line, Type.caption, color = G.onArtDim, maxLines = 1)
            }
        }
    }
}

@Composable
private fun EventCard(e: CalendarEvent, day: String?, spot: Modifier, onMenu: () -> Unit, onClick: () -> Unit) {
    val line = eventLine(e)
    val flag = eventFlag(e)
    val name = episodeName(e)
    val spoken = listOfNotNull(e.title, day, name, line, flag, if (e.watched) "Watched" else null).joinToString(", ")
    Column(Modifier.width(150.dp)) {
        if (day != null) { T(day, Type.meta, color = G.inkDim, maxLines = 1); Gap(h = 12.dp) }  // clear of the poster at its largest
        Focusable(onClick, spot.size(144.dp, 216.dp), onLongClick = onMenu, label = spoken) { _ ->
            Art(e.posterUrl, Modifier.size(144.dp, 216.dp))
            flag?.let {
                T(it, Type.caption, color = G.onArt, maxLines = 1,
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp).background(G.artShade.copy(alpha = 0.85f), CircleShape).padding(horizontal = 8.dp, vertical = 2.dp))
            }
            if (e.watched) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(24.dp).background(G.artShade.copy(alpha = 0.8f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.check, 14.dp, G.onArt)
            }
        }
        Gap(h = 8.dp)
        T(e.title, Type.label, color = G.ink, maxLines = app.aurora.tv.ui.theme.TextSize.shortLines)
        T(line, Type.meta, color = G.inkDim, maxLines = 1)
        // Under its own date a card is a line taller already: the episode's name waits on its page.
        if (day == null) name?.let { T(it, Type.meta, color = G.muted, maxLines = 1) }
    }
}
