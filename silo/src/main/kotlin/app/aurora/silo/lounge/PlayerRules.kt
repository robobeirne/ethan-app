package app.aurora.silo.lounge

import app.aurora.silo.AudioTrack
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.silo.SubtitleTrack
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Small player decisions, kept apart from the screen so each one is tested on its own:
 * how the picture fills the TV, when Next Up opens, what the Previous key does, how a
 * subtitle delay is edited, and what a track is called in the lists.
 */

/** How the picture sits on the TV. The keys are Silo's `player.video_gravity` values. */
enum class PictureFit(val key: String, val label: String, val note: String) {
    Fit("fit", "Fit", "The whole picture, with bars where the film is wider or narrower than the TV."),
    Fill("fill", "Fill", "Fills the TV and trims the edges. Good for a wide film on a 16:9 screen."),
    Stretch("stretch", "Stretch", "Fills the TV by stretching. Nothing is trimmed, and shapes change.");

    companion object {
        fun of(key: String?): PictureFit = entries.firstOrNull { it.key == key } ?: Fit
    }
}

/** When the Next Up card opens. */
object NextUp {
    /** The fixed window with no setting from Silo. */
    const val DEFAULT_SECONDS = 30
    /** Seconds before the end where "At end" opens the card. */
    const val AT_END = 3

    /**
     * The position, in seconds, where the card opens. Null for a file of unknown length.
     * A credits marker wins over the clock. "Keep credits" waits for the last twelve
     * seconds, so a scene after the credits plays out. [promptSeconds] is Silo's
     * `playback.next_up_prompt_seconds`, and 0 there means "At end".
     */
    fun opensAt(duration: Double, creditsStart: Double?, promptSeconds: Int, keepCredits: Boolean): Double? {
        if (duration <= 0) return null
        if (keepCredits) return (duration - 12).coerceAtLeast(0.0)
        if (creditsStart != null && creditsStart > 0 && creditsStart < duration) return creditsStart
        // "At end" still shows the card, for the last three seconds: with autoplay off it is the only offer made.
        if (promptSeconds <= 0) return (duration - AT_END).coerceAtLeast(0.0)
        return (duration - promptSeconds).coerceAtLeast(duration / 2)
    }

    fun open(position: Double, duration: Double, creditsStart: Double?, promptSeconds: Int, keepCredits: Boolean): Boolean =
        opensAt(duration, creditsStart, promptSeconds, keepCredits)?.let { position >= it } ?: false
}

/** What a range Silo skipped by itself is called on the Undo pill. */
object AutoSkip {
    /** Seconds the pill stays. */
    const val SECONDS = 7

    fun done(kind: String): String = when (kind) {
        "intro" -> "Intro skipped"
        "recap" -> "Recap skipped"
        "credits" -> "Credits skipped"
        "preview" -> "Preview skipped"
        else -> "Skipped ahead"
    }

    fun undo(kind: String): String = when (kind) {
        "intro" -> "Watch the intro"
        "recap" -> "Watch the recap"
        "credits" -> "Watch the credits"
        else -> "Go back"
    }
}

/** The Previous key: back to the start first, and the episode before on a second press. */
object PreviousKey {
    /** Within this many seconds of the start, Previous leaves for the episode before. */
    const val WINDOW = 5.0

    enum class Does { Restart, Previous }

    fun press(position: Double, hasPrevious: Boolean): Does = if (position <= WINDOW && hasPrevious) Does.Previous else Does.Restart

    /** The episode before [w] in [season], or the last of [before], the season ahead of it. */
    fun of(w: Item, season: List<Item>, before: List<Item> = emptyList()): Item? {
        val n = w.episodeNumber ?: return null
        return season.filter { (it.episodeNumber ?: 0) in 1 until n }.maxByOrNull { it.episodeNumber ?: 0 }
            ?: before.maxByOrNull { it.episodeNumber ?: 0 }
    }
}

/** A subtitle delay edited as a draft, then saved once. */
object SubtitleDelay {
    /** The steps on offer, in milliseconds. */
    val steps = listOf(-1000, -100, 100, 1000)
    /** Silo's own player stops at ten seconds each way. */
    const val LIMIT = 10_000

    fun step(draft: Int, by: Int): Int = (draft + by).coerceIn(-LIMIT, LIMIT)

