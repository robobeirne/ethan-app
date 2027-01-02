package app.aurora.touch

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.silo.lounge.Recap
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.Icons
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Stands before the player. A viewer who starts an episode by hand after three weeks away from its series sees
 * the last episodes they watched first, with Play. Every other start goes straight through: a film, a first
 * episode, a series watched lately. What the player itself plays next never comes by here, so autoplay is never held.
 */
object Previously {
    internal class Held(val env: TouchEnv, val item: Item, val request: PlayRequest, val recap: Recap)

    /** The card on show. */
    internal var card by mutableStateOf<Held?>(null)
        private set
    /** The start the card has let through: the app's play asks [holds] once more for it, and is told no. */
    private var pass: String? = null
    private var asking: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /**
     * True when this start waits for a card, or for the word that none is due: it then plays by itself, a moment
     * later at most. An app's own play asks this first and returns when it is true.
     */
    fun holds(env: TouchEnv, item: Item, request: PlayRequest): Boolean {
        if (pass == request.contentId) { pass = null; return false }
        pass = null
        val desk = SeriesRoom.desk(env)
        if (desk.plain(request, item)) return false
        asking?.cancel()
        asking = scope.launch {
            val recap = desk.recap(request, item)
            if (recap == null) go(env, item, request) else card = Held(env, item, request, recap)
        }
        return true
    }

    private fun go(env: TouchEnv, item: Item, request: PlayRequest) { pass = request.contentId; env.play(item, request) }

    /** Takes the card away, and whatever was still being asked. */
    fun drop() { asking?.cancel(); asking = null; card = null; pass = null }

    const val OFF = "“Previously on” is off. Settings, Cards and title pages turns it back on."

    /** Shows the card over whatever page the episode was started from. The app holds one. */
    @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
    @Composable
    fun Host() {
        val c = card ?: return
        LowSheet(onClose = { card = null }) {
            PreviouslyCard(c.recap, onPlay = { card = null; go(c.env, c.item, c.request) }) {
                SeriesSet.choosePreviouslyOn(false)
                Notice.show(OFF)
                card = null
                go(c.env, c.item, c.request)
            }
        }
    }
}

/** The card itself: up to three episodes with their stills and plots, Play, and a quiet way to see no more of these. */
@Composable
private fun PreviouslyCard(recap: Recap, onPlay: () -> Unit, onNever: () -> Unit) {
    val env = LocalEnv.current
    val next = recap.starting
    val shield = Roaming.hideEpisodeImages || Roaming.hideEpisodeText
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 16.dp)) {
        T("Previously on", Type.caption, color = G.muted, maxLines = 1)
        T(next.seriesTitle ?: next.title, Type.lead, Modifier.semantics { heading() }, color = G.ink, maxLines = 2)
        T("${recap.awayWords}. ${recap.heading}.", Type.meta, Modifier.padding(top = 4.dp), maxLines = 3)
        Gap(h = 16.dp)
        recap.episodes.forEach { e ->
            // The end of a season the viewer skipped is not told: only its number and name.
            val hide = shield && !e.played
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp).semantics(mergeDescendants = true) { }) {
                Box(Modifier.width(STILL_W).aspectRatio(16f / 9f).clip(RoundedCornerShape(G.rSmall))) {
                    Art(env.catalog.imageUrl(e.stillUrl ?: e.backdropUrl), e.title, if (hide) Modifier.fillMaxSize().blur(18.dp) else Modifier.fillMaxSize(), named = false)
                }
                Gap(w = 12.dp)
                Column(Modifier.weight(1f)) {
                    T(listOfNotNull(e.episodeLabel, e.title).joinToString("  "), Type.label, color = G.ink, maxLines = 1)
                    T(if (hide) "You have not watched this one." else e.overview.orEmpty(), Type.caption, Modifier.padding(top = 2.dp), color = G.inkDim, maxLines = 3)
                }
            }
        }
        Gap(h = 4.dp)
        WideButton(listOfNotNull(if (Changed.progress(next) != null) "Resume" else "Play", next.episodeLabel).joinToString(" "), Icons.play, primary = true, onClick = onPlay)
        Gap(h = 8.dp)
        WideButton("Skip this next time", onClick = onNever)
    }
}

private val STILL_W = 128.dp
