package app.aurora.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.draw.clip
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
import app.aurora.tv.ui.theme.Marquee
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Rank of each title in the server's Top 10 today, filled by Home. Cards show a TOP 10 mark. */
val LocalTopTen = compositionLocalOf<Map<String, Int>> { emptyMap() }

/** Which score cards draw: "off", "imdb", "rt" or "best". Set once at the root from Settings. */
val LocalCardScore = compositionLocalOf { "off" }

/** A title's score on its artwork: "8.3" or "93%" in a dark tab, read at a glance from the sofa. */
@Composable
fun ScoreMark(text: String, modifier: Modifier) {
    Box(modifier.clip(CircleShape).background(MARK).padding(horizontal = 8.dp, vertical = 2.dp)) {
        T(text, Type.caption, color = Color.White, size = 14.sp, weight = FontWeight.Bold, maxLines = 1)
    }
}

/** What a card shouts about, in the order that matters most. */
enum class Callout(val short: String) {
    NewSeries("New series"), NewSeason("New season"), NewEpisode("New episode"), Finale("Finale"), Added("Just added"),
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
    val height = width * 9 / 16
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
        val bottomPad = if (showProgress && item.progress != null) 16.dp else 8.dp
        if (logo != null && !episodeStill) {
            Art(logo, Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = bottomPad).fillMaxWidth(0.6f).height(height * 0.32f), ink = true,
                scale = ContentScale.Fit, alignment = Alignment.BottomStart, placeholder = Color.Transparent)
        } else {
            T(if (item.isEpisode && !episodeStill) item.seriesTitle ?: item.title else item.title, Type.label,
                Modifier.align(Alignment.BottomStart).padding(start = 8.dp, end = 8.dp, bottom = bottomPad), color = G.onArt, maxLines = 2, shadow = true)
        }
        if (item.isEpisode && !episodeStill) item.episodeLabel?.let {
            T(it, Type.caption, Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = bottomPad), color = G.onArt, shadow = true)
        }
        // The score sits bottom right, the one corner a wide card leaves free. Episodes carry none.
        item.cardScore(LocalCardScore.current)?.let { ScoreMark(it, Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = bottomPad)) }
        // One mark along the top of a card. What is new about a title says more than its rank.
        val callout = calloutOf(item).takeIf { item.progress == null }
        if (callout != null) CalloutStrip(callout, Modifier.align(Alignment.TopStart))
        else if (rank != null && item.progress == null) TopTenMark(Modifier.align(Alignment.TopStart))
        else if (item.played && !item.isSeries) CornerMark(Modifier.align(Alignment.TopEnd)) { Icon(Icons.check, 11.dp, Color.White) }
        else episodesLeft(item)?.let { LeftMark(it, Modifier.align(Alignment.TopEnd)) }
        val p = item.progress
        if (showProgress && p != null) {
            ProgressLine(p, Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp))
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
        Column(Modifier.align(Alignment.BottomStart).padding(8.dp)) {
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
        aura = item.posterUrl ?: item.seriesPosterUrl, land = if (item.isEpisode) item.seriesBackdropUrl ?: item.backdropUrl else item.backdropUrl, logo = item.logoUrl) {
        Art(item.posterUrl ?: item.seriesPosterUrl, Modifier.fillMaxSize())
        if (item.posterUrl == null) T(item.title, Type.label, Modifier.align(Alignment.BottomStart).padding(8.dp), color = if (item.seriesPosterUrl == null) G.ink else G.onArt, maxLines = 3, shadow = true)
        // Top left is free on a poster: marks sit top right, the callout and progress along the bottom.
        val mark = if (score) item.cardScore(LocalCardScore.current) else null
        if (mark != null) ScoreMark(mark, Modifier.align(Alignment.TopStart).padding(8.dp))
        // One short word on a poster, over the sky of the picture and never over the title at its foot.
        else if (news) calloutOf(item)?.let { CalloutStrip(it, Modifier.align(Alignment.TopStart), if (it == Callout.Finale) it.short else "New") }
        if (mark == null && LocalTopTen.current[item.detailTarget] != null && item.progress == null && calloutOf(item) == null) TopTenMark(Modifier.align(Alignment.TopStart))
        if (item.played) CornerMark(Modifier.align(Alignment.TopEnd)) { Icon(Icons.check, 11.dp, Color.White) }
        else episodesLeft(item)?.let { LeftMark(it, Modifier.align(Alignment.TopEnd)) }
        item.progress?.let { ProgressLine(it, Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(8.dp)) }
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
    val style = TextStyle(fontFamily = Type.marquee.fontFamily, fontStyle = Type.marquee.fontStyle, fontWeight = FontWeight.Bold, fontSize = 150.sp, lineHeight = 150.sp, letterSpacing = (-14).sp,
        textGeometricTransform = when (face) { app.aurora.silo.look.Face.Wide -> androidx.compose.ui.text.style.TextGeometricTransform(scaleX = 0.42f); app.aurora.silo.look.Face.Narrow -> null; else -> androidx.compose.ui.text.style.TextGeometricTransform(scaleX = 0.72f) })
    Box(modifier) {
        androidx.compose.foundation.text.BasicText(text, style = style.copy(color = G.ground))
        androidx.compose.foundation.text.BasicText(text, style = style.copy(color = G.ink.copy(alpha = 0.45f), drawStyle = Stroke(width = 5f)))
    }
}

