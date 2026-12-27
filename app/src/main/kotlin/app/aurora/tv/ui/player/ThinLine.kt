package app.aurora.tv.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import app.aurora.silo.DeviceProfile
import app.aurora.silo.Item
import app.aurora.silo.Version
import app.aurora.silo.lounge.VersionPick
import app.aurora.silo.speedText
import app.aurora.silo.versionToPlay
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.screens.versionLabel

/** A title whose best file needs more than the line brings, with a lighter file of it beside. */
internal class ThinLine(val best: Version, val lighter: Version, val lineKbps: Int, val bestKbps: Int) {
    /** Whether the lighter file runs without a stop, or only stops less often. */
    val carried: Boolean get() = VersionPick.carries(lineKbps, lighter) == true
    /** "Play 1080p" and "Play 4K anyway". Two files which read alike are told apart by what they need. */
    val words: Pair<String, String> get() {
        val a = versionLabel(lighter, short = true); val b = versionLabel(best, short = true)
        return if (a != b) "Play $a" to "Play $b anyway" else "Play the lighter file" to "Play the best file anyway"
    }

    companion object {
        /** Null when the line carries the best file, when nobody knows what it brings, or when there is no lighter file. */
        fun of(i: Item, device: DeviceProfile, quality: String?, prefer: String, lineKbps: Int?): ThinLine? {
            if (lineKbps == null || i.versions.size < 2) return null
            val best = i.versionToPlay(null, device, quality, prefer) ?: return null
            val light = i.versionToPlay(null, device, quality, prefer, lineKbps) ?: return null
            return if (light.fileId == best.fileId) null else ThinLine(best, light, lineKbps, VersionPick.needs(best) ?: return null)
        }
    }
}

/** Asked once. The answer holds for every film, and Settings changes it. */
@Composable
internal fun ThinLinePage(w: Item?, between: ThinLine, onAnswer: (String) -> Unit, onBack: () -> Unit) {
    val fr = remember { FocusRequester() }
    val (lighter, best) = between.words
    FilmPage(w, "The best file needs ${speedText(between.bestKbps)}. Your connection brings ${speedText(between.lineKbps)}.",
        detail = (if (between.carried) "It would stop to load. The lighter file plays through." else "Both stop to load at times, the lighter file less often.") +
            " Your answer holds for every film. Change it in Settings, under “When the line is too slow”.") {
        WaysOn(listOf(WayOn(lighter) { onAnswer(VersionPick.LIGHTER) }, WayOn(best) { onAnswer(VersionPick.ANYWAY) }), fr)
    }
    LaunchedEffect(Unit) { fr.focusSoon() }
    BackHandler(onBack = onBack)
}
