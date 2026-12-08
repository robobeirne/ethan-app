package app.ethan.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.ethan.silo.NotificationItem
import app.ethan.silo.PlayRequest
import app.ethan.tv.LocalGraph
import app.ethan.tv.ui.components.Art
import app.ethan.tv.ui.components.Centered
import app.ethan.tv.ui.components.EmptyNote
import app.ethan.tv.ui.components.ErrorPanel
import app.ethan.tv.ui.components.Focusable
import app.ethan.tv.ui.components.Gap
import app.ethan.tv.ui.components.Load
import app.ethan.tv.ui.components.Spinner
import app.ethan.tv.ui.components.Toast
import app.ethan.tv.ui.components.focusSoon
import app.ethan.tv.ui.components.rememberLoader
import app.ethan.tv.ui.nav.LocalNav
import app.ethan.tv.ui.nav.Route
import app.ethan.tv.ui.theme.G
import app.ethan.tv.ui.theme.T
import app.ethan.tv.ui.theme.Type
import kotlinx.coroutines.launch

/** The headline and the second line for one notification, in plain words. */
fun notificationText(n: NotificationItem): Pair<String, String?> {
    val title = n.seriesTitle ?: "A title"
    val ep = listOfNotNull(
        if (n.seasonNumber != null && n.episodeNumber != null) "S${n.seasonNumber}:E${n.episodeNumber}" else null,
        n.episodeTitle,
    ).joinToString("  ").ifEmpty { null }
    return when (n.type) {
        "episode.available" -> "New episode of $title" to ep
        "request.fulfilled", "watchlist.available" -> "$title is ready to watch" to null
        "request.approved" -> "Your request for $title was approved" to "Silo is fetching it."
        "request.declined" -> "Your request for $title was declined" to null
        "request.submitted" -> "$title was requested" to null
        "issue.reply" -> "Reply to your report about $title" to null
        "issue.resolved" -> "Your report about $title was fixed" to null
        "issue.dismissed" -> "Your report about $title was closed" to null
        else -> title to ep
    }
}

/**
 * Silo's inbox for this profile: new episodes of shows in Next Up, requests ready,
 * replies to reports. OK opens the episode or the title and marks it read.
 */
@Composable
fun InboxTab() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    val loader = rememberLoader(Triple(graph.store.profile?.id, graph.demo, tick)) { graph.catalog.notifications() }
    val first = remember { FocusRequester() }
    Column(Modifier.fillMaxSize().padding(top = G.safeTop + 6.dp)) {
        Row(Modifier.padding(start = G.contentX, bottom = 10.dp, end = G.safeX), verticalAlignment = Alignment.Bottom) {
            T("Notifications", Type.headline)
            if (graph.unread > 0) { Gap(w = 12.dp); T("${graph.unread} unread", Type.meta, Modifier.padding(bottom = 4.dp)) }
        }
        when (val l = loader.load) {
            Load.Loading -> Centered { Spinner(36.dp) }
            is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
            is Load.Ready -> if (l.value.items.isEmpty()) {
                Centered { EmptyNote("No notifications", "New episodes of shows you're watching and requests that are ready show here.") }
            } else {
                val page = l.value
                Row(Modifier.padding(start = G.contentX, bottom = 8.dp).focusGroup()) {
                    if (page.items.any { it.unread }) Chip("Mark all as read") {
                        scope.launch {
                            runCatching { graph.catalog.markAllNotificationsRead(page.readCutoff) }
                                .onSuccess { graph.refreshUnread(); tick++ }
                                .onFailure { Toast.show("Couldn't reach Silo. Try again.") }
                        }
                    }
                }
                LazyColumn(contentPadding = PaddingValues(start = G.contentX, end = G.safeX, bottom = 60.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(page.items, key = { _, n -> n.id }) { i, n ->
                        NotificationRow(n, if (i == 0) first else null) {
                            if (n.unread) scope.launch { runCatching { graph.catalog.markNotificationRead(n.id) }; graph.refreshUnread() }
                            when {
                                n.episodeId != null && n.type == "episode.available" -> nav.go(Route.Player(PlayRequest(n.episodeId!!)))
                                n.seriesId != null -> nav.go(Route.Details(n.seriesId!!))
                            }
                        }
                    }
                }
                LaunchedEffect(Unit) { if (page.items.none { it.unread }) return@LaunchedEffect; first.focusSoon() }
            }
        }
    }
}

@Composable
private fun NotificationRow(n: NotificationItem, fr: FocusRequester?, onClick: () -> Unit) {
    val (head, sub) = notificationText(n)
    val spoken = listOfNotNull(if (n.unread) "Unread" else null, head, sub, watchedWhen(n.createdAt)).joinToString(", ")
    Focusable(onClick, Modifier.width(900.dp).then(if (fr != null) Modifier.focusRequester(fr) else Modifier), shape = RoundedCornerShape(10.dp), scale = 1.02f, label = spoken) { f ->
        Row(Modifier.fillMaxWidth().background(if (f) Color(0x26FFFFFF) else Color(0x0FFFFFFF)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(if (n.unread) G.accent else Color.Transparent, CircleShape))
            Gap(w = 12.dp)
            Art(n.posterUrl, Modifier.size(48.dp, 72.dp))
            Gap(w = 16.dp)
            Column(Modifier.weight(1f)) {
                T(head, Type.label, color = G.ink, maxLines = 1)
                sub?.let { T(it, Type.caption, color = G.inkDim, maxLines = 1) }
            }
            T(watchedWhen(n.createdAt), Type.caption, color = G.muted)
        }
    }
}
