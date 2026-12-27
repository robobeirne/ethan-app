package app.aurora.stream

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener

/**
 * Hands the player small reads out of memory, and asks the network in larger ones.
 *
 * Before the first picture the player reads the film's index, which says where each second stands in the file. It
 * reads that almost byte by byte: about two million reads for the 3 MB index of a film. Each of them went through
 * the network library and through the app's own speed meter, which reads the clock and takes a lock every time.
 * Here one read of the network, metered once, answers thousands of them.
 *
 * A read never waits for a full chunk: what the network has is handed on at once, so a picture is not held back.
 */
@OptIn(UnstableApi::class)
class ChunkedSource(private val inner: DataSource, size: Int = CHUNK) : DataSource {
    private val held = ByteArray(size)
    private var at = 0
    private var end = 0

    override fun addTransferListener(transferListener: TransferListener) = inner.addTransferListener(transferListener)

    override fun open(dataSpec: DataSpec): Long {
        at = 0; end = 0
        return inner.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (at == end) {
            // A large read goes past this store: the film itself is copied once, not twice.
            if (length >= held.size) return inner.read(buffer, offset, length)
            val n = inner.read(held, 0, held.size)
            if (n == C.RESULT_END_OF_INPUT) return n
            at = 0; end = n
        }
        val n = minOf(length, end - at)
        System.arraycopy(held, at, buffer, offset, n)
        at += n
        return n
    }

    override fun getUri(): Uri? = inner.uri
    override fun getResponseHeaders(): Map<String, List<String>> = inner.responseHeaders
    override fun close() { at = 0; end = 0; inner.close() }

    class Factory(private val inner: DataSource.Factory) : DataSource.Factory {
        override fun createDataSource(): DataSource = ChunkedSource(inner.createDataSource())
    }

    companion object { const val CHUNK = 32 * 1024 }
}
