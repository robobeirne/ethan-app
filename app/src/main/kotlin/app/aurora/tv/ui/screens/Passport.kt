package app.aurora.tv.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.Item
import app.aurora.silo.lounge.Country
import app.aurora.silo.lounge.FarPick
import app.aurora.silo.lounge.MapFit
import app.aurora.silo.lounge.Passport
import app.aurora.silo.lounge.PassportBook
import app.aurora.silo.lounge.World
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.CardRow
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.PosterCard
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.nav.BrowseFilter
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.Motion
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Today
import app.aurora.tv.ui.theme.Type
import app.aurora.tv.ui.theme.tint as asShown

internal val PassportTint = Color(0xFF5FD3B3)

/** The outlines of the world as paths, made once for as long as the app runs. */
internal object WorldPaths {
    private val each = java.util.concurrent.ConcurrentHashMap<String, Path>()

    fun of(c: Country): Path = each.getOrPut(c.code) {
        Path().also { p ->
            for (r in c.rings) {
                if (r.size < 6) continue
                p.moveTo(r[0].toFloat(), r[1].toFloat())
                for (i in 2 until r.size step 2) p.lineTo(r[i].toFloat(), r[i + 1].toFloat())
                p.close()
            }
        }
    }

    /** Several countries as one path, so a map is a few strokes of the brush however many are lit. */
    fun of(countries: Iterable<Country>): Path = Path().also { p -> countries.forEach { if (!it.dot) p.addPath(of(it)) } }

    val land: Path by lazy { of(World.countries) }
}

/** A passport as the page shows it: the book, today's films from further away, and the lit countries as one outline. */
internal class PassportPage(val book: PassportBook, val far: List<FarPick>) {
    val lit: Path = WorldPaths.of(book.stamps.map { it.country })
    val dots: List<Country> = book.stamps.map { it.country }.filter { it.dot }
}

/** The passport last read, kept for ten minutes so a look at a country's shelf and back asks Silo nothing. */
internal object PassportKept {
    private var key: String? = null
    private var at = 0L
    private var page: PassportPage? = null
    /** Goes up when a Lounge page has marked something as watched: the next read is fresh. */
    @Volatile var marks = 0

    fun get(key: String): PassportPage? = page?.takeIf { this.key == key && System.currentTimeMillis() - at < 600_000 }
    fun put(key: String, p: PassportPage) { this.key = key; at = System.currentTimeMillis(); page = p }
    /** Tests start from nothing. */
    fun forget() { page = null; key = null }
}

/**
 * Cinema passport: a map of the world on which every country lights up once the profile has finished a film from it,
 * or three episodes of a series. The list beside the map walks the continents and their stamps; the map follows.
 * Under the map stand films from countries with no stamp yet, a different handful each day.
 */
@Composable
fun PassportScreen() {
    val graph = LocalGraph.current
    val who = graph.store.profile?.id
    val key = "${graph.demo}|$who|${graph.homeTick}|${PassportKept.marks}"
    val day = Today.date.toEpochDay()
    val loader = rememberLoader(key, PassportKept.get(key)) {
        PassportKept.get(key) ?: run {
            val book = Passport.read(graph.catalog)
            val far = runCatching { Passport.notVisited(graph.catalog, book, day, who.hashCode(), FAR) }.getOrDefault(emptyList())
            // The outlines are cut here, away from the screen's own thread.
            WorldPaths.land
            PassportPage(book, far).also { PassportKept.put(key, it) }
        }
    }
    app.aurora.tv.ui.theme.SkyBox(follow = true) {
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(PassportTint.copy(alpha = 0.14f), Color.Transparent), center = Offset(960f, 0f), radius = 1100f)))
        when (val l = loader.load) {
            Load.Loading -> Centered { Spinner(36.dp) }
            is Load.Failed -> Centered { ErrorPanel(l.error, { loader.retry() }) }
            is Load.Ready -> PassportBody(l.value)
        }
    }
}

private const val FAR = 8

