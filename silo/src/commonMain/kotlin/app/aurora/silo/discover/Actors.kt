package app.aurora.silo.discover

import app.aurora.silo.Catalog
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Actors as roads, the way [Directors] draws film-makers: the films each is known for, a decade
 * to a chapter, then every other film the server credits them in. The table is no full career.
 * It is the films a viewer would name, so the road shows what the server lacks of those.
 * Every title and year was checked against TMDB's credits for the actor.
 */
object Actors {
    /** One actor: [id] always starts "act-", so a road's link says which table it is from. */
    fun actor(id: String, name: String, accent: Long, f: Directors.Builder.() -> Unit): Saga = Directors.person("act-$id", name, accent, actor = true, f)

    fun isActor(id: String) = id.startsWith("act-")

    /** The actor whose table holds a credit spelled [name], or null. */
    fun byName(name: String, from: List<Saga> = all): Saga? = Directors.byName(name, from)

    /**
     * Every actor the server holds at least [min] of the table's films of, in the order of [Sagas.ordered].
     * Four questions run at a time. An actor whose question fails is left out.
     */
    suspend fun roads(catalog: Catalog, min: Int = 2): List<SagaRoad> = coroutineScope {
        val gate = Semaphore(4)
        val all = catalog.actors().map { a -> async { gate.withPermit { runCatching { Sagas.road(catalog, a) }.getOrNull() } } }.awaitAll()
        Sagas.ordered(all.filterNotNull().filter { it.owned >= min })
    }

    /** One actor's road: the table's films by title, then whatever else the server's cast lists hold. */
    suspend fun road(catalog: Catalog, a: Saga): SagaRoad = Directors.road(catalog, a)

    fun byId(id: String, from: List<Saga> = all): Saga? = from.firstOrNull { it.id == id }

