package app.aurora.silo.discover

import app.aurora.silo.Item
import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * What a profile told Silo, directly or by watching: the raw signals the
 * recommender learns from.
 *
 * - [history]: titles and episodes watched, most recent first.
 * - [ratings]: thumbs, as Silo's 1 to 10 scale (2 not for me, 7 like, 10 love).
 */
data class Signals(
    val history: List<Item> = emptyList(),
    val ratings: Map<String, Int> = emptyMap(),
)

/** Why a title is recommended, in words a viewer can check. */
data class Reason(val because: Item?, val loved: Boolean, val traits: List<String>) {
    fun text(): String? {
        val parts = mutableListOf<String>()
        because?.let { parts += (if (loved) "Because you loved " else "Because you watched ") + it.title }
        if (traits.isNotEmpty()) parts += (if (because == null) "For fans of " else "") + traits.joinToString(", ")
        return parts.joinToString(". ").ifBlank { null }
    }
}

/**
 * Aurora's recommendation engine. Content-based, explainable, and run on the
 * Fire TV itself, so nothing about your viewing leaves your own server.
 *
 * 1. Each title becomes a weighted feature vector: genres, keywords,
 *    networks and studios, countries, language and decade. Rare features
 *    weigh more (inverse document frequency), so "heist" says more about
 *    you than "Drama".
 * 2. Your taste is the sum of the titles you reacted to, each weighted by
 *    the signal: loved 2.0, liked 0.7, not for me -1.6, finished 1.0,
 *    started 0.6, favourite 1.5, My List 0.4, not interested -1.5. Recent
 *    viewing counts up to twice as much as old viewing.
 * 3. A title's score blends how close it sits to your taste (cosine
 *    similarity), its critic and audience scores, and how new it is.
 * 4. Top Picks are re-ranked for variety (maximal marginal relevance), so
 *    one genre never fills a row.
 *
 * Each pick carries its reason: the title you watched that it resembles
 * most, and the traits you share with it.
 */
class Recommender(private val library: List<Item>, private val signals: Signals = Signals()) {
    private val byId = library.associateBy { it.id }
    private val vectors: Map<String, Map<String, Double>>
    private val labels = HashMap<String, String>()
    /** Signal weight per title id, positive for liked, negative for disliked. */
    val weights: Map<String, Double>
    private val profile: Map<String, Double>
    private val scores: Map<String, Double>
    private val contentScores: Map<String, Double>
    private val percentile: Map<String, Double>

    /** True when the profile has watched or rated enough to personalise. */
    val personal: Boolean

    init {
        val raw = library.associate { it.id to rawFeatures(it) }
        val df = HashMap<String, Int>()
        raw.values.forEach { f -> f.keys.forEach { df[it] = (df[it] ?: 0) + 1 } }
        val n = library.size.coerceAtLeast(1).toDouble()
        vectors = raw.mapValues { (_, f) ->
            normalise(f.filterKeys { (df[it] ?: 0) >= 1 }.mapValues { (k, w) -> w * ln(1.0 + n / (df[k] ?: 1)) })
        }
        weights = signalWeights()
        personal = weights.values.count { it > 0 } >= 2
        val p = HashMap<String, Double>()
        for ((id, w) in weights) vectors[id]?.forEach { (k, v) -> p[k] = (p[k] ?: 0.0) + w * v }
        profile = normalise(p)

        val candidates = library.filter { eligible(it) }
        contentScores = candidates.associate { it.id to cosine(profile, vectors[it.id].orEmpty()) }
        val maxContent = contentScores.values.maxOrNull()?.takeIf { it > 0 } ?: 1.0
        scores = candidates.associate { c ->
            val content = (contentScores[c.id] ?: 0.0) / maxContent
            val q = ListEngine.quality(c)
            val fresh = freshness(c)
            c.id to if (personal) 0.65 * content + 0.25 * q + 0.10 * fresh else 0.75 * q + 0.25 * fresh
        }
        val ranked = scores.entries.sortedBy { it.value }.map { it.key }
        percentile = ranked.withIndex().associate { (i, id) -> id to if (ranked.size > 1) i.toDouble() / (ranked.size - 1) else 1.0 }
    }

    // ------------------------------------------------------------ features

    private fun rawFeatures(it: Item): Map<String, Double> {
        val f = HashMap<String, Double>()
        fun put(key: String, w: Double, label: String) { f[key] = maxOf(f[key] ?: 0.0, w); labels.putIfAbsent(key, label) }
        for (g in it.genres) for (part in splitGenre(g)) put("g:${part.lowercase()}", 1.0, part)
        if (it.isThriller) put("g:thriller", 1.0, "Thriller")
        if (it.isAnime) put("x:anime", 1.0, "Anime")
        for (k in it.keywords) if (k.length in 3..40) put("k:${k.lowercase()}", 0.7, k.replaceFirstChar { c -> c.titlecase(Locale.UK) })
        for (b in it.brands()) put("b:${b.lowercase()}", 0.6, b)
        for (c in it.countries) put("c:${c.uppercase()}", 0.35, countryLabel(c))
        it.originalLanguage?.takeIf { l -> l.isNotBlank() && !l.equals("en", true) }?.let { l -> put("l:${l.lowercase()}", 0.5, languageLabel(l)) }
        it.year?.let { y -> put("d:${y / 10 * 10}", 0.25, "the ${y / 10 * 10}s") }
        return f
    }

