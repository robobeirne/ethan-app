package app.aurora.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.Item
import app.aurora.silo.lounge.Ladder
import app.aurora.silo.lounge.Ranked
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.EmptySpot
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.FocusTrail
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.Undo
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import app.aurora.tv.ui.theme.tint as asShown
import android.view.KeyEvent as AKey

internal val DuelTint = Color(0xFFFFA36B)

/** The two on the table, kept while the app runs so a look at the list and back finds the same question. */
internal object DuelsKept {
    var key: String? = null
    var pair by mutableStateOf<Pair<Item, Item>?>(null)
    /** Tests fix the draw. */
    var random: kotlin.random.Random = kotlin.random.Random.Default
    /** Tests start from nothing. */
    fun forget() { key = null; pair = null; random = kotlin.random.Random.Default }
}

/**
 * Poster duels: two films the profile has watched, and one question. Left and right pick the better one. Every answer moves
 * the two on a ladder of ratings, kept on this TV for the profile, and after twenty duels the ladder shows as "Your top 50".
 */
@Composable
fun DuelsScreen() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val s = graph.settings
    val series = s.duelSeries
    val key = "${graph.demo}|${graph.store.profile?.id}|$series|${graph.homeTick}|${PassportKept.marks}"
    val loader = rememberLoader(key) { Ladder.pool(graph.catalog, series) }
    val ladder = remember(s.duelLadder) { Ladder.decode(s.duelLadder) }
    var list by rememberSaveable { mutableStateOf(false) }
    val stage = remember { FocusRequester() }
    val topChip = remember { FocusRequester() }
    val firstRank = remember { FocusRequester() }
    val cant = remember { FocusRequester() }

    app.aurora.tv.ui.theme.SkyBox(follow = true) {
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(DuelTint.copy(alpha = 0.16f), Color.Transparent), center = Offset(960f, 0f), radius = 1100f)))
        when (val l = loader.load) {
            Load.Loading -> Centered { Spinner(36.dp) }
            is Load.Failed -> Centered { ErrorPanel(l.error, { loader.retry() }) }
            is Load.Ready -> {
                val pool = l.value
                // The question stands until it is answered; a new pool or a new ladder asks the next.
                if (DuelsKept.key != key || DuelsKept.pair?.let { p -> pool.none { it.id == p.first.id } || pool.none { it.id == p.second.id } } == true) { DuelsKept.key = key; DuelsKept.pair = null }
                val pair = DuelsKept.pair ?: ladder.pair(pool, DuelsKept.random)?.also { DuelsKept.pair = it }
                fun settle(next: Ladder, said: String) {
                    val before = s.duelLadder; val asked = DuelsKept.pair
                    s.duelLadder = next.encode()
                    DuelsKept.pair = null
                    Undo.after(said) { s.duelLadder = before; DuelsKept.pair = asked; Toast.show("Undone") }
                }
                when {
                    pool.size < 2 -> EmptySpot("Not enough watched films", "Poster Duels needs two films this profile has finished. Watch a little more and come back.", Icons.film)
                    list -> {
                        BackHandler(enabled = FocusTrail.panels == 0) { list = false }
                        TopList(ladder.top(pool), firstRank) { nav.go(Route.Details(it.detailTarget)) }
                        LaunchedEffect(Unit) { firstRank.focusSoon() }
                    }
                    else -> Column(Modifier.fillMaxSize().padding(start = G.contentX, end = G.safeX, top = G.safeTop + 8.dp)) {
                        MarqueeText("Poster Duels", 40.sp)
                        T(if (pair == null) "That was every pair for now." else "Which was better?", Type.title, color = G.asShown(DuelTint), maxLines = 1)
                        Gap(h = 8.dp)
                        if (pair != null) {
                            val (a, b) = pair
                            Focusable({ Toast.show("Left or right picks the better one.") }, Modifier.fillMaxWidth().height(328.dp).focusProperties { down = cant }.onPreviewKeyEvent { ev ->
                                val won = when (ev.key.nativeKeyCode) { AKey.KEYCODE_DPAD_LEFT -> a; AKey.KEYCODE_DPAD_RIGHT -> b; else -> return@onPreviewKeyEvent false }
                                // One press, one duel: a key held down settles nothing more.
                                if (ev.type == KeyEventType.KeyDown && ev.nativeKeyEvent.repeatCount == 0) settle(ladder.won(won.id, if (won === a) b.id else a.id), "${won.title} won")
                                true
                            }, shape = RoundedCornerShape(G.rCard), scale = 1f, focusRequester = stage, label = "Which was better? Left for ${a.title}, right for ${b.title}.") { f ->
                                Crossfade(pair, animationSpec = tween(G.normal), label = "duel") { (x, y) ->
                                    Row(Modifier.fillMaxSize().background(if (f) G.fill(0.14f) else G.fill(0.06f)).padding(12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                        Side(x, 3)
                                        MarqueeText("or", 28.sp, Modifier.width(88.dp), color = G.asShown(DuelTint), align = TextAlign.Center)
                                        Side(y, 1)
                                    }
                                }
                            }
                        } else {
                            Box(Modifier.fillMaxWidth().height(328.dp), contentAlignment = Alignment.CenterStart) {
                                T("Every pair has met, and no two meet twice in a row. Finish another film, or let series join in, and the duels go on.", Type.body, Modifier.width(520.dp))
                            }
                        }
                        Gap(h = 12.dp)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (pair != null) Chip("Can’t say", focusRequester = cant) { settle(ladder.passed(pair.first.id, pair.second.id), "Passed") }
                            if (ladder.ranked) Chip("Your top ${Ladder.TOP}", icon = Icons.trophy, focusRequester = topChip) { list = true }
                            Chip("Series too", selected = series) { s.duelSeries = !series }
                            Gap(w = 8.dp)
                            T(when {
                                ladder.ranked -> duelsSaid(ladder.duels)
                                else -> "${duelsSaid(ladder.duels)}. Your top ${Ladder.TOP} shows after ${Ladder.ENOUGH}."
                            }, Type.caption, maxLines = 1)
                        }
                    }
                }
                // Each new question takes the remote: left and right answer it.
                if (!list && pool.size >= 2) LaunchedEffect(pair?.let { it.first.id to it.second.id }, list) { if (pair != null) stage.focusSoon() else topChip.focusSoon() }
            }
        }
    }
}

