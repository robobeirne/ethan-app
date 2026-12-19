package app.aurora.touch

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.aurora.touch.design.G
import app.aurora.touch.design.T
import app.aurora.touch.design.Type

/** A short line at the foot of the screen after an action: "Removed from your history". The TV's toast. */
object Notice {
    var text by mutableStateOf<String?>(null)
        private set
    private var round by mutableStateOf(0)

    fun show(line: String) { text = line; round++ }

    /** Draws the line for a few seconds. The app's root holds one. */
    @Composable
    fun Host(scope: BoxScope) = with(scope) {
        val line = text
        LaunchedEffect(round) { if (line != null) { kotlinx.coroutines.delay(2800); text = null } }
        AnimatedVisibility(line != null, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 88.dp, start = 24.dp, end = 24.dp).widthIn(max = 520.dp)
                    .background(G.surfaceHi, RoundedCornerShape(22.dp)).padding(horizontal = 18.dp, vertical = 11.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            ) { T(line ?: "", Type.label, color = G.ink) }
        }
    }
}

/** The words when a call to the server fails after a tap. */
const val NO_REACH = "Couldn't reach Silo. Try again."

const val DEMO_PLAY = "Demo titles have no video. Sign in to your server to play."

/** Opens the player, or says why the demo can't. */
fun TouchEnv.start(item: app.aurora.silo.Item, request: app.aurora.silo.PlayRequest) {
    if (demo) Notice.show(DEMO_PLAY) else play(item, request)
}
