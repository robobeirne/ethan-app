package app.aurora.touch

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.semantics.heading
import app.aurora.touch.design.left
import app.aurora.touch.design.melts
import app.aurora.touch.design.Headed
import app.aurora.touch.design.ChipRow
import app.aurora.touch.design.SectionTab
import app.aurora.touch.design.Lifted
import app.aurora.touch.design.lifts
import app.aurora.touch.design.Icons
import app.aurora.touch.design.Chip
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.layout.layout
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
    private var told by mutableStateOf(0)
    /** All of it was marked as read, and Undo may still take that back: the server has not heard yet. */
    var hushed by mutableStateOf(false)
        private set
    val unread: Int get() = if (hushed) 0 else told
    suspend fun refresh(catalog: app.aurora.silo.Catalog) {
        told = runCatching { catalog.unreadNotifications() }.getOrDefault(told)
    }

    /** Marks everything up to [cutoff] as read, [many] of them. It shows at once; the server hears when Undo is over. */
    fun readAll(catalog: app.aurora.silo.Catalog, many: Int, cutoff: String, after: () -> Unit) {
        hushed = true
        Notice.undoable("$many marked as read", undo = { hushed = false }) {
            runCatching { catalog.markAllNotificationsRead(cutoff) }.onSuccess { refresh(catalog) }.onFailure { Notice.show(NO_REACH) }
            hushed = false
            after()
        }
    }
}

/** One door on the You page, as on the TV's profile page: a name, where the profile stands, where it leads. */
class YouDoor(val key: String, val name: String, val line: String, val icon: ImageVector, val group: Int, val art: String? = null, val go: () -> Unit)

/** This device's zone id, for the calendar. */
private fun zoneId(): String = kotlinx.datetime.TimeZoneContext.System.currentTimeZone().id

/** The next 30 days of the calendar, as the TV asks. */
private suspend fun monthAhead(catalog: app.aurora.silo.Catalog, filter: String): List<CalendarDay> {
    val day = today()
    return catalog.calendar(day.toString(), day.plus(DatePeriod(days = 30)).toString(), filter, zoneId())
}

