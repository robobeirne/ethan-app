package app.aurora.tv.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.silo.Version
import app.aurora.silo.lounge.Channel
import app.aurora.silo.lounge.House
import app.aurora.tv.ui.components.Backdrop
import app.aurora.tv.ui.components.CardRow
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.LocalOnArt
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.TitleArt
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.Motion
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.delay

/*
 * What stands where the film should be: the curtain before it, and the pages for a stream which did not come.
 */

/**
 * The title page's own picture, shaded as that page shades it, so the first frame of the player is the last frame of
 * the page. [dim] takes the lights down over it, and the picture comes a little closer as they go.
 */
@Composable
internal fun CurtainPicture(w: Item?, picture: String? = pictureOf(w), dim: () -> Float) {
    Box(Modifier.fillMaxSize().background(G.artShade)) {
        if (picture != null) {
            Box(Modifier.fillMaxSize().graphicsLayer { val z = 1f + if (Motion.reduced) 0f else 0.03f * dim(); scaleX = z; scaleY = z }) { Backdrop(picture, foot = 0.55f) }
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = 0.52f * dim() }.background(G.artShade))
        }
    }
}

/**
 * The wait before the picture. The title page's picture stays and the lights go down over it, as in a cinema.
 * It hangs there until the film's first frame and then fades to it. A film gets the house's name over the door
 * and its certificate; a channel says which one this is.
 *
 * [waitedMs] is how long the server has been asked for the stream. A long wait is said, and later there is a way out.
 * [stage] is the name as the player draws it over the curtain and the film. Without one the curtain draws its own.
 */
@Composable
internal fun LoadingCurtain(
    w: Item?, house: String? = null, channel: Channel? = null, joining: Double? = null, jumpTo: Double? = null,
    waitedMs: Long = 0, opened: Boolean = false, onRetry: () -> Unit = {}, onBack: () -> Unit = {},
    picture: String? = pictureOf(w), stage: NameStage? = null, leaving: Boolean = false, note: @Composable () -> Unit = {},
) {
    // A jump inside the film finds the lights down already.
    val lights = remember { Animatable(if (Motion.reduced || jumpTo != null) 1f else 0f) }
    LaunchedEffect(Unit) { lights.animateTo(1f, tween(Motion.ms(700), delayMillis = Motion.ms(NAME_HOLD_MS), easing = FastOutSlowInEasing)) }
    // The words go at once when the film is there. The picture under them takes its time.
    val words by animateFloatAsState(if (leaving) 0f else 1f, tween(Motion.ms(120)), label = "words")
    var slow by remember { mutableStateOf(false) }
    // A quick start shows no spinner at all.
    LaunchedEffect(Unit) { delay(1200); slow = true }
    val own = remember { NameStage() }
    val name = stage ?: own
    val density = LocalDensity.current
    Box(Modifier.fillMaxSize()) {
        CurtainPicture(w, picture) { lights.value }
        if (stage == null && w != null) StageName(w, own, NameAt.Centre, seen = true)
        // The words wait for the name to stand in the middle: a start which never brings it there has none.
        val facts by animateFloatAsState(if (w == null || jumpTo != null || name.centred || slow) 1f else 0f, tween(Motion.ms(G.normal)), label = "facts")
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = facts * words }) {
            val film = w != null && !w.isEpisode
            val over = when {
                jumpTo != null && stage != null -> null
                channel != null -> "Channel ${channel.number} · ${channel.name}"
                film && house != null -> "$house presents"
                else -> null
            }
            // Above the name, and last: the name has crossed this line by then.
            if (over != null) Box(Modifier.graphicsLayer { alpha = ((lights.value - 0.8f) * 5f).coerceIn(0f, 1f) }.fillMaxWidth().height((name.centreTop(density) - 14.dp).coerceAtLeast(40.dp)), contentAlignment = Alignment.BottomCenter) { T(over, Type.title, color = G.onArt.copy(alpha = 0.9f), maxLines = 1, shadow = true) }
            val line = when {
                w == null -> ""
                // A jump in the making says where it lands, and follows each further press.
                jumpTo != null -> "Jumping to ${clock(jumpTo)}"
                w.isEpisode -> listOfNotNull(w.episodeLabel, w.title.takeIf { it.isNotBlank() }).joinToString(" · ")
                joining != null -> "Joining ${(joining / 60).toInt()} minutes in"
                else -> House.certificate(w)
            }
            T(line, if (jumpTo != null) Type.title else Type.label, Modifier.align(Alignment.TopCenter).offset(y = if (jumpTo != null && stage != null) 258.dp else NameStage.CENTRE_FOOT + 14.dp).widthIn(max = 720.dp)
                .semantics { if (jumpTo != null) liveRegion = LiveRegionMode.Polite }, color = G.onArt, maxLines = 1, shadow = true)
        }
        // One place for the wait, low in the picture, so nothing above it moves when a line comes.
        Column(Modifier.align(Alignment.Center).offset(y = 176.dp).height(144.dp).graphicsLayer { alpha = words }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AnimatedVisibility(slow, enter = fadeIn(tween(Motion.ms(G.slow)))) { Spinner(28.dp, color = G.onArt) }
            val said = if (opened) null else OpeningWait.line(waitedMs)
            if (said != null) T(said, Type.label, Modifier.widthIn(max = 640.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = G.onArt, align = TextAlign.Center, maxLines = 2, shadow = true)
            if (said != null && waitedMs < OpeningWait.OFFER_MS) T(OpeningWait.LEAVE, Type.meta, color = G.onArtDim, maxLines = 1, shadow = true)
            if (opened) note()
            if (!opened && waitedMs >= OpeningWait.OFFER_MS) {
                val fr = remember { FocusRequester() }
                CompositionLocalProvider(LocalOnArt provides true) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PillButton("Try again", onClick = onRetry, focusRequester = fr)
                        PillButton("Back", onClick = onBack)
                    }
                }
                LaunchedEffect(Unit) { fr.focusSoon() }
            }
        }
    }
}

