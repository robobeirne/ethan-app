package app.aurora.touch

import app.aurora.touch.design.Icons
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import app.aurora.touch.design.OnStage
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import app.aurora.touch.design.FactsLine
import app.aurora.touch.design.Gap
import app.aurora.touch.design.PlayPill
import app.aurora.touch.design.remainingText
import app.aurora.touch.design.tap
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
import androidx.compose.ui.layout.layout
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
            is Load.Failed -> Problem(s.message, onRetry = load::retry, more = if (rememberOffline()?.mine?.isNotEmpty() == true) "Watch your downloads" to { nav.open(Page.Place(Tab.Downloads)) } else null)
            is Load.Done -> {
                val sections = remember(s.value, forYou) { withoutForeign(withServerRows(tidyHome(s.value), forYou)).filter { it.items.isNotEmpty() } }
                if (sections.isEmpty()) { EmptyNote("Nothing here yet", "Add films and series to Silo and they will show up here."); return@SkyBox }
                val featured = remember(sections) { resumeLead(sections) ?: featuredOf(sections) }
                val topTen = remember(sections) { topTenOf(sections) }
                val shelf = remember(sections) { shelfRow(sections) }
                val card = cardWidthDp(width).dp
                CompositionLocalProvider(LocalTopTen provides topTen) {
                    LazyColumn(Modifier.fillMaxSize(), state = list) {
                        if (featured != null) item(key = "billboard") { Box { Billboard(featured, width); if (!isWide(width) && !G.spec.framed) TopDoors(Modifier) } }
                        else item(key = "top") { Spacer(Modifier.windowInsetsPadding(WindowInsets.statusBars).height(12.dp)) }
                        // What was begun stands right under the picture; the way to everything comes after it.
                        val (begun, rest) = sections.partition { it.isResumeRow || it.isNextUpRow }
                        items(begun, key = { it.id }) { sec -> SectionRow(sec, false, card) }
                        item(key = "pills") {
                            Row(Modifier.padding(top = 24.dp).fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PillButton("All films", Icons.grid, onClick = { nav.openLibrary(Tab.Films, app.aurora.silo.discover.LibraryTabs.ALL) })
                                PillButton("All series", Icons.grid, onClick = { nav.openLibrary(Tab.Series, app.aurora.silo.discover.LibraryTabs.ALL) })
                            }
                        }
                        items(rest, key = { it.id }) { sec -> SectionRow(sec, sec.id == shelf, card) }
                        item(key = "end") { Spacer(Modifier.height(foot(32))) }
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
    CompositionLocalProvider(LocalResumeRow provides resume) { ShelfRow(
        sec.title, if (kind == RowKind.TopTen) sec.items.take(10) else sec.items, env.catalog, wide = kind == RowKind.Wide, cardWidth = card, kind = kind,
        onSeeAll = if (sec.hasMore || sec.totalCount > sec.items.size) ({
            // A row that is the first page of a grid opens that grid; a server row opens the server's section.
            nav.open(app.aurora.touch.library.RowFilters.filter(sec.id)?.let { Page.Browse(it) } ?: Page.Row(sec.id, sec.title))
        }) else null,
    ) { item ->
        // A card in Continue Watching plays at once, as on the TV; every other card opens its page.
        if (resume && !env.demo) env.play(item, PlayRequest(item.playTarget)) else nav.open(Page.Title(item.detailTarget, item.title))
    } }
}

/**
 * The billboard. On a phone: the art over the top half, the name, one line and one button, so the
 * first row shows without a scroll. The whole picture opens the title's page; a hold opens its
 * menu. On a tablet the words sit over the art's faded left side, as on the TV. [head] is the room
 * a page's own name and tabs take over it: a framed picture hangs under them.
 */
@Composable
fun Billboard(item: Item, width: Int, head: Dp = 0.dp) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val wide = isWide(width)
    val art = if (item.isEpisode) item.seriesBackdropUrl ?: item.backdropUrl else item.backdropUrl ?: item.posterUrl
    val name = item.seriesTitle?.takeIf { item.isEpisode } ?: item.title
    val play = { if (env.demo) nav.open(Page.Title(item.detailTarget, item.title)) else env.play(item, PlayRequest(item.playTarget)) }
    val info = { nav.open(Page.Title(item.detailTarget, item.title)) }
    val word = if (item.progress != null) "Resume" else "Play"
    if (wide) {
        val inList = Listed.of(item.detailTarget, item.userState?.inWatchlist)
        val shape = RoundedCornerShape(G.rPanel)
        val edge = G.frame
        if (G.spec.framed) { OnStage { Column {
            Box(Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(start = G.gutter, end = G.gutter, top = 16.dp + head).fillMaxWidth().heightIn(min = 340.dp).aspectRatio(2.3f)
                .clip(shape).background(G.surface).then(if (edge != null) Modifier.border(2.dp, edge, shape) else Modifier)) {
                Art(env.catalog.imageUrl(art), name, Modifier.fillMaxSize(), alignment = Alignment.TopCenter, onMood = Aura::take)
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to G.artShade.copy(alpha = 0.94f), 0.3f to G.artShade.copy(alpha = 0.72f), 0.72f to Color.Transparent)))
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to G.artShade.copy(alpha = 0.6f))))
                WideWords(item, word, inList, play, info, Modifier.align(Alignment.BottomStart).padding(24.dp))
            }
            if (head > 0.dp) Gap(h = 12.dp)
        } }; return }
        // A phone on its side is wide and low: the picture stops short of the foot, so the next row shows.
        val seen = windowHigh()
        val low = seen < 480
        val tall = if (low) maxOf(seen - 88, head.value.toInt() + 230, 300) else 0
        Box(Modifier.fillMaxWidth().wideHero(if (low) tall.dp else 380.dp, if (low) tall.dp else 640.dp)) {
            // The art fades out to its left and below, so the sky behind runs on under it with no edge.
            Box(Modifier.align(Alignment.TopEnd).fillMaxWidth(0.72f).fillMaxSize()
                .fade(Brush.horizontalGradient(0f to Color.Transparent, 0.38f to Color.Black.copy(alpha = 0.6f), 0.7f to Color.Black))
                .fade(Brush.verticalGradient(0.5f to Color.Black, 1f to Color.Transparent))) {
                Art(env.catalog.imageUrl(art), name, Modifier.fillMaxSize().filmPicture(item.id, env.catalog.imageUrl(art)).ink(item), alignment = Alignment.TopCenter, placeholder = Color.Transparent, onMood = Aura::take)
                if (G.scene == app.aurora.silo.look.Scene.Blinds) app.aurora.touch.design.BlindShadow()
            }
            WideWords(item, word, inList, play, info, Modifier.align(Alignment.BottomStart).padding(start = G.gutter, bottom = 12.dp), brief = low)
        }
        return
    }
    val high = screenHigh()
    val framed = G.spec.framed
    val frame = RoundedCornerShape(G.rPanel)
    val line = G.frame
    // The button and the line keep their size at any text size; the picture takes what is left of two thirds.
    Column(Modifier.fillMaxWidth()) {
        if (framed) {
            // A look with walls of its own hangs the picture in a frame and shows its room around it.
            if (head == 0.dp) TopDoors(Modifier, name = env.brandName) else Spacer(Modifier.windowInsetsPadding(WindowInsets.statusBars).height(head))
            OnStage {
                Box(Modifier.padding(horizontal = G.gutter).fillMaxWidth().heightIn(min = (high * if (head == 0.dp) 0.44f else 0.36f).dp).origin().tap("More info", { CardMenu.open(item, resume = item.progress != null) }, info)
                    .clip(frame).background(G.surface).then(if (line != null) Modifier.border(2.dp, line, frame) else Modifier), contentAlignment = Alignment.BottomCenter) {
                    Art(env.catalog.imageUrl(art), name, Modifier.matchParentSize(), alignment = Alignment.TopCenter, onMood = Aura::take)
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to G.artShade.copy(alpha = 0.92f))))
                    Column(Modifier.padding(top = 140.dp, start = 16.dp, end = 16.dp, bottom = 16.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        TitleArt(item, env.catalog::imageUrl, height = 84.dp, maxWidth = 280.dp, center = true)
                        Gap(h = 12.dp)
                        BillboardLine(item, center = true)
                    }
                }
            }
        } else Box(Modifier.fillMaxWidth().heightIn(min = (high * 0.565f).dp).origin().tap("More info", { CardMenu.open(item, resume = item.progress != null) }, info), contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.matchParentSize().fade(Brush.verticalGradient(0.52f to Color.Black, 0.82f to Color.Black.copy(alpha = 0.3f), 1f to Color.Transparent))) {
                Art(env.catalog.imageUrl(art), name, Modifier.fillMaxSize().filmPicture(item.id, env.catalog.imageUrl(art)).ink(item), alignment = Alignment.TopCenter, placeholder = Color.Transparent, onMood = Aura::take)
                if (G.scene == app.aurora.silo.look.Scene.Blinds) app.aurora.touch.design.BlindShadow()
            }
            // A shade under the status bar, so the clock and the buttons read on a bright picture; the northern light runs through it.
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color(0xA6060A12), 0.3f to Color.Transparent)))
            Box(Modifier.matchParentSize()) { app.aurora.touch.design.LightOver() }
            Column(Modifier.padding(top = 140.dp, start = G.gutter, end = G.gutter).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                TitleArt(item, env.catalog::imageUrl, height = 92.dp, maxWidth = 300.dp, center = true)
                Gap(h = 12.dp)
                BillboardLine(item, center = true)
            }
        }
        Gap(h = 16.dp)
        PlayPill(word, Modifier.padding(horizontal = G.gutter).fillMaxWidth(), onClick = play)
        Gap(h = 12.dp)
    }
}

