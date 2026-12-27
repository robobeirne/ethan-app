package app.aurora.stream

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener

/** What arrives, and when the last byte came. Sits under [ChunkedSource], so it is asked once per chunk and not once per byte. */
@OptIn(UnstableApi::class)
class LinkMeter(private val clock: () -> Long = android.os.SystemClock::elapsedRealtime) : TransferListener {
    private var bytes = 0L
    private var flowMs = 0L
    private var lastRead = 0L
    @Volatile private var lastByte = 0L

    override fun onTransferInitializing(source: DataSource, spec: DataSpec, isNetwork: Boolean) {}
    @Synchronized override fun onTransferStart(source: DataSource, spec: DataSpec, isNetwork: Boolean) { lastRead = 0 }
    @Synchronized override fun onBytesTransferred(source: DataSource, spec: DataSpec, isNetwork: Boolean, n: Int) {
        if (!isNetwork || n <= 0) return
        val t = clock()
        // A gap over half a second is the link idle (buffer full) or the server busy, not transfer time.
        if (lastRead > 0 && t - lastRead < 500) flowMs += t - lastRead
        bytes += n
        lastRead = t
        lastByte = t
    }
    @Synchronized override fun onTransferEnd(source: DataSource, spec: DataSpec, isNetwork: Boolean) { lastRead = 0 }

    /** A new film: what arrived for the one before says nothing about this one. */
    @Synchronized fun reset() { bytes = 0; flowMs = 0; lastRead = 0; lastByte = 0 }

    fun msSinceLastByte(): Long? = lastByte.takeIf { it > 0 }?.let { clock() - it }

    /** Bits per millisecond is kbps. Under a second of flow, or under 100 kbps, is no reading. */
    @Synchronized fun kbps(): Int? = if (flowMs < 1000) null else (bytes * 8 / flowMs).toInt().takeIf { it >= 100 }
}
