package app.aurora.touch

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
    TouchTheme {
        // This device's choices and the profile's roaming settings, read again for each profile.
        androidx.compose.runtime.LaunchedEffect(env.store.profile?.id, env.demo, nav.gate) {
            Prefs.load(env)
            Roaming.recall(env)
            if (nav.gate == Gate.Library) runCatching { Roaming.load(env.catalog) }
        }
        CompositionLocalProvider(LocalEnv provides env, LocalNav provides nav, app.aurora.touch.design.LocalCardScore provides Prefs.cardScore) {
            SystemBack(nav.canGoBack) { nav.back() }
            Box(Modifier.fillMaxSize().background(G.ground)) {
                when (nav.gate) {
                    Gate.SignIn -> SignInScreen()
                    Gate.Profiles -> ProfilesScreen()
                    Gate.Library -> LibraryShell(nav)
                }
                Notice.Host(this)
            }
        }
    }
}

private fun Tab.icon(on: Boolean): ImageVector = when (this) {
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

@Composable
private fun LibraryShell(nav: Nav) {
    val tabs = rememberSaveableStateHolder()
    val env = LocalEnv.current
    // Opened with no connection: the page of what plays without one, and not a Home that cannot load.
    androidx.compose.runtime.LaunchedEffect(Unit) {
        val o = env.offline?.takeIf { !env.demo } ?: return@LaunchedEffect
        if (nav.pages.isEmpty() && nav.tab == Tab.Home && o.reach() == app.aurora.silo.offline.Net.None && o.mine().isNotEmpty()) nav.tab = Tab.Downloads
        launch { runCatching { o.capability() } }
        env.asked.collect { t -> if (t != null) { env.asked.value = null; nav.pages.clear(); nav.tab = t } }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth.value.toInt()
        val wide = isWide(width)
        val body: @Composable () -> Unit = {
            Box(Modifier.fillMaxSize()) {
                // The tab stays under an open page, so Back returns to the same place at once. While covered it is
                // not drawn, not read by a screen reader, and gets no touch.
                val covered = nav.pages.isNotEmpty()
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (covered) 0f else 1f }.then(if (covered) Modifier.clearAndSetSemantics {} else Modifier)) {
                    tabs.SaveableStateProvider(nav.tab.name) {
                        when (nav.tab) {
                            Tab.Home -> HomeScreen(width)
                            Tab.Films -> LibraryScreen("movies", width)
                            Tab.Series -> LibraryScreen("series", width)
                            Tab.MyList -> MyListScreen(width)
                            Tab.World -> WorldScreen(width)
                            Tab.Kids -> KidsScreen(width)
                            Tab.Lounge -> LoungeScreen(width)
                            Tab.Downloads -> DownloadsScreen(width)
                            Tab.Search -> SearchScreen(width)
                            Tab.More -> YouScreen(width)
                        }
                    }
                }
                nav.pages.lastOrNull()?.let { page ->
                    Box(Modifier.fillMaxSize().background(G.ground).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }) {
                        androidx.compose.runtime.key(nav.pages.size, page) {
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
                                is Page.Settings -> if (page.id == null) SettingsScreen(width) else SettingsPageScreen(page.id)
                                is Page.Downloaded -> DownloadsScreen(width, page.seriesId)
                                is Page.Lounge -> LoungePageScreen(page.what, width)
                            }
                        }
                    }
                }
            }
        }
        if (wide) Row(Modifier.fillMaxSize()) {
            Rail(nav)
            Box(Modifier.weight(1f)) { body() }
        } else Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) { body() }
            BottomBar(nav)
        }
    }
}

/** Opens a tab. Films or Series tapped again, with nothing over it, goes back to its Home tab. */
private fun Nav.choose(t: Tab) {
    if (t == tab && pages.isEmpty() && (t == Tab.Films || t == Tab.Series)) libraryTab = app.aurora.silo.discover.LibraryTabs.HOME
    pages.clear(); tab = t
}

/** The phone's bar: five places, the chosen one in the accent with a short line above it. */
@Composable
private fun BottomBar(nav: Nav) = NavText {
    Column(Modifier.fillMaxWidth().background(Color(0xF20B0C10))) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(G.line))
        Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).height(60.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            Tab.entries.filter { it.phone }.forEach { t ->
                // My List, Kids and Downloads have no place of their own here: they open from You, so You is lit.
                val on = (nav.tab == t || t == Tab.More && !nav.tab.phone) && nav.pages.isEmpty()
                Column(
                    Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Tab) { nav.choose(t) }.semantics { selected = on; contentDescription = t.label }.padding(horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Box(Modifier.width(22.dp).height(2.dp).clip(RoundedCornerShape(1.dp)).background(if (on) G.accentLine else androidx.compose.ui.graphics.SolidColor(Color.Transparent)))
                    Spacer(Modifier.height(6.dp))
                    Icon(t.icon(on), null, Modifier.size(24.dp), tint = if (on) G.accent else G.muted)
                    T(t.label, Type.caption, color = if (on) G.ink else G.muted, weight = if (on) FontWeight.SemiBold else null, maxLines = 1)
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
