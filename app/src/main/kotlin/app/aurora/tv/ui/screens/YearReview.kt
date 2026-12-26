package app.aurora.tv.ui.screens

import kotlinx.datetime.toKotlinTimeZone
import kotlinx.datetime.toJavaLocalDate

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.Item
import app.aurora.silo.lounge.YearReview
import app.aurora.silo.lounge.plays
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.components.runtimeText
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Today
import app.aurora.tv.ui.theme.Type
import java.time.DayOfWeek
import java.time.Month
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** One page of the review: its colour, the picture behind it, what a screen reader says, and its drawing. */
private class YearCard(val tint: Color, val art: String?, val spoken: String, val content: @Composable ColumnScope.() -> Unit)

private fun Item.wide(): String? = backdropUrl ?: seriesBackdropUrl
private fun Item.tall(): String? = posterUrl ?: seriesPosterUrl
private fun monthName(m: Int) = Month.of(m).getDisplayName(TextStyle.FULL, Locale.UK)
private fun plural(n: Int, one: String, many: String = one + "s") = if (n == 1) "1 $one" else "$n $many"

/**
 * The profile's year, told in a handful of cards: how much, which genres, which months,
 * which era, three titles to remember and the habits behind them. Left and Right turn the
 * cards; Up and Down change the year. Built from Silo's watch history for this profile.
 */
@Composable
fun YearReviewScreen() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val zone = remember { ZoneId.systemDefault().toKotlinTimeZone() }
    val loader = rememberLoader("year" to Triple(graph.store.profile?.id, graph.demo, graph.homeTick)) { graph.lounge.history() }
    val focus = remember { FocusRequester() }
    val today = Today.date
    Box(Modifier.fillMaxSize().background(G.ground)) {
        // A year is a night sky's worth: stars come out for this page.
        app.aurora.tv.ui.theme.Sky(stars = true)
        when (val l = loader.load) {
            Load.Loading -> Centered { Spinner(36.dp) }
            is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
            is Load.Ready -> {
                val years = remember(l.value) { plays(l.value, zone).map { it.at.year }.toSortedSet() }
                // In January the year just ended is the one to look back on.
                var year by remember { mutableIntStateOf(if (today.monthValue == 1 && (today.year - 1) in years) today.year - 1 else today.year) }
                var at by remember { mutableIntStateOf(0) }
                val review = remember(l.value, year) { YearReview.build(l.value, year, zone) }
                val earlier = years.lastOrNull { it < year }
                val later = years.firstOrNull { it > year } ?: today.year.takeIf { it > year }
                val name = graph.store.profile?.name.orEmpty()
                val cards = remember(review, name) { yearCards(review, name, year == today.year) }
                val i = at.coerceIn(0, cards.lastIndex)
                Box(
                    Modifier.fillMaxSize().focusRequester(focus).focusable()
                        .semantics { contentDescription = cards[i].spoken; liveRegion = LiveRegionMode.Polite }
                        .onKeyEvent { e ->
                            if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                            when (e.key) {
                                Key.DirectionRight -> { if (i < cards.lastIndex) at = i + 1; true }
                                Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { if (i < cards.lastIndex) at = i + 1 else nav.go(Route.Badges); true }
                                Key.DirectionLeft -> { if (i > 0) at = i - 1; true }
                                Key.DirectionUp -> { earlier?.let { year = it; at = 0 }; true }
                                Key.DirectionDown -> { later?.let { year = it; at = 0 }; true }
                                else -> false
                            }
                        },
                ) {
                    Crossfade(year to i, animationSpec = tween(G.slow), label = "year-card") { (_, n) -> cards.getOrNull(n)?.let { CardFrame(it) } }
                    // One segment for each card, as on a story.
                    Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(start = G.safeX, end = G.safeX, top = G.safeTop - 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        cards.indices.forEach { n -> Box(Modifier.weight(1f).height(3.dp).background(if (n <= i) Color.White else G.fill(0.25f), CircleShape)) }
                    }
                    val hint = listOfNotNull(
                        if (i < cards.lastIndex) "Right for more" else "OK for your badges",
                        earlier?.let { "Up for $it" }, later?.let { "Down for $it" }, "Back to leave",
                    ).joinToString("  ·  ")
                    T(hint, Type.caption, Modifier.align(Alignment.BottomEnd).padding(end = G.safeX, bottom = G.safeBottom - 4.dp), color = G.inkDim, shadow = true)
                }
                LaunchedEffect(Unit) { focus.focusSoon() }
            }
        }
    }
}

