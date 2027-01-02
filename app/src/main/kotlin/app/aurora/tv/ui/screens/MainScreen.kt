package app.aurora.tv.ui.screens

import app.aurora.tv.ui.components.turned
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import app.aurora.tv.ui.components.CardRow
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import app.aurora.tv.Brand
import app.aurora.silo.discover.Continue
import app.aurora.silo.Letter
import app.aurora.tv.ui.components.fadeEdges
import app.aurora.tv.ui.components.FocusTrail
import app.aurora.tv.ui.components.Listed
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import app.aurora.silo.CatalogQuery
import app.aurora.silo.discover.LibraryTabs
import app.aurora.silo.discover.isForeign
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.OptionPanel
import app.aurora.tv.ui.components.Spinner
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import app.aurora.silo.BrowseQuery
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.silo.cardScore
import app.aurora.silo.ItemPage
import app.aurora.silo.PlayRequest
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.ActionPanel
import app.aurora.tv.ui.components.Backdrop
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.CollectionCard
import app.aurora.tv.ui.components.EmptyNote
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.HeroInfo
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.LocalTopTen
import androidx.compose.foundation.relocation.bringIntoViewResponder
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.playsWith
import app.aurora.tv.ui.components.LocalOnArt
import app.aurora.tv.ui.components.fillHere
import app.aurora.tv.ui.components.inkHere
import app.aurora.tv.ui.components.inkDimHere
import app.aurora.tv.ui.components.PivotSpec
import app.aurora.tv.ui.components.PosterCard
import app.aurora.tv.ui.components.ProgressLine
import app.aurora.tv.ui.components.RowHeading
import app.aurora.tv.ui.components.Skeleton
import app.aurora.tv.ui.components.TitleCard
import app.aurora.tv.ui.components.TopTenCard
import app.aurora.tv.ui.components.cardActions
import app.aurora.tv.ui.components.endsRight
import app.aurora.tv.ui.components.startShuffle
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.remainingText
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.nav.BrowseFilter
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Navigator
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.theme.haloOf
import app.aurora.tv.ui.theme.markOf
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Moves focus to the side rail: Left with nothing further left to reach. */
val LocalRail = staticCompositionLocalOf<() -> Unit> { {} }

/** The line Back on Home puts up before the app leaves. */
fun leaveAsk(): String = "Press Back again to leave ${Brand.NAME}"

/**
 * How long "Press Back again to leave" stands. Three seconds were too short on the Cube: a second Back after the line
 * faded did nothing but ask again, and Back on Home read as dead (0.46.1 retest). Any other key ends the ask at once.
 */
const val LEAVE_ASK_MS = 8_000L

/** How often the app looks for a newer version on its own: a new release is offered the same evening. */
const val UPDATE_EVERY_MS = 4 * 3_600_000L

/** True when [found] has not been offered yet: each version asks once, however often the app looks. */
fun shouldPrompt(found: String, prompted: String): Boolean = found.isNotBlank() && found.removePrefix("v") != prompted.removePrefix("v")

/** How far a page steps aside for the open menu, and how much of that it has done. */
private val ASIDE = 168.dp
private object Aside { var by by androidx.compose.runtime.mutableFloatStateOf(0f) }

private val ROWS_TOP = 286.dp
/** Whatever inside asks to be seen, the top of the whole block is what comes to the row pivot's [head]. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private class ToTop(private val head: Float) : androidx.compose.foundation.relocation.BringIntoViewResponder {
    override fun calculateRectForParent(localRect: androidx.compose.ui.geometry.Rect) = androidx.compose.ui.geometry.Rect(localRect.left, head, localRect.right, head + localRect.height)
    override suspend fun bringChildIntoView(localRect: () -> androidx.compose.ui.geometry.Rect?) {}
}

/** With Play in focus the words and buttons stand this much lower, so the picture has the page and one row looks in. */
private val BILL_DROP = 21.dp
/** A row's heading and the gap under it: the focused card sits this far below the top of the list. */
private val ROW_HEAD = 38.dp

/**
 * Every top-level page under one left rail. The rail sits collapsed as icons
 * and opens to labels when focus enters it, the pattern that kept TV
 * navigation to one or two presses.
 */
@Composable
fun MainScreen(start: Tab) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    var tab by rememberSaveable(start) { mutableStateOf(start) }
    // A tab picked from the rail on a list or title page.
    LaunchedEffect(nav.wantTab) { nav.wantTab?.let { tab = it; nav.wantTab = null } }
    // Another profile's main page can be on its way in over this one: the tab in view is then no longer this page's to say.
    val mine = remember { nav.resets }
    androidx.compose.runtime.SideEffect { if (nav.resets == mine) nav.tab = tab }
    var railOpen by remember { mutableStateOf(false) }
    val railFocus = remember { Tab.entries.associateWith { FocusRequester() } }
    val scope = rememberCoroutineScope()
    // The rail takes focus only when asked: Left with nothing further left to reach.
    // Focus that is lost, as a page is still drawing after Back from a film, never falls into it.
    val railGate = remember { RailGate() }
    val focusRail: () -> Unit = { scope.launch { railGate.ask { railFocus[tab.rail]!!.focusSoon() } } }
    val contentFocus = remember { FocusRequester() }
    var contentFocused by remember { mutableStateOf(false) }
    // The card the side menu was opened from. The page's own focus memory lost it on the device, and Back or Right
    // on the menu landed on the hero: the menu now sends focus back to the card itself.
    var leftFrom by remember { mutableStateOf<FocusRequester?>(null) }
    fun toPage(): Boolean = leftFrom?.let { runCatching { it.requestFocus() }.getOrDefault(false) } == true || runCatching { contentFocus.requestFocus() }.getOrDefault(false)
    LaunchedEffect(graph.store.profile?.id, graph.demo) { graph.loadFeatures() }
    // A quick speed reading a few seconds after Home appears, so the first film on Auto can start in 4K.
    LaunchedEffect(graph.store.profile?.id, graph.demo) { if (!graph.demo) { delay(4_000); graph.testSpeed(false) } }
    // A page that sets no focus of its own still gets it, so the remote never lands nowhere.
    // A page that loads slowly has nothing to press when it opens, so this goes on until something holds it.
    val adrift = !contentFocused && !railOpen && FocusTrail.panels == 0
    LaunchedEffect(tab, adrift) {
        while (adrift) { delay(900); if (nav.resets == mine) runCatching { contentFocus.requestFocus() } }
    }

    // Every few hours the app looks for a newer version on GitHub. Each new version asks once, over
    // Home, with Install and the Downloader code (0.47); after that it waits at the top of Settings.
    // Nothing installs without OK.
    // A child is asked nothing: it waits for a grown-up's own Home.
    LaunchedEffect(graph.kids) {
        val now = System.currentTimeMillis()
        if (graph.kids || app.aurora.tv.BuildConfig.DEBUG || !Brand.UPDATES || now - graph.store.updateCheckedAt < UPDATE_EVERY_MS) return@LaunchedEffect
        delay(5_000) // let Home load first
        val found = runCatching { graph.updater.check() }.getOrNull() ?: return@LaunchedEffect
        graph.store.updateCheckedAt = now
        (found as? app.aurora.tv.update.UpdateCheck.Available)?.let {
            PendingUpdate.offer = it
            if (shouldPrompt(it.release.version, graph.store.updatePrompted)) { graph.store.updatePrompted = it.release.version; PendingUpdate.prompt = true }
            else Toast.show("${Brand.NAME} ${it.release.version.removePrefix("v")} is ready. Install it from Settings.")
        }
    }

    // Back never opens the side menu: Left does. Back on another page goes Home and stays on the page.
    // Back at the top of Home asks once, then leaves the app. Back on the open menu closes it.
    // A second Back in the moment after returning here is the first one pressed twice: it does nothing.
    val activity = androidx.activity.compose.LocalActivity.current
    var leaving by remember { mutableStateOf(false) }
    LaunchedEffect(leaving) { if (leaving) { delay(LEAVE_ASK_MS); leaving = false } }
    // Any key but Back means the viewer stays: the ask goes, and the next Back asks again.
    val endAsk = Modifier.onPreviewKeyEvent { if (leaving && it.key != androidx.compose.ui.input.key.Key.Back) { leaving = false; Toast.hide(leaveAsk()) }; false }
    BackHandler(enabled = !railOpen && FocusTrail.panels == 0) {
        when {
            nav.settling -> Unit
            // The profile's page opened from a title or list page: Back returns there.
            tab == Tab.You && nav.returnFromYou() -> Unit
            tab != Tab.Home -> {
                tab = Tab.Home
                scope.launch { repeat(12) { delay(120); if (runCatching { contentFocus.requestFocus() }.getOrDefault(false)) return@launch } }
            }
            leaving -> activity?.finish()
            else -> { leaving = true; Toast.show(leaveAsk(), LEAVE_ASK_MS) }
        }
    }
    // Back on the open menu closes it exactly as Right does: the page takes focus again and
    // its focus memory puts it on the card the viewer came from. A move to the right by
    // geometry (0.37.3) landed on the hero's button instead.
    // Set up as the menu opens, so it stands in front of the page's own Back. Home's Back (to the top of the page,
    // focus on the hero) was set up later than a handler placed here for good, came first, and took the press.
    if (railOpen && FocusTrail.panels == 0) BackHandler { toPage() }

    // One page leaves, then the next rises into its place: a tab never swaps in a single frame.
    val shown = if (graph.kids && tab !in KIDS_TABS && !(tab == Tab.Settings && graph.grownUp)) Tab.Home else tab
    val turn = rememberTabTurn(shown)
    val aside = remember { androidx.compose.animation.core.Animatable(0f) }
    // Seven pictures down the side say little to someone new. The first few times the app opens they show their names
    // for a moment by themselves, then step back. Focus stays on the page, and any key ends it.
    var naming by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (RailNames.shown || graph.settings.railShown >= RailNames.TIMES) return@LaunchedEffect
        RailNames.shown = true
        delay(RailNames.AFTER_MS)
        if (railOpen || tab != Tab.Home || nav.stack.size > 1 || FocusTrail.panels > 0 || FocusTrail.last == null) return@LaunchedEffect
        graph.settings.railShown++
        naming = true; delay(RailNames.STAND_MS); naming = false
    }
    LaunchedEffect(railOpen || naming) { aside.animateTo(if (railOpen || naming) 1f else 0f, app.aurora.tv.ui.theme.Motion.soft()) }

    CompositionLocalProvider(LocalRail provides focusRail) {
        app.aurora.tv.ui.theme.SkyBox(Modifier.semantics { paneTitle = tab.label }, follow = true) {
            // focusRestorer: coming back from the rail lands on the card you left, not wherever geometry points.
            Box(Modifier.fillMaxSize().graphicsLayer {
                // With the menu open the page steps aside and into the dark. With a page on its way in, it rises.
                val a = aside.value.coerceIn(0f, 1f)
                translationX = ASIDE.toPx() * a; Aside.by = a
            }.drawWithContent {
                drawContent()
                // A shade over the page, and never a page made thin: through thin cards the picture and the sky behind would show.
                val a = aside.value.coerceIn(0f, 1f)
                if (a > 0f) drawRect(G.ground, androidx.compose.ui.geometry.Offset(-ASIDE.toPx() * a, 0f), androidx.compose.ui.geometry.Size(size.width + ASIDE.toPx(), size.height), alpha = 0.55f * a)
            }.onPreviewKeyEvent { naming = false; false }.then(endAsk).onFocusChanged { contentFocused = it.hasFocus }.focusRequester(contentFocus).focusRestorer().focusGroup().leftOpensRail(focusRail)) {
                // Kids mode: its own Home, the library pages through the Kids catalog, and nothing else until a grown-up opens Settings.
                Box(Modifier.fillMaxSize().graphicsLayer {
                    alpha = turn.alpha; translationY = 18.dp.toPx() * turn.below
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                }.drawWithContent { turn.sheet.record { this@drawWithContent.drawContent() }; drawLayer(turn.sheet) }) { when (turn.page) {
                    Tab.Home -> if (graph.kids) KidsHome() else HomeTab()
                    Tab.Films -> LibraryTab("movies")
                    Tab.Series -> LibraryTab("series")
                    Tab.Kids -> KidsTab()
                    Tab.World -> InternationalTab()
                    Tab.Browse -> CategoriesTab()
                    Tab.MyList -> MyListTab()
                    Tab.Search -> SearchTab()
                    Tab.Coming -> ComingUpTab()
                    Tab.Lounge -> LoungeTab()
                    Tab.Inbox -> InboxTab()
                    Tab.Settings -> SettingsTab()
                    Tab.You -> YouTab()
                } }
                turn.old?.let { p -> androidx.compose.foundation.Image(p, null, Modifier.fillMaxSize().graphicsLayer { alpha = turn.oldAlpha }) }
            }
            SideRail(tab, railFocus, railGate, naming, onOpen = { if (it && !railOpen) leftFrom = FocusTrail.lastOutside(railFocus.values); railOpen = it }, onRight = { toPage() }) { t ->
                // Another tab chosen here: the pages put aside for the profile's page are not coming back.
                if (t != Tab.You) nav.forgetAside()
                tab = t; leftFrom = null
                // OK on a menu item opens that page and moves into it, as on Netflix. The page may still be
                // drawing its first frame, so try for a moment.
                scope.launch {
                    repeat(12) {
                        delay(120)
                        if (runCatching { contentFocus.requestFocus() }.getOrDefault(false)) return@launch
                    }
                }
            }
            // A new version found in the background: asked once, over Home.
            if (PendingUpdate.prompt && PendingUpdate.offer != null && !graph.kids) UpdatePanel(PendingUpdate.offer) { PendingUpdate.prompt = false }
        }
    }
}

/**
 * Continue Watching stands as two rows, films and series. When one of the two holds only one or two titles the page would open
 * on a row with a hole in it: the two then stand as one, last watched first, as on a tablet. Null: there is nothing to say yet.
 */
internal fun lonely(rows: List<HomeSection>): Boolean? {
    val at = rows.indexOfFirst { it.isResumeRow }
    val a = rows.getOrNull(at) ?: return null
    val b = rows.getOrNull(at + 1)?.takeIf { it.isResumeRow } ?: return false
    return minOf(a.items.size, b.items.size) <= 2
}

/** The two as one when [one] says so. The word holds while the page is open: a card taken away never renames the row it stood in. */
internal fun joinLonely(rows: List<HomeSection>, one: Boolean? = lonely(rows)): List<HomeSection> {
    if (one != true) return rows
    val at = rows.indexOfFirst { it.isResumeRow }
    val a = rows.getOrNull(at) ?: return rows
    val b = rows.getOrNull(at + 1)?.takeIf { it.isResumeRow }
    val joined = (b ?: a).copy(title = "Continue watching", items = app.aurora.silo.discover.Continue.recentFirst(a.items + b?.items.orEmpty()))
    return rows.take(at) + joined + rows.drop(at + if (b == null) 1 else 2)
}

/** What a card alone in its row is: the time left or its facts, then its story in two lines. */
@Composable
private fun AloneWords(item: Item, /** Off while the page's top tells the same story. */ story: Boolean = true) {
    val left = app.aurora.tv.ui.components.remainingText(item)
    Column(Modifier.width(440.dp).height(G.cardH).padding(start = 8.dp), verticalArrangement = Arrangement.Center) {
        T(listOfNotNull(left, item.year?.toString()?.takeIf { !item.isEpisode }, item.contentRating).joinToString("   "), Type.label, color = inkHere(), maxLines = 1)
        if (story) item.overview?.takeIf { it.isNotBlank() }?.let { Gap(h = 4.dp); T(it, Type.meta, color = inkDimHere(), maxLines = 2) }
    }
}

