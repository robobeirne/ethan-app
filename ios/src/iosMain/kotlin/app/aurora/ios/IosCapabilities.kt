@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package app.aurora.ios

import app.aurora.silo.AudioPassthrough
import app.aurora.silo.ClientCapabilities
import app.aurora.silo.DeliveryCapability
import app.aurora.silo.DeviceContext
import app.aurora.silo.DeviceProfile
import app.aurora.silo.HdrDetails
import app.aurora.silo.OutputContext
import app.aurora.silo.PlaybackContext
import app.aurora.silo.SubtitleCapabilities
import app.aurora.silo.VideoDecode
import app.aurora.silo.lounge.DirectPlay
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.eligibleForHDRPlayback
import platform.CoreMedia.kCMVideoCodecType_HEVC
import platform.UIKit.UIDevice
import platform.UIKit.UIUserInterfaceIdiomPad
import platform.VideoToolbox.VTIsHardwareDecodeSupported

/**
 * What this iPhone or iPad plays, told to Silo so it sends the file as it is whenever AVPlayer
 * takes it. AVPlayer reads MP4, MOV and HLS; anything else, such as MKV, the server repackages.
 * It decodes AAC, Dolby Digital and Dolby Digital Plus, ALAC, FLAC and MP3; the server converts
 * TrueHD and DTS. VideoToolbox names no profiles or levels, so the readings go as Silo's
 * "platform_attested" tier, which checks codec, size, bit depth, frame rate and HDR only. Text subtitles in the stream show in the player's own subtitle menu.
 */
object IosCapabilities {

    /** 'av01' as a four-character code. Hardware AV1 arrived with the A17 Pro and M3 chips. */
    private const val AV1: UInt = 0x61763031u

    private val SOUND = listOf("aac", "ac3", "eac3", "alac", "flac", "mp3", "pcm")
    private val FILE_CONTAINERS = listOf("mp4", "m4v", "mov")

    fun measure(appVersion: String): DeviceProfile {
        val hevc = VTIsHardwareDecodeSupported(kCMVideoCodecType_HEVC)
        val av1 = VTIsHardwareDecodeSupported(AV1)
        val top = if (hevc) 2160 else 1080
        val video = buildList {
            // Every iPhone and iPad decodes H.264 in hardware.
            add(VideoDecode("h264", "VideoToolbox", listOf("baseline", "main", "high"), listOf(52), listOf(8), if (hevc) 3840 else 1920, top, 60, true))
            if (hevc) add(VideoDecode("hevc", "VideoToolbox", listOf("main", DirectPlay.HEVC_MAIN10), listOf(153), listOf(8, 10), 3840, 2160, 60, true))
            if (av1) add(VideoDecode("av1", "VideoToolbox", emptyList(), emptyList(), listOf(8, 10), 3840, 2160, 60, true))
        }
        val codecs = video.map { it.codec }
        val hdrScreen = AVPlayer.eligibleForHDRPlayback
        val hdr = HdrDetails(
            hdr10 = hdrScreen,
            hlg = hdrScreen,
            // AVPlayer plays Dolby Vision profiles 5 and 8 in MP4 and HLS on screens that show HDR.
            dolbyVisionProfiles = if (hdrScreen && hevc) listOf(5, 8) else emptyList(),
        )
        // Headphones, the speaker and AirPlay take sound decoded by the phone. Nothing passes through untouched.
        val passthrough = AudioPassthrough(passthroughCodecs = emptyList(), spatializerEnabled = false, maxChannels = 2)
        val subtitles = SubtitleCapabilities(
            embeddedText = true, sidecarText = false, assStyling = false,
            embeddedBitmap = false, sidecarBitmap = false, fontAttachments = false,
        )
        // A server-made stream may keep 5.1: the phone folds it down for headphones and spatialises it for AirPods.
        fun delivery(name: String, containers: List<String>) = DeliveryCapability(
            containers = containers,
            videoCodecs = codecs,
            audioDecodeCodecs = SOUND,
            audioPassthroughCodecs = emptyList(),
            maxChannels = DirectPlay.channelCeiling(name, 6),
            hdrDetails = hdr,
            subtitles = subtitles,
        )
        val device = UIDevice.currentDevice
        val tablet = device.userInterfaceIdiom == UIUserInterfaceIdiomPad
        val maxResolution = if (hevc) "2160p" else "1080p"
        return DeviceProfile(
            capabilities = ClientCapabilities(
                videoEvidence = "platform_attested",
                audioEvidence = "platform_attested",
                codecsVideo = codecs,
                codecsVideoHardware = codecs,
                codecsAudio = SOUND,
                containers = FILE_CONTAINERS,
                maxResolution = maxResolution,
                hdr = hdrScreen,
                hdrDetails = hdr,
                audioPassthrough = passthrough,
                videoDecode = video,
            ),
            context = PlaybackContext(
                formFactor = if (tablet) "tablet" else "phone",
                appVersion = appVersion,
                device = DeviceContext("ios", device.systemVersion, "Apple", device.model),
                output = OutputContext(hdr, passthrough, "pcm"),
                deliveries = mapOf(
                    "original_http" to delivery("original_http", FILE_CONTAINERS).copy(validatedClaims = DirectPlay.claims(hevc)),
                    "progressive" to delivery("progressive", listOf("mp4")),
                    "hls" to delivery("hls", listOf("hls")),
                ),
            ),
            pcmChannels = 2,
        )
    }
}
