package app.aurora.silo.discover

import app.aurora.silo.Item
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A slip anywhere in the word still finds the title that was meant. */
class NearTest {
    private val pool = listOf("Meridian", "The Night Ferry", "Heat", "Interstellar", "Mary Poppins").map { Item(id = it, type = "movie", title = it) }
    private fun near(q: String) = Near.titles(q, pool).map { it.title }

    @Test fun aSlipInTheFirstLettersIsForgiven() = assertEquals(listOf("Meridian"), near("maridian"))
    @Test fun lettersThatChangedPlacesAreForgiven() = assertEquals(listOf("Interstellar"), near("intersetllar"))
    @Test fun aWordInsideTheTitleCounts() = assertEquals(listOf("The Night Ferry"), near("fery"))
    @Test fun aWordStillBeingTypedCounts() = assertEquals(listOf("Interstellar"), near("inderst"))
    @Test fun anotherWordIsNoSlip() { assertTrue(near("casablanca").isEmpty()); assertTrue(near("he").isEmpty()) }
    @Test fun theCountOfSlips() { assertEquals(0, Near.slips("heat", "heat")); assertEquals(1, Near.slips("haet", "heat")); assertEquals(2, Near.slips("maridan", "meridian")) }
}
