package app.aurora.touch

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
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
import app.aurora.touch.design.notch
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Weekend
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChildCare
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.Weekend
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import app.aurora.touch.design.G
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
    // A title played again belongs in Continue Watching again.
    LaunchedEffect(plays) { Changed.gone.clear() }
    TouchTheme {
        LaunchedEffect(env.store.profile?.id, env.demo, nav.gate) {
            if (nav.gate == Gate.Library) runCatching { Roaming.load(env.catalog) }
        }
        CompositionLocalProvider(LocalEnv provides env, LocalNav provides nav, app.aurora.touch.design.LocalCardScore provides Prefs.cardScore) {
            SystemBack(nav.canGoBack, nav.drag) { nav.back() }
            Box(Modifier.fillMaxSize().background(G.ground).pointerInput(Unit) {
                // Where the finger came down, so a notice keeps out of its way.
                awaitPointerEventScope {
                    while (true) awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes.firstOrNull { it.pressed && !it.previousPressed }
                        ?.let { if (size.height > 0) Notice.touched = it.position.y / size.height }
                }
            }) {
                AnimatedContent(nav.gate, transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(200)) }, label = "gate") { g ->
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
                Notice.Host(this, if (nav.gate == Gate.Library && nav.barShown) BAR_ROOM else 0)
            }
        }
    }
}

/** The bar's height, and the air under it. */
private const val BAR = 64
private const val BAR_ROOM = BAR + 12

/** The phone's bar stands under every page but a title's and the Lounge's games, which take the whole screen. */
private val Nav.barShown: Boolean get() = when (pages.lastOrNull()) { is Page.Title, is Page.Lounge -> false; else -> true }