/**
 * Any page of the player which is no film: a fault, a long pause, the question whether someone is still there. It has
 * the title page's own layout: the picture whole, the lettering low on the left, one plain sentence, then what to
 * press, the best way on first. [behind] stands in for the picture where the film's own last frame should show.
 */
@Composable
internal fun FilmPage(
    w: Item?, line: String, detail: String? = null, over: String? = null, behind: (@Composable () -> Unit)? = null,
    actions: @Composable ColumnScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        if (behind != null) behind() else CurtainPicture(w) { 0f }
        CompositionLocalProvider(LocalOnArt provides true) {
            Column(Modifier.align(Alignment.BottomStart).padding(start = G.titleX, bottom = 48.dp, end = G.safeX).semantics { liveRegion = LiveRegionMode.Polite }) {
                if (w != null) { PageName(w); Gap(h = 12.dp) }
                if (over != null) { T(over, Type.label, color = G.onArtDim, maxLines = 1); Gap(h = 8.dp) }
                else if (w != null && w.isEpisode) { T(listOfNotNull(w.episodeLabel, w.title).joinToString(" · "), Type.label, color = G.onArtDim, maxLines = 1); Gap(h = 8.dp) }
                T(line, Type.title, Modifier.widthIn(max = 620.dp), color = G.onArt, maxLines = 4)
                if (detail != null) { Gap(h = 4.dp); T(detail, Type.body, Modifier.widthIn(max = 560.dp), color = G.onArtDim, maxLines = 4) }
                Gap(h = 24.dp)
                actions()
            }
        }
    }
}

/** The title's lettering, or its name in type. A title without a logo asks nothing of the app round it. */
@Composable
private fun PageName(w: Item) {
    if (!w.logoUrl.isNullOrBlank()) { TitleArt(w, maxWidth = 480.dp, height = 104.dp); return }
    val name = w.seriesTitle?.takeIf { w.isEpisode } ?: w.title
    if (name.isNotBlank()) T(name, Type.display, Modifier.widthIn(max = 600.dp), color = G.onArt, maxLines = 2, shadow = true)
}

