package app.aurora.silo.discover

import app.aurora.silo.Catalog
import app.aurora.silo.CatalogQuery
import app.aurora.silo.Item
import app.aurora.silo.QueryRule
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.JsonPrimitive

/** One person the Academy named for a film: nominated, or the winner. */
enum class Honour { Nominated, Won }

/**
 * What one film did at the Academy Awards. [won] and [lost] hold one letter for each nomination,
 * in the order the app names categories: a film nominated for two songs carries the letter twice.
 */
class Laurel(
    val imdb: String,
    val won: String,
    val lost: String,
    private val people: Map<String, Honour>,
    /** The name and year the Academy lists the film under. Only on a film a row can ask a server for. */
    val title: String? = null,
    val year: Int? = null,
) {
    val wins: Int get() = won.length
    val nominations: Int get() = won.length + lost.length
    val bestPicture: Boolean get() = Laurels.PICTURE in won
    val bestPictureNominee: Boolean get() = Laurels.PICTURE in won || Laurels.PICTURE in lost

    /** The plain names of the categories won, the best known first, each once. */
    val wonNames: List<String> get() = Laurels.names(won)
    val lostNames: List<String> get() = Laurels.names(lost)

    /**
     * What the Academy did for [name] on this film, or null. Only acting, directing and writing are kept:
     * those are the people a cast row shows. Names are matched without case, marks or spaces.
     */
    fun honour(name: String): Honour? = people[Laurels.fold(name)]

    /** "Won 4 Oscars, including Best Picture. 9 nominations." */
    val line: String
        get() {
            fun oscars(n: Int) = if (n == 1) "1 Oscar" else "$n Oscars"
            val first = Laurels.names(if (wins > 0) won else lost).firstOrNull()
            val many = if (wins > 0) wins else nominations
            val what = when {
                first == null -> ""
                many == 1 -> ", for $first"
                else -> ", including $first"
            }
            return if (wins > 0) "Won ${oscars(wins)}$what." + (if (nominations > wins) " $nominations nominations." else "")
            else "Nominated for ${oscars(nominations)}$what."
        }
}

/** A row of the films on a server that the Academy honoured. */
class LaurelRow(val id: String, val title: String, val items: List<Item>)

/**
 * Academy Award nominations and wins for films, from a table that ships with the app: the first
 * ceremony to the [newest]. Films are found by their IMDb id. The table comes from the oscar_data
 * project (BSD 2-Clause); see tools/laurels. "Oscar" and "Academy Award" are trade marks of the
 * Academy of Motion Picture Arts and Sciences; the app uses the words only to say what a film won.
 */
object Laurels {
    const val PICTURE = 'P'
    const val WINNERS = "laurels-winners"
    const val NOMINEES = "laurels-best-picture"
    const val WINNERS_TITLE = "Oscar winners on your shelf"
    const val NOMINEES_TITLE = "Nominated for Best Picture"

    /** The newest ceremony the table holds: 98 is the one of March 2026, for the films of 2025. */
    val newest: Int get() = LaurelsData.NEWEST

    private val categories: List<Pair<Char, String>> by lazy { LaurelsData.CATEGORIES.split('|').map { it[0] to it.drop(1) } }
    private val folds: Map<Char, String> by lazy { LaurelsData.FOLD.split('|').associate { it[0] to it.drop(1) } }
    private val names: List<String> by lazy { LaurelsData.names.flatMap { it.split(',') } }

    /** Each film's line of the table by its IMDb number. Read once, on the first question: keep that off the main thread. */
    private val lines: Map<String, String> by lazy {
        val m = HashMap<String, String>(8192)
        for (chunk in LaurelsData.films) for (line in chunk.split('\n')) m[line.substringBefore('|')] = line
        isRead = true
        m
    }
    @kotlin.concurrent.Volatile private var isRead = false

    /** True once the table has been read: a question then costs one look in a map, and may be asked anywhere. */
    val ready: Boolean get() = isRead

