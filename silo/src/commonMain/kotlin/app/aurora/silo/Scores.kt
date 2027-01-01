package app.aurora.silo

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlin.math.abs
import kotlin.math.floor

/**
 * A place outside scores come from. [id] is Silo's own name for it where Silo has one, [top] the top of
 * its own scale, [others] the names MDBList and Silo's plugins may give it instead.
 */
enum class ScoreSource(val id: String, val short: String, val long: String, val top: Double, val percent: Boolean = false, private val parts: Int = 10, val others: Set<String> = emptySet()) {
    Imdb("imdb", "IMDb", "IMDb", 10.0),
    RtCritics("rt_critic", "Critics", "Rotten Tomatoes critics", 100.0, percent = true, others = setOf("tomatoes", "rottentomatoes")),
    RtAudience("rt_audience", "Audience", "Rotten Tomatoes audience", 100.0, percent = true, others = setOf("popcorn", "tomatoesaudience", "audience")),
    Metacritic("metacritic", "Metacritic", "Metacritic", 100.0),
    MetacriticUser("metacritic_user", "Metacritic users", "Metacritic users", 10.0, others = setOf("metacriticuser")),
    Letterboxd("letterboxd", "Letterboxd", "Letterboxd", 5.0),
    RogerEbert("rogerebert", "Roger Ebert", "RogerEbert.com", 4.0, others = setOf("roger_ebert", "ebert")),
    Trakt("trakt", "Trakt", "Trakt", 100.0, percent = true),
    Tmdb("tmdb", "TMDB", "TMDB", 10.0),
    MyAnimeList("myanimelist", "MyAnimeList", "MyAnimeList", 10.0, parts = 100, others = setOf("mal")),
    AniList("anilist", "AniList", "AniList", 100.0, percent = true);

    /** Its name in a line with ten others, where "Critics" alone says too little. */
    val tag: String get() = when (this) { RtCritics -> "RT critics"; RtAudience -> "RT audience"; else -> short }

    /** [hundred] as this source writes it: "8.4", "93%", "3.5". */
    fun written(hundred: Double): String {
        val own = hundred * top / 100
        return if (percent) "${round(own, 1)}%".replace(".0%", "%") else if (top == 100.0) round(own, 1).removeSuffix(".0") else round(own, parts)
    }

    private fun round(v: Double, to: Int): String = (floor(v * to + 0.5 + 1e-9) / to).toString()

    /** A score as an [ExternalRating], or null for none: these sites give nothing a zero. */
    fun rating(hundred: Double): ExternalRating? = hundred.takeIf { it > 0 && it <= 100 }?.let { ExternalRating(id, long, it, written(it)) }

    companion object {
        /** The source called [name], by any of its names. */
        fun of(name: String): ScoreSource? = name.lowercase().let { n -> entries.firstOrNull { it.id == n || n in it.others } }

        /** The sources in a saved choice, "imdb,trakt". Null, never chosen: all of them. */
        fun chosen(saved: String?): Set<ScoreSource> = if (saved == null) entries.toSet() else saved.split(',').mapNotNull { of(it.trim()) }.toSet()
        fun save(chosen: Set<ScoreSource>): String = entries.filter { it in chosen }.joinToString(",") { it.id }
    }
}

/**
 * The scores a page shows, in the order people read them. [more] is what MDBList said: it goes first, and Silo's own
 * fill the gaps. Without it TMDB shows only when nothing else is known. The two sites that score Japanese animation alone
 * stand right behind IMDb where they have a score: a page with little room must not cut them.
 */
fun scoresOf(item: Item, more: List<ExternalRating> = emptyList(), chosen: Set<ScoreSource> = ScoreSource.entries.toSet()): List<Pair<ScoreSource, ExternalRating>> {
    val own = item.allRatings
    val known = ScoreSource.entries.mapNotNull { s -> (more.firstOrNull { it.source == s.id } ?: own.firstOrNull { ScoreSource.of(it.source) == s })?.let { s to it } }.filter { it.first in chosen }
        .sortedBy { (s, _) -> when (s) { ScoreSource.Imdb -> 0; ScoreSource.MyAnimeList, ScoreSource.AniList -> 1; else -> 2 } }
    return if (more.isEmpty() && known.size > 1) known.filter { it.first != ScoreSource.Tmdb } else known
}

