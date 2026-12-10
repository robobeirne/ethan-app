package app.aurora.tv.ui.screens

import app.aurora.silo.CollectionCapabilities
import app.aurora.silo.MdbListAccountList
import app.aurora.silo.PersonalCollection
import org.junit.Assert.assertEquals
import org.junit.Test

class CollectionsTest {
    private val weekend = MdbListAccountList("Weekend picks", "https://mdblist.com/lists/me/weekend-picks", listOf("movie"), 42, private = true)
    private val sunday = MdbListAccountList("Slow Sunday", "https://mdblist.com/lists/me/slow-sunday", listOf("show"), 4)

    @Test fun listsAlreadySyncedAreNotOfferedAgain() {
        // Silo may store the page with a trailing slash or other case.
        val synced = PersonalCollection("c1", "Weekend picks", type = "mdblist", sourceUrl = "https://MDBList.com/lists/me/weekend-picks/")
        val s = CollectionsState(listOf(synced), CollectionCapabilities(mdbListAccountLists = true), listOf(weekend, sunday))
        assertEquals(listOf(sunday), s.importable)
    }

    @Test fun labelsSayWhatAListHolds() {
        assertEquals("Weekend picks · 42 films · private", accountListLabel(weekend))
        assertEquals("Slow Sunday · 4 series", accountListLabel(sunday))
        assertEquals("Mixed · 1 title · liked", accountListLabel(MdbListAccountList("Mixed", "u", listOf("movie", "show"), 1, owned = false)))
    }
}
