package app.aurora.silo

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * Silo playback protocol v3, as POST /api/v2/playback/start speaks it.
 * The client states what the device decodes; the server picks the file,
 * the delivery (direct, remux, transcode) and the recipe.
 */

const val PROTOCOL_V3 = 3

@Serializable
data class PlaybackCapabilities(
    val state: String = "unsupported",
    val allowed: Boolean = false,
    @SerialName("installation_id") val installationId: String? = null,
    @SerialName("protocol_versions") val protocolVersions: List<Int> = emptyList(),
    val features: List<String> = emptyList(),
)

@Serializable
data class HdrDetails(
    val hdr10: Boolean = false,
    @SerialName("hdr10_plus") val hdr10Plus: Boolean = false,
    val hlg: Boolean = false,
    @SerialName("dolby_vision_profiles") val dolbyVisionProfiles: List<Int> = emptyList(),
)

@Serializable
data class AudioPassthrough(
    @SerialName("passthrough_codecs") val passthroughCodecs: List<String> = emptyList(),
    @SerialName("spatializer_enabled") val spatializerEnabled: Boolean = false,
    @SerialName("max_channels") val maxChannels: Int = 2,
    /** Per codec, the channel counts and layouts the HDMI sink takes as a bitstream. Needed for validated passthrough. */
    val entries: List<PassthroughEntry> = emptyList(),
)

@Serializable
data class PassthroughEntry(
    val codec: String,
    @SerialName("channel_counts") val channelCounts: List<Int> = emptyList(),
    val layouts: List<String> = emptyList(),
)

@Serializable
data class VideoDecode(
    val codec: String,
    @SerialName("decoder_name") val decoderName: String? = null,
    val profiles: List<String> = emptyList(),
    val levels: List<Int> = emptyList(),
    @SerialName("bit_depths") val bitDepths: List<Int> = emptyList(),
    @SerialName("max_width") val maxWidth: Int? = null,
    @SerialName("max_height") val maxHeight: Int? = null,
    @SerialName("max_frame_rate") val maxFrameRate: Int? = null,
    val hardware: Boolean = true,
)

@Serializable
data class ClientCapabilities(
    @SerialName("video_evidence") val videoEvidence: String,
    @SerialName("audio_evidence") val audioEvidence: String,
    @SerialName("codecs_video") val codecsVideo: List<String>,
    @SerialName("codecs_video_hardware") val codecsVideoHardware: List<String>,
    @SerialName("codecs_audio") val codecsAudio: List<String>,
    val containers: List<String>,
    @SerialName("max_resolution") val maxResolution: String,
    val hdr: Boolean,
    @SerialName("hdr_details") val hdrDetails: HdrDetails,
    @SerialName("audio_passthrough") val audioPassthrough: AudioPassthrough? = null,
    @SerialName("video_decode") val videoDecode: List<VideoDecode> = emptyList(),
)

@Serializable
data class SubtitleCapabilities(
    @SerialName("embedded_text") val embeddedText: Boolean = true,
    @SerialName("sidecar_text") val sidecarText: Boolean = true,
    @SerialName("ass_styling") val assStyling: Boolean = false,
    @SerialName("embedded_bitmap") val embeddedBitmap: Boolean = true,
    @SerialName("sidecar_bitmap") val sidecarBitmap: Boolean = false,
    @SerialName("font_attachments") val fontAttachments: Boolean = false,
)

@Serializable
data class DeliveryCapability(
    val enabled: Boolean = true,
    @SerialName("supported_on_device") val supportedOnDevice: Boolean = true,
    val containers: List<String>,
    @SerialName("video_codecs") val videoCodecs: List<String>,
    @SerialName("audio_decode_codecs") val audioDecodeCodecs: List<String>,
    @SerialName("audio_passthrough_codecs") val audioPassthroughCodecs: List<String>,
    @SerialName("max_channels") val maxChannels: Int? = null,
    @SerialName("hdr_details") val hdrDetails: HdrDetails,
    val subtitles: SubtitleCapabilities,
    val features: List<String> = emptyList(),
    @SerialName("auth_header_refresh") val authHeaderRefresh: Boolean = false,
    @SerialName("validated_claims") val validatedClaims: List<String> = emptyList(),
    val transformations: List<String> = emptyList(),
)

@Serializable
data class DeviceContext(
    val platform: String,
    @SerialName("os_version") val osVersion: String? = null,
    val manufacturer: String? = null,
    val model: String? = null,
)

@Serializable
data class OutputContext(
    @SerialName("hdr_details") val hdrDetails: HdrDetails,
    @SerialName("audio_passthrough") val audioPassthrough: AudioPassthrough? = null,
    @SerialName("current_sink") val currentSink: String? = null,
)

