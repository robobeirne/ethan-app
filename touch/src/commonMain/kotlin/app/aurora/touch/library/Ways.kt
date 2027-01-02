package app.aurora.touch.library

import app.aurora.silo.discover.Continue
import app.aurora.silo.Catalog
import app.aurora.silo.CatalogQuery
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.silo.discover.Actors
import app.aurora.silo.discover.Directors
import app.aurora.silo.discover.MOVIES
import app.aurora.silo.discover.NetworkShelf
import app.aurora.silo.discover.NetworkTile
import app.aurora.silo.discover.Networks
import app.aurora.silo.discover.SERIES
import app.aurora.silo.discover.SagaRoad
import app.aurora.silo.discover.Sagas
import app.aurora.silo.discover.Studios
import app.aurora.silo.discover.isForeign
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Where a tile leads when it is not a grid of titles. */
sealed interface Way {
    data object Networks : Way
    data object Studios : Way
    data object Sagas : Way
    data object Directors : Way
    data object Actors : Way
    data class Saga(val id: String) : Way
    data class Categories(val kind: String) : Way
}

/**
 * A way into a page that is not a title: a genre, a decade, or another page. [filter] is the
 * grid it opens, or [way] where it opens something else. [art] is the picture of its best title.
 */
class Door(val key: String, val name: String, val filter: BrowseFilter?, val tint: Long, val art: String? = null, val way: Way? = null) {
    fun wearing(picture: String?) = Door(key, name, filter, tint, picture, way)
}

/** The colour of a genre, the same wherever it has a door: its own, or for one not known here the next of the palette. */
internal fun genreTint(genre: String, i: Int): Long = LIBRARY_GENRES.firstOrNull { it.first.equals(genre, true) }?.second ?: DOOR_PALETTE[i % DOOR_PALETTE.size]

/** The genres and decades at the top of Films or Series. */
class LibraryDoors(val genres: List<Door> = emptyList(), val decades: List<Door> = emptyList())

val DOOR_PALETTE = listOf(0xFF2A7FBF, 0xFF2E9E5B, 0xFFE0A526, 0xFF7B52C7, 0xFFC8452F, 0xFF4C8C8A, 0xFFD6478A, 0xFF8C5A3C)

/** Genres a page leads with, in tile order, each with its colour, as on the TV. */
private val LIBRARY_GENRES = listOf(
    "Action" to 0xFFC8452F, "Action & Adventure" to 0xFFC8452F, "Adventure" to 0xFF2E9E5B, "Comedy" to 0xFFE0A526, "Drama" to 0xFF8C5A3C,
    "Thriller" to 0xFF3D5A80, "Crime" to 0xFF5A5F6B, "Science Fiction" to 0xFF2A7FBF, "Sci-Fi & Fantasy" to 0xFF7B52C7, "Fantasy" to 0xFF7B52C7,
    "Horror" to 0xFF7A1F2B, "Romance" to 0xFFC75B7A, "Mystery" to 0xFF46507A, "Animation" to 0xFFE8743B, "Family" to 0xFF3FA796,
    "Kids" to 0xFF3FA796, "Documentary" to 0xFF4C8C8A, "Music" to 0xFFD6478A, "History" to 0xFF7A6A4F, "War" to 0xFF5C6B4A,
    "War & Politics" to 0xFF5C6B4A, "Western" to 0xFFA6763A,
)

private val LIBRARY_SKIP = setOf("tv movie", "news", "talk", "soap", "erotic", "adult")
private const val LIBRARY_MAX_GENRES = 16
private const val DOOR_PROBE = 6
private const val DOOR_MIN = 3

fun libraryGenreDoors(type: String, genres: List<String>): List<Door> {
    val word = if (type == "movie") "Films" else "Series"
    val rank = LIBRARY_GENRES.mapIndexed { i, (n, _) -> n.lowercase() to i }.toMap()
    return genres.filter { it.isNotBlank() && it.lowercase() !in LIBRARY_SKIP }.distinctBy { it.lowercase() }
        .sortedWith(compareBy({ rank[it.lowercase()] ?: Int.MAX_VALUE }, { it.lowercase() })).take(LIBRARY_MAX_GENRES).mapIndexed { i, g ->
            val tint = genreTint(g, i)
            Door("genre:$g", g, BrowseFilter(type = type, genre = g, sort = "rating_imdb", title = "$g $word"), tint)
        }
}

/** Search's genre tiles, films and series together, in the same order and colours. */
fun searchGenreDoors(genres: List<String>): List<Door> =
    libraryGenreDoors("movie", genres).map { d -> Door("search:" + d.name, d.name, BrowseFilter(genre = d.name, sort = "rating_imdb", title = d.name), d.tint) }

