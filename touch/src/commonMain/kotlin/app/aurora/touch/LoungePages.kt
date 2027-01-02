package app.aurora.touch

import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.blur
import app.aurora.touch.design.Headed
import app.aurora.touch.design.SectionTab
import app.aurora.touch.design.Icons
import app.aurora.touch.design.Chip
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import app.aurora.touch.design.Arrive
import app.aurora.silo.lounge.Bracket
import app.aurora.touch.design.LocalStill
import app.aurora.touch.design.Motion
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import app.aurora.touch.design.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.CatalogQuery
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.silo.lounge.Advent
import app.aurora.silo.lounge.AdventDoor
import app.aurora.silo.lounge.Badge
import app.aurora.silo.lounge.Badges
import app.aurora.silo.lounge.BlindTicket
import app.aurora.silo.lounge.Channels
import app.aurora.silo.lounge.Question
import app.aurora.silo.lounge.Quiz
import app.aurora.silo.lounge.QuizKind
import app.aurora.silo.lounge.ShowTimes
import app.aurora.silo.lounge.TimeMachine
import app.aurora.silo.lounge.Tuned
import app.aurora.silo.lounge.YearReview
import app.aurora.silo.lounge.plays
import app.aurora.silo.today
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.MetaLine
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.RatingsStrip
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.design.tap
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import androidx.compose.ui.semantics.heading
import kotlinx.coroutines.launch
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToInt

/** The page behind a Lounge tile. */
@Composable
fun LoungePageScreen(what: String, width: Int) = when (what) {
    "night" -> MovieNightPage(width)
    "quiz" -> QuizPage(width)
    "ticket" -> BlindTicketPage(width)
    "time" -> TimeMachinePage()
    "channels" -> ChannelsPage(width)
    "advent" -> AdventPage(width)
    "year" -> YearPage(width)
    "badges" -> BadgesPage(width)
    "passport" -> PassportScreen(width)
    "seen" -> SeenItScreen(width)
    "duels" -> DuelsScreen(width)
    "moments" -> MomentsPage(width)
    "quests" -> QuestsPage(width)
    "onthisday" -> OnThisDayPage(width)
    "six" -> SixDegreesPage(width)
    else -> TonightPage(width)
}

/** A Lounge page's frame: the sky in the page's colour, Back, the name in the marquee face and a line. */
@Composable
private fun LoungePage(title: String, line: String?, tint: Color?, content: @Composable ColumnScope.() -> Unit) {
    val list = rememberScrollState()
    SkyBox(tint = tint) { Headed(title) {
        Column(Modifier.fillMaxSize().verticalScroll(list).padding(horizontal = G.gutter)) {
            line?.let { T(it, Type.body); Gap(h = 16.dp) }
            content()
            Gap(h = foot(28))
        }
    } }
}

/** What a Lounge page read, in place of its waiting shapes: a cross-fade, as on every page. */
@Composable
private fun <T> Answer(load: Loader<T>, content: @Composable ColumnScope.(T) -> Unit) = Arrive(load.state, { it::class }) { s ->
    Column(Modifier.fillMaxWidth()) {
        when (s) {
            Load.Waiting -> Centred { Waiting(Modifier.height(120.dp)) }
            is Load.Failed -> Problem(s.message, onRetry = load::retry)
            is Load.Done -> content(s.value)
        }
    }
}

@Composable
private fun Centred(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally, content = content)

private fun minutes(item: Item): String? = runtimeText((item.totalSeconds / 60).toInt())

private fun wallClock(epochSeconds: Long): String =
    ShowTimes.clock(kotlin.time.Instant.fromEpochSeconds(epochSeconds).toLocalDateTime(Lounge.zone()).time)

private fun leftText(seconds: Long): String = ((seconds + 59) / 60).coerceAtLeast(1).let { if (it == 1L) "1 min left" else "$it min left" }

// ---- Movie Night ----

private val Trophy = Color(0xFFF2994A)

@Composable
private fun MovieNightPage(width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val owner = Lounge.key(env)
    if (Lounge.nightOwner != owner) { Lounge.night = null; Lounge.nightOwner = owner }
    var seed by remember { mutableLongStateOf(Lounge.nightSeed) }
    var state by remember { mutableStateOf<Load<Unit>>(if (Lounge.night != null) Load.Done(Unit) else Load.Waiting) }
    var tick by remember { mutableIntStateOf(0) }
    var empty by remember { mutableStateOf(false) }
    LaunchedEffect(seed, tick) {
        if (Lounge.night != null) { state = Load.Done(Unit); return@LaunchedEffect }
        state = Load.Waiting
        state = runCatching { Lounge.bracket(env, seed).sure(env.catalog) { it == null } }.fold(
            { b -> Lounge.night = b; Lounge.nightCounted = false; empty = b == null; Load.Done(Unit) },
            { Load.Failed(failureText(it)) },
        )
    }
    fun redraw() { Lounge.night = null; Lounge.nightSeed += 1; seed = Lounge.nightSeed }
    val b = Lounge.night
    val champion = b?.champion
    val duel = remember { Duel() }
    val still = LocalStill.current
    val scope = rememberCoroutineScope()
    /** Puts [next] in place of what stands there; its two come in from both sides and meet. */
    suspend fun bring(next: Bracket) {
        if (!still && next.champion == null) duel.apart.snapTo(1f)
        duel.push.snapTo(0f)
        Lounge.night = next
        duel.apart.animateTo(0f, Motion.page(still))
    }
    /** The winner pushes the line across the other one, stands alone for a beat, and the next two close in. With less movement asked for it is done at once. */
    fun pick(left: Boolean) {
        val was = Lounge.night ?: return
        // A tap in that beat is one of a person who has seen enough: the pick stands, and the next two are there at once.
        if (duel.busy) { val beat = duel.beat ?: return; scope.launch { beat.cancelAndJoin(); duel.push.snapTo(0f); duel.apart.snapTo(0f) }; return }
        if (still) { Lounge.night = was.pick(left); return }
        val whole = if (left) 1f else -1f
        duel.busy = true
        duel.beat = scope.launch {
            try {
                duel.push.animateTo(whole, Motion.page(still))
                // The beat it stands alone: nothing moves in it.
                duel.push.animateTo(whole, androidx.compose.animation.core.snap(Motion.QUICK))
            } finally {
                // A page left half way keeps the pick.
                duel.busy = false
                if (!isActive && Lounge.night === was) Lounge.night = was.pick(left)
            }
            if (Lounge.night === was) bring(was.pick(left))
        }
    }
    // A winner counts once towards the Host badge, however often its page is looked at.
    LaunchedEffect(champion?.id) {
        if (champion != null && !Lounge.nightCounted) { Lounge.nightCounted = true; Lounge.setCount(env, "nights", Lounge.count(env, "nights") + 1) }
    }
    LoungePage("Movie Night", if (champion == null) "Pick the one you'd rather watch tonight." else null, Trophy) {
        Arrive(state, { it::class }) { s -> Column(Modifier.fillMaxWidth()) { when {
            s is Load.Waiting -> Centred { Waiting(Modifier.height(120.dp)) }
            s is Load.Failed -> Problem(s.message, onRetry = { tick++ })
            empty || b == null -> EmptyNote("Not enough unwatched films", "Movie Night needs four films this profile has not seen. Add more to Silo and try again.")
            champion != null -> Winner(b, champion, width, onReplay = { Lounge.night = b.undo(); Lounge.nightCounted = true }, onDraw = { redraw() })
            else -> {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    T(b.round, Type.label, Modifier.weight(1f), color = G.inkDim)
                    // One pip for each match: played, this one, still to come. This one fills as its winner takes the picture.
                    val won by remember(duel) { derivedStateOf { kotlin.math.abs(duel.push.value) > 0.5f } }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        repeat(b.matches) { m ->
                            Box(Modifier.size(if (m == b.match) 10.dp else 7.dp).background(if (m < b.match || m == b.match && won) G.accentLine else androidx.compose.ui.graphics.SolidColor(if (m == b.match) G.ink else G.fill(0.25f)), CircleShape))
                        }
                    }
                }
                Gap(h = 12.dp)
                val pair = b.pair
                if (pair != null) {
                    // Two pictures that meet on a slanted line, as on the Lounge's own card: each half, with the words under it, is a button.
                    val high = if (isWide(width)) (windowHigh() - (if (app.aurora.touch.design.LocalRoomy.current) 400 else 330)).coerceIn(200, 820) else (windowHigh() - 424).coerceIn(200, 620)
                    val closing by remember(duel) { derivedStateOf { duel.apart.value > 0f } }
                    Box(Modifier.fillMaxWidth().then(if (closing) Modifier.clipToBounds() else Modifier)) {
                        Row(Modifier.fillMaxWidth()) {
                            Contender(pair.first, high, true, duel, Modifier.weight(1f)) { pick(true) }
                            Contender(pair.second, high, false, duel, Modifier.weight(1f)) { pick(false) }
                        }
                        MarqueeText("VS", Type.display.fontSize, Modifier.fillMaxWidth().padding(top = (high / 2 - if (isWide(width)) 32 else 24).dp).clearAndSetSemantics {}
                            .graphicsLayer { alpha = (1f - kotlin.math.abs(duel.push.value) * 3f).coerceAtLeast(0f) * (1f - duel.apart.value) }, color = Color.White, align = TextAlign.Center, shadow = true)
                    }
                }
                Gap(h = 16.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (b.match > 0) Chip("Undo last pick") { if (!duel.busy) scope.launch { bring(b.undo()) } }
                    Chip("New draw") { redraw() }
                }
            }
        } } }
    }
}

