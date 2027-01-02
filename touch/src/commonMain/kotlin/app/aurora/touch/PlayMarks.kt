package app.aurora.touch

import app.aurora.silo.MarkerSegment
import app.aurora.silo.PlayRequest
import app.aurora.silo.StartedPlayback
import app.aurora.silo.lounge.AutoSkip
import app.aurora.silo.lounge.NextUp

/**
 * The skip and next-episode rules both touch players follow, as the Fire TV does: a Skip button over
 * each marked intro and recap, skips the profile asked for, and the Next Up card at the end credits
 * or at Silo's "Next Up opens" time.
 */
class PlayMarks(st: StartedPlayback, /** Marks from TheIntroDB, for the gaps in Silo's own. */ crowd: List<MarkerSegment> = emptyList()) {
    /** Every marked range in source order. Older servers send one range of each kind. */
    val segments: List<MarkerSegment>
    /** The last credits range: Next Up opens there, so it gets no Skip button. */
    private val endCredits: MarkerSegment?
    private val creditsStart: Double?
    private val skipped = mutableSetOf<String>()

    init {
        val v = st.playing
        val w = st.watch
        val intro = v.intro ?: w.intro
        val recap = v.recap ?: w.recap
        segments = app.aurora.silo.titles.CrowdRules.fill(v.markerSegments.filter { it.end > it.start }.ifEmpty {
            listOfNotNull(recap?.let { MarkerSegment("recap", it.start, it.end) }, intro?.let { MarkerSegment("intro", it.start, it.end) })
        }, v.credits ?: w.credits, crowd)
        endCredits = segments.lastOrNull { it.kind == "credits" }
        creditsStart = endCredits?.start ?: (v.credits ?: w.credits)?.start
    }

    /** The range a Skip button offers at [pos], or null. */
    fun skipAt(pos: Double): MarkerSegment? = segments.firstOrNull { m ->
        val never = when (m.kind) { "intro" -> Roaming.introSkip; "recap" -> Roaming.recapSkip; "credits" -> Roaming.creditsSkip; else -> "ask" } == "never"
        pos >= m.start && pos < m.end - 2 && m !== endCredits && !never
    }

    /** True once for a range the profile skips by itself. Seeking back into it lets it play. */
    fun skipsItself(m: MarkerSegment): Boolean {
        val auto = when (m.kind) {
            "intro" -> Roaming.introSkip == "always"
            "recap" -> Roaming.skipRecap
            "credits" -> Roaming.skipCredits
            else -> false
        }
        return auto && skipped.add("${m.kind}@${m.start}")
    }

    /** True once the Next Up card should show, for a file [duration] seconds long. */
    fun nextOpens(pos: Double, duration: Double): Boolean = NextUp.open(pos, duration, creditsStart, Roaming.nextPrompt, false)
    /** True once the marked credits run. A title with no such mark has none to tell of. */
    fun inCredits(pos: Double): Boolean = creditsStart?.let { pos >= it } == true

    companion object {
        fun label(kind: String): String = when (kind) {
            "intro" -> "Skip Intro"
            "recap" -> "Skip Recap"
            "credits" -> "Skip Credits"
            "preview" -> "Skip Preview"
            else -> "Skip"
        }

        /** The words on the pill after a skip nobody pressed. */
        fun skippedLabel(kind: String): String = AutoSkip.done(kind)
        fun undoLabel(kind: String): String = AutoSkip.undo(kind)
        const val UNDO_SECONDS = AutoSkip.SECONDS

        /** Where a resume starts: a few seconds early, as this device's "Go back on resume" asks. A named start plays as named. */
        fun startSeconds(req: PlayRequest, st: StartedPlayback): Double {
            val at = st.playerStartSeconds.coerceAtLeast(0.0)
            return if (req.startAt == null && at > Prefs.resumeRewind * 2) at - Prefs.resumeRewind else at
        }

        /** Seconds the Next Up card counts before the next episode starts. Null: it waits for a tap. */
        fun countdown(): Int? = Prefs.nextCountdown.takeIf { it > 0 && Roaming.autoNext }
    }
}
