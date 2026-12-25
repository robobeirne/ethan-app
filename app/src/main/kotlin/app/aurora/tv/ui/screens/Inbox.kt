package app.aurora.tv.ui.screens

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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.aurora.silo.NotificationItem
import app.aurora.silo.PlayRequest
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.EmptyPage
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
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
    val spot = app.aurora.tv.ui.components.rememberSpot()
    val canMute by androidx.compose.runtime.produceState(false, graph.demo) { value = runCatching { graph.catalog.canMuteSeries() }.getOrDefault(false) }
    var muted by remember { mutableStateOf(setOf<String>()) }
    Column(Modifier.fillMaxSize().padding(top = G.safeTop + 8.dp)) {
        Row(Modifier.padding(start = G.contentX, bottom = 8.dp, end = G.safeX), verticalAlignment = Alignment.Bottom) {
            T("Notifications", Type.page)
            if (graph.unread > 0) { Gap(w = 12.dp); T("${graph.unread} unread", Type.meta, Modifier.padding(bottom = 4.dp)) }
        }
        when (val l = loader.load) {
            Load.Loading -> Centered { Spinner(36.dp) }
            is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
            is Load.Ready -> if (l.value.items.isEmpty()) {
                EmptyPage("No notifications", "New episodes of shows you’re watching and requests that are ready show here.", app.aurora.tv.ui.components.Icons.bell, "See what’s coming up", Modifier.padding(start = G.contentX, top = 48.dp)) { nav.go(Route.Coming) }
            } else {
                val page = l.value
                spot.open(page.items.map { it.id })
                Row(Modifier.padding(start = G.contentX, bottom = 16.dp).focusGroup()) {
                    if (page.items.any { it.unread }) Chip("Mark all as read") {
                        scope.launch {
                            runCatching { graph.catalog.markAllNotificationsRead(page.readCutoff) }
                                .onSuccess { graph.refreshUnread(); tick++ }
                                .onFailure { Toast.show("Couldn’t reach your server. Try again.") }
                        }
                    }
                }
                LazyColumn(contentPadding = PaddingValues(start = G.contentX, end = G.safeX, bottom = 60.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(page.items, key = { _, n -> n.id }) { _, n ->
                        val sid = n.seriesId?.takeIf { canMute && n.type == "episode.available" }
                        NotificationRow(n, spot.here(n.id), mute = sid?.let { id -> (id in muted) to {
                            val on = id !in muted
                            muted = if (on) muted + id else muted - id
                            scope.launch {
                                runCatching { graph.catalog.muteSeries(id, on) }
                                    .onSuccess { Toast.show(if (on) "No more new-episode alerts for ${n.seriesTitle ?: "this series"}" else "Alerts back on for ${n.seriesTitle ?: "this series"}") }
                                    .onFailure { muted = if (on) muted - id else muted + id; Toast.show("Couldn’t reach your server. Try again.") }
                            }
                        } }) {
                            if (n.unread) scope.launch { runCatching { graph.catalog.markNotificationRead(n.id) }; graph.refreshUnread() }
                            when {
                                n.type.startsWith("issue.") -> nav.go(Route.Reports)
                                n.episodeId != null && n.type == "episode.available" -> nav.go(Route.Player(PlayRequest(n.episodeId!!)))
                                n.seriesId != null -> nav.go(Route.Details(n.seriesId!!))
                                // Nowhere to go: the whole of what it says, which the line cuts.
                                else -> notificationText(n).let { (head, sub) -> app.aurora.tv.ui.components.Confirm.ask(head, sub ?: watchedWhen(n.createdAt), stay = "Close") }
                            }
                        }
                    }
                }
                // A line always holds focus: the first on opening, the one opened on the way back, and again when the chip above has done its work and gone.
                LaunchedEffect(page.items.any { it.unread }) { spot.focus.focusSoon() }
            }
        }
    }
}

@Composable
private fun NotificationRow(n: NotificationItem, spot: Modifier, mute: Pair<Boolean, () -> Unit>? = null, onClick: () -> Unit) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    // The page is 828 dp wide inside its margins. A row with a Stop alerts button gives up room for the whole label.
    NotificationCard(n, spot, if (mute == null) 828.dp else 700.dp, onClick)
    mute?.let { (isMuted, toggle) ->
        Focusable(toggle, shape = RoundedCornerShape(G.rPanel), scale = 1.04f, ring = false, label = if (isMuted) "Turn alerts back on for ${n.seriesTitle}" else "Stop new-episode alerts for ${n.seriesTitle}") { f ->
            Row(Modifier.background(app.aurora.tv.ui.components.turning(if (f) G.focus else G.fill(0.08f)).value).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                T(if (isMuted) "Alerts off" else "Stop alerts", Type.label, color = if (f) G.onFocus else G.inkDim, maxLines = 1)
            }
        }
    }
  }
}

/** What OK does on this line, said before it is pressed. */
internal fun notificationDoes(n: NotificationItem): String = when {
    n.type.startsWith("issue.") -> "OK opens your reports"
    n.episodeId != null && n.type == "episode.available" -> "OK plays it"
    n.seriesId != null -> "OK opens its page"
    else -> "OK shows all of it"
}

@Composable
private fun NotificationCard(n: NotificationItem, spot: Modifier, width: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val (head, sub) = notificationText(n)
    val spoken = listOfNotNull(if (n.unread) "Unread" else null, head, sub, watchedWhen(n.createdAt), notificationDoes(n)).joinToString(", ")
    Focusable(onClick, spot.width(width), shape = RoundedCornerShape(G.rCard), scale = 1.02f, label = spoken) { f ->
        Row(Modifier.fillMaxWidth().background(if (f) G.surfaceHi else G.surface).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(if (n.unread) G.accent else Color.Transparent, CircleShape))
            Gap(w = 12.dp)
            Art(n.posterUrl, Modifier.size(48.dp, 72.dp))
            Gap(w = 16.dp)
            Column(Modifier.weight(1f)) {
                T(head, Type.label, color = G.ink, maxLines = 1)
                sub?.let { T(it, Type.caption, color = G.inkDim, maxLines = 1) }
            }
            Gap(w = 16.dp)
            Column(horizontalAlignment = Alignment.End) {
                T(watchedWhen(n.createdAt), Type.caption, color = G.muted, maxLines = 1)
                // Its room is always kept, so nothing on the line moves as focus passes.
                T(notificationDoes(n), Type.caption, Modifier.graphicsLayer { alpha = if (f) 1f else 0f }.clearAndSetSemantics { }, color = G.inkDim, maxLines = 1)
            }
        }
    }
}
