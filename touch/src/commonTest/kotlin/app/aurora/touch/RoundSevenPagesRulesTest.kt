package app.aurora.touch

import app.aurora.silo.CalendarDay
import app.aurora.silo.CalendarEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The rules of round seven's pages that need no screen. */
class RoundSevenPagesRulesTest {
    @Test fun aRowOfBadgesEndsWhole() {
        // Sixteen badges: four rows of four on a phone, two of eight on a tablet.
        assertEquals(4, badgeColumns(16, 4)); assertEquals(8, badgeColumns(16, 8)); assertEquals(2, badgeColumns(16, 3))
        // Seventeen fit nothing: the fewest gaps win, and the wider set where two are equal.
        for (n in 1..24) for (most in 2..8) assertTrue(badgeColumns(n, most) in maxOf(2, most - 2)..most)
        assertEquals(6, badgeColumns(18, 6))
    }

    @Test fun aFigureRunsAcrossThePage() {
        // 200 px wide in 84 sp, in a room of 400: twice the size, as long as the page is high enough for it.
        assertEquals(168f, figureSp(200f, 400f, 1_000f, 1f)); assertEquals(120f, figureSp(200f, 400f, 120f, 1f))
        assertEquals(60f, figureSp(200f, 400f, 120f, 2f))
    }

    @Test fun aSmallCastGrows() {
        assertEquals(80, castFace(3, 411)); assertEquals(80, castFace(16, 1280)); assertEquals(160, castFace(3, 1280))
        val seven = castFace(7, 1280); assertTrue(seven in 100..160); assertTrue(7 * (seven + 16) + 6 * 16 <= 1280 - 32)
    }

    @Test fun theNextArrivalIsNotSaidTwice() {
        fun e(t: String, seen: Boolean = false) = CalendarEvent(contentId = t, title = t, watched = seen)
        val days = listOf(CalendarDay("2026-12-27", listOf(e("c"))), CalendarDay("2026-12-25", listOf(e("a", seen = true), e("b"))), CalendarDay("2026-12-26", emptyList()))
        val (date, next, rest) = nextAndRest(days)!!
        assertEquals("2026-12-25", date); assertEquals("b", next.title)
        assertEquals(listOf("a", "c"), rest.flatMap { it.items }.map { it.title }); assertEquals(listOf("2026-12-25", "2026-12-27"), rest.map { it.date })
        assertNull(nextAndRest(listOf(CalendarDay("2026-12-26", emptyList()))))
    }

    @Test fun kidsModeAnswersToTheWordsOfAParent() {
        for (q in listOf("child", "children", "lock", "family")) assertEquals("Kids mode", SettingsPages.search(q).first().title, q)
        val people = SettingsPages.all.filter { it.section == SettingsSection.People }
        assertEquals("Profiles and kids", SettingsSection.People.title); assertEquals("Kids mode", people.first().title)
        assertEquals("simple", SettingsPages.search("grandparents").single().page)
    }
}
