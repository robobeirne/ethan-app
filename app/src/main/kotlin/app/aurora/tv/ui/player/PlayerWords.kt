package app.aurora.tv.ui.player

import app.aurora.silo.Catalog
import app.aurora.silo.Item
import app.aurora.silo.SettingKeys
import app.aurora.silo.SubtitleTrack
import app.aurora.tv.Graph
import app.aurora.tv.ServerFeatures
import app.aurora.tv.Settings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive

/** Why a stream ended, in words for the sofa. The player's own code goes to the log and never to the screen. */
internal object StreamFault {
    const val DROPPED = "The connection to your server dropped."
    const val FILE = "This Fire TV can’t play this file."
    const val SOUND = "This Fire TV can’t play the sound of this file."
    const val DAMAGED = "This file is damaged, or it is in a form this Fire TV can’t read."
    const val STOPPED = "The film stopped and the Fire TV gave no reason."
    /** Faults of the file itself: asking for the same file again brings the same fault. */
    val OF_THE_FILE = setOf(FILE, SOUND, DAMAGED)

    /**
     * What it is about the file, in the words on a box: the form of the picture or the sound this Fire TV gave up on.
     * [mime] and [width] are what the player says of the track it could not open. Without them the file's own label speaks.
     */
    fun why(message: String, file: app.aurora.silo.Version?, mime: String? = null, width: Int = 0): String? {
        val ear = message == SOUND || mime?.startsWith("audio/") == true
        if (message != FILE && message != SOUND) return null
        val form = form(mime) ?: form(if (ear) file?.codecAudio else file?.codecVideo)
            ?: return if (ear) "Its sound is in a form this Fire TV has nothing to play with." else "Its picture is in a form this Fire TV can’t read."
        if (ear) return "Its sound is in $form, which this Fire TV has nothing to play with."
        val big = when { width >= 3200 -> "4K "; width > 0 -> ""; file?.resolution.orEmpty().contains("2160") || file?.resolution.equals("4k", true) -> "4K "; else -> "" }
        return "Its picture is in $big$form, which is more than this Fire TV plays."
    }

    /** What the ways on would do about a file which cannot play. */
    fun help(message: String, another: Boolean, lower: Boolean): String? = if (message !in OF_THE_FILE) null else when {
        another -> "Another version of it may play."
        lower -> "Your server can make a lower quality which may play."
        else -> null
    }

    private fun form(code: String?): String? {
        val c = code?.lowercase()?.substringAfter('/')?.ifBlank { null } ?: return null
        return when {
            "dolby-vision" in c || c.startsWith("dv") -> "Dolby Vision"
            "hevc" in c || "265" in c -> "HEVC"
            "av01" in c || "av1" in c -> "AV1"
            "avc" in c || "264" in c -> "H.264"
            "vp9" in c -> "VP9"
            "vc1" in c || "vc-1" in c || "wvc1" in c -> "VC-1"
            "mpeg2" in c -> "MPEG-2"
            "eac3" in c -> "Dolby Digital Plus"
            "ac3" in c -> "Dolby Digital"
            "true" in c || "mlp" in c -> "Dolby TrueHD"
            "dts" in c || c == "dca" -> "DTS"
            "flac" in c -> "FLAC"
            else -> null
        }
    }

    /** For a server which answered [status] when asked for the stream. */
    fun refused(status: Int?): String = when (status) {
        401, 403 -> "Your server would not hand over this stream. Try again, and it asks for a new one."
        404, 410 -> "Your server has closed this stream. Try again to open a new one."
        429 -> "Your server is busy. Try again in a moment."
        in 500..599 -> "Your server had a problem sending this file."
        else -> "Your server would not send this stream."
    }
}

/** The way back from a jump made by hand. */
internal object JumpBack {
    /** A jump no longer than this is taken back with the same key. */
    const val FAR_S = app.aurora.silo.lounge.JumpUndo.FAR_S
    const val STAYS_MS = 8_000L
    const val DEAF_MS = 500L
}

