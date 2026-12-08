# Ethan (Android TV / Fire TV client for Silo): independent code audit

Repo: Ethan at commit 6f50aee (version 0.5.1). API behaviour was checked against the Silo server source (github.com/Silo-Server/silo-server).
Method: I read the code directly and did not rely on the README. I checked about 45 endpoints Ethan calls against Silo's openapi.json, and checked capability, auth, PIN and session-expiry rules against the server's Go code. I looked at 15 of the 40 screenshots in docs/screenshots: 01, 03, 05, 06, 07, 09, 10, 12, 14, 15, 17, 20, 31, 33 and 35. I modified no files.
Anything marked **[unverified]** is inferred from reading the code. It was not reproduced on a device.

## Scorecard

| # | Area | Score /10 | One-line reason |
|---|------|-----------|-----------------|
| 1 | Correctness | 4 | A transient refresh failure signs the user out. Libraries are truncated silently at 3000, 1000 or 200 items. PINs longer than 4 digits can never be entered. |
| 2 | Playback | 4 | Wrong capability evidence tier, no handling of expired sessions, every track change restarts the session, and 23.976 content can be shown at 24 Hz. |
| 3 | Performance (1 GB Fire TV Stick) | 3 | Network body reads, JSON decoding, list building and the recommender all run on the main thread. Cards download 1920 px backdrops. Trickplay sheets are cached without a bound. |
| 4 | Robustness | 4 | 81 `runCatching` calls swallow errors, 410/404 session states are ignored, a session leaks when Back is pressed during loading, and device capabilities go stale. |
| 5 | Accessibility | 2 | Almost no content descriptions or semantics, so TalkBack/VoiceView reads nothing on most cards. Badges are 7–10 sp. There is no reduce-motion option. |
| 6 | Security / privacy | 2 | The release signing key is public and the updater does no verification of its own. Cleartext traffic is allowed and user CAs are trusted everywhere. The access token is put in URLs. |
| 7 | Code quality | 5 | The `silo` module is cleanly separated. In the app, the screens are composables that hold network, session and business logic directly, with no ViewModels. |
| 8 | Test quality | 3 | 40 of the 70 tests are screenshot captures with no assertions. None of the risky code is tested: device capabilities, display matching, the player, PINs, or 401/410 handling. |
| 9 | UX (screenshots) | 6 | It looks polished, but the billboard takes most of the screen, there is clipping and overlap, focused and selected states are hard to tell apart, and the update panel shows a downgrade. |

Overall: a visually strong prototype that is not yet safe to ship. It has two release blockers in security, two critical correctness/auth problems, and a main-thread architecture that will produce ANRs on the target hardware.

---

## Findings ranked by severity

### CRITICAL

**C1. Anyone can produce a valid "update", because the release signing key is public and the updater verifies nothing.**
- Evidence:
  - app/build.gradle.kts:24-39 signs the release build with the committed `app/debug.keystore` (store and key password "android"). The repository is public on GitHub.
  - app/src/main/kotlin/app/ethan/tv/update/Updater.kt downloads the first `.apk` asset of the latest GitHub release (Updater.kt:32, :113) and passes it to PackageInstaller. It checks no hash, pins no signature, and checks no size.
  - Android's same-signature rule is the only gate, and anyone holding the public key passes it.
  - app/src/main/res/xml/network_security.xml trusts user-installed CAs for every host, so a MITM of api.github.com or objects.githubusercontent.com is also feasible on a device with a user CA installed.
  - AndroidManifest declares REQUEST_INSTALL_PACKAGES.
- Failure scenario:
  - An attacker builds a modified APK and signs it with the public key.
  - They get it onto the device through a release in a compromised fork or account, a DNS/MITM on the LAN, or sideloading.
  - It installs as an in-place update and inherits the SharedPreferences that hold the Silo access and refresh tokens (Graph.kt:35-54).
- Fix:
  - Generate a private release key that is not in the repo, and rotate with APK Signature Scheme v3 key rotation so existing installs can migrate.
  - Remove debug.keystore from git history, or at least stop using it for release.
  - Pin the expected signing-certificate SHA-256 inside Updater. Before installing, compare it with `PackageManager.getPackageArchiveInfo(..., GET_SIGNING_CERTIFICATES)`.
  - Publish a SHA-256 for each asset and verify it.
  - Restrict the updater's HTTP client to the system trust store only.