/**
 * The profile's page. What is used most stands first and large: Downloads and My List. Under them
 * every other place in one list, each saying where the profile stands, then the account.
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
    // What is behind each door: the last film watched, the first one saved, the film on air in the Lounge. Each comes when it comes.
    val who = "${env.demo}:${profile?.id}"
    fun face(i: app.aurora.silo.Item?): String? = i?.let { (it.seriesBackdropUrl.takeIf { _ -> it.isEpisode } ?: it.backdropUrl ?: it.posterUrl)?.takeIf { u -> u.isNotBlank() } }
    val plays by env.playbacks.collectAsState()
    val seenLast = (rememberLoad(who, plays, memo = "you-seen:$who") { runCatching { env.catalog.watchHistory(null, 1).items.firstOrNull() }.getOrNull() }.state as? Load.Done)?.value
    val saved = (rememberLoad(who, plays, memo = "you-saved:$who") { runCatching { env.catalog.browse(app.aurora.silo.BrowseQuery(source = "watchlist", sort = null, limit = 1)).items.firstOrNull() }.getOrNull() }.state as? Load.Done)?.value
    val onAir = (rememberLoad(who, memo = "you-air:$who") { runCatching { Lounge.channels(env).firstOrNull()?.let { Lounge.tune(it)?.now?.item } }.getOrNull() }.state as? Load.Done)?.value
    val soonest = (coming.state as? Load.Done)?.value?.firstNotNullOfOrNull { d -> d.items.firstOrNull() }
    // The calendar has posters alone, and a poster's lettering would stand behind the door's: its title is asked for the picture.
    val soonArt = (rememberLoad(who, soonest?.target, memo = "you-soon:$who:${soonest?.target}") { soonest?.let { s -> face(runCatching { env.catalog.item(s.target) }.getOrNull()) } }.state as? Load.Done)?.value
    val abroad = (rememberLoad(who, memo = "you-abroad:$who") { runCatching { env.catalog.query(internationalFilter(true).copy(sort = "rating_imdb").toQuery(foreignApart = true).copy(limit = 6, skipTotal = true)).items.firstNotNullOfOrNull { face(it) } }.getOrNull() }.state as? Load.Done)?.value
    val family = (rememberLoad(who, memo = "you-kids:$who") { runCatching { env.catalog.query(app.aurora.silo.CatalogQuery(type = "movie", sort = "rating_imdb", desc = true, limit = 6, skipTotal = true, kidsShelf = true, rules = listOf(app.aurora.silo.Rules.genre("Animation")))).items.firstNotNullOfOrNull { face(it) } }.getOrNull() }.state as? Load.Done)?.value
    val o = rememberOffline()
    fun place(t: Tab) = nav.open(Page.Place(t))
    val history = YouDoor("history", "History", "What you watched, and titles you hid.", Icons.history, 0, face(seenLast)) { nav.open(Page.History) }
    val soon = YouDoor("coming", "Coming up", next?.let { "Next: $it." } ?: "New episodes and releases over the next 30 days.", Icons.calendar, 0, soonArt) { nav.open(Page.ComingUp) }
    val mine = YouDoor("list", "My List", "Films and series you saved.", Icons.bookmark, 0, face(saved)) { place(Tab.MyList) }
    val kept = if (o?.shown == true) YouDoor("downloads", "Downloads", when {
        o.mine.any { it.active } -> "${o.mine.count { it.active }} on the way."
        o.mine.isEmpty() -> "Watch without a connection."
        else -> (if (o.mine.size == 1) "1 title" else "${o.mine.size} titles") + " on this ${o.device}."
    }, Icons.download, 0) { place(Tab.Downloads) } else null
    // What is yours first, then the places to go, then the app itself: a tint for each.
    val yours = listOfNotNull(mine, history, kept, soon,
        if (notes) YouDoor("inbox", "Notifications", when (Inbox.unread) { 0 -> "Nothing new."; 1 -> "1 unread."; else -> "${Inbox.unread} unread." }, Icons.bell, 0) { nav.open(Page.Notifications) } else null)
    val places = listOf(
        YouDoor("lounge", "The Lounge", "Channels, film nights, a quiz and your year.", Icons.sofa, 1, face(onAir)) { place(Tab.Lounge) },
        YouDoor("world", "International", "Films and series in other languages.", Icons.globe, 1, abroad) { place(Tab.World) },
        YouDoor("kids", "Kids", "Family films and cartoons.", Icons.kids, 1, family) { place(Tab.Kids) },
        YouDoor("settings", "Settings", "Playback, subtitles, the look.", Icons.gear, 2) { nav.open(Page.Settings()) },
    )
    val switch = { env.store.profile = null; env.store.profileToken = null; nav.reset(Gate.Profiles) }
    val out = rememberSignOut()
    val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val list = rememberScrollState()
    ToTop { list.animateScrollTo(0) }
    val account = if (env.demo) "Demo library" else env.store.account?.username?.takeIf { it.isNotBlank() } ?: "Signed in"
    val about: @Composable () -> Unit = {
        if (!env.demo) env.store.server?.let { T("Server: ${it.substringAfter("://")}", Type.meta) }
        T("${env.brandName} ${env.version}", Type.meta)
        T("${env.brandName} is an independent app for Silo servers. It is not made by the Silo project.", Type.caption, Modifier.padding(top = 4.dp))
    }
    val tiles: @Composable (List<YouDoor>, Int) -> Unit = { doors, across ->
        doors.chunked(across).forEach { line ->
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp).height((if (width >= 840 && windowHigh() >= 700) (windowHigh() * 0.36f).toInt().coerceAtMost(360) else if (width >= 840) 176 else 148).dp * scale), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                line.forEach { d -> DoorTile(d, Modifier.weight(1f).fillMaxHeight()) }
                repeat(across - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    SkyBox {
        if (width >= 840) Row(Modifier.fillMaxSize().padding(top = app.aurora.touch.design.topRoom())) {
            // Who is watching stands at the left; what is theirs and where to go fill the rest.
            Column(Modifier.width(320.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = 24.dp, top = 32.dp, end = 24.dp, bottom = foot(24)), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.tap("Switch profile", null, switch)) { app.aurora.touch.design.Face(profile?.name, 120.dp) }
                Gap(h = 16.dp)
                T(listOfNotNull(greeting(), profile?.name).joinToString(", "), Type.page, Modifier.semantics { heading() }, size = if (G.spec.names == app.aurora.silo.look.Face.Wide) app.aurora.touch.design.Scale.under(Type.page.fontSize) else androidx.compose.ui.unit.TextUnit.Unspecified, maxLines = 3, align = androidx.compose.ui.text.style.TextAlign.Center)
                T(account, Type.meta, maxLines = 1)
                Gap(h = 24.dp)
                WideButton("Switch profile", Icons.person, onClick = switch)
                Gap(h = 12.dp)
                WideButton(if (env.demo) "Leave the demo" else "Sign out", onClick = out)
                Gap(h = 24.dp)
                Column(Modifier.fillMaxWidth()) { about() }
            }
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(list).padding(end = G.gutter, top = 32.dp, bottom = foot(24))) {
                T("Yours", Type.lead, Modifier.padding(bottom = 12.dp).semantics { heading() })
                tiles(yours.take(2), 2)
                // Everything else is a quiet line: two of them side by side where the page has room.
                val lines: @Composable (List<YouDoor>) -> Unit = { doors ->
                    val across = if (width - 340 >= 560 && scale < 1.3f) 2 else 1
                    doors.chunked(across).forEach { line -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        line.forEach { d -> DoorRow(d, Modifier.weight(1f)) }
                        repeat(across - line.size) { Spacer(Modifier.weight(1f)) }
                    } }
                }
                lines(yours.drop(2))
                T("Places", Type.lead, Modifier.padding(top = 16.dp, bottom = 4.dp).semantics { heading() })
                lines(places)
            }
        } else Column(Modifier.fillMaxSize().verticalScroll(list).padding(horizontal = G.gutter).padding(top = app.aurora.touch.design.topRoom() + 16.dp)) {
            // The face is the way to the other profiles, and says so.
            Row(Modifier.fillMaxWidth().tap("Switch profile", null, switch), verticalAlignment = Alignment.CenterVertically) {
                app.aurora.touch.design.Face(profile?.name, 72.dp)
                Gap(w = 16.dp)
                Column(Modifier.weight(1f)) {
                    T(listOfNotNull(greeting(), profile?.name).joinToString(", "), Type.page, Modifier.semantics { heading() }, size = if (G.spec.names == app.aurora.silo.look.Face.Wide) app.aurora.touch.design.Scale.under(Type.page.fontSize) else androidx.compose.ui.unit.TextUnit.Unspecified, maxLines = 2)
                    T(account, Type.meta, maxLines = 1)
                    Row(verticalAlignment = Alignment.CenterVertically) { T("Switch profile", Type.label, color = G.ink, weight = FontWeight.Bold); Icon(Icons.chevronRight, null, Modifier.size(18.dp), tint = G.ink) }
                }
            }
            Gap(h = 24.dp)
            tiles(yours.take(2), if (width / scale < 300) 1 else 2)
            Gap(h = 4.dp)
            (yours.drop(2) + places).forEach { d -> DoorRow(d, Modifier.fillMaxWidth()) }
            Gap(h = 24.dp)
            WideButton(if (env.demo) "Leave the demo" else "Sign out", onClick = out)
            Gap(h = 24.dp)
            about()
            Gap(h = foot(24))
        }
    }
}

/** What a door's tint says: yours, a place, or the app itself, which has none. */
@Composable
private fun YouDoor.tint(): Color = if (group < 2) G.tints[group] else G.inkDim

