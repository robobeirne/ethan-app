package app.aurora.silo

import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.coroutines.sync.withLock
import app.aurora.silo.lounge.PickedFile

/** What the player asked for. */
data class PlayRequest(
    val contentId: String,
    /** null resumes where Silo says; 0 starts over; any other value seeks there. */
    val startAt: Double? = null,
    val audioTrackIndex: Int? = null,
    val subtitleTrackIndex: Int? = null,
    /** A version picked by hand. Null plays the cut last watched in the best file this device plays as it is. */
    val fileId: String? = null,
    /** Set while a Silo shuffle plays: the next item comes from the shuffle, not the series order. */
    val shuffleId: String? = null,
    /** Set while a Lounge channel plays: the next film comes from the channel's schedule, and Silo keeps no resume point or watched mark for it. */
    val channelId: String? = null,
    /** Play without a trace: Silo keeps no resume point, watched mark or history for this stream. */
    val incognito: Boolean = false,
) {
    /** True when Silo must not save where this stream got to. */
    val leavesNoTrace: Boolean get() = channelId != null || incognito
}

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
    /** Silo's own words for why it would not play the file picked by hand. Null when it plays the file asked for. */
    val pickRefused: String? = null,
) {
    /** The file which plays. Silo names another one than was asked for when it chose a different version. */
    val playing: Version get() = watch.versions.firstOrNull { it.fileId == plan.effectiveFileId } ?: version
    /** True when Silo plays another file than the one asked for. */
    val swapped: Boolean get() = playing.fileId != version.fileId
}

/**
 * Silo will not play this. [reason] is Silo's own word for why, and [retryable] its word on whether
 * the same ask could pass a moment later.
 */
class PlaybackUnavailable(message: String, val reason: String? = null, val retryable: Boolean = false) : Exception(message)

/** What to do with a start Silo refused. */
object StartRefusal {
    /** How long to wait before the one silent second try. A stream this app just closed needs a moment to leave the server's count. */
    const val WAIT_MS = 1_500L
    /**
     * What the viewer reads. Silo writes its account limits for a viewer and those stand as written.
     * A failed start is worded here: Silo's own line names the remux step, which tells a viewer nothing.
     */
    fun say(reason: String?, message: String?): String = when (reason) {
        "transcode_start_failed" -> "Your server could not get this stream ready. It is often busy for a moment only. Try again."
        "capacity_unavailable", "route_capability_unavailable" -> "Your server has no room to make this stream right now. Try again in a moment."
        else -> message?.takeIf { it.isNotBlank() } ?: "Silo found no way to play this file on this device."
    }

    const val LIMIT = "stream_limit_reached"

    /**
     * What the viewer reads when the account's limit of videos at once refused the start: what is playing, and where.
     * Silo's own line says only that the limit is reached, and a household with two televisions on one account
     * then has to guess which one to stop. [playing] is empty for a profile Silo does not show the list to.
     */
    fun atLimit(message: String?, playing: List<ActiveStream>): String {
        val base = message?.takeIf { it.isNotBlank() } ?: "Your account is already playing as many videos at once as it is allowed to."
        if (playing.isEmpty()) return "$base A video stopped a moment ago still counts for up to a minute and a half. Try again shortly."
        val lines = playing.take(4).joinToString(" · ") { it.line() }
        return "$base Playing now: $lines. Stop one of them, then try again."
    }
}

/** One video playing on the account right now, as Silo lists it for the main profile. */
@Serializable
data class ActiveStream(
    @SerialName("media_title") val title: String = "",
    @SerialName("series_title") val series: String = "",
    @SerialName("season_number") val season: Int? = null,
    @SerialName("episode_number") val episode: Int? = null,
    @SerialName("is_paused") val paused: Boolean = false,
    @SerialName("client_label") val client: String = "",
    @SerialName("profile_name") val profile: String = "",
) {
    /** "Lowtide S1:E4, paused, on Aurora 0.42 (Alex)". */
    fun line(): String {
        val what = when {
            series.isNotBlank() && season != null && episode != null -> "$series S$season:E$episode"
            series.isNotBlank() -> series
            title.isNotBlank() -> title
            else -> "A video"
        }
        val where = listOfNotNull(client.takeIf { it.isNotBlank() }?.let { "on $it" }, profile.takeIf { it.isNotBlank() }?.let { "($it)" }).joinToString(" ")
        return listOfNotNull(what, "paused".takeIf { paused }, where.takeIf { it.isNotBlank() }).joinToString(", ")
    }
}

