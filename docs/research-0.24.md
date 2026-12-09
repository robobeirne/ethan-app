# Research for 0.24: what other TV clients and their users point to

Date: 9 December 2026. Scope: Fire TV client features that need no change to the Silo server.

This report records where each 0.24 feature came from, what the evidence was, how Ethan Aura builds it, and what was left out and why.

## Method and its limits

Three research passes ran in parallel:

1. **User demand.** Forums and issue trackers of Plex, Jellyfin, Infuse (Firecore), Emby, Wholphin, Moonfin, Plezy and the official Jellyfin Android TV client.
2. **Shipped work.** Release notes and issues of open TV clients: Wholphin, Moonfin, NuvioTV, Glacier, Streamyfin, SmartTube, Jellyfin Android TV.
3. **Companion projects.** Plugins and side projects around media libraries, plus cinema and streaming-service features reported in the press.

Limits you should know before trusting any line below:

- **Reddit was not readable.** Search and fetch both refused the reddit.com domain, and a shell probe of mirrors was denied. Nothing here rests on a Reddit thread read in full. Reddit appears only through press articles quoting it and through search snippets.
- **Vote and reply counts** were read on the day and will drift.
- **Licences.** Wholphin, Moonfin, Plezy, NuvioTV and most projects below are GPL. Ethan Aura took ideas only. No code, data or assets were copied.
- Evidence tags: **[F]** page read in full, **[S]** search snippet only.

## What shipped in 0.24, with evidence

### In the player

