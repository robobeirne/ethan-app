package app.ethan.silo

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

// Requests, home row settings, theme songs, chapters and subtitle tools.
// All of these are native Silo v2 features; the calls live on [Extras].

/** A chapter of one file. Times are source seconds. */
@Serializable
data class Chapter(
    val index: Int = 0,
    val title: String = "",
    @SerialName("start_seconds") val start: Double = 0.0,
    @SerialName("end_seconds") val end: Double = 0.0,
    @SerialName("thumbnail_url") val thumbnailUrl: String? = null,
)

@Serializable
data class ThemeSong(val id: String, val title: String? = null, val container: String? = null, @SerialName("duration_seconds") val durationSeconds: Int? = null)

@Serializable
data class ThemeSongSet(val items: List<ThemeSong> = emptyList(), @SerialName("owner_id") val ownerId: String? = null)

@Serializable
data class FeatureState(val allowed: Boolean = false, val state: String = "unsupported", @SerialName("requests_enabled") val requestsEnabled: Boolean? = null, val enabled: Boolean? = null) {
    val usable: Boolean get() = allowed && state == "available" && requestsEnabled != false && enabled != false
}

@Serializable
data class ThemeGrant(val url: String, @SerialName("content_type") val contentType: String? = null)

/** A title from the request provider (TMDB), on the server or not. */
@Serializable
data class RequestMedia(
    @SerialName("tmdb_id") val tmdbId: Long,
    @SerialName("media_type") val mediaType: String,
    val title: String = "",
    val year: Int? = null,
    val overview: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    @SerialName("vote_average") val voteAverage: Double? = null,
    /** available, partially_available, requested, unavailable and the like. */
    val availability: String? = null,
    @SerialName("library_content_id") val libraryContentId: String? = null,
    val request: MediaRequest? = null,
) {
    val posterUrl: String? get() = tmdbImage(posterPath, "w342")
    val backdropUrl: String? get() = tmdbImage(backdropPath, "w1280")
    val onServer: Boolean get() = libraryContentId != null || availability == "available"
}

@Serializable
data class RequestSearch(val results: List<RequestMedia> = emptyList())

@Serializable
data class RequestDownload(val phase: String = "", val percent: Int? = null, @SerialName("estimated_completion_at") val eta: String? = null)

@Serializable
data class MediaRequest(
    val id: String,
    @SerialName("tmdb_id") val tmdbId: Long = 0,
    @SerialName("media_type") val mediaType: String = "movie",
    val title: String? = null,
    val year: Int? = null,
    val status: String = "pending",
    val outcome: String = "active",
    val state: String = "",
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("poster_url") val posterUrlRaw: String? = null,
    @SerialName("library_content_id") val libraryContentId: String? = null,
    @SerialName("last_error") val lastError: String? = null,
    val download: RequestDownload? = null,
    @SerialName("created_at") val createdAt: String? = null,
) {
    val posterUrl: String? get() = posterUrlRaw ?: tmdbImage(posterPath, "w342")

    /** One short line for a card: Waiting for approval, Downloading 43%, Ready to watch. */
    val statusText: String get() = when {
        outcome == "declined" -> "Declined"
        outcome == "cancelled" -> "Cancelled"
        outcome == "failed" -> "Failed" + (lastError?.let { ": $it" } ?: "")
        status == "completed" || libraryContentId != null -> "Ready to watch"
        status == "downloading" -> "Downloading" + (download?.percent?.let { " $it%" } ?: "")
        status == "queued" -> "Queued"
        status == "approved" -> "Approved"
        else -> "Waiting for approval"
    }

    /** The same state, short enough for the foot of a poster. */
    val cardText: String get() = when {
        outcome == "failed" -> "Failed"
        status == "completed" || libraryContentId != null -> "Ready"
        status == "downloading" -> download?.percent?.let { "Getting $it%" } ?: "Getting"
        outcome == "declined" || outcome == "cancelled" || status == "queued" || status == "approved" -> statusText
        else -> "Requested"
    }
}

@Serializable
data class MediaRequestPage(val items: List<MediaRequest> = emptyList())

