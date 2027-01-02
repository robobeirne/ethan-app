package app.aurora.tv.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.MONTHS
import app.aurora.silo.lounge.Quest
import app.aurora.silo.lounge.QuestWeek
import app.aurora.silo.lounge.Quests
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.CardRow
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.EmptySpot
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.PosterCard
import app.aurora.tv.ui.components.RowHeading
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.components.value
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

private val QUEST_TINTS = listOf(0xFF6FCF97, 0xFF56CCF2, 0xFFF2C94C).map { Color(it) }

private fun dayOf(d: LocalDate) = "${d.day} ${MONTHS[d.month.ordinal]}"

/** The one quiet line the Lounge's tile says about the week. It reads what is kept and asks for nothing more. */
@Composable
fun questsTileLine(): String {
    val graph = LocalGraph.current
    val week = rememberLoader("quests-line" to Triple(graph.store.profile?.id, graph.demo to graph.kids, graph.homeTick)) { graph.loungeTwo.quests() }.load.value
    return Quests.line(week, graph.settings.questStamps)
}

/**
 * Weekly quests: three small challenges, the same for everyone on this server, Monday to Sunday.
 * Each shows how far along it is and a row of titles that would complete it. Three of three
 * stamps the week. Counted from Silo's watch history, so nothing here asks to be looked at.
 */
@Composable
fun QuestsScreen() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val loader = rememberLoader("quests" to Triple(graph.store.profile?.id, graph.demo to graph.kids, graph.homeTick)) { graph.loungeTwo.quests() }
    // The quest whose titles show, and what held focus last: Back from a title's page lands on its poster.
    var at by rememberSaveable { mutableIntStateOf(0) }
    var last by rememberSaveable { mutableStateOf<String?>(null) }
    val cards = remember { List(Quests.PER_WEEK) { FocusRequester() } }
    val posters = remember { HashMap<String, FocusRequester>() }
    app.aurora.tv.ui.theme.SkyBox {
        when (val l = loader.load) {
            Load.Loading -> Centered { Spinner(36.dp) }
            is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
            is Load.Ready -> {
                val week = l.value
                if (week.quests.isEmpty()) EmptySpot("No quests this week", "Quests are drawn from your shelf. They begin once it holds five titles of a kind.", Icons.flag)
                else {
                    val stamps = graph.settings.questStamps
                    Column(Modifier.fillMaxSize().padding(top = G.safeTop + 8.dp)) {
                        Row(Modifier.padding(start = G.contentX, end = G.safeX).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                MarqueeText("Quests", 40.sp)
                                T("${dayOf(week.week.monday)} to ${dayOf(week.week.sunday)}. " + (if (week.stamped) "All three done: the week is stamped." else "${week.done} of ${week.quests.size} done."), Type.body, maxLines = 1)
                                T(Quests.stampLine(stamps), Type.caption, maxLines = 1)
                            }
                            WeekStamp(week)
                        }
                        Gap(h = 12.dp)
                        Row(Modifier.padding(start = G.contentX, end = G.safeX).fillMaxWidth().height(104.dp), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                            week.quests.forEachIndexed { i, q ->
                                QuestCard(q, QUEST_TINTS[i % QUEST_TINTS.size], Modifier.weight(1f).fillMaxSize(), cards[i], onFocus = { at = i; last = "quest:$i" }) {
                                    // OK steps down to the quest's titles.
                                    val first = (if (q.done) q.by else q.picks).firstOrNull()?.id
                                    scope.launch { first?.let { posters[it] }?.focusSoon() }
                                }
                            }
                        }
                        Gap(h = 16.dp)
                        val q = week.quests[at.coerceIn(0, week.quests.lastIndex)]
                        val shown = if (q.done) q.by else q.picks
                        RowHeading(when {
                            q.done -> "Done with"
                            shown.isEmpty() -> "Nothing unwatched on your shelf would do it this week"
                            q.have > 0 -> "One of these would finish it"
                            else -> "Any of these would do it"
                        })
                        CardRow(contentPadding = PaddingValues(start = G.contentX, end = G.safeX, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                            items(shown, key = { "${q.id}:${it.id}" }) { item ->
                                PosterCard(item, { openItem(nav, item, false) }, focusRequester = posters.at(item.id), onFocus = { if (it) last = item.id })
                            }
                        }
                    }
                    LaunchedEffect(week.week) {
                        val back = last
                        val to = when {
                            back == null -> cards[0]
                            back.startsWith("quest:") -> cards.getOrNull(back.removePrefix("quest:").toIntOrNull() ?: 0) ?: cards[0]
                            else -> posters[back] ?: cards[at.coerceIn(0, week.quests.lastIndex)]
                        }
                        if (!to.focusSoon()) cards[0].focusSoon()
                    }
                }
            }
        }
    }
}

/** One quest: a ring that fills as it is answered and closes on a tick, its name, and how far along it is. */
@Composable
private fun QuestCard(q: Quest, tint: Color, modifier: Modifier, fr: FocusRequester, onFocus: () -> Unit, onClick: () -> Unit) {
    Focusable(onClick, modifier, shape = RoundedCornerShape(G.rCard), scale = 1.03f, focusRequester = fr, onFocus = { if (it) onFocus() },
        label = "${q.name}. ${if (q.done) "Done" else "${q.have} of ${q.need}"}") { f ->
        Box(Modifier.fillMaxSize().background(if (q.done) tint.copy(alpha = 0.18f).compositeOver(G.surface) else if (f) G.fill(0.16f) else G.fill(0.08f)))
        Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                val rest = G.fill(0.2f)
                Canvas(Modifier.fillMaxSize()) {
                    val w = 4.dp.toPx()
                    val inset = Offset(w / 2, w / 2)
                    val arc = Size(size.width - w, size.height - w)
                    if (q.done) drawCircle(tint, size.minDimension / 2 - w)
                    drawArc(rest, 0f, 360f, false, inset, arc, style = Stroke(w))
                    if (q.progress > 0f) drawArc(tint, -90f, 360f * q.progress, false, inset, arc, style = Stroke(w, cap = StrokeCap.Round))
                }
                Icon(if (q.done) Icons.check else badgeIcon(q.icon), 24.dp, if (q.done) Color(0xFF1A1A1C) else G.inkDim)
            }
            Gap(w = 12.dp)
            Column(Modifier.weight(1f)) {
                T(q.name, Type.label, maxLines = 3, color = G.ink)
                Gap(h = 4.dp)
                T(q.count, Type.caption, maxLines = 1, color = if (q.done) G.ink else G.muted)
            }
        }
    }
}

/** The week's stamp: an outline while the week is open, inked once all three are done. */
@Composable
private fun WeekStamp(week: QuestWeek) {
    val ink = if (week.stamped) Color(0xFFF2C94C) else G.muted
    Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 2.dp.toPx()
            drawCircle(ink.copy(alpha = if (week.stamped) 0.16f else 0f), size.minDimension / 2 - w)
            drawCircle(ink, size.minDimension / 2 - w, style = Stroke(w))
            drawCircle(ink.copy(alpha = 0.5f), size.minDimension / 2 - w * 4, style = Stroke(w / 2))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            T("Week ${week.week.week}", Type.label, size = 14.sp, color = ink, maxLines = 1)
            T(if (week.stamped) "Stamped" else "${week.done} of ${week.quests.size}", Type.caption, color = ink, maxLines = 1)
        }
    }
}

/** The place of a card, made the first time it is asked for. */
private fun MutableMap<String, FocusRequester>.at(key: String): FocusRequester = getOrPut(key) { FocusRequester() }
