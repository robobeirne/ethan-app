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
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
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
import androidx.compose.foundation.lazy.itemsIndexed
import app.aurora.touch.design.underHem
import app.aurora.touch.design.rise
import app.aurora.touch.design.left
import app.aurora.touch.design.LocalLetters
import app.aurora.touch.design.twin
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
    // A tablet's rail holds My List and the downloads. The short rail of a phone on its side has only You, so there they stand here too.
    val beside = LocalRail.current > 0
    val doors = if (beside) windowHigh() < LOW_RAIL else !isWide(width)
    // The light sways a little while the page rests, and holds its breath under a finger.
    SkyBox(follow = true, breathes = remember(list) { { !list.isScrollInProgress } }) {
        app.aurora.touch.design.Arrive(load.state, { it::class }) { s -> when (s) {
            Load.Waiting -> Waiting(bones = app.aurora.touch.design.Bones.Home)
            is Load.Failed -> Problem(s.message, onRetry = load::retry)
            is Load.Done -> {
                val sections = remember(s.value, forYou, Prefs.foreignApart) { withoutForeign(withServerRows(tidyHome(s.value), forYou), Prefs.foreignApart).filter { it.items.isNotEmpty() } }
                if (sections.isEmpty()) { EmptyNote("Nothing here yet", "Add films and series to Silo and they will show up here."); return@Arrive }
                // What was taken out of the rows leaves the big picture too, and comes back to it with Undo.
                val carried = remember(sections, Changed.mark) { resumeLead(sections.map { it.copy(items = Changed.left(it.items, it.isResumeRow || it.isNextUpRow)) }) }
                val featured = remember(sections, Changed.mark) { sections.map { it.copy(items = Changed.left(it.items, it.isResumeRow || it.isNextUpRow || it.id == CW_FILMS || it.id == CW_SERIES)) }.filter { it.items.isNotEmpty() }.let { resumeLead(it) ?: featuredOf(it) } }
                // The title on the big picture is not its first card as well: the row begins with the next one.
                val (begun, rest) = remember(sections, carried) { onceEach(sections, carried).partition { it.isResumeRow || it.isNextUpRow } }
                val rows = remember(begun, isWide(width)) { begunRows(begun, isWide(width)) }
                val topTen = remember(sections) { topTenOf(sections) }
                val shelf = remember(sections) { shelfRow(sections) }
                val card = cardWidthDp(width).dp
                CompositionLocalProvider(LocalTopTen provides topTen) {
                    LazyColumn(Modifier.fillMaxSize().underHem { list.left() }, state = list) {
                        if (featured != null) item(key = "billboard") { Box {
                            val still = app.aurora.touch.design.LocalStill.current
                            // The next picture comes in from the right a little way as the last one goes, on the spring pages move by.
                            AnimatedContent(featured, transitionSpec = { if (still) fadeIn(tween(120)) togetherWith fadeOut(tween(60)) else (fadeIn(tween(260)) + slideInHorizontally(app.aurora.touch.design.Motion.page(still)) { it / 14 }) togetherWith (fadeOut(tween(200)) + slideOutHorizontally(app.aurora.touch.design.Motion.page(still)) { -it / 14 }) }, contentKey = { it.id }, label = "billboard") { Billboard(it, width) }
                            if (doors) TopDoors(!beside)
                        } }
                        else if (doors) item(key = "top") { TopDoors(!beside) }
                        else item(key = "top") { Spacer(Modifier.windowInsetsPadding(WindowInsets.statusBars).height(12.dp)) }
                        // What was begun stands right under the picture; the way to everything comes after it.
                        items(rows, key = { it.id }) { sec -> Box(Modifier.rise(1)) { SectionRow(sec, false, card) } }
                        item(key = "pills") {
                            app.aurora.touch.design.ChipRow(Modifier.rise(2).padding(top = 24.dp)) {
                                PillButton("All films", Icons.grid, onClick = { nav.openLibrary(Tab.Films, app.aurora.silo.discover.LibraryTabs.ALL) })
                                PillButton("All series", Icons.grid, onClick = { nav.openLibrary(Tab.Series, app.aurora.silo.discover.LibraryTabs.ALL) })
                            }
                        }
                        itemsIndexed(rest, key = { _, it -> it.id }) { i, sec -> Box(Modifier.rise(3 + i)) { SectionRow(sec, sec.id == shelf, card) } }
                        item(key = "end") { Spacer(Modifier.height(foot(32))) }
                    }
                }
            }
        } }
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
    val plate = light && under
    if (wide) {
        val inList = Listed.of(item.detailTarget, item.userState?.inWatchlist)
        // A phone on its side is wide and low: the picture stops short of the foot, so the next row shows.
        val seen = windowHigh()
        val low = seen < 480
        // Home's holds its name, one line and the buttons, and the first row stands whole under it. A page with its own name over the picture needs more.
        val tall = if (!low) 0 else if (head > 0.dp) maxOf(seen - 88, head.value.toInt() + 230, 300) else (seen - lowRow().value.toInt()).coerceIn(LOW_HERO, 300)
        val rail = LocalRail.current
        if (G.bare) return CompositionLocalProvider(LocalLetters provides lift) { CinemaHero(item, art, name, lift, head, tall.takeIf { low }, take) { m, brief -> WideWords(item, word, inList, play, info, m, brief = brief) } }
        Box(Modifier.fillMaxWidth().wideHero(if (low) tall.dp else maxOf(380.dp, if (head > 0.dp) head + 304.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale else 0.dp), if (low) tall.dp else (seen * 0.62f).dp.coerceIn(380.dp, 640.dp).coerceAtLeast(head + 344.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale))) {
            // The art fades out to its left and below, so the sky behind runs on under it with no edge.
            // In a low window it fills the first screen, as the film's own page does there, and the first row lies on its fall-off.
            val deep = low && head == 0.dp && !plate
            if (!plate) app.aurora.touch.design.AuroraFall(Modifier.underRail(rail).fillMaxSize().wrapContentHeight(Alignment.Bottom, unbounded = true).requiredHeight(if (low) 160.dp else 300.dp).offset(y = if (low) 120.dp else 240.dp))
            // Under a page's own name on paper the film is a plate with four clean edges, beside the words.
            if (plate) Lifted(lift, Modifier.align(Alignment.TopEnd).padding(end = G.gutter, bottom = 12.dp).width((windowWide() - rail - G.gutter.value * 3 - heroWords()).coerceAtLeast(240f).dp).fillMaxHeight(), androidx.compose.foundation.shape.RoundedCornerShape(G.rCard)) {
                HeroArt(art, name, Modifier.fillMaxSize().filmPicture(item.id, art), Rect(0.3f, 0.3f, 0.7f, 0.7f), Melt(), grey = G.mono, onSeen = take)
            }
            else Lifted(lift, Modifier.underRail(rail).then(if (deep) Modifier.reaching(seen.dp) else Modifier).fillMaxSize(), RectangleShape) {
                // Neon's picture runs nearly down to its line: the sun has just gone under it.
                HeroArt(art, name, Modifier.fillMaxSize().filmPicture(item.id, art), tabletFree(heroWords()).let { if (deep) Rect(it.left, 0.18f, it.right, 0.4f) else it }, Melt(left = 0.42f, foot = if (G.neon) NEON_FOOT else if (light) 0.72f else 0.5f), grey = G.mono, words = wordsTo(heroWords()), onSeen = take)
            }
            // What the row's name and cards stand on.
            if (deep) Box(Modifier.underRail(rail).fillMaxWidth().reaching(seen.dp).background(Brush.verticalGradient(0.36f to roof.copy(alpha = 0f), 0.56f to roof.copy(alpha = 0.72f), 1f to roof)))
            NeonHorizon(Modifier.underRail(rail).align(Alignment.BottomCenter))
            if (light) { if (!under) PaperHaze(roof, 0.4f) } else if (head > 0.dp) HeadShade(roof)
            CompositionLocalProvider(LocalLetters provides lift) { WideWords(item, word, inList, play, info, Modifier.lifts(lift).align(Alignment.BottomStart).padding(start = G.gutter, bottom = 12.dp), brief = low) }
        }
        return
    }
    val high = screenHigh()
    val hold = { CardMenu.open(item, resume = item.progress != null) }
    if (G.bare) {
        // In a short window the frame is lower and the name a step smaller: the first row then stands whole.
        val short = windowHigh() < 720
        val lead = if (short) 56.dp else 72.dp
        val clear = app.aurora.touch.design.topRoom() + (if (head > 0.dp) head + 24.dp else 56.dp)
        // Under a page's own name the frame hangs whole, black above it and below: no name, no line of parts and no shade on the picture.
        val frame = if (under) (windowWide() / app.aurora.touch.design.CINEMA).dp.coerceAtMost((high * 0.4f).dp) else if (short && head == 0.dp) (firstRow() - lead - 76.dp).coerceIn(120.dp, 210.dp) else clear + minOf(windowWide() / app.aurora.touch.design.CINEMA, high * 0.4f).dp * (if (head > 0.dp) 0.7f else 1f)
        // Classic on a phone: the picture from the top edge of the window and from side to side, with a clean end on its red rule, the name under it at the left, large.
        Column(Modifier.fillMaxWidth()) {
            Column(Modifier.lifts(lift).fillMaxWidth().tap("More info", hold, onTap = info)) {
                Box {
                    Lifted(lift, Modifier.fillMaxWidth().height(frame), RectangleShape) {
                        HeroArt(art, name, Modifier.fillMaxSize().filmPicture(item.id, art), if (head > 0.dp) freeUnder(head, frame) else Rect(0.3f, 0.3f, 0.7f, 0.7f), Melt(), onSeen = take)
                    }
                    // The clock, the profile and a page's own name read on any picture.
                    if (under) Unit else if (head > 0.dp) HeadShade(roof) else Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color(0xA6090605), 0.4f to Color.Transparent)))
                }
                RedRule()
                Column(Modifier.padding(start = G.gutter, end = G.gutter, top = if (short) 12.dp else 24.dp)) {
                    CompositionLocalProvider(LocalLetters provides lift) {
                        TitleArt(item, env.catalog::imageUrl, height = lead, maxWidth = 300.dp)
                        Gap(h = 12.dp)
                        BillboardLine(item, center = false)
                    }
                }
            }
            Gap(h = 16.dp)
            CompositionLocalProvider(LocalLetters provides lift) { PhoneActs(item, name, word, play, info, Modifier.lifts(lift)) }
            Gap(h = 12.dp)
        }
        return
    }
    // The button and the line keep their size at any text size; the picture takes what is left of two thirds.
    Column(Modifier.fillMaxWidth()) {
        // In a short window the picture gives way, until one whole card with its line stands above the bar.
        val least = minOf((high * 0.6f).dp, firstRow()).coerceAtLeast(if (head > 0.dp) head + 200.dp else 192.dp) + if (plate) 32.dp else 0.dp
        // On a small phone the film comes first: its name is a step smaller and stands lower, and the picture has what that leaves.
        val small = windowHigh() < 720
        val lead = if (small) 56.dp else 84.dp
        val line = if (small) 116.dp else NEON_LINE
        // Ink is read on paper, so there the picture is gone where the name begins.
        val rest = if (plate) lead + 68.dp else if (G.neon) line else if (light) (if (small) 72.dp else 104.dp) else if (small) 40.dp else 64.dp
        Box(Modifier.lifts(lift).fillMaxWidth().heightIn(min = least).tap("More info", hold, onTap = info), contentAlignment = Alignment.BottomCenter) {
            // The picture ends where the name stands: the subject is whole above it, and the name lies on its melted foot.
            if (!plate) app.aurora.touch.design.AuroraFall(Modifier.align(Alignment.TopCenter).offset(y = least - rest - 24.dp).fillMaxWidth().requiredHeight(least * 0.6f))
            // On paper the picture goes from side to side and melts into the page, with no frame and no margin. Under a page's own name it is a plate with four clean edges: a dark film with one hard edge and three soft ones looked torn.
            Lifted(lift, Modifier.matchParentSize().padding(start = if (plate) G.gutter else 0.dp, end = if (plate) G.gutter else 0.dp, bottom = rest), if (plate) androidx.compose.foundation.shape.RoundedCornerShape(G.rCard) else RectangleShape) {
                HeroArt(art, name, Modifier.fillMaxSize().filmPicture(item.id, art), freeUnder(head, least - rest), if (plate) Melt() else Melt(foot = if (G.neon) NEON_FOOT else if (light) 0.74f else 0.62f, roof = if (head > 0.dp) 0.45f else 0f), grey = G.mono, onSeen = take)
            }
            if (!light) NeonHorizon(Modifier.align(Alignment.BottomCenter).padding(bottom = line))
            // A shade under the status bar, so the clock and the buttons read on any picture. Under a page's name and its tabs it reaches as far as they do and 24 dp on.
            if (light) { if (!under) PaperHaze(roof) } else { if (head > 0.dp) HeadShade(roof) else Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color(0xA6060A12), 0.24f to Color.Transparent))) }
            // The name stands at the left margin, as on the film's own page, so it goes straight up to its place there.
            Column(Modifier.padding(top = (least - lead - 52.dp).coerceIn(80.dp, 200.dp), start = G.gutter, end = G.gutter).fillMaxWidth()) {
                CompositionLocalProvider(LocalLetters provides lift) {
                    TitleArt(item, env.catalog::imageUrl, height = lead, maxWidth = if (small) 240.dp else 300.dp)
                    Gap(h = 12.dp)
                    BillboardLine(item, center = false)
                }
            }
        }
        Gap(h = 16.dp)
        CompositionLocalProvider(LocalLetters provides lift) { PhoneActs(item, name, word, play, info, Modifier.lifts(lift)) }
        Gap(h = 12.dp)
    }
}