/** A small place for the scores already read, so a title is asked for once a week. */
interface ScoreShelf {
    fun read(): String?
    fun write(text: String?)
    /** Adds [lines] at the end, so a whole library's scores are not written out again for each title. */
    fun append(lines: String) = write(read().orEmpty() + lines)
    /** Kept while the app runs. */
    class Memory : ScoreShelf { private var kept: String? = null; override fun read() = kept; override fun write(text: String?) { kept = text } }
}

/** What MDBList says of a key. */
sealed interface KeyAnswer {
    /** The key works. [perDay] requests a day, [left] of them still free today, where MDBList says so. */
    data class Good(val name: String?, val perDay: Int?, val left: Int?) : KeyAnswer
    data object Refused : KeyAnswer
    /** The key works and has no requests left today. */
    data object SpentToday : KeyAnswer
    data object NoAnswer : KeyAnswer
}

/**
 * Scores from MDBList, asked with the viewer's own key, as MDBList wants it of an app: no key ships with the app.
 * One request a title, or one for a hundred titles of a list, kept for at most seven days. The key never reaches a log or a message.
 * AniList's score for a Japanese series comes from AniList itself where MDBList holds none: that needs no key.
 */
class MdbList(private val transport: SiloTransport, private val shelf: ScoreShelf = ScoreShelf.Memory(), private val nowMs: () -> Long = { kotlin.time.Clock.System.now().toEpochMilliseconds() }) {
    private class Kept(val at: Long, val ratings: List<ExternalRating>)

    private val lock = Mutex()
    private var book: LinkedHashMap<String, Kept>? = null
    /** No question before this moment: the day's requests are used up, or MDBList asked for a pause. */
    private var quietUntil = 0L
    private var quietFor: String? = null
    /** One list is read at a time: two pages about the same titles must not both ask for them. */
    private val lists = Mutex()
    private val lastTrouble = MutableStateFlow<KeyAnswer?>(null)
    /** Why the last list came back with scores missing, or null when MDBList answered. */
    val trouble: StateFlow<KeyAnswer?> = lastTrouble

    /** Is [key] a key MDBList knows? */
    suspend fun check(key: String): KeyAnswer {
        val (code, body) = ask("GET", "$MDBLIST/user?apikey=${urlEncode(key.trim())}")?.let { it.code to it.body } ?: return KeyAnswer.NoAnswer
        if (code == 401 || code == 403) return KeyAnswer.Refused
        if (code == 429) return KeyAnswer.SpentToday
        val o = body as? JsonObject ?: return KeyAnswer.NoAnswer
        if (code !in 200..299) return KeyAnswer.NoAnswer
        val perDay = o.number("rate_limit") ?: o.number("api_requests")
        return KeyAnswer.Good(o.text("username") ?: o.text("name"), perDay?.toInt(), (o.number("rate_limit_remaining") ?: o.number("api_requests_count")?.let { used -> perDay?.minus(used) })?.toInt()?.coerceAtLeast(0))
    }

    /** What is kept for [item], without a question to anyone. */
    suspend fun kept(item: Item): List<ExternalRating> = keyOf(item)?.let { k -> lock.withLock { fresh(k)?.ratings } }.orEmpty()

