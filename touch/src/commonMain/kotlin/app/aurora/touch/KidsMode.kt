package app.aurora.touch

import app.aurora.touch.design.rippled
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.BoxScope
import app.aurora.touch.design.rim
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aurora.silo.Catalog
import app.aurora.silo.CatalogQuery
import app.aurora.silo.DemoCatalog
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.silo.QueryRule
import app.aurora.silo.discover.Kids
import app.aurora.silo.discover.KidsCatalog
import app.aurora.touch.design.Bones
import app.aurora.touch.design.ChipRow
import app.aurora.touch.design.G
import app.aurora.touch.design.LocalRail
import app.aurora.touch.design.Iced
import app.aurora.touch.design.quiet
import app.aurora.touch.design.Gap
import app.aurora.touch.design.Headed
import app.aurora.touch.design.Icons
import app.aurora.touch.design.Lifted
import app.aurora.touch.design.Look
import app.aurora.touch.design.OnArt
import app.aurora.touch.design.ProgressLine
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.design.glow
import app.aurora.touch.design.lifts
import app.aurora.touch.design.notch
import app.aurora.touch.design.remainingText
import app.aurora.touch.design.rememberCut
import app.aurora.touch.design.rememberLift
import app.aurora.touch.design.sway
import app.aurora.touch.design.tap
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive

/**
 * Kids mode on phones and tablets, by the TV's rules: a child's profile opens pages of its own,
 * and every list in the app goes through the same age check before a screen sees it. The check
 * itself is shared with the TV ([Kids] and [KidsCatalog]).
 */
object KidsMode {
    /** What the player says of a title the age check stops. */
    const val NOT_HERE = "This title is not in Kids mode."
    /** On for the profile in use. */
    var on by mutableStateOf(false)
        internal set
    /** The places of a child's bar. */
    val tabs = listOf(Tab.Home, Tab.Films, Tab.Series, Tab.Search, Tab.MyList)

    private var kept: Pair<Catalog, KidsCatalog>? = null

    fun of(env: TouchEnv): Boolean = when (Prefs.kidsMode) { "on" -> true; "off" -> false; else -> env.store.profile?.isChild == true }

    /** Reads the choice again: at a new profile, and after a change in Settings. */
    fun apply(env: TouchEnv, inLibrary: Boolean) {
        val now = inLibrary && of(env)
        (env.demoCatalog as? DemoCatalog)?.family = now
        if (now != on) { Memo.clear(); SearchMemo.clear(); app.aurora.touch.library.Books.forget() }
        on = now
        Look.child(if (now) Prefs.kidsPlace.id else null)
    }

    /** The player can be the first screen of a new process, with no page before it that read whose app this is. */
    fun ready(env: TouchEnv) { if (!Prefs.isFor(env)) { Prefs.load(env); Roaming.recall(env); apply(env, env.store.profile != null) } }

    /** The same age check for a title kept on this device, with no server asked. */
    fun allows(d: app.aurora.silo.offline.LocalDownload): Boolean = !on || app.aurora.silo.offline.OfflineRules.suits(d, Kids.level(Prefs.kidsLevel))

    /** The same for a title no list of this app has shown, such as the next episode. An answer that does not come is a no. */
    suspend fun allows(env: TouchEnv, item: Item): Boolean = !on || (env.catalog as? KidsCatalog)?.allows(item) == true

    /** [p] opens in Kids mode on this device. */
    fun opensFor(env: TouchEnv, p: app.aurora.silo.Profile): Boolean = when (env.keep["prefs.${p.id}.kidsMode"]) { "on" -> true; "off" -> false; else -> p.isChild }

    /** The pages a child may stand on. Settings is one: only the grown-ups' door leads there, and it closes when the app is left. */
    fun opens(page: Page): Boolean = !on || when (page) { Page.Notifications, Page.History, is Page.Lounge -> false; is Page.Place -> page.tab in tabs || page.tab == Tab.Downloads; else -> true }

    /** A new age limit: nothing read under the old one may show again. */
    fun fresh() { Memo.clear(); SearchMemo.clear(); app.aurora.touch.library.Books.forget() }

    /** [base] itself, or [base] behind the age check. */
    fun over(base: Catalog): Catalog {
        if (!on) return base
        kept?.let { (of, seen) -> if (of === base) return seen }
        return KidsCatalog(base) { Kids.level(Prefs.kidsLevel) }.also { kept = base to it }
    }
}

/** What each choice of Kids mode means, in the TV's words. */
val KIDS_MODES = listOf("auto" to "On for kids profiles", "on" to "On", "off" to "Off")

/** One row of the kids' Home. A [wide] row holds what the child was watching. */
class KidsRow(val id: String, val title: String, val items: List<Item>, val wide: Boolean = false)

/** The rows of the kids' Home, as the TV asks for them: a title shows once, and a row needs three. */
suspend fun kidsRows(catalog: Catalog): List<KidsRow> = coroutineScope {
    val resume = async {
        runCatching { tidyHome(catalog.home()).filter { it.id == CW_FILMS || it.id == CW_SERIES }.flatMap { it.items }.sortedByDescending { it.progressUpdatedAt.orEmpty() } }.getOrDefault(emptyList())
    }
    val asked = Kids.homeRows(Kids.level(Prefs.kidsLevel)).map { r -> async { r to runCatching { catalog.query(r.query).items } } }
    val seen = HashSet<String>()
    val out = ArrayList<KidsRow>()
    resume.await().takeIf { it.isNotEmpty() }?.let { out += KidsRow("resume", "Continue watching", it.take(12), wide = true) }
    val answers = asked.awaitAll()
    // Not one answer: the page says so and offers Try again, and does not claim to be empty.
    if (out.isEmpty() && answers.all { it.second.isFailure }) answers.first().second.getOrThrow()
    for ((row, got) in answers) {
        val fresh = got.getOrDefault(emptyList()).filter { seen.add(it.id) }.take(18)
        if (fresh.size >= 3) out += KidsRow(row.id, row.title, fresh)
    }
    out
}

