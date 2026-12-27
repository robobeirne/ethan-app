package app.aurora.silo.lounge

import app.aurora.silo.fixed

import app.aurora.silo.AudioTrack
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.silo.SubtitleTrack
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
        val n = if (s == s.toInt().toDouble()) s.toInt().toString() else fixed(s, 1)
        return "$n s ${if (by < 0) "earlier" else "later"}"
    }

    /** "0.3 s later", "1.2 s earlier" or "Original timing". */
    fun text(offsetMs: Int): String = when (offsetMs) {
        0 -> "Original timing"
        else -> "${fixed(abs(offsetMs) / 1000.0, 1)} s ${if (offsetMs > 0) "later" else "earlier"}"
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
    fun mbps(kbps: Int?): String? = kbps?.takeIf { it > 0 }?.let { if (it >= 1000) "${fixed(it / 1000.0, 1)} Mbps" else "$it kbps" }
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
    fun stallCause(msSinceLastByte: Long?, flowingKbps: Int?, needKbps: Int?, linkKbps: Int?, playerStuck: Boolean = false): String {
        val fastLink = linkKbps != null && needKbps != null && linkKbps >= needKbps.toLong() * LINK_HEADROOM
        val link = if (fastLink) " This device's own link runs at ${linkKbps!! / 1000} Mbps, so the slow side is your server or the line to it." else ""
        return when {
            // The stream came in and the player made no picture of it. A silent line is then the full buffer, not the server.
            playerStuck -> PlayerThread.STUCK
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

    /**
     * [listed] put back in the file's order. [place] gives each track's position in the file, below zero when
     * unknown. A player with two sound renderers lists the tracks renderer by renderer, so the second place in
     * its list is not the file's second track. With any place unknown the list is returned as it came.
     */
    fun <T> inFileOrder(listed: List<T>, place: (T) -> Int): List<T> {
        val at = listed.map(place)
        if (at.any { it < 0 } || at.toSet().size != at.size) return listed
        return listed.indices.sortedBy { at[it] }.map { listed[it] }
    }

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
 * Lossless sound decoded by the app itself.
 *
 * A Fire TV has no decoder for Dolby TrueHD or DTS-HD. A file with one of those as its only sound reached the
 * device only when a receiver took the bitstream. For anyone else the server remade the film: no index, a
 * stream slot for every jump, and a wait at the start. The app now carries a sound decoder of its own (FFmpeg,
 * sound only). The device decodes what it decodes, a receiver takes what it takes, and the app's decoder plays
 * the rest. Such a file then arrives as the file.
 *
 * The decoder's output is plain PCM. A television plays that in stereo. So a Dolby track beside the lossless
 * one keeps priority wherever it gives more channels ([twin]).
 */
object OwnSound {
    /** Media3's name for a kind of sound, and Silo's name for the same. */
    val KINDS: Map<String, String> = linkedMapOf(
        "audio/true-hd" to "truehd", "audio/vnd.dts" to "dts", "audio/vnd.dts.hd" to "dts",
        "audio/ac3" to "ac3", "audio/eac3" to "eac3", "audio/flac" to "flac", "audio/alac" to "alac",
        "audio/opus" to "opus", "audio/vorbis" to "vorbis",
    )

    /** The deliveries read by extractors which hand these tracks on whole: the file itself and a copy of it. */
    private val WHOLE = setOf(SoundPick.ORIGINAL, "progressive")

    /**
     * The kinds of sound the app's decoder adds to [device], the device's own list. [has] asks the decoder
     * itself, by Media3's name. Empty when the setting is off, or when the decoder did not load.
     */
    fun adds(on: Boolean, loaded: Boolean, device: List<String>, has: (String) -> Boolean): List<String> {
        if (!on || !loaded) return emptyList()
        return KINDS.filter { (mime, _) -> runCatching { has(mime) }.getOrDefault(false) }.values.distinct().filterNot { it in device }
    }

    /** What to declare as decoded on [delivery]. A stream cut into segments keeps the device's own list. */
    fun decodes(device: List<String>, own: List<String>, delivery: String?): List<String> =
        if (delivery == null || delivery in WHOLE) (device + own).distinct() else device

    /** True for a decoder name which is the app's own. */
    fun mine(decoder: String?): Boolean = decoder?.startsWith("ffmpeg", ignoreCase = true) == true

    /** Stands for the decoder when the sound leaves as a bitstream: no decoder on this device opened for it. */
    const val RECEIVER = "receiver"

    /**
     * The decoder in the stream panel: the app's own gets plain words, and a bitstream says where it goes.
     * 0.45.4 on a Cube: Dolby Digital went to the receiver and the row read "decoded by the app", from the
     * app's TrueHD decoder opened a moment before for a track which never played.
     */
    fun label(decoder: String?): String? = when {
        decoder == RECEIVER -> "sent to the receiver"
        mine(decoder) -> "decoded by the app"
        else -> decoder
    }

    /** The decoder in one line for the diagnostics page. [adds] is what it plays here beyond the device's own list. */
    fun line(loaded: Boolean, adds: List<String>, version: String?): String = when {
        adds.isNotEmpty() -> "Plays " + adds.joinToString(", ") + (version?.takeIf { it.isNotBlank() }?.let { " (FFmpeg $it)" } ?: "")
        !loaded -> "Not loaded on this device"
        else -> "Off in Settings, or nothing to add"
    }

    /** True when [renderer], named in a player error, is the app's own sound decoder. */
    fun failed(renderer: String?): Boolean = renderer?.contains("ffmpeg", ignoreCase = true) == true

    /**
     * The track to play in place of [named], which only the app's decoder plays. Null keeps [named].
     *
     * The app's decoder gives PCM, and the output takes [pcmChannels] of that: two on a television, six or eight
     * on a receiver. A twin is another main track in the same language which the device decodes or the receiver
     * takes as it is ([plain]): through a receiver ([passes]) it keeps every channel. The twin plays when the
     * lossless track would arrive as stereo, or with fewer channels than the twin. A receiver which takes 5.1 or
     * 7.1 PCM keeps the lossless track.
     */
    fun twin(tracks: List<app.aurora.silo.AudioTrack>, named: Int, pcmChannels: Int, plain: (String) -> Boolean, passes: (String) -> Boolean): Int? {
        val t = tracks.getOrNull(named) ?: return null
        val kind = t.codec?.let(VersionPick::codec) ?: return null
        if (plain(kind)) return null
        val pcm = pcmChannels.coerceAtLeast(2)
        val mine = minOf(t.channels ?: 2, pcm)
        fun reach(x: app.aurora.silo.AudioTrack, k: String) = (x.channels ?: 2).let { if (passes(k)) it else minOf(it, pcm) }
        val best = tracks.withIndex().filter { (i, x) ->
            i != named && !VersionPick.aside(x) && tongue(x.language) == tongue(t.language) && x.codec?.let { plain(VersionPick.codec(it)) } == true
        }.maxWithOrNull(compareBy<IndexedValue<app.aurora.silo.AudioTrack>> { (_, x) -> reach(x, VersionPick.codec(x.codec!!)) }.thenBy { (i, _) -> -i }) ?: return null
        val theirs = reach(best.value, VersionPick.codec(best.value.codec!!))
        return if (mine > 2 && mine >= theirs) null else best.index
    }

    /** Silo's reason on a plan which turns lossless surround into Dolby Digital+ in a stream it makes. */
    const val SURROUND_CONVERSION = "surround_bitstream_conversion"

    /**
     * A track of the file to ask for when Silo answered with [SURROUND_CONVERSION] for [named]. Null keeps the plan.
     *
     * Silo does this for a receiver or sound bar which takes Dolby Digital and not the lossless kind: it trusts
     * the bitstream over PCM, which many televisions mix down to stereo. The price is a stream the server makes:
     * a slow start, a new stream for every jump. A file with a Dolby surround track in the same language gives
     * the same 5.1 to the same receiver as the file it is. That track is the one returned: a main track, same
     * language, more than two channels, passed to the receiver as it is ([passes]). The widest wins, then the first.
     */
    fun passedTwin(tracks: List<app.aurora.silo.AudioTrack>, named: Int, passes: (String) -> Boolean): Int? {
        val t = tracks.getOrNull(named) ?: return null
        return tracks.withIndex().filter { (i, x) ->
            i != named && !VersionPick.aside(x) && tongue(x.language) == tongue(t.language) && (x.channels ?: 2) > 2 &&
                x.codec?.let { passes(VersionPick.codec(it)) } == true
        }.maxWithOrNull(compareBy<IndexedValue<app.aurora.silo.AudioTrack>> { (_, x) -> x.channels ?: 2 }.thenBy { (i, _) -> -i })?.index
    }

    private fun tongue(l: String?): String = l?.trim()?.lowercase()?.take(2).orEmpty()

    /** One line for the trace when a twin plays. */
    fun twinLine(tracks: List<app.aurora.silo.AudioTrack>, named: Int, twin: Int): String {
        fun name(i: Int) = tracks.getOrNull(i)?.let { x -> listOfNotNull(x.codec, x.channels?.let { "$it ch" }).joinToString(" ") }.orEmpty()
        return "sound: track ${twin + 1} (${name(twin)}) in place of track ${named + 1} (${name(named)}): the output takes it with more channels than the app's decoder gives"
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

/**
 * Play after a pause of a minute or so.
 *
 * A paused player fills its buffer and then reads nothing. The connection to the server sits quiet, and somewhere
 * between the server and the television it is dropped. On the Cube a 70 s pause ended this way: Play pressed, no
 * byte came, the stall watch waited its 15 s, and the screen said "Nothing has arrived from your server for 80 s"
 * about a film nobody had asked to play. The picture came 25 s after Play. Now Play after a quiet pause opens the
 * connection again at once, at the same second, before the old one is found dead.
 */
object Idle {
    /** A pause this long, with the connection this quiet, gets a fresh connection on Play. */
    const val REOPEN_AFTER_MS = 45_000L

    /** [pausedMs]: how long the film was paused. [silentMs]: how long since the last byte came, null when none has. */
    fun reopen(pausedMs: Long, silentMs: Long?): Boolean =
        pausedMs >= REOPEN_AFTER_MS && (silentMs ?: 0L) >= REOPEN_AFTER_MS
}

/**
 * A file picked by hand plays as that file, or the viewer is told why not.
 *
 * Silo is free to play another version of a title than the one asked for, and says so only in a field of its
 * plan. A viewer who ticked the 4K file and got the 1080p one saw a pick which did nothing. The app now asks for
 * the picked file and no other. When Silo refuses, it asks again with the choice left open, and keeps the
 * refusal's words for the stream panel.
 */
object PickedFile {
    /** The account's limit refuses every file alike, so a second ask would only be refused again. */
    fun mayTryOthers(reason: String?): Boolean = reason != app.aurora.silo.StartRefusal.LIMIT

    /** What the viewer reads about the picked file. Silo's own message where it gave one. */
    fun why(reason: String?, message: String?): String {
        val said = message?.trim()?.takeIf { it.isNotEmpty() }
        val known = when (reason) {
            "transcoding_disabled" -> "Your server would have to convert the picked file for this device, and converting is turned off for it."
            "hdr_transcode_unsupported" -> "The picked file's HDR format does not play on this television, and your server has no way to convert it."
            "audio_transcoding_disabled" -> "The picked file's sound would have to be converted for this device, and your account is not allowed that."
            "source_unreadable" -> "Your server could not read the picked file."
            else -> null
        }
        return known ?: said ?: "Your server would not play the picked file on this device."
    }

    /** One line for the stream panel when another file plays than the one asked for. */
    fun note(asked: String, playing: String, refused: String?): String =
        if (refused != null) "$refused Playing $playing in its place."
        else "Your server chose $playing in place of $asked. Pick a version by hand to learn why."
}

/**
 * What the app declares about files sent as they are (Silo's "original_http" delivery).
 *
 * Silo converts a file whenever the device's declaration leaves a doubt, and a conversion costs the place
 * index, the picked sound track and often the 4K picture. Two declarations were wrong:
 *
 * The channel ceiling. The app sent the receiver's channel count, 2 for a television with no surround, as the
 * most channels it "can play". Silo then converted every 5.1 file to stereo AAC. The player decodes Dolby
 * Digital and Dolby Digital+ itself and mixes 5.1 down, so a file sent as it is has no ceiling. Silo's
 * contract says so: "a client whose player downmixes surround itself omits it".
 *
 * Dolby Vision profile 8. On a television without Dolby Vision the app declared no way to play such a file, and
 * Silo swapped in a lower version. Profile 8 carries one layer which an HEVC decoder plays as HDR10, HLG or SDR.
 * The app declares that and plays the file through the HEVC decoder.
 */
object DirectPlay {
    const val DV8_CLAIM = "client_dv8_base_layer_fallback_v1"

    /**
     * The name of HEVC's 10-bit profile, as Silo stores it from the file ("Main 10"). Silo compares a decoder's
     * profile names with the file's letter for letter, case aside. Up to 0.44.1 the app wrote "main10": no 10-bit
     * HEVC file matched, so no 4K HDR file ever played as a file. Silo swapped in a lower version, or refused a
     * pick with "HDR format does not play", which named the wrong cause.
     */
    const val HEVC_MAIN10 = "main 10"

    /** Claims on the original-file delivery. [hevc10] is true when the device has a 10-bit HEVC decoder. */
    fun claims(hevc10: Boolean): List<String> = listOfNotNull(SoundPick.CLAIM, DV8_CLAIM.takeIf { hevc10 })

    /** The most channels a delivery may carry, or null for no ceiling. Only a stream the server makes has one. */
    fun channelCeiling(delivery: String, receiverChannels: Int): Int? = if (delivery == SoundPick.ORIGINAL) null else receiverChannels

    /**
     * Why a Dolby Vision file goes through the HEVC decoder, or null to use the Dolby Vision decoder.
     * [defectModel] is a device which shows wrong colours on profile 8 files which also carry HDR10+.
     */
    fun baseLayerNote(profile: Int?, hdr10Plus: Boolean, tvShowsDolbyVision: Boolean, defectModel: Boolean): String? = when {
        profile == null -> null
        // No Fire TV lists profile 7; its base layer is plain HEVC HDR10.
        profile == 7 -> "Dolby Vision profile 7 plays as HDR10 on Fire TV"
        profile == 8 && !tvShowsDolbyVision -> "This television has no Dolby Vision. The file plays as HDR10."
        hdr10Plus && defectModel -> "Dolby Vision with HDR10+ plays as HDR10 on this Fire TV"
        else -> null
    }
}

/**
 * Which row of the Audio and Subtitles panel takes the focus as it opens.
 *
 * A panel in which no row takes the focus is dead: no key does anything and Back is the only way out. That
 * happened when the sound track the plan named had no row in the list. Some row always takes it now.
 */
object TrackFocus {
    enum class Row { Audio, Off, Subtitle }

    /** The sound row shown as playing: the plan's or the pick, when the list has such a row, else the default, else the first. */
    fun active(wanted: Int?, default: Int, count: Int): Int = when {
        count <= 0 -> 0
        wanted != null && wanted in 0 until count -> wanted
        default in 0 until count -> default
        else -> 0
    }

    /** With sound tracks listed the playing one takes it. With none, the subtitle shown, or Off. */
    fun first(audioCount: Int, shownSubtitle: Int): Row = when {
        audioCount > 0 -> Row.Audio
        shownSubtitle >= 0 -> Row.Subtitle
        else -> Row.Off
    }
}

/**
 * The player inside the app can stop answering, and no new stream mends that.
 *
 * On a Fire TV Cube, after an hour of films opened and closed, every film sent as a file stood at "loading" for a
 * minute and then failed, while the other Cube played the same file in under two seconds. Each close in that
 * stretch ran out of time. A restart of the app set it right. The app blamed the server ("has sent nothing for
 * 58 s"): the stream had come in for two seconds and then stopped, which is what a full buffer looks like when
 * nothing plays from it.
 *
 * The app now asks the player's own thread for a sign of life four times a second. No sign for [SLOW_MS]: the
 * thread's place in the code goes into the log, so the next report names the cause. No sign for [DEAD_MS], or a
 * stream which holds [HELD_MS] of film and has shown no picture: the viewer is told it is the player, and the
 * first button restarts the app at the same title.
 */
object PlayerThread {
    const val SLOW_MS = 4_000L
    const val DEAD_MS = 12_000L
    /** Film held and still no picture after [WAIT_MS]: the data is not what is missing. */
    const val HELD_MS = 8_000L
    const val WAIT_MS = 20_000L
    const val STUCK = "The stream arrived, and the player in this app has stopped answering. Restart the app to set it right. Your place is kept."

    /** True when the player, not the stream, is what stands still. */
    fun stuck(threadSilentMs: Long, begun: Boolean, aheadMs: Long, stuckMs: Long): Boolean =
        threadSilentMs >= DEAD_MS || (!begun && aheadMs >= HELD_MS && stuckMs >= WAIT_MS)

    /** A thread's place in the code, short enough for a log line. */
    fun place(name: String, frames: List<String>, most: Int = 14): String =
        "$name: " + if (frames.isEmpty()) "no frames" else frames.take(most).joinToString(" < ")
}

/** Words for a stream which keeps stopping to load. */
object StallWords {
    /** A request which took this long to answer is worth a line whenever it comes. */
    const val SLOW_MS = 2_000L
    /** The first requests of a stream are all logged: they are the wait before the first picture. */
    const val FIRST = 12

    fun worthALine(nth: Int, answerMs: Long): Boolean = nth <= FIRST || answerMs >= SLOW_MS

    /** One log line for request number [nth] of a stream, which asked for the file from byte [position] on. */
    fun open(nth: Int, position: Long, answerMs: Long): String = "request $nth at ${position shr 20} MB: answered in $answerMs ms"

    /** The line that ends it: how much of the file was read, and in what time. The film's index is one such request. */
    fun closed(nth: Int, bytes: Long, ms: Long): String = "request $nth: ${bytes / 1024} KB read in $ms ms"

    /**
     * Said once when playback keeps stopping and the viewer fixed the quality, so the app lowers nothing.
     * [needKbps] is what the stream needs, [linkKbps] what arrived lately. Either may be unknown.
     */
    fun fixedQuality(needKbps: Int?, linkKbps: Int?): String {
        fun mbps(k: Int) = "${(k + 500) / 1000} Mbps"
        val why = when {
            needKbps != null && linkKbps != null && linkKbps < needKbps -> "This file needs ${mbps(needKbps)} and about ${mbps(linkKbps)} arrives. "
            needKbps != null -> "This file needs ${mbps(needKbps)}. "
            else -> ""
        }
        return why + "Quality is fixed, so nothing is lowered. Set Preferred quality to Auto to let the app lower it."
    }
}

/**
 * A player which says it plays, holds film ahead of the picture, and stands still.
 *
 * On a Fire TV Cube a jump forward inside a film with DTS sound, decoded by the app, froze the picture twice of
 * twice: data kept arriving, and neither the picture nor the sound took any of it. Media3 gave up after ten
 * seconds, and the app then asked the server for a stream it makes. A new player on the same file ran at once.
 * So the wait is cut to [AFTER_MS] and the cure is local: the player is started again in place, and the server
 * is not asked. [TRIES] in a row is the limit; after that Media3's own time-out and the server route remain.
 */
object Jam {
    const val AFTER_MS = 3_000L
    /** With this much film held, the stream is not what the player waits for. */
    const val HELD_MS = 2_000L
    const val TRIES = 2
    /** A jam this soon after a jump is put down to the jump: further jumps in this film start the player again. */
    const val AFTER_JUMP_MS = 15_000L

    /** True when a player [ready] to play, [stuckMs] without movement and [aheadMs] of film in hand, is due a restart in place. */
    fun due(ready: Boolean, stuckMs: Long, aheadMs: Long, tries: Int, choosingAPlace: Boolean): Boolean =
        ready && !choosingAPlace && tries < TRIES && stuckMs >= AFTER_MS && aheadMs >= HELD_MS

    /** True when a jam [sinceJumpMs] after the last jump is the jump's doing. Null: no jump yet. */
    fun fromJump(sinceJumpMs: Long?): Boolean = sinceJumpMs != null && sinceJumpMs in 0..AFTER_JUMP_MS

    /** What the sound output is fed, for the log: a decoded sound's name is PCM, anything else goes on as it is in the file. */
    fun output(pcm: Boolean, channels: Int, hz: Int, bufferBytes: Int): String =
        "sound: output opened, ${if (pcm) "decoded sound" else "bitstream for the receiver"}, $channels ch, $hz Hz, buffer $bufferBytes bytes"

    /**
     * What the Fire TV says of the set and the receiver behind its HDMI socket, for the log. On Android 9 the player
     * sends Dolby as a bitstream only when this report allows it: the format named, and channels enough for the track.
     * [plugged] and [maxChannels] are null when the Fire TV holds no report at all.
     */
    fun set(android: Int, plugged: Boolean?, maxChannels: Int?, formats: List<String>, surroundSetting: Boolean, ac3: Boolean, eac3: Boolean): String {
        val socket = when (plugged) { null -> "no report from the HDMI socket"; true -> "HDMI plugged, ${maxChannels?.let { "$it ch at most" } ?: "channels not said"}, formats ${formats.ifEmpty { listOf("none named") }.joinToString(" ")}"; false -> "HDMI not plugged" }
        fun yes(b: Boolean) = if (b) "yes" else "no"
        return "sound: the set (Android $android): $socket, surround setting ${if (surroundSetting) "on" else "off"}. As a bitstream: Dolby Digital 5.1 ${yes(ac3)}, Dolby Digital+ 5.1 ${yes(eac3)}"
    }
}

/**
 * One sound output at a time.
 *
 * After a jump the player closes its sound output and opens a new one. Media3 closes on a thread of its own, so
 * the new output opened 2 to 30 ms before the old one was gone. On one Fire TV Cube this overlap, with 8 channels
 * of decoded sound, left the new output dead: one jump in three froze the picture. Every jump where the old
 * output closed first ran, ten of ten. So the new output now waits until the old one has closed, and [SETTLE_MS]
 * more. An old output which never reports its end is waited for [CAP_MS] at most.
 */
object Settle {
    const val SETTLE_MS = 100L
    const val CAP_MS = 800L

    /**
     * True while sound must be kept from the output: an old one is [closing] since [sinceFlushMs], or closed
     * [sinceClosedMs] ago (null while it has not).
     */
    fun hold(closing: Boolean, sinceFlushMs: Long, sinceClosedMs: Long?): Boolean = when {
        sinceFlushMs >= CAP_MS -> false
        closing -> true
        else -> sinceClosedMs != null && sinceClosedMs < SETTLE_MS
    }
}

