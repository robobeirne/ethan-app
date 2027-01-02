package app.aurora.tv.ui.screens

import app.aurora.tv.ui.components.turned
import app.aurora.tv.ui.components.CardRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.relocation.bringIntoViewRequester
import app.aurora.tv.ui.components.cardActions
import app.aurora.tv.ui.components.ActionPanel
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import app.aurora.tv.ui.components.modal
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.BoxWithConstraints
import app.aurora.tv.ui.components.fadeEdges
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.OptionPanel
import app.aurora.tv.ui.components.ReportProblemPanel
import app.aurora.tv.ui.components.AllowancesPanel
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import app.aurora.silo.bestTrailer
import app.aurora.tv.ui.components.focusSoon
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.graphicsLayer
import app.aurora.silo.BoxSet
import app.aurora.silo.RequestMedia
import app.aurora.silo.CastMember
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.silo.keepWatchAhead
import app.aurora.silo.PlayRequest
import app.aurora.silo.versionToPlay
import app.aurora.silo.Season
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Backdrop
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.playsWith
import app.aurora.tv.ui.components.FactLine
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.fillHere
import app.aurora.tv.ui.components.inkDimHere
import app.aurora.tv.ui.components.inkHere
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.MetaLine
import app.aurora.tv.ui.components.RatingsStrip
import app.aurora.tv.ui.components.moodLine
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.PivotSpec
import app.aurora.tv.ui.components.ProgressLine
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.TitleArt
import app.aurora.tv.ui.components.remainingText
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.components.runtimeText
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.arrives
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.lightOf
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private enum class Section(val label: String) {
    Episodes("Episodes"), Collection("Box set"), More("More like this"), Cast("Cast and crew"), AlsoIn("Collections"), Extras("Trailers and more"), Moments("Moments"), About("Details"),
    Scores("Episode scores"),
}

/** Thumbs as Silo's 1 to 10 scale: not for me, I like this, I love this. */
enum class Thumb(val label: String, val score: Int) { Down("Not for me", 2), Up("I like this", 7), Love("Love this!", 10) }

fun thumbOf(rating: Int?): Thumb? = when {
    rating == null -> null
    rating <= 4 -> Thumb.Down
    rating <= 8 -> Thumb.Up
    else -> Thumb.Love
}

/**
 * The last few title pages, so Back from the player or a cast page draws at
 * once and refreshes behind the scenes instead of showing a spinner.
 */
object DetailsMemo {
    private val map = object : LinkedHashMap<String, Triple<Item, Item?, BoxSet?>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Triple<Item, Item?, BoxSet?>>?) = size > 16
    }
    @Synchronized operator fun get(k: String) = map[k]
    @Synchronized operator fun set(k: String, v: Triple<Item, Item?, BoxSet?>) { map[k] = v }
    /** The rows at the foot of the last few pages: Back finds the card you left without waiting for the server. */
    private val feet = object : LinkedHashMap<String, List<Item>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Item>>?) = size > 24
    }
    @Synchronized fun foot(k: String) = feet[k]
    @Synchronized fun foot(k: String, v: List<Item>) { feet[k] = v }
    @Synchronized fun clear() { map.clear(); feet.clear() }
}

/** The entry of a list a page was left from. [at] is where the list opens and which entry takes focus. */
private class Place(val at: Int, val fr: FocusRequester, private val keep: (Int) -> Unit) {
    fun mark(i: Int): Modifier = (if (i == at) Modifier.focusRequester(fr) else Modifier).onFocusChanged { if (it.hasFocus) keep(i) }
}

/** Back from a title opened inside a title lands on the card it was opened from, not on the first one. [first] takes focus on a first visit. */
@Composable
private fun rememberPlace(size: Int, first: Int = 0): Place {
    var last by rememberSaveable { mutableStateOf(-1) }
    val fr = remember { FocusRequester() }
    val at = remember(size > 0) { (last.takeIf { it in 0 until size } ?: first).coerceAtLeast(0) }
    return remember(at) { Place(at, fr) { last = it } }
}

/**
 * The episode Home's Continue Watching or Next Up row offers for this series, if any. Silo picks a
 * series' episode two ways: the title page takes any part-watched episode, Home moves past it once
 * a later one is finished. The viewer met Home's card first, so the title page follows it.
 */
internal fun homeEpisode(seriesId: String, home: List<HomeSection>?): Item? =
    home.orEmpty().asSequence().filter { it.isResumeRow || it.isNextUpRow }.flatMap { it.items.asSequence() }
        .firstOrNull { it.isEpisode && it.seriesId == seriesId }

@Composable
fun DetailsScreen(id: String) {
    val graph = LocalGraph.current
    val memoKey = "$id|${graph.demo}|${graph.store.profile?.id}"
    val loader = rememberLoader(id to graph.demo, initial = remember(memoKey) { DetailsMemo[memoKey] }) {
        val item = graph.catalog.item(id).also(graph.loungeTwo::learn)
        // A series plays its next-up episode: fetch it for the button label and resume point.
        val served = item.playContentId?.takeIf { item.isSeries }?.let { runCatching { graph.catalog.item(it) }.getOrNull() }
        // Home and this page name the same episode. Only the rows already in memory are used here, so the
        // page never waits on Home. Right after playback Home's cards are a step behind and are left out.
        val rows = if (!item.isSeries || graph.homeBehind) null else graph.memoryHome()
        val home = homeEpisode(item.id, rows)
        val next = if (home != null && home.id != served?.id) runCatching { graph.catalog.item(home.id) }.getOrNull() ?: served else served
        val box = if (item.isSeries) null else runCatching { graph.catalog.boxSet(item.id) }.getOrNull()
        Triple(item, next, box).also { DetailsMemo[memoKey] = it }
    }
    // Playback ended, here or on another screen: read the page again once Silo holds the new place.
    val tickAtOpen = remember { graph.homeTick }
    LaunchedEffect(graph.homeTick) { if (graph.homeTick != tickAtOpen) loader.retry() }
    // Home's rows are not in memory: never read this session, or put aside after playback. Read them
    // behind the page, and look again only if Home's card names another episode of this series.
    val seriesId = (loader.load as? Load.Ready)?.value?.first?.takeIf { it.isSeries }?.id
    LaunchedEffect(seriesId, graph.homeTick) {
        if (seriesId == null || graph.homeBehind || graph.memoryHome() != null) return@LaunchedEffect
        val rows = runCatching { graph.catalog.home().also { graph.saveHome(it) } }.getOrNull() ?: return@LaunchedEffect
        val card = homeEpisode(seriesId, rows) ?: return@LaunchedEffect
        if (card.id != (loader.load as? Load.Ready)?.value?.second?.id) loader.retry()
    }
    when (val l = loader.load) {
        // The picture that flew here from its card stays while the words load. The wait shows itself only if it lasts.
        Load.Loading -> Box(Modifier.fillMaxSize()) {
            app.aurora.tv.ui.nav.Lift.pictureOf(id)?.let { Backdrop(it, foot = 0.55f, title = true, logo = "") }
            app.aurora.tv.ui.components.OnBill { KnownWords(id) }
            var late by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { kotlinx.coroutines.delay(700); late = true }
            if (late) Centered { Spinner() }
        }
        is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
        is Load.Ready -> {
            Details(l.value.first, l.value.second, l.value.third, reload = loader::retry)
            app.aurora.tv.ui.components.ThemeMusic(l.value.first)
        }
    }
}

/** What the card already told of a film, in the page's own places: its facts rise as the lettering lands, and the page takes them over where they stand. */
@Composable
private fun KnownWords(id: String) {
    val graph = LocalGraph.current; val density = LocalDensity.current
    if (graph.settings.fullFacts) return
    val item = remember(id) { graph.memoryHome().orEmpty().asSequence().flatMap { it.items }.firstOrNull { it.id == id && !it.isEpisode } } ?: return
    val at = rememberLanding(id) ?: return
    Column(Modifier.padding(start = G.titleX, top = with(density) { at.bottom.toDp() } + TitlePage.LINE).width(480.dp).clearAndSetSemantics { }) {
        FactLine(item, Modifier.arrives(0), watched = item.played)
        if (item.isSeries || app.aurora.tv.ui.components.plotHidden(graph.settings.hideFilmPlots, item)) return@Column
        Gap(h = 12.dp)
        (item.overview ?: item.tagline)?.let { T(it, Type.body, Modifier.arrives(1).widthIn(max = app.aurora.tv.ui.components.STORY), color = app.aurora.tv.ui.components.billInk(), maxLines = 2) }
    }
}

/** The measures a title page stands its words by, in one place: the page is laid out with them, and a title on its way there knows from them where it will stand. */
internal object TitlePage {
    val FOOT = 24.dp
    val LINE = 12.dp
    val BUTTONS = 24.dp
    fun wide(series: Boolean) = if (series) 380.dp else if (app.aurora.tv.ui.theme.Look.now.print) app.aurora.tv.ui.components.STORY else 480.dp
    fun high(series: Boolean) = if (series) 88.dp else 104.dp
    /** How much of the page's foot the first row of cards takes. */
    fun under(series: Boolean, row: Boolean) = if (!row) 0.dp else if (series) 96.dp else 84.dp
    /** The air over the tabs. */
    fun tabs() = if (app.aurora.tv.ui.theme.Look.now.framed) 48.dp else 32.dp
    /** Where the last page of each kind had its lettering: for a title nothing is known of yet. */
    val last = java.util.concurrent.ConcurrentHashMap<Boolean, androidx.compose.ui.geometry.Rect>()
}

/**
 * Where the page of [id] will show its title's lettering, before that page is there: the height of every line under it, from what the
 * app already knows of the title. Null for no id. A page of full facts, and a title nobody has told of, take the place the last such page had.
 */
@Composable
internal fun rememberLanding(id: String?): androidx.compose.ui.geometry.Rect? {
    if (id == null) return null
    val graph = LocalGraph.current; val density = LocalDensity.current
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val screen = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
    return remember(id) {
        val held = DetailsMemo["$id|${graph.demo}|${graph.store.profile?.id}"]
        val cards = if (held != null) null else graph.memoryHome().orEmpty().asSequence().flatMap { it.items }.firstOrNull { it.detailTarget == id }
        val item = held?.first ?: cards?.takeIf { it.id == id }
        val next = held?.second ?: cards?.takeIf { it.isEpisode }
        val series = item?.isSeries ?: (next != null)
        fun usual() = TitlePage.last[series] ?: TitlePage.last[!series]
        if (item == null && next == null || graph.settings.fullFacts) return@remember usual() ?: with(density) { landing(series, screen.height.toDp(), 188.dp) }
        with(density) {
            fun high(t: String, s: androidx.compose.ui.text.TextStyle, lines: Int = 1) = measurer.measure(t, s, maxLines = lines, constraints = androidx.compose.ui.unit.Constraints(maxWidth = app.aurora.tv.ui.components.STORY.roundToPx())).size.height.toDp()
            val line = maxOf(high("Ag", Type.meta), high("Ag", Type.label))
            val story = next?.overview ?: item?.overview ?: item?.tagline.orEmpty()
            val told = (if (series && next != null) high("Ag", Type.label) + 4.dp else 0.dp) + high(story, Type.body, 2) + if (runsLong(story, 2)) high("Ag", Type.caption) else 0.dp
            val run = (next ?: item)?.progress != null
            landing(series, screen.height.toDp(), warningsRoom(graph, item) + line + TitlePage.LINE + told + app.aurora.tv.ui.title.honoursHigh(graph, item) + if (run) 24.dp + line else 0.dp)
        }
    }
}

/** The lettering's place on a page [h] high whose words between the title's own gap and the buttons' take [words]. */
private fun androidx.compose.ui.unit.Density.landing(series: Boolean, h: androidx.compose.ui.unit.Dp, words: androidx.compose.ui.unit.Dp): androidx.compose.ui.geometry.Rect {
    val foot = h - TitlePage.under(series, true) - TitlePage.FOOT - 34.dp - TitlePage.tabs() - 4.dp - 44.dp - TitlePage.BUTTONS - words - TitlePage.LINE
    val top = maxOf(foot - TitlePage.high(series), G.safeTop)
    return androidx.compose.ui.geometry.Rect(G.titleX.toPx(), top.toPx(), (G.titleX + TitlePage.wide(series)).toPx(), (top + TitlePage.high(series)).toPx())
}

