package app.aurora.silo

import kotlinx.coroutines.delay
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/**
 * A made-up library for trying the app without a server and for screenshot
 * tests. Every title, person and score here is invented. Artwork URLs use
 * the `demo:` scheme, which the app draws itself: `demo:<kind>/<seed>/<title>`.
 */
class DemoCatalog(private val latencyMs: Long = 150) : Catalog {

    private data class F(
        val title: String, val year: Int, val genres: List<String>, val minutes: Int, val cert: String,
        val imdb: Double, val rt: Int?, val rtAud: Int?, val mc: Int?,
        val overview: String, val tagline: String, val keywords: List<String>,
        val country: String = "GB", val lang: String = "en", val director: Int = 0, val cast: List<Int> = listOf(0, 1, 2, 3),
    )

    private data class S(
        val title: String, val year: Int, val genres: List<String>, val cert: String,
        val imdb: Double, val rt: Int?, val rtAud: Int?, val mc: Int?,
        val overview: String, val keywords: List<String>, val seasons: List<Int>,
        val network: String, val status: String = "Returning Series", val country: String = "GB", val lang: String = "en",
        val cast: List<Int> = listOf(4, 5, 6, 7), val badges: List<String> = emptyList(),
    )

    private val people = listOf(
        "Mara Ellison", "Tomas Vey", "June Okafor", "Rui Andrade", "Isla Brandt", "Noor Haddad", "Callum Reiss", "Sana Mirza",
        "Petra Lund", "Ove Halvorsen", "Mi-rae Seo", "Léa Fontaine", "Dario Cortese", "Aoife Kearney", "Bram de Wit", "Yusuf Tan",
    )
    private val roles = listOf("Wren", "Callum", "Ada", "The Keeper", "Dr. Hale", "Sal", "Inspector Moss", "Nell", "Jonah", "Ilse", "Kit", "Marguerite")

    private val films = listOf(
        F("Ninefold", 2018, listOf("Science Fiction", "Mystery"), 125, "15", 8.1, 94, 89, 84,
            "Nine strangers wake in a hotel where every floor is the same day of a different year.", "Every floor is a different year.",
            listOf("time loop", "mind-bending", "ensemble"), director = 8, cast = listOf(0, 1, 5, 6)),
        F("The Lantern Keeper", 2023, listOf("Thriller", "Mystery"), 107, "12", 7.4, 88, 81, 74,
            "A lighthouse keeper finds a logbook that predicts every storm. Then the entries start naming people.", "The sea keeps records.",
            listOf("slow burn", "isolation", "coastal"), director = 8, cast = listOf(3, 0, 7)),
        F("A Quiet Harbour", 2019, listOf("Drama"), 111, "PG", 7.8, 97, 90, 88,
            "A fishing town votes on whether to sell its harbour. One family holds the deciding share.", "One vote. One family.",
            listOf("small town", "family", "feel-good"), director = 13, cast = listOf(2, 4, 6)),
        F("Glass Orchard", 2024, listOf("Fantasy", "Family"), 103, "12", 7.6, 91, 93, 79,
            "Three siblings inherit an orchard where the trees grow fruit made of glass.", "Handle with care.",
            listOf("siblings", "magical realism", "inheritance"), director = 11, cast = listOf(7, 2, 9)),
        F("Undercurrent", 2025, listOf("Thriller", "Action"), 112, "15", 7.2, 82, 77, 70,
            "A diver hired to recover a sunken car finds a second one underneath it.", "Some things sink for a reason.",
            listOf("underwater", "conspiracy", "tense"), director = 12, cast = listOf(1, 3, 5)),
        F("Northbound", 2021, listOf("Drama", "Comedy"), 118, "15", 7.1, 86, 84, 72,
            "Two estranged sisters drive north to scatter their father's ashes and dig up why they stopped speaking.", "A long way to say sorry.",
            listOf("road trip", "sisters", "grief"), director = 13, cast = listOf(0, 4)),
        F("Salt & Static", 2024, listOf("Mystery", "Science Fiction"), 99, "12", 6.9, 79, 70, 66,
            "A late-night radio host takes a call from a listener who sounds like her, twenty years older.", "Stay on the line.",
            listOf("radio", "time travel", "slow burn"), director = 8, cast = listOf(7, 1)),
        F("Paper Moons", 2022, listOf("Fantasy", "Romance"), 95, "PG", 7.0, 85, 88, 71,
            "An illustrator draws the moon wrong for a children's book, and the tides begin to follow the drawing.", "Draw carefully.",
            listOf("artist", "whimsical", "feel-good"), director = 11, cast = listOf(2, 6)),
        F("The Long Field", 2020, listOf("Drama", "Western"), 122, "15", 7.3, 90, 76, 80,
            "A farmer refuses to sell the last field in a valley of new houses, and the town takes sides.", "Hold the line.",
            listOf("rural", "stubborn hero", "land"), country = "IE", director = 13, cast = listOf(3, 9, 4)),
        F("Ember Road", 2023, listOf("Adventure", "Thriller"), 105, "12", 6.8, 74, 80, 63,
            "A courier on a desert road picks up a passenger who will not say where she is going.", "Don't ask. Drive.",
            listOf("road movie", "desert", "chase"), country = "US", director = 12, cast = listOf(1, 7)),
        F("The Night Ferry", 2022, listOf("Mystery", "Crime"), 101, "12", 7.0, 83, 79, 69,
            "Every passenger on the last crossing of the season has a reason to want the captain gone.", "Nobody leaves until morning.",
            listOf("whodunit", "ensemble", "locked room"), director = 8, cast = listOf(6, 0, 2, 5)),
        F("Small Hours", 2021, listOf("Comedy", "Romance"), 94, "12", 6.6, 81, 85, 64,
            "A night-shift baker and an insomniac poet run the only open shop in a sleeping city.", "Open all night.",
            listOf("night", "city", "feel-good"), director = 14, cast = listOf(4, 1)),
        F("Hanul", 2022, listOf("Drama", "Thriller"), 128, "15", 8.0, 96, 91, 87,
            "A Seoul cab driver learns that his regular passenger is the judge in his brother's trial.", "Every fare has a price.",
            listOf("class", "moral dilemma", "slow burn"), country = "KR", lang = "ko", director = 10, cast = listOf(10, 15)),
        F("La Grève", 2020, listOf("Drama", "History"), 116, "12", 7.5, 93, 82, 81,
            "Paris, 1968. A seamstress organises a strike at the factory her father founded.", "She stopped the machines.",
            listOf("period piece", "workers", "based on true events"), country = "FR", lang = "fr", director = 11, cast = listOf(11, 12)),
        F("Stille Vand", 2024, listOf("Crime", "Thriller"), 109, "15", 7.4, 89, 78, 77,
            "A Danish ferry pilot finds a body in the ice and a policeman who wants it to stay there.", "Still water hides.",
            listOf("nordic noir", "winter", "corruption"), country = "DK", lang = "da", director = 9, cast = listOf(9, 14)),
        F("Meridian", 2016, listOf("Science Fiction", "Adventure"), 131, "12", 7.7, 87, 90, 76,
            "A navigator on the first ship to circle a tidally locked world maps the border between endless day and night. " +
                "When the survey finds a second set of tracks along the twilight line, older than the colony itself, she has to choose between the route home " +
                "and the one question the mission was never meant to ask. The crew splits, the ship keeps turning, and the line keeps moving under them.", "Cross the line.",
            listOf("space", "exploration", "franchise"), director = 12, cast = listOf(5, 1, 3)),
        F("Meridian: Low Sun", 2019, listOf("Science Fiction", "Adventure"), 138, "12", 7.3, 78, 85, 68,
            "The colony on the twilight line splits in two when the sun starts to move.", "The light is leaving.",
            listOf("space", "colony", "franchise"), director = 12, cast = listOf(5, 1, 7)),
        F("Meridian: Equinox", 2023, listOf("Science Fiction", "Action"), 156, "12", 7.9, 91, 94, 79,
            "The last crossing of the line, and the choice between day and night for good.", "Choose a side.",
            listOf("space", "finale", "franchise", "aftercreditsstinger"), director = 12, cast = listOf(5, 1, 3, 7)),
        F("Wolfsbane Hill", 2021, listOf("Horror", "Mystery"), 97, "18", 6.7, 72, 58, 61,
            "A family moves into a farmhouse where the previous owners left every door locked from the outside.", "Lock it behind you.",
            listOf("haunted house", "folk horror", "slow burn"), director = 9, cast = listOf(4, 6, 2)),
        F("The Understudy", 2025, listOf("Comedy", "Drama"), 102, "12", 7.1, 92, 86, 78,
            "An understudy gets one night on stage and spends it trying to make sure the star never comes back.", "Break a leg.",
            listOf("theatre", "ambition", "dark comedy"), country = "US", director = 14, cast = listOf(0, 7, 6)),
    )

    private val familyFilms = listOf(
        F("Pip and the Paper Boat", 2022, listOf("Animation", "Family", "Adventure"), 84, "U", 7.6, 94, 90, 80,
            "A mouse folds a boat from a page of the newspaper and sails the gutter to the sea.", "Small boat. Big river.",
            listOf("mouse", "river", "friendship"), director = 13, cast = listOf(2, 5, 7)),
        F("The Biscuit Bandits", 2023, listOf("Animation", "Comedy", "Family"), 88, "U", 7.2, 89, 86, 72,
            "Three raccoons plan the perfect raid on a village bakery and keep getting adopted instead.", "They came for the shortbread.",
            listOf("raccoons", "bakery", "heist"), director = 14, cast = listOf(0, 3, 6)),
        F("Moonwhale", 2021, listOf("Animation", "Fantasy", "Family"), 96, "PG", 8.0, 97, 93, 86,
            "A girl who cannot sleep follows a whale that swims between the stars and learns why the tide comes in.", "Look up.",
            listOf("whale", "night", "bedtime"), country = "IE", director = 13, cast = listOf(4, 2, 1)),
        F("Captain Marmalade", 2024, listOf("Family", "Adventure", "Comedy"), 101, "PG", 6.9, 82, 84, 66,
            "A ship's cat is promoted to captain by mistake and has one voyage to prove the crew right.", "Paws on deck.",
            listOf("cat", "ship", "sea"), director = 12, cast = listOf(1, 6, 5)),
        F("The Hedgehog Express", 2020, listOf("Animation", "Family"), 79, "U", 7.4, 91, 88, 75,
            "The last train before winter is late, and a hedgehog guard will not let anyone sleep until it leaves.", "All aboard before the frost.",
            listOf("train", "winter", "hedgehog"), director = 15, cast = listOf(7, 0, 3)),
        F("Lighthouse Cats", 2025, listOf("Animation", "Comedy", "Family"), 86, "U", 7.5, 93, 89, 77,
            "Five cats keep a lighthouse running after the keeper goes to town for milk and does not come back by dark.", "Nine lives. One lamp.",
            listOf("cats", "lighthouse", "storm"), director = 13, cast = listOf(2, 4, 6)),
        F("Otter Space", 2023, listOf("Animation", "Science Fiction", "Family"), 92, "PG", 7.3, 88, 87, 73,
            "Two otters build a rocket from a bathtub to bring back the moon, which they believe they borrowed.", "One small splash.",
            listOf("otters", "rocket", "moon"), country = "US", director = 14, cast = listOf(5, 1, 7)),
        F("The Singing Orchard", 2019, listOf("Animation", "Music", "Family"), 90, "U", 7.8, 95, 92, 82,
            "Every tree in the orchard has a song, except the smallest, who has to go and find one.", "Find your tune.",
            listOf("songs", "trees", "musical"), country = "FR", lang = "fr", director = 11, cast = listOf(3, 2, 0)),
        F("Nettle and the Giant", 2022, listOf("Fantasy", "Family", "Adventure"), 104, "PG", 7.1, 86, 85, 70,
            "A giant falls asleep across the only road out of the valley, and the smallest child is sent to wake him.", "Mind the giant.",
            listOf("giant", "valley", "courage"), director = 12, cast = listOf(4, 7, 6)),
        F("Puddle Jumpers", 2024, listOf("Comedy", "Family"), 89, "U", 6.8, 80, 83, 64,
            "The rainiest town in the country enters the national puddle jumping finals with a team of four and one welly.", "Jump in.",
            listOf("rain", "sport", "team"), director = 15, cast = listOf(0, 5, 2)),
        F("The Kite Thief", 2021, listOf("Animation", "Adventure", "Family"), 87, "U", 7.7, 92, 90, 79,
            "A magpie steals the wrong kite, and a brother and sister chase it across every roof in the city.", "Hold the string.",
            listOf("kite", "city", "siblings"), country = "IT", lang = "it", director = 12, cast = listOf(6, 3, 1)),
        F("Bramble Hollow", 2025, listOf("Animation", "Fantasy", "Music"), 94, "U", 7.9, 96, 91, 84,
            "The badgers of Bramble Hollow hold a midsummer concert, and this year the fox has asked to sing.", "Everyone gets a verse.",
            listOf("badgers", "concert", "woodland"), director = 13, cast = listOf(2, 0, 7)),
    )

