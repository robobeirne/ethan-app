package app.aurora.touch

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.touch.design.Aura
import app.aurora.touch.design.G
import app.aurora.touch.design.LocalTopTen
import app.aurora.touch.design.MetaLine
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.ProgressLine
import app.aurora.touch.design.RatingsStrip
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.T
import app.aurora.touch.design.TitleArt
import app.aurora.touch.design.TopTenMark
import app.aurora.touch.design.Type
import app.aurora.touch.design.calloutOf
import app.aurora.touch.design.moodLine
import app.aurora.touch.design.remainingEnds
import kotlinx.coroutines.launch

/** What My List holds as this session knows it: the answer to the last press wins over the page's data. */
object Listed {
    val now = mutableStateMapOf<String, Boolean>()
    fun of(id: String, server: Boolean?): Boolean = now[id] ?: (server == true)
}

/**
 * Home as the TV builds it: the title in progress on the billboard, Continue Watching split into
 * films and series, one Trending and one Recently Added row, Silo's For You rows, foreign titles
 * kept to their own section, a Top 10 row with numerals and a shelf of new posters.
 */
@Composable
fun HomeScreen(width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val plays by env.playbacks.collectAsState()
    val key = env.demo to env.store.profile?.id
    val load = rememberLoad(key, plays, memo = "home") { env.catalog.home() }
    val forYou by produceState(emptyList<app.aurora.silo.RecommendationRow>(), key, plays) {
        value = runCatching { env.catalog.forYouRows() }.getOrDefault(emptyList())
    }
    val list = rememberLazyListState()
    SkyBox(follow = true) {
        when (val s = load.state) {
            Load.Waiting -> Waiting()
            is Load.Failed -> Problem(s.message, onRetry = load::retry, more = if (rememberOffline()?.mine?.isNotEmpty() == true) "Watch your downloads" to { nav.tab = Tab.Downloads } else null)
            is Load.Done -> {
                val sections = remember(s.value, forYou) { withoutForeign(withServerRows(tidyHome(s.value), forYou)).filter { it.items.isNotEmpty() } }
                if (sections.isEmpty()) { Problem("Nothing here yet. Add films and series to Silo and they will show up here."); return@SkyBox }
                val featured = remember(sections) { resumeLead(sections) ?: featuredOf(sections) }
                val topTen = remember(sections) { topTenOf(sections) }
                val shelf = remember(sections) { shelfRow(sections) }
                val card = cardWidthDp(width).dp
                CompositionLocalProvider(LocalTopTen provides topTen) {
                    LazyColumn(Modifier.fillMaxSize(), state = list) {
                        if (featured != null) item(key = "billboard") { Billboard(featured, width) }
                        else item(key = "top") { Spacer(Modifier.windowInsetsPadding(WindowInsets.statusBars).height(12.dp)) }
                        item(key = "pills") {
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = G.gutter, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PillButton("All films", Icons.Filled.GridView, onClick = { nav.openLibrary(Tab.Films, app.aurora.silo.discover.LibraryTabs.ALL) })
                                PillButton("All series", Icons.Filled.GridView, onClick = { nav.openLibrary(Tab.Series, app.aurora.silo.discover.LibraryTabs.ALL) })
                            }
                        }
                        items(sections, key = { it.id }) { sec -> SectionRow(sec, sec.id == shelf, card) }
                        item(key = "end") { Spacer(Modifier.height(32.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SectionRow(sec: HomeSection, shelf: Boolean, card: Dp) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val resume = sec.isResumeRow || sec.isNextUpRow || sec.id == CW_FILMS || sec.id == CW_SERIES
    val kind = when {
        isTopTen(sec) -> RowKind.TopTen
        shelf -> RowKind.Posters
        else -> RowKind.Wide
    }
    ShelfRow(
        sec.title, if (kind == RowKind.TopTen) sec.items.take(10) else sec.items, env.catalog, wide = kind == RowKind.Wide, cardWidth = card, kind = kind,
        onSeeAll = if (sec.hasMore || sec.totalCount > sec.items.size) ({
            // A row that is the first page of a grid opens that grid; a server row opens the server's section.
            nav.open(app.aurora.touch.library.RowFilters.filter(sec.id)?.let { Page.Browse(it) } ?: Page.Row(sec.id, sec.title))
        }) else null,
        onHold = { nav.open(Page.Title(it.detailTarget, it.title)) },
    ) { item ->
        // A card in Continue Watching plays at once, as on the TV; every other card opens its page.
        if (resume && !env.demo) env.play(item, PlayRequest(item.playTarget)) else nav.open(Page.Title(item.detailTarget, item.title))
    }
}

/**
 * The billboard: the title's art, its logo, why it is here, the facts, two scores, the story and
 * the buttons. On a tablet the art stands top right and the words sit over its faded left side,
 * as on the TV; on a phone the art leads and the words follow under it.
 */
@Composable
fun Billboard(item: Item, width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val wide = isWide(width)
    val art = if (item.isEpisode) item.seriesBackdropUrl ?: item.backdropUrl else item.backdropUrl ?: item.posterUrl
    val name = item.seriesTitle?.takeIf { item.isEpisode } ?: item.title
    val play = { if (env.demo) nav.open(Page.Title(item.detailTarget, item.title)) else env.play(item, PlayRequest(item.playTarget)) }
    val info = { nav.open(Page.Title(item.detailTarget, item.title)) }
    val inList = Listed.of(item.detailTarget, item.userState?.inWatchlist)
    val buttons: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            PillButton(if (item.progress != null) "Resume" else "Play", Icons.Filled.PlayArrow, onClick = play, primary = true)
            PillButton("More info", Icons.Filled.Info, onClick = info)
            PillButton(null, if (inList) Icons.Filled.Check else Icons.Filled.Add, active = inList, label = if (inList) "Remove from My List" else "Add to My List", onClick = {
                scope.launch { runCatching { env.catalog.setWatchlist(item.detailTarget, !inList) }.onSuccess { Listed.now[item.detailTarget] = !inList } }
            })
        }
    }
    if (wide) {
        Box(Modifier.fillMaxWidth().heightIn(min = 380.dp).aspectRatio(2.1f)) {
            // The art fades out to its left and below, so the sky behind runs on under it with no edge.
            Box(Modifier.align(Alignment.TopEnd).fillMaxWidth(0.72f).fillMaxSize()
                .fade(Brush.horizontalGradient(0f to Color.Transparent, 0.38f to Color.Black.copy(alpha = 0.6f), 0.7f to Color.Black))
                .fade(Brush.verticalGradient(0.5f to Color.Black, 1f to Color.Transparent))) {
                Art(env.catalog.imageUrl(art), name, Modifier.fillMaxSize(), alignment = Alignment.TopCenter, placeholder = Color.Transparent, onMood = Aura::take)
            }
            Column(Modifier.align(Alignment.BottomStart).padding(start = G.gutter + 8.dp, bottom = 12.dp).widthIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BillboardWords(item, center = false)
                Spacer(Modifier.height(4.dp))
                buttons()
            }
        }
    } else {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(0.92f)) {
                Box(Modifier.fillMaxSize().fade(Brush.verticalGradient(0.55f to Color.Black, 1f to Color.Transparent))) {
                    Art(env.catalog.imageUrl(art), name, Modifier.fillMaxSize(), alignment = Alignment.TopCenter, placeholder = Color.Transparent, onMood = Aura::take)
                }
                // A shade under the status bar, so the clock reads on a bright picture.
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x66000000), 0.18f to Color.Transparent)))
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = G.gutter), horizontalAlignment = Alignment.CenterHorizontally) {
                    TitleArt(item, env.catalog::imageUrl, height = 84.dp, center = true)
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = G.gutter).offset(y = (-4).dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BillboardWords(item, center = true, logo = false)
                Spacer(Modifier.height(4.dp))
                buttons()
            }
        }
    }
}

