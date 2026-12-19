package app.aurora.silo.lounge

import app.aurora.silo.Chapter
import app.aurora.silo.Item
import kotlinx.datetime.LocalTime

/** Whether a film holds a scene during or after its credits, as its keywords tell. */
enum class Stinger(val note: String?) {
    None(null),
    During("Stay seated: there's a scene during the credits."),
    After("Stay seated: there's a scene after the credits."),
    Both("Stay seated: there are scenes during and after the credits.");

    companion object {
        private val during = setOf("duringcreditsstinger", "mid-credits scene", "mid credits scene", "during credits stinger")
        private val after = setOf("aftercreditsstinger", "post-credits scene", "post credits scene", "after credits stinger")

        /** Reads the keywords film databases use for credit scenes. A film without them tells nothing either way. */
        fun of(item: Item): Stinger {
            val words = item.keywords.map { it.trim().lowercase() }
            val d = words.any { it in during }
            val a = words.any { it in after }
            return when { d && a -> Both; a -> After; d -> During; else -> None }
        }
    }
}

/** A break in a long film. */
object Intermission {
    /** Films this long, in seconds, are offered a break: two and a half hours. */
    const val LONG_FILM = 150 * 60

    /**
     * The second to offer the break at, or null for a film too short to need one. A chapter
     * that starts between 40% and 60% of the way through is the natural place; the one
     * nearest the middle wins. Without one, the break falls at the middle itself.
     */
    fun at(durationSeconds: Double, chapters: List<Chapter>): Double? {
        if (durationSeconds < LONG_FILM) return null
        val mid = durationSeconds / 2
        val near = chapters.map { it.start }.filter { it in durationSeconds * 0.4..durationSeconds * 0.6 }.minByOrNull { kotlin.math.abs(it - mid) }
        return near ?: mid
    }
}

/** Sleep timer choices. */
object SleepTimer {
    /** Minutes offered, after Off. */
    val minutes = listOf(15, 30, 45, 60, 90)
    /** The picture dims over this many seconds before the timer stops it. */
    const val FADE_SECONDS = 45

    /** 0 to 1: how dark the picture is with [leftMs] to go. */
    fun dim(leftMs: Long): Float = if (leftMs >= FADE_SECONDS * 1000L) 0f else (1f - leftMs / (FADE_SECONDS * 1000f)).coerceIn(0f, 1f)

    fun label(leftMs: Long): String {
        val m = ((leftMs + 59_999) / 60_000).coerceAtLeast(1)
        return if (m == 1L) "1 minute" else "$m minutes"
    }
}

/** Clock times for the player. */
object ShowTimes {
    private fun hm(t: LocalTime) = t.hour.toString().padStart(2, '0') + ":" + t.minute.toString().padStart(2, '0')

    fun clock(now: LocalTime): String = hm(now)

    /** "Ends 22:58": when the film finishes at [speed], from [now] with [leftSeconds] to go. */
    fun endsAt(now: LocalTime, leftSeconds: Double, speed: Float = 1f): String =
        "Ends " + hm(LocalTime.fromSecondOfDay(((now.toSecondOfDay() + (leftSeconds / speed.coerceAtLeast(0.25f)).toLong().coerceAtLeast(0)) % 86_400).toInt()))
}

/** A second film to follow the one just watched. */
object SecondFeature {
    private fun directors(i: Item) = i.crew.filter { it.job.equals("Director", ignoreCase = true) }.map { it.name }.toSet()

    /** How well [other] follows [seen]: the same director counts most, then shared genres and themes. */
    fun score(seen: Item, other: Item): Double {
        var s = 0.0
        if (directors(seen).intersect(directors(other)).isNotEmpty()) s += 5.0
        s += seen.genres.intersect(other.genres.toSet()).size * 1.0
        s += seen.keywords.map { it.lowercase() }.intersect(other.keywords.map { it.lowercase() }.toSet()).size * 0.5
        val y1 = seen.year; val y2 = other.year
        if (y1 != null && y2 != null && kotlin.math.abs(y1 - y2) <= 5) s += 0.5
        s += ((other.ratingImdb ?: other.ratingTmdb ?: 6.0) - 6.0).coerceIn(-1.0, 2.0) * 0.5
        return s
    }

