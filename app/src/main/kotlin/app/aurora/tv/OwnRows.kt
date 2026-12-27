package app.aurora.tv

import app.aurora.tv.ui.nav.BrowseFilter

/**
 * A Home row the profile made: a filter, a card shape and a name. An empty [name] means the
 * row is named after its filter, so the name follows every change to it.
 */
data class OwnRow(val name: String, val filter: BrowseFilter, val posters: Boolean = false) {
    fun title(library: String? = null): String = name.ifBlank { OwnRows.autoName(filter, library) }
}

/** The profile's own Home rows, kept on this Fire TV with the profile's other settings. */
object OwnRows {
    const val MAX = 8
    /** Home section ids of own rows start with this, then the row's place in the list. */
    const val ID = Brand.KEY + "-own-"
    /** Cards an own row loads for Home. Its "See all" tile opens the rest. */
    const val SHOWN = 30
    const val TYPE = "own_row"
    const val TYPE_POSTERS = "own_row_posters"
    private const val ROW = '\u001e'
    private const val PART = '\u001d'

    val sorts = listOf(
        "added_at" to "Recently added",
        "release_date" to "Newest release",
        "rating_imdb" to "Top rated on IMDb",
        "title" to "A to Z",
        "random" to "A different mix each visit",
    )

    fun parse(saved: String): List<OwnRow> = saved.split(ROW).mapNotNull { r ->
        val p = r.split(PART)
        if (p.size < 2) return@mapNotNull null
        val f = BrowseFilter.decode(p[1]) ?: return@mapNotNull null
        OwnRow(p[0].trim(), f, p.getOrNull(2) == "p")
    }.take(MAX)

    fun save(rows: List<OwnRow>): String =
        rows.take(MAX).joinToString(ROW.toString()) { listOf(it.name.filter { c -> c >= ' ' }, it.filter.encode(), if (it.posters) "p" else "").joinToString(PART.toString()) }

    /** [saved] with [row] at [index], or added at the end when [index] is past it. */
    fun put(saved: String, index: Int, row: OwnRow): String {
        val l = parse(saved).toMutableList()
        if (index in l.indices) l[index] = row else l += row
        return save(l)
    }

    fun remove(saved: String, index: Int): String = save(parse(saved).filterIndexed { i, _ -> i != index })

    /** [saved] with the row at [index] one place up or down. */
    fun move(saved: String, index: Int, by: Int): String {
        val l = parse(saved).toMutableList()
        val to = index + by
        if (index !in l.indices || to !in l.indices) return saved
        l.add(to, l.removeAt(index))
        return save(l)
    }

    /** The row's place from a Home section id, or null for any other row. */
    fun indexOf(sectionId: String): Int? = sectionId.takeIf { it.startsWith(ID) }?.removePrefix(ID)?.toIntOrNull()

    /**
     * A name read from the filter: "Top rated unwatched comedy films from the 1990s".
     * The sort leads, then play state, genre and kind, then decade, score and library.
     */
    fun autoName(f: BrowseFilter, library: String? = null): String {
        val kind = when (f.type) { "movie" -> "films"; "series" -> "series"; else -> "films and series" }
        val state = when (f.watched) { "unwatched" -> "unwatched"; "watched" -> "watched"; "inprogress" -> "part-watched"; else -> null }
        val core = listOfNotNull(state, f.genre?.lowercase(), kind).joinToString(" ")
        val lead = when (f.sort) {
            "added_at" -> "Recently added $core"
            "release_date" -> "Newest $core"
            "rating_imdb", "rating_tmdb" -> "Top rated $core"
            "random" -> "A mix of $core"
            else -> core.replaceFirstChar { it.uppercase() }
        }
        val tail = listOfNotNull(
            f.decade?.let { "from the ${it}s" },
            f.minImdb?.let { "with IMDb ${if (it % 1.0 == 0.0) it.toInt().toString() else it.toString()} and up" },
            f.tmdb?.substringBefore('-')?.toDoubleOrNull()?.let { "with TMDB ${if (it % 1.0 == 0.0) it.toInt().toString() else it.toString()} and up" },
            f.critics?.substringBefore('-')?.toIntOrNull()?.let { "with a Tomatometer of $it% and up" },
            f.scores?.let { "with " + app.aurora.silo.ScoreRules.of(it).words },
            library?.takeIf { f.libraryId != null }?.let { "in $it" },
            "A to Z".takeIf { f.sort == "title" },
        )
        return (listOf(lead) + tail).joinToString(" ").replace(" A to Z", ", A to Z")
    }
}
