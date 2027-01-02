package app.aurora.touch

import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import app.aurora.touch.design.twin
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalDensity
import app.aurora.touch.design.Arrive
import app.aurora.touch.design.Bones
import app.aurora.touch.design.Frosted
import app.aurora.touch.design.Glance
import app.aurora.touch.design.Headed
import app.aurora.touch.design.HeroArt
import app.aurora.touch.design.Lands
import app.aurora.touch.design.LocalRail
import app.aurora.touch.design.LocalStill
import app.aurora.touch.design.Melt
import app.aurora.touch.design.Skeleton
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.behindFrost
import app.aurora.touch.design.edges
import app.aurora.touch.design.rememberFrost
import app.aurora.touch.design.underRail
import app.aurora.touch.design.Icons
import app.aurora.touch.design.Chip
import app.aurora.touch.design.ChipRow
import app.aurora.touch.design.SectionTab
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalHapticFeedback
import app.aurora.touch.design.FactsLine
import app.aurora.touch.design.PlayPill
import app.aurora.touch.design.RowHead
import app.aurora.touch.design.WordButton
import app.aurora.touch.design.flick
import app.aurora.touch.design.remainingText
import androidx.compose.foundation.background
import app.aurora.touch.design.clickable
import app.aurora.touch.design.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.BoxSet
import app.aurora.silo.CastMember
import app.aurora.silo.Extra
import app.aurora.silo.Item
import app.aurora.silo.keepWatchAhead
import app.aurora.silo.ItemVideo
import app.aurora.silo.PlayRequest
import app.aurora.silo.ScoreSource
import app.aurora.silo.Season
import app.aurora.silo.Version
import app.aurora.silo.bestTrailer
import app.aurora.touch.design.G
import app.aurora.touch.design.bone
import app.aurora.touch.design.breathes
import app.aurora.touch.design.lifts
import app.aurora.touch.design.rememberLift
import app.aurora.touch.design.Lifted
import app.aurora.touch.design.Gap
import app.aurora.touch.design.MetaLine
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.ProgressLine
import app.aurora.touch.design.RatingsStrip
import app.aurora.touch.design.T
import app.aurora.touch.design.TitleArt
import app.aurora.touch.design.Type
import app.aurora.touch.design.calloutOf
import app.aurora.touch.design.moodLine
import app.aurora.touch.design.remainingEnds
import app.aurora.touch.design.tap
import kotlinx.coroutines.launch

/** A title's page asked for from outside the app's own pages: from the end of a film. It opens when the app is in front again. */
object TitleAsked {
    internal var page by mutableStateOf<Page?>(null)
    fun open(item: Item) { page = Page.Title(item.detailTarget, item.title) }
}

/** Thumbs as Silo's 1 to 10 scale, as on the TV: not for me, I like this, love this. */
enum class Thumb(val label: String, val score: Int) { Down("Not for me", 2), Up("I like this", 7), Love("Love this!", 10) }

fun thumbOf(rating: Int?): Thumb? = when {
    rating == null -> null
    rating <= 4 -> Thumb.Down
    rating <= 8 -> Thumb.Up
    else -> Thumb.Love
}

private fun ratedWord(t: Thumb?): String = when (t) { Thumb.Down -> "Not for me"; Thumb.Up -> "Liked"; Thumb.Love -> "Loved"; null -> "Rate" }

/** The sections under a title's buttons, as the TV's tabs. */
private enum class Section(val label: String) {
    Episodes("Episodes"), More("More like this"), Collection("Box set"), Cast("Cast and crew"), AlsoIn("Collections"), Extras("Trailers and more"), Moments("Moments"), About("Details"),
    Scores("Episode scores"),
}

private class TitleData(val item: Item, val next: Item?, val box: BoxSet?, val more: List<Item>)

/** A film's or a series' page, as the TV's: the facts, Play and its buttons, then the sections. What the card already knew stands at once. */
@Composable
fun TitleScreen(id: String, width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val plays by env.playbacks.collectAsState()
    val load = rememberLoad(id, plays, env.demo, memo = "title:$id:${env.demo}") {
        val item = env.catalog.item(id).also { LoungeTwo.learn(env, it) }
        // A series plays its next-up episode: fetched for the button's label and resume point.
        val next = item.playContentId?.takeIf { item.isSeries }?.let { runCatching { env.catalog.item(it) }.getOrNull() }
        val box = if (item.isSeries) null else runCatching { env.catalog.boxSet(item.id) }.getOrNull()
        val more = runCatching { env.catalog.moreLikeThis(id) }.getOrDefault(emptyList())
        TitleData(item, next, box, more)
    }
    // What the player asks for first is read while the page stands open: a start then skips that wait. See WatchAhead.
    val plays1st = (load.state as? Load.Done)?.value?.let { d -> d.next ?: d.item.takeIf { !it.isSeries } }?.id
    LaunchedEffect(plays1st, plays) { if (plays1st != null && !env.demo) env.catalog.keepWatchAhead(plays1st) }
    SkyBox(follow = true, covered = load.state is Load.Done || Glance.of(id) != null) {
        Arrive(load.state, { it::class }) { s -> Box(Modifier.fillMaxSize()) { when (s) {
            Load.Waiting -> {
                val glance = Glance.of(id)
                if (glance == null) Headed("") { Waiting(bones = Bones.Home) }
                else TitleTop(glance, width, null) {
                    TitleBones(glance, isWide(width))
                }.also { BackDisc() }
            }
            is Load.Failed -> KeptTitle(id, s.message, width, load::retry)
            is Load.Done -> TitleBody(s.value, width, onOpen = { nav.open(Page.Title(it.detailTarget, it.title)) })
        } } }
    }
}

/**
 * The page of a title while the server is silent. A film that is on this device opens from its copy, with
 * Play; a series leads to its episodes here. Everything else says what is wrong.
 */
@Composable
private fun KeptTitle(id: String, message: String, width: Int, retry: () -> Unit) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val o = rememberOffline()
    // A child's page goes through the age check here too: the certificate is kept with the download.
    val may = message == NO_SERVER
    val copy by androidx.compose.runtime.produceState<Item?>(null, id, may) { value = if (!may || env.demo) null else runCatching { env.offline?.open(id)?.takeIf { KidsMode.allows(it.download) }?.started?.watch }.getOrNull() }
    val film = copy
    val here = if (may) o?.mine.orEmpty().filter { it.isEpisode && it.contentId == id && it.stage == app.aurora.silo.offline.Stage.Done } else emptyList()
    if (film == null) return Headed("") { Problem(message, onRetry = retry, more = if (here.isEmpty()) null else
        (if (here.size == 1) "Watch the episode on this ${o?.device}" else "Watch ${here.size} episodes on this ${o?.device}") to { nav.open(Page.Downloaded(id, here.first().seriesTitle.orEmpty())) }) }
    val known = Glance.of(id)
    val item = film.copy(backdropUrl = known?.backdropUrl, posterUrl = known?.posterUrl, logoUrl = known?.logoUrl)
    LaunchedEffect(Unit) {
        var was = env.offline?.reach()
        while (true) { kotlinx.coroutines.delay(2_000); val now = env.offline?.reach(); if (was == app.aurora.silo.offline.Net.None && now != was) retry(); was = now }
    }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize()) {
            item(key = "top") {
                TitleTop(item, width, null) {
                    FactsLine(item)
                    Gap(h = 16.dp)
                    PlayPill(if (Changed.progress(item) != null) "Resume" else "Play", if (isWide(width)) Modifier.widthIn(min = WIDE_PLAY) else Modifier.fillMaxWidth()) { env.start(item, PlayRequest(item.id)) }
                    Gap(h = 16.dp)
                    T("This film is on your ${o?.device ?: "device"}, so it plays now. Your server isn’t answering; the rest of the page needs it.", Type.meta, maxLines = 4)
                    Gap(h = 8.dp)
                    PillButton("Try again", Icons.restart, onClick = retry)
                    item.overview?.takeIf { it.isNotBlank() }?.let { Gap(h = 16.dp); T(it, Type.body, maxLines = 40) }
                }
            }
            item(key = "end") { Spacer(Modifier.height(foot(32))) }
        }
        BackDisc()
    }
}

/** The arrow of a page whose picture fills its top. */
@Composable
private fun BackDisc(modifier: Modifier = Modifier) {
    val nav = LocalNav.current
    Box(modifier.padding(start = 8.dp, top = app.aurora.touch.design.topRoom() + 4.dp).size(48.dp).combinedClickable(role = Role.Button, onLongClickLabel = if (nav.pages.size > 1) "Back to the start" else null, onLongClick = if (nav.pages.size > 1) nav::start else null) { nav.back() }.semantics { contentDescription = "Back" }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(40.dp).clip(G.pill).background(G.veil), contentAlignment = Alignment.Center) { Icon(Icons.back, null, Modifier.size(22.dp), tint = G.ink) }
    }
}