private fun duelsSaid(n: Int) = if (n == 1) "1 duel so far" else "$n duels so far"

/** One of the two: its poster with the arrow that picks it, and its name. */
@Composable
private fun Side(item: Item, arrow: Int) {
    Row(Modifier.width(348.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = if (arrow == 3) Arrangement.End else Arrangement.Start) {
        @Composable fun words() = Column(Modifier.width(132.dp), horizontalAlignment = if (arrow == 3) Alignment.End else Alignment.Start) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (arrow == 3) Arrow(3, G.ink)
                T(if (arrow == 3) "Left" else "Right", Type.label, maxLines = 1)
                if (arrow == 1) Arrow(1, G.ink)
            }
            Gap(h = 8.dp)
            T(item.title, Type.title, maxLines = 4, align = if (arrow == 3) TextAlign.End else TextAlign.Start)
            item.year?.let { T(it.toString(), Type.caption, maxLines = 1) }
        }
        if (arrow == 3) { words(); Gap(w = 16.dp) }
        Box(Modifier.size(200.dp, 300.dp).clip(RoundedCornerShape(G.rSmall)).background(G.artShade)) {
            Art(item.posterUrl ?: item.seriesPosterUrl, Modifier.fillMaxSize())
        }
        if (arrow == 1) { Gap(w = 16.dp); words() }
    }
}

/** "Your top 50": the ladder, best first, each place with how far it can be trusted. */
@Composable
private fun TopList(top: List<Ranked>, first: FocusRequester, open: (Item) -> Unit) {
    Column(Modifier.fillMaxSize().padding(start = G.contentX, end = G.safeX, top = G.safeTop + 8.dp)) {
        MarqueeText("Your top ${Ladder.TOP}", 40.sp)
        T("From your poster duels. A place settles as its film meets more rivals. Back returns to the duels.", Type.body, maxLines = 1)
        Gap(h = 12.dp)
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            top.forEach { r ->
                val sure = r.sure
                Focusable({ open(r.item) }, Modifier.width(640.dp).height(72.dp), shape = RoundedCornerShape(G.rCard), scale = 1.02f, fromLeft = true, focusRequester = if (r.place == 1) first else null,
                    label = "Number ${r.place}. ${r.item.title}." + if (sure.isEmpty()) "" else " $sure.") { f ->
                    Row(Modifier.fillMaxSize().background(if (f) G.fill(0.22f) else G.fill(0.08f)).padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        MarqueeText(r.place.toString(), 28.sp, Modifier.width(64.dp), color = if (r.place <= 3) G.asShown(DuelTint) else G.ink, align = TextAlign.Center)
                        Art(r.item.posterUrl ?: r.item.seriesPosterUrl, Modifier.width(48.dp).fillMaxHeight())
                        Gap(w = 16.dp)
                        Column(Modifier.weight(1f)) {
                            T(r.item.title, Type.label, maxLines = 1)
                            T(listOfNotNull(r.item.year?.toString(), if (r.rated.duels == 1) "1 duel" else "${r.rated.duels} duels").joinToString(" · "), Type.caption, maxLines = 1)
                        }
                        if (sure.isNotEmpty()) T(sure, Type.caption, color = G.inkDim, maxLines = 1)
                    }
                }
            }
        }
    }
}
