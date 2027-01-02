package app.aurora.silo.lounge

import app.aurora.silo.Catalog
import app.aurora.silo.CatalogQuery
import app.aurora.silo.Item
import app.aurora.silo.Rules

/** What a viewer says to one card of the deck. */
enum class Swipe(val words: String, /** What is said once it is done. */ val said: String) { Seen("Seen it", "Seen it"), NotForMe("Not for me", "Not for me"), MyList("My List", "My List"), Skip("Skip", "Skipped") }

/** One answer given at a sitting. */
class Answer(val item: Item, val swipe: Swipe)

/**
 * One sitting of "Seen it?": up to [SeenDeck.SITTING] posters, one at a time. Every answer moves on to the next card. The last
 * answer is held back and not sent to the server until the one after it, or until the viewer leaves, so Undo has
 * nothing to take back there: Silo keeps a line in the watch history for every mark it was ever sent.
 */
class Sitting private constructor(val cards: List<Item>, val answers: List<Answer>) {
    constructor(cards: List<Item>) : this(cards, emptyList())

    /** The card on top, or null when the sitting is over. */
    val card: Item? get() = cards.getOrNull(answers.size)
    /** The card under it, drawn behind. */
    val next: Item? get() = cards.getOrNull(answers.size + 1)
    val over: Boolean get() = answers.size >= cards.size
    /** The answer Undo would take back. */
    val last: Answer? get() = answers.lastOrNull()
    /** The answer to send now: the one before the last. Null when there is none yet. */
    val due: Answer? get() = answers.getOrNull(answers.size - 2)

    fun answer(swipe: Swipe): Sitting = card?.let { Sitting(cards, answers + Answer(it, swipe)) } ?: this
    /** The last card back on top, its answer forgotten. */
    fun undo(): Sitting = if (answers.isEmpty()) this else Sitting(cards, answers.dropLast(1))

    fun count(swipe: Swipe): Int = answers.count { it.swipe == swipe }

    /** The closing card's words: "12 seen, 5 for My List, 3 not for you". */
    val summary: String get() {
        val parts = listOfNotNull(
            count(Swipe.Seen).takeIf { it > 0 }?.let { "$it seen" },
            count(Swipe.MyList).takeIf { it > 0 }?.let { "$it for My List" },
            count(Swipe.NotForMe).takeIf { it > 0 }?.let { "$it not for you" },
        )
        return if (parts.isEmpty()) "Nothing marked this time" else parts.joinToString(", ")
    }
}

/**
 * "Seen it?": films on the shelf the profile has said nothing about, the ones most people have seen first.
 * Silo has no count of how widely a film was seen, so a film counts as well known by its score, by how many
 * places score it, and by its age: a much-scored film of twenty years ago before last month's arrival.
 */
object SeenDeck {
    const val SITTING = 30
    /** Films read from the server to choose a sitting from. */
    private const val READ = 300
    /** Ids remembered as skipped, so a skipped card waits at the back. */
    const val KEPT = 400

    /** True for a title the profile has said nothing about: not watched, not begun, not in My List, not turned down. */
    fun open(item: Item): Boolean =
        !item.played && item.resumeSeconds <= 0.0 && item.userState?.inWatchlist != true && item.userState?.notInterested != true && item.userRating == null

    /** How likely it is that somebody has seen [item] already, for the order of the deck. */
    fun known(item: Item, thisYear: Int): Double {
        val score = (item.ratingImdb ?: item.ratingTmdb ?: item.ratings.firstOrNull()?.let { it.score / 10 } ?: 5.0).coerceIn(0.0, 10.0)
        val places = maxOf(item.ratings.size, listOfNotNull(item.ratingImdb, item.ratingTmdb, item.ratingRtCritic, item.ratingRtAudience).size).coerceAtMost(4)
        val age = item.year?.let { (thisYear - it).coerceIn(0, 30) } ?: 5
        // A film of this year or last has had little time to be seen anywhere.
        val fresh = if (item.year != null && thisYear - item.year <= 1) -0.8 else 0.0
        return score * 0.45 + places * 0.4 + age * 0.03 + fresh
    }

    /**
     * The cards of one sitting from [titles]: well known first, what was [skipped] before at the back, [SITTING] at most.
     * [skipped] are ids, the latest skip last.
     */
    fun deal(titles: List<Item>, skipped: List<String>, thisYear: Int, size: Int = SITTING): List<Item> {
        val waits = skipped.withIndex().associate { (i, id) -> id to i }
        return titles.asSequence().filter { !it.isEpisode && open(it) }.distinctBy { it.id }
            .sortedWith(compareBy<Item> { waits[it.id] ?: -1 }.thenByDescending { known(it, thisYear) }.thenBy { it.id })
            .take(size).toList()
    }

    /** The films a sitting is chosen from: unwatched, best scored first. */
    suspend fun shelf(catalog: Catalog): List<Item> =
        catalog.query(CatalogQuery(type = "movie", rules = listOf(Rules.watched(false)), sort = "rating_imdb", desc = true, limit = READ, skipTotal = true)).items

    /** [skipped] with the cards of [sitting] answered Skip put last and every other answered card taken out, cut to [KEPT]. */
    fun remember(skipped: List<String>, sitting: Sitting): List<String> {
        val answered = sitting.answers.mapTo(HashSet()) { it.item.id }
        return (skipped.filter { it !in answered } + sitting.answers.filter { it.swipe == Swipe.Skip }.map { it.item.id }).takeLast(KEPT)
    }

    /**
     * Sends one answer to Silo. Seen it marks the film watched. My List saves it. Not for me is Silo's own
     * "Not interested": the film stays in the library and leaves the recommendations, and My List keeps it under that name.
     * Skip sends nothing.
     */
    suspend fun send(catalog: Catalog, answer: Answer) {
        val id = answer.item.detailTarget
        when (answer.swipe) {
            Swipe.Seen -> catalog.setWatched(answer.item.id, true)
            Swipe.MyList -> catalog.setWatchlist(id, true)
            Swipe.NotForMe -> catalog.setNotInterested(id, true)
            Swipe.Skip -> Unit
        }
    }
}
