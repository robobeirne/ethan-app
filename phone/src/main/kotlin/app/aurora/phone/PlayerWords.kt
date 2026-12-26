package app.aurora.phone

import androidx.media3.common.PlaybackException

/** What the player says when a film stops, in words anyone knows, and the name Silo has for the same fault. */
object PlayerWords {
    /** [device] is "phone" or "tablet"; an [episode] is no film. */
    fun stopped(code: Int, device: String = "phone", episode: Boolean = false): String = when (code) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "The connection to your server dropped. Your place is kept."
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "Your server stopped sending this ${if (episode) "episode" else "film"}."
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "The file of this ${if (episode) "episode" else "film"} is gone."
        in 5000..5999 -> "This $device can't play the sound of this version."
        in 3000..3999, in 4000..4999 -> "This $device can't play this version."
        else -> "Playback stopped. Your place is kept."
    }

    /** The line to the server went, and nothing else is wrong: the film can go on by itself once it is back. */
    fun lineGone(code: Int): Boolean = code in PlaybackException.ERROR_CODE_IO_UNSPECIFIED..PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT

    fun goesOn(episode: Boolean = false): String = "The connection is gone. The ${if (episode) "episode" else "film"} goes on by itself when it is back."

    /** The kind of fault Silo looks for another route after. Null when the line dropped: that needs no other route. */
    fun kind(code: Int): String? = when (code) {
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "stream_http_error"
        in 2000..2999 -> null
        in 3000..3999 -> "container_error"
        in 5000..5999 -> "audio_renderer_error"
        in 4000..4999 -> "decoder_error"
        else -> null
    }
}
