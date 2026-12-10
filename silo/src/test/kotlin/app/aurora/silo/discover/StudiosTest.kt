package app.aurora.silo.discover

import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudiosTest {
    @Test fun oneStudioGoesByManyNames() {
        listOf("Warner Bros.", "Warner Bros. Pictures", "warner bros").forEach { assertEquals(it, "Warner Bros.", Studios.brand(it)?.name) }
        listOf("Universal Pictures", "Universal").forEach { assertEquals("Universal", Studios.brand(it)?.name) }
        assertEquals("A24", Studios.brand("A24")?.name)
        assertEquals("Studio Ghibli", Studios.brand("Studio Ghibli")?.name)
        assertEquals("Pixar", Studios.brand("Pixar Animation Studios")?.name)
        assertNull(Studios.brand("Harbour Pictures"))
    }

    @Test fun aLabelIsNotFoldedIntoItsParent() {
        // Sony Pictures Classics and Searchlight have their own shelves' worth of films.
        assertEquals("Sony Pictures Classics", Studios.brand("Sony Pictures Classics")?.name)
        assertEquals("Searchlight Pictures", Studios.brand("Fox Searchlight Pictures")?.name)
        assertEquals("Marvel Studios", Studios.brand("Marvel Studios")?.name)
    }

    @Test fun everyStudioKeepsItsOwnName() {
        Studios.brands.forEach { assertEquals(it.name, Studios.brand(it.name)?.name) }
        assertEquals(Studios.brands.size, Studios.brands.map { it.name }.distinct().size)
        assertTrue("studios sit on studio shelves", Studios.brands.all { it.shelf >= NetworkShelf.Majors })
    }

    @Test fun aServersNamesBecomeOneTilePerStudio() {
        val counts = mapOf("Warner Bros. Pictures" to 40, "Warner Bros." to 6, "A24" to 22, "Harbour Pictures" to 9, "Tiny Films" to 1)
        val tiles = Studios.group(counts.keys, counts)
        val warner = tiles.single { it.name == "Warner Bros." }
        assertEquals(46, warner.count)
        assertEquals(listOf("Warner Bros.", "Warner Bros. Pictures"), warner.names)
        assertTrue(warner.studio)
        assertEquals(NetworkShelf.Indie, tiles.single { it.name == "A24" }.shelf)
        assertEquals("a studio the table does not know still gets a tile", NetworkShelf.MoreStudios, tiles.single { it.name == "Harbour Pictures" }.shelf)
        assertTrue("an unknown studio with one film is left out", tiles.none { it.name == "Tiny Films" })
        assertTrue("the big studios lead", tiles.first().shelf == NetworkShelf.Majors)
    }

    @Test fun aTileOpensEveryFilmUnderAnyOfItsNames() {
        val tile = Studios.group(listOf("Warner Bros.", "Warner Bros. Pictures")).single()
        val preset = tile.preset
        assertTrue(preset.startsWith("studio:"))
        assertEquals(listOf("Warner Bros.", "Warner Bros. Pictures"), Studios.names(preset))
        val rules = Studios.anyOf(preset)!!
        assertTrue(rules.all { it.field == "studio" && it.op == "is" })
        assertEquals(listOf("Warner Bros.", "Warner Bros. Pictures"), rules.map { (it.value as JsonPrimitive).content })
        // A network preset is not a studio preset, and the other way round.
        assertNull(Studios.anyOf(Networks.preset(listOf("BBC One"))))
        assertNull(Networks.anyOf(preset))
        assertNull(Studios.anyOf(null))
    }
}
