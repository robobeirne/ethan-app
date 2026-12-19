package app.aurora.silo

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ---- 0.21: what Silo's web Settings pages read, for the same pages on the TV ----

/** A device that played on this profile, with its own setting overrides. */
@Serializable
data class SiloDevice(
    @SerialName("device_id") val id: String,
    @SerialName("device_name") val name: String = "",
    @SerialName("device_platform") val platform: String = "",
    @SerialName("custom_name") val customName: String? = null,
    @SerialName("is_current_device") val current: Boolean = false,
    @SerialName("last_seen_at") val lastSeenAt: String = "",
    @SerialName("changed_count") val changedCount: Int = 0,
    @SerialName("profile_name") val profileName: String = "",
) {
    val shownName: String get() = customName?.takeIf { it.isNotBlank() } ?: name.ifBlank { platform.ifBlank { "Unnamed device" } }
}

@Serializable
internal data class SiloDeviceList(val items: List<SiloDevice> = emptyList())

/** A place this account is signed in: a browser, a phone, this Fire TV. */
@Serializable
data class LoginSession(
    val id: String,
    @SerialName("device_name") val deviceName: String = "",
    @SerialName("device_platform") val platform: String? = null,
    @SerialName("ip_address") val ip: String = "",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("last_seen_at") val lastSeenAt: String? = null,
    @SerialName("expires_at") val expiresAt: String = "",
    val current: Boolean = false,
)

@Serializable
internal data class LoginSessionList(val items: List<LoginSession> = emptyList())

/** A capability answer in Silo's common shape: state is available, disabled, not_configured or unsupported. */
@Serializable
data class SiloCapability(
    val state: String = "unsupported",
    val allowed: Boolean = false,
    @SerialName("revoke_other_sessions") val revokeOthers: Boolean = true,
) {
    val on: Boolean get() = state == "available" && allowed
}

/** A service such as Trakt or Simkl that keeps watch history in step with Silo. */
@Serializable
data class WatchProvider(
    val key: String,
    @SerialName("display_name") val displayName: String = "",
) {
    val name: String get() = displayName.ifBlank { key.replaceFirstChar { it.uppercase() } }
}

@Serializable
internal data class WatchProviderList(val items: List<WatchProvider> = emptyList())

@Serializable
data class ProviderConnection(
    val provider: String = "",
    val connected: Boolean = false,
    @SerialName("display_name") val displayName: String = "",
    @SerialName("provider_username") val username: String? = null,
    @SerialName("auth_method") val authMethod: String = "",
    @SerialName("scrobble_enabled") val scrobble: Boolean = false,
    @SerialName("import_watched_enabled") val importWatched: Boolean = false,
    @SerialName("export_watched_enabled") val exportWatched: Boolean = false,
    @SerialName("last_inbound_sync_at") val lastInbound: String? = null,
    @SerialName("last_outbound_sync_at") val lastOutbound: String? = null,
    @SerialName("last_error") val lastError: String? = null,
)

/** A code to type at the provider's site. Poll until the person approves it. */
@Serializable
data class ProviderDeviceAuth(
    val id: String,
    @SerialName("user_code") val userCode: String,
    @SerialName("verification_url") val url: String,
    @SerialName("interval_seconds") val intervalSeconds: Int = 5,
    @SerialName("expires_at") val expiresAt: String = "",
)

/** Where a device sign-in stands. */
sealed interface ProviderAuthState {
    data object Waiting : ProviderAuthState
    data object Expired : ProviderAuthState
    data object Declined : ProviderAuthState
    data class Connected(val connection: ProviderConnection) : ProviderAuthState
}

@Serializable
data class EmailPrefs(
    val mode: String = "off",
    @SerialName("custom_email") val customEmail: String = "",
)

/** What other apps need to sign in to Silo: its Jellyfin-compatible address and the login kinds it takes. */
@Serializable
data class ConnectInfo(
    val account: ConnectAccount = ConnectAccount(),
    val jellyfin: JellyfinInfo = JellyfinInfo(),
)

@Serializable
data class ConnectAccount(
    @SerialName("password_login_available") val password: Boolean = false,
    @SerialName("directory_login_available") val directory: Boolean = false,
    @SerialName("directory_username") val directoryUsername: String? = null,
)

@Serializable
data class JellyfinInfo(
    val enabled: Boolean = false,
    @SerialName("public_url") val publicUrl: String = "",
    @SerialName("server_name") val serverName: String = "",
)

/** A sign-in provider linked to the account, such as Plex or a company directory. */
@Serializable
data class AccountIdentity(
    val id: String,
    @SerialName("provider_name") val providerName: String = "",
    val username: String = "",
    val email: String = "",
    @SerialName("display_name") val displayName: String = "",
)

@Serializable
internal data class AccountIdentityList(val items: List<AccountIdentity> = emptyList())

/** A Plex, Emby or Jellyfin server that sends Silo what people watch there. */
@Serializable
data class WebhookConnection(
    val id: String,
    val provider: String = "",
    @SerialName("server_name") val serverName: String = "",
    @SerialName("last_webhook_received_at") val lastReceived: String? = null,
    @SerialName("last_webhook_error_message") val lastError: String? = null,
)

@Serializable
internal data class WebhookConnectionList(val items: List<WebhookConnection> = emptyList())

/** One import of watch history from Plex, Emby or Jellyfin. */
@Serializable
data class HistoryImportRun(
    val id: String,
    @SerialName("source_type") val source: String = "",
    val status: String = "",
    val terminal: Boolean = true,
    @SerialName("created_at") val createdAt: String = "",
    val matched: Int = 0,
    val unmatched: Int = 0,
    @SerialName("history_created") val historyCreated: Int = 0,
    @SerialName("error_message") val error: String? = null,
)

