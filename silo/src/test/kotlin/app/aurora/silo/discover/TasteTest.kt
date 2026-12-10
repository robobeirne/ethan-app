package app.aurora.silo.discover

import app.aurora.silo.CrewMember
import app.aurora.silo.DemoCatalog
import app.aurora.silo.Item
import app.aurora.silo.TasteProfile
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TasteTest {
    @Test fun thePickerAsksForThree() {
        assertEquals("Pick 3 to start", Taste.button(0))
        assertEquals("Pick 2 more", Taste.button(1))
        assertEquals("Pick 1 more", Taste.button(2))
        assertEquals("Done: 3 picked", Taste.button(3))
        assertFalse(Taste.ready(2)); assertTrue(Taste.ready(3))
        assertTrue(Taste.earns(4).contains("6 more"))
        assertTrue(Taste.earns(10).contains("lead Home"))
    }

    @Test fun aSaveAddsNewTicksAndRemovesLostOnes() {
        val plan = Taste.plan(before = listOf("a", "b"), picked = listOf("b", "c", "d"))
        assertEquals(listOf("c", "d"), plan.add)
        assertEquals(listOf("a"), plan.remove)
        assertFalse(Taste.plan(listOf("a"), listOf("a")).changes)
    }

    @Test fun aTasteReadsAsASentence() {
        assertEquals("You lean towards Drama, Mystery and Crime. You keep coming back to Petra Lund.",
            Taste.line(TasteProfile(listOf("Drama", "Mystery", "Crime", "Comedy"), listOf("Petra Lund"))))
        assertEquals("You lean towards Drama and Comedy.", Taste.line(TasteProfile(listOf("Drama", "Comedy"))))
        assertNull(Taste.line(TasteProfile()))
        assertNull(Taste.line(null))
        assertEquals("12 favourites, 1 rating, 40 watched", Taste.fedBy(TasteProfile(signalCounts = mapOf("favorited" to 12, "rated" to 1, "watched" to 40, "odd" to 3))))
        assertNull(Taste.fedBy(TasteProfile()))
    }

    @Test fun aTasteCanBeReadFromTitlesAlone() {
        fun film(id: String, director: String, vararg genres: String) =
            Item(id, type = "movie", title = id, genres = genres.toList(), crew = listOf(CrewMember(director, "Director")))
        val t = Taste.summary(listOf(film("a", "X", "Drama", "Crime"), film("b", "X", "Drama"), film("c", "Y", "Comedy", "Crime"), film("d", "Z", "Drama")))
        assertEquals(listOf("Drama", "Crime", "Comedy"), t.topGenres)
        assertEquals("a director counts from two films", listOf("X"), t.favoriteDirectors)
    }

    @Test fun thePickerPagesAndTheDemoHasATaste() = runTest {
        val demo = DemoCatalog(latencyMs = 0)
        val first = demo.tasteSeedPage(null, 12)
        assertEquals(12, first.items.size)
        val next = first.page?.nextCursor
        assertTrue(first.page?.hasMore == true && next != null)
        val second = demo.tasteSeedPage(next, 12)
        assertTrue(second.items.isNotEmpty() && second.items.none { s -> first.items.any { it.id == s.id } })
        // Favourites come back ticked.
        assertTrue((first.items + second.items + demo.tasteSeedPage(second.page?.nextCursor, 12).items).any { it.userState?.isFavorite == true })
        demo.seedTaste(listOf("m0", "m1", "m6", "m10"))
        val taste = demo.tasteProfile()
        assertTrue("genres: ${taste.topGenres}", taste.topGenres.contains("Mystery"))
        assertEquals(listOf("Petra Lund"), taste.favoriteDirectors)
        assertTrue((taste.signalCounts["favorited"] ?: 0) >= 4)
    }
}
