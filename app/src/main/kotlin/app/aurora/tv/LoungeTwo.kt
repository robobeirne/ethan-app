package app.aurora.tv

import app.aurora.silo.Item
import app.aurora.silo.SiloJson
import app.aurora.silo.lounge.Almanac
import app.aurora.silo.lounge.CastIndex
import app.aurora.silo.lounge.CastSource
import app.aurora.silo.lounge.CatalogCast
import app.aurora.silo.lounge.DayBook
import app.aurora.silo.lounge.Degrees
import app.aurora.silo.lounge.Looked
import app.aurora.silo.lounge.OnThisDay
import app.aurora.silo.lounge.QuestBook
import app.aurora.silo.lounge.QuestFacts
import app.aurora.silo.lounge.QuestWeek
import app.aurora.silo.lounge.Quests
import app.aurora.silo.lounge.SixDegrees
import app.aurora.silo.lounge.Star
import app.aurora.tv.ui.theme.Today
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toKotlinLocalDate
import kotlinx.datetime.toKotlinTimeZone
import kotlinx.serialization.Serializable
import java.io.File
import java.time.ZoneId

/**
 * What three of the Lounge's pages keep: the week's quests, what this day of the year holds, and
 * who played in what as far as this television has learnt it. Each is worked out once and kept,
 * so the hub's tiles, Home's row and the pages behind them ask Silo one time between them.
 */
class LoungeTwo(private val graph: Graph, private val dir: File) {
    // The demo library's anniversaries follow the day this television shows, which tests set.
    init { Almanac.now = { Today.date.toKotlinLocalDate() } }

    private class Kept<T>(val key: String, val value: T)

    val zone: TimeZone get() = ZoneId.systemDefault().toKotlinTimeZone()
    val today: LocalDate get() = Today.date.toKotlinLocalDate()
    private val house get() = "${graph.demo}|${graph.kids}|${graph.store.profile?.id}"
    private suspend fun shelf(): List<Item> = graph.discovery().library.filter { it.type == "movie" || it.isSeries }

    // ---- Weekly quests

    private var quests: Kept<QuestWeek>? = null
    private val questKey get() = "$house|${graph.homeTick}|$today"

    /** The week's quests as last counted, for a tile that should not wait. */
    fun questsNow(): QuestWeek? = quests?.takeIf { it.key == questKey }?.value

    /**
     * This week's three quests with the profile's progress. The three are kept for the week, and a
     * week with three of three is stamped once.
     */
    suspend fun quests(): QuestWeek {
        questsNow()?.let { return it }
        val k = questKey
        val kids = graph.kids
        val facts = QuestFacts(
            shelf = shelf(),
            history = runCatching { graph.lounge.history() }.getOrDefault(emptyList()),
            sagas = runCatching { graph.lounge.roads() }.getOrDefault(emptyList()),
            // A child's pool asks for no director, so their roads are not read.
            directors = if (kids) emptyList() else runCatching { graph.lounge.directorRoads() }.getOrDefault(emptyList()),
            kids = kids,
        )
        val week = Quests.week(facts, today, zone, graph.settings.questsWeek)
        withContext(Dispatchers.Main.immediate) {
            if (week.quests.size == Quests.PER_WEEK && graph.settings.questsWeek != week.saved) graph.settings.questsWeek = week.saved
            if (week.stamped) QuestBook.add(graph.settings.questStamps, week.week).let { if (it != graph.settings.questStamps) graph.settings.questStamps = it }
        }
        quests = Kept(k, week)
        return week
    }

    // ---- On this day

    @Serializable
    private class SavedDay(val key: String, val book: DayBook)

    private var day: Kept<DayBook>? = null
    private val dayLock = Mutex()
    private val dayKey get() = "$house|$today"
    private val dayFile get() = File(dir, "on-this-day.json")

    /** Today's book if it has been made, for Home and for a tile that should not wait. */
    fun dayNow(): DayBook? = day?.takeIf { it.key == dayKey }?.value

