package app.aurora.tv.ui.screens

import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Tab
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import app.aurora.tv.ui.theme.G
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.EmptyPage
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.MenuAction
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.rememberLoader
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** "Today 21:15", "Yesterday", "Sat 6 Dec": when a play happened, in the TV's time zone. */
fun watchedWhen(iso: String, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): String {
    val t = runCatching { OffsetDateTime.parse(iso).atZoneSameInstant(zone) }.getOrNull() ?: return ""
    val d = t.toLocalDate()
    return when {
        d == today -> "Today " + t.format(DateTimeFormatter.ofPattern("HH:mm"))
        d == today.minusDays(1) -> "Yesterday"
        d.isAfter(today.minusDays(7)) -> d.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK))
        d.year == today.year -> d.format(DateTimeFormatter.ofPattern("d MMM", Locale.UK))
        else -> d.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK))
    }
}

/**
 * What this profile watched, newest first, with when. A series shows once, for its
 * latest episode. Remove from history takes a play out for good, so Next Up and
 * recommendations stop counting an accidental one.
 */
@Composable
fun WatchedGrid() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val loader = rememberLoader("history" to (graph.store.profile?.id to graph.demo)) { graph.catalog.watchHistory(limit = 60) }
    when (val l = loader.load) {
        Load.Loading -> RowsSkeleton()
        is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
        is Load.Ready -> if (l.value.items.isEmpty()) {
            EmptyPage("Nothing watched yet", "Titles you play show here, newest first.", Icons.clock, "Browse films", Modifier.padding(start = G.contentX, top = 48.dp), grab = false) { nav.home(Tab.Films) }
        } else {
            val paged = rememberPaged("history|${graph.store.profile?.id}", l.value) { c -> graph.catalog.watchHistory(cursor = c, limit = 60) }
            PosterGrid(null, paged.items, loader::retry, topPad = 0.dp, onNearEnd = paged::more,
                caption = { it.watch?.let { w -> watchedWhen(w.watchedAt) } },
                extraActions = { item, hide, unhide -> listOf(removeAction(item, hide, unhide, graph.catalog)) })
        }
    }
}

internal fun removeAction(item: Item, hide: () -> Unit, unhide: () -> Unit, catalog: app.aurora.silo.Catalog) =
    MenuAction(if (item.isSeries) "Remove series from history" else "Remove from history", Icons.close) {
        hide()
        app.aurora.tv.ui.components.Undo.later("Removed from your history", back = unhide) { catalog.removeFromHistory(item.id) }
    }

/**
 * Titles this profile marked Not interested, newest first. They stay out of recommendations
 * and discovery rows; Show in recommendations again lets one back.
 */
@Composable
fun HiddenGrid() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val loader = rememberLoader("hidden" to (graph.store.profile?.id to graph.demo)) { graph.catalog.notInterestedTitles(limit = 60) }
    when (val l = loader.load) {
        Load.Loading -> RowsSkeleton()
        is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
        is Load.Ready -> if (l.value.items.isEmpty()) {
            EmptyPage("Nothing hidden", "On a title’s page press More, then Not interested. It leaves your recommendations and shows here, to bring back.", Icons.eyeOff, "Browse films", Modifier.padding(start = G.contentX, top = 48.dp)) { nav.home(Tab.Films) }
        } else {
            val paged = rememberPaged("hidden|${graph.store.profile?.id}", l.value) { c -> graph.catalog.notInterestedTitles(cursor = c, limit = 60) }
            PosterGrid(null, paged.items, loader::retry, topPad = 0.dp, onNearEnd = paged::more,
                extraActions = { item, hide, unhide ->
                    listOf(MenuAction("Show in recommendations again", Icons.eyeOff) {
                        hide()
                        scope.launch {
                            runCatching { graph.catalog.setNotInterested(item.id, false); graph.forgetDiscovery() }
                                .onSuccess { Toast.show("Back in your recommendations") }
                                .onFailure { unhide(); Toast.show("Couldn’t reach your server. ${item.title} stays hidden.") }
                        }
                    })
                })
        }
    }
}
