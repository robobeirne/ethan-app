package app.aurora.tv.ui.nav

import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.runtime.LaunchedEffect
import app.aurora.tv.ui.theme.Motion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import app.aurora.silo.PlayRequest
import app.aurora.tv.ui.theme.G

/** Every place the app can be. Keys keep each screen's saved state apart. */
sealed interface Route {
    val key: String

    data object Connect : Route { override val key = "connect" }
    /** [expired]: the server ended a sign-in this TV had, and the page says so. */
    data class SignIn(val server: String, val name: String? = null, val expired: Boolean = false) : Route { override val key = "signin:$server" }
    data object Profiles : Route { override val key = "profiles" }
    data class Main(val tab: Tab = Tab.Home) : Route { override val key = "main" }
    data class Details(val id: String) : Route { override val key = "details:$id" }
    data class Player(val request: PlayRequest) : Route { override val key = "player:${request.contentId}" }
    data class Browse(val filter: BrowseFilter) : Route { override val key = "browse:${filter.encode()}" }
    /** One network or studio as rows: what reached the server last, the newest, the best, and a way to all of them. */
    data class Brand(val filter: BrowseFilter) : Route { override val key = "brand:${filter.encode()}" }
    /** A streaming service or channel as a place of its own, in its own colours: its films and series together. */
    data class Provider(val of: app.aurora.silo.discover.Provider) : Route { override val key = "provider:${of.name}" }
    data class Person(val id: String, val name: String = "") : Route { override val key = "person:$id" }
    data class Lists(val kind: String, val id: String) : Route { override val key = "list:$kind:$id" }
    /** A profile's own collection, such as a list synced from MDBList. */
    /** A personal collection, or with [server] one an admin built in Silo. */
    data class Collection(val id: String, val name: String, val server: Boolean = false) : Route { override val key = "collection:$id" }
    data class BoxSet(val id: String, val libraryId: String?, val name: String) : Route { override val key = "boxset:$id" }
    data object TasteSeed : Route { override val key = "taste-seed" }
    /** What Silo has learned of the profile's taste. */
    data object Taste : Route { override val key = "taste" }
    data object WatchTonight : Route { override val key = "watch-tonight" }
    data object HomeRows : Route { override val key = "home-rows" }
    data object SubtitleStyle : Route { override val key = "subtitle-style" }
    data object Reports : Route { override val key = "reports" }
    /** One of Silo's Settings pages, such as playback or sessions. */
    data class SettingsPage(val id: String) : Route { override val key = "settings:$id" }
    /** Every saga the server holds, as roads. */
    data object Sagas : Route { override val key = "sagas" }
    /** Kids mode for this profile: on or off, and the age band. */
    data object KidsSetup : Route { override val key = "kids-setup" }
    /** The looks to choose from: a grown-up's, or a child's places. */
    data class Looks(val kids: Boolean) : Route { override val key = "looks:$kids" }
    /** The drawn faces, for the profile in use. */
    data object Faces : Route { override val key = "faces" }
    /** Every director the server holds films of. A director's own road is a [Saga] whose id starts "dir-". */
    data object Directors : Route { override val key = "directors" }
    /** Every actor the server holds films of. An actor's own road is a [Saga] whose id starts "act-". */
    data object Actors : Route { override val key = "actors" }
    /** Every film studio the server holds films from, on shelves. */
    data object Studios : Route { override val key = "studios" }
    /** One saga's road map. */
    data class Saga(val id: String) : Route { override val key = "saga:$id" }
    /** The films on the server that the Academy honoured: the winners, or the Best Picture nominees. */
    data class Laurels(val id: String) : Route { override val key = "laurels:$id" }
    data object Advent : Route { override val key = "advent" }
    data object YearReview : Route { override val key = "year-review" }
    data object MovieNight : Route { override val key = "movie-night" }
    data object Badges : Route { override val key = "badges" }
    /** Television from the film library: what each channel shows now. */
    data object Channels : Route { override val key = "channels" }
    data object Networks : Route { override val key = "networks" }
    data object Quiz : Route { override val key = "quiz" }
    data object BlindTicket : Route { override val key = "blind-ticket" }
    data object TimeMachine : Route { override val key = "time-machine" }
    /** Every place this profile saved in a film. */
    data object Moments : Route { override val key = "moments" }
    /** A YouTube trailer, played inside Aurora so Back comes straight back here. */
    data class Trailer(val video: String, val title: String) : Route { override val key = "trailer:$video" }
    /** Every title of one Home row, as a grid: where a row's "See all" tile goes. */
    data class RowGrid(val id: String, val title: String) : Route { override val key = "row-grid:$id" }
    /** Make or change one of the profile's own Home rows. [index] past the end makes a new one. */
    data class RowMaker(val index: Int) : Route { override val key = "row-maker:$index" }
    /** Turn Simple mode on or off and choose its PIN. */
    data object SimpleSetup : Route { override val key = "simple-setup" }
    /** Every list in the library, opening on Films ("movies") or Series ("series"). Reached from those two pages. */
    data class Categories(val kind: String = "movies") : Route { override val key = "categories:$kind" }
    /** New episodes and releases over the next 30 days. Reached from the profile's page and from Tonight on Home. */
    data object Coming : Route { override val key = "coming" }
    /** The Lounge. Reached from the profile's page and from Tonight on Home. */
    data object Lounge : Route { override val key = "lounge" }
    /** Notifications. Reached from the profile's page. */
    data object Inbox : Route { override val key = "inbox" }
    data object Passport : Route { override val key = "passport" }
    data object SeenIt : Route { override val key = "seen-it" }
    data object Duels : Route { override val key = "duels" }
    /** Weekly quests. Reached from the Lounge. */
    data object Quests : Route { override val key = "quests" }
    /** On this day. Reached from the Lounge. */
    data object OnThisDay : Route { override val key = "on-this-day" }
    /** Six degrees on your shelf. Reached from the Lounge. */
    data object SixDegrees : Route { override val key = "six-degrees" }
}

enum class Tab(val label: String) {
    Search("Search"), Home("Home"), Films("Films"), Series("Series"), Kids("Kids"), World("International"), Browse("Categories"), MyList("My List"), Coming("Coming Up"), Lounge("Lounge"), Inbox("Notifications"), Settings("Settings"),
    /** The profile's own page: switch profile, notifications, Coming Up and the Lounge. */
    You("You");

    /**
     * Where the side rail stands for this page. The rail holds six destinations between the profile
     * and Settings. Categories is reached from Films and Series. Notifications, Coming Up and the
     * Lounge are reached from the profile's page.
     */
    val rail: Tab get() = when (this) {
        Browse -> Films
        Coming, Lounge, Inbox -> You
        else -> this
    }
}

/**
 * Everything the browse grid can filter and sort by. Saved per profile so the
 * grid opens the way it was left.
 */