/** Under a phone's big picture: Play, and beside it two round buttons to the title's page and for My List, as the tablet has them in words. */
@Composable
private fun PhoneActs(item: Item, name: String, word: String, play: () -> Unit, info: () -> Unit, modifier: Modifier) {
    val env = LocalEnv.current
    val inList = Listed.of(item.detailTarget, item.userState?.inWatchlist)
    Row(modifier.padding(horizontal = G.gutter).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        PlayPill(word, Modifier.weight(1f), twin = true, onClick = play)
        PillButton(null, Icons.info, info, Modifier.size(52.dp), label = "About $name")
        PillButton(null, if (inList) Icons.check else Icons.plus, { Doing.list(env, item.detailTarget, !inList) }, Modifier.size(52.dp), active = inList, label = if (inList) "Remove from My List" else "Add to My List")
    }
}

/**
 * The head of a page that opens on a picture, and the picture. Over a dark look's picture the page's name and its parts
 * lie on the art. On paper they stand above it, dark on clean paper, whatever the film. So they do in Classic on a phone, on
 * black: its picture is the wide frame of a cinema, and nothing is written on that.
 */
@Composable
internal fun HeadOver(featured: Item?, width: Int, head: Dp, header: @Composable () -> Unit) {
    if (G.light || G.bare && !isWide(width)) Column { header(); if (featured != null) { Gap(h = if (G.light) 4.dp else 8.dp); Billboard(featured, width, under = true) } }
    else Box { if (featured != null) Billboard(featured, width, head = head) else Spacer(Modifier.height(head + 4.dp)); header() }
}