@Composable
private fun BoxScope.CardFrame(card: YearCard) {
    if (card.art != null) Art(card.art, Modifier.fillMaxSize(), placeholder = G.ground)
    Box(Modifier.fillMaxSize().background(Color(0xD4101012)))
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(card.tint.copy(alpha = 0.5f), Color.Transparent))))
    Column(Modifier.align(Alignment.CenterStart).padding(start = 76.dp, end = 76.dp).fillMaxWidth()) { card.content(this) }
}

@Composable
private fun Kicker(text: String, tint: Color) = T(text, Type.label, color = tint.copy(alpha = 0.55f).compositeOver(Color.White), size = 16.sp)

@Composable
private fun BigStat(number: String, label: String, tint: Color, size: Int = 104) {
    Column {
        MarqueeText(number, size.sp, color = tint.copy(alpha = 0.5f).compositeOver(Color.White), shadow = true)
        T(label, Type.label, color = G.ink)
    }
}

/** Bars across the page, the longest full width: genres and decades. */
@Composable
private fun Bars(rows: List<Pair<String, Int>>, tint: Color) {
    val most = rows.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEachIndexed { n, (label, count) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                T(label, Type.title, Modifier.width(190.dp), maxLines = 1, color = if (n == 0) G.ink else G.inkDim)
                Box(Modifier.width(420.dp * (count.toFloat() / most).coerceAtLeast(0.03f)).height(20.dp).background(if (n == 0) tint else G.fill(0.35f), CircleShape))
                Gap(w = 12.dp)
                T("$count", Type.label)
            }
        }
    }
}

/** Twelve columns, January to December, the busiest lit. */
@Composable
private fun MonthChart(months: List<Int>, tint: Color) {
    val most = months.max().coerceAtLeast(1)
    Row(Modifier.height(150.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
        months.forEachIndexed { m, n ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (n > 0) T("$n", Type.caption, color = G.ink, size = 14.sp)
                Box(Modifier.width(36.dp).height(110.dp * (n.toFloat() / most).coerceAtLeast(0.02f)).background(if (n == most && n > 0) tint else G.fill(0.35f), CircleShape))
                Gap(h = 4.dp)
                T(Month.of(m + 1).getDisplayName(TextStyle.SHORT, Locale.UK).take(3), Type.caption, size = 14.sp)
            }
        }
    }
}

@Composable
private fun Remembered(label: String, item: Item, note: String, tint: Color) {
    Column(Modifier.width(220.dp)) {
        Art(item.tall(), Modifier.size(120.dp, 180.dp).clip(RoundedCornerShape(G.rSmall)))
        Gap(h = 8.dp)
        Kicker(label, tint)
        T(item.title, Type.title, maxLines = 2)
        T(note, Type.caption, color = G.inkDim, maxLines = 1)
    }
}

private val YEAR_TINTS = listOf(0xFFE8473B, 0xFF2D9CDB, 0xFFF2C94C, 0xFF27AE60, 0xFF9B51E0, 0xFFF2994A, 0xFF56CCF2, 0xFFEB5757).map { Color(it) }

