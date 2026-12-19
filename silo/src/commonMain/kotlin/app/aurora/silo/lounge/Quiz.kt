package app.aurora.silo.lounge

import app.aurora.silo.Item
import kotlin.random.Random

enum class QuizKind { Picture, Tagline, Plot, Year, Director, First, Longest }

/** One question: four answers, one right. [image] is a backdrop to show; [detail] a line to read. */
data class Question(
    val kind: QuizKind,
    val prompt: String,
    val detail: String?,
    val image: String?,
    val choices: List<String>,
    val answer: Int,
    val about: Item,
)

/**
 * A film quiz written from the library itself: which film is this picture from, whose
 * tagline is this, which came first. Every question is about a film the household owns.
 */
object Quiz {
    const val ROUND = 10
    /** Seconds to answer. A right answer scores more the sooner it comes. */
    const val SECONDS = 20

    private fun directors(i: Item) = i.crew.filter { it.job.equals("Director", ignoreCase = true) }.map { it.name }

    /** Words of a title worth hiding in a plot line: not "the" or "of". */
    private fun nameWords(title: String) = title.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 2 && it.lowercase() !in setOf("the", "and", "for", "from", "with") }

    /** [text] with the film's own name blanked, so a plot line does not answer itself. */
    fun mask(text: String, title: String): String {
        var out = text
        nameWords(title).forEach { w -> out = out.replace(Regex("(?i)\\b" + Regex.escape(w) + "\\b"), "_____") }
        return out
    }

    /** Three other films to stand beside [right], near it in genre where the library allows. */
    private fun others(right: Item, films: List<Item>, rnd: Random, ok: (Item) -> Boolean = { true }): List<Item>? {
        val rest = films.filter { it.id != right.id && it.title != right.title && ok(it) }.distinctBy { it.title }
        if (rest.size < 3) return null
        val near = rest.filter { it.genres.any { g -> g in right.genres } }.shuffled(rnd)
        return (near + rest.shuffled(rnd)).distinctBy { it.id }.take(3)
    }

    private fun titled(kind: QuizKind, prompt: String, detail: String?, image: String?, right: Item, films: List<Item>, rnd: Random): Question? {
        val wrong = others(right, films, rnd) ?: return null
        val all = (wrong + right).shuffled(rnd)
        return Question(kind, prompt, detail, image, all.map { it.title }, all.indexOf(right), right)
    }

    private fun make(kind: QuizKind, film: Item, films: List<Item>, rnd: Random): Question? = when (kind) {
        QuizKind.Picture -> (film.backdropUrl ?: film.backdropUrls.firstOrNull())?.let { titled(kind, "Which film is this?", null, it, film, films, rnd) }
        QuizKind.Tagline -> film.tagline?.takeIf { t -> t.length >= 8 && nameWords(film.title).none { t.contains(it, ignoreCase = true) } }
            ?.let { titled(kind, "Whose tagline is this?", "“$it”", null, film, films, rnd) }
        QuizKind.Plot -> film.overview?.takeIf { it.length >= 60 }?.let { titled(kind, "Which film is this?", mask(it, film.title), null, film, films, rnd) }
        QuizKind.Year -> film.year?.let { y ->
            val shifts = listOf(-7, -4, -2, -1, 1, 2, 3, 5, 8).shuffled(rnd)
            val wrong = shifts.map { y + it }.filter { it <= 2026 }.distinct().take(3)
            if (wrong.size < 3) null else {
                val all = (wrong + y).shuffled(rnd).sorted()
                Question(kind, "When did ${film.title} come out?", null, film.backdropUrl, all.map { it.toString() }, all.indexOf(y), film)
            }
        }
        QuizKind.Director -> directors(film).firstOrNull()?.let { d ->
            val names = films.flatMap(::directors).distinct().filter { it !in directors(film) }.shuffled(rnd).take(3)
            if (names.size < 3) null else {
                val all = (names + d).shuffled(rnd)
                Question(kind, "Who directed ${film.title}?", null, film.backdropUrl, all, all.indexOf(d), film)
            }
        }
        QuizKind.First -> film.year?.let { y ->
            // Three films from clearly later years, so the answer is not a coin toss.
            val wrong = others(film, films, rnd) { (it.year ?: 0) >= y + 2 }
            wrong?.let { w -> val all = (w + film).shuffled(rnd); Question(kind, "Which of these came out first?", null, null, all.map { it.title }, all.indexOf(film), film) }
        }
        QuizKind.Longest -> film.totalSeconds.takeIf { it > 0 }?.let { len ->
            val wrong = others(film, films, rnd) { it.totalSeconds > 0 && it.totalSeconds <= len - 10 * 60 }
            wrong?.let { w -> val all = (w + film).shuffled(rnd); Question(kind, "Which of these runs longest?", null, null, all.map { it.title }, all.indexOf(film), film) }
        }
    }

    /**
     * [count] questions for [seed], no film asked about twice and the kinds mixed. A small or
     * bare library gets the kinds it can carry. Fewer than four films make no quiz.
     */
    fun round(films: List<Item>, seed: Long, count: Int = ROUND): List<Question> {
        val pool = films.filter { it.type == "movie" && it.title.isNotBlank() }.distinctBy { it.title }
        if (pool.size < 4) return emptyList()
        val rnd = Random(seed)
        val out = ArrayList<Question>()
        val used = HashSet<String>()
        // Pictures lead: two in five. The rest take turns.
        val kinds = listOf(QuizKind.Picture, QuizKind.Tagline, QuizKind.Year, QuizKind.Picture, QuizKind.First, QuizKind.Plot, QuizKind.Director, QuizKind.Picture, QuizKind.Longest, QuizKind.Picture)
        var turn = 0
        var misses = 0
        while (out.size < count && misses < kinds.size * 3) {
            val kind = kinds[turn++ % kinds.size]
            val q = pool.shuffled(rnd).asSequence().filter { it.id !in used }.take(12).mapNotNull { make(kind, it, pool, rnd) }.firstOrNull()
            if (q == null) { misses++; continue }
            used += q.about.id
            out += q
        }
        return out
    }

    /** Points for one answer: 100 for a right one, and up to 100 more for speed. */
    fun points(right: Boolean, secondsLeft: Int): Int = if (!right) 0 else 100 + (secondsLeft.coerceIn(0, SECONDS) * 100 / SECONDS)

    /** A word for the round, by how many were right. */
    fun verdict(right: Int, of: Int): String = when {
        of <= 0 -> ""
        right == of -> "Flawless. You own this library."
        right * 10 >= of * 8 -> "Projectionist grade."
        right * 10 >= of * 6 -> "A solid night at the pictures."
        right * 10 >= of * 4 -> "Half the reel. Watch more films."
        else -> "Homework: your own shelf."
    }
}
