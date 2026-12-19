package app.aurora.silo.discover

import app.aurora.silo.Item
import app.aurora.silo.TasteProfile

/**
 * The taste picker's rules: how many picks it asks for, what each count earns on Home,
 * what a save sends to the server, and how a taste reads back in a sentence.
 * Picks are ordinary favourites on the server, so a tick here is a favourite everywhere.
 */
object Taste {
    /** Fewer than this and the server builds one personal row at most. */
    const val MIN = 3
    /** From here the server puts personal rows first on Home. */
    const val STRONG = 10

    /** What the Done button says for [picked] ticks. */
    fun button(picked: Int): String = when {
        picked == 0 -> "Pick $MIN to start"
        picked < MIN -> "Pick ${MIN - picked} more"
        else -> "Done: $picked picked"
    }

    fun ready(picked: Int): Boolean = picked >= MIN

    /** What [picked] favourites earn, in the picker's own line under the title. */
    fun earns(picked: Int): String = when {
        picked < MIN -> "Three picks start your own rows on Home."
        picked < STRONG -> "Your own rows are in. ${STRONG - picked} more and they lead Home."
        else -> "Your own rows lead Home from here."
    }

    /** What a save sends: new ticks to add as favourites, and favourites the picker showed that lost their tick. */
    data class Plan(val add: List<String>, val remove: List<String>) {
        val changes: Boolean get() = add.isNotEmpty() || remove.isNotEmpty()
    }

    /**
     * [before] are the favourites among the titles shown, [picked] the ticks now. A favourite
     * the picker never showed is left alone: no tick was there to take away.
     */
    fun plan(before: Collection<String>, picked: Collection<String>): Plan =
        Plan(picked.filter { it !in before }.distinct(), before.filter { it !in picked }.distinct())

    /** A taste read from titles alone: for the moments before the server has worked its own out, and for the demo. */
    fun summary(liked: List<Item>): TasteProfile {
        val genres = liked.flatMap { it.genres }.groupingBy { it }.eachCount().entries.sortedWith(compareBy({ -it.value }, { it.key })).map { it.key }
        val directors = liked.flatMap { i -> i.crew.filter { it.job.equals("Director", true) }.map { it.name } }
            .groupingBy { it }.eachCount().entries.filter { it.value >= 2 }.sortedWith(compareBy({ -it.value }, { it.key })).map { it.key }
        return TasteProfile(genres.take(5), directors.take(3))
    }

    private fun list(names: List<String>): String = when (names.size) {
        0 -> ""; 1 -> names[0]; 2 -> "${names[0]} and ${names[1]}"
        else -> names.dropLast(1).joinToString(", ") + " and " + names.last()
    }

    /** One sentence for a taste, or null when there is nothing to say yet. */
    fun line(t: TasteProfile?): String? {
        if (t == null || t.isEmpty) return null
        val g = t.topGenres.take(3)
        val d = t.favoriteDirectors.take(2)
        return listOfNotNull(
            g.takeIf { it.isNotEmpty() }?.let { "You lean towards ${list(it)}." },
            d.takeIf { it.isNotEmpty() }?.let { "You keep coming back to ${list(it)}." },
        ).joinToString(" ")
    }

    /** What fed the taste, in plain words: "12 favourites, 8 ratings, 40 watched". Unknown kinds are left out. */
    fun fedBy(t: TasteProfile?): String? {
        val c = t?.signalCounts.orEmpty()
        fun n(vararg keys: String) = keys.sumOf { c[it] ?: 0 }
        fun words(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"
        val parts = listOfNotNull(
            n("favorited", "favorite", "favorites").takeIf { it > 0 }?.let { words(it, "favourite", "favourites") },
            n("rated", "rating", "ratings").takeIf { it > 0 }?.let { words(it, "rating", "ratings") },
            n("watched", "completed", "played").takeIf { it > 0 }?.let { "$it watched" },
        )
        return parts.takeIf { it.isNotEmpty() }?.joinToString(", ")
    }
}
