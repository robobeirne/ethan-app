package app.aurora.silo.discover

import app.aurora.silo.DemoCatalog
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworksTest {
    @Test fun oneBroadcasterGoesByManyNames() {
        listOf("BBC One", "BBC Two", "BBC iPlayer", "bbc three").forEach { assertEquals("BBC", Networks.brand(it)?.name) }
        listOf("ITV1", "ITVX", "ITV").forEach { assertEquals("ITV", Networks.brand(it)?.name) }
        listOf("HBO", "HBO Max", "Max").forEach { assertEquals("HBO", Networks.brand(it)?.name) }
        listOf("Channel 4", "E4", "More4").forEach { assertEquals("Channel 4", Networks.brand(it)?.name) }
        listOf("Sky Atlantic", "Sky Max", "Now").forEach { assertEquals("Sky", Networks.brand(it)?.name) }
        assertEquals("NBC", Networks.brand("NBC")?.name)
        assertEquals("Apple TV", Networks.brand("Apple TV+")?.name)
        assertNull(Networks.brand("Northlight"))
    }

    @Test fun accentsAndSpacesDoNotSplitABrand() {
        listOf("RTÉ One", "RTE One", " rté2 ", "RTÉ  Player").forEach { assertEquals(it, "RTÉ", Networks.brand(it)?.name) }
    }

    @Test fun everyBrandKeepsItsOwnName() {
        // No brand's name is another brand's alias, and no name is listed twice.
        Networks.brands.forEach { assertEquals(it.name, Networks.brand(it.name)?.name) }
        assertEquals(Networks.brands.size, Networks.brands.map { it.name }.distinct().size)
    }

    @Test fun eachShelfHoldsTheChannelsYouWouldLookForThere() {
        assertEquals(NetworkShelf.Streaming, Networks.brand("Netflix")!!.shelf)
        assertEquals(NetworkShelf.Home, Networks.brand("BBC Two")!!.shelf)
        assertEquals(NetworkShelf.Home, Networks.brand("TG4")!!.shelf)
        assertEquals(NetworkShelf.American, Networks.brand("NBC")!!.shelf)
        assertEquals(NetworkShelf.American, Networks.brand("HBO")!!.shelf)
        assertEquals(NetworkShelf.World, Networks.brand("NRK1")!!.shelf)
    }

    @Test fun aServersNamesBecomeOneTilePerBrand() {
        val counts = mapOf("BBC One" to 30, "BBC Two" to 12, "HBO" to 25, "Max" to 3, "NBC" to 9, "Netflix" to 41, "Northlight" to 2)
        val tiles = Networks.group(listOf("BBC One", "BBC Two", "BBC Alba", "HBO", "Max", "NBC", "Netflix", "Northlight", "Zebra TV", " "), counts)
        assertEquals(listOf("Netflix", "BBC", "HBO", "NBC", "Northlight", "Zebra TV"), tiles.map { it.name })
        val bbc = tiles.single { it.name == "BBC" }
        assertEquals("a tile keeps the server's own spellings", listOf("BBC Alba", "BBC One", "BBC Two"), bbc.names)
        assertEquals(42, bbc.count)
        assertEquals(28, tiles.single { it.name == "HBO" }.count)
        assertNull("a name Silo gave no count for says none", tiles.single { it.name == "Zebra TV" }.count)
        assertEquals(NetworkShelf.More, tiles.single { it.name == "Northlight" }.shelf)
    }

    @Test fun shelvesComeInOrderAndEmptyOnesAreLeftOut() {
        val shelves = Networks.shelves(Networks.group(listOf("NBC", "ITV", "Fjordline")))
        assertEquals(listOf(NetworkShelf.Home, NetworkShelf.American, NetworkShelf.More), shelves.map { it.first })
    }

    @Test fun twoSpellingsOfAnUnknownChannelShareATile() {
        val tiles = Networks.group(listOf("Fjordline", "FJORDLINE"))
        assertEquals(1, tiles.size)
        assertEquals(listOf("FJORDLINE", "Fjordline"), tiles[0].names)
    }

    @Test fun aTileOpensEverySpellingOnTheWholeServer() {
        val tile = Networks.group(listOf("HBO", "HBO Max")).single()
        assertEquals(listOf("HBO", "HBO Max"), Networks.names(tile.preset))
        val rules = Networks.anyOf(tile.preset)!!
        assertEquals(listOf("network", "network"), rules.map { it.field })
        assertEquals(listOf("is", "is"), rules.map { it.op })
        assertEquals(listOf(JsonPrimitive("HBO"), JsonPrimitive("HBO Max")), rules.map { it.value })
        assertNull("other presets are not networks", Networks.anyOf("action-comedies"))
        assertNull(Networks.anyOf(null))
    }

    @Test fun everyTileCarriesWhiteType() {
        // Relative luminance under 0.3 keeps white text above 3:1 on the tile's brightest corner.
        fun luminance(argb: Long): Double {
            fun c(v: Long) = (v / 255.0).let { if (it <= 0.03928) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }
            return 0.2126 * c(argb shr 16 and 0xFF) + 0.7152 * c(argb shr 8 and 0xFF) + 0.0722 * c(argb and 0xFF)
        }
        Networks.brands.forEach { assertTrue("${it.name} is too bright for white type", luminance(it.tint) < 0.3) }
        listOf("Northlight", "Halcyon", "Fjordline", "Zebra TV", "A", "Kanal 5").forEach {
            assertTrue("$it is too bright", luminance(Networks.tintOf(it)) < 0.3)
            assertEquals("a name keeps its colour", Networks.tintOf(it), Networks.tintOf(it.uppercase()))
        }
    }

    @Test fun studiosAndOldNamesStillResolve() {
        assertEquals("HBO", brandOf("HBO Films"))
        assertEquals("Prime Video", brandOf("Amazon Studios"))
        assertEquals("Channel 4", brandOf("Film4"))
        assertEquals("Pixar", brandOf("Pixar Animation Studios"))
        assertEquals("A24", brandOf("A24"))
        assertEquals("Northlight", brandOf(" Northlight "))
    }

    @Test fun theDemoServerCountsItsNetworks() = runBlocking {
        val demo = DemoCatalog()
        val values = demo.facetValues("network", "series")
        assertTrue(values.isNotEmpty())
        assertEquals("biggest first", values.map { it.count }.sortedDescending(), values.map { it.count })
        assertEquals(values.map { it.value }.sorted(), demo.facets("series").networks)
        val tiles = Networks.group(demo.facets("series").networks, values.associate { it.value to it.count })
        assertNotNull(tiles.firstOrNull { it.name == "Halcyon" })
        assertTrue(tiles.all { it.shelf == NetworkShelf.More && (it.count ?: 0) > 0 })
    }
}
