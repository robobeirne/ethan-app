package app.aurora.tv.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import app.aurora.silo.Item
import app.aurora.silo.TitleAllowance
import app.aurora.tv.LocalGraph
import kotlinx.coroutines.launch

/**
 * "Who can watch": for the household's primary profile, every other profile's standing for
 * this film or series. A press allows a title above a child's limit, or takes the allowance
 * back. Profiles that can watch already, or can't see the library, say so and don't change.
 */
@Composable
fun AllowancesPanel(item: Item?, onClose: () -> Unit) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    var rows by remember(item?.id) { mutableStateOf<List<TitleAllowance>?>(null) }
    LaunchedEffect(item?.id) {
        val id = item?.detailTarget ?: return@LaunchedEffect
        rows = null
        rows = runCatching { graph.catalog.titleAllowances(id) }.getOrElse {
            Toast.show("Couldn't read who can watch. Try again."); onClose(); null
        }
    }
    val list = rows
    val title = when {
        // Opens once the rows arrive, so focus lands on the first one.
        item == null || list == null -> null
        list.isEmpty() -> "Who can watch\nNo other profiles on this account."
        else -> "Who can watch"
    }
    OptionPanel(title, list.orEmpty().map { it.profileId to "${it.name} · ${it.note}" }, null, ticks = false,
        checked = list.orEmpty().filter { it.state == "allowed" || it.state == "allowed_by_collection" || it.state == "within_limits" }.map { it.profileId }.toSet(),
        onPick = { pid ->
            val row = list?.firstOrNull { it.profileId == pid } ?: return@OptionPanel
            val id = item?.detailTarget ?: return@OptionPanel
            if (!row.canToggle) { Toast.show("${row.name}: ${row.note}"); return@OptionPanel }
            val on = row.state != "allowed"
            // Show the change at once; put it back if Silo refuses.
            rows = list.map { if (it.profileId == pid) it.copy(state = if (on) "allowed" else "above_limit") else it }
            scope.launch {
                runCatching { graph.catalog.setTitleAllowed(pid, id, on) }
                    .onSuccess { Toast.show(if (on) "${row.name} can watch ${item.title}" else "${row.name} can no longer watch ${item.title}") }
                    .onFailure { rows = list; Toast.show("Couldn't reach Silo. Try again.") }
            }
        }, onClose = onClose)
}
