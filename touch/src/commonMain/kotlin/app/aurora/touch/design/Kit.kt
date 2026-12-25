package app.aurora.touch.design

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.ExternalRating
import app.aurora.silo.Item
import app.aurora.silo.lounge.ShowTimes
import app.aurora.silo.today
import app.aurora.touch.Art
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime

/** Rank of each title in the server's Top 10 today, filled by Home. Cards show a TOP 10 mark. */
val LocalTopTen = compositionLocalOf<Map<String, Int>> { emptyMap() }

/** Which score cards draw: "off", "imdb", "rt" or "best". */
val LocalCardScore = compositionLocalOf { "off" }

/** A button with a word or an icon, as the TV's: a soft fill that lights in the accent when it is the chosen one. */
@Composable
fun PillButton(
    text: String?,
    icon: ImageVector? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    primary: Boolean = false,
    label: String? = null,
) {
    val bg = when { primary -> G.ink; active -> Color(0x80F3EFE9); else -> Color(0x33F3EFE9) }
    val fg = if (primary) Color.Black else G.ink
    Row(
        modifier.combinedClickable(onClick = onClick, role = Role.Button, onClickLabel = label ?: text)
            .semantics { (label ?: text)?.let { contentDescription = it } }
            .clip(RoundedCornerShape(24.dp)).background(bg)
            .heightIn(min = 48.dp).padding(horizontal = if (text == null) 13.dp else 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(20.dp), tint = if (active && !primary) G.accent else fg)
        else if (active) Icon(Icons.Filled.Check, null, Modifier.size(16.dp), tint = fg)
        if (text != null) T(text, Type.label, color = fg, maxLines = 1)
    }
}

/**
 * The one button a page is about: white, full width, with a soft light under it. [text] says what
 * happens and how much is left, so no second line has to.
 */
