package app.aurora.silo

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * Wire models for Silo's native API v2. Field names follow the server's JSON.
 * Every field the UI does not strictly need is optional, because Silo is
 * pre-release and adds fields often; unknown fields are ignored on decode.
 */

@Serializable
data class Account(
    val id: String = "",
    val username: String = "",
    val email: String = "",
    val role: String = "user",
    @SerialName("password_change_required") val passwordChangeRequired: Boolean = false,
)

@Serializable
data class TokenPair(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("expires_in") val expiresIn: Long = 0,
    val user: Account? = null,
)

@Serializable
data class ServerIdentity(@SerialName("server_id") val serverId: String)

@Serializable
data class DeviceLoginStart(
    @SerialName("device_code") val deviceCode: String,
    @SerialName("user_code") val userCode: String,
    @SerialName("verification_uri") val verificationUri: String,
    @SerialName("verification_uri_complete") val verificationUriComplete: String,
    @SerialName("expires_in") val expiresIn: Int = 900,
    val interval: Int = 5,
)

@Serializable
data class DeviceLoginPoll(
    val status: String,
    val opened: Boolean = false,
    @SerialName("poll_after") val pollAfter: Int = 5,
    @SerialName("profile_id") val profileId: String = "",
    @SerialName("profile_token") val profileToken: String = "",
    val tokens: TokenPair? = null,
)

@Serializable
data class Profile(
    val id: String,
    val name: String,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("has_pin") val hasPin: Boolean = false,
    @SerialName("is_child") val isChild: Boolean = false,
    @SerialName("is_primary") val isPrimary: Boolean = false,
    @SerialName("auto_skip_intro") val autoSkipIntro: Boolean = false,
    @SerialName("auto_skip_recap") val autoSkipRecap: Boolean = false,
    @SerialName("auto_skip_credits") val autoSkipCredits: Boolean = false,
    @SerialName("auto_play_next_preview") val autoPlayNext: Boolean = true,
    @SerialName("quality_preference") val qualityPreference: String = "",
    @SerialName("subtitle_language") val subtitleLanguage: String = "",
    @SerialName("subtitle_mode") val subtitleMode: String = "",
)

@Serializable
data class PinResult(
    val valid: Boolean,
    @SerialName("profile_token") val profileToken: String? = null,
)

@Serializable
data class PageInfo(
    @SerialName("has_more") val hasMore: Boolean = false,
    @SerialName("next_cursor") val nextCursor: String? = null,
)

@Serializable
data class ItemPage(
    val items: List<Item> = emptyList(),
    val page: PageInfo? = null,
    val total: Int? = null,
    @SerialName("total_exact") val totalExact: Boolean = true,
)

/** The value behind a card's place in a sorted list. */
@Serializable
data class SortMetrics(
    /** Under "date_viewed": the last finished play, for a series that of its episodes. */
    @SerialName("viewed_at") val viewedAt: String? = null,
)

@Serializable
data class UserState(
    val played: Boolean = false,
    @SerialName("is_favorite") val isFavorite: Boolean = false,
    @SerialName("in_watchlist") val inWatchlist: Boolean = false,
    @SerialName("not_interested") val notInterested: Boolean = false,
    @SerialName("unplayed_count") val unplayedCount: Int? = null,
    /** Episodes the profile has watched, on a series it has started and not finished. */
    @SerialName("watched_count") val watchedCount: Int? = null,
)

@Serializable
data class UserData(
    @SerialName("position_seconds") val positionSeconds: Double? = null,
    @SerialName("duration_seconds") val durationSeconds: Double? = null,
    val played: Boolean = false,
    @SerialName("last_file_id") val lastFileId: String? = null,
    /** The cut last watched: "" for the unnamed one, null when nothing is remembered. */
    @SerialName("last_edition_key") val lastEditionKey: String? = null,
    @SerialName("unplayed_count") val unplayedCount: Int? = null,
)

@Serializable
data class OverlaySummary(
    val resolution: String? = null,
    val hdr: String? = null,
    val audio: String? = null,
    @SerialName("audio_channels") val audioChannels: String? = null,
    @SerialName("video_codec") val videoCodec: String? = null,
    val edition: String? = null,
)