**C2. A transient failure during token refresh wipes the tokens and leaves the user stuck.**
- Evidence:
  - silo/src/main/kotlin/app/ethan/silo/SiloClient.kt:488-492. On any 401, if `refresh()` returns false, the code runs `store.accessToken = null; store.refreshToken = null` and throws.
  - `refresh()` returns false on an IOException (around :511), on any non-2xx response including 503 (around :513), and on decode failure.
  - Silo's documented contract is the opposite: only a refresh that returns 401 means signed out. A 503 `dependency_unavailable` means keep the tokens and retry. I checked this in the server's auth handlers.
  - Nothing in the app reacts globally to an auth failure. `isAuth` is used only in `friendly()` at app/src/main/kotlin/app/ethan/tv/ui/Kit.kt:102. There is no navigation to sign-in.
- Failure scenario:
  - The Silo server restarts, or its database is briefly unavailable, at the moment the access token expires. This is common after the TV has been idle overnight.
  - The refresh gets a 503 or a connection reset, and the tokens are deleted.
  - Every later screen shows "Your sign-in has ended" errors. The user cannot reach sign-in until the process dies and MainActivity picks the Onboarding route.
- Fix:
  - Clear tokens only when the refresh itself returns 401 (or 400 `invalid_grant`).
  - On IOException or 5xx, keep the tokens and surface a retryable "server unavailable" error.
  - Add a single `authState` flow in Graph that MainActivity observes, so it can route to sign-in.
  - Add tests for refresh returning 503, failing with an IOException, and returning 401.

**C3. Main-thread network I/O, JSON decoding and heavy computation will cause jank and ANRs.**
- Evidence:
  - SiloClient.kt:450-461. `call` runs `res.use { it.body.string() }` and the kotlinx decode on the caller's dispatcher. Only Updater uses Dispatchers.IO; a grep finds no other `withContext(Dispatchers.IO)`.
  - Every screen loader (`rememberLoader`, Kit.kt:74-86) and every `LaunchedEffect` runs on Main. OkHttp's `await` resumes on Main, so reading the response body and parsing it both happen on the UI thread.
  - A body read on Main can trip StrictMode/BlockGuard NetworkOnMainThreadException when the body is larger than the socket buffer **[unverified on device; likely for multi-page catalog responses]**.
  - app/src/main/kotlin/app/ethan/tv/Discovery.kt:41-52 loads up to 3000 items per library and then builds `Recommender(...)` (Taste.kt:66-90 vectorises every item) on Main.
  - app/src/main/kotlin/app/ethan/tv/ui/screens/Categories.kt:81 calls `l.value.lists(kind)` directly in composition. On first use this runs `ListEngine.build` (silo/.../discover/Lists.kt:284-306): about 70 keyword definitions, each regex-matched against every item's keywords, title and overview, with `kw()` lowercasing on each call (Lists.kt:51-55), and `taste.rank` called about 150 times.
  - MainScreen.kt:408 runs `libraryRows(graph.discovery(), ...)` in a Main loader.
  - MainScreen.kt:359 calls `graph.cachedHome()`, a disk read plus JSON decode, while composing the first frame. Graph.kt:155-159 `saveHome` writes on Main.
- Failure scenario:
  - On a Fire TV Stick Lite or 3rd gen (quad A53, 1 GB) with a 6000-title library, opening Categories, or the Films/Series tab after discovery finishes, blocks the UI thread for several seconds. That is an ANR at 5 s.
  - **[unverified magnitude]** My estimate is tens of millions of regex evaluations, and the recommender holds about 20 MB or more of boxed maps.
- Fix:
  - Make `SiloClient.call` run its body inside `withContext(Dispatchers.IO)`.
  - Run discovery, `ListEngine.build`, `libraryRows` and the recommender on `Dispatchers.Default` inside a ViewModel or an application-scoped repository, and expose the results as StateFlow.
  - Precompile and pre-lowercase the keyword patterns once.
  - Move the home cache read and write off Main.

