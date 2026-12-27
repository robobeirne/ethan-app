package app.aurora.touch

import app.aurora.silo.look.provider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Where the app stands before the library opens. */
enum class Gate { SignIn, Profiles, Library }

/**
 * The places of the app. [phone] marks the five the phone's bar holds; the tablet's rail holds
 * them all, and the You page leads to the rest on a phone.
 */
enum class Tab(val label: String, val phone: Boolean = true) {
    Home("Home"), Films("Films"), Series("Series"), Search("Search"), Kids("Kids", phone = false), World("International", phone = false), MyList("My List", phone = false), Lounge("Lounge", phone = false), Downloads("Downloads", phone = false), More("You");

    companion object {
        /** The rail's order: Home and Search first, as on a phone, then the library. Settings stands under them at the foot. */
        val rail = listOf(Home, Search, Films, Series, Kids, World, MyList, Downloads, Lounge)
    }
}

/** A page laid over the tabs. The tabs stay underneath, so Back returns to the same scroll place. */
@Serializable
sealed interface Page {
    @Serializable data class Title(val id: String, val name: String) : Page
    @Serializable data class Row(val sectionId: String, val name: String) : Page
    /** A grid of titles under a filter: a genre, a decade, a network's or studio's every title. */
    @Serializable data class Browse(val filter: app.aurora.touch.library.BrowseFilter) : Page
    /** One network or studio as rows, with a button to its every title. */
    @Serializable data class Brand(val filter: app.aurora.touch.library.BrowseFilter) : Page
    /** A streaming service or channel as a place of its own, in its own colours: its films and series together. */
    @Serializable data class Provider(val of: app.aurora.silo.discover.Provider) : Page
    /** Every network, or with [studios] every studio, on shelves. */
    @Serializable data class Makers(val studios: Boolean) : Page
    /** Every saga, director or actor road: [which] is "sagas", "directors" or "actors". */
    @Serializable data class Roads(val which: String) : Page
    /** One road: a saga, a director, an actor or a prize. */
    @Serializable data class Saga(val id: String) : Page
    /** Every list of Films or Series, grouped: [kind] is "movies" or "series". */
    @Serializable data class Categories(val kind: String) : Page
    /** One list of the Categories page as a grid. */
    @Serializable data class List(val kind: String, val id: String) : Page
    /** The next 30 days of new episodes and releases. */
    @Serializable data object ComingUp : Page
    /** Silo's inbox for this profile. */
    @Serializable data object Notifications : Page
    /** The places a child chooses from. */
    @Serializable data object Places : Page
    /** The drawn faces, for the profile in use. */
    @Serializable data object Faces : Page
    /** What this profile watched, and the titles it hid. */
    @Serializable data object History : Page
    /** One person and everything of theirs on the server. */
    @Serializable data class Person(val id: String, val name: String) : Page
    /** One collection's titles: Silo's own when [server], else a profile's. */
    @Serializable data class Collection(val id: String, val name: String, val server: Boolean) : Page
    /** A film franchise in release order, as Silo groups it. */
    @Serializable data class BoxSet(val id: String, val libraryId: String?, val name: String) : Page
    /** Settings: every page when [id] is null, else one page of them. */
    @Serializable data class Settings(val id: String? = null, val at: String? = null) : Page
    /** The episodes of one series kept on this device. */
    @Serializable data class Downloaded(val seriesId: String, val name: String) : Page
    /** A page behind a Lounge tile: night, quiz, ticket, time, channels, advent, year, badges or tonight. */
    @Serializable data class Lounge(val what: String) : Page
    /** A place of the app opened from You or Home on a phone, with Back to where it was opened: Kids, My List, Downloads. */
    @Serializable data class Place(val tab: Tab) : Page
}

class Nav(gate: Gate) {
    var gate by mutableStateOf(gate)
    var tab by mutableStateOf(Tab.Home)
    val pages = mutableStateListOf<Page>()
    /** A tab of the Films or Series page asked for from elsewhere ("All films" on Home). That page takes it and clears it. */
    var libraryTab by mutableStateOf<String?>(null)

    /** A held Back swipe. */
    val drag = BackDrag()
    /** True when the pages went because a tab was chosen, and not by Back. */
    var jumped = false
        private set

