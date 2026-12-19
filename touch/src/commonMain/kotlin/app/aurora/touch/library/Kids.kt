package app.aurora.touch.library

import app.aurora.silo.Catalog
import app.aurora.silo.CatalogQuery
import app.aurora.silo.DemoCatalog
import app.aurora.silo.Facets
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.silo.QueryRule
import app.aurora.silo.Rules
import app.aurora.silo.discover.Kids
import app.aurora.silo.discover.KidsLevel
import app.aurora.silo.discover.KidsPreset
import app.aurora.silo.discover.KidsShelf
import app.aurora.silo.discover.KidsTile
import app.aurora.silo.discover.SagaRoad
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Where the "See all" of a row goes when the row is the first page of a grid: the Kids rows.
 * Kept while the app runs, as the rows are.
 */
object RowFilters {
    private val filters = HashMap<String, BrowseFilter>()
    fun filter(id: String): BrowseFilter? = filters[id]
    fun put(id: String, filter: BrowseFilter) { filters[id] = filter }
}

/**
 * What the Kids section knows about the films or the series on one server, as the TV keeps
 * it. [base] is the question every Kids grid starts from. [genres], [ratings] and [languages]
 * are the server's own spellings. [tiles] are the makers with at least one title, [samples]
 * their best titles by maker name.
 */
class KidsMakers(
    val base: KidsPreset = KidsPreset(),
    val genres: List<String> = emptyList(),
    val ratings: List<String> = emptyList(),
    val tiles: List<KidsTile> = emptyList(),
    val samples: Map<String, List<Item>> = emptyMap(),
    val languages: List<String> = emptyList(),
) {
    /** True when the question already keeps to animation or leaves it out. */
    val isCut: Boolean get() = base.animated || base.liveAction
}

/** One half of the section whole, or only what is drawn, or only what is not. */
enum class KidsCut(val chip: String, val word: String) { All("", ""), Animated("Animated", "Animated "), Live("Live action", "Live-Action ") }

private const val SAMPLE = 14
private const val PROBES = 5
private const val HELD_WAIT_MS = 3_000L

/** A maker's best titles: the first of its grid, highest score first. */
fun kidsSample(type: String, preset: KidsPreset) = CatalogQuery(
    type = type, rules = preset.rules(type), anyOf = preset.anyOf(), sort = "rating_imdb", desc = true,
    limit = SAMPLE, skipTotal = true, kidsShelf = true,
)

/**
 * The makers behind the server's children's titles: Disney, Pixar, Nickelodeon and the rest.
 * Silo names every studio and channel it holds; each is asked for its best titles, and one with
 * none gets no tile. The demo keeps its family shelf apart, so its facets come from the shelf.
 */
suspend fun kidsMakers(catalog: Catalog, profile: String?, type: String): KidsMakers = Books.get("kids-makers", "${catalog.hashCode()}|$profile|$type") {
    val films = type == "movie"
    val demo = catalog as? DemoCatalog
    coroutineScope {
        val otherType = if (films) "series" else "movie"
        val own = async { runCatching { demo?.kidsFacets(type) ?: catalog.facets(type) }.getOrDefault(Facets()) }
        val other = async { runCatching { demo?.kidsFacets(otherType) ?: catalog.facets(otherType) }.getOrDefault(Facets()) }
        val held = async {
            if (demo != null) runCatching { catalog.query(CatalogQuery(type = type, limit = 500, skipTotal = true, kidsShelf = true)).items }.getOrDefault(emptyList())
            else withTimeoutOrNull(HELD_WAIT_MS) { runCatching { Shelves.discovery(catalog, profile, true).titles(if (films) app.aurora.silo.discover.MOVIES else app.aurora.silo.discover.SERIES) }.getOrNull() }.orEmpty()
        }
        val f = own.await()
        val o = other.await()
        val base = KidsPreset(KidsShelf.genres(f.genres + o.genres), KidsShelf.banned((if (films) o else f).networks))
        val gate = Semaphore(PROBES)
        val known = KidsShelf.tiles(f.studios, if (films) emptyList() else f.networks).map { t ->
            async { gate.withPermit { t to runCatching { catalog.query(kidsSample(type, base.of(t))).items.take(SAMPLE) }.getOrDefault(emptyList()) } }
        }.awaitAll().filter { it.second.isNotEmpty() }
        val library = held.await()
        val extra = KidsShelf.others(library).filter { e -> known.none { it.first.name == e.name } }
        val extraSamples = extra.associate { t ->
            t.name to library.filter { i -> KidsShelf.holds(i) && (i.studios.any { it.trim() in t.studios } || (!films && i.networks.any { it.trim() in t.networks })) }
                .sortedByDescending { it.ratingImdb ?: 0.0 }.take(SAMPLE)
        }
        KidsMakers(base, f.genres, f.contentRatings, known.map { it.first } + extra, known.associate { it.first.name to it.second } + extraSamples, f.originalLanguages)
    }
}

