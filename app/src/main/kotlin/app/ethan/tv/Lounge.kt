package app.ethan.tv

import app.ethan.silo.Item
import app.ethan.silo.discover.MOVIES
import app.ethan.silo.discover.SagaRoad
import app.ethan.silo.discover.Sagas
import app.ethan.silo.lounge.Advent
import app.ethan.silo.lounge.AdventDoor
import app.ethan.silo.lounge.BadgeFacts
import app.ethan.silo.lounge.Bracket
import app.ethan.tv.ui.theme.Today
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * What the Lounge's pages share: the profile's saga roads, its whole watch history and this
 * year's advent calendar. Each is read once and kept for a few minutes, so the hub's tiles
 * and the pages behind them ask Silo one time between them.
 */
class Lounge(private val graph: Graph) {
    private class Kept<T>(val key: String, val at: Long, val value: T)

    private val lock = Mutex()
    private var roads: Kept<List<SagaRoad>>? = null
    private var history: Kept<List<Item>>? = null
    private var doors: Kept<List<AdventDoor>>? = null

    /** Tonight's knockout, kept while the app runs so a look at a film's page does not lose it. */
    var night by androidx.compose.runtime.mutableStateOf<Bracket?>(null)
    /** Which draw [night] is: a new one each day, and one more for every New draw. */
    var nightSeed: Long = Today.date.toEpochDay()
    /** True once tonight's winner has been counted towards the Host badge. */
    var nightCounted = false

    /** Tests hand over a history of their own. */
    @Volatile var historySource: (suspend () -> List<Item>)? = null

    // A change Silo reports, such as a film finished, makes the next read fresh.
    private val key get() = "${graph.demo}|${graph.store.profile?.id}|${graph.homeTick}"
    private fun <T> Kept<T>?.fresh(): T? = this?.takeIf { it.key == key && System.currentTimeMillis() - it.at < KEEP_MS }?.value

    /** Every saga the server holds two titles of, in progress first. */
    suspend fun roads(): List<SagaRoad> {
        roads.fresh()?.let { return it }
        return lock.withLock {
            roads.fresh() ?: Sagas.roads(graph.catalog).also { roads = Kept(key, System.currentTimeMillis(), it) }
        }
    }

    /** The roads already read, for a tile that should not wait. */
    fun roadsNow(): List<SagaRoad>? = roads.fresh()

    /**
     * The profile's watch history, newest first: one card for each film and series, as Silo
     * keeps it. Read in pages of 100 up to [MAX_HISTORY] cards.
     */
    suspend fun history(): List<Item> {
        history.fresh()?.let { return it }
        historySource?.let { return it() }
        val k = key
        val all = ArrayList<Item>()
        var cursor: String? = null
        while (all.size < MAX_HISTORY) {
            val page = graph.catalog.watchHistory(cursor, 100)
            all += page.items
            cursor = page.page?.nextCursor
            if (page.page?.hasMore != true || cursor == null || page.items.isEmpty()) break
        }
        history = Kept(k, System.currentTimeMillis(), all)
        return all
    }

    /** This December's doors for the profile: the library's festive films, then its own picks. */
    suspend fun advent(): List<AdventDoor> {
        doors.fresh()?.let { return it }
        val k = key
        val year = Today.date.year
        val festive = runCatching { graph.catalog.query(Advent.query()).items }.getOrDefault(emptyList())
        val d = runCatching { graph.discovery() }.getOrNull()
        // Unwatched films in the profile's taste fill the doors festive films leave.
        val fill = d?.let { it.taste.rank(it.titles(MOVIES).filter { f -> !f.played && f.progress == null }) }.orEmpty().take(60)
        val seed = year * 31L + (graph.store.profile?.id?.hashCode() ?: 0)
        return Advent.doors(festive, fill, seed).also { doors = Kept(k, System.currentTimeMillis(), it) }
    }

    /** Eight unwatched films in the profile's taste, drawn afresh for each [seed]. Null in a library too small. */
    suspend fun bracket(seed: Long): Bracket? {
        val d = graph.discovery()
        val pool = d.taste.rank(d.titles(MOVIES).filter { !it.played && it.progress == null })
        return Bracket.draw(pool, seed)
    }

    /** Everything the badges count. A part that can't be read counts as nothing. */
    suspend fun badgeFacts(): BadgeFacts = BadgeFacts(
        history = history(),
        ratings = runCatching { graph.catalog.myRatings().size }.getOrDefault(0),
        roads = runCatching { roads() }.getOrDefault(emptyList()),
        doors = Advent.opened(graph.settings.adventOpened, Today.date.year).size,
        nights = graph.settings.movieNights,
    )

    fun forget() { roads = null; history = null; doors = null; night = null; nightCounted = false; nightSeed = Today.date.toEpochDay() }

    companion object {
        private const val KEEP_MS = 10 * 60_000L
        const val MAX_HISTORY = 2000
    }
}