/**
 * A span to skip: an intro, a recap, a preview, the credits. Silo writes it two ways. A title's
 * page says "start" and "end". The watch page, read when Play is pressed, says "start_seconds"
 * and "end_seconds". Read under the first names alone, the watch page of any title with a marker
 * could not be read at all, and Play failed before a stream was asked for.
 */
@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
@Serializable
data class TimeRange(
    @kotlinx.serialization.json.JsonNames("start_seconds") val start: Double,
    @kotlinx.serialization.json.JsonNames("end_seconds") val end: Double,
)

@Serializable
data class CastMember(
    val name: String,
    val character: String = "",
    @SerialName("photo_url") val photoUrl: String? = null,
    @SerialName("person_id") val personId: String? = null,
)

@Serializable
data class CrewMember(
    val name: String,
    val job: String = "",
    @SerialName("photo_url") val photoUrl: String? = null,
    @SerialName("person_id") val personId: String? = null,
)

/**
 * One outside score as a title page shows it. Silo formats [display] on the
 * source's own scale ("8.4", "93%"); [score] is always 0 to 100.
 * Sources: see [ScoreSource]. A plugin on the server may name others.
 */
@Serializable
data class ExternalRating(
    val source: String,
    val name: String = "",
    val score: Double = 0.0,
    val display: String = "",
    /** How many people gave the score, where the source says: MDBList does, Silo does not. */
    val votes: Long? = null,
)

@Serializable
data class Availability(val have: Int = 0, val total: Int = 0)

/** The values a catalog filter can take, for building genre and filter menus. */
@Serializable
data class Facets(
    val genres: List<String> = emptyList(),
    val countries: List<String> = emptyList(),
    @SerialName("original_languages") val originalLanguages: List<String> = emptyList(),
    @SerialName("content_ratings") val contentRatings: List<String> = emptyList(),
    val studios: List<String> = emptyList(),
    val networks: List<String> = emptyList(),
)

/** One value of a facet and the number of titles that carry it. */
@Serializable
data class FacetValue(val value: String, val count: Int = 0)

@Serializable
data class FacetMatches(val values: List<FacetValue> = emptyList())

@Serializable
data class Person(
    val id: String,
    val name: String,
    val bio: String? = null,
    @SerialName("birth_date") val birthDate: String? = null,
    @SerialName("death_date") val deathDate: String? = null,
    val birthplace: String? = null,
    @SerialName("photo_url") val photoUrl: String? = null,
)

/** A film franchise in release order, as Silo groups it. */
@Serializable
data class BoxSet(
    val id: String,
    val title: String = "",
    val overview: String? = null,
    @SerialName("backdrop_url") val backdropUrl: String? = null,
    @SerialName("first_year") val firstYear: Int? = null,
    @SerialName("last_year") val lastYear: Int? = null,
    val items: List<Item> = emptyList(),
    @SerialName("library_id") val libraryId: String? = null,
    @SerialName("movie_count") val movieCount: Int = 0,
    @SerialName("played_count") val playedCount: Int = 0,
    @SerialName("poster_url") val posterUrl: String? = null,
)

@Serializable
data class BoxSetEnvelope(@SerialName("box_set") val boxSet: BoxSet? = null)

/** One condition of a catalog query: {"field":"genre","op":"is","value":"Drama"}. */
@Serializable
data class QueryRule(val field: String, val op: String, val value: kotlinx.serialization.json.JsonElement)

@Serializable
data class QueryGroup(val match: String = "all", val rules: List<QueryRule>)

@Serializable
data class ItemVideo(
    val kind: String = "",
    val name: String? = null,
    val site: String = "",
    @SerialName("site_key") val siteKey: String = "",
    @SerialName("is_official") val official: Boolean = false,
    val language: String? = null,
) {
    val isYouTube get() = site.equals("YouTube", ignoreCase = true) && siteKey.isNotBlank()
}