/** The most of a wide page's width its big picture takes; its words stand in the rest. */
private const val BESIDE = 0.66f

/** How much larger a child's cards stand on a tablet. */
private const val WIDE_CARD = 1.25f

/** How a place sets out its Home: the shape of the cards in its rows. The name of the big picture and its Play stand on the picture in all five, so a child finds them where they were in the last one. */
private class Room(val ratio: Float, val wide: Dp)

/** Five places, five rooms, one rule for what hangs in them: the film's clear picture with its name in the place's own round letters. Tall pillows at bedtime, round windows in the sea and in space, wide leaves in the jungle, square biscuits in the shop. */
private fun roomOf(scene: app.aurora.silo.look.Scene): Room = when (scene) {
    app.aurora.silo.look.Scene.Sea -> Room(1f, 156.dp)
    app.aurora.silo.look.Scene.Space -> Room(1f, 156.dp)
    app.aurora.silo.look.Scene.Jungle -> Room(4f / 3f, 176.dp)
    app.aurora.silo.look.Scene.Sweets -> Room(4f / 5f, 144.dp)
    app.aurora.silo.look.Scene.City -> Room(4f / 3f, 176.dp)
    app.aurora.silo.look.Scene.Blocks -> Room(1f, 156.dp)
    else -> Room(2f / 3f, 136.dp)
}

/** The kids' Home: a hello, one big picture to tap first, then rows of cards cut to the shape of the place. */
@Composable
fun KidsHomeScreen(width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val plays by env.playbacks.collectAsState()
    val load = rememberLoad(env.store.profile?.id, env.demo, Prefs.kidsLevel, plays, memo = "kids-home:${env.demo}:${env.store.profile?.id}:${Prefs.kidsLevel}") { kidsRows(env.catalog).sure(env.catalog) { it.isEmpty() } }
    val wide = width >= 600
    val kept = rememberOffline()?.ready.orEmpty()
    val list = rememberLazyListState()
    ToTop { list.animateScrollToItem(0) }
    fun episodes(d: app.aurora.silo.offline.LocalDownload, name: String) = nav.open(Page.Downloaded(d.contentId, name))
    fun open(item: Item, resume: Boolean) {
        // What was being watched carries on at once; anything else opens its page.
        if (resume && !env.demo) env.play(item, PlayRequest(item.playTarget)) else nav.open(Page.Title(item.detailTarget, item.title))
    }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var starting by remember { mutableStateOf(false) }
    /** The big Play keeps its word, begun or not. Of a series it plays the next episode, or its first. */
    fun begin(item: Item) {
        if (starting) return
        if (env.demo || !item.isSeries || item.playContentId != null) return env.start(item, PlayRequest(item.playTarget))
        starting = true
        scope.launch {
            try {
                val id = firstToPlay(env.catalog, item)
                if (id == null) Notice.show("There is nothing to play here yet.") else env.start(item, PlayRequest(id))
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { Notice.show(NO_REACH) } finally { starting = false }
        }
    }
    // Two rows of cards run over the foot of this page, so nothing grows there.
    // Where the place is a picture, the page opens on it. It steps back over the first stretch of the way down.
    val stretch = with(androidx.compose.ui.platform.LocalDensity.current) { 220.dp.toPx() }
    val stage = remember(list, stretch) { app.aurora.touch.design.Stage { if (list.firstVisibleItemIndex > 0) 0f else 1f - list.firstVisibleItemScrollOffset / stretch } }
    androidx.compose.runtime.CompositionLocalProvider(app.aurora.touch.design.LocalCovered provides wide, app.aurora.touch.design.LocalStage provides stage) { SkyBox {
        when (val s = load.state) {
            Load.Waiting -> Column { KidsHeader(wide); Waiting(bones = Bones.Shelves) }
            // What is on the device plays without the server: it comes first, and what went wrong after it.
            is Load.Failed -> if (kept.isEmpty()) Column { KidsHeader(wide); Problem(s.message, onRetry = load::retry) }
            else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = foot(24))) {
                item(key = "head") { KidsHeader(wide) }
                item(key = "ready") { ReadyRow(onSeries = ::episodes) { KidsRowHead(READY, G.marks.last()) } }
                item(key = "problem") { Problem(s.message, Modifier.padding(top = 24.dp).height(420.dp), onRetry = load::retry) }
            }
            is Load.Done -> {
                val rows = s.value.map { it to Changed.left(it.items, it.wide) }.filter { it.second.isNotEmpty() }
                // The big picture: what was being watched, else the first that is new to the child.
                val hero = rows.firstOrNull()?.let { (row, items) -> (items.firstOrNull { it.backdropUrl != null || it.seriesBackdropUrl != null } ?: items.first()) to row.wide }
                val room = roomOf(G.scene)
                LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = foot(24))) {
                    item(key = "head") { KidsHeader(wide) }
                    if (hero == null) item(key = "empty") {
                        EmptyNote("Nothing here yet", "These pages show films and series for ${Kids.level(Prefs.kidsLevel).label.lowercase()}. A grown-up can change the age under Grown-ups.", Modifier.height(420.dp), Icons.kids)
                    } else item(key = "hero") { KidsHero(hero.first, hero.second, wide, room, { begin(hero.first) }) { open(hero.first, hero.second) } }
                    if (kept.isNotEmpty()) item(key = "ready") { ReadyRow(Modifier.padding(top = 24.dp), onSeries = ::episodes) { KidsRowHead(READY, G.marks.last()) } }
                    rows.forEachIndexed { i, (row, all) ->
                        val items = all.filter { it.id != hero?.first?.id }
                        if (items.isNotEmpty()) item(key = row.id) {
                            Column(Modifier.padding(top = 24.dp)) {
                                KidsRowHead(row.title, G.marks[i % G.marks.size])
                                Gap(h = 12.dp)
                                LazyRow(contentPadding = PaddingValues(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    items(items, key = { it.id }) { item -> KidsCard(item, row.wide, if (wide) WIDE_CARD else 1f, room) { open(item, row.wide) } }
                                }
                            }
                        }
                    }
                }
            }
        }
    } }
}

