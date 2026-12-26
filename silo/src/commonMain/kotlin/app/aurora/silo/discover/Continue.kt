package app.aurora.silo.discover

import app.aurora.silo.BrowseQuery
import app.aurora.silo.Catalog
import app.aurora.silo.CatalogQuery
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

/**
 * What you carry on with, the title watched last first.
 *
 * Silo has no such order for a catalog question. "progress" sorts by the share of a film that is
 * behind you, so a film left near its end weeks ago stood before last night's. "date_viewed" counts
 * finished plays only. The date itself comes with one answer: the Continue Watching row of Home,
 * which pages on past what Home shows. So the row says when, and the catalog says what.
 */
object Continue {
    /** As many titles as Silo lists from one row, and as many as the tab reads of its own question. */
    private const val MOST = 200
    /** Series carried on with and missing from the catalog's answer are read one by one, up to this many. */
    private const val EXTRA = 12

    /** When things were watched, by film id or series id, in seconds. */
    class Book(internal val rows: List<List<Item>>) {
        private val exact = HashMap<String, Long>()
        private val near = HashMap<String, Long>()

        init {
            for (row in rows) for ((i, at) in row.zip(dates(row))) {
                val own = seconds(i.progressUpdatedAt)
                if (own != null) exact.latest(key(i), own) else if (at != null) near.latest(key(i), at)
            }
        }

        /**
         * When [i] was last watched. A series also carries the date of its last finished episode, and
         * the later of the two counts. A next episode has no date of its own: its place in Silo's row
         * says about when, and stands in where nothing better is known.
         */
        fun at(i: Item): Long? = listOfNotNull(exact[key(i)], seconds(i.sortMetrics?.viewedAt), seconds(i.progressUpdatedAt)).maxOrNull() ?: near[key(i)]

        /** [items] with the one watched last first. Those without a date keep their order, at the end. */
        fun sort(items: List<Item>): List<Item> = items.sortedByDescending { at(it) ?: Long.MIN_VALUE }

        private fun HashMap<String, Long>.latest(k: String, v: Long) { this[k] = maxOf(this[k] ?: Long.MIN_VALUE, v) }
    }

    /** Reads Home's resume rows in full. An empty book when they do not come: no order is worth an error page. */
    suspend fun book(catalog: Catalog): Book = coroutineScope {
        val rows = quietly { catalog.home() }.orEmpty().filter { (it.isResumeRow || it.isNextUpRow) && it.items.isNotEmpty() }
        Book(rows.map { r ->
            async {
                // What Home shows first, then the rest of the row: an older server answers with nothing more.
                val whole = quietly { catalog.browse(BrowseQuery(source = "section", sectionId = r.id, sort = null, limit = MOST)).items }.orEmpty()
                (whole.ifEmpty { r.items })
            }
        }.awaitAll())
    }

    /** The Continue tab for [kind] (movies or series): every title started, the one watched last first. */
    suspend fun titles(catalog: Catalog, kind: String): List<Item> = read(catalog, kind).second

    /**
     * The same titles as cards that carry on: a series stands as the episode its row holds, so a tap plays
     * it and Remove from Continue watching knows what to remove. A series no row holds stays itself.
     */
    suspend fun cards(catalog: Catalog, kind: String): List<Item> {
        val (book, all) = read(catalog, kind)
        val at = HashMap<String, Item>()
        book.rows.flatten().filter { it.isEpisode }.forEach { e -> e.seriesId?.let { id -> if (id !in at) at[id] = e } }
        return all.map { at[it.id] ?: it }
    }

    private suspend fun read(catalog: Catalog, kind: String): Pair<Book, List<Item>> = coroutineScope {
        val films = kind == MOVIES
        val ask = LibraryTabs.ask(kind, LibraryTabs.CONTINUE)!!
        val book = async { book(catalog) }
        val asked = catalog.query(CatalogQuery(type = if (films) "movie" else "series", rules = ask.rules, sort = ask.sort, desc = ask.desc, limit = MOST)).items
        val b = book.await()
        val have = asked.mapTo(HashSet()) { it.id }
        val row = b.rows.flatten()
        val more = if (films) row.filter { it.type == "movie" && it.id !in have }.distinctBy { it.id } else {
            // A series counts for the catalog once an episode is finished. The first one, half seen, counts here too.
            row.filter { it.isEpisode && it.progressUpdatedAt != null }.mapNotNull { it.seriesId }.distinct().filter { it !in have }
                .take(EXTRA).map { id -> async { quietly { catalog.item(id) } } }.awaitAll().filterNotNull().filter { it.isSeries }
        }
        b to b.sort(asked + more)
    }

    /**
     * One row that resumes, the title watched last first. Silo sends its row in this order and puts next
     * episodes among the rest without a date, so those keep their neighbours.
     */
    fun recentFirst(items: List<Item>): List<Item> =
        items.zip(dates(items)).sortedByDescending { it.second ?: Long.MIN_VALUE }.map { it.first }

    /** A date for each of [row]: its own, else that of the title before it, else of the first one dated. */
    internal fun dates(row: List<Item>): List<Long?> {
        val own = row.map { seconds(it.progressUpdatedAt) }
        var last = own.firstOrNull { it != null }
        return own.map { at -> at?.also { last = it } ?: last }
    }

    private fun key(i: Item) = if (i.isEpisode) i.seriesId ?: i.id else i.id

    /** Seconds since 1970 of a date Silo sends, with a time or without one. */
    internal fun seconds(at: String?): Long? {
        if (at.isNullOrBlank()) return null
        val iso = at.trim().replace(' ', 'T')
        return runCatching { Instant.parse(iso).epochSeconds }.getOrNull()
            ?: runCatching { LocalDate.parse(iso.take(10)).toEpochDays() * 86_400L }.getOrNull()
    }

    private suspend fun <T> quietly(ask: suspend () -> T): T? =
        try { ask() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
}
