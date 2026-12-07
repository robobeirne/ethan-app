package app.ethan.silo

import kotlinx.coroutines.delay

/**
 * A made-up library for trying the app without a server and for screenshot
 * tests. Artwork URLs use the `demo:` scheme, which the app draws itself:
 * `demo:<kind>/<palette>/<title>`.
 */
class DemoCatalog(private val latencyMs: Long = 150) : Catalog {

    private data class M(val title: String, val year: Int, val genre: String, val minutes: Int, val rating: String, val score: Double, val overview: String)

    private val films = listOf(
        M("The Lantern Keeper", 2023, "Thriller", 107, "12", 7.4, "A lighthouse keeper finds a logbook that predicts every storm, then the entries start naming people."),
        M("Northbound", 2021, "Drama", 118, "15", 7.1, "Two estranged sisters drive north to scatter their father's ashes and dig up the reason they stopped speaking."),
        M("Salt & Static", 2024, "Mystery", 99, "12", 6.9, "A late-night radio host takes a call from a listener who sounds exactly like her, twenty years older."),
        M("A Quiet Harbour", 2019, "Drama", 111, "PG", 7.8, "A fishing town votes on whether to sell its harbour. One family holds the deciding share."),
        M("Paper Moons", 2022, "Fantasy", 95, "PG", 7.0, "An illustrator draws the moon wrong for a children's book, and the tides begin to follow the drawing."),
        M("The Long Field", 2020, "Drama", 122, "15", 7.3, "A farmer refuses to sell the last field in a valley of new houses, and the town takes sides."),
        M("Glass Orchard", 2024, "Fantasy", 103, "12", 7.6, "Three siblings inherit an orchard where the trees grow fruit made of glass."),
        M("Ninefold", 2018, "Sci-Fi", 125, "15", 8.1, "Nine strangers wake in a hotel where every floor is the same day of a different year."),
        M("Ember Road", 2023, "Adventure", 105, "12", 6.8, "A courier on a desert road picks up a passenger who will not say where she is going."),
        M("Undercurrent", 2025, "Thriller", 112, "15", 7.2, "A diver hired to recover a sunken car finds a second one underneath it."),
        M("The Night Ferry", 2022, "Mystery", 101, "12", 7.0, "Every passenger on the last crossing of the season has a reason to want the captain gone."),
        M("Small Hours", 2021, "Comedy", 94, "12", 6.6, "A night-shift baker and an insomniac poet run the only open shop in a sleeping city."),
    )
    private val shows = listOf(
        Triple("Lowtide", "A coastal town learns to live with a sea that rises a little more each season.", listOf(6, 6)),
        Triple("The Cartographers", "A team of mapmakers is hired to chart a valley that is not on any satellite image.", listOf(8)),
        Triple("Hollow Pines", "The overnight staff of a small-town motel handle guests who check in for the strangest reasons.", listOf(5, 5, 5)),
        Triple("Signal Fires", "Rival radio stations in a mountain town fight over one frequency and one secret.", listOf(10)),
    )
    private val epTitles = listOf("Pilot", "The Flood Line", "Ashore", "Weather Report", "Ballast", "Undertow", "Inland", "The Survey", "Margins", "Lost Bearings", "North Star", "Last Light")
    private val people = listOf("Mara Ellison" to "Wren", "Tomas Vey" to "Callum", "June Okafor" to "Ada", "Rui Andrade" to "The Keeper", "Isla Brandt" to "Dr. Hale", "Noor Haddad" to "Sal")

    private val items = linkedMapOf<String, Item>()
    private val eps = linkedMapOf<String, List<Item>>()
    private val pos = mutableMapOf("m0" to 2410.0, "s0e1x4" to 1300.0, "s1e1x2" to 610.0, "m7" to 5200.0)
    private val seen = mutableSetOf("s0e1x1", "s0e1x2", "s0e1x3", "m3", "s2e1x1")
    private val fav = mutableSetOf("m3", "s2")
    private val list = mutableSetOf("m2", "s1", "m9", "m6")
    private val ratings = mutableMapOf<String, Int>()

    private fun art(kind: String, i: Int, title: String) = "demo:$kind/$i/${title.replace('/', ' ')}"

