package app.aurora.silo.discover

import app.aurora.silo.ScoreShelf
import app.aurora.silo.SiloJson
import app.aurora.silo.SiloRequest
import app.aurora.silo.SiloTransport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** One episode as an episode guide lists it. [airdate] is "2024-05-14", or null where the guide has no day yet. */
data class AiredEpisode(val season: Int, val number: Int, val airdate: String?)

/** Every numbered episode of a series, aired or announced. */
class EpisodeGuide(val episodes: List<AiredEpisode>) {
    private val bySeason = episodes.groupBy { it.season }

    /** The numbers of [season] that had aired by [today], in order. An episode without a day has not aired. */
    fun aired(season: Int, today: LocalDate): List<Int> = bySeason[season].orEmpty()
        .filter { e -> e.airdate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.let { it <= today } == true }.map { it.number }.distinct().sorted()

    /**
     * True when the guide numbers [season] as the library does: it knows the season, and the library holds no number
     * past the guide's last. A library in DVD order or counting on from the season before does not fit, and is left alone.
     */
    fun fits(season: Int, held: Set<Int>): Boolean {
        val known = bySeason[season]?.map { it.number } ?: return false
        return known.isNotEmpty() && held.all { it <= known.max() } && held.any { it in known }
    }
}

/**
 * Episode lists from TVmaze, which asks for no key. One series costs two requests: its IMDb number is looked up,
 * then its episodes are read. The answer is kept on the device for a week. Nothing but the IMDb number leaves:
 * no account, no profile, nothing of what was watched.
 */
class TvMaze(private val transport: SiloTransport, private val shelf: ScoreShelf = ScoreShelf.Memory(), private val nowMs: () -> Long = { kotlin.time.Clock.System.now().toEpochMilliseconds() }) {
    private class Kept(val at: Long, val guide: EpisodeGuide?)

    private val lock = Mutex()
    private var book: LinkedHashMap<String, Kept>? = null
    /** TVmaze asked for a pause: no question before this moment. */
    private var quietUntil = 0L

