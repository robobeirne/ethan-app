package app.aurora.silo.discover

import app.aurora.silo.QueryRule
import kotlinx.serialization.json.JsonPrimitive
import java.text.Normalizer

/** The shelves of the Networks page, in the order they appear. */
enum class NetworkShelf(val title: String) {
    Streaming("Streaming services"),
    Home("British and Irish channels"),
    American("American channels"),
    World("Channels around the world"),
    More("More channels"),
    // Film studios have shelves of their own, on the Studios page.
    Majors("The major studios"),
    Indie("Independent and arthouse"),
    Animation("Animation"),
    Labels("Franchise makers and producers"),
    Islands("British and Irish film"),
    Abroad("Studios around the world"),
    MoreStudios("More studios"),
}

/**
 * One channel or service under one name. TMDB files a broadcaster under many names over
 * the years: BBC One, BBC Two and BBC iPlayer are all the BBC here. [tint] is the tile's colour.
 */
class NetworkBrand(val name: String, val shelf: NetworkShelf, val tint: Long, val aliases: List<String>)

/**
 * A brand as one server holds it: [names] are the server's own spellings, which a query
 * must match to the letter. [count] is how many series carry one of them, where Silo said.
 */
data class NetworkTile(val name: String, val shelf: NetworkShelf, val tint: Long, val names: List<String>, val count: Int? = null) {
    /** True for a film studio, false for a channel or service. */
    val studio: Boolean get() = shelf >= NetworkShelf.Majors
    val preset: String get() = if (studio) Studios.preset(names) else Networks.preset(names)
}

/**
 * Channels and streaming services: which names belong together, which shelf each sits on,
 * and the query that finds every series of one brand on the whole server.
 */
object Networks {
    private fun b(name: String, shelf: NetworkShelf, tint: Long, vararg aliases: String) = NetworkBrand(name, shelf, tint, listOf(name) + aliases)

    private val S = NetworkShelf.Streaming
    private val H = NetworkShelf.Home
    private val A = NetworkShelf.American
    private val W = NetworkShelf.World

