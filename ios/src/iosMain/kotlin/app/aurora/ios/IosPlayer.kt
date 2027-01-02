@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package app.aurora.ios

import app.aurora.touch.ComingBack
import app.aurora.touch.NextEpisode
import kotlin.time.TimeSource
import platform.AVFoundation.AVPlayerTimeControlStatusPaused
import platform.AVKit.AVPlayerViewControllerDelegateProtocol
import platform.Foundation.NSError
import platform.UIKit.UIApplicationState
import platform.UIKit.accessibilityLabel
import platform.darwin.NSObject
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.silo.PlaybackSession
import app.aurora.silo.PlaybackUnavailable
import app.aurora.silo.ReportOutcome
import app.aurora.silo.StartedPlayback
import app.aurora.touch.failureText
import app.aurora.silo.QualityChange
import app.aurora.touch.EpisodeEnd
import app.aurora.touch.PictureQuality
import app.aurora.touch.SoundMemory
import app.aurora.touch.SoundWish
import app.aurora.touch.belongs
import app.aurora.touch.versionLabel
import kotlinx.cinterop.useContents
import platform.AVFoundation.AVMediaCharacteristicDescribesVideoForAccessibility
import platform.AVFoundation.AVMediaSelectionOption
import platform.UIKit.UIDevice
import platform.UIKit.UIUserInterfaceIdiomPad
import app.aurora.silo.Cues
import app.aurora.silo.findEpisodeAfter
import app.aurora.silo.offline.LocalPlayback
import app.aurora.silo.offline.Net
import app.aurora.touch.OfflineTracks
import app.aurora.touch.SUB_SIZES
import app.aurora.touch.subSizeWord
import app.aurora.silo.lounge.SleepTimer
import app.aurora.silo.lounge.SubtitleDelay
import platform.UIKit.UIAlertControllerStyleActionSheet
import platform.UIKit.popoverPresentationController
import app.aurora.touch.Roaming
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.AVFoundation.selectMediaOption
import app.aurora.touch.PlayMarks
import app.aurora.touch.Prefs
import app.aurora.silo.MarkerSegment
import platform.UIKit.NSLayoutConstraint
import platform.UIKit.UIAction
import platform.UIKit.UIButton
import platform.UIKit.UIButtonConfiguration
import platform.UIKit.UIButtonConfigurationCornerStyleFixed
import platform.UIKit.UIFont
import platform.UIKit.UILabel
import platform.UIKit.UILayoutConstraintAxisHorizontal
import platform.UIKit.UILayoutConstraintAxisVertical
import platform.UIKit.UIStackView
import platform.UIKit.UIView
import platform.UIKit.NSDirectionalEdgeInsetsMake
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.setActive
import platform.AVFoundation.AVLayerVideoGravityResizeAspect
import platform.AVFoundation.AVLayerVideoGravityResizeAspectFill
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerItem
import platform.AVFoundation.AVPlayerItemDidPlayToEndTimeNotification
import platform.AVFoundation.AVPlayerItemStatusFailed
import platform.AVFoundation.AVPlayerItemStatusReadyToPlay
import platform.AVFoundation.AVPlayerTimeControlStatusPlaying
import platform.AVFoundation.AVPlayerTimeControlStatusWaitingToPlayAtSpecifiedRate
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.currentItem
import platform.AVFoundation.currentTime
import platform.AVFoundation.duration
import platform.AVFoundation.pause
import platform.AVFoundation.play
import platform.AVFoundation.replaceCurrentItemWithPlayerItem
import platform.AVFoundation.seekToTime
import platform.AVFoundation.timeControlStatus
import platform.AVKit.AVPlayerViewController
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMTimeMakeWithSeconds
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL
import platform.UIKit.UIActivityIndicatorView
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationWillEnterForegroundNotification
import platform.UIKit.UIBackgroundTaskInvalid
import platform.AVFoundation.AVMediaCharacteristicAudible
import platform.AVFoundation.AVMediaCharacteristicLegible
import platform.AVFoundation.AVPlayerMediaSelectionCriteria
import platform.AVFoundation.asset
import platform.AVFoundation.currentMediaSelection
import platform.AVFoundation.mediaSelectionGroupForMediaCharacteristic
import platform.AVFoundation.setMediaSelectionCriteria
import platform.UIKit.UIActivityIndicatorViewStyleLarge
import platform.UIKit.UIAlertAction
import platform.UIKit.UIAlertActionStyleCancel
import platform.UIKit.UIAlertActionStyleDefault
import platform.UIKit.UIAlertController
import platform.UIKit.UIAlertControllerStyleAlert
import platform.UIKit.UIColor
import platform.UIKit.UIModalPresentationFullScreen

/**
 * The player: Apple's own AVPlayerViewController over Silo's playback session from the shared
 * core. Apple's controls give play, seek, sound and subtitle tracks, AirPlay and the volume.
 * Progress reaches Silo every 10 seconds and once more when the player closes. A title kept on
 * this device plays from its file, with no server and none of the account's streams.
 */
class IosPlayer(private val env: IosEnv) {

    companion object {
        /** Seconds between progress reports, as the TV and phone apps send them. */
        const val REPORT_EVERY_MS = 10_000L
        private const val TICK_MS = 1_000L
        /** Waiting for data this long, with play asked for, brings the stall prompt. */
        private const val STALL_TICKS = 12L
        /** The film has played this long without a wait: a new wait is a new fault. */
        private const val SMOOTH_TICKS = 60L
        private const val END = -1L
        /** The headings of what goes wrong: it never began, or it did and stopped. */
        private const val CANNOT = "Can't play this"
        private const val STOPPED = "The stream stopped"
        const val STALLED = "The stream stopped loading. Try again opens it afresh where you are."
    }