/** Beside the next film of a road: which road it is, and its stops, with those behind you lit. */
@Composable
private fun RoadWords(item: Item) {
    val graph = LocalGraph.current
    val offer = remember(item.id) { app.aurora.silo.lounge.NextFilms.sagaOf(app.aurora.silo.lounge.NextFilms.offers(graph.lounge.roadsNow().orEmpty()), item.id) } ?: return AloneWords(item)
    Column(Modifier.width(440.dp).height(G.cardH).padding(start = 8.dp), verticalArrangement = Arrangement.Center) {
        T(offer.saga.name, Type.title, color = inkHere(), maxLines = 1)
        Gap(h = 4.dp)
        T("You have watched ${offer.watched} of ${offer.owned}.", Type.meta, color = inkDimHere(), maxLines = 1)
        Gap(h = 12.dp)
        val lit = G.accent; val rest = inkDimHere(); val here = inkHere()
        androidx.compose.foundation.Canvas(Modifier.width((24 * (offer.owned.coerceIn(2, 12) - 1) + 12).dp).height(12.dp)) {
            val n = offer.owned.coerceIn(2, 12); val r = 4.dp.toPx(); val step = 24.dp.toPx(); val y = size.height / 2
            fun at(i: Int) = androidx.compose.ui.geometry.Offset(size.height / 2 + i * step, y)
            drawLine(rest.copy(alpha = 0.4f), at(0), at(n - 1), 2.dp.toPx())
            if (offer.watched > 1) drawLine(lit, at(0), at((offer.watched - 1).coerceAtMost(n - 1)), 2.dp.toPx())
            for (i in 0 until n) when {
                i < offer.watched -> drawCircle(lit, r, at(i))
                i == offer.watched -> { drawCircle(here, r * 1.5f, at(i)); drawCircle(G.ground, r * 0.75f, at(i)) }
                else -> drawCircle(androidx.compose.ui.graphics.lerp(G.ground, rest, 0.5f), r, at(i))
            }
        }
    }
}

/**
 * The tab on screen, which follows the tab chosen. The page left behind stands as one still picture over the new
 * one and lets go of it, while the new page comes in from the side of the menu it was chosen on. Nothing goes dark between them.
 */
private class TabTurn(first: Tab, var sheet: androidx.compose.ui.graphics.layer.GraphicsLayer, private val still: Boolean) {
    var page by mutableStateOf(first)
    /** The page left behind, while it goes. */
    var old by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null); private set
    private val gone = androidx.compose.animation.core.Animatable(0f)
    private val a = androidx.compose.animation.core.Animatable(1f)
    private val y = androidx.compose.animation.core.Animatable(0f)
    val alpha: Float get() = a.value.coerceIn(0f, 1f)
    val oldAlpha: Float get() = gone.value.coerceIn(0f, 1f)
    /** From 1 or -1, below or above its place, to 0 in it. */
    val below: Float get() = y.value

    suspend fun to(next: Tab) {
        if (next == page) { old = null; a.snapTo(1f); y.snapTo(0f); return }
        if (app.aurora.tv.ui.theme.Motion.reduced) { page = next; return }
        val shot = if (still) runCatching { kotlinx.coroutines.withTimeoutOrNull(TAB_SHOT_MS) { sheet.toImageBitmap() } }.getOrNull() else null
        val way = if (next.rail.ordinal >= page.rail.ordinal) 1f else -1f
        if (shot != null) { gone.snapTo(1f); old = shot; a.snapTo(1f) } else a.animateTo(0f, tween(TAB_OUT_MS))
        y.snapTo(way); page = next
        try {
            kotlinx.coroutines.coroutineScope {
                if (shot != null) launch { androidx.compose.runtime.withFrameNanos { }; gone.animateTo(0f, tween(G.normal)); old = null } else launch { a.animateTo(1f, tween(G.normal)) }
                launch { y.animateTo(0f, app.aurora.tv.ui.theme.Motion.soft()) }
            }
        } finally { old = null }
    }
}

private const val TAB_SHOT_MS = 90L
private const val TAB_OUT_MS = 80

@Composable
private fun rememberTabTurn(tab: Tab): TabTurn {
    val sheet = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val context = androidx.compose.ui.platform.LocalContext.current
    // A stick short of memory keeps its room for pictures: there the page fades out, then in.
    val still = remember { (context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as? android.app.ActivityManager)?.isLowRamDevice != true }
    val t = remember { TabTurn(tab, sheet, still) }
    t.sheet = sheet
    LaunchedEffect(tab) { t.to(tab) }
    return t
}

/**
 * Left with nothing further left to reach opens the rail. The TV's own search for the nearest
 * thing to the left usually finds it; this covers the pages and corners where it finds nothing.
 */
@Composable
private fun Modifier.leftOpensRail(openRail: () -> Unit): Modifier {
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    return onKeyEvent { e ->
        if (e.key != androidx.compose.ui.input.key.Key.DirectionLeft || FocusTrail.panels != 0) return@onKeyEvent false
        val down = e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown
        if (down && !focus.moveFocus(androidx.compose.ui.focus.FocusDirection.Left)) openRail()
        down
    }
}

/**
 * A page off the main tabs, such as a list, a category or a title, with the side rail one
 * Left away. The rail stays out of sight until Left runs out of things to reach; then it
 * opens over the page. Right or Back returns to the page, and OK on a tab goes there.
 */
@Composable
fun RailPage(content: @Composable () -> Unit) {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val railFocus = remember { Tab.entries.associateWith { FocusRequester() } }
    val contentFocus = remember { FocusRequester() }
    var summoned by remember { mutableStateOf(false) }
    var railOpen by remember { mutableStateOf(false) }
    val tab = nav.tab
    val railGate = remember { RailGate() }
    val openRail: () -> Unit = {
        summoned = true
        scope.launch {
            // The rail draws first; then the tab the main page is on takes focus, or Home.
            val landed = railGate.ask {
                repeat(8) {
                    androidx.compose.runtime.withFrameNanos { }
                    if (runCatching { railFocus[tab.rail]!!.requestFocus() }.getOrDefault(false) || runCatching { railFocus[Tab.Home]!!.requestFocus() }.getOrDefault(false)) return@ask true
                }
                false
            }
            if (!landed) summoned = false
        }
    }
    var leftFrom by remember { mutableStateOf<FocusRequester?>(null) }
    fun toPage(): Boolean = leftFrom?.let { runCatching { it.requestFocus() }.getOrDefault(false) } == true || runCatching { contentFocus.requestFocus() }.getOrDefault(false)
    // Set up as the menu opens, so it stands in front of the page's own Back.
    if (railOpen && FocusTrail.panels == 0) BackHandler { toPage() }
    CompositionLocalProvider(LocalRail provides openRail) {
        // The page steps aside for the menu, as a main page does: no word of it is left standing under the menu's own.
        val aside = remember { androidx.compose.animation.core.Animatable(0f) }
        LaunchedEffect(railOpen) { aside.animateTo(if (railOpen) 1f else 0f, app.aurora.tv.ui.theme.Motion.soft()) }
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().stepsAside { aside.value.coerceIn(0f, 1f) }.focusRequester(contentFocus).focusRestorer().focusGroup().leftOpensRail(openRail)) { content() }
            if (summoned) SideRail(tab, railFocus, railGate, false, onOpen = { open ->
                if (open) { if (!railOpen) leftFrom = FocusTrail.lastOutside(railFocus.values); railOpen = true } else if (railOpen) { railOpen = false; summoned = false }
            }, onRight = { toPage() }) { t -> nav.home(t) }
        }
    }
}

/** Moves a page [ASIDE] for the open menu and into the dark. A shade over it, and never a page made thin: through thin cards the picture and the sky behind would show. */
internal fun Modifier.stepsAside(by: () -> Float): Modifier = graphicsLayer { translationX = ASIDE.toPx() * by() }.drawWithContent {
    drawContent()
    val a = by()
    if (a > 0f) drawRect(G.ground, androidx.compose.ui.geometry.Offset(-ASIDE.toPx() * a, 0f), androidx.compose.ui.geometry.Size(size.width + ASIDE.toPx(), size.height), alpha = 0.55f * a)
}

@Composable
private fun SideRail(current: Tab, focus: Map<Tab, FocusRequester>, gate: RailGate, naming: Boolean, onOpen: (Boolean) -> Unit, onRight: () -> Boolean, onSelect: (Tab) -> Unit) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    var held by remember { mutableStateOf(false) }
    var inside by remember { mutableStateOf(false) }
    val switching = SwitchProfile.up
    LaunchedEffect(switching) {
        if (switching || !held) return@LaunchedEffect
        // The panel hands focus back to the row it was opened from. Somebody else is watching: the new page has it.
        if (!SwitchProfile.moved) gate.ask { repeat(60) { if (inside) return@ask; androidx.compose.runtime.withFrameNanos { } } }
        if (!inside) { held = false; onOpen(false) }
    }
    val open = held || naming
    val width by animateDpAsState(if (open) 236.dp else G.railW, app.aurora.tv.ui.theme.Motion.soft(), label = "rail")
    val names = animateFloatAsState(if (open) 1f else 0f, app.aurora.tv.ui.theme.Motion.soft(), label = "rail-labels")
    // Width and names are read as the menu is measured and drawn: read here, opening the menu built all of it again on every frame.
    val labels = remember { { names.value } }
    val folded by remember { derivedStateOf { names.value < 0.5f } }
    val shade by animateFloatAsState(if (open) 1f else 0f, app.aurora.tv.ui.theme.Motion.soft(), label = "rail-shade")

    RailShade { shade }
    Column(
        Modifier.layout { m, c ->
            val w = width.roundToPx()
            val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(w, c.maxHeight))
            layout(w, p.height) { p.placeRelative(0, 0) }
        }
            .padding(start = 12.dp, top = G.safeTop, bottom = G.safeBottom)
            // It stays open under the panel its own Menu key opens, and Back from there finds it.
            .onFocusChanged { inside = it.hasFocus; if (inside || !SwitchProfile.up) { held = inside; onOpen(inside) } }
            // Right always returns to the page. The open rail covers the page's first column, and the
            // TV's own search for "the nearest thing to the right" can find nothing, as on Categories.
            .onPreviewKeyEvent { e ->
                val down = e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown
                // The menu is a ring: Up from the face reaches Settings in one press, Down from Settings the face.
                val wrap = when (e.key) {
                    androidx.compose.ui.input.key.Key.DirectionUp -> focus[Tab.Settings].takeIf { FocusTrail.last === focus[Tab.You] }
                    androidx.compose.ui.input.key.Key.DirectionDown -> focus[Tab.You].takeIf { FocusTrail.last === focus[Tab.Settings] }
                    else -> null
                }
                if (wrap != null) { if (down) runCatching { wrap.requestFocus() }; true }
                // The menu of this menu: who is watching. A child's has none.
                else if (e.key == androidx.compose.ui.input.key.Key.Menu && !graph.kids) { if (down && e.nativeKeyEvent.repeatCount == 0) SwitchProfile.ask(); true }
                else down && e.key == androidx.compose.ui.input.key.Key.DirectionRight && onRight()
            }
            // Two groups: the outer one turns focus away unless the rail was asked for, the inner one puts it on the tab the page is on.
            .focusProperties { onEnter = { if (!gate.open && !SwitchProfile.up) cancelFocusChange() } }
            .focusGroup()
            .focusRestorer(focus[current.rail]!!)
            .focusGroup(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val p = graph.store.profile
        // The profile's row is a destination of its own: switch profile, notifications, Coming Up and the Lounge.
        // Kids mode keeps the short road: the row goes straight to Who's watching.
        val you = !graph.kids
        val unread = if (you && graph.features.notifications) graph.unread else 0
        val onYou = you && current.rail == Tab.You
        // The whole of what stands behind the face, for the ear. The eye gets the name: the page itself says the rest.
        val behind = if (!you) "Switch profile" else (if (unread > 0) "$unread unread. " else "") + "Notifications, Coming Up and the Lounge"
        // Both doors out of Kids mode, this one and Settings at the foot, wait behind a sum only a grown-up answers at a glance.
        var asking by remember { mutableStateOf<Route?>(null) }
        asking?.let { to -> GrownUpDoor({ asking = null }) { asking = null; nav.go(to) } }
        Focusable({ if (you) onSelect(Tab.You) else asking = Route.Profiles }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(G.rCard), scale = 1f, ring = false,
            focusRequester = focus[Tab.You]!!, label = listOfNotNull(p?.name ?: "Profile", behind, "Menu switches profile".takeIf { you }).joinToString(". ")) { f ->
            // The face wears a ring where the other destinations carry a dot.
            if (onYou && !f) RailMark(Modifier.align(Alignment.CenterStart).offset(x = 4.dp).size(36.dp), ring = true)
            Row(Modifier.fillMaxWidth().height(44.dp).turned(if (f) G.focus else Color.Transparent).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box {
                    app.aurora.tv.ui.components.Avatar(p, 28.dp)
                    // Unread notifications show on the face, where the bell used to stand.
                    // With the menu open the number stands after the name, clear of its letters.
                    if (unread > 0 && folded) Box(Modifier.align(Alignment.TopEnd).offset(x = 12.dp, y = (-8).dp).defaultMinSize(minWidth = 20.dp).height(20.dp).background(G.ground, CircleShape).padding(2.dp).background(G.ink, CircleShape).padding(horizontal = 2.dp), contentAlignment = Alignment.Center) {
                        T(if (unread > 9) "9+" else "$unread", Type.caption, Modifier.wrapContentSize(unbounded = true), color = G.ground, weight = FontWeight.Bold, maxLines = 1)
                    }
                }
                Gap(w = 12.dp)
                Column(Modifier.graphicsLayer { alpha = labels() }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        T(p?.name ?: "Profile", Type.label, Modifier.weight(1f, fill = false), color = if (f) G.onFocus else G.ink, weight = if (onYou) FontWeight.Bold else null, maxLines = 1)
                        if (unread > 0) Box(Modifier.padding(start = 8.dp).defaultMinSize(minWidth = 16.dp).height(16.dp).background(if (f) G.onFocus else G.ink, CircleShape).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                            T(if (unread > 9) "9+" else "$unread", Type.caption, Modifier.wrapContentSize(unbounded = true), color = if (f) G.focus else G.ground, weight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                    if (f && you) Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.menuKey, 14.dp, G.onFocusDim); Gap(w = 4.dp); T("Switch profile", Type.caption, color = G.onFocusDim, maxLines = 1) }
                    else if (!you) T("Switch profile", Type.caption, color = if (f) G.onFocusDim else G.muted, maxLines = 1)
                }
            }
        }
        // Kids profiles say so in the rail, in the friendlier yellow, so a grown-up sees at a glance whose Home this is.
        if (graph.store.profile?.isChild == true || graph.kids) T("Kids", Type.caption, color = if (app.aurora.tv.ui.theme.Look.now.spec.light) G.ink else Color(0xFFFFC83D), size = 14.sp, weight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(top = 4.dp).width(44.dp), align = TextAlign.Center)
        if (graph.demo) T("Demo", Type.caption, color = G.muted, size = 14.sp, maxLines = 1, modifier = Modifier.padding(top = 4.dp).width(56.dp), align = TextAlign.Center)
        // Seven destinations, what everyone comes back to first. Categories lives on Films and Series; Notifications, Coming Up and the Lounge on the profile's page.
        val all = listOf(Tab.Search to Icons.search, Tab.Home to Icons.home, Tab.Films to Icons.film, Tab.Series to Icons.tv, Tab.MyList to Icons.bookmark, Tab.Kids to Icons.kids, Tab.World to Icons.globe)
        val main = if (graph.kids) all.filter { it.first in KIDS_TABS } else all
        Spacer(Modifier.weight(1f))
        main.forEach { (t, icon) -> RailItem(t, icon, t == current.rail, labels, focus[t]!!) { onSelect(t) } }
        Spacer(Modifier.weight(1f))
        if (graph.kids) {
            RailItem(Tab.Settings, Icons.lock, current == Tab.Settings, labels, focus[Tab.Settings]!!, name = "Grown-ups") { asking = Route.KidsSetup }
        } else RailItem(Tab.Settings, Icons.gear, current.rail == Tab.Settings, labels, focus[Tab.Settings]!!) { onSelect(Tab.Settings) }
    }
}

