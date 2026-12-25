package app.aurora.tv.ui.screens

import app.aurora.tv.ui.components.CardRow
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.HomeSection
import app.aurora.silo.QueryRule
import app.aurora.silo.Rules
import app.aurora.silo.discover.Kids
import app.aurora.silo.discover.KidsLevel
import app.aurora.silo.discover.KidsTile
import app.aurora.tv.Graph
import app.aurora.tv.KidsMakers
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.EmptyNote
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.RowHeading
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.loaderDispatcher
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.nav.BrowseFilter
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Where the "See all" tile of a Kids section row goes: the filter the row is the first page of.
 * Kept while the app runs, as the rows are.
 */
object KidsRows {
    private val filters = java.util.concurrent.ConcurrentHashMap<String, BrowseFilter>()
    fun filter(id: String): BrowseFilter? = filters[id]
    fun put(id: String, filter: BrowseFilter) { filters[id] = filter }
}

/** One half of the section whole, or only what is drawn, or only what is not. */
enum class KidsCut(val chip: String, val word: String) { All("", ""), Animated("Animated", "Animated "), Live("Live action", "Live-Action ") }

/** True when the makers' question already keeps to animation or leaves it out. */
private val KidsMakers.isCut: Boolean get() = base.animated || base.liveAction

/**
 * The makers of one half, cut to animation or to live action: each is asked again for its
 * best titles of that kind, and one with none loses its tile.
 */
suspend fun cutMakers(catalog: app.aurora.silo.Catalog, type: String, all: KidsMakers, cut: KidsCut): KidsMakers = coroutineScope {
    if (cut == KidsCut.All) return@coroutineScope all
    val base = all.base.copy(animated = cut == KidsCut.Animated, liveAction = cut == KidsCut.Live)
    val gate = Semaphore(5)
    val asked = all.tiles.map { t ->
        async { gate.withPermit { t to runCatching { catalog.query(app.aurora.tv.KidsBook.sample(type, base.of(t))).items }.getOrDefault(emptyList()) } }
    }.awaitAll().filter { it.second.isNotEmpty() }
    KidsMakers(base, all.genres, all.ratings, asked.map { it.first }, asked.associate { it.first.name to it.second }, all.languages)
}

/** A way into the section that is not a maker: a genre, a decade, an age band, a language or a saga. */
typealias KidsDoor = Door

/**
 * One half of the Kids section, films or series: its makers and its rows, and the doors that
 * hold titles. [genres] and [decades] sit at the top. [worlds], [ages] and [languages] sit
 * between the rows.
 */
class KidsPage(
    val makers: KidsMakers, val rows: List<HomeSection>, val genres: List<KidsDoor> = emptyList(), val decades: List<KidsDoor> = emptyList(),
    val worlds: List<KidsDoor> = emptyList(), val ages: List<KidsDoor> = emptyList(), val languages: List<KidsDoor> = emptyList(),
)

/** Genres a children's shelf leads with, in tile order, each with its colour. A server's other genres follow by name. */
private val GENRE_ORDER = listOf(
    "Animation" to 0xFFE8743B, "Adventure" to 0xFF2E9E5B, "Action & Adventure" to 0xFF2E9E5B, "Comedy" to 0xFFE0A526, "Fantasy" to 0xFF7B52C7,
    "Sci-Fi & Fantasy" to 0xFF7B52C7, "Science Fiction" to 0xFF2A7FBF, "Music" to 0xFFD6478A, "Musical" to 0xFFD6478A, "Action" to 0xFFC8452F,
    "Mystery" to 0xFF3D5A80, "Drama" to 0xFF8C5A3C, "Documentary" to 0xFF4C8C8A, "Romance" to 0xFFC75B7A, "Western" to 0xFFA6763A, "History" to 0xFF7A6A4F,
)

/** Filed on every title of the shelf, or not for a children's page: no tile. */
private val GENRE_SKIP = setOf("family", "kids", "children", "horror", "crime", "war", "thriller", "news", "talk", "soap", "reality", "war & politics", "tv movie", "erotic", "adult")