**C4. Unbounded, full-resolution trickplay sheet cache leads to OOM.**
- Evidence:
  - app/src/main/kotlin/app/ethan/tv/ui/player/PlayerScreen.kt:568-593 (`TrickThumb`) puts each decoded sheet into `mutableStateMapOf<Int, ImageBitmap>()` with no eviction.
  - Each request goes through Coil with no `size()`, so it is decoded at full size.
  - Silo sheets are 10x8 tiles of 300 px width, about 3000x1350 px, which is about 16 MB as ARGB_8888.
  - At a 10 s interval, a 2-hour film has 720 tiles, which is 9 sheets, or about 145 MB if you scrub end to end. On top of that, Coil also keeps its own memory cache.
  - The `expires_at` of the trickplay URLs is also ignored.
- Failure scenario: a long seek with the thumbnail visible on a 1 GB stick (a heap of 192–256 MB, with ExoPlayer buffers and the backdrop bitmaps already resident) leads to an OutOfMemoryError and the player crashes **[unverified on device]**.
- Fix:
  - Keep at most 2 sheets (the current one and the next) in an LRU.
  - Decode with `allowHardware(true)`, or crop to tiles with BitmapRegionDecoder.
  - Or rely on Coil's memory cache with a size limit and skip the private map entirely.

### HIGH

**H1. The wrong capability evidence tier disables passthrough validation and the profile/level checks.**
- Evidence:
  - app/src/main/kotlin/app/ethan/tv/device/DeviceCapabilities.kt:101-102 sends `videoEvidence = "platform_attested"` and `audioEvidence = "platform_attested"`.
  - In Silo (internal/.../capabilities_v3.go, around lines 140-200, 255-290 and 610-640), `platform_attested` means three things:
    - Profile and level checks are skipped for hardware entries.
    - `max_frame_rate` is treated as an absolute cap.
    - A passthrough claim is only honoured with `exact` evidence plus `layout_aware_passthrough` in client_features plus `audio_passthrough.entries[]`.
  - Ethan sends none of these. Its client_features are only `playback_plan_v3` and `summary` (silo/.../PlaybackSession.kt:304-307).
  - Instead, DeviceCapabilities.kt:105 adds the passthrough codecs (TrueHD, DTS) into `codecsAudio` as if the device could decode them.
  - Android's MediaCodecList gives exact per-codec profile and level data, so `exact` is the correct tier.
- Failure scenarios:
  - (a) HEVC Main10 at level 5.1 is sent direct to a stick that only supports level 5.0 → decoder error.
  - (b) TrueHD Atmos is sent direct and the AVR is off or the HDMI sink changes → silent audio or a codec failure, with no replan.
  - (c) Frame-rate caps are applied wrongly for high-fps content.
- Fix:
  - Send `exact` together with profile and level entries from MediaCodecList.
  - Declare passthrough through `audio_passthrough.entries[]` and `layout_aware_passthrough`, and keep TrueHD and DTS out of `codecs_audio` unless a software decoder exists.
  - Add a DeviceCapabilities unit test against a faked MediaCodecList and AudioCapabilities. TestDevice in SiloClientTest uses `exact`, which hides this bug.

**H2. Playback session expiry, 410 and 404 are ignored, so long pauses silently lose progress and resume fails.**
- Evidence:
  - silo/.../PlaybackSession.kt:350-361 wraps report and stop in `runCatching`, which swallows `410 playback_session_ended`/`paused_timeout` and 404 for an expired session. It also swallows CancellationException.
  - PlayerScreen.kt:253 sends one report when the player pauses. Line 249 reports every 10 s only while playing, so no periodic paused samples are sent.
  - Silo expires a paused session after 30 minutes with no samples, and the expiry revokes the stream tokens.
  - The client does not advertise `paused_timeout_v1`.
- Failure scenario:
  - The user pauses for 35 minutes and presses play.
  - The transcode or remux is gone and its token is revoked, so ExoPlayer fails with an HTTP 403/404 shown as a generic error string (Engine.kt:138-147).
  - All progress reports since the pause were silently dropped.
