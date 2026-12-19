package app.aurora.silo.discover

import app.aurora.silo.Catalog
import app.aurora.silo.CatalogQuery
import app.aurora.silo.Item
import app.aurora.silo.QueryRule
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Directors as roads: each one's feature films in the order they came out, a decade to a
 * chapter. The same road a saga draws, so a profile sees how much of a film-maker's work it
 * has watched, what comes next and which films the server still lacks.
 */
object Directors {
    class Builder internal constructor(private val inner: Sagas.SagaBuilder) {
        private var named = false
        internal var credits: List<String> = emptyList()
        /** Other names the server may credit: each of a pair, or another spelling. */
        fun credit(vararg names: String) { credits = names.toList() }
        /** Names the chapter the next films fall under. Without one, each decade is a chapter. */
        fun era(name: String) { named = true; inner.chapter(name) }
        fun film(title: String, year: Int, vararg alt: String) {
            if (!named) inner.chapter("${year / 10 * 10}s")
            inner.film(title, year, *alt)
        }
        fun show(title: String, year: Int, vararg alt: String) {
            if (!named) inner.chapter("${year / 10 * 10}s")
            inner.show(title, year, *alt)
        }
        fun next(title: String, date: String) = inner.finale(title, date)
    }

    /** One director: [id] always starts "dir-", so a road's link says which table it is from. */
    fun director(id: String, name: String, accent: Long, f: Builder.() -> Unit): Saga = person("dir-$id", name, accent, actor = false, f)

    /** One person's road: a director's films, or with [actor] the films one actor is in. */
    internal fun person(id: String, name: String, accent: Long, actor: Boolean, f: Builder.() -> Unit): Saga {
        val b = Sagas.SagaBuilder(id, name, accent)
        val d = Builder(b).apply(f)
        return Saga(b.id, b.name, b.accent, b.titles.toList(), finale = b.finale, director = !actor, credits = d.credits, actor = actor)
    }

    fun isDirector(id: String) = id.startsWith("dir-")

    /** Every name [d] is credited under. */
    fun names(d: Saga): List<String> = (listOf(d.name) + d.credits).distinct()

    /** The director whose table holds a credit spelled [name], or null. */
    fun byName(name: String, from: List<Saga> = all): Saga? {
        val want = Sagas.norm(name)
        return from.firstOrNull { d -> names(d).any { Sagas.norm(it) == want } }
    }

    /** The question that finds every film the server credits to [d]: as director, or for an actor's road as cast. */
    fun credited(d: Saga): CatalogQuery = CatalogQuery(
        type = "movie", anyOf = listOf(names(d).map { QueryRule(if (d.actor) "actor" else "director", "is", JsonPrimitive(it)) }),
        sort = "release_date", desc = false, limit = 200, skipTotal = true,
    )

    /**
     * [road] with the films the server credits to its director and the table does not list:
     * a documentary, a short, a film newer than the table. Each joins the road at its year,
     * under the chapter of the stop before it. Films under 40 minutes are left out.
     */
    fun withCredited(road: SagaRoad, credited: List<Item>): SagaRoad {
        val have = road.stops.mapNotNull { it.item?.id }.toSet()
        val extra = credited.filter { it.id !in have && !it.isSeries && (it.runtime ?: 90) >= 40 }
            .distinctBy { it.id }
            .filter { e -> road.stops.none { s -> s.title.names.any { Sagas.norm(it) == Sagas.norm(e.title) } && s.item == null && kotlin.math.abs(s.title.year - (yearOf(e) ?: s.title.year)) <= 1 } }
        if (extra.isEmpty()) return road
        val stops = road.stops.toMutableList()
        for (e in extra.sortedBy { yearOf(it) ?: Int.MAX_VALUE }) {
            val year = yearOf(e) ?: stops.lastOrNull()?.title?.year ?: 0
            val at = stops.indexOfLast { it.title.year <= year } + 1
            val chapter = stops.getOrNull(at - 1)?.title?.chapter ?: stops.firstOrNull()?.title?.chapter ?: ""
            stops.add(at, SagaStop(SagaTitle(e.title, year, false, chapter), e))
        }
        return road.copy(stops = stops)
    }

    private fun yearOf(i: Item): Int? = i.year ?: (i.releaseDate ?: i.firstAirDate)?.take(4)?.toIntOrNull()

    /**
     * One director's road, asked of the server now: the table's films by title, then whatever
     * else the server credits to them. A server that cannot answer by director still shows the table's films.
     */
    suspend fun road(catalog: Catalog, d: Saga): SagaRoad {
        val base = Sagas.road(catalog, d)
        val more = runCatching { catalog.query(credited(d)).items }.getOrDefault(emptyList())
        return withCredited(base, more)
    }

