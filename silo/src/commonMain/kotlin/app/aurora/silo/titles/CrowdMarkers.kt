package app.aurora.silo.titles

import app.aurora.silo.Catalog
import app.aurora.silo.Item
import app.aurora.silo.MarkerSegment
import app.aurora.silo.ScoreShelf
import app.aurora.silo.SiloJson
import app.aurora.silo.SiloRequest
import app.aurora.silo.SiloTransport
import app.aurora.silo.TimeRange
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/**
 * What TheIntroDB is asked about: a film by its TMDB number, or its IMDb number where it has no other; an episode by
 * its series' TMDB number with season and episode. [seconds] is how long the file runs: the site holds marks for
 * each cut of a film and picks the one of this length.
 */
data class CrowdAsk(val tmdb: Long?, val imdb: String?, val season: Int?, val episode: Int?, val seconds: Double) {
    /** Where the answer is kept. The length counts to ten seconds: another cut of the film is another question. */
    val key: String get() = (if (tmdb != null) "tmdb/$tmdb" else "imdb/$imdb") + (if (season != null) "/$season/$episode" else "") + "@" + (seconds / 10).toLong()
    val query: String get() = listOfNotNull(tmdb?.let { "tmdb_id=$it" } ?: "imdb_id=$imdb", season?.let { "season=$it" }, episode?.let { "episode=$it" },
        seconds.takeIf { it > 0 }?.let { "duration_ms=${(it * 1000).toLong()}" }).joinToString("&")
}

/** The rules for skip marks from the crowd: when to ask, what to believe, and how they stand beside Silo's own. */
object CrowdRules {
    /** An intro or a recap longer than this is no intro. */
    const val LONGEST_OPENING = 600.0
    /** End credits and previews run half an hour at most. */
    const val LONGEST_ENDING = 1800.0
    /** The shortest range worth a button. */
    const val SHORTEST = 5.0
    /** Marks made for a file this much longer than ours still end with ours. Past it they belong to another cut. */
    const val OVERRUN = 120.0
    val KINDS = listOf("recap", "intro", "credits", "preview")

    /** The kinds Silo itself marked. [credits]: its single end-credits range, where the list holds none. */
    fun known(own: List<MarkerSegment>, credits: TimeRange?): Set<String> = own.filter { it.end > it.start }.map { it.kind }.toSet() + if (credits != null) setOf("credits") else emptySet()

    /** Is there a gap the crowd may fill? Only where Silo gives no intro or no end credits. */
    fun needed(own: List<MarkerSegment>, credits: TimeRange?): Boolean = known(own, credits).let { "intro" !in it || "credits" !in it }

    /**
     * Whom to ask about [watch]. [series] is the series of an episode, read in full: only there does Silo say its TMDB number.
     * Null for a title with no number, a channel's programme, or anything that is neither film nor episode.
     */
    fun ask(watch: Item, series: Item?, seconds: Double): CrowdAsk? {
        fun tmdb(i: Item?) = i?.tmdbId?.trim()?.toLongOrNull()?.takeIf { it in 1..10_000_000 }
        return when (watch.type) {
            "movie" -> {
                val imdb = watch.imdbId?.trim()?.takeIf { i -> i.startsWith("tt") && i.length in 9..10 && i.drop(2).all { it.isDigit() } }
                val n = tmdb(watch)
                if (n == null && imdb == null) null else CrowdAsk(n, imdb.takeIf { n == null }, null, null, seconds)
            }
            "episode" -> {
                val s = watch.seasonNumber?.takeIf { it in 0..1000 } ?: return null
                val e = watch.episodeNumber?.takeIf { it in 1..10_000 } ?: return null
                CrowdAsk(tmdb(series) ?: return null, null, s, e, seconds)
            }
            else -> null
        }
    }

    /** Reads [watch]'s numbers from [catalog], one question to Silo for an episode, and says whom to ask. */
    suspend fun ask(catalog: Catalog, watch: Item, seconds: Double): CrowdAsk? {
        val whole = when {
            watch.isEpisode -> watch.seriesId?.let { id -> runCatching { catalog.item(id) }.getOrNull() }
            watch.tmdbId == null && watch.imdbId == null -> runCatching { catalog.item(watch.id) }.getOrNull()
            else -> null
        }
        return if (watch.isEpisode) ask(watch, whole, seconds) else ask(whole ?: watch, null, seconds)
    }

