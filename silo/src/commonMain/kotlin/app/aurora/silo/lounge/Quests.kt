package app.aurora.silo.lounge

import app.aurora.silo.Item
import app.aurora.silo.discover.SagaRoad
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** A week as ISO 8601 numbers it: Monday to Sunday, and week 1 is the week with the year's first Thursday. */
data class IsoWeek(val year: Int, val week: Int) : Comparable<IsoWeek> {
    /** "2027-W01": how a week is kept on the device. */
    val key: String get() = "$year-W${week.toString().padStart(2, '0')}"

    val monday: LocalDate
        get() {
            val fourth = LocalDate(year, 1, 4)
            return fourth.minus(fourth.dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY).plus((week - 1) * 7, DateTimeUnit.DAY)
        }
    val sunday: LocalDate get() = monday.plus(6, DateTimeUnit.DAY)

    operator fun contains(day: LocalDate): Boolean = day >= monday && day <= sunday

    /** The week after this one. The last week of a year is followed by week 1 of the next. */
    fun next(): IsoWeek = of(monday.plus(7, DateTimeUnit.DAY))

    override fun compareTo(other: IsoWeek): Int = compareValuesBy(this, other, { it.year }, { it.week })

    companion object {
        /** The week [day] lies in. 1 January may belong to the last week of the year before. */
        fun of(day: LocalDate): IsoWeek {
            val thursday = day.plus(4 - day.dayOfWeek.isoDayNumber, DateTimeUnit.DAY)
            return IsoWeek(thursday.year, (thursday.dayOfYear - 1) / 7 + 1)
        }

        fun parse(key: String): IsoWeek? {
            val (y, w) = key.trim().split("-W").takeIf { it.size == 2 } ?: return null
            val year = y.toIntOrNull() ?: return null
            val week = w.toIntOrNull()?.takeIf { it in 1..53 } ?: return null
            // Week 53 of a year that has only 52 is no week.
            return IsoWeek(year, week).takeIf { of(it.monday) == it }
        }
    }
}

/**
 * What the week's quests are drawn and counted from. [shelf] is the library as the device holds it,
 * films and series; [history] is Silo's: one card for each film and series, with its latest play.
 */
class QuestFacts(
    val shelf: List<Item>,
    val history: List<Item>,
    val sagas: List<SagaRoad> = emptyList(),
    val directors: List<SagaRoad> = emptyList(),
    /** A child's profile draws from a pool of its own: no scores, nothing bound to an age. */
    val kids: Boolean = false,
)

/**
 * One quest of the week for one profile. [picks] are titles on the shelf that would complete it,
 * [by] the plays of this week that count towards it. [icon] names a drawing the app holds.
 */
data class Quest(val id: String, val name: String, val icon: String, val need: Int, val have: Int, val picks: List<Item>, val by: List<Item>) {
    val done: Boolean get() = have >= need
    val progress: Float get() = if (need <= 0) 1f else (have.toFloat() / need).coerceIn(0f, 1f)
    /** "1 of 2", or "Done". */
    val count: String get() = if (done) "Done" else "$have of $need"
}

/** The three quests of one week. Fewer than three on a shelf too small to draw them from. */
data class QuestWeek(val week: IsoWeek, val quests: List<Quest>) {
    val done: Int get() = quests.count { it.done }
    /** Three of three: the week has its stamp. */
    val stamped: Boolean get() = quests.size == Quests.PER_WEEK && done == Quests.PER_WEEK
    /** What the device keeps, so the week's three stay the same three when the shelf changes. */
    val saved: String get() = week.key + ":" + quests.joinToString(",") { it.id }
}

/** The stamps a profile holds: one for every week with three of three, kept as "2026-W52,2027-W01". */
object QuestBook {
    fun weeks(saved: String): List<IsoWeek> = saved.split(",").mapNotNull { IsoWeek.parse(it) }.distinct().sorted()

    fun add(saved: String, week: IsoWeek): String = (weeks(saved) + week).distinct().sorted().joinToString(",") { it.key }

    fun count(saved: String): Int = weeks(saved).size

    /** The most stamped weeks in a row. */
    fun longestRun(saved: String): Int {
        var best = 0; var run = 0; var last: IsoWeek? = null
        for (w in weeks(saved)) {
            run = if (last != null && last.next() == w) run + 1 else 1
            best = maxOf(best, run); last = w
        }
        return best
    }

