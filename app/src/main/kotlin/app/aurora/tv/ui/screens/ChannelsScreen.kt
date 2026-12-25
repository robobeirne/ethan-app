package app.aurora.tv.ui.screens

import kotlinx.datetime.toKotlinLocalTime

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.lounge.Channel
import app.aurora.silo.lounge.Channels
import app.aurora.silo.lounge.ShowTimes
import app.aurora.silo.lounge.Tuned
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Backdrop
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.EmptyNote
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.components.runtimeText
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.Aura
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId

/** A second on the clock as the wall shows it: "21:40". */
fun wallClock(epochSeconds: Long): String = ShowTimes.clock(Instant.ofEpochSecond(epochSeconds).atZone(ZoneId.systemDefault()).toLocalTime().toKotlinLocalTime())

/** "38 minutes left", "1 minute left". */
private fun leftText(seconds: Long): String {
    val m = ((seconds + 59) / 60).coerceAtLeast(1)
    return if (m == 1L) "1 min left" else "$m min left"
}

/**
 * Television made from the film library. Each channel shows its films in turn, by the clock:
 * the guide says what is on now and what follows, and OK joins the film where it has got to.
 * Nothing watched here moves a resume point or marks a film as seen.
 */
@Composable
fun ChannelsScreen() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val lounge = graph.lounge
    val loader = rememberLoader("channels" to (graph.store.profile?.id to graph.demo)) { lounge.channels() }
    var now by remember { mutableLongStateOf(lounge.clock()) }
    // The guide follows the clock: a film that ends while the page is open gives way to the next.
    LaunchedEffect(Unit) { while (true) { delay(20_000); now = lounge.clock() } }
    var sel by rememberSaveable { mutableIntStateOf(0) }
    val first = remember { FocusRequester() }

    Box(Modifier.fillMaxSize().background(G.ground)) {
        app.aurora.tv.ui.theme.Sky(follow = true)
        when (val l = loader.load) {
            Load.Loading -> Centered { Spinner(36.dp) }
            is Load.Failed -> Centered { ErrorPanel(l.error, { loader.retry() }) }
            is Load.Ready -> {
                val channels = l.value
                if (channels.isEmpty()) {
                    app.aurora.tv.ui.components.EmptySpot("Not enough films for channels yet", "A channel needs six films of a kind. Add more films to Silo and the channels fill themselves.", app.aurora.tv.ui.components.Icons.tv)
                } else {
                    val tuned = remember(channels, now) { channels.map { Channels.tune(it, now) } }
                    val at = sel.coerceIn(0, channels.lastIndex)
                    val t = tuned[at]
                    Backdrop(t?.now?.item?.backdropUrl)
                    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0xE60F0F10), 0.5f to Color(0xB30F0F10), 1f to Color(0x330F0F10))))
                    Row(Modifier.fillMaxSize().padding(start = G.contentX, end = G.safeX, top = G.safeTop)) {
                        Column(Modifier.width(410.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                                MarqueeText("Channels", 40.sp)
                                Spacer(Modifier.weight(1f))
                                T(wallClock(now), Type.title, Modifier.padding(bottom = 8.dp))
                            }
                            T("Your films, on air. Every screen in the house sees the same film at the same moment.", Type.body, maxLines = 2)
                            Gap(h = 8.dp)
                            val state = rememberLazyListState((at - 3).coerceAtLeast(0))
                            LazyColumn(state = state, verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(top = 4.dp, bottom = 32.dp)) {
                                itemsIndexed(channels, key = { _, c -> c.id }) { i, ch ->
                                    ChannelRow(ch, tuned[i], if (i == at) first else null, { if (it) sel = i }) { lounge.tuneIn(ch)?.let { nav.go(Route.Player(it)) } }
                                }
                            }
                        }
                        Gap(w = 32.dp)
                        if (t != null) OnAir(t, now, Modifier.weight(1f).fillMaxHeight().padding(bottom = G.safeBottom + 12.dp))
                    }
                    LaunchedEffect(channels) { first.focusSoon() }
                }
            }
        }
    }
}