/** The two pictures of a match. [push]: how far the winner has moved the line between them, to 1 for the left one and to -1 for the right one. [apart]: how far the next two still stand from each other, 1 out of the picture and 0 met. */
private class Duel { val push = Animatable(0f); val apart = Animatable(0f); var busy = false; var beat: kotlinx.coroutines.Job? = null }

/** The film the night ended on: its picture, its name, and Play. */
@Composable
private fun Winner(b: Bracket, champion: Item, width: Int, onReplay: () -> Unit, onDraw: () -> Unit) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val low = windowHigh() < 480
    val beaten = b.seeds.filter { it.id in b.out }
    // On a tablet the picture and the last ones it met fill the page together, down to the buttons.
    val beside = width >= 840 && !low && beaten.size >= 2
    val high = (if (beside) windowHigh() - 250f else windowHigh() * if (low) 0.5f else if (isWide(width)) 0.56f else 0.54f).coerceIn(184f, if (beside) 900f else 620f).dp
    val picture: @Composable (Modifier) -> Unit = { m -> Box(m.height(high).clip(RoundedCornerShape(G.rPanel))) {
        app.aurora.touch.design.HeroArt(env.catalog.imageUrl(champion.backdropUrl ?: champion.posterUrl), champion.title, Modifier.fillMaxSize(), androidx.compose.ui.geometry.Rect(0.24f, 0.08f, 0.84f, 0.56f), app.aurora.touch.design.Melt(), grey = G.mono)
        val shade = G.artShade
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.36f to shade.copy(alpha = 0f), 0.72f to shade.copy(alpha = 0.72f), 1f to shade.copy(alpha = 0.94f))))
        app.aurora.touch.design.OnArt { Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(if (isWide(width) && !low) 24.dp else 16.dp)) {
            T("Tonight's winner", Type.label)
            app.aurora.touch.design.FilmName(champion, champion.title, env.catalog::imageUrl, if (low) Type.page else Type.display, Modifier.padding(top = 4.dp), height = if (low) 48.dp else if (isWide(width)) 96.dp else 72.dp)
            Gap(h = 8.dp)
            app.aurora.touch.design.FactsLine(champion)
        } }
    } }
    if (beside) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        picture(Modifier.weight(1f))
        Column(Modifier.width((width * 0.26f).dp).height(high), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            T("It saw off", Type.lead, Modifier.semantics { heading() })
            beaten.takeLast(3).reversed().forEach { m ->
                Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(G.rCard)).background(G.surface).tap(m.title, null) { nav.open(Page.Title(m.detailTarget, m.title)) }) {
                    app.aurora.touch.design.HeroArt(env.catalog.imageUrl(m.backdropUrl ?: m.posterUrl), m.title, Modifier.fillMaxSize(), androidx.compose.ui.geometry.Rect(0.3f, 0.16f, 0.8f, 0.6f), app.aurora.touch.design.Melt(), grey = G.mono)
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to G.artShade.copy(alpha = 0f), 1f to G.artShade.copy(alpha = 0.88f))))
                    app.aurora.touch.design.OnArt { T(m.title, Type.label, Modifier.align(Alignment.BottomStart).padding(12.dp), maxLines = 2) }
                }
            }
        }
    } else picture(Modifier.fillMaxWidth())
    Gap(h = 16.dp)
    val play: @Composable (Modifier) -> Unit = { m -> app.aurora.touch.design.PlayPill(if (champion.progress != null) "Resume" else "Play", m) { env.start(champion, PlayRequest(champion.playTarget)) } }
    if (!isWide(width)) { play(Modifier.fillMaxWidth()); Gap(h = 8.dp) }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (isWide(width)) play(Modifier.widthIn(min = 200.dp))
        PillButton("More info", onClick = { nav.open(Page.Title(champion.detailTarget, champion.title)) })
        PillButton("New draw", onClick = onDraw)
        PillButton("Replay", onClick = onReplay, label = "Replay the final")
    }
    // Beside the picture the last three have been shown; the others are named here.
    val names = (if (beside) beaten.dropLast(3) else beaten).map { it.title }
    if (names.isNotEmpty()) T((if (beside) "And before them " else "It saw off ") + names.dropLast(1).joinToString(", ") + (if (names.size > 1) " and " else "") + names.last() + ".", Type.body, Modifier.padding(top = 16.dp), maxLines = if (beside) 1 else 4)
}

/**
 * Round at the outer side. At the inner side it lets the picture reach [past] the middle, as far as the slanted line leans, and no
 * further than the whole picture's own far side: the line keeps its lean until it has left there, and only that side is round. [won]
 * is how much of the other half it has taken, 0 to 1, and [lean] how much wider than that its half then stands.
 */
private class OuterCorners(private val left: Boolean, private val r: androidx.compose.ui.unit.Dp, private val past: androidx.compose.ui.unit.Dp, private val lean: androidx.compose.ui.unit.Dp, private val won: Float) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(size: Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density): androidx.compose.ui.graphics.Outline = with(density) {
        val c = androidx.compose.ui.geometry.CornerRadius(r.toPx())
        val whole = 2f * (size.width - lean.toPx() * won) / (1f + won); val end = minOf(size.width + past.toPx(), whole)
        val inner = androidx.compose.ui.geometry.CornerRadius((r.toPx() - (whole - end)).coerceAtLeast(0f))
        androidx.compose.ui.graphics.Outline.Rounded(if (left) androidx.compose.ui.geometry.RoundRect(0f, 0f, end, size.height, c, inner, inner, c)
        else androidx.compose.ui.geometry.RoundRect(size.width - end, 0f, size.width, size.height, inner, c, c, inner))
    }
}