data class BrowseFilter(
    val type: String? = null,
    val genre: String? = null,
    val decade: Int? = null,
    val country: String? = null,
    val language: String? = null,
    val minImdb: Double? = null,
    val watched: String = "all", // all, unwatched, inprogress, watched
    val sort: String = "added_at",
    val title: String? = null,
    /** One Silo library only, such as "Movies - 4K" or "Anime". */
    val libraryId: String? = null,
    /** A Netflix-style category from MicroGenres, such as "Action comedies". */
    val preset: String? = null,
    /** Top of an IMDb score range, with [minImdb] its bottom. */
    val maxImdb: Double? = null,
    /** True runs the sort the other way: lowest, oldest or Z first. */
    val flip: Boolean = false,
    /** Tomatometer range as "from-to" in percent, either end open: "75-", "-60". */
    val critics: String? = null,
    /** Rotten Tomatoes audience score range, the same shape as [critics]. */
    val audience: String? = null,
    /** TMDB score range as "from-to" on TMDB's 0 to 10 scale, either end open: "7.0-", "-6.0". */
    val tmdb: String? = null,
    /** Score rules joined by "and" and "or", as ScoreRules saves them. They stand in place of every range above. */
    val scores: String? = null,
) {
    fun encode(): String = listOf(type, genre, decade, country, language, minImdb, watched, sort, title, libraryId, preset, maxImdb, if (flip) "1" else "", critics, audience, tmdb, scores).joinToString("\u001f") { it?.toString() ?: "" }

    val activeCount: Int get() = listOfNotNull(genre, decade, country, language, minImdb ?: maxImdb, critics, audience, tmdb, scores).size + if (watched != "all") 1 else 0

    /** The score a filter on this page is about, as Silo's field: the first range set, IMDb leading. */
    val scoreField: String? get() = when {
        minImdb != null || maxImdb != null -> "rating_imdb"
        tmdb != null -> "rating_tmdb"
        critics != null -> "rating_rt_critic"
        audience != null -> "rating_rt_audience"
        else -> null
    }

    /** This filter with every score range taken off. */
    fun withoutScores() = copy(minImdb = null, maxImdb = null, critics = null, audience = null, tmdb = null, scores = null)

    companion object {
        fun decode(s: String): BrowseFilter? = runCatching {
            val p = s.split("\u001f")
            if (p.size < 8) return null
            BrowseFilter(p[0].ifEmpty { null }, p[1].ifEmpty { null }, p[2].toIntOrNull(), p[3].ifEmpty { null }, p[4].ifEmpty { null },
                p[5].toDoubleOrNull(), p[6].ifEmpty { "all" }, p[7].ifEmpty { "added_at" }, p.getOrNull(8)?.ifEmpty { null },
                p.getOrNull(9)?.ifEmpty { null }, p.getOrNull(10)?.ifEmpty { null }, p.getOrNull(11)?.toDoubleOrNull(), p.getOrNull(12) == "1",
                p.getOrNull(13)?.ifEmpty { null }, p.getOrNull(14)?.ifEmpty { null }, p.getOrNull(15)?.ifEmpty { null }, p.getOrNull(16)?.ifEmpty { null })
        }.getOrNull()
    }
}

/**
 * A plain back stack. TV apps go deep and come back the same way, so a stack
 * with per-entry saved state covers every journey, and Back always lands on
 * the card the person left from.
 */
@Stable
class Navigator(start: Route) {
    val stack = mutableStateListOf(start)
    val current: Route get() = stack.last()

    /**
     * The name of each page on the stack, for its saved state and its way in. A title met a second time on
     * the way (a film, its actor, the same film) stands there twice, and each has a state of its own.
     */
    val ids: List<String> get() {
        val met = HashMap<String, Int>()
        return stack.map { r -> val n = (met[r.key] ?: 0) + 1; met[r.key] = n; if (n == 1) r.key else "${r.key}#$n" }
    }
    /** The name of the page on top. */
    val here: String get() = ids.last()

    /** True for pages people wander through: Back goes over them step by step, in the order they were opened. */
    private fun wanders(r: Route) = r is Route.Details || r is Route.Person || r is Route.Saga || r is Route.Collection || r is Route.BoxSet || r is Route.Lists || r is Route.Brand || r is Route.Provider || r is Route.Browse

    fun go(route: Route) {
        // Settings, tabs and the like stand on the stack once: asking again returns to them.
        // A title or a person met again is a new step, so Back retraces every one. Out of the player the page under it is meant.
        val last = stack.indexOfLast { it.key == route.key }
        val step = last in 0 until stack.lastIndex && wanders(route) && stack.size < STEPS && stack.subList(last + 1, stack.size).none { it is Route.Player || it is Route.Trailer }
        val at = if (step) -1 else last
        // A new page opens from the card, tile or button in focus. A film starts at once, from nowhere.
        if (at < 0 && route !is Route.Player && route !is Route.Trailer) Lift.opened(if (last < 0) route.key else "${route.key}#${stack.count { it.key == route.key } + 1}")
        if (at >= 0) { while (stack.size > at + 1) stack.removeAt(stack.lastIndex); stack[at] = route } else stack += route
        settling = false
    }

    /** What this TV asks before it shows a page again, while the profiles page stands there for that. */
    var door by mutableStateOf(app.aurora.tv.Door.Asks.Nothing)
        private set

    /** Asks who is watching. The pages of [profile] stay behind the question, and come back when it is still them. */
    fun askWho(profile: String?, asks: app.aurora.tv.Door.Asks) {
        if (current is Route.SignIn || current == Route.Connect) return
        // A film picks up from the place the server keeps.
        val pages = stack.map { if (it is Route.Player) Route.Player(it.request.copy(startAt = null)) else it }.takeIf { it.first() is Route.Main } ?: listOf(Route.Main())
        reset(Route.Profiles)
        left = Left(profile, pages)
        door = asks
    }

    /** Swap the current page, for flows such as sign-in that should not come back on Back. */
    fun replace(route: Route) { stack[stack.lastIndex] = route }

    /** Start over at [route], forgetting everything before. */
    fun reset(route: Route) { stack.clear(); stack += route; resets++; aside = null; door = app.aurora.tv.Door.Asks.Nothing; if (route is Route.Main || route == Route.Connect) left = null; Lift.keep(emptySet()) }

    /** The pages that stood open when the sign-in ran out, and who was watching. */
    private class Left(val profile: String?, val pages: List<Route>)
    private var left: Left? = null
    /** Who was watching when the sign-in ran out, while signing in again. */
    val leftBy: String? get() = left?.profile
    /** Another server's sign-in: the pages kept from the one before mean nothing there. */
    fun forgetLeft() { left = null }

    /** The server ended the sign-in of [profile]: ask for a new one on [server], and keep the pages for after it. */
    fun signInAgain(server: String, profile: String?) {
        if (current is Route.SignIn) return
        // A film picks up from the place the server keeps, not from where it was first asked to start.
        val pages = stack.map { if (it is Route.Player) Route.Player(it.request.copy(startAt = null)) else it }
        reset(Route.SignIn(server, expired = true))
        left = Left(profile, pages)
    }

    /** [profile] is watching now: on the pages they had open when the sign-in ran out, else from the main page. */
    fun begin(profile: String?) {
        val l = left
        reset(Route.Main())
        if (l != null && l.profile == profile && l.pages.firstOrNull() is Route.Main) { stack.clear(); stack += l.pages }
    }

