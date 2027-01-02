package app.aurora.tv.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.Item
import app.aurora.silo.lounge.Answer
import app.aurora.silo.lounge.SeenDeck
import app.aurora.silo.lounge.Sitting
import app.aurora.silo.lounge.Swipe
import app.aurora.tv.Graph
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.EmptySpot
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Listed
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.Undo
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.loaderDispatcher
import app.aurora.tv.ui.components.runtimeText
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Today
import app.aurora.tv.ui.theme.Type
import app.aurora.tv.ui.theme.tint as asShown
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import android.view.KeyEvent as AKey

internal val SeenTint = Color(0xFF8CC8FF)
private const val PART = '\u001f'

/** The sitting in hand, kept while the app runs so a look at a film's page does not lose it. */
internal object SeenItKept {
    var key: String? = null
    var sitting by mutableStateOf<Sitting?>(null)
    /** The skipped ids as they stood when the sitting began. */
    var skipped: List<String> = emptyList()
    /** Every title answered since the app started: a new sitting leaves them out, whether or not Silo has heard yet. */
    val answered = HashSet<String>()
    /** Tests start from nothing. */
    fun forget() { key = null; sitting = null; skipped = emptyList(); answered.clear() }
}

private fun skippedOf(graph: Graph): List<String> = graph.settings.seenSkipped.split(PART).filter { it.isNotEmpty() }

/**
 * "Seen it?": the films nobody has said anything about, one poster at a time, the best known first. Right marks a film
 * as seen, left turns it down, up saves it to My List and down passes. Thirty cards make a sitting.
 *
 * Each answer reaches Silo only when the next one is given or its time is up, so the Menu key can take the last one back
 * and nothing is left behind in the watch history.
 */
