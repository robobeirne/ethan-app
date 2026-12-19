package app.aurora.silo.discover

import app.aurora.silo.CatalogQuery
import app.aurora.silo.DemoCatalog
import app.aurora.silo.Item
import app.aurora.silo.ItemPage
import app.aurora.silo.PageInfo
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KidsShelfTest {
    private fun title(
        id: String, rating: String?, vararg genres: String, type: String = "movie", studios: List<String> = emptyList(),
        networks: List<String> = emptyList(), advised: Int? = null,
    ) = Item(id, type = type, title = id, contentRating = rating, genres = genres.toList(), studios = studios, networks = networks, advisoryAge = advised)

    @Test fun aTitleBelongsWhenItIsFiledForChildrenAndRatedForThem() {
        assertTrue(KidsShelf.holds(title("a", "U", "Animation")))
        assertTrue(KidsShelf.holds(title("b", "PG", "Family", "Adventure")))
        assertTrue(KidsShelf.holds(title("c", "TV-Y7", "Kids", type = "series")))
        assertTrue("12A and PG-13 are the ceiling", KidsShelf.holds(title("d", "12A", "Family")) && KidsShelf.holds(title("e", "PG-13", "Animation")))
        assertFalse("a 15 is out", KidsShelf.holds(title("f", "15", "Animation")))
        assertFalse("so are R, TV-14 and TV-MA", listOf("R", "TV-14", "TV-MA", "18").any { KidsShelf.holds(title("g", it, "Animation")) })
        assertFalse("an action film is not a kids film", KidsShelf.holds(title("h", "PG", "Action", "Adventure")))
    }

    @Test fun grownUpCartoonsStayOut() {
        assertFalse("horror, whatever the certificate", KidsShelf.fits(title("a", "PG", "Animation", "Horror")))
        assertFalse("late-night channels", KidsShelf.fits(title("b", null, "Animation", "Comedy", type = "series", networks = listOf("Adult Swim"))))
        assertFalse("an advisory age over the line", KidsShelf.fits(title("c", "PG", "Animation", advised = 15)))
        assertTrue("no certificate passes for a cartoon", KidsShelf.fits(title("d", null, "Animation", "Comedy")))
        assertTrue("and for NR", KidsShelf.fits(title("e", "NR", "Family")))
        assertFalse("but not for a crime story with none", KidsShelf.fits(title("f", null, "Animation", "Crime")))
        assertFalse("nor a war story", KidsShelf.fits(title("g", "Unrated", "Animation", "War")))
    }

    @Test fun theServersOwnGenreSpellingsAreUsed() {
        assertEquals(listOf("Animation", "Family", "Kids"), KidsShelf.genres(listOf("Action", "Animation", "Drama", "Family", "Kids", "Sci-Fi & Fantasy")))
        assertEquals(listOf("animation", "Children"), KidsShelf.genres(listOf("animation", "Children", "News")))
        assertEquals("a server that names none gets the usual three", KidsShelf.GENRES, KidsShelf.genres(listOf("Drama")))
    }

    @Test fun makersGatherEveryNameTheServerFilesThemUnder() {
        val tiles = KidsShelf.tiles(
            listOf("Pixar", "Walt Disney Pictures", "Walt Disney Animation Studios", "DreamWorks Animation", "Nickelodeon Movies", "A24", "Studio Ghibli", "Aardman Animations"),
            listOf("Disney Channel", "Disney+", "Nickelodeon", "Nick Jr.", "Cartoon Network", "HBO", "CBeebies"),
        )
        assertEquals("the table's order, big names first", listOf("Disney", "Pixar", "DreamWorks", "Nickelodeon", "Cartoon Network", "Studio Ghibli", "Aardman", "CBeebies"), tiles.map { it.name })
        val disney = tiles.first()
        assertEquals(listOf("Walt Disney Animation Studios", "Walt Disney Pictures"), disney.studios)
        assertEquals(listOf("Disney Channel", "Disney+"), disney.networks)
        assertEquals(listOf("Nick Jr.", "Nickelodeon"), tiles.first { it.name == "Nickelodeon" }.networks)
        assertTrue("a studio outside the table gets no tile here", tiles.none { it.name == "A24" })
    }

    @Test fun spellingsAreMatchedLoosely() {
        assertEquals("Disney", KidsShelf.studioBrand("walt disney pictures")?.name)
        assertEquals("Nickelodeon", KidsShelf.networkBrand("NICKELODEON")?.name)
        assertEquals("Cartoon Network", KidsShelf.studioBrand("Hanna-Barbera Productions")?.name)
        assertNull(KidsShelf.studioBrand("Warner Bros. Pictures"))
        assertNull(KidsShelf.networkBrand("Adult Swim"))
    }

    @Test fun aMakerOutsideTheTableWithAShelfOfTitlesGetsATile() {
        val titles = (1..4).map { title("k$it", "U", "Animation", studios = listOf("Paper Kite Animation")) } +
            (1..2).map { title("s$it", "PG", "Family", studios = listOf("Small Pond Films")) } +
            (1..3).map { title("d$it", "U", "Animation", studios = listOf("Pixar")) } +
            (1..5).map { title("x$it", "15", "Animation", studios = listOf("Grim Cartoons")) } +
            (1..3).map { title("n$it", "TV-Y", "Kids", type = "series", networks = listOf("Tiny Telly")) }
        val tiles = KidsShelf.others(titles)
        assertEquals("biggest first; two titles are too few; the table's makers and unfit titles are not counted", listOf("Paper Kite Animation", "Tiny Telly"), tiles.map { it.name })
        assertTrue(tiles[0].films && !tiles[0].series)
        assertTrue(tiles[1].series && !tiles[1].films)
        assertEquals(listOf("Tiny Telly"), tiles[1].networks)
    }

    @Test fun aPresetSurvivesTheTripThroughAFilter() {
        val p = KidsPreset(listOf("Animation", "Family"), listOf("Adult Swim"), listOf("Pixar", "Pixar Animation Studios"), listOf("Disney+"), listOf("U", "G"), liveAction = true)
        assertEquals(p, KidsShelf.parse(p.encode()))
        assertEquals(KidsPreset(), KidsShelf.parse(KidsPreset().encode()))
        assertNull("another page's preset is not a Kids preset", KidsShelf.parse("net:HBO"))
        assertNull(KidsShelf.parse(null))
    }

    @Test fun animationAloneAndLiveActionAloneAreTwoQuestions() {
        val base = KidsPreset(listOf("Animation", "Anime", "Family", "Kids"), listOf("Adult Swim"))
        fun names(p: KidsPreset) = p.anyOf()[0].map { it.value.toString().trim('"') }
        val drawn = base.copy(animated = true)
        assertEquals("only what is drawn", listOf("Animation", "Anime"), names(drawn))
        assertTrue("animation is not left out of its own page", drawn.rules("movie").none { it.op == "is_not" && it.value.toString().contains("Anim") })
        val live = base.copy(liveAction = true)
        assertEquals(listOf("Family", "Kids"), names(live))
        assertEquals(listOf("Animation", "Anime"), live.rules("movie").filter { it.op == "is_not" && it.value.toString().trim('"') != "Horror" }.map { it.value.toString().trim('"') })
        assertEquals("a server that files no animation is still asked for it by name", listOf("Animation"), names(KidsPreset(listOf("Family"), animated = true)))
        assertEquals(drawn, KidsShelf.parse(drawn.encode()))
        assertEquals(drawn.copy(studios = listOf("Pixar")), KidsShelf.parse(drawn.copy(studios = listOf("Pixar")).encode()))
        assertTrue(KidsShelf.isDrawn("Animation") && KidsShelf.isDrawn("anime") && !KidsShelf.isDrawn("Family"))
    }

    @Test fun aPresetAsksForOneGenreAndOneOfTheMakersNames() {
        val base = KidsPreset(listOf("Animation", "Family", "Kids"), listOf("Adult Swim"))
        assertEquals(listOf("genre is_not Horror", "network is_not Adult Swim"), base.rules("series").map { "${it.field} ${it.op} ${it.value.toString().trim('"')}" })
        assertEquals("films have no channel to leave out", listOf("genre"), base.rules("movie").map { it.field })
        assertEquals(1, base.anyOf().size)
        assertEquals(listOf("Animation", "Family", "Kids"), base.anyOf()[0].map { it.value.toString().trim('"') })
        assertFalse(base.branded)

        val tile = KidsTile("Disney", 0, listOf("Walt Disney Pictures"), listOf("Disney Channel"))
        val disney = base.of(tile)
        assertTrue(disney.branded)
        assertEquals(listOf("studio", "network"), disney.anyOf()[1].map { it.field })

        val live = base.copy(liveAction = true)
        assertTrue("live action leaves cartoons out by rule", live.rules("movie").any { it.field == "genre" && it.op == "is_not" && it.value.toString().contains("Animation") })
        assertEquals(listOf("Family", "Kids"), live.anyOf()[0].map { it.value.toString().trim('"') })

        val little = base.copy(ratings = listOf("U", "G"))
        assertEquals(listOf("content_rating", "content_rating"), little.anyOf().last().map { it.field })
    }

    @Test fun aKidsQuestionDropsWhatTheServerCouldNotRuleOut() {
        val page = ItemPage(listOf(title("a", "U", "Animation"), title("b", "15", "Animation"), title("c", null, "Family")), PageInfo(false), 40)
        val kept = CatalogQuery(kidsShelf = true).kept(page)
        assertEquals(listOf("a", "c"), kept.items.map { it.id })
        assertEquals(39, kept.total)
        assertEquals("any other question is left alone", 3, CatalogQuery().kept(page).items.size)
    }

    @Test fun theDemoAnswersAKidsGridWithChildrensTitlesOnly() = runTest {
        val demo = DemoCatalog()
        val base = KidsPreset(KidsShelf.genres(demo.kidsFacets("movie").genres))
        val films = demo.query(CatalogQuery(type = "movie", rules = base.rules("movie"), anyOf = base.anyOf(), limit = 200, kidsShelf = true)).items
        assertTrue("the demo has a shelf of family films: ${films.size}", films.size >= 8)
        assertTrue(films.all { KidsShelf.holds(it) })
        assertTrue("none above a 12", films.none { (Kids.ageOf(it.contentRating) ?: 0) > KidsShelf.MAX_AGE })
        val series = demo.query(CatalogQuery(type = "series", rules = base.rules("series"), anyOf = base.anyOf(), limit = 200, kidsShelf = true)).items
        assertTrue("and family series: ${series.size}", series.size >= 3)

        assertTrue("the shelf stays off the grown-up demo's own pages", demo.query(CatalogQuery(type = "movie", limit = 500)).items.none { it.id.startsWith("k") })
        val makers = KidsShelf.others(demo.query(CatalogQuery(type = "movie", limit = 500, kidsShelf = true)).items)
        assertNotNull("the demo's cartoon studio earns a tile", makers.firstOrNull { it.name == "Paper Kite Animation" })
        val one = base.of(makers.first { it.name == "Paper Kite Animation" })
        val theirs = demo.query(CatalogQuery(type = "movie", rules = one.rules("movie"), anyOf = one.anyOf(), limit = 200, kidsShelf = true)).items
        assertTrue(theirs.isNotEmpty() && theirs.all { "Paper Kite Animation" in it.studios })
    }
}
