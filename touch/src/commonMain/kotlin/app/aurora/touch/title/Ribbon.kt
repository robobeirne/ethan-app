package app.aurora.touch.title

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.silo.cardScore
import app.aurora.silo.title.Ribbon
import app.aurora.silo.title.RibbonKind
import app.aurora.touch.Changed
import app.aurora.touch.LocalAllNew
import app.aurora.touch.LocalDots
import app.aurora.touch.LocalEnv
import app.aurora.touch.LocalResumeRow
import app.aurora.touch.design.Callout
import app.aurora.touch.design.G
import app.aurora.touch.design.LocalCardScore
import app.aurora.touch.design.LocalTopTen
import app.aurora.touch.design.Type
import app.aurora.touch.design.calloutOf

/** The ground of every mark on a picture. */
private val GROUND = Color(0xB80F0F12)

/**
 * What a ribbon says, longest first: a narrow poster takes the first that stands whole on it.
 * "Returns 12 Jan", then "Back 12 Jan", then the day alone.
 */
internal fun ribbonWords(r: Ribbon): List<String> = when (r.kind) {
    RibbonKind.NewEpisode -> listOf(r.text, "New")
    RibbonKind.Returns -> listOf(r.text, (if (r.text.startsWith("Starts ")) "From " else "Back ") + r.text.substringAfter(' '), r.text.substringAfter(' ').replaceFirstChar { it.uppercase() })
    else -> listOf(r.text)
}

/**
 * Draws the ribbon of a series on its card's picture, in the manner of every mark there: white words on a small dark ground.
 * A poster wears it at the top left, under the one mark a card has there, clear of the lettering, the score and the line of a
 * title begun at its foot; a [wide] card at the top right, in the half the mark at the top left leaves free. Where that mark
 * says the same, there is no ribbon. Drawn, never composed: a card builds nothing for it.
 */
@Composable
internal fun ribboned(on: Modifier, item: Item, wide: Boolean): Modifier {
    if (!item.isSeries) return on
    // A poster with no picture is its name on two colours: nothing goes over the name.
    if (!wide && item.posterUrl == null && item.seriesPosterUrl == null) return on
    val ribbon = TitleShelf.ribbon(LocalEnv.current, item) ?: return on
    if (wide && LocalResumeRow.current) return on
    // The mark at the top left, as the card itself decides it.
    val bare = Changed.progress(item) != null || item.cardScore(LocalCardScore.current) != null
    val news = calloutOf(item).takeUnless { bare || LocalDots.current || it == Callout.Added && LocalAllNew.current }
    // "New episode" twice on one card says nothing more.
    if (ribbon.kind == RibbonKind.NewEpisode && news != null && news != Callout.Added) return on
    val rank = LocalTopTen.current[item.detailTarget]
    val marked = !bare && (news != null || (rank != null && rank <= 3) || Changed.played(item) || Changed.left(item) != null)
    return on then RibbonElement(ribbonWords(ribbon), wide, marked && !wide, Type.caption.copy(color = Color.White, fontWeight = FontWeight.SemiBold), G.sharp)
}

private data class RibbonElement(val says: List<String>, val wide: Boolean, val under: Boolean, val style: TextStyle, val sharp: Boolean) : ModifierNodeElement<RibbonNode>() {
    override fun create() = RibbonNode(this)
    override fun update(node: RibbonNode) { node.of = this; node.invalidateDraw() }
}

private class RibbonNode(var of: RibbonElement) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    private var measurer: TextMeasurer? = null
    private var words: TextLayoutResult? = null
    private var wordsFor: Any? = null

    override fun ContentDrawScope.draw() {
        drawContent()
        val e = of
        val inset = 8.dp.toPx()
        val pad = 8.dp.toPx()
        val key = listOf(e, density, fontScale, size.width)
        if (wordsFor != key) {
            val m = measurer ?: TextMeasurer(currentValueOf(LocalFontFamilyResolver), androidx.compose.ui.text.intl.LocaleList.current, this, layoutDirection).also { measurer = it }
            // The whole width of a poster, or the half of a wide card that its other mark leaves.
            val room = (if (e.wide) size.width / 2 else size.width) - 2 * inset - 2 * pad
            words = e.says.asSequence().map { m.measure(it, e.style, maxLines = 1, softWrap = false) }.firstOrNull { it.size.width <= room }
            wordsFor = key
        }
        val laid = words ?: return
        val h = maxOf(24.dp.toPx(), laid.size.height + 4.dp.toPx())
        val w = laid.size.width + 2 * pad
        // A poster's ribbon begins where its mark does; a wide card's ends at the other edge.
        val atEnd = e.wide != (layoutDirection == LayoutDirection.Rtl)
        val x = if (atEnd) size.width - inset - w else inset
        val y = inset + if (e.under) 24.dp.toPx() + 4.dp.toPx() else 0f
        drawRoundRect(GROUND, Offset(x, y), Size(w, h), CornerRadius(if (e.sharp) 2.dp.toPx() else h / 2))
        drawText(laid, topLeft = Offset(x + pad, y + (h - laid.size.height) / 2))
    }
}

/** The ribbon of [item] for a screen reader, or null. */
internal fun ribbonSaid(item: Item): String? = TitleShelf.said(item)
