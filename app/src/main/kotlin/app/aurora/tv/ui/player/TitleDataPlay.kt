package app.aurora.tv.ui.player

import app.aurora.silo.Item
import app.aurora.silo.titles.CrowdRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * What the start of [w] asks for beyond Silo's own answer. With "Skip markers from TheIntroDB" on, and a gap in
 * Silo's marks, the crowd's marks are asked for and go through the same Skip buttons. With "Film barcode" on, the
 * barcode is made once from the seek pictures, one small sheet at a time, and kept.
 */
internal fun PlayerModel.startTitleData(w: Item) {
    val book = graph.dataBook
    val seconds = srcDuration()
    val credits = version?.credits ?: w.credits
    if (book.crowdMarks) scope.launch {
        val got = try { book.data.crowdMarks(graph.catalog, w, siloSegments, credits, seconds, book.invented) } catch (c: CancellationException) { throw c } catch (_: Exception) { emptyList() }
        if (watch?.id != w.id) return@launch
        crowd = w.id to got
        val added = CrowdRules.added(siloSegments, credits, got)
        if (added.isNotEmpty()) Trace.say("markers: $added from TheIntroDB, where Silo has none")
    }
    val t = trick
    if (book.barcode && t != null) scope.launch { book.makeBarcode(w.id, t, graph.catalog::imageUrl, Trace::say) }
}