fun libraryDecadeDoors(type: String): List<Door> {
    val word = if (type == "movie") "Films" else "Series"
    return (2020 downTo 1930 step 10).mapIndexed { i, d ->
        Door("decade:$d", "${d}s", BrowseFilter(type = type, decade = d, sort = "rating_imdb", title = "$word of the ${d}s"), DOOR_PALETTE[i % DOOR_PALETTE.size])
    }
}

/**
 * Asks the server which [doors] hold at least three titles, and gives each the picture of its
 * best title. No two doors wear one picture.
 */
suspend fun openDoors(catalog: Catalog, doors: List<Door>, foreignApart: Boolean, worn: MutableSet<String> = mutableSetOf()): List<Door> = coroutineScope {
    val gate = Semaphore(8)
    val asked = doors.filter { it.filter != null }.map { d ->
        async { gate.withPermit { d to runCatching { catalog.query(d.filter!!.toQuery(foreignApart).copy(limit = DOOR_PROBE, skipTotal = true)).items }.getOrNull().orEmpty() } }
    }.awaitAll()
    asked.mapNotNull { (d, items) ->
        if (items.size < DOOR_MIN) return@mapNotNull null
        val face = items.firstOrNull { it.id !in worn && (it.backdropUrl ?: it.seriesBackdropUrl ?: it.posterUrl) != null } ?: items.first()
        worn += face.id
        d.wearing(face.backdropUrl ?: face.seriesBackdropUrl ?: face.posterUrl ?: face.seriesPosterUrl)
    }
}

/** The genres and decades of one library that hold titles. A strip of one tile is no strip. */
suspend fun libraryDoors(catalog: Catalog, type: String, foreignApart: Boolean): LibraryDoors {
    val genres = runCatching { catalog.facets(type).genres }.getOrDefault(emptyList())
    val open = openDoors(catalog, libraryGenreDoors(type, genres) + libraryDecadeDoors(type), foreignApart)
    fun strip(kind: String) = open.filter { it.key.startsWith(kind) }.takeIf { it.size >= 2 }.orEmpty()
    return LibraryDoors(strip("genre:"), strip("decade:"))
}

/** The last strip on Films or Series: Categories, and on Films the actors and the Best Picture road. */
fun moreDoors(kind: String): List<Door> = buildList {
    add(Door("more:categories", "Categories", null, DOOR_PALETTE[3], way = Way.Categories(kind)))
    if (kind == MOVIES) {
        add(Door("more:actors", "Actors", null, DOOR_PALETTE[0], way = Way.Actors))
        add(Door("more:bestpicture", "Best Picture", null, DOOR_PALETTE[2], way = Way.Saga(app.aurora.silo.discover.Awards.BEST_PICTURE)))
        add(Door("more:laurels", "Oscar winners", null, DOOR_PALETTE[7], way = Way.Saga(app.aurora.silo.discover.Laurels.WINNERS)))
    }
}

/**
 * The newest rows straight from Silo, so they cover the whole server. Films: Just Added and
 * Newest Releases. Series: Just Aired, New Episodes and New Series. A row Silo fails to send is left out.
 */
suspend fun serverRows(catalog: Catalog, kind: String, foreignApart: Boolean = true): List<HomeSection> = coroutineScope {
    val type = typeOf(kind)
    val rows = if (kind == MOVIES) listOf("added_at" to "Just Added to Your Server", "release_date" to "Newest Releases")
        else listOf("last_air_date" to "Just Aired on TV", "latest_episode_added" to "New Episodes on Your Server", "added_at" to "New Series on Your Server")
    rows.map { (sort, title) ->
        async {
            runCatching { catalog.query(CatalogQuery(type = type, sort = sort, limit = 30, skipTotal = true).englishOnly(foreignApart)).items }.getOrNull()
                ?.takeIf { it.isNotEmpty() }?.let { HomeSection("srv-$sort-$kind", title, if (sort == "added_at") "recently_added" else "recently_released", items = it) }
        }
    }.awaitAll().filterNotNull()
}

/**
 * The Films or Series page as the TV builds it (0.47): Continue Watching, what reached the
 * server last, then the newest releases. Strips of tiles follow.
 */