    /** Counts resets. Each one forgets every page's saved state: a new profile starts clean, not on the last one's tab. */
    var resets by androidx.compose.runtime.mutableIntStateOf(0)
        private set

    /** The main page's tab now, so a page opened from it knows where the rail stands. */
    var tab: Tab by androidx.compose.runtime.mutableStateOf(Tab.Home)

    /** A tab asked for from another page's rail. The main page takes it and clears it. */
    var wantTab by androidx.compose.runtime.mutableStateOf<Tab?>(null)

    /** Search was asked for by name from another page: it starts empty. The Search page takes it and clears it. */
    var newSearch by androidx.compose.runtime.mutableStateOf(false)

    /** A library page tab asked for from Home ("All films"). The Films or Series page takes it and clears it. */
    var wantLibraryTab by androidx.compose.runtime.mutableStateOf<String?>(null)

    /** The Films or Series page, opened on one of its own tabs. */
    fun openLibrary(tab: Tab, libraryTab: String) { wantLibraryTab = libraryTab; home(tab) }

    /** Back to the main page on [tab], dropping the pages above it. */
    fun home(tab: Tab) {
        val at = stack.indexOfFirst { it is Route.Main }
        if (at < 0) { reset(Route.Main(tab)); return }
        // The profile's page is a visit: Back from it returns to the page it was opened from (RC Part B, B2).
        // Every other tab starts afresh, as before.
        aside = if (tab == Tab.You && stack.size > at + 1) Aside(this.tab, stack.subList(at + 1, stack.size).toList()) else null
        wantTab = tab
        if (tab == Tab.Search) newSearch = true
        while (stack.size > at + 1) stack.removeAt(stack.lastIndex)
    }

    /** The pages the profile's page was opened over, and the tab under them. */
    class Aside(val tab: Tab, val pages: List<Route>)
    var aside: Aside? = null
        private set

    /** Back from the profile's page: puts back the pages it was opened over. False when there are none. */
    fun returnFromYou(): Boolean {
        val a = aside ?: return false
        aside = null
        if (stack.size != 1 || stack.last() !is Route.Main) return false
        wantTab = a.tab
        stack += a.pages
        settling = true
        return true
    }

    /** Forgets the pages put aside: another tab was chosen. */
    fun forgetAside() { aside = null }

    fun back(): Boolean {
        if (stack.size <= 1) return false
        stack.removeAt(stack.lastIndex)
        settling = true
        return true
    }

    /**
     * True for a moment after Back has returned to a page. A second Back in that moment is the same
     * wish pressed twice, such as leaving a film whose controls had already hidden. The page it lands
     * on does not take it as "open the side menu".
     */
    var settling by androidx.compose.runtime.mutableStateOf(false)
}

/** How many pages Back retraces one by one. Past that, a page met again is returned to. */
private const val STEPS = 24

val LocalNav = staticCompositionLocalOf<Navigator> { error("Navigator not provided") }

/**
 * What a screen reader says when a page opens, so a listener knows where a press has taken them.
 * Home's own tabs name themselves; a title page and a person's page speak their own heading.
 */
fun paneName(route: Route): String? = when (route) {
    Route.Connect -> "Connect to your server"
    is Route.SignIn -> "Sign in"
    Route.Profiles -> "Who’s watching"
    is Route.Main -> null
    is Route.Details -> "Title page"
    is Route.Player -> "Player"
    is Route.Browse -> "Browse"
    is Route.Brand -> route.filter.title ?: "Browse"
    is Route.Provider -> route.of.name
    is Route.Person -> route.name.ifBlank { "Person" }
    is Route.Lists -> "List"
    is Route.Collection -> route.name.ifBlank { "Collection" }
    is Route.BoxSet -> route.name.ifBlank { "Box set" }
    Route.TasteSeed -> "Tell us what you like"
    Route.Taste -> "Your taste"
    Route.WatchTonight -> "Can’t decide"
    Route.HomeRows -> "Home rows"
    Route.SubtitleStyle -> "Subtitle style"
    Route.Reports -> "Your reports"
    is Route.SettingsPage -> "Settings, " + route.id.replace('-', ' ')
    Route.Sagas -> "Sagas"
    Route.KidsSetup -> "Kids mode"
    is Route.Looks -> "Look"
    Route.Faces -> "Your picture"
    Route.Directors -> "Directors"
    Route.Actors -> "Actors"
    Route.Studios -> "Studios"
    is Route.Saga -> "Road"
    is Route.Laurels -> app.aurora.silo.discover.Laurels.title(route.id)
    Route.Advent -> "Advent calendar"
    Route.YearReview -> "Your year"
    Route.MovieNight -> "Movie Night"
    Route.Badges -> "Badges"
    Route.Channels -> "Channels"
    Route.Networks -> "Networks"
    Route.Quiz -> "Quiz"
    Route.BlindTicket -> "Blind ticket"
    Route.TimeMachine -> "Time Machine"
    Route.Moments -> "Moments"
    is Route.Trailer -> "Trailer, " + route.title
    is Route.RowGrid -> route.title
    is Route.RowMaker -> "Make a row"
    Route.SimpleSetup -> "Simple mode"
    is Route.Categories -> "Categories"
    Route.Coming -> "Coming Up"
    Route.Lounge -> "The Lounge"
    Route.Inbox -> "Notifications"
    Route.Passport -> "Cinema Passport"
    Route.SeenIt -> "Seen it?"
    Route.Duels -> "Poster Duels"
    Route.Quests -> "Quests"
    Route.OnThisDay -> "On this day"
    Route.SixDegrees -> "Six Degrees"
}

/**
 * A page opens out of the thing that was pressed. The page before it pushes in towards that card
 * as it fades, and the new page grows from the same point. Back runs the film the other way, so
 * the page folds into the card that focus returns to. Both pages move as whole layers: nothing
 * is drawn twice and no artwork is copied.
 *
 * Settings, Appearance, Navigation & Cards, Pages open from the card switches it off, and so does Reduce motion.
 * Pages then fade, as they did before 0.37.
 */