/** The cards for one year. A card with nothing to say is left out. */
private fun yearCards(r: YearReview, name: String, running: Boolean): List<YearCard> {
    val whose = if (name.isBlank()) "Your" else app.aurora.silo.look.whose(name)
    if (r.empty) return listOf(YearCard(YEAR_TINTS[0], null, "Nothing watched in ${r.year} yet.") {
        Kicker("$whose year", YEAR_TINTS[0])
        MarqueeText("${r.year}", 150.sp)
        T(if (running) "Nothing watched yet this year. Play something and this page starts to fill." else "Nothing in your watch history for ${r.year}.", Type.title)
    })
    val out = ArrayList<YearCard>()
    fun card(art: String?, spoken: String, content: @Composable ColumnScope.(Color) -> Unit) {
        val tint = YEAR_TINTS[out.size % YEAR_TINTS.size]
        out += YearCard(tint, art, spoken) { content(tint) }
    }
    val span = listOfNotNull(r.first, r.latest.takeIf { it?.id != r.first?.id })

    card(r.latest?.wide(), "$whose ${r.year}. ${plural(r.titles, "title")}.") { tint ->
        Kicker(if (running) "$whose year so far" else "$whose year", tint)
        MarqueeText("${r.year}", 150.sp, shadow = true)
        T(plural(r.titles, "title") + (if (span.size == 2) ", from ${span[0].title} to ${span[1].title}." else "."), Type.title, maxLines = 2)
    }
    card(r.first?.wide(), "${plural(r.films, "film")}, ${r.series} series, ${plural(r.filmHours, "hour")} of film.") { tint ->
        Kicker("The numbers", tint)
        Gap(h = 8.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(64.dp)) {
            BigStat("${r.titles}", if (r.titles == 1) "title" else "titles", tint)
            BigStat("${r.films}", if (r.films == 1) "film" else "films", tint)
            BigStat("${r.series}", "series", tint)
        }
        Gap(h = 16.dp)
        if (r.filmHours > 0) T(plural(r.filmHours, "hour") + " of film" + (if (r.filmHours >= 48) ": ${"%.1f".format(Locale.UK, r.filmHours / 24.0)} days end to end." else "."), Type.title)
    }
    if (r.genres.isNotEmpty()) card(r.best?.wide(), "Your genre of the year: ${r.genres.first().first}.") { tint ->
        Kicker("Your genre of the year", tint)
        MarqueeText(r.genres.first().first, 84.sp, shadow = true)
        Gap(h = 12.dp)
        Bars(r.genres, tint)
    }
    r.busiestMonth?.let { m ->
        val day = r.busiestWeekday?.let { DayOfWeek.of(it).getDisplayName(TextStyle.FULL, Locale.UK) }
        card(r.longest?.wide(), "Your busiest month: ${monthName(m)}, ${plural(r.months[m - 1], "title")}.") { tint ->
            Kicker("Your busiest month", tint)
            MarqueeText(monthName(m), 84.sp, shadow = true)
            Gap(h = 8.dp)
            MonthChart(r.months, tint)
            Gap(h = 12.dp)
            if (day != null) T("${day}s were your day: ${plural(r.weekdays[r.busiestWeekday!! - 1], "title")}.", Type.title)
        }
    }
    if (r.decades.isNotEmpty()) card(r.oldest?.wide(), "Your favourite era: the ${r.decades.first().first}s.") { tint ->
        Kicker("Your favourite era", tint)
        MarqueeText("The ${r.decades.first().first}s", 84.sp, shadow = true)
        Gap(h = 12.dp)
        Bars(r.decades.take(5).sortedByDescending { it.first }.map { "${it.first}s" to it.second }, tint)
        Gap(h = 12.dp)
        r.oldest?.let { T("The oldest thing you watched: ${it.title} (${it.year}).", Type.title, maxLines = 1) }
    }
    val three = listOfNotNull(
        r.first?.let { Triple("First of the year", it, it.year?.toString().orEmpty()) },
        r.longest?.let { Triple("Longest sit", it, runtimeText(it.totalSeconds)) },
        r.best?.let { Triple("Best scored", it, (it.ratingImdb ?: it.ratingTmdb)?.let { s -> "%.1f".format(Locale.UK, s) + " out of 10" }.orEmpty()) },
    ).distinctBy { it.second.id }
    if (three.size >= 2) card(null, "To remember: " + three.joinToString(", ") { "${it.first}, ${it.second.title}" } + ".") { tint ->
        Kicker(if (three.size == 3) "Three to remember" else "Two to remember", tint)
        Gap(h = 12.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) { three.forEach { (label, item, note) -> Remembered(label, item, note, tint) } }
    }
    card(r.latest?.wide(), "${plural(r.activeDays, "day")} with something on" + (if (r.streak > 1) ", ${r.streak} days in a row at best." else ".")) { tint ->
        Kicker("Your habits", tint)
        Gap(h = 8.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(48.dp)) {
            BigStat("${r.activeDays}", if (r.activeDays == 1) "day with something on" else "days with something on", tint, 84)
            if (r.streak > 1) BigStat("${r.streak}", "days in a row", tint, 84)
            BigStat("${r.lateNights}", if (r.lateNights == 1) "late night" else "late nights", tint, 84)
            if (r.countries > 1) BigStat("${r.countries}", "countries", tint, 84)
        }
        Gap(h = 16.dp)
        r.bigDay?.let { (d, n) -> T("Your biggest day: ${d.toJavaLocalDate().format(DateTimeFormatter.ofPattern("d MMMM", Locale.UK))}, ${plural(n, "title")}.", Type.title) }
    }
    card(null, if (running) "${r.year} so far. OK for your badges." else "That was ${r.year}. OK for your badges.") { tint ->
        // A wall of what was watched, newest first.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { r.wall.take(7).forEach { Art(it.tall(), Modifier.size(104.dp, 156.dp).clip(RoundedCornerShape(G.rSmall))) } }
        Gap(h = 16.dp)
        MarqueeText(if (running) "${r.year} so far" else "That was ${r.year}", 84.sp, shadow = true)
        T(plural(r.titles, "title") + " down. See what they earned you.", Type.title)
    }
    return out
}