/** How far down the page a title's name starts, and how tall its picture is, in dp. The picture's subject stands above the name. */
@Composable
private fun titleMeasures(wide: Boolean): Pair<Int, Int> {
    val high = screenHigh()
    return if (wide) (if (windowHigh() < 480) 48 to windowHigh() else (high * 0.17f).toInt().coerceIn(120, 220) to (high * 0.72f).toInt().coerceIn(420, 760))
    else (high * 0.35f).toInt() to (high * 0.50f).toInt()
}

/**
 * The head of a title's page: its picture, moved so that its subject stands clear, melting into the
 * look's own ground, and the name on the melted foot. [lag] says how far the page has scrolled: the
 * picture trails a little behind, as if it stood further off.
 */
@Composable
private fun TitleTop(item: Item, width: Int, lag: (() -> Float)?, words: @Composable ColumnScope.() -> Unit) {
    val env = LocalEnv.current
    val wide = isWide(width)
    val (name, tall) = titleMeasures(wide)
    val art = env.catalog.imageUrl(if (item.isEpisode) item.seriesBackdropUrl ?: item.backdropUrl else item.backdropUrl ?: item.seriesBackdropUrl ?: item.posterUrl)
    val grey = G.mono
    val rail = LocalRail.current
    val framed = G.framed
    Box(Modifier.fillMaxWidth()) {
        // It hangs over the head's end and takes no room there.
        Box(Modifier.matchParentSize()) {
            app.aurora.touch.design.AuroraFall((if (wide) Modifier.underRail(rail) else Modifier).fillMaxWidth().offset(y = (tall * 0.94f).dp).wrapContentHeight(Alignment.Top, unbounded = true).height((tall * 0.60f).dp))
        }
        // On a wide page its last part, melted by then, counts for nothing: few words under a name then leave no more air over the faces than many.
        Lands(Modifier.then(if (wide) Modifier.underRail(rail) else Modifier).then(if (wide && !framed && windowHigh() >= 480) Modifier.layout { m, c -> val p = m.measure(c); layout(p.width, p.height - 72.dp.roundToPx()) { p.place(0, 0) } } else Modifier).fillMaxWidth().height(tall.dp).graphicsLayer { translationY = if (framed) 0f else (lag?.invoke() ?: 0f) * 0.35f }) { settled ->
            HeroArt(art, item.title, Modifier.fillMaxSize().filmPicture(item.id, art), if (wide) tabletFree(if (windowHigh() < 480) 420 else 440) else TITLE_FREE, if (wide) Melt(left = 0.42f, foot = 0.5f) else Melt(foot = 0.56f), grey = grey, settled = settled, words = if (wide) wordsTo(if (windowHigh() < 480) 420 else 440, name / tall.toFloat()) else null, blind = G.scene == app.aurora.silo.look.Scene.Blinds, plate = true) { s -> s.mood?.let(app.aurora.touch.design.Aura::take) }
        }
        // The clock and the arrow read on a bright picture.
        if (!wide && !framed) Box(Modifier.fillMaxWidth().height(120.dp).background(Brush.verticalGradient(listOf(Color(0x73000000), Color.Transparent))))
        Column(Modifier.padding(top = name.dp).padding(horizontal = G.gutter).widthIn(max = if (!wide) 640.dp else if (windowHigh() < 480) 420.dp else 440.dp)) {
            // In a low window the lettering is smaller: the left third is its own, and what the picture shows begins beside it.
            val low = wide && windowHigh() < 480
            TitleArt(item, env.catalog::imageUrl, height = if (low) 60.dp else if (wide) 96.dp else if (framed) 64.dp else 84.dp, maxWidth = if (low) 248.dp else if (wide) 380.dp else 300.dp)
            Gap(h = 12.dp)
            words()
        }
    }
}