    /** [item]'s scores: from the shelf, else from MDBList. Empty when there are none, no key, no id or no answer. */
    suspend fun scores(item: Item, key: String): List<ExternalRating> {
        val at = keyOf(item) ?: return emptyList()
        if (key.isBlank()) return emptyList()
        lock.withLock { fresh(at) }?.let { return it.ratings }
        if (quietFor == key && nowMs() < quietUntil) return emptyList()
        val answer = ask("GET", "$MDBLIST/$at/?apikey=${urlEncode(key.trim())}") ?: return emptyList()
        if (answer.code == 429) {
            rest(key, answer.wait)
            return emptyList()
        }
        // A title MDBList does not know is remembered too, so its page does not ask at each visit.
        val o = answer.body as? JsonObject
        if (answer.code != 404 && (answer.code !in 200..299 || o == null)) return emptyList()
        var found = o?.let(::ratingsIn).orEmpty()
        var whole = true
        val mal = (o?.get("ids") as? JsonObject)?.number("mal")?.toLong()
        if (mal != null && mal > 0 && found.none { it.source == ScoreSource.AniList.id }) {
            val said = anilist(mal)
            if (said == null) whole = false else said.rating?.let { found = found + it }
        }
        if (whole) keep(mapOf(at to Kept(nowMs(), found)))
        return found
    }

    /**
     * Reads the scores of all [items] not yet kept, a hundred titles a request. False when MDBList left some
     * unanswered: [trouble] then says why, and those titles have only the scores Silo gave.
     */
    suspend fun read(items: List<Item>, key: String): Boolean = lists.withLock {
        if (key.isBlank()) return@withLock false
        val wanted = lock.withLock { items.mapNotNull(::keyOf).distinct().filter { it.startsWith("tmdb/") && fresh(it) == null } }
        for ((kind, all) in wanted.groupBy { it.substringBeforeLast('/') }) for (some in all.chunked(AT_ONCE)) {
            if (quietFor == key && nowMs() < quietUntil) { lastTrouble.value = KeyAnswer.SpentToday; return@withLock false }
            val answer = ask("POST", "$MDBLIST/$kind/?apikey=${urlEncode(key.trim())}", some.joinToString(",", "{\"ids\":[", "]}") { it.substringAfterLast('/') })
            if (answer?.code == 429) rest(key, answer.wait)
            lastTrouble.value = when {
                answer == null -> KeyAnswer.NoAnswer
                answer.code == 429 -> KeyAnswer.SpentToday
                answer.code == 401 || answer.code == 403 -> KeyAnswer.Refused
                answer.code !in 200..299 || answer.body !is JsonArray -> KeyAnswer.NoAnswer
                else -> null
            }
            if (lastTrouble.value != null) return@withLock false
            val told = (answer!!.body as JsonArray).mapNotNull { it as? JsonObject }.mapNotNull { o -> numberOf(o)?.let { "$kind/$it" to o } }.toMap()
            // Titles in the answer and not one of them ours: its form is not the one known here. Nothing is learnt from it.
            if (told.isNotEmpty() && some.none { it in told }) { lastTrouble.value = KeyAnswer.NoAnswer; return@withLock false }
            val found = some.associateWith { told[it]?.let(::ratingsIn).orEmpty() }.toMutableMap()
            val now = nowMs()
            val again = HashSet<String>()
            val mal = some.filter { at -> found.getValue(at).none { it.source == ScoreSource.AniList.id } }
                .mapNotNull { at -> (told[at]?.get("ids") as? JsonObject)?.number("mal")?.toLong()?.takeIf { it > 0 }?.let { at to it } }
            for (group in mal.chunked(ANILIST_AT_ONCE)) {
                val said = anilist(group.map { it.second })
                // AniList kept silent: these titles are asked for again tomorrow, not in a week.
                if (said == null) again += group.map { it.first } else group.forEach { (at, id) -> said[id]?.let { found[at] = found.getValue(at) + it } }
            }
            keep(found.mapValues { (at, l) -> Kept(if (at in again) now - KEEP_MS + DAY_S * 1000 else now, l) })
        }
        lastTrouble.value = null
        true
    }

