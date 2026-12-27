package app.aurora.stream

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.TrackGroupArray
import androidx.media3.exoplayer.trackselection.ExoTrackSelection
import androidx.media3.exoplayer.upstream.DefaultAllocator
import app.aurora.silo.lounge.BufferBudget
import app.aurora.silo.lounge.Resume

/**
 * Media3's load rule, fitted to this app: how far ahead to read, never past the memory cap whatever the clock says,
 * and how much to have in hand before a stopped film plays on ([Resume]).
 *
 * [windowMs], [needKbps] and [linkKbps] are asked for each time: the phone's player outlives one film.
 */
@OptIn(UnstableApi::class)
class FilmLoad(
    allocator: DefaultAllocator,
    budgetBytes: Int,
    behindMs: Int,
    private val room: () -> Boolean,
    private val windowMs: () -> Int,
    private val needKbps: () -> Int?,
    private val linkKbps: () -> Int?,
    private val say: (String) -> Unit = {},
) : LoadControl {
    // Time comes first: the player reads until it holds the window of every track. See the note where the engine builds this.
    private val inner: LoadControl = DefaultLoadControl.Builder().setAllocator(allocator)
        .setBufferDurationsMs(BufferBudget.LONGEST_MS, BufferBudget.LONGEST_MS, START_MS, Resume.SHORT_MS.toInt())
        .setTargetBufferBytes(budgetBytes).setPrioritizeTimeOverSizeThresholds(true)
        .setBackBuffer(behindMs, true).build()

    private var stop = C.TIME_UNSET
    private var before: Long? = null
    private var said = C.TIME_UNSET

    override fun getAllocator(playerId: PlayerId) = inner.getAllocator(playerId)
    override fun onPrepared(playerId: PlayerId) = inner.onPrepared(playerId)
    override fun onTracksSelected(parameters: LoadControl.Parameters, trackGroups: TrackGroupArray, trackSelections: Array<out ExoTrackSelection?>) =
        inner.onTracksSelected(parameters, trackGroups, trackSelections)
    override fun onStopped(playerId: PlayerId) = inner.onStopped(playerId)
    override fun onReleased(playerId: PlayerId) = inner.onReleased(playerId)
    override fun getBackBufferDurationUs(playerId: PlayerId) = inner.getBackBufferDurationUs(playerId)
    override fun retainBackBufferFromKeyframe(playerId: PlayerId) = inner.retainBackBufferFromKeyframe(playerId)
    override fun shouldContinuePreloading(playerId: PlayerId, timeline: Timeline, mediaPeriodId: MediaSource.MediaPeriodId, bufferedDurationUs: Long) =
        inner.shouldContinuePreloading(playerId, timeline, mediaPeriodId, bufferedDurationUs)

    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean {
        return room() && parameters.bufferedDurationUs < windowMs() * 1_000L && inner.shouldContinueLoading(parameters)
    }

    override fun shouldStartPlayback(parameters: LoadControl.Parameters): Boolean {
        if (!inner.shouldStartPlayback(parameters)) return false
        if (!parameters.rebuffering) return true
        val at = parameters.lastRebufferRealtimeMs
        if (at != C.TIME_UNSET && at != stop) { before = if (stop == C.TIME_UNSET) null else at - stop; stop = at }
        val need = Resume.needMs(needKbps(), linkKbps(), before)
        // With the memory full nothing more comes: waiting for it would be for good.
        val go = need <= Resume.SHORT_MS || !room() || parameters.bufferedDurationUs / parameters.playbackSpeed >= need * 1_000
        if (go && need > Resume.SHORT_MS && said != stop) { said = stop; say("after the stop: played on with ${parameters.bufferedDurationUs / 1_000} ms in hand, link=${linkKbps()} needs=${needKbps()} kbps") }
        return go
    }

    companion object { const val START_MS = 1_000 }
}