/** The part of a title's picture its words leave free on a phone. */
private val TITLE_FREE = androidx.compose.ui.geometry.Rect(0.24f, 0.2f, 0.76f, 0.5f)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TitleBody(data: TitleData, width: Int, onOpen: (Item) -> Unit) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    val item = data.item
    val extra = rememberExtraScores(item)
    val next = data.next
    val wide = isWide(width)
    // Two episodes side by side need a tablet on its side.
    val pairs = wide && windowWide() - LocalRail.current >= 840
    var listed by remember(item.id) { mutableStateOf(Listed.of(item.id, item.userState?.inWatchlist)) }
    val watched = Changed.played(item)
    var rating by remember(item.id) { mutableStateOf(item.userRating) }
    var notInterested by remember(item.id) { mutableStateOf(item.userState?.notInterested == true) }
    var rateOpen by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    var versionsOpen by remember { mutableStateOf(false) }
    var synopsis by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    var collectTick by remember { mutableStateOf(0) }
    var own by remember { mutableStateOf<List<app.aurora.silo.PersonalCollection>?>(null) }
    // The sheet opens at the tap and says that it asks: silence invites a second tap.
    var collecting by remember { mutableStateOf(false) }
    var unread by remember { mutableStateOf(false) }
    // A sheet that has gone does not come back up: each question has one of its own.
    var asks by remember { mutableStateOf(0) }
    fun collect() {
        own = null; unread = false; collecting = true; asks++
        scope.launch {
            runCatching { env.catalog.ownCollectionsFor(item.id) }
                .onSuccess { own = it }
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; unread = true }
        }
    }
    val versions = if (item.isSeries) emptyList() else item.versions
    val memory = remember(env.store.profile?.id) { VersionMemory(env.keep, env.store.profile?.id) }
    var picked by rememberSaveable(item.id) { mutableStateOf(if (item.isSeries) null else memory.of(item)) }
    val target = next ?: item
    val resumable = Changed.progress(target) != null
    val playLabel = when {
        item.isSeries && next != null -> (if (resumable) "Resume " else "Play ") + (next.episodeLabel ?: "")
        resumable -> "Resume"
        else -> "Play"
    }.trim()

    fun play(it: Item, request: PlayRequest) = env.start(it, request)
    /** What Play does. A mark set a moment ago has taken the place away, though the server hears of it later. */
    fun begin(incognito: Boolean = false) = play(target, PlayRequest(target.id, startAt = if (!resumable && target.progress != null) 0.0 else null, fileId = picked, incognito = incognito))

    // A series here in part: the seasons Silo's request service could still fetch, as on the TV.
    val tmdb = item.tmdbId?.toLongOrNull()
    var askFor by remember(item.id) { mutableStateOf<app.aurora.silo.RequestMedia?>(null) }
    val canAskMissing = rememberLoad(item.id, env.demo) {
        if (!item.isSeries || tmdb == null || !runCatching { env.catalog.requestStatus().usable }.getOrDefault(false)) false
        else runCatching { env.catalog.requestDetail("series", tmdb) }.getOrNull()?.let { it.request.requestable && it.missing.isNotEmpty() } == true
    }
    fun markWatched() = Doing.watched(env, item, !watched)

    val sections = buildList {
        if (item.isSeries) add(Section.Episodes)
        if (item.isSeries && seriesScoresOn()) add(Section.Scores)
        if (data.more.isNotEmpty()) add(Section.More)
        if (data.box != null && data.box.items.size > 1) add(Section.Collection)
        if (KidsMode.on) return@buildList
        if (item.cast.isNotEmpty() || item.crew.isNotEmpty()) add(Section.Cast)
        add(Section.AlsoIn)
        if (item.extras.isNotEmpty()) add(Section.Extras)
        if (MomentShelf.of(env).has(item)) add(Section.Moments)
        add(Section.About)
    }
    var section by rememberSaveable(item.id) { mutableStateOf(sections.firstOrNull()?.name.orEmpty()) }

    fun trailer() = when (val t = item.bestTrailer()) {
        is Extra -> play(item, PlayRequest(t.contentId))
        is ItemVideo -> { runCatching { uri.openUri("https://www.youtube.com/watch?v=${t.siteKey}") }.onFailure { Notice.show("No app here opens this trailer.") }; Unit }
        else -> { Notice.show("Asking your server for a trailer…"); scope.launch {
            val status = runCatching { env.catalog.refreshTrailers(item.id) }.getOrDefault("failed")
            Notice.show(when (status) {
                "queued" -> "No trailer yet. Silo is fetching one: open this page again in a minute."
                "cooldown" -> "Silo looked for a trailer recently and found none."
                "disabled" -> "Trailers are turned off on your Silo server."
                else -> "Couldn't ask Silo for a trailer. Try again."
            })
        }; Unit }
    }
    val o = rememberOffline()
    val eps = if (item.isSeries) rememberEpisodes(item, next) else null
    val keeps = !item.isSeries && o != null && item.versions.isNotEmpty() && (o.usable || o.find(item.id) != null)
    val kids = KidsMode.on
    val fetch = if (item.isSeries) rememberSeriesButton(item, eps?.season) else null
    fun askWatched() { if (item.isSeries) Ask.put(seriesWatched(item, !watched) { markWatched() }) else markWatched() }

    val listState = rememberLazyListState()
    val (nameTop, _) = titleMeasures(wide)
    val density = LocalDensity.current
    val roof = WindowInsets.statusBars.getTop(density)
    // The film's name joins the arrow once the big one has gone under it.
    val under = with(density) { (nameTop + (if (wide) 96 else 84)).dp.toPx() } - roof - with(density) { BAR.dp.toPx() }
    val past by remember(under) { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > under } }
    val barred by animateFloatAsState(if (past) 1f else 0f, tween(if (LocalStill.current) 0 else app.aurora.touch.design.Motion.QUICK), label = "bar")
    val frost = rememberFrost()

    val head: @Composable () -> Unit = {
        TitleTop(item, width, { if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset.toFloat() else 0f }) {
            FlyingFacts(item, watched)
            Gap(h = 16.dp)
            val left = remainingText(target).takeIf { resumable }
            // On a wide page Play is the button of Home's picture: as large, and at the same edge.
            val span = if (wide) Modifier.widthIn(max = 440.dp).fillMaxWidth() else Modifier.fillMaxWidth()
            val big = density.fontScale > 1.2f
            val said = playLabel + (left?.let { ", $it" } ?: "")
            // A trailer stands beside Play: who doubts looks at it first. Large letters give each a line.
            val clip: (@Composable (Modifier) -> Unit)? = if (kids || item.bestTrailer() == null) null else ({ m -> PillButton("Trailer", Icons.film, { trailer() }, m) })
            if (clip != null && !big && width >= 340) Row(if (wide) Modifier else span, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                PlayPill(said, if (wide) Modifier.widthIn(min = WIDE_PLAY) else Modifier.weight(1f), twin = true) { begin() }
                clip(Modifier.heightIn(min = 52.dp))
            } else {
                PlayPill(said, if (wide) Modifier.widthIn(min = WIDE_PLAY) else span, twin = true) { begin() }
                if (clip != null) { Gap(h = 8.dp); clip(Modifier) }
            }
            // Picked by hand, so it is said: Play would else not tell which of them it plays. A tap picks another.
            val mine = versions.firstOrNull { it.fileId == picked }
            if (mine != null && versions.size > 1 && !kids) Row(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = "Pick another version") { versionsOpen = true }, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.layers, null, Modifier.size(16.dp), tint = G.inkDim)
                Gap(w = 8.dp)
                T("Plays " + versionLabel(mine), Type.meta, Modifier.weight(1f, fill = false), color = G.ink, maxLines = 2)
                Icon(Icons.chevronRight, null, Modifier.padding(start = 4.dp).size(16.dp), tint = G.inkDim)
            } else Gap(h = 8.dp)
            // Each button keeps its place on every title: what marks it watched is always the third, More always the last.
            val t = thumbOf(rating)
            val rated = ratedWord(t)
            val kept = if (keeps) downloadWord(o, item.id) else if (fetch != null) "Download" else null
            // An empty ring asks for something, a filled tick says that it is so.
            val seen = if (watched) "Watched" else "Mark watched"
            // For a child it holds Start again alone, so on a title not begun there is no such button.
            val more = !kids || resumable
            WordRow(listOfNotNull("My List", rated.takeIf { !kids }, seen.takeIf { !kids }, kept, "More".takeIf { more }), span) { cells ->
                val cell = cells.iterator()
                WordButton("My List", if (listed) Icons.check else Icons.plus, cell.next(), label = if (listed) "Remove from My List" else "Add to My List", active = listed) {
                    haptic.flick(!listed); Doing.list(env, item.id, !listed) { listed = it }
                }
                if (!kids) {
                    WordButton(rated, when (t) { Thumb.Down -> Icons.thumbDown; Thumb.Love -> Icons.heart; Thumb.Up -> Icons.thumbUp; null -> Icons.thumbUp }, cell.next(), label = if (t == null) "Rate" else "Rate. Now: $rated", active = t != null) { rateOpen = true }
                    WordButton(seen, if (watched) Icons.checkCircle else Icons.circle, cell.next(), label = if (watched) "Mark as unwatched" else "Mark as watched", active = watched) { askWatched() }
                }
                if (fetch != null) WordButton("Download", Icons.download, cell.next(), onClick = fetch) else if (kept != null) FilmDownload(item, picked, cell.next())
                if (more) WordButton("More", Icons.more, cell.next()) { moreOpen = true }
            }
            Gap(h = 16.dp)
            WholeOrLater {
                if (item.isSeries && next != null) {
                    T("${next.episodeLabel ?: ""}  ${next.title}".trim(), Type.label)
                    Gap(h = 4.dp)
                    Synopsis(next.overview ?: item.overview.orEmpty(), 3) { synopsis = true }
                // A film not yet seen keeps its plot covered when the profile asks; a tap reads it.
                } else if (Prefs.hidePlots && !item.isSeries && !watched && !item.overview.isNullOrBlank())
                    T("Plot hidden until you watch it. Tap to read it.", Type.body, Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = "Read the plot") { synopsis = true }, color = G.inkDim)
                else Synopsis(item.overview ?: item.tagline.orEmpty(), 3) { synopsis = true }
            }
            if (!kids) {
                RatingsStrip(item, Modifier.padding(top = 16.dp), max = if (extra.isEmpty()) 5 else ScoreSource.entries.size, wrap = true, said = "imdb".takeIf { extra.isEmpty() || item.rating("imdb") != null }, more = extra)
                moodLine(item, 4).takeIf { it.isNotEmpty() }?.let { T(it, Type.meta, Modifier.padding(top = 8.dp), color = G.muted) }
            }
            if (item.isSeries && wide) SeriesLeftLine(item)
            app.aurora.touch.title.TitleHonours(item, extra)
            TitleDataLines(item, Modifier.padding(top = 16.dp))
            // Over a series' tabs one step is enough: its next episode belongs on the first screen.
            if (!item.isSeries) Gap(h = 16.dp)
        }
        if (!kids) {
            val stars = if (item.isSeries) emptyList() else item.cast.take(4)
            val maker = item.crew.firstOrNull { it.job.equals("Director", true) || it.job.equals("Creator", true) }.takeIf { !item.isSeries }
            val faces = stars + listOfNotNull(maker?.let { CastMember(it.name, if (it.job.equals("Creator", true)) "Creator" else "Director", it.photoUrl, it.personId) })
            if (faces.isNotEmpty()) FaceLine(faces)
        }
        Gap(h = if (item.isSeries) 8.dp else 24.dp)
    }

    // The arrow stays in reach while the page scrolls under it, on a bar of its own that names the film.
    Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize().behindFrost(frost.takeIf { barred > 0f }), state = listState) {
        item(key = "top") { Column { head() } }
        if (item.isSeries) {
            // Many episodes push the rest far down, so a series keeps its parts side by side.
            item(key = "tabs") {
                ChipRow { sections.forEach { s -> SectionTab(s.label, section == s.name) { section = s.name } } }
                Gap(h = 4.dp)
            }
            when (sections.firstOrNull { it.name == section } ?: sections.first()) {
                Section.Episodes -> episodes(eps!!, item, next, wide, pairs, listState, scope, with(density) { (roof + BAR.dp.roundToPx()) }) { e, req -> play(e, req) }
                Section.More -> data.more.chunked(posterColumns(width)).forEachIndexed { i, line ->
                    item(key = "more-$i") {
                        Row(Modifier.padding(horizontal = G.gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                            line.forEach { m -> PosterCard(m, env.catalog, Modifier.weight(1f)) { onOpen(m) } }
                            repeat(posterColumns(width) - line.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                Section.Collection -> item(key = "box") { BoxSetSection(data.box!!, item, onOpen) }
                Section.Cast -> item(key = "cast") { CastSection(item, next) }
                Section.AlsoIn -> item(key = "also") { AlsoInSection(item, collectTick, onAdd = { collect() }, onOpen) }
                Section.Extras -> item(key = "extras") { ExtrasSection(item) { x -> play(item, PlayRequest(x.contentId)) } }
                Section.Moments -> item(key = "moments") { TitleMoments(item) }
                Section.About -> item(key = "about") { AboutSection(item, wide, extra) }
                Section.Scores -> item(key = "scores") { EpisodeScoresSection(item) { e, req -> play(e, req) } }
            }
        } else sections.forEach { s ->
            // A film's page is one page: everything is a scroll away and nothing hides behind a tab.
            if (s == Section.More) item(key = "more") {
                ShelfRow(s.label, data.more, env.catalog, wide = true, cardWidth = cardWidthDp(width).dp) { onOpen(it) }
                Gap(h = 24.dp)
            } else item(key = s.name) {
                RowHead(s.label)
                Gap(h = 8.dp)
                when (s) {
                    Section.Collection -> BoxSetSection(data.box!!, item, onOpen)
                    Section.Cast -> CastSection(item)
                    Section.AlsoIn -> AlsoInSection(item, collectTick, onAdd = { collect() }, onOpen)
                    Section.Extras -> ExtrasSection(item) { x -> play(item, PlayRequest(x.contentId)) }
                    Section.Moments -> TitleMoments(item)
                    else -> AboutSection(item, wide, extra)
                }
                Gap(h = 32.dp)
            }
        }
        item(key = "end") { Spacer(Modifier.height(foot(32))) }
    }
    Box(Modifier.fillMaxWidth()) {
        if (barred > 0f) Box(Modifier.matchParentSize().graphicsLayer { alpha = barred }) { Frosted(frost, RectangleShape) }
        Row(Modifier.padding(top = app.aurora.touch.design.topRoom(), bottom = app.aurora.touch.design.MELTS).fillMaxWidth().height(BAR.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp, 48.dp).combinedClickable(role = Role.Button, onLongClickLabel = if (nav.pages.size > 1) "Back to the start" else null, onLongClick = if (nav.pages.size > 1) nav::start else null) { nav.back() }.semantics { contentDescription = "Back" }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(40.dp).graphicsLayer { alpha = 1f - barred }.clip(G.pill).background(G.veil))
                Icon(Icons.back, null, Modifier.size(22.dp), tint = G.ink)
            }
            if (barred > 0f) T(item.title, app.aurora.touch.design.barStyle(item.title), Modifier.weight(1f).padding(end = 16.dp).graphicsLayer { alpha = barred }.clearAndSetSemantics {}, maxLines = 1)
        }
    }
    }

    ChoiceSheet(if (rateOpen) "Rate ${item.title}" else null, Thumb.entries.map<Thumb, Pair<Thumb?, String>> { it to it.label } + (if (rating != null) listOf(null to "Remove rating") else emptyList()), thumbOf(rating), { chosen ->
        val before = rating
        fun put(score: Int?, tell: Boolean) {
            val was = rating
            rating = score
            Notice.scope.launch {
                runCatching { env.catalog.setRating(item.id, score); app.aurora.touch.library.Books.forget() }
                    .onSuccess { if (tell) Notice.undoable(when (chosen) { null -> "Rating removed"; Thumb.Down -> "Noted. Fewer like this."; else -> "Rating saved" }, undo = { put(before, false) }, commit = null) }
                    .onFailure { rating = was; Notice.show(NO_REACH) }
            }
        }
        if (chosen != thumbOf(before)) put(chosen?.score, true)
    }) { rateOpen = false }

    if (moreOpen) ActSheet(buildList {
        if (resumable) add(Act("Start again", Icons.restart) { play(target, PlayRequest(target.id, startAt = 0.0, fileId = picked)) })
        if (!kids) {
            if (item.bestTrailer() == null) add(Act("Look for a trailer", Icons.film) { trailer() })
            add(Act("Add to a collection", Icons.folderPlus) { collect() })
            if (versions.size > 1) add(Act("Version", Icons.layers, versions.firstOrNull { it.fileId == picked }?.let { versionLabel(it, short = true) } ?: "Automatic") { versionsOpen = true })
            add(Act("Play without saving to history", Icons.eyeOff) { begin(incognito = true) })
            if ((canAskMissing.state as? Load.Done)?.value == true && tmdb != null) add(Act("Get missing seasons", Icons.download) {
                askFor = app.aurora.silo.RequestMedia(tmdb, "series", item.title, item.year, item.overview, item.posterUrl, item.backdropUrl, availability = "partially_available")
            })
            add(Act(if (notInterested) "Show in recommendations again" else "Not interested", Icons.block) {
                fun put(on: Boolean, tell: Boolean) {
                    notInterested = on
                    if (on) Changed.hidden[item.id] = true else Changed.hidden -= item.id
                    Notice.scope.launch { runCatching { env.catalog.setNotInterested(item.id, on); app.aurora.touch.library.Books.forget() }.onFailure { notInterested = !on; Changed.hidden -= item.id; Notice.show(NO_REACH) } }
                    if (tell) Notice.undoable(if (on) HIDDEN_KEPT else "Back in your recommendations", undo = { put(!on, false) }, commit = null)
                }
                put(!notInterested, true)
            })
        }
    }, { moreOpen = false }) { T(item.title, Type.lead, Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 4.dp), maxLines = 2) }
    var naming by remember { mutableStateOf(false) }
    if (naming) NewCollection({ naming = false }) { c ->
        fun put(want: Boolean, tell: Boolean) {
            Notice.scope.launch {
                runCatching { env.catalog.setInCollection(c, item.id, want) }
                    .onSuccess { collectTick++; if (tell) Notice.undoable("Added to ${c.name}", undo = { put(false, false) }, commit = null) }
                    .onFailure { Notice.show("${c.name} is made, but this title is not in it yet. Try again.") }
            }
        }
        put(true, true)
    }
    if (collecting) androidx.compose.runtime.key(asks) {
        val o = own
        // A new one comes first: for who has none yet it is the only way on.
        ActSheet(if (o == null) (if (unread) listOf(Act("Try again", Icons.restart) { collect() }) else emptyList()) else listOf(Act("New collection", Icons.plus) { naming = true }) + o.map { c ->
            val on = c.contains != true
            Act(c.name, if (on) Icons.folderPlus else Icons.check, if (on) null else "In this one") {
                fun put(want: Boolean, tell: Boolean) {
                    Notice.scope.launch {
                        runCatching { env.catalog.setInCollection(c, item.id, want) }
                            .onSuccess { collectTick++; if (tell) Notice.undoable(if (want) "Added to ${c.name}" else "Removed from ${c.name}", undo = { put(!want, false) }, commit = null) }
                            .onFailure { Notice.show("Couldn't change ${c.name}. Try again.") }
                    }
                }
                put(on, true)
            }
        }, { collecting = false }) { Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = if (o == null) 16.dp else 4.dp)) {
            T("Add to a collection", Type.lead)
            if (o == null) T(if (unread) NO_REACH else "Asking your server…", Type.meta, Modifier.padding(top = 4.dp), color = G.inkDim, maxLines = 3)
        } }
    }
    RequestSheet(askFor, onClose = { askFor = null })
    ChoiceSheet(if (versionsOpen) "Version" else null, listOf<Pair<String?, String>>(null to "Automatic\nThe one that plays best here") + versions.map { it.fileId to versionLabel(it) }, picked, { picked = it; memory.put(item, it) }) { versionsOpen = false }
    if (synopsis) TextSheet(item.title, buildList {
        if (item.isSeries && next != null && !next.overview.isNullOrBlank()) { add("${next.episodeLabel ?: ""}  ${next.title}".trim() to next.overview.orEmpty()); add("About the series" to "") }
        item.tagline?.takeIf { it.isNotBlank() }?.let { add("" to it) }
        add("" to (item.overview ?: ""))
    }) { synopsis = false }
}

