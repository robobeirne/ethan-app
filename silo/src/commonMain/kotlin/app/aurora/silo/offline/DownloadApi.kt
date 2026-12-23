package app.aurora.silo.offline

import app.aurora.silo.AudioTrack
import app.aurora.silo.Chapter
import app.aurora.silo.ClientCapabilities
import app.aurora.silo.MarkerSegment
import app.aurora.silo.PageInfo
import app.aurora.silo.SiloException
import app.aurora.silo.SiloRequest
import app.aurora.silo.SiloResponse
import app.aurora.silo.TimeRange
import app.aurora.silo.VideoDecode
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * Silo's managed downloads, as docs/downloads-api.md describes them. An entry on the server
 * belongs to one account, one profile and one device; the device keeps the bytes.
 */

/** What the server lets this account download. */
@Serializable
data class DownloadCapability(
    val state: String = "unsupported",
    val allowed: Boolean = false,
    val enabled: Boolean = false,
    @SerialName("quality_presets") val presets: List<String> = emptyList(),
    @SerialName("quality_options") val options: List<QualityOption> = emptyList(),
    @SerialName("transcode_enabled") val transcodeEnabled: Boolean = false,
    @SerialName("transcode_user_allowed") val transcodeAllowed: Boolean = false,
    @SerialName("season_download") val season: Boolean = false,
    @SerialName("bulk_quality") val bulkQuality: Boolean = false,
    @SerialName("prepare_again") val prepareAgain: Boolean = false,
    @SerialName("revoked_removes_local") val revokedRemovesLocal: Boolean = false,
) {
    /** True when a download button has a use. An empty list of qualities means every download would be refused. */
    val usable: Boolean get() = enabled && allowed && presets.isNotEmpty()
    /** True when the server makes smaller copies for this account. */
    val converts: Boolean get() = transcodeEnabled && transcodeAllowed && presets.any { it != ORIGINAL }

    companion object { const val ORIGINAL = "original" }
}

@Serializable
data class QualityOption(
    val preset: String,
    @SerialName("bitrate_kbps") val kbps: Int? = null,
    @SerialName("max_height") val maxHeight: Int? = null,
)

/** What this device plays, in the shape the download routes take. */
@Serializable
data class DownloadCaps(
    @SerialName("codecs_video") val codecsVideo: List<String>,
    @SerialName("codecs_audio") val codecsAudio: List<String>,
    val containers: List<String>,
    @SerialName("max_resolution") val maxResolution: String,
    val hdr: Boolean,
    @SerialName("video_evidence") val videoEvidence: String,
    @SerialName("video_decode") val videoDecode: List<VideoDecode>,
) {
    companion object {
        fun of(c: ClientCapabilities) = DownloadCaps(c.codecsVideo, c.codecsAudio, c.containers, c.maxResolution, c.hdr, c.videoEvidence, c.videoDecode)
    }
}

@Serializable
data class DownloadRequest(
    @SerialName("content_id") val contentId: String,
    @SerialName("episode_id") val episodeId: String? = null,
    @SerialName("media_file_id") val fileId: String? = null,
    val quality: String,
    val series: Boolean? = null,
    @SerialName("season_number") val season: Int? = null,
    val caps: DownloadCaps? = null,
    @SerialName("batch_id") val batchId: String? = null,
    /** 0 says the server holds no entry for this title yet. Asked of single titles only. */
    @SerialName("expected_revision") val expectedRevision: Long? = null,
    @SerialName("expected_download_id") val expectedDownloadId: String? = null,
)

@Serializable
data class Preparation(
    val state: String = "",
    @SerialName("queue_position") val queuePosition: Int? = null,
    val progress: Double? = null,
    @SerialName("remaining_seconds") val remainingSeconds: Long? = null,
)

@Serializable
data class DownloadEntry(
    val id: String,
    @SerialName("content_id") val contentId: String = "",
    @SerialName("episode_id") val episodeId: String? = null,
    @SerialName("media_file_id") val fileId: String? = null,
    @SerialName("batch_id") val batchId: String? = null,
    val quality: String = "",
    @SerialName("effective_quality") val effectiveQuality: String = "",
    @SerialName("delivery_format") val deliveryFormat: String = "",
    @SerialName("file_size") val fileSize: Long = 0,
    /** preparing, ready, downloading, completed, failed, cancelled or revoked. */
    val status: String = "",
    val revision: Long = 0,
    val preparation: Preparation? = null,
) {
    /** The id playback uses: the episode, or the film. */
    val itemId: String get() = episodeId?.takeIf { it.isNotBlank() } ?: contentId
}

@Serializable
data class SkippedEpisode(@SerialName("episode_id") val episodeId: String = "", val reason: String = "")

@Serializable
data class DownloadPage(
    val items: List<DownloadEntry> = emptyList(),
    val skipped: List<SkippedEpisode> = emptyList(),
    val page: PageInfo? = null,
)

@Serializable
data class StatusEvent(val status: String, @SerialName("updated_at") val updatedAt: String, val revision: Long)

