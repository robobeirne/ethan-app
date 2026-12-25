package app.aurora.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.ExternalRating
import app.aurora.silo.Item
import app.aurora.silo.cardScore
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.Look
import app.aurora.tv.ui.theme.Marquee
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Rank of each title in the server's Top 10 today, filled by Home. Cards show a TOP 10 mark. */
val LocalTopTen = compositionLocalOf<Map<String, Int>> { emptyMap() }

/** Which score cards draw: "off", "imdb", "rt" or "best". Set once at the root from Settings. */
val LocalCardScore = compositionLocalOf { "off" }

/** The ground of a score that stands on a picture: dark enough to read on snow, clear enough to belong to the picture. */
private val MARK = Color(0xB8101012)

/** A title's score on its artwork: "8.3" or "93%" in a dark tab, read at a glance from the sofa. */
@Composable
fun ScoreMark(text: String, modifier: Modifier) {
    Box(modifier.clip(CircleShape).background(MARK).padding(horizontal = 8.dp, vertical = 2.dp)) {
        T(text, Type.caption, color = Color.White, size = 14.sp, weight = FontWeight.Bold, maxLines = 1)
    }
}

/** What a card shouts about, in the order that matters most. */
enum class Callout(val short: String) {
    NewSeries("New series"), NewSeason("New season"), NewEpisode("New episode"), Finale("Finale"), Added("Just in"),
}

fun calloutOf(item: Item, today: LocalDate = LocalDate.now()): Callout? {
    val b = item.badges
    return when {
        "series_premiere" in b -> Callout.NewSeries
        "season_premiere" in b -> Callout.NewSeason
        "finale" in b -> Callout.Finale
        "new_episode" in b || "returning" in b -> Callout.NewEpisode
        "new" in b -> Callout.Added
        item.addedAt != null && runCatching { ChronoUnit.DAYS.between(LocalDate.parse(item.addedAt!!.take(10)), today) in 0..10 }.getOrDefault(false) -> Callout.Added
        else -> null
    }
}

/**
 * Landscape box art: backdrop, the title's logo over it, a callout strip
 * along the bottom, a TOP 10 mark in the corner and progress inside the
 * frame. Long-press or Menu opens [onMenu]; the Play key calls [onPlay].
 */
@Composable
fun TitleCard(
    item: Item,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showProgress: Boolean = true,
    episodeStill: Boolean = false,
    onFocus: (Boolean) -> Unit = {},
    onMenu: (() -> Unit)? = null,
    onPlay: (() -> Unit)? = null,
    width: Dp = G.cardW,
) {
    val height = width / G.cardRatio
    val rank = LocalTopTen.current[item.detailTarget]
    val img = when {
        episodeStill -> item.stillUrl ?: item.backdropUrl
        item.isEpisode -> item.seriesBackdropUrl ?: item.backdropUrl
        else -> item.backdropUrl ?: item.posterUrl
    }
    Focusable(onClick, modifier.size(width, height), onFocus = onFocus, onLongClick = onMenu, onPlay = onPlay ?: playKey(item), label = spokenTitle(item, rank), aura = img, land = if (item.isEpisode) item.seriesBackdropUrl ?: item.backdropUrl else item.backdropUrl, logo = item.logoUrl) { f ->
        Art(img, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color(0xC8000000))))
        val logo = item.logoUrl
        val bottomPad = if (showProgress && item.progress != null) 16.dp else G.cardRise
        if (logo != null && !episodeStill) {
            Art(logo, Modifier.align(Alignment.BottomStart).padding(start = G.cardInset, bottom = bottomPad).fillMaxWidth(0.6f).height(height * 0.32f), ink = true,
                scale = ContentScale.Fit, alignment = Alignment.BottomStart, placeholder = Color.Transparent)
        } else {
            T(if (item.isEpisode && !episodeStill) item.seriesTitle ?: item.title else item.title, Type.label,
                Modifier.align(Alignment.BottomStart).padding(start = G.cardInset, end = G.cardInset, bottom = bottomPad), color = G.onArt, maxLines = 2, shadow = true)
        }
        if (item.isEpisode && !episodeStill) item.episodeLabel?.let {
            T(it, Type.caption, Modifier.align(Alignment.BottomEnd).padding(end = G.cardInset, bottom = bottomPad), color = G.onArt, shadow = true)
        }
        // The score sits bottom right, the one corner a wide card leaves free. Episodes carry none.
        item.cardScore(LocalCardScore.current)?.let { ScoreMark(it, Modifier.align(Alignment.BottomEnd).padding(end = G.cardInset, bottom = bottomPad)) }
        // The art is left alone: at rest one or two small words in a corner. What makes it new comes with focus.
        val callout = calloutOf(item).takeIf { item.progress == null }
        val word = cardWord(item, callout?.short, rank != null)
        CardCorner(item, Modifier.align(Alignment.TopEnd), news = callout != null, tick = item.played && !item.isSeries, bare = f && word != null)
        CardWord(f, word, Modifier.align(Alignment.TopStart))
        val p = item.progress
        if (showProgress && p != null) {
            ProgressLine(p, Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = G.cardInset, vertical = 8.dp), height = 3.dp, color = filmLine(item))
        }
    }
}