/** A title's own line, when it says something the plot does not open with. */
internal fun taglineOf(item: Item): String? {
    val t = item.tagline?.trim().orEmpty()
    val plot = item.overview?.trim().orEmpty()
    return t.takeIf { it.length in 4..120 && plot.isNotEmpty() && !plot.startsWith(it.trimEnd('.', '!', '?'), ignoreCase = true) }
}

/** A synopsis split for the eye: its first sentence, then the rest, as the TV sets it. */
internal fun leadOf(text: String): Pair<String, String> {
    val t = text.trim()
    for (stop in Regex("""[.!?]["'”’)]?\s+(?=["“‘(]?[A-Z0-9])""").findAll(t)) {
        val lead = t.substring(0, stop.range.last + 1).trimEnd()
        if (lead.length < 24) continue
        val rest = t.substring(stop.range.last + 1).trimStart()
        return if (lead.length <= 170 && rest.isNotEmpty()) lead to rest else t to ""
    }
    return t to ""
}

/** [text] up to [room] characters, ended at a whole sentence, or at a whole word when its first sentence is longer. */
internal fun shortOf(text: String, room: Int): String {
    val t = text.trim()
    if (t.length <= room) return t
    val stops = Regex("""[.!?]["'”’)]?(?=\s+["“‘(]?[A-Z0-9])""").findAll(t).map { it.range.last + 1 }.toList()
    stops.lastOrNull { it in (room * 45 / 100)..room }?.let { return t.substring(0, it) }
    return app.aurora.touch.design.wholeWords(t, room) ?: t
}

/** The synopsis, first sentence bright, cut to about [lines] at the end of a sentence. The rest opens with a tap. */
@Composable
private fun Synopsis(text: String, lines: Int, onOpen: () -> Unit) {
    val short = remember(text, lines) { shortOf(text, lines * 46) }
    val long = short.length < text.trim().length
    val (lead, rest) = remember(short) { leadOf(short) }
    val ink = G.ink
    val set = remember(short, ink) {
        buildAnnotatedString {
            if (rest.isEmpty()) { if (short.length <= 170) pushStyle(SpanStyle(color = ink)); append(app.aurora.touch.design.curled(short)) }
            else { pushStyle(SpanStyle(color = ink, fontWeight = FontWeight.Medium)); append(app.aurora.touch.design.curled(lead)); pop(); append(" "); append(app.aurora.touch.design.curled(rest)) }
        }
    }
    Column(if (long) Modifier.clickable(role = Role.Button, onClickLabel = "Read all of it", onClick = onOpen) else Modifier) {
        androidx.compose.foundation.text.BasicText(set, style = Type.story)
        if (long) Box(Modifier.heightIn(min = 40.dp), contentAlignment = Alignment.CenterStart) { T("Read more", Type.label, color = G.ink) }
    }
}