/** For this long after a title page opens, focus is put back on Play if something else took it and no key was pressed. */
internal const val OPEN_ON_PLAY_MS = 1_500L

@Composable
private fun Details(item: Item, next: Item?, box: BoxSet?, reload: () -> Unit) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    // The page's own place in the stack: only the page in view says where its title stands.
    val pageKey = remember { nav.here }
    val scope = rememberCoroutineScope()
    var section by rememberSaveable { mutableStateOf<Section?>(null) }
    var rating by remember(item.id) { mutableStateOf(item.userRating) }
    val inList = app.aurora.tv.ui.components.Listed.of(item.id, item.userState?.inWatchlist)
    var watched by remember(item.id, item.played) { mutableStateOf(item.played) }
    // Marked in this visit: the progress goes, Play says Play and the episodes take their ticks at once, before the server has answered.
    var marked by remember(item) { mutableStateOf<Boolean?>(null) }
    var rateOpen by remember { mutableStateOf(false) }
    // A film with more than one file: an edition, or 4K beside 1080p. The pick holds for this visit.
    val versions = if (item.isSeries) emptyList() else item.versions
    var pickedFile by rememberSaveable(item.id) { mutableStateOf<String?>(PickedVersions[item.id]) }
    // The file Play starts: the hand pick, else the same choice the player makes.
    // Worked out off the main thread: the first look at what this device decodes takes a moment, and a page must not wait on it.
    val autoVersion by androidx.compose.runtime.produceState<app.aurora.silo.Version?>(null, item.id, pickedFile, versions.size, graph.settings.versionDefault, graph.lineForFiles()) {
        value = if (versions.size < 2) versions.firstOrNull() else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            item.versionToPlay(pickedFile, graph.device, graph.features.preferredQuality.takeIf { it != "auto" } ?: graph.store.profile?.qualityPreference, graph.settings.versionDefault, graph.lineForFiles())
        }
    }
    var versionsOpen by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    val moreFocus = remember { FocusRequester() }
    val rateFocus = remember { FocusRequester() }
    val playFocus = remember { FocusRequester() }
    // The page opens on Play and stays there until a key is pressed. A card's menu which closes as this page
    // opens hands focus back to its card on the page behind, still on screen for the moment of the change. When
    // that page leaves, focus fell to the first thing here that takes it: on the device, the synopsis.
    var playHas by remember { mutableStateOf(false) }
    // With focus on Play, what the player asks for first is read already: a start then skips that wait. See WatchAhead.
    LaunchedEffect((next ?: item).id, playHas) { if (playHas && !graph.demo) graph.catalog.keepWatchAhead((next ?: item).id) }
    var keyed by remember { mutableStateOf(false) }
    // Back from a section or the rating row lands on the tab or button that opened it, not on Play.
    var cameFrom by rememberSaveable { mutableStateOf<String?>(null) }
    // The card or episode of the rows below that opened another page: Back lands on it. Focus reaching anything else here ends that.
    var leftFrom by rememberSaveable { mutableStateOf<String?>(null) }
    val tabFocus = remember { Section.entries.associateWith { FocusRequester() } }
    var tabFocused by remember { mutableStateOf<Section?>(null) }
    // Only the picture moves as the page opens. The rows under its words are built once it has landed, or at the first press.
    val settled = app.aurora.tv.ui.nav.rememberLanded()
    val deal = remember { app.aurora.tv.ui.nav.Deal(whole = settled) }
    // The row of episodes: two presses under Play, on the one that is due. Its seasons stand one Up from it.
    val due = remember { FocusRequester() }

    var notInterested by remember(item.id) { mutableStateOf(item.userState?.notInterested == true) }
    var menu by remember { mutableStateOf<Item?>(null) }
    // The plot of a film not yet seen stays back when the profile asks. OK on the line shows it for this visit.
    var plotShown by rememberSaveable(item.id) { mutableStateOf(false) }
    val plotHidden = app.aurora.tv.ui.components.plotHidden(graph.settings.hideFilmPlots, item) && !plotShown
    var synopsis by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf(false) }
    var allow by remember { mutableStateOf(false) }
    // A series here in part: the seasons Silo's request service could still fetch.
    var askFor by remember(item.id) { mutableStateOf<RequestMedia?>(null) }
    var canAskMissing by remember(item.id) { mutableStateOf(false) }
    val more = app.aurora.tv.ui.components.rememberMoreScores(item)
    val tmdb = item.tmdbId?.toLongOrNull()
    // Checked once a visit. After a request the button stays, and opens on the request's progress.
    LaunchedEffect(item.id, tmdb) {
        if (!item.isSeries || tmdb == null) return@LaunchedEffect
        if (!runCatching { graph.catalog.requestStatus().usable }.getOrDefault(false)) return@LaunchedEffect
        val d = graph.catalog.requestDetail("series", tmdb)
        canAskMissing = d != null && d.request.requestable && d.missing.isNotEmpty()
    }
    // A film's page ends on titles like it, as a series' page ends on its episodes.
    val footKey = "${item.id}|${graph.demo}|${graph.store.profile?.id}"
    val similar = rememberLoader(item.id to "shelf", initial = remember(footKey) { DetailsMemo.foot(footKey) }) {
        if (item.isSeries) emptyList() else graph.catalog.moreLikeThis(item.id).also { DetailsMemo.foot(footKey, it) }
    }
    val alike = (similar.load as? Load.Ready)?.value.orEmpty()
    // What a card's menu hides here leaves the shelf at once, and a mark it sets shows at once.
    var gone by remember(item.id) { mutableStateOf(setOf<String>()) }
    var changed by remember(item.id) { androidx.compose.runtime.mutableIntStateOf(0) }
    val shelf = alike.filter { "*|${it.detailTarget}" !in gone }.take(14)
    val shelfState = androidx.compose.foundation.lazy.rememberLazyListState()
    val shelfAll = remember { FocusRequester() }
    val page = rememberScrollState()
    // Back climbs to the buttons only from the rows under them. With focus on the buttons a page
    // that has settled a few pixels down (a series page does) leaves on the first press.
    var below by remember { mutableStateOf(false) }
    BackHandler(enabled = section != null || rateOpen || below) {
        when {
            rateOpen -> rateOpen = false
            section != null -> section = null
            // Down among the episodes: Back returns to the buttons first.
            else -> scope.launch { page.animateScrollTo(0); playFocus.focusSoon() }
        }
    }

    val target = next ?: item
    val progress = target.progress.takeIf { marked == null }
    val resumable = progress != null
    // Everything a visit rarely needs, by name, in one panel. Kids mode has none of it.
    val hasTrailer = item.bestTrailer() != null
    val showTrailer: () -> Unit = {
        when (val t = item.bestTrailer()) {
            is app.aurora.silo.Extra -> nav.go(Route.Player(PlayRequest(t.contentId)))
            is app.aurora.silo.ItemVideo -> nav.go(Route.Trailer(t.siteKey, item.title))
            else -> scope.launch {
                // None yet: ask Silo to fetch one from TMDB.
                val status = runCatching { graph.catalog.refreshTrailers(item.id) }.getOrDefault("failed")
                Toast.show(when (status) {
                    "queued" -> "No trailer yet. Silo is fetching one: open this page again in a minute."
                    "cooldown" -> "Silo looked for a trailer recently and found none."
                    "disabled" -> "Trailers are turned off on your Silo server."
                    else -> "Couldn\u2019t ask Silo for a trailer."
                })
            }
        }
        Unit
    }
    val road = if (item.isSeries && !graph.kids) rememberRoad(item) else null
    val moreOptions = if (graph.kids) emptyList() else buildList {
        // What is wanted most stands first: Menu opens this on its first line. On a series that is not the one which marks every episode at once.
        val mark = "watched" to when { item.isSeries -> if (watched) "Mark every episode unwatched" else "Mark every episode watched"; watched -> "Mark as unwatched"; else -> "Mark as watched" }
        if (!item.isSeries) add(mark)
        if (hasTrailer && resumable) add("trailer" to "Trailer")
        if (item.isSeries && "series" in graph.features.shuffle) add("shuffle" to "Shuffle episodes")
        add("incognito" to "Play without saving to history")
        if (item.isSeries) add(1, mark)
        // It may find none: never the first thing OK does.
        if (!hasTrailer) add("trailer" to "Look for a trailer")
        if (versions.size > 1) {
            val current = autoVersion ?: versions.first()
            add("version" to "Version: ${versionLabel(current, short = true)}")
        }
        add("hide" to if (notInterested) "Show in recommendations again" else "Not interested")
        if (graph.features.issues != null) add("report" to "Report a problem")
        if (graph.features.allowances && graph.store.profile?.isPrimary == true) add("allow" to "Who can watch")
        if (canAskMissing && tmdb != null) add("missing" to "Get missing seasons")
        // A series page has its episodes and five tabs: its road waits here, by name.
        road?.let { (r, _) -> add("road" to "Follow the ${r.saga.name} road") }
    }
    // A second panel or question waits for this one to close, so focus has a button to come back to.
    fun afterMore(block: () -> Unit) { scope.launch { kotlinx.coroutines.delay(G.fast + 130L); block() } }
    /**
     * Marks the whole title watched or unwatched. On a series that is every episode, so it asks
     * first. [fromMore]: the question waits for the More panel to close.
     */
    fun markWatched(fromMore: Boolean) {
        val on = !watched
        val mark = {
            watched = on; marked = on
            app.aurora.tv.ui.components.mark(scope, graph.catalog, on, if (on) "Marked as watched" else "Marked as unwatched",
                { app.aurora.silo.WatchState.of(graph.catalog, item) }, { graph.catalog.setWatched(item.id, on) }, failed = { watched = !on; marked = null }, about = item.title) { undone ->
                // After Undo every episode has its own mark again, so the server's word counts.
                watched = on != undone; marked = on.takeIf { !undone }
                if (item.isSeries) DetailsMemo.clear()
                changed++; reload()
            }
        }
        val ask = {
            app.aurora.tv.ui.components.Confirm.ask(app.aurora.tv.ui.components.seriesMarkTitle(item.title, on),
                app.aurora.tv.ui.components.seriesMarkDetail(on), app.aurora.tv.ui.components.seriesMarkYes(on) to mark)
        }
        if (!item.isSeries) mark() else if (fromMore) afterMore(ask) else ask()
    }
    val onMore: (String) -> Unit = { key ->
        when (key) {
            "undo" -> app.aurora.tv.ui.components.Undo.take()
            "trailer" -> showTrailer()
            "incognito" -> nav.go(Route.Player(PlayRequest(target.id, fileId = pickedFile, incognito = true)))
            "version" -> afterMore { versionsOpen = true }
            "shuffle" -> app.aurora.tv.ui.components.startShuffle(graph.catalog, nav, scope, "series", item.id)
            "watched" -> markWatched(true)
            "hide" -> {
                val on = !notInterested; notInterested = on
                fun send(v: Boolean, then: () -> Unit) = scope.launch {
                    runCatching { graph.catalog.setNotInterested(item.id, v) }.onSuccess { then() }.onFailure { notInterested = !v; Toast.show("Couldn’t reach Silo. Try again.") }
                }
                send(on) {
                    if (on) app.aurora.tv.ui.components.Undo.after(app.aurora.tv.ui.components.NOT_INTERESTED, item.title) { notInterested = false; send(false) { Toast.show("Undone") } }
                    else Toast.show("Back in your recommendations")
                }
            }
            "report" -> afterMore { report = true }
            "road" -> road?.let { (r, _) -> nav.go(Route.Saga(r.saga.id)) }
            "allow" -> afterMore { allow = true }
            "missing" -> if (tmdb != null) afterMore {
                askFor = RequestMedia(tmdb, "series", item.title, item.year, item.overview, item.posterUrl, item.backdropUrl, availability = "partially_available")
            }
        }
    }
    val playLabel = when {
        item.isSeries && next != null -> (if (resumable) "Resume " else "Play ") + (next.episodeLabel ?: "")
        resumable -> "Resume"
        else -> "Play"
    }.trim()

    // The page this is. After Back the page stays drawn for a moment while the one below takes focus again:
    // the guard must not take it back then.
    val mine = remember { nav.current }
    LaunchedEffect(item.id) {
        val until = android.os.SystemClock.elapsedRealtime() + OPEN_ON_PLAY_MS
        while (android.os.SystemClock.elapsedRealtime() < until && !keyed) {
            kotlinx.coroutines.delay(120)
            if (nav.current != mine) break
            if (!playHas && !keyed && section == null && !rateOpen && !moreOpen && !versionsOpen && !synopsis && menu == null && cameFrom == null && leftFrom == null && !below) playFocus.focusSoon()
        }
    }
    Box(Modifier.fillMaxSize().background(G.ground).onPreviewKeyEvent { keyed = true; false }
        // The Play key plays this title from any button of its page.
        .playsWith { nav.go(Route.Player(PlayRequest(target.id, fileId = pickedFile))) }
        // Menu anywhere on the page that has no menu of its own is this title's: More, from any button, in one press.
        .onKeyEvent { e ->
            if (e.key != Key.Menu || section != null || rateOpen || moreOptions.isEmpty()) false
            else { if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) moreOpen = true; true }
        }) {
        // A framed picture goes up with the page. One that fills the screen stays, and steps back.
        val framed = app.aurora.tv.ui.theme.Look.now.framed; val paper = app.aurora.tv.ui.theme.Look.now.spec.light; val print = app.aurora.tv.ui.theme.Look.now.print
        // The page goes on under a print, so it has the wall behind it too.
        if (print) app.aurora.tv.ui.theme.SceneGround(app.aurora.tv.ui.theme.Look.now, Modifier.fillMaxSize())
        // Over a film's one row a print stays where it hangs. A series' episodes take its place.
        Box(if (print) Modifier.graphicsLayer { if (item.isSeries) { translationY = -page.value.toFloat(); alpha = 1f - (page.value / 160.dp.toPx()).coerceIn(0f, 1f) } } else if (framed) Modifier.graphicsLayer {
            // Over a film's one row it comes to rest with its foot above the row's name.
            translationY = -page.value.toFloat().coerceAtMost((app.aurora.tv.ui.components.TitleFoot.at - (if (item.isSeries) SHOW_FOOT else 280.dp)).toPx().coerceAtLeast(0f))
        } else Modifier) { Backdrop(item.backdropUrl, foot = 0.55f, title = true, logo = item.logoUrl) }
        // As the page moves up its words cross the bright part of the picture: the picture steps back to let them read.
        // How far the page has folded, in pixels. A short page cannot scroll the whole way: its own last step counts as all of it, so nothing hangs half faded.
        val whole = with(androidx.compose.ui.platform.LocalDensity.current) { 220.dp.toPx() }
        val folded = { page.value * (if (page.maxValue > whole * 0.5f && page.maxValue < whole) whole / page.maxValue else 1f) }
        // Its foot goes and its top stays, over episodes as over a film's one row: the ground comes up only where the cards and their words stand.
        // A framed picture has no need of it: its own foot has come up over the row.
        if (!framed) Box(Modifier.fillMaxSize().graphicsLayer { alpha = (folded() / 200.dp.toPx()).coerceIn(0f, 1f) }.background(
            if (item.isSeries) Brush.verticalGradient(0f to androidx.compose.ui.graphics.Color.Transparent, 0.14f to G.ground.copy(alpha = 0.16f), 0.25f to G.ground.copy(alpha = 0.70f), 0.36f to G.ground, 1f to G.ground)
            else Brush.verticalGradient(0f to G.ground.copy(alpha = 0.3f), 0.3f to G.ground.copy(alpha = 0.12f), 0.56f to G.ground.copy(alpha = 0.8f), 0.7f to G.ground, 1f to G.ground)))
        // Down among the rows the page folds: its words go, and the title stands small at the top.
        if (section == null) Box(Modifier.padding(start = G.titleX, top = G.safeTop + 8.dp).graphicsLayer { alpha = ((folded() - 130.dp.toPx()) / 90.dp.toPx()).coerceIn(0f, 1f) }.clearAndSetSemantics { }) {
            // Beside a print the words have the room to stay.
            if (print && !item.isSeries) app.aurora.tv.ui.components.OnBill { Column(Modifier.padding(top = 48.dp).width(app.aurora.tv.ui.components.STORY)) { TitleArt(item, maxWidth = 380.dp, height = 88.dp); Gap(h = TitlePage.LINE); FactLine(item, watched = watched) } }
            else TitleArt(item, maxWidth = 220.dp, height = 40.dp, /* The name stands on what is left of its picture. */ plain = !framed || print)
        }
        if (section == null) BoxWithConstraints(Modifier.fillMaxSize()) {
          val screenH = maxHeight
          // The page scrolls: a long synopsis never pushes the tabs off screen, and a series'
          // episodes sit under the buttons, as on Netflix, Max and Disney+.
          Column(Modifier.fillMaxSize().verticalScroll(page)) {
            // The words stand low on the page, so the picture has the top of it.
            CompositionLocalProvider(app.aurora.tv.ui.components.LocalOnArt provides (paper && !print), app.aurora.tv.ui.components.LocalPaper provides print) { Box(Modifier.fillMaxWidth().onPlaced { app.aurora.tv.ui.components.TitleFoot.of(it) }.graphicsLayer { alpha = 1f - ((folded() - 40.dp.toPx()) / 120.dp.toPx()).coerceIn(0f, 1f) }) {
            Column(Modifier.heightIn(min = screenH - TitlePage.under(item.isSeries, /* The shelf keeps its place while it is on its way: the page never moves up as it comes. */ item.isSeries || shelf.isNotEmpty() || similar.load is Load.Loading)).padding(start = G.titleX, top = G.safeTop, bottom = TitlePage.FOOT).width(if (print) app.aurora.tv.ui.components.STORY else 480.dp), verticalArrangement = Arrangement.Bottom) {
                TitleArt(item, maxWidth = TitlePage.wide(item.isSeries), height = TitlePage.high(item.isSeries), modifier = Modifier.onGloballyPositioned { if (nav.here == pageKey) { app.aurora.tv.ui.nav.Lift.landing = it.boundsInRoot(); if (page.value == 0) TitlePage.last[item.isSeries] = it.boundsInRoot() } }
                    // While the lettering is on its way it is there and not here.
                    .graphicsLayer { alpha = if (nav.here == pageKey && app.aurora.tv.ui.nav.Lift.aloft) 0f else 1f })
                Gap(h = TitlePage.LINE)
                val full = graph.settings.fullFacts
                // With MDBList's scores on the page the one score of the short line would stand there twice.
                val moreLine = more.coming || more.ratings.isNotEmpty()
                if (!full) Column(Modifier.arrives(0)) {
                    FactLine(item, score = !moreLine, watched = watched)
                    if (moreLine) { Gap(h = 8.dp); app.aurora.tv.ui.components.ScoreLines(item, more, if (item.isSeries) 2 else 3) }
                }
                else Column(Modifier.arrives(0)) {
                    val rank = app.aurora.tv.ui.components.calloutOf(item)
                    if (rank != null) { T(rank.short, Type.label, color = G.accent); Gap(h = 8.dp) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MetaLine(item, ends = true, version = autoVersion.takeIf { versions.size > 1 })
                        // Seen it: said once, beside the facts. Marking it unwatched lives under More.
                        if (watched) { Gap(w = 12.dp); Icon(Icons.check, 16.dp, G.accent); Gap(w = 4.dp); T("Watched", Type.meta, color = app.aurora.tv.ui.components.billInk()) }
                    }
                    app.aurora.tv.ui.components.MatchLine(item, full = true)
                    if (graph.settings.showScores) { Gap(h = 8.dp); if (moreLine) app.aurora.tv.ui.components.ScoreLines(item, more, if (item.isSeries) 1 else 2) else RatingsStrip(item, full = true, max = 5) }
                    moodLine(item, 5).takeIf { it.isNotEmpty() }?.let { Gap(h = 8.dp); T(it, Type.caption, color = app.aurora.tv.ui.components.billDim()) }
                }
                app.aurora.tv.ui.title.TitleHonours(item, more)
                Gap(h = 12.dp)
                Column(Modifier.arrives(1).widthIn(max = app.aurora.tv.ui.components.STORY)) {
                if (item.isSeries && next != null) {
                    T("${next.episodeLabel ?: ""}  ${next.title}".trim(), Type.label, color = app.aurora.tv.ui.components.billInk())
                    Gap(h = 4.dp)
                    Synopsis(next.overview ?: item.overview.orEmpty(), 2) { synopsis = true }
                } else if (plotHidden) HiddenPlot { plotShown = true }
                else Synopsis(item.overview ?: item.tagline.orEmpty(), 2) { synopsis = true }
                }
                if (progress != null) Column(Modifier.arrives(1)) { Gap(h = 12.dp); ProgressLine(progress, Modifier.size(200.dp, 4.dp), track = if (app.aurora.tv.ui.components.LocalPaper.current) G.fill(0.16f) else Color(0x59FFFFFF), color = if (app.aurora.tv.ui.components.LocalPaper.current) G.accent else app.aurora.tv.ui.components.filmLine(target, item)); Gap(h = 8.dp); app.aurora.tv.ui.components.LeftLine(if (item.isSeries) target.copy(type = item.type) else target) }
                if (full) {
                    // A series gives these two lines to its episodes, which then show at the foot of the page. Cast and crew holds the names.
                    val stars = if (item.isSeries) emptyList() else item.cast.take(3)
                    val makers = if (item.isSeries) emptyList() else item.crew.filter { it.job.equals("Director", true) || it.job.equals("Creator", true) }
                    if (graph.settings.brandLogos && (stars.isNotEmpty() || makers.isNotEmpty())) { Gap(h = 12.dp); FaceLine(stars, makers) }
                    else {
                        // With Logos and faces off, the same people in type.
                        if (stars.isNotEmpty()) { Gap(h = 8.dp); T("Starring: " + stars.joinToString(", ") { it.name }, Type.caption, color = app.aurora.tv.ui.components.billDim(), maxLines = 1) }
                        if (makers.isNotEmpty()) T((if (makers.first().job.equals("Creator", true)) "Created by: " else "Director: ") + makers.joinToString(", ") { it.name }, Type.caption, color = app.aurora.tv.ui.components.billDim(), maxLines = 1)
                    }
                }
                TitleDataLines(item, Modifier.arrives(1), playFocus)
                Gap(h = TitlePage.BUTTONS)
                // The buttons may run wider than the text column; they spill right over the backdrop rather than squash.
                if (!rateOpen) Row(Modifier.wrapContentWidth(Alignment.Start, unbounded = true).arrives(2) /* On its own full width: a sheet as wide as the column would cut the last buttons. */, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    PillButton(playLabel, Icons.play, lead = true, onClick = { nav.go(Route.Player(PlayRequest(target.id, fileId = pickedFile))) }, modifier = Modifier.onFocusChanged { playHas = it.hasFocus }, focusRequester = playFocus)
                    // Five buttons at most, each with its name. In the middle of something the second starts it over; before that it shows the trailer.
                    val kid = graph.kids
                    if (resumable) PillButton("Start over", Icons.toStart, onClick = { nav.go(Route.Player(PlayRequest(target.id, startAt = 0.0, fileId = pickedFile))) }, label = "Play from the start")
                    else if (hasTrailer && !kid) PillButton("Trailer", Icons.film, onClick = { showTrailer() })
                    if (kid && item.isSeries && "series" in graph.features.shuffle) PillButton("Shuffle", Icons.shuffle, onClick = {
                        app.aurora.tv.ui.components.startShuffle(graph.catalog, nav, scope, "series", item.id)
                    })
                    // A trailer on YouTube leaves the app, and Kids mode with it: there, only a trailer the server holds.
                    if (kid && !resumable && item.bestTrailer() is app.aurora.silo.Extra) PillButton("Trailer", Icons.film, onClick = { showTrailer() })
                    PillButton("My List", if (inList) Icons.check else Icons.plus, active = inList, label = if (inList) "Remove from My List" else "Add to My List",
                        onClick = { app.aurora.tv.ui.components.MyList.set(graph.catalog, scope, item.id, !inList, item.title) })
                    // The thumb you gave stands on the button itself.
                    if (!kid) thumbOf(rating).let { t -> PillButton(if (t == null) "Rate" else "Rated", when (t) { Thumb.Down -> Icons.thumbDown; Thumb.Love -> Icons.thumbsTwo; else -> Icons.thumbUp }, active = t != null,
                        label = if (t == null) "Rate" else "Your rating: ${t.label}. Change it", onClick = { cameFrom = "rate"; rateOpen = true }, focusRequester = rateFocus) }
                    if (moreOptions.isNotEmpty()) PillButton("More", Icons.menuKey, onClick = { moreOpen = true }, focusRequester = moreFocus)
                } else RateRow(thumbOf(rating)) { chosen ->
                    rateOpen = false
                    val before = rating
                    val score = if (chosen == thumbOf(before)) null else chosen.score // choosing the same thumb clears it
                    rating = score
                    scope.launch {
                        runCatching { graph.catalog.setRating(item.id, score); graph.forgetDiscovery() }
                            .onSuccess {
                                app.aurora.tv.ui.components.Undo.after(if (score == null) "Rating removed" else "You said: ${chosen.label}", item.title) {
                                    rating = before
                                    graph.scope.launch { runCatching { graph.catalog.setRating(item.id, before); graph.forgetDiscovery() }.onSuccess { Toast.show("Your rating is as it was") }.onFailure { rating = score; Toast.show("Couldn\u2019t reach Silo. Your rating has not changed.") } }
                                }
                            }
                            .onFailure { rating = before; Toast.show("Couldn\u2019t reach Silo. Your rating has not changed.") }
                    }
                }
                val density = LocalDensity.current
                androidx.compose.foundation.layout.Spacer(Modifier.onGloballyPositioned { app.aurora.tv.ui.components.TitleFoot.under(it, density) }.height(4.dp))
                val tabs = buildList {
                    if (item.isSeries) add(Section.Episodes)
                    if (box != null && box.items.size > 1) add(Section.Collection)
                    // A film's similar titles are the row at the foot of its page: a tab with the same name would say it twice.
                    if (item.isSeries) add(Section.More)
                    if (item.cast.isNotEmpty() || item.crew.isNotEmpty()) add(Section.Cast)
                    add(Section.AlsoIn)
                    if (item.extras.isNotEmpty()) add(Section.Extras)
                    if (hasMoments(graph.settings, item)) add(Section.Moments)
                    add(Section.About)
                    if (item.isSeries && graph.settings.episodeScores && graph.seriesBook.marks) add(Section.Scores)
                }
                // Down past the tabs moves on to the shelf under them: the episode that is due for a series, similar titles for a film.
                // A film with nothing like it on the server opens its first tab instead.
                // Five tabs run wider than the text column. They spill right, as the buttons do, and never squash.
                CompositionLocalProvider(app.aurora.tv.ui.components.LocalOnArt provides false) { Row(Modifier.padding(top = TitlePage.tabs()).offset(x = (-12).dp).wrapContentWidth(Alignment.Start, unbounded = true).arrives(3).onPreviewKeyEvent { e ->
                    if (!item.isSeries && shelf.isEmpty() && e.type == KeyEventType.KeyDown && e.key == Key.DirectionDown) {
                        val s = tabFocused?.takeIf { it in tabs } ?: tabs.first(); cameFrom = s.name; section = s; true
                    } else if (item.isSeries && e.type == KeyEventType.KeyDown && e.key == Key.DirectionDown) runCatching { due.requestFocus() }.getOrDefault(false)
                    else false
                }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    tabs.forEach { s ->
                        SectionTab(if (s == Section.Episodes) "All episodes" else s.label, tabFocus.getValue(s), onFocus = { if (it) tabFocused = s }) { cameFrom = s.name; section = s }
                    }
                } }
            }
            // On the line of the tabs, at their far end and off the picture: where this film stands on its saga's road.
            if (!graph.kids && !item.isSeries && (settled || keyed)) SagaMark(item, Modifier.align(Alignment.BottomEnd).padding(end = G.safeX, bottom = 16.dp).arrives(3))
            } }
            // Only once this page is the current one again. In the moment of the press the card still has focus, so it would
            // say at once that it has it back, and the page would come back without knowing where it was left.
            val returned = leftFrom?.takeIf { nav.current == mine }
            if (settled || keyed) Column(Modifier.onFocusChanged { below = it.hasFocus }.arrives(4, beat = 0)) {
                LaunchedEffect(Unit) { deal.out() }
                if (item.isSeries) InlineEpisodes(item, next, deal, changed, marked, due, returned?.takeIf { it.startsWith("ep|") }?.drop(3), onLeave = { c -> leftFrom = c?.let { "ep|$it" } }, onMarked = { changed++; reload() }) { menu = it }
                else if (shelf.isNotEmpty()) InlineMore(shelf, deal, alike.size, shelfState, shelfAll, returned?.takeIf { it.startsWith("card|") }?.drop(5), onLeave = { c -> leftFrom = c?.let { "card|$it" } }, onAll = { cameFrom = "shelf"; section = Section.More }) { menu = it }
            }
          }
            LaunchedEffect(rateOpen) {
                if (!rateOpen) {
                    if (leftFrom != null && cameFrom == null) {
                        // The row draws, takes focus and says so by clearing the mark. If the card has gone, Play takes it.
                        kotlinx.coroutines.withTimeoutOrNull(1_200L) { androidx.compose.runtime.snapshotFlow { leftFrom }.first { it == null } }
                        if (leftFrom == null) return@LaunchedEffect
                        leftFrom = null
                    }
                    val back = when (val c = cameFrom) {
                        null -> playFocus
                        "rate" -> rateFocus
                        "shelf" -> shelfAll
                        else -> runCatching { tabFocus[Section.valueOf(c)] }.getOrNull() ?: playFocus
                    }
                    cameFrom = null
                    back.focusSoon()
                }
            }
        } else {
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to G.ground.copy(alpha = if (framed) 1f else 0.9f), 0.6f to G.ground.copy(alpha = if (framed) 1f else 0.8f), 1f to G.ground.copy(alpha = if (framed) 1f else 0.66f))))
            Column(Modifier.fillMaxSize().padding(top = G.safeTop + 8.dp)) {
                Column(Modifier.padding(start = G.titleX, bottom = 16.dp)) {
                    TitleArt(item, maxWidth = 220.dp, height = 40.dp, plain = true)
                    Gap(h = 12.dp)
                    T(section!!.label, Type.headline)
                }
                when (section!!) {
                    Section.Episodes -> EpisodesPanel(item, next, changed, onMarked = { changed++; reload() }) { menu = it }
                    Section.Collection -> CollectionPanel(box!!, item) { menu = it }
                    Section.Cast -> app.aurora.tv.ui.title.CastHere(item, next) { CastPanel(item) { menu = it } }
                    Section.More -> MorePanel(item, gone) { menu = it }
                    Section.AlsoIn -> AlsoInPanel(item) { menu = it }
                    Section.Extras -> ExtrasPanel(item)
                    Section.Moments -> TitleMoments(item)
                    Section.About -> AboutPanel(item, more)
                    Section.Scores -> EpisodeScoresPanel(item)
                }
            }
        }
        ActionPanel(menu, menu?.let { cardActions(it, null, graph.catalog, nav, scope, hide = { k -> gone = gone + k }, refresh = { similar.retry(); changed++ }, canClearProgress = graph.features.clearProgress, unhide = { k -> gone = gone - k }) }.orEmpty()) { menu = null }
        ReportProblemPanel(item.takeIf { report }, fileId = pickedFile) { report = false }
        SynopsisPanel(item.takeIf { synopsis }, next?.takeIf { item.isSeries }) { synopsis = false }
        AllowancesPanel(item.takeIf { allow }) { allow = false }
        RequestPanel(askFor, onClose = { askFor = null })
        val undo = remember(moreOpen) { app.aurora.tv.ui.components.Undo.line(item.title) }
        OptionPanel(if (moreOpen) "More" else null, listOfNotNull(undo?.let { "undo" to it }) + moreOptions, null, onMore, ticks = false, icons = MORE_ICONS) { moreOpen = false }
        // Two lines a file: the cut and the picture, then the sound and the length. One line cut the sound off.
        OptionPanel(if (versionsOpen) "Version" else null, versions.map { it.fileId to versionLabel(it, sound = false, length = false) },
            autoVersion?.fileId, { pickedFile = it; PickedVersions[item.id] = it }, notes = versionNotes(versions).mapValues { (id, said) ->
                // Which file the line does not carry is said where it is picked by hand.
                if (versions.firstOrNull { it.fileId == id }?.let { app.aurora.silo.lounge.VersionPick.carries(graph.lineKbps(), it) } == false) "$said · Needs a faster connection" else said
            }) { versionsOpen = false }
    }
}