@Composable
private fun RailItem(t: Tab, icon: androidx.compose.ui.graphics.vector.ImageVector, selected: Boolean, labels: () -> Float, fr: FocusRequester, badge: Int = 0, name: String = t.label, onClick: () -> Unit) {
    val spoken = (if (badge > 0) "$name, $badge unread" else name) + if (selected) ", selected" else ""
    Focusable(onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(G.rCard), scale = 1f, ring = false, focusRequester = fr, label = spoken) { f ->
        Row(Modifier.fillMaxWidth().height(40.dp).turned(if (f) G.focus else Color.Transparent).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            val c = when { f -> G.onFocus; selected -> G.ink; else -> G.ink.copy(alpha = if (app.aurora.tv.ui.theme.Look.now.spec.light) 0.78f else 0.66f) }
            Box {
                Icon(icon, 20.dp, c)
                if (badge > 0) Box(Modifier.align(Alignment.TopEnd).offset(x = 10.dp, y = (-8).dp).defaultMinSize(minWidth = 18.dp).height(18.dp).background(G.accent, CircleShape).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                    T(if (badge > 9) "9+" else "$badge", Type.caption, color = G.onAccent, size = 14.sp, weight = FontWeight.Bold, maxLines = 1)
                }
            }
            Gap(w = 16.dp)
            T(name, Type.label, color = c, weight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1, modifier = Modifier.graphicsLayer { alpha = labels() })
        }
        // The marker wears the colour of the artwork in focus, when the profile lets it.
        if (selected && !f) RailMark(Modifier.align(Alignment.BottomStart).offset(x = 19.dp, y = (-2).dp).size(6.dp))
    }
}

/**
 * The menu's marker in the colour of the picture in focus. It reads that colour here and only as it draws: read by the menu
 * itself, each new picture built the whole menu again on every frame of the change, and the next press waited for it.
 */
@Composable
private fun RailMark(modifier: Modifier, ring: Boolean = false) {
    val mark = androidx.compose.animation.animateColorAsState(G.markOf(app.aurora.tv.ui.theme.Aura.accent), tween(G.slow), label = "rail-mark")
    Box(modifier.drawBehind {
        if (ring) { val w = 2.dp.toPx(); drawCircle(mark.value, (size.minDimension - w) / 2, style = androidx.compose.ui.graphics.drawscope.Stroke(w)) }
        else drawCircle(mark.value)
    })
}

/**
 * The menu stands in the dark side of the page's own picture: the page has stepped aside (see MainScreen), and this takes the
 * rest of its light away under the names and lets go just past them. Its colour is read as it draws, for the reason [RailMark] gives.
 */
@Composable
private fun RailShade(shown: () -> Float) {
    val dark = androidx.compose.animation.animateColorAsState(G.markOf(app.aurora.tv.ui.theme.Aura.accent), app.aurora.tv.ui.theme.Motion.soft(), label = "rail-dark")
    Box(Modifier.fillMaxHeight().width(320.dp).graphicsLayer { alpha = shown() }.drawBehind {
        if (shown() <= 0f) return@drawBehind
        val under = androidx.compose.ui.graphics.lerp(G.ground, dark.value, 0.07f)
        drawRect(Brush.horizontalGradient(0f to under.copy(alpha = 0.94f), 0.5f to under.copy(alpha = 0.88f), 0.72f to under.copy(alpha = 0.5f), 0.88f to under.copy(alpha = 0.14f), 1f to Color.Transparent))
    })
}

/**
 * Whether the side rail may take focus. It may while Left, with nothing further left to reach,
 * asks for it. Any other time focus is turned away at its edge. Without this the rail's first row, the top-left thing on the screen, was where a TV put
 * focus whenever the page had lost it, and a page come back to opened with the menu over it.
 */
class RailGate {
    var open = false
        private set

    /** Opens the gate while [focus] tries to land in the rail, and shuts it again whether it did or not. Focus already inside stays. */
    suspend fun <T> ask(focus: suspend () -> T): T {
        open = true
        try { return focus() } finally { open = false }
    }
}

/** The side menu's names, shown by themselves on the first openings of the app. */
object RailNames {
    /** Once for each run of the app. */
    @Volatile var shown = false
    const val TIMES = 3
    const val AFTER_MS = 2_500L
    const val STAND_MS = 3_000L
}

/** The pages Kids mode keeps in the side bar. No Kids page among them: every page is one, and its studios and worlds stand on Films and Series. */
val KIDS_TABS = setOf(Tab.Search, Tab.Home, Tab.Films, Tab.Series, Tab.MyList)

// ---------------------------------------------------------------- Rows page

/** How long Home keeps asking the card left to take focus back, once the page above it is closing. */
const val RESTORE_MS = 2_500L

/** OK on a card: resume rows play, others follow the profile's choice (details by default). */
fun openItem(nav: Navigator, item: Item, playDirect: Boolean) {
    if (playDirect) nav.go(Route.Player(PlayRequest(item.playTarget))) else nav.go(Route.Details(item.detailTarget))
}

/**
 * The one row of Home that stands as posters: what is new on the server, shown as on a shelf.
 * A page of wide cards alone reads as one texture from top to bottom. A row of episodes stays
 * wide: an episode's still is its picture, and it has no poster of its own.
 */
fun shelfRow(sections: List<HomeSection>): String? = sections.firstOrNull { s ->
    s.sectionType in setOf("recently_added", "recently_released") && !s.isResumeRow && !isTopTen(s) && s.items.size >= 5 && s.items.none { it.isEpisode }
}?.id

fun isTopTen(s: HomeSection) = s.sectionType in setOf("trending_on_server", "most_watched", "top_10") || s.title.startsWith("Top 10", ignoreCase = true)