/**
 * The genre tiles one half of the section may show, before the server is asked which hold
 * titles: the server's own genre names, children's favourites first, none a kids page has no place for.
 */
fun kidsGenreDoors(type: String, makers: KidsMakers): List<KidsDoor> {
    val word = if (type == "movie") "Films" else "Series"
    val banned = makers.base.banned.map { it.lowercase() }.toSet()
    // A page cut to animation, or to live action, has no use for an Animation tile.
    val names = makers.genres.filter { it.lowercase() !in GENRE_SKIP && it.lowercase() !in banned && !(makers.isCut && app.aurora.silo.discover.KidsShelf.isDrawn(it)) }.distinctBy { it.lowercase() }
    val rank = GENRE_ORDER.mapIndexed { i, (n, _) -> n.lowercase() to i }.toMap()
    return names.sortedWith(compareBy({ rank[it.lowercase()] ?: Int.MAX_VALUE }, { it.lowercase() })).take(MAX_GENRES).mapIndexed { i, g ->
        val tint = GENRE_ORDER.firstOrNull { it.first.equals(g, true) }?.second ?: DOOR_PALETTE[i % DOOR_PALETTE.size]
        KidsDoor("genre:$g", g, BrowseFilter(type = type, genre = g, sort = "rating_imdb", title = "Kids $g $word", preset = makers.base.encode()), tint)
    }
}

/** The decade tiles one half of the section may show, newest first. */
fun kidsDecadeDoors(type: String, makers: KidsMakers): List<KidsDoor> {
    val word = if (type == "movie") "Films" else "Series"
    return (2020 downTo 1950 step 10).mapIndexed { i, d ->
        KidsDoor("decade:$d", "${d}s", BrowseFilter(type = type, decade = d, sort = "rating_imdb", title = "Kids $word of the ${d}s", preset = makers.base.encode()), DOOR_PALETTE[i % DOOR_PALETTE.size])
    }
}

/**
 * The age tiles one half of the section may show: the server's own certificates in three
 * bands, each band apart from the others. A band the server names no certificate of gets no tile.
 */
fun kidsAgeDoors(type: String, makers: KidsMakers): List<KidsDoor> {
    val word = if (type == "movie") "Films" else "Series"
    val aged = makers.ratings.mapNotNull { r -> Kids.ageOf(r)?.let { r to it } }
    fun band(key: String, name: String, tint: Long, ages: IntRange): KidsDoor? {
        val certificates = aged.filter { it.second in ages }.map { it.first }.takeIf { it.isNotEmpty() } ?: return null
        return KidsDoor("age:$key", name, BrowseFilter(type = type, sort = "rating_imdb", title = "Kids $word: $name", preset = makers.base.copy(ratings = certificates).encode()), tint)
    }
    return listOfNotNull(
        band("little", "Little Ones", 0xFFE0A526, 0..KidsLevel.Little.maxCert),
        band("middle", "Ages 7+", 0xFF2E9E5B, KidsLevel.Little.maxCert + 1..KidsLevel.Kids.maxCert),
        band("older", "Ages 12+", 0xFF2A7FBF, KidsLevel.Kids.maxCert + 1..KidsLevel.Older.maxCert),
    )
}

/** Languages a family shelf most often holds beside English, in tile order. A server's other languages follow by name. */
private val LANGUAGE_ORDER = listOf("ja", "fr", "es", "de", "it", "ga", "ko", "zh", "sv", "da", "no", "nl", "pt")