@Composable
fun SeenItScreen() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val key = "${graph.demo}|${graph.store.profile?.id}"
    var state by remember { mutableStateOf<Any?>(if (SeenItKept.key == key && SeenItKept.sitting != null) Unit else null) } // null loading, Unit ready, Throwable failed
    var deal by remember { mutableIntStateOf(0) }
    val card = remember { FocusRequester() }
    val again = remember { FocusRequester() }

    LaunchedEffect(key, deal) {
        if (deal == 0 && SeenItKept.key == key && SeenItKept.sitting != null) { state = Unit; return@LaunchedEffect }
        state = null
        state = try {
            val skipped = skippedOf(graph)
            val cards = withContext(loaderDispatcher) { SeenDeck.deal(SeenDeck.shelf(graph.catalog).filter { it.id !in SeenItKept.answered }, skipped, Today.date.year) }
            SeenItKept.key = key; SeenItKept.skipped = skipped; SeenItKept.sitting = Sitting(cards)
        } catch (e: CancellationException) { throw e } catch (e: Exception) { e }
    }

    fun answer(swipe: Swipe) {
        val before = SeenItKept.sitting ?: return
        val item = before.card ?: return
        val after = before.answer(swipe)
        val given = after.last ?: return
        fun keep(s: Sitting) { graph.settings.seenSkipped = SeenDeck.remember(SeenItKept.skipped, s).joinToString(PART.toString()) }
        SeenItKept.sitting = after
        // A card passed over comes round again; one that was answered does not, whether or not Silo has heard yet.
        if (swipe != Swipe.Skip) SeenItKept.answered += item.id
        keep(after)
        Undo.later("${swipe.said}: ${item.title}", item.title, back = {
            // Only while it is still the last answer: the card comes back on top.
            SeenItKept.sitting?.takeIf { it.last === given }?.let { val s = it.undo(); SeenItKept.sitting = s; SeenItKept.answered -= item.id; keep(s) }
        }) { send(graph, given) }
    }

    app.aurora.tv.ui.theme.SkyBox(follow = true) {
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(SeenTint.copy(alpha = 0.14f), Color.Transparent), center = Offset(960f, 0f), radius = 1100f)))
        val sitting = SeenItKept.sitting
        when {
            state is Throwable -> Centered { ErrorPanel(state as Throwable, { deal++ }) }
            state == null || sitting == null -> Centered { Spinner(36.dp) }
            sitting.cards.isEmpty() -> EmptySpot("Nothing left to ask about", "Every film in this library is marked as seen, saved to My List or turned down.", Icons.check)
            sitting.over -> {
                Column(Modifier.fillMaxSize().padding(start = G.contentX, end = G.safeX), verticalArrangement = Arrangement.Center) {
                    MarqueeText("That’s the sitting", 40.sp)
                    Gap(h = 8.dp)
                    T(sitting.summary, Type.headline, color = G.asShown(SeenTint))
                    Gap(h = 8.dp)
                    T("Seen films leave Continue Watching alone and count in your taste. Menu takes the last card back.", Type.body)
                    Gap(h = 24.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PillButton("Another ${SeenDeck.SITTING}", Icons.restart, focusRequester = again, onClick = { Undo.flush(); deal++ })
                        PillButton("Back to the Lounge", onClick = { nav.back() })
                    }
                }
                LaunchedEffect(Unit) { again.focusSoon() }
            }
            else -> {
                val now = sitting.card!!
                Column(Modifier.padding(start = G.contentX, top = G.safeTop + 8.dp).width(300.dp)) {
                    MarqueeText("Seen it?", 40.sp)
                    T("Card ${sitting.answers.size + 1} of ${sitting.cards.size}", Type.label, color = G.asShown(SeenTint))
                    Gap(h = 8.dp)
                    T("OK opens the film’s page. Menu takes the last card back.", Type.body)
                }
                // Clear of the line at the top of the screen that offers the last card back.
                Column(Modifier.fillMaxSize().padding(top = G.safeTop + 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Way(Swipe.MyList, 0)
                    Gap(h = 8.dp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(168.dp), contentAlignment = Alignment.CenterEnd) { Way(Swipe.NotForMe, 3) }
                        Gap(w = 24.dp)
                        Box {
                            // The card underneath, a little of it showing.
                            sitting.next?.let { under -> Art(under.posterUrl ?: under.seriesPosterUrl, Modifier.size(CARD_W, CARD_H).offset(x = 12.dp, y = 8.dp).graphicsLayer { alpha = 0.45f }.clip(RoundedCornerShape(G.rCard))) }
                            Focusable({ nav.go(Route.Details(now.detailTarget)) }, Modifier.size(CARD_W, CARD_H).onPreviewKeyEvent { ev ->
                                val swipe = when (ev.key.nativeKeyCode) {
                                    AKey.KEYCODE_DPAD_RIGHT -> Swipe.Seen
                                    AKey.KEYCODE_DPAD_LEFT -> Swipe.NotForMe
                                    AKey.KEYCODE_DPAD_UP -> Swipe.MyList
                                    AKey.KEYCODE_DPAD_DOWN -> Swipe.Skip
                                    else -> return@onPreviewKeyEvent false
                                }
                                // One press, one card: a key held down answers nothing more.
                                if (ev.type == KeyEventType.KeyDown && ev.nativeKeyEvent.repeatCount == 0) answer(swipe)
                                true
                            }, shape = RoundedCornerShape(G.rCard), scale = 1.03f, focusRequester = card, aura = now.posterUrl,
                                label = "${now.title}. Right for Seen it, left for Not for me, up for My List, down to skip. OK opens its page.") {
                                Crossfade(now, animationSpec = tween(G.fast), label = "card") { shown ->
                                    Box(Modifier.fillMaxSize().background(G.artShade)) {
                                        Art(shown.posterUrl ?: shown.seriesPosterUrl, Modifier.fillMaxSize())
                                        if (shown.posterUrl == null) T(shown.title, Type.title, Modifier.align(Alignment.Center).padding(12.dp), color = G.ink, maxLines = 4, align = TextAlign.Center)
                                    }
                                }
                            }
                        }
                        Gap(w = 24.dp)
                        Box(Modifier.width(168.dp), contentAlignment = Alignment.CenterStart) { Way(Swipe.Seen, 1) }
                    }
                    Gap(h = 8.dp)
                    T(now.title, Type.title, Modifier.width(520.dp), maxLines = 1, align = TextAlign.Center)
                    T(listOfNotNull(now.year?.toString(), runtimeText(now.totalSeconds).ifEmpty { null }, now.genres.take(2).joinToString(", ").ifEmpty { null }).joinToString(" · "), Type.caption, maxLines = 1)
                    Gap(h = 8.dp)
                    Way(Swipe.Skip, 2)
                }
                LaunchedEffect(Unit) { card.focusSoon() }
            }
        }
    }
}

private val CARD_W = 180.dp
private val CARD_H = 270.dp

/** Tells Silo one answer. A failure is said here, and the card is asked about again another day. */
private suspend fun send(graph: Graph, answer: Answer) {
    try {
        SeenDeck.send(graph.catalog, answer)
        when (answer.swipe) {
            Swipe.Seen -> { PassportKept.marks++; graph.forgetHome() }
            Swipe.MyList -> Listed.now[answer.item.detailTarget] = true
            else -> Unit
        }
        if (answer.swipe != Swipe.Skip) graph.forgetDiscovery()
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        SeenItKept.answered -= answer.item.id
        if (answer.swipe != Swipe.Skip) Toast.show("Couldn’t reach Silo. ${answer.item.title} was left as it was.")
    }
}

/** One way to answer, with the arrow that gives it. [side] turns the arrow: 0 up, 1 right, 2 down, 3 left. */
@Composable
private fun Way(swipe: Swipe, side: Int) {
    val ink = G.ink
    Row(Modifier.clip(G.pill).background(G.fill(0.10f)).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (side != 1) { Arrow(side, ink); Gap(w = 8.dp) }
        T(swipe.words, Type.label, maxLines = 1)
        if (side == 1) { Gap(w = 8.dp); Arrow(side, ink) }
    }
}

@Composable
internal fun Arrow(side: Int, color: Color) {
    Canvas(Modifier.size(12.dp).graphicsLayer { rotationZ = side * 90f }) {
        drawPath(Path().apply { moveTo(size.width / 2, size.height * 0.1f); lineTo(size.width * 0.95f, size.height * 0.9f); lineTo(size.width * 0.05f, size.height * 0.9f); close() }, color)
    }
}
