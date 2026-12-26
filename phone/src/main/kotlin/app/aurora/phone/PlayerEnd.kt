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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import app.aurora.silo.Item
import app.aurora.touch.Art
import app.aurora.touch.Thumb
import app.aurora.touch.design.G
import app.aurora.touch.design.Icons
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.thumbOf

/** The end of a film, or of a series' last episode: what it was, its [picture], what its saga goes on with, and titles like it. */
internal data class Finale(val title: String, val rating: Int?, val rates: Boolean = true, val next: Item? = null, val more: List<Item> = emptyList(), val picture: String? = null, /** The film's own lettering, where the server has it. */ val logo: String? = null)

/** What a pick on the end page can do: play, open its own page, go on My List. */
internal class EndPicks(val play: (Item) -> Unit = {}, val open: (Item) -> Unit = {}, val listed: (Item) -> Boolean = { false }, val list: (Item, Boolean) -> Unit = { _, _ -> })

private val Thumb.word get() = when (this) { Thumb.Down -> "Not for me"; Thumb.Up -> "Like"; Thumb.Love -> "Love" }

/** The page after the last picture. Nothing starts by itself here. The film's own picture stays, and one button is filled. */
@Composable
internal fun EndPage(end: Finale, image: (String?) -> String?, picks: EndPicks, onRate: (Thumb?) -> Unit, onClose: () -> Unit) = BoxWithConstraints(
    // Taps beside the buttons end here: the player under it has nothing left to do.
    Modifier.fillMaxSize().background(G.ground).clickable(remember { MutableInteractionSource() }, null) {},
) {
    val side = maxWidth > maxHeight && maxWidth >= 600.dp
    val broad = minOf(maxWidth, maxHeight) >= 600.dp
    val edge = if (broad) 32.dp else EDGE
    val tall = if (side) maxHeight else minOf(maxWidth * 9f / 16f, maxHeight * 0.46f)
    end.picture?.let { p ->
        Art(image(p), "", if (side) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(tall))
        Box(Modifier.fillMaxWidth().height(tall).background(
            if (side) Brush.horizontalGradient(listOf(G.ground.copy(alpha = 0.72f), G.ground.copy(alpha = 0.94f)))
            else Brush.verticalGradient(0f to G.ground.copy(alpha = 0.10f), 0.45f to G.ground.copy(alpha = 0.55f), 1f to G.ground),
        ))
    }
    val words: @Composable (Modifier) -> Unit = { m ->
        Column(m) {
            T("You watched", if (broad) Type.title else Type.meta, color = G.ink)
            app.aurora.touch.design.FilmName(Item("", "movie", end.title, logoUrl = end.logo), end.title, image, if (broad) Type.display else Type.page, Modifier.padding(top = 8.dp), height = if (broad) 96.dp else 72.dp, maxLines = 3)
            Spacer(Modifier.height(24.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                end.next?.let { n -> PillButton("Play the next film", Icons.play, { picks.play(n) }, primary = true) }
                PillButton("Close", Icons.close, onClick = onClose, primary = end.next == null)
            }
            if (end.rates) {
                Spacer(Modifier.height(24.dp))
                T("How was it?", Type.label, color = G.ink)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val now = thumbOf(end.rating)
                    Thumb.entries.forEach { t ->
                        val on = t == now
                        Column(
                            Modifier.width(88.dp).clip(RoundedCornerShape(G.rCard)).clickable(role = Role.RadioButton) { onRate(if (on) null else t) }.clearAndSetSemantics { contentDescription = t.label; selected = on; role = Role.RadioButton; onClick { onRate(if (on) null else t); true } }.padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(Modifier.size(56.dp).clip(CircleShape).background(if (on) G.ink else G.fill(0.16f)), contentAlignment = Alignment.Center) {
                                Icon(when (t) { Thumb.Down -> Icons.thumbDown; Thumb.Up -> Icons.thumbUp; Thumb.Love -> Icons.heart }, null, Modifier.size(26.dp), tint = if (on) G.ground else G.ink)
                            }
                            T(t.word, Type.meta, color = if (on) G.ink else G.inkDim, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
    val list: @Composable (Modifier) -> Unit = { m ->
        Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val why = "Next in the series of films"
            if (broad) {
                // A tablet lays them two by two, each as large as a card can be.
                T("What to watch next", Type.lead, Modifier.semantics { heading() }, color = G.ink)
                (listOfNotNull(end.next) + end.more).chunked(2).forEach { two ->
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        two.forEach { i -> Pick(i, why.takeIf { i === end.next }, image, picks, large = true, Modifier.weight(1f)) }
                        if (two.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            } else {
                end.next?.let { Pick(it, why, image, picks, large = false, Modifier.fillMaxWidth()) }
                if (end.more.isNotEmpty()) T("More like this", Type.lead, Modifier.padding(top = if (end.next != null) 8.dp else 0.dp).semantics { heading() }, color = G.ink)
                end.more.forEach { Pick(it, null, image, picks, large = false, Modifier.fillMaxWidth()) }
            }
        }
    }
    val any = end.next != null || end.more.isNotEmpty()
    if (side) Row(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 32.dp, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(32.dp), verticalAlignment = Alignment.CenterVertically) {
        words(Modifier.weight(if (broad) 0.8f else 1f).rolls())
        if (any) list(Modifier.weight(1f).rolls())
    } else Column(Modifier.fillMaxSize().rolls().safeDrawingPadding().padding(horizontal = edge).padding(top = if (end.picture != null) tall * 0.5f else 24.dp, bottom = 24.dp)) {
        words(Modifier.fillMaxWidth())
        Spacer(Modifier.height(32.dp))
        if (any) list(Modifier.fillMaxWidth())
    }
}

/** One title to go on with: its picture plays it, its words open its page, the plus keeps it for later. */
@Composable
private fun Pick(i: Item, why: String?, image: (String?) -> String?, picks: EndPicks, large: Boolean, modifier: Modifier) {
    val said = listOfNotNull(why, i.title, i.year?.toString()).joinToString(", ")
    val picture: @Composable (Modifier) -> Unit = { m ->
        Box(m.aspectRatio(16f / 9f).clip(RoundedCornerShape(G.rCard)).clickable(role = Role.Button) { picks.play(i) }.clearAndSetSemantics { contentDescription = "Play $said"; role = Role.Button; onClick { picks.play(i); true } }, contentAlignment = Alignment.Center) {
            Art(image(i.backdropUrl ?: i.posterUrl), i.title, Modifier.fillMaxSize())
            Box(Modifier.size(if (large) 56.dp else 40.dp).clip(CircleShape).background(MARK_BACK), contentAlignment = Alignment.Center) { Icon(Icons.play, null, Modifier.size(if (large) 30.dp else 22.dp), tint = Color.White) }
        }
    }
    val words: @Composable (Modifier) -> Unit = { m ->
        Column(m.heightIn(min = 48.dp).clip(RoundedCornerShape(G.rCard)).clickable(role = Role.Button, onClickLabel = "Open its page") { picks.open(i) }.semantics(mergeDescendants = true) {}.padding(vertical = 4.dp), verticalArrangement = Arrangement.Center) {
            // Beside a small picture there is no room for the whole line; the spoken name keeps it.
            why?.let { T(if (large) it else "Next film", Type.caption, color = G.inkDim, maxLines = 1) }
            T(i.title, Type.title, color = G.ink, maxLines = 2)
            T(listOfNotNull(i.year?.toString(), i.genres.firstOrNull()).joinToString("  ·  "), Type.caption, color = G.inkDim, maxLines = 1)
        }
    }
    val plus: @Composable () -> Unit = {
        val on = picks.listed(i)
        RoundButton(if (on) Icons.check else Icons.plus, if (on) "Remove ${i.title} from My List" else "Add ${i.title} to My List", 48.dp) { picks.list(i, !on) }
    }
    if (large) Column(modifier) {
        picture(Modifier.fillMaxWidth())
        Row(Modifier.padding(top = 8.dp)) { words(Modifier.weight(1f)); plus() }
    } else Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        picture(Modifier.width(136.dp)); words(Modifier.weight(1f)); plus()
    }
}
