package app.aurora.silo.lounge

import app.aurora.silo.Catalog
import app.aurora.silo.CatalogQuery
import app.aurora.silo.Item
import app.aurora.silo.Rules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlin.random.Random

/** One country in the passport: the films the profile finished from there and the series it has seen enough of. */
class Stamp(val country: Country, val films: List<Item>, val series: List<Item>, /** The country as the server writes it, for a question about its shelf. */ val written: String) {
    val titles: List<Item> get() = films + series
    /** "3 films", "1 film and 2 series". */
    val line: String get() = listOfNotNull(
        films.size.takeIf { it > 0 }?.let { if (it == 1) "1 film" else "$it films" },
        series.size.takeIf { it > 0 }?.let { "$it series" },
    ).joinToString(" and ")
}

/** A continent in the passport's list: how many of its countries are stamped. */
class ContinentTally(val index: Int, val name: String, val stamps: List<Stamp>, val countries: Int)

/** A film from a country the profile has never watched anything from. */
class FarPick(val country: Country, val item: Item)

/**
 * A profile's passport: a stamp for every country it has watched a film or a series from, and the countries on the
 * server's shelf it has not been to yet.
 */
class PassportBook(
    /** Most titles first. */
    val stamps: List<Stamp>,
    /** Countries the library holds titles from and the profile has no stamp for, with the name the server writes each under. */
    val ahead: List<Pair<Country, String>>,
    /** Country names of the server this app could not place on the map. */
    val unplaced: List<String> = emptyList(),
) {
    /** Stamps that count towards the 195. */
    val visited: Int get() = stamps.count { it.country.counted }
    /** Stamps for places that are not among the 195, such as Hong Kong. */
    val others: Int get() = stamps.size - visited
    val codes: Set<String> by lazy { stamps.mapTo(HashSet()) { it.country.code } }

    /** "31 of 195 countries", and the other places when there are any. */
    val headline: String get() = "$visited of ${World.COUNTED} countries" + when (others) { 0 -> ""; 1 -> ", and 1 other place"; else -> ", and $others other places" }

    /** The continents with a stamp, the one with most first, each with its stamps A to Z. */
    val continents: List<ContinentTally> by lazy {
        stamps.groupBy { it.country.continent }.map { (c, l) ->
            ContinentTally(c, World.CONTINENTS[c], l.sortedBy { it.country.name }, World.countries.count { it.continent == c && it.counted })
        }.sortedWith(compareByDescending<ContinentTally> { it.stamps.size }.thenBy { it.name })
    }

    fun stamp(code: String): Stamp? = stamps.firstOrNull { it.country.code == code }
}

/**
 * The Cinema passport. Silo names a title's countries on its own page and not on a card, so the countries are asked
 * for one by one: the watched films of each, and its series.
 */
object Passport {
    /** Episodes finished before a series stamps its country. */
    const val EPISODES = 3
    /** Questions to the server at once. */
    private const val CALLS = 4
    /** Titles read for one country. A stamp needs one. */
    private const val READ = 100

    /** True when [item] stamps its country: a finished film, or a series with [EPISODES] finished episodes. */
    fun counts(item: Item): Boolean = when {
        item.isSeries -> item.played || (item.userState?.watchedCount ?: 0) >= EPISODES
        item.isEpisode -> false
        else -> item.played
    }

    /** The countries as the server writes them, by the place each means. Two spellings of one country fall together. */
    fun placed(written: List<String>): Pair<Map<Country, List<String>>, List<String>> {
        val found = LinkedHashMap<Country, MutableList<String>>()
        val lost = ArrayList<String>()
        for (w in written.distinct()) { if (w.isBlank()) continue; val c = World.find(w); if (c == null) lost += w else found.getOrPut(c) { ArrayList() } += w }
        return found to lost
    }

    /** Reads the whole passport. Throws when the server cannot be asked at all; one country that fails is left out. */
    suspend fun read(catalog: Catalog): PassportBook = coroutineScope {
        val (found, lost) = placed(catalog.facets().countries)
        val gate = Semaphore(CALLS)
        // Each country answers with its stamp, or with what went wrong.
        val read: List<Any> = found.map { (country, names) ->
            async {
                gate.withPermit {
                    try {
                        val films = names.flatMap { catalog.query(CatalogQuery(type = "movie", rules = listOf(Rules.country(it), Rules.watched(true)), sort = "title", desc = false, limit = READ, skipTotal = true)).items }
                        val series = names.flatMap { catalog.query(CatalogQuery(type = "series", rules = listOf(Rules.country(it)), sort = "title", desc = false, limit = READ, skipTotal = true)).items }
                        Stamp(country, films.filter(::counts).distinctBy { it.id }, series.filter(::counts).distinctBy { it.id }, names.first())
                    } catch (e: CancellationException) { throw e } catch (e: Exception) { e }
                }
            }
        }.awaitAll()
        val stamps = read.filterIsInstance<Stamp>()
        if (stamps.isEmpty()) read.filterIsInstance<Exception>().firstOrNull()?.let { throw it }
        book(stamps, lost)
    }

    /** The book from what was read for each country: those with a title that counts are stamps, the rest lie ahead. */
    fun book(read: List<Stamp>, unplaced: List<String> = emptyList()): PassportBook {
        val (stamped, ahead) = read.partition { it.titles.isNotEmpty() }
        return PassportBook(
            stamped.sortedWith(compareByDescending<Stamp> { it.titles.size }.thenBy { it.country.name }),
            ahead.sortedBy { it.country.name }.map { it.country to it.written }, unplaced,
        )
    }

    /** The countries today's "Not visited yet" row calls at: [most] of those ahead, a different draw each [day]. */
    fun calls(book: PassportBook, day: Long, who: Int, most: Int = 10): List<Pair<Country, String>> =
        book.ahead.shuffled(Random(day * 31 + who)).take(most)

    /**
     * Films on the shelf from countries the profile has never watched anything from, one for each country called at.
     * Each country's best unwatched films are read and the day picks among them, so tomorrow shows others.
     */
    suspend fun notVisited(catalog: Catalog, book: PassportBook, day: Long, who: Int, most: Int = 10): List<FarPick> = coroutineScope {
        val gate = Semaphore(CALLS)
        calls(book, day, who, most).mapIndexed { i, (country, written) ->
            async {
                gate.withPermit {
                    try {
                        val films = catalog.query(CatalogQuery(type = "movie", rules = listOf(Rules.country(written), Rules.watched(false)), sort = "rating_imdb", desc = true, limit = 8, skipTotal = true)).items
                        films.filter { !it.played && it.userState?.notInterested != true }.takeIf { it.isNotEmpty() }?.let { FarPick(country, it[Random(day * 131 + who + i).nextInt(it.size)]) }
                    } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
                }
            }
        }.awaitAll().filterNotNull().distinctBy { it.item.id }
    }
}
