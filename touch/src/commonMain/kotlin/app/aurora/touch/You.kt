package app.aurora.touch

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Weekend
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.CalendarDay
import app.aurora.silo.CalendarEvent
import app.aurora.silo.Item
import app.aurora.silo.NotificationItem
import app.aurora.silo.today
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.design.tap
import app.aurora.touch.library.dayHeading
import app.aurora.touch.library.eventFlag
import app.aurora.touch.library.eventLine
import app.aurora.touch.library.greeting
import app.aurora.touch.library.nextUpLine
import app.aurora.touch.library.notificationText
import app.aurora.touch.library.watchedWhen
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.plus

/** The unread count the You page and its tab show. Read again after a notification is opened. */
object Inbox {
    var unread by mutableStateOf(0)
    suspend fun refresh(catalog: app.aurora.silo.Catalog) {
        unread = runCatching { catalog.unreadNotifications() }.getOrDefault(unread)
    }
}

/** One door on the You page, as on the TV's profile page: a name, where the profile stands, where it leads. */
class YouDoor(val key: String, val name: String, val line: String, val icon: ImageVector, val tint: Long, val go: () -> Unit)

/** This device's zone id, for the calendar. */
private fun zoneId(): String = kotlinx.datetime.TimeZoneContext.System.currentTimeZone().id

/** The next 30 days of the calendar, as the TV asks. */
private suspend fun monthAhead(catalog: app.aurora.silo.Catalog, filter: String): List<CalendarDay> {
    val day = today()
    return catalog.calendar(day.toString(), day.plus(DatePeriod(days = 30)).toString(), filter, zoneId())
}

/**
 * The profile's page, as the TV's: a greeting, then doors to switch profile, the notifications,
 * Coming Up and the watch history, each saying where the profile stands. Below them the places
 * the phone's bar has no room for, then the account and the version.
 */
@Composable
fun YouScreen(width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val profile = env.store.profile
    val notes by produceState(false, env.demo, profile?.id) { value = runCatching { env.catalog.notificationsOn() }.getOrDefault(false) }
    LaunchedEffect(env.demo, profile?.id, notes) { if (notes) Inbox.refresh(env.catalog) }
    val coming = rememberLoad(env.demo, profile?.id, memo = "you-coming:${env.demo}:${profile?.id}") {
        runCatching { monthAhead(env.catalog, "following") }.getOrDefault(emptyList())
    }
    val next = (coming.state as? Load.Done)?.value?.let { nextUpLine(it) }
    val doors = buildList {
        add(YouDoor("profile", "Switch profile", "Change who is watching.", Icons.Filled.Person, 0xFF27AE60) {
            env.store.profile = null; env.store.profileToken = null; nav.reset(Gate.Profiles)
        })
        if (notes) add(YouDoor("inbox", "Notifications", when (Inbox.unread) { 0 -> "Nothing new."; 1 -> "1 unread."; else -> "${Inbox.unread} unread." }, Icons.Filled.Notifications, 0xFFF2994A) { nav.open(Page.Notifications) })
        add(YouDoor("coming", "Coming Up", next?.let { "Next: $it." } ?: "New episodes and releases over the next 30 days.", Icons.Filled.CalendarMonth, 0xFF2D9CDB) { nav.open(Page.ComingUp) })
        add(YouDoor("history", "History", "What you watched, and titles you hid.", Icons.Filled.History, 0xFF9B51E0) { nav.open(Page.History) })
    }
    val wide = width >= 600
    // A door's name sits on one line in display type: each tile needs about 170dp, more at large text.
    val across = (width / (170 * LocalDensity.current.fontScale.coerceAtLeast(1f))).toInt().coerceIn(1, 4)
    SkyBox { Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = G.gutter, vertical = 12.dp),
    ) {
        T(listOfNotNull(greeting(), profile?.name).joinToString(", "), Type.page, maxLines = 2)
        Gap(h = 4.dp)
        T("Your notifications, your calendar and your history.", Type.body)
        Gap(h = 16.dp)
        // Four doors in a row on a tablet, as the TV sets them; two by two on a phone; fewer when the names would not fit.
        doors.chunked(across).forEach { line ->
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                line.forEach { d -> DoorTile(d, Modifier.weight(1f), if (wide) 168 else 148) }
                repeat(across - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Gap(h = 10.dp)
        // The phone's bar holds five places: the rest open from here, all in view.
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton("The Lounge", Icons.Filled.Weekend, onClick = { nav.pages.clear(); nav.tab = Tab.Lounge })
            if (rememberOffline()?.shown == true) PillButton("Downloads", Icons.Filled.FileDownload, onClick = { nav.pages.clear(); nav.tab = Tab.Downloads })
            PillButton("My List", Icons.Filled.Bookmark, onClick = { nav.pages.clear(); nav.tab = Tab.MyList })
            PillButton("International", Icons.Filled.Public, onClick = { nav.pages.clear(); nav.tab = Tab.World })
            PillButton("Kids", Icons.Filled.ChildCare, onClick = { nav.pages.clear(); nav.tab = Tab.Kids })
            PillButton("Settings", Icons.Filled.Settings, onClick = { nav.open(Page.Settings()) })
        }
        Gap(h = 24.dp)
        Column(Modifier.widthIn(max = 560.dp)) {
            T(profile?.name ?: "No profile", Type.title)
            T(
                if (env.demo) "Demo library" else listOfNotNull(env.store.account?.username?.takeIf { it.isNotBlank() }, env.store.server?.substringAfter("://")).joinToString(" on "),
                Type.meta,
            )
            Gap(h = 12.dp)
            PillButton(if (env.demo) "Leave the demo" else "Sign out", onClick = rememberSignOut())
            Gap(h = 24.dp)
            Box(Modifier.fillMaxWidth().height(1.dp).background(G.line))
            Gap(h = 12.dp)
            T("${env.brandName} ${env.version}", Type.meta)
            T("${env.brandName} is an independent app for Silo servers. It is not made by the Silo project.", Type.caption, Modifier.padding(top = 4.dp))
            Gap(h = 24.dp)
        }
    } }
}

