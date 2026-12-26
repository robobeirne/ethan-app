package app.aurora.tv.ui.player

import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.silo.lounge.OnDeck
import app.aurora.silo.lounge.SecondFeature
import app.aurora.silo.lounge.ShowTimes
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.LocalOnArt
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.ProgressLine
import app.aurora.tv.ui.components.TitleArt
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.runtimeText
import app.aurora.tv.ui.screens.Thumb
import app.aurora.tv.ui.screens.thumbOf
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.Motion
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.toKotlinLocalTime

/*
 * What follows a film or an episode: the card over the credits, and the pages at the end. All three offer the next
 * thing the same way: its picture from edge to edge with its name on it, and the button which plays it below.
 */

internal val NEXT_W = 344.dp

/** Dark by the height of a card's name, so no figure in the picture stands behind the words. */
private val NAME_SHADE get() = G.artShade.let { c -> Brush.verticalGradient(0f to c.copy(alpha = 0f), 0.16f to c.copy(alpha = 0.16f), 0.32f to c.copy(alpha = 0.56f), 0.48f to c.copy(alpha = 0.88f), 1f to c.copy(alpha = 0.97f)) }

/** The next thing's own picture as the card, its words standing on its foot. */
@Composable
internal fun NextCard(picture: String?, over: String?, name: String, line: String? = null) {
    Box(Modifier.width(NEXT_W).height(NEXT_W * 9 / 16).clip(RoundedCornerShape(G.rPanel)).background(G.artShade)) {
        Art(picture, Modifier.fillMaxSize(), placeholder = G.artShade)
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(148.dp).background(NAME_SHADE))
        Column(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            if (over != null) T(over, Type.caption, color = G.onArtDim, maxLines = 1)
            T(name, Type.title, color = G.onArt, maxLines = 1)
            if (line != null) T(line, Type.caption, color = G.onArtDim, maxLines = 1)
        }
    }
}

/** A pill which takes the width it is given: the lead button under a card runs along with it. While it counts down, [part] of a ring stands round its mark and [count] behind its words. */
@Composable
internal fun LeadPill(text: String, icon: ImageVector?, modifier: Modifier, focus: FocusRequester? = null, label: String? = null, part: (() -> Float)? = null, count: Int? = null, onClick: () -> Unit) {
    Focusable(onClick, modifier.height(44.dp), CircleShape, scale = 1f, ring = false, focusRequester = focus, label = label ?: text) { f ->
        val fill = if (f) G.focus else G.artFill(0.42f)
        Row(Modifier.fillMaxSize().background(fill).padding(start = if (part != null) 8.dp else 16.dp, end = if (part != null) 8.dp else 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            val ink = if (f) G.onFocus else G.onArt
            // Drawn, not laid out: the ring moves on every frame. The pill itself stands still and whole.
            if (icon != null) Box(if (part == null) Modifier else Modifier.size(28.dp).drawBehind {
                val line = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                val room = Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()); val at = androidx.compose.ui.geometry.Offset(1.dp.toPx(), 1.dp.toPx())
                drawArc(ink.copy(alpha = 0.2f), 0f, 360f, false, at, room, style = line)
                drawArc(ink, -90f, 360f * part(), false, at, room, style = line)
            }, contentAlignment = Alignment.Center) { Icon(icon, if (part == null) 18.dp else 14.dp, ink) }
            // The words stay where they are: the number has the room of the longest.
            Row { T(text, Type.label, color = ink, maxLines = 1); if (count != null) { Gap(w = 4.dp); T("$count", Type.label, Modifier.widthIn(min = 20.dp), color = ink, maxLines = 1) } }
        }
    }
}

/**
 * The next episode over the credits, with a countdown where the profile lets it start by itself. [over] is the end of
 * the file: the last frame stands under the card and nothing moves until somebody presses. [autoplay] is the switch
 * itself, on the card it is about; null leaves it out.
 */