    val all: List<Saga> by lazy {
        listOf(
            actor("deniro", "Robert De Niro", 0xFFC62828) {
                film("Mean Streets", 1973); film("The Godfather Part II", 1974, "The Godfather: Part II"); film("Taxi Driver", 1976); film("The Deer Hunter", 1978)
                film("Raging Bull", 1980); film("The King of Comedy", 1982); film("Once Upon a Time in America", 1984); film("The Untouchables", 1987)
                film("Midnight Run", 1988); film("Goodfellas", 1990, "GoodFellas"); film("Awakenings", 1990); film("Cape Fear", 1991); film("A Bronx Tale", 1993)
                film("Heat", 1995); film("Casino", 1995); film("Jackie Brown", 1997); film("Ronin", 1998); film("Analyze This", 1999); film("Meet the Parents", 2000)
                film("Silver Linings Playbook", 2012); film("The Intern", 2015); film("Joker", 2019); film("The Irishman", 2019)
                film("Killers of the Flower Moon", 2023)
            },
            actor("pacino", "Al Pacino", 0xFFFFB300) {
                film("The Panic in Needle Park", 1971); film("The Godfather", 1972); film("Serpico", 1973)
                film("The Godfather Part II", 1974, "The Godfather: Part II"); film("Dog Day Afternoon", 1975)
                film("...And Justice for All", 1979, "And Justice for All"); film("Scarface", 1983); film("Sea of Love", 1989)
                film("The Godfather Part III", 1990, "The Godfather: Part III", "The Godfather Coda: The Death of Michael Corleone")
                film("Glengarry Glen Ross", 1992); film("Scent of a Woman", 1992); film("Carlito's Way", 1993); film("Heat", 1995); film("Donnie Brasco", 1997)
                film("The Devil's Advocate", 1997); film("The Insider", 1999); film("Any Given Sunday", 1999); film("Insomnia", 2002)
                film("Once Upon a Time... in Hollywood", 2019, "Once Upon a Time in Hollywood"); film("The Irishman", 2019); film("House of Gucci", 2021)
            },
            actor("bale", "Christian Bale", 0xFF5C6BC0) {
                film("Empire of the Sun", 1987); film("American Psycho", 2000); film("Equilibrium", 2002); film("The Machinist", 2004); film("Batman Begins", 2005)
                film("The Prestige", 2006); film("Rescue Dawn", 2006); film("3:10 to Yuma", 2007); film("The Dark Knight", 2008); film("Public Enemies", 2009)
                film("The Fighter", 2010); film("The Dark Knight Rises", 2012); film("American Hustle", 2013); film("The Big Short", 2015); film("Hostiles", 2017)
                film("Vice", 2018); film("Ford v Ferrari", 2019, "Le Mans '66"); film("Thor: Love and Thunder", 2022); film("The Pale Blue Eye", 2022)
            },
            actor("dicaprio", "Leonardo DiCaprio", 0xFF42A5F5) {
                film("What's Eating Gilbert Grape", 1993); film("The Basketball Diaries", 1995); film("Romeo + Juliet", 1996, "William Shakespeare's Romeo + Juliet")
                film("Titanic", 1997); film("Catch Me If You Can", 2002); film("Gangs of New York", 2002); film("The Aviator", 2004); film("The Departed", 2006)
                film("Blood Diamond", 2006); film("Revolutionary Road", 2008); film("Shutter Island", 2010); film("Inception", 2010); film("Django Unchained", 2012)
                film("The Great Gatsby", 2013); film("The Wolf of Wall Street", 2013); film("The Revenant", 2015)
                film("Once Upon a Time... in Hollywood", 2019, "Once Upon a Time in Hollywood"); film("Don't Look Up", 2021); film("Killers of the Flower Moon", 2023)
                film("One Battle After Another", 2025)
            },
            actor("pitt", "Brad Pitt", 0xFF26A69A) {
                film("Thelma & Louise", 1991); film("A River Runs Through It", 1992); film("True Romance", 1993); film("Interview with the Vampire", 1994)
                film("Legends of the Fall", 1994); film("Se7en", 1995, "Seven"); film("12 Monkeys", 1995, "Twelve Monkeys"); film("Fight Club", 1999)
                film("Snatch", 2000); film("Ocean's Eleven", 2001); film("Troy", 2004); film("Mr. & Mrs. Smith", 2005); film("Babel", 2006)
                film("The Assassination of Jesse James by the Coward Robert Ford", 2007); film("Burn After Reading", 2008)
                film("The Curious Case of Benjamin Button", 2008); film("Inglourious Basterds", 2009); film("Moneyball", 2011); film("The Tree of Life", 2011)
                film("World War Z", 2013); film("Fury", 2014); film("The Big Short", 2015)
                film("Once Upon a Time... in Hollywood", 2019, "Once Upon a Time in Hollywood"); film("Ad Astra", 2019); film("Bullet Train", 2022)
                film("F1", 2025, "F1: The Movie", "F1 The Movie")
            },
            actor("hanks", "Tom Hanks", 0xFFEF6C00) {
                film("Splash", 1984); film("Big", 1988); film("A League of Their Own", 1992); film("Sleepless in Seattle", 1993); film("Philadelphia", 1993)
                film("Forrest Gump", 1994); film("Apollo 13", 1995); film("Toy Story", 1995); film("Saving Private Ryan", 1998); film("You've Got Mail", 1998)
                film("The Green Mile", 1999); film("Cast Away", 2000); film("Road to Perdition", 2002); film("Catch Me If You Can", 2002); film("The Terminal", 2004)
                film("The Da Vinci Code", 2006); film("Captain Phillips", 2013); film("Saving Mr. Banks", 2013); film("Bridge of Spies", 2015); film("Sully", 2016)
                film("The Post", 2017); film("Greyhound", 2020); film("A Man Called Otto", 2022); film("Elvis", 2022)
            },
            actor("washington", "Denzel Washington", 0xFF8E24AA) {
                film("Cry Freedom", 1987); film("Glory", 1989); film("Malcolm X", 1992); film("Philadelphia", 1993); film("Crimson Tide", 1995)
                film("The Hurricane", 1999); film("Remember the Titans", 2000); film("Training Day", 2001); film("Man on Fire", 2004); film("Inside Man", 2006)
                film("American Gangster", 2007); film("The Book of Eli", 2010); film("Unstoppable", 2010); film("Flight", 2012); film("The Equalizer", 2014)
                film("Fences", 2016); film("The Tragedy of Macbeth", 2021); film("Gladiator II", 2024)
            },
            actor("cruise", "Tom Cruise", 0xFF7CB342) {
                film("Risky Business", 1983); film("Top Gun", 1986); film("The Color of Money", 1986); film("Rain Man", 1988)
                film("Born on the Fourth of July", 1989); film("A Few Good Men", 1992); film("The Firm", 1993); film("Interview with the Vampire", 1994)
                film("Mission: Impossible", 1996); film("Jerry Maguire", 1996); film("Eyes Wide Shut", 1999); film("Magnolia", 1999); film("Vanilla Sky", 2001)
                film("Minority Report", 2002); film("The Last Samurai", 2003); film("Collateral", 2004); film("War of the Worlds", 2005); film("Tropic Thunder", 2008)
                film("Mission: Impossible - Ghost Protocol", 2011); film("Edge of Tomorrow", 2014, "Live Die Repeat: Edge of Tomorrow")
                film("Mission: Impossible - Fallout", 2018); film("Top Gun: Maverick", 2022)
                film("Mission: Impossible - Dead Reckoning Part One", 2023, "Mission: Impossible - Dead Reckoning")
                film("Mission: Impossible - The Final Reckoning", 2025)
            },
            actor("freeman", "Morgan Freeman", 0xFFD81B60) {
                film("Driving Miss Daisy", 1989); film("Glory", 1989); film("Unforgiven", 1992); film("The Shawshank Redemption", 1994); film("Se7en", 1995, "Seven")
                film("Amistad", 1997); film("Deep Impact", 1998); film("Bruce Almighty", 2003); film("Million Dollar Baby", 2004); film("Batman Begins", 2005)
                film("Lucky Number Slevin", 2006); film("Gone Baby Gone", 2007); film("The Bucket List", 2007); film("The Dark Knight", 2008); film("Invictus", 2009)
                film("Now You See Me", 2013); film("Oblivion", 2013); film("Lucy", 2014)
            },
            actor("nicholson", "Jack Nicholson", 0xFF00ACC1) {
                film("Easy Rider", 1969); film("Five Easy Pieces", 1970); film("The Last Detail", 1973); film("Chinatown", 1974)
                film("One Flew Over the Cuckoo's Nest", 1975); film("The Shining", 1980); film("Reds", 1981); film("Terms of Endearment", 1983)
                film("Prizzi's Honor", 1985); film("The Witches of Eastwick", 1987); film("Batman", 1989); film("A Few Good Men", 1992)
                film("As Good as It Gets", 1997); film("About Schmidt", 2002); film("Anger Management", 2003); film("Something's Gotta Give", 2003)
                film("The Departed", 2006); film("The Bucket List", 2007)
            },
            actor("brando", "Marlon Brando", 0xFFF4511E) {
                film("A Streetcar Named Desire", 1951); film("Viva Zapata!", 1952); film("Julius Caesar", 1953); film("The Wild One", 1953)
                film("On the Waterfront", 1954); film("Guys and Dolls", 1955); film("Mutiny on the Bounty", 1962); film("The Godfather", 1972)
                film("Last Tango in Paris", 1972); film("Superman", 1978); film("Apocalypse Now", 1979); film("The Score", 2001)
            },
            actor("daylewis", "Daniel Day-Lewis", 0xFF9E9D24) {
                film("My Beautiful Laundrette", 1985); film("A Room with a View", 1985); film("The Unbearable Lightness of Being", 1988)
                film("My Left Foot", 1989, "My Left Foot: The Story of Christy Brown"); film("The Last of the Mohicans", 1992); film("The Age of Innocence", 1993)
                film("In the Name of the Father", 1993); film("The Crucible", 1996); film("The Boxer", 1997); film("Gangs of New York", 2002)
                film("There Will Be Blood", 2007); film("Lincoln", 2012); film("Phantom Thread", 2017); film("Anemone", 2025)
            },
            actor("phoenix", "Joaquin Phoenix", 0xFFC62828) {
                film("To Die For", 1995); film("Gladiator", 2000); film("Signs", 2002); film("The Village", 2004); film("Hotel Rwanda", 2004)
                film("Walk the Line", 2005); film("We Own the Night", 2007); film("The Master", 2012); film("Her", 2013); film("Inherent Vice", 2014)
                film("You Were Never Really Here", 2017); film("Joker", 2019); film("C'mon C'mon", 2021); film("Beau Is Afraid", 2023); film("Napoleon", 2023)
            },
            actor("damon", "Matt Damon", 0xFFFFB300) {
                film("Good Will Hunting", 1997); film("Saving Private Ryan", 1998); film("The Talented Mr. Ripley", 1999); film("Ocean's Eleven", 2001)
                film("The Bourne Identity", 2002); film("The Bourne Supremacy", 2004); film("The Departed", 2006); film("The Bourne Ultimatum", 2007)
                film("Invictus", 2009); film("True Grit", 2010); film("Interstellar", 2014); film("The Martian", 2015); film("Ford v Ferrari", 2019, "Le Mans '66")
                film("The Last Duel", 2021); film("Air", 2023); film("Oppenheimer", 2023)
            },
            actor("depp", "Johnny Depp", 0xFF5C6BC0) {
                film("A Nightmare on Elm Street", 1984); film("Edward Scissorhands", 1990); film("What's Eating Gilbert Grape", 1993); film("Ed Wood", 1994)
                film("Donnie Brasco", 1997); film("Fear and Loathing in Las Vegas", 1998); film("Sleepy Hollow", 1999); film("Chocolat", 2000); film("Blow", 2001)
                film("Pirates of the Caribbean: The Curse of the Black Pearl", 2003); film("Finding Neverland", 2004); film("Charlie and the Chocolate Factory", 2005)
                film("Corpse Bride", 2005, "Tim Burton's Corpse Bride"); film("Sweeney Todd: The Demon Barber of Fleet Street", 2007); film("Public Enemies", 2009)
                film("Alice in Wonderland", 2010); film("Rango", 2011); film("Black Mass", 2015)
            },
            actor("reeves", "Keanu Reeves", 0xFF42A5F5) {
                film("Bill & Ted's Excellent Adventure", 1989); film("Point Break", 1991); film("My Own Private Idaho", 1991); film("Speed", 1994)
                film("The Devil's Advocate", 1997); film("The Matrix", 1999); film("The Matrix Reloaded", 2003); film("Constantine", 2005)
                film("A Scanner Darkly", 2006); film("John Wick", 2014); film("John Wick: Chapter 2", 2017); film("John Wick: Chapter 3 - Parabellum", 2019)
                film("Toy Story 4", 2019); film("The Matrix Resurrections", 2021); film("John Wick: Chapter 4", 2023)
            },
            actor("ford", "Harrison Ford", 0xFF26A69A) {
                film("American Graffiti", 1973); film("Star Wars", 1977, "Star Wars: Episode IV - A New Hope")
                film("The Empire Strikes Back", 1980, "Star Wars: Episode V - The Empire Strikes Back")
                film("Raiders of the Lost Ark", 1981, "Indiana Jones and the Raiders of the Lost Ark"); film("Blade Runner", 1982)
                film("Return of the Jedi", 1983, "Star Wars: Episode VI - Return of the Jedi"); film("Indiana Jones and the Temple of Doom", 1984)
                film("Witness", 1985); film("Indiana Jones and the Last Crusade", 1989); film("Patriot Games", 1992); film("The Fugitive", 1993)
                film("Air Force One", 1997); film("Star Wars: The Force Awakens", 2015, "Star Wars: Episode VII - The Force Awakens"); film("Blade Runner 2049", 2017)
            },
            actor("jackson", "Samuel L. Jackson", 0xFFEF6C00) {
                film("Do the Right Thing", 1989); film("Goodfellas", 1990, "GoodFellas"); film("Jungle Fever", 1991); film("Jurassic Park", 1993)
                film("Pulp Fiction", 1994); film("Die Hard with a Vengeance", 1995); film("A Time to Kill", 1996); film("Jackie Brown", 1997)
                film("The Negotiator", 1998); film("Unbreakable", 2000); film("Coach Carter", 2005); film("Snakes on a Plane", 2006); film("Django Unchained", 2012)
                film("The Avengers", 2012, "Avengers Assemble"); film("Kingsman: The Secret Service", 2014); film("The Hateful Eight", 2015); film("Glass", 2019)
            },
            actor("hopkins", "Anthony Hopkins", 0xFF8E24AA) {
                film("The Elephant Man", 1980); film("The Silence of the Lambs", 1991); film("Howards End", 1992); film("Bram Stoker's Dracula", 1992, "Dracula")
                film("The Remains of the Day", 1993); film("Legends of the Fall", 1994); film("Nixon", 1995); film("Amistad", 1997); film("The Mask of Zorro", 1998)
                film("Meet Joe Black", 1998); film("Hannibal", 2001); film("Red Dragon", 2002); film("The World's Fastest Indian", 2005); film("Thor", 2011)
                film("The Two Popes", 2019); film("The Father", 2020)
            },
            actor("downey", "Robert Downey Jr.", 0xFF7CB342) {
                film("Chaplin", 1992); film("Natural Born Killers", 1994); film("Kiss Kiss Bang Bang", 2005); film("Zodiac", 2007); film("Iron Man", 2008)
                film("Tropic Thunder", 2008); film("Sherlock Holmes", 2009); film("Iron Man 2", 2010); film("The Avengers", 2012, "Avengers Assemble")
                film("Iron Man 3", 2013); film("Captain America: Civil War", 2016); film("Avengers: Infinity War", 2018); film("Avengers: Endgame", 2019)
                film("Oppenheimer", 2023)
            },
            actor("eastwood", "Clint Eastwood", 0xFFD81B60) {
                film("A Fistful of Dollars", 1964); film("For a Few Dollars More", 1965); film("The Good, the Bad and the Ugly", 1966)
                film("Where Eagles Dare", 1968); film("Dirty Harry", 1971); film("High Plains Drifter", 1973); film("The Outlaw Josey Wales", 1976)
                film("Escape from Alcatraz", 1979); film("Pale Rider", 1985); film("Unforgiven", 1992); film("In the Line of Fire", 1993)
                film("The Bridges of Madison County", 1995); film("Million Dollar Baby", 2004); film("Gran Torino", 2008); film("The Mule", 2018)
            },
            actor("dhoffman", "Dustin Hoffman", 0xFF00ACC1) {
                film("The Graduate", 1967); film("Midnight Cowboy", 1969); film("Little Big Man", 1970); film("Straw Dogs", 1971); film("Papillon", 1973)
                film("All the President's Men", 1976); film("Marathon Man", 1976); film("Kramer vs. Kramer", 1979); film("Tootsie", 1982); film("Rain Man", 1988)
                film("Hook", 1991); film("Wag the Dog", 1997); film("Meet the Fockers", 2004); film("Kung Fu Panda", 2008)
            },
            actor("hackman", "Gene Hackman", 0xFFF4511E) {
                film("Bonnie and Clyde", 1967); film("The French Connection", 1971); film("The Poseidon Adventure", 1972); film("The Conversation", 1974)
                film("Superman", 1978); film("Hoosiers", 1986); film("Mississippi Burning", 1988); film("Unforgiven", 1992); film("The Firm", 1993)
                film("Crimson Tide", 1995); film("Get Shorty", 1995); film("The Birdcage", 1996); film("Enemy of the State", 1998); film("The Royal Tenenbaums", 2001)
            },
            actor("newman", "Paul Newman", 0xFF9E9D24) {
                film("Cat on a Hot Tin Roof", 1958); film("The Hustler", 1961); film("Hud", 1963); film("Cool Hand Luke", 1967)
                film("Butch Cassidy and the Sundance Kid", 1969); film("The Sting", 1973); film("The Towering Inferno", 1974); film("Slap Shot", 1977)
                film("The Verdict", 1982); film("The Color of Money", 1986); film("Road to Perdition", 2002); film("Cars", 2006)
            },
            actor("williams", "Robin Williams", 0xFFC62828) {
                film("Good Morning, Vietnam", 1987); film("Dead Poets Society", 1989); film("Awakenings", 1990); film("The Fisher King", 1991); film("Hook", 1991)
                film("Aladdin", 1992); film("Mrs. Doubtfire", 1993); film("Jumanji", 1995); film("The Birdcage", 1996); film("Good Will Hunting", 1997)
                film("Patch Adams", 1998); film("What Dreams May Come", 1998); film("Insomnia", 2002); film("One Hour Photo", 2002); film("Night at the Museum", 2006)
            },
            actor("carrey", "Jim Carrey", 0xFFFFB300) {
                film("Ace Ventura: Pet Detective", 1994); film("The Mask", 1994); film("Dumb and Dumber", 1994, "Dumb & Dumber"); film("Batman Forever", 1995)
                film("The Cable Guy", 1996); film("Liar Liar", 1997); film("The Truman Show", 1998); film("Man on the Moon", 1999)
                film("How the Grinch Stole Christmas", 2000, "Dr. Seuss' How the Grinch Stole Christmas"); film("Bruce Almighty", 2003)
                film("Eternal Sunshine of the Spotless Mind", 2004); film("Yes Man", 2008); film("Sonic the Hedgehog", 2020)
            },
            actor("smith", "Will Smith", 0xFF5C6BC0) {
                film("Bad Boys", 1995); film("Independence Day", 1996); film("Men in Black", 1997); film("Enemy of the State", 1998); film("Ali", 2001)
                film("I, Robot", 2004); film("Hitch", 2005); film("The Pursuit of Happyness", 2006); film("I Am Legend", 2007); film("Hancock", 2008)
                film("Aladdin", 2019); film("King Richard", 2021)
            },
            actor("gosling", "Ryan Gosling", 0xFF42A5F5) {
                film("The Notebook", 2004); film("Half Nelson", 2006); film("Lars and the Real Girl", 2007); film("Blue Valentine", 2010); film("Drive", 2011)
                film("Crazy, Stupid, Love.", 2011, "Crazy, Stupid, Love"); film("The Place Beyond the Pines", 2013); film("The Big Short", 2015)
                film("The Nice Guys", 2016); film("La La Land", 2016); film("Blade Runner 2049", 2017); film("First Man", 2018); film("Barbie", 2023)
                film("The Fall Guy", 2024); film("Project Hail Mary", 2026)
            },
            actor("murphy", "Cillian Murphy", 0xFF26A69A) {
                film("28 Days Later", 2002); film("Intermission", 2003); film("Batman Begins", 2005); film("Red Eye", 2005); film("Breakfast on Pluto", 2005)
                film("The Wind That Shakes the Barley", 2006); film("Sunshine", 2007); film("Inception", 2010); film("Dunkirk", 2017)
                film("A Quiet Place Part II", 2021); film("Oppenheimer", 2023); film("Small Things Like These", 2024); film("Steve", 2025)
            },
            actor("hardy", "Tom Hardy", 0xFFEF6C00) {
                film("Bronson", 2008); film("Inception", 2010); film("Warrior", 2011); film("Tinker Tailor Soldier Spy", 2011); film("The Dark Knight Rises", 2012)
                film("Lawless", 2012); film("Locke", 2014); film("The Drop", 2014); film("Mad Max: Fury Road", 2015); film("Legend", 2015); film("The Revenant", 2015)
                film("Dunkirk", 2017); film("Venom", 2018); film("The Bikeriders", 2024)
            },
            actor("oldman", "Gary Oldman", 0xFF8E24AA) {
                film("Sid and Nancy", 1986); film("JFK", 1991); film("Bram Stoker's Dracula", 1992, "Dracula"); film("True Romance", 1993)
                film("Léon: The Professional", 1994, "Leon: The Professional", "Léon", "The Professional"); film("The Fifth Element", 1997)
                film("Air Force One", 1997); film("Harry Potter and the Prisoner of Azkaban", 2004); film("Batman Begins", 2005); film("The Dark Knight", 2008)
                film("Tinker Tailor Soldier Spy", 2011); film("Dawn of the Planet of the Apes", 2014); film("Darkest Hour", 2017); film("Mank", 2020)
                film("Oppenheimer", 2023)
            },
            actor("pshoffman", "Philip Seymour Hoffman", 0xFF7CB342) {
                film("Boogie Nights", 1997); film("The Big Lebowski", 1998); film("Magnolia", 1999); film("The Talented Mr. Ripley", 1999)
                film("Almost Famous", 2000); film("Punch-Drunk Love", 2002); film("25th Hour", 2002); film("Capote", 2005); film("Mission: Impossible III", 2006)
                film("Before the Devil Knows You're Dead", 2007); film("Charlie Wilson's War", 2007); film("Synecdoche, New York", 2008); film("Doubt", 2008)
                film("Moneyball", 2011); film("The Master", 2012)
            },
            actor("ledger", "Heath Ledger", 0xFFD81B60) {
                film("10 Things I Hate About You", 1999); film("The Patriot", 2000); film("A Knight's Tale", 2001); film("Monster's Ball", 2001)
                film("Brokeback Mountain", 2005); film("Casanova", 2005); film("I'm Not There", 2007, "I'm Not There."); film("The Dark Knight", 2008)
                film("The Imaginarium of Doctor Parnassus", 2009)
            },
            actor("crowe", "Russell Crowe", 0xFF00ACC1) {
                film("L.A. Confidential", 1997); film("The Insider", 1999); film("Gladiator", 2000); film("A Beautiful Mind", 2001)
                film("Master and Commander: The Far Side of the World", 2003); film("Cinderella Man", 2005); film("3:10 to Yuma", 2007)
                film("American Gangster", 2007); film("Robin Hood", 2010); film("Les Misérables", 2012); film("Man of Steel", 2013); film("The Nice Guys", 2016)
            },
            actor("bmurray", "Bill Murray", 0xFFF4511E) {
                film("Caddyshack", 1980); film("Stripes", 1981); film("Tootsie", 1982); film("Ghostbusters", 1984); film("Scrooged", 1988)
                film("Ghostbusters II", 1989); film("What About Bob?", 1991); film("Groundhog Day", 1993); film("Rushmore", 1998); film("The Royal Tenenbaums", 2001)
                film("Lost in Translation", 2003); film("The Life Aquatic with Steve Zissou", 2004); film("Broken Flowers", 2005); film("Zombieland", 2009)
                film("Moonrise Kingdom", 2012); film("The Grand Budapest Hotel", 2014)
            },
            actor("schwarzenegger", "Arnold Schwarzenegger", 0xFF9E9D24) {
                film("Conan the Barbarian", 1982); film("The Terminator", 1984); film("Commando", 1985); film("Predator", 1987); film("The Running Man", 1987)
                film("Twins", 1988); film("Total Recall", 1990); film("Kindergarten Cop", 1990); film("Terminator 2: Judgment Day", 1991)
                film("Last Action Hero", 1993); film("True Lies", 1994); film("Jingle All the Way", 1996); film("Terminator 3: Rise of the Machines", 2003)
            },
            actor("stallone", "Sylvester Stallone", 0xFFC62828) {
                film("Rocky", 1976); film("Rocky II", 1979); film("First Blood", 1982); film("Rocky III", 1982); film("Rocky IV", 1985)
                film("Rambo: First Blood Part II", 1985); film("Cliffhanger", 1993); film("Demolition Man", 1993); film("Cop Land", 1997); film("Rocky Balboa", 2006)
                film("The Expendables", 2010); film("Creed", 2015)
            },
            actor("willis", "Bruce Willis", 0xFFFFB300) {
                film("Die Hard", 1988); film("Die Hard 2", 1990); film("Pulp Fiction", 1994); film("Die Hard with a Vengeance", 1995)
                film("12 Monkeys", 1995, "Twelve Monkeys"); film("The Fifth Element", 1997); film("Armageddon", 1998); film("The Sixth Sense", 1999)
                film("Unbreakable", 2000); film("Sin City", 2005); film("Looper", 2012); film("Moonrise Kingdom", 2012)
            },
            actor("cage", "Nicolas Cage", 0xFF5C6BC0) {
                film("Raising Arizona", 1987); film("Moonstruck", 1987); film("Wild at Heart", 1990); film("Leaving Las Vegas", 1995); film("The Rock", 1996)
                film("Con Air", 1997); film("Face/Off", 1997); film("Adaptation.", 2002, "Adaptation"); film("National Treasure", 2004); film("Lord of War", 2005)
                film("Kick-Ass", 2010); film("Mandy", 2018); film("Pig", 2021); film("The Unbearable Weight of Massive Talent", 2022); film("Longlegs", 2024)
            },
            actor("mcconaughey", "Matthew McConaughey", 0xFF42A5F5) {
                film("Dazed and Confused", 1993); film("A Time to Kill", 1996); film("Contact", 1997); film("How to Lose a Guy in 10 Days", 2003)
                film("The Lincoln Lawyer", 2011); film("Killer Joe", 2011); film("Magic Mike", 2012); film("Mud", 2013); film("Dallas Buyers Club", 2013)
                film("The Wolf of Wall Street", 2013); film("Interstellar", 2014); film("The Gentlemen", 2019)
            },
            actor("clooney", "George Clooney", 0xFF26A69A) {
                film("From Dusk Till Dawn", 1996); film("Out of Sight", 1998); film("Three Kings", 1999); film("O Brother, Where Art Thou?", 2000)
                film("Ocean's Eleven", 2001); film("Good Night, and Good Luck.", 2005, "Good Night, and Good Luck"); film("Syriana", 2005)
                film("Michael Clayton", 2007); film("Burn After Reading", 2008); film("Fantastic Mr. Fox", 2009); film("Up in the Air", 2009)
                film("The Descendants", 2011); film("Gravity", 2013)
            },
            actor("caine", "Michael Caine", 0xFFEF6C00) {
                film("Zulu", 1964); film("The Ipcress File", 1965); film("Alfie", 1966); film("The Italian Job", 1969); film("Get Carter", 1971)
                film("The Man Who Would Be King", 1975); film("Educating Rita", 1983); film("Hannah and Her Sisters", 1986); film("Dirty Rotten Scoundrels", 1988)
                film("The Muppet Christmas Carol", 1992); film("The Cider House Rules", 1999); film("Batman Begins", 2005); film("The Prestige", 2006)
                film("Children of Men", 2006); film("The Dark Knight", 2008); film("Inception", 2010); film("Interstellar", 2014)
            },
            actor("connery", "Sean Connery", 0xFF8E24AA) {
                film("Dr. No", 1962); film("From Russia with Love", 1963); film("Goldfinger", 1964); film("Thunderball", 1965)
                film("The Man Who Would Be King", 1975); film("The Name of the Rose", 1986); film("Highlander", 1986); film("The Untouchables", 1987)
                film("Indiana Jones and the Last Crusade", 1989); film("The Hunt for Red October", 1990); film("The Rock", 1996); film("Finding Forrester", 2000)
            },
            actor("neeson", "Liam Neeson", 0xFF7CB342) {
                film("Schindler's List", 1993); film("Rob Roy", 1995); film("Michael Collins", 1996); film("Star Wars: Episode I - The Phantom Menace", 1999)
                film("Gangs of New York", 2002); film("Love Actually", 2003); film("Kinsey", 2004); film("Batman Begins", 2005); film("Kingdom of Heaven", 2005)
                film("Taken", 2008); film("The Grey", 2012); film("The Lego Movie", 2014, "The LEGO Movie"); film("Silence", 2016)
            },
            actor("farrell", "Colin Farrell", 0xFFD81B60) {
                film("Tigerland", 2000); film("Minority Report", 2002); film("Phone Booth", 2003); film("Intermission", 2003); film("Miami Vice", 2006)
                film("In Bruges", 2008); film("Seven Psychopaths", 2012); film("The Lobster", 2015); film("The Killing of a Sacred Deer", 2017)
                film("The Batman", 2022); film("The Banshees of Inisherin", 2022)
            },
            actor("gleeson", "Brendan Gleeson", 0xFF00ACC1) {
                film("Braveheart", 1995); film("The General", 1998); film("28 Days Later", 2002); film("Gangs of New York", 2002); film("Troy", 2004)
                film("Harry Potter and the Goblet of Fire", 2005); film("In Bruges", 2008); film("The Guard", 2011); film("Calvary", 2014); film("Paddington 2", 2017)
                film("The Banshees of Inisherin", 2022)
            },
            actor("chalamet", "Timothée Chalamet", 0xFFF4511E) {
                credit("Timothee Chalamet")
                film("Interstellar", 2014); film("Call Me by Your Name", 2017); film("Lady Bird", 2017); film("Beautiful Boy", 2018); film("Little Women", 2019)
                film("Dune", 2021, "Dune: Part One"); film("The French Dispatch", 2021, "The French Dispatch of the Liberty, Kansas Evening Sun"); film("Wonka", 2023)
                film("Dune: Part Two", 2024); film("A Complete Unknown", 2024); film("Marty Supreme", 2025)
            },
            actor("emurphy", "Eddie Murphy", 0xFF9E9D24) {
                film("48 Hrs.", 1982); film("Trading Places", 1983); film("Beverly Hills Cop", 1984); film("Coming to America", 1988)
                film("The Nutty Professor", 1996); film("Mulan", 1998); film("Shrek", 2001); film("Shrek 2", 2004); film("Dreamgirls", 2006)
                film("Dolemite Is My Name", 2019)
            },
            actor("gyllenhaal", "Jake Gyllenhaal", 0xFFC62828) {
                film("October Sky", 1999); film("Donnie Darko", 2001); film("Brokeback Mountain", 2005); film("Jarhead", 2005); film("Zodiac", 2007)
                film("Source Code", 2011); film("End of Watch", 2012); film("Prisoners", 2013); film("Nightcrawler", 2014); film("Southpaw", 2015)
                film("Nocturnal Animals", 2016); film("Spider-Man: Far From Home", 2019)
            },
            actor("norton", "Edward Norton", 0xFFFFB300) {
                film("Primal Fear", 1996); film("American History X", 1998); film("Rounders", 1998); film("Fight Club", 1999); film("25th Hour", 2002)
                film("The Illusionist", 2006); film("The Incredible Hulk", 2008); film("Moonrise Kingdom", 2012); film("The Grand Budapest Hotel", 2014)
                film("Birdman", 2014, "Birdman or (The Unexpected Virtue of Ignorance)"); film("Glass Onion", 2022, "Glass Onion: A Knives Out Mystery")
                film("A Complete Unknown", 2024)
            },
            actor("jackman", "Hugh Jackman", 0xFF5C6BC0) {
                film("X-Men", 2000); film("X2", 2003, "X2: X-Men United", "X-Men 2"); film("The Prestige", 2006); film("The Fountain", 2006); film("Australia", 2008)
                film("Real Steel", 2011); film("Les Misérables", 2012); film("Prisoners", 2013); film("X-Men: Days of Future Past", 2014); film("Logan", 2017)
                film("The Greatest Showman", 2017); film("Deadpool & Wolverine", 2024)
            },
            actor("gibson", "Mel Gibson", 0xFF42A5F5) {
                film("Mad Max", 1979); film("Mad Max 2", 1981, "The Road Warrior", "Mad Max 2: The Road Warrior"); film("Gallipoli", 1981)
                film("Lethal Weapon", 1987); film("Lethal Weapon 2", 1989); film("Braveheart", 1995); film("Ransom", 1996); film("Payback", 1999)
                film("The Patriot", 2000); film("What Women Want", 2000); film("Signs", 2002)
            },
            actor("bogart", "Humphrey Bogart", 0xFF26A69A) {
                film("The Maltese Falcon", 1941); film("Casablanca", 1942); film("To Have and Have Not", 1944); film("The Big Sleep", 1946)
                film("The Treasure of the Sierra Madre", 1948); film("Key Largo", 1948); film("The African Queen", 1951); film("The Caine Mutiny", 1954)
                film("Sabrina", 1954)
            },
            actor("stewart", "James Stewart", 0xFFEF6C00) {
                film("Mr. Smith Goes to Washington", 1939); film("The Philadelphia Story", 1940); film("It's a Wonderful Life", 1946); film("Rope", 1948)
                film("Harvey", 1950); film("Rear Window", 1954); film("The Man Who Knew Too Much", 1956); film("Vertigo", 1958); film("Anatomy of a Murder", 1959)
                film("The Man Who Shot Liberty Valance", 1962)
            },
            actor("streep", "Meryl Streep", 0xFF8E24AA) {
                film("The Deer Hunter", 1978); film("Kramer vs. Kramer", 1979); film("Sophie's Choice", 1982); film("Silkwood", 1983); film("Out of Africa", 1985)
                film("Death Becomes Her", 1992); film("The Bridges of Madison County", 1995); film("Adaptation.", 2002, "Adaptation"); film("The Hours", 2002)
                film("The Devil Wears Prada", 2006); film("Mamma Mia!", 2008); film("Doubt", 2008); film("Julie & Julia", 2009); film("Fantastic Mr. Fox", 2009)
                film("The Iron Lady", 2011); film("The Post", 2017); film("Little Women", 2019)
            },
            actor("blanchett", "Cate Blanchett", 0xFF7CB342) {
                film("Elizabeth", 1998); film("The Talented Mr. Ripley", 1999); film("The Lord of the Rings: The Fellowship of the Ring", 2001)
                film("The Aviator", 2004); film("Notes on a Scandal", 2006); film("I'm Not There", 2007, "I'm Not There.")
                film("The Curious Case of Benjamin Button", 2008); film("Blue Jasmine", 2013); film("Carol", 2015); film("Thor: Ragnarok", 2017)
                film("Ocean's Eight", 2018, "Ocean's 8"); film("Nightmare Alley", 2021); film("Tár", 2022, "TÁR", "Tar")
            },
            actor("winslet", "Kate Winslet", 0xFFD81B60) {
                film("Heavenly Creatures", 1994); film("Sense and Sensibility", 1995); film("Titanic", 1997); film("Eternal Sunshine of the Spotless Mind", 2004)
                film("Finding Neverland", 2004); film("Little Children", 2006); film("The Holiday", 2006); film("Revolutionary Road", 2008); film("The Reader", 2008)
                film("Steve Jobs", 2015); film("Avatar: The Way of Water", 2022); film("Lee", 2024)
            },
            actor("kidman", "Nicole Kidman", 0xFF00ACC1) {
                film("Dead Calm", 1989); film("To Die For", 1995); film("Eyes Wide Shut", 1999); film("Moulin Rouge!", 2001); film("The Others", 2001)
                film("The Hours", 2002); film("Dogville", 2003); film("Cold Mountain", 2003); film("Australia", 2008); film("Paddington", 2014); film("Lion", 2016)
                film("The Killing of a Sacred Deer", 2017); film("The Northman", 2022); film("Babygirl", 2024)
            },
            actor("roberts", "Julia Roberts", 0xFFF4511E) {
                film("Mystic Pizza", 1988); film("Steel Magnolias", 1989); film("Pretty Woman", 1990); film("Hook", 1991); film("The Pelican Brief", 1993)
                film("My Best Friend's Wedding", 1997); film("Notting Hill", 1999); film("Runaway Bride", 1999); film("Erin Brockovich", 2000)
                film("Ocean's Eleven", 2001); film("Closer", 2004); film("Charlie Wilson's War", 2007); film("August: Osage County", 2013); film("Wonder", 2017)
            },
            actor("johansson", "Scarlett Johansson", 0xFF9E9D24) {
                film("Ghost World", 2001); film("Lost in Translation", 2003); film("Girl with a Pearl Earring", 2003); film("Match Point", 2005)
                film("The Prestige", 2006); film("Vicky Cristina Barcelona", 2008); film("The Avengers", 2012, "Avengers Assemble"); film("Her", 2013)
                film("Under the Skin", 2013); film("Lucy", 2014); film("Marriage Story", 2019); film("Jojo Rabbit", 2019); film("Black Widow", 2021)
                film("Jurassic World Rebirth", 2025)
            },
            actor("portman", "Natalie Portman", 0xFFC62828) {
                film("Léon: The Professional", 1994, "Leon: The Professional", "Léon", "The Professional"); film("Heat", 1995)
                film("Star Wars: Episode I - The Phantom Menace", 1999); film("Closer", 2004); film("Garden State", 2004); film("V for Vendetta", 2006)
                film("Black Swan", 2010); film("Thor", 2011); film("Jackie", 2016); film("Annihilation", 2018); film("May December", 2023)
            },
            actor("stone", "Emma Stone", 0xFFFFB300) {
                film("Superbad", 2007); film("Zombieland", 2009); film("Easy A", 2010); film("Crazy, Stupid, Love.", 2011, "Crazy, Stupid, Love")
                film("The Help", 2011); film("The Amazing Spider-Man", 2012); film("Birdman", 2014, "Birdman or (The Unexpected Virtue of Ignorance)")
                film("La La Land", 2016); film("Battle of the Sexes", 2017); film("The Favourite", 2018); film("Cruella", 2021); film("Poor Things", 2023)
                film("Kinds of Kindness", 2024); film("Bugonia", 2025)
            },
            actor("lawrence", "Jennifer Lawrence", 0xFF5C6BC0) {
                film("Winter's Bone", 2010); film("X-Men: First Class", 2011); film("The Hunger Games", 2012); film("Silver Linings Playbook", 2012)
                film("American Hustle", 2013); film("The Hunger Games: Catching Fire", 2013); film("X-Men: Days of Future Past", 2014); film("Joy", 2015)
                film("mother!", 2017, "Mother!"); film("Don't Look Up", 2021); film("Causeway", 2022); film("No Hard Feelings", 2023); film("Die My Love", 2025)
            },
            actor("robbie", "Margot Robbie", 0xFF42A5F5) {
                film("The Wolf of Wall Street", 2013); film("The Big Short", 2015); film("Suicide Squad", 2016); film("I, Tonya", 2017)
                film("Once Upon a Time... in Hollywood", 2019, "Once Upon a Time in Hollywood"); film("Bombshell", 2019)
                film("Birds of Prey", 2020, "Birds of Prey (and the Fantabulous Emancipation of One Harley Quinn)"); film("The Suicide Squad", 2021)
                film("Babylon", 2022); film("Barbie", 2023)
            },
            actor("mcdormand", "Frances McDormand", 0xFF26A69A) {
                film("Blood Simple", 1984); film("Mississippi Burning", 1988); film("Fargo", 1996); film("Almost Famous", 2000)
                film("The Man Who Wasn't There", 2001); film("Burn After Reading", 2008); film("Moonrise Kingdom", 2012)
                film("Three Billboards Outside Ebbing, Missouri", 2017); film("Nomadland", 2020); film("The Tragedy of Macbeth", 2021)
            },
            actor("davis", "Viola Davis", 0xFFEF6C00) {
                film("Doubt", 2008); film("The Help", 2011); film("Prisoners", 2013); film("Fences", 2016); film("Widows", 2018)
                film("Ma Rainey's Black Bottom", 2020); film("The Woman King", 2022); film("Air", 2023)
            },
            actor("ronan", "Saoirse Ronan", 0xFF8E24AA) {
                film("Atonement", 2007); film("The Lovely Bones", 2009); film("Hanna", 2011); film("The Grand Budapest Hotel", 2014); film("Brooklyn", 2015)
                film("Lady Bird", 2017); film("Mary Queen of Scots", 2018); film("Little Women", 2019)
                film("The French Dispatch", 2021, "The French Dispatch of the Liberty, Kansas Evening Sun"); film("The Outrun", 2024); film("Blitz", 2024)
            },
            actor("bullock", "Sandra Bullock", 0xFF7CB342) {
                film("Speed", 1994); film("While You Were Sleeping", 1995); film("A Time to Kill", 1996); film("Miss Congeniality", 2000); film("Crash", 2005)
                film("The Proposal", 2009); film("The Blind Side", 2009); film("Gravity", 2013); film("Ocean's Eight", 2018, "Ocean's 8"); film("Bird Box", 2018)
                film("The Lost City", 2022)
            },
            actor("theron", "Charlize Theron", 0xFFD81B60) {
                film("The Devil's Advocate", 1997); film("The Cider House Rules", 1999); film("The Italian Job", 2003); film("Monster", 2003)
                film("North Country", 2005); film("Young Adult", 2011); film("Prometheus", 2012); film("Mad Max: Fury Road", 2015); film("Atomic Blonde", 2017)
                film("Tully", 2018); film("Bombshell", 2019); film("The Old Guard", 2020)
            },
            actor("jolie", "Angelina Jolie", 0xFF00ACC1) {
                film("Girl, Interrupted", 1999); film("Gone in 60 Seconds", 2000, "Gone in Sixty Seconds"); film("Lara Croft: Tomb Raider", 2001)
                film("Mr. & Mrs. Smith", 2005); film("Changeling", 2008); film("Wanted", 2008); film("Kung Fu Panda", 2008); film("Salt", 2010)
                film("Maleficent", 2014); film("Eternals", 2021); film("Maria", 2024)
            },
            actor("hathaway", "Anne Hathaway", 0xFFF4511E) {
                film("The Princess Diaries", 2001); film("Brokeback Mountain", 2005); film("The Devil Wears Prada", 2006); film("Rachel Getting Married", 2008)
                film("Alice in Wonderland", 2010); film("The Dark Knight Rises", 2012); film("Les Misérables", 2012); film("Interstellar", 2014)
                film("The Intern", 2015); film("Ocean's Eight", 2018, "Ocean's 8")
            },
            actor("adams", "Amy Adams", 0xFF9E9D24) {
                film("Catch Me If You Can", 2002); film("Junebug", 2005); film("Enchanted", 2007); film("Doubt", 2008); film("The Fighter", 2010)
                film("The Master", 2012); film("Man of Steel", 2013); film("American Hustle", 2013); film("Her", 2013); film("Arrival", 2016)
                film("Nocturnal Animals", 2016); film("Vice", 2018)
            },
            actor("foster", "Jodie Foster", 0xFFC62828) {
                film("Taxi Driver", 1976); film("Freaky Friday", 1976); film("The Accused", 1988); film("The Silence of the Lambs", 1991); film("Maverick", 1994)
                film("Nell", 1994); film("Contact", 1997); film("Panic Room", 2002); film("Inside Man", 2006); film("Nyad", 2023)
            },
            actor("weaver", "Sigourney Weaver", 0xFFFFB300) {
                film("Alien", 1979); film("Ghostbusters", 1984); film("Aliens", 1986); film("Gorillas in the Mist", 1988); film("Working Girl", 1988)
                film("Alien³", 1992, "Alien 3"); film("Dave", 1993); film("The Ice Storm", 1997); film("Alien Resurrection", 1997, "Alien: Resurrection")
                film("Galaxy Quest", 1999); film("Avatar", 2009); film("Avatar: The Way of Water", 2022)
            },
            actor("hepburn", "Audrey Hepburn", 0xFF5C6BC0) {
                film("Roman Holiday", 1953); film("Sabrina", 1954); film("Funny Face", 1957); film("Breakfast at Tiffany's", 1961); film("Charade", 1963)
                film("My Fair Lady", 1964); film("How to Steal a Million", 1966); film("Wait Until Dark", 1967)
            },
            actor("moore", "Julianne Moore", 0xFF42A5F5) {
                film("Short Cuts", 1993); film("Boogie Nights", 1997); film("The Big Lebowski", 1998); film("Magnolia", 1999); film("Hannibal", 2001)
                film("Far from Heaven", 2002); film("The Hours", 2002); film("Children of Men", 2006); film("A Single Man", 2009)
                film("The Kids Are All Right", 2010); film("Crazy, Stupid, Love.", 2011, "Crazy, Stupid, Love"); film("Still Alice", 2014); film("May December", 2023)
            },
            actor("thompson", "Emma Thompson", 0xFF26A69A) {
                film("Howards End", 1992); film("The Remains of the Day", 1993); film("In the Name of the Father", 1993); film("Sense and Sensibility", 1995)
                film("Love Actually", 2003); film("Harry Potter and the Prisoner of Azkaban", 2004); film("Nanny McPhee", 2005); film("Stranger than Fiction", 2006)
                film("Saving Mr. Banks", 2013); film("Cruella", 2021)
            },
            actor("dench", "Judi Dench", 0xFFEF6C00) {
                film("A Room with a View", 1985); film("GoldenEye", 1995); film("Mrs Brown", 1997, "Mrs. Brown"); film("Shakespeare in Love", 1998)
                film("Chocolat", 2000); film("Iris", 2001); film("Notes on a Scandal", 2006); film("Casino Royale", 2006); film("Skyfall", 2012)
                film("Philomena", 2013); film("Belfast", 2021)
            },
            actor("thurman", "Uma Thurman", 0xFF8E24AA) {
                film("Dangerous Liaisons", 1988); film("Pulp Fiction", 1994); film("Gattaca", 1997); film("Batman & Robin", 1997)
                film("Kill Bill: Vol. 1", 2003, "Kill Bill: Volume 1"); film("Kill Bill: Vol. 2", 2004, "Kill Bill: Volume 2")
            },
            actor("pugh", "Florence Pugh", 0xFF7CB342) {
                film("Lady Macbeth", 2017); film("Midsommar", 2019); film("Fighting with My Family", 2019); film("Little Women", 2019); film("Black Widow", 2021)
                film("Don't Worry Darling", 2022); film("The Wonder", 2022); film("Oppenheimer", 2023); film("Dune: Part Two", 2024); film("We Live in Time", 2024)
                film("Thunderbolts*", 2025, "Thunderbolts")
            },
            actor("zendaya", "Zendaya", 0xFFD81B60) {
                film("Spider-Man: Homecoming", 2017); film("The Greatest Showman", 2017); film("Spider-Man: Far From Home", 2019)
                film("Dune", 2021, "Dune: Part One"); film("Spider-Man: No Way Home", 2021); film("Dune: Part Two", 2024); film("Challengers", 2024)
            },
        )
    }
}