/** How high above the foot of a phone's big picture Neon draws its horizon: right above the film's name. */
private val NEON_LINE = 148.dp

/** The height a phone's big picture may take so that the first row under it, with the lines below its cards, ends clear of the bar. */
@Composable
private fun firstRow(): Dp {
    val text = androidx.compose.ui.platform.LocalDensity.current.fontScale
    // Its gap, its heading and its caption, the card between them, the pill with its air, and 12 dp over the shade above the bar.
    // Large letters give the line under a card a second one.
    val row = 34.dp + (if (text > 1.2f) 70.dp else 46.dp) * text + cardWidthDp(windowWide()).dp * G.grown * (1.86f * 0.5625f)
    return windowHigh().dp - foot(12) - row - 90.dp
}

/**
 * The shade a page's name and its tabs stand on over a picture. It follows the words: deepest in the corner they start in, thinner
 * to the right and over a long way down, so no level line is seen across the picture.
 */
@Composable
private fun BoxScope.HeadShade(ground: Color) {
    val rail = LocalRail.current; val wide = isWide(windowWide())
    Box(Modifier.align(Alignment.TopStart).fillMaxWidth().underRail(rail).height(app.aurora.touch.design.topRoom() + 216.dp).drawWithCache {
        // Its steps lie on a soft curve: a straight run shows where it ends.
        fun soft(top: Float) = Array(9) { i -> val k = i / 8f; k to ground.copy(alpha = top * (1f - k * k * (3f - 2f * k))) }
        val down = Brush.verticalGradient(*soft(if (wide) 0.34f else 0.62f))
        val corner = Brush.radialGradient(*soft(0.62f), center = Offset(rail * density, 0f), radius = maxOf(size.height * 1.1f, 460f * density))
        onDrawBehind { drawRect(down); if (wide) drawRect(corner) }
    })
}