    /**
     * Every director the server holds at least [min] films of, in the order of [Sagas.ordered].
     * Four questions run at a time. A director whose question fails is left out.
     */
    suspend fun roads(catalog: Catalog, min: Int = 2): List<SagaRoad> = coroutineScope {
        val gate = Semaphore(4)
        val all = catalog.directors().map { d -> async { gate.withPermit { runCatching { Sagas.road(catalog, d) }.getOrNull() } } }.awaitAll()
        Sagas.ordered(all.filterNotNull().filter { it.owned >= min })
    }

    val all: List<Saga> by lazy {
        listOf(
            director("scorsese", "Martin Scorsese", 0xFFC62828) {
                era("New York beginnings")
                film("Who's That Knocking at My Door", 1967); film("Boxcar Bertha", 1972); film("Mean Streets", 1973)
                film("Alice Doesn't Live Here Anymore", 1974); film("Taxi Driver", 1976); film("New York, New York", 1977)
                era("The eighties")
                film("Raging Bull", 1980); film("The King of Comedy", 1982); film("After Hours", 1985); film("The Color of Money", 1986)
                film("The Last Temptation of Christ", 1988)
                era("The nineties")
                film("Goodfellas", 1990); film("Cape Fear", 1991); film("The Age of Innocence", 1993); film("Casino", 1995)
                film("Kundun", 1997); film("Bringing Out the Dead", 1999)
                era("The DiCaprio years")
                film("Gangs of New York", 2002); film("The Aviator", 2004); film("The Departed", 2006); film("Shutter Island", 2010)
                film("Hugo", 2011); film("The Wolf of Wall Street", 2013)
                era("Late works")
                film("Silence", 2016); film("The Irishman", 2019); film("Killers of the Flower Moon", 2023)
            },
            director("tarantino", "Quentin Tarantino", 0xFFFFC107) {
                era("The nineties")
                film("Reservoir Dogs", 1992); film("Pulp Fiction", 1994); film("Jackie Brown", 1997)
                era("Revenge")
                film("Kill Bill: Vol. 1", 2003, "Kill Bill: Volume 1"); film("Kill Bill: Vol. 2", 2004, "Kill Bill: Volume 2"); film("Death Proof", 2007)
                era("History rewritten")
                film("Inglourious Basterds", 2009); film("Django Unchained", 2012); film("The Hateful Eight", 2015)
                film("Once Upon a Time... in Hollywood", 2019, "Once Upon a Time in Hollywood")
            },
            director("nolan", "Christopher Nolan", 0xFF5C6BC0) {
                film("Following", 1998); film("Memento", 2000); film("Insomnia", 2002); film("Batman Begins", 2005); film("The Prestige", 2006)
                film("The Dark Knight", 2008); film("Inception", 2010); film("The Dark Knight Rises", 2012); film("Interstellar", 2014)
                film("Dunkirk", 2017); film("Tenet", 2020); film("Oppenheimer", 2023); film("The Odyssey", 2026)
            },
            director("spielberg", "Steven Spielberg", 0xFF42A5F5) {
                era("The seventies")
                film("Duel", 1971); film("The Sugarland Express", 1974); film("Jaws", 1975); film("Close Encounters of the Third Kind", 1977); film("1941", 1979)
                era("The eighties")
                film("Raiders of the Lost Ark", 1981, "Indiana Jones and the Raiders of the Lost Ark"); film("E.T. the Extra-Terrestrial", 1982)
                film("Indiana Jones and the Temple of Doom", 1984); film("The Color Purple", 1985); film("Empire of the Sun", 1987)
                film("Indiana Jones and the Last Crusade", 1989); film("Always", 1989)
                era("The nineties")
                film("Hook", 1991); film("Jurassic Park", 1993); film("Schindler's List", 1993); film("The Lost World: Jurassic Park", 1997)
                film("Amistad", 1997); film("Saving Private Ryan", 1998)
                era("The 2000s")
                film("A.I. Artificial Intelligence", 2001); film("Minority Report", 2002); film("Catch Me If You Can", 2002); film("The Terminal", 2004)
                film("War of the Worlds", 2005); film("Munich", 2005); film("Indiana Jones and the Kingdom of the Crystal Skull", 2008)
                era("Later films")
                film("The Adventures of Tintin", 2011, "The Adventures of Tintin: The Secret of the Unicorn"); film("War Horse", 2011); film("Lincoln", 2012)
                film("Bridge of Spies", 2015); film("The BFG", 2016); film("The Post", 2017); film("Ready Player One", 2018)
                film("West Side Story", 2021); film("The Fabelmans", 2022)
            },
            director("kubrick", "Stanley Kubrick", 0xFFE0E0E0) {
                film("Fear and Desire", 1953); film("Killer's Kiss", 1955); film("The Killing", 1956); film("Paths of Glory", 1957)
                film("Spartacus", 1960); film("Lolita", 1962)
                film("Dr. Strangelove or: How I Learned to Stop Worrying and Love the Bomb", 1964, "Dr. Strangelove")
                film("2001: A Space Odyssey", 1968); film("A Clockwork Orange", 1971); film("Barry Lyndon", 1975); film("The Shining", 1980)
                film("Full Metal Jacket", 1987); film("Eyes Wide Shut", 1999)
            },
            director("hitchcock", "Alfred Hitchcock", 0xFF90A4AE) {
                era("The British films")
                film("The 39 Steps", 1935); film("The Lady Vanishes", 1938)
                era("Hollywood, the forties")
                film("Rebecca", 1940); film("Foreign Correspondent", 1940); film("Suspicion", 1941); film("Shadow of a Doubt", 1943)
                film("Lifeboat", 1944); film("Spellbound", 1945); film("Notorious", 1946); film("Rope", 1948)
                era("The golden run")
                film("Strangers on a Train", 1951); film("Dial M for Murder", 1954); film("Rear Window", 1954); film("To Catch a Thief", 1955)
                film("The Trouble with Harry", 1955); film("The Man Who Knew Too Much", 1956); film("The Wrong Man", 1956); film("Vertigo", 1958)
                film("North by Northwest", 1959); film("Psycho", 1960); film("The Birds", 1963)
                era("Late films")
                film("Marnie", 1964); film("Torn Curtain", 1966); film("Topaz", 1969); film("Frenzy", 1972); film("Family Plot", 1976)
            },
            director("coen", "The Coen Brothers", 0xFF8D6E63) {
                credit("Joel Coen", "Ethan Coen")
                film("Blood Simple", 1984); film("Raising Arizona", 1987); film("Miller's Crossing", 1990); film("Barton Fink", 1991)
                film("The Hudsucker Proxy", 1994); film("Fargo", 1996); film("The Big Lebowski", 1998); film("O Brother, Where Art Thou?", 2000)
                film("The Man Who Wasn't There", 2001); film("Intolerable Cruelty", 2003); film("The Ladykillers", 2004)
                film("No Country for Old Men", 2007); film("Burn After Reading", 2008); film("A Serious Man", 2009); film("True Grit", 2010)
                film("Inside Llewyn Davis", 2013); film("Hail, Caesar!", 2016); film("The Ballad of Buster Scruggs", 2018)
            },
            director("fincher", "David Fincher", 0xFF78909C) {
                film("Alien³", 1992, "Alien 3"); film("Se7en", 1995, "Seven"); film("The Game", 1997); film("Fight Club", 1999)
                film("Panic Room", 2002); film("Zodiac", 2007); film("The Curious Case of Benjamin Button", 2008); film("The Social Network", 2010)
                film("The Girl with the Dragon Tattoo", 2011); film("Gone Girl", 2014); film("Mank", 2020); film("The Killer", 2023)
            },
            director("villeneuve", "Denis Villeneuve", 0xFFE0A458) {
                era("Québec")
                film("August 32nd on Earth", 1998); film("Maelström", 2000, "Maelstrom"); film("Polytechnique", 2009); film("Incendies", 2010)
                era("Thrillers")
                film("Prisoners", 2013); film("Enemy", 2013); film("Sicario", 2015)
                era("Science fiction")
                film("Arrival", 2016); film("Blade Runner 2049", 2017); film("Dune", 2021, "Dune: Part One"); film("Dune: Part Two", 2024)
                next("Dune: Part Three", "2026-12-18")
            },
            director("pta", "Paul Thomas Anderson", 0xFFFF8A65) {
                credit("P.T. Anderson")
                film("Hard Eight", 1996, "Sydney"); film("Boogie Nights", 1997); film("Magnolia", 1999); film("Punch-Drunk Love", 2002)
                film("There Will Be Blood", 2007); film("The Master", 2012); film("Inherent Vice", 2014); film("Phantom Thread", 2017)
                film("Licorice Pizza", 2021); film("One Battle After Another", 2025)
            },
            director("wes-anderson", "Wes Anderson", 0xFFF48FB1) {
                film("Bottle Rocket", 1996); film("Rushmore", 1998); film("The Royal Tenenbaums", 2001); film("The Life Aquatic with Steve Zissou", 2004)
                film("The Darjeeling Limited", 2007); film("Fantastic Mr. Fox", 2009); film("Moonrise Kingdom", 2012)
                film("The Grand Budapest Hotel", 2014); film("Isle of Dogs", 2018); film("The French Dispatch", 2021)
                film("Asteroid City", 2023); film("The Phoenician Scheme", 2025)
            },
            director("ridley-scott", "Ridley Scott", 0xFF26A69A) {
                film("The Duellists", 1977); film("Alien", 1979); film("Blade Runner", 1982); film("Legend", 1985)
                film("Someone to Watch Over Me", 1987); film("Black Rain", 1989); film("Thelma & Louise", 1991)
                film("1492: Conquest of Paradise", 1992); film("White Squall", 1996); film("G.I. Jane", 1997); film("Gladiator", 2000)
                film("Hannibal", 2001); film("Black Hawk Down", 2001); film("Matchstick Men", 2003); film("Kingdom of Heaven", 2005)
                film("A Good Year", 2006); film("American Gangster", 2007); film("Body of Lies", 2008); film("Robin Hood", 2010)
                film("Prometheus", 2012); film("The Counselor", 2013, "The Counsellor"); film("Exodus: Gods and Kings", 2014); film("The Martian", 2015)
                film("Alien: Covenant", 2017); film("All the Money in the World", 2017); film("The Last Duel", 2021)
                film("House of Gucci", 2021); film("Napoleon", 2023); film("Gladiator II", 2024, "Gladiator 2")
            },
            director("cameron", "James Cameron", 0xFF29B6F6) {
                film("The Terminator", 1984); film("Aliens", 1986); film("The Abyss", 1989); film("Terminator 2: Judgment Day", 1991)
                film("True Lies", 1994); film("Titanic", 1997); film("Avatar", 2009); film("Avatar: The Way of Water", 2022)
                film("Avatar: Fire and Ash", 2025)
            },
            director("coppola", "Francis Ford Coppola", 0xFFA1887F) {
                film("The Rain People", 1969); film("The Godfather", 1972); film("The Conversation", 1974)
                film("The Godfather Part II", 1974, "The Godfather: Part II"); film("Apocalypse Now", 1979); film("One from the Heart", 1982)
                film("The Outsiders", 1983); film("Rumble Fish", 1983); film("The Cotton Club", 1984); film("Peggy Sue Got Married", 1986)
                film("Tucker: The Man and His Dream", 1988)
                film("The Godfather Part III", 1990, "The Godfather: Part III", "The Godfather Coda: The Death of Michael Corleone")
                film("Bram Stoker's Dracula", 1992, "Dracula"); film("Jack", 1996); film("The Rainmaker", 1997); film("Megalopolis", 2024)
            },
            director("lynch", "David Lynch", 0xFFAD1457) {
                film("Eraserhead", 1977); film("The Elephant Man", 1980); film("Dune", 1984); film("Blue Velvet", 1986); film("Wild at Heart", 1990)
                show("Twin Peaks", 1990); film("Twin Peaks: Fire Walk with Me", 1992); film("Lost Highway", 1997); film("The Straight Story", 1999)
                film("Mulholland Drive", 2001, "Mulholland Dr."); film("Inland Empire", 2006)
            },
            director("burton", "Tim Burton", 0xFF7E57C2) {
                film("Pee-wee's Big Adventure", 1985); film("Beetlejuice", 1988); film("Batman", 1989); film("Edward Scissorhands", 1990)
                film("Batman Returns", 1992); film("Ed Wood", 1994); film("Mars Attacks!", 1996); film("Sleepy Hollow", 1999)
                film("Planet of the Apes", 2001); film("Big Fish", 2003); film("Charlie and the Chocolate Factory", 2005)
                film("Corpse Bride", 2005, "Tim Burton's Corpse Bride"); film("Sweeney Todd: The Demon Barber of Fleet Street", 2007)
                film("Alice in Wonderland", 2010); film("Dark Shadows", 2012); film("Frankenweenie", 2012); film("Big Eyes", 2014)
                film("Miss Peregrine's Home for Peculiar Children", 2016); film("Dumbo", 2019); film("Beetlejuice Beetlejuice", 2024)
            },
            director("jackson", "Peter Jackson", 0xFFC8A951) {
                film("Bad Taste", 1987); film("Braindead", 1992, "Dead Alive"); film("Heavenly Creatures", 1994); film("The Frighteners", 1996)
                film("The Lord of the Rings: The Fellowship of the Ring", 2001); film("The Lord of the Rings: The Two Towers", 2002)
                film("The Lord of the Rings: The Return of the King", 2003); film("King Kong", 2005); film("The Lovely Bones", 2009)
                film("The Hobbit: An Unexpected Journey", 2012); film("The Hobbit: The Desolation of Smaug", 2013)
                film("The Hobbit: The Battle of the Five Armies", 2014); film("They Shall Not Grow Old", 2018)
            },
            director("eastwood", "Clint Eastwood", 0xFFBCAAA4) {
                film("Play Misty for Me", 1971); film("High Plains Drifter", 1973); film("The Outlaw Josey Wales", 1976); film("Pale Rider", 1985)
                film("Unforgiven", 1992); film("A Perfect World", 1993); film("The Bridges of Madison County", 1995); film("Mystic River", 2003)
                film("Million Dollar Baby", 2004); film("Flags of Our Fathers", 2006); film("Letters from Iwo Jima", 2006); film("Changeling", 2008)
                film("Gran Torino", 2008); film("Invictus", 2009); film("American Sniper", 2014); film("Sully", 2016, "Sully: Miracle on the Hudson")
                film("The Mule", 2018); film("Richard Jewell", 2019); film("Cry Macho", 2021); film("Juror #2", 2024)
            },
            director("mann", "Michael Mann", 0xFF4FC3F7) {
                film("Thief", 1981); film("The Keep", 1983); film("Manhunter", 1986); film("The Last of the Mohicans", 1992); film("Heat", 1995)
                film("The Insider", 1999); film("Ali", 2001); film("Collateral", 2004); film("Miami Vice", 2006); film("Public Enemies", 2009)
                film("Blackhat", 2015); film("Ferrari", 2023)
            },
            director("boyle", "Danny Boyle", 0xFFFF7043) {
                film("Shallow Grave", 1994); film("Trainspotting", 1996); film("A Life Less Ordinary", 1997); film("The Beach", 2000)
                film("28 Days Later", 2002, "28 Days Later..."); film("Millions", 2004); film("Sunshine", 2007); film("Slumdog Millionaire", 2008)
                film("127 Hours", 2010); film("Trance", 2013); film("Steve Jobs", 2015); film("T2 Trainspotting", 2017); film("Yesterday", 2019)
                film("28 Years Later", 2025)
            },
            director("wright", "Edgar Wright", 0xFFEF5350) {
                film("Shaun of the Dead", 2004); film("Hot Fuzz", 2007); film("Scott Pilgrim vs. the World", 2010); film("The World's End", 2013)
                film("Baby Driver", 2017); film("Last Night in Soho", 2021); film("The Running Man", 2025)
            },
            director("ritchie", "Guy Ritchie", 0xFF9E9D24) {
                film("Lock, Stock and Two Smoking Barrels", 1998); film("Snatch", 2000); film("Revolver", 2005); film("RocknRolla", 2008)
                film("Sherlock Holmes", 2009); film("Sherlock Holmes: A Game of Shadows", 2011); film("The Man from U.N.C.L.E.", 2015)
                film("King Arthur: Legend of the Sword", 2017); film("Aladdin", 2019); film("The Gentlemen", 2019); film("Wrath of Man", 2021)
                film("Operation Fortune: Ruse de Guerre", 2023); film("The Covenant", 2023, "Guy Ritchie's The Covenant")
                film("The Ministry of Ungentlemanly Warfare", 2024)
            },
            director("mendes", "Sam Mendes", 0xFF8BC34A) {
                film("American Beauty", 1999); film("Road to Perdition", 2002); film("Jarhead", 2005); film("Revolutionary Road", 2008)
                film("Away We Go", 2009); film("Skyfall", 2012); film("Spectre", 2015); film("1917", 2019); film("Empire of Light", 2022)
            },
            director("mcdonagh", "Martin McDonagh", 0xFF66BB6A) {
                film("In Bruges", 2008); film("Seven Psychopaths", 2012); film("Three Billboards Outside Ebbing, Missouri", 2017)
                film("The Banshees of Inisherin", 2022)
            },
            director("sheridan", "Jim Sheridan", 0xFF43A047) {
                film("My Left Foot", 1989, "My Left Foot: The Story of Christy Brown"); film("The Field", 1990); film("In the Name of the Father", 1993)
                film("The Boxer", 1997); film("In America", 2002); film("Brothers", 2009)
            },
            director("jordan", "Neil Jordan", 0xFF00897B) {
                film("The Company of Wolves", 1984); film("Mona Lisa", 1986); film("The Crying Game", 1992); film("Interview with the Vampire", 1994)
                film("Michael Collins", 1996); film("The Butcher Boy", 1997); film("The End of the Affair", 1999); film("Breakfast on Pluto", 2005)
                film("Byzantium", 2012)
            },
            director("abrahamson", "Lenny Abrahamson", 0xFF26C6DA) {
                film("Adam & Paul", 2004); film("Garage", 2007); film("What Richard Did", 2012); film("Frank", 2014); film("Room", 2015)
                film("The Little Stranger", 2018)
            },
            director("carney", "John Carney", 0xFFFFB74D) {
                film("Once", 2007); film("Begin Again", 2013); film("Sing Street", 2016); film("Flora and Son", 2023)
            },
            director("bigelow", "Kathryn Bigelow", 0xFFEF6C00) {
                film("Near Dark", 1987); film("Blue Steel", 1990); film("Point Break", 1991); film("Strange Days", 1995)
                film("K-19: The Widowmaker", 2002); film("The Hurt Locker", 2008); film("Zero Dark Thirty", 2012); film("Detroit", 2017)
                film("A House of Dynamite", 2025)
            },
            director("gerwig", "Greta Gerwig", 0xFFEC407A) { film("Lady Bird", 2017); film("Little Women", 2019); film("Barbie", 2023) },
            director("sofia-coppola", "Sofia Coppola", 0xFFF8BBD0) {
                film("The Virgin Suicides", 1999); film("Lost in Translation", 2003); film("Marie Antoinette", 2006); film("Somewhere", 2010)
                film("The Bling Ring", 2013); film("The Beguiled", 2017); film("On the Rocks", 2020); film("Priscilla", 2023)
            },
            director("lanthimos", "Yorgos Lanthimos", 0xFFB39DDB) {
                film("Dogtooth", 2009); film("Alps", 2011); film("The Lobster", 2015); film("The Killing of a Sacred Deer", 2017)
                film("The Favourite", 2018); film("Poor Things", 2023); film("Kinds of Kindness", 2024); film("Bugonia", 2025)
            },
            director("peele", "Jordan Peele", 0xFF5E35B1) { film("Get Out", 2017); film("Us", 2019); film("Nope", 2022) },
            director("aster", "Ari Aster", 0xFFFFD54F) { film("Hereditary", 2018); film("Midsommar", 2019); film("Beau Is Afraid", 2023); film("Eddington", 2025) },
            director("eggers", "Robert Eggers", 0xFF9E9E9E) {
                film("The Witch", 2015, "The VVitch", "The VVitch: A New-England Folktale"); film("The Lighthouse", 2019); film("The Northman", 2022)
                film("Nosferatu", 2024)
                next("Werwulf", "2026-12-25")
            },
            director("coogler", "Ryan Coogler", 0xFF7B1FA2) {
                film("Fruitvale Station", 2013); film("Creed", 2015); film("Black Panther", 2018); film("Black Panther: Wakanda Forever", 2022)
                film("Sinners", 2025)
            },
            director("chazelle", "Damien Chazelle", 0xFF5C6BC0) { film("Whiplash", 2014); film("La La Land", 2016); film("First Man", 2018); film("Babylon", 2022) },
            director("johnson", "Rian Johnson", 0xFFFFA726) {
                film("Brick", 2005); film("The Brothers Bloom", 2008); film("Looper", 2012)
                film("Star Wars: The Last Jedi", 2017, "Star Wars: Episode VIII - The Last Jedi"); film("Knives Out", 2019)
                film("Glass Onion: A Knives Out Mystery", 2022, "Glass Onion"); film("Wake Up Dead Man: A Knives Out Mystery", 2025, "Wake Up Dead Man")
            },
            director("waititi", "Taika Waititi", 0xFF4DB6AC) {
                film("Eagle vs Shark", 2007); film("Boy", 2010); film("What We Do in the Shadows", 2014); film("Hunt for the Wilderpeople", 2016)
                film("Thor: Ragnarok", 2017); film("Jojo Rabbit", 2019); film("Thor: Love and Thunder", 2022); film("Next Goal Wins", 2023)
            },
            director("del-toro", "Guillermo del Toro", 0xFFD4AF37) {
                film("Cronos", 1993); film("Mimic", 1997); film("The Devil's Backbone", 2001); film("Blade II", 2002); film("Hellboy", 2004)
                film("Pan's Labyrinth", 2006); film("Hellboy II: The Golden Army", 2008); film("Pacific Rim", 2013); film("Crimson Peak", 2015)
                film("The Shape of Water", 2017); film("Nightmare Alley", 2021); film("Guillermo del Toro's Pinocchio", 2022); film("Frankenstein", 2025)
            },
            director("cuaron", "Alfonso Cuarón", 0xFF80CBC4) {
                credit("Alfonso Cuaron")
                film("A Little Princess", 1995); film("Great Expectations", 1998); film("Y tu mamá también", 2001, "Y Tu Mama Tambien", "And Your Mother Too")
                film("Harry Potter and the Prisoner of Azkaban", 2004); film("Children of Men", 2006); film("Gravity", 2013); film("Roma", 2018)
            },
            director("bong", "Bong Joon-ho", 0xFF81C784) {
                credit("Bong Joon Ho")
                film("Barking Dogs Never Bite", 2000); film("Memories of Murder", 2003); film("The Host", 2006); film("Mother", 2009)
                film("Snowpiercer", 2013); film("Okja", 2017); film("Parasite", 2019); film("Mickey 17", 2025)
            },
            director("park", "Park Chan-wook", 0xFFE57373) {
                credit("Park Chan Wook")
                film("Joint Security Area", 2000, "JSA"); film("Sympathy for Mr. Vengeance", 2002); film("Oldboy", 2003)
                film("Lady Vengeance", 2005, "Sympathy for Lady Vengeance"); film("Thirst", 2009); film("Stoker", 2013); film("The Handmaiden", 2016)
                film("Decision to Leave", 2022); film("No Other Choice", 2025)
            },
            director("miyazaki", "Hayao Miyazaki", 0xFF4FC3F7) {
                film("The Castle of Cagliostro", 1979, "Lupin the Third: The Castle of Cagliostro", "Lupin III: The Castle of Cagliostro")
                film("Nausicaä of the Valley of the Wind", 1984, "Nausicaa of the Valley of the Wind"); film("Castle in the Sky", 1986, "Laputa: Castle in the Sky")
                film("My Neighbor Totoro", 1988, "My Neighbour Totoro"); film("Kiki's Delivery Service", 1989); film("Porco Rosso", 1992)
                film("Princess Mononoke", 1997); film("Spirited Away", 2001); film("Howl's Moving Castle", 2004)
                film("Ponyo", 2008, "Ponyo on the Cliff by the Sea"); film("The Wind Rises", 2013); film("The Boy and the Heron", 2023)
            },
            director("kurosawa", "Akira Kurosawa", 0xFFCFD8DC) {
                film("Rashomon", 1950); film("Ikiru", 1952); film("Seven Samurai", 1954); film("Throne of Blood", 1957)
                film("The Hidden Fortress", 1958); film("Yojimbo", 1961); film("Sanjuro", 1962); film("High and Low", 1963); film("Red Beard", 1965)
                film("Dersu Uzala", 1975); film("Kagemusha", 1980); film("Ran", 1985); film("Dreams", 1990, "Akira Kurosawa's Dreams")
            },
            director("leone", "Sergio Leone", 0xFFD7A86E) {
                film("A Fistful of Dollars", 1964); film("For a Few Dollars More", 1965); film("The Good, the Bad and the Ugly", 1966)
                film("Once Upon a Time in the West", 1968); film("Duck, You Sucker!", 1971, "A Fistful of Dynamite"); film("Once Upon a Time in America", 1984)
            },
            director("carpenter", "John Carpenter", 0xFFFF5722) {
                film("Dark Star", 1974); film("Assault on Precinct 13", 1976); film("Halloween", 1978); film("The Fog", 1980)
                film("Escape from New York", 1981); film("The Thing", 1982); film("Christine", 1983); film("Starman", 1984)
                film("Big Trouble in Little China", 1986); film("Prince of Darkness", 1987); film("They Live", 1988); film("In the Mouth of Madness", 1994)
            },
            director("zemeckis", "Robert Zemeckis", 0xFFFF7043) {
                film("Romancing the Stone", 1984); film("Back to the Future", 1985); film("Who Framed Roger Rabbit", 1988)
                film("Back to the Future Part II", 1989); film("Back to the Future Part III", 1990); film("Death Becomes Her", 1992)
                film("Forrest Gump", 1994); film("Contact", 1997); film("What Lies Beneath", 2000); film("Cast Away", 2000)
                film("The Polar Express", 2004); film("Beowulf", 2007); film("A Christmas Carol", 2009); film("Flight", 2012); film("The Walk", 2015)
                film("Allied", 2016); film("Welcome to Marwen", 2018); film("The Witches", 2020); film("Pinocchio", 2022); film("Here", 2024)
            },
            director("soderbergh", "Steven Soderbergh", 0xFF64B5F6) {
                film("Sex, Lies, and Videotape", 1989); film("Out of Sight", 1998); film("Erin Brockovich", 2000); film("Traffic", 2000)
                film("Ocean's Eleven", 2001); film("Solaris", 2002); film("Ocean's Twelve", 2004); film("Ocean's Thirteen", 2007)
                film("The Informant!", 2009); film("Contagion", 2011); film("Magic Mike", 2012); film("Side Effects", 2013)
                film("Logan Lucky", 2017); film("Black Bag", 2025)
            },
            director("miller", "George Miller", 0xFFFFB300) {
                film("Mad Max", 1979); film("Mad Max 2", 1981, "The Road Warrior", "Mad Max 2: The Road Warrior"); film("Mad Max Beyond Thunderdome", 1985)
                film("The Witches of Eastwick", 1987); film("Lorenzo's Oil", 1992); film("Babe: Pig in the City", 1998); film("Happy Feet", 2006)
                film("Happy Feet Two", 2011); film("Mad Max: Fury Road", 2015); film("Three Thousand Years of Longing", 2022)
                film("Furiosa: A Mad Max Saga", 2024)
            },
            director("snyder", "Zack Snyder", 0xFF8E24AA) {
                film("Dawn of the Dead", 2004); film("300", 2007); film("Watchmen", 2009); film("Sucker Punch", 2011); film("Man of Steel", 2013)
                film("Batman v Superman: Dawn of Justice", 2016); film("Zack Snyder's Justice League", 2021); film("Army of the Dead", 2021)
            },
            director("linklater", "Richard Linklater", 0xFFFFCC80) {
                film("Slacker", 1991); film("Dazed and Confused", 1993); film("Before Sunrise", 1995); film("School of Rock", 2003, "The School of Rock")
                film("Before Sunset", 2004); film("A Scanner Darkly", 2006); film("Before Midnight", 2013); film("Boyhood", 2014)
                film("Everybody Wants Some!!", 2016); film("Hit Man", 2024)
            },
            director("wong", "Wong Kar-wai", 0xFFE53935) {
                credit("Wong Kar Wai", "Kar-Wai Wong")
                film("Days of Being Wild", 1990); film("Chungking Express", 1994); film("Fallen Angels", 1995); film("Happy Together", 1997)
                film("In the Mood for Love", 2000); film("2046", 2004); film("The Grandmaster", 2013)
            },
            director("lee", "Spike Lee", 0xFFFDD835) {
                film("She's Gotta Have It", 1986); film("Do the Right Thing", 1989); film("Mo' Better Blues", 1990); film("Jungle Fever", 1991)
                film("Malcolm X", 1992); film("Crooklyn", 1994); film("Clockers", 1995); film("He Got Game", 1998); film("25th Hour", 2002)
                film("Inside Man", 2006); film("BlacKkKlansman", 2018); film("Da 5 Bloods", 2020); film("Highest 2 Lowest", 2025)
            },
            director("bird", "Brad Bird", 0xFFE64A19) {
                film("The Iron Giant", 1999); film("The Incredibles", 2004); film("Ratatouille", 2007); film("Mission: Impossible - Ghost Protocol", 2011)
                film("Tomorrowland", 2015, "Tomorrowland: A World Beyond"); film("Incredibles 2", 2018, "The Incredibles 2")
            },
            director("docter", "Pete Docter", 0xFF29B6F6) { film("Monsters, Inc.", 2001); film("Up", 2009); film("Inside Out", 2015); film("Soul", 2020) },
            director("wachowski", "The Wachowskis", 0xFF00C853) {
                credit("Lana Wachowski", "Lilly Wachowski")
                film("Bound", 1996); film("The Matrix", 1999); film("The Matrix Reloaded", 2003); film("The Matrix Revolutions", 2003)
                film("Speed Racer", 2008); film("Cloud Atlas", 2012); film("Jupiter Ascending", 2015)
            },
            director("russo", "The Russo Brothers", 0xFFE62429) {
                credit("Anthony Russo", "Joe Russo")
                film("Captain America: The Winter Soldier", 2014); film("Captain America: Civil War", 2016); film("Avengers: Infinity War", 2018)
                film("Avengers: Endgame", 2019); film("Cherry", 2021); film("The Gray Man", 2022); film("The Electric State", 2025)
                next("Avengers: Doomsday", "2026-12-18")
            },
        )
    }

    fun byId(id: String, from: List<Saga> = all): Saga? = from.firstOrNull { it.id == id }
}