/** The episode a series goes on with: the server's own answer, else the first one not seen yet, else its first. */
internal suspend fun firstToPlay(catalog: Catalog, series: Item): String? {
    catalog.item(series.detailTarget).playContentId?.let { return it }
    val seasons = catalog.seasons(series.detailTarget).filter { !it.isSpecials && it.number > 0 }.sortedBy { it.number }
    var first: Item? = null
    for (s in seasons) for (e in catalog.episodes(series.detailTarget, s.number)) { if (first == null) first = e; if (!Changed.played(e)) return e.id }
    return first?.id
}

/** The name of a child's row, behind a dot in one of the place's colours. */
@Composable
private fun KidsRowHead(title: String, dot: Color) = Row(Modifier.padding(horizontal = G.gutter), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(12.dp).clip(CircleShape).background(dot))
    Gap(w = 8.dp)
    T(title, Type.lead, Modifier.semantics { heading() }, maxLines = 2)
}

/** What a cupcake on its icing needs over the picture more than who sits on a bare edge. */
private val SWEET_AIR = 16.dp

/** Who this is for, and the door for grown-ups. */
@Composable
private fun KidsHeader(wide: Boolean) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val name = env.store.profile?.name
    Column(Modifier.fillMaxWidth().padding(top = app.aurora.touch.design.topRoom() + 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = G.gutter, end = G.gutter), verticalAlignment = Alignment.CenterVertically) {
            app.aurora.touch.design.Face(name, if (wide) 64.dp else 48.dp)
            Gap(w = 12.dp)
            T(name?.let { "Hi, $it!" } ?: "Hi!", Type.page, Modifier.weight(1f).semantics { heading() }, maxLines = 1)
            // The door to the five places: a child may change the room alone.
            Box(Modifier.size(48.dp).tap("Change the place", null) { nav.open(Page.Places) }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(40.dp).quiet(CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.brush, null, Modifier.size(22.dp), tint = G.ink) }
            }
            Gap(w = 8.dp)
            GrownUpsButton()
        }
        // Room for the head of whoever sits on the picture, with air over it. The icing lifts whoever stands on that.
        // A picture shows what it has here, between the greeting and the first card.
        Gap(h = if (app.aurora.touch.design.pictured) (if (wide) 88.dp else (screenHigh() * 0.20f).dp) else (if (wide) 72.dp else 52.dp) + (if (app.aurora.touch.design.iced) SWEET_AIR else 0.dp))
    }
}

/** The one big picture of a child's Home, cut to the place's shape and lit by its light. It moves the way the place moves, for a moment, when the page opens. */
@Composable
private fun KidsHero(item: Item, resume: Boolean, wide: Boolean, room: Room, onPlay: () -> Unit, onTap: () -> Unit) {
    val env = LocalEnv.current
    val lift = rememberLift(item)
    val shape = rememberCut()
    var mood by remember(item.id) { mutableStateOf<Color?>(null) }
    val name = if (item.isEpisode) item.seriesTitle ?: item.title else item.title
    val line = if (resume) remainingText(item)?.let { l -> (item.episodeLabel?.takeIf { item.isEpisode }?.let { "$it, " } ?: "") + l } ?: "Resume" else if (item.isSeries) "Series" else "Film"
    val art = env.catalog.imageUrl((item.seriesBackdropUrl.takeIf { item.isEpisode } ?: item.backdropUrl) ?: item.posterUrl)
    // On a wide page the words stand beside the picture, on a phone on its foot: the same place in every world.
    val beside = wide
    val over = !beside
    // The picture takes what a head and one row with its name leave, so that row stands whole on the first screen. A wide one is twice as wide as it is high and no flatter, so a pillow stays a pillow.
    val left = windowHigh().dp - app.aurora.touch.design.topRoom() - 210.dp - room.wide * WIDE_CARD / room.ratio - foot(12) - (if (app.aurora.touch.design.iced) 16.dp + SWEET_AIR else 0.dp)
    val high = if (wide) minOf(left, ((windowWide() - LocalRail.current - 64f) * BESIDE / 2f).dp).coerceIn(150.dp, 460.dp) else (screenHigh() * 0.29f).coerceIn(190f, 300f).dp
    val whole = Modifier.fillMaxWidth().lifts(lift).tap(listOf(name, line).joinToString(", "), { CardMenu.open(item, resume = resume) }, if (resume) "Play" else "Open", onTap).padding(horizontal = G.gutter)
    val picture: @Composable (Modifier) -> Unit = { m ->
        Box(m.height(high).sway(true)) {
            // The parrot is tall and a cupcake stands on the icing: both are smaller, so their heads stay clear of the Grown-ups button.
            val parrot = G.scene == app.aurora.silo.look.Scene.Jungle; val iced = app.aurora.touch.design.iced
            val sitter: @Composable () -> Unit = { app.aurora.touch.design.SceneSitter(Modifier.align(Alignment.TopEnd).padding(end = if (wide) 40.dp else if (parrot) 24.dp else 12.dp), if (iced) (if (wide) 0.78f else 0.58f) else if (wide) 0.92f else if (parrot) 0.56f else 0.70f, up = 0.dp) }
            // Sweets stand behind the icing, their sticks in it; whoever else sits here sits in front.
            if (app.aurora.touch.design.iced) sitter()
            // The picture lights what is round it in its own colours: itself once more behind, out of focus, over a lamp's light.
            if (!app.aurora.touch.design.iced) {
                Box(Modifier.matchParentSize().glow(shape, G.halo, 0.8f))
                if (app.aurora.touch.design.canFrost) Art(art, "", Modifier.matchParentSize().blur(22.dp, androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded).clip(shape).graphicsLayer { alpha = 0.7f }, grey = G.mono)
            }
            Lifted(lift, Modifier.fillMaxSize(), shape) {
                app.aurora.touch.design.HeroArt(art, name, Modifier.fillMaxSize(), androidx.compose.ui.geometry.Rect(0.3f, 0.2f, 0.8f, if (over) 0.55f else 0.7f), app.aurora.touch.design.Melt(), grey = G.mono, onSeen = { it.mood?.let { m -> mood = m } })
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.42f to Color.Transparent, 1f to G.artShade.copy(alpha = if (over) 0.86f else 0.4f))))
                if (over) OnArt { Column(Modifier.align(Alignment.BottomStart).padding(start = 32.dp, end = 96.dp, bottom = 24.dp)) {
                    T(name, Type.page, maxLines = 2, shadow = true); T(line, Type.fact, maxLines = 1, shadow = true)
                } }
                if (over) HeroPlay(name, Modifier.align(Alignment.BottomEnd).padding(24.dp), onTap = onPlay)
                Changed.progress(item)?.let { ProgressLine(it, Modifier.align(Alignment.BottomCenter).padding(horizontal = 32.dp, vertical = 12.dp).fillMaxWidth(), height = 6.dp) }
                Iced(24.dp)
                KidsRim(shape, mood)
            }
            // The moon, the fish, the rocket or the parrot sits on the picture's edge, most of it outside, whole and clear of every word.
            if (!app.aurora.touch.design.iced) sitter()
        }
    }
    if (beside) Row(whole, verticalAlignment = Alignment.Bottom) {
        picture(Modifier.width(high * 2))
        Gap(w = 32.dp)
        Column(Modifier.weight(1f).padding(bottom = 16.dp)) {
            // Large enough to stand up to the picture beside it.
            val room = windowWide() - LocalRail.current
            T(name, if (room >= 960 && name.length <= 24) Type.display else Type.page, maxLines = 3); T(line, Type.fact, Modifier.padding(top = 4.dp), maxLines = 1)
            Gap(h = 24.dp); HeroPlay(name, Modifier, large = true, onTap = onPlay)
        }
    } else Box(whole) { picture(Modifier.fillMaxWidth()) }
}

