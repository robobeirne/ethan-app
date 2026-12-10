package app.aurora.silo.lounge

import app.aurora.silo.Item
import app.aurora.silo.SubtitleTrack
import app.aurora.silo.discover.Saga
import app.aurora.silo.discover.SagaRoad

/**
 * Small rules about how a household watches, kept apart from the screens so each one is
 * tested on its own: speeds per series, the next film of a saga, when to ask "Still
 * watching?", and which subtitles a moment calls for.
 */

/** A playback speed kept for each series, saved as "id=1.25;id=1.5", oldest first. */
object SpeedBook {
    /** The speeds the player offers. 1.15 is the one talk-heavy shows are watched at. */
    val speeds = listOf(0.5f, 0.75f, 1f, 1.15f, 1.25f, 1.5f, 2f, 2.5f, 3f)
    /** What holding OK plays at. */
    const val HOLD = 2f
    private const val MAX = 40

    fun parse(saved: String): Map<String, Float> = saved.split(';').mapNotNull { e ->
        val id = e.substringBeforeLast('=', "").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        val s = e.substringAfterLast('=').toFloatOrNull()?.takeIf { it in 0.25f..4f && it != 1f } ?: return@mapNotNull null
        id to s
    }.toMap()

    /** The speed kept for [seriesId], or null for normal speed. */
    fun get(saved: String, seriesId: String?): Float? = seriesId?.let { parse(saved)[it] }

    /** [saved] with [speed] kept for [seriesId]. Normal speed forgets the series. The 40 newest are kept. */
    fun put(saved: String, seriesId: String, speed: Float): String {
        val m = LinkedHashMap(parse(saved))
        m.remove(seriesId)
        if (speed != 1f) m[seriesId] = speed
        return m.entries.toList().takeLast(MAX).joinToString(";") { "${it.key}=${it.value}" }
    }

    fun label(s: Float): String = (if (s == s.toInt().toFloat()) s.toInt().toString() else s.toString()) + "×"
}

/** A saga's next film for someone part of the way along it. */
data class NextFilm(val saga: Saga, val item: Item, val watched: Int, val owned: Int)

/**
 * "Your next film": for each saga started and not finished, the film that follows the last
 * one watched. Watching only the second film offers the third, not the first. A saga whose
 * later films are all watched offers the earliest one still unseen.
 */
object NextFilms {
    /** Sagas dropped from the row, as "id=watched;id=watched": each stays away until its watched count moves. */
    fun dropped(saved: String): Map<String, Int> = saved.split(';').mapNotNull { e ->
        val id = e.substringBeforeLast('=', "").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        id to (e.substringAfterLast('=').toIntOrNull() ?: return@mapNotNull null)
    }.toMap()

    fun drop(saved: String, sagaId: String, watched: Int): String =
        (dropped(saved) + (sagaId to watched)).entries.toList().takeLast(60).joinToString(";") { "${it.key}=${it.value}" }

    fun next(road: SagaRoad): Item? {
        if (!road.started || road.complete) return null
        val films = road.stops.filter { !it.title.series }
        val last = films.indexOfLast { it.watched }
        fun open(l: List<app.aurora.silo.discover.SagaStop>) = l.firstOrNull { it.owned && !it.watched }?.item
        return open(films.drop(last + 1)) ?: open(films)
    }

    /** One offer per saga, sagas nearest their end first. A film already part-watched is left to Continue Watching. */
    fun offers(roads: List<SagaRoad>, droppedSaved: String = ""): List<NextFilm> {
        val gone = dropped(droppedSaved)
        return roads.filter { gone[it.saga.id] != it.watched }
            .mapNotNull { r -> next(r)?.takeIf { it.progress == null }?.let { NextFilm(r.saga, it, r.watched, r.owned) } }
            .distinctBy { it.item.id }
            .sortedByDescending { it.watched.toFloat() / it.owned.coerceAtLeast(1) }
    }

    /** The saga an offered film came from. */
    fun sagaOf(offers: List<NextFilm>, itemId: String): NextFilm? = offers.firstOrNull { it.item.id == itemId }
}

/** When the player stops to ask whether anyone is still there. */
object StillWatching {
    /** Episode counts the setting offers. 0 is off. */
    val counts = listOf(0, 2, 3, 4, 5)
    /** Bedtimes the setting offers, as hours of the day. -1 is off. */
    val bedtimes = listOf(-1, 21, 22, 23, 0, 1)
    private const val NIGHT_ENDS = 6
    private const val QUIET_MS = 20 * 60_000L

