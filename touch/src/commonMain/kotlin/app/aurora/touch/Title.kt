package app.aurora.touch

import app.aurora.touch.design.Icons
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
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.ModalBottomSheet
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
import app.aurora.silo.ItemVideo
import app.aurora.silo.PlayRequest
import app.aurora.silo.Season
import app.aurora.silo.Version
import app.aurora.silo.bestTrailer
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.MetaLine
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.ProgressLine
import app.aurora.touch.design.RatingsStrip
import app.aurora.touch.design.T
import app.aurora.touch.design.awning
import app.aurora.touch.design.TitleArt
import app.aurora.touch.design.Type
import app.aurora.touch.design.calloutOf
import app.aurora.touch.design.moodLine
import app.aurora.touch.design.remainingEnds
import app.aurora.touch.design.tap
import kotlinx.coroutines.launch

/** A page's own Back button, beside its name. */
@Composable
fun BackBar(name: String) {
    val nav = LocalNav.current
    Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 8.dp, vertical = 4.dp).padding(top = awning()), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { nav.back() }) { Icon(Icons.back, contentDescription = "Back", Modifier.size(22.dp), tint = G.ink) }
        Gap(w = 4.dp)
        T(name, Type.page, maxLines = 1)
    }
}

/** The name of a place: with its arrow when another page led here, large and alone when the bar or the rail did. */
@Composable
fun PlaceHead(name: String, modifier: Modifier = Modifier) {
    if (LocalAsPage.current) BackBar(name)
    else T(name, Type.display, modifier.windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = G.gutter, vertical = 12.dp), maxLines = 1)
}

/** Thumbs as Silo's 1 to 10 scale, as on the TV: not for me, I like this, love this. */
enum class Thumb(val label: String, val score: Int) { Down("Not for me", 2), Up("I like this", 7), Love("Love this!", 10) }

fun thumbOf(rating: Int?): Thumb? = when {
    rating == null -> null
    rating <= 4 -> Thumb.Down
    rating <= 8 -> Thumb.Up
    else -> Thumb.Love
}

/** The sections under a title's buttons, as the TV's tabs. */
private enum class Section(val label: String) {
    Episodes("Episodes"), More("More like this"), Collection("Box set"), Cast("Cast and crew"), AlsoIn("Collections"), Extras("Trailers and more"), About("Details"),
}

private class TitleData(val item: Item, val next: Item?, val box: BoxSet?, val more: List<Item>)

/** A film's or a series' page, as the TV's: the facts, Play and its buttons, then the sections. */
@Composable
fun TitleScreen(id: String, width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val plays by env.playbacks.collectAsState()
    val load = rememberLoad(id, plays, env.demo, memo = "title:$id:${env.demo}") {
        val item = env.catalog.item(id)
        // A series plays its next-up episode: fetched for the button's label and resume point.
        val next = item.playContentId?.takeIf { item.isSeries }?.let { runCatching { env.catalog.item(it) }.getOrNull() }
        val box = if (item.isSeries) null else runCatching { env.catalog.boxSet(item.id) }.getOrNull()
        val more = runCatching { env.catalog.moreLikeThis(id) }.getOrDefault(emptyList())
        TitleData(item, next, box, more)
    }
    when (val s = load.state) {
        Load.Waiting -> Column { BackBar(""); Waiting() }
        is Load.Failed -> Column { BackBar(""); Problem(s.message, onRetry = load::retry) }
        is Load.Done -> TitleBody(s.value, width, onOpen = { nav.open(Page.Title(it.detailTarget, it.title)) })
    }
}