    /**
     * What this day holds for the profile. Made once a day: from the shelf this television keeps,
     * one question to the server for the titles the shelf is too short to hold, and the profile's
     * history. The answer is kept on the device until the date changes.
     */
    suspend fun day(): DayBook {
        dayNow()?.let { return it }
        return dayLock.withLock {
            dayNow() ?: run {
                val k = dayKey
                val date = today
                val saved = withContext(Dispatchers.IO) { runCatching { SiloJson.decodeFromString(SavedDay.serializer(), dayFile.readText()) }.getOrNull() }
                val book = saved?.takeIf { it.key == k && it.book.today == date }?.book ?: run {
                    val shelf = shelf()
                    // The shelf holds the newest few hundred. The server is asked once for this week's dates in every year; no answer leaves the shelf alone.
                    val more = withTimeoutOrNull(ASK_MS) { runCatching { graph.catalog.query(OnThisDay.query(date)).items }.getOrNull() }.orEmpty().filter { it.type == "movie" || it.isSeries }
                    val history = runCatching { graph.lounge.history() }.getOrDefault(emptyList())
                    OnThisDay.book(shelf + more, history, date, zone).also { made ->
                        withContext(Dispatchers.IO) { runCatching { dayFile.writeText(SiloJson.encodeToString(SavedDay.serializer(), SavedDay(k, made))) } }
                    }
                }
                day = Kept(k, book)
                book
            }
        }
    }

    // ---- Six degrees

    private var cast: Kept<CastIndex>? = null
    private var castSaved = 0
    private val castLock = Mutex()
    private val castFile get() = File(dir, "cast-${if (graph.demo) "demo" else (graph.store.server?.hashCode() ?: 0).toString(16)}-${if (graph.kids) "kids-" else ""}${graph.store.profile?.id ?: "none"}.json")

    /** The pair on the page and what was found for it, kept while the app runs so a look at a title's page does not lose it. */
    class Six(val a: Star?, val b: Star?, val result: Degrees? = null, val looked: Looked? = null, val puzzle: Boolean = false)
    private val sixKept = androidx.compose.runtime.mutableStateOf<Kept<Six>?>(null)
    fun sixNow(): Six? = sixKept.value?.takeIf { it.key == house }?.value
    fun six(value: Six?) { sixKept.value = value?.let { Kept(house, it) } }

    val source: CastSource get() = CatalogCast(graph.catalog)

    /** Who played in what, as this television has learnt it for the profile. Read from the device once. */
    suspend fun cast(): CastIndex {
        cast?.takeIf { it.key == house }?.let { return it.value }
        return castLock.withLock {
            cast?.takeIf { it.key == house }?.value ?: run {
                val k = house
                val file = castFile
                withContext(Dispatchers.IO) { CastIndex.decode(runCatching { file.readText() }.getOrNull()) }.also { cast = Kept(k, it); castSaved = it.changes }
            }
        }
    }

    /** The index if it has been read, for a tile that should not wait. */
    fun castNow(): CastIndex? = cast?.takeIf { it.key == house }?.value

    /** Writes the index down when it has grown since it was last written. */
    suspend fun keepCast() {
        val index = castNow() ?: return
        val file = castFile
        castLock.withLock {
            if (index.changes == castSaved) return
            val at = index.changes
            withContext(Dispatchers.IO) { runCatching { file.writeText(index.encode()) } }
            castSaved = at
        }
    }

    /** A title's page has read its cast: the index takes it in, at no cost to the server. */
    fun learn(title: Item) {
        if (title.isEpisode || title.cast.none { it.personId != null }) return
        graph.scope.launch {
            runCatching {
                val index = cast()
                index.learn(title)
                if (index.changes - castSaved >= LEARN_EVERY) keepCast()
            }
        }
    }

    /** Today's pair, drawn from the faces the index knows. Null while it knows too few. */
    suspend fun puzzle(): SixDegrees.Puzzle? = withContext(Dispatchers.Default) { SixDegrees.daily(cast(), Today.date.toEpochDay()) }

    /** Reads a few casts from the shelf's best-known films when the index is too new to offer any faces. */
    suspend fun warm() {
        val index = cast()
        if (index.titlesKnown >= WARM) return
        val films = runCatching { shelf() }.getOrDefault(emptyList()).sortedByDescending { it.quality }
        SixDegrees.warm(index, source, films, WARM - index.titlesKnown)
        keepCast()
    }

    companion object {
        private const val ASK_MS = 8_000L
        private const val LEARN_EVERY = 6
        /** Casts read on a first visit, so the page has faces and a puzzle to offer. */
        const val WARM = 12
    }
}