/** A collection on a row: its art, name and how many titles it holds. */
@Composable
fun CollectionCard(c: app.aurora.silo.Collection, modifier: Modifier = Modifier, onFocus: (Boolean) -> Unit = {}, onClick: () -> Unit) {
    val count = if (c.itemCount == 1) "1 title" else "${c.itemCount} titles"
    Focusable(onClick, modifier.size(G.cardW, G.cardH), onFocus = onFocus, label = "${c.title}, collection, $count", aura = c.backdropUrl ?: c.posterUrl) {
        Art(c.backdropUrl ?: c.posterUrl, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.3f to Color.Transparent, 1f to Color(0xD8000000))))
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = G.cardInset, vertical = 8.dp)) {
            T(c.title, Type.label, color = G.onArt, maxLines = 2, shadow = true)
            if (c.itemCount > 0) T(count, Type.caption, color = G.onArtDim, shadow = true)
        }
    }
}

/** A card's name for screen readers: title, episode, rank and progress. */
fun spokenTitle(item: Item, rank: Int?): String = buildList {
    if (item.isEpisode) { item.seriesTitle?.let(::add); item.episodeLabel?.let(::add) }
    add(item.title)
    item.year?.let { add(it.toString()) }
    if (rank != null) add("Number $rank in the Top 10")
    episodesLeft(item)?.let { add(if (it == 1) "1 unwatched episode" else "$it unwatched episodes") }
    if (item.resumeSeconds > 0 && item.totalSeconds > 0) add("${(item.resumeSeconds * 100 / item.totalSeconds).toInt()}% watched")
    else if (item.played) add("Watched")
    if (item.progress == null) calloutOf(item)?.let { add(it.short) }
    if (Listed.of(item.detailTarget, item.userState?.inWatchlist)) add("In My List")
}.joinToString(", ")

/** A 2:3 poster for grids that need density: browse, a person's films, My List. */
@Composable
fun PosterCard(item: Item, onClick: () -> Unit, modifier: Modifier = Modifier, onMenu: (() -> Unit)? = null, onFocus: (Boolean) -> Unit = {}, onPlay: (() -> Unit)? = null,
               focusRequester: FocusRequester? = null, score: Boolean = true, news: Boolean = true) {
    Focusable(onClick, modifier.width(G.posterW).aspectRatio(2f / 3f), onLongClick = onMenu, onFocus = onFocus, focusRequester = focusRequester, onPlay = onPlay ?: playKey(item), label = spokenTitle(item, null),
        aura = item.posterUrl ?: item.seriesPosterUrl, land = if (item.isEpisode) item.seriesBackdropUrl ?: item.backdropUrl else item.backdropUrl, logo = item.logoUrl) { f ->
        Art(item.posterUrl ?: item.seriesPosterUrl, Modifier.fillMaxSize())
        if (item.posterUrl == null) T(item.title, Type.label, Modifier.align(Alignment.BottomStart).padding(8.dp), color = if (item.seriesPosterUrl == null) G.ink else G.onArt, maxLines = 3, shadow = true)
        val mark = if (score) item.cardScore(LocalCardScore.current) else null
        if (mark != null) ScoreMark(mark, Modifier.align(Alignment.TopStart).padding(8.dp))
        val callout = calloutOf(item).takeIf { news }
        val word = if (mark == null) cardWord(item, callout?.short, LocalTopTen.current[item.detailTarget] != null) else null
        CardCorner(item, Modifier.align(Alignment.TopEnd), news = callout != null, tick = item.played, bare = f && word != null)
        CardWord(f, word, Modifier.align(Alignment.TopStart))
        item.progress?.let { ProgressLine(it, Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(8.dp), height = 3.dp, color = filmLine(item)) }
    }
}

/** The remote's Play key on any card plays the title at once, as Settings promises. */
@Composable
fun playKey(item: Item): () -> Unit {
    val nav = app.aurora.tv.ui.nav.LocalNav.current
    return { nav.go(app.aurora.tv.ui.nav.Route.Player(app.aurora.silo.PlayRequest(item.playTarget))) }
}

