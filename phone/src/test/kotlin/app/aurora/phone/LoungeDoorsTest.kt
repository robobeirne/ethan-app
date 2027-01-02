package app.aurora.phone

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import app.aurora.silo.CatalogQuery
import app.aurora.silo.Rules
import app.aurora.silo.lounge.Ladder
import app.aurora.silo.lounge.MapFit
import app.aurora.silo.lounge.Passport
import app.aurora.silo.lounge.SeenDeck
import app.aurora.silo.lounge.Swipe
import app.aurora.silo.lounge.World
import app.aurora.touch.DuelTable
import app.aurora.touch.Page
import app.aurora.touch.SeenTable
import app.aurora.touch.TitleAsked
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What the three newest doors of the Lounge share: the demo library, a way in, and pictures named by the window. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class LoungeDoorsBase(protected val device: String) {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Before fun fresh() { app.aurora.touch.clearTheTable(); SeenTable.forget(); DuelTable.forget(); app.aurora.touch.library.Books.forget() }
    @After fun away() { app.aurora.touch.clearTheTable(); SeenTable.forget(); DuelTable.forget() }

    protected val graph get() = (RuntimeEnvironment.getApplication() as PhoneApp).graph
    protected val demo get() = graph.demoCatalog
    protected fun item(id: String) = runBlocking { demo.item(id) }
    protected fun words(t: String) = hasText(t, substring = true) or hasContentDescription(t, substring = true)
    protected fun shows(m: SemanticsMatcher) = rule.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    protected fun shows(t: String) = shows(words(t))
    protected fun waitFor(t: String) = rule.orPicture(this) { rule.waitUntilAtLeastOneExists(words(t), 10_000) }
    protected fun tap(m: SemanticsMatcher) { rule.onAllNodes(m and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }
    protected fun tap(t: String) = tap(hasText(t) or hasContentDescription(t))
    protected fun settle(ms: Long = 600) { rule.waitForIdle(); rule.mainClock.advanceTimeBy(ms); rule.waitForIdle() }
    protected fun snap(name: String) {
        rule.waitForIdle()
        repeat(4) { Thread.sleep(150); rule.mainClock.advanceTimeBy(400); rule.waitForIdle() }
        rule.hung()
        rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-058-$name.png")
    }
    protected fun into() { waitFor("Try the demo library"); tap("Try the demo library"); waitFor("Alex"); tap("Alex"); waitFor("Continue watching") }
    /** Opens a page as a link does. */
    protected fun open(p: Page) { val put = TitleAsked::class.java.methods.first { it.name.startsWith("setPage") }; rule.runOnUiThread { put.invoke(TitleAsked, p) }; rule.waitForIdle() }
    /** Every thing to tap on the screen has words for a screen reader and is 48 dp each way, as TouchLabelsTest asks of the main pages. */
    protected fun labelled(screen: String) {
        settle(1_000)
        val density = rule.density.density
        val window = rule.onAllNodes(isRoot()).onFirst().fetchSemanticsNode().boundsInWindow
        val findings = ArrayList<String>(); var looked = 0
        rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().forEach { n ->
            val box = n.boundsInWindow
            if (box.width <= 0f || box.height <= 0f || !box.overlaps(window)) return@forEach
            looked++
            val name = listOfNotNull(n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" "), n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }).filter { it.isNotBlank() }.joinToString(" ").ifBlank { null }
            if (name == null) findings += "$screen: nothing to read out at ${box.left.toInt()},${box.top.toInt()}"
            val touch = n.touchBoundsInRoot
            val whole = box.left >= 0 && box.top >= 0 && box.right <= window.right && box.bottom <= window.bottom
            if (whole && (touch.width / density < 47.5f || touch.height / density < 47.5f)) findings += "$screen: \"${name ?: "?"}\" is ${(touch.width / density).toInt()}x${(touch.height / density).toInt()} dp, under 48"
        }
        assertTrue("$screen: only $looked things to tap", looked >= 3)
        assertEquals(emptyList<String>(), findings)
    }
    protected fun until(what: String, test: () -> Boolean) = rule.orPicture(this) { try { rule.waitUntil(10_000) { rule.waitForIdle(); test() } } catch (e: Throwable) { throw AssertionError(what, e) } }
}

