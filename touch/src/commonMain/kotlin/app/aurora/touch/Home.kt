package app.aurora.touch

import androidx.compose.ui.geometry.Offset
import app.aurora.touch.design.marks
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.layout.width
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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.aurora.silo.look.Scene
import app.aurora.touch.design.HeroArt
import app.aurora.touch.design.Lifted
import app.aurora.touch.design.LocalRail
import app.aurora.touch.design.Melt
import app.aurora.touch.design.lifts
import app.aurora.touch.design.rememberLift
import app.aurora.touch.design.underRail
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.BoxScope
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
    ToTop { list.animateScrollToItem(0) }
    // The light sways a little while the page rests, and holds its breath under a finger.
    SkyBox(follow = true, breathes = remember(list) { { !list.isScrollInProgress } }) {
        when (val s = load.state) {
            Load.Waiting -> Waiting(bones = app.aurora.touch.design.Bones.Home)
            is Load.Failed -> Problem(s.message, onRetry = load::retry)
            is Load.Done -> {
                val sections = remember(s.value, forYou) { withoutForeign(withServerRows(tidyHome(s.value), forYou)).filter { it.items.isNotEmpty() } }
                if (sections.isEmpty()) { EmptyNote("Nothing here yet", "Add films and series to Silo and they will show up here."); return@SkyBox }
                // What was taken out of the rows leaves the big picture too, and comes back to it with Undo.
                val carried = remember(sections, Changed.mark) { resumeLead(sections.map { it.copy(items = Changed.left(it.items, it.isResumeRow || it.isNextUpRow)) }) }
                val featured = remember(sections, Changed.mark) { sections.map { it.copy(items = Changed.left(it.items, it.isResumeRow || it.isNextUpRow || it.id == CW_FILMS || it.id == CW_SERIES)) }.filter { it.items.isNotEmpty() }.let { resumeLead(it) ?: featuredOf(it) } }
                // The title on the big picture is not its first card as well: the row begins with the next one.
                val (begun, rest) = remember(sections, carried) { onceEach(sections, carried).partition { it.isResumeRow || it.isNextUpRow } }
                val topTen = remember(sections) { topTenOf(sections) }
                val shelf = remember(sections) { shelfRow(sections) }
                val card = cardWidthDp(width).dp
                CompositionLocalProvider(LocalTopTen provides topTen) {
                    LazyColumn(Modifier.fillMaxSize(), state = list) {
                        if (featured != null) item(key = "billboard") { Box {
                            val still = app.aurora.touch.design.LocalStill.current
                            // The next picture comes in from the right a little way as the last one goes, on the spring pages move by.
                            AnimatedContent(featured, transitionSpec = { if (still) fadeIn(tween(120)) togetherWith fadeOut(tween(60)) else (fadeIn(tween(260)) + slideInHorizontally(app.aurora.touch.design.Motion.page(still)) { it / 14 }) togetherWith (fadeOut(tween(200)) + slideOutHorizontally(app.aurora.touch.design.Motion.page(still)) { -it / 14 }) }, contentKey = { it.id }, label = "billboard") { Billboard(it, width) }
                            // Beside a rail there is no need: it holds the profile and the downloads.
                            if (!isWide(width) && LocalRail.current == 0) TopDoors(Modifier)
                        } }
                        else item(key = "top") { Spacer(Modifier.windowInsetsPadding(WindowInsets.statusBars).height(12.dp)) }
                        // What was begun stands right under the picture; the way to everything comes after it.
                        // On a wide page two rows, one of them short, become one: every title begun, the last watched first.
                        if (isWide(width) && begun.size == 2 && begun.any { it.items.size <= 2 }) item(key = "begun") {
                            SectionRow(remember(begun) { oneRow(begun) }, false, card)
                        } else items(begun, key = { it.id }) { sec -> SectionRow(sec, false, card) }
                        item(key = "pills") {
                            app.aurora.touch.design.ChipRow(Modifier.padding(top = 24.dp)) {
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
internal fun SectionRow(sec: HomeSection, shelf: Boolean, card: Dp, half: Dp? = null) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val resume = sec.isResumeRow || sec.isNextUpRow || sec.id == CW_FILMS || sec.id == CW_SERIES || sec.id == CW_ALL
    val kind = when {
        isTopTen(sec) -> RowKind.TopTen
        shelf -> RowKind.Posters
        else -> RowKind.Wide
    }
    CompositionLocalProvider(LocalResumeRow provides resume) { ShelfRow(
        sec.title, if (kind == RowKind.TopTen) sec.items.take(10) else sec.items, env.catalog, wide = kind == RowKind.Wide, cardWidth = card, kind = kind, half = half,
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
 * first row shows without a scroll. The whole picture opens the title's page, and grows into it; a hold
 * opens its menu. On a tablet the words sit over the art's faded left side, as on the TV. The picture
 * is moved so that its subject stands clear of the words, and melts into the look's own ground: into
 * paper in a bright look, where the name then stands under it in ink. [head] is the room a page's own
 * name and tabs take over it. On paper they stand above it instead ([HeadOver]) and the picture is a plate
 * of its own, whole and at full strength, with the words on clean paper beside or under it.
 */
@Composable
fun Billboard(item: Item, width: Int, head: Dp = 0.dp, under: Boolean = false) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val wide = isWide(width)
    val art = env.catalog.imageUrl(if (item.isEpisode) item.seriesBackdropUrl ?: item.backdropUrl else item.backdropUrl ?: item.posterUrl)
    val name = item.seriesTitle?.takeIf { item.isEpisode } ?: item.title
    val play = { if (env.demo) nav.open(Page.Title(item.detailTarget, item.title)) else env.play(item, PlayRequest(item.playTarget)) }
    val info = { nav.open(Page.Title(item.detailTarget, item.title)) }
    val word = if (Changed.progress(item) != null) "Resume" else "Play"
    val lift = rememberLift(item)
    val take: (Seen) -> Unit = { s -> s.mood?.let(Aura::take) }
    val light = G.light
    val roof = G.ground
    if (wide) {
        val inList = Listed.of(item.detailTarget, item.userState?.inWatchlist)
        // A phone on its side is wide and low: the picture stops short of the foot, so the next row shows.
        val seen = windowHigh()
        val low = seen < 480
        // Home's holds its name, one line and the buttons, and the first row stands whole under it. A page with its own name over the picture needs more.
        val tall = if (!low) 0 else if (head > 0.dp) maxOf(seen - 88, head.value.toInt() + 230, 300) else (seen - (ROW_LOW * androidx.compose.ui.platform.LocalDensity.current.fontScale).toInt()).coerceIn(188, 300)
        val rail = LocalRail.current
        Box(Modifier.fillMaxWidth().wideHero(if (low) tall.dp else 380.dp, if (low) tall.dp else (seen * 0.62f).dp.coerceIn(380.dp, 640.dp).coerceAtLeast(head + 344.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale))) {
            if (light) {
                val plate = RoundedCornerShape(G.rCard)
                Lifted(lift, Modifier.align(Alignment.BottomEnd).padding(end = G.gutter, top = if (under) 4.dp else app.aurora.touch.design.topRoom() + 16.dp).fillMaxHeight().fillMaxWidth(0.59f), plate) {
                    HeroArt(art, name, Modifier.fillMaxSize().filmPicture(item.id, art), Rect(0.3f, 0.25f, 0.7f, 0.7f), Melt(), onSeen = take)
                }
            } else {
                // The art fades out to its left and below, so the sky behind runs on under it with no edge.
                Lifted(lift, Modifier.underRail(rail).fillMaxSize(), RectangleShape) {
                    // Classic melts nothing: its picture is a wide frame with four sharp edges, and only the words have a shade.
                    if (G.bare) {
                        HeroArt(art, name, Modifier.fillMaxSize().filmPicture(item.id, art), tabletFree(460), Melt(), onSeen = take)
                        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.88f), 0.34f to Color.Black.copy(alpha = 0.62f), 0.62f to Color.Transparent)))
                    }
                    // Neon's picture runs right down to its line: the sun has just gone under it.
                    else HeroArt(art, name, Modifier.fillMaxSize().filmPicture(item.id, art), tabletFree(460), Melt(left = 0.42f, foot = if (G.neon) 1f else 0.5f), grey = G.mono, words = wordsTo(460), onSeen = take)
                }
                NeonHorizon(Modifier.underRail(rail).align(Alignment.BottomCenter))
                if (head > 0.dp) HeadShade(roof)
            }
            WideWords(item, word, inList, play, info, Modifier.lifts(lift).align(Alignment.BottomStart).padding(start = G.gutter, bottom = 12.dp), brief = low, narrow = light)
        }
        return
    }
    val high = screenHigh()
    val hold = { CardMenu.open(item, resume = item.progress != null) }
    if (G.bare) {
        // Classic on a phone: a wide frame from edge to edge with sharp sides on black, the name under it at the left, large.
        Column(Modifier.fillMaxWidth()) {
            Column(Modifier.lifts(lift).fillMaxWidth().tap("More info", hold, onTap = info).padding(top = if (under) 4.dp else app.aurora.touch.design.topRoom() + 56.dp)) {
                Lifted(lift, Modifier.fillMaxWidth().aspectRatio(16f / 9f).heightIn(max = (high * 0.4f).dp), RectangleShape) {
                    HeroArt(art, name, Modifier.fillMaxSize().filmPicture(item.id, art), Rect(0.3f, 0.25f, 0.7f, 0.7f), Melt(), onSeen = take)
                }
                Column(Modifier.padding(start = G.gutter, end = G.gutter, top = 24.dp)) {
                    TitleArt(item, env.catalog::imageUrl, height = 72.dp, maxWidth = 300.dp)
                    Gap(h = 12.dp)
                    BillboardLine(item, center = false)
                }
            }
            Gap(h = 16.dp)
            PlayPill(word, Modifier.padding(horizontal = G.gutter).fillMaxWidth(), onClick = play)
            Gap(h = 12.dp)
        }
        return
    }
    // The button and the line keep their size at any text size; the picture takes what is left of two thirds.
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.lifts(lift).fillMaxWidth().heightIn(min = minOf((high * if (G.bare) 0.68f else 0.6f).dp, firstRow()).coerceAtLeast(340.dp)).tap("More info", hold, onTap = info), contentAlignment = Alignment.BottomCenter) {
            // The picture ends where the name stands: the subject is whole above it, and the name lies on its melted foot.
            if (light) Lifted(lift, Modifier.matchParentSize().padding(start = G.gutter, end = G.gutter, top = if (under) 0.dp else app.aurora.touch.design.topRoom() + 60.dp, bottom = 132.dp), RoundedCornerShape(G.rCard)) {
                HeroArt(art, name, Modifier.fillMaxSize().filmPicture(item.id, art), Rect(0.3f, 0.25f, 0.7f, 0.7f), Melt(), onSeen = take)
            } else Lifted(lift, Modifier.matchParentSize().padding(bottom = if (G.neon) NEON_LINE else 64.dp), RectangleShape) {
                HeroArt(art, name, Modifier.fillMaxSize().filmPicture(item.id, art), if (head > 0.dp) Rect(0.3f, 0.34f, 0.7f, 0.6f) else PHONE_FREE, Melt(foot = if (G.neon) 1f else 0.62f), grey = G.mono, onSeen = take)
            }
            if (!light) NeonHorizon(Modifier.align(Alignment.BottomCenter).padding(bottom = NEON_LINE))
            // A shade under the status bar, so the clock and the buttons read on any picture. Under a page's name and its tabs it reaches as far as they do and 24 dp on.
            if (!light) { if (head > 0.dp) HeadShade(roof) else Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color(0xA6060A12), 0.24f to Color.Transparent))) }
            Column(Modifier.padding(top = 200.dp, start = G.gutter, end = G.gutter).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                TitleArt(item, env.catalog::imageUrl, height = 84.dp, maxWidth = 300.dp, center = true)
                Gap(h = 12.dp)
                BillboardLine(item, center = true)
            }
        }
        Gap(h = 16.dp)
        PlayPill(word, Modifier.padding(horizontal = G.gutter).fillMaxWidth(), onClick = play)
        Gap(h = 12.dp)
    }
}

