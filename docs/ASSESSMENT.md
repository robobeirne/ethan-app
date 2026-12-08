# Ethan: critical assessment

8 December 2026. Sections 1 to 8 assess 0.5.1 (commit 6f50aee). Section 0a re-scores 0.6.0 after every roadmap fix that can be made without Fire TV hardware.

## 0a. Re-score at 0.6.0

The same 25 rubrics and the same bar. A rubric moves only for work in the code that a test, lint or the release build checks. Nothing here was run on a Fire TV: every playback number below is capped until the hardware test plan in section 8 passes.

| Area | 0.5.1 | 0.6.0 | What still holds it back |
|---|---|---|---|
| Product and platform | 5.0 | 5.5 | Vega OS sticks still cannot run Ethan. No store listing. |
| Experience design | 6.6 | 8.0 | No voice search. No content warnings (Silo has none). Accessibility untested with VoiceView. |
| Playback | 4.8 | 7.8 | libass, Dolby Vision workarounds and frame-rate matching are proven by tests only, not on a TV. No subtitle delay. |
| Engineering | 4.1 | 6.8 | No device profiling or baseline profile. PlayerScreen is still 1,000 lines. No instrumented tests. |
| **Overall** | **5.1** | **7.0** | Safe to release to friends. Not yet a 10. |

| # | Rubric | 0.5.1 | 0.6.0 | What changed | Why not 10 |
|---|---|---|---|---|---|
| 1 | Platform reach | 4 | 4 | ARM-only APK, 11.7 MB. Vega OS noted in the README. | Vega OS needs a separate React Native app. Three current sticks are out of reach. |
| 2 | Competitive position | 6 | 7 | Styled subtitles and Dolby Vision handling close the two biggest gaps with Wholphin and Jellyfin. | No store presence. Unproven on hardware. |
| 3 | Visual design | 8 | 8 | Selected chips carry a tick and ring. Focused cards no longer overlap. Episode lists fade at the edges. | No designer review on a real TV at 3 m. |
| 4 | Navigation and remote ergonomics | 8 | 9 | Row positions ("3 of 24"), Jump to on Categories, genre list on Films and Series. | Not tried by real users. |
| 5 | Legibility and density | 6 | 8 | No text under 14 sp outside badges. Brighter secondary greys. | Contrast and size not checked on a TV. |
| 6 | Home and resume | 8 | 8 | Compact billboard, toasts for My List. | The billboard still takes 60% of the first screen. |
| 7 | Library, lists and browsing | 7 | 9 | Grids page through any library size instead of stopping at 1,000 or 200. | Paging not tested against a 20,000-title Silo. |
| 8 | Recommendations | 7 | 8 | Match blends rank with real likeness and confidence. Weak matches are hidden. | No server-side model; cold start still generic. |
| 9 | Search and input | 6 | 7 | Recent searches as chips. | No voice search. Fire TV's mic search is for catalog partners only. |
| 10 | Title page and decision support | 8 | 8 | Audio description and original-language tracks named in the player. | Silo has no content warnings or AD flags, so neither shows before you press Play. |
| 11 | Motion and preview restraint | 8 | 9 | Reduce motion setting, which also follows Fire OS when animations are off. | Not verified with VoiceView users. |
| 12 | Profiles, PIN and kids | 5 | 7 | PIN length per profile, lockout message on 429, kids profiles marked and without scores. | No kids look or kids-only rows. Content limits depend on Silo's ratings. |
| 13 | Accessibility | 2 | 6 | Every focus target is a button; art-only cards and icon buttons have spoken names; toasts are live regions; reduced motion. | Never run with VoiceView on a Fire TV. No caption-only audio cues. |
| 14 | Format coverage and direct play | 4 | 7 | Exact evidence and per-codec passthrough layouts sent to Silo. libass for ASS/SSA. DV profile 7 and DV with HDR10+ decode through HEVC. | No on-device decode tests. DTS and TrueHD still need passthrough or a transcode. |
| 15 | Player experience | 7 | 8 | Night mode, stream info with the transcode reason, paused overlay with cast, Alexa control. | No subtitle delay. No previous-episode button. |
| 16 | Display and frame-rate matching | 4 | 8 | Switches before playback from Silo's frame rate. Exact multiples first, 23.976 never matched to 24 when 23.976 exists. No switch when the current mode fits. Seven tests. | Fire OS mode-switch timing not measured. |
| 17 | Playback session robustness | 4 | 8 | Paused heartbeats every 5 minutes, 404/410 reopen at the same point, Back during load stops the session, tracks switch locally. Tested. | Network loss during a transcode untested on hardware. |
| 18 | Performance on a 1 GB stick | 3 | 6 | Network and parsing off the main thread, Home warmed at launch, 1 Hz player clock with the controls hidden, three trickplay sheets at most. | No baseline profile, no memory or frame-time measurement on a Stick Lite. |
| 19 | Reliability and error handling | 4 | 7 | Clean sign-out when refresh fails. Lint found and fixed a java.time crash on Fire OS 6. | No crash reporting. No device soak test. |
| 20 | Security | 2 | 8 | Private release key, CI signing from secrets, verified updater (checksum, size, package, version, signer), no user CAs, no token in stream URLs. | Cleartext stays allowed for LAN servers. The key was generated in a cloud session and must be moved to the owner's keeping. |
| 21 | Privacy | 9 | 9 | Unchanged. | No privacy policy page for a store listing. |
| 22 | Code quality | 5 | 6 | Engine, codec and display logic split into testable units. | PlayerScreen and MainScreen are still large. |
| 23 | Tests | 3 | 6 | 90 unit and screenshot tests (up from 70), CI on every pull request with lint. | No instrumented or on-device tests. Screenshots are not compared in CI. |
| 24 | Fire TV integration | 3 | 5 | MediaSession with the Alexa voice control permission. | Fire TV has no public Watch Next or search integration for sideloaded apps. |
| 25 | Distribution and updates | 4 | 7 | Tag a version and CI builds, signs, checksums and publishes. | No Amazon Appstore listing. Repository secrets still to be added by the owner. |