@Composable
private fun BillboardWords(item: Item, center: Boolean, logo: Boolean = true) {
    val env = LocalEnv.current
    val rank = LocalTopTen.current[item.detailTarget]
    val callout = calloutOf(item)
    val h = if (center) Alignment.CenterHorizontally else Alignment.Start
    Column(horizontalAlignment = h, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (logo) TitleArt(item, env.catalog::imageUrl, height = 72.dp)
        when {
            item.progress != null -> T("CARRY ON", Type.label, color = G.accent, weight = FontWeight.Bold)
            rank != null -> Row(verticalAlignment = Alignment.CenterVertically) { TopTenMark(Modifier.offset(x = (-5).dp)); T("#$rank on your server today", Type.label) }
            callout != null -> T(callout.short, Type.label, color = G.accent, weight = FontWeight.Bold)
        }
        MetaLine(item, ends = true)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RatingsStrip(item, max = 2)
            val kind = moodLine(item, max = 2)
            if (kind.isNotEmpty()) T(kind, Type.caption, color = G.inkDim, maxLines = 1)
        }
        val text = item.overview ?: item.tagline
        if (!text.isNullOrBlank()) T(text, Type.body, maxLines = if (center) 3 else 2, align = if (center) androidx.compose.ui.text.style.TextAlign.Center else null)
        remainingEnds(item)?.let { left ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ProgressLine(item.progress ?: 0f, Modifier.size(110.dp, 3.dp)); T(left, Type.caption, color = G.inkDim)
            }
        }
    }
}

/** Fades what this draws by [mask]'s alpha: black keeps it, transparent clears it, so what is behind shows through. */
fun Modifier.fade(mask: Brush): Modifier = this
    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
    .drawWithContent { drawContent(); drawRect(mask, blendMode = androidx.compose.ui.graphics.BlendMode.DstIn) }
