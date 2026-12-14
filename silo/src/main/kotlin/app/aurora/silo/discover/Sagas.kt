package app.aurora.silo.discover

import app.aurora.silo.Catalog
import app.aurora.silo.CatalogQuery
import app.aurora.silo.Item
import app.aurora.silo.QueryRule
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.JsonPrimitive

/** One stop on a saga's road. [alt] holds other names the same title goes by. */
data class SagaTitle(val title: String, val year: Int, val series: Boolean = false, val chapter: String = "", val alt: List<String> = emptyList()) {
    val names: List<String> get() = listOf(title) + alt
}

/** A film still to come, where a saga's road ends for now. [date] is its cinema date, as 2026-12-18. */
data class SagaFinale(val title: String, val date: String)

/**
 * A franchise as a road: its titles in release order, each under a chapter, and where fans
 * use one, the order the story happens in. [terms] are words most of its titles share, so
 * one question finds them on the server whatever their punctuation.
 */
data class Saga(
    val id: String,
    val name: String,
    /** The saga's own colour, as 0xAARRGGBB. */
    val accent: Long,
    val titles: List<SagaTitle>,
    val story: List<String> = emptyList(),
    val terms: List<String> = emptyList(),
    val finale: SagaFinale? = null,
    /** True for one film-maker's work, false for a franchise. The road is drawn the same. */
    val director: Boolean = false,
    /** Other names a director is credited under on a server: each of a pair, or another spelling. */
    val credits: List<String> = emptyList(),
    /** True for one actor's films. The road is a director's road, asked of the cast and not the crew. */
    val actor: Boolean = false,
    /** True for the winners of one prize, a year to a stop. No road to follow in order, so nothing offers its next film. */
    val award: Boolean = false,
    /** True for the best of one year, the critics' favourite first. A list to pick from, as a prize is. */
    val best: Boolean = false,
) {
    /** A list to pick from: any stop is a fine next one, so the road names what is not yet seen. */
    val pick: Boolean get() = award || best
    /** One person's work, behind the camera or in front of it. */
    val person: Boolean get() = director || actor
    val hasStoryOrder: Boolean get() = story.isNotEmpty()

    /** The titles in release order, or with [byStory] in the order the story happens. */
    fun route(byStory: Boolean): List<SagaTitle> {
        if (!byStory || story.isEmpty()) return titles
        val at = story.withIndex().associate { (i, t) -> t to i }
        // A title the story list leaves out keeps its place after the ones it names.
        return titles.sortedBy { at[it.title] ?: Int.MAX_VALUE }
    }
}

/** A stop with the server's copy of it, when the server has one. */
data class SagaStop(val title: SagaTitle, val item: Item?) {
    val owned: Boolean get() = item != null
    val watched: Boolean get() = item?.played == true
}

/** A saga as one profile stands on it. */
data class SagaRoad(val saga: Saga, val stops: List<SagaStop>, val byStory: Boolean = false) {
    val owned: Int get() = stops.count { it.owned }
    val watched: Int get() = stops.count { it.watched }
    val missing: Int get() = stops.size - owned
    /** The first title on the server not yet watched: where the road goes next. */
    val next: SagaStop? get() = stops.firstOrNull { it.owned && !it.watched }
    val complete: Boolean get() = owned > 0 && watched == owned
    val started: Boolean get() = watched > 0
    /** Watched share of the titles on the server, 0 to 1. */
    val progress: Float get() = if (owned == 0) 0f else watched.toFloat() / owned
}

object Sagas {
    /** "Mission: Impossible – Fallout" and "mission impossible - fallout" are one title. */
    fun norm(s: String): String = s.lowercase().replace("&", "and").replace("³", "3").filter { it.isLetterOrDigit() }

    /** The server's copy of [t] among [items]: the same name and kind, released within a year of it. */
    fun match(t: SagaTitle, items: List<Item>): Item? {
        val names = t.names.map(::norm).toSet()
        return items.filter { it.isSeries == t.series && norm(it.title) in names }
            .minByOrNull { kotlin.math.abs((it.year ?: yearOf(it) ?: t.year) - t.year) }
            ?.takeIf { kotlin.math.abs((it.year ?: yearOf(it) ?: t.year) - t.year) <= 1 }
    }