/** The makers of one half, cut to animation or to live action: each is asked again, and one with none loses its tile. */
suspend fun cutMakers(catalog: Catalog, type: String, all: KidsMakers, cut: KidsCut): KidsMakers = coroutineScope {
    if (cut == KidsCut.All) return@coroutineScope all
    val base = all.base.copy(animated = cut == KidsCut.Animated, liveAction = cut == KidsCut.Live)
    val gate = Semaphore(PROBES)
    val asked = all.tiles.map { t ->
        async { gate.withPermit { t to runCatching { catalog.query(kidsSample(type, base.of(t))).items }.getOrDefault(emptyList()) } }
    }.awaitAll().filter { it.second.isNotEmpty() }
    KidsMakers(base, all.genres, all.ratings, asked.map { it.first }, asked.associate { it.first.name to it.second }, all.languages)
}

/** Genres a children's shelf leads with, in tile order, each with its colour. */
private val KIDS_GENRES = listOf(
    "Animation" to 0xFFE8743B, "Adventure" to 0xFF2E9E5B, "Action & Adventure" to 0xFF2E9E5B, "Comedy" to 0xFFE0A526, "Fantasy" to 0xFF7B52C7,
    "Sci-Fi & Fantasy" to 0xFF7B52C7, "Science Fiction" to 0xFF2A7FBF, "Music" to 0xFFD6478A, "Musical" to 0xFFD6478A, "Action" to 0xFFC8452F,
    "Mystery" to 0xFF3D5A80, "Drama" to 0xFF8C5A3C, "Documentary" to 0xFF4C8C8A, "Romance" to 0xFFC75B7A, "Western" to 0xFFA6763A, "History" to 0xFF7A6A4F,
)

/** Filed on every title of the shelf, or no place on a children's page: no tile. */
private val KIDS_SKIP = setOf("family", "kids", "children", "horror", "crime", "war", "thriller", "news", "talk", "soap", "reality", "war & politics", "tv movie", "erotic", "adult")

private const val MAX_GENRES = 12
private const val MAX_LANGUAGES = 10
private const val MAX_LANGUAGES_ASKED = 30
private const val MAX_WORLDS = 14
private const val WORLDS_WAIT_MS = 2_500L
private val LANGUAGE_ORDER = listOf("ja", "fr", "es", "de", "it", "ga", "ko", "zh", "sv", "da", "no", "nl", "pt")

private fun wordOf(type: String) = if (type == "movie") "Films" else "Series"

fun kidsGenreDoors(type: String, makers: KidsMakers): List<Door> {
    val word = wordOf(type)
    val banned = makers.base.banned.map { it.lowercase() }.toSet()
    val names = makers.genres.filter { it.lowercase() !in KIDS_SKIP && it.lowercase() !in banned && !(makers.isCut && KidsShelf.isDrawn(it)) }.distinctBy { it.lowercase() }
    val rank = KIDS_GENRES.mapIndexed { i, (n, _) -> n.lowercase() to i }.toMap()
    return names.sortedWith(compareBy({ rank[it.lowercase()] ?: Int.MAX_VALUE }, { it.lowercase() })).take(MAX_GENRES).mapIndexed { i, g ->
        val tint = KIDS_GENRES.firstOrNull { it.first.equals(g, true) }?.second ?: DOOR_PALETTE[i % DOOR_PALETTE.size]
        Door("genre:$g", g, BrowseFilter(type = type, genre = g, sort = "rating_imdb", title = "Kids $g $word", preset = makers.base.encode()), tint)
    }
}

fun kidsDecadeDoors(type: String, makers: KidsMakers): List<Door> {
    val word = wordOf(type)
    return (2020 downTo 1950 step 10).mapIndexed { i, d ->
        Door("decade:$d", "${d}s", BrowseFilter(type = type, decade = d, sort = "rating_imdb", title = "Kids $word of the ${d}s", preset = makers.base.encode()), DOOR_PALETTE[i % DOOR_PALETTE.size])
    }
}

/** The server's own certificates in three bands. A band with no certificate gets no tile. */
fun kidsAgeDoors(type: String, makers: KidsMakers): List<Door> {
    val word = wordOf(type)
    val aged = makers.ratings.mapNotNull { r -> Kids.ageOf(r)?.let { r to it } }
    fun band(key: String, name: String, tint: Long, ages: IntRange): Door? {
        val certificates = aged.filter { it.second in ages }.map { it.first }.takeIf { it.isNotEmpty() } ?: return null
        return Door("age:$key", name, BrowseFilter(type = type, sort = "rating_imdb", title = "Kids $word: $name", preset = makers.base.copy(ratings = certificates).encode()), tint)
    }
    return listOfNotNull(
        band("little", "Little Ones", 0xFFE0A526, 0..KidsLevel.Little.maxCert),
        band("middle", "Ages 7 and Up", 0xFF2E9E5B, KidsLevel.Little.maxCert + 1..KidsLevel.Kids.maxCert),
        band("older", "Ages 12 and Up", 0xFF2A7FBF, KidsLevel.Kids.maxCert + 1..KidsLevel.Older.maxCert),
    )
}