/** The billboard's words on a tablet: the name, one line, the story and three buttons. */
@Composable
private fun WideWords(item: Item, word: String, inList: Boolean, play: () -> Unit, info: () -> Unit, modifier: Modifier, brief: Boolean = false) {
    val env = LocalEnv.current
    Column(modifier.widthIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TitleArt(item, env.catalog::imageUrl, height = 88.dp, maxWidth = 340.dp)
        BillboardLine(item, center = false)
        (item.overview ?: item.tagline)?.takeIf { it.isNotBlank() && !brief }?.let { T(it, Type.body, maxLines = 2) }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PillButton(word, Icons.play, onClick = play, primary = true)
            PillButton("More info", Icons.info, onClick = info)
            PillButton("My List", if (inList) Icons.check else Icons.plus, active = inList, label = if (inList) "Remove from My List" else "Add to My List",
                onClick = { Doing.list(env, item.detailTarget, !inList) })
        }
    }
}

/** The height of the window in dp, as it is. */
@Composable
internal fun windowHigh(): Int = with(androidx.compose.ui.platform.LocalDensity.current) { androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height.toDp().value.toInt() }

/** The height pages are planned with: never so low that a name and a button would collide. */
@Composable
internal fun screenHigh(): Int = windowHigh().coerceIn(480, 1100)

