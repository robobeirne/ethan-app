package app.aurora.touch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.silo.discover.MOVIES
import app.aurora.silo.discover.SagaRoad
import app.aurora.silo.lounge.Advent
import app.aurora.silo.lounge.BadgeFacts
import app.aurora.silo.lounge.Badges
import app.aurora.silo.lounge.BlindTicket
import app.aurora.silo.lounge.Bracket
import app.aurora.silo.lounge.Channel
import app.aurora.silo.lounge.Channels
import app.aurora.silo.lounge.Question
import app.aurora.silo.lounge.Quiz
import app.aurora.silo.lounge.Tuned
import app.aurora.silo.lounge.plays
import app.aurora.silo.today
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.design.tap
import app.aurora.touch.library.Books
import app.aurora.touch.library.Shelves

/**
 * What the Lounge's pages share, as on the TV: tonight's knockout, the channels and the profile's
 * whole history. Reads go through [Books], so the hub's tiles and the pages ask Silo once.
 */
object Lounge {
    /** Tonight's knockout, kept while the app runs so a look at a film's page does not lose it. */
    var night by mutableStateOf<Bracket?>(null)
    /** Which draw [night] is: a new one each day, and one more for every New draw. */
    var nightSeed: Long = today().toEpochDays().toLong()
    /** True once tonight's winner has been counted towards the Host badge. */
    var nightCounted = false
    /** Whose [night] it is. Another profile, or the demo, draws afresh. */
    var nightOwner: String? = null

    /** Seconds since 1970. Tests set it, so a channel shows the same film on every run. */
    var clock: () -> Long = { kotlin.time.Clock.System.now().epochSeconds }

    fun key(env: TouchEnv) = "${env.demo}|${env.store.profile?.id}"

    /** A number this profile keeps on this device: the quiz's best, the film nights won. */
    fun count(env: TouchEnv, name: String): Int = env.keep["lounge.${env.store.profile?.id}.$name"]?.toIntOrNull() ?: 0
    fun setCount(env: TouchEnv, name: String, value: Int) { env.keep["lounge.${env.store.profile?.id}.$name"] = value.toString() }
    fun adventSaved(env: TouchEnv): String = env.keep["lounge.${env.store.profile?.id}.advent"].orEmpty()
    fun saveAdvent(env: TouchEnv, value: String) { env.keep["lounge.${env.store.profile?.id}.advent"] = value }

    suspend fun films(env: TouchEnv): List<Item> = Shelves.discovery(env.catalog, env.store.profile?.id, true).titles(MOVIES)

    /** Unwatched films in the profile's taste, best first. */
    suspend fun unwatched(env: TouchEnv): List<Item> {
        val d = Shelves.discovery(env.catalog, env.store.profile?.id, true)
        return d.taste.rank(d.titles(MOVIES).filter { !it.played && it.progress == null })
    }

    /** The profile's watch history, newest first, read in pages of 100 up to [MAX_HISTORY]. */
    suspend fun history(env: TouchEnv): List<Item> = Books.get("lounge-history", key(env)) {
        val all = ArrayList<Item>()
        var cursor: String? = null
        while (all.size < MAX_HISTORY) {
            val page = env.catalog.watchHistory(cursor, 100)
            all += page.items
            cursor = page.page?.nextCursor
            if (page.page?.hasMore != true || cursor == null || page.items.isEmpty()) break
        }
        all
    }

    suspend fun channels(env: TouchEnv): List<Channel> = Books.get("lounge-channels", key(env)) { Channels.build(films(env)) }

    fun tune(channel: Channel): Tuned? = Channels.tune(channel, clock())

    /** The stream for [channel] now: the film on air from where it has got to, or the next one in its last minutes. */
    fun tuneIn(channel: Channel): Pair<Item, PlayRequest>? {
        val t = tune(channel) ?: return null
        val at = Channels.joinAt(t)
        return if (at != null) t.now.item to PlayRequest(t.now.item.playTarget, startAt = at, channelId = channel.id)
        else t.next.item to PlayRequest(t.next.item.playTarget, startAt = 0.0, channelId = channel.id)
    }

    suspend fun bracket(env: TouchEnv, seed: Long): Bracket? = Bracket.draw(unwatched(env), seed)

    suspend fun quiz(env: TouchEnv, seed: Long): List<Question> = Quiz.round(films(env), seed)

    suspend fun ticket(env: TouchEnv, n: Int): BlindTicket? =
        BlindTicket.draw(unwatched(env), today().toEpochDays().toLong() * 31 + (env.store.profile?.id?.hashCode() ?: 0), n)

