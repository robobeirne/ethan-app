package app.aurora.silo.lounge

import app.aurora.silo.CatalogQuery
import app.aurora.silo.DemoCatalog
import app.aurora.silo.Item
import app.aurora.silo.Rules
import app.aurora.silo.UserState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PassportTest {
    private fun film(id: String, played: Boolean = false) = Item(id, type = "movie", title = id, userState = UserState(played = played))
    private fun series(id: String, watched: Int? = null, played: Boolean = false) = Item(id, type = "series", title = id, userState = UserState(played = played, watchedCount = watched))

    // ---- The map

    @Test fun theWorldHolds195CountriesAndEachOnce() {
        assertEquals(195, World.countries.count { it.counted })
        assertEquals(195, World.COUNTED)
        assertEquals(World.countries.size, World.countries.map { it.code }.distinct().size)
        assertEquals(World.countries.size, World.countries.map { it.name }.distinct().size)
        assertTrue(World.countries.all { it.code.length == 2 && it.name.isNotBlank() && it.continent in World.CONTINENTS.indices && it.rings.isNotEmpty() })
        // Places with a code of their own that are no member state: lit when watched, not counted.
        listOf("HK", "TW", "PR", "GL", "XK").forEach { assertFalse(it, World.byCode(it)!!.counted) }
        listOf("VA", "PS", "SG", "GB", "TV").forEach { assertTrue(it, World.byCode(it)!!.counted) }
    }

    @Test fun everyOutlineLiesOnTheGridAndSmallPlacesAreDots() {
        for (c in World.countries) for (r in c.rings) {
            assertTrue(c.code, r.size % 2 == 0 && (r.size == 2 || r.size >= 6))
            for (i in r.indices step 2) { assertTrue("${c.code} x ${r[i]}", r[i] in 0..World.WIDTH); assertTrue("${c.code} y ${r[i + 1]}", r[i + 1] in 0..World.HEIGHT) }
        }
        assertTrue(World.byCode("SG")!!.dot)
        assertFalse(World.byCode("FR")!!.dot)
        assertTrue("a real map has thousands of corners", World.countries.sumOf { c -> c.rings.sumOf { it.size / 2 } } > 4000)
    }

    @Test fun theTableStaysSmall() {
        assertTrue(WorldShapes.parts.all { it.length < 60_000 })
        assertTrue("${WorldShapes.parts.sumOf { it.encodeToByteArray().size }} bytes", WorldShapes.parts.sumOf { it.encodeToByteArray().size } < 250_000)
    }

    @Test fun aCountryIsFoundByCodeOrByName() {
        assertEquals("GB", World.find("GB")?.code)
        assertEquals("GB", World.find("gb")?.code)
        assertEquals("GB", World.find("UK")?.code)
        assertEquals("GB", World.find("United Kingdom")?.code)
        assertEquals("US", World.find("United States of America")?.code)
        assertEquals("US", World.find(" usa ")?.code)
        assertEquals("KR", World.find("South Korea")?.code)
        assertEquals("KR", World.find("Korea, Republic of")?.code)
        assertEquals("CZ", World.find("Czech Republic")?.code)
        assertEquals("GM", World.find("Gambia")?.code)
        assertEquals("NL", World.find("The Netherlands")?.code)
        assertEquals("CI", World.find("Côte d’Ivoire")?.code)
        assertEquals("HK", World.find("Hong Kong")?.code)
        // Countries that are no more point at where most of their films belong now.
        assertEquals("RU", World.find("SU")?.code)
        assertEquals("RU", World.find("Soviet Union")?.code)
        assertEquals("DE", World.find("XG")?.code)
        assertEquals("RS", World.find("YU")?.code)
        assertNull(World.find("Narnia"))
        assertNull(World.find("ZZ"))
        assertNull(World.find(""))
    }

    @Test fun aPointOnTheMapNamesItsCountry() {
        val fr = World.byCode("FR")!!
        assertEquals("FR", World.at(fr.centreX, fr.centreY)?.code)
        val au = World.byCode("AU")!!
        assertEquals("AU", World.at(au.centreX, au.centreY)?.code)
        // The open Pacific is nobody's.
        assertNull(World.at(300f, 900f))
        assertNull(World.at(300f, 900f, reach = 20f))
        // A dot answers a finger that lands near it, and not one that lands far off.
        val mu = World.byCode("MU")!!
        assertNull(World.at(mu.centreX + 60f, mu.centreY, reach = 12f))
        assertEquals("MU", World.at(mu.centreX + 6f, mu.centreY - 5f, reach = 12f)?.code)
    }

    @Test fun eachContinentHasAViewThatHoldsItsHeart() {
        val hearts = listOf("CD", "IN", "DE", "US", "AU", "BR")
        hearts.forEachIndexed { i, code ->
            val v = World.view(i); val c = World.byCode(code)!!
            assertEquals(i, c.continent)
            assertTrue("$code in ${World.CONTINENTS[i]}", c.centreX in v[0]..v[2] && c.centreY in v[1]..v[3])
            assertTrue(v[2] - v[0] < World.WIDTH * 0.5f && v[3] > v[1])
            // The other hearts lie outside it, or the view would be no closer look.
            assertTrue(hearts.filterIndexed { j, _ -> j != i }.count { o -> World.byCode(o)!!.let { it.centreX in v[0]..v[2] && it.centreY in v[1]..v[3] } } <= 1)
        }
        assertEquals(listOf(0f, 0f, World.WIDTH.toFloat(), World.HEIGHT.toFloat()), World.view(null).toList())
    }

    @Test fun aViewFillsItsFrameAndAPointFindsItsWayBack() {
        val v = World.view(2)
        val fit = MapFit(v[0], v[1], v[2], v[3], 800f, 400f)
        val fr = World.byCode("FR")!!
        val x = fr.centreX * fit.scale + fit.dx; val y = fr.centreY * fit.scale + fit.dy
        assertTrue(x in 0f..800f && y in 0f..400f)
        assertEquals("FR", World.at(fit.gridX(x), fit.gridY(y))?.code)
        // The whole view is inside the frame, touching it on one pair of sides.
        assertEquals(0f, minOf(v[0] * fit.scale + fit.dx, v[1] * fit.scale + fit.dy), 0.01f)
        assertTrue(v[2] * fit.scale + fit.dx <= 800.01f && v[3] * fit.scale + fit.dy <= 400.01f)
    }

    // ---- The stamps

    @Test fun oneFinishedFilmOrThreeEpisodesStampACountry() {
        assertTrue(Passport.counts(film("a", played = true)))
        assertFalse(Passport.counts(film("a")))
        assertFalse(Passport.counts(series("s", watched = 2)))
        assertTrue(Passport.counts(series("s", watched = 3)))
        assertTrue("a series seen to its end counts however short it is", Passport.counts(series("s", played = true)))
        assertFalse(Passport.counts(series("s")))
        assertFalse(Passport.counts(Item("e", type = "episode", userState = UserState(played = true))))
    }

    @Test fun twoSpellingsOfOneCountryFallTogether() {
        val (found, lost) = Passport.placed(listOf("GB", "United Kingdom", "UK", "FR", "Atlantis", "", "FR"))
        assertEquals(listOf("GB", "FR"), found.keys.map { it.code })
        assertEquals(listOf("GB", "United Kingdom", "UK"), found[World.byCode("GB")])
        assertEquals(listOf("Atlantis"), lost)
    }

    @Test fun theBookCountsTheWorldAndOtherPlacesApart() {
        fun stamp(code: String, films: Int, series: Int = 0) = Stamp(World.byCode(code)!!, (1..films).map { film("$code$it", true) }, (1..series).map { series("$code-s$it", played = true) }, code)
        val book = Passport.book(listOf(stamp("FR", 2), stamp("GB", 5, 1), stamp("HK", 1), stamp("JP", 0), stamp("KR", 1)))
        assertEquals("3 of 195 countries, and 1 other place", book.headline)
        assertEquals(listOf("GB", "FR", "HK", "KR"), book.stamps.map { it.country.code })
        assertEquals(listOf("JP"), book.ahead.map { it.first.code })
        assertEquals("5 films and 1 series", book.stamp("GB")!!.line)
        assertEquals("1 film", book.stamp("KR")!!.line)
        // Continents: the one with most stamps first, its countries A to Z.
        assertEquals(listOf("Asia", "Europe"), book.continents.map { it.name })
        assertEquals(listOf("Hong Kong", "South Korea"), book.continents[0].stamps.map { it.country.name })
        assertTrue(book.continents[1].countries > 40)
        assertEquals("0 of 195 countries", Passport.book(emptyList()).headline)
    }

    @Test fun theDemoProfileHasTwoStampsAndAThirdAfterAFrenchFilm() = runBlocking {
        val demo = DemoCatalog(0)
        val book = Passport.read(demo)
        assertEquals(setOf("GB", "KR"), book.codes)
        assertEquals("2 of 195 countries", book.headline)
        assertTrue("the shelf holds other countries to go to", book.ahead.map { it.first.code }.containsAll(listOf("FR", "DK", "US")))
        assertTrue(book.unplaced.isEmpty())
        val french = demo.query(CatalogQuery(type = "movie", rules = listOf(Rules.country("FR")))).items.first()
        demo.setWatched(french.id, true)
        val after = Passport.read(demo)
        assertEquals(setOf("GB", "KR", "FR"), after.codes)
        assertTrue(after.stamp("FR")!!.films.any { it.id == french.id })
    }

    @Test fun aSeriesStampsItsCountryAtTheThirdEpisode() = runBlocking {
        val demo = DemoCatalog(0)
        val show = demo.query(CatalogQuery(type = "series", rules = listOf(Rules.country("NO")))).items.first()
        val episodes = demo.episodes(show.id, 1)
        episodes.take(2).forEach { demo.setWatched(it.id, true) }
        assertFalse("NO" in Passport.read(demo).codes)
        demo.setWatched(episodes[2].id, true)
        val book = Passport.read(demo)
        assertTrue("NO" in book.codes)
        assertEquals(listOf(show.id), book.stamp("NO")!!.series.map { it.id })
    }

    @Test fun notVisitedYetShowsUnwatchedFilmsFromCountriesWithNoStamp() = runBlocking {
        val demo = DemoCatalog(0)
        val book = Passport.read(demo)
        val today = Passport.notVisited(demo, book, day = 20_800, who = 7)
        assertTrue(today.isNotEmpty())
        assertTrue(today.none { it.country.code in book.codes })
        assertTrue(today.none { it.item.played })
        assertEquals(today.size, today.map { it.country.code }.distinct().size)
        // The same day shows the same films; over a fortnight the row changes.
        assertEquals(today.map { it.item.id }, Passport.notVisited(demo, book, day = 20_800, who = 7).map { it.item.id })
        val fortnight = (0L..13L).map { d -> Passport.notVisited(demo, book, day = 20_800 + d, who = 7).map { it.item.id } }
        assertTrue(fortnight.distinct().size > 1)
        // A full passport has nowhere left to go.
        assertTrue(Passport.notVisited(demo, Passport.book(emptyList()), 1, 1).isEmpty())
    }
}