@Composable
private fun TitleBody(data: TitleData, width: Int, onOpen: (Item) -> Unit) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    val item = data.item
    val next = data.next
    val wide = isWide(width)
    var listed by remember(item.id) { mutableStateOf(Listed.of(item.id, item.userState?.inWatchlist)) }
    var watched by remember(item.id) { mutableStateOf(Changed.played(item)) }
    var rating by remember(item.id) { mutableStateOf(item.userRating) }
    var notInterested by remember(item.id) { mutableStateOf(item.userState?.notInterested == true) }
    var rateOpen by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    var versionsOpen by remember { mutableStateOf(false) }
    var synopsis by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    var collectTick by remember { mutableStateOf(0) }
    var own by remember { mutableStateOf<List<app.aurora.silo.PersonalCollection>?>(null) }
    fun collect() {
        scope.launch {
            runCatching { env.catalog.ownCollectionsFor(item.id) }
                .onSuccess { if (it.isEmpty()) Notice.show("No collections of your own yet. Make one in Silo, then add titles here.") else own = it }
                .onFailure { Notice.show(NO_REACH) }
        }
    }
    val versions = if (item.isSeries) emptyList() else item.versions
    var picked by rememberSaveable(item.id) { mutableStateOf<String?>(null) }
    val target = next ?: item
    val resumable = target.progress != null
    val playLabel = when {
        item.isSeries && next != null -> (if (resumable) "Resume " else "Play ") + (next.episodeLabel ?: "")
        resumable -> "Resume"
        else -> "Play"
    }.trim()

    fun play(it: Item, request: PlayRequest) = env.start(it, request)

    // A series here in part: the seasons Silo's request service could still fetch, as on the TV.
    val tmdb = item.tmdbId?.toLongOrNull()
    var askFor by remember(item.id) { mutableStateOf<app.aurora.silo.RequestMedia?>(null) }
    val canAskMissing = rememberLoad(item.id, env.demo) {
        if (!item.isSeries || tmdb == null || !runCatching { env.catalog.requestStatus().usable }.getOrDefault(false)) false
        else runCatching { env.catalog.requestDetail("series", tmdb) }.getOrNull()?.let { it.request.requestable && it.missing.isNotEmpty() } == true
    }
    fun markWatched() = Doing.watched(env, item, !watched) { watched = it }

    val sections = buildList {
        if (item.isSeries) add(Section.Episodes)
        if (data.more.isNotEmpty()) add(Section.More)
        if (data.box != null && data.box.items.size > 1) add(Section.Collection)
        if (KidsMode.on) return@buildList
        if (item.cast.isNotEmpty() || item.crew.isNotEmpty()) add(Section.Cast)
        add(Section.AlsoIn)
        if (item.extras.isNotEmpty()) add(Section.Extras)
        add(Section.About)
    }
    var section by rememberSaveable(item.id) { mutableStateOf(sections.firstOrNull()?.name.orEmpty()) }

    fun trailer() = when (val t = item.bestTrailer()) {
        is Extra -> play(item, PlayRequest(t.contentId))
        is ItemVideo -> { runCatching { uri.openUri("https://www.youtube.com/watch?v=${t.siteKey}") }; Unit }
        else -> { scope.launch {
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
    // A film that can be kept shows Download; where nothing can be, the trailer has its place.
    val keeps = !item.isSeries && o != null && item.versions.isNotEmpty() && (o.usable || o.find(item.id) != null)
    val kids = KidsMode.on

    val head: @Composable () -> Unit = {
        Column(Modifier.padding(horizontal = G.gutter).widthIn(max = 640.dp)) {
            TitleArt(item, env.catalog::imageUrl, height = if (wide) 88.dp else 84.dp, maxWidth = 300.dp)
            Gap(h = 12.dp)
            FactsLine(item, watched = watched)
            Gap(h = 16.dp)
            val left = remainingText(target)
            // On a wide page the button stands under the name, not across the picture.
            val span = if (wide) Modifier.widthIn(max = 440.dp).fillMaxWidth() else Modifier.fillMaxWidth()
            PlayPill(playLabel + (left?.let { ", $it" } ?: ""), span) { play(target, PlayRequest(target.id, fileId = picked)) }
            Gap(h = 8.dp)
            Row(span, horizontalArrangement = Arrangement.SpaceBetween) {
                WordButton("My List", if (listed) Icons.check else Icons.plus, label = if (listed) "Remove from My List" else "Add to My List", active = listed) {
                    haptic.flick(!listed); Doing.list(env, item.id, !listed) { listed = it }
                }
                if (!kids) {
                    val t = thumbOf(rating)
                    WordButton(when (t) { Thumb.Down -> "Not for me"; Thumb.Up -> "Liked"; Thumb.Love -> "Loved"; null -> "Rate" }, when (t) { Thumb.Down -> Icons.thumbDown; Thumb.Love -> Icons.heart; Thumb.Up -> Icons.thumbUp; null -> Icons.thumbUp }, label = "Rate", active = t != null) { rateOpen = true }
                }
                val clip = item.bestTrailer() != null
                if (keeps) FilmDownload(item, picked)
                else if (!kids && clip) WordButton("Trailer", Icons.film, onClick = ::trailer)
                // No trailer, no button that promises one: the place goes to what is used next most.
                else if (!kids) WordButton("Watched", if (watched) Icons.checkCircle else Icons.circle, label = if (watched) "Mark as unwatched" else "Mark as watched", active = watched) {
                    if (item.isSeries) Ask.put(seriesWatched(item, !watched) { markWatched() }) else markWatched()
                }
                WordButton("More", Icons.more) { moreOpen = true }
            }
            Gap(h = 16.dp)
            if (item.isSeries && next != null) {
                T("${next.episodeLabel ?: ""}  ${next.title}".trim(), Type.label)
                Gap(h = 4.dp)
                Synopsis(next.overview ?: item.overview.orEmpty(), 3) { synopsis = true }
            // A film not yet seen keeps its plot covered when the profile asks; a tap reads it.
            } else if (Prefs.hidePlots && !item.isSeries && !watched && !item.overview.isNullOrBlank())
                T("Plot hidden until you watch it. Tap to read it.", Type.body, Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = "Read the plot") { synopsis = true }, color = G.inkDim)
            else Synopsis(item.overview ?: item.tagline.orEmpty(), 3) { synopsis = true }
            if (!kids) {
                RatingsStrip(item, Modifier.padding(top = 16.dp), max = 5, wrap = true, said = "imdb")
                moodLine(item, 4).takeIf { it.isNotEmpty() }?.let { T(it, Type.meta, Modifier.padding(top = 8.dp), color = G.muted) }
                val stars = if (item.isSeries) emptyList() else item.cast.take(3)
                val maker = item.crew.firstOrNull { it.job.equals("Director", true) || it.job.equals("Creator", true) }.takeIf { !item.isSeries }
                if (stars.isNotEmpty() || maker != null) {
                    Gap(h = 16.dp)
                    FaceLine(stars, maker?.let { CastMember(it.name, if (it.job.equals("Creator", true)) "Created by" else "Director", it.photoUrl, it.personId) })
                }
            }
            Gap(h = 24.dp)
        }
    }
    val backButton: @Composable () -> Unit = {
        Box(Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(start = 16.dp, top = 8.dp).size(48.dp).clickable(role = Role.Button) { nav.back() }.semantics { contentDescription = "Back" }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(G.veil), contentAlignment = Alignment.Center) {
                Icon(Icons.back, null, Modifier.size(22.dp), tint = G.ink)
            }
        }
    }
    val art = env.catalog.imageUrl(item.backdropUrl ?: item.seriesBackdropUrl ?: item.posterUrl)
    val listState = rememberLazyListState()

    // The arrow stays in reach while the page scrolls under it.
    Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize(), state = listState) {
        item(key = "top") {
            if (wide) {
                // On a landscape tablet the words sit over the picture, as on the TV, so Play shows without a scroll.
                Box(Modifier.fillMaxWidth()) {
                    Box(Modifier.align(Alignment.TopEnd).fillMaxWidth(0.74f).height(480.dp)
                        .fade(Brush.horizontalGradient(0f to Color.Transparent, 0.4f to Color.Black.copy(alpha = 0.55f), 0.66f to Color.Black))
                        .fade(Brush.verticalGradient(0.45f to Color.Black, 1f to Color.Transparent))) {
                        Art(art, item.title, Modifier.fillMaxSize().filmPicture(item.id, art), onMood = app.aurora.touch.design.Aura::take, placeholder = Color.Transparent)
                    }
                    Column(Modifier.padding(top = 140.dp)) { head() }
                }
            } else {
                val high = screenHigh()
                Box(Modifier.fillMaxWidth()) {
                    Box(Modifier.fillMaxWidth().height((high * 0.53f).dp).graphicsLayer {
                        // The picture lags a little behind the words, as if it stood further off.
                        if (listState.firstVisibleItemIndex == 0) translationY = listState.firstVisibleItemScrollOffset * 0.35f
                    }.fade(Brush.verticalGradient(0.42f to Color.Black, 0.78f to Color.Black.copy(alpha = 0.3f), 1f to Color.Transparent))) {
                        Art(art, item.title, Modifier.fillMaxSize().filmPicture(item.id, art), alignment = Alignment.TopCenter, onMood = app.aurora.touch.design.Aura::take, placeholder = Color.Transparent)
                    }
                    Box(Modifier.fillMaxWidth().height(140.dp).background(Brush.verticalGradient(listOf(Color(0x66000000), Color.Transparent))))
                    // The name stands on the faded foot of the picture; Play comes at once after one line.
                    Column(Modifier.padding(top = (high * 0.405f).dp - 84.dp)) { head() }
                }
            }
        }
        if (item.isSeries) {
            // Many episodes push the rest far down, so a series keeps its parts side by side.
            item(key = "tabs") {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    sections.forEach { s -> Chip(s.label, selected = section == s.name) { section = s.name } }
                }
                Gap(h = 12.dp)
            }
            when (sections.firstOrNull { it.name == section } ?: sections.first()) {
                Section.Episodes -> item(key = "episodes") { EpisodesSection(item, next, wide, onPlay = { e, req -> play(e, req) }) }
                Section.More -> data.more.chunked(posterColumns(width)).forEachIndexed { i, line ->
                    item(key = "more-$i") {
                        Row(Modifier.padding(horizontal = G.gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                            line.forEach { m -> PosterCard(m, env.catalog, Modifier.weight(1f)) { onOpen(m) } }
                            repeat(posterColumns(width) - line.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                Section.Collection -> item(key = "box") { BoxSetSection(data.box!!, item, onOpen) }
                Section.Cast -> item(key = "cast") { CastSection(item) }
                Section.AlsoIn -> item(key = "also") { AlsoInSection(item, collectTick, onAdd = { collect() }, onOpen) }
                Section.Extras -> item(key = "extras") { ExtrasSection(item) { x -> play(item, PlayRequest(x.contentId)) } }
                Section.About -> item(key = "about") { AboutSection(item, wide) }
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
                    else -> AboutSection(item, wide)
                }
                Gap(h = 24.dp)
            }
        }
        item(key = "end") { Spacer(Modifier.height(foot(32))) }
    }
    backButton()
    }

    ChoiceSheet(if (rateOpen) "Rate ${item.title}" else null, Thumb.entries.map { it to it.label }, thumbOf(rating), { chosen ->
        val before = rating
        // The same thumb again clears it.
        val score = if (chosen == thumbOf(before)) null else chosen.score
        rating = score
        Notice.scope.launch {
            runCatching { env.catalog.setRating(item.id, score); app.aurora.touch.library.Books.forget() }
                .onSuccess { Notice.show(when (thumbOf(score)) { null -> "Rating removed"; Thumb.Down -> "Noted. Fewer like this."; else -> "Rating saved" }) }
                .onFailure { rating = before; Notice.show(NO_REACH) }
        }
    }) { rateOpen = false }

    if (moreOpen) ActSheet(buildList {
        if (resumable) add(Act("Play from the start", Icons.restart) { play(target, PlayRequest(target.id, startAt = 0.0, fileId = picked)) })
        if (!kids) {
            if (item.bestTrailer() == null) add(Act("Look for a trailer", Icons.film) { trailer() }) else if (keeps) add(Act("Trailer", Icons.film) { trailer() })
            add(Act(if (watched) "Mark as unwatched" else "Mark as watched", if (watched) Icons.circle else Icons.checkCircle) {
                if (item.isSeries) Ask.put(seriesWatched(item, !watched) { markWatched() }) else markWatched()
            })
            add(Act("Add to a collection", Icons.folderPlus) { collect() })
            if (versions.size > 1) add(Act("Version", Icons.layers, versionLabel(versions.firstOrNull { it.fileId == picked } ?: versions.first(), short = true)) { versionsOpen = true })
            add(Act("Play without saving to history", Icons.eyeOff) { play(target, PlayRequest(target.id, fileId = picked, incognito = true)) })
            if ((canAskMissing.state as? Load.Done)?.value == true && tmdb != null) add(Act("Get missing seasons", Icons.download) {
                askFor = app.aurora.silo.RequestMedia(tmdb, "series", item.title, item.year, item.overview, item.posterUrl, item.backdropUrl, availability = "partially_available")
            })
            add(Act(if (notInterested) "Show in recommendations again" else "Not interested", Icons.block) {
                fun put(on: Boolean, tell: Boolean) {
                    notInterested = on
                    if (on) Changed.hidden[item.id] = true else Changed.hidden -= item.id
                    Notice.scope.launch { runCatching { env.catalog.setNotInterested(item.id, on); app.aurora.touch.library.Books.forget() }.onFailure { notInterested = !on; Changed.hidden -= item.id; Notice.show(NO_REACH) } }
                    if (tell) Notice.undoable(if (on) "Hidden from your recommendations" else "Back in your recommendations", undo = { put(!on, false) }, commit = null)
                }
                put(!notInterested, true)
            })
        }
        if (isEmpty()) add(Act("Play", Icons.play) { play(target, PlayRequest(target.id, fileId = picked)) })
    }, { moreOpen = false }) { T(item.title, Type.lead, Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 4.dp), maxLines = 2) }
    own?.let { o ->
        ActSheet(o.map { c ->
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
        }, { own = null }) { T("Add to a collection", Type.lead, Modifier.padding(start = 24.dp, top = 24.dp, bottom = 4.dp)) }
    }
    RequestSheet(askFor, onClose = { askFor = null })
    ChoiceSheet(if (versionsOpen) "Version" else null, versions.map { it.fileId to versionLabel(it) }, picked ?: versions.firstOrNull()?.fileId, { picked = it }) { versionsOpen = false }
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

/** The synopsis, first sentence bright, cut to [lines]. A long one opens whole with a tap. */
@Composable
private fun Synopsis(text: String, lines: Int, onOpen: () -> Unit) {
    val (lead, rest) = remember(text) { leadOf(text) }
    val long = text.length > lines * 48
    val ink = G.ink
    val curl = app.aurora.touch.design.curled(text)
    val set = remember(text, ink) {
        buildAnnotatedString {
            if (rest.isEmpty()) { if (text.length <= 170) pushStyle(SpanStyle(color = ink)); append(curl) }
            else { pushStyle(SpanStyle(color = ink, fontWeight = FontWeight.Medium)); append(app.aurora.touch.design.curled(lead)); pop(); append(" "); append(app.aurora.touch.design.curled(rest)) }
        }
    }
    Column(if (long) Modifier.clickable(role = Role.Button, onClickLabel = "Read all of it", onClick = onOpen) else Modifier) {
        androidx.compose.foundation.text.BasicText(set, style = Type.body, maxLines = lines, overflow = TextOverflow.Ellipsis)
        if (long) T("Read more", Type.label, Modifier.padding(top = 4.dp), color = G.ink)
    }
}

/** The whole of some text in a sheet: headings and paragraphs. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TextSheet(title: String, parts: List<Pair<String, String>>, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = G.surface, shape = RoundedCornerShape(topStart = G.rPanel, topEnd = G.rPanel)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            T(title, Type.lead, maxLines = 2)
            parts.forEach { (head, body) ->
                if (head.isNotBlank()) T(head, Type.label)
                if (body.isNotBlank()) T(body, Type.body, maxLines = 80)
            }
            Gap(h = 16.dp)
        }
    }
}

/** Who is in the film and who made it, as small faces, as on the TV. */
@Composable
private fun FaceLine(stars: List<CastMember>, maker: CastMember?) {
    val spoken = listOfNotNull(stars.takeIf { it.isNotEmpty() }?.let { c -> "Starring " + c.joinToString(", ") { it.name } }, maker?.let { "${it.character} ${it.name}" }).joinToString(". ")
    Row(Modifier.horizontalScroll(rememberScrollState()).clearAndSetSemantics { contentDescription = spoken }, horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        stars.forEach { Face(it.name, null, it.photoUrl) }
        if (maker != null) Face(maker.name, maker.character, maker.photoUrl)
    }
}

@Composable
private fun Face(name: String, role: String?, photo: String?) {
    val env = LocalEnv.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Avatar(name, photo?.let { env.catalog.imageUrl(it) }, 32)
        Gap(w = 8.dp)
        Column {
            if (role != null) T(role, Type.caption, color = G.muted, maxLines = 1)
            T(name, Type.caption, color = G.ink, maxLines = 1)
        }
    }
}