/** One place of the You page: its mark in its tint, its name, and where the profile stands. */
@Composable
private fun DoorRow(d: YouDoor, modifier: Modifier) {
    val tint = d.tint()
    Row(modifier.tap("${d.name}. ${d.line}", null, d.go).heightIn(min = 64.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        // One kind of mark for all of them: the two pictures above are the only ones on the page.
        DoorMark(d.icon, tint, null)
        Gap(w = 16.dp)
        Column(Modifier.weight(1f)) {
            T(d.name, Type.title, maxLines = 1)
            T(d.line, Type.meta, Modifier.padding(top = G.leading - 2.dp), color = G.muted, maxLines = 2)
        }
        Icon(Icons.chevronRight, null, Modifier.size(22.dp), tint = G.muted)
    }
}

/** A door as a tile, with the picture of what is behind it. */
@Composable
private fun DoorTile(d: YouDoor, modifier: Modifier) = PictureDoor(d.name, d.line, d.icon, d.tint(), Behind(listOfNotNull(d.art)), modifier, d.go)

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
    val across = if (width >= 840) 2 else 1
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    SkyBox { Headed("Coming up") { Column(Modifier.fillMaxSize()) {
        T("New episodes and home releases over the next 30 days.", Type.meta, Modifier.padding(horizontal = G.gutter))
        ChipRow(Modifier.padding(vertical = 8.dp), gap = 4) {
            listOf("following" to "Shows you watch", "watchlist" to "My List", "all" to "Everything").forEach { (k, label) ->
                SectionTab(label, filter == k) { filter = k }
            }
        }
        when (val s = load.state) {
            Load.Waiting -> Waiting(bones = app.aurora.touch.design.Bones.Rows)
            is Load.Failed -> Problem(s.message, onRetry = load::retry)
            is Load.Done -> if (s.value.all { it.items.isEmpty() }) EmptyNote("Nothing coming up", when (filter) {
                "following" -> "New episodes of shows you're part way through show here. Try Everything for the whole library."
                "watchlist" -> "Add a series or an upcoming film to My List to see its dates here."
                else -> "Silo has no air dates or release dates in the next 30 days."
            }) else LazyColumn(Modifier.melts { list.left() }, list, contentPadding = PaddingValues(bottom = foot(32)), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                // On a tablet two days stand side by side, so a quiet month does not leave half the page bare.
                s.value.filter { it.items.isNotEmpty() }.chunked(across).forEach { days ->
                    item(key = days.first().date) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                            days.forEach { day ->
                                Column(Modifier.weight(1f)) {
                                    T(dayHeading(day.date), Type.lead)
                                    Gap(h = 8.dp)
                                    day.items.forEach { e -> EventRow(e, Modifier.fillMaxWidth()) { nav.open(Page.Title(e.target, e.title)) } }
                                }
                            }
                            repeat(across - days.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    } } }
}

/** One arrival: its poster, its name, what comes and when, and in a word what is special about it. */
@Composable
private fun EventRow(e: CalendarEvent, modifier: Modifier, onTap: () -> Unit) {
    val env = LocalEnv.current
    val line = eventLine(e)
    val flag = eventFlag(e)
    val spoken = listOfNotNull(e.title, e.episodeTitle, line, flag, if (e.watched) "Watched" else null).joinToString(", ")
    Row(modifier.tap(spoken, null, onTap).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Art(env.catalog.imageUrl(e.posterUrl), e.title, Modifier.size(64.dp, 96.dp).clip(RoundedCornerShape(G.rCard)))
        Gap(w = 16.dp)
        Column(Modifier.weight(1f)) {
            T(e.title, Type.title, color = G.ink, maxLines = 2)
            e.episodeTitle?.let { T(it, Type.meta, color = G.inkDim, maxLines = 1) }
            T(listOfNotNull(flag, line).joinToString(" · "), Type.meta, color = if (flag != null) G.ink else G.muted, maxLines = 1)
        }
        if (e.watched) Icon(Icons.check, null, Modifier.size(22.dp), tint = G.muted)
    }
}

/**
 * Silo's inbox for this profile: new episodes of shows in Next Up, requests ready, replies to
 * reports. A tap opens the title and marks it read; a series' new-episode alerts can be stopped.
 */
@Composable
fun NotificationsScreen(width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    val load = rememberLoad(env.demo, env.store.profile?.id, tick, memo = "inbox:${env.demo}:${env.store.profile?.id}") { env.catalog.notifications() }
    val canMute by produceState(false, env.demo) { value = runCatching { env.catalog.canMuteSeries() }.getOrDefault(false) }
    var muted by remember { mutableStateOf(setOf<String>()) }
    // On a tablet a tap shows the title at the right; on a phone it opens its page.
    val paned = width >= 840
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val page = (load.state as? Load.Done)?.value
    val all: (@Composable RowScope.() -> Unit)? = if (!Inbox.hushed && page?.items?.any { it.unread } == true) ({
        Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) {
            Inbox.readAll(env.catalog, maxOf(Inbox.unread, page.items.count { it.unread }), page.readCutoff) { tick++ }
        }.padding(horizontal = 8.dp), contentAlignment = Alignment.Center) { T("Mark all as read", Type.label, color = G.ink, weight = FontWeight.Bold) }
    }) else null
    SkyBox { Headed("Notifications", end = all) {
        when (val s = load.state) {
            Load.Waiting -> Waiting(bones = app.aurora.touch.design.Bones.Rows)
            is Load.Failed -> Problem(s.message, onRetry = load::retry)
            is Load.Done -> if (s.value.items.isEmpty()) {
                EmptyNote("No notifications", "New episodes of shows you're watching and requests that are ready show here.", icon = Icons.bell)
            } else Row(Modifier.fillMaxSize()) {
                val notes = if (Inbox.hushed) s.value.items.map { if (it.unread) it.copy(readAt = it.createdAt) else it } else s.value.items
                val at = if (paned) notes.firstOrNull { it.id == chosen } ?: notes.first() else null
                LazyColumn(if (paned) Modifier.width(440.dp).fillMaxHeight() else Modifier.fillMaxSize(), contentPadding = PaddingValues(start = G.gutter, end = G.gutter, top = 4.dp, bottom = foot(32)), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (Inbox.unread > 0) item(key = "unread") { T("${Inbox.unread} unread", Type.meta, Modifier.padding(bottom = 4.dp)) }
                    items(notes, key = { it.id }) { n ->
                        val sid = n.seriesId?.takeIf { canMute && n.type == "episode.available" }
                        fun read() { if (n.unread) scope.launch { runCatching { env.catalog.markNotificationRead(n.id) }; Inbox.refresh(env.catalog); tick++ } }
                        // One with no title behind it can only be read, not opened.
                        val tap: (() -> Unit)? = if (paned) ({ chosen = n.id; read() }) else n.seriesId?.let { id -> { read(); nav.open(Page.Title(id, n.seriesTitle ?: "")) } } ?: if (n.unread) ({ read() }) else null
                        NotificationRow(n, chosen = at?.id == n.id, mute = sid?.let { id -> (id in muted) to {
                            val on = id !in muted
                            muted = if (on) muted + id else muted - id
                            scope.launch {
                                runCatching { env.catalog.muteSeries(id, on) }
                                    .onSuccess { Notice.show(if (on) "No more new-episode alerts for ${n.seriesTitle ?: "this series"}" else "Alerts back on for ${n.seriesTitle ?: "this series"}") }
                                    .onFailure { muted = if (on) muted - id else muted + id; Notice.show(NO_REACH) }
                            }
                        } }, onTap = tap)
                    }
                }
                if (at != null) Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = 8.dp, end = G.gutter, bottom = foot(24))) {
                    val (head, sub) = notificationText(at)
                    val behind = at.seriesId?.let { id -> (rememberLoad(id, env.demo, memo = "peek:$id") { env.catalog.item(id) }.state as? Load.Done)?.value }
                    T(head, Type.page, Modifier.semantics { heading() }, maxLines = 3)
                    T(listOfNotNull(sub, watchedWhen(at.createdAt)).joinToString(" · "), Type.meta, Modifier.padding(top = 4.dp, bottom = 16.dp), maxLines = 2)
                    if (behind != null) TitleGlance(behind)
                }
            }
        }
    } }
}

