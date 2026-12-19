package app.aurora.touch

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.item
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest

/** The title the top of Home shows: the server's featured pick, else the newest title with a backdrop. */
fun heroOf(sections: List<HomeSection>): Item? =
    (sections.firstOrNull { it.featured }?.items.orEmpty() + sections.filterNot { it.isResumeRow || it.isNextUpRow }.flatMap { it.items })
        .firstOrNull { (it.backdropUrl ?: it.seriesBackdropUrl) != null && !it.isEpisode }

/** Card width for a screen width: three and a bit posters on a phone, more on a tablet. */
fun cardWidthDp(widthDp: Int): Int = when {
    widthDp >= 840 -> 150
    widthDp >= 600 -> 136
    else -> ((widthDp - 32) / 3.4f).toInt().coerceIn(96, 130)
}

@Composable
fun HomeScreen(width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val plays by env.playbacks.collectAsState()
    val load = rememberLoad(env.demo, env.store.profile?.id, plays, memo = "home") { env.catalog.home() }
    val list = rememberLazyListState()
    when (val s = load.state) {
        Load.Waiting -> Waiting()
        is Load.Failed -> Problem(s.message, onRetry = load::retry)
        is Load.Done -> {
            val sections = s.value.filter { it.items.isNotEmpty() }
            if (sections.isEmpty()) { Problem("Nothing to show yet. Your server has no titles for this profile."); return }
            val hero = heroOf(sections)
            val card = cardWidthDp(width).dp
            LazyColumn(Modifier.fillMaxSize(), state = list) {
                if (hero != null) item(key = "hero") { Hero(hero, width) }
                else item(key = "top") { Spacer(Modifier.windowInsetsPadding(WindowInsets.statusBars)) }
                items(sections, key = { it.id }) { sec ->
                    val resume = sec.isResumeRow || sec.isNextUpRow
                    ShelfRow(
                        sec.title, sec.items, env.catalog, wide = resume, cardWidth = card,
                        onSeeAll = if (sec.hasMore || sec.totalCount > sec.items.size) ({ nav.open(Page.Row(sec.id, sec.title)) }) else null,
                        onHold = { nav.open(Page.Title(it.detailTarget, it.title)) },
                    ) { item ->
                        // A card in Continue Watching plays at once, as on the TV; every other card opens its page.
                        if (resume && !env.demo) env.play(item, PlayRequest(item.playTarget)) else nav.open(Page.Title(item.detailTarget, item.title))
                    }
                }
                item(key = "end") { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun Hero(item: Item, width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val wide = isWide(width)
    Box(Modifier.fillMaxWidth().aspectRatio(if (wide) 21f / 9f else 4f / 5f).heightIn(max = 520.dp)) {
        Art(env.catalog.imageUrl(if (wide) item.backdropUrl ?: item.seriesBackdropUrl else item.posterUrl ?: item.backdropUrl), item.title, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Sky.night)))
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp), horizontalAlignment = if (wide) Alignment.Start else Alignment.CenterHorizontally) {
            Text(item.title, fontSize = 28.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            factsLine(item).takeIf { it.isNotBlank() }?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp)) }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { if (env.demo) nav.open(Page.Title(item.detailTarget, item.title)) else env.play(item, PlayRequest(item.playTarget)) }) {
                    Icon(Icons.Filled.PlayArrow, null); Spacer(Modifier.padding(2.dp)); Text("Play")
                }
                FilledTonalButton(onClick = { nav.open(Page.Title(item.detailTarget, item.title)) }) {
                    Icon(Icons.Filled.Info, null); Spacer(Modifier.padding(2.dp)); Text("More info")
                }
            }
        }
    }
}