/** A door as the TV's Lounge tiles draw them: a wash of its colour, a large faint icon, the name and a line. */
@Composable
private fun DoorTile(d: YouDoor, modifier: Modifier, height: Int) {
    val tint = Color(d.tint)
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier.heightIn(min = height.dp).clip(shape)
            .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.6f).compositeOver(G.surface), tint.copy(alpha = 0.12f).compositeOver(G.surface))))
            .tap("${d.name}. ${d.line}", null, d.go),
    ) {
        Icon(d.icon, null, Modifier.align(Alignment.TopEnd).offset(x = 12.dp, y = (-10).dp).size(76.dp), tint = Color.White.copy(alpha = 0.1f))
        Column(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = 10.dp)) {
            Icon(d.icon, null, Modifier.size(18.dp), tint = Color.White)
            Gap(h = 4.dp)
            T(d.name, Type.marquee, size = 22.sp, maxLines = 1, shadow = true)
            T(d.line, Type.caption, color = G.ink, maxLines = 2, shadow = true)
        }
    }
}

/**
 * Coming Up: the next month of new episodes for shows this profile follows, and films that
 * reach digital or disc release, a row per day.
 */
@Composable
fun ComingUpScreen(width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    var filter by remember { mutableStateOf("following") }
    val load = rememberLoad(env.demo, env.store.profile?.id, filter) { monthAhead(env.catalog, filter) }
    val card = if (width >= 600) 150 else 116
    SkyBox { Column(Modifier.fillMaxSize()) {
        BackBar("Coming Up")
        T("New episodes and home releases over the next 30 days.", Type.meta, Modifier.padding(horizontal = G.gutter))
        Gap(h = 10.dp)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("following" to "Shows you watch", "watchlist" to "My List", "all" to "Everything").forEach { (k, label) ->
                Chip(label, selected = filter == k) { filter = k }
            }
        }
        Gap(h = 12.dp)
        when (val s = load.state) {
            Load.Waiting -> Waiting()
            is Load.Failed -> Problem(s.message, onRetry = load::retry)
            is Load.Done -> if (s.value.all { it.items.isEmpty() }) EmptyNote("Nothing coming up", when (filter) {
                "following" -> "New episodes of shows you're part way through show here. Try Everything for the whole library."
                "watchlist" -> "Add a series or an upcoming film to My List to see its dates here."
                else -> "Silo has no air dates or release dates in the next 30 days."
            }) else LazyColumn(contentPadding = PaddingValues(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                s.value.filter { it.items.isNotEmpty() }.forEach { day ->
                    item(key = day.date) {
                        Column {
                            T(dayHeading(day.date), Type.title, Modifier.padding(start = G.gutter))
                            Gap(h = 8.dp)
                            LazyRow(contentPadding = PaddingValues(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                                items(day.items, key = { it.contentId + it.localAirDate }) { e -> EventCard(e, card) { nav.open(Page.Title(e.target, e.title)) } }
                            }
                        }
                    }
                }
            }
        }
    } }
}

@Composable
private fun EventCard(e: CalendarEvent, width: Int, onTap: () -> Unit) {
    val env = LocalEnv.current
    val line = eventLine(e)
    val flag = eventFlag(e)
    val spoken = listOfNotNull(e.title, e.episodeTitle, line, flag, if (e.watched) "Watched" else null).joinToString(", ")
    Column(Modifier.width(width.dp)) {
        Box(Modifier.size(width.dp, (width * 1.5f).dp).clip(RoundedCornerShape(G.cardRadius)).tap(spoken, null, onTap)) {
            Art(env.catalog.imageUrl(e.posterUrl), e.title, Modifier.fillMaxSize())
            flag?.let {
                T(it.uppercase(), Type.caption, color = Color.Black, maxLines = 1,
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp).background(Color(0xFFFFC83D), RoundedCornerShape(3.dp)).padding(horizontal = 5.dp, vertical = 1.dp))
            }
            if (e.watched) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp).background(Color(0xCC000000), CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Check, null, Modifier.size(14.dp), tint = G.ink)
            }
        }
        Gap(h = 6.dp)
        T(e.title, Type.label, color = G.ink, maxLines = 1)
        T(line, Type.caption, color = G.inkDim, maxLines = 1)
        e.episodeTitle?.let { T(it, Type.caption, maxLines = 1) }
    }
}