/** The film's last frame, darkened as a paused film is: from the left, where the words stand, and at the foot. */
@Composable
internal fun FrameShade() {
    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to G.artShade.copy(alpha = 0.92f), 0.35f to G.artShade.copy(alpha = 0.78f), 0.62f to G.artShade.copy(alpha = 0.42f), 1f to G.artShade.copy(alpha = 0.12f))))
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to G.artShade.copy(alpha = 0f), 1f to G.artShade.copy(alpha = 0.7f))))
}

/** One way on from a trouble page. */
internal class WayOn(val word: String, val go: () -> Unit)

/** The ways on, the one which mends it first: it is the filled one and has the focus. The way out comes last. */
@Composable
internal fun WaysOn(ways: List<WayOn>, fr: FocusRequester) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        ways.forEachIndexed { i, way -> PillButton(way.word, onClick = way.go, focusRequester = if (i == 0) fr else null, lead = i == 0) }
    }
}

/** A file which cannot play is mended by another file or another form of it. Everything else is mended by asking again. */
internal fun mendFirst(message: String, another: WayOn?, lower: WayOn?, again: WayOn, signIn: WayOn?, back: WayOn): List<WayOn> = when {
    signIn != null -> listOf(signIn, back)
    // The same file brings the same fault, so asking for it again is not among them.
    message in StreamFault.OF_THE_FILE -> listOfNotNull(another, lower, back)
    else -> listOfNotNull(again, another, lower, back)
}

/** The stream did not open, or ended with a fault. Another file of the title and a lower quality are offered where there are any. */
@Composable
internal fun FailedCurtain(
    w: Item?, message: String, versions: List<Version> = emptyList(), playing: String? = null, onVersion: (Version) -> Unit = {},
    onLower: (() -> Unit)? = null, onSignIn: (() -> Unit)? = null, why: String? = null, onRetry: () -> Unit, onBack: () -> Unit,
) {
    val fr = remember { FocusRequester() }
    val others = versions.filter { it.fileId != playing }.takeIf { versions.size > 1 }.orEmpty()
    var picking by remember(message) { mutableStateOf(false) }
    val ways = mendFirst(message,
        another = if (others.isEmpty()) null else WayOn("Try another version") { if (others.size == 1) onVersion(others[0]) else picking = true },
        lower = onLower?.let { WayOn("Lower quality", it) }, again = WayOn("Try again", onRetry), signIn = onSignIn?.let { WayOn("Sign in", it) }, back = WayOn("Back", onBack))
    FilmPage(w, if (picking) "Which one should play?" else message, detail = if (picking) null else listOfNotNull(why ?: StreamFault.why(message, versions.firstOrNull { it.fileId == playing } ?: versions.singleOrNull()),
        StreamFault.help(message, others.isNotEmpty(), onLower != null)).joinToString(" ").ifEmpty { null }) {
        if (picking) {
            CardRow(contentPadding = PaddingValues(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(others.size) { i -> PillButton(app.aurora.tv.ui.screens.versionLabel(others[i]), onClick = { onVersion(others[i]) }, focusRequester = if (i == 0) fr else null) }
            }
            LaunchedEffect(Unit) { fr.focusSoon() }
        } else WaysOn(ways, fr)
    }
    LaunchedEffect(message, picking) { if (!picking) fr.focusSoon() }
    // One Back leaves, wherever focus sits. A Cube showed this screen with focus on neither button after one Back.
    BackHandler { if (picking) picking = false else onBack() }
}

/** An episode is over and the look for the next one failed. The series may well go on, so it is said, and tried again. */
@Composable
internal fun NextMissing(w: Item?, looking: Boolean, tries: Int, onRetry: () -> Unit, onBack: () -> Unit) {
    val fr = remember { FocusRequester() }
    FilmPage(w, "Couldn’t find the next episode", if (tries > 0 && !looking) "Still no answer from your server. Check it is on, then try again." else "Your server didn’t answer when asked what comes next.") {
        WaysOn(listOf(WayOn(if (looking) "Looking…" else "Try again") { if (!looking) onRetry() }, WayOn("Back", onBack)), fr)
    }
    LaunchedEffect(Unit) { fr.focusSoon() }
}