/**
 * The billboard-and-rows layout shared by Home, Films and Series. The
 * billboard always describes the focused card, scores included; the focused
 * row pins under it. Hold OK or press Menu on any card for its actions.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RowsPage(
    sections: List<HomeSection>,
    featured: Item?,
    pageKey: String,
    refresh: () -> Unit,
    /** The page's name, top left: Films and Series look like Home without it. */
    pageTitle: String? = null,
    /** Ways into the whole library, as chips beside the name. Up from Play reaches them. */
    browse: (@Composable () -> Unit)? = null,
    extraButton: (@Composable () -> Unit)? = null,
    /**
     * A row of tiles between the buttons and the first row: the Kids section's makers. It is given the
     * tile to put focus back on after Back, if any, and tells the page which tile focus is on.
     */
    strip: (@Composable (restore: String?, onTile: (String) -> Unit) -> Unit)? = null,
    /** Rows of tiles between the rows of titles, each after a number of rows. They restore focus as [strip] does. */
    midStrips: List<MidStrip> = emptyList(),
    /** Takes focus in place of Play when the page opens with nothing to return to: the chip that brought the page up. */
    startFocus: FocusRequester? = null,
    /** The row drawn as posters, by id: Home's shelf of new arrivals. */
    shelf: String? = null,
    /** Said along the top when the page is a kept copy: the server has not answered. */
    notice: String? = null,
    /** Drawn in place of [pageTitle]: a provider's own logo. */
    mark: (@Composable () -> Unit)? = null,
) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val settings = graph.settings
    val density = LocalDensity.current
    val list = rememberLazyListState()
    var focusKey by rememberSaveable(pageKey) { mutableStateOf<String?>(null) }
    val ownRoute = remember { nav.current.key }
    var focused by remember { mutableStateOf<Item?>(null) }
    // The tile of a strip that holds focus, in place of a title's card.
    var tile by remember { mutableStateOf<StripLead?>(null) }
    var heroTile by remember { mutableStateOf<StripLead?>(null) }
    var hero by remember { mutableStateOf(featured) }
    var restorePending by remember { mutableStateOf(true) }
    var hidden by remember { mutableStateOf(setOf<String>()) }
    var menu by remember { mutableStateOf<Pair<HomeSection?, Item>?>(null) }
    val playFocus = remember { FocusRequester() }
    // The billboard's button focus was last on. Back from the page it opened returns to it.
    var billAt by rememberSaveable(pageKey) { mutableStateOf("play") }
    val billFocus = remember { mapOf("info" to FocusRequester(), "list" to FocusRequester()) }
    // Where focus sits (row id, index) and a requester per visible card, so focus can step to a neighbour.
    // Saved with the page, so Back from a title knows the card's row and place even if the card has gone.
    var focusAt by rememberSaveable(pageKey) { mutableStateOf<Pair<String, Int>?>(null) }
    // Focus that falls on the billboard as a card's menu closes on the way to a title page is no choice
    // of the viewer: the card keeps its place, so Back returns to it.
    fun onBill(id: String) { focused = null; tile = null; if (!restorePending && menu == null && FocusTrail.panels == 0 && nav.current.key == ownRoute) { focusKey = null; focusAt = null; billAt = id } }
    val cardFocus = remember { HashMap<String, FocusRequester>() }
    val rowStates = remember { HashMap<String, androidx.compose.foundation.lazy.LazyListState>() }
    val scope = rememberCoroutineScope()
    val atTop by remember { derivedStateOf { list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset < 8 } }
    val topTen = remember(sections) { sections.firstOrNull(::isTopTen)?.items?.take(10)?.mapIndexed { i, it -> it.detailTarget to i + 1 }?.toMap().orEmpty() }

    // Long rows stop at a "See all" tile. The tile opens the whole row, so each row here holds only the cards it shows.
    val more = remember(sections) { sections.mapNotNull { s -> seeAllOf(s)?.let { s.id to (it to s) } }.toMap() }
    val asOne = remember { arrayOfNulls<Boolean>(1) }
    val rows = remember(sections, hidden, settings.hideWatched) {
        if (asOne[0] == null) asOne[0] = lonely(sections.filter { it.items.isNotEmpty() || it.collections.isNotEmpty() })
        // The two Continue Watching rows may stand as one: a card taken off there is gone from whichever it came from.
        val resumes = sections.filter { it.isResumeRow }.map { it.id }
        sections.map { s ->
            val from = if (s.isResumeRow) resumes else listOf(s.id)
            // A row someone made with its own watched rule keeps what the rule asked for.
            val keepWatched = s.isResumeRow || app.aurora.tv.OwnRows.indexOf(s.id) != null
            val shown = s.items.filter { from.none { row -> "$row|${it.id}" in hidden } && "*|${it.detailTarget}" !in hidden && (!settings.hideWatched || keepWatched || !it.played) }
            s.copy(items = if (s.id in more) shown.take(SEE_ALL_AFTER) else shown)
        }.filter { it.items.isNotEmpty() || it.collections.isNotEmpty() }.let { joinLonely(it, asOne[0]) }
    }

    // The film the billboard leads with. Taken out of Continue Watching here, the next one steps up.
    val leadRow = remember(sections) { sections.firstOrNull { it.isResumeRow } ?: featured?.takeIf { it.progress != null }?.let { HomeSection("continue_watching", "Continue Watching", sectionType = "continue_watching") } }
    val lead = if (featured != null && (leadRow != null && (sections.filter { it.isResumeRow } + leadRow).any { "${it.id}|${featured.id}" in hidden } || "*|${featured.detailTarget}" in hidden))
        rows.firstOrNull { it.isResumeRow && it.items.isNotEmpty() }?.items?.first() ?: rows.firstNotNullOfOrNull { r -> r.items.firstOrNull { it.id != featured.id } } else featured
    val leadNow by androidx.compose.runtime.rememberUpdatedState(lead)
    // A quarter-second dwell before the billboard follows focus: holding Right skims cards without loading every backdrop.
    LaunchedEffect(Unit) { snapshotFlow { (focused ?: tile?.film ?: leadNow.takeIf { tile == null }) to tile?.takeIf { focused == null && it.film == null } }.collectLatest { (film, words) -> delay(260); hero = film; heroTile = words } }
    // A refresh or a menu action can take away the focused card (a finished film leaves Continue Watching).
    // Focus then steps to the card now in its place, or to Play, never into the rail.
    LaunchedEffect(rows) {
        val k = focusKey ?: return@LaunchedEffect
        if (k.startsWith(STRIP_KEY)) return@LaunchedEffect
        if (rows.any { r -> r.items.any { "${r.id}|${it.id}" == k } || (k == "${r.id}|$SEE_ALL_KEY" && r.id in more) }) return@LaunchedEffect
        val (rowId, at) = focusAt ?: return@LaunchedEffect
        val row = rows.firstOrNull { it.id == rowId }
        var next = row?.items?.getOrNull(at.coerceAtMost(row.items.lastIndex))?.let { "${row.id}|${it.id}" }
        if (next == null) {
            // The row went with its only card: the first card of the row that moved up takes focus, or of the last row there is.
            val order = sections.map { it.id }; val was = order.indexOf(rowId)
            val heir = rows.filter { it.items.isNotEmpty() }.let { l -> l.firstOrNull { order.indexOf(it.id) > was } ?: l.lastOrNull() }
            if (heir != null) {
                next = "${heir.id}|${heir.items.first().id}"; focusAt = heir.id to 0
                val rowAt = rows.indexOf(heir)
                list.animateScrollToItem(rowAt + 1 + (if (strip != null) 1 else 0) + midStrips.count { it.after in 1..rowAt && it.after < rows.size })
            }
        }
        if (next == null) { focusKey = null; list.scrollToItem(0); playFocus.focusSoon(); return@LaunchedEffect }
        focusKey = next
        androidx.compose.runtime.withFrameNanos { }
        cardFocus[next]?.focusSoon() ?: playFocus.focusSoon()
    }
    // Which card has focus changes with every press. What the page as a whole asks of it changes seldom, so it is worked out
    // aside: read here, each press built the page and every tile in view anew before the next card lit up.
    val deepInRow by remember(pageKey) { derivedStateOf { (focusAt?.second ?: 0) > 0 && focusKey != null } }
    val stripRestore by remember(pageKey) { derivedStateOf { focusKey?.takeIf { restorePending && it.startsWith(STRIP_KEY) }?.removePrefix(STRIP_KEY) } }
    val stripsNow by androidx.compose.runtime.rememberUpdatedState(midStrips)
    // One listener for each strip, the same from press to press: a new one each time would draw all its tiles again.
    val stripCalls = remember(pageKey) { HashMap<String, (String) -> Unit>() }
    fun stripCall(m: MidStrip): (String) -> Unit = stripCalls.getOrPut(m.key) {
        { name -> restorePending = false; focused = null; tile = stripsNow.firstOrNull { it.key == m.key }?.leads?.invoke(name); focusKey = STRIP_KEY + name; focusAt = null }
    }
    BackHandler(enabled = !nav.settling && (!atTop || deepInRow) && menu == null && FocusTrail.panels == 0) {
        val at = focusAt
        val row = at?.let { a -> rows.firstOrNull { it.id == a.first } }
        if (deepInRow && row != null) scope.launch {
            // First Back takes a long row home to its first card, as Netflix does.
            rowStates[row.id]?.animateScrollToItem(0)
            cardFocus["${row.id}|${row.items.first().id}"]?.focusSoon()
        } else scope.launch { list.animateScrollToItem(0); playFocus.focusSoon() }
    }

    CompositionLocalProvider(LocalTopTen provides topTen) {
        Box(Modifier.fillMaxSize()) {
            val drop by androidx.compose.animation.core.animateFloatAsState(if (atTop) 1f else 0f, app.aurora.tv.ui.theme.Motion.soft(), label = "bill-drop")
            // With the menu open the words step aside. The picture stays where it is, edge to edge: moved with them it left a seam.
            Box(Modifier.fillMaxSize().graphicsLayer { translationX = -ASIDE.toPx() * Aside.by }) { Backdrop(hero?.let { it.seriesBackdropUrl.takeIf { _ -> it.isEpisode } ?: it.backdropUrl }, frame = { ROWS_TOP - 28.dp + (BILL_DROP + 68.dp) * drop }, logo = hero?.logoUrl, under = pageTitle != null || notice != null) }
            // Over a framed picture the last line keeps clear of the frame's foot.
            app.aurora.tv.ui.components.OnBill { Box(Modifier.fillMaxWidth().height(ROWS_TOP - if (app.aurora.tv.ui.theme.Look.now.framed) 36.dp else 24.dp).graphicsLayer { translationY = BILL_DROP.toPx() * drop }.padding(start = G.contentX, top = G.safeTop), contentAlignment = Alignment.BottomStart) {
                androidx.compose.animation.AnimatedVisibility(heroTile != null, enter = fadeIn(tween(G.normal)), exit = fadeOut(tween(G.fast))) {
                    val said = remember { arrayOf(heroTile) }.also { if (heroTile != null) it[0] = heroTile }[0]
                    if (said != null) Column(Modifier.width(app.aurora.tv.ui.components.STORY).clearAndSetSemantics { }) { MarqueeText(said.name, 40.sp, color = app.aurora.tv.ui.components.billInk(), maxLines = 1, shadow = !app.aurora.tv.ui.components.LocalPaper.current); Gap(h = 8.dp); T(said.line, Type.body, color = app.aurora.tv.ui.components.billDim(), maxLines = 1) }
                }
                HeroInfo(hero, showScores = settings.showScores && graph.store.profile?.isChild != true && !graph.kids, carryOn = featured?.id?.takeIf { featured.progress != null }) { item ->
                }
            } }
            // The bar belongs to the top of the page: once a row has focus the title's own details take the space.
            if (pageTitle != null || browse != null) androidx.compose.animation.AnimatedVisibility(atTop, enter = androidx.compose.animation.fadeIn(tween(G.fast)), exit = androidx.compose.animation.fadeOut(tween(G.fast))) { Row(Modifier.padding(start = if (pageTitle == null) G.contentX - 12.dp else G.contentX, top = app.aurora.tv.ui.components.topWords()).endsRight(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (mark != null) { mark(); Gap(w = 16.dp) }
                else if (pageTitle != null) { T(pageTitle, Type.page, color = if (app.aurora.tv.ui.theme.Look.now.print) G.ink else G.onArt, shadow = !app.aurora.tv.ui.theme.Look.now.print); Gap(w = 24.dp) }
                if (browse != null) app.aurora.tv.ui.components.OnBill { browse() }
            } }
            if (notice != null) StaleLine(notice, Modifier.align(Alignment.TopEnd).padding(end = G.safeX, top = app.aurora.tv.ui.components.topWords()), refresh)
            // A focused row keeps its heading: the name and "3 of 12" stay in view above the cards.
            val pivotRows = remember(density) { PivotSpec(with(density) { ROW_HEAD.toPx() }) }
            // A button of the billboard brings the whole billboard: the page then stands at its very top.
            val wholeBill = remember(density) { ToTop(with(density) { ROW_HEAD.toPx() }) }
            val pivotCards = remember(density) { PivotSpec(with(density) { G.contentX.toPx() }) }
            CompositionLocalProvider(LocalBringIntoViewSpec provides pivotRows) {
                // Cards gone by on the left leave before the rail’s icons, and rows gone by above leave before the film’s words.
                LazyColumn(state = list, modifier = Modifier.fillMaxSize().padding(top = ROWS_TOP).fadeEdges(top = 5.dp, leaving = list, bottom = 28.dp, start = 18.dp, startAt = 60.dp), contentPadding = PaddingValues(bottom = 260.dp)) {
                    item(key = "billboard") { app.aurora.tv.ui.components.OnBill {
                        Row(Modifier.onPreviewKeyEvent { e ->
                            // The film on the billboard has the menu its card would have: it can leave Continue Watching from here too.
                            if (e.key == androidx.compose.ui.input.key.Key.Menu && lead != null) { if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown) menu = leadRow to lead; true } else false
                        }.playsWith(lead?.takeIf { f -> f.playTarget.isNotEmpty() }?.let { f -> { nav.go(Route.Player(PlayRequest(f.playTarget))) } }).bringIntoViewResponder(wholeBill).padding(start = G.contentX, bottom = 32.dp, top = BILL_DROP + 4.dp).endsRight(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            val f = lead
                            // Every button wears its name at rest. Only the larger letters take the room, and there the word comes with focus.
                            val named = app.aurora.tv.ui.theme.TextSize.now == app.aurora.tv.ui.theme.TextSize.Normal
                            if (f != null) {
                                PillButton(if (f.progress != null) "Resume" else "Play", Icons.play, lead = true, onClick = { nav.go(Route.Player(PlayRequest(f.playTarget))) },
                                    focusRequester = playFocus, onFocus = { if (it) onBill("play") })
                                PillButton(if (named) "More info" else null, Icons.info, label = "More info", onClick = { nav.go(Route.Details(f.detailTarget)) }, focusRequester = billFocus["info"], onFocus = { if (it) onBill("info") })
                                // The answer to the press is kept here: the page's own data says what was true when it loaded,
                                // and a reload does not always carry the change back.
                                val inList = Listed.of(f.detailTarget, f.userState?.inWatchlist)
                                PillButton(if (named) "My List" else null, if (inList) Icons.check else Icons.plus, active = inList, focusRequester = billFocus["list"], onFocus = { if (it) onBill("list") }, label = if (inList) "Remove from My List" else "Add to My List", onClick = {
                                    app.aurora.tv.ui.components.MyList.set(graph.catalog, scope, f.detailTarget, !inList, f.title, refresh)
                                })
                            }
                            extraButton?.invoke()
                        }
                    } }
                    // A strip's tiles pin to the left edge as cards do: under the rows' own rule a long strip slides its first tile under the rail.
                    if (strip != null) item(key = "strip") {
                        CompositionLocalProvider(LocalBringIntoViewSpec provides pivotCards) {
                            strip(stripRestore) { name ->
                                restorePending = false; focused = null; tile = null; focusKey = STRIP_KEY + name; focusAt = null
                            }
                        }
                    }
                    rows.forEachIndexed { rowAt, s ->
                        // A strip set after more rows than the page has closes the page.
                        midStrips.filter { it.after.coerceAtMost(rows.size) == rowAt && rowAt > 0 }.forEach { m -> item(key = "strip:${m.key}") { CompositionLocalProvider(LocalBringIntoViewSpec provides pivotCards) { m.content(stripRestore, stripCall(m)) } } }
                        item(key = "row:${s.id}") {
                            val top = isTopTen(s)
                            Column(Modifier.padding(bottom = if (top) 12.dp else 16.dp)) {
                                val here by remember(s, pageKey) { derivedStateOf { focusKey?.takeIf { it.startsWith("${s.id}|") }?.let { k -> s.items.indexOfFirst { "${s.id}|${it.id}" == k } }?.takeIf { it >= 0 } } }
                                val all = more[s.id]
                                RowHeading(s.title, position = here, count = all?.first?.count ?: s.items.size.takeIf { it > 0 } ?: s.collections.size)
                                if (s.items.isEmpty()) CompositionLocalProvider(LocalBringIntoViewSpec provides pivotCards) {
                                    // A row of collections an admin set up in Silo: Pixar, Christmas, Oscar winners.
                                    CardRow(contentPadding = PaddingValues(start = G.contentX, end = 240.dp, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                                        items(s.collections, key = { it.id }) { c ->
                                            val key = "${s.id}|col:${c.id}"
                                            val fr = remember { FocusRequester() }
                                            DisposableEffect(key) { cardFocus[key] = fr; onDispose { if (cardFocus[key] === fr) cardFocus.remove(key) } }
                                            if (restorePending && key == focusKey) LaunchedEffect(Unit) { if (fr.focusSoon()) restorePending = false }
                                            CollectionCard(c, Modifier.focusRequester(fr), onFocus = { if (it) { restorePending = false; focused = null; tile = null; focusKey = key; focusAt = null } }) {
                                                nav.go(Route.Collection(c.id, c.title, server = c.source != "user"))
                                            }
                                        }
                                    }
                                } else CompositionLocalProvider(LocalBringIntoViewSpec provides pivotCards) {
                                    val rowState = rememberLazyListState()
                                    // One film of the row is under way: the names of all of them stand on one line.
                                    val runs = remember(s.items) { s.items.any { it.progress != null } }
                                    val posters = s.sectionType == app.aurora.tv.OwnRows.TYPE_POSTERS || s.id == shelf
                                    DisposableEffect(s.id) { rowStates[s.id] = rowState; onDispose { if (rowStates[s.id] === rowState) rowStates.remove(s.id) } }
                                    CardRow(
                                        state = rowState,
                                        contentPadding = PaddingValues(start = G.contentX, end = 240.dp, top = 8.dp, bottom = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(if (top) 4.dp else G.cardGap),
                                    ) {
                                        itemsIndexed(s.items, key = { _, it -> it.id }) { i, item ->
                                            val key = "${s.id}|${item.id}"
                                            val fr = remember { FocusRequester() }
                                            DisposableEffect(key) { cardFocus[key] = fr; onDispose { if (cardFocus[key] === fr) cardFocus.remove(key) } }
                                            val onFocus: (Boolean) -> Unit = { if (it) { focused = item; tile = null; focusKey = key; focusAt = s.id to i } }
                                            val onMenu = { menu = s to item }
                                            val direct = s.isResumeRow || s.isNextUpRow || settings.okAction == "play"
                                            if (top && i < 10) TopTenCard(i + 1, item, { openItem(nav, item, direct) }, Modifier.focusRequester(fr), onFocus, onMenu)
                                            else if (posters) PosterCard(item, { openItem(nav, item, direct) }, Modifier.focusRequester(fr), onMenu, onFocus,
                                                onPlay = { nav.go(Route.Player(PlayRequest(item.playTarget))) })
                                            else TitleCard(
                                                item,
                                                onClick = { openItem(nav, item, direct) },
                                                showProgress = s.isResumeRow || runs,
                                                modifier = Modifier.focusRequester(fr),
                                                onFocus = onFocus, onMenu = onMenu,
                                                onPlay = { nav.go(Route.Player(PlayRequest(item.playTarget))) },
                                            )
                                            // Pending until the card holds focus: a page still folding away above may hold it for some frames more.
                                            if (restorePending && key == focusKey) LaunchedEffect(Unit) { if (fr.focusSoon()) restorePending = false }
                                        }
                                        // One title on its own: its story stands beside the card, where the row would lie empty.
                                        if (all == null && !top && !posters && s.items.size == 1) item(key = "words") { if (s.id == NEXT_FILM_ROW) RoadWords(s.items[0]) else AloneWords(s.items[0], story = focusKey != "${s.id}|${s.items[0].id}") }
                                        if (all != null) item(key = SEE_ALL_KEY) {
                                            val key = "${s.id}|$SEE_ALL_KEY"
                                            val fr = remember { FocusRequester() }
                                            DisposableEffect(key) { cardFocus[key] = fr; onDispose { if (cardFocus[key] === fr) cardFocus.remove(key) } }
                                            SeeAllTile(all.first.count, s.title, if (posters || top) G.posterW else G.cardW, if (posters || top) G.posterH else G.cardH, Modifier.focusRequester(fr),
                                                onFocus = { if (it) { focused = null; tile = null; focusKey = key; focusAt = s.id to s.items.size } }) { nav.go(seeAllRoute(all.second, settings)) }
                                            if (restorePending && key == focusKey) LaunchedEffect(Unit) { restorePending = false; fr.focusSoon() }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    midStrips.filter { it.after >= rows.size || it.after <= 0 }.forEach { m -> item(key = "strip:${m.key}") { CompositionLocalProvider(LocalBringIntoViewSpec provides pivotCards) { m.content(stripRestore, stripCall(m)) } } }
                }
            }
            val m = menu
            ActionPanel(m?.second, m?.let { (row, item) ->
                cardActions(item, row, graph.catalog, nav, scope, hide = { hidden = hidden + it }, refresh = refresh, canClearProgress = graph.features.clearProgress, unhide = { k ->
                    hidden = hidden - k
                    // Undo puts the card back under the hand it left.
                    val home = if (k.startsWith("*|")) row?.let { "${it.id}|${item.id}" } else k
                    if (home != null) scope.launch {
                        repeat(4) { androidx.compose.runtime.withFrameNanos { } }
                        val rowAt = rows.indexOfFirst { r -> home.startsWith("${r.id}|") }
                        if (rowAt >= 0) list.animateScrollToItem(rowAt + 1 + (if (strip != null) 1 else 0) + midStrips.count { it.after in 1..rowAt && it.after < rows.size })
                        else if (featured != null && home.endsWith("|${featured.id}")) { list.animateScrollToItem(0); playFocus.focusSoon(); return@launch }
                        androidx.compose.runtime.withFrameNanos { }
                        cardFocus[home]?.focusSoon()
                    }
                }) +
                    if (row?.id == NEXT_FILM_ROW) nextFilmActions(item, graph, nav) { hidden = hidden + "${row.id}|${item.id}" } else emptyList()
            }.orEmpty()) { menu = null }
        }
    }
    LaunchedEffect(Unit) { if (focusKey == null) { delay(16); if (startFocus?.focusSoon() != true && billFocus[billAt]?.focusSoon() != true) playFocus.focusSoon(); restorePending = false } }
    // Back from a title whose card has left its row (finished, hidden as watched, a row refreshed while away):
    // focus goes to the same title in another row, else its neighbour, else Play. Never nowhere, where the
    // next key press would land in the side rail.
    LaunchedEffect(Unit) {
        val k = focusKey ?: return@LaunchedEffect
        repeat(6) { androidx.compose.runtime.withFrameNanos { } }
        if (!restorePending) return@LaunchedEffect
        // The card is there and has not taken focus: the title page closing above still holds it. On the device the
        // one try made then failed, focus fell to the hero and the place was forgotten. Ask until the card has it.
        val until = android.os.SystemClock.uptimeMillis() + RESTORE_MS
        while (restorePending && android.os.SystemClock.uptimeMillis() < until) {
            val fr = cardFocus[k] ?: break
            if (fr.focusSoon()) { restorePending = false; return@LaunchedEffect }
            delay(80)
        }
        if (!restorePending) return@LaunchedEffect
        restorePending = false
        // A tile of the strip that has gone: Play takes focus.
        if (k.startsWith(STRIP_KEY)) { focusKey = null; playFocus.focusSoon(); return@LaunchedEffect }
        val target = restoreTarget(rows, k, focusAt)
        if (target == null) { focusKey = null; list.scrollToItem(0); playFocus.focusSoon(); return@LaunchedEffect }
        val (rowAt, cardAt) = target
        val row = rows[rowAt]
        val key = "${row.id}|${row.items[cardAt].id}"
        focusKey = key
        // The billboard, the top strip, and the strips set before this row all sit above it.
        list.scrollToItem(rowAt + 1 + (if (strip != null) 1 else 0) + midStrips.count { it.after in 1..rowAt && it.after < rows.size })
        androidx.compose.runtime.withFrameNanos { }
        rowStates[row.id]?.scrollToItem(cardAt)
        androidx.compose.runtime.withFrameNanos { }
        cardFocus[key]?.focusSoon() ?: playFocus.focusSoon()
    }
}

/** A row of tiles set between a page's rows of titles: after [after] of them. [key] is its own on the page. */
class MidStrip(val after: Int, val key: String,
    /** What the top of the page shows for the tile named: its own film, or else its own words on a quiet ground. */
    val leads: (String) -> StripLead? = { null }, val content: @Composable (restore: String?, onTile: (String) -> Unit) -> Unit)

/** What a tile of a strip says at the top of the page: the [film] it leads to, or its [name] and [line] where it leads to none. */
class StripLead(val film: Item?, val name: String, val line: String)

/** The focus key of a row's "See all" tile, in place of a title's id. */
const val SEE_ALL_KEY = "see-all"

/** Starts the focus key of a tile in a page's strip. No row id starts this way. */
const val STRIP_KEY = "strip|"

/** What Your next film adds to a card's menu: open the saga's road, or drop the saga from the row. */
fun nextFilmActions(item: Item, graph: app.aurora.tv.Graph, nav: Navigator, hide: () -> Unit): List<app.aurora.tv.ui.components.MenuAction> {
    val offer = app.aurora.silo.lounge.NextFilms.sagaOf(app.aurora.silo.lounge.NextFilms.offers(graph.lounge.roadsNow().orEmpty()), item.id) ?: return emptyList()
    return listOf(
        app.aurora.tv.ui.components.MenuAction("See the ${offer.saga.name} road", Icons.arrowRight) { nav.go(Route.Saga(offer.saga.id)) },
        // Stays away until another of the saga's films is watched: the count it was dropped at is kept.
        app.aurora.tv.ui.components.MenuAction("Drop from Your next film", Icons.close) {
            graph.settings.nextFilmDropped = app.aurora.silo.lounge.NextFilms.drop(graph.settings.nextFilmDropped, offer.saga.id, offer.watched)
            hide()
            Toast.show("Dropped. ${offer.saga.name} comes back when you watch another of its films.")
        },
    )
}

/**
 * Where focus goes on return to a rows page: the card [key] names, else the same title in any row,
 * else the card now at the old place in the old row. Row and card positions, or null for Play.
 */
internal fun restoreTarget(rows: List<HomeSection>, key: String, at: Pair<String, Int>?): Pair<Int, Int>? {
    rows.forEachIndexed { ri, r -> r.items.forEachIndexed { ci, it -> if ("${r.id}|${it.id}" == key) return ri to ci } }
    val id = key.substringAfterLast('|')
    rows.forEachIndexed { ri, r -> r.items.forEachIndexed { ci, it -> if (it.id == id) return ri to ci } }
    val (rowId, pos) = at ?: return null
    val ri = rows.indexOfFirst { it.id == rowId && it.items.isNotEmpty() }
    if (ri < 0) return null
    return ri to pos.coerceIn(0, rows[ri].items.lastIndex)
}

@Composable
internal fun RowsSkeleton() {
    Column(Modifier.fillMaxSize().padding(top = ROWS_TOP - 190.dp, start = G.contentX)) {
        Skeleton(Modifier.size(300.dp, 70.dp))
        Gap(h = 12.dp)
        Skeleton(Modifier.size(260.dp, 14.dp))
        Gap(h = 8.dp)
        Skeleton(Modifier.size(380.dp, 14.dp))
        Gap(h = 8.dp)
        Skeleton(Modifier.size(340.dp, 14.dp))
        Gap(h = 64.dp)
        repeat(2) {
            Skeleton(Modifier.size(160.dp, 16.dp))
            Gap(h = 8.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(G.cardGap)) { repeat(6) { Skeleton(Modifier.size(G.cardW, G.cardH)) } }
            Gap(h = 24.dp)
        }
    }
}

/** "Showing Home as of 20:10", or null while the server answers. */
@Composable
private fun staleWords(loader: app.aurora.tv.ui.components.Loader<*>, page: String): String? {
    // A kept page asks again by itself every half minute until the server is back.
    LaunchedEffect(loader.stale) { while (loader.stale != null) { delay(STALE_ASK_MS); loader.retry() } }
    if (loader.stale == null) return null
    val at = loader.readAt.takeIf { it > 0 }
    return if (at != null) "Can’t reach your server. $page as of ${wallClock(at / 1000)}" else "Can’t reach your server. $page from last time"
}

private const val STALE_ASK_MS = 30_000L

/** A kept page says so in one line, with the way to ask again beside it. */
@Composable
private fun StaleLine(text: String, modifier: Modifier, retry: () -> Unit) {
    app.aurora.tv.ui.components.OnBill {
        Row(modifier.height(34.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.info, 16.dp, app.aurora.tv.ui.components.billDim()); Gap(w = 8.dp)
            T(text, Type.meta, color = app.aurora.tv.ui.components.billDim(), maxLines = 1, shadow = !app.aurora.tv.ui.components.LocalPaper.current)
            WordDoor("Try again", onClick = retry)
        }
    }
}

// ---------------------------------------------------------------- Tabs

@Composable
private fun HomeTab() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val homeKey = graph.store.profile?.id to graph.demo
    // The disk copy is read once per profile, not on every recomposition. Graph warms it at launch.
    // Composition never reads the disk: Graph warms the saved Home on a background thread at launch.
    val cached = remember(homeKey) { graph.memoryHome() }
    val loader = rememberLoader(homeKey, initial = cached) {
        graph.catalog.home().also { graph.saveHome(it) }
    }
    // Learn the profile's taste in the background: match lines and Because You Watched rows appear once it's ready.
    LaunchedEffect(graph.store.profile?.id to graph.demo) { runCatching { graph.discovery() } }
    // Silo's own per-profile rows, built from what the whole household watches. Empty on servers without them.
    LaunchedEffect(graph.homeTick) { if (graph.homeTick > 0) loader.retry() }
    // A new profile: Silo knows nothing of its taste yet, so offer the picker on Home.
    val cold by androidx.compose.runtime.produceState(false, homeKey, graph.homeTick) { value = runCatching { graph.catalog.isColdProfile() }.getOrDefault(false) }
    // The picker opens by itself once for a new profile. After that it waits behind a button on Home and in Settings.
    LaunchedEffect(cold) {
        if (cold && !graph.settings.tasteAsked && !graph.kids && !graph.settings.simpleMode) { graph.settings.tasteAsked = true; nav.go(Route.TasteSeed) }
    }
    // Kept like the rows below, so Back to Home finds them in place. Without that, Home stood without them for a moment, and focus
    // left on one of their cards went to the same title in another row.
    val forYouKey = "home-for-you|$homeKey|${graph.kids}"
    val forYou = rememberLoader(forYouKey, initial = RowsMemo.last<List<app.aurora.silo.RecommendationRow>>(forYouKey)) {
        graph.catalog.forYouRows().also { RowsMemo.put(forYouKey, it) }
    }
    // "Your next film": the saga roads, read in the background and kept, so Back to Home finds the row in place.
    val nextOn = graph.settings.nextFilmRow
    val roadsKey = "home-roads|$homeKey"
    val roads by androidx.compose.runtime.produceState(if (nextOn) graph.lounge.roadsNow() ?: RowsMemo.get<List<app.aurora.silo.discover.SagaRoad>>(roadsKey).orEmpty() else emptyList(), homeKey, graph.homeTick, nextOn) {
        if (!nextOn) { value = emptyList(); return@produceState }
        runCatching { graph.lounge.roads() }.onSuccess { value = it; RowsMemo.put(roadsKey, it) }
    }
    // Rows the profile made itself, each filled by its own query.
    val ownSaved = graph.settings.ownRows
    val ownKey = "home-own|$homeKey|$ownSaved"
    val own by androidx.compose.runtime.produceState(RowsMemo.get<List<HomeSection>>(ownKey).orEmpty(), homeKey, graph.homeTick, ownSaved) {
        if (ownSaved.isEmpty()) { value = emptyList(); return@produceState }
        runCatching { loadOwnRows(graph, ownSaved) }.onSuccess { value = it; RowsMemo.put(ownKey, it) }
    }
    // Tonight's programme: the Lounge's own things, read in the background and kept, as the saga roads are.
    val tonightOn = graph.settings.tonightStrip
    val day = app.aurora.tv.ui.theme.Today.date
    val tonightKey = "home-tonight|$homeKey|$day"
    val tonight by androidx.compose.runtime.produceState(if (tonightOn) RowsMemo.get<TonightFacts>(tonightKey) else null, homeKey, graph.homeTick, tonightOn, day) {
        if (!tonightOn) { value = null; return@produceState }
        runCatching { tonightFacts(graph) }.onSuccess { value = it; RowsMemo.put(tonightKey, it) }
    }
    // The providers stand as they last did, and are read anew behind that.
    val providersOn = graph.settings.providerRow
    val providers by androidx.compose.runtime.produceState(if (providersOn) graph.providers.last() else emptyList(), homeKey, graph.homeTick, providersOn) {
        if (!providersOn) { value = emptyList(); return@produceState }
        value = graph.providers.last()
        runCatching { graph.providers.all() }.onSuccess { value = it }
    }
    when (val l = loader.load) {
        Load.Loading -> RowsSkeleton()
        is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
        is Load.Ready -> {
            val merge = graph.settings.mergeRows
            val d = if (graph.settings.recsOnHome) graph.discoveryState.value else null
            val server = (forYou.load as? Load.Ready)?.value.orEmpty().takeIf { graph.settings.recsOnHome }.orEmpty()
            val apart = graph.settings.foreignApart
            val base = remember(l.value, merge, d, server, apart) {
                tidyHome(l.value).let { s -> if (d != null) withRecommendations(s, d, apart) else s }.let { s -> withServerRows(s, server) }
                    .let { s -> withoutForeign(s, apart) }
            }
            // Home opens on the title in progress, Resume in focus: most evenings start by carrying on.
            // With nothing in progress, or when the profile prefers it, the billboard is the server's pick.
            // Rows added below never take it over.
            val opens = graph.settings.homeOpens
            val featured = remember(base, opens) { (if (opens == "resume") resumeLead(base) else null) ?: featuredOf(base) }
            val dropped = graph.settings.nextFilmDropped
            val sections = remember(base, roads, dropped, own) {
                withRowsAfterResume(base, listOfNotNull(nextFilmRow(app.aurora.silo.lounge.NextFilms.offers(roads, dropped))) + own)
            }.let { rows -> withOnThisDay(rows) }
            if (sections.all { it.items.isEmpty() }) app.aurora.tv.ui.components.EmptySpot("Nothing here yet", "Add films and series to Silo and they will show up here.", app.aurora.tv.ui.components.Icons.film, "Look again", grab = false) { loader.retry() }
            else {
                val bill = remember(tonight, day) { tonight?.let { tonightBill(it, day, app.aurora.tv.ui.theme.Today.time) }.orEmpty() }
                // Pictures for the tiles that own none: from the foot of the page, so none stands twice on one screen.
                val pool = remember(sections) { sections.filter { !it.isResumeRow && !it.isNextUpRow }.asReversed().flatMap { it.items.asReversed() }.mapNotNull { if (it.isEpisode) null else it.backdropUrl }.distinct().take(24) }
                // Under the rows that carry on, so what was in progress stays first.
                val lead = sections.takeWhile { it.isResumeRow || it.isNextUpRow }.count { it.items.isNotEmpty() }.coerceAtLeast(1)
                // Speed on this Fire TV: the first time Home shows its rows ends the cold start.
                LaunchedEffect(Unit) { androidx.compose.runtime.withFrameNanos { }; app.aurora.tv.Pulse.homeReady() }
                // Whole, with the title the billboard shows at its head: the row is where people look for what they watch.
                RowsPage(sections, featured, "home", loader::retry, shelf = remember(sections, graph.settings.posterShelf) { shelfRow(sections).takeIf { graph.settings.posterShelf } }, browse = {
                    // Straight to everything (0.47), as quiet words along the top: one Up from Play.
                    WordDoor("All films") { nav.openLibrary(Tab.Films, LibraryTabs.ALL) }
                    WordDoor("All series") { nav.openLibrary(Tab.Series, LibraryTabs.ALL) }
                    WordDoor("Categories") { nav.go(Route.Categories()) }
                    WordDoor("Can’t decide?") { nav.go(Route.WatchTonight) }
                    if (cold) WordDoor("Tell us what you like") { nav.go(Route.TasteSeed) }
                }, notice = staleWords(loader, "Home"), midStrips = listOfNotNull(providers.takeIf { it.isNotEmpty() }?.let { providerStrip(lead, it) { p -> nav.go(Route.Provider(p)) } }, if (bill.isEmpty()) null else MidStrip(lead, "tonight", leads = { k -> bill.firstOrNull { it.key == k }?.let { StripLead(it.film, it.name, it.line) } }) { restore, onTile ->
                    TonightStrip(bill, day, restore, onTile, pool) { nav.go(it.route) }
                }))
            }
        }
    }
}

/** A way into a page, as a bare word: white in focus, quiet over the picture at rest. */
@Composable
fun WordDoor(text: String, modifier: Modifier = Modifier, on: Boolean = false, fr: FocusRequester? = null, spoken: String? = null, trail: (@Composable (Color) -> Unit)? = null, onClick: () -> Unit) {
    Focusable(onClick, modifier, shape = CircleShape, scale = 1.04f, ring = false, focusRequester = fr, label = spoken ?: text) { f ->
        Row(Modifier.turned(if (f) G.focus else Color.Transparent).height(34.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            val c = when { f -> G.onFocus; on -> inkHere(); else -> inkDimHere() }
            T(text, if (on) Type.label else Type.meta, color = c, maxLines = 1, shadow = !f && (LocalOnArt.current || !app.aurora.tv.ui.theme.Look.now.spec.light))
            trail?.invoke(c)
        }
    }
}

/**
 * Silo's For You rows after the rows that resume playback and the first row after them,
 * skipping any whose name Home already shows.
 */
fun withServerRows(sections: List<HomeSection>, rows: List<app.aurora.silo.RecommendationRow>): List<HomeSection> {
    if (rows.isEmpty()) return sections
    val names = sections.map { it.title.lowercase() }.toSet()
    val extra = rows.filter { it.items.isNotEmpty() && it.title.lowercase() !in names }
        .mapIndexed { i, r -> HomeSection("silo-fy-$i", r.title, "recommendation_${r.type}", items = r.items) }
    val firstOther = sections.indexOfFirst { !it.isResumeRow && !it.isNextUpRow }
    val at = if (firstOther < 0) sections.size else firstOther + 1
    return sections.take(at) + extra + sections.drop(at)
}

/**
 * Continue Watching and Next Up as one row in the first one's place: titles
 * in progress first, then next episodes, one card per series.
 */
fun mergeResumeRows(sections: List<HomeSection>): List<HomeSection> {
    val cw = sections.firstOrNull { it.isResumeRow && !it.isNextUpRow } ?: return sections
    val nu = sections.firstOrNull { it.isNextUpRow } ?: return sections
    val items = (Continue.recentFirst(cw.items) + nu.items).distinctBy { it.seriesId ?: it.id }
    val merged = cw.copy(id = app.aurora.tv.ui.components.MERGED_ROW, title = cw.title.ifBlank { "Continue Watching" }, items = items)
    return sections.mapNotNull { s -> when (s) { cw -> merged; nu -> null; else -> s } }
}

/** The title to carry on with: the first of the rows that resume, which the server lists most recent first. */
/** The title watched last, film or series: Home splits them into two rows, the billboard follows the evening. */
fun resumeLead(sections: List<HomeSection>): Item? {
    val rows = sections.filter { (it.isResumeRow || it.isNextUpRow) && it.items.isNotEmpty() }
    return rows.flatMap { it.items }.filter { !it.progressUpdatedAt.isNullOrBlank() }.maxByOrNull { it.progressUpdatedAt.orEmpty() }
        ?: rows.firstOrNull()?.items?.first()
}

fun featuredOf(sections: List<HomeSection>): Item? =
    sections.firstOrNull { it.featured && it.items.isNotEmpty() }?.items?.first()
        ?: sections.firstOrNull { !it.isResumeRow && it.items.isNotEmpty() }?.items?.first()
        ?: sections.firstOrNull { it.items.isNotEmpty() }?.items?.first()

/**
 * What a first library load is doing. A big library takes a while the first time; after
 * that the saved copy opens these pages at once and refreshes in the background.
 */
@Composable
fun LibraryProgress(modifier: Modifier = Modifier) {
    val n = LocalGraph.current.discoveryProgress.intValue
    Column(modifier.widthIn(max = 640.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        T(if (n > 0) "Loading your newest titles: ${"%,d".format(n)} so far" else "Loading your newest titles…", Type.label, align = TextAlign.Center)
        T("After the first time this page opens straight away.", Type.meta, align = TextAlign.Center)
    }
}

/** One built page of Films or Series: its rows, and the genre and decade strips above them. */
class LibraryPage(val rows: List<HomeSection>, val doors: LibraryDoors?)

/**
 * Films or Series. A strip of tabs runs across the top, as Jellyfin and Plex draw it: Home holds the
 * rows built from the library's own genres, moods, decades and scores; Continue, Upcoming, For you,
 * Best of, Unwatched, My List and All open in place under the strip; Genres opens a list; Networks,
 * Studios, people and Categories open their own pages.
 */
@Composable
private fun LibraryTab(kind: String) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val word = if (kind == "movies") "Films" else "Series"
    val type = if (kind == "movies") "movie" else "series"
    // The open tab. Kept with the page, so Back from a title opened under Continue finds Continue.
    var tab by rememberSaveable(kind) { mutableStateOf(LibraryTabs.HOME) }
    // The tab that opened another page, or was just chosen. Focus goes back to it, not to Play.
    var away by rememberSaveable(kind) { mutableStateOf<String?>(null) }
    val tabBack = remember { FocusRequester() }
    // A tab chosen with OK keeps focus on the strip while the grid below changes.
    var picked by remember { mutableStateOf(false) }
    // The return is paid once: a later visit opens on Play again.
    LaunchedEffect(away) { if (away != null) { delay(900); away = null } }
    val window = graph.settings.newWindowDays
    // A built page is kept for five minutes after it leaves the screen: switching tabs, or Back from a title, shows it at once.
    // Rows and strips are kept as one, so the strips never leave a page whose rows stay.
    val apart = graph.settings.foreignApart
    val memoKey = "$kind|${graph.demo}|$window|${graph.store.profile?.id}|$apart"
    val loader = rememberLoader(Triple(kind, graph.demo, window) to (graph.store.profile?.id to apart), initial = RowsMemo.get<LibraryPage>(memoKey) ?: RowsMemo.last(memoKey)) {
        RowsMemo.get<LibraryPage>(memoKey) ?: kotlinx.coroutines.coroutineScope {
            val fresh = async { serverRows(graph.catalog, kind, apart) }
            // Genres and decades for the strips at the top, asked while the rows are built.
            val doors = async { runCatching { libraryDoors(graph, type, apart) }.getOrNull() }
            // When each film was last watched, for the order of Continue Watching.
            val book = async { Continue.book(graph.catalog) }
            val rows = libraryHomeRows(graph.discovery(), kind, fresh.await(), apart, book.await())
            LibraryPage(rows, doors.await())
        }.also { RowsMemo.put(memoKey, it) }
    }
    // The five minutes count from when the page was last on screen: a title opened from a page
    // that had been up for six still finds it on Back.
    androidx.compose.runtime.DisposableEffect(memoKey) { onDispose { RowsMemo.seen(memoKey) } }
    // Sagas, directors, studios or networks for the strips under the rows, read in the background and kept.
    val waysKey = "lib-ways|$kind|${graph.demo}|${graph.store.profile?.id}|${graph.kids}"
    val ways by androidx.compose.runtime.produceState(RowsMemo.get<LibraryWays>(waysKey) ?: RowsMemo.last<LibraryWays>(waysKey) ?: LibraryWays(), waysKey, graph.homeTick) {
        runCatching { libraryWays(graph, kind) }.onSuccess { value = it; RowsMemo.put(waysKey, it) }
    }
    // A child's Films and Series hold what the Kids page holds for everyone else: who made them, and the worlds they play in.
    val childs = if (graph.kids) kidsMidStrips(type, word) else emptyList()
    var genres by remember { mutableStateOf(false) }
    val facets = rememberLoader(type to graph.demo) { graph.catalog.facets(type) }
    val tabs = remember(kind, graph.kids) { LibraryTabs.of(kind, graph.kids) }
    val choose: (LibraryTabs.Tab) -> Unit = { t ->
        when (t.opens) {
            LibraryTabs.Opens.Rows, LibraryTabs.Opens.InPlace -> if (t.id != tab) { picked = true; away = t.id; tab = t.id }
            LibraryTabs.Opens.List -> genres = true
            LibraryTabs.Opens.Page -> {
                away = t.id
                when (t.id) {
                    // HBO, the BBC, Netflix and the rest: every channel and service the server holds series from.
                    LibraryTabs.NETWORKS -> nav.go(Route.Networks)
                    // A24, Warner, Pixar and the rest, and the film-makers behind them.
                    LibraryTabs.STUDIOS -> nav.go(Route.Studios)
                    LibraryTabs.DIRECTORS -> nav.go(Route.Directors)
                    LibraryTabs.ACTORS -> nav.go(Route.Actors)
                    // Every Best Picture winner as one road: on the server, watched, missing.
                    LibraryTabs.BEST_PICTURE -> nav.go(Route.Saga(app.aurora.silo.discover.Awards.BEST_PICTURE))
                    // Every franchise on the server as a road map.
                    LibraryTabs.SAGAS -> nav.go(Route.Sagas)
                    // Every list in the library: channels, stories, countries, critics, decades.
                    else -> nav.go(Route.Categories(kind))
                }
            }
        }
    }
    val strip: @Composable () -> Unit = { TabStrip(tabs, tab, away, tabBack, choose) }
    val toHome = { picked = true; away = LibraryTabs.HOME; tab = LibraryTabs.HOME }
    // "All films" on Home opens this page on All.
    LaunchedEffect(nav.wantLibraryTab) { nav.wantLibraryTab?.let { want -> nav.wantLibraryTab = null; if (tabs.any { it.id == want }) { picked = true; away = want; tab = want } } }
    Box(Modifier.fillMaxSize()) {
        if (tab == LibraryTabs.HOME) when (val l = loader.load) {
            Load.Loading -> { RowsSkeleton(); LibraryProgress(Modifier.align(Alignment.BottomCenter).padding(bottom = 32.dp)) }
            is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
            is Load.Ready -> if (l.value.rows.isEmpty()) app.aurora.tv.ui.components.EmptySpot(if (kind == "movies") "No films yet" else "No series yet", "Add a ${if (kind == "movies") "film" else "series"} library in Silo to fill this page.", app.aurora.tv.ui.components.Icons.film, "Look again", grab = false) { RowsMemo.expire(); loader.retry() }
            else RowsPage(l.value.rows, featuredOf(l.value.rows), "lib:$kind", { RowsMemo.expire(); loader.retry() }, pageTitle = word,
                strip = l.value.doors?.genres?.takeIf { it.isNotEmpty() }?.let { g -> { restore, onTile -> DoorStrip("Genres", g, word, restore, onTile) { nav.go(it.target) } } },
                midStrips = childs + libraryMidStrips(kind, l.value.rows.size, l.value.doors?.decades.orEmpty(), ways, word, graph.kids),
                browse = strip, startFocus = tabBack.takeIf { away != null }, notice = staleWords(loader, word))
        } else {
            // The page's name and the same strip, then the tab's grid. Back returns to Home.
            val header: @Composable () -> Unit = {
                Row(Modifier.padding(start = G.contentX, bottom = 12.dp).endsRight(), verticalAlignment = Alignment.CenterVertically) {
                    T(word, Type.page, shadow = !app.aurora.tv.ui.theme.Look.now.spec.light); Gap(w = 24.dp); strip()
                }
            }
            if (tab == LibraryTabs.ALL) LibraryGrid(kind, onBack = toHome, header = header)
            else {
                androidx.activity.compose.BackHandler(enabled = FocusTrail.panels == 0) { toHome() }
                Column(Modifier.fillMaxSize().padding(top = app.aurora.tv.ui.components.topWords())) {
                    header()
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        when (tab) {
                            LibraryTabs.UPCOMING -> ComingUpTab(kind = kind, heading = false)
                            LibraryTabs.FOR_YOU -> ForYouGrid(kind)
                            LibraryTabs.CONTINUE -> ContinueGrid(kind)
                            else -> TabGrid(kind, tab)
                        }
                    }
                }
            }
            if (picked) LaunchedEffect(tab) { tabBack.focusSoon() }
        }
        // Netflix-style: Genres opens a list right here; a pick opens that genre's grid.
        val names = (facets.load as? Load.Ready)?.value?.genres.orEmpty()
        OptionPanel(if (genres) "$word by genre" else null, listOf("" to "Every genre, with filters") + names.map { it to it }, null, onPick = { g ->
            nav.go(Route.Browse(BrowseFilter(type = type, genre = g.ifBlank { null })))
        }) { genres = false }
    }
}

/**
 * The tabs across the top of Films and Series, as bare words: the open one is bright, the
 * focused one white. A long strip scrolls with focus. [focusOn] names the tab that takes
 * [requester], so focus returns to the tab that was chosen or that opened another page.
 */
@Composable
fun TabStrip(tabs: List<LibraryTabs.Tab>, current: String, focusOn: String?, requester: FocusRequester, onPick: (LibraryTabs.Tab) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).endsRight(), horizontalArrangement = Arrangement.spacedBy(0.dp), verticalAlignment = Alignment.CenterVertically) {
        tabs.forEach { t ->
            val on = t.id == current
            WordDoor(t.label, on = on, fr = requester.takeIf { t.id == (focusOn ?: current) }, spoken = if (on) "${t.label}, selected" else t.label,
                trail = if (t.opens == LibraryTabs.Opens.List) { c -> Gap(w = 4.dp); Icon(Icons.chevronDown, 12.dp, c) } else null) { onPick(t) }
        }
    }
}

/** A tab with nothing to show yet, and the way to what the library does hold. */
@Composable
private fun EmptyTab(kind: String, id: String) {
    val nav = LocalNav.current
    val (head, line) = LibraryTabs.empty(kind, id)
    app.aurora.tv.ui.components.EmptySpot(head, line, if (kind == "movies") Icons.film else Icons.tv, if (kind == "movies") "All films" else "All series", grab = false) { nav.wantLibraryTab = LibraryTabs.ALL }
}

/** Continue: every title started, the one watched last first. */
@Composable
private fun ContinueGrid(kind: String) {
    val graph = LocalGraph.current
    // Asked again after each playback: what you watched last moves to the front.
    val loader = rememberLoader(Triple("continue-$kind", graph.demo, graph.store.profile?.id)) { Continue.titles(graph.catalog, kind) }
    val tickAtOpen = remember { graph.homeTick }
    LaunchedEffect(graph.homeTick) { if (graph.homeTick != tickAtOpen) loader.retry() }
    when (val l = loader.load) {
        Load.Loading -> Box(Modifier.padding(start = G.contentX, top = 32.dp)) { Spinner(28.dp) }
        is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
        is Load.Ready -> if (l.value.isEmpty()) EmptyTab(kind, LibraryTabs.CONTINUE)
            else PosterGrid(null, l.value, { loader.retry() }, topPad = 0.dp, caption = { tabCaption(it, LibraryTabs.CONTINUE) })
    }
}

/** An in-place tab answered by Silo across the whole server: Best of, Unwatched, My List. */
@Composable
private fun TabGrid(kind: String, id: String) {
    val graph = LocalGraph.current
    val ask = LibraryTabs.ask(kind, id) ?: return
    val apart = graph.settings.foreignApart
    val q = CatalogQuery(type = if (kind == "movies") "movie" else "series", rules = ask.rules, sort = ask.sort, desc = ask.desc, limit = GRID_PAGE)
        .let { if (ask.englishOnly) it.englishOnly(apart) else it }
    // Best of with no IMDb scores on the server asks by TMDB score instead (0.47).
    val loader = rememberLoader(Triple(kind, id, graph.demo to apart)) {
        val first = graph.catalog.query(q)
        if (first.items.isNotEmpty() || id != LibraryTabs.BEST) q to first
        else LibraryTabs.bestByTmdb(kind).let { b -> q.copy(rules = q.rules.filter { it.field != "rating_imdb" } + b.rules, sort = b.sort, desc = b.desc).let { q2 -> q2 to graph.catalog.query(q2) } }
    }
    when (val l = loader.load) {
        Load.Loading -> Box(Modifier.padding(start = G.contentX, top = 32.dp)) { Spinner(28.dp) }
        is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
        is Load.Ready -> if (l.value.second.items.isEmpty()) EmptyTab(kind, id) else {
            val (asked, page) = l.value
            val paged = rememberPaged("tab|$kind|$id|$apart|${asked.sort}", page) { c -> graph.catalog.query(asked.copy(cursor = c)) }
            PosterGrid(null, paged.items, { PagedCache.clear(); loader.retry() }, topPad = 0.dp, caption = { tabCaption(it, id) }, onNearEnd = paged::more)
        }
    }
}

/** For you: the titles your taste ranks highest, varied, foreign-language titles apart when they live apart. */
@Composable
private fun ForYouGrid(kind: String) {
    val graph = LocalGraph.current
    val apart = graph.settings.foreignApart
    val loader = rememberLoader(Triple(kind, graph.demo, graph.store.profile?.id to apart)) {
        val d = graph.discovery()
        d.taste to d.taste.topPicks(kind, 60).filter { !apart || !it.isForeign }
    }
    when (val l = loader.load) {
        Load.Loading -> Box(Modifier.padding(start = G.contentX, top = 32.dp)) { Spinner(28.dp) }
        is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
        is Load.Ready -> {
            val (taste, items) = l.value
            if (items.isEmpty()) EmptyTab(kind, LibraryTabs.FOR_YOU)
            else PosterGrid(null, items, { graph.forgetDiscovery(); loader.retry() }, topPad = 0.dp, caption = { taste.match(it)?.let { m -> "$m% match" } })
        }
    }
}

/** The line under a poster in a tab's grid: what the tab is about. */
private fun tabCaption(item: Item, id: String): String? = when (id) {
    LibraryTabs.CONTINUE -> if (item.isSeries) LibraryTabs.unwatchedCount(item)?.let { if (it == 1) "1 episode to go" else "$it episodes to go" }
        else if (item.resumeSeconds > 0 && item.totalSeconds > 0) "${(item.resumeSeconds * 100 / item.totalSeconds).toInt()}% watched" else null
    LibraryTabs.BEST -> listOfNotNull(item.ratingRtCritic?.takeIf { !item.isSeries }?.let { "$it%" }, item.ratingImdb?.let { "IMDb $it" }).joinToString("  ·  ")
        .ifEmpty { item.ratingTmdb?.let { "TMDB " + String.format(java.util.Locale.ROOT, "%.1f", it) } }
    LibraryTabs.UNWATCHED -> item.addedAt?.let { "Added " + shortDate(it) }
    else -> null
}

/** Films and Series rows, kept briefly so a tab switch doesn't rebuild them. */
object RowsMemo {
    private class Kept(val at: Long, val v: Any)
    private val map = HashMap<String, Kept>()
    /** The time, in milliseconds. A test moves it on. */
    @Volatile var clock: () -> Long = System::currentTimeMillis
    /** The page kept under [key], while it is fresh: seen in the last five minutes and not marked out of date. */
    @Suppress("UNCHECKED_CAST")
    @Synchronized fun <T> get(key: String): T? = map[key]?.takeIf { it.at > 0 && clock() - it.at < 5 * 60_000L }?.v as T?
    /**
     * The page last kept under [key], however old. A page opens on this at once and reads a
     * fresh one behind it, so Back from a title never finds an empty page with focus in the
     * side rail, whatever went out of date while the title was open.
     */
    @Suppress("UNCHECKED_CAST")
    @Synchronized fun <T> last(key: String): T? = map[key]?.v as T?
    @Synchronized fun put(key: String, v: Any) { map[key] = Kept(clock(), v) }
    /** The page under [key] was on screen until now: its five minutes start again. */
    @Synchronized fun seen(key: String) { map[key]?.let { if (it.at > 0) map[key] = Kept(clock(), it.v) } }
    /** Every kept page is out of date: taste, a setting or a refresh changed what the server would say. */
    @Synchronized fun expire() { for (k in map.keys.toList()) map[k] = Kept(0, map.getValue(k).v) }
    /** Forgets every page outright: another profile, another server. */
    @Synchronized fun clear() = map.clear()
}

/**
 * Every film or series in one grid, with sorts such as Latest episode aired. Choosing the sort
 * already chosen turns it round: newest to oldest, highest to lowest. Filter opens the full
 * filter page with this grid's sort. Back returns to the rows.
 */
@Composable
private fun LibraryGrid(kind: String, onBack: () -> Unit, header: (@Composable () -> Unit)? = null) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val s = graph.settings
    val word = if (kind == "movies") "Films" else "Series"
    val type = if (kind == "movies") "movie" else "series"
    val scores = rememberScoreSorts(type)
    val more = moreScoreSorts(scores)
    val sorts = withScores(gridSorts(kind), scores) + more
    var readSoFar by remember { mutableStateOf(0) }
    var sort by rememberSaveable(kind) { mutableStateOf((if (kind == "movies") s.filmsSort else s.seriesSort).takeIf { v -> (gridSorts(kind) + more).any { it.first == v } } ?: sorts.first().first) }
    var flip by rememberSaveable(kind) { mutableStateOf(false) }
    // A score sort the server turns out to lack falls back to the first sort.
    // Only once the check is done, so a saved Tomatometer sort isn't lost while it runs.
    if (scores != null && sorts.none { it.first == sort }) sort = sorts.first().first
    val fr = remember { FocusRequester() }
    androidx.activity.compose.BackHandler(onBack = onBack)
    // A to Z: Silo's letter index gives where each letter starts, and the grid restarts there.
    var jump by rememberSaveable(kind) { mutableStateOf<Letter?>(null) }
    val gridFirst = remember { FocusRequester() }
    // Back after a jump returns to the start of the list before it leaves the grid.
    androidx.activity.compose.BackHandler(enabled = jump != null && FocusTrail.panels == 0) { jump = null }
    // The letters stand beside a list by name, where they say where you are. "Sort: Title" brings them.
    val byTitle = sort == "title"
    val letters = rememberLoader(Triple(kind, byTitle to flip, graph.demo to graph.settings.foreignApart)) { if (byTitle) graph.catalog.letters(gridQuery(kind, "title", flip, graph.settings.foreignApart)) else emptyList() }.load.let { (it as? Load.Ready)?.value }
    val loader = rememberLoader(Triple(kind, sort to flip, Triple(graph.demo, jump?.position, graph.settings.foreignApart))) {
        readSoFar = 0
        graph.titles(gridQuery(kind, sort, flip, graph.settings.foreignApart).copy(seek = jump?.position)) { readSoFar = it }
    }
    val scope = rememberCoroutineScope()
    // Shuffle a whole library: Silo picks, and nothing repeats until everything has played.
    // A child picks by eye: Silo's pick of a whole library is not theirs.
    val shuffleLibs = if ("library" in graph.features.shuffle && !graph.kids) {
        rememberLoader("libs" to graph.demo) { graph.catalog.libraries() }.load.let { (it as? Load.Ready)?.value.orEmpty() }.filter { matchesKind(it.type, kind) }
    } else emptyList()
    var pickLibrary by remember { mutableStateOf(false) }
    var sortOpen by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().padding(top = if (header != null) app.aurora.tv.ui.components.topWords() else G.safeTop + 8.dp)) {
        val count = (loader.load as? Load.Ready)?.let { titlesLabel(it.value.total ?: it.value.items.size) + (jump?.let { j -> ", from ${j.letter}" } ?: "") }
        if (header != null) header() else Row(Modifier.padding(start = G.contentX, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
            T("All $word", Type.page)
            count?.let { Gap(w = 12.dp); T(it, Type.meta, Modifier.padding(bottom = 4.dp)) }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = G.contentX, end = G.safeX, bottom = 8.dp).focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Filter and Shuffle lead the row. After the sorts they sat off the right edge, where few found them.
            Chip("Filter", icon = Icons.funnel) { nav.go(Route.Browse(BrowseFilter(type = type, sort = sort, flip = flip, title = "All $word"))) }
            if (shuffleLibs.isNotEmpty()) Chip("Shuffle", icon = Icons.shuffle) {
                if (shuffleLibs.size == 1) startShuffle(graph.catalog, nav, scope, "library", shuffleLibs[0].id) else pickLibrary = true
            }
            ChipRule()
            // One chip names the order and opens the list of orders. The chip beside it turns that order round.
            // Eight sort chips in a row ran off the right edge.
            Chip("Sort: " + sortName(sort, sorts), icon = Icons.chevronDown, focusRequester = fr) { sortOpen = true }
            if (sort != "random") directionLabels(sort).let { (usual, other) -> Chip(if (flip) other else usual, icon = Icons.sort) { flip = !flip; jump = null } }
            // Under the tab strip the count moves here, beside the sorts.
            if (header != null) count?.let { Box(Modifier.align(Alignment.CenterVertically).padding(start = 8.dp)) { T(it, Type.meta) } }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (val l = loader.load) {
                Load.Loading -> Centered {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Spinner(36.dp)
                        if (readSoFar > 0) { Gap(h = 16.dp); T("Reading scores: ${titlesLabel(readSoFar)} so far", Type.meta) }
                    }
                }
                is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
                is Load.Ready -> Row(Modifier.fillMaxSize()) {
                    val paged = rememberPaged("grid|$kind|$sort|$flip|${graph.settings.foreignApart}|${jump?.position ?: 0}", l.value) { c -> graph.catalog.query(gridQuery(kind, sort, flip, graph.settings.foreignApart).copy(cursor = c)) }
                    PosterGrid(null, paged.items, loader::retry, Modifier.weight(1f), topPad = 0.dp, firstFocus = gridFirst, caption = { app.aurora.silo.scoreLine(it, gridQuery(kind, sort)) ?: gridCaption(it, sort) }, onNearEnd = paged::more, more = paged,
                        total = (l.value.total ?: 0), before = jump?.position ?: 0)
                    if (!letters.isNullOrEmpty()) LetterRail(letters, current = jump?.letter ?: letters.first().letter) { picked ->
                        jump = picked.takeIf { it.position > 0 }
                    }
                    if (jump != null) LaunchedEffect(jump) { gridFirst.focusSoon() }
                }
            }
        }
    }
    OptionPanel(if (pickLibrary) "Shuffle which library?" else null, shuffleLibs.map { it.id to it.name }, null, { id ->
        startShuffle(graph.catalog, nav, scope, "library", id)
    }, ticks = false) { pickLibrary = false }
    OptionPanel(if (sortOpen) "Sort All $word by" else null, sorts.map { (k, label) -> k to if (k == "title") "Title" else label }, sort, { k ->
        if (k != sort) { sort = k; flip = false; jump = null; if (kind == "movies") s.filmsSort = k else s.seriesSort = k }
    }) { sortOpen = false }
    }
    // Under the tab strip, focus stays on the tab that opened the grid.
    if (header == null) LaunchedEffect(Unit) { fr.focusSoon() }
}

/**
 * The A to Z jump bar beside a title-sorted grid. Focus reaches it with Right
 * from the grid's last column and goes back with Left; the grid keeps first focus.
 */
@Composable
internal fun LetterRail(letters: List<Letter>, current: String?, enter: FocusRequester? = null, onPick: (Letter) -> Unit) {
    val state = rememberLazyListState()
    androidx.compose.foundation.lazy.LazyColumn(
        Modifier.width(40.dp).fillMaxHeight().padding(end = 8.dp).then(if (enter != null) Modifier.focusRequester(enter) else Modifier).focusRestorer(),
        state = state, contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(letters.size) { i ->
            val l = letters[i]
            val on = l.letter == current
            Focusable({ onPick(l) }, Modifier.size(32.dp, 26.dp), shape = RoundedCornerShape(G.rSmall), scale = 1.15f, ring = false,
                label = "Jump to ${if (l.letter == "#") "numbers and symbols" else l.letter}, ${titlesLabel(l.count)}") { f ->
                Box(Modifier.fillMaxSize().turned(if (f) G.focus else Color.Transparent), contentAlignment = Alignment.Center) {
                    T(l.letter, Type.label, color = when { f -> G.onFocus; on -> G.ink; else -> G.inkDim }, weight = if (on) FontWeight.Bold else null)
                }
            }
        }
    }
}

private fun gridQuery(kind: String, sort: String, flip: Boolean = false, foreignApart: Boolean = false) =
    CatalogQuery(type = if (kind == "movies") "movie" else "series", sort = sort, desc = sortDescending(sort, flip), limit = GRID_PAGE, scoreSort = app.aurora.silo.scoreSortOf(sort)).englishOnly(foreignApart)

/**
 * Grids show Silo's first 100 titles as soon as they arrive and fetch the next 100 straight away,
 * then keep one page ahead of the viewer, so scrolling never waits. 100 is Silo's largest page.
 */
const val GRID_PAGE = 100

/** How close to the end, in titles, focus comes before the next page is fetched: about a dozen rows. */
const val NEAR_END = 84

/** A list that grows page by page from Silo's cursors, starting on the second page at once. */
class Paged(first: ItemPage, private val scope: kotlinx.coroutines.CoroutineScope, private val fetch: suspend (String) -> ItemPage) {
    var items by mutableStateOf(first.items); private set
    private var cursor = first.page?.nextCursor
    private var hasMore = first.page?.hasMore == true && cursor != null
    private var busy = false
    /** The last page asked for did not come. The list says so at its end, with a way to ask again. */
    var failed by mutableStateOf(false); private set

    fun more() {
        val c = cursor
        if (!hasMore || busy || c == null) return
        busy = true; failed = false
        scope.launch {
            runCatching { fetch(c) }.onSuccess { p ->
                val seen = items.mapTo(HashSet()) { it.id }
                items = items + p.items.filter { it.id !in seen }
                cursor = p.page?.nextCursor
                hasMore = p.page?.hasMore == true && cursor != null && p.items.isNotEmpty()
            }.onFailure { e ->
                // Silo stopped taking this cursor (what the viewer may see changed): asking again gets the same answer.
                if (e is app.aurora.silo.SiloException && e.isStaleCursor) hasMore = false else failed = true
            }
            busy = false
        }
    }

    init { more() }
}

/**
 * A grid's pages, kept for a few minutes per query. Back from a title finds the same
 * 300 posters it left, not page one again, so focus can return to the poster you opened.
 */
@Composable
fun rememberPaged(key: String, first: ItemPage, fetch: suspend (String) -> ItemPage): Paged =
    remember(key, first) { PagedCache.get(key) ?: Paged(first, PagedCache.scope, fetch).also { PagedCache.put(key, it) } }

object PagedCache {
    val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate)
    private val map = object : LinkedHashMap<String, Pair<Long, Paged>>(8, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Pair<Long, Paged>>) = size > 6
    }
    fun get(key: String): Paged? = map[key]?.takeIf { System.currentTimeMillis() - it.first < 10 * 60_000L }?.second
    fun put(key: String, p: Paged) { map[key] = System.currentTimeMillis() to p }
    fun clear() = map.clear()
}