@Serializable
data class NewRequest(
    @SerialName("tmdb_id") val tmdbId: Long,
    @SerialName("media_type") val mediaType: String,
    val year: Int? = null,
    val overview: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
)

/** One home row as the acting profile sees it, with its own hide flag and position. */
@Serializable
data class SectionSetting(
    val id: String,
    @SerialName("section_type") val sectionType: String = "",
    val title: String = "",
    @SerialName("default_title") val defaultTitle: String? = null,
    val hidden: Boolean = false,
    val position: Int? = null,
    @SerialName("is_custom") val isCustom: Boolean = false,
    val featured: Boolean? = null,
    @SerialName("item_limit") val itemLimit: Int? = null,
    val config: JsonObject? = null,
) {
    val label: String get() = title.ifBlank { defaultTitle.orEmpty() }.ifBlank { sectionType.replace('_', ' ').replaceFirstChar(Char::uppercase) }
}

@Serializable
data class SectionSettingList(val items: List<SectionSetting> = emptyList())

@Serializable
data class SectionOverride(
    val id: String? = null,
    @SerialName("section_id") val sectionId: String? = null,
    val position: Int? = null,
    val hidden: Boolean = false,
    val title: String? = null,
    @SerialName("section_type") val sectionType: String? = null,
    val featured: Boolean? = null,
    @SerialName("item_limit") val itemLimit: Int? = null,
    val config: JsonObject? = null,
)

@Serializable
data class SectionOverrideList(val items: List<SectionOverride> = emptyList())

@Serializable
data class SectionOverrideBody(val overrides: List<SectionOverride>, @SerialName("listed_ids") val listedIds: List<String>)

/** A subtitle a provider such as OpenSubtitles offers for one file. */
@Serializable
data class SubtitleResult(
    val id: String,
    val provider: String = "",
    val language: String = "",
    @SerialName("release_name") val releaseName: String = "",
    val format: String? = null,
    val score: Double = 0.0,
    val downloads: Int = 0,
    @SerialName("hearing_impaired") val hearingImpaired: Boolean = false,
)

@Serializable
data class SubtitleSearch(val results: List<SubtitleResult> = emptyList(), val warnings: List<String> = emptyList())

@Serializable
data class SubtitleSearchBody(@SerialName("media_file_id") val mediaFileId: String, val languages: List<String>)

@Serializable
data class SubtitleDownloadBody(
    @SerialName("media_file_id") val mediaFileId: String,
    val provider: String,
    @SerialName("subtitle_id") val subtitleId: String,
    val language: String,
    @SerialName("release_name") val releaseName: String,
    val score: Double,
    @SerialName("hearing_impaired") val hearingImpaired: Boolean,
)

/**
 * How subtitles look, in Silo's shared format, so a style set in the web app
 * follows the profile to the TV. Sizes run small to xxlarge.
 */
@Serializable
data class SubtitleStyle(
    val fontSize: String = "large",
    val fontFamily: String = "sans-serif",
    val fontColor: String = "#ffffff",
    val textOpacity: Int = 100,
    val backgroundColor: String = "#000000",
    /** box, shadow, outline or none. */
    val backgroundStyle: String = "box",
    val backgroundOpacity: Int = 75,
    val textOutline: Boolean = false,
    val textOutlineColor: String = "#000000",
    /** bottom, lower-third or top. */
    val position: String = "bottom",
) {
    /** Text size as a fraction of the video height, the way Android captions measure it. */
    val heightFraction: Float get() = when (fontSize) {
        "small" -> 0.040f; "medium" -> 0.048f; "xlarge" -> 0.068f; "xxlarge" -> 0.080f; else -> 0.057f
    }
}

@Serializable
data class SubtitleAppearanceSetting(@SerialName("effective_value") val effectiveValue: String = "{}")

@Serializable
data class SubtitleAppearanceBody(val value: String)

fun tmdbImage(path: String?, size: String): String? = when {
    path.isNullOrBlank() -> null
    path.startsWith("http") || path.startsWith("demo:") || path.startsWith("/api/") -> path
    else -> "https://image.tmdb.org/t/p/$size$path"
}