    init {
        films.forEachIndexed { i, f ->
            val id = "m$i"
            items[id] = Item(
                id = id, type = "movie", title = f.title, year = f.year, overview = f.overview, genres = listOf(f.genre),
                contentRating = f.rating, ratingTmdb = f.score, runtime = f.minutes, durationSeconds = f.minutes * 60.0,
                posterUrl = art("poster", i, f.title), backdropUrl = art("backdrop", i, f.title), logoUrl = art("logo", i, f.title),
                overlay = OverlaySummary(resolution = if (i % 3 == 0) "4K" else "1080p", hdr = if (i % 3 == 0) "Dolby Vision" else null, audio = if (i % 2 == 0) "Atmos" else "5.1"),
                cast = people.shuffledBy(i).take(5).map { CastMember(it.first, it.second) },
                crew = listOf(CrewMember("Petra Lund", "Director")), studios = listOf("Harbour Pictures"),
                releaseDate = "${f.year}-0${1 + i % 9}-1${i % 9}", addedAt = "2026-1${i % 2}-${10 + i}",
                preview = TimeRange(600.0, 630.0),
            )
        }
        shows.forEachIndexed { i, (t, ov, seasons) ->
            val id = "s$i"; val k = i + films.size
            items[id] = Item(
                id = id, type = "series", title = t, year = 2021 + i, overview = ov, genres = listOf(listOf("Drama", "Mystery", "Comedy", "Drama")[i]),
                contentRating = "15", ratingTmdb = 7.6 + i / 5.0, seasonCount = seasons.size,
                posterUrl = art("poster", k, t), backdropUrl = art("backdrop", k, t), logoUrl = art("logo", k, t),
                cast = people.shuffledBy(k).take(4).map { CastMember(it.first, it.second) }, networks = listOf("Northlight"),
                overlay = OverlaySummary(resolution = "4K", hdr = "HDR10", audio = "5.1"), addedAt = "2026-11-2$i",
            )
            seasons.forEachIndexed { si, n ->
                eps["$id-${si + 1}"] = (1..n).map { e ->
                    val eid = "${id}e${si + 1}x$e"
                    Item(
                        id = eid, type = "episode", title = epTitles[(e - 1 + si * 3) % epTitles.size], seriesId = id, seriesTitle = t,
                        seasonNumber = si + 1, episodeNumber = e, runtime = 44, durationSeconds = 2640.0,
                        overview = "Pressure builds as an old promise comes due, and someone new arrives in town with questions nobody wants to answer.",
                        stillUrl = art("still", k + e + si * 7, "$t $eid"), backdropUrl = art("backdrop", k, t), seriesBackdropUrl = art("backdrop", k, t),
                        logoUrl = art("logo", k, t), intro = TimeRange(30.0, 95.0), credits = TimeRange(2560.0, 2640.0), recap = if (e > 1) TimeRange(0.0, 28.0) else null,
                    ).also { items[eid] = it }
                }
            }
        }
    }

    private fun <T> List<T>.shuffledBy(seed: Int) = drop(seed % size) + take(seed % size)

    private fun allEps(sid: String) = eps.filterKeys { it.startsWith("$sid-") }.values.flatten()

    private fun nextUp(sid: String): Item {
        val e = allEps(sid)
        e.firstOrNull { pos.containsKey(it.id) }?.let { return it }
        val last = e.indexOfLast { it.id in seen }
        return e.getOrNull(last + 1) ?: e.first()
    }

    private fun live(it: Item): Item {
        val p = pos[it.id]
        val unplayed = if (it.isSeries) allEps(it.id).count { e -> e.id !in seen } else null
        val play = if (it.isSeries) nextUp(it.id) else null
        return it.copy(
            positionSeconds = p,
            userState = UserState(played = it.id in seen, isFavorite = it.id in fav, inWatchlist = it.id in list, unplayedCount = unplayed),
            userData = UserData(positionSeconds = p, durationSeconds = it.durationSeconds, played = it.id in seen),
            playContentId = play?.id ?: it.id, playSeasonNumber = play?.seasonNumber,
            userRating = ratings[it.id],
            versions = if (it.isSeries) emptyList() else listOf(Version("f-${it.id}", it.overlay?.resolution, hdr = it.overlay?.hdr != null, durationSeconds = it.durationSeconds, trickplayAvailable = true, intro = it.intro, credits = it.credits, recap = it.recap,
                audioTracks = listOf(AudioTrack("eac3", "eng", "English", 6, "5.1", true), AudioTrack("aac", "fra", "Français", 2, "stereo")))),
        )
    }

    private val movies get() = items.values.filter { it.type == "movie" }
    private val series get() = items.values.filter { it.isSeries }

    private suspend fun <T> wait(v: () -> T): T { if (latencyMs > 0) delay(latencyMs); return v() }

    override suspend fun profiles() = wait {
        listOf(Profile("p1", "Alex", isPrimary = true), Profile("p2", "Sam", hasPin = true), Profile("p3", "Jamie"), Profile("p4", "Kids", isChild = true))
    }