/** A Top 10 entry: a tall outlined numeral with the poster overlapping it. */
@Composable
fun TopTenCard(rank: Int, item: Item, onClick: () -> Unit, modifier: Modifier = Modifier, onFocus: (Boolean) -> Unit = {}, onMenu: (() -> Unit)? = null) {
    val digits = rank.toString()
    val numeralW = if (digits.length > 1) 112.dp else 66.dp
    Box(modifier.width(numeralW + G.posterW - 16.dp).height(G.posterH)) {
        // Every face stands its figures on the poster's foot. Any lower and they reach the next heading.
        Numeral(digits, Modifier.align(Alignment.BottomStart).layout { m, c ->
            val p = m.measure(c); val foot = p[androidx.compose.ui.layout.LastBaseline].let { if (it == androidx.compose.ui.layout.AlignmentLine.Unspecified) p.height else it } + 3.dp.roundToPx()
            layout(p.width, foot) { p.place(0, 0) }
        })
        // The numeral already says Top 10, so the badge stays off here.
        androidx.compose.runtime.CompositionLocalProvider(LocalTopTen provides emptyMap()) {
            PosterCard(item, onClick, Modifier.align(Alignment.BottomEnd), onMenu = onMenu, onFocus = onFocus)
        }
    }
}

@Composable
private fun Numeral(text: String, modifier: Modifier) {
    // The figure is written in the letters of the look's own names, in its own ink. A wide or a round face is drawn narrower, to stand in the same place.
    val face = app.aurora.tv.ui.theme.Look.now.spec.names
    val style = TextStyle(fontFeatureSettings = "lnum", fontFamily = Type.marquee.fontFamily, fontStyle = Type.marquee.fontStyle, fontWeight = FontWeight.Bold, fontSize = 150.sp, lineHeight = 150.sp, letterSpacing = (-14).sp,
        textGeometricTransform = when (face) { app.aurora.silo.look.Face.Wide -> androidx.compose.ui.text.style.TextGeometricTransform(scaleX = 0.42f); app.aurora.silo.look.Face.Narrow -> null; else -> androidx.compose.ui.text.style.TextGeometricTransform(scaleX = 0.72f) })
    Box(modifier) {
        androidx.compose.foundation.text.BasicText(text, style = style.copy(color = G.ground))
        androidx.compose.foundation.text.BasicText(text, style = style.copy(color = G.ink.copy(alpha = 0.45f), drawStyle = Stroke(width = 5f)))
    }
}

/** The one word a card says in focus: what is new about the title, or its place in the Top 10 where no other word stands on the card. */
internal fun cardWord(item: Item, news: String?, ranked: Boolean): String? =
    news ?: "Top 10".takeIf { ranked && item.progress == null && !item.played && episodesLeft(item) == null }

