package app.aurora.silo.lounge

import app.aurora.silo.Catalog
import app.aurora.silo.CatalogQuery
import app.aurora.silo.Item
import app.aurora.silo.SiloJson
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.Serializable

/** An actor as the link finder knows them: Silo's id, the name and a picture. */
@Serializable
data class Star(val id: String, val name: String, val photo: String? = null)

/** A title in a chain: enough to draw its card and open its page. */
@Serializable
data class Billed(val id: String, val title: String, val year: Int? = null, val poster: String? = null, val series: Boolean = false)

/** One step of a chain: [from] was in [title] with [to]. */
data class Link(val from: Star, val title: Billed, val to: Star)

/**
 * Who played in what, as far as this device has learnt it. It grows with every search and with
 * every title page opened, and is kept between launches, so a question Silo has answered once is
 * not asked again. Readers see one whole state; writers take turns.
 */
class CastIndex {
    @Serializable
    private data class State(
        /** Title id to the ids of its cast, in billing order. */
        val casts: Map<String, List<String>> = emptyMap(),
        /** Person id to the ids of the titles the server credits them in. */
        val credits: Map<String, List<String>> = emptyMap(),
        val people: Map<String, Star> = emptyMap(),
        val titles: Map<String, Billed> = emptyMap(),
        /** "person|title" for a credit that is not a part played: a film they directed. */
        val struck: Set<String> = emptySet(),
    ) {
        /** Person id to the titles whose cast the device has read and found them in. Not kept: it is made from [casts]. */
        val seen: Map<String, List<String>> by lazy {
            val out = HashMap<String, MutableList<String>>()
            casts.forEach { (t, cast) -> cast.forEach { p -> out.getOrPut(p) { ArrayList() } += t } }
            out
        }
    }

    @kotlin.concurrent.Volatile private var state = State()
    private val turn = Mutex()
    /** Goes up with every change, so the app knows when to save. */
    @kotlin.concurrent.Volatile var changes: Int = 0
        private set

    val titlesKnown: Int get() = state.casts.size
    val peopleKnown: Int get() = state.credits.size

    fun star(id: String): Star? = state.people[id]
    fun billed(id: String): Billed? = state.titles[id]

    /** The cast of a title, or null while nobody has asked. */
    fun cast(title: String): List<String>? = state.casts[title]

    /** The titles a person played in, or null while nobody has asked. Credits found to be no part are left out. */
    fun credits(person: String): List<String>? {
        val s = state
        return s.credits[person]?.filter { t -> "$person|$t" !in s.struck && (s.casts[t]?.contains(person) ?: true) }
    }

    /** The titles [person] is known to have played in, asked or not: the server's list and every cast read that names them. */
    fun playedIn(person: String): List<String> {
        val s = state
        return (credits(person).orEmpty() + s.seen[person].orEmpty()).distinct()
    }

    /** True when [a] and [b] are known to share a title. */
    fun together(a: String, b: String): Boolean = state.casts.values.any { a in it && b in it }

