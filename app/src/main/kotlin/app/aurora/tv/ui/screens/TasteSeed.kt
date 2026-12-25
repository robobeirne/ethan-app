package app.aurora.tv.ui.screens

import app.aurora.silo.look.whose
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.silo.TasteProfile
import app.aurora.silo.discover.Taste
import app.aurora.tv.Graph
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.EmptyNote
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.launch

/** How many posters the picker asks the server for at a time. */
private const val PAGE = 28
private const val COLUMNS = 7

/** What the picker hands the taste page once it has saved. */
private class Saved(val taste: TasteProfile?, val picks: List<Item>, val fromServer: Boolean)

/**
 * The taste picker, the way the server's own apps do it: posters of well-known titles, OK
 * ticks the ones you love, and three or more start rows built from them. Ticks are ordinary
 * favourites in Silo, so the ones you already have arrive ticked and a tick you take away
 * is a favourite removed. More posters arrive as you move down. Done shows what was learned.
 */
@Composable
fun TasteSeedScreen() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val key = graph.store.profile?.id to graph.demo
    val shown = remember(key) { mutableStateListOf<Item>() }
    var cursor by remember(key) { mutableStateOf<String?>(null) }
    var more by remember(key) { mutableStateOf(false) }
    var fetching by remember(key) { mutableStateOf(false) }
    var before by remember(key) { mutableStateOf(setOf<String>()) }
    var picked by remember(key) { mutableStateOf(listOf<String>()) }
    var saving by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf<Saved?>(null) }
    val first = remember { FocusRequester() }
    val done = remember { FocusRequester() }

    fun take(page: app.aurora.silo.ItemPage) {
        val fresh = page.items.filter { n -> shown.none { it.id == n.id } }
        shown += fresh
        // Favourites the profile already has come ticked.
        val had = fresh.filter { it.userState?.isFavorite == true }.map { it.id }
        before = before + had; picked = picked + had.filter { it !in picked }
        cursor = page.page?.nextCursor; more = page.page?.hasMore == true && cursor != null && fresh.isNotEmpty()
    }
    val loader = rememberLoader(key) { graph.catalog.tasteSeedPage(null, PAGE).also { shown.clear(); before = emptySet(); picked = emptyList(); take(it) } }
    fun next() {
        if (!more || fetching) return
        fetching = true
        scope.launch { runCatching { graph.catalog.tasteSeedPage(cursor, PAGE) }.onSuccess(::take).onFailure { more = false }; fetching = false }
    }

    saved?.let { s ->
        TastePage(s.taste, s.picks, s.fromServer, fresh = true, onChange = { saved = null }) { nav.home(Tab.Home) }
        return
    }

    fun save() {
        if (saving) return
        if (!Taste.ready(picked.size)) { Toast.show(Taste.button(picked.size) + ". " + Taste.earns(picked.size)); return }
        saving = true
        scope.launch {
            val plan = Taste.plan(before, picked)
            runCatching {
                if (plan.add.isNotEmpty()) runCatching { graph.catalog.seedTaste(plan.add) }.getOrElse {
                    // One title the profile may not see refuses the whole batch: save them one at a time instead.
                    plan.add.forEach { id -> runCatching { graph.catalog.setFavorite(id, true) } }
                }
                plan.remove.forEach { id -> graph.catalog.setFavorite(id, false) }
            }.onSuccess {
                graph.settings.tasteAsked = true
                graph.tasteChanged()
                val picks = shown.filter { it.id in picked }
                val server = runCatching { graph.catalog.tasteProfile() }.getOrNull()?.takeIf { !it.isEmpty }
                saved = Saved(server ?: Taste.summary(picks), picks, server != null)
                saving = false
            }.onFailure { saving = false; Toast.show("Couldn’t save those to Silo. Try again.") }
        }
    }

    app.aurora.tv.ui.theme.SkyBox {
        Column(Modifier.fillMaxSize().padding(top = G.safeTop + 8.dp)) {
            Row(Modifier.padding(start = G.contentX, end = G.safeX), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    T("What do you love?", Type.headline)
                    Gap(h = 4.dp)
                    T((if (picked.isEmpty()) "OK ticks a title. " else "") + Taste.earns(picked.size), Type.meta, maxLines = 1)
                }
                TasteMeter(picked.size)
                Gap(w = 16.dp)
                PillButton(if (saving) "Saving" else Taste.button(picked.size), Icons.check, onClick = ::save, active = Taste.ready(picked.size), focusRequester = done)
                Gap(w = 8.dp)
                PillButton("Not now", onClick = { graph.settings.tasteAsked = true; nav.back() })
            }
            Gap(h = 12.dp)
            when (val l = loader.load) {
                Load.Loading -> Centered { Spinner(36.dp) }
                is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
                is Load.Ready -> if (shown.isEmpty()) app.aurora.tv.ui.components.EmptySpot("Nothing to pick from yet", "Silo needs a few titles in your libraries first.", app.aurora.tv.ui.components.Icons.film) else {
                    LazyVerticalGrid(GridCells.Fixed(COLUMNS), Modifier.padding(start = G.contentX - 8.dp, end = G.safeX - 8.dp),
                        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 60.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        itemsIndexed(shown, key = { _, it -> it.id }) { i, item ->
                            val on = item.id in picked
                            Box(Modifier.width(G.posterW), contentAlignment = Alignment.TopCenter) {
                                // A bare poster: progress, badges and watched marks say nothing about whether you love it.
                                Focusable({ picked = if (on) picked - item.id else picked + item.id }, Modifier.width(G.posterW).aspectRatio(2f / 3f),
                                    focusRequester = if (i == 0) first else null, onFocus = { f -> if (f && i >= shown.size - COLUMNS * 2) next() },
                                    label = item.title + if (on) ", picked" else "", aura = item.posterUrl ?: item.seriesPosterUrl) {
                                    Art(item.posterUrl ?: item.seriesPosterUrl, Modifier.fillMaxSize())
                                    if (item.posterUrl == null) T(item.title, Type.label, Modifier.align(Alignment.BottomStart).padding(8.dp), maxLines = 3, shadow = true)
                                    TasteTick(on)
                                }
                            }
                        }
                    }
                    LaunchedEffect(Unit) { first.focusSoon() }
                }
            }
        }
        if (fetching) Spinner(22.dp, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = G.safeBottom))
    }
}