/** A picture nearly half as high as it is wide, between two bounds. It never asks for more width than there is. */
private fun Modifier.wideHero(least: androidx.compose.ui.unit.Dp, most: androidx.compose.ui.unit.Dp) = layout { m, c ->
    val h = (c.maxWidth / 2.1f).toInt().coerceIn(least.roundToPx(), most.roundToPx())
    val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(c.maxWidth, h))
    layout(p.width, p.height) { p.place(0, 0) }
}

/** The one line under the billboard's name: what is left of a title begun, else why it is here, with its facts. */
@Composable
private fun BillboardLine(item: Item, center: Boolean) {
    val rank = LocalTopTen.current[item.detailTarget]
    val left = remainingText(item)
    if (left != null) {
        val ends = remainingEnds(item)?.removePrefix(left).orEmpty()
        val at = item.episodeLabel?.takeIf { item.isEpisode }?.let { "$it, " }.orEmpty()
        androidx.compose.foundation.text.BasicText(
            androidx.compose.ui.text.buildAnnotatedString {
                pushStyle(androidx.compose.ui.text.SpanStyle(color = G.ink, fontWeight = FontWeight.SemiBold)); append(at + left); pop(); append(ends)
            }, style = Type.fact, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
        return
    }
    val why = if (rank != null) "Number $rank today" else calloutOf(item)?.short
    if (item.isEpisode) T(listOfNotNull(why, item.episodeLabel, item.title).joinToString("  "), Type.fact, maxLines = 1)
    else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (why != null) T(why, Type.fact, color = G.ink, weight = FontWeight.SemiBold, maxLines = 1)
        FactsLine(item, center = center && why == null)
    }
}

/** At the top of Home: one tap to what is on this device, and one to You. With [name], the app's name stands at the left. */
@Composable
private fun TopDoors(modifier: Modifier, name: String? = null) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val going = rememberOffline()?.mine?.count { it.active } ?: 0
    Row(modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(start = G.gutter, end = 12.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (name != null) T(name, Type.page, Modifier.weight(1f), maxLines = 1) else Spacer(Modifier.weight(1f))
        if (rememberOffline()?.shown == true) Box(Modifier.size(48.dp).tap(if (going > 0) "Downloads, $going on the way" else "Downloads", null) { nav.open(Page.Place(Tab.Downloads)) }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(G.veil), contentAlignment = Alignment.Center) { Icon(Icons.download, null, Modifier.size(20.dp), tint = G.ink) }
            if (going > 0) Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(10.dp).clip(CircleShape).background(G.accent))
        }
        Box(Modifier.size(48.dp).tap("Profile, ${env.store.profile?.name.orEmpty()}", null) { nav.to(Tab.More) }, contentAlignment = Alignment.Center) {
            app.aurora.touch.design.Face(env.store.profile?.name, 40.dp)
        }
    }
}

/** Fades what this draws by [mask]'s alpha: black keeps it, transparent clears it, so what is behind shows through. */
fun Modifier.fade(mask: Brush): Modifier = this
    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
    .drawWithContent { drawContent(); drawRect(mask, blendMode = androidx.compose.ui.graphics.BlendMode.DstIn) }