/** The line under a grid poster: what the chosen sort is about. */
private fun gridCaption(item: Item, sort: String): String? = when (sort) {
    "last_air_date", "latest_episode_added" -> (item.lastAirDate ?: item.firstAirDate)?.let { "Aired " + shortDate(it) }
    "release_date" -> (item.releaseDate ?: item.firstAirDate)?.let(::shortDate)
    "added_at" -> item.addedAt?.let { "Added " + shortDate(it) }
    "rating_imdb" -> item.ratingImdb?.let { "IMDb $it" }
    "rating_tmdb" -> item.ratingTmdb?.let { "TMDB $it" }
    "rating_rt_critic" -> item.ratingRtCritic?.let { "$it%" }
    "runtime" -> item.runtime?.let { "${it / 60}h ${it % 60}m".removePrefix("0h ") }
    else -> null
}

/** 2026-12-03 as "3 Dec", or "3 Dec 2024" when it isn't this year. */
fun shortDate(iso: String): String {
    val d = iso.take(10).split('-')
    if (d.size != 3) return iso
    val month = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec").getOrNull((d[1].toIntOrNull() ?: 0) - 1) ?: return iso
    val thisYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR).toString()
    return "${d[2].toIntOrNull() ?: d[2]} $month" + if (d[0] != thisYear) " ${d[0]}" else ""
}