@Composable
internal fun PostPlay(
    next: Item, seconds: Int, focus: FocusRequester, playing: Boolean = true, over: Boolean = false, autoplay: Boolean? = null, onAutoplay: (Boolean) -> Unit = {},
    onPlay: () -> Unit, onAuto: () -> Unit, onCredits: () -> Unit, onAnother: (() -> Unit)? = null, onHeld: (Boolean) -> Unit = {},
) {
    val counts = seconds > 0
    var left by remember(next.id, seconds) { mutableIntStateOf(seconds) }
    // On another button somebody is choosing: the countdown waits there, and says so. On the lead one it runs on.
    var cardHas by remember(next.id) { mutableStateOf(false) }
    var leadHas by remember(next.id) { mutableStateOf(false) }
    val held = cardHas && !leadHas
    val running = playing && !held
    // The end of the file starts nothing either while somebody chooses, so the player is told.
    androidx.compose.runtime.DisposableEffect(held) { onHeld(held); onDispose { onHeld(false) } }
    // Paused during the credits: the countdown waits too.
    LaunchedEffect(next.id, seconds, running) {
        if (!counts || !running) return@LaunchedEffect
        while (left > 0) { delay(1000); left-- }
        onAuto()
    }
    // The line runs on between two seconds. It is paused with the film, and with motion turned down it steps.
    var within by remember(next.id, seconds) { mutableFloatStateOf(0f) }
    LaunchedEffect(left, running) {
        within = 0f
        if (!counts || !running || Motion.reduced) return@LaunchedEffect
        var from = -1L
        while (within < 1f) withInfiniteAnimationFrameMillis { t -> if (from < 0) from = t; within = ((t - from) / 1000f).coerceAtMost(1f) }
    }
    val what = kindWord(next)
    Box(Modifier.fillMaxSize()) {
        // The corner darkens a little under the card, so the two rows of words below it read over any credits.
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(300.dp).background(easedShade(G.artShade, if (over) 0.9f else 0.78f)))
        CompositionLocalProvider(LocalOnArt provides true) {
            Column(Modifier.align(Alignment.BottomEnd).padding(end = G.safeX, bottom = G.safeBottom).width(NEXT_W).onFocusChanged { cardHas = it.hasFocus }) {
                NextCard(next.stillUrl ?: next.backdropUrl ?: next.seriesBackdropUrl, listOfNotNull(next.seriesTitle?.takeIf { next.isEpisode }, next.episodeLabel ?: next.year?.toString()).joinToString(" · ").ifBlank { null }, next.title)
                Gap(h = 12.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val waits = counts && held
                    // The seconds are said on the button, and a ring round its mark runs with them. While it waits the ring stands still.
                    LeadPill(if (counts && !waits) (if (app.aurora.tv.ui.theme.TextSize.now == app.aurora.tv.ui.theme.TextSize.Normal) "Next $what in" else "Next in") else "Play next $what", Icons.play, Modifier.weight(1f).onFocusChanged { leadHas = it.hasFocus }, focus, label = if (waits) "Play next $what, waiting for you" else if (counts) "Next $what in $left" else null,
                        part = if (counts) ({ if (seconds > 0) ((seconds - left + within) / seconds).coerceIn(0f, 1f) else 0f }) else null, count = if (counts && !waits) left else null, onClick = onPlay)
                    LeadPillQuiet(if (over) "Done" else "Watch credits", onCredits)
                }
                if (autoplay != null || onAnother != null) {
                    Gap(h = 4.dp)
                    // Bare words stand on the card's own edge. The fill they get in focus reaches out past it.
                    Row(Modifier.offset(x = (-16).dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (autoplay != null) QuietPill("Autoplay", if (autoplay) "On" else "Off", label = "Autoplay, ${if (autoplay) "on" else "off"}") { onAutoplay(!autoplay) }
                        if (onAnother != null) QuietPill("Pick another", null, icon = Icons.shuffle, onClick = onAnother)
                    }
                }
            }
        }
    }
}

/** The second button beside a lead one: the same height, a quieter fill. */
@Composable
internal fun LeadPillQuiet(text: String, onClick: () -> Unit, focus: FocusRequester? = null) {
    Focusable(onClick, Modifier.height(44.dp), CircleShape, scale = 1f, ring = false, focusRequester = focus, label = text) { f ->
        Row(Modifier.fillMaxHeight().background(if (f) G.focus else G.artFill(0.16f)).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) { T(text, Type.label, color = if (f) G.onFocus else G.onArt, maxLines = 1) }
    }
}

/** A word and what it stands at, bare until it has the focus. */
@Composable
private fun QuietPill(text: String, value: String?, icon: ImageVector? = null, label: String = text, onClick: () -> Unit) {
    Focusable(onClick, Modifier.height(36.dp), CircleShape, scale = 1f, ring = false, label = label) { f ->
        Row(Modifier.fillMaxHeight().background(if (f) G.focus else Color.Transparent).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { Icon(icon, 16.dp, if (f) G.onFocus else G.onArt); Gap(w = 8.dp) }
            T(text, Type.label, color = if (f) G.onFocus else G.onArt, maxLines = 1)
            if (value != null) { Gap(w = 8.dp); T(value, Type.label, color = if (f) G.onFocusDim else G.onArtDim, maxLines = 1) }
        }
    }
}

/** An end page: the title's own picture whole, its lettering low on the left, and beside it what could follow. */
@Composable
private fun EndPage(w: Item, side: @Composable BoxScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize()) {
        CurtainPicture(w) { 0f }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(320.dp).background(Brush.verticalGradient(0f to G.artShade.copy(alpha = 0f), 1f to G.artShade.copy(alpha = 0.5f))))
        CompositionLocalProvider(LocalOnArt provides true) {
            Column(Modifier.align(Alignment.BottomStart).padding(start = G.titleX, bottom = 48.dp)) {
                TitleArt(w, maxWidth = 440.dp, height = 104.dp)
                Gap(h = 12.dp)
                content()
            }
            side()
        }
    }
}

