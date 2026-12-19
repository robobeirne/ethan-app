package app.aurora.touch

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.Catalog
import app.aurora.silo.Item

private val cardShape = RoundedCornerShape(8.dp)

/** A poster with its title under it. A tap opens the title; a long press does what [onHold] says. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PosterCard(item: Item, catalog: Catalog, modifier: Modifier = Modifier, onHold: (() -> Unit)? = null, onTap: () -> Unit) {
    Column(
        modifier.combinedClickable(onClick = onTap, onLongClick = onHold, onClickLabel = "Open").semantics { contentDescription = item.title },
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(cardShape)) {
            Art(catalog.imageUrl(item.posterUrl ?: item.seriesPosterUrl), item.title, Modifier.fillMaxSize())
            item.progress?.let { p -> Progress(p, Modifier.align(Alignment.BottomCenter)) }
            if (item.played) Tick(Modifier.align(Alignment.TopEnd).padding(6.dp))
            val left = item.userState?.unplayedCount
            if (item.isSeries && left != null && left > 0) Count(left, Modifier.align(Alignment.TopEnd).padding(6.dp))
        }
        Text(
            item.title, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp),
        )
    }
}

/** A wide picture for Continue Watching and episodes: the still or backdrop, progress, and the name. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WideCard(item: Item, catalog: Catalog, modifier: Modifier = Modifier, onHold: (() -> Unit)? = null, onTap: () -> Unit) {
    val name = if (item.isEpisode) item.seriesTitle ?: item.title else item.title
    Column(modifier.combinedClickable(onClick = onTap, onLongClick = onHold).semantics { contentDescription = name }) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(cardShape)) {
            Art(catalog.imageUrl(item.stillUrl ?: item.backdropUrl ?: item.seriesBackdropUrl), name, Modifier.fillMaxSize())
            item.progress?.let { p -> Progress(p, Modifier.align(Alignment.BottomCenter)) }
        }
        Text(name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        if (item.isEpisode) item.episodeLabel?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun Progress(p: Float, modifier: Modifier) = LinearProgressIndicator(
    progress = { p }, modifier = modifier.fillMaxWidth().height(4.dp),
    color = MaterialTheme.colorScheme.primary, trackColor = Color.Black.copy(alpha = 0.55f), drawStopIndicator = {},
)

@Composable
private fun Tick(modifier: Modifier) = Box(
    modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary).padding(horizontal = 6.dp, vertical = 2.dp),
) { Text("✓", color = MaterialTheme.colorScheme.onPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold) }

@Composable
private fun Count(n: Int, modifier: Modifier) = Box(
    modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.secondary).padding(horizontal = 7.dp, vertical = 2.dp),
) { Text(n.toString(), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }

/** A titled row which scrolls sideways. [wide] picks landscape cards. */
@Composable
fun ShelfRow(
    title: String, items: List<Item>, catalog: Catalog, wide: Boolean, cardWidth: Dp,
    onSeeAll: (() -> Unit)? = null, onHold: ((Item) -> Unit)? = null, onTap: (Item) -> Unit,
) {
    Column(Modifier.padding(top = 18.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (onSeeAll != null) TextButton(onClick = onSeeAll) { Text("See all") }
        }
        Spacer(Modifier.height(6.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(items, key = { it.id }) { item ->
                val hold = onHold?.let { h -> { h(item) } }
                if (wide) WideCard(item, catalog, Modifier.width(cardWidth * 1.6f), hold) { onTap(item) }
                else PosterCard(item, catalog, Modifier.width(cardWidth), hold) { onTap(item) }
            }
        }
    }
}

@Composable
fun Waiting(modifier: Modifier = Modifier) = Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }

@Composable
fun Problem(message: String, modifier: Modifier = Modifier, onRetry: (() -> Unit)? = null) {
    Column(modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        if (onRetry != null) { Spacer(Modifier.height(16.dp)); Button(onClick = onRetry) { Text("Try again") } }
    }
}