fun matchesKind(type: String, kind: String): Boolean = when (kind) {
    "movies" -> type.contains("movie", true) || type.contains("film", true)
    else -> type.contains("series", true) || type.contains("show", true) || type.contains("tv", true)
}

/** My List as a dense poster grid with a sort that stays put. */
@Composable
private fun MyListTab() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    var sort by rememberSaveable { mutableStateOf("added") }
    // The order the saved titles were last in: the Saved chip comes back to it from Watched or Collections.
    var listSort by rememberSaveable { mutableStateOf("added") }
    // Only what is still to watch, in whatever order is chosen.
    var unseen by rememberSaveable { mutableStateOf(false) }
    var sortOpen by remember { mutableStateOf(false) }
    var tick by remember { mutableStateOf(0) }
    var open by remember { mutableStateOf<app.aurora.silo.RequestMedia?>(null) }
    val requestsOn = rememberLoader(graph.demo) { runCatching { graph.catalog.requestStatus().usable }.getOrDefault(false) }
    val showRequests = sort == "requests"
    val loader = rememberLoader(graph.store.profile?.id to graph.demo) {
        val home = graph.catalog.home()
        val s = home.firstOrNull { it.sectionType.contains("watchlist") || it.title.equals("My List", true) || it.title.equals("Watchlist", true) }
        when {
            s == null -> graph.catalog.browse(BrowseQuery(source = "watchlist", sort = null)).items
            s.hasMore -> graph.catalog.browse(BrowseQuery(source = "section", sectionId = s.id, sort = null, limit = 200)).items
            else -> s.items
        }
    }
    val requests = rememberLoader(Triple(graph.demo, tick, showRequests)) { if (showRequests) graph.catalog.myRequests() else emptyList() }
    val showCollections = sort == "collections"
    val showSaved = sort == "saved"
    val titlesOn = rememberLoader(graph.store.profile?.id to graph.demo) { runCatching { graph.catalog.watchlistTitlesOn() }.getOrDefault(false) }
    val savedTitles = rememberLoader(Triple(graph.demo, tick, showSaved)) { if (showSaved) graph.catalog.watchlistTitles() else emptyList() }
    // Collections and the MDBList account load once per profile; an add bumps tick to read them again.
    val collections = rememberLoader(Triple(graph.store.profile?.id, graph.demo, tick)) { runCatching { loadCollections(graph.catalog) }.getOrNull() }
    val hasCollections = (collections.load as? Load.Ready)?.value?.let { it.collections.isNotEmpty() || it.caps.mdbListAccountLists } == true
    // A score sort only when the list has those scores to sort by.
    val have = (loader.load as? Load.Ready)?.value
    val rated = have?.any { it.ratingImdb != null } != false
    val tmdb = have?.any { it.ratingTmdb != null } != false
    val listSorts = listOfNotNull("added" to "Order added", "az" to "A to Z", ("score" to "IMDb score").takeIf { rated }, ("tmdb" to "TMDB score").takeIf { tmdb })
    val inList = sort !in setOf("collections", "watched", "hidden", "requests", "saved")
    val chips: @Composable () -> Unit = {
        Chip("Saved", selected = inList) { sort = listSort }
        if (hasCollections) Chip("Collections", selected = showCollections) { sort = "collections" }
        Chip("Watched", selected = sort == "watched") { sort = "watched" }
        if (graph.features.hiddenList) Chip("Not interested", selected = sort == "hidden") { sort = "hidden" }
        if ((requestsOn.load as? Load.Ready)?.value == true) Chip("Requests", selected = showRequests) { sort = "requests" }
        if ((titlesOn.load as? Load.Ready)?.value == true) Chip("Not on server", selected = showSaved) { sort = "saved" }
    }
    // The places stand on the left. What only changes the list on screen stands apart, at the right edge.
    val order: @Composable () -> Unit = {
        if (inList && !graph.kids) Chip("Not watched", selected = unseen, icon = Icons.check.takeIf { unseen }) { unseen = !unseen }
        // The sort is small: its name shows only when it is not the usual one.
        if (inList && !graph.kids) Chip(if (sort == "added") "Sort" else listSorts.firstOrNull { it.first == sort }?.second?.let { "Sort: $it" } ?: "Sort", icon = Icons.chevronDown) { sortOpen = true }
    }
    // Heading and chips stay put while the grid below changes, so focus never drops to the rail.
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(top = G.safeTop + 8.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = G.contentX, end = G.safeX, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                T("My List", Type.page, Modifier.weight(1f)); order()
            }
            // A child's list is what the child saved. What was watched, hidden or asked for is the grown-ups' to keep.
            if (!graph.kids) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = G.contentX, end = G.safeX, bottom = 8.dp).focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (sort == "watched") WatchedGrid()
                else if (sort == "hidden") HiddenGrid()
                else if (showCollections) when (val l = collections.load) {
                    Load.Loading -> RowsSkeleton()
                    is Load.Failed -> Centered { ErrorPanel(l.error, collections::retry) }
                    is Load.Ready -> l.value?.let { CollectionsGrid(it, onChanged = { tick++ }) }
                        ?: Centered { ErrorPanel(java.io.IOException("no answer"), collections::retry) }
                } else if (showSaved) when (val l = savedTitles.load) {
                    Load.Loading -> RowsSkeleton()
                    is Load.Failed -> Centered { ErrorPanel(l.error, savedTitles::retry) }
                    is Load.Ready -> SavedTitlesGrid(l.value) { open = it.asRequest() }
                } else if (showRequests) when (val l = requests.load) {
                    Load.Loading -> RowsSkeleton()
                    is Load.Failed -> Centered { ErrorPanel(l.error, requests::retry) }
                    is Load.Ready -> RequestsGrid(l.value, 0.dp, onOpen = { open = it.asMedia() }, chips = null)
                } else when (val l = loader.load) {
                    Load.Loading -> RowsSkeleton()
                    is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
                    is Load.Ready -> if (l.value.isEmpty()) {
                        app.aurora.tv.ui.components.EmptySpot("Your list is empty", "Hold OK on any title, or press My List on its page, to save it here.", app.aurora.tv.ui.components.Icons.bookmark, "Find something to watch", grab = false) { nav.home(Tab.Home) }
                    } else {
                        val items = when (sort) {
                            "az" -> l.value.sortedBy { it.title.removePrefix("The ").lowercase() }
                            "score" -> l.value.sortedByDescending { it.ratingImdb ?: 0.0 }
                            "tmdb" -> l.value.sortedByDescending { it.ratingTmdb ?: 0.0 }
                            else -> l.value
                        }.filter { !unseen || !it.played }
                        val offers by androidx.compose.runtime.produceState(remember(l.value) { worthSaving(graph.memoryHome().orEmpty(), l.value) }, l.value) {
                            // Opened before Home was: the rows kept on disk answer, or the server does.
                            if (value.isEmpty() && l.value.size <= SHORT_LIST) runCatching {
                                worthSaving(kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { graph.cachedHome() } ?: graph.catalog.home(), l.value)
                            }.onSuccess { value = it }
                        }
                        if (items.isEmpty()) app.aurora.tv.ui.components.EmptySpot("Everything here is watched", "Your whole list still holds every title.", app.aurora.tv.ui.components.Icons.check, "Show the whole list", grab = false) { unseen = false }
                        else PosterGrid(null, items, loader::retry, topPad = 0.dp, caption = when (sort) { "score" -> { it -> it.ratingImdb?.let { r -> "IMDb $r" } }; "tmdb" -> { it -> it.ratingTmdb?.let { r -> "TMDB $r" } }; else -> null },
                            after = if (items.size <= SHORT_LIST) offers.takeIf { it.isNotEmpty() }?.let { "You might add" to it } else null)
                    }
                }
            }
        }
        RequestPanel(open, onClose = { open = null }, onChanged = { tick++ })
        OptionPanel(if (sortOpen) "Sort My List by" else null, listSorts, sort.takeIf { inList }, { k -> sort = k; listSort = k }) { sortOpen = false }
    }
}