/** One of the two: its half of the picture, [high] dp high and cut on the slant where the other begins, and its name and facts under it. The winner's half grows over the other's as [duel] says. */
@Composable
private fun Contender(item: Item, high: Int, left: Boolean, duel: Duel, modifier: Modifier, onPick: () -> Unit) {
    val env = LocalEnv.current
    val wide = isWide(windowWide())
    val r = G.rPanel
    val lean = if (wide) 40.dp else 20.dp
    val side = if (left) 1f else -1f
    val winning by remember(duel, left) { derivedStateOf { duel.push.value * side > 0f } }
    Column(modifier.zIndex(if (winning) 1f else 0f).tap("${item.title}. Pick as the winner", null, onPick)) {
        Box(Modifier.fillMaxWidth().height(high.dp).graphicsLayer { translationX = -side * size.width * duel.apart.value }.layout { m, c ->
            // The line stands where both sizes end; at the end of its way it has left the page with its whole lean.
            val won = duel.push.value * side
            val w = (c.maxWidth * (1f + won) + lean.toPx() * won).roundToInt().coerceAtLeast(1)
            val p = m.measure(c.copy(minWidth = w, maxWidth = w))
            layout(c.maxWidth, p.height) { p.place(if (left) 0 else c.maxWidth - w, 0) }
        }.graphicsLayer {
            val won = (duel.push.value * side).coerceAtLeast(0f)
            clip = true; shape = OuterCorners(left, r, 40.dp, lean, won)
        }) {
            app.aurora.touch.design.HeroArt(env.catalog.imageUrl(item.backdropUrl ?: item.posterUrl), item.title, Modifier.fillMaxSize().half(left, lean), if (left) androidx.compose.ui.geometry.Rect(0.24f, 0.2f, 0.48f, 0.62f) else androidx.compose.ui.geometry.Rect(0.52f, 0.2f, 0.76f, 0.62f), app.aurora.touch.design.Melt(), grey = G.mono)
        }
        // The words never move: they come up when their half of the picture has nearly closed.
        Column(Modifier.fillMaxWidth().graphicsLayer { alpha = (1f - (-duel.push.value * side * 1.6f).coerceIn(0f, 1f)) * (1f - duel.apart.value * 4f).coerceIn(0f, 1f) }.padding(start = if (left) 0.dp else 12.dp, end = if (left) 12.dp else 0.dp, top = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            app.aurora.touch.design.FilmName(item, item.title, env.catalog::imageUrl, if (wide) Type.page else Type.tile, height = if (wide) 64.dp else 48.dp, maxWidth = if (wide) 300.dp else 168.dp)
            T(listOfNotNull(item.year?.toString(), minutes(item)).joinToString(" · "), Type.meta, color = G.inkDim, maxLines = 1)
            T(listOfNotNull(item.genres.take(2).joinToString(", ").takeIf { it.isNotBlank() }, item.ratingImdb?.let { "$it IMDb" }?.takeIf { wide }).joinToString(" · "), Type.meta, color = G.inkDim, maxLines = 1)
            T(item.tagline?.takeIf { it.isNotBlank() } ?: item.overview.orEmpty(), Type.body, maxLines = if (wide) 1 else 3)
        }
    }
}

// ---- Quiz Night ----

private val QuizTint = Color(0xFF2D9CDB)

@Composable
private fun QuizPage(width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    var seed by rememberSaveable { mutableLongStateOf(today().toEpochDays().toLong()) }
    val load = rememberLoad(seed, Lounge.key(env)) { Lounge.quiz(env, seed).sure(env.catalog) { it.size < 3 } }
    var index by remember(seed) { mutableIntStateOf(0) }
    /** The answer given to this question: -1 when the clock ran out. */
    var picked by remember(seed) { mutableStateOf<Int?>(null) }
    var score by remember(seed) { mutableIntStateOf(0) }
    var right by remember(seed) { mutableIntStateOf(0) }
    var gained by remember(seed) { mutableIntStateOf(0) }
    var left by remember(seed) { mutableIntStateOf(Quiz.SECONDS) }
    val bestBefore = remember(seed) { Lounge.count(env, "quizBest") }
    // Some like a clock, some do not, and the door bell rings for all.
    var timed by remember { mutableStateOf(Lounge.count(env, "quizNoClock") == 0) }
    var paused by rememberSaveable { mutableStateOf(false) }
    LoungePage("Quiz Night", null, QuizTint) {
        Answer(load) { got ->
            val qs = got
            val q = qs.getOrNull(index)
            when {
                qs.size < 3 -> EmptyNote("Not enough films for a quiz yet", "Quiz Night writes its questions from the films on your server. It needs a few more of them.")
                q == null -> {
                    LaunchedEffect(seed) { if (score > Lounge.count(env, "quizBest")) Lounge.setCount(env, "quizBest", score) }
                    Centred {
                        MarqueeText("Final score", 28.sp, color = QuizTint)
                        MarqueeText(score.toString(), 84.sp)
                        T("$right of ${qs.size} right", Type.title)
                        Gap(h = 4.dp)
                        T(Quiz.verdict(right, qs.size), Type.body, align = TextAlign.Center)
                        Gap(h = 4.dp)
                        T(when { score > bestBefore && bestBefore > 0 -> "A new best. The old one was $bestBefore."; score > bestBefore -> "Your first score on the board."; else -> "Your best: $bestBefore" }, Type.caption)
                        Gap(h = 16.dp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PillButton("New round", Icons.restart, primary = true, onClick = { seed += 1 })
                            PillButton("Back to the Lounge", onClick = { nav.back() })
                        }
                    }
                }
                else -> {
                    // The clock: one tick a second until an answer comes or time is up.
                    LaunchedEffect(seed, index) { left = Quiz.SECONDS }
                    LaunchedEffect(seed, index, timed, paused) {
                        if (!timed || paused) return@LaunchedEffect
                        while (left > 0 && picked == null) { delay(1000); if (picked == null) left-- }
                        if (picked == null) picked = -1
                    }
                    // The right answer shows for a moment, longer after a miss, then the next question.
                    LaunchedEffect(seed, index, picked) {
                        val p = picked ?: return@LaunchedEffect
                        delay(if (p == q.answer) 1500 else 2800)
                        picked = null; index++
                    }
                    fun answer(i: Int) {
                        if (picked != null) return
                        gained = Quiz.points(i == q.answer, if (timed) left else Quiz.SECONDS / 2)
                        if (i == q.answer) { right++; score += gained }
                        picked = i
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                        T("Question ${index + 1} of ${qs.size}", Type.label, Modifier.weight(1f), color = QuizTint)
                        MarqueeText("$score", 28.sp)
                        Gap(w = 8.dp)
                        T("points", Type.caption, Modifier.padding(bottom = 4.dp))
                    }
                    Gap(h = 8.dp)
                    if (timed) TintBar(left / Quiz.SECONDS.toFloat(), if (left <= 5) G.poor else QuizTint, Modifier.fillMaxWidth())
                    Gap(h = 8.dp)
                    ClockRow(timed, paused, onTimed = { timed = it; paused = false; Lounge.setCount(env, "quizNoClock", if (it) 0 else 1) }, onPause = { paused = it })
                    Gap(h = 8.dp)
                    // A held question is covered, or a pause would be time to think.
                    if (paused) { Centred { Icon(Icons.clock, null, Modifier.size(48.dp), tint = G.inkDim); Gap(h = 12.dp); T("The quiz is waiting for you", Type.lead); Gap(h = 16.dp); PillButton("Go on", Icons.play, primary = true, onClick = { paused = false }) }; return@Answer }
                    val wide = isWide(width)
                    if (wide) Row(Modifier.fillMaxWidth()) {
                        Exhibit(q, Modifier.weight(1f).aspectRatio(16f / 9f))
                        Gap(w = 16.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            T(q.prompt, Type.headline, maxLines = 3)
                            q.choices.forEachIndexed { i, c -> Answer("ABCD"[i], c, picked, i, q.answer) { answer(i) } }
                        }
                    } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Exhibit(q, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                        T(q.prompt, Type.lead, maxLines = 3)
                        q.choices.forEachIndexed { i, c -> Answer("ABCD"[i], c, picked, i, q.answer) { answer(i) } }
                    }
                    Gap(h = 12.dp)
                    val p = picked
                    T(when {
                        p == null -> if (timed) "$left seconds. A quick right answer scores more." else "Take your time."
                        p == q.answer -> "Right. $gained points."
                        p < 0 -> "Time's up. It was ${q.choices[q.answer]}."
                        else -> "It was ${q.choices[q.answer]}."
                    }, Type.title, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = when { p == null -> G.inkDim; p == q.answer -> G.good; else -> G.ink })
                }
            }
        }
    }
}

/** The quiz's clock: hold it for a moment, or play without one. */
@Composable
private fun ClockRow(timed: Boolean, paused: Boolean, onTimed: (Boolean) -> Unit, onPause: (Boolean) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    if (timed) Chip(if (paused) "Paused" else "Pause", selected = paused) { onPause(!paused) }
    Chip(if (timed) "Play without a clock" else "Play against the clock") { onTimed(!timed) }
}

/** What the question is about: a picture, a line to read, or a plain card for the ones asked in words. */
@Composable
private fun Exhibit(q: Question, modifier: Modifier) {
    val env = LocalEnv.current
    Box(modifier.clip(RoundedCornerShape(G.rCard)).background(Brush.linearGradient(listOf(Color(0xFF1D3344), Color(0xFF16181D)))), contentAlignment = Alignment.Center) {
        when {
            q.image != null -> Art(env.catalog.imageUrl(q.image), "", Modifier.fillMaxSize())
            q.detail != null -> T(q.detail!!, Type.title, Modifier.padding(16.dp), color = G.ink, maxLines = 8, align = TextAlign.Center, size = if (q.kind == QuizKind.Tagline) 20.sp else 16.sp)
            else -> Icon(if (q.kind == QuizKind.Longest) Icons.clock else Icons.calendar, null, Modifier.size(72.dp), tint = Color.White.copy(alpha = 0.25f))
        }
    }
}

@Composable
private fun Answer(letter: Char, text: String, picked: Int?, index: Int, right: Int, onClick: () -> Unit) {
    val shown = picked != null
    val state = when { shown && index == right -> "Right answer"; shown && index == picked -> "Wrong"; else -> null }
    val bg = when { shown && index == right -> G.good; shown && index == picked -> G.poor; else -> G.fill(0.12f) }
    val ink = if (shown && index == right) Color.Black else G.ink
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(G.rCard)).background(bg)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = listOfNotNull("$letter. $text", state).joinToString(". ") }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MarqueeText(letter.toString(), 20.sp, Modifier.width(26.dp), color = ink)
        T(text, Type.title, color = ink, maxLines = 2, size = 16.sp)
    }
}

// ---- Blind Ticket ----

private val StubRed = Color(0xFFB3261E)
private val Paper = Color(0xFFF4EBDD)
private val PaperInk = Color(0xFF2A2018)

@Composable
private fun BlindTicketPage(width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    var n by rememberSaveable { mutableIntStateOf(0) }
    var revealed by rememberSaveable(n) { mutableStateOf(false) }
    val load = rememberLoad(n, Lounge.key(env)) { Lounge.ticket(env, n).sure(env.catalog) { it == null } }
    LoungePage("Blind Ticket", "A film picked for you. No name, no poster, no trailer. Take your seat and find out.", StubRed) {
        Answer(load) { got ->
            val ticket = got
            if (ticket == null) EmptyNote("No tickets left", "A blind ticket needs a film this profile has not seen. Add more to Silo and come back.")
            else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Stub(ticket, revealed, Modifier.weight(1f, fill = false).widthIn(max = 600.dp))
                    if (revealed && isWide(width)) {
                        Gap(w = 16.dp)
                        Art(env.catalog.imageUrl(ticket.item.posterUrl), ticket.item.title, Modifier.width(130.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(G.rCard)))
                    }
                }
                Gap(h = 16.dp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton("Start the film", Icons.play, primary = true, onClick = { env.start(ticket.item, PlayRequest(ticket.item.playTarget)) })
                    PillButton("Another ticket", Icons.shuffle, onClick = { n += 1 })
                    PillButton(if (revealed) "More info" else "Reveal", if (revealed) Icons.info else Icons.eyeOff,
                        onClick = { if (revealed) nav.open(Page.Title(ticket.item.detailTarget, ticket.item.title)) else revealed = true })
                }
            }
        }
    }
}