What a 10 needs, in order:

1. Run the hardware test plan (section 8) on a Stick Lite, a Stick 4K 2nd gen and a Cube 3rd gen. Playback, performance and accessibility scores depend on it.
2. Test with VoiceView on, and with a few real users.
3. Generate a baseline profile on a device and measure memory on the Stick Lite.
4. Submit to the Amazon Appstore.
5. Build the Vega OS app if the new sticks matter.


## 0. How this assessment was made

| Track | What was done | Output |
|---|---|---|
| Media-server clients | Wholphin, Jellyfin Android TV 0.20, Plex (2026 redesign), Emby 2.5, Infuse 8.5, Kodi with Arctic Fuse, Moonfin, Silo's own Android TV app, Plezy, Astra. Official docs, GitHub issues and reaction counts, vendor forums, press. | `research/clients.md` |
| Streaming services | Netflix (2025 redesign, 2026 tests), Prime Video, HBO Max, Disney+, Apple TV, Google TV. CTAM/Hub 2026 survey, Nielsen Gracenote, Android TV, Fire TV and tvOS guidelines. | `research/streamers.md` |
| Fire TV playback and platform | Amazon device specs, Media3 issues and release notes, Jellyfin and Plex forums, Fire TV integration docs. | `research/playback.md` |
| Mobbin | Netflix, Disney+, HBO Max, Prime Video, Hulu, Plex screens (web and iOS; Mobbin has no TV captures). | Section 5 |
| Independent code audit | A separate reviewer read all of Ethan's code against the Silo server source, without my notes. I then checked each critical finding in the code myself. | `research/code-audit.md` |

Limits:
- Nothing has run on a real Fire TV or a real Silo server. Every playback and performance judgement comes from code reading and published device data.
- Reddit blocked automated access. User sentiment comes from vendor forums, GitHub reactions and press quoting Reddit.
- I wrote most of Ethan. The independent audit exists to offset that. Where its scores differ from mine, the lower score stands unless the code shows otherwise.

An earlier chat answer scored Ethan 6.5. This report scores it 5.1. The difference: the audit found security, sign-in and threading bugs I had missed.

## 1. Verdict

Ethan has a strong experience layer on an unproven, partly unsafe engine.

| Area | Score | One line |
|---|---|---|
| Product and platform | 5.0 | Runs on Fire OS only. The three newest Fire TV Sticks run Vega OS and cannot install Ethan. Silo already has two native TV clients. |
| Experience design | 6.6 | Layout, lists, title pages and restraint match or beat Netflix. Accessibility, text size and kids controls fall short. |
| Playback | 4.8 | Good player features. Wrong capability report, frame-rate bug, session bugs, no Dolby Vision workarounds. |
| Engineering | 4.1 | Signing and updater are unsafe, network and list work runs on the UI thread, tests prove little. Privacy is excellent. |
| **Overall** | **5.1** | A convincing prototype. Not yet safe to release. |

Three findings come before any feature work:

1. **Security.** Release builds are signed with `app/debug.keystore`, committed to a public repository with the default password. The updater installs any APK from the latest GitHub release without checking a hash or signature. Anyone with that key can build an "update" that installs over Ethan and inherits the Silo sign-in.
2. **Platform reach.** The Fire TV Stick 4K Select (2025), Stick 4K 3rd gen (2026) and Stick HD (2026) run Vega OS, which does not run Android apps and blocks sideloading. The 2026 Stick HD shares its name with the 2024 model, which does run Fire OS. Ethan reaches the Stick 4K Max, Stick 4K 2nd gen, older sticks and both Cubes. New buyers of cheap sticks are out of reach.
3. **Main-thread work.** Response bodies are read and parsed on the UI thread, and the 3,000-title library load, the list engine and the recommender all run there too. On a 1 GB Stick this means freezes and "not responding" dialogs.

