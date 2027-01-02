package app.aurora.touch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.silo.lounge.Ladder
import app.aurora.silo.lounge.Ranked
import app.aurora.touch.design.Chip
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.design.tap
import app.aurora.touch.library.Books

internal val DuelTint = Color(0xFFFFA36B)
internal const val DUEL_SERIES = "Series in Poster Duels"

/** The profile's ladder and its switch, kept on this device, and the two on the table now. */
object DuelTable {
    /** Goes up with every change, so the pages that show the ladder read it again. */
    var tick by mutableIntStateOf(0)
        private set
    var key: String? = null
    var pair by mutableStateOf<Pair<Item, Item>?>(null)
    /** The ladder and the pair as they stood before the last answer, for Undo. */
    var before: Pair<String, Pair<Item, Item>>? by mutableStateOf(null)
    /** Tests fix the draw. */
    var random: kotlin.random.Random = kotlin.random.Random.Default

    fun forget() { key = null; pair = null; before = null; random = kotlin.random.Random.Default }

    private fun name(env: TouchEnv, what: String) = "lounge.${env.store.profile?.id}.$what"
    fun saved(env: TouchEnv): String { tick; return env.keep[name(env, "duels")].orEmpty() }
    fun ladder(env: TouchEnv): Ladder = Ladder.decode(saved(env))
    fun series(env: TouchEnv): Boolean { tick; return env.keep[name(env, "duelSeries")] == "1" }
    fun setSeries(env: TouchEnv, on: Boolean) { env.keep[name(env, "duelSeries")] = if (on) "1" else null; tick++ }

    fun settle(env: TouchEnv, next: Ladder) {
        pair?.let { before = saved(env) to it }
        env.keep[name(env, "duels")] = next.encode()
        pair = null; tick++
    }

    fun undo(env: TouchEnv) {
        val (ladder, asked) = before ?: return
        env.keep[name(env, "duels")] = ladder.ifEmpty { null }
        pair = asked; before = null; tick++
    }
}

/**
 * Poster duels: two films the profile has watched, and one question. A tap picks the better one. Every answer moves the two
 * on a ladder of ratings, kept on this device for the profile, and after twenty duels the ladder shows as "Your top 50".
 */
@Composable
internal fun DuelsScreen(width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val series = DuelTable.series(env)
    val k = "${Lounge.key(env)}|$series"
    val load = rememberLoad(k, memo = "lounge-duels:$k") { Books.get("lounge-duels", k) { Ladder.pool(env.catalog, series) } }
    val saved = DuelTable.saved(env)
    val ladder = remember(saved) { Ladder.decode(saved) }
    LoungeFrame("Poster Duels", null, DuelTint) {
        when (val s = load.state) {
            Load.Waiting -> Waiting(Modifier.heightIn(min = 120.dp))
            is Load.Failed -> Problem(s.message, onRetry = load::retry)
            is Load.Done -> {
                val pool = s.value
                if (DuelTable.key != k || DuelTable.pair?.let { p -> pool.none { it.id == p.first.id } || pool.none { it.id == p.second.id } } == true) { DuelTable.key = k; DuelTable.pair = null; DuelTable.before = null }
                val pair = DuelTable.pair ?: ladder.pair(pool, DuelTable.random)?.also { DuelTable.pair = it }
                val top = remember(saved, pool) { if (ladder.ranked) ladder.top(pool) else emptyList() }
                val duel: @Composable () -> Unit = { Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (pool.size < 2) {
                        EmptyNote("Not enough watched films", "Poster Duels needs two films this profile has finished. Watch a little more and come back.")
                        Gap(h = 12.dp)
                    } else {
                        T(if (pair == null) "That was every pair for now." else "Which was better?", Type.lead, Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite }, color = G.lit(DuelTint))
                        Gap(h = 12.dp)
                        if (pair != null) {
                            // As tall as the window leaves room for, so the two and the buttons under them are on one screen.
                            val high = (windowHigh() - (if (windowHigh() < 520) 230 else 400)).coerceIn(160, 520)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
                                Rival(pair.first, high, Modifier.weight(1f, fill = false)) { DuelTable.settle(env, ladder.won(pair.first.id, pair.second.id)) }
                                Rival(pair.second, high, Modifier.weight(1f, fill = false)) { DuelTable.settle(env, ladder.won(pair.second.id, pair.first.id)) }
                            }
                        } else T("No two meet twice in a row. Finish another film, or let series join in, and the duels go on.", Type.body, align = TextAlign.Center)
                        Gap(h = 12.dp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (pair != null) PillButton("Can't say", onClick = { DuelTable.settle(env, ladder.passed(pair.first.id, pair.second.id)) })
                            if (DuelTable.before != null) PillButton("Undo", onClick = { DuelTable.undo(env) }, label = "Undo the last answer")
                        }
                    }
                    Gap(h = 8.dp)
                    Chip("Series too", selected = series) { DuelTable.setSeries(env, !series) }
                    Gap(h = 8.dp)
                    T(duelsSaid(ladder.duels) + if (ladder.ranked) "." else ". Your top ${Ladder.TOP} shows after ${Ladder.ENOUGH}.", Type.meta, align = TextAlign.Center)
                } }
                val list: @Composable () -> Unit = {
                    if (top.isNotEmpty()) {
                        T("Your top ${Ladder.TOP}", Type.page, Modifier.semantics { heading() })
                        T("A place settles as its film meets more rivals.", Type.meta)
                        Gap(h = 12.dp)
                        top.forEach { r -> RankRow(r) { nav.open(Page.Title(r.item.detailTarget, r.item.title)) } }
                    }
                }
                if (width >= 840 && top.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                    Column(Modifier.weight(1.2f)) { duel() }
                    Column(Modifier.weight(1f)) { list() }
                } else { duel(); Gap(h = 24.dp); list() }
            }
        }
    }
}