@Composable
private fun HeroPlay(name: String, modifier: Modifier, large: Boolean = false, onTap: () -> Unit) = Box(modifier.size(if (large) 88.dp else 56.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onTap).semantics { contentDescription = "Play $name" }.background(G.main), contentAlignment = Alignment.Center) { Icon(Icons.play, null, Modifier.size(if (large) 48.dp else 32.dp), tint = G.onMain) }

/** A card cut to the shape of the place it hangs in, its name in round type on its foot, clear of the scene behind the page. Under a finger it lights and moves the way its place moves. */
@Composable
private fun KidsCard(item: Item, wide: Boolean, scale: Float, room: Room, onTap: () -> Unit) {
    val env = LocalEnv.current
    val w = (if (wide) 232.dp else room.wide) * scale
    val h = if (wide) w * 0.5625f else w / room.ratio
    val name = if (item.isEpisode) item.seriesTitle ?: item.title else item.title
    val under = if (item.isEpisode) item.episodeLabel else null
    val shape = rememberCut()
    var mood by remember(item.id) { mutableStateOf<Color?>(null) }
    val lift = rememberLift(item)
    val scenic = (item.seriesBackdropUrl.takeIf { item.isEpisode } ?: item.backdropUrl)
    Column(Modifier.width(w).lifts(lift).tap(listOfNotNull(name, under, "series".takeIf { item.isSeries }).joinToString(", "), { CardMenu.open(item, resume = wide) }, if (wide) "Play" else "Open", onTap)) {
        Box(Modifier.size(w, h).sway(lift.down)) {
            if (lift.down) Box(Modifier.matchParentSize().glow(shape, G.halo))
            Lifted(lift, Modifier.fillMaxSize(), shape) {
                val art = env.catalog.imageUrl(scenic ?: item.posterUrl ?: item.seriesPosterUrl)
                // Where the shape shows less than the whole picture it shows what the picture is of, with air over it and the name's foot free.
                if (scenic == null) Art(art, name, Modifier.fillMaxSize())
                else app.aurora.touch.design.HeroArt(art, name, Modifier.fillMaxSize(), androidx.compose.ui.geometry.Rect(0.3f, 0.26f, 0.7f, if (wide) 0.7f else 0.56f), app.aurora.touch.design.Melt(), grey = G.mono, onSeen = { it.mood?.let { m -> mood = m } })
                if (wide) {
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color(0x99000000))))
                    Box(Modifier.align(Alignment.Center).size(48.dp).clip(CircleShape).background(G.main), contentAlignment = Alignment.Center) { Icon(Icons.play, null, Modifier.size(28.dp), tint = G.onMain) }
                    // Clear of the corners, whatever the card's cut.
                    Changed.progress(item)?.let { ProgressLine(it, Modifier.align(Alignment.BottomCenter).padding(horizontal = 32.dp, vertical = 12.dp).fillMaxWidth(), height = 6.dp) }
                }
                OnArt {
                    if (!wide) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.44f to Color.Transparent, 1f to G.artShade.copy(alpha = 0.88f))))
                    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = if (wide && Changed.progress(item) != null) 24.dp else 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        T(listOfNotNull(name, under.takeIf { wide }).joinToString("  "), Type.title, maxLines = if (wide) 1 else 2, align = androidx.compose.ui.text.style.TextAlign.Center, shadow = true)
                    }
                }
                Iced(16.dp)
                KidsRim(shape, mood)
            }
        }
    }
}