@Composable
private fun ChannelRow(ch: Channel, t: Tuned?, fr: FocusRequester?, onFocus: (Boolean) -> Unit, onClick: () -> Unit) {
    val line = t?.let { "On now: ${it.now.item.title}, ${leftText(it.leftSeconds)}. Next: ${it.next.item.title}" }.orEmpty()
    Focusable(onClick, Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(G.rCard), scale = 1.03f, focusRequester = fr, onFocus = onFocus, label = "Channel ${ch.number}, ${ch.name}. $line") { f ->
        val ink = if (f) G.onFocus else G.ink
        Box(Modifier.fillMaxSize().background(if (f) G.focus else G.fill(0.12f)))
        Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            MarqueeText(ch.number.toString(), 28.sp, Modifier.width(30.dp), color = if (f) G.onFocus else Aura.accent)
            MarqueeText(ch.name, 28.sp, Modifier.width(118.dp), color = ink)
            Column(Modifier.weight(1f)) {
                T(t?.now?.item?.title.orEmpty(), Type.label, color = ink, maxLines = 1)
                if (t != null) TintBar(t.fraction, if (f) G.onFocus else Aura.accent, Modifier.fillMaxWidth().padding(top = 4.dp))
            }
            Gap(w = 12.dp)
            T(t?.let { leftText(it.leftSeconds) }.orEmpty(), Type.caption, color = if (f) G.onFocusDim else G.muted, maxLines = 1)
        }
    }
}

/** The focused channel's film, how far in it is, and the three that follow. */
@Composable
private fun OnAir(t: Tuned, now: Long, modifier: Modifier) {
    val film = t.now.item
    Column(modifier, verticalArrangement = Arrangement.Bottom) {
        T("On now · Channel ${t.channel.number} · ${t.channel.name}", Type.label, color = Aura.accent, maxLines = 1, shadow = true)
        T(t.channel.blurb, Type.caption, color = G.inkDim, maxLines = 1, shadow = true)
        Gap(h = 4.dp)
        T(film.title, Type.headline, maxLines = 2, shadow = true)
        T(listOfNotNull(film.year?.toString(), runtimeText(film.totalSeconds).ifEmpty { null }, film.genres.take(2).joinToString(" · ").ifEmpty { null }).joinToString(" · "), Type.meta, maxLines = 1, shadow = true)
        Gap(h = 8.dp)
        TintBar(t.fraction, Aura.accent, Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            T("Started ${wallClock(t.now.start)}", Type.caption, color = G.inkDim, shadow = true)
            Spacer(Modifier.weight(1f))
            T("Ends ${wallClock(t.now.end)}", Type.caption, color = G.inkDim, shadow = true)
        }
        (if (app.aurora.tv.ui.components.plotHidden(app.aurora.tv.LocalGraph.current.settings.hideFilmPlots, film)) film.tagline else film.overview)
            ?.takeIf { it.isNotBlank() }?.let { Gap(h = 8.dp); T(it, Type.body, maxLines = 3, shadow = true) }
        Gap(h = 12.dp)
        T("Coming up", Type.label, color = G.inkDim, shadow = true)
        Gap(h = 4.dp)
        Channels.guide(t.channel, now, 4).drop(1).forEach { p ->
            Row(Modifier.padding(vertical = 2.dp)) {
                T(wallClock(p.start), Type.meta, Modifier.width(56.dp), color = G.ink, shadow = true)
                T(p.item.title + (p.item.year?.let { "  ($it)" } ?: ""), Type.meta, maxLines = 1, shadow = true)
            }
        }
        Gap(h = 8.dp)
        T("OK joins the film where it is now. Watching here leaves your resume points alone.", Type.caption, shadow = true)
    }
}