- Fix:
  - Send a paused heartbeat every 60 s or less.
  - Detect 410/404 on report and recreate the session at `srcPos()`.
  - Map player HTTP errors to a replan rather than a terminal error.
  - Rethrow CancellationException.

**H3. The PIN pad only accepts exactly 4 digits, and lockouts or network errors are shown as "Wrong PIN".**
- Evidence:
  - app/src/main/kotlin/app/ethan/tv/ui/screens/Onboarding.kt:405-410 has `if (busy || pin.length >= 4) return` and verifies at length 4.
  - Silo accepts PINs of up to 72 bytes.
  - `runCatching { verify(pin) }.getOrDefault(false)` (:410) turns a 429 lockout (5 failed attempts) and network errors into "Wrong PIN. Try again." (:418).
- Failure scenario:
  - A profile whose PIN was set to 6 digits in Silo's web UI can never be unlocked from the TV.
  - A user who is locked out keeps "retrying" with no explanation.
- Fix:
  - Allow variable length with an explicit OK key.
  - Distinguish 401/403 (wrong PIN), 429 (locked, with the retry time) and IOException (unreachable).

**H4. Libraries and lists are truncated silently.**
- Evidence:
  - Discovery.kt:41-46 sets `PER_LIBRARY = 3000`, sorted newest first. Everything older is invisible to discovery, to every generated list, to "All Films A to Z" (ui/screens/LibraryRows.kt:116), and to the recommender.
  - MainScreen.kt:433 has the library grid `limit = 1000`, which means 10 sequential POST pages of 100 before anything renders, and nothing beyond item 1000.
  - BrowseScreen.kt:75 and :166 use `limit = 200` for filter results and person credits.
  - No UI indicates "showing first N".
- Failure scenario: in a 10k-film library, sorting the Films grid A–Z ends around the letter "D"; the user concludes the films are missing.
- Fix:
  - Use paged, lazy loading: Paging 3, or cursor paging driven by scroll position.
  - For discovery, request a slim projection or use server-side queries rather than pulling the whole catalogue.

**H5. Every catalogue image requests 1920 px backdrops.**
- Evidence:
  - SiloClient.kt:151 appends `backdrop_width=1920&poster_width=500&logo_width=900` to every catalogue call.
  - Cards are 164 dp wide (about 328 px at xhdpi) but receive URLs for 1920 px images.
  - Coil downsamples to the view size when decoding, but the network transfer and server resize are wasted.
  - Components.kt:162-172 (`moodColor`) requires `allowHardware(false)`, so backdrops are software bitmaps that live on the Java heap.
- Failure scenario: a home screen with about 10 rows of 10 cards pulls about 100 × 250–400 KB over 2.4 GHz Wi-Fi. First paint is slow and the disk cache churns **[unverified size per image]**.
- Fix:
  - Request widths per use: card about 400, billboard 1920.
  - Compute the mood colour from a small separate request (about 64 px) so the large bitmaps can stay hardware.

**H6. Display refresh-rate matching can choose 24.000 Hz for 23.976 content, or 60 Hz for 29.97.**
- Evidence:
  - app/src/main/kotlin/app/ethan/tv/ui/player/DisplayMatch.kt:22 has `abs(m.refreshRate - fps*k) < 0.05f*k`. Then :25 takes `minByOrNull { k }`, which picks the first mode with the smallest multiplier, not the closest rate.
  - |24.000 − 23.976| = 0.024 < 0.05, so both modes "fit" with k = 1, and the result depends on the order of `supportedModes`.
  - |60.00 − 2×29.97| = 0.06 < 0.10, so 60.00 Hz is accepted for 29.97.
  - The switch is requested only once the video format is known (PlayerScreen.kt:234-239), so the HDMI resync happens mid-playback.
- Failure scenario: a film plays at 24.000 Hz and drops or repeats one frame about every 42 s. This is exactly the judder that frame-rate matching is meant to remove.
- Fix:
  - Pick the minimum of |refresh − fps·k| / k, with a much tighter tolerance (about 0.01).
  - Decide the mode from the plan's source frame rate before preparing the player, and wait for `DisplayManager.DisplayListener.onDisplayChanged` before starting.
  - Unit-test `pick` with real Fire TV mode lists.