/** The clock and what stands at the top of Home are dark on paper, whatever the film: there the page itself lies thinly over the picture, like light in a window. A tablet needs less of it: [much]. */
@Composable
private fun BoxScope.PaperHaze(paper: Color, much: Float = 1f) = Box(Modifier.align(Alignment.TopStart).fillMaxWidth().height(app.aurora.touch.design.topRoom() + 88.dp).background(Brush.verticalGradient(0f to paper.copy(alpha = 0.66f * much), 0.45f to paper.copy(alpha = 0.34f * much), 1f to paper.copy(alpha = 0f))))

/**
 * Neon's own horizon: one thin line of light, pink to cyan, where a big picture has melted away, brightest under its middle and
 * gone at both ends, with a breath of violet on the film's last tenth and its glow on the ground below. Nothing in any other look.
 */
@Composable
internal fun NeonHorizon(modifier: Modifier) {
    if (G.scene != Scene.Horizon) return
    val pink = G.accent; val violet = Color(0xFF6A2BD9); val cyan = Color(0xFF3FE0FF)
    // It takes no height below the picture's end: what glows on the ground lies over the page.
    Box(modifier.fillMaxWidth().layout { m, c -> val p = m.measure(c.copy(minHeight = 0)); layout(p.width, HAZE.roundToPx()) { p.place(0, 0) } }.height(HAZE + 26.dp).graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawBehind {
        val up = HAZE.toPx(); val t = 1.5.dp.toPx()
        drawRect(Brush.verticalGradient(0f to violet.copy(alpha = 0f), 1f to violet.copy(alpha = 0.27f), startY = 0f, endY = up), Offset.Zero, androidx.compose.ui.geometry.Size(size.width, up))
        drawRect(Brush.verticalGradient(0f to pink.copy(alpha = 0.20f), 1f to pink.copy(alpha = 0f), startY = up, endY = size.height), Offset(0f, up), androidx.compose.ui.geometry.Size(size.width, size.height - up))
        drawRect(Brush.horizontalGradient(0f to pink, 0.5f to lerp(pink, violet, 0.3f), 1f to cyan), Offset(0f, up - t / 2), androidx.compose.ui.geometry.Size(size.width, t))
        // Light has no end that is cut: all of it fades towards both sides.
        drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.3f to Color.Black.copy(alpha = 0.8f), 0.55f to Color.Black, 0.8f to Color.Black.copy(alpha = 0.7f), 1f to Color.Transparent), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
    })
}

