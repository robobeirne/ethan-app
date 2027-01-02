package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import app.aurora.silo.PlayRequest
import app.aurora.silo.title.CastAges
import app.aurora.silo.title.Here
import app.aurora.silo.title.Life
import app.aurora.silo.title.Verdict
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.screens.FIND_SETTING
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private val R = Key.DirectionRight
private val D = Key.DirectionDown

/** Release 0.58, the title page: the ages of the cast and what else of theirs you saw. */
@OptIn(ExperimentalTestApi::class)
class CastAgesScreenTest : UseBase() {
    private fun cast(id: String) {
        show(Route.Details(id))
        click("Cast and crew", 2500)
    }

    @Test fun everyNameSaysHowOldTheyWereHereAndAreNow() {
        cast("m15")
        snap("058-ages-cast")
        // Meridian came out on 16 July 2016. Noor Haddad was born on 15 June 1975, Tomas Vey on 11 February 1971.
        val noor = CastAges.line(Life("1975-06-15"), Here(LocalDate(2016, 7, 16)))!!
        assertTrue(noor, noor.startsWith("41 here, ") && noor.endsWith(" now"))
        assertTrue("${all()}", has(noor))
        assertTrue(has(CastAges.line(Life("1971-02-11"), Here(LocalDate(2016, 7, 16)))!!))
        // Rui Andrade has died: said in words.
        assertTrue("${all()}", has("43 here, died 2024 aged 51"))
        // The face in focus says it aloud.
        assertTrue(focusedLabel(), focusedLabel().startsWith("Noor Haddad") && "Aged $noor" in focusedLabel())
        assertTrue("no line is cut: ${cut()}", cut().none { "here" in it || "died" in it })
    }

    @Test fun aSeriesCountsFromTheEpisodeItsPageIsOn() {
        cast("s0")
        snap("058-ages-series")
        assertTrue("${all()}", all().any { Regex("\\d+ here, \\d+ now").matches(it) })
    }

    @Test fun theSettingTakesTheAgesAway() {
        graph.settings.castAges = false
        cast("m15")
        assertFalse("${all()}", all().any { " here" in it || "died 2024" in it })
        assertTrue("the prizes are another setting", has("Oscar for this"))
    }

    @Test fun pausedTheCastSaysWhatElseYouSawThemIn() {
        // Glass Orchard: Sana Mirza, June Okafor and Ove Halvorsen. The demo profile has watched A Quiet Harbour, with June Okafor.
        play("m3", 600.0, 5000)
        keys(listOf(D, D), 1200)
        assertTrue("the sheet is open: ${all()}", has("Cast"))
        var n = 0
        while (!has("You saw June Okafor in") && n++ < 6) keys(listOf(if (n == 1 && !focusedLabel().contains("Sana")) D else R), 900)
        snap("058-ages-pause-card")
        val line = all().firstOrNull { it.startsWith("You saw June Okafor in ") }.orEmpty()
        // Every title named is one the profile has watched, and never the film that is playing.
        val named = line.removePrefix("You saw June Okafor in ").split(" and ", ", ")
        val watched = kotlinx.coroutines.runBlocking { graph.catalog.query(app.aurora.silo.CatalogQuery(personId = "p2", limit = 60)).items }.filter { app.aurora.silo.title.SeenIn.watched(it) }.map { it.title }
        assertTrue("$line of $watched", named.isNotEmpty() && named.size <= 2 && watched.containsAll(named) && "Glass Orchard" !in named)
        assertTrue("the line fits: ${cut()}", cut().none { it.startsWith("You saw") })
    }

    @Test fun pausedWithTheSettingOffItSaysNothing() {
        graph.settings.castAges = false
        play("m3", 600.0, 5000)
        keys(listOf(D, D), 1200)
        keys(listOf(D, R), 1200)
        assertTrue(has("Cast"))
        assertFalse("${all()}", has("You saw"))
    }
}

/** Release 0.58: one verdict on a title page, and ribbons on the posters of series. */
@OptIn(ExperimentalTestApi::class)
class VerdictRibbonScreenTest : UseBase() {
    private fun labels() = Verdict.entries.map { it.label }

    @Test fun anAcclaimedTitleWearsOneChip() {
        show(Route.Details("m3")); settle(1500)
        snap("058-verdict-title")
        assertEquals("${all()}", listOf("Acclaimed"), labels().filter { l -> all().any { it == l } })
        assertTrue("a screen reader hears the rule", has("Acclaimed. Critics and audiences both rate it very highly."))
        // Details has it among the facts, with its reason.
        click("Details", 2000)
        snap("058-verdict-details")
        assertTrue("${all()}", has("Verdict") && has("Acclaimed. Critics and audiences both rate it very highly."))
    }

    @Test fun mostTitlesHaveNone() {
        show(Route.Details("m1")); settle(1500)
        assertTrue("${all()}", labels().none { l -> all().any { it == l } })
    }

    @Test fun theSettingTakesTheChipAway() {
        graph.settings.titleVerdict = false
        show(Route.Details("m3")); settle(1500)
        assertFalse(all().any { it == "Acclaimed" })
    }

