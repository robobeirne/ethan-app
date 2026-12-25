package app.aurora.tv.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.silo.Version
import app.aurora.silo.lounge.Channel
import app.aurora.silo.lounge.House
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.TitleArt
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.theme.Aura
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.Motion
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.delay

/*
 * What stands where the film should be: the curtain before it, and the pages for a stream which did not come.
 */

/** The title's own picture, dimmed. Every curtain hangs on it, so nothing in the player is ever plain black. */
@Composable
internal fun CurtainPicture(w: Item?, dim: () -> Float) {
    Box(Modifier.fillMaxSize().background(G.artShade)) {
        val art = w?.let { it.seriesBackdropUrl.takeIf { _ -> w.isEpisode } ?: it.backdropUrl ?: it.stillUrl }
        if (art != null) {
            // The film lends its own colour to the time line.
            Art(art, Modifier.fillMaxSize().graphicsLayer { val z = 1.04f - 0.04f * dim(); scaleX = z; scaleY = z }, placeholder = G.artShade, onColor = Aura::take)
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = 0.35f + 0.40f * dim() }.background(G.artShade))
        }
    }
}

/**
 * The wait before the picture. The title page's picture stays and the lights go down over it, as in a cinema.
 * It hangs there until the film's first frame and then fades to it. A film gets the house's name over the door
 * and its certificate; a channel says which one this is.
 *
 * [waitedMs] is how long the server has been asked for the stream. A long wait is said, and later there is a way out.
 */
@Composable
internal fun LoadingCurtain(
    w: Item?, house: String? = null, channel: Channel? = null, joining: Double? = null, jumpTo: Double? = null,
    waitedMs: Long = 0, opened: Boolean = false, onRetry: () -> Unit = {}, onBack: () -> Unit = {}, note: @Composable () -> Unit = {},
) {
    val lights = remember { Animatable(if (Motion.reduced) 1f else 0f) }
    LaunchedEffect(Unit) { lights.animateTo(1f, tween(Motion.ms(900), easing = FastOutSlowInEasing)) }
    var slow by remember { mutableStateOf(false) }
    // A quick start shows no spinner at all.
    LaunchedEffect(Unit) { delay(900); slow = true }
    Box(Modifier.fillMaxSize()) {
        CurtainPicture(w) { lights.value }
        // The words come up with the lights going down, so nothing pops in while the picture is still on its way.
        Column(Modifier.align(Alignment.Center).graphicsLayer { alpha = (lights.value * 1.6f).coerceAtMost(1f) }, horizontalAlignment = Alignment.CenterHorizontally) {
            val film = w != null && !w.isEpisode
            when {
                channel != null -> { T("Channel ${channel.number} · ${channel.name}", Type.title, color = G.onArtDim); Gap(h = 8.dp) }
                film && house != null -> { T("$house presents", Type.title, color = G.onArtDim); Gap(h = 12.dp) }
            }
            if (w != null) TitleArt(w, maxWidth = 420.dp, height = 96.dp, centered = true)
            Gap(h = 12.dp)
            val line = when {
                w == null -> ""
                // A jump in the making says where it lands, and follows each further press.
                jumpTo != null -> "Jumping to ${clock(jumpTo)}"
                w.isEpisode -> listOfNotNull(w.episodeLabel, w.title).joinToString(" · ")
                joining != null -> "Joining ${(joining / 60).toInt()} minutes in"
                else -> House.certificate(w)
            }
            T(line, Type.label, Modifier.semantics { if (jumpTo != null) liveRegion = LiveRegionMode.Polite }, color = G.onArt, maxLines = 1)
        }
        // One place for the wait, low in the picture, so nothing above it moves when a line comes.
        Column(Modifier.align(Alignment.Center).offset(y = 176.dp).height(144.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AnimatedVisibility(slow, enter = fadeIn(tween(Motion.ms(G.slow)))) { Spinner(28.dp, color = G.onArt) }
            val said = if (opened) null else OpeningWait.line(waitedMs)
            if (said != null) T(said, Type.label, Modifier.widthIn(max = 640.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = G.onArtDim, align = TextAlign.Center, maxLines = 2)
            if (opened) note()
            if (!opened && waitedMs >= OpeningWait.OFFER_MS) {
                val fr = remember { FocusRequester() }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PillButton("Try again", onClick = onRetry, focusRequester = fr)
                    PillButton("Back", onClick = onBack)
                }
                LaunchedEffect(Unit) { fr.focusSoon() }
            }
        }
    }
}

/** A page which says what went wrong over the title's dimmed picture, with the ways on under it. */
@Composable
private fun TroublePage(w: Item?, heading: String, line: String, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CurtainPicture(w) { 1f }
        Column(Modifier.widthIn(max = 720.dp).semantics { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            T(heading, Type.headline, color = G.onArt, align = TextAlign.Center, maxLines = 2)
            T(line, Type.body, Modifier.widthIn(max = 560.dp), color = G.onArtDim, align = TextAlign.Center)
            Gap(h = 4.dp)
            content()
        }
    }
}

/** The stream did not open, or ended with a fault. Another file of the title and a lower quality are offered where there are any. */
@Composable
internal fun FailedCurtain(
    w: Item?, message: String, versions: List<Version> = emptyList(), playing: String? = null, onVersion: (Version) -> Unit = {},
    onLower: (() -> Unit)? = null, onRetry: () -> Unit, onBack: () -> Unit,
) {
    val fr = remember { FocusRequester() }
    val others = versions.filter { it.fileId != playing }.takeIf { versions.size > 1 }.orEmpty()
    var picking by remember(message) { mutableStateOf(false) }
    TroublePage(w, "Can’t play ${w?.let { titleInFull(it) } ?: "this title"}", message) {
        if (picking) {
            LazyRow(contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(others.size) { i -> PillButton(app.aurora.tv.ui.screens.versionLabel(others[i]), onClick = { onVersion(others[i]) }, focusRequester = if (i == 0) fr else null) }
            }
            LaunchedEffect(Unit) { fr.focusSoon() }
        } else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PillButton("Try again", onClick = onRetry, focusRequester = fr)
            if (others.isNotEmpty()) PillButton("Try another version", onClick = { if (others.size == 1) onVersion(others[0]) else picking = true })
            if (onLower != null) PillButton("Lower quality", onClick = onLower)
            PillButton("Back", onClick = onBack)
        }
    }
    LaunchedEffect(message, picking) { if (!picking) fr.focusSoon() }
    // One Back leaves, wherever focus sits. A Cube showed this screen with focus on neither button after one Back.
    BackHandler { if (picking) picking = false else onBack() }
}

/** An episode is over and the look for the next one failed. The series may well go on, so it is said, and tried again. */
@Composable
internal fun NextMissing(w: Item?, looking: Boolean, tries: Int, onRetry: () -> Unit, onBack: () -> Unit) {
    val fr = remember { FocusRequester() }
    TroublePage(w, "Couldn’t find the next episode", if (tries > 0 && !looking) "Still no answer from your server. Check it is on, then try again." else "Your server didn’t answer when asked what comes next.") {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PillButton(if (looking) "Looking…" else "Try again", onClick = { if (!looking) onRetry() }, focusRequester = fr)
            PillButton("Back", onClick = onBack)
        }
    }
    LaunchedEffect(Unit) { fr.focusSoon() }
}