## 2. Scorecard

Scores out of 10. "Sets the bar" names the product that defines 10 for that rubric.

| # | Rubric | Score | Sets the bar |
|---|---|---|---|
| 1 | Platform reach | 4 | Moonfin, Emby (Fire OS and Vega) |
| 2 | Competitive position | 6 | Moonfin on Silo, Infuse on playback |
| 3 | Visual design | 8 | Netflix, Infuse |
| 4 | Navigation and remote ergonomics | 8 | Netflix 2018 rail, 2026 rail test |
| 5 | Legibility and density | 6 | Apple TV, Netflix 2026 test |
| 6 | Home and resume | 8 | Disney+, HBO Max |
| 7 | Library, lists and browsing | 7 | Kodi, Emby 2.5 |
| 8 | Recommendations | 7 | Netflix |
| 9 | Search and input | 6 | HBO Max, Jellyfin 0.20 (voice) |
| 10 | Title page and decision support | 8 | Netflix 2025 focus state |
| 11 | Motion and preview restraint | 8 | Apple TV (system switch) |
| 12 | Profiles, PIN and kids | 5 | Plex, Moonfin Kids Mode |
| 13 | Accessibility | 2 | Netflix |
| 14 | Format coverage and direct play | 4 | Infuse |
| 15 | Player experience | 7 | Infuse, Wholphin |
| 16 | Display and frame-rate matching | 4 | Kodi, Jellyfin 0.20 |
| 17 | Playback session robustness | 4 | Infuse |
| 18 | Performance on a 1 GB stick | 3 | Emby |
| 19 | Reliability and error handling | 4 | Jellyfin Android TV |
| 20 | Security | 2 | Store-signed apps |
| 21 | Privacy | 9 | Ethan itself |
| 22 | Code quality | 5 | Wholphin |
| 23 | Tests | 3 | Jellyfin Android TV |
| 24 | Fire TV integration | 3 | Silo's own app (Watch Next) |
| 25 | Distribution and updates | 4 | Moonfin (Play, Amazon, F-Droid, APK) |

## 3. Rubric detail

Each rubric gives: what a 10 looks like, where Ethan stands, the evidence, and what lifts the score.

### A. Product and platform

**1. Platform reach: 4**
- A 10: runs on every Fire TV sold today and on Android TV, from one codebase or two maintained apps.
- Ethan: Android only, minSdk 25. Covers Fire OS 6 to 8.
- Evidence: AFTVnews (2026-10-05) and Amazon's spec pages list the three Vega OS sticks above. Amazon says Fire OS APKs do not run there. Existing Fire OS devices will not move to Vega. Jellyfin is building a separate Vega app. Plex, Emby, Moonfin and Astra already ship one.
- Also: every Fire OS target is 32-bit. Any native library (libass, FFmpeg, libmpv) must ship as `armeabi-v7a`.
- Lift: decide the Vega answer now, even if the answer is "later". Vega apps are React Native. The Silo client logic (`silo/`) is plain Kotlin and would need a TypeScript port. State supported devices plainly in the README.

**2. Competitive position: 6**
- A 10: the obvious first choice for Silo users on a TV.
- Competitors on Silo today:
  - Silo's own Android TV app (silo-android 0.3, APK only): QR sign-in, For You page, requests, HDR detection, passthrough, display mode switching, Continue Watching mirrored to the system Watch Next row.
  - Moonfin: talks to Silo's native API, runs on Android TV, Fire OS and Vega, has Kids Mode, watch parties, requests.
  - Infuse users are asking Firecore for native Silo support (Firecore forum, July to November 2026).
- Ethan's edge: Netflix-grade layout, about 100 lists, on-device recommendations with reasons, four score sources, spoiler protection, a home row editor. No competitor has that set.
- Ethan's gaps against them: no Vega build, no watch parties, no system Watch Next row, no store listing.
- Note: "Silo" is a trademark of Silo Media L.L.C. Describing Ethan as "for Silo" is fine. Do not use the Silo logo, and check before any store listing.

### B. Experience design

**3. Visual design: 8**
- A 10: cinematic, consistent, readable, beautiful with real metadata, not only demo art.
- Ethan: logo-led billboard, title art, coloured score bands, callouts, match line, consistent spacing and type. Screenshots 03, 05, 35 and 39 hold up next to Netflix's TV app.
- Against: the demo art is cleaner than real posters and backdrops. Screenshot 06 clips the top episode under the header. Screenshots 14 and 35 show focused cards overlapping neighbours. Screenshot 33 shows selected and focused chips looking almost the same.

