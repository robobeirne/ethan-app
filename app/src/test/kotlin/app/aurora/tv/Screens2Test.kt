package app.aurora.tv

import androidx.compose.ui.test.onAllNodesWithText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import app.aurora.tv.ui.nav.BrowseFilter
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import org.junit.Test
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollToNode

/** More of [ScreensTest], part 2 of 4. */
@OptIn(ExperimentalTestApi::class)
class Screens2Test : ScreensBase() {
    // ---- Added in 0.5.0 ----

    @Test fun categoriesFilms() { show(Route.Main(Tab.Browse)); keys(listOf(Key.DirectionDown, Key.DirectionDown)); snap("35-categories-films") }

    @Test fun categoriesSeries() {
        show(Route.Main(Tab.Browse))
        keys(listOf(Key.DirectionRight, Key.Enter, Key.DirectionDown, Key.DirectionDown, Key.DirectionDown))
        snap("36-categories-series")
    }

    /** From the side menu on a scrolled Categories page, Right goes back into the page. */
    @Test fun categoriesRightLeavesTheRail() {
        show(Route.Main(Tab.Browse))
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionDown))
        val tile = focused().single()
        keys(listOf(Key.DirectionLeft, Key.DirectionLeft, Key.DirectionLeft, Key.DirectionLeft))
        val onRail = focused().single()
        snap("36b-categories-rail")
        org.junit.Assert.assertTrue("never reached the rail: $tile then $onRail", onRail.left < 100f)
        keys(listOf(Key.DirectionRight))
        snap("36c-categories-rail-right")
        val after = focused().single()
        org.junit.Assert.assertTrue("focus stayed on the rail at $onRail, now $after", after.left > 100f)
    }

    /** Settings takes focus when it opens, and Right from the side menu returns to it. */
    @Test fun settingsOpensAndRightReturns() {
        show(Route.Main(Tab.Settings))
        val first = focused().single()
        org.junit.Assert.assertTrue("Settings has no focus at $first", first.left > 100f)
        keys(listOf(Key.DirectionLeft, Key.DirectionLeft, Key.DirectionLeft))
        val onRail = focused().single()
        org.junit.Assert.assertTrue("never reached the rail: $onRail", onRail.left < 100f)
        keys(listOf(Key.DirectionRight))
        snap("40-settings-back-from-rail")
        org.junit.Assert.assertTrue("focus stayed on the rail", focused().single().left > 100f)
    }

    /** All Films A to Z: the letter rail jumps the grid, and Back returns to the start of the list. */
    @Test fun gridLetterRail() {
        graph.settings.posterTitles = true
        try {
            show(Route.Main(Tab.Films))
            rule.onNodeWithText("All").performClick(); settle()
            rule.onNodeWithText("Sort: Added to server").performClick(); settle(1200)
            rule.onNodeWithText("Title").performClick(); settle()
            rule.onNodeWithText("Sort: Title").assertExists()
            val rail = rule.onAllNodesWithContentDescription("Jump to", substring = true)
            org.junit.Assert.assertTrue("no letter rail", rail.fetchSemanticsNodes().size >= 4)
            rail[3].performClick(); settle()
            rule.onNodeWithText(", from ", substring = true).assertExists()
            org.junit.Assert.assertFalse("focus left the grid", focusedLabel().startsWith("Jump to"))
            snap("47-all-films-jump")
            back()
            rule.onNodeWithText(", from ", substring = true).assertDoesNotExist()
        } finally { graph.settings.posterTitles = false }
    }

    /** All Films: the chip beside Sort turns the order round. */
    @Test fun gridSortTurnsRound() {
        show(Route.Main(Tab.Films))
        rule.onNodeWithText("All").performClick(); settle()
        snap("41-all-films")
        rule.onNodeWithText("Sort: Added to server").assertExists()
        rule.onNodeWithText("Newest first").performClick(); settle()
        rule.onNodeWithText("Oldest first").assertExists()
        snap("42-all-films-oldest-first")
    }

    /** My List, Collections: an MDBList list synced by Silo, a hand-made one, and lists on the account to add. */
    @Test fun mdbListCollections() {
        show(Route.Main(Tab.MyList))
        rule.onNodeWithText("Collections").performClick(); settle()
        rule.onNodeWithText("Weekend picks").assertExists()
        rule.onNodeWithText("2 more on your account").assertExists()
        snap("50-collections")
        rule.onNodeWithText("Add from MDBList").performClick(); settle(1500)
        snap("51-add-from-mdblist")
        rule.onNodeWithText("Slow Sunday series · 4 series").performClick(); settle()
        rule.onNodeWithText("Slow Sunday series").assertExists()
        rule.onNodeWithText("1 more on your account").assertExists()
        rule.onNodeWithText("Weekend picks").performClick(); settle()
        rule.onNodeWithText("6 titles").assertExists()
        snap("52-collection")
    }

    /** Can't decide?: Silo's picks one at a time, with why each is here. Next pick moves on. */
    @Test fun watchTonight() {
        show(Route.Main())
        rule.onNodeWithText("Can’t decide?").performClick(); settle()
        rule.onNodeWithText("Picked for your taste").assertExists()
        rule.onNodeWithText("1 of", substring = true).assertExists()
        snap("53-watch-tonight")
        rule.onNodeWithText("Next pick").performClick(); settle(1500)
        rule.onNodeWithText("2 of", substring = true).assertExists()
        rule.onNodeWithText("Pick up again").performClick(); settle()
        rule.onNodeWithText("You started this").assertExists()
    }

    /** Home: Silo's For You rows after the first row, and an admin's row of collections that opens a collection with Shuffle. */
    @Test fun homeCollectionRowAndForYou() {
        show(Route.Main())
        fun page() = rule.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction() and
            androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange))[0]
        page().performScrollToNode(androidx.compose.ui.test.hasText("Because you enjoy slow-burn mysteries")); settle(1500)
        rule.onNodeWithText("Because you enjoy slow-burn mysteries").assertExists()
        page().performScrollToNode(androidx.compose.ui.test.hasText("Award Collections", ignoreCase = true)); settle(1500)
        rule.onNodeWithText("Oscar Winners").assertExists()
        snap("54-home-collections")
        // The row stands under the fold here, where a tap reaches nothing: OK is pressed on the card itself.
        rule.onNodeWithText("Oscar Winners").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle()
        rule.onNodeWithText("7 titles").assertExists()
        rule.onNodeWithText("Shuffle").assertExists()
        snap("55-server-collection")
    }

    /** A series page offers Shuffle when Silo shuffles series. */
    @Test fun seriesShuffle() {
        graph.loadFeatures()
        show(Route.Details("s0"))
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("More"))[0].performClick(); settle(900)
        rule.onNodeWithText("Shuffle episodes").assertExists()
        snap("57-details-shuffle")
    }

    /** The card menu on a resumable title offers Clear progress, and the card leaves Continue Watching. */
    @Test fun clearProgress() {
        show(Route.Main())
        keys(listOf(Key.DirectionDown, Key.Menu))
        rule.onNodeWithText("Clear progress").assertExists()
        snap("56-clear-progress")
        rule.onNodeWithText("Clear progress").performClick()
        // The note stays 2.5 seconds on the app's clock. The test clock runs ahead while Home reloads
        // (1.4 to 2 seconds in one step), so look in short steps from the press, not once at the end.
        var said = false
        repeat(8) { if (!said) { settle(100); said = rule.onAllNodesWithText("Progress cleared").fetchSemanticsNodes().isNotEmpty() } }
        assertTrue("the app says the progress is cleared", said)
    }

    /** My List > Watched: newest plays first with the day under each poster, and the menu takes one out of history. */
    @Test fun watchedHistory() {
        show(Route.Main(Tab.MyList))
        rule.onNodeWithText("Watched").performClick(); settle(1500)
        snap("58-watched")
        keys(listOf(Key.DirectionDown, Key.Menu))
        snap("58b-watched-menu")
        rule.onNodeWithText("from history", substring = true).assertExists()
    }

    /** The bell on the rail, the inbox with plain-words notifications, and Mark all as read. */
    @Test fun inbox() {
        graph.loadFeatures()
        show(Route.Main(Tab.Inbox)); settle(1500)
        rule.onAllNodesWithText("New episode of", substring = true)[0].assertExists()
        // The count stands twice: in words on the page, and as a number on the profile's row of the rail.
        assertEquals(1, rule.onAllNodesWithText("2 unread").fetchSemanticsNodes().size)
        assertTrue("the rail counts too", rule.onAllNodesWithText("2").fetchSemanticsNodes().isNotEmpty())
        snap("59-inbox")
        rule.onNodeWithText("Mark all as read").performClick(); settle(1200)
        assertTrue("a count outlived Mark all as read", rule.onAllNodesWithText("2 unread").fetchSemanticsNodes().isEmpty())
        assertTrue("the rail still counts", rule.onAllNodesWithText("2").fetchSemanticsNodes().isEmpty())
    }

    /**
     * A film with two cuts: More names the cut which plays and the panel lists both. With nothing watched yet the
     * theatrical cut goes before an extended one, as on Silo's own apps, though the extended file has the better picture.
     */
    @Test fun versionPicker() {
        show(Route.Details("m7"))
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("More"))[0].performClick(); settle(900)
        rule.onNodeWithText("Version: Theatrical Cut").performClick(); settle(1200)
        rule.onNodeWithText("Extended Edition", substring = true).assertExists()
        snap("60-version-picker")
    }

    /** Age advice from Silo's roaming setting: shown next to the rating, with its source named. */
    @Test fun ageAdvice() {
        graph.demoCatalog.demoSettings[ServerFeatures.SHOW_ADVISORY] = kotlinx.serialization.json.JsonPrimitive(true)
        graph.loadFeatures()
        show(Route.Details("m1")); settle(1200)
        val advice = androidx.compose.ui.test.hasText("Common Sense", substring = true) or androidx.compose.ui.test.hasText("(MDBList)", substring = true)
        assertTrue(rule.onAllNodes(advice, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }

    // ---- Added in 0.13 ----

    /** Coming Up: a row per day of new episodes for shows in progress; Everything adds home releases. */
    @Test fun comingUp() {
        show(Route.Main(Tab.Coming)); settle(1200)
        rule.onAllNodesWithText("Premiere".uppercase(), substring = true).fetchSemanticsNodes()
        snap("61-coming-up")
        rule.onNodeWithText("Everything").performClick(); settle(1200)
        assertTrue(rule.onAllNodesWithText("Digital release").fetchSemanticsNodes().isNotEmpty() || rule.onAllNodesWithText("On disc").fetchSemanticsNodes().isNotEmpty())
    }

    /** Search finds the box set ahead of its films, and Silo's people search adds people. */
    @Test fun searchBoxSetAndPeople() {
        graph.pendingSearch = "meridian"
        show(Route.Main(Tab.Search)); settle(1500)
        rule.onNodeWithText("Box sets").assertExists()
        snap("62-search-box-set")
        rule.onAllNodesWithText("Meridian Box Set")[0].performClick(); settle(1200)
        rule.onAllNodesWithText("Meridian", substring = true)[0].assertExists()
        rule.onNodeWithText("Resume Meridian", substring = true).assertExists()
        snap("63-box-set")
    }

    @Test fun peopleFromSilo() {
        graph.pendingSearch = "okaf"
        show(Route.Main(Tab.Search)); settle(1500)
        rule.onAllNodesWithText("June Okafor")[0].assertExists()
    }

    /** A title page lists the collections that hold it, and adds it to one of the profile's own. */
    @Test fun alsoInCollections() {
        show(Route.Details("m1"))
        rule.onNodeWithText("Collections").performClick(); settle(1200)
        rule.onNodeWithText("In 2 collections").assertExists()
        snap("64-also-in")
        rule.onAllNodesWithText("Add to a collection")[0].performClick(); settle(1200)
        rule.onNodeWithText("Rainy days").assertExists()
        snap("65-add-to-collection")
        rule.onNodeWithText("Rainy days").performClick(); settle(700)
        rule.onNodeWithText("Added to Rainy days").assertExists()
    }

    /** A new profile is shown the picker once. OK ticks a title, three ticks make a taste, and Done says what was learned. */
    @Test fun tasteSeed() {
        graph.demoCatalog.demoCold = true
        graph.settings.tasteAsked = false
        show(Route.Main()); settle(1500)
        rule.onNodeWithText("What do you love?").assertExists()
        org.junit.Assert.assertTrue("it is offered once", graph.settings.tasteAsked)
        // The demo's two favourites arrive ticked.
        rule.onNodeWithText("Pick 1 more").assertExists()
        keys(listOf(Key.Enter), 800)
        rule.onNodeWithText("Done: 3 picked").assertExists()
        snap("66-taste-seed")
        rule.onNodeWithText("Done: 3 picked").performClick(); settle(2500)
        rule.onNodeWithText("Alex’s taste").assertExists()
        rule.onNodeWithText("See your Home").assertExists()
        snap("175-taste-result")
        rule.onNodeWithText("See your Home").performClick(); settle(2000)
        rule.onNodeWithText("What do you love?").assertDoesNotExist()
        org.junit.Assert.assertFalse("the profile is no longer cold", graph.demoCatalog.demoCold)
    }

    /** Fewer than three ticks does not save: the button says how many are missing. Not now leaves, and is remembered. */
    @Test fun tasteSeedAsksForThree() {
        graph.demoCatalog.demoCold = true
        graph.settings.tasteAsked = true
        show(Route.Main()); settle(1200)
        rule.onNodeWithText("Tell us what you like").performClick(); settle(1500)
        rule.onNodeWithText("Pick 1 more").performClick(); settle(600)
        rule.onNodeWithText("What do you love?").assertExists()
        rule.onNodeWithText("Not now").performClick(); settle(1200)
        rule.onNodeWithText("What do you love?").assertDoesNotExist()
        rule.onNodeWithText("Tell us what you like").assertExists()
    }

    /** Settings shows the taste Silo has learned, and the way into the picker. */
    @Test fun tastePage() {
        show(Route.Taste); settle(2000)
        rule.onNodeWithText("Alex’s taste").assertExists()
        rule.onNodeWithText("Change picks").assertExists()
        snap("176-taste-page")
        rule.onNodeWithText("Change picks").performClick(); settle(1500)
        rule.onNodeWithText("What do you love?").assertExists()
    }

    /** New-episode alerts can be stopped per series from the inbox. */
    @Test fun inboxMute() {
        graph.loadFeatures()
        show(Route.Main(Tab.Inbox)); settle(1500)
        rule.onAllNodesWithText("Stop alerts")[0].performClick(); settle(700)
        rule.onAllNodesWithText("Alerts off")[0].assertExists()
    }

    /** Tomatometer range: the panel offers Fresh, and 90% and up leaves the eight demo films that score it. */
    @Test fun browseTomatometer() {
        graph.settings.foreignApart = false // all eight, the French and Korean films too
        show(Route.Browse(BrowseFilter(type = "movie", sort = "rating_rt_critic")))
        rule.onNodeWithText("Any Tomatometer").performScrollTo().performClick(); settle(1500)
        rule.onNodeWithText("Fresh: 60% and up").assertExists()
        rule.onNodeWithText("90% and up").performClick(); settle()
        rule.onNodeWithText("Tomatometer 90% and up").assertExists()
        rule.onNodeWithText("8 titles").assertExists()
        snap("49-browse-tomatometer")
    }

    /** The filter page with an IMDb range and a turned-round sort. */
    @Test fun browseScoreRange() {
        show(Route.Browse(BrowseFilter(type = "movie", minImdb = 7.0, maxImdb = 8.0, sort = "rating_imdb", flip = true)))
        rule.onNodeWithText("IMDb 7 to 8").assertExists()
        snap("43-browse-imdb-range")
    }

    /** Down from a series' last row opens its episodes. */
    /** Down from a series' buttons passes the tabs and season chips and lands on its episodes, on the page itself. */
    @Test fun detailsDownOpensEpisodes() {
        show(Route.Details("s0"))
        snap("44-details-series")
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown))
        snap("45-details-down-episodes")
        val label = focusedLabel()
        org.junit.Assert.assertTrue("Down landed on $label, not an episode", label.startsWith("Episode"))
        back()
        org.junit.Assert.assertTrue("Back from the episodes didn't return to Play: ${focusedLabel()}", focusedLabel().startsWith("Resume") || focusedLabel().startsWith("Play"))
    }
}