@Composable
private fun PassportBody(page: PassportPage) {
    val nav = LocalNav.current
    val book = page.book
    // The row of the list the remote last rested on: "world", "cont:2" or "land:FR". The map and the shelf under it follow the list.
    var row by rememberSaveable { mutableStateOf("world") }
    // The film in focus on the shelf under the map, while the remote is there.
    var card by rememberSaveable { mutableStateOf<String?>(null) }
    val spots = remember { HashMap<String, FocusRequester>() }
    fun spot(key: String) = spots.getOrPut(key) { FocusRequester() }

    val stamp = if (row.startsWith("land:")) book.stamp(row.removePrefix("land:")) else null
    // Under the map: what earned the stamp of the country in focus, and anywhere else today's films from further away.
    val shelf: List<Pair<Item, Country?>> = remember(stamp, page) { stamp?.titles?.map { it to null } ?: page.far.map { it.item to it.country } }
    val country: Country? = stamp?.country ?: shelf.firstOrNull { it.first.id == card }?.second
    val view = when {
        row.startsWith("cont:") && card == null -> World.view(row.removePrefix("cont:").toIntOrNull())
        country != null -> World.view(country)
        else -> World.view(null)
    }
    val caption = when {
        stamp != null -> "${stamp.country.name}: ${stamp.line}"
        country != null -> "${country.name}: no stamp yet"
        row.startsWith("cont:") -> book.continents.firstOrNull { "cont:${it.index}" == row }?.let { "${it.name}: ${visitedOf(it.stamps.count { s -> s.country.counted }, it.countries)}" }
        else -> null
    } ?: "The world"

    Row(Modifier.fillMaxSize().padding(start = G.contentX, top = G.safeTop + 8.dp)) {
        Column(Modifier.width(292.dp).fillMaxHeight()) {
            MarqueeText("Cinema Passport", 28.sp)
            T("Finish a film and its country lights up.", Type.caption, maxLines = 2)
            Gap(h = 12.dp)
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                fun rest(key: String) { row = key; card = null }
                val right: () -> FocusRequester? = { shelf.firstOrNull()?.let { spot("card:${it.first.id}") } }
                ListRow(spot("world"), "The world", "${book.visited} of ${World.COUNTED}", null, true, right, { rest("world") }) {
                    book.continents.firstOrNull()?.let { spot("cont:${it.index}").requestFocus() }
                }
                for (c in book.continents) {
                    val mine = c.stamps.count { it.country.counted }
                    ListRow(spot("cont:${c.index}"), c.name, "$mine of ${c.countries}", null, true, right, { rest("cont:${c.index}") }) {
                        c.stamps.firstOrNull()?.let { spot("land:${it.country.code}").requestFocus() }
                    }
                    for (s in c.stamps) {
                        val code = s.country.code
                        ListRow(spot("land:$code"), s.country.name, s.line, code, false, right, { rest("land:$code") }, spoken = "${s.country.name}. ${s.line}. OK shows what the shelf holds from there.") {
                            // Every title on the shelf from there, watched or not: the stamp is an invitation to more.
                            nav.go(Route.Browse(BrowseFilter(type = if (s.films.isEmpty()) "series" else "movie", country = s.written, title = "From ${s.country.name}")))
                        }
                    }
                }
                if (book.stamps.isEmpty()) {
                    Gap(h = 8.dp)
                    T(if (book.ahead.isEmpty()) "Silo names no countries for the titles in this library yet." else "No stamps yet. One finished film stamps its country, and so do three episodes of a series.", Type.body)
                }
            }
        }
        Gap(w = 24.dp)
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Box(Modifier.padding(end = G.safeX).fillMaxWidth().aspectRatio(World.WIDTH / World.HEIGHT.toFloat()).clip(RoundedCornerShape(G.rCard)).background(G.fill(0.05f))) {
                WorldMap(page.lit, page.dots, country, view, Modifier.fillMaxSize())
                MapWord(caption, G.ink, Modifier.align(Alignment.BottomStart))
                MapWord(book.headline, G.asShown(PassportTint), Modifier.align(Alignment.TopEnd))
            }
            if (shelf.isNotEmpty()) {
                Gap(h = 12.dp)
                T(if (stamp != null) "Watched from ${stamp.country.name}" else "Not visited yet", Type.heading, maxLines = 1)
                CardRow(contentPadding = PaddingValues(start = 4.dp, end = G.safeX, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                    itemsIndexed(shelf, key = { _, p -> p.first.id }) { i, (item, from) ->
                        Column(Modifier.width(G.posterW)) {
                            PosterCard(item, { nav.go(Route.Details(item.detailTarget)) }, Modifier.focusProperties { if (i == 0) left = spot(row) }, onFocus = { if (it) card = item.id }, focusRequester = spot("card:${item.id}"))
                            if (from != null) { Gap(h = 8.dp); T(from.name, Type.caption, maxLines = 1) }
                        }
                    }
                }
            }
        }
    }
    // Back from a shelf or a film's page, the remote rests where it was.
    LaunchedEffect(page) { if (card?.let { spot("card:$it").focusSoon() } != true) { if (!spot(row).focusSoon()) spot("world").focusSoon() } }
}