    /** [items], each with every score known of it: MDBList's first, then Silo's own. */
    suspend fun judged(items: List<Item>): List<Item> = lock.withLock {
        items.map { i ->
            val more = keyOf(i)?.let { fresh(it)?.ratings }.orEmpty()
            if (more.isEmpty()) i else i.copy(ratings = more + i.allRatings.filter { own -> more.none { ScoreSource.of(it.source) == ScoreSource.of(own.source) } })
        }
    }

    private fun rest(key: String, wait: Long?) {
        quietFor = key
        quietUntil = nowMs() + (wait ?: PAUSE_S).coerceIn(1, DAY_S) * 1000
    }

    /** Forgets every score: the key was taken away. */
    suspend fun forget() = lock.withLock { book = LinkedHashMap(); quietUntil = 0; lastTrouble.value = null; withContext(Dispatchers.IO) { shelf.write(null) } }

    private class Said(val rating: ExternalRating?)
    private suspend fun anilist(mal: Long): Said? {
        val a = ask("POST", ANILIST, """{"query":"query(${'$'}m:Int){Media(idMal:${'$'}m,type:ANIME){averageScore}}","variables":{"m":$mal}}""") ?: return null
        if (a.code == 404) return Said(null)
        if (a.code !in 200..299) return null
        val media = ((a.body as? JsonObject)?.get("data") as? JsonObject)?.get("Media") as? JsonObject
        return Said(media?.number("averageScore")?.let(ScoreSource.AniList::rating))
    }

    /** AniList's scores of several series at once, by their MyAnimeList number. Null when it gave no answer. */
    private suspend fun anilist(mal: List<Long>): Map<Long, ExternalRating>? {
        val a = ask("POST", ANILIST, """{"query":"query(${'$'}m:[Int]){Page(perPage:$ANILIST_AT_ONCE){media(idMal_in:${'$'}m,type:ANIME){idMal averageScore}}}","variables":{"m":[${mal.joinToString(",")}]}}""") ?: return null
        if (a.code !in 200..299) return null
        val media = (((a.body as? JsonObject)?.get("data") as? JsonObject)?.get("Page") as? JsonObject)?.get("media") as? JsonArray ?: return null
        return media.mapNotNull { it as? JsonObject }.mapNotNull { m -> m.number("idMal")?.toLong()?.let { id -> m.number("averageScore")?.let(ScoreSource.AniList::rating)?.let { id to it } } }.toMap()
    }

    private class Answer(val code: Int, val body: kotlinx.serialization.json.JsonElement?, val wait: Long?)
    private suspend fun ask(method: String, url: String, body: String? = null): Answer? = try {
        withContext(Dispatchers.IO) {
            transport.send(SiloRequest(method, url, listOf("Accept" to "application/json"), body?.encodeToByteArray(), body?.let { "application/json" })).use { r ->
                Answer(r.code, runCatching { SiloJson.parseToJsonElement(r.string()) }.getOrNull(), r.header("Retry-After")?.trim()?.toLongOrNull())
            }
        }
    } catch (e: CancellationException) { throw e } catch (e: Exception) { null } // The message may hold the address, and the address the key: it goes nowhere.

    /** Later lines win: a title read again stands in the file twice until the file is written anew. */
    private suspend fun open(): LinkedHashMap<String, Kept> = book ?: withContext(Dispatchers.IO) {
        LinkedHashMap<String, Kept>().also { m ->
            var lines = 0
            shelf.read()?.lineSequence()?.forEach { line ->
                val parts = line.split('|')
                val at = parts.getOrNull(1)?.toLongOrNull() ?: return@forEach
                lines++
                m.remove(parts[0])
                m[parts[0]] = Kept(at, parts.drop(2).mapNotNull { p -> ScoreSource.of(p.substringBefore('='))?.rating(p.substringAfter('=').substringBefore(':').toDoubleOrNull() ?: 0.0)?.copy(votes = p.substringAfter(':', "").toLongOrNull()) })
            }
            val now = nowMs()
            m.entries.filter { !it.value.good(now) }.map { it.key }.forEach(m::remove)
            while (m.size > MOST) m.remove(m.keys.first())
            if (lines > m.size + m.size / 4 + 50) shelf.write(if (m.isEmpty()) null else m.lines())
        }
    }.also { book = it }

