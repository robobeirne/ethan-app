package app.aurora.touch

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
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
import app.aurora.touch.design.Arrive
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.Headed
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.library.Books
import app.aurora.touch.library.Shelves
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * What three of the Lounge's pages keep, as on the TV: the week's quests, what this day of the
 * year holds, and who played in what as far as this device has learnt it.
 */
object LoungeTwo {
    /** Goes up with every write, so a page that shows what is kept follows it. */
    private var writes by mutableIntStateOf(0)

    private fun name(env: TouchEnv, what: String) = "lounge.${env.store.profile?.id}.$what"
    fun kept(env: TouchEnv, what: String): String { writes; return env.keep[name(env, what)].orEmpty() }
    fun keep(env: TouchEnv, what: String, value: String) { if (env.keep[name(env, what)].orEmpty() != value) { env.keep[name(env, what)] = value.ifEmpty { null }; writes++ } }

    /** Tests hand over a history of their own. */
    var historySource: (suspend () -> List<Item>)? = null
    private suspend fun history(env: TouchEnv): List<Item> = historySource?.invoke() ?: Lounge.history(env)

    /**
     * The history with what was watched since it was last read: the Lounge keeps its history for some
     * minutes, and a quest should tick when its film ends. One short question after a playback.
     */
    private suspend fun weekHistory(env: TouchEnv): List<Item> {
        val all = history(env)
        if (historySource != null || env.playbacks.value == 0) return all
        val recent = Books.get("lounge-quests-recent", "${Lounge.key(env)}|${env.playbacks.value}") { runCatching { env.catalog.watchHistory(null, 100).items }.getOrDefault(emptyList()) }
        return (recent + all).distinctBy { it.id }
    }

    fun key(env: TouchEnv) = "${Lounge.key(env)}|${KidsMode.on}"
    private suspend fun shelf(env: TouchEnv): List<Item> = Shelves.discovery(env.catalog, env.store.profile?.id, true).library.filter { it.type == "movie" || it.isSeries }

    // ---- Weekly quests

    /** This week's three quests with the profile's progress. The three are kept for the week, and a week with three of three is stamped once. */
    suspend fun quests(env: TouchEnv): QuestWeek = Books.get("lounge-quests", "${key(env)}|${Almanac.today}|${env.playbacks.value}|${historySource != null}") {
        val kids = KidsMode.on
        val facts = QuestFacts(
            shelf = shelf(env),
            history = runCatching { weekHistory(env) }.getOrDefault(emptyList()),
            sagas = runCatching { Shelves.sagas(env.catalog, env.store.profile?.id) }.getOrDefault(emptyList()),
            // A child's pool asks for no director, so their roads are not read.
            directors = if (kids) emptyList() else runCatching { Shelves.directors(env.catalog, env.store.profile?.id) }.getOrDefault(emptyList()),
            kids = kids,
        )
        val today = Almanac.today
        val zone = Lounge.zone()
        val saved = kept(env, QUESTS)
        val week = withContext(Dispatchers.Default) { Quests.week(facts, today, zone, saved) }
        if (week.quests.size == Quests.PER_WEEK) keep(env, QUESTS, week.saved)
        if (week.stamped) keep(env, STAMPS, QuestBook.add(kept(env, STAMPS), week.week))
        week
    }

    fun stamps(env: TouchEnv): String = kept(env, STAMPS)

    // ---- On this day

    /** "On this day" as a row on Home: the setting. Off, Home and its rows sheet are as they were before. */
    fun dayRow(env: TouchEnv): Boolean = kept(env, DAY_ROW) != "off"
    fun setDayRow(env: TouchEnv, on: Boolean) = keep(env, DAY_ROW, if (on) "" else "off")
    /** Hidden among Home's rows, as any row can be, while its setting stays on. */
    fun dayHidden(env: TouchEnv): Boolean = kept(env, DAY_HIDDEN) == "hidden"
    fun setDayHidden(env: TouchEnv, hidden: Boolean) = keep(env, DAY_HIDDEN, if (hidden) "hidden" else "")
    /** The rows above "On this day" on Home, as OwnPlace keeps them. Empty is its own place. */
    fun dayAfter(env: TouchEnv): String = kept(env, DAY_AFTER)
    fun setDayAfter(env: TouchEnv, after: String) = keep(env, DAY_AFTER, after)

    private fun dayKey(env: TouchEnv, whole: Boolean) = "on-this-day${if (whole) "-whole" else ""}:${key(env)}|${Almanac.today}|${historySource != null}"

    /** Today's book if it has been made, for Home and for a tile that should not wait. The Lounge's fuller one leads. */
    fun dayNow(env: TouchEnv): DayBook? = (Memo.values[dayKey(env, true)] ?: Memo.values[dayKey(env, false)]) as? DayBook

    /**
     * What this day holds for the profile, made once a day while the app runs.
     *
     * Home's row asks little: one question to the server for this week's dates in every year, the
     * shelf and the history only where a page has read them already, and otherwise the newest
     * pages of the history back to a year ago. It waits on none of the Lounge's books, so a Home
     * that is left at once holds nothing up. The Lounge's page asks for the [whole] of it: the
     * shelf this device keeps and all the history the Lounge reads.
     */
    suspend fun day(env: TouchEnv, whole: Boolean = false): DayBook {
        (Memo.values[dayKey(env, true)] as? DayBook)?.let { return it }
        if (!whole) (Memo.values[dayKey(env, false)] as? DayBook)?.let { return it }
        val date = Almanac.today
        val k = dayKey(env, whole)
        val shelf = if (whole) shelf(env) else shelfNow(env)
        // No answer from the server leaves the shelf alone.
        val more = withTimeoutOrNull(ASK_MS) { runCatching { env.catalog.query(OnThisDay.query(date)).items }.getOrNull() }.orEmpty().filter { it.type == "movie" || it.isSeries }
        val history = runCatching { if (whole) history(env) else historyNow(env, date) }.getOrDefault(emptyList())
        val zone = Lounge.zone()
        val book = withContext(Dispatchers.Default) { OnThisDay.book(shelf + more, history, date, zone) }
        Memo.values[k] = book
        return book
    }