    private fun splitGenre(g: String) = when (g) {
        "Action & Adventure" -> listOf("Action", "Adventure")
        "Sci-Fi & Fantasy" -> listOf("Science Fiction", "Fantasy")
        "War & Politics" -> listOf("War", "Politics")
        else -> listOf(g)
    }

    private fun countryLabel(c: String) = when (c.uppercase()) {
        "DK", "SE", "NO", "IS", "FI" -> "Nordic"
        "GB" -> "British"
        "US" -> "American"
        else -> Locale("", c).getDisplayCountry(Locale.UK).ifBlank { c }
    }

    private fun languageLabel(l: String) = Locale.forLanguageTag(l).getDisplayLanguage(Locale.UK).ifBlank { l } + "-language"

    // ------------------------------------------------------------ signals

    private fun signalWeights(): Map<String, Double> {
        val w = HashMap<String, Double>()
        fun add(id: String?, v: Double) { if (id != null && id in byId) w[id] = (w[id] ?: 0.0) + v }
        // Recency: the first title in history counts double, fading over the next forty or so.
        val recency = HashMap<String, Double>()
        signals.history.mapNotNull { h -> if (h.isEpisode) h.seriesId else h.id }.distinct().forEachIndexed { i, id ->
            recency[id] = 1.0 + exp(-i / 15.0)
            val t = byId[id]
            if (t != null && !t.played && t.progress == null) add(id, 0.6) // a series part-watched: its card carries no progress
        }
        for (it in library) {
            val s = it.userState
            if (it.played) add(it.id, 1.0)
            else if (it.progress != null) add(it.id, 0.6)
            if (s?.isFavorite == true) add(it.id, 1.5)
            if (s?.inWatchlist == true) add(it.id, 0.4)
            if (s?.notInterested == true) add(it.id, -1.5)
        }
        for ((id, r) in signals.ratings) add(id, when {
            r >= 9 -> 2.0
            r >= 6 -> 0.7
            r <= 3 -> -1.6
            else -> 0.0
        })
        return w.mapValues { (id, v) -> if (v > 0) v * (recency[id] ?: 1.0) else v }.filterValues { it != 0.0 }
    }

    private fun eligible(it: Item): Boolean {
        val s = it.userState
        return !it.played && it.progress == null && s?.notInterested != true && (signals.ratings[it.id] ?: 5) > 3 && (weights[it.id] ?: 0.0) <= 0.5
    }

    private fun freshness(it: Item): Double {
        val d = it.newDate ?: return 0.0
        val y = d.take(4).toIntOrNull() ?: return 0.0
        return when (CURRENT_YEAR - y) { 0 -> 1.0; 1 -> 0.6; 2 -> 0.3; else -> 0.0 }
    }

    // ------------------------------------------------------------ maths

    private fun normalise(v: Map<String, Double>): Map<String, Double> {
        val len = sqrt(v.values.sumOf { it * it })
        return if (len == 0.0) v else v.mapValues { it.value / len }
    }

    private fun cosine(a: Map<String, Double>, b: Map<String, Double>): Double {
        val (small, big) = if (a.size <= b.size) a to b else b to a
        return small.entries.sumOf { (k, v) -> v * (big[k] ?: 0.0) }
    }

    /** How alike two titles are, 0 to 1. */
    fun similarity(a: Item, b: Item): Double = cosine(vectors[a.id].orEmpty(), vectors[b.id].orEmpty())

    // ------------------------------------------------------------ answers

    /** 0 to 1: how strongly Aurora recommends this title. Null for titles you've seen or turned down. */
    fun score(item: Item): Double? = scores[item.id]

    /**
     * Match as a percentage, up to 99: where the title ranks among everything
     * you haven't seen, and how close it is to what you like. Null until
     * Aurora knows your taste, and for weak matches, which are not shown.
     */
    fun match(item: Item): Int? {
        if (!personal) return null
        val p = percentile[item.id] ?: return null
        // Rank alone would call the best of a poor fit "99%". Blend it with how alike the title
        // really is to what you like, and hold back while there are few signals to go on.
        val alike = ((contentScores[item.id] ?: 0.0) / STRONG_LIKENESS).coerceIn(0.0, 1.0)
        val confidence = (weights.values.count { it > 0 } / 12.0).coerceIn(0.0, 1.0)
        val m = (55 + 44 * (0.5 * p + 0.5 * alike) * (0.75 + 0.25 * confidence)).toInt()
        return m.takeIf { it >= MIN_SHOWN_MATCH }
    }