    /** Everybody in a cast the device knows, the most connected first: the faces to offer. */
    fun faces(limit: Int = 24): List<Star> {
        val s = state
        val seen = HashMap<String, Int>()
        s.casts.values.forEach { c -> c.forEach { p -> seen[p] = (seen[p] ?: 0) + 1 } }
        return seen.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).mapNotNull { s.people[it.key] }.take(limit)
    }

    private fun billedOf(i: Item) = Billed(i.id, i.title, i.year, i.posterUrl ?: i.seriesPosterUrl, i.isSeries)

    /** Takes in a title read with its cast, as a title page reads it. A title that names no cast teaches nothing. */
    suspend fun learn(title: Item) {
        if (title.isEpisode) return
        val cast = title.cast.filter { it.personId != null }.distinctBy { it.personId }.take(CAST)
        if (cast.isEmpty()) return
        turn.withLock {
            val s = state
            if (s.casts[title.id] == cast.map { it.personId!! }) return
            state = s.copy(
                casts = s.casts + (title.id to cast.map { it.personId!! }),
                people = s.people + cast.map { it.personId!! to Star(it.personId!!, it.name, it.photoUrl ?: s.people[it.personId!!]?.photo) },
                titles = s.titles + (title.id to billedOf(title)),
            )
            changes++
        }
    }

    /** Takes in the titles the server credits to [person]. Episodes stand for nothing here. */
    suspend fun learn(person: Star, credits: List<Item>) = turn.withLock {
        val s = state
        val kept = credits.filter { !it.isEpisode }.distinctBy { it.id }
        state = s.copy(
            credits = s.credits + (person.id to kept.map { it.id }),
            people = if (person.id in s.people) s.people else s.people + (person.id to person),
            titles = s.titles + kept.filter { it.id !in s.titles }.map { it.id to billedOf(it) },
        )
        changes++
    }

    /** A title nobody could read: it stands as one with no cast, so it is not asked for again in this search. */
    suspend fun blank(title: String) = turn.withLock { if (title !in state.casts) state = state.copy(casts = state.casts + (title to emptyList())) }
    suspend fun blankPerson(person: String) = turn.withLock { if (person !in state.credits) state = state.copy(credits = state.credits + (person to emptyList())) }

    /** [person] is credited in [title] and played no part in it. */
    suspend fun strike(person: String, title: String) = turn.withLock { state = state.copy(struck = state.struck + "$person|$title"); changes++ }

    /**
     * The index as one line of text for the device to keep: the newest [maxTitles] casts and
     * [maxPeople] lists of credits, and only the names those still speak of. Answers that held
     * nothing are left out, so they are asked for again another day.
     */
    fun encode(maxTitles: Int = MAX_TITLES, maxPeople: Int = MAX_PEOPLE): String {
        val s = state
        val casts = s.casts.entries.filter { it.value.isNotEmpty() }.takeLast(maxTitles).associate { it.key to it.value }
        val credits = s.credits.entries.filter { it.value.isNotEmpty() }.takeLast(maxPeople).associate { it.key to it.value.take(CREDITS) }
        val people = casts.values.flatten().toSet() + credits.keys
        val titles = casts.keys + credits.values.flatten()
        return SiloJson.encodeToString(State.serializer(), State(casts, credits, s.people.filterKeys { it in people }, s.titles.filterKeys { it in titles },
            s.struck.filter { it.substringBefore('|') in credits }.toSet()))
    }

    companion object {
        /** People kept of one cast: the top of the bill. */
        const val CAST = 20
        const val CREDITS = 120
        const val MAX_TITLES = 500
        const val MAX_PEOPLE = 300

        /** The index [text] holds. Text that cannot be read gives an empty one. */
        fun decode(text: String?): CastIndex = CastIndex().also { i ->
            if (!text.isNullOrBlank()) runCatching { SiloJson.decodeFromString(State.serializer(), text) }.getOrNull()?.let { i.state = it }
        }
    }
}

/** Where the link finder asks what the index does not hold. */
interface CastSource {
    /** The titles the server credits to a person. */
    suspend fun credits(person: String): List<Item>
    /** One title with its cast. */
    suspend fun title(id: String): Item
}

/** Silo as a [CastSource]: a person's titles through the list query, a title's cast on its detail. */
class CatalogCast(private val catalog: Catalog) : CastSource {
    override suspend fun credits(person: String): List<Item> =
        catalog.query(CatalogQuery(personId = person, sort = "release_date", desc = true, limit = CastIndex.CREDITS, skipTotal = true)).items.filter { it.type == "movie" || it.isSeries }
    override suspend fun title(id: String): Item = catalog.item(id)
}

/** How far a search has looked. [asked] counts questions to the server; the rest came from the index. */
data class Looked(val titles: Int, val people: Int, val asked: Int) {
    /** "Looked at 38 titles and 12 actors". */
    val words: String
        get() = "Looked at " + (if (titles == 1) "1 title" else "$titles titles") + when (people) { 0 -> ""; 1 -> " and 1 actor"; else -> " and $people actors" }
}

sealed interface Degrees {
    val looked: Looked

    /** The shortest chain found: one [Link] a step. [whole] is false when the search ran out of questions on the way, so a shorter chain may exist. */
    data class Found(val links: List<Link>, override val looked: Looked, val whole: Boolean = true) : Degrees {
        val steps: Int get() = links.size
    }

    /**
     * No chain. [exhausted]: every way within the steps allowed was looked at. Otherwise the search
     * stopped at its limit of questions, and what it read is kept for the next one.
     */
    data class None(val exhausted: Boolean, override val looked: Looked) : Degrees
}

/**
 * Six degrees on your shelf: the shortest chain of titles on this server between two actors.
 * "A was in X with B, who was in Y with C" is two steps.
 *
 * The search walks from both ends at once, a level at a time, always from the side with fewer
 * names to ask about. A person costs one question (their titles), a title one (its cast). Nothing
 * the index holds is asked again, at most [AT_ONCE] questions run together, and a search asks at
 * most [CAP].
 */
object SixDegrees {
    const val MAX_STEPS = 4
    const val CAP = 120
    const val AT_ONCE = 4

    /** What no chain within the steps says. */
    fun noneWords(steps: Int = MAX_STEPS): String = "No link found within $steps steps on this shelf"

    /** "Mara Ellison was in Ninefold with Tomas Vey, who was in Undercurrent with Rui Andrade." */
    fun sentence(links: List<Link>): String = if (links.isEmpty()) "" else
        links.first().from.name + links.mapIndexed { i, l -> (if (i == 0) " was in " else ", who was in ") + l.title.title + " with " + l.to.name }.joinToString("") + "."