**H7. Changing an audio track, or an embedded subtitle that is not exposed, restarts the whole server session.**
- Evidence:
  - PlayerScreen.kt:404 handles audio with `req = req.copy(startAt = srcPos(), audioTrackIndex = idx)`. Changing `req` re-runs `LaunchedEffect(req)` (around :187), which calls `finishSession()` and then a fresh `start()`.
  - PlayerScreen.kt:408 does the same when `Engine.showSubtitle` returns false (Engine.kt:189).
  - Silo supports `client_selected_audio_track_v1` for direct play and a seek or replan path. The client does not use either.
- Failure scenario: switching from English to commentary audio on a direct-play MKV tears down the session and rebuffers from scratch, taking several seconds. With a remux or transcode it also restarts ffmpeg on the server.
- Fix:
  - For original_http or progressive delivery, select the track locally through ExoPlayer `TrackSelectionParameters`, and declare the client-selected feature.
  - Replan only when the server must re-encode.

**H8. A server session leaks when the user presses Back during loading.**
- Evidence:
  - PlayerScreen.kt:203-206: `session = s` is assigned only after `s.start(...)` returns.
  - If the LaunchedEffect is cancelled while `start` is in flight (Back or ON_STOP at :259, or a `req` change), the server may already have created the session and started a transcode. The cancellation means `session` is never set, and `finishSession()` (:161) returns early because `engine == null`.
  - The same early return leaks the session if an exception is thrown after `session = s` but before `engine` is assigned (:207-216).
- Failure scenario: an impatient user presses Back on a 4K HEVC transcode. The server keeps transcoding until the idle expiry, which is up to 5 minutes, and that counts against the user's concurrent-stream limit **[unverified: depends on when the server starts the transcode]**.
- Fix:
  - Make `PlaybackSession` own its server id as soon as the plan response arrives, and stop it in a `finally`/`NonCancellable` block.
  - Make `finishSession` stop the session independently of `engine`.

### MEDIUM

**M1. Subtitle selection by language prefix picks the wrong track when several tracks share a language.**
- Evidence: Engine.kt:169-190 matches embedded tracks by language prefix and takes the first match. Silo canonicalises languages to 2-letter codes, so "en forced", "en SDH" and "en full" all match `en`. Line 179 uses `endsWith(trackId)`, which could also produce false matches **[unverified]**.
- Scenario: choosing full English subtitles shows only the forced track.
- Fix: map by stream index or Media3 `Format.id` from the plan's inventory.

**M2. The account access token is appended to every stream and sidecar URL.**
- Evidence: SiloClient.kt:440-443 (`streamUrl`) adds `?token=<access_token>` even though plan URLs already carry a scoped signed `st` token. It is used for sidecars at PlayerScreen.kt:210.
- Scenario: the long-lived account token ends up in ExoPlayer error messages, server access logs, proxies and any crash report.
- Fix: rely on the signed `st` token, or send the Bearer header through the OkHttp interceptor (Graph.kt:64-77 already does this for the same host).

**M3. Cleartext traffic is allowed and user CAs are trusted for all hosts.**
- Evidence: network_security.xml.
- Scenario:
  - The password login (Onboarding.kt around :290-306) and the tokens cross the LAN in clear text whenever Silo is reached over http.
  - The updater's GitHub traffic can be intercepted with a user CA (see C1).
- Fix:
  - Allow cleartext only for private address ranges (by documented user choice).
  - Use system CAs only for public hosts.
  - Warn in the UI when the server is http.

**M4. mDNS discovery trusts any LAN responder.**
- Evidence: app/src/main/kotlin/app/ethan/tv/device/Discovery.kt takes the scheme, host and port from TXT records and lets the user sign in to them. `found` is mutated from NSD binder threads without synchronisation.
- Scenario: a rogue responder named "Silo" collects passwords. A race is possible in the list **[unverified]**.
- Fix: show the host and port prominently, prefer https, and confine state updates to Main.

