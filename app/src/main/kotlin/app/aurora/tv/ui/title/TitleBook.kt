package app.aurora.tv.ui.title

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf
import app.aurora.silo.FileShelf
import app.aurora.silo.Item
import app.aurora.silo.discover.LaurelRow
import app.aurora.silo.discover.Laurels
import app.aurora.silo.title.PeopleBook
import app.aurora.silo.title.RibbonBook
import app.aurora.silo.title.Ribbons
import app.aurora.silo.today
import app.aurora.tv.Graph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import java.io.File

/**
 * What the title pages and the posters keep while the app runs: the dates of people, each card's ribbon,
 * Silo's calendar of what airs next, and the two rows of films the Academy honoured.
 */
internal object TitleBook {
    @Volatile private var book: PeopleBook? = null

    /** Birth and death dates, kept in a file of the app's own so a second visit asks nobody. */
    fun people(context: Context): PeopleBook = book ?: synchronized(this) {
        book ?: PeopleBook(FileShelf(File(context.applicationContext.filesDir, "people.txt"))).also { book = it }
    }

    /** Names the server the facts belong to, without writing its address anywhere. */
    fun house(graph: Graph): String = if (graph.demo) "demo" else graph.store.server.orEmpty().hashCode().toUInt().toString(36)

    /** The same for what one profile has watched. */
    fun home(graph: Graph): String = house(graph) + "/" + (graph.store.profile?.id ?: "none")

    val ribbons = RibbonBook()

    /** Goes up when the calendar has come in: cards then look their ribbon up again. */
    val turn = mutableIntStateOf(0)

    private var dayAt = 0L
    private var dayIs: LocalDate = today()

    /** Today, asked of the clock once a minute at most: every card on a page asks. */
    fun day(): LocalDate {
        val now = System.currentTimeMillis()
        if (now - dayAt !in 0 until 60_000) { dayAt = now; dayIs = today() }
        return dayIs
    }

    @Volatile private var fedFor: String? = null
    @Volatile private var fedAt = 0L

    /**
     * Reads the award table and asks Silo's calendar what airs in the next thirty days, both away from the screen's own thread.
     * One question, asked again after six hours or for another server. Called by the first poster that wants a ribbon.
     */
    fun wake(graph: Graph) {
        val house = home(graph) + graph.kids
        val now = System.currentTimeMillis()
        if (fedFor == house && now - fedAt in 0 until SIX_HOURS) return
        fedFor = house; fedAt = now
        graph.scope.launch {
            launch(Dispatchers.Default) { Laurels.warm() }
            val day = today()
            val next = runCatching { Ribbons.coming(graph.catalog.calendar(day.toString(), day.plus(DatePeriod(days = 30)).toString(), "all", java.time.ZoneId.systemDefault().id), day) }
                // No answer: the next page may ask again in a while, and the cards say what they can without it.
                .getOrElse { fedAt = now - SIX_HOURS + 120_000; return@launch }
            withContext(Dispatchers.Main) { if (fedFor == house) { ribbons.calendar(next); turn.intValue++ } }
        }
    }

    private class Rows(val key: String, val at: Long, val rows: List<LaurelRow>)
    @Volatile private var rows: Rows? = null

    /** The films on this server the Academy honoured, asked for once in half an hour. */
    suspend fun laurelRow(graph: Graph, id: String): List<Item> {
        val key = home(graph) + graph.kids
        val now = System.currentTimeMillis()
        val held = rows?.takeIf { it.key == key && now - it.at in 0 until 30 * 60_000 }
            ?: Rows(key, now, withContext(Dispatchers.Default) { Laurels.rows(graph.catalog, demo = graph.demo) }).also { rows = it }
        return held.rows.firstOrNull { it.id == id }?.items.orEmpty()
    }

    private const val SIX_HOURS = 6 * 3_600_000L
}