/** A round face, or initials when the server has no photo. */
@Composable
fun Avatar(name: String, url: String?, size: Int) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(G.fill(0.22f)), contentAlignment = Alignment.Center) {
        if (url != null) Art(url, name, Modifier.fillMaxSize(), placeholder = Color.Transparent)
        else T(name.split(' ').mapNotNull { it.firstOrNull()?.uppercase() }.take(2).joinToString(""), Type.caption, color = G.ink, weight = FontWeight.Bold)
    }
}

private fun seasonName(s: Season) = s.title.ifBlank { if (s.isSpecials) "Specials" else "Season ${s.number}" }

/**
 * A series' episodes: season chips, then the episodes of the chosen season, starting on the
 * season the profile is up to. A tap plays; a hold marks one watched or plays it from the start.
 */
@Composable
private fun EpisodesSection(series: Item, next: Item?, wide: Boolean, onPlay: (Item, PlayRequest) -> Unit) {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    val seasons = rememberLoad(series.id, env.demo) { env.catalog.seasons(series.id).sortedBy { if (it.isSpecials) 9999 else it.number } }
    val list = (seasons.state as? Load.Done)?.value
    var season by rememberSaveable(series.id) { mutableStateOf(next?.seasonNumber ?: series.playSeasonNumber) }
    LaunchedEffect(list) { if (list != null && (season == null || list.none { it.number == season })) season = list.firstOrNull { !it.isSpecials }?.number ?: list.firstOrNull()?.number }
    var tick by remember { mutableStateOf(0) }
    val episodes = rememberLoad(series.id, season, tick) { season?.let { env.catalog.episodes(series.id, it) } ?: emptyList() }
    var held by remember { mutableStateOf<Item?>(null) }
    Column {
        // The strip opens on the season in hand, however far along it is.
        if (list != null && list.size > 1) LazyRow(state = rememberLazyListState((list.indexOfFirst { it.number == season } - 1).coerceAtLeast(0)), contentPadding = PaddingValues(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list, key = { it.number }) { s -> Chip(seasonName(s), selected = s.number == season) { season = s.number } }
        }
        list?.firstOrNull { it.number == season }?.let { s ->
            // A 44pt tall target: caption text alone is about 16pt.
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = G.gutter, top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.heightIn(min = 44.dp).clickable(role = Role.Button) { askSeason(env, series, s) { tick++ } }.padding(end = 12.dp), contentAlignment = Alignment.CenterStart) {
                    T("Mark all of ${seasonName(s)}", Type.caption, color = G.inkDim)
                }
                (episodes.state as? Load.Done)?.value?.let { SeasonDownload(series, s, seasonName(s), it) }
            }
        }
        when (val e = episodes.state) {
            Load.Waiting -> Waiting(Modifier.height(120.dp))
            is Load.Failed -> Problem(e.message, Modifier.height(160.dp), onRetry = episodes::retry)
            is Load.Done -> e.value.forEach { ep ->
                // After the episode you're on, Silo's spoiler settings cover the still and the story.
                val ahead = !ep.played && ep.progress == null && ep.id != next?.id
                EpisodeRow(series, ep, wide, blurStill = ahead && Roaming.hideEpisodeImages, hideText = ahead && Roaming.hideEpisodeText, onHold = { held = ep }) { onPlay(ep, PlayRequest(ep.id)) }
            }
        }
    }
    held?.let { ep ->
        val seen = Changed.played(ep)
        ActSheet(buildList {
            add(Act(if (ep.progress != null) "Resume" else "Play", Icons.play, remainingText(ep)) { onPlay(ep, PlayRequest(ep.id)) })
            if (ep.resumeSeconds > 0) add(Act("Play from the start", Icons.restart) { onPlay(ep, PlayRequest(ep.id, startAt = 0.0)) })
            add(Act(if (seen) "Mark as unwatched" else "Mark as watched", if (seen) Icons.circle else Icons.checkCircle) { Doing.watched(env, ep, !seen) })
            // Someone who starts late has seen what comes before.
            val before = (episodes.state as? Load.Done)?.value.orEmpty().filter { (it.episodeNumber ?: 0) < (ep.episodeNumber ?: 0) && !Changed.played(it) }
            if (!seen && before.isNotEmpty()) add(Act("Mark all before this as watched", Icons.checkTwo) {
                before.forEach { Changed.played[it.id] = true }
                Notice.undoable("${before.size} episode${if (before.size == 1) "" else "s"} marked as watched", undo = { before.forEach { Changed.played -= it.id } }) {
                    before.forEach { b -> runCatching { env.catalog.setWatched(b.id, true) }.onFailure { Changed.played -= b.id; Notice.show(NO_REACH) } }
                }
            })
        }, { held = null }) { T(episodeLine(ep), Type.lead, Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 4.dp), maxLines = 2) }
    }
}

