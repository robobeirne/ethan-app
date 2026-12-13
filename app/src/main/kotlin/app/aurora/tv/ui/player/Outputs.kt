package app.aurora.tv.ui.player

import android.media.AudioDeviceInfo

/**
 * What a change of sound output means for a film that is playing.
 *
 * Android tells a player "the sound is about to come out somewhere louder" when an output goes
 * away, and Media3 answers by pausing for good. On a phone that is headphones pulled out. On a
 * Fire TV the HDMI output also goes away for a second or two whenever the TV changes mode: a
 * 24 or 25 frame film with "Match original frame rate" on, or the switch into HDR. The film then
 * loaded and sat paused until someone pressed Play.
 *
 * So the app listens itself. Headphones gone pauses at once, as before. The TV gone waits
 * [HDMI_GRACE_MS]: a mode change is back by then and the film plays on; a TV switched off is not,
 * and the film pauses.
 */
object Outputs {
    enum class Act { Nothing, PauseNow, CheckLater }

    const val HDMI_GRACE_MS = 5_000L
    const val HEADPHONES_GONE = "Paused: your headphones disconnected."
    const val TV_GONE = "Paused: the TV stopped answering."
    const val SOUND_TAKEN = "Paused: another app took the sound."

    // Hearing aids (23), Bluetooth LE headsets (26) and eARC (29) by number: their names came after API 25.
    private val PERSONAL = setOf(
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES, 22 /* USB headset */, 23, 26,
    )
    private val HDMI = setOf(AudioDeviceInfo.TYPE_HDMI, AudioDeviceInfo.TYPE_HDMI_ARC, 29)

    /** Something only the viewer hears: taking it away would put the sound on the TV's speakers. */
    fun personal(type: Int) = type in PERSONAL
    fun hdmi(type: Int) = type in HDMI

    /** Outputs of these [types] have gone. */
    fun removed(types: List<Int>): Act = when {
        types.any(::personal) -> Act.PauseNow
        types.any(::hdmi) -> Act.CheckLater
        else -> Act.Nothing
    }

    /** [HDMI_GRACE_MS] after the TV went: true when no HDMI output is among those [present], so nobody is watching. */
    fun tvStillGone(present: List<Int>): Boolean = present.none(::hdmi)
}

/**
 * The app went to the background and came back. Away for longer than a glance, the film waits
 * paused at the same second. Away for under [GLANCE_MS] while it was playing or loading, it plays on:
 * that is a system dialog or the TV changing mode, not someone leaving.
 */
object Away {
    const val GLANCE_MS = 4_000L
    fun playsOn(wasPlaying: Boolean, awayMs: Long): Boolean = wasPlaying && awayMs in 0 until GLANCE_MS
}