    private val familyShows = listOf(
        S("Tiny Harbour", 2023, listOf("Animation", "Family"), "U", 8.1, 96, 94, 83,
            "A tugboat, a crane and a very small ferry keep the harbour moving, one job a day.", listOf("boats", "harbour", "preschool"),
            listOf(8, 8), "Halcyon", cast = listOf(2, 7, 5)),
        S("Detective Dumpling", 2024, listOf("Animation", "Comedy", "Family"), "U", 7.9, 93, 92, 79,
            "A dumpling with a magnifying glass solves the kitchen's smallest mysteries before the dinner rush.", listOf("mystery", "kitchen", "comedy"),
            listOf(10), "Northlight", cast = listOf(0, 6, 3)),
        S("The Burrow Club", 2022, listOf("Animation", "Family", "Adventure"), "U", 7.7, 90, 91, 76,
            "Four young rabbits map every tunnel under the big field and find a few nobody dug.", listOf("rabbits", "maps", "adventure"),
            listOf(6, 6), "RTÉ One", status = "Ended", cast = listOf(4, 1, 7)),
        S("Wild About Weather", 2025, listOf("Family", "Documentary"), "U", 7.5, null, 88, null,
            "Two presenters and a very brave dog chase rain, snow, fog and one enormous rainbow.", listOf("weather", "science", "nature"),
            listOf(6), "BBC Two", cast = listOf(5, 2)),
    )

    private val shows = listOf(
        S("Lowtide", 2022, listOf("Drama", "Mystery"), "15", 8.2, 95, 90, 85,
            "A coastal town learns to live with a sea that rises a little more each season.", listOf("coastal", "climate", "slow burn"),
            listOf(6, 6, 6), "Northlight", badges = listOf("season_premiere")),
        S("The Cartographers", 2023, listOf("Mystery", "Science Fiction"), "15", 8.0, 92, 88, 82,
            "A team of mapmakers is hired to chart a valley that is not on any satellite image.", listOf("mind-bending", "exploration"),
            listOf(8, 8), "Northlight", cast = listOf(1, 7, 3, 0)),
        S("Hollow Pines", 2021, listOf("Comedy", "Mystery"), "15", 7.7, 89, 87, 74,
            "The overnight staff of a small-town motel handle guests who check in for the strangest reasons.", listOf("small town", "quirky", "ensemble"),
            listOf(5, 5, 5), "Halcyon", status = "Ended", cast = listOf(4, 6, 2)),
        S("Signal Fires", 2024, listOf("Drama", "Thriller"), "15", 7.9, 93, 85, 80,
            "Rival radio stations in a mountain town fight over one frequency and one secret.", listOf("radio", "rivalry", "slow burn"),
            listOf(10), "Northlight", badges = listOf("series_premiere"), cast = listOf(7, 5, 6)),
        S("The Ninth Precinct", 2020, listOf("Crime", "Drama"), "15", 8.4, 96, 94, 88,
            "Seven detectives, one cold case, and a precinct that was supposed to be closed in 1994.", listOf("police procedural", "cold case"),
            listOf(8, 8, 8, 8), "Halcyon", cast = listOf(6, 2, 9, 1)),
        S("Ice Road", 2023, listOf("Crime", "Thriller"), "15", 8.1, 94, 89, 83,
            "A Norwegian tow-truck driver hauls a car off the ice with its engine still running and no one inside.", listOf("nordic noir", "winter"),
            listOf(6, 6), "Fjordline", country = "NO", lang = "no", cast = listOf(9, 14, 15)),
        S("Kitchen Brigade", 2025, listOf("Comedy", "Drama"), "15", 8.3, 98, 92, 89,
            "A sous-chef inherits a failing restaurant, its debts, and a brigade that answers to nobody.", listOf("workplace", "food", "chaotic"),
            listOf(8), "Halcyon", badges = listOf("series_premiere"), cast = listOf(12, 4, 0)),
        S("Fernhill", 2019, listOf("Family", "Fantasy"), "PG", 7.4, 88, 91, 71,
            "Four cousins spend a summer on their grandmother's farm, where the hedges move at night.", listOf("children", "summer", "magical realism"),
            listOf(6, 6), "Halcyon", status = "Ended", cast = listOf(2, 7, 13)),
    )

    private val epTitles = listOf(
        "Pilot", "The Flood Line", "Ashore", "Weather Report", "Ballast", "Undertow", "Inland", "The Survey",
        "Margins", "Lost Bearings", "North Star", "Last Light", "Dead Reckoning", "High Water",
    )
    private val epBlurbs = listOf(
        "An old promise comes due, and someone new arrives in town with questions nobody wants to answer.",
        "A storm cuts the town off for a night, and three people use the dark to settle old scores.",
        "A letter from twenty years ago reaches the wrong house, and the right person reads it.",
        "The survey team finds a road on the ground that is on no map, and follows it.",
        "A favour asked in season one is called in, at the worst possible moment.",
    )

    private val items = linkedMapOf<String, Item>()
    private val eps = linkedMapOf<String, List<Item>>()
    private val pos = mutableMapOf("m0" to 2410.0, "s0e3x4" to 1300.0, "s1e1x2" to 610.0, "m15" to 5200.0, "s4e2x3" to 900.0)
    private val seen = mutableSetOf("m2", "m12", "s2e1x1", "s2e1x2")
    private val fav = mutableSetOf("m2", "s2")
    private val list = mutableSetOf("m3", "s1", "m13", "m19", "s5", "m8")
    // Two thumbs up for Meridian, a like for The Ninth Precinct, not for me on Wolfsbane Hill.
    private val ratings = mutableMapOf("m15" to 10, "s4" to 7, "m18" to 2)
    private val dismissed = mutableSetOf<String>()
    private val notInterested = mutableSetOf<String>()

    private fun art(kind: String, i: Int, title: String) = "demo:$kind/$i/${title.replace('/', ' ')}"

    private fun outside(imdb: Double, rt: Int?, rtAud: Int?, mc: Int?) = buildList {
        add(ExternalRating("imdb", "IMDb", imdb * 10, "$imdb"))
        rt?.let { add(ExternalRating("rt_critic", "Tomatometer", it.toDouble(), "$it%")) }
        rtAud?.let { add(ExternalRating("rt_audience", "Popcornmeter", it.toDouble(), "$it%")) }
        mc?.let { add(ExternalRating("metacritic", "Metascore", it.toDouble(), "$it")) }
    }

    private fun cast(ids: List<Int>, seed: Int) = ids.mapIndexed { n, p ->
        CastMember(people[p], roles[(p + seed + n) % roles.size], photoUrl = art("face", p, people[p]), personId = "p$p")
    }

    private fun daysAgo(n: Int): String {
        return today().minus(n, kotlinx.datetime.DateTimeUnit.DAY).toString()
    }

    // Three films out in the last few months, and when each series last aired, so "New on" rows fill.
    private val recentFilms = mapOf(19 to 12, 4 to 34, 6 to 61)
    private val lastAired = listOf(9, 23, 41, 15, 66, 160, 4, 900)
    /** TMDB's score sits near IMDb's, a little above or below, so the two sorts differ. */
    private fun demoTmdb(imdb: Double?, i: Int): Double? = imdb?.let { kotlin.math.round(it * 10 + (i % 7) - 3) / 10.0 }
    /** An episode's score: near its series' own, a weak one now and then, and a season's last two the best of it. In one series every fifth has none from IMDb, so TMDB's shows. */
    private fun demoEpisodeScore(series: Double?, k: Int, si: Int, e: Int, of: Int): Double? {
        if (series == null) return null
        val wave = listOf(0, 2, -3, 1, -1, 4, -6, 3, 0, -2)[(e * 3 + si * 5 + k) % 10]
        val end = if (e == of) 8 else if (e == of - 1) 5 else 0
        return ((series * 10).toInt() - 2 + wave + end - si % 2).coerceIn(41, 98) / 10.0
    }
    /** One episode the demo library lacks, so a season shows a gap in its numbers. */
    private fun demoGap(id: String, season: Int, e: Int) = id == "s4" && season == 3 && e == 6
    private fun studioOf(i: Int) = when (i) { 1, 4, 6, 9, 19 -> "Lantern Films"; 3, 7, 11, 17, 18 -> "Greyhound"; else -> "Harbour Pictures" }

