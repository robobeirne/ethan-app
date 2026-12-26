package app.aurora.tv.ui.screens

import app.aurora.tv.ui.components.CardRow
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.Catalog
import app.aurora.tv.Graph
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.RowHeading
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.nav.BrowseFilter
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.tint
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * A way into a page that is not a title: a genre, a decade, an age band, a language or a
 * saga. [key] is its own on the page. [filter] is the grid it opens, or [route] where it
 * opens something else. [art] is the picture of its best title.
 */
class Door(val key: String, val name: String, val filter: BrowseFilter?, val tint: Long, val art: String? = null, val route: Route? = null) {
    /** Where OK on the tile goes. */
    val target: Route get() = route ?: Route.Browse(filter ?: BrowseFilter())
    fun wearing(picture: String?) = Door(key, name, filter, tint, picture, route)
}

/** The genres and decades at the top of Films or Series. */
class LibraryDoors(val genres: List<Door> = emptyList(), val decades: List<Door> = emptyList())

internal val DOOR_PALETTE = listOf(0xFF2A7FBF, 0xFF2E9E5B, 0xFFE0A526, 0xFF7B52C7, 0xFFC8452F, 0xFF4C8C8A, 0xFFD6478A, 0xFF8C5A3C)

/** Genres a film or series page leads with, in tile order, each with its colour. A server's other genres follow by name. */
private val LIBRARY_GENRES = listOf(
    "Action" to 0xFFC8452F, "Action & Adventure" to 0xFFC8452F, "Adventure" to 0xFF2E9E5B, "Comedy" to 0xFFE0A526, "Drama" to 0xFF8C5A3C,
    "Thriller" to 0xFF3D5A80, "Crime" to 0xFF5A5F6B, "Science Fiction" to 0xFF2A7FBF, "Sci-Fi & Fantasy" to 0xFF7B52C7, "Fantasy" to 0xFF7B52C7,
    "Horror" to 0xFF7A1F2B, "Romance" to 0xFFC75B7A, "Mystery" to 0xFF46507A, "Animation" to 0xFFE8743B, "Family" to 0xFF3FA796,
    "Kids" to 0xFF3FA796, "Documentary" to 0xFF4C8C8A, "Music" to 0xFFD6478A, "History" to 0xFF7A6A4F, "War" to 0xFF5C6B4A,
    "War & Politics" to 0xFF5C6B4A, "Western" to 0xFFA6763A,
)

/** Filed by a server, and no way anyone browses. */
private val LIBRARY_SKIP = setOf("tv movie", "news", "talk", "soap", "erotic", "adult")

/** The genre tiles Films or Series may show, before the server is asked which hold titles. */
fun libraryGenreDoors(type: String, genres: List<String>): List<Door> {
    val word = if (type == "movie") "Films" else "Series"
    val rank = LIBRARY_GENRES.mapIndexed { i, (n, _) -> n.lowercase() to i }.toMap()
    return genres.filter { it.isNotBlank() && it.lowercase() !in LIBRARY_SKIP }.distinctBy { it.lowercase() }
        .sortedWith(compareBy({ rank[it.lowercase()] ?: Int.MAX_VALUE }, { it.lowercase() })).take(LIBRARY_MAX_GENRES).mapIndexed { i, g ->
            val tint = LIBRARY_GENRES.firstOrNull { it.first.equals(g, true) }?.second ?: DOOR_PALETTE[i % DOOR_PALETTE.size]
            Door("genre:$g", g, BrowseFilter(type = type, genre = g, sort = "rating_imdb", title = "$g $word"), tint)
        }
}

/** The decade tiles Films or Series may show, newest first. */
fun libraryDecadeDoors(type: String): List<Door> {
    val word = if (type == "movie") "Films" else "Series"
    return (2020 downTo 1930 step 10).mapIndexed { i, d ->
        Door("decade:$d", "${d}s", BrowseFilter(type = type, decade = d, sort = "rating_imdb", title = "$word of the ${d}s"), DOOR_PALETTE[i % DOOR_PALETTE.size])
    }
}