/** The wait before a stream opens: silent for a moment, then said, then with a way out. */
internal object OpeningWait {
    const val SAY_MS = 5_000L
    const val OFFER_MS = 15_000L
    /** Under the first word of the wait: the way out, before there is anything to press. */
    const val LEAVE = "Back to leave"
    const val PREPARING = "Your server is preparing this"
    const val LONG = "This takes longer than usual.\nYour server may be busy, or making a version this Fire TV can play."
    fun line(waitedMs: Long): String? = when { waitedMs >= OFFER_MS -> LONG; waitedMs >= SAY_MS -> PREPARING; else -> null }
}

/**
 * Whether the next episode starts by itself, and after how long. Settings and the player read and write the same
 * two values: on or off, kept with the profile on the server, and the seconds, kept on this Fire TV. Off leaves the
 * seconds alone, so On in Settings brings back the wait there was.
 */
internal object AutoNext {
    /**
     * Seconds of countdown. 0: the next episode waits for a press. The profile's own "auto_play_next_preview" has no
     * say: no page of the app shows it, so with it a viewer could read On in Settings and still have to press.
     */
    fun seconds(settings: Settings, features: ServerFeatures): Int = settings.nextCountdown.takeIf { it > 0 && features.autoPlayNext } ?: 0

    /** What is true once [seconds] has been chosen. */
    fun words(seconds: Int): String = if (seconds == 0) "The next episode waits for you" else "The next episode starts by itself after $seconds seconds"

    /** Takes the choice at once, tells the server, and puts everything back when the server refuses. True when it held. */
    suspend fun choose(graph: Graph, seconds: Int): Boolean {
        val on = seconds > 0
        val before = graph.settings.nextCountdown
        if (on) graph.settings.nextCountdown = seconds
        if (graph.features.autoPlayNext == on) return true
        graph.features = graph.features.copy(autoPlayNext = on)
        return try { graph.catalog.saveProfileSetting(SettingKeys.AUTO_NEXT, JsonPrimitive(on)); true }
        catch (c: CancellationException) { throw c }
        catch (e: Exception) {
            graph.settings.nextCountdown = before
            graph.features = graph.features.copy(autoPlayNext = !on)
            false
        }
    }
}

/** What a look for the next episode found. A look which failed is not the same as a series which is over. */
internal sealed interface NextLook {
    data class Found(val item: Item) : NextLook
    data object None : NextLook
    data object Failed : NextLook

    companion object {
        /** Quiet tries after a failed look, and then once a minute. */
        private val WAITS = listOf(4_000L, 15_000L, 30_000L)
        fun waitBefore(attempt: Int): Long = WAITS.getOrElse(attempt) { 60_000L }

        suspend fun after(catalog: Catalog, w: Item): NextLook {
            val series = w.seriesId; val season = w.seasonNumber
            if (!w.isEpisode || series == null || season == null) return None
            return try {
                val last = w.episodeNumberEnd ?: w.episodeNumber ?: 0
                val next = catalog.episodes(series, season).firstOrNull { (it.episodeNumber ?: 0) > last }
                    ?: catalog.seasons(series).filter { !it.isSpecials }.map { it.number }.filter { it > season }.minOrNull()?.let { catalog.episodes(series, it).firstOrNull() }
                if (next == null) None else Found(next)
            } catch (c: CancellationException) { throw c } catch (e: Exception) { Failed }
        }
    }
}

/** An episode whose picture and plot would tell what is to come: anything not seen which stands after the one playing, in any season. */
internal fun spoils(ep: Item, playing: Item): Boolean {
    if (ep.played || ep.id == playing.id) return false
    val s = ep.seasonNumber; val now = playing.seasonNumber
    // Specials have no place in the order, so an unseen one is held back.
    if (s == null || now == null || s == 0 || now == 0) return s != now || (ep.episodeNumber ?: 0) > (playing.episodeNumber ?: 0)
    return s > now || (s == now && (ep.episodeNumber ?: 0) > (playing.episodeNumberEnd ?: playing.episodeNumber ?: 0))
}

