package app.aurora.silo.discover

import app.aurora.silo.SharedMap
import app.aurora.silo.nowMillis

import app.aurora.silo.BoxSet
import app.aurora.silo.BrowseQuery
import app.aurora.silo.Catalog
import app.aurora.silo.CatalogQuery
import app.aurora.silo.DiscoverRow
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.silo.ItemPage
import app.aurora.silo.QueryRule
import app.aurora.silo.RecommendationRow
import app.aurora.silo.RequestMedia
import app.aurora.silo.Shuffle
import app.aurora.silo.SiloException
import app.aurora.silo.WatchTonight
import app.aurora.silo.WatchTonightCards
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonPrimitive

/**
 * How old the child is, in three bands. [maxCert] is the highest minimum age a certificate
 * may ask for; [maxAdvised] is the same for an advised age, where the server holds one.
 */
enum class KidsLevel(val key: String, val label: String, val note: String, val maxCert: Int, val maxAdvised: Int) {
    Little("little", "Little ones", "U, G and TV-Y only. Nothing above a universal rating.", 6, 6),
    Kids("kids", "Kids", "Up to PG. No horror, thrillers, crime or war.", 9, 10),
    Older("older", "Older kids", "Up to 12 and PG-13. No horror.", 13, 13),
}

/**
 * What Kids mode lets through. A title passes when its certificate is at or under the band's
 * ceiling, its advised age (where known) is too, and it is not of a kind that unsettles:
 * horror never passes, and thrillers, crime and war wait for the oldest band. A title with no
 * certificate passes only when it is filed as Family or Kids.
 */
object Kids {
    fun level(key: String?): KidsLevel = KidsLevel.entries.firstOrNull { it.key == key } ?: KidsLevel.Kids

    private val never = setOf("horror")
    private val tense = setOf("thriller", "crime", "war", "war & politics")
    private val gentle = setOf("family", "kids", "children")

    private val ages: Map<String, Int> = buildMap {
        fun put(age: Int, vararg names: String) = names.forEach { put(it, age) }
        // Single letters that mean "all ages" in one country and "adults" in another ("A", "S") are left out: unknown is the safe reading.
        put(0, "G", "U", "UC", "TV-Y", "TV-G", "E", "ALL", "AL", "APTA", "TP", "L", "EXEMPT", "ATP", "ALLE")
        put(7, "TV-Y7", "TV-Y7-FV")
        put(8, "PG", "TV-PG")
        put(12, "12", "12A", "PG12", "PG-12", "UA")
        put(13, "PG-13")
        put(14, "TV-14", "14A")
        put(15, "15", "15A", "M", "MA15+", "MA 15+", "R15+")
        put(17, "R", "TV-MA", "NC-17")
        put(18, "18", "18A", "R18", "R18+", "X", "X18+", "18+", "RC")
    }