**M5. Device capabilities are measured once per process and go stale.**
- Evidence: Graph.kt:103 uses `by lazy`, and DeviceCapabilities.kt:248-250 checks surround and passthrough once.
- Scenario: the AVR is switched on after the app launched, so passthrough is under-reported; or it is switched off, so Ethan claims passthrough to a TV that cannot do it.
- Fix: re-measure on each `start()`, or listen for `AudioManager.ACTION_HDMI_AUDIO_PLUG`.

**M6. The exported deep link `ethan://play/<id>` is BROWSABLE.**
- Evidence: AndroidManifest.xml.
- Scenario: any web page or app can start playback on a profile that is already unlocked. MainActivity.kt:403 honours links only when the start route is Main, so the PIN screen is bypassed if the profile was already selected **[unverified for PIN-locked profiles]**.
- Fix: drop BROWSABLE, or require a profile confirmation.

**M7. Recomposition hot spots.**
- Evidence:
  - PlayerScreen.kt:264 reads `pos` at the top of an 869-line composable that is updated four times a second. This recomposes the whole player tree, including panels.
  - Categories.kt:136-145 re-sorts up to 3000 items on every recomposition.
  - Hero.kt:162 computes `taste.reason()` in composition.
  - MainScreen.kt:370 computes `withRecommendations` inside `remember` keyed on large objects. That is acceptable but heavy.
- Fix: hoist position reads into small leaf composables or `derivedStateOf`, and remember sorts keyed on (list, sort).

**M8. The page size for cursor paging can change mid-sequence.**
- Evidence: SiloClient.kt:218-228 and :276-287 use `minOf(200, want - out.size)`. Silo binds cursors to the page size, so the final, smaller page request can be rejected or reset **[unverified: depends on whether the server compares the limit exactly]**. The two loops are near-duplicates.
- Fix: keep the limit constant and trim on the client.

**M9. Updater robustness.**
- Evidence: Updater.kt:51-63 catches only IOException. A 200 response that is not the expected JSON shape throws SerializationException out of the UpdatePanel `LaunchedEffect` (UpdatePanel.kt:181), which crashes the app. There is no size check and no resume.
- Fix: catch Exception and report it in the panel.

**M10. Error handling is opaque.**
- Evidence:
  - There are 81 `runCatching` calls, many with `getOrNull()` and no logging, for example the watchlist toggle failing silently at MainScreen.kt:284.
  - Engine.kt:138-147 reduces all player errors to a string, with no retry or fallback (for example to HLS or transcode) when direct play fails.
- Fix: log and report errors, and implement one automatic replan on a decoder or source error, asking Silo for transcoding.

### LOW

- L1. Tokens are stored in plain SharedPreferences (Graph.kt:35-54). `allowBackup=false` mitigates this. EncryptedSharedPreferences or a Keystore-wrapped key would be better.
- L2. No MediaSession, so remote play and pause through HDMI-CEC, Alexa and system media controls do not work. Tunneling is not enabled (Engine.kt:111-118); this is optional, but it helps 4K smoothness on Fire TV.
- L3. `PlaybackSession.nextEpisode()` (PlaybackSession.kt:364-373) is dead code that duplicates `PlayerScreen.nextEpisodeOf` with different handling of specials.
- L4. `Stream.headers` is parsed (Playback.kt:149) but never applied to the data source.
- L5. The Screensaver keeps the screen on for up to 2 hours with a static clock (Ambient.kt), which is a burn-in risk on OLED. ThemeMusic builds a second ExoPlayer, which costs memory on a 1 GB device.
- L6. Discovery reloads every 10 minutes and after every rating or "Not interested" (Graph.kt:135-147). That is up to 15 or more pages per library each time.
- L7. Lists.kt keyword false positives: for example, "office" matches "box office", "planet" matches "planet earth", and "trial", "mob" and "journey" match loosely. `CURRENT_YEAR` is a constant (Lists.kt:272) and `wordCache` is a global, non-thread-safe HashMap (Lists.kt:51-55), which is a real data race once list building moves off Main.
- L8. Navigator state is not saved across process death, and `rememberLoader` is not saveable, so every Back refetches (Kit.kt:74-86). Nav.kt calls `removeState` as a side effect during composition.
- L9. Demo assets (DemoCatalog at 515 lines plus about 2.7 MB of demo fonts and art) ship in the release APK.
- L10. The `Item` model has 68 fields, including cast, crew, versions and extras. Keeping 3000–6000 full items resident for discovery is a large heap cost on 1 GB devices **[unverified size]**.

