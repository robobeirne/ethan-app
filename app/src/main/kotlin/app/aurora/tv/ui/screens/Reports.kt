package app.aurora.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.unit.dp
import app.aurora.silo.IssueCategories
import app.aurora.silo.IssueReport
import app.aurora.silo.SiloException
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.OptionPanel
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.launch
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Your reports: the problems this profile reported, what the server owner said,
 * and the three things a viewer can do from a remote. Say it's fixed, reopen it,
 * or withdraw it. Comments need typing, so they stay on Silo's web page.
 */
@Composable
fun ReportsScreen() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val loader = rememberLoader("reports" to (graph.store.profile?.id to graph.demo)) { graph.catalog.issueReports() }
    var list by remember { mutableStateOf<List<IssueReport>?>(null) }
    var taken by remember { mutableStateOf<List<IssueReport>?>(null) }
    (loader.load as? Load.Ready)?.value?.let { if (it !== taken) { taken = it; list = it } }
    // The panel opens once the report's timeline is in, so its first row takes focus.
    var open by remember { mutableStateOf<IssueReport?>(null) }
    var busy by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }

    fun pick(r: IssueReport) {
        if (busy) return
        busy = true
        scope.launch {
            open = runCatching { graph.catalog.issueReport(r.id) }.getOrElse { r }
            busy = false
        }
    }

    Box(Modifier.fillMaxSize().background(G.ground)) {
        Column(Modifier.padding(start = G.contentX, top = G.safeTop + 6.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                T("Your reports", Type.page)
                if (busy) { Gap(w = 14.dp); Spinner(18.dp, G.muted) }
            }
            Gap(h = 4.dp)
            T("Problems you reported to your server owner, and what they said.", Type.meta)
            Gap(h = 14.dp)
            when (val l = loader.load) {
                Load.Loading -> Spinner(28.dp)
                is Load.Failed -> ErrorPanel(l.error, loader::retry)
                is Load.Ready -> {
                    val rows = list.orEmpty()
                    if (rows.isEmpty()) T("Nothing reported. Use Report a problem on a title page or in the player.", Type.body)
                    LazyColumn(Modifier.width(720.dp), verticalArrangement = Arrangement.spacedBy(4.dp), contentPadding = PaddingValues(bottom = 80.dp)) {
                        itemsIndexed(rows, key = { _, r -> r.id }) { i, r ->
                            Box(if (i == 0) Modifier.focusRequester(first) else Modifier) {
                                SettingRow(r.titleText, reportLine(r), r.statusText) { pick(r) }
                            }
                        }
                    }
                    LaunchedEffect(rows.isNotEmpty()) { if (rows.isNotEmpty()) first.focusSoon() }
                }
            }
        }
        val o = open
        val options = buildList {
            if (o != null) {
                val target = o.target?.takeIf { !o.receipt && it.contentId.isNotBlank() }
                if (o.status == "open") add("resolve" to "It's fixed now") else if (!o.receipt) add("reopen" to "Still wrong: reopen it")
                if (target != null) add("title" to "Go to the title")
                add("withdraw" to "Withdraw this report")
            }
        }
        OptionPanel(o?.let { reportPanelTitle(it) }, options, null, ticks = false, onPick = { v ->
            val r = o ?: return@OptionPanel
            if (v == "title") {
                r.target?.let { t -> nav.go(Route.Details(t.seriesId?.takeIf { it.isNotBlank() } ?: t.contentId)) }
                return@OptionPanel
            }
            busy = true
            scope.launch {
                runCatching { graph.catalog.issueAction(r.id, v) }
                    .onSuccess { now ->
                        list = if (now == null) list?.filterNot { it.id == r.id } else list?.map { if (it.id == r.id) now.copy(activity = emptyList()) else it }
                        // The withdrawn row is gone: put focus on the list's top rather than nowhere.
                        if (now == null && list.orEmpty().isNotEmpty()) first.focusSoon()
                        Toast.show(when (v) { "resolve" -> "Thanks. Your server owner will see it's fixed."; "reopen" -> "Reopened. Your server owner will see it again."; else -> "Report withdrawn" })
                    }
                    .onFailure { Toast.show(actionFailure(it)) }
                busy = false
            }
        }) { open = null }
    }
}

private val day = DateTimeFormatter.ofPattern("d MMM", Locale.UK)
private fun dayOf(iso: String): String? = runCatching { OffsetDateTime.parse(iso).format(day) }.getOrNull()

/** "Sound: out of sync with the picture. Reported 2 Dec." */
internal fun reportLine(r: IssueReport): String {
    val what = IssueCategories.label(r.category) + (r.description.takeIf { it.isNotBlank() }?.let { ": " + it.replaceFirstChar(Char::lowercase) } ?: "")
    val note = r.resolutionNote.takeIf { it.isNotBlank() && r.status != "open" }
    return listOfNotNull("$what.", note?.let { "“$it”" }, dayOf(r.createdAt)?.let { "Reported $it." }).joinToString(" ")
}

/** The panel heading: the title, then the newest word from the server owner. */
private fun reportPanelTitle(r: IssueReport): String {
    val said = r.lastReply?.let { a -> "${a.authorName?.takeIf { it.isNotBlank() } ?: "Your server owner"}: “${a.body}”" }
        ?: r.resolutionNote.takeIf { it.isNotBlank() }?.let { "Your server owner: “$it”" }
    return listOfNotNull(r.titleText, IssueCategories.label(r.category) + " · " + r.statusText, said).joinToString("\n")
}

private fun actionFailure(e: Throwable): String = when ((e as? SiloException)?.status) {
    429 -> "Too many open reports. Try again once some are fixed."
    409 -> "That isn't possible now. The report changed."
    404 -> "That report is gone."
    else -> "Couldn't reach Silo. Try again."
}