/** The language tiles one half of the section may show: every language the server names but English. */
fun kidsLanguageDoors(type: String, makers: KidsMakers): List<KidsDoor> {
    val word = if (type == "movie") "Films" else "Series"
    val codes = makers.languages.map { it.trim().lowercase() }.filter { it.isNotEmpty() && it != "en" }.distinct()
    return codes.sortedWith(compareBy({ LANGUAGE_ORDER.indexOf(it).takeIf { i -> i >= 0 } ?: Int.MAX_VALUE }, { languageName(it) })).take(MAX_LANGUAGES_ASKED).mapIndexed { i, code ->
        val name = languageName(code)
        KidsDoor("language:$code", name, BrowseFilter(type = type, language = code, sort = "rating_imdb", title = "Kids $word in $name", preset = makers.base.encode()), DOOR_PALETTE[(i + 3) % DOOR_PALETTE.size])
    }
}

/**
 * Sagas a child would know, as doors onto their roads: a saga with two titles on the Kids
 * shelf, where the shelf holds at least half of what the server has of it. Read from the
 * roads the app already keeps. A first launch waits a short while for them, then goes without.
 */
suspend fun kidsWorldDoors(graph: Graph, type: String): List<KidsDoor> {
    val roads = graph.lounge.roadsNow() ?: withTimeoutOrNull(WORLDS_WAIT_MS) { runCatching { graph.lounge.roads() }.getOrNull() } ?: return emptyList()
    return kidsWorldDoors(roads, type)
}

fun kidsWorldDoors(roads: List<app.aurora.silo.discover.SagaRoad>, type: String): List<KidsDoor> {
    val films = type == "movie"
    return roads.mapNotNull { r ->
        // A film-maker's road is no world: the Directors page holds those.
        if (r.saga.director) return@mapNotNull null
        val owned = r.stops.mapNotNull { it.item }
        val shelf = owned.filter { app.aurora.silo.discover.KidsShelf.holds(it) }
        val mine = shelf.filter { it.isSeries != films }
        if (shelf.size < 2 || shelf.size * 2 < owned.size || mine.isEmpty()) return@mapNotNull null
        val face = mine.maxByOrNull { it.ratingImdb ?: 0.0 } ?: return@mapNotNull null
        KidsDoor("world:${r.saga.id}", r.saga.name, null, r.saga.accent, face.backdropUrl ?: face.seriesBackdropUrl ?: face.posterUrl, Route.Saga(r.saga.id))
    }.take(MAX_WORLDS)
}

/**
 * A row the page asks the server for. [filter] is the whole of what the row shows the start of.
 * [extra] rules narrow the row in a way no filter page can: such a row has no grid behind it.
 */
class KidsShelfRow(val id: String, val title: String, val filter: BrowseFilter, val extra: List<QueryRule> = emptyList(), val sectionType: String = "")

/** The server's spelling of the first of [names] it files titles under. */
private fun spelled(genres: List<String>, vararg names: String): String? = names.firstNotNullOfOrNull { n -> genres.firstOrNull { it.equals(n, true) } }

/**
 * The rows of one half of the section, in page order, before any is asked for. A row is left
 * out when the server has no genre or certificate to ask it by.
 */