@Composable
fun PlayPill(text: String, modifier: Modifier = Modifier, icon: ImageVector = Icons.Filled.PlayArrow, onClick: () -> Unit) {
    Row(
        modifier.combinedClickable(onClick = onClick, role = Role.Button, onClickLabel = text).semantics { contentDescription = text }
            .glow().clip(RoundedCornerShape(27.dp)).background(if (Look.kids) G.sun else Color.White).heightIn(min = 54.dp).padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(28.dp), tint = Color(0xFF0B0C10))
        Gap(w = 8.dp)
        T(text, Type.title, color = Color(0xFF0B0C10), weight = FontWeight.SemiBold, maxLines = 2, align = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** A faint white light around a pill, drawn in rings so it needs no blur the system may lack. */
private fun Modifier.glow(): Modifier = drawBehind {
    val r = size.height / 2
    for (i in 16 downTo 1) {
        val out = (i * 1.6f).dp.toPx()
        drawRoundRect(
            Color.White.copy(alpha = 0.0011f * (17 - i)), topLeft = androidx.compose.ui.geometry.Offset(-out, -out + 4.dp.toPx()),
            size = androidx.compose.ui.geometry.Size(size.width + 2 * out, size.height + 2 * out), cornerRadius = androidx.compose.ui.geometry.CornerRadius(r + out),
        )
    }
}

/** An icon over its word. A row of four stands under Play; no icon in the app has to be guessed. */
@Composable
fun WordButton(word: String, modifier: Modifier = Modifier, label: String = word, active: Boolean = false, onClick: () -> Unit, mark: @Composable () -> Unit) {
    Column(
        modifier.combinedClickable(onClick = onClick, role = Role.Button, onClickLabel = label).semantics { contentDescription = label }
            .defaultMinSize(minWidth = 72.dp, minHeight = 60.dp).padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) { mark() }
        T(word, Type.meta, color = if (active) G.ink else G.inkDim, maxLines = 1)
    }
}

@Composable
fun WordButton(word: String, icon: ImageVector, modifier: Modifier = Modifier, label: String = word, active: Boolean = false, onClick: () -> Unit) =
    WordButton(word, modifier, label, active, onClick) { Icon(icon, null, Modifier.size(26.dp), tint = if (active) G.accent else G.ink) }

/** One line of plain facts: "2016  2 h 11 min  12  7.7 IMDb". What does not fit is left off whole. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun FactsLine(item: Item, modifier: Modifier = Modifier, watched: Boolean = item.played, center: Boolean = false) {
    val year = item.year ?: item.releaseDate?.take(4)?.toIntOrNull() ?: item.firstAirDate?.take(4)?.toIntOrNull()
    val len = if (item.isSeries && item.seasonCount != null) (if (item.seasonCount == 1) "1 season" else "${item.seasonCount} seasons") else runtimeShort(item.totalSeconds)
    val score = item.allRatings.firstOrNull { it.source == "imdb" }?.let { it.display.ifBlank { it.score.toString() } }
    androidx.compose.foundation.layout.FlowRow(
        modifier, maxLines = 1, verticalArrangement = Arrangement.Center, itemVerticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp, if (center) Alignment.CenterHorizontally else Alignment.Start),
    ) {
        if (year != null) T("$year", Type.fact, maxLines = 1)
        if (len.isNotEmpty()) T(len, Type.fact, maxLines = 1)
        item.contentRating?.takeIf { it.isNotBlank() }?.let { T(it, Type.fact, maxLines = 1) }
        if (score != null) Row { T(score, Type.fact, color = G.ink, weight = FontWeight.Bold, maxLines = 1); T(" IMDb", Type.fact, maxLines = 1) }
        if (watched) Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Filled.Check, null, Modifier.size(15.dp), tint = G.good); Gap(w = 4.dp); T("Watched", Type.fact, color = G.ink, maxLines = 1) }
        (item.overlay?.resolution ?: item.versions.firstOrNull()?.resolution)?.let(::resolutionBadge)?.let { T(it, Type.fact, maxLines = 1) }
    }
}

@Composable
fun ProgressLine(fraction: Float, modifier: Modifier = Modifier, height: Dp = 3.dp, track: Color = Color(0x4DFFFFFF)) {
    Box(modifier.height(height).clip(RoundedCornerShape(height)).background(track)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).background(G.accentLine))
    }
}

/** A small outlined label for quality and rating facts: 4K, HDR, Atmos, 15. */
@Composable
fun Badge(text: String, modifier: Modifier = Modifier) {
    Box(modifier.border(1.dp, Color(0x80F5F5F2), RoundedCornerShape(3.dp)).padding(horizontal = 5.dp, vertical = 0.dp)) {
        T(text, Type.caption, color = G.inkDim, weight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** A title's score on its artwork: "8.3" or "93%" in a dark tab. */
@Composable
fun ScoreMark(text: String, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(3.dp)).background(Color(0xE6101012)).padding(horizontal = 5.dp, vertical = 1.dp)) {
        T(text, Type.caption, color = Color.White, weight = FontWeight.Bold, maxLines = 1)
    }
}

/** What a card shouts about, in the order that matters most. */
enum class Callout(val short: String) {
    NewSeries("New Series"), NewSeason("New Season"), NewEpisode("New Episode"), Finale("Season Finale"), Added("Just Added"),
}

fun calloutOf(item: Item, day: LocalDate = today()): Callout? {
    val b = item.badges
    return when {
        "series_premiere" in b -> Callout.NewSeries
        "season_premiere" in b -> Callout.NewSeason
        "finale" in b -> Callout.Finale
        "new_episode" in b || "returning" in b -> Callout.NewEpisode
        "new" in b -> Callout.Added
        item.addedAt != null && runCatching { LocalDate.parse(item.addedAt!!.take(10)).daysUntil(day) in 0..10 }.getOrDefault(false) -> Callout.Added
        else -> null
    }
}

@Composable
fun CalloutStrip(c: Callout, modifier: Modifier) {
    Box(modifier.padding(5.dp).clip(RoundedCornerShape(3.dp)).background(if (c == Callout.Added) Color(0xE6F5F5F2) else G.accent).padding(horizontal = 5.dp, vertical = 1.dp)) {
        T(c.short, Type.caption, color = if (c == Callout.Added) Color.Black else G.onAccent, weight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
fun TopTenMark(modifier: Modifier) {
    Column(
        modifier.padding(5.dp).size(22.dp, 27.dp).clip(RoundedCornerShape(2.dp)).background(G.accent),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        T("TOP", Type.caption.copy(lineHeight = 9.sp), color = G.onAccent, size = 8.sp, weight = FontWeight.Black)
        T("10", Type.caption.copy(lineHeight = 13.sp), color = G.onAccent, size = 13.sp, weight = FontWeight.Black)
    }
}

/** A quiet dark disc for a tick: the accent is for what is new and for progress. */
@Composable
fun CornerMark(modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.padding(5.dp).size(20.dp).clip(CircleShape).background(Color(0xCC0F0F10)).border(1.dp, Color(0x66FFFFFF), CircleShape), contentAlignment = Alignment.Center, content = content)
}

@Composable
fun Tick(modifier: Modifier) = CornerMark(modifier) { Icon(Icons.Filled.Check, null, Modifier.size(12.dp), tint = Color.White) }

/** Episodes not yet watched on a series not finished. Null on films, finished series and when Silo sends no count. */
fun episodesLeft(item: Item): Int? = app.aurora.silo.discover.LibraryTabs.unwatchedCount(item)

/** The count of unwatched episodes in a poster's corner: a green disc with the number. */
@Composable
fun LeftMark(left: Int, modifier: Modifier) {
    val label = if (left > 999) "999+" else left.toString()
    Box(
        modifier.padding(5.dp).defaultMinSize(minWidth = 22.dp, minHeight = 22.dp).clip(RoundedCornerShape(11.dp)).background(UNWATCHED_GREEN)
            .padding(horizontal = if (label.length > 2) 5.dp else 3.dp),
        contentAlignment = Alignment.Center,
    ) { T(label, Type.caption, color = Color.White, weight = FontWeight.Bold, maxLines = 1) }
}

val UNWATCHED_GREEN = Color(0xFF2E9E4F)

/** A card's name for screen readers: title, episode, rank and progress. */
fun spokenTitle(item: Item, rank: Int?): String = buildList {
    if (item.isEpisode) { item.seriesTitle?.let(::add); item.episodeLabel?.let(::add) }
    add(item.title)
    item.year?.let { add(it.toString()) }
    if (rank != null) add("Number $rank in the Top 10")
    episodesLeft(item)?.let { add(if (it == 1) "1 unwatched episode" else "$it unwatched episodes") }
    if (item.resumeSeconds > 0 && item.totalSeconds > 0) add("${(item.resumeSeconds * 100 / item.totalSeconds).toInt()}% watched")
}.joinToString(", ")

// ---------------------------------------------------------------- ratings

/** Colour for a 0 to 100 score: green, amber or red, the way review sites band them. */
fun scoreColor(r: ExternalRating): Color {
    val s = r.score
    return if (r.source == "metacritic") when { s >= 61 -> G.good; s >= 40 -> G.fair; else -> G.poor }
    else when { s >= 75 -> G.good; s >= 60 -> G.fair; else -> G.poor }
}

private val SOURCES = listOf(
    Triple("imdb", "IMDb", "IMDb"),
    Triple("rt_critic", "Critics", "Tomatometer"),
    Triple("rt_audience", "Audience", "Popcornmeter"),
    Triple("metacritic", "Metacritic", "Metacritic"),
    Triple("letterboxd", "Letterboxd", "Letterboxd"),
    Triple("trakt", "Trakt", "Trakt"),
    Triple("tmdb", "TMDB", "TMDB"),
)

/** Outside scores as plain marks: a coloured value and the source's name. No third-party logos. TMDB only when nothing else is known. */
@Composable
fun RatingsStrip(item: Item, modifier: Modifier = Modifier, full: Boolean = false, max: Int = 4) {
    val all = item.allRatings
    val known = SOURCES.mapNotNull { (src, short, long) -> all.firstOrNull { it.source == src }?.let { Triple(it, short, long) } }
    val shown = (if (known.size > 1) known.filter { it.first.source != "tmdb" } else known).take(max)
    if (shown.isEmpty()) return
    // A score with no room for its value and the start of its name is left out, rather than cut to a line.
    Layout({ shown.forEach { (r, short, long) -> RatingMark(r, if (full) long else short) } }, modifier) { marks, limits ->
        val gap = 12.dp.roundToPx()
        val least = 64.sp.roundToPx()
        var x = 0
        val fits = buildList {
            for (m in marks) {
                val left = if (limits.hasBoundedWidth) limits.maxWidth - x else Constraints.Infinity
                if (isNotEmpty() && left < least) break
                val p = m.measure(Constraints(maxWidth = left))
                add(x to p); x += p.width + gap
            }
        }
        val high = fits.maxOf { it.second.height }
        layout(limits.constrainWidth(x - gap), limits.constrainHeight(high)) { fits.forEach { (at, p) -> p.placeRelative(at, (high - p.height) / 2) } }
    }
}

@Composable
private fun RatingMark(r: ExternalRating, label: String) {
    val c = scoreColor(r)
    val value = r.display.ifBlank { r.score.toInt().toString() }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        when (r.source) {
            "metacritic" -> Box(Modifier.size(20.dp).clip(RoundedCornerShape(3.dp)).background(c), contentAlignment = Alignment.Center) {
                T(value, Type.caption, color = Color.Black, weight = FontWeight.Black)
            }
            "imdb" -> Box(Modifier.clip(RoundedCornerShape(3.dp)).border(1.dp, c, RoundedCornerShape(3.dp)).padding(horizontal = 4.dp, vertical = 0.dp)) {
                T(value, Type.label, color = c, weight = FontWeight.ExtraBold)
            }
            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(c))
                T(" $value", Type.label, color = G.ink, weight = FontWeight.Bold)
            }
        }
        T(label, Type.caption, color = G.inkDim, maxLines = 1)
    }
}

/** "Science Fiction · Mystery · Mind-bending": real genres first, then the moods from keywords. */
fun moodLine(item: Item, max: Int = 4): String =
    (item.genres.take(3) + item.keywords.filter { it.length in 4..18 && it != "franchise" }.take(2).map { k -> k.split(' ').joinToString(" ") { it.replaceFirstChar(Char::uppercase) } })
        .distinctBy { it.lowercase() }.take(max).joinToString("  ·  ")

// ---------------------------------------------------------------- facts

fun runtimeShort(seconds: Double): String {
    if (seconds <= 0) return ""
    val m = (seconds / 60).roundToInt()
    return if (m < 60) "$m min" else if (m % 60 == 0) "${m / 60} h" else "${m / 60} h ${m % 60} min"
}

fun remainingText(item: Item): String? {
    val left = item.totalSeconds - item.resumeSeconds
    if (item.progress == null || left <= 0) return null
    val m = (left / 60).roundToInt().coerceAtLeast(1)
    return if (m < 60) "$m min left" else if (m % 60 == 0) "${m / 60} h left" else "${m / 60} h ${m % 60} min left"
}

private fun nowTime() = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).time

