package app.aurora.touch

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.silo.Season
import kotlinx.coroutines.launch

/** A page's own Back button, beside its name. */
@Composable
fun BackBar(name: String) {
    val nav = LocalNav.current
    Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
        Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private class TitleData(val item: Item, val seasons: List<Season>, val more: List<Item>)

/** A film's or a series' page: picture, Play, My List, the story, episodes and more like it. */
@Composable
fun TitleScreen(id: String, width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val plays by env.playbacks.collectAsState()
    val load = rememberLoad(id, plays, memo = "title:$id") {
        val item = env.catalog.item(id)
        val seasons = if (item.isSeries) runCatching { env.catalog.seasons(id) }.getOrDefault(emptyList()) else emptyList()
        val more = runCatching { env.catalog.moreLikeThis(id) }.getOrDefault(emptyList())
        TitleData(item, seasons, more)
    }
    when (val s = load.state) {
        Load.Waiting -> Column { BackBar(""); Waiting() }
        is Load.Failed -> Column { BackBar(""); Problem(s.message, onRetry = load::retry) }
        is Load.Done -> TitleBody(s.value, width, onOpen = { nav.open(Page.Title(it.detailTarget, it.title)) })
    }
}

@Composable
private fun TitleBody(data: TitleData, width: Int, onOpen: (Item) -> Unit) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val item = data.item
    val wide = isWide(width)
    var listed by remember(item.id) { mutableStateOf(item.userState?.inWatchlist == true) }
    var watched by remember(item.id) { mutableStateOf(item.played) }
    var season by remember(item.id) { mutableStateOf(data.seasons.firstOrNull { it.number == item.playSeasonNumber }?.number ?: data.seasons.firstOrNull { !it.isSpecials }?.number ?: data.seasons.firstOrNull()?.number) }
    var note by remember(item.id) { mutableStateOf<String?>(null) }
    val episodes = rememberLoad(item.id, season) { season?.let { env.catalog.episodes(item.id, it) } ?: emptyList() }

    LazyColumn(Modifier.fillMaxSize()) {
        item(key = "top") {
            Box(Modifier.fillMaxWidth().aspectRatio(if (wide) 21f / 9f else 16f / 10f).heightIn(max = 460.dp)) {
                Art(env.catalog.imageUrl(item.backdropUrl ?: item.seriesBackdropUrl ?: item.posterUrl), item.title, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Sky.night)))
                Box(Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(4.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.45f))) {
                    IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                }
            }
        }
        item(key = "head") {
            Column(Modifier.padding(horizontal = 16.dp).widthIn(max = 760.dp)) {
                Text(item.title, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                factsLine(item).takeIf { it.isNotBlank() }?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp)) }
                val scores = item.allRatings.take(3).joinToString("   ") { "${it.name.ifBlank { it.source }} ${it.display}" }
                if (scores.isNotBlank()) Text(scores, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = { if (env.demo) note = "Demo titles have no video. Sign in to your server to play." else env.play(item, PlayRequest(item.playTarget)) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) { Icon(Icons.Filled.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text(if (item.isSeries) "Play" else playLabel(item)) }
                note?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val on = !listed; listed = on
                        scope.launch { runCatching { env.catalog.setWatchlist(item.id, on) }.onFailure { listed = !on; note = failureText(it) } }
                    }) { Icon(if (listed) Icons.Filled.Check else Icons.Filled.Add, null); Spacer(Modifier.width(4.dp)); Text("My List") }
                    OutlinedButton(onClick = {
                        val on = !watched; watched = on
                        scope.launch { runCatching { env.catalog.setWatched(item.id, on) }.onFailure { watched = !on; note = failureText(it) } }
                    }) { if (watched) Icon(Icons.Filled.Check, null); Spacer(Modifier.width(4.dp)); Text(if (watched) "Watched" else "Mark watched") }
                }
                item.tagline?.takeIf { it.isNotBlank() }?.let { Text(it, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 16.dp)) }
                item.overview?.takeIf { it.isNotBlank() }?.let { Text(it, modifier = Modifier.padding(top = 8.dp), lineHeight = 21.sp) }
                if (item.genres.isNotEmpty()) Text(item.genres.joinToString(", "), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
                val people = item.cast.take(8).joinToString(", ") { it.name }
                if (people.isNotBlank()) Text("With $people", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
        if (item.isSeries && data.seasons.isNotEmpty()) {
            item(key = "seasons") {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    data.seasons.forEach { s ->
                        FilterChip(selected = s.number == season, onClick = { season = s.number }, label = { Text(s.title.ifBlank { if (s.isSpecials) "Specials" else "Season ${s.number}" }) })
                    }
                }
            }
            when (val e = episodes.state) {
                Load.Waiting -> item(key = "ep-wait") { Waiting(Modifier.height(120.dp)) }
                is Load.Failed -> item(key = "ep-fail") { Problem(e.message, Modifier.height(160.dp), onRetry = episodes::retry) }
                is Load.Done -> items(e.value, key = { "ep-" + it.id }) { ep -> EpisodeRow(ep, wide) { if (!env.demo) env.play(ep, PlayRequest(ep.id)) else note = "Demo titles have no video. Sign in to your server to play." } }
            }
        }
        if (data.more.isNotEmpty()) item(key = "more") {
            ShelfRow("More like this", data.more, env.catalog, wide = false, cardWidth = cardWidthDp(width).dp) { onOpen(it) }
        }
        item(key = "end") { Spacer(Modifier.height(32.dp)) }
    }
}

@Composable
private fun EpisodeRow(e: Item, wide: Boolean, onPlay: () -> Unit) {
    val env = LocalEnv.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onPlay).semantics { contentDescription = "Play " + episodeLine(e) }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.width(if (wide) 220.dp else 140.dp)) {
            WideCard(e.copy(seriesTitle = null, title = ""), env.catalog, Modifier.fillMaxWidth()) { onPlay() }
        }
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text(episodeLine(e), fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            runtimeText(e.runtime ?: (e.totalSeconds / 60).toInt())?.let { Text(it + if (e.played) "  ·  Watched" else "", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp) }
            e.overview?.takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 13.sp, maxLines = if (wide) 4 else 3, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp)) }
        }
    }
}