    init {
        fun film(id: String, i: Int, f: F, studio: String = studioOf(i)) {
            items[id] = Item(
                id = id, type = "movie", title = f.title, year = recentFilms[i]?.let { daysAgo(it).take(4).toInt() } ?: f.year, overview = f.overview, tagline = f.tagline, genres = f.genres,
                contentRating = f.cert, ratingImdb = f.imdb, ratingTmdb = demoTmdb(f.imdb, i), ratingRtCritic = f.rt, ratingRtAudience = f.rtAud,
                ratings = outside(f.imdb, f.rt, f.rtAud, f.mc), keywords = f.keywords, countries = listOf(f.country), originalLanguage = f.lang,
                runtime = f.minutes, durationSeconds = f.minutes * 60.0,
                posterUrl = art("poster", i, f.title), backdropUrl = art("backdrop", i, f.title), logoUrl = art("logo", i, f.title),
                overlay = OverlaySummary(
                    resolution = if (i % 3 != 1) "4K" else "1080p", hdr = if (i % 3 == 0) "Dolby Vision" else if (i % 3 == 2) "HDR10" else null,
                    audio = if (i % 2 == 0) "Dolby Atmos" else "5.1", audioChannels = if (i % 2 == 0) "7.1" else "5.1",
                ),
                cast = cast(f.cast, i), crew = listOf(CrewMember(people[f.director], "Director", art("face", f.director, people[f.director]), "p${f.director}")),
                studios = listOf(studio),
                releaseDate = recentFilms[i]?.let(::daysAgo) ?: "${f.year}-0${1 + i % 9}-1${i % 9}", addedAt = if (i >= 17) "2026-12-${(5 + i % 18).toString().padStart(2, '0')}" else "2026-${10 + i % 2}-${10 + i % 18}",
                preview = TimeRange(600.0, 630.0),
                badges = if (i == 19 || i == 4) listOf("new") else emptyList(), imdbId = "ttdemo$i".takeIf { i in app.aurora.silo.discover.Laurels.demoFilms },
            )
        }
        fun show(id: String, i: Int, k: Int, sh: S) {
            items[id] = Item(
                id = id, type = "series", title = sh.title, year = sh.year, overview = sh.overview, genres = sh.genres,
                contentRating = sh.cert, ratingImdb = sh.imdb, ratingTmdb = demoTmdb(sh.imdb, k), ratingRtCritic = sh.rt, ratingRtAudience = sh.rtAud,
                ratings = outside(sh.imdb, sh.rt, sh.rtAud, sh.mc), keywords = sh.keywords, countries = listOf(sh.country), originalLanguage = sh.lang,
                seasonCount = sh.seasons.size, episodeCount = sh.seasons.sum(), showStatus = sh.status,
                posterUrl = art("poster", k, sh.title), backdropUrl = art("backdrop", k, sh.title), logoUrl = art("logo", k, sh.title),
                cast = cast(sh.cast, k), crew = listOf(CrewMember(people[8 + i % 6], "Creator", art("face", 8 + i % 6, people[8 + i % 6]), "p${8 + i % 6}")),
                networks = listOf(sh.network), firstAirDate = "${sh.year}-03-0${1 + i % 9}", lastAirDate = daysAgo(lastAired[i % lastAired.size]),
                overlay = OverlaySummary(resolution = "4K", hdr = if (i % 2 == 0) "Dolby Vision" else "HDR10", audio = "5.1"),
                addedAt = "2026-11-2${i % 10}", badges = sh.badges, tmdbId = if (i == 1) "9101" else null,
            )
            sh.seasons.forEachIndexed { si, n ->
                eps["$id-${si + 1}"] = (1..n).filter { e -> !demoGap(id, si + 1, e) }.map { e ->
                    val eid = "${id}e${si + 1}x$e"
                    Item(
                        id = eid, type = "episode", title = epTitles[(e - 1 + si * 3 + i) % epTitles.size], seriesId = id, seriesTitle = sh.title,
                        seasonNumber = si + 1, episodeNumber = e, runtime = 44 + (e % 3) * 4, durationSeconds = (44 + (e % 3) * 4) * 60.0,
                        overview = epBlurbs[(e + si + i) % epBlurbs.size], contentRating = sh.cert, originalLanguage = sh.lang,
                        stillUrl = art("still", k * 7 + e + si * 3, "${sh.title} $eid"), backdropUrl = art("backdrop", k, sh.title), seriesBackdropUrl = art("backdrop", k, sh.title),
                        logoUrl = art("logo", k, sh.title), intro = TimeRange(30.0, 95.0), credits = TimeRange(2560.0, 2640.0),
                        recap = if (e > 1) TimeRange(0.0, 28.0) else null, airDate = "${sh.year + si}-0${1 + (e % 9)}-1$e",
                        ratingImdb = demoEpisodeScore(sh.imdb, k, si, e, n).takeIf { id != "s1" || e % 5 != 0 }, ratingTmdb = demoTmdb(demoEpisodeScore(sh.imdb, k, si, e, n), e + si),
                    ).also { items[eid] = it }
                }
            }
        }
        films.forEachIndexed { i, f -> film("m$i", i, f) }
        shows.forEachIndexed { i, sh -> show("s$i", i, i + films.size, sh) }
        // The family shelf: in the library, on show only in Kids mode.
        familyFilms.forEachIndexed { i, f -> film("kf$i", 40 + i, f, studio = if (i % 3 == 2) "Harbour Pictures" else "Paper Kite Animation") }
        familyShows.forEachIndexed { i, sh -> show("ks$i", i, 60 + i, sh) }
        // Earlier seasons of the shows in progress count as watched.
        listOf("s0" to 3, "s4" to 2).forEach { (sid, upTo) ->
            allEps(sid).filter { (it.seasonNumber ?: 0) < upTo || ((it.seasonNumber ?: 0) == upTo && (it.episodeNumber ?: 0) < 3) }.forEach { seen += it.id }
        }
        seen -= "s0e3x4"
    }

    private fun allEps(sid: String) = eps.filterKeys { it.startsWith("$sid-") }.values.flatten()

    private fun nextUp(sid: String): Item {
        val e = allEps(sid)
        e.firstOrNull { pos.containsKey(it.id) }?.let { return it }
        val last = e.indexOfLast { it.id in seen }
        return e.getOrNull(last + 1) ?: e.first()
    }

    /** Demo age advice, loosely from the age rating. */
    private fun demoAge(it: Item): Int? = when (it.contentRating) {
        "U", "G", "TV-G", "TV-Y" -> 6; "PG", "TV-PG" -> 10; "12", "12A", "PG-13", "TV-14" -> 13; "15", "R", "TV-MA" -> 16; "18", "NC-17" -> 18; else -> null
    }

    private fun live(it: Item): Item {
        val p = pos[it.id]
        val unplayed = if (it.isSeries) allEps(it.id).count { e -> e.id !in seen } else null
        val play = if (it.isSeries) nextUp(it.id) else null
        val played = if (it.isSeries) unplayed == 0 else it.id in seen
        return it.copy(
            positionSeconds = p, releaseDate = app.aurora.silo.lounge.Almanac.demoRelease(it.id, it.year) ?: it.releaseDate,
            userState = UserState(played = played, isFavorite = it.id in fav, inWatchlist = it.id in list, notInterested = it.id in notInterested, unplayedCount = unplayed,
                watchedCount = if (it.isSeries && !played) allEps(it.id).count { e -> e.id in seen }.takeIf { n -> n > 0 } else null),
            userData = UserData(positionSeconds = p, durationSeconds = it.durationSeconds, played = played),
            playContentId = play?.id ?: it.id, playSeasonNumber = play?.seasonNumber,
            advisoryAge = it.advisoryAge ?: demoAge(it), advisorySource = it.advisorySource ?: demoAge(it)?.let { _ -> if (it.id.hashCode() % 2 == 0) "commonsense" else "mdblist" },
            userRating = ratings[it.id], progressUpdatedAt = if (p != null) "2026-12-0${1 + it.id.length % 6}T21:00:00Z" else null,
            versions = if (it.isSeries) emptyList() else listOf(
                Version(
                    "f-${it.id}", it.overlay?.resolution, hdr = it.overlay?.hdr != null, durationSeconds = it.durationSeconds, trickplayAvailable = true,
                    intro = it.intro, credits = it.credits, recap = it.recap, chapters = chaptersFor(it),
                    markerSegments = listOfNotNull(it.recap?.let { r -> MarkerSegment("recap", r.start, r.end) }, it.intro?.let { r -> MarkerSegment("intro", r.start, r.end) },
                        it.credits?.let { r -> MarkerSegment("credits", r.start, r.end) }),
                    audioTracks = listOf(AudioTrack("eac3", it.originalLanguage ?: "eng", null, 6, "5.1", true), AudioTrack("aac", "eng", "English (Audio Description)", 2, "stereo")),
                    editionKey = if (it.id in twoCuts) "extended" else null, editionRaw = if (it.id in twoCuts) "Extended Edition" else null,
                    bitrate = 42_000_000, fileSize = 38_000_000_000,
                )
            ) + if (it.id in twoCuts) listOf(Version("f-${it.id}-th", "1080p", durationSeconds = (it.durationSeconds ?: 0.0) - 1260, editionKey = "theatrical", editionRaw = "Theatrical Cut",
                bitrate = 9_000_000, fileSize = 6_400_000_000, audioTracks = listOf(AudioTrack("ac3", "eng", null, 6, "5.1", true)))) else emptyList(),
        )
    }

    /** Films with a second cut on the server, for the version picker. */
    private val twoCuts = setOf("m7")
    /** Kids mode opens the family shelf: titles a child would pick, kept off the grown-up demo so its rows stay as they were. */
    @kotlin.concurrent.Volatile var family = false
    private fun shelved(it: Item) = !family && it.id.startsWith("k")
    private val movies get() = items.values.filter { it.type == "movie" && !shelved(it) }
    private val series get() = items.values.filter { it.isSeries && !shelved(it) }
    private val titles get() = movies + series
    private fun visible(l: List<Item>) = l.filter { it.id !in notInterested }

    private suspend fun <T> wait(v: () -> T): T { if (latencyMs > 0) delay(latencyMs); return v() }

    override suspend fun profiles() = wait {
        listOf(Profile("p1", "Alex", isPrimary = true), Profile("p2", "Sam", hasPin = true), Profile("p3", "Jamie"), Profile("p4", "Kids", isChild = true))
    }

    override suspend fun verifyPin(profileId: String, pin: String) = wait { PinResult(pin == "1234", "demo") }

    override suspend fun home() = wait {
        val cw = pos.keys.filter { it !in dismissed }.mapNotNull { items[it] }.map(::live)
        val nu = series.map { nextUp(it.id) }.filter { it.id !in pos && it.id !in seen && it.id !in dismissed && (it.episodeNumber ?: 1) > 1 }.map(::live)
        val top = listOf("s4", "m17", "s0", "m0", "s6", "m12", "m3", "s1", "m1", "m19").map { items[it]!! }
        listOf(
            HomeSection("cw", "Continue Watching for Alex", "continue_watching", items = cw),
            HomeSection("tp", "Top Picks for You", "recommended_for_you", featured = true, items = visible(listOf("m17", "s1", "m3", "m13", "s5", "m19", "m1").map { items[it]!! }).map(::live)),
            HomeSection("t10", "Top 10 on Your Server Today", "trending_on_server", items = visible(top).map(::live)),
            HomeSection("nu", "Next Up", "next_up", items = nu),
            HomeSection("ra", "New on Your Server", "recently_added", items = visible(titles.sortedByDescending { it.addedAt }.take(12)).map(::live)),
            HomeSection("cp", "Award Collections", "collection_posters", collections = listOf(
                Collection("c-oscar", "Oscar Winners", posterUrl = art("poster", 3, "Oscar Winners"), itemCount = 7, source = "library", libraryId = "L1"),
                Collection("c-emmy", "Emmy Winners", posterUrl = art("poster", 22, "Emmy Winners"), itemCount = 4, source = "library", libraryId = "L2"),
                Collection("u-weekend", "Weekend picks", posterUrl = art("poster", 13, "Weekend picks"), itemCount = 6, source = "user"),
            ), totalCount = 3),
            HomeSection("ca", "Critically Acclaimed", "critically_acclaimed", items = visible(titles.filter { (it.ratingRtCritic ?: 0) >= 93 }).map(::live)),
            HomeSection("bw", "Because You Watched A Quiet Harbour", "because_you_watched", items = visible(listOf("m5", "m8", "s0", "m11", "m13", "s6").map { items[it]!! }).map(::live)),
            HomeSection("nn", "Nordic Noir", "genre", items = visible(titles.filter { "nordic noir" in it.keywords || "winter" in it.keywords }).map(::live)),
            HomeSection("sb", "Slow-Burn Mysteries", "genre", items = visible(titles.filter { "slow burn" in it.keywords }).map(::live)),
            HomeSection("wl", "My List", "watchlist", items = list.mapNotNull { items[it] }.map(::live)),
            HomeSection("sw", "Under 100 Minutes", "short_watches", items = visible(movies.filter { (it.runtime ?: 999) < 100 }).map(::live)),
            HomeSection("fl", "International Films", "genre", items = visible(titles.filter { it.originalLanguage != "en" }).map(::live)),
        ).let { all -> rowOrder?.let { o -> all.sortedBy { o.indexOf(it.id).let { i -> if (i < 0) 999 else i } } } ?: all }
            .filter { (it.items.isNotEmpty() || it.collections.isNotEmpty()) && it.id !in hiddenRows }
    }

    // ---------- extras: chapters, requests, home rows, subtitles ----------