/** How high the violet stands on Neon's horizon: a tenth of the picture. */
private val HAZE = 44.dp

/** From here down Neon's picture melts: only its last fifth, for the line ends it. */
private const val NEON_FOOT = 0.78f

/** Classic's red rule, from edge to edge under the picture on its screen. */
@Composable
private fun RedRule(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(app.aurora.touch.design.RULE.dp).background(G.red))

/**
 * Classic's big picture on a wide page: one band over the whole width with a red rule under it, the film clear at the right and dark
 * where the words stand. In an upright window, where that would leave the film small, the words stand under it. [low] is the height of all in a low window.
 */
@Composable
private fun CinemaHero(item: Item, art: String?, name: String, lift: app.aurora.touch.design.Lift, head: Dp, low: Int?, take: (Seen) -> Unit, words: @Composable (Modifier, Boolean) -> Unit) {
    val rail = LocalRail.current
    val room = windowWide() - rail
    val frame: @Composable (Modifier) -> Unit = { m ->
        Column(m) {
            Lifted(lift, Modifier.weight(1f).fillMaxWidth(), RectangleShape) { HeroArt(art, name, Modifier.fillMaxSize().filmPicture(item.id, art), Rect(0.25f, 0.25f, 0.75f, 0.7f), Melt(), onSeen = take) }
            RedRule()
        }
    }
    val left = G.gutter + heroWords().dp + 24.dp
    val wide = room.dp - left
    if (low == null && (room < 860 || wide < 420.dp)) {
        Column(Modifier.fillMaxWidth()) {
            Spacer(Modifier.height(head))
            frame(Modifier.fillMaxWidth().height((room / app.aurora.touch.design.CINEMA).dp))
            words(Modifier.lifts(lift).padding(start = G.gutter, top = 24.dp, bottom = 12.dp), false)
        }
        return
    }
    val high = low?.dp ?: maxOf(wide / app.aurora.touch.design.CINEMA, head + 270.dp * wordsGrown(), 340.dp)
    // One band from edge to edge on one red rule. The film is whole at the right and comes out of the dark of the house beside the words.
    Box(Modifier.fillMaxWidth().height(high)) {
        Column(Modifier.underRail(rail).fillMaxSize()) {
            val to = wordsTo(heroWords()); val dark = G.ground
            Lifted(lift, Modifier.weight(1f).fillMaxWidth(), RectangleShape) {
                HeroArt(art, name, Modifier.fillMaxSize().filmPicture(item.id, art), tabletFree(heroWords()).let { Rect(maxOf(it.left, to.to + 0.14f).coerceAtMost(0.88f), it.top, maxOf(it.right, to.to + 0.18f), it.bottom) }, Melt(left = 0.42f), words = app.aurora.touch.design.Words((to.to + 0.12f).coerceAtMost(0.8f), 0f), onSeen = take)
                // This look writes on nothing but black, so the light of the screen reaches the words' edge and no further.
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to dark, to.to - 0.02f to dark, to.to + 0.05f to dark.copy(alpha = 0.72f), (to.to + 0.24f).coerceAtMost(1f) to dark.copy(alpha = 0f))))
            }
            RedRule()
        }
        words(Modifier.lifts(lift).align(Alignment.BottomStart).padding(start = G.gutter, bottom = 24.dp), low != null)
    }
}

