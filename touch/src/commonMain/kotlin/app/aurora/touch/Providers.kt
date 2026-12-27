package app.aurora.touch

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.aurora.silo.HomeSection
import app.aurora.silo.discover.BrandArt
import app.aurora.silo.discover.Provider
import app.aurora.silo.discover.Providers
import app.aurora.silo.discover.providerLead
import app.aurora.silo.discover.providerRows
import app.aurora.touch.design.Arrow
import app.aurora.touch.design.G
import app.aurora.touch.design.LocalStill
import app.aurora.touch.design.Motion
import app.aurora.touch.design.PicturePage
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.library.BrowseFilter
import app.aurora.touch.library.Shelves
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The providers for the row on Home: as they last stood at once, and read anew behind that. None while the row is off. */
@Composable
internal fun rememberProviders(): List<Provider> {
    val env = LocalEnv.current
    if (!Prefs.providerRow) return emptyList()
    val who = env.store.profile?.id
    val all by produceState(Shelves.providersNow(env.catalog, who) ?: if (env.demo) emptyList() else Providers.kept(Prefs.providersKept), env.demo, who, Fresh.round) {
        runCatching { Shelves.providers(env.catalog, who) }.onSuccess { value = it; if (!env.demo && Prefs.isFor(env)) Prefs.keepProviders(Providers.save(it)) }
    }
    return all
}

@Composable
internal fun ProviderStrip(all: List<Provider>, onOpen: (Provider) -> Unit) {
    val (across, high) = makerSize()
    TileStrip("Providers", all, { it.name }) { p ->
        BrandCard(p.name, p.tint, "", Modifier.size(across, high), "${p.name}, ${if (p.hasFilms && p.hasSeries) "films and series" else if (p.hasFilms) "films" else "series"}") { onOpen(p) }
    }
}

/**
 * A provider as a place of its own: the app wears its colours, its logo stands where the page's name does, and its films
 * and series share the rows. It opens under a curtain in the provider's colour while the rows load.
 */
@Composable
fun ProviderScreen(p: Provider, width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val played by env.playbacks.collectAsState()
    val apart = Prefs.foreignApart
    val load = rememberLoad(p, env.demo, env.store.profile?.id, apart, played, memo = "provider:${p.name}") {
        val begun = runCatching { env.catalog.home() }.getOrDefault(emptyList()).filter { it.isResumeRow || it.isNextUpRow }.flatMap { it.items }
        env.catalog.providerRows(p, begun, apart)
    }
    val list = rememberLazyListState()
    val header: @Composable () -> Unit = {
        Row(Modifier.padding(start = 4.dp, top = app.aurora.touch.design.topRoom()).fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            Arrow()
            Mark(p, Modifier.size(96.dp, 28.dp).semantics { contentDescription = p.name; heading() }, Alignment.CenterStart, small = true)
            // The whole of it by kind, beside the logo: where a service keeps its own Series and Films.
            app.aurora.touch.design.ChipRow(Modifier.weight(1f)) {
                if (p.hasSeries) PillButton("Series", onClick = { nav.open(Page.Browse(BrowseFilter(type = "series", title = p.name, preset = p.seriesPreset))) }, label = "All series")
                if (p.hasFilms) PillButton("Films", onClick = { nav.open(Page.Browse(BrowseFilter(type = "movie", title = p.name, preset = p.filmsPreset))) }, label = "All films")
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        SkyBox(follow = true) {
            when (val s = load.state) {
                Load.Waiting -> header()
                is Load.Failed -> androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) { header(); Problem(s.message, onRetry = load::retry) }
                is Load.Done -> if (s.value.isEmpty()) androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) { header(); EmptyNote("Nothing here yet", "Your server holds no titles from ${p.name}.") }
                else {
                    val rows = s.value
                    val lead = remember(rows) { providerLead(rows) }
                    val card = cardWidthDp(width).dp
                    CompositionLocalProvider(LocalAsPage provides true) {
                        PicturePage(p.name, list) { m -> LazyColumn(m, state = list) {
                            item(key = "billboard") { HeadOver(lead, width, 72.dp, header) }
                            rows.firstOrNull { it.isResumeRow }?.let { r -> item(key = r.id) { SectionRow(r, shelf = false, card = card) } }
                            items(rows.filter { !it.isResumeRow }, key = { it.id }) { sec -> SectionRow(sec, shelf = sec.id == "provider-new", card = card) }
                            item(key = "end") { Spacer(Modifier.height(foot(32))) }
                        } }
                    }
                }
            }
        }
        Curtain(p, load.state != Load.Waiting)
    }
}

/** The provider's logo in white, or its name in type where there is none. */
@Composable
private fun Mark(p: Provider, modifier: Modifier, at: Alignment, small: Boolean) {
    val env = LocalEnv.current
    val logo = remember(p.name, env.demo) { if (env.demo && BrandArt.standIn == null) null else BrandArt.logo(p.name) }
    var failed by remember(logo) { mutableStateOf(false) }
    Box(modifier, contentAlignment = at) {
        if (logo == null || failed) T(p.name, if (small) Type.lead else Type.called(p.name), color = if (small) G.ink else Color.White, maxLines = 1)
        else AsyncImage(logo, null, Modifier.fillMaxSize().testTag("mark:${p.name}"), contentScale = ContentScale.Fit, alignment = at, onError = { failed = true })
    }
}

/** The provider's colour over the whole page, with its logo in the middle, from the tap until the rows are there. It comes down once: Back from a title finds the page as it was left. */
@Composable
private fun Curtain(p: Provider, ready: Boolean) {
    val still = LocalStill.current
    var up by rememberSaveable { mutableStateOf(false) }
    var seen by remember { mutableStateOf(up || still) }
    val size = remember { Animatable(if (still) 1f else 0.86f) }
    if (!up) LaunchedEffect(Unit) { launch { size.animateTo(1f, tween(CURTAIN_MS + 500)) }; delay(CURTAIN_MS.toLong()); seen = true }
    LaunchedEffect(seen, ready) { if (seen && ready) up = true }
    val tint = Color(p.tint)
    AnimatedVisibility(!up, enter = EnterTransition.None, exit = fadeOut(tween(if (still) 0 else Motion.QUICK * 2))) {
        Box(Modifier.fillMaxSize().testTag("curtain").clearAndSetSemantics { }.background(Brush.verticalGradient(listOf(tint, tint.copy(alpha = 0.5f).compositeOver(Color.Black)))), contentAlignment = Alignment.Center) {
            Mark(p, Modifier.size(240.dp, 96.dp).graphicsLayer { scaleX = size.value; scaleY = size.value }, Alignment.Center, small = false)
        }
    }
}

/** How long the curtain stays at least, in milliseconds: long enough to be seen, short enough not to be waited for. */
private const val CURTAIN_MS = 700
