package app.aurora.silo.discover

import app.aurora.silo.QueryRule
import kotlinx.serialization.json.JsonPrimitive

/**
 * Film studios: which company names belong together, which shelf each sits on, and the query
 * that finds every film of one studio on the whole server. The same shape as [Networks], for
 * films: Warner Bros. Pictures and New Line Cinema are both Warner Bros. here.
 */
object Studios {
    private fun b(name: String, shelf: NetworkShelf, tint: Long, vararg aliases: String) = NetworkBrand(name, shelf, tint, listOf(name) + aliases)

    private val M = NetworkShelf.Majors
    private val I = NetworkShelf.Indie
    private val A = NetworkShelf.Animation
    private val L = NetworkShelf.Labels
    private val H = NetworkShelf.Islands
    private val W = NetworkShelf.Abroad

    val brands: List<NetworkBrand> = listOf(
        // The major studios
        b("Warner Bros.", M, 0xFF0B3D91, "Warner Bros. Pictures", "Warner Bros", "Warner Bros. Entertainment", "Warner Brothers", "Warner Bros. Discovery",
            "New Line Cinema", "Castle Rock Entertainment", "Warner Independent Pictures", "Warner Bros. Family Entertainment", "Warner Bros. Pictures Animation",
            "Warner Bros. Animation", "Warner Animation Group", "Warner Bros. Feature Animation", "HBO Films", "Turner Pictures"),
        b("Universal", M, 0xFF1B4F8A, "Universal Pictures", "Universal Studios", "Universal Pictures International", "Universal International Pictures"),
        b("Paramount", M, 0xFF0A4FA6, "Paramount Pictures", "Paramount", "Paramount Vantage", "Paramount Classics", "Paramount Players", "Paramount Animation",
            "Nickelodeon Movies", "MTV Films", "MTV Entertainment Studios"),
        b("Disney", M, 0xFF113CCF, "Walt Disney Pictures", "Walt Disney Productions", "Walt Disney Studios Motion Pictures", "Touchstone Pictures",
            "Hollywood Pictures", "Disney", "Buena Vista Pictures", "Walt Disney Studios"),
        b("Sony Pictures", M, 0xFF2A2A6B, "Columbia Pictures", "Columbia Pictures Corporation", "Sony Pictures", "Sony Pictures Entertainment", "TriStar Pictures",
            "Tri-Star Pictures", "Screen Gems", "Sony Pictures Releasing", "Stage 6 Films", "Affirm Films"),
        b("20th Century", M, 0xFF8A6A00, "20th Century Fox", "Twentieth Century Fox", "20th Century Studios", "Twentieth Century Fox Film Corporation",
            "Fox 2000 Pictures", "20th Century Fox Home Entertainment", "20th Century Fox Animation", "20th Century Animation"),
        b("MGM", M, 0xFF8C6D1F, "Metro-Goldwyn-Mayer", "Metro-Goldwyn-Mayer (MGM)", "MGM Studios", "United Artists", "Orion Pictures", "Amazon MGM Studios", "Amazon Studios"),
        b("Lionsgate", M, 0xFFB5521B, "Lionsgate Films", "Lions Gate Films", "Lionsgate Entertainment", "Summit Entertainment", "Lions Gate", "Artisan Entertainment"),
        b("Netflix", M, 0xFFB20710, "Netflix Studios", "Netflix Animation", "Netflix Animation Studios"),
        b("Apple", M, 0xFF3A3A3C, "Apple Studios", "Apple Original Films", "Apple TV+"),
        b("DreamWorks Pictures", M, 0xFF1F5FA8, "DreamWorks", "DreamWorks SKG", "DreamWorks Studios", "Amblin Partners"),

        // Independent and arthouse
        b("A24", I, 0xFF2B2B2E),
        b("Neon", I, 0xFF0E7C86, "NEON", "NEON Rated"),
        b("Focus Features", I, 0xFF24527A, "Focus Features International", "Good Machine", "USA Films", "Gramercy Pictures"),
        b("Searchlight Pictures", I, 0xFFB8860B, "Fox Searchlight Pictures", "Fox Searchlight", "Searchlight"),
        b("Miramax", I, 0xFF7A1F1F, "Miramax Films", "Dimension Films"),
        b("Annapurna Pictures", I, 0xFF7B3FA0, "Annapurna"),
        b("Blumhouse", I, 0xFF8E1B1B, "Blumhouse Productions", "Blumhouse Television", "Blumhouse-Atomic Monster"),
        b("IFC Films", I, 0xFF3F5B8A, "IFC Productions", "IFC Midnight"),
        b("Magnolia Pictures", I, 0xFF8A3F6B, "Magnolia"),
        b("Participant", I, 0xFF2E7D4F, "Participant Media"),
        b("Bleecker Street", I, 0xFF5B4A8A, "Bleecker Street Media"),
        b("STX", I, 0xFF1B6B7A, "STX Entertainment", "STXfilms", "STX Films"),
        b("The Weinstein Company", I, 0xFF5A5A5A, "Weinstein Company"),
        b("Roadside Attractions", I, 0xFF8A5B1B),
        b("MUBI", I, 0xFF1F2A44),
        b("Janus Films", I, 0xFF4A4A4A, "The Criterion Collection", "Criterion"),
        b("Sony Pictures Classics", I, 0xFF2F6B8A),
        b("Plan B", I, 0xFF6B6B1B, "Plan B Entertainment"),
        b("American Zoetrope", I, 0xFF7A4B1B, "Zoetrope Studios"),

        // Animation
        b("Pixar", A, 0xFF1E88E5, "Pixar Animation Studios"),
        b("Walt Disney Animation", A, 0xFF283593, "Walt Disney Animation Studios", "Walt Disney Feature Animation", "Disneytoon Studios", "DisneyToon Studios"),
        b("DreamWorks Animation", A, 0xFF2E7D32, "DreamWorks Animation SKG", "Pacific Data Images"),
        b("Illumination", A, 0xFFB8860B, "Illumination Entertainment"),
        b("Studio Ghibli", A, 0xFF2B6E8A, "Ghibli", "Studio Ghibli, Inc."),
        b("Sony Pictures Animation", A, 0xFF5B2C91, "Sony Pictures Imageworks"),
        b("Aardman", A, 0xFFB5651D, "Aardman Animations", "Aardman Features"),
        b("Laika", A, 0xFF6A1B9A, "LAIKA", "Laika Entertainment"),
        b("Cartoon Saloon", A, 0xFF1E7A3C),
        b("Blue Sky Studios", A, 0xFF0B5E8E, "Blue Sky"),
        b("Toei Animation", A, 0xFFA61E3A, "Toei Animation Company"),
        b("Madhouse", A, 0xFF8A1B4B, "MADHOUSE"),
        b("CoMix Wave Films", A, 0xFF1B4F8A),
        b("Studio Chizu", A, 0xFF1B6B5B),
        b("Skydance Animation", A, 0xFF3A5B8A),

        // Franchise makers and producers
        b("Marvel Studios", L, 0xFFB3122B, "Marvel Entertainment", "Marvel Enterprises", "Marvel Studios Animation"),
        b("Lucasfilm", L, 0xFF4A4A4A, "Lucasfilm Ltd.", "Lucasfilm Animation"),
        b("DC", L, 0xFF0B5FA5, "DC Studios", "DC Films", "DC Entertainment", "DC Comics"),
        b("Amblin", L, 0xFF1B5E8A, "Amblin Entertainment"),
        b("Legendary", L, 0xFF6B5B14, "Legendary Pictures", "Legendary Entertainment", "Legendary East"),
        b("Bad Robot", L, 0xFFA3211B, "Bad Robot Productions"),
        b("Syncopy", L, 0xFF3F3F6B),
        b("Eon Productions", L, 0xFF5A5A5A, "EON Productions", "Danjaq"),
        b("Skydance", L, 0xFF1B3F8A, "Skydance Media", "Skydance Productions"),
        b("Jerry Bruckheimer Films", L, 0xFF8A4B1B),
        b("Village Roadshow", L, 0xFF1E5AA8, "Village Roadshow Pictures"),
        b("Regency", L, 0xFF6B1B1B, "Regency Enterprises", "New Regency Pictures", "New Regency", "New Regency Productions"),
        b("Wingnut Films", L, 0xFF4B6B1B, "WingNut Films"),
        b("Heyday Films", L, 0xFF7A5C12),
        b("Atomic Monster", L, 0xFF7A1B1B),
        b("Happy Madison", L, 0xFF1B7F79, "Happy Madison Productions"),
        b("Monkeypaw", L, 0xFF5E35B1, "Monkeypaw Productions"),

        // British and Irish film
        b("Working Title", H, 0xFF1B3F8A, "Working Title Films"),
        b("Film4", H, 0xFF5B8F00, "Film4 Productions", "FilmFour", "Channel Four Films", "Film Four International"),
        b("BBC Film", H, 0xFF45454D, "BBC Films", "BBC"),
        b("BFI", H, 0xFF8A1B4B, "British Film Institute", "BFI Film Fund", "British Film Institute (BFI)"),
        b("StudioCanal", H, 0xFF12326B, "StudioCanal UK", "Studiocanal", "STUDIOCANAL", "Canal+"),
        b("Hammer", H, 0xFF8E1B1B, "Hammer Film Productions", "Hammer Films"),
        b("Ealing Studios", H, 0xFF3A5B3A),
        b("Pathé", H, 0xFFB8860B, "Pathe", "Pathé Films", "Pathé Pictures International"),
        b("Element Pictures", H, 0xFF1E6F5C),
        b("Screen Ireland", H, 0xFF007A53, "Fís Éireann / Screen Ireland", "Irish Film Board", "Bord Scannán na hÉireann / Irish Film Board", "Fís Éireann/Screen Ireland"),
        b("Wildgaze Films", H, 0xFF4B6B8A),
        b("Marv", H, 0xFF8A2A1B, "Marv Films", "MARV", "Marv Studios"),
        b("Big Talk", H, 0xFF6B2A8A, "Big Talk Productions", "Big Talk Studios"),
        b("Vertigo Films", H, 0xFF1B6B8A),

        // Studios around the world
        b("Toho", W, 0xFFA61B2A, "Toho Company", "Toho Co., Ltd.", "TOHO"),
        b("Gaumont", W, 0xFF8A1B1B),
        b("EuropaCorp", W, 0xFF1B4F8A),
        b("Wild Bunch", W, 0xFF4A4A4A),
        b("CJ Entertainment", W, 0xFF1B3F8A, "CJ ENM", "CJ E&M"),
        b("Showbox", W, 0xFF8A4B1B, "Showbox/Mediaplex"),
        b("Zentropa", W, 0xFF5B1B8A, "Zentropa Entertainments", "Zentropa Productions"),
        b("Constantin Film", W, 0xFF1B6B5B, "Constantin Film Produktion"),
        b("Yash Raj Films", W, 0xFFB5521B),
        b("Shaw Brothers", W, 0xFF8A6A00, "Shaw Brothers Studio"),
        b("Golden Harvest", W, 0xFF8A5B1B, "Golden Harvest Company"),
        b("Toei", W, 0xFF1B4F8A, "Toei Company", "Toei Company, Ltd."),
        b("Kadokawa", W, 0xFF4B1B8A, "KADOKAWA", "Kadokawa Pictures"),
        b("El Deseo", W, 0xFFB3122B),
        b("Mosfilm", W, 0xFF8A1B1B),
        b("Nordisk Film", W, 0xFF1B5E8A, "Nordisk Film Production"),
        b("SF Studios", W, 0xFF1B6B7A, "Svensk Filmindustri", "AB Svensk Filmindustri", "Svensk Filmindustri (SF)"),
    )