/** "Ends 23:10" for a film or episode not yet begun. */
fun endsText(item: Item): String? =
    if (item.isSeries || item.totalSeconds <= 0 || item.progress != null) null else ShowTimes.endsAt(nowTime(), item.totalSeconds)

/** "23 min left, ends 21:47" for a title in progress. */
fun remainingEnds(item: Item): String? =
    remainingText(item)?.let { "$it, " + ShowTimes.endsAt(nowTime(), item.totalSeconds - item.resumeSeconds).replaceFirstChar { c -> c.lowercase() } }

/** "4K" or "HD" for a file's resolution as Silo writes it. */
fun resolutionBadge(r: String): String? = when {
    r.contains("2160") || r.contains("4k", true) || r.contains("uhd", true) -> "4K"
    r.contains("1080") || r.contains("720") || r.contains("hd", true) -> "HD"
    else -> null
}

/** Year, age rating, length and picture badges: the line under every title. */
@Composable
fun MetaLine(item: Item, modifier: Modifier = Modifier, ends: Boolean = false) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (item.isEpisode) {
            item.episodeLabel?.let { T(it, Type.meta, color = G.ink) }
            T(item.title, Type.meta, color = G.ink, maxLines = 1)
        } else {
            (item.year ?: item.releaseDate?.take(4)?.toIntOrNull() ?: item.firstAirDate?.take(4)?.toIntOrNull())?.let { T("$it", Type.meta) }
            item.contentRating?.takeIf { it.isNotBlank() }?.let { Badge(it) }
            val len = if (item.isSeries && item.seasonCount != null) (if (item.seasonCount == 1) "1 Season" else "${item.seasonCount} Seasons") else runtimeShort(item.totalSeconds)
            if (len.isNotEmpty()) T(len, Type.meta)
        }
        (item.overlay?.resolution ?: item.versions.firstOrNull()?.resolution)?.let(::resolutionBadge)?.let { Badge(it) }
        item.overlay?.hdr?.let { Badge(if (it.contains("dolby", true) || it.contains("dv", true)) "Dolby Vision" else "HDR") }
        if (ends) endsText(item)?.let { T(it, Type.meta, color = G.muted, maxLines = 1) }
    }
}

