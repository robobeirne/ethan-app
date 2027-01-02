package app.aurora.stream

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.inspector.MetadataRetriever
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads a film's beginning and its index before the film's turn has come, and puts both on the [shelf].
 *
 * That reading is most of the wait at a start: some seconds on a large file. The player which opens the film a moment
 * later finds both on this device. No player and no decoder runs here. Of a file with its index at the far end nothing
 * of the film itself is fetched ([Enough]). One with its index in front is read on until the tracks are known.
 */
@OptIn(UnstableApi::class)
class WarmIndex(private val context: Context, private val shelf: IndexShelf, private val net: DataSource.Factory, private val say: (String) -> Unit = {}) {
    /** True when the index of the file named [key] stands on the shelf afterwards. A file that does not read is no fault here. */
    suspend fun read(uri: Uri, key: String): Boolean = withContext(Dispatchers.IO) {
        if (shelf.read(key) != null) return@withContext true
        val film = KeptFilm(shelf, say) { it() }
        film.begin(uri, key, 0)
        val kept = ChunkedSource.Factory(KeptSource.Factory(net, film)); val far = java.util.concurrent.atomic.AtomicLong(0)
        val source = DefaultMediaSourceFactory(context).setDataSourceFactory { Enough(kept.createDataSource(), film, far) }
        runCatching {
            MetadataRetriever.Builder(context, MediaItem.fromUri(uri)).setMediaSourceFactory(source).build().use { r ->
                val tracks = r.retrieveTrackGroups().get(WAIT_S, TimeUnit.SECONDS)
                // Only a film: a picture and its sound. Anything else is left to the player.
                if ((0 until tracks.length).any { tracks[it].type == C.TRACK_TYPE_VIDEO }) film.shown()
            }
        }.onFailure { say("ahead: the index did not read, ${it.javaClass.simpleName}") }
        film.begin(null, null, 0)
        shelf.read(key) != null
    }

    private companion object { const val WAIT_S = 20L }
}

/**
 * Ends the reading where the reader comes back from the index at the far end of a file to the film near its beginning.
 *
 * By then it knows the tracks and has the index: all this reading is for. Left alone it reads the film from there for
 * as long as nobody closes it, and how much that is depends on the moment: bytes of the next episode, fetched during
 * the credits and thrown away. Only where the beginning has named its picture tracks, so the file is one whose tracks
 * stand before its film. [far] is the farthest place asked for so far.
 */
@OptIn(UnstableApi::class)
internal class Enough(private val inner: DataSource, private val film: KeptFilm, private val far: java.util.concurrent.atomic.AtomicLong) : DataSource {
    private var asked: Uri? = null
    private var done = false

    override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) = inner.addTransferListener(transferListener)
    override fun open(dataSpec: androidx.media3.datasource.DataSpec): Long {
        asked = dataSpec.uri
        done = dataSpec.position < far.get() && film.mine(dataSpec) && film.pictures().isNotEmpty()
        if (done) return C.LENGTH_UNSET.toLong()
        far.accumulateAndGet(dataSpec.position, ::maxOf)
        return inner.open(dataSpec)
    }
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = if (done) C.RESULT_END_OF_INPUT else inner.read(buffer, offset, length)
    override fun getUri(): Uri? = if (done) asked else inner.uri
    override fun getResponseHeaders(): Map<String, List<String>> = if (done) emptyMap() else inner.responseHeaders
    override fun close() { if (done) done = false else inner.close(); asked = null }
}