/** How wide the words on a wide page's big picture run: the story at most [STORY], the three buttons a little more. */
internal const val HERO_WORDS = 440

/** The same at the size the words are set in: larger words take more of the page, and the picture keeps clear of them too. */
@Composable
private fun heroWords(): Int = (HERO_WORDS * wordsGrown()).toInt()

/** How much wider the words beside a picture run than a hand's do: with the reader's own size, and with the larger letters of a tablet. */
@Composable
private fun wordsGrown(): Float = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f) * (if (app.aurora.touch.design.LocalRoomy.current) 1.15f else 1f)
internal val STORY = 400.dp

/** The part of a full-width picture no word covers, in shares of it: on a phone its upper half, on a tablet its right side. */
internal val PHONE_FREE = Rect(0.3f, 0.2f, 0.7f, 0.5f)
private val TABLET_FREE = Rect(0.62f, 0.24f, 0.9f, 0.62f)

/** The same on a phone's page whose name and tabs, [head] high, lie over a picture [high] high. */
@Composable
private fun freeUnder(head: Dp, high: Dp): Rect {
    if (head == 0.dp) return PHONE_FREE
    // Nothing a picture is of begins less than 24 dp under the page's tabs, and its middle stands clear of the shade that reaches on from there.
    val top = ((head + app.aurora.touch.design.topRoom() + 64.dp) / high).coerceIn(0.34f, 0.70f)
    return Rect(0.3f, top, 0.7f, maxOf(0.6f, top + 0.02f))
}

/** The part of a wide picture beside a column of words [words] dp wide: further right in a low or narrow window, where that column takes more of the width. */
@Composable
internal fun tabletFree(words: Int): Rect {
    val left = ((LocalRail.current + G.gutter.value + words) / windowWide().coerceAtLeast(1) + 0.05f).coerceIn(TABLET_FREE.left, 0.88f)
    return Rect(left, TABLET_FREE.top, maxOf(TABLET_FREE.right, left + 0.04f), TABLET_FREE.bottom)
}

/** How far the column of words at the left of a wide picture reaches, with 24 dp of air beyond it, for the picture to keep clear of. */
@Composable
internal fun wordsTo(words: Int, top: Float = 0.34f): app.aurora.touch.design.Words = app.aurora.touch.design.Words(((LocalRail.current + G.gutter.value + words + 24) / windowWide().coerceAtLeast(1)).coerceAtMost(0.70f), top)

