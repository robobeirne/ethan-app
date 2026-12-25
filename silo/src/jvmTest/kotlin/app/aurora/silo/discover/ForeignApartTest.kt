package app.aurora.silo.discover

import app.aurora.silo.CatalogQuery
import app.aurora.silo.DemoCatalog
import app.aurora.silo.Item
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ForeignApartTest {
    private fun film(id: String, lang: String?, genres: List<String> = listOf("Action"), country: String = "US") =
        Item(id, type = "movie", title = id, genres = genres, countries = listOf(country), originalLanguage = lang, ratingImdb = 7.0)

    private val lib = (1..4).map { film("en$it", "en") } + (1..4).map { film("ko$it", "ko", country = "KR") } +
        film("none", null) + film("blank", "") + film("silent", "xx") + (1..3).map { film("da$it", "da", genres = listOf("Drama"), country = "DK") }

    @Test fun whoCountsAsForeign() {
        assertTrue(film("a", "ko").isForeign)
        assertTrue(film("a", "FR").isForeign)
        assertFalse(film("a", "en").isForeign)
        assertFalse(film("a", null).isForeign)
        assertFalse(film("a", "").isForeign)
        assertFalse(film("a", "xx").isForeign)
        // No language on record: the country decides. A Korean series with its language missing is foreign.
        assertTrue(film("a", null, country = "KR").isForeign)
        assertTrue(film("a", "", country = "DK").isForeign)
        assertTrue(film("a", "xx", country = "FR").isForeign)
        assertFalse(film("a", null, country = "gb").isForeign)
        assertFalse("nothing on record at all: nobody can say that it is foreign", Item("a", type = "series", title = "a").isForeign)
        // English on record stays English wherever it was made.
        assertFalse(film("a", "en", country = "DK").isForeign)
    }

    @Test fun genreListsHoldEnglishOnly() {
        val lists = ListEngine.build(lib, MOVIES)
        val action = lists.single { it.id == "action" }.items.map { it.id }.toSet()
        assertEquals(setOf("en1", "en2", "en3", "en4", "none", "blank", "silent"), action)
        assertTrue(lists.filter { it.group != ListGroup.Foreign && it.id !in setOf("favourites", "mylist", "started", "finished") }
            .all { l -> l.items.none { it.isForeign } })
    }

    @Test fun foreignTitlesHaveTheirOwnSection() {
        val lists = ListEngine.build(lib, MOVIES)
        val foreign = lists.filter { it.group == ListGroup.Foreign }.associateBy { it.id }
        assertEquals(7, foreign.getValue("international").items.size)
        assertEquals("Every Foreign-Language Film", foreign.getValue("international").title)
        assertEquals(4, foreign.getValue("korean").items.size)
        assertNotNull(foreign["lang-da"])
        assertEquals("Foreign language", ListGroup.Foreign.label(MOVIES))
    }

    @Test fun mixedInPutsThemBack() {
        val lists = ListEngine.build(lib, MOVIES, foreignApart = false)
        assertEquals(11, lists.single { it.id == "action" }.items.size)
    }

    @Test fun serverQueriesFollowTheSameRule() {
        val action = ListQueries.of("action")!!
        assertTrue(ListQueries.englishGroup in action.any)
        assertTrue("both halves of the rule", ListQueries.englishOrigin in action.any)
        assertFalse(ListQueries.englishGroup in ListQueries.of("action", foreignApart = false)!!.any)
        assertFalse(ListQueries.englishGroup in ListQueries.of("korean")!!.any)
        assertEquals(ListQueries.foreignRules, ListQueries.of("international")!!.all)
        assertFalse(ListQueries.englishGroup in ListQueries.of("mylist")!!.any)
        assertTrue(ListQueries.englishGroup in ListQueries.of("d1990")!!.any)
    }

    @Test fun demoServerAnswersTheGroups() = runTest {
        val demo = DemoCatalog(0)
        val all = demo.query(CatalogQuery(type = "movie", limit = 500)).items
        val english = demo.query(CatalogQuery(type = "movie", limit = 500, anyOf = ListQueries.englishGroups)).items
        val foreign = demo.query(CatalogQuery(type = "movie", limit = 500, rules = ListQueries.foreignRules)).items
        assertTrue(foreign.isNotEmpty())
        assertTrue(english.none { it.isForeign })
        assertTrue(foreign.all { it.isForeign })
        assertEquals(all.size, english.size + foreign.size)
    }
}
