package app.aurora.silo.discover

/**
 * Prizes as roads: every winner a stop, oldest first, a decade to a chapter. The road shows which
 * winners the server holds, which a profile has watched and which are missing. A film stands under
 * the year it came out, the year before its ceremony. A series stands once, where it first won.
 * Winners are public record. Each title and year was checked against TMDB.
 */
object Awards {
    const val BEST_PICTURE = "award-best-picture"
    const val EMMY_DRAMA = "award-emmy-drama"
    const val EMMY_COMEDY = "award-emmy-comedy"

    fun isAward(id: String) = id.startsWith("award-")

    private fun award(id: String, name: String, accent: Long, f: Sagas.SagaBuilder.() -> Unit): Saga = Sagas.saga(id, name, accent, f).copy(award = true)

    /** The Academy Award for Best Picture, from the first ceremony to the 98th in March 2026. */
    val bestPicture: Saga by lazy {
        award(BEST_PICTURE, "Best Picture Winners", 0xFFD4AF37) {
            chapter("The first years")
            film("Wings", 1927); film("The Broadway Melody", 1929); film("All Quiet on the Western Front", 1930); film("Cimarron", 1931)
            film("Grand Hotel", 1932); film("Cavalcade", 1933); film("It Happened One Night", 1934); film("Mutiny on the Bounty", 1935)
            film("The Great Ziegfeld", 1936); film("The Life of Emile Zola", 1937); film("You Can't Take It with You", 1938); film("Gone with the Wind", 1939)
            chapter("The 1940s")
            film("Rebecca", 1940); film("How Green Was My Valley", 1941); film("Mrs. Miniver", 1942); film("Casablanca", 1942); film("Going My Way", 1944)
            film("The Lost Weekend", 1945); film("The Best Years of Our Lives", 1946); film("Gentleman's Agreement", 1947); film("Hamlet", 1948)
            film("All the King's Men", 1949)
            chapter("The 1950s")
            film("All About Eve", 1950); film("An American in Paris", 1951); film("The Greatest Show on Earth", 1952); film("From Here to Eternity", 1953)
            film("On the Waterfront", 1954); film("Marty", 1955); film("Around the World in 80 Days", 1956, "Around the World in Eighty Days")
            film("The Bridge on the River Kwai", 1957); film("Gigi", 1958); film("Ben-Hur", 1959)
            chapter("The 1960s")
            film("The Apartment", 1960); film("West Side Story", 1961); film("Lawrence of Arabia", 1962); film("Tom Jones", 1963); film("My Fair Lady", 1964)
            film("The Sound of Music", 1965); film("A Man for All Seasons", 1966); film("In the Heat of the Night", 1967); film("Oliver!", 1968)
            film("Midnight Cowboy", 1969)
            chapter("The 1970s")
            film("Patton", 1970); film("The French Connection", 1971); film("The Godfather", 1972); film("The Sting", 1973)
            film("The Godfather Part II", 1974, "The Godfather: Part II"); film("One Flew Over the Cuckoo's Nest", 1975); film("Rocky", 1976)
            film("Annie Hall", 1977); film("The Deer Hunter", 1978); film("Kramer vs. Kramer", 1979)
            chapter("The 1980s")
            film("Ordinary People", 1980); film("Chariots of Fire", 1981); film("Gandhi", 1982); film("Terms of Endearment", 1983); film("Amadeus", 1984)
            film("Out of Africa", 1985); film("Platoon", 1986); film("The Last Emperor", 1987); film("Rain Man", 1988); film("Driving Miss Daisy", 1989)
            chapter("The 1990s")
            film("Dances with Wolves", 1990); film("The Silence of the Lambs", 1991); film("Unforgiven", 1992); film("Schindler's List", 1993)
            film("Forrest Gump", 1994); film("Braveheart", 1995); film("The English Patient", 1996); film("Titanic", 1997); film("Shakespeare in Love", 1998)
            film("American Beauty", 1999)
            chapter("The 2000s")
            film("Gladiator", 2000); film("A Beautiful Mind", 2001); film("Chicago", 2002); film("The Lord of the Rings: The Return of the King", 2003)
            film("Million Dollar Baby", 2004); film("Crash", 2005); film("The Departed", 2006); film("No Country for Old Men", 2007)
            film("Slumdog Millionaire", 2008); film("The Hurt Locker", 2009)
            chapter("The 2010s")
            film("The King's Speech", 2010); film("The Artist", 2011); film("Argo", 2012); film("12 Years a Slave", 2013, "Twelve Years a Slave")
            film("Birdman", 2014, "Birdman or (The Unexpected Virtue of Ignorance)"); film("Spotlight", 2015); film("Moonlight", 2016)
            film("The Shape of Water", 2017); film("Green Book", 2018); film("Parasite", 2019)
            chapter("The 2020s")
            film("Nomadland", 2020); film("CODA", 2021); film("Everything Everywhere All at Once", 2022); film("Oppenheimer", 2023); film("Anora", 2024)
            film("One Battle After Another", 2025)
        }
    }