fun kidsShelfRows(type: String, makers: KidsMakers): List<KidsShelfRow> {
    val films = type == "movie"
    val word = if (films) "Films" else "Series"
    val base = makers.base
    val g = makers.genres
    fun row(id: String, title: String, sort: String, genre: String? = null, preset: app.aurora.silo.discover.KidsPreset = base, extra: List<QueryRule> = emptyList(), kind: String = "") =
        KidsShelfRow("kids-$type-$id", title, BrowseFilter(type = type, genre = genre, sort = sort, title = "Kids: $title", preset = preset.encode()), extra, kind)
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
        // The page whole shows both kinds as a row each. A page cut to one kind is that row already.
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

/**
 * Builds one half of the Kids section. Each row is the first page of a grid, asked of the
 * server, so a library too big to hold in memory still fills every row. The biggest makers
 * get a row each from the titles their tile was found with. Rows under [MIN_ROW] titles are left out.
 */
suspend fun kidsPage(graph: Graph, type: String, foreignApart: Boolean, cut: KidsCut = KidsCut.All): KidsPage = coroutineScope {
    val catalog = graph.catalog
    val makers = cutMakers(catalog, type, graph.kidsBook.makers(type), cut)
    val gate = Semaphore(5)
    // Genres, decades, ages and languages: a tile for each that holds enough, wearing the picture of its best title.
    // Asked beside the rows, through a gate of their own, so the page waits for the slower of the two and not for both.
    val doorsAsked = async { openDoors(catalog, kidsGenreDoors(type, makers) + kidsDecadeDoors(type, makers) + kidsAgeDoors(type, makers) + kidsLanguageDoors(type, makers), foreignApart) }
    val worldsAsked = async { runCatching { kidsWorldDoors(graph, type) }.getOrDefault(emptyList()) }
    val asked = kidsShelfRows(type, makers).map { r ->
        async {
            gate.withPermit {
                r to runCatching { catalog.query(r.filter.toQuery(foreignApart).let { it.copy(rules = it.rules + r.extra, limit = ROW, skipTotal = true) }).items.take(ROW) }
            }
        }
    }.awaitAll()
    // A server that answered nothing at all is an error to show, not an empty section.
    if (makers.tiles.isEmpty() && asked.isNotEmpty() && asked.all { it.second.isFailure }) throw asked.first().second.exceptionOrNull()!!
    val open = doorsAsked.await()
    val rows = asked.mapNotNull { (r, got) ->
        val items = got.getOrNull().orEmpty()
        if (items.size < MIN_ROW) return@mapNotNull null
        val whole = r.extra.isEmpty()
        if (whole) KidsRows.put(r.id, r.filter)
        HomeSection(r.id, r.title, r.sectionType, items = items, hasMore = whole && items.size >= MORE_AT)
    }
    val word = if (type == "movie") "Films" else "Series"
    val makerRows = makers.tiles.mapNotNull { t ->
        val items = makers.samples[t.name].orEmpty()
        if (items.size < MAKER_ROW) return@mapNotNull null
        val id = "kids-$type-by-${t.name.lowercase().filter(Char::isLetterOrDigit)}" + if (cut == KidsCut.All) "" else "-${cut.name.lowercase()}"
        KidsRows.put(id, makerFilter(type, makers, t, word))
        HomeSection(id, t.name, items = items, hasMore = items.size >= MORE_AT)
    }.take(MAKER_ROWS)
    // Fresh rows lead. Then two makers, the page's own rows, and the other makers between them.
    val lead = rows.takeWhile { it.sectionType.isNotEmpty() }
    val rest = rows.drop(lead.size)
    val mixed = buildList {
        addAll(lead); addAll(rest.take(1)); addAll(makerRows.take(2)); addAll(rest.drop(1).take(2)); addAll(makerRows.drop(2).take(2)); addAll(rest.drop(3).take(3)); addAll(makerRows.drop(4)); addAll(rest.drop(6))
    }
    // One tile is no strip: a shelf all of one decade has nothing to choose between.
    fun strip(kind: String, least: Int = 2) = open.filter { it.key.startsWith(kind) }.takeIf { it.size >= least }.orEmpty()
    // English is no tile, so one language is a choice already: Japanese, or everything else.
    KidsPage(makers, mixed, strip("genre:"), strip("decade:"), worldsAsked.await(), strip("age:"), strip("language:", 1).take(MAX_LANGUAGES))
}

/** The name one half of the section is kept under while the app runs. */
fun kidsMemo(graph: Graph, type: String, foreignApart: Boolean = graph.settings.foreignApart, cut: KidsCut = KidsCut.All) =
    "kids|$type|${graph.demo}|${graph.store.profile?.id}|$foreignApart|${graph.kids}|${graph.settings.kidsLevel}" + if (cut == KidsCut.All) "" else "|${cut.name}"

/** The grid behind one maker's tile: everything it made that the section holds, best first. */
fun makerFilter(type: String, makers: KidsMakers, tile: KidsTile, word: String) =
    BrowseFilter(type = type, sort = "rating_imdb", title = "${tile.name} ${if (makers.base.animated) "Animated " else if (makers.base.liveAction) "Live-Action " else ""}$word", preset = makers.base.of(tile).encode())

private const val ROW = 24
private const val MIN_ROW = 3
private const val MORE_AT = 10
private const val MAKER_ROW = 4
private const val MAKER_ROWS = 6
private const val MAX_WORLDS = 14
private const val MAX_LANGUAGES = 10
private const val MAX_LANGUAGES_ASKED = 30
private const val WORLDS_WAIT_MS = 2_500L
private const val MAX_GENRES = 12

/**
 * Kids: every animated, family and children's film and series on the server in one place.
 * Films and Series are its two halves. Each has a strip of makers (Disney, Pixar, Nickelodeon
 * and the rest) and rows to browse. A maker's tile opens everything it made.
 */
@Composable
fun KidsTab() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    var films by rememberSaveable { mutableStateOf(true) }
    // Everything, or animation alone, or live action alone: the choice holds across Films and Series.
    var cut by rememberSaveable { mutableStateOf(KidsCut.All) }
    // The chip that brought the other half up keeps focus once it shows.
    var switched by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf("kind") }
    val chip = remember { FocusRequester() }
    val type = if (films) "movie" else "series"
    val word = if (films) "Films" else "Series"
    val apart = graph.settings.foreignApart
    fun memo(t: String) = kidsMemo(graph, t, apart, cut)
    val memoKey = memo(type)
    androidx.compose.runtime.DisposableEffect(memoKey) { onDispose { RowsMemo.seen(memoKey) } }
    val loader = rememberLoader(memoKey, initial = RowsMemo.get<KidsPage>(memoKey) ?: RowsMemo.last(memoKey)) {
        RowsMemo.get<KidsPage>(memoKey) ?: kidsPage(graph, type, apart, cut).also { RowsMemo.put(memoKey, it) }
    }
    val ready = loader.load is Load.Ready
    // The other half is built while this one is read, so the chip switches at once.
    val otherType = if (films) "series" else "movie"
    val otherKey = memo(otherType)
    LaunchedEffect(otherKey, ready) {
        if (ready && RowsMemo.get<KidsPage>(otherKey) == null) {
            runCatching { withContext(loaderDispatcher) { kidsPage(graph, otherType, apart, cut) } }.onSuccess { RowsMemo.put(otherKey, it) }
        }
    }
    val chips: @Composable () -> Unit = {
        Chip("Films", selected = films, focusRequester = chip.takeIf { films && pressed == "kind" }) { if (!films) { pressed = "kind"; switched = true; films = true } }
        Chip("Series", selected = !films, focusRequester = chip.takeIf { !films && pressed == "kind" }) { if (films) { pressed = "kind"; switched = true; films = false } }
        ChipRule()
        // Cartoons apart from films and series with people in them. A second press shows both again.
        for (c in listOf(KidsCut.Animated, KidsCut.Live)) Chip(c.chip, selected = cut == c, focusRequester = chip.takeIf { pressed == c.name }) {
            pressed = c.name; switched = true; cut = if (cut == c) KidsCut.All else c
        }
    }
    Box(Modifier.fillMaxSize()) {
        when (val l = loader.load) {
            Load.Loading -> RowsSkeleton()
            is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
            is Load.Ready -> {
                val page = l.value
                val tiles = page.makers.tiles
                val faces = remember(page) { makerFaces(page.makers) }
                val open: (KidsTile) -> Unit = { nav.go(Route.Browse(makerFilter(type, page.makers, it, word))) }
                val enter: (KidsDoor) -> Unit = { nav.go(it.target) }
                val strips = tiles.isNotEmpty() || page.genres.isNotEmpty() || page.decades.isNotEmpty()
                if (page.rows.isEmpty()) Column(Modifier.fillMaxSize().padding(top = G.safeTop + 8.dp)) {
                    Row(Modifier.padding(start = G.contentX), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        T("Kids", Type.page, size = 28.sp); chips()
                    }
                    Gap(h = 48.dp)
                    if (tiles.isEmpty()) app.aurora.tv.ui.components.EmptyPage(
                        "No ${cut.word.lowercase()}kids ${if (films) "films" else "series"} yet",
                        if (cut == KidsCut.All) "Animated, family and children’s ${if (films) "films" else "series"} on your server show here."
                        else "Your server holds others for kids.",
                        app.aurora.tv.ui.components.Icons.kids, if (cut == KidsCut.All) "Look again" else "Every kids ${if (films) "film" else "series"}",
                        Modifier.padding(start = G.contentX), grab = false,
                    ) { if (cut == KidsCut.All) { RowsMemo.expire(); loader.retry() } else { pressed = "kind"; switched = true; cut = KidsCut.All } } else MakerStrip(tiles, films, emptyMap(), null, {}, open)
                    LaunchedEffect(films, cut) { if (switched) { chip.focusSoon(); switched = false } }
                } else key(films, cut) {
                    RowsPage(
                        page.rows, featuredOf(page.rows), "kids:$type" + if (cut == KidsCut.All) "" else ":${cut.name}", { RowsMemo.expire(); loader.retry() }, pageTitle = "Kids",
                        browse = {
                            chips()
                            ChipRule()
                            Chip("All ${cut.word.lowercase()}kids ${word.lowercase()}", icon = Icons.grid) {
                                nav.go(Route.Browse(BrowseFilter(type = type, title = "All ${cut.word.lowercase()}kids ${word.lowercase()}", preset = page.makers.base.encode())))
                            }
                        },
                        strip = if (!strips) null else { restore, onTile ->
                            Column {
                                if (tiles.isNotEmpty()) MakerStrip(tiles, films, faces, restore, onTile, open)
                                if (page.genres.isNotEmpty()) DoorStrip("Genres", page.genres.placed(), word, restore, onTile, enter)
                                if (page.decades.isNotEmpty()) DoorStrip("Decades", page.decades.placed(), word, restore, onTile, enter)
                            }
                        },
                        // Three more ways in, each between rows: the top of the page stays three strips deep.
                        midStrips = listOfNotNull(
                            page.worlds.takeIf { it.isNotEmpty() }?.let { MidStrip(2, "worlds") { restore, onTile -> DoorStrip("Characters and worlds", it, word, restore, onTile, enter) } },
                            page.ages.takeIf { it.isNotEmpty() }?.let { MidStrip(4, "ages") { restore, onTile -> DoorStrip("Ages", it.placed(), word, restore, onTile, enter) } },
                            page.languages.takeIf { it.isNotEmpty() }?.let { MidStrip(6, "languages") { restore, onTile -> DoorStrip("Languages", it.placed(), word, restore, onTile, enter) } },
                        ),
                        startFocus = chip.takeIf { switched },
                    )
                    LaunchedEffect(Unit) { kotlinx.coroutines.delay(400); switched = false }
                }
            }
        }
    }
}

