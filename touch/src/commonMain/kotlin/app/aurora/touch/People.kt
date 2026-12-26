package app.aurora.touch

import app.aurora.touch.design.Headed
import app.aurora.touch.design.Lands
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.aurora.touch.design.Icons
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.aurora.silo.CatalogQuery
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.T
import app.aurora.touch.design.Type

/**
 * One person, as the TV's page: a face, the years, a few lines of their story, and everything of
 * theirs on the server. A film-maker the app keeps a list for leads to their films in order.
 */
@Composable
fun PersonScreen(id: String, name: String, width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val person = rememberLoad(id, env.demo) { runCatching { env.catalog.person(id) }.getOrNull() }
    val p = (person.state as? Load.Done)?.value
    val shown = p?.name ?: name
    val curated = remember(shown, env.demo) {
        app.aurora.silo.discover.Directors.byName(shown, env.catalog.directors()) ?: app.aurora.silo.discover.Actors.byName(shown, env.catalog.actors())
    }
    val pager = rememberPager("person", id, env.demo, env.store.profile?.id) { _ -> env.catalog.query(CatalogQuery(personId = id, sort = "release_date", limit = 200)).items to null }
    val wide = width >= 840
    SkyBox { Headed(shown) {
        PagedGrid(pager, width, rememberLazyGridState(),
            header = { T("On your server", Type.lead, Modifier.padding(top = if (wide) 0.dp else 32.dp, bottom = 12.dp).semantics { heading() }) },
            aside = {
                val face: @Composable (Int) -> Unit = { size -> Lands(Modifier.size(size.dp), CircleShape) { Avatar(shown, p?.photoUrl?.let { env.catalog.imageUrl(it) }, size) } }
                val life = listOfNotNull(p?.birthDate?.take(4)?.let { "Born $it" + (p.birthplace?.let { b -> " in $b" } ?: "") }, p?.deathDate?.take(4)?.let { "Died $it" }).joinToString(". ")
                Column(Modifier.widthIn(max = 640.dp)) {
                    if (wide) { /* As wide as its column: who this page is about is its picture. */ face((minOf(width * 0.3f, 400f) - 40f).coerceAtMost(windowHigh() * 0.42f).toInt().coerceIn(200, 340)); Gap(h = 24.dp); if (life.isNotEmpty()) T(life, Type.meta, maxLines = 3) }
                    else Row(verticalAlignment = Alignment.CenterVertically) { face(96); Gap(w = 16.dp); if (life.isNotEmpty()) T(life, Type.meta, Modifier.weight(1f), maxLines = 3) }
                    p?.bio?.takeIf { it.isNotBlank() }?.let { Gap(h = 16.dp); T(it, Type.body, maxLines = if (wide) 14 else 5) }
                    curated?.let { d ->
                        Gap(h = 16.dp)
                        PillButton(if (d.actor) "Their films in order" else "Every film in order", Icons.film, onClick = { nav.open(Page.Saga(d.id)) })
                    }
                }
            },
            caption = { it.year?.toString() },
            empty = "Nothing of theirs here" to "Silo holds no titles with ${shown}.",
        )
    } }
}

/** How wide a face in the cast stands, in dp: 80 on a phone; on a page [width] dp wide a small cast of [n] grows until it fills the line, up to twice that. */
internal fun castFace(n: Int, width: Int): Int = if (width < 840 || n == 0) 80 else ((width - 48 + 16) / n - 32).coerceIn(80, 160)

/** A collection's titles: one of Silo's own, or one a profile made. */
@Composable
fun CollectionScreen(id: String, name: String, server: Boolean, width: Int) {
    val env = LocalEnv.current
    val pager = rememberPager("collection", server, id, env.demo, env.store.profile?.id) { cursor ->
        if (server) env.catalog.collectionItems(id, 200) to null
        else env.catalog.personalCollectionItems(id, cursor, 60).let { p -> p.items to p.page?.nextCursor?.takeIf { p.page?.hasMore == true } }
    }
    SkyBox { Headed(name.ifBlank { "Collection" }) {
        PagedGrid(pager, width, rememberLazyGridState(), lead = "First in this collection", empty = "Nothing here yet" to "This collection holds no titles on your server.")
    } }
}

/** A box set: Silo's films of one franchise, in release order. */
@Composable
fun BoxSetScreen(id: String, libraryId: String?, name: String, width: Int) {
    val env = LocalEnv.current
    val box = rememberLoad(id, env.demo) { env.catalog.boxSetById(id, libraryId) ?: env.catalog.boxSet(id) }
    val set = (box.state as? Load.Done)?.value
    val pager = remember(set) { Pager.of(set?.items.orEmpty()) }
    SkyBox { Headed(set?.title ?: name) {
        when (val s = box.state) {
            Load.Waiting -> Waiting()
            is Load.Failed -> Problem(s.message, onRetry = box::retry)
            is Load.Done -> PagedGrid(pager, width, rememberLazyGridState(),
                aside = {
                    val years = listOfNotNull(s.value?.firstYear, s.value?.lastYear).distinct().joinToString(" to ")
                    val line = listOfNotNull(s.value?.movieCount?.takeIf { it > 0 }?.let { "$it films" }, years.takeIf { it.isNotEmpty() }, s.value?.playedCount?.takeIf { it > 0 }?.let { "$it watched" }).joinToString(" · ")
                    val art = s.value?.items?.firstNotNullOfOrNull { it.backdropUrl }
                    Column(Modifier.padding(bottom = 8.dp).widthIn(max = 640.dp)) {
                        if (width >= 840 && art != null) { Art(env.catalog.imageUrl(art), "", Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(G.rPanel))); Gap(h = 16.dp) }
                        if (line.isNotEmpty()) T(line, Type.meta, maxLines = 2)
                        s.value?.overview?.takeIf { it.isNotBlank() }?.let { Gap(h = 8.dp); T(it, Type.body, maxLines = if (width >= 840) 14 else 4) }
                    }
                },
                caption = { it.year?.toString() },
                empty = "Nothing here yet" to "This box set holds no titles on your server.")
        }
    } }
}
