package app.aurora.touch

import androidx.compose.foundation.gestures.detectTapGestures
import kotlin.math.roundToInt
import app.aurora.touch.design.Icons
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalHapticFeedback
import app.aurora.touch.design.LocalStill
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import app.aurora.touch.design.notch
import androidx.compose.foundation.background
import app.aurora.touch.design.clickable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.aurora.touch.design.Frosted
import app.aurora.touch.design.G
import app.aurora.touch.design.behindFrost
import app.aurora.touch.design.Motion
import app.aurora.touch.design.Look
import app.aurora.touch.design.T
import app.aurora.touch.design.Type

/** The whole touch app. The host draws this as its only screen. */
@Composable
fun TouchApp(env: TouchEnv) {
    val gate = {
        when {
            env.demo -> if (env.store.profile != null) Gate.Library else Gate.Profiles
            env.store.accessToken == null -> Gate.SignIn
            env.store.profile == null -> Gate.Profiles
            else -> Gate.Library
        }
    }
    val nav = rememberSaveable(saver = Nav.saver(gate)) { Nav(gate()) }
    // The server ends a session it no longer knows: back to sign-in, from any page.
    remember(env) { env.silo.onSignedOut = { nav.reset(Gate.SignIn) }; 0 }
    // This device's choices for the profile, read before the first page shows: a child must not see
    // the grown-ups' Home for a moment.
    remember(env.store.profile?.id, env.demo, nav.gate) { Prefs.load(env); Roaming.recall(env); KidsMode.apply(env, nav.gate == Gate.Library); 0 }
    val plays by env.playbacks.collectAsState()
    // A title played again belongs in Continue Watching again, and what the server then knows of it is right.
    LaunchedEffect(plays) { Changed.watchedAnew() }
    TouchTheme {
        StatusInk(dark = nav.pages.palette.light)
        LaunchedEffect(env.store.profile?.id, env.demo, nav.gate) {
            if (nav.gate == Gate.Library) runCatching { Roaming.load(env.catalog) }
        }
        CompositionLocalProvider(LocalEnv provides env, LocalNav provides nav, app.aurora.touch.design.LocalCardScore provides Prefs.cardScore, LocalSoftens provides true) {
            SystemBack(nav.canGoBack, nav.drag) { nav.back() }
            Box(Modifier.fillMaxSize().background(G.ground).pointerInput(Unit) {
                // Each touch says anew which card it is on: only that one's picture may lift off to a page.
                awaitPointerEventScope {
                    while (true) awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes.firstOrNull { it.pressed && !it.previousPressed }
                        // What is pressed in a menu beside its card is the menu's: the card is still what it is about.
                        ?.let { app.aurora.touch.design.Lift.clear(); if (CardMenu.open == null) { Touched.at = it.position; Touched.card = null } }
                }
            }) {
                val soft = androidx.compose.animation.core.animateFloatAsState(if (CardMenu.aside || Glass.open > 0) 1f else 0f, tween(if (LocalStill.current) 0 else Motion.QUICK), label = "focus")
                AnimatedContent(nav.gate, (if (CardMenu.aside) Modifier.clearAndSetSemantics {} else Modifier).outOfFocus { soft.value }, transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(200)) }, label = "gate") { g ->
                    when (g) {
                        Gate.SignIn -> SignInScreen()
                        Gate.Profiles -> ProfilesScreen()
                        Gate.Library -> when {
                            Prefs.simple -> SimpleShell()
                            else -> LibraryShell(nav)
                        }
                    }
                }
                CardMenu.Host()
                Ask.Host()
                Previously.Host()
                GrownUps.Host()
                GrownUps.Offer()
                Proof.Host()
                Fresh.Watch()
                Notice.Host(this, if (nav.gate == Gate.Library && nav.barShown && !isWide(windowWide())) BAR_ROOM else 0)
            }
        }
    }
}

/** The bar's height, and the air under it. */
private const val BAR = 64
private const val BAR_ROOM = BAR + 12

/** The phone's bar stands under every page but a title's and the Lounge's games, which take the whole screen. */
private val Nav.barShown: Boolean get() = pages.lastOrNull()?.dark != true