/** The word for what is special about a title, on its card while it has focus: a quiet dark pill, top left. */
@Composable
private fun CardWord(on: Boolean, word: String?, modifier: Modifier) {
    if (word == null) return
    androidx.compose.animation.AnimatedVisibility(on, modifier, enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(G.fast)), exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(G.fast))) {
        Box(Modifier.padding(horizontal = G.cardInset, vertical = G.cardRise).clip(CircleShape).background(Color(0xB8101012)).padding(horizontal = 8.dp, vertical = 2.dp)) {
            T(word, Type.caption, color = Color.White, weight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

/**
 * The top right corner of a card: a tick for a watched title, how many episodes are left, or the word for what is new.
 * Plain words on the picture itself. A soft shade in the corner alone keeps them readable on snow.
 */
@Composable
private fun CardCorner(item: Item, modifier: Modifier, news: Boolean, tick: Boolean, /** The other corner has a word now: this one keeps no more than a tick. */ bare: Boolean = false) {
    val left = if (tick || bare) null else episodesLeft(item)
    if ((!news || bare) && !tick && left == null) return
    Row(modifier.cornerShade().padding(horizontal = G.cardInset, vertical = G.cardRise), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (news && !tick && !bare && left == null) T("New", Type.caption, color = Color.White, weight = FontWeight.SemiBold, maxLines = 1)
        if (tick) Icon(Icons.check, 14.dp, Color.White)
        // A bare number in this corner reads as an age.
        else if (left != null) T("${if (left > 999) "999+" else left} left", Type.caption, color = Color.White, weight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Night in the top right corner of a picture, gone before it is noticed. */
private fun Modifier.cornerShade(): Modifier = drawBehind {
    val r = 52.dp.toPx(); val at = androidx.compose.ui.geometry.Offset(size.width, 0f)
    drawCircle(Brush.radialGradient(0f to Color(0xA6000000), 0.45f to Color(0x59000000), 1f to Color.Transparent, center = at, radius = r), r, at)
}

/** The one tick on a still or a picture: watched. */
@Composable
fun WatchedMark(modifier: Modifier) = Box(modifier.cornerShade().padding(8.dp)) { Icon(Icons.check, 14.dp, Color.White) }

/** One colour for one title, wherever its line stands: a series' own picture speaks for every episode. */
@Composable
fun filmLine(item: Item, series: Item? = null): Color = filmLine(series?.backdropUrl ?: item.seriesBackdropUrl ?: item.backdropUrl ?: item.seriesPosterUrl ?: item.posterUrl)

/** The colour of the line that shows how far a film is: the film's own light, as in the player. White until it is known. */
@Composable
fun filmLine(url: String?): Color {
    // A look with one line of its own keeps it on every card.
    if (Look.now.spec.line != null) return G.progress
    if (!app.aurora.tv.ui.theme.Aura.on || Look.now.spec.mono) return Color.White
    val graph = app.aurora.tv.LocalGraph.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val c by androidx.compose.runtime.produceState(FILM_LINES[url.orEmpty()] ?: Color.White, url) {
        if (url == null || FILM_LINES[url] != null) return@produceState
        graph.catalog.imageUrl(url)?.let { artMood(ctx, it) }?.let { m -> value = app.aurora.tv.ui.theme.Aura.bright(m).also { FILM_LINES[url] = it } }
    }
    return c
}
private val FILM_LINES = java.util.concurrent.ConcurrentHashMap<String, Color>()

/**
 * Episodes not yet watched on a series not finished, started or not, as Jellyfin counts them.
 * Null on films, on finished series and when Silo sends no count.
 */
fun episodesLeft(item: Item): Int? = app.aurora.silo.discover.LibraryTabs.unwatchedCount(item)

// ---------------------------------------------------------------- ratings

/** Colour for a 0 to 100 score: green, amber or red, the way review sites band them. */
fun scoreColor(r: ExternalRating): Color {
    val s = r.score
    return if (r.source == "metacritic") when { s >= 61 -> G.good; s >= 40 -> G.fair; else -> G.poor }
    else when { s >= 75 -> G.good; s >= 60 -> G.fair; else -> G.poor }
}

/** The sources shown, in the order people read them, with short and long names. */
private val SOURCES = listOf(
    Triple("imdb", "IMDb", "IMDb"),
    Triple("rt_critic", "Critics", "Tomatometer"),
    Triple("rt_audience", "Audience", "Popcornmeter"),
    Triple("metacritic", "Metacritic", "Metacritic"),
    Triple("letterboxd", "Letterboxd", "Letterboxd"),
    Triple("trakt", "Trakt", "Trakt"),
    Triple("tmdb", "TMDB", "TMDB"),
)

/**
 * Outside scores as plain marks: a coloured value and the source's name. No
 * third-party logos, as Silo's own clients do. TMDB shows only when nothing
 * else is known.
 */
@Composable
fun RatingsStrip(item: Item, modifier: Modifier = Modifier, full: Boolean = false, max: Int = 4, stacked: Boolean = false) {
    // Critics' numbers mean nothing to a child choosing a cartoon.
    if (app.aurora.tv.LocalGraph.current.kids) return
    val all = item.allRatings
    val known = SOURCES.mapNotNull { (src, short, long) -> all.firstOrNull { it.source == src }?.let { Triple(it, short, long) } }
    val shown = (if (known.size > 1) known.filter { it.first.source != "tmdb" } else known).take(max)
    if (shown.isEmpty()) return
    if (stacked) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) { shown.forEach { (r, short, long) -> RatingMark(r, if (full) long else short, full) } }
        return
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(if (full) 16.dp else 16.dp), verticalAlignment = Alignment.CenterVertically) {
        shown.forEach { (r, short, long) -> RatingMark(r, if (full) long else short, full) }
    }
}

@Composable
private fun RatingMark(r: ExternalRating, label: String, big: Boolean) {
    val c = scoreColor(r)
    val value = r.display.ifBlank { r.score.toInt().toString() }
    // One shape for every source: a dot in the score's colour, the score, who gave it.
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(c))
        T(value, Type.label, color = G.ink, size = if (big) 16.sp else 14.sp, weight = FontWeight.Bold)
        T(label, Type.caption, color = G.inkDim, size = 14.sp, maxLines = 1)
    }
}

/** "Science Fiction · Mystery · Mind-bending": real genres first, then the moods from keywords. */
fun moodLine(item: Item, max: Int = 4): String =
    (item.genres.take(3) + item.keywords.filter { it.length in 4..18 && it != "franchise" }.take(2).map { k -> k.split(' ').joinToString(" ") { it.replaceFirstChar(Char::uppercase) } })
        .distinctBy { it.lowercase() }.take(max).joinToString("  ·  ")