    fun stepLabel(by: Int): String {
        val s = abs(by) / 1000.0
        val n = if (s == s.toInt().toDouble()) s.toInt().toString() else String.format(Locale.UK, "%.1f", s)
        return "$n s ${if (by < 0) "earlier" else "later"}"
    }

    /** "0.3 s later", "1.2 s earlier" or "Original timing". */
    fun text(offsetMs: Int): String = when (offsetMs) {
        0 -> "Original timing"
        else -> String.format(Locale.UK, "%.1f s %s", abs(offsetMs) / 1000.0, if (offsetMs > 0) "later" else "earlier")
    }

    /** What Apply says: nothing to save while the draft equals what Silo holds. */
    fun apply(saved: Int, draft: Int): String? = if (saved == draft) null else if (draft == 0) "Use the original timing" else "Use ${text(draft)}"
}

/** Codec names as a living room knows them. */
object TrackNames {
    fun audioCodec(codec: String?): String? = when (codec?.lowercase()?.trim()) {
        null, "" -> null
        "eac3", "e-ac-3", "ec-3" -> "Dolby Digital+"
        "ac3", "ac-3" -> "Dolby Digital"
        "truehd", "mlp" -> "Dolby TrueHD"
        "dts" -> "DTS"
        "dts-hd ma", "dtshd", "dts-hd", "dca" -> "DTS-HD"
        "aac", "mp4a" -> "AAC"
        "flac" -> "FLAC"
        "opus" -> "Opus"
        "mp3" -> "MP3"
        "pcm", "pcm_s16le", "pcm_s24le", "lpcm" -> "PCM"
        "vorbis" -> "Vorbis"
        else -> codec.uppercase()
    }

    /** "5.1", "7.1", "Stereo" or "Mono" from the layout or the channel count. */
    fun channels(a: AudioTrack): String? = a.layout?.takeIf { it.isNotBlank() }?.let { l ->
        when (l.lowercase()) { "stereo" -> "Stereo"; "mono" -> "Mono"; else -> l.substringBefore('(') }
    } ?: when (val ch = a.channels) { null -> null; 1 -> "Mono"; 2 -> "Stereo"; else -> if (ch >= 6) "${ch - 1}.1" else "$ch ch" }

    private val CODEC_WORDS = Regex("(?i)\\b(atsc|a/52[ab]?|e-?ac-?3|ac-?3|dts(-?hd)?|ma|hra|truehd|atmos|he-?aac|aac|lc|dolby|digital|plus|surround|stereo|mono|l?pcm|flac|opus|mp[23]|vorbis|audio|track|ch|kbps|k?hz|bit)\\b")

    /**
     * A track's own name when it says something a viewer can use ("Director's commentary"), else
     * null. A name that only repeats the format, as "ATSC A/52A (AC-3)" does, is left to the
     * language and the detail line, which already says Dolby Digital in plain words.
     */
    fun plainTitle(title: String?): String? {
        val t = title?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return t.takeIf { CODEC_WORDS.replace(it, " ").any { c -> c.isLetter() } }
    }

    /** The second line of an audio row: "Dolby Digital+ · 5.1 · Default". */
    fun audioDetail(a: AudioTrack, several: Boolean): String =
        listOfNotNull(audioCodec(a.codec), channels(a), "Default".takeIf { a.default && several }).joinToString(" · ")

    fun subtitleFormat(codec: String?): String? = when (codec?.lowercase()?.trim()) {
        null, "" -> null
        "srt", "subrip" -> "SRT"
        "ass", "ssa" -> "ASS"
        "vtt", "webvtt" -> "WebVTT"
        "pgs", "hdmv_pgs_subtitle", "pgssub" -> "PGS (picture)"
        "vobsub", "dvd_subtitle", "dvdsub" -> "VobSub (picture)"
        "mov_text", "tx3g" -> "Text"
        "ttml", "dfxp" -> "TTML"
        else -> codec.uppercase()
    }

    /** The second line of a subtitle row: "SRT · Default". */
    fun subtitleDetail(s: SubtitleTrack, several: Boolean): String =
        listOfNotNull(subtitleFormat(s.codec), "Default".takeIf { s.default && several }).joinToString(" · ")
}

