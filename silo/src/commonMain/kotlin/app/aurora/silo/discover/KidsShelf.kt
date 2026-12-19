package app.aurora.silo.discover

import app.aurora.silo.Item
import app.aurora.silo.QueryRule
import kotlinx.serialization.json.JsonPrimitive

/**
 * One maker of children's films and series under one name. [studios] are the company names
 * TMDB credits a title to; [networks] are the channels and services a series ran on.
 * Disney is Walt Disney Pictures, Walt Disney Animation Studios, Disney Channel and Disney Junior here.
 */
class KidsBrand(val name: String, val tint: Long, val studios: List<String> = emptyList(), val networks: List<String> = emptyList())

/**
 * A maker as one server holds it: [studios] and [networks] are the server's own spellings,
 * which a query must match to the letter. [films] and [series] say which page shows the tile.
 */
data class KidsTile(
    val name: String, val tint: Long, val studios: List<String>, val networks: List<String>,
    val films: Boolean = true, val series: Boolean = true,
) {
    fun on(type: String) = if (type == "movie") films else series
}

/**
 * What a Kids section question adds to a Silo query. [genres] are the server's spellings of
 * Animation, Family and Kids: a title needs one. [banned] are late-night cartoon channels,
 * left out by name. [studios] and [networks] name one maker; [ratings], where given, name the
 * only certificates wanted; [liveAction] leaves animation out; [animated] keeps animation only.
 */
data class KidsPreset(
    val genres: List<String> = KidsShelf.GENRES, val banned: List<String> = emptyList(),
    val studios: List<String> = emptyList(), val networks: List<String> = emptyList(),
    val ratings: List<String> = emptyList(), val liveAction: Boolean = false, val animated: Boolean = false,
) {
    /** True when the question names one maker: its grid holds every language. */
    val branded: Boolean get() = studios.isNotEmpty() || networks.isNotEmpty()

    fun encode(): String = KidsShelf.PREFIX + listOf(genres, banned, studios, networks, ratings, listOf(if (liveAction) "1" else ""), listOf(if (animated) "1" else ""))
        .joinToString(KidsShelf.GROUP) { it.joinToString(KidsShelf.SPLIT) }

    /** Rules every title must meet: no horror, none of the late-night channels, no animation where asked. */
    fun rules(type: String?): List<QueryRule> = buildList {
        add(QueryRule("genre", "is_not", JsonPrimitive("Horror")))
        if (type != "movie") banned.forEach { add(QueryRule("network", "is_not", JsonPrimitive(it))) }
        if (liveAction) genres.filter { KidsShelf.fold(it) in KidsShelf.DRAWN }.forEach { add(QueryRule("genre", "is_not", JsonPrimitive(it))) }
    }

    /** Groups where one rule must hold: one of the genres, one of the maker's names, one of the certificates. */
    fun anyOf(): List<List<QueryRule>> = listOfNotNull(
        when {
            // Animation only: the server's spellings of it, or the usual name where it files none.
            animated -> genres.filter { KidsShelf.isDrawn(it) }.ifEmpty { listOf("Animation") }
            liveAction -> genres.filter { !KidsShelf.isDrawn(it) }
            else -> genres
        }.map { QueryRule("genre", "is", JsonPrimitive(it)) },
        (studios.map { QueryRule("studio", "is", JsonPrimitive(it)) } + networks.map { QueryRule("network", "is", JsonPrimitive(it)) }).takeIf { it.isNotEmpty() },
        ratings.map { QueryRule("content_rating", "is", JsonPrimitive(it)) }.takeIf { it.isNotEmpty() },
    )

    fun of(tile: KidsTile) = copy(studios = tile.studios, networks = tile.networks)
}

/**
 * The Kids section: every animated, family and children's film and series on the server,
 * and the makers behind them. A title belongs when it is filed as Animation, Family or Kids
 * and [fits]: rated 12 or PG-13 at most, never horror, never from a late-night cartoon channel.
 */
object KidsShelf {
    /** The highest minimum age a certificate may ask for: 12, 12A and PG-13 pass, 15 and TV-14 do not. */
    const val MAX_AGE = 13