/** The trailer to offer first: a local trailer file, else an official YouTube trailer, else any YouTube trailer or teaser. */
fun Item.bestTrailer(): Any? =
    extras.firstOrNull { it.kind.equals("trailer", true) }
        ?: videos.filter { it.isYouTube }.let { v ->
            v.firstOrNull { it.kind.equals("Trailer", true) && it.official } ?: v.firstOrNull { it.kind.equals("Trailer", true) } ?: v.firstOrNull { it.kind.equals("Teaser", true) }
        }

@Serializable
data class Extra(
    @SerialName("content_id") val contentId: String,
    val kind: String = "",
    val title: String? = null,
    @SerialName("still_url") val stillUrl: String? = null,
    @SerialName("duration_seconds") val durationSeconds: Int? = null,
)

@Serializable
data class AudioTrack(
    val codec: String? = null,
    val language: String? = null,
    val title: String? = null,
    val channels: Int? = null,
    val layout: String? = null,
    val default: Boolean = false,
)

@Serializable
data class Version(
    @SerialName("file_id") val fileId: String,
    val resolution: String? = null,
    val hdr: Boolean = false,
    @SerialName("codec_video") val codecVideo: String? = null,
    @SerialName("codec_audio") val codecAudio: String? = null,
    val container: String? = null,
    @SerialName("duration_seconds") val durationSeconds: Double? = null,
    @SerialName("audio_tracks") val audioTracks: List<AudioTrack> = emptyList(),
    @SerialName("effective_audio_track_index") val effectiveAudioTrackIndex: Int? = null,
    @SerialName("trickplay_available") val trickplayAvailable: Boolean = false,
    val intro: TimeRange? = null,
    val credits: TimeRange? = null,
    val recap: TimeRange? = null,
    val preview: TimeRange? = null,
    val chapters: List<Chapter> = emptyList(),
    /** Names the cut: "extended", "directors" and so on. [editionRaw] is the name to show. */
    @SerialName("edition_key") val editionKey: String? = null,
    @SerialName("edition_raw") val editionRaw: String? = null,
    /** A film kept as several files in a row: 1 for the first, 2 for the next. 0 or 1 for a film in one file. */
    @SerialName("presentation_part_index") val part: Int = 0,
    @SerialName("presentation_kind") val presentationKind: String? = null,
    @SerialName("presentation_group_key") val presentationGroup: String? = null,
    val bitrate: Long? = null,
    @SerialName("file_size") val fileSize: Long? = null,
    /** Every intro, recap, credits and preview range in source order. A kind can repeat. */
    @SerialName("marker_segments") val markerSegments: List<MarkerSegment> = emptyList(),
)

/** One play in the profile's history. For a series card, [mediaItemId] names the episode. */
@Serializable
data class HistoryWatch(
    @SerialName("media_item_id") val mediaItemId: String,
    @SerialName("watched_at") val watchedAt: String,
    @SerialName("duration_seconds") val durationSeconds: Double = 0.0,
    val completed: Boolean = false,
    /** How Silo came by it: playback, manual (marked as watched by hand), import or legacy. */
    val source: String? = null,
)

/** One marked range in a file: a cold-open recap, one of two intros, the end credits. */
@Serializable
data class MarkerSegment(
    val kind: String,
    @SerialName("start_seconds") val start: Double,
    @SerialName("end_seconds") val end: Double,
)

@Serializable
data class UpcomingEvent(
    @SerialName("air_date") val airDate: String,
    @SerialName("season_number") val seasonNumber: Int? = null,
    @SerialName("episode_number") val episodeNumber: Int? = null,
    @SerialName("episode_title") val episodeTitle: String? = null,
    /** What the airing is: series_premiere, season_premiere, finale. */
    val badges: List<String> = emptyList(),
)

/**
 * One title as every catalog read returns it: a home card, a browse result,
 * an item detail, an episode row and a watch state share these fields.
 */