    /** The Emmy for Outstanding Drama Series, each winner since 1970 once, to September 2026. */
    val emmyDrama: Saga by lazy {
        award(EMMY_DRAMA, "Emmy Winners: Best Drama", 0xFFC9A227) {
            chapter("Won in the 1970s")
            show("Marcus Welby, M.D.", 1969); show("The Bold Ones: The Senator", 1970); show("Elizabeth R", 1971); show("The Waltons", 1972)
            show("Upstairs, Downstairs", 1971); show("Police Story", 1973); show("The Rockford Files", 1974); show("Lou Grant", 1977)
            chapter("Won in the 1980s")
            show("Hill Street Blues", 1981); show("Cagney & Lacey", 1982); show("L.A. Law", 1986); show("thirtysomething", 1987)
            chapter("Won in the 1990s")
            show("Northern Exposure", 1990); show("Picket Fences", 1992); show("NYPD Blue", 1993); show("ER", 1994); show("Law & Order", 1990)
            show("The Practice", 1997)
            chapter("Won in the 2000s")
            show("The West Wing", 1999); show("The Sopranos", 1999); show("Lost", 2004); show("24", 2001); show("Mad Men", 2007)
            chapter("Won in the 2010s")
            show("Homeland", 2011); show("Breaking Bad", 2008); show("Game of Thrones", 2011); show("The Handmaid's Tale", 2017)
            chapter("Won in the 2020s")
            show("Succession", 2018); show("The Crown", 2016); show("Shōgun", 2024, "Shogun"); show("The Pitt", 2025)
        }
    }

    /** The Emmy for Outstanding Comedy Series, each winner since 1970 once, to September 2026. */
    val emmyComedy: Saga by lazy {
        award(EMMY_COMEDY, "Emmy Winners: Best Comedy", 0xFFE0B84C) {
            chapter("Won in the 1970s")
            show("My World and Welcome to It", 1969); show("All in the Family", 1971); show("M*A*S*H", 1972, "MASH"); show("The Mary Tyler Moore Show", 1970)
            show("Taxi", 1978)
            chapter("Won in the 1980s")
            show("Barney Miller", 1975); show("Cheers", 1982); show("The Cosby Show", 1984); show("The Golden Girls", 1985); show("The Wonder Years", 1988)
            chapter("Won in the 1990s")
            show("Murphy Brown", 1988); show("Seinfeld", 1989); show("Frasier", 1993); show("Ally McBeal", 1997)
            chapter("Won in the 2000s")
            show("Will & Grace", 1998); show("Sex and the City", 1998); show("Friends", 1994); show("Everybody Loves Raymond", 1996)
            show("Arrested Development", 2003); show("The Office", 2005); show("30 Rock", 2006)
            chapter("Won in the 2010s")
            show("Modern Family", 2009); show("Veep", 2012); show("The Marvelous Mrs. Maisel", 2017); show("Fleabag", 2016)
            chapter("Won in the 2020s")
            show("Schitt's Creek", 2015); show("Ted Lasso", 2020); show("The Bear", 2022); show("Hacks", 2021); show("The Studio", 2025)
            show("Widow's Bay", 2026)
        }
    }

    val all: List<Saga> by lazy { listOf(bestPicture, emmyDrama, emmyComedy) }

    fun byId(id: String, from: List<Saga> = all): Saga? = from.firstOrNull { it.id == id }
}
