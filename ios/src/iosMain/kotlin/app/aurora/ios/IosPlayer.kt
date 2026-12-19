@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package app.aurora.ios

import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.silo.PlaybackSession
import app.aurora.silo.PlaybackUnavailable
import app.aurora.silo.ReportOutcome
import app.aurora.silo.StartedPlayback
import app.aurora.touch.failureText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.setActive
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerItem
import platform.AVFoundation.AVPlayerItemDidPlayToEndTimeNotification
import platform.AVFoundation.AVPlayerItemStatusFailed
import platform.AVFoundation.AVPlayerItemStatusReadyToPlay
import platform.AVFoundation.AVPlayerTimeControlStatusPlaying
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.currentItem
import platform.AVFoundation.currentTime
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
 * Progress reaches Silo every 10 seconds and once more when the player closes.
 */
class IosPlayer(private val env: IosEnv) {

    companion object {
        /** Seconds between progress reports, as the TV and phone apps send them. */
        const val REPORT_EVERY_MS = 10_000L
        private const val TICK_MS = 1_000L
    }

    private var screen: AVPlayerViewController? = null
    private var shown = false
    private var player: AVPlayer? = null
    private var session: PlaybackSession? = null
    private var watch: Job? = null
    private var endObserver: Any? = null
    private var spinner: UIActivityIndicatorView? = null
    private var firstFrameSent = false
    private var lastRequest: PlayRequest? = null

    fun open(title: String, req: PlayRequest) {
        val host = env.host ?: return
        if (screen != null) return // one player at a time
        AVAudioSession.sharedInstance().apply {
            setCategory(AVAudioSessionCategoryPlayback, error = null)
            setActive(true, error = null)
        }
        val vc = AVPlayerViewController()
        vc.modalPresentationStyle = UIModalPresentationFullScreen
        vc.allowsPictureInPicturePlayback = false // picture in picture comes in a later version
        vc.title = title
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
        host.presentViewController(vc, animated = true) {
            shown = true
            start(req)
            watch = env.scope.launch { tick() }
        }
    }

    /** Starts a Silo session for [req] and hands its stream to AVPlayer. */
    private fun start(req: PlayRequest) {
        lastRequest = req
        spinner?.startAnimating()
        env.scope.launch {
            closeSession()
            val profile = env.store.profile
            if (profile == null) { problem("Choose a profile first."); return@launch }
            val s = PlaybackSession(env.silo, env.silo, IosCapabilities.measure(env.version), profile)
            session = s
            try {
                load(s.start(req))
            } catch (e: PlaybackUnavailable) {
                problem(e.message ?: "This title can't play here.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                problem(failureText(e))
            }
        }
    }

    private fun load(st: StartedPlayback) {
        val url = NSURL.URLWithString(st.url) ?: run { problem("The server sent a stream address this phone can't open."); return }
        // The stream comes from the same server: sign it with a header, as the API calls are.
        val headers = mutableMapOf<Any?, Any?>()
        val token = env.store.accessToken
        val server = env.store.server?.let { NSURL.URLWithString(it) }
        if (token != null && server != null && url.host == server.host && url.port == server.port) headers["Authorization"] = "Bearer $token"
        val asset = AVURLAsset.URLAssetWithURL(url, options = mapOf<Any?, Any?>("AVURLAssetHTTPHeaderFieldsKey" to headers))
        val item = AVPlayerItem.playerItemWithAsset(asset)
        val p = player ?: AVPlayer().also { player = it }
        p.replaceCurrentItemWithPlayerItem(item)
        screen?.player = p
        screen?.title = heading(st.watch)
        if (st.playerStartSeconds > 0) p.seekToTime(CMTimeMakeWithSeconds(st.playerStartSeconds, 600))
        p.play()
        firstFrameSent = false
        endObserver?.let { NSNotificationCenter.defaultCenter.removeObserver(it) }
        endObserver = NSNotificationCenter.defaultCenter.addObserverForName(AVPlayerItemDidPlayToEndTimeNotification, item, NSOperationQueue.mainQueue) { _ -> ended() }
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
                    if (!firstFrameSent) { firstFrameSent = true; session?.let { s -> env.scope.launch { try { s.firstFrame(null) } catch (_: Exception) {} } } }
                }
                AVPlayerItemStatusFailed -> { problem("This video stopped: ${item.error?.localizedDescription ?: "the player gave no reason"}."); return }
                else -> {}
            }
            sinceReport += TICK_MS
            if (sinceReport >= REPORT_EVERY_MS) {
                sinceReport = 0
                val s = session
                if (s != null && s.isStarted && s.report(position(), !playing()) == ReportOutcome.Ended) continue
            }
        }
    }

    private fun position(): Double = player?.let { CMTimeGetSeconds(it.currentTime()) }?.takeIf { !it.isNaN() && it >= 0 } ?: 0.0
    private fun playing(): Boolean = player?.timeControlStatus == AVPlayerTimeControlStatusPlaying

    /** The end of a film closes the player; the end of an episode offers the next. */
    private fun ended() {
        val s = session ?: return
        env.scope.launch {
            val next = runCatching { s.nextEpisode() }.getOrNull()
            if (next == null) close() else offerNext(next)
        }
    }

    private fun offerNext(next: Item) {
        val vc = screen ?: return
        val words = listOfNotNull(next.episodeLabel, next.title.takeIf { it.isNotBlank() }).joinToString("  ·  ")
        val alert = UIAlertController.alertControllerWithTitle("Up next", words, UIAlertControllerStyleAlert)
        alert.addAction(UIAlertAction.actionWithTitle("Play next episode", UIAlertActionStyleDefault) { _ -> start(PlayRequest(next.id, startAt = 0.0)) })
        alert.addAction(UIAlertAction.actionWithTitle("Close", UIAlertActionStyleCancel) { _ -> close() })
        vc.presentViewController(alert, animated = true, completion = null)
    }

    private fun problem(message: String) {
        spinner?.stopAnimating()
        val vc = screen ?: return
        val alert = UIAlertController.alertControllerWithTitle("Can't play this", message, UIAlertControllerStyleAlert)
        alert.addAction(UIAlertAction.actionWithTitle("Try again", UIAlertActionStyleDefault) { _ ->
            lastRequest?.let { r -> start(r.copy(startAt = position().takeIf { it > 0 } ?: r.startAt)) }
        })
        alert.addAction(UIAlertAction.actionWithTitle("Close", UIAlertActionStyleCancel) { _ -> close() })
        vc.presentViewController(alert, animated = true, completion = null)
    }

    private fun close() {
        screen?.dismissViewControllerAnimated(true, completion = null)
    }

    /** Tells Silo the stream is over, even once the screen is gone. The account's stream count depends on it. */
    private suspend fun closeSession() {
        val s = session ?: return
        session = null
        if (!s.isStarted) return
        val at = position()
        val paused = !playing()
        withTimeoutOrNull(3_000) { runCatching { s.stop(at, paused) } }
    }

    private fun finish() {
        val s = session
        session = null
        val at = position()
        player?.pause()
        endObserver?.let { NSNotificationCenter.defaultCenter.removeObserver(it) }
        endObserver = null
        screen?.player = null
        screen = null
        player = null
        spinner = null
        watch = null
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
