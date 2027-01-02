package app.aurora.tv.ui.title

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aurora.silo.CastMember
import app.aurora.silo.Item
import app.aurora.silo.discover.Honour
import app.aurora.silo.discover.Laurel
import app.aurora.silo.title.CastAges
import app.aurora.silo.title.Life
import app.aurora.silo.title.SeenIn
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type

/** What a cast row may say under its names: each person's line of ages by their id, and the film's prizes. */
internal class CastNotes(val ages: Map<String, String>, val laurel: Laurel?) {
    fun age(p: CastMember): String? = p.personId?.let(ages::get)
    fun honour(p: CastMember): Honour? = laurel?.honour(p.name)
}

internal val LocalCastNotes = compositionLocalOf<CastNotes?> { null }

/** The people a title page's cast row shows, as the row picks them. */
private fun shown(item: Item): List<String> =
    (item.cast.take(16).mapNotNull { it.personId } + item.crew.filter { it.job in setOf("Director", "Creator", "Writer", "Screenplay") }.mapNotNull { it.personId }).distinct()

/**
 * Gives the cast row inside it the ages of its people and the prizes of its film. The dates come from Silo, one
 * question a person and four at a time, and are kept on this Fire TV: the second visit asks nobody.
 * "Here" is the day the film came out, or the day [episode], the one a series' page is on, first aired.
 */
@Composable
internal fun CastHere(item: Item, episode: Item?, content: @Composable () -> Unit) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val on = graph.settings.castAges
    val lives by produceState(emptyMap<String, Life>(), item.id, on, graph.demo) {
        if (!on) { value = emptyMap(); return@produceState }
        val ids = shown(item)
        val book = TitleBook.people(context); val house = TitleBook.house(graph)
        value = book.kept(house, ids)
        if (value.size < ids.size) value = book.lives(graph.catalog, house, ids)
    }
    val laurel = rememberLaurel(item)
    val notes = remember(lives, laurel, item.id, episode?.id) {
        val here = CastAges.here(item, episode)
        CastNotes(lives.mapNotNull { (id, life) -> CastAges.line(life, here)?.let { id to it } }.toMap(), laurel)
    }
    CompositionLocalProvider(LocalCastNotes provides notes, content = content)
}

/** Under a name in the cast row: "34 here, 61 now", and what the Academy did for this person on this film. */
@Composable
internal fun CastNote(p: CastMember) {
    val notes = LocalCastNotes.current ?: return
    notes.age(p)?.let { T(it, Type.caption, color = G.inkDim, maxLines = 2, align = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
    notes.honour(p)?.let { T(honourWords(it), Type.caption, color = LAUREL, maxLines = 2, align = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
}

/** Short enough to stand on one line under a face. The laurel on the face and the film's own line say which prize. */
private fun honourWords(h: Honour) = if (h == Honour.Won) "Oscar for this" else "Nominated"
private fun honourSpoken(h: Honour) = if (h == Honour.Won) "won an Oscar for this film" else "nominated for an Oscar for this film"

/** What a screen reader says for a face: [label], then the ages and the prize. */
@Composable
internal fun castSpoken(p: CastMember, label: String): String {
    val notes = LocalCastNotes.current ?: return label
    return listOfNotNull(label, notes.age(p)?.let(CastAges::spoken), notes.honour(p)?.let(::honourSpoken)).joinToString(", ")
}

/**
 * The small laurel on a face [face] wide that heads a column: gold for the person who won for this very film,
 * a gold ring for a nominee. It stands on the face's lower right edge.
 */
@Composable
internal fun laurelOn(on: Modifier, p: CastMember, face: Dp): Modifier {
    val honour = LocalCastNotes.current?.honour(p) ?: return on
    val ground = G.ground
    return on.drawWithContent {
        drawContent()
        val r = 14.dp.toPx()
        val at = Offset(face.toPx() - r, face.toPx() - r)
        drawCircle(if (honour == Honour.Won) LAUREL else ground, r, at)
        drawCircle(if (honour == Honour.Won) ground else LAUREL, r, at, style = Stroke(2.dp.toPx()))
        laurel(if (honour == Honour.Won) Color(0xFF1B1405) else LAUREL, at, r * 0.86f)
    }
}

/** The face of the pause card's cast row that has focus. One such row is on the screen at a time. */
private val faceOn = mutableStateOf<CastMember?>(null)

/** Notes which of the pause card's faces has focus, for [SeenLine]. */
@Composable
internal fun SeenFace(p: CastMember, content: @Composable () -> Unit) = Box(Modifier.onFocusChanged { if (it.hasFocus) faceOn.value = p }) { content() }

/**
 * Under the pause card's cast: "You saw Mara Ellison in Ninefold and Lowtide", for the face in focus, from the titles
 * with that person which this profile has watched. Asked of Silo once focus rests, and once a person. The line keeps its
 * room whether it has words or not, so the card never moves.
 */
@Composable
internal fun SeenLine(here: Item?) {
    val graph = LocalGraph.current
    if (!graph.settings.castAges) return
    val context = LocalContext.current
    val who = faceOn.value
    val line by produceState<String?>(null, who?.personId, here?.id, graph.demo) {
        value = null
        val id = who?.personId ?: return@produceState
        kotlinx.coroutines.delay(300)
        val seen = TitleBook.people(context).seenIn(graph.catalog, TitleBook.home(graph), id, here)
        value = SeenIn.line(seen.map { it.title }, who.name)
    }
    DisposableEffect(Unit) { onDispose { faceOn.value = null } }
    Box(Modifier.heightIn(min = 24.dp)) { line?.let { T(it, Type.meta, color = G.inkDim, maxLines = 1) } }
}