/** A word on the map, on a little ground of its own so it reads over land and sea alike. */
@Composable
private fun MapWord(text: String, color: Color, modifier: Modifier) {
    T(text, Type.label, modifier.padding(8.dp).clip(G.pill).background(G.ground.copy(alpha = 0.62f)).padding(horizontal = 12.dp, vertical = 4.dp), color = color, maxLines = 1)
}

private fun visitedOf(mine: Int, all: Int) = "$mine of $all ${if (all == 1) "country" else "countries"}"

@Composable
private fun ListRow(fr: FocusRequester, title: String, line: String, code: String?, head: Boolean, right: () -> FocusRequester?, onFocus: () -> Unit, spoken: String? = null, onClick: () -> Unit) {
    Focusable(onClick, Modifier.fillMaxWidth().height(if (code != null) 52.dp else 40.dp).focusProperties { right()?.let { this.right = it } },
        shape = RoundedCornerShape(G.rSmall), scale = 1f, ring = false, focusRequester = fr, onFocus = { if (it) onFocus() }, label = spoken ?: "$title. $line") { f ->
        Row(Modifier.fillMaxSize().background(if (f) G.focus else if (head) G.fill(0.08f) else Color.Transparent).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (code != null) {
                // A country's row: its stamp, its name, and under the name what earned the stamp.
                StampMark(code, if (f) G.onFocus else G.asShown(PassportTint)); Gap(w = 12.dp)
                Column(Modifier.weight(1f)) {
                    T(title, Type.label, color = if (f) G.onFocus else G.ink, maxLines = 1)
                    T(line, Type.caption, color = if (f) G.onFocusDim else G.muted, maxLines = 1)
                }
            } else {
                T(title, Type.label, Modifier.weight(1f), color = if (f) G.onFocus else G.ink, maxLines = 1)
                Gap(w = 8.dp)
                T(line, Type.caption, color = if (f) G.onFocusDim else G.muted, maxLines = 1)
            }
        }
    }
}

/** A passport stamp: the country's two letters in a ring, set down a little askew as a real one is. */
@Composable
internal fun StampMark(code: String, color: Color) {
    Box(Modifier.size(32.dp).graphicsLayer { rotationZ = -9f }.border(2.dp, color, CircleShape), contentAlignment = Alignment.Center) {
        T(code, Type.caption, color = color, maxLines = 1)
    }
}

/**
 * The map. [lit] is every stamped country as one outline, [dots] the stamped places too small to have one.
 * [focus] stands out in the colour of focus. The map glides to [view], a part of the grid; the glide is read while drawing,
 * so nothing is composed again for it.
 */
@Composable
internal fun WorldMap(lit: Path, dots: List<Country>, focus: Country?, view: FloatArray, modifier: Modifier = Modifier) {
    val spec = tween<Float>(Motion.ms(G.slow))
    val left = animateFloatAsState(view[0], spec, label = "map-left")
    val top = animateFloatAsState(view[1], spec, label = "map-top")
    val right = animateFloatAsState(view[2], spec, label = "map-right")
    val foot = animateFloatAsState(view[3], spec, label = "map-foot")
    val land = G.fill(0.16f)
    val edge = G.ground.copy(alpha = 0.55f)
    val tint = G.asShown(PassportTint)
    val bright = G.focus
    val focusPath = remember(focus?.code) { focus?.takeIf { !it.dot }?.let(WorldPaths::of) }
    Canvas(modifier) {
        val fit = MapFit(left.value, top.value, right.value, foot.value, size.width, size.height)
        val hair = 0.75.dp.toPx() / fit.scale
        withTransform({ translate(fit.dx, fit.dy); scale(fit.scale, fit.scale, Offset.Zero) }) {
            drawPath(WorldPaths.land, land)
            drawPath(lit, tint)
            drawPath(WorldPaths.land, edge, style = Stroke(hair))
            for (d in dots) drawCircle(tint, 3.dp.toPx() / fit.scale, Offset(d.centreX, d.centreY))
            if (focus != null) {
                if (focusPath != null) { drawPath(focusPath, bright); drawPath(focusPath, edge, style = Stroke(hair * 2)) }
                else { drawCircle(bright, 5.dp.toPx() / fit.scale, Offset(focus.centreX, focus.centreY)); drawCircle(edge, 5.dp.toPx() / fit.scale, Offset(focus.centreX, focus.centreY), style = Stroke(hair * 2)) }
            }
        }
    }
}
