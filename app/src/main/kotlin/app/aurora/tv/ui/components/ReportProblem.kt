package app.aurora.tv.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import app.aurora.silo.IssueCategories
import app.aurora.silo.IssueTarget
import app.aurora.silo.Item
import app.aurora.silo.NewIssue
import app.aurora.silo.SiloException
import app.aurora.tv.LocalGraph
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * "Report a problem": two presses, no typing. First what's wrong (sound,
 * subtitles…), then a one-line description. Silo files it for the server owner.
 * From the player it also carries the version, the moment and the session, so the
 * owner sees what this Fire TV was doing.
 */
@Composable
fun ReportProblemPanel(
    target: Item?,
    fileId: String? = null,
    positionMs: Long? = null,
    sessionId: String? = null,
    onClose: () -> Unit,
) {
    val graph = LocalGraph.current
    val status = graph.features.issues
    val scope = rememberCoroutineScope()
    var category by remember { mutableStateOf<String?>(null) }
    var sent by remember { mutableStateOf(false) }
    val open = target != null && status != null
    val cats = status?.categories.orEmpty().map { if (it in IssueCategories.labels) it else "other" }.distinct()

    OptionPanel(if (open && category == null) "Report a problem" else null, cats.map { it to IssueCategories.label(it) }, null,
        onPick = { category = it }, ticks = false) { if (category == null) onClose() }

    val c = category
    val title = c?.let { IssueCategories.label(it) + if (status?.shared(it) == true) "\nAlso goes to your server's issue tracker, with your profile name." else "" }
    OptionPanel(if (open && c != null) title else null, c?.let { IssueCategories.presets(it) }.orEmpty().map { it to it }, null, onPick = { words ->
        val t = target ?: return@OptionPanel
        val cat = c ?: return@OptionPanel
        sent = true
        val kind = when { t.isSeries -> "series"; t.isEpisode -> "episode"; t.type == "season" -> "season"; else -> "movie" }
        // One id per report: Silo's retry of the same request files nothing twice.
        val submission = UUID.randomUUID().toString()
        scope.launch {
            runCatching {
                graph.catalog.reportIssue(NewIssue(submission, IssueTarget(kind, t.id), cat, words,
                    mediaFileId = fileId.takeIf { kind == "movie" || kind == "episode" }, positionMs = positionMs, playbackSessionId = sessionId))
            }.onSuccess { Toast.show("Reported. Your server owner will see it.") }
                .onFailure { Toast.show(reportFailure(it)) }
        }
    }, ticks = false) {
        category = null
        if (sent) { sent = false; onClose() }
    }
}

fun reportFailure(e: Throwable): String = when ((e as? SiloException)?.status) {
    429 -> "You have a lot of open reports. Try again once some are fixed."
    409 -> "Reporting is turned off on this server."
    404 -> "This title is no longer on the server."
    else -> "Couldn't send the report. Try again."
}