/** Three pips that fill as the first three picks land; after that, a count. */
@Composable
private fun TasteMeter(picked: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(Taste.MIN) { i ->
            val on = picked > i
            Box(Modifier.size(12.dp).background(if (on) G.accent else Color.Transparent, CircleShape).border(1.5.dp, if (on) G.accent else G.muted, CircleShape))
        }
        if (picked > Taste.MIN) T("+${picked - Taste.MIN}", Type.label, color = G.inkDim)
    }
}

/** A ticked poster dims under a large tick: unlike the small watched mark a card already carries. */
@Composable
private fun TasteTick(on: Boolean) {
    val a by animateFloatAsState(if (on) 1f else 0f, app.aurora.tv.ui.theme.Motion.brisk(), label = "tick")
    if (a <= 0f) return
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f * a)), contentAlignment = Alignment.Center) {
        Box(Modifier.size((44 * (0.8f + 0.2f * a)).dp).background(G.accent, CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.check, 26.dp, G.onAccent) }
    }
}

/** The taste page on its own, from Settings: what Silo has learned so far, and the way back into the picker. */
@Composable
fun TasteScreen() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val loader = rememberLoader(graph.store.profile?.id to graph.demo) {
        val taste = runCatching { graph.catalog.tasteProfile() }.getOrNull()
        // The picker's first pages hold the best-known titles: the favourites among them stand for the taste.
        val picks = runCatching { graph.catalog.tasteSeedPage(null, 60).items.filter { it.userState?.isFavorite == true } }.getOrDefault(emptyList())
        Saved(taste?.takeIf { !it.isEmpty } ?: Taste.summary(picks).copy(signalCounts = taste?.signalCounts.orEmpty()), picks, taste != null && !taste.isEmpty)
    }
    when (val l = loader.load) {
        Load.Loading -> Centered(Modifier.fillMaxSize().background(G.ground)) { Spinner(36.dp) }
        is Load.Failed -> Centered(Modifier.fillMaxSize().background(G.ground)) { ErrorPanel(l.error, loader::retry) }
        is Load.Ready -> TastePage(l.value.taste, l.value.picks, l.value.fromServer, fresh = false, onChange = { nav.go(Route.TasteSeed) }) { nav.back() }
    }
}