internal fun Tab.icon(on: Boolean): ImageVector = when (this) {
    Tab.Home -> if (on) Icons.homeOn else Icons.home
    Tab.Films -> if (on) Icons.filmOn else Icons.film
    Tab.Series -> if (on) Icons.tvOn else Icons.tv
    Tab.Search -> if (on) Icons.searchOn else Icons.search
    Tab.Kids -> if (on) Icons.kidsOn else Icons.kids
    Tab.World -> if (on) Icons.globeOn else Icons.globe
    Tab.MyList -> if (on) Icons.bookmarkOn else Icons.bookmark
    Tab.Lounge -> if (on) Icons.sofaOn else Icons.sofa
    Tab.Downloads -> if (on) Icons.downloadOn else Icons.download
    Tab.More -> if (on) Icons.personOn else Icons.person
}

/** The pages of the app under a tab: the same ones for a phone, a tablet and Kids mode. */
@Composable
private fun TabPage(tab: Tab, width: Int) {
    val kids = KidsMode.on
    when (tab) {
        Tab.Home -> if (kids) KidsHomeScreen(width) else HomeScreen(width)
        Tab.Films -> if (kids) KidsTypeScreen(films = true, width) else LibraryScreen("movies", width)
        Tab.Series -> if (kids) KidsTypeScreen(films = false, width) else LibraryScreen("series", width)
        Tab.MyList -> MyListScreen(width)
        Tab.World -> WorldScreen(width)
        Tab.Kids -> KidsScreen(width)
        Tab.Lounge -> LoungeScreen(width)
        Tab.Downloads -> DownloadsScreen(width)
        Tab.Search -> SearchScreen(width)
        Tab.More -> YouScreen(width)
    }
}

@Composable
private fun PageBody(page: Page, width: Int) {
    // In Kids mode only what a child's pages lead to opens, whatever way a page was asked for.
    if (!KidsMode.opens(page)) { val nav = LocalNav.current; LaunchedEffect(page) { nav.anew() }; return }
    when (page) {
        is Page.Title -> TitleScreen(page.id, width)
        is Page.Row -> RowScreen(page.sectionId, page.name, width)
        is Page.Browse -> BrowseScreen(page.filter, width)
        is Page.Brand -> BrandScreen(page.filter, width)
        is Page.Provider -> ProviderScreen(page.of, width)
        is Page.Makers -> MakersScreen(page.studios, width)
        is Page.Roads -> RoadsScreen(page.which, width)
        is Page.Saga -> SagaScreen(page.id, width)
        is Page.Categories -> CategoriesScreen(page.kind, width)
        is Page.List -> ListScreen(page.kind, page.id, width)
        Page.ComingUp -> ComingUpScreen(width)
        Page.Places -> PlacesScreen()
        Page.Faces -> FacesScreen()
        Page.Notifications -> NotificationsScreen(width)
        Page.History -> HistoryScreen(width)
        is Page.Person -> PersonScreen(page.id, page.name, width)
        is Page.Collection -> CollectionScreen(page.id, page.name, page.server, width)
        is Page.BoxSet -> BoxSetScreen(page.id, page.libraryId, page.name, width)
        is Page.Settings -> if (page.id == null) SettingsScreen(width) else SettingsPageScreen(page.id, page.at)
        is Page.Downloaded -> DownloadsScreen(width, page.seriesId)
        is Page.Lounge -> LoungePageScreen(page.what, width)
        is Page.Place -> CompositionLocalProvider(LocalAsPage provides true) { TabPage(page.tab, width) }
    }
}

/** Once in the life of the app, after the first title was opened and left: a hold does the same work without leaving. */
@Composable
private fun HoldHint(env: TouchEnv, nav: Nav, kids: Boolean) {
    if (kids) return
    LaunchedEffect(nav) {
        if (env.keep[HOLD_HINT] != null) return@LaunchedEffect
        var seen = false
        androidx.compose.runtime.snapshotFlow { nav.pages.lastOrNull() }.collect { p ->
            if (p is Page.Title) seen = true
            else if (seen && p == null && nav.tab in listOf(Tab.Home, Tab.Films, Tab.Series) && env.keep[HOLD_HINT] == null && Notice.line == null) { env.keep[HOLD_HINT] = "1"; Notice.show("Hold any title to save it, mark it watched or hide it.") }
        }
    }
}

/** Downloads from before their certificate was kept: it is asked for once, so that a child's screen can judge them. */
@Composable
private fun RateDownloads(env: TouchEnv) {
    val library = env.offline?.takeIf { !env.demo } ?: return
    val book by library.book.collectAsState()
    val lacking = library.unrated(book)
    LaunchedEffect(library, lacking) { if (lacking.isNotEmpty()) library.rate { env.silo.item(it) } }
}

internal const val HOLD_HINT = "hint.hold"

