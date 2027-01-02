package app.aurora.touch.title

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.aurora.silo.discover.Laurels
import app.aurora.touch.EmptyNote
import app.aurora.touch.KidsMode
import app.aurora.touch.Load
import app.aurora.touch.LocalEnv
import app.aurora.touch.PagedGrid
import app.aurora.touch.Pager
import app.aurora.touch.Problem
import app.aurora.touch.Waiting
import app.aurora.touch.design.Arrive
import app.aurora.touch.design.Bones
import app.aurora.touch.design.Chip
import app.aurora.touch.design.ChipRow
import app.aurora.touch.design.G
import app.aurora.touch.design.Headed
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.rememberLoad

/** True for the two rows of films the Academy honoured, which open as this page. */
fun isLaurels(id: String): Boolean = id == Laurels.WINNERS || id == Laurels.NOMINEES

/**
 * "Oscar winners on your shelf" and "Nominated for Best Picture": the films on this server the Academy honoured, as a grid.
 * Two chips change between them. The winners stand with the most prizes first, the nominees newest first.
 */
@Composable
fun LaurelsScreen(id: String, width: Int) {
    val env = LocalEnv.current
    var row by rememberSaveable(id) { mutableStateOf(id) }
    val load = rememberLoad(row, env.demo, env.store.profile?.id, KidsMode.on) { TitleShelf.laurelRow(env, row) }
    SkyBox { Headed(Laurels.title(row)) { Column(Modifier.fillMaxSize()) {
        ChipRow {
            Chip("Winners", selected = row == Laurels.WINNERS) { row = Laurels.WINNERS }
            Chip("Best Picture nominees", selected = row == Laurels.NOMINEES) { row = Laurels.NOMINEES }
        }
        Arrive(load.state, { it::class }) { s -> Column(Modifier.fillMaxSize()) {
            when (s) {
                Load.Waiting -> Waiting(bones = Bones.Grid)
                is Load.Failed -> Problem(s.message, onRetry = load::retry)
                is Load.Done -> if (s.value.isEmpty()) EmptyNote("None on your server yet", "A film the Academy honoured shows here once your server holds it.") else {
                    val n = s.value.size
                    T((if (n == 1) "1 film" else "$n films") + ", counted up to the ceremony of " + Laurels.newestYear, Type.meta, Modifier.padding(horizontal = G.gutter).padding(bottom = 8.dp), color = G.inkDim, maxLines = 2)
                    val shown = row
                    PagedGrid(remember(s.value) { Pager.of(s.value) }, width, rememberLazyGridState(), caption = { Laurels.caption(shown, it) })
                }
            }
        } }
    } } }
}