    /** This December's doors: the library's festive films, then unwatched films in the profile's taste. */
    suspend fun advent(env: TouchEnv) = Books.get("lounge-advent", key(env)) {
        val festive = runCatching { env.catalog.query(Advent.query()).items }.getOrDefault(emptyList())
        val fill = runCatching { unwatched(env) }.getOrDefault(emptyList()).take(60)
        Advent.doors(festive, fill, today().year * 31L + (env.store.profile?.id?.hashCode() ?: 0))
    }

    suspend fun badgeFacts(env: TouchEnv): BadgeFacts = BadgeFacts(
        history = runCatching { history(env) }.getOrDefault(emptyList()),
        ratings = runCatching { env.catalog.myRatings().size }.getOrDefault(0),
        roads = runCatching { Shelves.sagas(env.catalog, env.store.profile?.id) }.getOrDefault(emptyList()),
        doors = Advent.opened(adventSaved(env), today().year).size,
        nights = count(env, "nights"),
    )

    fun zone() = kotlinx.datetime.TimeZoneContext.System.currentTimeZone()

    const val MAX_HISTORY = 2000
}

/** A name in the marquee face, in capitals, as the TV sets the Lounge's big words. */
@Composable
fun MarqueeText(text: String, size: TextUnit, modifier: Modifier = Modifier, color: Color = G.ink, maxLines: Int = 1, shadow: Boolean = false, align: TextAlign? = null) =
    T(text.uppercase(), Type.marquee.copy(lineHeight = size * 1.02f), modifier, color = color, size = size, maxLines = maxLines, shadow = shadow, align = align)

/** A bar that fills in [tint]: the Lounge's progress line. */
@Composable
fun TintBar(fraction: Float, tint: Color, modifier: Modifier = Modifier) {
    Box(modifier.height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x33FFFFFF))) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(4.dp).background(tint))
    }
}

private fun roadLine(roads: List<SagaRoad>?, waiting: String, none: String, one: String, many: String): String = when {
    roads == null -> waiting
    roads.isEmpty() -> none
    else -> roads.firstOrNull { it.started && !it.complete }?.let { "${it.saga.name}: ${it.watched} of ${it.owned} watched" }
        ?: if (roads.size == 1) one else "${roads.size} $many"
}

private fun SagaRoad.art(): String? = (next ?: stops.firstOrNull { it.owned })?.item?.backdropUrl

/**
 * The Lounge: the app's playful side, a tile each, as on the TV. Sagas, directors and actors to
 * follow, channels to tune in, a knockout to settle film night, a quiz, a blind ticket, a time
 * machine, an advent calendar in December, the year so far, badges, and one pick at a time.
 */