@Serializable
data class PlaybackContext(
    @SerialName("protocol_version") val protocolVersion: Int = PROTOCOL_V3,
    @SerialName("form_factor") val formFactor: String = "tv",
    @SerialName("app_version") val appVersion: String,
    @SerialName("app_build") val appBuild: String? = null,
    val device: DeviceContext,
    val output: OutputContext,
    val deliveries: Map<String, DeliveryCapability>,
)

/** What this device can play, measured once per session from the hardware. */
data class DeviceProfile(
    val capabilities: ClientCapabilities,
    val context: PlaybackContext,
    /** The kinds of sound only the app's own decoder plays here. See [app.aurora.silo.lounge.OwnSound]. */
    val ownSound: List<String> = emptyList(),
    /** How many channels of plain PCM the output takes: two on a television, more on a receiver. */
    val pcmChannels: Int = 2,
) {
    /** True for sound this device decodes or hands on to the receiver untouched. */
    fun playsSound(codec: String): Boolean =
        codec in capabilities.codecsAudio || passesSound(codec) ||
            context.deliveries.values.any { codec in it.audioDecodeCodecs || codec in it.audioPassthroughCodecs }

    /** True for sound a receiver takes as it is in the file. */
    fun passesSound(codec: String): Boolean = capabilities.audioPassthrough?.passthroughCodecs.orEmpty().contains(codec)

    /** True for sound which plays with no help from the app's own decoder. */
    fun playsSoundPlainly(codec: String): Boolean = playsSound(codec) && (codec !in ownSound || passesSound(codec))

    /** This device as it is when the app's own decoder has failed: Silo then plans without it. */
    fun withoutOwnSound(): DeviceProfile = if (ownSound.isEmpty()) this else copy(
        capabilities = capabilities.copy(codecsAudio = capabilities.codecsAudio - ownSound.toSet()),
        context = context.copy(deliveries = context.deliveries.mapValues { (_, d) -> d.copy(audioDecodeCodecs = d.audioDecodeCodecs - ownSound.toSet()) }),
        ownSound = emptyList(),
    )
}

/** The file to play: the one picked by hand, else [app.aurora.silo.lounge.VersionPick]'s choice for this device. */
fun Item.versionToPlay(picked: String?, device: DeviceProfile, quality: String?, prefer: String = app.aurora.silo.lounge.VersionPick.BEST, lineKbps: Int? = null): Version? =
    versions.firstOrNull { it.fileId == picked } ?: app.aurora.silo.lounge.VersionPick.auto(
        versions, userData?.lastFileId, userData?.lastEditionKey, quality, device.capabilities.maxResolution, resumeSeconds > 0.0, prefer, lineKbps, device::playsSound,
    )

@Serializable
data class StartRequest(
    @SerialName("protocol_version") val protocolVersion: Int = PROTOCOL_V3,
    @SerialName("client_features") val clientFeatures: List<String>,
    @SerialName("file_id") val fileId: String,
    @SerialName("installation_id") val installationId: String,
    @SerialName("profile_id") val profileId: String,
    @SerialName("playback_attempt_id") val attemptId: String,
    @SerialName("quality_preference") val qualityPreference: String = "auto",
    @SerialName("subtitle_fidelity_preference") val subtitleFidelity: String = "compatible",
    @SerialName("progress_persistence") val progressPersistence: String = "server",
    @SerialName("start_position") val startPosition: Double? = null,
    @SerialName("audio_track_index") val audioTrackIndex: Int? = null,
    @SerialName("subtitle_track_index") val subtitleTrackIndex: Int? = null,
    @SerialName("client_capabilities") val capabilities: ClientCapabilities,
    @SerialName("client_playback_context") val context: PlaybackContext,
    /** The latest speed test, so Auto sends a 4K file as it is when the link can carry it. Starts only, never replans. */
    @SerialName("bandwidth_estimate_kbps") val bandwidthKbps: Int? = null,
    /** False asks Silo for this file or a refusal, never another version in its place. Left out, Silo is free to swap. */
    @SerialName("allow_alternate_versions") val allowAlternateVersions: Boolean? = null,
)

@Serializable
data class Stream(
    val url: String,
    val protocol: String = "http_progressive",
    val container: String? = null,
    @SerialName("mime_type") val mimeType: String? = null,
    val headers: Map<String, String> = emptyMap(),
)