/** A list no longer than this leaves half a screen free: titles from Home's rows fill it. */
private const val SHORT_LIST = 7

/** One shelf of what Home offers this profile and the list does not hold yet: the rows chosen for them first, nothing seen or half seen. */
internal fun worthSaving(home: List<HomeSection>, saved: List<Item>): List<Item> {
    val have = saved.mapTo(HashSet()) { it.detailTarget }
    val rows = home.filter { !it.isResumeRow && !it.isNextUpRow }.sortedBy { if (it.title.startsWith("Because") || it.title.contains("for you", true)) 0 else 1 }
    return rows.flatMap { it.items }.filter { !it.isEpisode && !it.played && it.progress == null && it.posterUrl != null && have.add(it.detailTarget) }.take(7)
}

/** Up to this many titles, a list shows five large posters across instead of seven. */
private const val FEW = 10
/** Posters on one screen of the grid, and how far in Back goes to the start before it leaves. */
private const val SCREENFUL = 14
private const val DEEP = 21

/** A dense grid of posters, seven across, with a heading and an optional chip bar. Hold OK for actions. */
@Composable
fun PosterGrid(
    title: String?,
    items: List<Item>,
    refresh: () -> Unit,
    modifier: Modifier = Modifier,
    topPad: Dp = G.safeTop + 8.dp,
    firstFocus: FocusRequester? = null,
    subtitle: String? = null,
    chips: (@Composable () -> Unit)? = null,
    caption: ((Item) -> String?)? = null,
    /** Called as focus nears the last row, to fetch the next page. */
    onNearEnd: (() -> Unit)? = null,
    /** Actions this grid adds to a card's menu, after the usual ones. [hide] takes the card off the grid, [unhide] puts it back. */
    extraActions: ((Item, hide: () -> Unit, unhide: () -> Unit) -> List<app.aurora.tv.ui.components.MenuAction>)? = null,
    /** A second shelf under a short list, under its own heading. */
    after: Pair<String, List<Item>>? = null,
    /** The list these posters come from page by page, so a page that did not come is said at the end. */
    more: Paged? = null,
    /** How many titles the whole list holds, and how many stand before the first here: for the mark that says how deep you are. */
    total: Int = 0,
    before: Int = 0,
) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf<Item?>(null) }
    var hidden by remember { mutableStateOf(setOf<String>()) }
    val shown = items.filter { "*|${it.detailTarget}" !in hidden }
    // Back from a title lands on the poster you opened, as users of every TV client ask.
    var lastId by rememberSaveable { mutableStateOf<String?>(null) }
    var lastAt by rememberSaveable { mutableIntStateOf(-1) }
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    // A short list: fewer, larger posters, so the page is a shelf and not a corner of one. Settled as the grid opens: nothing grows under the hand.
    val few = remember { items.size <= FEW && items.size != 6 } // six stand in one row at the usual size, not five and a lone one

    val back = remember { FocusRequester() }
    // A poster that has left the grid (watched and hidden, say) hands focus to the one now in its place.
    val restoreAt = remember {
        lastId?.let { id -> shown.indexOfFirst { it.id == id }.takeIf { it >= 0 } ?: lastAt.takeIf { it >= 0 && shown.isNotEmpty() }?.coerceAtMost(shown.lastIndex) } ?: -1
    }
    // The same for the shelf under a short list: its heading takes one place in the grid.
    val restoreAfter = remember { lastId?.takeIf { id -> after?.second.orEmpty().any { "after-${it.id}" == id } } }
    LaunchedEffect(Unit) {
        if (restoreAfter != null) {
            val at = shown.size + 1 + after!!.second.indexOfFirst { "after-${it.id}" == restoreAfter }
            if (gridState.layoutInfo.visibleItemsInfo.none { it.index == at }) gridState.scrollToItem(at)
            delay(80); back.focusSoon(); return@LaunchedEffect
        }
        if (restoreAt < 0) return@LaunchedEffect
        if (gridState.layoutInfo.visibleItemsInfo.none { it.index == restoreAt }) gridState.scrollToItem(restoreAt)
        delay(80) // after the page's own first focus
        back.focusSoon()
    }
    // The poster in focus leaves (taken off My List, hidden): the next one takes focus in its place. Undo gives it back.
    val hand = remember { FocusRequester() }
    var handTo by remember { mutableIntStateOf(-1) }
    val ids = shown.map { it.id }
    val had = remember { arrayOf(ids) }
    LaunchedEffect(ids) {
        val before = had[0]; had[0] = ids
        val gone = lastId ?: return@LaunchedEffect
        val back = ids.size == before.size + 1 && FocusTrail.panels == 0
        val at = when {
            ids.isEmpty() -> return@LaunchedEffect
            gone !in ids && gone in before -> lastAt.coerceIn(0, ids.lastIndex)
            back -> ids.indexOfFirst { it !in before }.takeIf { it in (lastAt - 1)..(lastAt + 1) } ?: return@LaunchedEffect
            else -> return@LaunchedEffect
        }
        handTo = at
        repeat(3) { androidx.compose.runtime.withFrameNanos { } }
        hand.focusSoon()
    }
    /** Puts focus on the poster at [i], wherever the grid stands. */
    fun reach(i: Int) { val to = i.coerceIn(0, shown.lastIndex); if (shown.isEmpty()) return
        scope.launch { handTo = to; gridState.scrollToItem(to); repeat(2) { androidx.compose.runtime.withFrameNanos { } }; hand.focusSoon() } }
    // Deep in a long list, the first Back returns to its start.
    BackHandler(enabled = lastAt >= DEEP && FocusTrail.panels == 0 && menu == null) { reach(0) }
    Box(modifier.fillMaxSize().onPreviewKeyEvent { e ->
        // Fast-forward and rewind turn a long list a screen at a time.
        val by = when (e.key) { androidx.compose.ui.input.key.Key.MediaFastForward -> SCREENFUL; androidx.compose.ui.input.key.Key.MediaRewind -> -SCREENFUL; else -> 0 }
        if (by == 0 || lastAt < 0) return@onPreviewKeyEvent false
        if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown) { reach(lastAt + by); if (lastAt + by >= shown.size - NEAR_END) onNearEnd?.invoke() }
        true
    }) {
        Column(Modifier.fillMaxSize().padding(top = topPad)) {
            if (title != null) Row(Modifier.padding(start = G.contentX, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
                T(title, Type.page)
                if (subtitle != null) { Gap(w = 12.dp); T(subtitle, Type.meta, Modifier.padding(bottom = 4.dp)) }
            }
            if (chips != null) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = G.contentX, end = G.safeX, bottom = 8.dp).focusGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
            LazyVerticalGrid(
                if (few) GridCells.Fixed(5) else GridCells.Adaptive(G.posterW),
                state = gridState,
                contentPadding = PaddingValues(start = G.contentX, end = G.safeX, top = 8.dp, bottom = 60.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                itemsIndexed(shown, key = { _, it -> it.id }) { i, item ->
                    if (onNearEnd != null && i == maxOf(0, shown.size - NEAR_END)) LaunchedEffect(shown.size) { onNearEnd() }
                    Column(Modifier.fillMaxWidth().onFocusChanged { if (it.hasFocus) { lastId = item.id; lastAt = i } }) {
                        val titleScore = if (graph.settings.posterTitles) item.cardScore(app.aurora.tv.ui.components.LocalCardScore.current) else null
                        PosterCard(item, onClick = { openItem(nav, item, graph.settings.okAction == "play") },
                            modifier = Modifier.fillMaxWidth().then(when {
                                i == handTo -> Modifier.focusRequester(hand)
                                i == restoreAt -> Modifier.focusRequester(back)
                                i == 0 && firstFocus != null -> Modifier.focusRequester(firstFocus)
                                else -> Modifier
                            }),
                            onMenu = { menu = item }, score = titleScore == null)
                        if (graph.settings.posterTitles) {
                            Gap(h = 8.dp)
                            // With titles on, the score follows the name: "Heat · 8.3". The poster then drops its own mark.
                            Row {
                                T(item.title, Type.label, Modifier.weight(1f, fill = false), maxLines = 1)
                                titleScore?.let { T(" · $it", Type.label, color = G.muted, maxLines = 1) }
                            }
                        }
                        caption?.invoke(item)?.let { Gap(h = if (graph.settings.posterTitles) 2.dp else 8.dp); T(it, Type.caption, maxLines = 1) }
                    }
                }
                after?.takeIf { it.second.isNotEmpty() }?.let { (name, list) ->
                    item(key = "after", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { T(name, Type.heading, Modifier.layout { m, c -> val t = m.measure(c); val up = 8.dp.roundToPx(); layout(t.width, t.height - up) { t.place(0, 0) } }) }
                    itemsIndexed(list, key = { _, it -> "after-${it.id}" }) { i, item ->
                        val key = "after-${item.id}"
                        PosterCard(item, onClick = { openItem(nav, item, false) }, modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.hasFocus) { lastId = key; lastAt = -1 } }.then(if (key == restoreAfter) Modifier.focusRequester(back) else Modifier), onMenu = { menu = item })
                    }
                }
                if (more?.failed == true) item(key = "more-failed", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        T("The rest of this list did not load.", Type.meta); Gap(w = 16.dp)
                        PillButton("Try again", Icons.refresh, onClick = { more.more() })
                    }
                }
            }
        }
        // How deep a long list has been gone into, beside the hand, for as long as it moves.
        if (total > SCREENFUL * 2) {
            var moving by remember { mutableStateOf(false) }
            LaunchedEffect(lastAt) { if (lastAt >= DEEP) { moving = true; delay(1_400); moving = false } else moving = false }
            androidx.compose.animation.AnimatedVisibility(moving, Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = G.safeBottom), enter = androidx.compose.animation.fadeIn(tween(G.fast)), exit = androidx.compose.animation.fadeOut(tween(G.normal))) {
                Box(Modifier.background(G.panel, CircleShape).padding(horizontal = 16.dp, vertical = 8.dp)) { T("${"%,d".format(before + lastAt + 1)} of ${"%,d".format(total)}", Type.label) }
            }
        }
        ActionPanel(menu, menu?.let { m ->
            cardActions(m, null, graph.catalog, nav, scope, hide = { k -> hidden = hidden + k }, unhide = { k -> hidden = hidden - k }, refresh = { PagedCache.clear(); refresh() }, canClearProgress = graph.features.clearProgress) +
                extraActions?.invoke(m, { hidden = hidden + "*|${m.detailTarget}" }, { hidden = hidden - "*|${m.detailTarget}" }).orEmpty()
        }.orEmpty()) { menu = null }
    }
}