    /** The run that is still alive in [now]: it ends with this week's stamp, or with last week's while this week is open. */
    fun currentRun(saved: String, now: IsoWeek): Int {
        val all = weeks(saved)
        var end = all.lastOrNull() ?: return 0
        if (end != now && end.next() != now) return 0
        var run = 1
        for (w in all.dropLast(1).asReversed()) { if (w.next() == end) { run++; end = w } else break }
        return run
    }
}

/**
 * Three small challenges a week. Every profile on one server draws the same three: the draw is
 * seeded by the ISO week and year alone, and asks whether the shelf can answer a quest, never who
 * is watching. A quest is drawn only when the shelf holds [MIN_POOL] titles that satisfy it.
 * Progress is counted from the profile's plays of that week, Monday to Sunday on the device's clock.
 */
object Quests {
    const val PER_WEEK = 3
    const val MIN_POOL = 5
    /** How many titles a quest offers. */
    const val PICKS = 12

    /** What one profile's week looks like to a quest. */
    private class Ctx(val f: QuestFacts, val week: IsoWeek, zone: TimeZone) {
        val all: List<Play> = plays(f.history, zone)
        /** Plays of this week that ran to the end, oldest first. */
        val plays: List<Item> = all.filter { it.date in week && it.item.watch?.completed != false }.sortedBy { it.at }.map { it.item }
        val days: Map<String, LocalDate> = all.associate { it.item.id to it.date }
        val playedNow: Set<String> = plays.map { it.id }.toSet()
        /** Cards whose latest play lies before this week. */
        val before: List<Item> = all.filter { it.date < week.monday }.map { it.item }
        val shelfById: Map<String, Item> = f.shelf.associateBy { it.id }
        /** The shelf's card for a play: it carries what the history card may lack. */
        fun card(play: Item): Item = shelfById[play.id] ?: play
    }

    /** A quest the shelf can answer this week, before anyone's progress is counted. */
    private class Drawn(
        val id: String, val group: String, val name: String, val icon: String, val need: Int,
        val counts: (Ctx) -> List<Item>,
        val have: (Ctx, List<Item>) -> Int,
        val open: (Ctx) -> List<Item>,
    )

    private class Template(val id: String, val group: String, val adults: Boolean, val kids: Boolean, val make: (QuestFacts, IsoWeek) -> Drawn?)

    private val Item.film: Boolean get() = type == "movie"
    private fun Item.isOf(genre: String) = genres.any { it.equals(genre, ignoreCase = true) }
    private fun best(items: List<Item>): List<Item> = items.filter { !it.played }.sortedWith(compareByDescending<Item> { it.quality }.thenBy { it.title }).take(PICKS)

    /** A quest that one title answers: [need] plays of titles that [fits]. */
    private fun simple(id: String, group: String, name: String, icon: String, adults: Boolean = true, kids: Boolean = false, need: Int = 1, fits: (Item, IsoWeek) -> Boolean) =
        Template(id, group, adults, kids) { f, week ->
            val pool = f.shelf.filter { fits(it, week) }
            if (pool.size < MIN_POOL) null
            else Drawn(id, group, name, icon, need, counts = { c -> c.plays.filter { fits(c.card(it), week) } }, have = { _, by -> by.size }, open = { best(pool) })
        }

    private fun genre(id: String, name: String, genre: String, icon: String = "film", kids: Boolean = false, adults: Boolean = true) =
        simple("genre-$id", "genre", name, icon, adults, kids) { it, _ -> it.film && it.isOf(genre) }

    /** A quest about something new to the profile: a language, a country. [of] names what a title brings. */
    private fun newTo(id: String, name: String, icon: String, of: (Item) -> List<String>) = Template(id, "world", adults = true, kids = false) { f, _ ->
        val pool = f.shelf.filter { of(it).isNotEmpty() }
        val kinds = pool.flatMap(of).distinct()
        // Five titles and three kinds: somebody who knows the most common one still has a choice.
        if (pool.size < MIN_POOL || kinds.size < 3) null
        else Drawn(id, "world", name, icon, 1,
            counts = { c -> val known = c.before.flatMap { of(c.card(it)) }.toSet(); c.plays.filter { p -> of(c.card(p)).any { it !in known } } },
            have = { _, by -> by.size },
            open = { c -> val known = c.before.flatMap { of(c.card(it)) }.toSet(); best(pool.filter { p -> of(p).any { it !in known } }) })
    }

    private fun lang(i: Item): List<String> = listOfNotNull(i.originalLanguage?.lowercase()?.take(2)?.takeIf { it.isNotBlank() })

    /** The films of a road that the server holds. */
    private fun SagaRoad.films(): List<Item> = stops.mapNotNull { it.item }

