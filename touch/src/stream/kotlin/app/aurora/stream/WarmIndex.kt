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
 * later finds both on this device. No player and no decoder runs here, and nothing of the film itself is fetched.
 */
@OptIn(UnstableApi::class)
class WarmIndex(private val context: Context, private val shelf: IndexShelf, private val net: DataSource.Factory, private val say: (String) -> Unit = {}) {
    /** True when the index of the file named [key] stands on the shelf afterwards. A file that does not read is no fault here. */
    suspend fun read(uri: Uri, key: String): Boolean = withContext(Dispatchers.IO) {
        if (shelf.read(key) != null) return@withContext true
        val film = KeptFilm(shelf, say) { it() }
        film.begin(uri, key, 0)
        val source = DefaultMediaSourceFactory(context).setDataSourceFactory(ChunkedSource.Factory(KeptSource.Factory(net, film)))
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