/** The ticket itself: a red stub, a tear line and the clues on cream paper. */
@Composable
private fun Stub(ticket: BlindTicket, revealed: Boolean, modifier: Modifier) {
    val number = ((ticket.item.id.hashCode() % 10000 + 10000) % 10000).toString().padStart(4, '0')
    Row(modifier.height(IntrinsicSize.Min).heightIn(min = 200.dp).clip(RoundedCornerShape(G.rCard)).background(Paper)) {
        Column(Modifier.width(104.dp).fillMaxHeight().background(StubRed).padding(vertical = 16.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.ticket, null, Modifier.size(30.dp), tint = Color.White)
            Gap(h = 8.dp)
            MarqueeText("Admit", 28.sp, color = Color.White)
            MarqueeText("One", 28.sp, color = Color.White)
            Gap(h = 8.dp)
            T("No. $number", Type.caption, color = Color(0xFFF6D9D6))
        }
        Canvas(Modifier.width(2.dp).fillMaxHeight()) {
            drawLine(Color(0x662A2018), Offset(size.width / 2, 8f), Offset(size.width / 2, size.height - 8f), strokeWidth = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 9f)))
        }
        Column(Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            T(if (revealed) "Tonight's film is" else "Tonight's film", Type.label, color = StubRed)
            MarqueeText(if (revealed) ticket.item.title else "? ? ?", 28.sp, color = PaperInk, maxLines = 2)
            ticket.clues.forEach { T(it, Type.meta, color = PaperInk, maxLines = 2) }
        }
    }
}

// ---- Time Machine ----

private val Amber = Color(0xFFF2B36B)

/** A year's three shelves. One the server did not answer for is null. */
private class YearShelves(val premieres: List<Item>?, val shelf: List<Item>?, val tv: List<Item>?)

@Composable
private fun TimeMachinePage() {
    val env = LocalEnv.current
    val last = today().year
    var year by rememberSaveable { mutableIntStateOf(0) }
    var years by remember { mutableStateOf<List<Int>>(emptyList()) }
    var jumps by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        val films = runCatching { Lounge.films(env) }.getOrDefault(emptyList())
        years = films.mapNotNull { it.year }.filter { it in TimeMachine.FIRST..last }.distinct().sorted()
        if (year == 0) year = TimeMachine.busiest(films, last - 20).coerceAtMost(last)
    }
    // The rows wait until the dial rests, so a run of taps asks Silo once.
    var settled by rememberSaveable { mutableIntStateOf(year) }
    LaunchedEffect(year) { if (year != settled) { delay(350); settled = year } }
    val load = rememberLoad(settled, Lounge.key(env)) {
        if (settled == 0) null else {
            suspend fun read(q: CatalogQuery) = runCatching { env.catalog.query(q).items }.getOrNull()
            YearShelves(read(TimeMachine.premieres(settled)), read(TimeMachine.shelf(settled)), read(TimeMachine.onTv(settled)))
        }
    }
    val shelves = (load.state as? Load.Done)?.value
    LoungePage("Time Machine", "Pick a year and see your library as it stood then.", Amber) {
        if (year == 0) { Centred { Waiting(Modifier.height(120.dp)) }; return@LoungePage }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(G.rCard)).background(G.fill(0.08f)).padding(vertical = 8.dp)
                .semantics { contentDescription = "Year $year"; liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { year = TimeMachine.move(year, -1, last) }) { Icon(Icons.back, contentDescription = "A year earlier") }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                listOf(-1, 0, 1).forEach { d ->
                    val y = year + d
                    MarqueeText(if (y in TimeMachine.FIRST..last) y.toString() else "", if (d == 0) 84.sp else 28.sp,
                        Modifier.width(if (d == 0) 130.dp else 70.dp), color = if (d == 0) Amber else G.muted, align = TextAlign.Center)
                }
            }
            IconButton(onClick = { year = TimeMachine.move(year, 1, last) }) { Icon(Icons.arrowRight, contentDescription = "A year later") }
        }
        Gap(h = 8.dp)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Ten years back") { year = TimeMachine.move(year, -10, last) }
            Chip("Ten years on") { year = TimeMachine.move(year, 10, last) }
            Chip("Surprise me") {
                val pool = years.filter { it != year }
                if (pool.isNotEmpty()) { jumps++; year = pool.shuffled(kotlin.random.Random(year * 31L + jumps)).first() }
            }
        }
        Gap(h = 12.dp)
        T(if (shelves == null || settled != year) "Travelling to $year" else shelves.premieres?.let { TimeMachine.headline(it) } ?: "$settled", Type.title, maxLines = 2)
        Gap(h = 8.dp)
        if (shelves != null && settled == year) {
            TimeShelf("New in cinemas, $settled", shelves.premieres, load::retry)
            TimeShelf("On the video shop shelf, ${settled - 5} to ${settled - 1}", shelves.shelf, load::retry)
            TimeShelf("On television", shelves.tv, load::retry)
        }
    }
}

@Composable
private fun TimeShelf(title: String, items: List<Item>?, onRetry: () -> Unit) {
    if (items == null) {
        T(title, Type.lead, Modifier.padding(top = 8.dp, bottom = 4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) { T("This shelf did not load.", Type.body, Modifier.weight(1f)); PillButton("Try again", onClick = onRetry) }
        return
    }
    if (items.isEmpty()) return
    val env = LocalEnv.current
    val nav = LocalNav.current
    T(title, Type.lead, Modifier.padding(top = 8.dp, bottom = 8.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
        items(items, key = { it.id }) { item -> PosterCard(item, env.catalog, Modifier.width(if (app.aurora.touch.design.LocalRoomy.current) 150.dp else 112.dp)) { nav.open(Page.Title(item.detailTarget, item.title)) } }
    }
}

// ---- Channels ----

@Composable
private fun ChannelsPage(width: Int) {
    val env = LocalEnv.current
    val load = rememberLoad(Lounge.key(env)) { Lounge.channels(env).sure(env.catalog) { it.isEmpty() } }
    var now by remember { mutableLongStateOf(Lounge.clock()) }
    // The guide follows the clock: a film that ends while the page is open gives way to the next.
    LaunchedEffect(Unit) { while (true) { delay(20_000); now = Lounge.clock() } }
    var sel by rememberSaveable { mutableIntStateOf(0) }
    LoungePage("Channels", "Your films, on air. Every screen in the house sees the same film at the same moment.", G.accent) {
        Answer(load) { got ->
            val channels = got
            if (channels.isEmpty()) { EmptyNote("Not enough films for channels yet", "A channel needs six films of a kind. Add more films to Silo and the channels fill themselves."); return@Answer }
            val tuned = remember(channels, now) { channels.map { Channels.tune(it, now) } }
            val at = sel.coerceIn(0, channels.lastIndex)
            fun join(i: Int) { Lounge.tuneIn(channels[i])?.let { (item, req) -> env.start(item, req) } }
            val list: @Composable (Modifier) -> Unit = { m ->
                Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    channels.forEachIndexed { i, ch -> ChannelRow(ch.number, ch.name, tuned[i], i == at) { sel = i } }
                }
            }
            val t = tuned[at]
            if (isWide(width)) Row(Modifier.fillMaxWidth()) {
                list(Modifier.width(380.dp))
                Gap(w = 24.dp)
                if (t != null) OnAir(t, now, Modifier.weight(1f)) { join(at) }
            } else {
                if (t != null) OnAir(t, now, Modifier.fillMaxWidth()) { join(at) }
                Gap(h = 16.dp)
                list(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun ChannelRow(number: Int, name: String, t: Tuned?, on: Boolean, onClick: () -> Unit) {
    val line = t?.let { "On now: ${it.now.item.title}, ${leftText(it.leftSeconds)}. Next: ${it.next.item.title}" }.orEmpty()
    val ink = if (on) Color.Black else G.ink
    Row(
        Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(RoundedCornerShape(G.rCard)).background(if (on) G.ink else G.fill(0.12f))
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = "Channel $number, $name. $line"; selected = on }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MarqueeText(number.toString(), 20.sp, Modifier.width(28.dp), color = if (on) Color.Black else G.ink)
        MarqueeText(name, 20.sp, Modifier.width(104.dp), color = ink)
        Column(Modifier.weight(1f)) {
            T(t?.now?.item?.title.orEmpty(), Type.label, color = ink, maxLines = 1)
            if (t != null) TintBar(t.fraction, if (on) Color.Black else G.accent, Modifier.fillMaxWidth().padding(top = 4.dp))
        }
        Gap(w = 8.dp)
        T(t?.let { leftText(it.leftSeconds) }.orEmpty(), Type.caption, color = if (on) Color(0xFF3A3A3A) else G.muted, maxLines = 1)
    }
}

/** The chosen channel's film, how far in it is, and what follows. */
@Composable
private fun OnAir(t: Tuned, now: Long, modifier: Modifier, onJoin: () -> Unit) {
    val env = LocalEnv.current
    val film = t.now.item
    Column(modifier) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(G.rCard))) {
            Art(env.catalog.imageUrl(film.backdropUrl), film.title, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color(0xCC000000))))
            Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
                T("On now, channel ${t.channel.number}: ${t.channel.name}", Type.label, color = Color.White, maxLines = 1, shadow = true)
                T(film.title, Type.headline, maxLines = 2, shadow = true)
            }
        }
        Gap(h = 8.dp)
        T(listOfNotNull(film.year?.toString(), minutes(film), film.genres.take(2).joinToString(" · ").ifEmpty { null }).joinToString(" · "), Type.meta, maxLines = 1)
        Gap(h = 8.dp)
        TintBar(t.fraction, G.accent, Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            T("Started ${wallClock(t.now.start)}", Type.caption, color = G.inkDim)
            Spacer(Modifier.weight(1f))
            T("Ends ${wallClock(t.now.end)}", Type.caption, color = G.inkDim)
        }
        Gap(h = 8.dp)
        PillButton("Join now", Icons.play, primary = true, onClick = onJoin)
        Gap(h = 12.dp)
        T("Coming up", Type.label, color = G.inkDim)
        Gap(h = 4.dp)
        Channels.guide(t.channel, now, 4).drop(1).forEach { p ->
            Row(Modifier.padding(vertical = 2.dp)) {
                T(wallClock(p.start), Type.meta, Modifier.width(56.dp), color = G.ink)
                T(p.item.title + (p.item.year?.let { "  ($it)" } ?: ""), Type.meta, maxLines = 1)
            }
        }
        Gap(h = 8.dp)
        T("Join now starts the film where it is. Watching here leaves your resume points alone.", Type.caption)
    }
}