/** Languages the subtitle search offers past the first three. Sorted by name. */
object SubtitleLanguages {
    val more = listOf(
        "ar", "bg", "ca", "cs", "da", "de", "el", "en", "es", "et", "fa", "fi", "fr", "ga", "he", "hi", "hr", "hu", "id", "is", "it", "ja", "ko",
        "lt", "lv", "ms", "nl", "no", "pl", "pt", "ro", "ru", "sk", "sl", "sr", "sv", "th", "tr", "uk", "vi", "zh",
    )

    /** The short list first: the TV's language, English and the film's own. */
    fun first(device: String?, original: String?): List<String> =
        listOfNotNull(device, "en", original).map { it.take(2).lowercase() }.filter { it.length == 2 }.distinct()

    /** Everything else, in the order [name] sorts it. */
    fun rest(first: List<String>, name: (String) -> String?): List<String> = more.filter { it !in first }.sortedBy { name(it) ?: it }
}

/** What else is on the go when a series runs out: Continue Watching and Next Up, one card a title. */
object OnDeck {
    const val MAX = 4

    fun pick(home: List<HomeSection>, seriesId: String?): List<Item> =
        home.filter { it.isResumeRow || it.isNextUpRow }.flatMap { it.items }
            .filter { seriesId == null || (it.seriesId != seriesId && it.id != seriesId) }
            .distinctBy { it.seriesId ?: it.id }
            .take(MAX)
}

/**
 * Subtitles the server has to paint into the picture: DVD and broadcast picture subtitles, which no player can be
 * handed as a file. The server then makes the whole film anew as it plays. On a 4K film most servers cannot do so
 * at the speed of the film, and it stops. The viewer is told before the wait starts, and what to do about it.
 */
object BurnIn {
    const val NOTE = "Your server paints these subtitles into the picture. On a 4K film that is slow. If the film stops, pick a lower quality."
    /** The line to show when a subtitle delivered as [delivery] is chosen on a film of this size. Null when no warning is due. */
    fun note(delivery: String?, width: Int?, height: Int?): String? {
        val painted = delivery != null && delivery != "sidecar" && delivery != "embedded"
        val fourK = (width ?: 0) >= 3000 || (height ?: 0) >= 2000
        return NOTE.takeIf { painted && fourK }
    }
}

/** A live line for the stats corner. */
object LiveStats {
    fun mbps(kbps: Int?): String? = kbps?.takeIf { it > 0 }?.let { if (it >= 1000) String.format(Locale.UK, "%.1f Mbps", it / 1000.0) else "$it kbps" }
    fun buffer(ms: Long): String = "${(ms / 1000.0).roundToInt()} s ahead"

    /** A wait shorter than this says nothing: a seek, or a blip. */
    const val WAIT_NOTE_MS = 3_000L
    const val FIRST_BYTE = "Waiting for your server to start the stream."
    /** No media byte for this long is the server, or the road to it, gone quiet. */
    const val SILENT_MS = 3_000L

    /**
     * Why the film waits, in a line that tells the three places a wait can come from apart.
     * Plenty buffered and still waiting: the device is behind. Nothing arriving: the server is
     * not sending, as when it converts a file slower than it plays. Bytes arriving slower than
     * the stream uses them: the server or the line to it. The line reports what arrives and what
     * the stream needs, and blames nobody: on the device a 702 Mbps Wi-Fi link read "Your connection
     * carries 4.0 Mbps", which named the wrong side. Null when the figures say none of these.
     */
    fun waitReason(bufferedAheadMs: Long, msSinceLastByte: Long?, flowingKbps: Int?, needKbps: Int?): String? = when {
        bufferedAheadMs > app.aurora.silo.StallWatch.AMPLE_MS -> "This device is catching up."
        // Not one byte yet: the server is still opening the file or starting its conversion.
        msSinceLastByte == null && flowingKbps == null && bufferedAheadMs <= 0 -> FIRST_BYTE
        msSinceLastByte != null && msSinceLastByte >= SILENT_MS -> "Nothing has arrived from your server for ${msSinceLastByte / 1000} s."
        flowingKbps != null && needKbps != null && flowingKbps in 1 until needKbps -> "Only ${mbps(flowingKbps)} arrives from your server. This stream needs ${mbps(needKbps)}."
        else -> null
    }

    /** A link this many times faster than the stream is not the slow side. */
    const val LINK_HEADROOM = 2

    /** What Android answers for a link it has not measured: 1024 times 1024 kbps. On the device the choice screen printed it as "1048 Mbps". */
    const val LINK_NOT_MEASURED = 1_048_576