/** Extra Silo features the app shows only when the server says they are on. */
interface Extras {
    /** A to Z jump positions for a title-sorted query; empty when the server has no letter index. */
    suspend fun letters(q: CatalogQuery): List<Letter> = emptyList()

    /** The profile's thumbs ratings, item id to 1 to 10. */
    suspend fun myRatings(): Map<String, Int> = emptyMap()

    /** Titles and episodes the profile watched, most recent first. */
    suspend fun history(limit: Int = 200): List<Item> = emptyList()

    /** Collections the server shows each library, grouped by library. Empty when Silo has none. */
    suspend fun serverCollections(): ServerCollections = ServerCollections()

    /** The titles in one server collection, in the collection's own order. */
    suspend fun collectionItems(id: String, limit: Int = 30): List<Item> = emptyList()

    /** Asks Silo to look for trailers for [id]: "queued", "cooldown" or "disabled". */
    /** The profile's own collections, then those other profiles on the login share. */
    suspend fun personalCollections(): List<PersonalCollection> = emptyList()
    /** What this server's personal collections can do, MDBList account lists included. */
    suspend fun collectionCapabilities(): CollectionCapabilities = CollectionCapabilities()
    /** The lists of the profile's connected MDBList account, private ones included. */
    suspend fun myMdbListLists(): List<MdbListAccountList> = emptyList()
    /** Imports an MDBList list as a collection Silo keeps in sync. */
    suspend fun importMdbList(list: MdbListAccountList): PersonalCollection = throw SiloException(501, "This server can't import MDBList lists.")
    /** One page of a personal collection's titles, in the collection's own order. */
    suspend fun personalCollectionItems(id: String, cursor: String? = null, limit: Int = 60): ItemPage = ItemPage(emptyList())
    suspend fun refreshTrailers(id: String): String = "disabled"

    suspend fun requestStatus(): FeatureState = FeatureState()
    suspend fun searchRequests(text: String): List<RequestMedia> = emptyList()
    suspend fun createRequest(media: RequestMedia): MediaRequest = throw SiloException(501, "Requests are off on this server.")
    suspend fun myRequests(): List<MediaRequest> = emptyList()
    suspend fun cancelRequest(id: String) {}

    suspend fun homeRowSettings(): List<SectionSetting> = emptyList()
    /** Saves the profile's row order and hidden rows. [rows] is the full list in the new order. */
    suspend fun saveHomeRows(rows: List<SectionSetting>) {}
    suspend fun resetHomeRows() {}

    suspend fun themeSongsOn(): Boolean = false
    /** A playable URL for the title's first theme song, or null. */
    suspend fun themeSong(item: Item): String? = null

    suspend fun subtitleProvidersOn(): Boolean = false
    suspend fun searchSubtitles(fileId: String, languages: List<String>): SubtitleSearch = SubtitleSearch()
    suspend fun downloadSubtitle(fileId: String, result: SubtitleResult) {}

    suspend fun subtitleStyle(): SubtitleStyle = SubtitleStyle()
    suspend fun saveSubtitleStyle(style: SubtitleStyle) {}

    // ---- Watch Tonight: resume, next up and taste picks, best first ----
    suspend fun watchTonight(limit: Int = 5): WatchTonight = WatchTonight()
    /** A deck of picks. [mode] is continue or discover; [exclude] holds ids already passed over. */
    suspend fun watchTonightCards(mode: String, exclude: List<String> = emptyList(), limit: Int = 12): WatchTonightCards = WatchTonightCards()

    // ---- Shuffle: Silo picks every item, so nothing repeats until the whole scope played ----
    /** The scope kinds this server shuffles: library, series, season, library_collection, user_collection. */
    suspend fun shuffleKinds(): Set<String> = emptySet()
    suspend fun startShuffle(kind: String, id: String): Shuffle = throw SiloException(501, "This server can't shuffle.")
    suspend fun shuffle(id: String): Shuffle = throw SiloException(501, "This server can't shuffle.")
    /** After [from] played: next becomes current and Silo picks a new next. */
    suspend fun advanceShuffle(id: String, from: String): Shuffle = shuffle(id)
    /** Swaps the announced [next] for another pick. */
    suspend fun skipShuffle(id: String, next: String): Shuffle = shuffle(id)
    suspend fun endShuffle(id: String) {}

