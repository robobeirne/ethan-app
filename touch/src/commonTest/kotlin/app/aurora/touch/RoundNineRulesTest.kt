package app.aurora.touch

import androidx.compose.runtime.saveable.SaverScope
import app.aurora.silo.Item
import app.aurora.silo.SectionSetting
import app.aurora.silo.Version
import app.aurora.touch.library.BrowseFilter
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Round nine: the way back between tabs, where a new row lands, the languages on offer, and a version kept for its title. */
class RoundNineRulesTest {
    private class Shelf : Keep { val all = HashMap<String, String>(); override fun get(key: String) = all[key]; override fun set(key: String, value: String?) { if (value == null) all.remove(key) else all[key] = value } }

    @AfterTest fun over() = Prefs.chooseForeignApart(true)

    @Test fun backLeadsToTheTabBeforeOnceThenHomeThenOut() {
        val nav = Nav(Gate.Library)
        nav.choose(Tab.Films); nav.choose(Tab.Search)
        assertTrue(nav.back()); assertEquals(Tab.Films, nav.tab)
        assertTrue(nav.back()); assertEquals(Tab.Home, nav.tab)
        assertFalse(nav.back(), "Home is the last")
    }

    @Test fun fromHomeBackIsHomeAndHomeForgetsTheWay() {
        val nav = Nav(Gate.Library)
        nav.choose(Tab.Films); assertTrue(nav.back()); assertEquals(Tab.Home, nav.tab)
        nav.choose(Tab.Films); nav.choose(Tab.Series); nav.choose(Tab.Home); assertFalse(nav.back())
        // The pages over a tab close first.
        nav.choose(Tab.Films); nav.choose(Tab.Series); nav.open(Page.ComingUp)
        nav.back(); assertEquals(Tab.Series, nav.tab); assertTrue(nav.pages.isEmpty())
        nav.back(); assertEquals(Tab.Films, nav.tab)
    }

    @Test fun theWayBackOutlivesTheProcess() {
        val nav = Nav(Gate.Library).apply { choose(Tab.Films); choose(Tab.Search) }
        val saver = Nav.saver { Gate.Library }
        val back = saver.restore(with(saver) { SaverScope { true }.save(nav) }!!)!!
        back.back(); assertEquals(Tab.Films, back.tab)
    }

    private fun row(id: String, type: String = "genre", title: String = id) = SectionSetting(id = id, sectionType = type, title = title)

    @Test fun aNewRowStandsBelowContinueWatching() {
        val rows = listOf(row("a"), row("cw", "continue_watching"), row("b"), row("new"))
        assertEquals(listOf("a", "cw", "new", "b"), newRowFirst(rows, "new").map { it.id })
        assertEquals(listOf("cw", "new", "b"), newRowFirst(listOf(row("cw", "x", "Continue Watching"), row("b"), row("new")), "new").map { it.id })
        assertEquals(listOf("new", "a"), newRowFirst(listOf(row("a"), row("new")), "new").map { it.id }, "with none it is the first")
        assertEquals(listOf("a"), newRowFirst(listOf(row("a")), "new").map { it.id })
    }

    @Test fun everyLanguageIsOfferedAndThoseInUseComeFirst() {
        val all = languagesFor(listOf("nl", "en", "nl"))
        assertEquals(listOf("nl", "en"), all.take(2).map { it.first })
        val names = all.map { it.second }
        for (n in listOf("Greek", "Czech", "Hungarian", "Ukrainian", "Hebrew", "Welsh")) assertTrue(n in names, n)
        assertEquals(names.size, names.toSet().size, "none twice"); assertEquals(all.size, all.map { it.first }.toSet().size)
        assertEquals(names.drop(2).sorted(), names.drop(2))
        assertTrue(all.size > 70)
    }

    @Test fun theVersionPickedIsKeptForItsTitle() {
        val m = VersionMemory(Shelf(), "p1"); val film = Item(id = "m1", type = "movie", title = "Test Pattern", versions = listOf(Version(fileId = "f1"), Version(fileId = "f2")))
        assertNull(m.of(film)); m.put(film, "f2"); assertEquals("f2", m.of(film)); assertNull(m.of(film.copy(id = "m2")))
        assertNull(m.of(film.copy(versions = film.versions.take(1))), "a file that is gone is not asked for")
        m.put(film, null); assertNull(m.of(film))
    }

    @Test fun titlesInOtherLanguagesObeyTheChoice() {
        assertTrue(Prefs.foreignApart, "apart unless asked otherwise")
        Prefs.chooseForeignApart(false); assertFalse(Prefs.foreignApart)
        val all = BrowseFilter(type = "movie").toQuery(foreignApart = Prefs.foreignApart)
        assertEquals(BrowseFilter(type = "movie").toQuery(foreignApart = false), all)
    }

    @Test fun aFilmIsNamedOnTheWayBack() {
        assertEquals("Back to Test Pattern, 1:02", NextEpisode.back(Item(id = "m1", type = "movie", title = "Test Pattern"), "1:02"))
        assertEquals("Back to the last one, 1:02", NextEpisode.back(null, "1:02"))
    }
}
