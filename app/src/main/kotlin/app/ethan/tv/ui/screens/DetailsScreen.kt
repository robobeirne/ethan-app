package app.ethan.tv.ui.screens

import app.ethan.tv.ui.components.focusSoon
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.unit.dp
import app.ethan.silo.Item
import app.ethan.silo.PlayRequest
import app.ethan.silo.Season
import app.ethan.tv.LocalGraph
import app.ethan.tv.ui.components.Art
import app.ethan.tv.ui.components.Backdrop
import app.ethan.tv.ui.components.Centered
import app.ethan.tv.ui.components.ErrorPanel
import app.ethan.tv.ui.components.Focusable
import app.ethan.tv.ui.components.Gap
import app.ethan.tv.ui.components.Icon
import app.ethan.tv.ui.components.Icons
import app.ethan.tv.ui.components.Load
import app.ethan.tv.ui.components.MetaLine
import app.ethan.tv.ui.components.PillButton
import app.ethan.tv.ui.components.PivotSpec
import app.ethan.tv.ui.components.ProgressLine
import app.ethan.tv.ui.components.Spinner
import app.ethan.tv.ui.components.TitleArt
import app.ethan.tv.ui.components.remainingText
import app.ethan.tv.ui.components.rememberLoader
import app.ethan.tv.ui.components.runtimeText
import app.ethan.tv.ui.nav.LocalNav
import app.ethan.tv.ui.nav.Route
import app.ethan.tv.ui.theme.G
import app.ethan.tv.ui.theme.T
import app.ethan.tv.ui.theme.Type
import kotlinx.coroutines.launch

private enum class Section(val label: String) { Episodes("Episodes"), More("More Like This"), Extras("Trailers & More"), About("Details") }

/** Thumbs as Silo's 1 to 10 scale: not for me, I like this, I love this. */
enum class Thumb(val label: String, val score: Int) { Down("Not for me", 2), Up("I like this", 7), Love("Love this!", 10) }

fun thumbOf(rating: Int?): Thumb? = when {
    rating == null -> null
    rating <= 4 -> Thumb.Down
    rating <= 8 -> Thumb.Up
    else -> Thumb.Love
}

@Composable
fun DetailsScreen(id: String) {
    val graph = LocalGraph.current
    val loader = rememberLoader(id to graph.demo) {
        val item = graph.catalog.item(id)
        // A series plays its next-up episode: fetch it for the button label and resume point.
        val next = item.playContentId?.takeIf { item.isSeries }?.let { runCatching { graph.catalog.item(it) }.getOrNull() }
        item to next
    }
    when (val l = loader.load) {
        Load.Loading -> Centered { Spinner() }
        is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
        is Load.Ready -> Details(l.value.first, l.value.second) { loader.set(it to l.value.second) }
    }
}

