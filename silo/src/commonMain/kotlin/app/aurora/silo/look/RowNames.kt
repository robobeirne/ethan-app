package app.aurora.silo.look

/**
 * One way of writing the names above rows. Silo sends "Recently Added Movies", and the app's own pages say
 * "More like this": side by side they read as two hands. Known everyday words go small, names keep their
 * capitals, and whatever follows "Because you watched" is a title and stays as it is.
 */
object RowNames {
    private val small = ("a added again aired all an and as at because best by can carry coming continue critics day decide each ends episode episodes every everyone family fast favourites " +
        "favorites action adventure animated animation cartoons comedies comedy crime documentaries documentary drama dramas fantasy horror kids mysteries mystery romance romances sci-fi thriller thrillers war western westerns film films finish for foreign from fresh gems get great hidden highest hour hours household in international it just last lately latest left library like liked list listed long " +
        "loved loves made more most movie movies near new newest next night now of off on one or our over own people picked picks popular pictures rated rating recent recently recommended released " +
        "releases rewatch road saved season seasons series server short short-lived shorts show shows similar soon started still suggested tell the these things this time title titles to today tonight " +
        "top trending tv under unfinished unwatched up upcoming view viewed want watch watched watching week weekend what with worth year years you you're you've your").split(' ').toSet() - "tv"
    /** What comes after these is somebody's name or a title. */
    private val before = listOf("because you watched ", "because you liked ", "because you loved ", "more like ", "inspired by ", "similar to ", "from ", "starring ", "directed by ")

    fun plain(title: String): String {
        val lower = title.lowercase()
        val stop = before.firstOrNull { lower.startsWith(it) && !lower.startsWith("more like this") && !lower.startsWith("from your") }?.length ?: title.length
        // "Because you enjoy" is followed by a kind of story, never by a name.
        if (lower.startsWith("because you enjoy ")) return title.take(1) + lower.drop(1)
        var first = true; var name = false
        val head = Regex("[\\p{L}\\p{N}'’-]+").replace(title.take(stop)) { m ->
            val w = m.value
            // Capitals throughout ("TV", "HBO") are a name of their own.
            // "Harbour Pictures" is a studio: after a name the word belongs to it.
            val whole = first || w.lowercase() !in small || (w.length > 1 && w == w.uppercase()) || (name && w.lowercase() == "pictures")
            val out = if (whole) w else w.replaceFirstChar { it.lowercase() }
            name = w.lowercase() !in small && w.first().isUpperCase()
            first = false
            out
        }
        return head + title.drop(stop)
    }
}