private fun duelsSaid(n: Int) = if (n == 1) "1 duel so far" else "$n duels so far"

/** One of the two: its poster and its name. A tap picks it. */
@Composable
private fun Rival(item: Item, high: Int, modifier: Modifier, pick: () -> Unit) {
    val env = LocalEnv.current
    Column(modifier.widthIn(max = (high * 2 / 3).dp).clip(RoundedCornerShape(G.rCard)).tap("${item.title}. Pick as the better one", null, "Pick", pick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(G.rCard)).background(G.surface)) {
            Art(env.catalog.imageUrl(item.posterUrl ?: item.seriesPosterUrl), item.title, Modifier.matchParentSize())
        }
        Gap(h = 8.dp)
        T(item.title, Type.title, Modifier.fillMaxWidth(), maxLines = 2, align = TextAlign.Center)
        T(item.year?.toString().orEmpty(), Type.caption, Modifier.fillMaxWidth(), maxLines = 1, align = TextAlign.Center)
        Gap(h = 4.dp)
    }
}

/** One place in "Your top 50": its number, the poster, the name and how far the place can be trusted. */
@Composable
private fun RankRow(r: Ranked, open: () -> Unit) {
    val env = LocalEnv.current
    val sure = r.sure
    Row(
        Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(G.rCard)).background(G.fill(0.08f))
            .tap("Number ${r.place}. ${r.item.title}." + if (sure.isEmpty()) "" else " $sure.", null, "Open its page", open).height(72.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        T(r.place.toString(), Type.page, Modifier.width(56.dp), color = if (r.place <= 3) G.lit(DuelTint) else G.ink, maxLines = 1, align = TextAlign.Center)
        Art(env.catalog.imageUrl(r.item.posterUrl ?: r.item.seriesPosterUrl), "", Modifier.width(48.dp).fillMaxHeight())
        Gap(w = 12.dp)
        Column(Modifier.weight(1f)) {
            T(r.item.title, Type.title, maxLines = 1)
            T(listOfNotNull(r.item.year?.toString(), if (r.rated.duels == 1) "1 duel" else "${r.rated.duels} duels", sure.ifEmpty { null }).joinToString(" · "), Type.caption, maxLines = 1)
        }
        Gap(w = 12.dp)
    }
}
