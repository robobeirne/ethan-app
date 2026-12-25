package app.aurora.touch

import app.aurora.touch.design.Icons
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.Catalog
import app.aurora.silo.CatalogQuery
import app.aurora.silo.DemoCatalog
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.silo.QueryRule
import app.aurora.silo.discover.Kids
import app.aurora.silo.discover.KidsCatalog
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.Look
import app.aurora.touch.design.ProgressLine
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.T
import app.aurora.touch.design.awning
import app.aurora.touch.design.Type
import app.aurora.touch.design.tap
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonPrimitive

/**
 * Kids mode on phones and tablets, by the TV's rules: a child's profile opens pages of its own,
 * and every list in the app goes through the same age check before a screen sees it. The check
 * itself is shared with the TV ([Kids] and [KidsCatalog]).
 */
object KidsMode {
    /** On for the profile in use. */
    var on by mutableStateOf(false)
        private set
    /** The places of a child's bar. */
    val tabs = listOf(Tab.Home, Tab.Films, Tab.Series, Tab.Search, Tab.MyList)

    private var kept: Pair<Catalog, KidsCatalog>? = null

    fun of(env: TouchEnv): Boolean = when (Prefs.kidsMode) { "on" -> true; "off" -> false; else -> env.store.profile?.isChild == true }

    /** Reads the choice again: at a new profile, and after a change in Settings. */
    fun apply(env: TouchEnv, inLibrary: Boolean) {
        val now = inLibrary && of(env)
        (env.demoCatalog as? DemoCatalog)?.family = now
        if (now != on) { Memo.clear(); app.aurora.touch.library.Books.forget() }
        on = now
        Look.child(if (now) Prefs.kidsLook else null)
    }

    /** A new age limit: nothing read under the old one may show again. */
    fun fresh() { Memo.clear(); app.aurora.touch.library.Books.forget() }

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
    val asked = Kids.homeRows().map { r -> async { r to runCatching { catalog.query(r.query).items } } }
    val seen = HashSet<String>()
    val out = ArrayList<KidsRow>()
    resume.await().takeIf { it.isNotEmpty() }?.let { out += KidsRow("resume", "Carry on watching", it.take(12), wide = true) }
    val answers = asked.awaitAll()
    // Not one answer: the page says so and offers Try again, and does not claim to be empty.
    if (out.isEmpty() && answers.all { it.second.isFailure }) answers.first().second.getOrThrow()
    for ((row, got) in answers) {
        val fresh = got.getOrDefault(emptyList()).filter { seen.add(it.id) }.take(18)
        if (fresh.size >= 3) out += KidsRow(row.id, row.title, fresh)
    }
    out
}

