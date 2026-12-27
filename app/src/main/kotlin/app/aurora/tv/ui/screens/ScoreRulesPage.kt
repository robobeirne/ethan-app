package app.aurora.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import app.aurora.silo.CatalogQuery
import app.aurora.silo.ItemPage
import app.aurora.silo.KeyAnswer
import app.aurora.silo.ScoreRule
import app.aurora.silo.ScoreRules
import app.aurora.silo.ScoreSource
import app.aurora.silo.scored
import app.aurora.silo.scoredHere
import app.aurora.silo.siloField
import app.aurora.silo.sortId
import app.aurora.silo.steps
import app.aurora.tv.Graph
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.OptionPanel
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.chosenScores
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.nav.BrowseFilter
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.launch

/** The titles of [q], its score rules and score sort answered with this TV's MDBList key where it has one. */
suspend fun Graph.titles(q: CatalogQuery, onRead: (Int) -> Unit = {}): ItemPage = catalog.scored(q, mdblist, settings.mdbKey, onRead)

/** The filter's score ranges as rules: those made on the rules page, or else the quick ranges of the chips. */
fun BrowseFilter.scoreRules(): ScoreRules {
    if (scores != null) return ScoreRules.of(scores)
    fun range(source: ScoreSource, key: String?): ScoreRule? {
        val (a, b) = key?.split('-')?.takeIf { it.size == 2 }?.map { it.toDoubleOrNull()?.times(100 / source.top) } ?: return null
        return if (a == null && b == null) null else ScoreRule(source, a, b)
    }
    return ScoreRules(listOfNotNull(range(ScoreSource.Imdb, rangeKey(minImdb, maxImdb)), range(ScoreSource.Tmdb, tmdb), range(ScoreSource.RtCritics, critics), range(ScoreSource.RtAudience, audience)).map(::listOf))
}

/** This filter with [rules] as its only word on scores. */
fun BrowseFilter.withRules(rules: ScoreRules) = withoutScores().copy(scores = rules.save())

/** Sorts by the scores Silo cannot sort by: every source chosen in Settings, once this TV has a key. */
@Composable
fun moreScoreSorts(silos: Set<String>?): List<Pair<String, String>> {
    val key = LocalGraph.current.settings.mdbKey
    val chosen = chosenScores()
    return if (key.isBlank()) emptyList() else ScoreSource.entries.filter { it in chosen && (it.siloField == null || (silos != null && it.siloField !in silos)) }.map { it.sortId to it.long }
}

/** What a list judged with MDBList's scores must admit, or null when all is well. */
@Composable
fun scoreTrouble(asked: CatalogQuery): String? {
    val graph = LocalGraph.current
    val trouble by graph.mdblist.trouble.collectAsState()
    if (!asked.scoredHere(graph.settings.mdbKey)) return null
    return when (trouble) {
        KeyAnswer.SpentToday -> "MDBList takes no more requests for now. New titles are judged by your server’s own scores until it does."
        KeyAnswer.Refused -> "MDBList refuses the key on this TV. Set it again in Settings, More scores."
        KeyAnswer.NoAnswer -> "MDBList gives no answer. New titles are judged by your server’s own scores."
        else -> null
    }
}

/** Where the list of a new range opens: 70%, 7.0, 3.5 of 5. The bottom would be a dozen presses away. */
private const val USUAL_START = 70.0

/** Which rule a panel is about: its block and its place there. A block one past the last starts a new one. */
private class Spot(val block: Int, val place: Int)

/**
 * Score rules with ranges, joined by "and" and "or". Each line is one rule: a source, where its range starts
 * and where it ends. "Or" adds another way to meet the same line, "And" adds a demand of its own.
 */
