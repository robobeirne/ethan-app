package app.aurora.silo.offline

import app.aurora.silo.Item
import app.aurora.silo.discover.Kids
import app.aurora.silo.discover.KidsLevel
import app.aurora.silo.fixed
import kotlinx.serialization.Serializable

/** Whose download it is: the same person on another server is another owner. */
@Serializable
data class Owner(val server: String, val account: String, val profileId: String, val profileName: String = "")

enum class Stage {
    /** The server is making the file. */
    Preparing,
    /** Ready to come over, waiting its turn or for a connection. */
    Queued,
    Transferring,
    Paused,
    Done,
    Failed,
}

/** Why a download stands still. Every one has words a viewer can act on: see [OfflineRules.line]. */
enum class Why { None, Network, Wifi, Space, Limit, Profile, SignIn, Server }

/**
 * What the age check asks of a title. It is kept with the download: a child's screen lists and plays what
 * is here with no server in reach, by the same rule as what comes from the server.
 */
@Serializable
data class Rated(val rating: String? = null, val advised: Int? = null, val genres: List<String> = emptyList()) {
    /** This, with what it lacks taken from [o]. */
    fun or(o: Rated?): Rated = if (o == null) this else Rated(rating?.takeIf { it.isNotBlank() } ?: o.rating, advised ?: o.advised, genres.ifEmpty { o.genres })
    /** Nothing is known: the title is one to ask the server about. */
    val blank: Boolean get() = rating.isNullOrBlank() && advised == null && genres.isEmpty()
    companion object { fun of(i: Item) = Rated(i.contentRating, i.advisoryAge, i.genres) }
}

/** One title on this device, or on its way here. */
@Serializable
data class LocalDownload(
    /** This device's own name for it, and its folder's. */
    val key: String,
    /** The entry on the server. */
    val entryId: String,
    val owner: Owner,
    /** The proof of a PIN, kept so a locked profile's download goes on after a switch. */
    val profileToken: String? = null,
    /** The film, or the series an episode belongs to. */
    val contentId: String,
    val episodeId: String? = null,
    val fileId: String? = null,
    val quality: String = DownloadCapability.ORIGINAL,
    val deliveryFormat: String = "",
    val revision: Long = 0,
    val title: String = "",
    val seriesTitle: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val year: Int? = null,
    /** Asked for by a child, in Kids mode: until it is here the child may call it off. */
    val byChild: Boolean = false,
    val stage: Stage = Stage.Queued,
    val why: Why = Why.None,
    /** What went wrong, in words, when [stage] is Failed. */
    val problem: String? = null,
    /** While preparing: the part made so far, 0 to 1, and the place in the server's queue. */
    val made: Double? = null,
    val place: Int? = null,
    /** The whole file's size. 0 until known. */
    val bytes: Long = 0,
    /** Bytes here when last written down. [Live] has the running count. */
    val done: Long = 0,
    /** The file's mark on the server, so a changed file never gets joined to half of the old one. */
    val tag: String? = null,
    val media: String? = null,
    /** Pictures and subtitles are here, or the server has none. */
    val assets: Boolean = false,
    val addedAt: Long = 0,
    val doneAt: Long? = null,
    /** The server has been told the file arrived. */
    val told: Boolean = false,
    val position: Double = 0.0,
    val duration: Double = 0.0,
    val watched: Boolean = false,
    /** For the age check: the title's own certificate, and for an episode its series'. Null in a download from before they were kept. */
    val rated: Rated? = null,
    val seriesRated: Rated? = null,
) {
    val itemId: String get() = episodeId ?: contentId
    val isEpisode: Boolean get() = episodeId != null
    val active: Boolean get() = stage == Stage.Preparing || stage == Stage.Queued || stage == Stage.Transferring
    val acting: Acting get() = Acting(owner.profileId, profileToken)
    /** "S1:E2", or null for a film. */
    val episodeLabel: String? get() = if (season != null && episode != null) "S$season:E$episode" else null
    /** 0 to 1 while part way through. */
    val progress: Float? get() = if (!watched && duration > 0 && position > 0) (position / duration).coerceIn(0.0, 1.0).toFloat() else null
}

/** A download the server still has to forget, kept while it is out of reach. */
@Serializable
data class Farewell(val entryId: String, val owner: Owner, val token: String? = null)

/** A place reached, waiting to go up to the server. */
@Serializable
data class Kept(val event: ProgressEvent, val owner: Owner, val token: String? = null)

/** This device's choices about downloads, the same for every profile. */
@Serializable
data class OfflineSettings(
    /** A preset's name, or "auto". */
    val quality: String = AUTO,
    val wifiOnly: Boolean = true,
    val deleteWatched: Boolean = false,
) {
    companion object { const val AUTO = "auto" }
}

