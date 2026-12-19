package app.aurora.tv.ui.screens

import kotlinx.datetime.toKotlinLocalDate

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.lounge.Advent
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icons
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
 * The doors on the profile's page, in order. Switch profile comes first, so OK twice from the
 * rail still changes who is watching. Notifications show only where the server sends them.
 */
fun youDoors(unread: Int, notifications: Boolean, coming: String?, festive: Boolean, adventLine: String?): List<YouDoor> = buildList {
    add(YouDoor("profile", "Switch profile", "Change who is watching.", Icons.person, 0xFF27AE60, Route.Profiles))
    if (notifications) add(YouDoor("inbox", "Notifications", when (unread) { 0 -> "Nothing new."; 1 -> "1 unread."; else -> "$unread unread." }, Icons.bell, 0xFFF2994A, Route.Inbox))
    add(YouDoor("coming", "Coming Up", coming?.let { "Next: $it." } ?: "New episodes and releases over the next 30 days.", Icons.calendar, 0xFF2D9CDB, Route.Coming))
    add(YouDoor("lounge", "The Lounge", adventLine ?: "Sagas, channels, Movie Night, a quiz, your year and badges.", if (festive) Icons.gift else Icons.ticket, if (festive) 0xFFC62828 else 0xFF9B51E0, Route.Lounge))
}

/**
 * The profile's own page, opened from the top of the side rail: who is watching, what is new
 * for them, what is on the way, and the Lounge. These four stood in the rail as items of
 * their own; here each says where the profile stands before it is opened.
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
    val festive = festive(graph)
    val adventLine = if (festive) {
        val day = Advent.openUpTo(today.toKotlinLocalDate())
        if (day !in Advent.opened(graph.settings.adventOpened, today.year)) "Advent: door $day is ready to open." else null
    } else null
    val doors = youDoors(graph.unread, graph.features.notifications, days?.let { nextUpLine(it, today) }, festive, adventLine)
    if (YouMemo.profile != p?.id) { YouMemo.profile = p?.id; YouMemo.last = null }
    val back = remember { FocusRequester() }
    val start = remember { YouMemo.last?.takeIf { k -> doors.any { it.key == k } } ?: doors.first().key }
    // Four doors and a greeting: set a little above the middle, as the profile picker is, not pinned to the top of an empty page.
    Column(Modifier.fillMaxSize().padding(start = G.contentX, end = G.safeX, top = G.safeTop + 2.dp)) {
        androidx.compose.foundation.layout.Spacer(Modifier.weight(0.55f))
        MarqueeText(listOfNotNull(Today.greeting(), p?.name).joinToString(", "), 50.sp)
        T("Your notifications, your calendar and the Lounge.", Type.body)
        Gap(h = 18.dp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            doors.forEach { d ->
                LoungeTile(d.name, d.line, d.icon, Color(d.tint), null, Modifier.weight(1f), if (d.key == start) back else null, tall = true, onFocus = { YouMemo.last = d.key }) { YouMemo.last = d.key; nav.go(d.route) }
            }
        }
        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
    }
    LaunchedEffect(Unit) { back.focusSoon() }
}