    /** The shelf if a page has read it in the last minutes, under the name and key [Shelves] keeps it by. */
    private fun shelfNow(env: TouchEnv): List<Item> =
        Books.now<app.aurora.touch.library.Discovery>("discovery", "${env.catalog.hashCode()}|${env.store.profile?.id}|true")?.library.orEmpty().filter { it.type == "movie" || it.isSeries }

    /** The history the Lounge holds if it has read it; else the newest pages, as far back as a year ago and no further than [HOME_PAGES]. */
    private suspend fun historyNow(env: TouchEnv, date: kotlinx.datetime.LocalDate): List<Item> {
        historySource?.let { return it() }
        Books.now<List<Item>>("lounge-history", Lounge.key(env))?.let { return it }
        val since = kotlinx.datetime.LocalDate(date.year - 1, date.month, 1).toString()
        val all = ArrayList<Item>()
        var cursor: String? = null
        repeat(HOME_PAGES) {
            val page = env.catalog.watchHistory(cursor, 100)
            all += page.items
            cursor = page.page?.nextCursor
            if (page.page?.hasMore != true || cursor == null || page.items.isEmpty()) return all
            if ((page.items.last().watch?.watchedAt ?: "") < since) return all
        }
        return all
    }

    // ---- Six degrees

    /** The pair on the page and what was found for it, kept while the app runs so a look at a title's page does not lose it. */
    class Six(val a: Star?, val b: Star?, val result: Degrees? = null, val looked: Looked? = null, val puzzle: Boolean = false)

    @Suppress("UNCHECKED_CAST")
    fun six(env: TouchEnv): MutableState<Six?> = Memo.values.getOrPut("six:${key(env)}") { mutableStateOf<Six?>(null) } as MutableState<Six?>

    fun source(env: TouchEnv): CastSource = CatalogCast(env.catalog)

    private class Held(val index: CastIndex, var saved: Int)

    private suspend fun held(env: TouchEnv): Held {
        val k = "cast:${key(env)}"
        (Memo.values[k] as? Held)?.let { return it }
        val text = env.keep[name(env, CAST)]
        val read = withContext(Dispatchers.Default) { CastIndex.decode(text) }
        return Memo.values.getOrPut(k) { Held(read, read.changes) } as Held
    }

    /** Who played in what, as this device has learnt it for the profile. Read from what the device keeps, once. */
    suspend fun cast(env: TouchEnv): CastIndex = held(env).index

    /** Writes the index down when it has grown. A phone keeps a shorter one than a television: the newest casts. It is written even when the page that asked has gone. */
    suspend fun keepCast(env: TouchEnv) = withContext(NonCancellable) {
        val h = held(env)
        if (h.index.changes != h.saved) {
            h.saved = h.index.changes
            val text = withContext(Dispatchers.Default) { h.index.encode(KEEP_TITLES, KEEP_PEOPLE) }
            env.keep[name(env, CAST)] = text
        }
    }

    /** A title's page has read its cast: the index takes it in, at no cost to the server. */
    suspend fun learn(env: TouchEnv, title: Item) {
        if (title.isEpisode || title.cast.none { it.personId != null }) return
        val h = held(env)
        h.index.learn(title)
        if (h.index.changes - h.saved >= LEARN_EVERY) keepCast(env)
    }

    /** Reads a few casts from the shelf's best-known films when the index is too new to offer any faces. */
    suspend fun warm(env: TouchEnv) {
        val index = cast(env)
        if (index.titlesKnown >= WARM) return
        val films = runCatching { shelf(env) }.getOrDefault(emptyList()).sortedByDescending { it.quality }
        SixDegrees.warm(index, source(env), films, WARM - index.titlesKnown)
        keepCast(env)
    }

    private const val QUESTS = "questsWeek"
    private const val STAMPS = "questStamps"
    private const val DAY_ROW = "dayRow"
    private const val DAY_AFTER = "dayAfter"
    private const val DAY_HIDDEN = "dayHidden"
    private const val CAST = "cast"
    private const val ASK_MS = 8_000L
    private const val HOME_PAGES = 5
    private const val LEARN_EVERY = 6
    private const val KEEP_TITLES = 60
    private const val KEEP_PEOPLE = 40
    const val WARM = 12
}

/** A page's frame, as the Lounge's other pages have it: the sky in the page's colour, Back, the name and a line. */
@Composable
internal fun TwoPage(title: String, line: String?, tint: Color?, content: @Composable ColumnScope.() -> Unit) {
    val list = rememberScrollState()
    SkyBox(tint = tint) { Headed(title) {
        Column(Modifier.fillMaxSize().verticalScroll(list).padding(horizontal = G.gutter)) {
            line?.let { T(it, Type.body); Gap(h = 16.dp) }
            content()
            Gap(h = foot(28))
        }
    } }
}

/** What a page read, in place of its waiting shapes: a cross-fade, as on every page. */
@Composable
internal fun <T> TwoAnswer(load: Loader<T>, content: @Composable ColumnScope.(T) -> Unit) = Arrive(load.state, { it::class }) { s ->
    Column(Modifier.fillMaxWidth()) {
        when (s) {
            Load.Waiting -> Waiting(Modifier.height(120.dp))
            is Load.Failed -> Problem(s.message, onRetry = load::retry)
            is Load.Done -> content(s.value)
        }
    }
}
