package app.aurora.tv.ui.screens

import kotlinx.datetime.toKotlinLocalDate

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.Profile
import app.aurora.silo.lounge.Advent
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.RowHeading
import app.aurora.tv.ui.components.TitleCard
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.components.value
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Today
import app.aurora.tv.ui.theme.Type
import java.time.ZoneId

/** One door on the profile's page: a name, where the profile stands, and where it leads. */
class YouDoor(val key: String, val name: String, val line: String, val icon: ImageVector, val tint: Long, val route: Route)

/** The door the profile last went through, so Back lands on it. A new profile starts on the first. */
object YouMemo {
    var last: String? = null
    var profile: String? = null
}

/**
 * The doors on the profile's page, in order, under the household's faces. Notifications show only
 * where the server sends them.
 */
fun youDoors(unread: Int, notifications: Boolean, coming: String?, festive: Boolean, adventLine: String?): List<YouDoor> = buildList {
    if (notifications) add(YouDoor("inbox", "Notifications", when (unread) { 0 -> "Nothing new."; 1 -> "1 unread."; else -> "$unread unread." }, Icons.bell, 0xFFF2994A, Route.Inbox))
    add(YouDoor("coming", "Coming Up", coming?.let { "Next: $it." } ?: "New episodes and releases over the next 30 days.", Icons.calendar, 0xFF2D9CDB, Route.Coming))
    add(YouDoor("lounge", "The Lounge", adventLine ?: "Sagas, channels, Movie Night, a quiz, your year and badges.", if (festive) Icons.gift else Icons.ticket, if (festive) 0xFFC62828 else 0xFF9B51E0, Route.Lounge))
}

/**
 * The profile's own page, opened from the top of the side rail: the household's faces, what is new,
 * what is on the way, and the Lounge. One press on a face changes who is watching.
 */
@Composable
fun YouTab() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val p = graph.store.profile
    val today = Today.date
    val zone = remember { ZoneId.systemDefault().id }
    val days = rememberLoader("you-coming" to (p?.id to graph.demo)) {
        graph.catalog.calendar(today.toString(), today.plusDays(30).toString(), "following", zone)
    }.load.value
    val household = rememberLoader("you-faces" to graph.demo) { graph.catalog.profiles() }.load.value
    val seen = rememberLoader("you-seen" to (p?.id to graph.demo)) { graph.catalog.watchHistory(limit = 12).items }.load.value.orEmpty()
    var pinFor by remember { mutableStateOf<Profile?>(null) }
    val festive = festive(graph)
    val adventLine = if (festive) {
        val day = Advent.openUpTo(today.toKotlinLocalDate())
        if (day !in Advent.opened(graph.settings.adventOpened, today.year)) "Advent: door $day is ready to open." else null
    } else null
    val doors = youDoors(graph.unread, graph.features.notifications, days?.let { nextUpLine(it, today) }, festive, adventLine)
    if (YouMemo.profile != p?.id) { YouMemo.profile = p?.id; YouMemo.last = null }
    val back = remember { FocusRequester() }
    val start = remember { YouMemo.last }
    // Until the household has answered, this profile's own face stands alone.
    val faces = household?.takeIf { it.isNotEmpty() } ?: listOfNotNull(p)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = G.safeTop + 8.dp, bottom = 48.dp)) {
        item(key = "faces") {
            Column {
                MarqueeText(listOfNotNull(Today.greeting(), p?.name).joinToString(", "), 40.sp, Modifier.padding(start = G.contentX))
                Gap(h = 16.dp)
                LazyRow(contentPadding = PaddingValues(start = G.contentX, end = G.safeX, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    items(faces.size, key = { faces[it].id }) { i ->
                        val who = faces[i]
                        val here = who.id == p?.id
                        ProfileTile(who, avatarColors[i % avatarColors.size], if (here && start == null) back else null, size = 80.dp, note = "Watching now".takeIf { here }, onFocus = { YouMemo.last = null }) {
                            when { here -> nav.go(Route.Profiles); who.hasPin -> pinFor = who; else -> become(graph, nav, who) }
                        }
                    }
                }
                Gap(h = 16.dp)
            }
        }
        item(key = "doors") {
            Row(Modifier.fillMaxWidth().padding(start = G.contentX, end = G.safeX), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                doors.forEach { d ->
                    LoungeTile(d.name, d.line, d.icon, Color(d.tint), null, Modifier.weight(1f), if (d.key == start) back else null, onFocus = { YouMemo.last = d.key }) { YouMemo.last = d.key; nav.go(d.route) }
                }
            }
        }
        if (seen.isNotEmpty()) item(key = "seen") {
            Column {
                Gap(h = 24.dp)
                RowHeading("Watched lately")
                LazyRow(contentPadding = PaddingValues(start = G.contentX, end = G.safeX, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                    items(seen.size, key = { "${seen[it].id}|$it" }) { i ->
                        val item = seen[i]
                        val key = "seen|${item.id}"
                        TitleCard(item, onClick = { YouMemo.last = key; nav.go(Route.Details(item.detailTarget)) }, modifier = if (key == start) Modifier.focusRequester(back) else Modifier, onFocus = { if (it) YouMemo.last = key })
                    }
                }
            }
        }
    }
    pinFor?.let { who -> ProfilePin(who, onCancel = { pinFor = null }) { token -> pinFor = null; become(graph, nav, who, token) } }
    LaunchedEffect(faces.size) { if (start == null || YouMemo.last == start) back.focusSoon() }
}
