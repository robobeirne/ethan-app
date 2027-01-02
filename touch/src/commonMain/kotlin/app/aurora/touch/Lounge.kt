package app.aurora.touch

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.remember
import app.aurora.touch.design.Headed
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.aurora.touch.design.Icons
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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

/** A name in the marquee face, as the TV sets the Lounge's big words. */
@Composable
fun MarqueeText(text: String, size: TextUnit, modifier: Modifier = Modifier, color: Color = G.ink, maxLines: Int = 1, shadow: Boolean = false, align: TextAlign? = null) =
    T(text, Type.display, modifier, color = color, size = if (G.spec.names == app.aurora.silo.look.Face.Wide) app.aurora.touch.design.Scale.under(size) else size, maxLines = maxLines, shadow = shadow, align = align)

/** A bar that fills in [tint]: the Lounge's progress line. */
@Composable
fun TintBar(fraction: Float, tint: Color, modifier: Modifier = Modifier) {
    Box(modifier.height(4.dp).clip(RoundedCornerShape(G.rSmall)).background(G.fill(0.20f))) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(4.dp).background(tint))
    }
}

private fun roadLine(roads: List<SagaRoad>?, waiting: String, none: String, one: String, many: String): String = when {
    roads == null -> waiting
    roads.isEmpty() -> none
    else -> roads.firstOrNull { it.started && !it.complete }?.let { "${it.saga.name}: ${it.watched} of ${it.owned} watched" }
        ?: if (roads.size == 1) one else "${roads.size} $many"
}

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

    class Tile(val name: String, val line: String, val icon: ImageVector, val group: Int, val go: () -> Unit)
    // What is behind each door now, for its picture: the film on air, tonight's first match, the next stop of a road.
    val films = (rememberLoad(k, memo = "lounge-films:$k") { Lounge.films(env) }.state as? Load.Done)?.value.orEmpty().filter { it.backdropUrl != null }
    val match = (rememberLoad(k, memo = "lounge-match:$k") { (Lounge.night ?: Lounge.bracket(env, Lounge.nightSeed))?.let { b -> b.pair ?: b.champion?.let { c -> c to null } } }.state as? Load.Done)?.value
    fun stop(list: List<SagaRoad>?) = list?.let { l -> (l.firstOrNull { it.started && !it.complete } ?: l.firstOrNull())?.let { r -> (r.next ?: r.stops.firstOrNull { it.owned })?.item } }
    val behind = remember(roads, directors, actors, onAir?.now?.item?.id, films, match, history, badges, day) {
        val first = stop(roads); val second = stop(directors?.filter { stop(listOf(it))?.id != first?.id })
        val told = setOfNotNull(first?.id, second?.id, onAir?.now?.item?.id, match?.first?.id, match?.second?.id)
        // Doors that open on the whole library show one of its films each, never one that another door shows.
        val spare = films.filter { it.id !in told }.sortedBy { it.id }.iterator()
        fun one() = if (spare.hasNext()) spare.next() else null
        mapOf(
            "Sagas" to Behind.of(first), "Directors" to Behind.of(second), "Actors" to Behind.of(stop(actors) ?: one()), "Channels" to Behind.of(onAir?.now?.item),
            "Movie Night" to Behind.of(match?.first, match?.second), "Quiz Night" to Behind.of(one()), "Can't Decide?" to Behind.of(one()),
            "Time Machine" to Behind.of(films.filter { it.id !in told && it.year != null }.minByOrNull { it.year!! }),
            "Your $year" to Behind.of(history?.firstOrNull()), "Advent Calendar" to Behind.of(one()).with(sign = "$day"),
            "Badges" to Behind.of(one()).with(sign = badges?.count { it.earned }?.toString()),
            // The film on the ticket keeps its name back, and its picture too.
            "Blind Ticket" to Behind.of(one()).with(hidden = true),
            "Cinema Passport" to Behind.of(one()), "Seen It?" to Behind.of(one()), "Poster Duels" to Behind.of(one(), one()),
            "Quests" to Behind.of(one()), "On This Day" to Behind.of(one()), "Six Degrees" to Behind.of(one()),
        )
    }
    val tiles = buildList {
        add(Tile("Sagas", roadLine(roads, "Finding the roads on your server", "A saga shows once your server holds two of its titles", "1 road to follow", "roads to follow"),
            Icons.road, 0) { nav.open(Page.Roads("sagas")) })
        add(Tile("Directors", roadLine(directors, "Finding your directors", "A director shows once your server holds two of their films", "1 director to follow", "directors to follow"),
            Icons.reel, 0) { nav.open(Page.Roads("directors")) })
        add(Tile("Actors", roadLine(actors, "The films of the faces you know, in order", "The films of the faces you know, in order", "1 actor to follow", "actors to follow"),
            Icons.star, 0) { nav.open(Page.Roads("actors")) })
        add(Tile("Channels", when {
            channels == null -> "Your films, on air"
            channels.isEmpty() -> "Channels fill once you hold six films of a kind"
            onAir != null -> "On ${onAir.channel.name} now: ${onAir.now.item.title}"
            else -> "${channels.size} channels on air"
        }, Icons.tv, 1) { nav.open(Page.Lounge("channels")) })
        add(Tile("Movie Night", "Eight films. Seven matches. One winner.", Icons.trophy, 1) { nav.open(Page.Lounge("night")) })
        add(Tile("Quiz Night", if (best > 0) "Ten questions. Your best: $best" else "Ten questions about your own films", Icons.bolt, 2) { nav.open(Page.Lounge("quiz")) })
        add(Tile("Blind Ticket", "A film picked for you, its name kept back", Icons.ticket, 1) { nav.open(Page.Lounge("ticket")) })
        add(Tile("Time Machine", "Your library as it stood in any year", Icons.clock, 2) { nav.open(Page.Lounge("time")) })
        if (MomentShelf.of(env).door) add(Tile("Moments", MomentShelf.doorLine, Icons.bookmark, 2) { nav.open(Page.Lounge("moments")) })
        if (Advent.inSeason(today)) add(Tile("Advent Calendar", when {
            day >= Advent.DOORS && opened.size >= Advent.DOORS -> "Every door is open"
            day !in opened -> "Door $day is ready to open"
            else -> "Door $day is open. ${opened.size} of ${Advent.DOORS} opened."
        }, Icons.gift, 1) { nav.open(Page.Lounge("advent")) })
        add(Tile("Your $year", when (yearCount) { null -> "$year so far"; 0 -> "Nothing watched in $year yet"; 1 -> "1 title so far in $year"; else -> "$yearCount titles so far in $year" },
            Icons.sparkle, 2) { nav.open(Page.Lounge("year")) })
        add(Tile("Badges", badges?.let { b -> "${b.count { it.earned }} of ${b.size} earned" } ?: "What have you earned?", Icons.crown, 2) { nav.open(Page.Lounge("badges")) })
        add(Tile("Can't Decide?", "One pick at a time, in your taste", Icons.dice, 1) { nav.open(Page.Lounge("tonight")) })
        add(Tile("Cinema Passport", "The world in your films", Icons.globe, 2) { nav.open(Page.Lounge("passport")) })
        add(Tile("Seen It?", "Mark the films you know", Icons.checkTwo, 2) { nav.open(Page.Lounge("seen")) })
        add(Tile("Poster Duels", "Which was better?", Icons.swap, 2) { nav.open(Page.Lounge("duels")) })
        add(Tile("Quests", questsTileLine(), Icons.flag, 2) { nav.open(Page.Lounge("quests")) })
        add(Tile("On This Day", onThisDayTileLine(), Icons.calendar, 2) { nav.open(Page.Lounge("onthisday")) })
        add(Tile("Six Degrees", sixDegreesTileLine(), Icons.person, 2) { nav.open(Page.Lounge("six")) })
    }
    val wide = isWide(width)
    val list = rememberScrollState()
    ToTop { list.animateScrollTo(0) }
    SkyBox { Headed("The Lounge", back = false) {
        Column(Modifier.fillMaxSize().verticalScroll(list).padding(horizontal = G.gutter)) {
            T("Channels to tune in, film nights to settle, a quiz, and a year to look back on.", Type.body)
            // Three kinds of thing, each under its name and in its own tint.
            listOf("Tonight" to 1, "Roads to follow" to 0, "Play and look back" to 2).forEach { (name, group) ->
                val here = tiles.filter { it.group == group }
                T(name, Type.lead, Modifier.padding(top = 24.dp, bottom = 12.dp).semantics { heading() })
                val across = if (wide) here.size.coerceAtMost(if (width >= 840) 5 else 3) else 2
                here.chunked(across).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(bottom = G.cardGap), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                        row.forEach { t -> PictureDoor(t.name, t.line, t.icon, G.tints[group], behind[t.name] ?: Behind(), Modifier.weight(1f).height(((if (wide) (if (windowHigh() >= 700) 176 else 156) else 148) * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)).dp), t.go) }
                        if (wide) repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            Gap(h = foot(20))
        }
    } }
}
