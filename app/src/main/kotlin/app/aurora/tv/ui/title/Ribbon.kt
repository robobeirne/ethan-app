package app.aurora.tv.ui.title

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.silo.title.Ribbon
import app.aurora.silo.title.RibbonKind
import app.aurora.tv.Graph
import app.aurora.tv.ui.components.MARK
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.Type

/**
 * The ribbon of a series card: "New episode", "Returns 12 Jan", "Ended". Null for a film, with Ribbons on posters off, and in Kids mode: for a child nothing is news.
 * The answer is kept by the card's id, so a card built again for a press of the remote only looks it up.
 */
internal fun ribbonOf(graph: Graph, item: Item): Ribbon? {
    if (!item.isSeries || !graph.settings.posterRibbons || graph.kids) return null
    TitleBook.wake(graph)
    TitleBook.turn.intValue
    return TitleBook.ribbons.of(item, TitleBook.day())
}

/** The word the card's corner says in focus, unless the ribbon on the same card says it already. */
internal fun besideRibbon(ribbon: Ribbon?, word: String?): String? = if (ribbon != null && word == ribbon.text) null else word

/** What a screen reader says for the card, with its ribbon. */
internal fun spokenWith(ribbon: Ribbon?, label: String): String = if (ribbon == null || ribbon.text in label) label else "$label, ${ribbon.text}"

/**
 * Draws [ribbon] on the picture this stands on, in the manner of every label on a picture: white words on a small dark ground.
 * [top] sets it in the top left corner, clear of the corner marks on the right and of a wide card's lettering below; else it
 * stands at the foot of a poster, above the line that shows how far a title is ([lifted]). Drawn, never composed: a card that
 * takes or loses focus builds nothing for it.
 */
internal fun ribboned(on: Modifier, ribbon: Ribbon?, shown: Boolean, top: Boolean, lifted: Boolean = false): Modifier =
    if (ribbon == null || !shown) on else on then RibbonElement(ribbon, top, lifted)

private data class RibbonElement(val ribbon: Ribbon, val top: Boolean, val lifted: Boolean) : ModifierNodeElement<RibbonNode>() {
    override fun create() = RibbonNode(ribbon, top, lifted)
    override fun update(node: RibbonNode) { node.set(ribbon, top, lifted) }
}

private class RibbonNode(private var ribbon: Ribbon, private var top: Boolean, private var lifted: Boolean) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    private var measurer: TextMeasurer? = null
    private var words: TextLayoutResult? = null
    private var wordsFor: Any? = null

    fun set(ribbon: Ribbon, top: Boolean, lifted: Boolean) {
        // The element draws again by itself when it changes.
        this.ribbon = ribbon; this.top = top; this.lifted = lifted
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        val style: TextStyle = Type.caption
        val inset = (if (top) G.cardInset else 8.dp).toPx()
        val pad = 8.dp.toPx()
        val light = if (ribbon.kind == RibbonKind.NewEpisode) 8.dp.toPx() else 0f
        val gap = if (light > 0f) 4.dp.toPx() else 0f
        val room = (size.width - 2 * inset - 2 * pad - light - gap).toInt()
        if (room < 24.dp.toPx()) return
        val key = listOf(ribbon.text, style, density, fontScale, room)
        val laid = words?.takeIf { wordsFor == key } ?: run {
            val m = measurer ?: TextMeasurer(currentValueOf(LocalFontFamilyResolver), androidx.compose.ui.text.intl.LocaleList.current, this, layoutDirection).also { measurer = it }
            m.measure(ribbon.text, style.copy(color = Color.White, fontWeight = FontWeight.SemiBold), overflow = TextOverflow.Ellipsis, maxLines = 1, constraints = Constraints(maxWidth = room))
                .also { words = it; wordsFor = key }
        }
        val h = maxOf(22.dp.toPx(), laid.size.height + 4.dp.toPx())
        val w = laid.size.width + 2 * pad + light + gap
        val y = if (top) G.cardRise.toPx() else size.height - 8.dp.toPx() - h - if (lifted) 12.dp.toPx() else 0f
        translate(inset, y) {
            drawOutline(G.pill.createOutline(Size(w, h), layoutDirection, this), MARK)
            // What is new wears the small light the corner of a card wears for news.
            if (light > 0f) drawCircle(G.accent, light / 2, Offset(pad + light / 2, h / 2))
            drawText(laid, topLeft = Offset(pad + light + gap, (h - laid.size.height) / 2))
        }
    }
}