    /** The guide for the series with IMDb number [imdbId]. Null without a number, when TVmaze does not know it, or gave no answer. */
    suspend fun guide(imdbId: String?): EpisodeGuide? {
        val id = imdbOf(imdbId) ?: return null
        return lock.withLock {
            open()[id]?.takeIf { it.good(nowMs()) }?.let { return@withLock it.guide }
            if (nowMs() < quietUntil) return@withLock null
            val look = ask("$TVMAZE/lookup/shows?imdb=$id") ?: return@withLock null
            if (look.code == 429) { quietUntil = nowMs() + PAUSE_MS; return@withLock null }
            // A series TVmaze does not know is remembered too, for a day.
            if (look.code == 404) { keep(id, null); return@withLock null }
            // The answer is a redirect to the show. A transport that follows it hands over the show itself.
            val show = look.location?.substringAfter("/shows/", "")?.takeWhile { it.isDigit() }?.toLongOrNull()
                ?: (look.body as? JsonObject)?.let { (it["id"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull() }?.takeIf { look.code in 200..299 }
                ?: return@withLock null
            val list = ask("$TVMAZE/shows/$show/episodes") ?: return@withLock null
            if (list.code == 429) { quietUntil = nowMs() + PAUSE_MS; return@withLock null }
            val rows = (list.body as? JsonArray)?.takeIf { list.code in 200..299 } ?: return@withLock null
            EpisodeGuide(episodesIn(rows)).also { keep(id, it) }
        }
    }

    /** Forgets every answer: the setting was turned off. */
    suspend fun forget() = lock.withLock { book = LinkedHashMap(); quietUntil = 0; withContext(Dispatchers.IO) { shelf.write(null) } }

    private class Answer(val code: Int, val body: kotlinx.serialization.json.JsonElement?, val location: String?)
    private suspend fun ask(url: String): Answer? = try {
        withContext(Dispatchers.IO) {
            transport.send(SiloRequest("GET", url, listOf("Accept" to "application/json"))).use { r ->
                Answer(r.code, runCatching { SiloJson.parseToJsonElement(r.string()) }.getOrNull(), r.header("Location"))
            }
        }
    } catch (e: CancellationException) { throw e } catch (e: Exception) { null }

    private fun Kept.good(now: Long) = now - at in 0 until if (guide == null) DAY_MS else KEEP_MS

    /** One line a series: "tt0903747|1700000000000|1x1=2008-01-20,1x2=2008-01-27". A series TVmaze does not know has no episodes and a "-". */
    private suspend fun open(): LinkedHashMap<String, Kept> = book ?: withContext(Dispatchers.IO) {
        LinkedHashMap<String, Kept>().also { m ->
            shelf.read()?.lineSequence()?.forEach { line ->
                val parts = line.split('|')
                val at = parts.getOrNull(1)?.toLongOrNull() ?: return@forEach
                val said = parts.getOrNull(2) ?: return@forEach
                m[parts[0]] = Kept(at, if (said == "-") null else EpisodeGuide(said.split(',').mapNotNull { e ->
                    val s = e.substringBefore('x').toIntOrNull() ?: return@mapNotNull null
                    val n = e.substringAfter('x').substringBefore('=').toIntOrNull() ?: return@mapNotNull null
                    AiredEpisode(s, n, e.substringAfter('=', "").takeIf { it.length == 10 })
                }))
            }
            val now = nowMs()
            m.entries.filter { !it.value.good(now) }.map { it.key }.forEach(m::remove)
        }
    }.also { book = it }

    private suspend fun keep(id: String, guide: EpisodeGuide?) {
        val m = open()
        m.remove(id); m[id] = Kept(nowMs(), guide)
        while (m.size > MOST) m.remove(m.keys.first())
        val text = m.entries.joinToString("") { (k, v) -> "$k|${v.at}|" + (v.guide?.episodes?.joinToString(",") { "${it.season}x${it.number}" + (it.airdate?.let { d -> "=$d" } ?: "") } ?: "-") + "\n" }
        withContext(Dispatchers.IO) { shelf.write(text) }
    }

    companion object {
        private const val TVMAZE = "https://api.tvmaze.com"
        const val KEEP_MS = 7 * 86_400_000L
        private const val DAY_MS = 86_400_000L
        private const val PAUSE_MS = 60_000L
        /** Series kept at most. */
        private const val MOST = 150
        /** The words the setting shows: TVmaze's data is CC BY-SA, which asks for its name. */
        const val CREDIT = "Episode lists from TVmaze"

        /** "tt0903747", or null for anything that is not an IMDb number. */
        fun imdbOf(id: String?): String? = id?.trim()?.takeIf { i -> i.startsWith("tt") && i.length in 4..14 && i.drop(2).all { it.isDigit() } }

        /** The numbered episodes in TVmaze's list. Specials carry no number, or a type of their own, and are left out. */
        fun episodesIn(rows: JsonArray): List<AiredEpisode> = rows.mapNotNull { it as? JsonObject }.mapNotNull { o ->
            val type = (o["type"] as? JsonPrimitive)?.contentOrNull
            if (type != null && type != "regular") return@mapNotNull null
            val season = (o["season"] as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 } ?: return@mapNotNull null
            val number = (o["number"] as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 } ?: return@mapNotNull null
            val day = (o["airdate"] as? JsonPrimitive)?.contentOrNull?.takeIf { d -> d.length == 10 && runCatching { LocalDate.parse(d) }.isSuccess }
            AiredEpisode(season, number, day)
        }.distinctBy { it.season to it.number }

        /**
         * A made-up guide for the demo library, so the setting has something to show without a question to anyone:
         * every season as the library holds it, its gaps filled, and after the last season one more aired episode
         * and one that airs next month.
         */
        fun demo(series: SeriesEpisodes, today: LocalDate): EpisodeGuide {
            val seasons = series.seasons.filter { !it.first.isSpecials && it.first.number > 0 && it.second.isNotEmpty() }
            val last = seasons.lastOrNull()?.first?.number
            return EpisodeGuide(seasons.flatMap { (s, l) ->
                val top = l.maxOf { it.episodeNumber ?: 0 }
                (1..top).map { AiredEpisode(s.number, it, "2001-01-01") } + if (s.number == last) listOf(AiredEpisode(s.number, top + 1, "2001-01-01"), AiredEpisode(s.number, top + 2, LocalDate(today.year + 1, 1, 1).toString())) else emptyList()
            })
        }
    }
}