    /** The place the last tap on the bar went to, for a page that greets who came by it. The page takes it and clears it. */
    var chosen: Tab? = null

    /** The tab that the one in view was opened from by choice. Back leads there once, then to Home, then out. Home is where every way ends: it leads nowhere. */
    private var from: Tab? = null

    /** The pages open over each tab that is not in view. A tab chosen again stands as it was left. */
    private val aside = androidx.compose.runtime.mutableStateMapOf<Tab, kotlin.collections.List<Page>>()
    /** Every page open over [t], in view or not. */
    fun over(t: Tab): kotlin.collections.List<Page> = if (t == tab) pages else aside[t].orEmpty()

    /** The place the bar lights: the one in view, or You for what You leads to, wherever it was opened from. */
    fun lit(places: kotlin.collections.List<Tab>): Tab = (pages.firstOrNull { it is Page.Place } as? Page.Place)?.tab?.let { if (it in places) it else Tab.More } ?: tab

    /** Counts the taps on the tab already in view, with nothing over it: its page then goes to its top. */
    var again by androidx.compose.runtime.mutableIntStateOf(0)
        private set

    fun open(p: Page) {
        // In Kids mode the grown-ups' door alone leads to Settings, whatever else asks for it.
        if (KidsMode.on && p is Page.Settings && !GrownUps.through && pages.none { it is Page.Settings }) return
        jumped = false; if (pages.lastOrNull() != p) pages += p
    }

    /** Goes to a tab's own page and closes every page over it. The tab it leaves keeps its pages. */
    fun to(t: Tab) { came(t); swap(t); aside -= t; pages.clear() }

    private fun came(t: Tab) { if (t != tab) from = tab.takeIf { t != Tab.Home } }

    /** Home, with nothing open over any tab: the app changes hands. */
    fun anew() { jumped = true; pages.clear(); aside.clear(); from = null; tab = Tab.Home }

    /** What a tap on the bar does: another tab as it was left, or, on the tab in view, back to its first page and then to its top. */
    fun choose(t: Tab) {
        if (t != tab) { chosen = t; came(t); swap(t) }
        else if (pages.isNotEmpty()) { jumped = true; pages.clear() }
        else { again++; if (t == Tab.Films || t == Tab.Series) libraryTab = app.aurora.silo.discover.LibraryTabs.HOME }
    }

    private fun swap(t: Tab) {
        jumped = true
        if (t == tab) return
        aside[tab] = unlocked(pages)
        pages.clear(); tab = t
        aside.remove(t)?.let { pages += it }
    }

    /** In Kids mode Settings is open for the grown-up who passed the door and for nobody after: it is never kept. */
    private fun unlocked(l: kotlin.collections.List<Page>): kotlin.collections.List<Page> = if (KidsMode.on) l.takeWhile { it !is Page.Settings } else l.toList()

    /** The app went out of sight. In Kids mode Settings closes, and the door is locked again. */
    fun lock() {
        if (!KidsMode.on) return
        val keep = unlocked(pages)
        if (keep.size < pages.size) { jumped = true; pages.clear(); pages += keep }
    }

    /** Opens what a tile leads to. */
    fun go(way: app.aurora.touch.library.Way) = open(when (way) {
        app.aurora.touch.library.Way.Networks -> Page.Makers(studios = false)
        app.aurora.touch.library.Way.Studios -> Page.Makers(studios = true)
        app.aurora.touch.library.Way.Sagas -> Page.Roads("sagas")
        app.aurora.touch.library.Way.Directors -> Page.Roads("directors")
        app.aurora.touch.library.Way.Actors -> Page.Roads("actors")
        is app.aurora.touch.library.Way.Saga -> Page.Saga(way.id)
        is app.aurora.touch.library.Way.Categories -> Page.Categories(way.kind)
    })

    /** Words for the Search page to look for, as a missing stop on a road asks. Search takes them and clears them. */
    var searchText by mutableStateOf<String?>(null)

    fun searchFor(text: String) { searchText = text; to(Tab.Search) }