@Composable
fun TopTenMark(modifier: Modifier) = Mark("Top 10", modifier)

@Composable
fun CalloutStrip(c: Callout, modifier: Modifier, word: String = c.short) = Mark(word, modifier)

/** The one mark a card carries: a quiet dark pill with white words, top left, the same on every shelf. */
@Composable
fun Mark(word: String, modifier: Modifier = Modifier) {
    Box(modifier.padding(8.dp).clip(CircleShape).background(MARK).padding(horizontal = 8.dp, vertical = 2.dp)) {
        T(word, Type.caption, color = Color.White, weight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** The ground of every mark that stands on a picture: dark enough to read on snow, clear enough to belong to the picture. */
private val MARK = Color(0xB8101012)

@Composable
fun CornerMark(modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    // A quiet dark disc: the accent red is for what is new and for progress, and a red tick reads as a fault.
    Box(modifier.padding(8.dp).size(22.dp).clip(CircleShape).background(MARK), contentAlignment = Alignment.Center, content = content)
}

/**
 * Episodes not yet watched on a series not finished, started or not, as Jellyfin counts them.
 * Null on films, on finished series and when Silo sends no count.
 */
fun episodesLeft(item: Item): Int? = app.aurora.silo.discover.LibraryTabs.unwatchedCount(item)

/** The count of unwatched episodes in a poster's corner: the same quiet disc as the tick of a watched title. */
@Composable
fun LeftMark(left: Int, modifier: Modifier) {
    val label = if (left > 999) "999+" else left.toString()
    Box(modifier.padding(8.dp).defaultMinSize(minWidth = 22.dp, minHeight = 22.dp).clip(CircleShape).background(MARK).padding(horizontal = if (label.length > 1) 8.dp else 4.dp), contentAlignment = Alignment.Center) {
        T(label, Type.caption, color = Color.White, weight = FontWeight.Bold, maxLines = 1)
    }
}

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
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        when (r.source) {
            "metacritic" -> Box(Modifier.size(if (big) 24.dp else 20.dp).clip(CircleShape).background(c), contentAlignment = Alignment.Center) {
                T(value, Type.caption, color = Color.Black, size = 14.sp, weight = FontWeight.Black)
            }
            "imdb" -> Box(Modifier.clip(CircleShape).border(1.dp, c, CircleShape).padding(horizontal = 4.dp, vertical = 1.dp)) {
                T(value, Type.label, color = c, size = if (big) 16.sp else 14.sp, weight = FontWeight.ExtraBold)
            }
            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(c))
                T(" $value", Type.label, color = G.ink, size = if (big) 16.sp else 14.sp, weight = FontWeight.Bold)
            }
        }
        T(label, Type.caption, color = G.inkDim, size = 14.sp, maxLines = 1)
    }
}

/** "Science Fiction · Mystery · Mind-bending": real genres first, then the moods from keywords. */
fun moodLine(item: Item, max: Int = 4): String =
    (item.genres.take(3) + item.keywords.filter { it.length in 4..18 && it != "franchise" }.take(2).map { k -> k.split(' ').joinToString(" ") { it.replaceFirstChar(Char::uppercase) } })
        .distinctBy { it.lowercase() }.take(max).joinToString("  ·  ")