/** The whole of some text in a sheet: headings and paragraphs. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TextSheet(title: String, parts: List<Pair<String, String>>, onClose: () -> Unit) {
    LowSheet(onClose) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.navigationBars).padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            T(title, Type.lead, maxLines = 2)
            parts.forEach { (head, body) ->
                if (head.isNotBlank()) T(head, Type.label)
                if (body.isNotBlank()) T(body, Type.body, maxLines = 80)
            }
            Gap(h = 16.dp)
        }
    }
}

/** Who is in the film and who made it: a face, the name and the part. Each opens the person's page. */
@Composable
private fun FaceLine(faces: List<CastMember>) {
    val at = rememberLazyListState()
    LazyRow(Modifier.edges({ at.canScrollBackward }, { at.canScrollForward }), at, contentPadding = PaddingValues(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        itemsIndexed(faces, key = { i, p -> "${p.name}-$i" }) { _, p -> PersonTap(p, Modifier.heightIn(min = 48.dp)) { lift ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Lifted(lift, Modifier.size(40.dp), CircleShape) { Avatar(p.name, p.photoUrl?.let { u -> LocalEnv.current.catalog.imageUrl(u) }, 40) }
                Gap(w = 8.dp)
                Column(Modifier.widthIn(max = 150.dp)) {
                    T(p.name, Type.label, color = G.ink, maxLines = 1)
                    if (p.character.isNotBlank()) T(p.character, Type.caption, Modifier.padding(top = G.leading - 2.dp), maxLines = 1)
                }
            }
        } }
    }
}

/** What leads to a person's page. Someone the server has no page for is read out and cannot be pressed. */
@Composable
private fun PersonTap(p: CastMember, modifier: Modifier, content: @Composable BoxScope.(app.aurora.touch.design.Lift) -> Unit) {
    val nav = LocalNav.current
    val lift = rememberLift()
    val said = app.aurora.touch.title.castSpoken(p, if (p.character.isNotBlank()) (if (p.character == "Director" || p.character == "Creator" || p.character == "Writer" || p.character == "Screenplay") "${p.character} ${p.name}" else "${p.name} as ${p.character}") else p.name)
    val id = p.personId
    Box(if (id != null) modifier.lifts(lift).tap(said, null) { nav.open(Page.Person(id, p.name)) } else modifier.clearAndSetSemantics { contentDescription = said }, contentAlignment = Alignment.Center) { content(lift) }
}

/** A round face, or initials when the server has no photo. */
@Composable
fun Avatar(name: String, url: String?, size: Int) {
    Box(Modifier.size(size.dp).clip(G.pill).background(G.fill(0.22f)), contentAlignment = Alignment.Center) {
        if (url != null) Art(url, name, Modifier.fillMaxSize(), placeholder = Color.Transparent)
        else T(name.split(' ').mapNotNull { it.firstOrNull()?.uppercase() }.take(2).joinToString(""), Type.caption, color = G.ink, weight = FontWeight.Bold)
    }
}

internal fun seasonName(s: Season) = s.title.ifBlank { if (s.isSpecials) "Specials" else "Season ${s.number}" }

/** The height of a title page's own bar, in dp. */
private const val BAR = app.aurora.touch.design.LOW

/** What the episode list of a series page holds: its seasons, the one in view, and that season's episodes. */
private class Episodes(val whole: Boolean, val unfold: () -> Unit, val env: TouchEnv, val seasons: Loader<List<Season>>, val list: Loader<List<Item>>, val season: Int?, val choose: (Int) -> Unit, val hold: (Item) -> Unit)

/** The seasons of [series], opened on the one the profile is up to. */
@Composable
private fun rememberEpisodes(series: Item, next: Item?): Episodes {
    val env = LocalEnv.current
    val seasons = rememberLoad(series.id, env.demo) { env.catalog.seasons(series.id).sortedBy { if (it.isSpecials) 9999 else it.number } }
    val list = (seasons.state as? Load.Done)?.value
    var season by rememberSaveable(series.id) { mutableStateOf(next?.seasonNumber ?: series.playSeasonNumber) }
    LaunchedEffect(list) { if (list != null && (season == null || list.none { it.number == season })) season = list.firstOrNull { !it.isSpecials }?.number ?: list.firstOrNull()?.number }
    val episodes = rememberLoad(series.id, season) { season?.let { env.catalog.episodes(series.id, it) } ?: emptyList() }
    fun hold(ep: Item) {
        val seen = Changed.played(ep)
        val begun = Changed.progress(ep) != null
        val ahead = covered(ep, next)
        CardMenu.episode(ep, buildList {
            add(Act(if (begun) "Resume" else "Play", Icons.play, remainingText(ep).takeIf { begun }) { env.start(ep, PlayRequest(ep.id, startAt = if (!begun && ep.progress != null) 0.0 else null)) })
            if (begun) add(Act("Start again", Icons.restart) { env.start(ep, PlayRequest(ep.id, startAt = 0.0)) })
            if (!KidsMode.on) {
                add(Act(if (seen) "Mark as unwatched" else "Mark as watched", if (seen) Icons.circle else Icons.checkCircle) { Doing.watched(env, ep, !seen) })
                // Someone who starts late has seen what comes before.
                val before = (episodes.state as? Load.Done)?.value.orEmpty().filter { (it.episodeNumber ?: 0) < (ep.episodeNumber ?: 0) && !Changed.played(it) }
                // "All before this" is every season before as well. The specials stand outside that order.
                val earlier = list.orEmpty().filter { s -> !s.isSpecials && s.number > 0 && s.number < (ep.seasonNumber ?: season ?: 0) }
                if (!seen && (before.isNotEmpty() || earlier.isNotEmpty())) add(Act("Mark all before this as watched", Icons.checkTwo, when (earlier.size) { 0 -> null; 1 -> "With all of ${seasonName(earlier.first())}"; else -> "With the ${earlier.size} seasons before" }) { Doing.before(env, series, earlier, before) })
            }
        }) { beside -> EpisodeHead(ep, ahead, beside) }
    }
    var whole by rememberSaveable(series.id, season) { mutableStateOf(false) }
    return Episodes(whole, { whole = true }, env, seasons, episodes, season, { season = it }, ::hold)
}

/** After the episode you're on, Silo's spoiler settings cover the still and the story: true where [e] lies ahead of [next]. */
private fun covered(e: Item, next: Item?): Boolean = !Changed.played(e) && e.progress == null && e.id != next?.id

/** "48 min  ·  Aired 14 May 2024" */
private fun episodeFacts(e: Item): String = listOfNotNull(runtimeText(e.runtime ?: (e.totalSeconds / 60).toInt()), e.airDate?.take(10)?.let { "Aired " + shortDay(it) }).joinToString("  ·  ")

/** The top of an episode's menu: its picture, its name, when it aired and all of its story. [beside] its own still there is no second picture. A story the profile keeps covered waits for a tap. */
@Composable
private fun EpisodeHead(e: Item, ahead: Boolean, beside: Boolean) {
    val env = LocalEnv.current
    var read by remember(e.id) { mutableStateOf(!(ahead && Roaming.hideEpisodeText)) }
    // On a phone on its side the picture alone would fill the sheet, with everything there is to do below the edge.
    val low = windowHigh() < 480
    Column {
        if (!beside && !low) Box(Modifier.fillMaxWidth().aspectRatio(2.1f)) {
            Art(env.catalog.imageUrl(e.stillUrl ?: e.backdropUrl), "", if (ahead && Roaming.hideEpisodeImages) Modifier.fillMaxSize().blur(18.dp) else Modifier.fillMaxSize(), alignment = Alignment.TopCenter)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x33000000), 0.35f to Color(0x26000000), 1f to G.surface)))
        }
        Column(if (beside) Modifier.padding(horizontal = 12.dp).padding(top = 12.dp) else Modifier.padding(horizontal = 24.dp).padding(top = if (low) 32.dp else 0.dp)) {
            T(episodeLine(e), Type.lead, maxLines = 3)
            episodeFacts(e).takeIf { it.isNotBlank() }?.let { T(it, Type.meta, Modifier.padding(top = 4.dp)) }
            e.overview?.takeIf { it.isNotBlank() }?.let { story ->
                if (read) T(story, Type.body, Modifier.padding(vertical = 8.dp), maxLines = 80)
                else Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { read = true }, contentAlignment = Alignment.CenterStart) { T(STORY_HIDDEN, Type.body, color = G.inkDim) }
            }
        }
    }
}

private const val STORY_HIDDEN = "Story hidden. Tap to read it."