@Composable
private fun LibraryShell(nav: Nav) {
    val tabs = rememberSaveableStateHolder()
    val env = LocalEnv.current
    val kids = KidsMode.on
    // Opened with no connection: the page of what plays without one, and not a Home that cannot load.
    LaunchedEffect(Unit) {
        val o = env.offline?.takeIf { !env.demo } ?: return@LaunchedEffect
        // A child's Home shows what is ready to watch by itself.
        if (!KidsMode.on && nav.pages.isEmpty() && nav.tab == Tab.Home && o.reach() == app.aurora.silo.offline.Net.None && o.mine().isNotEmpty()) nav.open(Page.Place(Tab.Downloads))
        launch { runCatching { o.capability() } }
        // Simple mode has one page, and its own list of what is kept.
        env.asked.collect { t -> if (t != null) { env.asked.value = null; if (Prefs.simple || KidsMode.on && t != Tab.Downloads && t !in KidsMode.tabs) Unit else if (t.phone) nav.to(t) else nav.open(Page.Place(t)) } }
    }
    LaunchedEffect(TitleAsked.page) { TitleAsked.page?.let { TitleAsked.page = null; if (!Prefs.simple) nav.open(it) } }
    LaunchedEffect(env.store.server, env.demo) { KnownServer.learn(env) }
    RateDownloads(env)
    HoldHint(env, nav, kids)
    // A child's bar has fewer places. One that is not among them goes Home.
    LaunchedEffect(kids) { if (kids && nav.tab !in KidsMode.tabs) nav.to(Tab.Home) }
    OnLeave { nav.lock() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val rail = isWide(maxWidth.value.toInt())
        val beside = if (rail) ((if (maxHeight < LOW_RAIL.dp) RAIL_LOW else RAIL) * LocalDensity.current.fontScale.coerceIn(1f, NAV_TEXT_MAX)).toInt() else 0
        val inset = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp().value.toInt() }
        val frost = app.aurora.touch.design.rememberFrost()
        val width = maxWidth.value.toInt() - beside
        val foot = if (rail) inset else inset + BAR_ROOM
        val places = if (kids) KidsMode.tabs else if (rail) Tab.rail + Tab.More else Tab.entries.filter { it.phone }
        // The page runs on under the rail and the bar: what they stand on shows through them.
        val room: @Composable (Boolean, @Composable () -> Unit) -> Unit = { bar, content ->
            CompositionLocalProvider(LocalFoot provides if (bar) foot else inset, app.aurora.touch.design.LocalRail provides beside) {
                Box(Modifier.fillMaxSize().padding(start = beside.dp)) { if (bar) Fresh.Pull(content) else content() }
            }
        }
        Box(Modifier.fillMaxSize().behindFrost(frost)) {
            val still = LocalStill.current
            // While Undo stands the page gives way, so the card it speaks of stands clear of it.
            val room by androidx.compose.animation.core.animateFloatAsState(Notice.room.toFloat(), if (still) androidx.compose.animation.core.snap() else Motion.soft(false), label = "room")
            // A place comes in from its own side: from the right when it stands further along the bar, from below on the rail.
            AnimatedContent(nav.tab, Modifier.graphicsLayer { translationY = -room * density }, transitionSpec = {
                val way = if (places.indexOf(targetState) >= places.indexOf(initialState)) 1 else -1
                if (still) fadeIn(tween(120)) togetherWith fadeOut(tween(60))
                else if (rail) (fadeIn(tween(200, 40)) + slideInVertically(Motion.page(still)) { way * it / 10 }) togetherWith (fadeOut(tween(110)) + slideOutVertically(Motion.page(still)) { -way * it / 10 })
                else (fadeIn(tween(200, 40)) + slideInHorizontally(Motion.page(still)) { way * it / 4 }) togetherWith (fadeOut(tween(110)) + slideOutHorizontally(Motion.page(still)) { -way * it / 4 })
            }, label = "tab") { t ->
                // Each tab keeps its own pages and where each was scrolled to.
                tabs.SaveableStateProvider(t.name) {
                    PageStack(nav, nav.over(t).toList(), base = { room(true) { TabPage(t, width) } }) { page -> room(page !is Page.Title && page !is Page.Lounge) { PageBody(page, width) } }
                }
            }
        }
        if (rail) app.aurora.touch.design.Wear(nav.pages.palette) {
            Rail(nav, beside, frost)
        }
        else app.aurora.touch.design.Wear(nav.pages.palette) {
            app.aurora.touch.design.BarSlivers()
            FloatingBar(nav, places, frost, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/**
 * The phone's bar: a frosted pill that floats over the page, five places with their words. The page
 * runs on behind it. The chosen place is lit and full; a tap gives a small knock.
 */
@Composable
private fun FloatingBar(nav: Nav, places: List<Tab>, frost: app.aurora.touch.design.Frost?, modifier: Modifier) {
    val haptic = LocalHapticFeedback.current
    val still = LocalStill.current
    AnimatedVisibility(nav.barShown, modifier, enter = if (still) fadeIn() else slideInVertically(Motion.soft(still)) { it } + fadeIn(), exit = if (still) fadeOut() else slideOutVertically(Motion.soft(still)) { it } + fadeOut()) {
        NavText {
            Box(Modifier.fillMaxWidth()
                // Full ground where the pill begins: a line of words fades out above it and is never cut by its edge. Over a painted scene the page itself ends there instead (SkyBox).
                .then(if (G.busy) Modifier else Modifier.background(androidx.compose.ui.graphics.Brush.verticalGradient(0f to G.ground.copy(alpha = 0f), 0.5f to G.ground.copy(alpha = 0.72f), 1f to G.ground, startY = with(LocalDensity.current) { 12.dp.toPx() }, endY = with(LocalDensity.current) { 26.dp.toPx() })))
                .padding(top = 32.dp), contentAlignment = Alignment.BottomCenter) {
                // Beside and below the pill a sliver of the page shows. A finger that misses the bar opens nothing there, and a screen reader is told of nothing there.
                Box(Modifier.fillMaxWidth().then(app.aurora.touch.design.barEdge()).selectableGroup().pointerInput(Unit) { detectTapGestures { } }.windowInsetsPadding(WindowInsets.navigationBars).height((BAR + 8).dp))
                Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(start = 16.dp, end = 16.dp, bottom = 8.dp), contentAlignment = Alignment.Center) {
                val shape = if (G.sharp) G.pill else RoundedCornerShape(BAR.dp / 2)
                Box(Modifier.widthIn(max = 520.dp).fillMaxWidth().height(BAR.dp)) {
                Frosted(frost, shape)
                val lit = nav.lit(places)
                // One soft marker glides to the place under the finger.
                val at by androidx.compose.animation.core.animateFloatAsState(places.indexOf(lit).coerceAtLeast(0).toFloat(), Motion.soft(still), label = "bar-marker")
                val glow = G.fill(if (G.bare) 0.20f else 0.12f); val sharp = G.sharp; val edge = G.rCard
                Row(
                    Modifier.fillMaxSize().clip(shape).padding(horizontal = 8.dp).drawBehind {
                        val w = size.width / places.size; val m = 6.dp.toPx()
                        drawRoundRect(glow, androidx.compose.ui.geometry.Offset(at * w + 2.dp.toPx(), m), androidx.compose.ui.geometry.Size(w - 4.dp.toPx(), size.height - 2 * m), androidx.compose.ui.geometry.CornerRadius(if (sharp) edge.toPx() else (size.height - 2 * m) / 2))
                    },
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    places.forEach { t ->
                        val on = lit == t
                        val tint by animateColorAsState(if (on) (if (KidsMode.on) G.accent else G.ink) else G.muted, tween(180), label = "tab-tint")
                        Column(
                            Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Tab) { haptic.notch(); nav.choose(t) }.semantics { selected = on; contentDescription = t.label },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            Box {
                                Icon(t.icon(on), null, Modifier.size(24.dp), tint = tint)
                                if (t == Tab.More && Inbox.unread > 0) Box(Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-2).dp).size(9.dp).clip(CircleShape).background(G.note))
                            }
                            Spacer(Modifier.height(4.dp))
                            T(t.label, Type.caption, color = tint, weight = if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
                        }
                    }
                }
                }
                }
            }
        }
    }
}