@Composable
fun LoungeScreen(width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val k = Lounge.key(env)
    val today = today()
    val roads = (rememberLoad(k, memo = "lounge-sagas:$k") { Shelves.sagas(env.catalog, env.store.profile?.id) }.state as? Load.Done)?.value
    val directors = (rememberLoad(k, memo = "lounge-directors:$k") { Shelves.directors(env.catalog, env.store.profile?.id) }.state as? Load.Done)?.value
    val actors = Books.now<List<SagaRoad>>("actors", "${env.catalog.hashCode()}|${env.store.profile?.id}")
    val history = (rememberLoad(k, memo = "lounge-history:$k") { Lounge.history(env) }.state as? Load.Done)?.value
    val badges = (rememberLoad(k, memo = "lounge-badges:$k") { Badges.all(Lounge.badgeFacts(env), Lounge.zone()) }.state as? Load.Done)?.value
    val channels = (rememberLoad(k, memo = "lounge-channels:$k") { Lounge.channels(env) }.state as? Load.Done)?.value
    val onAir = channels?.firstOrNull()?.let { Lounge.tune(it) }

    val year = today.year
    val yearCount = history?.let { h -> plays(h, Lounge.zone()).count { it.at.year == year } }
    val day = Advent.openUpTo(today)
    val opened = Advent.opened(Lounge.adventSaved(env), year)
    val best = Lounge.count(env, "quizBest")

    class Tile(val name: String, val line: String, val icon: ImageVector, val tint: Long, val art: String?, val go: () -> Unit)
    val tiles = buildList {
        add(Tile("Sagas", roadLine(roads, "Finding the roads on your server", "A saga shows once your server holds two of its titles", "1 road to follow", "roads to follow"),
            Icons.Filled.Route, 0xFF2D9CDB, roads?.firstOrNull()?.art()) { nav.open(Page.Roads("sagas")) })
        add(Tile("Directors", roadLine(directors, "Finding your directors", "A director shows once your server holds two of their films", "1 director to follow", "directors to follow"),
            Icons.Filled.Theaters, 0xFFC8A951, directors?.firstOrNull()?.art()) { nav.open(Page.Roads("directors")) })
        add(Tile("Actors", roadLine(actors, "The films of the faces you know, in order", "The films of the faces you know, in order", "1 actor to follow", "actors to follow"),
            Icons.Filled.Star, 0xFFEF6C00, actors?.firstOrNull()?.art()) { nav.open(Page.Roads("actors")) })
        add(Tile("Channels", when {
            channels == null -> "Your films, on air"
            channels.isEmpty() -> "Channels fill once you hold six films of a kind"
            onAir != null -> "On ${onAir.channel.name} now: ${onAir.now.item.title}"
            else -> "${channels.size} channels on air"
        }, Icons.Filled.Tv, 0xFFEB5757, onAir?.now?.item?.backdropUrl) { nav.open(Page.Lounge("channels")) })
        add(Tile("Movie Night", "Eight films. Seven matches. One winner.", Icons.Filled.EmojiEvents, 0xFFF2994A, null) { nav.open(Page.Lounge("night")) })
        add(Tile("Quiz Night", if (best > 0) "Ten questions. Your best: $best" else "Ten questions about your own films", Icons.Filled.Bolt, 0xFF2D9CDB, null) { nav.open(Page.Lounge("quiz")) })
        add(Tile("Blind Ticket", "A film picked for you, its name kept back", Icons.Filled.ConfirmationNumber, 0xFFB3261E, null) { nav.open(Page.Lounge("ticket")) })
        add(Tile("Time Machine", "Your library as it stood in any year", Icons.Filled.Schedule, 0xFFF2B36B, null) { nav.open(Page.Lounge("time")) })
        if (Advent.inSeason(today)) add(Tile("Advent Calendar", when {
            day >= Advent.DOORS && opened.size >= Advent.DOORS -> "Every door is open"
            day !in opened -> "Door $day is ready to open"
            else -> "Door $day is open. ${opened.size} of ${Advent.DOORS} opened."
        }, Icons.Filled.CardGiftcard, 0xFFC62828, null) { nav.open(Page.Lounge("advent")) })
        add(Tile("Your $year", when (yearCount) { null -> "$year so far"; 0 -> "Nothing watched in $year yet"; 1 -> "1 title so far in $year"; else -> "$yearCount titles so far in $year" },
            Icons.Filled.AutoAwesome, 0xFF9B51E0, history?.firstOrNull()?.let { it.backdropUrl ?: it.seriesBackdropUrl }) { nav.open(Page.Lounge("year")) })
        add(Tile("Badges", badges?.let { b -> "${b.count { it.earned }} of ${b.size} earned" } ?: "What have you earned?", Icons.Filled.WorkspacePremium, 0xFFF2C94C, null) { nav.open(Page.Lounge("badges")) })
        add(Tile("Can't Decide?", "One pick at a time, in your taste", Icons.Filled.Casino, 0xFF27AE60, null) { nav.open(Page.Lounge("tonight")) })
    }
    val wide = isWide(width)
    val across = if (width >= 900) 4 else if (wide) 3 else 2
    SkyBox {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        ) {
            if (LocalAsPage.current) BackBar("") else Gap(h = with(androidx.compose.ui.platform.LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() } + 12.dp)
            Column(Modifier.padding(horizontal = G.gutter)) {
            MarqueeText("The Lounge", 40.sp)
            T("Channels to tune in, film nights to settle, a quiz, and a year to look back on.", Type.body)
            Gap(h = 14.dp)
            tiles.chunked(across).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { t -> LoungeTile(t.name, t.line, t.icon, Color(t.tint), t.art?.let { env.catalog.imageUrl(it) }, Modifier.weight(1f), if (wide) 140 else 128, t.go) }
                    repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Gap(h = foot(20))
            }
        }
    }
}

/** A Lounge tile as on the TV: a wash of its colour, or its picture, a faint large icon, the name and a line. */
@Composable
fun LoungeTile(name: String, line: String, icon: ImageVector, tint: Color, art: String?, modifier: Modifier, height: Int, onClick: () -> Unit) {
    Box(
        modifier.height(height.dp).clip(RoundedCornerShape(10.dp))
            .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.6f).compositeOver(G.surface), tint.copy(alpha = 0.12f).compositeOver(G.surface))))
            .tap("$name. $line", null, onClick),
    ) {
        if (art != null) {
            Art(art, name, Modifier.fillMaxSize(), placeholder = Color.Transparent)
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to tint.copy(alpha = 0.75f).compositeOver(Color.Black), 0.6f to Color(0x99000000), 1f to Color(0x33000000))))
        } else {
            Icon(icon, null, Modifier.align(Alignment.TopEnd).offset(x = 12.dp, y = (-10).dp).size(76.dp), tint = Color.White.copy(alpha = 0.1f))
        }
        Column(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = 10.dp)) {
            Icon(icon, null, Modifier.size(18.dp), tint = Color.White)
            Gap(h = 4.dp)
            MarqueeText(name, 22.sp, shadow = true)
            T(line, Type.caption, color = G.ink, maxLines = 2, shadow = true)
        }
    }
}