// ---- Advent ----

private val Gold = Color(0xFFE7C25C)

@Composable
private fun AdventPage(width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val day0 = today()
    val year = day0.year
    val upTo = Advent.openUpTo(day0)
    val load = rememberLoad(Lounge.key(env), year) { Lounge.advent(env) }
    var opened by remember(env.store.profile?.id) { mutableStateOf(Advent.opened(Lounge.adventSaved(env), year)) }
    LoungePage("Advent $year", "A film a night until Christmas Eve. ${opened.size} of ${Advent.DOORS} doors opened.", Color(0xFF5BA8FF)) {
        if (!Advent.inSeason(day0)) { EmptyNote("The calendar hangs in December", "Come back on 1 December for a film a night until Christmas Eve."); return@LoungePage }
        Answer(load) { got ->
            val across = if (width >= 900) 8 else if (isWide(width)) 6 else 4
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                got.chunked(across).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { d ->
                            AdventDoorTile(d, locked = d.day > upTo, open = d.day in opened, today = d.day == day0.day, Modifier.weight(1f)) {
                                when {
                                    d.day > upTo -> Notice.show("Door ${d.day} opens on ${d.day} December.")
                                    d.day !in opened -> {
                                        opened = opened + d.day
                                        Lounge.saveAdvent(env, Advent.save(opened, year))
                                        Notice.show(d.item?.let { "Door ${d.day}: ${it.title}" } ?: "Door ${d.day}: a night off. Watch anything you like.")
                                    }
                                    else -> d.item?.let { nav.open(Page.Title(it.detailTarget, it.title)) }
                                }
                            }
                        }
                        repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdventDoorTile(door: AdventDoor, locked: Boolean, open: Boolean, today: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val env = LocalEnv.current
    val item = door.item
    // The door turns on its hinge: the face swaps at the half turn.
    val turn by animateFloatAsState(if (open) 180f else 0f, if (app.aurora.touch.design.LocalStill.current) tween(0) else androidx.compose.animation.core.spring(dampingRatio = 0.82f, stiffness = 90f, visibilityThreshold = 0.5f), label = "door")
    val poster = item?.posterUrl ?: item?.seriesPosterUrl
    val spoken = when { locked -> "Door ${door.day}, locked"; !open -> "Door ${door.day}, ready to open"; item == null -> "Door ${door.day}, a night off"; else -> "Door ${door.day}, ${item.title}" }
    Box(
        modifier.aspectRatio(2f / 3f).graphicsLayer { rotationY = if (turn <= 90f) turn else turn - 180f; cameraDistance = 14f * density }
            .clip(RoundedCornerShape(G.rSmall)).tap(spoken, null, onClick),
    ) {
        if (turn > 90f) {
            if (poster != null) Art(env.catalog.imageUrl(poster), item?.title.orEmpty(), Modifier.fillMaxSize())
            else Box(Modifier.fillMaxSize().background(Color(0xFF16283D)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.snowflake, null, Modifier.size(22.dp), tint = Color(0xFF9FC4E8))
                    Gap(h = 4.dp)
                    T(item?.title ?: "A night off", Type.caption, Modifier.padding(horizontal = 4.dp), color = G.inkDim, maxLines = 3, align = TextAlign.Center)
                }
            }
            Box(Modifier.align(Alignment.TopStart).padding(4.dp).size(20.dp).background(Color(0xD9101012), CircleShape), contentAlignment = Alignment.Center) {
                T("${door.day}", Type.caption, color = G.ink, maxLines = 1)
            }
        } else if (locked) {
            Box(Modifier.fillMaxSize().background(Color(0xFF13202F)))
            MarqueeText("${door.day}", 40.sp, Modifier.align(Alignment.Center), color = Color(0xFF55677B))
            Icon(Icons.lock, null, Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp).size(12.dp), tint = Color(0xFF55677B))
        } else {
            val red = door.day % 2 == 1
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(if (red) listOf(Color(0xFFA32222), Color(0xFF6B1217)) else listOf(Color(0xFF1F6B45), Color(0xFF12442C)))))
            Box(Modifier.fillMaxSize().padding(4.dp).border(1.dp, Gold.copy(alpha = 0.65f), RoundedCornerShape(G.rSmall)))
            MarqueeText("${door.day}", 40.sp, Modifier.align(Alignment.Center), color = Color(0xFFFFF3D6))
            if (today) T("TODAY", Type.caption, Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp), color = Gold, maxLines = 1)
        }
    }
}

// ---- Your year ----

private val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
private val WEEKDAYS = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
private fun plural(n: Int, one: String, many: String = one + "s") = if (n == 1) "1 $one" else "$n $many"
private fun oneDecimal(d: Double): String = (d * 10).roundToInt().let { "${it / 10}.${it % 10}" }
private fun Item.wide(): String? = backdropUrl ?: seriesBackdropUrl
private fun Item.tall(): String? = posterUrl ?: seriesPosterUrl

/** One card of the year: a colour, a picture behind, the words a screen reader says, and what it shows. */
private class YearCard(val tint: Color, val art: String?, val spoken: String, /** The opening: the year's posters are the page, and its number stands on their foot. */ val wall: List<Item> = emptyList(), val content: @Composable ColumnScope.() -> Unit)

@Composable
private fun YearPage(width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val load = rememberLoad(Lounge.key(env)) { Lounge.history(env) }
    val day0 = today()
    SkyBox { Arrive(load.state, { it::class }) { l ->
        when (l) {
            Load.Waiting -> Headed("Your year") { Waiting() }
            is Load.Failed -> Headed("Your year") { Problem(l.message, onRetry = load::retry) }
            is Load.Done -> {
                val zone = Lounge.zone()
                val years = remember(l.value) { plays(l.value, zone).map { it.at.year }.distinct().sorted() }
                // In January the year just ended is the one to look back on.
                var year by remember { mutableIntStateOf(if (day0.month.ordinal == 0 && (day0.year - 1) in years) day0.year - 1 else day0.year) }
                var at by remember { mutableIntStateOf(0) }
                val review = remember(l.value, year) { YearReview.build(l.value, year, zone) }
                val name = env.store.profile?.name.orEmpty()
                val cards = yearCards(review, name, year == day0.year, isWide(width), G.tints)
                val i = at.coerceIn(0, cards.lastIndex)
                val card = cards[i]
                val still = LocalStill.current
                // Where the words of each card begin: its pictures end there.
                val tops = remember { androidx.compose.runtime.mutableStateMapOf<String, Float>() }
                Box(Modifier.fillMaxSize()) {
                    androidx.compose.animation.Crossfade(card, animationSpec = Motion.page(still), label = "ground") { c -> YearGround(c) { tops[c.spoken] } }
                    Headed("Your year", foot = { Column {
                        if (years.size > 1 || year != day0.year) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            (years + day0.year).distinct().sortedDescending().forEach { y -> Chip("$y", selected = y == year) { year = y; at = 0 } }
                        }
                        Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(G.gutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (i > 0) PillButton("Back", Icons.back, onClick = { at = i - 1 })
                            Spacer(Modifier.weight(1f))
                            if (i < cards.lastIndex) PillButton("Next", Icons.arrowRight, primary = true, onClick = { at = i + 1 })
                            else PillButton("Your badges", Icons.crown, primary = true, onClick = { nav.open(Page.Lounge("badges")) })
                        }
                    } }) { Column(Modifier.fillMaxSize()) {
                        // One segment for each card, as on a story.
                        Row(Modifier.fillMaxWidth().padding(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            cards.indices.forEach { n -> Box(Modifier.weight(1f).height(3.dp).background(if (n <= i) Color.White else Color(0x40FFFFFF), RoundedCornerShape(G.rSmall))) }
                        }
                        Column(
                            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = G.gutter, end = G.gutter, top = if (windowHigh() < 480) 8.dp else 24.dp, bottom = if (windowHigh() < 480) 8.dp else if (app.aurora.touch.design.LocalRoomy.current) 48.dp else 24.dp)
                                .semantics { contentDescription = card.spoken; liveRegion = LiveRegionMode.Polite },
                            // Every page of the year says its number at the foot, on its films.
                            verticalArrangement = Arrangement.Bottom,
                        ) { Column(Modifier.fillMaxWidth(if (isWide(width) && windowHigh() >= 480) YEAR_WORDS else 1f).onGloballyPositioned { tops[card.spoken] = it.positionInRoot().y }) { card.content(this) } }
                    } }
                }
            }
        }
    } }
}