fun libraryHomeRows(library: List<Item>, kind: String, fresh: List<HomeSection>, foreignApart: Boolean = true, book: Continue.Book? = null): List<HomeSection> {
    val every = library.filter { if (kind == MOVIES) it.type == "movie" else it.isSeries }.sortedByDescending { it.addedAt ?: "" }
    val rows = mutableListOf<HomeSection>()
    val cw = every.filter { it.progress != null && !it.played }.let { book?.sort(it) ?: Continue.recentFirst(it) }
    if (cw.isNotEmpty()) rows += HomeSection("cw-$kind", "Continue Watching", "continue_watching", items = cw.take(30))
    val films = kind == MOVIES
    val order = if (films) listOf("srv-added_at-$kind", "srv-release_date-$kind") else listOf("srv-added_at-$kind", "srv-latest_episode_added-$kind", "srv-last_air_date-$kind")
    val names = if (films) listOf("Recently Added", "Newest Releases") else listOf("Recently Added", "New Episodes", "Just Aired")
    order.forEachIndexed { i, id -> fresh.firstOrNull { it.id == id }?.let { r -> rows += r.copy(title = names[i], featured = i == 0 && cw.isEmpty()) } }
    if (fresh.isEmpty()) {
        val all = if (foreignApart) every.filter { !it.isForeign } else every
        if (all.isNotEmpty()) rows += HomeSection("new-$kind", "Recently Added", "recently_added", featured = cw.isEmpty(), items = all.take(30))
    }
    return rows
}

/** The grid a network or studio tile opens: every title it made on the whole server. */
fun NetworkTile.filter() = BrowseFilter(type = if (studio) "movie" else "series", title = name, preset = preset)

fun NetworkTile.holds(): String = if (studio) when (count) { null -> "Films"; 1 -> "1 film"; else -> "$count films" }
    else when (count) { null -> "Series"; 1 -> "1 series"; else -> "$count series" }

/** The makers with most titles here, for a strip. */
fun topTiles(tiles: List<NetworkTile>, n: Int = 18): List<NetworkTile> =
    tiles.sortedWith(compareBy({ -(it.count ?: 0) }, { it.shelf.ordinal }, { it.name })).take(n)

/** The rows a network or studio page shows, as (id, heading, sort). */
fun brandRows(films: Boolean): List<Triple<String, String, String>> =
    if (films) listOf(Triple("added", "Recently added", "added_at"), Triple("newest", "Newest releases", "release_date"), Triple("best", "Best rated", "rating_imdb"))
    else listOf(Triple("added", "Recently added", "added_at"), Triple("episodes", "New episodes", "latest_episode_added"), Triple("best", "Best rated", "rating_imdb"))

/** What the library pages read from the server, kept in [Books]. */
object Shelves {
    private fun key(catalog: Catalog, profile: String?) = "${catalog.hashCode()}|$profile"

    suspend fun discovery(catalog: Catalog, profile: String?, foreignApart: Boolean): Discovery =
        Books.get("discovery", key(catalog, profile) + "|$foreignApart") { Discovery.load(catalog, foreignApart) }

    /** Every channel and service the server holds series from. */
    suspend fun networks(catalog: Catalog, profile: String?): List<NetworkTile> = Books.get("networks", key(catalog, profile)) {
        val names = runCatching { catalog.facets("series").networks }.getOrDefault(emptyList())
        val counts = runCatching { catalog.facetValues("network", "series", 100) }.getOrDefault(emptyList()).associate { it.value to it.count }
        if (names.isEmpty() && counts.isEmpty()) {
            val held = runCatching { discovery(catalog, profile, true).titles(SERIES) }.getOrDefault(emptyList())
            Networks.group(emptyList(), held.flatMap { it.networks.distinct() }.groupingBy { it }.eachCount())
        } else Networks.group(names, counts)
    }

    /** The services and channels for the row on Home. */
    suspend fun providers(catalog: Catalog, profile: String?): List<app.aurora.silo.discover.Provider> =
        Books.get("providers", key(catalog, profile)) { app.aurora.silo.discover.Providers.read(catalog) }
    fun providersNow(catalog: Catalog, profile: String?): List<app.aurora.silo.discover.Provider>? = Books.now("providers", key(catalog, profile))

    /** Every studio the server holds films from, a studio of several company names counted as one. */
    suspend fun studios(catalog: Catalog, profile: String?): List<NetworkTile> = Books.get("studios", key(catalog, profile)) {
        val names = runCatching { catalog.facets("movie").studios }.getOrDefault(emptyList())
        val counts = runCatching { catalog.facetValues("studio", "movie", 100) }.getOrDefault(emptyList()).associate { it.value to it.count }
        val rough = if (names.isEmpty() && counts.isEmpty()) {
            val held = runCatching { discovery(catalog, profile, true).titles(MOVIES) }.getOrDefault(emptyList())
            Studios.group(emptyList(), held.flatMap { it.studios.distinct() }.groupingBy { it }.eachCount())
        } else Studios.group(names, counts)
        coroutineScope {
            val gate = Semaphore(4)
            val need = rough.filter { it.shelf != NetworkShelf.MoreStudios && (it.names.size > 1 || it.count == null) }.take(48).map { it.name }.toSet()
            rough.map { t ->
                async {
                    if (t.name !in need) t else gate.withPermit {
                        val n = runCatching { catalog.query(CatalogQuery(type = "movie", anyOf = listOf(Studios.anyOf(t.preset)!!), limit = 1)).total }.getOrNull()
                        if (n != null) t.copy(count = n) else t
                    }
                }
            }.awaitAll().filter { it.count != 0 }.sortedWith(compareBy<NetworkTile>({ it.shelf.ordinal }, { -(it.count ?: 0) }, { it.name.lowercase() }))
        }
    }