/**
 * Silo's inbox for this profile: new episodes of shows in Next Up, requests ready, replies to
 * reports. A tap opens the title and marks it read; a series' new-episode alerts can be stopped.
 */
@Composable
fun NotificationsScreen() {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    val load = rememberLoad(env.demo, env.store.profile?.id, tick) { env.catalog.notifications() }
    val canMute by produceState(false, env.demo) { value = runCatching { env.catalog.canMuteSeries() }.getOrDefault(false) }
    var muted by remember { mutableStateOf(setOf<String>()) }
    SkyBox { Column(Modifier.fillMaxSize()) {
        BackBar("Notifications")
        if (Inbox.unread > 0) T("${Inbox.unread} unread", Type.meta, Modifier.padding(horizontal = G.gutter))
        when (val s = load.state) {
            Load.Waiting -> Waiting()
            is Load.Failed -> Problem(s.message, onRetry = load::retry)
            is Load.Done -> if (s.value.items.isEmpty()) {
                EmptyNote("No notifications", "New episodes of shows you're watching and requests that are ready show here.")
            } else {
                val page = s.value
                if (page.items.any { it.unread }) Row(Modifier.padding(horizontal = G.gutter, vertical = 8.dp)) {
                    Chip("Mark all as read") {
                        scope.launch {
                            runCatching { env.catalog.markAllNotificationsRead(page.readCutoff) }
                                .onSuccess { Inbox.refresh(env.catalog); tick++ }
                                .onFailure { Notice.show(NO_REACH) }
                        }
                    }
                }
                LazyColumn(contentPadding = PaddingValues(start = G.gutter, end = G.gutter, top = 4.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(page.items, key = { it.id }) { n ->
                        val sid = n.seriesId?.takeIf { canMute && n.type == "episode.available" }
                        NotificationRow(n, mute = sid?.let { id -> (id in muted) to {
                            val on = id !in muted
                            muted = if (on) muted + id else muted - id
                            scope.launch {
                                runCatching { env.catalog.muteSeries(id, on) }
                                    .onSuccess { Notice.show(if (on) "No more new-episode alerts for ${n.seriesTitle ?: "this series"}" else "Alerts back on for ${n.seriesTitle ?: "this series"}") }
                                    .onFailure { muted = if (on) muted - id else muted + id; Notice.show(NO_REACH) }
                            }
                        } }) {
                            if (n.unread) scope.launch { runCatching { env.catalog.markNotificationRead(n.id) }; Inbox.refresh(env.catalog); tick++ }
                            n.seriesId?.let { nav.open(Page.Title(it, n.seriesTitle ?: "")) }
                        }
                    }
                }
            }
        }
    } }
}

@Composable
private fun NotificationRow(n: NotificationItem, mute: Pair<Boolean, () -> Unit>?, onTap: () -> Unit) {
    val env = LocalEnv.current
    val (head, sub) = notificationText(n)
    val whenSaid = watchedWhen(n.createdAt)
    val spoken = listOfNotNull(if (n.unread) "Unread" else null, head, sub, whenSaid).joinToString(", ")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0x0FFFFFFF))) {
        Row(Modifier.fillMaxWidth().tap(spoken, null, onTap).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(9.dp).background(if (n.unread) G.accent else Color.Transparent, CircleShape))
            Gap(w = 10.dp)
            Box(Modifier.size(44.dp, 66.dp).clip(RoundedCornerShape(4.dp))) { Art(env.catalog.imageUrl(n.posterUrl), n.seriesTitle ?: "", Modifier.fillMaxSize()) }
            Gap(w = 12.dp)
            Column(Modifier.weight(1f)) {
                T(head, Type.label, color = G.ink, maxLines = 2)
                sub?.let { T(it, Type.caption, color = G.inkDim, maxLines = 1) }
                T(whenSaid, Type.caption, maxLines = 1)
            }
        }
        mute?.let { (isMuted, toggle) ->
            Row(Modifier.padding(start = 31.dp, bottom = 10.dp)) {
                Box(
                    Modifier.heightIn(min = 32.dp).clip(RoundedCornerShape(16.dp)).background(Color(0x14F5F5F2))
                        .clickable(role = Role.Button, onClick = toggle)
                        .semantics { contentDescription = if (isMuted) "Turn alerts back on for ${n.seriesTitle}" else "Stop new-episode alerts for ${n.seriesTitle}" }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) { T(if (isMuted) "Alerts off" else "Stop alerts", Type.caption, color = G.inkDim, maxLines = 1) }
            }
        }
    }
}

