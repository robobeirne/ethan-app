package app.aurora.tv.device

import android.content.Context
import android.hardware.display.DisplayManager
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.MediaCodecInfo
import android.media.MediaCodecInfo.CodecProfileLevel as PL
import android.media.MediaCodecList
import android.os.Build
import android.provider.Settings
import android.view.Display
import app.aurora.silo.AudioPassthrough
import app.aurora.silo.ClientCapabilities
import app.aurora.silo.DeliveryCapability
import app.aurora.silo.DeviceContext
import app.aurora.silo.DeviceProfile
import app.aurora.silo.HdrDetails
import app.aurora.silo.PassthroughEntry
import app.aurora.silo.OutputContext
import app.aurora.silo.PlaybackContext
import app.aurora.silo.SubtitleCapabilities
import app.aurora.silo.VideoDecode
import app.aurora.silo.lounge.DirectPlay
import app.aurora.silo.lounge.OwnSound
import app.aurora.tv.ui.player.AssSupport
import app.aurora.tv.ui.player.OwnDecoder

/**
 * Reads what this Fire TV decodes and what the attached TV and receiver accept,
 * from the platform itself. The server then picks direct play whenever the file
 * fits, and transcodes only what the hardware cannot handle.
 */
object DeviceCapabilities {

    private val VIDEO = linkedMapOf(
        "video/avc" to "h264",
        "video/hevc" to "hevc",
        "video/av01" to "av1",
        "video/x-vnd.on2.vp9" to "vp9",
        "video/x-vnd.on2.vp8" to "vp8",
        "video/mpeg2" to "mpeg2video",
        "video/mp4v-es" to "mpeg4",
    )
    private val AUDIO = linkedMapOf(
        "audio/mp4a-latm" to "aac",
        "audio/ac3" to "ac3",
        "audio/eac3" to "eac3",
        "audio/eac3-joc" to "eac3",
        "audio/true-hd" to "truehd",
        "audio/vnd.dts" to "dts",
        "audio/vnd.dts.hd" to "dts",
        "audio/flac" to "flac",
        "audio/opus" to "opus",
        "audio/vorbis" to "vorbis",
        "audio/mpeg" to "mp3",
        "audio/raw" to "pcm",
    )

    // Media3 extracts these itself; the hardware only sees the elementary streams.
    private val FILE_CONTAINERS = listOf("mp4", "m4v", "mov", "mkv", "webm", "ts", "avi", "ogg")

    @Volatile private var decoderList: List<MediaCodecInfo>? = null

