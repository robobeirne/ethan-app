package app.aurora.tv

import app.aurora.silo.Catalog
import app.aurora.silo.FileShelf
import app.aurora.silo.Item
import app.aurora.silo.OkHttpTransport
import app.aurora.silo.PlayRequest
import app.aurora.silo.discover.Kids
import app.aurora.silo.discover.KidsLevel
import app.aurora.silo.discover.SeriesDesk
import app.aurora.silo.discover.SeriesEpisodes
import app.aurora.silo.discover.SeriesHost
import app.aurora.silo.discover.TvMaze
import app.aurora.silo.lounge.Recap
import app.aurora.tv.ui.theme.Today
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import java.util.concurrent.TimeUnit

/** What a series page shows beyond its episodes: the grid of scores with its gaps, and how much is left to watch. */
typealias SeriesFacts = app.aurora.silo.discover.SeriesFacts

/**
 * The TV's desk for a series: its episodes read whole, once, for the page, the grid of scores, the card before an
 * episode and the player's pause card. The reading itself is shared with the phone ([SeriesDesk]); this says who
 * watches, which settings are on and where the pace book is kept.
 */
class SeriesBook(private val graph: Graph, shelfFile: java.io.File) : SeriesHost {
    /** Episode lists from TVmaze, asked only with the setting on. Its own client: no Silo sign-in rides along. */
    @androidx.annotation.VisibleForTesting var tvmaze = TvMaze(
        OkHttpTransport(okhttp3.OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).callTimeout(12, TimeUnit.SECONDS).build()), FileShelf(shelfFile), System::currentTimeMillis)

    private val desk = SeriesDesk(this)
    val shelf get() = desk.shelf

    /** The demo shows no card before an episode, as its history's dates are fixed. A test that wants to see one says so. */
    @get:androidx.annotation.VisibleForTesting var demoCards: Boolean
        get() = desk.demoCards
        set(v) { desk.demoCards = v }
    /** The demo library comes with a pace of its own, so its pages have a day to name. A test can take it away. */
    @get:androidx.annotation.VisibleForTesting var demoPace: Boolean
        get() = desk.demoPace
        set(v) { desk.demoPace = v }

    /** True where the page may show scores and gaps: not in Kids mode, whose pages stay plain. */
    val marks: Boolean get() = !graph.kids

    override val catalog: Catalog get() = graph.catalog
    override val who: String get() = "${graph.demo}|${graph.store.profile?.id}|${graph.kids}"
    override val tick: Int get() = graph.homeTick
    override val today: LocalDate get() = Today.date.let { LocalDate(it.year, it.monthValue, it.dayOfMonth) }
    override val demo: Boolean get() = graph.demo
    /** An episode guide is asked with the setting on, and never from a child's pages. */
    override val guide: TvMaze? get() = tvmaze.takeIf { graph.settings.tvmazeCheck && !graph.kids }
    override val timeLeft: Boolean get() = graph.settings.seriesTimeLeft
    override fun mayHold(request: PlayRequest): Boolean = graph.settings.let { s -> s.previouslyOn && !s.simpleMode && !(graph.kids && Kids.level(s.kidsLevel) == KidsLevel.Little) }
    override val paceBook: String get() = graph.settings.paceBook
    override suspend fun savePace(saved: String) = withContext(Dispatchers.Main.immediate) { graph.settings.paceBook = saved }

    suspend fun episodes(seriesId: String): SeriesEpisodes = desk.episodes(seriesId)
    fun factsNow(seriesId: String): SeriesFacts? = desk.factsNow(seriesId)
    fun factsBefore(seriesId: String): SeriesFacts? = desk.factsBefore(seriesId)
    suspend fun facts(series: Item): SeriesFacts = desk.facts(series)

    /** "IMDb 8.3, series average 8.5" for the episode that plays, with the scores' setting on. */
    suspend fun pauseLine(episode: Item): String? = if (graph.settings.episodeScores && marks) desk.pauseLine(episode) else null

    /** True when nothing needs to be asked to know that [request] starts without a card. */
    fun plain(request: PlayRequest): Boolean = desk.plain(request)
    /** The card to show before [request] plays, or null for none. */
    suspend fun recap(request: PlayRequest): Recap? = desk.recap(request)

    fun forget() = desk.forget()
}