    private var rowOrder: List<String>? = null
    private val hiddenRows = mutableSetOf<String>()
    private val requests = mutableListOf(
        MediaRequest("r1", 9001, "movie", "Salt Flats", 2025, status = "downloading", download = RequestDownload("downloading", 43), posterPath = art("poster", 41, "Salt Flats")),
        MediaRequest("r2", 9002, "series", "The Quiet Year", 2024, status = "pending", posterPath = art("poster", 42, "The Quiet Year")),
    )
    private var subtitleStyle = SubtitleStyle()

    private val chapterNames = listOf("Opening", "Arrival", "First Night", "The Letter", "Crossing", "Turning Point", "The Storm", "Aftermath", "Last Light")

    private fun chaptersFor(it: Item): List<Chapter> {
        val d = it.durationSeconds ?: return emptyList()
        val n = 6 + it.id.length % 3
        return (0 until n).map { i ->
            Chapter(i, chapterNames[(i + it.id.length) % chapterNames.size].let { t -> if (i == 0) "Opening" else t }, d * i / n, d * (i + 1) / n, art("still", 60 + i * 7 + it.id.hashCode().mod(20), it.title))
        }
    }

    private val requestable = listOf(
        RequestMedia(9001, "movie", "Salt Flats", 2025, "A land-speed team races one last summer before the lake floods.", art("poster", 41, "Salt Flats"), art("backdrop", 41, "Salt Flats"), 7.4),
        RequestMedia(9002, "series", "The Quiet Year", 2024, "A village agrees to a year without phones. Then a stranger brings one.", art("poster", 42, "The Quiet Year"), art("backdrop", 42, "The Quiet Year"), 8.1),
        RequestMedia(9003, "movie", "Northern Line", 2023, "Two night-shift drivers share one train and never meet.", art("poster", 43, "Northern Line"), art("backdrop", 43, "Northern Line"), 7.0),
        RequestMedia(9004, "movie", "Nightfall Protocol", 2022, "A satellite engineer finds the outage was planned.", art("poster", 44, "Nightfall Protocol"), art("backdrop", 44, "Nightfall Protocol"), 6.8),
        RequestMedia(9005, "series", "Harbour Lights", 2021, "A port town, a missing trawler and four families with secrets.", art("poster", 45, "Harbour Lights"), art("backdrop", 45, "Harbour Lights"), 7.9),
        RequestMedia(9006, "movie", "Paper Tigers", 2020, "Three retired martial artists take on one more student.", art("poster", 46, "Paper Tigers"), art("backdrop", 46, "Paper Tigers"), 7.2),
    )

    override suspend fun requestStatus() = wait { FeatureState(allowed = true, state = "available", requestsEnabled = true) }

    override suspend fun searchRequests(text: String) = wait {
        val q = text.lowercase().trim()
        val onServer = textSearch(q).take(3).map { RequestMedia(10_000L + it.id.hashCode().mod(5000), if (it.isSeries) "series" else "movie", it.title, it.year, it.overview, it.posterUrl, it.backdropUrl, availability = "available", libraryContentId = it.id) }
        val off = requestable.filter { r -> q.isEmpty() || r.title.lowercase().split(' ').any { w -> w.startsWith(q) } || r.title.lowercase().startsWith(q) }
            .map { r -> r.copy(request = requests.firstOrNull { it.tmdbId == r.tmdbId && it.outcome == "active" }) }
        off + onServer
    }

    /** The seasons each asked-for series got, for tests. */
    val requestedSeasons = mutableMapOf<Long, List<Int>?>()
    override suspend fun createRequest(media: RequestMedia, seasons: List<Int>?) = wait {
        val r = MediaRequest("r${requests.size + 1}", media.tmdbId, media.mediaType, media.title, media.year, posterPath = media.posterPath)
        requestedSeasons[media.tmdbId] = seasons
        requests.add(0, r); r
    }
    override suspend fun requestDiscover() = wait {
        fun withState(r: RequestMedia) = r.copy(request = requests.firstOrNull { it.tmdbId == r.tmdbId && it.outcome == "active" })
        listOf(
            DiscoverRow("trending_movies", "Trending Movies", requestable.filter { it.mediaType == "movie" }.map(::withState)),
            DiscoverRow("popular_series", "Popular Series", requestable.filter { it.mediaType == "series" }.map(::withState)),
        )
    }
    private val following = mutableSetOf<Long>()
    override suspend fun requestDetail(mediaType: String, tmdbId: Long) = wait {
        val active = requests.firstOrNull { it.tmdbId == tmdbId && it.outcome == "active" }
        val asked = requestedSeasons[tmdbId]
        // The Quiet Year has two seasons out and a third announced; Harbour Lights has four, the first already here.
        val seasons = when (tmdbId) {
            9002L -> listOf(RequestSeason(1, episodeCount = 8), RequestSeason(2, episodeCount = 8), RequestSeason(3, episodeCount = 6))
            9005L -> (1..4).map { RequestSeason(it, episodeCount = 10, availability = if (it == 1) "available" else "missing") }
            // The series on the server as s1: every season it has, plus a newer one it lacks.
            9101L -> (items["s1"]?.seasonCount ?: 1).let { have -> (1..have + 1).map { RequestSeason(it, episodeCount = 8, availability = if (it <= have) "available" else "missing") } }
            else -> emptyList()
        }.map { s -> s.copy(requested = active != null && (asked == null || s.number in asked)) }
        RequestDetail(seasons, RequestState(requestable = active == null, requestId = active?.id, following = tmdbId in following || active != null,
            requestedByViewer = active != null))
    }
    override suspend fun followRequest(mediaType: String, tmdbId: Long, on: Boolean) = wait {
        if (on) following += tmdbId else following -= tmdbId
        RequestState(following = on)
    }

    override suspend fun myRequests() = wait { requests.toList() }
    override suspend fun cancelRequest(id: String) = wait { requests.indices.forEach { i -> if (requests[i].id == id) requests[i] = requests[i].copy(outcome = "cancelled") }; Unit }

    override suspend fun homeRowSettings() = wait {
        val ids = listOf("cw" to "Continue Watching", "tp" to "Top Picks for You", "t10" to "Top 10 on Your Server Today", "nu" to "Next Up",
            "ra" to "New on Your Server", "ca" to "Critically Acclaimed", "bw" to "Because You Watched", "nn" to "Nordic Noir",
            "sb" to "Slow-Burn Mysteries", "wl" to "My List", "sw" to "Under 100 Minutes", "fl" to "International Films")
        val all = ids.map { (id, t) -> SectionSetting(id, title = t) } + customRows
        val order = rowOrder ?: all.map { it.id }
        all.sortedBy { order.indexOf(it.id).let { i -> if (i < 0) Int.MAX_VALUE else i } }.mapIndexed { i, r -> r.copy(hidden = r.id in hiddenRows, position = i) }
    }

    override suspend fun saveHomeRows(rows: List<SectionSetting>) = wait {
        rowOrder = rows.map { it.id }; hiddenRows.clear(); hiddenRows += rows.filter { it.hidden }.map { it.id }; Unit
    }

    override suspend fun resetHomeRows() = wait { rowOrder = null; hiddenRows.clear(); customRows.clear(); Unit }

    private val customRows = mutableListOf<SectionSetting>()
    private val savedTitles = mutableListOf(requestable.first { it.tmdbId == 9002L }.let { WatchlistTitle(it.mediaType, it.tmdbId, it.title, it.year, it.posterPath, it.voteAverage) })
    private val recipes = listOf(
        RowRecipe("hidden_gems", "discovery", "hidden_gems", "Hidden Gems", "Well rated, rarely watched."),
        RowRecipe("short_and_sweet", "mood", "short", "Short and Sweet", "Films under 95 minutes."),
        RowRecipe("genre_spotlight", "personalized", "genre", "Genre Spotlight", "More from a genre you watch."),
        RowRecipe("format_showcase", "discovery", "4k", "Best in 4K", "Top rated titles in 4K."),
        RowRecipe("anniversaries", "editorial", "anniversaries", "Anniversaries", "Released on this week in years past."),
        RowRecipe("seasonal_picks", "editorial", "seasonal", "Seasonal Picks", "Titles for the time of year."),
    )
    override suspend fun speedTestOn() = true
    override suspend fun measureSpeed(size: Int, maxMs: Long) = wait { speedResult(60_000_000, 5_000) }
    override suspend fun reportSpeed(result: SpeedResult, transport: String, manual: Boolean) {}
    override suspend fun rowRecipes() = wait { recipes }
    override suspend fun addHomeRow(recipe: RowRecipe, position: Int) = wait {
        val id = "u${customRows.size + 1}-${recipe.key}"
        customRows += SectionSetting(id, recipe.type, recipe.name, isCustom = true)
        rowOrder = rowOrder?.let { it + id }
        id
    }
    override suspend fun removeHomeRow(id: String) = wait { customRows.removeAll { it.id == id }; rowOrder = rowOrder?.minus(id); Unit }
    override suspend fun watchlistTitlesOn() = true
    override suspend fun watchlistTitles() = wait { savedTitles.toList() }
    override suspend fun setWatchlistTitle(mediaType: String, tmdbId: Long, on: Boolean) = wait {
        savedTitles.removeAll { it.tmdbId == tmdbId && it.mediaType == mediaType }
        if (on) requestable.firstOrNull { it.tmdbId == tmdbId }?.let { savedTitles.add(0, WatchlistTitle(it.mediaType, it.tmdbId, it.title, it.year, it.posterPath, it.voteAverage)) }
        Unit
    }

    override suspend fun subtitleProvidersOn() = true

    override suspend fun searchSubtitles(fileId: String, languages: List<String>) = wait {
        val title = items[fileId.removePrefix("f-")]?.title ?: "Title"
        val rel = title.replace(' ', '.') + "." + ((items[fileId.removePrefix("f-")]?.year) ?: 2020)
        SubtitleSearch(languages.flatMap { l ->
            listOf(
                SubtitleResult("$l-1", "opensubtitles", l, "$rel.1080p.WEB-DL", "srt", 9.4, 18240),
                SubtitleResult("$l-2", "opensubtitles", l, "$rel.2160p.BluRay.REMUX", "srt", 8.7, 9120),
                SubtitleResult("$l-3", "podnapisi", l, "$rel.720p.HDTV", "srt", 6.1, 2311, hearingImpaired = true),
            )
        })
    }

    override suspend fun downloadSubtitle(fileId: String, result: SubtitleResult) = wait { Unit }
    override suspend fun subtitleStyle() = wait { subtitleStyle }
    override suspend fun saveSubtitleStyle(style: SubtitleStyle) = wait { subtitleStyle = style }

    override suspend fun libraries() = wait {
        val hidden = SettingKeys.libraryIds(demoSettings[SettingKeys.HIDDEN_LIBRARIES])
        listOf(Library("L1", "Films", "movies", 0), Library("L2", "Series", "series", 1)).filter { it.id !in hidden }
    }

    override suspend fun browse(query: BrowseQuery): ItemPage = if (query.source == "section") sectionPage(query) else wait {
        var l = when (query.libraryId) { "L1" -> movies; "L2" -> series; else -> titles }
        if (query.source == "watchlist") l = list.mapNotNull { items[it] }
        query.genre?.let { g -> l = l.filter { g in it.genres } }
        query.text?.takeIf { it.isNotBlank() }?.lowercase()?.let { q -> l = textSearch(q) }
        ItemPage(sortItems(l, query.sort?.trimStart('-') ?: "", query.sort?.startsWith("-") == true).map(::live), PageInfo(false), l.size)
    }

    /** A Home row in full. The demo's rows are short, so this is the row itself. */
    private suspend fun sectionPage(query: BrowseQuery): ItemPage =
        home().firstOrNull { it.id == query.sectionId }?.items.orEmpty().let { ItemPage(it, PageInfo(false), it.size) }