@Composable
private fun Details(item: Item, next: Item?, update: (Item) -> Unit) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var section by rememberSaveable { mutableStateOf<Section?>(null) }
    var rating by remember(item.id) { mutableStateOf(item.userRating) }
    var inList by remember(item.id) { mutableStateOf(item.userState?.inWatchlist == true) }
    var watched by remember(item.id) { mutableStateOf(item.played) }
    var rateOpen by remember { mutableStateOf(false) }
    val playFocus = remember { FocusRequester() }

    BackHandler(enabled = section != null || rateOpen) { if (rateOpen) rateOpen = false else section = null }

    val target = next ?: item
    val resumable = target.progress != null
    val playLabel = when {
        item.isSeries && next != null -> (if (resumable) "Resume " else "Play ") + (next.episodeLabel ?: "")
        resumable -> "Resume"
        else -> "Play"
    }.trim()

    Box(Modifier.fillMaxSize().background(G.ground)) {
        Backdrop(item.backdropUrl, widthFraction = 0.86f, heightFraction = 1f)
        if (section == null) {
            Column(Modifier.fillMaxHeight().padding(start = G.safeX, top = G.safeTop + 40.dp, bottom = G.safeBottom).width(520.dp)) {
                TitleArt(item, maxWidth = 360.dp, height = 110.dp)
                Gap(h = 14.dp)
                MetaLine(item)
                item.genres.takeIf { it.isNotEmpty() }?.let { Gap(h = 6.dp); T(it.take(3).joinToString(" · "), Type.caption) }
                Gap(h = 12.dp)
                if (item.isSeries && next != null) {
                    T("${next.episodeLabel ?: ""}  ${next.title}".trim(), Type.label)
                    Gap(h = 4.dp)
                    T(next.overview ?: item.overview.orEmpty(), Type.body, maxLines = 3)
                } else T(item.overview ?: item.tagline.orEmpty(), Type.body, maxLines = 4)
                remainingText(target)?.let { left ->
                    Gap(h = 10.dp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ProgressLine(target.progress ?: 0f, Modifier.size(140.dp, 3.dp)); Gap(w = 10.dp); T(left, Type.caption, color = G.inkDim)
                    }
                }
                val people = item.cast.take(3).joinToString(", ") { it.name }
                if (people.isNotEmpty()) { Gap(h = 10.dp); T("Starring: $people", Type.caption, maxLines = 1) }
                Gap(h = 22.dp)
                if (!rateOpen) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton(playLabel, Icons.play, onClick = { nav.go(Route.Player(PlayRequest(target.id))) }, focusRequester = playFocus)
                    if (resumable) PillButton(null, Icons.restart, onClick = { nav.go(Route.Player(PlayRequest(target.id, startAt = 0.0))) })
                    PillButton(null, if (inList) Icons.check else Icons.plus, active = inList, onClick = {
                        val on = !inList; inList = on
                        scope.launch { runCatching { graph.catalog.setWatchlist(item.id, on) }.onFailure { inList = !on } }
                    })
                    val t = thumbOf(rating)
                    PillButton(null, when (t) { Thumb.Down -> Icons.thumbDown; Thumb.Love -> Icons.thumbsTwo; else -> Icons.thumbUp }, active = t != null, onClick = { rateOpen = true })
                    PillButton(if (watched) "Watched" else "Mark watched", if (watched) Icons.check else null, active = watched, onClick = {
                        val on = !watched; watched = on
                        scope.launch { runCatching { graph.catalog.setWatched(item.id, on) }.onFailure { watched = !on } }
                    })
                } else RateRow(thumbOf(rating)) { chosen ->
                    rateOpen = false
                    val before = rating
                    val score = if (chosen == thumbOf(before)) null else chosen.score // choosing the same thumb clears it
                    rating = score
                    scope.launch { runCatching { graph.catalog.setRating(item.id, score) }.onFailure { rating = before } }
                }
                Gap(h = 4.dp)
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val tabs = buildList {
                        if (item.isSeries) add(Section.Episodes)
                        add(Section.More)
                        if (item.extras.isNotEmpty()) add(Section.Extras)
                        add(Section.About)
                    }
                    tabs.forEach { s -> SectionTab(s.label) { section = s } }
                }
            }
            LaunchedEffect(rateOpen) { if (!rateOpen) playFocus.focusSoon() }
        } else {
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to G.ground, 0.7f to G.ground.copy(alpha = 0.92f), 1f to G.ground.copy(alpha = 0.75f))))
            Column(Modifier.fillMaxSize().padding(top = G.safeTop + 6.dp)) {
                Row(Modifier.padding(start = G.safeX, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    TitleArt(item, maxWidth = 150.dp, height = 40.dp)
                    Gap(w = 16.dp)
                    T(section!!.label, Type.title, color = G.inkDim)
                }
                when (section!!) {
                    Section.Episodes -> EpisodesPanel(item, next)
                    Section.More -> MorePanel(item)
                    Section.Extras -> ExtrasPanel(item)
                    Section.About -> AboutPanel(item)
                }
            }
        }
    }
}

@Composable
private fun SectionTab(label: String, onClick: () -> Unit) {
    Focusable(onClick, shape = RoundedCornerShape(16.dp), scale = 1.04f, ring = false) { f ->
        Box(Modifier.background(if (f) G.focus else Color(0x1FF3EFE9)).padding(horizontal = 14.dp, vertical = 7.dp)) {
            T(label, Type.meta, color = if (f) Color.Black else G.ink)
        }
    }
}