    /** Reads the table now. Call it off the main thread, before the first title page asks. */
    fun warm() { lines.size }

    /** The year of the newest ceremony. Since the sixth, in 1934, there has been one each year. */
    val newestYear: Int get() = 1928 + newest

    /** Under a poster on one of the two rows: what the film did. */
    fun caption(row: String, item: Item): String? = of(item)?.let { l ->
        when {
            row == NOMINEES -> if (l.bestPicture) "Won Best Picture" else "Nominated"
            l.wins == l.nominations -> "Won ${l.wins}"
            else -> "Won ${l.wins} of ${l.nominations}"
        }
    }

    /** A film's prizes in full, for the facts of its page: what it won, then what it was only nominated for. */
    fun told(l: Laurel): String = buildString {
        if (l.wins > 0) append("Won ${l.wins}: " + l.wonNames.joinToString(", ").ifEmpty { "a prize of its year" } + ".")
        if (l.lost.isNotEmpty()) {
            if (isNotEmpty()) append('\n')
            append("Nominated${if (l.wins > 0) " as well" else ""} for ${l.lost.length}: " + l.lostNames.joinToString(", ").ifEmpty { "a prize of its year" } + ".")
        }
    }

    /** The page name of one of the two rows. */
    fun title(row: String): String = if (row == NOMINEES) NOMINEES_TITLE else WINNERS_TITLE

    /** The demo library's films that carry prizes, by their place in it. */
    val demoFilms = setOf(2, 8, 12, 13, 15)

    /** Invented prizes for the invented films of the demo library, so its pages show the feature. Their ids are no IMDb ids. */
    private val demo: Map<String, Laurel> by lazy {
        listOf(
            Laurel("ttdemo15", "PDCM", "AsWEV", mapOf(fold("Dario Cortese") to Honour.Won, fold("Noor Haddad") to Honour.Nominated, fold("Tomas Vey") to Honour.Nominated), "Meridian", 2016),
            Laurel("ttdemo2", "A", "Pw", mapOf(fold("June Okafor") to Honour.Won), "A Quiet Harbour", 2019),
            Laurel("ttdemo12", "I", "", emptyMap(), "Hanul", 2022),
            Laurel("ttdemo13", "", "PI", emptyMap(), "La Grève", 2020),
            Laurel("ttdemo8", "", "C", emptyMap()),
        ).associateBy { it.imdb }
    }

    /** "Penélope Cruz" and "penelope cruz" are one name: small letters and digits only, marks taken off. */
    fun fold(name: String): String {
        val out = StringBuilder(name.length)
        for (c in name.lowercase()) {
            if (c in 'a'..'z' || c in '0'..'9') out.append(c) else folds[c]?.let(out::append)
        }
        return out.toString()
    }

    /** The plain names of the categories in [letters], in the table's order, each once. Prizes without a name are left out. */
    fun names(letters: String): List<String> = categories.filter { it.first in letters && it.second.isNotEmpty() }.map { it.second }

    /** What the film with this IMDb id did at the Academy Awards, or null: no id, or never nominated. */
    fun of(imdbId: String?): Laurel? {
        val id = imdbId?.trim()?.takeIf { it.startsWith("tt") } ?: return null
        demo[id]?.let { return it }
        val number = id.drop(2).takeIf { n -> n.isNotEmpty() && n.all { it in '0'..'9' } } ?: return null
        return lines[number]?.let(::read)
    }

    fun of(item: Item): Laurel? = if (item.type == "movie") of(item.imdbId) else null

    private fun read(line: String): Laurel {
        val p = line.split('|')
        val people = p.getOrNull(3).orEmpty().split(',').filter { it.isNotEmpty() }.mapNotNull { e ->
            names.getOrNull(e.trimEnd('*').toIntOrNull(36) ?: -1)?.let { it.reversed() to if (e.endsWith('*')) Honour.Won else Honour.Nominated }
        }.toMap()
        return Laurel("tt" + p[0], p.getOrNull(1).orEmpty(), p.getOrNull(2).orEmpty(), people, p.getOrNull(5)?.takeIf { it.isNotBlank() }, p.getOrNull(4)?.toIntOrNull())
    }