/**
 * What was learned: a sentence, the genres as plain marks, what fed it, and the picks fanned
 * out beside it. [fresh] is the moment after a save, when Home is about to change.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TastePage(taste: TasteProfile?, picks: List<Item>, fromServer: Boolean, fresh: Boolean, onChange: () -> Unit, onDone: () -> Unit) {
    val graph = LocalGraph.current
    val go = remember { FocusRequester() }
    val line = Taste.line(taste)
    val name = graph.store.profile?.name.orEmpty()
    app.aurora.tv.ui.theme.SkyBox {
        // A wash of the accent from the corner the posters sit in.
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(G.accent.copy(alpha = 0.16f), Color.Transparent), center = androidx.compose.ui.geometry.Offset(1500f, 300f), radius = 1100f)))
        Row(Modifier.fillMaxSize().padding(start = G.contentX, end = G.safeX, top = G.safeTop, bottom = G.safeBottom), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).widthIn(max = 470.dp)) {
                T(if (name.isBlank()) "Your taste" else "${whose(name)} taste", Type.caption, color = G.accent, weight = androidx.compose.ui.text.font.FontWeight.Bold)
                Gap(h = 8.dp)
                T(line ?: if (fresh) "Thanks. Your picks are saved." else "Nothing learned yet.", Type.headline, maxLines = 4)
                Gap(h = 12.dp)
                val genres = taste?.topGenres.orEmpty().take(5)
                if (genres.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    genres.forEachIndexed { i, g ->
                        Box(Modifier.background(if (i == 0) G.ink else G.surface, RoundedCornerShape(50)).padding(horizontal = 16.dp, vertical = 8.dp)) {
                            T(g, Type.label, color = if (i == 0) Color.Black else G.ink)
                        }
                    }
                }
                Gap(h = 12.dp)
                val fed = Taste.fedBy(taste)
                T(when {
                    line == null && !fresh -> "Pick three or more titles you love, and Home starts to follow you."
                    fresh && picks.size >= Taste.STRONG -> "Home puts your own rows first from now on. They fill in over the next minute."
                    fresh -> "Home is adding rows built from these. They fill in over the next minute."
                    fed != null -> "Built from $fed. Every favourite, rating and finished film sharpens it."
                    fromServer -> "Every favourite, rating and finished film sharpens it."
                    else -> "Read from your favourites. Silo works out the rest as you watch."
                }, Type.body, maxLines = 3)
                Gap(h = 24.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PillButton(if (fresh) "See your Home" else "Done", Icons.check, onClick = onDone, focusRequester = go, active = true)
                    PillButton(if (line == null && !fresh) "Pick favourites" else "Change picks", onClick = onChange)
                }
            }
            Gap(w = 32.dp)
            TasteFan(picks.take(7), Modifier.weight(1f))
        }
    }
    LaunchedEffect(Unit) { go.focusSoon() }
}

/** The picks as a hand of cards: overlapping posters, each turned a little, the first on top. */
@Composable
private fun TasteFan(picks: List<Item>, modifier: Modifier = Modifier) {
    if (picks.isEmpty()) { Box(modifier); return }
    val w = 124.dp; val step = if (picks.size <= 1) 0.dp else minOf(58.dp, (330 / (picks.size - 1)).dp)
    Box(modifier.height(260.dp), contentAlignment = Alignment.CenterStart) {
        picks.asReversed().forEachIndexed { r, item ->
            val i = picks.size - 1 - r
            val turn = (i - (picks.size - 1) / 2f) * 4f
            Box(Modifier.offset(x = step * i, y = (kotlin.math.abs(turn) * 1.6f).dp).rotate(turn).size(w, w * 3 / 2)
                .clip(RoundedCornerShape(G.rCard)).border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(G.rCard)).background(G.surface)) {
                Art(item.posterUrl ?: item.seriesPosterUrl, Modifier.fillMaxSize())
            }
        }
    }
}
