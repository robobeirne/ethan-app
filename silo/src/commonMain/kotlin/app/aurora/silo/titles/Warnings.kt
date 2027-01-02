package app.aurora.silo.titles

import app.aurora.silo.Item
import app.aurora.silo.KeyAnswer
import app.aurora.silo.ScoreShelf
import app.aurora.silo.SiloJson
import app.aurora.silo.SiloRequest
import app.aurora.silo.SiloTransport
import app.aurora.silo.foldAccents
import app.aurora.silo.urlEncode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Something a viewer may want to know of before a film starts. [label] is how Settings names it. [words] finds its
 * questions among the hundred or so Does the Dog Die asks: a question belongs here when its name holds every word
 * of one of the groups, each as it stands or with a common ending ("die" finds "dies" and not "diet").
 */
enum class Concern(val id: String, val label: String, private val words: String, val first: Boolean = false) {
    AnimalDeath("animal-death", "An animal dies", "dog die|cat die|animal die|horse die|pet die|dragon die", first = true),
    AnimalHarm("animal-harm", "Animals are hurt", "animal abus|animals abus|animal hurt|animals hurt|animal cruel|animal harm|animals harm|dog fight|animal injur"),
    ChildDeath("child-death", "A child dies", "kid die|child die|baby die|children die|kids die", first = true),
    ChildHarm("child-harm", "A child is hurt", "child abus|kid abus|child hurt|children abus|child harm"),
    ParentDeath("parent-death", "A parent dies", "parent die|mother die|father die|mom die|dad die"),
    SexualAssault("sexual-assault", "Sexual assault", "sexual assault|sexually assault|rape", first = true),
    DomesticViolence("domestic-violence", "Domestic violence", "domestic violence|domestic abus|partner abus"),
    SelfHarm("self-harm", "Self-harm", "self harm|selfharm", first = true),
    Suicide("suicide", "Suicide", "suicide"),
    FlashingLights("flashing-lights", "Flashing lights", "flashing|strobe", first = true),
    JumpScares("jump-scares", "Jump scares", "jump scare|jumpscare", first = true),
    ShakyCamera("shaky-camera", "Shaky camera", "shaky cam|shaky camera"),
    Needles("needles", "Needles", "needle|syringe", first = true),
    Gore("gore", "Blood and gore", "gore|blood"),
    Vomit("vomit", "Vomiting", "vomit|throw up|puke"),
    Torture("torture", "Torture", "tortur"),
    Drowning("drowning", "Drowning", "drown"),
    Spiders("spiders", "Spiders", "spider"),
    Snakes("snakes", "Snakes", "snake"),
    Clowns("clowns", "Clowns", "clown"),
    Miscarriage("miscarriage", "Miscarriage or stillbirth", "miscarriage|miscarry|miscarries|stillbirth|stillborn"),
    Cancer("cancer", "Cancer", "cancer"),
    Drugs("drugs", "Drug use", "drug|overdos|addict"),
    CarCrash("car-crash", "Car crashes", "car crash|car accident"),
    PlaneCrash("plane-crash", "Plane crashes", "plane crash");

    private val groups: List<List<String>> = words.split('|').map { it.split(' ') }

    /** Is the question called [topic] one of this concern's? */
    fun holds(topic: String): Boolean {
        val said = topic.lowercase().split(NOT_A_LETTER).filter { it.isNotEmpty() }
        return groups.any { g -> g.all { w -> said.any { it.startsWith(w) && it.substring(w.length) in ENDINGS } } }
    }