@Serializable
data class Item(
    @SerialName("content_id") val id: String,
    val type: String = "movie",
    val title: String = "",
    val year: Int? = null,
    val overview: String? = null,
    val tagline: String? = null,
    val genres: List<String> = emptyList(),
    @SerialName("content_rating") val contentRating: String? = null,
    @SerialName("rating_tmdb") val ratingTmdb: Double? = null,
    @SerialName("rating_imdb") val ratingImdb: Double? = null,
    @SerialName("rating_rt_critic") val ratingRtCritic: Int? = null,
    @SerialName("rating_rt_audience") val ratingRtAudience: Int? = null,
    val ratings: List<ExternalRating> = emptyList(),
    val keywords: List<String> = emptyList(),
    val badges: List<String> = emptyList(),
    val countries: List<String> = emptyList(),
    @SerialName("original_language") val originalLanguage: String? = null,
    @SerialName("original_title") val originalTitle: String? = null,
    @SerialName("show_status") val showStatus: String? = null,
    @SerialName("advisory_age") val advisoryAge: Int? = null,
    /** Who advised the age: commonsense or mdblist. Present only with [advisoryAge]. */
    @SerialName("advisory_source") val advisorySource: String? = null,
    val availability: Availability? = null,
    @SerialName("last_air_date") val lastAirDate: String? = null,
    @SerialName("air_date") val airDate: String? = null,
    /** "air_date" for daily shows and sport: episodes go by date, not number. */
    @SerialName("episode_labels") val episodeLabels: String? = null,
    @SerialName("progress_updated_at") val progressUpdatedAt: String? = null,
    @SerialName("backdrop_urls") val backdropUrls: List<String> = emptyList(),
    val runtime: Int? = null,
    @SerialName("duration_seconds") val durationSeconds: Double? = null,
    @SerialName("position_seconds") val positionSeconds: Double? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("poster_url") val posterUrl: String? = null,
    @SerialName("poster_thumbhash") val posterThumbhash: String? = null,
    @SerialName("backdrop_url") val backdropUrl: String? = null,
    @SerialName("backdrop_thumbhash") val backdropThumbhash: String? = null,
    @SerialName("logo_url") val logoUrl: String? = null,
    @SerialName("still_url") val stillUrl: String? = null,
    @SerialName("series_id") val seriesId: String? = null,
    @SerialName("series_title") val seriesTitle: String? = null,
    @SerialName("series_backdrop_url") val seriesBackdropUrl: String? = null,
    @SerialName("series_poster_url") val seriesPosterUrl: String? = null,
    @SerialName("season_number") val seasonNumber: Int? = null,
    @SerialName("episode_number") val episodeNumber: Int? = null,
    @SerialName("episode_number_end") val episodeNumberEnd: Int? = null,
    @SerialName("season_count") val seasonCount: Int? = null,
    @SerialName("episode_count") val episodeCount: Int? = null,
    @SerialName("play_content_id") val playContentId: String? = null,
    @SerialName("play_season_number") val playSeasonNumber: Int? = null,
    @SerialName("overlay_summary") val overlay: OverlaySummary? = null,
    @SerialName("user_state") val userState: UserState? = null,
    @SerialName("user_data") val userData: UserData? = null,
    @SerialName("user_rating") val userRating: Int? = null,
    val cast: List<CastMember> = emptyList(),
    val crew: List<CrewMember> = emptyList(),
    val studios: List<String> = emptyList(),
    val networks: List<String> = emptyList(),
    val extras: List<Extra> = emptyList(),
    /** Trailers and clips on YouTube and similar sites, trailers and official ones first. */
    val videos: List<ItemVideo> = emptyList(),
    val versions: List<Version> = emptyList(),
    val themes: ThemeSongSet? = null,
    val intro: TimeRange? = null,
    val credits: TimeRange? = null,
    val recap: TimeRange? = null,
    val preview: TimeRange? = null,
    @SerialName("upcoming_event") val upcomingEvent: UpcomingEvent? = null,
    @SerialName("added_at") val addedAt: String? = null,
    /** On a history card: the play it records. */
    val watch: HistoryWatch? = null,
    /** On a Watch Tonight pick: continue_watching, next_up or recommendation. */
    @SerialName("watch_tonight_source") val watchTonightSource: String? = null,
    /** Episode stills drawn in place of a series image: hide them on unwatched episodes. */
    @SerialName("still_is_episode_still") val stillIsEpisodeStill: Boolean? = null,
    /** The title's TMDB id, on a detail answer: the key Silo's request service uses. */
    @SerialName("tmdb_id") val tmdbId: String? = null,
    @SerialName("imdb_id") val imdbId: String? = null,
    /** What a sorted list was sorted on. Silo fills in the one that belongs to the sort asked for. */
    @SerialName("sort_metrics") val sortMetrics: SortMetrics? = null,
) {
    val isSeries get() = type == "series"
    val isEpisode get() = type == "episode"

    /** Seconds watched, from whichever field this read filled in. */
    val resumeSeconds: Double get() = positionSeconds ?: userData?.positionSeconds ?: 0.0

    /** Full runtime in seconds, from whichever field this read filled in. */
    val totalSeconds: Double
        get() = durationSeconds ?: userData?.durationSeconds ?: versions.firstOrNull()?.durationSeconds
            ?: (runtime?.times(60.0) ?: 0.0)

    /** 0 to 1, or null when nothing is in progress. */
    val progress: Float?
        get() {
            val d = totalSeconds
            val p = resumeSeconds
            return if (d > 0 && p > 0) (p / d).coerceIn(0.0, 1.0).toFloat() else null
        }

    val played: Boolean get() = userState?.played ?: userData?.played ?: false

    /** The id Play acts on: a series plays its next-up episode. */
    val playTarget: String get() = playContentId ?: id

    /** The page More info opens: an episode opens its series. */
    val detailTarget: String get() = if (isEpisode && seriesId != null) seriesId else id

    /**
     * Keywords lower-cased and joined by line breaks, built once per card. Whole-word
     * matching runs over this one string instead of a pattern per keyword, which keeps
     * list building fast on a Fire TV Stick with a library of thousands of titles.
     * Delegated, so it is never serialised and plays no part in equality.
     */
    val keywordText: String by lazy(LazyThreadSafetyMode.PUBLICATION) { keywords.joinToString("\n") { it.lowercase() } }

    /** 0 to 1 from IMDb, Tomatometer and Popcornmeter, 0.5 when none are known. Computed once per card. */
    val quality: Double by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val parts = buildList {
            ratingImdb?.let { r -> add(((r - 5.0) / 4.0).coerceIn(0.0, 1.0)) }
            ratingRtCritic?.let { r -> add(r / 100.0) }
            ratingRtAudience?.let { r -> add(r / 100.0) }
        }
        if (parts.isEmpty()) 0.5 else parts.average()
    }

    /** Every outside score this read carries, detail list first, card fields as fallback. */
    val allRatings: List<ExternalRating>
        get() {
            if (ratings.isNotEmpty()) return ratings
            val out = mutableListOf<ExternalRating>()
            ratingImdb?.let { out += ExternalRating("imdb", "IMDb", it * 10, fmt1(it)) }
            ratingRtCritic?.let { out += ExternalRating("rt_critic", "RT", it.toDouble(), "$it%") }
            ratingRtAudience?.let { out += ExternalRating("rt_audience", "RT Audience", it.toDouble(), "$it%") }
            if (out.isEmpty()) ratingTmdb?.let { out += ExternalRating("tmdb", "TMDB", it * 10, fmt1(it)) }
            return out
        }

    fun rating(source: String): ExternalRating? = allRatings.firstOrNull { it.source == source }

    val episodeLabel: String?
        get() = airDateLabel ?: if (seasonNumber != null && episodeNumber != null) "S$seasonNumber:E$episodeNumber" else null

    /** "8 Dec 2026" for a series Silo labels by air date. Any other value keeps the numbers. */
    val airDateLabel: String?
        get() = if (episodeLabels != "air_date") null else airDate?.let { d ->
            runCatching { kotlinx.datetime.LocalDate.parse(d.take(10)).let { "${it.day} ${MONTHS[it.month.ordinal]} ${it.year}" } }.getOrNull()
        }
}