---

## Area details

### 1. Correctness (4/10)
- What works:
  - All ~45 endpoints Ethan uses exist in Silo's openapi.json with matching shapes.
  - Catalogue GET/POST limits (≤200 and ≤100) are respected.
  - `sort=-field` is used correctly.
  - The device-login polling flow is correct.
- What is broken: C2 (auth wipe), H3 (PIN length and lockout), H4 (truncation), M1 (subtitle choice), M8 (cursor size, unverified).
- Clocks and constants: Lists.kt:272 hard-codes the current year, which will drift.

### 2. Playback (4/10)
- What works:
  - The delivery keys (`original_http`, `progressive`, `hls`) are correct (DeviceCapabilities.kt:118-122).
  - Progress sequence numbers reset per session (PlaybackSession.kt:331).
  - Forward-only remux restart on seek is handled through `needsRestartFor` (PlayerScreen.kt:175-179).
  - The Media3 setup is reasonable.
- Problems:
  - H1 (wrong evidence tier, so passthrough is never validated)
  - H2 (no paused heartbeat, 410 or 404 handling)
  - H6 (refresh matching)
  - H7 (track switches restart the session)
  - H8 (leaked session)
  - M5 (stale capabilities)
  - L2 (no MediaSession)
  - Engine.kt:158 playback speed with passthrough audio **[unverified]**.
- Client features not sent: `seek_reanchor`, `software_video_decode_v1`, `layout_aware_passthrough`, `paused_timeout_v1`.

### 3. Performance on a 1 GB Fire TV Stick (3/10)
- Main-thread work: C3.
- Memory: C4, H5, L10, and Taste.kt:66-90 (boxed `Map<String, Map<String, Double>>`). Taste.kt:209 allocates inside the comparator through `quality()`, and Taste.kt:226-235 scans the whole library for each anchor.
- Recomposition: M7.
- Loading: the library grid makes 10 sequential requests before its first paint (MainScreen.kt:433).
- APK size is about 4 MB, which is fine.
- These numbers are estimates from reading the code. A Perfetto trace and a heap dump on a Fire TV Stick Lite would be needed to quantify them.

### 4. Robustness (4/10)
- Error handling: M10, H2, H8, M9, C2.
- No global auth state.
- `LaunchedEffect`s swallow CancellationException in PlaybackSession's `runCatching` (PlaybackSession.kt:350-361).
- Focus fallback relies on a 900 ms timer (MainScreen.kt:127-130).
- The home cache provides offline-ish startup, which is good.

### 5. Accessibility (2/10)
- `Art` uses `contentDescription = null` (Components.kt:150) and Icon does the same (Icons.kt:66).
- `Focusable` uses `clickable` with no role or semantics.
- Cards that show a logo image instead of text, and PosterCards (Cards.kt:83-125), expose no text at all, so VoiceView/TalkBack reads nothing.
- The player's icon-only PillButtons (play/pause, back 10, forward 10, back; PlayerScreen.kt:460-486) have no labels.
- Type sizes:
  - Theme.kt: caption 12 sp, meta 13 sp.
  - Badges: 7 sp "TOP" (Cards.kt:156-164), 10 sp callouts, and a 9 sp DEMO tag (MainScreen.kt:188). These are unreadable at 3 m.
  - Muted text #85858A on #0F0F10 is about 5.2:1, and about 4.6:1 on the surface colour. That passes AA, but only just.
- There is no reduce-motion option for focus scaling, Ken Burns or crossfades.
- The collapsed rail is icon-only.

### 6. Security / privacy (2/10)
- Covered above: C1, C2 (availability), M2, M3, M4, M6, L1.
- `allowBackup=false` is set, and the Bearer header is restricted to the server's host:port (Graph.kt:64-77). Both are good.

### 7. Code quality (5/10)
- Strengths:
  - The `silo` module is a clean, testable, plain-Kotlin client and domain layer.
  - The naming is readable.
  - The Kotlin is consistent.