/** Cinema passport on a touch screen. */
abstract class PassportPageBase(device: String) : LoungeDoorsBase(device) {
    /** Finishes one film from each of [countries], and three episodes of the Norwegian series. */
    private fun travel(vararg countries: String) = runBlocking {
        for (c in countries) {
            if (c == "NO") {
                val show = demo.query(CatalogQuery(type = "series", rules = listOf(Rules.country(c)))).items.first()
                demo.episodes(show.id, 1).take(3).forEach { demo.setWatched(it.id, true) }
            } else demo.setWatched(demo.query(CatalogQuery(type = "movie", rules = listOf(Rules.country(c)), sort = "title", desc = false)).items.first().id, true)
        }
    }

    @Test fun theMapLightsUpAndAStampOpensItsShelf() {
        travel("FR", "DK", "US", "IE", "NO")
        val book = runBlocking { Passport.read(demo) }
        assertTrue("the demo profile has been to ${book.visited} countries", book.visited >= 5)
        into(); open(Page.Lounge("passport")); waitFor(book.headline)
        assertTrue(shows("Map of the world with your countries lit"))
        for (c in listOf("The world", "Europe", "Asia", "South America")) assertTrue("no chip for $c", shows(hasText(c) and hasClickAction()))
        snap("passport-world"); labelled("passport")
        tap(hasText("Europe")); settle(900)
        snap("passport-europe")
        // The stamps, continent by continent, each with what earned it.
        assertTrue(shows(hasContentDescription("Denmark. 1 film", substring = true)))
        assertTrue(shows(hasContentDescription("Norway. 1 series", substring = true)))
        rule.reach(rule.onAllNodes(hasContentDescription("Denmark. 1 film", substring = true)).onFirst()); snap("passport-stamps")
        tap(hasContentDescription("Denmark. 1 film", substring = true))
        waitFor("From Denmark")
        assertFalse(shows(book.headline))
        snap("passport-shelf")
        tap("Back"); waitFor(book.headline)
    }

    @Test fun aTapOnTheMapNamesTheCountry() {
        into(); open(Page.Lounge("passport")); waitFor("of 195 countries")
        assertTrue(shows("Tap a country on the map"))
        val map = rule.onAllNodes(hasContentDescription("Map of the world", substring = true)).onFirst()
        val size = map.fetchSemanticsNode().size
        val v = World.view(null)
        val fit = MapFit(v[0], v[1], v[2], v[3], size.width.toFloat(), size.height.toFloat())
        val brazil = World.byCode("BR")!!
        map.performTouchInput { click(Offset(fit.dx + brazil.centreX * fit.scale, fit.dy + brazil.centreY * fit.scale)) }
        settle()
        assertTrue("the country under the finger is named", shows("Brazil: "))
        snap("passport-tapped")
        // Open sea, further than a finger's width from any shore: nothing is chosen.
        val reach = 22f * rule.density.density / fit.scale
        val sea = (200 until World.WIDTH step 100).firstNotNullOf { x -> (200 until World.HEIGHT step 100).firstOrNull { y -> World.at(x.toFloat(), y.toFloat(), reach * 1.5f) == null }?.let { x to it } }
        map.performTouchInput { click(Offset(fit.dx + sea.first * fit.scale, fit.dy + sea.second * fit.scale)) }
        settle()
        assertTrue(shows("Tap a country on the map"))
    }

