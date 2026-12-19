package app.aurora.silo.lounge

import app.aurora.silo.Item

/**
 * A knockout for film night: eight films, or four in a small library, meet in pairs until
 * one is left. Each pick sends its winner on; the state is the seeds and the winners so far.
 */
data class Bracket(val seeds: List<Item>, val winners: List<Item> = emptyList()) {
    init { require(seeds.size == 4 || seeds.size == 8) { "A bracket takes 4 or 8 films" } }

    /** Matches in all: one fewer than the films. */
    val matches: Int get() = seeds.size - 1
    /** The match being decided, from 0. Equal to [matches] once there is a champion. */
    val match: Int get() = winners.size
    val champion: Item? get() = winners.getOrNull(matches - 1)

    // Winners queue up behind the seeds: match n is always between entrants 2n and 2n + 1.
    private val entrants: List<Item> get() = seeds + winners

    /** The two films in the match being decided, or null once the final is won. */
    val pair: Pair<Item, Item>? get() = if (champion != null) null else entrants[match * 2] to entrants[match * 2 + 1]

    /** The two films of match [m], for any match played or being decided. */
    fun pairAt(m: Int): Pair<Item, Item>? = if (m in 0 until matches && m <= match) entrants[m * 2] to entrants[m * 2 + 1] else null

    /** Matches still to play before the final, as a name. */
    val round: String
        get() {
            val left = matches - match
            return when {
                left <= 0 -> "Winner"
                left == 1 -> "The Final"
                left <= 3 -> "Semi-final ${3 - left + 1} of 2"
                else -> "Round one, match ${match + 1} of ${seeds.size / 2}"
            }
        }

    /** The film [first] or second of the pair goes through. */
    fun pick(first: Boolean): Bracket {
        val p = pair ?: return this
        return copy(winners = winners + if (first) p.first else p.second)
    }

    /** One step back: the last match is played again. */
    fun undo(): Bracket = if (winners.isEmpty()) this else copy(winners = winners.dropLast(1))

    /** Films knocked out so far: the loser of each match played. */
    val out: Set<String>
        get() = (0 until match).map { m -> if (entrants[m * 2].id == winners[m].id) entrants[m * 2 + 1].id else entrants[m * 2].id }.toSet()

    companion object {
        /**
         * Seeds from [ranked], the profile's unwatched films best first: drawn from the top of
         * the list, and no two from the same leading genre while others remain, so the night
         * offers a real choice. Null when the library has fewer than four to offer.
         */
        fun draw(ranked: List<Item>, seed: Long, size: Int = 8, pool: Int = 40): Bracket? {
            val top = ranked.take(pool).shuffled(kotlin.random.Random(seed))
            val n = when { top.size >= size -> size; top.size >= 4 -> 4; else -> return null }
            val picked = mutableListOf<Item>()
            val genres = mutableSetOf<String>()
            for (i in top) { if (picked.size < n && genres.add(i.genres.firstOrNull() ?: i.id)) picked += i }
            for (i in top) { if (picked.size < n && i !in picked) picked += i }
            return Bracket(picked)
        }
    }
}