@Serializable
data class OfflineSubtitle(
    val language: String = "",
    val title: String? = null,
    /** srt, vtt, ass, sup and so on. */
    val format: String = "",
    val forced: Boolean = false,
    @SerialName("hearing_impaired") val hearingImpaired: Boolean = false,
    @SerialName("fetch_url") val fetchUrl: String = "",
)

@Serializable
data class Integrity(@SerialName("expected_bytes") val expectedBytes: Long = 0)

@Serializable
data class OfflineArtwork(
    val poster: String? = null,
    val backdrop: String? = null,
    val logo: String? = null,
    @SerialName("series_poster") val seriesPoster: String? = null,
) {
    /** The pictures the server has, by the name each is kept under. */
    val all: Map<String, String> get() = listOfNotNull(
        poster?.let { "poster" to it }, backdrop?.let { "backdrop" to it }, logo?.let { "logo" to it }, seriesPoster?.let { "series_poster" to it },
    ).toMap()
}

/** Everything the app needs to list and play a title with no server in reach. Kept beside the file. */
@Serializable
data class OfflineManifest(
    @SerialName("download_id") val downloadId: String = "",
    @SerialName("content_id") val contentId: String = "",
    @SerialName("episode_id") val episodeId: String? = null,
    @SerialName("media_file_id") val fileId: String = "",
    @SerialName("delivery_format") val deliveryFormat: String = "",
    val revision: Long = 0,
    val type: String = "",
    val title: String = "",
    val overview: String? = null,
    val year: Int? = null,
    val runtime: Int? = null,
    val genres: List<String> = emptyList(),
    @SerialName("content_rating") val contentRating: String? = null,
    @SerialName("series_id") val seriesId: String? = null,
    @SerialName("series_title") val seriesTitle: String? = null,
    @SerialName("season_number") val seasonNumber: Int? = null,
    @SerialName("episode_number") val episodeNumber: Int? = null,
    @SerialName("duration_seconds") val durationSeconds: Double? = null,
    val container: String = "",
    @SerialName("codec_video") val codecVideo: String = "",
    @SerialName("codec_audio") val codecAudio: String = "",
    val resolution: String = "",
    val hdr: Boolean = false,
    @SerialName("file_size") val fileSize: Long = 0,
    @SerialName("artwork_urls") val artwork: OfflineArtwork = OfflineArtwork(),
    @SerialName("audio_tracks") val audioTracks: List<AudioTrack> = emptyList(),
    val chapters: List<Chapter> = emptyList(),
    val intro: TimeRange? = null,
    val credits: TimeRange? = null,
    val recap: TimeRange? = null,
    val preview: TimeRange? = null,
    @SerialName("marker_segments") val markerSegments: List<MarkerSegment> = emptyList(),
    val subtitles: List<OfflineSubtitle> = emptyList(),
    val integrity: Integrity = Integrity(),
)

/** One place reached in a title while the server was out of reach, or just now. */
@Serializable
data class ProgressEvent(
    @SerialName("media_item_id") val itemId: String,
    @SerialName("position_ms") val positionMs: Long,
    @SerialName("duration_ms") val durationMs: Long,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("client_ref") val ref: String,
)

@Serializable
data class ProgressResult(val index: Int = 0, val status: String = "")

/**
 * The profile a call acts for. A download goes on after somebody else picks up the phone, so its
 * calls name the profile it belongs to and not the one in use. [token] is the proof of a PIN.
 */
@Serializable
data class Acting(val profileId: String, val token: String? = null)

/** Silo's download routes. The client answers them; tests answer them with their own. */
interface DownloadApi {
    suspend fun downloadCapability(): DownloadCapability
    /** Not repeated by itself: after an answer that never came, read [downloads] to see what the server made of it. */
    suspend fun createDownload(acting: Acting, request: DownloadRequest, cursor: String? = null): DownloadPage
    /** Every entry the server keeps for this profile on this device. */
    suspend fun downloads(acting: Acting): List<DownloadEntry>
    suspend fun downloadManifest(acting: Acting, id: String): OfflineManifest
    /** Fine when the entry is already gone. */
    suspend fun removeDownload(acting: Acting, id: String)
    /** Asks for a prepared file again after the server cleaned it up. */
    suspend fun prepareDownload(acting: Acting, id: String): DownloadEntry
    suspend fun reportDownload(acting: Acting, id: String, event: StatusEvent)
    /** The video from byte [from] on. [tag] is the file's mark from before: a changed file then answers whole, from its start. */
    suspend fun openDownload(acting: Acting, id: String, from: Long, tag: String?): SiloResponse
    /**
     * The same question for a system that asks by itself, with the app closed: the bytes from [from]
     * up to [until], or to the end. It carries the sign-in of this moment, which nobody renews on the way.
     */
    fun downloadRequest(acting: Acting, id: String, from: Long, until: Long?, tag: String?): SiloRequest
    /** What an answer of [code] with [body] to a [downloadRequest] means. */
    fun refusal(code: Int, body: String): SiloException
    /** A picture or a subtitle the manifest names. */
    suspend fun openAsset(acting: Acting, path: String): SiloResponse
    suspend fun syncProgress(acting: Acting, events: List<ProgressEvent>): List<ProgressResult>
}