@Serializable
data class Collection(
    val id: String,
    val title: String,
    @SerialName("poster_url") val posterUrl: String? = null,
    @SerialName("backdrop_url") val backdropUrl: String? = null,
    @SerialName("item_count") val itemCount: Int = 0,
    val source: String = "library",
    @SerialName("library_id") val libraryId: String? = null,
)

@Serializable
data class HomeSection(
    val id: String,
    val title: String,
    @SerialName("section_type") val sectionType: String = "",
    val featured: Boolean = false,
    val items: List<Item> = emptyList(),
    val collections: List<Collection> = emptyList(),
    @SerialName("has_more") val hasMore: Boolean = false,
    @SerialName("total_count") val totalCount: Int = 0,
    @SerialName("library_id") val libraryId: String? = null,
) {
    /** Rows that resume playback show progress and play on select. */
    val isResumeRow: Boolean
        get() = Regex("continue|resume|in_progress").containsMatchIn(sectionType) ||
            title.contains("continue", ignoreCase = true)
    val isNextUpRow: Boolean get() = sectionType.contains("next_up")
}

@Serializable
data class HomeSections(val sections: List<HomeSection> = emptyList())

@Serializable
data class Library(
    val id: String,
    val name: String,
    val type: String = "",
    @SerialName("sort_order") val sortOrder: Int = 0,
)

