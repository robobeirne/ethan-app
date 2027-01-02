package app.aurora.silo.title

import app.aurora.silo.Catalog
import app.aurora.silo.CatalogQuery
import app.aurora.silo.Item
import app.aurora.silo.ScoreShelf
import app.aurora.silo.SiloException
import app.aurora.silo.today
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

/** When a person was born and, if so, when they died, as Silo writes dates: 1962-07-03. Either may be missing. */
data class Life(val birth: String? = null, val death: String? = null)

/** The day a title stands for. [exact] is false when only the year is known, and an age from it may be a year out. */
data class Here(val day: LocalDate, val exact: Boolean = true)

/**
 * How old the cast were: "34 here, 61 now", and for someone who has died "34 here, died 2014 aged 62".
 * "Here" is the day the film came out, or the day the episode or season first aired.
 */
object CastAges {
    /** A calendar day from "1962-07-03" or "1962-07-03T00:00:00Z". Null for anything else: half a date is no date. */
    fun day(text: String?): LocalDate? = text?.trim()?.take(10)?.takeIf { it.length == 10 }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    /** Whole years lived from [birth] to [on]. Null when [on] is before the birth. */
    fun age(birth: LocalDate, on: LocalDate): Int? {
        if (on < birth) return null
        val had = on.month.ordinal > birth.month.ordinal || (on.month.ordinal == birth.month.ordinal && on.day >= birth.day)
        return on.year - birth.year - if (had) 0 else 1
    }

    /**
     * The day [item] stands for. A film: its release date. An episode: its air date. A series: the air date of
     * [episode], the one its page is on, else its first air date. With only a year known, the middle of that year, not exact.
     */
    fun here(item: Item, episode: Item? = null): Here? {
        val exact = day(episode?.airDate) ?: when {
            item.isEpisode -> day(item.airDate)
            item.isSeries -> day(item.firstAirDate)
            else -> day(item.releaseDate)
        }
        if (exact != null) return Here(exact)
        val year = (if (item.isSeries) item.firstAirDate?.take(4)?.toIntOrNull() else null) ?: item.year ?: item.releaseDate?.take(4)?.toIntOrNull() ?: return null
        return if (year in 1880..2200) Here(LocalDate(year, 7, 1), exact = false) else null
    }

    /**
     * The line under a name, or null when nothing true can be said: no birth date, or dates that cannot be.
     * Nobody is said to be older than [OLDEST] "now": such a person has died and the server does not know it, so
     * only the age "here" is given. Nobody is older "here" than they lived to be: a film out after a death gives the
     * age at the death. A film that came out more than [LONG_AFTER] years after a death shows old
     * pictures, and gives no age "here".
     */
    fun line(life: Life?, here: Here?, today: LocalDate = today()): String? {
        val born = day(life?.birth) ?: return null
        if (born > today) return null
        val died = day(life?.death)?.takeIf { it >= born && it <= today }
        val then = here?.takeIf { died == null || it.day.year - died.year <= LONG_AFTER }?.let { h -> age(born, if (died != null && h.day > died) died else h.day)?.takeIf { it <= OLDEST }?.let { a -> (if (h.exact) "" else "about ") + years(a) + " here" } }
        val now = if (died != null) age(born, died)?.let { "died ${died.year} aged $it" }
            else if (life?.death.isNullOrBlank()) age(born, today)?.takeIf { it <= OLDEST }?.let { "${years(it)} now" } else null
        return listOfNotNull(then, now).joinToString(", ").takeIf { it.isNotEmpty() }?.replaceFirstChar { it.uppercase() }
    }

    /** The same for a screen reader: "Aged 34 here, 61 now". */
    fun spoken(line: String): String = if (line.first().isDigit()) "Aged $line" else line

    private fun years(a: Int) = if (a == 0) "under 1" else a.toString()

    const val OLDEST = 110
    const val LONG_AFTER = 2
}

/**
 * Birth and death dates of people, one request a person, four at a time. Kept in memory and on the
 * device: thirty days for a person with a birth date, three for one without, since a server learns more.
 * [house] names the server and account, so one server's people are never another's.
 */
class PeopleBook(private val shelf: ScoreShelf = ScoreShelf.Memory(), private val nowMs: () -> Long = { kotlin.time.Clock.System.now().toEpochMilliseconds() }) {
    private class Kept(val at: Long, val life: Life)

    private val lock = Mutex()
    private var book: LinkedHashMap<String, Kept>? = null
    private val seen = LinkedHashMap<String, List<Item>>()

    /** What is known of these people without asking anyone. */
    suspend fun kept(house: String, ids: List<String>): Map<String, Life> = lock.withLock { ids.mapNotNull { id -> fresh("$house/$id")?.let { id to it.life } }.toMap() }

