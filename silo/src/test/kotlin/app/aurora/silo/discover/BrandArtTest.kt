package app.aurora.silo.discover

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrandArtTest {
    @After fun tearDown() { BrandArt.standIn = null }

    @Test fun aKnownBrandHasALogoOnTheImageServerInWhite() {
        val url = BrandArt.logo("Netflix")!!
        assertTrue(url, url.startsWith("https://image.tmdb.org/t/p/w500_filter(duotone,ffffff,bababa)/"))
        assertTrue(url, url.endsWith(".png"))
    }

    @Test fun aNameMeetsItsLogoWhateverItsCaseOrSpacing() {
        assertEquals(BrandArt.logo("Warner Bros."), BrandArt.logo("  warner  bros. "))
        assertTrue(BrandArt.has("HBO") && BrandArt.has("hbo"))
    }

    @Test fun aBrandWithNoLogoKeepsItsName() {
        assertNull(BrandArt.logo("Northlight"))
        assertNull(BrandArt.logo(""))
    }

    @Test fun plusIsPartOfAName() {
        // Disney the studio and Disney+ the service carry different marks.
        assertTrue(BrandArt.logo("Disney") != BrandArt.logo("Disney+"))
        assertTrue(BrandArt.logo("Paramount") != BrandArt.logo("Paramount+"))
    }

    @Test fun everyLogoBelongsToATileTheAppDraws() {
        val tiles = (Networks.brands.map { it.name } + Studios.brands.map { it.name } + KidsShelf.brands.map { it.name }).map(Networks::fold).toSet()
        val stray = BrandArt.names.filterNot { it in tiles }
        assertTrue("logos no tile asks for: $stray", stray.isEmpty())
        assertTrue("a logo table worth having", BrandArt.size >= 30)
    }

    @Test fun noTwoBrandsShareAPicture() {
        assertEquals(BrandArt.size, BrandArt.names.mapNotNull { BrandArt.logo(it) }.toSet().size)
    }

    @Test fun aStandInTakesTheTablesPlace() {
        BrandArt.standIn = { if (it == "Northlight") "file:///tmp/n.png" else null }
        assertEquals("file:///tmp/n.png", BrandArt.logo("Northlight"))
        assertNull(BrandArt.logo("Netflix"))
    }
}
