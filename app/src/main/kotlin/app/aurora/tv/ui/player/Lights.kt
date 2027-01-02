package app.aurora.tv.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import app.aurora.silo.OkHttpTransport
import app.aurora.silo.SiloTransport
import app.aurora.silo.lights.HouseLights
import app.aurora.silo.lights.LightSteps
import app.aurora.silo.lights.LightsSetup
import app.aurora.tv.Graph
import okhttp3.OkHttpClient
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * The lamps of the room this television stands in: Home Assistant by a webhook, or a Philips Hue bridge on the home
 * network. Off until set up in Settings. Its calls go out on a connection of their own, which carries no Silo sign-in.
 */
internal object TvLights {
    /** Set by tests, in place of the network. */
    @androidx.annotation.VisibleForTesting var transport: SiloTransport? = null
    private var of: Graph? = null
    private var made: HouseLights? = null
    private var read: String? = null
    private var held = LightsSetup()

    fun setup(graph: Graph): LightsSetup {
        val raw = graph.settings.lights
        if (raw != read) { read = raw; held = LightsSetup.decode(raw) }
        return held
    }

    fun change(graph: Graph, to: (LightsSetup) -> LightsSetup) { graph.settings.lights = to(setup(graph)).encode() }

    fun lights(graph: Graph): HouseLights {
        made?.takeIf { of === graph }?.let { return it }
        val plain = transport ?: OkHttpTransport(OkHttpClient.Builder().connectTimeout(2, TimeUnit.SECONDS).callTimeout(6, TimeUnit.SECONDS).retryOnConnectionFailure(false).followRedirects(false).build())
        return HouseLights(plain, graph.scope, { setup(graph) }, { LocalTime.now().let { it.hour * 60 + it.minute } }).also { made = it; of = graph }
    }
}

/** Tells the lamps what the film does. Nothing here waits for them, and with nothing set up nothing is sent. */
@Composable
internal fun LightEffects(m: PlayerModel) {
    val graph = m.graph
    val steps = remember { LightSteps() }
    fun named(): Pair<String?, String> {
        val w = m.watch
        // What is watched Incognito is told to nobody, a lamp included.
        return (w?.let { it.seriesTitle?.takeIf { _ -> w.isEpisode } ?: it.title }?.takeIf { !m.incognito }) to (if (w?.isEpisode == true) "episode" else "film")
    }
    LaunchedEffect(Unit) {
        snapshotFlow {
            val e = m.engine
            if (e == null || m.phase != Phase.Playing) null
            // A series which plays on keeps its lamps down through the credits: they come up when nothing follows.
            else (e.playing || e.waiting) to (m.atCredits && m.next == null && m.channelId == null)
        }.collect { now ->
            if (now == null || !TvLights.setup(graph).any) return@collect
            // An intermission is a pause with the lamps up, like any other.
            val event = steps.next(wantsPlay = now.first && m.breakLeft == null, inCredits = now.second) ?: return@collect
            val (title, kind) = named()
            TvLights.lights(graph).send(event, title, kind)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            val event = steps.stop() ?: return@onDispose
            val (title, kind) = named()
            TvLights.lights(graph).send(event, title, kind)
        }
    }
}
