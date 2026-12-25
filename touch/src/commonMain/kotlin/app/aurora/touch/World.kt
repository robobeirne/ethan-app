package app.aurora.touch

import app.aurora.touch.design.Headed
import app.aurora.touch.design.Icons
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.Item
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.design.tap
import app.aurora.touch.library.BrowseFilter
import app.aurora.touch.library.INTERNATIONAL

/** The grid one International tile opens: all of them, newest to the server first. */
fun internationalFilter(films: Boolean) =
    BrowseFilter(type = if (films) "movie" else "series", sort = "added_at", title = if (films) "International films" else "International series", preset = INTERNATIONAL)

/**
 * International, as on the TV: films and series not in English, kept apart from the English
 * pages, as two tiles. Each opens every such title, newest to the server first.
 */
@Composable
fun WorldScreen(width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val load = rememberLoad("international", env.demo, env.store.profile?.id) {
        listOf(true, false).map { films -> runCatching { env.catalog.query(internationalFilter(films).toQuery(foreignApart = true).copy(limit = 24)) }.getOrNull() }
    }
    val pages = (load.state as? Load.Done)?.value
    val wide = isWide(width)
    SkyBox(follow = true) {
        val at = rememberScrollState()
        ToTop { at.animateScrollTo(0) }
        Headed("International", back = false) { Column(Modifier.fillMaxSize().verticalScroll(at)) {
            Column(Modifier.padding(horizontal = G.gutter)) {
            T("Films and series in every language but English, newest to your server first.", Type.body, color = G.inkDim)
            Gap(h = 24.dp)
            val tiles: @Composable (Modifier) -> Unit = { m ->
                listOf(true, false).forEachIndexed { i, films ->
                    val page = pages?.getOrNull(i)
                    WorldTile(if (films) "Films" else "Series", if (films) Icons.film else Icons.tv, page?.items.orEmpty(), page?.total, m) {
                        nav.open(Page.Browse(internationalFilter(films)))
                    }
                }
            }
            if (wide) Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) { tiles(Modifier.weight(1f)) }
            else Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { tiles(Modifier.fillMaxWidth()) }
            }
            // The newest of each, so the page is worth more than its two doors.
            listOf("New films" to 0, "New series" to 1).forEach { (name, i) ->
                pages?.getOrNull(i)?.items?.takeIf { it.isNotEmpty() }?.let { l -> ShelfRow(name, l, env.catalog, wide = false, cardWidth = cardWidthDp(width).dp, onSeeAll = { nav.open(Page.Browse(internationalFilter(i == 0))) }) { nav.open(Page.Title(it.detailTarget, it.title)) } }
            }
            Gap(h = foot(24))
        } }
    }
}

@Composable
private fun WorldTile(name: String, icon: ImageVector, items: List<Item>, total: Int?, modifier: Modifier, onClick: () -> Unit) {
    val env = LocalEnv.current
    val art = items.firstNotNullOfOrNull { it.backdropUrl ?: it.seriesBackdropUrl }
    val count = total?.let { if (it == 1) "1 title" else "$it titles" }
    Box(modifier.aspectRatio(16f / 9f).clip(RoundedCornerShape(G.rCard)).background(G.surface).tap(listOfNotNull("International $name", count).joinToString(", "), null, onClick)) {
        if (art != null) Art(env.catalog.imageUrl(art), name, Modifier.fillMaxSize(), placeholder = Color.Transparent)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)))))
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            Icon(icon, null, Modifier.size(24.dp), tint = Color.White)
            Gap(h = 8.dp)
            T(name, Type.display, color = Color.White, shadow = true)
            if (count != null) T(count, Type.meta, color = Color(0xD9FFFFFF))
        }
    }
}