/** The signs of the More menu: the ones a card's own menu has for the same things. */
private val MORE_ICONS = mapOf("undo" to Icons.restart, "watched" to Icons.check, "trailer" to Icons.film, "shuffle" to Icons.shuffle, "incognito" to Icons.incognito, "version" to Icons.film,
    "hide" to Icons.eyeOff, "report" to Icons.flag, "allow" to Icons.person, "missing" to Icons.plus, "road" to Icons.road)

/** Titles like this film, in a row at the foot of its page. Past the first fourteen, a last tile opens them all as a grid. */
@Composable
private fun InlineMore(list: List<Item>, deal: app.aurora.tv.ui.nav.Deal, total: Int, state: androidx.compose.foundation.lazy.LazyListState, allFocus: FocusRequester, from: String?, onLeave: (String?) -> Unit, onAll: () -> Unit, onMenu: (Item) -> Unit) {
    val nav = LocalNav.current
    val pad = G.titleX
    val whole = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth()
        .bringIntoViewRequester(whole)
        .onFocusChanged { if (it.hasFocus) scope.launch { kotlinx.coroutines.delay(40); whole.bringIntoView() } }
        .padding(top = 8.dp, bottom = 32.dp)) {
        T("More like this", Type.heading, Modifier.padding(start = pad, bottom = 8.dp), color = G.ink)
        CardRow(Modifier.focusRestorer(), state = state, contentPadding = PaddingValues(start = pad, end = pad, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            items(list.size, key = { list[it].id }) { i ->
                val m = list[i]
                if (!deal.has(i)) { Box(Modifier.size(G.posterW, G.posterH)); return@items }
                val fr = remember { FocusRequester() }
                app.aurora.tv.ui.components.PosterCard(m, onClick = { onLeave(m.id); nav.go(Route.Details(m.detailTarget)) }, onMenu = { onMenu(m) }, focusRequester = fr)
                if (m.id == from) LaunchedEffect(Unit) { takeBack(fr) { onLeave(null) } }
            }
            // The server knows more than the row holds: the last tile opens them all as a grid.
            if (total > list.size) item(key = "all") { SeeAllTile(total, "More like this", G.posterW, G.posterH, Modifier.focusRequester(allFocus), onClick = onAll) }
        }
    }
}