/** A figure with what it means under it, and what bears it out: a chart below, or beside it where the window is low. */
@Composable
private fun ColumnScope.Told(figure: String, means: String, share: Float, chart: @Composable ColumnScope.() -> Unit) {
    if (windowHigh() < 480) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(32.dp), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) { Figure(figure); T(means, Type.headline, color = Color.White) }
        Column(Modifier.weight(1f), content = chart)
    } else { Figure(figure, share); T(means, Type.headline, color = Color.White); Gap(h = 16.dp); chart() }
}

/** The size in sp at which words that are [at] px wide in 84 sp run across [room] px, as long as they stand no higher than [high] px. [sp] is how many px one sp is. */
internal fun figureSp(at: Float, room: Float, high: Float, sp: Float): Float = minOf(84f * room / at.coerceAtLeast(1f), high / sp)

/** The number or the name a page is about, across the width of it: one line where it stands at 84 sp or more, else a line for each word. */
@Composable
private fun Figure(text: String, share: Float = 0.36f) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val pen = rememberTextMeasurer()
    val d = androidx.compose.ui.platform.LocalDensity.current
    val style = Type.number
    val room = constraints.maxWidth.toFloat()
    val high = with(d) { (windowHigh() * share).dp.toPx() }
    val (words, size) = remember(text, room, high, style, d) {
        val sp = with(d) { style.fontSize.toPx() } / 84f
        fun wide(w: String) = pen.measure(w, style, softWrap = false, maxLines = 1).size.width + 1f
        val one = figureSp(wide(text), room, high, sp)
        if (one >= 84f || ' ' !in text) listOf(text) to one
        else text.split(' ').let { all -> all to figureSp(all.maxOf(::wide), room, high / all.size * 1.4f, sp) }
    }
    // Set tight, and without the room a line keeps for tails where the word has none: the words under it belong to it.
    val tails = words.last().any { it in "gjpqy" }
    androidx.compose.foundation.text.BasicText(words.joinToString("\n"), Modifier.layout { m, c ->
        val p = m.measure(c); val cut = (size.sp.toPx() * if (tails) 0.02f else 0.14f).roundToInt()
        layout(p.width, p.height - cut) { p.place(0, 0) }
    }, style = style.copy(color = Color.White, fontSize = size.sp, lineHeight = size.sp, shadow = androidx.compose.ui.graphics.Shadow(Color(0x99000000), blurRadius = 16f)), softWrap = false)
}

/** Bars across the page, the longest full width: genres and decades. */
@Composable
private fun Bars(rows: List<Pair<String, Int>>, tint: Color) {
    val most = rows.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEachIndexed { n, (label, count) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                T(label, Type.label, Modifier.width(120.dp), maxLines = 1, color = if (n == 0) G.ink else G.inkDim)
                Box(Modifier.weight(1f)) {
                    Box(Modifier.fillMaxWidth((count.toFloat() / most).coerceAtLeast(0.03f)).height(16.dp).background(if (n == 0) tint else Color(0x59FFFFFF), RoundedCornerShape(G.rSmall)))
                }
                Gap(w = 8.dp)
                T("$count", Type.label)
            }
        }
    }
}

/** Twelve columns, January to December, the busiest lit. */
@Composable
private fun MonthChart(months: List<Int>, tint: Color) {
    val most = months.max().coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().height(130.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
        months.forEachIndexed { m, n ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                // A column stays slim on a wide page: a bar as broad as it is high says nothing more.
                if (n > 0) T("$n", Type.caption, color = G.ink)
                Box(Modifier.widthIn(max = 24.dp).fillMaxWidth().height(90.dp * (n.toFloat() / most).coerceAtLeast(0.02f)).background(if (n == most && n > 0) tint else Color(0x59FFFFFF), RoundedCornerShape(G.rSmall)))
                Gap(h = 4.dp)
                T(MONTHS[m].take(1), Type.caption)
            }
        }
    }
}

@Composable
private fun Remembered(label: String, item: Item, note: String, tint: Color, modifier: Modifier) {
    val env = LocalEnv.current
    Column(modifier) {
        Art(env.catalog.imageUrl(item.tall()), item.title, Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(G.rSmall)))
        Gap(h = 8.dp)
        T(label, Type.label, color = Color.White)
        T(item.title, Type.label, maxLines = 2)
        T(note, Type.caption, color = G.inkDim, maxLines = 1)
    }
}