    override suspend fun verifyPin(profileId: String, pin: String) = wait { PinResult(pin == "1234", "demo") }

    override suspend fun home() = wait {
        val cw = pos.keys.mapNotNull { items[it] }.map(::live)
        val nu = series.map { nextUp(it.id) }.filter { it.id !in pos && it.id !in seen }.map(::live)
        listOf(
            HomeSection("cw", "Continue Watching for Alex", "continue_watching", items = cw),
            HomeSection("tp", "Top Picks for You", "recommendations", featured = true, items = listOf(items["m7"]!!, items["s1"]!!, items["m6"]!!, items["m3"]!!, items["s0"]!!, items["m10"]!!, items["m1"]!!).map(::live)),
            HomeSection("nu", "Next Up", "next_up", items = nu),
            HomeSection("ra", "Recently Added", "recently_added", items = movies.sortedByDescending { it.addedAt }.map(::live)),
            HomeSection("se", "Series", "library", items = series.map(::live)),
            HomeSection("bw", "Because You Watched A Quiet Harbour", "because_watched", items = listOf("m1", "m5", "s0", "m10", "m11", "m4").map { live(items[it]!!) }),
            HomeSection("th", "Thrillers & Mysteries", "genre", items = movies.filter { it.genres.any { g -> g in setOf("Thriller", "Mystery") } }.map(::live)),
            HomeSection("wl", "My List", "watchlist", items = list.mapNotNull { items[it] }.map(::live)),
        ).filter { it.items.isNotEmpty() }
    }

    override suspend fun libraries() = wait { listOf(Library("L1", "Films", "movies", 0), Library("L2", "Series", "series", 1)) }

    override suspend fun browse(query: BrowseQuery) = wait {
        var l = when (query.libraryId) { "L1" -> movies; "L2" -> series; else -> movies + series }
        if (query.source == "watchlist") l = list.mapNotNull { items[it] }
        query.text?.takeIf { it.isNotBlank() }?.lowercase()?.let { q ->
            l = items.values.filter { it.type != "episode" && (it.title.lowercase().contains(q) || it.genres.any { g -> g.lowercase().contains(q) } || it.cast.any { c -> c.name.lowercase().contains(q) }) }
        }
        l = when (query.sort?.trimStart('-')) {
            "title" -> l.sortedBy { it.title }
            "year", "release_date" -> l.sortedByDescending { it.year }
            "rating" -> l.sortedByDescending { it.ratingTmdb }
            "added_at" -> l.sortedByDescending { it.addedAt }
            else -> l
        }
        ItemPage(l.map(::live), PageInfo(false), l.size)
    }

    override suspend fun search(text: String) = browse(BrowseQuery(text = text, sort = null)).items

    override suspend fun item(id: String) = wait { live(items[id] ?: throw SiloException(404, "Not found")) }
    override suspend fun seasons(seriesId: String) = wait {
        eps.keys.filter { it.startsWith("$seriesId-") }.map { k -> val n = k.substringAfter('-').toInt(); Season(n, "Season $n", eps[k]!!.size) }
    }
    override suspend fun episodes(seriesId: String, season: Int) = wait { eps["$seriesId-$season"].orEmpty().map(::live) }
    override suspend fun watch(id: String) = item(id)
    override suspend fun moreLikeThis(id: String) = wait { (movies + series).filter { it.id != id }.shuffledBy(id.hashCode().mod(10)).take(9).map(::live) }
    override suspend fun setFavorite(id: String, on: Boolean) = wait { if (on) fav += id else fav -= id; Unit }
    override suspend fun setWatchlist(id: String, on: Boolean) = wait { if (on) list += id else list -= id; Unit }
    override suspend fun setWatched(id: String, on: Boolean) = wait {
        val ids = if (items[id]?.isSeries == true) allEps(id).map { it.id } else listOf(id)
        ids.forEach { if (on) seen += it else seen -= it; pos -= it }
    }
    override suspend fun setRating(id: String, rating: Int?) = wait { if (rating == null) ratings -= id else ratings[id] = rating; Unit }
    override suspend fun trickplay(id: String, fileId: String): Trickplay? = null
    override fun imageUrl(path: String?) = path

    /** Demo playback writes progress straight into the catalog. */
    fun recordPosition(id: String, seconds: Double) {
        val d = items[id]?.durationSeconds ?: return
        if (seconds > d * 0.92) { seen += id; pos -= id } else if (seconds > 15) pos[id] = seconds
    }
}
