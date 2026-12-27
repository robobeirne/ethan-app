package app.aurora.silo

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/** Silo's own field for a source's score. Null: Silo keeps none, and only MDBList knows it. */
val ScoreSource.siloField: String? get() = when (this) {
    ScoreSource.Imdb -> "rating_imdb"
    ScoreSource.Tmdb -> "rating_tmdb"
    ScoreSource.RtCritics -> "rating_rt_critic"
    ScoreSource.RtAudience -> "rating_rt_audience"
    else -> null
}

/** The name of a sort by this source in a saved filter: "score_letterboxd". */
val ScoreSource.sortId: String get() = SCORE_SORT + id

/** The source a sort made by [sortId] is about, or null for every other sort. */
fun scoreSortOf(sort: String): ScoreSource? = if (sort.startsWith(SCORE_SORT)) ScoreSource.of(sort.removePrefix(SCORE_SORT)) else null

private const val SCORE_SORT = "score_"

/** The values a range may start or end at, out of 100: whole steps of the source's own scale, close together where its scores crowd. */
val ScoreSource.steps: List<Double> get() = when (top) {
    100.0 -> (5..100 step 5).map { it.toDouble() }
    10.0 -> (listOf(1.0, 2.0, 3.0, 4.0) + (10..20).map { it / 2.0 }).map { it * 10 }
    5.0 -> ((1..5).map { it * 5 } + (26..50)).map { it * 2.0 }
    else -> (1..8).map { it * 12.5 }
}

/** One wish: [source] scores from [min] to [max], both out of 100 and both counted in. Null leaves that end open. */
data class ScoreRule(val source: ScoreSource, val min: Double? = null, val max: Double? = null) {
    /** A title without the score never fits. */
    fun fits(score: Double?): Boolean = score != null && (min == null || score >= min - NEAR) && (max == null || score <= max + NEAR)

    /** "RT critics 70% to 85%", "IMDb 7.0 and up", "Trakt up to 60%". */
    val words: String get() = source.tag + " " + when {
        min != null && max != null -> if (min == max) source.written(min) else "${source.written(min)} to ${source.written(max)}"
        min != null -> "${source.written(min)} and up"
        max != null -> "up to ${source.written(max)}"
        else -> "of any height"
    }

    /** The same wish in Silo's words, or null where Silo has no such score. */
    fun asQuery(): QueryRule? {
        val field = source.siloField ?: return null
        fun own(v: Double) = JsonPrimitive(v * source.top / 100)
        return when {
            min != null && max != null -> QueryRule(field, "between", JsonArray(listOf(own(min), own(max))))
            max != null -> QueryRule(field, "lte", own(max))
            else -> QueryRule(field, "gte", own(min ?: 0.0))
        }
    }

    private companion object { const val NEAR = 0.05 }
}

/**
 * Score rules joined by "and" and "or". In one block any one rule is enough; every block must hold. So
 * "RT critics 80% or Metacritic 75, and IMDb 7" is two blocks. Saved as text: "|" is or, "," is and.
 */
data class ScoreRules(val blocks: List<List<ScoreRule>> = emptyList()) {
    val isEmpty: Boolean get() = blocks.isEmpty()
    val sources: Set<ScoreSource> get() = blocks.flatten().mapTo(LinkedHashSet()) { it.source }
    val size: Int get() = blocks.sumOf { it.size }

    fun fits(score: (ScoreSource) -> Double?): Boolean = blocks.all { b -> b.any { it.fits(score(it.source)) } }

    /** [rule] as a wish of its own, which must hold too. */
    fun and(rule: ScoreRule) = ScoreRules(blocks + listOf(listOf(rule)))
    /** [rule] as another way to meet block [at]. */
    fun or(at: Int, rule: ScoreRule) = ScoreRules(blocks.mapIndexed { i, b -> if (i == at) b + rule else b })
    fun put(at: Int, place: Int, rule: ScoreRule) = ScoreRules(blocks.mapIndexed { i, b -> if (i == at) b.mapIndexed { k, r -> if (k == place) rule else r } else b })
    fun without(at: Int, place: Int) = ScoreRules(blocks.mapIndexed { i, b -> if (i == at) b.filterIndexed { k, _ -> k != place } else b }.filter { it.isNotEmpty() })

    /** "RT critics 80% and up or Metacritic 75 and up, and IMDb 7.0 and up". */
    val words: String get() = blocks.joinToString(if (blocks.any { it.size > 1 }) ", and " else " and ") { b -> b.joinToString(" or ") { it.words } }

    /** The blocks as groups for Silo to answer, or null when one asks for a score Silo does not keep. */
    fun asGroups(): List<List<QueryRule>>? = blocks.map { b -> b.map { it.asQuery() ?: return null } }

    fun save(): String? = if (isEmpty) null else blocks.joinToString(",") { b -> b.joinToString("|") { r -> "${r.source.id}:${r.min ?: ""}-${r.max ?: ""}" } }

    companion object {
        /** Rules a page can hold and a person can still read. */
        const val MOST = 8

        fun of(saved: String?): ScoreRules = ScoreRules(saved.orEmpty().split(',').map { b -> b.split('|').mapNotNull(::rule) }.filter { it.isNotEmpty() })

        private fun rule(s: String): ScoreRule? {
            val source = ScoreSource.of(s.substringBefore(':')) ?: return null
            val ends = s.substringAfter(':', "").split('-').takeIf { it.size == 2 } ?: return null
            val (min, max) = ends.map { e -> e.toDoubleOrNull()?.takeIf { it in 0.0..100.0 } }
            return if (min == null && max == null) null else ScoreRule(source, min, max)
        }
    }
}