    /**
     * [ownSound] is the "Decode lossless sound" setting. With it on, the kinds of sound the app's own decoder
     * plays join what the device decodes, on the deliveries which carry the file's tracks whole.
     */
    fun measure(context: Context, appVersion: String, ownSound: Boolean = false): DeviceProfile {
        // The decoders never change while the app runs. The television and the receiver do, so they are read anew.
        val decoders = decoderList ?: runCatching { MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filterNot { it.isEncoder } }
            .getOrDefault(emptyList()).also { if (it.isNotEmpty()) decoderList = it }

        val videoDecode = VIDEO.mapNotNull { (mime, name) -> describeVideo(decoders, mime, name) }
        val videoCodecs = videoDecode.map { it.codec }.distinct()
        val hardwareVideo = videoDecode.filter { it.hardware }.map { it.codec }.distinct()
        // Only formats a decoder on this device really decodes. Fire TV has no TrueHD or DTS
        // decoder: those reach a receiver as a bitstream (passthrough), or the app's own decoder
        // plays them (below). AAC and MP3 always decode.
        val audioDecode = (decoders.flatMap { it.supportedTypes.toList() }.mapNotNull { AUDIO[it.lowercase()] } + listOf("aac", "mp3"))
            .distinct()
        // What the app's own decoder adds: TrueHD and DTS-HD above all. Empty when the setting is off or the library is absent.
        val own = OwnDecoder.adds(ownSound, audioDecode)

        val display = (context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager).getDisplay(Display.DEFAULT_DISPLAY)
        val hdr = hdrDetails(display, decoders)
        val passthrough = passthrough(context)

        val maxDecodeHeight = videoDecode.maxOfOrNull { it.maxHeight ?: 0 } ?: 1080
        val displayHeight = display?.let { d ->
            if (Build.VERSION.SDK_INT >= 23) d.supportedModes.maxOfOrNull { minOf(it.physicalWidth, it.physicalHeight) } else null
        } ?: 1080
        val maxResolution = when (minOf(maxDecodeHeight, displayHeight)) {
            in 2000..Int.MAX_VALUE -> "2160p"
            in 1400 until 2000 -> "1440p"
            in 1000 until 1400 -> "1080p"
            else -> "720p"
        }

        val hevc10 = videoDecode.any { it.codec == "hevc" && 10 in it.bitDepths }
        val subtitles = SubtitleCapabilities(
            embeddedText = true, sidecarText = true, assStyling = AssSupport.available,
            embeddedBitmap = true, sidecarBitmap = false, fontAttachments = false,
        )
        fun delivery(name: String, containers: List<String>) = DeliveryCapability(
            containers = containers,
            videoCodecs = videoCodecs,
            audioDecodeCodecs = OwnSound.decodes(audioDecode, own, name),
            audioPassthroughCodecs = passthrough.passthroughCodecs,
            maxChannels = DirectPlay.channelCeiling(name, passthrough.maxChannels),
            hdrDetails = hdr,
            subtitles = subtitles,
        )

        return DeviceProfile(
            capabilities = ClientCapabilities(
                // "exact": every fact below comes from MediaCodecList and the HDMI sink's own
                // report, so Silo checks profiles and levels and validates passthrough.
                videoEvidence = "exact",
                audioEvidence = "exact",
                codecsVideo = videoCodecs,
                codecsVideoHardware = hardwareVideo,
                codecsAudio = OwnSound.decodes(audioDecode, own, null),
                containers = FILE_CONTAINERS,
                maxResolution = maxResolution,
                hdr = hdr.hdr10 || hdr.hlg || hdr.dolbyVisionProfiles.isNotEmpty(),
                hdrDetails = hdr,
                audioPassthrough = passthrough,
                videoDecode = videoDecode,
            ),
            context = PlaybackContext(
                appVersion = appVersion,
                appBuild = Build.DISPLAY,
                device = DeviceContext("firetv", Build.VERSION.RELEASE, Build.MANUFACTURER, Build.MODEL),
                output = OutputContext(hdr, passthrough, if (passthrough.passthroughCodecs.isNotEmpty()) "hdmi_bitstream" else "pcm"),
                deliveries = mapOf(
                    // The file itself: every sound track, no channel ceiling, Dolby Vision 8 by its base layer (DirectPlay).
                    "original_http" to delivery("original_http", FILE_CONTAINERS).copy(validatedClaims = DirectPlay.claims(hevc10)),
                    "progressive" to delivery("progressive", listOf("mp4", "mkv")),
                    "hls" to delivery("hls", listOf("hls")),
                ),
            ),
            ownSound = own,
            pcmChannels = pcmChannels(context),
        )
    }

