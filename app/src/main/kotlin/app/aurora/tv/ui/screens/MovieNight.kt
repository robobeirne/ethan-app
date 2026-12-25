package app.aurora.tv.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.silo.lounge.Bracket
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Backdrop
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.EmptyNote
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.HeroInfo
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.RatingsStrip
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.runtimeText
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.Aura
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type

/**
 * Film night, settled by knockout. Eight unwatched films in the profile's taste meet in
 * pairs: pick the one you'd rather watch, and the winners meet again until one is left.
 * The bracket lives while the app runs, so a look at a film's page does not lose it.
 */
@Composable
fun MovieNightScreen() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val lounge = graph.lounge
    var seed by remember { mutableLongStateOf(lounge.nightSeed) }
    var state by remember { mutableStateOf<Any?>(if (lounge.night != null) Unit else null) } // null loading, Unit ready, false too few, Throwable failed
    var tick by remember { mutableStateOf(0) }
    val left = remember { FocusRequester() }
    val play = remember { FocusRequester() }
    val scores = graph.settings.showScores && graph.store.profile?.isChild != true && !graph.kids

    LaunchedEffect(seed, tick) {
        if (lounge.night != null) { state = Unit; return@LaunchedEffect }
        state = null
        state = runCatching { lounge.bracket(seed) }.fold({ b -> lounge.night = b; lounge.nightCounted = false; if (b == null) false else Unit }, { it })
    }
    fun redraw() { lounge.night = null; lounge.nightSeed += 1; seed = lounge.nightSeed }

    val b = lounge.night
    val champion = b?.champion
    // A winner counts once towards the Host badge, however often its page is looked at.
    LaunchedEffect(champion?.id) {
        if (champion != null && !lounge.nightCounted) { lounge.nightCounted = true; graph.settings.movieNights = graph.settings.movieNights + 1 }
    }

    Box(Modifier.fillMaxSize().background(G.ground)) {
        // The sky, with the trophy's amber in the far curtain.
        app.aurora.tv.ui.theme.Sky(tint = Color(0xFFF2994A))
        when {
            state == null -> Centered { Spinner(36.dp) }
            state is Throwable -> Centered { ErrorPanel(state as Throwable, { tick++ }) }
            b == null -> app.aurora.tv.ui.components.EmptySpot("Not enough unwatched films", "Movie Night needs four films this profile has not seen. Add more to Silo and try again.", app.aurora.tv.ui.components.Icons.film)
            champion != null -> {
                Backdrop(champion.backdropUrl)
                Column(Modifier.align(Alignment.BottomStart).padding(start = G.contentX, bottom = 48.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    MarqueeText("Tonight’s winner", 28.sp, color = Aura.accent, shadow = true)
                    HeroInfo(champion, showScores = scores)
                    Gap(h = 2.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PillButton(if (champion.progress != null) "Resume" else "Play", Icons.play, focusRequester = play, onClick = { nav.go(Route.Player(PlayRequest(champion.playTarget))) })
                        PillButton("More info", Icons.info, onClick = { nav.go(Route.Details(champion.detailTarget)) })
                        PillButton("Replay the final", Icons.restart, onClick = { lounge.night = b.undo(); lounge.nightCounted = true })
                        PillButton("New draw", Icons.shuffle, onClick = { redraw() })
                    }
                    val beaten = b.seeds.filter { it.id in b.out }.map { it.title }
                    T("It saw off " + beaten.dropLast(1).joinToString(", ") + (if (beaten.size > 1) " and " else "") + beaten.last() + ".", Type.caption, color = G.inkDim, maxLines = 2,
                        modifier = Modifier.width(620.dp))
                }
                LaunchedEffect(champion.id) { play.focusSoon() }
            }
            else -> {
                Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0x40F2994A), Color.Transparent), center = androidx.compose.ui.geometry.Offset(960f, 0f), radius = 1200f)))
                Column(Modifier.fillMaxSize().padding(start = G.contentX, end = G.safeX, top = G.safeTop + 8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            MarqueeText("Movie Night", 40.sp)
                            T(b.round, Type.label, color = Color(0xFFF2B36B))
                        }
                        // One pip for each match: played, this one, still to come.
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            repeat(b.matches) { m ->
                                val gap = m == b.seeds.size / 2 || m == b.matches - 1
                                if (gap) Gap(w = 8.dp)
                                Box(Modifier.size(if (m == b.match) 12.dp else 9.dp).background(when { m < b.match -> Color(0xFFF2994A); m == b.match -> Color.White; else -> Color(0x40FFFFFF) }, CircleShape))
                            }
                        }
                    }
                    Gap(h = 12.dp)
                    Crossfade(b.match, animationSpec = tween(G.normal), label = "match") { m ->
                        // A match fading out still shows its own two films.
                        val shown = b.pairAt(m) ?: return@Crossfade
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            Contender(shown.first, if (m == b.match) left else null, scores) { lounge.night = b.pick(true) }
                            MarqueeText("vs", 40.sp, Modifier.width(72.dp), color = Color(0xFFF2994A), align = androidx.compose.ui.text.style.TextAlign.Center)
                            Contender(shown.second, null, scores) { lounge.night = b.pick(false) }
                        }
                    }
                    Gap(h = 12.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        T("Pick the one you’d rather watch tonight.", Type.body)
                        Gap(w = 8.dp)
                        if (b.match > 0) Chip("Undo last pick") { lounge.night = b.undo() }
                        Chip("New draw", icon = Icons.shuffle) { redraw() }
                    }
                }
                LaunchedEffect(b.match, seed) { left.focusSoon() }
            }
        }
    }
}

@Composable
private fun Contender(item: Item, fr: FocusRequester?, scores: Boolean, onPick: () -> Unit) {
    val poster = item.posterUrl ?: item.seriesPosterUrl
    Focusable(onPick, Modifier.width(372.dp).height(312.dp), shape = RoundedCornerShape(G.rCard), scale = 1.04f, focusRequester = fr, label = "${item.title}. Pick as the winner", aura = poster) { f ->
        Row(Modifier.fillMaxSize().background(if (f) G.fill(0.22f) else G.fill(0.08f)).padding(12.dp)) {
            Art(poster, Modifier.width(190.dp).fillMaxHeight().clip(RoundedCornerShape(G.rSmall)))
            Gap(w = 16.dp)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                T(item.title, Type.title, maxLines = 3)
                T(listOfNotNull(item.year?.toString(), runtimeText(item.totalSeconds).ifEmpty { null }).joinToString(" · "), Type.caption, color = G.inkDim, maxLines = 1)
                if (item.genres.isNotEmpty()) T(item.genres.take(2).joinToString(" · "), Type.caption, maxLines = 1)
                if (scores) RatingsStrip(item, max = 2, stacked = true)
                Gap(h = 2.dp)
                T(item.tagline?.takeIf { it.isNotBlank() } ?: item.overview.orEmpty().takeIf { !app.aurora.tv.ui.components.plotHidden(app.aurora.tv.LocalGraph.current.settings.hideFilmPlots, item) }.orEmpty(), Type.body, maxLines = 7, size = 14.sp)
            }
        }
    }
}
