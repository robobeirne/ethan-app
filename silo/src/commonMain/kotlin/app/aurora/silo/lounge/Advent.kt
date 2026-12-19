package app.aurora.silo.lounge

import app.aurora.silo.CatalogQuery
import app.aurora.silo.Item
import app.aurora.silo.QueryRule
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number

/** One door of the calendar: its day in December and the film behind it, when the library had one to give. */
data class AdventDoor(val day: Int, val item: Item?)

/**
 * An advent calendar from the library: 24 doors, one film a night from 1 December.
 * Festive films take the odd days and Christmas Eve; the profile's own picks fill the rest.
 */
object Advent {
    const val DOORS = 24

    /** The calendar hangs for all of December. */
    fun inSeason(today: LocalDate): Boolean = today.month.number == 12

    /** The last door that may be opened on [today]: its day of December, capped at 24. 0 outside December. */
    fun openUpTo(today: LocalDate): Int = if (inSeason(today)) minOf(today.day, DOORS) else 0

    private val words = listOf(
        "Christmas", "Santa", "Grinch", "Elf", "Home Alone", "Holiday", "Nutcracker", "Scrooge", "Polar Express", "Klaus", "Noel", "Noelle",
        "Snowman", "Frozen", "Gremlins", "Love Actually", "Miracle on 34th", "Wonderful Life", "Nativity", "Jingle", "Krampus", "Rudolph",
        "Frosty", "Reindeer", "North Pole", "Mistletoe", "Winter", "Xmas",
    )
    private val exact = listOf("Die Hard", "Die Hard 2", "Paddington", "Paddington 2", "Bad Santa", "The Snowman", "Arthur Christmas", "Edward Scissorhands", "Trading Places")

    /** Finds the library's festive and wintry films by name, best scored first. */
    fun query(limit: Int = 100): CatalogQuery = CatalogQuery(
        type = "movie", sort = "rating_tmdb", limit = limit, skipTotal = true,
        anyOf = listOf(words.map { QueryRule("title", "contains", JsonPrimitive(it)) } + exact.map { QueryRule("title", "is", JsonPrimitive(it)) }),
    )

    /** True for a title the calendar counts as festive: its name holds one of the words [query] asks for. */
    fun isFestive(item: Item): Boolean = words.any { item.title.contains(it, ignoreCase = true) } || exact.any { item.title.equals(it, ignoreCase = true) }

    private fun score(i: Item): Double = i.ratingTmdb ?: i.ratingImdb ?: 0.0

    /**
     * The 24 doors for one profile and year. The best festive film waits behind door 24;
     * the others take the odd days, then the even ones. [fill] gives the remaining doors a
     * film each, in its own order. The same [seed] always hangs the same calendar, so a door
     * opened yesterday holds the same film today.
     */
    fun doors(festive: List<Item>, fill: List<Item>, seed: Long): List<AdventDoor> {
        val slots = arrayOfNulls<Item>(DOORS + 1)
        val best = festive.distinctBy { it.id }.sortedByDescending(::score)
        best.firstOrNull()?.let { slots[DOORS] = it }
        val rest = best.drop(1).take(DOORS - 1).shuffled(kotlin.random.Random(seed))
        val order = (DOORS - 1 downTo 1 step 2).toList() + (DOORS - 2 downTo 2 step 2).toList()
        rest.zip(order).forEach { (item, day) -> slots[day] = item }
        val used = slots.filterNotNull().map { it.id }.toMutableSet()
        val more = fill.filter { used.add(it.id) }.iterator()
        for (day in 1..DOORS) if (slots[day] == null && more.hasNext()) slots[day] = more.next()
        return (1..DOORS).map { AdventDoor(it, slots[it]) }
    }

    /** The opened doors of [year] from a saved "2026:1,2,5" line. Another year's line counts as none. */
    fun opened(saved: String, year: Int): Set<Int> {
        val (y, days) = saved.split(":", limit = 2).let { if (it.size == 2) it[0] to it[1] else return emptySet() }
        if (y.toIntOrNull() != year) return emptySet()
        return days.split(",").mapNotNull { it.toIntOrNull() }.filter { it in 1..DOORS }.toSet()
    }

    fun save(opened: Set<Int>, year: Int): String = "$year:" + opened.sorted().joinToString(",")
}