/** Asks until the card has focus: for some frames after Back the page above still holds it. */
private suspend fun takeBack(fr: FocusRequester, done: () -> Unit) {
    kotlinx.coroutines.withTimeoutOrNull(1_000L) { while (!fr.focusSoon()) kotlinx.coroutines.delay(60) }?.let { done() }
}

/** Where a series' framed picture ends once its episodes have the page: over their seasons. */
private val SHOW_FOOT = 124.dp

/** How long focus rests on a season before its episodes show. */
private const val SEASON_REST_MS = 450L

/**
 * A series' episodes under its buttons: season chips, then a row of episodes that opens
 * on the one you're up to. OK plays; Menu or a long press marks one watched.
 */
@Composable
private fun InlineEpisodes(series: Item, next: Item?, deal: app.aurora.tv.ui.nav.Deal, changed: Int = 0, marked: Boolean? = null, due: FocusRequester, from: String? = null, onLeave: (String?) -> Unit = {}, onMarked: () -> Unit = {}, onMenu: (Item) -> Unit) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val seasons = rememberLoader(series.id to "inline") { graph.catalog.seasons(series.id).sortedBy { if (it.isSpecials) 9999 else it.number } }
    val facts = rememberSeriesFacts(series)
    var season by rememberSaveable(series.id) { mutableStateOf(next?.seasonNumber ?: series.playSeasonNumber) }
    val seasonList = (seasons.load as? Load.Ready)?.value
    LaunchedEffect(seasonList) {
        if (season == null || seasonList?.none { it.number == season } == true) season = seasonList?.firstOrNull { !it.isSpecials }?.number ?: seasonList?.firstOrNull()?.number
    }
    val key = "${series.id}|$season|${graph.demo}|${graph.store.profile?.id}"
    val episodes = rememberLoader(series.id to season, initial = remember(key) { DetailsMemo.foot(key) }) {
        (season?.let { graph.catalog.episodes(series.id, it) } ?: emptyList()).also { if (it.isNotEmpty()) DetailsMemo.foot(key, it) }
    }
    LaunchedEffect(changed) { if (changed > 0) episodes.retry() }
    val upTo = remember { FocusRequester() }
    var inside by remember { mutableStateOf(from != null) }
    val on = remember { FocusRequester() }
    val pad = G.titleX
    // Focus on a card alone would scroll just the picture into view; show the whole shelf, labels included.
    val whole = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth()
        .bringIntoViewRequester(whole)
        .onFocusChanged { inside = it.hasFocus; if (it.hasFocus) scope.launch { kotlinx.coroutines.delay(40); whole.bringIntoView() } }
        .padding(top = 8.dp, bottom = 32.dp)) {
        // The chips name the season, so the row needs no heading over them. One season has none, and says so itself.
        if (seasonList != null && seasonList.size == 1) T("Episodes", Type.heading, Modifier.padding(start = pad, bottom = 12.dp), color = G.ink)
        // At rest one quiet line says which season this is, and of how many. The way down goes past it to the episode you
        // are up to, and the seasons come up over the row: one Up, then Left and Right change them.
        if (seasonList != null && seasonList.size > 1) Box(Modifier.height(if (inside) 48.dp else 28.dp), contentAlignment = Alignment.CenterStart) {
            if (!inside) {
                val now = seasonList.firstOrNull { it.number == season }
                val many = seasonList.count { !it.isSpecials }
                T(when { now == null -> "Episodes"; now.isSpecials || now.number > many -> seasonName(now); else -> "${seasonName(now)} of $many" }, Type.heading, Modifier.padding(start = pad), color = G.ink)
            }
            SeasonRest(facts, season, inside)
            // Resting on another season shows it, as a glance along a shelf would.
            var rest by remember { mutableStateOf<Int?>(null) }
            LaunchedEffect(rest) { rest?.let { kotlinx.coroutines.delay(SEASON_REST_MS); season = it } }
            val at = seasonList.indexOfFirst { it.number == season }
            CardRow(Modifier.focusRestorer(on).graphicsLayer { alpha = if (inside) 1f else 0f }, state = rememberLazyListState((at - 2).coerceAtLeast(0)), contentPadding = PaddingValues(horizontal = pad), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(seasonList.size) { i ->
                    val s = seasonList[i]
                    Chip(s.title.ifBlank { if (s.isSpecials) "Specials" else "Season ${s.number}" } + seasonTail(facts, s), s.number == season, focusRequester = if (s.number == season) on else null,
                        onLong = if (graph.kids) null else ({ askSeasonMark(scope, graph.catalog, series, s, onMarked) }),
                        onFocus = { if (it) rest = s.number else if (rest == s.number) rest = null }) { season = s.number }
                }
            }
        }
        when (val l = episodes.load) {
            Load.Loading -> Box(Modifier.height(214.dp).padding(start = pad)) { Spinner(24.dp) }
            is Load.Failed -> ErrorPanel(l.error, episodes::retry, Modifier.padding(start = pad), grab = false)
            is Load.Ready -> {
                val list = remember(l.value, marked) { l.value.map { it.marked(marked) } }
                val nextAt = list.indexOfFirst { it.id == next?.id }.let { if (it < 0) (list.indexOfLast { e -> e.played } + 1).coerceAtMost(list.lastIndex) else it }.coerceAtLeast(0)
                // A new season starts at its own place, never at the last season's scroll (the Cube showed episodes 21 to 23 of Season 2).
                val state = androidx.compose.runtime.key(season, list.firstOrNull()?.id) { rememberLazyListState((nextAt - 1).coerceAtLeast(0)) }
                val spoilerSafe = graph.settings.spoilerSafe || graph.features.hideEpisodeImages || graph.features.hideEpisodeText
                CardRow(Modifier.fadeEdges(top = 0.dp, bottom = 0.dp, start = 48.dp, startAt = 20.dp).focusRequester(due).focusRestorer(upTo), state = state, contentPadding = PaddingValues(start = pad, end = pad, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    itemsIndexed(list, key = { _, e -> e.id }) { i, e ->
                        if (!deal.has(i - (nextAt - 1).coerceAtLeast(0))) { Box(Modifier.size(320.dp, 180.dp)); return@itemsIndexed }
                        // A card gone by on the left keeps its picture for a moment and never half a sentence.
                        val words = Modifier.graphicsLayer { alpha = if ((state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == i }?.offset ?: 0) < -8) 0f else 1f }
                        val back = remember { FocusRequester() }
                        // Up from any episode is the season that shows, even where a tab further up stands straighter over the card.
                        EpisodeCard(e, series, if (seasonList != null && seasonList.size > 1) on else null, spoilerSafe && i > nextAt && !e.played && e.progress == null, if (e.id == from) back else if (i == nextAt) upTo else null, words, onMenu = { onMenu(e) }) {
                            onLeave(e.id); nav.go(Route.Player(PlayRequest(e.id)))
                        }
                        if (e.id == from) LaunchedEffect(Unit) { takeBack(back) { onLeave(null) } }
                    }
                }
            }
        }
    }
}