    suspend fun sagas(catalog: Catalog, profile: String?): List<SagaRoad> = Books.get("sagas", key(catalog, profile)) { Sagas.roads(catalog) }
    suspend fun directors(catalog: Catalog, profile: String?): List<SagaRoad> = Books.get("directors", key(catalog, profile)) { Directors.roads(catalog) }
    suspend fun actors(catalog: Catalog, profile: String?): List<SagaRoad> = Books.get("actors", key(catalog, profile)) { Actors.roads(catalog) }
}

/** What the strips under the rows of Films or Series hold. */
class LibraryWays(val sagas: List<SagaRoad> = emptyList(), val directors: List<SagaRoad> = emptyList(), val makers: List<NetworkTile> = emptyList())

suspend fun libraryWays(catalog: Catalog, profile: String?, kind: String): LibraryWays = coroutineScope {
    if (kind != MOVIES) return@coroutineScope LibraryWays(makers = runCatching { Shelves.networks(catalog, profile) }.getOrDefault(emptyList()))
    val sagas = async { runCatching { Shelves.sagas(catalog, profile) }.getOrDefault(emptyList()) }
    val directors = async { runCatching { Shelves.directors(catalog, profile) }.getOrDefault(emptyList()) }
    val studios = async { runCatching { Shelves.studios(catalog, profile) }.getOrDefault(emptyList()) }
    LibraryWays(sagas.await(), directors.await(), studios.await())
}

/** "12 of 30 watched · 4 missing": where a profile stands on a road. */
fun roadLine(r: SagaRoad): String = listOfNotNull(
    if (r.complete) "All ${r.owned} watched" else "${r.watched} of ${r.owned} watched",
    r.missing.takeIf { it > 0 }?.let { if (r.saga.person) "$it not here" else "$it missing" },
).joinToString(" · ")

/** What a road asks for next, in a few words. */
fun roadNext(r: SagaRoad): String {
    val n = r.next ?: return if (r.saga.person || r.saga.pick) "You have seen every one here" else "Road complete"
    return (if (r.saga.pick) "Not seen yet: " else if (r.started) "Next: " else "Starts with ") + n.title.title
}

/** "9 days to Avengers: Doomsday", while a finale is a year or less away, and six weeks after it opens. */
fun finaleLine(saga: app.aurora.silo.discover.Saga, today: kotlinx.datetime.LocalDate): String? {
    val f = saga.finale ?: return null
    val days = Sagas.daysUntil(f.date, today) ?: return null
    return when {
        days > 365 || days < -42 -> null
        days > 1 -> "$days days to ${f.title}"
        days == 1L -> "${f.title} opens tomorrow"
        days == 0L -> "${f.title} opens today"
        else -> "${f.title} is in cinemas now"
    }
}

/** The line under a poster in a tab's grid: what the tab is about. */
fun tabCaption(item: Item, id: String): String? = when (id) {
    app.aurora.silo.discover.LibraryTabs.CONTINUE -> if (item.isSeries) app.aurora.silo.discover.LibraryTabs.unwatchedCount(item)?.let { if (it == 1) "1 episode to go" else "$it episodes to go" }
        else if (item.isEpisode) listOfNotNull(item.episodeLabel, item.title.takeIf { it.isNotBlank() }).joinToString("  ")
        else if (item.resumeSeconds > 0 && item.totalSeconds > 0) "${(item.resumeSeconds * 100 / item.totalSeconds).toInt()}% watched" else null
    app.aurora.silo.discover.LibraryTabs.BEST -> listOfNotNull(item.ratingRtCritic?.takeIf { !item.isSeries }?.let { "$it%" }, item.ratingImdb?.let { "$it IMDb" }).joinToString("  ")
        .ifEmpty { item.ratingTmdb?.let { "${kotlin.math.round(it * 10) / 10.0} TMDB" } }
    app.aurora.silo.discover.LibraryTabs.UNWATCHED -> item.addedAt?.let { "Added " + shortDate(it) }
    else -> null
}
