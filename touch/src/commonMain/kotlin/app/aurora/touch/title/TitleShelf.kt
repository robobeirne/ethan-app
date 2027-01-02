package app.aurora.touch.title

import androidx.compose.runtime.mutableIntStateOf
import app.aurora.silo.Item
import app.aurora.silo.ScoreShelf
import app.aurora.silo.UpcomingEvent
import app.aurora.silo.discover.LaurelRow
import app.aurora.silo.discover.Laurels
import app.aurora.silo.nowMillis
import app.aurora.silo.title.PeopleBook
import app.aurora.silo.title.Ribbon
import app.aurora.silo.title.RibbonBook
import app.aurora.silo.title.Ribbons
import app.aurora.silo.today
import app.aurora.touch.Keep
import app.aurora.touch.KidsMode
import app.aurora.touch.Prefs
import app.aurora.touch.TouchEnv
import kotlin.concurrent.Volatile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/**
 * What the title pages and the posters keep while the app runs: the dates of people, each card's ribbon,
 * Silo's calendar of what airs next, and the two rows of films the Academy honoured.
 */
internal object TitleShelf {
    /** The dates of people among the small things this device keeps. */
    private class KeepShelf(private val keep: Keep) : ScoreShelf {
        override fun read(): String? = keep[KEY]
        override fun write(text: String?) { keep[KEY] = text }
    }

    private var book: PeopleBook? = null
    private var bookOn: Keep? = null

    /** Birth and death dates, kept on this device so a second visit asks nobody. */
    fun people(env: TouchEnv): PeopleBook {
        val keep = env.keep
        book?.takeIf { bookOn === keep }?.let { return it }
        return PeopleBook(KeepShelf(keep)).also { book = it; bookOn = keep }
    }

    /** Names the server the facts belong to, without writing its address anywhere. */
    fun house(env: TouchEnv): String = if (env.demo) "demo" else env.store.server.orEmpty().hashCode().toUInt().toString(36)

    /** The same for what one profile sees. */
    fun home(env: TouchEnv): String = house(env) + "/" + (env.store.profile?.id ?: "none") + if (KidsMode.on) "/kids" else ""

    private val ribbons = RibbonBook()

    /** Goes up when the calendar has come in: cards then look their ribbon up again. */
    private val turn = mutableIntStateOf(0)

    private var dayAt = 0L
    private var dayIs: LocalDate = today()

    /** Today, asked of the clock once a minute at most: every card on a page asks. */
    fun day(): LocalDate {
        val now = nowMillis()
        if (now - dayAt !in 0 until 60_000) { dayAt = now; dayIs = today() }
        return dayIs
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var fedFor: String? = null
    @Volatile private var fedAt = 0L
    @Volatile private var arrived: Pair<String, Map<String, UpcomingEvent>>? = null

    /**
     * Reads the award table and asks Silo's calendar what airs in the next thirty days, both away from the thread that draws.
     * One question, asked again after six hours or for another server or profile. Called by the first poster that wants a ribbon.
     */
    private fun wake(env: TouchEnv) {
        val home = home(env)
        val now = nowMillis()
        if (fedFor == home && now - fedAt in 0 until SIX_HOURS) return
        fedFor = home; fedAt = now
        val catalog = env.catalog
        scope.launch {
            Laurels.warm()
            val day = today()
            val next = try { Ribbons.coming(catalog.calendar(day.toString(), day.plus(DatePeriod(days = 30)).toString(), "all", kotlinx.datetime.TimeZoneContext.System.currentTimeZone().id), day) }
                catch (e: CancellationException) { throw e }
                // No answer: a later page may ask again in a while, and the cards say what they can without it.
                catch (e: Exception) { fedAt = now - SIX_HOURS + 120_000; return@launch }
            arrived = home to next
            turn.intValue++
        }
    }

    /** True where ribbons may show at all: the setting is on, and the pages are not a child's, for whom nothing is news. */
    private val shows: Boolean get() = Prefs.posterRibbons && !KidsMode.on

    /**
     * The ribbon of a series card: "New episode", "Returns 12 Jan", "Ended". Null for a film, and with Ribbons on posters off.
     * The answer is kept by the card's id, so a card built again only looks it up. Called while a page is built.
     */
    fun ribbon(env: TouchEnv, item: Item): Ribbon? {
        if (!item.isSeries || !shows) return null
        wake(env)
        return known(item)
    }

    /** The same for a screen reader, from what is known already. */
    fun said(item: Item): String? = if (!item.isSeries || !shows) null else known(item)?.text

    /** Whoever asks hears of the calendar once it has come in, and the calendar is taken up on the thread that draws. */
    private fun known(item: Item): Ribbon? {
        turn.intValue
        arrived?.let { (home, next) -> arrived = null; if (home == fedFor) ribbons.calendar(next) }
        return ribbons.of(item, day())
    }

    private class Rows(val key: String, val at: Long, val rows: List<LaurelRow>)
    @Volatile private var rows: Rows? = null

    /** The films on this server the Academy honoured, asked for once in half an hour. */
    suspend fun laurelRow(env: TouchEnv, id: String): List<Item> {
        val key = home(env)
        val now = nowMillis()
        val held = rows?.takeIf { it.key == key && now - it.at in 0 until HALF_HOUR }
            ?: Rows(key, now, withContext(Dispatchers.Default) { Laurels.rows(env.catalog, demo = env.demo) }).also { rows = it }
        return held.rows.firstOrNull { it.id == id }?.items.orEmpty()
    }

    private const val KEY = "title.people"
    private const val SIX_HOURS = 6 * 3_600_000L
    private const val HALF_HOUR = 30 * 60_000L
}
