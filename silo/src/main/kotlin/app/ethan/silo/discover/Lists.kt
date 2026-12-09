package app.ethan.silo.discover

import app.ethan.silo.Item
import java.util.Locale

/** The sections of the Categories page, in the order they appear. */
enum class ListGroup(val films: String, val series: String) {
    Yours("Your library", "Your library"),
    Services("Studios", "Channels and streaming services"),
    Genres("Genres", "Genres"),
    Foreign("Foreign language", "Foreign language"),
    Stories("Stories and themes", "Stories and themes"),
    World("From around the world", "From around the world"),
    Acclaim("Critics and fans", "Critics and fans"),
    Awards("Awards and collections", "Awards and collections"),
    Eras("By decade", "By decade"),
    Size("Long and short", "Long and short"),
    Picture("Picture and sound", "Picture and sound"),
    Family("Kids and family", "Kids and family");

    fun label(kind: String) = if (kind == MOVIES) films else series
}

const val MOVIES = "movies"
const val SERIES = "series"

/** One finished list: its titles, best first. */
data class TitleList(
    val id: String,
    val title: String,
    val group: ListGroup,
    val kind: String,
    val items: List<Item>,
    val blurb: String? = null,
)

/**
 * One kind of list. [test] decides membership. [title] names the list for
 * films or series, or returns null when the list does not apply to that kind.
 */
class ListDef(
    val id: String,
    val group: ListGroup,
    val title: (String) -> String?,
    val blurb: String? = null,
    val min: Int = 3,
    val test: (Item) -> Boolean,
)

// ---------------------------------------------------------------- matching helpers

/** True when [text] holds [term] with no letter a to z directly before or after it. */
internal fun containsWord(text: String, term: String): Boolean {
    if (term.isEmpty()) return false
    var from = 0
    while (true) {
        val i = text.indexOf(term, from)
        if (i < 0) return false
        val before = if (i == 0) ' ' else text[i - 1]
        val end = i + term.length
        val after = if (end >= text.length) ' ' else text[end]
        if (before !in 'a'..'z' && after !in 'a'..'z') return true
        from = i + 1
    }
}

/** True when any keyword holds any of [terms] as whole words: "space" matches "outer space", not "spaceship". */
fun Item.kw(vararg terms: String): Boolean {
    val text = keywordText
    if (text.isEmpty()) return false
    return terms.any { t -> containsWord(text, if (t.any(Char::isUpperCase)) t.lowercase() else t) }
}

/** True when any genre is one of [names]. TV's combined genres count for both halves. */
fun Item.g(vararg names: String): Boolean = genres.any { gn -> names.any { gn.equals(it, ignoreCase = true) } }

fun Item.from(vararg codes: String): Boolean = countries.any { c -> codes.any { c.equals(it, true) } }
fun Item.lang(vararg codes: String): Boolean = codes.any { originalLanguage.equals(it, true) }

/**
 * Made in a language other than English. A title with no language on record, or TMDB's "xx"
 * (no spoken language), counts as English, so silent films and unmatched titles stay in view.
 */
val Item.isForeign: Boolean get() = originalLanguage?.trim()?.lowercase()?.let { it.isNotEmpty() && it != "en" && it != "xx" } == true

val Item.imdb: Double get() = ratingImdb ?: 0.0
val Item.critics: Int get() = ratingRtCritic ?: -1
val Item.audience: Int get() = ratingRtAudience ?: -1

/** When a title was last new: a series' latest episode, else its premiere; a film's release. */
val Item.newDate: String? get() = if (isSeries) lastAirDate ?: firstAirDate else releaseDate

/**
 * One name per service or studio. TMDB lists a broadcaster under several
 * names over the years: HBO, HBO Max and Max are one.
 */