    /** Used when the server names no genres. */
    val GENRES = listOf("Animation", "Family", "Kids")

    internal const val PREFIX = "kids:"
    internal const val SPLIT = "\u001e"
    internal const val GROUP = "\u001d"

    internal val DRAWN = setOf("animation", "anime", "cartoon", "cartoons")
    private val wanted = DRAWN + setOf("family", "kids", "children", "kids & family", "children & family", "family & kids", "children's")
    private val tense = setOf("thriller", "crime", "war", "war & politics")
    private const val LATE_NIGHT = "Adult Swim"

    internal fun fold(name: String) = Networks.fold(name)

    /** True for a genre name that means drawn: Animation, Anime, Cartoons. */
    fun isDrawn(genre: String): Boolean = fold(genre) in DRAWN

    /** True for a title filed under a drawn genre. */
    fun isDrawn(item: Item): Boolean = item.genres.any(::isDrawn)

    /** The server's spellings of the genres that make a title a Kids section title. */
    fun genres(server: Collection<String>): List<String> = server.filter { fold(it) in wanted }.distinct().ifEmpty { GENRES }

    /** The server's spellings of the late-night cartoon channels. */
    fun banned(serverNetworks: Collection<String>): List<String> = serverNetworks.filter { Networks.brand(it)?.name == LATE_NIGHT }.distinct()

    /**
     * True when a title's certificate and kind suit the section. A title with no certificate
     * passes unless it is a thriller, a crime story or a war story: most cartoons a server
     * holds without a rating are for children, and the few that are not are of those kinds.
     */
    fun fits(item: Item): Boolean {
        val g = item.genres.map { it.trim().lowercase() }
        if ("horror" in g) return false
        if (item.networks.any { Networks.brand(it)?.name == LATE_NIGHT }) return false
        item.advisoryAge?.let { if (it > MAX_AGE) return false }
        Kids.ageOf(item.contentRating)?.let { return it <= MAX_AGE }
        return item.advisoryAge != null || g.none { it in tense }
    }

    /** True for an animated, family or children's title that [fits]. */
    fun holds(item: Item): Boolean = item.genres.any { fold(it) in wanted } && fits(item)

    private fun b(name: String, tint: Long, studios: List<String> = emptyList(), networks: List<String> = emptyList()) = KidsBrand(name, tint, studios, networks)

