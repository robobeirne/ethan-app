package app.aurora.touch

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aurora.silo.CatalogQuery
import app.aurora.silo.Item
import app.aurora.silo.ItemPage
import app.aurora.silo.KeyAnswer
import app.aurora.silo.ScoreRule
import app.aurora.silo.ScoreRules
import app.aurora.silo.ScoreSource
import app.aurora.silo.needsScoreKey
import app.aurora.silo.scoreLine
import app.aurora.silo.scored
import app.aurora.silo.scoredHere
import app.aurora.silo.siloField
import app.aurora.silo.sortId
import app.aurora.silo.steps
import app.aurora.touch.design.Chip
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.Icons
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.library.BrowseFilter
import kotlin.math.abs
import kotlin.math.roundToInt

/** The titles of [q], its score rules and score sort answered with this device's MDBList key where it has one. */
internal suspend fun TouchEnv.titles(q: CatalogQuery, onRead: (Int) -> Unit = {}): ItemPage = catalog.scored(q, mdblist, Prefs.mdbKey, onRead)

/** Sorts by the scores Silo does not keep: every source chosen in Settings, once this device has a key. */
@Composable
internal fun moreScoreSorts(): List<Pair<String, String>> =
    if (Prefs.mdbKey.isEmpty() || KidsMode.on) emptyList() else ScoreSource.chosen(Prefs.scoreSources.takeIf { it != "all" }).filter { it.siloField == null }.map { it.sortId to it.long }

/** The line under a poster in a list its scores decide, or null for every other list. */
internal fun scoreCaption(item: Item, q: CatalogQuery): String? =
    // A score and its number stay on one line.
    scoreLine(item, q, 2)?.split(" · ")?.joinToString(" · ") { it.replace(' ', '\u00a0') }

/** Under the filters: the rules in words, how far a first reading is, and what went wrong with it. */
@Composable
internal fun ScoreWords(f: BrowseFilter, reading: Int) {
    val q = f.toQuery()
    val rules = q.scores
    if (rules.isEmpty && q.scoreSort == null) return
    val answer = LocalEnv.current.mdblist?.trouble?.collectAsState()?.value
    val trouble = when {
        q.needsScoreKey && Prefs.mdbKey.isEmpty() -> "Your server does not keep these scores. Set your free MDBList key in Settings, More scores."
        !q.scoredHere(Prefs.mdbKey) -> null
        answer == KeyAnswer.SpentToday -> "MDBList takes no more requests for now. New titles are judged by your server's own scores until it does."
        answer == KeyAnswer.Refused -> "MDBList refuses the key on this device. Set it again in Settings, More scores."
        answer == KeyAnswer.NoAnswer -> "MDBList gives no answer. New titles are judged by your server's own scores."
        else -> null
    }
    val says = listOfNotNull(rules.words.takeIf { rules.size > 1 }?.plus("."), trouble, "Reading scores: $reading titles so far.".takeIf { reading > 0 && trouble == null })
    if (says.isNotEmpty()) Column(Modifier.padding(horizontal = G.gutter).padding(bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }) { says.forEach { T(it, Type.meta, color = if (it == trouble) G.ink else G.inkDim, maxLines = 4) } }
}

