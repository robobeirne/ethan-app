package app.aurora.tv.ui.screens

import app.aurora.tv.Brand
import app.aurora.tv.ui.components.modal
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.unit.dp
import app.aurora.tv.BuildConfig
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.player.OptionRow
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import app.aurora.tv.update.UpdateCheck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** The second way to the newest version, for when the in-app install is refused. Null when the build has no code. */
fun downloaderLine(): String? = Brand.DOWNLOADER.takeIf { it.isNotBlank() }?.let {
    "Or open the Downloader app, type $it and press Go. It fetches the newest ${Brand.NAME} straight from GitHub."
}

/** Settings > Check for updates: check, show what's new, download, install. */
/** An update found in the background, shown at the top of Settings until it is installed. */
object PendingUpdate {
    var offer by androidx.compose.runtime.mutableStateOf<UpdateCheck.Available?>(null)
    /** True while the prompt for a newly found version stands over Home. */
    var prompt by androidx.compose.runtime.mutableStateOf(false)
}

@Composable
fun UpdatePanel(preset: UpdateCheck? = null, onClose: () -> Unit) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val fr = remember { FocusRequester() }
    var check by remember { mutableStateOf(preset) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var pct by remember { mutableFloatStateOf(0f) }
    var error by remember { mutableStateOf<String?>(null) }
    BackHandler(onBack = onClose)
    LaunchedEffect(Unit) { if (check == null) check = graph.updater.check() }
    Box(Modifier.fillMaxSize().background(Color(0x99000000))) {
        Column(
            Modifier.align(Alignment.CenterEnd).width(520.dp).fillMaxHeight().background(G.surface)
                .padding(horizontal = 40.dp, vertical = G.safeTop + 10.dp).modal(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            T("Updates", Type.title)
            T("This is ${Brand.NAME} ${BuildConfig.VERSION_NAME}.", Type.meta)
            Gap(h = 12.dp)
            when (val c = check) {
                null -> { T("Checking GitHub for a newer version…", Type.body); Spinner(28.dp) }
                is UpdateCheck.Current -> {
                    T("You have the newest version.", Type.body)
                    Gap(h = 10.dp)
                    OptionRow("Close", false, fr) { onClose() }
                    LaunchedEffect(Unit) { fr.focusSoon() }
                }
                is UpdateCheck.Failed -> {
                    T(c.reason, Type.body)
                    Gap(h = 10.dp)
                    OptionRow("Try again", false, fr) { check = null; scope.launch { check = graph.updater.check() } }
                    OptionRow("Close", false) { onClose() }
                    LaunchedEffect(Unit) { fr.focusSoon() }
                }
                is UpdateCheck.Available -> {
                    T("${Brand.NAME} ${c.release.version} is ready.", Type.label)
                    val notes = c.release.body.orEmpty().lines().map { it.trim().trimStart('-', '*', '#', ' ') }.filter { it.isNotBlank() }.take(8)
                    notes.forEach { T("·  $it", Type.caption, maxLines = 2) }
                    Gap(h = 12.dp)
                    val p = progress
                    if (p != null) {
                        T(if (pct >= 1f) "Opening the installer…" else "Downloading ${(pct * 100).toInt()}%", Type.body)
                        Box(Modifier.fillMaxWidth().height(4.dp).background(Color(0x33FFFFFF), RoundedCornerShape(2.dp))) {
                            Box(Modifier.fillMaxWidth(pct).height(4.dp).background(G.accent, RoundedCornerShape(2.dp)))
                        }
                    } else {
                        OptionRow("Download and install (${c.apk.size / 1_000_000} MB)", false, fr) {
                            if (!graph.updater.mayInstall()) {
                                error = "Fire TV asks once: allow ${Brand.NAME} to install apps, then press Back and choose Download again."
                                graph.updater.askToInstall()
                                return@OptionRow
                            }
                            error = null
                            progress = 0f
                            scope.launch {
                                try {
                                    val f = graph.updater.download(c.release) { pct = it }
                                    pct = 1f
                                    graph.updater.install(f)
                                } catch (e: CancellationException) { throw e } catch (e: app.aurora.tv.update.UpdateRejected) {
                                    error = e.message
                                    progress = null
                                } catch (e: Exception) {
                                    error = "Download failed. ${e.message.orEmpty()}".trim()
                                    progress = null
                                }
                            }
                        }
                        OptionRow("Not now", false) { onClose() }
                        downloaderLine()?.let { Gap(h = 10.dp); T(it, Type.caption, color = G.inkDim, maxLines = 3) }
                        LaunchedEffect(Unit) { fr.focusSoon() }
                    }
                }
            }
            error?.let { Gap(h = 8.dp); T(it, Type.caption, color = G.inkDim) }
        }
    }
}