    /** The makers, in the order their tiles appear. */
    val brands: List<KidsBrand> = listOf(
        b("Disney", 0xFF113CCF,
            listOf("Walt Disney Pictures", "Walt Disney Productions", "Walt Disney Animation Studios", "Walt Disney Feature Animation", "Disneytoon Studios",
                "DisneyToon Studios", "Walt Disney Television Animation", "Disney Television Animation", "Walt Disney Television", "Disney", "Walt Disney Studios",
                "Walt Disney Studios Motion Pictures", "Disney Channel", "Disney Junior", "Disney Channel Original Movies", "Disneynature", "Disney Branded Television",
                "Disney Original Documentary", "Walt Disney Animation Japan", "Walt Disney Animation Australia"),
            listOf("Disney Channel", "Disney XD", "Disney Junior", "Disney+", "Disney Plus", "Toon Disney", "Playhouse Disney")),
        b("Pixar", 0xFF1E88E5, listOf("Pixar", "Pixar Animation Studios")),
        b("DreamWorks", 0xFF2E7D32,
            listOf("DreamWorks Animation", "DreamWorks Animation SKG", "Pacific Data Images", "DreamWorks Animation Television", "DreamWorks Classics")),
        b("Illumination", 0xFFB8860B, listOf("Illumination", "Illumination Entertainment", "Illumination Mac Guff", "Illumination Studios Paris")),
        b("Nickelodeon", 0xFFC85A00,
            listOf("Nickelodeon Movies", "Nickelodeon Animation Studio", "Nickelodeon Animation Studios", "Nickelodeon Productions", "Nickelodeon Studios", "Nickelodeon"),
            listOf("Nickelodeon", "Nick", "Nick Jr.", "Nick Jr", "Nicktoons", "TeenNick", "Noggin", "Nick at Nite")),
        b("Cartoon Network", 0xFF484848,
            listOf("Cartoon Network Studios", "Cartoon Network", "Hanna-Barbera Productions", "Hanna-Barbera", "Hanna-Barbera Cartoons", "Hanna-Barbera Studios Europe"),
            listOf("Cartoon Network", "Boomerang", "Cartoonito")),
        b("Warner Bros. Animation", 0xFF0A4FA6,
            listOf("Warner Bros. Animation", "Warner Animation Group", "Warner Bros. Pictures Animation", "Warner Bros. Feature Animation",
                "Warner Bros. Family Entertainment", "Warner Bros. Cartoons"),
            listOf("Kids' WB", "Kids WB")),
        b("Studio Ghibli", 0xFF2B6E8A, listOf("Studio Ghibli", "Ghibli", "Studio Ghibli, Inc.")),
        b("Sony Pictures Animation", 0xFF5B2C91, listOf("Sony Pictures Animation")),
        b("Aardman", 0xFFB5651D, listOf("Aardman", "Aardman Animations", "Aardman Features")),
        b("Blue Sky", 0xFF0B5E8E, listOf("Blue Sky Studios", "Blue Sky", "20th Century Fox Animation", "20th Century Animation")),
        b("Paramount Animation", 0xFF1565C0, listOf("Paramount Animation")),
        b("Netflix Animation", 0xFFB20710, listOf("Netflix Animation", "Netflix Animation Studios")),
        b("Laika", 0xFF6A1B9A, listOf("Laika", "LAIKA", "Laika Entertainment")),
        b("Cartoon Saloon", 0xFF1E7A3C, listOf("Cartoon Saloon")),
        b("Skydance Animation", 0xFF3A5B8A, listOf("Skydance Animation")),
        b("LEGO", 0xFFC62828, listOf("The LEGO Group", "LEGO", "Lego System A/S", "LEGO System A/S", "The Lego Group")),
        b("The Muppets", 0xFF2E7D32,
            listOf("The Jim Henson Company", "Jim Henson Productions", "Henson Associates", "The Muppets Studio", "Jim Henson Pictures", "Jim Henson Television")),
        b("Sesame Workshop", 0xFF8A6D00, listOf("Sesame Workshop", "Children's Television Workshop")),
        b("CBeebies", 0xFF8A6D00, listOf("CBeebies"), listOf("CBeebies")),
        b("CBBC", 0xFF4E8F1E, listOf("CBBC"), listOf("CBBC", "CBBC Channel")),
        b("RTÉjr", 0xFF005EB8, networks = listOf("RTÉjr", "RTEjr", "RTÉ Junior")),
        b("Milkshake!", 0xFFB3306B, networks = listOf("Milkshake!", "Milkshake")),
        b("CITV", 0xFF0C6E78, networks = listOf("CITV", "ITVBe Kids", "ITV Kids")),
        b("PBS Kids", 0xFF1E5FA8, listOf("PBS Kids"), listOf("PBS Kids")),
        b("Universal Kids", 0xFF5A2D82, networks = listOf("Universal Kids", "Sprout", "PBS Kids Sprout")),
        b("Hasbro", 0xFF1B4F9C, listOf("Hasbro", "Hasbro Studios", "Hasbro Entertainment", "Allspark Pictures", "Allspark Animation", "Astley Baker Davies")),
        b("Mattel", 0xFFB3122B, listOf("Mattel", "Mattel Films", "Mattel Television", "Mattel Creations", "Mattel Entertainment", "Mattel Playground Productions")),
        b("Spin Master", 0xFF0D6EA8, listOf("Spin Master", "Spin Master Entertainment")),
        b("Moonbug", 0xFF5B8F00, listOf("Moonbug Entertainment", "Moonbug")),
        b("Nelvana", 0xFF7A2E8E, listOf("Nelvana", "Nelvana Limited")),
        b("WildBrain", 0xFF00796B, listOf("WildBrain", "WildBrain Studios", "DHX Media", "Cookie Jar Entertainment", "DiC Entertainment", "DIC Entertainment")),
        b("Brown Bag Films", 0xFF6B4A26, listOf("Brown Bag Films")),
        b("Magic Light Pictures", 0xFF4A3B12, listOf("Magic Light Pictures")),
        b("Walden Media", 0xFF1F6F8B, listOf("Walden Media")),
    )