/**
 * A series' episodes: season chips, what can be done with the whole season, then its episodes, each
 * a row of its own in the page's list. A tap plays; a hold or the dots mark one watched or play it
 * from the start. Far into a season the list opens at the episode that is next, with the seen ones
 * folded into one line above it. A tablet on its side lays [two] side by side.
 */
private fun LazyListScope.episodes(e: Episodes, series: Item, next: Item?, wide: Boolean, two: Boolean, page: LazyListState, scope: kotlinx.coroutines.CoroutineScope, under: Int, onPlay: (Item, PlayRequest) -> Unit) {
    val list = (e.seasons.state as? Load.Done)?.value
    val shown = (e.list.state as? Load.Done)?.value
    val s = list?.firstOrNull { it.number == e.season }
    val here = shown?.indexOfFirst { it.id == next?.id } ?: -1
    val back = here >= 2 && e.whole && !wide
    val first = 2 + (if (s != null) 1 else 0) + (if (back) 1 else 0)
    // The strip opens on the season in hand, however far along it is. What is done with a whole season is behind the dots at its end.
    if (s != null) item(key = "seasons") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                if (list.size > 1) ChipRow { list.forEach { s -> Chip(seasonName(s), selected = s.number == e.season, note = seasonTail(series, s)) { e.choose(s.number) } } }
                else T(listOfNotNull(seasonName(s), s.episodeCount.takeIf { it > 0 }?.let { if (it == 1) "1 episode" else "$it episodes" }).joinToString("  ·  "), Type.label, Modifier.padding(start = G.gutter), color = G.inkDim, maxLines = 1)
            }
            SeasonDots(e.env, series, s, shown.orEmpty(), list)
        }
        SeasonNote(series, s, alone = list.size == 1)
    }
    if (back) item(key = "ahead") { SlimLine("Go to episode ${shown!![here].episodeNumber ?: (here + 1)}", Icons.chevronDown) { scope.launch { page.animateScrollToItem(first + here, -under) } } }
    when (val state = e.list.state) {
        Load.Waiting -> item(key = "wait") { Skeleton(Bones.Rows, Modifier.height(420.dp)) }
        is Load.Failed -> item(key = "fail") { Problem(state.message, Modifier.height(420.dp), onRetry = e.list::retry) }
        is Load.Done -> {
            val fold = if (here >= 2 && !e.whole) here else 0
            if (fold > 0) item(key = "before") {
                val from = state.value.first().episodeNumber ?: 1; val to = state.value[fold - 1].episodeNumber ?: fold
                SlimLine("Show episodes $from to $to", Icons.chevronUp, e.unfold)
            }
            val row: @Composable (Item, Modifier, Boolean) -> Unit = { ep, at, broad ->
                val ahead = covered(ep, next)
                EpisodeRow(series, ep, broad, now = ep.id == next?.id, blurStill = ahead && Roaming.hideEpisodeImages, hideText = ahead && Roaming.hideEpisodeText, onHold = { e.hold(ep) }, modifier = at) { onPlay(ep, PlayRequest(ep.id)) }
            }
            val shows = state.value.drop(fold)
            // Two side by side only where each has room for whole lines of its story: a tablet held upright has one.
            if (!two) items(shows, key = { "e:" + it.id }) { ep -> row(ep, Modifier, wide) }
            else items(shows.chunked(2), key = { "e:" + it.first().id }) { pair -> Row {
                pair.forEach { ep -> androidx.compose.runtime.key(ep.id) { row(ep, Modifier.weight(1f), false) } }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            } }
        }
    }
    // A phone's first screen is for the next episode, so there the time left closes the list.
    if (!wide) item(key = "left") { SeriesLeftLine(series, foot = true) }
}

/** What a list leaves out, in one line of words. */
@Composable
private fun SlimLine(words: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onTap: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onTap).padding(horizontal = G.gutter), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(16.dp), tint = G.inkDim)
        Gap(w = 8.dp)
        T(words, Type.label, color = G.inkDim, maxLines = 1)
    }
}

/** The dots at the end of the seasons: mark the one that is open or fetch it, and the same for all of them. */
@Composable
private fun SeasonDots(env: TouchEnv, series: Item, s: Season, episodes: List<Item>, all: List<Season>) {
    var open by remember(s.number) { mutableStateOf(false) }
    val name = seasonName(s)
    val fetch = rememberSeasonDownload(series, s, name, episodes)
    val fetchAll = rememberSeriesDownload(series, all)
    if (KidsMode.on && fetch == null && fetchAll == null) return
    Box(Modifier.size(56.dp, 48.dp).clickable(role = Role.Button) { open = true }.semantics { contentDescription = "Options for $name" }, contentAlignment = Alignment.Center) { Icon(Icons.more, null, Modifier.size(24.dp), tint = G.ink) }
    if (open) ActSheet(buildList {
        // One step each, and Undo takes it back whole: the server hears of a mark when Undo is over. A child marks nothing.
        if (!KidsMode.on) {
            val seen = episodes.count { Changed.played(it) }
            if (episodes.isEmpty() || seen < episodes.size) add(Act("Mark season as watched", Icons.checkCircle) { Doing.season(env, series, s, true) })
            if (seen > 0 || episodes.any { Changed.progress(it) != null }) add(Act("Mark season as unwatched", Icons.circle) { Doing.season(env, series, s, false) })
        }
        fetch?.let { add(Act("Download the season", Icons.download, run = it)) }
        if (all.size > 1) {
            if (!KidsMode.on && !Changed.played(series)) add(Act("Mark the whole series as watched", Icons.checkTwo) { Doing.watched(env, series, true) })
            fetchAll?.let { add(Act("Download the whole series", Icons.layers, run = it)) }
        }
    }, { open = false }) { T(name, Type.lead, Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 4.dp), maxLines = 2) }
}

/**
 * Where each of a row's words begins, in dp, for words [needs] wide in a row [room] wide. What is even is the air one sees between
 * them, not the step from one beginning to the next: the first stands on the row's own edge and the last ends on the other, but
 * the air is never more than [most]. Null where that would be less than [air]: then they need two rows.
 */
internal fun wordPlaces(needs: List<Float>, room: Float, most: Float = 72f, air: Float = 12f): List<Float>? {
    if (needs.size < 2) return needs.map { 0f }
    val gap = minOf((room - needs.sum()) / (needs.size - 1), most)
    if (gap < air) return null
    var x = 0f
    return needs.map { n -> x.also { x += n + gap } }
}

/** How far a download has come grows by a figure on its way: it has the room of the longest from the start, or the row would shift under the finger. */
private val PERCENT = Regex("\\d+%")

/**
 * The buttons under Play, each an icon over its word, set out by [wordPlaces]. What does not fit one row stands in two, on the
 * same edges: two and two or three and two, so that none touches the next and none is left alone.
 */
@Composable
private fun WordRow(words: List<String>, modifier: Modifier, buttons: @Composable (List<Modifier>) -> Unit) = androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
    val density = LocalDensity.current
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val style = Type.meta
    val needs = words.map { with(density) { measurer.measure(it.replace(PERCENT, "99%"), style, maxLines = 1, softWrap = false).size.width.toDp().value.coerceAtLeast(28f) } }
    val room = maxWidth.value
    val places = wordPlaces(needs, room)
    val inRow = if (places != null) words.size else (words.size + 1) / 2
    // Each button reaches as far as the next one begins. Whole pixels, rounded down, or the last one would fall to a row of its own.
    fun place(w: Float) = Modifier.width(with(density) { kotlin.math.floor(w.dp.toPx()).toDp() })
    val cells = needs.indices.map { i -> place(if (places == null) room / inRow else (places.getOrNull(i + 1) ?: minOf(room, places[i] + maxOf(needs[i], 60f))) - places[i]) }
    FlowRow(maxItemsInEachRow = inRow) { buttons(cells) }
}

/**
 * The shapes of a title's page while it is on its way: the page's own words and buttons, set by the same rules at the same edges, each
 * drawn as a plain bar. What arrives then takes its place without a step. They know no more than what is alike on every page.
 */