fun kidsLanguageDoors(type: String, makers: KidsMakers): List<Door> {
    val word = wordOf(type)
    val codes = makers.languages.map { it.trim().lowercase() }.filter { it.isNotEmpty() && it != "en" }.distinct()
    fun name(c: String) = app.aurora.silo.languageName(c).ifBlank { c }
    return codes.sortedWith(compareBy({ LANGUAGE_ORDER.indexOf(it).takeIf { i -> i >= 0 } ?: Int.MAX_VALUE }, { name(it) })).take(MAX_LANGUAGES_ASKED).mapIndexed { i, code ->
        Door("language:$code", name(code), BrowseFilter(type = type, language = code, sort = "rating_imdb", title = "Kids $word in ${name(code)}", preset = makers.base.encode()), DOOR_PALETTE[(i + 3) % DOOR_PALETTE.size])
    }
}

/**
 * Sagas a child would know, as doors onto their roads: two titles on the Kids shelf, and the
 * shelf holds at least half of what the server has of the saga.
 */
fun kidsWorldDoors(roads: List<SagaRoad>, type: String): List<Door> {
    val films = type == "movie"
    return roads.mapNotNull { r ->
        if (r.saga.director || r.saga.person) return@mapNotNull null
        val owned = r.stops.mapNotNull { it.item }
        val shelf = owned.filter { KidsShelf.holds(it) }
        val mine = shelf.filter { it.isSeries != films }
        if (shelf.size < 2 || shelf.size * 2 < owned.size || mine.isEmpty()) return@mapNotNull null
        val face = mine.maxByOrNull { it.ratingImdb ?: 0.0 } ?: return@mapNotNull null
        Door("world:${r.saga.id}", r.saga.name, null, r.saga.accent, face.backdropUrl ?: face.seriesBackdropUrl ?: face.posterUrl, Way.Saga(r.saga.id))
    }.take(MAX_WORLDS)
}

/** A row asked of the server. [extra] rules narrow it in a way no grid can: such a row has no grid behind it. */
class KidsShelfRow(val id: String, val title: String, val filter: BrowseFilter, val extra: List<QueryRule> = emptyList(), val sectionType: String = "")

private fun spelled(genres: List<String>, vararg names: String): String? = names.firstNotNullOfOrNull { n -> genres.firstOrNull { it.equals(n, true) } }

/** The rows of one half, in page order. A row is left out when the server has no genre or certificate to ask it by. */
fun kidsShelfRows(type: String, makers: KidsMakers): List<KidsShelfRow> {
    val films = type == "movie"
    val word = wordOf(type)
    val base = makers.base
    val g = makers.genres
    fun row(id: String, title: String, sort: String, genre: String? = null, preset: KidsPreset = base, extra: List<QueryRule> = emptyList(), kind: String = "") =
        KidsShelfRow("kids-$type-$id" + if (makers.isCut) "-" + (if (base.animated) "anim" else "live") else "", title,
            BrowseFilter(type = type, genre = genre, sort = sort, title = "Kids: $title", preset = preset.encode()), extra, kind)
    val little = Kids.allowed(KidsLevel.Little, makers.ratings)
    return buildList {
        if (films) {
            add(row("added", "Just Added", "added_at", kind = "recently_added"))
            add(row("released", "Newest Releases", "release_date", kind = "recently_released"))
        } else {
            add(row("aired", "Just Aired on TV", "last_air_date", kind = "recently_released"))
            add(row("episodes", "New Episodes on Your Server", "latest_episode_added", kind = "recently_added"))
            add(row("added", "New Series on Your Server", "added_at", kind = "recently_added"))
        }
        if (!makers.isCut) {
            spelled(g, "Animation")?.let { add(row("animated", if (films) "Animated Favourites" else "Cartoon Favourites", "rating_imdb", it)) }
            add(row("live", "Live-Action Family $word", "rating_imdb", preset = base.copy(liveAction = true)))
        }
        if (little.isNotEmpty()) add(row("little", "For Little Ones", "rating_imdb", preset = base.copy(ratings = little)))
        spelled(g, "Adventure", "Action & Adventure")?.let { add(row("adventure", "Adventures", "rating_imdb", it)) }
        spelled(g, "Comedy")?.let { add(row("funny", "Funny $word", "rating_imdb", it)) }
        spelled(g, "Fantasy", "Sci-Fi & Fantasy")?.let { add(row("magic", "Magic and Make-Believe", "rating_imdb", it)) }
        if (films) spelled(g, "Music", "Musical")?.let { add(row("music", "Sing Along", "rating_imdb", it)) }
        add(row("classic", "Classics from Before 2000", "rating_imdb", extra = listOf(Rules.years(1900, 1999))))
    }
}