    private fun textSearch(q: String): List<Item> = titles.filter { t ->
        t.title.lowercase().contains(q) || t.genres.any { it.lowercase().contains(q) } || t.keywords.any { it.contains(q) } ||
            t.cast.any { it.name.lowercase().contains(q) } || t.crew.any { it.name.lowercase().contains(q) }
    }.sortedBy { if (it.title.lowercase().startsWith(q)) 0 else if (it.title.lowercase().contains(q)) 1 else 2 }

    private fun sortItems(l: List<Item>, field: String, desc: Boolean): List<Item> {
        val s = when (field) {
            "title" -> l.sortedBy { it.title.removePrefix("The ").lowercase() }
            "year" -> l.sortedBy { it.year }
            "release_date" -> l.sortedBy { it.releaseDate ?: it.firstAirDate ?: "${it.year}" }
            "rating_imdb", "rating" -> l.sortedBy { it.ratingImdb }
            "rating_tmdb" -> l.sortedBy { it.ratingTmdb }
            "rating_rt_critic" -> l.sortedBy { it.ratingRtCritic }
            "rating_rt_audience" -> l.sortedBy { it.ratingRtAudience }
            "runtime" -> l.sortedBy { it.runtime ?: ((it.episodeCount ?: 0) * 45) }
            "added_at" -> l.sortedBy { it.addedAt }
            "last_air_date" -> l.sortedBy { it.lastAirDate ?: it.releaseDate ?: it.firstAirDate }
            "latest_episode_added" -> l.sortedBy { it.lastAirDate ?: it.addedAt }
            "random" -> l.shuffled(kotlin.random.Random(7))
            else -> return l
        }
        return if (desc && field != "random") s.reversed() else s
    }

    override suspend fun search(text: String) = wait { visible(textSearch(text.lowercase())).map(::live) }

    override suspend fun item(id: String) = wait { live(items[id] ?: throw SiloException(404, "Not found")) }
    override suspend fun seasons(seriesId: String) = wait {
        eps.keys.filter { it.startsWith("$seriesId-") }.map { k -> val n = k.substringAfter('-').toInt(); Season(n, "Season $n", eps[k]!!.size, contentId = "season:$k") }
    }
    override suspend fun episodes(seriesId: String, season: Int) = wait { eps["$seriesId-$season"].orEmpty().map(::live) }
    override suspend fun watch(id: String) = item(id)
    override suspend fun moreLikeThis(id: String) = wait {
        val me = items[id]
        titles.filter { it.id != id }
            .sortedByDescending { o -> if (me == null) 0 else o.genres.count { it in me.genres } * 2 + o.keywords.count { it in me.keywords } }
            .take(12).map(::live)
    }
    override suspend fun setFavorite(id: String, on: Boolean) = wait { if (on) fav += id else fav -= id; Unit }
    override suspend fun setWatchlist(id: String, on: Boolean) = wait { if (on) list += id else list -= id; Unit }
    override suspend fun setWatched(id: String, on: Boolean) = wait {
        val ids = when {
            id.startsWith("season:") -> eps[id.removePrefix("season:")].orEmpty().map { it.id }
            items[id]?.isSeries == true -> allEps(id).map { it.id }
            else -> listOf(id)
        }
        ids.forEach { if (on) seen += it else seen -= it; pos -= it }
    }
    override suspend fun setRating(id: String, rating: Int?) = wait { if (rating == null) ratings -= id else ratings[id] = rating; Unit }
    override suspend fun trickplay(id: String, fileId: String): Trickplay? = null
    override fun imageUrl(path: String?) = path

    override suspend fun facets(type: String?) = wait { facetsOf(when (type) { "movie" -> movies; "series" -> series; else -> titles }) }

    /**
     * The names the Kids section asks by. The family shelf counts here in any mode: the section
     * is where the grown-up demo shows it.
     */
    suspend fun kidsFacets(type: String?) = wait { facetsOf(whole(type)) }

    /** Every film or series, the family shelf included. */
    private fun whole(type: String?) = items.values.filter { when (type) { "movie" -> it.type == "movie"; "series" -> it.isSeries; else -> it.type == "movie" || it.isSeries } }

    private fun facetsOf(l: List<Item>) = run {
        Facets(
            genres = l.flatMap { it.genres }.distinct().sorted(),
            countries = l.flatMap { it.countries }.distinct().sorted(),
            originalLanguages = l.mapNotNull { it.originalLanguage }.distinct().sorted(),
            contentRatings = l.mapNotNull { it.contentRating }.distinct(),
            studios = l.flatMap { it.studios }.distinct().sorted(),
            networks = l.flatMap { it.networks }.distinct().sorted(),
        )
    }

    override suspend fun facetValues(facet: String, type: String?, limit: Int): List<FacetValue> = wait {
        val l = when (type) { "movie" -> movies; "series" -> series; else -> titles }
        val values: (Item) -> List<String> = when (facet) {
            "network" -> { it -> it.networks }; "studio" -> { it -> it.studios }; "genre" -> { it -> it.genres }; "country" -> { it -> it.countries }
            else -> { _ -> emptyList() }
        }
        l.flatMap { values(it).distinct() }.groupingBy { it }.eachCount().map { FacetValue(it.key, it.value) }
            .sortedWith(compareBy({ -it.count }, { it.value })).take(limit)
    }

    /**
     * A server with a thin ratings source, for trying the score filters: two titles in three lose
     * their IMDb score and every title loses its Rotten Tomatoes scores. TMDB stays.
     */
    var demoSparseScores = false
    private fun sparse(l: List<Item>) = l.mapIndexed { i, it -> it.copy(ratingImdb = it.ratingImdb.takeIf { _ -> i % 3 == 0 }, ratingRtCritic = null, ratingRtAudience = null) }

    override suspend fun query(q: CatalogQuery) = wait {
        // A Kids section question reaches the family shelf in any mode.
        var l = if (q.kidsShelf) whole(q.type) else when (q.type) { "movie" -> movies; "series" -> series; else -> titles }
        if (demoSparseScores) l = sparse(l)
        q.personId?.let { p -> l = titles.filter { t -> t.cast.any { it.personId == p } || t.crew.any { it.personId == p } } }
        q.namePrefix?.let { p -> l = l.filter { it.title.removePrefix("The ").startsWith(p, true) } }
        for (r in q.rules) {
            val v = r.value
            fun str() = (v as? JsonPrimitive)?.content
            l = when (r.field) {
                "genre", "country", "original_language", "content_rating" -> l.filter { demoMatch(it, r) }
                "year" -> {
                    val a = (v as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.intOrNull }.orEmpty()
                    if (a.size == 2) l.filter { (it.year ?: 0) in a[0]..a[1] } else l
                }
                "rating_imdb", "rating_tmdb", "rating_rt_critic", "rating_rt_audience" -> l.filter { scoreMatch(it, r) }
                "watched" -> { val want = (v as? JsonPrimitive)?.booleanOrNull ?: false; l.filter { live(it).played == want } }
                "in_progress" -> { val want = (v as? JsonPrimitive)?.booleanOrNull ?: false; l.filter { (it.id in pos) == want } }
                "in_watchlist" -> { val want = (v as? JsonPrimitive)?.booleanOrNull ?: false; l.filter { (it.id in list) == want } }
                // Any date: a title watched at all, a series through an episode it has seen.
                "last_watched" -> l.filter { t -> live(t).let { it.played || it.id in pos || (it.userState?.watchedCount ?: 0) > 0 } }
                else -> l
            }
        }
        // "Any of these" groups: one rule in each must hold.
        for (group in q.anyOf) l = l.filter { item -> group.any { demoMatch(item, it) } }
        val sorted = sortItems(visible(l), q.sort, q.desc)
        q.kept(ItemPage(sorted.drop(q.seek ?: 0).take(q.limit).map(::live), PageInfo(false), sorted.size))
    }

    /** One score rule against one title. A title without the score does not match. */
    private fun scoreMatch(item: Item, r: QueryRule): Boolean {
        val s: Double = (when (r.field) { "rating_imdb" -> item.ratingImdb; "rating_tmdb" -> item.ratingTmdb; "rating_rt_critic" -> item.ratingRtCritic?.toDouble(); else -> item.ratingRtAudience?.toDouble() }) ?: return false
        val one = (r.value as? JsonPrimitive)?.doubleOrNull
        val two = (r.value as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.doubleOrNull }.orEmpty()
        return when (r.op) {
            "gte" -> s >= (one ?: 0.0); "gt" -> s > (one ?: 0.0)
            "lt" -> s < (one ?: Double.MAX_VALUE); "lte" -> s <= (one ?: Double.MAX_VALUE)
            "between" -> two.size == 2 && s >= two[0] && s <= two[1]
            else -> true
        }
    }

    /** One rule against one title, for the fields the demo's lists and groups use. Unknown fields match. */
    private fun demoMatch(item: Item, r: QueryRule): Boolean {
        if (r.field.startsWith("rating_")) return scoreMatch(item, r)
        val want = (r.value as? JsonPrimitive)?.content ?: return true
        val hit = when (r.field) {
            "title" -> when (r.op) {
                "contains", "not_contains" -> item.title.contains(want, true)
                "begins_with" -> item.title.startsWith(want, true)
                "ends_with" -> item.title.endsWith(want, true)
                else -> item.title.equals(want, true)
            }
            "original_language" -> (item.originalLanguage ?: "").equals(want, true)
            "genre" -> item.genres.any { it.equals(want, true) }
            "country" -> item.countries.any { it.equals(want, true) }
            "network" -> item.networks.any { it.equals(want, true) }
            "studio" -> item.studios.any { it.equals(want, true) }
            "content_rating" -> item.contentRating.equals(want, true)
            "director" -> item.crew.any { it.job.equals("Director", true) && it.name.equals(want, true) }
            "actor" -> item.cast.any { it.name.equals(want, true) }
            else -> return true
        }
        return if (r.op == "is_not" || r.op == "not_contains") !hit else hit
    }

    override suspend fun letters(q: CatalogQuery): List<Letter> {
        val sorted = query(q.copy(sort = "title", seek = null, limit = Int.MAX_VALUE)).items
        return sorted.mapIndexed { i, it -> initial(it.title) to i }
            .groupBy({ it.first }, { it.second })
            .map { (k, v) -> Letter(k, v.size, v.min()) }
            .sortedBy { it.position }
    }

    private fun initial(title: String): String =
        title.removePrefix("The ").firstOrNull()?.uppercaseChar()?.takeIf { it in 'A'..'Z' }?.toString() ?: "#"

    private val demoCollections = mapOf(
        "c-oscar" to ("Oscar Winners" to listOf("m15", "m1", "m3", "m17", "m13", "m10", "m8")),
        "c-top" to ("IMDb Top 250" to emptyList()),
        "c-emmy" to ("Emmy Winners" to listOf("s2", "s6", "s4", "s1")),
    )

    /** The demo library's own roads, built from its films: a trilogy with a prequel it lacks, and two looser sets. */
    override fun sagas(): List<app.aurora.silo.discover.Saga> = with(app.aurora.silo.discover.Sagas) {
        listOf(
            saga("meridian", "Meridian", 0xFF4FC3F7) {
                terms("Meridian")
                chapter("The Twilight Line")
                film("Meridian", 2016); film("Meridian: Low Sun", 2019)
                chapter("The Long Night")
                film("Meridian: First Light", 2021); film("Meridian: Equinox", 2023)
                story("Meridian: First Light", "Meridian", "Meridian: Low Sun", "Meridian: Equinox")
                finale("Meridian: Solstice", "2026-12-18")
            },
            saga("lund", "The Lund Mysteries", 0xFFB39DDB) {
                film("Ninefold", 2018); film("The Night Ferry", 2022); film("The Lantern Keeper", 2023); film("Salt & Static", 2024)
            },
            saga("tideline", "Tideline", 0xFF4DB6AC) {
                chapter("The Harbour")
                film("A Quiet Harbour", 2019); show("Lowtide", 2022)
                chapter("Deep Water")
                film("Undercurrent", 2025); film("The Drowned Bell", 2026)
            },
        )
    }

