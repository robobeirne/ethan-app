package app.aurora.touch

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.silo.lounge.Answer
import app.aurora.silo.lounge.SeenDeck
import app.aurora.silo.lounge.Sitting
import app.aurora.silo.lounge.Swipe
import app.aurora.silo.today
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.Icons
import app.aurora.touch.design.LocalStill
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.design.tap
import app.aurora.touch.library.Books
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.abs

internal val SeenTint = Color(0xFF8CC8FF)
private const val PART = '\u001f'

/**
 * The sitting in hand, kept while the app runs so a look at a film's page does not lose it. The last answer is held
 * back: Silo hears of it when the next one is given or the page is left, so Undo takes it back without a trace.
 */
object SeenTable {
    var key: String? = null
    var sitting by mutableStateOf<Sitting?>(null)
    /** The skipped ids as they stood when the sitting began. */
    var skipped: List<String> = emptyList()
    /** How many of the sitting's answers Silo has been told. */
    var sent by mutableIntStateOf(0)
    /** Every title answered since the app started: a new sitting leaves them out, whether or not Silo has heard yet. */
    val answered = HashSet<String>()
    /** True once a mark has gone to Silo that other pages should hear of. */
    var told = false

    fun forget() { key = null; sitting = null; skipped = emptyList(); sent = 0; answered.clear(); told = false }

    fun skippedOf(env: TouchEnv): List<String> = env.keep["lounge.${env.store.profile?.id}.seenSkipped"].orEmpty().split(PART).filter { it.isNotEmpty() }
    private fun keep(env: TouchEnv, s: Sitting) { env.keep["lounge.${env.store.profile?.id}.seenSkipped"] = SeenDeck.remember(skipped, s).joinToString(PART.toString()) }

    fun deal(env: TouchEnv, owner: String, cards: List<Item>, was: List<String>) { key = owner; skipped = was; sent = 0; sitting = Sitting(cards) }

    fun answer(env: TouchEnv, swipe: Swipe) {
        val before = sitting ?: return
        val item = before.card ?: return
        // The answer before this one can no longer be taken back: Silo hears of it now.
        flush(env, before.answers.size)
        val after = before.answer(swipe)
        sitting = after
        if (swipe != Swipe.Skip) answered += item.id
        keep(env, after)
    }

    /** True while the last answer has not been sent, so it can be taken back. */
    val canUndo: Boolean get() = (sitting?.answers?.size ?: 0) > sent

    fun undo(env: TouchEnv) {
        val s = sitting?.takeIf { canUndo } ?: return
        s.last?.let { answered -= it.item.id }
        sitting = s.undo().also { keep(env, it) }
    }

    /** Tells Silo the answers up to [upTo], in the order they were given. */
    fun flush(env: TouchEnv, upTo: Int = sitting?.answers?.size ?: 0) {
        val s = sitting ?: return
        val due = s.answers.subList(sent.coerceAtMost(upTo), upTo).toList()
        sent = maxOf(sent, upTo)
        if (due.none { it.swipe != Swipe.Skip }) return
        Notice.scope.launch { due.forEach { send(env, it) } }
    }

    private suspend fun send(env: TouchEnv, answer: Answer) {
        if (answer.swipe == Swipe.Skip) return
        try {
            SeenDeck.send(env.catalog, answer)
            when (answer.swipe) {
                Swipe.Seen -> Changed.mark(listOf(answer.item), true)
                Swipe.MyList -> Listed.now[answer.item.detailTarget] = true
                Swipe.NotForMe -> Changed.hidden[answer.item.detailTarget] = true
                Swipe.Skip -> Unit
            }
            Books.forget(); told = true
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            answered -= answer.item.id
            Notice.show("Couldn't reach Silo. ${answer.item.title} was left as it was.")
        }
    }
}

/**
 * "Seen it?": the films nobody has said anything about, one poster at a time, the best known first. A swipe right marks
 * a film as seen, left turns it down, up saves it to My List and down passes; four buttons under the card do the same.
 * Thirty cards make a sitting.
 */
