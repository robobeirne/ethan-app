# TV media-server clients: state of the market, December 2026

Research date: 12 December 2026. Web sources only. Reddit was not used.

## How to read this

- Every claim carries a source link. The full list is under "Sources" at the end.
- "Unverified" means I could not confirm the fact on a primary page. Typical reasons: the page refused automated access (Google Play listings, Android Authority, Neowin, Yahoo Tech, APKMirror, AppBrain), or only a search-result summary was available.
- GitHub release pages show day and month without a year. Where I give a 2026 date for a GitHub release, the year is inferred from context (for example a second source naming the same version in late 2026). These are marked "year inferred".
- Several comparison articles come from JellyWatch, which sells a competing client. They are labelled as vendor sources and used only for facts that the vendor attributes to the other projects' own documentation.
- Forum posts are individual user reports. They show what people complain about, not how many people have the problem.

## 1. Summary table

| Client | Latest version found | Date | Stores | Rating found | One-line position |
|---|---|---|---|---|---|
| Plex (Android TV, Fire TV, tvOS) | 2026.24.0 | 7 Dec 2026 | Google Play, Amazon Appstore, App Store | Google Play figure unverified (a forum user cites 4.1, undated) | Redesigned "new experience"; heavy backlash; side navigation being restored |
| Jellyfin for Android TV (official) | 0.20.0 | 10 Nov 2026 | Google Play, Amazon Appstore, F-Droid, GitHub | 4.43 from 2,912 ratings (third-party tracker, Aug 2026); 4.27 from 2.7K (another tracker) | Solid playback, plain UI, no requests, SyncPlay or kids mode |
| Wholphin | 1.1.2 | 20 Nov 2026 (year inferred) | Google Play, Amazon Appstore, GitHub | Not found | Plex-style Jellyfin client, customisable home, ExoPlayer or MPV |
| Moonfin | 3.1.1 | 19 Nov 2026 | Google Play, Amazon Appstore, F-Droid, App Store (tvOS), others | App Store 4.4 from 102 ratings; Google Play not found | Broadest feature set; Jellyfin, Emby, Plex and Silo; many extras need a server plugin |
| Void | 0.6.0 | 24 Apr (year unverified) | Google Play, Amazon Appstore (India listing) | 68 reviews on Google Play, score not visible | Small Compose client; MPV plus ExoPlayer; hero-card home |
| Streamyfin | 0.55.2 | 16 Oct 2026 (year inferred) | App Store (Apple TV), Android TV builds | Not found | Mobile-first app with a newer TV mode |
| Emby for Android TV | 2.5.03 stable; 2.5.11 beta | 9 Oct 2026; 9 Dec 2026 | Google Play, Amazon Appstore | Not found | Refreshed design in 2.5; playback needs Premiere or an app unlock |
| Infuse (tvOS) | 8.5.12 | 7 Dec 2026 | App Store | 4.7 from 29K ratings | The Apple TV benchmark for "plays everything"; subscription or 99.99 USD lifetime |
| Kodi | 21.3 Omega stable; 22.0 Piers RC2 | 13 Dec 2025; 10 Nov 2026 | Google Play, own APK; not in Amazon Appstore | Not found | Most configurable; Arctic Fuse 2 archived in favour of Arctic Fuse 3 |
| Stremio (Android TV) | 1.10.4 confirmed; 1.11.0 reported | 14 Jun 2026; 28 Sep 2026 (both from search summaries of APKMirror, unverified) | Google Play, Amazon Appstore | Not found | Add-on driven catalogue; not a library client |
| Silo (Android TV, tvOS, Roku) | Android "WIP v0.3.x", no tagged release | Repos updated 12 Dec 2026 | Google Play beta, App Store, Roku Channel Store; Fire TV not listed | Not found | Young server with its own native TV clients |

Sources for the table are given in each section below.

## 2. Platform context: Fire TV in 2026

This matters for any sideloaded Fire TV app.