    /** The best unwatched film in [pool] to put on after [seen], and why. Null when nothing shares a thread with it. */
    fun pick(seen: Item, pool: List<Item>): Pair<Item, String>? {
        val best = pool.asSequence()
            .filter { it.id != seen.id && it.type == "movie" && !it.played && it.progress == null }
            .map { it to score(seen, it) }
            .filter { it.second >= 2.0 }
            .maxWithOrNull(compareBy<Pair<Item, Double>> { it.second }.thenBy { it.first.id })?.first ?: return null
        val shared = directors(seen).intersect(directors(best)).firstOrNull()
        val genres = seen.genres.filter { it in best.genres }.take(2)
        val why = when {
            shared != null -> "Also directed by $shared"
            genres.size == 2 -> "More ${genres[0].lowercase()} and ${genres[1].lowercase()}"
            genres.size == 1 -> "More ${genres[0].lowercase()}"
            else -> "A good fit after ${seen.title}"
        }
        return best to why
    }
}

/** A film picked for you, its name kept back until it starts. */
data class BlindTicket(val item: Item, val clues: List<String>) {
    companion object {
        private val dull = setOf("based on novel or book", "sequel", "duringcreditsstinger", "aftercreditsstinger", "woman director", "based on true story", "remake")

        /** The film behind ticket number [n] of the day: unwatched, in the order [ranked] gave. */
        fun draw(ranked: List<Item>, seed: Long, n: Int = 0, among: Int = 30): BlindTicket? {
            val pool = ranked.filter { it.type == "movie" && !it.played && it.progress == null }.take(among)
            if (pool.isEmpty()) return null
            val order = pool.shuffled(kotlin.random.Random(seed))
            val item = order[n.mod(order.size)]
            return BlindTicket(item, clues(item))
        }

        /** What the ticket gives away: age rating, length, the decade, genres and up to three themes. Never the name, cast or plot. */
        fun clues(item: Item): List<String> = buildList {
            item.contentRating?.takeIf { it.isNotBlank() }?.let { add("Rated $it") }
            val mins = (item.totalSeconds / 60).toInt()
            if (mins > 0) add(if (mins >= 60) "${mins / 60}h ${mins % 60}m" else "${mins}m")
            item.year?.let { add("From the ${it / 10 * 10}s") }
            if (item.genres.isNotEmpty()) add(item.genres.take(2).joinToString(" and "))
            val name = item.title.lowercase()
            item.keywords.map { it.trim() }.filter { k -> k.isNotBlank() && k.lowercase() !in dull && k.length <= 24 && k.lowercase().split(' ').none { it.length > 3 && it in name } }
                .take(3).takeIf { it.isNotEmpty() }?.let { add("Clues: " + it.joinToString(", ")) }
        }
    }
}

/** The name over the door: shown for a moment before a film starts. */
object House {
    /** Choices for Settings, in order. The first two take the profile's name. */
    val choices = listOf("name", "picture", "roxy", "palace", "electric", "rialto", "off")

    /** The cinema's name for [choice], or null when the ident is off. */
    fun name(choice: String, profile: String?): String? {
        val who = profile?.trim()?.takeIf { it.isNotEmpty() }
        return when (choice) {
            "name" -> if (who != null) possessive(who) + " Cinema" else "Home Cinema"
            "picture" -> if (who != null) "The $who Picture House" else "The Picture House"
            "roxy" -> "The Roxy"
            "palace" -> "The Palace"
            "electric" -> "The Electric"
            "rialto" -> "The Rialto"
            else -> null
        }
    }

    private fun possessive(name: String) = if (name.endsWith("s", ignoreCase = true)) "$name'" else "$name's"

    /** "PG-13 · 2h 14m · 2019": what the certificate card says under the film's name. */
    fun certificate(item: Item): String = listOfNotNull(
        item.contentRating?.takeIf { it.isNotBlank() },
        (item.totalSeconds / 60).toInt().takeIf { it > 0 }?.let { if (it >= 60) "${it / 60}h ${it % 60}m" else "${it}m" },
        item.year?.toString(),
    ).joinToString(" · ")
}
