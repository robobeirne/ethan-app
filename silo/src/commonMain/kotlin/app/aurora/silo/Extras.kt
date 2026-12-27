package app.aurora.silo

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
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
    /** Search and discovery answer with the request's state, not the request itself. */
    @SerialName("request") val state: RequestState? = null,
    /** The request itself, when the app already holds it (My List, a request just made). */
    @Transient val request: MediaRequest? = null,
) {
    /** The title's active request, from whichever of the two the answer carried. */
    val active: MediaRequest? get() = request ?: state?.requestId?.let { id ->
        MediaRequest(id, tmdbId, mediaType, title, year, status = state.status ?: "pending", state = state.state.orEmpty(), download = state.download)
    }
    val posterUrl: String? get() = tmdbImage(posterPath, "w342")
    val backdropUrl: String? get() = tmdbImage(backdropPath, "w1280")
    val onServer: Boolean get() = libraryContentId != null || availability == "available"
}

@Serializable
data class RequestSearch(val results: List<RequestMedia> = emptyList())

/** One of Silo's request discovery rows, such as Trending Movies: titles from the request provider. */
@Serializable
data class DiscoverRow(val key: String = "", val title: String = "", val results: List<RequestMedia> = emptyList())

@Serializable
internal data class DiscoverRowPage(val items: List<DiscoverRow> = emptyList())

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
    /** Required: Silo refuses a request without a title (422). */
    val title: String,
    val year: Int? = null,
    val overview: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    /** Series only: the seasons to fetch. Left out, Silo takes every aired season the library lacks. */
    val seasons: List<Int>? = null,
)

/** GET /requests/detail: a series' seasons and where the title's request stands for this profile. */
@Serializable
data class RequestDetail(
    val seasons: List<RequestSeason> = emptyList(),
    val request: RequestState = RequestState(),
) {
    /** Seasons a request could still add: not all in the library and not already asked for. */
    val missing: List<RequestSeason> get() = seasons.filter { it.availability != "available" && !it.requested }
}

@Serializable
data class RequestSeason(
    @SerialName("season_number") val number: Int,
    val name: String? = null,
    @SerialName("episode_count") val episodeCount: Int = 0,
    val availability: String = "missing",
    val requested: Boolean = false,
) {
    val label: String get() = name?.takeIf { it.isNotBlank() } ?: "Season $number"
}