    /** Every film with a name in the table: the winners of any prize for a long film, and the Best Picture nominees. */
    val named: List<Laurel> by lazy { lines.values.asSequence().filter { it.count { c -> c == '|' } >= 5 }.map(::read).filter { it.title != null }.sortedBy { it.year }.toList() }

    /**
     * The questions that find the named films on a server, sixty names to a question. Silo cannot be asked
     * for an IMDb id, so each film is asked for by the name the Academy lists it under; [rows] then keeps the
     * cards whose IMDb id is the film's. A film the server holds under another name is not found.
     * [demo] asks for the demo library's invented winners too, which no real server is asked for.
     */
    fun queries(demo: Boolean = false): List<CatalogQuery> {
        val titles = (named + if (demo) this.demo.values else emptyList()).mapNotNull { it.title }.distinctBy { it.lowercase() }
        val rules = titles.map { QueryRule("title", "is", JsonPrimitive(it)) } + titles.mapNotNull(Sagas::plainRun).distinct().map { QueryRule("title", "contains", JsonPrimitive(it)) }
        return rules.chunked(Sagas.MAX_RULES).map { CatalogQuery(type = "movie", anyOf = listOf(it), sort = "release_date", limit = 200, skipTotal = true) }
    }

    /**
     * The card's prizes: by its IMDb id, and for a card without one by name and year, as a road matches.
     * [byName] is [named] by folded name.
     */
    private fun laurelOf(card: Item, byName: Map<String, List<Laurel>>): Laurel? {
        if (card.type != "movie") return null
        if (!card.imdbId.isNullOrBlank()) return of(card.imdbId)
        val year = card.year ?: card.releaseDate?.take(4)?.toIntOrNull() ?: return null
        return byName[fold(card.title)]?.firstOrNull { l -> l.year != null && kotlin.math.abs(l.year - year) <= 1 }
    }

    /** The two rows from the cards a server answered with: winners with the most prizes first, then the Best Picture nominees, newest first. */
    fun rows(cards: List<Item>): List<LaurelRow> {
        val byName = named.groupBy { fold(it.title.orEmpty()) }
        val found = cards.distinctBy { it.id }.mapNotNull { c -> laurelOf(c, byName)?.let { c to it } }
        val winners = found.filter { it.second.wins > 0 }.sortedWith(compareByDescending<Pair<Item, Laurel>> { it.second.wins }.thenByDescending { it.second.bestPicture }.thenByDescending { it.first.year ?: 0 })
        val nominees = found.filter { it.second.bestPictureNominee }.sortedWith(compareByDescending<Pair<Item, Laurel>> { it.first.year ?: it.second.year ?: 0 }.thenBy { it.first.title })
        return listOf(LaurelRow(WINNERS, WINNERS_TITLE, winners.map { it.first }), LaurelRow(NOMINEES, NOMINEES_TITLE, nominees.map { it.first }))
    }

    /**
     * Asks [catalog] for every named film, four questions at a time, and sorts the answers into the two rows.
     * A question that fails is left out. When every one fails the failure is thrown: an empty shelf and no answer are not the same.
     */
    suspend fun rows(catalog: Catalog, demo: Boolean = false): List<LaurelRow> = coroutineScope {
        val gate = Semaphore(4)
        val answers = queries(demo).map { q ->
            async { gate.withPermit { try { Result.success(catalog.query(q).items) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { Result.failure(e) } } }
        }.awaitAll()
        if (answers.isNotEmpty() && answers.none { it.isSuccess }) throw answers.first().exceptionOrNull()!!
        rows(answers.flatMap { it.getOrDefault(emptyList()) })
    }
}
