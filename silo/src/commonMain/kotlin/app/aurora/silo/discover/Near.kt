package app.aurora.silo.discover

import app.aurora.silo.Item

/**
 * What a misspelt search most likely meant. A slip is one letter wrong, missing, extra or swapped with its
 * neighbour, anywhere in the word: "maridian" means Meridian. Short words forgive one slip, longer ones two.
 */
object Near {
    /** The titles among [pool] a slip or two away from [typed], the closest first. Words still being typed count by their beginning. */
    fun titles(typed: String, pool: List<Item>, most: Int = 3): List<Item> {
        val q = plain(typed)
        if (q.length < 3) return emptyList()
        val may = if (q.length <= 4) 1 else 2
        return pool.distinctBy { it.id }
            .mapNotNull { i -> far(q, plain(i.title)).takeIf { it <= may }?.let { i to it } }
            .sortedBy { it.second }.take(most).map { it.first }
    }

    /** The slips between [q] and the nearest run of whole words of [title]. */
    private fun far(q: String, title: String): Int {
        if (title.isEmpty()) return Int.MAX_VALUE
        val words = title.split(' ')
        return words.indices.minOf { at ->
            val rest = words.drop(at).joinToString(" ")
            // The word as a whole, or as much of it as has been typed: one letter more or less is a slip as well.
            minOf(slips(q, words[at]), (-1..1).minOf { slips(q, rest.take(q.length + it)) })
        }
    }

    private fun plain(s: String) = s.lowercase().map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").split(' ').filter { it.isNotEmpty() }.joinToString(" ")

    /** Letters to change, add, drop or swap to turn [a] into [b]. */
    fun slips(a: String, b: String): Int {
        var older = IntArray(0)
        var last = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val now = IntArray(b.length + 1)
            now[0] = i
            for (j in 1..b.length) {
                val same = if (a[i - 1] == b[j - 1]) 0 else 1
                var n = minOf(now[j - 1] + 1, last[j] + 1, last[j - 1] + same)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) n = minOf(n, older[j - 2] + 1)
                now[j] = n
            }
            older = last
            last = now
        }
        return last[b.length]
    }
}