@Serializable
data class Timeline(
    @SerialName("player_start_seconds") val playerStartSeconds: Double = 0.0,
    @SerialName("timeline_offset_seconds") val offsetSeconds: Double = 0.0,
    @SerialName("can_seek_anywhere") val canSeekAnywhere: Boolean = true,
    @SerialName("seek_window_start_seconds") val seekWindowStart: Double? = null,
    @SerialName("seek_window_end_seconds") val seekWindowEnd: Double? = null,
) {
    /**
     * True when a jump to [sourceSeconds] must go through Silo, as a new session opened there.
     * [held] is the stretch of source time the player holds and reaches on its own, or null when it reaches none
     * (a stream with no index, which a player can only read from its first byte).
     * A window with no end is Silo saying the stream is still being made: nothing beyond what the player holds is promised.
     */
    fun needsRestartFor(sourceSeconds: Double, held: ClosedFloatingPointRange<Double>? = null): Boolean {
        if (canSeekAnywhere) return false
        val lo = seekWindowStart
        val hi = seekWindowEnd
        if (lo != null && hi != null) return sourceSeconds < lo || sourceSeconds > hi
        return held == null || sourceSeconds !in held
    }
}

@Serializable
data class SourceDescriptor(
    @SerialName("duration_seconds") val durationSeconds: Double? = null,
    @SerialName("video_codec") val videoCodec: String? = null,
    @SerialName("audio_codec") val audioCodec: String? = null,
    @SerialName("dynamic_range") val dynamicRange: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    @SerialName("frame_rate") val frameRate: Double? = null,
    @SerialName("hdr10_plus") val hdr10Plus: Boolean = false,
    @SerialName("dolby_vision_profile") val dolbyVisionProfile: Int? = null,
    @SerialName("bitrate_kbps") val bitrateKbps: Int? = null,
    val container: String? = null,
)

@Serializable
data class SubtitleTrack(
    @SerialName("track_id") val trackId: String,
    @SerialName("combined_index") val combinedIndex: Int,
    val codec: String? = null,
    val language: String? = null,
    val label: String? = null,
    val forced: Boolean = false,
    val default: Boolean = false,
    @SerialName("hearing_impaired") val hearingImpaired: Boolean = false,
    val delivery: String = "sidecar",
    val url: String? = null,
    /** Present on subtitles Silo can retime or align to the audio. Opaque. */
    @SerialName("sync_key") val syncKey: String? = null,
)

@Serializable
data class SubtitleDecision(
    val mode: String = "off",
    @SerialName("track_id") val trackId: String? = null,
    val inventory: List<SubtitleTrack> = emptyList(),
)

@Serializable
data class Quality(
    /** Echoed as quality_preference on a quality change. */
    val label: String = "",
    val height: Int? = null,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("bitrate_kbps") val bitrateKbps: Int? = null,
    @SerialName("preserves_source") val preservesSource: Boolean = false,
) {
    val name: String get() = displayName?.takeIf { it.isNotBlank() } ?: label
}

/** What the server actually sends: a transcode's size and bitrate, or the source's for a direct route. */
@Serializable
data class EffectiveRecipe(
    @SerialName("bitrate_kbps") val bitrateKbps: Int? = null,
    val height: Int? = null,
    @SerialName("video_codec") val videoCodec: String? = null,
    /** The sound as it reaches the device: after any conversion by the server. */
    @SerialName("audio_codec") val audioCodec: String? = null,
    @SerialName("audio_channels") val audioChannels: Int? = null,
)

@Serializable
data class DegradationWarning(val code: String = "", val message: String = "")

/** A limit Silo learned for this device and network after buffering. */
@Serializable
data class BandwidthLimit(val kbps: Int = 0, val source: String = "", @SerialName("expires_at") val expiresAt: String = "")

@Serializable
data class PlaybackPlan(
    @SerialName("session_id") val sessionId: String? = null,
    /** Opaque ids the replan loop guard needs. Clients echo them and never compute them. */
    @SerialName("plan_id") val planId: String? = null,
    @SerialName("plan_attempt_key") val attemptKey: String? = null,
    @SerialName("selected_tracks") val selectedTracks: SelectedTracks? = null,
    val delivery: String,
    val stream: Stream,
    val timeline: Timeline = Timeline(),
    val source: SourceDescriptor? = null,
    val subtitle: SubtitleDecision? = null,
    @SerialName("available_qualities") val qualities: List<Quality> = emptyList(),
    @SerialName("active_quality") val activeQuality: String? = null,
    @SerialName("decision_reason") val decisionReason: String? = null,
    @SerialName("effective_recipe") val effectiveRecipe: EffectiveRecipe? = null,
    @SerialName("degradation_warnings") val warnings: List<DegradationWarning> = emptyList(),
    @SerialName("bandwidth_limit") val bandwidthLimit: BandwidthLimit? = null,
    /** The file Silo plays, which differs from the one asked for when it chose another version. */
    @SerialName("effective_media_file_id") val effectiveFileId: String? = null,
) {
    /** The delivered bitrate, as Silo's buffering contract defines it. */
    val deliveredKbps: Int? get() = effectiveRecipe?.bitrateKbps ?: source?.bitrateKbps
    /** Silo could not produce the lower rung asked for, and sent the source. */
    val couldNotLower: Boolean get() = warnings.any { it.code == "quality_reduction_unavailable" }
    val deliveryLabel: String
        get() = when (delivery) {
            "original_http" -> "Direct play"
            "server_remux_progressive", "server_remux_hls" -> "Direct stream"
            else -> "Transcode"
        }
}