    val brands: List<NetworkBrand> = listOf(
        // Streaming services
        b("Netflix", S, 0xFFB20710, "Netflix Studios", "Netflix Animation"),
        b("Prime Video", S, 0xFF146EB4, "Amazon", "Amazon Prime Video", "Amazon Studios", "Amazon MGM Studios", "Amazon Freevee", "Freevee", "IMDb TV", "Amazon Video"),
        b("Apple TV", S, 0xFF3A3A3C, "Apple TV+", "Apple TV Plus", "Apple Studios", "Apple Original Films"),
        b("Disney+", S, 0xFF113CCF, "Disney Plus", "Star+", "Disney+ Hotstar", "Hotstar", "JioHotstar"),
        b("Hulu", S, 0xFF1A8F4B, "Hulu Originals"),
        b("Paramount+", S, 0xFF0064FF, "Paramount Plus", "Paramount+ with Showtime", "CBS All Access"),
        b("Peacock", S, 0xFF5A2D82, "Peacock Premium"),
        b("Discovery+", S, 0xFF2175D9, "discovery+", "Discovery Plus"),
        b("MGM+", S, 0xFF8C6D1F, "Epix", "EPIX", "MGM Plus"),
        b("BritBox", S, 0xFF1C3F94),
        b("Acorn TV", S, 0xFF2E7D4F),
        b("Shudder", S, 0xFF8E1B1B),
        b("Crunchyroll", S, 0xFFD9541E),
        b("YouTube", S, 0xFFC4302B, "YouTube Premium", "YouTube Red", "YouTube Originals"),
        b("Viaplay", S, 0xFF7A1FA2),
        b("SkyShowtime", S, 0xFF5B2A86),
        b("Stan", S, 0xFF0E63C4),
        b("Binge", S, 0xFF4A4A4A),
        b("Crave", S, 0xFF0D6EA8),
        b("Tubi", S, 0xFF6B2FB5),
        b("The Roku Channel", S, 0xFF5B2C91, "Roku"),
        b("MUBI", S, 0xFF1F2A44),
        b("Curiosity Stream", S, 0xFFB5651D, "CuriosityStream"),
        b("Quibi", S, 0xFF8A2BE2),
        b("DC Universe", S, 0xFF0B5FA5),
        b("Facebook Watch", S, 0xFF1B4F9C),
        b("Crackle", S, 0xFFB5521B, "Sony Crackle"),
        b("Movistar Plus+", S, 0xFF007A53, "Movistar+", "Movistar Plus"),
        b("RTL+", S, 0xFF7B1FA2, "TVNOW"),
        b("Videoland", S, 0xFFC2185B),
        b("TVING", S, 0xFFB71C1C),
        b("Wavve", S, 0xFF1A3FA0),
        b("iQIYI", S, 0xFF0B7A3B, "iQiyi"),
        b("Tencent Video", S, 0xFF1E5AA8),
        b("Youku", S, 0xFF1976D2),
        b("bilibili", S, 0xFFAD3E63, "Bilibili"),
        b("Globoplay", S, 0xFFB23A1E),

        // British and Irish channels
        b("BBC", H, 0xFF45454D, "BBC One", "BBC Two", "BBC Three", "BBC Four", "BBC iPlayer", "BBC Scotland", "BBC One Scotland", "BBC Two Scotland",
            "BBC Wales", "BBC One Wales", "BBC Two Wales", "BBC Northern Ireland", "BBC One Northern Ireland", "BBC Alba", "BBC HD", "BBC Choice",
            "BBC Knowledge", "BBC News", "BBC Film", "BBC Films", "BBC Studios", "BBC Television", "BBC TV"),
        b("CBBC", H, 0xFF4E8F1E, "CBBC Channel"),
        b("CBeebies", H, 0xFF8A6D00),
        b("ITV", H, 0xFF0C6E78, "ITV1", "ITV2", "ITV3", "ITV4", "ITVX", "ITVBe", "ITV Encore", "CITV", "ITV Studios", "UTV", "ITV Wales", "ITV Granada", "Granada Television"),
        b("STV", H, 0xFF3A2F8F, "STV Player"),
        b("Channel 4", H, 0xFF5B8F00, "E4", "More4", "All 4", "4seven", "Film4", "Film4 Productions", "T4", "4Music"),
        b("Channel 5", H, 0xFFB3306B, "5", "Five", "5STAR", "5USA", "My5", "5Action", "5Select"),
        b("Sky", H, 0xFF0A4FA6, "Sky One", "Sky1", "Sky Two", "Sky Atlantic", "Sky Max", "Sky Showcase", "Sky Comedy", "Sky Witness", "Sky Arts", "Sky Crime",
            "Sky Documentaries", "Sky History", "Sky Kids", "Sky Living", "Sky Cinema", "Sky Nature", "Sky Sci-Fi", "Sky Studios", "Now", "NOW", "Now TV", "NOW TV"),
        b("UKTV", H, 0xFF7A2E8E, "Dave", "U&Dave", "Gold", "U&Gold", "Alibi", "U&Alibi", "W", "U&W", "Drama", "U&Drama", "Yesterday", "U&Yesterday",
            "Watch", "Eden", "UKTV Play", "UK Gold", "UKTV Gold"),
        b("S4C", H, 0xFF1E6F5C),
        b("RTÉ", H, 0xFF005EB8, "RTÉ One", "RTÉ2", "RTÉ Two", "RTÉ Player", "RTÉ Television", "RTÉjr", "Network 2", "RTE", "RTE One", "RTE2", "RTE Two", "RTE Player"),
        b("TG4", H, 0xFF00796B),
        b("Virgin Media", H, 0xFFB3122B, "Virgin Media One", "Virgin Media Two", "Virgin Media Three", "Virgin Media Four", "Virgin Media Television", "Virgin Media Player", "TV3 Ireland"),

        // American channels
        b("HBO", A, 0xFF3A1B6B, "HBO Max", "Max", "HBO Films", "HBO Now", "HBO Go", "HBO Entertainment"),
        b("NBC", A, 0xFF5C3D99),
        b("ABC", A, 0xFF424248, "ABC (US)", "American Broadcasting Company"),
        b("CBS", A, 0xFF12326B),
        b("FOX", A, 0xFF0F2B5B, "Fox", "Fox Broadcasting Company", "FOX (US)"),
        b("The CW", A, 0xFF1E7A3C, "CW"),
        b("PBS", A, 0xFF1E5FA8, "PBS Kids"),
        b("AMC", A, 0xFF4A4A4A, "AMC+"),
        b("FX", A, 0xFF4A3B12, "FXX", "FX on Hulu", "FX Productions", "FX Networks"),
        b("Showtime", A, 0xFFA3161B, "SHOWTIME"),
        b("Starz", A, 0xFF0E4D52, "STARZ", "Starz!", "Starzplay", "STARZPLAY", "Lionsgate+"),
        b("Cinemax", A, 0xFF6B5B14),
        b("USA Network", A, 0xFF1D4E89, "USA"),
        b("Syfy", A, 0xFF4B1F7A, "SYFY", "Sci Fi", "Sci-Fi Channel", "Sci Fi Channel"),
        b("TNT", A, 0xFF8B1E1E, "TNT (US)"),
        b("TBS", A, 0xFF1F6F8B, "TBS (US)"),
        b("Comedy Central", A, 0xFF8A6B00),
        b("Adult Swim", A, 0xFF404040, "[adult swim]"),
        b("Cartoon Network", A, 0xFF484848),
        b("Nickelodeon", A, 0xFFC85A00, "Nick", "Nick Jr.", "Nick at Nite", "Nicktoons", "TeenNick"),
        b("Disney Channel", A, 0xFF1B3FA8, "Disney XD", "Disney Junior", "Toon Disney", "Playhouse Disney"),
        b("MTV", A, 0xFF6A1B9A, "MTV2", "MTV (US)"),
        b("Freeform", A, 0xFF1B7F79, "ABC Family"),
        b("Bravo", A, 0xFF5E2A84, "Bravo (US)"),
        b("Lifetime", A, 0xFFA3243B),
        b("A&E", A, 0xFF3A3A3A, "A+E"),
        b("History", A, 0xFF7A5C12, "History Channel", "The History Channel", "HISTORY"),
        b("Discovery", A, 0xFF0B5E8E, "Discovery Channel", "The Discovery Channel"),
        b("National Geographic", A, 0xFF8A6A00, "Nat Geo", "National Geographic Channel", "Nat Geo Wild", "National Geographic Wild"),
        b("TLC", A, 0xFFA61E3A),
        b("HGTV", A, 0xFF1E7A6B),
        b("Food Network", A, 0xFFA3211B),
        b("BET", A, 0xFF464646, "BET+"),
        b("VH1", A, 0xFF6B2A8A),
        b("E!", A, 0xFF8A1F4B, "E! Entertainment"),
        b("ESPN", A, 0xFFA51C1C, "ESPN+", "ESPN2"),
        b("Hallmark Channel", A, 0xFF5B3A8A, "Hallmark", "Hallmark Movies & Mysteries", "Hallmark+", "Hallmark Mystery"),
        b("Paramount Network", A, 0xFF1B3B8A, "Spike", "Spike TV"),
        b("truTV", A, 0xFF8A2A1B, "Court TV"),
        b("IFC", A, 0xFF4C4C4C),
        b("SundanceTV", A, 0xFF7A1F1F, "Sundance TV", "Sundance Channel", "Sundance Now"),
        b("BBC America", A, 0xFF464646),
        b("The WB", A, 0xFF1E3F7A, "WB"),
        b("UPN", A, 0xFF1F4E79),
        b("Oxygen", A, 0xFF1B6B7A),
        b("OWN", A, 0xFF6B3A7A, "Oprah Winfrey Network"),
        b("Animal Planet", A, 0xFF1E6B3A),
        b("Investigation Discovery", A, 0xFF7A1B1B),
        b("Travel Channel", A, 0xFF1B6B8A),
        b("CNN", A, 0xFF9E1B1B),
        b("Audience", A, 0xFF3A3A5E, "Audience Network"),
        b("WGN America", A, 0xFF1F3F6B),
        b("Spectrum", A, 0xFF0B4F8A, "Spectrum Originals"),

        // Channels around the world
        b("CBC", W, 0xFFA61B1B, "CBC Television", "CBC Gem", "CBC (CA)"),
        b("CTV", W, 0xFF1B3F8A, "CTV Sci-Fi Channel", "CTV Comedy Channel", "CTV Drama Channel"),
        b("Global", W, 0xFF8A1B2E, "Global TV"),
        b("Citytv", W, 0xFF8A1B1B),
        b("Showcase", W, 0xFF1B5E8A, "Showcase (CA)"),
        b("Network 10", W, 0xFF1B4F8A, "Network Ten", "Ten", "10 Peach", "10 Play"),
        b("Nine Network", W, 0xFF1B6B8A, "Nine", "9Now", "9Go!"),
        b("Seven Network", W, 0xFFA61B2A, "Seven", "7plus", "7mate"),
        b("Foxtel", W, 0xFFB5521B, "FOX8", "Fox8", "Fox Showcase"),
        b("TVNZ", W, 0xFF1B4F6B, "TVNZ 1", "TVNZ 2", "TVNZ+", "TVNZ OnDemand", "TV One", "TV2 (NZ)"),
        b("ZDF", W, 0xFFB5651D, "ZDFneo", "ZDFmediathek"),
        b("Das Erste", W, 0xFF123A7A, "ARD", "ARD Mediathek"),
        b("RTL", W, 0xFF8A1B6B, "RTL Television", "RTL Zwei"),
        b("ProSieben", W, 0xFFA61B1B, "ProSieben Maxx"),
        b("Sat.1", W, 0xFF5B2A8A, "SAT.1"),
        b("Canal+", W, 0xFF45454D, "CANAL+", "Canal Plus"),
        b("TF1", W, 0xFF1B3F8A),
        b("France Télévisions", W, 0xFF1B4F8A, "France 2", "France 3", "France 4", "France 5", "france.tv", "France.tv Slash"),
        b("Arte", W, 0xFFB5521B, "ARTE"),
        b("M6", W, 0xFF5B5B5B),
        b("DR", W, 0xFF8A1B1B, "DR1", "DR2", "DR3", "DRTV", "DR K"),
        b("SVT", W, 0xFF1B6B3A, "SVT1", "SVT2", "SVT Play"),
        b("NRK", W, 0xFF1B3F6B, "NRK1", "NRK2", "NRK3", "NRK TV", "NRK Super"),
        b("TV 2", W, 0xFFA61B2E, "TV2", "TV 2 Play", "TV 2 Danmark", "TV 2 Norge"),
        b("Yle", W, 0xFF1B7A7A, "Yle TV1", "Yle TV2", "Yle Areena", "YLE"),
        b("RÚV", W, 0xFF1B4F7A, "RUV"),
        b("TVE", W, 0xFF1B3F8A, "La 1", "La 2", "RTVE Play"),
        b("Antena 3", W, 0xFFB5521B, "Atresplayer", "atresplayer"),
        b("Telecinco", W, 0xFF1B5E8A),
        b("Rai", W, 0xFF1B3F8A, "Rai 1", "Rai 2", "Rai 3", "RaiPlay", "Rai Uno"),
        b("Canale 5", W, 0xFF8A4B1B),
        b("NPO", W, 0xFFB5521B, "NPO 1", "NPO 2", "NPO 3", "NPO Start"),
        b("VRT", W, 0xFF1B6B5B, "Eén", "één", "Canvas", "VRT MAX", "VRT 1"),
        b("VTM", W, 0xFF8A1B4B, "VTM GO"),
        b("tvN", W, 0xFFA61B2A),
        b("JTBC", W, 0xFF4B1B8A),
        b("KBS", W, 0xFF1B4F8A, "KBS1", "KBS2", "KBS 2TV", "KBS 1TV"),
        b("MBC", W, 0xFF464646),
        b("OCN", W, 0xFF8A1B1B),
        b("ENA", W, 0xFF5B1B8A),
        b("NHK", W, 0xFF8A1B1B, "NHK G", "NHK E", "NHK BS Premium", "NHK General TV", "NHK Educational TV"),
        b("Fuji TV", W, 0xFF1B4F8A, "Fuji Television", "FNS"),
        b("TV Tokyo", W, 0xFFA61B4B),
        b("Tokyo MX", W, 0xFF1B6B7A, "TOKYO MX"),
        b("Nippon TV", W, 0xFF8A5B1B, "NTV", "Nippon Television"),
        b("TV Asahi", W, 0xFF1B3F8A),
        b("WOWOW", W, 0xFF1B4F8A, "WOWOW Prime"),
        b("AT-X", W, 0xFF8A1B1B),
        b("Kan 11", W, 0xFF1B5E8A),
        b("HOT", W, 0xFFA61B2A, "HOT3"),
        b("yes", W, 0xFF1B6B8A, "Yes"),
        b("Keshet 12", W, 0xFF8A4B1B, "Channel 12", "Keshet"),
    )

