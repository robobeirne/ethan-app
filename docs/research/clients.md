# TV media-server client benchmark for "Ethan" (Fire TV client for Silo)

Research date: 2026-12-08. Scope: 2025-2026 state of the main TV clients.

## 0. Method, limits and how to read this

- **Sources used:** official blogs and docs (jellyfin.org, support.plex.tv, emby.media, firecore.com, kodi.wiki, developer.amazon.com), GitHub READMEs, releases and issue trackers (reaction counts pulled via the GitHub search API on 2026-12-08), vendor forums (forums.plex.tv, forum.jellyfin.org, emby.media/community, community.firecore.com), and news sites (Android Authority, AFTVnews, PiunikaWeb, PCWorld, AlternativeTo).
- **Reddit gap (important):** reddit.com could not be reached from this research environment. Both search and fetch were blocked, and the one libreddit mirror tried returned 403. Reddit sentiment therefore comes second-hand only, from articles that quote Reddit (PiunikaWeb) and from search-result snippets of mirror pages. Vendor forums and GitHub issue reactions stand in as the primary "user voice". Someone with browser access should spot-check r/jellyfin, r/PleX, r/emby, r/fireTV and r/AndroidTV.
- **Labels used below:**
  - "(unverified)" means it came from a single non-authoritative source or from general knowledge I could not confirm in a 2025-2026 source.
  - "(vendor-biased)" marks comparison blogs written by a competing app maker (JellyWatch, Media Center).
- **Year inference:** some GitHub release pages show day and month but no year. Where I inferred the year from surrounding evidence, I say so.

---

## 1. Strategic context that matters before any feature work

### 1.1 Fire TV is splitting into two OSes: Fire OS (Android) and Vega OS (not Android)

- Vega OS models currently sold, per AFTVnews (2026-10-05):
  - Fire TV Stick 4K Select (2025)
  - 2nd-gen Fire TV Stick HD (2026)
  - 3rd-gen Fire TV Stick 4K
- What that means for apps:
  - Vega devices do not support sideloading or Downloader.
  - "Only apps from the Amazon Appstore" can be installed.
  - Apps must be rebuilt for Vega (React Native for Vega).
  - Amazon does not label Vega models clearly on product pages, and it reused the "Fire TV Stick HD" name for the Vega model.
  - Existing Fire OS devices will not be migrated to Vega. The 4K Max "is not running Vega OS and never will".
  - Source: https://www.aftvnews.com/these-are-the-fire-tvs-that-dont-support-sideloading-or-downloader-due-to-vega-os-replacing-fire-os/
- The official Jellyfin Android TV app cannot run on Vega. Jellyfin said on 2026-11-10 that "a Vega OS app is in development". https://jellyfin.org/posts/androidtv-v0.20.0
- Who is already on Vega:
  - Astra, a third-party React Native Jellyfin client (first Appstore release 2026-07-05). https://github.com/AmbientFlare/astra-tv
  - Plex, whose Vega app is "extremely limited" for local media and reportedly H.264-only unless the server transcodes (Korben and AFTVnews via search snippets; unverified detail). https://korben.info/en/home-media-center-banned-new-fire-tv-stick-vega-os.html
  - Emby: staff said in April 2026 that it "should be available for this device as of this morning". https://emby.media/community/topic/142946-emby-on-vegaos/page/2/
  - Moonfin lists "Fire TV (Fire OS and Vega OS)". https://github.com/Moonfin-Client
- **Implication for Ethan:** an Android/Kotlin Ethan will reach Fire OS devices only (4K Max, Cube, older Sticks). Buyers of new cheap Sticks will get "Not compatible with your device". A Jellyfin forum user on the 4K Select describes exactly this. https://forum.jellyfin.org/t-fire-tv-stick-4k-select-%E2%80%94-jellyfin-not-supported-sideload-blocked?pid=67436
- Decide the Vega strategy early, even if the answer is "later".

### 1.2 Low-end Fire TV hardware budget

- Amazon's developer blog (2026-07-25) gives the hardware gap: "a low end Fire TV Stick has around 1GB RAM and CPU that operates at around 1.7GHz", against 8-12 GB and over 3 GHz on low-end phones.
- Its guidance:
  - 16.67 ms frame budget at 60 fps.
  - Treat time-to-first-frame and time-to-fully-drawn as go/no-go release gates.
  - Keep the foreground memory footprint "well below" the RAM ceiling.
  - Run one-hour soak tests on the minimum viable device.
- Source: https://developer.amazon.com/apps-and-games/blogs/2026/07/blueprint-series-pt3-performance

### 1.3 Ethan's direct competitors on Silo already exist

- **Silo** is a Go + Postgres self-hosted server, licensed AGPL-3.0, pre-1.0.
  - It has household profiles with per-profile watch state, library access and parental controls.
  - It offers an optional Jellyfin/Emby-compatible API, where "Client coverage varies".
  - "The Silo name, logo, and wordmark are trademarks of Silo Media L.L.C." This matters for Ethan's branding and store listing.
  - Source: https://github.com/Silo-Server/silo-server
- **Silo's own Android TV app** (`silo-android`, v0.3.x, pre-1.0, no store release yet):
  - Built with Compose for TV, with a top-menu shell: Search, Home, media tabs, For You, Calendar.
  - Requests live in the profile menu.
  - The server decides direct play, remux or transcode.
  - Supports HDR/DV detection, passthrough, a chapter scrubber and HDMI display-mode switching.
  - Continue Watching is mirrored to the system Watch Next row.
  - Sign-in by QR or device pairing.
  - Distributed via Downloader code 6033910 or APK.
  - Source: https://github.com/Silo-Server/silo-android
- **Moonfin** connects to Silo's native API (v2), not the Jellyfin shim.
  - Works on Silo: playback, libraries, watched state, downloads, household profiles, Silo-native requests and watch parties.
  - Hidden on Silo: Live TV, music and playlists.
  - Moonfin runs on Android TV, Fire OS and Vega.
  - Source: https://github.com/Moonfin-Client/Moonfin-Core
- **Demand signal for Silo-native clients:** a Firecore thread (2026-07-14 to 2026-11-28) asks Infuse to add native Silo support. One user says they would otherwise "use Silo's native app and cancel their subscription". The OP says Silo's Jellyfin-compat frontend is weaker than Silo-native features "such as custom home sections". https://community.firecore.com/t/integration-with-silo-media-server-natively/60283