/** The studios and channels, and the characters and worlds, for a child's own Films and Series. Read beside the rows and kept. */
@Composable
internal fun kidsMidStrips(type: String, word: String): List<MidStrip> {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val key = kidsMemo(graph, type) + "|strips"
    val held by androidx.compose.runtime.produceState(RowsMemo.get<KidsWays>(key) ?: RowsMemo.last<KidsWays>(key), key, graph.homeTick) {
        val makers = runCatching { withContext(loaderDispatcher) { graph.kidsBook.makers(type) } }.getOrNull() ?: return@produceState
        value = KidsWays(makers, value?.worlds.orEmpty())
        val worlds = runCatching { withContext(loaderDispatcher) { kidsWorldDoors(graph, type) } }.getOrDefault(emptyList())
        value = KidsWays(makers, worlds).also { RowsMemo.put(key, it) }
    }
    val ways = held ?: return emptyList()
    val faces = remember(ways.makers) { makerFaces(ways.makers) }
    return listOfNotNull(
        ways.makers.tiles.takeIf { it.isNotEmpty() }?.let { tiles -> MidStrip(2, "kids-makers") { restore, onTile -> MakerStrip(tiles, type == "movie", faces, restore, onTile) { nav.go(Route.Browse(makerFilter(type, ways.makers, it, word))) } } },
        ways.worlds.takeIf { it.isNotEmpty() }?.let { doors -> MidStrip(4, "kids-worlds") { restore, onTile -> DoorStrip("Characters and worlds", doors, word, restore, onTile) { nav.go(it.target) } } },
    )
}
private class KidsWays(val makers: KidsMakers, val worlds: List<KidsDoor>)