    /** A name with case, accents and spare spaces folded away, so "RTÉ One" and "rte  one" meet. */
    internal fun fold(name: String): String =
        Normalizer.normalize(name.trim().lowercase(), Normalizer.Form.NFD).filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
            .replace(Regex("\\s+"), " ")

    private val byAlias: Map<String, NetworkBrand> = buildMap {
        // The first brand to claim a name keeps it: "TBS" stays the American channel.
        for (brand in brands) for (a in brand.aliases) putIfAbsent(fold(a), brand)
    }

    /** The brand that [name] belongs to, or null for a name the table does not know. */
    fun brand(name: String): NetworkBrand? = byAlias[fold(name)]

    /** A colour for a name the table does not know: always the same for the same name, never too bright for white type. */
    fun tintOf(name: String): Long {
        val h = (fold(name).hashCode().toLong() and 0xFFFFFFFFL) % 360
        val s = 0.55; val v = 0.5
        val c = v * s; val x = c * (1 - kotlin.math.abs((h / 60.0) % 2 - 1)); val m = v - c
        val (r, g, bl) = when (h.toInt() / 60) { 0 -> Triple(c, x, 0.0); 1 -> Triple(x, c, 0.0); 2 -> Triple(0.0, c, x); 3 -> Triple(0.0, x, c); 4 -> Triple(x, 0.0, c); else -> Triple(c, 0.0, x) }
        fun ch(d: Double) = ((d + m) * 255).toLong().coerceIn(0, 255)
        return 0xFF000000L or (ch(r) shl 16) or (ch(g) shl 8) or ch(bl)
    }