/** Score rules with ranges, joined by "and" and "or": each rule a source and a slider with two ends. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScoreRulesSheet(start: ScoreRules, onDone: (ScoreRules) -> Unit, onClose: () -> Unit) {
    val hasKey = Prefs.mdbKey.isNotEmpty()
    val sources = ScoreSource.entries.filter { hasKey || it.siloField != null || it in start.sources }
    var rules by remember { mutableStateOf(if (start.isEmpty) ScoreRules().and(ScoreRule(ScoreSource.RtCritics, 70.0)) else start) }
    /** The rule whose source is being chosen: its block and its place. */
    var choosing by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var keySheet by remember { mutableStateOf(false) }
    /** The first source not yet in the rules, for a rule just added. */
    fun next() = ScoreRule((sources.firstOrNull { it !in rules.sources } ?: sources.first()), 70.0).let { r -> r.copy(min = r.source.steps.minBy { abs(it - 70) }) }

    LowSheet(onClose) {
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(start = G.gutter, end = 8.dp, top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                T("Combine scores", Type.sheet, Modifier.weight(1f).semantics { heading() })
                if (!rules.isEmpty) PlainButton("Clear") { rules = ScoreRules() }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = G.gutter)) {
                T("“And” asks for both. “Or” is content with either.", Type.meta)
                Gap(h = 8.dp)
                rules.blocks.forEachIndexed { b, block ->
                    if (b > 0) T("and", Type.label, Modifier.padding(vertical = 8.dp), color = G.ink, weight = FontWeight.Bold)
                    block.forEachIndexed { p, r ->
                        if (p > 0) T("or", Type.label, Modifier.padding(vertical = 8.dp), color = G.ink, weight = FontWeight.Bold)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Chip(r.source.tag, opens = true) { choosing = b to p }
                            T(range(r), Type.label, Modifier.weight(1f), color = G.ink, maxLines = 1)
                            Box(Modifier.size(48.dp).clickable(role = Role.Button) { rules = rules.without(b, p) }.semantics { contentDescription = "Take off ${r.words}" }, contentAlignment = Alignment.Center) {
                                Icon(Icons.close, null, Modifier.size(20.dp), tint = G.ink)
                            }
                        }
                        // The slider's own stops: nothing, then every whole step of the source's scale.
                        val stops = listOf(0.0) + r.source.steps
                        fun at(v: Double) = stops.indices.minBy { abs(stops[it] - v) }.toFloat()
                        val now = at(r.min ?: 0.0)..at(r.max ?: 100.0)
                        RangeSlider(
                            now, { v ->
                                val lo = v.start.roundToInt(); val hi = v.endInclusive.roundToInt()
                                rules = rules.put(b, p, r.copy(min = stops[lo].takeIf { lo > 0 }, max = stops[hi].takeIf { hi < stops.lastIndex }))
                            },
                            Modifier.fillMaxWidth().semantics { contentDescription = "${r.source.long}, range"; stateDescription = range(r) },
                            valueRange = 0f..stops.lastIndex.toFloat(), steps = stops.size - 2,
                            colors = SliderDefaults.colors(thumbColor = G.ink, activeTrackColor = G.ink, inactiveTrackColor = G.fill(0.20f), activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
                        )
                        if (p == block.lastIndex && rules.size < ScoreRules.MOST) Chip("Or…") { rules = rules.or(b, next()) }
                    }
                }
                if (rules.size < ScoreRules.MOST) { Gap(h = 8.dp); Chip(if (rules.isEmpty) "Add a score" else "And…") { rules = rules.and(next()) } }
                if (!hasKey) {
                    Gap(h = 16.dp)
                    T("Metacritic, Letterboxd and five more need your own MDBList key. It is free.", Type.meta)
                    PlainButton("Add the key") { keySheet = true }
                }
                // A rule whose range is left wide open asks for nothing and is not kept.
                val kept = kept(rules)
                if (!kept.isEmpty) T(kept.words + ".", Type.body, Modifier.padding(top = 16.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = G.ink)
                Gap(h = 16.dp)
            }
            WideButton("Show titles", primary = true, modifier = Modifier.padding(horizontal = G.gutter, vertical = 12.dp).heightIn(min = 48.dp)) { onDone(kept(rules)) }
        }
    }
    choosing?.let { (b, p) ->
        val r = rules.blocks.getOrNull(b)?.getOrNull(p)
        ChoiceSheet(if (r != null) "Whose score?" else null, sources.map { it to it.long }, r?.source ?: sources.first(), { s ->
            // Another site has another scale: the ends move to its nearest steps.
            if (r != null) rules = rules.put(b, p, ScoreRule(s, r.min?.let { v -> s.steps.minBy { abs(it - v) } }, r.max?.let { v -> s.steps.minBy { abs(it - v) } }?.takeIf { it < 100 }))
        }) { choosing = null }
    }
    if (keySheet) ScoreKeySheet { keySheet = false }
}

private fun kept(r: ScoreRules) = ScoreRules(r.blocks.map { b -> b.filter { it.min != null || it.max != null } }.filter { it.isNotEmpty() })

/** "70% to 85%", "7.0 and up", "any score". */
private fun range(r: ScoreRule): String = if (r.min == null && r.max == null) "any score" else r.words.removePrefix(r.source.tag + " ")