    /** Two films from one road: one saga, or one director. */
    private fun twoOf(id: String, name: String, icon: String, kids: Boolean, roads: (QuestFacts) -> List<SagaRoad>) = Template(id, "makers", adults = true, kids = kids) { f, _ ->
        val able = roads(f).filter { it.owned >= 2 }
        if (able.sumOf { it.owned } < MIN_POOL) null
        else Drawn(id, "makers", name, icon, 2,
            counts = { c -> able.map { r -> r.films().map { it.id }.toSet().let { ids -> c.plays.filter { it.id in ids } } }.maxByOrNull { it.size }.orEmpty() },
            have = { _, by -> by.size },
            open = { c ->
                // Roads already begun this week first: one more film finishes the quest there.
                able.sortedByDescending { r -> r.films().count { it.id in c.playedNow } }
                    .flatMap { r -> r.films().filter { it.id !in c.playedNow } }.distinctBy { it.id }.take(PICKS)
            })
    }

    private val templates: List<Template> = listOf(
        // ---- When it was made
        simple("before-1970", "era", "Watch a film from before 1970", "reel") { it, _ -> it.film && (it.year ?: 9999) < 1970 },
        simple("before-1980", "era", "Watch a film from before 1980", "reel") { it, _ -> it.film && (it.year ?: 9999) < 1980 },
        simple("the-1980s", "era", "Watch a film from the 1980s", "clock") { it, _ -> it.film && (it.year ?: 0) in 1980..1989 },
        simple("the-1990s", "era", "Watch a film from the 1990s", "clock") { it, _ -> it.film && (it.year ?: 0) in 1990..1999 },
        simple("the-2000s", "era", "Watch a film from the 2000s", "clock") { it, _ -> it.film && (it.year ?: 0) in 2000..2009 },
        simple("the-2010s", "era", "Watch a film from the 2010s", "clock") { it, _ -> it.film && (it.year ?: 0) in 2010..2019 },
        simple("fresh", "era", "Watch a film from this year or last", "bolt") { it, w -> it.film && (it.year ?: 0) >= w.year - 1 },
        simple("before-2010", "era", "Watch a film from before 2010", "clock", adults = false, kids = true) { it, _ -> it.film && (it.year ?: 9999) < 2010 },
        // ---- How long it runs
        simple("under-90", "length", "Watch a film under 90 minutes", "clock", kids = true) { it, _ -> it.film && (it.runtime ?: 0) in 1..89 },
        simple("over-150", "length", "Watch a film over two and a half hours", "moon") { it, _ -> it.film && (it.runtime ?: 0) > 150 },
        // ---- What kind it is
        genre("documentary", "Watch a documentary", "Documentary", "globe", kids = true),
        genre("comedy", "Watch a comedy", "Comedy", kids = true),
        genre("horror", "Watch a horror film", "Horror", "moon"),
        genre("animation", "Watch an animated film", "Animation", kids = true),
        genre("western", "Watch a western", "Western"),
        genre("music", "Watch a film full of music", "Music", kids = true),
        genre("science-fiction", "Watch a science fiction film", "Science Fiction", "bolt"),
        genre("romance", "Watch a romance", "Romance"),
        genre("crime", "Watch a crime film", "Crime"),
        genre("war", "Watch a war film", "War"),
        genre("mystery", "Watch a mystery", "Mystery"),
        genre("fantasy", "Watch a fantasy film", "Fantasy", "star", kids = true),
        genre("adventure", "Watch an adventure", "Adventure", "flag", kids = true, adults = false),
        genre("family", "Watch a family film", "Family", "star", kids = true, adults = false),
        // ---- Where it is from
        simple("not-english", "world", "Watch a film not in English", "subtitles") { it, _ -> it.film && it.originalLanguage != null && !it.originalLanguage.startsWith("en", ignoreCase = true) },
        newTo("new-language", "Watch something in a language new to you", "subtitles", ::lang),
        newTo("new-country", "Watch something from a country new to you", "globe") { it.countries },
        // ---- What others made of it
        simple("imdb-8", "score", "Watch a film scored 8 or more on IMDb", "star") { it, _ -> it.film && (it.ratingImdb ?: 0.0) >= 8.0 },
        simple("critics-90", "score", "Watch a film with 90% or more on the Tomatometer", "thumb") { it, _ -> it.film && (it.ratingRtCritic ?: 0) >= 90 },
        simple("underdog", "score", "Watch a film scored under 6 on IMDb", "thumb") { it, _ -> it.film && (it.ratingImdb ?: 10.0).let { s -> s > 0.0 && s < 6.0 } },
        // ---- Series
        Template("finish-series", "series", adults = true, kids = false) { f, _ ->
            val pool = f.shelf.filter { it.isSeries }
            if (pool.size < MIN_POOL) null
            else Drawn("finish-series", "series", "Finish a series you started", "tv", 1,
                counts = { c -> c.plays.filter { it.isSeries && (it.played || c.card(it).played) } },
                have = { _, by -> by.size },
                open = { _ ->
                    // The ones nearest their end first. With nothing begun, any series will do: it has to be begun and ended.
                    val begun = pool.filter { !it.played && (it.userState?.watchedCount ?: 0) > 0 }.sortedBy { it.userState?.unplayedCount ?: Int.MAX_VALUE }
                    begun.ifEmpty { best(pool) }.take(PICKS)
                })
        },
        simple("series-ended", "series", "Watch an episode of a series that has ended", "tv") { it, _ -> it.isSeries && it.showStatus.equals("Ended", ignoreCase = true) },
        simple("series-episode", "series", "Watch an episode of a series", "tv", adults = false, kids = true) { it, _ -> it.isSeries },
        // ---- The shelf itself
        simple("new-arrival", "shelf", "Watch something added in the last month", "gift", kids = true) { it, w ->
            it.addedAt?.take(10)?.let { d -> runCatching { LocalDate.parse(d) }.getOrNull() }?.let { d -> d >= w.monday.minus(31, DateTimeUnit.DAY) } == true
        },
        simple("long-wait", "shelf", "Watch a film that has waited a year on the shelf", "calendar") { it, w ->
            it.film && it.addedAt?.take(10)?.let { d -> runCatching { LocalDate.parse(d) }.getOrNull() }?.let { d -> d < w.monday.minus(365, DateTimeUnit.DAY) } == true
        },
        simple("in-4k", "shelf", "Watch a film in 4K", "grid") { it, _ -> it.film && it.overlay?.resolution.equals("4K", ignoreCase = true) },
        // ---- Sagas and the people who make films
        twoOf("saga-two", "Watch two films from one saga", "flag", kids = true) { it.sagas },
        twoOf("director-two", "Watch two films by one director", "reel", kids = false) { it.directors },
        Template("new-director", "makers", adults = true, kids = false) { f, _ ->
            val able = f.directors.filter { it.owned >= 1 }
            if (able.size < 2 || able.sumOf { it.owned } < MIN_POOL) null
            else {
                // A director counts as new while nothing of theirs was watched before this week.
                fun fresh(c: Ctx) = able.filter { r -> r.films().none { it.played && it.id !in c.playedNow } }
                Drawn("new-director", "makers", "Watch a film by a director you have never watched", "reel", 1,
                    counts = { c -> fresh(c).flatMap { it.films().map { s -> s.id } }.toSet().let { ids -> c.plays.filter { it.id in ids } } },
                    have = { _, by -> by.size },
                    open = { c -> best(fresh(c).flatMap { it.films() }.distinctBy { it.id }) })
            }
        },
        // ---- Habits: any title counts, it is how the week is spent
        Template("three-days", "habit", adults = true, kids = true) { f, _ ->
            if (f.shelf.size < MIN_POOL) null
            else Drawn("three-days", "habit", "Watch something on three different days", "calendar", 3,
                counts = { c -> c.plays.distinctBy { c.days[it.id] } }, have = { _, by -> by.size }, open = { best(f.shelf) })
        },
        Template("three-genres", "habit", adults = true, kids = false) { f, _ ->
            val films = f.shelf.filter { it.film && it.genres.isNotEmpty() }
            if (films.size < MIN_POOL || films.map { it.genres.first() }.distinct().size < 3) null
            else Drawn("three-genres", "habit", "Watch films of three different genres", "grid", 3,
                counts = { c -> c.plays.map(c::card).filter { it.film && it.genres.isNotEmpty() }.distinctBy { it.genres.first() } },
                have = { _, by -> by.size },
                open = { c -> val seen = c.plays.map(c::card).mapNotNull { it.genres.firstOrNull() }.toSet(); best(films.filter { it.genres.first() !in seen }) })
        },
        Template("weekend-double", "habit", adults = true, kids = false) { f, _ ->
            val films = f.shelf.filter { it.film }
            if (films.size < MIN_POOL) null
            else Drawn("weekend-double", "habit", "Watch two films at the weekend", "crown", 2,
                counts = { c -> c.plays.filter { c.card(it).film && (c.days[it.id]?.dayOfWeek?.isoDayNumber ?: 0) >= 6 } }, have = { _, by -> by.size }, open = { best(films) })
        },
        Template("film-and-series", "habit", adults = true, kids = true) { f, _ ->
            if (f.shelf.count { it.film } < MIN_POOL || f.shelf.none { it.isSeries }) null
            else Drawn("film-and-series", "habit", "Watch a film and an episode of a series", "play", 2,
                counts = { c -> listOfNotNull(c.plays.firstOrNull { c.card(it).film }, c.plays.firstOrNull { it.isSeries || it.isEpisode }) },
                have = { _, by -> by.size },
                open = { c ->
                    val film = c.plays.any { c.card(it).film }; val series = c.plays.any { it.isSeries || it.isEpisode }
                    best(f.shelf.filter { (it.film && !film) || (it.isSeries && !series) })
                })
        },
    )