/** Which subtitle to offer first when none is on: the language used last on this Fire TV, else the profile's, else the first with every line. */
internal fun likelySubtitle(list: List<SubtitleTrack>, last: String?, mine: String?): SubtitleTrack? {
    fun of(lang: String?) = lang?.takeIf { it.isNotBlank() }?.let { l -> list.filter { t -> t.language?.let { sameLang(it, l) } == true } }.orEmpty().let { same ->
        same.firstOrNull { !it.forced && !it.hearingImpaired } ?: same.firstOrNull { !it.forced } ?: same.firstOrNull()
    }
    return of(last) ?: of(mine) ?: list.firstOrNull { !it.forced } ?: list.firstOrNull()
}

/** The second line of a subtitle row, in plain words, and only where there is something to know. */
internal fun subtitlePlainly(t: SubtitleTrack): String = listOfNotNull(
    "Only the lines in another language".takeIf { t.forced },
    "Pictures: their look can’t be changed".takeIf { app.aurora.silo.lounge.TrackNames.subtitleFormat(t.codec)?.contains("picture") == true },
).joinToString(". ")

/** The language and what else tells the track apart. What its second line says in words is left out of its name. */
internal fun plainNames(list: List<SubtitleTrack>): List<String> {
    val codes = Regex("""(?i)[\[(]?\b(sdh|cc|hi|forced|hearing impaired)\b[\])]?""")
    val names = list.map { t -> val said = ", sounds described".takeIf { t.hearingImpaired }.orEmpty(); subtitleName(t.copy(forced = false, hearingImpaired = false, label = t.label?.let { l -> if (t.forced || t.hearingImpaired) codes.replace(l, "").trim(' ', '-', '·') else l })) + said }
    val rows = names.zip(list.map(::subtitlePlainly))
    // Two rows alike in every word get a number.
    return rows.mapIndexed { i, r -> if (rows.count { it == r } < 2) r.first else "${r.first} ${rows.take(i + 1).count { it == r }}" }
}

/** What a sound track is, for the ear and the box it goes to: "Dolby Digital+ · 5.1", or "Stereo". A name only an engineer knows is left out. */
internal fun audioPlainly(a: app.aurora.silo.AudioTrack): String = listOfNotNull(
    app.aurora.silo.lounge.TrackNames.audioCodec(a.codec)?.takeIf { it.startsWith("Dolby") || it.startsWith("DTS") },
    app.aurora.silo.lounge.TrackNames.channels(a),
).joinToString(" · ")

/** The subtitle language picked last on this Fire TV, for each profile. */
internal object SubtitleMemory {
    private fun prefs(c: android.content.Context) = c.applicationContext.getSharedPreferences(app.aurora.tv.Brand.KEY + "-subtitles", android.content.Context.MODE_PRIVATE)
    fun last(c: android.content.Context, profile: String?): String? = prefs(c).getString("last:${profile.orEmpty()}", null)
    fun keep(c: android.content.Context, profile: String?, language: String) = prefs(c).edit().putString("last:${profile.orEmpty()}", language).apply()
}

/** What the app already knows of a title, from its page or from Home: enough for a curtain while the server is asked. */
internal fun knownTitle(graph: Graph, id: String): Item? =
    app.aurora.tv.ui.screens.DetailsMemo["$id|${graph.demo}|${graph.store.profile?.id}"]?.first
        ?: graph.memoryHome().orEmpty().asSequence().flatMap { it.items }.firstOrNull { it.id == id }