object Lift {
    /** The setting. */
    @Volatile var on = true
    /** The focused target, as the layout reports it. Read only when a page is asked for. */
    @Volatile var focus: LayoutCoordinates? = null
    /** What the focused target shows, and the wide picture its page opens on: that picture can travel. */
    @Volatile var art: Pair<String, String>? = null
    /** The focused target's own lettering, where it has some. */
    @Volatile var logo: String? = null
    /** The wide picture that fills the page in view, and where that page shows its title's lettering. */
    @Volatile var behind: String? = null
    @Volatile var billed: androidx.compose.ui.geometry.Rect? = null
    /** Where the title page in view shows its lettering. Empty from the press until that page has its words. */
    var landing by mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
    /** Where the last title on its way to a page was sent, before that page was there. */
    @Volatile var aimed: androidx.compose.ui.geometry.Rect? = null
    /** The lettering is on its way: the page it left shows its own no longer, so the title is never there twice. */
    var aloft by mutableStateOf(false)
    /** The lettering is on its way home from a film: the page's other words wait until it has landed. */
    var homing by mutableStateOf(false)
    /** How far a journey has come, so one that is turned back halfway starts from where the picture is. Null when none is under way. */
    @Volatile var midway: Float? = null
    /** The speed it had there, so turning back bends its way and never stops it. */
    @Volatile var pace = 0f
    /** When the page in view was asked for: its words wait for the picture, and no longer than that. */
    @Volatile var askedAt = 0L
    /** A picture is on its way between a card and its page. Work that is not part of the move waits for it: see [rememberLanded]. */
    var flying by mutableStateOf(false)
    /** The pages whose opening is over: what they held back is there, and stands at once when they are come back to. */
    val landed: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet())
    /** Until when the page on its way in or out has not reached its place. A film is not waited for: its page asks for everything at once. */
    @Volatile private var movingUntil = 0L
    /** A page is on its way in or out at this moment. Read when something is about to begin, never to follow the move. */
    val moving: Boolean get() = androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { flying } || toGo() > 0
    /** What is left of the move, in ms. No move takes longer than [FLY_MS]: a time further off is one from a clock that has begun anew since. */
    private fun toGo(): Long = (movingUntil - android.os.SystemClock.uptimeMillis()).takeIf { it in 1..FLY_MS.toLong() } ?: 0L
    /** A move of [ms] begins now. */
    fun moves(ms: Int) { movingUntil = if (!on || Motion.reduced || strained) 0L else android.os.SystemClock.uptimeMillis() + ms }
    /** What the server answers while a page is on its way is shown once the page is in its place: built halfway, it stops the picture. */
    suspend fun still() { val left = toGo(); if (left > 0) kotlinx.coroutines.delay(left) }
    /** The page under [key] opens with a move, and not with a plain fade. */
    fun opens(key: String): Boolean = on && !Motion.reduced && !strained && of(key) != null
    /** When the page asked for last has its picture in place, in ms from now. */
    fun left(key: String): Long = (askedAt + (if (flight(key) != null) FLY_MS else OPEN_MS) - android.os.SystemClock.uptimeMillis()).coerceIn(0L, FLY_MS.toLong())
    /** The longest a page holds anything back. */
    const val WAIT_MS = 1800L
    /** The lines of words that have risen into place, by page and order. */
    val risen: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet())
    /** The lines still on their way up. What a page shows while it loads and what it shows once it has are one line, and rise as one. */
    val rising = HashMap<String, androidx.compose.animation.core.Animatable<Float, androidx.compose.animation.core.AnimationVector1D>>()
    private val origins = HashMap<String, TransformOrigin>()
    private val flights = HashMap<String, Flight>()

    /**
     * A card that becomes its page: where it stood, the picture it showed and the page's own wide picture.
     * One picture travels over two still pages, so a turn costs less to draw than moving a whole page did.
     * A tile without a picture has none here either: its own plain ground grows to be the page.
     */
    data class Flight(
        val from: androidx.compose.ui.geometry.Rect, val small: String?, val large: String?,
        /** The title's lettering, and where it starts from. */
        val logo: String? = null, val logoFrom: androidx.compose.ui.geometry.Rect? = null,
        /** The page behind the card shows [large] already: the picture stands still, and only the lettering moves. */
        val still: Boolean = false,
    )

    /**
     * A film on its way home: the lettering which came from a page to the player's bar goes back to it, while the picture dims to
     * the page's own. [title] is what the player shows now, [inBar] whether its name stands in the bar at this moment.
     */
    class Home(val key: String, val title: app.aurora.silo.Item, val inBar: Boolean)
    @Volatile var home: Home? = null

    /** The way home from the player's page [from] to [to]: only to the title's own page or to the billboard that started it, and only on a device that keeps the beat. */
    @Synchronized private fun homeward(from: String, to: String): Home? = home?.takeIf { h ->
        val own = h.title.seriesId ?: h.title.id
        h.key == from && step == 0 && (to == "main" || to == "details:$own" || to.startsWith("details:$own#") || to == "details:${h.title.id}" || to.startsWith("details:${h.title.id}#"))
    }

    const val OPEN_MS = 340
    /** How long the film takes to dim to the picture of its page. */
    const val HOME_MS = 320
    /** How long the film has before that to come to rest on its page's own crop: two pictures a hair apart would show every line twice. */
    const val SETTLE_MS = 80
    /** How long the lights take to go down over a page as its film begins. Until then the page keeps its own look. */
    const val LIGHTS_MS = 320
    /** The travelling picture: its journey, and the blend at either end where the page's words come and go. */
    const val FLY_MS = 380
    const val FLY_SEAM_MS = 120
    const val FOLD_MS = 300
    /** How long a page blends as it arrives or leaves. The rest of its move it is drawn as it is. */
    const val SEAM_MS = 100
    /** How long the words of a page take to go as its picture leaves for the card. */
    const val SINK_MS = 100
    /** How long the words in the way of a travelling title take to go. */
    const val CLEAR_MS = 50
    /** Page turns counted before a device is judged, and the share of frames on time under which it is strained. */
    const val STRAIN_TURNS = 12L
    const val STRAIN_PERCENT = 90.0

    /**
     * How much of the journey this device is given: 0 the whole of it, 1 a lighter one, which is one picture and nothing
     * else on the move, 2 a short fade. Set by [judge] from the speed page's own count, never from a guess at the hardware.
     */
    @Volatile var step = 0
        private set
    /** This device cannot keep even the lighter move on the screen's beat: pages change with a short fade, for now. */
    var strained: Boolean
        get() = step == 2
        set(v) { step = if (v) 2 else 0; markTurns = 0; markSum = 0.0; rest = REST_TURNS; tried = false }
    /** Where the count stood when the present step began, and how many page turns on the beat it takes to try the fuller one again. */
    private var markTurns = 0L; private var markSum = 0.0; private var rest = REST_TURNS; private var tried = false
    const val REST_TURNS = 24L
    const val EASY_PERCENT = 97.0

    /**
     * Looks at the page turns counted since the last change. Under [STRAIN_PERCENT] of frames on time over [STRAIN_TURNS] of
     * them, the journey gets one step lighter. After [REST_TURNS] that kept the beat it gets one step fuller, and if that
     * proves too much again, the next try waits twice as long: a bad minute at the start never costs a whole evening.
     */
    @Synchronized fun judge(turns: Long, percent: Double?) {
        if (percent == null) return
        if (turns < markTurns) { markTurns = 0; markSum = 0.0 }
        val n = turns - markTurns; if (n <= 0) return
        val share = (percent * turns - markSum) / n
        val to = when {
            step < 2 && n >= STRAIN_TURNS && share < STRAIN_PERCENT -> { if (tried) rest = (rest * 2).coerceAtMost(REST_TURNS * 8); tried = false; step + 1 }
            step > 0 && n >= rest && share >= EASY_PERCENT -> { tried = true; step - 1 }
            else -> { if (n >= LOOK_BACK) { markTurns = turns; markSum = percent * turns }; return }
        }
        step = to; markTurns = turns; markSum = percent * turns
    }
    /** Page turns older than this no longer count against a device, or for it. */
    private const val LOOK_BACK = 48L * 4

    /** The middle of [x], [y] as a share of a screen [w] by [h], kept inside it. */
    fun origin(x: Float, y: Float, w: Float, h: Float): TransformOrigin? =
        if (w <= 0f || h <= 0f) null else TransformOrigin((x / w).coerceIn(0f, 1f), (y / h).coerceIn(0f, 1f))

    /** The page under [key] is asked for now: it opens from where focus sits. */
    @Synchronized fun opened(key: String) {
        val o = runCatching {
            focus?.takeIf { it.isAttached }?.let { c ->
                val b = c.boundsInRoot(); val root = c.findRootCoordinates().size
                origin(b.center.x, b.center.y, root.width.toFloat(), root.height.toFloat())
            }
        }.getOrNull()
        if (o != null) origins[key] = o else origins.remove(key)
        val a = art
        val c = if (o == null || key.startsWith("player")) null else runCatching { focus?.boundsInRoot() }.getOrNull()?.takeIf { it.width > 0f && it.height > 0f }
        val f = if (c == null) null else if (a == null || CARRIED.none { key.startsWith(it) }) Flight(c, null, null) else {
            val still = a.second == behind && billed != null
            // A wide card shows the lettering low on its left. A poster has it painted in, so it comes up on the way.
            val low = androidx.compose.ui.geometry.Rect(c.left + c.width * 0.045f, c.bottom - c.height * 0.4f, c.left + c.width * 0.645f, c.bottom - c.height * 0.08f)
            Flight(c, a.first, a.second, logo, if (still) billed else low, still)
        }
        askedAt = android.os.SystemClock.uptimeMillis()
        if (key.startsWith("details:")) landing = null
        if (f != null) flights[key] = f else flights.remove(key)
        moves(if (o == null || key.startsWith("player") || key.startsWith("trailer")) 0 else if (f != null) FLY_MS else OPEN_MS)
    }

    /** A test, or a caller that knows the place, says where the page under [key] opens from. */
    @Synchronized fun put(key: String, o: TransformOrigin) { origins[key] = o }
    @Synchronized fun of(key: String): TransformOrigin? = origins[key]
    /** The journey of the page under [key]. The lighter one is a single picture, the page's own, with no lettering and no blend on the way. */
    @Synchronized fun flight(key: String): Flight? = flights[key]?.let { if (step == 1) it.copy(small = it.large ?: it.small, logo = null, logoFrom = null) else it }
    /** The wide picture that travelled to the title page of [id], for the page to show until its own words are there. */
    @Synchronized fun pictureOf(id: String, kind: String = "details:"): String? =
        (flights.keys.filter { it.startsWith("$kind$id#") }.maxByOrNull { it.substringAfterLast('#').toIntOrNull() ?: 0 } ?: "$kind$id").let { flights[it]?.large }
    /** Pages that open on the very picture their tile carries. */
    private val CARRIED = listOf("details:", "saga:", "channels")
    @Synchronized fun put(key: String, f: Flight) { flights[key] = f }
    @Synchronized fun keys(): Set<String> = origins.keys.toSet()
    /** Pages that left the stack are forgotten. */
    @Synchronized fun keep(live: Set<String>) { origins.keys.retainAll(live); flights.keys.retainAll(live); landed.retainAll(live); risen.removeAll { it.substringBeforeLast('|') !in live }; rising.keys.removeAll { it.substringBeforeLast('|') !in live } }

    /** What a move from [from] to [to] is, with [live] the pages on the stack once it is made. */
    sealed interface Turn {
        data object Fade : Turn
        /** A film begins: the lights go down over the page as it stands, and nothing on it moves. */
        data object Lights : Turn
        data class Open(val at: TransformOrigin, val fly: Flight? = null) : Turn
        data class Fold(val at: TransformOrigin, val fly: Flight? = null, val home: Home? = null) : Turn
    }

    fun turn(from: String, to: String, live: Set<String>, moving: Boolean = on && !Motion.reduced && !strained): Turn {
        if (!moving || from == to) return Turn.Fade
        // Forward: the page left behind is still on the stack and the new one knows its card.
        if (from in live) return if (to.startsWith("player") || to.startsWith("trailer")) Turn.Lights else of(to)?.let { Turn.Open(it, flight(to)) } ?: Turn.Fade
        // Back: the page being left is gone from the stack and folds into the card it came from.
        homeward(from, to)?.let { return Turn.Fold(of(from) ?: TransformOrigin.Center, null, it) }
        return of(from)?.let { Turn.Fold(it, flight(from)) } ?: Turn.Fade
    }

    /**
     * One page blends at a time, and for a short while.
     *
     * A page that is part-way see-through is drawn into a buffer of its own on every frame. With
     * the page leaving and the page arriving both fading, that was two full screens a frame, and
     * on a Fire TV Stick a third of a move's frames came late. Every page is opaque, so the page
     * beneath is left as it is and the page above does the moving: it blends for [SEAM_MS] at the
     * seam and is drawn straight for the rest. [depth] is how deep the page arriving sits in the
     * stack. A deeper page draws above: forward it covers the page it opens from, and back it is
     * uncovered by the page that folds away.
     */
    fun spec(t: Turn, depth: Int = 0, /** The page arriving lies beneath the one that leaves. */ back: Boolean = false): ContentTransform = when {
        t is Turn.Lights -> fadeIn(tween(LIGHTS_MS)) togetherWith held(LIGHTS_MS)
        // Back with a plain fade: the page above goes, over a page that is there. The one beneath coming up would never be seen.
        // It is one layer on any box, so it takes its time on a weak one too.
        t is Turn.Fade && back -> EnterTransition.None togetherWith fadeOut(tween(G.normal))
        // The picture travels above both pages (see Travel). The new page waits unseen until it has arrived: it is there in
        // one frame then, under a picture that covers it. A blend nobody could see cost a full screen of its own on every frame.
        t is Turn.Open && t.fly != null -> fadeIn(snap(delayMillis = FLY_MS)) togetherWith held(FLY_MS)
        // Back: the picture is on its way to the card in the first frame, and what stood on it sinks away under it: never gone in one frame.
        t is Turn.Fold && t.fly != null -> EnterTransition.None togetherWith fadeOut(tween(SINK_MS))
        // Back from a film: its page is there, and the film dims away over it. The lettering goes home above both.
        t is Turn.Fold && t.home != null -> EnterTransition.None togetherWith fadeOut(tween(HOME_MS, delayMillis = SETTLE_MS))
        else -> plain(t)
    }.apply { targetContentZIndex = depth.toFloat() }

    /** The one spring of every page, with a picture or without: it starts at once, and a page turned back halfway keeps its speed. */
    fun beat(): androidx.compose.animation.core.SpringSpec<Float> = androidx.compose.animation.core.spring(1f, 300f, 0.002f)

    private fun plain(t: Turn): ContentTransform = when (t) {
        Turn.Fade, Turn.Lights -> (if (strained) G.fast else G.normal).let { ms -> fadeIn(tween(ms)) togetherWith held(ms) }
        is Turn.Open ->
            (fadeIn(tween(SEAM_MS)) + scaleIn(beat(), initialScale = 0.92f, transformOrigin = t.at)) togetherWith held(OPEN_MS)
        is Turn.Fold ->
            EnterTransition.None togetherWith
                (scaleOut(beat(), targetScale = 0.92f, transformOrigin = t.at) + fadeOut(tween(SEAM_MS, delayMillis = FOLD_MS - SEAM_MS)))
    }

    /** The page beneath for [ms]: drawn as it is, then gone once the page above covers it. */
    private fun held(ms: Int): ExitTransition = fadeOut(snap(delayMillis = ms))
}