    companion object {
        private val NOT_A_LETTER = Regex("[^a-z0-9]+")
        private val ENDINGS = setOf("", "s", "es", "d", "ed", "e", "ing", "ly", "ion", "ive", "y", "ies", "ty")
        /** The ones ticked before a viewer has chosen. */
        val starters: Set<Concern> = entries.filter { it.first }.toSet()

        /** The concern a question belongs to, if any. The first in the list wins: "a dog dies" is an animal's death. */
        fun of(topic: String): Concern? = entries.firstOrNull { it.holds(topic) }

        /** The concerns in a saved choice, "needles,clowns". Null, never chosen: the [starters]. */
        fun chosen(saved: String?): Set<Concern> = if (saved == null) starters else saved.split(',').mapNotNull { id -> entries.firstOrNull { it.id == id.trim() } }.toSet()
        fun save(chosen: Set<Concern>): String = entries.filter { it in chosen }.joinToString(",") { it.id }
    }
}

/** One question about one title, with its votes: [yes] viewers say it happens, [no] say it does not. */
data class TopicVotes(val name: String, val yes: Int, val no: Int) {
    /** Most say it happens, and more than one has said so. */
    val happens: Boolean get() = yes > no && yes >= 2
    /** "a dog dies", "flashing lights": the name without the site's "there are". */
    val short: String get() = OPENINGS.firstOrNull { name.startsWith(it, ignoreCase = true) }?.let { name.substring(it.length) }?.trim()?.ifEmpty { null } ?: name
    /** "57 of 60 say yes". */
    val figures: String get() = if (yes + no == 0) "no votes" else "$yes of ${yes + no} say yes"

    private companion object { val OPENINGS = listOf("there are ", "there is ", "there's ", "there’s ") }
}

/** What Does the Dog Die holds about one title: the questions that belong to a [Concern], with their votes. */
class TitleWarnings(val topics: List<TopicVotes>) {
    /** The questions about what [chosen] names that have a vote, those that happen first, the surest of them leading. */
    fun about(chosen: Set<Concern>): List<TopicVotes> = topics.filter { t -> t.yes + t.no > 0 && Concern.of(t.name) in chosen }
        .sortedWith(compareByDescending<TopicVotes> { it.happens }.thenByDescending { if (it.happens) it.yes - it.no else it.no - it.yes })

    /** What the title page warns of, for a viewer who cares about [chosen]. */
    fun warned(chosen: Set<Concern>): List<TopicVotes> = about(chosen).filter { it.happens }

    companion object {
        /** The folded line: it says how many, and not what. */
        fun folded(count: Int): String = if (count == 0) "Warnings: none for your topics" else "Warnings: $count"
        /** The line once opened. */
        fun opened(warned: List<TopicVotes>): String = if (warned.isEmpty()) "Warnings: none for your topics" else "Warnings: " + warned.joinToString(", ") { it.short }
        /** The words the site asks for, as it asks for them, wherever its answers show. */
        const val CREDIT = "Powered by DoesTheDogDie.com"

        /**
         * Invented votes for a title of the demo library, the same each time: the demo asks nobody.
         * Two or three things happen in it, and a few do not.
         */
        fun demo(item: Item): TitleWarnings {
            var s = 7L
            for (ch in item.title) s = (s * 131 + ch.code) and 0x7FFFFFFFL
            fun next(n: Int): Int { s = (s * 1103515245L + 12345L) and 0x7FFFFFFFL; return ((s shr 8) % n).toInt() }
            val names = listOf("a dog dies", "a kid dies", "there are jump scares", "there are flashing lights or images", "needles/syringes are used", "someone is sexually assaulted", "someone self harms",
                "there's blood/gore", "someone vomits", "there are spiders", "a parent dies", "there are clowns")
            return TitleWarnings(names.map { n -> val sure = 12 + next(60); val yes = next(5) < 2; val few = next(4); TopicVotes(n, if (yes) sure else few, if (yes) few else sure) })
        }
    }
}

/**
 * Content warnings from Does the Dog Die, asked with the viewer's own key, as the site wants it of an app: no key ships
 * with the app. Two requests a title at most, kept for a week. The key travels in a header, never in an address, and
 * never reaches a log or a message.
 */