/**
 * The bar and rail labels grow with the system text size up to 1.3 times, as phone tab bars do.
 * Past that, five labels at twice the size run into each other.
 */
@Composable
private fun NavText(content: @Composable () -> Unit) {
    val d = LocalDensity.current
    androidx.compose.runtime.CompositionLocalProvider(
        LocalDensity provides androidx.compose.ui.unit.Density(d.density, d.fontScale.coerceAtMost(NAV_TEXT_MAX)),
        content = content,
    )
}

private const val NAV_TEXT_MAX = 1.3f

/** The rail's width. "International" sets it. A low window, a phone on its side, has five places with short words and a rail as wide as they need. */
private const val RAIL = 116
private const val RAIL_LOW = 72
internal const val LOW_RAIL = 520

/**
 * The tablet's rail, as the TV's side bar: the profile at the top, the places under it. The page runs on
 * behind its glass. The chosen place is lit, on the pages it leads to as well, and the marker glides to it.
 */
@Composable
private fun Rail(nav: Nav, wide: Int, frost: app.aurora.touch.design.Frost?) = NavText {
    val env = LocalEnv.current
    val haptic = LocalHapticFeedback.current
    val still = LocalStill.current
    val name = env.store.profile?.name.orEmpty()
    val downloads = rememberOffline()?.shown == true
    // A child has the same few places as on a phone, at the same side as a grown-up has theirs.
    val kids = KidsMode.on
    BoxWithConstraints(Modifier.fillMaxHeight().width(wide.dp)) {
        Frosted(frost, androidx.compose.ui.graphics.RectangleShape, rail = true)
        // A low window, a phone on its side, has room for less: the same five places as upright, each with its
        // word and all in view. You leads to the others, as it does upright.
        val low = maxHeight < LOW_RAIL.dp
        val places = if (kids) KidsMode.tabs else if (low) Tab.entries.filter { it.phone && it != Tab.More } else Tab.rail.filter { it != Tab.Downloads || downloads || nav.tab == it }
        // Settings is a page and no place of its own: while it is open its line at the foot is lit, and nothing else.
        val foot = !kids && !low
        val set = foot && nav.pages.any { it is Page.Settings }
        val lit = nav.lit(places).takeIf { !set }
        // A small tablet on its side: the face gives way, so that every place still fits.
        val tight = !low && maxHeight < 720.dp
        val small = low || tight
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).padding(top = if (low || tight) 4.dp else 16.dp, bottom = if (tight) 4.dp else 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val you = lit == Tab.More
            if (!kids) Column(Modifier.fillMaxWidth().clickable(role = Role.Tab) { haptic.notch(); nav.choose(Tab.More) }.semantics(mergeDescendants = true) { selected = you; contentDescription = "You" + (if (name.isBlank()) "" else ", $name") + if (Inbox.unread > 0) ", ${Inbox.unread} unread" else "" }.heightIn(min = 48.dp).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                // The ring is drawn inside the face's own box, so nothing below moves when You opens.
                Box(Modifier.size(if (small) 32.dp else 48.dp).then(if (you) Modifier.border(2.dp, G.accentLine, G.pill) else Modifier), contentAlignment = Alignment.Center) {
                    app.aurora.touch.design.Face(name, if (small) 26.dp else 40.dp)
                    // Unread notifications show as a dot by the profile.
                    if (Inbox.unread > 0) Box(Modifier.align(Alignment.TopEnd).size(11.dp).clip(CircleShape).background(G.note))
                }
                run { Spacer(Modifier.height(if (small) 2.dp else 4.dp)); T("You", Type.caption, Modifier.clearAndSetSemantics {}, color = if (you) G.ink else G.inkDim, weight = if (you) FontWeight.SemiBold else null) }
            }
            if (!kids) Spacer(Modifier.height(if (small) 4.dp else 16.dp))
            // Every place in one list where they fit. In a low window Home and Search, where most ways begin, stay
            // at the top and the rest scrolls under them, with its edge faded where more of it is. The rows share the
            // height there is evenly, so the last one in sight is never cut through.
            BoxWithConstraints(Modifier.weight(1f), contentAlignment = if (kids) Alignment.CenterStart else Alignment.TopStart) {
                val least = if (small && !kids || low) 48.dp else if (kids) 88.dp else 64.dp
                val lines = places.size + if (foot) 1 else 0
                if (maxHeight >= least * lines) {
                    val row = minOf(maxHeight / lines, if (kids && !low) 88.dp else 64.dp)
                    RailPlaces(nav, places, lit, row, small)
                    if (foot) RailSettings(nav, set, row, small, Modifier.align(Alignment.BottomStart))
                }
                else Column {
                    val (fast, rest) = places.partition { it == Tab.Home || it == Tab.Search }
                    val room = this@BoxWithConstraints.maxHeight - RAIL_LINE.dp
                    val row = room / (room / least).toInt().coerceAtLeast(1)
                    RailPlaces(nav, fast, lit, row, small)
                    Box(Modifier.padding(vertical = 4.dp).size(32.dp, 1.dp).background(G.line).align(Alignment.CenterHorizontally))
                    val list = rememberScrollState()
                    val step = with(LocalDensity.current) { row.toPx() }
                    // Left between two places, the list goes on to the nearer one.
                    LaunchedEffect(list.isScrollInProgress, step) { if (!list.isScrollInProgress && list.maxValue > 0) { val to = ((list.value / step).roundToInt() * step).roundToInt().coerceIn(0, list.maxValue); if (to != list.value) list.animateScrollTo(to) } }
                    // The lit place is always in view. On Home and Search, which stand still above, the list is at its top.
                    LaunchedEffect(lit, list.maxValue) { val i = rest.indexOf(lit); if (list.maxValue > 0) list.animateScrollTo(((i - 1) * step).toInt().coerceIn(0, list.maxValue)) }
                    Column(Modifier.weight(1f).fade(Brush.verticalGradient(0f to if (list.value > 0) Color.Transparent else Color.Black, 0.16f to Color.Black, 0.84f to Color.Black, 1f to if (list.value < list.maxValue) Color.Transparent else Color.Black)).verticalScroll(list)) { RailPlaces(nav, rest, lit, row, small) }
                    if (foot) RailSettings(nav, set, row, small)
                }
            }
        }
    }
}