| Feature | Evidence | How Ethan Aura builds it |
| --- | --- | --- |
| **Clock and "Ends 22:58"** in the controls | Praise inside a Plex complaint thread: "The time the media will end being shown in the corner. Nice touch." [F] [Plex forum](https://forums.plex.tv/t/google-tv-tcl-android-new-app-feedback/944288). Infuse request "Show current time and movie end time", 69 replies [F] [Firecore](https://community.firecore.com/c/suggestions/19/l/top?period=all). | Top right of the controls. The end time follows the playback speed and the scrub point. |
| **Stream badges** (4K, DV, DD+, Direct play) in the controls | "The option to tell if a video is direct playing is wholly absent" [F] [Plex forum](https://forums.plex.tv/t/new-interface-not-ready/943765). "Playback info display (HUD)", 79 replies on Infuse [F] [Firecore](https://community.firecore.com/c/suggestions/19/l/top?period=all). | Read from the plan Silo returns for the stream. The full stream panel already existed. |
| **Sleep timer** with a slow dim | "I wake up to my shows still playing after me being asleep for hours" [F] [Jellyfin forum](https://forum.jellyfin.org/t-watch-timer). Dimming overlay request [F] [Wholphin #1539](https://github.com/damontecres/Wholphin/discussions/1539). Plex request [F] [Plex forum](https://forums.plex.tv/t/can-you-please-add-a-sleep-timer/525601). Jellysleep does not work on native Android TV clients: [Jellysleep](https://github.com/jon4hz/jellyfin-plugin-jellysleep). | Playback panel: 15, 30, 45, 60, 90 minutes or the end of this film or episode. The picture dims over the last 45 seconds. Any button adds 15 minutes. Your place is saved. |
| **Segment marks on the timeline** | Coloured segment markers, 6 votes [F] [Wholphin #1122](https://github.com/damontecres/Wholphin/discussions/1122). | Recap, intro and credits ranges drawn in amber on the scrub bar. |
| **Remote keys** | Key mapping request [Wholphin #749](https://github.com/damontecres/Wholphin/issues/749). Shipped in Moonfin 3.1.0 and NuvioTV 1.2.0 beta per their release notes. | Captions opens Audio and Subtitles. Info opens the stream panel. Next and Previous work. Stop leaves. Channel up and down surf channels. |
| **Subtitles after a jump back** | Apple tvOS 18 "Show on Skip Back": [9to5Mac](https://9to5mac.com/2024/06/12/this-ios-18-feature-needs-to-be-copied-by-youtube). | With subtitles off, a jump back of up to 90 seconds shows them until the film reaches the point you left. A setting turns this off. |
| **Credit scene note** | TMDB keywords for mid and post credit scenes: [Raymond Camden](https://raymondcamden.com/2026/03/28/checking-if-a-movie-has-a-post-or-mid-credit-scene). RunPee "Anything Extra": [RunPee](https://play.google.com/store/apps/details?id=air.RunPee). Post-credits awareness shipped in Glacier and NuvioTV per their release notes. | At the credits a note says "Stay seated: there's a scene after the credits." Credits are never auto-skipped for such a film. Films without the keywords get no note, since a missing keyword proves nothing. |
| **Intermission** | The Brutalist's 15 minute intermission with countdown: [Empire](https://empireonline.com/movies/features/brutalist-intermission-should-stay). | Films of 150 minutes or more offer a 10 minute break at the chapter nearest the middle. A curtain counts down. OK ends the break early. |
| **Film end page** with a thumb and a second feature | "the lack of support for personal ratings is currently the one feature keeping me on Moonfin" [F] [Wholphin #2082](https://github.com/damontecres/Wholphin/discussions/2082). Double bills: [Criterion Channel](https://komonews.com/news/entertainment/at-criterion-channel-programming-a-movable-movie-feast). | When a film ends, or on Back during its credits: three thumbs saved to Silo, and one unwatched film picked to follow by director, genre and themes, with the time that film would end. |
| **Cinema name on the curtain** | Halcyon Video's Brand Editor: [Halcyon Video](https://github.com/halcyon-video/halcyon-video). Kodi CinemaVision: [Kodi wiki](https://kodi.wiki/view/Add-on:CinemaVision). | The loading screen before a film reads "ALEX'S CINEMA presents", the title and its certificate line. Seven choices in Settings, including Off. |

### In the Lounge

| Feature | Evidence | How Ethan Aura builds it |
| --- | --- | --- |
| **Channels** | Plex "PseudoTV" suggestion, 238 replies, active this month: "allow me to channel surf through as if it were regular TV and see the media even if it's fifteen minutes into it" [F] [Plex forum](https://forums.plex.tv/t/pseudotv/99226?page=9). Nostalgex joins mid stream from a seeded shuffle: [Nostalgex](https://github.com/chadMueller/Nostalgex). Also [WBTV](https://github.com/WB2024/WBTV), [QuasiTV](https://play.google.com/store/apps/details?id=gonemad.quasi.tv), [Criterion 24/7](https://www.tomsguide.com/entertainment/streaming/criterion-channel-launches-247-livestream-a-binge-watching-dream-come-true). | Up to 12 channels built from your films by genre, score, age and length. The clock alone decides what is on, so two Fire TVs show the same film at the same second with no schedule stored anywhere. OK joins mid-film. Channel streams tell Silo to keep no progress, so resume points and watched marks stay as they were. |
| **Quiz Night** | Plex Movie Trivia Game, 10 rounds with a time-weighted score: [repo](https://github.com/whosliam/Plex-Movie-Trivia-Game). Posterr trivia: [Posterr](https://github.com/petersem/posterr). Framed: [GameSpot](https://www.gamespot.com/articles/framed-is-a-wordle-like-with-scenes-from-movies/1100-6501819/). Netflix TV party games: [TechCrunch](https://techcrunch.com/2025/10/09/netflix-is-letting-users-play-games-on-their-tv-screens/). | Ten questions written from your own films: which film is this picture from, whose tagline, which came first, who directed, which runs longest. 20 seconds each. The day's first round is the same for the whole house. |
| **Blind Ticket** | AMC Screen Unseen and Regal Monday Mystery Movie, where the only clues are rating and length: [Hollywood Reporter](https://www.hollywoodreporter.com/movies/movie-features/amc-screen-unseen-mystery-movie-screenings-1236438189). | An unwatched film in your taste. The ticket shows rating, length, decade, genres and up to three theme words. No title, cast or art until you start the film or press Reveal. |
| **Time Machine** | Halcyon Video's release-date pin: [Halcyon Video](https://github.com/halcyon-video/halcyon-video). | A year dial. Rows show that year's films, the five years before, and series then on air. Three catalogue queries per year. |

## Already in the app, so skipped

The research ranked these highly. Ethan Aura had them before 0.24:

- Remove from Continue Watching, without marking watched (0.11).
- Hold-to-seek with growing steps and a thumbnail (0.8, 0.9).
- Per-series audio and subtitle memory (0.9).
- Rewind on resume (0.3).
- Night mode audio (0.19).
- Stream details panel with the reason for a transcode in plain words (0.8).
- Episode list inside the player (0.8).
- Paused info card (0.10).
- A to Z rail (0.9) and quality badges on cards.
- Play key plays the focused card, and OK can be set to play (0.8).

## Considered and not built

| Idea | Demand | Why not in 0.24 |
| --- | --- | --- |
| Watch party | Most-reacted open issue on Jellyfin Android TV, about 65 thumbs-up: [issue 538](https://github.com/jellyfin/jellyfin-androidtv/issues/538). 380 replies on Plex. | Needs group state on the server. Silo's realtime events go from server to client only. A client-only build would break under any network delay. |
| Audio delay | 32 thumbs-up: [issue 2479](https://github.com/jellyfin/jellyfin-androidtv/issues/2479). | No verified Media3 path for a per-output offset with bitstream passthrough. A setting that works for PCM only would mislead. |
| Dual subtitles | 10 thumbs-up: [Wholphin #526](https://github.com/damontecres/Wholphin/issues/526). | Needs a second subtitle renderer beside Media3's and libass. Large, and a real risk to the subtitle path that works today. |
| Trailers before a film | Emby Cinema Intros, Kodi CinemaVision, Moonfin Cinema Mode. | Trailers here come from YouTube. Chaining them before a feature on a Fire TV stick adds a slow and fragile step to every film. The cinema name on the curtain gives the ident without that cost. |
| Phone as keyboard or sign-in by QR | Plex tracker and Moonfin. | Needs a pairing endpoint on the server. |
| Settings export | 10 votes on Wholphin. | Silo already roams the settings worth keeping (0.12). |

## Tests added

- `silo/src/test/kotlin/app/ethan/silo/lounge/CinemaTest.kt`: 16 unit tests for the channel schedule, credit scene keywords, intermission point, sleep timer, show times, second feature, blind ticket, quiz and time machine.
- `app/src/test/kotlin/app/ethan/tv/CinemaNightTest.kt`: 16 remote-driven screen tests against the demo library.

## Risks to watch on a real Fire TV

1. **Channel joins on a transcode.** A join mid-film opens the stream at an offset. On direct play this costs one seek. On a transcode Silo starts encoding at that point, which takes a few seconds longer.
2. **Credit scene keywords.** Coverage depends on what your metadata provider gives Silo. A film with a stinger and no keyword gets no note.
3. **Channel sets differ by profile permissions.** A kids profile with fewer libraries builds its own channels from what it sees.
4. **Sleep timer and HDMI-CEC.** The timer stops playback and leaves the player. Whether the television then powers down depends on the TV.
