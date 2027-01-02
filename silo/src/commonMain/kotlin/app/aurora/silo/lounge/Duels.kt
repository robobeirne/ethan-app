package app.aurora.silo.lounge

import app.aurora.silo.Catalog
import app.aurora.silo.CatalogQuery
import app.aurora.silo.Item
import app.aurora.silo.Rules
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

/** One title's standing: its rating, and how many duels it has been in. */
data class Rated(val id: String, val rating: Int = Ladder.START, val duels: Int = 0)

/** One place in "Your top 50". */
class Ranked(val place: Int, val item: Item, val rated: Rated) {
    /** How far the place can be trusted, in plain words. Empty once it has settled. */
    val sure: String get() = Ladder.sure(rated.duels)
}

/**
 * A profile's ratings from poster duels, by the Elo method chess uses: the winner takes points from the loser, many
 * when the win was a surprise and few when it was expected. A title's first duels move it fast ([K_NEW]) and the step
 * falls to [K_SETTLED] by its tenth, so an early upset does not haunt a film.
 */
class Ladder private constructor(private val byId: Map<String, Rated>, /** The two that met last, so they do not meet again at once. */ val last: Pair<String, String>?) {
    constructor() : this(emptyMap(), null)

    fun of(id: String): Rated = byId[id] ?: Rated(id)
    /** Duels settled so far. "Can't say" is not one. */
    val duels: Int get() = byId.values.sumOf { it.duels } / 2
    val size: Int get() = byId.size
    /** True once there are enough duels for a list worth showing. */
    val ranked: Boolean get() = duels >= ENOUGH

    /** The ladder after [winner] beat [loser]. */
    fun won(winner: String, loser: String): Ladder {
        if (winner == loser) return this
        val w = of(winner); val l = of(loser)
        val expected = 1.0 / (1.0 + 10.0.pow((l.rating - w.rating) / 400.0))
        val up = (k(w.duels) * (1 - expected)).roundToInt().coerceAtLeast(1)
        val down = (k(l.duels) * (1 - expected)).roundToInt().coerceAtLeast(1)
        return Ladder(trim(byId + (winner to Rated(winner, w.rating + up, w.duels + 1)) + (loser to Rated(loser, l.rating - down, l.duels + 1))), winner to loser)
    }

    /** The ladder after the viewer could not say: nothing moves, and the two do not meet again at once. */
    fun passed(a: String, b: String): Ladder = Ladder(byId, a to b)

    private fun trim(m: Map<String, Rated>): Map<String, Rated> =
        if (m.size <= KEPT) m else m.values.sortedWith(compareByDescending<Rated> { it.duels }.thenByDescending { it.rating }).take(KEPT).associateBy { it.id }

    private fun met(a: String, b: String) = last == (a to b) || last == (b to a)

    /**
     * The two to ask about next from [pool], the better-placed on the left by chance alone. One has been in the fewest duels;
     * the other stands closest to it, because a duel between near equals says most. Null when the pool has no pair to offer.
     */
    fun pair(pool: List<Item>, random: Random): Pair<Item, Item>? {
        val l = pool.distinctBy { it.id }
        if (l.size < 2) return null
        val fewest = l.minOf { of(it.id).duels }
        for (first in l.filter { of(it.id).duels == fewest }.shuffled(random) + l.filter { of(it.id).duels != fewest }.sortedBy { of(it.id).duels }) {
            val a = of(first.id)
            // A little chance among near equals, so the same rival does not come every time.
            val second = l.filter { it.id != first.id && !met(it.id, first.id) }
                .map { it to abs(of(it.id).rating - a.rating) + of(it.id).duels * 4 + random.nextInt(24) }
                .minByOrNull { it.second }?.first ?: continue
            return if (random.nextBoolean()) first to second else second to first
        }
        return null
    }

    /** "Your top 50": the titles of [pool] that have been in a duel, best first. Equal ratings go to the one tried more often. */
    fun top(pool: List<Item>, n: Int = TOP): List<Ranked> =
        pool.distinctBy { it.id }.filter { of(it.id).duels > 0 }
            .sortedWith(compareByDescending<Item> { of(it.id).rating }.thenByDescending { of(it.id).duels }.thenBy { it.title })
            .take(n).mapIndexed { i, it -> Ranked(i + 1, it, of(it.id)) }

    /**
     * For keeping: one line for the pair that met last, then "id, rating above or below the start, duels" for each title,
     * parted by signs no id holds.
     */
    fun encode(): String = buildString {
        last?.let { append(it.first).append(FIELD).append(it.second) }
        byId.values.forEach { append(ROW).append(it.id).append(FIELD).append(it.rating - START).append(FIELD).append(it.duels) }
    }

    companion object {
        const val START = 1500
        const val K_NEW = 32
        const val K_SETTLED = 16
        /** Duels until a title's step has fallen to [K_SETTLED]. */
        const val SETTLING = 10
        /** Duels before "Your top 50" shows. */
        const val ENOUGH = 20
        const val TOP = 50
        /** Titles remembered at most. */
        const val KEPT = 600
        private const val ROW = '\u001e'
        private const val FIELD = '\u001f'

        /** The points at stake for a title that has been in [duels]: 32 at first, falling evenly to 16 by the tenth. */
        fun k(duels: Int): Double = K_NEW - (K_NEW - K_SETTLED) * (duels.coerceIn(0, SETTLING) / SETTLING.toDouble())

        /** How sure a place is after [duels], in plain words. */
        fun sure(duels: Int): String = when {
            duels < 3 -> "A first guess"
            duels < 6 -> "Still settling"
            else -> ""
        }

        /** Reads what [encode] wrote. Anything it cannot read is left out. */
        fun decode(saved: String): Ladder {
            if (saved.isEmpty()) return Ladder()
            val rows = saved.split(ROW)
            val last = rows.first().split(FIELD).takeIf { it.size == 2 && it.all(String::isNotEmpty) }?.let { it[0] to it[1] }
            val rated = rows.drop(1).mapNotNull { r ->
                val p = r.split(FIELD)
                val rating = p.getOrNull(1)?.toIntOrNull(); val duels = p.getOrNull(2)?.toIntOrNull()
                if (p.size != 3 || p[0].isEmpty() || rating == null || duels == null || duels < 0) null else Rated(p[0], START + rating.coerceIn(-1400, 1400), duels)
            }
            return Ladder(rated.associateBy { it.id }, last)
        }

        /** The watched titles duels are held between: films, and with [series] the series the profile has finished. */
        suspend fun pool(catalog: Catalog, series: Boolean): List<Item> {
            suspend fun watched(type: String) = catalog.query(CatalogQuery(type = type, rules = listOf(Rules.watched(true)), sort = "rating_imdb", desc = true, limit = 300, skipTotal = true)).items.filter { it.played }
            return watched("movie") + if (series) watched("series") else emptyList()
        }
    }
}
