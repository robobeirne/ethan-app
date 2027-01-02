package app.aurora.silo.discover

import app.aurora.silo.Catalog
import app.aurora.silo.DemoCatalog
import app.aurora.silo.HistoryWatch
import app.aurora.silo.Item
import app.aurora.silo.ItemPage
import app.aurora.silo.PageInfo
import app.aurora.silo.PlayRequest
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.junit.Test

private fun assertTrue(c: Boolean, m: String? = null) = org.junit.Assert.assertTrue(m, c)
private fun assertFalse(c: Boolean, m: String? = null) = org.junit.Assert.assertFalse(m, c)
private fun assertEquals(e: Any?, a: Any?, m: String? = null) = org.junit.Assert.assertEquals(m, e, a)
private fun assertNull(a: Any?, m: String? = null) = org.junit.Assert.assertNull(m, a)
private fun assertSame(e: Any?, a: Any?, m: String? = null) = org.junit.Assert.assertSame(m, e, a)
private fun <T : Any> assertNotNull(a: T?): T { org.junit.Assert.assertNotNull(a); return a!! }

/** The desk the TV and the touch screens share: one reading of a series for its page, its grid and the card before an episode. */
class SeriesDeskTest {
    private val demoLibrary = DemoCatalog(0)

    /** A host over the demo library, with every answer a test may want to change. */
    private inner class Host(override var catalog: Catalog = demoLibrary) : SeriesHost {
        override var who = "alex"
        override var tick = 0
        override var today = LocalDate(2027, 1, 15)
        override var demo = true
        override var guide: TvMaze? = null
        override var timeLeft = true
        var hold = true
        override fun mayHold(request: PlayRequest) = hold
        override var paceBook = ""
        var saves = 0
        override suspend fun savePace(saved: String) { paceBook = saved; saves++ }
    }

    private fun desk(host: Host) = SeriesDesk(host, zone = { TimeZone.UTC }).also { it.demoCards = true }
    private val s4 = runBlocking { demoLibrary.item("s4") }

    @Test fun aSeriesIsReadOnceAndKeptUntilSomethingIsWatched(): Unit = runBlocking {
        val host = Host()
        val desk = desk(host)
        assertNull(desk.factsNow("s4"), "nothing is known before the first reading")
        val first = desk.facts(s4)
        assertEquals(4, first.grid.rows.size)
        assertTrue(first.left!!.startsWith("3 seasons, 21 episodes, 17 hours left."), first.left)
        assertSame(first, desk.facts(s4), "the second asker has the first reading")
        assertSame(first, desk.factsNow("s4"))
        host.tick++
        assertNull(desk.factsNow("s4"), "an episode finished: the reading is stale")
        assertSame(first, desk.factsBefore("s4"), "but it still stands while the fresh one is read")
        val second = desk.facts(s4)
        assertFalse(first === second)
        host.who = "sam"
        assertNull(desk.factsBefore("s4"), "what was read for one viewer is not shown to another")
    }

    @Test fun manyAskersAtOnceShareOneReading(): Unit = runBlocking {
        var asked = 0
        val counting = object : Catalog by demoLibrary { override suspend fun seasons(seriesId: String) = demoLibrary.seasons(seriesId).also { asked++ } }
        val desk = desk(Host(counting))
        val all = (1..6).map { async { desk.facts(s4) } }.awaitAll()
        assertTrue(all.all { it === all.first() })
        assertEquals(1, asked, "the seasons were asked for once")
    }

    @Test fun withTheSettingOffNoLineIsMadeAndNoBookIsKept(): Unit = runBlocking {
        val host = Host().also { it.timeLeft = false; it.demo = false }
        assertNull(desk(host).facts(s4).left)
        assertEquals(0, host.saves)
    }

    @Test fun outsideTheDemoTheLookIsNotedInThePaceBook(): Unit = runBlocking {
        val host = Host().also { it.demo = false }
        val facts = desk(host).facts(s4)
        assertEquals("3 seasons, 21 episodes, 17 hours left.", facts.left, "a book one look old knows no pace")
        assertEquals(1, host.saves)
        assertTrue("s4=10@" in host.paceBook, host.paceBook)
    }

    @Test fun aGuideIsAskedOnlyWhereTheHostOffersOne(): Unit = runBlocking {
        val host = Host()
        assertTrue(desk(host).facts(s4).grid.rows.all { it.aired == null }, "no guide, no count")
        host.guide = TvMaze(object : app.aurora.silo.SiloTransport { override suspend fun send(request: app.aurora.silo.SiloRequest): app.aurora.silo.SiloResponse = error("the demo asks nobody") })
        val guided = desk(host).facts(s4).grid
        assertEquals("8 of 9", guided.row(4)?.count)
        assertEquals("7 of 8", guided.row(3)?.count)
    }