/** A title beside a list on a tablet: its picture, its facts, its story and the way to its page. */
@Composable
internal fun TitleGlance(item: app.aurora.silo.Item) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val lift = app.aurora.touch.design.rememberLift(item)
    Column(Modifier.widthIn(max = 640.dp)) {
        Column(Modifier.lifts(lift).tap(item.title, null) { nav.open(Page.Title(item.detailTarget, item.title)) }) {
            Lifted(lift, Modifier.fillMaxWidth().aspectRatio(16f / 9f), RoundedCornerShape(G.rPanel)) { Art(env.catalog.imageUrl(item.backdropUrl ?: item.posterUrl), item.title, Modifier.fillMaxSize()) }
            Gap(h = 12.dp)
            T(item.title, Type.tile, maxLines = 2)
            Gap(h = 4.dp)
            app.aurora.touch.design.FactsLine(item)
            item.overview?.takeIf { it.isNotBlank() }?.let { Gap(h = 12.dp); T(it, Type.body, maxLines = 6) }
        }
        Gap(h = 16.dp)
        PillButton("Open", Icons.arrowRight, primary = true, onClick = { nav.open(Page.Title(item.detailTarget, item.title)) })
    }
}

@Composable
private fun NotificationRow(n: NotificationItem, chosen: Boolean, mute: Pair<Boolean, () -> Unit>?, onTap: (() -> Unit)?) {
    val env = LocalEnv.current
    val (head, sub) = notificationText(n)
    val whenSaid = watchedWhen(n.createdAt)
    val spoken = listOfNotNull(if (n.unread) "Unread" else null, head, sub, whenSaid).joinToString(", ")
    val shape = RoundedCornerShape(G.rCard)
    Column(Modifier.fillMaxWidth().clip(shape).background(G.fill(if (chosen) 0.14f else 0.06f))) {
        Row(Modifier.fillMaxWidth().then(if (onTap != null) Modifier.tap(spoken, null, onTap) else Modifier.semantics(mergeDescendants = true) { contentDescription = spoken }).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp, 96.dp).clip(RoundedCornerShape(G.rSmall))) { Art(env.catalog.imageUrl(n.posterUrl), n.seriesTitle ?: "", Modifier.fillMaxSize()) }
            Gap(w = 16.dp)
            Column(Modifier.weight(1f)) {
                T(head, Type.title, color = G.ink, maxLines = 2)
                sub?.let { T(it, Type.meta, color = G.inkDim, maxLines = 2) }
                T(whenSaid, Type.caption, maxLines = 1)
            }
            if (n.unread) { Gap(w = 8.dp); Box(Modifier.size(10.dp).background(G.accent, CircleShape)) }
        }
        // Stands under the words it speaks of: the poster's width, the row's edge and the gap between.
        mute?.let { (isMuted, toggle) ->
            Row(
                // Its own height is a finger's; the words stand close under the ones above.
                Modifier.layout { m, c -> val p = m.measure(c); val up = 12.dp.roundToPx(); layout(p.width, p.height - up) { p.place(0, -up) } }.padding(start = 80.dp, end = 12.dp).heightIn(min = 48.dp).clickable(role = Role.Button, onClick = toggle)
                    .semantics { contentDescription = if (isMuted) "Turn alerts back on for ${n.seriesTitle}" else "Stop new-episode alerts for ${n.seriesTitle}" }.padding(start = 12.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) { Icon(if (isMuted) Icons.check else Icons.bell, null, Modifier.size(18.dp), tint = G.inkDim); Gap(w = 8.dp); T(if (isMuted) "Alerts off" else "Stop alerts", Type.label, color = G.inkDim, maxLines = 1) }
        }
    }
}