    private val byAlias: Map<String, NetworkBrand> = buildMap {
        for (brand in brands) for (a in brand.aliases) if (Networks.fold(a) !in this) put(Networks.fold(a), brand)
    }

    /** The studio that [name] belongs to, or null for a company the table does not know. */
    fun brand(name: String): NetworkBrand? = byAlias[Networks.fold(name)]

    /**
     * The server's studio [names] as tiles, one per brand, with [counts] where Silo said.
     * A company the table does not know gets a tile of its own under "More studios" once it has
     * [minOther] films, so a co-producer credited on one film does not fill the page.
     */
    fun group(names: Collection<String>, counts: Map<String, Int> = emptyMap(), minOther: Int = 3): List<NetworkTile> =
        Networks.group(names, counts, brands, ::brand, NetworkShelf.MoreStudios)
            .filter { it.shelf != NetworkShelf.MoreStudios || (it.count ?: 0) >= minOther }

    private const val PREFIX = "studio:"
    private const val SPLIT = "\u001e"

    /** A filter preset that names a studio by the server's own spellings. */
    fun preset(names: List<String>): String = PREFIX + names.joinToString(SPLIT)

    fun names(preset: String?): List<String>? =
        preset?.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX)?.split(SPLIT)?.filter { it.isNotEmpty() }?.takeIf { it.isNotEmpty() }

    /** One group for a Silo query: a film from any of the preset's companies. Null when [preset] is some other kind. */
    fun anyOf(preset: String?): List<QueryRule>? = names(preset)?.map { QueryRule("studio", "is", JsonPrimitive(it)) }
}