/** The episode as it stands once the whole series has been marked. Null: as the server has it. */
internal fun Item.marked(on: Boolean?): Item =
    if (on == null || (played == on && progress == null)) this
    else copy(userState = (userState ?: app.aurora.silo.UserState()).copy(played = on), userData = userData?.copy(played = on), positionSeconds = 0.0)

/** "Episode 4, Lost bearings, 48 minutes, watched". */
internal fun spokenEpisode(e: Item): String = listOfNotNull("Episode ${e.episodeNumber ?: ""}".trim(), e.title, runtimeText(e.totalSeconds).ifBlank { null },
    when { e.progress != null -> "${((e.progress ?: 0f) * 100).toInt()}% watched"; e.played -> "watched"; else -> null }).joinToString(", ")

@Composable
private fun EpisodeCard(e: Item, series: Item, over: FocusRequester?, hideSpoilers: Boolean, fr: FocusRequester?, words: Modifier, onMenu: () -> Unit, onClick: () -> Unit) {
    var on by remember { mutableStateOf(false) }
    Column {
        Focusable(onClick, Modifier.focusProperties { if (over != null) up = over }, focusRequester = fr, onLongClick = onMenu, onPlay = onClick, onFocus = { on = it },
            shape = app.aurora.tv.ui.components.cardShape(), scale = 1.04f, aside = androidx.compose.ui.unit.DpSize(320.dp, 180.dp), label = spokenEpisode(e)) {
            Art(e.stillUrl ?: e.backdropUrl, Modifier.fillMaxSize(), obscure = hideSpoilers)
            e.progress?.let { ProgressLine(it, Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = if (app.aurora.tv.ui.theme.Look.now.spec.cut == app.aurora.silo.look.Cut.Round) 8.dp else 32.dp, vertical = 8.dp), height = 3.dp, color = app.aurora.tv.ui.components.filmLine(e, series)) }
            if (e.played) app.aurora.tv.ui.components.WatchedMark(Modifier.align(Alignment.TopEnd))
        }
        Gap(h = 12.dp)
        Column(words.width(320.dp)) {
        T("${e.episodeNumber ?: ""}. ${e.title}".removePrefix(". "), Type.label, maxLines = 1)
        T(listOfNotNull(runtimeText(e.totalSeconds).ifBlank { null }, e.airDate?.take(10)?.let { "Aired " + shortDate(it) }).joinToString("  ·  "), Type.caption, maxLines = 1)
        // Three lines at rest, the whole of it in focus. The room for it is kept, so nothing moves.
        Box(Modifier.height(72.dp).padding(top = 4.dp)) {
            if (!hideSpoilers) e.overview?.takeIf { it.isNotBlank() }?.let { T(it, Type.caption, maxLines = if (on) 4 else 3, color = if (on) G.ink else G.inkDim) }
        }
        }
    }
}

@Composable
private fun SectionTab(label: String, fr: FocusRequester, onFocus: (Boolean) -> Unit, onClick: () -> Unit) =
    WordDoor(label, Modifier.onFocusChanged { onFocus(it.hasFocus) }, fr = fr, onClick = onClick)

@Composable
private fun RateRow(current: Thumb?, onPick: (Thumb) -> Unit) {
    val fr = remember { FocusRequester() }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Thumb.entries.forEachIndexed { i, t ->
            val icon = when (t) { Thumb.Down -> Icons.thumbDown; Thumb.Up -> Icons.thumbUp; Thumb.Love -> Icons.thumbsTwo }
            PillButton(t.label, icon, active = t == current, onClick = { onPick(t) }, focusRequester = if (i == (current?.ordinal ?: 1)) fr else null)
        }
    }
    LaunchedEffect(Unit) { fr.focusSoon() }
}