/** The cards for one year, as on the TV. A card with nothing to say is left out. */
private fun yearCards(r: YearReview, name: String, running: Boolean, wide: Boolean, tints: List<Color>): List<YearCard> {
    val whose = if (name.isBlank()) "Your" else app.aurora.silo.look.whose(name)
    if (r.empty) return listOf(YearCard(tints[0], null, "Nothing watched in ${r.year} yet.") {
        Figure("${r.year}")
        T(if (running) "Nothing watched yet this year. Play something and this page starts to fill." else "Nothing in your watch history for ${r.year}.", Type.title, color = Color.White)
    })
    val out = ArrayList<YearCard>()
    val posters = r.wall.filter { it.tall() != null }.distinctBy { it.tall() }
    /** A page stands on the posters of the films it speaks of; where they are too few for a wall, on one picture. */
    fun card(films: List<Item>, art: String?, spoken: String, content: @Composable ColumnScope.(Color) -> Unit) {
        val tint = tints[out.size % tints.size]
        out += YearCard(tint, art ?: posters.firstNotNullOfOrNull { it.wide() }, spoken, films.takeIf { it.size >= 3 }.orEmpty()) { content(tint) }
    }
    val span = listOfNotNull(r.first, r.latest.takeIf { it?.id != r.first?.id })
    // The year is said once, as large as the page lets it be, on the films themselves.
    card(posters, null, "$whose ${r.year}. ${plural(r.titles, "title")}.") {
        Figure("${r.year}")
        T(plural(r.titles, "title") + (if (running) " so far" else "") + (if (span.size == 2) ", from ${span[0].title} to ${span[1].title}." else "."), Type.title, color = Color.White, maxLines = 3)
    }
    // One number to a page: what was watched, then how long it took.
    if (r.films > 0) card(posters.filter { !it.isSeries && !it.isEpisode }, r.first?.wide(), "${plural(r.films, "film")}.") {
        Figure("${r.films}")
        T(if (r.films == 1) "film watched" else "films watched", Type.headline, color = Color.White)
        r.best?.takeIf { !it.isSeries && !it.isEpisode }?.let { b -> (b.ratingImdb ?: b.ratingTmdb)?.let { T("The best scored: ${b.title}, ${oneDecimal(it)} out of 10.", Type.title, color = Color.White, maxLines = 2) } }
    }
    if (r.series > 0) card(posters.filter { it.isSeries || it.isEpisode }, r.latest?.wide(), "${r.series} series.") {
        Figure("${r.series}")
        T("series followed", Type.headline, color = Color.White)
    }
    if (r.filmHours > 0) card(emptyList(), r.longest?.wide(), "${plural(r.filmHours, "hour")} of film.") {
        Figure("${r.filmHours}")
        T(if (r.filmHours == 1) "hour of film" else "hours of film", Type.headline, color = Color.White)
        if (r.filmHours >= 48) T("${oneDecimal(r.filmHours / 24.0)} days end to end.", Type.title, color = Color.White)
        r.longest?.let { l -> minutes(l)?.let { T("The longest sit: ${l.title}, $it.", Type.title, color = Color.White, maxLines = 2) } }
    }
    if (r.genres.isNotEmpty()) card(posters.filter { r.genres.first().first in it.genres }, r.best?.wide(), "Your genre of the year: ${r.genres.first().first}.") { tint ->
        Told(r.genres.first().first, "your genre of the year", 0.28f) { Bars(if (windowHigh() < 480) r.genres.take(4) else r.genres, tint) }
    }
    r.busiestMonth?.let { m ->
        val day = r.busiestWeekday?.let { WEEKDAYS[it - 1] }
        val stamp = "${r.year}-${m.toString().padStart(2, '0')}"
        card(posters.filter { it.watch?.watchedAt?.startsWith(stamp) == true }, r.longest?.wide(), "Your busiest month: ${MONTHS[m - 1]}, ${plural(r.months[m - 1], "title")}.") { tint ->
            Told(MONTHS[m - 1], "your busiest month", 0.26f) { if (r.months.count { it > 0 } > 1) MonthChart(r.months, tint) }
            if (day != null) T("${day}s were your day: ${plural(r.weekdays[r.busiestWeekday!! - 1], "title")}.", Type.title, Modifier.padding(top = 12.dp), color = Color.White)
        }
    }
    if (r.decades.isNotEmpty()) card(posters.filter { i -> i.year?.let { it / 10 * 10 } == r.decades.first().first }, r.oldest?.wide(), "Your favourite era: the ${r.decades.first().first}s.") { tint ->
        Told("${r.decades.first().first}s", "your favourite era", 0.26f) { Bars(r.decades.take(if (windowHigh() < 480) 3 else 5).sortedByDescending { it.first }.map { "${it.first}s" to it.second }, tint) }
        r.oldest?.let { T("The oldest thing you watched: ${it.title} (${it.year}).", Type.title, Modifier.padding(top = 12.dp), color = Color.White, maxLines = 2) }
    }
    val three = listOfNotNull(
        r.first?.let { Triple("First of the year", it, it.year?.toString().orEmpty()) },
        r.longest?.let { Triple("Longest sit", it, minutes(it).orEmpty()) },
        r.best?.let { Triple("Best scored", it, (it.ratingImdb ?: it.ratingTmdb)?.let { s -> oneDecimal(s) + " out of 10" }.orEmpty()) },
    ).distinctBy { it.second.id }
    if (three.size >= 2) card(emptyList(), three.last().second.wide(), "To remember: " + three.joinToString(", ") { "${it.first}, ${it.second.title}" } + ".") { tint ->
        T(if (three.size == 3) "Three to remember" else "Two to remember", Type.page, color = Color.White)
        Gap(h = 12.dp)
        Row(Modifier.widthIn(max = if (wide) (windowHigh() * 0.9f).dp else 560.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            three.forEach { (label, item, note) -> Remembered(label, item, note, tint, Modifier.weight(1f)) }
        }
    }
    card(emptyList(), r.latest?.wide(), "${plural(r.activeDays, "day")} with something on" + (if (r.streak > 1) ", ${r.streak} days in a row at best." else ".")) {
        Figure("${r.activeDays}")
        T(if (r.activeDays == 1) "day with something on" else "days with something on", Type.headline, color = Color.White)
        val more = listOfNotNull(
            if (r.streak > 1) "${r.streak} days in a row at best" else null,
            if (r.lateNights > 0) plural(r.lateNights, "late night") else null,
            if (r.countries > 1) "films from ${r.countries} countries" else null,
        )
        if (more.isNotEmpty()) T(more.joinToString(", ").replaceFirstChar { it.uppercase() } + ".", Type.title, color = Color.White)
        r.bigDay?.let { (d, n) -> T("Your biggest day: ${d.day} ${MONTHS[d.month.ordinal]}, ${plural(n, "title")}.", Type.title, color = Color.White) }
    }
    card(posters.reversed(), null, if (running) "${r.year} so far." else "That was ${r.year}.") {
        T(if (running) "${r.year} so far" else "That was ${r.year}", Type.display, color = Color.White, maxLines = 2, shadow = true)
        T(plural(r.titles, "title") + " down. See what they earned you.", Type.title, color = Color.White)
    }
    return out
}

/** How much of a tablet's width the words of the year have. Its pictures have the rest, and run a little in under them. */
private const val YEAR_WORDS = 0.46f

/** The ground of a card of the year. Its pictures fill the page down to the first word and melt there: no number stands on a face, and no film's name behind a word. */
@Composable
private fun YearGround(c: YearCard, words: () -> Float?) {
    val env = LocalEnv.current
    val night = Color(0xFF101012)
    // A phone on its side has little height: its pictures end higher, and nearer the figure.
    val low = windowHigh() < 480
    Box(Modifier.fillMaxSize().background(night).background(Brush.verticalGradient(0f to c.tint.copy(alpha = 0.10f), 0.6f to c.tint.copy(alpha = 0.16f), 1f to c.tint.copy(alpha = 0.04f))).clearAndSetSemantics {}) {
        var from by remember { mutableStateOf(0f) }
        // A tablet's page is wide: the pictures have its free side from top to foot, and the words the other.
        val aside = isWide(windowWide()) && !low
        if (aside) Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(1f - YEAR_WORDS + 0.10f).graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.10f to Color.Black.copy(alpha = 0.10f), 0.36f to Color.Black), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
            // Its foot goes down a little under the buttons.
            drawRect(Brush.verticalGradient(0.72f to Color.Black, 1f to Color.Black.copy(alpha = 0.30f)), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
        }) {
            if (c.wall.isNotEmpty()) YearWall(c.wall)
            else c.art?.let { app.aurora.touch.design.HeroArt(env.catalog.imageUrl(it), "", Modifier.fillMaxSize(), androidx.compose.ui.geometry.Rect(0.5f, 0.24f, 0.74f, 0.6f), app.aurora.touch.design.Melt(), grey = G.mono) }
        } else Box(Modifier.fillMaxWidth().onGloballyPositioned { from = it.positionInRoot().y }.layout { m, lim ->
            // Before the words have been measured, and where they begin high up, the pictures keep half the page.
            val high = (words()?.let { it - from + (if (low) 8.dp else 40.dp).toPx() } ?: (lim.maxHeight * 0.55f)).roundToInt().coerceIn((lim.maxHeight * (if (low) 0.34f else 0.42f)).roundToInt(), lim.maxHeight)
            val p = m.measure(lim.copy(minHeight = high, maxHeight = high)); layout(p.width, p.height) { p.place(0, 0) }
        }.graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            drawRect(Brush.verticalGradient(0f to Color.Black, 0.5f to Color.Black.copy(alpha = 0.55f), 1f to Color.Transparent, startY = size.height * 0.62f, endY = size.height), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
        }) {
            if (c.wall.isNotEmpty()) YearWall(c.wall)
            else c.art?.let { app.aurora.touch.design.HeroArt(env.catalog.imageUrl(it), "", Modifier.fillMaxSize(), androidx.compose.ui.geometry.Rect(0.3f, 0.24f, 0.7f, 0.6f), app.aurora.touch.design.Melt(), grey = G.mono) }
        }
        // A shade for the clock, the name of the page and its bar.
        Box(Modifier.fillMaxWidth().height(160.dp).background(Brush.verticalGradient(0f to Color(0xB3101012), 0.5f to Color(0x59101012), 1f to Color.Transparent)))
    }
}

/**
 * How many pictures stand in each row of a wall of [n] pictures, [w] by [h]: each of them once, all of the wall covered, the
 * shorter rows first, and every one as near to a film's own shape as it goes. None is less than [least] wide.
 */
internal fun wallRows(n: Int, w: Float, h: Float, least: Float): List<Int> {
    if (n <= 0 || w <= 0f || h <= 0f) return emptyList()
    fun split(m: Int, rows: Int) = List(rows) { m / rows + if (it >= rows - m % rows) 1 else 0 }
    fun off(rows: List<Int>): Float { val high = h / rows.size; return rows.maxOf { val a = w / it / high / (16f / 9f); if (a > 1f) a else 1f / a } }
    return (1..n).flatMap { m -> (1..m).map { split(m, it) } }.filter { r -> r.size == 1 && r[0] == 1 || w / r.max() >= least }
        // One more picture is worth a little cropping.
        .minBy { off(it) - 0.12f * it.sum() }
}

/** The year as a wall: the pictures of its films from edge to edge. They are the films' pictures, not their posters, whose lettering would stand among the page's own. */
@Composable
private fun YearWall(items: List<Item>) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val env = LocalEnv.current
    val all = remember(items) { items.filter { it.wide() != null }.distinctBy { it.wide() } }
    val rows = remember(all.size, maxWidth) { wallRows(all.size, maxWidth.value, maxHeight.value, if (isWide(maxWidth.value.toInt())) 240f else 150f) }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        var next = 0
        rows.forEach { n ->
            val row = all.subList(next, next + n); next += n
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { app.aurora.touch.design.HeroArt(env.catalog.imageUrl(it.wide()), "", Modifier.weight(1f).fillMaxHeight().clipToBounds(), androidx.compose.ui.geometry.Rect(0.3f, 0.24f, 0.7f, 0.7f), app.aurora.touch.design.Melt(), grey = G.mono) }
            }
        }
    }
}

// ---- Badges ----

/** The drawing for a badge's icon name. */
private fun badgeIcon(name: String): ImageVector = when (name) {
    "play" -> Icons.play; "film" -> Icons.film; "star" -> Icons.star; "tv" -> Icons.tv
    "grid" -> Icons.grid; "clock" -> Icons.clock; "reel" -> Icons.reel; "globe" -> Icons.globe
    "subtitles" -> Icons.subtitles; "bolt" -> Icons.bolt; "calendar" -> Icons.calendar; "moon" -> Icons.moon
    "thumb" -> Icons.thumbUp; "flag" -> Icons.flag; "trophy" -> Icons.trophy; "crown" -> Icons.crown
    "gift" -> Icons.gift; else -> Icons.star
}