@Composable
internal fun SeenItScreen(width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val owner = Lounge.key(env)
    var state by remember { mutableStateOf<Load<Unit>>(if (SeenTable.key == owner && SeenTable.sitting != null) Load.Done(Unit) else Load.Waiting) }
    var deal by remember { mutableIntStateOf(0) }
    LaunchedEffect(owner, deal) {
        if (deal == 0 && SeenTable.key == owner && SeenTable.sitting != null) { state = Load.Done(Unit); return@LaunchedEffect }
        // Another profile's answers are its own.
        if (SeenTable.key != null && SeenTable.key != owner) SeenTable.forget()
        state = Load.Waiting
        state = try {
            val skipped = SeenTable.skippedOf(env)
            val cards = SeenDeck.deal(SeenDeck.shelf(env.catalog).filter { it.id !in SeenTable.answered }, skipped, today().year)
            SeenTable.deal(env, owner, cards, skipped)
            Load.Done(Unit)
        } catch (e: CancellationException) { throw e } catch (e: Exception) { Load.Failed(failureText(e)) }
    }
    // Leaving the page, or the app, is the end of taking back: what waits is sent, and the other pages read afresh.
    DisposableEffect(Unit) { onDispose { SeenTable.flush(env); if (SeenTable.told) { SeenTable.told = false; Fresh.ask() } } }
    OnLeave { SeenTable.flush(env) }

    val sitting = SeenTable.sitting
    val s = state
    val line = when {
        s !is Load.Done || sitting == null || sitting.cards.isEmpty() -> null
        sitting.over -> null
        else -> "Card ${sitting.answers.size + 1} of ${sitting.cards.size}"
    }
    LoungeFrame("Seen it?", line, SeenTint) {
        when {
            s is Load.Failed -> Problem(s.message, onRetry = { deal++ })
            s is Load.Waiting || sitting == null -> Waiting(Modifier.heightIn(min = 120.dp))
            sitting.cards.isEmpty() -> EmptyNote("Nothing left to ask about", "Every film in this library is marked as seen, saved to My List or turned down.", icon = Icons.checkCircle)
            sitting.over -> {
                T("That's the sitting", Type.page, Modifier.semantics { heading() })
                Gap(h = 8.dp)
                T(sitting.summary, Type.lead, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = G.lit(SeenTint))
                Gap(h = 8.dp)
                T("Films marked as seen never join Continue Watching.", Type.body)
                Gap(h = 24.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton("Another ${SeenDeck.SITTING}", Icons.restart, onClick = { SeenTable.flush(env); deal++ }, primary = true)
                    if (SeenTable.canUndo) PillButton("Undo", onClick = { SeenTable.undo(env) }, label = "Undo the last card")
                }
                Gap(h = 8.dp)
                PillButton("Back to the Lounge", onClick = { nav.back() })
            }
            else -> Deck(sitting, width, onAnswer = { SeenTable.answer(env, it) }, onUndo = { SeenTable.undo(env) }) { nav.open(Page.Title(it.detailTarget, it.title)) }
        }
    }
}