/** Tells [Lift] where the target in focus sits. One small node: it measures and draws nothing. */
private class LiftSourceNode(var art: Pair<String, String>?, var logo: String?) : Modifier.Node(), FocusEventModifierNode {
    private var mine: LayoutCoordinates? = null
    override fun onFocusEvent(focusState: FocusState) {
        if (focusState.isFocused) {
            mine = runCatching { requireLayoutCoordinates() }.getOrNull()
            Lift.focus = mine; Lift.art = art; Lift.logo = logo
        } else drop()
    }
    override fun onDetach() { drop() }
    private fun drop() {
        if (mine != null && Lift.focus === mine) { Lift.focus = null; Lift.art = null; Lift.logo = null }
        mine = null
    }
}

private data class LiftSourceElement(val art: Pair<String, String>?, val logo: String?) : ModifierNodeElement<LiftSourceNode>() {
    override fun create() = LiftSourceNode(art, logo)
    override fun update(node: LiftSourceNode) { node.art = art; node.logo = logo }
}

/** [small] is the picture this target shows, [large] the wide one its page opens on, [logo] the title's lettering. With both pictures, they travel. */
fun Modifier.liftSource(small: String? = null, large: String? = null, logo: String? = null): Modifier = this then LiftSourceElement(if (small != null && large != null) small to large else null, logo)