    // ---- Server recommendation rows, per profile ----
    suspend fun forYouRows(limit: Int = 20): List<RecommendationRow> = emptyList()
    suspend fun recommendationSection(kind: String, key: String?, limit: Int = 60): RecommendationRow? = null

    // ---- Progress ----
    /** True when the server clears a resume position without touching watched state. */
    suspend fun canClearProgress(): Boolean = false
    suspend fun clearProgress(id: String) {}

    /** One page of a server collection, in its own order. */
    suspend fun serverCollectionItems(id: String, cursor: String? = null, limit: Int = 60): ItemPage = ItemPage(emptyList())

    // ---- History ----
    /** One page of what the profile watched, newest first, one card per film or series. */
    suspend fun watchHistory(cursor: String? = null, limit: Int = 50): ItemPage = ItemPage(emptyList())
    /** Removes plays. scope item removes the title (a series: all its episodes); show widens an episode to its series. */
    suspend fun removeFromHistory(contentId: String, scope: String = "item") {}

    // ---- Notifications ----
    suspend fun notificationsOn(): Boolean = false
    suspend fun notifications(unreadOnly: Boolean = false, cursor: String? = null): NotificationPage = NotificationPage()
    suspend fun unreadNotifications(): Int = 0
    suspend fun markNotificationRead(id: String) {}
    /** Marks everything up to [through], the read_cutoff of the list on screen, as read. */
    suspend fun markAllNotificationsRead(through: String) {}

    /** Saves one of the profile's Silo settings. */
    suspend fun saveProfileSetting(key: String, value: kotlinx.serialization.json.JsonElement) {}

    /** The profile's effective values for [keys] from Silo's settings, as stored JSON. Missing keys are absent. */
    suspend fun profileSettings(keys: List<String>): Map<String, kotlinx.serialization.json.JsonElement> = emptyMap()
}

@Serializable
data class NotificationItem(
    val id: String,
    val type: String = "",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("read_at") val readAt: String? = null,
    @SerialName("series_id") val seriesId: String? = null,
    @SerialName("series_title") val seriesTitle: String? = null,
    @SerialName("episode_id") val episodeId: String? = null,
    @SerialName("episode_title") val episodeTitle: String? = null,
    @SerialName("season_number") val seasonNumber: Int? = null,
    @SerialName("episode_number") val episodeNumber: Int? = null,
    @SerialName("poster_url") val posterUrl: String? = null,
) {
    val unread get() = readAt == null
}

@Serializable
data class NotificationPage(
    val items: List<NotificationItem> = emptyList(),
    val page: PageInfo? = null,
    /** Pass to read-all so a notification that arrives meanwhile stays unread. */
    @SerialName("read_cutoff") val readCutoff: String = "",
)

@Serializable
internal data class InAppCapability(val enabled: Boolean = false)

@Serializable
internal data class NotificationCapability(val allowed: Boolean = false, val state: String = "", @SerialName("in_app") val inApp: InAppCapability = InAppCapability())

@Serializable
internal data class UnreadCount(val count: Int = 0)

/** A one-use pass for Silo's live events socket. */
@Serializable
data class EventsTicket(
    val ticket: String,
    @SerialName("expires_in") val expiresIn: Int = 30,
    @SerialName("max_connection_seconds") val maxConnectionSeconds: Int = 300,
    val protocol: String = "silo.events.v2",
)

@Serializable
data class WatchTonight(
    val items: List<Item> = emptyList(),
    /** No taste yet and nothing in progress: the picks are generic. */
    @SerialName("is_cold") val isCold: Boolean = false,
)

@Serializable
data class WatchTonightCards(
    val items: List<Item> = emptyList(),
    @SerialName("has_more") val hasMore: Boolean = false,
    /** The exclusion list is full: start again with none. */
    @SerialName("paging_limited") val pagingLimited: Boolean = false,
    @SerialName("is_cold") val isCold: Boolean = false,
)