/** The billboard's words on a tablet: the name, one line, the story and three buttons. */
@Composable
private fun WideWords(item: Item, word: String, inList: Boolean, play: () -> Unit, info: () -> Unit, modifier: Modifier, brief: Boolean = false) {
    val env = LocalEnv.current
    // Larger words take more of the page, so the three buttons keep to one line as long as the window has room for them.
    val grown = wordsGrown()
    val room = (HERO_WORDS * grown).coerceAtMost(windowWide() - LocalRail.current - 32f).dp
    Column(modifier.widthIn(max = room), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TitleArt(item, env.catalog::imageUrl, height = if (brief && windowHigh() < 480) 44.dp else 88.dp, maxWidth = 340.dp)
        BillboardLine(item, center = false)
        (item.overview ?: item.tagline)?.takeIf { it.isNotBlank() && !brief }?.let { T(shortOf(it, 120), Type.story, Modifier.widthIn(max = STORY * grown), maxLines = 3) }
        // In a low window that air stands over the name instead, clear of the top edge.
        if (!brief || windowHigh() >= 480) Spacer(Modifier.height(4.dp))
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            PlayPill(word, Modifier.widthIn(min = WIDE_PLAY), twin = true, onClick = play)
            PillButton("More info", Icons.info, onClick = info)
            PillButton("My List", if (inList) Icons.check else Icons.plus, active = inList, label = if (inList) "Remove from My List" else "Add to My List",
                onClick = { Doing.list(env, item.detailTarget, !inList) })
        }
    }
}

/** The least height of the big picture in a low window: its name, one line and the buttons. */
private const val LOW_HERO = 160

/** What the first row takes of a low window beside its cards: its air, its name as large as it is set, and the line under them with its dots. */
@Composable
private fun lowAir(): Dp = 24.dp + with(androidx.compose.ui.platform.LocalDensity.current) { Type.lead.lineHeight.toDp() } + 10.dp + 36.dp + 4.dp

/** How wide the cards of a low window are: 176 dp, or less where the line under them would else fall off the screen. */
@Composable
internal fun lowCard(): Dp = ((windowHigh().dp - LOW_HERO.dp - lowAir()) * (16f / 9f)).coerceIn(128.dp, 176.dp)

/** As high as [high] from its top edge, while the page counts on no more than there was: what follows lies on it. */
private fun Modifier.reaching(high: Dp): Modifier = layout { m, c -> val p = m.measure(c.copy(minHeight = high.roundToPx(), maxHeight = high.roundToPx())); layout(p.width, if (c.hasBoundedHeight) c.maxHeight else p.height) { p.place(0, 0) } }

/** All that the first row takes of a low window. */
@Composable
private fun lowRow(): Dp = lowAir() + lowCard() * (9f / 16f)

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
    val line: @Composable () -> Unit = { BillboardWords(item, center) }
    Box(Modifier.twin(app.aurora.touch.design.Twin.Facts, face = line)) { line() }
}

@Composable
private fun BillboardWords(item: Item, center: Boolean) {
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

/** At the top of a phone's Home: one tap to what is on this device, to My List and to You, which a rail holds already ([you]). */
@Composable
private fun TopDoors(you: Boolean) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val going = rememberOffline()?.mine?.count { it.active } ?: 0
    Row(Modifier.fillMaxWidth().padding(start = G.gutter, end = 12.dp, top = app.aurora.touch.design.topRoom() + 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.weight(1f))
        if (rememberOffline()?.shown == true) Box(Modifier.size(48.dp).tap(if (going > 0) "Downloads, $going on the way" else "Downloads", null) { nav.open(Page.Place(Tab.Downloads)) }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(40.dp).clip(G.pill).background(G.veil), contentAlignment = Alignment.Center) { Icon(Icons.download, null, Modifier.size(20.dp), tint = G.ink) }
            if (going > 0) Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(10.dp).clip(CircleShape).background(G.accent))
        }
        // Always there and always in this place, whatever comes and goes before it. An empty list says how to fill it.
        Box(Modifier.size(48.dp).tap("My List", null) { nav.open(Page.Place(Tab.MyList)) }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(40.dp).clip(G.pill).background(G.veil), contentAlignment = Alignment.Center) { Icon(Icons.bookmark, null, Modifier.size(20.dp), tint = G.ink) }
        }
        if (you) Box(Modifier.size(48.dp).tap("Profile, ${env.store.profile?.name.orEmpty()}", null) { nav.to(Tab.More) }, contentAlignment = Alignment.Center) {
            app.aurora.touch.design.Face(env.store.profile?.name, 40.dp)
        }
    }
}

/** Fades what this draws by [mask]'s alpha: black keeps it, transparent clears it, so what is behind shows through. */
fun Modifier.fade(mask: Brush): Modifier = this
    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
    .drawWithContent { drawContent(); drawRect(mask, blendMode = androidx.compose.ui.graphics.BlendMode.DstIn) }