    /**
     * One range as the site gave it, made fit for a file [seconds] long, or null for nonsense: an end before its start,
     * an intro of more than ten minutes or in the second half of the film, credits that start in its first half,
     * anything outside the file. A missing start is the start of the file, a missing end its end.
     */
    fun sane(kind: String, startMs: Long?, endMs: Long?, seconds: Double): MarkerSegment? {
        if (kind !in KINDS || seconds <= 0) return null
        val opening = kind == "intro" || kind == "recap"
        // No bounds at all is the site's way to say "this one has no such part".
        if ((startMs ?: 0L) == 0L && (endMs ?: 0L) == 0L) return null
        if (opening && endMs == null || !opening && startMs == null) return null
        val start = (startMs ?: 0L) / 1000.0
        var end = endMs?.let { it / 1000.0 } ?: seconds
        if (start < 0 || end <= start) return null
        if (end > seconds) { if (opening || end > seconds + OVERRUN) return null; end = seconds }
        val length = end - start
        if (length < SHORTEST || start >= seconds - 2) return null
        if (opening && (length > LONGEST_OPENING || start >= seconds / 2)) return null
        if (!opening && (length > LONGEST_ENDING || start < seconds / 2)) return null
        return MarkerSegment(kind, start, end)
    }

    /** The ranges in the site's answer, each checked by [sane]. Unknown fields are passed over. */
    fun read(o: JsonObject, seconds: Double): List<MarkerSegment> = KINDS.flatMap { kind ->
        (o[kind] as? JsonArray).orEmpty().mapNotNull { e ->
            val r = e as? JsonObject ?: return@mapNotNull null
            sane(kind, r.ms("start_ms"), r.ms("end_ms"), seconds)
        }
    }.sortedBy { it.start }

    /**
     * Silo's marks with the crowd's in the gaps. Silo's always win: a kind Silo marked takes nothing from the crowd, and
     * a range of the crowd's that runs into one of Silo's is left out. In source order.
     */
    fun fill(own: List<MarkerSegment>, credits: TimeRange?, crowd: List<MarkerSegment>): List<MarkerSegment> {
        if (crowd.isEmpty()) return own
        val has = known(own, credits)
        val taken = own.map { it.start to it.end } + listOfNotNull(credits?.let { it.start to it.end })
        val more = crowd.filter { c -> c.kind !in has && c.end > c.start && taken.none { (s, e) -> c.start < e && s < c.end } }
        return if (more.isEmpty()) own else (own + more).sortedBy { it.start }
    }

    /** The kinds the crowd added to [own], for the playback log: "intro, credits". Empty when it added none. */
    fun added(own: List<MarkerSegment>, credits: TimeRange?, crowd: List<MarkerSegment>): String =
        fill(own, credits, crowd).filter { m -> own.none { it === m } }.map { it.kind }.distinct().joinToString(", ")

    /**
     * Invented marks for the demo library, which asks nobody: an opening after the first scene and the end credits,
     * where the demo's own file has none.
     */
    fun demo(watch: Item, seconds: Double): List<MarkerSegment> =
        if (seconds < 1200) emptyList() else listOfNotNull(sane("intro", 12_000, 78_000, seconds), sane("credits", ((seconds - 300) * 1000).toLong(), null, seconds))

    private fun JsonObject.ms(key: String): Long? = (get(key) as? JsonPrimitive)?.takeIf { it !is JsonNull }?.let { it.longOrNull ?: it.doubleOrNull?.toLong() }
}

/**
 * Skip marks from TheIntroDB, a free list kept by its users. It needs no key. One question a film or an episode, kept
 * for a month; "nothing known" is kept for a day. The site asks apps to say who they are: [agent] names this one and its version.
 */
class IntroDb(private val transport: SiloTransport, private val shelf: ScoreShelf = ScoreShelf.Memory(), private val agent: String = "silo-client", private val nowMs: () -> Long = { kotlin.time.Clock.System.now().toEpochMilliseconds() }) {
    private class Kept(val at: Long, val marks: List<MarkerSegment>)

    private val lock = Mutex()
    private var book: LinkedHashMap<String, Kept>? = null
    /** No question before this moment: the site asked for a pause. */
    private var quietUntil = 0L

    /** The marks for [ask]: from the shelf, else from the site. Empty when it knows none, or gave no answer. */
    suspend fun marks(ask: CrowdAsk): List<MarkerSegment> {
        val at = ask.key
        lock.withLock { fresh(at) }?.let { return it.marks }
        if (nowMs() < quietUntil) return emptyList()
        val a = get("$BASE/media?${ask.query}") ?: return emptyList()
        if (a.code == 429) { quietUntil = nowMs() + (a.wait ?: PAUSE_S).coerceIn(1, DAY_S) * 1000; return emptyList() }
        // A title or an episode the site has nothing on answers 404. That is an answer, and it is kept for a day.
        val marks = when {
            a.code == 404 -> emptyList()
            a.code in 200..299 && a.body != null -> CrowdRules.read(a.body, ask.seconds)
            else -> return emptyList()
        }
        keep(at, Kept(nowMs(), marks))
        return marks
    }