/**
 * What this profile watched, newest first, with when, and the titles it marked Not interested.
 * A hold offers Remove from history, or Show in recommendations again.
 */
@Composable
fun HistoryScreen(width: Int) {
    var hidden by remember { mutableStateOf(false) }
    SkyBox { Column(Modifier.fillMaxSize()) {
        BackBar("History")
        Row(Modifier.padding(horizontal = G.gutter, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Watched", selected = !hidden) { hidden = false }
            Chip("Hidden", selected = hidden) { hidden = true }
        }
        if (hidden) HiddenGrid(width) else WatchedGrid(width)
    } }
}

@Composable
fun WatchedGrid(width: Int) {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    val pager = remember(env.demo, env.store.profile?.id) {
        Pager { cursor -> env.catalog.watchHistory(cursor, 60).let { p -> p.items to p.page?.nextCursor?.takeIf { p.page?.hasMore == true } } }
    }
    PagedGrid(pager, width, rememberLazyGridState(),
        caption = { it.watch?.let { w -> watchedWhen(w.watchedAt) } },
        empty = "Nothing watched yet" to "Titles you play show here, newest first.",
        actions = { item -> listOf((if (item.isSeries) "Remove series from history" else "Remove from history") to {
            pager.items.remove(item)
            scope.launch {
                runCatching { env.catalog.removeFromHistory(item.id) }
                    .onSuccess { Notice.show("Removed from your history") }
                    .onFailure { pager.items.add(0, item); Notice.show(NO_REACH) }
            }
        }) })
}

@Composable
fun HiddenGrid(width: Int) {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    val pager = remember(env.demo, env.store.profile?.id) {
        Pager { cursor -> env.catalog.notInterestedTitles(cursor, 60).let { p -> p.items to p.page?.nextCursor?.takeIf { p.page?.hasMore == true } } }
    }
    PagedGrid(pager, width, rememberLazyGridState(),
        empty = "Nothing hidden" to "Press Not interested on a title page and it leaves your recommendations. It shows here, to bring back.",
        actions = { item -> listOf("Show in recommendations again" to {
            pager.items.remove(item)
            scope.launch {
                runCatching { env.catalog.setNotInterested(item.id, false); app.aurora.touch.library.Books.forget() }
                    .onSuccess { Notice.show("Back in your recommendations") }
                    .onFailure { pager.items.add(0, item); Notice.show(NO_REACH) }
            }
        }) })
}