/** Everything the device keeps about its downloads, one file on disk. */
@Serializable
data class Book(
    val items: List<LocalDownload> = emptyList(),
    val farewells: List<Farewell> = emptyList(),
    val events: List<Kept> = emptyList(),
    val settings: OfflineSettings = OfflineSettings(),
    /** The server's last word on downloads, for screens drawn with no connection. */
    val capability: DownloadCapability? = null,
) {
    fun of(owner: Owner?): List<LocalDownload> = if (owner == null) emptyList() else items.filter { it.owner.same(owner) }
}

/** The name on a profile changes; its download does not change hands. */
fun Owner.same(o: Owner) = server == o.server && account == o.account && profileId == o.profileId

/** The running count of the file coming over now. */
data class Live(val done: Long, val perSecond: Long)

/** The rules and the words of downloads. Plain functions, so tests read them. */
object OfflineRules {
    /** Space left alone on the device, so a download never fills it. */
    const val KEEP_FREE = 1_000_000_000L
    const val DEFAULT_PRESET = "5mbps"
    /** Past this part of the runtime a title counts as watched here. The server applies its own mark. */
    const val WATCHED = 0.9

    /**
     * Whether Kids mode lets this download through: the rule of every list, [Kids.judge]. An episode with no
     * certificate of its own goes by its series. What nobody wrote down is unknown, and unknown does not pass.
     */
    fun suits(d: LocalDownload, level: KidsLevel): Boolean {
        fun Rated?.asked(type: String) = Item(d.itemId, type = type, contentRating = this?.rating, advisoryAge = this?.advised, genres = this?.genres.orEmpty())
        Kids.judge(d.rated.asked(if (d.isEpisode) "episode" else "movie"), level)?.let { return it }
        return d.isEpisode && Kids.suits(d.seriesRated.asked("series"), level)
    }

    /** The preset asked for: this device's choice when the server offers it, else a size that suits a phone, else the file as it is. */
    fun preset(cap: DownloadCapability, wanted: String): String = when {
        wanted != OfflineSettings.AUTO && offered(cap).contains(wanted) -> wanted
        wanted == DownloadCapability.ORIGINAL || !cap.converts -> DownloadCapability.ORIGINAL
        DEFAULT_PRESET in cap.presets -> DEFAULT_PRESET
        else -> cap.presets.firstOrNull { it != DownloadCapability.ORIGINAL } ?: DownloadCapability.ORIGINAL
    }

    /** How much more room a file of [bytes] needs than the [room] there is. Null when it fits, or when nobody knows its size. */
    fun short(bytes: Long?, room: Long): Long? = bytes?.let { it - room }?.takeIf { it > 0 }

    /** The size to offer first: the one [wanted] when it fits, else the largest that does, else none. A size nobody knows counts as fitting only when it is the one wanted. */
    fun fitting(sizes: List<Pair<String, Long?>>, room: Long, wanted: String): String? {
        val w = sizes.firstOrNull { it.first == wanted }
        if (w != null && short(w.second, room) == null) return wanted
        return sizes.filter { it.second != null && short(it.second, room) == null }.maxByOrNull { it.second!! }?.first
    }

    /** The presets this account gets. Smaller copies need the server to make them. */
    fun offered(cap: DownloadCapability): List<String> = cap.presets.filter { it == DownloadCapability.ORIGINAL || cap.converts }

    /** What a preset is called, "5 Mbps · up to 1080p". */
    fun presetName(preset: String, cap: DownloadCapability?): String {
        if (preset == OfflineSettings.AUTO) return "Automatic"
        if (preset == DownloadCapability.ORIGINAL) return "Original file"
        val o = cap?.options?.firstOrNull { it.preset == preset }
        val rate = o?.kbps?.let { "${it / 1000} Mbps" } ?: (preset.removeSuffix("mbps") + " Mbps")
        return rate + (o?.maxHeight?.let { " · up to ${it}p" } ?: "")
    }

    /** About how large a copy at [kbps] turns out: the picture at its cap plus stereo sound. */
    fun estimate(kbps: Int, seconds: Double): Long = ((kbps + 192) * 125.0 * seconds).toLong()

    /** "3.4 GB", "820 MB". Counted in thousands, as phone settings count. */
    fun size(bytes: Long): String = when {
        bytes >= 100_000_000_000 -> "${bytes / 1_000_000_000} GB"
        bytes >= 1_000_000_000 -> fixed(bytes / 1e9, 1) + " GB"
        bytes >= 1_000_000 -> "${bytes / 1_000_000} MB"
        else -> "1 MB".takeIf { bytes > 0 } ?: "0 MB"
    }

    private fun left(seconds: Long): String = when {
        seconds < 60 -> "less than a minute left"
        seconds < 3600 -> "${(seconds + 59) / 60} min left"
        else -> "${seconds / 3600} h ${(seconds % 3600) / 60} min left"
    }