    /** The youngest age a certificate is for, in any country's system. Null for none, or one the table cannot read. */
    fun ageOf(rating: String?): Int? {
        var r = rating?.trim()?.uppercase().orEmpty()
        if (r.isEmpty() || r in setOf("NR", "UNRATED", "NOT RATED", "N/A", "NONE")) return null
        // "GB-12A", "US:PG-13", "de/16": the country a server may put in front.
        Regex("^[A-Z]{2}[-:/ ](.+)$").find(r)?.let { m -> if (m.groupValues[1] in ages || m.groupValues[1].any(Char::isDigit)) r = m.groupValues[1] }
        r = r.removePrefix("FSK").removePrefix("-").trim()
        ages[r]?.let { return it }
        // "6", "7+", "16", "Btl 9": a bare age.
        return Regex("(\\d{1,2})").find(r)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it <= 21 }
    }

    private fun kinds(item: Item) = item.genres.map { it.trim().lowercase() }

    /** Null when the card cannot say: an episode that carries no certificate of its own. */
    fun judge(item: Item, level: KidsLevel): Boolean? {
        val g = kinds(item)
        if (g.any { it in never }) return false
        if (level != KidsLevel.Older && g.any { it in tense }) return false
        item.advisoryAge?.let { if (it > level.maxAdvised) return false }
        val cert = ageOf(item.contentRating)
        if (cert != null) return cert <= level.maxCert
        if (item.advisoryAge != null) return true
        if (item.isEpisode || item.type == "season") return null
        return g.any { it in gentle }
    }

    fun suits(item: Item, level: KidsLevel): Boolean = judge(item, level) ?: false

    /** The server's certificates the band allows, as the server spells them. */
    fun allowed(level: KidsLevel, serverRatings: Collection<String>): List<String> =
        serverRatings.filter { r -> ageOf(r)?.let { it <= level.maxCert } == true }

    /** Rules every question to the server carries in Kids mode: never these kinds. */
    fun rules(level: KidsLevel): List<QueryRule> =
        (never + if (level != KidsLevel.Older) tense else emptySet()).map { g -> QueryRule("genre", "is_not", JsonPrimitive(g.split(' ').joinToString(" ") { w -> w.replaceFirstChar(Char::uppercase) })) }

    /** One "any of" group naming the allowed certificates, or null when the server names none. */
    fun ratingGroup(level: KidsLevel, serverRatings: Collection<String>): List<QueryRule>? =
        allowed(level, serverRatings).takeIf { it.isNotEmpty() }?.map { QueryRule("content_rating", "is", JsonPrimitive(it)) }

    private val HERO_STUDIOS = listOf("Marvel Studios", "Marvel Entertainment", "DC Studios", "DC Entertainment", "DC Comics", "DC Films")
    /** Few servers file a film under Sport, so its title speaks for it too. */
    private val SPORT = listOf("Soccer", "Football", "Goal!", "Beckham", "Karate Kid", "Space Jam", "Rookie", "Olympic")

    /** The rows of the Kids Home, each a question the server answers with suitable titles only. */
    data class Row(val id: String, val title: String, val query: CatalogQuery)

    /** What an eleven-year-old asks for, by name: heroes, anime, football. A small child's words for things ("Funny films") are not theirs. */
    fun homeRows(level: KidsLevel = KidsLevel.Kids): List<Row> {
        fun genre(g: String) = QueryRule("genre", "is", JsonPrimitive(g))
        fun q(type: String, sort: String, vararg rules: QueryRule) = CatalogQuery(type = type, rules = rules.toList(), sort = sort, desc = true, limit = 24, skipTotal = true)
        fun any(type: String, field: String, op: String, names: List<String>, more: List<QueryRule> = emptyList()) =
            q(type, "rating_imdb").copy(anyOf = listOf(names.map { QueryRule(field, op, JsonPrimitive(it)) } + more))
        val japan = QueryRule("original_language", "is", JsonPrimitive("ja"))
        if (level == KidsLevel.Older) return listOf(
            Row("new-films", "New films", q("movie", "added_at")),
            Row("heroes", "Superheroes", any("movie", "studio", "is", HERO_STUDIOS)),
            Row("anime-series", "Anime series", q("series", "rating_imdb", genre("Animation"), japan)),
            Row("anime", "Anime films", q("movie", "rating_imdb", genre("Animation"), japan)),
            Row("sport", "Football and sport", any("movie", "title", "contains", SPORT, listOf("Sport", "Sports").map(::genre))),
            Row("music", "Music and dance", q("movie", "rating_imdb", genre("Music"))),
            Row("scifi", "Science fiction", q("movie", "rating_imdb", genre("Science Fiction"))),
            Row("series", "New series", q("series", "added_at")),
            Row("adventure", "Action and adventure", q("movie", "rating_imdb", genre("Adventure"))),
            Row("fantasy", "Fantasy", q("movie", "rating_imdb", genre("Fantasy"))),
            Row("comedy", "Comedies", q("movie", "rating_imdb", genre("Comedy"))),
            Row("mystery", "Mysteries", q("movie", "rating_imdb", genre("Mystery"))),
            Row("animated", "Animated films", q("movie", "rating_imdb", genre("Animation"))),
        )
        return listOf(
            Row("new-films", "New films", q("movie", "added_at")),
            Row("cartoons", "Cartoons", q("movie", "rating_imdb", genre("Animation"))),
            Row("series", "Series", q("series", "added_at")),
            Row("adventure", "Adventures", q("movie", "rating_imdb", genre("Adventure"))),
            Row("funny", "Funny films", q("movie", "rating_imdb", genre("Comedy"))),
            Row("family", "Family favourites", q("movie", "rating_imdb", genre("Family"))),
            Row("cartoon-series", "Cartoon series", q("series", "rating_imdb", genre("Animation"))),
            Row("magic", "Magic and make-believe", q("movie", "rating_imdb", genre("Fantasy"))),
            Row("music", "Sing along", q("movie", "rating_imdb", genre("Music"))),
        )
    }
}

/**
 * A catalog seen through Kids mode. Every list of titles that leaves it has been through
 * [Kids.suits], whatever screen asked: Home, search, a person's work, a collection, a row of
 * suggestions. Questions the server can narrow itself carry the allowed certificates, so pages
 * come back full. An episode is judged by its series, looked up once and remembered.
 * Requests for titles the server does not hold are closed.
 */