/**
 * What this profile watched, newest first, with when, and the titles it marked Not interested.
 * A hold offers Remove from history, or Show in recommendations again.
 */
@Composable
fun HistoryScreen(width: Int) {
    var hidden by rememberSaveable { mutableStateOf(false) }
    SkyBox { Headed("History") { Column(Modifier.fillMaxSize()) {
        ChipRow(gap = 4) {
            SectionTab("Watched", !hidden) { hidden = false }
            SectionTab("Not interested", hidden) { hidden = true }
        }
        if (hidden) HiddenGrid(width) else WatchedGrid(width)
    } } }
}

@Composable
fun WatchedGrid(width: Int) {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    val pager = rememberPager("history", env.demo, env.store.profile?.id) { cursor -> env.catalog.watchHistory(cursor, 60).let { p -> p.items to p.page?.nextCursor?.takeIf { p.page?.hasMore == true } } }
    // What was played since this grid was last seen belongs at its head.
    val plays by env.playbacks.collectAsState()
    val from = remember(pager) { plays }
    LaunchedEffect(plays) { if (plays != from) pager.again() }
    PagedGrid(pager, width, rememberLazyGridState(), lead = "Last watched", dots = true,
        caption = { it.watch?.let { w -> watchedWhen(w.watchedAt) } },
        empty = "Nothing watched yet" to "Titles you play show here, newest first.",
        actions = { item -> listOf((if (item.isSeries) "Remove series from history" else "Remove from history") to {
            val at = pager.items.indexOf(item).coerceAtLeast(0)
            fun back() { if (item !in pager.items) pager.items.add(at.coerceAtMost(pager.items.size), item) }
            pager.items.remove(item)
            Notice.undoable("Removed from your history", undo = ::back) {
                runCatching { env.catalog.removeFromHistory(item.id); pager.items.remove(item) }.onFailure { back(); Notice.show(NO_REACH) }
            }
        }) })
}

