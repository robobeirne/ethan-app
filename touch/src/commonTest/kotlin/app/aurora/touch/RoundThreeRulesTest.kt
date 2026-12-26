package app.aurora.touch

import androidx.compose.runtime.saveable.SaverScope
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.silo.MediaRequest
import app.aurora.silo.RequestDownload
import app.aurora.silo.offline.DownloadCapability
import app.aurora.silo.offline.QualityOption
import app.aurora.touch.library.dayWord
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Words, orders and marks that many pages share. */
class RoundThreeRulesTest {
    @BeforeTest fun fresh() = Changed.clear()
    @AfterTest fun away() = Changed.clear()

    @Test fun subtitlesAreKeptForEachSeriesAndTimingForEachFile() {
        val keep = object : Keep { val m = HashMap<String, String>(); override fun get(key: String) = m[key]; override fun set(key: String, value: String?) { if (value == null) m.remove(key) else m[key] = value } }
        val one = Item("e1", "episode", "One", seriesId = "s1"); val two = Item("e2", "episode", "Two", seriesId = "s1"); val other = Item("e9", "episode", "Nine", seriesId = "s9")
        val mine = TextMemory(keep, "p1")
        assertNull(mine.of(one))
        mine.put(one, TextPick(true, null, null)); assertEquals(TextPick(true, null, null), TextMemory(keep, "p1").of(two), "Off holds in the next episode, on another day")
        assertNull(mine.of(other)); assertNull(TextMemory(keep, "p2").of(one), "another profile has its own")
        mine.put(two, TextPick(false, "fr", "French\tSDH")); assertEquals(TextPick(false, "fr", "French SDH"), mine.of(one))
        mine.time("e1/7", -500); mine.time("e1/8", 250); assertEquals(-500, mine.time("e1/7")); assertEquals(250, mine.time("e1/8"))
        mine.time("e1/7", 0); assertNull(mine.time("e1/7")); assertEquals(250, mine.time("e1/8"))
        assertTrue(mine.says(one)); assertFalse(mine.says(two), "it is said once")
    }

    @Test fun aSearchIsRememberedForOneProfileAndALittleWhile() {
        val time = kotlin.time.TestTimeSource()
        val env = object : TouchEnv {
            override val brandName = "Test"; override val builtInServer = ""; override val version = "1"
            override val store = app.aurora.silo.InMemorySessionStore("test")
            override val silo get() = error("no server here"); override val demoCatalog get() = error("no library here")
            override var demo = false
            override val playbacks = kotlinx.coroutines.flow.MutableStateFlow(0)
            override fun play(item: Item, request: app.aurora.silo.PlayRequest) = Unit
        }
        val found = listOf(Item("m1", "movie", "Harbour Lights"))
        val was = SearchMemo.clock
        try {
            SearchMemo.clock = time
            env.store.profile = app.aurora.silo.Profile("p1", "Sam"); SearchMemo.put(env, "harbour", found)
            assertEquals(found, SearchMemo.get(env, "harbour")); assertNull(SearchMemo.get(env, "harb"))
            env.store.profile = app.aurora.silo.Profile("p2", "Robin"); assertNull(SearchMemo.get(env, "harbour"), "the next profile asks for itself")
            env.store.profile = app.aurora.silo.Profile("p1", "Sam"); env.demo = true; assertNull(SearchMemo.get(env, "harbour"), "nor does the demo show it"); env.demo = false
            assertEquals(found, SearchMemo.get(env, "harbour"))
            time += kotlin.time.Duration.parse("121s"); assertNull(SearchMemo.get(env, "harbour"), "what is on the server changes")
            SearchMemo.put(env, "harbour", found); clearTheTable(); assertNull(SearchMemo.get(env, "harbour"), "gone at a switch and at sign-out")
        } finally { SearchMemo.clock = was; SearchMemo.clear() }
    }

    @Test fun aBoxSetGoesOnByTheDayEachCameOut() {
        val set = app.aurora.silo.BoxSet("b", items = listOf(Item("c", "movie", "C", releaseDate = "2010-01-01"), Item("a", "movie", "A", releaseDate = "2001-05-01"), Item("b", "movie", "B", releaseDate = "2004-05-01")))
        assertEquals("b", set.after("a")?.id); assertEquals("c", set.after("b")?.id); assertNull(set.after("c")); assertNull(set.after("nobody"))
        assertEquals(listOf("1 film", "42 films", "3 series", "2 titles"), listOf(countWords(1, "movie"), countWords(42, "movie"), countWords(3, "series"), countWords(2, null)))
    }

    private fun episode(n: Int, season: Int = 1, at: Double = 0.0, played: Boolean = false) =
        Item("s1-$season-$n", "episode", "Part $n", seriesId = "s1", seasonNumber = season, episodeNumber = n, positionSeconds = at, durationSeconds = 2_400.0, userState = app.aurora.silo.UserState(played = played), airDate = "2026-03-09")

    @Test fun aDayIsSaidTheSameWayEverywhere() {
        val today = LocalDate(2026, 12, 25)
        assertEquals("today", dayWord("2026-12-25", today)); assertEquals("tomorrow", dayWord("2026-12-26T21:00:00Z", today)); assertEquals("yesterday", dayWord("2026-12-24", today))
        assertEquals("8 Dec", dayWord("2026-12-08", today)); assertEquals("8 Dec 2025", dayWord("2025-12-08", today)); assertEquals("soon", dayWord("soon", today))
    }

