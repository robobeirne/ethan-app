package app.aurora.stream

import android.content.Context
import android.util.Pair
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.TrackGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.trackselection.ExoTrackSelection

/**
 * Takes the wanted sound track at once.
 *
 * Which tracks a film has is known only after its beginning is read. The app then asked for its track, and by then the
 * player had started with the file's first one: two decoders and two sound outputs opened for one film, one after the
 * other. Here the choice is made in the same moment the player learns the tracks.
 */
@OptIn(UnstableApi::class)
class FirstSound(context: Context) : DefaultTrackSelector(context) {
    /** Gets the film's sound tracks in the file's own order and names one, or null to leave the choice to the player. */
    @Volatile var choose: ((List<Format>) -> Int?)? = null

    private class Place(val group: TrackGroup, val renderer: Int, val plays: Boolean)

    override fun selectAudioTrack(
        mappedTrackInfo: MappedTrackInfo, rendererFormatSupports: Array<out Array<IntArray>>, rendererMixedMimeTypeAdaptationSupports: IntArray, params: Parameters,
    ): Pair<ExoTrackSelection.Definition, Int>? = wanted(mappedTrackInfo, rendererFormatSupports)
        ?: super.selectAudioTrack(mappedTrackInfo, rendererFormatSupports, rendererMixedMimeTypeAdaptationSupports, params)

    private fun wanted(info: MappedTrackInfo, supports: Array<out Array<IntArray>>): Pair<ExoTrackSelection.Definition, Int>? {
        val pick = choose ?: return null
        val all = ArrayList<Place>()
        for (r in 0 until info.rendererCount) if (info.getRendererType(r) == C.TRACK_TYPE_AUDIO) {
            val groups = info.getTrackGroups(r)
            for (g in 0 until groups.length) all += Place(groups[g], r, isSupported(supports[r][g][0], false))
        }
        // A track no decoder here plays still has its place in the file, and counts.
        info.unmappedTrackGroups.let { groups -> for (g in 0 until groups.length) if (groups[g].type == C.TRACK_TYPE_AUDIO) all += Place(groups[g], -1, false) }
        val places = all.map { p -> p.group.id.substringAfterLast(':').toIntOrNull() ?: return null }
        if (places.toSet().size != places.size) return null
        val filed = all.indices.sortedBy { places[it] }.map { all[it] }
        val at = filed.getOrNull(pick(filed.map { it.group.getFormat(0) }) ?: return null)?.takeIf { it.plays } ?: return null
        return Pair(ExoTrackSelection.Definition(at.group, 0), at.renderer)
    }
}