class DogDie(private val transport: SiloTransport, private val shelf: ScoreShelf = ScoreShelf.Memory(), private val nowMs: () -> Long = { kotlin.time.Clock.System.now().toEpochMilliseconds() }) {
    private class Kept(val at: Long, val found: Boolean, val topics: List<TopicVotes>)

    private val lock = Mutex()
    private var book: LinkedHashMap<String, Kept>? = null
    /** One title is asked for at a time: the free key allows thirty requests a minute. */
    private val asking = Mutex()
    private var quietUntil = 0L
    private var quietFor: String? = null
    private val lastTrouble = MutableStateFlow<KeyAnswer?>(null)
    /** Why the last title came back unanswered, or null when the site answered. */
    val trouble: StateFlow<KeyAnswer?> = lastTrouble

    /** Is [key] a key the site knows? Asks for its short list of kinds of title, the lightest question it has. */
    suspend fun check(key: String): KeyAnswer {
        val a = ask("$BASE/itemtypes", key.trim()) ?: return KeyAnswer.NoAnswer
        return when {
            a.code == 401 || a.code == 403 -> KeyAnswer.Refused
            a.code == 429 -> KeyAnswer.SpentToday
            a.code !in 200..299 || a.body == null -> KeyAnswer.NoAnswer
            else -> KeyAnswer.Good(null, a.perMonth, a.left)
        }
    }

    /** What is kept for [item], without a question to anyone. */
    suspend fun kept(item: Item): TitleWarnings? = keyOf(item)?.let { k -> lock.withLock { fresh(k) } }?.takeIf { it.found }?.let { TitleWarnings(it.topics) }

    /** [item]'s warnings: from the shelf, else from the site. Null when it knows no such title, or there is no key, no answer or nothing to ask by. */
    suspend fun warnings(item: Item, key: String): TitleWarnings? {
        val at = keyOf(item) ?: return null
        if (key.isBlank()) return null
        lock.withLock { fresh(at) }?.let { return if (it.found) TitleWarnings(it.topics) else null }
        return asking.withLock {
            lock.withLock { fresh(at) }?.let { return@withLock if (it.found) TitleWarnings(it.topics) else null }
            if (quietFor == key && nowMs() < quietUntil) return@withLock null
            val found = find(item, key.trim()) ?: return@withLock null
            val o = found.value
            if (o == null) { keep(at, Kept(nowMs(), false, emptyList())); return@withLock null }
            // The search may already hold the votes. Where it does not, the title is asked for by its number.
            val stats = votesIn(o) ?: run {
                val id = o.number("id")?.toLong() ?: return@withLock null
                val a = said(ask("$BASE/items/$id", key.trim()), key) ?: return@withLock null
                if (a.code == 404) emptyList() else votesIn(a.body as? JsonObject ?: return@withLock null).orEmpty()
            }
            val ours = stats.filter { Concern.of(it.name) != null }
            keep(at, Kept(nowMs(), true, ours))
            TitleWarnings(ours)
        }
    }

    /** Forgets every answer: the key was taken away. */
    suspend fun forget() = lock.withLock { book = LinkedHashMap(); quietUntil = 0; lastTrouble.value = null; withContext(Dispatchers.IO) { shelf.write(null) } }

    private class Found(val value: JsonObject?)

    /** The site's entry for [item]: by its IMDb number, else its TMDB number, else its name and year. Null: no answer. A [Found] of null: no such title. */
    private suspend fun find(item: Item, key: String): Found? {
        val imdb = imdbOf(item)
        val tmdb = item.tmdbId?.trim()?.toLongOrNull()?.takeIf { it > 0 }
        val by = when {
            imdb != null -> "imdb=$imdb"
            tmdb != null -> "tmdb=$tmdb"
            else -> "q=" + urlEncode(item.title.trim())
        }
        val a = said(ask("$BASE/items?$by", key), key) ?: return null
        if (a.code == 404) return Found(null)
        val body = a.body
        val list = when {
            body is JsonArray -> body
            body is JsonObject && body["items"] is JsonArray -> body["items"] as JsonArray
            body is JsonObject -> JsonArray(listOf(body))
            else -> return null
        }.mapNotNull { it as? JsonObject }
        return Found(pick(list, item))
    }