**4. Navigation and remote ergonomics: 8**
- A 10: a left rail, predictable Back, focus memory, every action reachable by D-pad, no traps.
- Ethan: left icon rail that opens to labels, focus restored per row, long-press or Menu card actions, Play key plays at once, pinned page headings.
- Evidence for the choice: Amazon's guideline describes a left menu with rows on the right. Netflix moved to a top bar in May 2025 and began testing a left rail again on 2026-11-03. HBO Max moved to a side panel in January 2025. Plex's 2026 top-menu redesign turned two clicks into about six and lost users; Plex brought the rail back in beta.
- Against: focus was only tested with scripted key presses. Categories has about 20 groups and no way to jump between them. Home has 30 or more rows.

**5. Legibility and density: 6**
- A 10: 5 to 6 tiles per row (Netflix's 2026 test uses 6), text at or above platform minimums, readable at 3 metres.
- Ethan: 5.5 landscape tiles per row, which matches the density users asked for after Netflix's 2025 redesign.
- Against: Amazon sets 14 sp as the minimum text size. Ethan's caption style is 12 sp, meta 13 sp, and card badges 7 to 10 sp. The match reason, settings descriptions and poster captions all sit below the line, mostly in grey.
- Lift: raise caption to 14 sp and meta to 15 sp, brighten secondary grey, test on a TV at sofa distance.

**6. Home and resume: 8**
- A 10: Continue Watching pinned and first, removable, merged with Next Up, never reshuffled.
- Evidence: CTAM and Hub Entertainment Research (April 2026, 3,000 US viewers): a pinned Continue Watching row was the top-rated fix (63% would "absolutely use"). Burying it was the most damaging problem. 36% have cancelled a service mainly over a frustrating app.
- Ethan: Continue Watching is the first row under the billboard, merges with Next Up as an option, and has "Remove from Continue Watching" in the card menu. Disney+ added hold-to-remove only in March 2025.
- Against: the billboard takes about 65% of the screen, so only one row shows at rest. Rows built from the daily mix change each day, which some users read as reshuffling.

**7. Library, lists and browsing: 7**
- A 10: every useful slice of the library, filters that combine, A to Z jump, grid or list, fast on large libraries.
- Ethan: about 100 lists per films and series (services, genres, themes, world, acclaim, eras, length, picture and sound, family), self-building network, studio and language lists, an All grid with sorts, a filter grid, Silo collections.
- Netflix comparison: Netflix removed Categories from its menu in 2025 and moved it into Search. Ethan keeps a full Categories tab.
- Against: hard caps hide titles without warning. Categories and recommendations read the newest 3,000 per library (`Discovery.kt:42`), the Films and Series grids stop at 1,000 (`MainScreen.kt:433`) after up to 10 sequential requests, browse results stop at 200 (`BrowseScreen.kt:75`). No A to Z jump.

**8. Recommendations: 7**
- A 10: picks that feel personal from day one, an honest strength signal, a short reason, the user in control.
- Ethan: IDF-weighted content profile from history, thumbs, favourites, My List and Not interested, recency weighting, MMR diversity, a reason on every pick, all on the device.
- Evidence: CTAM found 48% feel recommendations are "not designed for me". Reasons ("Why is this recommended?") rated only 32%, so the short reason line is the right weight. Netflix said in January 2024 it would likely drop the match percentage in favour of tags.
- Against: the match percentage is a rank, so the top title always reads about 99% even when the fit is weak. Weights are untested on real viewing data. No mood or household context.
- Lift: base the percentage on similarity, show it only above a threshold, or replace it with tags as Netflix planned.

**9. Search and input: 6**
- A 10: one press away, voice, typo tolerant, results grouped, filters as chips.
- Ethan: on-screen letter grid, results grouped as titles, people and genres, a clear "not on your server" with Request.
- Mobbin, HBO Max search: genre and service chips appear under the query, so you can narrow without typing.
- Against: no in-app voice. Alexa voice search into third-party apps needs Amazon catalog ingestion, which suits store catalogues, not a personal library. Jellyfin 0.20 added in-app voice through Android speech input.

**10. Title page and decision support: 8**
- A 10: everything needed to decide, in one glance.
- Ethan: IMDb, Tomatometer, Popcornmeter, Metacritic, match and reason, spoiler-safe episodes, numbered collections, cast pages, About.
- Mobbin, Netflix title modal: shows maturity reasons ("gore, language") and audio description and subtitle icons. Ethan shows the age rating but not the reasons, and no audio description marker.

**11. Motion and preview restraint: 8**
- A 10: no autoplay unless chosen, a switch for every motion, respects system reduced motion.
- Ethan: no autoplay video, theme music off by default, a screensaver after idle.
- Evidence: autoplay previews are among the most cited complaints. Netflix only lets you disable them from a web browser. Apple TV has a system switch. Amazon's 2026 accessibility guidance asks apps to respect reduced motion.
- Against: no reduce-motion option, and the system setting is not read.

**12. Profiles, PIN and kids: 5**
- A 10: profile picker, PINs, a true Kids Mode with its own look and limits.
- Ethan: profiles with PIN lock, per-profile settings, Silo's parental limits.
- Against: the PIN pad only accepts exactly four digits (`Onboarding.kt:405`). Silo allows longer PINs, so those profiles can never be opened on the TV. A lockout after five tries shows as "Wrong PIN". No kids presentation.

**13. Accessibility: 2**
- A 10: VoiceView reads every control with purpose, role and state, larger text, reduced motion, captions styled to the user.
- Evidence: Amazon's July 2026 guidance calls VoiceView support "a baseline requirement, not a stretch goal". Netflix says nearly a third of members use accessibility features.
- Ethan: two content descriptions in the whole app. Cards, posters, logos and the player's icon buttons have no labels. VoiceView will read almost nothing. Subtitle styling is the one strength.
- Lift: label every focusable element, add larger text and reduced motion, test with VoiceView from launch to playback.

### C. Playback

**14. Format coverage and direct play: 4**
- A 10: plays every file the device can play natively, transcodes only when forced, never fails silently.
- Ethan reads codecs, HDR and passthrough from the device and reports them to Silo.
- Against:
  - Ethan reports `platform_attested` evidence (`DeviceCapabilities.kt:101`). In Silo's planner (`capabilities_v3.go:617`), only `exact` evidence earns validated passthrough, and `platform_attested` skips profile and level checks. Ethan enumerates real codecs through MediaCodecList, so it qualifies for `exact`.
  - TrueHD and DTS are listed as decodable (`DeviceCapabilities.kt:105`). Fire TV has no decoders for them, so a stream sent for decoding fails with no fallback.
  - No Dolby Vision workarounds. Fire TV never lists profile 7. Files with Dolby Vision 8.1 plus HDR10+ freeze or go black on the Stick 4K and 4K Max 1st and 2nd gen (Media3 issue 1895, open since November 2024). Jellyfin blocks that combination on those four models. Wholphin converts profile 7 to 8.1.
  - Media3 1.11.1. Version 1.12.0 adds a profile 7 fallback, an AC-3 freeze fix on Fire OS 7 and a DTS-HD passthrough fix for low-memory devices.
  - No libass, so styled ASS subtitles lose their styling. Jellyfin and Wholphin both ship `ass-media`.
- Infuse sets the bar: profiles 5 and 8, HDR10+, Atmos, ASS and PGS all native.

**15. Player experience: 7**
- A 10: everything Netflix's player has, plus what enthusiasts ask for.
- Ethan has: trickplay, chapters with marks, Skip Intro and Recap, next-episode countdown, keep credits full screen, "Still watching?", resume rewind, subtitle style with preview, online subtitle search.
- Missing: subtitle delay (Wholphin's third most-requested feature), previous episode (one of Plex's 2026 complaints), dialogue boost or night mode (Prime Video, seen on Mobbin), a "playing directly / transcoding" info overlay, separate intro and credits settings (Infuse).

**16. Display and frame-rate matching: 4**
- A 10: switches before playback, picks the exact rate, handles 23.976 versus 24 correctly.
- Against: the picker accepts any mode within 0.05 Hz (`DisplayMatch.kt:22`), so 23.976 fps plays at 24.000 Hz, a visible judder about every 42 seconds. It takes the first fit, not the closest. It switches during playback, after the format is known. Amazon documents `preferredDisplayModeId` only, and Plex users saw audio loss and drift when switching overlapped with playback.

**17. Playback session robustness: 4**
- Against:
  - No progress reports while paused (`PlayerScreen.kt:249`). Silo ends a session after 30 minutes without one, and the 404 and 410 replies are swallowed. A long pause loses progress and fails on resume.
  - Changing audio, or picking an embedded subtitle the player cannot select directly, restarts the whole session (`PlayerScreen.kt:404`).
  - Pressing Back while a stream loads leaves the server session running until it times out (`PlayerScreen.kt:161`).
  - Subtitles match by language prefix, so forced, SDH and full tracks in one language mix up (`Engine.kt:169`).

### D. Engineering

**18. Performance on a 1 GB stick: 3**
- Budgets: Google's TV memory guide gives about 280 MB in total on a 1 GB device. Amazon's July 2026 guidance caps foreground memory at 300 MB for 1080p apps.
- Against:
  - The await helper resumes on the caller's thread, so response bodies are read and parsed on the UI thread (`SiloClient.kt:455`). Only three places in the app use a background dispatcher.
  - Discovery loads up to 3,000 titles per library and builds the recommender on the UI thread (`Discovery.kt:41`). Categories builds about 70 keyword regexes against every title during composition.
  - The trickplay cache keeps every sprite sheet and never evicts (`PlayerScreen.kt:571`). Scrubbing through a long film holds many decoded sheets in memory.
  - Every catalogue call asks for 1920 px backdrops (`SiloClient.kt:151`), even for cards about 330 px wide.
  - The player redraws its whole screen four times a second.
- Lift: move network to IO and computation to Default, cache results in ViewModels, an LRU of three trickplay sheets, size image requests to the card, measure startup and memory on a Stick Lite.

**19. Reliability and error handling: 4**
- Against: after a 401, a failed refresh wipes both tokens even when the failure was a network error or a 503 (`SiloClient.kt:488` and `:511`). Silo only means "signed out" when the refresh itself returns 401. Nothing sends the user to sign in afterwards. 81 `runCatching` calls hide errors. No retry or fallback when playback fails.

**20. Security: 2**
- Against:
  - Release signing with the committed debug key (`app/build.gradle.kts:24`), in a public repository.
  - The updater takes the first `.apk` of the latest release and checks no hash, size or signing certificate (`Updater.kt:32`, `:113`).
  - The network config trusts user-installed certificate authorities and allows cleartext for every host.
  - The account token goes into stream URLs (`SiloClient.kt:440`), where logs and proxies see it.
  - Any web page can start playback through `ethan://play`.
  - Local server discovery trusts any responder.
- Lift: a private release key kept out of git (and used now, while only you have Ethan installed), pin the certificate and verify a SHA-256 in the updater, system CAs only, cleartext only for local addresses.

**21. Privacy: 9**
- Recommendations, lists and taste data stay on the TV. No analytics, no third-party calls except GitHub for updates and Silo's own providers.

**22. Code quality: 5**
- About 9,600 lines in two modules. The Silo client is clean plain Kotlin and testable. `PlayerScreen.kt` (869 lines) and `MainScreen.kt` (621) mix UI, state and I/O. No ViewModels. `wordCache` in `Lists.kt` is not thread-safe, which matters once list work leaves the UI thread. Demo assets ship in release builds.

**23. Tests: 3**
- 70 tests. 40 are screenshot captures with no assertions. SiloClientTest (15) is useful but has no refresh-failure case and uses `exact` evidence, which hides the capability bug. Nothing tests device capabilities, the frame-rate picker, the player session, PIN entry, sign-out or large libraries.

**24. Fire TV integration: 3**
- What is open to Ethan: MediaSession, which gives Alexa "pause", "play" and "skip" through the `com.amazon.permission.media.session.voicecommandcontrol` permission. Ethan has no MediaSession, so remote media keys outside the player and Alexa commands do not work.
- What is mostly closed: Fire TV's Continue Watching row needs Amazon's Integration SDK and catalog-matched IDs. Universal search and Alexa "search in app" need catalog ingestion. The "Recommended by your apps" row was reportedly dropped in May 2025 (unverified).
- Silo's own app mirrors Continue Watching to Android's Watch Next row. No evidence was found that Fire OS shows it.

**25. Distribution and updates: 4**
- Ethan: APK by hand, in-app updater from GitHub releases. Unsafe as built (rubric 20).
- Context: the Amazon Appstore closed on other Android devices on 2025-08-20 but continues on Fire TV. Amazon began blocking piracy apps on Fire OS in late 2025 and says other sideloaded apps remain allowed. A Downloader code (as Silo's own app uses) is the usual sideload route.

## 4. Competitive comparison

Y yes, P partial, N no, ? unverified.

| Capability | Ethan | Wholphin | Jellyfin ATV | Plex | Emby | Infuse | Moonfin | Silo app |
|---|---|---|---|---|---|---|---|---|
| Left rail navigation | Y | Y | N | P (beta) | P | N | ? | N |
| Continue Watching + Next Up, removable | Y | Y | Y | Y | Y | Y | Y | Y |
| Home rows customisable | Y | Y | P | P | P | P | Y | ? |
| Generated lists and categories | Y (about 100) | N | N | P | P | N | P | ? |
| Recommendations with reasons | Y (on device) | N | N | P | N | N | ? | P (For You) |
| Critic and audience scores | Y (4 sources) | P | P | P | P | P | ? | ? |
| Requests | Y | Y | N | Y | N | N | Y | Y |
| Trickplay | Y | Y | Y | Y | ? | Y | Y | P |
| Skip intro and credits | Y | Y | Y | Y (paid) | P | Y | Y | ? |
| Styled ASS subtitles | N | Y | P | ? | ? | Y | Y | ? |
| Subtitle delay | N | N | N | ? | ? | Y | ? | ? |
| Dolby Vision profile 7 handling | N | Y | Y | ? | ? | n/a | Y | ? |
| Validated audio passthrough | N (bug) | P | Y | P | Y | Y | Y | Y |
| Fractional frame-rate matching | N (bug) | Y | Y | Y | Y | system | ? | Y |
| PIN and Kids Mode | P | Y / N | N / N | Y / Y | ? | ? | Y / Y | ? |
| Watch parties | N | N | N | N | N | N | Y | P |
| Screen reader support | N | ? | Y | N | ? | Y | ? | ? |
| Runs on Vega OS | N | N | N | Y | Y | n/a | Y | N |
| Store distribution | N | Y | Y | Y | Y | Y | Y | N |

Where Ethan leads: lists, recommendations, scores, spoiler protection, title pages, navigation model, privacy.
Where Ethan trails: playback edge cases, Vega, accessibility, distribution.

## 5. Mobbin benchmarks

Mobbin holds web and iOS captures, not TV, so these show patterns rather than exact TV layouts.

| Screen | What it shows | Ethan today | Take |
|---|---|---|---|
| [Netflix home rows](https://mobbin.com/screens/8a35644a-d2f2-4809-b82d-affb3444b43f) | "Your Next Watch" row, row page indicator, "Recently Added", "Leaving Soon" badges | Badges yes, page indicator no | Add a small position indicator per row (Amazon also asks for count and position in lists) |
| [Netflix TV Shows page](https://mobbin.com/screens/d4bf96f6-7935-452b-b25f-aadf77ad3ce2) | Genre menu on the page itself, plus "Browse by Languages" | Categories tab, Series page | Add a genre jump on Films and Series pages |
| [Netflix title modal](https://mobbin.com/screens/d0218c0a-a346-4f4f-a338-4a59cbd6c266) | Match, maturity reasons, AD and subtitle icons, season picker | Match yes, reasons and AD no | Show content warnings and an audio description marker |
| [Netflix audio and subtitles](https://mobbin.com/screens/a595ab83-a782-4d92-884f-38360dfd2e62) | Two plain columns, "Original" marked | Similar | Mark the original-language track |
| [Prime Video player](https://mobbin.com/screens/891f7b0b-eded-4b51-9bd1-6f8ed4c57b69) | X-Ray cast panel, Dialogue Boost levels | Neither | Cast on pause from Silo metadata. Dialogue boost through Android audio effects |
| [Disney+ brand tiles](https://mobbin.com/screens/32c0bae9-54a7-4aaf-a6ba-2e0e54b10bc7) | Disney, Pixar, Marvel, Star Wars, National Geographic tiles under the hero | Network lists in Categories | A row of service tiles on Home (network logos from Silo, if it provides them) |
| [HBO Max search](https://mobbin.com/screens/7f4737c3-36f2-43d5-a2b7-4b6d5078c457) | Genre chips under the query | Groups, no chips | Add list chips to results |
| [HBO Max My List confirmation](https://mobbin.com/screens/29945da3-19d4-444d-b259-e7f61561684c) | "Added to My List" toast | No feedback | Add a short confirmation |
| [Plex recommendations](https://mobbin.com/screens/4003ba5a-f8bd-4505-9b3a-628b08ed28a2) | "Recommended For You", "Because You Watched" | Same rows | Parity |

## 6. What Ethan already does better than the field

- A left rail at a time when Netflix, HBO Max and Plex are moving back to one.
- 5.5 tiles per row, the density Netflix users asked for after 2025.
- Continue Watching first and removable, the top fix in the CTAM survey.
- No autoplay previews and no ads in the interface.
- About 100 lists per films and series, built from the user's own files.
- Recommendations with a reason, computed on the TV.
- Four critic and audience sources with colour bands, no third-party logos.
- Spoiler-safe episode lists by default.
- Requests, home row editor, subtitle styling and online subtitle search in one app.

## 7. Roadmap

### P0: before any public release (about one to two weeks of work)

1. New private release key, out of git. Move to it now; later moves force every user to uninstall.
2. Updater: pin the signing certificate, verify a published SHA-256, check size, handle bad responses.
3. Network config: system CAs only, cleartext only for local addresses. Keep tokens out of URLs where Silo allows.
4. Sign-in: wipe tokens only when the refresh returns 401. Send the user to sign-in when that happens. Add tests.
5. Threading: read and parse on IO, build lists and recommendations on Default, hold results in ViewModels.
6. Trickplay: keep at most three sheets.
7. Capabilities: send `exact` evidence. Stop listing TrueHD and DTS as decodable.
8. Sessions: send progress while paused. Handle 404 and 410 by starting a new session at the last position. Stop the session when Back is pressed during loading.
9. Frame rate: exact-rate match first, closest rate second, switch before playback starts.
10. PIN: accept Silo's full PIN length, show lockout clearly.

### P1: first hardware round (Stick Lite, Stick 4K Max, Cube 3rd gen)

1. Media3 1.12, with the Dolby Vision 8.1 plus HDR10+ block on affected models and the profile 7 fallback.
2. libass via `ass-media` (32-bit build).
3. MediaSession, for remote keys and Alexa transport commands.
4. Image sizes per card. Full-library paging with an on-device cache.
5. Accessibility: labels on every focusable element, text at 14 sp minimum, reduced motion, VoiceView test from launch to playback.
6. A "Copy diagnostics" row and a playback info overlay (direct, remux or transcode, and why).
7. Subtitle delay, previous episode, original-language marker, My List confirmation.
8. Real tests: capabilities, frame-rate picker, session lifecycle, refresh failure, PIN, a 10,000-title library.

### P2: best in class

1. Vega OS app decision.
2. Store presence: Amazon Appstore listing, Downloader code.
3. Kids Mode with its own look.
4. Match percentage from real similarity, or tags instead.
5. Dialogue boost, cast on pause, content warnings, service tiles on Home, search chips.
6. Watch parties, if Silo's API supports them.

## 8. Hardware test plan

| Test | Devices | Pass |
|---|---|---|
| Cold start to Home | Stick Lite, 4K Max | Under 3 s to first frame, under 6 s to interactive |
| Memory at rest and after 30 min browsing | Stick Lite | Under 250 MB |
| One-hour soak with playback | Stick Lite | No crash, no growth beyond 20% |
| HEVC 4K HDR10 remux, 80 Mbps | 4K Max (Wi-Fi 6) | Direct play, no drops |
| Dolby Vision 5, 8.1, 7, and 8.1 plus HDR10+ | 4K Max, Cube 3rd gen | Plays or falls back cleanly; no black screen |
| EAC3 Atmos, TrueHD Atmos, DTS-HD MA | Cube 3rd gen to an AV receiver | Passthrough, or a clean transcode with a stated reason |
| 23.976, 24, 25, 29.97, 50, 59.94 fps | 4K Max on a TV with all modes | Exact rate chosen, switch before first frame |
| ASS styled, PGS, SRT forced and SDH | Any | Right track, styling kept |
| Pause 45 min, resume | Any | Plays from the paused point, progress saved |
| Server restart during browsing | Any | Error and retry, stays signed in |
| VoiceView from launch to playback | Any | Every step spoken, no traps |

## 9. Key sources

- CTAM and Hub Entertainment Research, "Value by Design", April 2026: https://www.ctam.com/wp-content/uploads/CIM26-study-Hub-CTAM-JonGiegengack-Value-By-Design-presentation.pdf
- Nielsen Gracenote State of Play, November 2025: https://gracenote.com/newsroom/new-gracenote-report-highlights-impact-of-ineffective-content-discovery-on-consumer-happiness-with-streaming/
- Netflix 2025 TV redesign: https://www.netflix.com/tudum/articles/netflix-new-tv-layout
- Netflix redesign backlash: https://www.whats-on-netflix.com/news/netflixs-new-ui-update-sparks-backlash-as-global-rollout-continues/
- Amazon Fire TV design guidelines: https://developer.amazon.com/docs/fire-tv/design-and-user-experience-guidelines.html
- Amazon accessibility blueprint, July 2026: https://developer.amazon.com/apps-and-games/blogs/2026/07/blueprint-series-pt5-accessibility
- Amazon performance blueprint, July 2026: https://developer.amazon.com/apps-and-games/blogs/2026/07/blueprint-series-pt3-performance
- Fire TV device specifications: https://developer.amazon.com/docs/device-specs/device-specifications-fire-tv-streaming-media-player.html
- Fire TV HDMI mode switch: https://developer.amazon.com/docs/fire-tv/4k-apis-for-hdmi-mode-switch.html
- Fire TV MediaSession and Alexa: https://developer.amazon.com/docs/fire-tv/mediasession-api-integration.html
- Vega OS devices and sideloading: https://www.aftvnews.com/these-are-the-fire-tvs-that-dont-support-sideloading-or-downloader-due-to-vega-os-replacing-fire-os/
- Media3 Dolby Vision plus HDR10+ issue: https://github.com/androidx/media/issues/1895
- Media3 release notes: https://github.com/androidx/media/blob/main/RELEASENOTES.md
- Jellyfin Android TV 0.20: https://jellyfin.org/posts/androidtv-v0.20.0
- Wholphin: https://github.com/damontecres/Wholphin
- Silo's Android TV app: https://github.com/Silo-Server/silo-android
- Moonfin: https://github.com/Moonfin-Client/Moonfin-Core
- Infuse native Silo request: https://community.firecore.com/t/integration-with-silo-media-server-natively/60283

The full source lists, with dates and verification tags, are in the four files under `docs/research/`.
