package app.aurora.tv.ui.title

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.silo.discover.Laurel
import app.aurora.silo.discover.Laurels
import app.aurora.silo.title.Verdict
import app.aurora.silo.title.Verdicts
import app.aurora.tv.Graph
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.MoreScores
import app.aurora.tv.ui.components.billDim
import app.aurora.tv.ui.components.billInk
import app.aurora.tv.ui.components.fillHere
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The gold of a laurel, on a picture and on the page alike. */
internal val LAUREL = Color(0xFFE2B857)

/** How high the line of [TitleHonours] stands, with the air over it. */
private val LINE = 24.dp
private val AIR = 8.dp

/**
 * A wreath of two laurel branches, drawn here: leaves along an open ring, the stems meeting at the foot.
 * It is the app's own mark for a film the Academy honoured, and no picture of anything the Academy owns.
 */
internal fun DrawScope.laurel(color: Color, centre: Offset = center, radius: Float = size.minDimension / 2) {
    val ring = radius * 0.72f
    val leaf = Size(radius * 0.46f, radius * 0.20f)
    for (side in intArrayOf(-1, 1)) {
        // The stem: from the foot up its side, most of the way to the top.
        drawArc(color, startAngle = if (side > 0) 94f else -54f, sweepAngle = 140f, useCenter = false, topLeft = Offset(centre.x - ring, centre.y - ring), size = Size(ring * 2, ring * 2),
            style = Stroke(width = radius * 0.07f, cap = StrokeCap.Round))
        for (i in 0 until 6) {
            // Up the side from near the foot, in degrees from straight down.
            val turn = 14f + i * 27f
            val a = Math.toRadians((90f + side * turn).toDouble())
            val at = Offset(centre.x + ring * kotlin.math.cos(a).toFloat(), centre.y + ring * kotlin.math.sin(a).toFloat())
            // Each leaf leans out from the stem, tip up.
            rotate(90f + side * (turn + 62f), at) { drawOval(color, Offset(at.x - leaf.width * 0.15f, at.y - leaf.height / 2), leaf) }
        }
    }
}

/** The laurel mark by itself. */
@Composable
internal fun LaurelMark(size: Dp, color: Color = LAUREL, modifier: Modifier = Modifier) = Canvas(modifier.size(size)) { laurel(color) }

/** What the page may say of [item]: its verdict, where scores may show, and what the Academy did for it. */
internal fun verdictOf(graph: Graph, item: Item, more: List<app.aurora.silo.ExternalRating> = emptyList()): Verdict? =
    if (graph.settings.titleVerdict && graph.settings.showScores && !graph.kids && graph.store.profile?.isChild != true) Verdicts.of(item, more) else null

/** [item]'s prizes. At once when the table has been read, which the first poster of the app sees to; else as soon as it is. */
@Composable
internal fun rememberLaurel(item: Item): Laurel? {
    val graph = LocalGraph.current
    val on = graph.settings.titleAwards
    val laurel by produceState(if (on && Laurels.ready) Laurels.of(item) else null, item.id, item.imdbId, on) {
        value = if (!on) null else if (Laurels.ready) Laurels.of(item) else withContext(Dispatchers.Default) { Laurels.of(item) }
    }
    return laurel
}

/** The room [TitleHonours] will take on the page of [item], from what is known before the page is there. */
internal fun honoursHigh(graph: Graph, item: Item?): Dp {
    if (item == null) return 0.dp
    val any = verdictOf(graph, item) != null || (graph.settings.titleAwards && Laurels.ready && Laurels.of(item) != null)
    return if (any) AIR + LINE else 0.dp
}

/**
 * One line under a title page's facts: the verdict the title has earned, as a small chip, and what it did at the
 * Academy Awards, behind a laurel. Nothing for a title with neither.
 */
@Composable
internal fun TitleHonours(item: Item, more: MoreScores) {
    val graph = LocalGraph.current
    val verdict = remember(item, more.ratings, graph.settings.titleVerdict, graph.settings.showScores, graph.kids) { verdictOf(graph, item, more.ratings) }
    val laurel = rememberLaurel(item)
    if (verdict == null && laurel == null) return
    Column {
        Gap(h = AIR)
        Row(Modifier.heightIn(min = LINE), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (verdict != null) VerdictChip(verdict)
            if (laurel != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LaurelMark(20.dp)
                T(laurel.line, Type.caption, color = billInk(), maxLines = 1)
            }
        }
    }
}

/** The one word a title has earned. A screen reader says the rule with it. */
@Composable
internal fun VerdictChip(verdict: Verdict) {
    Box(Modifier.background(fillHere(0.16f), G.pill).padding(horizontal = 8.dp, vertical = 2.dp).semantics { contentDescription = "${verdict.label}. ${verdict.why}" }) {
        T(verdict.label, Type.caption, color = billInk(), maxLines = 1, weight = FontWeight.SemiBold)
    }
}

/** The same two things among the facts of Details, each with its reason. */
@Composable
internal fun HonourFacts(item: Item, more: MoreScores) {
    val graph = LocalGraph.current
    val verdict = remember(item, more.ratings, graph.settings.titleVerdict, graph.settings.showScores, graph.kids) { verdictOf(graph, item, more.ratings) }
    val laurel = rememberLaurel(item)
    if (verdict != null) Said("Verdict", "${verdict.label}. ${verdict.why}")
    if (laurel != null) Said("Academy Awards", buildString {
        if (laurel.wins > 0) append("Won ${laurel.wins}: " + laurel.wonNames.joinToString(", ").ifEmpty { "a prize of its year" } + ".")
        if (laurel.lost.isNotEmpty()) { if (isNotEmpty()) append('\n'); append("Nominated${if (laurel.wins > 0) " as well" else ""} for ${laurel.lost.length}: " + laurel.lostNames.joinToString(", ").ifEmpty { "a prize of its year" } + ".") }
    })
}

@Composable
private fun Said(label: String, value: String) {
    Column {
        T(label, Type.caption)
        Gap(h = 4.dp)
        T(value, Type.meta, color = G.ink, maxLines = 6)
    }
}