    /** Sets [trouble] by what the site said, and rests after a 429. Null for an answer that tells nothing of the title. */
    private fun said(a: Answer?, key: String): Answer? {
        lastTrouble.value = when {
            a == null -> KeyAnswer.NoAnswer
            a.code == 401 || a.code == 403 -> KeyAnswer.Refused
            a.code == 429 -> KeyAnswer.SpentToday
            a.code == 404 -> null
            a.code !in 200..299 || a.body == null -> KeyAnswer.NoAnswer
            else -> null
        }
        if (a?.code == 429) { quietFor = key; quietUntil = nowMs() + (a.wait ?: PAUSE_S).coerceIn(1, 31 * DAY_S) * 1000 }
        return a.takeIf { lastTrouble.value == null }
    }

    private class Answer(val code: Int, val body: JsonElement?, val wait: Long?, val perMonth: Int?, val left: Int?)
    private suspend fun ask(url: String, key: String): Answer? = try {
        withContext(Dispatchers.IO) {
            transport.send(SiloRequest("GET", url, listOf("Accept" to "application/json", "X-API-KEY" to key))).use { r ->
                Answer(r.code, runCatching { SiloJson.parseToJsonElement(r.string()) }.getOrNull(), r.header("Retry-After")?.trim()?.toLongOrNull(),
                    r.header("X-RateLimit-Limit-Month")?.trim()?.toIntOrNull(), r.header("X-RateLimit-Remaining-Month")?.trim()?.toIntOrNull())
            }
        }
    } catch (e: CancellationException) { throw e } catch (e: Exception) { null } // Nothing of the failure is said anywhere: a message could name the request, and the request carries the key.

    private suspend fun open(): LinkedHashMap<String, Kept> = book ?: withContext(Dispatchers.IO) {
        LinkedHashMap<String, Kept>().also { m ->
            var lines = 0
            shelf.read()?.lineSequence()?.forEach { line ->
                val parts = line.split('|')
                val at = parts.getOrNull(1)?.toLongOrNull() ?: return@forEach
                val found = parts.getOrNull(2) == "1"
                lines++
                m.remove(parts[0])
                m[parts[0]] = Kept(at, found, parts.drop(3).mapNotNull { p ->
                    val f = p.split('~')
                    TopicVotes(f.getOrNull(2)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null, f[0].toIntOrNull() ?: return@mapNotNull null, f[1].toIntOrNull() ?: return@mapNotNull null)
                })
            }
            val now = nowMs()
            m.entries.filter { !it.value.good(now) }.map { it.key }.forEach(m::remove)
            while (m.size > MOST) m.remove(m.keys.first())
            if (lines > m.size + m.size / 4 + 20) shelf.write(if (m.isEmpty()) null else m.entries.joinToString("") { line(it.key, it.value) })
        }
    }.also { book = it }

    /** A title the site does not know is asked for again after a day: a new film is soon added. */
    private fun Kept.good(now: Long) = now - at in 0 until if (found) KEEP_MS else DAY_S * 1000
    private suspend fun fresh(at: String): Kept? = open()[at]?.takeIf { it.good(nowMs()) }
    private fun line(key: String, k: Kept) = (listOf(key, k.at.toString(), if (k.found) "1" else "0") + k.topics.map { "${it.yes}~${it.no}~${it.name.replace(UNSAFE, " ")}" }).joinToString("|", postfix = "\n")

    private suspend fun keep(at: String, k: Kept) = lock.withLock {
        val m = open()
        m.remove(at); m[at] = k
        withContext(Dispatchers.IO) { shelf.append(line(at, k)) }
    }