    @Test fun aChildsPageHasNoVerdict() {
        graph.settings.kidsMode = "on"
        show(Route.Details("m3")); settle(1500)
        assertFalse("a child's page shows no scores and no verdict from them: ${all()}", all().any { it == "Acclaimed" })
        graph.settings.kidsMode = "off"
    }

    @Test fun scoresOffMeansNoVerdictFromThem() {
        graph.settings.showScores = false
        show(Route.Details("m3")); settle(1500)
        assertFalse(all().any { it == "Acclaimed" })
    }

    /** What the card of [title] says aloud. */
    private fun card(title: String) = all().firstOrNull { it.startsWith("$title,") }.orEmpty()

    @Test fun seriesPostersWearTheirRibbon() {
        show(Route.Main(Tab.Series)); settle(2500)
        snap("058-ribbons-series")
        keys(listOf(D), 1500)
        snap("058-ribbons-series-row")
        assertTrue("${all()}", card("Fernhill").endsWith(", Ended"))
        assertTrue(card("Kitchen Brigade"), "New episode" in card("Kitchen Brigade"))
        assertTrue(card("The Ninth Precinct"), Regex(".*, Returns (today|tomorrow|\\d+ \\w{3})").matches(card("The Ninth Precinct")))
    }

    @Test fun aGridOfPostersWearsThemAtTheFoot() {
        show(Route.Browse(app.aurora.tv.ui.nav.BrowseFilter(type = "series", title = "All Series"))); settle(3000)
        snap("058-ribbons-grid")
        assertTrue("${all()}", card("Fernhill").endsWith(", Ended") && card("Hollow Pines").endsWith(", Ended"))
        assertTrue(card("Lowtide"), card("Lowtide").endsWith(", Returns today"))
        // A series in the middle of its season wears none: it would wear one all year.
        assertFalse(card("The Cartographers"), "Returns" in card("The Cartographers") || "Next" in card("The Cartographers"))
        // The word a card says in focus is not the word its ribbon says already.
        val ribbon = app.aurora.silo.title.Ribbon(app.aurora.silo.title.RibbonKind.NewEpisode, "New episode")
        assertEquals(null, app.aurora.tv.ui.title.besideRibbon(ribbon, "New episode"))
        assertEquals("New season", app.aurora.tv.ui.title.besideRibbon(ribbon, "New season"))
        assertEquals("Lowtide, 2022, Returns today", app.aurora.tv.ui.title.spokenWith(app.aurora.silo.title.Ribbon(app.aurora.silo.title.RibbonKind.Returns, "Returns today"), "Lowtide, 2022"))
    }

    @Test fun filmsWearNone() {
        show(Route.Main(Tab.Films)); settle(2000)
        assertFalse("${all()}", all().any { it.endsWith(", Ended") || ", Returns " in it || ", Starts " in it })
    }

    @Test fun theSettingTakesTheRibbonsOff() {
        graph.settings.posterRibbons = false
        show(Route.Browse(app.aurora.tv.ui.nav.BrowseFilter(type = "series", title = "All Series"))); settle(3000)
        snap("058-ribbons-off")
        assertTrue("${all()}", card("Hollow Pines").isNotEmpty())
        assertFalse(card("Hollow Pines"), card("Hollow Pines").endsWith(", Ended"))
        assertFalse(card("Lowtide"), "Returns" in card("Lowtide"))
    }

    @Test fun homeShowsRibbonsOnItsRows() {
        show(Route.Main()); settle(3000)
        snap("058-ribbons-home")
        repeat(3) { keys(listOf(D), 700) }
        snap("058-ribbons-home-rows")
        assertTrue(focusedLabel().isNotBlank())
    }

