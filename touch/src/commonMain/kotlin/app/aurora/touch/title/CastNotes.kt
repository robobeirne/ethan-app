package app.aurora.touch.title

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aurora.silo.CastMember
import app.aurora.silo.Item
import app.aurora.silo.discover.Honour
import app.aurora.silo.discover.Laurel
import app.aurora.silo.title.CastAges
import app.aurora.silo.title.Life
import app.aurora.silo.title.SeenIn
import app.aurora.touch.LocalEnv
import app.aurora.touch.Memo
import app.aurora.touch.Prefs
import app.aurora.touch.design.G
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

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
 * question a person and four at a time, and are kept on this device: the second visit asks nobody.
 * "Here" is the day the film came out, or the day [episode], the one a series' page is on, first aired.
 */
@Composable
fun CastHere(item: Item, episode: Item?, content: @Composable () -> Unit) {
    val env = LocalEnv.current
    val on = Prefs.castAges
    val lives by produceState(emptyMap<String, Life>(), item.id, on, env.demo) {
        if (!on) { value = emptyMap(); return@produceState }
        val ids = shown(item)
        val book = TitleShelf.people(env); val house = TitleShelf.house(env)
        value = book.kept(house, ids)
        if (value.size < ids.size) value = book.lives(env.catalog, house, ids)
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
fun CastNote(p: CastMember) {
    val notes = LocalCastNotes.current ?: return
    notes.age(p)?.let { T(it, Type.caption, Modifier.padding(top = 2.dp), color = G.inkDim, maxLines = 2) }
    notes.honour(p)?.let { T(honourWords(it), Type.caption, Modifier.padding(top = 2.dp), color = laurelInk, maxLines = 2) }
}

/** Short enough to stand under a face. The laurel on the face and the film's own line say which prize. */
private fun honourWords(h: Honour) = if (h == Honour.Won) "Oscar for this" else "Nominated"
private fun honourSpoken(h: Honour) = if (h == Honour.Won) "won an Oscar for this film" else "nominated for an Oscar for this film"

/** What a screen reader says for a face: [label], then the ages and the prize. */
@Composable
fun castSpoken(p: CastMember, label: String): String {
    val notes = LocalCastNotes.current ?: return label
    return listOfNotNull(label, notes.age(p)?.let(CastAges::spoken), notes.honour(p)?.let(::honourSpoken)).joinToString(", ")
}

/**
 * The small laurel on a face [face] wide: gold for the person who won for this very film, a gold ring for a nominee.
 * It stands on the face's lower edge, towards the end of the line. The face heads a column, or with [beside] stands at the start of a row, half way up.
 */
@Composable
fun laurelOn(on: Modifier, p: CastMember, face: Dp, beside: Boolean = false): Modifier {
    val honour = LocalCastNotes.current?.honour(p) ?: return on
    val ground = G.ground
    return on.drawWithContent {
        drawContent()
        val r = 12.dp.toPx()
        // On the round face's own edge, half way between its side and its foot.
        val half = face.toPx() / 2
        val out = half * 0.7071f
        val rtl = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
        val at = Offset(if (rtl) size.width - half - out else half + out, (if (beside) size.height / 2 else half) + out)
        drawCircle(if (honour == Honour.Won) LAUREL else ground, r, at)
        drawCircle(if (honour == Honour.Won) ground else LAUREL, r, at, style = Stroke(2.dp.toPx()))
        laurel(if (honour == Honour.Won) Color(0xFF1B1405) else LAUREL, at, r * 0.86f)
    }
}

/** At most four questions at a time about what was watched. */
private val seenGate = Semaphore(4)

/**
 * Under a name in the player's list of people: "You saw them in Ninefold and Lowtide", from the titles with that person
 * which this profile has watched. [titlesOf] reads a person's titles on the server; each person is asked for once, and the
 * answers are let go with everything else when the profile changes. Nothing with Ages in the cast off.
 */
@Composable
fun SeenNote(p: CastMember, here: Item?, titlesOf: suspend (String) -> List<Item>, modifier: Modifier = Modifier) {
    if (!Prefs.castAges) return
    val id = p.personId ?: return
    val key = "seen:$id"
    @Suppress("UNCHECKED_CAST")
    val line by produceState((Memo.values[key] as? List<Item>)?.let { seenLine(it, here) }, id, here?.id) {
        @Suppress("UNCHECKED_CAST")
        val held = Memo.values[key] as? List<Item>
        val all = held ?: try { seenGate.withPermit { titlesOf(id) } } catch (e: CancellationException) { throw e } catch (e: Exception) { return@produceState }
        if (held == null) Memo.values[key] = all
        value = seenLine(all, here)
    }
    line?.let { T(it, Type.caption, modifier, color = G.inkDim, maxLines = 2) }
}

private fun seenLine(all: List<Item>, here: Item?): String? = SeenIn.line(SeenIn.pick(all, here).map { it.title })

/**
 * The same for a player that shows its people as plain lines: each person's "You saw them in …" by their id.
 * It gives what has come in after [waitMs] at the latest, so a slow server does not hold the list back, and nothing with
 * Ages in the cast off. Call it on the thread that draws.
 */
suspend fun seenLines(cast: List<CastMember>, here: Item?, waitMs: Long = 1_500, titlesOf: suspend (String) -> List<Item>): Map<String, String> {
    if (!Prefs.castAges) return emptyMap()
    val out = LinkedHashMap<String, String>()
    withTimeoutOrNull(waitMs) {
        coroutineScope {
            cast.mapNotNull { it.personId }.distinct().forEach { id ->
                launch {
                    val key = "seen:$id"
                    @Suppress("UNCHECKED_CAST")
                    val all = Memo.values[key] as? List<Item> ?: try { seenGate.withPermit { titlesOf(id) } } catch (e: CancellationException) { throw e } catch (e: Exception) { return@launch }
                    Memo.values[key] = all
                    seenLine(all, here)?.let { out[id] = it }
                }
            }
        }
    }
    return out
}
