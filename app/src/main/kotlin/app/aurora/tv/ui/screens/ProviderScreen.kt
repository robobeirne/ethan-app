package app.aurora.tv.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.HomeSection
import app.aurora.silo.discover.Provider
import app.aurora.silo.discover.providerLead
import app.aurora.silo.discover.providerRows
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.nav.BrowseFilter
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.Motion
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The providers as a row of logo tiles under what is being watched. */
fun providerStrip(after: Int, all: List<Provider>, names: List<String> = all.map { it.name }, onOpen: (Provider) -> Unit) = MidStrip(after, "providers", leads = { name -> all.firstOrNull { it.name == name }?.let { StripLead(null, it.name, it.line()) } }) { restore, onTile ->
    TileStrip("Providers", all, { it.name }, restore, onTile, null, onAll = null) { p, fr, onFocus ->
        BrandCard(p.name, p.tint, "", Icons.play, Modifier.size(190.dp, 106.dp), fr, nameSize = 28, spoken = "${p.name}. ${p.line()}", among = names, onFocus = onFocus) { onOpen(p) }
    }
}

private fun Provider.line() = "${if (hasFilms && hasSeries) "Films and series" else if (hasFilms) "Films" else "Series"} made for $name, in a page of its own"

/**
 * A provider as a place of its own: the app wears its colours, its logo stands where the page's name does, and its films
 * and series share the rows. It opens under a curtain in the provider's colour while the rows load.
 */
@Composable
fun ProviderScreen(p: Provider) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val apart = graph.settings.foreignApart
    val key = "provider|${graph.store.profile?.id}|${graph.demo}|$apart|${p.name}"
    val loader = rememberLoader(key, initial = RowsMemo.last<List<HomeSection>>(key)) {
        val begun = graph.cachedHome().orEmpty().filter { it.isResumeRow || it.isNextUpRow }.flatMap { it.items }
        graph.catalog.providerRows(p, begun, apart).also { RowsMemo.put(key, it) }
    }
    Box(Modifier.fillMaxSize().background(G.ground)) {
        when (val l = loader.load) {
            Load.Loading -> {}
            is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
            is Load.Ready -> if (l.value.isEmpty()) app.aurora.tv.ui.components.EmptySpot("Nothing here yet", "Your server holds no titles from ${p.name}.", Icons.film)
            else RowsPage(l.value, remember(l.value) { providerLead(l.value) }, key, loader::retry, pageTitle = p.name, browse = {
                if (p.hasSeries) WordDoor("All series") { nav.go(Route.Browse(BrowseFilter(type = "series", title = p.name, preset = p.seriesPreset))) }
                if (p.hasFilms) WordDoor("All films") { nav.go(Route.Browse(BrowseFilter(type = "movie", title = p.name, preset = p.filmsPreset))) }
            }, mark = { Mark(p, Modifier.size(112.dp, 32.dp).semantics { contentDescription = p.name; heading() }, Alignment.CenterStart, small = true) })
        }
        Curtain(p, loader.load != Load.Loading)
    }
}

/** The provider's logo in white, or its name in type where there is none. */
@Composable
private fun Mark(p: Provider, modifier: Modifier, at: Alignment, small: Boolean) {
    val logo = brandLogo(p.name)
    var failed by remember(logo) { mutableStateOf(false) }
    Box(modifier, contentAlignment = at) {
        if (logo == null || failed) { if (small) T(p.name, Type.page, color = G.onArt, maxLines = 1, shadow = true) else MarqueeText(p.name, 40.sp, color = Color.White, maxLines = 1) }
        else {
            val ctx = LocalContext.current
            AsyncImage(remember(logo) { ImageRequest.Builder(ctx).data(logo).crossfade(G.fast).build() }, null, Modifier.fillMaxSize().testTag("mark:${p.name}"), contentScale = ContentScale.Fit, alignment = at, onError = { failed = true })
        }
    }
}

/**
 * The provider's colour over the whole page, with its logo in the middle, from the press until the rows are there. It
 * comes down once: Back from a title finds the page as it was left.
 */
@Composable
private fun Curtain(p: Provider, ready: Boolean) {
    var up by rememberSaveable { mutableStateOf(false) }
    var seen by remember { mutableStateOf(up || Motion.reduced) }
    val size = remember { Animatable(if (Motion.reduced) 1f else 0.86f) }
    if (!up) LaunchedEffect(Unit) { launch { size.animateTo(1f, tween(CURTAIN_MS + 500)) }; delay(CURTAIN_MS.toLong()); seen = true }
    LaunchedEffect(seen, ready) { if (seen && ready) up = true }
    val tint = Color(p.tint)
    AnimatedVisibility(!up, enter = EnterTransition.None, exit = fadeOut(tween(if (Motion.reduced) 0 else G.slow))) {
        Box(Modifier.fillMaxSize().testTag("curtain").clearAndSetSemantics { }.background(Brush.verticalGradient(listOf(tint, tint.copy(alpha = 0.5f).compositeOver(Color.Black)))), contentAlignment = Alignment.Center) {
            Mark(p, Modifier.size(420.dp, 150.dp).graphicsLayer { scaleX = size.value; scaleY = size.value }, Alignment.Center, small = false)
        }
    }
}

/** How long the curtain stays at least, in milliseconds: long enough to be seen, short enough not to be waited for. */
private const val CURTAIN_MS = 700
