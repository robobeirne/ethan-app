package app.aurora.silo.title

import app.aurora.silo.ExternalRating
import app.aurora.silo.Item
import app.aurora.silo.ScoreSource
import app.aurora.silo.today
import kotlinx.datetime.LocalDate

/** The one word a title page may say about a title. [why] is the rule, for a screen reader and for Settings. */
enum class Verdict(val label: String, val why: String) {
    CancelledTooSoon("Cancelled too soon", "Cancelled after three seasons or fewer, and well liked."),
    CultClassic("Cult classic", "More than 25 years old. Critics were lukewarm, audiences love it."),
    HiddenGem("Hidden gem", "Well rated, and few people have rated it."),
    Acclaimed("Acclaimed", "Critics and audiences both rate it very highly."),
    CrowdPleaser("Crowd-pleaser", "Audiences rate it far above the critics."),
    CriticsFavourite("Critics' favourite", "Critics rate it far above audiences."),
    Miniseries("Miniseries", "A finished story in one short season."),
}

/** How a series stands, whichever way a server spells it: Silo writes "returning", TMDB "Returning Series". */
enum class ShowState { Returning, InProduction, Upcoming, Ended, Cancelled;
    companion object {
        fun of(raw: String?): ShowState? = when (raw?.trim()?.lowercase()) {
            "returning", "returning series", "continuing" -> Returning
            "in_production", "in production", "pilot" -> InProduction
            "upcoming", "planned" -> Upcoming
            "ended" -> Ended
            "cancelled", "canceled" -> Cancelled
            else -> null
        }
    }
}

/**
 * At most one verdict for a title, from the scores and facts Silo holds. The first rule that fits wins,
 * in the order of [Verdict]: the rarer the verdict, the earlier it is tried. No rule fits: no verdict.
 *
 * Critics are the Tomatometer, audiences the Popcornmeter, both out of 100.
 *  - Cancelled too soon: a series Silo lists as cancelled, with one to three seasons, and an audience score of 80 or an IMDb score of 8.0.
 *  - Cult classic: out for [OLD] years or more, critics between 35 and 69, audiences at 80 or more.
 *  - Hidden gem: IMDb 7.5 or more from fewer than [FEW_VOTES] votes, and critics, where known, at 70 or more. Silo gives no
 *    vote counts: only MDBList does, so this verdict needs the viewer's own MDBList key.
 *  - Acclaimed: critics at 90 and audiences at 85. Without a Popcornmeter, IMDb 8.0 stands for audiences;
 *    without a Tomatometer, a Metascore of 81, which Metacritic calls universal acclaim, stands for critics.
 *  - Crowd-pleaser: audiences at 80 or more and 20 points above critics.
 *  - Critics' favourite: critics at 85 or more and 20 points above audiences.
 *  - Miniseries: a series Silo lists as ended, with one season of ten episodes at most.
 * The two rules that compare critics with audiences use the two Rotten Tomatoes scores alone: scores from
 * different sites are not on one scale.
 */
object Verdicts {
    const val OLD = 25
    const val FEW_VOTES = 20_000L

    fun of(item: Item, more: List<ExternalRating> = emptyList(), today: LocalDate = today()): Verdict? {
        if (item.isEpisode) return null
        fun score(s: ScoreSource): Double? = (more.firstOrNull { ScoreSource.of(it.source) == s } ?: item.allRatings.firstOrNull { ScoreSource.of(it.source) == s })?.score?.takeIf { it > 0 }
        val critics = score(ScoreSource.RtCritics) ?: item.ratingRtCritic?.toDouble()
        val audience = score(ScoreSource.RtAudience) ?: item.ratingRtAudience?.toDouble()
        val imdb = score(ScoreSource.Imdb) ?: item.ratingImdb?.takeIf { it > 0 }?.times(10)
        val meta = score(ScoreSource.Metacritic)
        val votes = (more + item.ratings).firstOrNull { ScoreSource.of(it.source) == ScoreSource.Imdb && it.votes != null }?.votes
        val state = if (item.isSeries) ShowState.of(item.showStatus) else null
        val year = item.year ?: (item.releaseDate ?: item.firstAirDate)?.take(4)?.toIntOrNull()
        return when {
            state == ShowState.Cancelled && (item.seasonCount ?: 0) in 1..3 && ((audience ?: 0.0) >= 80 || (imdb ?: 0.0) >= 80) -> Verdict.CancelledTooSoon
            year != null && today.year - year >= OLD && critics != null && critics in 35.0..69.0 && (audience ?: 0.0) >= 80 -> Verdict.CultClassic
            votes != null && votes in 1 until FEW_VOTES && (imdb ?: 0.0) >= 75 && (critics == null || critics >= 70) -> Verdict.HiddenGem
            (critics ?: meta?.takeIf { it >= 81 }?.let { 90.0 } ?: 0.0) >= 90 && (audience ?: imdb?.takeIf { it >= 80 }?.let { 85.0 } ?: 0.0) >= 85 -> Verdict.Acclaimed
            critics != null && audience != null && audience >= 80 && audience - critics >= 20 -> Verdict.CrowdPleaser
            critics != null && audience != null && critics >= 85 && critics - audience >= 20 -> Verdict.CriticsFavourite
            state == ShowState.Ended && item.seasonCount == 1 && (item.episodeCount ?: 0) in 1..10 -> Verdict.Miniseries
            else -> null
        }
    }
}