@Composable
private fun TitleBones(item: Item, wide: Boolean) {
    val kids = KidsMode.on
    val env = LocalEnv.current
    val bar = @Composable { word: String, style: androidx.compose.ui.text.TextStyle, m: Modifier -> T(word, style, m.bone(), maxLines = 1) }
    val span = if (wide) Modifier.widthIn(max = 440.dp).fillMaxWidth() else Modifier.fillMaxWidth()
    // What the card knew stands here in earnest: the facts, unless the card was an episode's, and Play, which works.
    if (item.isEpisode) bar("2016    2 h 11 min    12", Type.fact, Modifier.testTag("bone-facts").breathes())
    else FlyingFacts(item, Changed.played(item), Modifier.testTag("bone-facts"))
    Gap(h = 16.dp)
    val begun = Changed.progress(item) != null
    val said = listOfNotNull((if (begun) "Resume" else "Play") + (item.episodeLabel?.takeIf { item.isEpisode }?.let { " $it" } ?: ""), remainingText(item).takeIf { begun }).joinToString(", ")
    PlayPill(said, (if (wide) Modifier.widthIn(min = WIDE_PLAY) else span).testTag("bone-play"), twin = true) { if (!env.demo) env.play(item, PlayRequest(item.playTarget)) }
    Column(Modifier.breathes()) {
        Gap(h = 8.dp)
        val o = rememberOffline()
        // The words it is known to have: the air between them is shared out, so one of another length would move them all.
        val words = if (kids) listOf("My List") else listOfNotNull("My List", ratedWord(thumbOf(item.userRating)), if (Changed.played(item)) "Watched" else "Mark watched", if (o?.usable == true && (!item.isSeries || o.capability?.season == true)) "Download" else null, "More")
        WordRow(words, span) { cells ->
            words.forEachIndexed { i, w -> WordShape(w, cells[i].testTag("bone-" + when (i) { 1 -> "Rate"; 2 -> "Mark watched"; else -> w })) }
        }
        Gap(h = 16.dp)
        if (item.isSeries) { bar("S1:E1  The first one", Type.label, Modifier); Gap(h = 4.dp) }
        repeat(3) { bar("", Type.body, if (it < 2) Modifier.fillMaxWidth().testTag("bone-story") else Modifier.fillMaxWidth(0.6f)) }
        if (!kids) bar("87% Critics    90% Audience", Type.label, Modifier.padding(top = 16.dp))
    }
}

/**
 * A story in a low window: whole on the first screen or not on it at all. Where the window's foot would cut it, it begins under
 * that foot, and the page is seen to end with its buttons. Any other window has room for it.
 */
@Composable
private fun WholeOrLater(story: @Composable ColumnScope.() -> Unit) {
    if (windowHigh() >= 480) return Column(content = story)
    val page = LocalWindowInfo.current.containerSize.height
    val air = with(LocalDensity.current) { 8.dp.roundToPx() }
    // Where it would begin on a page that has not been scrolled: the first place seen counts, and a scroll changes nothing.
    var top by remember(page) { mutableStateOf<Int?>(null) }
    Column(Modifier.onGloballyPositioned { if (top == null) top = it.positionInRoot().y.toInt() }.layout { m, c ->
        val p = m.measure(c); val at = top
        val push = if (at != null && at < page && at + p.height > page - air) page - at else 0
        layout(p.width, p.height + push) { p.place(0, push) }
    }, content = story)
}

/** The facts under a title's name. They come from Home's big picture with it, where the page was opened from there. */
@Composable
private fun FlyingFacts(item: Item, watched: Boolean, modifier: Modifier = Modifier) {
    val line: @Composable () -> Unit = { FactsLine(item, watched = watched) }
    Box(modifier.twin(app.aurora.touch.design.Twin.Facts, face = line)) { line() }
}

/** The shape of a [WordButton]: a round mark over a bar as long as its word. */
@Composable
private fun WordShape(word: String, modifier: Modifier) = Box(modifier.padding(vertical = 8.dp)) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(28.dp).bone(CircleShape))
        T(word, Type.meta, Modifier.bone(), maxLines = 1)
    }
}

/** An episode for a screen reader: which one, how far it was watched, how long it is, when it aired, then its story. */
internal fun spokenEpisode(e: Item, now: Boolean, story: String?): String = buildList {
    val p = Changed.progress(e)
    if (now) add(if (p != null) "Resume" else "Up next")
    add(listOfNotNull(e.airDateLabel ?: e.episodeNumber?.let { "Episode $it" }, e.title.takeIf { it.isNotBlank() }).joinToString(", "))
    if (p != null) add("${(p * 100).toInt()}% watched") else if (Changed.played(e)) add("Watched")
    (e.runtime ?: (e.totalSeconds / 60).toInt()).takeIf { it > 0 }?.let { add(if (it == 1) "1 minute" else "$it minutes") }
    e.airDate?.take(10)?.let { add("Aired " + shortDay(it)) }
    story?.trim()?.trimEnd('.')?.takeIf { it.isNotBlank() }?.let(::add)
}.joinToString(". ")

@Composable
private fun EpisodeRow(series: Item, e: Item, wide: Boolean, now: Boolean, blurStill: Boolean = false, hideText: Boolean = false, onHold: () -> Unit, modifier: Modifier = Modifier, onPlay: () -> Unit) {
    val env = LocalEnv.current
    val seen = Changed.played(e)
    val begun = Changed.progress(e)
    val story = e.overview?.takeIf { it.isNotBlank() }
    // Its still is what stays bright beside its menu on a wide page.
    val lift = app.aurora.touch.design.rememberLift(e)
    Row(modifier.fillMaxWidth().lifts(lift).tap(spokenEpisode(e, now, story.takeIf { !hideText }), onHold, "Play", onPlay).padding(start = G.gutter, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.Top) {
        Lifted(lift, Modifier.width(if (wide) 220.dp else 140.dp).aspectRatio(16f / 9f), RoundedCornerShape(G.rCard)) {
            Art(env.catalog.imageUrl(e.stillUrl ?: e.backdropUrl), e.title, if (blurStill) Modifier.fillMaxSize().blur(18.dp) else Modifier.fillMaxSize())
            app.aurora.touch.design.PlaysMark(Modifier.align(Alignment.Center))
            begun?.let { ProgressLine(it, Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(8.dp)) }
            if (seen) app.aurora.touch.design.Tick(Modifier.align(Alignment.TopStart))
        }
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            if (now) T(if (begun != null) "Next  ·  Resume" else "Next", Type.caption, color = G.accent, weight = FontWeight.Bold)
            T("${e.episodeNumber ?: ""}. ${e.title}".removePrefix(". "), Type.label, maxLines = 2)
            T(episodeFacts(e), Type.caption, maxLines = 1)
            if (story != null && !hideText) T(story, Type.caption, Modifier.padding(top = 4.dp), color = G.inkDim, maxLines = if (wide) 4 else 3)
            // Its menu holds the whole story, and uncovers it there.
            else if (story != null) Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onHold), contentAlignment = Alignment.CenterStart) { T(STORY_HIDDEN, Type.caption, color = G.inkDim) }
        }
        // Its menu stands beside it: a hold alone is found by few.
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton(onClick = onHold, Modifier.semantics { contentDescription = "Options for ${episodeLine(e)}" }) { Icon(Icons.moreUp, null, Modifier.size(22.dp), tint = G.inkDim) }
            EpisodeDownload(series, e)
        }
    }
}

/** "8 Dec 2026" from "2026-12-08". */
private fun shortDay(iso: String): String = runCatching {
    val d = kotlinx.datetime.LocalDate.parse(iso)
    "${d.day} ${app.aurora.silo.MONTHS[d.month.ordinal]} ${d.year}"
}.getOrDefault(iso)

/** A franchise in release order, numbered, so the order to watch is never a guess. */
@Composable
private fun BoxSetSection(box: BoxSet, current: Item, onOpen: (Item) -> Unit) {
    val env = LocalEnv.current
    val films = box.items.sortedBy { it.releaseDate ?: it.year?.toString() }
    Column {
        T(listOfNotNull(box.title, box.firstYear?.let { f -> if (box.lastYear != null && box.lastYear != f) "$f to ${box.lastYear}" else "$f" }).joinToString("  ·  "), Type.meta, Modifier.padding(horizontal = G.gutter))
        Gap(h = 8.dp)
        LazyRow(contentPadding = PaddingValues(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
            itemsIndexed(films, key = { _, it -> it.id }) { i, f ->
                Column(Modifier.width(200.dp)) {
                    // The film whose page this is stands in its place in the row, ringed, and leads nowhere.
                    if (f.id == current.id) Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(G.rCard)).border(2.dp, G.ink, RoundedCornerShape(G.rCard)).semantics { contentDescription = "${f.title}, this film" }) {
                        Art(env.catalog.imageUrl(f.backdropUrl ?: f.posterUrl), f.title, Modifier.fillMaxSize())
                    } else TitleCard(f, env.catalog, Modifier.fillMaxWidth()) { onOpen(f) }
                    Gap(h = 8.dp)
                    T("${i + 1}. ${f.title}", Type.label, maxLines = 2, color = if (f.id == current.id) G.ink else G.inkDim)
                    T(listOfNotNull(f.year?.toString(), if (f.played) "Watched" else null).joinToString(" · "), Type.caption)
                }
            }
        }
    }
}

/** What a face and a whole name beside it need. */
private const val BESIDE_FACE = 232

/** Everyone in front of and behind the camera. Each opens their page. */
@Composable
private fun CastSection(item: Item, on: Item? = null) = app.aurora.touch.title.CastHere(item, on) { CastFaces(item) }