    /** The demo's own film-makers. Aoife Kearney's table leaves Northbound out, so the server's credit adds it. */
    override fun directors(): List<app.aurora.silo.discover.Saga> = with(app.aurora.silo.discover.Directors) {
        listOf(
            director("lund", "Petra Lund", 0xFFB39DDB) {
                film("First Signal", 2015); film("Ninefold", 2018); film("The Night Ferry", 2022); film("The Lantern Keeper", 2023); film("Salt & Static", items["m6"]?.year ?: 2024)
            },
            director("cortese", "Dario Cortese", 0xFF4FC3F7) {
                era("The Meridian years")
                film("Meridian", 2016); film("Meridian: Low Sun", 2019); film("Meridian: First Light", 2021)
                era("Chases")
                film("Ember Road", 2023); film("Meridian: Equinox", 2023); film("Undercurrent", 2025)
                next("Meridian: Solstice", "2026-12-18")
            },
            director("kearney", "Aoife Kearney", 0xFF81C784) { film("A Quiet Harbour", 2019); film("The Long Field", 2020) },
            director("fontaine", "Léa Fontaine", 0xFFF48FB1) { film("La Grève", 2020); film("Paper Moons", 2022); film("Glass Orchard", 2024) },
        )
    }

    /** The demo's own actors. Mara Ellison's table leaves Northbound out, so the server's cast list adds it. */
    override fun actors(): List<app.aurora.silo.discover.Saga> = with(app.aurora.silo.discover.Actors) {
        listOf(
            actor("ellison", "Mara Ellison", 0xFFEF6C00) { film("First Signal", 2015); film("Ninefold", 2018); film("The Night Ferry", 2022); film("The Lantern Keeper", 2023) },
            actor("vey", "Tomas Vey", 0xFF42A5F5) {
                film("Meridian", 2016); film("Ninefold", 2018); film("Small Hours", 2021); film("Ember Road", 2023); film("Salt & Static", items["m6"]?.year ?: 2024)
                film("Undercurrent", 2025)
            },
            actor("okafor", "June Okafor", 0xFF26A69A) { film("A Quiet Harbour", 2019); film("Paper Moons", 2022); film("The Night Ferry", 2022); film("Glass Orchard", 2024) },
        )
    }

    /** The demo's own prizes: the real roads' ids, the demo library's titles, and one winner it lacks in each. */
    override fun awards(): List<app.aurora.silo.discover.Saga> = with(app.aurora.silo.discover.Sagas) {
        listOf(
            saga(app.aurora.silo.discover.Awards.BEST_PICTURE, "Best Picture Winners", 0xFFD4AF37) {
                chapter("The 2010s")
                film("Meridian", 2016); film("The Glass Sea", 2017); film("Ninefold", 2018); film("A Quiet Harbour", 2019)
                chapter("The 2020s")
                film("La Grève", 2020); film("Northbound", 2021); film("Hanul", 2022); film("The Lantern Keeper", 2023); film("The Understudy", 2025)
            }.copy(award = true),
            saga(app.aurora.silo.discover.Awards.EMMY_DRAMA, "Emmy Winners: Best Drama", 0xFFC9A227) {
                chapter("Won in the 2020s")
                show("The Ninth Precinct", 2020); show("Lowtide", 2022); show("The Quiet Coast", 2023); show("Signal Fires", 2024)
            }.copy(award = true),
            saga(app.aurora.silo.discover.Awards.EMMY_COMEDY, "Emmy Winners: Best Comedy", 0xFFE0B84C) {
                chapter("Won in the 2020s")
                show("Hollow Pines", 2021); show("Second Helpings", 2023); show("Kitchen Brigade", 2025)
            }.copy(award = true),
        )
    }

    /** The demo's own best of each year: what the library holds of that year, best reviewed first, and one title it lacks. */
    override fun bestOfYears(): List<app.aurora.silo.discover.Saga> = with(app.aurora.silo.discover.Sagas) {
        val yb = app.aurora.silo.discover.YearBest
        (yb.LAST downTo yb.FIRST).flatMap { y ->
            fun list(id: String, name: String, own: List<Item>, shows: Boolean, lacks: String) = own.takeIf { it.size >= 2 }?.let {
                saga(id, name, yb.accent(y)) {
                    chapter(yb.TOP_TEN)
                    it.take(1).forEach { i -> if (shows) show(i.title, y) else film(i.title, y) }
                    if (shows) show(lacks, y) else film(lacks, y)
                    it.drop(1).forEach { i -> if (shows) show(i.title, y) else film(i.title, y) }
                }.copy(best = true)
            }
            listOfNotNull(
                list(yb.filmsId(y), "Best Films of $y", movies.filter { it.year == y }.sortedByDescending { it.ratingRtCritic ?: 0 }.take(9), false, "The Film Not Here ($y)"),
                list(yb.seriesId(y), "Best Series of $y", series.filter { it.year == y }.sortedByDescending { it.ratingImdb ?: 0.0 }.take(9), true, "The Series Not Here ($y)"),
            )
        }
    }

    override suspend fun myRatings() = wait { ratings.toMap() }

    override suspend fun history(limit: Int) = wait {
        // In progress first (most recent), then finished titles and episodes.
        (pos.keys.toList() + seen.toList()).mapNotNull { id -> items[id] ?: eps.values.flatten().firstOrNull { it.id == id } }.take(limit).map(::live)
    }

    override suspend fun serverCollections() = wait {
        fun card(id: String) = demoCollections.getValue(id).let { (t, l) -> CollectionCard(id, t, itemCount = l.size) }
        ServerCollections(listOf(
            ServerCollectionLibrary("L1", "Films", listOf(card("c-oscar"), card("c-top"))),
            ServerCollectionLibrary("L2", "Series", listOf(card("c-emmy"))),
        ))
    }

    override suspend fun collectionItems(id: String, limit: Int) = wait {
        val (_, ids) = demoCollections[id] ?: return@wait emptyList()
        val l = if (id == "c-top") movies.sortedByDescending { it.ratingImdb } else ids.mapNotNull { items[it] }
        visible(l).take(limit).map(::live)
    }

    // Personal collections: one list already synced from MDBList, one made by hand, two more on the account.
    private val mdbAccount = listOf(
        MdbListAccountList("Weekend picks", "https://mdblist.com/lists/demo/weekend-picks", listOf("movie"), 6, private = true),
        MdbListAccountList("Slow Sunday series", "https://mdblist.com/lists/demo/slow-sunday", listOf("show"), 4),
        MdbListAccountList("Award season", "https://mdblist.com/lists/demo/award-season", listOf("movie", "show"), 8, owned = false),
    )
    private val personal = linkedMapOf(
        "u-weekend" to (PersonalCollection("u-weekend", "Weekend picks", type = "mdblist", sourceUrl = mdbAccount[0].url, itemCount = 6) to listOf("m1", "m3", "m7", "m10", "m13", "m15")),
        "u-rainy" to (PersonalCollection("u-rainy", "Rainy days", itemCount = 4) to listOf("m2", "m5", "m8", "m11")),
    )

    override suspend fun personalCollections() = wait { personal.values.map { (c, ids) -> c.copy(itemCount = ids.count { it in items }) } }

    override suspend fun collectionCapabilities() = wait { CollectionCapabilities(imports = true, importSources = listOf("mdblist"), mdbListAccountLists = true) }

    override suspend fun myMdbListLists() = wait { mdbAccount }

    override suspend fun importMdbList(list: MdbListAccountList) = wait {
        val id = "u-" + list.url.substringAfterLast('/')
        val pool = if ("show" in list.mediaTypes && "movie" !in list.mediaTypes) series else titles
        val ids = pool.sortedByDescending { it.ratingImdb }.take(list.items).map { it.id }
        val c = PersonalCollection(id, list.name, type = "mdblist", sourceUrl = list.url, itemCount = ids.size)
        personal[id] = c to ids
        c
    }

    override suspend fun personalCollectionItems(id: String, cursor: String?, limit: Int) = wait {
        val ids = personal[id]?.second.orEmpty()
        val l = visible(ids.mapNotNull { items[it] }).map(::live)
        ItemPage(l.take(limit), PageInfo(false), l.size)
    }

    override suspend fun serverCollectionItems(id: String, cursor: String?, limit: Int) = ItemPage(collectionItems(id, limit))

    // ---------- Watch Tonight, shuffle, server rows, progress, settings ----------

    override suspend fun watchTonight(limit: Int) = wait {
        val cw = pos.keys.filter { it !in dismissed }.mapNotNull { items[it] }.map { live(it).copy(watchTonightSource = "continue_watching") }
        val recs = visible(listOf("m17", "s1", "m13").map { items[it]!! }).map { live(it).copy(watchTonightSource = "recommendation") }
        WatchTonight((cw.take(2) + recs).take(limit))
    }

    override suspend fun watchTonightCards(mode: String, exclude: List<String>, limit: Int) = wait {
        val pool = if (mode == "continue") pos.keys.filter { it !in dismissed }.mapNotNull { items[it] }.map { live(it).copy(watchTonightSource = "continue_watching") }
        else visible(titles.filter { it.id !in seen && it.id !in pos }.sortedByDescending { it.ratingImdb ?: 0.0 }).map { live(it).copy(watchTonightSource = "recommendation") }
        val left = pool.filter { it.id !in exclude }
        WatchTonightCards(left.take(limit), hasMore = left.size > limit)
    }

    private val shuffles = mutableMapOf<String, Pair<ShuffleScope, MutableList<String>>>()
    private val shuffleRng = kotlin.random.Random(7)

    override suspend fun shuffleKinds() = setOf("library", "series", "season", "library_collection", "user_collection")

    private fun shufflePool(kind: String, id: String): Pair<String, List<String>> = when (kind) {
        "series" -> (items[id]?.title ?: "Series") to allEps(id).map { it.id }
        "season" -> { val sid = id.substringBefore("-S"); val n = id.substringAfter("-S").toIntOrNull() ?: 1
            "Season $n" to eps["$sid-$n"].orEmpty().map { it.id } }
        "library" -> if (id == "L2") "Series" to eps.values.flatten().map { it.id } else "Films" to movies.map { it.id }
        "library_collection" -> (demoCollections[id]?.first ?: "Collection") to demoCollections[id]?.second.orEmpty()
        else -> (personal[id]?.first?.name ?: "Collection") to personal[id]?.second.orEmpty()
    }

    private fun shuffleOf(id: String): Shuffle {
        val (scope, order) = shuffles[id] ?: throw SiloException(404, "Not found")
        fun card(x: String) = live(items[x] ?: throw SiloException(409, "Nothing can play"))
        return Shuffle(id, scope, card(order[0]), card(order.getOrElse(1) { order[0] }))
    }

    override suspend fun startShuffle(kind: String, id: String) = wait {
        val (title, pool) = shufflePool(kind, id)
        if (pool.isEmpty()) throw SiloException(409, "Nothing here can play.")
        val sid = "sh${shuffles.size + 1}"
        shuffles[sid] = ShuffleScope(kind, id, title) to pool.shuffled(shuffleRng).toMutableList()
        shuffleOf(sid)
    }

    override suspend fun shuffle(id: String) = wait { shuffleOf(id) }

