package app.aurora.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.touch.Art
import app.aurora.touch.Thumb
import app.aurora.touch.design.G
import app.aurora.touch.design.Icons
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.thumbOf

/** The end of a film, or of a series' last episode: what it was, what its saga goes on with, and titles like it. */
internal data class Finale(val title: String, val rating: Int?, val rates: Boolean = true, val next: Item? = null, val more: List<Item> = emptyList())

/** The page after the last picture. Nothing starts by itself here. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EndPage(end: Finale, image: (String?) -> String?, onPlay: (Item) -> Unit, onRate: (Thumb?) -> Unit, onClose: () -> Unit) = BoxWithConstraints(
    // Taps beside the buttons end here: the player under it has nothing left to do.
    Modifier.fillMaxSize().background(G.ground).clickable(remember { MutableInteractionSource() }, null) {}.safeDrawingPadding(),
) {
    val side = maxWidth > maxHeight && maxWidth >= 600.dp
    val picks = listOfNotNull(end.next) + end.more
    val words: @Composable (Modifier) -> Unit = { m ->
        Column(m) {
            T("You watched", Type.meta, color = G.inkDim)
            T(end.title, Type.headline, Modifier.semantics { heading() }, color = G.ink, maxLines = 3)
            if (end.rates) {
                Spacer(Modifier.height(20.dp))
                T("How was it?", Type.label, color = G.inkDim)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val now = thumbOf(end.rating)
                    Thumb.entries.forEach { t ->
                        val on = t == now
                        Box(Modifier.size(56.dp).clip(CircleShape).background(if (on) G.ink else G.fill(0.12f)).clickable(role = Role.RadioButton) { onRate(if (on) null else t) }.semantics { contentDescription = t.label; selected = on }, contentAlignment = Alignment.Center) {
                            Icon(when (t) { Thumb.Down -> Icons.thumbDown; Thumb.Up -> Icons.thumbUp; Thumb.Love -> Icons.heart }, null, Modifier.size(26.dp), tint = if (on) G.ground else G.ink)
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            PillButton("Close", Icons.close, onClick = onClose)
        }
    }
    val row: @Composable (Item, String?) -> Unit = { i, why ->
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(G.rCard)).clickable(role = Role.Button, onClickLabel = "Play") { onPlay(i) }.semantics(mergeDescendants = true) { contentDescription = listOfNotNull(why, i.title, i.year?.toString()).joinToString(", ") }.heightIn(min = 72.dp).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.width(128.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(G.rCard)), contentAlignment = Alignment.Center) {
                Art(image(i.backdropUrl ?: i.posterUrl), i.title, Modifier.fillMaxSize())
                Box(Modifier.size(32.dp).clip(CircleShape).background(Color(0x99000000)), contentAlignment = Alignment.Center) { Icon(Icons.play, null, Modifier.size(18.dp), tint = Color.White) }
            }
            Column(Modifier.weight(1f)) {
                why?.let { T(it, Type.caption, color = G.lit(G.accent), maxLines = 1) }
                T(i.title, Type.title, color = G.ink, maxLines = 2)
                T(listOfNotNull(i.year?.toString(), i.genres.firstOrNull()).joinToString("  ·  "), Type.caption, color = G.inkDim, maxLines = 1)
            }
        }
    }
    val list: @Composable (Modifier) -> Unit = { m ->
        Column(m) {
            end.next?.let { row(it, "Next in the series of films") }
            if (end.more.isNotEmpty()) T("More like this", Type.label, Modifier.padding(top = if (end.next != null) 12.dp else 0.dp, bottom = 4.dp).semantics { heading() }, color = G.inkDim)
            end.more.forEach { row(it, null) }
        }
    }
    if (side) Row(Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(32.dp), verticalAlignment = Alignment.CenterVertically) {
        words(Modifier.weight(1f).rolls())
        if (picks.isNotEmpty()) list(Modifier.weight(1f).rolls())
    } else Column(Modifier.fillMaxSize().rolls().padding(horizontal = EDGE, vertical = 24.dp)) {
        words(Modifier.fillMaxWidth())
        Spacer(Modifier.height(28.dp))
        list(Modifier.widthIn(max = 560.dp).fillMaxWidth())
    }
}