    private var screen: AVPlayerViewController? = null
    private var shown = false
    private var player: AVPlayer? = null
    private var session: PlaybackSession? = null
    /** The download in the player, when the film plays from this device. */
    private var local: LocalPlayback? = null
    private var subtitles: SubtitleLayer? = null
    /** What the viewer picked in this player, for the episodes that follow. Null until then. */
    private var picked: Picked? = null
    private class Picked(val language: String?)
    /** The sound picked by hand in Apple's menu. It holds for the whole series, and through a fresh stream. */
    private var soundWish: SoundWish? = null
    /** The item whose sound was looked at last, and the track it had then: another one means a pick. */
    private var soundOf: AVPlayerItem? = null
    private var soundSeen: AVMediaSelectionOption? = null
    /** Subtitle timing belongs to one file of one title. The next one starts with its own. */
    private val delays = HashMap<String, Int>()
    /** The size picked by hand, for as long as the player is open. */
    private var qualityWish: String? = null
    private val device get() = if (UIDevice.currentDevice.userInterfaceIdiom == UIUserInterfaceIdiomPad) "iPad" else "iPhone"
    /** What plays, for the options: its chapters, its series, its people. */
    private var started: StartedPlayback? = null
    private var optionsButton: UIButton? = null
    /** The sleep timer: the tick it ends on, or [END] for the end of this title. Null while it is off. */
    private var sleepTick: Long? = null
    private var fade: UIView? = null
    /** True until the film's own subtitles have made way for the files beside it. */
    private var clearInside = false
    private var watch: Job? = null
    private var endObserver: Any? = null
    private var awayObserver: Any? = null
    private var backObserver: Any? = null
    /** Set while the app is out of sight: the stream went back to Silo, this reopens it at the same second. */
    private var parked: PlayRequest? = null
    private var spinner: UIActivityIndicatorView? = null
    private var firstFrameSent = false
    private var lastRequest: PlayRequest? = null
    private var marks: PlayMarks? = null
    private val lamps = app.aurora.touch.LampWatch(env)
    /** The next episode, fetched once as the credits near. */
    private var next: Item? = null
    private var nextAsked = false
    /** The server gave no answer about the next episode. */
    private var nextLost = false
    private var nextDismissed = false
    private var nextShown = false
    private var countLeft: Int? = null
    private var over = false
    private var skipSeg: MarkerSegment? = null
    private var undoSeg: MarkerSegment? = null
    private var undoUntil = 0L
    private var skipButton: UIButton? = null
    private var undoRow: UIStackView? = null
    private var undoLabel: UILabel? = null
    private var undoButton: UIButton? = null
    /** Where the note stands: at the bottom, or above the Skip button when both show. */
    private var undoHigh: NSLayoutConstraint? = null
    private var undoTop: NSLayoutConstraint? = null
    private var nextCard: UIStackView? = null
    private var nextHead: UILabel? = null
    private var nextName: UILabel? = null
    private var nextClose: UIButton? = null
    private var nextButtons: UIStackView? = null
    private var ticks = 0L
    /** Ticks in a row the player has waited for data with play asked for. */
    private var waitingTicks = 0L
    /** The stream was opened afresh without a question. Again only after the film has run for [SMOOTH_TICKS]. */
    private var reopened = false
    private var smoothTicks = 0L
    /** The film goes on in a corner of the screen, over other apps. */
    private var corner: Corner? = null
    private var inCorner = false
    /** The film played when the viewer left the app, and when that was. */
    private var playedAway = false
    private var leftAt: TimeSource.Monotonic.ValueTimeMark? = null
    private var nextButton: UIButton? = null
    /** The episode that Next was tapped in, and the second it was left at, while the way back is offered. */
    private var cameFrom: PlayRequest? = null
    private var cameUntil: Long? = null
    private var cameButton: UIButton? = null
    /** The alert on screen, with its message, so a stall that clears takes its prompt away. */
    private var alert: UIAlertController? = null
    private var alertMessage: String? = null
    /** The request whose stream the player holds. */
    private var loaded: PlayRequest? = null
    /** True once this item's failure has been shown, so it is shown once. */
    private var failureShown = false

    fun open(title: String, req: PlayRequest) {
        val host = env.host ?: return
        if (screen != null) return // one player at a time
        AVAudioSession.sharedInstance().apply {
            setCategory(AVAudioSessionCategoryPlayback, error = null)
            setActive(true, error = null)
        }
        val vc = AVPlayerViewController()
        vc.modalPresentationStyle = UIModalPresentationFullScreen
        // The film goes on in a corner while another app is open, unless Settings says it pauses.
        vc.allowsPictureInPicturePlayback = Prefs.smallWindow
        vc.canStartPictureInPictureAutomaticallyFromInline = Prefs.smallWindow
        corner = Corner(onChange = { on -> inCorner = on; if (!on && UIApplication.sharedApplication.applicationState == UIApplicationState.UIApplicationStateBackground) leave() }).also { vc.delegate = it }
        vc.title = title
        // The picture size chosen in Settings. Apple's own zoom button and pinch switch it while the film plays.
        vc.videoGravity = if (Prefs.pictureFit == "fill") AVLayerVideoGravityResizeAspectFill else AVLayerVideoGravityResizeAspect
        screen = vc
        shown = false
        vc.view.backgroundColor = UIColor.blackColor
        val spin = UIActivityIndicatorView(activityIndicatorStyle = UIActivityIndicatorViewStyleLarge)
        spin.color = UIColor.whiteColor
        spin.translatesAutoresizingMaskIntoConstraints = false
        vc.contentOverlayView?.let { o ->
            o.addSubview(spin)
            spin.centerXAnchor.constraintEqualToAnchor(o.centerXAnchor).active = true
            spin.centerYAnchor.constraintEqualToAnchor(o.centerYAnchor).active = true
        }
        spin.startAnimating()
        spinner = spin
        overlay(vc)
        // Leaving the app pauses the film and gives its stream back to Silo, as the TV and Android apps do;
        // coming back opens a fresh stream at the same second, paused.
        awayObserver = NSNotificationCenter.defaultCenter.addObserverForName(UIApplicationDidEnterBackgroundNotification, null, NSOperationQueue.mainQueue) { _ -> leftApp() }
        backObserver = NSNotificationCenter.defaultCenter.addObserverForName(UIApplicationWillEnterForegroundNotification, null, NSOperationQueue.mainQueue) { _ -> cameBack() }
        host.presentViewController(vc, animated = true) {
            shown = true
            start(req)
            watch = env.scope.launch { tick() }
        }
    }