class KidsCatalog(private val inner: Catalog, private val level: () -> KidsLevel) : Catalog by inner {
    private val series = SharedMap<String, Boolean>()
    @kotlin.concurrent.Volatile private var ratings: List<String>? = null

    @kotlin.concurrent.Volatile private var ratingsFailedAt = 0L
    private val ratingsGate = kotlinx.coroutines.sync.Mutex()

    /**
     * The certificates the server names, asked once. A page of rows asks many questions at the same
     * moment: they wait for one answer and all narrow by it. An answer that failed is not kept, or
     * one page of a list would ask by certificates and the next without.
     */
    private suspend fun serverRatings(): List<String> = ratings ?: ratingsGate.withLock {
        ratings ?: if (nowMillis() - ratingsFailedAt < RATINGS_RETRY_MS) emptyList() else
            runCatching { inner.facets(null).contentRatings }.onSuccess { ratings = it }.onFailure { ratingsFailedAt = nowMillis() }.getOrDefault(emptyList())
    }

    /** What each cursor's question was narrowed by, newest last. */
    private val minted = SharedMap<String, Pair<List<QueryRule>, List<List<QueryRule>>>>(MINTED)

    /** The check of every list, for a title that came another way: the player's next episode, a film begun before. */
    suspend fun allows(item: Item): Boolean = ok(item)

    private suspend fun ok(item: Item): Boolean {
        val lv = level()
        Kids.judge(item, lv)?.let { return it }
        // An episode or a season with no certificate of its own: its series decides.
        val sid = item.seriesId ?: return false
        series["${lv.key}|$sid"]?.let { return it }
        val verdict = runCatching { Kids.suits(inner.item(sid), lv) }.getOrDefault(false)
        series["${lv.key}|$sid"] = verdict
        return verdict
    }

    private suspend fun List<Item>.safe(): List<Item> = filter { ok(it) }
    private suspend fun ItemPage.safe(): ItemPage = copy(items = items.safe())

    /** A title saved from outside the server carries no certificate this list was checked by. */
    override suspend fun watchlistTitlesOn(): Boolean = false
    override suspend fun watchlistTitles(): List<app.aurora.silo.WatchlistTitle> = emptyList()

    /** What the grown-ups are watching is not for this screen. */
    override suspend fun activeStreams(): List<app.aurora.silo.ActiveStream> = emptyList()
    override suspend fun home(): List<HomeSection> = inner.home().map { it.copy(items = it.items.safe()) }.filter { it.items.isNotEmpty() }

    override suspend fun browse(query: BrowseQuery): ItemPage = inner.browse(query).safe()
    override suspend fun search(text: String): List<Item> = inner.search(text).safe()

    override suspend fun item(id: String): Item = inner.item(id).also { if (!ok(it)) throw SiloException(403, NOT_HERE) }
    /** What the player reads before it asks for a stream: a title that fails the check is refused here, whatever door led to it. */
    override suspend fun watch(id: String): Item = inner.watch(id).also { if (!ok(it)) throw SiloException(403, NOT_HERE) }
    override suspend fun moreLikeThis(id: String): List<Item> = inner.moreLikeThis(id).safe()

    /**
     * Silo signs a cursor over the whole question and refuses it (400) under any other. So the
     * next page of a list asks exactly what the page before it asked, whatever the level or the
     * server's certificates say by then. The last check below holds either way.
     */
    override suspend fun query(q: CatalogQuery): ItemPage {
        val lv = level()
        val earlier = q.cursor?.let { minted[it] }
        val narrowed = if (earlier != null) q.copy(rules = earlier.first, anyOf = earlier.second) else {
            val group = Kids.ratingGroup(lv, serverRatings())
            q.copy(rules = q.rules + Kids.rules(lv), anyOf = q.anyOf + listOfNotNull(group))
        }
        var answered = narrowed
        val page = try { inner.query(narrowed) } catch (e: SiloException) {
            // A server that turns the narrowed question down still answers the plain one. Only a first
            // page can change its question: a cursor belongs to the question that made it.
            if (q.cursor != null || e.status !in 400..499 || e.isAuth) throw e
            answered = q
            inner.query(q)
        }
        page.page?.nextCursor?.let { minted[it] = answered.rules to answered.anyOf }
        val kept = page.items.safe()
        // The server counted before the last check here; the count is right unless that check dropped a title.
        return page.copy(items = kept, total = page.total?.let { it - (page.items.size - kept.size) }?.coerceAtLeast(kept.size))
    }

