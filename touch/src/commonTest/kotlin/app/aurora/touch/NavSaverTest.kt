package app.aurora.touch

import androidx.compose.runtime.saveable.SaverScope
import app.aurora.touch.library.BrowseFilter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NavSaverTest {
    private val scope = SaverScope { true }

    private fun Nav.kept(gate: Gate): Nav {
        val saver = Nav.saver { gate }
        val text = with(saver) { scope.save(this@kept) }!!
        return saver.restore(text)!!
    }

    @Test fun theTabAndOpenPagesComeBackAfterTheProcessEnds() {
        val nav = Nav(Gate.Library).apply {
            tab = Tab.Series
            open(Page.Title("t1", "Test Pattern"))
            open(Page.Browse(BrowseFilter(type = "series", genre = "Drama", decade = 2020, minImdb = 7.5, flip = true)))
            open(Page.ComingUp)
            open(Page.Provider(app.aurora.silo.discover.Provider("Netflix", 0xFFB20710, listOf("Netflix"), listOf("Netflix Studios"), 41)))
            open(Page.Settings())
        }
        val back = nav.kept(Gate.Library)
        assertEquals(Gate.Library, back.gate)
        assertEquals(Tab.Series, back.tab)
        assertEquals(nav.pages.toList(), back.pages.toList())
    }

    @Test fun aSignedOutAppStartsAtSignInWithNoPages() {
        val nav = Nav(Gate.Library).apply { tab = Tab.Films; open(Page.Title("t1", "Test Pattern")) }
        val back = nav.kept(Gate.SignIn)
        assertEquals(Gate.SignIn, back.gate)
        assertEquals(Tab.Home, back.tab)
        assertTrue(back.pages.isEmpty())
    }
}
