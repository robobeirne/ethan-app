package app.aurora.touch

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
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
    val pager = remember(id, env.demo) { Pager { _ -> env.catalog.query(CatalogQuery(personId = id, sort = "release_date", limit = 200)).items to null } }
    SkyBox { Column(Modifier.fillMaxSize()) {
        BackBar("")
        PagedGrid(pager, width, rememberLazyGridState(),
            header = {
                Column(Modifier.padding(bottom = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(shown, p?.photoUrl?.let { env.catalog.imageUrl(it) }, 84)
                        Gap(w = 16.dp)
                        Column(Modifier.weight(1f)) {
                            T(shown, Type.page, maxLines = 2)
                            val life = listOfNotNull(p?.birthDate?.take(4)?.let { "Born $it" + (p.birthplace?.let { b -> " in $b" } ?: "") }, p?.deathDate?.take(4)?.let { "Died $it" }).joinToString(" · ")
                            if (life.isNotEmpty()) T(life, Type.meta, maxLines = 2)
                        }
                    }
                    p?.bio?.takeIf { it.isNotBlank() }?.let { Gap(h = 10.dp); T(it, Type.body, maxLines = 4) }
                    curated?.let { d ->
                        Gap(h = 10.dp)
                        PillButton(if (d.actor) "${d.name}: their films in order" else "${d.name}: every film in order", Icons.Filled.Movie, onClick = { nav.open(Page.Saga(d.id)) })
                    }
                    Gap(h = 10.dp)
                    T("On your server", Type.title)
                }
            },
            caption = { it.year?.toString() },
            empty = "Nothing of theirs here" to "Silo holds no titles with ${shown}.",
        )
    } }
}

/** A collection's titles: one of Silo's own, or one a profile made. */
@Composable
fun CollectionScreen(id: String, name: String, server: Boolean, width: Int) {
    val env = LocalEnv.current
    val pager = remember(id, env.demo) {
        if (server) Pager { _ -> env.catalog.collectionItems(id, 200) to null }
        else Pager { cursor -> env.catalog.personalCollectionItems(id, cursor, 60).let { p -> p.items to p.page?.nextCursor?.takeIf { p.page?.hasMore == true } } }
    }
    SkyBox { Column(Modifier.fillMaxSize()) {
        BackBar(name.ifBlank { "Collection" })
        PagedGrid(pager, width, rememberLazyGridState(), empty = "Nothing here yet" to "This collection holds no titles on your server.")
    } }
}

/** A box set: Silo's films of one franchise, in release order. */
@Composable
fun BoxSetScreen(id: String, libraryId: String?, name: String, width: Int) {
    val env = LocalEnv.current
    val box = rememberLoad(id, env.demo) { env.catalog.boxSetById(id, libraryId) ?: env.catalog.boxSet(id) }
    val set = (box.state as? Load.Done)?.value
    val pager = remember(set) { Pager { _ -> set?.items.orEmpty() to null } }
    SkyBox { Column(Modifier.fillMaxSize()) {
        BackBar(set?.title ?: name)
        when (val s = box.state) {
            Load.Waiting -> Waiting()
            is Load.Failed -> Problem(s.message, onRetry = box::retry)
            is Load.Done -> PagedGrid(pager, width, rememberLazyGridState(),
                header = {
                    val years = listOfNotNull(s.value?.firstYear, s.value?.lastYear).distinct().joinToString(" to ")
                    val line = listOfNotNull(s.value?.movieCount?.takeIf { it > 0 }?.let { "$it films" }, years.takeIf { it.isNotEmpty() }, s.value?.playedCount?.takeIf { it > 0 }?.let { "$it watched" }).joinToString(" · ")
                    Column(Modifier.padding(bottom = 8.dp)) {
                        if (line.isNotEmpty()) T(line, Type.meta)
                        s.value?.overview?.takeIf { it.isNotBlank() }?.let { Gap(h = 6.dp); T(it, Type.body, maxLines = 4) }
                    }
                },
                caption = { it.year?.toString() },
                empty = "Nothing here yet" to "This box set holds no titles on your server.")
        }
    } }
}