/** Whether this question needs scores Silo does not keep, and so the viewer's MDBList key. */
val CatalogQuery.needsScoreKey: Boolean get() = scores.asGroups() == null || (scoreSort != null && scoreSort.siloField == null)

/** Whether the app itself picks or orders the titles of this question: Silo's count and letter index do not fit it then. */
fun CatalogQuery.scoredHere(key: String): Boolean = key.isNotBlank() && (!scores.isEmpty || scoreSort != null)

/**
 * [q] with its score rules and its score sort. Without a key Silo answers, from the four scores it keeps. With one the
 * app reads the list from Silo page by page, reads each page's scores from MDBList, a hundred titles a request, and
 * keeps the titles that fit, so every source counts and a thin library of scores leaves nobody out. A sort by a score
 * needs the whole list first; [onRead] says how far it is. Each title handed back carries the scores it was judged by.
 */
suspend fun Catalog.scored(q: CatalogQuery, book: MdbList?, key: String, onRead: (read: Int) -> Unit = {}): ItemPage {
    if (q.scores.isEmpty && q.scoreSort == null) return query(q)
    val plain = q.copy(scores = ScoreRules(), scoreSort = null)
    if (book == null || !q.scoredHere(key)) return query(plain.copy(anyOf = plain.anyOf + q.scores.asGroups().orEmpty(), sort = q.scoreSort?.siloField ?: if (q.scoreSort != null) "title" else q.sort))
    return if (q.scoreSort == null) sifted(plain, q.scores, book, key) else ranked(plain, q.scores, q.scoreSort, q.desc, book, key, onRead)
}

private suspend fun Catalog.sifted(q: CatalogQuery, rules: ScoreRules, book: MdbList, key: String): ItemPage {
    val out = ArrayList<Item>()
    var cursor = q.cursor
    var rounds = 0
    while (true) {
        val page = query(q.copy(cursor = cursor, limit = SCORE_PAGE, skipTotal = true))
        book.read(page.items, key)
        out += book.judged(page.items).filter { i -> rules.fits { s -> i.scoreOf(s) } }
        cursor = page.page?.nextCursor
        val more = page.page?.hasMore == true && cursor != null && page.items.isNotEmpty()
        rounds++
        // A page with one hit is worth showing after a long look. An empty one would read as "nothing matches".
        if (!more) return ItemPage(out, PageInfo(false), if (q.cursor == null) out.size else null)
        if (out.size >= SCORE_FILL || (out.isNotEmpty() && rounds >= SCORE_ROUNDS)) return ItemPage(out, PageInfo(true, cursor))
    }
}

private suspend fun Catalog.ranked(q: CatalogQuery, rules: ScoreRules, by: ScoreSource, desc: Boolean, book: MdbList, key: String, onRead: (Int) -> Unit): ItemPage = coroutineScope {
    val all = LinkedHashMap<String, Item>()
    var cursor: String? = null
    // Scores of one page are read while Silo finds the next.
    var reading = async { true }
    do {
        val page = query(q.copy(sort = "title", desc = false, cursor = cursor, seek = null, limit = SCORE_PAGE, skipTotal = true))
        reading.await()
        page.items.forEach { all[it.id] = it }
        onRead(all.size)
        reading = async { book.read(page.items, key) }
        cursor = page.page?.nextCursor
    } while (page.page?.hasMore == true && cursor != null && page.items.isNotEmpty() && all.size < SCORE_WHOLE)
    reading.await()
    val fit = book.judged(all.values.toList()).filter { i -> rules.isEmpty || rules.fits { s -> i.scoreOf(s) } }
    // Titles without the score close the list, whichever way it runs.
    val (with, without) = fit.partition { it.scoreOf(by) != null }
    val sorted = if (desc) with.sortedByDescending { it.scoreOf(by) } else with.sortedBy { it.scoreOf(by) }
    ItemPage(sorted + without, PageInfo(false), fit.size)
}

/** This title's score at [s], out of 100: from the scores it carries, or from the fields of its card. */
fun Item.scoreOf(s: ScoreSource): Double? = (ratings.firstOrNull { ScoreSource.of(it.source) == s }?.score ?: when (s) {
    ScoreSource.Imdb -> ratingImdb?.times(10)
    ScoreSource.Tmdb -> ratingTmdb?.times(10)
    ScoreSource.RtCritics -> ratingRtCritic?.toDouble()
    ScoreSource.RtAudience -> ratingRtAudience?.toDouble()
    else -> null
})?.takeIf { it > 0 }

/**
 * The line under a poster in a list about scores: the one it is sorted by, then the ones that let the title in,
 * [most] at most. "RT audience 91%" is wider than a poster on a TV, so the audience goes without its RT. A score
 * that missed its range is left out: it would read as a mistake.
 */
fun scoreLine(item: Item, q: CatalogQuery, most: Int = 1): String? {
    val about = listOfNotNull(q.scoreSort) + q.scores.blocks.flatten().filter { it.fits(item.scoreOf(it.source)) }.map { it.source }
    return about.distinct().mapNotNull { s -> item.scoreOf(s)?.let { "${if (s == ScoreSource.RtAudience) "Audience" else s.tag} ${s.written(it)}" } }.take(most).joinToString(" · ").ifEmpty { null }
}

/** Silo hands out a hundred titles at a time, and MDBList takes up to two hundred. */
private const val SCORE_PAGE = 100
private const val SCORE_FILL = 30
private const val SCORE_ROUNDS = 10
/** The longest list the app sorts by itself. */
private const val SCORE_WHOLE = 20_000