    private class Answer(val code: Int, val body: JsonObject?, val wait: Long?)
    private suspend fun get(url: String): Answer? = try {
        withContext(Dispatchers.IO) {
            transport.send(SiloRequest("GET", url, listOf("Accept" to "application/json", "User-Agent" to agent))).use { r ->
                Answer(r.code, runCatching { SiloJson.parseToJsonElement(r.string()) as? JsonObject }.getOrNull(), r.header("Retry-After")?.trim()?.toLongOrNull())
            }
        }
    } catch (e: CancellationException) { throw e } catch (e: Exception) { null }

    private suspend fun open(): LinkedHashMap<String, Kept> = book ?: withContext(Dispatchers.IO) {
        LinkedHashMap<String, Kept>().also { m ->
            var lines = 0
            shelf.read()?.lineSequence()?.forEach { line ->
                val parts = line.split('|')
                val at = parts.getOrNull(1)?.toLongOrNull() ?: return@forEach
                lines++
                m.remove(parts[0])
                m[parts[0]] = Kept(at, parts.drop(2).mapNotNull { p ->
                    val f = p.split(':')
                    val start = f.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
                    val end = f.getOrNull(2)?.toLongOrNull()?.takeIf { it > start } ?: return@mapNotNull null
                    MarkerSegment(f[0].takeIf { it in CrowdRules.KINDS } ?: return@mapNotNull null, start / 1000.0, end / 1000.0)
                })
            }
            val now = nowMs()
            m.entries.filter { !it.value.good(now) }.map { it.key }.forEach(m::remove)
            while (m.size > MOST) m.remove(m.keys.first())
            if (lines > m.size + m.size / 4 + 20) shelf.write(if (m.isEmpty()) null else m.entries.joinToString("") { line(it.key, it.value) })
        }
    }.also { book = it }

    private fun Kept.good(now: Long) = now - at in 0 until if (marks.isEmpty()) DAY_S * 1000 else KEEP_MS
    private suspend fun fresh(at: String): Kept? = open()[at]?.takeIf { it.good(nowMs()) }
    private fun line(key: String, k: Kept) = (listOf(key, k.at.toString()) + k.marks.map { "${it.kind}:${(it.start * 1000).toLong()}:${(it.end * 1000).toLong()}" }).joinToString("|", postfix = "\n")

    private suspend fun keep(at: String, k: Kept) = lock.withLock {
        val m = open()
        m.remove(at); m[at] = k
        withContext(Dispatchers.IO) { shelf.append(line(at, k)) }
    }

    companion object {
        private const val BASE = "https://api.theintrodb.org/v4"
        /** Marks are kept for a month. */
        const val KEEP_MS = 30 * 86_400_000L
        private const val DAY_S = 86_400L
        private const val PAUSE_S = 60L
        /** Films and episodes kept at most: what one household watches in years. */
        private const val MOST = 3_000
    }
}

/**
 * The three outside helpers of a title, for one device: the film barcodes it has made, content warnings from
 * Does the Dog Die, and skip marks from TheIntroDB. [shelf] gives each its own small file.
 */
class TitleData(transport: SiloTransport, shelf: (String) -> ScoreShelf, agent: String, nowMs: () -> Long = { kotlin.time.Clock.System.now().toEpochMilliseconds() }, /** False where the player has no seek pictures to make a barcode from. */ val makesBarcodes: Boolean = true) {
    val barcodes = Barcodes(shelf("barcodes.txt"))
    var warnings = DogDie(transport, shelf("warnings.txt"), nowMs)
    var crowd = IntroDb(transport, shelf("crowd-marks.txt"), agent, nowMs)

    /** The crowd's marks for [watch], for the gaps in Silo's own. Empty when Silo left none, nobody may be asked, or nothing is known. The demo library asks nobody. */
    suspend fun crowdMarks(catalog: Catalog, watch: Item, own: List<MarkerSegment>, credits: TimeRange?, seconds: Double, demo: Boolean): List<MarkerSegment> {
        if (seconds <= 0 || !CrowdRules.needed(own, credits)) return emptyList()
        if (demo) return CrowdRules.demo(watch, seconds)
        val ask = CrowdRules.ask(catalog, watch, seconds) ?: return emptyList()
        return crowd.marks(ask)
    }

    /** [item]'s content warnings, for a viewer with a key. The demo library has invented ones and asks nobody. */
    suspend fun warningsOf(item: Item, key: String, demo: Boolean): TitleWarnings? =
        if (key.isBlank() || DogDie.keyOf(item) == null) null else if (demo) TitleWarnings.demo(item) else warnings.warnings(item, key)

    /** The barcode to show for [item]: the one this device made, or in the demo library an invented one for a film. */
    suspend fun barcodeOf(item: Item, demo: Boolean): Barcode? =
        barcodes.of(item.id) ?: if (demo && (item.type == "movie" || item.isEpisode)) Barcode.demo(item.id) else null
}