    private fun describeVideo(decoders: List<MediaCodecInfo>, mime: String, name: String): VideoDecode? {
        val candidates = decoders.filter { info -> info.supportedTypes.any { it.equals(mime, true) } }
        if (candidates.isEmpty()) return null
        val best = candidates.firstOrNull { isHardware(it) } ?: candidates.first()
        val caps = runCatching { best.getCapabilitiesForType(mime) }.getOrNull() ?: return VideoDecode(name, best.name, hardware = isHardware(best))
        val video = caps.videoCapabilities
        val profiles = mutableSetOf<String>()
        val levels = mutableSetOf<Int>()
        val depths = mutableSetOf(8)
        for (pl in caps.profileLevels) {
            when (mime) {
                "video/avc" -> {
                    profiles += when (pl.profile) {
                        PL.AVCProfileBaseline, PL.AVCProfileConstrainedBaseline -> "baseline"
                        PL.AVCProfileMain -> "main"
                        PL.AVCProfileHigh, PL.AVCProfileConstrainedHigh -> "high"
                        PL.AVCProfileHigh10 -> "high10".also { depths += 10 }
                        else -> continue
                    }
                    avcLevel(pl.level)?.let { levels += it }
                }
                "video/hevc" -> {
                    profiles += when (pl.profile) {
                        PL.HEVCProfileMain -> "main"
                        PL.HEVCProfileMain10, PL.HEVCProfileMain10HDR10 -> DirectPlay.HEVC_MAIN10.also { depths += 10 }
                        else -> if (Build.VERSION.SDK_INT >= 29 && pl.profile == PL.HEVCProfileMain10HDR10Plus) DirectPlay.HEVC_MAIN10.also { depths += 10 } else continue
                    }
                    hevcLevel(pl.level)?.let { levels += it }
                }
                "video/x-vnd.on2.vp9" -> if (pl.profile == PL.VP9Profile2 || pl.profile == PL.VP9Profile2HDR) depths += 10
                "video/av01" -> if (Build.VERSION.SDK_INT >= 29 && pl.profile != PL.AV1ProfileMain8) depths += 10
            }
        }
        val maxW = video?.supportedWidths?.upper
        val maxH = video?.supportedHeights?.upper
        val fps = runCatching { video?.getSupportedFrameRatesFor(maxW ?: 1920, maxH ?: 1080)?.upper?.toInt() }.getOrNull()
            ?: video?.supportedFrameRates?.upper
        return VideoDecode(
            codec = name,
            decoderName = best.name,
            profiles = profiles.toList(),
            levels = levels.toList().sorted().takeLast(1),
            bitDepths = depths.sorted(),
            maxWidth = maxW,
            maxHeight = maxH,
            maxFrameRate = fps,
            hardware = isHardware(best),
        )
    }

    private fun isHardware(info: MediaCodecInfo): Boolean =
        if (Build.VERSION.SDK_INT >= 29) info.isHardwareAccelerated
        else !info.name.startsWith("OMX.google.", true) && !info.name.startsWith("c2.android.", true)

    // ffprobe numbering, which Silo stores: H.264 level 5.1 is 51, HEVC level 5.1 is 153.
    private fun avcLevel(l: Int): Int? = when (l) {
        PL.AVCLevel3 -> 30; PL.AVCLevel31 -> 31; PL.AVCLevel32 -> 32
        PL.AVCLevel4 -> 40; PL.AVCLevel41 -> 41; PL.AVCLevel42 -> 42
        PL.AVCLevel5 -> 50; PL.AVCLevel51 -> 51; PL.AVCLevel52 -> 52
        else -> null
    }

    private fun hevcLevel(l: Int): Int? = when (l) {
        PL.HEVCMainTierLevel4, PL.HEVCHighTierLevel4 -> 120
        PL.HEVCMainTierLevel41, PL.HEVCHighTierLevel41 -> 123
        PL.HEVCMainTierLevel5, PL.HEVCHighTierLevel5 -> 150
        PL.HEVCMainTierLevel51, PL.HEVCHighTierLevel51 -> 153
        PL.HEVCMainTierLevel52, PL.HEVCHighTierLevel52 -> 156
        PL.HEVCMainTierLevel6, PL.HEVCHighTierLevel6 -> 180
        PL.HEVCMainTierLevel61, PL.HEVCHighTierLevel61 -> 183
        PL.HEVCMainTierLevel62, PL.HEVCHighTierLevel62 -> 186
        else -> null
    }

    private fun hdrDetails(display: Display?, decoders: List<MediaCodecInfo>): HdrDetails {
        val types = display?.hdrCapabilities?.supportedHdrTypes?.toSet().orEmpty()
        val dv = if (Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION in types) dolbyVisionProfiles(decoders) else emptyList()
        return HdrDetails(
            hdr10 = Display.HdrCapabilities.HDR_TYPE_HDR10 in types,
            hdr10Plus = Build.VERSION.SDK_INT >= 29 && Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS in types,
            hlg = Display.HdrCapabilities.HDR_TYPE_HLG in types,
            dolbyVisionProfiles = dv,
        )
    }