    private class Side(start: String) {
        val dist = HashMap<String, Int>().apply { put(start, 0) }
        val parent = HashMap<String, String>()
        var frontier: List<String> = listOf(start)
        var depth = 0
    }

    private fun person(id: String) = "p:$id"
    private fun title(id: String) = "t:$id"
    private fun idOf(node: String) = node.substring(2)
    private fun isPerson(node: String) = node.startsWith("p:")

    private class Count(val cap: Int) { var asked = 0; var titles = HashSet<String>(); var people = HashSet<String>(); val left get() = cap - asked }

    /**
     * The shortest chain from [a] to [b] within [maxSteps] titles. [source] null looks in the index
     * alone and asks nothing. [onLooked] hears how far the search has come, on the caller's thread.
     */
    suspend fun search(a: Star, b: Star, index: CastIndex, source: CastSource?, maxSteps: Int = MAX_STEPS, cap: Int = CAP, onLooked: (Looked) -> Unit = {}): Degrees {
        val count = Count(if (source == null) 0 else cap)
        fun looked() = Looked(count.titles.size, count.people.size, count.asked)
        if (a.id == b.id) return Degrees.Found(emptyList(), looked())
        // A chain may lean on a credit that is no part played. Such a credit is struck and the walk made again: it costs nothing by then.
        repeat(24) {
            val (path, whole) = walk(a, b, index, source, maxSteps, count) { onLooked(looked()) }
            if (path == null) return Degrees.None(whole, looked())
            val links = ArrayList<Link>()
            var sound = true
            for (i in 0 until path.size - 2 step 2) {
                val from = idOf(path[i]); val t = idOf(path[i + 1]); val to = idOf(path[i + 2])
                if (index.cast(t) == null && source != null && count.left > 0) { count.asked++; fetchTitle(t, index, source) }
                val cast = index.cast(t)
                if (cast != null && from !in cast) { index.strike(from, t); sound = false }
                if (cast != null && to !in cast) { index.strike(to, t); sound = false }
                if (!sound) break
                links += Link(index.star(from) ?: (if (from == a.id) a else Star(from, from)), index.billed(t) ?: Billed(t, t), index.star(to) ?: (if (to == b.id) b else Star(to, to)))
            }
            if (sound) return Degrees.Found(links, looked(), whole)
        }
        return Degrees.None(false, looked())
    }

    /** The index alone, on the caller's thread: what the daily puzzle is drawn with. */
    fun known(a: Star, b: Star, index: CastIndex, maxSteps: Int = MAX_STEPS): List<Link>? {
        if (a.id == b.id) return null
        val path = step(Side(person(a.id)), Side(person(b.id)), index, maxSteps) ?: return null
        return (0 until path.size - 2 step 2).map { i ->
            val cast = index.cast(idOf(path[i + 1])) ?: return null
            if (idOf(path[i]) !in cast || idOf(path[i + 2]) !in cast) return null
            Link(index.star(idOf(path[i])) ?: return null, index.billed(idOf(path[i + 1])) ?: return null, index.star(idOf(path[i + 2])) ?: return null)
        }
    }

    /** True when the server has been asked about [node]: a person's titles, a title's cast. */
    private fun asked(node: String, index: CastIndex): Boolean = if (isPerson(node)) index.credits(idOf(node)) != null else index.cast(idOf(node)) != null

    /** Where [node] leads, as far as the index knows. A person nobody asked about still leads to the casts they were read in. */
    private fun neighbours(node: String, index: CastIndex): List<String> =
        if (isPerson(node)) index.playedIn(idOf(node)).map(::title) else index.cast(idOf(node)).orEmpty().map(::person)

    private suspend fun fetchTitle(id: String, index: CastIndex, source: CastSource) {
        val item = try { source.title(id) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null }
        if (item != null) index.learn(item)
        if (index.cast(id) == null) index.blank(id)
    }

    private suspend fun fetchPerson(id: String, index: CastIndex, source: CastSource) {
        val items = try { source.credits(id) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null }
        if (items != null) index.learn(index.star(id) ?: Star(id, id), items)
        if (index.credits(id) == null) index.blankPerson(id)
    }