/**
 * The head of a page that opens on a picture, and the picture. Over a dark look's picture the page's name and its parts
 * lie on the art. On paper they stand above it, dark on clean paper, whatever the film.
 */
@Composable
internal fun HeadOver(featured: Item?, width: Int, head: Dp, header: @Composable () -> Unit) {
    if (G.light || G.bare && !isWide(width)) Column { header(); if (featured != null) { Gap(h = 4.dp); Billboard(featured, width, under = true) } }
    else Box { if (featured != null) Billboard(featured, width, head = head) else Spacer(Modifier.height(head + 4.dp)); header() }
}

/** How high above the foot of a phone's big picture Neon draws its horizon: right above the film's name. */
private val NEON_LINE = 148.dp

/** The height a phone's big picture may take so that the first row under it, with the lines below its cards, ends clear of the bar. */
@Composable
private fun firstRow(): Dp {
    val text = androidx.compose.ui.platform.LocalDensity.current.fontScale
    // Its gap, its heading and its caption, the card between them, the pill with its air, and 12 dp over the shade above the bar.
    val row = 34.dp + 46.dp * text + cardWidthDp(windowWide()).dp * G.grown * (1.86f * 0.5625f)
    return windowHigh().dp - foot(12) - row - 90.dp
}

/**
 * The shade a page's name and its tabs stand on over a picture. It follows the words: deepest in the corner they start in, thinner
 * to the right and over a long way down, so no level line is seen across the picture.
 */