---

## 2. App-by-app findings

### 2.1 Wholphin (damontecres/Wholphin), an OSS Android TV / Fire TV Jellyfin client

**Identity and status**
- Kotlin, GPL-2.0, written from scratch and "not a fork of the official client".
- Its UI is "inspired by Plex for users interested in migrating to Jellyfin".
- Versions:
  - Latest stable is v1.1.2 (20 Nov; 2026 inferred).
  - Pre-release builds exist for Jellyfin 12, Live TV and STRM work.
  - "v1.1.x releases are the final ones that will support Jellyfin 10.10 and 10.11!" v1.2.0 will require Jellyfin 12+.
- Sources: https://github.com/damontecres/Wholphin, https://github.com/damontecres/Wholphin/releases

**Home**
- Customisable rows: poster or thumb images, show or hide titles, add, remove and reorder rows.
- Option to merge Continue Watching and Next Up into one row.
- Can pin collections, playlists, favourites, genres and studios, and remove a series from Next Up.
- Navigation drawer for libraries, favourites, search and settings.
- Theme music and screensaver.
- A Seerr "Discover" area, available only in the GitHub and Play builds, not the Amazon build.
- The home-page customisation request (#399, 13 reactions, closed Dec 2025) shows users wanted this badly.

**Library**
- Grid or list layout, selectable image types and sizes, and title toggles.
- v1.1.0 added sub-folder inheritance of view options and sort.

**Details**
- Plex-style. Seerr request status in the details view.

**Search**
- A drawer entry exists.
- Voice search: unverified (not stated in the README).

**Playback**
- Two engines:
  - ExoPlayer/media3, with optional extra audio decoders, SSA/ASS and AV1 software decoding.
  - MPV, for "direct playing anything with great SSA/ASS subtitle support".
- Player controls and features:
  - Plex-style left/right D-pad seeking, chapters and queue access.
  - Optional skip-back on resume.
  - Subtle progress bar when seeking.
  - Trickplay.
  - Auto-play next with "pass-out protection".
  - Automatic refresh-rate and resolution switching.
- HDR/DV:
  - Force-enable or force-disable HDR/DV formats.
  - Experimental DV profile 7 to 8.1 conversion (v1.1.0). This was requested in #244 (16 reactions) after #449 reported DV P7 being remuxed to HDR10.
  - Separate subtitle style for HDR vs SDR (#583).
- Skip intro and segments:
  - Skip intro and recap exist, per issues #875 and #2126.
  - Coloured intro, recap and commercial markers on the seek bar were requested and closed (#1971, Sep 2026).
- Subtitles:
  - Search and download via a server plugin.
  - Cinema-mode pre-rolls via a plugin.
- Passthrough: only "experimental AC3 surround" is mentioned (v1.1.0 fix). TrueHD/DTS behaviour is unverified.

**Discovery**
- Seerr integration (#54, #233, #702; #702 is the top open issue at 26 reactions).
- Automatic Discover setup via the Wholphin server plugin (v1.1.0).

**Profiles and kids**
- Profile switching protected by PIN or server login.
- UI language per user.
- No dedicated kids mode found.

**Live TV and music**
- Live TV and DVR are supported (README). An EPG-scroll crash is open (#1087).
- Music and music videos are supported.

**Accessibility:** nothing found.

**Performance on low-end devices**
- Issue #553 "[BUG] - Performance" (opened 2025-12-23) reports lag and dropped frames in menus on Mi Box S, Onn Pro and Chromecast with Google TV. Playback itself was fine.
- The maintainer acknowledged "definite performance issues" on lower-powered devices, with the nav-drawer animation especially janky.
- Fixes so far:
  - Baseline-profile install fix (PR #1984).
  - Partial PRs #674 and #743.
- Still open:
  - "UI lag when backdrop style is 'Image with dynamic color'" (#2325, 2026-12-04).
  - A crash when hard-scrolling a home row with uncached images (#980, closed).
- Sources: https://github.com/damontecres/Wholphin/issues/553 and the GitHub issue search.

**Distribution**
- Google Play and Amazon Appstore.
- Sideload via Downloader code 8668671 or APK.
- In-app update checker for sideloaded installs.
- Requires Android 6+ / Fire OS 6+.

**Most-requested features (GitHub reactions as of 2026-12-08)**

| Issue | Reactions |
|---|---|
| SyncPlay (#203) | 31 |
| Seerr/Discover follow-ups (#702) | 26 |
| MPV follow-ups (#235) | 20 |
| Delete media (#104) | 16 |
| Screensaver (#230) | 16 |
| DV P7 to 8.1 (#244) | 16 |
| Subtitle delay (#12) | 14 |
| F-Droid listing (#86) | 14 |
| Custom home (#399) | 13 |
| Custom HTTP headers (#506) | 13 |
| Long-press "Remove from Continue Watching" (#906) | 10 |
| Dual subtitles (#526) | 10 |
| Global subtitle language priority (#319) | 9 |
| Hide spoilers for unwatched items (#360) | 7 |

**Praise**
- "become my go-to client on the firetv… I love the Seerr integration" (forum.jellyfin.org, esjaysee, 2026-07-09). https://forum.jellyfin.org/t-wholphin-is-an-open-source-android-tv-client-for-jellyfin-written-from-scratch
- An r/JellyfinCommunity launch thread (Oct 2025) welcomed it as an ATV-first option. One commenter called the official ATV client their "biggest gripe" with the Jellyfin ecosystem. This is a search-snippet paraphrase of a Reddit mirror; unverified wording.
- A third-party guide calls it "fast and remote-friendly" with a Plex-style layout (themediacenter.net, 2026-10-11; vendor-biased). https://themediacenter.net/guides/best-jellyfin-app-android-tv

**Complaints**
- UI jank on low-end boxes (#553).
- Seerr missing from the Amazon build ("gotta side load with Downloader").
- Jellyfin-only.

**Single biggest reason users pick or leave it**
- Pick: a Plex-like, remote-first UI on Jellyfin, plus Seerr.
- Leave: unverified; the only recurring signal is low-end UI lag.

### 2.2 Official Jellyfin for Android TV (jellyfin/jellyfin-androidtv)

**Status**
- 0.19 (2025-10-28) added:
  - Redesigned search with voice search.
  - An "Are you still watching?" inactivity prompt.
  - Better HDR detection; DV needs server 10.11.
  - VobSub/DVDSub without transcoding.
  - A media-capability report button.
  - Source: https://jellyfin.org/posts/androidtv-v0.19.0/
- 0.20 (2026-11-10) added:
  - Redesigned Compose settings.
  - More accurate device-capability detection.
  - Manual overrides for HDR formats, passthrough codecs and H.264/H.265 levels.
  - HDR, surround and 3D badges.
  - Trickplay out of experimental.
  - External-player choice (VLC, MPV, MX, Vimu with progress reporting).
  - ASS/SSA direct play via libass (experimental, off by default).
  - Subtitle colours and weights with live preview.
  - Language choice carried to the next episode.
  - Configurable Next Up window, and sort TV by latest episode added.
  - Requires server 10.11+ and Android 6+.
  - Source: https://jellyfin.org/posts/androidtv-v0.20.0
- 0.20.2 (07 Dec; 2026 inferred) added fractional frame-rate matching to compatible display modes, plus Just Player support. https://github.com/jellyfin/jellyfin-androidtv/releases
- 0.20.0-beta.3 (24 Sep) added automatic audio passthrough detection with overrides, a next-up date cutoff, and Seasons/Series rows.
- 0.20.0-beta.1 added Shield DV Profile 7 direct play and next-media preloading.

**Home**
- Rows mirror the server's home layout: Continue Watching, Next Up, Latest per library.
- Users want more: issue #552 "Make AndroidTV home screen look like Web app" (15 reactions), and the backdrop/theme-song request #1150 (40 reactions).

**Library**
- Grid browsing.
- Long-standing complaints:
  - Genre and compound filters are missing ("really makes using the Android TV app a real chore", umpa, 2025-06-11).
  - List view, issue #608 (30 reactions).
  - Titles under posters, #654 (32 reactions).
- Core team reply (niels, 2025-06-11): "Improvements to browsing are in the works. As always; no ETA." https://forum.jellyfin.org/t-androidtv-as-webapp?page=2

**Search:** voice search since 0.19. A user asks for search to be reachable "on all pages like the home button".

**Playback**
- ExoPlayer/media3.
- Skip segments since 0.18: intro, outro, preview, recap and commercial, each set to Skip, Ask or Do nothing. Needs server 10.10 plus a segment provider plugin. https://jellyfin.org/posts/androidtv-v0.18.0/
- Trickplay is GA in 0.20.
- Refresh-rate switching, now including fractional rates.
- DV regression in 0.19.2: unnecessary transcoding of HEVC DV (#5093, 18 reactions).
- The "Playback Rewrite" (#1057, 214 reactions, the most-reacted issue) has been open since 2021.

**Top-reacted requests (2026-12-08)**

| Issue | Reactions |
|---|---|
| Playback Rewrite (#1057) | 214 |
| SyncPlay (#538) | 65 |
| Display playback info (#1637) | 59 |
| PIN protection for users (#3509) | 58 |
| Force direct play (#494) | 49 |
| Theme video/song (#1150) | 40 |
| Dual subtitles (#4394) | 38 |
| Subtitle offset (#1234) | 36 |
| A/V sync menu (#2479) | 32 |
| List view (#608) | 30 |
| Deep links (#3170) | 27 |
| Fallback to AC3/EAC3 (#2867) | 22 |
| HD audio passthrough on Shield (#281) | 21 |
| Skip button in overlay during segments (#4177) | 20 |
| Relative ±30 s seek (#4427) | 19 |
| Default audio/subtitle language (#2289) | 18 |
| Pick tracks before playback (#3218) | 18 |

**Profiles and kids**
- Parental limits are per user on the server.
- No in-app PIN (#3509 open).
- Quick Connect sign-in.

**Accessibility**
- A blind Plex user called Jellyfin "the most accessible Android TV app" (forum snippet, Plex forums 2026; unverified wording). https://forums.plex.tv/t/android-accesibility-issue/938855

**Performance**
- Device-dependent. Complaints of slow library loading and congestion exist in forum threads; mostly anecdotal.

**Distribution**
- Google Play, Amazon Appstore and F-Droid.
- JellyWatch (vendor-biased) claims it is not on the Amazon Appstore. That conflicts with jellyfin.org's own Appstore link; treat it as unverified.

**Praise:** free, the reference client, tracks the server most closely, "rock solid" direct play on Fire TV for some users. https://forum.jellyfin.org/t-back-to-jellyfin

**Complaints**
- Dated UI: "Fisher Price" design, Back twice exits without a prompt, having to scroll past titles to reach the top menu (linuxgaming, 2026-03-09).
- Weak filters and sorts.
- Historically weak ASS support (burn-in transcoding).
- No PIN.

**Single biggest reason:** people pick it because it is the free official default and it is reliable. They leave it because the browsing UI looks plain and dated; Wholphin and Moonfin exist mostly because of this.

### 2.3 Plex on Android TV / Fire TV (2025-2026 "New Experience" redesign)

**Timeline**
- Apple TV preview: Jan 2025.
  - PCWorld (2025-01-24) liked studio-artwork title pages ("favorite new change") and the dedicated Libraries tab.
  - PCWorld disliked having to scroll back to the top to switch libraries, and noted "iffy performance". https://www.pcworld.com/article/2585755/im-a-plex-media-server-user-heres-what-i-think-of-plexs-new-apple-tv-app.html
- Pricing change, effective 2025-04-29 (announced 2025-03-19):
  - Remote streaming of personal media needs Plex Pass or a $1.99/mo Remote Watch Pass.
  - Plex Pass rose to $6.99/mo, $69.99/yr and $249.99 lifetime.
  - Further 2026 increases are reported but unverified.
  - Sources: https://alternativeto.net/news/2025/3/plex-raises-subscription-prices-up-to-75-and-locks-remote-streaming-behind-a-paywall , https://www.androidauthority.com/plex-price-hikes-get-jellyfin-3663600/
- Fire TV announcement (2026-03-31; rollout began 2026-04-24):
  - Top navigation, with menus that overlay content.
  - Library metadata editing on TV.
  - Music at launch; Photos removed at launch.
  - Remote access to personal media requires Plex Pass or Remote Watch Pass.
  - Known issues: high-bitrate buffering on low-end devices (Plex suggests transcoding), and slow search.
  - Source: https://forums.plex.tv/t/changes-coming-to-plex-on-fire-tv/937614
- Backlash (PiunikaWeb, 2026-05-04):
  - "unusable".
  - The sidebar with pinned, ordered libraries was replaced by a top menu, and some actions went from about 2 clicks to about 6 (citing a Reddit thread).
  - Scrolling lags, local direct play can take 30 s or more, crashes, and missing auto subtitles.
  - No opt-out. Users fell back to old APKs from APKMirror, or to Plezy.
  - Source: https://piunikaweb.com/2026/05/04/plex-fire-tv-redesign-unusable-users-slam-navigation/
- Partial reversal (Android Authority, 2026-08-18; AFTVnews, 2026-08-20):
  - The left-side, collapsible navigation menu returns.
  - Favourite libraries at the top, favouritable Live TV/DVR sources, page switching inside a source.
  - Preview on Apple TV and Roku, beta on Android TV, Fire TV "later".
  - Sources: https://www.androidauthority.com/plex-brings-back-left-side-menu-3700033/ , https://www.aftvnews.com/plex-is-rolling-back-some-of-the-changes-brought-on-by-its-recent-redesign/

**Continuing Android TV complaints after the reversal** (forums, Aug-Nov 2026)
- "New TV app feedback" thread (2026-08-19):
  - Player: subtitle size and colour only in global settings; no previous/next buttons.
  - Pages take 1-2 s to load.
  - Back closes the app.
  - Rows are too large and the hero eats space.
  - EAC3 5.1 forces transcoding on Shield.
  - Users want to hide promoted, rental and Live TV content.
  - Quotes: "This app is so slow it's intolerable"; "slightly prettier but… a dumpster fire"; "The left menu is a much appreciated feature return".
  - https://forums.plex.tv/t/new-tv-app-feedback/941835
- "New Interface Not Ready" thread (2026-10-01):
  - No next/previous episode controls.
  - "will not allow me to direct play almost anything"; x265/DTS-HD MA that used to direct play now transcodes.
  - The direct-play indicator moved into Stats for Nerds.
  - Half-second input lag, oversized images, skip-intro needs extra presses.
  - Users want to start on Browse rather than Recommendations.
  - "Let us choose which one we want!!!"
  - https://forums.plex.tv/t/new-interface-not-ready/943765
- "Android TV UI Revamp Feedback" (2026-11-14):
  - Holding right now enters 2x seek that continues after release, with no frame updates while seeking.
  - Resume sometimes starts from the beginning.
  - "This is an Android TV app, it shouldn't look like an Apple app nested into the wrong ecosystem."
  - https://forums.plex.tv/t/android-tv-ui-revamp-feedback/945978

**Features**
- Home and discovery:
  - Home with hero, Continue Watching and recommendations.
  - Discover and streaming-service content mixed in. Users object to it as "Ment for ad revenue pushing" and turn off server options to hide it.
  - Watchlist.
  - Source: https://forums.plex.tv/t/new-plex-experience-fire-tv-and-android-tv-apps/939338
- Praised in the redesign: graphical title logos, four rating sources, server stats.
- Skip Credits on Android TV: disabled, manual (button, the default) or automatic. Skip intro and credits for personal media require Plex Pass on both the admin and the viewing account. https://support.plex.tv/articles/settings-android-tv/ , https://support.plex.tv/articles/credits-detection/
- "Refresh Rate Switch" setting on Android TV. https://support.plex.tv/articles/settings-android-tv/
- Profiles and kids:
  - Plex Home managed users with presets (Younger Kid, Older Kid, Teen).
  - Label and rating restrictions need Plex Pass.
  - A PIN on switching ("should not be considered true security").
  - https://support.plex.tv/articles/parental-controls/ , https://support.plex.tv/articles/203948776-managed-users/
- Low-end target: historically Plex said "The Fire TV Stick v1 represents our target minimum device" (Plex forum, older).

**Accessibility**
- Repeated complaints: TalkBack doesn't announce which show is focused on Fire TV, and buttons stop responding with TalkBack on (May 2026 thread). https://forums.plex.tv/t/plex-for-android-tv-isnt-accessible-enough/891669 , https://forums.plex.tv/t/android-accesibility-issue/938855

**Distribution:** Google Play and Amazon Appstore, with forced updates; there was no opt-out of the redesign.

**Single biggest reason**
- Historically people picked Plex for polish, sharing and "just works" for family.
- In 2025-2026 they left over two things:
  - The forced, slower redesign with top-nav, extra clicks and lost controls.
  - The paywalling of remote streaming, then price hikes.
- Several posters say they moved to Plezy or Jellyfin.

### 2.4 Emby for Android TV / Fire TV

**Status**
- v2.5 rolled out on 2026-10-09 (stable v2.5.03; Amazon beta v2.5.09 on 2026-11-21). https://emby.media/community/topic/21348-emby-latest-versions/
- What 2.5 added:
  - Refreshed menus and dialogs.
  - Background colour picked from the artwork.
  - Title logos on the home screen.
  - Filmography view on person pages, with sort and role filter, and items not in the library marked.
  - "Add to Collection" in the context menu, remembering the 5 recent destinations.
  - More sort options and sort detail (e.g. IMDb rating) shown under posters.
  - Optional unwatched counts on Next Up and Continue Watching cards.
  - Focus on the last signed-in user.
  - Recent subtitle-search languages listed first.
  - A setting to dim controls and menus on HDR/DV displays.
  - Source: https://emby.media/community/topic/150157-emby-for-android-tv-25-rolling-out-now/

**Home**
- Server-defined sections shared across apps (since 2018) and a Spotlight hero (the 2.5 notes mention "Spotlight items").
- Staff describe the TV interface as mimicking Netflix and Amazon. https://emby.media/community/topic/110713-just-wondering-why-emby-tv-app-gets-ignored-other-apps-are-updated/page/2

**Playback**
- ExoPlayer-based internal player, with stats for nerds and refresh-rate switching (2018). https://emby.media/community/blogs/entry/421-android-tv-updated-with-common-home-screen-layout-and-improved-playback
- Skip intro exists, with intro markers shown only in the Android TV and Roku apps.
- Fire TV skip-intro reports: the button does nothing, or auto-skip is flaky on Stick and Cube. A moderator advised trying the standard Android app because "the non-TV app is… where development focus is". https://emby.media/community/topic/140250-intro-skip-button-doesnt-work
- ASS/PGS behaviour: unverified.

**Two-app confusion:** "Emby for Fire TV/Android TV" and "Emby for Android" (mobile, also installable on TV). Staff say they will unify the two.

**Business model**
- Android TV/Fire TV playback is free on up to 5 TV devices per server; beyond that an active Emby Premiere subscription is required.
- The one-time unlock is gone (staff, 2025). This came from a forum snippet and an APKMirror listing, so it is unverified against an official page.
- Premiere costs $4.99/mo, $54/yr or $119 lifetime. https://emby.media/premiere.html

**Praise:** the TV app "performs much better" and is "far slicker in terms of performance, user experience and ease of use" than the mobile app on TV (users, 2023).

**Complaints**
- "very very old and outdated looking" (2023).
- Missing list views and slowdowns with large libraries on Fire TV (2022).
- Paywall confusion.
- Older threads; 2025-2026 Reddit sentiment is unverified.

**Single biggest reason:** people pick it for a mature, fast TV app with Live TV/DVR. They leave over the Premiere paywall for playback and the dated look (unverified as the single biggest).

### 2.5 Infuse (Firecore), Apple TV

**Status**
- Infuse 8.0 (2024-10-15) through 8.5.12 (2026-12-07), roughly a biweekly release cadence. https://firecore.com/releases
- Notable releases:
  - 8.0: refreshed layout and new player controls.
  - 8.2: "Liquid Glass" design and new details layout.
  - 8.3.3: "Ambient Mode", which glows artwork colours in the black bars.
  - 8.4: pin library and folder favourites to Home, reorder favourites, hide the Library icon.
  - 8.5: search redesigned into category groups; transcoding options for Plex, Emby and Jellyfin.
  - 8.5.1: multi-version picker.
  - 8.4.6: secondary server addresses tried in order.
  - 8.4.7: Atmos tags.
  - 8.5.11: native server-generated live previews (trickplay) from Plex, Emby and Jellyfin.

**Skip intro and credits**
- 8.0.4: Jellyfin 10.10+ skip intro, preview and credits.
- 8.1.5: auto-skip.
- 8.4: recaps.
- 8.5.2: separate Skip Intro and Skip Credits settings.

**Feature page** (https://firecore.com/infuse)
- Playback:
  - DV profiles 5 and 8 (no P7 FEL), HDR10, HDR10+ and HLG.
  - Atmos (E-AC3) passthrough; lossless 24-bit HD audio with Pro.
  - Subtitles: SRT, SSA/ASS, PGS, VobSub and VTT.
  - OpenSubtitles one-tap downloads.
  - AI upscaling.
- Library:
  - TMDB metadata and artwork.
  - Filters by genre, rating, resolution and watched state.
  - Pinned favourites, custom collections and playlists.
  - Parental controls by rating and folder.
- Sync and casting: Trakt scrobbling, iCloud sync, AirPlay and Cast (Pro), trailers (Pro).
- Frame-rate matching relies on tvOS "Match Content". This is a system setting I did not verify in Infuse docs, so treat it as unverified.
- Pricing: free tier; Pro is $1.99/mo, $16.99/yr or $99.99 lifetime. JellyWatch quotes ~$9.99/yr (vendor-biased, conflicting); use Firecore's figures.

**Profiles:** Plex Home user profiles were added in 8.3.6. No Jellyfin/Emby profile switching was found.

**Praise**
- Widely called the best player: "unparalleled as a player", "the best client out there for Jellyfin" (Firecore forum snippets). https://community.firecore.com/t/jellyfin-vs-plex/54942
- Jeff Geerling: "one of the best (and simplest…)" for browsing Jellyfin on Apple TV. https://jeffgeerling.com/node/3108
- Smoothest scrubbing (JellyWatch, vendor-biased).
- People moved to it from Plex after the new Plex apps: "I really want to switch over to Infuse completely" (2025-04).

**Complaints**
- Browse UI and customisation are weaker than Plex. Examples:
  - No actor filmography, collections called "garbage" (2022). https://community.firecore.com/t/infuse-is-disappointing-in-the-ui-ux-front-compared-to-plex-does-firecore-even-care-anymore/39531
  - Favourite Plex libraries shown without artwork, and no way to reproduce a Plex home screen (2025).
- Library Mode metadata conflicts with Jellyfin; the advice is to turn Library Mode off.
- Slow, staggered artwork loading, and missing Jellyfin sort and filter options (2024).
- No Live TV.
- Subscription.

**Note on "best-looking":** the evidence is mixed. Infuse wins on playback polish, artwork-forward details and ambient touches. Plex was rated better for browse and IA by some users; Infuse later closed gaps with 8.4 home pinning.

**Single biggest reason:** people pick it because it plays everything, especially DV, HDR, Atmos and PGS/ASS, flawlessly and looks polished. They leave over the subscription and limited home and browse customisation.

### 2.6 Kodi (+ Arctic Fuse 2 / Arctic Fuse 3 / Arctic Horizon 2) with Jellyfin or Plex add-ons

**Status**
- Kodi 21 "Omega" is stable.
  - Brought Android DV-in-MKV detection with HDR10 fallback.
  - Has a setting to filter HDR10+/DV dynamic metadata.
  - Source: https://betanews.com/2024/03/03/this-is-whats-new-and-changed-in-the-latest-new-kodi-21-omega-release/
- Kodi 22 "Piers":
  - RC1 on 2026-10-10.
  - Android fixes: AFR after standby, DV with PGS, DV L5.
  - Source: https://betanews.com/article/kodi-22-piers-rc-1-features/

**Skins**
- Arctic Fuse 2 released Oct 2024 as a "simpler, more classic" widget-hub skin. It relies on TMDb Helper widgets and needs OMDb/MDbList API keys.
- Arctic Fuse 3 repo exists, CC BY-NC-SA.
- Sources: Reddit mirror snippets https://cal1.lr.ggtyler.dev/r/Addons4Kodi/comments/1fxfg8c/arctic_fuse_2_has_been_released , https://github.com/jurialmunkey/skin.arctic.fuse.3

**Playback**
- "Adjust display refresh rate" (Off / Always / On start/stop / On start). https://kodi.wiki/view/Settings/Player/Videos
- Full libass ASS rendering, PGS, and passthrough of TrueHD/DTS-HD where the device supports it. These are long-standing Kodi features (unverified in a 2025-2026 doc during this research).
- Native Fire TV DV support depends on the device.

**Jellyfin integration**
- "Jellyfin for Kodi" syncs into the Kodi database, so it feels native and fast.
- JellyCon browses live; one user says "pages take 2-8 seconds".
- Native/direct-path mode was reportedly removed around 10.10 (forum; unverified).
- Kodi supports Jellyfin media segments (10.11 notes).
- Sources: https://jellyfin.org/docs/general/clients/kodi , https://jellyfin.org/posts/jellyfin-release-10.11.0/

**Profiles and kids:** Kodi profiles plus a Master lock PIN ("not true security"). https://kodi.wiki/view/Settings/Interface/Master_lock

**Performance on low-end devices**
- An Onn Pro user reports "a solid 1+ minute(s) to load everything" with widget skins.
- "Fire tv/shield is not going to give you a top tier and smooth experience with skins that have many widgets."
- The skin developer counters that skins don't change load speed; widget count does.
- Source: https://github.com/jurialmunkey/skin.arctic.fuse/discussions/199 plus Reddit-mirror snippets.

**Distribution:** sideload on Fire OS; not possible on Vega.

**Single biggest reason:** people pick it for total control (skins, widgets, playback knobs) and best-in-class format handling. They leave over setup complexity and slowness on Sticks with heavy skins.

### 2.7 Other notable / newer clients

- **Moonfin**
  - One Flutter codebase for Android, Android TV, Fire OS, Vega, tvOS and more. GPL; Moonfin-Core has 1.3k stars.
  - Connects to Jellyfin, Emby, Plex and Silo. https://github.com/Moonfin-Client , https://github.com/Moonfin-Client/Moonfin-Core
  - Home:
    - Featured media bar with 6 layouts and in-bar trailer previews.
    - Home rows in Classic, Modern or Carousel style.
    - Rows from IMDb, TMDB and MDBList charts, Seerr rows and a holiday row.
  - Parental and subtitle features:
    - Kids Mode that "locks the way out with a PIN", with blocked ratings app-wide.
    - Dual subtitles.
  - Playback and skipping:
    - Skip for intros, credits, pre-rolls and SponsorBlock.
    - Trickplay as a single thumb, filmstrip or full screen.
    - DV P7 direct play on Android TV and Apple TV.
    - Audio passthrough.
  - Other: watch parties, theme store, Live TV, and the Moonbase companion plugin.
  - Cons: "some people find it busier than they want on a TV" (themediacenter.net, vendor-biased).
- **Plezy**
  - Flutter; mpv/ExoPlayer with libass; about 4.4k stars.
  - Supports Plex, Jellyfin and Emby.
  - Features: Discover hub with Continue Watching and Next Up, skip intro and credits, DV, styled ASS, passthrough on Android TV, downloads.
  - Available on Play and the Amazon Appstore.
  - It is the named escape hatch for Plex refugees in 2026 forum threads.
  - Source: https://github.com/edde746/plezy
- **Astra:** Vega-OS-only Jellyfin client (React Native for Vega).
  - Continue Watching, Next Up, skip intro and credits from server markers, trickplay.
  - Live TV beta, SyncPlay, multiple accounts, burn-in protection, "Stats for Nerds".
  - Source: https://github.com/AmbientFlare/astra-tv
- **Streamyfin:** Expo/React Native; MPV on all platforms; 5.4k stars.
  - Topics include androidtv and appletv; the TV build exists but is lightly documented.
  - Skip intro and credits, trickplay, Seerr, experimental downloads and Chromecast.
  - Beta builds for Patreon members.
  - Source: https://github.com/streamyfin/streamyfin
- **Swiftfin:** official iOS/tvOS Jellyfin client.
  - App Store reviews are mixed: tvOS lagging iOS, and "does not play TrueHD 7.1, Atmos or Dolby Vision" (older review).
  - https://github.com/jellyfin/Swiftfin , https://apps.apple.com/us/app/swiftfin/id1604098728
- **Findroid:** phone and tablet only; Android TV is "planned". Not TV-relevant today.
- **JellyWatch:** commercial Jellyfin client with IAP on the Appstore. Claims Seerr, SyncPlay, trickplay and TrueHD/DTS:X passthrough (self-published claims; vendor-biased). https://jellywatch.app/blog/best-jellyfin-clients-roku-fire-tv-2026
- **Channels DVR / Stremio:** not benchmarked in depth.
  - Channels is a live-TV/DVR-first product (HDHomeRun). It is praised for a polished guide and live-TV controls, but adds little for personal-library browsing. https://getchannels.com/android/
  - Stremio was skipped.

---

## 3. Comparison table

Legend:
- **Y** = yes / supported
- **P** = partial or with caveats
- **N** = no
- **?** = not verified
- "Plex" means the current New Experience on Android TV/Fire TV.

| Capability | Wholphin | Jellyfin ATV (0.20) | Plex ATV/FTV | Emby ATV (2.5) | Infuse (tvOS) | Kodi + AF2 | Moonfin | Silo ATV app (0.3) |
|---|---|---|---|---|---|---|---|---|
| Home: Continue Watching + Next Up | Y (mergeable) | Y | Y | Y (+unwatched counts) | Y | Y (widgets) | Y | Y (+system Watch Next) |
| Home: hero / spotlight | ? (Plex-style backdrop) | N | Y (criticised as too big) | Y (Spotlight, logos) | P (ambient/artwork-forward) | Y (skin) | Y (media bar, 6 layouts, trailers) | ? |
| Home rows customisable | Y (add/remove/reorder/pin) | P (server layout) | P (pin/reorder libraries after Aug-2026 revert) | P (server layout) | P (pin favourites, 8.4) | Y (fully) | Y (charts, Seerr rows) | ? |
| Navigation model | Left drawer | Top toolbar + rows | Top bar, then left rail returned (beta) | Left/top hybrid ? | Top nav (tvOS) | Skin-defined | Configurable ? | Top menu |
| Library grid / list | Y / Y | Y / N (#608) | Y / ? | Y / P | Y / ? | Y / Y | Y / ? | Y / ? |
| Filters & sorts | P | P (no genre compound) | P (filters "unreliable") | Y (more sorts in 2.5) | P (complaints) | Y | ? | ? |
| Collections / playlists | Y (pin to home) | Y | Y | Y (add-to-collection) | Y | Y | Y | ? |
| Person filmography | ? | P (sorted by date) | Y | Y (incl. not-in-library) | N (2022 complaint) | Y (TMDb Helper) | ? | ? |
| Search / voice | Y / ? | Y / Y | Y (slow at launch) / ? | Y / ? | Y (8.5 grouped) / Siri ? | Y / N? | Y / ? | Y / ? |
| Direct-play logic & overrides | Y (2 engines) | Y (capability report, overrides) | P (forced transcodes reported) | Y | Y (best-in-class) | Y | Y (mpv) | Server-decided |
| HDR10 / HDR10+ / DV | Y / ? / Y (P7 to 8.1) | Y / Y / Y (P7 on Shield) | Y / ? / Y ? | Y (HDR UI dimming) | Y / Y / Y (P5/P8) | Y / Y / Y (device) | Y / Y / Y (P7) | Y (detection) |
| Audio passthrough | P (AC3 exp.) | Y (auto + overrides) | P (EAC3 5.1 transcode bug) | Y ? | Y (Atmos, 24-bit Pro) | Y | Y | Y |
| ASS/SSA styled | Y (MPV/ExoPlayer) | P (libass experimental) | ? | ? | Y | Y | Y ? | ? |
| PGS | Y ? | Y ? | ? | ? | Y | Y | ? | ? |
| Subtitle styling/offset | Y (styling, HDR variant) / N (#12) | Y (styling) / N (#1234) | P (global only) | ? | Y | Y | Y (dual subs) | ? |
| Skip intro/credits/recap | Y | Y (all segment types) | Y (Plex Pass) | P (flaky on Fire TV) | Y (separate settings) | Y (Jellyfin add-on) | Y (+SponsorBlock) | ? |
| Next-up / autoplay / "still watching" | Y (pass-out protection) | Y (0.19) | Y (prev/next missing) | Y | Y | Y | Y | ? |
| Trickplay thumbnails | Y | Y (GA 0.20) | Y | ? | Y (server previews 8.5.11) | N? | Y (3 styles) | Chapter scrubber |
| Refresh-rate matching | Y | Y (incl. fractional) | Y | Y | tvOS system ? | Y | ? | Y (HDMI display mode) |
| Discovery / requests (Seerr) | Y (not Amazon build) | N | Y (Discover, Watchlist; promo clutter) | N | N | Via add-ons | Y | Y (Silo requests) |
| Profiles / PIN / kids | Y / Y / N | Y / N (#3509) / server limits | Y / Y / Y (presets) | Y / ? / server parental | P (Plex Home only) / ? / Y (rating+folder) | Y / Y (master lock) / P | Y / Y / Y (Kids Mode) | Y (household) / ? / Y (server) |
| SyncPlay / watch party | N (#203 top request) | N (#538) | N? | N? | N | N | Y | Experimental |
| Live TV / DVR | Y | Y | Y (DVR complaints) | Y (Premiere) | N | Y (PVR) | Y (not on Silo) | ? |
| Accessibility (TalkBack/VoiceView) | ? | Reportedly good | Poor (repeated complaints) | ? | tvOS VoiceOver ? | P | ? | ? |
| Low-end Fire TV performance | P (UI jank #553) | P (device-dependent) | Poor (2026 redesign) | Good (users) | n/a | P (widget-heavy skins slow) | ? | ? |
| Runs on Vega OS Fire TV | N | N (in development) | Y (limited) | Y | n/a | N | Y | N |
| Distribution | Play, Amazon, Downloader | Play, Amazon, F-Droid | Play, Amazon (forced updates) | Play, Amazon | App Store | Sideload / Play | Play, Amazon, F-Droid, APK | APK / Downloader only |
| Cost | Free OSS | Free OSS | Free local; Pass for remote and skip | Free ≤5 TV devices, else Premiere | Free / Pro $16.99 yr | Free | Free OSS | Free (AGPL) |

---

## 4. Top 15 features / UX ideas for Ethan, ranked by user demand

Ranking weighs four things:

- How often the theme causes someone to switch apps, which is the strongest signal.
- GitHub reaction counts.
- Forum and article volume.
- Fit with a Netflix-grade 10-foot UX for a personal library.

1. **Fast, jank-free UI on 1 GB Fire TV Sticks, with startup and focus treated as release gates.**
   - Plex's 2026 redesign was abandoned largely for slowness: "This app is so slow it's intolerable"; scrolling lag; 30 s or more to start local direct play.
   - Wholphin's #553: menu jank on low-end boxes; the nav-drawer animation.
   - Emby users choose its TV app because it "performs much better".
   - Amazon's guidance: 1 GB RAM, 1.7 GHz, 16.67 ms frames, TTFF/TTFD gates, soak tests.
   - Concretely: use baseline profiles (Wholphin found its profile was never installed), avoid dynamic-colour backdrops on low-end devices (#2325), keep image caches bounded (#980), and avoid heavy blur and animations on Lite and HD Sticks.
2. **A stable, user-owned navigation model: a left rail with pinned and reorderable libraries, no forced redesigns, and an option to hide promos.**
   - Plex's move of navigation to the top bar turned some actions from about 2 clicks into about 6. The backlash forced a reversal (Aug 2026).
   - Users want "Let us choose which one we want!!!", a choice between starting on Browse or Recommendations, and a way to hide promoted, rental and Live content.
   - Back must not exit the app unexpectedly (Plex; Jellyfin's "Back twice exits").
3. **Direct-play-first playback with a transparent "how is this playing" overlay.**
   - Jellyfin's most-reacted requests are the Playback Rewrite (214), display playback info (59) and force direct play (49).
   - Plex users are angry about forced transcodes and the direct-play indicator being hidden in Stats for Nerds.
   - Infuse is loved as "the best player". Silo already makes the direct, remux or transcode decision server-side, so expose it clearly.
4. **Complete subtitle support: styled ASS/SSA, PGS, styling, delay/offset, default language priority, remembered per series, and dual subtitles.**
   - Jellyfin: subtitle offset (36), A/V-subtitle sync menu (32), default language (18), dual subtitles (38).
   - Wholphin: subtitle delay (14), dual subtitles (10), global language priority (9), HDR-specific subtitle styling (#583).
   - Plex: subtitle styling exists only globally.
5. **Skip intro, credits, recap and previews, with Ask / Auto / Off per segment type and coloured segment markers on the seek bar.**
   - Plex charges for skip; Infuse split the intro and credits settings (8.5.2) and added recaps.
   - Jellyfin supports all segment types, and the skip-button-in-overlay request has 20 reactions.
   - Wholphin added coloured markers (#1971).
   - Emby's Fire TV skip bugs generate repeated threads, so reliability matters.
6. **Continue Watching and Next Up done right.**
   - Merged-row option (Wholphin), long-press "Remove from Continue Watching" (Wholphin #906, 10), a Next Up time window (Jellyfin 0.20), and unwatched counts on cards (Emby 2.5).
   - Mirror the row into the Fire TV / Android TV system Watch Next row, as Silo's app does.
7. **Customisable home rows over a hero or spotlight.**
   - Wholphin #399 (13), Infuse 8.4's pinned favourites, Moonfin's media-bar layouts, and Emby 2.5's title logos and artwork-tinted backgrounds.
   - The Silo users asking Infuse for native support specifically cite "custom home sections".
   - Keep the hero modest: Plex users complain "the top hero area takes up space" and rows are "too large".
8. **Precise D-pad seeking with trickplay, plus essential player controls.**
   - Plex backlash points: hold-to-2x seek that keeps going after release, no frame updates while seeking, no previous/next episode, resume starting from 0.
   - Jellyfin's relative ±30 s seek request had 19 reactions. Infuse is praised for the "smoothest scrubbing".
   - Trickplay is now standard: Jellyfin 0.20 GA, Infuse 8.5.11, Astra, Moonfin.
9. **Robust HDR and Dolby Vision handling.**
   - Covers DV profile 7 fallback or conversion to 8.1 (Wholphin #244/#449, 16 + 9), per-format force on/off (Jellyfin 0.20, Wholphin 1.1), HDR badges, and HDR-aware UI dimming and subtitle brightness (Emby 2.5).
   - Regressions here trigger issues fast: Jellyfin #5093 (18).
10. **Household profiles with PIN and a real Kids Mode.**
    - Jellyfin's PIN protection request is open with 58 reactions.
    - Precedents: Plex presets (Younger Kid, Older Kid, Teen), Moonfin Kids Mode that "locks the way out with a PIN", Wholphin's PIN or server-login profile switch.
    - Silo natively has household profiles with parental controls, so Ethan can be first-class here.
11. **Library browsing power: compound filters (genre + year), many sorts, A-Z jump rail, grid/list toggle, titles under posters.**
    - Jellyfin's lack of these is called "a real chore".
    - Jellyfin requests: list view (30), titles under posters (32).
    - Plex filters and letter navigation are called "unreliable". Infuse is also criticised for missing sorts and filters.
12. **Audio passthrough with auto-detect, per-codec overrides and graceful fallback.**
    - Jellyfin 0.20 added auto-detect plus overrides. Requests: fallback to AC3/EAC3 (22), HD passthrough (21).
    - Plex Shield users report EAC3 5.1 being forced to transcode. Infuse advertises Atmos passthrough.
13. **Automatic refresh-rate and resolution matching, including fractional rates.**
    - Jellyfin 0.20.2 added fractional matching. Wholphin #696 asks to treat 23.81 fps as 23.976.
    - Plex has a "Refresh Rate Switch" and Kodi has a 4-mode setting.
    - Fire TV users run into issues with this (Plex 4K Max threads).
14. **Fast search that is always one press away, with voice.**
    - Jellyfin added voice search in 0.19 (a valued feature). Users ask for search "permanent on all pages like the home button".
    - Plex listed slow search as a known issue at launch. Infuse 8.5 groups results by category.
    - Fire TV remotes have an Alexa voice button; integration is unverified for third-party apps.
15. **Social and discovery extras: SyncPlay/watch party and requests (Seerr or Silo-native).**
    - SyncPlay is the #1 open request in Wholphin (31) and #2 in Jellyfin ATV (65).
    - Seerr follow-ups are Wholphin's #2 (26) and are the stated reason one user made Wholphin their "go-to".
    - Moonfin and Silo both ship requests and watch parties natively.

**Honourable mentions**
- Theme songs and backdrop video (Jellyfin #1150, 40).
- Idle screensaver and burn-in protection (Wholphin #230, 16; Astra).
- "Are you still watching?" (Jellyfin 0.19; Wholphin "pass-out protection").
- Hide spoilers for unwatched items (Wholphin #360).
- Deep links (Jellyfin #3170, 27).
- Delete media from the TV (Wholphin #104, 16).
- QR / device-pairing sign-in (Silo app, Media Center).
- Accessibility: TalkBack/VoiceView labelling. Plex is repeatedly criticised here and Jellyfin was cited as the accessible option, so this is a cheap differentiator.

---

## 5. Single-biggest pick and abandon reasons (summary)

| App | Biggest reason to pick | Biggest reason to abandon |
|---|---|---|
| Wholphin | Plex-like, remote-first UI on Jellyfin, plus Seerr | UI jank on low-end boxes (only recurring signal) |
| Jellyfin ATV | Free, official, reliable | Dated, weak browsing UI (no filters, plain look) |
| Plex | Polish, family-friendly, works everywhere (historic) | Forced slow redesign with lost controls, plus remote-streaming paywall and price hikes (2025-2026) |
| Emby ATV | Mature, fast TV app with Live TV | Premiere paywall for TV playback; dated look (unverified as #1) |
| Infuse | Flawless playback of every format, polished look | Subscription; limited browse and home customisation |
| Kodi | Total control, best format handling | Setup complexity; slow on Sticks with widget skins |
| Moonfin | Most features, multi-server including native Silo, runs on Vega | "Busier than they want on a TV" (vendor-biased source) |
