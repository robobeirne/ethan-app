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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.lounge.Question
import app.aurora.silo.lounge.Quiz
import app.aurora.silo.lounge.QuizKind
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.EmptyNote
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Today
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.delay

private val QuizTint: Color get() = G.accent

/**
 * Quiz Night: ten questions about the films on the server, twenty seconds each. A right
 * answer scores 100, and up to 100 more for speed. The day's first round is the same on
 * every screen in the house; New round deals another.
 */
@Composable
fun QuizScreen() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    var seed by rememberSaveable { mutableLongStateOf(Today.date.toEpochDay()) }
    val loader = rememberLoader(Triple("quiz", seed, graph.store.profile?.id to graph.demo)) { graph.lounge.quiz(seed) }
    var index by remember(seed) { mutableIntStateOf(0) }
    /** The answer given to this question: -1 when the clock ran out. */
    var picked by remember(seed) { mutableStateOf<Int?>(null) }
    var score by remember(seed) { mutableIntStateOf(0) }
    var right by remember(seed) { mutableIntStateOf(0) }
    var gained by remember(seed) { mutableIntStateOf(0) }
    var left by remember(seed) { mutableIntStateOf(Quiz.SECONDS) }
    val bestBefore = remember(seed) { graph.settings.quizBest }
    val answers = remember { List(4) { FocusRequester() } }
    val again = remember { FocusRequester() }

    app.aurora.tv.ui.theme.SkyBox {
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(QuizTint.copy(alpha = 0.22f), Color.Transparent), center = Offset(1700f, 0f), radius = 1300f)))
        when (val l = loader.load) {
            Load.Loading -> Centered { Spinner(36.dp) }
            is Load.Failed -> Centered { ErrorPanel(l.error, { loader.retry() }) }
            is Load.Ready -> {
                val qs = l.value
                val q = qs.getOrNull(index)
                when {
                    qs.size < 3 -> app.aurora.tv.ui.components.EmptySpot("Not enough films for a quiz yet", "Quiz Night writes its questions from the films on your server. It needs a few more of them.", app.aurora.tv.ui.components.Icons.film)
                    q == null -> {
                        LaunchedEffect(seed) { if (score > graph.settings.quizBest) graph.settings.quizBest = score; again.focusSoon() }
                        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                            MarqueeText("Final score", 28.sp, color = QuizTint)
                            MarqueeText(score.toString(), 84.sp)
                            T("$right of ${qs.size} right", Type.title)
                            Gap(h = 4.dp)
                            T(Quiz.verdict(right, qs.size), Type.body)
                            Gap(h = 4.dp)
                            T(when { score > bestBefore && bestBefore > 0 -> "A new best. The old one was $bestBefore."; score > bestBefore -> "Your first score on the board."; else -> "Your best: $bestBefore" }, Type.caption)
                            Gap(h = 16.dp)
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                PillButton("New round", Icons.restart, focusRequester = again, onClick = { seed += 1 })
                                PillButton("Back to the Lounge", onClick = { nav.back() })
                            }
                        }
                    }
                    else -> {
                        // The clock: one tick a second until an answer comes or time is up.
                        LaunchedEffect(seed, index) {
                            left = Quiz.SECONDS
                            while (left > 0 && picked == null) { delay(1000); if (picked == null) left-- }
                            if (picked == null) picked = -1
                        }
                        // The right answer shows for a moment, longer after a miss, then the next question.
                        LaunchedEffect(seed, index, picked) {
                            val p = picked ?: return@LaunchedEffect
                            delay(if (p == q.answer) 1500 else 2800)
                            picked = null; index++
                        }
                        LaunchedEffect(seed, index) { answers[0].focusSoon() }
                        fun answer(i: Int) {
                            if (picked != null) return
                            gained = Quiz.points(i == q.answer, left)
                            if (i == q.answer) { right++; score += gained }
                            picked = i
                        }
                        Column(Modifier.fillMaxSize().padding(start = G.contentX, end = G.safeX, top = G.safeTop + 8.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    MarqueeText("Quiz Night", 40.sp)
                                    T("Question ${index + 1} of ${qs.size}", Type.label, color = QuizTint)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    MarqueeText(score.toString(), 40.sp)
                                    T("points", Type.caption)
                                }
                            }
                            Gap(h = 8.dp)
                            TintBar(left / Quiz.SECONDS.toFloat(), if (left <= 5) G.poor else QuizTint, Modifier.fillMaxWidth())
                            Gap(h = 16.dp)
                            Row(Modifier.fillMaxWidth()) {
                                Exhibit(q, Modifier.width(430.dp).height(242.dp))
                                Gap(w = 24.dp)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    T(q.prompt, Type.headline, maxLines = 3)
                                    Gap(h = 2.dp)
                                    q.choices.forEachIndexed { i, c -> Answer("ABCD"[i], c, picked, i, q.answer, answers[i]) { answer(i) } }
                                }
                            }
                            Gap(h = 12.dp)
                            val p = picked
                            T(when {
                                p == null -> "$left seconds. A quick right answer scores more."
                                p == q.answer -> "Right. $gained points."
                                p < 0 -> "Time’s up. It was ${q.choices[q.answer]}."
                                else -> "It was ${q.choices[q.answer]}."
                            }, Type.title, color = when { p == null -> G.inkDim; p == q.answer -> G.good; else -> G.ink })
                        }
                    }
                }
            }
        }
    }
}

/** What the question is about: a picture, a line to read, or a plain card for the ones asked in words. */
@Composable
private fun Exhibit(q: Question, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(G.rCard)).background(Brush.linearGradient(listOf(Color(0xFF1D3344), Color(0xFF16181D)))), contentAlignment = Alignment.Center) {
        when {
            q.image != null -> Art(q.image, Modifier.fillMaxSize())
            q.detail != null -> T(q.detail!!, Type.title, Modifier.padding(24.dp), color = G.ink, maxLines = 9, align = TextAlign.Center, size = if (q.kind == QuizKind.Tagline) 20.sp else 16.sp)
            else -> Icon(if (q.kind == QuizKind.Longest) Icons.clock else Icons.calendar, 96.dp, Color.White.copy(alpha = 0.25f))
        }
    }
}

@Composable
private fun Answer(letter: Char, text: String, picked: Int?, index: Int, right: Int, fr: FocusRequester, onClick: () -> Unit) {
    val shown = picked != null
    val state = when { shown && index == right -> "Right answer"; shown && index == picked -> "Wrong"; else -> null }
    Focusable(onClick, Modifier.fillMaxWidth().height(44.dp), shape = RoundedCornerShape(G.rCard), scale = 1.03f, focusRequester = fr, label = listOfNotNull("$letter. $text", state).joinToString(". ")) { f ->
        val bg = when {
            shown && index == right -> G.good
            shown && index == picked -> G.poor
            f -> G.focus
            else -> G.fill(0.12f)
        }
        val ink = if (f || (shown && (index == right))) Color.Black else G.ink
        Row(Modifier.fillMaxSize().background(bg).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            MarqueeText(letter.toString(), 28.sp, Modifier.width(26.dp), color = ink)
            T(text, Type.title, color = ink, maxLines = 1, size = 16.sp)
        }
    }
}
