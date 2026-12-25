package app.aurora.touch

import app.aurora.touch.design.Icons
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.Catalog
import app.aurora.silo.Item
import app.aurora.silo.cardScore
import app.aurora.touch.design.CalloutStrip
import app.aurora.touch.design.G
import app.aurora.touch.design.LeftMark
import app.aurora.touch.design.LocalCardScore
import app.aurora.touch.design.LocalFaces
import app.aurora.touch.design.LocalTopTen
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.ProgressLine
import app.aurora.touch.design.RowHead
import app.aurora.touch.design.ScoreMark
import app.aurora.touch.design.T
import app.aurora.touch.design.Tick
import app.aurora.touch.design.TopTenMark
import app.aurora.touch.design.Type
import app.aurora.touch.design.calloutOf
import app.aurora.touch.design.episodesLeft
import app.aurora.touch.design.spokenTitle
import app.aurora.touch.design.tap

private val cardShape: RoundedCornerShape
    @Composable get() = RoundedCornerShape(G.rCard)

/** In a black and white look a picture stays grey until its title was begun; what was begun is in colour. */
@Composable
internal fun Modifier.ink(item: Item): Modifier = if (G.mono && item.progress == null) grey() else this

private val Grey = androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0f) })

internal fun Modifier.grey(): Modifier = drawWithContent {
    val p = androidx.compose.ui.graphics.Paint().apply { colorFilter = Grey }
    drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(androidx.compose.ui.geometry.Offset.Zero, size), p)
    drawContent()
    drawContext.canvas.restore()
}

/**
 * A 2:3 poster as the TV draws it: one mark at the top (what is new, Top 10, a tick or the
 * unwatched count), its score at the foot and progress inside the frame. The title sits
 * under the poster on a phone, where a name helps more than on a wall of art.
 */
@Composable
fun PosterCard(item: Item, catalog: Catalog, modifier: Modifier = Modifier, onHold: (() -> Unit)? = null, named: Boolean = true, small: Boolean = false, onTap: () -> Unit) {
    val rank = LocalTopTen.current[item.detailTarget]
    val resume = LocalResumeRow.current
    // A hold opens the card's menu, on every card in the app.
    Column(modifier.origin().tap(spokenTitle(item, rank), onHold ?: { CardMenu.open(item, resume) }, onTap)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(cardShape)) {
            Art(catalog.imageUrl(item.posterUrl ?: item.seriesPosterUrl), item.title, Modifier.fillMaxSize().ink(item))
            item.cardScore(LocalCardScore.current)?.let { ScoreMark(it, Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = if (item.progress != null) 20.dp else 8.dp)) }
            // For a child nothing is news: the picture alone.
            val callout = calloutOf(item).takeUnless { KidsMode.on }
            // One mark a card: what is new says more than what is left.
            if (callout != null) CalloutStrip(callout, Modifier.align(Alignment.TopStart), brief = small)
            else if (rank != null && item.progress == null) TopTenMark(Modifier.align(Alignment.TopStart))
            else if (Changed.played(item)) Tick(Modifier.align(Alignment.TopStart))
            else episodesLeft(item)?.let { LeftMark(it, Modifier.align(Alignment.TopStart)) }
            item.progress?.let { ProgressLine(it, Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(8.dp)) }
        }
        if (named) T(item.title, Type.caption, Modifier.padding(top = 8.dp), color = G.inkDim, maxLines = 1)
    }
}

/**
 * Landscape box art, the TV's main card: backdrop, the title's logo over it, a callout strip
 * along the top, a Top 10 mark and progress inside the frame. With [still], an episode's own
 * picture and no logo.
 */
@Composable
fun TitleCard(item: Item, catalog: Catalog, modifier: Modifier = Modifier, onHold: (() -> Unit)? = null, still: Boolean = false, onTap: () -> Unit) {
    val rank = LocalTopTen.current[item.detailTarget]
    val img = when {
        still -> item.stillUrl ?: item.backdropUrl
        item.isEpisode -> item.seriesBackdropUrl ?: item.backdropUrl
        else -> item.backdropUrl ?: item.posterUrl
    }
    val name = if (item.isEpisode && !still) item.seriesTitle ?: item.title else item.title
    val resume = LocalResumeRow.current
    val menu = { CardMenu.open(item, resume) }
    Box(modifier.origin().aspectRatio(16f / 9f).tap(spokenTitle(item, rank), onHold ?: menu, onTap).clip(cardShape)) {
        Art(catalog.imageUrl(img), name, Modifier.fillMaxSize().ink(item))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color(0xC8000000))))
        val bottom = if (item.progress != null) 20.dp else 10.dp
        val logo = item.logoUrl?.takeIf { Roaming.titleArt }
        if (logo != null && !still) {
            Art(catalog.imageUrl(logo), name, Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = bottom).fillMaxWidth(0.58f).fillMaxHeight(0.3f),
                scale = ContentScale.Fit, alignment = Alignment.BottomStart, placeholder = Color.Transparent, logo = true)
        } else if (name.isNotBlank()) {
            T(name, Type.title, Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = bottom), color = G.onArt, maxLines = 2, shadow = true)
        }
        if (item.isEpisode && !still) item.episodeLabel?.let {
            T(it, Type.caption, Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = bottom), color = G.onArt, shadow = true)
        }
        item.cardScore(LocalCardScore.current)?.let { ScoreMark(it, Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = bottom)) }
        val callout = calloutOf(item).takeIf { item.progress == null }
        // A card in Continue Watching wears its menu, for a hold is found by few.
        if (resume) MoreDots("Options for $name", Modifier.align(Alignment.TopEnd), menu)
        else if (callout != null) CalloutStrip(callout, Modifier.align(Alignment.TopStart))
        else if (rank != null && item.progress == null) TopTenMark(Modifier.align(Alignment.TopStart))
        else if (Changed.played(item) && !item.isSeries) Tick(Modifier.align(Alignment.TopStart))
        else episodesLeft(item)?.let { LeftMark(it, Modifier.align(Alignment.TopStart)) }
        item.progress?.let { ProgressLine(it, Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) }
    }
}