    /** How many quests a profile of this kind can ever be given: the size of its pool. */
    fun poolSize(kids: Boolean): Int = templates.count { if (kids) it.kids else it.adults }

    /** FNV-1a over the letters, the same on every device: what orders the pool in a week. */
    private fun rank(seed: String): Long {
        var h = -0x340d631b7bdddcdbL
        for (c in seed) { h = h xor c.code.toLong(); h *= 0x100000001b3L }
        return h
    }

    /**
     * The quests the shelf can answer in [week], in the week's own order. The order comes from the
     * week and the quest's name alone, so two profiles on one shelf walk the same list.
     */
    private fun drawn(f: QuestFacts, week: IsoWeek): List<Drawn> =
        templates.filter { if (f.kids) it.kids else it.adults }
            .sortedWith(compareBy<Template> { rank("${week.key}|${if (f.kids) "kids" else "all"}|${it.id}") }.thenBy { it.id })
            .mapNotNull { it.make(f, week) }

    /** The ids of the three quests of [week] on this shelf: one of a kind while the shelf allows it. */
    fun draw(f: QuestFacts, week: IsoWeek): List<String> = pick(drawn(f, week)).map { it.id }

    private fun pick(able: List<Drawn>): List<Drawn> {
        val out = ArrayList<Drawn>()
        for (d in able) if (out.size < PER_WEEK && out.none { it.group == d.group }) out += d
        for (d in able) if (out.size < PER_WEEK && d !in out) out += d
        return out
    }