    companion object {
        private const val BASE = "https://www.doesthedogdie.com/api/v3"
        /** Answers are kept for a week. */
        const val KEEP_MS = 7 * 86_400_000L
        private const val DAY_S = 86_400L
        private const val PAUSE_S = 120L
        private const val MOST = 1_500
        private val UNSAFE = Regex("[|~\\r\\n]")
        /** The site's numbers for its kinds of title. */
        private const val MOVIE = 15L
        private const val TV = 16L

        private fun imdbOf(item: Item): String? = item.imdbId?.trim()?.takeIf { i -> i.startsWith("tt") && i.length in 4..14 && i.drop(2).all { it.isDigit() } }

        /** Where [item]'s answer is kept. Null for an episode, and for a title with neither a number nor a name. */
        fun keyOf(item: Item): String? {
            val kind = when (item.type) { "movie" -> "movie"; "series" -> "tv"; else -> return null }
            imdbOf(item)?.let { return "imdb/$it" }
            item.tmdbId?.trim()?.toLongOrNull()?.takeIf { it > 0 }?.let { return "tmdb/$kind/$it" }
            val name = fold(item.title)
            return if (name.isEmpty()) null else "name/$kind/${item.year ?: 0}/$name"
        }

        private fun fold(s: String): String = foldAccents(s).lowercase().filter { it.isLetterOrDigit() }

        /**
         * The entry among [list] which is [item]: the same IMDb number, else the same TMDB number and kind, else the same
         * name, kind and year, a year either way. A book or a game with the film's name is never it.
         */
        fun pick(list: List<JsonObject>, item: Item): JsonObject? {
            val film = item.type == "movie"
            fun kind(o: JsonObject): Boolean {
                val id = o.number("itemTypeId")?.toLong() ?: (o["itemType"] as? JsonObject)?.number("id")?.toLong()
                val name = (o.text("itemTypeName") ?: (o["itemType"] as? JsonObject)?.text("name"))?.lowercase()
                return when {
                    id == MOVIE || name == "movie" -> film
                    id == TV || name?.startsWith("tv") == true -> !film
                    else -> id == null && name == null
                }
            }
            val imdb = imdbOf(item)
            val tmdb = item.tmdbId?.trim()?.toLongOrNull()?.takeIf { it > 0 }
            if (imdb != null) list.firstOrNull { it.text("imdbId") == imdb }?.let { return it }
            if (tmdb != null) list.firstOrNull { it.number("tmdbId")?.toLong() == tmdb && kind(it) }?.let { return it }
            // Asked for by a number and answered with other numbers: not this title.
            if (imdb != null || tmdb != null) return null
            val name = fold(item.title)
            val year = item.year
            return list.firstOrNull { o ->
                val y = o.number("releaseYear")?.toInt() ?: o.text("releaseYear")?.take(4)?.toIntOrNull()
                kind(o) && fold(o.text("name").orEmpty()) == name && name.isNotEmpty() && (year == null || y == null || kotlin.math.abs(y - year) <= 1)
            }
        }

        /** The votes in the site's answer for one title, or null when it carries none. Anything it leaves out counts as not said. */
        fun votesIn(o: JsonObject): List<TopicVotes>? = (o["topicItemStats"] as? JsonArray)?.mapNotNull { e ->
            val s = e as? JsonObject ?: return@mapNotNull null
            val name = s.text("topicName") ?: (s["topic"] as? JsonObject)?.text("name") ?: return@mapNotNull null
            TopicVotes(name.trim(), (s.number("yesSum") ?: 0.0).toInt().coerceAtLeast(0), (s.number("noSum") ?: 0.0).toInt().coerceAtLeast(0))
        }
    }
}

private fun JsonObject.text(key: String): String? = (get(key) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
private fun JsonObject.number(key: String): Double? = (get(key) as? JsonPrimitive)?.let { it.doubleOrNull ?: it.longOrNull?.toDouble() }