/** The line under the buttons which says what Down brings. It teaches one key, so it shows the first few times and then goes. */
internal object MoreHint {
    const val TIMES = 4
    const val STAY_MS = 4_000L
    private fun prefs(c: android.content.Context) = c.applicationContext.getSharedPreferences(app.aurora.tv.Brand.KEY + "-player", android.content.Context.MODE_PRIVATE)
    fun due(c: android.content.Context): Boolean = prefs(c).getInt("more-hint", 0) < TIMES
    fun shown(c: android.content.Context) { prefs(c).run { edit().putInt("more-hint", getInt("more-hint", 0) + 1).apply() } }
    /** Down was pressed: it is known. */
    fun known(c: android.content.Context) { prefs(c).edit().putInt("more-hint", TIMES).apply() }
}

/**
 * The keys nobody finds alone: one line over the picture as a film starts, for the first five films, and then never
 * again. Settings, Remote keys has them all.
 */
internal enum class KeyTip(val text: String) {
    Hold("Hold OK to watch at twice the speed"),
    Up("Press Up for the chapters while the film plays on"),
    Sleep("The sleep timer: press Down, then Left"),
    Titles("Outside a film, hold OK on any title for more choices"),
    Page("Every key of the remote: Settings, Accessibility, Remote keys");

    companion object {
        private fun prefs(c: android.content.Context) = c.applicationContext.getSharedPreferences(app.aurora.tv.Brand.KEY + "-player", android.content.Context.MODE_PRIVATE)
        private fun told(c: android.content.Context): Set<String> = prefs(c).getStringSet("key-tips", null).orEmpty()
        /** The next one to tell, and it counts as told. [chapters]: this film has something to show for Up. */
        fun next(c: android.content.Context, chapters: Boolean): KeyTip? {
            val tip = entries.firstOrNull { it.name !in told(c) && (it != Up || chapters) } ?: return null
            known(c, tip); return tip
        }
        /** Told, or found without being told. */
        fun known(c: android.content.Context, tip: KeyTip) { val t = told(c); if (tip.name !in t) prefs(c).edit().putStringSet("key-tips", t + tip.name).apply() }
    }
}

/** What a screen reader says of one choice in a list: "English, chosen, 2 of 5". */
internal fun spokenChoice(name: String, chosen: Boolean, at: Int, of: Int): String = listOfNotNull(name, "chosen".takeIf { chosen }, "${at + 1} of $of".takeIf { of > 1 }).joinToString(", ")

/** The series' own people, for an episode the server lists without any. Empty when the episode has its own. */
internal suspend fun borrowedCast(catalog: Catalog, w: Item): List<app.aurora.silo.CastMember> {
    val series = w.seriesId?.takeIf { w.isEpisode && w.cast.none { p -> p.personId != null } } ?: return emptyList()
    return try { catalog.item(series).cast } catch (c: CancellationException) { throw c } catch (e: Exception) { emptyList() }
}

/**
 * How subtitles look, as the viewer steps through sizes and colours: each step shows at once, and only the one
 * they stop on is saved. When the server refuses it, the look it still [held] comes back and [failed] says so.
 */
internal class StyleKeeper(
    private val scope: kotlinx.coroutines.CoroutineScope, private val save: suspend (app.aurora.silo.SubtitleStyle) -> Unit,
    private val show: (app.aurora.silo.SubtitleStyle) -> Unit, private val failed: () -> Unit,
) {
    var held: app.aurora.silo.SubtitleStyle? = null
    private var job: kotlinx.coroutines.Job? = null

    fun change(to: app.aurora.silo.SubtitleStyle) {
        show(to)
        job?.cancel()
        // It outlives the player: a look picked just before Back is saved too.
        job = scope.launch(kotlinx.coroutines.Dispatchers.Main) {
            delay(WAIT_MS)
            try { save(to); held = to } catch (c: CancellationException) { throw c } catch (e: Exception) { show(held ?: app.aurora.silo.SubtitleStyle()); failed() }
        }
    }

    companion object {
        const val WAIT_MS = 500L
        const val LOST = "Couldn’t save how subtitles look. They are back as they were."
    }
}
