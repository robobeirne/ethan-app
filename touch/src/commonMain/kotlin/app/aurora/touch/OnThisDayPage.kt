package app.aurora.touch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.silo.MONTHS
import app.aurora.silo.SectionSetting
import app.aurora.silo.lounge.Almanac
import app.aurora.silo.lounge.DayBook
import app.aurora.silo.lounge.OnThisDay
import app.aurora.silo.lounge.OwnPlace
import app.aurora.touch.design.G
import app.aurora.touch.design.Icons
import app.aurora.touch.design.T
import app.aurora.touch.design.Type

private val DayOrange = Color(0xFFF2994A)
private val DAY_NAMES = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
private val MONTH_NAMES = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

/**
 * Home's rows with "On this day" among them, on a day that has something and while the profile
 * keeps the row. The day's book is made behind Home, once a day, and the row stands where Home's
 * rows sheet last put it.
 */
@Composable
internal fun withOnThisDay(sections: List<HomeSection>): List<HomeSection> {
    val env = LocalEnv.current
    val on = LoungeTwo.dayRow(env) && !LoungeTwo.dayHidden(env)
    val after = LoungeTwo.dayAfter(env)
    val book = if (!on) null else (rememberLoad(LoungeTwo.key(env), Almanac.today) { LoungeTwo.day(env) }.state as? Load.Done)?.value ?: LoungeTwo.dayNow(env)
    return remember(sections, book, after) { book?.let(OnThisDay::row)?.let { OwnPlace.place(sections, it, after) } ?: sections }
}

/**
 * The server's rows for Home's rows sheet, with "On this day" among them so it is hidden and moved
 * as they are. With the setting off the sheet is as it was before: the row is not listed at all.
 */
internal fun ownRowIn(env: TouchEnv, rows: List<SectionSetting>): List<SectionSetting> =
    if (!LoungeTwo.dayRow(env)) rows else OwnPlace.join(rows, OnThisDay.ROW, OnThisDay.LABEL, LoungeTwo.dayAfter(env), hidden = LoungeTwo.dayHidden(env))

/** What the sheet hands back: this device keeps where "On this day" stands and whether it shows, and the server's own rows go on to the server. */
internal fun ownRowOut(env: TouchEnv, rows: List<SectionSetting>): List<SectionSetting> {
    val split = OwnPlace.split(rows, OnThisDay.ROW)
    if (split.present) { LoungeTwo.setDayAfter(env, split.after); LoungeTwo.setDayHidden(env, split.hidden) }
    return split.server
}

/** The one line the Lounge's tile says: today's lead anniversary. */
@Composable
internal fun onThisDayTileLine(): String {
    val env = LocalEnv.current
    val book = (rememberLoad(LoungeTwo.key(env), Almanac.today) { LoungeTwo.day(env) }.state as? Load.Done)?.value
    return OnThisDay.line(book)
}

private class DayCard(val item: Item, val under: String)
private class DayShelf(val title: String, val cards: List<DayCard>)

/** The page's rows: the lead anniversary's year under its own heading, the day's other years, what was watched, then the week. */
private fun dayShelves(book: DayBook): List<DayShelf> = buildList {
    val lead = book.released.firstOrNull()
    if (lead != null) {
        val (same, rest) = book.released.partition { it.years == lead.years }
        add(DayShelf(OnThisDay.heading(lead.years), same.map { DayCard(it.item, "${it.on.day} ${MONTHS[it.on.month.ordinal]} ${it.on.year - it.years}") }))
        if (rest.isNotEmpty()) add(DayShelf("Also released on this day", rest.map { DayCard(it.item, OnThisDay.ago(it.years)) }))
    }
    val first = book.watched.firstOrNull()
    if (first != null) {
        val (same, rest) = book.watched.partition { it.years == first.years }
        add(DayShelf(OnThisDay.memoryHeading(first), same.map { DayCard(it.item, "${it.at.day} ${MONTHS[it.at.month.ordinal]} ${it.at.year}") }))
        if (rest.isNotEmpty()) add(DayShelf("On this day in other years you watched", rest.map { DayCard(it.item, OnThisDay.ago(it.years)) }))
    }
    if (book.week.isNotEmpty()) add(DayShelf(if (book.quietDay) "Anniversaries this week" else "Also this week", book.week.map { DayCard(it.item, "${OnThisDay.dayName(it.on)}, ${OnThisDay.ago(it.years).replaceFirstChar { c -> c.lowercase() }}") }))
}

/**
 * On this day: the shelf's films and series that came out on today's date in earlier years, the
 * round years first; what the profile watched on this date; and the rest of this week's
 * anniversaries. Home's row shows the first of these; this page shows all of it.
 */
@Composable
internal fun OnThisDayPage(width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val load = rememberLoad(LoungeTwo.key(env), Almanac.today) { LoungeTwo.day(env, whole = true) }
    val book = (load.state as? Load.Done)?.value
    val day = Almanac.today
    TwoPage("On this day", "${DAY_NAMES[day.dayOfWeek.ordinal]} ${day.day} ${MONTH_NAMES[day.month.ordinal]}" + if (book != null && !book.empty && book.quietDay) ". Nothing fell on today itself, so here is the week." else ".", DayOrange) {
        TwoAnswer(load) { b ->
            if (b.empty) { EmptyNote("A quiet day", "Nothing on your shelf came out on ${b.today.day} ${MONTH_NAMES[b.today.month.ordinal]} or in the days around it, and nothing was watched on it in earlier years.", icon = Icons.calendar); return@TwoAnswer }
            val shelves = remember(b) { dayShelves(b) }
            val card = if (app.aurora.touch.design.LocalRoomy.current) 150.dp else if (isWide(width)) 132.dp else 112.dp
            shelves.forEachIndexed { s, shelf ->
                T(shelf.title, Type.lead, Modifier.padding(top = if (s == 0) 0.dp else 16.dp, bottom = 8.dp).semantics { heading() })
                LazyRow(horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                    items(shelf.cards, key = { "$s:${it.item.id}" }) { c ->
                        PosterCard(c.item, env.catalog, Modifier.width(card), line = c.under) { nav.open(Page.Title(c.item.detailTarget, c.item.title)) }
                    }
                }
            }
        }
    }
}
