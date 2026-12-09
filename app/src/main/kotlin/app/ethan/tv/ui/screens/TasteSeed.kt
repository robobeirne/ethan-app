package app.ethan.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.ethan.tv.LocalGraph
import app.ethan.tv.ui.components.Centered
import app.ethan.tv.ui.components.EmptyNote
import app.ethan.tv.ui.components.ErrorPanel
import app.ethan.tv.ui.components.Gap
import app.ethan.tv.ui.components.Icon
import app.ethan.tv.ui.components.Icons
import app.ethan.tv.ui.components.Load
import app.ethan.tv.ui.components.PillButton
import app.ethan.tv.ui.components.Spinner
import app.ethan.tv.ui.components.TitleCard
import app.ethan.tv.ui.components.Toast
import app.ethan.tv.ui.components.focusSoon
import app.ethan.tv.ui.components.rememberLoader
import app.ethan.tv.ui.nav.LocalNav
import app.ethan.tv.ui.theme.G
import app.ethan.tv.ui.theme.T
import app.ethan.tv.ui.theme.Type
import kotlinx.coroutines.launch

/** What the Done button says for [n] picks. */
fun seedButton(n: Int): String = when (n) { 0 -> "Pick a few you like"; 1 -> "Done: 1 favourite"; else -> "Done: $n favourites" }

/**
 * For a new profile: OK ticks titles you like, Done saves them as favourites in Silo,
 * and For You, Watch Tonight and Top Picks use them at once.
 */
@Composable
fun TasteSeedScreen() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val loader = rememberLoader(graph.store.profile?.id to graph.demo) { graph.catalog.tasteSeedItems(30) }
    var picked by remember { mutableStateOf(listOf<String>()) }
    var saving by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().background(G.ground)) {
        Column(Modifier.fillMaxSize().padding(top = G.safeTop + 6.dp)) {
            Row(Modifier.padding(start = G.contentX, end = G.safeX), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    T("What do you like?", Type.headline)
                    Gap(h = 4.dp)
                    T("Pick a few titles you enjoyed. They become favourites, and your picks start from them.", Type.meta)
                }
                PillButton(seedButton(picked.size), Icons.check, onClick = {
                    if (picked.isEmpty() || saving) return@PillButton
                    saving = true
                    scope.launch {
                        runCatching { graph.catalog.seedTaste(picked) }
                            .onSuccess { Toast.show("Thanks. Your picks will follow your taste now."); graph.forgetHome(); graph.forgetDiscovery(); nav.back() }
                            .onFailure { saving = false; Toast.show("Couldn't save those to Silo. Try again.") }
                    }
                }, active = picked.isNotEmpty())
            }
            Gap(h = 14.dp)
            when (val l = loader.load) {
                Load.Loading -> Centered { Spinner(36.dp) }
                is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
                is Load.Ready -> if (l.value.isEmpty()) Centered { EmptyNote("Nothing to pick from yet", "Silo needs a few titles in your libraries first.") } else {
                    LazyVerticalGrid(GridCells.Adaptive(G.cardW + 8.dp), contentPadding = PaddingValues(start = G.contentX, end = G.safeX, bottom = 60.dp),
                        horizontalArrangement = Arrangement.spacedBy(G.cardGap + 4.dp), verticalArrangement = Arrangement.spacedBy(G.cardGap + 4.dp)) {
                        itemsIndexed(l.value, key = { _, it -> it.id }) { i, item ->
                            val on = item.id in picked
                            Box(Modifier.width(G.cardW)) {
                                TitleCard(item, onClick = { picked = if (on) picked - item.id else picked + item.id }, showProgress = false,
                                    modifier = if (i == 0) Modifier.focusRequester(first) else Modifier)
                                // A dimmed card with a big tick in the middle: unlike the small watched tick a card already carries.
                                if (on) Box(Modifier.size(G.cardW, G.cardH).background(Color(0x8C000000), RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
                                    Box(Modifier.size(48.dp).background(G.accent, CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.check, 28.dp, Color.White) }
                                }
                            }
                        }
                    }
                    LaunchedEffect(Unit) { first.focusSoon() }
                }
            }
        }
    }
}