internal fun Tab.icon(on: Boolean): ImageVector = when (this) {
    Tab.Home -> if (on) Icons.Filled.Home else Icons.Outlined.Home
    Tab.Films -> if (on) Icons.Filled.Movie else Icons.Outlined.Movie
    Tab.Series -> if (on) Icons.Filled.Tv else Icons.Outlined.Tv
    Tab.Search -> if (on) Icons.Filled.Search else Icons.Outlined.Search
    Tab.Kids -> if (on) Icons.Filled.ChildCare else Icons.Outlined.ChildCare
    Tab.World -> if (on) Icons.Filled.Public else Icons.Outlined.Public
    Tab.MyList -> if (on) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder
    Tab.Lounge -> if (on) Icons.Filled.Weekend else Icons.Outlined.Weekend
    Tab.Downloads -> if (on) Icons.Filled.FileDownload else Icons.Outlined.FileDownload
    Tab.More -> if (on) Icons.Filled.Person else Icons.Outlined.Person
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
    when (page) {
        is Page.Title -> TitleScreen(page.id, width)
        is Page.Row -> RowScreen(page.sectionId, page.name, width)
        is Page.Browse -> BrowseScreen(page.filter, width)
        is Page.Brand -> BrandScreen(page.filter, width)
        is Page.Makers -> MakersScreen(page.studios, width)
        is Page.Roads -> RoadsScreen(page.which, width)
        is Page.Saga -> SagaScreen(page.id)
        is Page.Categories -> CategoriesScreen(page.kind, width)
        is Page.List -> ListScreen(page.kind, page.id, width)
        Page.ComingUp -> ComingUpScreen(width)
        Page.Notifications -> NotificationsScreen()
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

@Composable
private fun LibraryShell(nav: Nav) {
    val tabs = rememberSaveableStateHolder()
    val env = LocalEnv.current
    val kids = KidsMode.on
    // Opened with no connection: the page of what plays without one, and not a Home that cannot load.
    LaunchedEffect(Unit) {
        val o = env.offline?.takeIf { !env.demo } ?: return@LaunchedEffect
        if (nav.pages.isEmpty() && nav.tab == Tab.Home && o.reach() == app.aurora.silo.offline.Net.None && o.mine().isNotEmpty()) nav.open(Page.Place(Tab.Downloads))
        launch { runCatching { o.capability() } }
        env.asked.collect { t -> if (t != null) { env.asked.value = null; if (t.phone) nav.to(t) else nav.open(Page.Place(t)) } }
    }
    // A child's bar has fewer places. One that is not among them goes Home.
    LaunchedEffect(kids) { if (kids && nav.tab !in KidsMode.tabs) nav.to(Tab.Home) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val rail = isWide(maxWidth.value.toInt()) && !kids
        val inset = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp().value.toInt() }
        val body: @Composable () -> Unit = {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val width = maxWidth.value.toInt()
                val foot = if (rail) inset else inset + BAR_ROOM
                PageStack(nav, base = {
                    CompositionLocalProvider(LocalFoot provides foot) {
                        // One place gives way to the next in a quick fade, as places side by side do.
                        val still = LocalStill.current
                        AnimatedContent(nav.tab, transitionSpec = { fadeIn(tween(if (still) 0 else 200)) togetherWith fadeOut(tween(if (still) 0 else 90)) }, label = "tab") { t ->
                            tabs.SaveableStateProvider(t.name) { TabPage(t, width) }
                        }
                    }
                }) { page ->
                    val bar = page !is Page.Title && page !is Page.Lounge
                    CompositionLocalProvider(LocalFoot provides if (bar) foot else inset) { PageBody(page, width) }
                }
            }
        }
        if (rail) Row(Modifier.fillMaxSize()) {
            Rail(nav)
            Box(Modifier.weight(1f)) { body() }
        } else {
            body()
            FloatingBar(nav, if (kids) KidsMode.tabs else Tab.entries.filter { it.phone }, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/** Opens a tab. Films or Series tapped again, with nothing over it, goes back to its Home tab. */
private fun Nav.choose(t: Tab) {
    if (t == tab && pages.isEmpty() && (t == Tab.Films || t == Tab.Series)) libraryTab = app.aurora.silo.discover.LibraryTabs.HOME
    to(t)
}

/**
 * The phone's bar: a glass pill that floats over the page, five places with their words. The page
 * runs on behind it. The chosen place is lit and full; a tap gives a small knock.
 */
@Composable
private fun FloatingBar(nav: Nav, places: List<Tab>, modifier: Modifier) {
    val haptic = LocalHapticFeedback.current
    val still = LocalStill.current
    AnimatedVisibility(nav.barShown, modifier, enter = if (still) fadeIn() else slideInVertically(tween(320)) { it } + fadeIn(), exit = if (still) fadeOut() else slideOutVertically(tween(260)) { it } + fadeOut()) {
        NavText {
            Box(Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, G.ground.copy(alpha = 0.96f)))).windowInsetsPadding(WindowInsets.navigationBars).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 10.dp), contentAlignment = Alignment.Center) {
                val shape = RoundedCornerShape(BAR.dp / 2)
                Row(
                    Modifier.widthIn(max = 520.dp).fillMaxWidth().height(BAR.dp).shadow(20.dp, shape).clip(shape).background(G.glass).border(1.dp, G.glassLine, shape).padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    places.forEach { t ->
                        // A place opened from You or Home lies over its tab: that tab stays lit.
                        val on = nav.tab == t
                        val tint by animateColorAsState(if (on) (if (KidsMode.on) G.accent else G.ink) else G.muted, tween(180), label = "tab-tint")
                        Column(
                            Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Tab) { haptic.notch(); nav.choose(t) }.semantics { selected = on; contentDescription = t.label },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            Box {
                                Icon(t.icon(on), null, Modifier.size(24.dp), tint = tint)
                                if (t == Tab.More && Inbox.unread > 0) Box(Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-2).dp).size(9.dp).clip(CircleShape).background(G.alert))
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

/**
 * The tablet's rail, as the TV's side bar: the profile at the top, the places under it, the
 * chosen one lit with the accent line at its edge.
 */
@Composable
private fun Rail(nav: Nav) = NavText {
    val env = LocalEnv.current
    // At large text the rail widens with its labels, so "International" still fits.
    Column(
        Modifier.fillMaxHeight().width(92.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)).background(Color(0xF20B0C10)).windowInsetsPadding(WindowInsets.statusBars).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val name = env.store.profile?.name.orEmpty()
        Box {
            Box(Modifier.size(40.dp).clip(CircleShape).background(G.accent).clickable(role = Role.Button) { nav.choose(Tab.More) }.semantics { contentDescription = "Profile ${name.ifBlank { "" }}" + if (Inbox.unread > 0) ", ${Inbox.unread} unread" else "" },
                contentAlignment = Alignment.Center) {
                T(name.take(1).uppercase().ifBlank { "?" }, Type.title, color = G.onAccent, weight = FontWeight.Bold)
            }
            // Unread notifications show as a dot by the profile.
            if (Inbox.unread > 0) Box(Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = (-2).dp).size(11.dp).clip(CircleShape).background(G.alert))
        }
        val you = nav.tab == Tab.More && nav.pages.isEmpty()
        T("You", Type.caption, Modifier.clickable(role = Role.Tab) { nav.choose(Tab.More) }, color = if (you) G.ink else G.muted, weight = if (you) FontWeight.SemiBold else null)
        Spacer(Modifier.height(18.dp))
        val downloads = rememberOffline()?.shown == true
        // A short tablet window scrolls the rail; a tall one shows all of it.
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) { Tab.rail.filter { it != Tab.Downloads || downloads || nav.tab == it }.forEach { t ->
            val on = nav.tab == t && nav.pages.isEmpty()
            Row(Modifier.fillMaxWidth().height(64.dp).clickable(role = Role.Tab) { nav.choose(t) }.semantics { selected = on; contentDescription = t.label }, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(3.dp).height(30.dp).clip(RoundedCornerShape(2.dp)).background(if (on) G.accentLine else androidx.compose.ui.graphics.SolidColor(Color.Transparent)))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(t.icon(on), null, Modifier.size(26.dp), tint = if (on) G.accent else G.muted)
                    T(t.label, Type.caption, color = if (on) G.ink else G.muted, weight = if (on) FontWeight.SemiBold else null, maxLines = 1)
                }
            }
        } }
    }
}
