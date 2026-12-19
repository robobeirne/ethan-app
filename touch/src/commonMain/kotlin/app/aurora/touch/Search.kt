package app.aurora.touch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** Pause after the last key before asking the server, so each letter does not send a search. */
const val SEARCH_PAUSE_MS = 350L

@Composable
fun SearchScreen(width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    var text by rememberSaveable { mutableStateOf("") }
    var results by androidx.compose.runtime.remember { mutableStateOf<Load<List<Item>>?>(null) }
    LaunchedEffect(nav.searchText) { nav.searchText?.let { text = it; nav.searchText = null } }
    LaunchedEffect(text, env.demo) {
        val q = text.trim()
        if (q.length < 2) { results = null; return@LaunchedEffect }
        delay(SEARCH_PAUSE_MS)
        results = Load.Waiting
        results = try { Load.Done(env.catalog.search(q)) } catch (e: CancellationException) { throw e } catch (e: Throwable) { Load.Failed(failureText(e)) }
    }
    app.aurora.touch.design.SkyBox { Column(Modifier.fillMaxSize()) {
        app.aurora.touch.design.T("Search", app.aurora.touch.design.Type.page, Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(start = 16.dp, top = 12.dp, end = 16.dp))
        OutlinedTextField(
            text, { text = it }, singleLine = true, placeholder = { Text("Films, series, people") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = { if (text.isNotEmpty()) IconButton(onClick = { text = "" }) { Icon(Icons.Filled.Clear, contentDescription = "Clear") } },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        )
        when (val r = results) {
            null -> Problem("Type two letters or more.")
            Load.Waiting -> Waiting()
            is Load.Failed -> Problem(r.message)
            is Load.Done -> if (r.value.isEmpty()) Problem("Nothing matches \"${text.trim()}\".") else LazyVerticalGrid(
                GridCells.Fixed(posterColumns(width)), Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(r.value, key = { it.id }) { item -> PosterCard(item, env.catalog) { nav.open(Page.Title(item.detailTarget, item.title)) } }
            }
        }
    }
} }