/** In a child's place every tile is cut from the place's own colours, deep enough for white letters. Elsewhere a maker keeps its own. */
@Composable
private fun placeTint(i: Int, own: Long): Long {
    val look = app.aurora.tv.ui.theme.Look.now
    if (look.spec !in app.aurora.silo.look.Looks.children) return own
    val marks = look.marks.ifEmpty { listOf(look.accent, look.accentTo) }
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(marks[i.coerceAtLeast(0) % marks.size].toArgb(), hsv)
    // Yellow and green are bright at a value where blue is dark: they go down further.
    val top = (if (hsv[0] in 35f..190f) 0.52f else 0.68f) + if (look.spec.light) 0.2f else 0f
    return android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], hsv[1].coerceIn(0.55f, 0.85f), top)).toLong() and 0xFFFFFFFFL
}

@Composable
private fun List<KidsDoor>.placed(): List<KidsDoor> = mapIndexed { i, d -> KidsDoor(d.key, d.name, d.filter, placeTint(i, d.tint), d.art, d.route) }

/** The picture each maker's tile wears: its best title's own, and no title on two tiles while another is left. */
internal fun makerFaces(makers: KidsMakers): Map<String, String> {
    val used = HashSet<String>()
    return makers.tiles.mapNotNull { t ->
        val best = makers.samples[t.name].orEmpty().sortedByDescending { it.ratingImdb ?: 0.0 }
        val face = best.firstOrNull { it.id !in used && (it.backdropUrl ?: it.posterUrl) != null } ?: best.firstOrNull { (it.backdropUrl ?: it.posterUrl) != null } ?: return@mapNotNull null
        used += face.id
        t.name to (face.backdropUrl ?: face.posterUrl)!!
    }.toMap()
}