/** The lit rim of a card in the dark places: a porthole's ring, a window in space. It keeps the card's foot from sinking into the page. */
@Composable
internal fun BoxScope.KidsRim(shape: androidx.compose.ui.graphics.Shape, own: Color? = null) {
    if (G.light) return
    val space = G.scene == app.aurora.silo.look.Scene.Space
    // Under water the light lies on the ring in ripples, brightest at the top where it falls in.
    if (G.scene == app.aurora.silo.look.Scene.Sea) {
        Box(Modifier.matchParentSize().rippled(shape))
        return
    }
    Box(Modifier.matchParentSize().rim(shape, androidx.compose.ui.graphics.lerp(own?.takeIf { space } ?: G.halo, Color.White, 0.5f).copy(alpha = if (space) 0.62f else 0.34f), if (space) 2.dp else 1.5.dp))
}

/** The kinds a child can choose by, with the words of a child. */
private val KINDS = listOf("Everything" to null, "Cartoons" to "Animation", "Adventures" to "Adventure", "Funny" to "Comedy", "Family" to "Family", "Magic" to "Fantasy", "Music" to "Music")

/** Every film or series for this child, by kind. */
@Composable
fun KidsTypeScreen(films: Boolean, width: Int) {
    val env = LocalEnv.current
    var kind by rememberSaveable(films) { mutableStateOf<String?>(null) }
    val pager = rememberPager("kids-type", films, kind, env.demo, env.store.profile?.id, Prefs.kidsLevel) { cursor ->
        val rules = listOfNotNull(kind?.let { QueryRule("genre", "is", JsonPrimitive(it)) })
        val p = env.catalog.query(CatalogQuery(type = if (films) "movie" else "series", rules = rules, sort = "added_at", desc = true, cursor = cursor, limit = 60, skipTotal = true))
        p.items to p.page?.nextCursor?.takeIf { p.page?.hasMore == true }
    }
    val grid = rememberLazyGridState()
    ToTop { grid.animateScrollToItem(0) }
    SkyBox { Headed(if (films) "Films" else "Series", back = false) { Column(Modifier.fillMaxSize()) {
        ChipRow(Modifier.padding(vertical = 8.dp)) {
            KINDS.forEachIndexed { i, (word, genre) -> KindChip(word, G.marks[i % G.marks.size], kind == genre) { kind = genre } }
        }
        // The same cards as on the child's own Home, cut to the place, as many as stand side by side at their size.
        val room = roomOf(G.scene)
        val gap = 16.dp
        val across = ((width.dp - G.gutter * 2 + gap) / (room.wide * (if (isWide(width)) 1.1f else 0.92f) + gap)).toInt().coerceAtLeast(2)
        val each = (width.dp - G.gutter * 2 - gap * (across - 1)) / across
        val nav = LocalNav.current
        PagedGrid(pager, width, grid, empty = "Nothing here yet" to "Try another kind.", cell = Cell(across, gap) { item ->
            KidsCard(item, wide = false, scale = each / room.wide, room) { nav.open(Page.Title(item.detailTarget, item.title)) }
        })
    } } }
}

/** A kind to choose by, in one of the place's own clear colours: a ring of it at rest, full of it when chosen. */
@Composable
private fun KindChip(word: String, tint: Color, on: Boolean, onTap: () -> Unit) {
    Box(
        Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onTap).semantics { contentDescription = word; this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = on }
            .clip(G.pill).background(if (on) tint else G.ground.copy(alpha = 0.6f)).border(2.dp, tint, G.pill).padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { T(word, Type.title, color = if (on) G.on(tint) else G.ink, maxLines = 1) }
}

/** "Grown-ups": a sum, then the three things a child should not do alone. */
@Composable
private fun GrownUpsButton() {
    Row(
        Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { GrownUps.asking = true }.semantics { contentDescription = "Grown-ups" }
            .padding(vertical = 4.dp).clip(RoundedCornerShape(G.rPanel)).background(G.fill(0.18f)).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.lock, null, Modifier.size(16.dp), tint = G.ink)
        Gap(w = 8.dp)
        T("Grown-ups", Type.label, maxLines = 1)
    }
}

/** On the Kids page of a grown-up's app: one tap makes it a child's, and says that it was not one before. */
@Composable
internal fun HandOver() {
    if (KidsMode.on) return
    val env = LocalEnv.current
    val nav = LocalNav.current
    Column(Modifier.padding(horizontal = G.gutter, vertical = 8.dp)) {
        app.aurora.touch.design.PillButton("Hand over to a child", Icons.lock, onClick = { GrownUps.handOver(env, nav) })
        Gap(h = 4.dp)
        T("Turns on Kids mode: only what is right for a child, until you turn it off.", Type.meta, maxLines = 3)
    }
}

/** A sum only a grown-up answers at a glance, the TV's own: from 6 to 9, never a square, so the answer has two digits. */
class GrownUpSum(val a: Int, val b: Int) {
    val answer: Int get() = a * b
    val text: String get() = "$a × $b"
    companion object {
        fun of(seed: Long): GrownUpSum {
            val pairs = listOf(6 to 7, 6 to 8, 6 to 9, 7 to 8, 7 to 9, 8 to 9)
            val (a, b) = pairs[((seed % pairs.size) + pairs.size).toInt() % pairs.size]
            return if (seed % 2 == 0L) GrownUpSum(a, b) else GrownUpSum(b, a)
        }
    }
}

internal object GrownUps {
    var asking by mutableStateOf(false)
    private var passed by mutableStateOf(false)
    /** The account's password was right: with no PIN and no screen lock it opens the whole list. */
    private var proved by mutableStateOf(false)
    private const val PIN_ASKED = "kids.pin.asked"
    fun wasAsked(env: TouchEnv): Boolean = env.keep[PIN_ASKED] != null
    /** What waits behind the pad, for one act alone. [simple]: the pad of Simple mode. */
    private class Once(val simple: Boolean, val then: () -> Unit)
    private var once by mutableStateOf<Once?>(null)
    /** Change server, asked for from the grown-ups' list. */
    private var moving by mutableStateOf(false)
    /** True for the moment in which the door itself opens Settings. */
    internal var through = false
        private set