    @Test fun anEpisodeIsSpokenWithAllItsLineShows() {
        assertEquals("Resume. Episode 3, Part 3. 25% watched. 40 minutes. Aired 9 Mar 2026. The storm lands", spokenEpisode(episode(3, at = 600.0), now = true, "The storm lands."))
        assertTrue(spokenEpisode(episode(4), now = true, null).startsWith("Up next. Episode 4, Part 4. 40 minutes"))
        assertTrue("Watched" in spokenEpisode(episode(1, played = true), now = false, null))
    }

    private val list = listOf(Item("a", "movie", "The Zebra", ratingImdb = 6.0), Item("b", "series", "Anchor", ratingImdb = 8.0), Item("c", "movie", "Beacon", ratingImdb = 7.0, userState = app.aurora.silo.UserState(played = true)))

    @Test fun myListKeepsTheOrderAddedAndSortsAndSifts() {
        fun ids(sort: String = "added", type: String? = null, unseen: Boolean = false) = listOrder(list, sort, type, unseen).map { it.id }
        assertEquals(listOf("a", "b", "c"), ids()); assertEquals(listOf("b", "c", "a"), ids("az")); assertEquals(listOf("b", "c", "a"), ids("score"))
        assertEquals(listOf("a", "c"), ids(type = "movie")); assertEquals(listOf("b"), ids(type = "series")); assertEquals(listOf("a", "b"), ids(unseen = true))
        Changed.mark(listOf(list[0]), true)
        assertEquals(listOf("b"), ids(unseen = true), "a title marked just now is seen")
    }

    @Test fun theTitleOfTheBigPictureStandsNowhereElseInTheRowsThatResume() {
        val lead = list[0]
        val rows = listOf(HomeSection("cw", "Continue watching", "continue_watching", items = listOf(lead)), HomeSection("nu", "Next up", "next_up", items = listOf(lead, list[1])), HomeSection("new", "New", "recently_added", items = list))
        val left = onceEach(rows, lead)
        assertEquals(listOf("nu", "new"), left.map { it.id }, "a row that held nothing else goes")
        assertEquals(listOf("b"), left[0].items.map { it.id }); assertEquals(3, left[1].items.size)
        assertEquals(rows, onceEach(rows, null))
    }

    @Test fun aRequestSaysWhatItMeans() {
        fun on(percent: Int?) = MediaRequest("r", status = "downloading", download = RequestDownload(percent = percent))
        assertEquals("On its way to your server, 43%", cardWord(on(43))); assertEquals("On its way to your server", cardWord(on(null)))
        assertEquals(MediaRequest("r").cardText, cardWord(MediaRequest("r")))
    }

    private val cap = DownloadCapability("available", true, true, listOf("original", "10mbps", "2mbps"), listOf(QualityOption("original"), QualityOption("10mbps", kbps = 10_000), QualityOption("2mbps", kbps = 2_000)), true, true)

    @Test fun aDownloadSaysWhatDoesNotFit() {
        val sizes = sizesOf(cap, 60_000_000_000, 7_200.0)
        assertEquals(60_000_000_000, sizes.first { it.first == "original" }.second)
        assertTrue(sizes.first { it.first == "10mbps" }.second!! in 8_000_000_000..11_000_000_000, "$sizes")
        assertTrue(sizeWords(cap, "original", 60_000_000_000, 40_000_000_000).contains("Needs 20.0 GB more"), sizeWords(cap, "original", 60_000_000_000, 40_000_000_000))
        assertFalse("Needs" in sizeWords(cap, "2mbps", 2_000_000_000, 40_000_000_000)); assertFalse("Needs" in sizeWords(cap, "original", null, 1))
        assertEquals(500_000_000, sizesOf(cap, 500_000_000, 7_200.0).first { it.first == "10mbps" }.second, "a copy is never larger than its file")
    }

    @Test fun undoOfASeasonLeavesTheMarksThatStoodBefore() {
        val one = episode(1); val two = episode(2, at = 600.0); val other = episode(1, season = 2)
        Changed.mark(listOf(one), true)
        val back = Changed.markAll("s1", 1, false)
        assertFalse(Changed.played(one)); assertNull(Changed.progress(two), "a mark clears the place"); assertFalse(Changed.played(other))
        back()
        assertTrue(Changed.played(one), "the episode marked by hand is marked again"); assertEquals(0.25f, Changed.progress(two))
        val all = Changed.markAll("s1", null, true)
        assertTrue(Changed.played(two) && Changed.played(other)); all()
        assertFalse(Changed.played(two) || Changed.played(other)); assertTrue(Changed.played(one))
    }

    /** With no Undo left to come nothing runs here: what is sent is tested on the phone. */
    @Test fun undoStacks() {
        val out = ArrayList<String>()
        Notice.settle()
        fun remove(id: String) { out += id; Notice.undoable("$id removed", { out -= id }, many = "removed", commit = null) }
        remove("a"); assertEquals("a removed", Notice.text)
        remove("b"); assertEquals("2 removed", Notice.text)
        Notice.undoable("Marked as watched", {}, many = "marked as watched", commit = null); assertEquals("Marked as watched", Notice.text)
        Notice.takeBack(); assertEquals(listOf("a", "b"), out, "another kind of act has an Undo of its own"); assertNull(Notice.line)
        out.clear(); remove("a"); remove("b")
        Notice.takeBack(); assertEquals(emptyList<String>(), out, "one Undo brings back every one of a kind"); assertNull(Notice.line)
        remove("a"); Notice.show("Saved"); assertEquals("Saved", Notice.text)
        assertNotNull(Notice.line!!.undo, "a plain line stands beside the one that can be taken back"); assertEquals(listOf("a"), out)
        Notice.takeBack(); assertEquals(emptyList<String>(), out); assertEquals("Saved", Notice.text); assertNull(Notice.line!!.undo)
        Notice.settle()
    }
}
