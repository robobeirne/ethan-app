package app.aurora.silo.lounge

import app.aurora.silo.Item
import kotlin.random.Random

/** A channel made from the library: a number, a name and the films it shows in turn. */
data class Channel(val id: String, val number: Int, val name: String, val blurb: String, val films: List<Item>) {
    /** One full turn of the channel, in seconds. */
    val cycleSeconds: Long get() = films.sumOf { Channels.length(it) }
}

/** One showing: a film with the second it starts and ends, on the clock. */
data class Programme(val item: Item, val start: Long, val end: Long) {
    val seconds: Long get() = end - start
}

/** What a channel shows at one moment: the film on air, how far in it is, and what follows. */
data class Tuned(val channel: Channel, val now: Programme, val offsetSeconds: Long, val next: Programme) {
    /** 0 to 1: how much of the film on air has gone by. */
    val fraction: Float get() = if (now.seconds > 0) (offsetSeconds.toFloat() / now.seconds).coerceIn(0f, 1f) else 0f
    val leftSeconds: Long get() = (now.seconds - offsetSeconds).coerceAtLeast(0)
}

/**
 * Television from a film library, with no schedule kept anywhere. A channel's films play in
 * a shuffled order that only the clock decides, so every screen in the house, asked at the
 * same second, finds the same film at the same point. Tuning in lands mid-film, as it would
 * on air. Each turn through a channel shuffles anew.
 */
object Channels {
    /** Too few films make a channel repeat within the evening. */
    const val MIN_FILMS = 6
    const val MAX_CHANNELS = 12
    /** 1 January 2026, 00:00 UTC: where every channel's first turn began. */
    private const val ANCHOR = 1_767_225_600L

    /** A film's length on air, whole seconds. 0 when the library does not know it. */
    fun length(item: Item): Long = item.totalSeconds.toLong().coerceAtLeast(0)

    private fun usable(i: Item) = i.type == "movie" && length(i) >= 20 * 60
    private fun score(i: Item): Double = i.ratingImdb ?: i.ratingTmdb ?: 0.0

    private class Plan(val id: String, val name: String, val blurb: String, val pick: (Item) -> Boolean)

    private fun genre(i: Item, vararg names: String) = i.genres.any { g -> names.any { it.equals(g, ignoreCase = true) } }

    private val plans = listOf(
        Plan("premiere", "Premiere", "The best-scored films on your server") { score(it) >= 7.3 },
        Plan("thrill", "Thrill", "Thrillers, crime and mystery") { genre(it, "Thriller", "Crime", "Mystery") },
        Plan("laughs", "Laughs", "Comedy, all day") { genre(it, "Comedy") },
        Plan("action", "Action", "Action and adventure") { genre(it, "Action", "Adventure") },
        Plan("family", "Family", "Animation and family films") { genre(it, "Family", "Animation") },
        Plan("drama", "Drama", "Drama and romance") { genre(it, "Drama", "Romance") },
        Plan("beyond", "Beyond", "Science fiction and fantasy") { genre(it, "Science Fiction", "Sci-Fi", "Fantasy") },
        Plan("fright", "Fright", "Horror, after dark and before") { genre(it, "Horror") },
        Plan("world", "World", "Films not in English") { l -> l.originalLanguage?.let { it.isNotBlank() && !it.startsWith("en", ignoreCase = true) } == true },
        Plan("vault", "The Vault", "Films from before 1990") { (it.year ?: 9999) < 1990 },
        Plan("shorts", "Short Cuts", "Everything under 100 minutes") { length(it) in 1 until 100 * 60 },
        Plan("real", "Real", "Documentaries") { genre(it, "Documentary") },
    )

    /**
     * The channels this library fills: each needs [MIN_FILMS] films with a known length.
     * A last channel, Everything, shows the lot. What a profile has watched plays no part,
     * so every profile and every screen gets the same channels.
     */
    fun build(films: List<Item>): List<Channel> {
        val pool = films.filter(::usable).distinctBy { it.id }
        val made = plans.mapNotNull { p -> pool.filter(p.pick).takeIf { it.size >= MIN_FILMS }?.let { Triple(p, it, 0) } }.take(MAX_CHANNELS - 1)
        val all = if (pool.size >= MIN_FILMS) listOf(Triple(Plan("all", "Everything", "Every film on your server, in no order at all") { true }, pool, 0)) else emptyList()
        return (made + all).mapIndexed { n, (p, list, _) -> Channel(p.id, n + 1, p.name, p.blurb, list.sortedBy { it.id }) }
    }

    /** The order of one turn: a shuffle only the channel and the turn's number decide. */
    private fun order(channel: Channel, turn: Long): List<Item> {
        val list = channel.films.shuffled(Random(channel.id.hashCode() * 31L + turn))
        // A turn never opens with the film that closed the one before.
        if (turn > 0 && list.size > 1) {
            val before = channel.films.shuffled(Random(channel.id.hashCode() * 31L + turn - 1)).last()
            if (list.first().id == before.id) return list.drop(1) + list.first()
        }
        return list
    }

    /** What [channel] shows at [at], seconds since 1970. Null for a channel with nothing to show. */
    fun tune(channel: Channel, at: Long): Tuned? {
        val cycle = channel.cycleSeconds
        if (cycle <= 0 || channel.films.isEmpty()) return null
        val since = (at - ANCHOR).coerceAtLeast(0)
        val turn = since / cycle
        var t = ANCHOR + turn * cycle
        val list = order(channel, turn)
        for ((n, film) in list.withIndex()) {
            val end = t + length(film)
            if (at < end) {
                val now = Programme(film, t, end)
                val following = list.getOrNull(n + 1) ?: order(channel, turn + 1).first()
                return Tuned(channel, now, at - t, Programme(following, end, end + length(following)))
            }
            t = end
        }
        return null
    }

    /** The next [count] showings on [channel] from [at], the one on air first. */
    fun guide(channel: Channel, at: Long, count: Int = 4): List<Programme> {
        val out = ArrayList<Programme>()
        var t = at
        while (out.size < count) {
            val tuned = tune(channel, t) ?: break
            out += tuned.now
            t = tuned.now.end
        }
        return out
    }

    /** The channel above or below [id] in the list, round the ends. */
    fun neighbour(channels: List<Channel>, id: String, up: Boolean): Channel? {
        if (channels.isEmpty()) return null
        val i = channels.indexOfFirst { it.id == id }
        if (i < 0) return channels.first()
        return channels[(i + (if (up) 1 else -1) + channels.size) % channels.size]
    }

    /**
     * Where to start a film joined [offsetSeconds] in: from the top when it has only just
     * begun, else at that second. Null when it has under two minutes left: the caller waits
     * for the next film instead.
     */
    fun joinAt(tuned: Tuned): Double? = when {
        tuned.leftSeconds < 120 -> null
        tuned.offsetSeconds < 90 -> 0.0
        else -> tuned.offsetSeconds.toDouble()
    }
}
