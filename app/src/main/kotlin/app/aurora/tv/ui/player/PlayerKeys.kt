package app.aurora.tv.ui.player

import android.view.KeyEvent as AKey
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import app.aurora.tv.ui.components.Toast
import app.aurora.silo.lounge.SleepTimer
import app.aurora.silo.lounge.SpeedBook

/** One key of the remote, before anything on the page sees it. True when it is spent. */
internal fun PlayerModel.key(ev: androidx.compose.ui.input.key.KeyEvent): Boolean {
    val code = ev.key.nativeKeyCode
    // A key on the remote is the viewer here: a play from outside goes ahead again.
    PlayGate.open()
    // A jump through the server is opening: more presses move where it lands. OK repeats the jump button pressed.
    val heading = seekingTo
    if (phase == Phase.Loading && heading != null && waited < OpeningWait.OFFER_MS) {
        val step = when (code) {
            AKey.KEYCODE_MEDIA_FAST_FORWARD -> graph.features.skipForwardSeconds.toDouble()
            AKey.KEYCODE_MEDIA_REWIND -> -graph.features.skipBackSeconds.toDouble()
            AKey.KEYCODE_DPAD_RIGHT -> graph.features.skipForwardSeconds.toDouble()
            AKey.KEYCODE_DPAD_LEFT -> -graph.features.skipBackSeconds.toDouble()
            AKey.KEYCODE_DPAD_CENTER, AKey.KEYCODE_ENTER, AKey.KEYCODE_NUMPAD_ENTER -> lastJump
            else -> null
        }
        if (step != null) {
            if (ev.type == KeyEventType.KeyDown) seekingTo = SeekQueue.add(heading, step, srcDuration())
            return true
        }
    }
    // One Back closes a panel, wherever focus sits inside it. The subtitle search steps back through its own pages.
    if (code == AKey.KEYCODE_BACK && phase == Phase.Playing && panel != Panel.None && panel != Panel.FindSubs && breakLeft == null) {
        if (ev.type == KeyEventType.KeyUp) { if (panel == Panel.Chapters) closeStrip() else if (panel == Panel.Audio && lookList != null) lookList = null else closePanel() }
        return true
    }
    // OK let go on a clean screen: a short press pauses, and a hold hands the film back at the speed it had.
    if (ev.type == KeyEventType.KeyUp && okDown && (code == AKey.KEYCODE_DPAD_CENTER || code == AKey.KEYCODE_ENTER || code == AKey.KEYCODE_NUMPAD_ENTER)) {
        val before = heldFrom
        val held = okHeld
        okDown = false; okHeld = false; heldFrom = null
        if (before != null) engine?.changeSpeed(before)
        else if (!held && phase == Phase.Playing) { togglePause(); showControls() }
        return true
    }
    if (ev.type != KeyEventType.KeyDown) return false
    // A press while the sleep timer dims the picture means someone is still up.
    if (sleepLeft?.let { it < SleepTimer.FADE_SECONDS * 1000L } == true) {
        sleepChoice = 15; sleepAt = System.currentTimeMillis() + 15 * 60_000L
        Toast.show("Still watching. The sleep timer has 15 more minutes.")
        return true
    }
    val onPausedPage = pausedInfo
    touch()
    // During an intermission the remote works the curtain's two buttons; Play ends the break.
    if (breakLeft != null) return when (code) {
        AKey.KEYCODE_MEDIA_PLAY_PAUSE, AKey.KEYCODE_MEDIA_PLAY -> { endBreak(); true }
        AKey.KEYCODE_MEDIA_FAST_FORWARD, AKey.KEYCODE_MEDIA_REWIND, AKey.KEYCODE_MEDIA_PAUSE -> true
        else -> false
    }
    // The chapters stand over the foot of the picture: Down puts them away, Up is where you are.
    if (panel == Panel.Chapters && phase == Phase.Playing && (code == AKey.KEYCODE_DPAD_DOWN || code == AKey.KEYCODE_DPAD_UP)) {
        if (code == AKey.KEYCODE_DPAD_DOWN && ev.nativeKeyEvent.repeatCount == 0) closeStrip()
        return true
    }
    val clear = phase == Phase.Playing && panel == Panel.None
    // A sheet gives way to a key which means something else. Work in hand (a search, a timing, a report) keeps the screen.
    val yields = phase == Phase.Playing && panel != Panel.FindSubs && panel != Panel.SubTiming && panel != Panel.Report && panel != Panel.Quotes
    fun sheet(p: Panel) { if (panel == p) closePanel() else { if (panel == Panel.None) overPicture = !controls && !postPlay; lookList = null; quiet = false; panel = p } }
    // On the way back to where a jump left from, the arrows go on jumping, and Down goes to the line.
    if (clear && controls && waitHeld && jumpedFrom != null) when (code) {
        AKey.KEYCODE_DPAD_LEFT, AKey.KEYCODE_DPAD_RIGHT -> {
            scrubSec = (srcPos() + scrubStep(0, code == AKey.KEYCODE_DPAD_RIGHT, graph.features.skipBackSeconds.toDouble(), graph.features.skipForwardSeconds.toDouble())).coerceIn(0.0, srcDuration())
            scrubFocus.requestFocus(); return true
        }
        AKey.KEYCODE_DPAD_DOWN -> { scrubFocus.requestFocus(); return true }
    }
    return when (code) {
        // Sound and subtitles, from the film or from its bar, and away again. Never anything else in a film.
        AKey.KEYCODE_MENU -> if ((clear && !postPlay) || (yields && panel == Panel.Audio)) {
            if (ev.nativeKeyEvent.repeatCount == 0) { if (hasTracks) sheet(Panel.Audio) else if (!controls) showControls() else Toast.show("This title has one sound track and no subtitles.") }
            true
        } else false
        // Remotes with their own keys for these: subtitles, stream details, the next and last thing.
        AKey.KEYCODE_CAPTIONS -> { if (yields && ev.nativeKeyEvent.repeatCount == 0) { if (hasTracks) sheet(Panel.Audio) else Toast.show("This title has one sound track and no subtitles.") }; true }
        AKey.KEYCODE_INFO -> { if (yields && ev.nativeKeyEvent.repeatCount == 0) sheet(Panel.Speed); true }
        AKey.KEYCODE_CHANNEL_UP, AKey.KEYCODE_PAGE_UP -> if (clear && channelId != null) { surf(true); true } else false
        AKey.KEYCODE_CHANNEL_DOWN, AKey.KEYCODE_PAGE_DOWN -> if (clear && channelId != null) { surf(false); true } else false
        AKey.KEYCODE_MEDIA_NEXT -> { if (yields) { if (channelId != null) { panel = Panel.None; surf(true) } else if (next != null) { panel = Panel.None; playNext(false) } else Toast.show("Nothing follows this ${if (watch?.isEpisode == true) "episode" else "film"}.") }; true }
        AKey.KEYCODE_MEDIA_PREVIOUS -> { if (clear) { if (channelId != null) surf(false) else previousPressed() }; true }
        AKey.KEYCODE_MEDIA_STOP -> { nav.back(); true }
        // Play plays, Pause pauses, and the key which is both does the other.
        AKey.KEYCODE_MEDIA_PLAY_PAUSE, AKey.KEYCODE_MEDIA_PLAY, AKey.KEYCODE_MEDIA_PAUSE -> {
            val parked = phase as? Phase.Parked
            if (parked != null && code != AKey.KEYCODE_MEDIA_PAUSE) carryOn(parked.at)
            // Over, with the next one on its card: Play plays that.
            else if (lastFrame && clear) { if (code != AKey.KEYCODE_MEDIA_PAUSE) playNext(false) }
            else if (phase == Phase.Playing) {
                val runs = engine?.let { it.playing || it.waiting } == true
                if (code == AKey.KEYCODE_MEDIA_PLAY_PAUSE || runs == (code == AKey.KEYCODE_MEDIA_PAUSE)) togglePause()
                if (!controls && panel == Panel.None) showControls()
            }
            true
        }
        // No seeking while the stream loads: a hidden seek would land later. A sheet or the next one's card gives way to it.
        AKey.KEYCODE_MEDIA_FAST_FORWARD, AKey.KEYCODE_MEDIA_REWIND -> if (!yields || engine == null || srcDuration() <= 0) true else {
            panel = Panel.None; lookList = null
            if (postPlay) { postPlayDismissed = true; noCount = true; lastFrame = false }
            // Silo's rewind and fast-forward intervals, 10 and 30 seconds unless the profile changed them.
            val step = if (code == AKey.KEYCODE_MEDIA_FAST_FORWARD) graph.features.skipForwardSeconds.toDouble() else -graph.features.skipBackSeconds.toDouble()
            scrubSec = ((scrubSec ?: srcPos()) + step).coerceIn(0.0, srcDuration()); showControls(focusScrub = true); true
        }
        // A panel owns the arrows and OK while it is open, however it was opened: the Info and
        // subtitles keys open one over a clean screen, with the controls still hidden.
        // A buffering note takes the Menu key and no other: OK, the arrows and Back keep their meaning.
        else -> if (!controls && phase == Phase.Playing && !postPlay && panel == Panel.None) {
            when (code) {
                AKey.KEYCODE_DPAD_LEFT, AKey.KEYCODE_DPAD_RIGHT -> {
                    // Netflix-style: left or right from a clean screen starts scrubbing.
                    scrubSec = (srcPos() + scrubStep(0, code == AKey.KEYCODE_DPAD_RIGHT, graph.features.skipBackSeconds.toDouble(), graph.features.skipForwardSeconds.toDouble())).coerceIn(0.0, srcDuration())
                    showControls(focusScrub = true); true
                }
                AKey.KEYCODE_DPAD_CENTER, AKey.KEYCODE_ENTER, AKey.KEYCODE_NUMPAD_ENTER -> {
                    if (waitHeld || takesOk) false else {
                        if (ev.nativeKeyEvent.repeatCount == 0) okDown = true
                        else if (okDown && !okHeld) {
                            okHeld = true
                            val en = engine
                            when {
                                en == null || !en.playing -> Unit
                                en.speedLocked -> if (!lockTold) { lockTold = true; Toast.show(SPEED_LOCKED_SHORT) }
                                else -> { heldFrom = en.speed; en.changeSpeed(SpeedBook.HOLD); KeyTip.known(context, KeyTip.Hold) }
                            }
                        }
                        true
                    }
                }
                // Up: the button which waits over the film, else the chapters, while the film plays on. Skip intro does not stand in the way.
                AKey.KEYCODE_DPAD_UP -> when {
                    waitHeld -> false
                    waits != null -> { waits?.requestFocus(); true }
                    stops.any -> { openStrip(); true }
                    else -> { showControls(); true }
                }
                // Down brings the controls, whatever else stands on the picture.
                // From the paused page it goes to the faces themselves, as the line there says.
                AKey.KEYCODE_DPAD_DOWN -> { if (onPausedPage && moreCast.isNotEmpty()) { controls = true; MoreHint.known(context); panel = Panel.More; touch() } else showControls(); true }
                else -> false
            }
        } else false
    }
}