@Composable
private fun BoxScope.HeadShade(ground: Color) {
    val rail = LocalRail.current; val wide = isWide(windowWide())
    Box(Modifier.align(Alignment.TopStart).fillMaxWidth().underRail(rail).height((app.aurora.touch.design.topRoom() + 136.dp) * 2).drawWithCache {
        // Its steps lie on a soft curve: a straight run shows where it ends.
        fun soft(top: Float) = Array(9) { i -> val k = i / 8f; k to ground.copy(alpha = top * (1f - k * k * (3f - 2f * k))) }
        val down = Brush.verticalGradient(*soft(if (wide) 0.34f else 0.62f))
        val corner = Brush.radialGradient(*soft(0.62f), center = Offset(rail * density, 0f), radius = maxOf(size.height * 1.1f, 460f * density))
        onDrawBehind { drawRect(down); if (wide) drawRect(corner) }
    })
}

/**
 * Neon's own horizon: one thin line of light, pink to cyan, where a big picture ends, with violet haze standing on it and its
 * glow on the ground below. The sun itself stands only on pages without a picture. Nothing in any other look.
 */
@Composable
internal fun NeonHorizon(modifier: Modifier) {
    if (G.scene != Scene.Horizon) return
    val pink = G.accent; val violet = Color(0xFF6A2BD9); val cyan = Color(G.spec.accentTo)
    // It takes no height below the picture's end: what glows on the ground lies over the page.
    Box(modifier.fillMaxWidth().layout { m, c -> val p = m.measure(c.copy(minHeight = 0)); layout(p.width, HAZE.roundToPx()) { p.place(0, 0) } }.height(HAZE + 26.dp).drawBehind {
        val up = HAZE.toPx(); val t = 2.dp.toPx()
        drawRect(Brush.verticalGradient(0f to violet.copy(alpha = 0f), 0.7f to violet.copy(alpha = 0.46f), 1f to violet.copy(alpha = 0.82f), startY = 0f, endY = up), androidx.compose.ui.geometry.Offset.Zero, androidx.compose.ui.geometry.Size(size.width, up))
        drawRect(Brush.verticalGradient(0f to pink.copy(alpha = 0.24f), 1f to pink.copy(alpha = 0f), startY = up, endY = size.height), androidx.compose.ui.geometry.Offset(0f, up), androidx.compose.ui.geometry.Size(size.width, size.height - up))
        drawRect(Brush.horizontalGradient(0f to pink, 0.45f to lerp(pink, violet, 0.4f), 1f to cyan), androidx.compose.ui.geometry.Offset(0f, up - t / 2), androidx.compose.ui.geometry.Size(size.width, t))
    })
}