    @Test fun filmsFromFurtherAwayStandBelowAndTheDoorIsInTheLounge() {
        into(); rule.place("You", "Switch profile")
        tap(hasText("The Lounge")); waitFor("Quiz Night")
        val door = hasContentDescription("Cinema Passport.", substring = true)
        rule.reach(rule.onAllNodes(door).onFirst()); snap("lounge-doors")
        for (d in listOf("Seen It?.", "Poster Duels.")) assertTrue("no door for $d", shows(hasContentDescription(d, substring = true)))
        tap(door); waitFor("of 195 countries")
        val far = hasText("Not visited yet")
        assertTrue(shows(far))
        val book = runBlocking { Passport.read(demo) }
        val picks = runBlocking { Passport.notVisited(demo, book, app.aurora.silo.today().toEpochDays().toLong(), graph.store.profile?.id.hashCode(), 8) }
        assertTrue(picks.isNotEmpty()); assertTrue("none of them is from a stamped country", picks.none { it.country.code in book.codes })
        rule.reach(rule.onAllNodes(far).onFirst()); snap("passport-not-visited")
        assertTrue(shows(hasContentDescription(picks.first().item.title, substring = true)))
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhonePassportPageTest : PassportPageBase("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletPassportPageTest : PassportPageBase("tablet")

/** "Seen it?" on a touch screen. */
abstract class SeenItPageBase(device: String) : LoungeDoorsBase(device) {
    private fun top() = SeenTable.sitting!!.card!!

    @Test fun theFourButtonsEachDoWhatTheySay() {
        into(); open(Page.Lounge("seen")); waitFor("Card 1 of ")
        val first = top()
        assertTrue(shows(hasContentDescription("${first.title}. Swipe right for Seen it", substring = true)))
        snap("seen-card")
        tap("Seen it"); waitFor("Card 2 of ")
        val second = top(); assertNotEquals(first.id, second.id)
        assertTrue(shows("Undo: Seen it, ${first.title}"))
        assertFalse("the last answer waits, so it can be taken back", item(first.id).played)
        snap("seen-undo"); labelled("seen it")
        tap("Save to My List"); waitFor("Card 3 of ")
        val third = top()
        until("the answer before the last reaches Silo") { item(first.id).played }
        assertNull("a mark is no resume point", item(first.id).progress)
        tap("Not for me"); waitFor("Card 4 of ")
        val fourth = top()
        until("My List") { item(second.id).userState?.inWatchlist == true }
        tap("Skip"); waitFor("Card 5 of ")
        until("Not for me") { item(third.id).userState?.notInterested == true }
        // Leaving the page sends what waited. A skipped film is told to nobody, and waits at the back next time.
        tap("Back"); settle(1_000)
        assertFalse(item(fourth.id).let { it.played || it.userState?.inWatchlist == true || it.userState?.notInterested == true })
        assertEquals(listOf(fourth.id), SeenTable.skippedOf(graph))
        assertEquals(listOf(Swipe.Seen, Swipe.MyList, Swipe.NotForMe, Swipe.Skip), SeenTable.sitting!!.answers.map { it.swipe })
    }

    @Test fun undoTakesTheCardBackAndNothingReachesSilo() {
        into(); open(Page.Lounge("seen")); waitFor("Card 1 of ")
        val first = top()
        tap("Seen it"); waitFor("Card 2 of ")
        tap(hasContentDescription("Undo the last card", substring = true)); waitFor("Card 1 of ")
        assertEquals(first.id, top().id)
        assertFalse("no second Undo", shows(hasContentDescription("Undo the last card", substring = true)))
        tap("Back"); settle(1_000)
        assertFalse("Silo never heard of it", item(first.id).played)
    }

    @Test fun aSwipeToTheRightIsSeenIt() {
        into(); open(Page.Lounge("seen")); waitFor("Card 1 of ")
        val first = top()
        rule.onAllNodes(hasContentDescription("${first.title}. Swipe right", substring = true)).onFirst().performTouchInput { swipeRight() }
        settle(1_500); waitFor("Card 2 of ")
        assertEquals(Swipe.Seen, SeenTable.sitting!!.answers.single().swipe)
        assertEquals(first.id, SeenTable.sitting!!.answers.single().item.id)
    }

    @Test fun theSittingEndsWithItsCount() {
        into(); open(Page.Lounge("seen")); waitFor("Card 1 of ")
        val n = SeenTable.sitting!!.cards.size
        assertTrue("the demo shelf deals a full hand or all it has: $n", n in 4..SeenDeck.SITTING)
        val ways = listOf("Seen it", "Seen it", "Save to My List", "Not for me") + List(n - 4) { "Skip" }
        ways.forEach { tap(it); settle(100) }
        waitFor("That’s the sitting")
        assertTrue(shows("2 seen, 1 for My List, 1 not for you"))
        snap("seen-closing")
        tap("Another ${SeenDeck.SITTING}"); waitFor("Card 1 of ${n - 4}")
        val again = SeenTable.sitting!!.cards.map { it.id }
        val unwatched = runBlocking { demo.query(CatalogQuery(type = "movie", rules = listOf(Rules.watched(false)), limit = 100)).items.map { it.id } }
        assertTrue("only what was passed over comes back", unwatched.containsAll(again))
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneSeenItPageTest : SeenItPageBase("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletSeenItPageTest : SeenItPageBase("tablet")

/** A phone on its side: the buttons stand beside the card. */
@Config(qualifiers = "w891dp-h411dp-land-xhdpi", sdk = [34])
class SideSeenItPageTest : SeenItPageBase("side")

/** Poster duels on a touch screen. */
abstract class DuelsPageBase(device: String) : LoungeDoorsBase(device) {
    private val pick = hasContentDescription("Pick as the better one", substring = true)
    private fun ladder() = DuelTable.ladder(graph)
    /** The demo profile has finished two films: eight more make a pool worth ranking. */
    private fun watchMore() = runBlocking { demo.query(CatalogQuery(type = "movie", rules = listOf(Rules.watched(false)), sort = "title", desc = false, limit = 8)).items.forEach { demo.setWatched(it.id, true) } }

    @Test fun aTapPicksAndTheLadderMoves() {
        DuelTable.random = kotlin.random.Random(7); watchMore()
        into(); open(Page.Lounge("duels")); waitFor("Which was better?")
        assertTrue(shows("0 duels so far. Your top 50 shows after 20."))
        val (a, b) = DuelTable.pair!!
        assertTrue(item(a.id).played && item(b.id).played)
        snap("duels-pair")
        tap(hasContentDescription("${a.title}. Pick as the better one")); waitFor("1 duel so far")
        assertTrue(ladder().of(a.id).rating > Ladder.START && ladder().of(b.id).rating < Ladder.START)
        val next = DuelTable.pair!!
        assertNotEquals("never the same two twice in a row", setOf(a.id, b.id), setOf(next.first.id, next.second.id))
        // Undo puts the two back and the ladder as it was.
        tap(hasContentDescription("Undo the last answer")); waitFor("0 duels so far")
        assertEquals(setOf(a.id, b.id), DuelTable.pair!!.let { setOf(it.first.id, it.second.id) })
        assertEquals(0, ladder().size)
        // "Can't say" moves nobody.
        tap("Can’t say"); settle()
        assertEquals(0, ladder().duels)
        assertNotEquals(setOf(a.id, b.id), DuelTable.pair!!.let { setOf(it.first.id, it.second.id) })
    }

    /** The demo profile as it comes: two finished films are one pair, and no pair meets twice in a row. */
    @Test fun twoFilmsAreOneDuel() {
        into(); open(Page.Lounge("duels")); waitFor("Which was better?")
        tap(pick); waitFor("That was every pair for now.")
        assertFalse(shows(pick)); assertEquals(1, ladder().duels)
        snap("duels-every-pair")
    }

    @Test fun afterTwentyDuelsTheTopFiftyShows() {
        DuelTable.random = kotlin.random.Random(7); watchMore()
        into(); open(Page.Lounge("duels")); waitFor("Which was better?")
        repeat(Ladder.ENOUGH - 1) { tap(pick); settle(100) }
        assertFalse(shows(hasText("Your top 50")))
        tap(pick); waitFor("20 duels so far.")
        waitFor("Number 1. ")
        assertTrue(shows(hasText("Your top 50")))
        snap("duels-twenty"); labelled("duels")
        val first = hasContentDescription("Number 1. ", substring = true)
        rule.reach(rule.onAllNodes(first).onFirst()); snap("duels-top")
        val best = ladder().top(runBlocking { Ladder.pool(demo, false) }).first()
        assertTrue(shows(hasContentDescription("Number 1. ${best.item.title}.", substring = true)))
        tap(first); until("its page opens") { !shows("Which was better?") }
    }

    @Test fun seriesJoinFromThePageAndFromSettings() {
        into(); open(Page.Lounge("duels")); waitFor("Which was better?")
        assertFalse(DuelTable.series(graph))
        tap("Series too"); until("the switch is kept") { DuelTable.series(graph) }
        waitFor("Which was better?"); snap("duels-series")
        tap("Back")
        // The same switch, found in Settings by its name.
        open(Page.Settings()); waitFor("Search settings")
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("poster duels")
        waitFor("Series in Poster Duels"); snap("duels-setting-found")
        open(Page.Settings("home-screen", "Series in Poster Duels")); waitFor("asks about series you have finished")
        snap("duels-setting")
        val row = hasText("Series in Poster Duels") and hasClickAction() or (androidx.compose.ui.test.isToggleable() and words("Series in Poster Duels"))
        rule.onAllNodes(row).onFirst().performScrollTo().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle()
        until("the switch in Settings turns it off") { !DuelTable.series(graph) }
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneDuelsPageTest : DuelsPageBase("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletDuelsPageTest : DuelsPageBase("tablet")

@Config(qualifiers = "w891dp-h411dp-land-xhdpi", sdk = [34])
class SideDuelsPageTest : DuelsPageBase("side")