/**
 * The makers as a row of tiles. [restore] names the tile Back returns to. [onTile] tells the
 * page which tile focus is on, so the page knows where to come back to.
 */
@Composable
private fun MakerStrip(tiles: List<KidsTile>, films: Boolean, faces: Map<String, String>, restore: String?, onTile: (String) -> Unit, onOpen: (KidsTile) -> Unit) {
    val back = remember { FocusRequester() }
    val at = remember(tiles) { tiles.indexOfFirst { it.name == restore }.coerceAtLeast(0) }
    val state = rememberLazyListState(at)
    // The chips say Films or Series. A tile says who made them: a logo over the name, or the name alone.
    val word = if (films) "Films" else "Series"
    Column(Modifier.padding(bottom = 32.dp)) {
        RowHeading("Studios and Channels", count = tiles.size)
        CardRow(state = state, contentPadding = PaddingValues(start = G.contentX, end = 240.dp, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(G.cardGap + 2.dp)) {
            items(tiles, key = { it.name }) { t ->
                BrandCard(
                    t.name, placeTint(tiles.indexOf(t), t.tint), "", if (films) Icons.film else Icons.tv, Modifier.size(172.dp, 86.dp),
                    fr = if (t.name == restore) back else null, nameSize = 20, spoken = "${t.name}, $word", art = faces[t.name], among = tiles.map { it.name },
                    onFocus = { if (it) onTile(t.name) },
                ) { onOpen(t) }
            }
        }
    }
    LaunchedEffect(restore) { if (restore != null && tiles.any { it.name == restore }) back.focusSoon() }
}