/** How high the violet haze stands on Neon's horizon. */
private val HAZE = 120.dp

/** The part of a full-width picture no word covers, in shares of it: on a phone its upper half, on a tablet its right side. */
internal val PHONE_FREE = Rect(0.3f, 0.2f, 0.7f, 0.5f)
private val TABLET_FREE = Rect(0.62f, 0.24f, 0.9f, 0.62f)

/** The same beside a column of words [words] dp wide, for a low or narrow window where that column takes more of the width. */
@Composable
internal fun tabletFree(words: Int): Rect {
    val left = ((LocalRail.current + G.gutter.value + words) / windowWide().coerceAtLeast(1) + 0.05f).coerceIn(TABLET_FREE.left, 0.88f)
    return Rect(left, TABLET_FREE.top, maxOf(TABLET_FREE.right, left + 0.04f), TABLET_FREE.bottom)
}

/** How far the column of words at the left of a wide picture reaches, for the picture to keep clear of. */
@Composable
internal fun wordsTo(words: Int, top: Float = 0.34f): app.aurora.touch.design.Words = app.aurora.touch.design.Words(((LocalRail.current + G.gutter.value + words) / windowWide().coerceAtLeast(1)).coerceAtMost(0.62f), top)

/** The billboard's words on a tablet: the name, one line, the story and three buttons. */
@Composable
private fun WideWords(item: Item, word: String, inList: Boolean, play: () -> Unit, info: () -> Unit, modifier: Modifier, brief: Boolean = false, narrow: Boolean = false) {
    val env = LocalEnv.current
    // Beside a plate the words keep to the paper left of it.
    // Larger words take more of the page, so the three buttons keep to one line as long as the window has room for them.
    val grown = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
    val room = if (narrow) ((windowWide() - LocalRail.current) * 0.41f - 40f).dp.coerceAtMost(460.dp) else (460f * grown).coerceAtMost(windowWide() - LocalRail.current - 32f).dp
    Column(modifier.widthIn(max = room), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TitleArt(item, env.catalog::imageUrl, height = if (brief && windowHigh() < 480) 56.dp else if (narrow && !brief) 120.dp else 88.dp, maxWidth = if (narrow) room else 340.dp)
        BillboardLine(item, center = false)
        (item.overview ?: item.tagline)?.takeIf { it.isNotBlank() && !brief }?.let { T(shortOf(it, 120), Type.body, maxLines = 2) }
        Spacer(Modifier.height(4.dp))
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            PlayPill(word, Modifier.widthIn(min = WIDE_PLAY), onClick = play)
            PillButton("More info", Icons.info, onClick = info)
            PillButton("My List", if (inList) Icons.check else Icons.plus, active = inList, label = if (inList) "Remove from My List" else "Add to My List",
                onClick = { Doing.list(env, item.detailTarget, !inList) })
        }
    }
}