    /** True from [bedtime] until six in the morning. */
    fun inNight(bedtime: Int, hour: Int): Boolean = when {
        bedtime < 0 -> false
        bedtime >= NIGHT_ENDS -> hour >= bedtime || hour < NIGHT_ENDS
        else -> hour in bedtime until NIGHT_ENDS
    }

    /** One name for a whole night: the day it began, so a night that runs past midnight is asked once. */
    fun nightOf(day: Long, hour: Int): Long = if (hour < NIGHT_ENDS) day - 1 else day

    /**
     * Asked as one episode ends and the next would start by itself.
     * [autoplays] counts the episodes that already started that way since the last button press.
     *
     * Three rules, any one of which asks: [hours] with no button pressed (after two episodes),
     * [episodes] in a row with no button pressed, and once a night after [bedtime] when the
     * remote has been quiet for twenty minutes.
     */
    fun ask(autoplays: Int, idleMs: Long, hours: Int, episodes: Int, bedtime: Int = -1, hour: Int = 12, askedTonight: Boolean = false): Boolean {
        if (hours > 0 && autoplays + 1 >= 2 && idleMs > hours * 3_600_000L) return true
        if (episodes > 0 && autoplays + 1 >= episodes) return true
        return inNight(bedtime, hour) && !askedTonight && idleMs > QUIET_MS
    }

    fun bedtimeLabel(h: Int): String = when {
        h < 0 -> "Off"
        h == 0 -> "After midnight"
        h < 12 -> "After $h am"
        else -> "After ${h - 12} pm"
    }
}

/** Which subtitle a moment calls for. */
object SubtitleRules {
    // Film files carry three-letter codes in two spellings; profiles carry two letters.
    private val three: Map<String, String> by lazy {
        val m = HashMap<String, String>()
        java.util.Locale.getISOLanguages().forEach { two -> runCatching { m[java.util.Locale(two).isO3Language] = two } }
        m += mapOf("fre" to "fr", "ger" to "de", "chi" to "zh", "cze" to "cs", "dut" to "nl", "gre" to "el", "ice" to "is", "mac" to "mk", "may" to "ms",
            "per" to "fa", "rum" to "ro", "slo" to "sk", "wel" to "cy", "alb" to "sq", "arm" to "hy", "baq" to "eu", "bur" to "my", "geo" to "ka", "tib" to "bo")
        m
    }

    /** "eng", "en-GB" and "EN" are all "en". Null for no language, or one a file marks as undetermined. */
    fun code(language: String?): String? {
        val l = language?.trim()?.lowercase()?.substringBefore('-')?.substringBefore('_')?.takeIf { it.isNotEmpty() } ?: return null
        if (l == "und" || l == "zxx" || l == "xx" || l == "mul") return null
        return if (l.length == 3) three[l] ?: l else l
    }

    fun same(a: String?, b: String?): Boolean = code(a).let { it != null && it == code(b) }

    private fun shown(t: SubtitleTrack) = t.delivery == "sidecar" || t.delivery == "embedded"

    /** The full subtitles in [language] the stream already carries: every line, and no captions for the deaf when there is a choice. */
    fun full(inventory: List<SubtitleTrack>, language: String): SubtitleTrack? {
        val l = inventory.filter { !it.forced && shown(it) && same(it.language, language) }
        return l.firstOrNull { !it.hearingImpaired } ?: l.firstOrNull()
    }

    /**
     * Subtitles for a film whose sound is in another language than [mine]. Null when the
     * sound is in [mine], when its language is not known, or when the stream carries no
     * subtitles in [mine].
     */
    fun forForeignAudio(audioLanguage: String?, mine: String, inventory: List<SubtitleTrack>): SubtitleTrack? {
        val audio = code(audioLanguage) ?: return null
        if (audio == code(mine)) return null
        return full(inventory, mine)
    }

    /**
     * What a jump back shows for the stretch just missed. With subtitles off, the full track
     * in [mine]. With forced subtitles on, the full track in the same language, so every
     * line shows, not just the translated ones. Null when full subtitles are already on.
     */
    fun peek(current: SubtitleTrack?, mine: String, inventory: List<SubtitleTrack>): SubtitleTrack? = when {
        current == null -> full(inventory, mine)
        current.forced -> full(inventory, current.language ?: mine) ?: full(inventory, mine)
        else -> null
    }
}
