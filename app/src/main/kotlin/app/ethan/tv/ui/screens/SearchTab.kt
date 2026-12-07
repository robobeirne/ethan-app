package app.ethan.tv.ui.screens

import app.ethan.tv.ui.components.focusSoon
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.ethan.silo.Item
import app.ethan.tv.LocalGraph
import app.ethan.tv.ui.components.Gap
import app.ethan.tv.ui.components.Icon
import app.ethan.tv.ui.components.Icons
import app.ethan.tv.ui.components.Keyboard
import app.ethan.tv.ui.components.Spinner
import app.ethan.tv.ui.components.friendly
import app.ethan.tv.ui.theme.G
import app.ethan.tv.ui.theme.T
import app.ethan.tv.ui.theme.Type
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** Letter grid on the left, results on the right. Results follow each key press. */
@Composable
fun SearchTab(onTop: (Boolean) -> Unit) {
    val graph = LocalGraph.current
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Item>?>(null) }
    var suggestions by remember { mutableStateOf<List<Item>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val firstKey = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        onTop(true)
        firstKey.focusSoon()
        suggestions = runCatching { featuredRow(graph.cachedHome() ?: graph.catalog.home()) }.getOrDefault(emptyList())
    }
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.isEmpty()) { results = null; busy = false; error = null; return@LaunchedEffect }
        delay(280) // wait for a pause in typing before asking the server
        busy = true
        try { results = graph.catalog.search(q); error = null } catch (c: CancellationException) { throw c } catch (e: Exception) { error = friendly(e) }
        busy = false
    }

    Row(Modifier.fillMaxSize().padding(top = 76.dp)) {
        Column(Modifier.padding(start = G.safeX).width(260.dp)) {
            Row(
                Modifier.width(260.dp).height(40.dp).clip(RoundedCornerShape(6.dp)).background(Color(0x1FF3EFE9)).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.search, 16.dp, G.muted)
                Gap(w = 8.dp)
                T(query.ifEmpty { "Titles, people, genres" }, Type.label, color = if (query.isEmpty()) G.muted else G.ink, maxLines = 1)
            }
            Gap(h = 12.dp)
            Keyboard(onKey = { if (query.length < 60) query += it }, onBackspace = { query = query.dropLast(1) }, firstKey = firstKey)
        }
        Box(Modifier.weight(1f).fillMaxSize()) {
            val shown = results
            val heading = when {
                query.isBlank() -> "Top picks for you"
                error != null -> null
                shown != null && shown.isEmpty() && !busy -> null
                else -> "Results for “${query.trim()}”"
            }
            when {
                error != null -> T(error!!, Type.body, Modifier.padding(start = 32.dp, top = 8.dp))
                shown != null && shown.isEmpty() && !busy -> Column(Modifier.padding(start = 32.dp, top = 8.dp).width(420.dp)) {
                    T("No matches for “${query.trim()}”", Type.title)
                    Gap(h = 6.dp)
                    T("Try a different spelling, an actor, or a genre such as drama.", Type.body)
                }
                shown == null && query.isNotBlank() -> Box(Modifier.padding(start = 32.dp, top = 8.dp)) { Spinner(28.dp) }
                else -> CardGrid(
                    heading, if (query.isBlank()) suggestions else shown.orEmpty(), onTop = {},
                    columns = 3, topPad = 0.dp, modifier = Modifier.padding(start = 0.dp),
                )
            }
            if (busy && shown != null) Box(Modifier.align(Alignment.TopEnd).padding(end = G.safeX)) { Spinner(20.dp, G.muted) }
        }
    }
}

private fun featuredRow(sections: List<app.ethan.silo.HomeSection>): List<Item> =
    (sections.firstOrNull { it.featured } ?: sections.firstOrNull { !it.isResumeRow && it.items.isNotEmpty() })?.items.orEmpty().take(12)