    /** The link's rate when the system measured one. Null for no answer and for the stand-in figure. */
    fun measuredLink(kbps: Int?): Int? = kbps?.takeIf { it > 0 && it != LINK_NOT_MEASURED }

    /**
     * What to say once the player has stopped trying: the figures, and which side is slow when they tell.
     * [linkKbps] is the rate of this device's own link (Wi-Fi or cable). With that link far above what
     * the stream needs, a slow arrival comes from the server or the line to it, and the text says so.
     */
    fun stallCause(msSinceLastByte: Long?, flowingKbps: Int?, needKbps: Int?, linkKbps: Int?): String {
        val fastLink = linkKbps != null && needKbps != null && linkKbps >= needKbps.toLong() * LINK_HEADROOM
        val link = if (fastLink) " This device's own link runs at ${linkKbps!! / 1000} Mbps, so the slow side is your server or the line to it." else ""
        return when {
            msSinceLastByte == null -> "Your server has sent nothing yet.$link"
            msSinceLastByte >= SILENT_MS -> "Your server has sent nothing for ${msSinceLastByte / 1000} s.$link"
            flowingKbps != null && needKbps != null && flowingKbps in 1 until needKbps -> "Only ${mbps(flowingKbps)} arrives from your server. This stream needs ${mbps(needKbps)}.$link"
            else -> "Data arrives fast enough, and the picture still stands. A fresh start often gets it going."
        }
    }
}

/**
 * Which sound track of a file to play when Silo sends the file itself.
 *
 * A file often carries its main sound twice: lossless (TrueHD, DTS-HD) for a receiver, and plain Dolby for
 * everything else. Silo picks the one this device plays and names it in its plan. It sends the file untouched
 * only to a client which says it selects that track itself ([CLAIM]). Any other client gets the film remade,
 * which costs a stream slot on every jump and loses the place index. The app says it selects, and does.
 */
object SoundPick {
    /** What a client declares on its original-file delivery to be trusted with the choice. */
    const val CLAIM = "client_selected_audio_track_v1"
    const val ORIGINAL = "original_http"

    /** The track to select at the start, counted among the file's sound tracks. Null when the stream is not the file. */
    fun at(planIndex: Int?, delivery: String?, fileTracks: Int): Int? =
        planIndex?.takeIf { delivery == ORIGINAL && fileTracks > 1 && it in 0 until fileTracks }

    /** The plan counts tracks in the file. That number only fits a stream which lists every one of them. */
    fun fits(listed: Int, fileTracks: Int): Boolean = listed > 0 && listed == fileTracks

    /**
     * Said in the stream panel when the server turned surround into stereo. A viewer with a receiver hears the
     * difference and has no way to know why. [fileChannels] is what the chosen track holds in the file,
     * [playedChannels] what reaches the device. Null when nothing was lost or nothing is known.
     */
    fun stereoNote(fileChannels: Int?, playedChannels: Int?, delivery: String?): String? {
        if (delivery == ORIGINAL || fileChannels == null || playedChannels == null) return null
        if (fileChannels <= 2 || playedChannels !in 1..2) return null
        val was = when (fileChannels) { 6 -> "5.1"; 8 -> "7.1"; else -> "$fileChannels-channel" }
        return "The server turned this file's $was sound into stereo: neither this device nor the receiver plays the original. A version with Dolby sound keeps its surround."
    }
}

/**
 * A long pause gives its stream back.
 *
 * A paused film still counts as a stream on the server for as long as its connection is open, and an account
 * has few streams: two, on some plans. A television left on pause in one room kept the next room from starting
 * a film. After [AFTER_MS] with the film paused and no key pressed, the player closes the stream, tells the
 * server where the viewer is, and keeps the page. Play opens the film again at the same second.
 */
object Park {
    const val AFTER_MS = 5 * 60_000L

    /**
     * [quietMs] is how long the film has been paused with no key pressed. A channel is never parked: it follows its
     * schedule. Neither is an intermission, which ends by itself, nor a film with a panel open over it.
     */
    fun due(quietMs: Long, demo: Boolean = false, channel: Boolean = false, onBreak: Boolean = false, panelOpen: Boolean = false, atEnd: Boolean = false): Boolean =
        quietMs >= AFTER_MS && !demo && !channel && !onBreak && !panelOpen && !atEnd
}