// ---------------------------------------------------------------- Episodes

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EpisodesPanel(series: Item, next: Item?, changed: Int, onMarked: () -> Unit, onMenu: (Item) -> Unit) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val density = LocalDensity.current
    val seasons = rememberLoader(series.id) { graph.catalog.seasons(series.id).sortedBy { if (it.isSpecials) 9999 else it.number } }
    val facts = rememberSeriesFacts(series)
    var season by rememberSaveable { mutableStateOf(next?.seasonNumber ?: series.playSeasonNumber) }
    val seasonList = (seasons.load as? Load.Ready)?.value
    LaunchedEffect(seasonList) { if (season == null || seasonList?.none { it.number == season } == true) season = seasonList?.firstOrNull { !it.isSpecials }?.number ?: seasonList?.firstOrNull()?.number }
    val episodes = rememberLoader(series.id to season) { season?.let { graph.catalog.episodes(series.id, it) } ?: emptyList() }
    LaunchedEffect(changed) { if (changed > 0) episodes.retry() }
    val seasonFocus = remember { FocusRequester() }
    // The episode left, else the one you are up to.
    val spot = app.aurora.tv.ui.components.rememberSpot(season)
    val scope = rememberCoroutineScope()

    fun askSeason(s: Season) = askSeasonMark(scope, graph.catalog, series, s, onMarked)

    Row(Modifier.fillMaxSize()) {
        Box(Modifier.width(220.dp).fillMaxHeight().padding(start = G.titleX - 12.dp, top = 8.dp)) {
            when (val l = seasons.load) {
                Load.Loading -> Spinner(24.dp)
                is Load.Failed -> T("Couldn’t load seasons.", Type.meta)
                // Scrolls: a soap with 30 seasons keeps the chosen one on screen.
                is Load.Ready -> {
                    val at = l.value.indexOfFirst { it.number == season }
                    val state = androidx.compose.foundation.lazy.rememberLazyListState((at - 4).coerceAtLeast(0))
                    androidx.compose.foundation.lazy.LazyColumn(state = state, verticalArrangement = Arrangement.spacedBy(4.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 60.dp)) {
                        items(l.value.size) { i ->
                            val s = l.value[i]
                            SeasonRow(s, s.number == season, if (s.number == season) seasonFocus else null, onMark = { askSeason(s) }, end = seasonEnd(facts, s)) { season = s.number }
                        }
                        item { SeasonNote(facts, season) }
                        item { T("Hold OK on a season to mark it.", Type.body, Modifier.padding(start = 12.dp, top = 8.dp), color = G.muted, maxLines = 4) }
                    }
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight()) {
            when (val l = episodes.load) {
                Load.Loading -> Box(Modifier.padding(24.dp)) { Spinner(28.dp) }
                is Load.Failed -> ErrorPanel(l.error, episodes::retry, Modifier.padding(24.dp))
                is Load.Ready -> {
                    val list = l.value
                    val at = spot.open(list.map { it.id }, next?.id)
                    val state = androidx.compose.runtime.key(season, list.firstOrNull()?.id) { rememberLazyListState(initialFirstVisibleItemIndex = at) }
                    val pivot = remember(density) { PivotSpec(with(density) { 80.dp.toPx() }) }
                    val spoilerSafe = graph.settings.spoilerSafe || graph.features.hideEpisodeImages || graph.features.hideEpisodeText
                    // Episodes after the next one stay hidden until reached, unless the profile turned this off.
                    val nextAt = list.indexOfFirst { it.id == next?.id }.let { if (it < 0) list.indexOfLast { e -> e.played } + 1 else it }
                    CompositionLocalProvider(LocalBringIntoViewSpec provides pivot) {
                        LazyColumn(Modifier.fadeEdges(top = 72.dp, bottom = 40.dp), state = state, contentPadding = PaddingValues(start = 12.dp, end = G.safeX, top = 8.dp, bottom = 160.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(list, key = { _, e -> e.id }) { i, e ->
                                EpisodeRow(e, series, spoilerSafe && i > nextAt && !e.played && e.progress == null, i == nextAt + 1, spot.here(e.id), onMenu = { onMenu(e) }) {
                                    nav.go(Route.Player(PlayRequest(e.id)))
                                }
                            }
                        }
                    }
                    // Once for each season opened. An episode ticked off keeps the focus it has: the list only reads itself again.
                    // A season without the episode you are up to leaves focus on the seasons, for a look along them.
                    LaunchedEffect(season) { if (spot.returning || next == null || list.any { it.id == next.id }) spot.focus.focusSoon() }
                }
            }
        }
    }
    LaunchedEffect(Unit) { seasonFocus.focusSoon() }
}

/** Asks which way, then marks every episode of [s]. Silo takes the season's own id; a server without one gets each episode in turn. */
private fun askSeasonMark(scope: kotlinx.coroutines.CoroutineScope, catalog: app.aurora.silo.Catalog, series: Item, s: Season, onMarked: () -> Unit) {
    fun set(on: Boolean) = app.aurora.tv.ui.components.mark(scope, catalog, on, "${seasonName(s)} marked as ${if (on) "watched" else "unwatched"}",
        { app.aurora.silo.WatchState.of(catalog, series.id, s) }, {
            val id = s.contentId
            if (id != null) catalog.setWatched(id, on)
            else catalog.episodes(series.id, s.number).filter { it.played != on }.forEach { catalog.setWatched(it.id, on) }
        }) { DetailsMemo.clear(); onMarked() }
    app.aurora.tv.ui.components.Confirm.ask(
        "Mark all of ${seasonName(s)}?",
        (if (s.episodeCount > 0) "${s.episodeCount} episode${if (s.episodeCount == 1) "" else "s"} of ${series.title}. " else "Every episode of this season of ${series.title}. ") +
            "Unwatched also clears their resume points. Your watch history stays.",
        // Three buttons share one line: the question above has said "mark".
        "Watched" to { set(true) }, "Unwatched" to { set(false) })
}

@Composable
private fun SeasonRow(s: Season, selected: Boolean, fr: FocusRequester?, onMark: (() -> Unit)? = null, end: String? = null, onClick: () -> Unit) {
    Focusable(onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(G.rSmall), scale = 1f, ring = false, focusRequester = fr, onLongClick = onMark) { f ->
        Row(Modifier.fillMaxWidth().turned(if (f) G.focus else Color.Transparent).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            T(seasonName(s), Type.label,
                color = when { f -> G.onFocus; selected -> G.ink; else -> G.muted }, maxLines = 1, modifier = Modifier.weight(1f))
            if (s.episodeCount > 0 || end != null) T(end ?: "${s.episodeCount}", Type.caption, color = if (f) G.onFocusDim else G.muted)
        }
    }
}

@Composable
private fun EpisodeRow(e: Item, series: Item?, hideSpoilers: Boolean, sayWhy: Boolean, modifier: Modifier, onMenu: () -> Unit, onClick: () -> Unit) {
    Focusable(onClick, modifier.fillMaxWidth(), shape = RoundedCornerShape(G.rCard), scale = 1.02f, onLongClick = onMenu, onPlay = onClick, label = spokenEpisode(e)) { f ->
        Row(Modifier.fillMaxWidth().background(if (!f) Color.Transparent else if (app.aurora.tv.ui.theme.Look.now.spec.light) G.surface else G.fill(0.15f)).padding(8.dp)) {
            Box(Modifier.size(176.dp, 99.dp).clip(RoundedCornerShape(G.rSmall))) {
                Art(e.stillUrl ?: e.backdropUrl, Modifier.fillMaxSize(), obscure = hideSpoilers)
                if (hideSpoilers && !f) Box(Modifier.align(Alignment.Center).size(30.dp).background(Color(0x80000000), RoundedCornerShape(G.rCard)), contentAlignment = Alignment.Center) {
                    Icon(Icons.eyeOff, 16.dp, G.onArt)
                }
                e.progress?.let { ProgressLine(it, Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(8.dp), height = 3.dp, color = app.aurora.tv.ui.components.filmLine(e, series)) }
                if (e.played) app.aurora.tv.ui.components.WatchedMark(Modifier.align(Alignment.TopEnd))
            }
            Gap(w = 16.dp)
            Column(Modifier.weight(1f).padding(top = 2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T("${e.episodeNumber ?: ""}. ${e.title}".removePrefix(". "), Type.label, maxLines = 1, modifier = Modifier.weight(1f))
                    T(runtimeText(e.totalSeconds), Type.caption)
                }
                Gap(h = 8.dp)
                // Said once, on the first of them: the crossed-out eye says it on the rest.
                if (hideSpoilers) { if (sayWhy) T("From here on, descriptions wait until you reach the episode.", Type.meta, color = G.muted, maxLines = 2) }
                else T(e.overview.orEmpty(), Type.meta, maxLines = 3)
                e.airDate?.take(10)?.let { Gap(h = 4.dp); T("Aired ${shortDate(it)}", Type.caption) }
            }
        }
    }
}

// ---------------------------------------------------------------- More, extras, about

@Composable
private fun MorePanel(item: Item, gone: Set<String>, onMenu: (Item) -> Unit) {
    val graph = LocalGraph.current
    val l = rememberLoader(item.id) { graph.catalog.moreLikeThis(item.id) }
    val list = (l.load as? Load.Ready)?.value.orEmpty().filter { "*|${it.detailTarget}" !in gone }
    val place = rememberPlace(list.size)
    when (val s = l.load) {
        Load.Loading -> Box(Modifier.padding(start = G.titleX)) { Spinner(28.dp) }
        is Load.Failed -> ErrorPanel(s.error, l::retry, Modifier.padding(start = G.titleX), grab = false)
        is Load.Ready -> if (s.value.isEmpty()) T("No similar titles on your server yet.", Type.body, Modifier.padding(start = G.titleX))
        else {
            CardGrid(null, list, topPad = 4.dp, startAt = place.at, mark = place::mark, onMenu = onMenu)
            LaunchedEffect(Unit) { place.fr.focusSoon() }
        }
    }
}

/**
 * The collections that hold this title, Silo's own and the family's, and a tile to add it to
 * one of this profile's collections. With one collection, a few of its other titles follow.
 */
@Composable
private fun AlsoInPanel(item: Item, onMenu: (Item) -> Unit) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    val l = rememberLoader(item.id to tick) { graph.catalog.itemCollections(item.id) }
    var own by remember { mutableStateOf<List<app.aurora.silo.PersonalCollection>?>(null) }
    val spot = app.aurora.tv.ui.components.rememberSpot()
    Box(Modifier.fillMaxSize()) {
        Column {
            when (val s = l.load) {
                Load.Loading -> Spinner(28.dp, modifier = Modifier.padding(start = G.titleX))
                is Load.Failed -> Box(Modifier.padding(start = G.titleX)) { ErrorPanel(s.error, l::retry, grab = false) }
                is Load.Ready -> {
                    val v = s.value
                    spot.open(v.items.map { it.id } + ADD_TO + v.previewItems.map { "in|${it.id}" })
                    T(if (v.items.isEmpty()) "Not in any collection yet." else if (v.items.size == 1) "In 1 collection" else "In ${v.items.size} collections", Type.meta, Modifier.padding(start = G.titleX))
                    Gap(h = 12.dp)
                    CardRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(start = G.titleX, end = G.safeX), horizontalArrangement = Arrangement.spacedBy(G.cardGap + 8.dp)) {
                        items(v.items.size) { i ->
                            val c = v.items[i]
                            app.aurora.tv.ui.components.CollectionCard(c, spot.here(c.id)) { nav.go(Route.Collection(c.id, c.title, server = c.source != "user")) }
                        }
                        item {
                            Focusable({
                                scope.launch {
                                    val mine = runCatching { graph.catalog.ownCollectionsFor(item.id) }.getOrDefault(emptyList())
                                    if (mine.isEmpty()) Toast.show("No collections of your own yet. Make one in Silo, then add titles here.") else own = mine
                                }
                            }, spot.here(ADD_TO).size(G.cardW, G.cardH), label = "Add to a collection") { f ->
                                Column(Modifier.fillMaxSize().turned(if (f) G.focus else G.fill(0.08f)), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    Icon(Icons.plus, 28.dp, if (f) G.onFocus else G.ink)
                                    Gap(h = 8.dp)
                                    T("Add to a collection", Type.label, color = if (f) G.onFocus else G.ink, maxLines = 2)
                                }
                            }
                        }
                    }
                    if (v.previewItems.isNotEmpty() && v.items.size == 1) {
                        Gap(h = 16.dp)
                        T("More from ${v.items[0].title}", Type.title, Modifier.padding(start = G.titleX))
                        Gap(h = 8.dp)
                        CardRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(start = G.titleX, end = G.safeX), horizontalArrangement = Arrangement.spacedBy(G.cardGap + 8.dp)) {
                            items(v.previewItems.size) { i -> val it = v.previewItems[i]
                                app.aurora.tv.ui.components.TitleCard(it, onClick = { nav.go(Route.Details(it.detailTarget)) }, modifier = spot.here("in|${it.id}"), onMenu = { onMenu(it) }, onPlay = app.aurora.tv.ui.components.playKey(it))
                            }
                        }
                    }
                    LaunchedEffect(Unit) { spot.focus.focusSoon() }
                }
            }
        }
        val o = own
        OptionPanel(if (o != null) "Add to a collection" else null, o.orEmpty().map { it.id to it.name }, null, onPick = { id ->
            val c = o?.firstOrNull { it.id == id } ?: return@OptionPanel
            val on = c.contains != true
            fun flip(v: Boolean) { own = own?.map { if (it.id == id) it.copy(contains = v, itemCount = (it.itemCount + if (v) 1 else -1).coerceAtLeast(0)) else it } }
            flip(on)
            scope.launch {
                runCatching { graph.catalog.setInCollection(c, item.id, on) }
                    .onSuccess { Toast.show(if (on) "Added to ${c.name}" else "Removed from ${c.name}") }
                    .onFailure { flip(!on); Toast.show("Couldn’t change ${c.name}. Try again.") }
            }
        }, checked = o.orEmpty().filter { it.contains == true }.map { it.id }.toSet()) { own = null; tick++ }
    }
}

@Composable
private fun ExtrasPanel(item: Item) {
    val nav = LocalNav.current
    val place = rememberPlace(item.extras.size)
    CardRow(Modifier.padding(top = 8.dp), state = rememberLazyListState((place.at - 1).coerceAtLeast(0)), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = G.safeX), horizontalArrangement = Arrangement.spacedBy(G.cardGap + 8.dp)) {
        items(item.extras.size) { i -> val x = item.extras[i]
            Column(Modifier.width(G.cardW)) {
                Focusable({ nav.go(Route.Player(PlayRequest(x.contentId))) }, place.mark(i).size(G.cardW, G.cardH), label = "Play ${x.title}") {
                    Art(x.stillUrl ?: item.backdropUrl, Modifier.fillMaxSize())
                }
                Gap(h = 8.dp)
                T(x.title ?: x.kind.replaceFirstChar { it.uppercase() }, Type.meta, maxLines = 2)
            }
        }
    }
    LaunchedEffect(Unit) { place.fr.focusSoon() }
}