    /** The Films or Series page, opened on one of its own tabs. */
    fun openLibrary(t: Tab, libraryTab: String) { this.libraryTab = libraryTab; to(t) }

    /** Steps back once. False when there is nothing left to close, so the system may leave the app. */
    fun back(): Boolean {
        jumped = false
        if (pages.isNotEmpty()) { pages.removeAt(pages.lastIndex); return true }
        if (gate == Gate.Library && tab != Tab.Home) { swap(from ?: Tab.Home); from = null; return true }
        return false
    }

    /** A held Back: every page a chain of titles and people laid over this place goes at once. */
    fun start() { if (pages.isNotEmpty()) { jumped = true; pages.clear() } }

    val canGoBack: Boolean get() = pages.isNotEmpty() || (gate == Gate.Library && tab != Tab.Home)

    fun reset(to: Gate) { clearTheTable(); pages.clear(); aside.clear(); from = null; tab = Tab.Home; Memo.clear(); app.aurora.touch.library.Books.forget(); gate = to }

    @Serializable
    private class Kept(val tab: Tab, val pages: kotlin.collections.List<Page>, val aside: Map<Tab, kotlin.collections.List<Page>> = emptyMap(), val from: Tab? = null)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /**
         * Keeps the tab and the open pages when Android ends the app in the background, so coming
         * back and pressing Back from the player lands on the page the viewer left, not on Home.
         * [gate] says where the app stands now: the stack comes back only into the library.
         */
        fun saver(gate: () -> Gate) = Saver<Nav, String>(
            save = { json.encodeToString(Kept.serializer(), Kept(it.tab, it.unlocked(it.pages), it.aside.toMap(), it.from)) },
            restore = { text ->
                Nav(gate()).apply {
                    if (this.gate == Gate.Library) runCatching { json.decodeFromString(Kept.serializer(), text) }.getOrNull()?.let { tab = it.tab; pages += it.pages; aside += it.aside; from = it.from }
                }
            },
        )
    }
}

val LocalEnv = staticCompositionLocalOf<TouchEnv> { error("No TouchEnv") }
val LocalNav = staticCompositionLocalOf<Nav> { error("No Nav") }

/** Takes a page's list to its top when its tab is tapped while it is in view. */
@Composable
fun ToTop(act: suspend () -> Unit) {
    val nav = LocalNav.current
    val from = androidx.compose.runtime.remember { nav.again }
    androidx.compose.runtime.LaunchedEffect(nav.again) { if (nav.again != from) act() }
}

/** The system's way back: Android's key and swipe, iOS's swipe from the edge. [drag] follows a held swipe. */
@Composable
expect fun SystemBack(enabled: Boolean, drag: BackDrag, onBack: () -> Unit)

/** A film's own page and the Lounge's games take the whole screen, with the lights down. */
val Page.dark: Boolean get() = this is Page.Title || this is Page.Lounge

/** What this page wears. A game and the player have the room dark. A film's own page does as well, but on paper it stays on the paper, as its Home does. */
internal val Page?.palette: app.aurora.touch.design.Palette get() = app.aurora.touch.design.Look.let { if (this is Page.Lounge || this is Page.Title && !it.now.light) it.stage else it.now }

/** What the page on top wears. A provider's page wears that provider's colours, and so does every page opened from it. */
internal val List<Page>.palette: app.aurora.touch.design.Palette get() {
    val host = (lastOrNull { it is Page.Provider } as? Page.Provider)?.of?.takeIf { !KidsMode.on } ?: return lastOrNull().palette
    val top = last()
    return app.aurora.touch.design.Look.of(app.aurora.silo.look.Looks.provider(host), if (top is Page.Title || top is Page.Lounge) app.aurora.touch.design.Worn.Stage else app.aurora.touch.design.Worn.Page)
}

/** True inside a [Page.Place]: the place then wears a Back arrow beside its name. */
val LocalAsPage = staticCompositionLocalOf { false }

/** The room the phone's floating bar takes at the foot of every list. */
val LocalFoot = staticCompositionLocalOf { 0 }

/** Padding for the foot of a list: [base] dp and the bar's room. */
@Composable
fun foot(base: Int = 24): androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp((base + LocalFoot.current).toFloat())