    @Test fun afterWeeksAwayTheStartIsHeldOnceForACard(): Unit = runBlocking {
        val desk = desk(Host())
        val request = PlayRequest("s4e2x3")
        assertFalse(desk.plain(request), "history has to be asked")
        val recap = assertNotNull(desk.recap(request))
        assertEquals(listOf("s4e1x8", "s4e2x1", "s4e2x2"), recap.episodes.map { it.id })
        assertTrue(recap.away >= 21)
        assertTrue(desk.plain(request), "greeted: the next start goes straight in")
        assertNull(desk.recap(PlayRequest("s4e2x4")))
    }

    @Test fun aSeriesGivenInPlaceOfItsEpisodePlaysItsNextOne(): Unit = runBlocking {
        val recap = assertNotNull(desk(Host()).recap(PlayRequest("s4"), s4))
        assertEquals("s4e2x3", recap.starting.id)
    }

    @Test fun watchedLatelyThereIsNoCardAndHistoryIsNotAskedTwice(): Unit = runBlocking {
        var asked = 0
        val counting = object : Catalog by demoLibrary { override suspend fun watchHistory(cursor: String?, limit: Int) = demoLibrary.watchHistory(cursor, limit).also { asked++ } }
        val desk = desk(Host(counting).also { it.today = LocalDate(2026, 12, 20) })
        assertNull(desk.recap(PlayRequest("s4e2x3")))
        assertNull(desk.recap(PlayRequest("s4e2x4")), "nor for the episode after it")
        assertEquals(1, asked, "the day is known now")
    }

    @Test fun whatIsNeverHeld(): Unit = runBlocking {
        val host = Host()
        val desk = desk(host)
        assertTrue(desk.plain(PlayRequest("s4e2x3", shuffleId = "x")), "a shuffle")
        assertTrue(desk.plain(PlayRequest("s4e2x3", channelId = "c")), "a channel")
        assertTrue(desk.plain(PlayRequest("m0"), demoLibrary.item("m0")), "a film the page holds")
        assertNull(desk.recap(PlayRequest("m0")), "a film nobody has told the desk about")
        assertNull(desk.recap(PlayRequest("s4e1x1")), "the first episode of a series")
        host.hold = false
        assertTrue(desk.plain(PlayRequest("s4e2x3")), "with the setting off")
        host.hold = true
        desk.demoCards = false
        assertTrue(desk.plain(PlayRequest("s4e2x3")), "in the demo, whose history has fixed dates")
    }

    @Test fun aSeriesFarDownTheHistoryIsFoundOnALaterPage(): Unit = runBlocking {
        val asked = mutableListOf<String?>()
        fun card(id: String, at: String) = Item(id, "series", id, watch = HistoryWatch("x", at))
        val paged = object : Catalog by demoLibrary {
            override suspend fun watchHistory(cursor: String?, limit: Int): ItemPage {
                asked += cursor
                return when (cursor) {
                    null -> ItemPage((1..100).map { card("other$it", "2027-01-10T20:00:00Z") }, PageInfo(true, "two"))
                    "two" -> ItemPage(listOf(card("s4", "2026-11-01T20:00:00Z")), PageInfo(false, null))
                    else -> error("no page $cursor")
                }
            }
        }
        val recap = assertNotNull(desk(Host(paged).also { it.demo = false }).recap(PlayRequest("s4e2x3")))
        assertEquals(listOf(null, "two"), asked)
        assertEquals("2 months since you last watched", recap.awayWords)
    }

    @Test fun aSeriesHistoryDoesNotKnowHasNoCard(): Unit = runBlocking {
        val empty = object : Catalog by demoLibrary { override suspend fun watchHistory(cursor: String?, limit: Int) = ItemPage(emptyList()) }
        assertNull(desk(Host(empty).also { it.demo = false }).recap(PlayRequest("s4e2x3")))
    }

    @Test fun aServerThatFailsHoldsNothing(): Unit = runBlocking {
        val broken = object : Catalog by demoLibrary { override suspend fun watchHistory(cursor: String?, limit: Int): ItemPage = error("down") }
        assertNull(desk(Host(broken).also { it.demo = false }).recap(PlayRequest("s4e2x3")))
    }

    @Test fun thePauseLineNamesTheEpisodeAndTheSeries(): Unit = runBlocking {
        val desk = desk(Host())
        val line = assertNotNull(desk.pauseLine(demoLibrary.item("s4e2x3")))
        assertTrue(Regex("IMDb \\d\\.\\d, series average \\d\\.\\d").matches(line), line)
        assertNull(desk.pauseLine(demoLibrary.item("m0")), "a film has none")
    }
}