@Serializable
internal data class ActiveStreams(val items: List<ActiveStream> = emptyList())

/** How a progress report went. Silo drops a session after 30 quiet minutes and answers 404 or 410. */
/**
 * Expired: Silo dropped an idle session (404), so open a new one where the viewer is.
 * Ended: an administrator or the paused timeout ended it (410), so leave playback.
 */
enum class ReportOutcome { Sent, Expired, Ended, Failed, Skipped }

/**
 * Starts a Silo playback session and keeps its progress reports in order.
 * One instance per played title; the player calls [report] while playing and
 * [stop] once when leaving.
 */
class PlaybackSession(
    private val catalog: Catalog,
    private val api: PlaybackApi,
    device: DeviceProfile,
    private val profile: Profile,
    /** This Fire TV's "Default version": which file plays when none is picked by hand. See [app.aurora.silo.lounge.VersionPick]. */
    private val versionDefault: String = app.aurora.silo.lounge.VersionPick.BEST,
    /** What the line brings, where the viewer wants a file it carries. Null leaves the choice to [versionDefault] alone. */
    private val lineKbps: Int? = null,
    /** A recent speed-test reading in kbps, or null. */
    private val bandwidthKbps: () -> Int? = { null },
) {
    /** Lines for the log: how long each step of a start took, and why a start was asked for twice. */
    var say: (String) -> Unit = {}
    /** What this device plays. It loses the app's own sound decoder for the rest of the film once that has failed. */
    var device: DeviceProfile = device
        private set
    private val lock = Mutex()
    private var sequence = 0L
    private var stopped = false
    // Failure recovery state for this attempt. Silo's loop guard: the keys of plans already tried,
    // and a count that stops at 8, so a file no route can play ends in a message, not a loop.
    private var attemptId = ""
    private var features: List<String> = emptyList()
    private var planAttemptId = ""
    private val attemptedKeys = mutableListOf<String>()
    private var attemptCount = 1
    private var requestedAt = 0L
    private var firstFrameSent = false
    // Buffering quality: whether Silo learns limits, the quality this attempt plays at,
    // and the step-down estimate of the latest lowering, repeated on later replans.
    private var bufferingFeature = false
    var quality = "auto"
        private set
    private var keptEstimate: Int? = null
    /** Auto is held below the source after buffering, until Restore quality or another pick. */
    val lowered: Boolean get() = keptEstimate != null
    lateinit var started: StartedPlayback
        private set

    /** True once Silo has opened the session, so it must be stopped even if the player never showed it. */
    val isStarted get() = ::started.isInitialized

    suspend fun start(req: PlayRequest, watch: Item? = null): StartedPlayback {
        val t0 = nowMillis()
        val w = watch ?: catalog.watch(req.contentId)
        val t1 = nowMillis()
        val version = w.versionToPlay(req.fileId, device, profile.qualityPreference, versionDefault, lineKbps)
            ?: throw PlaybackUnavailable("This title has no playable file on your server.")
        val cap = api.capabilities()
        val t2 = nowMillis()
        if (cap.state == "not_configured") throw PlaybackUnavailable("Playback is not set up on your Silo server yet.")
        if (cap.state != "available" || !cap.allowed || cap.installationId == null)
            throw PlaybackUnavailable("Your Silo account is not allowed to play video.")
        if (PROTOCOL_V3 !in cap.protocolVersions)
            throw PlaybackUnavailable("This Silo version uses a newer playback protocol. Update the app.")
        val features = buildList {
            add("playback_plan_v3")
            if ("playback_plan_summary_v1" in cap.features) add("playback_plan_summary_v1")
            // Our passthrough entries come from the sink's real encodings and channel counts.
            if (device.capabilities.audioPassthrough?.entries?.isNotEmpty() == true) add("layout_aware_passthrough")
            if ("playback_route_diagnostics" in cap.features) add("playback_route_diagnostics")
            if (BUFFERING_FEATURE in cap.features) add(BUFFERING_FEATURE)
        }
        bufferingFeature = BUFFERING_FEATURE in cap.features
        quality = normalizeQuality(profile.qualityPreference)
        keptEstimate = null
        val start = startFor(req, w.played, w.resumeSeconds)
        this.features = features
        requestedAt = nowMillis()
        // A file picked by hand is asked for as that file and no other. Silo otherwise swaps in another version
        // without a word, and the pick looks broken. When it refuses, the second ask lets it choose, and its
        // reason for the refusal is kept for the viewer.
        val byHand = req.fileId != null && req.fileId == version.fileId && w.versions.size > 1
        var asks = 0
        suspend fun ask(keepFile: Boolean, file: String = version.fileId, sound: Int? = req.audioTrackIndex?.takeIf { it >= 0 }): PlaybackDecision {
            attemptId = randomId(); asks++
            return api.start(
                StartRequest(
                    clientFeatures = features,
                    fileId = file,
                    installationId = cap.installationId,
                    profileId = profile.id,
                    attemptId = attemptId,
                    qualityPreference = quality,
                    // On a channel Silo saves no resume point and no watched mark: tuning in must not move either.
                    progressPersistence = if (req.leavesNoTrace) "client" else "server",
                    startPosition = start,
                    // -1 means "subtitles off" inside the app. Silo reads off as no index at all and refuses a negative one.
                    subtitleTrackIndex = req.subtitleTrackIndex?.takeIf { it >= 0 },
                    audioTrackIndex = sound,
                    capabilities = device.capabilities,
                    context = device.context,
                    // Silo takes a reading between 100 kbps and 1 Gbps and refuses the whole start (422) outside it.
                    bandwidthKbps = bandwidthKbps()?.coerceIn(100, 1_000_000).takeIf { quality == "auto" },
                    allowAlternateVersions = if (keepFile) false else null,
                )
            )
        }
        var decision = ask(byHand)
        var pickRefused: String? = null
        if (decision.plan == null && byHand && PickedFile.mayTryOthers(decision.terminal?.reason)) {
            val first = decision
            val second = ask(false)
            if (second.plan != null) {
                pickRefused = PickedFile.why(first.terminal?.reason, first.terminal?.message)
                decision = second
            } else decision = first
        }
        // Lossless surround turned into Dolby Digital+ in a stream the server makes, where the file holds a Dolby
        // surround track the receiver takes as it is: ask for that track, and the file arrives as a file.
        decision.plan?.takeIf { req.audioTrackIndex == null && it.decisionReason == app.aurora.silo.lounge.OwnSound.SURROUND_CONVERSION }?.let { made ->
            val playing = w.versions.firstOrNull { it.fileId == made.effectiveFileId } ?: version
            val named = made.selectedTracks?.audio?.index ?: return@let
            val twin = app.aurora.silo.lounge.OwnSound.passedTwin(playing.audioTracks, named, device::passesSound) ?: return@let
            val sid = made.sessionId ?: decision.sessionId
            // The stream just opened counts against the account until it is closed.
            if (sid != null) runCatching { api.stop(sid, StopReport(cap.installationId, randomId(), true, (start ?: w.resumeSeconds).coerceAtLeast(0.0), 1)) }
            val again = ask(true, playing.fileId, twin)
            if (again.plan != null) {
                say("sound: asked again for track ${twin + 1} of the file, in place of a stream the server makes to convert track ${named + 1}: ${again.plan.delivery}")
                decision = again
            } else decision = ask(byHand)
        }
        say("start steps: title ${t1 - t0} ms, server check ${t2 - t1} ms, plan ${nowMillis() - t2} ms in $asks ask${if (asks == 1) "" else "s"}")
        val plan = decision.plan
            ?: throw PlaybackUnavailable(StartRefusal.say(decision.terminal?.reason, decision.terminal?.message), decision.terminal?.reason?.ifBlank { null }, decision.terminal?.retryable == true)
        val sid = plan.sessionId ?: decision.sessionId ?: throw PlaybackUnavailable("Silo did not open a playback session.")
        sequence = 0; stopped = false
        planAttemptId = randomId(); attemptedKeys.clear(); attemptCount = 1; firstFrameSent = false
        started = StartedPlayback(w, version, plan, sid, cap.installationId, api.streamUrl(plan.stream.url), plan.timeline.playerStartSeconds, pickRefused)
        return started
    }

    /** True while Silo might still have another route for this attempt. */
    val canRecover: Boolean get() = isStarted && !stopped && attemptCount < 8 && started.plan.planId != null && started.plan.attemptKey != null

    /**
     * The plan failed on this Fire TV ([kind] says how). Asks Silo for another route, which never
     * repeats one already tried. Returns the new plan, or null when Silo has none left.
     */
    suspend fun recover(playerSeconds: Double, kind: String, message: String?, ownSoundFailed: Boolean = false): StartedPlayback? = lock.withLock {
        if (!canRecover) return@withLock null
        // The app's own sound decoder gave up: the next plan must not count on it.
        if (ownSoundFailed) device = device.withoutOwnSound()
        val failed = started.plan
        val key = failed.attemptKey!!
        if (key !in attemptedKeys) attemptedKeys += key
        while (attemptedKeys.size > 16) attemptedKeys.removeAt(0)
        attemptCount++
        val replanId = randomId()
        event("plan_failed", kind, mapOf("error_code_name" to message.orEmpty(), "replan_request_id" to replanId))
        val d = api.replan(started.sessionId, ReplanRequest(
            clientFeatures = features, installationId = started.installationId, attemptId = attemptId, replanRequestId = replanId,
            failedPlanId = failed.planId!!, planAttemptId = planAttemptId, planAttemptKey = key, attemptedPlanKeys = attemptedKeys.toList(),
            attemptCount = attemptCount, qualityPreference = quality,
            positionSeconds = sourceSeconds(playerSeconds).coerceAtLeast(0.0), selectedTracks = failed.selectedTracks ?: SelectedTracks(),
            failure = PlaybackFailure(kind, message?.take(512)), capabilities = device.capabilities, context = device.context,
            bandwidthKbps = keptEstimate.takeIf { quality == "auto" },
        ))
        val plan = d.plan ?: return@withLock null
        planAttemptId = randomId()
        firstFrameSent = false
        requestedAt = nowMillis()
        started = started.copy(plan = plan, url = api.streamUrl(plan.stream.url), playerStartSeconds = plan.timeline.playerStartSeconds)
        started
    }

    /**
     * Playback keeps buffering on Auto: asks Silo for a stream about 56% the size of this one
     * (an estimate of 70% of its bitrate, which Auto plans at 80% of). With [observedKbps] below
     * the delivered bitrate, Silo also learns the limit for this device and network for a day.
     */
    suspend fun lower(playerSeconds: Double, observedKbps: Int?): QualityChange = lock.withLock {
        if (!canChangeQuality || quality != "auto") return@withLock QualityChange.Refused
        val delivered = started.plan.deliveredKbps ?: return@withLock QualityChange.NoLowerRung
        val estimate = stepDown(delivered)
        if (estimate < 100) return@withLock QualityChange.NoLowerRung
        val evidence = observedKbps?.takeIf { bufferingFeature && it in 100 until delivered && it <= 1_000_000 }
        keptEstimate = estimate
        change(playerSeconds, "auto", estimate, if (evidence != null) "observed_rebuffer" else null, evidence, null) { plan ->
            val now = plan.deliveredKbps
            val lower = !plan.couldNotLower && (now == null || now < delivered)
            if (lower) QualityChange.Lowered(started) else QualityChange.NotLower(started)
        }
    }

    /** Undoes a lowering: Auto again, and Silo forgets the limit it learned. */
    suspend fun restore(playerSeconds: Double): QualityChange = lock.withLock {
        if (!canChangeQuality) return@withLock QualityChange.Refused
        keptEstimate = null
        quality = "auto"
        change(playerSeconds, "auto", null, null, null, if (bufferingFeature) "clear" else null) { QualityChange.Changed(started) }
    }

    /** The viewer picked a quality from the player's menu: a rung label, or auto. For this playback only. */
    suspend fun pick(playerSeconds: Double, label: String): QualityChange = lock.withLock {
        if (!canChangeQuality) return@withLock QualityChange.Refused
        keptEstimate = null
        val before = quality
        quality = label
        change(playerSeconds, label, null, null, null, null) { QualityChange.Changed(started) }.also { if (it == QualityChange.Failed) quality = before }
    }

    /** True when Auto could be asked for a lower quality now: the stalled choice offers it only then. */
    val canLower: Boolean get() = canChangeQuality && quality == "auto"
    private val canChangeQuality get() = isStarted && !stopped && started.plan.planId != null && started.plan.attemptKey != null

    private suspend fun change(
        playerSeconds: Double, pref: String, estimate: Int?, source: String?, observed: Int?, learned: String?,
        result: (PlaybackPlan) -> QualityChange,
    ): QualityChange {
        val current = started.plan
        val key = current.attemptKey!!
        val d = runCatching {
            api.replan(started.sessionId, ReplanRequest(
                clientFeatures = features, operation = "quality_change", installationId = started.installationId, attemptId = attemptId,
                replanRequestId = randomId(), failedPlanId = current.planId!!, planAttemptId = planAttemptId,
                planAttemptKey = key, attemptedPlanKeys = listOf(key), attemptCount = attemptCount, qualityPreference = pref,
                positionSeconds = sourceSeconds(playerSeconds).coerceAtLeast(0.0), selectedTracks = current.selectedTracks ?: SelectedTracks(),
                capabilities = device.capabilities, context = device.context,
                bandwidthKbps = estimate, bandwidthSource = source, observedKbps = observed, learnedLimit = learned,
            ))
        }.getOrElse { e -> if (e is SiloException && e.status == 410) stopped = true; return QualityChange.Failed }
        val plan = d.plan ?: return QualityChange.Failed
        planAttemptId = randomId()
        firstFrameSent = false
        requestedAt = nowMillis()
        started = started.copy(plan = plan, url = api.streamUrl(plan.stream.url), playerStartSeconds = plan.timeline.playerStartSeconds)
        return result(plan)
    }

    /** The first picture is on screen. Silo times start-up from the viewer's press to here. */
    /** A stream opened ahead has its turn now: the wait for its first picture is counted from here. */
    fun pressed() { requestedAt = nowMillis() }

    suspend fun firstFrame(decoder: String?) {
        if (!isStarted || firstFrameSent) return
        firstFrameSent = true
        event("first_frame", null, buildMap {
            put("first_frame_ms", (nowMillis() - requestedAt).coerceAtLeast(0).toString())
            decoder?.let { put("decoder_name", it) }
            put("device_model", device.context.device.model.orEmpty())
        })
    }

    private suspend fun event(name: String, failure: String?, diagnostics: Map<String, String>) {
        if (!isStarted) return
        val p = started.plan
        api.routeEvent(RouteEvent(installationId = started.installationId, eventId = randomId(), attemptId = attemptId,
            sessionId = started.sessionId, planId = p.planId, planAttemptId = planAttemptId, planAttemptKey = p.attemptKey, event = name,
            failureClassification = failure, diagnostics = diagnostics.filterValues { it.isNotBlank() }.mapValues { it.value.take(256) }))
    }

    /** Source position for a player position. Transcodes that start mid-file have an offset. */
    fun sourceSeconds(playerSeconds: Double) = playerSeconds + started.plan.timeline.offsetSeconds

    fun playerSeconds(sourceSeconds: Double) = sourceSeconds - started.plan.timeline.offsetSeconds

    /** True when a seek target lies outside what this stream holds, so a new session must start there. */
    fun needsRestartFor(sourceSeconds: Double, held: ClosedFloatingPointRange<Double>? = null): Boolean =
        started.plan.timeline.needsRestartFor(sourceSeconds, held)

    suspend fun report(playerSeconds: Double, paused: Boolean): ReportOutcome = lock.withLock {
        if (stopped || !isStarted) return@withLock ReportOutcome.Skipped
        val r = ProgressReport(started.installationId, paused, sourceSeconds(playerSeconds).coerceAtLeast(0.0), ++sequence)
        runCatching { api.progress(started.sessionId, r) }.fold(
            onSuccess = { ReportOutcome.Sent },
            onFailure = { e ->
                when {
                    e is SiloException && e.status == 410 -> { stopped = true; ReportOutcome.Ended }
                    e is SiloException && e.status == 404 -> ReportOutcome.Expired
                    else -> ReportOutcome.Failed
                }
            },
        )
    }

    suspend fun stop(playerSeconds: Double, paused: Boolean) = lock.withLock {
        if (stopped || !isStarted) return@withLock
        stopped = true
        val r = StopReport(started.installationId, randomId(), paused, sourceSeconds(playerSeconds).coerceAtLeast(0.0), ++sequence)
        runCatching { api.stop(started.sessionId, r) }
    }

    /** The next episode after this one, across season boundaries. */
    suspend fun nextEpisode(): Item? = catalog.episodeAfter(started.watch)
}

