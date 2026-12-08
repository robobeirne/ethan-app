package app.ethan.tv

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/**
 * What the server offers this profile, and the choices the profile saved in
 * Silo itself, so they follow the person from the web app to the TV.
 */
data class ServerFeatures(
    /** Scope kinds Silo shuffles: library, series, season, library_collection, user_collection. */
    val shuffle: Set<String> = emptySet(),
    val clearProgress: Boolean = false,
    val hideEpisodeImages: Boolean = false,
    val hideEpisodeText: Boolean = false,
    /** never, ask or always; null when the profile never chose. */
    val introSkipMode: String? = null,
    val autoSkipCredits: Boolean = false,
    val autoSkipRecap: Boolean = false,
) {
    companion object {
        const val HIDE_IMAGES = "catalog.hide_unwatched_episode_images"
        const val HIDE_TEXT = "catalog.hide_unwatched_episode_overviews"
        const val SKIP_MODE = "playback.intro_skip_mode"
        const val SKIP_CREDITS = "playback.auto_skip_credits"
        const val SKIP_RECAP = "playback.auto_skip_recap"

        fun from(shuffle: Set<String>, clear: Boolean, v: Map<String, JsonElement>): ServerFeatures {
            fun flag(k: String) = (v[k] as? JsonPrimitive)?.booleanOrNull == true
            val mode = (v[SKIP_MODE] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it in setOf("never", "ask", "always") }
            return ServerFeatures(shuffle, clear, flag(HIDE_IMAGES), flag(HIDE_TEXT), mode, flag(SKIP_CREDITS), flag(SKIP_RECAP))
        }
    }
}