    override suspend fun history(limit: Int): List<Item> = inner.history(limit).safe()
    override suspend fun collectionItems(id: String, limit: Int): List<Item> = inner.collectionItems(id, limit).safe()
    override suspend fun personalCollectionItems(id: String, cursor: String?, limit: Int): ItemPage = inner.personalCollectionItems(id, cursor, limit).safe()
    override suspend fun serverCollectionItems(id: String, cursor: String?, limit: Int): ItemPage = inner.serverCollectionItems(id, cursor, limit).safe()
    override suspend fun watchHistory(cursor: String?, limit: Int): ItemPage = inner.watchHistory(cursor, limit).safe()
    override suspend fun notInterestedTitles(cursor: String?, limit: Int): ItemPage = inner.notInterestedTitles(cursor, limit).safe()
    override suspend fun tasteSeedItems(limit: Int): List<Item> = inner.tasteSeedItems(limit).safe()
    override suspend fun tasteSeedPage(cursor: String?, limit: Int): ItemPage = inner.tasteSeedPage(cursor, limit).safe()

    override suspend fun forYouRows(limit: Int): List<RecommendationRow> = inner.forYouRows(limit).map { it.copy(items = it.items.safe()) }.filter { it.items.isNotEmpty() }
    override suspend fun recommendationSection(kind: String, key: String?, limit: Int): RecommendationRow? =
        inner.recommendationSection(kind, key, limit)?.let { it.copy(items = it.items.safe()) }?.takeIf { it.items.isNotEmpty() }
    override suspend fun watchTonight(limit: Int): WatchTonight = inner.watchTonight(limit).let { it.copy(items = it.items.safe()) }
    override suspend fun watchTonightCards(mode: String, exclude: List<String>, limit: Int): WatchTonightCards =
        inner.watchTonightCards(mode, exclude, limit).let { it.copy(items = it.items.safe()) }

    /** The names of the collections stay. The titles shown from them go through the check. */
    override suspend fun itemCollections(id: String): app.aurora.silo.ItemCollections = inner.itemCollections(id).let { it.copy(previewItems = it.previewItems.safe()) }

    // Silo picks a shuffle by itself and knows nothing of Kids mode. Each pick is checked here, and one that fails is passed over.
    override suspend fun startShuffle(kind: String, id: String): Shuffle = inner.startShuffle(kind, id).safe()
    override suspend fun shuffle(id: String): Shuffle = inner.shuffle(id).safe()
    override suspend fun advanceShuffle(id: String, from: String): Shuffle = inner.advanceShuffle(id, from).safe()
    override suspend fun skipShuffle(id: String, next: String): Shuffle = inner.skipShuffle(id, next).safe()

    /** Moves on until both the title that plays and the one after it pass. With no suitable one after it, the shuffle ends with the first. */
    private suspend fun Shuffle.safe(): Shuffle {
        var s = this
        var turns = 0
        while (!ok(s.current)) {
            if (++turns > PICKS) throw SiloException(409, "Nothing here can play.")
            s = inner.advanceShuffle(s.id, s.current.id)
        }
        val current = s.current
        turns = 0
        while (s.next.id != current.id && !ok(s.next)) {
            val before = s.next.id
            if (++turns <= PICKS) s = inner.skipShuffle(s.id, before)
            if (turns > PICKS || s.next.id == before) return s.copy(current = current, next = current)
        }
        return s
    }

    override suspend fun boxSet(id: String): BoxSet? = inner.boxSet(id)?.let { it.copy(items = it.items.safe()) }?.takeIf { it.items.isNotEmpty() }
    override suspend fun boxSetById(id: String, libraryId: String?): BoxSet? = inner.boxSetById(id, libraryId)?.let { it.copy(items = it.items.safe()) }?.takeIf { it.items.isNotEmpty() }
    override suspend fun searchBoxSets(q: String, limit: Int): List<BoxSet> = inner.searchBoxSets(q, limit).map { it.copy(items = it.items.safe()) }.filter { it.items.isNotEmpty() }

    // Titles the server does not hold come from TMDB with no certificate to check: closed in Kids mode.
    override suspend fun requestStatus(): app.aurora.silo.FeatureState = app.aurora.silo.FeatureState()
    override suspend fun searchRequests(text: String): List<RequestMedia> = emptyList()
    override suspend fun requestDiscover(): List<DiscoverRow> = emptyList()

    companion object {
        /** What a title refused by the check answers with, beside 403. */
        const val NOT_HERE = "This title is not in Kids mode."
        /** A failed ask for the server's certificates is not repeated for this long. */
        private const val RATINGS_RETRY_MS = 30_000L
        /** Cursors whose question is remembered: more than the lists one screen pages at once. */
        private const val MINTED = 64
        /** Picks of a shuffle passed over in a row before it counts as empty. */
        private const val PICKS = 40
    }
}