@Composable
private fun Deck(sitting: Sitting, width: Int, onAnswer: (Swipe) -> Unit, onUndo: () -> Unit, open: (Item) -> Unit) {
    val env = LocalEnv.current
    val card = sitting.card ?: return
    val still = LocalStill.current
    val scope = rememberCoroutineScope()
    // The room the card has: the window without the page's head, the words under the card and the buttons.
    // A phone on its side has no room for the buttons under the card: they stand beside it.
    val low = windowHigh() < 520
    val high = (windowHigh() - (if (low) 200 else if (isWide(width)) 430 else 450)).coerceIn(150, 560)
    val wideCard = (high * 2 / 3).coerceAtMost(width - 96)
    val drag = remember(card.id) { Animatable(Offset.Zero, Offset.VectorConverter) }
    fun way(at: Offset, far: Float): Swipe? = when {
        abs(at.x) >= abs(at.y) && at.x > far -> Swipe.Seen
        abs(at.x) >= abs(at.y) && at.x < -far -> Swipe.NotForMe
        abs(at.y) > abs(at.x) && at.y < -far -> Swipe.MyList
        abs(at.y) > abs(at.x) && at.y > far -> Swipe.Skip
        else -> null
    }
    val picture: @Composable () -> Unit = {
        Box(contentAlignment = Alignment.Center) {
            // The card underneath, a little of it showing.
            sitting.next?.let { under ->
                Art(env.catalog.imageUrl(under.posterUrl ?: under.seriesPosterUrl), "", Modifier.size(wideCard.dp, high.dp).graphicsLayer { alpha = 0.4f; scaleX = 0.94f; scaleY = 0.94f }.clip(RoundedCornerShape(G.rCard)))
            }
            Box(
                Modifier.size(wideCard.dp, high.dp)
                    .graphicsLayer { translationX = drag.value.x; translationY = drag.value.y; rotationZ = drag.value.x / 40f }
                    .clip(RoundedCornerShape(G.rCard)).background(G.surface)
                    .pointerInput(card.id) {
                        val far = 72.dp.toPx()
                        detectDragGestures(
                            onDragEnd = {
                                val swipe = way(drag.value, far)
                                scope.launch {
                                    if (swipe == null) { if (still) drag.snapTo(Offset.Zero) else drag.animateTo(Offset.Zero) }
                                    else { if (!still) drag.animateTo(drag.value * 3f); onAnswer(swipe) }
                                }
                            },
                            onDragCancel = { scope.launch { drag.snapTo(Offset.Zero) } },
                        ) { change, by -> change.consume(); scope.launch { drag.snapTo(drag.value + by) } }
                    }
                    .tap("${card.title}. Swipe right for Seen it, left for Not for me, up for My List, down to skip.", null, "Open its page") { open(card) },
            ) {
                Art(env.catalog.imageUrl(card.posterUrl ?: card.seriesPosterUrl), card.title, Modifier.fillMaxSize())
                // The answer the finger is heading for, named on the card while it is dragged.
                val heading = way(drag.value, with(androidx.compose.ui.platform.LocalDensity.current) { 72.dp.toPx() })
                if (heading != null) Box(Modifier.fillMaxSize().background(G.ground.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) { T(heading.words, Type.page, color = G.ink, align = TextAlign.Center) }
            }
        }
    }
    val words: @Composable () -> Unit = {
        T(card.title, Type.lead, Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, maxLines = 1, align = TextAlign.Center)
        T(listOfNotNull(card.year?.toString(), card.genres.take(2).joinToString(", ").ifEmpty { null }).joinToString(" · "), Type.caption, Modifier.fillMaxWidth(), maxLines = 1, align = TextAlign.Center)
        Gap(h = 12.dp)
        Column(Modifier.widthIn(max = 520.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(Swipe.NotForMe.words, onClick = { onAnswer(Swipe.NotForMe) }, modifier = Modifier.weight(1f))
                PillButton(Swipe.Seen.words, Icons.check, onClick = { onAnswer(Swipe.Seen) }, modifier = Modifier.weight(1f), primary = true)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(Swipe.Skip.words, onClick = { onAnswer(Swipe.Skip) }, modifier = Modifier.weight(1f))
                PillButton(Swipe.MyList.words, Icons.plus, onClick = { onAnswer(Swipe.MyList) }, modifier = Modifier.weight(1f), label = "Save to My List")
            }
            if (SeenTable.canUndo) sitting.last?.let { last ->
                PillButton("Undo: ${last.swipe.said}, ${last.item.title}", onClick = onUndo, modifier = Modifier.fillMaxWidth(), label = "Undo the last card: ${last.swipe.said}, ${last.item.title}")
            }
        }
    }
    if (low) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        picture()
        Column(Modifier.weight(1f, fill = false).widthIn(max = 520.dp), horizontalAlignment = Alignment.CenterHorizontally) { words() }
    } else Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { picture(); Gap(h = 12.dp); words() }
}