/** A grid of landscape cards for search results and More Like This. */
@Composable
fun CardGrid(title: String?, items: List<Item>, modifier: Modifier = Modifier, columns: Int = 4, topPad: Dp = G.safeTop + 8.dp,
             /** Where the grid opens, and what each card wears so the page knows which one it was left from. */
             startAt: Int = 0, mark: (Int) -> Modifier = { Modifier }, onMenu: ((Item) -> Unit)? = null) {
    val nav = LocalNav.current
    Column(modifier.fillMaxSize().padding(top = topPad)) {
        if (title != null) T(title, Type.title, Modifier.padding(start = G.contentX, bottom = 8.dp))
        LazyVerticalGrid(
            GridCells.Fixed(columns),
            state = androidx.compose.foundation.lazy.grid.rememberLazyGridState((startAt - columns).coerceAtLeast(0) / columns * columns),
            contentPadding = PaddingValues(start = G.contentX, end = G.safeX, top = 8.dp, bottom = 60.dp),
            horizontalArrangement = Arrangement.spacedBy(G.cardGap + 4.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            itemsIndexed(items, key = { _, it -> it.id }) { i, item ->
                TitleCard(item, onClick = { nav.go(Route.Details(item.detailTarget)) },
                    modifier = mark(i), onMenu = onMenu?.let { m -> { m(item) } })
            }
        }
    }
}

/** A thin line between two jobs in one row of chips: sorts on one side, other lists or actions on the other. */
@Composable
fun ChipRule() {
    Box(Modifier.height(33.dp).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(1.dp, 18.dp).background(G.fill(0.25f))) }
}

/** A small pill used for sorts and filters. */
@Composable
fun Chip(label: String, selected: Boolean = false, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, focusRequester: FocusRequester? = null, onFocus: (Boolean) -> Unit = {}, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    Focusable(onClick, shape = G.pill, scale = 1.04f, ring = false, onLongClick = onLong, focusRequester = focusRequester, onFocus = onFocus, label = if (selected) "$label, selected" else null) { f ->
        Row(
            // A white ring means focus, on cards. The chosen chip says so with a tick and a brighter fill instead.
            Modifier.background(when { f -> G.focus; selected -> fillHere(0.38f); else -> fillHere(0.08f) })
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val c = if (f) G.onFocus else if (selected) inkHere() else inkDimHere()
            if (selected && icon == null) { Icon(Icons.check, 14.dp, c); Gap(w = 8.dp) }
            T(label, Type.meta, color = c, weight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
            if (icon != null) { Gap(w = 8.dp); Icon(icon, 14.dp, c) }
        }
    }
}