/** The episode after [w]: the next of its season, else the first of the season after. Null for a film, or at the end. */
suspend fun Catalog.episodeAfter(w: Item): Item? = runCatching { findEpisodeAfter(w) }.getOrNull()

/** As [episodeAfter], but a server that does not answer throws: "no answer" is not "the last episode". */
suspend fun Catalog.findEpisodeAfter(w: Item): Item? {
    if (!w.isEpisode || w.seriesId == null || w.seasonNumber == null) return null
    val last = w.episodeNumberEnd ?: w.episodeNumber ?: 0
    return episodes(w.seriesId, w.seasonNumber).firstOrNull { (it.episodeNumber ?: 0) > last }
        ?: seasons(w.seriesId).map { it.number }.filter { it > w.seasonNumber }.minOrNull()
            ?.let { episodes(w.seriesId, it).firstOrNull() }
}

/** What a quality change came to. A changed plan means the player reloads [StartedPlayback]. */
sealed interface QualityChange {
    data class Lowered(val started: StartedPlayback) : QualityChange
    /** Silo answered with nothing smaller. */
    data class NotLower(val started: StartedPlayback) : QualityChange
    data class Changed(val started: StartedPlayback) : QualityChange
    /** This stream has no known bitrate, or is already as small as Silo goes. */
    data object NoLowerRung : QualityChange
    data object Refused : QualityChange
    data object Failed : QualityChange
}

const val BUFFERING_FEATURE = "buffering_quality_v1"

/** 70% of [deliveredKbps], in exact integer arithmetic as the contract asks: 22120 gives 15484. */
fun stepDown(deliveredKbps: Int): Int = (deliveredKbps.toLong() * 7 / 10).toInt()

/**
 * Where a start asks Silo to begin. Null leaves the resume point to Silo.
 *
 * A title being watched again needs its start named. Silo keeps "completed" on a progress row for good
 * once the title has been finished, and its own resume rule skips completed rows, so it would start a
 * rewatch from the beginning. A completed row holds position 0 until the title is started again, so a
 * place above 0 on a played title is always a live one.
 */
internal fun startFor(req: PlayRequest, played: Boolean, resumeSeconds: Double): Double? = when {
    req.startAt != null -> req.startAt
    // A channel never resumes: it joins where the schedule says, and Silo wants a start for a stream it keeps no progress for.
    req.channelId != null -> 0.0
    // Incognito keeps its progress here, and Silo then wants the start named (it answers 422 without one): where the title was left, or its beginning.
    req.leavesNoTrace -> resumeSeconds.takeIf { it > 0 } ?: 0.0
    played && resumeSeconds > 0 -> resumeSeconds
    else -> null
}