fun brandOf(name: String): String = when (val n = name.trim().lowercase()) {
    "hbo", "hbo max", "max", "hbo films" -> "HBO"
    "netflix", "netflix studios", "netflix animation" -> "Netflix"
    "amazon", "amazon prime video", "prime video", "amazon studios", "amazon mgm studios", "amazon freevee", "freevee" -> "Prime Video"
    "apple tv+", "apple tv", "apple tv plus", "apple studios", "apple original films" -> "Apple TV+"
    "disney+", "disney plus" -> "Disney+"
    "bbc", "bbc one", "bbc two", "bbc three", "bbc four", "bbc iplayer", "bbc scotland", "bbc film", "bbc films", "bbc studios" -> "BBC"
    "channel 4", "e4", "all 4", "film4", "film4 productions" -> "Channel 4"
    "itv", "itv1", "itv2", "itvx", "itv studios" -> "ITV"
    "sky", "sky one", "sky1", "sky atlantic", "sky max", "sky showcase", "sky comedy", "sky witness", "now", "now tv", "sky studios" -> "Sky"
    "paramount+", "paramount plus", "paramount+ with showtime" -> "Paramount+"
    "showtime" -> "Showtime"
    "fx", "fxx", "fx productions" -> "FX"
    "amc", "amc+" -> "AMC"
    "walt disney pictures", "walt disney animation studios" -> "Disney"
    "pixar", "pixar animation studios" -> "Pixar"
    "marvel studios", "marvel entertainment" -> "Marvel Studios"
    "dreamworks animation", "dreamworks pictures" -> "DreamWorks"
    "warner bros. pictures", "warner bros.", "warner bros. television" -> "Warner Bros."
    "universal pictures", "universal" -> "Universal"
    "studio ghibli" -> "Studio Ghibli"
    "a24" -> "A24"
    else -> name.trim().ifEmpty { n }
}

/** The best-known services and studios first; others follow by size. */
private val brandOrder = listOf(
    "Netflix", "HBO", "BBC", "Apple TV+", "Disney+", "Prime Video", "Channel 4", "ITV", "Sky", "Hulu", "Paramount+", "Peacock",
    "FX", "AMC", "Showtime", "A24", "Pixar", "Studio Ghibli", "Disney", "Marvel Studios", "Lucasfilm", "DreamWorks", "Neon", "Blumhouse Productions",
)

fun Item.brands(): List<String> = (networks + studios).map(::brandOf).distinct()

// ---------------------------------------------------------------- titles

private fun films(f: String, s: String?) = { k: String -> if (k == MOVIES) f else s }
private fun both(base: String) = { k: String -> if (k == MOVIES) "$base Films" else "$base Series" }
private fun filmsOnly(t: String) = { k: String -> if (k == MOVIES) t else null }
private fun seriesOnly(t: String) = { k: String -> if (k == SERIES) t else null }
private fun same(t: String) = { _: String -> t }

// ---------------------------------------------------------------- genre classifiers

private val fantasyWords = arrayOf("magic", "dragon", "wizard", "witch", "sword and sorcery", "fairy tale", "mythology", "high fantasy", "sorcery", "elves", "mythical creature")
val Item.isAnime get() = g("Animation") && (from("JP") || lang("ja") || kw("anime"))
val Item.isSciFi get() = g("Science Fiction") || (g("Sci-Fi & Fantasy") && !kw(*fantasyWords))
val Item.isFantasy get() = g("Fantasy") || (g("Sci-Fi & Fantasy") && kw(*fantasyWords))
val Item.isThriller get() = g("Thriller") || kw("thriller", "suspense", "psychological thriller", "political thriller", "conspiracy", "espionage") ||
    (isSeries && g("Crime") && g("Mystery"))
val Item.isRomance get() = g("Romance") || kw("romance", "romantic", "love affair", "romantic comedy")
val Item.isWar get() = g("War") || (g("War & Politics") && kw("war", "soldier", "military", "battle", "world war ii", "world war i", "army", "resistance"))
val Item.isDocumentary get() = g("Documentary")
val Item.isKids get() = g("Kids") || contentRating?.uppercase() in setOf("U", "G", "TV-Y", "TV-Y7", "TV-G") || (g("Animation", "Family") && contentRating?.uppercase() in setOf("PG", "TV-PG"))

private const val NORDIC = "DK,SE,NO,IS,FI"
private val nordic = NORDIC.split(',').toTypedArray()

/**
 * Every list Ethan knows. Each names itself for films and for series, and
 * appears only when the library holds enough titles for it.
 */