/** Title logo when the server has one, else the title set large. */
@Composable
fun TitleArt(item: Item, imageUrl: (String?) -> String?, modifier: Modifier = Modifier, maxWidth: Dp = 280.dp, height: Dp = 72.dp, center: Boolean = false) {
    val logo = item.logoUrl
    val name = if (item.isEpisode) item.seriesTitle ?: item.title else item.title
    if (logo != null) {
        Art(imageUrl(logo), name, modifier.widthIn(max = maxWidth).fillMaxWidth().height(height), scale = ContentScale.Fit,
            alignment = if (center) Alignment.BottomCenter else Alignment.BottomStart, placeholder = Color.Transparent, logo = true)
    } else {
        Box(modifier.widthIn(max = maxWidth + 80.dp).height(height), contentAlignment = if (center) Alignment.BottomCenter else Alignment.BottomStart) {
            val long = name.length > 16
            val size = if (long) (height.value / 2.2f).coerceIn(13f, 34f) else (height.value / 1.15f).coerceIn(14f, 34f)
            T(name, Type.display.copy(fontSize = size.sp, lineHeight = (size * 1.05f).sp), maxLines = if (long) 2 else 1, shadow = true,
                align = if (center) androidx.compose.ui.text.style.TextAlign.Center else null)
        }
    }
}

/** A header for a row: its name, and "See all" when it goes on. */
@Composable
fun RowHead(title: String, modifier: Modifier = Modifier, onSeeAll: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(horizontal = G.gutter), verticalAlignment = Alignment.CenterVertically) {
        T(title, Type.lead, Modifier.weight(1f), maxLines = 1)
        if (onSeeAll != null) Box(Modifier.heightIn(min = 48.dp).combinedClickable(onClick = onSeeAll, role = Role.Button).semantics { contentDescription = "See all, $title" }.padding(start = 12.dp), contentAlignment = Alignment.Center) { T("See all", Type.label, color = G.accent) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
fun Modifier.tap(label: String, onHold: (() -> Unit)?, onTap: () -> Unit): Modifier =
    combinedClickable(onClick = onTap, onLongClick = onHold, onClickLabel = "Open", onLongClickLabel = if (onHold != null) "More" else null)
        .semantics { contentDescription = label; role = Role.Button }

@Composable
fun Gap(w: Dp = 0.dp, h: Dp = 0.dp) = Box(Modifier.size(w, h))

internal fun Modifier.cardWidth(w: Dp) = width(w)