/**
 * A film's last page: a thumb for it, and a second feature picked to follow it, with the
 * time that one would end if started now.
 */
@Composable
internal fun FilmEnd(w: Item, onPlay: (Item) -> Unit, onDone: () -> Unit) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    var rating by remember(w.id) { mutableStateOf(thumbOf(w.userRating)) }
    var second by remember(w.id) { mutableStateOf<Pair<Item, String>?>(null) }
    var looked by remember(w.id) { mutableStateOf(false) }
    val fr = remember { FocusRequester() }
    val lead = remember { FocusRequester() }
    LaunchedEffect(w.id) { second = runCatching { SecondFeature.pick(w, graph.lounge.films()) }.getOrNull(); looked = true }
    EndPage(w, side = {
        second?.let { (film, why) ->
            Column(Modifier.align(Alignment.BottomEnd).padding(end = G.safeX, bottom = 48.dp).width(NEXT_W)) {
                val ends = if (film.totalSeconds > 0) ShowTimes.endsAt(java.time.LocalTime.now().toKotlinLocalTime(), film.totalSeconds).replaceFirstChar { it.lowercase() } else null
                NextCard(film.backdropUrl ?: film.stillUrl, "Second feature", film.title, listOfNotNull(film.year?.toString(), runtimeText(film.totalSeconds).ifEmpty { null }, ends).joinToString(" · "))
                Gap(h = 8.dp)
                T(why, Type.caption, color = G.onArtDim, maxLines = 1)
                Gap(h = 12.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LeadPill("Play now", Icons.play, Modifier.weight(1f), lead, label = "Play ${film.title}") { onPlay(film) }
                    LeadPillQuiet("Done", onDone)
                }
            }
        }
    }) {
        T("The end", Type.label, color = G.onArtDim)
        Gap(h = 8.dp)
        T(if (rating == null) "How was it?" else "Rated. Your picks lean this way from now on.", Type.title, color = G.onArt, maxLines = 1)
        Gap(h = 16.dp)
        var told by remember(w.id) { mutableStateOf<Thumb?>(null) }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Thumb.entries.forEachIndexed { i, t ->
                val icon = when (t) { Thumb.Down -> Icons.thumbDown; Thumb.Up -> Icons.thumbUp; else -> Icons.thumbsTwo }
                ThumbMark(t.label, icon, t == rating, if (i == 1) fr else null, { if (it) told = t else if (told == t) told = null }) {
                    val before = rating
                    // The same thumb again takes the rating back.
                    val now = t.takeIf { it != before }
                    rating = now
                    scope.launch { runCatching { graph.catalog.setRating(w.id, now?.score); graph.forgetDiscovery() }.onFailure { rating = before; Toast.show("Couldn’t save the rating. Try again.") } }
                }
            }
            // The word of the mark in focus, or of the verdict given: one word, where the eye is.
            (told ?: rating)?.let { T(it.label, Type.label, color = G.onArt, maxLines = 1) }
            if (looked && second == null) LeadPillQuiet("Done", onDone)
        }
    }
    // What follows leads the page. Where nothing does, or the search for it takes long, the thumbs do.
    LaunchedEffect(w.id) {
        withTimeoutOrNull(1500) { snapshotFlow { looked }.first { it } }
        (if (second != null) lead else fr).focusSoon()
    }
}

/** A verdict as a small round mark. The one given is filled and ticked in white glass: no second accent on the film's own page. */
@Composable
private fun ThumbMark(text: String, icon: ImageVector, given: Boolean, focus: FocusRequester?, onFocus: (Boolean) -> Unit, onClick: () -> Unit) {
    Focusable(onClick, Modifier.size(40.dp), CircleShape, scale = 1.08f, ring = false, focusRequester = focus, onFocus = onFocus, label = if (given) "$text, chosen" else text) { f ->
        Box(Modifier.fillMaxSize().background(if (f) G.focus else G.artFill(if (given) 0.42f else 0.16f)), contentAlignment = Alignment.Center) {
            Icon(if (given) Icons.check else icon, 18.dp, if (f) G.onFocus else G.onArt)
        }
    }
}