    /** The title you watched that this one resembles most, and the traits you share. */
    fun reason(item: Item): Reason? {
        if (!personal) return null
        val v = vectors[item.id] ?: return null
        val because = weights.entries.filter { it.value > 0 && it.key != item.id }
            .maxByOrNull { (id, w) -> w * cosine(v, vectors[id].orEmpty()) }
            ?.takeIf { (id, _) -> cosine(v, vectors[id].orEmpty()) > 0.12 }?.key?.let(byId::get)
        val traits = v.entries.filter { (profile[it.key] ?: 0.0) > 0 }
            .sortedByDescending { (k, x) -> x * (profile[k] ?: 0.0) }
            .mapNotNull { labels[it.key] }.filter { it.length <= 22 }.distinct().take(3)
        if (because == null && traits.isEmpty()) return null
        return Reason(because, (signals.ratings[because?.id] ?: 0) >= 9, traits)
    }

    /** [items] best first for you; unseen titles before seen ones. */
    fun rank(items: List<Item>): List<Item> = items.sortedWith(compareByDescending<Item> { scores[it.id] ?: -1.0 }.thenByDescending { ListEngine.quality(it) })

    /** The best titles for you, varied: each pick is penalised for looking like the ones before it. */
    fun topPicks(kind: String?, n: Int = 20, exclude: Set<String> = emptySet()): List<Item> {
        val pool = rank(library.filter { (kind == null || matchesKind(it, kind)) && it.id in scores && it.id !in exclude }).take(n * 4).toMutableList()
        val out = mutableListOf<Item>()
        while (out.size < n && pool.isNotEmpty()) {
            val next = pool.maxBy { c -> 0.75 * (scores[c.id] ?: 0.0) - 0.25 * (out.maxOfOrNull { similarity(it, c) } ?: 0.0) }
            out += next; pool -= next
        }
        return out
    }

    /**
     * "Because you watched" anchors: your most recent liked titles of [kind]
     * (or any kind), each with the unseen titles most like it.
     */
    fun becauseYouWatched(kind: String?, rows: Int = 3, n: Int = 15): List<Pair<Item, List<Item>>> {
        val recent = signals.history.mapNotNull { h -> byId[if (h.isEpisode) h.seriesId ?: h.id else h.id] }
        val liked = (recent + library.filter { (weights[it.id] ?: 0.0) >= 1.5 }).distinctBy { it.id }
            .filter { (weights[it.id] ?: 0.0) > 0 && (kind == null || matchesKind(it, kind)) }
        return liked.asSequence().map { anchor ->
            anchor to library.filter { it.id in scores && it.id != anchor.id && (kind == null || matchesKind(it, kind)) }
                .map { it to similarity(anchor, it) }.filter { it.second > 0.08 }
                .sortedByDescending { (c, sim) -> 0.8 * sim + 0.2 * ListEngine.quality(c) }.take(n).map { it.first }
        }.filter { it.second.size >= 3 }.take(rows).toList()
    }

    /**
     * Lists that match your taste best: the share of your liked titles in
     * each list, weighted by signal, with enough unseen titles to offer.
     */
    fun favouriteLists(lists: List<TitleList>, n: Int = 3): List<TitleList> {
        if (!personal) return emptyList()
        val skip = setOf(ListGroup.Yours, ListGroup.Eras, ListGroup.Picture, ListGroup.Size)
        return lists.filter { it.group !in skip }.map { l ->
            val ids = l.items.map { it.id }.toSet()
            val affinity = weights.filter { it.key in ids && it.value > 0 }.values.sum() / sqrt(l.items.size.toDouble())
            l to affinity
        }.filter { (l, a) -> a > 0 && l.items.count { it.id in scores } >= 4 }
            .sortedByDescending { it.second }.take(n).map { (l, _) -> l.copy(items = rank(l.items.filter { it.id in scores })) }
    }

    /** Unseen titles you haven't tried the like of: well rated, far from your usual. */
    fun somethingDifferent(kind: String?, n: Int = 15): List<Item> {
        if (!personal) return emptyList()
        val pool = library.filter { it.id in scores && (kind == null || matchesKind(it, kind)) }
        val cut = pool.map { contentScores[it.id] ?: 0.0 }.sorted().let { if (it.isEmpty()) 0.0 else it[it.size * 2 / 5] }
        return pool.filter { (contentScores[it.id] ?: 0.0) <= cut && ListEngine.quality(it) >= 0.7 }
            .sortedByDescending { ListEngine.quality(it) }.take(n)
    }

    private fun matchesKind(it: Item, kind: String) = if (kind == MOVIES) it.type == "movie" else it.isSeries
}

/** A cosine this high between a title and your taste counts as fully alike. */
private const val STRONG_LIKENESS = 0.45
/** Matches below this are not shown, as on other services. */
const val MIN_SHOWN_MATCH = 65