    private val byStudio: Map<String, KidsBrand> = buildMap { for (brand in brands) for (s in brand.studios) if (fold(s) !in this) put(fold(s), brand) }
    private val byNetwork: Map<String, KidsBrand> = buildMap { for (brand in brands) for (n in brand.networks) if (fold(n) !in this) put(fold(n), brand) }

    /** The maker a company [name] belongs to, or null for one the table does not know. */
    fun studioBrand(name: String): KidsBrand? = byStudio[fold(name)]

    /** The maker a channel [name] belongs to, or null for one the table does not know. */
    fun networkBrand(name: String): KidsBrand? = byNetwork[fold(name)]

    /** The makers this server holds a name for, in the table's order, with the server's spellings. */
    fun tiles(studioNames: Collection<String>, networkNames: Collection<String>): List<KidsTile> {
        val studios = studioNames.map { it.trim() }.filter { it.isNotEmpty() }.distinct().groupBy { studioBrand(it)?.name }
        val networks = networkNames.map { it.trim() }.filter { it.isNotEmpty() }.distinct().groupBy { networkBrand(it)?.name }
        return brands.mapNotNull { brand ->
            val s = studios[brand.name].orEmpty().sorted()
            val n = networks[brand.name].orEmpty().sorted()
            if (s.isEmpty() && n.isEmpty()) null else KidsTile(brand.name, brand.tint, s, n)
        }
    }

    /**
     * Makers the table does not name that are behind at least [min] of [titles] the section
     * holds: a channel or a studio with a shelf of children's titles gets a tile of its own.
     * Warner Bros. Pictures and New Line Cinema are one tile, as on the Studios page. Biggest first.
     */
    fun others(titles: List<Item>, min: Int = 3, limit: Int = 12): List<KidsTile> {
        class Maker(val name: String, val tint: Long) {
            val studios = HashSet<String>(); val networks = HashSet<String>(); val films = HashSet<String>(); val series = HashSet<String>()
        }
        val makers = LinkedHashMap<String, Maker>()
        for (t in titles) {
            if (!holds(t)) continue
            fun note(spelling: String, studio: Boolean) {
                val s = spelling.trim()
                if (s.isEmpty() || (if (studio) studioBrand(s) else networkBrand(s)) != null) return
                val general = if (studio) Studios.brand(s) else Networks.brand(s)
                // Touchstone is Disney on the Studios page; here Disney is the table's own tile.
                if (general != null && brands.any { fold(it.name) == fold(general.name) }) return
                val m = makers.getOrPut(fold(general?.name ?: s)) { Maker(general?.name ?: s, general?.tint ?: Networks.tintOf(s)) }
                (if (studio) m.studios else m.networks) += s
                (if (t.type == "movie") m.films else m.series) += t.id
            }
            t.studios.forEach { note(it, true) }
            if (t.type != "movie") t.networks.forEach { note(it, false) }
        }
        return makers.values.filter { it.films.size + it.series.size >= min }.sortedWith(compareBy({ -(it.films.size + it.series.size) }, { fold(it.name) })).take(limit)
            .map { KidsTile(it.name, it.tint, it.studios.sorted(), it.networks.sorted(), films = it.films.isNotEmpty(), series = it.series.isNotEmpty()) }
    }

    /** The preset inside a filter's [preset] string, or null when it is some other kind. */
    fun parse(preset: String?): KidsPreset? {
        val body = preset?.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX) ?: return null
        val parts = body.split(GROUP).map { p -> p.split(SPLIT).filter { it.isNotEmpty() } }
        fun part(i: Int) = parts.getOrNull(i).orEmpty()
        return KidsPreset(part(0).ifEmpty { GENRES }, part(1), part(2), part(3), part(4), part(5).firstOrNull() == "1", part(6).firstOrNull() == "1")
    }
}