/**
 * Asks the server which of [doors] hold at least [min] titles, and gives each that does the
 * picture of its best title. No two doors wear one picture, on this strip or on one that
 * shares [worn]: the best film of the 2010s may be the best adventure too.
 */
suspend fun openDoors(catalog: Catalog, doors: List<Door>, foreignApart: Boolean, min: Int = DOOR_MIN, worn: MutableSet<String> = mutableSetOf()): List<Door> = coroutineScope {
    val gate = Semaphore(8)
    val asked = doors.filter { it.filter != null }.map { d ->
        async { gate.withPermit { d to runCatching { catalog.query(d.filter!!.toQuery(foreignApart).copy(limit = DOOR_PROBE, skipTotal = true)).items }.getOrNull().orEmpty() } }
    }.awaitAll()
    asked.mapNotNull { (d, items) ->
        if (items.size < min) return@mapNotNull null
        val face = items.firstOrNull { it.id !in worn && (it.backdropUrl ?: it.seriesBackdropUrl ?: it.posterUrl) != null } ?: items.first()
        worn += face.id
        d.wearing(face.backdropUrl ?: face.seriesBackdropUrl ?: face.posterUrl ?: face.seriesPosterUrl)
    }
}

/** The genres and decades of one library that hold titles. A strip of one tile is no strip. */
suspend fun libraryDoors(graph: Graph, type: String, foreignApart: Boolean): LibraryDoors {
    val genres = runCatching { graph.catalog.facets(type).genres }.getOrDefault(emptyList())
    val worn = mutableSetOf<String>()
    val open = openDoors(graph.catalog, libraryGenreDoors(type, genres) + libraryDecadeDoors(type), foreignApart, worn = worn)
    fun strip(kind: String) = open.filter { it.key.startsWith(kind) }.takeIf { it.size >= 2 }.orEmpty()
    return LibraryDoors(strip("genre:"), strip("decade:"))
}

internal const val DOOR_PROBE = 6
internal const val DOOR_MIN = 3
private const val LIBRARY_MAX_GENRES = 16

/**
 * Doors as a row of tiles, each wearing the picture of its best title under its own colour.
 * [restore] names the tile Back returns to, by the door's key. [onTile] tells the page which
 * tile focus is on, so the page knows where to come back to.
 */
@Composable
fun DoorStrip(title: String, doors: List<Door>, word: String, restore: String?, onTile: (String) -> Unit, onOpen: (Door) -> Unit) {
    val back = remember { FocusRequester() }
    val at = remember(doors) { doors.indexOfFirst { it.key == restore }.coerceAtLeast(0) }
    val state = rememberLazyListState(at)
    val names = remember(doors) { doors.map { it.name } }
    // The heading that follows begins below the screen's edge, never across it.
    Column(Modifier.padding(bottom = 32.dp)) {
        RowHeading(title, count = doors.size)
        CardRow(state = state, contentPadding = PaddingValues(start = G.contentX, end = 240.dp, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
            items(doors, key = { it.key }) { d ->
                val colour = G.tint(Color(d.tint))
                Focusable({ onOpen(d) }, Modifier.size(G.cardW, 80.dp), shape = RoundedCornerShape(G.rCard), scale = 1.05f, focusRequester = if (d.key == restore) back else null,
                    onFocus = { if (it) onTile(d.key) }, label = "${d.name}, $word", aura = d.art) {
                    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(colour.copy(alpha = 0.95f).compositeOver(Color.Black), colour.copy(alpha = 0.45f).compositeOver(Color.Black)))))
                    if (d.art != null) {
                        Art(d.art, Modifier.fillMaxSize(), placeholder = Color.Transparent)
                        // The door's colour over its picture, deepest where the name sits.
                        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(colour.copy(alpha = 0.55f), Color.Black.copy(alpha = 0.72f)))))
                    }
                    Box(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = 8.dp)) { TileName(d.name, large = true, with = names) }
                }
            }
        }
    }
    LaunchedEffect(restore) { if (restore != null && doors.any { it.key == restore }) back.focusSoon() }
}