    private fun yearOf(i: Item): Int? = (i.releaseDate ?: i.firstAirDate)?.take(4)?.toIntOrNull()

    fun road(saga: Saga, items: List<Item>, byStory: Boolean = false): SagaRoad =
        SagaRoad(saga, saga.route(byStory).map { SagaStop(it, match(it, items)) }, byStory && saga.hasStoryOrder)

    /** Days from [today] to [date], both as 2026-12-18. Null when the date can't be read. */
    fun daysUntil(date: String, today: java.time.LocalDate): Long? =
        runCatching { java.time.temporal.ChronoUnit.DAYS.between(today, java.time.LocalDate.parse(date)) }.getOrNull()

    /** In progress first, nearest to done on top; then roads not started, longest first; finished roads last. */
    fun ordered(roads: List<SagaRoad>): List<SagaRoad> = roads.sortedWith(
        compareBy<SagaRoad> { if (it.complete) 2 else if (it.started) 0 else 1 }.thenByDescending { if (it.started) it.progress else it.owned.toFloat() }.thenBy { it.saga.name },
    )

    /**
     * The questions that find a saga's titles on the server, one for films and one for series
     * when it has any. Each is a single "any of" group: a title holding one of the saga's
     * [Saga.terms], or named exactly as one of its stops.
     */
    fun queries(saga: Saga): List<CatalogQuery> {
        fun rules(series: Boolean): List<QueryRule> {
            val names = saga.titles.filter { it.series == series }.flatMap { it.names }.distinct()
            if (names.isEmpty()) return emptyList()
            val terms = saga.terms.filter { t -> names.any { it.contains(t, ignoreCase = true) } }
            val exact = names.filter { n -> terms.none { n.contains(it, ignoreCase = true) } }
            // A server may spell a name with other marks: an ellipsis character for three dots, a curly
            // apostrophe. A long run of plain words from the name finds it whatever the marks; [match]
            // then keeps only the real one.
            val runs = exact.mapNotNull(::plainRun).distinct()
            return terms.map { QueryRule("title", "contains", JsonPrimitive(it)) } + exact.map { QueryRule("title", "is", JsonPrimitive(it)) } +
                runs.map { QueryRule("title", "contains", JsonPrimitive(it)) }
        }
        // A long road (a century of prize winners) is asked in parts, so no one question carries a hundred rules.
        return listOf(false, true).flatMap { series ->
            rules(series).chunked(MAX_RULES).map { CatalogQuery(type = if (series) "series" else "movie", anyOf = listOf(it), sort = "release_date", desc = false, limit = 200, skipTotal = true) }
        }
    }

    /** The most rules one question carries. */
    const val MAX_RULES = 60

    /**
     * The longest run of letters, digits and spaces in a name that holds other marks, when it is
     * long enough to be a narrow question: three words and twelve characters. Null for a plain name.
     */
    internal fun plainRun(name: String): String? {
        if (name.all { it.isLetterOrDigit() || it == ' ' }) return null
        val run = name.split(Regex("[^\\p{L}\\p{N} ]+")).map { it.trim() }.maxByOrNull { it.length } ?: return null
        return run.takeIf { it.length >= 12 && it.count { c -> c == ' ' } >= 2 }
    }

    /** One saga as the profile stands on it, asked of the server now. */
    suspend fun road(catalog: Catalog, saga: Saga, byStory: Boolean = false): SagaRoad =
        road(saga, queries(saga).flatMap { catalog.query(it).items }, byStory)

    /**
     * Every saga the server holds at least [min] titles of, in the order of [ordered].
     * Four questions run at a time, so a small server is never flooded. A saga whose
     * question fails is left out; the rest still show.
     */
    suspend fun roads(catalog: Catalog, min: Int = 2): List<SagaRoad> = coroutineScope {
        val gate = Semaphore(4)
        val all = catalog.sagas().map { s -> async { gate.withPermit { runCatching { road(catalog, s) }.getOrNull() } } }.awaitAll()
        ordered(all.filterNotNull().filter { it.owned >= min })
    }