@Composable
private fun BadgesPage(width: Int) {
    val env = LocalEnv.current
    val load = rememberLoad(Lounge.key(env)) { Badges.all(Lounge.badgeFacts(env), Lounge.zone()) }
    val done = (load.state as? Load.Done)?.value
    LoungePage("Badges", done?.let { b -> b.count { it.earned }.let { e -> "$e of ${b.size} earned" + if (e == b.size) ". A full set." else "" } }, Color(0xFFF2C94C)) {
        Answer(load) { all ->
            // The one nearest to being earned opens the page, with what it still asks for; the rest are an even set.
            // A tablet has room for the three nearest side by side.
            val near = nearestBadges(all, if (width >= 840) 3 else if (isWide(width)) 2 else 1)
            if (near.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) { near.forEach { NextBadge(it, Modifier.weight(1f).fillMaxHeight()) } }
                Gap(h = 8.dp)
            }
            val rest = all - near.toSet()
            val large = androidx.compose.ui.platform.LocalDensity.current.fontScale >= PLAIN
            val across = badgeColumns(rest.size, if (large) (width / 180).coerceIn(2, 6) else if (width >= 840) 8 else if (isWide(width)) 6 else if (width >= 400) 4 else 3)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rest.chunked(across).forEach { row ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { b -> BadgeCell(b, G.accent, isWide(width), Modifier.weight(1f).fillMaxHeight()) }
                        repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

/** The [n] badges furthest along that are not earned yet, the nearest first. None that has not been begun. */
internal fun nearestBadges(all: List<Badge>, n: Int): List<Badge> = all.filter { !it.earned && it.progress > 0f }.sortedByDescending { it.progress }.take(n)

/** The columns, [most] at most and two fewer at least, that leave the fewest gaps in the last row of [n] badges. */
internal fun badgeColumns(n: Int, most: Int): Int = (most downTo maxOf(2, most - 2)).minBy { (it - n % it) % it }

/** What to do for the next badge: its mark large, its name, and how far along the profile is. */
@Composable
private fun NextBadge(b: Badge, modifier: Modifier) = Row(
    modifier.clip(RoundedCornerShape(G.rPanel)).background(G.surface).semantics(mergeDescendants = true) {}.padding(16.dp),
    // From the top: side by side, the same line of each stands at one height, however many lines another has.
    verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(16.dp),
) {
    BadgeMark(b, G.accent, 96.dp)
    Column(Modifier.weight(1f)) {
        T("Nearly yours", Type.label, color = G.inkDim)
        T(b.name, Type.sheet, Modifier.semantics { heading() }, maxLines = 2)
        Gap(h = 4.dp)
        T(b.how, Type.body, maxLines = 3)
        b.count?.let { T(it, Type.label, Modifier.padding(top = 4.dp)) }
    }
}

/** A badge's mark: whole and lit once earned, else a ring that says how far along. */
@Composable
private fun BadgeMark(b: Badge, tint: Color, size: androidx.compose.ui.unit.Dp) {
    val rest = G.fill(0.15f)
    val off = G.surfaceHi
    // Colour is for a badge that is earned; the way to it is counted in ink.
    val way = G.ink.copy(alpha = 0.82f)
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 4.dp.toPx()
            val inset = Offset(w / 2, w / 2)
            val arc = Size(this.size.width - w, this.size.height - w)
            if (b.earned) {
                drawCircle(tint, this.size.minDimension / 2 - w)
                drawCircle(tint.copy(alpha = 0.45f), this.size.minDimension / 2 - w / 2, style = Stroke(w))
            } else {
                drawCircle(off, this.size.minDimension / 2 - w)
                drawArc(rest, 0f, 360f, false, inset, arc, style = Stroke(w))
                // How far along, clockwise from the top.
                if (b.progress > 0f) drawArc(way, -90f, 360f * b.progress, false, inset, arc, style = Stroke(w, cap = StrokeCap.Round))
            }
        }
        Icon(badgeIcon(b.icon), null, Modifier.size(size * 0.4f), tint = if (b.earned) G.on(tint) else G.muted)
    }
}

@Composable
private fun BadgeCell(b: Badge, tint: Color, large: Boolean, modifier: Modifier) {
    val state = if (b.earned) "earned" else b.count ?: "not yet earned"
    Column(
        modifier.clip(RoundedCornerShape(G.rCard)).background(if (b.earned) tint.copy(alpha = 0.16f).compositeOver(G.surface) else G.surface)
            .tap("${b.name}, $state. ${b.how}", null) { Notice.show(if (b.earned) "${b.name}: earned." else "${b.name}: ${b.how.replaceFirstChar { it.lowercase() }}.") }
            .padding(vertical = if (large) 24.dp else 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BadgeMark(b, tint, if (large) 80.dp else 54.dp)
        Gap(h = 8.dp)
        // Every tile holds two lines of name, so all rows are of one height.
        T(b.name, Type.label, maxLines = 2, minLines = 2, align = TextAlign.Center, color = if (b.earned) G.ink else G.inkDim)
        T(if (b.earned) "Earned" else b.count ?: "Not yet", Type.caption, maxLines = 1, color = if (b.earned) G.inkDim else G.muted)
    }
}

// ---- Can't decide? ----

/** Where a Watch Tonight pick came from, in words. */
private fun pickReason(item: Item, cold: Boolean): String = when (item.watchTonightSource) {
    "continue_watching" -> "You started this"
    "next_up" -> "Next episode for you"
    else -> if (cold) "Popular on your server" else "Picked for your taste"
}

/**
 * One title at a time from Silo's Watch Tonight picks, as on the TV. For you mixes what you
 * started with taste picks; Pick up again keeps to what you began. Next pick moves on.
 */
@Composable
private fun TonightPage(width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf("discover") }
    val deck = remember { mutableStateListOf<Item>() }
    val passed = remember { mutableStateListOf<String>() }
    var at by remember { mutableIntStateOf(0) }
    var cold by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(true) }
    var state by remember { mutableStateOf<Load<Unit>>(Load.Waiting) }
    suspend fun fill() {
        runCatching { env.catalog.watchTonightCards(mode, passed.toList() + deck.map { it.id }) }
            .onSuccess { page ->
                cold = page.isCold; more = page.hasMore
                if (page.pagingLimited) passed.clear()
                deck += page.items.filter { n -> deck.none { it.id == n.id } }
                state = Load.Done(Unit)
            }
            .onFailure { if (deck.isEmpty()) state = Load.Failed(failureText(it)) }
    }
    LaunchedEffect(mode, Lounge.key(env)) { deck.clear(); passed.clear(); at = 0; state = Load.Waiting; fill() }
    val pick = deck.getOrNull(at)
    LoungePage("Can't Decide?", "One pick at a time, in your taste.", G.accent) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTab("For you", mode == "discover") { mode = "discover" }
            SectionTab("Pick up again", mode == "continue") { mode = "continue" }
        }
        Gap(h = 16.dp)
        Arrive(state, { it::class }) { s -> Column(Modifier.fillMaxWidth()) { when (s) {
            Load.Waiting -> Centred { Waiting(Modifier.height(120.dp)) }
            is Load.Failed -> Problem(s.message, onRetry = { scope.launch { state = Load.Waiting; fill() } })
            is Load.Done -> if (pick == null) EmptyNote("That's every pick for now", if (mode == "continue") "Nothing is in progress. Try For you." else "You've passed on everything Silo had in mind. Come back later or start again.")
            else {
                val picture: @Composable (Modifier) -> Unit = { m -> Art(env.catalog.imageUrl(if (pick.isEpisode) pick.seriesBackdropUrl ?: pick.backdropUrl else pick.backdropUrl), pick.title, m.aspectRatio(16f / 9f).clip(RoundedCornerShape(G.rPanel))) }
                val words: @Composable (Modifier) -> Unit = { m -> Column(m) {
                T(pickReason(pick, cold), Type.label, color = G.inkDim)
                T(pick.title, Type.headline, maxLines = 2)
                MetaLine(pick)
                RatingsStrip(pick, Modifier.padding(top = 8.dp), max = 3)
                (pick.overview ?: pick.tagline)?.takeIf { it.isNotBlank() }?.let { Gap(h = 8.dp); T(it, Type.body, maxLines = 4) }
                Gap(h = 12.dp)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton(if (pick.progress != null) "Resume" else "Play", Icons.play, primary = true, onClick = { env.start(pick, PlayRequest(pick.playTarget)) })
                    PillButton("Next pick", Icons.next, onClick = {
                        passed += pick.id
                        at++
                        // Keep three picks ahead so Next never waits.
                        if (more && deck.size - at < 3) scope.launch { fill() }
                    })
                    PillButton("More info", Icons.info, onClick = { nav.open(Page.Title(pick.detailTarget, pick.title)) })
                }
                Gap(h = 8.dp)
                T("${at + 1} of ${deck.size}${if (more) "+" else ""}", Type.caption, color = G.inkDim)
                } }
                if (width >= 840) Row { picture(Modifier.weight(3f)); Gap(w = 24.dp); words(Modifier.weight(2f)) }
                else { picture(Modifier.fillMaxWidth()); Gap(h = 12.dp); words(Modifier.fillMaxWidth()) }
            }
        } } }
    }
}