    private fun key(says: String) {
        val k = SemanticsMatcher("the key $says") { n -> (n.config.getOrNull(SemanticsProperties.ContentDescription) ?: n.config.getOrNull(SemanticsProperties.Text)?.map { it.text })?.any { it.equals(says, true) } == true }
        rule.onAllNodes(k and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle()
    }

    @Test fun threeSettingsStandWithTheTitlePages() {
        show(Route.SettingsPage("title-pages")); settle(1200)
        snap("058-settings-title-pages")
        listOf("Ages in the cast", "Verdict on title pages", "Awards on title pages").forEach { assertTrue("$it: ${all()}", has(it)) }
    }

    @Test fun ribbonsStandWithTheCards() {
        show(Route.SettingsPage("interface")); settle(1200)
        snap("058-settings-cards")
        assertTrue("${all()}", has("Ribbons on posters"))
    }

    @Test fun theFourSettingsAreFound() {
        show(Route.SettingsPage(FIND_SETTING))
        val none = mapOf("ribbon" to "Ribbons on posters", "ages" to "Ages in the cast", "verdict" to "Verdict on title pages", "oscar" to "Awards on title pages", "awards" to "Awards on title pages", "born" to "Ages in the cast").filter { (word, row) ->
            repeat(14) { key("Delete") }; word.forEach { key(it.toString()) }; settle(900)
            if (word == "oscar") snap("058-settings-find")
            !has(row)
        }
        assertEquals("nothing found for", emptyMap<String, String>(), none)
    }

    @Test fun aChoiceIsKept() {
        assertTrue("all four start on", graph.settings.castAges && graph.settings.posterRibbons && graph.settings.titleVerdict && graph.settings.titleAwards)
        show(Route.SettingsPage("title-pages")); settle(1200)
        click("Ages in the cast", 900)
        if (graph.settings.castAges) { click("Off", 900) }
        assertFalse("${all()}", graph.settings.castAges)
    }
}

/** Release 0.58: what a film did at the Academy Awards, the laurel on the people who won for it, and the two rows. */
@OptIn(ExperimentalTestApi::class)
class LaurelsScreenTest : UseBase() {
    @Test fun aWinnerSaysSoUnderItsFacts() {
        show(Route.Details("m15")); settle(1500)
        snap("058-laurels-title")
        assertTrue("${all()}", has("Won 4 Oscars, including Best Picture. 9 nominations."))
        assertTrue("the line fits: ${cut()}", cut().none { it.startsWith("Won 4") })
        click("Details", 2000)
        snap("058-laurels-details")
        assertTrue("${all()}", has("Academy Awards") && has("Won 4: Best Picture, Best Director"))
    }

    @Test fun aNomineeSaysSoToo() {
        show(Route.Details("m13")); settle(1500)
        snap("058-laurels-nominee")
        assertTrue("${all()}", has("Nominated for 2 Oscars, including Best Picture."))
    }

    @Test fun theChipAndTheLaurelShareOneLine() {
        // A Quiet Harbour is acclaimed and won.
        show(Route.Details("m2")); settle(1500)
        snap("058-laurels-with-verdict")
        assertTrue("${all()}", all().any { it == "Acclaimed" } && has("Won 1 Oscar, for Best Actress. 3 nominations."))
        assertTrue("both fit: ${cut()}", cut().none { it.startsWith("Won 1") || it == "Acclaimed" })
    }

    @Test fun aFilmWithoutPrizesSaysNothing() {
        show(Route.Details("m0")); settle(1500)
        assertFalse("${all()}", has("Oscar"))
    }

    @Test fun aSeriesSaysNothing() {
        show(Route.Details("s0")); settle(1500)
        assertFalse("${all()}", has("Oscar"))
    }

    @Test fun thePeopleWhoWonForThisFilmWearALaurel() {
        show(Route.Details("m15"))
        click("Cast and crew", 2500)
        snap("058-laurels-cast")
        assertTrue("${all()}", has("Nominated") && has("Oscar for this"))
        // The director stands after the cast: he won.
        keys(listOf(R, R, R), 1200)
        snap("058-laurels-cast-director")
        assertTrue(focusedLabel(), focusedLabel().startsWith("Dario Cortese") && focusedLabel().endsWith("won an Oscar for this film"))
    }

    @Test fun theSettingTakesTheAwardsAway() {
        graph.settings.titleAwards = false
        show(Route.Details("m15")); settle(1500)
        assertFalse("${all()}", has("Oscar"))
        click("Cast and crew", 2500)
        assertFalse("${all()}", has("Oscar"))
    }

    @Test fun filmsOffersTheTwoRows() {
        show(Route.Main(Tab.Films)); settle(1500)
        scroller().performScrollToNode(androidx.compose.ui.test.hasText("More ways in")); settle(1500)
        snap("058-laurels-doors")
        assertTrue("${all()}", has("Oscar winners") && has("Best Picture nominees"))
        // The remote walks to the tile, so Back knows where it came from.
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Oscar winners", substring = true) and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.RequestFocus); settle(900)
        snap("058-laurels-doors-focus")
        assertTrue(focusedLabel(), focusedLabel().startsWith("Oscar winners"))
        keys(listOf(Key.DirectionCenter), 3000)
        snap("058-laurels-winners")
        assertTrue("${all()}", has("Oscar winners on your shelf") && has("3 films"))
        // The most prizes first.
        assertTrue(focusedLabel(), focusedLabel().startsWith("Meridian"))
        assertTrue("${all()}", has("Won 4 of 9") && has("Won 1 of 3"))
        back()
        assertTrue("Back lands on the tile: ${focusedLabel()}", focusedLabel().startsWith("Oscar winners"))
    }

    @Test fun theNomineesStandNewestFirst() {
        show(Route.Laurels(app.aurora.silo.discover.Laurels.NOMINEES)); settle(3000)
        snap("058-laurels-nominees")
        assertTrue("${all()}", has("Nominated for Best Picture") && has("3 films"))
        assertTrue(focusedLabel(), focusedLabel().startsWith("La Grève"))
        assertTrue("${all()}", has("Won Best Picture") && has("Nominated"))
        keys(listOf(Key.DirectionCenter), 2500)
        assertTrue("OK opens the film: ${all()}", has("Nominated for 2 Oscars"))
    }
}