    /** One walk from both ends. The path as nodes from [a] to [b], or null; and whether nothing had to be left unasked. */
    private suspend fun walk(a: Star, b: Star, index: CastIndex, source: CastSource?, maxSteps: Int, count: Count, tick: () -> Unit): Pair<List<String>?, Boolean> {
        val left = Side(person(a.id)); val right = Side(person(b.id))
        var whole = true
        while (true) {
            if (left.depth + right.depth >= 2 * maxSteps || left.frontier.isEmpty() || right.frontier.isEmpty()) return null to whole
            val side = nearer(left, right)
            val unknown = side.frontier.filter { !asked(it, index) }
            if (unknown.isNotEmpty()) {
                val ask = if (source == null) emptyList() else unknown.take(count.left)
                if (ask.size < unknown.size) whole = false
                if (source != null && ask.isNotEmpty()) coroutineScope {
                    val gate = Semaphore(AT_ONCE)
                    // In rounds of a few, so the page can say how far the search has come.
                    ask.chunked(AT_ONCE * 2).forEach { round ->
                        round.map { n -> async { gate.withPermit { if (isPerson(n)) fetchPerson(idOf(n), index, source) else fetchTitle(idOf(n), index, source) } } }.awaitAll()
                        count.asked += round.size
                        round.forEach { n -> if (isPerson(n)) count.people += idOf(n) else count.titles += idOf(n) }
                        tick()
                    }
                }
            }
            side.frontier.forEach { n -> if (asked(n, index)) { if (isPerson(n)) count.people += idOf(n) else count.titles += idOf(n) } }
            tick()
            expand(side, if (side === left) right else left, index)?.let { meet -> return path(left, right, meet) to whole }
        }
    }

    /** The side to move next: the one with fewer names to ask about; of two alike, the one that has gone less far. */
    private fun nearer(left: Side, right: Side): Side = when {
        left.frontier.size != right.frontier.size -> if (left.frontier.size < right.frontier.size) left else right
        else -> if (left.depth <= right.depth) left else right
    }

    /** The same walk over the index alone. */
    private fun step(left: Side, right: Side, index: CastIndex, maxSteps: Int): List<String>? {
        while (true) {
            if (left.depth + right.depth >= 2 * maxSteps || left.frontier.isEmpty() || right.frontier.isEmpty()) return null
            val side = nearer(left, right)
            expand(side, if (side === left) right else left, index)?.let { return path(left, right, it) }
        }
    }

    /** Moves [side] one level out. The node where it met [other] by the shortest way, or null. */
    private fun expand(side: Side, other: Side, index: CastIndex): String? {
        val next = ArrayList<String>()
        var meet: String? = null
        var best = Int.MAX_VALUE
        for (n in side.frontier) for (m in neighbours(n, index)) {
            if (m !in side.dist) { side.dist[m] = side.depth + 1; side.parent[m] = n; next += m }
            val there = other.dist[m] ?: continue
            val total = side.dist.getValue(m) + there
            if (total < best) { best = total; meet = m }
        }
        side.frontier = next; side.depth++
        return meet
    }

    private fun path(left: Side, right: Side, meet: String): List<String> {
        val head = generateSequence(meet) { left.parent[it] }.toList().asReversed()
        val tail = generateSequence(right.parent[meet]) { right.parent[it] }.toList()
        return head + tail
    }

    /** Today's pair: two actors and, where the index already holds it, the chain between them. */
    class Puzzle(val a: Star, val b: Star, val links: List<Link>?) {
        /** "Link Mara Ellison to Rui Andrade in 3". */
        val words: String get() = "Link ${a.name} to ${b.name}" + (links?.let { " in ${it.size}" } ?: "")
    }

    /**
     * The pair of [day], drawn from the faces the index knows: the same all day, another tomorrow.
     * A pair three steps apart is taken first, then two, then any two who share no title.
     * Null while the index knows fewer than four people.
     */
    fun daily(index: CastIndex, day: Long): Puzzle? {
        val faces = index.faces(60).sortedBy { it.id }
        if (faces.size < 4) return null
        val r = kotlin.random.Random(day * 31 + 7)
        var two: Puzzle? = null
        var apart: Puzzle? = null
        repeat(48) {
            val a = faces[r.nextInt(faces.size)]; val b = faces[r.nextInt(faces.size)]
            if (a.id == b.id) return@repeat
            val links = known(a, b, index)
            when {
                links != null && links.size == 3 -> return Puzzle(a, b, links)
                links != null && links.size == 2 && two == null -> two = Puzzle(a, b, links)
                links == null && apart == null && !index.together(a.id, b.id) -> apart = Puzzle(a, b, null)
            }
        }
        return two ?: apart
    }

    /**
     * Teaches the index the casts of up to [most] of [titles] it does not know yet, so a page that
     * opens on an empty index has faces to offer. Four questions at a time.
     */
    suspend fun warm(index: CastIndex, source: CastSource, titles: List<Item>, most: Int = 8) = coroutineScope {
        val gate = Semaphore(AT_ONCE)
        titles.filter { !it.isEpisode && index.cast(it.id) == null }.distinctBy { it.id }.take(most).map { t -> async { gate.withPermit { fetchTitle(t.id, index, source) } } }.awaitAll()
        Unit
    }
}