/** The question behind "Mark season": both ways, and a way out. */
private fun askSeason(env: TouchEnv, series: Item, s: Season, done: () -> Unit) {
    fun mark(on: Boolean) {
        Notice.scope.launch {
            runCatching {
                // What each episode was, so Undo gives that back and not merely the opposite.
                val changed = env.catalog.episodes(series.id, s.number).filter { it.played != on }
                val id = s.contentId
                if (id != null) env.catalog.setWatched(id, on) else changed.forEach { env.catalog.setWatched(it.id, on) }
                changed
            }.onSuccess { changed ->
                Changed.played.clear(); done()
                Notice.undoable("${seasonName(s)} marked as ${if (on) "watched" else "unwatched"}", {
                    Notice.scope.launch {
                        runCatching { changed.forEach { env.catalog.setWatched(it.id, !on) } }
                            .onSuccess { Changed.played.clear(); done(); Notice.show("${seasonName(s)} is as it was") }.onFailure { done(); Notice.show(NO_REACH) }
                    }
                }, null)
            }.onFailure { Notice.show(NO_REACH) }
        }
    }
    Ask.put(Ask.Question(
        "Mark all of ${seasonName(s)}?",
        (if (s.episodeCount > 0) "${s.episodeCount} episode${if (s.episodeCount == 1) "" else "s"} of ${series.title}. " else "Every episode of this season of ${series.title}. ") +
            "Unwatched also clears their resume points. Your watch history stays.",
        listOf(Ask.Choice("Mark as watched") { mark(true) }, Ask.Choice("Mark as unwatched") { mark(false) }),
    ))
}