    private fun dolbyVisionProfiles(decoders: List<MediaCodecInfo>): List<Int> = decoders
        .filter { info -> info.supportedTypes.any { it.equals("video/dolby-vision", true) } }
        .flatMap { info -> runCatching { info.getCapabilitiesForType("video/dolby-vision").profileLevels.toList() }.getOrDefault(emptyList()) }
        .mapNotNull {
            when (it.profile) {
                PL.DolbyVisionProfileDvheDtr -> 4
                PL.DolbyVisionProfileDvheStn -> 5
                PL.DolbyVisionProfileDvheDtb -> 7
                PL.DolbyVisionProfileDvheSt -> 8
                PL.DolbyVisionProfileDvavSe -> 9
                else -> null
            }
        }.distinct().sorted()

    /** How many channels of plain PCM the HDMI output says it takes. Two when it says nothing. */
    private fun pcmChannels(context: Context): Int = runCatching {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter(::hdmi).maxOfOrNull { d -> d.channelCounts.maxOrNull() ?: 2 } ?: 2
    }.getOrDefault(2).coerceIn(2, 8)

    private fun hdmi(d: AudioDeviceInfo): Boolean = d.type == AudioDeviceInfo.TYPE_HDMI || d.type == AudioDeviceInfo.TYPE_HDMI_ARC ||
        (Build.VERSION.SDK_INT >= 31 && d.type == AudioDeviceInfo.TYPE_HDMI_EARC)

    /** Layout names as ffprobe (and so Silo) writes them, grouped by channel count. */
    private val LAYOUTS = mapOf(
        1 to listOf("mono"), 2 to listOf("stereo", "2.0"), 3 to listOf("2.1", "3.0"), 4 to listOf("4.0", "quad", "3.1"),
        5 to listOf("5.0", "5.0(side)", "4.1"), 6 to listOf("5.1", "5.1(side)", "6.0"), 7 to listOf("6.1", "7.0"),
        8 to listOf("7.1", "7.1(wide)", "7.1(wide-side)", "5.1.2"),
    )

    /** What each bitstream codec carries at most: AC-3 5.1, the others 7.1. */
    fun passthroughEntries(codecs: List<String>, maxChannels: Int): List<PassthroughEntry> = codecs.map { c ->
        val top = minOf(maxChannels, if (c == "ac3") 6 else 8)
        val counts = (1..top).toList()
        PassthroughEntry(c, counts, counts.flatMap { LAYOUTS[it].orEmpty() })
    }

    /**
     * Bitstream formats the HDMI sink accepts. Fire OS also exposes the user's
     * "Dolby Digital Plus" surround setting, which Amazon documents as the
     * signal to send AC-3 and E-AC-3 untouched.
     */
    private fun passthrough(context: Context): AudioPassthrough {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val codecs = mutableSetOf<String>()
        var channels = 2
        for (d in am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            if (!hdmi(d)) continue
            d.channelCounts.maxOrNull()?.let { channels = maxOf(channels, it) }
            for (e in d.encodings) codecs += when (e) {
                AudioFormat.ENCODING_AC3 -> "ac3"
                AudioFormat.ENCODING_E_AC3 -> "eac3"
                AudioFormat.ENCODING_DTS, AudioFormat.ENCODING_DTS_HD -> "dts"
                AudioFormat.ENCODING_DOLBY_TRUEHD -> "truehd"
                else -> if (Build.VERSION.SDK_INT >= 28 && e == AudioFormat.ENCODING_E_AC3_JOC) "eac3" else continue
            }
        }
        val surround = runCatching { Settings.Global.getInt(context.contentResolver, "external_surround_sound_enabled", 0) == 1 }
            .getOrDefault(false)
        if (surround) { codecs += "ac3"; codecs += "eac3"; channels = maxOf(channels, 6) }
        if (codecs.isNotEmpty()) channels = maxOf(channels, 6)
        val list = codecs.sorted()
        return AudioPassthrough(passthroughCodecs = list, spatializerEnabled = false, maxChannels = channels, entries = passthroughEntries(list, channels))
    }
}