/**
 * The picture that travels between a card and its page. Forward it grows out of the card to fill the
 * screen, sharpens into the page's own picture and lets the words come up. Back it returns to the card.
 */
@Composable
private fun Travel(nav: Navigator) {
    val here = nav.here
    val was = remember { arrayOf(here) }
    val turn = remember(here) {
        val from = was[0]; was[0] = here
        Lift.turn(from, here, nav.ids.toHashSet())
    }
    (turn as? Lift.Turn.Fold)?.home?.let { h -> androidx.compose.runtime.key(here) { app.aurora.tv.ui.player.Homeward(h, main = here == "main") }; return }
    val open = (turn as? Lift.Turn.Open)?.fly
    val fly = open ?: (turn as? Lift.Turn.Fold)?.fly ?: return
    val out = open != null
    androidx.compose.runtime.key(here, out) { Flying(fly, out, here) }
}

/** The outline of a card on its way to a page: its own cut at the start, which slides off past the edges as the picture opens, [way] 0 to 1. */
private data class Opening(val cut: app.aurora.tv.ui.theme.CutShape, val way: Float) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(size: androidx.compose.ui.geometry.Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density): androidx.compose.ui.graphics.Outline {
        val out = minOf(size.width, size.height) * 0.16f * way
        val o = cut.createOutline(androidx.compose.ui.geometry.Size(size.width + 2 * out, size.height + 2 * out), layoutDirection, density) as androidx.compose.ui.graphics.Outline.Generic
        return androidx.compose.ui.graphics.Outline.Generic(o.path.apply { translate(androidx.compose.ui.geometry.Offset(-out, -out)) })
    }
}

