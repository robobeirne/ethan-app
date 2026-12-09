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
    /** Silo keeps an in-app inbox for this profile: new episodes, requests ready. */
    val notifications: Boolean = false,
    /** Show Common Sense or MDBList age advice beside the certificate. */
    val showAdvisoryAge: Boolean = false,
    val hideEpisodeImages: Boolean = false,
    val hideEpisodeText: Boolean = false,
    /** never, ask or always; null when the profile never chose. */
    val introSkipMode: String? = null,
    val autoSkipCredits: Boolean = false,
    val autoSkipRecap: Boolean = false,
    /** Problem reports: null when the server or this profile has them off. */
    val issues: app.ethan.silo.IssueStatus? = null,
    /** What to do when playback keeps buffering on Auto: always (lower at once), ask or never. */
    val bufferingMode: String = "always",
    /** The server knows the setting; an older one has no row for it in Settings. */
    val bufferingSetting: Boolean = false,
    /** Silo lists the titles marked Not interested. */
    val hiddenList: Boolean = false,
    /** Silo keeps allowed titles for limited profiles. */
    val allowances: Boolean = false,
) {
    companion object {
        const val HIDE_IMAGES = "catalog.hide_unwatched_episode_images"
        const val HIDE_TEXT = "catalog.hide_unwatched_episode_overviews"
        const val SKIP_MODE = "playback.intro_skip_mode"
        const val SKIP_CREDITS = "playback.auto_skip_credits"
        const val SKIP_RECAP = "playback.auto_skip_recap"
        const val SHOW_ADVISORY = "catalog.show_advisory_age"
        const val BUFFERING_MODE = "playback.buffering_quality_mode"

        fun from(shuffle: Set<String>, clear: Boolean, v: Map<String, JsonElement>, notifications: Boolean = false, issues: app.ethan.silo.IssueStatus? = null): ServerFeatures {
            fun flag(k: String) = (v[k] as? JsonPrimitive)?.booleanOrNull == true
            val mode = (v[SKIP_MODE] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it in setOf("never", "ask", "always") }
            return ServerFeatures(shuffle, clear, notifications, flag(SHOW_ADVISORY), flag(HIDE_IMAGES), flag(HIDE_TEXT), mode, flag(SKIP_CREDITS), flag(SKIP_RECAP), issues,
                (v[BUFFERING_MODE] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it in setOf("always", "ask", "never") } ?: "always",
                BUFFERING_MODE in v)
        }
    }
}
