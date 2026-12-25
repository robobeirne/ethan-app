package app.aurora.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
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
import app.aurora.tv.ui.components.EmptyNote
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

/** The line under a calendar poster: the episode and its time, or which home release a film gets. */
fun eventLine(e: CalendarEvent): String {
    val ep = if (e.seasonNumber != null && e.episodeNumber != null) "S${e.seasonNumber}:E${e.episodeNumber}" else null
    val time = e.airAt?.let { at -> runCatching { java.time.OffsetDateTime.parse(at).atZoneSameInstant(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm")) }.getOrNull() }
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
    var filter by remember { mutableStateOf(if (films) "all" else "following") }
    val zone = remember { ZoneId.systemDefault().id }
    val today = remember { LocalDate.now() }
    val loader = rememberLoader(listOf(graph.store.profile?.id, graph.demo, filter)) {
        graph.catalog.calendar(today.toString(), today.plusDays(30).toString(), filter, zone)
            .map { d -> if (kind == null) d else d.copy(items = d.items.filter { app.aurora.silo.discover.LibraryTabs.eventFits(kind, it.seriesId) }) }
    }
    Column(Modifier.fillMaxSize().padding(top = if (heading) G.safeTop + 8.dp else 0.dp)) {
        if (heading) {
            T("Coming Up", Type.page, Modifier.padding(start = G.contentX))
            Gap(h = 4.dp)
            T("New episodes and home releases over the next 30 days.", Type.meta, Modifier.padding(start = G.contentX))
            Gap(h = 12.dp)
        }
        Row(Modifier.padding(start = G.contentX).focusGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val choices = if (films) listOf("watchlist" to "My List", "all" to "Everything")
                else listOf("following" to "Shows you watch", "watchlist" to "My List", "all" to "Everything")
            choices.forEach { (k, label) -> Chip(label, selected = filter == k) { filter = k } }
        }
        Gap(h = 12.dp)
        when (val l = loader.load) {
            Load.Loading -> Centered { Spinner(36.dp) }
            is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
            is Load.Ready -> if (l.value.all { it.items.isEmpty() }) {
                Centered {
                    EmptyNote("Nothing coming up", when (filter) {
                        "following" -> "New episodes of shows you're part way through show here. Try Everything for the whole library."
                        "watchlist" -> "Add a series or an upcoming film to My List to see its dates here."
                        else -> "Silo has no air dates or release dates in the next 30 days."
                    })
                }
            } else DayRows(l.value, today) { e -> nav.go(Route.Details(e.target)) }
        }
    }
}

@Composable
private fun DayRows(days: List<CalendarDay>, today: LocalDate, onOpen: (CalendarEvent) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(bottom = 60.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        days.filter { it.items.isNotEmpty() }.forEach { day ->
            item(key = day.date) {
                Column {
                    T(dayHeading(day.date, today), Type.title, Modifier.padding(start = G.contentX))
                    Gap(h = 8.dp)
                    LazyRow(contentPadding = PaddingValues(horizontal = G.contentX), horizontalArrangement = Arrangement.spacedBy(G.cardGap + 4.dp)) {
                        items(day.items, key = { it.contentId + it.localAirDate }) { e -> EventCard(e) { onOpen(e) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun EventCard(e: CalendarEvent, onClick: () -> Unit) {
    val line = eventLine(e)
    val flag = eventFlag(e)
    val spoken = listOfNotNull(e.title, e.episodeTitle, line, flag, if (e.watched) "Watched" else null).joinToString(", ")
    Column(Modifier.width(150.dp)) {
        Focusable(onClick, Modifier.size(150.dp, 225.dp), label = spoken) { _ ->
            Box {
                Art(e.posterUrl, Modifier.size(150.dp, 225.dp))
                flag?.let {
                    T(it, Type.caption, color = Color.Black, maxLines = 1,
                        modifier = Modifier.align(Alignment.TopStart).padding(8.dp).background(Color(0xFFFFC83D), CircleShape).padding(horizontal = 4.dp, vertical = 1.dp))
                }
                if (e.watched) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(22.dp).background(Color(0xCC000000), RoundedCornerShape(G.rCard)), contentAlignment = Alignment.Center) {
                    Icon(Icons.check, 14.dp, G.ink)
                }
            }
        }
        Gap(h = 8.dp)
        T(e.title, Type.label, color = G.ink, maxLines = 1)
        T(line, Type.caption, color = G.inkDim, maxLines = 1)
        e.episodeTitle?.let { T(it, Type.caption, color = G.muted, maxLines = 1) }
    }
}