/** The kids' Home: a hello, what they were watching, then rows of big round posters. */
@Composable
fun KidsHomeScreen(width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val plays by env.playbacks.collectAsState()
    val load = rememberLoad(env.store.profile?.id, env.demo, Prefs.kidsLevel, plays, memo = "kids-home:${env.demo}:${env.store.profile?.id}:${Prefs.kidsLevel}") { kidsRows(env.catalog).sure(env.catalog) { it.isEmpty() } }
    // On a phone the fish, the rocket and the parrot get a strip of their own under the greeting.
    val band = if (width < 600 && G.scene != app.aurora.silo.look.Scene.Sweets) 56.dp else 0.dp
    SkyBox(low = band) {
        when (val s = load.state) {
            Load.Waiting -> Column { KidsHeader(wide = width >= 600); Waiting() }
            is Load.Failed -> Column { KidsHeader(wide = width >= 600); Problem(s.message, onRetry = load::retry) }
            is Load.Done -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = foot(24))) {
                // On a wide screen the figures stand beside the doors, and the first row starts under their feet.
                item(key = "head") { KidsHeader(wide = width >= 600); Gap(h = if (width >= 600 && G.scene != app.aurora.silo.look.Scene.Sweets) 32.dp else band) }
                if (s.value.isEmpty()) item(key = "empty") {
                    EmptyNote("Nothing here yet", "These pages show films and series for ${Kids.level(Prefs.kidsLevel).label.lowercase()}. A grown-up can change the age under Grown-ups.", Modifier.height(360.dp))
                }
                s.value.forEachIndexed { i, row ->
                    item(key = row.id) {
                        val list = Changed.left(row.items, row.wide)
                        if (list.isNotEmpty()) Column(Modifier.padding(top = 16.dp)) {
                            Row(Modifier.padding(horizontal = G.gutter), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(12.dp).clip(CircleShape).background(G.marks[i % G.marks.size]))
                                Gap(w = 8.dp)
                                T(row.title, Type.lead, maxLines = 1)
                            }
                            Gap(h = 8.dp)
                            LazyRow(contentPadding = PaddingValues(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                items(list, key = { it.id }) { item ->
                                    KidsCard(item, row.wide, if (width >= 600) 1.25f else 1f) {
                                        // What was being watched carries on at once; anything else opens its page.
                                        if (row.wide && !env.demo) env.play(item, PlayRequest(item.playTarget)) else nav.open(Page.Title(item.detailTarget, item.title))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Who this is for, and the door for grown-ups. */
@Composable
private fun KidsHeader(wide: Boolean) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val name = env.store.profile?.name
    Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(start = G.gutter, end = 12.dp, top = 12.dp + awning()), verticalAlignment = Alignment.CenterVertically) {
        app.aurora.touch.design.Face(name, 52.dp)
        Gap(w = 12.dp)
        Column(if (wide) Modifier.weight(1f, fill = false).padding(end = 24.dp) else Modifier.weight(1f)) {
            T(name?.let { "Hi, $it!" } ?: "Hi!", Type.page, maxLines = 1)
        }
        // The door to the five places: a child may change the room alone.
        Box(Modifier.size(48.dp).tap("Change the place", null) { nav.open(Page.Places) }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(G.fill(0.18f)), contentAlignment = Alignment.Center) { Icon(Icons.brush, null, Modifier.size(22.dp), tint = G.ink) }
        }
        GrownUpsButton()
    }
}

/** A big card with round corners and its name in round type under it. */
@Composable
private fun KidsCard(item: Item, wide: Boolean, scale: Float, onTap: () -> Unit) {
    val env = LocalEnv.current
    val w = (if (wide) 248.dp else 136.dp) * scale
    val h = (if (wide) 140.dp else 204.dp) * scale
    val name = if (item.isEpisode) item.seriesTitle ?: item.title else item.title
    val under = if (item.isEpisode) item.episodeLabel else null
    Column(Modifier.width(w).origin().tap(listOfNotNull(name, under, "series".takeIf { item.isSeries }).joinToString(", "), { CardMenu.open(item, resume = wide) }, onTap)) {
        Box(Modifier.size(w, h).clip(RoundedCornerShape(G.rPanel))) {
            Art(env.catalog.imageUrl(if (wide) (item.seriesBackdropUrl.takeIf { item.isEpisode } ?: item.backdropUrl) ?: item.posterUrl else item.posterUrl ?: item.seriesPosterUrl), name, Modifier.fillMaxSize())
            if (wide) {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color(0x99000000))))
                Box(Modifier.align(Alignment.Center).size(46.dp).clip(CircleShape).background(G.main), contentAlignment = Alignment.Center) { Icon(Icons.play, null, Modifier.size(28.dp), tint = G.onMain) }
                item.progress?.let { ProgressLine(it, Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth(), height = 8.dp) }
            }
        }
        Gap(h = 8.dp)
        T(name, Type.title, maxLines = if (under == null) 2 else 1)
        if (under != null) T(under, Type.meta, maxLines = 1)
    }
}

/** The kinds a child can choose by, with the words of a child. */
private val KINDS = listOf("Everything" to null, "Cartoons" to "Animation", "Adventures" to "Adventure", "Funny" to "Comedy", "Family" to "Family", "Magic" to "Fantasy", "Music" to "Music")

/** Every film or series for this child, by kind. */
@Composable
fun KidsTypeScreen(films: Boolean, width: Int) {
    val env = LocalEnv.current
    var kind by rememberSaveable(films) { mutableStateOf<String?>(null) }
    val pager = remember(films, kind, env.demo, env.store.profile?.id, Prefs.kidsLevel) {
        Pager { cursor ->
            val rules = listOfNotNull(kind?.let { QueryRule("genre", "is", JsonPrimitive(it)) })
            val p = env.catalog.query(CatalogQuery(type = if (films) "movie" else "series", rules = rules, sort = "added_at", desc = true, cursor = cursor, limit = 60, skipTotal = true))
            p.items to p.page?.nextCursor?.takeIf { p.page?.hasMore == true }
        }
    }
    SkyBox { Column(Modifier.fillMaxSize()) {
        // The place's own figures stand on the right here. The door for grown-ups is on Home, one tap away.
        Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(start = G.gutter, end = 12.dp, top = 12.dp + awning()).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            T(if (films) "Films" else "Series", Type.display, Modifier.weight(1f), maxLines = 1)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = G.gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KINDS.forEachIndexed { i, (word, genre) ->
                val on = kind == genre
                val dot = G.marks[i % G.marks.size]
                Box(
                    Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { kind = genre }.semantics { contentDescription = word; this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = on }
                        .clip(RoundedCornerShape(G.rPanel)).background(if (on) dot else G.fill(0.12f)).padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) { T(word, Type.title, color = if (on) G.on(dot) else G.ink, maxLines = 1) }
            }
        }
        PagedGrid(pager, width, rememberLazyGridState(), empty = "Nothing here yet" to "Try another kind.")
    } }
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
    GrownUps.Host()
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
    /** Tests set it, so the sum is known. */
    var seed: () -> Long = { kotlin.time.Clock.System.now().toEpochMilliseconds() }

    @Composable
    fun Host() {
        val env = LocalEnv.current
        val nav = LocalNav.current
        val leave = rememberSignOut()
        if (asking) {
            val pin = Prefs.grownPin
            val sum = remember { GrownUpSum.of(seed()) }
            if (pin.isNotEmpty()) PadSheet("Grown-ups only", "Enter the PIN", SimpleLock.DIGITS, hide = true, guard = "grown", forgot = { forgotPin { leave() } }, onClose = { asking = false }) { typed ->
                if (!SimpleLock.opens(pin, typed)) "Wrong PIN. Try again." else { asking = false; passed = true; null }
            } else PadSheet("Grown-ups only", "What is ${sum.text}?", 2, guard = "grown", onClose = { asking = false }) { typed ->
                if (typed.toIntOrNull() != sum.answer) "Not quite. What is ${sum.text}?" else { asking = false; passed = true; null }
            }
        }
        if (passed) ActSheet(listOf(
            Act("Switch profile", Icons.person) { env.store.profile = null; env.store.profileToken = null; nav.reset(Gate.Profiles) },
            Act("Settings", Icons.gear) { nav.open(Page.Settings()) },
            Act(if (env.demo) "Leave the demo" else "Sign out", Icons.leave) { leave() },
        ), { passed = false }) { T("Grown-ups", Type.lead, Modifier.padding(start = 24.dp, top = 24.dp, bottom = 4.dp)) }
    }
}

/** A way back for whoever forgot the PIN: the Silo password proves who they are. */
internal fun forgotPin(leave: () -> Unit) = Ask.put(Ask.Question("Forgot the PIN?",
    "Sign out, then sign in with your Silo password. That clears the PIN on this device.",
    listOf(Ask.Choice("Sign out", danger = true) { Prefs.clearPins(); leave() })))

/** Wrong tries at each pad. After three the pad rests for half a minute, so nobody guesses their way in. */
object PadGuard {
    const val TRIES = 3
    const val REST = 30
    private val wrong = HashMap<String, Int>()
    private val until = HashMap<String, kotlin.time.TimeMark>()
    /** Tests set their own clock. */
    var clock: kotlin.time.TimeSource = kotlin.time.TimeSource.Monotonic

    fun left(id: String): Int = until[id]?.let { -it.elapsedNow().inWholeSeconds.toInt() }?.coerceAtLeast(0) ?: 0
    fun missed(id: String) {
        val n = (wrong[id] ?: 0) + 1
        if (n >= TRIES) { wrong.remove(id); until[id] = clock.markNow() + with(kotlin.time.Duration) { REST.seconds } } else wrong[id] = n
    }
    fun opened(id: String) { wrong.remove(id); until.remove(id) }
    fun clear() { wrong.clear(); until.clear(); clock = kotlin.time.TimeSource.Monotonic }
}

/**
 * A sheet with a number pad, for the sum and for Simple mode's PIN. [onFull] gets the digits once
 * all [digits] are in, and answers with the words for a wrong one, or null when it is done with them.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PadSheet(title: String, line: String, digits: Int, hide: Boolean = false, guard: String? = null, forgot: (() -> Unit)? = null, onClose: () -> Unit, onFull: (String) -> String?) {
    var typed by remember(title) { mutableStateOf("") }
    var wrong by remember(title) { mutableStateOf<String?>(null) }
    var rest by remember(title) { mutableStateOf(guard?.let { PadGuard.left(it) } ?: 0) }
    androidx.compose.runtime.LaunchedEffect(rest > 0) { while (guard != null && rest > 0) { kotlinx.coroutines.delay(500); rest = PadGuard.left(guard) } }
    fun press(d: String) {
        if (rest > 0) return
        wrong = null
        typed += d
        if (typed.length == digits) {
            wrong = onFull(typed); typed = ""
            if (guard != null) { if (wrong != null) PadGuard.missed(guard) else PadGuard.opened(guard); rest = PadGuard.left(guard) }
        }
    }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = G.surface, dragHandle = null, shape = RoundedCornerShape(topStart = G.rPanel, topEnd = G.rPanel)) {
        Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 24.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            T(title, Type.lead)
            Gap(h = 8.dp)
            T(if (rest > 0) "Three wrong tries. Wait $rest second${if (rest == 1) "" else "s"}." else wrong ?: line, Type.title, color = if (wrong != null || rest > 0) G.alert else G.inkDim, align = androidx.compose.ui.text.style.TextAlign.Center)
            Gap(h = 16.dp)
            Row(Modifier.semantics { contentDescription = "${typed.length} of $digits digits entered" }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(digits) { i ->
                    Box(Modifier.size(48.dp, 52.dp).clip(RoundedCornerShape(G.rCard)).background(G.fill(0.12f)).border(1.dp, if (i == typed.length) G.accent else Color.Transparent, RoundedCornerShape(G.rCard)), contentAlignment = Alignment.Center) {
                        T(typed.getOrNull(i)?.let { if (hide) "•" else it.toString() } ?: "", Type.lead)
                    }
                }
            }
            Gap(h = 16.dp)
            Column(Modifier.widthIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "<").chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { k ->
                            if (k.isEmpty()) Box(Modifier.weight(1f)) else Box(
                                Modifier.weight(1f).height(56.dp).clickable(role = Role.Button) { if (k == "<") { typed = typed.dropLast(1); wrong = null } else press(k) }
                                    .semantics { contentDescription = if (k == "<") "Delete" else k }.clip(CircleShape).background(if (k == "<") Color.Transparent else G.fill(0.12f)),
                                contentAlignment = Alignment.Center,
                            ) { if (k == "<") Icon(Icons.backspace, null, Modifier.size(24.dp), tint = G.ink) else T(k, Type.lead, size = 28.sp) }
                        }
                    }
                }
            }
            Gap(h = 12.dp)
            WideButton("Cancel", onClick = onClose)
            if (forgot != null) androidx.compose.material3.TextButton(onClick = { onClose(); forgot() }) { T("Forgot the PIN?", Type.label, color = G.inkDim) }
        }
    }
}