    /**
     * One act behind the door, and nothing else: the PIN opens it, else this device's lock, else the account's password.
     * A sum is not enough here. The demo has no password: there it is.
     */
    fun ask(env: TouchEnv, line: String, then: () -> Unit) {
        val lock = env.deviceLock()
        when {
            Prefs.simple -> once = Once(true, then)
            Prefs.grownPin.isNotEmpty() || env.demo && lock == null -> once = Once(false, then)
            lock != null -> lock(then)
            else -> Proof.password(line, then)
        }
    }
    /** What follows the PIN that is asked for before Kids mode begins, while that pad stands. */
    private var offered by mutableStateOf<(() -> Unit)?>(null)

    /**
     * Runs [then], which begins Kids mode. Where there is no PIN one is asked for first, and Cancel leaves all as it was: in Kids mode itself
     * nobody sets one, or a child could lock the grown-ups out. With a screen lock on the device once is
     * enough, unless a grown-up is here to [hand] it over; with neither it is asked for each time, for then
     * nothing opens the grown-ups' door.
     */
    fun before(env: TouchEnv, hand: Boolean = false, then: () -> Unit) {
        if (Prefs.grownPin.isEmpty() && (hand || !env.demo && (env.keep[PIN_ASKED] == null || env.deviceLock() == null))) { offered = then } else then()
    }
    private fun toProfiles(env: TouchEnv, nav: Nav) { env.store.profile = null; env.store.profileToken = null; nav.reset(Gate.Profiles) }
    fun drop() { shut(); offered = null }
    /** The app left the screen: the door closes behind whoever had it open. */
    fun shut() { asking = false; passed = false; proved = false; once = null; moving = false }

    /** That pad, drawn by the app's root: the page that turned Kids mode on is gone by then. */
    @Composable
    fun Offer() {
        val env = LocalEnv.current
        val then = offered ?: return
        val lock = env.deviceLock() != null
        PinSetUp("Set a PIN before you hand it over", "Choose four digits a child won't guess. They open Settings, Switch profile and Sign out." + if (lock) "" else " Without them, and with no screen lock on this device, only your Silo password does.", { offered = null }, later = if (lock) "Use the screen lock for now" else "Go on without a PIN", without = { env.keep[PIN_ASKED] = "1"; then() }) {
            env.keep[PIN_ASKED] = "1"; then()
            Prefs.chooseGrownPin(it); Notice.show("The PIN opens the grown-ups' door now")
        }
    }
    /** Tests set it, so the sum is known. */
    var seed: () -> Long = { kotlin.time.Clock.System.now().toEpochMilliseconds() }

    /** Kids mode on, Home in view, and a PIN asked for where there is none: the phone goes to the child now. */
    fun handOver(env: TouchEnv, nav: Nav) {
        before(env, hand = true) {
            // Nothing a grown-up left open on any tab stays open for the child.
            Prefs.chooseKidsMode("on"); KidsMode.apply(env, true); nav.anew()
            Notice.show("Kids mode is on. Grown-ups, on Home, leads back.")
        }
    }

    /**
     * What a child must not do alone, a PIN not being set: this device's own screen lock opens it, Switch
     * profile too. A child who knows the times table passes a sum, so where there is neither PIN nor lock
     * the sum opens nothing that could harm, and the account's password the rest: see [Harmless].
     */
    fun guarded(env: TouchEnv, act: () -> Unit) { val lock = env.deviceLock(); if (Prefs.grownPin.isEmpty() && lock != null) lock(act) else act() }

    /** The pad before anything a child should not do alone: the PIN when there is one, else a sum. */
    @Composable
    fun Door(onClose: () -> Unit, onPass: () -> Unit) {
        val forgot = rememberForgotPin(simple = false, then = onPass)
        val pin = Prefs.grownPin
        val sum = remember { GrownUpSum.of(seed()) }
        if (pin.isNotEmpty()) PadSheet("Grown-ups only", "Enter the PIN", SimpleLock.DIGITS, hide = true, guard = "grown", forgot = forgot, onClose = onClose) { typed ->
            if (!SimpleLock.opens(pin, typed)) "Wrong PIN. Try again." else { onPass(); null }
        } else PadSheet("Grown-ups only", "What is ${sum.text}?", 2, guard = "grown", onClose = onClose) { typed ->
            if (typed.toIntOrNull() != sum.answer) "Not quite. What is ${sum.text}?" else { onPass(); null }
        }
    }

    /** The pad of Simple mode. */
    @Composable
    fun SimpleDoor(line: String, forgot: () -> Unit, onClose: () -> Unit, onPass: () -> Unit) = PadSheet("Grown-ups", line, SimpleLock.DIGITS, hide = true, guard = "simple", forgot = forgot, onClose = onClose) { pin ->
        if (!SimpleLock.opens(Prefs.simplePin, pin)) "Wrong PIN. Try again." else { onPass(); null }
    }

