package app.aurora.touch.design

import androidx.compose.ui.semantics.text
import org.jetbrains.compose.resources.decodeToImageBitmap
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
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

/** The ground of every quiet button in the app, with a word or an icon alone, in the shape [shape]. */
@Composable
fun Modifier.quiet(shape: androidx.compose.ui.graphics.Shape = G.pill, on: Boolean = false): Modifier {
    val edge = G.quietEdge
    return clip(shape).background(G.quiet(on)).then(if (edge == null) Modifier else Modifier.border(1.dp, edge, shape))
}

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
    val fg = if (primary) G.onMain else G.ink
    Row(
        modifier.combinedClickable(onClick = onClick, role = Role.Button, onClickLabel = label ?: text)
            .semantics { (label ?: text)?.let { contentDescription = it } }
            .then(if (primary) Modifier.clip(G.pill).background(G.main) else Modifier.quiet(on = active))
            .heightIn(min = 48.dp).padding(horizontal = if (text == null) 12.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(20.dp), tint = fg)
        else if (active) Icon(Icons.check, null, Modifier.size(16.dp), tint = fg)
        if (text != null) T(text, Type.title, color = fg, maxLines = 1)
    }
}

/**
 * The one button a page is about: filled, full width. [text] says what happens and how much is
 * left, so no second line has to.
 */
@Composable
fun PlayPill(text: String, modifier: Modifier = Modifier, icon: ImageVector = Icons.play, /** True for the one that Home's big picture and the film's page share. */ twin: Boolean = false, onClick: () -> Unit) {
    val ink = G.onMain
    val says: @Composable () -> Unit = {
        Icon(icon, null, Modifier.size(22.dp), tint = ink)
        Gap(w = 8.dp)
        T(text, Type.title, color = ink, maxLines = 2, align = androidx.compose.ui.text.style.TextAlign.Center)
    }
    Row(
        (if (twin) modifier.twin(Twin.Play, G.main) { Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) { says() } } else modifier).combinedClickable(onClick = onClick, role = Role.Button, onClickLabel = text).semantics { contentDescription = text }
            .clip(G.pill).background(G.main).heightIn(min = 52.dp).padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) { says() }
}

/** An icon over its word, both from the left edge of the place it is given. A row of four stands under Play; no icon in the app has to be guessed. */
@Composable
fun WordButton(word: String, modifier: Modifier = Modifier, label: String = word, active: Boolean = false, onClick: () -> Unit, mark: @Composable () -> Unit) {
    Column(
        modifier.combinedClickable(onClick = onClick, role = Role.Button, onClickLabel = label).semantics { contentDescription = label }
            .defaultMinSize(minHeight = 60.dp).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        // An icon keeps some air in its own box: moved by that much, what is seen of it stands on the edge its word stands on.
        Box(Modifier.offset(x = (-3).dp).size(28.dp), contentAlignment = Alignment.Center) { mark() }
        // Who sets a row of these measures the words first and takes a second row when they need one: none is cut, and none touches the next.
        T(word, Type.meta, Modifier.wrapContentWidth(Alignment.Start, unbounded = true), color = if (active) G.ink else G.inkDim, maxLines = 1)
    }
}

@Composable
fun WordButton(word: String, icon: ImageVector, modifier: Modifier = Modifier, label: String = word, active: Boolean = false, onClick: () -> Unit) =
    WordButton(word, modifier, label, active, onClick) { Icon(icon, null, Modifier.size(26.dp), tint = G.ink) }