- Amazon's newest sticks run Vega OS, a Linux-based system that cannot run Android APKs. Amazon's developer page says that starting with the Fire TV Stick 4K Select, all future Fire TV Sticks will run Vega. The Fire TV Cube and Fire TV smart TVs still use Fire OS. [9to5Google](https://9to5google.com/2026/01/31/amazon-fire-tv-is-now-blocking-the-installation-of-some-sideloaded-apps/), [BGR](https://bgr.com/2201545/avoid-buying-these-fire-tv-stick-models-if-you-want-to-sideload-apps/), [heise](https://heise.de/-11263192), [Android Authority](https://www.androidauthority.com/amazon-fire-tv-vega-os-3615435/) (search-result summaries).
- On Fire OS devices Amazon has started blocking installation of some sideloaded apps that it links to piracy. [9to5Google](https://9to5google.com/2026/01/31/amazon-fire-tv-is-now-blocking-the-installation-of-some-sideloaded-apps/) (search-result summary).
- Jellyfin confirms the effect: its Android TV app cannot run on Vega OS devices, a Vega app is in development, and the Android app continues on Fire OS. [Jellyfin 0.20 post](https://jellyfin.org/posts/androidtv-v0.20.0).
- A vendor guide says no Fire TV model passes through TrueHD or DTS, so the server transcodes those tracks to E-AC3, and that Dolby Vision on Fire OS sticks is limited to Profile 5 (plus Profile 8 on the 4K Max). Treat this as a vendor claim. [JellyWatch Fire TV guide](https://jellywatch.app/blog/jellyfin-fire-tv-stick-4k-max-setup-guide-2026).

Consequence: a sideload-only Fire TV client has a shrinking addressable device base, and the competitors that matter are all in the Amazon Appstore.

## 3. Client by client

### 3.1 Plex

**Version and timeline**

- Latest public release: Plex for Android and iOS 2026.24.0, posted 7 December 2026, covering Android TV, Fire TV and tvOS. [Plex release thread](https://forums.plex.tv/t/909610/67).
- Redesign timeline: mobile preview in November 2024 ([TechCrunch](https://techcrunch.com/2024/11/22/plex-redesigns-its-app-to-look-more-like-a-streaming-service/?rand=23331)); Apple TV preview on 22 January 2025 ([MacRumors](https://www.macrumors.com/2025/01/22/plex-previews-redesigned-apple-tv-app), [iClarified](https://www.iclarified.com/96215/plex-expands-preview-of-redesigned-app-to-apple-tv)); mobile rollout in spring 2025 ([TechCrunch](https://techcrunch.com/2025/03/31/streaming-service-plex-rolls-out-a-revamped-mobile-app), [MacRumors](https://www.macrumors.com/2025/04/02/new-plex-mobile-app-now-rolling-out/)).
- Fire TV: announced 31 March 2026, rollout confirmed started on 24 April 2026. [Plex announcement](https://forums.plex.tv/t/changes-coming-to-plex-on-fire-tv/937614.md).
- Android TV: beta in August 2026; stable-channel users were reporting the new interface in October and November 2026. [New TV app feedback](https://forums.plex.tv/t/new-tv-app-feedback/941835.md), [New Interface Not Ready](https://forums.plex.tv/t/new-interface-not-ready/943765), [Android TV UI Revamp Feedback](https://forums.plex.tv/t/android-tv-ui-revamp-feedback/945978). The exact date the stable Android TV rollout completed is unverified.

**Home screen and navigation**

- The Fire TV redesign launched with a navigation bar across the top, overlay menus, and Watchlist and Profile reachable from the menu anywhere. Photos were dropped at launch. Library metadata editing on the TV was added. [Plex announcement](https://forums.plex.tv/t/changes-coming-to-plex-on-fire-tv/937614.md).
- On 17 August 2026 Plex said it "will be returning the primary navigation to the lefthand side of the screen", with favourite libraries as top-level sources. It went to preview on Apple TV and Roku and beta on Android TV; Fire TV was to follow with no date. [Plex Navigation Updates](https://forums.plex.tv/t/941751), [AFTVnews](https://www.aftvnews.com/?p=46728).
- The home screen uses a large hero area. Users report that the title and image take the top half so only one row is visible. [New TV app feedback](https://forums.plex.tv/t/new-tv-app-feedback/941835.md).

**Standout features**

- December 2026 release adds a Seek Style setting (Speed Steps 2x to 16x, or Hold to Seek), regrouped player settings, Live TV direct play, fixes for TrueHD Atmos and DTS-HD passthrough on SHIELD, 10-bit H.264 direct play, and nerd stats showing real network speed and bitrate. [Plex release thread](https://forums.plex.tv/t/909610/67).
- Users praised content logos, in-app server stats, and showing four rating sources. [New TV app feedback](https://forums.plex.tv/t/new-tv-app-feedback/941835.md).
- Remote streaming of personal media on Fire TV now needs a Plex Pass (69.99 USD a year) held by the server owner, or a Remote Watch Pass (19.99 USD a year). Local streaming stays free. [AFTVnews](https://www.aftvnews.com/plex-begins-new-interface-rollout-and-paid-pass-requirement-for-remote-streaming-on-fire-tvs/), [Plex announcement](https://forums.plex.tv/t/changes-coming-to-plex-on-fire-tv/937614.md).

**How users took it: top complaints**

- Navigation takes more presses. One report says some actions went from two clicks to about six, and that the top menu "feels like it's designed for mouse and keyboard use, and not for TV". [PiunikaWeb](https://piunikaweb.com/2026/05/04/plex-fire-tv-redesign-unusable-users-slam-navigation/).
- No way to opt out or keep the classic interface. Users sideload old APKs (10.26.1.123, 10.30.8.4222) and disable auto-update. [PiunikaWeb](https://piunikaweb.com/2026/05/04/plex-fire-tv-redesign-unusable-users-slam-navigation/), [New Interface Not Ready](https://forums.plex.tv/t/new-interface-not-ready/943765).
- Slow and laggy: half-second input lag, 1 to 2 second content pop-in, no reduce-animations option, and delays of 30 seconds or more before local direct play on Fire TV. [New Interface Not Ready](https://forums.plex.tv/t/new-interface-not-ready/943765), [New TV app feedback](https://forums.plex.tv/t/new-tv-app-feedback/941835.md), [PiunikaWeb](https://piunikaweb.com/2026/05/04/plex-fire-tv-redesign-unusable-users-slam-navigation/).
- Player regressions: no next and previous episode buttons, subtitle styling only in global settings, fast-forward that keeps running after release, resume starting from the beginning, files that used to direct play now transcoding. [New TV app feedback](https://forums.plex.tv/t/new-tv-app-feedback/941835.md), [Android TV UI Revamp Feedback](https://forums.plex.tv/t/android-tv-ui-revamp-feedback/945978), [New Interface Not Ready](https://forums.plex.tv/t/new-interface-not-ready/943765).
- Layout: all seasons of a long series in one row, oversized artwork, low density, unwanted trending and promoted content, "On Plex" sources that cannot be removed from the sidebar. [New TV app feedback](https://forums.plex.tv/t/new-tv-app-feedback/941835.md), [New Interface Not Ready](https://forums.plex.tv/t/new-interface-not-ready/943765).
- Stability on Fire TV: freezes, crashes, no audio on a 4K file on a Stick 4K Max, DVR regressions. [New FireTV App?](https://forums.plex.tv/t/new-firetv-app/938181.md), [AFTVnews](https://www.aftvnews.com/?p=46728).
- Apple TV preview (2025) had a long list of missing features: no track selection before playback, no scrub thumbnails, no home editing, no user picker at launch, Dolby Vision Profile 5 tint and Profile 7 transcoding. [Plex Apple TV missing-features thread](https://forums.plex.tv/t/current-missing-features-bugs-with-the-appletv-app-experience-preview/903091).
- Users repeatedly name the alternatives they move to: Jellyfin, Emby, and the third-party Plezy client. [New TV app feedback](https://forums.plex.tv/t/new-tv-app-feedback/941835.md), [New Plex update](https://forums.plex.tv/t/new-plex-update/944448.md).
- A thread titled "Releasing the new app was a crazy decision" reportedly had 424 replies by February 2026 (search-result summary, unverified). [Plex Experience Preview forum](https://forums.plex.tv/c/experience-preview).
- Tech press framed the August change as a rollback after backlash. [AFTVnews](https://www.aftvnews.com/?p=46728); [Android Authority](https://androidauthority.com/plex-brings-back-left-side-menu-3700033) and [Neowin](https://www.neowin.net/news/plex-reverts-tv-app-layout-after-intense-user-backlash/) (headlines and search summaries only; pages refused access).

### 3.2 Jellyfin for Android TV (official)

**Version**: 0.20.0, announced 10 November 2026. [Jellyfin 0.20 post](https://jellyfin.org/posts/androidtv-v0.20.0). The previous series was 0.19 (28 October 2025). [Jellyfin 0.19 post](https://jellyfin.org/posts/androidtv-v0.19.0/).

**Home and navigation**: Row-based home (Next Up, Recently Added and library rows) with Android TV launcher recommendations that can now be switched off in-app. 0.20 adds a Next Up age cut-off, sorting shows by latest added episode, and series-to-season buttons. 0.19 redesigned search and added voice search. [Jellyfin 0.20 post](https://jellyfin.org/posts/androidtv-v0.20.0), [Jellyfin 0.19 post](https://jellyfin.org/posts/androidtv-v0.19.0/).

**Standout features in 0.20**

- Redesigned settings.
- More accurate device capability detection, with manual overrides for HDR formats, audio passthrough codecs and H.264/H.265 level limits.
- Badges for HDR, surround formats and 3D while browsing.
- Trickplay is no longer experimental.
- External players (VLC, MPV, MX Player, Vimu) with progress reporting.
- Experimental ASS/SSA direct play through libass, off by default.
- Subtitle colours, weights and live preview; language choice carries to the next episode.
- Requires Jellyfin Server 10.11 or newer and Android 6 or newer.

All from the [Jellyfin 0.20 post](https://jellyfin.org/posts/androidtv-v0.20.0) and [AlternativeTo](https://alternativeto.net/news/2026/11/jellyfin-0-20-for-android-tv-adds-support-for-external-video-players-and-improved-subtitles/).

**Stores and rating**: Google Play, Amazon Appstore, F-Droid, GitHub. [Jellyfin 0.20 post](https://jellyfin.org/posts/androidtv-v0.20.0). Third-party trackers report 4.43 from 2,912 ratings and about 1.5 million downloads ([chrome-stats](https://chrome-stats.com/d/org.jellyfin.androidtv), August 2026) and 4.27 from 2.7K ratings ([AppGoblin](https://appgoblin.info/apps/org.jellyfin.androidtv)). These are scraper estimates (search-result summaries), not Google's live figures.

**Top complaints and open requests**

- Top open GitHub issues by reaction order: SyncPlay (#538), PIN protection for users (#3509), force direct play (#494), dual subtitles (#4394), video backdrops and theme songs (#1150), audio and subtitle sync menu (#2479), list view, HD audio passthrough on SHIELD (#281), default audio and subtitle language (#2289). 308 open issues. [jellyfin-androidtv issues](https://github.com/jellyfin/jellyfin-androidtv/issues?q=is%3Aissue+is%3Aopen+sort%3Areactions-%2B1-desc).
- No Seerr requests, no kids profile with PIN, no SyncPlay in the 0.20 notes (vendor comparison). [JellyWatch on 0.20](https://jellywatch.app/blog/jellyfin-android-tv-0-20-released-whats-new-vs-jellywatch-player-2026).
- Users call the stock client "not so appealing" and want the web UI's plugin features (media bar, Jellyseerr, trailer spotlight) on the TV. [Jellyfin forum, Moonfin thread](https://forum.jellyfin.org/t-android-tv-moonfin-client?pid=70554).
- Dolby Vision Profile 7 files with an HDR10 layer mis-detected or transcoded. [Jellyfin forum DV thread](https://forum.jellyfin.org/t-unwanted-transcoding-of-dolby-vision-content-with-android-tv-app), [issue #5316](https://github.com/jellyfin/jellyfin-androidtv/issues/5316) (search-result summaries).
- Slow feel on Fire TV and slow home population are recurring anecdotes from 2024 and 2025. [Jellyfin forum](https://forum.jellyfin.org/t-is-the-jellyfin-app-on-the-amazon-app-store-genuine) (search-result summary).
- Store builds are re-signed, so users cannot install the GitHub APK over the store version. [Jellyfin forum 0.19 thread](https://forum.jellyfin.org/t-jellyfin-for-android-tv-0-19).

### 3.3 Wholphin

**Version**: v1.1.2, 20 November (year inferred as 2026); development pre-release dated 10 December. v1.1.x is the last line supporting Jellyfin 10.10 and 10.11; v1.2.0 will require Jellyfin 12 or newer. [Wholphin releases](https://github.com/damontecres/Wholphin/releases), [v1.1.0 notes](https://github.com/damontecres/Wholphin/releases/tag/v1.1.0). A December 2026 roundup also lists 1.1.2 as current. [ComputingForGeeks](https://computingforgeeks.com/?p=194595).

**Home and navigation**: Plex-inspired. A navigation drawer gives access to libraries, favourites, search and settings. Home rows can be added, removed and reordered, shown as posters or thumbs, with Continue Watching and Next Up combined, and collections, playlists, favourites, genres and studios pinned. [Wholphin README](https://github.com/damontecres/Wholphin).

**Standout features**

- ExoPlayer or MPV; optional software AV1 and extra audio decoders.
- Automatic refresh-rate and resolution switching.
- Trickplay, chapters, queue, auto-play next episode with "pass-out protection", cinema mode pre-rolls, theme music.
- Live TV and DVR; music.
- Seerr discovery and requests (GitHub and Play Store builds only).
- PIN or server-login protection on profile switch.
- v1.1.0: force-enable or disable HDR and Dolby Vision formats; experimental Dolby Vision Profile 7 to 8.1 conversion on devices without a Profile 7 decoder; companion server plugin.

Sources: [Wholphin README](https://github.com/damontecres/Wholphin), [v1.1.0 notes](https://github.com/damontecres/Wholphin/releases/tag/v1.1.0).

**Stores and rating**: Google Play and Amazon Appstore, plus sideload. 3.5k GitHub stars. [Wholphin README](https://github.com/damontecres/Wholphin). No store rating found; an older tracker snapshot showed no ratings yet. [AppGoblin](https://appgoblin.info/apps/com.github.damontecres.wholphin) (search-result summary).

**Top complaints and open requests**

- Top open issues: SyncPlay (#203), Seerr and Discover follow-ups (#702), subtitle delay (#12), dual subtitles (#526), global subtitle language priority (#319), one Continue Watching entry per show (#939), smaller trickplay preview (#667), scrolling that "doesn't feel optimized" (#234). 313 open issues. [Wholphin issues](https://github.com/damontecres/Wholphin/issues?q=is%3Aissue+is%3Aopen+sort%3Areactions-%2B1-desc).
- The Amazon Appstore build lacks Seerr, so Fire TV users sideload to get it. [Jellyfin forum, Wholphin thread](https://forum.jellyfin.org/t-wholphin-is-an-open-source-android-tv-client-for-jellyfin-written-from-scratch).
- Jellyfin only; no kids profile, no watch-together, no downloads (vendor comparison). [JellyWatch comparison](https://jellywatch.app/blog/jellywatch-tv-moonfin-wholphin-streamyfin-best-jellyfin-client-2026).
- Each new line drops older servers (1.2 needs Jellyfin 12). [Wholphin releases](https://github.com/damontecres/Wholphin/releases).

### 3.4 Moonfin

**Version**: v3.1.1, 19 November 2026. Android TV and Android mobile now ship in one APK. [Moonfin-Core releases](https://github.com/Moonfin-Client/Moonfin-Core/releases), [App Store listing](https://apps.apple.com/us/app/moonfin/id6761283970).

**Home and navigation**: Sidebar plus a "media bar" hero in six styles, with optional trailer or media preview on focused cards. Row styles are Carousel (default on TV since 3.1.1) or Classic. Rows include Continue Watching, Next Up, Recently Added, Recently Released, Rewatch, "Since You Watched", On Now, chart rows from TMDB, MDBList, JustWatch and IMDb lists, Upcoming from Radarr and Sonarr, and Seerr discover rows. Home layouts sync across devices. Nine detail-screen styles. Features documented on the Smart TV wiki; the core app shares the feature set. [Moonfin features wiki](https://github.com/Moonfin-Client/Smart-TV/wiki/Features), [Moonfin-Core README](https://github.com/Moonfin-Client/Moonfin-Core).

**Standout features**

- Servers: Jellyfin, Emby, Plex and Silo, with a unified multi-server library. [Moonfin-Core README](https://github.com/Moonfin-Client/Moonfin-Core).
- Seerr: discover, one request sheet with 4K and season selection, status badges, live download progress, admin approve and decline. Calendar with agenda, countdown and month views. [Moonfin features wiki](https://github.com/Moonfin-Client/Smart-TV/wiki/Features).
- Kids Mode behind a 4-digit PIN, blocked ratings per user, sign-in PINs with lockout, and a "Time's up" screen when a Jellyfin access schedule ends. [Moonfin features wiki](https://github.com/Moonfin-Client/Smart-TV/wiki/Features).
- SyncPlay and Watch Parties with room codes, reactions and chat. [Moonfin features wiki](https://github.com/Moonfin-Client/Smart-TV/wiki/Features).
- Playback on Android TV: Media3/ExoPlayer with codec probing; bitstream passthrough for DTS, DTS-HD MA, DTS:X, TrueHD and TrueHD Atmos with per-format toggles; optional direct play of Dolby Vision Profile 7; a Fire TV 4K and 4K Max switch that drops the Dolby Vision layer to play the HDR10+ base; refresh-rate switching that waits for the switch before starting audio; trickplay; intro and credit skipping; dual subtitles; subtitle offset; a Playback Information dialog that explains transcoding and dropped frames; hold-to-seek in growing steps. [Moonfin 2.0.0 notes](https://newreleases.io/project/github/Moonfin-Client/tvOS/release/2.0.0), [Moonfin-Core releases](https://github.com/Moonfin-Client/Moonfin-Core/releases), [Moonfin features wiki](https://github.com/Moonfin-Client/Smart-TV/wiki/Features).
- In-app trailers, themes and a Theme Store, screensaver, personal ratings, voice search. [Moonfin features wiki](https://github.com/Moonfin-Client/Smart-TV/wiki/Features), [Moonfin 2.0.0 notes](https://newreleases.io/project/github/Moonfin-Client/tvOS/release/2.0.0).

**Stores and rating**: Google Play, F-Droid, Amazon Appstore, App Store (iOS and tvOS), plus desktop stores. 1.4k GitHub stars. [Moonfin-Core README](https://github.com/Moonfin-Client/Moonfin-Core). App Store: 4.4 from 102 ratings. [App Store listing](https://apps.apple.com/us/app/moonfin/id6761283970). Google Play and Amazon ratings not found.

**Top complaints and open requests**

- Many headline features need the Moonbase server plugin (calendar, watch parties, smart search, settings sync). [Moonfin-Core README](https://github.com/Moonfin-Client/Moonfin-Core), [JellyWatch comparison](https://jellywatch.app/blog/jellywatch-tv-moonfin-wholphin-streamyfin-best-jellyfin-client-2026).
- It is a Flutter app, and the release notes show the cost on TV: repeated fixes for D-pad focus traps, focus lost in search and keyboard, double-back bugs, and a custom on-screen keyboard to work around Flutter text input on TV. [Moonfin 2.0.0 notes](https://newreleases.io/project/github/Moonfin-Client/tvOS/release/2.0.0).
- Device-specific playback fixes keep arriving: silent audio after pause on some TVs, black screens with Dolby Vision on Fire TV 4K models, green and purple Profile 5. [Moonfin-Core releases](https://github.com/Moonfin-Client/Moonfin-Core/releases).
- Open requests include subtitles lifted above player controls, season posters in Continue Watching, UI sounds, audio normalisation, system profile linking, library-specific collections. 95 open issues. [Moonfin-Core issues](https://github.com/Moonfin-Client/Moonfin-Core/issues?q=is%3Aissue+is%3Aopen+sort%3Areactions-%2B1-desc).
- An App Store reviewer reports 4K on the LAN being transcoded instead of direct played. [App Store listing](https://apps.apple.com/us/app/moonfin/id6761283970).
- A December 2026 roundup ranks Moonfin first for Android TV and Fire TV but did not test on a TV device and could not verify the Dolby Vision claims. [ComputingForGeeks](https://computingforgeeks.com/?p=194595).

### 3.5 Void, Streamyfin and similar alternative Jellyfin clients

**Void**

- Version v0.6.0, 24 April (year unverified). Adds hero-card customisation, TMDb ratings and extras, a screensaver, a downmix option and a logo in the playback overlay. [Void releases](https://github.com/hritwikjohri/VoidTV-for-jellyfin/releases).
- Kotlin and Jetpack Compose, Material 3 with colours extracted from artwork. MPV as primary player with ExoPlayer plus FFmpeg audio as fallback. Dolby Vision Profile 7 direct play (FEL layer dropped), an option to turn Dolby Vision off, skip intro through the media segment API, QR quick login, theme songs, media info before playback. 201 stars. On Google Play and the Amazon Appstore (India listing). [Void README](https://github.com/hritwikjohri/VoidTV-for-jellyfin).
- Google Play shows 68 reviews; the score was not readable. [Google Play](https://play.google.com/store/apps/details?id=com.hritwik.avoid) (search-result summary).
- Weak points: small project, earlier releases self-described as alpha, no requests, kids mode or watch-together documented. [Void release note](https://newreleases.io/project/github/hritwikjohri/VoidTV-for-jellyfin/release/v0.2.4) (search-result summary).

**Streamyfin**

- Version v0.55.2, 16 October (year inferred as 2026). TV sign-in from a phone with Quick Connect code or QR. v0.55.0 added a native SwiftUI player on Apple TV, an opt-in ExoPlayer engine on Android TV with HDR10, HDR10+, Dolby Vision Profile 5 and Atmos passthrough, and "a proper TV menu". v0.54.1 put Streamyfin for Apple TV on the App Store with Top Shelf and Android TV recommendations. [Streamyfin releases](https://github.com/streamyfin/streamyfin/releases).
- Weak points: mobile-first, the TV experience is new, ExoPlayer is opt-in, and no refresh-rate switching, kids profile or watch-together are listed (vendor comparison). [JellyWatch comparison](https://jellywatch.app/blog/jellywatch-tv-moonfin-wholphin-streamyfin-best-jellyfin-client-2026).

**Others worth knowing**

- JellyWatch Player (closed source, freemium): rule-based home rows, up to eight recommendation shelves, PIN-locked kids profiles with their own home, a three-level audio fallback (passthrough, local decode, server transcode), anti-spoilers, watch party, Seerr. All per the vendor. [JellyWatch comparison](https://jellywatch.app/blog/jellywatch-tv-moonfin-wholphin-streamyfin-best-jellyfin-client-2026).
- Plezy (open source, Plex, Jellyfin and Emby): defaults to MPV. A German tech review found the official Plex client stuttered on high-bitrate films on Android TV boxes while Plezy played them smoothly. Plex forum users recommend it as the escape from the redesign. [digitec](https://www.digitec.ch/en/page/open-source-tip-plezys-the-better-plex-client-that-also-supports-emby-and-jellyfin-44073) (search-result summary; page returned an error), [New TV app feedback](https://forums.plex.tv/t/new-tv-app-feedback/941835.md).

### 3.6 Emby for Android TV

**Version**: stable v2.5.03 (9 October 2026) on both Google and Amazon devices; beta v2.5.11 (9 December 2026). Emby for Apple TV stable is v2.0.3 (26 December 2025). [Emby latest versions](https://emby.media/community/topic/21348-emby-latest-versions/).

**Home and navigation**: Top-tab navigation with a horizontal "My Media" row; users have asked for a side menu since 2022 and staff said a side pull-out could be a shortcut but not primary navigation. [Emby side-menu thread](https://emby.media/community/topic/112831-is-there-any-chance-of-the-side-menu-retrning-for-emby-for-android-tv/page/2), search summary of Emby forum. Emby Server 4.10 gives per-user home sections that are orderable and filterable: My Media, Continue Watching, Latest, Collections, Playlists, Single Collection, Dynamic Media, Recently Released, On Now, with a Spotlight view of large posters. [Emby home screen docs](https://emby.media/support/articles/apps/common/User-Prefs-HomeScreen.html).

**Standout features in 2.5**: refreshed menus and dialogs; background colours taken from on-screen artwork; title logos on home; a Filmography view on person pages with sorting, role filter and "not in your library" labels; Add to Collection in the context menu; more sort options; unwatched episode counts on cards; HDR and Dolby Vision dimming of controls and menus on HDR displays. [Emby 2.5 announcement](https://emby.media/community/topic/150157-emby-for-android-tv-25-rolling-out-now/).

**Stores and cost**: Google Play and Amazon Appstore. Playback beyond a trial needs Emby Premiere or a one-time app unlock. [Emby forum search summary](https://emby.media/community/topic/75647-android-tv-emby-app-requires-emby-premiere). Store ratings not found.

**Top complaints**

- Confusion over two apps (the Android TV app and the universal "Emby for Android"). Staff say the universal app is the recommended one and a unified app is planned, with no timeline. Users say the universal app feels like a phone UI on a TV, with modal dialogs, slower transitions and weaker remote support. [Emby "clarify the situation" thread](https://emby.media/community/topic/142724-a-request-to-emby-please-clarify-the-situation-with-the-androidtv-app).
- Playback: buffering attributed to an ExoPlayer defect, micro-stutter on SHIELD, E-AC3 regressions and freezes on older TVs, app frozen after resuming from a pause. [Emby "clarify the situation" thread](https://emby.media/community/topic/142724-a-request-to-emby-please-clarify-the-situation-with-the-androidtv-app), [Emby EAC3 thread](https://emby.media/community/topic/149020-emby-for-android-tv-killed-eac3-and-video-freezes-at-90/), [Emby resume thread](https://emby.media/community/topic/146518-android-app-on-tv-frozen-after-relaunching-from-previously-paused-movieshow/) (search-result summaries).
- Paywall confusion around Premiere and app unlock. [Emby forum](https://emby.media/community/topic/126264-unlock-the-android-tv-app/) (search-result summary).
- Parental controls are rating and tag based with no dedicated kids interface; some users report "Latest" rows showing items that should be hidden. [Emby parental controls docs](https://emby.media/support/articles/Parental-Controls.html) (search-result summary).

### 3.7 Infuse (tvOS)

**Version**: 8.5.12, 7 December 2026. [Firecore releases](https://firecore.com/releases), [App Store](https://apps.apple.com/us/app/infuse/id1136220934).

**Home and navigation**: tvOS-native home with customisable sections, a favourites row for pinned libraries and folders, and Top Shelf integration. [Infuse 8.4 post](https://firecore.com/blog/infuse-84-extras-intros-and-favorites), [Firecore releases](https://firecore.com/releases).

**Standout features**

- 8.4 (24 March 2026): skip intros, credits and recaps from two community databases, working on every share type; extras and trailers on detail pages; reworked playback core; VVC support. [Infuse 8.4 post](https://firecore.com/blog/infuse-84-extras-intros-and-favorites).
- 8.5 (30 July 2026): optional transcoding for Plex, Emby and Jellyfin by long-pressing Play; version picker; grouped search. [Infuse 8.5 post](https://firecore.com/blog/infuse-85-smarter-streaming).
- 8.5.11: server-generated live previews (trickplay) for Emby, Jellyfin and Plex. 8.5.9: separate styled-subtitle overrides. [Firecore releases](https://firecore.com/releases).
- 8.2 (July 2025): Apple TV user profiles, iCloud Drive streaming. [AlternativeTo on 8.2](https://alternativeto.net/news/2025/7/infuse-8-2-adds-multi-user-profiles-icloud-drive-streaming-and-ai-upscaling) (search-result summary).

**Store and price**: App Store 4.7 from 29K ratings. Infuse Pro is 1.99 USD monthly, 16.99 USD yearly or 99.99 USD lifetime. [App Store](https://apps.apple.com/us/app/infuse/id1136220934).

**Top complaints**

- Dolby Vision Profile 7 FEL falls back to HDR10 and TrueHD Atmos cannot be passed through, both tied to tvOS limits. A native Profile 7 request from August 2026 has no staff reply. [Firecore P7 FEL request](https://community.firecore.com/t/native-profile-7-fel-playback/60612.md), [Firecore DV thread](https://community.firecore.com/t/dolby-vision-profile-7-8-support-ts-mkv-files/19713?page=100) (search-result summary).
- iCloud library sync failures, metadata lost after sync, and slow first indexing. [Firecore iCloud sync thread](https://community.firecore.com/t/icloud-sync-frequently-fails-causing-infuse-on-apple-tv-to-be-unable-to-play-media-properly/60494.md), [Firecore metadata thread](https://community.firecore.com/t/metadata-manually-matched-on-mac-may-cause-apple-tv-metadata-to-disappear-after-icloud-sync/60184.md) (search-result summaries).
- Dislike of the subscription model. [App Store](https://apps.apple.com/us/app/infuse/id1136220934).
- It is a player, not a full server client: no requests, kids mode or watch-together.

### 3.8 Kodi with Arctic Fuse and similar skins

**Version**: stable is 21.3 Omega (13 December 2025). [Kodi release history](https://kodi.wiki/index.php?title=Releases) (search-result summary), [Kodi Android TV guide](https://www.firesticktvstream.com/?p=4389). Kodi 22.0 "Piers" RC2 was tagged 10 November 2026; no final release date announced. [Kodi GitHub releases](https://github.com/xbmc/xbmc/releases), [AndroidPCtv on RC2](https://androidpctv.com/kodi-22-piers-rc2/). Sources disagree on the RC1 date (27 September on GitHub; 10 October in press). [BetaNews](https://betanews.com/article/kodi-22-piers-rc-1-features/) (search-result summary).

**Skins**: Arctic Fuse 2 was archived on 9 January 2026 with the notice "This skin is depreciated. Arctic Fuse 3 has been released." [Arctic Fuse 2 repo](https://github.com/jurialmunkey/skin.arctic.fuse.2). Arctic Fuse 3 is active on a "piers" branch (937 commits, 209 stars, no tagged releases). [Arctic Fuse 3 repo](https://github.com/jurialmunkey/skin.arctic.fuse.3). Its feature list and version number are unverified; the Kodi forum thread refused access. Arctic Horizon 2 is described as the most popular skin, with Netflix-style horizontal rows and a widget-heavy, fully configurable home. [SmartTVs.org Kodi review](https://smarttvs.org/kodi-reviews/). Arctic Fuse 2 needed the TMDb Helper plugin and a SkinVariables script. [Kodi forum](https://forum.kodi.tv/showthread.php?tid=373859) (search-result summary).

**Standout features**: widest format support; refresh-rate switching ("Adjust display refresh rate"); passthrough for Atmos and DTS:X; Dolby Vision on capable Android boxes. Kodi 22 RC2 improves passthrough sync after seeking on Android, fixes HDR colour-space tagging, and adds coloured media flags to Estuary. [SmartTVs.org Kodi review](https://smarttvs.org/kodi-reviews/), [Kodi Android TV guide](https://www.firesticktvstream.com/?p=4389), [AndroidPCtv on RC2](https://androidpctv.com/kodi-22-piers-rc2/).

**Stores**: Google Play and Kodi's own APK. Not in the Amazon Appstore, so Fire TV needs sideloading, and Vega OS sticks cannot run it. [Kodi Android TV guide](https://www.firesticktvstream.com/?p=4389), [free-codecs](https://free-codecs.com/news/the-new-fire-tv-stick-4k-can-t-run-kodi.htm) (search-result summary).

**Top complaints**

- Setup takes 30 to 60 minutes, and skins add dependencies. [SmartTVs.org Kodi review](https://smarttvs.org/kodi-reviews/).
- Refresh-rate switching can black out the screen; passthrough misconfiguration gives silence or stutter; "sync playback to display" disables passthrough. [Kodi Android TV guide](https://www.firesticktvstream.com/?p=4389).
- Play Store build lags behind; artwork cache slows low-storage sticks; no multi-user profiles tied to a server, no requests, no kids mode out of the box. [Kodi Android TV guide](https://www.firesticktvstream.com/?p=4389).
- Skin churn: users who built a home on Arctic Fuse 2 must move to a new skin. [Arctic Fuse 2 repo](https://github.com/jurialmunkey/skin.arctic.fuse.2).

### 3.9 Stremio on TV

**Version**: Android TV 1.10.4 (uploaded 14 June 2026) is the latest I could tie to a changelog; a 1.11.0 upload dated 28 September 2026 is reported. Both come from search summaries of APKMirror and are unverified. [APKMirror](https://www.apkmirror.com/?p=14167930).

**Home and navigation**: Board (home with recent activity and recommendations), Discover (catalogues by type and filter), Library (saved titles), Calendar (upcoming episodes), Addons and Settings, in a ten-foot D-pad layout. Selecting a title opens a stream picker listing sources from installed add-ons. [Stremio beginner guide](https://www.firesticktvstream.com/?p=4387).

**Standout features**: account sync of library, add-ons and progress; MPV added on Android TV in 2026, HDR badges, gamepad support. A paid Supporters tier launched in June 2026 (39.99 USD a year or 199.99 USD once) with up to six profiles, child-safe catalogues, skip intro and credits, and a download manager. [Stremio review](https://www.firesticktvstream.com/stremio-review/). A September 2026 update added a live TV guide, timestamp seek previews and persistent track choices on desktop, mobile and web; Android TV coverage is not stated. [AlternativeTo](https://alternativeto.net/news/2026/9/stremio-brings-live-tv-guide-interface-zoom-enhanced-video-player-and-windows-vlc-option/).

**Stores**: Google Play; in the Amazon Appstore since December 2025 for Fire OS devices (not Vega). [AFTVnews](https://www.aftvnews.com/stremio-is-now-in-the-official-fire-tv-appstore/). Removed from the Apple App Store in January 2026 according to one review. [Stremio review](https://www.firesticktvstream.com/stremio-review/). Rating not found; that review scores it 4.3 out of 5.

**Top complaints**: a fresh install plays nothing and gives little guidance; add-ons break or vanish; configuring add-ons with a TV remote is painful; peer-to-peer playback buffers without a paid debrid service; the Supporters price is seen as steep. [Stremio review](https://www.firesticktvstream.com/stremio-review/), [AFTVnews](https://www.aftvnews.com/stremio-is-now-in-the-official-fire-tv-appstore/).

Why it still matters as a benchmark: its Board, Discover and Calendar model is the catalogue-first experience many users compare library apps against.

### 3.10 Silo and its TV clients

**What it is**: a self-hosted media server with a Go backend, React web UI, PostgreSQL and Redis, an optional Jellyfin and Emby compatible API, AGPL licence, about 1.4k stars. It is pre-release: "APIs, configuration, and database migrations may change before the first stable release." [Silo server repo](https://github.com/Silo-Server/silo-server), [Silo organisation](https://github.com/Silo-Server), [siloserver.org](https://siloserver.org).

**TV clients**

- Android TV (silo-android, Kotlin, Compose for TV): D-pad navigation with a top menu aligned to the tvOS app. Top menu holds Search, media-type tabs, For You and Calendar. Home has Continue Watching, Recently Added and Released, and server-curated recommendation rows, mirrored into the system Watch Next row. Media3/ExoPlayer 1.11 with an FFmpeg audio fallback. Detects Dolby Vision decoders for Profiles 5, 7 and 8 and passthrough for E-AC3 Atmos, TrueHD and DTS-HD. Household profiles with PINs and rating limits, child profiles, requests from the TV, experimental Watch Party with code and QR, intro auto-skip, chapter scrubber and info HUD. Trickplay is not mentioned. Labelled "WIP v0.3.x". Install by Downloader code or APK; a Google Play beta exists. Fire TV is not listed. 76 stars. [silo-android repo](https://github.com/Silo-Server/silo-android), [siloserver.org](https://siloserver.org).
- tvOS (silo-apple, Swift): home with a featured title and Continue Watching row, profile picker, detail pages with playback details and cast, Top Shelf extension, AetherEngine player. On the App Store with a TestFlight beta. 73 stars. [silo-apple repo](https://github.com/Silo-Server/silo-apple).
- Roku (silo-roku) in the Roku Channel Store. [Silo organisation](https://github.com/Silo-Server), [siloserver.org](https://siloserver.org).
- Third-party: Moonfin supports Silo through its native API, with Silo household profiles and a built-in Silo Watch Party. [Moonfin-Core README](https://github.com/Moonfin-Client/Moonfin-Core), [Moonfin features wiki](https://github.com/Moonfin-Client/Smart-TV/wiki/Features). Infuse, Findroid and Jellyfin for Android TV work through the compatibility API. [Silo server repo](https://github.com/Silo-Server/silo-server), [husham.com review](https://www.husham.com/silo-server-free-open-source-media-server/).

**Limits and complaints**: no Live TV, DVR, .strm or SyncPlay; TV app cannot do first-time server setup; Fire TV is unsupported officially and sideloading is "not guaranteed"; client coverage varies. Reviewers praise a fast, streaming-service-like UI but would not yet make it a household's only server. [husham.com review](https://www.husham.com/silo-server-free-open-source-media-server/), [trenck.net review](https://trenck.net/blog/silo-media-server-after-emby-and-jellyfin/), [silo-android repo](https://github.com/Silo-Server/silo-android).

Gap worth noting: Silo has no official Fire TV client and no Amazon Appstore listing. [siloserver.org](https://siloserver.org), [silo-android repo](https://github.com/Silo-Server/silo-android).

## 4. Feature matrix (TV clients)

"Yes" means the project's own documentation or release notes state it. "Not listed" means I did not find it stated, not that it is absent.

| Feature | Plex | Jellyfin ATV 0.20 | Wholphin 1.1 | Moonfin 3.1 | Emby ATV 2.5 | Infuse tvOS | Silo ATV |
|---|---|---|---|---|---|---|---|
| Hero or spotlight home | Yes | Not listed | Not listed | Yes (media bar) | Yes (Spotlight) | Not listed | Yes (featured title) |
| User-customisable home rows | Limited (users ask for it) | Limited | Yes | Yes, synced | Yes, per user | Yes | Server-curated |
| Side navigation | Being restored | Not listed | Drawer | Sidebar | Top tabs | tvOS tab style | Top menu |
| Requests in the TV app | Not listed | No | Yes (Seerr) | Yes (Seerr) | Not listed | No | Yes (native) |
| Kids mode with PIN | Managed users | No | PIN on profile switch only | Yes | Rating and tag rules | Profiles only | Child profiles with PIN |
| Watch together | Discontinued (per forum) | No (top request) | No (top request) | Yes | Not listed | No | Experimental |
| Skip intro and credits | Yes | Media segments on server | Not listed in README | Yes | Not listed | Yes (community databases) | Yes (auto-skip) |
| Trickplay | Yes (missing in early tvOS preview) | Yes | Yes | Yes | Not listed | Yes (8.5.11) | Not listed |
| Refresh-rate matching | Device setting | Not listed | Yes | Yes | Not listed | tvOS system | Not listed |
| Dolby Vision Profile 7 handling | Transcodes or falls back (user reports) | Overrides | Experimental 7 to 8.1 | Optional direct play; Fire TV fallback switch | Not listed | HDR10 fallback | Decoder detection |
| Lossless audio passthrough | Fixed on SHIELD in 2026.24 | Overrides | Not listed | Per-format toggles | Not listed | No TrueHD Atmos (tvOS) | Sink detection |
| ASS subtitles without transcode | Not listed | Experimental libass | Yes (MPV) | Not listed | Not listed | Yes | Not listed |
| Dual subtitles | Not listed | No (request) | No (request) | Yes | Not listed | Not listed | Not listed |

Sources: sections 3.1 to 3.10.

## 5. What sets the bar in late 2026

Three things the best clients do, which a new client must match before it can claim to lead.

**1. Playback that adapts to the device and tells the user what it is doing.**
The leaders probe the hardware, then expose controls for the cases that go wrong. Moonfin has per-format passthrough toggles, optional Dolby Vision Profile 7 direct play, a Fire TV switch that falls back to the HDR10+ base, refresh-rate switching that waits before starting audio, and a Playback Information dialog that explains transcoding. Wholphin converts Profile 7 to 8.1 and offers ExoPlayer or MPV. Jellyfin 0.20 added HDR, passthrough and codec-level overrides. Infuse remains the reference for playing almost any file and now adds skip intro on any source and server-generated scrub previews. Skip intro, trickplay, remembered track choices and next-episode handling are table stakes. ([Moonfin-Core releases](https://github.com/Moonfin-Client/Moonfin-Core/releases), [Moonfin features wiki](https://github.com/Moonfin-Client/Smart-TV/wiki/Features), [Wholphin v1.1.0](https://github.com/damontecres/Wholphin/releases/tag/v1.1.0), [Jellyfin 0.20](https://jellyfin.org/posts/androidtv-v0.20.0), [Firecore releases](https://firecore.com/releases).)

**2. A cinematic home that the user controls.**
Hero or spotlight with title logos and artwork-derived colour (Emby 2.5, Moonfin, Plex), plus rows the user can add, order, filter and pin (Wholphin, Emby 4.10 per-user sections, Moonfin synced layouts with chart and "Since You Watched" rows), plus system integration through Watch Next and Top Shelf (Silo, Streamyfin). The Plex backlash shows the other half of the bar: the home must stay dense, fast and reachable in few presses, and side navigation is what users expect. ([Emby 2.5](https://emby.media/community/topic/150157-emby-for-android-tv-25-rolling-out-now/), [Emby home docs](https://emby.media/support/articles/apps/common/User-Prefs-HomeScreen.html), [Wholphin README](https://github.com/damontecres/Wholphin), [Moonfin features wiki](https://github.com/Moonfin-Client/Smart-TV/wiki/Features), [silo-android](https://github.com/Silo-Server/silo-android), [Plex Navigation Updates](https://forums.plex.tv/t/941751).)

**3. The whole household loop inside the TV app.**
Discover, request, track and watch together without leaving the remote: Seerr discovery and requests with status and download progress, a release calendar, in-app trailers, profiles with PINs, a real Kids Mode, QR or Quick Connect sign-in, and watch parties. Moonfin is the fullest example; Wholphin, Streamyfin, JellyWatch and Silo's own client each cover parts. ([Moonfin features wiki](https://github.com/Moonfin-Client/Smart-TV/wiki/Features), [Wholphin README](https://github.com/damontecres/Wholphin), [Streamyfin releases](https://github.com/streamyfin/streamyfin/releases), [silo-android](https://github.com/Silo-Server/silo-android).)

## 6. What users of all of them still complain about

1. **Speed and remote feel.** Input lag, slow population, focus traps and jank show up for Plex, Emby's universal app, Jellyfin on Fire TV and Moonfin's Flutter TV build. ([New Interface Not Ready](https://forums.plex.tv/t/new-interface-not-ready/943765), [Emby thread](https://emby.media/community/topic/142724-a-request-to-emby-please-clarify-the-situation-with-the-androidtv-app), [Moonfin 2.0.0 notes](https://newreleases.io/project/github/Moonfin-Client/tvOS/release/2.0.0), [Wholphin issues](https://github.com/damontecres/Wholphin/issues?q=is%3Aissue+is%3Aopen+sort%3Areactions-%2B1-desc).)
2. **Forced change with no way back.** Plex users want a classic option and sideload old builds; Emby users fear losing the TV-native app; Kodi users lose a skin; Wholphin and Jellyfin releases drop older servers. ([PiunikaWeb](https://piunikaweb.com/2026/05/04/plex-fire-tv-redesign-unusable-users-slam-navigation/), [Emby thread](https://emby.media/community/topic/142724-a-request-to-emby-please-clarify-the-situation-with-the-androidtv-app), [Arctic Fuse 2 repo](https://github.com/jurialmunkey/skin.arctic.fuse.2), [Wholphin releases](https://github.com/damontecres/Wholphin/releases).)
3. **Dolby Vision and lossless audio are still a lottery.** Profile 7 fallback, green and purple tint, black screens on Fire TV 4K models, TrueHD Atmos blocked on Apple TV and Fire TV, passthrough breaking after refresh switches. ([Moonfin-Core releases](https://github.com/Moonfin-Client/Moonfin-Core/releases), [Firecore P7 request](https://community.firecore.com/t/native-profile-7-fel-playback/60612.md), [Plex Apple TV thread](https://forums.plex.tv/t/current-missing-features-bugs-with-the-appletv-app-experience-preview/903091), [JellyWatch Fire TV guide](https://jellywatch.app/blog/jellyfin-fire-tv-stick-4k-max-setup-guide-2026).)
4. **Player basics keep regressing or going missing.** Next and previous episode, hold-to-seek with a live picture, subtitle delay and audio sync in the player, dual subtitles, subtitle styling during playback, a clear direct-play indicator. ([New TV app feedback](https://forums.plex.tv/t/new-tv-app-feedback/941835.md), [jellyfin-androidtv issues](https://github.com/jellyfin/jellyfin-androidtv/issues?q=is%3Aissue+is%3Aopen+sort%3Areactions-%2B1-desc), [Wholphin issues](https://github.com/damontecres/Wholphin/issues?q=is%3Aissue+is%3Aopen+sort%3Areactions-%2B1-desc).)
5. **Watch together and family controls are thin.** SyncPlay is the top request for both official Jellyfin Android TV and Wholphin. PIN protection is the second for Jellyfin. Emby's parental rules leak for some users. ([jellyfin-androidtv issues](https://github.com/jellyfin/jellyfin-androidtv/issues?q=is%3Aissue+is%3Aopen+sort%3Areactions-%2B1-desc), [Wholphin issues](https://github.com/damontecres/Wholphin/issues?q=is%3Aissue+is%3Aopen+sort%3Areactions-%2B1-desc), Emby forum search summary.)
6. **Density and long lists.** One-row homes under oversized heroes, all seasons in one row, horizontal library rows for many libraries, no list view. ([New TV app feedback](https://forums.plex.tv/t/new-tv-app-feedback/941835.md), [Emby side-menu thread](https://emby.media/community/topic/112831-is-there-any-chance-of-the-side-menu-retrning-for-emby-for-android-tv/page/2), [jellyfin-androidtv issues](https://github.com/jellyfin/jellyfin-androidtv/issues?q=is%3Aissue+is%3Aopen+sort%3Areactions-%2B1-desc).)
7. **Features gated by plugins, build variants or paywalls.** Moonbase for Moonfin extras, Seerr missing from Wholphin's Amazon build, Plex remote pass, Emby Premiere, Infuse subscription, Stremio Supporters. ([Moonfin-Core README](https://github.com/Moonfin-Client/Moonfin-Core), [Jellyfin forum, Wholphin thread](https://forum.jellyfin.org/t-wholphin-is-an-open-source-android-tv-client-for-jellyfin-written-from-scratch), [AFTVnews](https://www.aftvnews.com/plex-begins-new-interface-rollout-and-paid-pass-requirement-for-remote-streaming-on-fire-tvs/), [App Store](https://apps.apple.com/us/app/infuse/id1136220934), [Stremio review](https://www.firesticktvstream.com/stremio-review/).)
8. **Setup and text entry with a remote.** Stremio add-on configuration, Kodi's long setup, Silo TV needing a phone for first setup. ([Stremio review](https://www.firesticktvstream.com/stremio-review/), [SmartTVs.org](https://smarttvs.org/kodi-reviews/), [silo-android](https://github.com/Silo-Server/silo-android).)
9. **Fire TV's future.** Vega OS sticks run none of these Android apps, and sideloading is being closed off. ([Jellyfin 0.20](https://jellyfin.org/posts/androidtv-v0.20.0), [9to5Google](https://9to5google.com/2026/01/31/amazon-fire-tv-is-now-blocking-the-installation-of-some-sideloaded-apps/).)
10. **Unwanted promoted content.** Plex users ask to remove trending, "On Plex" sources and ad-like rows. ([New TV app feedback](https://forums.plex.tv/t/new-tv-app-feedback/941835.md), [New Interface Not Ready](https://forums.plex.tv/t/new-interface-not-ready/943765).)

## 7. What would make a new client the boldest and best

These are my inferences from the evidence above, not claims found in any one source.

1. **Make speed the headline feature.** Publish a press budget (for example: any library in two presses, any episode in four) and a response target on a Fire TV Stick 4K class device. Native Compose for TV, no focus traps, a density setting, and a reduce-motion setting. Nobody in this set owns "fastest", and it is the most common complaint.
2. **An honest player.** Before play, show one line stating exactly what will happen (for example "Direct play, Dolby Vision Profile 8, Atmos passthrough") with a one-press alternative. Ship per-device playback profiles for the common Fire TV and Android TV models, automatic Profile 7 handling, refresh-rate switch that holds audio, hold-to-seek with trickplay, next and previous episode, and in-player subtitle delay, audio sync, styling and dual subtitles. Each piece exists somewhere; no client has all of it without settings archaeology.
3. **Household mode that is built in, not bolted on.** A real kids interface with PIN exit and time limits, per-profile homes, "who's watching" at launch, and watch-together started from a QR code. Top requests on the two main Jellyfin clients are exactly these.
4. **Discovery and requests with no plugin.** For a client tied to one server (as Silo's own client is), requests, calendar, "missing from this collection", trailers and download status can be native. That removes the plugin and build-variant friction that Moonfin and Wholphin users hit.
5. **Phone as the keyboard and the editor.** QR sign-in, text entry, home-row editing and settings from a phone, with the TV updating live. This solves remote text entry and makes customisation approachable.
6. **A stability promise.** Keep a classic layout switch across redesigns, stage changes as opt-in previews, and never remove a player control without a replacement. The Plex episode shows how much goodwill this is worth in 2026.
7. **A distribution plan beyond sideloading.** An Amazon Appstore listing for Fire OS and a stated position on Vega OS. A sideload-only Fire TV client is competing against apps that are one click away in the store, on a device line that is closing sideloading.
8. **A signature ten-foot identity.** Artwork-derived colour, HDR-aware dimming of menus, theme music, optional UI sounds, an ambient screensaver, and a home that changes by time of day or profile. These are scattered across Emby 2.5, Moonfin, Void and Kodi skins; one coherent, restrained treatment would be distinctive.

## Sources

Plex
- https://forums.plex.tv/t/909610/67
- https://forums.plex.tv/t/912796/115
- https://forums.plex.tv/t/changes-coming-to-plex-on-fire-tv/937614.md
- https://forums.plex.tv/t/941751
- https://forums.plex.tv/t/new-tv-app-feedback/941835.md
- https://forums.plex.tv/t/new-interface-not-ready/943765
- https://forums.plex.tv/t/new-firetv-app/938181.md
- https://forums.plex.tv/t/new-plex-update/944448.md
- https://forums.plex.tv/t/android-tv-ui-revamp-feedback/945978
- https://forums.plex.tv/t/current-missing-features-bugs-with-the-appletv-app-experience-preview/903091
- https://forums.plex.tv/c/experience-preview
- https://piunikaweb.com/2026/05/04/plex-fire-tv-redesign-unusable-users-slam-navigation/
- https://www.aftvnews.com/?p=46728
- https://www.aftvnews.com/plex-begins-new-interface-rollout-and-paid-pass-requirement-for-remote-streaming-on-fire-tvs/
- https://androidauthority.com/plex-brings-back-left-side-menu-3700033 (not readable; headline and search summary only)
- https://www.neowin.net/news/plex-reverts-tv-app-layout-after-intense-user-backlash/ (not readable; headline and search summary only)
- https://techcrunch.com/2024/11/22/plex-redesigns-its-app-to-look-more-like-a-streaming-service/?rand=23331
- https://techcrunch.com/2025/03/31/streaming-service-plex-rolls-out-a-revamped-mobile-app
- https://www.macrumors.com/2025/01/22/plex-previews-redesigned-apple-tv-app
- https://www.macrumors.com/2025/04/02/new-plex-mobile-app-now-rolling-out/
- https://www.iclarified.com/96215/plex-expands-preview-of-redesigned-app-to-apple-tv
- https://www.digitec.ch/en/page/open-source-tip-plezys-the-better-plex-client-that-also-supports-emby-and-jellyfin-44073 (search summary only)

Jellyfin for Android TV
- https://jellyfin.org/posts/androidtv-v0.20.0
- https://jellyfin.org/posts/androidtv-v0.19.0/
- https://alternativeto.net/news/2026/11/jellyfin-0-20-for-android-tv-adds-support-for-external-video-players-and-improved-subtitles/
- https://github.com/jellyfin/jellyfin-androidtv/issues?q=is%3Aissue+is%3Aopen+sort%3Areactions-%2B1-desc
- https://github.com/jellyfin/jellyfin-androidtv/issues/5316
- https://forum.jellyfin.org/t-jellyfin-for-android-tv-0-19
- https://forum.jellyfin.org/t-android-tv-moonfin-client?pid=70554
- https://forum.jellyfin.org/t-unwanted-transcoding-of-dolby-vision-content-with-android-tv-app
- https://forum.jellyfin.org/t-is-the-jellyfin-app-on-the-amazon-app-store-genuine
- https://chrome-stats.com/d/org.jellyfin.androidtv
- https://appgoblin.info/apps/org.jellyfin.androidtv
- https://jellywatch.app/blog/jellyfin-android-tv-0-20-released-whats-new-vs-jellywatch-player-2026 (vendor)

Wholphin
- https://github.com/damontecres/Wholphin
- https://github.com/damontecres/Wholphin/releases
- https://github.com/damontecres/Wholphin/releases/tag/v1.1.0
- https://github.com/damontecres/Wholphin/issues?q=is%3Aissue+is%3Aopen+sort%3Areactions-%2B1-desc
- https://forum.jellyfin.org/t-wholphin-is-an-open-source-android-tv-client-for-jellyfin-written-from-scratch
- https://appgoblin.info/apps/com.github.damontecres.wholphin

Moonfin
- https://github.com/Moonfin-Client/Moonfin-Core
- https://github.com/Moonfin-Client/Moonfin-Core/releases
- https://github.com/Moonfin-Client/Moonfin-Core/issues?q=is%3Aissue+is%3Aopen+sort%3Areactions-%2B1-desc
- https://github.com/Moonfin-Client/Smart-TV/wiki/Features
- https://newreleases.io/project/github/Moonfin-Client/tvOS/release/2.0.0
- https://apps.apple.com/us/app/moonfin/id6761283970

Void, Streamyfin and comparisons
- https://github.com/hritwikjohri/VoidTV-for-jellyfin
- https://github.com/hritwikjohri/VoidTV-for-jellyfin/releases
- https://newreleases.io/project/github/hritwikjohri/VoidTV-for-jellyfin/release/v0.2.4
- https://play.google.com/store/apps/details?id=com.hritwik.avoid
- https://github.com/streamyfin/streamyfin/releases
- https://jellywatch.app/blog/jellywatch-tv-moonfin-wholphin-streamyfin-best-jellyfin-client-2026 (vendor)
- https://jellywatch.app/blog/jellyfin-fire-tv-stick-4k-max-setup-guide-2026 (vendor)
- https://computingforgeeks.com/?p=194595

Emby
- https://emby.media/community/topic/21348-emby-latest-versions/
- https://emby.media/community/topic/150157-emby-for-android-tv-25-rolling-out-now/
- https://emby.media/community/topic/142724-a-request-to-emby-please-clarify-the-situation-with-the-androidtv-app
- https://emby.media/community/topic/112831-is-there-any-chance-of-the-side-menu-retrning-for-emby-for-android-tv/page/2
- https://emby.media/support/articles/apps/common/User-Prefs-HomeScreen.html
- https://emby.media/support/articles/Parental-Controls.html
- https://emby.media/community/topic/75647-android-tv-emby-app-requires-emby-premiere
- https://emby.media/community/topic/126264-unlock-the-android-tv-app/
- https://emby.media/community/topic/149020-emby-for-android-tv-killed-eac3-and-video-freezes-at-90/
- https://emby.media/community/topic/146518-android-app-on-tv-frozen-after-relaunching-from-previously-paused-movieshow/

Infuse
- https://firecore.com/releases
- https://firecore.com/blog/infuse-85-smarter-streaming
- https://firecore.com/blog/infuse-84-extras-intros-and-favorites
- https://apps.apple.com/us/app/infuse/id1136220934
- https://community.firecore.com/t/native-profile-7-fel-playback/60612.md
- https://community.firecore.com/t/dolby-vision-profile-7-8-support-ts-mkv-files/19713?page=100
- https://community.firecore.com/t/icloud-sync-frequently-fails-causing-infuse-on-apple-tv-to-be-unable-to-play-media-properly/60494.md
- https://community.firecore.com/t/metadata-manually-matched-on-mac-may-cause-apple-tv-metadata-to-disappear-after-icloud-sync/60184.md
- https://alternativeto.net/news/2025/7/infuse-8-2-adds-multi-user-profiles-icloud-drive-streaming-and-ai-upscaling

Kodi
- https://github.com/xbmc/xbmc/releases
- https://androidpctv.com/kodi-22-piers-rc2/
- https://betanews.com/article/kodi-22-piers-rc-1-features/ (search summary only)
- https://kodi.wiki/index.php?title=Releases (search summary only)
- https://github.com/jurialmunkey/skin.arctic.fuse.2
- https://github.com/jurialmunkey/skin.arctic.fuse.3
- https://forum.kodi.tv/showthread.php?tid=373859 (search summary only)
- https://smarttvs.org/kodi-reviews/
- https://www.firesticktvstream.com/?p=4389
- https://free-codecs.com/news/the-new-fire-tv-stick-4k-can-t-run-kodi.htm (search summary only)

Stremio
- https://www.firesticktvstream.com/stremio-review/
- https://www.firesticktvstream.com/?p=4387
- https://www.aftvnews.com/stremio-is-now-in-the-official-fire-tv-appstore/
- https://alternativeto.net/news/2026/9/stremio-brings-live-tv-guide-interface-zoom-enhanced-video-player-and-windows-vlc-option/
- https://www.apkmirror.com/?p=14167930 (search summary only)

Silo
- https://github.com/Silo-Server/silo-server
- https://github.com/Silo-Server
- https://github.com/Silo-Server/silo-android
- https://github.com/Silo-Server/silo-apple
- https://siloserver.org
- https://www.husham.com/silo-server-free-open-source-media-server/
- https://trenck.net/blog/silo-media-server-after-emby-and-jellyfin/

Fire TV platform
- https://9to5google.com/2026/01/31/amazon-fire-tv-is-now-blocking-the-installation-of-some-sideloaded-apps/ (search summary only)
- https://bgr.com/2201545/avoid-buying-these-fire-tv-stick-models-if-you-want-to-sideload-apps/ (search summary only)
- https://heise.de/-11263192 (search summary only)
- https://www.androidauthority.com/amazon-fire-tv-vega-os-3615435/ (search summary only)
