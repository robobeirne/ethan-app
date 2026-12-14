package app.aurora.tv

import app.aurora.silo.Item
import app.aurora.silo.discover.MOVIES
import app.aurora.silo.discover.SagaRoad
import app.aurora.silo.discover.Sagas
import app.aurora.silo.lounge.Advent
import app.aurora.silo.lounge.AdventDoor
import app.aurora.silo.PlayRequest
import app.aurora.silo.lounge.BadgeFacts
import app.aurora.silo.lounge.BlindTicket
import app.aurora.silo.lounge.Bracket
import app.aurora.silo.lounge.Channel
import app.aurora.silo.lounge.Channels
import app.aurora.silo.lounge.Question
import app.aurora.silo.lounge.Quiz
import app.aurora.silo.lounge.Tuned
import app.aurora.tv.ui.theme.Today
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
    private var directors: Kept<List<SagaRoad>>? = null
    private var actors: Kept<List<SagaRoad>>? = null
    private var history: Kept<List<Item>>? = null
    private var doors: Kept<List<AdventDoor>>? = null

    /** Tonight's knockout, kept while the app runs so a look at a film's page does not lose it. */
    var night by androidx.compose.runtime.mutableStateOf<Bracket?>(null)
    /** Which draw [night] is: a new one each day, and one more for every New draw. */
    var nightSeed: Long = Today.date.toEpochDay()
    /** True once tonight's winner has been counted towards the Host badge. */
    var nightCounted = false

    private var channels: Kept<List<Channel>>? = null
    /** Seconds since 1970. Tests set the hour, so a channel shows the same film on every run. */
    @Volatile var clock: () -> Long = { System.currentTimeMillis() / 1000 }

    /** The night "Still watching?" was last asked at bedtime, as StillWatching.nightOf names it. */
    @Volatile var askedNight: Long = Long.MIN_VALUE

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

    /** Every director the server holds two films of, as roads: in progress first. */
    suspend fun directorRoads(): List<SagaRoad> {
        directors.fresh()?.let { return it }
        return lock.withLock {
            directors.fresh() ?: app.aurora.silo.discover.Directors.roads(graph.catalog).also { directors = Kept(key, System.currentTimeMillis(), it) }
        }
    }

    fun directorsNow(): List<SagaRoad>? = directors.fresh()

    /** Every actor the server holds two of the table's films of, as roads: in progress first. */
    suspend fun actorRoads(): List<SagaRoad> {
        actors.fresh()?.let { return it }
        return lock.withLock {
            actors.fresh() ?: app.aurora.silo.discover.Actors.roads(graph.catalog).also { actors = Kept(key, System.currentTimeMillis(), it) }
        }
    }

    /** The actors' roads already read. The Lounge's tile shows them and never asks: eighty questions for one line is too many. */
    fun actorsNow(): List<SagaRoad>? = actors.fresh()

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

    // Channels hold through a session: a film finished elsewhere must not reshuffle what is on air.
    private val house get() = "${graph.demo}|${graph.store.profile?.id}"

    /** The channels this library fills, from the newest films Silo lists for the profile. */
    suspend fun channels(): List<Channel> {
        channelsNow()?.let { return it }
        return Channels.build(graph.discovery().titles(MOVIES)).also { channels = Kept(house, System.currentTimeMillis(), it) }
    }

    /** The channels already built, for the player's channel keys. */
    fun channelsNow(): List<Channel>? = channels?.takeIf { it.key == house && System.currentTimeMillis() - it.at < CHANNELS_KEEP_MS }?.value

    /** What [channel] shows this second. */
    fun tune(channel: Channel): Tuned? = Channels.tune(channel, clock())

    /**
     * The stream to open for [channel] now: the film on air, from the second the schedule has
     * reached. A film in its last two minutes is passed over for the one that follows.
     */
    fun tuneIn(channel: Channel): PlayRequest? {
        val t = tune(channel) ?: return null
        val at = Channels.joinAt(t)
        return if (at != null) PlayRequest(t.now.item.id, startAt = at, channelId = channel.id)
        else PlayRequest(t.next.item.id, startAt = 0.0, channelId = channel.id)
    }

    /** Ten questions about the library's own films. The same [seed] asks the same ten. */
    suspend fun quiz(seed: Long): List<Question> = Quiz.round(graph.discovery().titles(MOVIES), seed)

    /** Ticket [n] of the day: an unwatched film in the profile's taste, its name kept back. */
    suspend fun ticket(n: Int): BlindTicket? {
        val d = graph.discovery()
        val ranked = d.taste.rank(d.titles(MOVIES).filter { !it.played && it.progress == null })
        return BlindTicket.draw(ranked, Today.date.toEpochDay() * 31 + (graph.store.profile?.id?.hashCode() ?: 0), n)
    }

    /** Every film the pages here draw on. */
    suspend fun films(): List<Item> = graph.discovery().titles(MOVIES)

    /** Everything the badges count. A part that can't be read counts as nothing. */
    suspend fun badgeFacts(): BadgeFacts = BadgeFacts(
        history = history(),
        ratings = runCatching { graph.catalog.myRatings().size }.getOrDefault(0),
        roads = runCatching { roads() }.getOrDefault(emptyList()),
        doors = Advent.opened(graph.settings.adventOpened, Today.date.year).size,
        nights = graph.settings.movieNights,
    )

    fun forget() { channels = null; roads = null; directors = null; actors = null; history = null; doors = null; night = null; nightCounted = false; nightSeed = Today.date.toEpochDay() }

    companion object {
        private const val KEEP_MS = 10 * 60_000L
        private const val CHANNELS_KEEP_MS = 6 * 3_600_000L
        const val MAX_HISTORY = 2000
    }
}
