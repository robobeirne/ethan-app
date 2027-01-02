package app.aurora.touch.title

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import app.aurora.silo.ExternalRating
import app.aurora.silo.Item
import app.aurora.silo.discover.Laurel
import app.aurora.silo.discover.Laurels
import app.aurora.silo.title.Verdict
import app.aurora.silo.title.Verdicts
import app.aurora.touch.KidsMode
import app.aurora.touch.LocalEnv
import app.aurora.touch.Prefs
import app.aurora.touch.design.G
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The gold of a laurel on a dark page and on a picture, and its darker cut for paper. */
internal val LAUREL = Color(0xFFE2B857)
internal val LAUREL_ON_PAPER = Color(0xFF7A5A0C)

/** The gold that reads on the page in use. */
internal val laurelInk: Color @Composable get() = if (G.light) LAUREL_ON_PAPER else LAUREL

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
            val a = (90f + side * turn) * (kotlin.math.PI.toFloat() / 180f)
            val at = Offset(centre.x + ring * kotlin.math.cos(a), centre.y + ring * kotlin.math.sin(a))
            // Each leaf leans out from the stem, tip up.
            rotate(90f + side * (turn + 62f), at) { drawOval(color, Offset(at.x - leaf.width * 0.15f, at.y - leaf.height / 2), leaf) }
        }
    }
}

/** The laurel mark by itself. */
@Composable
internal fun LaurelMark(size: Dp, color: Color = laurelInk, modifier: Modifier = Modifier) = Canvas(modifier.size(size)) { laurel(color) }

/** The verdict [item] has earned, where the setting is on and the page is no child's: a child's page shows no scores, so none of their verdicts. */
@Composable
internal fun verdictOf(item: Item, more: List<ExternalRating>): Verdict? {
    val on = Prefs.titleVerdict && !KidsMode.on && LocalEnv.current.store.profile?.isChild != true
    return remember(item, more, on) { if (on) Verdicts.of(item, more) else null }
}

/** [item]'s prizes. At once when the table has been read, which the first poster of the app sees to; else as soon as it is. */
@Composable
internal fun rememberLaurel(item: Item): Laurel? {
    val on = Prefs.titleAwards
    val laurel by produceState(if (on && Laurels.ready) Laurels.of(item) else null, item.id, item.imdbId, on) {
        value = if (!on) null else if (Laurels.ready) Laurels.of(item) else withContext(Dispatchers.Default) { Laurels.of(item) }
    }
    return laurel
}

/**
 * Under a title page's scores: the verdict the title has earned, as a small chip, and what it did at the
 * Academy Awards, behind a laurel. Where both do not fit on one line the prizes take the next. Nothing for a title with neither.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TitleHonours(item: Item, more: List<ExternalRating>, modifier: Modifier = Modifier) {
    val verdict = verdictOf(item, more)
    val laurel = rememberLaurel(item)
    if (verdict == null && laurel == null) return
    FlowRow(modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        if (verdict != null) VerdictChip(verdict)
        if (laurel != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LaurelMark(20.dp)
            T(laurel.line, Type.meta, color = G.ink, maxLines = 3)
        }
    }
}

/** The one word a title has earned. A screen reader says the rule with it. */
@Composable
internal fun VerdictChip(verdict: Verdict) {
    Box(Modifier.clip(G.pill).background(G.fill(0.16f)).padding(horizontal = 8.dp, vertical = 2.dp).semantics { contentDescription = "${verdict.label}. ${verdict.why}" }) {
        T(verdict.label, Type.caption, color = G.ink, maxLines = 1, weight = FontWeight.SemiBold)
    }
}

/** The same two things among the facts of About, each with its reason. */
@Composable
fun honourFacts(item: Item, more: List<ExternalRating>): List<Pair<String, String>> {
    val verdict = verdictOf(item, more)
    val laurel = rememberLaurel(item)
    return buildList {
        if (verdict != null) add("Verdict" to "${verdict.label}. ${verdict.why}")
        if (laurel != null) add("Academy Awards" to Laurels.told(laurel))
    }
}