    /** A title with no score yet is asked for again after a day: a new film gets its first ones soon. */
    private fun Kept.good(now: Long) = now - at in 0 until if (ratings.isEmpty()) DAY_S * 1000 else KEEP_MS
    private suspend fun fresh(at: String): Kept? = open()[at]?.takeIf { it.good(nowMs()) }

    private fun Map<String, Kept>.lines() = entries.joinToString("") { (key, v) -> (listOf(key, v.at.toString()) + v.ratings.map { "${it.source}=${it.score}" + (it.votes?.let { n -> ":$n" } ?: "") }).joinToString("|", postfix = "\n") }

    private suspend fun keep(new: Map<String, Kept>) = lock.withLock {
        val m = open()
        new.forEach { (at, k) -> m.remove(at); m[at] = k }
        withContext(Dispatchers.IO) { shelf.append(new.lines()) }
    }

    companion object {
        private const val MDBLIST = "https://api.mdblist.com"
        private const val ANILIST = "https://graphql.anilist.co"
        /** MDBList lets an app keep results for up to seven days. */
        const val KEEP_MS = 7 * 86_400_000L
        private const val DAY_S = 86_400L
        private const val PAUSE_S = 300L
        /** Titles kept at most: a large library, with room. */
        private const val MOST = 30_000
        /** MDBList takes 200 at once. Half of it answers sooner and is lighter to read on a small device. */
        private const val AT_ONCE = 100
        private const val ANILIST_AT_ONCE = 50

        /** "tmdb/movie/603", the address of [item] at MDBList. Null for an episode, and for a title without a number. */
        fun keyOf(item: Item): String? {
            val kind = when (item.type) { "movie" -> "movie"; "series" -> "show"; else -> return null }
            item.tmdbId?.trim()?.toLongOrNull()?.takeIf { it > 0 }?.let { return "tmdb/$kind/$it" }
            return item.imdbId?.trim()?.takeIf { i -> i.startsWith("tt") && i.length in 4..14 && i.drop(2).all { it.isDigit() } }?.let { "imdb/$kind/$it" }
        }

        /** The TMDB number in MDBList's answer for one title. */
        private fun numberOf(o: JsonObject): Long? = ((o["ids"] as? JsonObject)?.number("tmdb") ?: o.number("tmdb_id") ?: o.number("tmdbid"))?.toLong()

        /** The scores in MDBList's answer for one title. "score" is always out of 100; "value" is on the source's own scale. */
        fun ratingsIn(o: JsonObject): List<ExternalRating> = (o["ratings"] as? JsonArray).orEmpty().mapNotNull { e ->
            val r = e as? JsonObject ?: return@mapNotNull null
            val s = ScoreSource.of(r.text("source") ?: return@mapNotNull null) ?: return@mapNotNull null
            val value = r.number("value")?.takeIf { it > 0 }
            val score = r.number("score")?.takeIf { it > 0 && it <= 100 }
            // The source's own figure is the exact one. Where the two disagree it was on another scale, and "score" is right.
            val own = value?.let { it / s.top * 100 }?.takeIf { it <= 100 }
            val hundred = if (own != null && (score == null || abs(own - score) <= NEAR)) own else score ?: value?.let { if (it <= 10) it * 10 else it }
            hundred?.let(s::rating)?.copy(votes = r.number("votes")?.toLong()?.takeIf { it > 0 })
        }.distinctBy { it.source }

        private const val NEAR = 3.0
    }
}

private fun JsonObject.text(key: String): String? = (get(key) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
private fun JsonObject.number(key: String): Double? = (get(key) as? JsonPrimitive)?.let { it.doubleOrNull ?: it.longOrNull?.toDouble() }