@Serializable
data class ShuffleScope(val kind: String, val id: String, val title: String = "", @SerialName("parent_title") val parentTitle: String? = null)

@Serializable
data class Shuffle(val id: String, val scope: ShuffleScope, val current: Item, val next: Item)

@Serializable
internal data class ShuffleCapability(val allowed: Boolean = false, val state: String = "", @SerialName("scope_kinds") val scopeKinds: List<String> = emptyList())

@Serializable
data class RecommendationRow(
    val type: String = "",
    val title: String = "",
    /** With [key], names the full list: absent means no See all page. */
    val kind: String? = null,
    val key: String? = null,
    val items: List<Item> = emptyList(),
)

@Serializable
internal data class RecommendationRows(val items: List<RecommendationRow> = emptyList())

@Serializable
internal data class ProgressCapability(val allowed: Boolean = false, val state: String = "", @SerialName("clear_resume_position") val clearResumePosition: Boolean = false)

@Serializable
internal data class EffectiveSetting(val key: String, val value: kotlinx.serialization.json.JsonElement = kotlinx.serialization.json.JsonNull)

@Serializable
internal data class EffectiveSettings(val items: List<EffectiveSetting> = emptyList())

// ---- Server collections: lists an admin built in Silo, such as Oscar winners or IMDb Top 250 ----

@Serializable
data class CollectionCard(
    val id: String,
    val title: String,
    @SerialName("poster_url") val posterUrl: String? = null,
    @SerialName("item_count") val itemCount: Int = 0,
    val featured: Boolean = false,
)

@Serializable
data class ServerCollectionLibrary(
    @SerialName("library_id") val libraryId: String,
    @SerialName("library_name") val libraryName: String = "",
    val collections: List<CollectionCard> = emptyList(),
)

@Serializable
data class ServerCollections(val libraries: List<ServerCollectionLibrary> = emptyList())

/** A profile's own collection: made by hand, a smart query, or synced from MDBList or TMDB. */
@Serializable
data class PersonalCollection(
    val id: String,
    val name: String,
    val description: String = "",
    @SerialName("collection_type") val type: String = "manual",
    @SerialName("is_shared") val shared: Boolean = false,
    @SerialName("creator_profile_id") val creatorProfileId: String? = null,
    @SerialName("source_url") val sourceUrl: String = "",
    @SerialName("item_count") val itemCount: Int = 0,
    @SerialName("poster_url") val posterUrl: String = "",
    @SerialName("last_sync_status") val lastSyncStatus: String = "",
) {
    val fromMdbList: Boolean get() = type == "mdblist"
}

@Serializable
data class PersonalCollectionPage(val items: List<PersonalCollection> = emptyList())

@Serializable
data class CollectionCapabilities(
    val imports: Boolean = false,
    @SerialName("import_sources") val importSources: List<String> = emptyList(),
    /** The profile has an MDBList connection Silo can read lists with. */
    @SerialName("mdblist_account_lists") val mdbListAccountLists: Boolean = false,
    /** Connecting MDBList in Silo's Watch Providers would turn [mdbListAccountLists] on. */
    @SerialName("mdblist_account_lists_connectable") val mdbListConnectable: Boolean = false,
)

@Serializable
data class MdbListAccountList(
    val name: String,
    val url: String,
    @SerialName("media_types") val mediaTypes: List<String> = emptyList(),
    val items: Int = 0,
    val private: Boolean = false,
    val dynamic: Boolean = false,
    val owned: Boolean = true,
)

@Serializable
data class MdbListAccountListPage(val items: List<MdbListAccountList> = emptyList(), val configured: Boolean = false)

@Serializable
internal data class MdbListImport(val title: String, val url: String)

@Serializable
internal data class CollectionImportResult(val collection: PersonalCollection)

@Serializable
data class RatingEntry(@SerialName("item_id") val itemId: String, val rating: Int)

@Serializable
data class RatingPage(val items: List<RatingEntry> = emptyList(), val page: PageInfo? = null)

@Serializable
data class TrailerRefresh(val status: String = "")
