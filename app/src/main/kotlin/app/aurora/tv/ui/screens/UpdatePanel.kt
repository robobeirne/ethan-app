package app.aurora.tv.ui.screens

import app.aurora.tv.Brand
import app.aurora.tv.ui.components.modal
import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.aurora.tv.BuildConfig
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.player.OptionRow
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import app.aurora.tv.update.InstallFlow
import app.aurora.tv.update.InstallHost
import app.aurora.tv.update.NoteLine
import app.aurora.tv.update.SystemSessions
import app.aurora.tv.update.UpdateCheck
import app.aurora.tv.update.Updater
import app.aurora.tv.update.tvNotes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/** The second way to the newest version, for when the in-app install is refused. Null when the build has no code. */
fun downloaderLine(): String? = Brand.DOWNLOADER.takeIf { it.isNotBlank() }?.let {
    "Or open the Downloader app, type $it and press Go. It fetches the newest ${Brand.NAME} straight from GitHub."
}

/** An update found in the background, shown at the top of Settings until it is installed. */
object PendingUpdate {
    var offer by androidx.compose.runtime.mutableStateOf<UpdateCheck.Available?>(null)
    /** True while the prompt for a newly found version stands over Home. */
    var prompt by androidx.compose.runtime.mutableStateOf(false)
}

private val OPENING = "Fire TV opens its own install window. Choose Install there. ${Brand.NAME} closes when the update is in: open it again from your apps."
private val INSTALLING = "Fire TV installs the update now. ${Brand.NAME} closes when it is done: open it again from your apps."

private const val STOP_AFTER_MS = 1_200L

/** This screen as the installer sees it: an activity that opens system windows and knows when one covers it. */
internal class PanelHost(private val context: android.content.Context, private val life: Lifecycle) : InstallHost {
    override fun open(intent: Intent): Boolean = try { context.startActivity(intent); true } catch (e: ActivityNotFoundException) { false } catch (e: SecurityException) { false }
    override suspend fun covered(ms: Long) = withTimeoutOrNull(ms) { life.currentStateFlow.first { !it.isAtLeast(Lifecycle.State.RESUMED) } } != null
    override suspend fun back() { life.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) } }
}

/** A column which shows as many of its lines as fit whole: none cut through, and no heading left alone at the foot. */
@Composable
private fun WholeLines(heading: (Int) -> Boolean, modifier: Modifier, gap: Dp, content: @Composable () -> Unit) = Layout(content, modifier) { items, room ->
    val fit = mutableListOf<Pair<Placeable, Int>>()
    for (item in items) {
        val p = item.measure(Constraints(maxWidth = room.maxWidth))
        val at = fit.lastOrNull()?.let { (last, y) -> y + last.height + gap.roundToPx() } ?: 0
        if (at + p.height > room.maxHeight) break
        fit += p to at
    }
    while (fit.isNotEmpty() && heading(fit.lastIndex)) fit.removeAt(fit.lastIndex)
    val foot = fit.lastOrNull()?.let { (last, y) -> y + last.height } ?: 0
    layout(room.maxWidth, foot.coerceIn(room.minHeight, room.maxHeight)) { fit.forEach { (p, at) -> p.placeRelative(0, at) } }
}