@Serializable
data class TrackIdentity(val id: String, val index: Int? = null)

@Serializable
data class SelectedTracks(val audio: TrackIdentity? = null, val subtitle: TrackIdentity? = null)

@Serializable
data class PlaybackFailure(val classification: String, val message: String? = null)

/** Asks Silo for another way to play after the current plan failed on this Fire TV. */
@Serializable
data class ReplanRequest(
    @SerialName("protocol_version") val protocolVersion: Int = PROTOCOL_V3,
    @SerialName("client_features") val clientFeatures: List<String>,
    val operation: String = "failure_recovery",
    @SerialName("installation_id") val installationId: String,
    @SerialName("playback_attempt_id") val attemptId: String,
    @SerialName("replan_request_id") val replanRequestId: String,
    @SerialName("failed_plan_id") val failedPlanId: String,
    @SerialName("plan_attempt_id") val planAttemptId: String,
    @SerialName("plan_attempt_key") val planAttemptKey: String,
    @SerialName("attempted_plan_keys") val attemptedPlanKeys: List<String>,
    @SerialName("attempt_count") val attemptCount: Int,
    @SerialName("quality_preference") val qualityPreference: String,
    @SerialName("position_seconds") val positionSeconds: Double,
    val metered: Boolean = false,
    @SerialName("selected_tracks") val selectedTracks: SelectedTracks = SelectedTracks(),
    val failure: PlaybackFailure? = null,
    @SerialName("client_capabilities") val capabilities: ClientCapabilities,
    @SerialName("client_playback_context") val context: PlaybackContext,
    @SerialName("bandwidth_estimate_kbps") val bandwidthKbps: Int? = null,
    /** probe or observed_rebuffer; only with buffering_quality_v1 and an estimate. */
    @SerialName("bandwidth_estimate_source") val bandwidthSource: String? = null,
    @SerialName("observed_throughput_kbps") val observedKbps: Int? = null,
    /** clear drops the limit Silo learned for this device; only with buffering_quality_v1. */
    @SerialName("learned_limit") val learnedLimit: String? = null,
)

/** One route event: what happened to a plan on this device, for Silo's diagnostics. */
@Serializable
data class RouteEvent(
    @SerialName("protocol_version") val protocolVersion: Int = PROTOCOL_V3,
    @SerialName("installation_id") val installationId: String,
    @SerialName("event_id") val eventId: String,
    @SerialName("playback_attempt_id") val attemptId: String,
    @SerialName("session_id") val sessionId: String? = null,
    @SerialName("plan_id") val planId: String? = null,
    @SerialName("plan_attempt_id") val planAttemptId: String? = null,
    @SerialName("plan_attempt_key") val planAttemptKey: String? = null,
    val event: String,
    @SerialName("failure_classification") val failureClassification: String? = null,
    val diagnostics: Map<String, String> = emptyMap(),
)

@Serializable
data class Terminal(val reason: String = "", val message: String = "", val retryable: Boolean = false)

@Serializable
data class PlaybackDecision(
    val outcome: String = "",
    @SerialName("session_id") val sessionId: String? = null,
    @SerialName("playback_plan") val plan: PlaybackPlan? = null,
    val terminal: Terminal? = null,
)

@Serializable
data class ProgressReport(
    @SerialName("installation_id") val installationId: String,
    @SerialName("is_paused") val isPaused: Boolean,
    val position: Double,
    val sequence: Long,
)

@Serializable
data class StopReport(
    @SerialName("installation_id") val installationId: String,
    @SerialName("stop_id") val stopId: String,
    @SerialName("is_paused") val isPaused: Boolean,
    val position: Double,
    val sequence: Long,
)

/** Silo's stored quality labels that mean "best the device and network carry". */
fun normalizeQuality(value: String?): String = when (value?.trim()?.lowercase()) {
    null, "", "auto", "original", "source", "max" -> "auto"
    else -> value.trim()
}
