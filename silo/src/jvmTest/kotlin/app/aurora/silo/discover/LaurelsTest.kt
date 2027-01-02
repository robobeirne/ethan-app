package app.aurora.silo.discover

import app.aurora.silo.DemoCatalog
import app.aurora.silo.Item
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LaurelsTest {
    @Test fun theTableHoldsTheCeremonyOfMarch2026() {
        assertEquals(98, Laurels.newest)
        // One Battle After Another, Best Picture of that night.
        assertTrue(Laurels.named.any { it.bestPicture && it.year == 2025 })
    }

    @Test fun wellKnownFilmsCountAsTheAcademyCounts() {
        val titanic = Laurels.of("tt0120338")!!
        assertEquals(11, titanic.wins); assertEquals(14, titanic.nominations); assertTrue(titanic.bestPicture)
        assertEquals("Won 11 Oscars, including Best Picture. 14 nominations.", titanic.line)
        assertEquals("Titanic", titanic.title); assertEquals(1997, titanic.year)
        val kings = Laurels.of("tt0167260")!!
        assertEquals("Won 11 Oscars, including Best Picture.", kings.line)
        val lalaland = Laurels.of("tt3783958")!!
        assertEquals(6, lalaland.wins); assertEquals(14, lalaland.nominations); assertFalse(lalaland.bestPicture); assertTrue(lalaland.bestPictureNominee)
        assertEquals("Won 6 Oscars, including Best Director. 14 nominations.", lalaland.line)
        // Two songs of one film: two nominations, one name.
        assertEquals(listOf("Best Picture", "Best Actor", "Best Original Screenplay", "Best Film Editing", "Best Original Song", "Best Costume Design", "Best Sound"), lalaland.lostNames)
    }

    @Test fun theLineSaysOneThingForEachCase() {
        fun l(won: String, lost: String) = Laurel("tt1", won, lost, emptyMap()).line
        assertEquals("Won 1 Oscar, for Best Actress.", l("A", ""))
        assertEquals("Won 1 Oscar, for Best Actress. 3 nominations.", l("A", "Pw"))
        assertEquals("Won 4 Oscars, including Best Picture. 9 nominations.", l("PDCM", "AsWEV"))
        assertEquals("Nominated for 1 Oscar, for Best Cinematography.", l("", "C"))
        assertEquals("Nominated for 2 Oscars, including Best Picture.", l("", "PI"))
        // A prize of the early years that has no plain name is counted and not named.
        assertEquals("Won 1 Oscar.", l("x", ""))
        assertEquals("Won 2 Oscars, including Best Score.", l("Mx", ""))
    }

    @Test fun peopleAreFoundByNameWithinTheFilm() {
        val film = Laurels.of("tt0111161")!! // seven nominations, no win
        assertEquals(0, film.wins); assertEquals(7, film.nominations)
        assertEquals(Honour.Nominated, film.honour("Morgan Freeman"))
        assertEquals(Honour.Nominated, film.honour("morgan  FREEMAN"))
        assertEquals(Honour.Nominated, film.honour("Frank Darabont"))
        assertNull(film.honour("Tim Robbins"))
        val nineteen = Laurels.of("tt0109830")!! // Forrest Gump
        assertEquals(Honour.Won, nineteen.honour("Tom Hanks")); assertEquals(Honour.Won, nineteen.honour("Robert Zemeckis")); assertEquals(Honour.Nominated, nineteen.honour("Gary Sinise"))
        // A mark on a letter does not part two spellings of one name.
        assertEquals("penelopecruz", Laurels.fold("Penélope Cruz")); assertEquals("renee", Laurels.fold("Renée")); assertEquals("bjork", Laurels.fold("Björk")); assertEquals("strasse", Laurels.fold("Straße"))
        assertEquals(Honour.Won, Laurels.of("tt0497465")!!.honour("Penelope Cruz"))
        // The winner of one film is not a winner on another.
        assertNull(titanicHonour("Tom Hanks"))
    }
    private fun titanicHonour(name: String) = Laurels.of("tt0120338")!!.honour(name)

    @Test fun onlyAnImdbIdOfAFilmFindsAnything() {
        assertNull(Laurels.of(null as String?)); assertNull(Laurels.of("")); assertNull(Laurels.of("0120338")); assertNull(Laurels.of("tt")); assertNull(Laurels.of("tt12x"))
        assertNull(Laurels.of("tt9999999999"))
        assertEquals(11, Laurels.of(" tt0120338 ")?.wins)
        assertNull(Laurels.of(Item("s", "series", "A Series", imdbId = "tt0120338")))
        assertEquals(11, Laurels.of(Item("m", "movie", "Titanic", imdbId = "tt0120338"))?.wins)
    }

    @Test fun honoraryAndTechnicalAwardsAreNotCounted() {
        // Star Wars: six competitive wins of ten nominations. Its Special Achievement Award is not a nomination.
        val starWars = Laurels.of("tt0076759")!!
        assertEquals(6, starWars.wins); assertEquals(10, starWars.nominations)
    }

    @Test fun theQuestionsAskForNamesSixtyAtATime() {
        val q = Laurels.queries()
        assertTrue("${q.size} questions", q.size in 10..40)
        assertTrue(q.all { it.type == "movie" && it.anyOf.single().size <= Sagas.MAX_RULES && it.rules.isEmpty() })
        assertTrue(q.any { query -> query.anyOf.single().any { it.op == "is" && it.value == JsonPrimitive("Titanic") } })
        // Short films are not asked for: a library seldom holds one, and each costs a rule.
        val asked = q.flatMap { it.anyOf.single() }.map { (it.value as JsonPrimitive).content }.toSet()
        assertFalse("Bao" in asked)
    }

    @Test fun theRowsSortWinnersByPrizesAndNomineesByYear() {
        val cards = listOf(
            Item("1", "movie", "La La Land", year = 2016, imdbId = "tt3783958"),
            Item("2", "movie", "Titanic", year = 1997, imdbId = "tt0120338"),
            Item("3", "movie", "The Shawshank Redemption", year = 1994, imdbId = "tt0111161"),
            // Another film of the same name: its IMDb id is not the winner's.
            Item("4", "movie", "Titanic", year = 1953, imdbId = "tt0046435"),
            Item("5", "movie", "Nobody Knows This One", year = 2001, imdbId = "tt0000001"),
            // A card without an id is matched by name and year.
            Item("6", "movie", "Parasite", year = 2019),
            Item("7", "movie", "Parasite", year = 1982),
            Item("2", "movie", "Titanic", year = 1997, imdbId = "tt0120338"),
            Item("8", "series", "Titanic", year = 1997),
        )
        val (winners, nominees) = Laurels.rows(cards).let { it[0] to it[1] }
        assertEquals(Laurels.WINNERS, winners.id); assertEquals("Oscar winners on your shelf", winners.title)
        assertEquals(listOf("2", "1", "6", "4"), winners.items.map { it.id }) // 11, 6, 4 and 1: the 1953 Titanic won for its screenplay
        assertEquals("Nominated for Best Picture", nominees.title)
        assertEquals(listOf("6", "1", "2", "3"), nominees.items.map { it.id })
    }

    @Test fun theDemoLibraryHasItsOwnInventedPrizes() = runBlocking {
        val demo = DemoCatalog(0)
        val meridian = Laurels.of(demo.item("m15"))!!
        assertEquals("Won 4 Oscars, including Best Picture. 9 nominations.", meridian.line)
        assertEquals(Honour.Won, meridian.honour("Dario Cortese")); assertEquals(Honour.Nominated, meridian.honour("Noor Haddad")); assertNull(meridian.honour("Rui Andrade"))
        assertNull(Laurels.of(demo.item("m0")))
        assertEquals("Nominated for 1 Oscar, for Best Cinematography.", Laurels.of(demo.item("m8"))!!.line)
        val (winners, nominees) = Laurels.rows(demo, demo = true).let { it[0] to it[1] }
        assertEquals(listOf("Meridian", "Hanul", "A Quiet Harbour"), winners.items.map { it.title })
        assertEquals(listOf("La Grève", "A Quiet Harbour", "Meridian"), nominees.items.map { it.title })
        // A real server is never asked for the demo's films: one of its own might bear the name.
        val real = Laurels.queries().flatMap { it.anyOf.single() }.map { (it.value as JsonPrimitive).content }
        assertFalse("Hanul" in real); assertTrue("Hanul" in Laurels.queries(demo = true).flatMap { it.anyOf.single() }.map { (it.value as JsonPrimitive).content })
        assertTrue(Laurels.rows(demo).first().items.isEmpty())
    }

    @Test fun aPosterSaysWhatTheFilmDidAndThePageSaysItInFull() {
        val titanic = Item("2", "movie", "Titanic", year = 1997, imdbId = "tt0120338")
        assertEquals("Won 11 of 14", Laurels.caption(Laurels.WINNERS, titanic))
        assertEquals("Won Best Picture", Laurels.caption(Laurels.NOMINEES, titanic))
        assertEquals("Won 11", Laurels.caption(Laurels.WINNERS, Item("3", "movie", "The Return of the King", year = 2003, imdbId = "tt0167260")))
        assertEquals("Nominated", Laurels.caption(Laurels.NOMINEES, Item("4", "movie", "The Shawshank Redemption", year = 1994, imdbId = "tt0111161")))
        assertNull(Laurels.caption(Laurels.WINNERS, Item("5", "movie", "Nobody Knows This One", year = 2001, imdbId = "tt0000001")))
        assertEquals("Won 1: Best Actress.\nNominated as well for 2: " + Laurels.names("Pw").joinToString(", ") + ".", Laurels.told(Laurel("tt1", "A", "Pw", emptyMap())))
        assertEquals("Nominated for 1: Best Cinematography.", Laurels.told(Laurel("tt1", "", "C", emptyMap())))
        assertEquals("Won 1: a prize of its year.", Laurels.told(Laurel("tt1", "x", "", emptyMap())))
        assertEquals(2026, Laurels.newestYear)
    }

    @Test fun aServerThatAnswersNothingIsNotAnEmptyShelf() = runBlocking {
        val deaf = object : app.aurora.silo.Catalog by DemoCatalog(0) {
            var asked = 0
            override suspend fun query(q: app.aurora.silo.CatalogQuery): app.aurora.silo.ItemPage { asked++; throw java.io.IOException("no net") }
        }
        val failed = runCatching { Laurels.rows(deaf) }
        assertTrue(failed.exceptionOrNull() is java.io.IOException)
        assertEquals(Laurels.queries().size, deaf.asked)
        assertTrue(Laurels.ready); assertEquals("Nominated for Best Picture", Laurels.title(Laurels.NOMINEES)); assertEquals("Oscar winners on your shelf", Laurels.title(Laurels.WINNERS))
    }
}
