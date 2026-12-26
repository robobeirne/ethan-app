package app.aurora.tv

import androidx.compose.ui.test.onAllNodesWithText
import org.junit.Assert.assertTrue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import app.aurora.silo.PlayRequest
import app.aurora.silo.Profile
import app.aurora.tv.ui.nav.BrowseFilter
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import org.junit.Test
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithContentDescription

/**
 * Every main screen, rendered at the Fire TV's 1920x1080 against the demo
 * library. The images land in app/build/outputs/roborazzi.
 */
@OptIn(ExperimentalTestApi::class)
class ScreensTest : ScreensBase() {
    @Test fun connect() { graph.enterDemo(false); graph.store.server = null; show(Route.Connect); snap("01-connect") }

    @Test fun profiles() { show(Route.Profiles); snap("02-profiles") }

    @Test fun home() { show(Route.Main()); snap("03-home") }

    @Test fun homeRows() {
        show(Route.Main())
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionRight, Key.DirectionRight))
        snap("04-home-rows")
    }

    @Test fun details() { show(Route.Details("m7")); snap("05-details") }

    @Test fun episodes() {
        show(Route.Details("s0"))
        keys(listOf(Key.DirectionDown, Key.Enter)) // the All episodes tab
        snap("06-episodes")
    }

    @Test fun search() {
        show(Route.Main(Tab.Search))
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.Enter)) // types "m"
        snap("07-search")
    }

    @Test fun myList() { show(Route.Main(Tab.MyList)); snap("08-my-list") }

    @Test fun player() {
        // Past the intro, so OK pauses the episode and does not press Skip intro.
        show(Route.Player(PlayRequest("s0e1x4", startAt = 600.0)))
        keys(listOf(Key.Enter), after = 1000) // pause: controls come back
        snap("09-player")
    }

    @Test fun playerEpisodes() {
        show(Route.Player(PlayRequest("s0e1x4", startAt = 900.0)))
        keys(listOf(Key.Enter), after = 1000) // pause: controls come back
        rule.onNodeWithContentDescription("Episodes").performClick(); settle(3000)
        snap("48-player-episodes")
    }

    @Test fun playerScrub() {
        show(Route.Player(PlayRequest("m0")))
        keys(listOf(Key.Back)) // hide the controls
        keys(listOf(Key.DirectionRight, Key.DirectionRight, Key.DirectionRight), after = 0)
        snap("10-player-scrub")
    }

    @Test fun skipIntro() {
        show(Route.Player(PlayRequest("s0e1x2", startAt = 40.0)))
        keys(listOf(Key.Back))
        snap("11-skip-intro")
    }

    @Test fun postPlay() {
        show(Route.Player(PlayRequest("s0e1x4", startAt = 2570.0)))
        snap("12-next-episode")
    }

    @Test fun rail() {
        show(Route.Main())
        keys(listOf(Key.DirectionLeft))
        snap("13-rail")
    }

    @Test fun topTen() {
        show(Route.Main())
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown))
        snap("14-top-ten")
    }

    @Test fun cardMenu() {
        show(Route.Main())
        keys(listOf(Key.DirectionDown, Key.Menu))
        snap("15-card-menu")
    }

    @Test fun films() { show(Route.Main(Tab.Films)); snap("16-films") }

    @Test fun browse() { show(Route.Main(Tab.Browse)); snap("17-browse") }

    @Test fun browseFiltered() {
        show(Route.Browse(BrowseFilter(type = "movie", language = "ko", sort = "rating_imdb")))
        snap("18-browse-filtered")
    }

    @Test fun person() { show(Route.Person("p0")); snap("19-person") }

    @Test fun settings() { show(Route.Main(Tab.Settings)); snap("20-settings") }

    @Test fun collection() {
        show(Route.Details("m15"))
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.Enter))
        snap("21-collection")
    }

    // ---- Added in 0.3.0 ----

    @Test fun searchRequests() {
        graph.pendingSearch = "harbour"
        show(Route.Main(Tab.Search))
        snap("22-search-requests")
    }

    @Test fun requestPanel() {
        graph.pendingSearch = "salt"
        show(Route.Main(Tab.Search))
        keys(listOf(Key.DirectionRight, Key.DirectionRight, Key.DirectionRight, Key.DirectionRight, Key.DirectionRight, Key.DirectionRight, Key.DirectionRight, Key.DirectionDown, Key.Enter))
        snap("23-request-panel")
    }

    @Test fun myRequests() {
        show(Route.Main(Tab.MyList))
        keys(listOf(Key.DirectionUp, Key.DirectionRight, Key.DirectionRight, Key.DirectionRight, Key.DirectionRight, Key.Enter))
        snap("24-my-requests")
    }

    @Test fun homeRowsEditor() { show(Route.HomeRows); snap("25-home-rows-editor") }

    @Test fun subtitleStyle() { show(Route.SubtitleStyle); snap("26-subtitle-style") }

    @Test fun chapters() {
        show(Route.Player(PlayRequest("m0", startAt = 1500.0)))
        keys(listOf(Key.Enter, Key.DirectionRight, Key.DirectionRight, Key.DirectionRight, Key.Enter), after = 2000)
        snap("27-player-chapters")
    }

    @Test fun findSubtitles() {
        show(Route.Player(PlayRequest("m0", startAt = 600.0)))
        keys(listOf(Key.Enter, Key.DirectionRight, Key.DirectionRight, Key.DirectionRight, Key.DirectionRight, Key.Enter), after = 1500)
        keys(listOf(Key.DirectionRight, Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.Enter), after = 1500)
        keys(listOf(Key.Enter), after = 2500)
        snap("28-find-subtitles")
    }

    @Test fun mergedRow() {
        graph.settings.mergeRows = true
        show(Route.Main())
        keys(listOf(Key.DirectionDown))
        snap("29-merged-row")
        graph.settings.mergeRows = false
    }

    @Test fun screensaver() {
        graph.saveHome(kotlinx.coroutines.runBlocking { graph.catalog.home() })
        rule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(LocalGraph provides graph) { app.aurora.tv.ui.components.Screensaver() }
        }
        settle()
        snap("30-screensaver")
    }

    @Test fun update() {
        val apk = app.aurora.tv.update.ReleaseAsset("aurora-0.8.0.apk", "https://example.invalid/aurora.apk", 21_400_000)
        val rel = app.aurora.tv.update.Release("v0.8.0", body = "- Faster Home on the Fire TV Stick Lite\n- Profile pictures\n- Fixes for subtitle timing")
        rule.setContent {
            val input = androidx.compose.ui.platform.LocalInputModeManager.current
            androidx.compose.runtime.LaunchedEffect(Unit) { input.requestInputMode(androidx.compose.ui.input.InputMode.Keyboard) }
            androidx.compose.runtime.CompositionLocalProvider(LocalGraph provides graph, app.aurora.tv.ui.nav.LocalNav provides app.aurora.tv.ui.nav.Navigator(Route.Main())) {
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(app.aurora.tv.ui.theme.G.ground)) {
                    app.aurora.tv.ui.screens.SettingsTab()
                    app.aurora.tv.ui.screens.UpdatePanel(app.aurora.tv.update.UpdateCheck.Available(rel, apk)) {}
                }
            }
        }
        settle(1500)
        snap("31-update")
    }

    // ---- Added in 0.4.0 ----

    @Test fun seriesRows() {
        show(Route.Main(Tab.Series))
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown))
        snap("32-series-new-on")
    }

    @Test fun allSeries() {
        show(Route.Main(Tab.Series))
        // Up from Play reaches the tab strip on Home. 0.47: All is the next tab.
        keys(listOf(Key.DirectionUp), after = 600)
        keys(listOf(Key.DirectionRight, Key.Enter))
        snap("33-all-series")
        org.junit.Assert.assertTrue("All Series did not open", rule.onAllNodesWithText("Filter", substring = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun filmsCollections() {
        show(Route.Main(Tab.Films))
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionDown))
        snap("34-films-collections")
    }
}