@Composable
private fun Flying(fly: Lift.Flight, out: Boolean, page: String) {
    val there = remember { androidx.compose.runtime.mutableStateOf(false) }
    // A journey turned back halfway starts from where the picture is, not from its end.
    val met = remember { Lift.midway }
    // 0 on the card, 1 across the whole screen.
    val way = remember { androidx.compose.animation.core.Animatable(met ?: if (out) 0f else 1f) }
    val seen = remember { androidx.compose.animation.core.Animatable(if (met != null || !out || !fly.still) 1f else 0f) }
    // The lettering takes over from the page's own at full strength: it never dims as the words round it give way.
    val leaving = remember { androidx.compose.runtime.mutableStateOf(!out) }
    val logo = fly.logo?.takeIf { app.aurora.tv.LocalGraph.current.features.titleArt }
    // Where the page's own lettering stands. Kept, for the way back: the page is gone by then.
    val spot = remember { arrayOfNulls<androidx.compose.ui.geometry.Rect>(1) }
    // Where the lettering will stand is worked out before it sets off, from the page's own measures. Should the page say otherwise
    // the goal itself moves there on a spring, so the way bends and never stops.
    val guess = app.aurora.tv.ui.screens.rememberLanding(if (out && logo != null && page.startsWith("details:")) page.removePrefix("details:").substringBeforeLast('#') else null)
    if (out) androidx.compose.runtime.SideEffect { Lift.aimed = guess }
    val goal = remember { androidx.compose.animation.core.Animatable(guess ?: fly.logoFrom ?: androidx.compose.ui.geometry.Rect.Zero, androidx.compose.ui.geometry.Rect.VectorConverter) }
    // On the way back the page below says where its own title stands: that is another title's place.
    if (!out && spot[0] == null) Lift.landing?.let { spot[0] = it }
    if (out) LaunchedEffect(Lift.landing) { val to = Lift.landing ?: return@LaunchedEffect; spot[0] = to; if (guess == null && way.value < 0.02f) goal.snapTo(to) else goal.animateTo(to, androidx.compose.animation.core.spring(1f, 300f, androidx.compose.ui.geometry.Rect(0.5f, 0.5f, 0.5f, 0.5f))) }
    androidx.compose.runtime.DisposableEffect(Unit) { Lift.flying = true; onDispose { Lift.flying = false } }
    androidx.compose.runtime.DisposableEffect(Unit) { Lift.aloft = logo != null && fly.logoFrom != null; onDispose { Lift.aloft = false } }
    LaunchedEffect(Unit) {
        // The app's own spring for pages: it starts at once and takes on the speed a journey turned back already had.
        val beat = Lift.beat()
        val speed = if (met != null) Lift.pace else 0f
        if (out) {
            if (seen.value < 1f) launch { seen.animateTo(1f, tween(Lift.FLY_SEAM_MS)) }
            way.animateTo(1f, beat, speed) { Lift.midway = value; Lift.pace = velocity }
            // The lettering stays on the picture until the page has its own. Never a page without a title.
            if (logo != null) kotlinx.coroutines.withTimeoutOrNull(HOLD_MS) { androidx.compose.runtime.snapshotFlow { Lift.landing.let { it != null && near(goal.value, it) } }.first { it } }
            Lift.midway = null; Lift.aloft = false; leaving.value = true
            seen.animateTo(0f, tween(Lift.FLY_SEAM_MS))
        } else {
            way.animateTo(0f, beat, speed) { Lift.midway = value; Lift.pace = velocity }
            Lift.midway = null; Lift.aloft = false
            seen.animateTo(0f, tween(Lift.FLY_SEAM_MS))
        }
        Lift.flying = false
        there.value = true
    }
    if (there.value) return
    // The page's own wide picture has loaded. Until then the card's stays under it, whatever the way.
    val wide = remember { androidx.compose.runtime.mutableStateOf(false) }
    val round = G.cardRadius
    val cut = app.aurora.tv.ui.components.cardShape()
    // A look that frames its picture shows its page round it: the page's ground comes up with the picture.
    val framed = app.aurora.tv.ui.theme.Look.now.framed && !fly.still
    val ground = G.ground; val print = app.aurora.tv.ui.theme.Look.now.print
    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().clearAndSetSemantics { }) {
        if (framed) androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().drawBehind { drawRect(ground, alpha = way.value.coerceIn(0f, 1f) * seen.value.coerceIn(0f, 1f)) })
        // The page behind shows this very picture: it stands still, and the words round it give way.
        if (fly.still) androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().graphicsLayer { alpha = seen.value }) { app.aurora.tv.ui.components.Backdrop(fly.large, foot = 0.55f) }
        else androidx.compose.foundation.layout.Box(
            androidx.compose.ui.Modifier.fillMaxSize().layout { m, c ->
                val p = way.value; val r = androidx.compose.ui.geometry.lerp(fly.from, app.aurora.tv.ui.components.TitleFoot.frame(c.maxWidth.toFloat(), c.maxHeight.toFloat(), this), p)
                val b = m.measure(androidx.compose.ui.unit.Constraints.fixed(r.width.toInt().coerceAtLeast(1), r.height.toInt().coerceAtLeast(1)))
                layout(c.maxWidth, c.maxHeight) {
                    b.placeWithLayer(r.left.toInt(), r.top.toInt()) {
                        alpha = seen.value; clip = true; compositingStrategy = LIGHT
                        shape = if (print) androidx.compose.foundation.shape.RoundedCornerShape(androidx.compose.ui.unit.lerp(round, G.rPanel, way.value.coerceIn(0f, 1f))) else if (cut is app.aurora.tv.ui.theme.CutShape) Opening(cut, way.value.coerceIn(0f, 1f)) else androidx.compose.foundation.shape.RoundedCornerShape(round * (1f - way.value).coerceIn(0f, 1f))
                    }
                }
            },
        ) {
            if (fly.small == null) androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().drawBehind { drawRect(androidx.compose.ui.graphics.lerp(G.surfaceHi, G.ground, way.value.coerceIn(0f, 1f))) })
            // Under a wide picture that covers it the card's own is not drawn: not twice over the whole screen, and not through it as it goes.
            else app.aurora.tv.ui.components.Art(fly.small, androidx.compose.ui.Modifier.fillMaxSize().drawWithContent { if (fly.large == fly.small || !wide.value || way.value < WIDE_AT) drawContent() })
            // A poster turns into the wide picture on its way.
            if (fly.large != fly.small) app.aurora.tv.ui.components.Art(fly.large, androidx.compose.ui.Modifier.fillMaxSize().graphicsLayer { alpha = (way.value * 2f - 0.3f).coerceIn(0f, 1f); compositingStrategy = LIGHT },
                alignment = androidx.compose.ui.Alignment.TopCenter, placeholder = androidx.compose.ui.graphics.Color.Transparent, onShown = { wide.value = true })
            // The dark side of the page's picture arrives with it, so the words come up on their own ground.
            if (fly.small != null && !print) androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().graphicsLayer { alpha = way.value; compositingStrategy = LIGHT }.background(
                androidx.compose.ui.graphics.Brush.horizontalGradient(0f to G.artShade.copy(alpha = 0.92f), 0.5f to G.artShade.copy(alpha = 0.60f), 0.68f to G.artShade.copy(alpha = 0.22f), 0.84f to androidx.compose.ui.graphics.Color.Transparent)))
            // The icing along the foot of a sweet picture sets on the way.
            if (framed && app.aurora.tv.ui.theme.Look.now.spec.cut == app.aurora.silo.look.Cut.Scallop) app.aurora.tv.ui.components.Drops(androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.BottomCenter).graphicsLayer { alpha = way.value.coerceIn(0f, 1f) })
        }
        val start = fly.logoFrom
        if (logo != null && start != null) {
            // A poster has its title painted in: the lettering comes up as the wide picture does.
            val painted = !fly.still && fly.from.height > fly.from.width
            // It leaves a card in its own colours and lands on the paper in ink.
            for (inked in if (print) listOf(false, true) else listOf(false)) app.aurora.tv.ui.components.Art(logo, androidx.compose.ui.Modifier.fillMaxSize().layout { m, c ->
                val end = if (out) goal.value else spot[0] ?: Lift.landing ?: start
                val r = androidx.compose.ui.geometry.lerp(start, end, way.value)
                val b = m.measure(androidx.compose.ui.unit.Constraints.fixed(r.width.toInt().coerceAtLeast(1), r.height.toInt().coerceAtLeast(1)))
                layout(c.maxWidth, c.maxHeight) { b.placeWithLayer(r.left.toInt(), r.top.toInt()) { alpha = (if (leaving.value) seen.value else 1f) * (if (painted) (way.value * 2f - 0.6f).coerceIn(0f, 1f) else 1f) * (if (!print) 1f else if (inked) way.value.coerceIn(0f, 1f) else 1f - way.value.coerceIn(0f, 1f)) } }
            }, scale = androidx.compose.ui.layout.ContentScale.Fit, alignment = androidx.compose.ui.Alignment.BottomStart, placeholder = androidx.compose.ui.graphics.Color.Transparent, ink = true, tint = if (inked) G.ink else null)
        }
    }
}

/** How far along the wide picture covers the card's own: from here its blend is full. */
private const val WIDE_AT = 0.65f

/** Whether [a] and [b] are one place to the eye. */
private fun near(a: androidx.compose.ui.geometry.Rect, b: androidx.compose.ui.geometry.Rect) = kotlin.math.abs(a.top - b.top) < 1.5f && kotlin.math.abs(a.bottom - b.bottom) < 1.5f && kotlin.math.abs(a.right - b.right) < 1.5f

/**
 * A line of a title page's words, [at] in their order. On the first visit it rises into place once the page's
 * picture has arrived, a beat after the line above it. It is there to be pressed all the while.
 */