@Composable
private fun AboutPanel(item: Item, more: app.aurora.tv.ui.components.MoreScores) {
    val density = LocalDensity.current.density
    val fr = remember { FocusRequester() }
    val v = item.versions.firstOrNull()
    // One focusable column so Back and the remote behave, with the facts set out in two columns.
    // Longer than the screen, it moves under Up and Down: every fact is within reach.
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    Focusable({}, Modifier.padding(start = G.titleX, end = G.safeX).fillMaxSize().fadeEdges(top = 24.dp, bottom = 48.dp, moved = { scroll.value > 0 }).onPreviewKeyEvent { e ->
        val by = when (e.key) { Key.DirectionDown -> if (scroll.canScrollForward) 160 else 0; Key.DirectionUp -> if (scroll.canScrollBackward) -160 else 0; else -> 0 }
        if (by != 0 && e.type == KeyEventType.KeyDown) scope.launch { scroll.animateScrollBy(by * density) }
        by != 0
    }, scale = 1f, ring = false, focusRequester = fr) {
        Row(Modifier.fillMaxWidth().verticalScroll(scroll).padding(top = 8.dp, bottom = 60.dp)) {
            Column(Modifier.weight(1f).padding(end = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Fact("About", item.overview ?: "")
                Fact("Cast", item.cast.take(10).joinToString(", ") { if (it.character.isNotBlank()) "${it.name} (${it.character})" else it.name })
                Fact("Directed by", item.crew.filter { it.job.equals("Director", true) }.joinToString(", ") { it.name })
                Fact("Written by", item.crew.filter { it.job.contains("Writ", true) || it.job.contains("Screenplay", true) }.joinToString(", ") { it.name })
            }
            Column(Modifier.width(300.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val graph = LocalGraph.current
                if (graph.settings.showMatch && !graph.kids && graph.store.profile?.isChild != true) graph.discoveryState.value?.let { d -> d.find(item)?.let { own -> d.taste.match(own)?.let { m -> Fact("Your match", listOfNotNull("$m%", d.taste.reason(own)?.text()).joinToString("  ")) } } }
                Fact("Genres", item.genres.joinToString(", "))
                Fact(if (item.isSeries) "Network" else "Studio", (item.networks + item.studios).distinct().take(3).joinToString(", "))
                val scores = app.aurora.silo.scoresOf(item, more.ratings, app.aurora.tv.ui.components.chosenScores())
                Fact("Scores", if (more.ratings.isEmpty()) item.allRatings.joinToString("\n") { "${it.name.ifBlank { it.source }}  ${it.display}" }
                    else scores.joinToString("\n") { (s, r) -> "${s.long}  ${r.display}" } + "\nFrom MDBList")
                app.aurora.tv.ui.title.HonourFacts(item, more)
                Fact("Moods and themes", item.keywords.take(8).joinToString(", "))
                Fact("Country", item.countries.joinToString(", ") { countryName(it) })
                Fact("Original language", item.originalLanguage?.let { languageName(it) }.orEmpty())
                if (item.originalTitle != null && item.originalTitle != item.title) Fact("Original title", item.originalTitle!!)
                if (item.isSeries) Fact("Status", item.showStatus.orEmpty())
                if (v != null) {
                    Fact("Video", listOfNotNull(v.resolution, v.codecVideo?.uppercase(), if (v.hdr) "HDR" else null, v.container?.uppercase()).joinToString(" · "))
                    Fact("Audio", v.audioTracks.take(4).joinToString("\n") { a ->
                        listOfNotNull(a.title ?: a.language?.uppercase(), a.codec?.uppercase(), a.layout ?: a.channels?.let { "${it}ch" }).joinToString(" · ")
                    })
                }
                item.upcomingEvent?.let { Fact("Coming up", "${it.episodeTitle ?: "New episode"} on ${it.airDate.take(10)}") }
            }
        }
    }
    LaunchedEffect(Unit) { fr.focusSoon() }
}

@Composable
private fun Fact(label: String, value: String) {
    if (value.isBlank()) return
    Column {
        T(label, Type.caption)
        Gap(h = 4.dp)
        T(value, Type.meta, color = G.ink, maxLines = 6)
    }
}

/**
 * Who is in the film and who made it, as small faces above the buttons: up to three of the
 * cast, then the director. A face the server has no photo for shows initials. The line takes
 * no focus: Cast & Crew below holds every name, each one a button.
 */
@Composable
private fun FaceLine(stars: List<CastMember>, makers: List<app.aurora.silo.CrewMember>) {
    val maker = makers.firstOrNull()
    val role = if (maker?.job.equals("Creator", true)) "Created by" else "Director"
    val spoken = listOfNotNull(stars.takeIf { it.isNotEmpty() }?.let { c -> "Starring " + c.joinToString(", ") { it.name } }, maker?.let { "$role ${it.name}" }).joinToString(". ")
    Row(Modifier.clearAndSetSemantics { contentDescription = spoken }, horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
        stars.forEach { Face(it.name, null, it.photoUrl) }
        if (maker != null) Face(maker.name, role, maker.photoUrl)
    }
}

/** A portrait with the name and the part under it, for the paused picture. */
@Composable
fun PersonFace(p: CastMember) {
    Column(Modifier.width(92.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(64.dp).clip(androidx.compose.foundation.shape.CircleShape).background(G.fill(0.22f)), contentAlignment = Alignment.Center) {
            if (p.photoUrl != null) Art(p.photoUrl, Modifier.fillMaxSize(), placeholder = Color.Transparent)
            else T(p.name.split(' ').mapNotNull { it.firstOrNull()?.uppercase() }.take(2).joinToString(""), Type.label)
        }
        Gap(h = 8.dp)
        T(p.name, Type.meta, color = G.ink, maxLines = 1, align = TextAlign.Center)
        if (p.character.isNotBlank()) T(p.character, Type.caption, color = G.inkDim, maxLines = 1, align = TextAlign.Center)
    }
}

@Composable
private fun Face(name: String, role: String?, photo: String?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(androidx.compose.foundation.shape.CircleShape).background(G.fill(0.22f)), contentAlignment = Alignment.Center) {
            if (photo != null) Art(photo, Modifier.fillMaxSize(), placeholder = Color.Transparent)
            else T(name.split(' ').mapNotNull { it.firstOrNull()?.uppercase() }.take(2).joinToString(""), Type.caption, color = G.ink, weight = androidx.compose.ui.text.font.FontWeight.Bold)
        }
        Gap(w = 8.dp)
        Column {
            if (role != null) T(role, Type.caption, color = G.muted, maxLines = 1, size = 14.sp)
            T(name, Type.caption, color = G.ink, maxLines = 1)
        }
    }
}

// ---------------------------------------------------------------- Collection and cast

/** A franchise in release order, numbered, so the order to watch is never a guess. */
@Composable
private fun CollectionPanel(box: BoxSet, current: Item, onMenu: (Item) -> Unit) {
    val nav = LocalNav.current
    Column(Modifier.padding(start = G.titleX)) {
        T(listOfNotNull(box.title, box.firstYear?.let { f -> if (box.lastYear != null && box.lastYear != f) "$f to ${box.lastYear}" else "$f" }).joinToString("  ·  "), Type.meta)
        Gap(h = 12.dp)
        // Scrolls: a franchise of ten films keeps every one reachable.
        val films = box.items.sortedBy { it.releaseDate ?: it.year?.toString() }
        val place = rememberPlace(films.size, films.indexOfFirst { it.id == current.id })
        val state = androidx.compose.foundation.lazy.rememberLazyListState((place.at - 1).coerceAtLeast(0))
        LaunchedEffect(Unit) { place.fr.focusSoon() }
        CardRow(state = state, contentPadding = androidx.compose.foundation.layout.PaddingValues(end = G.safeX), horizontalArrangement = Arrangement.spacedBy(G.cardGap + 8.dp)) {
            items(films.size) { i -> val it = films[i]
                Column(Modifier.width(G.cardW + 20.dp)) {
                    app.aurora.tv.ui.components.TitleCard(it, onClick = { nav.go(Route.Details(it.id)) }, width = G.cardW + 20.dp,
                        modifier = place.mark(i), onMenu = { onMenu(it) })
                    Gap(h = 8.dp)
                    T("${i + 1}. ${it.title}", Type.label, maxLines = 1, color = if (it.id == current.id) G.ink else G.inkDim)
                    T(listOfNotNull(it.year?.toString(), if (it.played) "Watched" else null).joinToString(" · "), Type.caption)
                }
            }
        }
    }
}

/** Everyone in front of and behind the camera. Each opens their page and what else of theirs is on the server. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun CastPanel(item: Item, onMenu: (Item) -> Unit) {
    val nav = LocalNav.current
    val graph = LocalGraph.current
    val people = item.cast.take(16) + item.crew.filter { it.job in setOf("Director", "Creator", "Writer", "Screenplay") }.map { CastMember(it.name, it.job, it.photoUrl, it.personId) }
    // A face with a page of its own takes focus. One without only stands there, unless none of them has one: the row must still scroll.
    val open = people.any { it.personId != null }
    val start = people.indexOfFirst { !open || it.personId != null }
    val place = rememberPlace(people.size, start)
    val faces = remember(people.size) { List(people.size) { FocusRequester() } }
    var on by rememberSaveable { mutableStateOf(place.at) }
    // The film under a face that opened its page: Back lands on it once the row is there again.
    var film by rememberSaveable { mutableStateOf<String?>(null) }
    var owed by remember { mutableStateOf(film) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        CardRow(
            state = rememberLazyListState((place.at - 1).coerceAtLeast(0)),
            contentPadding = PaddingValues(start = G.titleX, end = G.safeX, top = 8.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            itemsIndexed(people, key = { i, p -> "${p.personId ?: p.name}-$i" }) { i, p ->
                Column(app.aurora.tv.ui.title.laurelOn(Modifier.width(FACE), p, FACE)) {
                    val face: @Composable () -> Unit = {
                        Art(p.photoUrl, Modifier.fillMaxSize().clip(CircleShape))
                        if (p.photoUrl == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { T(p.name.split(' ').mapNotNull { it.firstOrNull()?.toString() }.take(2).joinToString(""), Type.headline, color = G.inkDim) }
                    }
                    if (open && p.personId == null) Box(Modifier.size(FACE)) { face() }
                    else Focusable({ p.personId?.let { nav.go(Route.Person(it, p.name)) } }, place.mark(i).focusRequester(faces[i]).size(FACE), shape = CircleShape,
                        onFocus = { if (it) { if (on != i) owed = null; on = i; film = null } }, label = app.aurora.tv.ui.title.castSpoken(p, listOf(p.name, p.character).filter { it.isNotBlank() }.joinToString(", "))) { face() }
                    Gap(h = 12.dp)
                    T(p.name, Type.label, maxLines = 2, align = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    if (p.character.isNotBlank()) T(p.character, Type.caption, color = G.inkDim, maxLines = 1, align = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    app.aurora.tv.ui.title.CastNote(p)
                }
            }
        }
        // What else the face in focus is in on this server. Asked once focus rests, so a run along the faces asks nothing.
        val who = people.getOrNull(on)
        val works by androidx.compose.runtime.produceState<Pair<CastMember, List<Item>>?>(null, who?.personId, graph.demo) {
            val pid = who?.personId ?: run { value = null; return@produceState }
            kotlinx.coroutines.delay(300)
            value = runCatching { graph.catalog.query(app.aurora.silo.CatalogQuery(personId = pid, sort = "release_date", limit = 14)).items }.getOrNull()
                ?.filter { it.id != item.id && it.id != item.seriesId }?.let { who to it }
        }
        androidx.compose.animation.Crossfade(works, animationSpec = androidx.compose.animation.core.tween(G.normal), label = "works") { w ->
            if (w != null) Column(Modifier.fillMaxWidth()) {
                T(if (w.second.isEmpty()) "Nothing else with ${w.first.name} on your server" else "Also with ${w.first.name}", Type.heading, Modifier.padding(start = G.titleX))
                if (w.second.isNotEmpty()) CardRow(
                    // Up from a poster returns to the face it belongs to.
                    Modifier.focusProperties { onExit = { if (requestedFocusDirection == androidx.compose.ui.focus.FocusDirection.Up) faces.getOrNull(on)?.requestFocus() } }.focusGroup(),
                    contentPadding = PaddingValues(start = G.titleX, end = G.safeX, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                    items(w.second, key = { it.id }) { t ->
                        val fr = remember { FocusRequester() }
                        app.aurora.tv.ui.components.PosterCard(t, { nav.go(Route.Details(t.detailTarget)) }, onMenu = { onMenu(t) }, focusRequester = fr, onFocus = { if (it) film = t.id })
                        if (t.id == owed) LaunchedEffect(Unit) { owed = null; fr.focusSoon() }
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) { place.fr.focusSoon() }
}

private val FACE = 112.dp

/** The tile that adds a title to a collection, among the keys of the collections it is in. */
private const val ADD_TO = "add-to"