    /** Starts a Silo session for [req] and hands its stream to AVPlayer. */
    private fun start(req: PlayRequest, play: Boolean = true) {
        lastRequest = req
        waitingTicks = 0; failureShown = false; dismissAlert()
        marks = null; next = null; nextAsked = false; nextLost = false; nextDismissed = false; nextShown = false; countLeft = null; over = false
        skipSeg = null; undoSeg = null; cameFrom = null; cameUntil = null
        refresh()
        spinner?.startAnimating()
        env.scope.launch {
            closeSession()
            val profile = env.store.profile
            if (profile == null) { problem("Choose a profile first."); return@launch }
            val size = qualityWish?.let { profile.copy(qualityPreference = it) } ?: profile
            val s = PlaybackSession(env.silo, env.silo, IosCapabilities.measure(env.version), size)
            if (openLocal(req, play)) return@launch
            session = s
            try {
                val i = env.silo.watch(req.contentId)
                if (!app.aurora.touch.KidsMode.allows(env, i)) { problem(app.aurora.touch.KidsMode.NOT_HERE); return@launch }
                // The version picked for this title before is played again, from wherever it is started.
                val asked = if (req.fileId == null) versions().of(i)?.let { req.copy(fileId = it) } ?: req else req
                load(req, s.start(wishFor(i)?.ask(asked, i, s.device, size.qualityPreference) ?: asked, i), play)
            } catch (e: PlaybackUnavailable) {
                problem(e.message ?: "This title can't play here.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                problem(failureText(e))
            }
        }
    }

    /** Plays the copy on this device when there is one. */
    private suspend fun openLocal(req: PlayRequest, play: Boolean): Boolean {
        val library = env.offline
        // A channel and a shuffle live on the server. A version picked by hand plays from here only when it is this one.
        if (req.channelId != null || req.shuffleId != null || env.demo) return false
        val found = withContext(Dispatchers.IO) { library.open(req.contentId) } ?: return false
        if (req.fileId != null && req.fileId != found.download.fileId) return false
        // Every way to a file on this device ends here, so the age check stands here.
        if (!app.aurora.touch.KidsMode.allows(found.download)) {
            if (library.reach() != Net.None) return false
            problem(app.aurora.touch.KidsMode.NOT_HERE)
            return true
        }
        // Another device may have gone further since: the server's place counts when it answers in good time.
        val copy = if (req.startAt != null || library.reach() == Net.None) found else {
            withTimeoutOrNull(2_500) { runCatching { env.silo.item(req.contentId) }.getOrNull() }?.let { library.place(found.download, it.resumeSeconds, it.played) }
            withContext(Dispatchers.IO) { library.open(req.contentId) } ?: found
        }
        local = copy
        load(req, req.startAt?.let { copy.started.copy(playerStartSeconds = it) } ?: copy.started, play)
        val want = OfflineTracks.wanted(copy.started.playing.audioTracks, Roaming.audioLanguage, Roaming.subtitleMode, Roaming.subtitleLanguage)
        val text = picked.let { if (it != null) it.language else want.text }
        val readable = copy.subtitles.filter { Cues.knows(it.about.format) }
        val p = player ?: return true
        fun prefer(kind: String?, language: String?) = kind?.let { p.setMediaSelectionCriteria(language?.let { l -> AVPlayerMediaSelectionCriteria(preferredLanguages = listOf(l), preferredMediaCharacteristics = null) }, forMediaCharacteristic = it) }
        prefer(AVMediaCharacteristicAudible, want.audio)
        val heard = copy.started.playing.audioTracks.let { t -> (t.firstOrNull { want.audio != null && OfflineTracks.plain(it.language) == OfflineTracks.plain(want.audio) } ?: t.firstOrNull { it.default } ?: t.firstOrNull())?.language }
        val at = OfflineTracks.file(readable.map { it.about }, text, heard)
        // Without a file for the language, a track inside the film still does.
        clearInside = text == null || at >= 0
        prefer(AVMediaCharacteristicLegible, text.takeIf { at < 0 })
        subtitles?.offer(readable, readable.getOrNull(at))
        return true
    }

    /** Takes the film's own subtitles off once, and ours when the viewer turns one of those on in Apple's menu. */
    private fun watchSubtitles(item: AVPlayerItem) {
        if (local == null) return
        val group = AVMediaCharacteristicLegible?.let { item.asset.mediaSelectionGroupForMediaCharacteristic(it) } ?: return
        if (clearInside) { clearInside = false; item.selectMediaOption(null, inMediaSelectionGroup = group); return }
        if (subtitles?.on != null && item.currentMediaSelection.selectedMediaOptionInMediaSelectionGroup(group) != null) subtitles?.off()
    }

    /** Writes down how far a title on this device got, and sends it up when the server is in reach. */
    private fun note(last: Boolean = false) {
        val l = local ?: return
        // The request of the file in the player: on the way to the next episode [lastRequest] is the new one already.
        val of = loaded?.takeIf { it.contentId == l.download.itemId } ?: return
        if (of.leavesNoTrace) return
        val at = position()
        val length = player?.currentItem?.let { CMTimeGetSeconds(it.duration) }?.takeIf { !it.isNaN() && it > 0 } ?: 0.0
        env.scope.launch {
            runCatching { env.offline.watched(l.download.key, at, length) }
            if (last) runCatching { env.offline.closed(l.download.key) }
        }
    }

    /** The next episode: one on this device first, so a train ride goes on; else the server's, when it is in reach. */
    private suspend fun findNext(): Item? = followUp()?.takeIf { n -> env.offline.find(n.id)?.let(app.aurora.touch.KidsMode::allows) == true || app.aurora.touch.KidsMode.allows(env, n) }

    private suspend fun followUp(): Item? {
        local?.let { l ->
            env.offline.after(l.download)?.let { d -> withContext(Dispatchers.IO) { env.offline.open(d.itemId) } }?.let { return it.started.watch }
            if (env.offline.reach() == Net.None) return null
            return withTimeoutOrNull(5_000) { runCatching { env.silo.findEpisodeAfter(l.started.watch) }.onFailure { nextLost = true }.getOrNull() }
        }
        val of = session?.takeIf { it.isStarted }?.started?.watch ?: return null
        // No answer is not the same as no next episode: asked three times, and said when it stays silent.
        for (wait in listOf(0L, 5_000L, 15_000L)) {
            delay(wait)
            runCatching { env.silo.findEpisodeAfter(of) }.onSuccess { nextLost = false; return it }.onFailure { if (it is CancellationException) throw it; nextLost = true }
        }
        return null
    }

    private fun load(req: PlayRequest, st: StartedPlayback, play: Boolean = true) {
        val here = local
        if (here == null) subtitles?.offer(emptyList(), null)
        val url = (if (here != null) NSURL.fileURLWithPath(here.file) else NSURL.URLWithString(st.url)) ?: run { problem("The server sent a stream address this $device can't open."); return }
        // The stream comes from the same server: sign it with a header, as the API calls are.
        val headers = mutableMapOf<Any?, Any?>()
        val token = env.store.accessToken
        val server = env.store.server?.let { NSURL.URLWithString(it) }
        if (here == null && token != null && server != null && url.host == server.host && url.port == server.port) headers["Authorization"] = "Bearer $token"
        val asset = AVURLAsset.URLAssetWithURL(url, options = mapOf<Any?, Any?>("AVURLAssetHTTPHeaderFieldsKey" to headers))
        val item = AVPlayerItem.playerItemWithAsset(asset)
        val p = player ?: AVPlayer().also { player = it }
        p.replaceCurrentItemWithPlayerItem(item)
        screen?.player = p
        screen?.title = heading(st.watch)
        val at = PlayMarks.startSeconds(req, st)
        if (at > 0) p.seekToTime(CMTimeMakeWithSeconds(at, 600))
        marks = PlayMarks(st)
        env.scope.launch { app.aurora.touch.crowdMarksFor(env, st)?.let { if (started === st) marks = it } }
        started = st
        soundWish = wishFor(st.watch); soundOf = null; soundSeen = null
        subtitles?.delayMs = delays[fileKey(st)] ?: 0
        subtitles?.onStream(item)
        loaded = req
        if (play) p.play() else p.pause()
        firstFrameSent = false
        endObserver?.let { NSNotificationCenter.defaultCenter.removeObserver(it) }
        endObserver = NSNotificationCenter.defaultCenter.addObserverForName(AVPlayerItemDidPlayToEndTimeNotification, item, NSOperationQueue.mainQueue) { _ -> ended() }
    }

    private fun fileKey(st: StartedPlayback) = st.watch.id + "/" + st.playing.fileId

    private fun sounds() = SoundMemory(env.keep, env.store.profile?.id)

    /** The sound picked by hand for [i]: a moment ago, or in an episode of the series some other day. */
    private fun versions() = app.aurora.touch.VersionMemory(env.keep, env.store.profile?.id)
    private fun wishFor(i: Item): SoundWish? = soundWish?.takeIf { it.holds(i) } ?: sounds().of(i)

    private fun heard(o: AVMediaSelectionOption) = SoundWish.Track(o.extendedLanguageTag, o.displayName, SoundWish.describes(o.displayName) || o.hasMediaCharacteristic(AVMediaCharacteristicDescribesVideoForAccessibility))

    /** Puts the sound picked for this series on a new item once, then notices a new pick in Apple's own menu, which tells nobody. */
    private fun watchSound(item: AVPlayerItem) {
        val watch = started?.watch ?: return
        val group = AVMediaCharacteristicAudible?.let { item.asset.mediaSelectionGroupForMediaCharacteristic(it) } ?: return
        val all = group.options.filterIsInstance<AVMediaSelectionOption>()
        if (all.size < 2) return
        val now = item.currentMediaSelection.selectedMediaOptionInMediaSelectionGroup(group)
        if (soundOf !== item) {
            val want = soundWish?.match(all.map(::heard))?.let(all::get)
            if (want != null && want != now) item.selectMediaOption(want, inMediaSelectionGroup = group)
            soundOf = item; soundSeen = want ?: now
        } else if (now != null && now != soundSeen) {
            soundSeen = now
            soundWish = heard(now).let { SoundWish(watch.belongs(), it.language, it.label, it.described) }.also { if (loaded?.leavesNoTrace != true) sounds().put(it) }
        }
    }

    /** Runs while the player shows: notices readiness, failure and closing, and reports progress. */
    private suspend fun tick() {
        var sinceReport = 0L
        while (kotlin.coroutines.coroutineContext.isActive) {
            delay(TICK_MS)
            val vc = screen ?: return
            if (shown && vc.presentingViewController == null) { finish(); return }
            val item = player?.currentItem
            when (item?.status) {
                AVPlayerItemStatusReadyToPlay -> {
                    spinner?.stopAnimating()
                    watchSubtitles(item)
                    watchSound(item)
                    if (!firstFrameSent) { firstFrameSent = true; session?.let { s -> env.scope.launch { try { s.firstFrame(null) } catch (_: Exception) {} } } }
                }
                // The loop keeps running after a failure: Try again needs the marks, reports and close check back.
                AVPlayerItemStatusFailed -> if (!failureShown) { failureShown = true; problem("Your place is kept.", if (firstFrameSent) STOPPED else CANNOT) }
                else -> {}
            }
            ticks++
            watchStall()
            watchSleep()
            watchMarks()
            watchLamps()
            sinceReport += TICK_MS
            if (sinceReport >= REPORT_EVERY_MS) {
                sinceReport = 0
                if (local != null && playing()) note()
                val s = session
                if (s != null && s.isStarted && s.report(position(), !playing()) == ReportOutcome.Ended) continue
            }
        }
    }

    private fun position(): Double = player?.let { CMTimeGetSeconds(it.currentTime()) }?.takeIf { !it.isNaN() && it >= 0 } ?: 0.0
    private fun playing(): Boolean = player?.timeControlStatus == AVPlayerTimeControlStatusPlaying

    /**
     * A stream that stops sending data leaves AVPlayer waiting for good. After [STALL_TICKS] seconds
     * the app opens it afresh at the same second, once and by itself. If this one stops too,
     * the viewer gets the TV app's choice: Try again, which opens a fresh session where they were, or
     * Close. The prompt goes again by itself if the data comes back.
     */
    private fun watchStall() {
        val p = player ?: return
        if (p.timeControlStatus == AVPlayerTimeControlStatusWaitingToPlayAtSpecifiedRate && p.currentItem != null) waitingTicks++
        else {
            waitingTicks = 0
            if (alertMessage == STALLED && playing()) dismissAlert()
            if (playing() && ++smoothTicks >= SMOOTH_TICKS) reopened = false
        }
        if (waitingTicks > 0) smoothTicks = 0
        if (waitingTicks < STALL_TICKS || alert != null) return
        // Only a stream that has shown a picture: one that never began says so at once. A download has no stream to open.
        if (!reopened && firstFrameSent && local == null && loaded == lastRequest) { reopened = true; retry() }
        else problem(STALLED, STOPPED)
    }

    private fun dismissAlert() {
        alert?.let { a -> a.presentingViewController?.dismissViewControllerAnimated(true, completion = null) }
        alert = null; alertMessage = null
    }

    /**
     * iOS suspends an app out of sight and may end it later without a word, and a stream left open
     * counts against the account's few streams at once until Silo times it out. So leaving gives the
     * stream back at once, inside the few seconds iOS grants for it, and keeps the place.
     */
    private fun leftApp() {
        val p = player ?: return
        if (inCorner) return
        playedAway = !over && p.timeControlStatus != AVPlayerTimeControlStatusPaused
        leftAt = TimeSource.Monotonic.markNow()
        if (!playedAway || !Prefs.smallWindow) { leave(); return }
        // Apple may still be moving the film into its corner: only when it does not get there is it paused.
        val app = UIApplication.sharedApplication
        var task = UIBackgroundTaskInvalid
        task = app.beginBackgroundTaskWithExpirationHandler { app.endBackgroundTask(task) }
        env.scope.launch {
            delay(700)
            if (!inCorner && app.applicationState == UIApplicationState.UIApplicationStateBackground) leave()
            if (task != UIBackgroundTaskInvalid) app.endBackgroundTask(task)
        }
    }

    /** Pauses the film, keeps its place and gives the stream back. */
    private fun leave() {
        val p = player ?: return
        p.pause()
        lamps.stop(started?.watch, lastRequest?.incognito == true)
        // A file on this device holds no stream: it stays where it is, and its place is kept.
        note()
        val s = session ?: return
        if (!s.isStarted) return
        val r = lastRequest ?: return
        val at = position()
        parked = if (loaded == r && at > 0) r.copy(startAt = at) else r
        keepLanguages(p)
        session = null
        val app = UIApplication.sharedApplication
        var task = UIBackgroundTaskInvalid
        task = app.beginBackgroundTaskWithExpirationHandler { app.endBackgroundTask(task) }
        env.scope.launch {
            withTimeoutOrNull(5_000) { runCatching { s.stop(at, true) } }
            if (task != UIBackgroundTaskInvalid) app.endBackgroundTask(task)
        }
    }

    /** Back in the app. After less than a minute the film plays on; after more it waits, loaded and showing its frame. */
    private fun cameBack() {
        val plays = ComingBack.playsOn(playedAway, leftAt?.elapsedNow()?.inWholeMilliseconds ?: Long.MAX_VALUE)
        playedAway = false; leftAt = null
        val r = parked
        parked = null
        if (r != null) start(r, play = plays) else if (plays) player?.play()
    }

    /**
     * A track picked in Apple's menu belongs to this stream's file; the reopened stream is a new item.
     * Its languages carry over instead, through the player's own language preferences.
     */
    private fun keepLanguages(p: AVPlayer) {
        val item = p.currentItem ?: return
        for (kind in listOf(AVMediaCharacteristicAudible, AVMediaCharacteristicLegible)) {
            val group = item.asset.mediaSelectionGroupForMediaCharacteristic(kind ?: continue) ?: continue
            val tag = item.currentMediaSelection.selectedMediaOptionInMediaSelectionGroup(group)?.extendedLanguageTag ?: continue
            p.setMediaSelectionCriteria(AVPlayerMediaSelectionCriteria(preferredLanguages = listOf(tag), preferredMediaCharacteristics = null), forMediaCharacteristic = kind)
        }
    }

    /** Opens the stream again where it was: the same title, version, tracks and incognito choice. */
    private fun retry() {
        val r = lastRequest ?: return
        // The player's place counts only once this request's stream is in it; a start that failed leaves the last one there.
        start(r.copy(startAt = position().takeIf { it > 0 && loaded == r } ?: r.startAt))
    }

    /** The next episode, from where it was left when half seen. It is kept out of the history when this one is. */
    private fun nextRequest(n: Item) = PlayRequest(n.id, startAt = NextEpisode.start(n), incognito = lastRequest?.incognito == true)

    /** Next, tapped. A slip of the thumb costs nothing: for a few seconds one tap leads back to the second it was left at. */
    private fun playNext() {
        val of = lastRequest ?: return
        env.scope.launch {
            val n = next ?: findNext().also { next = it; nextAsked = true }
            if (lastRequest != of) return@launch
            if (n == null) { if (nextLost) lostNext(::playNext) else sheet("This is the last episode", null, emptyList()); return@launch }
            goOn(n)
        }
    }

    /** The next one in this one's place, by a tap or by itself: for a few seconds a pill leads back to the second this one was left at. */
    private fun goOn(n: Item) {
        val of = lastRequest
        val at = position().takeIf { of != null && loaded == of && it > 0 }?.let { if (over) (it - NextEpisode.BEFORE_END_MS / 1000.0).coerceAtLeast(0.0) else it }
        val words = at?.let { NextEpisode.back(started?.watch, clock(it)) }
        start(nextRequest(n))
        if (of != null && at != null) { cameFrom = of.copy(startAt = at); retitle(cameButton, words.orEmpty()); refresh() }
    }

    /** The server gave no answer about the next episode: Try again asks for that, and not for this one from its start. */
    private fun lostNext(again: () -> Unit) = problem("Couldn't ask your server for the next episode.", "Next episode not found", again)

    /** Once a second: the Skip button, skips the profile asked for, the Next Up card and its countdown. */
    private fun watchMarks() {
        val m = marks ?: return
        val p = player ?: return
        val pos = position()
        val seg = m.skipAt(pos)
        if (seg != null && m.skipsItself(seg)) {
            seekTo(seg.end); undoSeg = seg; undoUntil = ticks + PlayMarks.UNDO_SECONDS; skipSeg = null
        } else skipSeg = seg
        if (undoSeg != null && ticks >= undoUntil) undoSeg = null
        // Five seconds of the new episode, counted from its first frame.
        if (cameFrom != null && firstFrameSent) { val end = cameUntil ?: (ticks + NextEpisode.SECONDS).also { cameUntil = it }; if (ticks >= end) { cameFrom = null; cameUntil = null } }
        val dur = p.currentItem?.let { CMTimeGetSeconds(it.duration) }?.takeIf { !it.isNaN() && it > 0 }
        if (dur != null && m.nextOpens(pos, dur)) {
            if (!nextAsked) {
                nextAsked = true
                env.scope.launch { next = findNext(); showNext() }
            } else showNext()
        } else if (nextShown && !over) { nextShown = false; countLeft = null; nextDismissed = false }
        countLeft?.let { left ->
            if (!nextShown || nextDismissed) countLeft = null
            else if (left <= 0) { next?.let { n -> goOn(n) }; return }
            else if (playing() || over) countLeft = left - 1
        }
        refresh()
    }

    private fun showNext() {
        // The viewer asked to stop at the end of this one.
        if (sleepTick == END || next == null || nextShown || nextDismissed) return
        nextShown = true
        countLeft = PlayMarks.countdown()
        refresh()
    }

    /** The end of a film closes the player; the end of an episode plays or offers the next. */
    private fun ended() {
        over = true
        if (session == null && local == null) return
        if (sleepTick == END) { sleepTick = null; asleep(); return }
        env.scope.launch {
            val n = next ?: if (nextAsked && !nextLost) null else findNext().also { next = it; nextAsked = true }
            when {
                n == null && nextLost -> lostNext(::ended)
                n == null -> close()
                EpisodeEnd.playsOn(nextDismissed, PlayMarks.countdown()) -> goOn(n)
                // Asked for the credits, or no countdown wanted: the card comes back and waits.
                else -> { nextDismissed = false; nextShown = true; countLeft = null; refresh() }
            }
        }
    }

    private fun seekTo(seconds: Double) { player?.seekToTime(CMTimeMakeWithSeconds(seconds, 600)) }

    /** A button in the app's own look, as in the Android player: white for the main one, dark glass for the rest. It runs [onTap]. */
    private fun pill(title: String, filled: Boolean, onTap: () -> Unit): UIButton {
        val cfg = if (filled) UIButtonConfiguration.filledButtonConfiguration() else UIButtonConfiguration.grayButtonConfiguration()
        cfg.title = title
        cfg.baseBackgroundColor = if (filled) UIColor.colorWithWhite(0.96, alpha = 1.0) else UIColor.colorWithWhite(1.0, alpha = 0.18)
        cfg.baseForegroundColor = if (filled) UIColor.blackColor else UIColor.whiteColor
        cfg.cornerStyle = UIButtonConfigurationCornerStyleFixed
        cfg.background.cornerRadius = 10.0
        val b = UIButton.buttonWithConfiguration(cfg, primaryAction = UIAction.actionWithHandler { _ -> onTap() })
        b.translatesAutoresizingMaskIntoConstraints = false
        return b
    }

    private fun retitle(b: UIButton?, title: String) {
        val cfg = b?.configuration ?: return
        if (cfg.title == title) return
        cfg.title = title
        b.configuration = cfg
    }

    private fun label(size: Double, dim: Boolean): UILabel = UILabel().apply {
        font = UIFont.systemFontOfSize(size)
        textColor = if (dim) UIColor.lightGrayColor else UIColor.whiteColor
        numberOfLines = 2
    }

    /** The Skip button, the Undo pill and the Next Up card, laid over Apple's controls and hidden until wanted. */
    private fun overlay(vc: AVPlayerViewController) {
        val root = vc.view
        val guide = root.safeAreaLayoutGuide
        val skip = pill("Skip", true) { skipSeg?.let { seekTo(it.end) }; skipSeg = null; refresh() }
        skip.hidden = true
        root.addSubview(skip)
        skip.trailingAnchor.constraintEqualToAnchor(guide.trailingAnchor, constant = -20.0).active = true
        skip.bottomAnchor.constraintEqualToAnchor(guide.bottomAnchor, constant = -96.0).active = true
        skipButton = skip

        val uLabel = label(15.0, false)
        val uButton = pill("Go back", false) { undoSeg?.let { seekTo(it.start) }; undoSeg = null; refresh() }
        val undo = card(UILayoutConstraintAxisHorizontal, listOf(uLabel, uButton))
        root.addSubview(undo)
        undo.leadingAnchor.constraintEqualToAnchor(guide.leadingAnchor, constant = 20.0).active = true
        undoHigh = undo.bottomAnchor.constraintEqualToAnchor(skip.topAnchor, constant = -12.0).apply { active = true }
        undoRow = undo; undoLabel = uLabel; undoButton = uButton

        // The way back after Next stands where the note about a skip does, and for as short a time.
        val came = pill("Back", false) { cameFrom?.let { start(it) } }
        came.hidden = true
        root.addSubview(came)
        came.leadingAnchor.constraintEqualToAnchor(guide.leadingAnchor, constant = 20.0).active = true
        came.bottomAnchor.constraintEqualToAnchor(guide.bottomAnchor, constant = -96.0).active = true
        cameButton = came

        val head = label(14.0, true)
        val name = label(18.0, false)
        val play = pill("Play next episode", true) { next?.let { n -> goOn(n) } }
        val hide = pill(EpisodeEnd.CREDITS, false) { if (over) close() else { nextDismissed = true; countLeft = null; refresh() } }
        val buttons = UIStackView(arrangedSubviews = listOf(play, hide)).apply { axis = UILayoutConstraintAxisHorizontal; spacing = 12.0 }
        val nextBox = card(UILayoutConstraintAxisVertical, listOf(head, name, buttons))
        root.addSubview(nextBox)
        nextBox.trailingAnchor.constraintEqualToAnchor(guide.trailingAnchor, constant = -20.0).active = true
        nextBox.bottomAnchor.constraintEqualToAnchor(guide.bottomAnchor, constant = -24.0).active = true
        nextBox.widthAnchor.constraintLessThanOrEqualToConstant(420.0).active = true
        undoTop = undo.bottomAnchor.constraintEqualToAnchor(nextBox.topAnchor, constant = -12.0)
        nextCard = nextBox; nextHead = head; nextName = name; nextClose = hide; nextButtons = buttons

        // The dark that comes down before the sleep timer stops the film: under Apple's controls, and no touch lands on it.
        val dark = UIView().apply { backgroundColor = UIColor.blackColor; alpha = 0.0; userInteractionEnabled = false; translatesAutoresizingMaskIntoConstraints = false }
        vc.contentOverlayView?.let { o ->
            o.addSubview(dark)
            listOf(dark.leadingAnchor.constraintEqualToAnchor(o.leadingAnchor), dark.trailingAnchor.constraintEqualToAnchor(o.trailingAnchor),
                dark.topAnchor.constraintEqualToAnchor(o.topAnchor), dark.bottomAnchor.constraintEqualToAnchor(o.bottomAnchor)).forEach { it.active = true }
        }
        fade = dark
        val more = pill("Options", false) { options() }
        optionsButton = more
        // Next stands to the right of Apple's own skip buttons, in the middle of the picture.
        val on = pill("Next", false) { playNext() }
        on.accessibilityLabel = "Next episode"
        root.addSubview(on)
        on.centerYAnchor.constraintEqualToAnchor(root.centerYAnchor).active = true
        on.leadingAnchor.constraintEqualToAnchor(root.centerXAnchor, constant = 112.0).active = true
        on.trailingAnchor.constraintLessThanOrEqualToAnchor(guide.trailingAnchor, constant = -4.0).active = true
        nextButton = on
        subtitles = SubtitleLayer(vc, env.scope, ::position, ::resting, more, on) { picked = Picked(it?.about?.language) }
    }

    // ------------------------------------------------------------------ options

    /** A list to choose from, in Apple's own sheet, with Cancel always last. On an iPad it hangs from the button. */
    private fun sheet(title: String?, message: String?, lines: List<Pair<String, () -> Unit>>) {
        val vc = screen ?: return
        val a = UIAlertController.alertControllerWithTitle(title, message, UIAlertControllerStyleActionSheet)
        lines.forEach { (name, run) -> a.addAction(UIAlertAction.actionWithTitle(name, UIAlertActionStyleDefault) { _ -> run() }) }
        a.addAction(UIAlertAction.actionWithTitle("Cancel", UIAlertActionStyleCancel, null))
        optionsButton?.let { b -> a.popoverPresentationController?.let { it.sourceView = b; it.sourceRect = b.bounds } }
        vc.presentViewController(a, animated = true, completion = null)
    }

    /** What Apple's player has no button for. */
    private fun options() {
        val st = started ?: return
        sheet(null, null, buildList {
            if (st.watch.seriesId != null) add("Episodes" to ::episodes)
            if (st.playing.chapters.size > 1) add("Chapters" to ::chapters)
            // A title kept on this device has one size, the file's own.
            if (local == null && session != null) add((PictureQuality.now(st)?.let { "Quality: $it" } ?: "Quality") to ::quality)
            if (st.watch.cast.isNotEmpty()) add("Who is in it" to ::people)
            add((sleepLeft()?.let { "Sleep timer: $it" } ?: "Sleep timer") to ::sleepSheet)
            addAll(momentLines(st))
            subtitles?.let { t ->
                if (t.any) add((t.on?.let { "Subtitles: " + t.name(it) } ?: "Subtitles") to t::ask)
                // A stream's own lines wear the same look and take the same timing as a download's files.
                if (t.on != null || streamLines() != null) { add("Subtitle timing" to ::timing); add("Subtitle size" to ::sizes) }
            }
        })
    }

    /** Save this moment, and the moments of this title once there are some. Off in Settings: neither. */
    private fun momentLines(st: StartedPlayback): List<Pair<String, () -> Unit>> {
        val shelf = app.aurora.touch.MomentShelf.of(env)
        if (!shelf.on || Prefs.simple) return emptyList()
        val mine = app.aurora.silo.lounge.Moments.ofItem(shelf.all, st.watch.id)
        return buildList {
            add(app.aurora.silo.lounge.Moments.SAVE to { val (m, was) = shelf.save(st.watch, position()); sheet(app.aurora.silo.lounge.Moments.saved(m, was), null, emptyList()) })
            if (mine.isNotEmpty()) add("Moments" to { sheet("Moments", "A tap plays from five seconds before.", mine.map { m -> (clock(m.at) + "   " + m.name) to { seekTo(app.aurora.silo.lounge.Moments.startAt(m)) } }) })
        }
    }

    /** The lamps hear of play, pause and the last credits. A series which plays on keeps them down between its episodes. */
    private fun watchLamps() {
        val w = started?.watch ?: return
        val last = w.seriesId == null || nextAsked && next == null && !nextLost
        lamps.tick(w, playing(), player?.timeControlStatus != AVPlayerTimeControlStatusPaused && !over, last && marks?.inCredits(position()) == true, lastRequest?.incognito == true)
    }

    /** What plays now, each size with what an hour of it takes, and the film's own files. */
    private fun quality() {
        val st = started ?: return
        val s = session ?: return
        val now = listOfNotNull(PictureQuality.now(st)?.let { "Playing now: $it" }, PictureQuality.cost(st.plan.deliveredKbps)).joinToString("\n")
        val sizes = PictureQuality.choices(st, s.quality, s.lowered).map { c ->
            (listOfNotNull(c.name, c.under.takeIf { c.label != "auto" }).joinToString("  ·  ") + if (c.chosen) " ✓" else "") to { if (!c.chosen || c.label == "auto") pickQuality(c.label) }
        }
        val files = st.watch.versions.takeIf { it.size > 1 }.orEmpty().map { v ->
            "Version: " + versionLabel(v) + (if (v.fileId == st.playing.fileId) " ✓" else "") to {
                if (v.fileId != st.playing.fileId) lastRequest?.let { r -> if (!r.incognito) versions().put(st.watch, v.fileId); start(r.copy(fileId = v.fileId, startAt = position(), audioTrackIndex = null, subtitleTrackIndex = null)) }; Unit
            }
        }
        sheet("Quality", now + if (sizes.isEmpty()) "\nYour server sends this title in one size only." else "", sizes + files)
    }

    private fun pickQuality(label: String) {
        val s = session ?: return
        val r = lastRequest ?: return
        val at = position()
        val plays = playing()
        spinner?.startAnimating()
        env.scope.launch {
            val c = try { if (label == "auto" && s.lowered) s.restore(at) else s.pick(at, label) } catch (e: CancellationException) { throw e } catch (_: Throwable) { null }
            if (session !== s || lastRequest != r) return@launch
            if (c is QualityChange.Changed) { qualityWish = label; load(r.copy(startAt = at), c.started, plays) }
            else { spinner?.stopAnimating(); sheet("Quality", "Couldn’t change the quality. Try again.", listOf("Try again" to { pickQuality(label) })) }
        }
    }

    private fun episodes(season: Int?) {
        val w = started?.watch ?: return
        val series = w.seriesId ?: return
        env.scope.launch {
            val list = try { env.catalog.episodes(series, season ?: 1) } catch (e: CancellationException) { throw e } catch (e: Throwable) {
                sheet("Episodes", failureText(e), listOf("Try again" to { episodes(season) })); return@launch
            }
            sheet("Season ${season ?: 1}", null, list.map { e ->
                (listOfNotNull(e.episodeLabel, e.title.takeIf { it.isNotBlank() }).joinToString("  ·  ") + if (e.id == w.id) " ✓" else "") to {
                    if (e.id != w.id) start(PlayRequest(e.id, startAt = if (e.played) 0.0 else null, incognito = lastRequest?.incognito == true))
                }
            } + ("Other seasons" to ::seasons))
        }
    }

    private fun episodes() = episodes(started?.watch?.seasonNumber)

    private fun seasons() {
        val series = started?.watch?.seriesId ?: return
        env.scope.launch {
            val list = try { env.catalog.seasons(series) } catch (e: CancellationException) { throw e } catch (e: Throwable) {
                sheet("Seasons", failureText(e), listOf("Try again" to ::seasons)); return@launch
            }
            sheet("Seasons", null, list.map { s -> s.title.ifBlank { if (s.isSpecials) "Specials" else "Season ${s.number}" } to { episodes(s.number) } })
        }
    }

    private fun chapters() {
        val all = started?.playing?.chapters?.sortedBy { it.start } ?: return
        val now = all.indexOfLast { it.start <= position() + 0.5 }
        sheet("Chapters", null, all.mapIndexed { i, c -> (clock(c.start) + "   " + c.title.ifBlank { "Chapter ${i + 1}" } + if (i == now) " ✓" else "") to { seekTo(c.start) } })
    }

    private fun clock(seconds: Double): String {
        val s = seconds.toLong()
        fun two(v: Long) = v.toString().padStart(2, '0')
        return if (s >= 3600) "${s / 3600}:${two(s / 60 % 60)}:${two(s % 60)}" else "${s / 60}:${two(s % 60)}"
    }

    private fun people() {
        val st = started ?: return
        val cast = st.watch.cast.take(12)
        fun list(seen: Map<String, String>) = sheet("Who is in it", cast.joinToString("\n") { (if (it.character.isBlank()) it.name else "${it.name} as ${it.character}") + (seen[it.personId]?.let { s -> ". $s" } ?: "") }, emptyList())
        // A title kept on this device may play with no server in reach: its people are listed at once.
        if (local != null) { list(emptyMap()); return }
        env.scope.launch {
            list(app.aurora.touch.title.seenLines(cast, st.watch) { id -> env.catalog.query(app.aurora.silo.CatalogQuery(personId = id, sort = "release_date", limit = 60, skipTotal = true)).items })
        }
    }

    private fun sleepLeft(): String? = sleepTick?.let { if (it == END) "at the end" else SleepTimer.label((it - ticks) * TICK_MS) }

    private fun sleepSheet() = sheet("Sleep timer", "The picture dims, then playback stops. Your place is saved.", buildList {
        if (sleepTick != null) add("Off" to { sleepTick = null; fade?.alpha = 0.0 })
        add((if (started?.watch?.isEpisode == true) "At the end of this episode" else "At the end of this film") to { sleepTick = END; nextShown = false; countLeft = null; refresh() })
        SleepTimer.minutes.forEach { m -> add("$m minutes" to { sleepTick = ticks + m * 60; fade?.alpha = 0.0 }) }
    })

    private fun watchSleep() {
        val at = sleepTick ?: return
        if (at == END) return
        val left = (at - ticks) * TICK_MS
        if (left > 0) { fade?.alpha = SleepTimer.dim(left) * 0.85; return }
        sleepTick = null
        asleep()
    }

    /** Stops the film, keeps the place and says so. The screen goes dark by itself once nothing plays. */
    private fun asleep() {
        player?.pause()
        note()
        val vc = screen ?: return
        val a = UIAlertController.alertControllerWithTitle("Sleep timer: playback stopped", "Your place is saved.", UIAlertControllerStyleAlert)
        a.addAction(UIAlertAction.actionWithTitle("Keep watching", UIAlertActionStyleDefault) { _ -> fade?.alpha = 0.0; if (over) next?.let { goOn(it) } ?: ended() else player?.play() })
        a.addAction(UIAlertAction.actionWithTitle("Close", UIAlertActionStyleCancel) { _ -> close() })
        vc.presentViewController(a, animated = true, completion = null)
    }

    private fun timing() {
        val s = subtitles ?: return
        sheet("Subtitle timing", SubtitleDelay.text(s.delayMs), SubtitleDelay.steps.map { by -> SubtitleDelay.stepLabel(by) to { late(SubtitleDelay.step(s.delayMs, by)); timing() } } +
            if (s.delayMs != 0) listOf("Back to original timing" to { late(0) }) else emptyList())
    }

    /** The subtitles of the stream that Apple's player shows now, or null when none are on. */
    private fun streamLines(): AVMediaSelectionOption? {
        val item = player?.currentItem ?: return null
        val group = AVMediaCharacteristicLegible?.let { item.asset.mediaSelectionGroupForMediaCharacteristic(it) } ?: return null
        return item.currentMediaSelection.selectedMediaOptionInMediaSelectionGroup(group)
    }

    /** Nothing plays: Apple's controls stay up then, and ours with them. */
    private fun resting(): Boolean = player?.timeControlStatus == AVPlayerTimeControlStatusPaused

    private fun late(ms: Int) {
        subtitles?.delayMs = ms
        subtitles?.onStream(player?.currentItem.takeIf { local == null || subtitles?.on == null })
        started?.let { delays[fileKey(it)] = ms }
    }

    private fun sizes() = sheet("Subtitle size", null, SUB_SIZES.map { v -> (subSizeWord(v) + if (v == Prefs.subSize) " ✓" else "") to { Prefs.chooseSubSize(v); subtitles?.dress(); subtitles?.onStream(player?.currentItem); Unit } })

    private fun card(axis: Long, views: List<UIView>): UIStackView = UIStackView(arrangedSubviews = views).apply {
        this.axis = axis
        spacing = 10.0
        layoutMarginsRelativeArrangement = true
        directionalLayoutMargins = NSDirectionalEdgeInsetsMake(14.0, 16.0, 14.0, 16.0)
        backgroundColor = UIColor.colorWithWhite(0.08, alpha = 0.92)
        layer.cornerRadius = 14.0
        translatesAutoresizingMaskIntoConstraints = false
        hidden = true
    }

    /** Brings the overlay in line with the state. */
    private fun refresh() {
        val seg = skipSeg
        val n = next
        val showCard = n != null && nextShown && !nextDismissed
        // The card stands in the same corner and offers more than a skip of the credits.
        skipButton?.hidden = seg == null || showCard
        seg?.let { retitle(skipButton, PlayMarks.label(it.kind)) }
        val u = undoSeg
        undoRow?.hidden = u == null || cameFrom != null
        cameButton?.hidden = cameFrom == null
        subtitles?.follows = started?.watch?.let { it.isEpisode && it.seriesId != null } == true
        // An intro often follows the recap at once, so the note stands above the place of the Skip button from the start: it must not move away under a finger. Above the card too. Off first, for they rule each other out.
        val on = if (showCard) undoTop else undoHigh
        listOf(undoHigh, undoTop).forEach { if (it !== on) it?.active = false }
        on?.active = true
        u?.let { undoLabel?.text = PlayMarks.skippedLabel(it.kind); retitle(undoButton, PlayMarks.undoLabel(it.kind)) }
        nextCard?.hidden = !showCard
        if (showCard && n != null) {
            nextHead?.text = countLeft?.let { "Next episode in $it" } ?: "Up next"
            nextName?.text = heading(n)
            retitle(nextClose, if (over) "Close" else EpisodeEnd.CREDITS)
            // Side by side the two need more than a phone held upright is wide.
            nextButtons?.axis = if (screen?.view?.bounds?.useContents { size.width }.let { it != null && it < 440.0 }) UILayoutConstraintAxisVertical else UILayoutConstraintAxisHorizontal
        }
    }

    /** Says in its heading what happened, and [again] mends that and nothing else. */
    private fun problem(message: String, head: String = CANNOT, again: () -> Unit = ::retry) {
        spinner?.stopAnimating()
        val vc = screen ?: return
        dismissAlert()
        val a = UIAlertController.alertControllerWithTitle(head, message, UIAlertControllerStyleAlert)
        a.addAction(UIAlertAction.actionWithTitle("Try again", UIAlertActionStyleDefault) { _ -> alert = null; alertMessage = null; again() })
        a.addAction(UIAlertAction.actionWithTitle("Close", UIAlertActionStyleCancel) { _ -> alert = null; alertMessage = null; close() })
        alert = a; alertMessage = message
        vc.presentViewController(a, animated = true, completion = null)
    }

    private fun close() {
        screen?.dismissViewControllerAnimated(true, completion = null)
    }

    /** Tells Silo the stream is over, even once the screen is gone. The account's stream count depends on it. */
    private suspend fun closeSession() {
        if (local != null) { note(last = true); local = null }
        val s = session ?: return
        session = null
        if (!s.isStarted) return
        val at = position()
        val paused = !playing()
        withTimeoutOrNull(3_000) { runCatching { s.stop(at, paused) } }
    }

    private fun finish() {
        lamps.stop(started?.watch, lastRequest?.incognito == true)
        note(last = true)
        local = null; picked = null
        soundWish = null; soundOf = null; soundSeen = null; delays.clear(); qualityWish = null
        subtitles?.close(); subtitles = null
        val s = session
        session = null
        val at = position()
        player?.pause()
        endObserver?.let { NSNotificationCenter.defaultCenter.removeObserver(it) }
        endObserver = null
        awayObserver?.let { NSNotificationCenter.defaultCenter.removeObserver(it) }
        awayObserver = null
        backObserver?.let { NSNotificationCenter.defaultCenter.removeObserver(it) }
        backObserver = null
        parked = null
        screen?.player = null
        screen = null
        player = null
        spinner = null
        started = null; optionsButton = null; sleepTick = null; fade = null
        watch = null
        alert = null; alertMessage = null; loaded = null
        marks = null
        corner = null; inCorner = false; playedAway = false; leftAt = null; nextButton = null; cameButton = null; cameFrom = null; cameUntil = null
        skipButton = null; undoRow = null; undoLabel = null; undoButton = null
        nextCard = null; nextHead = null; nextName = null; nextClose = null; nextButtons = null; undoTop = null
        env.scope.launch {
            if (s != null && s.isStarted) withTimeoutOrNull(5_000) { runCatching { s.stop(at, true) } }
            env.playbackEnded()
        }
    }

    /** The words over the picture: the series and episode for an episode, else the title. */
    private fun heading(watch: Item): String =
        if (watch.isEpisode) listOfNotNull(watch.seriesTitle, watch.episodeLabel, watch.title.takeIf { it.isNotBlank() }).joinToString("  ·  ")
        else watch.title
}

/** Hears when the film moves into a corner of the screen and out of it. The player stays open behind it. */
private class Corner(private val onChange: (Boolean) -> Unit) : NSObject(), AVPlayerViewControllerDelegateProtocol {
    override fun playerViewControllerWillStartPictureInPicture(playerViewController: AVPlayerViewController) = onChange(true)
    override fun playerViewControllerDidStopPictureInPicture(playerViewController: AVPlayerViewController) = onChange(false)
    override fun playerViewController(playerViewController: AVPlayerViewController, failedToStartPictureInPictureWithError: NSError) = onChange(false)
    override fun playerViewControllerShouldAutomaticallyDismissAtPictureInPictureStart(playerViewController: AVPlayerViewController): Boolean = false
}