/** The last episode on the server has played: say so plainly, and put what else is on the go one press away. */
@Composable
internal fun SeriesEnd(w: Item, onPlay: (Item) -> Unit, onDone: () -> Unit) {
    val graph = LocalGraph.current
    var deck by remember(w.id) { mutableStateOf<List<Item>?>(null) }
    val first = remember { FocusRequester() }
    val done = remember { FocusRequester() }
    LaunchedEffect(w.id) { deck = runCatching { OnDeck.pick(graph.catalog.home(), w.seriesId) }.getOrDefault(emptyList()) }
    EndPage(w) {
        T("All caught up", Type.title, color = G.onArt)
        Gap(h = 4.dp)
        T(listOfNotNull(w.episodeLabel, "was the last episode on this server.").joinToString(" ").replaceFirstChar { it.uppercase() }, Type.body, color = G.onArtDim)
        val d = deck
        if (!d.isNullOrEmpty()) {
            Gap(h = 24.dp)
            T("On the go", Type.label, color = G.onArt)
            Gap(h = 8.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                d.take(4).forEachIndexed { i, it ->
                    Column(Modifier.width(G.cardW)) {
                        Focusable({ onPlay(it) }, Modifier.fillMaxWidth().height(G.cardH), RoundedCornerShape(G.cardRadius), scale = 1f, focusRequester = if (i == 0) first else null,
                            label = "Play ${it.seriesTitle ?: it.title}") { _ ->
                            Art(it.stillUrl ?: it.backdropUrl ?: it.seriesBackdropUrl, Modifier.fillMaxSize())
                            val frac = if (it.totalSeconds > 0) (it.resumeSeconds / it.totalSeconds).toFloat().coerceIn(0f, 1f) else 0f
                            if (frac > 0f) ProgressLine(frac, Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(8.dp), color = app.aurora.tv.ui.components.filmLine(it))
                        }
                        Gap(h = 8.dp)
                        T(it.seriesTitle ?: it.title, Type.label, color = G.onArt, maxLines = 1)
                        T(listOfNotNull(it.episodeLabel, if (it.resumeSeconds > 0) "Resume" else if (it.isEpisode) "Next episode" else null).joinToString(" · "), Type.caption, color = G.onArtDim, maxLines = 1)
                    }
                }
            }
        }
        Gap(h = 24.dp)
        LeadPillQuiet("Done", onDone, done)
    }
    LaunchedEffect(deck) { val d = deck ?: return@LaunchedEffect; (if (d.isEmpty()) done else first).focusSoon() }
}

/** Shown after a long pause, once the stream is back with the server. One press plays on from the same second. */
@Composable
internal fun ParkedCurtain(w: Item?, at: Double, onPlay: () -> Unit, onBack: () -> Unit) {
    val fr = remember { FocusRequester() }
    val (line, why) = parkedLine(at).split(". ", limit = 2)
    FilmPage(w, "$line.", why) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            PillButton("Play on from ${clock(at)}", Icons.play, onClick = onPlay, focusRequester = fr, lead = true)
            PillButton("Back", onClick = onBack)
        }
    }
    LaunchedEffect(Unit) { fr.focusSoon() }
}

/** Why the film is not on screen after a long pause, in plain words. */
internal fun parkedLine(at: Double): String =
    "Paused at ${clock(at)} for more than ${app.aurora.silo.lounge.Park.AFTER_MS / 60_000} minutes. Your place is kept, and the stream is free for another screen in the meantime."

/**
 * The film stands and the player has no try left. It says so, says which side is slow when the figures tell,
 * and puts focus on a fresh start. The picture stays behind it: the stream is still open.
 */
@Composable
internal fun StalledCurtain(w: Item?, message: String, canLower: Boolean, begun: Boolean = true, onRetry: () -> Unit, onLower: () -> Unit, onBack: () -> Unit, onRestart: (() -> Unit)? = null) {
    val fr = remember { FocusRequester() }
    // Over the picture it stopped on, or over the title's own where none came.
    FilmPage(w, "This ${w?.let { kindWord(it) } ?: "film"} has stopped", message, behind = if (begun) ({ FrameShade() }) else null) {
        // A stuck player is not mended by a new stream: the restart comes first, and takes the focus.
        WaysOn(if (onRestart != null) listOf(WayOn("Restart the app", onRestart), WayOn("Try again", onRetry), WayOn("Back", onBack))
            else listOfNotNull(WayOn("Try again", onRetry), WayOn("Lower quality", onLower).takeIf { canLower }, WayOn("Back", onBack)), fr)
    }
    LaunchedEffect(Unit) { fr.focusSoon() }
}

@Composable
internal fun StillWatching(w: Item?, onContinue: () -> Unit, onBack: () -> Unit) {
    val fr = remember { FocusRequester() }
    FilmPage(w, "Are you still watching?", "Playback paused so episodes don’t play to an empty room.", behind = { FrameShade() }) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            PillButton("Continue watching", Icons.play, onClick = onContinue, focusRequester = fr, lead = true)
            PillButton("Back to browse", onClick = onBack)
        }
    }
    LaunchedEffect(Unit) { fr.focusSoon() }
}
