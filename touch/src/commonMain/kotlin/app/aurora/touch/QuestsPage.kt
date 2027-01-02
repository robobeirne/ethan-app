package app.aurora.touch

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.aurora.silo.MONTHS
import app.aurora.silo.lounge.Quest
import app.aurora.silo.lounge.QuestWeek
import app.aurora.silo.lounge.Quests
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.Icons
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import kotlinx.datetime.LocalDate

private val QuestGreen = Color(0xFF6FCF97)
private val StampGold = Color(0xFFF2C94C)
private val QUEST_TINTS = listOf(0xFF6FCF97, 0xFF56CCF2, 0xFFF2C94C).map { Color(it) }

private fun dayOf(d: LocalDate) = "${d.day} ${MONTHS[d.month.ordinal]}"

private fun questIcon(name: String): ImageVector = when (name) {
    "play" -> Icons.play; "film" -> Icons.film; "star" -> Icons.star; "tv" -> Icons.tv
    "grid" -> Icons.grid; "clock" -> Icons.clock; "reel" -> Icons.reel; "globe" -> Icons.globe
    "subtitles" -> Icons.subtitles; "bolt" -> Icons.bolt; "calendar" -> Icons.calendar; "moon" -> Icons.moon
    "thumb" -> Icons.thumbUp; "flag" -> Icons.flag; "trophy" -> Icons.trophy; "crown" -> Icons.crown
    "gift" -> Icons.gift; else -> Icons.star
}

/** The one quiet line the Lounge's tile says about the week. */
@Composable
internal fun questsTileLine(): String {
    val env = LocalEnv.current
    val plays by env.playbacks.collectAsState()
    val week = (rememberLoad(LoungeTwo.key(env), plays) { LoungeTwo.quests(env) }.state as? Load.Done)?.value
    return Quests.line(week, LoungeTwo.stamps(env))
}

/**
 * Weekly quests: three small challenges, the same for everyone on this server, Monday to Sunday.
 * Each shows how far along it is and a row of titles that would complete it. Three of three
 * stamps the week. Counted from Silo's watch history, so nothing here asks to be looked at.
 */
@Composable
internal fun QuestsPage(width: Int) {
    val env = LocalEnv.current
    val plays by env.playbacks.collectAsState()
    val load = rememberLoad(LoungeTwo.key(env), plays) { LoungeTwo.quests(env) }
    val week = (load.state as? Load.Done)?.value
    TwoPage("Quests", week?.takeIf { it.quests.isNotEmpty() }?.let {
        "${dayOf(it.week.monday)} to ${dayOf(it.week.sunday)}. " + if (it.stamped) "All three done: the week is stamped." else "${it.done} of ${it.quests.size} done."
    }, QuestGreen) {
        TwoAnswer(load) { w ->
            if (w.quests.isEmpty()) { EmptyNote("No quests this week", "Quests are drawn from your shelf. They begin once it holds five titles of a kind.", icon = Icons.flag); return@TwoAnswer }
            StampLine(w, LoungeTwo.stamps(env))
            // A tablet has room for the three side by side, each over its own titles.
            if (isWide(width)) {
                Gap(h = 16.dp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    w.quests.forEachIndexed { i, q -> QuestBlock(q, QUEST_TINTS[i % QUEST_TINTS.size], 112.dp, Modifier.weight(1f)) }
                }
            } else w.quests.forEachIndexed { i, q ->
                Gap(h = 16.dp)
                QuestBlock(q, QUEST_TINTS[i % QUEST_TINTS.size], if (app.aurora.touch.design.LocalRoomy.current) 112.dp else 88.dp, Modifier.fillMaxWidth())
            }
        }
    }
}

/** A quest with the titles under it: those that would complete it, or those that did. */
@Composable
private fun QuestBlock(q: Quest, tint: Color, card: androidx.compose.ui.unit.Dp, modifier: Modifier) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    Column(modifier) {
        QuestCard(q, tint)
        val shown = if (q.done) q.by else q.picks
        T(when {
            q.done -> "Done with"
            shown.isEmpty() -> "Nothing unwatched on your shelf would do it this week."
            q.have > 0 -> "One of these would finish it"
            else -> "Any of these would do it"
        }, Type.meta, Modifier.padding(top = 12.dp, bottom = 8.dp))
        if (shown.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
            items(shown, key = { "${q.id}:${it.id}" }) { item ->
                PosterCard(item, env.catalog, Modifier.width(card), named = false) { nav.open(Page.Title(item.detailTarget, item.title)) }
            }
        }
    }
}

/** One quest: a ring that fills as it is answered and closes on a tick, its name, and how far along it is. */
@Composable
private fun QuestCard(q: Quest, tint: Color) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 104.dp).clip(RoundedCornerShape(G.rCard)).background(if (q.done) tint.copy(alpha = 0.18f).compositeOver(G.surface) else G.fill(0.08f)).padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) { heading(); contentDescription = "${q.name}. ${if (q.done) "Done" else "${q.have} of ${q.need}"}" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
            val rest = G.fill(0.2f)
            Canvas(Modifier.fillMaxSize()) {
                val w = 4.dp.toPx()
                val inset = Offset(w / 2, w / 2)
                val arc = Size(size.width - w, size.height - w)
                if (q.done) drawCircle(tint, size.minDimension / 2 - w)
                drawArc(rest, 0f, 360f, false, inset, arc, style = Stroke(w))
                if (q.progress > 0f) drawArc(tint, -90f, 360f * q.progress, false, inset, arc, style = Stroke(w, cap = StrokeCap.Round))
            }
            Icon(if (q.done) Icons.check else questIcon(q.icon), null, Modifier.size(24.dp), tint = if (q.done) Color(0xFF1A1A1C) else G.inkDim)
        }
        Gap(w = 12.dp)
        Column(Modifier.weight(1f).clearAndSetSemantics { }) {
            T(q.name, Type.title, maxLines = 3)
            T(q.count, Type.caption, color = if (q.done) G.ink else G.inkDim, maxLines = 1)
        }
    }
}

/** The stamps so far, and this week's: an outline while the week is open, inked once all three are done. */
@Composable
private fun StampLine(week: QuestWeek, stamps: String) {
    val ink = if (week.stamped) StampGold else G.inkDim
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val w = 2.dp.toPx()
                drawCircle(ink.copy(alpha = if (week.stamped) 0.16f else 0f), size.minDimension / 2 - w)
                drawCircle(ink, size.minDimension / 2 - w, style = Stroke(w))
            }
            Icon(if (week.stamped) Icons.check else Icons.flag, null, Modifier.size(24.dp), tint = ink)
        }
        Gap(w = 12.dp)
        Column(Modifier.weight(1f)) {
            T("Week ${week.week.week}" + if (week.stamped) ": stamped" else "", Type.title, maxLines = 1)
            T(Quests.stampLine(stamps), Type.caption, color = G.inkDim, maxLines = 2)
        }
    }
}