/** Settings > Check for updates: check, show what's new, download, install. [ready] is an update already downloaded and checked. */
@Composable
fun UpdatePanel(preset: UpdateCheck? = null, ready: File? = null, updater: Updater = LocalGraph.current.updater, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val fr = remember { FocusRequester() }
    var check by remember { mutableStateOf(preset) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var pct by remember { mutableFloatStateOf(0f) }
    var error by remember { mutableStateOf<String?>(null) }
    var file by remember { mutableStateOf(ready) }
    var step by remember { mutableStateOf("") }
    var work by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val stop = remember { FocusRequester() }
    val context = LocalContext.current
    val life = LocalLifecycleOwner.current.lifecycle
    BackHandler(onBack = onClose)
    LaunchedEffect(Unit) { if (check == null) check = updater.check() }
    Box(Modifier.fillMaxSize().background(Color(0x99000000))) {
        Column(
            Modifier.align(Alignment.CenterEnd).width(520.dp).fillMaxHeight().background(G.surface)
                .padding(horizontal = 48.dp, vertical = G.safeTop + 12.dp).modal(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            T("Updates", Type.title)
            T("This is ${Brand.NAME} ${BuildConfig.VERSION_NAME}.", Type.meta)
            Gap(h = 12.dp)
            when (val c = check) {
                null -> { T("Checking GitHub for a newer version…", Type.body); Spinner(28.dp) }
                is UpdateCheck.Current -> {
                    T("You have the newest version.", Type.body)
                    Gap(h = 8.dp)
                    OptionRow("Close", false, fr) { onClose() }
                    LaunchedEffect(Unit) { fr.focusSoon() }
                }
                is UpdateCheck.Failed -> {
                    T(c.reason, Type.body)
                    Gap(h = 8.dp)
                    OptionRow("Try again", false, fr) { check = null; scope.launch { check = updater.check() } }
                    OptionRow("Close", false) { onClose() }
                    LaunchedEffect(Unit) { fr.focusSoon() }
                }
                is UpdateCheck.Available -> {
                    T("${Brand.NAME} ${c.release.version} is ready.", Type.label)
                    // The notes take the room the message and the buttons leave, never the other way round.
                    val notes = remember(c) { tvNotes(c.release.body, c.release.version) }
                    WholeLines({ notes[it].kind == NoteLine.Kind.Heading }, Modifier.weight(1f, fill = false).fillMaxWidth(), 8.dp) {
                        notes.forEach {
                            when (it.kind) {
                                NoteLine.Kind.Heading -> T(it.text, Type.label)
                                NoteLine.Kind.Bullet -> Row { T("·", Type.caption); Gap(w = 12.dp); T(it.text, Type.caption, maxLines = 6) }
                                NoteLine.Kind.Text -> T(it.text, Type.caption, maxLines = 6)
                            }
                        }
                    }
                    Gap(h = 12.dp)
                    val p = progress
                    if (p != null) {
                        T(if (pct >= 1f) step else "Downloading ${(pct * 100).toInt()}%", Type.body, maxLines = 4)
                        Box(Modifier.fillMaxWidth().height(4.dp).background(G.fill(0.2f), CircleShape)) {
                            Box(Modifier.fillMaxWidth(pct).height(4.dp).background(G.accent, CircleShape))
                        }
                        // The page is never without a button. A download stops at once; an install under way is the system's, and goes on.
                        Gap(h = 8.dp)
                        // A quick hand presses OK twice, and focus falls on this button by itself: the first moment counts for nothing.
                        var armed by remember { mutableStateOf(false) }
                        if (pct < 1f) OptionRow("Stop the download", false, stop) { if (armed) { work?.cancel(); progress = null } }
                        else OptionRow("Close", false, stop) { if (armed) onClose() }
                        LaunchedEffect(pct < 1f) { kotlinx.coroutines.delay(STOP_AFTER_MS); armed = true; stop.focusSoon() }
                    } else {
                        // What stopped the last try stands above the way to try again.
                        error?.let { T(it, Type.body, maxLines = 5); Gap(h = 8.dp) }
                        // A checked download is kept: the next try goes straight to the install.
                        OptionRow(if (file != null) "Install" else "Download and install (${c.apk.size / 1_000_000} MB)", false, fr) {
                            if (!updater.mayInstall()) {
                                error = "Fire TV asks once: allow ${Brand.NAME} to install apps, then press Back and choose ${if (file != null) "Install" else "Download"} again."
                                updater.askToInstall()
                                return@OptionRow
                            }
                            error = null
                            pct = if (file != null) 1f else 0f
                            step = OPENING
                            progress = pct
                            val before = work
                            work = scope.launch {
                                before?.join() // a stopped download clears its file away first
                                try {
                                    val f = file?.takeIf { it.exists() } ?: updater.download(c.release) { pct = it }.also { file = it }
                                    pct = 1f
                                    val flow = InstallFlow(SystemSessions(context.applicationContext), PanelHost(context, life), updater::openIntent)
                                    error = flow.run(f) { step = INSTALLING }
                                } catch (e: CancellationException) { throw e } catch (e: app.aurora.tv.update.UpdateRejected) {
                                    error = e.message
                                } catch (e: Exception) {
                                    error = "${if (file == null) "Download" else "Install"} failed. ${e.message.orEmpty()}".trim()
                                }
                                progress = null
                            }
                        }
                        OptionRow("Not now", false) { onClose() }
                        downloaderLine()?.let { Gap(h = 8.dp); T(it, Type.caption, color = G.inkDim, maxLines = 3) }
                        LaunchedEffect(Unit) { fr.focusSoon() }
                    }
                }
            }
        }
    }
}