    override suspend fun advanceShuffle(id: String, from: String) = wait {
        val order = shuffles[id]?.second ?: throw SiloException(404, "Not found")
        if (order.firstOrNull() == from && order.size > 1) { order.removeAt(0); order.add(from) }
        shuffleOf(id)
    }

    override suspend fun skipShuffle(id: String, next: String) = wait {
        val order = shuffles[id]?.second ?: throw SiloException(404, "Not found")
        if (order.getOrNull(1) == next && order.size > 2) { order.removeAt(1); order.add(next) }
        shuffleOf(id)
    }

    override suspend fun endShuffle(id: String) { shuffles.remove(id) }

    override suspend fun forYouRows(limit: Int) = wait {
        listOf(
            RecommendationRow("cluster", "Because You Enjoy Slow-Burn Mysteries", "cluster", "0", visible(titles.filter { "slow burn" in it.keywords || "Mystery" in it.genres }).filter { it.id !in seen }.map(::live).take(limit)),
            RecommendationRow("top_rated", "Top Rated for You", "top-rated", null, visible(titles.sortedByDescending { it.ratingImdb ?: 0.0 }).filter { it.id !in seen }.map(::live).take(limit)),
        ).filter { it.items.isNotEmpty() }
    }

    override suspend fun recommendationSection(kind: String, key: String?, limit: Int) = forYouRows(limit).firstOrNull { it.kind == kind && it.key == key }

    private val removedHistory = mutableSetOf<String>()

    override suspend fun watchHistory(cursor: String?, limit: Int) = wait {
        // Newest first: what's in progress, then finished plays, one card per film or series.
        val plays = (pos.keys.toList() + seen.toList().reversed()).mapNotNull { id -> items[id] }.filter { it.id !in removedHistory }
        val cards = plays.groupBy { it.seriesId ?: it.id }.entries.mapIndexed { i, (key, l) ->
            val e = l.first()
            val card = items[key] ?: e
            live(card).copy(watch = HistoryWatch(e.id, "2026-12-0${8 - (i / 3).coerceAtMost(6)}T${(21 - i % 3)}:15:00Z", e.durationSeconds ?: 0.0, e.id !in pos))
        }
        ItemPage(cards.take(limit))
    }

    override suspend fun removeFromHistory(contentId: String, scope: String) = wait {
        val ids = if (items[contentId]?.isSeries == true || scope == "show") allEps(items[contentId]?.seriesId ?: contentId).map { it.id } + contentId else listOf(contentId)
        removedHistory += ids; seen -= ids.toSet(); ids.forEach { pos -= it }
    }

    private val readNotes = mutableSetOf<String>()
    private fun notes() = listOf(
        NotificationItem("n1", "episode.available", "2026-12-08T18:02:00Z", seriesId = "s1", seriesTitle = items["s1"]?.title, episodeId = "s1e1x3",
            episodeTitle = items["s1e1x3"]?.title, seasonNumber = 1, episodeNumber = 3, posterUrl = items["s1"]?.posterUrl),
        NotificationItem("n2", "request.fulfilled", "2026-12-07T09:40:00Z", seriesId = "m19", seriesTitle = items["m19"]?.title, posterUrl = items["m19"]?.posterUrl),
        NotificationItem("n3", "episode.available", "2026-12-05T20:00:00Z", seriesId = "s4", seriesTitle = items["s4"]?.title, episodeId = "s4e2x4",
            episodeTitle = items["s4e2x4"]?.title, seasonNumber = 2, episodeNumber = 4, posterUrl = items["s4"]?.posterUrl, readAt = "2026-12-05T21:00:00Z"),
    ).map { n -> if (n.id in readNotes) n.copy(readAt = n.readAt ?: "2026-12-08T22:00:00Z") else n }

    override suspend fun notificationsOn() = true
    override suspend fun notifications(unreadOnly: Boolean, cursor: String?) = wait { NotificationPage(notes().filter { !unreadOnly || it.unread }, readCutoff = "c1") }
    override suspend fun unreadNotifications() = wait { notes().count { it.unread } }
    override suspend fun markNotificationRead(id: String) = wait { readNotes += id; Unit }
    override suspend fun markAllNotificationsRead(through: String) = wait { readNotes += listOf("n1", "n2", "n3"); Unit }
    override suspend fun saveProfileSetting(key: String, value: kotlinx.serialization.json.JsonElement) = wait { demoSettings[key] = value; Unit }

    override suspend fun canClearProgress() = true
    override suspend fun clearProgress(id: String) = wait { pos -= id; Unit }
    override suspend fun putProgress(places: List<ResumePlace>) = wait { places.forEach { pos[it.id] = it.seconds }; emptyList<String>() }

    /** Profile settings as Silo stores them. Tests flip these. */
    val demoSettings = mutableMapOf<String, kotlinx.serialization.json.JsonElement>("playback.buffering_quality_mode" to kotlinx.serialization.json.JsonPrimitive("always"))
    override suspend fun profileSettings(keys: List<String>) = wait { keys.mapNotNull { k -> (demoSettings[k] ?: SettingKeys.defaults[k])?.let { k to it } }.toMap() }
    val clearedOnDevice = mutableListOf<String>()
    override suspend fun clearDeviceSetting(key: String) = wait { clearedOnDevice += key; Unit }

    // ---- 0.21: the Settings pages ----
    val demoDevices = mutableListOf(
        SiloDevice("tv-1", "AFTKA", "Fire TV", "Living room Fire TV", current = true, lastSeenAt = "2026-12-09T08:00:00Z", profileName = "Demo"),
        SiloDevice("web-1", "Firefox on macOS", "Web", lastSeenAt = "2026-12-08T21:10:00Z", changedCount = 2, profileName = "Demo"),
        SiloDevice("ios-1", "iPhone 16", "iOS", lastSeenAt = "2026-12-02T07:45:00Z", profileName = "Demo"),
    )
    override suspend fun devices() = wait { demoDevices.toList() }
    override suspend fun renameDevice(id: String, name: String?) = wait {
        val i = demoDevices.indexOfFirst { it.id == id }
        if (i < 0) null else demoDevices[i].copy(customName = name).also { demoDevices[i] = it }
    }
    override suspend fun resetDeviceSettings(id: String) = wait { demoDevices.indices.forEach { i -> if (demoDevices[i].id == id) demoDevices[i] = demoDevices[i].copy(changedCount = 0) }; Unit }
    override suspend fun removeDevice(id: String) = wait { demoDevices.removeAll { it.id == id }; Unit }
    val demoSessions = mutableListOf(
        LoginSession("s1", "Fire TV", "Fire TV", "192.168.1.40", "2026-11-30T19:00:00Z", "2026-12-09T08:00:00Z", current = true),
        LoginSession("s2", "Firefox on macOS", "Web", "192.168.1.12", "2026-11-12T10:00:00Z", "2026-12-08T21:10:00Z"),
        LoginSession("s3", "iPhone 16", "iOS", "81.2.69.160", "2026-10-02T12:00:00Z", "2026-12-02T07:45:00Z"),
    )
    override suspend fun sessionsCapability() = SiloCapability("available", true)
    override suspend fun loginSessions() = wait { demoSessions.toList() }
    override suspend fun endLoginSession(id: String) = wait { demoSessions.removeAll { it.id == id }; Unit }
    var traktConnected = false
    var authPolls = 0
    override suspend fun watchProviders() = wait { listOf(WatchProvider("trakt", "Trakt"), WatchProvider("simkl", "Simkl")) }
    override suspend fun providerConnection(key: String) = wait {
        if (key == "trakt" && traktConnected) ProviderConnection("trakt", true, "Trakt", "demo-viewer", "device_code", scrobble = true, importWatched = true, exportWatched = true,
            lastInbound = "2026-12-09T07:00:00Z") else ProviderConnection(key, false, key.replaceFirstChar { it.uppercase() })
    }
    override suspend fun startProviderAuth(key: String) = wait { authPolls = 0; ProviderDeviceAuth("a1", "K7Q-4XM", "https://trakt.tv/activate", 5, "2026-12-09T08:10:00Z") }
    override suspend fun pollProviderAuth(key: String, authId: String) = wait {
        if (++authPolls < 2) ProviderAuthState.Waiting else { traktConnected = true; ProviderAuthState.Connected(ProviderConnection(key, true, "Trakt", "demo-viewer")) }
    }
    override suspend fun syncProvider(key: String) = wait { 0 }
    override suspend fun disconnectProvider(key: String) = wait { if (key == "trakt") traktConnected = false; Unit }
    private var email = EmailPrefs("daily_digest")
    override suspend fun emailPrefs() = wait { email }
    override suspend fun setEmailMode(mode: String) = wait { email = email.copy(mode = mode); email }
    override suspend fun connectInfo() = wait { ConnectInfo(ConnectAccount(password = true), JellyfinInfo(true, "https://demo.silo.example", "Demo Silo")) }
    override suspend fun identities() = wait { emptyList<AccountIdentity>() }
    override suspend fun profileExportCapability() = SiloCapability("available", true)
    override suspend fun passwordCapability() = SiloCapability("available", true)
    override suspend fun historyImportCapability() = SiloCapability("available", true)
    override suspend fun historyImports() = wait { listOf(HistoryImportRun("h1", "plex", "completed", true, "2026-11-20T18:00:00Z", matched = 812, unmatched = 14, historyCreated = 812)) }
    override suspend fun webhookConnections() = wait { listOf(WebhookConnection("w1", "plex", "Plex at home", lastReceived = "2026-12-08T22:30:00Z")) }
    var learned: LearnedLimit? = LearnedLimit(18_000, "2026-12-10T08:00:00Z")
    override suspend fun playbackConnection() = wait { PlaybackConnectionInfo("lan", 80_000, learned) }
    override suspend fun resetLearnedLimit() = wait { learned = null; Unit }
    override suspend fun allLibraries() = wait { listOf(UserLibrary("L1", "Films", "movies", 0), UserLibrary("L2", "Series", "series", 1)) }

    override suspend fun dismiss(surface: String, item: Item) = wait { dismissed += item.id; Unit }
    override suspend fun setNotInterested(id: String, on: Boolean) = wait { if (on) notInterested += id else notInterested -= id; Unit }
    override suspend fun notInterestedOn() = true
    override suspend fun notInterestedTitles(cursor: String?, limit: Int) = wait { ItemPage(notInterested.toList().reversed().mapNotNull { items[it] }.map(::live)) }
    override suspend fun allowancesOn() = true
    val allowed = mutableSetOf<String>()
    override suspend fun titleAllowances(id: String) = wait {
        listOf(
            TitleAllowance("kid", "Robin", "PG", 9, if ("kid|$id" in allowed) "allowed" else "above_limit"),
            TitleAllowance("teen", "Sam", "12", null, "within_limits"),
        )
    }
    override suspend fun setTitleAllowed(profileId: String, id: String, allowed: Boolean) = wait { if (allowed) this.allowed += "$profileId|$id" else this.allowed -= "$profileId|$id"; Unit }

    override suspend fun person(id: String) = wait {
        val n = id.removePrefix("p").toIntOrNull() ?: throw SiloException(404, "Not found")
        val name = people.getOrNull(n) ?: throw SiloException(404, "Not found")
        Person(
            id, name, birthDate = "19${70 + n}-0${1 + n % 9}-1${n % 9}", deathDate = "2024-09-02".takeIf { n == 3 }, birthplace = listOf("Bristol", "Lisbon", "Lagos", "Porto", "Hamburg", "Beirut", "Glasgow", "Lahore", "Malmö", "Bergen", "Busan", "Lyon", "Turin", "Cork", "Utrecht", "Izmir")[n],
            bio = "$name works across film and television, in English and in translation. Known for patient, close-up performances and long collaborations with the same directors.",
            photoUrl = art("face", n, name),
        )
    }