/** One line of plain facts: "2016  2 h 11 min  12  7.7 IMDb". What does not fit is left off whole. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun FactsLine(item: Item, modifier: Modifier = Modifier, watched: Boolean = item.played, center: Boolean = false, lead: String? = null, /** One fact more, after the others. */ end: String? = null) {
    val year = item.year ?: item.releaseDate?.take(4)?.toIntOrNull() ?: item.firstAirDate?.take(4)?.toIntOrNull()
    val len = if (item.isSeries && item.seasonCount != null) (if (item.seasonCount == 1) "1 season" else "${item.seasonCount} seasons") else runtimeShort(item.totalSeconds)
    val score = item.allRatings.firstOrNull { it.source == "imdb" }?.let { it.display.ifBlank { it.score.toString() } }
    androidx.compose.foundation.layout.FlowRow(
        // With large letters the facts take a second line; none is left out.
        modifier, maxLines = if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.3f) 2 else 1, verticalArrangement = Arrangement.Center, itemVerticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp, if (center) Alignment.CenterHorizontally else Alignment.Start),
    ) {
        if (lead != null) T(lead, Type.fact, color = G.ink, weight = FontWeight.SemiBold, maxLines = 1)
        if (year != null) T("$year", Type.fact, maxLines = 1)
        if (len.isNotEmpty()) T(len, Type.fact, maxLines = 1)
        item.contentRating?.takeIf { it.isNotBlank() }?.let { T(it, Type.fact, maxLines = 1) }
        val sharp = (item.overlay?.resolution ?: item.versions.firstOrNull()?.resolution)?.let(::resolutionBadge)
        val rated: @Composable () -> Unit = { if (score != null) Row { T(score, Type.fact, color = G.ink, weight = FontWeight.Bold, maxLines = 1); T(" IMDb", Type.fact, maxLines = 1) } }
        // Where large letters take two lines the last two facts go to the second together: "4K" alone on a line reads as a fault.
        val paired = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.3f && score != null && sharp != null && !watched
        if (paired) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { rated(); T(sharp!!, Type.fact, maxLines = 1) } else rated()
        if (watched) Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.check, null, Modifier.size(15.dp), tint = G.good); Gap(w = 4.dp); T("Watched", Type.fact, color = G.ink, maxLines = 1) }
        if (!paired) sharp?.let { T(it, Type.fact, maxLines = 1) }
        if (end != null) T(end, Type.fact, maxLines = 1)
    }
}

@Composable
fun ProgressLine(fraction: Float, modifier: Modifier = Modifier, height: Dp = 4.dp, onArt: Boolean = true) {
    Box(modifier.height(height).clip(G.pill).background(if (onArt) Color(0x66FFFFFF) else G.fill(0.2f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).clip(G.pill).background(if (G.bare) G.red else if (onArt) Color.White else G.ink))
    }
}