@Composable
private fun CastFaces(item: Item) {
    val env = LocalEnv.current
    val people = item.cast.take(16) + item.crew.filter { it.job in setOf("Director", "Creator", "Writer", "Screenplay") }.map { CastMember(it.name, it.job, it.photoUrl, it.personId) }
    // A small cast on a wide page is set across all of it, each face with its name beside it: in a row of circles half the line would be bare.
    if (people.size in 1..5 && (windowWide() - LocalRail.current.toInt()) / maxOf(people.size, 3) >= BESIDE_FACE && LocalDensity.current.fontScale < PLAIN) {
        Row(Modifier.fillMaxWidth().padding(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            people.forEach { p -> PersonTap(p, Modifier.weight(1f)) { lift -> Row(app.aurora.touch.title.laurelOn(Modifier.fillMaxWidth(), p, 112.dp, beside = true), verticalAlignment = Alignment.CenterVertically) {
                Lifted(lift, Modifier.size(112.dp), CircleShape) { Avatar(p.name, p.photoUrl?.let { env.catalog.imageUrl(it) }, 112) }
                Gap(w = 16.dp)
                Column(Modifier.weight(1f)) {
                    T(p.name, Type.title, maxLines = 2)
                    if (p.character.isNotBlank()) T(p.character, Type.meta, Modifier.padding(top = G.leading), maxLines = 2)
                    app.aurora.touch.title.CastNote(p)
                }
            } } }
            repeat(3 - people.size) { Spacer(Modifier.weight(1f)) }
        }
        return
    }
    val face = castFace(people.size, windowWide())
    LazyRow(contentPadding = PaddingValues(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        itemsIndexed(people, key = { i, p -> "${p.personId ?: p.name}-$i" }) { _, p ->
            PersonTap(p, Modifier.width((face + 16).dp)) { lift -> Column(app.aurora.touch.title.laurelOn(Modifier.fillMaxWidth(), p, face.dp)) {
                Lifted(lift, Modifier.size(face.dp), CircleShape) { Avatar(p.name, p.photoUrl?.let { env.catalog.imageUrl(it) }, face) }
                Gap(h = 8.dp)
                T(p.name, Type.caption, color = G.ink, maxLines = 2)
                if (p.character.isNotBlank()) T(p.character, Type.caption, Modifier.padding(top = G.leading - 2.dp), maxLines = 2)
                app.aurora.touch.title.CastNote(p)
            } }
        }
    }
}

/** The collections that hold this title, and a way to add it to one of this profile's own. */
@Composable
private fun AlsoInSection(item: Item, tick: Int, onAdd: () -> Unit, onOpen: (Item) -> Unit) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val load = rememberLoad(item.id, tick, env.demo) { env.catalog.itemCollections(item.id) }
    when (val s = load.state) {
        Load.Waiting -> Skeleton(Bones.Shelves, Modifier.height(120.dp))
        is Load.Failed -> T("Couldn’t read the collections. Tap to try again.", Type.body, Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { load.retry() }.padding(horizontal = G.gutter))
        is Load.Done -> Column {
            val v = s.value
            T(if (v.items.isEmpty()) "Not in any collection yet." else if (v.items.size == 1) "In 1 collection" else "In ${v.items.size} collections", Type.meta, Modifier.padding(horizontal = G.gutter))
            Gap(h = 8.dp)
            LazyRow(contentPadding = PaddingValues(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                items(v.items, key = { it.id }) { c ->
                    Column(Modifier.width(200.dp).tap(c.title, null) { nav.open(Page.Collection(c.id, c.title, server = c.source != "user")) }) {
                        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(G.rCard))) {
                            Art(env.catalog.imageUrl(c.backdropUrl ?: c.posterUrl), c.title, Modifier.fillMaxSize())
                        }
                        Gap(h = 8.dp)
                        T(c.title, Type.label, maxLines = 2)
                        if (c.itemCount > 0) T("${c.itemCount} titles", Type.caption)
                    }
                }
                item(key = "add") {
                    Column(Modifier.width(200.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(G.rCard)).background(G.fill(0.08f)).tap("Add to a collection", null, onAdd), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Icon(Icons.plus, null, Modifier.size(26.dp), tint = G.ink)
                        Gap(h = 4.dp)
                        T("Add to a collection", Type.label, maxLines = 2)
                    }
                }
            }
            if (v.previewItems.isNotEmpty() && v.items.size == 1) {
                Gap(h = 8.dp)
                ShelfRow("More from ${v.items[0].title}", v.previewItems, env.catalog, wide = true, cardWidth = 120.dp) { onOpen(it) }
            }
        }
    }
}

@Composable
private fun ExtrasSection(item: Item, onPlay: (Extra) -> Unit) {
    val env = LocalEnv.current
    LazyRow(contentPadding = PaddingValues(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
        items(item.extras, key = { it.contentId }) { x ->
            Column(Modifier.width(200.dp).tap(x.title ?: x.kind, null, "Play") { onPlay(x) }) {
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(G.rCard))) {
                    Art(env.catalog.imageUrl(x.stillUrl ?: item.backdropUrl), x.title ?: item.title, Modifier.fillMaxSize())
                }
                Gap(h = 8.dp)
                T(x.title ?: x.kind.replaceFirstChar { it.uppercase() }, Type.meta, maxLines = 2)
            }
        }
    }
}

/** Every fact the server holds, in two columns on a tablet, one on a phone. */
@Composable
private fun AboutSection(item: Item, wide: Boolean, extra: List<app.aurora.silo.ExternalRating>) {
    val v = item.versions.firstOrNull()
    val story = listOf(
        "About" to (item.overview ?: ""),
        "Cast" to item.cast.take(10).joinToString(", ") { if (it.character.isNotBlank()) "${it.name} (${it.character})" else it.name },
        "Directed by" to item.crew.filter { it.job.equals("Director", true) }.joinToString(", ") { it.name },
        "Written by" to item.crew.filter { it.job.contains("Writ", true) || it.job.contains("Screenplay", true) }.joinToString(", ") { it.name },
    )
    val honours = app.aurora.touch.title.honourFacts(item, extra)
    val facts = buildList {
        add("Genres" to item.genres.joinToString(", "))
        add((if (item.isSeries) "Network" else "Studio") to (item.networks + item.studios).distinct().take(3).joinToString(", "))
        add("Scores" to if (extra.isEmpty()) item.allRatings.joinToString("\n") { "${it.name.ifBlank { it.source }}  ${it.display}" }
            else app.aurora.silo.scoresOf(item, extra, ScoreSource.chosen(Prefs.scoreSources.takeIf { it != "all" })).joinToString("\n") { (s, r) -> "${s.long}  ${r.display}" } + "\nFrom MDBList")
        addAll(honours)
        add("Moods and themes" to item.keywords.take(8).joinToString(", "))
        add("Country" to item.countries.joinToString(", ") { app.aurora.silo.countryName(it).ifBlank { it } })
        add("Original language" to (item.originalLanguage?.let { app.aurora.silo.languageName(it).ifBlank { it } }.orEmpty()))
        if (item.originalTitle != null && item.originalTitle != item.title) add("Original title" to item.originalTitle!!)
        if (item.isSeries) add("Status" to item.showStatus.orEmpty())
        if (v != null) {
            add("Video" to listOfNotNull(v.resolution, v.codecVideo?.uppercase(), if (v.hdr) "HDR" else null, v.container?.uppercase()).joinToString(" · "))
            add("Audio" to v.audioTracks.take(4).joinToString("\n") { a -> listOfNotNull(a.title ?: a.language?.uppercase(), a.codec?.uppercase(), a.layout ?: a.channels?.let { "${it}ch" }).joinToString(" · ") })
        }
        item.upcomingEvent?.let { add("Coming up" to "${it.episodeTitle ?: "New episode"}, ${app.aurora.touch.library.dayWord(it.airDate)}") }
    }
    if (wide) Row(Modifier.fillMaxWidth().padding(horizontal = G.gutter)) {
        // The story in lines the eye can follow, the facts beside it in two columns.
        Column(Modifier.weight(1.3f).widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { story.forEach { (l, t) -> Fact(l, t) } }
        Gap(w = 48.dp)
        val told = facts.filter { it.second.isNotBlank() }
        Row(Modifier.weight(1.4f), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            told.chunked(((told.size + 1) / 2).coerceAtLeast(1)).forEach { part -> Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) { part.forEach { (l, t) -> Fact(l, t) } } }
        }
    } else Column(Modifier.padding(horizontal = G.gutter), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        (story + facts).forEach { (l, t) -> Fact(l, t) }
    }
}

@Composable
private fun Fact(label: String, value: String) {
    if (value.isBlank()) return
    Column {
        T(label, Type.caption)
        Gap(h = 4.dp)
        T(value, Type.meta, color = G.ink, maxLines = 8)
    }
}

/** "Extended Edition · 4K HDR · 2h 41m" for a file. [short] keeps the cut's name, or the picture. */
fun versionLabel(v: Version, short: Boolean = false): String {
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
    val len = v.durationSeconds?.takeIf { it > 0 }?.let { s -> val m = (s / 60).toInt(); if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min" }
    val sound = v.audioTracks.firstOrNull { it.default }?.codec ?: v.codecAudio
    return listOfNotNull(v.editionRaw, pic, sound?.uppercase(), len).joinToString(" · ").ifEmpty { "Version" }
}