@Composable
private fun RateRow(current: Thumb?, onPick: (Thumb) -> Unit) {
    val fr = remember { FocusRequester() }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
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
private fun EpisodesPanel(series: Item, next: Item?) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val density = LocalDensity.current
    val seasons = rememberLoader(series.id) { graph.catalog.seasons(series.id).sortedBy { if (it.isSpecials) 9999 else it.number } }
    var season by rememberSaveable { mutableStateOf(next?.seasonNumber ?: series.playSeasonNumber) }
    val seasonList = (seasons.load as? Load.Ready)?.value
    LaunchedEffect(seasonList) { if (season == null || seasonList?.none { it.number == season } == true) season = seasonList?.firstOrNull { !it.isSpecials }?.number ?: seasonList?.firstOrNull()?.number }
    val episodes = rememberLoader(series.id to season) { season?.let { graph.catalog.episodes(series.id, it) } ?: emptyList() }
    val seasonFocus = remember { FocusRequester() }
    val epFocus = remember { FocusRequester() }

    Row(Modifier.fillMaxSize()) {
        Column(Modifier.width(180.dp).padding(start = G.safeX - 8.dp, top = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            when (val l = seasons.load) {
                Load.Loading -> Spinner(24.dp)
                is Load.Failed -> T("Couldn't load seasons.", Type.meta)
                is Load.Ready -> l.value.forEach { s -> SeasonRow(s, s.number == season, if (s.number == season) seasonFocus else null) { season = s.number } }
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight()) {
            when (val l = episodes.load) {
                Load.Loading -> Box(Modifier.padding(24.dp)) { Spinner(28.dp) }
                is Load.Failed -> ErrorPanel(l.error, episodes::retry, Modifier.padding(24.dp))
                is Load.Ready -> {
                    val list = l.value
                    val state = rememberLazyListState(initialFirstVisibleItemIndex = list.indexOfFirst { it.id == next?.id }.coerceAtLeast(0))
                    val pivot = remember(density) { PivotSpec(with(density) { 80.dp.toPx() }) }
                    CompositionLocalProvider(LocalBringIntoViewSpec provides pivot) {
                        LazyColumn(state = state, contentPadding = PaddingValues(start = 12.dp, end = G.safeX, top = 6.dp, bottom = 160.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(list, key = { _, e -> e.id }) { _, e ->
                                EpisodeRow(e, Modifier.then(if (e.id == next?.id || next == null && e == list.first()) Modifier.focusRequester(epFocus) else Modifier)) {
                                    nav.go(Route.Player(PlayRequest(e.id)))
                                }
                            }
                        }
                    }
                    LaunchedEffect(list) { epFocus.focusSoon() }
                }
            }
        }
    }
    LaunchedEffect(Unit) { seasonFocus.focusSoon() }
}

@Composable
private fun SeasonRow(s: Season, selected: Boolean, fr: FocusRequester?, onClick: () -> Unit) {
    Focusable(onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(6.dp), scale = 1f, ring = false, focusRequester = fr) { f ->
        Row(Modifier.fillMaxWidth().background(if (f) G.focus else Color.Transparent).padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            T(s.title.ifBlank { if (s.isSpecials) "Specials" else "Season ${s.number}" }, Type.label,
                color = when { f -> Color.Black; selected -> G.ink; else -> G.muted }, maxLines = 1, modifier = Modifier.weight(1f))
            if (s.episodeCount > 0) T("${s.episodeCount}", Type.caption, color = if (f) Color(0xFF55504A) else G.muted)
        }
    }
}

@Composable
private fun EpisodeRow(e: Item, modifier: Modifier, onClick: () -> Unit) {
    Focusable(onClick, modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp), scale = 1.02f) { f ->
        Row(Modifier.fillMaxWidth().background(if (f) Color(0x26F3EFE9) else Color.Transparent).padding(8.dp)) {
            Box(Modifier.size(176.dp, 99.dp)) {
                Art(e.stillUrl ?: e.backdropUrl, Modifier.fillMaxSize())
                if (f) Box(Modifier.align(Alignment.Center).size(36.dp).background(Color(0x99000000), RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
                    Icon(Icons.play, 18.dp, Color.White)
                }
                e.progress?.let { ProgressLine(it, Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(6.dp)) }
                if (e.played) Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(18.dp).background(G.accent, RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
                    Icon(Icons.check, 10.dp, Color.White)
                }
            }
            Gap(w = 16.dp)
            Column(Modifier.weight(1f).padding(top = 2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T("${e.episodeNumber ?: ""}. ${e.title}".removePrefix(". "), Type.label, maxLines = 1, modifier = Modifier.weight(1f))
                    T(runtimeText(e.totalSeconds), Type.caption)
                }
                Gap(h = 6.dp)
                T(e.overview.orEmpty(), Type.meta, maxLines = 3)
            }
        }
    }
}

// ---------------------------------------------------------------- More, extras, about

@Composable
private fun MorePanel(item: Item) {
    val graph = LocalGraph.current
    val l = rememberLoader(item.id) { graph.catalog.moreLikeThis(item.id) }
    val first = remember { FocusRequester() }
    when (val s = l.load) {
        Load.Loading -> Box(Modifier.padding(start = G.safeX)) { Spinner(28.dp) }
        is Load.Failed -> ErrorPanel(s.error, l::retry, Modifier.padding(start = G.safeX))
        is Load.Ready -> if (s.value.isEmpty()) T("No similar titles on your server yet.", Type.body, Modifier.padding(start = G.safeX))
        else {
            CardGrid(null, s.value, onTop = {}, topPad = 4.dp, firstFocus = first)
            LaunchedEffect(Unit) { first.focusSoon() }
        }
    }
}

@Composable
private fun ExtrasPanel(item: Item) {
    val nav = LocalNav.current
    val first = remember { FocusRequester() }
    Row(Modifier.padding(start = G.safeX, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(G.cardGap + 6.dp)) {
        item.extras.take(5).forEachIndexed { i, x ->
            Column(Modifier.width(G.cardW)) {
                Focusable({ nav.go(Route.Player(PlayRequest(x.contentId))) }, Modifier.size(G.cardW, G.cardH), focusRequester = if (i == 0) first else null) {
                    Art(x.stillUrl ?: item.backdropUrl, Modifier.fillMaxSize())
                }
                Gap(h = 6.dp)
                T(x.title ?: x.kind.replaceFirstChar { it.uppercase() }, Type.meta, maxLines = 2)
            }
        }
    }
    LaunchedEffect(Unit) { first.focusSoon() }
}

@Composable
private fun AboutPanel(item: Item) {
    val fr = remember { FocusRequester() }
    val v = item.versions.firstOrNull()
    // One focusable column so Back and the remote behave, with the facts set out in two columns.
    Focusable({}, Modifier.padding(start = G.safeX, end = G.safeX).fillMaxWidth(), scale = 1f, ring = false, focusRequester = fr) {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Column(Modifier.weight(1f).padding(end = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Fact("About", item.overview ?: "")
                Fact("Cast", item.cast.take(10).joinToString(", ") { if (it.character.isNotBlank()) "${it.name} (${it.character})" else it.name })
                Fact("Directed by", item.crew.filter { it.job.equals("Director", true) }.joinToString(", ") { it.name })
                Fact("Written by", item.crew.filter { it.job.contains("Writ", true) || it.job.contains("Screenplay", true) }.joinToString(", ") { it.name })
            }
            Column(Modifier.width(300.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Fact("Genres", item.genres.joinToString(", "))
                Fact(if (item.isSeries) "Network" else "Studio", (item.networks + item.studios).distinct().take(3).joinToString(", "))
                Fact("Ratings", listOfNotNull(item.ratingTmdb?.let { "TMDB %.1f".format(it) }, item.ratingImdb?.let { "IMDb %.1f".format(it) }).joinToString("   "))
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
        Gap(h = 3.dp)
        T(value, Type.meta, color = G.ink, maxLines = 6)
    }
}