/** The old name for a wide card: an episode's still, or the title's backdrop. */
@Composable
fun WideCard(item: Item, catalog: Catalog, modifier: Modifier = Modifier, onHold: (() -> Unit)? = null, onTap: () -> Unit) =
    TitleCard(item, catalog, modifier, onHold, still = item.isEpisode && item.seriesTitle == null, onTap = onTap)

/** A Top 10 entry: a tall outlined numeral with the poster overlapping it. */
@Composable
fun TopTenCard(rank: Int, item: Item, catalog: Catalog, posterWidth: Dp, onHold: (() -> Unit)? = null, onTap: () -> Unit) {
    val digits = rank.toString()
    val height = posterWidth * 1.5f
    val numeralW = posterWidth * if (digits.length > 1) 0.95f else 0.55f
    Box(Modifier.width(numeralW + posterWidth - 12.dp).height(height)) {
        Numeral(digits, height, Modifier.align(Alignment.BottomStart).offset(y = height * 0.12f))
        CompositionLocalProvider(LocalTopTen provides emptyMap()) {
            PosterCard(item, catalog, Modifier.align(Alignment.BottomEnd).width(posterWidth), onHold, named = false, onTap = onTap)
        }
    }
}

@Composable
private fun Numeral(text: String, height: Dp, modifier: Modifier) {
    val size = (height.value * 0.92f).sp
    val style = TextStyle(fontFamily = Type.display.fontFamily, fontWeight = Type.display.fontWeight, fontSize = size, lineHeight = size, letterSpacing = (-size.value * 0.05f).sp)
    Box(modifier) {
        BasicText(text, style = style.copy(color = G.ground))
        BasicText(text, style = style.copy(color = G.ink.copy(alpha = 0.55f), drawStyle = Stroke(width = 4f)))
    }
}

/** How a row draws its titles. */
enum class RowKind { Wide, Posters, TopTen, Episodes }

/** A titled row which scrolls sideways. */
@Composable
fun ShelfRow(
    title: String, items: List<Item>, catalog: Catalog, wide: Boolean, cardWidth: Dp,
    onSeeAll: (() -> Unit)? = null, onHold: ((Item) -> Unit)? = null, kind: RowKind = if (wide) RowKind.Wide else RowKind.Posters, onTap: (Item) -> Unit,
) {
    val resume = LocalResumeRow.current
    val items = Changed.left(items, resume)
    if (items.isEmpty()) return
    Column(Modifier.padding(top = 24.dp)) {
        RowHead(title, onSeeAll = onSeeAll)
        Spacer(Modifier.height(10.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
            itemsIndexed(items, key = { _, it -> it.id }) { i, item ->
                val hold = onHold?.let { h -> { h(item) } }
                when (kind) {
                    RowKind.Wide -> TitleCard(item, catalog, Modifier.animateItem().width(cardWidth * 1.86f), hold) { onTap(item) }
                    RowKind.Episodes -> TitleCard(item, catalog, Modifier.width(cardWidth * 1.86f), hold, still = true) { onTap(item) }
                    RowKind.TopTen -> TopTenCard(i + 1, item, catalog, cardWidth, hold) { onTap(item) }
                    RowKind.Posters -> PosterCard(item, catalog, Modifier.width(cardWidth), hold) { onTap(item) }
                }
            }
        }
    }
}

@Composable
fun Waiting(modifier: Modifier = Modifier) = Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = G.accent) }

@Composable
fun Problem(message: String, modifier: Modifier = Modifier, onRetry: (() -> Unit)? = null, more: Pair<String, () -> Unit>? = null) {
    Column(modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        // What happened in one line, what to do about it in the next.
        val head = message.substringBefore(". ", "")
        Box(Modifier.size(64.dp).clip(CircleShape).background(G.fill(0.08f)), contentAlignment = Alignment.Center) { Icon(Icons.alert, null, Modifier.size(28.dp), tint = G.inkDim) }
        Spacer(Modifier.height(16.dp))
        if (head.isNotEmpty()) { T(head, Type.headline, Modifier.widthIn(max = 420.dp), align = TextAlign.Center); Spacer(Modifier.height(8.dp)) }
        T(message.substringAfter(". "), Type.body, Modifier.widthIn(max = 420.dp), color = G.inkDim, align = TextAlign.Center)
        if (onRetry != null) { Spacer(Modifier.height(16.dp)); PillButton("Try again", Icons.restart, onClick = onRetry) }
        if (more != null) { Spacer(Modifier.height(8.dp)); PillButton(more.first, onClick = more.second) }
    }
}