/** The line between the two places which stand still in a low window and the rest, with its air. */
private const val RAIL_LINE = 9

/** The last line of the rail, at its foot: Settings, laid over the place in view, so Back leads there again. */
@Composable
private fun RailSettings(nav: Nav, on: Boolean, row: androidx.compose.ui.unit.Dp, low: Boolean, modifier: Modifier = Modifier) = RailPlate(modifier, on, row, 0f) {
    RailLine("Settings", Icons.gear, on, row, low) { if (nav.pages.lastOrNull() !is Page.Settings) nav.open(Page.Settings()) }
}

/** Places of the rail under one another. The marker glides to the lit one; where that stands elsewhere there is none. */
@Composable
private fun RailPlaces(nav: Nav, places: List<Tab>, lit: Tab?, row: androidx.compose.ui.unit.Dp, low: Boolean) {
    val at by androidx.compose.animation.core.animateFloatAsState(places.indexOf(lit).coerceAtLeast(0).toFloat(), Motion.soft(LocalStill.current), label = "rail-marker")
    RailPlate(Modifier, lit in places, row, at) { places.forEach { t -> RailLine(t.label, t.icon(lit == t), lit == t, row, low) { nav.choose(t) } } }
}

/** The lines of a part of the rail over the plate of the lit one, which stands at the line [at]. */
@Composable
private fun RailPlate(modifier: Modifier, shows: Boolean, row: androidx.compose.ui.unit.Dp, at: Float, lines: @Composable () -> Unit) {
    val step = with(LocalDensity.current) { row.toPx() }
    val line = G.accentLine; val kids = KidsMode.on
    // A child's place is a plate of the look's own colour, a grown-up's a light glass with a line at the edge.
    val glow = if (kids) G.accent else G.fill(0.10f); val round = if (G.sharp) G.rCard else if (kids) 28.dp else 16.dp
    Column(modifier.drawBehind {
        if (!shows) return@drawBehind
        val y = at * step; val m = 4.dp.toPx()
        drawRoundRect(glow, androidx.compose.ui.geometry.Offset(2 * m, y + m), androidx.compose.ui.geometry.Size(size.width - 4 * m, step - 2 * m), androidx.compose.ui.geometry.CornerRadius(round.toPx()))
        if (!kids) drawRoundRect(line, androidx.compose.ui.geometry.Offset(0f, y + step * 0.27f), androidx.compose.ui.geometry.Size(3.dp.toPx(), step * 0.46f), androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
    }) { lines() }
}

@Composable
private fun RailLine(word: String, icon: ImageVector, on: Boolean, row: androidx.compose.ui.unit.Dp, low: Boolean, onTap: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val kids = KidsMode.on
    Column(Modifier.fillMaxWidth().height(row).clickable(role = Role.Tab) { haptic.notch(); onTap() }.semantics { selected = on; contentDescription = word }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(icon, null, Modifier.size(if (low) 24.dp else if (kids) 32.dp else 26.dp), tint = if (on) (if (kids) G.onAccent else G.ink) else G.inkDim)
        T(word, Type.caption, Modifier.padding(horizontal = 4.dp), color = if (on) (if (kids) G.onAccent else G.ink) else G.inkDim, weight = if (on) FontWeight.SemiBold else null, maxLines = 2, align = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
