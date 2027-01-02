package app.aurora.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import app.aurora.silo.CastMember
import app.aurora.silo.Catalog
import app.aurora.silo.Item
import app.aurora.silo.Profile
import app.aurora.silo.UserState
import app.aurora.touch.Keep
import app.aurora.touch.Prefs
import app.aurora.touch.TouchApp
import app.aurora.touch.TouchEnv
import app.aurora.touch.TouchTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The title pack on a phone and a tablet: ages under the cast, the verdict and the laurel line on a title page,
 * ribbons on series posters, the films the Academy honoured, the four settings, and what you saw a person in.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class TitlePackBase(protected val device: String) {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    /** The people Silo was wanted about, and the most it was wanted at one time. */
    private val wanted = java.util.Collections.synchronizedList(ArrayList<String>())
    private val busy = java.util.concurrent.atomic.AtomicInteger()
    @Volatile private var most = 0
    private val shelf = object : Keep { val m = java.util.concurrent.ConcurrentHashMap<String, String>(); override fun get(key: String) = m[key]; override fun set(key: String, value: String?) { if (value == null) m.remove(key) else m[key] = value } }

    private fun start() {
        val graph = RuntimeEnvironment.getApplication().let { (it as PhoneApp).graph }
        graph.demo = true; graph.store.profile = Profile("p1", "Alex", isPrimary = true)
        val env = object : TouchEnv by graph {
            override val catalog: Catalog = object : Catalog by graph.demoCatalog {
                override suspend fun person(id: String): app.aurora.silo.Person {
                    wanted += id
                    val n = busy.incrementAndGet(); if (n > most) most = n
                    try { kotlinx.coroutines.delay(30); return graph.demoCatalog.person(id) } finally { busy.decrementAndGet() }
                }
            }
            override val keep: Keep get() = shelf
        }
        rule.setContent { TouchApp(env) }
    }
    // The demo gives its leading film a release on today's day of the year, for On this day: a fixed day keeps the ages still.
    @Before fun fresh() { app.aurora.silo.Day.set = kotlinx.datetime.LocalDate(2026, 12, 9); app.aurora.touch.clearTheTable() }
    @After fun away() {
        app.aurora.silo.Day.set = null
        Prefs.chooseCastAges(true); Prefs.choosePosterRibbons(true); Prefs.chooseTitleVerdict(true); Prefs.chooseTitleAwards(true)
        RuntimeEnvironment.getApplication().let { (it as PhoneApp).graph.store.profile = null }
    }

    private fun words(t: String) = hasText(t, substring = true) or hasContentDescription(t, substring = true)
    private fun shows(m: SemanticsMatcher) = rule.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    private fun shows(t: String) = shows(words(t))
    private fun waitFor(m: SemanticsMatcher) = rule.orPicture(this) { rule.waitUntilAtLeastOneExists(m, 12_000) }
    private fun waitFor(t: String) = waitFor(words(t))
    private fun gone(t: String) = rule.orPicture(this) { rule.waitUntil(8_000) { rule.waitForIdle(); !shows(t) } }
    private fun tap(m: SemanticsMatcher) { rule.onAllNodes(m and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }
    private fun tap(t: String) = tap(hasText(t) or hasContentDescription(t))
    private fun find(m: SemanticsMatcher) { for (s in rule.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().indices) if (runCatching { rule.onAllNodes(hasScrollToNodeAction())[s].performScrollToNode(m) }.isSuccess) break; rule.waitForIdle() }
    private fun snap(name: String) {
        rule.hung()
        rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-058-$name.png")
    }
    /** A card of a title, by what a screen reader says for it. */
    private fun card(title: String) = hasContentDescription("$title, ", substring = true) and hasClickAction()

    /** Opens the film Home leads with: the demo's Meridian, which carries invented prizes. */
    private fun meridian() { start(); waitFor("Continue watching"); tap(hasContentDescription("More info")); waitFor("Rate") }

    @Test fun aFilmSaysItsPrizesAndItsCastSaysItsAges() {
        meridian()
        waitFor("Won 4 Oscars, including Best Picture. 9 nominations.")
        snap("laurels-title")
        find(hasText("Cast and crew"))
        waitFor(" here, ")
        find(words(" here, "))
        snap("ages-cast")
        // Noor Haddad was born in June 1975, and on the day this test keeps the demo's film came out on 9 December 2016.
        assertTrue(shows("41 here, "))
        assertTrue("one who died says so in words", shows("died 2024 aged 51"))
        assertTrue("the prize of a person on this film", shows("Oscar for this") || shows("Nominated"))
        assertTrue("a screen reader hears the age", shows(hasContentDescription("Aged 41 here", substring = true)))
        assertTrue("never more than four questions at a time: $most", most in 1..4)
        assertEquals("each person once", wanted.size, wanted.distinct().size)
        assertTrue("kept on the device", shelf["title.people"].orEmpty().lines().count { it.isNotBlank() } >= wanted.size)
        find(hasText("Details")); find(hasText("Academy Awards"))
        waitFor("Won 4: Best Picture")
        snap("laurels-about")
    }

    @Test fun theFourSettingsTakeThemAway() {
        meridian()
        waitFor("Won 4 Oscars")
        Prefs.chooseTitleAwards(false); gone("Won 4 Oscars")
        find(hasText("Cast and crew")); waitFor(" here, ")
        Prefs.chooseCastAges(false); gone(" here, ")
        assertFalse(shows("Oscar for this"))
        snap("settings-all-off")
    }

    @Test fun aTitleWearsTheVerdictItEarned() {
        start(); waitFor("Continue watching"); tap("Films"); waitFor("All films"); tap("All films")
        waitFor("Sort"); find(card("A Quiet Harbour")); waitFor(card("A Quiet Harbour")); tap(card("A Quiet Harbour")); waitFor("Rate")
        waitFor(hasContentDescription("Acclaimed. ", substring = true))
        waitFor("Won 1 Oscar, for Best Actress. 3 nominations.")
        snap("verdict-title")
        Prefs.chooseTitleVerdict(false)
        rule.orPicture(this) { rule.waitUntil(8_000) { rule.waitForIdle(); !shows(hasContentDescription("Acclaimed. ", substring = true)) } }
        assertTrue("the prizes stay", shows("Won 1 Oscar"))
    }

    @Test fun seriesPostersWearRibbons() {
        start(); waitFor("Continue watching"); tap("Series"); waitFor("All series"); waitFor(card("Kitchen Brigade"))
        // The rows stand below the page's lead: bring the first of them up for the picture.
        find(hasText("Recently added"))
        runCatching { rule.onAllNodes(hasScrollToNodeAction()).onFirst().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 900f) } }
        waitFor(hasContentDescription(", Ended", substring = true))
        snap("ribbons-series")
        tap("All series")
        // A screen reader hears the ribbon with the card. "Returns" comes from Silo's calendar, a moment later.
        waitFor(hasContentDescription(", Ended", substring = true))
        waitFor(hasContentDescription(", Returns ", substring = true))
        snap("ribbons-grid")
        assertTrue(shows(hasContentDescription("Hollow Pines, ", substring = true) and hasContentDescription(", Ended", substring = true)))
        assertFalse("a film wears none", shows(hasContentDescription("Meridian, ", substring = true) and hasContentDescription(", Ended", substring = true)))
        Prefs.choosePosterRibbons(false)
        rule.orPicture(this) { rule.waitUntil(8_000) { rule.waitForIdle(); !shows(hasContentDescription(", Ended", substring = true)) } }
        snap("ribbons-off")
    }

    @Test fun theFilmsTheAcademyHonouredHaveAPage() {
        start(); waitFor("Continue watching"); tap("Films"); waitFor("Genres")
        find(hasText("More ways in")); find(words("Oscar winners")); waitFor("Oscar winners")
        snap("laurels-door")
        tap(words("Oscar winners")); waitFor("Oscar winners on your shelf")
        waitFor("Won 4 of 9")
        snap("laurels-winners")
        assertTrue(shows("counted up to the ceremony of 2026"))
        tap("Best Picture nominees"); waitFor("Nominated for Best Picture"); waitFor("Won Best Picture")
        snap("laurels-nominees")
        tap(card("Meridian")); waitFor("Rate"); waitFor("Won 4 Oscars")
    }

    @Test fun theSettingsStandOnTheirPage() {
        start(); waitFor("Continue watching")
        rule.place("You", "Switch profile")
        find(hasText("Settings")); tap(hasText("Settings")); waitFor("Search settings")
        find(hasText("Cards and title pages")); tap(hasText("Cards and title pages")); waitFor("Ribbons on posters")
        snap("settings-cards")
        find(words("Awards on title pages")); waitFor("Ages in the cast"); waitFor("Verdict on title pages"); waitFor("Awards on title pages")
        snap("settings-title-pages")
        tap(words("Verdict on title pages"))
        rule.waitUntil(5_000) { rule.waitForIdle(); !Prefs.titleVerdict }
        assertEquals("false", shelf["prefs.p1.titleVerdict"])
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneTitlePackTest : TitlePackBase("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletTitlePackTest : TitlePackBase("tablet")

/** The player's list of people says what you saw each of them in. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PlayerSeenThemTest {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createComposeRule()

    private val cast = listOf(CastMember("Mara Venn", "Ines", photoUrl = "demo:face/9/Mara Venn", personId = "p1"), CastMember("Tom Okafor", "The keeper", photoUrl = "demo:face/10/Tom Okafor", personId = "p2"),
        CastMember("Lise Brandt", "Radio voice", photoUrl = "demo:face/12/Lise Brandt"), CastMember("Ada Quill", "The pilot", personId = "p4"))
    private val here = Item("m9", "movie", "Night Signal", year = 2024)
    private fun film(id: String, name: String, seen: Boolean) = Item(id, "movie", name, year = 2020, userState = UserState(played = seen))
    private val asked = ArrayList<String>()
    private val desk = PlayerDesk(item = here, titlesOf = { id ->
        asked += id
        when (id) {
            "p1" -> listOf(here, film("m1", "Harbour Lights", true), film("m2", "Salt Road", false), film("m3", "The Long Tide", true), film("m4", "Ninefold", true))
            "p2" -> listOf(film("m5", "Lowtide", true))
            else -> listOf(film("m6", "Unseen", false))
        }
    })

    @Before fun fresh() { app.aurora.touch.clearTheTable(); app.aurora.touch.Memo.clear(); Prefs.chooseCastAges(true) }
    @After fun away() { Prefs.chooseCastAges(true); app.aurora.touch.Memo.clear(); app.aurora.touch.clearTheTable() }

    @Test fun theListOfPeopleSaysWhatYouSawThemIn() {
        rule.setContent { TouchTheme { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF101014))) { CastPanel(cast, desk) {} } } }
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("You saw them in Harbour Lights and The Long Tide")).fetchSemanticsNodes().isNotEmpty() }
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("You saw them in Lowtide")).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/phone-058-ages-player-cast.png")
        // The film that plays is not named, nor one not watched; who has nothing watched gets no line.
        assertEquals(2, rule.onAllNodes(hasText("You saw them in", substring = true)).fetchSemanticsNodes().size)
        assertEquals("each person once, and only those Silo knows", listOf("p1", "p2", "p4"), asked.sorted())
    }

    @Test fun offWithAgesInTheCast() {
        Prefs.chooseCastAges(false)
        rule.setContent { TouchTheme { CastPanel(cast, desk) {} } }
        rule.waitForIdle(); rule.mainClock.advanceTimeBy(500); rule.waitForIdle()
        assertTrue(rule.onAllNodes(hasText("You saw them in", substring = true)).fetchSemanticsNodes().isEmpty())
        assertTrue(asked.isEmpty())
    }
}