- Weaknesses:
  - There are no ViewModels or state holders. PlayerScreen.kt is 869 lines, with session lifecycle, reporting, track logic and UI all inside one composable.
  - Graph is a service locator, and `EthanApp.current` is static.
  - There are 81 `runCatching` calls and 11 inline fully-qualified names.
  - Logic is duplicated: next-episode in two places (L3) and two paging loops (M8).
  - Side effects run during composition (Nav.kt, Categories.kt:81, MainScreen.kt:359).
  - Demo code ships in production (L9).

### 8. Test quality (3/10)
There are 70 tests:

| Suite | Tests | What it proves |
|---|---|---|
| ScreensTest | 40 | Roborazzi captures of the demo catalogue with zero assertions. They prove the screens compose without crashing using demo data. Without recorded baselines and a verify step in CI they catch nothing **[unverified whether verifyRoborazzi runs in CI]**. 17-browse and 35-categories are the same screen (Tab.Browse renders Categories). |
| DemoArtSheet | 1 | A capture. |
| SiloClientTest | 15 | Real value: MockWebServer coverage of request shapes, happy-path refresh and paging. It does not test refresh failing with 503 or an IOException (which would have caught C2), 410/404 handling, or 429 on PIN. Its TestDevice uses `exact` evidence, while production sends `platform_attested`, so it does not exercise DeviceCapabilities (which hides H1). |
| DiscoverTest | 7 | Small fixtures for ListEngine and Taste. There are no large-input or performance tests and no false-positive tests. |
| LibraryRowsTest | 5 | Row assembly. |
| UpdaterTest | 2 | Only version comparison and asset picking. Nothing about verification or failure handling. |

Not covered at all: DeviceCapabilities, DisplayMatch.pick (a pure function that would be trivial to test), Engine track mapping, PlayerScreen session lifecycle, PIN entry, auth-loss routing, large libraries, accessibility semantics, and memory.

### 9. UX in screenshots (6/10)
- Strengths:
  - The aesthetic is cohesive and premium.
  - The typography is good.
  - The ambient backdrops look good.
  - Detail pages are clear.
- Problems:
  - 03 (home): the billboard takes about 65% of the screen, so only one row is visible. Browsing needs a lot of D-pad presses.
  - 06 (episodes): the top list item's text is clipped under the header.
  - 14 and 35: a focused card scaled to 1.1x overlaps its neighbour.
  - 31 (update panel): it shows "This is Ethan 0.5.0 … Ethan 0.4.0 is ready", because the demo preset offers a downgrade. The OptionRow check column misaligns the button text.
  - 33 (filters): selected and focused chips look nearly the same.
  - Categories tiles are 272 dp wide, so only 3 fit per row.
  - Small badges are 7–10 sp.
  - 17 duplicates 35, so the actual Browse/filter screen is undocumented.

---

## Recommended order of work
1. C1 (new private key, signature pinning, updater hash check, system-only CAs).
2. C2 (auth handling and routing to sign-in).
3. C3 (Dispatchers.IO and Default, ViewModels).
4. C4 (trickplay cache).
5. H1 and H2 (capabilities with `exact` evidence, paused heartbeat and 410 replan).
6. H3 (PIN).
7. H6 (refresh-rate matching).
8. H7 and H8 (track switching, session leak).
9. H4 and H5 (paging, image sizes).
10. Accessibility pass.
11. Tests for each of the above, starting with the pure functions DisplayMatch.pick and DeviceCapabilities (with fakes), and the SiloClient refresh failure paths.

## Facts worth remembering (all learned from this audit's code reading)
- The release APK is signed with the committed app/debug.keystore (app/build.gradle.kts:24-39), and the updater only checks GitHub releases of robobeirne/ethan-app, a repository that changed from robobeirne/Ethan in commit f331d32 (Updater.kt).
- Silo semantics (from the server source): only a refresh that returns 401 means signed out. A paused session expires after 30 minutes without samples. PINs can be up to 72 bytes, and 5 failures lock the profile (429). `platform_attested` evidence disables passthrough claims and the profile/level checks.
- The test suite has 70 tests, 40 of them assertion-free Roborazzi captures (app/src/test/kotlin/app/ethan/tv/ScreensTest.kt).