    /** The dates of [ids]: from the book, else from [catalog]. A person the server cannot give is left out, and asked for again next time. */
    suspend fun lives(catalog: Catalog, house: String, ids: List<String>): Map<String, Life> = coroutineScope {
        val wanted = ids.distinct().filter { it.isNotBlank() }
        val known = kept(house, wanted)
        val gate = Semaphore(AT_ONCE)
        val asked = wanted.filter { it !in known }.map { id ->
            async {
                gate.withPermit {
                    try { catalog.person(id).let { id to Life(it.birthDate?.takeIf(String::isNotBlank), it.deathDate?.takeIf(String::isNotBlank)) } }
                    catch (e: CancellationException) { throw e }
                    // A person the server does not know is remembered as unknown. Any other failure is asked again.
                    catch (e: SiloException) { if (e.status == 404) id to Life() else null }
                    catch (e: Exception) { null }
                }
            }
        }.awaitAll().filterNotNull()
        if (asked.isNotEmpty()) keep(asked.associate { (id, life) -> "$house/$id" to Kept(nowMs(), life) })
        known + asked
    }

    /**
     * The titles with [personId] which the profile has watched, newest first, at most [max], without [here] and its series.
     * A film counts when it is marked watched, a series once an episode of it is. Asked once while the app runs.
     */
    suspend fun seenIn(catalog: Catalog, house: String, personId: String, here: Item?, max: Int = 2): List<Item> {
        val key = "$house/$personId"
        val all = lock.withLock { seen[key] } ?: run {
            val got = try { catalog.query(CatalogQuery(personId = personId, sort = "release_date", limit = 60, skipTotal = true)).items }
                catch (e: CancellationException) { throw e } catch (e: Exception) { return emptyList() }
            lock.withLock { seen[key] = got; while (seen.size > 200) seen.remove(seen.keys.first()) }
            got
        }
        return SeenIn.pick(all, here, max)
    }

    /** Forgets what was watched: a film has just been finished. */
    suspend fun forgetSeen() = lock.withLock { seen.clear() }

    private suspend fun open(): LinkedHashMap<String, Kept> = book ?: withContext(Dispatchers.IO) {
        LinkedHashMap<String, Kept>().also { m ->
            var lines = 0
            shelf.read()?.lineSequence()?.forEach { line ->
                val p = line.split('|')
                val at = p.getOrNull(1)?.toLongOrNull() ?: return@forEach
                lines++
                m.remove(p[0])
                m[p[0]] = Kept(at, Life(p.getOrNull(2)?.takeIf { it.isNotEmpty() }, p.getOrNull(3)?.takeIf { it.isNotEmpty() }))
            }
            val now = nowMs()
            m.entries.filter { !it.value.good(now) }.map { it.key }.forEach(m::remove)
            while (m.size > MOST) m.remove(m.keys.first())
            if (lines > m.size + m.size / 4 + 50) shelf.write(if (m.isEmpty()) null else m.lines())
        }
    }.also { book = it }

    private fun Kept.good(now: Long) = now - at in 0 until if (life.birth == null) RETRY_MS else KEEP_MS
    private suspend fun fresh(key: String): Kept? = open()[key]?.takeIf { it.good(nowMs()) }
    private fun clean(s: String?) = s.orEmpty().filter { it != '|' && it != '\n' && it != '\r' }
    private fun Map<String, Kept>.lines() = entries.joinToString("") { (key, v) -> "${clean(key)}|${v.at}|${clean(v.life.birth)}|${clean(v.life.death)}\n" }

    private suspend fun keep(new: Map<String, Kept>) = lock.withLock {
        val m = open()
        new.forEach { (key, k) -> m.remove(key); m[key] = k }
        withContext(Dispatchers.IO) { shelf.append(new.lines()) }
    }

    companion object {
        const val AT_ONCE = 4
        const val KEEP_MS = 30 * 86_400_000L
        const val RETRY_MS = 3 * 86_400_000L
        private const val MOST = 4_000
    }
}

/** "You saw them in A Quiet Harbour and Lowtide": what of a person's work the profile has watched. */
object SeenIn {
    fun watched(i: Item): Boolean = i.played || (i.isSeries && (i.userState?.watchedCount ?: 0) > 0)

    /** The watched titles among [titles], in their order, without [here], its series and anything named twice. */
    fun pick(titles: List<Item>, here: Item?, max: Int = 2): List<Item> =
        titles.filter { watched(it) && it.id != here?.id && it.id != here?.seriesId && !it.isEpisode && it.title.isNotBlank() }.distinctBy { it.title.lowercase() }.take(max)

    /** One line, or null for nothing watched. With [name]: "You saw Mara Ellison in …", for a line that stands under several faces. */
    fun line(titles: List<String>, name: String? = null): String? {
        val t = titles.filter { it.isNotBlank() }
        if (t.isEmpty()) return null
        val who = name?.takeIf { it.isNotBlank() } ?: "them"
        return "You saw $who in " + if (t.size == 1) t[0] else t.dropLast(1).joinToString(", ") + " and " + t.last()
    }
}
