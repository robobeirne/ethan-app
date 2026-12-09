package app.ethan.silo

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/** What the player asked for. */
data class PlayRequest(
    val contentId: String,
    /** null resumes where Silo says; 0 starts over; any other value seeks there. */
    val startAt: Double? = null,
    val audioTrackIndex: Int? = null,
    val subtitleTrackIndex: Int? = null,
    /** A version picked by hand. Null plays the one last watched, else Silo's first. */
    val fileId: String? = null,
    /** Set while a Silo shuffle plays: the next item comes from the shuffle, not the series order. */
    val shuffleId: String? = null,
)

/** A started stream, ready for the player. */
data class StartedPlayback(
    val watch: Item,
    val version: Version,
    val plan: PlaybackPlan,
    val sessionId: String,
    val installationId: String,
    val url: String,
    /** Where the player should seek after load, in player time. */
    val playerStartSeconds: Double,
)

class PlaybackUnavailable(message: String) : Exception(message)

/** How a progress report went. Silo drops a session after 30 quiet minutes and answers 404 or 410. */
enum class ReportOutcome { Sent, Expired, Failed, Skipped }

/**
 * Starts a Silo playback session and keeps its progress reports in order.
 * One instance per played title; the player calls [report] while playing and
 * [stop] once when leaving.
 */
class PlaybackSession(
    private val catalog: Catalog,
    private val api: PlaybackApi,
    private val device: DeviceProfile,
    private val profile: Profile,
    /** A recent speed-test reading in kbps, or null. */
    private val bandwidthKbps: () -> Int? = { null },
) {
    private val lock = Mutex()
    private var sequence = 0L
    private var stopped = false
    lateinit var started: StartedPlayback
        private set

    /** True once Silo has opened the session, so it must be stopped even if the player never showed it. */
    val isStarted get() = ::started.isInitialized

    suspend fun start(req: PlayRequest, watch: Item? = null): StartedPlayback {
        val w = watch ?: catalog.watch(req.contentId)
        val version = w.versions.firstOrNull { it.fileId == req.fileId } ?: w.versions.firstOrNull { it.fileId == w.userData?.lastFileId } ?: w.versions.firstOrNull()
            ?: throw PlaybackUnavailable("This title has no playable file on your server.")
        val cap = api.capabilities()
        if (cap.state == "not_configured") throw PlaybackUnavailable("Playback is not set up on your Silo server yet.")
        if (cap.state != "available" || !cap.allowed || cap.installationId == null)
            throw PlaybackUnavailable("Your Silo account is not allowed to play video.")
        if (PROTOCOL_V3 !in cap.protocolVersions)
            throw PlaybackUnavailable("This Silo version uses a newer playback protocol. Update Ethan Aura.")
        val features = buildList {
            add("playback_plan_v3")
            if ("playback_plan_summary_v1" in cap.features) add("playback_plan_summary_v1")
            // Our passthrough entries come from the sink's real encodings and channel counts.
            if (device.capabilities.audioPassthrough?.entries?.isNotEmpty() == true) add("layout_aware_passthrough")
            if ("playback_route_diagnostics" in cap.features) add("playback_route_diagnostics")
        }
        val start = when {
            req.startAt != null -> req.startAt
            w.played -> 0.0
            else -> null // Silo applies its own resume rule
        }
        val decision = api.start(
            StartRequest(
                clientFeatures = features,
                fileId = version.fileId,
                installationId = cap.installationId,
                profileId = profile.id,
                attemptId = UUID.randomUUID().toString(),
                qualityPreference = normalizeQuality(profile.qualityPreference),
                startPosition = start,
                // -1 means "subtitles off" inside the app. Silo reads off as no index at all and refuses a negative one.
                subtitleTrackIndex = req.subtitleTrackIndex?.takeIf { it >= 0 },
                audioTrackIndex = req.audioTrackIndex?.takeIf { it >= 0 },
                capabilities = device.capabilities,
                context = device.context,
                bandwidthKbps = bandwidthKbps().takeIf { normalizeQuality(profile.qualityPreference) == "auto" },
            )
        )
        val plan = decision.plan
            ?: throw PlaybackUnavailable(decision.terminal?.message?.ifBlank { null } ?: "Silo found no way to play this file on this device.")
        val sid = plan.sessionId ?: decision.sessionId ?: throw PlaybackUnavailable("Silo did not open a playback session.")
        sequence = 0; stopped = false
        started = StartedPlayback(w, version, plan, sid, cap.installationId, api.streamUrl(plan.stream.url), plan.timeline.playerStartSeconds)
        return started
    }

    /** Source position for a player position. Transcodes that start mid-file have an offset. */
    fun sourceSeconds(playerSeconds: Double) = playerSeconds + started.plan.timeline.offsetSeconds

    fun playerSeconds(sourceSeconds: Double) = sourceSeconds - started.plan.timeline.offsetSeconds

    /** True when a seek target lies outside what this stream holds, so a new session must start there. */
    fun needsRestartFor(sourceSeconds: Double): Boolean {
        val t = started.plan.timeline
        if (t.canSeekAnywhere) return false
        val lo = t.seekWindowStart ?: return false
        val hi = t.seekWindowEnd ?: return false
        return sourceSeconds < lo || sourceSeconds > hi
    }

    suspend fun report(playerSeconds: Double, paused: Boolean): ReportOutcome = lock.withLock {
        if (stopped || !isStarted) return@withLock ReportOutcome.Skipped
        val r = ProgressReport(started.installationId, paused, sourceSeconds(playerSeconds).coerceAtLeast(0.0), ++sequence)
        runCatching { api.progress(started.sessionId, r) }.fold(
            onSuccess = { ReportOutcome.Sent },
            onFailure = { e -> if (e is SiloException && (e.status == 404 || e.status == 410)) ReportOutcome.Expired else ReportOutcome.Failed },
        )
    }

    suspend fun stop(playerSeconds: Double, paused: Boolean) = lock.withLock {
        if (stopped || !isStarted) return@withLock
        stopped = true
        val r = StopReport(started.installationId, UUID.randomUUID().toString(), paused, sourceSeconds(playerSeconds).coerceAtLeast(0.0), ++sequence)
        runCatching { api.stop(started.sessionId, r) }
    }

    /** The next episode after this one, across season boundaries. */
    suspend fun nextEpisode(): Item? {
        val w = started.watch
        if (!w.isEpisode || w.seriesId == null || w.seasonNumber == null) return null
        return runCatching {
            val last = w.episodeNumberEnd ?: w.episodeNumber ?: 0
            catalog.episodes(w.seriesId, w.seasonNumber).firstOrNull { (it.episodeNumber ?: 0) > last }
                ?: catalog.seasons(w.seriesId).map { it.number }.filter { it > w.seasonNumber }.minOrNull()
                    ?.let { catalog.episodes(w.seriesId, it).firstOrNull() }
        }.getOrNull()
    }
}