val LIST_DEFS: List<ListDef> = buildList {
    fun d(id: String, group: ListGroup, title: (String) -> String?, blurb: String? = null, min: Int = 3, test: (Item) -> Boolean) =
        add(ListDef(id, group, title, blurb, min, test))

    // Your library
    d("unwatched", ListGroup.Yours, same("Not watched yet"), min = 1) { !it.played && it.progress == null }
    d("started", ListGroup.Yours, same("Started, not finished"), min = 1) { it.progress != null && !it.played }
    d("finished", ListGroup.Yours, same("Watched"), min = 1) { it.played }
    d("favourites", ListGroup.Yours, same("Your favourites"), min = 1) { it.userState?.isFavorite == true }
    d("mylist", ListGroup.Yours, same("On My List"), min = 1) { it.userState?.inWatchlist == true }

    // Genres
    d("action", ListGroup.Genres, films("Action Films", "Action Series")) { it.g("Action", "Action & Adventure") }
    d("adventure", ListGroup.Genres, films("Adventure Films", "Adventure Series")) { it.g("Adventure") || (it.g("Action & Adventure") && it.kw("adventure", "quest", "treasure", "expedition", "journey")) }
    d("animation", ListGroup.Genres, films("Animated Films", "Animated Series")) { it.g("Animation") && !it.isAnime }
    d("anime", ListGroup.Foreign, films("Anime Films", "Anime Series")) { it.isAnime }
    d("comedy", ListGroup.Genres, films("Comedies", "Comedy Series")) { it.g("Comedy") }
    d("crime", ListGroup.Genres, films("Crime Films", "Crime Series")) { it.g("Crime") }
    d("documentary", ListGroup.Genres, films("Documentaries", "Docuseries")) { it.isDocumentary }
    d("drama", ListGroup.Genres, films("Dramas", "Drama Series")) { it.g("Drama") }
    d("family", ListGroup.Genres, films("Family Films", "Family Series")) { it.g("Family") }
    d("fantasy", ListGroup.Genres, films("Fantasy Films", "Fantasy Series")) { it.isFantasy }
    d("history", ListGroup.Genres, films("Historical Films", "Historical Series")) { it.g("History") }
    d("horror", ListGroup.Genres, films("Horror Films", "Horror Series")) { it.g("Horror") || it.kw("horror", "slasher") }
    d("music", ListGroup.Genres, films("Music and Musicals", "Music Series")) { it.g("Music") || it.kw("musical", "band", "singer", "musician") }
    d("mystery", ListGroup.Genres, films("Mysteries", "Mystery Series")) { it.g("Mystery") }
    d("romance", ListGroup.Genres, films("Romantic Films", "Romantic Series")) { it.isRomance }
    d("scifi", ListGroup.Genres, films("Sci-Fi Films", "Sci-Fi Series")) { it.isSciFi }
    d("thriller", ListGroup.Genres, films("Thrillers", "Thriller Series")) { it.isThriller }
    d("war", ListGroup.Genres, films("War Films", "War Series")) { it.isWar }
    d("politics", ListGroup.Genres, films("Political Films", "Political Series")) { it.kw("politics", "political", "election", "politician", "president", "prime minister", "government") }
    d("western", ListGroup.Genres, films("Westerns", "Western Series")) { it.g("Western") || it.kw("western", "cowboy") }
    d("reality", ListGroup.Genres, seriesOnly("Reality TV")) { it.g("Reality") }
    d("standup", ListGroup.Genres, films("Stand-Up Comedy", "Stand-Up and Sketch")) { it.kw("stand-up comedy", "stand up comedy", "sketch comedy", "comedy special") }

    // Stories and themes
    d("heist", ListGroup.Stories, both("Heist")) { it.kw("heist", "robbery", "bank robbery", "con artist", "con man", "thief", "burglary") }
    d("truestory", ListGroup.Stories, films("Based on a True Story", "True Stories")) { it.kw("based on true story", "based on a true story", "based on real events", "true story") }
    d("truecrime", ListGroup.Stories, same("True Crime")) { it.isDocumentary && (it.g("Crime") || it.kw("true crime", "murder", "serial killer")) }
    d("book", ListGroup.Stories, films("Based on a Book", "Based on Books")) { it.kw("based on novel or book", "based on novel", "based on book", "based on young adult novel", "based on short story") }
    d("comic", ListGroup.Stories, films("Based on Comics", "Based on Comics")) { it.kw("based on comic", "based on graphic novel", "based on manga") }
    d("spy", ListGroup.Stories, both("Spy")) { it.kw("spy", "espionage", "secret agent", "cia", "mi6", "kgb", "undercover") }
    d("timetravel", ListGroup.Stories, same("Time Travel")) { it.kw("time travel", "time loop", "time machine") }
    d("dystopia", ListGroup.Stories, same("Dystopian Futures")) { it.kw("dystopia", "dystopian", "totalitarian", "authoritarian", "surveillance") }
    d("apocalypse", ListGroup.Stories, same("End of the World")) { it.kw("post-apocalyptic future", "post-apocalyptic", "apocalypse", "end of the world", "pandemic") }
    d("space", ListGroup.Stories, same("Space")) { it.kw("space", "outer space", "astronaut", "spaceship", "space travel", "planet", "space station", "mars") }
    d("ai", ListGroup.Stories, same("Robots and AI")) { it.kw("artificial intelligence", "robot", "android", "cyborg", "a.i.") }
    d("superhero", ListGroup.Stories, both("Superhero")) { it.kw("superhero", "super power", "superpower", "marvel cinematic universe (mcu)", "dc extended universe (dceu)", "vigilante") }
    d("zombie", ListGroup.Stories, same("Zombies")) { it.kw("zombie", "zombies", "undead") }
    d("vampire", ListGroup.Stories, same("Vampires and Werewolves")) { it.kw("vampire", "werewolf") }
    d("supernatural", ListGroup.Stories, same("Supernatural")) { it.kw("supernatural", "ghost", "haunted house", "haunting", "demon", "possession", "paranormal", "occult") }
    d("serialkiller", ListGroup.Stories, same("Serial Killers")) { it.kw("serial killer", "serial murder", "psychopath") }
    d("psychological", ListGroup.Stories, both("Psychological")) { it.kw("psychological thriller", "psychological drama", "psychological", "gaslighting", "obsession", "paranoia") }
    d("legal", ListGroup.Stories, both("Courtroom and Legal")) { it.kw("courtroom", "lawyer", "trial", "legal drama", "attorney", "law firm", "judge") }
    d("medical", ListGroup.Stories, both("Medical")) { it.kw("hospital", "doctor", "medical drama", "nurse", "surgeon", "medicine") }
    d("police", ListGroup.Stories, films("Cop Films", "Police and Detective Series")) { it.kw("police", "detective", "police procedural", "murder investigation", "cop", "investigation", "police detective") }
    d("period", ListGroup.Stories, same("Period Pieces")) { it.kw("period drama", "19th century", "18th century", "victorian england", "victorian era", "regency", "1920s", "edwardian", "costume drama", "historical drama") }
    d("comingofage", ListGroup.Stories, same("Coming of Age")) { it.kw("coming of age", "growing up", "adolescence") }
    d("teen", ListGroup.Stories, both("Teen")) { it.kw("teenager", "high school", "teen", "teen drama", "high school student") }
    d("romcom", ListGroup.Stories, same("Romantic Comedies")) { it.isRomance && it.g("Comedy") }
    d("darkcomedy", ListGroup.Stories, same("Dark Comedies")) { it.kw("dark comedy", "black comedy", "black humor", "gallows humor") }
    d("satire", ListGroup.Stories, same("Satire")) { it.kw("satire", "parody", "political satire", "spoof") }
    d("mockumentary", ListGroup.Stories, same("Mockumentaries")) { it.kw("mockumentary") }
    d("sitcom", ListGroup.Stories, seriesOnly("Sitcoms")) { it.kw("sitcom", "situation comedy") || (it.g("Comedy") && !it.g("Drama") && (it.runtime ?: 99) in 1..35) }
    d("anthology", ListGroup.Stories, seriesOnly("Anthologies")) { it.kw("anthology") }
    d("workplace", ListGroup.Stories, same("Workplace Stories")) { it.kw("workplace", "office", "coworker", "workplace comedy") }
    d("food", ListGroup.Stories, same("Food and Cooking")) { it.kw("food", "cooking", "chef", "restaurant", "cooking competition", "baking", "cuisine") }
    d("nature", ListGroup.Stories, same("Nature and Wildlife")) { it.isDocumentary && it.kw("nature", "wildlife", "animals", "ocean", "planet earth", "environment", "climate change") }
    d("sport", ListGroup.Stories, same("Sport")) { it.kw("sport", "sports", "football", "soccer", "boxing", "basketball", "baseball", "olympics", "tennis", "racing", "cricket", "rugby", "formula 1", "golf") }
    d("survival", ListGroup.Stories, same("Survival")) { it.kw("survival", "stranded", "wilderness", "castaway", "shipwreck") }
    d("revenge", ListGroup.Stories, same("Revenge")) { it.kw("revenge", "vengeance", "retribution") }
    d("gangster", ListGroup.Stories, same("Gangsters and Mafia")) { it.kw("gangster", "mafia", "organized crime", "mob", "cartel", "drug cartel", "drug trafficking", "drug dealer", "crime family", "yakuza") }
    d("martialarts", ListGroup.Stories, same("Martial Arts")) { it.kw("martial arts", "kung fu", "karate", "samurai") }
    d("disaster", ListGroup.Stories, same("Disasters")) { it.kw("disaster", "natural disaster", "tsunami", "earthquake", "volcano", "hurricane", "disaster film") }
    d("monster", ListGroup.Stories, same("Monsters")) { it.kw("monster", "giant monster", "kaiju", "creature", "creature feature", "alien invasion") }
    d("mindbending", ListGroup.Stories, same("Mind-Bending")) { it.kw("twist ending", "nonlinear timeline", "alternate reality", "parallel world", "dream", "memory loss", "mind-bending", "time loop", "simulation", "unreliable narrator") }
    d("feelgood", ListGroup.Stories, same("Feel-Good")) { it.kw("feel-good", "feel good", "heartwarming", "uplifting", "friendship") || (it.g("Comedy") && it.g("Family") && it.imdb >= 7.0) }
    d("christmas", ListGroup.Stories, same("Christmas")) { it.kw("christmas", "holiday", "santa claus") }
    d("smalltown", ListGroup.Stories, same("Small Towns")) { it.kw("small town", "village", "rural") }
    d("roadtrip", ListGroup.Stories, same("Road Trips")) { it.kw("road trip", "road movie", "journey") }
    d("biopic", ListGroup.Stories, films("Biopics", "Biographical Series")) { it.kw("biography", "biopic", "biographical") }
    d("cult", ListGroup.Stories, same("Cult Favourites")) { it.kw("cult film", "cult classic", "cult") || (it.audience >= 80 && it.critics >= 0 && it.audience - it.critics >= 15) }

    // Around the world
    d("british", ListGroup.World, both("British")) { it.from("GB") }
    d("britishcrime", ListGroup.World, films("British Crime Films", "British Crime Dramas")) { it.from("GB") && (it.g("Crime") || it.isThriller) }
    d("britishcomedy", ListGroup.World, films("British Comedies", "British Comedy Series")) { it.from("GB") && it.g("Comedy") }
    d("britishdrama", ListGroup.World, films("British Dramas", "British Drama Series")) { it.from("GB") && it.g("Drama") }
    d("irish", ListGroup.World, both("Irish")) { it.from("IE") }
    d("international", ListGroup.Foreign, films("Every Foreign-Language Film", "Every Foreign-Language Series")) { it.isForeign }
    d("nordicnoir", ListGroup.Foreign, same("Nordic Noir")) { it.from(*nordic) && (it.g("Crime", "Mystery") || it.isThriller) }
    d("nordic", ListGroup.Foreign, both("Scandinavian")) { it.from(*nordic) }
    d("korean", ListGroup.Foreign, films("Korean Films", "K-Dramas")) { it.from("KR") || it.lang("ko") }
    d("japanese", ListGroup.Foreign, both("Japanese")) { (it.from("JP") || it.lang("ja")) && !it.isAnime }
    d("indian", ListGroup.Foreign, films("Indian Films", "Indian Series")) { it.from("IN") || it.lang("hi", "ta", "te", "ml") }
    d("french", ListGroup.Foreign, both("French")) { it.from("FR") || it.lang("fr") }
    d("spanish", ListGroup.Foreign, both("Spanish-Language")) { it.lang("es") }
    d("german", ListGroup.Foreign, both("German")) { it.from("DE", "AT") || it.lang("de") }
    d("italian", ListGroup.Foreign, both("Italian")) { it.from("IT") || it.lang("it") }
    d("latam", ListGroup.Foreign, both("Latin American")) { it.from("MX", "AR", "BR", "CO", "CL", "PE") }
    d("chinese", ListGroup.Foreign, both("Chinese and Hong Kong")) { it.from("CN", "HK", "TW") || it.lang("zh", "cn") }
    d("australian", ListGroup.World, both("Australian and New Zealand")) { it.from("AU", "NZ") }
    d("canadian", ListGroup.World, both("Canadian")) { it.from("CA") }

    // Critics and fans
    d("acclaimed", ListGroup.Acclaim, films("Critically Acclaimed Films", "Critically Acclaimed Series"), "Tomatometer 90% or more.") { it.critics >= 90 }
    d("imdb8", ListGroup.Acclaim, same("IMDb 8 and Above")) { it.imdb >= 8.0 }
    d("audience", ListGroup.Acclaim, same("Audience Favourites"), "Popcornmeter 90% or more.") { it.audience >= 90 }
    d("divisive", ListGroup.Acclaim, same("Critics Loved, Audiences Split"), "Tomatometer 20 points or more above the Popcornmeter.") { it.critics >= 0 && it.audience >= 0 && it.critics - it.audience >= 20 }
    d("underrated", ListGroup.Acclaim, same("Fans Loved, Critics Didn't"), "Popcornmeter 20 points or more above the Tomatometer.") { it.critics >= 0 && it.audience >= 0 && it.audience - it.critics >= 20 }
    d("gems", ListGroup.Acclaim, same("Hidden Gems"), "Rated well, out for a while, easy to miss.") { it.imdb >= 7.3 && (it.year ?: 9999) <= CURRENT_YEAR - 5 && it.critics < 95 }

    // Decades
    for (dec in listOf(2020, 2010, 2000, 1990, 1980, 1970)) d("d$dec", ListGroup.Eras, same("The ${dec}s")) { (it.year ?: 0) / 10 * 10 == dec }
    d("classics", ListGroup.Eras, same("Classics"), "Before 1970.") { (it.year ?: 9999) < 1970 }

    // Long and short
    d("short", ListGroup.Size, filmsOnly("Under 90 Minutes")) { (it.runtime ?: 999) < 90 }
    d("twohours", ListGroup.Size, filmsOnly("Under 2 Hours")) { (it.runtime ?: 999) in 90..119 }
    d("epic", ListGroup.Size, filmsOnly("Epics"), "Two and a half hours or more.") { (it.runtime ?: 0) >= 150 }
    d("miniseries", ListGroup.Size, seriesOnly("Miniseries")) { it.kw("miniseries", "limited series") || (it.seasonCount == 1 && it.showStatus.equals("Ended", true)) }
    d("halfhour", ListGroup.Size, seriesOnly("Half-Hour Episodes")) { (it.runtime ?: 99) in 1..35 }
    d("longrunning", ListGroup.Size, seriesOnly("Five Seasons or More")) { (it.seasonCount ?: 0) >= 5 }
    d("complete", ListGroup.Size, seriesOnly("Complete Series"), "Finished, so no waiting for the next season.") { it.showStatus.equals("Ended", true) || it.showStatus.equals("Canceled", true) }
    d("returning", ListGroup.Size, seriesOnly("Still Running")) { it.showStatus.equals("Returning Series", true) }

    // Picture and sound
    d("uhd", ListGroup.Picture, same("4K")) { it.overlay?.resolution?.let { r -> "4K" in r.uppercase() || "2160" in r } == true }
    d("dv", ListGroup.Picture, same("Dolby Vision")) { it.overlay?.hdr?.contains("Dolby Vision", true) == true }
    d("hdr", ListGroup.Picture, same("HDR")) { !it.overlay?.hdr.isNullOrBlank() }
    d("atmos", ListGroup.Picture, same("Dolby Atmos")) { it.overlay?.audio?.contains("Atmos", true) == true }

    // Kids and family
    d("kids", ListGroup.Family, films("Films for Kids", "Series for Kids")) { it.isKids }
    d("familynight", ListGroup.Family, same("Family Night"), "Rated well and fine for all ages.") { (it.isKids || it.g("Family")) && it.imdb >= 6.8 }
}

