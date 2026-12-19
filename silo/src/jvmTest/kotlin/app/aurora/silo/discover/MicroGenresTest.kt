package app.aurora.silo.discover

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MicroGenresTest {
    /** The fields and operators Silo's catalog query accepts (internal/catalog/query_definition.go). */
    private val allowed = mapOf(
        "genre" to setOf("is", "is_not", "contains"),
        "year" to setOf("is", "is_not", "gt", "gte", "lt", "lte", "between"),
        "rating_imdb" to setOf("gt", "gte", "lt", "lte", "between"),
        "rating_rt_critic" to setOf("gt", "gte", "lt", "lte", "between"),
        "studio" to setOf("is", "is_not"),
        "country" to setOf("is", "is_not"),
        "original_language" to setOf("is", "is_not"),
        "content_rating" to setOf("is", "is_not"),
        "show_title" to setOf("is", "is_not", "contains"),
    )

    private val every = MicroGenres.sections.flatMap { it.items }

    @Test fun everyRuleIsOneSiloAccepts() {
        for (m in every) for (r in m.all + m.any.flatten()) {
            assertTrue("${m.title}: ${r.field} ${r.op}", r.op in allowed[r.field].orEmpty())
        }
    }

    @Test fun idsAreUniqueAndFindable() {
        assertEquals(every.size, every.map { it.id }.toSet().size)
        assertTrue(every.size >= 100)
        every.forEach { assertEquals(it, MicroGenres.find(it.id)) }
    }

    @Test fun everyCategoryNarrowsSomething() {
        every.forEach { assertTrue(it.title, it.all.isNotEmpty() || it.any.isNotEmpty()) }
    }

    @Test fun categoriesNeedTheirGenresOnTheServer() {
        val films = MicroGenres.available(MOVIES, listOf("Action", "Comedy", "Drama"))
        val titles = films.flatMap { it.items }.map { it.title }
        assertTrue("Action comedies" in titles)
        assertFalse("Anime horror" in titles)
        assertTrue("British films" in titles) // no genre needed
        assertTrue(films.all { s -> s.items.all { it.kind == MOVIES } })
        assertTrue(MicroGenres.available(SERIES, emptyList()).flatMap { it.items }.any { it.title == "Korean TV" })
    }
}
