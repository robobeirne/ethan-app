package app.aurora.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.aurora.silo.PlayRequest
import app.aurora.silo.lounge.Recap
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.loaderDispatcher
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.withContext

/**
 * Stands before the player. A viewer who starts an episode by hand after three weeks away from its series sees
 * the last episodes they watched first, with Play in focus. Every other start goes straight through: a film, a
 * first episode, a series watched lately, a shuffle or a channel. What the player itself plays next never comes
 * back here, so autoplay is never held.
 */
@Composable
fun PreviouslyGate(request: PlayRequest, player: @Composable () -> Unit) {
    val graph = LocalGraph.current
    val book = graph.seriesBook
    var passed by rememberSaveable(request.contentId) { mutableStateOf(book.plain(request)) }
    var recap by remember(request.contentId) { mutableStateOf<Recap?>(null) }
    if (passed) { player(); return }
    val card = recap
    if (card == null) {
        // Asked once, and for a moment at most: the screen is the player's own dark one meanwhile.
        LaunchedEffect(request.contentId) { withContext(loaderDispatcher) { book.recap(request) }.let { if (it == null) passed = true else recap = it } }
        Box(Modifier.fillMaxSize().background(Color.Black))
    } else PreviouslyCard(card, onPlay = { passed = true }) {
        graph.settings.previouslyOn = false
        Toast.show("“Previously on” is off. Settings, Title pages turns it back on.")
        passed = true
    }
}

/** The card itself: up to three episodes with their stills and plots, Play, and a quiet way to see no more of these. */
@Composable
private fun PreviouslyCard(recap: Recap, onPlay: () -> Unit, onNever: () -> Unit) {
    val graph = LocalGraph.current
    val play = remember { FocusRequester() }
    val shield = graph.settings.spoilerSafe || graph.features.hideEpisodeImages || graph.features.hideEpisodeText
    val next = recap.starting
    Box(Modifier.fillMaxSize().background(G.ground)) {
        Column(Modifier.fillMaxSize().padding(start = G.titleX, end = G.safeX, top = G.safeTop + 24.dp, bottom = G.safeBottom)) {
            T("Previously on", Type.label, color = G.muted, maxLines = 1)
            T(next.seriesTitle ?: next.title, Type.headline, maxLines = 1)
            Gap(h = 4.dp)
            T("${recap.awayWords}. ${recap.heading}.", Type.meta, maxLines = 1)
            Gap(h = 24.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                recap.episodes.forEach { e ->
                    // The end of a season the viewer skipped is not told: only its number and name.
                    val hide = shield && !e.played
                    Column(Modifier.width(STILL_W)) {
                        Box(Modifier.fillMaxWidth().height(STILL_H).clip(RoundedCornerShape(G.rCard))) { Art(e.stillUrl ?: e.backdropUrl, Modifier.fillMaxSize(), obscure = hide) }
                        Gap(h = 12.dp)
                        T(listOfNotNull(e.episodeLabel, e.title).joinToString("  "), Type.label, maxLines = 1)
                        Gap(h = 4.dp)
                        T(if (hide) "You have not watched this one." else e.overview.orEmpty(), Type.caption, color = G.inkDim, maxLines = 4)
                    }
                }
            }
            Box(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                PillButton(listOfNotNull(if (next.progress != null) "Resume" else "Play", next.episodeLabel).joinToString(" "), Icons.play, onClick = onPlay, focusRequester = play, lead = true)
                PillButton("Skip this next time", onClick = onNever)
            }
            Gap(h = 24.dp)
        }
    }
    LaunchedEffect(Unit) { play.focusSoon() }
}

private val STILL_W = 264.dp
private val STILL_H = 148.dp