    /**
     * The server's network [names] as tiles, one per brand. [counts] gives the series under
     * each name where Silo said. Biggest first on each shelf; a name with no count follows, A to Z.
     */
    fun group(names: Collection<String>, counts: Map<String, Int> = emptyMap()): List<NetworkTile> =
        group(names, counts, brands, ::brand, NetworkShelf.More)

    /** [group] for any table of brands: [find] names a spelling's brand, [more] is the shelf for the rest. */
    internal fun group(names: Collection<String>, counts: Map<String, Int>, table: List<NetworkBrand>, find: (String) -> NetworkBrand?, more: NetworkShelf): List<NetworkTile> {
        val clean = (names + counts.keys).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val known = LinkedHashMap<String, MutableList<String>>()
        val other = LinkedHashMap<String, MutableList<String>>()
        for (n in clean) {
            val brand = find(n)
            if (brand != null) known.getOrPut(brand.name) { mutableListOf() } += n
            else other.getOrPut(fold(n)) { mutableListOf() } += n
        }
        fun count(of: List<String>) = of.mapNotNull { counts[it] }.takeIf { it.isNotEmpty() }?.sum()
        val tiles = known.map { (name, held) -> table.first { it.name == name }.let { NetworkTile(it.name, it.shelf, it.tint, held.sorted(), count(held)) } } +
            other.values.map { held -> NetworkTile(held.first(), more, tintOf(held.first()), held.sorted(), count(held)) }
        return tiles.sortedWith(compareBy<NetworkTile>({ it.shelf.ordinal }, { -(it.count ?: 0) }, { fold(it.name) }))
    }

    /** [tiles] by shelf, empty shelves left out. */
    fun shelves(tiles: List<NetworkTile>): List<Pair<NetworkShelf, List<NetworkTile>>> =
        NetworkShelf.entries.mapNotNull { s -> tiles.filter { it.shelf == s }.takeIf { it.isNotEmpty() }?.let { s to it } }

    private const val PREFIX = "net:"
    private const val SPLIT = "\u001e"

    /** A filter preset that names a brand by the server's own spellings. */
    fun preset(names: List<String>): String = PREFIX + names.joinToString(SPLIT)

    /** The spellings inside a network [preset], or null when [preset] is some other kind. */
    fun names(preset: String?): List<String>? =
        preset?.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX)?.split(SPLIT)?.filter { it.isNotEmpty() }?.takeIf { it.isNotEmpty() }

    /** One group for a Silo query: a series on any of the preset's networks. Null when [preset] is some other kind. */
    fun anyOf(preset: String?): List<QueryRule>? = names(preset)?.map { QueryRule("network", "is", JsonPrimitive(it)) }
}