@Composable
fun HiddenGrid(width: Int) {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    val pager = rememberPager("hidden", env.demo, env.store.profile?.id) { cursor -> env.catalog.notInterestedTitles(cursor, 60).let { p -> p.items to p.page?.nextCursor?.takeIf { p.page?.hasMore == true } } }
    LaunchedEffect(Unit) { if (pager.items.isNotEmpty()) pager.again() }
    PagedGrid(pager, width, rememberLazyGridState(), dots = true,
        empty = "Nothing marked Not interested" to "Titles you mark Not interested leave your suggestions and wait here, so you can bring them back.",
        actions = { item -> listOf("Show in recommendations again" to {
            val at = pager.items.indexOf(item).coerceAtLeast(0)
            // Undo hides it again everywhere, and not only here.
            fun back() { if (item !in pager.items) pager.items.add(at.coerceAtMost(pager.items.size), item); Changed.hidden[item.detailTarget] = true }
            pager.items.remove(item)
            Changed.hidden -= item.detailTarget
            Notice.undoable("Back in your recommendations", undo = ::back) {
                runCatching { env.catalog.setNotInterested(item.id, false); pager.items.remove(item); app.aurora.touch.library.Books.forget() }.onFailure { back(); Notice.show(NO_REACH) }
            }
        }) })
}