    /** Drawn by the app's root: a child finds the door on every page that says ask a grown-up. */
    @Composable
    fun Host() {
        val env = LocalEnv.current
        val nav = LocalNav.current
        val leave = rememberSignOut()
        // A question a grown-up left open, "Sign out?" say, goes with them.
        OnLeave { if (Locked.on(env, nav.gate)) Ask.drop(); shut() }
        // With the device's own lock behind each line, the list itself opens at once.
        val lock = Prefs.grownPin.isEmpty() && env.deviceLock() != null
        LaunchedEffect(asking, lock) { if (asking && lock) { asking = false; passed = true } }
        once?.let { o ->
            val pass = { once = null; o.then() }
            if (o.simple) SimpleDoor("Enter the PIN", rememberForgotPin(simple = true, then = pass), { once = null }, pass) else Door({ once = null }, pass)
        }
        if (moving) ServerSheet({ moving = false }) { Fresh.ask() }
        if (asking && !lock) Door({ asking = false }) { asking = false; passed = true }
        // The demo is nobody's child: there the sum opens all of it.
        if (passed && Prefs.grownPin.isEmpty() && !lock && !env.demo && !proved) Harmless(env, nav) { passed = false }
        else if (passed) ActSheet(listOfNotNull(
            // A grown-up who turned it on by hand turns it off here; a child's own profile has it by right.
            Act("Turn off Kids mode", Icons.kids) { guarded(env) {
                val name = env.store.profile?.name ?: "this profile"
                val was = Prefs.kidsMode; val whose = env.store.profile?.id
                Prefs.chooseKidsMode("off"); KidsMode.apply(env, true); nav.to(Tab.Home)
                Notice.undoable("Kids mode is off for $name", undo = { if (env.store.profile?.id == whose) { Prefs.chooseKidsMode(was); KidsMode.apply(env, true); nav.anew() } }, commit = null)
            } }.takeIf { Prefs.kidsMode == "on" || env.store.profile?.isChild == true },
            Act("Switch profile", Icons.person) { guarded(env) { toProfiles(env, nav) } },
            Act("Settings", Icons.gear) { guarded(env) { through = true; nav.open(Page.Settings()); through = false } },
            Act("Change server", Icons.globe) { guarded(env) { moving = true } }.takeIf { !env.demo && env.builtInServer.isBlank() },
            Act(if (env.demo) "Leave the demo" else "Sign out", Icons.leave) { guarded(env) { leave() } },
        ), { passed = false; proved = false }) { T("Grown-ups", Type.lead, Modifier.padding(start = 24.dp, top = 24.dp, bottom = 4.dp)) }
    }

    /**
     * Neither a PIN nor a screen lock: what the sum may open. Another child's profile, where its pages are a
     * child's too and its age limit no higher than this one's. The password of the account opens the rest.
     */
    @Composable
    private fun Harmless(env: TouchEnv, nav: Nav, onClose: () -> Unit) {
        val mine = env.store.profile?.id
        val load = rememberLoad("harmless", mine) { env.catalog.profiles().filter { p -> p.id != mine && p.isChild && !p.hasPin && KidsMode.opensFor(env, p) && Kids.level(Prefs.levelOf(p.id)) <= Kids.level(Prefs.kidsLevel) } }
        ActSheet((load.state as? Load.Done)?.value.orEmpty().map { p -> Act("Switch to ${p.name}", Icons.person) { env.store.profileToken = null; env.store.profile = p; nav.reset(Gate.Library) } } +
            Act("Use the Silo password", Icons.lock) { Proof.password("It opens Settings, the other profiles, Change server, Sign out and the way out of Kids mode.") { proved = true; passed = true } }, onClose) {
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp)) {
                T("Grown-ups", Type.lead)
                Gap(h = 8.dp)
                T("Your Silo password opens Settings, the other profiles and Sign out. With a PIN, or a screen lock on this device, there is nothing to type.", Type.body, maxLines = 8)
            }
        }
    }
}

/**
 * Wrong tries at each pad. After three the pad rests, and each rest is longer than the one before, so
 * nobody guesses their way in. The count and the end of the rest are kept on the device: closing the app
 * gives no fresh tries. While the app runs a rest goes by a clock that nobody can set.
 */
object PadGuard {
    const val TRIES = 3
    const val REST = 30
    /** The rests in a row, in seconds. The last one repeats. */
    val RESTS = listOf(REST, 60, 5 * 60, 15 * 60, 60 * 60)
    /** What is written down of a pad: wrong tries since the last rest, how many rests, and when the last one ends and began. */
    private class Tally(val wrong: Int = 0, val rests: Int = 0, val until: Long = 0, val from: Long = 0) { val text get() = "$wrong,$rests,$until,$from" }
    private val until = HashMap<String, kotlin.time.TimeMark>()
    /** Where the counts are kept. [Prefs.load] sets it. */
    internal var keep: Keep = Keep.Memory
        set(v) { if (v !== field) { until.clear(); clock = kotlin.time.TimeSource.Monotonic }; field = v }
    /** Tests set their own clocks. */
    var clock: kotlin.time.TimeSource = kotlin.time.TimeSource.Monotonic
    var wall: () -> Long = { kotlin.time.Clock.System.now().toEpochMilliseconds() }

    private fun key(id: String) = "pad.$id"
    private fun read(id: String): Tally = keep[key(id)]?.split(',')?.mapNotNull { it.toLongOrNull() }?.takeIf { it.size == 4 }?.let { Tally(it[0].toInt(), it[1].toInt(), it[2], it[3]) } ?: Tally()

    fun left(id: String): Int {
        until[id]?.let { return ((-it.elapsedNow().inWholeMilliseconds + 999) / 1000).toInt().coerceAtLeast(0) }
        val t = read(id)
        val now = wall()
        // A clock set back to before the rest began does not end it, nor make it longer than it was.
        return ((t.until - now.coerceAtLeast(t.from) + 999) / 1000).toInt().coerceAtLeast(0)
    }
    /** How long the rest that runs now is in all. */
    fun whole(id: String): Int = RESTS[(read(id).rests - 1).coerceIn(RESTS.indices)]
    fun missed(id: String) {
        val t = read(id)
        if (t.wrong + 1 < TRIES) { keep[key(id)] = Tally(t.wrong + 1, t.rests, t.until, t.from).text; return }
        val rest = RESTS[t.rests.coerceIn(RESTS.indices)]
        until[id] = clock.markNow() + with(kotlin.time.Duration) { rest.seconds }
        keep[key(id)] = Tally(0, t.rests + 1, wall() + rest * 1000L, wall()).text
    }
    fun opened(id: String) { keep[key(id)] = null; until.remove(id) }
    /** The app starts again, as far as this pad knows: only what is written down is left. */
    fun restart() { until.clear() }