@Composable
private fun EpisodeRow(series: Item, e: Item, wide: Boolean, blurStill: Boolean = false, hideText: Boolean = false, onHold: () -> Unit, onPlay: () -> Unit) {
    val env = LocalEnv.current
    val seen = Changed.played(e)
    Row(Modifier.fillMaxWidth().tap("Play " + episodeLine(e), onHold, onPlay).padding(start = G.gutter, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.width(if (wide) 220.dp else 140.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(G.rCard))) {
            Art(env.catalog.imageUrl(e.stillUrl ?: e.backdropUrl), e.title, if (blurStill) Modifier.fillMaxSize().blur(18.dp) else Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center).size(32.dp).background(Color(0x99000000), CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.play, null, Modifier.size(18.dp), tint = Color.White)
            }
            e.progress?.let { ProgressLine(it, Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(8.dp)) }
            if (seen) app.aurora.touch.design.Tick(Modifier.align(Alignment.TopStart))
        }
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            T("${e.episodeNumber ?: ""}. ${e.title}".removePrefix(". "), Type.label, maxLines = 2)
            T(listOfNotNull(runtimeText(e.runtime ?: (e.totalSeconds / 60).toInt()), e.airDate?.take(10)?.let { "Aired " + shortDay(it) }).joinToString("  ·  "), Type.caption, maxLines = 1)
            e.overview?.takeIf { it.isNotBlank() && !hideText }?.let { T(it, Type.caption, Modifier.padding(top = 4.dp), color = G.inkDim, maxLines = if (wide) 4 else 3) }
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
                    TitleCard(f, env.catalog, Modifier.fillMaxWidth()) { if (f.id != current.id) onOpen(f) }
                    Gap(h = 8.dp)
                    T("${i + 1}. ${f.title}", Type.label, maxLines = 1, color = if (f.id == current.id) G.ink else G.inkDim)
                    T(listOfNotNull(f.year?.toString(), if (f.played) "Watched" else null).joinToString(" · "), Type.caption)
                }
            }
        }
    }
}