/** A small outlined label for quality and rating facts: 4K, HDR, Atmos, 15. */
@Composable
fun Badge(text: String, modifier: Modifier = Modifier) {
    Box(modifier.border(1.dp, G.ink.copy(alpha = 0.4f), RoundedCornerShape(G.rSmall)).padding(horizontal = 4.dp, vertical = 0.dp)) {
        T(text, Type.caption, color = G.inkDim, weight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** A title's score on its artwork: "8.3" or "93%" in a dark tab. */
@Composable
fun ScoreMark(text: String, modifier: Modifier) {
    Box(modifier.heightIn(min = 24.dp).clip(G.pill).background(MarkGround).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
        T(text, Type.caption, color = Color.White, weight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** What a card shouts about, in the order that matters most. */
enum class Callout(val short: String, val brief: String = "New") {
    NewSeries("New series"), NewSeason("New season"), NewEpisode("New episode"), Finale("Season finale", "Finale"), Added("Just added"),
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
fun CalloutStrip(c: Callout, modifier: Modifier, brief: Boolean = false) {
    WordMark(if (brief) listOf(c.brief) else listOf(c.short, c.brief), modifier)
}

/** A mark of words: the first of [says] that stands whole on its card. Where none does there is no mark: half a word says nothing. */
@Composable
private fun WordMark(says: List<String>, modifier: Modifier) = androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
    val style = Type.caption.copy(fontWeight = FontWeight.SemiBold)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    // Its air inside and outside, on both sides.
    val room = constraints.maxWidth - with(androidx.compose.ui.platform.LocalDensity.current) { 32.dp.roundToPx() }
    says.firstOrNull { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width <= room }?.let { word -> Mark(Modifier) { T(word, style, color = Color.White, maxLines = 1) } }
}

@Composable
fun TopTenMark(modifier: Modifier) {
    WordMark(listOf("Top 10"), modifier)
}

/** The colours a profile's face may wear, each deep enough for a white letter. */
private val faces = listOf(0xFFB93A1E, 0xFF0E7C7B, 0xFF9A5B00, 0xFF7D5BA6, 0xFF2B7A57, 0xFF2A6FA8).map { Color(it) }

/** A profile's face: the drawn one it chose on this device, or its letter on its own colour, the same on every page, so people know themselves at a glance. Square in a look with square corners. */
@Composable
fun Face(name: String?, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier, id: String? = app.aurora.touch.LocalEnv.current.store.profile?.id) {
    val drawn = app.aurora.touch.Prefs.faces[id]
    val n = name.orEmpty()
    val style = when { size >= 80.dp -> Type.display; size >= 52.dp -> Type.headline; else -> Type.title }
    // A ring in the look's own colour, so a face belongs to the room and never sinks into its ground.
    val ring = if (G.bare || G.mono || G.scene == app.aurora.silo.look.Scene.Aurora) Modifier else Modifier.border(if (size >= 80.dp) 4.dp else 2.dp, if (G.light) G.accent else androidx.compose.ui.graphics.lerp(G.accent, Color.White, 0.25f), G.pill)
    // Black and white has no colour to give a face: there it is the letter that is cut out of white.
    val plate = if (G.mono) G.ink else if (G.bare) G.surfaceHi else G.tone(faces[(n.hashCode() and 0x7fffffff) % faces.size]); val red = G.red
    Box(modifier.size(size).clip(G.pill).then(ring).background(plate)
        // Classic's own mark, a red rule, under the letter.
        .then(if (G.bare) Modifier.drawBehind { val t = RULE.dp.toPx(); drawRect(red, Offset(0f, this.size.height - t), Size(this.size.width, t)) } else Modifier), contentAlignment = Alignment.Center) {
        if (drawn != null) Drawn(drawn, Modifier.matchParentSize().clip(G.pill).then(ring))
        else T(n.take(1).uppercase().ifBlank { "?" }, style, color = if (G.mono) G.ground else Color.White, weight = FontWeight.Bold, maxLines = 1)
    }
}

/** The drawn faces, each read once and kept: there are twelve, and they stand on many pages. */
private object FaceArt {
    val kept = androidx.compose.runtime.mutableStateMapOf<String, androidx.compose.ui.graphics.ImageBitmap>()
    suspend fun read(id: String) {
        if (id in kept) return
        val face = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            try { app.aurora.touch.res.Res.readBytes("files/faces/$id.webp").decodeToImageBitmap() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null }
        }
        if (face != null) kept[id] = face
    }
}

/** One of the drawn faces, by its id. Grey in a look in black and white. */
@Composable
fun Drawn(id: String, modifier: Modifier) {
    androidx.compose.runtime.LaunchedEffect(id) { FaceArt.read(id) }
    val grey = G.mono
    FaceArt.kept[id]?.let { face ->
        androidx.compose.foundation.Image(face, null, modifier, contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            colorFilter = if (grey) androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0f) }) else null)
    }
}

private val MarkGround = Color(0xB80F0F12)

/** The one mark a card may wear, always the same: small, dark, white letters, at the picture's top left. */
@Composable
fun Mark(modifier: Modifier, tight: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.padding(8.dp).defaultMinSize(minWidth = 24.dp, minHeight = 24.dp).clip(G.pill).background(MarkGround).padding(horizontal = if (tight) 4.dp else 8.dp), contentAlignment = Alignment.Center, content = content)
}

@Composable
fun Tick(modifier: Modifier) = Mark(modifier, tight = true) { Icon(Icons.check, null, Modifier.size(16.dp), tint = Color.White) }

/** Episodes not yet watched on a series not finished. Null on films, finished series and when Silo sends no count. */
fun episodesLeft(item: Item): Int? = app.aurora.silo.discover.LibraryTabs.unwatchedCount(item)

/** The count of unwatched episodes in a poster's corner: "16 left". A bare number there reads as an age. */
@Composable
fun LeftMark(left: Int, modifier: Modifier) {
    val label = (if (left > 999) "999+" else left.toString()) + " left"
    WordMark(listOf(label), modifier)
}

/** A card for screen readers: title, episode and rank, then what its marks show: how far it was watched, what is new, that it is on My List. */
fun spokenTitle(item: Item, rank: Int?): String = buildList {
    val done = app.aurora.touch.Changed.played(item)
    if (item.isEpisode) { item.seriesTitle?.let(::add); item.episodeLabel?.let(::add) }
    add(item.title)
    item.year?.let { add(it.toString()) }
    if (rank != null) add("Number $rank in the Top 10")
    if (!app.aurora.touch.KidsMode.on) calloutOf(item)?.let { add(it.short) }
    app.aurora.touch.Changed.left(item)?.let { add(if (it == 1) "1 episode left" else "$it episodes left") }
    val p = app.aurora.touch.Changed.progress(item)
    if (p != null) add("${(p * 100).toInt()}% watched") else if (done) add("Watched")
    if (app.aurora.touch.Listed.of(item.detailTarget, item.userState?.inWatchlist)) add("On My List")
}.joinToString(", ")

/** The small mark in the middle of a picture that plays when it is tapped. A picture without it opens a page. */
@Composable
fun PlaysMark(modifier: Modifier) = Box(modifier.size(32.dp).background(Color(0x99000000), CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.play, null, Modifier.size(18.dp), tint = Color.White) }

// ---------------------------------------------------------------- ratings

/** Colour for a 0 to 100 score: green, amber or red, the way review sites band them. */
@Composable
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
fun RatingsStrip(item: Item, modifier: Modifier = Modifier, full: Boolean = false, max: Int = 4, wrap: Boolean = false, said: String? = null) {
    // [said]: the source whose score the page gives already, so no number stands there twice.
    val all = item.allRatings.filter { it.source != said }
    val known = SOURCES.mapNotNull { (src, short, long) -> all.firstOrNull { it.source == src }?.let { Triple(it, short, long) } }
    val shown = (if (known.size > 1) known.filter { it.first.source != "tmdb" } else known).take(max)
    if (shown.isEmpty()) return
    // On a page of its own a score that does not fit goes to the next line; on a card it is left out, never cut.
    if (wrap) { androidx.compose.foundation.layout.FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { shown.forEach { (r, short, long) -> RatingMark(r, if (full) long else short) } }; return }
    Layout({ shown.forEach { (r, short, long) -> RatingMark(r, if (full) long else short) } }, modifier) { marks, limits ->
        val gap = 12.dp.roundToPx()
        var x = 0
        val fits = buildList {
            for (m in marks) {
                val left = if (limits.hasBoundedWidth) limits.maxWidth - x else Constraints.Infinity
                val p = m.measure(Constraints(maxWidth = if (isEmpty()) left else Constraints.Infinity))
                if (isNotEmpty() && p.width > left) break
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
    // Every score has one form and one line to stand on: its colour in a dot, the figure in ink, then who says so.
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.alignByBaseline(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(c))
            T(" $value", Type.label, color = G.ink, weight = FontWeight.Bold)
        }
        T(label, Type.caption, Modifier.alignByBaseline(), color = G.inkDim, maxLines = 1)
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

/** True where letters are printed in ink on paper: no shade under them. */
val LocalPrint = androidx.compose.runtime.staticCompositionLocalOf { false }

/** What this draws, in [ink] alone: light letters made for dark pictures, printed on paper. */
fun Modifier.printed(ink: Color?): Modifier = if (ink == null) this else graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent {
    drawContent(); drawRect(ink, blendMode = androidx.compose.ui.graphics.BlendMode.SrcIn)
}

/** Title logo when the server has one, else the title set large. */
@Composable
fun TitleArt(item: Item, imageUrl: (String?) -> String?, modifier: Modifier = Modifier, maxWidth: Dp = 280.dp, height: Dp = 72.dp, center: Boolean = false) =
    TitleLetters(item, imageUrl, modifier.letters { TitleLetters(item, imageUrl, Modifier, maxWidth, height, center) }, maxWidth, height, center)

@Composable
private fun TitleLetters(item: Item, imageUrl: (String?) -> String?, modifier: Modifier, maxWidth: Dp, height: Dp, center: Boolean) {
    val logo = item.logoUrl
    val name = if (item.isEpisode) item.seriesTitle ?: item.title else item.title
    // On paper a film keeps its own letters too, printed in ink: the shape of the lettering says which film it is, on this page as on the next.
    if (logo != null) {
        androidx.compose.runtime.CompositionLocalProvider(LocalPrint provides G.light) {
            Art(imageUrl(logo), name, modifier.widthIn(max = maxWidth).fillMaxWidth().height(height).printed(G.ink.takeIf { G.light }), scale = ContentScale.Fit,
                alignment = if (center) Alignment.BottomCenter else Alignment.BottomStart, placeholder = Color.Transparent, logo = true)
        }
    } else {
        Box(modifier.widthIn(max = maxWidth + 80.dp).height(height), contentAlignment = if (center) Alignment.BottomCenter else Alignment.BottomStart) {
            // The largest step of the scale at which the name stands on two lines at most.
            val style = when { height < 60.dp -> Type.tile; name.length > 16 -> Type.page; else -> Type.display }
            T(name, style, if (center) Modifier else Modifier.onEdge(name, style), maxLines = if (name.length > 16) 2 else 1, shadow = true,
                align = if (center) androidx.compose.ui.text.style.TextAlign.Center else null)
        }
    }
}

/** The name of a film on its own large picture: its own lettering where the server has it, as on Home, else [name] in the app's face. A heading, read out by its name. */
@Composable
fun FilmName(item: Item?, name: String, imageUrl: (String?) -> String?, style: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier, height: Dp = 72.dp, maxWidth: Dp = 280.dp, maxLines: Int = 2) {
    if (item?.logoUrl.isNullOrBlank()) T(name, style, modifier.semantics { heading() }, maxLines = maxLines, shadow = true)
    else Box(modifier.clearAndSetSemantics { heading(); text = androidx.compose.ui.text.AnnotatedString(name) }) { TitleArt(item!!, imageUrl, maxWidth = maxWidth, height = height) }
}

/** A header for a row: its name, and "See all" when it goes on. */
@Composable
fun RowHead(title: String, modifier: Modifier = Modifier, onSeeAll: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(horizontal = G.gutter), verticalAlignment = Alignment.CenterVertically) {
        T(app.aurora.silo.look.RowNames.plain(title), Type.lead, Modifier.weight(1f).semantics { heading() }, maxLines = 2)
        if (onSeeAll != null) Box(Modifier.heightIn(min = 48.dp).combinedClickable(onClick = onSeeAll, role = Role.Button).semantics { contentDescription = "See all, $title" }.padding(start = 12.dp), contentAlignment = Alignment.Center) { T("See all", Type.label, color = G.inkDim) }
    }
}

/** A tap that opens something, with an optional hold. */
fun Modifier.tap(label: String, onHold: (() -> Unit)?, onTap: () -> Unit): Modifier = tap(label, onHold, "Open", onTap)

/** What a finger does to a card. [does] is what a tap brings, in a word, for a screen reader. */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.tap(label: String, onHold: (() -> Unit)?, does: String, onTap: () -> Unit): Modifier =
    combinedClickable(onClick = onTap, onLongClick = onHold, onClickLabel = does, onLongClickLabel = if (onHold != null) "Options" else null)
        .semantics { contentDescription = label; role = Role.Button }

@Composable
fun Gap(w: Dp = 0.dp, h: Dp = 0.dp) = Box(Modifier.size(w, h))

internal fun Modifier.cardWidth(w: Dp) = width(w)