    class SagaBuilder internal constructor(val id: String, val name: String, val accent: Long) {
        val titles = mutableListOf<SagaTitle>()
        var story: List<String> = emptyList()
        var terms: List<String> = emptyList()
        var finale: SagaFinale? = null
        private var chapter = ""
        fun chapter(name: String) { chapter = name }
        fun film(title: String, year: Int, vararg alt: String) { titles += SagaTitle(title, year, false, chapter, alt.toList()) }
        fun show(title: String, year: Int, vararg alt: String) { titles += SagaTitle(title, year, true, chapter, alt.toList()) }
        fun story(vararg t: String) { story = t.toList() }
        fun terms(vararg t: String) { terms = t.toList() }
        fun finale(title: String, date: String) { finale = SagaFinale(title, date) }
    }

    /** Builds one saga: chapters, films and shows in release order, then its story order and finale. */
    fun saga(id: String, name: String, accent: Long, f: SagaBuilder.() -> Unit): Saga =
        SagaBuilder(id, name, accent).apply(f).let { Saga(id, name, accent, it.titles.toList(), it.story, it.terms, it.finale) }

    /** Every road the app knows. A saga shows for a profile once its server holds two of its titles. */
    val all: List<Saga> by lazy {
        listOf(
            saga("mcu", "Marvel Cinematic Universe", 0xFFE62429) {
                terms("Avengers", "Captain America", "Guardians of the Galaxy", "Ant-Man", "Iron Man")
                chapter("Phase One")
                film("Iron Man", 2008); film("The Incredible Hulk", 2008); film("Iron Man 2", 2010); film("Thor", 2011)
                film("Captain America: The First Avenger", 2011); film("The Avengers", 2012, "Avengers Assemble", "Marvel's The Avengers")
                chapter("Phase Two")
                film("Iron Man 3", 2013); film("Thor: The Dark World", 2013); film("Captain America: The Winter Soldier", 2014)
                film("Guardians of the Galaxy", 2014); film("Avengers: Age of Ultron", 2015); film("Ant-Man", 2015)
                chapter("Phase Three")
                film("Captain America: Civil War", 2016); film("Doctor Strange", 2016); film("Guardians of the Galaxy Vol. 2", 2017)
                film("Spider-Man: Homecoming", 2017); film("Thor: Ragnarok", 2017); film("Black Panther", 2018)
                film("Avengers: Infinity War", 2018); film("Ant-Man and the Wasp", 2018); film("Captain Marvel", 2019)
                film("Avengers: Endgame", 2019); film("Spider-Man: Far From Home", 2019)
                chapter("Phase Four")
                show("WandaVision", 2021); show("The Falcon and the Winter Soldier", 2021); show("Loki", 2021); film("Black Widow", 2021)
                film("Shang-Chi and the Legend of the Ten Rings", 2021); film("Eternals", 2021); show("Hawkeye", 2021)
                film("Spider-Man: No Way Home", 2021); show("Moon Knight", 2022); film("Doctor Strange in the Multiverse of Madness", 2022)
                show("Ms. Marvel", 2022); film("Thor: Love and Thunder", 2022); show("She-Hulk: Attorney at Law", 2022)
                film("Black Panther: Wakanda Forever", 2022)
                chapter("Phase Five")
                film("Ant-Man and the Wasp: Quantumania", 2023); film("Guardians of the Galaxy Vol. 3", 2023); show("Secret Invasion", 2023)
                film("The Marvels", 2023); show("Echo", 2024); film("Deadpool & Wolverine", 2024); show("Agatha All Along", 2024)
                film("Captain America: Brave New World", 2025); show("Daredevil: Born Again", 2025); film("Thunderbolts*", 2025, "Thunderbolts")
                show("Ironheart", 2025)
                chapter("Phase Six")
                film("The Fantastic Four: First Steps", 2025); film("Spider-Man: Brand New Day", 2026)
                story(
                    "Captain America: The First Avenger", "Captain Marvel", "Iron Man", "Iron Man 2", "The Incredible Hulk", "Thor", "The Avengers",
                    "Thor: The Dark World", "Iron Man 3", "Captain America: The Winter Soldier", "Guardians of the Galaxy", "Guardians of the Galaxy Vol. 2",
                    "Avengers: Age of Ultron", "Ant-Man", "Captain America: Civil War", "Black Widow", "Black Panther", "Spider-Man: Homecoming",
                    "Doctor Strange", "Thor: Ragnarok", "Ant-Man and the Wasp", "Avengers: Infinity War", "Avengers: Endgame", "Loki", "WandaVision",
                    "The Falcon and the Winter Soldier", "Shang-Chi and the Legend of the Ten Rings", "Spider-Man: Far From Home", "Eternals",
                    "Spider-Man: No Way Home", "Doctor Strange in the Multiverse of Madness", "Hawkeye", "Moon Knight", "She-Hulk: Attorney at Law",
                    "Ms. Marvel", "Thor: Love and Thunder", "Black Panther: Wakanda Forever", "Ant-Man and the Wasp: Quantumania",
                    "Guardians of the Galaxy Vol. 3", "Secret Invasion", "The Marvels", "Echo", "Deadpool & Wolverine", "Agatha All Along",
                    "Captain America: Brave New World", "Daredevil: Born Again", "Thunderbolts*", "Ironheart", "The Fantastic Four: First Steps",
                    "Spider-Man: Brand New Day",
                )
                finale("Avengers: Doomsday", "2026-12-18")
            },
            saga("star-wars", "Star Wars", 0xFFFFE81F) {
                terms("Star Wars")
                chapter("The Original Trilogy")
                film("Star Wars", 1977, "Star Wars: Episode IV - A New Hope", "Star Wars: A New Hope")
                film("The Empire Strikes Back", 1980, "Star Wars: Episode V - The Empire Strikes Back", "Star Wars: The Empire Strikes Back")
                film("Return of the Jedi", 1983, "Star Wars: Episode VI - Return of the Jedi", "Star Wars: Return of the Jedi")
                chapter("The Prequels")
                film("Star Wars: Episode I - The Phantom Menace", 1999, "Star Wars: The Phantom Menace")
                film("Star Wars: Episode II - Attack of the Clones", 2002, "Star Wars: Attack of the Clones")
                film("Star Wars: Episode III - Revenge of the Sith", 2005, "Star Wars: Revenge of the Sith")
                show("Star Wars: The Clone Wars", 2008)
                chapter("The Sequels")
                film("Star Wars: The Force Awakens", 2015, "Star Wars: Episode VII - The Force Awakens")
                film("Rogue One: A Star Wars Story", 2016, "Rogue One")
                film("Star Wars: The Last Jedi", 2017, "Star Wars: Episode VIII - The Last Jedi")
                film("Solo: A Star Wars Story", 2018, "Solo")
                film("Star Wars: The Rise of Skywalker", 2019, "Star Wars: Episode IX - The Rise of Skywalker")
                chapter("A Wider Galaxy")
                show("The Mandalorian", 2019); show("The Book of Boba Fett", 2021); show("Obi-Wan Kenobi", 2022); show("Andor", 2022, "Star Wars: Andor")
                show("Ahsoka", 2023, "Star Wars: Ahsoka"); show("Star Wars: Skeleton Crew", 2024, "Skeleton Crew")
                film("The Mandalorian and Grogu", 2026, "The Mandalorian & Grogu", "Star Wars: The Mandalorian and Grogu")
                story(
                    "Star Wars: Episode I - The Phantom Menace", "Star Wars: Episode II - Attack of the Clones", "Star Wars: The Clone Wars",
                    "Star Wars: Episode III - Revenge of the Sith", "Solo: A Star Wars Story", "Obi-Wan Kenobi", "Andor", "Rogue One: A Star Wars Story",
                    "Star Wars", "The Empire Strikes Back", "Return of the Jedi", "The Mandalorian", "The Book of Boba Fett", "Ahsoka",
                    "Star Wars: Skeleton Crew", "The Mandalorian and Grogu", "Star Wars: The Force Awakens", "Star Wars: The Last Jedi",
                    "Star Wars: The Rise of Skywalker",
                )
            },
            saga("wizarding-world", "Wizarding World", 0xFFD3A625) {
                terms("Harry Potter", "Fantastic Beasts")
                chapter("Harry Potter")
                film("Harry Potter and the Philosopher's Stone", 2001, "Harry Potter and the Sorcerer's Stone")
                film("Harry Potter and the Chamber of Secrets", 2002); film("Harry Potter and the Prisoner of Azkaban", 2004)
                film("Harry Potter and the Goblet of Fire", 2005); film("Harry Potter and the Order of the Phoenix", 2007)
                film("Harry Potter and the Half-Blood Prince", 2009); film("Harry Potter and the Deathly Hallows: Part 1", 2010)
                film("Harry Potter and the Deathly Hallows: Part 2", 2011)
                chapter("Fantastic Beasts")
                film("Fantastic Beasts and Where to Find Them", 2016); film("Fantastic Beasts: The Crimes of Grindelwald", 2018)
                film("Fantastic Beasts: The Secrets of Dumbledore", 2022)
                story(
                    "Fantastic Beasts and Where to Find Them", "Fantastic Beasts: The Crimes of Grindelwald", "Fantastic Beasts: The Secrets of Dumbledore",
                    "Harry Potter and the Philosopher's Stone", "Harry Potter and the Chamber of Secrets", "Harry Potter and the Prisoner of Azkaban",
                    "Harry Potter and the Goblet of Fire", "Harry Potter and the Order of the Phoenix", "Harry Potter and the Half-Blood Prince",
                    "Harry Potter and the Deathly Hallows: Part 1", "Harry Potter and the Deathly Hallows: Part 2",
                )
            },
            saga("middle-earth", "Middle-earth", 0xFFC8A951) {
                terms("Lord of the Rings", "The Hobbit")
                chapter("The Lord of the Rings")
                film("The Lord of the Rings: The Fellowship of the Ring", 2001); film("The Lord of the Rings: The Two Towers", 2002)
                film("The Lord of the Rings: The Return of the King", 2003)
                chapter("The Hobbit")
                film("The Hobbit: An Unexpected Journey", 2012); film("The Hobbit: The Desolation of Smaug", 2013)
                film("The Hobbit: The Battle of the Five Armies", 2014)
                chapter("Further Tales")
                show("The Lord of the Rings: The Rings of Power", 2022); film("The Lord of the Rings: The War of the Rohirrim", 2024)
                story(
                    "The Lord of the Rings: The Rings of Power", "The Lord of the Rings: The War of the Rohirrim", "The Hobbit: An Unexpected Journey",
                    "The Hobbit: The Desolation of Smaug", "The Hobbit: The Battle of the Five Armies", "The Lord of the Rings: The Fellowship of the Ring",
                    "The Lord of the Rings: The Two Towers", "The Lord of the Rings: The Return of the King",
                )
            },
            saga("bond", "James Bond", 0xFFC0C4CC) {
                chapter("Connery & Lazenby")
                film("Dr. No", 1962); film("From Russia with Love", 1963); film("Goldfinger", 1964); film("Thunderball", 1965)
                film("You Only Live Twice", 1967); film("On Her Majesty's Secret Service", 1969); film("Diamonds Are Forever", 1971)
                chapter("Roger Moore")
                film("Live and Let Die", 1973); film("The Man with the Golden Gun", 1974); film("The Spy Who Loved Me", 1977); film("Moonraker", 1979)
                film("For Your Eyes Only", 1981); film("Octopussy", 1983); film("A View to a Kill", 1985)
                chapter("Timothy Dalton")
                film("The Living Daylights", 1987); film("Licence to Kill", 1989)
                chapter("Pierce Brosnan")
                film("GoldenEye", 1995); film("Tomorrow Never Dies", 1997); film("The World Is Not Enough", 1999); film("Die Another Day", 2002)
                chapter("Daniel Craig")
                film("Casino Royale", 2006); film("Quantum of Solace", 2008); film("Skyfall", 2012); film("Spectre", 2015); film("No Time to Die", 2021)
            },
            saga("jurassic", "Jurassic Park", 0xFFE8A317) {
                terms("Jurassic")
                chapter("Jurassic Park")
                film("Jurassic Park", 1993); film("The Lost World: Jurassic Park", 1997); film("Jurassic Park III", 2001)
                chapter("Jurassic World")
                film("Jurassic World", 2015); film("Jurassic World: Fallen Kingdom", 2018); film("Jurassic World Dominion", 2022, "Jurassic World: Dominion")
                film("Jurassic World Rebirth", 2025, "Jurassic World: Rebirth")
            },
            saga("fast", "Fast & Furious", 0xFF2D9CDB) {
                terms("Furious")
                film("The Fast and the Furious", 2001); film("2 Fast 2 Furious", 2003); film("The Fast and the Furious: Tokyo Drift", 2006)
                film("Fast & Furious", 2009); film("Fast Five", 2011); film("Fast & Furious 6", 2013); film("Furious 7", 2015, "Fast & Furious 7")
                film("The Fate of the Furious", 2017, "Fast & Furious 8"); film("Fast & Furious Presents: Hobbs & Shaw", 2019, "Hobbs & Shaw")
                film("F9", 2021, "F9: The Fast Saga", "Fast & Furious 9"); film("Fast X", 2023)
                story(
                    "The Fast and the Furious", "2 Fast 2 Furious", "Fast & Furious", "Fast Five", "Fast & Furious 6", "The Fast and the Furious: Tokyo Drift",
                    "Furious 7", "The Fate of the Furious", "Fast & Furious Presents: Hobbs & Shaw", "F9", "Fast X",
                )
            },
            saga("mission-impossible", "Mission: Impossible", 0xFFD7263D) {
                terms("Mission: Impossible")
                film("Mission: Impossible", 1996); film("Mission: Impossible II", 2000, "Mission: Impossible 2"); film("Mission: Impossible III", 2006, "Mission: Impossible 3")
                film("Mission: Impossible - Ghost Protocol", 2011); film("Mission: Impossible - Rogue Nation", 2015); film("Mission: Impossible - Fallout", 2018)
                film("Mission: Impossible - Dead Reckoning Part One", 2023, "Mission: Impossible - Dead Reckoning")
                film("Mission: Impossible - The Final Reckoning", 2025)
            },
            saga("toy-story", "Toy Story", 0xFF3FA9F5) {
                terms("Toy Story")
                film("Toy Story", 1995); film("Toy Story 2", 1999); film("Toy Story 3", 2010); film("Toy Story 4", 2019); film("Lightyear", 2022)
                film("Toy Story 5", 2026)
            },
            saga("pirates", "Pirates of the Caribbean", 0xFFB5733C) {
                terms("Pirates of the Caribbean")
                film("Pirates of the Caribbean: The Curse of the Black Pearl", 2003); film("Pirates of the Caribbean: Dead Man's Chest", 2006)
                film("Pirates of the Caribbean: At World's End", 2007); film("Pirates of the Caribbean: On Stranger Tides", 2011)
                film("Pirates of the Caribbean: Dead Men Tell No Tales", 2017, "Pirates of the Caribbean: Salazar's Revenge")
            },
            saga("indiana-jones", "Indiana Jones", 0xFFC68642) {
                terms("Indiana Jones")
                film("Raiders of the Lost Ark", 1981, "Indiana Jones and the Raiders of the Lost Ark"); film("Indiana Jones and the Temple of Doom", 1984)
                film("Indiana Jones and the Last Crusade", 1989); film("Indiana Jones and the Kingdom of the Crystal Skull", 2008)
                film("Indiana Jones and the Dial of Destiny", 2023)
                story(
                    "Indiana Jones and the Temple of Doom", "Raiders of the Lost Ark", "Indiana Jones and the Last Crusade",
                    "Indiana Jones and the Kingdom of the Crystal Skull", "Indiana Jones and the Dial of Destiny",
                )
            },
            saga("hunger-games", "The Hunger Games", 0xFFF4A300) {
                terms("Hunger Games")
                film("The Hunger Games", 2012); film("The Hunger Games: Catching Fire", 2013); film("The Hunger Games: Mockingjay - Part 1", 2014)
                film("The Hunger Games: Mockingjay - Part 2", 2015); film("The Hunger Games: The Ballad of Songbirds & Snakes", 2023)
                film("The Hunger Games: Sunrise on the Reaping", 2026)
                story(
                    "The Hunger Games: The Ballad of Songbirds & Snakes", "The Hunger Games: Sunrise on the Reaping", "The Hunger Games",
                    "The Hunger Games: Catching Fire", "The Hunger Games: Mockingjay - Part 1", "The Hunger Games: Mockingjay - Part 2",
                )
            },
            saga("matrix", "The Matrix", 0xFF00C853) {
                terms("Matrix")
                film("The Matrix", 1999); film("The Matrix Reloaded", 2003); film("The Matrix Revolutions", 2003); film("The Matrix Resurrections", 2021)
            },
            saga("alien", "Alien", 0xFF8BC34A) {
                film("Alien", 1979); film("Aliens", 1986); film("Alien³", 1992, "Alien 3"); film("Alien Resurrection", 1997, "Alien: Resurrection")
                film("Prometheus", 2012); film("Alien: Covenant", 2017); film("Alien: Romulus", 2024)
                story("Prometheus", "Alien: Covenant", "Alien", "Alien: Romulus", "Aliens", "Alien³", "Alien Resurrection")
            },
            saga("apes", "Planet of the Apes", 0xFF9C8A5A) {
                terms("Planet of the Apes")
                film("Rise of the Planet of the Apes", 2011); film("Dawn of the Planet of the Apes", 2014); film("War for the Planet of the Apes", 2017)
                film("Kingdom of the Planet of the Apes", 2024)
            },
            saga("x-men", "X-Men", 0xFFF7C600) {
                terms("X-Men", "Wolverine", "Deadpool")
                film("X-Men", 2000); film("X2", 2003, "X-Men 2", "X2: X-Men United"); film("X-Men: The Last Stand", 2006); film("X-Men Origins: Wolverine", 2009)
                film("X-Men: First Class", 2011); film("The Wolverine", 2013); film("X-Men: Days of Future Past", 2014); film("Deadpool", 2016)
                film("X-Men: Apocalypse", 2016); film("Logan", 2017); film("Deadpool 2", 2018); film("Dark Phoenix", 2019, "X-Men: Dark Phoenix")
                film("The New Mutants", 2020)
            },
            saga("dark-knight", "The Dark Knight Trilogy", 0xFF5C6BC0) {
                film("Batman Begins", 2005); film("The Dark Knight", 2008); film("The Dark Knight Rises", 2012)
            },
            saga("spider-man", "Spider-Man", 0xFFE53935) {
                terms("Spider-Man")
                chapter("Sam Raimi's Trilogy")
                film("Spider-Man", 2002); film("Spider-Man 2", 2004); film("Spider-Man 3", 2007)
                chapter("The Amazing Spider-Man")
                film("The Amazing Spider-Man", 2012); film("The Amazing Spider-Man 2", 2014)
                chapter("The Spider-Verse")
                film("Spider-Man: Into the Spider-Verse", 2018); film("Spider-Man: Across the Spider-Verse", 2023)
            },
            saga("shrek", "Shrek", 0xFF7CB342) {
                terms("Shrek", "Puss in Boots")
                film("Shrek", 2001); film("Shrek 2", 2004); film("Shrek the Third", 2007); film("Shrek Forever After", 2010)
                film("Puss in Boots", 2011); film("Puss in Boots: The Last Wish", 2022)
            },
            saga("despicable-me", "Despicable Me", 0xFFFFD600) {
                terms("Despicable Me", "Minions")
                film("Despicable Me", 2010); film("Despicable Me 2", 2013); film("Minions", 2015); film("Despicable Me 3", 2017)
                film("Minions: The Rise of Gru", 2022); film("Despicable Me 4", 2024)
                story("Minions", "Minions: The Rise of Gru", "Despicable Me", "Despicable Me 2", "Despicable Me 3", "Despicable Me 4")
            },
            saga("dragon", "How to Train Your Dragon", 0xFF26A69A) {
                terms("How to Train Your Dragon")
                film("How to Train Your Dragon", 2010); film("How to Train Your Dragon 2", 2014); film("How to Train Your Dragon: The Hidden World", 2019)
            },
            saga("kung-fu-panda", "Kung Fu Panda", 0xFFEF6C00) {
                terms("Kung Fu Panda")
                film("Kung Fu Panda", 2008); film("Kung Fu Panda 2", 2011); film("Kung Fu Panda 3", 2016); film("Kung Fu Panda 4", 2024)
            },
            saga("frozen", "Frozen", 0xFF81D4FA) { film("Frozen", 2013); film("Frozen II", 2019, "Frozen 2") },
            saga("cars", "Cars", 0xFFE53935) { film("Cars", 2006); film("Cars 2", 2011); film("Cars 3", 2017) },
            saga("incredibles", "The Incredibles", 0xFFE64A19) { film("The Incredibles", 2004); film("Incredibles 2", 2018, "The Incredibles 2") },
            saga("paddington", "Paddington", 0xFF1E88E5) {
                terms("Paddington")
                film("Paddington", 2014); film("Paddington 2", 2017); film("Paddington in Peru", 2024)
            },
            saga("home-alone", "Home Alone", 0xFFC62828) {
                terms("Home Alone")
                film("Home Alone", 1990); film("Home Alone 2: Lost in New York", 1992)
            },
            saga("avatar", "Avatar", 0xFF29B6F6) {
                film("Avatar", 2009); film("Avatar: The Way of Water", 2022); film("Avatar: Fire and Ash", 2025)
            },
            saga("john-wick", "John Wick", 0xFFAB47BC) {
                terms("John Wick")
                film("John Wick", 2014); film("John Wick: Chapter 2", 2017); film("John Wick: Chapter 3 - Parabellum", 2019)
                film("John Wick: Chapter 4", 2023); film("Ballerina", 2025, "From the World of John Wick: Ballerina")
            },
            saga("bourne", "Jason Bourne", 0xFF78909C) {
                terms("Bourne")
                film("The Bourne Identity", 2002); film("The Bourne Supremacy", 2004); film("The Bourne Ultimatum", 2007)
                film("The Bourne Legacy", 2012); film("Jason Bourne", 2016)
            },
            saga("rocky", "Rocky & Creed", 0xFFD32F2F) {
                chapter("Rocky")
                film("Rocky", 1976); film("Rocky II", 1979); film("Rocky III", 1982); film("Rocky IV", 1985); film("Rocky V", 1990); film("Rocky Balboa", 2006)
                chapter("Creed")
                film("Creed", 2015); film("Creed II", 2018); film("Creed III", 2023)
            },
            saga("back-to-the-future", "Back to the Future", 0xFFFF7043) {
                terms("Back to the Future")
                film("Back to the Future", 1985); film("Back to the Future Part II", 1989); film("Back to the Future Part III", 1990)
            },
            saga("godfather", "The Godfather", 0xFF8D6E63) {
                terms("Godfather")
                film("The Godfather", 1972); film("The Godfather Part II", 1974, "The Godfather: Part II")
                film("The Godfather Part III", 1990, "The Godfather: Part III", "The Godfather Coda: The Death of Michael Corleone")
            },
            saga("dune", "Dune", 0xFFE0A458) {
                film("Dune", 2021, "Dune: Part One"); film("Dune: Part Two", 2024)
                finale("Dune: Part Three", "2026-12-18")
            },
            saga("terminator", "Terminator", 0xFFB71C1C) {
                terms("Terminator")
                film("The Terminator", 1984); film("Terminator 2: Judgment Day", 1991); film("Terminator 3: Rise of the Machines", 2003)
                film("Terminator Salvation", 2009); film("Terminator Genisys", 2015); film("Terminator: Dark Fate", 2019)
            },
            saga("star-trek", "Star Trek: Kelvin Timeline", 0xFF42A5F5) {
                terms("Star Trek")
                film("Star Trek", 2009); film("Star Trek Into Darkness", 2013); film("Star Trek Beyond", 2016)
            },
        )
    }

    fun byId(id: String, from: List<Saga> = all): Saga? = from.firstOrNull { it.id == id }
}