    /** "30 seconds", "5 minutes": how long to wait, rounded up. */
    fun words(seconds: Int): String = if (seconds <= 90) "$seconds second${if (seconds == 1) "" else "s"}" else "${(seconds + 59) / 60} minutes"
    /** The same in the ring: "30", or "4:59". */
    fun short(seconds: Int): String = if (seconds < 100) "$seconds" else "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

/**
 * A sheet with a number pad: for the sum, for Simple mode's PIN and for a profile's. [onFull] gets the
 * digits once all [digits] are in, and answers with the words for a wrong one, or null when it is done
 * with them. It may take its time; the pad waits. A PIN of any length has [digits] null, and a wide Open under the pad.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PadSheet(title: String, line: String, digits: Int?, hide: Boolean = false, guard: String? = null, forgot: (() -> Unit)? = null, other: Pair<String, () -> Unit>? = null, onClose: () -> Unit, onFull: suspend (String) -> String?) {
    var typed by remember(title) { mutableStateOf("") }
    var wrong by remember(title) { mutableStateOf<String?>(null) }
    var busy by remember(title) { mutableStateOf(false) }
    var rest by remember(title) { mutableStateOf(guard?.let { PadGuard.left(it) } ?: 0) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    androidx.compose.runtime.LaunchedEffect(rest > 0) { while (guard != null && rest > 0) { kotlinx.coroutines.delay(500); rest = PadGuard.left(guard) } }
    fun send() {
        if (busy || typed.isEmpty()) return
        busy = true
        scope.launch(kotlinx.coroutines.Dispatchers.Main.immediate) {
            try {
                wrong = onFull(typed); typed = ""
                if (guard != null) { if (wrong != null) PadGuard.missed(guard) else PadGuard.opened(guard); rest = PadGuard.left(guard) }
            } finally { busy = false }
        }
    }
    fun press(d: String) {
        if (rest > 0 || busy || typed.length >= (digits ?: 12)) return
        wrong = null; haptic.notch()
        typed += d
        if (typed.length == digits) send()
    }
    val asleep = rest > 0
    LowSheet(onClose) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 24.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            T(title, Type.lead, Modifier.semantics { heading() }, align = androidx.compose.ui.text.style.TextAlign.Center)
            Gap(h = 8.dp)
            T(if (asleep) "Three wrong tries. Wait ${PadGuard.words(rest)}." else if (busy) "One moment…" else wrong ?: line, Type.title,
                Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }, color = if (wrong != null || asleep) G.alert else G.inkDim, align = androidx.compose.ui.text.style.TextAlign.Center)
            Gap(h = 16.dp)
            val slots = digits ?: maxOf(4, minOf(typed.length + 1, 12))
            // While the pad rests, a ring runs down round the seconds left, in the digits' own place.
            if (asleep) Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                val k by androidx.compose.animation.core.animateFloatAsState(rest / PadGuard.whole(guard.orEmpty()).toFloat(), androidx.compose.animation.core.tween(500, easing = androidx.compose.animation.core.LinearEasing), label = "rest")
                val track = G.fill(0.16f); val run = G.alert
                Box(Modifier.matchParentSize().padding(2.dp).drawBehind {
                    val s = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    drawArc(track, 0f, 360f, false, style = s); drawArc(run, -90f, -360f * k, false, style = s)
                }.clearAndSetSemantics {})
                T(PadGuard.short(rest), if (rest < 100) Type.title else Type.caption, Modifier.clearAndSetSemantics {}, maxLines = 1)
            } else Row(Modifier.semantics { contentDescription = if (digits == null) "${typed.length} digits entered" else "${typed.length} of $digits digits entered" }, horizontalArrangement = Arrangement.spacedBy(if (slots > 6) 4.dp else 8.dp)) {
                repeat(slots) { i ->
                    Box(Modifier.size(if (slots > 6) 22.dp else 48.dp, 52.dp).clip(RoundedCornerShape(G.rSmall)).background(G.fill(0.12f)).border(1.dp, if (i == typed.length && !asleep) G.accent else Color.Transparent, RoundedCornerShape(G.rSmall)), contentAlignment = Alignment.Center) {
                        T(typed.getOrNull(i)?.let { if (hide) "•" else it.toString() } ?: "", Type.lead)
                    }
                }
            }
            Gap(h = 16.dp)
            // While the pad rests its digits are all there, quieter, and cannot be pressed. Cancel stays as it was: it works.
            Column(Modifier.widthIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "Cancel", "0", "<").chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { k ->
                            val plain = k.length > 1 || k == "<"
                            val on = k == "Cancel" || !asleep
                            Box(
                                Modifier.weight(1f).height(56.dp).graphicsLayer { alpha = if (asleep && k != "Cancel") 0.35f else 1f }.clickable(on, role = Role.Button) {
                                    when (k) { "<" -> { typed = typed.dropLast(1); wrong = null }; "Cancel" -> onClose(); else -> press(k) }
                                }.semantics { contentDescription = if (k == "<") "Delete" else k }.clip(G.pill).background(if (plain) Color.Transparent else G.fill(if (asleep) 0.06f else 0.12f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (k == "<") Icon(Icons.backspace, null, Modifier.size(24.dp), tint = G.ink)
                                else if (plain) T(k, Type.title, color = if (on) G.ink else G.muted) else T(k, Type.headline, color = if (asleep) G.muted else G.ink)
                            }
                        }
                    }
                }
            }
            // Its length is not known, so it is said when all of it is in. The button keeps its place, quiet until there is a digit.
            if (digits == null) { Gap(h = 16.dp); WideButton("Open", primary = true, modifier = Modifier.widthIn(max = 320.dp), on = !asleep && !busy && typed.isNotEmpty()) { send() } }
            if (other != null) { Gap(h = 8.dp); Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { onClose(); other.second() }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { T(other.first, Type.label, color = G.inkDim) } }
            if (forgot != null) { Gap(h = 8.dp); Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { onClose(); forgot() }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { T("Forgot the PIN?", Type.label, color = G.inkDim) } }
        }
    }
}