    /**
     * The week [today] lies in, for one profile. [saved] is [QuestWeek.saved] from an earlier look at
     * the same week: those three stand, whatever has reached the shelf since. Another week's line,
     * or a quest the shelf can no longer answer, draws afresh.
     */
    fun week(f: QuestFacts, today: LocalDate, zone: TimeZone, saved: String = ""): QuestWeek {
        val week = IsoWeek.of(today)
        val able = drawn(f, week)
        val kept = saved.split(":", limit = 2).takeIf { it.size == 2 && it[0] == week.key }?.get(1)?.split(",")?.filter { it.isNotBlank() }.orEmpty()
            .map { id -> able.firstOrNull { it.id == id } }
        val three = if (kept.size == PER_WEEK && kept.all { it != null }) kept.filterNotNull() else pick(able)
        val c = Ctx(f, week, zone)
        return QuestWeek(week, three.map { d ->
            val by = d.counts(c)
            val have = minOf(d.need, d.have(c, by))
            Quest(d.id, d.name, d.icon, d.need, have, if (have >= d.need) emptyList() else d.open(c), by.take(d.need))
        })
    }

    /** One quiet line for the Lounge's tile. It never asks for anything. */
    fun line(week: QuestWeek?, stamps: String): String = when {
        week == null -> "Three small challenges a week"
        week.quests.isEmpty() -> "Quests begin on a fuller shelf"
        week.stamped -> QuestBook.currentRun(QuestBook.add(stamps, week.week), week.week).let { if (it > 1) "This week is stamped. $it weeks running" else "This week is stamped" }
        week.done == 0 -> if (week.quests.size == 1) "1 quest this week" else "${week.quests.size} quests this week"
        else -> "${week.done} of ${week.quests.size} done this week"
    }

    /** "3 stamps. Longest run: 2 weeks." */
    fun stampLine(stamps: String): String {
        val n = QuestBook.count(stamps)
        val run = QuestBook.longestRun(stamps)
        return when (n) {
            0 -> "No stamps yet. Three of three stamps the week."
            1 -> "1 stamp so far."
            else -> "$n stamps. Longest run: $run ${if (run == 1) "week" else "weeks"}."
        }
    }
}