/** Everyone in front of and behind the camera. Each opens their page. */
@Composable
private fun CastSection(item: Item) {
    val nav = LocalNav.current
    val env = LocalEnv.current
    val people = item.cast.take(16) + item.crew.filter { it.job in setOf("Director", "Creator", "Writer", "Screenplay") }.map { CastMember(it.name, it.job, it.photoUrl, it.personId) }
    LazyRow(contentPadding = PaddingValues(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        itemsIndexed(people, key = { i, p -> "${p.personId ?: p.name}-$i" }) { _, p ->
            Column(Modifier.width(96.dp).tap(if (p.character.isNotBlank()) "${p.name} as ${p.character}" else p.name, null) {
                p.personId?.let { nav.open(Page.Person(it, p.name)) }
            }, horizontalAlignment = Alignment.CenterHorizontally) {
                Avatar(p.name, p.photoUrl?.let { env.catalog.imageUrl(it) }, 80)
                Gap(h = 8.dp)
                T(p.name, Type.caption, color = G.ink, maxLines = 2, align = TextAlign.Center)
                if (p.character.isNotBlank()) T(p.character, Type.caption, maxLines = 1, align = TextAlign.Center)
            }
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
        Load.Waiting -> Waiting(Modifier.height(120.dp))
        is Load.Failed -> Problem(s.message, Modifier.height(160.dp), onRetry = load::retry)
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
                        T(c.title, Type.label, maxLines = 1)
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
            Column(Modifier.width(200.dp).tap("Play ${x.title ?: x.kind}", null) { onPlay(x) }) {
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
private fun AboutSection(item: Item, wide: Boolean) {
    val v = item.versions.firstOrNull()
    val story = listOf(
        "About" to (item.overview ?: ""),
        "Cast" to item.cast.take(10).joinToString(", ") { if (it.character.isNotBlank()) "${it.name} (${it.character})" else it.name },
        "Directed by" to item.crew.filter { it.job.equals("Director", true) }.joinToString(", ") { it.name },
        "Written by" to item.crew.filter { it.job.contains("Writ", true) || it.job.contains("Screenplay", true) }.joinToString(", ") { it.name },
    )
    val facts = buildList {
        add("Genres" to item.genres.joinToString(", "))
        add((if (item.isSeries) "Network" else "Studio") to (item.networks + item.studios).distinct().take(3).joinToString(", "))
        add("Scores" to item.allRatings.joinToString("\n") { "${it.name.ifBlank { it.source }}  ${it.display}" })
        add("Moods and themes" to item.keywords.take(8).joinToString(", "))
        add("Country" to item.countries.joinToString(", ") { app.aurora.silo.countryName(it).ifBlank { it } })
        add("Original language" to (item.originalLanguage?.let { app.aurora.silo.languageName(it).ifBlank { it } }.orEmpty()))
        if (item.originalTitle != null && item.originalTitle != item.title) add("Original title" to item.originalTitle!!)
        if (item.isSeries) add("Status" to item.showStatus.orEmpty())
        if (v != null) {
            add("Video" to listOfNotNull(v.resolution, v.codecVideo?.uppercase(), if (v.hdr) "HDR" else null, v.container?.uppercase()).joinToString(" · "))
            add("Audio" to v.audioTracks.take(4).joinToString("\n") { a -> listOfNotNull(a.title ?: a.language?.uppercase(), a.codec?.uppercase(), a.layout ?: a.channels?.let { "${it}ch" }).joinToString(" · ") })
        }
        item.upcomingEvent?.let { add("Coming up" to "${it.episodeTitle ?: "New episode"} on ${it.airDate.take(10)}") }
    }
    if (wide) Row(Modifier.fillMaxWidth().padding(horizontal = G.gutter)) {
        Column(Modifier.weight(1f).padding(end = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { story.forEach { (l, t) -> Fact(l, t) } }
        Column(Modifier.width(300.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { facts.forEach { (l, t) -> Fact(l, t) } }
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