/** The grid behind one maker's tile: everything it made that the section holds, best first. */
fun makerFilter(type: String, makers: KidsMakers, tile: KidsTile) =
    BrowseFilter(type = type, sort = "rating_imdb", title = "${tile.name} ${if (makers.base.animated) "Animated " else if (makers.base.liveAction) "Live-Action " else ""}${wordOf(type)}", preset = makers.base.of(tile).encode())

/**
 * One half of the Kids section, films or series: its makers and rows, and the doors that hold
 * titles. [genres] and [decades] sit at the top; [worlds], [ages] and [languages] between the rows.
 */
class KidsPage(
    val makers: KidsMakers, val rows: List<HomeSection>, val genres: List<Door> = emptyList(), val decades: List<Door> = emptyList(),
    val worlds: List<Door> = emptyList(), val ages: List<Door> = emptyList(), val languages: List<Door> = emptyList(),
)

private const val ROW = 24
private const val MIN_ROW = 3
private const val MORE_AT = 10
private const val MAKER_ROW = 4
private const val MAKER_ROWS = 6

/**
 * Builds one half of the Kids section, as the TV does. Each row is the first page of a grid,
 * asked of the server. The biggest makers get a row each. Rows under three titles are left out.
 */
suspend fun kidsPage(catalog: Catalog, profile: String?, type: String, cut: KidsCut = KidsCut.All, foreignApart: Boolean = true): KidsPage = coroutineScope {
    val makers = cutMakers(catalog, type, kidsMakers(catalog, profile, type), cut)
    val gate = Semaphore(5)
    val doorsAsked = async { openDoors(catalog, kidsGenreDoors(type, makers) + kidsDecadeDoors(type, makers) + kidsAgeDoors(type, makers) + kidsLanguageDoors(type, makers), foreignApart) }
    val worldsAsked = async {
        runCatching { withTimeoutOrNull(WORLDS_WAIT_MS) { Shelves.sagas(catalog, profile) }?.let { kidsWorldDoors(it, type) } }.getOrNull().orEmpty()
    }
    val asked = kidsShelfRows(type, makers).map { r ->
        async {
            gate.withPermit {
                r to runCatching { catalog.query(r.filter.toQuery(foreignApart).let { it.copy(rules = it.rules + r.extra, limit = ROW, skipTotal = true) }).items.take(ROW) }
            }
        }
    }.awaitAll()
    if (makers.tiles.isEmpty() && asked.isNotEmpty() && asked.all { it.second.isFailure }) throw asked.first().second.exceptionOrNull()!!
    val open = doorsAsked.await()
    val rows = asked.mapNotNull { (r, got) ->
        val items = got.getOrNull().orEmpty()
        if (items.size < MIN_ROW) return@mapNotNull null
        val whole = r.extra.isEmpty()
        if (whole) RowFilters.put(r.id, r.filter)
        HomeSection(r.id, r.title, r.sectionType, items = items, hasMore = whole && items.size >= MORE_AT)
    }
    val makerRows = makers.tiles.mapNotNull { t ->
        val items = makers.samples[t.name].orEmpty()
        if (items.size < MAKER_ROW) return@mapNotNull null
        val id = "kids-$type-by-${t.name.lowercase().filter(Char::isLetterOrDigit)}" + if (cut == KidsCut.All) "" else "-${cut.name.lowercase()}"
        RowFilters.put(id, makerFilter(type, makers, t))
        HomeSection(id, t.name, items = items, hasMore = items.size >= MORE_AT)
    }.take(MAKER_ROWS)
    // Fresh rows lead. Then two makers, the page's own rows, and the other makers between them.
    val lead = rows.takeWhile { it.sectionType.isNotEmpty() }
    val rest = rows.drop(lead.size)
    val mixed = buildList {
        addAll(lead); addAll(rest.take(1)); addAll(makerRows.take(2)); addAll(rest.drop(1).take(2)); addAll(makerRows.drop(2).take(2)); addAll(rest.drop(3).take(3)); addAll(makerRows.drop(4)); addAll(rest.drop(6))
    }
    fun strip(kind: String, least: Int = 2) = open.filter { it.key.startsWith(kind) }.takeIf { it.size >= least }.orEmpty()
    KidsPage(makers, mixed, strip("genre:"), strip("decade:"), worldsAsked.await(), strip("age:"), strip("language:", 1).take(MAX_LANGUAGES))
}