/** Plays a YouTube trailer in the YouTube app, or says how to get one. */
/**
 * "Extended Edition · 4K HDR · 2h 41m" for a file. [short] keeps the cut's name, or the
 * resolution when there is no cut, for the button.
 */
fun versionLabel(v: app.aurora.silo.Version, short: Boolean = false, sound: Boolean = true, length: Boolean = true): String {
    val res = v.resolution?.let { r ->
        when {
            r.contains("2160") || r.contains("4k", true) -> "4K"
            r.contains("1080") -> "1080p"
            r.contains("720") -> "720p"
            else -> r
        }
    }
    val pic = listOfNotNull(res, "HDR".takeIf { v.hdr }).joinToString(" ").ifEmpty { null }
    if (short) return v.editionRaw ?: pic ?: "Version"
    val len = v.durationSeconds?.takeIf { it > 0 }?.let { s -> val m = (s / 60).toInt(); if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m" }
    // Edition, picture and length fit the panel's line; file size did not, and tells a family less.
    // Sound is named too: two files of one size often differ only there, and one of them plays as it is.
    return listOfNotNull(v.editionRaw, pic, soundLabel(v).takeIf { sound }, len.takeIf { length }).joinToString(" · ").ifEmpty { "Version" }
}

/** The second line of a file in the Version list: its sound and its length. Null when the server lists neither. */
fun versionNote(v: app.aurora.silo.Version): String? {
    val len = v.durationSeconds?.takeIf { it > 0 }?.let { s -> val m = (s / 60).toInt(); if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m" }
    return listOfNotNull(soundLabel(v), len).joinToString(" · ").ifEmpty { null }
}

/**
 * The second line of every file in the Version list. Two files which read alike, the same picture and the same
 * sound, are told apart by their size, or by their bitrate when the server lists no size.
 */
/**
 * Silo gives a file's bitrate in kilobits a second on a title's page and in bits a second on the
 * player's page. No file runs above 200 Mbps and no film below 200 kbps, so the size of the figure
 * tells which one stands here.
 */
internal fun versionKbps(raw: Long): Long = app.aurora.silo.lounge.VersionPick.kbps(raw)

/**
 * The note under each row of the version list: its sound and its size. Every row carries the size, so a smaller
 * file for a weak connection is found at a glance; the server left it out on some rows, and those rows read bare
 * beside the others (0.46.1 retest). With no size from the server, the bitrate and the length give one, marked "about".
 */
fun versionNotes(versions: List<app.aurora.silo.Version>): Map<String, String> =
    versions.mapNotNull { v -> listOfNotNull(versionNote(v), versionSize(v)).joinToString(" · ").ifEmpty { null }?.let { v.fileId to it } }.toMap()

private fun gb(b: Long): String = if (b >= 10_000_000_000L) "${b / 1_000_000_000L} GB" else "%.1f GB".format(java.util.Locale.US, b / 1e9)

/** A file's size, or one worked out from its bitrate and length, or its bitrate alone. Null when nothing is known. */
internal fun versionSize(v: app.aurora.silo.Version): String? {
    v.fileSize?.takeIf { it > 0 }?.let { return gb(it) }
    val kbps = v.bitrate?.takeIf { it > 0 }?.let { versionKbps(it) } ?: return null
    val seconds = v.durationSeconds?.takeIf { it > 0 } ?: return "${kbps / 1_000} Mbps"
    return "about " + gb((kbps * 1000 / 8 * seconds).toLong())
}

fun openYouTube(context: android.content.Context, key: String) {
    val tries = listOf("vnd.youtube:$key", "https://www.youtube.com/watch?v=$key")
    for (u in tries) {
        val ok = runCatching {
            context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(u)).apply { if (context !is android.app.Activity) addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK) })
        }.isSuccess
        if (ok) return
    }
    Toast.show("Install YouTube from the Amazon Appstore to watch trailers.")
}


private fun seasonName(s: Season) = s.title.ifBlank { if (s.isSpecials) "Specials" else "Season ${s.number}" }

/**
 * A title's own line, when it has one and it says something the plot does not open with.
 * It leads the synopsis on the title page.
 */
internal fun taglineOf(item: Item): String? {
    val t = item.tagline?.trim().orEmpty()
    val plot = item.overview?.trim().orEmpty()
    return t.takeIf { it.length in 4..120 && plot.isNotEmpty() && !plot.startsWith(it.trimEnd('.', '!', '?'), ignoreCase = true) }
}

/**
 * A synopsis split for the eye: its first sentence, which says what the title is, and the rest.
 * The rest is empty when the text is one sentence, or when the first stop comes too early or
 * too late to be a sentence worth setting apart ("Dr." is no sentence).
 */
internal fun leadOf(text: String): Pair<String, String> {
    val t = text.trim()
    // The first stop that ends a sentence of some length: "Dr." and "No." are passed over.
    for (stop in Regex("""[.!?]["'”’)]?\s+(?=["“‘(]?[A-Z0-9])""").findAll(t)) {
        val lead = t.substring(0, stop.range.last + 1).trimEnd()
        if (lead.length < 24) continue
        val rest = t.substring(stop.range.last + 1).trimStart()
        return if (lead.length <= 170 && rest.isNotEmpty()) lead to rest else t to ""
    }
    return t to ""
}

/** The synopsis as it is set: the first sentence bright, what follows dimmer. One sentence alone is set bright when it is short. */
@Composable
private fun SynopsisText(text: String, lines: Int) {
    val (lead, rest) = remember(text) { leadOf(text) }
    if (rest.isEmpty()) { T(text, Type.body, maxLines = lines, color = if (text.length <= 170) inkHere() else inkDimHere()); return }
    val lit = inkHere()
    val set = remember(text, lit) {
        androidx.compose.ui.text.buildAnnotatedString {
            pushStyle(androidx.compose.ui.text.SpanStyle(color = lit, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)); append(lead); pop()
            append(" "); append(rest)
        }
    }
    androidx.compose.foundation.text.BasicText(set, style = Type.body.copy(color = inkDimHere()), maxLines = lines, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
}

/** How long a synopsis runs before it is cut on the page and OK opens the whole of it. */
private fun runsLong(text: String, lines: Int) = text.length > lines * 62

/**
 * The synopsis on a title page. A short one is plain text. A long one is cut to [lines] and
 * takes focus: OK opens it in full, so nobody has to guess what a title is about from half a sentence.
 */
@Composable
private fun Synopsis(text: String, lines: Int, onOpen: () -> Unit) {
    if (!runsLong(text, lines)) { SynopsisText(text, lines); return }
    Focusable(onOpen, shape = RoundedCornerShape(G.rCard), scale = 1f, ring = false, label = "Synopsis. $text. Press OK to read all of it.") { f ->
        Column(Modifier.background(if (f) fillHere(0.15f) else Color.Transparent).padding(horizontal = if (f) 8.dp else 0.dp, vertical = if (f) 8.dp else 0.dp)) {
            SynopsisText(text, lines)
            T(if (f) "Press OK to read all of it" else "More…", Type.caption, color = if (f) inkHere() else inkDimHere())
        }
    }
}

/** Stands in for a film's plot until it has been watched, or until OK asks for it. */
@Composable
private fun HiddenPlot(onShow: () -> Unit) {
    Focusable(onShow, shape = RoundedCornerShape(G.rCard), scale = 1f, ring = false, label = "Plot hidden until you have watched this. Press OK to read it.") { f ->
        Row(Modifier.turned(if (f) G.focus else fillHere(0.08f)).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.eyeOff, 16.dp, if (f) G.onFocus else inkDimHere())
            Gap(w = 12.dp)
            T("Plot hidden until you have watched this. Press OK to read it.", Type.meta, color = if (f) G.onFocus else inkDimHere())
        }
    }
}

/** The whole synopsis in a side panel. Up and Down scroll it; OK or Back closes it. */
@Composable
private fun SynopsisPanel(item: Item?, episode: Item?, onClose: () -> Unit) = app.aurora.tv.ui.components.Side.Panel {
    app.aurora.tv.ui.components.Side.Ground(item != null, 470.dp)
    androidx.compose.animation.AnimatedVisibility(item != null, Modifier.fillMaxSize(), enter = app.aurora.tv.ui.components.sideIn(), exit = app.aurora.tv.ui.components.sideOut()) {
        val it = item ?: return@AnimatedVisibility
        val close = remember { FocusRequester() }
        val scroll = rememberScrollState()
        val scope = rememberCoroutineScope()
        BackHandler { onClose() }
        Row(Modifier.fillMaxSize()) {
            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            Column(Modifier.fillMaxHeight().width(470.dp).padding(top = G.safeTop + 8.dp, start = 32.dp, end = G.safeX, bottom = G.safeBottom).modal()
                .onPreviewKeyEvent { e ->
                    val step = when (e.key) { Key.DirectionDown -> 150f; Key.DirectionUp -> -150f; else -> return@onPreviewKeyEvent false }
                    if (e.type == KeyEventType.KeyDown) scope.launch { scroll.animateScrollBy(step) }
                    true
                }) {
                T(it.title, Type.title, maxLines = 2)
                Gap(h = 12.dp)
                Column(Modifier.weight(1f).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (episode != null && !episode.overview.isNullOrBlank()) {
                        T("${episode.episodeLabel ?: ""}  ${episode.title}".trim(), Type.label)
                        T(episode.overview.orEmpty(), Type.body, maxLines = 60)
                        Gap(h = 4.dp)
                        T("About the series", Type.label)
                    }
                    it.tagline?.takeIf { t -> t.isNotBlank() }?.let { t -> T(t, Type.body, color = G.inkDim, maxLines = 4) }
                    T(it.overview ?: it.tagline.orEmpty(), Type.body, maxLines = 80)
                }
                Gap(h = 12.dp)
                PillButton("Close", onClick = onClose, focusRequester = close)
            }
        }
        LaunchedEffect(it.id) { close.focusSoon() }
    }
}

/** The main sound of a file in a few letters: "TrueHD 7.1", "Dolby Digital+ 5.1". Null when the server lists none. */
fun soundLabel(v: app.aurora.silo.Version): String? {
    val main = v.audioTracks.filterNot(app.aurora.silo.lounge.VersionPick::aside)
    val t = main.firstOrNull { it.default } ?: main.firstOrNull()
    val raw = t?.codec ?: v.codecAudio ?: return null
    val name = when (app.aurora.silo.lounge.VersionPick.codec(raw)) {
        "truehd" -> "TrueHD"
        "dts" -> if (raw.lowercase().let { "hd" in it || "ma" in it }) "DTS-HD" else "DTS"
        "eac3" -> "Dolby Digital+"
        "ac3" -> "Dolby Digital"
        "aac" -> "AAC"
        "flac" -> "FLAC"
        "pcm" -> "PCM"
        else -> raw.uppercase()
    }
    val ch = when (t?.channels) { null, 0 -> null; 1 -> "mono"; 2 -> "stereo"; 6 -> "5.1"; 8 -> "7.1"; else -> "${t.channels} ch" }
    return listOfNotNull(name, ch).joinToString(" ")
}

/**
 * The version picked by hand on each title page, kept while the app runs. The page's own state ends when the
 * viewer leaves the page, and a pick made for a reason (this file stutters, that one has the sound wanted)
 * should hold on the next visit. A fresh start of the app goes back to the Default version setting.
 */
internal object PickedVersions {
    private val picked = java.util.concurrent.ConcurrentHashMap<String, String>()
    operator fun get(title: String): String? = picked[title]
    operator fun set(title: String, file: String?) { if (file == null) picked.remove(title) else picked[title] = file }
    fun clear() = picked.clear()
}
