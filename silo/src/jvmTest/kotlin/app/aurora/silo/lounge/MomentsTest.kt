package app.aurora.silo.lounge

import app.aurora.silo.Item
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MomentsTest {
    private val film = Item("m1", type = "movie", title = "The Long Harbour", backdropUrl = "/b/m1.jpg")
    private val episode = Item("e4", type = "episode", title = "The Name on the Wall", seriesId = "s1", seriesTitle = "Tidewater", seasonNumber = 1, episodeNumber = 4, stillUrl = "/s/e4.jpg")

    @Test fun theAppProposesANameFromThePlace() {
        assertEquals("Moment at 41:07", Moments.propose(2467.0))
        assertEquals("Moment at 1:02:10", Moments.propose(3730.9))
        assertEquals("Moment at 0:00", Moments.propose(-3.0))
    }

    @Test fun aMomentKeepsTitleEpisodeAndPlace() {
        val m = Moments.of(episode, 754.6, now = 1000)
        assertEquals("Tidewater", m.title)
        assertTrue(m.episode.orEmpty(), m.episode!!.endsWith("The Name on the Wall"))
        assertEquals("s1", m.series); assertEquals(1, m.season); assertEquals(4, m.number)
        assertEquals(754.0, m.at, 0.0)
        assertEquals("Moment at 12:34", m.name)
        assertEquals("/s/e4.jpg", m.picture)
        val f = Moments.of(film, 3730.0, now = 2000)
        assertEquals("The Long Harbour", f.title); assertNull(f.episode); assertNull(f.series)
        assertEquals("1:02:10", f.line)
    }

    @Test fun theSameSecondIsKeptOnceUnderItsName() {
        var all = Moments.add(emptyList(), Moments.of(film, 100.2, 1))
        all = Moments.rename(all, all[0].id, "The storm")
        all = Moments.add(all, Moments.of(film, 100.9, 50))
        assertEquals(1, all.size)
        assertEquals("The storm", all[0].name)
        assertEquals("saved again, it counts as new", 50L, all[0].saved)
    }

    @Test fun pastTwoHundredTheOldestGoes() {
        var all = emptyList<Moment>()
        repeat(205) { i -> all = Moments.add(all, Moments.of(film, i * 10.0, now = i.toLong())) }
        assertEquals(Moments.MOST, all.size)
        assertEquals("the five oldest went", 5L, all.minOf { it.saved })
        assertEquals(204L, Moments.newest(all).first().saved)
    }

    @Test fun renameTrimsAndAnEmptyNameGivesTheFirstOneBack() {
        val all = Moments.add(emptyList(), Moments.of(film, 2467.0, 1))
        val id = all[0].id
        assertEquals("The storm breaks", Moments.rename(all, id, "  The   storm\tbreaks ")[0].name)
        assertEquals("Moment at 41:07", Moments.rename(Moments.rename(all, id, "x"), id, "   ")[0].name)
        assertEquals(Moments.NAME_MOST, Moments.rename(all, id, "a".repeat(300))[0].name.length)
        assertEquals("another id changes nothing", all, Moments.rename(all, "nobody", "x"))
    }

    @Test fun aTitlePageListsItsMomentsInTheOrderTheyCome() {
        val e2 = episode.copy(id = "e2", episodeNumber = 2)
        var all = emptyList<Moment>()
        all = Moments.add(all, Moments.of(episode, 900.0, 1))
        all = Moments.add(all, Moments.of(e2, 1200.0, 2))
        all = Moments.add(all, Moments.of(episode, 30.0, 3))
        all = Moments.add(all, Moments.of(film, 60.0, 4))
        assertEquals(listOf("e2@1200", "e4@30", "e4@900"), Moments.ofTitle(all, "s1").map { it.id })
        assertEquals(listOf("m1@60"), Moments.ofTitle(all, "m1").map { it.id })
        assertEquals(listOf("e4@30", "e4@900"), Moments.ofItem(all, "e4").map { it.id })
        assertEquals("the newest first on the page of all", listOf("m1@60", "e4@30", "e2@1200", "e4@900"), Moments.newest(all).map { it.id })
        assertEquals(3, Moments.remove(all, "e4@30").size)
    }

    @Test fun okPlaysFromFiveSecondsBefore() {
        assertEquals(95.0, Moments.startAt(Moments.of(film, 100.0, 1)), 0.0)
        assertEquals(0.0, Moments.startAt(Moments.of(film, 3.0, 1)), 0.0)
    }

    @Test fun ticksStandWhereTheMomentsAre() {
        val all = Moments.add(Moments.add(emptyList(), Moments.of(film, 1800.0, 1)), Moments.of(film, 9000.0, 2))
        assertEquals(listOf(0.25f, 1f), Moments.ticks(all, "m1", 7200.0))
        assertEquals(emptyList<Float>(), Moments.ticks(all, "m1", 0.0))
        assertEquals(emptyList<Float>(), Moments.ticks(all, "other", 7200.0))
    }

    @Test fun whatIsSavedReadsBackAndRubbishIsAnEmptyList() {
        val all = Moments.add(Moments.add(emptyList(), Moments.of(film, 1800.0, 1)), Moments.of(episode, 12.0, 2))
        assertEquals(all, Moments.decode(Moments.encode(all)))
        assertEquals(emptyList<Moment>(), Moments.decode(null))
        assertEquals(emptyList<Moment>(), Moments.decode(""))
        assertEquals(emptyList<Moment>(), Moments.decode("{not json"))
        assertEquals("a field of a later version is passed over", 1, Moments.decode("""[{"id":"a@1","item":"a","title":"A","at":1.0,"name":"n","saved":5,"colour":"red"}]""").size)
        assertEquals("a moment with no title is dropped", 0, Moments.decode("""[{"id":"@1","item":"","title":"A","at":1.0,"name":"n","saved":5}]""").size)
    }

    @Test fun onlyAJumpOfMoreThanThirtySecondsOffersTheWayBack() {
        assertNull(JumpUndo.home(null, 100.0, 130.0))
        assertEquals(100.0, JumpUndo.home(null, 100.0, 130.5)!!, 0.0)
        assertEquals(100.0, JumpUndo.home(null, 100.0, 20.0)!!, 0.0)
        assertEquals("a row of jumps keeps the first place", 100.0, JumpUndo.home(100.0, 900.0, 1500.0)!!, 0.0)
        assertNull("back near where it began: nothing to go back to", JumpUndo.home(100.0, 900.0, 110.0))
        assertEquals("Back to 41:07", JumpUndo.label(2467.0))
        assertEquals(8_000L, JumpUndo.STAYS_MS)
    }
}