@Serializable
internal data class HistoryImportRunList(val items: List<HistoryImportRun> = emptyList())

/** What Silo learned about the link to this Fire TV. */
@Serializable
data class PlaybackConnectionInfo(
    val connection: String = "",
    @SerialName("auto_budget_kbps") val autoBudgetKbps: Int? = null,
    @SerialName("learned_limit") val learnedLimit: LearnedLimit? = null,
)

@Serializable
data class LearnedLimit(
    val kbps: Int = 0,
    @SerialName("expires_at") val expiresAt: String = "",
)

/** A library the profile may browse, for the Libraries page. */
@Serializable
data class UserLibrary(
    val id: String,
    val name: String = "",
    val type: String = "",
    @SerialName("sort_order") val sortOrder: Int = 0,
)

@Serializable
internal data class UserLibraryList(val items: List<UserLibrary> = emptyList())

/** Silo's settings keys the TV pages use, with the defaults its settings contract gives them. */
object SettingKeys {
    private fun p(v: String) = kotlinx.serialization.json.JsonPrimitive(v)
    private fun p(v: Boolean) = kotlinx.serialization.json.JsonPrimitive(v)
    private fun p(v: Int) = kotlinx.serialization.json.JsonPrimitive(v)
    private val nul = kotlinx.serialization.json.JsonNull

    const val QUALITY = "playback.preferred_quality"
    const val MAX_BITRATE = "playback.max_bitrate_kbps"
    const val AUTO_NEXT = "playback.auto_play_next"
    const val NEXT_PROMPT = "playback.next_up_prompt_seconds"
    const val SKIP_BACK = "player.video_skip_back_seconds"
    const val SKIP_FORWARD = "player.video_skip_forward_seconds"
    const val AUDIO_LANG = "playback.audio_language"
    const val SUB_LANG = "playback.subtitle_language"
    const val SUB_MODE = "playback.subtitle_mode"
    const val FORCED = "playback.show_forced_subtitles"
    const val METADATA_LANG = "catalog.metadata_language"
    const val TITLE_ART = "ui.title_art"
    const val THEME_MUSIC = "ui.theme_music_enabled"
    const val HIDE_WATCHED = "home.hide_watched_items"
    const val NEXT_UP_MODE = "ui.next_up_mode"
    const val NEW_FIRST = "ui.next_up_new_releases_first"
    const val HIDDEN_LIBRARIES = "ui.disabled_library_ids"
    const val AUTO_REQUEST = "requests.watchlist_auto_request"
    const val DATE_FORMAT = "ui.date_format"
    const val TIME_FORMAT = "ui.time_format"
    const val HIGH_CONTRAST = "ui.high_contrast"
    const val TEXT_SCALE = "ui.text_scale"

    /** Keys whose value this Fire TV may hold on its own, over the profile's. */
    val deviceScoped = setOf(
        QUALITY, MAX_BITRATE, AUTO_NEXT, NEXT_PROMPT, AUDIO_LANG, SUB_LANG, SUB_MODE, FORCED, TITLE_ART, THEME_MUSIC, HIGH_CONTRAST, TEXT_SCALE,
        "playback.buffering_quality_mode", "playback.intro_skip_mode", "playback.auto_skip_credits", "playback.auto_skip_recap",
    )

    val defaults: Map<String, kotlinx.serialization.json.JsonElement> = mapOf(
        QUALITY to p("auto"), MAX_BITRATE to nul, AUTO_NEXT to p(true), NEXT_PROMPT to p(30),
        SKIP_BACK to p(10), SKIP_FORWARD to p(30),
        AUDIO_LANG to nul, SUB_LANG to nul, SUB_MODE to p("auto"), FORCED to p(true), METADATA_LANG to nul,
        TITLE_ART to p(true), THEME_MUSIC to p(false), HIDE_WATCHED to p(false), NEXT_UP_MODE to p("combined"), NEW_FIRST to p(false),
        HIDDEN_LIBRARIES to nul, AUTO_REQUEST to p(true), DATE_FORMAT to p("auto"), TIME_FORMAT to p("auto"),
        HIGH_CONTRAST to p(false), TEXT_SCALE to p("default"),
        "playback.buffering_quality_mode" to p("always"), "playback.intro_skip_mode" to p("ask"),
        "playback.auto_skip_credits" to p(false), "playback.auto_skip_recap" to p(false),
        "catalog.show_advisory_age" to p(false), "catalog.hide_unwatched_episode_images" to p(false), "catalog.hide_unwatched_episode_overviews" to p(false),
    )

    /** ui.disabled_library_ids as Silo stores it: an array of numbers, or the older JSON string of one. */
    fun libraryIds(v: kotlinx.serialization.json.JsonElement?): Set<String> {
        val arr = when (v) {
            is kotlinx.serialization.json.JsonArray -> v
            is kotlinx.serialization.json.JsonPrimitive -> if (v.isString) runCatching { SiloJson.parseToJsonElement(v.content) as? kotlinx.serialization.json.JsonArray }.getOrNull() else null
            else -> null
        } ?: return emptySet()
        return arr.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.content?.takeIf { s -> s.isNotBlank() } }.toSet()
    }

    /** The array to store for [ids], numbers where they are numbers. */
    fun libraryIdsJson(ids: kotlin.collections.Collection<String>): kotlinx.serialization.json.JsonElement =
        if (ids.isEmpty()) nul else kotlinx.serialization.json.JsonArray(ids.sorted().map { id -> id.toLongOrNull()?.let { p(it.toInt()) } ?: p(id) })
}
