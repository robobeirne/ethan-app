package app.ethan.tv.ui.screens

import app.ethan.silo.HomeSection
import app.ethan.silo.Item
import app.ethan.silo.RecommendationRow
import app.ethan.silo.UserState
import app.ethan.tv.ServerFeatures
import app.ethan.tv.ui.components.episodesLeft
import app.ethan.tv.ui.player.skipLabel
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeExtrasTest {
    private fun row(id: String, type: String, title: String = id) = HomeSection(id, title, type, items = listOf(Item(id = "$id-1")))

    @Test fun serverRowsGoAfterResumeRowsAndTheFirstRow() {
        val home = listOf(row("cw", "continue_watching", "Continue Watching"), row("tp", "recommended_for_you", "Top Picks"), row("ra", "recently_added", "New"))
        val out = withServerRows(home, listOf(
            RecommendationRow("cluster", "Because You Enjoy Crime", items = listOf(Item(id = "x"))),
            RecommendationRow("top_rated", "top picks", items = listOf(Item(id = "y"))), // Home already has it
            RecommendationRow("popular", "Empty"),
        ))
        assertEquals(listOf("cw", "tp", "silo-fy-0", "ra"), out.map { it.id })
    }

    @Test fun episodesLeftOnlyOnStartedUnfinishedSeries() {
        val s = Item(id = "s", type = "series")
        assertEquals(3, episodesLeft(s.copy(userState = UserState(unplayedCount = 3, watchedCount = 5))))
        assertNull(episodesLeft(s.copy(userState = UserState(unplayedCount = 8))))
        assertNull(episodesLeft(s.copy(userState = UserState(played = true, unplayedCount = 0, watchedCount = 8))))
        assertNull(episodesLeft(Item(id = "m", userState = UserState(unplayedCount = 3, watchedCount = 1))))
    }

    @Test fun profileSettingsFromSilo() {
        val f = ServerFeatures.from(setOf("series"), true, mapOf(
            ServerFeatures.HIDE_IMAGES to JsonPrimitive(true), ServerFeatures.SKIP_MODE to JsonPrimitive("never"), ServerFeatures.SKIP_RECAP to JsonPrimitive(false),
        ))
        assertTrue(f.hideEpisodeImages && f.clearProgress)
        assertFalse(f.hideEpisodeText || f.autoSkipRecap)
        assertEquals("never", f.introSkipMode)
        assertNull(ServerFeatures.from(emptySet(), false, mapOf(ServerFeatures.SKIP_MODE to JsonPrimitive("sometimes"))).introSkipMode)
        assertEquals("Skip Credits", skipLabel("credits"))
    }
}
