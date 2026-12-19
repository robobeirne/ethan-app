package app.aurora.silo.lounge

import app.aurora.silo.Item
import app.aurora.silo.discover.SagaRoad
import kotlinx.datetime.TimeZone

/** One badge: what it asks for and how far the profile is. [icon] names a drawing the app holds. */
data class Badge(val id: String, val name: String, val how: String, val icon: String, val have: Int, val need: Int) {
    val earned: Boolean get() = have >= need
    val progress: Float get() = if (need <= 0) 1f else (have.toFloat() / need).coerceIn(0f, 1f)
    /** "18 of 25", or nothing for a badge that takes a single act. */
    val count: String? get() = if (need > 1 && !earned) "$have of $need" else null
}

/** What the badges are counted from. History is Silo's: one card for each film and series. */
data class BadgeFacts(
    val history: List<Item>,
    val ratings: Int = 0,
    val roads: List<SagaRoad> = emptyList(),
    val doors: Int = 0,
    val nights: Int = 0,
)

object Badges {
    fun all(f: BadgeFacts, zone: TimeZone): List<Badge> {
        val p = plays(f.history, zone)
        val items = f.history
        val byDay = p.groupingBy { it.date }.eachCount()
        val foreign = items.count { it.originalLanguage != null && !it.originalLanguage.startsWith("en", ignoreCase = true) }
        return listOf(
            Badge("first", "Opening Night", "Watch your first title", "play", items.size, 1),
            Badge("regular", "Regular", "Watch 25 titles", "film", items.size, 25),
            Badge("century", "Century Club", "Watch 100 titles", "star", items.size, 100),
            Badge("series", "Box Set Devotee", "Watch 10 series", "tv", items.count { it.isSeries || it.isEpisode }, 10),
            Badge("genres", "Genre Hopper", "Watch titles from 8 genres", "grid", items.flatMap { it.genres }.distinct().size, 8),
            Badge("decades", "Time Traveller", "Watch titles from 5 decades", "clock", items.mapNotNull { it.year?.div(10) }.distinct().size, 5),
            Badge("classic", "Old Soul", "Watch 5 titles made before 1980", "reel", items.count { (it.year ?: 9999) < 1980 }, 5),
            Badge("world", "World Tour", "Watch titles from 5 countries", "globe", items.flatMap { it.countries }.distinct().size, 5),
            Badge("subtitles", "Subtitles On", "Watch 5 titles not in English", "subtitles", foreign, 5),
            Badge("marathon", "Marathon", "Watch 3 titles in one day", "bolt", byDay.values.maxOrNull() ?: 0, 3),
            Badge("streak", "Seven Nights", "Watch something 7 days running", "calendar", longestStreak(byDay.keys), 7),
            Badge("owl", "Night Owl", "Start 5 titles after 11 at night", "moon", p.count { it.late }, 5),
            Badge("critic", "Critic", "Rate 10 titles", "thumb", f.ratings, 10),
            Badge("pathfinder", "Pathfinder", "Start 3 sagas", "flag", f.roads.count { it.started }, 3),
            Badge("saga", "Road's End", "Finish a saga", "trophy", f.roads.count { it.complete }, 1),
            Badge("host", "Host", "Crown 5 Movie Night winners", "crown", f.nights, 5),
            Badge("advent", "Door Opener", "Open 12 advent doors", "gift", f.doors, 12),
        )
    }
}