@Composable
fun androidx.compose.ui.Modifier.arrives(at: Int, /** Beats after the picture. */ beat: Int = at): androidx.compose.ui.Modifier {
    if (Motion.reduced || !Lift.on || Lift.strained) return this
    // Once for each page: back from a player, or from one of its own tabs, the words stand where they were left.
    // The page's own name, not that of the page in view: with another opening above it, its words stay where they are.
    val nav = LocalNav.current
    val line = remember { "${nav.here}|$at" }
    val first = remember { line !in Lift.risen }
    if (!first) {
        // Back from a film its title is still on the way. The words come up round it when it has landed.
        val wait = Lift.homing && line.startsWith(nav.here + "|")
        val a = androidx.compose.animation.core.animateFloatAsState(if (wait) 0f else 1f, if (wait) snap() else tween(G.normal), label = "words")
        return graphicsLayer { alpha = a.value; compositingStrategy = LIGHT }
    }
    val a = remember { Lift.rising.getOrPut(line) { androidx.compose.animation.core.Animatable(0f) } }
    LaunchedEffect(Unit) {
        val left = Lift.askedAt + Lift.FLY_MS - Lift.FLY_SEAM_MS - android.os.SystemClock.uptimeMillis()
        kotlinx.coroutines.delay(left.coerceIn(0L, Lift.FLY_MS.toLong()) + beat * 40L)
        a.animateTo(1f, Motion.soft())
        Lift.risen += line; Lift.rising -= line
    }
    return graphicsLayer { alpha = a.value.coerceIn(0f, 1f); translationY = (1f - a.value) * 12.dp.toPx(); compositingStrategy = LIGHT }
}

/** A blend without a buffer of its own: each thing drawn is made see-through by itself. For single pictures and lines of words, where the two look alike. */
private val LIGHT = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha

/**
 * Whether the page's opening is over. While its picture travels only that picture moves: the rows of cards under the words are
 * built once it has landed and gone. True from the start for a page come back to, and where nothing travels.
 */
@Composable
fun rememberLanded(): Boolean {
    val nav = LocalNav.current
    val page = remember { nav.here }
    var there by remember { mutableStateOf(page in Lift.landed || !Lift.opens(page)) }
    if (!there) LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(Lift.left(page))
        kotlinx.coroutines.withTimeoutOrNull(Lift.WAIT_MS) { androidx.compose.runtime.snapshotFlow { Lift.flying }.first { !it } }
        Lift.landed += page; there = true
    }
    return there
}

/**
 * The cards of a row that comes after its page: the first at once, then one more on each frame. A whole row built in one frame is
 * the longest frame a page has. Kept by the page, so its row is dealt once and stands whole when it is come back to.
 */
class Deal(whole: Boolean) {
    private val out = androidx.compose.runtime.mutableIntStateOf(if (whole) Int.MAX_VALUE else 1)
    /** Whether the card [i] places from the first in view is there. */
    @Composable fun has(i: Int): Boolean = remember(i) { androidx.compose.runtime.derivedStateOf { i < out.intValue } }.value
    suspend fun out() { while (out.intValue < SEEN) { androidx.compose.runtime.withFrameNanos { }; out.intValue++ }; out.intValue = Int.MAX_VALUE }
    /** More than any row shows at once. */
    private companion object { const val SEEN = 8 }
}

/** How long the lettering waits on the picture for a page whose words are still on their way. */
private const val HOLD_MS = 1500L

/** Frames a page come back to takes to settle: about 0.4 s on a TV that keeps its beat, longer on one that does not. */
const val SETTLE_FRAMES = 24

@Composable
fun NavHost(nav: Navigator, content: @Composable (Route) -> Unit) {
    val holder = rememberSaveableStateHolder()
    val deep = remember { intArrayOf(nav.stack.size) }
    val back = remember(nav.here) { (nav.stack.size < deep[0]).also { deep[0] = nav.stack.size } }
    val keys = remember { mutableSetOf<String>() }
    // A second Back while the page it returned to is still settling is the same press landing twice: it does nothing.
    BackHandler(enabled = nav.stack.size > 1) { if (!nav.settling) nav.back() }
    val seen = remember { intArrayOf(nav.resets) }
    if (seen[0] != nav.resets) {
        seen[0] = nav.resets
        keys.forEach { holder.removeState(it) }
        keys.clear()
    }
    // A page is known by its name and by the start it belongs to. From the main page to the main page of another profile the name
    // is the same: known by that alone it stayed as it was, on the tab of the one before, with nothing left under the focus.
    fun kept(id: String) = "$id@${nav.resets}"
    AnimatedContent(
        targetState = kept(nav.here) to nav.current,
        contentKey = { it.first },
        transitionSpec = { Lift.spec(Lift.turn(initialState.first.substringBeforeLast('@'), targetState.first.substringBeforeLast('@'), nav.ids.toHashSet()), depth = nav.stack.size, back = back) },
        label = "nav",
    ) { (id, route) ->
        holder.SaveableStateProvider(id) {
            val name = paneName(route)
            // The page that is left stands still under the one that comes. It is drawn once, into one sheet, and that sheet is shown on
            // every frame of the move: not its picture, its shades, its sky and its cards all over again.
            val leaves = transition.targetState == androidx.compose.animation.EnterExitState.PostExit
            // Each page brings its own ground. A page beneath another is then hidden whole, and one page can move over another without either fading.
            androidx.compose.foundation.layout.Box(
                androidx.compose.ui.Modifier.fillMaxSize().graphicsLayer { compositingStrategy = if (leaves) androidx.compose.ui.graphics.CompositingStrategy.Offscreen else androidx.compose.ui.graphics.CompositingStrategy.Auto }.background(G.ground).then(if (name == null) androidx.compose.ui.Modifier else androidx.compose.ui.Modifier.semantics { paneTitle = name })
            ) { content(route) }
        }
    }
    Travel(nav)
    // The speed page counts the frames of every move between pages on their own.
    // Every move but the first showing of the first page. Back to that page is a move too: it went uncounted before.
    val shown = remember { booleanArrayOf(false) }
    val here = nav.here
    // The speed page keeps its count by page: by kind, so no film's or person's name stands there.
    val counted = when (val r = nav.current) { is Route.Main -> nav.tab.label; is Route.Details -> "Title pages"; is Route.Player -> "Player"; is Route.SettingsPage -> "Settings"; is Route.Person -> "People"; else -> "Other pages" }
    androidx.compose.runtime.SideEffect { app.aurora.tv.Pulse.page = counted }
    LaunchedEffect(here) {
        if (shown[0]) {
            // The moves so far are judged before this one is counted: a device that cannot keep them on the beat gets a short fade.
            app.aurora.tv.Pulse.report().let { Lift.judge(it.turns, it.turnPercent) }
            app.aurora.tv.Pulse.pageTurn(if (Lift.flight(here) != null) Lift.FLY_MS + Lift.FLY_SEAM_MS.toLong() else Lift.OPEN_MS + 60L)
            if (back) Lift.moves(Lift.FLY_MS)
        }
        shown[0] = true
        // The move has its opening point by now: pages off the stack give theirs up.
        Lift.keep(nav.ids.toHashSet())
        // A page come back to settles over a few frames. Until then a second Back does not open the side menu.
        if (nav.settling) { repeat(SETTLE_FRAMES) { androidx.compose.runtime.withFrameNanos { } }; nav.settling = false }
    }
    // Drop saved state for pages that left the stack, so memory stays flat on long sessions.
    val live = nav.ids.map(::kept).toSet()
    (keys - live).forEach { holder.removeState(it) }
    keys.clear(); keys += live
}