    override suspend fun boxSet(id: String) = wait {
        val trilogy = listOf("m15", "m16", "m17")
        if (id !in trilogy) null
        else BoxSet("bs1", "Meridian Collection", "Three films on the line between day and night.", art("backdrop", 15, "Meridian"), 2016, 2023, trilogy.map { live(items[it]!!) })
    }

    // ---- 0.13: calendar, box sets, people, "Also in", series alerts ----
    private val muted = mutableSetOf<String>()

    override suspend fun calendar(start: String, end: String, filter: String, zone: String) = wait {
        val from = kotlinx.datetime.LocalDate.parse(start)
        val following = series.filter { s -> allEps(s.id).any { e -> e.id in seen || e.id in pos } }.map { it.id }.toSet()
        val events = series.sortedBy { it.id }.mapIndexed { i, s ->
            val season = (s.seasonCount ?: 1) + 1
            val day = from.plus((i * 3) % 24, kotlinx.datetime.DateTimeUnit.DAY)
            val badges = when (i % 4) { 0 -> listOf("season_premiere"); 3 -> listOf("finale"); else -> emptyList() }
            CalendarEvent("${s.id}-up", "episode", s.title, episodeTitle = listOf("Low Tide", "The Long Room", "Signal", "Paper Walls", "North Light")[i % 5], seriesId = s.id,
                seasonNumber = season, episodeNumber = if ("season_premiere" in badges) 1 else 2 + i % 6, airDate = day.toString(), localAirDate = day.toString(),
                airAt = "${day}T${20 + i % 3}:00:00Z", posterUrl = s.posterUrl, badges = badges)
        } + listOf("m19", "m8").mapIndexed { i, id ->
            val m = items.getValue(id)
            val day = from.plus(2 + i * 9, kotlinx.datetime.DateTimeUnit.DAY)
            CalendarEvent(id, "movie", m.title, airDate = day.toString(), localAirDate = day.toString(), posterUrl = m.posterUrl, badges = listOf(if (i == 0) "digital" else "physical"))
        }
        val keep = events.filter { e ->
            when (filter) {
                "following" -> e.seriesId in following
                "watchlist" -> (e.seriesId ?: e.contentId) in list
                else -> true
            }
        }
        keep.groupBy { it.localAirDate }.entries.sortedBy { it.key }.map { (d, l) -> CalendarDay(d, l) }
    }

    override suspend fun searchCapabilities() = SearchCapabilities(boxSets = true, itemCollections = true, peopleMediaScope = true)

    private fun meridian(): BoxSet {
        val trilogy = listOf("m15", "m16", "m17")
        return BoxSet("bs1", "Meridian Box Set", "Three films on the line between day and night.", art("backdrop", 15, "Meridian"), 2016, 2023, trilogy.map { live(items[it]!!) },
            libraryId = "L1", movieCount = 3, playedCount = trilogy.count { it in seen }, posterUrl = items["m15"]?.posterUrl)
    }

    override suspend fun searchBoxSets(q: String, limit: Int) = wait {
        val words = q.lowercase().split(' ').filter { it.isNotBlank() }
        val box = meridian()
        val hit = words.isNotEmpty() && (words.all { w -> box.title.lowercase().split(' ').any { it.startsWith(w) } } ||
            box.items.count { m -> words.all { w -> m.title.lowercase().split(' ').any { it.startsWith(w) } } } >= 2)
        if (hit) listOf(box.copy(items = emptyList())) else emptyList()
    }

    override suspend fun boxSetById(id: String, libraryId: String?) = wait { if (id == "bs1") meridian() else null }

    override suspend fun searchPeople(q: String, limit: Int) = wait {
        val words = q.lowercase().split(' ').filter { it.isNotBlank() }
        people.mapIndexedNotNull { i, name ->
            if (words.isNotEmpty() && words.all { w -> name.lowercase().split(' ', '-').any { it.startsWith(w) } }) Person("p$i", name, photoUrl = art("face", i, name)) else null
        }.take(limit)
    }

    override suspend fun itemCollections(id: String) = wait {
        val server = demoCollections.filter { (_, v) -> id in v.second }.map { (cid, v) -> Collection(cid, v.first, posterUrl = art("poster", cid.length * 3, v.first), itemCount = v.second.size, source = "library", libraryId = "L1") }
        val own = personal.filter { (_, v) -> id in v.second }.map { (cid, v) -> Collection(cid, v.first.name, posterUrl = art("poster", cid.length * 5, v.first.name), itemCount = v.second.size, source = "user") }
        val all = server + own
        val preview = if (all.size == 1) {
            val ids = demoCollections[all[0].id]?.second ?: personal[all[0].id]?.second.orEmpty()
            ids.filter { it != id }.mapNotNull { items[it] }.take(6).map(::live)
        } else emptyList()
        ItemCollections(all, preview)
    }

    override suspend fun ownCollectionsFor(itemId: String) = wait {
        personal.values.filter { (c, _) -> c.type == "manual" }.map { (c, ids) -> c.copy(itemCount = ids.size, contains = itemId in ids) }
    }

    override suspend fun setInCollection(collection: PersonalCollection, itemId: String, on: Boolean) = wait {
        val (c, ids) = personal[collection.id] ?: return@wait
        personal[collection.id] = c to (if (on) (ids + itemId).distinct() else ids - itemId)
    }

    override suspend fun createCollection(name: String) = wait {
        val c = PersonalCollection("u-${personal.size + 1}-${name.hashCode()}", name)
        personal[c.id] = c to emptyList()
        c
    }

    private val demoTiming = mutableMapOf<String, SubtitleTiming>()
    private val demoSyncPolls = mutableMapOf<String, Int>()
    override suspend fun subtitleSyncOn() = true
    override suspend fun subtitleSync(fileId: String, key: String) = wait {
        val n = demoSyncPolls[key]
        val job = when {
            n == null -> null
            n < 1 -> { demoSyncPolls[key] = n + 1; SubtitleSyncJob("j1", "running", "matching", 0.6) }
            else -> { demoTiming[key] = SubtitleTiming(-1200); SubtitleSyncJob("j1", "synced", confidence = 0.92) }
        }
        SubtitleSyncState(key, fileId, "en", "English", demoTiming[key] ?: SubtitleTiming(), job, etag = "\"t${demoTiming[key]?.offsetMs ?: 0}\"")
    }
    override suspend fun startSubtitleSync(fileId: String, key: String) = wait {
        demoSyncPolls[key] = 0
        SubtitleSyncState(key, fileId, "en", "English", demoTiming[key] ?: SubtitleTiming(), SubtitleSyncJob("j1", "pending"))
    }
    override suspend fun setSubtitleTiming(fileId: String, key: String, offsetMs: Int, scale: Double, etag: String?) = wait {
        demoTiming[key] = SubtitleTiming(offsetMs, scale)
        SubtitleSyncState(key, fileId, "en", "English", SubtitleTiming(offsetMs, scale))
    }

    /** Tests set this to see the new-profile flow. */
    var demoCold = false
    override suspend fun isColdProfile() = demoCold
    override suspend fun tasteSeedItems(limit: Int) = wait { titles.sortedByDescending { it.ratingImdb ?: 0.0 }.take(limit).map(::live) }
    override suspend fun tasteSeedPage(cursor: String?, limit: Int) = wait {
        val all = titles.sortedByDescending { it.ratingImdb ?: 0.0 }
        val from = cursor?.toIntOrNull() ?: 0
        val next = (from + limit).takeIf { it < all.size }
        ItemPage(all.drop(from).take(limit).map(::live), PageInfo(next != null, next?.toString()))
    }
    /** The demo's taste, read from its favourites the way the server reads a profile's. */
    override suspend fun tasteProfile() = wait {
        val liked = fav.mapNotNull { items[it] }
        app.aurora.silo.discover.Taste.summary(liked).copy(signalCounts = buildMap {
            if (fav.isNotEmpty()) put("favorited", fav.size)
            if (ratings.isNotEmpty()) put("rated", ratings.size)
            if (seen.isNotEmpty()) put("watched", seen.count { it in items })
        }, updatedAt = "2026-12-09T20:00:00Z")
    }
    override suspend fun seedTaste(ids: List<String>) = wait { val new = ids.count { it !in fav }; fav += ids; demoCold = false; new }
    override suspend fun canMuteSeries() = true
    override suspend fun muteSeries(seriesId: String, mute: Boolean) = wait { if (mute) muted += seriesId else muted -= seriesId; Unit }

    private var prefs = NotificationPrefs()
    override suspend fun notificationPrefs() = prefs
    override suspend fun setNotificationPrefs(enabled: Boolean?, nextUp: Boolean?) = wait {
        prefs = NotificationPrefs(enabled ?: prefs.enabled, nextUp ?: prefs.notifyNextUp); prefs
    }
    override suspend fun issueStatus() = IssueStatus("available", true, listOf("video", "audio", "subtitles", "metadata", "version", "other"))
    val reports = mutableListOf<NewIssue>()
    override suspend fun reportIssue(issue: NewIssue) = wait {
        reports += issue
        val t = items[issue.target.contentId]
        IssueReport("r${reports.size}", "open", issue.category, target = ReportedTarget(issue.target.kind, issue.target.contentId, title = t?.title.orEmpty()),
            description = issue.description.orEmpty(), createdAt = "2026-12-09T08:00:00Z", updatedAt = "2026-12-09T08:00:00Z").also { filed.add(0, it) }
    }
    private val filed by lazy {
        mutableListOf(
            IssueReport("r-ep", "open", "audio", target = ReportedTarget("episode", "s1e1x3", "s1", 1, 3, items["s1"]?.title.orEmpty(), items["s1e1x3"]?.title),
                description = "Out of sync with the picture", createdAt = "2026-12-02T20:14:00Z", updatedAt = "2026-12-04T09:02:00Z",
                activity = listOf(IssueActivity("a1", "comment", "admin", "Alex", "Thanks. A better copy is on its way, give it a day or two.", createdAt = "2026-12-04T09:02:00Z"))),
            IssueReport("r-film", "resolved", "subtitles", target = ReportedTarget("movie", "m3", title = items["m3"]?.title.orEmpty()),
                description = "Missing", resolutionNote = "English subtitles added.", createdAt = "2026-11-20T21:30:00Z", updatedAt = "2026-11-22T10:00:00Z"),
            IssueReport("r-gone", "dismissed", "video", receipt = true, createdAt = "2026-10-02T19:00:00Z", updatedAt = "2026-10-05T19:00:00Z"),
        )
    }
    override suspend fun issueReports() = wait { filed.map { it.copy(activity = emptyList()) } }
    override suspend fun issueReport(id: String) = wait { filed.firstOrNull { it.id == id } ?: throw SiloException(404, "Not found") }
    override suspend fun issueAction(id: String, action: String) = wait {
        val i = filed.indexOfFirst { it.id == id }
        if (i < 0) throw SiloException(404, "Not found")
        when (action) {
            "withdraw" -> { filed.removeAt(i); null }
            "resolve" -> filed[i].copy(status = "resolved", updatedAt = "2026-12-09T08:00:00Z").also { filed[i] = it }
            "reopen" -> filed[i].copy(status = "open", resolutionNote = "", updatedAt = "2026-12-09T08:00:00Z").also { filed[i] = it }
            else -> throw IllegalArgumentException(action)
        }
    }

    /** Demo playback writes progress straight into the catalog. */
    fun recordPosition(id: String, seconds: Double) {
        val d = items[id]?.durationSeconds ?: return
        dismissed -= id
        if (seconds > d * 0.92) { seen += id; pos -= id } else if (seconds > 15) pos[id] = seconds
    }
}