@Composable
fun ScoreRulesPage(start: ScoreRules, held: List<ScoreSource>, onDone: (ScoreRules) -> Unit, onClose: () -> Unit) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val hasKey = graph.settings.mdbKey.isNotBlank()
    val sources = ScoreSource.entries.filter { hasKey || it in held || it in start.sources }
    var rules by remember { mutableStateOf(start) }
    var at by remember { mutableStateOf<Spot?>(null) }
    var open by remember { mutableStateOf<String?>(null) }
    // A new rule asks for its source, its start and its end one after the other. The rule stands once all three are said.
    var fresh by remember { mutableStateOf<ScoreRule?>(null) }
    var chained by remember { mutableStateOf(false) }
    var keyPage by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    val done = remember { FocusRequester() }
    BackHandler(enabled = open == null) { onClose() }

    fun add(block: Int) { at = Spot(block, -1); fresh = null; open = "source" }
    fun edit(block: Int, place: Int, what: String) { at = Spot(block, place); fresh = null; open = what }
    fun now(): ScoreRule? = fresh ?: at?.let { rules.blocks.getOrNull(it.block)?.getOrNull(it.place) }
    fun keep(r: ScoreRule) {
        val s = at ?: return
        if (r.min == null && r.max == null) { rules = if (s.place >= 0) rules.without(s.block, s.place) else rules; return }
        rules = when { s.place >= 0 -> rules.put(s.block, s.place, r); s.block < rules.blocks.size -> rules.or(s.block, r); else -> rules.and(r) }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(start = G.contentX, top = G.safeTop + 8.dp, end = G.safeX)) {
            T("Combine scores", Type.page)
            T("“And” asks for both. “Or” is content with either.", Type.meta)
            Gap(h = 12.dp)
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).focusGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rules.blocks.forEachIndexed { b, block ->
                    if (b > 0) T("and", Type.label, Modifier.padding(start = 16.dp), color = G.ink)
                    block.forEachIndexed { p, r ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(32.dp), contentAlignment = Alignment.CenterEnd) { if (p > 0) T("or", Type.label, color = G.ink) }
                            Chip(r.source.long, icon = Icons.chevronDown, focusRequester = if (b == 0 && p == 0) first else null) { edit(b, p, "source") }
                            Chip(r.min?.let { "From ${r.source.written(it)}" } ?: "From the bottom", icon = Icons.chevronDown) { edit(b, p, "from") }
                            Chip(r.max?.let { "to ${r.source.written(it)}" } ?: "to the top", icon = Icons.chevronDown) { edit(b, p, "to") }
                            if (p == block.lastIndex && rules.size < ScoreRules.MOST) Chip("Or…") { add(b) }
                            Chip("Take off", icon = Icons.close) { rules = rules.without(b, p); scope.launch { (if (rules.isEmpty) done else first).focusSoon() } }
                        }
                    }
                }
                if (rules.size < ScoreRules.MOST) Row(Modifier.padding(start = if (rules.isEmpty) 0.dp else 40.dp, top = 4.dp)) {
                    Chip(if (rules.isEmpty) "Choose a score" else "And…", icon = Icons.plus, focusRequester = if (rules.isEmpty) first else null) { add(rules.blocks.size) }
                }
            }
            Gap(h = 16.dp)
            if (!rules.isEmpty) { T(rules.words + ".", Type.body, Modifier.fillMaxWidth(), color = G.ink, maxLines = 3); Gap(h = 12.dp) }
            Row(Modifier.padding(bottom = 32.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                PillButton(if (rules.isEmpty) "Show every score" else "Show titles", Icons.check, focusRequester = done, onClick = { onDone(rules) })
                if (!hasKey) {
                    PillButton("Add an MDBList key", onClick = { keyPage = true })
                    T("Metacritic, Letterboxd and five more need your own key. It is free.", Type.meta, Modifier.weight(1f), maxLines = 2)
                }
            }
        }
        val r = now()
        val steps = r?.source?.steps.orEmpty()
        val (title, options, current) = when (open) {
            "source" -> Triple("Whose score?", sources.map { it.id to it.long }, r?.source?.id ?: "")
            "from" -> Triple("${r?.source?.long}: from", listOf("" to "The bottom") + steps.dropLast(1).map { "$it" to r!!.source.written(it) }, (if (fresh != null && r?.min == null) USUAL_START else r?.min)?.let { m -> steps.minByOrNull { kotlin.math.abs(it - m) } }?.toString() ?: "")
            "to" -> Triple("${r?.source?.long}: up to", listOf("" to "The top") + steps.filter { it >= (r?.min ?: 0.0) && it < 100 }.map { "$it" to r!!.source.written(it) }, r?.max?.let { m -> steps.firstOrNull { kotlin.math.abs(it - m) < 0.05 } }?.toString() ?: "")
            else -> Triple(null, emptyList(), null)
        }
        // A new rule has nothing chosen yet: its list opens where most ranges start, without a tick.
        OptionPanel(title, options, current, ticks = fresh == null, onPick = { v ->
            val old = now()
            when (open) {
                "source" -> ScoreSource.of(v)?.let { s ->
                    val same = old?.source == s
                    // Another site has another scale: its range is asked for anew.
                    if (!same || (at?.place ?: -1) < 0) { fresh = if (same) old else ScoreRule(s); open = "from"; chained = true }
                }
                "from" -> {
                    val next = old!!.copy(min = v.toDoubleOrNull()).let { n -> if (n.max != null && n.min != null && n.max!! < n.min!!) n.copy(max = null) else n }
                    if (fresh != null) { fresh = next; open = "to"; chained = true } else keep(next)
                }
                "to" -> { keep(old!!.copy(max = v.toDoubleOrNull())); fresh = null }
            }
        }) { if (chained) chained = false else { open = null; fresh = null } }
    }
    if (keyPage) ScoreKeyDialog { keyPage = false }
    LaunchedEffect(Unit) { (if (rules.isEmpty) first else done).focusSoon() }
}
