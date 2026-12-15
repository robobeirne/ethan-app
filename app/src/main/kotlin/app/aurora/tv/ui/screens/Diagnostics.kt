package app.aurora.tv.ui.screens

import app.aurora.tv.Brand
import app.aurora.tv.ui.components.modal
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.aurora.tv.BuildConfig
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.player.AssSupport
import app.aurora.tv.ui.player.FireTvCodecs
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type

/**
 * What Aurora measured on this Fire TV and what it tells Silo: decoders, HDR,
 * passthrough, display modes, memory and the server's reply time. For
 * working out why a file transcodes, and for bug reports.
 */
@Composable
fun DiagnosticsPanel(onClose: () -> Unit) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val fr = remember { FocusRequester() }
    var latency by remember { mutableStateOf<String?>(null) }
    BackHandler(onBack = onClose)
    LaunchedEffect(Unit) {
        if (graph.demo) { latency = "Demo library: no server"; return@LaunchedEffect }
        val t0 = System.nanoTime()
        latency = runCatching { graph.playback.capabilities() }.fold(
            onSuccess = { c -> "${(System.nanoTime() - t0) / 1_000_000} ms · playback ${if (c.allowed) "allowed" else "not allowed"} · protocol ${c.protocolVersions.joinToString()}" },
            onFailure = { "No answer: ${it.message}" },
        )
    }
    val sections = remember(latency) { report(context, graph.device, graph.store.server, latency) }
    Box(Modifier.fillMaxSize().background(Color(0x99000000))) {
        val list = androidx.compose.foundation.lazy.rememberLazyListState()
        val scroll = androidx.compose.runtime.rememberCoroutineScope()
        Column(Modifier.align(Alignment.CenterEnd).width(620.dp).fillMaxHeight().background(G.surface).padding(top = G.safeTop + 6.dp, start = 28.dp, end = 28.dp).modal()) {
            T("About this Fire TV", Type.page)
            T("What ${Brand.NAME} measured here and tells your server.", Type.meta)
            LazyColumn(Modifier.fillMaxWidth().focusRequester(fr).focusable().onPreviewKeyEvent { e ->
                // One focusable report: Up and Down scroll it.
                val step = when (e.key) { Key.DirectionDown -> 240f; Key.DirectionUp -> -240f; else -> 0f }
                if (step != 0f && e.type == KeyEventType.KeyDown) scroll.launch { list.animateScrollBy(step) }
                step != 0f
            }, state = list, contentPadding = PaddingValues(top = 14.dp, bottom = 60.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                items(sections) { (title, rows) ->
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        T(title, Type.title)
                        rows.forEach { (k, v) ->
                            Row {
                                T(k, Type.meta, Modifier.width(170.dp), color = G.inkDim)
                                T(v, Type.meta, color = G.ink)
                            }
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) { fr.focusSoon() }
}

private typealias Rows = List<Pair<String, String>>

private fun report(context: Context, device: app.aurora.silo.DeviceProfile, server: String?, latency: String?): List<Pair<String, Rows>> {
    val caps = device.capabilities
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val mem = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
    @Suppress("DEPRECATION")
    val display = (context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay
    val hdr = caps.hdrDetails
    val pt = caps.audioPassthrough
    return listOf(
        "Device" to listOf(
            "Model" to "${Build.MANUFACTURER} ${Build.MODEL}",
            "Android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            "Memory" to "${mem.totalMem / 1_048_576} MB total · ${am.memoryClass} MB for ${Brand.NAME}",
            "${Brand.NAME}" to "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
        ),
        "Display" to listOfNotNull(
            display?.mode?.let { "Now" to "${it.physicalWidth}x${it.physicalHeight} @ ${"%.3f".format(it.refreshRate)} Hz" },
            display?.supportedModes?.let { m -> "Modes" to m.map { "${it.physicalHeight}p ${"%.3f".format(it.refreshRate)}" }.distinct().joinToString(", ") },
            "HDR" to listOfNotNull("HDR10".takeIf { hdr.hdr10 }, "HDR10+".takeIf { hdr.hdr10Plus }, "HLG".takeIf { hdr.hlg },
                hdr.dolbyVisionProfiles.takeIf { it.isNotEmpty() }?.let { "Dolby Vision ${it.joinToString("/")}" }).joinToString(" · ").ifBlank { "None" },
            FireTvCodecs.HYBRID_DEFECT_MODELS.contains(Build.MODEL.uppercase()).takeIf { it }?.let { "Workaround" to "Dolby Vision + HDR10+ files play as HDR10" },
        ),
        "Video decoders" to caps.videoDecode.map { v ->
            v.codec to listOfNotNull(if (v.hardware) "hardware" else "software", v.maxHeight?.let { "up to ${it}p" }, v.maxFrameRate?.let { "$it fps" },
                v.bitDepths.takeIf { it.size > 1 }?.let { "${it.max()}-bit" }, v.decoderName).joinToString(" · ")
        },
        "Sound" to listOfNotNull(
            "Decodes" to caps.codecsAudio.joinToString(", "),
            "App's own decoder" to app.aurora.silo.lounge.OwnSound.line(app.aurora.tv.ui.player.OwnDecoder.loaded, device.ownSound, app.aurora.tv.ui.player.OwnDecoder.version),
            "Plain PCM out" to "up to ${device.pcmChannels} channels",
            "Passthrough" to (pt?.passthroughCodecs?.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "None (sound is decoded here)"),
            pt?.let { "Channels" to "up to ${it.maxChannels}" },
        ),
        "Subtitles" to listOf("Styled ASS/SSA" to if (AssSupport.available) "Drawn by libass on this device" else "Converted by the server"),
        "Server" to listOf("Address" to (server ?: "Demo library"), "Reply" to (latency ?: "Checking…"), "Evidence" to caps.videoEvidence),
    )
}