val CURRENT_YEAR: Int get() = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)

private fun languageName(code: String) = Locale.forLanguageTag(code).getDisplayLanguage(Locale.UK).ifBlank { code }

/** Ids the curated world lists already cover, so the generated language lists skip them. */
private val curatedLanguages = setOf("en", "ko", "ja", "hi", "ta", "te", "ml", "fr", "es", "de", "it", "zh", "cn")

/**
 * Builds every list for one [kind] from the library. Lists keep library
 * order unless [order] ranks them, such as by a viewer's taste.
 */
object ListEngine {
    fun build(
        library: List<Item>,
        kind: String,
        order: (List<Item>) -> List<Item> = { l -> l.sortedByDescending { quality(it) } },
        /** True keeps foreign-language titles in the Foreign language lists only. */
        foreignApart: Boolean = true,
    ): List<TitleList> {
        val every = library.filter { if (kind == MOVIES) it.type == "movie" else it.isSeries }
        if (every.isEmpty()) return emptyList()
        // Every list but the foreign-language ones and the viewer's own (favourites, My List) draws on English titles.
        val english = if (foreignApart) every.filter { !it.isForeign } else every
        val out = mutableListOf<TitleList>()
        for (def in LIST_DEFS) {
            val title = def.title(kind) ?: continue
            val all = if (keepsForeign(def.id, def.group, foreignApart)) every else english
            val items = all.filter(def.test)
            if (items.size >= def.min && (def.group == ListGroup.Yours || items.size < all.size || all.size < 12)) out += TitleList(def.id, title, def.group, kind, order(items), def.blurb)
        }
        val all = english
        // Services and studios, from the data: any with three titles or more.
        val byBrand = all.flatMap { t -> t.brands().map { it to t } }.groupBy({ it.first }, { it.second }).filterValues { it.size >= 3 }
        byBrand.entries.sortedWith(compareBy({ brandOrder.indexOf(it.key).let { i -> if (i < 0) 999 else i } }, { -it.value.size })).forEach { (brand, items) ->
            out += TitleList("brand-${slug(brand)}", if (kind == MOVIES) "From $brand" else brand, ListGroup.Services, kind, order(items))
        }
        // Languages the curated lists don't cover: Danish, Turkish, Polish and so on.
        every.mapNotNull { it.originalLanguage?.lowercase() }.filter { it !in curatedLanguages && it != "xx" }.groupingBy { it }.eachCount()
            .filterValues { it >= 3 }.keys.sorted().forEach { code ->
                val name = languageName(code)
                out += TitleList("lang-$code", if (kind == MOVIES) "$name-Language Films" else "$name-Language Series", ListGroup.Foreign, kind,
                    order(every.filter { it.originalLanguage.equals(code, true) }))
            }
        return out.sortedBy { it.group.ordinal }
    }

    /** 0 to 1 from IMDb, Tomatometer and Popcornmeter, 0.5 when none are known. */
    fun quality(it: Item): Double = it.quality

    fun slug(s: String) = s.lowercase().filter(Char::isLetterOrDigit)

    /** The lists that hold foreign-language titles: the Foreign language section, and the viewer's own lists. */
    fun keepsForeign(id: String, group: ListGroup? = LIST_DEFS.firstOrNull { it.id == id }?.group, foreignApart: Boolean = true): Boolean =
        !foreignApart || group == ListGroup.Foreign || id.startsWith("lang-") || id in PERSONAL

    private val PERSONAL = setOf("started", "finished", "favourites", "mylist")
}