/** What the first row takes of a low window: its air, its name, its cards and the line under them. */
private const val ROW_LOW = 196

/** The least width of Play on a wide page: the same button in the same place on Home and on the film's own page. */
internal val WIDE_PLAY = 160.dp

/** The width and the height of the window in dp, as they are. */
@Composable
internal fun windowWide(): Int = with(androidx.compose.ui.platform.LocalDensity.current) { androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width.toDp().value.toInt() }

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
    else FactsLine(item, center = center, lead = why)
}

/** At the top of a phone's Home: one tap to what is on this device, and one to You. On a tablet the rail holds both. */
@Composable
private fun TopDoors(modifier: Modifier) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val going = rememberOffline()?.mine?.count { it.active } ?: 0
    Row(modifier.fillMaxWidth().padding(start = G.gutter, end = 12.dp, top = app.aurora.touch.design.topRoom() + 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.weight(1f))
        if (rememberOffline()?.shown == true) Box(Modifier.size(48.dp).tap(if (going > 0) "Downloads, $going on the way" else "Downloads", null) { nav.open(Page.Place(Tab.Downloads)) }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(40.dp).clip(G.pill).background(G.veil), contentAlignment = Alignment.Center) { Icon(Icons.download, null, Modifier.size(20.dp), tint = G.ink) }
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