@Serializable
data class RequestState(
    val status: String? = null,
    val state: String? = null,
    val download: RequestDownload? = null,
    val requestable: Boolean = false,
    val reason: String? = null,
    @SerialName("request_id") val requestId: String? = null,
    val following: Boolean = false,
    @SerialName("requested_by_viewer") val requestedByViewer: Boolean = false,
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
    /** A row this profile built from the recipe gallery, not an admin row. */
    @SerialName("is_user_added") val isUserAdded: Boolean? = null,
    @SerialName("user_section_type") val userSectionType: String? = null,
    @SerialName("user_config") val userConfig: JsonObject? = null,
    @SerialName("user_title") val userTitle: String? = null,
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
    /** The franchise roads this catalog knows. The demo library brings its own. */
    fun sagas(): List<app.aurora.silo.discover.Saga> = app.aurora.silo.discover.Sagas.all
    /** The directors this catalog knows, each as a road of their films. */
    fun directors(): List<app.aurora.silo.discover.Saga> = app.aurora.silo.discover.Directors.all
    /** The actors this catalog knows, each as a road of the films they are known for. */
    fun actors(): List<app.aurora.silo.discover.Saga> = app.aurora.silo.discover.Actors.all
    /** The prizes this catalog knows, each as a road of its winners. */
    fun awards(): List<app.aurora.silo.discover.Saga> = app.aurora.silo.discover.Awards.all
    /** The best films and series of each year, newest year first, each as a road in the critics' order. */
    fun bestOfYears(): List<app.aurora.silo.discover.Saga> = app.aurora.silo.discover.YearBest.all
    /** The road with this id, whichever table holds it: a saga, a director, an actor, a prize or a year's best. */
    fun roadOf(id: String): app.aurora.silo.discover.Saga? = when {
        app.aurora.silo.discover.YearBest.isYearBest(id) -> bestOfYears()
        app.aurora.silo.discover.Directors.isDirector(id) -> directors()
        app.aurora.silo.discover.Actors.isActor(id) -> actors()
        app.aurora.silo.discover.Awards.isAward(id) -> awards()
        else -> sagas()
    }.firstOrNull { it.id == id }

    /** A to Z jump positions for a title-sorted query; empty when the server has no letter index. */
    suspend fun letters(q: CatalogQuery): List<Letter> = emptyList()
    /**
     * The commonest values of one facet ("network", "studio", "genre") with how many titles carry each.
     * Empty on a server that cannot say, and in that case [Catalog.facets] still names the values.
     */
    suspend fun facetValues(facet: String, type: String? = null, limit: Int = 100): List<FacetValue> = emptyList()

    /** What plays on the account right now. Silo shows it to the main profile only: empty for any other, and when the call fails. */
    suspend fun activeStreams(): List<ActiveStream> = emptyList()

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
    /** [seasons] picks a series' seasons; null asks for every one the library lacks. */
    suspend fun createRequest(media: RequestMedia, seasons: List<Int>? = null): MediaRequest = throw SiloException(501, "Requests are off on this server.")
    /** Silo's discovery rows for requests: trending, popular, upcoming and the admin's own. */
    suspend fun requestDiscover(): List<DiscoverRow> = emptyList()
    /** Seasons and request state for one title from the request provider. Null when the server can't say. */
    suspend fun requestDetail(mediaType: String, tmdbId: Long): RequestDetail? = null
    /** Be told when someone else's request arrives. Returns the new state. */
    suspend fun followRequest(mediaType: String, tmdbId: Long, on: Boolean): RequestState = throw SiloException(501, "Not available")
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
    /** Writes each place as given, over what stands there. Answers the ids the server did not take. */
    suspend fun putProgress(places: List<ResumePlace>): List<String> = places.map { it.id }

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

    // ---- 0.13: calendar, box sets, people, collections that hold a title, series alerts ----
    /** Episodes airing and films reaching home release, by day in [zone]. [filter]: following, watchlist, everything. At most 31 days. */
    suspend fun calendar(start: String, end: String, filter: String = "following", zone: String = "UTC"): List<CalendarDay> = emptyList()
    suspend fun searchCapabilities(): SearchCapabilities = SearchCapabilities()
    /** Box sets whose name, or two of whose films, match [q]. */
    suspend fun searchBoxSets(q: String, limit: Int = 5): List<BoxSet> = emptyList()
    /** A box set with its films in release order. Silo needs the library it sits in. */
    suspend fun boxSetById(id: String, libraryId: String?): BoxSet? = null
    /** People whose name has a word starting with each word of [q], most credits first. */
    suspend fun searchPeople(q: String, limit: Int = 12): List<Person> = emptyList()
    /** Server and personal collections that hold this title. */
    suspend fun itemCollections(id: String): ItemCollections = ItemCollections()
    /** The profile's own manual collections, each saying whether it holds [itemId]. */
    suspend fun ownCollectionsFor(itemId: String): List<PersonalCollection> = emptyList()
    suspend fun setInCollection(collection: PersonalCollection, itemId: String, on: Boolean) {}
    /** A new, empty collection of the profile's own. Throws when the server makes none for it. */
    suspend fun createCollection(name: String): PersonalCollection = throw SiloException(404, "This server makes no collections here.")
    /** True when this server lets a profile stop new-episode alerts for one series. */
    /** True when Silo can align subtitles to the audio and store a timing fix. */
    suspend fun subtitleSyncOn(): Boolean = false
    /** One subtitle's timing and latest sync job, with the ETag a timing change needs. */
    suspend fun subtitleSync(fileId: String, key: String): SubtitleSyncState = throw SiloException(501, "This server can't fix subtitle timing.")
    /** Asks Silo to align the subtitle to the audio. Returns at once; poll [subtitleSync] for the job. */
    suspend fun startSubtitleSync(fileId: String, key: String): SubtitleSyncState = throw SiloException(501, "This server can't fix subtitle timing.")
    /** Original time t plays at t * scale + offsetMs. (0, 1) restores the original timing. */
    suspend fun setSubtitleTiming(fileId: String, key: String, offsetMs: Int, scale: Double = 1.0, etag: String? = null): SubtitleSyncState =
        throw SiloException(501, "This server can't fix subtitle timing.")
    /** True when Silo knows nothing of this profile's taste yet. */
    suspend fun isColdProfile(): Boolean = false
    /** Well-known titles for a new profile to pick favourites from. */
    suspend fun tasteSeedItems(limit: Int = 30): List<Item> = emptyList()
    /** One page of the picker's titles. [cursor] is the last page's next cursor; null asks for the first. */
    suspend fun tasteSeedPage(cursor: String? = null, limit: Int = 30): ItemPage =
        if (cursor == null) ItemPage(tasteSeedItems(limit)) else ItemPage()
    /** Saves the picks as favourites, which seed recommendations. Returns how many were new. */
    suspend fun seedTaste(ids: List<String>): Int = 0
    /** What the server has learned of this profile's taste. Null on a server that keeps none. */
    suspend fun tasteProfile(): TasteProfile? = null
    suspend fun canMuteSeries(): Boolean = false
    suspend fun muteSeries(seriesId: String, mute: Boolean) {}

    /** Keeps an audio pick for every episode of a series, on every device the profile uses. */
    suspend fun saveAudioPref(seriesId: String, index: Int, track: AudioTrack?) {}
    /** Keeps a subtitle pick, or subtitles off when [track] is null, for a series. */
    suspend fun saveSubtitlePref(seriesId: String, track: SubtitleTrack?) {}

    // ---- 0.17: titles hidden from recommendations, allowed titles for limited profiles ----
    /** True when Silo lists the titles this profile marked Not interested. */
    suspend fun notInterestedOn(): Boolean = false
    /** Titles marked Not interested, newest first. */
    suspend fun notInterestedTitles(cursor: String? = null, limit: Int = 60): ItemPage = ItemPage(emptyList())

    /** True when Silo keeps allowed titles; the household's primary profile manages them. */
    suspend fun allowancesOn(): Boolean = false
    /** Every other profile's standing for a film or series. */
    suspend fun titleAllowances(id: String): List<TitleAllowance> = emptyList()
    suspend fun setTitleAllowed(profileId: String, id: String, allowed: Boolean) {}

    // ---- 0.21: Silo's Settings pages on the TV ----
    /** Clears this Fire TV's own value for [key], so the profile's value applies here too. Missing values are fine. */
    suspend fun clearDeviceSetting(key: String) {}
    /** Every device this profile played on, this one included. */
    suspend fun devices(): List<SiloDevice> = emptyList()
    /** Names a device; null or blank goes back to the name it reported. */
    suspend fun renameDevice(id: String, name: String?): SiloDevice? = null
    /** Drops a device's own setting overrides, so the profile's settings apply there. */
    suspend fun resetDeviceSettings(id: String) {}
    /** Forgets a device and its overrides. It comes back the next time it plays. */
    suspend fun removeDevice(id: String) {}
    /** Whether this account may list and end its sign-ins. */
    suspend fun sessionsCapability(): SiloCapability = SiloCapability()
    /** Where this account is signed in, this Fire TV first. */
    suspend fun loginSessions(): List<LoginSession> = emptyList()
    suspend fun endLoginSession(id: String) {}
    /** Services that can keep watch history in step, such as Trakt. */
    suspend fun watchProviders(): List<WatchProvider> = emptyList()
    suspend fun providerConnection(key: String): ProviderConnection? = null
    /** Starts a device sign-in: show the code and address, then [pollProviderAuth]. */
    suspend fun startProviderAuth(key: String): ProviderDeviceAuth = throw SiloException(501, "This server can't connect that service.")
    suspend fun pollProviderAuth(key: String, authId: String): ProviderAuthState = ProviderAuthState.Expired
    /** Syncs now. Returns seconds to wait when Silo asks the app to slow down, else 0. */
    suspend fun syncProvider(key: String): Int = 0
    suspend fun disconnectProvider(key: String) {}
    /** Email alerts, or null when the server sends none. */
    suspend fun emailPrefs(): EmailPrefs? = null
    suspend fun setEmailMode(mode: String): EmailPrefs? = null
    suspend fun connectInfo(): ConnectInfo? = null
    suspend fun identities(): List<AccountIdentity> = emptyList()
    suspend fun profileExportCapability(): SiloCapability = SiloCapability()
    suspend fun passwordCapability(): SiloCapability = SiloCapability()
    suspend fun historyImportCapability(): SiloCapability = SiloCapability()
    suspend fun historyImports(): List<HistoryImportRun> = emptyList()
    /** Plex, Emby and Jellyfin servers sending plays; only the primary profile can read them. Null when not allowed. */
    suspend fun webhookConnections(): List<WebhookConnection>? = null
    suspend fun playbackConnection(): PlaybackConnectionInfo? = null
    /** Forgets the speed Silo learned from buffering on this link, so Auto aims high again. */
    suspend fun resetLearnedLimit() {}
    /** Every library the profile may browse, hidden ones too. */
    suspend fun allLibraries(): List<UserLibrary> = emptyList()

    // ---- 0.15: notification preferences, problem reports ----
    /** The profile's alert switches, or null when the server keeps none. */
    suspend fun notificationPrefs(): NotificationPrefs? = null
    /** Changes the switches given; a null one keeps its value. */
    suspend fun setNotificationPrefs(enabled: Boolean? = null, nextUp: Boolean? = null): NotificationPrefs? = null

    /** Whether this profile can report a problem with a title, and in which categories. Null hides the feature. */
    suspend fun issueStatus(): IssueStatus? = null
    /** Files a report for the server owner. */
    suspend fun reportIssue(issue: NewIssue): IssueReport = throw SiloException(501, "Reporting isn't available on this server")
    /** This profile's reports, newest first. */
    suspend fun issueReports(): List<IssueReport> = emptyList()
    /** One report with its timeline. */
    suspend fun issueReport(id: String): IssueReport = throw SiloException(404, "Not found")
    /** "resolve", "reopen" or "withdraw". Returns the report as it now stands; null once withdrawn. */
    suspend fun issueAction(id: String, action: String): IssueReport? = throw SiloException(501, "Not available")

    /** True when Silo offers the bandwidth probe that measures the path its media takes. */
    suspend fun speedTestOn(): Boolean = false
    /** Downloads up to [size] random bytes and times them, for no longer than [maxMs]. */
    suspend fun measureSpeed(size: Int, maxMs: Long): SpeedResult = throw SiloException(501, "This server can't test your connection.")
    /** Keeps the reading on Silo, so the server plans quality from it too. */
    suspend fun reportSpeed(result: SpeedResult, transport: String, manual: Boolean) {}
    /** Rows a profile may add to Home, from the server's gallery. */
    suspend fun rowRecipes(): List<RowRecipe> = emptyList()
    /** Adds a row built from [recipe] at [position]; returns its id. */
    suspend fun addHomeRow(recipe: RowRecipe, position: Int): String = throw SiloException(501, "This server can't add rows.")
    /** Deletes a row this profile added. */
    suspend fun removeHomeRow(id: String) {}
    /** True when My List can hold titles the library doesn't have yet. */
    suspend fun watchlistTitlesOn(): Boolean = false
    suspend fun watchlistTitles(): List<WatchlistTitle> = emptyList()
    suspend fun setWatchlistTitle(mediaType: String, tmdbId: Long, on: Boolean) {}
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
internal data class NotificationCapability(
    val allowed: Boolean = false, val state: String = "", @SerialName("in_app") val inApp: InAppCapability = InAppCapability(),
    val series: SeriesAlertCapability = SeriesAlertCapability(),
)

@Serializable
internal data class SeriesAlertCapability(val available: Boolean = false, val mute: Boolean = false)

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
    /** Only with contains_item, and only on the profile's own manual collections: whether it holds that title. */
    val contains: Boolean? = null,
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
    /** listCollections accepts contains_item. */
    @SerialName("contains_item") val containsItem: Boolean = false,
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

/** One airing or home release on Silo's calendar. */
@Serializable
data class CalendarEvent(
    @SerialName("content_id") val contentId: String,
    val type: String = "",
    val title: String = "",
    @SerialName("episode_title") val episodeTitle: String? = null,
    @SerialName("series_id") val seriesId: String? = null,
    @SerialName("season_number") val seasonNumber: Int? = null,
    @SerialName("episode_number") val episodeNumber: Int? = null,
    @SerialName("air_date") val airDate: String = "",
    @SerialName("air_time") val airTime: String? = null,
    @SerialName("air_at") val airAt: String? = null,
    @SerialName("local_air_date") val localAirDate: String = "",
    @SerialName("poster_url") val posterUrl: String? = null,
    val watched: Boolean = false,
    val badges: List<String> = emptyList(),
) {
    /** The page to open: the series for an episode, else the title itself. */
    val target: String get() = seriesId ?: contentId
}

/** One local day with its events in airing order. */
@Serializable
data class CalendarDay(val date: String, val items: List<CalendarEvent> = emptyList())

@Serializable
internal data class CalendarPage(val events: List<CalendarDay> = emptyList())

/** Which optional search and title-page reads this server answers. */
@Serializable
data class SearchCapabilities(
    @SerialName("box_sets") val boxSets: Boolean = false,
    @SerialName("item_collections") val itemCollections: Boolean = false,
    @SerialName("people_media_scope") val peopleMediaScope: Boolean = false,
)

/** The collections a title's page lists under "Also in". With one collection, a few of its other titles. */
@Serializable
data class ItemCollections(
    val items: List<Collection> = emptyList(),
    @SerialName("preview_items") val previewItems: List<Item> = emptyList(),
)

@Serializable
internal data class BoxSetPage(val items: List<BoxSet> = emptyList())

@Serializable
internal data class PeoplePage(val items: List<Person> = emptyList())

@Serializable
internal data class SeedResult(val added: Int = 0)

/** A profile's taste as the server sums it up: strongest genres first, and how many signals of each kind fed it. */
@Serializable
data class TasteProfile(
    @SerialName("top_genres") val topGenres: List<String> = emptyList(),
    @SerialName("favorite_directors") val favoriteDirectors: List<String> = emptyList(),
    @SerialName("signal_counts") val signalCounts: Map<String, Int> = emptyMap(),
    @SerialName("updated_at") val updatedAt: String? = null,
) {
    val isEmpty: Boolean get() = topGenres.isEmpty() && favoriteDirectors.isEmpty()
    val signals: Int get() = signalCounts.values.sum()
}

@Serializable
data class SubtitleTiming(@SerialName("offset_ms") val offsetMs: Int = 0, val scale: Double = 1.0)

/** A sync job: pending, running, then synced, already_synced, no_match or failed. */
@Serializable
data class SubtitleSyncJob(
    val id: String = "",
    val status: String = "",
    val phase: String? = null,
    val progress: Double? = null,
    val confidence: Double? = null,
    val failure: String? = null,
) {
    val active: Boolean get() = status == "pending" || status == "running"
}

@Serializable
data class SubtitleSyncState(
    val key: String,
    @SerialName("media_file_id") val mediaFileId: String = "",
    val language: String? = null,
    val label: String? = null,
    val timing: SubtitleTiming = SubtitleTiming(),
    val sync: SubtitleSyncJob? = null,
    /** From the read's ETag header, for If-Match on a timing change. Not in the body. */
    @kotlinx.serialization.Transient val etag: String? = null,
)

@Serializable
internal data class SubtitleSyncEnvelope(val subtitle: SubtitleSyncState)

// ---------- 0.14: connection speed, Home row gallery, watchlist titles ----------

/** One timed download from Silo's bandwidth probe. */
data class SpeedResult(val kbps: Int, val bytes: Long, val ms: Int, val receipt: String? = null, val lowerBound: Boolean = false)

/** Kilobits a second from [bytes] in [ms], inside the bounds Silo accepts (100 to 1,000,000). */
fun speedResult(bytes: Long, ms: Long, receipt: String? = null, lowerBound: Boolean = false): SpeedResult {
    val t = ms.coerceIn(1, 60_000)
    return SpeedResult((bytes * 8 / t).coerceIn(100, 1_000_000).toInt(), bytes.coerceIn(1, 1_000_000_000), t.toInt(), receipt, lowerBound)
}

/** "84 Mbps" or "950 kbps". */
fun speedText(kbps: Int): String = if (kbps >= 1000) "${(kbps + 500) / 1000} Mbps" else "$kbps kbps"

/** What a reading is enough for. 4K remuxes run 50 to 80 Mbps, 4K streams about 25, HD about 8. */
fun speedVerdict(kbps: Int): String = when {
    kbps >= 60_000 -> "Enough for 4K remuxes as they are."
    kbps >= 25_000 -> "Enough for 4K. The biggest files may be converted."
    kbps >= 10_000 -> "Enough for HD. 4K is converted to fit."
    kbps >= 4_000 -> "Enough for 720p. Bigger files are converted to fit."
    else -> "Slow. Expect lower quality and some buffering."
}

/** What two connections at once brought beside one. A quarter more counts: less is the noise of a home network. */
fun togetherText(oneKbps: Int, twoKbps: Int): String = "Two connections at once: ${speedText(twoKbps)}. " +
    if (twoKbps >= oneKbps * 5L / 4) "One connection is the limit here." else "The line itself is the limit."

/** A row a profile can add to Home, from Silo's recipe gallery. */
data class RowRecipe(val type: String, val category: String, val key: String, val name: String, val description: String, val params: JsonObject? = null)

@Serializable
internal data class RecipePreset(
    val key: String = "",
    @SerialName("display_name") val displayName: String = "",
    @SerialName("description_short") val descriptionShort: String = "",
    @SerialName("default_params") val defaultParams: JsonObject? = null,
)

@Serializable
internal data class RecipeDefinition(
    val type: String,
    val category: String = "",
    val presets: List<RecipePreset> = emptyList(),
    @SerialName("admin_only") val adminOnly: Boolean = false,
)

@Serializable
internal data class RecipeCategory(val category: String = "", val recipes: List<RecipeDefinition> = emptyList())

@Serializable
internal data class RecipeGallery(val categories: List<RecipeCategory> = emptyList())

@Serializable
internal data class RequestCapability(@SerialName("watchlist_titles_supported") val watchlistTitles: Boolean = false)

/** A film or series saved to My List that the library doesn't have yet. */
@Serializable
data class WatchlistTitle(
    @SerialName("media_type") val mediaType: String,
    @SerialName("tmdb_id") val tmdbId: Long,
    val title: String = "",
    val year: Int? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("vote_average") val voteAverage: Double? = null,
    val status: String = "active",
) {
    val posterUrl: String? get() = tmdbImage(posterPath, "w342")
    /** The same title as the request service sees it, so the request panel opens on it. */
    fun asRequest(): RequestMedia = RequestMedia(tmdbId, mediaType, title, year, posterPath = posterPath, voteAverage = voteAverage)
}

@Serializable
internal data class WatchlistTitlePage(val items: List<WatchlistTitle> = emptyList())

@Serializable
data class NotificationPrefs(
    val enabled: Boolean = true,
    @SerialName("notify_next_up") val notifyNextUp: Boolean = true,
)

/** GET /issues/status: the switch clients read before offering "Report a problem". */
@Serializable
data class IssueStatus(
    val state: String = "",
    val allowed: Boolean = false,
    val categories: List<String> = emptyList(),
    @SerialName("shared_with_tracker") val sharedWithTracker: Boolean = false,
    @SerialName("tracker_categories") val trackerCategories: List<String> = emptyList(),
) {
    val on: Boolean get() = state == "available" && allowed && categories.isNotEmpty()
    /** True when a report in [category] also goes to an outside tracker, with the words and the profile name. */
    fun shared(category: String): Boolean = sharedWithTracker && (trackerCategories.isEmpty() || category in trackerCategories)
}

@Serializable
data class IssueTarget(val kind: String, @SerialName("content_id") val contentId: String)

@Serializable
data class NewIssue(
    @SerialName("submission_id") val submissionId: String,
    val target: IssueTarget,
    val category: String,
    val description: String? = null,
    @SerialName("media_file_id") val mediaFileId: String? = null,
    @SerialName("position_ms") val positionMs: Long? = null,
    @SerialName("playback_session_id") val playbackSessionId: String? = null,
)

/** One of this profile's reports, as Silo tells the reporter about it. */
@Serializable
data class IssueReport(
    val id: String = "",
    val status: String = "open",
    val category: String = "",
    /** The title left the library or this profile can't open it: only status and category stay. */
    val receipt: Boolean = false,
    val target: ReportedTarget? = null,
    val description: String = "",
    @SerialName("resolution_note") val resolutionNote: String = "",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    val activity: List<IssueActivity> = emptyList(),
) {
    /** "The Quiet Year", or "Long Field · S2:E3 Thaw" for an episode. */
    val titleText: String get() {
        val t = target
        if (receipt || t == null || t.title.isBlank()) return "A title no longer on the server"
        val ep = listOfNotNull(
            if (t.seasonNumber != null && t.episodeNumber != null) "S${t.seasonNumber}:E${t.episodeNumber}" else t.seasonNumber?.let { "Season $it" },
            t.episodeTitle?.takeIf { it.isNotBlank() },
        ).joinToString(" ")
        return if (ep.isEmpty()) t.title else "${t.title} · $ep"
    }
    val statusText: String get() = when (status) { "resolved" -> "Fixed"; "dismissed" -> "Closed"; else -> "Open" }
    /** The newest word from the server owner, if any. */
    val lastReply: IssueActivity? get() = activity.lastOrNull { it.author == "admin" && it.kind == "comment" && it.body.isNotBlank() }
}

@Serializable
data class ReportedTarget(
    val kind: String = "",
    @SerialName("content_id") val contentId: String = "",
    @SerialName("series_id") val seriesId: String? = null,
    @SerialName("season_number") val seasonNumber: Int? = null,
    @SerialName("episode_number") val episodeNumber: Int? = null,
    val title: String = "",
    @SerialName("episode_title") val episodeTitle: String? = null,
)

@Serializable
data class IssueActivity(
    val id: String = "",
    val kind: String = "comment",
    val author: String = "",
    @SerialName("author_name") val authorName: String? = null,
    val body: String = "",
    @SerialName("status_to") val statusTo: String? = null,
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
internal data class IssueReportPage(val items: List<IssueReport> = emptyList())

/** Categories Silo knows, in its order, with words for a TV and a few one-press descriptions each. */
object IssueCategories {
    val labels = mapOf(
        "video" to "Picture", "audio" to "Sound", "subtitles" to "Subtitles",
        "metadata" to "Title, artwork or description", "version" to "Wrong file or version", "other" to "Something else",
    )
    val presets = mapOf(
        "video" to listOf("Won't play", "Stutters or freezes", "Poor picture quality", "Wrong shape or cropped"),
        "audio" to listOf("Out of sync with the picture", "No sound", "Wrong language", "Too quiet or distorted"),
        "subtitles" to listOf("Out of sync", "Missing", "Wrong language", "Garbled text"),
        "metadata" to listOf("Wrong title or year", "Wrong artwork", "Wrong description", "Episodes in the wrong order"),
        "version" to listOf("Wrong film or episode", "Low quality copy", "Cut short or incomplete"),
        "other" to listOf("Something else is wrong"),
    )
    /** An unknown category reads as other, as the contract asks. */
    fun label(c: String) = labels[c] ?: labels.getValue("other")
    fun presets(c: String) = presets[c] ?: presets.getValue("other")
}

/** One profile's standing for a title above its limits. */
@Serializable
data class TitleAllowance(
    @SerialName("profile_id") val profileId: String,
    val name: String = "",
    @SerialName("max_content_rating") val maxRating: String = "",
    @SerialName("max_advisory_age") val maxAge: Int? = null,
    /** within_limits, allowed, allowed_by_collection, above_limit or no_library_access. */
    val state: String = "",
) {
    /** The press toggles an allowance only for these. */
    val canToggle: Boolean get() = state == "allowed" || state == "above_limit"
    val note: String get() = when (state) {
        "within_limits" -> "Can watch already"
        "allowed" -> "Allowed"
        "allowed_by_collection" -> "Allowed by a collection"
        "above_limit" -> "Above " + (listOfNotNull(maxRating.takeIf { it.isNotBlank() }, maxAge?.let { "age $it" }).joinToString(", ").ifBlank { "their limit" })
        "no_library_access" -> "Can't see this library"
        else -> ""
    }
}

@Serializable
internal data class TitleAllowancePage(val items: List<TitleAllowance> = emptyList())

@Serializable
internal data class SimpleCapability(val state: String = "", val allowed: Boolean? = null) {
    val on: Boolean get() = state == "available" && allowed != false
}
