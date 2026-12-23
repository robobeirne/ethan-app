package app.aurora.silo.offline

import app.aurora.silo.SiloRequest
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.io.files.Path

/** A part of a download's file: the bytes from [from] up to, and not including, [until]. No end means all the rest. */
data class Piece(val key: String, val from: Long, val until: Long?, val wifiOnly: Boolean)

/** How the trip of a [Piece] ended. Code 0: the system gave up, or somebody took the piece back. */
class Landing(val piece: Piece, val code: Int, val tag: String? = null, val total: Long? = null, val body: String = "")

/**
 * A system that moves files by itself, with the app out of sight or closed. iOS works this way: the
 * app hands requests over while it is in view, and hears how they ended when it next runs.
 *
 * A file goes over in pieces. A piece carries the sign-in of the moment it was handed over and cannot
 * renew it, and one stopped half way is lost. In pieces, a night's download loses one of them and not
 * the film. All of them go over at once: iOS makes an app that asks again from out of sight wait.
 */
interface Carrier {
    /** The pieces on their way, among them those handed over before the app last ended. */
    suspend fun moving(): Set<Piece>

    /** Takes [piece] on. Its bytes land in [to], whole or not at all, and [landings] says so afterwards. */
    fun carry(piece: Piece, request: SiloRequest, to: Path)

    /** Takes a title's pieces back. None of them lands after this returns, and none is reported. */
    suspend fun stop(key: String)

    val landings: Channel<Landing>

    /** Bytes of each moving piece that have come over so far. */
    val counts: StateFlow<Map<Piece, Long>>

    companion object {
        const val SMALLEST = 128_000_000L
        const val LARGEST = 1_000_000_000L

        /** About 32 pieces a film, none so small that the system is busy starting them. */
        fun pieceOf(whole: Long): Long = (whole / 32).coerceIn(SMALLEST, LARGEST)
    }
}
