package app.aurora.silo.discover

import app.aurora.silo.Item
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListQueriesTest {
    /** Fields and operators from Silo's internal/catalog/query_definition.go. */
    private val allowed = mapOf(
        "genre" to setOf("is", "is_not", "contains"),
        "year" to setOf("is", "is_not", "gt", "gte", "lt", "lte", "between"),
        "rating_imdb" to setOf("gt", "gte", "lt", "lte", "between"),
        "studio" to setOf("is", "is_not"), "network" to setOf("is", "is_not"),
        "country" to setOf("is", "is_not"), "original_language" to setOf("is", "is_not"),
        "content_rating" to setOf("is", "is_not"),
        "watched" to setOf("is"), "in_progress" to setOf("is"), "favorited" to setOf("is"), "in_watchlist" to setOf("is"),
        "resolution" to setOf("is", "is_not"), "hdr" to setOf("is"), "dolby_vision" to setOf("is"),
    )

    private val library = listOf(
        Item(id = "1", type = "series", networks = listOf("HBO")),
        Item(id = "2", type = "series", networks = listOf("HBO Max")),
        Item(id = "3", type = "movie", studios = listOf("A24")),
    )

    @Test fun everyRuleIsOneSiloAccepts() {
        val ids = LIST_DEFS.map { it.id } + listOf("d1990", "lang-da", "brand-hbo", "brand-a24")
        for (id in ids) {
            val q = ListQueries.of(id, library) ?: continue
            for (r in q.all + q.any.flatten()) assertTrue("$id: ${r.field} ${r.op}", r.op in allowed[r.field].orEmpty())
            assertTrue(id, q.all.isNotEmpty() || q.any.isNotEmpty())
        }
    }

    @Test fun commonListsGoToSiloAndKeywordListsStayOnTheTv() {
        listOf("action", "drama", "british", "korean", "imdb8", "d1980", "classics", "uhd", "kids", "unwatched").forEach { assertTrue(it, ListQueries.of(it) != null) }
        listOf("heist", "timetravel", "acclaimed", "short", "sitcom").forEach { assertNull(it, ListQueries.of(it)) }
    }

    @Test fun aBrandMatchesEveryNameItGoesBy() {
        val q = ListQueries.of("brand-hbo", library, foreignApart = false)!!
        val names = q.any.single().map { it.value.toString().trim('"') }.toSet()
        assertEquals(setOf("HBO", "HBO Max"), names)
        assertEquals(setOf("network", "studio"), q.any.single().map { it.field }.toSet())
        assertNull(ListQueries.of("brand-netflix", library))
    }

    @Test fun aDecadeIsTenYears() {
        val r = ListQueries.of("d1990")!!.all.single()
        assertEquals("between", r.op)
        assertEquals("[1990,1999]", r.value.toString())
    }
}