    /** One line on where a download stands. */
    fun line(d: LocalDownload, live: Live? = null): String {
        val done = live?.done ?: d.done
        val part = if (d.bytes > 0) "${size(done)} of ${size(d.bytes)}" else size(done)
        return when (d.stage) {
            Stage.Done -> size(d.bytes)
            Stage.Paused -> if (done > 0) "Paused · $part" else "Paused"
            Stage.Failed -> d.problem ?: "This download stopped."
            Stage.Transferring -> listOfNotNull(part, live?.perSecond?.takeIf { it > 0 && d.bytes > 0 }?.let { left((d.bytes - done).coerceAtLeast(0) / it) }).joinToString(" · ")
            Stage.Preparing -> when {
                waits(d.why) != null -> waits(d.why)!!
                d.made != null -> "Your server is making this file: ${(d.made * 100).toInt()}%"
                d.place != null && d.place > 1 -> "Your server makes ${d.place - 1} other ${if (d.place == 2) "file" else "files"} first"
                else -> "Your server is making this file"
            }
            Stage.Queued -> waits(d.why) ?: "Waiting its turn"
        }
    }

    private fun waits(w: Why): String? = when (w) {
        Why.None -> null
        Why.Network -> "No connection. It goes on by itself."
        Why.Wifi -> "Waiting for Wi-Fi"
        Why.Space -> "Not enough free space. Delete something, then tap Try again."
        Why.Limit -> "Your server limits downloads at once. It goes on by itself."
        Why.Profile -> "Open this profile once to go on"
        Why.SignIn -> "Sign in again to go on"
        Why.Server -> "Your server is not ready. It goes on by itself."
    }

    /**
     * Why this device cannot play a file as it is, or null when it can. With conversion off Silo
     * hands over a file the device has no decoder for, so the device looks for itself.
     */
    fun misfit(codecVideo: String?, codecAudio: String?, resolution: String?, hdr: Boolean, device: app.aurora.silo.DeviceProfile): String? {
        val video = codec(codecVideo)
        val name = videoName(video)
        if (video.isNotEmpty() && video !in device.capabilities.codecsVideo) return "This device cannot play $name video"
        val decoder = device.capabilities.videoDecode.firstOrNull { it.codec == video }
        val tall = height(resolution)
        // The class names the frame's width too, and a decoder counts either side as its longer one.
        val long = listOfNotNull(decoder?.maxWidth, decoder?.maxHeight).maxOrNull()
        if (tall != null && long != null && long < widthOf(tall)) return "This device cannot play $name in ${if (tall >= 2160) "4K" else "${tall}p"}"
        if (hdr && decoder != null && decoder.bitDepths.isNotEmpty() && 10 !in decoder.bitDepths) return "This device cannot play HDR video"
        val sound = codecAudio?.lowercase()?.trim().orEmpty()
        if (sound.isNotEmpty() && !device.playsSound(sound)) return "This device cannot play ${sound.uppercase()} sound"
        return null
    }

    /** The same for the kind of file: iPhone and iPad open MP4 and MOV, and no MKV. */
    fun misfit(container: String, device: app.aurora.silo.DeviceProfile): String? {
        val e = extension(container)
        val known = device.capabilities.containers.map { extension(it) }
        return if (e == "video" || known.isEmpty() || e in known) null else "This device cannot open ${e.uppercase()} files"
    }

    private fun codec(c: String?): String = when (val v = c?.lowercase()?.trim().orEmpty()) { "h265", "x265", "hvc1", "hev1" -> "hevc"; "avc", "avc1", "x264", "h.264" -> "h264"; "h.265" -> "hevc"; else -> v }
    private fun videoName(c: String) = when (c) { "h264" -> "H.264"; "hevc" -> "HEVC"; "av1" -> "AV1"; "vp9" -> "VP9"; "vc1" -> "VC-1"; "mpeg2video" -> "MPEG-2"; else -> c.uppercase() }
    private fun height(r: String?): Int? = when (val v = r?.lowercase()?.trim().orEmpty()) { "4k", "uhd" -> 2160; "" -> null; else -> v.removeSuffix("p").toIntOrNull() }

    private fun widthOf(tall: Int) = when { tall >= 2160 -> 3840; tall >= 1440 -> 2560; tall >= 1080 -> 1920; tall >= 720 -> 1280; else -> 0 }

    /** The file's ending. Players read the bytes and not the name; the name helps a person who looks. */
    fun extension(container: String): String {
        val c = container.lowercase()
        return when {
            "matroska" in c || "mkv" in c -> "mkv"
            "webm" in c -> "webm"
            "mp4" in c || "mov" in c || "m4v" in c -> "mp4"
            "mpegts" in c || c == "ts" -> "ts"
            "avi" in c -> "avi"
            else -> "video"
        }
    }

    /** Whether the server's reason for leaving an episode out needs words. */
    fun skipped(items: List<SkippedEpisode>): String? {
        if (items.isEmpty()) return null
        val n = items.size
        val noun = if (n == 1) "1 episode was" else "$n episodes were"
        return when {
            items.all { it.reason == "no_file" } -> "$noun left out: your server has no file for ${if (n == 1) "it" else "them"}."
            items.all { it.reason == "quality_unavailable" } -> "$noun left out: not available in this quality."
            else -> "$noun left out."
        }
    }
}
