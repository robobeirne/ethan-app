# Fire TV playback & platform research for "Ethan" (Media3 + Compose, minSdk 25, targetSdk 34)

Research date: 2026-12-08. All web sources accessed on that date unless stated. "Unverified" = not confirmed by a primary source or by testing; "Inference" = my reading of code/docs, not a published statement.

---

## 0. Headline findings (read first)

1. **Half of the "current" Fire TV Stick line-up can no longer run Ethan at all.** Fire TV Stick 4K Select (2025, AFTCA002), Fire TV Stick 4K 3rd Gen (2026, AFTCR001) and Fire TV Stick HD (2026, AFTCL001) run **Vega OS 2.0** (Linux, React Native), not Fire OS. Amazon: "your Fire OS APK does not run there… no ART runtime, no Activities, no APKs." The 2026 Stick HD is sold under the same name as the 2024 Fire OS Stick HD. Sideloading is blocked on Vega. Existing Fire OS devices will not be migrated to Vega (AFTVnews, 2026-10-05). Jellyfin's 0.20 release notes (2026-11-10) say the same and that a separate Vega app is in development.
2. **Every Fire OS device in scope reports a 32-bit ABI** (Amazon spec pages: "applicationBinaryInterfaceAbi: 32-bit" for AFTKRT, AFTKM, AFTMA08C15, AFTGAZL, AFTR, AFTSS, AFTKA). Any native code (libmpv, FFmpeg decoder extension, libass, AV1 dav1d) must ship `armeabi-v7a`, or the app will not install/run.
3. **Dolby Vision on Fire TV**: Amazon lists DV Profiles 4-MEL, 5, 8, 9 and 10 for the 2023+ sticks and the Cube 3rd gen. **Profile 7 is not listed.** Media3 only gained HEVC fallback for backward-compatible Profile 7 in **1.12.0 (dated 2026-12-09 in RELEASENOTES)**; before that, Profile 7 could be routed to a DV decoder that cannot decode it. Separately, **DV Profile 8.1 + HDR10+ in the same file** gives freezes/black/purple screens on MT8696-based Fire TV sticks (androidx/media #1895, open since 2024-11-17; PR #3085 open).
4. **Lossless audio**: Amazon lists TrueHD (Atmos) passthrough and "DTS-HD passthrough (basic profile)" on 4K 2nd gen / 4K Max 2nd gen / 4K Plus / Cube 3rd gen. In practice, Android-API (AudioTrack) players frequently get TrueHD but only the DTS core for DTS-HD MA/DTS:X; Kodi (own IEC61937 packer) reports full DTS-HD MA/DTS:X (forum reports, not Amazon-confirmed).
5. **Fire TV home-screen integration is effectively closed to a personal media-server client.** "Continue Watching" requires the Fire TV Integration SDK *plus catalog integration with content IDs that match an Amazon-ingested catalog plus allowlisting*. The legacy "Recommended by your apps" row was reportedly dropped in May 2025. Alexa search (VSK) also requires catalog integration. What *is* available: Alexa transport voice controls via MediaSession with one manifest permission.
6. **Frame-rate matching**: Amazon documents `preferredDisplayModeId` (and its UHDHelper wrapper) for HDMI mode switching; it does **not** document `Surface.setFrameRate`. Do the mode switch **before** preparing the player / creating the AudioTrack; switching mid-session has been associated with AudioTrack failures, forced transcodes and A/V sync drift on Fire TV in Plex reports.

---

## 1. Per-device capabilities

Primary source: Amazon developer device specifications for Fire TV streaming media players (developer.amazon.com/docs/device-specs/device-specifications-fire-tv-streaming-media-player), extracted 2026-12-08 from the page's embedded data. The OS/API values come from the page's `osVersion`/`androidVersion` fields.

### 1.1 Fire OS devices in Ethan's target list

| Device (build model) | Year | SoC / CPU / GPU | RAM | OS (API) | Video codecs (Amazon spec) | HDR | Dolby Vision (Amazon wording) | Audio (Amazon wording) |
|---|---|---|---|---|---|---|---|---|
| **Fire TV Stick Lite** (AFTSS) | 2020 | MediaTek MT8695D, quad 1.7 GHz, IMG GE8300 | 1 GB DDR4 | Fire OS 7 (API 28) | HEVC HW up to 1080p60, 20 Mbps, Main10 L4.1; H.264 1080p60 High L4; VP9 1080p60 Profile 2, 20 Mbps; **no AV1** | HDR10, HDR10+, HLG | **None** | "HDMI Audio passthrough for Dolby Digital, Dolby Digital+, Dolby Atmos, and DTS" |
| **Fire TV Stick HD** (AFTSS, same build model as Lite) | 2024 | MT8695D, quad 1.7 GHz, GE8300 | 1 GB | Fire OS 7 (API 28) | Same as Lite | HDR10, HDR10+, HLG | None | Same as Lite |
| Fire TV Stick 3rd Gen (AFTSSS) (for reference) | 2020 | MT8695D | 1 GB | Fire OS 7 (API 28) | Same as Lite | HDR10, HDR10+, HLG | None | Lists Atmos (EC3_JOC), AC3, EAC3; DTS not listed |
| **Fire TV Stick 4K 2nd Gen** (AFTKM) | 2023 | MT8696D, 4x A55 1.7 GHz, GE9215 650 MHz | 2 GB LPDDR4 | Fire OS 8 (API 30) | AV1 HW 4Kp60, 100 Mbps, Main L5.1, 8/10-bit; HEVC 4Kp60, 35 Mbps, Main10 L5.1; H.264 4Kp60, 20 Mbps, High10 L5.2; VP9 4Kp60 Profile 2, 30 Mbps | HDR10, HDR10+, HLG, DV | "Profile 4-MEL, 5, 8, 9 & 10 (Up to Level 9 for profiles 5, 8 and 10. Up to Level 5 for Profile 9)" | "Dolby MAT transcoding for Streaming application"; AC3 / EAC3 / Atmos (DDP+JOC) / AC4 (Atmos); "Dolby TrueHD (Atmos) passthrough"; "DTS passthrough"; "DTS-HD passthrough (basic profile)"; MPEG-H passthrough |
| **Fire TV Stick 4K Max 2nd Gen** (AFTKRT) | 2023 | MT8696T, 4x A55 2.0 GHz, GE9215 850 MHz | 2 GB LPDDR4 | Fire OS 8 (API 30) | Same as 4K 2nd Gen | Same | Same as 4K 2nd Gen | Same as 4K 2nd Gen |
| Fire TV Stick 4K Plus (AFTMA08C15) (current, Fire OS) | 2025 | MT8696D, 4x A55 1.7 GHz, GE9215 650 MHz | 2 GB | Fire OS 8 (API 30) | Same as 4K 2nd Gen | Same | Same | Same |
| Fire TV Stick 4K Max 1st Gen (AFTKA) (for reference) | 2021 | MT8696, quad 1.8 GHz, GE9215 750 MHz | 2 GB | Fire OS 7 (API 28) | AV1 4Kp60 100 Mbps; HEVC 4Kp60 35 Mbps; VP9 4Kp60 | HDR10, HDR10+, HLG, DV | "Profile 4-MEL, 5, 8, 9" (no 10) | Lists Atmos (EC3_JOC), AC3, EAC3; TrueHD/DTS not listed |
| Fire TV Stick 4K 1st Gen (AFTMM) (for reference) | 2018 | MTK8695 | — | Fire OS 6 (API 25) | — | — | — | — |
| **Fire TV Cube 2nd Gen** (AFTR) | 2019 | Amlogic S922X hexa-core (4x 2.2 GHz + 2x 1.9 GHz), Mali-G52 MP2 | 2 GB DDR4 | Fire OS 7 (API 28) | HEVC 2160p60 "Main Profile Level 5.1" (display section says 2160p60 10-bit); H.264 2160p30 / 1080p60 L4; VP9 2160p60 "(with limitations)"; **no AV1** | HDR10, HLG, HDR10+, DV | DV listed, **profiles not stated** (unverified which) | Lists Atmos (EC3_JOC), AC3, EAC3 (16-bit); TrueHD/DTS not listed (unverified in practice) |
| **Fire TV Cube 3rd Gen** (AFTGAZL) | 2022 | Amlogic POP1-G, 4x A73 2.2 GHz + 4x A53 2.0 GHz, Mali-G52 MP8 | 2 GB LPDDR4/x | Fire OS 7 (API 28) | HEVC 2160p60 Main10 L5.1; H.264 2160p30/1080p60 High L5.1; AV1 2160p60 Main 10-bit L5.1; VP9 2160p60 Profile 2, 30 Mbps "(with limitations)" | HDR10, HDR10+, HLG, DV | "Profile 4-MEL, 5, 8, 9 and 10 (Up to Level 9 for profiles 5 and 8. Up to Level 5 for Profile 9.)" | Dolby MAT transcoding (streaming + HDMI input); TrueHD passthrough; DTS passthrough; "DTS-HD passthrough (basic profile)"; AC3/EAC3/Atmos(DDP+JOC)/AC4/TrueHD(Atmos); MPEG-H passthrough; built-in 10/100 Ethernet |

Notes:
- Ethernet on sticks: "10/100 Mbps (with external dongle)". Cube 3rd gen: built-in 10/100. A 100 Mbps link (≈90+ Mbps usable) is below peak bitrates of many UHD Blu-ray remuxes; forum users report fixing remux buffering with third-party gigabit USB adapters or 5 GHz Wi-Fi (Plex/Emby/Jellyfin forum anecdotes; not Amazon-confirmed).
- Decoder bitrate figures (HEVC 35 Mbps, VP9 30 Mbps, AV1 100 Mbps) are Amazon's spec values. Community reports show higher-bitrate HEVC remuxes playing on 4K sticks, so treat 35 Mbps as a guaranteed floor, not a hard ceiling (**unverified**: no controlled measurement found).
- Lite and HD 2024 share build model `AFTSS`, so `Build.MODEL` cannot tell them apart.
- Fire OS 7 = Android 9 / API 28. Fire OS 8 = Android 10+11 / API 30. Fire OS 6 = API 25. minSdk 25 therefore covers every Fire OS device in scope. Media3 1.12+ needs API 24+ (Media3 Surface doc), so this is fine.
- Fire OS version can change with OTA updates. The Cube 3rd gen was still listed as Fire OS 7 on 2026-12-08.

### 1.2 Vega OS devices (cannot run Ethan)

| Device (build model) | Year | SoC | RAM | OS | Notes |
|---|---|---|---|---|---|
| Fire TV Stick 4K Select (AFTCA002) | 2025 | MT8698 MCM, 4x A55 1.7 GHz, G310v2 | 1 GB | Vega OS 2.0 | HDR10/HDR10+/HLG listed; DV not listed; passthrough DD/DD+/Atmos/DTS/DTS-HD (Basic Profile)/MPEG-H |
| Fire TV Stick 4K 3rd Gen (AFTCR001) | 2026 | MT8698E, 4x A55 1.7 GHz, ARM G310 V2 | 1 GB | Vega OS 2.0 | HDR10/HDR10+/HLG; DV not listed |
| Fire TV Stick HD (AFTCL001) | 2026 | MT8698D | 1 GB | Vega OS 2.0 | Same name as the 2024 Fire OS HD |

- Amazon's porting blog (2026-10): Vega is React Native (RN 0.83 in Vega 2.0); Fire OS APKs do not run; native Android code needs an `@amazon-devices/*` port or a replacement. Amazon offers "ADBT" tooling to help port Java/Kotlin apps.
- AFTVnews (2026-10-05): Vega devices do not support sideloading or Downloader. Saba (AFTVnews): existing Fire OS devices "will not be updated to Vega OS." To tell them apart, check Settings > My Fire TV > About: Vega shows "OS 1.x/2.x", Fire OS shows "Fire OS 5/6/7/8/14".
- Implication for Ethan: decide whether to support Vega via a separate React Native app. Jellyfin is doing this (0.20 notes). Until then, the store listing and website must say which devices work.

### 1.3 Dolby Vision on Fire TV: detail

- **Profiles 5, 8.x, 10**: Amazon-listed on 2023+ 4K sticks and the Cube 3rd gen. Profile 8.4 (HLG base) is covered by "Profile 8" but no Fire TV-specific test was found (**unverified**).
- **Profile 7 (UHD Blu-ray dual-layer, FEL/MEL)**: not listed by Amazon.
  - Community: MEL "reportedly plays" (sometimes shown as DV); **FEL gives a black screen or plays as base-layer HDR10 only**. One quote: "No Android device supports FEL, we can only play the MEL layer" (Plex forum threads 2022-2024; MakeMKV forum).
  - Media3 before 1.12: `MediaCodecUtil.getAlternativeCodecMimeType` returned null for Profile 7 (`DolbyVisionProfileDvheDtb`), so there was no HEVC fallback and a DV decoder for another profile could be picked (androidx/media #3486, opened 2026-10-25 and fixed 2026-10-30; reported on a TCL Google TV, not Fire TV).
  - Media3 1.12.0: "Allow falling back to an H.265/HEVC decoder for backward-compatible Dolby Vision Profile 7 streams" and "avoid selecting primary decoders that don't functionally support the format's profile."
  - Wholphin (Jellyfin client) ships an option "Convert Dolby Vision Profile 7 to 8.1: Rewrites dual-layer Profile 7 into single-layer Profile 8.1 before the decoder and direct plays it, for devices whose decoder lists Profile 8 but not Profile 7" (Wholphin strings.xml, main branch). This is the same trick Kodi users rely on. FEL detail is lost.
  - Jellyfin Android TV: if the decoder does not report DV enhancement-layer support, it marks `DOVI_WITH_EL` as unsupported, so the server transcodes or remuxes, unless the device is on an allowlist (`modelsWithUnreportedDoviProfile7Support` = NVIDIA Shield only). Issue #5316 (2026-01) is still open: P7 hybrids get transcoded and TrueHD gets converted in the HLS remux.
- **DV 8.1 + HDR10+ hybrids**: freeze, black screen, purple/magenta screen or audio-only on Fire TV 4K Max 1st/2nd gen, 4K 2nd gen and Google TV Streamer (MT8696) (androidx/media #1895, open since 2024-11-17, "bug: device specific").
  - Jellyfin hard-codes a defect list: `AFTKRT`, `AFTKA`, `AFTKM`, `AFTMM` → the server must transcode/strip `DOVI_WITH_HDR10_PLUS` (KnownDefects.kt).
  - PR #3085 (opened 2026-02-22) strips HDR10+ SEI NAL units when a native DV decoder is used. A maintainer (2026-03-26) said it "probably works" but asked for device scoping. Still open, and one tester still saw black screens.
  - Wholphin option: "Prefer Dolby Vision over HDR10+ – Removes HDR10+ metadata from Dolby Vision videos."
  - Inference: the 4K Plus 2025 (AFTMA08C15, MT8696D) probably shares the bug, but it is not on Jellyfin's list (**unverified**).
- **DV on a non-DV display**: Media3 prefers non-DV tracks / alternative decoders when the display does not support DV (Media3 1.0.0-beta03, ExoPlayer #8944, #9794). Profile 5 has no HDR10-compatible base layer. If the display cannot do DV, it must be tone-mapped or transcoded server-side (general DV knowledge; not Fire TV-specific).
- **Fire TV "Dynamic Range Settings"** (Adaptive vs Always HDR) affects what the TV is put into. Old AFTVnews reports cover a bug where HDR10 was output at 8-bit with Adaptive + DV TV on Cube v2 (dated, **unverified on current firmware**).

### 1.4 Audio passthrough: detail

- Amazon Dolby guidelines (developer.amazon.com/docs/fire-tv/dolby-integration-guidelines):
  - Detect capability with `ACTION_HDMI_AUDIO_PLUG` + `EXTRA_ENCODINGS` (recommended on Fire OS 7). `ENCODING_E_AC3_JOC` (API 28, Fire OS 7+) signals Atmos.
  - Fire-OS-specific `Settings.Global "audio_platform_capabilities"` JSON (`audiocaps.atmos.enabled`) applies to Fire OS 6.
  - `AudioDeviceInfo.getEncodings()` (API 23+).
  - "the creation of AudioTrack fails if the encoding format is not supported by the connected endpoint." "AudioTrack supports only clear (not encrypted) input bitstream." "Android MediaPlayer can only output stereo PCM… cannot support passthrough."
  - Dolby decoders down-mix to stereo, so for a non-Dolby endpoint, prefer a non-Dolby track (AAC).
  - User setting: Settings > Display & Sounds > Audio > Dolby Digital Output.
- Media3 `AudioCapabilities` (main, read 2026-12-08):
  - On API 29+ TV it uses `AudioTrack.isDirectPlaybackSupported` (this applies to Fire OS 8 devices).
  - On API <29 (Fire OS 7: Lite, HD 2024, Cube 2nd/3rd gen, 4K Max 1st gen) it uses the HDMI plug intent's `EXTRA_ENCODINGS`. For `Build.MANUFACTURER == "Amazon"` it also honours `Settings.Global external_surround_sound_enabled` (adds PCM/AC3/E-AC3 only).
  - **Inference / gotcha:** Jellyfin's `isPassthroughAudioAvailable()` calls `AudioCapabilities.getCapabilities(context, attrs, null, …)` with no intent. On Fire OS 7 this probably reports only PCM (± AC3/E-AC3 via the Amazon global), so TrueHD/DTS passthrough would never be advertised to the server from Cube 3rd gen. Use the sticky `ACTION_HDMI_AUDIO_PLUG` intent (or `AudioCapabilitiesReceiver`) when building the device profile. (My code reading; not tested.)
- Field reports:
  - **4K Max 2nd gen at launch reported DTS passthrough support but produced silence.** Plex shipped a detection fix in 10.1.0.4284 (2023-10-11, Plex staff: "we were told by Amazon the newest 4K Max would support DTS passthrough").
  - TrueHD "not supported" can simply mean the TV's HDMI/eARC audio setting is PCM. The EDID drives capability (Plex forum, 2023-12-04).
  - Cube 3rd gen: TrueHD passthrough works in Plex. DTS-HD MA arrives as DTS core or is transcoded to PCM in Plex/Emby. Kodi passes TrueHD, DTS-HD MA and DTS:X; one report says Kodi "fails to passthrough E-AC3" (Plex/Emby/Kodi forums 2022-2024).
  - Amazon's "DTS-HD passthrough (basic profile)" is not defined anywhere I found. Users read it as core-only (**unverified**).
  - Jellyfin forum: a patched media3 on Cube 3rd gen got "EAC3 Atmos passthrough – working" but DTS:X not.
  - VLC: Cube TrueHD streams output as PCM, no passthrough (VLC issue #27670 via search snippet; page blocked by Anubis, so not read directly).
  - Fire TV setting "Best Available" reportedly failing for TrueHD while "Dolby Digital"/"Dolby Digital Plus" works (one forum report; **unverified**).
- Media3 changes relevant to Fire TV audio:
  - 1.12.0: "Work around an issue on Amazon Fire TV sticks where AC-3 audio could freeze during period transitions" (#3448). This affects Fire OS 5-7 with `OMX.dolby.ac3.decoder`, seen with Bluetooth audio and multi-period streams. Fire OS 8 uses `C2.dolby.ac3.decoder` and was unaffected.
  - 1.12.0: DTS-HD passthrough AudioTrack retry fix for devices with limited audio memory (#3487, seen on <2 GiB Google TVs). Inference: relevant to 1-2 GB Fire sticks.
  - 1.9.0: Matroska DTS-HD detection. 1.11.0: MPEG-TS DTS-HD core+extension combined.
  - 1.1.0: DTS Express/DTS:X direct playback. 1.4.0: DTS:X Profile 2 passthrough attribute fix.
  - 1.2.0: E-AC3-JOC capability check crash fix.
- Amazon test criterion 2.17: "If Dolby Atmos is not supported at the connecting endpoint, your app must fall back to non-Dolby format."

### 1.5 Frame-rate / display mode matching

- Amazon "APIs for HDMI Mode Switch":
  - Use `Display.getSupportedModes()` / `getMode()` and `WindowManager.LayoutParams.preferredDisplayModeId`, or the Amazon `UHDHelper.setPreferredDisplayModeId(window, modeId, allowOverlayDisplay)`.
  - Wait for `DisplayListener.onDisplayChanged` / `onModeChanged` before starting playback. Requests "might not be successful", so verify. Content "may not be visible for a few seconds after the callback."
  - "Amazon recommends switching to the actual or closest frame rate of the content." Start in 1080p and switch to 4K only for 4K playback. The display reverts when the activity ends.
  - The optional interstitial shows for 2 s. No mention of `Surface.setFrameRate`.
- Consumer setting: Settings > Display & Sound > Display > "Match Original Frame Rate". It requires Video Resolution = Auto and only works in apps that implement switching (AFTVnews 2018-08-03). Most TVs blank for a few seconds per switch, and some TVs round 23.976 to 24.
- Android docs: `Surface.setFrameRate()` does not switch modes by default unless device policy allows. Media3's default `VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS` will not force an HDMI mode change. **Inference:** on Fire OS 8, rely on `preferredDisplayModeId`, not Media3's setFrameRate path. Whether Fire OS 8 honours non-seamless `setFrameRate` is **unverified**.
- Jellyfin Android TV implementation (PlaybackController.java):
  - Candidate rates are fps, 2×fps and 2.5×fps.
  - Skips modes below 1280×720 and never downgrades resolution. An optional "scale on device" mode keeps native resolution.
  - Sets `preferredDisplayModeId` before playback.
- Field problems:
  - Plex on Fire TV Stick 4K (2022-11): with frame-rate matching on, an AudioTrack init/write failure caused fallback to transcode; HDR/DV failed with switching on.
  - Plex on 4K Max 2nd gen (2023-12): audio sync drift fixed by disabling frame-rate matching.
  - Cube 3rd gen beta testers: turning off frame-rate matching restored TrueHD/DTS.
  - Pattern (inference): an HDMI re-handshake invalidates audio capabilities/AudioTrack. Switch first, wait for the callback, then build the AudioTrack/prepare.

---

## 2. Player engines on Fire TV: Media3 vs libmpv vs VLC

### 2.1 Media3 / ExoPlayer
- Subtitles:
  - Media3 has parsers for SubRip, WebVTT, TTML, SSA/ASS (`SsaParser`), **PGS** (`PgsParser`), **DVB** (`DvbParser`) and **VobSub** (`VobsubParser`, "Add support for VobSub subtitles" in **1.6.0, 2025-03-26**; VobSub in MP4 in 1.8.0, 2025-07-30). PGS run-length fix in 1.4.0.
  - SSA styling in Media3 is partial (e.g. OutlineColour, layer, UTF-16). There is no full libass rendering, no karaoke/complex typesetting, and no embedded-font rendering (general knowledge; Media3 notes only show incremental SSA features).
  - Full ASS: both Jellyfin Android TV and Wholphin use `io.github.peerless2012:ass-media` 0.5.1 (libass for Media3). Jellyfin 0.20 (2026-11-10): "ASS and SSA subtitles can now play directly through libass… experimental and disabled by default."
- Dolby Vision:
  - Native DV decoders are used via MediaCodec (`video/dolby-vision`). Decoder fallback DV→HEVC/AVC/AV1 exists: 1.0.0-alpha02, 1.4.0 (AV1), 1.9.1 fix, Profile 10 support 1.10.0, Profile 7 HEVC fallback 1.12.0.
  - 1.12.0 also fixes "an SDR track was incorrectly preferred over a supported Dolby Vision track on some devices" (#3135) and rejects unsupported DV profiles instead of playing them as HEVC with wrong colours (#3427).
  - CEA-608 in DV fixed in 1.5.0 / 1.9.0.
- Passthrough: via `DefaultAudioSink` + `AudioCapabilities` (see §1.4). This is the most "Android-native" path and depends on what Fire OS reports.
- Tunneling:
  - Amazon "How to Enable Tunnel Mode Playback" applies to Fire OS 6+. Streaming players support tunneled VP9 and HEVC decoders; "Fire TV Cube 2nd Gen (2019): Only secure decoders support tunneled mode."
  - Amazon recommends tunnel mode for 4K@60 to avoid frame drops, and says "On Fire OS 14 and later, update from ExoPlayer to Media3."
  - Media3 fixes: tunneling first-frame workaround 1.3.1; audio session id race with tunneling 1.10.1.
  - General trade-off: tunneling is less flexible (ExoPlayer blog). Wholphin exposes it as a user toggle ("Video tunneling").
- Audio offload: designed for audio-only/battery cases. Media3 notes that TV devices generally should not offload surround. Wholphin: "Disabling offloading audio decoding may fix playback freezes on some devices." Recommend leaving offload disabled for video.
- Amazon's own ExoPlayer port (github.com/amzn/exoplayer-amazon-port) is still based on ExoPlayer 2.18.7 (default branch `amazon/r2.18.7`). It is not Media3; there is no Media3 equivalent. Amazon's "Media Players" page (last updated 2023-10-10) still recommends it. Its patch list includes Dolby on Gen1, Bluetooth Dolby switching, "Skipping video profile level checks" and async buffer queueing on FTVE.
- Surface: use `SurfaceView` (Compose: `PlayerSurface(surfaceType = SURFACE_TYPE_SURFACE_VIEW)`). Media3 docs: SurfaceView gives "higher quality HDR video output", secure output, and "render video content at the full resolution of the display on Android TV devices that upscale the UI layer" (Fire TV UI is 1080p on 4K devices). Avoid wrapping `PlayerView` in `AndroidView` (sizing bug on API 34).

### 2.2 libmpv (mpv-android, Wholphin's MPV backend)
- Wholphin (main, 2026-12): ships both engines. Toast text: "**MPV is now the default player except for HDR.**" Option: "Use ExoPlayer for HDR playback". Other MPV settings: hardware decoding, gpu-next, editable mpv.conf. README: MPV recommended for "direct playing anything with great SSA/ASS subtitle support."
- Strengths: libass-quality ASS/SSA; PGS/VobSub/DVB bitmap subs; virtually any container/codec with FFmpeg software fallback. Wider audio passthrough via `--audio-spdif` (mpv option; on Android it goes through AudioTrack). Fire TV specifics are **unverified**: no mpv-android Fire TV passthrough reports found.
- Weaknesses on Fire TV (partly inference):
  - HDR/DV output through mpv on Android is the reason Wholphin routes HDR to ExoPlayer.
  - DV Profile 5 needs reshaping (libplacebo/gpu-next) when not using a native DV decoder, which is GPU-heavy on GE9215/G52-class GPUs.
  - libmpv adds roughly tens of MB of native libraries per ABI and must be built for **armeabi-v7a** on these devices.
  - An mpv-build commit (2026-09-02) applied the same HDR10+ SEI stripping as PR #3085 on its DV decoder path, so mpv can hit the same MT8696 DV+HDR10+ bug when it uses MediaCodec DV.

### 2.3 VLC (libVLC)
- Older reports: DV "just falls back to HDR10" in VLC (VideoLAN forum 2022). "libvlc does not support dolby vision" (Jellyfin forum). TrueHD output as PCM on the Cube (VLC issue 27670).
- Jellyfin removed libVLC from its Android TV client ("end of libvlc" forum thread). Jellyfin 0.20 now hands off to external players (VLC, MPV, MX, Vimu) with position reporting.
- Treat VLC as a fallback/external option, not an embedded engine (dated/anecdotal sources; **unverified for 2026**).

### 2.4 Recommendation
Use Media3 ≥ **1.12.0** as the primary engine (Fire TV AC-3 freeze workaround, DV P7 HEVC fallback, DTS-HD retry fix) with:
- libass via `ass-media` for ASS;
- built-in PGS/VobSub;
- an FFmpeg audio extension for decode-to-PCM of TrueHD/DTS when passthrough is off.

Optionally offer libmpv as a non-HDR "compatibility" engine, as Wholphin does.

---

## 3. Jellyfin-style direct play vs transcode on Fire TV

Reference implementation: jellyfin-androidtv `deviceProfile.kt`, `KnownDefects.kt`, `MediaCodecCapabilitiesTest.kt`, `audioPassthrough.kt` (master, read 2026-12-08). Jellyfin 0.20 (2026-11-10): "Playback capability detection is more accurate… Users can override HDR, audio passthrough, and H.264/H.265 level limits."

What to report:
1. **Containers**: MKV, MP4/M4V/MOV, TS, WebM, AVI etc. (Jellyfin direct-play list: ASF, HLS, M4V, MKV, MOV, MP4, OGM, OGV, TS, VOB, WEBM, WMV, XVID).
2. **Video codecs and limits from MediaCodecList, per device**: profile (main/main10/high10), level, and max resolution per codec. Report AV1 only where a HW decoder exists (not on Lite/HD/Cube 2nd gen) unless you ship a software AV1 decoder.
3. **HDR via VideoRangeType**: report what the decoder *and* display support. Exclude `DOVI_INVALID`, and exclude `DOVI_WITH_EL` unless EL is supported or you convert P7→8.1 client-side. On AFTKRT/AFTKA/AFTKM/AFTMM, exclude `DOVI_WITH_HDR10_PLUS`/`DOVI_WITH_ELHDR10_PLUS` unless you strip HDR10+.
4. **Audio**: list AC3/EAC3/TrueHD/DTS only if passthrough is available (see §1.4) **or** you can decode (FFmpeg extension). Set the channel limit (Jellyfin: ≤8, or 2 when down-mixing).
5. **Subtitles**: declare text formats (SRT/VTT/TTML) as Embed+External. Declare PGS/ASS as Embed only when the player can render them (Media3 PGS; libass for ASS). Otherwise mark Encode, which means burn-in and a video transcode.
6. **Bitrate**: `maxStaticBitrate`/`maxStreamingBitrate`. On LAN, set this high (e.g. 120+ Mbps) unless the user chooses otherwise.

Common mistakes that cause needless transcodes (with evidence):
- **Under-reported codec level.**
  - Fire TV 4K 2nd gen transcoded files the 1st gen direct-played, reason `VideoLevelNotSupported` (Jellyfin forum, 2023-11-08). Jellyfin issue #3380 (HEVC L5.2 always transcoding; closed 2026-04-18) was fixed with a user level-override (commit 79932b7 / PR #5520).
  - Amazon's own ExoPlayer port includes "Skipping video profile level checks", a hint that Fire TV codec level reporting is conservative (inference).
- **Not declaring PGS/ASS as directly playable** → the server burns in and transcodes video (Jellyfin profile marks PGS/ASS `encode = true` when direct play is off).
- **Missing passthrough detection on Fire OS 7** (no HDMI plug intent passed) → TrueHD/DTS reported unsupported, so audio is transcoded and DV P7 hybrids are remuxed over HLS where TrueHD is deprioritised (Jellyfin #5316, #5595).
- **DV hybrids**: reporting DV+HDR10+ as fine on MT8696 → black screen. Reporting "no DV" → transcode. Need per-model handling (KnownDefects).
- **Bitrate limits**: low default "max bitrate" or the remote/internet cap applied on LAN → `ContainerBitrateExceeded` transcodes (forum).
- **Fire TV "frame-rate matching" side-effects** made Plex fall back to transcode after AudioTrack init failure (2022).
- **HLS fMP4 + subtitles**: transcoded playback with subtitles failed on Fire TV unless "Prefer fMP4-HLS" was disabled (Jellyfin forum). Low-bitrate DV transcodes failed in Jellyfin ATV but worked in Wholphin (#5392, closed "not planned" 2026-06-30).
- **TV HDMI audio set to PCM** → the device honestly reports PCM only. Surface this in diagnostics (Plex 2023-12).

---

## 4. Fire TV platform integration

### 4.1 Home screen rows
- **Continue Watching / Next Up For You** (Fire TV Content Personalization, "Fire TV Integration SDK", `com.amazon.tv.developer.content.sdk.jar`):
  - Requires customer opt-in, and is not available to child-directed apps.
  - The SDK content IDs "must exactly match the IDs in your catalog". The troubleshooting doc mentions "feature enablement and allowlisting".
  - **A personal media-server client has no Amazon-ingested catalog, so this is effectively unavailable to Ethan.**
- **"Recommended by your apps" (ReYA)** Android-notification recommendations: Amazon's (Japanese) FAQ snippet says that from **May 2025** "Recommended by downloaded apps" is no longer supported on Fire TV, and points to Content Personalization. The English FAQ URL returned 404 on 2026-12-08, so the statement comes from the search-indexed snippet.
- **Android TV Watch Next / preview channels (TvProvider)**: no Amazon documentation found saying Fire OS shows them on its home screen. Treat as **unsupported/unverified**; test on device before investing.
- Recents: the Fire TV home shows recently used *apps*; content-level rows from third parties come from partners sharing data (AFTVnews).
- Practical: put Continue Watching / Next Up inside Ethan's own home screen, driven by server resume data.

### 4.2 Alexa / voice
- **Video Skills Kit for Fire TV**: "Catalog integration is also a requirement to implement the VSK for Fire TV." So "Alexa, search X in Ethan" is **not achievable** without a catalog (developer.amazon.com voice-enable page).
- **MediaSession voice transport controls** (works without VSK):
  - Add `<uses-permission android:name="com.amazon.permission.media.session.voicecommandcontrol"/>` and optionally `<meta-data android:name="com.amazon.voice.supports_background_media_session" android:value="true"/>`.
  - Mapping: Play/Resume→`onPlay`, Pause/Stop→`onPause`, Next/Previous→`onSkipToNext/Previous`. FF/rewind/restart→`onSeekTo(ms)` (relative, default 10 s; absolute times unsupported).
  - Must advertise `ACTION_PLAY_PAUSE`, `ACTION_SEEK_TO`, `ACTION_SKIP_TO_NEXT`, `ACTION_SKIP_TO_PREVIOUS`. A missing action makes Alexa say it is not supported.
  - With background media session, handle commands that arrive before audio focus returns.
  - Media3 `MediaSession` provides these callbacks. Amazon's page says Fire OS 5/6/7 are covered by one implementation (Fire OS 8 not mentioned, presumed same; **unverified**).
- In-app voice scrolling/selection is manually activated by Amazon per app.
- Microphone button (test criterion 4.2): preserve state in `onPause`.

### 4.3 Deep links
- Amazon catalog deep links (launcher integration) are part of catalog integration and therefore not applicable.
- Standard Android intent deep links (e.g. `ethan://item/{id}`) still work for your own uses (e.g. resuming from a notification or a companion app). No Fire TV-specific requirement found.

### 4.4 Distribution: Appstore vs sideloading
- The Amazon Appstore on non-Amazon Android devices shut down on 2025-08-20. It **continues on Fire TV and Fire tablets** (Amazon dev blog 2025-02).
- Appstore test criteria relevant to a player:
  - D-pad focus (4.3), Back must go back (4.5), Home → `onPause` preserves state (4.4).
  - Media buttons (4.6); HDMI disconnect must pause (2.19); audio focus (2.18); stop audio on exit (3.13).
  - `FLAG_KEEP_SCREEN_ON` during video (3.14); HDR logo/tag and BT2020 (2.16); Atmos fallback (2.17).
  - ≥25 fps UI (2.5). Storage writes <50 MB/h foreground and "verify that any video or audio played through the app isn't buffered in the eMMC" (2.6).
  - Exit ≤2 s (2.22); loading >15 s must show progress (2.3); install ≤4 GB; no CAMERA permission on Fire TV; no forced RECORD_AUDIO etc.; 512×512 icon.
- No Amazon targetSdk mandate was found (**unverified**). targetSdk 34 is fine for Fire OS 7/8.
- Sideloading on Fire OS 7/8:
  - Developer options are hidden by default: tap the device name in Settings > My Fire TV > About 7 times. Then grant "Install unknown apps" per installer app.
  - Since late 2025, Amazon blocks *piracy* apps from an ACE blacklist: open-blocking from 2025-12, install-blocking from 2026-01, starting in DE/FR. Amazon says sideloading non-piracy apps remains allowed.
  - Vega: no sideloading (registered developer devices only).
  - An AFTVnews-reported Fire OS 7.7.1.6 bug hid apps from the "Install unknown apps" list.

### 4.5 VoiceView (screen reader)
- VoiceView is distinct from TalkBack. It reads the focused item's content description.
- Amazon extras on `AccessibilityNodeInfo`: `com.amazon.accessibility.describedBy` (space-delimited view IDs), `com.amazon.accessibility.orientationText` (container layout text, read on first entry and on Menu), `com.amazon.accessibility.usageHint.remote` (on list/grid containers, not on individual items).
- During playback, one Play/Pause press silences VoiceView and a second pauses media.
- Review Mode: hold Menu.
- Compose: every focusable item needs semantics `contentDescription`/text. The Amazon extras need a custom `AccessibilityDelegate` or semantics bridge. Compose has no first-class API for these extras (**inference**).

### 4.6 Memory / low-RAM (Stick Lite, HD 2024: 1 GB)
- Android TV memory guide (developer.android.com/training/tv/playback/memory):
  - 1 GB / 1080p devices are "low-RAM" (`isLowRamDevice()` true on reference configs). Targets: Anon+Swap <160 MB, Graphics 30-40 MB, File 60-80 MB, **total ≤280 MB**, and strongly <200 MB for Anon+Graphics.
  - Media buffers for 1 minute: 40-60 MB (1 GB/1080p) and 100-120 MB (2 GB/2160p). Seek pre-buffer ≤15-25 MB.
  - Don't load images above UI resolution (720p UI on 1 GB devices). Use hardware bitmaps.
  - Stop playback and release on `onStop`. Background jobs <30 MB.
- Amazon "Blueprint pt.4" (2026-07-24): Fire TV devices range "1 GB to 4 GB". Foreground memory limits "400 MB for 4K video streaming apps and 300 MB for 1080p or lower". ANR target <0.47% of daily sessions; crash rate threshold 2% of weekly active devices. Amazon blog 2023-05: Fire OS kills apps with the highest background memory first; implement `onTrimMemory`.
- Whether Fire OS sets `isLowRamDevice()` on AFTSS is **unverified**. Check at runtime and size `DefaultLoadControl` buffers and image caches accordingly.
- Note: the Vega 1 GB sticks are also why Amazon is moving low-end devices off Android (inference).

---

## 5. Trickplay, skip intro/credits, resume

### 5.1 Trickplay
- Jellyfin ≥10.9:
  - `GET /Videos/{itemId}/Trickplay/{width}/tiles.m3u8` and `GET /Videos/{itemId}/Trickplay/{width}/{index}.jpg`.
  - Item `Trickplay` info gives width/height/tile grid/interval/count.
  - Server defaults (TrickplayOptions.cs): `Interval = 10000` ms, `WidthResolutions = {320}`, `TileWidth = 10`, `TileHeight = 10`, i.e. 100 thumbnails per JPEG sheet. Generation can fail on some files (forum reports: MPEG-TS on Roku; "0 images" on 4K).
- Client best practice:
  - Fetch one sheet (≈320 px wide × 100 tiles) lazily around the seek position and cache 1-3 sheets.
  - Decode with `inSampleSize`/hardware bitmaps on 1 GB devices, and crop tiles on draw.
  - Keep the seek-bar UI responsive while the player is paused. Fall back to chapter images or no preview.
- Jellyfin 0.20: trickplay no longer experimental. Wholphin: "Seek bar with trickplay preview images."

### 5.2 Skip intro/credits
- Jellyfin ≥10.10 Media Segments:
  - `GET /MediaSegments/{itemId}?includeSegmentTypes=…`
  - Types (enum): Unknown 0, Commercial 1, Preview 2, Recap 3, Outro 4, Intro 5.
  - Segments are produced by plugins (official Chapter Segments Provider; community Intro Skipper, which does audio analysis). Docs: clients decide the action (skip button, auto-skip, ignore) per type.
- Wholphin implements per-type actions ("Skip Intro/Outro/Recap/Preview/Ads", "Skip intro behavior").
- Plex: markers with `type` intro/credits/commercial and `startTimeOffset`/`endTimeOffset` in ms in item metadata (forum examples). The `includeMarkers=1` request parameter is **unverified** from official docs.
- Best practice: show a focusable "Skip intro" button that takes D-pad focus without stealing Back. Offer a per-type auto-skip setting. On a seek *into* a segment, don't auto-skip again. For Outro, offer "Next episode" with countdown and a "still watching?" limit (Wholphin: "auto-play next episode with pass-out protection").

### 5.3 Resume
- Jellyfin server defaults (ServerConfiguration.cs): `MinResumePct = 5`, `MaxResumePct = 90`, `MinResumeDurationSeconds = 300`. Below 5% means no resume point; above 90% is marked played; items shorter than 5 min don't resume.
- Report `POST /Sessions/Playing` at start, `/Sessions/Playing/Progress` periodically and on pause/seek, and `/Sessions/Playing/Stopped` with `PositionTicks` on stop/exit. Report from `onPause`/`onStop` too, because Fire TV Home must preserve state (criterion 4.4) and LMK can kill backgrounded apps.
- Optional "skip back N seconds on resume" (Wholphin has it).
- Persist the last position locally as well, in case the network fails at exit.
- Restore the same audio/subtitle track selections. Jellyfin 0.20 carries subtitle language to the next episode.

---

## 6. Checklist: 20 things a Fire TV media client must get right

| # | Must get right | Evidence | Failure mode if wrong |
|---|---|---|---|
| 1 | Ship **armeabi-v7a** native libs (FFmpeg ext, libass, libmpv, dav1d) | Amazon spec pages list ABI "32-bit" for all Fire OS sticks/Cubes in scope | Install failure (`INSTALL_FAILED_NO_MATCHING_ABIS`) or crash on first native call |
| 2 | Detect and message **Vega OS** devices (4K Select 2025, 4K 3rd Gen 2026, HD 2026) | Amazon spec pages; Amazon porting blog ("Fire OS APK does not run"); AFTVnews 2026-10-05 | Users buy a "Fire TV Stick HD" and can't install Ethan; 1-star reviews/support load |
| 3 | Use **Media3 ≥1.12.0** | 1.12.0 notes: Fire TV AC-3 freeze workaround (#3448), DV P7 HEVC fallback (#3486), DTS-HD AudioTrack retry (#3487) | AC-3 freeze at period transitions on Fire OS ≤7; grey/black P7; DTS-HD init failures |
| 4 | Handle **DV Profile 7**: convert to 8.1 or fall back to HDR10 base layer; never claim EL support | Amazon DV list omits P7; Jellyfin KnownDefects/#5316; Wholphin "Convert DV P7 to 8.1" | Black screen (FEL), wrong colours, or needless server transcode of UHD remuxes |
| 5 | Handle **DV 8.1 + HDR10+** on AFTKRT/AFTKA/AFTKM/AFTMM (+ probably AFTMA08C15): strip HDR10+ SEI or request HDR10+-free stream | androidx/media #1895 (open), PR #3085; Jellyfin KnownDefects | Freeze for minutes, black/purple screen, audio-only |
| 6 | **Frame-rate switch via `preferredDisplayModeId` before prepare**, wait for callback, verify mode | Amazon HDMI Mode Switch doc; Jellyfin PlaybackController; Plex AFR threads | Judder (no switch) or AudioTrack failure → transcode, A/V drift, lost passthrough |
| 7 | Pick modes sensibly (exact, 2×, 2.5×; no resolution downgrade; 1080p UI until 4K content) | Amazon "closest frame rate" guidance; Jellyfin selection logic | 4K played at 1080p, or 24p shown at 60 Hz, or repeated multi-second blanking |
| 8 | Build the audio capability profile from the **sticky HDMI plug intent** on Fire OS 7, and from `isDirectPlaybackSupported` on Fire OS 8 | Amazon Dolby guide (EXTRA_ENCODINGS for Fire OS 7); Media3 AudioCapabilities code; Jellyfin passes `null` intent (inference) | TrueHD/DTS never passthrough on Cube 3rd gen → audio transcoded, Atmos lost |
| 9 | Don't blindly trust reported DTS/DTS-HD support; offer per-codec passthrough overrides and a decode-to-PCM fallback | Plex 4K Max 2nd gen DTS silence (2023-10); Cube DTS-HD → core only; Jellyfin 0.20 overrides | Silent playback, or DTS-HD MA quietly reduced to core |
| 10 | Fall back to non-Dolby / PCM when the sink lacks Dolby (Bluetooth, TV PCM) and re-evaluate on `onAudioCapabilitiesChanged` | Amazon test 2.17; Dolby guide; Media3 1.1.0 capability listener | Appstore rejection; no audio on BT headphones; TV in PCM mode → failure |
| 11 | Report codec **levels/profiles** accurately, with a user override for under-reporting decoders | Jellyfin forum 2023-11 (VideoLevelNotSupported); #3380 fix via override | Needless full video transcodes of 4K HEVC L5.1/5.2 files |
| 12 | Declare PGS/VobSub (Media3) and ASS (libass) as directly playable only when actually rendered | Media3 parsers (VobSub 1.6.0); Jellyfin/Wholphin ass-media 0.5.1; Jellyfin subtitle profile | Burn-in, so video transcode for every anime/BD remux, or blank subs |
| 13 | Use **SurfaceView** (`PlayerSurface` SURFACE_VIEW), not TextureView | Media3 Surface doc: HDR quality, full display resolution on TVs that upscale UI | 4K rendered at 1080p UI resolution, worse HDR, dropped frames |
| 14 | Use tunneling only as an opt-in / 4K60 path; know the Cube 2nd gen secure-decoder-only limit | Amazon Tunnel Mode doc; Media3 tunneling fixes | Frame drops at 4K60 without it; failures with it on Cube 2nd gen clear content |
| 15 | Keep audio offload **off** for video | Media3 notes (TV shouldn't offload surround); Wholphin "disable offload may fix freezes" | Playback freezes / stuck position |
| 16 | Size buffers and image caches for **1 GB** devices; check `isLowRamDevice()` and `onTrimMemory`; stop/release in `onStop` | Android TV memory guide (≤280 MB total; 40-60 MB media buffer); Amazon Blueprint pt.4 (300/400 MB) | LMK kills on Lite/HD; app relaunches from scratch; lost resume point |
| 17 | Respect Fire TV lifecycle: Home → save state; HDMI disconnect → pause; keep screen on; audio focus; exit ≤2 s | Appstore test criteria 4.4, 2.19, 3.14, 2.18, 2.22 | Appstore rejection; screensaver over video; audio continues after exit |
| 18 | MediaSession with the Amazon voice permission and all four PlaybackState actions | Amazon MediaSession voice doc | "Alexa, pause/rewind 30 seconds" says unsupported |
| 19 | Don't promise Fire TV home-row "Continue Watching" or "Alexa, search in Ethan"; build them in-app | Content Personalization needs catalog-matching IDs and allowlisting; VSK needs catalog; ReYA dropped May 2025 | Wasted engineering; review rejection over non-working claims |
| 20 | Server-driven skip segments, trickplay and correct progress reporting (start/progress/stop with ticks; 5%/90%/5 min thresholds) | Jellyfin MediaSegments (10.10), Trickplay defaults (10 s, 10×10, 320 px), ServerConfiguration resume defaults | No skip intro; blank scrubbing; wrong "watched" state or lost resume across devices |

Additional items considered but not in the top 20: VoiceView semantics and `com.amazon.accessibility.*` extras; network (100 Mbps Ethernet dongle limit vs UHD remux peaks; suggest gigabit adapter or Wi-Fi 5 GHz, and adaptive max-bitrate); HDR subtitle styling (Wholphin offers separate HDR subtitle style); Appstore storage-write limits (don't cache video to eMMC).

---

## 7. Open / unverified items worth testing on hardware
- Whether Fire OS 8 honours `Surface.setFrameRate(…, CHANGE_FRAME_RATE_ALWAYS)` for HDMI switching.
- Exact DV profile support on Cube 2nd gen; P8.4 (HLG) on Fire TV.
- What "DTS-HD passthrough (basic profile)" means; whether `ENCODING_DTS_HD` via Media3 yields MA/DTS:X on 4K Max 2nd gen / Cube 3rd gen.
- Whether `isLowRamDevice()` is true on AFTSS.
- Whether Fire OS surfaces TvProvider Watch Next programs anywhere.
- Whether the MT8696 DV+HDR10+ bug also affects AFTMA08C15 (4K Plus).
- Real-world max direct-play bitrate per stick over Wi-Fi 6/6E vs 100 Mbps dongle.

---

## 8. Sources (accessed 2026-12-08 unless noted)

Amazon (primary)
- Fire TV device specifications (streaming media players & Cubes; embedded data incl. build models, OS/API, ABI): https://developer.amazon.com/docs/device-specs/device-specifications-fire-tv-streaming-media-player.html
- Fire OS 8 developer page: https://developer.amazon.com/docs/fire-tv/fire-os-8.html
- APIs for HDMI Mode Switch: https://developer.amazon.com/docs/fire-tv/4k-apis-for-hdmi-mode-switch.html
- How to Enable Tunnel Mode Playback: https://developer.amazon.com/docs/fire-tv/4k-tunnel-mode-playback.html
- Media Players (Fire TV) (last updated 2023-10-10): https://developer.amazon.com/docs/fire-tv/media-players.html
- Dolby Integration Guidelines: https://developer.amazon.com/docs/fire-tv/dolby-integration-guidelines.html
- exoplayer-amazon-port (amazon/r2.18.7): https://github.com/amzn/exoplayer-amazon-port
- Voice-enable your app: https://developer.amazon.com/docs/fire-tv/voice-enable-your-app-and-content.html
- MediaSession voice controls: https://developer.amazon.com/docs/fire-tv/mediasession-api-integration.html
- Content Personalization intro: https://developer.amazon.com/docs/fire-tv/introduction-content-personalization
- Fire TV Integration SDK get started (catalog ID matching, allowlisting): https://developer.amazon.com/docs/fire-tv/get-started-with-firetv-integration-sdk.html
- Catalog / Universal Search & Browse: https://developer.amazon.com/docs/catalog/getting-started-universal-search-and-browse
- Recommendations FAQ (JA; May 2025 deprecation snippet via search index; URL now 404): https://developer.amazon.com/docs/fire-tv/recommendations-faq.html
- Appstore test criteria: https://developer.amazon.com/docs/app-testing/test-criteria.html
- VoiceView implementation: https://developer.amazon.com/docs/fire-tv/implement-voiceview-accessibility-features-fire-os.html
- Optimize background memory (2023-05): https://developer.amazon.com/apps-and-games/blogs/2023/05/optimize-background-memory-usage
- Blueprint series pt.4 stability (2026-07-24): https://developer.amazon.com/apps-and-games/blogs/2026/07/blueprint-series-pt4-stability
- Port your TV app to React Native (Vega) (2026-10): https://developer.amazon.com/apps-and-games/blogs/2026/10/port-your-tv-app-to-react-native-with-adbt
- Appstore for Android devices shutdown (2025-02): https://developer.amazon.com/apps-and-games/blogs/2025/02/upcoming-changes-to-amazon-appstore-for-android-devices-and-coins-program

Android / Media3
- Media3 RELEASENOTES.md (main): https://github.com/androidx/media/blob/main/RELEASENOTES.md
- Media3 AudioCapabilities.java (main): https://github.com/androidx/media/blob/main/libraries/exoplayer/src/main/java/androidx/media3/exoplayer/audio/AudioCapabilities.java
- Media3 parsers (VobSub/PGS/DVB/SSA): https://github.com/androidx/media/tree/main/libraries/extractor/src/main/java/androidx/media3/extractor/text
- androidx/media #1895 (DV 8.1 + HDR10+ on Fire TV): https://github.com/androidx/media/issues/1895
- androidx/media PR #3085: https://github.com/androidx/media/pull/3085
- androidx/media #3486 (DV P7): https://github.com/androidx/media/issues/3486
- androidx/media #3448 (Fire TV AC-3 freeze): https://github.com/androidx/media/issues/3448
- androidx/media #3487 (DTS-HD retry): https://github.com/androidx/media/issues/3487
- ExoPlayer supported formats: https://developer.android.com/media/media3/exoplayer/supported-formats
- Media3 Surface guidance: https://developer.android.com/media/media3/ui/surface
- Android TV memory guide: https://developer.android.com/training/tv/playback/memory
- Android frame rate guide: https://developer.android.com/media/optimize/performance/frame-rate

Jellyfin / clients
- jellyfin-androidtv deviceProfile.kt / KnownDefects.kt / audioPassthrough.kt / PlaybackController.java (master): https://github.com/jellyfin/jellyfin-androidtv/tree/master/app/src/main/java/org/jellyfin/androidtv
- Jellyfin for Android TV 0.20 (2026-11-10): https://jellyfin.org/posts/androidtv-v0.20.0
- jellyfin-androidtv #5316 (P7 transcode), #5392, #5595, #3380: https://github.com/jellyfin/jellyfin-androidtv/issues/5316 , /5392 , /5595 , /3380
- Jellyfin media segments docs: https://jellyfin.org/docs/general/server/metadata/media-segments
- Jellyfin server TrickplayOptions.cs, ServerConfiguration.cs, MediaSegmentsController.cs, MediaSegmentType.cs (master): https://github.com/jellyfin/jellyfin
- Wholphin README and strings.xml (main): https://github.com/damontecres/Wholphin
- Jellyfin forum "FireTV 4K mysterious transcoding" (2023-11-08): https://forum.jellyfin.org/t-firetv-4k-mysterious-transcoding

Community / press
- AFTVnews Vega vs Fire OS device list (2026-10-05): https://www.aftvnews.com/these-are-the-fire-tvs-that-dont-support-sideloading-or-downloader-due-to-vega-os-replacing-fire-os/
- AFTVnews Match Original Frame Rate (2018-08-03): https://www.aftvnews.com/?p=30092
- AFTVnews developer options: https://www.aftvnews.com/how-to-find-show-unhide-reveal-developer-options-on-an-amazon-fire-tv-stick-fire-tv-cube-or-fire-tv-smart-tv/
- 9to5Google piracy-app install blocking (2026-01-31): https://9to5google.com/2026/01/31/amazon-fire-tv-is-now-blocking-the-installation-of-some-sideloaded-apps/
- Plex: 4K Max 2nd gen DTS no audio (2023-10): https://forums.plex.tv/t/new-firestick-4k-max-gen-2-dts-no-audio/855684
- Plex: TrueHD transcodes on 4K Max 2nd gen (2023-12-04): https://forums.plex.tv/t/truehd-still-transcodes-on-firetv-4k-max-2nd-gen/861732
- Plex: Cube 3rd gen DTS-HD passthrough: https://forums.plex.tv/t/dts-hd-passthrough-not-working-on-new-fire-tv-cube-3rd/825191
- Plex: AFR breaks direct play (2022-11): https://forums.plex.tv/t/direct-play-broken-on-fire-tv-stick-with-frame-rate-matching/817531
- Plex: AFR audio sync on 4K Max (2023-12): https://forums.plex.tv/t/audio-sync-issues-with-fire-tv-4k-max-fixed/862205
- Plex: DV 8.1 + HDR10+ black screen thread: https://forums.plex.tv/t/files-with-both-hdr10-dovi-profile-8-1-metadata-show-blank-black-screen/831617
- VLC issue 27670 (Cube TrueHD → PCM; via search snippet, page blocked): https://code.videolan.org/videolan/vlc/-/issues/27670

Not reached: r/fireTV, r/htpc, r/jellyfin (no direct Reddit results surfaced). Kodi forum threads returned HTTP 403, so Kodi passthrough claims come from Plex/Emby forum users quoting Kodi results.