@Serializable
data class LibraryList(val items: List<Library> = emptyList())

@Serializable
data class ProfileList(val items: List<Profile> = emptyList())

@Serializable
data class Season(
    @SerialName("season_number") val number: Int,
    val title: String = "",
    @SerialName("episode_count") val episodeCount: Int = 0,
    @SerialName("is_specials") val isSpecials: Boolean = false,
    @SerialName("poster_url") val posterUrl: String? = null,
    /** The season's own id. Marking it watched marks every episode in it. */
    @SerialName("content_id") val contentId: String? = null,
)

@Serializable
data class SeasonList(val items: List<Season> = emptyList())

@Serializable
data class TrickplaySheet(val index: Int, val url: String)

@Serializable
data class Trickplay(
    @SerialName("interval_ms") val intervalMs: Long,
    @SerialName("thumbnail_width") val width: Int,
    @SerialName("thumbnail_height") val height: Int,
    @SerialName("tile_columns") val columns: Int,
    @SerialName("tile_rows") val rows: Int,
    @SerialName("thumbnail_count") val count: Int,
    val sheets: List<TrickplaySheet>,
    @SerialName("expires_at") val expiresAt: String = "",
) {
    /** Sheet, column and row of the thumbnail covering [positionMs]. */
    fun locate(positionMs: Long): Triple<TrickplaySheet, Int, Int>? {
        if (count == 0 || intervalMs <= 0) return null
        val i = (positionMs / intervalMs).toInt().coerceIn(0, count - 1)
        val perSheet = columns * rows
        val sheet = sheets.firstOrNull { it.index == i / perSheet } ?: return null
        return Triple(sheet, i % columns, (i % perSheet) / columns)
    }
}

@Serializable
data class Problem(
    val type: String? = null,
    val title: String? = null,
    val detail: String? = null,
    val status: Int? = null,
)

private fun fmt1(v: Double): String = (kotlin.math.floor(v * 10 + 0.5).toLong() / 10.0).toString()

/**
 * The one score a card shows, as the source writes it: "8.3" or "93%". [mode] is "imdb", "rt"
 * (Tomatometer) or "best": IMDb first, then the Tomatometer, then TMDB. Null for "off", for an
 * episode, and for a title the server holds no such score for.
 */
fun Item.cardScore(mode: String): String? {
    if (isEpisode) return null
    val imdb = ratingImdb?.takeIf { it > 0 }?.let(::fmt1)
    val rt = ratingRtCritic?.let { "$it%" }
    return when (mode) {
        "imdb" -> imdb
        "rt" -> rt
        "best" -> imdb ?: rt ?: ratingTmdb?.takeIf { it > 0 }?.let(::fmt1)
        else -> null
    }
}
